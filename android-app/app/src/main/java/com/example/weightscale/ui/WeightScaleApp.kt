package com.example.weightscale.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weightscale.R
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

// iOS HIG semantic typography scale (Large Title 34sp -> Caption 11.5sp, >=1.3x line height, Dynamic Type scaling)
private val BodyWeighTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
)

// iOS HIG grouped-surface semantic palette (WCAG >= 4.5:1 in both Light & Dark modes)
private data class HigColors(
    val isDark: Boolean,
    val systemGroupedBg: Color,
    val secondaryGroupedBg: Color,
    val tertiaryGroupedBg: Color,
    val segmentedTrackBg: Color,
    val highlightFill: Color,
    val separator: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tint: Color,
    val systemRed: Color,
    val systemGreen: Color,
    val systemOrange: Color,
    val systemSky: Color,
    val macroProtein: Color,
    val macroCarbs: Color,
    val macroFats: Color,
)

private val LightHigColors = HigColors(
    isDark = false,
    systemGroupedBg = Color(0xFFF2F2F7),
    secondaryGroupedBg = Color(0xFFFFFFFF),
    tertiaryGroupedBg = Color(0xFFF2F2F7),
    segmentedTrackBg = Color(0xFFE5E5EA),
    highlightFill = Color(0xFFE8F1FF),
    separator = Color(0x263C3C43),
    label = Color(0xFF000000),
    secondaryLabel = Color(0xB33C3C43),
    tint = Color(0xFF007AFF),
    systemRed = Color(0xFFD70015),
    systemGreen = Color(0xFF15803D),
    systemOrange = Color(0xFFC25E00),
    systemSky = Color(0xFF0369A1),
    macroProtein = Color(0xFF5B4CE6),
    macroCarbs = Color(0xFFB45309),
    macroFats = Color(0xFFBE185D),
)

private val DarkHigColors = HigColors(
    isDark = true,
    systemGroupedBg = Color(0xFF000000),
    secondaryGroupedBg = Color(0xFF1C1C1E),
    tertiaryGroupedBg = Color(0xFF2C2C2E),
    segmentedTrackBg = Color(0xFF1C1C1E),
    highlightFill = Color(0xFF1A2D4A),
    separator = Color(0x66545458),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0xB8EBEBF5),
    tint = Color(0xFF0A84FF),
    systemRed = Color(0xFFFF453A),
    systemGreen = Color(0xFF30D158),
    systemOrange = Color(0xFFFF9F0A),
    systemSky = Color(0xFF64D2FF),
    macroProtein = Color(0xFF9F94FF),
    macroCarbs = Color(0xFFFFB340),
    macroFats = Color(0xFFFF649E),
)

private val LocalHigColors = staticCompositionLocalOf { LightHigColors }

private val HigLightColorScheme = lightColorScheme(
    primary = LightHigColors.tint,
    secondary = LightHigColors.systemSky,
    background = LightHigColors.systemGroupedBg,
    surface = LightHigColors.secondaryGroupedBg,
    onBackground = LightHigColors.label,
    onSurface = LightHigColors.label,
    error = LightHigColors.systemRed,
)

