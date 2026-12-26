package app.nebula.vpn.core.catalog

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudCatalogManagerTest {

    @Test
    fun `trusted url and safe asset path validation rejects traversal and third-party hosts`() {
        assertTrue(CloudCatalogManager.isTrustedUrl(CloudCatalogManager.DEFAULT_BASE_URL))
        assertFalse(CloudCatalogManager.isTrustedUrl("http://raw.githubusercontent.com/gamma228/nebula/main/catalog"))
        assertFalse(CloudCatalogManager.isTrustedUrl("https://evil.example.com/catalog/index.json"))

        val resolved = CloudCatalogManager.resolveSafeAssetUrl("buttons/groove_buddy.zip")
        assertEquals(
            "https://raw.githubusercontent.com/gamma228/nebula/main/catalog/buttons/groove_buddy.zip",
            resolved
        )

        val badPaths = listOf(
            "../secrets.json",
            "buttons/../../etc/passwd",
            "https://evil.example.com/a.zip",
            "buttons/foo.zip?token=1",
            ""
        )
        for (p in badPaths) {
            val threw = runCatching { CloudCatalogManager.resolveSafeAssetUrl(p) }.isFailure
            assertTrue("Expected unsafe path to be rejected: '$p'", threw)
        }
    }

    @Test
    fun `parseManifest keeps valid entries and filters corrupted sha or unsafe paths`() {
        val validSha = "a".repeat(64)
        val raw = """
            {
              "schemaVersion": 1,
              "updatedAt": "2026-12-26",
              "buttons": [
                {
                  "id": "groove_buddy",
                  "title": { "ru": "Весёлый Танцор", "en": "Groove Buddy" },
                  "subtitle": { "ru": "Сидит → Оборачивается → Танцует", "en": "Sits → Turns → Dances" },
                  "category": "character",
                  "accentHex": "#38BDF8",
                  "downloadPath": "buttons/groove_buddy.zip",
                  "sizeBytes": 6400,
                  "sha256": "$validSha"
                },
                {
                  "id": "bad_entry",
                  "title": { "en": "Bad" },
                  "downloadPath": "../evil.zip",
                  "sizeBytes": 100,
                  "sha256": "$validSha"
                },
                {
                  "id": "bad_sha",
                  "title": { "en": "BadSha" },
                  "downloadPath": "buttons/ok.zip",
                  "sizeBytes": 100,
                  "sha256": "not-a-sha"
                }
              ],
              "themes": [
                {
                  "id": "tokyo_cyber_rain",
                  "title": { "ru": "Токио Кибердождь", "en": "Tokyo Cyber Rain" },
                  "mode": "DARK",
                  "primaryHex": "#00E5FF",
                  "accentHex": "#FF2A85",
                  "backgroundHex": "#080B18",
                  "scenery": "FLOW",
                  "downloadPath": "themes/tokyo_cyber_rain.json",
                  "sizeBytes": 420,
                  "sha256": "$validSha"
                }
              ]
            }
        """.trimIndent()

        val manifest = CloudCatalogManager.parseManifest(raw)
        assertEquals(1, manifest.buttons.size)
        assertEquals("Весёлый Танцор", manifest.buttons[0].localizedTitle("ru"))
        assertEquals("Groove Buddy", manifest.buttons[0].localizedTitle("en"))
        assertEquals("Groove Buddy", manifest.buttons[0].localizedTitle("fr"))
        assertEquals(1, manifest.themes.size)
        assertEquals("Токио Кибердождь", manifest.themes[0].localizedTitle("ru-RU"))
    }

    @Test
    fun `repository catalog index, button zip packs, and cloud theme json files pass full integrity check`() {
        val catalogDir = listOf(java.io.File("catalog"), java.io.File("../catalog")).first { it.isDirectory }
        val indexFile = java.io.File(catalogDir, "index.json")
        assertTrue("catalog/index.json must exist", indexFile.isFile)
        val manifest = CloudCatalogManager.parseManifest(indexFile.readText(Charsets.UTF_8))
        assertTrue("Catalog must include at least 8 animated buttons", manifest.buttons.size >= 8)
        assertTrue("Catalog must include at least 10 cloud themes", manifest.themes.size >= 10)

        val json = Json { ignoreUnknownKeys = true }
        for (btn in manifest.buttons) {
            val file = java.io.File(catalogDir, btn.downloadPath)
            assertTrue("Missing button pack: ${file.path}", file.isFile)
            val bytes = file.readBytes()
            assertEquals("Size mismatch for ${btn.id}", btn.sizeBytes, bytes.size.toLong())
            assertEquals("SHA-256 mismatch for ${btn.id}", btn.sha256, CloudCatalogManager.sha256Hex(bytes))

            val entries = mutableMapOf<String, ByteArray>()
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    entries[e.name] = zis.readBytes()
                    zis.closeEntry()
                }
            }
            val slotKeys = entries.keys.map { it.substringBeforeLast('.') }.toSet()
            assertEquals("Button ${btn.id} must have off/connecting/on slots", setOf("off", "connecting", "on"), slotKeys)
            assertEquals("Button ${btn.id} must have exactly 3 entries", 3, entries.size)
            for ((slotName, raw) in entries) {
                assertTrue(
                    "Unsupported slot filename: ${btn.id}/$slotName",
                    slotName.matches(Regex("^(off|connecting|on)\\.(json|webp|gif|png|tgs)$"))
                )
                when {
                    slotName.endsWith(".json") -> {
                        val obj = json.parseToJsonElement(raw.decodeToString()).jsonObject
                        assertTrue("${btn.id}/$slotName must have layers", obj["layers"] != null)
                    }
                    slotName.endsWith(".webp") -> {
                        assertTrue("${btn.id}/$slotName must start with RIFF...WEBP",
                            raw.size > 20 &&
                                raw.copyOfRange(0, 4).decodeToString() == "RIFF" &&
                                raw.copyOfRange(8, 12).decodeToString() == "WEBP"
                        )
                        val headerScan = raw.copyOfRange(0, minOf(raw.size, 128)).decodeToString()
                        assertTrue("${btn.id}/$slotName must be an animated WebP (ANIM chunk)", "ANIM" in headerScan)
                    }
                }
            }
        }

        val base = app.nebula.vpn.core.model.ThemeConfig()
        for (thm in manifest.themes) {
            val file = java.io.File(catalogDir, thm.downloadPath)
            assertTrue("Missing cloud theme: ${file.path}", file.isFile)
            val bytes = file.readBytes()
            assertEquals("Size mismatch for ${thm.id}", thm.sizeBytes, bytes.size.toLong())
            assertEquals("SHA-256 mismatch for ${thm.id}", thm.sha256, CloudCatalogManager.sha256Hex(bytes))
            val decoded = app.nebula.vpn.core.theme.ThemeExchange.decode(bytes.decodeToString(), base)
            assertTrue("Theme ${thm.id} decoded name must not be blank", decoded.name.isNotBlank())
        }
    }
}
