package app.nebula.vpn.core.theme

import app.nebula.vpn.core.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Portable appearance values only. Device paths, fonts, media and app settings stay local. */
@Serializable
data class ThemeExchange(
    val schema: Int, val name: String, val mode: ThemeMode,
    val primary: String, val accent: String, val scenery: Scenery,
    val button: ConnectControlStyle, val connected: String? = null, val status: String? = null,
    val systemColor: Boolean = false, val screen: Map<String, Boolean> = emptyMap(),
    val dim: Float = 0.3f, val blur: Int = 0, val direction: DesignDirection = DesignDirection.AURORA_GLASS
) {
    companion object {
        const val LIMIT = 8192
        val keys = listOf("TIMER", "STATUS", "TELEMETRY_HEADER", "FOLDERS", "SELECTORS")
        private val hex = Regex("#[a-fA-F0-9]{6}")

        fun encode(t: ThemeConfig): String {
            val value = ThemeExchange(1, t.name.trim().take(40), t.mode, t.primaryColorHex, t.accentColorHex,
                t.scenery, t.connectControlStyle, t.connectedButtonHex, t.connectedStatusHex,
                t.dynamicMaterialYou, t.homeModuleVisibility.filterKeys { it in keys },
                t.backgroundDimAlpha, t.backgroundBlurRadius, t.direction)
            return Json.encodeToString(serializer(), value)
        }

        fun decode(text: String, base: ThemeConfig): ThemeConfig {
            require(text.length <= LIMIT && text.toByteArray().size <= LIMIT)
            val t = Json.decodeFromString(serializer(), text)
            require(t.schema == 1 && t.name.isNotBlank() && t.name.length <= 40 && t.name.none { it.isISOControl() })
            require(listOfNotNull(t.primary, t.accent, t.connected, t.status).all(hex::matches))
            require(t.screen.keys.all { it in keys } && t.dim in 0f..0.95f && t.blur in 0..25)
            return base.copy(name = t.name, mode = t.mode, primaryColorHex = t.primary, accentColorHex = t.accent,
                direction = t.direction, dynamicMaterialYou = t.systemColor, scenery = t.scenery,
                backgroundType = BackgroundType.SOLID, backgroundImageUri = null, backgroundOverrideHex = "",
                surfaceOverrideHex = "", textPrimaryOverrideHex = "", connectedButtonHex = t.connected,
                connectedStatusHex = t.status, connectControlStyle = t.button,
                backgroundDimAlpha = t.dim, backgroundBlurRadius = t.blur,
                homeModuleVisibility = (base.homeModuleVisibility - keys.toSet()) + t.screen).clamped()
        }
    }
}
