package app.nebula.vpn

import app.nebula.vpn.core.model.ThemeConfig
import org.junit.Assert.*
import org.junit.Test

class PhoneLayoutTest {
    private val legacy = listOf("TELEMETRY_HEADER", "CONNECT_CONTROL", "QUICK_ACTIONS",
        "BANDWIDTH_CHART", "SERVER_CARD", "SUBSCRIPTION_CARD", "IP_INFO")

    @Test fun connectionAndServerComeFirstOnFreshAndUnmodifiedLayouts() {
        val fresh = ThemeConfig()
        assertEquals(listOf("CONNECT_CONTROL", "SERVER_CARD"), fresh.homeModuleOrder.take(2))
        val upgraded = fresh.copy(homeModuleOrder = legacy).migrated()
        assertEquals(fresh.homeModuleOrder, upgraded.homeModuleOrder)
        assertEquals(upgraded, upgraded.migrated())
    }

    @Test fun preserveCustomOrderAndWidgetPreferences() {
        val custom = ThemeConfig(homeModuleOrder = legacy.reversed())
        assertEquals(custom.homeModuleOrder, custom.migrated().homeModuleOrder)
        val resized = ThemeConfig(homeModuleOrder = legacy, homeModuleSizes = mapOf("SERVER_CARD" to "LARGE"))
        assertEquals(legacy, resized.migrated().homeModuleOrder)
        assertEquals("LARGE", resized.migrated().homeModuleSizes["SERVER_CARD"])
    }
}
