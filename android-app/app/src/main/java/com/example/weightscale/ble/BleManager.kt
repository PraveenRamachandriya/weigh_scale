package com.example.weightscale.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.weight_scale_core.DisplayUnit
import uniffi.weight_scale_core.Gender
import uniffi.weight_scale_core.PacketKind
import uniffi.weight_scale_core.ParsedPacket
import uniffi.weight_scale_core.UserProfile
import uniffi.weight_scale_core.buildSsw526Handshake
import uniffi.weight_scale_core.parseWeightPacket
import java.util.ArrayDeque
import java.util.UUID

data class BleUiState(
    val status: String = "Idle — tap Scan & step on SSW526",
    val isScanning: Boolean = false,
    val isConnected: Boolean = false,
    val pairedAddress: String? = null,
    val pairedName: String? = null,
    val liveWeightKg: Double? = null,
    val isLocked: Boolean = false,
    val impedanceOhm: Double? = null,
    val algorithmId: UByte? = null,
    val heartRateBpm: UInt? = null,
    val rawHex: String = "-- -- -- --",
)

@SuppressLint("MissingPermission")
class BleManager(
    private val context: Context,
    private val onReadingReady: (
        weightKg: Double,
        rawUnit: String,
        impedanceOhm: Double?,
        algorithmId: UByte?,
        heartRateBpm: UInt?,
        deviceAddress: String?,
    ) -> Unit,
) {
    companion object {
        const val TARGET_NAME = "SSW526"
        const val AC27_COMPANY_ID = 0x27AC
        val SERVICE_UUID: UUID = UUID.fromString("0000ffb0-0000-1000-8000-00805f9b34fb")
        val WRITE_CHAR_UUID: UUID = UUID.fromString("0000ffb1-0000-1000-8000-00805f9b34fb")
        val NOTIFY_CHAR_UUID: UUID = UUID.fromString("0000ffb2-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val PREFS_NAME = "ssw526_ble_prefs"
        private const val KEY_PAIRED_ADDR = "paired_address"
        private const val KEY_PAIRED_NAME = "paired_name"

        fun requiredPermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                )
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        manager.adapter
    }

    private val _state = MutableStateFlow(
        BleUiState(
            pairedAddress = prefs.getString(KEY_PAIRED_ADDR, null),
            pairedName = prefs.getString(KEY_PAIRED_NAME, null),
        )
    )
    val state: StateFlow<BleUiState> = _state.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private val writeQueue: ArrayDeque<ByteArray> = ArrayDeque()
    private var writeInFlight = false

    private var activeProfile: UserProfile? = null
    private var sessionLockedWeightKg: Double? = null
    private var sessionUnit: String = "kg"
    private var sessionImpedanceOhm: Double? = null
    private var sessionAlgorithmId: UByte? = null
    private var sessionHeartRateBpm: UInt? = null
    private var sessionCommitted = false
    private var connectedAddress: String? = null

    fun hasPermissions(): Boolean = requiredPermissions().all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun clearPairedDevice() {
        prefs.edit().remove(KEY_PAIRED_ADDR).remove(KEY_PAIRED_NAME).apply()
        _state.value = _state.value.copy(pairedAddress = null, pairedName = null)
    }

    fun startScan(profile: UserProfile) {
        if (!hasPermissions()) {
            _state.value = _state.value.copy(status = "Bluetooth permissions required")
            return
        }
        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            _state.value = _state.value.copy(status = "Bluetooth is off or unavailable")
            return
        }

        stop()
        activeProfile = profile
        resetSession()
        _state.value = _state.value.copy(
            isScanning = true,
            isConnected = false,
            liveWeightKg = null,
            isLocked = false,
            impedanceOhm = null,
            algorithmId = null,
            heartRateBpm = null,
            status = "Scanning for SSW526... step on scale to wake",
        )
        scanner.startScan(scanCallback)
    }

    fun stop() {
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
        try {
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
        writeChar = null
        writeQueue.clear()
        writeInFlight = false
        _state.value = _state.value.copy(isScanning = false, isConnected = false)
    }

    private fun resetSession() {
        sessionLockedWeightKg = null
        sessionUnit = "kg"
        sessionImpedanceOhm = null
        sessionAlgorithmId = null
        sessionHeartRateBpm = null
        sessionCommitted = false
    }

    private fun matchesTarget(result: ScanResult): Boolean {
        val pairedAddr = _state.value.pairedAddress
        if (!pairedAddr.isNullOrBlank()) {
            return result.device.address.equals(pairedAddr, ignoreCase = true)
        }
        val name = result.device.name ?: result.scanRecord?.deviceName ?: ""
        if (name.contains(TARGET_NAME, ignoreCase = true)) return true

        val mfg = result.scanRecord?.getManufacturerSpecificData(AC27_COMPANY_ID)
        if (mfg != null) return true

        val uuids = result.scanRecord?.serviceUuids.orEmpty()
        return uuids.any { it == ParcelUuid(SERVICE_UUID) }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!matchesTarget(result)) return
            val device = result.device
            val name = device.name ?: result.scanRecord?.deviceName ?: TARGET_NAME

            bluetoothAdapter?.bluetoothLeScanner?.stopScan(this)
            prefs.edit()
                .putString(KEY_PAIRED_ADDR, device.address)
                .putString(KEY_PAIRED_NAME, name)
                .apply()

            connectedAddress = device.address
            _state.value = _state.value.copy(
                isScanning = false,
                pairedAddress = device.address,
                pairedName = name,
                status = "Found $name — connecting...",
            )
            gatt = device.connectGatt(context, false, gattCallback)
        }

        override fun onScanFailed(errorCode: Int) {
            _state.value = _state.value.copy(
                isScanning = false,
                status = "BLE scan failed (code $errorCode)",
            )
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                _state.value = _state.value.copy(
                    isConnected = true,
                    status = "Connected — discovering GATT services...",
                )
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                commitIfPending()
                _state.value = _state.value.copy(
                    isConnected = false,
                    status = "Disconnected — step on scale and tap Scan",
                )
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(SERVICE_UUID)
            if (service == null) {
                _state.value = _state.value.copy(status = "Service 0xFFB0 not found")
                return
            }

            writeChar = service.getCharacteristic(WRITE_CHAR_UUID)
                ?: service.characteristics.firstOrNull {
                    (it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                }

            val notifyChar = service.getCharacteristic(NOTIFY_CHAR_UUID)
                ?: service.characteristics.firstOrNull {
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                }

            if (notifyChar == null) {
                _state.value = _state.value.copy(status = "Notify characteristic 0xFFB2 not found")
                return
            }

            gatt.setCharacteristicNotification(notifyChar, true)
            val cccd = notifyChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
            }
            _state.value = _state.value.copy(status = "Subscribed to 0xFFB2 — sending profile handshake...")
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (descriptor.uuid == CCCD_UUID) {
                val p = activeProfile ?: return
                val frames = buildSsw526Handshake(
                    heightCm = p.heightCm,
                    age = p.age,
                    gender = p.gender,
                    unit = p.unit,
                )
                frames.forEach { enqueueWrite(it) }
                _state.value = _state.value.copy(
                    status = "Ready — stand barefoot on scale until reading locks",
                )
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            writeInFlight = false
            drainWriteQueue()
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            handleNotification(value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleNotification(value)
        }
    }

    private fun enqueueWrite(frame: ByteArray) {
        writeQueue.addLast(frame)
        if (!writeInFlight) {
            drainWriteQueue()
        }
    }

    private fun drainWriteQueue() {
        val g = gatt ?: return
        val ch = writeChar ?: return
        val next = writeQueue.pollFirst() ?: return
        writeInFlight = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val writeType =
                if ((ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                }
            g.writeCharacteristic(ch, next, writeType)
        } else {
            @Suppress("DEPRECATION")
            ch.value = next
            @Suppress("DEPRECATION")
            g.writeCharacteristic(ch)
        }
    }

    private fun handleNotification(raw: ByteArray) {
        val hex = raw.joinToString(" ") { "%02X".format(it) }
        val packet: ParsedPacket = try {
            parseWeightPacket(raw, sessionLockedWeightKg)
        } catch (_: Exception) {
            _state.value = _state.value.copy(rawHex = hex)
            return
        }

        packet.ackFrame?.let { enqueueWrite(it) }

        when (packet.kind) {
            PacketKind.LIVE_WEIGHT -> {
                _state.value = _state.value.copy(
                    rawHex = packet.rawHex,
                    liveWeightKg = packet.weightKg,
                    isLocked = false,
                    status = "Measuring...",
                )
            }

            PacketKind.LOCKED_WEIGHT -> {
                sessionLockedWeightKg = packet.weightKg
                sessionUnit = packet.rawUnit
                _state.value = _state.value.copy(
                    rawHex = packet.rawHex,
                    liveWeightKg = packet.weightKg,
                    isLocked = true,
                    status = "Weight locked — holding for bioimpedance...",
                )
            }

            PacketKind.BALANCE -> {
                _state.value = _state.value.copy(
                    rawHex = packet.rawHex,
                    status = "Measuring balance & body composition...",
                )
            }

            PacketKind.COMPOSITION_RESULT -> {
                if (packet.weightKg != null) {
                    sessionLockedWeightKg = packet.weightKg
                }
                sessionImpedanceOhm = packet.impedanceOhm
                sessionAlgorithmId = packet.algorithmId
                _state.value = _state.value.copy(
                    rawHex = packet.rawHex,
                    liveWeightKg = sessionLockedWeightKg,
                    isLocked = true,
                    impedanceOhm = packet.impedanceOhm,
                    algorithmId = packet.algorithmId,
                    status = "Reading complete!",
                )
                commitIfPending()
            }

            PacketKind.HEART_RATE -> {
                sessionHeartRateBpm = packet.heartRateBpm
                _state.value = _state.value.copy(
                    rawHex = packet.rawHex,
                    heartRateBpm = packet.heartRateBpm,
                )
            }

            PacketKind.STORED_RECORD -> {
                _state.value = _state.value.copy(rawHex = packet.rawHex)
            }
        }
    }

    private fun commitIfPending() {
        val weight = sessionLockedWeightKg ?: return
        if (sessionCommitted || weight <= 0.0) return
        sessionCommitted = true
        onReadingReady(
            weight,
            sessionUnit,
            sessionImpedanceOhm,
            sessionAlgorithmId,
            sessionHeartRateBpm,
            connectedAddress,
        )
    }
}
