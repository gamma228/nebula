package app.nebula.vpn.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.R
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaOrb
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.launch

data class OnboardingImportStatus(
    val isSuccess: Boolean,
    val message: String
)

private data class OnboardingDirectionOption(
    val presetId: String,
    val direction: DesignDirection,
    val title: String,
    val swatches: List<Color>
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    currentLanguageCode: String = "en",
    activeDirection: DesignDirection = DesignDirection.AURORA_GLASS,
    hasNotificationPermission: Boolean = true,
    onSelectLanguage: (String) -> Unit = {},
    onSelectDirection: (String) -> Unit = {},
    onImportLink: suspend (String) -> OnboardingImportStatus = {
        OnboardingImportStatus(false, "")
    },
    onRequestNotificationPermission: () -> Unit = {},
    onComplete: (routingPresetDirectRu: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var step by remember { mutableIntStateOf(0) }
    var selectedDirectRu by remember { mutableStateOf(true) }
    var importUrl by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var importStatus by remember { mutableStateOf<OnboardingImportStatus?>(null) }

    val totalSteps = 4
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    val directionOptions = remember {
        listOf(
            OnboardingDirectionOption(
                presetId = "aurora_glass",
                direction = DesignDirection.AURORA_GLASS,
                title = "Aurora Glass",
                swatches = listOf(Color(0xFF070B12), Color(0xFF38BDF8), Color(0xFFA78BFA))
            ),
            OnboardingDirectionOption(
                presetId = "clean_mono",
                direction = DesignDirection.CLEAN_MONO,
                title = "Clean Mono",
                swatches = listOf(Color(0xFF090B0E), Color(0xFF10B981), Color(0xFF38BDF8))
            ),
            OnboardingDirectionOption(
                presetId = "soft_material",
                direction = DesignDirection.SOFT_MATERIAL,
                title = "Soft Material",
                swatches = listOf(Color(0xFF12151C), Color(0xFF60A5FA), Color(0xFF34D399))
            )
        )
    }

    val languageOptions = remember {
        listOf(
            "en" to "English",
            "ru" to "Русский",
            "uk" to "Українська",
            "zh-CN" to "简体中文",
            "de" to "Deutsch"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = spacing.lg, vertical = spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Step Bar + Skip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.onboarding_step_counter, step + 1, totalSteps),
                style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textMuted
            )

            // Progress pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(totalSteps) { index ->
                    val active = index <= step
                    Box(
                        modifier = Modifier
                            .width(if (index == step) 22.dp else 8.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (active) colors.primary else colors.borderSubtle)
                    )
                }
            }

            TextButton(
                onClick = { onComplete(selectedDirectRu) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_skip),
                    style = typography.labelLarge,
                    color = colors.textMuted
                )
            }
        }

        // Scrollable Step Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center
        ) {
            val motion = NebulaTheme.motion
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (motion.isOff) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val d = motion.durationSelection
                        fadeIn(tween(d)) togetherWith fadeOut(tween(d))
                    }
                },
                label = "onboarding_step"
            ) { currentStep ->
                when (currentStep) {
                    0 -> {
                        // Step 0: Welcome & Language Selection
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.md)
                        ) {
                            NebulaOrb(
                                state = ConnectionState.Connected("Nebula", 0L),
                                onClick = { step = 1 },
                                size = 148.dp
                            )
                            Spacer(modifier = Modifier.height(spacing.sm))
                            Box(
                                modifier = Modifier
                                    .clip(shapes.chip)
                                    .background(colors.primaryContainer)
                                    .border(1.dp, colors.primary.copy(alpha = 0.35f), shapes.chip)
                                    .padding(horizontal = spacing.sm, vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_hero_badge),
                                    style = typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    ),
                                    color = colors.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(spacing.md))
                            Text(
                                text = stringResource(R.string.onboarding_welcome),
                                style = typography.displayLarge.copy(fontSize = 26.sp),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            Text(
                                text = stringResource(R.string.onboarding_welcome_desc),
                                style = typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.lg))
                            Text(
                                text = stringResource(R.string.onboarding_language_select),
                                style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                languageOptions.forEach { (code, label) ->
                                    NebulaFilterChip(
                                        text = label,
                                        isSelected = currentLanguageCode.equals(code, ignoreCase = true) ||
                                            (code == "zh-CN" && currentLanguageCode == "zh"),
                                        onClick = { onSelectLanguage(code) }
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        // Step 1: Visual Style Direction & Default Routing Strategy
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.md)
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_theme_title),
                                style = typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.xxs))
                            Text(
                                text = stringResource(R.string.onboarding_theme_desc),
                                style = typography.bodySmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.md))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                directionOptions.forEach { option ->
                                    val isSelected = activeDirection == option.direction
                                    NebulaColumnCard(
                                        selected = isSelected,
                                        accentHighlight = if (isSelected) colors.primary else null,
                                        onClick = { onSelectDirection(option.presetId) },
                                        contentPaddingHorizontal = spacing.sm,
                                        contentPaddingVertical = spacing.sm,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            option.swatches.forEach { swatch ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clip(CircleShape)
                                                        .background(swatch)
                                                        .border(1.dp, colors.borderSubtle, CircleShape)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(spacing.xs))
                                        Text(
                                            text = option.title,
                                            style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) colors.primary else colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(spacing.lg))
                            Text(
                                text = stringResource(R.string.onboarding_routing_preset),
                                style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            StrategyOptionCard(
                                title = stringResource(R.string.onboarding_preset_russia_direct),
                                subtitle = stringResource(R.string.preset_russia_direct_desc),
                                isSelected = selectedDirectRu,
                                onClick = { selectedDirectRu = true }
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            StrategyOptionCard(
                                title = stringResource(R.string.onboarding_preset_global_proxy),
                                subtitle = stringResource(R.string.app_mode_global_desc),
                                isSelected = !selectedDirectRu,
                                onClick = { selectedDirectRu = false }
                            )
                        }
                    }

                    2 -> {
                        // Step 2: Optional First Subscription or Server Import
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.md)
                        ) {
                            IconBadgeCircle(icon = Icons.Default.VpnKey)
                            Spacer(modifier = Modifier.height(spacing.md))
                            Text(
                                text = stringResource(R.string.onboarding_sub_title),
                                style = typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            Text(
                                text = stringResource(R.string.onboarding_sub_desc),
                                style = typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.md))

                            OutlinedTextField(
                                value = importUrl,
                                onValueChange = {
                                    importUrl = it
                                    importStatus = null
                                },
                                label = { Text(stringResource(R.string.onboarding_sub_url_hint)) },
                                singleLine = true,
                                shape = shapes.md,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.primary,
                                    unfocusedBorderColor = colors.borderSubtle,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(spacing.sm))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                NebulaSecondaryButton(
                                    text = stringResource(R.string.common_paste),
                                    leadingIcon = Icons.Default.ContentPaste,
                                    onClick = {
                                        clipboardManager.getText()?.text?.trim()?.let {
                                            importUrl = it
                                            importStatus = null
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                NebulaPrimaryButton(
                                    text = stringResource(R.string.servers_add_dialog_import),
                                    isLoading = isImporting,
                                    enabled = importUrl.isNotBlank() && !isImporting,
                                    onClick = {
                                        scope.launch {
                                            isImporting = true
                                            importStatus = onImportLink(importUrl.trim())
                                            isImporting = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            importStatus?.let { result ->
                                Spacer(modifier = Modifier.height(spacing.sm))
                                NebulaBanner(
                                    title = result.message,
                                    tone = if (result.isSuccess) NebulaBannerTone.SUCCESS else NebulaBannerTone.ERROR
                                )
                            }
                        }
                    }

                    else -> {
                        // Step 3: Permission Explanations
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.md)
                        ) {
                            IconBadgeCircle(icon = Icons.Default.Shield)
                            Spacer(modifier = Modifier.height(spacing.md))
                            Text(
                                text = stringResource(R.string.onboarding_perm_title),
                                style = typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            Text(
                                text = stringResource(R.string.onboarding_perm_desc),
                                style = typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(spacing.md))

                            PermissionExplainCard(
                                icon = Icons.Default.Shield,
                                title = stringResource(R.string.onboarding_perm_vpn_title),
                                description = stringResource(R.string.onboarding_perm_vpn_desc)
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            PermissionExplainCard(
                                icon = if (hasNotificationPermission) {
                                    Icons.Default.CheckCircle
                                } else {
                                    Icons.Default.NotificationsActive
                                },
                                title = stringResource(R.string.onboarding_perm_notif_title),
                                description = stringResource(R.string.onboarding_perm_notif_desc),
                                actionLabel = if (hasNotificationPermission) {
                                    stringResource(R.string.onboarding_perm_notif_granted)
                                } else {
                                    stringResource(R.string.onboarding_perm_notif_grant)
                                },
                                isGranted = hasNotificationPermission,
                                onActionClick = if (hasNotificationPermission) null else onRequestNotificationPermission
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        // Bottom Navigation Row (Back / Continue or Get Started)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            if (step > 0) {
                NebulaSecondaryButton(
                    text = stringResource(R.string.common_back),
                    onClick = { step -= 1 },
                    modifier = Modifier.weight(1f)
                )
            }
            NebulaPrimaryButton(
                text = if (step < totalSteps - 1) {
                    stringResource(R.string.common_next)
                } else {
                    stringResource(R.string.onboarding_get_started)
                },
                onClick = {
                    if (step < totalSteps - 1) {
                        step += 1
                    } else {
                        onComplete(selectedDirectRu)
                    }
                },
                modifier = Modifier.weight(1.4f)
            )
        }
    }
}

@Composable
private fun IconBadgeCircle(icon: ImageVector) {
    val colors = NebulaTheme.colors
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(colors.primaryContainer)
            .border(1.dp, colors.primary.copy(alpha = 0.4f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(36.dp)
        )
    }
}

@Composable
private fun StrategyOptionCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography

    NebulaColumnCard(
        selected = isSelected,
        accentHighlight = if (isSelected) colors.primary else null,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            style = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun PermissionExplainCard(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    isGranted: Boolean = false,
    onActionClick: (() -> Unit)? = null
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    NebulaColumnCard(
        accentHighlight = if (isGranted) colors.statusOk else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isGranted) colors.statusOk else colors.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        if (actionLabel != null) {
            Spacer(modifier = Modifier.height(spacing.xs))
            if (onActionClick != null) {
                NebulaSecondaryButton(
                    text = actionLabel,
                    onClick = onActionClick,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = actionLabel,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.statusOk
                )
            }
        }
    }
}
