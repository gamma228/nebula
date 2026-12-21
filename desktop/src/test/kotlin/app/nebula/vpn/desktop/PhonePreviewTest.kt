package app.nebula.vpn.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.Scenery
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.ui.phone.*
import app.nebula.vpn.ui.theme.*
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File

/** Render the actual portable components with fixture values. No device, accounts or network. */
class PhonePreviewTest {
    @Test fun contrastAndStates() {
        for (color in listOf(Color.White, Color.Yellow, Color.Green, Color.Black, Color(0xff777777), Color(0xff00d084))) {
            check(Polaris.contrast(color, Polaris.onAccent(color)) >= 4.5f)
            check(Polaris.contrast(color, Polaris.ink(color, color)) >= 4.5f)
        }
        check(Polaris.time(-1) == "00:00:00")
        check(Polaris.time(3600) == "01:00:00")
        check(Polaris.time(360000) == "100:00:00")
        check(Phase.of(ConnectionState.Reconnecting) == Phase.Retrying)
        check(Phase.of(ConnectionState.Connected("test", isDegraded = true)) == Phase.Degraded)
        check(Phase.of(ConnectionState.Error("test")) == Phase.Failed)
    }
    @Test fun renderPhoneStates() {
        val out = File("build/reports/polaris").apply { mkdirs() }
        fun capture(file: String, width: Int, height: Int, online: Boolean, font: Float = 1f, light: Boolean = false, scenery: Scenery = Scenery.FLOW) {
            val state = if (online) ConnectionState.Connected("Amsterdam") else ConnectionState.Disconnected
            val scene = ImageComposeScene(width = width * 2, height = height * 2, density = Density(2f, font)) {
                val base = LocalNebulaColors.current
                val palette = if (light) base.copy(background = Color(0xfff2f6fa), surface = Color.White,
                    surfaceElevated = Color(0xffe6f4f2), textPrimary = Color(0xff122036), textSecondary = Color(0xff475569),
                    textMuted = Color(0xff586879), primary = Color(0xff007458), accent = Color(0xff007baa),
                    statusOk = Color(0xff007458), onStatusOk = Color.White, connConnected = Color(0xff007458),
                    borderSubtle = Color(0xffcbd5e1), chartDownload = Color(0xff047857), chartUpload = Color(0xff165abc),
                    isDark = false) else base.copy(background = Color.Black, surface = Color(0xff090e14),
                    primary = Color(0xff00d084), accent = Color(0xff06b6d4), statusOk = Color(0xff00d084),
                    connConnected = Color(0xff00d084), chartDownload = Color(0xff00d084),
                    chartUpload = Color(0xff06b6d4), isAmoled = true)
                val icons = listOf(Icons.Default.Home, Icons.Default.Dns, Icons.Default.Route, Icons.Default.Build, Icons.Default.Settings)
                val tabs = listOf("Главная", "Серверы", "Правила", "Утилиты", "Опции").mapIndexed { i, label ->
                    PhoneTab(i.toString(), label, icons[i], icons[i])
                }
                MaterialTheme {
                    CompositionLocalProvider(LocalNebulaColors provides palette, LocalNebulaTypography provides createNebulaTypography()) {
                        Box(Modifier.fillMaxSize().background(palette.background)) {
                        PolarisSky(Phase.of(state), false, Modifier.fillMaxSize(), scenery)
                        Column(Modifier.fillMaxSize()) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) { PhoneBrand("", palette.primary, null) {} }
                                    Text("v2.0.4", color = palette.textSecondary, style = LocalNebulaTypography.current.labelSmall)
                                    Icon(Icons.Default.Tune, null, tint = palette.textPrimary, modifier = Modifier.size(48.dp).padding(12.dp))
                                }
                                Spacer(Modifier.height(8.dp))
                                TimerStatus(if (online) 1546 else 0, if (online) "Подключено" else "Отключено",
                                    Phase.of(state), false, height < 700)
                                Spacer(Modifier.height(8.dp))
                                OrbitControl(state, if (online) "Отключить" else "Подключить",
                                    if (online) Icons.Default.VerifiedUser else Icons.Default.PowerSettingsNew, {},
                                    quiet = false, compact = height < 700, scale = 1f, intensity = 1f, animationSpeed = 1f)
                                Spacer(Modifier.height(16.dp))
                                RateSummary(if (online) TrafficStats(364068, 12582912, 37000000, 540000000) else TrafficStats(),
                                    "Трафик", "Загрузка", "Отдача", false) {}
                            }
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                ServerDock(if (font > 1f) "Амстердам • Нидерланды • Длинное название профиля" else "Амстердам",
                                    "VLESS · Reality", "NL", 38L, true, false, "мс", "Сменить", "Проверить пинг", "Избранное", {}, {}, {})
                            }
                            PhoneTabs(tabs, "0", true, "PILL", true) { }
                        }
                        }
                    }
                }
            }
            try {
                val png = scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!
                check(png.bytes.size > 16_000)
                File(out, "$file.png").writeBytes(png.bytes)
            } finally { scene.close() }
        }
        Scenery.entries.forEach { capture(it.name.lowercase(), 360, 720, true, scenery = it) }
        capture("connected", 390, 790, true)
        capture("light", 360, 640, false, light = true)
        capture("compact", 320, 600, true, 1.35f)
        capture("large_type", 360, 1120, true, 1.6f)
    }
}
