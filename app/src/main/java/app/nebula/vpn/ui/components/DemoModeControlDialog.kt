package app.nebula.vpn.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.nebula.vpn.R
import app.nebula.vpn.core.demo.DemoConnectionPreset
import app.nebula.vpn.core.demo.DemoScenario
import app.nebula.vpn.ui.theme.NebulaTheme

@Composable
fun DemoModeControlDialog(
    scenario: DemoScenario,
    connectionPreset: DemoConnectionPreset,
    onSelectScenario: (DemoScenario) -> Unit,
    onSelectConnection: (DemoConnectionPreset) -> Unit,
    onExitDemo: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    val shapes = NebulaTheme.shapes

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = stringResource(R.string.demo_mode_title),
                style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.demo_mode_active_desc),
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )

                Text(
                    text = stringResource(R.string.demo_mode_scenario_title),
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DemoScenario.entries.forEach { item ->
                        val selected = item == scenario
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectScenario(item) },
                            label = { Text(item.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary.copy(alpha = 0.2f),
                                selectedLabelColor = colors.primary
                            )
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.demo_mode_connection_title),
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DemoConnectionPreset.entries.forEach { preset ->
                        val selected = preset == connectionPreset
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectConnection(preset) },
                            label = { Text(preset.name.replace('_', ' ')) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary.copy(alpha = 0.2f),
                                selectedLabelColor = colors.primary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        onExitDemo()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.statusError),
                    shape = shapes.button,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.demo_mode_exit),
                        color = colors.onPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_close), color = colors.primary)
            }
        }
    )
}
