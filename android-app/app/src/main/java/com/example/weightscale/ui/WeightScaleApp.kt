package com.example.weightscale.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import uniffi.weight_scale_core.Gender
import uniffi.weight_scale_core.MetricStatus
import uniffi.weight_scale_core.SummaryStats
import uniffi.weight_scale_core.UserProfile
import uniffi.weight_scale_core.WeightRecord
import uniffi.weight_scale_core.computeBodyMetrics
import kotlin.math.abs

// Brand & semantic accent colors
private val HeroBlueStart = Color(0xFF0E3BF7)
private val HeroBlueEnd = Color(0xFF061FA8)
private val AccentRed = Color(0xFFEF4444)
private val AccentIndigo = Color(0xFF3B82F6)
private val AccentIndigoLight = Color(0xFF1D4ED8)
private val AccentSky = Color(0xFF0EA5E9)
private val AccentEmerald = Color(0xFF16A34A)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentOrange = Color(0xFFF97316)
private val MacroProtein = Color(0xFF7C6CF6)
private val MacroCarbs = Color(0xFFF59E0B)
private val MacroFats = Color(0xFFF43F8E)

private data class AppColors(
    val isDark: Boolean,
    val pageBg: Color,
    val cardBg: Color,
    val tileBg: Color,
    val highlightTileBg: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentPrimary: Color,
)

private val LightAppColors = AppColors(
    isDark = false,
    pageBg = Color(0xFFF3F5FA),
    cardBg = Color(0xFFFFFFFF),
    tileBg = Color(0xFFF1F3F7),
    highlightTileBg = Color(0xFFECEFFE),
    borderSubtle = Color(0xFFE5EAF2),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF6B7280),
    accentPrimary = AccentIndigoLight,
)

private val DarkAppColors = AppColors(
    isDark = true,
    pageBg = Color(0xFF0B101B),
    cardBg = Color(0xFF151C2C),
    tileBg = Color(0xFF1E273B),
    highlightTileBg = Color(0xFF1E2B4D),
    borderSubtle = Color(0xFF28344E),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    accentPrimary = Color(0xFF60A5FA),
)

private val LocalAppColors = staticCompositionLocalOf { LightAppColors }

private val ScaleLightColorScheme = lightColorScheme(
    primary = HeroBlueStart,
    secondary = AccentIndigoLight,
    background = LightAppColors.pageBg,
    surface = LightAppColors.cardBg,
    onBackground = LightAppColors.textPrimary,
    onSurface = LightAppColors.textPrimary,
)

private val ScaleDarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    secondary = Color(0xFF38BDF8),
    background = DarkAppColors.pageBg,
    surface = DarkAppColors.cardBg,
    onBackground = DarkAppColors.textPrimary,
    onSurface = DarkAppColors.textPrimary,
)

/**
 * Dynamic visual palette derived from BMI and Visceral Fat Index, adapted for
 * both Light and Dark themes.
 */
private data class HealthZonePalette(
    val zoneLabel: String,
    val pageBg: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
)

private fun resolveHealthZonePalette(metrics: BodyMetrics?, isDark: Boolean): HealthZonePalette {
    if (metrics == null) {
        return HealthZonePalette(
            zoneLabel = "Awaiting Reading",
            pageBg = if (isDark) DarkAppColors.pageBg else LightAppColors.pageBg,
            heroStart = HeroBlueStart,
            heroMid = Color(0xFF143EEA),
            heroEnd = HeroBlueEnd,
        )
    }
    val bmi = metrics.bmi
    val vf = metrics.visceralFat
    return when {
        bmi >= 30.0 || vf >= 15.0 -> HealthZonePalette(
            zoneLabel = "High Risk · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF1D0D13) else Color(0xFFFFF1F2),
            heroStart = Color(0xFFDC2626),
            heroMid = Color(0xFFE11D48),
            heroEnd = Color(0xFF9F1239),
        )
        bmi >= 25.0 || vf >= 10.0 -> HealthZonePalette(
            zoneLabel = "Elevated · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF1B1409) else Color(0xFFFFF8EB),
            heroStart = Color(0xFFD97706),
            heroMid = Color(0xFFEA580C),
            heroEnd = Color(0xFFC2410C),
        )
        bmi < 18.5 -> HealthZonePalette(
            zoneLabel = "Underweight · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF0A1626) else Color(0xFFEFF6FF),
            heroStart = Color(0xFF0284C7),
            heroMid = Color(0xFF2563EB),
            heroEnd = Color(0xFF1D4ED8),
        )
        else -> HealthZonePalette(
            zoneLabel = "Healthy Zone · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF071A15) else Color(0xFFEEF9F4),
            heroStart = Color(0xFF059669),
            heroMid = Color(0xFF0D9488),
            heroEnd = Color(0xFF047857),
        )
    }
}