private val HigDarkColorScheme = darkColorScheme(
    primary = DarkHigColors.tint,
    secondary = DarkHigColors.systemSky,
    background = DarkHigColors.systemGroupedBg,
    surface = DarkHigColors.secondaryGroupedBg,
    onBackground = DarkHigColors.label,
    onSurface = DarkHigColors.label,
    error = DarkHigColors.systemRed,
)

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
            zoneLabel = "Ready to Measure",
            pageBg = if (isDark) DarkHigColors.systemGroupedBg else LightHigColors.systemGroupedBg,
            heroStart = Color(0xFF0066CC),
            heroMid = Color(0xFF007AFF),
            heroEnd = Color(0xFF004B99),
        )
    }
    val bmi = metrics.bmi
    val vf = metrics.visceralFat
    return when {
        bmi >= 30.0 || vf >= 15.0 -> HealthZonePalette(
            zoneLabel = "High Risk · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF1A0B0F) else Color(0xFFFFF2F3),
            heroStart = Color(0xFFC81E3A),
            heroMid = Color(0xFFDC2626),
            heroEnd = Color(0xFF991B1B),
        )
        bmi >= 25.0 || vf >= 10.0 -> HealthZonePalette(
            zoneLabel = "Elevated · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF181207) else Color(0xFFFFF8EC),
            heroStart = Color(0xFFC25E00),
            heroMid = Color(0xFFD97706),
            heroEnd = Color(0xFF9A3412),
        )
        bmi < 18.5 -> HealthZonePalette(
            zoneLabel = "Underweight · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF081424) else Color(0xFFEFF6FF),
            heroStart = Color(0xFF0369A1),
            heroMid = Color(0xFF0284C7),
            heroEnd = Color(0xFF1D4ED8),
        )
        else -> HealthZonePalette(
            zoneLabel = "Healthy Zone · BMI ${"%.1f".format(bmi)} · VF ${"%.1f".format(vf)}",
            pageBg = if (isDark) Color(0xFF061712) else Color(0xFFEEF9F3),
            heroStart = Color(0xFF047857),
            heroMid = Color(0xFF059669),
            heroEnd = Color(0xFF0F766E),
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
    val higColors = if (isDark) DarkHigColors else LightHigColors
    CompositionLocalProvider(LocalHigColors provides higColors) {
        MaterialTheme(
            colorScheme = if (isDark) HigDarkColorScheme else HigLightColorScheme,
            typography = BodyWeighTypography,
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
    onBackupDatabase: () -> Unit,
    onRestoreDatabase: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var selectedTab by remember { mutableStateOf(0) }
    var showAddProfileSheet by remember { mutableStateOf(false) }
    var showMethodologySheet by remember { mutableStateOf(false) }
    var recordPendingDelete by remember { mutableStateOf<WeightRecord?>(null) }
    var showUnpairConfirm by remember { mutableStateOf(false) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var dismissedBanner by remember(bannerMessage) { mutableStateOf(false) }

    // iOS collapsing Large Navigation Title
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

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
    val basePageBg = if (isDarkTheme) DarkHigColors.systemGroupedBg else LightHigColors.systemGroupedBg

    val animatedPageBg by animateColorAsState(
        targetValue = if (selectedTab == 0) targetPalette.pageBg else basePageBg,
        animationSpec = tween(durationMillis = 420),
        label = "dynamicPageBg",
    )
    val animatedHeroStart by animateColorAsState(
        targetValue = targetPalette.heroStart,
        animationSpec = tween(durationMillis = 420),
        label = "heroStart",
    )
    val animatedHeroMid by animateColorAsState(
        targetValue = targetPalette.heroMid,
        animationSpec = tween(durationMillis = 420),
        label = "heroMid",
    )
    val animatedHeroEnd by animateColorAsState(
        targetValue = targetPalette.heroEnd,
        animationSpec = tween(durationMillis = 420),
        label = "heroEnd",
    )

    val visibleBanner = if (dismissedBanner) null else bannerMessage

    WeightScaleTheme(isDark = isDarkTheme) {
        val colors = LocalHigColors.current
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = animatedPageBg,
            topBar = {
                LargeTopAppBar(
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        Box(
                            modifier = Modifier
                                .padding(start = 14.dp)
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.body_weigh_app_icon),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = if (selectedTab == 0) "Summary" else "Trends",
                            fontWeight = FontWeight.Bold,
                            color = colors.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleTheme()
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to Light Appearance" else "Switch to Dark Appearance",
                                tint = colors.tint,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showAddProfileSheet = true
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add user profile",
                                tint = colors.tint,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExportPdf()
                            },
                            enabled = records.isNotEmpty(),
                            modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Export and share PDF report",
                                tint = if (records.isNotEmpty()) colors.tint else colors.secondaryLabel.copy(alpha = 0.35f),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.largeTopAppBarColors(
                        containerColor = animatedPageBg,
                        scrolledContainerColor = colors.secondaryGroupedBg.copy(alpha = 0.94f),
                        titleContentColor = colors.label,
                    ),
                )
            },
            bottomBar = {
                IosTabBar(
                    selectedTab = selectedTab,
                    onSelectTab = { idx ->
                        if (selectedTab != idx) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTab = idx
                        }
                    },
                )
            },
        ) { innerPadding ->
            if (selectedTab == 0) {
                BodyCompositionScreen(
                    modifier = Modifier.padding(innerPadding),
                    bleState = bleState,
                    profiles = profiles,
                    activeProfile = activeProfile,
                    metrics = metrics,
                    bannerMessage = visibleBanner,
                    onDismissBanner = { dismissedBanner = true },
                    pageBg = animatedPageBg,
                    heroColors = listOf(animatedHeroStart, animatedHeroMid, animatedHeroEnd),
                    zoneLabel = targetPalette.zoneLabel,
                    onSelectProfile = { p ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectProfile(p)
                    },
                    onStartScan = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onStartScan()
                    },
                    onStopScan = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onStopScan()
                    },
                    onRequestUnpair = { showUnpairConfirm = true },
                    onOpenMethodology = { showMethodologySheet = true },
                )
            } else {
                TrendsHistoryScreen(
                    modifier = Modifier.padding(innerPadding),
                    bleState = bleState,
                    records = records,
                    stats = summaryStats,
                    selectedTimeframe = selectedTimeframe,
                    bannerMessage = visibleBanner,
                    onDismissBanner = { dismissedBanner = true },
                    pageBg = animatedPageBg,
                    onSelectTimeframe = { tf ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTimeframe(tf)
                    },
                    onRequestDeleteRecord = { rec -> recordPendingDelete = rec },
                    onExportPdf = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExportPdf()
                    },
                    onBackupDatabase = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBackupDatabase()
                    },
                    onRequestRestoreDatabase = { showRestoreConfirm = true },
                )
            }
        }

        if (showAddProfileSheet) {
            AddProfileModalSheet(
                onDismiss = { showAddProfileSheet = false },
                onSave = { name, height, age, gender ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    showAddProfileSheet = false
                    onCreateProfile(name, height, age, gender)
                },
            )
        }

        if (showMethodologySheet) {
            MethodologyModalSheet(onDismiss = { showMethodologySheet = false })
        }

        recordPendingDelete?.let { rec ->
            val tsShort = rec.timestamp.take(16).replace('T', ' ')
            AlertDialog(
                onDismissRequest = { recordPendingDelete = null },
                title = { Text("Delete Reading?", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Text(
                        text = "Remove the %.2f kg reading recorded on %s? This cannot be undone.".format(
                            rec.weightKg,
                            tsShort,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val id = rec.id
                            recordPendingDelete = null
                            onDeleteRecord(id)
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.systemRed),
                    ) {
                        Text("Delete", style = MaterialTheme.typography.labelLarge)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { recordPendingDelete = null }) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
        }

        if (showRestoreConfirm) {
            AlertDialog(
                onDismissRequest = { showRestoreConfirm = false },
                title = { Text("Restore Database Backup?", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Text(
                        text = "Select a Body Weigh .db backup file from Google Drive or local storage. This will replace your current local profiles and weigh-in history.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            showRestoreConfirm = false
                            onRestoreDatabase()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.systemRed),
                    ) {
                        Text("Choose Backup", style = MaterialTheme.typography.labelLarge)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestoreConfirm = false }) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
        }

        if (showUnpairConfirm) {
            val scaleName = bleState.pairedName ?: "your scale"
            AlertDialog(
                onDismissRequest = { showUnpairConfirm = false },
                title = { Text("Unpair $scaleName?", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Text(
                        text = "Forget the paired BLE scale so the next scan discovers any compatible scale nearby.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            showUnpairConfirm = false
                            onUnpairDevice()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.systemRed),
                    ) {
                        Text("Unpair", style = MaterialTheme.typography.labelLarge)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showUnpairConfirm = false }) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
        }
    }
}

/**
 * Authentic iOS-style translucent bottom tab bar (hairline top separator, tint-colored
 * active glyph + 11pt label, zero Material purple pill indicator).
 */
@Composable
private fun IosTabBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
) {
    val colors = LocalHigColors.current
    Surface(
        color = colors.secondaryGroupedBg.copy(alpha = 0.94f),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colors.separator, thickness = 0.5.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(56.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IosTabItem(
                    label = "Summary",
                    icon = Icons.Default.MonitorWeight,
                    isSelected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    modifier = Modifier.weight(1f),
                )
                IosTabItem(
                    label = "Trends",
                    icon = Icons.AutoMirrored.Filled.ShowChart,
                    isSelected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun IosTabItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalHigColors.current
    val contentColor = if (isSelected) colors.tint else colors.secondaryLabel
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                selected = isSelected
                contentDescription = label
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(23.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun InlineStatusBanner(
    message: String?,
    onDismiss: () -> Unit,
) {
    val colors = LocalHigColors.current
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        if (!message.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.highlightFill,
                border = BorderStroke(0.6.dp, colors.tint.copy(alpha = 0.28f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.label,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss notification",
                            tint = colors.secondaryLabel,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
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
    onDismissBanner: () -> Unit,
    pageBg: Color,
    heroColors: List<Color>,
    zoneLabel: String,
    onSelectProfile: (UserProfile) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onRequestUnpair: () -> Unit,
    onOpenMethodology: () -> Unit,
) {
    val colors = LocalHigColors.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!bannerMessage.isNullOrBlank()) {
            item {
                InlineStatusBanner(message = bannerMessage, onDismiss = onDismissBanner)
            }
        }

        if (profiles.size > 1) {
            item {
                IosProfileSegmentedControl(
                    profiles = profiles,
                    activeProfile = activeProfile,
                    onSelectProfile = onSelectProfile,
                )
            }
        }

        item {
            ProfileHeroBanner(
                profile = activeProfile,
                heroColors = heroColors,
                zoneLabel = zoneLabel,
            )
        }

        item {
            BleControlCard(
                bleState = bleState,
                onStartScan = onStartScan,
                onStopScan = onStopScan,
                onRequestUnpair = onRequestUnpair,
            )
        }

        if (metrics == null) {
            item {
                InsetGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No Reading Yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.label,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap Scan and step barefoot onto your BLE scale to record ${activeProfile.name}'s first weigh-in.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryLabel,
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
        item { LegalDisclaimerCard() }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

/**
 * Authentic iOS UISegmentedControl-style profile switcher: single muted track
 * with an elevated selected pill (scrolls gracefully if > 4 profiles).
 */
@Composable
private fun IosProfileSegmentedControl(
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    onSelectProfile: (UserProfile) -> Unit,
) {
    val colors = LocalHigColors.current
    val useEqualWeights = profiles.size <= 4
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.segmentedTrackBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (useEqualWeights) Modifier else Modifier.horizontalScroll(rememberScrollState()))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            profiles.forEach { profile ->
                val isSelected = profile.id == activeProfile.id
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) colors.secondaryGroupedBg else Color.Transparent,
                    shadowElevation = if (isSelected && !colors.isDark) 1.5.dp else 0.dp,
                    modifier = Modifier
                        .then(if (useEqualWeights) Modifier.weight(1f) else Modifier)
                        .defaultMinSize(minHeight = 38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(role = Role.Tab) { onSelectProfile(profile) }
                        .semantics { selected = isSelected },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) colors.label else colors.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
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
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(colors = heroColors)),
    ) {
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .clearAndSetSemantics { },
        ) {
            val center = Offset(size.width * 0.82f, size.height * 0.90f)
            listOf(88f, 152f, 218f).forEach { r ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 22f),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            // Dedicated top capsule row so "Body Composition" never wraps awkwardly
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.20f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = zoneLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Body Composition",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Profile: ${profile.name}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroStatColumn(value = profile.age.toString(), label = "Age")
                HeroStatColumn(value = "%.1f".format(profile.heightCm), label = "Height (cm)")
                HeroStatColumn(
                    value = if (profile.gender == Gender.FEMALE) "Female" else "Male",
                    label = "Gender",
                )
            }
        }
    }
}

@Composable
private fun HeroStatColumn(value: String, label: String) {
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label: $value"
        },
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            color = Color.White,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.82f),
            maxLines = 1,
        )
    }
}

@Composable
private fun BleControlCard(
    bleState: BleUiState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onRequestUnpair: () -> Unit,
) {
    val colors = LocalHigColors.current
    val isActive = bleState.isScanning || bleState.isConnected
    InsetGroupedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.highlightFill),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Bluetooth,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = bleState.pairedName ?: "Body Weigh Scale",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = bleState.status,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryLabel,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bleState.pairedAddress != null && !bleState.isConnected) {
                    TextButton(
                        onClick = onRequestUnpair,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                    ) {
                        Text(
                            "Unpair",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.systemRed,
                            maxLines = 1,
                        )
                    }
                }
                Button(
                    onClick = if (isActive) onStopScan else onStartScan,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isActive) colors.systemRed else colors.tint,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        text = if (isActive) "Stop" else "Scan",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewSummaryCard(metrics: BodyMetrics) {
    val colors = LocalHigColors.current
    val scoreColor = when {
        metrics.bodyScore >= 85u -> colors.systemGreen
        metrics.bodyScore >= 75u -> colors.systemSky
        metrics.bodyScore >= 65u -> colors.systemOrange
        else -> colors.systemRed
    }
    val ageDeltaText = when {
        metrics.bodyAgeDelta > 0 -> "${metrics.bodyAgeDelta}y older"
        metrics.bodyAgeDelta < 0 -> "${abs(metrics.bodyAgeDelta)}y younger"
        else -> "Matches age"
    }

    InsetGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Weight: %.2f kilograms".format(metrics.weightKg)
                    },
            ) {
                Text("Weight", style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "%.2f".format(metrics.weightKg),
                        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.label,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "kg",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryLabel,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(0.8.dp)
                    .height(58.dp)
                    .background(colors.separator),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Body Score: ${metrics.bodyScore} out of 100, ${metrics.bodyScoreLabel}"
                    },
            ) {
                Text("Body Score", style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = metrics.bodyScore.toString(),
                        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                        color = scoreColor,
                        maxLines = 1,
                    )
                    Text(
                        text = " /100",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryLabel,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                Text(
                    text = metrics.bodyScoreLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = scoreColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        MetricGridRow(
            listOf(
                TileSpec(title = "BMI", value = "%.2f".format(metrics.bmi)),
                TileSpec(title = "Obesity", value = metrics.obesityClass, isTextValue = true),
                TileSpec(title = "Body Age", value = metrics.bodyAge.toString(), subtext = ageDeltaText),
            ),
        )
    }
}

@Composable
private fun BodyFatSectionCard(metrics: BodyMetrics) {
    val colors = LocalHigColors.current
    InsetGroupedCard {
        SectionHeader(accentColor = colors.systemRed, title = "Body Fat", subtitle = "Where extra weight sits")
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec("Body Fat", "%.2f".format(metrics.bodyFatPct), "%", metrics.bodyFatStatus),
                TileSpec("Fat Mass", "%.2f".format(metrics.fatMassKg), "kg", metrics.fatMassStatus),
                TileSpec("Subcutaneous", "%.2f".format(metrics.subcutaneousFatPct), "%", metrics.subcutaneousFatStatus),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricGridRow(
            listOf(
                TileSpec("Visceral Fat", "%.2f".format(metrics.visceralFat), status = metrics.visceralFatStatus),
                TileSpec("Obesity Level", metrics.obesityLevel, isTextValue = true),
                null,
            ),
        )
    }
}

@Composable
private fun MuscleAndBoneSectionCard(metrics: BodyMetrics) {
    val colors = LocalHigColors.current
    InsetGroupedCard {
        SectionHeader(accentColor = colors.tint, title = "Muscle & Bone", subtitle = "Strength and frame")
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec("Muscle Mass", "%.2f".format(metrics.muscleMassKg), "kg", metrics.muscleMassStatus),
                TileSpec("Muscle Rate", "%.2f".format(metrics.muscleRatePct), "%"),
                TileSpec("Skeletal Muscle", "%.2f".format(metrics.skeletalMusclePct), "%"),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricGridRow(
            listOf(
                TileSpec("Skeletal Mass", "%.2f".format(metrics.skeletalMuscleMassKg), "kg", metrics.skeletalMuscleStatus),
                TileSpec("Bone Mass", "%.2f".format(metrics.boneMassKg), "kg", metrics.boneMassStatus),
                TileSpec("Fat-Free Mass", "%.2f".format(metrics.weightWithoutFatKg), "kg"),
            ),
        )
    }
}

@Composable
private fun WaterAndProteinSectionCard(metrics: BodyMetrics) {
    val colors = LocalHigColors.current
    InsetGroupedCard {
        SectionHeader(accentColor = colors.systemSky, title = "Water & Protein", subtitle = "Hydration & building blocks")
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec("Body Water", "%.2f".format(metrics.bodyWaterPct), "%", metrics.bodyWaterStatus),
                TileSpec("Water Weight", "%.2f".format(metrics.waterWeightKg), "kg", metrics.waterWeightStatus),
                TileSpec("Protein Mass", "%.2f".format(metrics.proteinMassKg), "kg", metrics.proteinMassStatus),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricGridRow(
            listOf(
                TileSpec("Protein", "%.2f".format(metrics.proteinPct), "%", metrics.proteinStatus),
                null,
                null,
            ),
        )
    }
}

@Composable
private fun MetabolismSectionCard(metrics: BodyMetrics) {
    val colors = LocalHigColors.current
    InsetGroupedCard {
        SectionHeader(accentColor = colors.systemGreen, title = "Metabolism", subtitle = "Energy & ideal weight")
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec("BMR", "%.0f".format(metrics.bmrKcal), "kcal", metrics.bmrStatus),
                TileSpec("Ideal Body Weight", "%.2f".format(metrics.idealBodyWeightKg), "kg"),
            ),
        )
    }
}

