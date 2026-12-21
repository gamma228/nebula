package app.nebula.vpn

import app.nebula.vpn.core.model.ThemeMode.*
import app.nebula.vpn.ui.appearance.*
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class InterfaceOptionsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun scheduleBoundaries() {
        val plain = InterfaceOptions()
        assertEquals(DARK, plain.mode(419))
        assertEquals(LIGHT, plain.mode(420))
        assertEquals(DARK, plain.mode(1260))
        val reversed = InterfaceOptions(day = 1260, night = 420)
        assertEquals(LIGHT, reversed.mode(0))
        assertEquals(DARK, reversed.mode(420))
        assertEquals(LIGHT, reversed.mode(1260))
    }

    @Test fun cacheScope() {
        val root = folder.root
        folder.newFile("design_test.img").writeBytes(ByteArray(2))
        folder.newFile("other.img")
        File(folder.newFolder("button_drafts"), "sample").writeBytes(ByteArray(3))
        File(folder.newFolder("theme_exports"), "test").writeBytes(ByteArray(6))
        File(folder.newFolder("buttons"), "saved").writeBytes(ByteArray(9))
        val cache = designCache(root)
        assertEquals(3,cache.size)
        assertEquals(11L,cache.sumOf { it.length() })
    }
}