enum class Timeframe(val label: String, val days: Long?) {
    WEEK("7D", 7),
    MONTH("30D", 30),
    YEAR("1Y", 365),
    ALL("All", null),
}

@Composable
fun WeightScaleTheme(
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    val appColors = if (isDark) DarkAppColors else LightAppColors
    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = if (isDark) ScaleDarkColorScheme else ScaleLightColorScheme,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightScaleApp(
    bleState: BleUiState,
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    records: List<WeightRecord>,
    summaryStats: SummaryStats?,
    selectedTimeframe: Timeframe,
    bannerMessage: String?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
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
    var showMethodologyDialog by remember { mutableStateOf(false) }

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

    val targetPalette = remember(metrics, isDarkTheme) {
        resolveHealthZonePalette(metrics, isDarkTheme)
    }
    val basePageBg = if (isDarkTheme) DarkAppColors.pageBg else LightAppColors.pageBg

    val animatedPageBg by animateColorAsState(
        targetValue = if (selectedTab == 0) targetPalette.pageBg else basePageBg,
        animationSpec = tween(durationMillis = 450),
        label = "dynamicPageBg",
    )
    val animatedHeroStart by animateColorAsState(
        targetValue = targetPalette.heroStart,
        animationSpec = tween(durationMillis = 450),
        label = "heroStart",
    )
    val animatedHeroMid by animateColorAsState(
        targetValue = targetPalette.heroMid,
        animationSpec = tween(durationMillis = 450),
        label = "heroMid",
    )
    val animatedHeroEnd by animateColorAsState(
        targetValue = targetPalette.heroEnd,
        animationSpec = tween(durationMillis = 450),
        label = "heroEnd",
    )

    WeightScaleTheme(isDark = isDarkTheme) {
        val colors = LocalAppColors.current
        Scaffold(
            containerColor = animatedPageBg,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (selectedTab == 0) "Body Composition" else "Trends & History",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp,
                            color = colors.textPrimary,
                        )
                    },
                    actions = {
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to Light Theme" else "Switch to Dark Theme",
                                tint = colors.textPrimary,
                            )
                        }
                        IconButton(onClick = { showAddProfileDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add profile", tint = colors.textPrimary)
                        }
                        IconButton(
                            onClick = onExportPdf,
                            enabled = records.isNotEmpty(),
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "Share PDF Report",
                                tint = if (records.isNotEmpty()) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.cardBg),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = colors.cardBg) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.MonitorWeight, contentDescription = "Composition") },
                        label = { Text("Composition") },
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = "Trends & History") },
                        label = { Text("Trends & History") },
                    )
                }
            },
        ) { innerPadding ->
            if (selectedTab == 0) {
                BodyCompositionScreen(
                    modifier = Modifier.padding(innerPadding),
                    bleState = bleState,
                    profiles = profiles,
                    activeProfile = activeProfile,
                    metrics = metrics,
                    bannerMessage = bannerMessage,
                    pageBg = animatedPageBg,
                    heroColors = listOf(animatedHeroStart, animatedHeroMid, animatedHeroEnd),
                    zoneLabel = targetPalette.zoneLabel,
                    onSelectProfile = onSelectProfile,
                    onStartScan = onStartScan,
                    onStopScan = onStopScan,
                    onUnpairDevice = onUnpairDevice,
                    onOpenMethodology = { showMethodologyDialog = true },
                )
            } else {
                TrendsHistoryScreen(
                    modifier = Modifier.padding(innerPadding),
                    bleState = bleState,
                    records = records,
                    stats = summaryStats,
                    selectedTimeframe = selectedTimeframe,
                    bannerMessage = bannerMessage,
                    pageBg = animatedPageBg,
                    onSelectTimeframe = onSelectTimeframe,
                    onDeleteRecord = onDeleteRecord,
                    onExportPdf = onExportPdf,
                    onBackupDrive = onBackupDrive,
                )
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

        if (showMethodologyDialog) {
            MethodologyDialog(onDismiss = { showMethodologyDialog = false })
        }
    }
}

