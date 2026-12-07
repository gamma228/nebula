package app.nebula.vpn

import app.nebula.vpn.core.proxy.ActiveTunnelRegistry
import app.nebula.vpn.core.proxy.ProxyProfileValidator
import app.nebula.vpn.core.proxy.ProfileValidationResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static guards & single-engine sing-box architecture checks:
 * - Zero Thread.sleep, GlobalScope, or delay(0) in production code
 * - Zero dead Tor / XrayCore / StubProxyCore references in production code
 * - App refuses to open tunnel without a valid profile
 */
class MilestoneM1Test {

    @Test
    fun `static guard - zero Thread sleep in production code`() {
        val mainSrcDir = File("src/main/java")
        val ktFiles = mainSrcDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("Source files should exist", ktFiles.isNotEmpty())

        val violations = mutableListOf<String>()
        ktFiles.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                // Exclude comments
                val trimmed = line.trim()
                if (!trimmed.startsWith("//") && !trimmed.startsWith("*")) {
                    if (line.contains("Thread.sleep")) {
                        violations.add("${file.name}:${index + 1} - $line")
                    }
                }
            }
        }
        assertTrue(
            "Found Thread.sleep in production code:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun `static guard - zero GlobalScope in production code`() {
        val mainSrcDir = File("src/main/java")
        val ktFiles = mainSrcDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("Source files should exist", ktFiles.isNotEmpty())

        val violations = mutableListOf<String>()
        ktFiles.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                val trimmed = line.trim()
                if (!trimmed.startsWith("//") && !trimmed.startsWith("*")) {
                    if (line.contains("GlobalScope")) {
                        violations.add("${file.name}:${index + 1} - $line")
                    }
                }
            }
        }
        assertTrue(
            "Found GlobalScope in production code:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun `static guard - zero delay(0) in production code`() {
        val mainSrcDir = File("src/main/java")
        val ktFiles = mainSrcDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("Source files should exist", ktFiles.isNotEmpty())

        val violations = mutableListOf<String>()
        ktFiles.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                val trimmed = line.trim()
                if (!trimmed.startsWith("//") && !trimmed.startsWith("*")) {
                    if (line.contains("delay(0)") || line.contains("delay(0L)")) {
                        violations.add("${file.name}:${index + 1} - $line")
                    }
                }
            }
        }
        assertTrue(
            "Found delay(0) in production code:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun `static guard - zero legacy Tor Xray or StubProxyCore in production code`() {
        val srcDir = File("src/main/java")
        val kotlinFiles = srcDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(kotlinFiles.isNotEmpty())
        val forbidden = listOf("XrayCore", "StubProxyCore", "onionmasq", "core.tor.")
        val violations = mutableListOf<String>()
        for (file in kotlinFiles) {
            file.readLines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (!trimmed.startsWith("//") && !trimmed.startsWith("*")) {
                    for (token in forbidden) {
                        if (line.contains(token)) {
                            violations.add("${file.name}:${idx + 1} ($token)")
                        }
                    }
                }
            }
        }
        assertTrue("Found legacy core tokens:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun `validator refuses null profile and registry defaults inactive`() {
        val registry = ActiveTunnelRegistry()
        assertFalse(registry.isVpnActive)
        assertTrue(ProxyProfileValidator.validate(null) is ProfileValidationResult.Invalid)
    }
}
