package app.nebula.vpn

import app.nebula.vpn.core.parser.PackageNameParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageNameParserTest {

    @Test
    fun testParseMultiLineAndComments() {
        val input = """
            # Browsers
            com.android.chrome
            org.mozilla.firefox, com.opera.browser; com.brave.browser # brave
            
            # Messengers
            org.telegram.messenger
            
            # Invalid lines
            not_a_package
            123.com.invalid
        """.trimIndent()

        val parsed = PackageNameParser.parse(input)
        val expected = listOf(
            "com.android.chrome",
            "com.brave.browser",
            "com.opera.browser",
            "org.mozilla.firefox",
            "org.telegram.messenger"
        ).sorted()

        assertEquals(expected, parsed)
    }

    @Test
    fun testParseThirdPartyClientFormatsAndWildcards() {
        val input = """
            ["ru.sberbankmobile", "com.vkontakte.android"]
            - package:ru.ozon.app.android // ozon
            app:ru.wildberries.ru
            ru.yandex.*
            ru.tinkoff.
        """.trimIndent()

        val installed = listOf(
            "ru.yandex.taxi",
            "ru.yandex.searchplugin",
            "ru.yandex.music",
            "ru.tinkoff.investing",
            "com.google.android.youtube"
        )

        val parsed = PackageNameParser.parseWithPatterns(input)
        assertEquals(
            listOf("com.vkontakte.android", "ru.ozon.app.android", "ru.sberbankmobile", "ru.wildberries.ru"),
            parsed.exactPackages
        )
        assertEquals(listOf("ru.tinkoff.", "ru.yandex."), parsed.prefixes)

        val resolved = PackageNameParser.resolveAgainstInstalled(input, installed)
        assertTrue("ru.yandex.taxi" in resolved)
        assertTrue("ru.yandex.searchplugin" in resolved)
        assertTrue("ru.yandex.music" in resolved)
        assertTrue("ru.tinkoff.investing" in resolved)
        assertTrue("ru.sberbankmobile" in resolved)
        assertFalse("com.google.android.youtube" in resolved)

        val partialWildcard = PackageNameParser.resolveAgainstInstalled(
            "ru.yande*",
            listOf("ru.yandex.taxi", "ru.yandex.music", "com.google.android.youtube")
        )
        assertEquals(listOf("ru.yandex.music", "ru.yandex.taxi"), partialWildcard)
    }

    @Test
    fun testIsValidPackageName() {
        assertTrue(PackageNameParser.isValidPackageName("app.nebula.vpn"))
        assertTrue(PackageNameParser.isValidPackageName("com.google.android.youtube"))
        assertFalse(PackageNameParser.isValidPackageName("invalid"))
        assertFalse(PackageNameParser.isValidPackageName("123.invalid"))
        assertFalse(PackageNameParser.isValidPackageName(""))
    }
}