@Composable
private fun GoalSectionCard(metrics: BodyMetrics) {
    val colors = LocalHigColors.current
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

    InsetGroupedCard {
        SectionHeader(accentColor = colors.tint, title = "Your Goal", subtitle = "Standard body target")
        Spacer(modifier = Modifier.height(12.dp))
        MetricGridRow(
            listOf(
                TileSpec(
                    title = "Target Weight",
                    value = "%.1f".format(metrics.recommendedTargetWeightKg),
                    unit = "kg",
                    background = colors.highlightFill,
                    valueColor = colors.tint,
                    subtext = "recommended",
                ),
                TileSpec(
                    title = "Weight Control",
                    value = formatSigned(metrics.weightControlKg),
                    unit = "kg",
                    valueColor = if (abs(metrics.weightControlKg) > 0.05) colors.systemOrange else colors.label,
                    subtext = controlSubtext(metrics.weightControlKg),
                ),
                TileSpec(
                    title = "Fat Control",
                    value = formatSigned(metrics.fatControlKg),
                    unit = "kg",
                    valueColor = if (abs(metrics.fatControlKg) > 0.05) colors.systemOrange else colors.label,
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
                    valueColor = if (metrics.muscleControlKg > 0.05) colors.tint else colors.label,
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
    val colors = LocalHigColors.current
    val pCal = (metrics.proteinGDay * 4u).toFloat().coerceAtLeast(1f)
    val cCal = (metrics.carbsGDay * 4u).toFloat().coerceAtLeast(1f)
    val fCal = (metrics.fatsGDay * 9u).toFloat().coerceAtLeast(1f)

    InsetGroupedCard {
        SectionHeader(
            accentColor = colors.systemOrange,
            title = "Daily Nutrition",
            subtitle = "≈ ${metrics.dailyCaloriesKcal} kcal/day",
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .clearAndSetSemantics { },
        ) {
            Box(modifier = Modifier.weight(pCal).fillMaxSize().background(colors.macroProtein))
            Box(modifier = Modifier.weight(cCal).fillMaxSize().background(colors.macroCarbs))
            Box(modifier = Modifier.weight(fCal).fillMaxSize().background(colors.macroFats))
        }

        Spacer(modifier = Modifier.height(12.dp))

        MetricGridRow(
            listOf(
                TileSpec("Protein", metrics.proteinGDay.toString(), "g/day", valueColor = colors.macroProtein),
                TileSpec("Carbs", metrics.carbsGDay.toString(), "g/day", valueColor = colors.macroCarbs),
                TileSpec("Fats", metrics.fatsGDay.toString(), "g/day", valueColor = colors.macroFats),
            ),
        )
    }
}

@Composable
private fun HowWeMeasureCard(onClick: () -> Unit) {
    val colors = LocalHigColors.current
    InsetGroupedCard(
        modifier = Modifier
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.highlightFill),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Straighten,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "How Do We Measure?",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.tint,
                )
                Text(
                    text = "Formulas & peer-reviewed scientific references",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryLabel,
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = colors.secondaryLabel,
            )
        }
    }
}

@Composable
private fun LegalDisclaimerCard() {
    val colors = LocalHigColors.current
    InsetGroupedCard {
        Text(
            text = "TECHNICAL & LEGAL DISCLAIMER",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = colors.label,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "This report and all metrics displayed by Body Weigh are generated solely from " +
                "Bluetooth Low Energy (BLE) data transmitted by your consumer weigh scale and " +
                "processed locally for personal informational reference only. Body Weigh is NOT " +
                "a certified medical device and must NOT be used for clinical diagnosis, medical " +
                "evaluation, or treatment decisions. Always consult a qualified healthcare " +
                "professional.",
            style = MaterialTheme.typography.labelMedium,
            color = colors.secondaryLabel,
        )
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
    val isTextValue: Boolean = false,
)

@Composable
private fun InsetGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalHigColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.secondaryGroupedBg,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 0.dp,
        border = BorderStroke(0.5.dp, colors.separator),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
    val colors = LocalHigColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { heading() },
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.label,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Equal-height iOS grid row (`IntrinsicSize.Max` + `fillMaxHeight`) so every
 * tile aligns top-and-bottom cleanly without jagged heights.
 */
@Composable
private fun MetricGridRow(tiles: List<TileSpec?>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tiles.forEach { spec ->
            if (spec == null) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                MetricTile(
                    spec = spec,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun MetricTile(spec: TileSpec, modifier: Modifier = Modifier) {
    val colors = LocalHigColors.current
    val spoken = buildString {
        append(spec.title)
        append(": ")
        append(spec.value)
        if (!spec.unit.isNullOrBlank()) {
            append(" ")
            append(spec.unit)
        }
        if (spec.status != null) {
            append(", ")
            append(spec.status.name.lowercase())
        } else if (!spec.subtext.isNullOrBlank()) {
            append(", ")
            append(spec.subtext)
        }
    }
    val valueStyle = if (spec.isTextValue) {
        MaterialTheme.typography.labelLarge.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
    } else {
        MaterialTheme.typography.titleMedium.copy(
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        )
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(spec.background ?: colors.tertiaryGroupedBg)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = spec.title,
            style = MaterialTheme.typography.labelSmall,
            color = colors.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = spec.value,
                style = valueStyle,
                color = spec.valueColor ?: colors.label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (!spec.unit.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = spec.unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    softWrap = false,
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
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatusBadge(status: MetricStatus) {
    val colors = LocalHigColors.current
    val (label, color, icon) = when (status) {
        MetricStatus.EXCELLENT -> Triple("Excellent", colors.systemGreen, Icons.Default.CheckCircle)
        MetricStatus.STANDARD -> Triple("Standard", colors.systemGreen, Icons.Default.CheckCircle)
        MetricStatus.LOW -> Triple("Low", colors.systemSky, Icons.Default.ArrowDownward)
        MetricStatus.HIGH -> Triple("High", colors.systemOrange, Icons.Default.WarningAmber)
        MetricStatus.OBESE -> Triple("Obese", colors.systemRed, Icons.Default.ErrorOutline)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun HigSegmentedTimeframePicker(
    selected: Timeframe,
    onSelect: (Timeframe) -> Unit,
) {
    val colors = LocalHigColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.segmentedTrackBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Timeframe.entries.forEach { tf ->
                val isSelected = tf == selected
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) colors.secondaryGroupedBg else Color.Transparent,
                    shadowElevation = if (isSelected && !colors.isDark) 1.5.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(role = Role.Tab) { onSelect(tf) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = tf.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) colors.label else colors.secondaryLabel,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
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
    onDismissBanner: () -> Unit,
    pageBg: Color,
    onSelectTimeframe: (Timeframe) -> Unit,
    onRequestDeleteRecord: (WeightRecord) -> Unit,
    onExportPdf: () -> Unit,
    onBackupDatabase: () -> Unit,
    onRequestRestoreDatabase: () -> Unit,
) {
    val colors = LocalHigColors.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!bannerMessage.isNullOrBlank()) {
            item {
                InlineStatusBanner(message = bannerMessage, onDismiss = onDismissBanner)
            }
        }

        item {
            InsetGroupedCard {
                Text(
                    text = "Weight Trend",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.label,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(modifier = Modifier.height(12.dp))
                HigSegmentedTimeframePicker(
                    selected = selectedTimeframe,
                    onSelect = onSelectTimeframe,
                )
                Spacer(modifier = Modifier.height(12.dp))
                WeightTrendChart(records = records)
            }
        }

        if (stats != null) {
            item {
                InsetGroupedCard {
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onExportPdf,
                    enabled = records.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.tint,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export PDF Report", style = MaterialTheme.typography.labelLarge)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onBackupDatabase,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Backup DB", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onRequestRestoreDatabase,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore DB", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }

        item {
            InsetGroupedCard {
                Text(
                    text = "RAW BLE PACKET (0xFFB2)",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryLabel,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = bleState.rawHex,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.tint,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        item {
            Text(
                text = "HISTORY",
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryLabel,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .semantics { heading() },
            )
        }

        if (records.isEmpty()) {
            item {
                InsetGroupedCard {
                    Text(
                        text = "No weigh-ins logged yet for this profile.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryLabel,
                    )
                }
            }
        } else {
            item {
                val reversed = records.reversed()
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.secondaryGroupedBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.5.dp, colors.separator),
                ) {
                    Column {
                        reversed.forEachIndexed { idx, rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "%.2f kg".format(rec.weightKg) +
                                            (rec.bmi?.let { "  ·  BMI %.2f".format(it) } ?: "") +
                                            (rec.bodyFatPct?.let { "  ·  Fat %.1f%%".format(it) } ?: ""),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = rec.timestamp.take(19).replace('T', ' '),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.secondaryLabel,
                                    )
                                }
                                IconButton(
                                    onClick = { onRequestDeleteRecord(rec) },
                                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete %.2f kg reading".format(rec.weightKg),
                                        tint = colors.systemRed,
                                    )
                                }
                            }
                            if (idx < reversed.lastIndex) {
                                HorizontalDivider(
                                    color = colors.separator,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun SummaryStatItem(label: String, value: String) {
    val colors = LocalHigColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label: $value"
        },
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.secondaryLabel)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = colors.label,
            maxLines = 1,
        )
    }
}

@Composable
private fun WeightTrendChart(records: List<WeightRecord>) {
    val colors = LocalHigColors.current
    if (records.size < 2) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Log at least 2 weigh-ins to see your weight trend",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryLabel,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MethodologyModalSheet(onDismiss: () -> Unit) {
    val colors = LocalHigColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.secondaryGroupedBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "How Body Weigh Measures",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.label,
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge, color = colors.tint)
                }
            }
            Text(
                text = "All calculations run locally on-device in Rust using peer-reviewed clinical & exercise-physiology equations:",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryLabel,
            )
            ReferenceItem("BMI & Obesity Class", "Weight (kg) / Height (m)² — WHO (2000) Technical Report 894.")
            ReferenceItem("Body Fat % & Cutoffs", "WLA07 BIA regression when impedance (0xD6) is received, or Deurenberg et al. (1991, Br J Nutr) fallback. Age/sex thresholds per Gallagher et al. (2000, AJCN).")
            ReferenceItem("4-Compartment Partition", "Weight = Fat + Water + Protein + Bone Mineral (Wang et al., 1992, AJCN). Fat-Free Mass = Weight − Fat Mass.")
            ReferenceItem("Skeletal Muscle Mass", "Janssen et al. (2000, J Appl Physiol) BIA resistance equation validated against whole-body MRI (r² = 0.86).")
            ReferenceItem("Body Water (TBW)", "WLA07 BIA hydration or Watson et al. (1980, AJCN) bounded to physiological FFM hydration (Pace & Rathbun, 1945).")
            ReferenceItem("BMR", "Katch-McArdle (1996): 370 + 21.6 × FFM, benchmarked against Mifflin-St Jeor (1990, AJCN).")
            ReferenceItem("Ideal & Target Weight", "BMI-anchored IBW (Peterson et al., 2016, AJCN) & lean-mass-preserving target weight.")
            ReferenceItem("Daily Nutrition Macros", "Balanced split (~21% Protein, ~49% Carbs, ~30% Fats) within Institute of Medicine (2005) AMDR guidelines.")
            HorizontalDivider(color = colors.separator)
            Text(
                text = "Technical & Legal Disclaimer: Body Weigh generates outputs strictly from BLE data transmitted by your consumer weigh scale for personal informational reference only. It is NOT a certified medical device and must NOT be used for clinical diagnosis, medical evaluation, or treatment. Always consult a qualified healthcare professional.",
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryLabel,
            )
        }
    }
}

@Composable
private fun ReferenceItem(title: String, detail: String) {
    val colors = LocalHigColors.current
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.label)
        Spacer(modifier = Modifier.height(2.dp))
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryLabel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddProfileModalSheet(
    onDismiss: () -> Unit,
    onSave: (name: String, heightCm: Double, age: UInt, gender: Gender) -> Unit,
) {
    val colors = LocalHigColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("165.0") }
    var ageText by remember { mutableStateOf("30") }
    var gender by remember { mutableStateOf(Gender.FEMALE) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.secondaryGroupedBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("New Profile", style = MaterialTheme.typography.titleLarge, color = colors.label)
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = colors.secondaryLabel)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = heightText,
                onValueChange = { heightText = it },
                label = { Text("Height (cm)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it },
                label = { Text("Age (years)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.segmentedTrackBg,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(Gender.MALE to "Male", Gender.FEMALE to "Female").forEach { (g, label) ->
                        val isSelected = gender == g
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelected) colors.secondaryGroupedBg else Color.Transparent,
                            shadowElevation = if (isSelected && !colors.isDark) 1.5.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable(role = Role.Tab) { gender = g },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) colors.label else colors.secondaryLabel,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val h = heightText.toDoubleOrNull()?.coerceIn(50.0, 250.0) ?: 165.0
                    val a = ageText.toUIntOrNull()?.coerceIn(5u, 120u) ?: 30u
                    val n = name.trim().ifEmpty { if (gender == Gender.FEMALE) "Female" else "User" }
                    onSave(n, h, a, gender)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.tint,
                    contentColor = Color.White,
                ),
            ) {
                Text("Save Profile", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