@Composable
private fun BodyCompositionScreen(
    modifier: Modifier = Modifier,
    bleState: BleUiState,
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    metrics: BodyMetrics?,
    bannerMessage: String?,
    pageBg: Color,
    heroColors: List<Color>,
    zoneLabel: String,
    onSelectProfile: (UserProfile) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onUnpairDevice: () -> Unit,
    onOpenMethodology: () -> Unit,
) {
    val colors = LocalAppColors.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(modifier = Modifier.height(2.dp)) }

        if (profiles.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    profiles.forEach { profile ->
                        FilterChip(
                            selected = profile.id == activeProfile.id,
                            onClick = { onSelectProfile(profile) },
                            label = { Text(profile.name) },
                        )
                    }
                }
            }
        }

        // 1. Dynamic Gradient Profile Hero Banner (tinted by BMI & Visceral Fat)
        item {
            ProfileHeroBanner(
                profile = activeProfile,
                heroColors = heroColors,
                zoneLabel = zoneLabel,
            )
        }

        // Compact BLE Connection & Scan Control Card
        item {
            BleControlCard(
                bleState = bleState,
                bannerMessage = bannerMessage,
                onStartScan = onStartScan,
                onStopScan = onStopScan,
                onUnpairDevice = onUnpairDevice,
            )
        }

        if (metrics == null) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No reading yet for ${activeProfile.name}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap Scan and step barefoot onto the scale to view your full body composition.",
                            fontSize = 13.sp,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        } else {
            item { OverviewSummaryCard(metrics = metrics) }
            item { BodyFatSectionCard(metrics = metrics) }
            item { MuscleAndBoneSectionCard(metrics = metrics) }
            item { WaterAndProteinSectionCard(metrics = metrics) }
            item { MetabolismSectionCard(metrics = metrics) }
            item { GoalSectionCard(metrics = metrics) }
            item { DailyNutritionSectionCard(metrics = metrics) }
        }

        item { HowWeMeasureCard(onClick = onOpenMethodology) }
        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun ProfileHeroBanner(
    profile: UserProfile,
    heroColors: List<Color>,
    zoneLabel: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(colors = heroColors)),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(size.width * 0.78f, size.height * 0.92f)
            listOf(90f, 155f, 220f).forEach { r ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 24f),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Body Composition",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Based on ${profile.name}'s profile info",
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 12.5.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = zoneLabel,
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroStatColumn(value = profile.age.toString(), label = "Age")
                HeroStatColumn(value = "%.1f".format(profile.heightCm), label = "Height (cms)")
                HeroStatColumn(
                    value = if (profile.gender == Gender.FEMALE) "FEMALE" else "MALE",
                    label = "Gender",
                )
            }
        }
    }
}

