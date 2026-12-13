package app.nebula.vpn.ui.designlab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

@Composable
internal fun PlatformDesignLabScreen(
    initialDirection: String?,
    initialMode: String?,
    initialTab: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onBack()
    }
}
