package com.example.weightscale.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weightscale.ble.BleUiState
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import uniffi.weight_scale_core.BodyMetrics
import uniffi.weight_scale_core.DisplayUnit
import uniffi.weight_scale_core.Gender
import uniffi.weight_scale_core.SummaryStats
import uniffi.weight_scale_core.UserProfile
import uniffi.weight_scale_core.WeightRecord
import uniffi.weight_scale_core.computeBodyMetrics

private val NeonBg = Color(0xFF090B10)
private val NeonCard = Color(0xFF111622)
private val NeonCyan = Color(0xFF00F5D4)
private val NeonPink = Color(0xFFFF2A85)

private val NeonColorScheme = darkColorScheme(
    primary = NeonCyan,
    secondary = NeonPink,
    background = NeonBg,
    surface = NeonCard,
    onBackground = Color.White,
    onSurface = Color.White,
)

enum class Timeframe(val label: String, val days: Long?) {
    WEEK("7D", 7),
    MONTH("30D", 30),
    YEAR("1Y", 365),
    ALL("All", null),
}

@Composable
fun WeightScaleTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NeonColorScheme, content = content)
}

@Composable
fun WeightScaleApp(
    bleState: BleUiState,
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    records: List<WeightRecord>,
    summaryStats: SummaryStats?,
    selectedTimeframe: Timeframe,
    bannerMessage: String?,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSelectProfile: (UserProfile) -> Unit,
    onCreateProfile: (name: String, heightCm: Double, age: UInt, gender: Gender) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onUnpairDevice: () -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onExportPdf: () -> Unit,
    onBackupDrive: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(0) }
    var showAddProfileDialog by remember { mutableStateOf(false) }

    WeightScaleTheme {
        Scaffold(
            containerColor = NeonBg,
            bottomBar = {
                NavigationBar(containerColor = NeonCard) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.MonitorWeight, contentDescription = "Dashboard") },
                        label = { Text("Dashboard") },
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.History, contentDescription = "History") },
                        label = { Text("History & Export") },
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NeonBg)
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                ProfileHeaderBar(
                    profiles = profiles,
                    activeProfile = activeProfile,
                    onSelectProfile = onSelectProfile,
                    onAddClick = { showAddProfileDialog = true },
                )

                if (!bannerMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = bannerMessage,
                        color = NeonCyan,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (selectedTab == 0) {
                    DashboardScreen(
                        bleState = bleState,
                        activeProfile = activeProfile,
                        records = records,
                        selectedTimeframe = selectedTimeframe,
                        onSelectTimeframe = onSelectTimeframe,
                        onStartScan = onStartScan,
                        onStopScan = onStopScan,
                        onUnpairDevice = onUnpairDevice,
                    )
                } else {
                    HistoryExportScreen(
                        records = records,
                        stats = summaryStats,
                        onDeleteRecord = onDeleteRecord,
                        onExportPdf = onExportPdf,
                        onBackupDrive = onBackupDrive,
                    )
                }
            }
        }

        if (showAddProfileDialog) {
            AddProfileDialog(
                onDismiss = { showAddProfileDialog = false },
                onSave = { name, height, age, gender ->
                    showAddProfileDialog = false
                    onCreateProfile(name, height, age, gender)
                },
            )
        }
    }
}

@Composable
private fun ProfileHeaderBar(
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    onSelectProfile: (UserProfile) -> Unit,
    onAddClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            profiles.forEach { profile ->
                FilterChip(
                    selected = profile.id == activeProfile.id,
                    onClick = { onSelectProfile(profile) },
                    label = { Text(profile.name) },
                )
            }
        }
        IconButton(onClick = onAddClick) {
            Icon(Icons.Default.Add, contentDescription = "Add profile", tint = NeonCyan)
        }
    }
}

