package app.nebula.vpn.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppUpdateManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val sampleAssets = listOf(
        GitHubReleaseAsset(
            name = "Nebula-2.0.5-arm64-v8a.apk",
            size = 82_000_000,
            browserDownloadUrl = "https://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula-2.0.5-arm64-v8a.apk"
        ),
        GitHubReleaseAsset(
            name = "Nebula-2.0.5-armeabi-v7a.apk",
            size = 75_000_000,
            browserDownloadUrl = "https://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula-2.0.5-armeabi-v7a.apk"
        ),
        GitHubReleaseAsset(
            name = "Nebula-2.0.5-x86_64.apk",
            size = 86_000_000,
            browserDownloadUrl = "https://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula-2.0.5-x86_64.apk"
        ),
        GitHubReleaseAsset(
            name = "Nebula-2.0.5-universal.apk",
            size = 230_000_000,
            browserDownloadUrl = "https://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula-2.0.5-universal.apk"
        ),
        GitHubReleaseAsset(
            name = "Nebula-Setup-2.0.5.exe",
            size = 110_000_000,
            browserDownloadUrl = "https://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula-Setup-2.0.5.exe"
        ),
        GitHubReleaseAsset(
            name = "Nebula-Portable-2.0.5.zip",
            size = 130_000_000,
            browserDownloadUrl = "https://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula-Portable-2.0.5.zip"
        ),
        GitHubReleaseAsset(
            name = "SHA256SUMS-v2.0.5.txt",
            size = 512,
            browserDownloadUrl = "https://github.com/gamma228/nebula/releases/download/v2.0.5/SHA256SUMS-v2.0.5.txt"
        )
    )

    @Test
    fun testSemVerComparison() {
        assertTrue(AppUpdateManager.isNewerVersion("v2.0.5", "2.0.4"))
        assertTrue(AppUpdateManager.isNewerVersion("2.1.0", "2.0.9"))
        assertTrue(AppUpdateManager.isNewerVersion("3.0.0", "2.9.9"))
        assertFalse(AppUpdateManager.isNewerVersion("v2.0.4", "2.0.4"))
        assertFalse(AppUpdateManager.isNewerVersion("2.0.3", "2.0.4"))
        assertEquals("2.0.5", AppUpdateManager.extractVersionFromAssetName("Nebula-2.0.5-arm64-v8a.apk"))
        assertEquals("2.0.3", AppUpdateManager.extractVersionFromAssetName("Nebula-Setup-2.0.3.exe"))
    }

    @Test
    fun testAndroidAbiSelectionMatchesExactReleaseVariant() {
        val arm64 = AppUpdateManager.selectAndroidAsset(sampleAssets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("Nebula-2.0.5-arm64-v8a.apk", arm64?.name)

        val arm32 = AppUpdateManager.selectAndroidAsset(sampleAssets, listOf("armeabi-v7a"))
        assertEquals("Nebula-2.0.5-armeabi-v7a.apk", arm32?.name)

        val x86 = AppUpdateManager.selectAndroidAsset(sampleAssets, listOf("x86_64", "x86"))
        assertEquals("Nebula-2.0.5-x86_64.apk", x86?.name)

        val unknownAbi = AppUpdateManager.selectAndroidAsset(sampleAssets, listOf("riscv64"))
        assertEquals("Nebula-2.0.5-universal.apk", unknownAbi?.name)
    }

    @Test
    fun testWindowsInstallKindSelectionAndDetection() {
        val setup = AppUpdateManager.selectWindowsAsset(sampleAssets, WindowsInstallKind.SETUP)
        assertEquals("Nebula-Setup-2.0.5.exe", setup?.name)

        val portable = AppUpdateManager.selectWindowsAsset(sampleAssets, WindowsInstallKind.PORTABLE)
        assertEquals("Nebula-Portable-2.0.5.zip", portable?.name)

        // Detect SETUP when unins000.exe is present
        val setupDir = tempFolder.newFolder("nebula_setup")
        File(setupDir, "Nebula.exe").writeText("exe")
        File(setupDir, "unins000.exe").writeText("unins")
        assertEquals(WindowsInstallKind.SETUP, AppUpdateManager.detectWindowsInstallKind(setupDir))

        // Detect PORTABLE when Nebula.exe exists without unins000.exe outside Program Files
        val portableDir = tempFolder.newFolder("nebula_portable")
        File(portableDir, "Nebula.exe").writeText("exe")
        assertEquals(WindowsInstallKind.PORTABLE, AppUpdateManager.detectWindowsInstallKind(portableDir))
    }

    @Test
    fun testTrustedReleaseUrlsAndRejectUntrusted() {
        assertTrue(AppUpdateManager.isTrustedReleaseUrl("https://api.github.com/repos/gamma228/nebula/releases/latest"))
        assertTrue(AppUpdateManager.isTrustedReleaseUrl("https://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula.apk"))
        assertTrue(AppUpdateManager.isTrustedReleaseUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse(AppUpdateManager.isTrustedReleaseUrl("http://github.com/gamma228/nebula/releases/download/v2.0.5/Nebula.apk"))
        assertFalse(AppUpdateManager.isTrustedReleaseUrl("https://evil-github.com/malware.apk"))
        assertFalse(AppUpdateManager.isTrustedReleaseUrl("file:///etc/passwd"))
    }

    @Test
    fun testSha256SumsParsingAndFileDigest() {
        val f = tempFolder.newFile("Nebula-2.0.5-arm64-v8a.apk")
        f.writeText("nebula-release-payload")
        val actualHash = AppUpdateManager.computeFileSha256(f)
        assertEquals(64, actualHash.length)

        val sumsContent = """
            # Nebula release checksums
            $actualHash  Nebula-2.0.5-arm64-v8a.apk
            0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef  Nebula-Setup-2.0.5.exe
        """.trimIndent()

        val parsed = AppUpdateManager.parseSha256Sums(sumsContent, "Nebula-2.0.5-arm64-v8a.apk")
        assertNotNull(parsed)
        assertEquals(actualHash, parsed)
        assertNull(AppUpdateManager.parseSha256Sums(sumsContent, "nonexistent.apk"))
    }

    @Test
    fun testWebFallbackRedirectTagAndExpandedAssetsHtmlParsing() {
        assertEquals(
            "v2.0.8",
            AppUpdateManager.extractTagFromLatestRedirect("https://github.com/gamma228/nebula/releases/tag/v2.0.8")
        )
        assertEquals(
            "v2.0.9",
            AppUpdateManager.extractTagFromLatestRedirect("/gamma228/nebula/releases/tag/v2.0.9?ref=test")
        )
        assertNull(AppUpdateManager.extractTagFromLatestRedirect("https://github.com/gamma228/nebula/releases"))
        assertNull(AppUpdateManager.extractTagFromLatestRedirect("https://github.com/gamma228/nebula/releases/tag/v2/../../etc"))

        val html = """
            <ul>
              <li><a href="/gamma228/nebula/releases/download/v2.0.8/Nebula-2.0.8-arm64-v8a.apk">arm64</a></li>
              <li><a href="/gamma228/nebula/releases/download/v2.0.8/Nebula-Setup-2.0.8.exe">setup</a></li>
              <li><a href="/gamma228/nebula/releases/download/v2.0.8/SHA256SUMS-v2.0.8.txt">sums</a></li>
              <li><a href="/gamma228/nebula/releases/download/v2.0.8/Nebula-2.0.8-arm64-v8a.apk">dup</a></li>
              <li><a href="/evil/repo/releases/download/v9.9.9/malware.apk">evil</a></li>
            </ul>
        """.trimIndent()

        val parsed = AppUpdateManager.parseExpandedAssetsHtml(html, "gamma228", "nebula")
        assertEquals(3, parsed.size)
        assertEquals("Nebula-2.0.8-arm64-v8a.apk", parsed[0].name)
        assertEquals(
            "https://github.com/gamma228/nebula/releases/download/v2.0.8/Nebula-2.0.8-arm64-v8a.apk",
            parsed[0].browserDownloadUrl
        )
        assertEquals("Nebula-Setup-2.0.8.exe", AppUpdateManager.selectWindowsAsset(parsed, WindowsInstallKind.SETUP)?.name)
        assertEquals("SHA256SUMS-v2.0.8.txt", AppUpdateManager.selectChecksumAsset(parsed)?.name)
    }
}