@Composable
private fun HeroStatColumn(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.80f),
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun BleControlCard(
    bleState: BleUiState,
    bannerMessage: String?,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onUnpairDevice: () -> Unit,
) {
    val colors = LocalAppColors.current
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.highlightTileBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Bluetooth,
                        contentDescription = null,
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = bleState.pairedName ?: "BLE Scale (SSW526)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = bannerMessage ?: bleState.status,
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bleState.pairedAddress != null && !bleState.isConnected) {
                    TextButton(onClick = onUnpairDevice) {
                        Text("Unpair", fontSize = 12.sp, color = colors.textSecondary)
                    }
                }
                Button(
                    onClick = if (bleState.isScanning || bleState.isConnected) onStopScan else onStartScan,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (bleState.isScanning || bleState.isConnected) AccentRed else HeroBlueStart,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        text = if (bleState.isScanning || bleState.isConnected) "Stop" else "Scan",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewSummaryCard(metrics: BodyMetrics) {
    val colors = LocalAppColors.current
    val scoreColor = when {
        metrics.bodyScore >= 85u -> AccentEmerald
        metrics.bodyScore >= 75u -> AccentSky
        metrics.bodyScore >= 65u -> AccentAmber
        else -> AccentOrange
    }
    val ageDeltaText = when {
        metrics.bodyAgeDelta > 0 -> "${metrics.bodyAgeDelta}y older"
        metrics.bodyAgeDelta < 0 -> "${abs(metrics.bodyAgeDelta)}y younger"
        else -> "Matches age"
    }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Weight", color = colors.textSecondary, fontSize = 12.5.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "%.2f".format(metrics.weightKg),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Kg",
                        fontSize = 14.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(54.dp)
                    .background(colors.borderSubtle),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp),
            ) {
                Text("Body Score", color = colors.textSecondary, fontSize = 12.5.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = metrics.bodyScore.toString(),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = scoreColor,
                    )
                    Text(
                        text = " /100",
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                Text(
                    text = metrics.bodyScoreLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = scoreColor,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        MetricGridRow(
            listOf(
                TileSpec(title = "BMI", value = "%.2f".format(metrics.bmi)),
                TileSpec(title = "Obesity", value = metrics.obesityClass),
                TileSpec(title = "Body Age", value = metrics.bodyAge.toString(), subtext = ageDeltaText),
            ),
        )
    }
}

@Composable
private fun BodyFatSectionCard(metrics: BodyMetrics) {
    SectionCard {
        SectionHeader(
            accentColor = AccentRed,
            title = "Body Fat",
            subtitle = "Where your extra weight sits",
        )
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Body Fat",
                    value = "%.2f".format(metrics.bodyFatPct),
                    unit = "%",
                    status = metrics.bodyFatStatus,
                ),
                TileSpec(
                    title = "Fat Mass",
                    value = "%.2f".format(metrics.fatMassKg),
                    unit = "kg",
                    status = metrics.fatMassStatus,
                ),
                TileSpec(
                    title = "Subcutaneous Fat",
                    value = "%.2f".format(metrics.subcutaneousFatPct),
                    unit = "%",
                    status = metrics.subcutaneousFatStatus,
                ),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Visceral Fat",
                    value = "%.2f".format(metrics.visceralFat),
                    status = metrics.visceralFatStatus,
                ),
                TileSpec(
                    title = "Obesity Level",
                    value = metrics.obesityLevel,
                ),
                null,
            ),
        )
    }
}

@Composable
private fun MuscleAndBoneSectionCard(metrics: BodyMetrics) {
    SectionCard {
        SectionHeader(
            accentColor = AccentIndigo,
            title = "Muscle & Bone",
            subtitle = "Strength and frame",
        )
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Muscle Mass",
                    value = "%.2f".format(metrics.muscleMassKg),
                    unit = "kg",
                    status = metrics.muscleMassStatus,
                ),
                TileSpec(
                    title = "Muscle Rate",
                    value = "%.2f".format(metrics.muscleRatePct),
                    unit = "%",
                ),
                TileSpec(
                    title = "Skeletal Muscle",
                    value = "%.2f".format(metrics.skeletalMusclePct),
                    unit = "%",
                ),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Skeletal Muscle Mass",
                    value = "%.2f".format(metrics.skeletalMuscleMassKg),
                    unit = "kg",
                    status = metrics.skeletalMuscleStatus,
                ),
                TileSpec(
                    title = "Bone Mass",
                    value = "%.2f".format(metrics.boneMassKg),
                    unit = "kg",
                    status = metrics.boneMassStatus,
                ),
                TileSpec(
                    title = "Weight Without Fat",
                    value = "%.2f".format(metrics.weightWithoutFatKg),
                    unit = "kg",
                ),
            ),
        )
    }
}

