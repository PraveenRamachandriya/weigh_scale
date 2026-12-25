# Dr Trust 360 (SSW526) BLE Reverse Engineering & Neon Android App Guide

## Overview
- **App:** DrTrust 360 (`com.nurecausa.drtrustscaleconnect` by Nureca Inc. / Nureca USA) — proprietary software without public source code.
- **Detected Device:** `SSW526` (`98:F6:7A:01:FF:1D`), corresponding to the **Dr Trust Legend 526** Smart Body Composition Scale.
- **BLE Signatures:**
  - **Device Type:** LE only
  - **16-bit Service UUID:** `0xFFB0`
  - **Manufacturer Data:** Company ID `0x27AC`, Payload `0x1DFF017AF6`

---

## Part 1: BLE GATT Capture Plan & Required Tools

### 1. Required Tools & Packages
#### Mobile & Desktop Inspection Tools
- **nRF Connect for Mobile (Android/iOS):** Scan the scale, connect to its GATT server, view services/characteristics, and test notifications.
- **Android Developer Options (Bluetooth HCI Snoop Log):** Capture raw Bluetooth traffic between the official app and the scale.
- **Wireshark (Windows/macOS/Linux):** Inspect the Android `btsnoop_hci.log` file and filter BLE ATT packets.

#### Python Packages (For Custom PC / Raspberry Pi Logging)
- `bleak`: Cross-platform asynchronous BLE client library to scan, connect, and subscribe to GATT notifications.
- `construct` or `bitstruct`: Unpack raw byte arrays (endianness, bitfields, signed/unsigned integers) into readable weight values.

```bash
pip install bleak construct
```

### 2. Four-Phase Capture Workflow
#### Phase 1: Capture Live Traffic via Android HCI Snoop Log
1. Enable **Developer Options** on an Android phone and toggle on **Enable Bluetooth HCI snoop log**.
2. Toggle Bluetooth **off and back on**.
3. Open the official scale app, step on the scale, and wait for the reading to stabilize and sync.
4. Generate a bug report via ADB (`adb bugreport bugreport.zip`) and extract `btsnoop_hci.log`.

#### Phase 2: Analyze Packets in Wireshark
1. Open `btsnoop_hci.log` in **Wireshark** and apply the display filter `btatt`.
2. Inspect **Write Commands / Requests** (hex payloads sent from the phone to the scale) and **Handle Value Notifications** (hex payloads sent from the scale to the phone).
3. Record the **UUIDs** (or Attribute Handles) associated with those write and notify packets.

#### Phase 3: Decode the Hex Payload
1. Record 3–4 weigh-ins with known weights.
2. Compare changing bytes in the notification or advertisement payload against standard scaling factors (`10`, `20`, `100`, or `200`) in both **Little-Endian** and **Big-Endian** byte order.
3. Identify the **stabilization flag bit** that indicates when the final weight locks in.

#### Phase 4: Automate with Python (`bleak`)
1. Scan for `SSW526` (`98:F6:7A:01:FF:1D`) or Service UUID `0xFFB0`.
2. Subscribe to the Notify characteristic (`0xFFB2`) using `client.start_notify(CHAR_UUID, callback)`.
3. Send any required initialization payload via `client.write_gatt_char(WRITE_UUID, payload)` and log parsed values.

---

## Part 2: Neon Android App Implementation (Kotlin & Jetpack Compose)

### 1. Project Setup (`AndroidManifest.xml`)
Create a new **Jetpack Compose** project in Android Studio (Min SDK 26+) and declare the required BLE permissions:

```xml
<uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" android:maxSdkVersion="30" />

<!-- Android 12+ BLE Permissions -->
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:usesPermissionFlags="neverForLocation" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />

<uses-feature android:name="android.hardware.bluetooth_le" android:required="true" />
```

### 2. Core BLE Manager (`ScaleBleManager.kt`)
Scans for `SSW526`, inspects manufacturer data (`0x27AC`), connects to the GATT server, discovers Service `0xFFB0`, enables notifications on `0xFFB2`, and streams raw hex payloads to the UI.

