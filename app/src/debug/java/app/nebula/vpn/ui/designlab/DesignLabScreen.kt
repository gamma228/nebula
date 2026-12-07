package app.nebula.vpn.ui.designlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.theme.ContrastGuard
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaBottomNav
import app.nebula.vpn.ui.components.NebulaBottomSheetHeader
import app.nebula.vpn.ui.components.NebulaColorPicker
import app.nebula.vpn.ui.components.NebulaConfirmationDialog
import app.nebula.vpn.ui.components.NebulaConnectHero
import app.nebula.vpn.ui.components.NebulaConnectionVisualState
import app.nebula.vpn.ui.components.NebulaDangerButton
import app.nebula.vpn.ui.components.NebulaEmptyState
import app.nebula.vpn.ui.components.NebulaErrorState
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaListRow
import app.nebula.vpn.ui.components.NebulaNavDestination
import app.nebula.vpn.ui.components.NebulaNavigationRail
import app.nebula.vpn.ui.components.NebulaOutlinedButton
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaSectionHeader
import app.nebula.vpn.ui.components.NebulaSegmentedTabs
import app.nebula.vpn.ui.components.NebulaServerCard
import app.nebula.vpn.ui.components.NebulaServerRowSkeleton
import app.nebula.vpn.ui.components.NebulaSkeletonLoader
import app.nebula.vpn.ui.components.NebulaSlider
import app.nebula.vpn.ui.components.NebulaSnackbar
import app.nebula.vpn.ui.components.NebulaSparkline
import app.nebula.vpn.ui.components.NebulaStatusHeader
import app.nebula.vpn.ui.components.NebulaStatusPill
import app.nebula.vpn.ui.components.NebulaSurfaceCard
import app.nebula.vpn.ui.components.NebulaSwitch
import app.nebula.vpn.ui.components.NebulaTabRow
import app.nebula.vpn.ui.components.NebulaTopBar
import app.nebula.vpn.ui.components.NebulaTrafficChart
import app.nebula.vpn.ui.components.NebulaTrafficWidget
import app.nebula.vpn.ui.theme.NebulaIconRole
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class LabTab(val key: String, val label: String) {
    COMPONENTS("components", "UI Kit"),
    STATES("states", "States"),
    HOME("home", "Home"),
    SERVERS("servers", "Servers")
}

