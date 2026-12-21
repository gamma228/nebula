package app.nebula.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsParityTest {

    private val resourceFiles = listOf(
        "strings.xml",
        "phone.xml",
        "button_studio.xml",
        "designer.xml",
        "interface_options.xml"
    )

    private val localeDirs = mapOf(
        "ru" to "values-ru",
        "uk" to "values-uk",
        "zh-CN" to "values-zh-rCN",
        "de" to "values-de"
    )

    @Test
    fun testStringsParityAcrossAllFiveLanguages() {
        val rootDir = File("src/main/res")

        for (fileName in resourceFiles) {
            val defaultFile = File(rootDir, "values/$fileName")
            assertTrue("Default $fileName must exist", defaultFile.exists())

            val defaultStrings = extractStringKeys(defaultFile)
            val defaultArrays = extractStringArrayCounts(defaultFile)
            assertTrue(
                "Default $fileName should have strings or string-arrays",
                defaultStrings.isNotEmpty() || defaultArrays.isNotEmpty()
            )

            for ((locale, dirName) in localeDirs) {
                val localizedFile = File(rootDir, "$dirName/$fileName")
                assertTrue("Locale [$locale] $fileName must exist at ${localizedFile.path}", localizedFile.exists())

                val keys = extractStringKeys(localizedFile)
                val missing = defaultStrings - keys
                val extra = keys - defaultStrings
                assertEquals("Locale [$locale] $fileName has missing keys: $missing", emptySet<String>(), missing)
                assertEquals("Locale [$locale] $fileName has extra keys: $extra", emptySet<String>(), extra)

                val arrays = extractStringArrayCounts(localizedFile)
                assertEquals(
                    "Locale [$locale] $fileName string-array keys/lengths mismatch",
                    defaultArrays,
                    arrays
                )
            }
        }
    }

    private fun extractStringKeys(file: File): Set<String> {
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(file)
        val stringNodes = doc.getElementsByTagName("string")
        val keys = mutableSetOf<String>()
        for (i in 0 until stringNodes.length) {
            val node = stringNodes.item(i)
            val nameAttr = node.attributes.getNamedItem("name")?.nodeValue
            if (nameAttr != null) {
                keys.add(nameAttr)
            }
        }
        return keys
    }

    private fun extractStringArrayCounts(file: File): Map<String, Int> {
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(file)
        val arrayNodes = doc.getElementsByTagName("string-array")
        val result = mutableMapOf<String, Int>()
        for (i in 0 until arrayNodes.length) {
            val el = arrayNodes.item(i) as? Element ?: continue
            val name = el.getAttribute("name")
            if (name.isNotBlank()) {
                result[name] = el.getElementsByTagName("item").length
            }
        }
        return result
    }
}