@Composable
private fun WaterAndProteinSectionCard(metrics: BodyMetrics) {
    SectionCard {
        SectionHeader(
            accentColor = AccentSky,
            title = "Water & Protein",
            subtitle = "Hydration and building blocks",
        )
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Body Water",
                    value = "%.2f".format(metrics.bodyWaterPct),
                    unit = "%",
                    status = metrics.bodyWaterStatus,
                ),
                TileSpec(
                    title = "Water Weight",
                    value = "%.2f".format(metrics.waterWeightKg),
                    unit = "kg",
                    status = metrics.waterWeightStatus,
                ),
                TileSpec(
                    title = "Protein Mass",
                    value = "%.2f".format(metrics.proteinMassKg),
                    unit = "kg",
                    status = metrics.proteinMassStatus,
                ),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Protein",
                    value = "%.2f".format(metrics.proteinPct),
                    unit = "%",
                    status = metrics.proteinStatus,
                ),
                null,
                null,
            ),
        )
    }
}

@Composable
private fun MetabolismSectionCard(metrics: BodyMetrics) {
    SectionCard {
        SectionHeader(
            accentColor = AccentEmerald,
            title = "Metabolism",
            subtitle = "Energy and ideal weight",
        )
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "BMR",
                    value = "%.2f".format(metrics.bmrKcal),
                    unit = "kcal",
                    status = metrics.bmrStatus,
                ),
                TileSpec(
                    title = "Ideal Body Weight",
                    value = "%.2f".format(metrics.idealBodyWeightKg),
                    unit = "kg",
                ),
            ),
        )
    }
}

@Composable
private fun GoalSectionCard(metrics: BodyMetrics) {
    val colors = LocalAppColors.current

    fun controlSubtext(v: Double): String = when {
        v < -0.05 -> "to lose"
        v > 0.05 -> "to gain"
        else -> "on target"
    }

    fun formatSigned(v: Double): String = when {
        v > 0.05 -> "+%.1f".format(v)
        v < -0.05 -> "%.1f".format(v)
        else -> "0.0"
    }

    SectionCard {
        SectionHeader(
            accentColor = colors.accentPrimary,
            title = "Your Goal",
            subtitle = "to reach your standard body",
        )
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Recommended Target Weight",
                    value = "%.1f".format(metrics.recommendedTargetWeightKg),
                    unit = "kg",
                    background = colors.highlightTileBg,
                    valueColor = colors.accentPrimary,
                ),
                TileSpec(
                    title = "Weight Control",
                    value = formatSigned(metrics.weightControlKg),
                    unit = "kg",
                    valueColor = if (abs(metrics.weightControlKg) > 0.05) AccentOrange else colors.textPrimary,
                    subtext = controlSubtext(metrics.weightControlKg),
                ),
                TileSpec(
                    title = "Fat Control",
                    value = formatSigned(metrics.fatControlKg),
                    unit = "kg",
                    valueColor = if (abs(metrics.fatControlKg) > 0.05) AccentOrange else colors.textPrimary,
                    subtext = controlSubtext(metrics.fatControlKg),
                ),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Muscle Control",
                    value = formatSigned(metrics.muscleControlKg),
                    unit = "kg",
                    valueColor = if (metrics.muscleControlKg > 0.05) colors.accentPrimary else colors.textPrimary,
                    subtext = controlSubtext(metrics.muscleControlKg),
                ),
                null,
                null,
            ),
        )
    }
}

