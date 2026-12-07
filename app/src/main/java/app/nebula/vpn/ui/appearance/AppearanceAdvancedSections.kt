package app.nebula.vpn.ui.appearance

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewQuilt
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.R
import app.nebula.vpn.core.model.CardDensity
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.FontChoice
import app.nebula.vpn.core.model.HomeLayoutPreset
import app.nebula.vpn.core.model.IconStyle
import app.nebula.vpn.core.model.MonospaceFontChoice
import app.nebula.vpn.core.model.NavigationStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaOutlinedButton
import app.nebula.vpn.ui.components.NebulaSlider
import app.nebula.vpn.ui.components.NebulaSurfaceCard
import app.nebula.vpn.ui.components.NebulaSwitch
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlin.math.roundToInt

@Composable
fun HubSectionHeader(
    icon: ImageVector,
    title: String,
    sectionId: String? = null,
    onResetSection: ((String) -> Unit)? = null
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    val context = LocalContext.current
    val resetMsg = stringResource(R.string.appearance_section_reset_toast)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            style = typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (sectionId != null && onResetSection != null) {
            NebulaIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.appearance_reset_section),
                tint = colors.textMuted,
                onClick = {
                    onResetSection(sectionId)
                    Toast.makeText(context, resetMsg, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
fun HubToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) colors.textPrimary else colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        NebulaSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectControlAdvancedCard(
    activeTheme: ThemeConfig,
    viewModel: AppearanceViewModel,
    isAdvanced: Boolean
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = stringResource(R.string.appearance_connect_style),
                style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConnectControlStyle.entries.forEach { style ->
                    val label = when (style) {
                        ConnectControlStyle.CLASSIC_ORB -> "Orb"
                        ConnectControlStyle.ROUND_BUTTON -> "Round"
                        ConnectControlStyle.SQUIRCLE -> "Squircle"
                        ConnectControlStyle.PILL_TOGGLE -> "Pill"
                        ConnectControlStyle.MINIMAL_SWITCH -> "Switch"
                    }
                    NebulaFilterChip(
                        text = label,
                        isSelected = activeTheme.connectControlStyle == style,
                        onClick = { viewModel.setConnectControlStyle(style) }
                    )
                }
            }

            if (isAdvanced) {
                NebulaSlider(
                    label = stringResource(R.string.appearance_connect_scale, (activeTheme.connectControlScale * 100).roundToInt()),
                    valueText = "${(activeTheme.connectControlScale * 100).roundToInt()}%",
                    value = activeTheme.connectControlScale,
                    valueRange = 0.70f..1.40f,
                    onValueChange = { viewModel.setConnectControlScale(it) }
                )

                NebulaSlider(
                    label = stringResource(R.string.appearance_connect_glow, (activeTheme.connectControlGlowIntensity * 100).roundToInt()),
                    valueText = "${(activeTheme.connectControlGlowIntensity * 100).roundToInt()}%",
                    value = activeTheme.connectControlGlowIntensity,
                    valueRange = 0.0f..2.0f,
                    onValueChange = { viewModel.setConnectControlGlow(it) }
                )

                NebulaSlider(
                    label = stringResource(R.string.appearance_motion_speed, activeTheme.connectAnimationSpeed),
                    valueText = "${String.format("%.1f", activeTheme.connectAnimationSpeed)}x",
                    value = activeTheme.connectAnimationSpeed,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { viewModel.setConnectAnimationSpeed(it) }
                )

                HubToggleRow(
                    title = stringResource(R.string.appearance_connect_label),
                    checked = activeTheme.connectShowLabel,
                    onCheckedChange = { viewModel.setConnectShowLabel(it) }
                )

                Text(text = stringResource(R.string.appearance_connect_ring), style = typography.bodySmall, color = colors.textMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ORBIT", "DUAL", "SOLID").forEach { ring ->
                        NebulaFilterChip(
                            text = ring.lowercase().replaceFirstChar { it.uppercase() },
                            isSelected = activeTheme.connectRingStyle.equals(ring, true),
                            onClick = { viewModel.setConnectRingStyle(ring) }
                        )
                    }
                }

                Text(text = stringResource(R.string.appearance_connect_glow_style), style = typography.bodySmall, color = colors.textMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("CORONA", "PULSE", "SOFT").forEach { g ->
                        NebulaFilterChip(
                            text = g.lowercase().replaceFirstChar { it.uppercase() },
                            isSelected = activeTheme.connectGlowStyle.equals(g, true),
                            onClick = { viewModel.setConnectGlowStyle(g) }
                        )
                    }
                }

                Text(text = stringResource(R.string.appearance_connect_anim_style), style = typography.bodySmall, color = colors.textMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("BREATHE", "ORBIT", "CALM").forEach { a ->
                        NebulaFilterChip(
                            text = a.lowercase().replaceFirstChar { it.uppercase() },
                            isSelected = activeTheme.connectAnimationStyle.equals(a, true),
                            onClick = { viewModel.setConnectAnimationStyle(a) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeAndNavigationAdvancedSection(
    activeTheme: ThemeConfig,
    viewModel: AppearanceViewModel,
    showLayout: Boolean,
    showNav: Boolean,
    showServerList: Boolean
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        if (showLayout) {
            HubSectionHeader(
                icon = Icons.AutoMirrored.Rounded.ViewQuilt,
                title = stringResource(R.string.appearance_section_layout),
                sectionId = "HOME_LAYOUT",
                onResetSection = { viewModel.resetSection(it) }
            )
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(
                        text = stringResource(R.string.appearance_home_layout_preset),
                        style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            HomeLayoutPreset.MINIMAL to stringResource(R.string.appearance_layout_minimal),
                            HomeLayoutPreset.CLASSIC to stringResource(R.string.appearance_layout_classic),
                            HomeLayoutPreset.DASHBOARD to stringResource(R.string.appearance_layout_dashboard)
                        ).forEach { (preset, label) ->
                            NebulaFilterChip(
                                text = label,
                                isSelected = activeTheme.homeLayoutPreset == preset,
                                onClick = { viewModel.setHomeLayoutPreset(preset) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.appearance_home_modules_hint),
                        style = typography.bodySmall,
                        color = colors.textMuted
                    )

                    activeTheme.homeModuleOrder.forEachIndexed { idx, key ->
                        val label = when (key) {
                            "TELEMETRY_HEADER" -> stringResource(R.string.appearance_module_telemetry)
                            "CONNECT_CONTROL" -> stringResource(R.string.appearance_module_connect)
                            "QUICK_ACTIONS" -> stringResource(R.string.appearance_module_quick_actions)
                            "BANDWIDTH_CHART" -> stringResource(R.string.appearance_module_chart)
                            "SERVER_CARD" -> stringResource(R.string.appearance_module_server)
                            "SUBSCRIPTION_CARD" -> stringResource(R.string.appearance_module_sub)
                            "IP_INFO" -> stringResource(R.string.appearance_module_ip)
                            else -> key
                        }
                        val isConnect = key == "CONNECT_CONTROL"
                        val isVisible = activeTheme.isHomeModuleVisible(key)
                        val curSize = activeTheme.homeModuleSizes[key] ?: "NORMAL"

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.md)
                                .background(colors.surfaceElevated)
                                .border(0.75.dp, colors.borderSubtle, shapes.md)
                                .padding(horizontal = spacing.sm, vertical = spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = { viewModel.moveHomeModule(key, -1) },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    enabled = idx < activeTheme.homeModuleOrder.lastIndex,
                                    onClick = { viewModel.moveHomeModule(key, 1) },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                }
                                if (isConnect) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Locked",
                                        tint = colors.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp).size(18.dp)
                                    )
                                } else {
                                    NebulaSwitch(
                                        checked = isVisible,
                                        onCheckedChange = { viewModel.toggleHomeModuleVisibility(key) }
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "COMPACT" to stringResource(R.string.appearance_size_compact),
                                    "NORMAL" to stringResource(R.string.appearance_size_normal),
                                    "LARGE" to stringResource(R.string.appearance_size_large)
                                ).forEach { (szKey, szLabel) ->
                                    NebulaFilterChip(
                                        text = szLabel,
                                        isSelected = curSize.equals(szKey, true),
                                        onClick = { viewModel.setHomeModuleSize(key, szKey) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showNav) {
            HubSectionHeader(
                icon = Icons.Rounded.TouchApp,
                title = stringResource(R.string.appearance_section_navigation),
                sectionId = "NAVIGATION",
                onResetSection = { viewModel.resetSection(it) }
            )
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(
                        text = stringResource(R.string.appearance_navigation_style),
                        style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            NavigationStyle.CLASSIC to stringResource(R.string.appearance_nav_classic),
                            NavigationStyle.FLOATING_PILL to stringResource(R.string.appearance_nav_pill),
                            NavigationStyle.ICON_ONLY to stringResource(R.string.appearance_nav_icon_only)
                        ).forEach { (st, lbl) ->
                            NebulaFilterChip(
                                text = lbl,
                                isSelected = activeTheme.navigationStyle == st,
                                onClick = { viewModel.setNavigationStyle(st) }
                            )
                        }
                    }

                    HubToggleRow(
                        title = stringResource(R.string.appearance_nav_labels),
                        checked = activeTheme.navLabelsEnabled,
                        enabled = activeTheme.navigationStyle != NavigationStyle.ICON_ONLY,
                        onCheckedChange = { viewModel.setNavLabelsEnabled(it) }
                    )

                    Text(text = stringResource(R.string.appearance_nav_indicator), style = typography.bodySmall, color = colors.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PILL", "LINE", "NONE").forEach { ind ->
                            NebulaFilterChip(
                                text = ind.lowercase().replaceFirstChar { it.uppercase() },
                                isSelected = activeTheme.navIndicatorStyle.equals(ind, true),
                                onClick = { viewModel.setNavIndicatorStyle(ind) }
                            )
                        }
                    }

                    Text(text = stringResource(R.string.appearance_nav_tabs_order), style = typography.bodySmall, color = colors.textMuted)
                    activeTheme.navigationTabOrder.forEachIndexed { idx, tabKey ->
                        val isLocked = tabKey == "HOME" || tabKey == "SETTINGS"
                        val tabTitle = when (tabKey) {
                            "HOME" -> stringResource(R.string.nav_home)
                            "SERVERS" -> stringResource(R.string.nav_servers)
                            "ROUTING" -> stringResource(R.string.nav_routing)
                            "TOOLS" -> stringResource(R.string.nav_tools)
                            "SETTINGS" -> stringResource(R.string.nav_settings)
                            else -> tabKey
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.sm)
                                .background(colors.surfaceElevated)
                                .padding(horizontal = spacing.sm, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tabTitle,
                                style = typography.bodyMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                enabled = idx > 0,
                                onClick = { viewModel.moveNavTab(tabKey, -1) },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                enabled = idx < activeTheme.navigationTabOrder.lastIndex,
                                onClick = { viewModel.moveNavTab(tabKey, 1) },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                            }
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Locked",
                                    tint = colors.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp).size(18.dp)
                                )
                            } else {
                                NebulaSwitch(
                                    checked = activeTheme.isNavTabVisible(tabKey),
                                    onCheckedChange = { viewModel.toggleNavTabVisibility(tabKey) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showServerList) {
            HubSectionHeader(
                icon = Icons.Rounded.Dns,
                title = stringResource(R.string.appearance_section_server_list),
                sectionId = "SERVER_LIST",
                onResetSection = { viewModel.resetSection(it) }
            )
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = stringResource(R.string.appearance_card_density),
                        style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            CardDensity.COMPACT to stringResource(R.string.appearance_density_compact),
                            CardDensity.COMFORTABLE to stringResource(R.string.appearance_density_comfortable),
                            CardDensity.SPACIOUS to stringResource(R.string.appearance_density_spacious)
                        ).forEach { (dens, lbl) ->
                            NebulaFilterChip(
                                text = lbl,
                                isSelected = activeTheme.density == dens,
                                onClick = { viewModel.setDensity(dens) }
                            )
                        }
                    }

                    val details = activeTheme.serverListDetails
                    HubToggleRow(
                        title = stringResource(R.string.appearance_show_ping),
                        checked = details.showPing,
                        onCheckedChange = { v -> viewModel.updateServerListDetails { it.copy(showPing = v) } }
                    )
                    HubToggleRow(
                        title = stringResource(R.string.appearance_show_protocol),
                        checked = details.showProtocol,
                        onCheckedChange = { v -> viewModel.updateServerListDetails { it.copy(showProtocol = v) } }
                    )
                    HubToggleRow(
                        title = stringResource(R.string.appearance_show_flag),
                        checked = details.showCountryFlag,
                        onCheckedChange = { v -> viewModel.updateServerListDetails { it.copy(showCountryFlag = v) } }
                    )
                    HubToggleRow(
                        title = stringResource(R.string.appearance_show_sub),
                        checked = details.showSubscriptionName,
                        onCheckedChange = { v -> viewModel.updateServerListDetails { it.copy(showSubscriptionName = v) } }
                    )
                    HubToggleRow(
                        title = stringResource(R.string.appearance_latency_colors),
                        checked = details.latencyColorCoding,
                        onCheckedChange = { v -> viewModel.updateServerListDetails { it.copy(latencyColorCoding = v) } }
                    )

                    Text(text = stringResource(R.string.appearance_flag_style), style = typography.bodySmall, color = colors.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("EMOJI" to "Emoji Flag", "TEXT_CODE" to "ISO Code").forEach { (fs, lbl) ->
                            NebulaFilterChip(
                                text = lbl,
                                isSelected = details.flagStyle.equals(fs, true),
                                onClick = { viewModel.updateServerListDetails { it.copy(flagStyle = fs) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TypographyMotionIconsSection(
    activeTheme: ThemeConfig,
    viewModel: AppearanceViewModel,
    onPickCustomFont: () -> Unit,
    showTypography: Boolean,
    showMotion: Boolean,
    showIcons: Boolean
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        if (showTypography) {
            HubSectionHeader(
                icon = Icons.Rounded.FormatSize,
                title = stringResource(R.string.appearance_section_typography),
                sectionId = "TYPOGRAPHY",
                onResetSection = { viewModel.resetSection(it) }
            )
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(text = stringResource(R.string.appearance_font_choice), style = typography.titleSmall, color = colors.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NebulaFilterChip(
                            text = stringResource(R.string.appearance_font_roboto),
                            isSelected = activeTheme.fontChoice == FontChoice.VARIABLE,
                            onClick = { viewModel.setFontChoice(FontChoice.VARIABLE) }
                        )
                        NebulaFilterChip(
                            text = stringResource(R.string.appearance_font_system),
                            isSelected = activeTheme.fontChoice == FontChoice.SYSTEM,
                            onClick = { viewModel.setFontChoice(FontChoice.SYSTEM) }
                        )
                        if (!activeTheme.customFontName.isNullOrBlank()) {
                            NebulaFilterChip(
                                text = activeTheme.customFontName ?: "Custom",
                                isSelected = activeTheme.fontChoice == FontChoice.CUSTOM,
                                onClick = { viewModel.setFontChoice(FontChoice.CUSTOM) }
                            )
                        }
                    }

                    NebulaOutlinedButton(
                        text = stringResource(R.string.appearance_font_import),
                        onClick = onPickCustomFont,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(text = stringResource(R.string.appearance_font_mono), style = typography.bodySmall, color = colors.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NebulaFilterChip(
                            text = stringResource(R.string.appearance_font_mono_jetbrains),
                            isSelected = activeTheme.monospaceChoice == MonospaceFontChoice.VARIABLE_MONO,
                            onClick = { viewModel.setMonospaceChoice(MonospaceFontChoice.VARIABLE_MONO) }
                        )
                        NebulaFilterChip(
                            text = stringResource(R.string.appearance_font_mono_system),
                            isSelected = activeTheme.monospaceChoice == MonospaceFontChoice.DEFAULT,
                            onClick = { viewModel.setMonospaceChoice(MonospaceFontChoice.DEFAULT) }
                        )
                    }

                    NebulaSlider(
                        label = stringResource(R.string.appearance_ui_scale, (activeTheme.uiScale * 100).roundToInt()),
                        valueText = "${(activeTheme.uiScale * 100).roundToInt()}%",
                        value = activeTheme.uiScale,
                        valueRange = 0.85f..1.30f,
                        onValueChange = { viewModel.setUiScale(it) }
                    )
                    NebulaSlider(
                        label = stringResource(R.string.appearance_font_scale, (activeTheme.fontScale * 100).roundToInt()),
                        valueText = "${(activeTheme.fontScale * 100).roundToInt()}%",
                        value = activeTheme.fontScale,
                        valueRange = 0.85f..1.50f,
                        onValueChange = { viewModel.setFontScale(it) }
                    )
                    NebulaSlider(
                        label = stringResource(R.string.appearance_font_weight, activeTheme.fontWeightOffset),
                        valueText = "${activeTheme.fontWeightOffset}",
                        value = activeTheme.fontWeightOffset.toFloat(),
                        valueRange = -100f..200f,
                        steps = 5,
                        onValueChange = { viewModel.setFontWeightOffset((it / 50f).roundToInt() * 50) }
                    )
                    NebulaSlider(
                        label = stringResource(R.string.appearance_letter_spacing, (activeTheme.letterSpacingMultiplier * 100).roundToInt()),
                        valueText = "${(activeTheme.letterSpacingMultiplier * 100).roundToInt()}%",
                        value = activeTheme.letterSpacingMultiplier,
                        valueRange = 0.70f..1.50f,
                        onValueChange = { viewModel.setLetterSpacing(it) }
                    )
                    NebulaSlider(
                        label = stringResource(R.string.appearance_line_spacing, (activeTheme.lineSpacingMultiplier * 100).roundToInt()),
                        valueText = "${(activeTheme.lineSpacingMultiplier * 100).roundToInt()}%",
                        value = activeTheme.lineSpacingMultiplier,
                        valueRange = 0.80f..1.50f,
                        onValueChange = { viewModel.setLineSpacing(it) }
                    )
                }
            }
        }

        if (showMotion) {
            HubSectionHeader(
                icon = Icons.Rounded.Speed,
                title = stringResource(R.string.appearance_section_motion),
                sectionId = "MOTION",
                onResetSection = { viewModel.resetSection(it) }
            )
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(text = stringResource(R.string.appearance_motion_mode), style = typography.titleSmall, color = colors.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "FULL" to stringResource(R.string.appearance_motion_full),
                            "REDUCED" to stringResource(R.string.appearance_motion_reduced),
                            "OFF" to stringResource(R.string.appearance_motion_off)
                        ).forEach { (m, lbl) ->
                            NebulaFilterChip(
                                text = lbl,
                                isSelected = activeTheme.motionMode.equals(m, true),
                                onClick = { viewModel.setMotionMode(m) }
                            )
                        }
                    }

                    NebulaSlider(
                        label = stringResource(R.string.appearance_motion_speed, activeTheme.motionDurationMultiplier),
                        valueText = "${String.format("%.1f", activeTheme.motionDurationMultiplier)}x",
                        value = activeTheme.motionDurationMultiplier,
                        valueRange = 0.5f..1.5f,
                        onValueChange = { viewModel.setMotionSpeed(it) }
                    )

                    HubToggleRow(
                        title = stringResource(R.string.appearance_lite_mode),
                        subtitle = stringResource(R.string.appearance_lite_mode_desc),
                        checked = activeTheme.liteUiMode,
                        onCheckedChange = { viewModel.setLiteUiMode(it) }
                    )
                    HubToggleRow(
                        title = stringResource(R.string.appearance_haptics),
                        checked = activeTheme.hapticFeedbackEnabled,
                        onCheckedChange = { viewModel.setHapticFeedback(it) }
                    )
                }
            }
        }

        if (showIcons) {
            HubSectionHeader(
                icon = Icons.Rounded.Smartphone,
                title = stringResource(R.string.appearance_section_icons),
                sectionId = "ICONS",
                onResetSection = { viewModel.resetSection(it) }
            )
            NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(text = stringResource(R.string.appearance_icon_style), style = typography.titleSmall, color = colors.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconStyle.entries.forEach { st ->
                            NebulaFilterChip(
                                text = st.name.lowercase().replaceFirstChar { it.uppercase() },
                                isSelected = activeTheme.iconStyle == st,
                                onClick = { viewModel.setIconStyle(st) }
                            )
                        }
                    }

                    NebulaSlider(
                        label = stringResource(R.string.appearance_icon_scale, (activeTheme.iconScale * 100).roundToInt()),
                        valueText = "${(activeTheme.iconScale * 100).roundToInt()}%",
                        value = activeTheme.iconScale,
                        valueRange = 0.85f..1.25f,
                        onValueChange = { viewModel.setIconScale(it) }
                    )

                    Text(text = stringResource(R.string.appearance_launcher_icon), style = typography.titleSmall, color = colors.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Default" to "Emerald",
                            "Crimson" to "Crimson",
                            "Violet" to "Violet",
                            "Monochrome" to "Mono",
                            "Stealth" to "Stealth",
                            "Notes" to "Notes"
                        ).forEach { (alias, lbl) ->
                            NebulaFilterChip(
                                text = lbl,
                                isSelected = activeTheme.launcherIconAlias.equals(alias, true),
                                onClick = { viewModel.switchLauncherIcon(alias) }
                            )
                        }
                    }
                }
            }
        }
    }
}
