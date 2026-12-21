package app.nebula.vpn.desktop

import app.nebula.vpn.desktop.i18n.AppLanguage
import app.nebula.vpn.desktop.i18n.DesktopStrings
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationCompletenessTest {

    @Test
    fun testAllLanguagesHaveIdenticalKeys() {
        listOf("translations", "extraTranslations").forEach { fieldName ->
            val field = DesktopStrings::class.java.getDeclaredField(fieldName)
            field.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val map = field.get(DesktopStrings) as Map<AppLanguage, Map<String, String>>

            val enKeys = map[AppLanguage.EN]?.keys ?: emptySet()
            assertTrue("English keys in $fieldName should not be empty", enKeys.isNotEmpty())

            AppLanguage.entries.forEach { lang ->
                val langKeys = map[lang]?.keys ?: emptySet()
                val missingInLang = enKeys - langKeys
                val extraInLang = langKeys - enKeys

                assertTrue(
                    "[$fieldName] Language ${lang.code} is missing keys: $missingInLang",
                    missingInLang.isEmpty()
                )
                assertTrue(
                    "[$fieldName] Language ${lang.code} has unexpected extra keys: $extraInLang",
                    extraInLang.isEmpty()
                )
            }
        }
    }
}
