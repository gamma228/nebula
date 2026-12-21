package app.nebula.vpn.ui.components

import androidx.compose.ui.semantics.selected
import app.nebula.vpn.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.ui.theme.LocalReduceMotion
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaIconRole
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.theme.nebulaTween

/**
 * Redesigned Server Row (R2.4): Two-tier hierarchy eliminating R1 title truncation while preserving
 * all metadata (flag, name, protocol, optional subscription label, security badges, latency, actions).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NebulaServerCard(
    name: String,
    protocol: String,
    pingMs: Long?,
    isTesting: Boolean,
    isSelected: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    countryCode: String? = null,
    subscriptionName: String? = null,
    onPingClick: (() -> Unit)? = null,
    isInsecure: Boolean = false,
    hasTls: Boolean = true
) {
    val themeConfig = LocalThemeConfig.current
    val listDetails = themeConfig.serverListDetails
    val haptic = LocalHapticFeedback.current
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val density = app.nebula.vpn.ui.appearance.LocalInterface.current.rows
    val typography = NebulaTheme.typography
    val icons = NebulaTheme.icons
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current

    val effectiveCountryCode = remember(name, countryCode) { countryCode ?: detectCountryCode(name) }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> colors.borderActive
            isFocused -> colors.accent
            else -> colors.borderSubtle
        },
        animationSpec = nebulaTween(motion.durationSelection, reduceMotion),
        label = "ServerCardBorder"
    )

    val pingColor = when {
        !listDetails.latencyColorCoding -> colors.textSecondary
        pingMs == null -> colors.textMuted
        pingMs < 0 -> colors.statusError
        pingMs < 150 -> colors.statusOk
        pingMs < 400 -> colors.statusWarning
        else -> colors.statusError
    }

    val pingText = when {
        isTesting -> "..."
        pingMs == null -> "--"
        pingMs < 0 -> "—"
        else -> "$pingMs ${stringResource(R.string.phone_ms)}"
    }

    val subStatusText = listOfNotNull(name, protocol, subscriptionName,
        if (pingMs != null && listDetails.showPing) pingText else null).joinToString(", ")

    NebulaSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = listOf(60.dp, 66.dp, spacing.serverCardMinHeight, 92.dp)[density])
            .semantics(mergeDescendants = false) {
                role = Role.Button
                selected = isSelected
                contentDescription = subStatusText
            },
        shape = shapes.card,
        selected = isSelected,
        accentHighlight = borderColor,
        contentPaddingHorizontal = spacing.cardPaddingHorizontal,
        contentPaddingVertical = listOf(2.dp, 5.dp, spacing.sm, 16.dp)[density],
        onClick = {
            if (themeConfig.hapticFeedbackEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onSelect()
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Tier 1: Flag + Full Server Title + 48dp Star & Menu Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (listDetails.showCountryFlag) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSubtle, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (listDetails.flagStyle.equals("CODE", ignoreCase = true) && effectiveCountryCode != null) {
                            Text(
                                text = effectiveCountryCode.uppercase(),
                                style = typography.telemetryMono.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        } else {
                            Text(
                                text = getFlagEmoji(effectiveCountryCode),
                                fontSize = 16.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(spacing.sm))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSelected) {
                            Icon(
                                imageVector = icons.resolve(NebulaIconRole.CHECK),
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = name,
                            style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // 48dp Favorite action button
                NebulaIconButton(
                    icon = icons.resolve(if (isFavorite) NebulaIconRole.STAR_ON else NebulaIconRole.STAR_OFF),
                    contentDescription = stringResource(if (isFavorite) R.string.phone_fav_remove else R.string.phone_fav_add),
                    tint = if (isFavorite) colors.statusWarning else colors.textMuted,
                    onClick = {
                        if (themeConfig.hapticFeedbackEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onFavoriteToggle()
                    }
                )

                // 48dp Server options action button
                NebulaIconButton(
                    icon = icons.resolve(NebulaIconRole.MORE),
                    contentDescription = stringResource(R.string.phone_server_options),
                    tint = colors.textMuted,
                    onClick = onMenuClick
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Tier 2: Protocol + Security + Subscription badge (left) and Latency Pill (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (listDetails.showProtocol) {
                        val useContrastPill = isSelected && colors.surfaceStyle == SurfaceStyle.TONAL
                        Box(
                            modifier = Modifier
                                .clip(shapes.chip)
                                .background(if (useContrastPill) colors.surface else colors.primaryContainer)
                                .then(
                                    if (useContrastPill) Modifier.border(1.dp, colors.borderSubtle, shapes.chip) else Modifier
                                )
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = protocol.uppercase(),
                                style = typography.telemetryMono.copy(fontWeight = FontWeight.Bold),
                                color = if (useContrastPill) colors.textPrimary else colors.onPrimaryContainer,
                                maxLines = 1
                            )
                        }
                    }

                    if (listDetails.showSubscriptionName && !subscriptionName.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(shapes.chip)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.borderSubtle, shapes.chip)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = subscriptionName,
                                style = typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (listDetails.showSecurityBadges) {
                        if (isInsecure) {
                            Box(
                                modifier = Modifier
                                    .clip(shapes.chip)
                                    .background(colors.statusWarningContainer)
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "NO CERT",
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.statusWarning
                                )
                            }
                        } else if (!hasTls) {
                            Box(
                                modifier = Modifier
                                    .clip(shapes.chip)
                                    .background(colors.statusErrorContainer)
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "NO TLS",
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.statusError
                                )
                            }
                        }
                    }
                }

                if (listDetails.showPing) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
                            .clip(shapes.chip)
                            .background(pingColor.copy(alpha = if (colors.isDark) 0.14f else 0.10f))
                            .border(1.dp, pingColor.copy(alpha = 0.30f), shapes.chip)
                            .then(
                                if (onPingClick != null && !isTesting) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(color = pingColor)
                                    ) {
                                        if (themeConfig.hapticFeedbackEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onPingClick()
                                    }
                                } else Modifier
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.6.dp,
                                color = colors.accent
                            )
                        } else {
                            Text(
                                text = pingText,
                                style = typography.telemetryMono.copy(fontWeight = FontWeight.SemiBold),
                                color = pingColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

private val countryCodeRules: List<Pair<Regex, String>> = listOf(
    Regex("""\b(герман\w*|germany|de|frankfurt|munich|berlin)\b""", RegexOption.IGNORE_CASE) to "DE",
    Regex("""\b(нидерланд\w*|netherlands|nl|амстердам\w*|amsterdam)\b""", RegexOption.IGNORE_CASE) to "NL",
    Regex("""\b(сша|usa|united states|us|new york|los angeles|miami|chicago)\b""", RegexOption.IGNORE_CASE) to "US",
    Regex("""\b(росси\w*|russia|ru|москв\w*|moscow)\b""", RegexOption.IGNORE_CASE) to "RU",
    Regex("""\b(финлянд\w*|finland|fi|helsinki)\b""", RegexOption.IGNORE_CASE) to "FI",
    Regex("""\b(швеци\w*|sweden|se|stockholm)\b""", RegexOption.IGNORE_CASE) to "SE",
    Regex("""\b(польш\w*|poland|pl|warsaw)\b""", RegexOption.IGNORE_CASE) to "PL",
    Regex("""\b(латви\w*|latvia|lv|riga)\b""", RegexOption.IGNORE_CASE) to "LV",
    Regex("""\b(турци\w*|turkey|tr|istanbul)\b""", RegexOption.IGNORE_CASE) to "TR",
    Regex("""\b(казах\w*|kazakhstan|kz|almaty)\b""", RegexOption.IGNORE_CASE) to "KZ",
    Regex("""\b(япон\w*|japan|jp|tokyo|osaka)\b""", RegexOption.IGNORE_CASE) to "JP",
    Regex("""\b(сингапур\w*|singapore|sg)\b""", RegexOption.IGNORE_CASE) to "SG",
    Regex("""\b(франци\w*|france|fr|paris)\b""", RegexOption.IGNORE_CASE) to "FR",
    Regex("""\b(британ\w*|united kingdom|uk|gb|лондон\w*|london)\b""", RegexOption.IGNORE_CASE) to "GB",
    Regex("""\b(швейцар\w*|switzerland|ch|zurich)\b""", RegexOption.IGNORE_CASE) to "CH",
    Regex("""\b(канад\w*|canada|ca|toronto)\b""", RegexOption.IGNORE_CASE) to "CA",
    Regex("""\b(австр\w*|australia|au|sydney)\b""", RegexOption.IGNORE_CASE) to "AU",
    Regex("""\b(коре\w*|korea|kr|seoul)\b""", RegexOption.IGNORE_CASE) to "KR",
    Regex("""\b(бразил\w*|brazil|br|sao paulo)\b""", RegexOption.IGNORE_CASE) to "BR",
    Regex("""\b(инди\w*|india|in|mumbai)\b""", RegexOption.IGNORE_CASE) to "IN"
)

fun detectCountryCode(name: String): String? {
    for ((regex, code) in countryCodeRules) {
        if (regex.containsMatchIn(name)) return code
    }
    return null
}

private fun getFlagEmoji(countryCode: String?): String {
    if (countryCode == null || countryCode.length != 2) return "🌐"
    val firstChar = Character.codePointAt(countryCode.uppercase(), 0) - 0x41 + 0x1F1E6
    val secondChar = Character.codePointAt(countryCode.uppercase(), 1) - 0x41 + 0x1F1E6
    return String(Character.toChars(firstChar)) + String(Character.toChars(secondChar))
}