@Composable
private fun DailyNutritionSectionCard(metrics: BodyMetrics) {
    val pCal = (metrics.proteinGDay * 4u).toFloat().coerceAtLeast(1f)
    val cCal = (metrics.carbsGDay * 4u).toFloat().coerceAtLeast(1f)
    val fCal = (metrics.fatsGDay * 9u).toFloat().coerceAtLeast(1f)

    SectionCard {
        SectionHeader(
            accentColor = AccentAmber,
            title = "Daily Nutrition",
            subtitle = "≈ ${metrics.dailyCaloriesKcal} kcal/day",
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
        ) {
            Box(modifier = Modifier.weight(pCal).fillMaxSize().background(MacroProtein))
            Box(modifier = Modifier.weight(cCal).fillMaxSize().background(MacroCarbs))
            Box(modifier = Modifier.weight(fCal).fillMaxSize().background(MacroFats))
        }

        Spacer(modifier = Modifier.height(12.dp))

        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Protein",
                    value = metrics.proteinGDay.toString(),
                    unit = "g/day",
                    valueColor = MacroProtein,
                ),
                TileSpec(
                    title = "Carbs",
                    value = metrics.carbsGDay.toString(),
                    unit = "g/day",
                    valueColor = MacroCarbs,
                ),
                TileSpec(
                    title = "Fats",
                    value = metrics.fatsGDay.toString(),
                    unit = "g/day",
                    valueColor = MacroFats,
                ),
            ),
        )
    }
}

@Composable
private fun HowWeMeasureCard(onClick: () -> Unit) {
    val colors = LocalAppColors.current
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(colors.highlightTileBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Straighten,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = "How do we measure?",
                    color = colors.accentPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Learn how body composition metrics are calculated & view scientific references",
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                )
            }
        }
    }
}

private data class TileSpec(
    val title: String,
    val value: String,
    val unit: String? = null,
    val status: MetricStatus? = null,
    val subtext: String? = null,
    val background: Color? = null,
    val valueColor: Color? = null,
)