private data class SyntheticServerItem(
    val id: String,
    val name: String,
    val countryCode: String,
    val protocol: String,
    val pingMs: Long?,
    val subscriptionName: String?,
    val isSelected: Boolean = false,
    val isFavorite: Boolean = false,
    val isTesting: Boolean = false,
    val isInsecure: Boolean = false,
    val hasTls: Boolean = true
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PlatformDesignLabScreen(
    initialDirection: String?,
    initialMode: String?,
    initialTab: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedDirection by remember { mutableStateOf(parseDirection(initialDirection)) }
    var selectedMode by remember { mutableStateOf(parseMode(initialMode)) }
    var selectedTab by remember { mutableStateOf(parseTab(initialTab)) }

    LaunchedEffect(initialDirection, initialMode, initialTab) {
        if (initialDirection != null) selectedDirection = parseDirection(initialDirection)
        if (initialMode != null) selectedMode = parseMode(initialMode)
        if (initialTab != null) selectedTab = parseTab(initialTab)
    }

    val basePreset = when (selectedDirection) {
        DesignDirection.AURORA_GLASS -> ThemeRepository.PRESET_AURORA_GLASS
        DesignDirection.CLEAN_MONO -> ThemeRepository.PRESET_CLEAN_MONO
        DesignDirection.SOFT_MATERIAL -> ThemeRepository.PRESET_SOFT_MATERIAL.copy(
            // Preserve the authored Soft Material tonal pastel palette in Design Lab comparison
            // while real users can still enable Android 12+ wallpaper dynamic color in Appearance Hub.
            dynamicMaterialYou = false
        )
    }
    val previewTheme = remember(selectedDirection, selectedMode) {
        basePreset.copy(mode = selectedMode)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showBottomSheet by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    NebulaTheme(config = previewTheme) {
        val colors = NebulaTheme.colors
        val shapes = NebulaTheme.shapes
        val spacing = NebulaTheme.spacing
        val typography = NebulaTheme.typography
        val icons = NebulaTheme.icons

        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                ) { data ->
                    NebulaSnackbar(snackbarData = data)
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            ) {
                DirectionBackdropCanvas(direction = selectedDirection, primary = colors.primary, accent = colors.accent, isDark = colors.isDark)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // Compact sticky control switcher for live Direction / Mode / View inspection
                    Surface(
                        color = colors.surface.copy(alpha = 0.96f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = spacing.sm, vertical = spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NebulaIconButton(
                                    icon = icons.resolve(NebulaIconRole.BACK),
                                    contentDescription = "Back",
                                    onClick = onBack,
                                    tint = colors.textPrimary
                                )
                                Text(
                                    text = "Design Lab · ${previewTheme.name}",
                                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = selectedMode.name,
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary,
                                    modifier = Modifier
                                        .clip(shapes.chip)
                                        .background(colors.primaryContainer)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val dirs = listOf(
                                    DesignDirection.AURORA_GLASS to "Aurora",
                                    DesignDirection.CLEAN_MONO to "Mono",
                                    DesignDirection.SOFT_MATERIAL to "Soft M3"
                                )
                                dirs.forEach { (dir, label) ->
                                    CompactLabChip(
                                        label = label,
                                        selected = selectedDirection == dir,
                                        onClick = { selectedDirection = dir },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val modes = listOf(
                                    ThemeMode.DARK to "Dark",
                                    ThemeMode.AMOLED to "OLED",
                                    ThemeMode.LIGHT to "Light"
                                )
                                modes.forEach { (mode, label) ->
                                    CompactLabChip(
                                        label = label,
                                        selected = selectedMode == mode,
                                        onClick = { selectedMode = mode },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            NebulaSegmentedTabs(
                                tabs = LabTab.entries.map { it.label },
                                selectedIndex = LabTab.entries.indexOf(selectedTab),
                                onTabSelected = { idx -> selectedTab = LabTab.entries[idx] }
                            )
                        }
                    }

                    // Active View Content
                    when (selectedTab) {
                        LabTab.COMPONENTS -> ComponentsShowcaseTab(
                            onShowBottomSheet = { showBottomSheet = true },
                            onShowDialog = { showConfirmDialog = true },
                            onShowSnackbar = {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        message = "Profile imported · Frankfurt Alpha 01",
                                        actionLabel = "Undo"
                                    )
                                }
                            }
                        )
                        LabTab.STATES -> StatesAndTokensTab()
                        LabTab.HOME -> DirectionHomePreviewTab()
                        LabTab.SERVERS -> DirectionServersPreviewTab()
                    }
                }
            }

            if (showBottomSheet) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { showBottomSheet = false },
                    sheetState = sheetState,
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.textPrimary
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = spacing.md, vertical = spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        NebulaBottomSheetHeader(
                            title = "Node Details",
                            subtitle = "Frankfurt Alpha 01 · vless-demo-01.example",
                            onClose = { showBottomSheet = false }
                        )
                        NebulaListRow(
                            title = "Protocol & Security",
                            subtitle = "VLESS · XTLS-Vision · TLS 1.3",
                            leadingIcon = icons.resolve(NebulaIconRole.LOCK),
                            trailingText = "38 ms"
                        )
                        NebulaListRow(
                            title = "Subscription Source",
                            subtitle = "Nebula Cloud Demo (Expires in 24d)",
                            leadingIcon = icons.resolve(NebulaIconRole.SERVERS),
                            showChevron = true
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            NebulaOutlinedButton(
                                text = "Close",
                                onClick = { showBottomSheet = false },
                                modifier = Modifier.weight(1f)
                            )
                            NebulaPrimaryButton(
                                text = "Connect Node",
                                onClick = { showBottomSheet = false },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(spacing.sm))
                    }
                }
            }

            if (showConfirmDialog) {
                NebulaConfirmationDialog(
                    title = "Delete Subscription?",
                    message = "All 6 imported endpoints in Nordic Synthetic Demo will be removed from this preview.",
                    confirmText = "Delete",
                    cancelText = "Cancel",
                    isDestructive = true,
                    onConfirm = { showConfirmDialog = false },
                    onDismiss = { showConfirmDialog = false }
                )
            }
        }
    }
}

