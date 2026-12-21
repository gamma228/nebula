package app.nebula.vpn.core.storage

import com.sun.jna.Platform
import com.sun.jna.platform.win32.Crypt32Util
import java.nio.charset.StandardCharsets
import java.util.Base64

interface SecretCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String
}

/**
 * Windows DPAPI encryption via JNA Crypt32Util.
 * Uses Windows CryptProtectData to securely bind credentials to the current Windows user login.
 */
object WindowsDpapiCipher : SecretCipher {

    private val isWindows: Boolean = Platform.isWindows()

    override fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        check(isWindows) { "Windows credential protection is unavailable" }
        val data = plainText.toByteArray(StandardCharsets.UTF_8)
        return try {
            val encrypted = Crypt32Util.cryptProtectData(data)
            check(encrypted.isNotEmpty())
            "DPAPI:" + Base64.getEncoder().encodeToString(encrypted)
        } finally {
            data.fill(0)
        }
    }

    override fun decrypt(cipherText: String): String {
        // Read legacy entries, but never create new plaintext entries.
        if (!cipherText.startsWith("DPAPI:")) return cipherText.removePrefix("PLAIN:")
        check(isWindows) { "Windows credential protection is unavailable" }
        val encrypted = Base64.getDecoder().decode(cipherText.removePrefix("DPAPI:"))
        val data = Crypt32Util.cryptUnprotectData(encrypted)
        return try {
            String(data, StandardCharsets.UTF_8)
        } finally {
            data.fill(0)
        }
    }
}