@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        border = BorderStroke(1.dp, colors.borderSubtle),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun SectionHeader(
    accentColor: Color,
    title: String,
    subtitle: String,
) {
    val colors = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
        )
        Text(
            text = "  ·  $subtitle",
            fontSize = 12.5.sp,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun MetricGridRow(tiles: List<TileSpec?>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tiles.forEach { spec ->
            if (spec == null) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                MetricTile(spec = spec, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MetricTile(spec: TileSpec, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(spec.background ?: colors.tileBg)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(
            text = spec.title,
            fontSize = 11.5.sp,
            color = colors.textSecondary,
            lineHeight = 14.sp,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = spec.value,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
                color = spec.valueColor ?: colors.textPrimary,
            )
            if (!spec.unit.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = spec.unit,
                    fontSize = 11.5.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
        }
        if (spec.status != null) {
            Spacer(modifier = Modifier.height(6.dp))
            StatusBadge(status = spec.status)
        } else if (!spec.subtext.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = spec.subtext,
                fontSize = 11.5.sp,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun StatusBadge(status: MetricStatus) {
    val (label, color) = when (status) {
        MetricStatus.EXCELLENT -> "Excellent" to AccentEmerald
        MetricStatus.STANDARD -> "Standard" to AccentEmerald
        MetricStatus.LOW -> "Low" to AccentSky
        MetricStatus.HIGH -> "High" to AccentRed
        MetricStatus.OBESE -> "Obese" to AccentRed
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = color,
        )
    }
}

@Composable
private fun TrendsHistoryScreen(
    modifier: Modifier = Modifier,
    bleState: BleUiState,
    records: List<WeightRecord>,
    stats: SummaryStats?,
    selectedTimeframe: Timeframe,
    bannerMessage: String?,
    pageBg: Color,
    onSelectTimeframe: (Timeframe) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onExportPdf: () -> Unit,
    onBackupDrive: () -> Unit,
) {
    val colors = LocalAppColors.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(modifier = Modifier.height(2.dp)) }

        if (!bannerMessage.isNullOrBlank()) {
            item {
                Text(
                    text = bannerMessage,
                    color = colors.accentPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Weight Trend", fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = colors.textPrimary)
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

        if (stats != null) {
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SummaryStatItem("Entries", stats.count.toString())
                        SummaryStatItem("Min", "%.1f kg".format(stats.minKg))
                        SummaryStatItem("Max", "%.1f kg".format(stats.maxKg))
                        SummaryStatItem("Avg", "%.1f kg".format(stats.avgKg))
                        val sign = if (stats.netChangeKg >= 0) "+" else ""
                        SummaryStatItem("Net", "$sign%.1f".format(stats.netChangeKg))
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onExportPdf,
                    enabled = records.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export PDF")
                }
                OutlinedButton(
                    onClick = onBackupDrive,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Drive Backup")
                }
            }
        }

        item {
            SectionCard {
                Text("RAW BLE PACKET (0xFFB2)", color = colors.textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.height(4.dp))
                Text(bleState.rawHex, color = colors.accentPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }

        if (records.isEmpty()) {
            item {
                SectionCard {
                    Text("No weigh-ins logged yet for this profile.", color = colors.textSecondary, fontSize = 13.5.sp)
                }
            }
        } else {
            items(records.reversed(), key = { it.id }) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "%.2f kg".format(rec.weightKg) +
                                    (rec.bmi?.let { "  ·  BMI %.2f".format(it) } ?: "") +
                                    (rec.bodyFatPct?.let { "  ·  Fat %.1f%%".format(it) } ?: ""),
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                            )
                            Text(
                                text = rec.timestamp.take(19).replace('T', ' '),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        IconButton(onClick = { onDeleteRecord(rec.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AccentRed)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun SummaryStatItem(label: String, value: String) {
    val colors = LocalAppColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = colors.textSecondary, fontSize = 11.sp)
        Text(value, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
    }
}

@Composable
private fun WeightTrendChart(records: List<WeightRecord>) {
    val colors = LocalAppColors.current
    if (records.size < 2) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Log at least 2 weigh-ins to see trend chart",
                color = colors.textSecondary,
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
private fun MethodologyDialog(onDismiss: () -> Unit) {
    val colors = LocalAppColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How Metrics Are Calculated", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "All calculations run locally on-device in Rust using peer-reviewed clinical & exercise-physiology equations:",
                    fontSize = 12.5.sp,
                    color = colors.textSecondary,
                )
                ReferenceItem("BMI & Obesity Class", "Weight (kg) / Height (m)² — WHO (2000) Technical Report 894.")
                ReferenceItem("Body Fat % & Cutoffs", "WLA07 BIA regression when impedance (0xD6) is received, or Deurenberg et al. (1991, Br J Nutr) fallback. Age/sex thresholds per Gallagher et al. (2000, AJCN).")
                ReferenceItem("4-Compartment Partition", "Weight = Fat + Water + Protein + Bone Mineral (Wang et al., 1992, AJCN). Fat-Free Mass = Weight − Fat Mass.")
                ReferenceItem("Skeletal Muscle Mass", "Janssen et al. (2000, J Appl Physiol) BIA resistance equation validated against whole-body MRI (r² = 0.86).")
                ReferenceItem("Body Water (TBW)", "WLA07 BIA hydration or Watson et al. (1980, AJCN) bounded to physiological FFM hydration (Pace & Rathbun, 1945).")
                ReferenceItem("BMR", "Katch-McArdle (1996): 370 + 21.6 × FFM, benchmarked against Mifflin-St Jeor (1990, AJCN).")
                ReferenceItem("Ideal & Target Weight", "BMI-anchored IBW (Peterson et al., 2016, AJCN) & lean-mass-preserving target weight.")
                ReferenceItem("Daily Nutrition Macros", "Balanced split (~21% Protein, ~49% Carbs, ~30% Fats) within Institute of Medicine (2005) AMDR guidelines.")
                Text(
                    "Note: Consumer BIA scales are designed for personal trend tracking and are not a substitute for clinical DEXA/MRI diagnosis.",
                    fontSize = 11.5.sp,
                    color = colors.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun ReferenceItem(title: String, detail: String) {
    val colors = LocalAppColors.current
    Column {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.textPrimary)
        Text(detail, fontSize = 12.sp, color = colors.textSecondary)
    }
}

@Composable
private fun AddProfileDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, heightCm: Double, age: UInt, gender: Gender) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("155.0") }
    var ageText by remember { mutableStateOf("49") }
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
                    val h = heightText.toDoubleOrNull() ?: 165.0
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