@Composable
private fun DirectionBackdropCanvas(
    direction: DesignDirection,
    primary: Color,
    accent: Color,
    isDark: Boolean
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        when (direction) {
            DesignDirection.AURORA_GLASS -> {
                val topAlpha = if (isDark) 0.16f else 0.10f
                val bottomAlpha = if (isDark) 0.12f else 0.08f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = topAlpha), Color.Transparent),
                        center = Offset(size.width * 0.25f, size.height * 0.18f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.25f, size.height * 0.18f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = bottomAlpha), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.65f),
                        radius = size.width * 0.75f
                    ),
                    radius = size.width * 0.75f,
                    center = Offset(size.width * 0.85f, size.height * 0.65f)
                )
            }
            DesignDirection.CLEAN_MONO -> {
                val lineColor = primary.copy(alpha = if (isDark) 0.045f else 0.04f)
                val step = 36.dp.toPx()
                var x = step
                while (x < size.width) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
            }
            DesignDirection.SOFT_MATERIAL -> {
                val tintAlpha = if (isDark) 0.10f else 0.12f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = tintAlpha), Color.Transparent),
                        center = Offset(size.width * 0.8f, size.height * 0.12f),
                        radius = size.width * 0.7f
                    ),
                    radius = size.width * 0.7f,
                    center = Offset(size.width * 0.8f, size.height * 0.12f)
                )
            }
        }
    }
}

