package app.nebula.vpn.ui.doctor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import app.nebula.vpn.ui.theme.nebulaTween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.nebula.vpn.R
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaSnackbar
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.launch

@Composable
fun DoctorScreen(
    viewModel: DoctorViewModel,
    modifier: Modifier = Modifier
) {
    val checks by viewModel.checks.collectAsState()
    val isRunning by viewModel.isRunning.collectAsState()
    val verdict by viewModel.verdict.collectAsState()
    val isWearableTesting by viewModel.isWearableTesting.collectAsState()
    val wearableResult by viewModel.wearableTestResult.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val expandedChecks = remember { mutableStateMapOf<Int, Boolean>() }

    LaunchedEffect(Unit) {
        if (checks.isEmpty()) {
            viewModel.runDiagnostics()
        }
    }

    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    val passedCount = checks.count { it.isPassed }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data -> NebulaSnackbar(data) }
        },
        containerColor = Color.Transparent,
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            contentPadding = PaddingValues(
                start = spacing.md,
                end = spacing.md,
                top = spacing.xs,
                bottom = 24.dp
            ),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Summary Header Card
            item(key = "doctor_summary") {
                NebulaColumnCard(
                    accentHighlight = when {
                        verdict == null -> null
                        verdict?.isSuccess == true -> colors.statusOk
                        else -> colors.statusWarning
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = verdict?.title ?: stringResource(R.string.doctor_title),
                                style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            if (checks.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.doctor_summary_passed, passedCount, checks.size),
                                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (passedCount == checks.size) colors.statusOk else colors.statusWarning
                                )
                            }
                            verdict?.description?.let { desc ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = desc,
                                    style = typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        if (isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = colors.primary
                            )
                        } else {
                            NebulaIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.doctor_title),
                                tint = colors.primary,
                                onClick = { viewModel.runDiagnostics() }
                            )
                        }
                    }

                    if (checks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Text(
                            text = stringResource(R.string.doctor_tap_details),
                            style = typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            // Wearable Companion Test Card
            item(key = "doctor_wearable") {
                NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Watch,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Text(
                            text = stringResource(R.string.doctor_wearable_test_title),
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.doctor_wearable_instructions),
                        style = typography.bodySmall,
                        color = colors.textMuted
                    )

                    wearableResult?.let { result ->
                        Spacer(modifier = Modifier.height(spacing.xs))
                        val isPositive = result.contains("успешно", ignoreCase = true) ||
                            result.contains("success", ignoreCase = true)
                        NebulaBanner(
                            title = result,
                            tone = if (isPositive) NebulaBannerTone.SUCCESS else NebulaBannerTone.WARNING
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.sm))
                    NebulaPrimaryButton(
                        text = if (isWearableTesting) {
                            stringResource(R.string.doctor_wearable_test_running, 15)
                        } else {
                            stringResource(R.string.doctor_wearable_test_button)
                        },
                        isLoading = isWearableTesting,
                        enabled = !isWearableTesting,
                        onClick = { viewModel.runWearableTest() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Expandable Diagnostic Checklist Items
            itemsIndexed(checks, key = { idx, item -> "${idx}_${item.title}" }) { idx, check ->
                val isExpanded = expandedChecks[idx] == true
                DiagnosticChecklistCard(
                    check = check,
                    isExpanded = isExpanded,
                    onToggleExpand = { expandedChecks[idx] = !isExpanded },
                    onApplyFix = { fixId -> viewModel.applyFix(fixId) }
                )
            }

            // Copy Redacted Diagnostics Bundle
            item(key = "doctor_copy_report") {
                Spacer(modifier = Modifier.height(spacing.xs))
                NebulaSecondaryButton(
                    text = stringResource(R.string.copy_diagnostic_report),
                    leadingIcon = Icons.Default.ContentCopy,
                    onClick = {
                        val report = viewModel.generateRedactedDiagnosticsBundle()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Nebula Diagnostic Report", report))
                        scope.launch {
                            snackbarHostState.showSnackbar(context.getString(R.string.copy_diagnostic_report))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DiagnosticChecklistCard(
    check: DiagnosticCheckItem,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onApplyFix: (String) -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val motion = NebulaTheme.motion

    NebulaColumnCard(
        accentHighlight = if (check.isPassed) null else colors.statusWarning,
        onClick = onToggleExpand,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (check.isPassed) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (check.isPassed) colors.statusOk else colors.statusError,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = check.title,
                    style = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = check.details,
                    style = typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = if (isExpanded) Int.MAX_VALUE else 2
                )
            }
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = if (motion.isOff) {
                EnterTransition.None
            } else {
                fadeIn(nebulaTween(motion.durationSelection, false)) +
                    expandVertically(motion.snappySpring())
            },
            exit = if (motion.isOff) {
                ExitTransition.None
            } else {
                fadeOut(nebulaTween(motion.durationPress, false)) +
                    shrinkVertically(motion.snappySpring())
            }
        ) {
            Column(modifier = Modifier.padding(top = spacing.xs)) {
                Text(
                    text = explainCheckHint(check),
                    style = typography.bodySmall,
                    color = colors.textMuted
                )
                if (check.canFix && check.fixActionId != null) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    NebulaSecondaryButton(
                        text = when (check.fixActionId) {
                            "DISABLE_IPV6" -> stringResource(R.string.doctor_fix_ipv6)
                            "BLOCK_QUIC" -> stringResource(R.string.doctor_fix_quic)
                            "REQUEST_BATTERY" -> stringResource(R.string.doctor_fix_battery)
                            else -> stringResource(R.string.fix_issue)
                        },
                        onClick = { onApplyFix(check.fixActionId) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun explainCheckHint(check: DiagnosticCheckItem): String = when (check.fixActionId) {
    "DISABLE_IPV6" -> stringResource(R.string.settings_ipv6_mode_desc)
    "BLOCK_QUIC" -> stringResource(R.string.settings_block_quic_desc)
    "REQUEST_BATTERY" -> stringResource(R.string.doctor_wearable_test_desc)
    else -> check.details
}
