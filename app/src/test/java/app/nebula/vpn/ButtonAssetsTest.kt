package app.nebula.vpn

import app.nebula.vpn.ui.appearance.*
import java.io.*
import java.util.zip.*
import org.junit.Test
import org.junit.Assert.*
import kotlinx.serialization.json.Json

class ButtonAssetsTest {
    private val sample = """{"fr":30,"ip":0,"op":80,"w":512,"h":512,"layers":[{}]}"""
    private fun gzip(bytes: ByteArray) = ByteArrayOutputStream().also {
        GZIPOutputStream(it).use { out -> out.write(bytes) }
    }.toByteArray()
    private fun pack(vararg keys: String) = ByteArrayOutputStream().also {
        ZipOutputStream(it).use { out ->
            keys.forEach { name ->
                out.putNextEntry(ZipEntry(name))
                out.write(name.toByteArray())
                out.closeEntry()
            }
        }
    }.toByteArray().inputStream()

    @Test fun tgsAndJson() {
        val raw = sample.toByteArray()
        assertArrayEquals(raw, StickerFormat.vector(raw))
        assertArrayEquals(raw, StickerFormat.vector(gzip(raw)))
        assertNull(StickerFormat.vector("GIF89a".toByteArray()))
    }

    @Test fun boundsAndExternalFiles() {
        val bad = sample.dropLast(1) + ""","assets":[{"p":"photo.png"}]}"""
        for (bytes in listOf(bad.toByteArray(), sample.replace("512","99999").toByteArray(),
            sample.replace("30","0").toByteArray(), gzip(ByteArray(1048577)))) {
            assertTrue(runCatching { StickerFormat.vector(bytes) }.isFailure)
        }
    }

    @Test fun slotOrder() {
        val result = StickerFormat.unpack(pack("on.tgs","off.png","connecting.gif"))
        assertEquals(listOf("off.png","connecting.gif","on.tgs"), result.map { String(it) })
    }

    @Test fun malformedPacks() {
        for (zip in listOf(pack("on.png"),pack("off.png","off.tgs","connecting.png","on.png"),
            pack("../off.gif","connecting.gif","on.gif"),pack("off.svg","connecting.gif","on.gif"))) {
            assertTrue(runCatching { StickerFormat.unpack(zip) }.isFailure)
        }
    }

    @Test fun independentSlots() {
        val item = ButtonDesign(Face.CUSTOM, 2, listOf("off",null,"on"), "Test")
        val library = StudioLibrary(ButtonDesign(Face.LEVER), listOf(item))
        val encoded = Json.encodeToString(StudioLibrary.serializer(), library)
        assertEquals(library, Json.decodeFromString(StudioLibrary.serializer(),encoded))
    }
}