@Composable
private fun CompactLabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(shapes.chip)
            .background(if (selected) colors.primaryContainer else colors.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) colors.primary else colors.borderSubtle,
                shape = shapes.chip
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.onPrimaryContainer else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComponentsShowcaseTab(
    onShowBottomSheet: () -> Unit,
    onShowDialog: () -> Unit,
    onShowSnackbar: () -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val icons = NebulaTheme.icons

    var interactiveStateIndex by remember { mutableIntStateOf(2) }
    val heroStates = listOf(
        ConnectionState.Disconnected,
        ConnectionState.Connecting,
        ConnectionState.Connected("Frankfurt Alpha 01"),
        ConnectionState.Connected("Tokyo Relay 02", isDegraded = true),
        ConnectionState.Error("TLS handshake timeout")
    )
    var switchChecked by remember { mutableStateOf(true) }
    var switchOff by remember { mutableStateOf(false) }
    var sliderVal by remember { mutableFloatStateOf(0.68f) }
    var selectedChip by remember { mutableIntStateOf(0) }
    var selectedTabRow by remember { mutableIntStateOf(0) }
    var segTab by remember { mutableIntStateOf(1) }
    var selectedServerCard by remember { mutableStateOf(true) }
    var favoriteServerCard by remember { mutableStateOf(true) }
    var demoPrimaryHex by remember { mutableStateOf("#24E5A9") }
    var demoAccentHex by remember { mutableStateOf("#5CC8FF") }
    var bottomNavSel by remember { mutableStateOf("home") }

    val navDests = remember(icons) {
        listOf(
            NebulaNavDestination("home", "Home", icons.resolve(NebulaIconRole.HOME, false), icons.resolve(NebulaIconRole.HOME, true)),
            NebulaNavDestination("servers", "Servers", icons.resolve(NebulaIconRole.SERVERS, false), icons.resolve(NebulaIconRole.SERVERS, true)),
            NebulaNavDestination("routing", "Routing", icons.resolve(NebulaIconRole.ROUTING, false), icons.resolve(NebulaIconRole.ROUTING, true)),
            NebulaNavDestination("tools", "Tools", icons.resolve(NebulaIconRole.TOOLS, false), icons.resolve(NebulaIconRole.TOOLS, true)),
            NebulaNavDestination("settings", "Settings", icons.resolve(NebulaIconRole.SETTINGS, false), icons.resolve(NebulaIconRole.SETTINGS, true))
        )
    }

    val sampleDown = remember { listOf(180_000L, 420_000L, 690_000L, 510_000L, 1_120_000L, 1_480_000L, 1_240_000L, 1_890_000L, 2_150_000L, 1_760_000L, 2_420_000L, 2_210_000L) }
    val sampleUp = remember { listOf(60_000L, 110_000L, 140_000L, 130_000L, 240_000L, 310_000L, 270_000L, 410_000L, 380_000L, 460_000L, 520_000L, 490_000L) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            NebulaSectionHeader(title = "Top Bar & Status Pills")
            NebulaSurfaceCard(contentPaddingHorizontal = 0.dp, contentPaddingVertical = 0.dp) {
                NebulaTopBar(
                    title = "Nebula VPN",
                    subtitle = "vless-reality · 198.51.100.42",
                    actions = {
                        NebulaIconButton(
                            icon = icons.resolve(NebulaIconRole.QR),
                            contentDescription = "Scan QR",
                            onClick = {}
                        )
                        NebulaIconButton(
                            icon = icons.resolve(NebulaIconRole.SETTINGS),
                            contentDescription = "Settings",
                            onClick = {},
                            showBadgeDot = true
                        )
                    }
                )
            }
            Spacer(modifier = Modifier.height(spacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NebulaStatusPill(NebulaConnectionVisualState.DISCONNECTED, "Disconnected")
                NebulaStatusPill(NebulaConnectionVisualState.CONNECTING, "Connecting")
                NebulaStatusPill(NebulaConnectionVisualState.CONNECTED, "Protected")
                NebulaStatusPill(NebulaConnectionVisualState.DEGRADED, "No Traffic")
                NebulaStatusPill(NebulaConnectionVisualState.ERROR, "Failed")
            }
        }

        item {
            NebulaSectionHeader(
                title = "Connect Hero (Tap to cycle state)",
                actionText = "Next State",
                onActionClick = { interactiveStateIndex = (interactiveStateIndex + 1) % heroStates.size }
            )
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NebulaConnectHero(
                        state = heroStates[interactiveStateIndex],
                        onClick = { interactiveStateIndex = (interactiveStateIndex + 1) % heroStates.size }
                    )
                }
            }
        }

        item {
            NebulaSectionHeader(title = "Speed, Traffic & Sparkline Widgets")
            NebulaStatusHeader(
                downloadBps = 2_420_000L,
                uploadBps = 520_000L,
                durationSeconds = 4932L,
                pingMs = 38L
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            NebulaTrafficWidget(
                downloadedBytes = 3_420_000_000L,
                uploadedBytes = 680_000_000L,
                quotaUsedBytes = 42_000_000_000L,
                quotaTotalBytes = 100_000_000_000L,
                quotaLabel = "Monthly Plan"
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            NebulaTrafficChart(
                downloadHistory = sampleDown,
                uploadHistory = sampleUp
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Standalone Sparkline", style = typography.labelLarge, color = colors.textPrimary)
                        Text("Compact throughput curve", style = typography.bodySmall, color = colors.textMuted)
                    }
                    NebulaSparkline(
                        samples = sampleDown,
                        lineColor = colors.chartDownload,
                        modifier = Modifier.width(120.dp),
                        height = 36.dp
                    )
                }
            }
        }

        item {
            NebulaSectionHeader(title = "Buttons & Interactive Triggers")
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs), modifier = Modifier.fillMaxWidth()) {
                    NebulaPrimaryButton(text = "Primary", onClick = {}, modifier = Modifier.weight(1f))
                    NebulaSecondaryButton(text = "Secondary", onClick = {}, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs), modifier = Modifier.fillMaxWidth()) {
                    NebulaOutlinedButton(text = "Outlined", onClick = {}, modifier = Modifier.weight(1f))
                    NebulaDangerButton(text = "Danger", onClick = onShowDialog, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs), modifier = Modifier.fillMaxWidth()) {
                    NebulaPrimaryButton(text = "Loading", onClick = {}, isLoading = true, modifier = Modifier.weight(1f))
                    NebulaSecondaryButton(text = "Disabled", onClick = {}, enabled = false, modifier = Modifier.weight(1f))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    NebulaOutlinedButton(text = "Open Sheet", onClick = onShowBottomSheet, modifier = Modifier.weight(1f))
                    NebulaOutlinedButton(text = "Show Snackbar", onClick = onShowSnackbar, modifier = Modifier.weight(1f))
                    NebulaIconButton(icon = icons.resolve(NebulaIconRole.REFRESH), contentDescription = "Ping", onClick = {}, showBadgeDot = true)
                }
            }
        }

        item {
            NebulaSectionHeader(title = "Segmented, Tabs, Chips, Switches & Slider")
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                NebulaSegmentedTabs(
                    tabs = listOf("Rules", "Apps", "Log"),
                    selectedIndex = segTab,
                    onTabSelected = { segTab = it },
                    badgeCounts = listOf(8, 3, null)
                )
                NebulaTabRow(
                    tabs = listOf("All Servers", "Subscriptions", "Favorites"),
                    selectedIndex = selectedTabRow,
                    onTabSelected = { selectedTabRow = it }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NebulaFilterChip(text = "All Protocols", isSelected = selectedChip == 0, onClick = { selectedChip = 0 }, badgeCount = 16)
                    NebulaFilterChip(text = "VLESS", isSelected = selectedChip == 1, onClick = { selectedChip = 1 }, badgeCount = 7)
                    NebulaFilterChip(text = "Hysteria2", isSelected = selectedChip == 2, onClick = { selectedChip = 2 }, badgeCount = 3)
                }
                NebulaListRow(
                    title = "Kill Switch Protection",
                    subtitle = "Block all non-VPN IPv4 & IPv6 packets",
                    leadingIcon = icons.resolve(NebulaIconRole.SHIELD),
                    trailingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            NebulaSwitch(checked = switchOff, onCheckedChange = { switchOff = it })
                            NebulaSwitch(checked = switchChecked, onCheckedChange = { switchChecked = it })
                        }
                    }
                )
                NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    NebulaSlider(
                        label = "Glass Card Opacity",
                        valueText = "${(sliderVal * 100).roundToInt()}%",
                        value = sliderVal,
                        onValueChange = { sliderVal = it }
                    )
                }
            }
        }

        item {
            NebulaSectionHeader(title = "Server Rows & List Rows")
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                NebulaServerCard(
                    name = "Frankfurt Alpha 01 · Low Latency Route",
                    protocol = "VLESS",
                    pingMs = 38L,
                    isTesting = false,
                    isSelected = selectedServerCard,
                    isFavorite = favoriteServerCard,
                    countryCode = "DE",
                    subscriptionName = "Nebula Cloud Demo",
                    onSelect = { selectedServerCard = !selectedServerCard },
                    onFavoriteToggle = { favoriteServerCard = !favoriteServerCard },
                    onMenuClick = onShowBottomSheet
                )
                NebulaServerCard(
                    name = "Tokyo Edge Relay 02",
                    protocol = "HYSTERIA2",
                    pingMs = 248L,
                    isTesting = false,
                    isSelected = false,
                    isFavorite = false,
                    countryCode = "JP",
                    subscriptionName = "AsiaEdge Demo",
                    isInsecure = true,
                    hasTls = false,
                    onSelect = {},
                    onFavoriteToggle = {},
                    onMenuClick = {}
                )
                NebulaListRow(
                    title = "Connection Doctor",
                    subtitle = "6 automated routing, DNS & handshake checks",
                    leadingIcon = icons.resolve(NebulaIconRole.SPEED),
                    trailingText = "Healthy",
                    showChevron = true,
                    onClick = {}
                )
            }
        }

        item {
            NebulaSectionHeader(title = "Banners, Empty, Error & Skeleton States")
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                NebulaBanner(
                    title = "Split Tunneling Active",
                    subtitle = "3 banking apps bypass the encrypted tunnel.",
                    tone = NebulaBannerTone.INFO,
                    actionText = "Edit",
                    onActionClick = {}
                )
                NebulaBanner(
                    title = "High Packet Loss Detected",
                    subtitle = "Consider switching to a nearby European relay.",
                    tone = NebulaBannerTone.WARNING
                )
                NebulaErrorState(
                    title = "Tunnel Handshake Timed Out",
                    description = "Remote server at 198.51.100.42:443 did not respond within 5000 ms.",
                    primaryActionText = "Retry",
                    onPrimaryAction = {},
                    secondaryActionText = "Doctor",
                    onSecondaryAction = {}
                )
                NebulaServerRowSkeleton()
                NebulaSkeletonLoader(modifier = Modifier.fillMaxWidth(0.75f), height = 14.dp)
                NebulaEmptyState(
                    title = "No Servers Yet",
                    description = "Paste a subscription link or scan a QR code to populate this list.",
                    buttonText = "Import Demo",
                    onButtonClick = {}
                )
            }
        }

        item {
            NebulaSectionHeader(title = "Color Picker & Navigation Chrome")
            NebulaColorPicker(
                primaryColorHex = demoPrimaryHex,
                accentColorHex = demoAccentHex,
                onPrimaryColorChanged = { demoPrimaryHex = it },
                onAccentColorChanged = { demoAccentHex = it }
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            NebulaBottomNav(
                destinations = navDests,
                selectedId = bottomNavSel,
                onSelect = { bottomNavSel = it }
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            NebulaSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                contentPaddingHorizontal = 0.dp,
                contentPaddingVertical = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NebulaNavigationRail(
                        destinations = navDests.take(3),
                        selectedId = bottomNavSel,
                        onSelect = { bottomNavSel = it },
                        headerBadge = {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("N", style = typography.labelLarge, color = colors.primary)
                            }
                        }
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Tablet / Landscape Rail", style = typography.titleSmall, color = colors.textPrimary)
                        Text(
                            "Adapts automatically on WindowWidthSizeClass Medium/Expanded.",
                            style = typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(spacing.xl))
        }
    }
}

