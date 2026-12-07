package app.nebula.vpn.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.NavigationStyle
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaIconRole
import app.nebula.vpn.ui.theme.NebulaTheme

data class NebulaNavDestination(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon
)

@Composable
fun NebulaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    val spacing = NebulaTheme.spacing
    val icons = NebulaTheme.icons

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .heightIn(min = 56.dp)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBackClick != null) {
            NebulaIconButton(
                icon = icons.resolve(NebulaIconRole.BACK),
                contentDescription = "Back",
                onClick = onBackClick,
                tint = colors.textPrimary
            )
            Spacer(modifier = Modifier.width(4.dp))
        } else {
            Spacer(modifier = Modifier.width(spacing.xs))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = if (onBackClick == null) {
                    typography.displayMedium
                } else {
                    typography.titleLarge
                },
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = actions
        )
    }
}

@Composable
fun NebulaBottomNav(
    destinations: List<NebulaNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    style: NavigationStyle = NavigationStyle.CLASSIC,
    showLabels: Boolean = true,
    indicatorStyle: String = "PILL"
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalThemeConfig.current.hapticFeedbackEnabled

    val effectiveShowLabels = showLabels && style != NavigationStyle.ICON_ONLY
    val resolvedIndicatorColor = when (indicatorStyle.uppercase()) {
        "NONE" -> Color.Transparent
        "LINE" -> colors.primary.copy(alpha = 0.14f)
        else -> colors.primaryContainer
    }

    if (style == NavigationStyle.FLOATING_PILL) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.surfaceElevated.copy(alpha = 0.94f),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                NavigationBar(
                    containerColor = Color.Transparent,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    destinations.forEach { dest ->
                        val isSelected = dest.id == selectedId
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                if (!isSelected && hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelect(dest.id)
                            },
                            alwaysShowLabel = effectiveShowLabels,
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) dest.selectedIcon else dest.icon,
                                    contentDescription = dest.label,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            label = if (effectiveShowLabels) {
                                {
                                    Text(
                                        text = dest.label,
                                        style = typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else null,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onPrimaryContainer,
                                selectedTextColor = colors.primary,
                                indicatorColor = resolvedIndicatorColor,
                                unselectedIconColor = colors.textMuted,
                                unselectedTextColor = colors.textMuted
                            )
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = colors.surface.copy(alpha = 0.96f),
            border = BorderStroke(0.5.dp, colors.borderSubtle)
        ) {
            NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars
            ) {
                destinations.forEach { dest ->
                    val isSelected = dest.id == selectedId
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = {
                            if (!isSelected && hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(dest.id)
                        },
                        alwaysShowLabel = effectiveShowLabels,
                        icon = {
                            Icon(
                                imageVector = if (isSelected) dest.selectedIcon else dest.icon,
                                contentDescription = dest.label,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = if (effectiveShowLabels) {
                            {
                                Text(
                                    text = dest.label,
                                    style = typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else null,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.onPrimaryContainer,
                            selectedTextColor = colors.primary,
                            indicatorColor = resolvedIndicatorColor,
                            unselectedIconColor = colors.textMuted,
                            unselectedTextColor = colors.textMuted
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun NebulaNavigationRail(
    destinations: List<NebulaNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    headerBadge: @Composable (() -> Unit)? = null
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalThemeConfig.current.hapticFeedbackEnabled

    NavigationRail(
        modifier = modifier.border(0.5.dp, colors.borderSubtle),
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        header = headerBadge?.let { badge -> { badge() } }
    ) {
        destinations.forEach { dest ->
            val isSelected = dest.id == selectedId
            NavigationRailItem(
                selected = isSelected,
                onClick = {
                    if (!isSelected && hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelect(dest.id)
                },
                icon = {
                    Icon(
                        imageVector = if (isSelected) dest.selectedIcon else dest.icon,
                        contentDescription = dest.label,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        style = typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = colors.onPrimaryContainer,
                    selectedTextColor = colors.primary,
                    indicatorColor = colors.primaryContainer,
                    unselectedIconColor = colors.textMuted,
                    unselectedTextColor = colors.textMuted
                )
            )
        }
    }
}
