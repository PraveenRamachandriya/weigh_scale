package com.example.weightscale

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.example.weightscale.backup.BackupManager
import com.example.weightscale.ble.BleManager
import com.example.weightscale.ui.Timeframe
import com.example.weightscale.ui.WeightScaleApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.weight_scale_core.DisplayUnit
import uniffi.weight_scale_core.Gender
import uniffi.weight_scale_core.SummaryStats
import uniffi.weight_scale_core.UserProfile
import uniffi.weight_scale_core.WeightRecord
import uniffi.weight_scale_core.computeBodyMetrics
import uniffi.weight_scale_core.computeSummaryStats
import uniffi.weight_scale_core.deleteWeightRecord
import uniffi.weight_scale_core.exportProfilePdf
import uniffi.weight_scale_core.initDatabase
import uniffi.weight_scale_core.insertWeightRecord
import uniffi.weight_scale_core.listProfiles
import uniffi.weight_scale_core.queryWeightRecords
import uniffi.weight_scale_core.upsertProfile
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class MainActivity : ComponentActivity() {
    private lateinit var dbPath: String
    private lateinit var bleManager: BleManager

    private var profiles by mutableStateOf<List<UserProfile>>(emptyList())
    private var activeProfile by mutableStateOf(
        UserProfile(
            id = 1L,
            name = "Default",
            heightCm = 175.0,
            age = 30u,
            gender = Gender.MALE,
            unit = DisplayUnit.KG,
        )
    )
    private var records by mutableStateOf<List<WeightRecord>>(emptyList())
    private var summaryStats by mutableStateOf<SummaryStats?>(null)
    private var selectedTimeframe by mutableStateOf(Timeframe.ALL)
    private var bannerMessage by mutableStateOf<String?>(null)
    private var isDarkTheme by mutableStateOf(false)

    private val blePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            if (results.values.all { it }) {
                bleManager.startScan(activeProfile)
            } else {
                bannerMessage = "Bluetooth permissions denied — enable them in Android Settings"
            }
        }

    // Zero-config Storage Access Framework backup (supports Google Drive, Downloads, SD card, etc.)
    private val backupDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/x-sqlite3")) { uri ->
            if (uri == null) return@registerForActivityResult
            lifecycleScope.launch {
                val res = BackupManager.backupDatabaseToUri(this@MainActivity, File(dbPath), uri)
                bannerMessage = res.fold(
                    onSuccess = { "$it (saved to selected location)" },
                    onFailure = { "Backup failed: ${it.message}" },
                )
            }
        }

    private val restoreDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            lifecycleScope.launch {
                val res = BackupManager.restoreDatabaseFromUri(this@MainActivity, uri, File(dbPath))
                res.fold(
                    onSuccess = { msg ->
                        withContext(Dispatchers.IO) {
                            initDatabase(dbPath)
                        }
                        ensureDefaultProfiles()
                        refreshRecords()
                        bannerMessage = msg
                    },
                    onFailure = { err ->
                        bannerMessage = "Restore failed: ${err.message}"
                    },
                )
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uiPrefs = getSharedPreferences("weight_scale_ui_prefs", MODE_PRIVATE)
        isDarkTheme = uiPrefs.getBoolean("is_dark_theme", false)
        applySystemBars(isDarkTheme)

        dbPath = File(filesDir, "weight_scale.db").absolutePath
        initDatabase(dbPath)
        ensureDefaultProfiles()

        bleManager = BleManager(this) { weightKg, rawUnit, impOhm, algId, hrBpm, devAddr ->
            lifecycleScope.launch(Dispatchers.IO) {
                val p = activeProfile
                val metrics = computeBodyMetrics(
                    weightKg = weightKg,
                    heightCm = p.heightCm,
                    age = p.age,
                    gender = p.gender,
                    impedanceOhm = impOhm,
                    algorithmId = algId,
                )
                insertWeightRecord(
                    dbPath = dbPath,
                    record = WeightRecord(
                        id = 0L,
                        profileId = p.id,
                        timestamp = Instant.now().toString(),
                        weightKg = metrics.weightKg,
                        rawUnit = rawUnit,
                        bmi = metrics.bmi,
                        impedanceOhm = metrics.impedanceOhm,
                        bodyFatPct = metrics.bodyFatPct,
                        musclePct = metrics.muscleRatePct,
                        boneMassKg = metrics.boneMassKg,
                        bodyWaterPct = metrics.bodyWaterPct,
                        heartRateBpm = hrBpm,
                        deviceAddress = devAddr,
                        notes = null,
                    ),
                )
                withContext(Dispatchers.Main) {
                    bannerMessage = "Saved ${"%.2f".format(metrics.weightKg)} kg (BMI ${"%.2f".format(metrics.bmi)})"
                    refreshRecords()
                }
            }
        }

        refreshRecords()

        setContent {
            val bleState by bleManager.state.collectAsState()
            WeightScaleApp(
                bleState = bleState,
                profiles = profiles,
                activeProfile = activeProfile,
                records = records,
                summaryStats = summaryStats,
                selectedTimeframe = selectedTimeframe,
                bannerMessage = bannerMessage,
                isDarkTheme = isDarkTheme,
                onToggleTheme = {
                    isDarkTheme = !isDarkTheme
                    uiPrefs.edit().putBoolean("is_dark_theme", isDarkTheme).apply()
                    applySystemBars(isDarkTheme)
                },
                onSelectTimeframe = { tf ->
                    selectedTimeframe = tf
                    refreshRecords()
                },
                onSelectProfile = { profile ->
                    activeProfile = profile
                    refreshRecords()
                },
                onCreateProfile = { name, heightCm, age, gender ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        val created = upsertProfile(dbPath, name, heightCm, age, gender, DisplayUnit.KG)
                        val updated = listProfiles(dbPath)
                        withContext(Dispatchers.Main) {
                            profiles = updated
                            activeProfile = created
                            bannerMessage = "Profile '${created.name}' ready"
                            refreshRecords()
                        }
                    }
                },
                onStartScan = {
                    if (bleManager.hasPermissions()) {
                        bleManager.startScan(activeProfile)
                    } else {
                        blePermissionLauncher.launch(BleManager.requiredPermissions())
                    }
                },
                onStopScan = { bleManager.stop() },
                onUnpairDevice = {
                    bleManager.clearPairedDevice()
                    bannerMessage = "Cleared paired scale — next scan discovers any compatible scale"
                },
                onDeleteRecord = { id ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        deleteWeightRecord(dbPath, id)
                        withContext(Dispatchers.Main) { refreshRecords() }
                    }
                },
                onExportPdf = { exportAndSharePdf() },
                onBackupDatabase = {
                    val filename = "body_weigh_backup_${LocalDate.now()}.db"
                    backupDocumentLauncher.launch(filename)
                },
                onRestoreDatabase = {
                    restoreDocumentLauncher.launch(arrayOf("*/*"))
                },
            )
        }
    }

    private fun applySystemBars(dark: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = if (dark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                )
            },
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                )
            },
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        bleManager.stop()
    }

    private fun ensureDefaultProfiles() {
        val existing = listProfiles(dbPath)
        if (existing.isEmpty()) {
            val created = upsertProfile(dbPath, "Default", 175.0, 30u, Gender.MALE, DisplayUnit.KG)
            profiles = listOf(created)
            activeProfile = created
        } else {
            profiles = existing
            activeProfile = existing.first()
        }
    }

    private fun refreshRecords() {
        val fromIso = selectedTimeframe.days?.let { days ->
            Instant.now().minus(days, ChronoUnit.DAYS).toString()
        }
        val rows = queryWeightRecords(dbPath, activeProfile.id, fromIso, null)
        records = rows
        summaryStats = computeSummaryStats(rows)
    }

    private fun exportAndSharePdf() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val outDir = File(cacheDir, "exports").apply { mkdirs() }
                val safeName = activeProfile.name.lowercase().replace(Regex("[^a-z0-9_-]"), "_")
                val exportStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                val tzOffsetMinutes = ZonedDateTime.now().offset.totalSeconds / 60
                val outFile = File(outDir, "body_weigh_${safeName}_${exportStamp}.pdf")
                exportProfilePdf(
                    dbPath = dbPath,
                    profileId = activeProfile.id,
                    profileName = activeProfile.name,
                    outputPath = outFile.absolutePath,
                    fromIso = null,
                    toIso = null,
                    tzOffsetMinutes = tzOffsetMinutes,
                )
                withContext(Dispatchers.Main) {
                    val uri = FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.fileprovider",
                        outFile,
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Share Body Weigh Report"))
                }
            } catch (exc: Exception) {
                withContext(Dispatchers.Main) {
                    bannerMessage = "PDF export failed: ${exc.message}"
                }
            }
        }
    }
}