@Composable
private fun StatesAndTokensTab() {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    val bgHex = remember(colors.background) { colorToHex(colors.background) }
    val surfaceHex = remember(colors.surface) { colorToHex(colors.surface) }

    val stateSamples = listOf(
        "Disconnected" to ConnectionState.Disconnected,
        "Connecting" to ConnectionState.Connecting,
        "Connected" to ConnectionState.Connected("Frankfurt Alpha 01"),
        "Degraded (No Traffic)" to ConnectionState.Connected("Tokyo Edge 02", isDegraded = true),
        "Error" to ConnectionState.Error("TLS handshake error")
    )

    val tokenSwatches = listOf(
        Triple("background", colors.background, colors.textPrimary),
        Triple("surface", colors.surface, colors.textPrimary),
        Triple("surfaceElevated", colors.surfaceElevated, colors.textPrimary),
        Triple("primary", colors.primary, colors.onPrimary),
        Triple("primaryContainer", colors.primaryContainer, colors.onPrimaryContainer),
        Triple("secondary", colors.secondary, colors.onSecondary),
        Triple("accent", colors.accent, colors.background),
        Triple("statusOk", colors.statusOk, colors.onStatusOk),
        Triple("statusWarning", colors.statusWarning, colors.onStatusWarning),
        Triple("statusError", colors.statusError, colors.onStatusError),
        Triple("textSecondary on surface", colors.surface, colors.textSecondary),
        Triple("textMuted on surface", colors.surface, colors.textMuted)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            NebulaSectionHeader(title = "Connect Hero State Matrix")
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                stateSamples.forEach { (label, state) ->
                    NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = typography.titleSmall, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(6.dp))
                                NebulaStatusPill(
                                    state = when (state) {
                                        is ConnectionState.Disconnected -> NebulaConnectionVisualState.DISCONNECTED
                                        is ConnectionState.Connecting, is ConnectionState.Reconnecting -> NebulaConnectionVisualState.CONNECTING
                                        is ConnectionState.Connected -> if (state.isDegraded) NebulaConnectionVisualState.DEGRADED else NebulaConnectionVisualState.CONNECTED
                                        else -> NebulaConnectionVisualState.ERROR
                                    },
                                    label = label
                                )
                            }
                            Box(modifier = Modifier.size(164.dp), contentAlignment = Alignment.Center) {
                                NebulaConnectHero(
                                    state = state,
                                    onClick = {}
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            NebulaSectionHeader(title = "Color Tokens & WCAG Contrast Audit")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tokenSwatches.forEach { (roleName, container, foreground) ->
                    val ratio = ContrastGuard.calculateContrastRatio(
                        colorToHex(foreground),
                        colorToHex(container)
                    )
                    val ratioText = String.format(Locale.US, "%.2f:1", ratio)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.md)
                            .background(colors.surface)
                            .border(0.75.dp, colors.borderSubtle, shapes.md)
                            .padding(horizontal = spacing.sm, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(shapes.sm)
                                .background(container)
                                .border(0.5.dp, colors.borderStrong, shapes.sm),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Aa", style = typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = foreground)
                        }
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(roleName, style = typography.labelLarge, color = colors.textPrimary)
                            Text(
                                "fg ${colorToHex(foreground)} / bg ${colorToHex(container)}",
                                style = typography.telemetryMono.copy(fontSize = 11.sp),
                                color = colors.textMuted
                            )
                        }
                        Text(
                            text = ratioText,
                            style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (ratio >= 4.5) colors.statusOk else if (ratio >= 3.0) colors.statusWarning else colors.statusError
                        )
                    }
                }
            }
        }

        item {
            NebulaSectionHeader(title = "Typography Scale (Variable + Mono tnum)")
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("displayLarge · Nebula", style = typography.displayLarge, color = colors.textPrimary)
                    Text("displayMedium · Servers", style = typography.displayMedium, color = colors.textPrimary)
                    Text("titleLarge · Tunnel Active", style = typography.titleLarge, color = colors.textPrimary)
                    Text("titleMedium · Frankfurt Alpha 01", style = typography.titleMedium, color = colors.textPrimary)
                    Text("titleSmall · Subscription Node", style = typography.titleSmall, color = colors.textSecondary)
                    Text("bodyLarge · End-to-end encrypted traffic routing across selected profiles.", style = typography.bodyLarge, color = colors.textPrimary)
                    Text("bodyMedium · Supporting all 5 bundled locales including Cyrillic and German umlauts: Защита · Безпека · Sicherheit · 已连接.", style = typography.bodyMedium, color = colors.textSecondary)
                    Text("bodySmall · Secondary metadata and helper text on $bgHex / $surfaceHex", style = typography.bodySmall, color = colors.textMuted)
                    Text("198.51.100.42:443   ↓ 24.8 MB/s   ↑ 6.4 MB/s   38 ms", style = typography.telemetryMono, color = colors.primary)
                }
            }
            Spacer(modifier = Modifier.height(spacing.xl))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectionHomePreviewTab() {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val icons = NebulaTheme.icons

    var connected by remember { mutableStateOf(true) }
    var splitChip by remember { mutableStateOf(true) }
    var adBlockChip by remember { mutableStateOf(true) }
    var killChip by remember { mutableStateOf(false) }

    val navDests = remember(icons) {
        listOf(
            NebulaNavDestination("home", "Home", icons.resolve(NebulaIconRole.HOME, false), icons.resolve(NebulaIconRole.HOME, true)),
            NebulaNavDestination("servers", "Servers", icons.resolve(NebulaIconRole.SERVERS, false), icons.resolve(NebulaIconRole.SERVERS, true)),
            NebulaNavDestination("routing", "Routing", icons.resolve(NebulaIconRole.ROUTING, false), icons.resolve(NebulaIconRole.ROUTING, true)),
            NebulaNavDestination("tools", "Tools", icons.resolve(NebulaIconRole.TOOLS, false), icons.resolve(NebulaIconRole.TOOLS, true)),
            NebulaNavDestination("settings", "Settings", icons.resolve(NebulaIconRole.SETTINGS, false), icons.resolve(NebulaIconRole.SETTINGS, true))
        )
    }

    val downSeries = remember { listOf(420_000L, 860_000L, 1_180_000L, 950_000L, 1_640_000L, 2_050_000L, 1_780_000L, 2_390_000L, 2_610_000L, 2_240_000L, 2_840_000L, 2_690_000L) }
    val upSeries = remember { listOf(90_000L, 180_000L, 240_000L, 210_000L, 330_000L, 420_000L, 380_000L, 490_000L, 530_000L, 470_000L, 610_000L, 580_000L) }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("NEBULA", style = typography.titleLarge.copy(letterSpacing = 1.6.sp), color = colors.textPrimary)
                        Text("sing-box tunnel · IPv4/IPv6", style = typography.bodySmall, color = colors.textMuted)
                    }
                    NebulaStatusPill(
                        state = if (connected) NebulaConnectionVisualState.CONNECTED else NebulaConnectionVisualState.DISCONNECTED,
                        label = if (connected) "Encrypted" else "Standby"
                    )
                }
            }

            item {
                NebulaStatusHeader(
                    downloadBps = if (connected) 2_690_000L else 0L,
                    uploadBps = if (connected) 580_000L else 0L,
                    durationSeconds = if (connected) 5120L else 0L,
                    pingMs = if (connected) 38L else 38L
                )
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NebulaConnectHero(
                        state = if (connected) ConnectionState.Connected("Frankfurt Alpha 01") else ConnectionState.Disconnected,
                        onClick = { connected = !connected }
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Text(
                        text = if (connected) "VLESS · REALITY · 198.51.100.42" else "Tap to connect to Frankfurt Alpha 01",
                        style = typography.telemetryMono,
                        color = if (connected) colors.primary else colors.textMuted
                    )
                }
            }

            item {
                NebulaServerCard(
                    name = "Frankfurt Alpha 01",
                    protocol = "VLESS",
                    pingMs = 38L,
                    isTesting = false,
                    isSelected = true,
                    isFavorite = true,
                    countryCode = "DE",
                    subscriptionName = "Nebula Cloud Demo",
                    onSelect = {},
                    onFavoriteToggle = {},
                    onMenuClick = {}
                )
            }

            item {
                NebulaTrafficChart(
                    downloadHistory = downSeries,
                    uploadHistory = upSeries
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NebulaFilterChip(text = "Split Routing", isSelected = splitChip, onClick = { splitChip = !splitChip }, badgeCount = 8)
                    NebulaFilterChip(text = "Ad & Tracker Block", isSelected = adBlockChip, onClick = { adBlockChip = !adBlockChip })
                    NebulaFilterChip(text = "Kill Switch", isSelected = killChip, onClick = { killChip = !killChip })
                }
            }
        }

        NebulaBottomNav(
            destinations = navDests,
            selectedId = "home",
            onSelect = {}
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectionServersPreviewTab() {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val icons = NebulaTheme.icons

    var filterChip by remember { mutableIntStateOf(0) }
    var subTab by remember { mutableIntStateOf(0) }

    val navDests = remember(icons) {
        listOf(
            NebulaNavDestination("home", "Home", icons.resolve(NebulaIconRole.HOME, false), icons.resolve(NebulaIconRole.HOME, true)),
            NebulaNavDestination("servers", "Servers", icons.resolve(NebulaIconRole.SERVERS, false), icons.resolve(NebulaIconRole.SERVERS, true)),
            NebulaNavDestination("routing", "Routing", icons.resolve(NebulaIconRole.ROUTING, false), icons.resolve(NebulaIconRole.ROUTING, true)),
            NebulaNavDestination("tools", "Tools", icons.resolve(NebulaIconRole.TOOLS, false), icons.resolve(NebulaIconRole.TOOLS, true)),
            NebulaNavDestination("settings", "Settings", icons.resolve(NebulaIconRole.SETTINGS, false), icons.resolve(NebulaIconRole.SETTINGS, true))
        )
    }

    val sampleServers = remember {
        listOf(
            SyntheticServerItem("1", "Frankfurt Alpha 01", "DE", "VLESS", 38L, "Nebula Cloud Demo", isSelected = true, isFavorite = true),
            SyntheticServerItem("2", "Amsterdam Core 04", "NL", "VLESS", 44L, "Nebula Cloud Demo", isFavorite = true),
            SyntheticServerItem("3", "Helsinki Nordic Node", "FI", "WIREGUARD", 59L, "Nordic Synthetic Demo"),
            SyntheticServerItem("4", "Zurich Privacy Vault", "CH", "TROJAN", 71L, "Nordic Synthetic Demo"),
            SyntheticServerItem("5", "Tokyo Low-Latency", "JP", "HYSTERIA2", 184L, "AsiaEdge Demo"),
            SyntheticServerItem("6", "Singapore Direct", "SG", "SHADOWSOCKS", 242L, "AsiaEdge Demo", isInsecure = true, hasTls = false)
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            item {
                NebulaSegmentedTabs(
                    tabs = listOf("Profiles", "Subscriptions"),
                    selectedIndex = subTab,
                    onTabSelected = { subTab = it },
                    badgeCounts = listOf(16, 3)
                )
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NebulaFilterChip("All", isSelected = filterChip == 0, onClick = { filterChip = 0 }, badgeCount = 16)
                    NebulaFilterChip("Favorites", isSelected = filterChip == 1, onClick = { filterChip = 1 }, badgeCount = 4)
                    NebulaFilterChip("VLESS", isSelected = filterChip == 2, onClick = { filterChip = 2 }, badgeCount = 7)
                    NebulaFilterChip("WireGuard", isSelected = filterChip == 3, onClick = { filterChip = 3 }, badgeCount = 3)
                }
            }
            item {
                NebulaSectionHeader(title = "Nebula Cloud Demo · Europe", actionText = "Ping All", onActionClick = {})
            }
            items(sampleServers, key = { it.id }) { srv ->
                NebulaServerCard(
                    name = srv.name,
                    protocol = srv.protocol,
                    pingMs = srv.pingMs,
                    isTesting = srv.isTesting,
                    isSelected = srv.isSelected,
                    isFavorite = srv.isFavorite,
                    countryCode = srv.countryCode,
                    subscriptionName = srv.subscriptionName,
                    isInsecure = srv.isInsecure,
                    hasTls = srv.hasTls,
                    onSelect = {},
                    onFavoriteToggle = {},
                    onMenuClick = {}
                )
            }
        }

        NebulaBottomNav(
            destinations = navDests,
            selectedId = "servers",
            onSelect = {}
        )
    }
}

private fun parseDirection(raw: String?): DesignDirection = when (raw?.lowercase()) {
    "clean_mono", "mono" -> DesignDirection.CLEAN_MONO
    "soft_material", "soft" -> DesignDirection.SOFT_MATERIAL
    else -> DesignDirection.AURORA_GLASS
}

private fun parseMode(raw: String?): ThemeMode = when (raw?.lowercase()) {
    "amoled", "oled" -> ThemeMode.AMOLED
    "light" -> ThemeMode.LIGHT
    else -> ThemeMode.DARK
}

private fun parseTab(raw: String?): LabTab = when (raw?.lowercase()) {
    "states" -> LabTab.STATES
    "home" -> LabTab.HOME
    "servers" -> LabTab.SERVERS
    else -> LabTab.COMPONENTS
}

private fun colorToHex(color: Color): String {
    val rgb = color.toArgb() and 0x00FFFFFF
    return String.format(Locale.US, "#%06X", rgb)
}
