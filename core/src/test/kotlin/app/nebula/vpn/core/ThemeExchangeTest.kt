package app.nebula.vpn.core

import app.nebula.vpn.core.model.*
import app.nebula.vpn.core.theme.ThemeExchange
import org.junit.Test

class ThemeExchangeTest {
    @Test fun portableValuesRoundTrip() {
        for (scene in Scenery.entries) for (mode in ThemeMode.entries) {
            val t = ThemeConfig(name = "Север", mode = mode, scenery = scene,
                connectedButtonHex = "#00D990", connectedStatusHex = "#7744ff",
                homeModuleVisibility = ThemeExchange.keys.associateWith { false })
            val json = ThemeExchange.encode(t)
            val restored = ThemeExchange.decode(json, ThemeConfig()).migrated().clamped()
            check(ThemeExchange.encode(restored) == json)
        }
    }

    @Test fun privateAssetsStayLocal() {
        val t = ThemeConfig(backgroundImageUri = "/private/photo", customFontUri = "/private/font",
            backgroundType = BackgroundType.USER_IMAGE)
        val text = ThemeExchange.encode(t)
        check("private" !in text)
        val copy = ThemeExchange.decode(text, ThemeConfig(liteUiMode = true))
        check(copy.backgroundImageUri == null && copy.liteUiMode && copy.connectedButtonHex == null)
    }

    @Test fun invalidDesignIsRejected() {
        val t = ThemeConfig()
        val valid = ThemeExchange.encode(t)
        listOf("x".repeat(8193), "{}", valid.replace("#00D084", "gray"),
            valid.replace("1,", "42,"), valid.dropLast(1) + ""","backgroundImageUri":"file:///x"}""",
            valid.dropLast(1) + ""","screen":{"CONNECT_CONTROL":false}}""").forEach {
            check(runCatching { ThemeExchange.decode(it, t) }.isFailure)
        }
    }
}