```kotlin
package com.example.scalesync

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import java.util.UUID

@SuppressLint("MissingPermission")
class ScaleBleManager(
    private val context: Context,
    private val onStatusChange: (String) -> Unit,
    private val onDataReceived: (rawHex: String, weightKg: Float?) -> Unit
) {
    companion object {
        const val TARGET_NAME = "SSW526"
        val SERVICE_UUID: UUID = UUID.fromString("0000ffb0-0000-1000-8000-00805f9b34fb")
        val NOTIFY_CHAR_UUID: UUID = UUID.fromString("0000ffb2-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        manager.adapter
    }
    private var bluetoothGatt: BluetoothGatt? = null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val name = device.name ?: result.scanRecord?.deviceName

            // Also check manufacturer data in case scale broadcasts weight directly in advertisements
            val mfgData = result.scanRecord?.getManufacturerSpecificData(0x27AC)
            if (mfgData != null) {
                val hex = mfgData.joinToString(" ") { "%02X".format(it) }
                onDataReceived("ADV: $hex", decodeWeight(mfgData))
            }

            if (name == TARGET_NAME) {
                onStatusChange("Found $TARGET_NAME (${device.address}). Connecting...")
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(this)
                bluetoothGatt = device.connectGatt(context, false, gattCallback)
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                onStatusChange("Connected. Discovering services...")
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                onStatusChange("Disconnected. Step on scale to wake.")
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(SERVICE_UUID)
            if (service == null) {
                onStatusChange("Service 0xFFB0 not found.")
                return
            }

            // Find notify characteristic (0xFFB2 or first characteristic with PROPERTY_NOTIFY)
            val notifyChar = service.getCharacteristic(NOTIFY_CHAR_UUID)
                ?: service.characteristics.firstOrNull {
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                }

            if (notifyChar != null) {
                gatt.setCharacteristicNotification(notifyChar, true)
                val descriptor = notifyChar.getDescriptor(CCCD_UUID)
                descriptor?.let {
                    it.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    gatt.writeDescriptor(it)
                }
                onStatusChange("Listening for weight data...")
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            val hexString = value.joinToString(" ") { "%02X".format(it) }
            val parsedWeight = decodeWeight(value)
            onDataReceived(hexString, parsedWeight)
        }
    }

    fun startScan() {
        onStatusChange("Scanning for $TARGET_NAME... Step on scale.")
        bluetoothAdapter?.bluetoothLeScanner?.startScan(scanCallback)
    }

    fun stop() {
        bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        bluetoothGatt?.close()
        bluetoothGatt = null
    }

    // Placeholder decoder: Adjust byte indices & divisor once you inspect your scale's packet
    private fun decodeWeight(bytes: ByteArray): Float? {
        if (bytes.size < 4) return null
        // Common OEM format: bytes[2] and bytes[3] as unsigned 16-bit integer / 100
        val raw = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
        val kg = raw / 100.0f
        return if (kg in 2.0f..200.0f) kg else null
    }
}
```

### 3. Neon UI Screen (`MainActivity.kt`)
Dark-mode neon telemetry interface (`#090B10` background, `#00F5D4` electric cyan, and `#FF2A85` neon magenta accents) with a live weight readout card and raw hex packet inspector.

```kotlin
package com.example.scalesync

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NeonBg = Color(0xFF090B10)
val NeonCard = Color(0xFF111622)
val NeonCyan = Color(0xFF00F5D4)
val NeonPink = Color(0xFFFF2A85)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NeonScaleDashboard()
        }
    }
}

@Composable
fun NeonScaleDashboard() {
    val context = LocalContext.current
    var statusText by remember { mutableStateOf("IDLE // TAP SCAN TO START") }
    var rawHexText by remember { mutableStateOf("-- -- -- --") }
    var weightValue by remember { mutableStateOf("00.00") }

    val bleManager = remember {
        ScaleBleManager(
            context = context,
            onStatusChange = { statusText = it.uppercase() },
            onDataReceived = { hex, weight ->
                rawHexText = hex
                if (weight != null) {
                    weightValue = "%.2f".format(weight)
                }
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.all { it }) {
            bleManager.startScan()
        } else {
            statusText = "BLE PERMISSIONS DENIED"
        }
    }

    DisposableEffect(Unit) {
        onDispose { bleManager.stop() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NeonBg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Header
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "SSW526 // BLE TELEMETRY",
                color = NeonCyan,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusText,
                color = NeonPink,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Glowing Neon Weight Readout Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(24.dp), ambientColor = NeonCyan, spotColor = NeonCyan)
                .background(NeonCard, RoundedCornerShape(24.dp))
                .border(2.dp, NeonCyan, RoundedCornerShape(24.dp))
                .padding(vertical = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = weightValue,
                    color = Color.White,
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "KG",
                    color = NeonCyan,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }

        // Raw Packet Inspector Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NeonCard, RoundedCornerShape(12.dp))
                .border(1.dp, NeonPink.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Text(
                text = "RAW GATT / ADV HEX PAYLOAD",
                color = NeonPink,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = rawHexText,
                color = NeonCyan,
                fontSize = 15.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Neon Scan Button
        OutlinedButton(
            onClick = {
                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                permissionLauncher.launch(perms)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, NeonCyan),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = NeonCyan.copy(alpha = 0.12f),
                contentColor = NeonCyan
            )
        ) {
            Text(
                text = "INITIATE BLE SCAN",
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.5.sp
            )
        }
    }
}
```

### 4. Calibration Steps
1. Build and run the app on your Android phone, tap **INITIATE BLE SCAN**, and step on your **SSW526** scale.
2. Observe the **RAW GATT / ADV HEX PAYLOAD** readout to see which bytes update in real time with your scale's display.
3. Update the byte indices and scaling divisor in `decodeWeight()` to match the scale's exact packet structure.
