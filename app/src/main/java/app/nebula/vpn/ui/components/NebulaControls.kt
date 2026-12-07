package app.nebula.vpn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nebula.vpn.ui.theme.LocalReduceMotion
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.theme.nebulaTween

@Composable
fun NebulaSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    badgeCounts: List<Int?> = emptyList()
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalThemeConfig.current.hapticFeedbackEnabled
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.button)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSubtle, shapes.button)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { index, title ->
            val isSelected = index == selectedIndex
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) colors.primaryContainer else colors.surfaceElevated,
                animationSpec = nebulaTween(motion.durationSelection, reduceMotion),
                label = "segBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) colors.onPrimaryContainer else colors.textSecondary,
                animationSpec = nebulaTween(motion.durationSelection, reduceMotion),
                label = "segTxt"
            )
            val count = badgeCounts.getOrNull(index)

            val segWeight = if (tabs.size >= 4) {
                if (count != null && count > 0) 1.15f else 0.90f
            } else 1f

            Row(
                modifier = Modifier
                    .weight(segWeight)
                    .heightIn(min = 44.dp)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(shapes.button)
                    .background(bgColor)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.dp, colors.primary.copy(alpha = 0.45f), shapes.button)
                        } else Modifier
                    )
                    .semantics { role = Role.Tab }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = colors.primary)
                    ) {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onTabSelected(index)
                    }
                    .padding(horizontal = if (tabs.size >= 4) 4.dp else 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    style = (if (tabs.size >= 4) typography.labelMedium else typography.labelLarge).copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )

                if (count != null && count > 0) {
                    Spacer(modifier = Modifier.width(if (tabs.size >= 4) 3.dp else 6.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.primary else colors.surfaceContainerHigh)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$count",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelected) colors.onPrimary else colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NebulaFilterChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int? = null
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalThemeConfig.current.hapticFeedbackEnabled
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current

    val chipBgColor by animateColorAsState(
        targetValue = if (isSelected) colors.primaryContainer else colors.surfaceElevated,
        animationSpec = nebulaTween(motion.durationPress, reduceMotion),
        label = "chipBg"
    )
    val chipBorderColor by animateColorAsState(
        targetValue = if (isSelected) colors.primary else colors.borderSubtle,
        animationSpec = nebulaTween(motion.durationPress, reduceMotion),
        label = "chipBorder"
    )
    val chipTextColor by animateColorAsState(
        targetValue = if (isSelected) colors.onPrimaryContainer else colors.textSecondary,
        animationSpec = nebulaTween(motion.durationPress, reduceMotion),
        label = "chipText"
    )

    // Outer 48dp touch envelope while keeping crisp 36dp visual capsule height
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shapes.chip)
            .semantics { role = Role.Checkbox }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.primary)
            ) {
                if (hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(shapes.chip)
                .background(chipBgColor)
                .border(1.dp, chipBorderColor, shapes.chip)
                .padding(horizontal = spacing.sm, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = chipTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (badgeCount != null && badgeCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.primary else colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$badgeCount",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) colors.onPrimary else colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun NebulaSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalThemeConfig.current.hapticFeedbackEnabled
    val colors = NebulaTheme.colors

    Switch(
        checked = checked,
        onCheckedChange = {
            if (hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onCheckedChange(it)
        },
        enabled = enabled,
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPrimary,
            checkedTrackColor = colors.primary,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.surfaceElevated,
            uncheckedBorderColor = colors.borderStrong
        )
    )
}

@Composable
fun NebulaSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueText,
                style = typography.telemetryMono,
                color = colors.primary
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceContainerHigh,
                activeTickColor = colors.onPrimary,
                inactiveTickColor = colors.borderStrong
            )
        )
    }
}

@Composable
fun NebulaTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    NebulaSegmentedTabs(
        tabs = tabs,
        selectedIndex = selectedIndex,
        onTabSelected = onTabSelected,
        modifier = modifier
    )
}