@Composable
private fun DashboardScreen(
    bleState: BleUiState,
    activeProfile: UserProfile,
    records: List<WeightRecord>,
    selectedTimeframe: Timeframe,
    onSelectTimeframe: (Timeframe) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onUnpairDevice: () -> Unit,
) {
    val latestWeight = bleState.liveWeightKg ?: records.lastOrNull()?.weightKg
    val latestImp = bleState.impedanceOhm ?: records.lastOrNull()?.impedanceOhm
    val metrics: BodyMetrics? = remember(latestWeight, latestImp, activeProfile) {
        latestWeight?.let {
            computeBodyMetrics(
                weightKg = it,
                heightCm = activeProfile.heightCm,
                age = activeProfile.age,
                gender = activeProfile.gender,
                impedanceOhm = latestImp,
                algorithmId = bleState.algorithmId,
            )
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SSW526 // LOCAL-FIRST BLE",
                        color = NeonCyan,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.5.sp,
                    )
                    Text(
                        text = bleState.status,
                        color = NeonPink,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                if (bleState.pairedAddress != null) {
                    TextButton(onClick = onUnpairDevice) {
                        Text("Unpair", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NeonCard, RoundedCornerShape(20.dp))
                    .border(1.5.dp, NeonCyan, RoundedCornerShape(20.dp))
                    .padding(20.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = latestWeight?.let { "%.2f".format(it) } ?: "--.--",
                            color = Color.White,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "KG",
                            color = NeonCyan,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    if (metrics != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "BMI ${"%.2f".format(metrics.bmi)} (${metrics.bmiCategory})",
                            color = NeonCyan,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            MetricPill("Fat", metrics.bodyFatPct?.let { "${"%.1f".format(it)}%" } ?: "-")
                            MetricPill("Water", metrics.bodyWaterPct?.let { "${"%.1f".format(it)}%" } ?: "-")
                            MetricPill("Muscle", metrics.musclePct?.let { "${"%.1f".format(it)}%" } ?: "-")
                            MetricPill("BMR", "${metrics.bmrKcal}")
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = if (bleState.isScanning || bleState.isConnected) onStopScan else onStartScan,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, NeonCyan),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = NeonCyan.copy(alpha = 0.12f),
                        contentColor = NeonCyan,
                    ),
                ) {
                    Text(
                        text = if (bleState.isScanning || bleState.isConnected) "STOP BLE" else "SCAN SSW526",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NeonCard),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Weight Trend", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Timeframe.entries.forEach { tf ->
                                FilterChip(
                                    selected = selectedTimeframe == tf,
                                    onClick = { onSelectTimeframe(tf) },
                                    label = { Text(tf.label, fontSize = 11.sp) },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    WeightTrendChart(records = records)
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NeonCard, RoundedCornerShape(12.dp))
                    .border(1.dp, NeonPink.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Text("RAW BLE PACKET (0xFFB2)", color = NeonPink, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.height(4.dp))
                Text(bleState.rawHex, color = NeonCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.Gray, fontSize = 11.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun WeightTrendChart(records: List<WeightRecord>) {
    if (records.size < 2) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Log at least 2 weigh-ins to see trend chart",
                color = Color.Gray,
                fontSize = 13.sp,
            )
        }
        return
    }

    val modelProducer = remember { CartesianChartModelProducer() }
    val weights = remember(records) { records.map { it.weightKg } }

    LaunchedEffect(weights) {
        modelProducer.runTransaction {
            lineSeries {
                series(weights)
            }
        }
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(),
        ),
        modelProducer = modelProducer,
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
    )
}

@Composable
private fun HistoryExportScreen(
    records: List<WeightRecord>,
    stats: SummaryStats?,
    onDeleteRecord: (Long) -> Unit,
    onExportPdf: () -> Unit,
    onBackupDrive: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (stats != null) {
            Card(colors = CardDefaults.cardColors(containerColor = NeonCard), shape = RoundedCornerShape(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricPill("Entries", stats.count.toString())
                    MetricPill("Min", "${"%.1f".format(stats.minKg)} kg")
                    MetricPill("Max", "${"%.1f".format(stats.maxKg)} kg")
                    MetricPill("Avg", "${"%.1f".format(stats.avgKg)} kg")
                    val sign = if (stats.netChangeKg >= 0) "+" else ""
                    MetricPill("Net", "$sign${"%.1f".format(stats.netChangeKg)}")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onExportPdf,
                enabled = records.isNotEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export PDF")
            }
            OutlinedButton(
                onClick = onBackupDrive,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Drive Backup")
            }
        }

        if (records.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No weigh-ins logged yet for this profile.", color = Color.Gray)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(records.reversed(), key = { it.id }) { rec ->
                    Card(colors = CardDefaults.cardColors(containerColor = NeonCard)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "${"%.2f".format(rec.weightKg)} kg" +
                                        (rec.bmi?.let { "  •  BMI ${"%.2f".format(it)}" } ?: ""),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = rec.timestamp.take(19).replace('T', ' '),
                                    color = Color.Gray,
                                    fontSize = 12.sp,
                                )
                            }
                            IconButton(onClick = { onDeleteRecord(rec.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = NeonPink)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddProfileDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, heightCm: Double, age: UInt, gender: Gender) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("165") }
    var ageText by remember { mutableStateOf("28") }
    var gender by remember { mutableStateOf(Gender.FEMALE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add User Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it },
                    label = { Text("Height (cm)") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = ageText,
                    onValueChange = { ageText = it },
                    label = { Text("Age") },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = gender == Gender.MALE,
                        onClick = { gender = Gender.MALE },
                        label = { Text("Male") },
                    )
                    FilterChip(
                        selected = gender == Gender.FEMALE,
                        onClick = { gender = Gender.FEMALE },
                        label = { Text("Female") },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val h = heightText.toDoubleOrNull() ?: 170.0
                    val a = ageText.toUIntOrNull() ?: 30u
                    val n = name.trim().ifEmpty { if (gender == Gender.FEMALE) "Female" else "User" }
                    onSave(n, h, a, gender)
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
