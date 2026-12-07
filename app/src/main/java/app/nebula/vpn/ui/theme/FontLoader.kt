package app.nebula.vpn.ui.theme

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.nebula.vpn.R
import app.nebula.vpn.core.model.FontChoice
import app.nebula.vpn.core.model.MonospaceFontChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object FontLoader {
    const val MAX_FONT_SIZE_BYTES = 15 * 1024 * 1024L // 15MB max
    const val CUSTOM_FONT_FILENAME = "custom_font.ttf"

    /**
     * Bundled Inter Variable Font Family (SIL OFL 1.1) with Cyrillic, Ukrainian, German, and Latin glyphs.
     */
    @OptIn(ExperimentalTextApi::class)
    val InterVariableFontFamily: FontFamily by lazy {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                FontFamily(
                    Font(
                        resId = R.font.inter_variable,
                        weight = FontWeight.Normal,
                        variationSettings = FontVariation.Settings(FontVariation.weight(400))
                    ),
                    Font(
                        resId = R.font.inter_variable,
                        weight = FontWeight.Medium,
                        variationSettings = FontVariation.Settings(FontVariation.weight(500))
                    ),
                    Font(
                        resId = R.font.inter_variable,
                        weight = FontWeight.SemiBold,
                        variationSettings = FontVariation.Settings(FontVariation.weight(600))
                    ),
                    Font(
                        resId = R.font.inter_variable,
                        weight = FontWeight.Bold,
                        variationSettings = FontVariation.Settings(FontVariation.weight(700))
                    )
                )
            } else {
                FontFamily(Font(R.font.inter_variable))
            }
        } catch (_: Throwable) {
            FontFamily.Default
        }
    }

    /**
     * Bundled JetBrains Mono Variable Font Family (SIL OFL 1.1) for tabular metrics, protocol chips, and logs.
     */
    @OptIn(ExperimentalTextApi::class)
    val JetBrainsMonoVariableFontFamily: FontFamily by lazy {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                FontFamily(
                    Font(
                        resId = R.font.jetbrains_mono_variable,
                        weight = FontWeight.Normal,
                        variationSettings = FontVariation.Settings(FontVariation.weight(400))
                    ),
                    Font(
                        resId = R.font.jetbrains_mono_variable,
                        weight = FontWeight.Medium,
                        variationSettings = FontVariation.Settings(FontVariation.weight(500))
                    ),
                    Font(
                        resId = R.font.jetbrains_mono_variable,
                        weight = FontWeight.Bold,
                        variationSettings = FontVariation.Settings(FontVariation.weight(700))
                    )
                )
            } else {
                FontFamily(Font(R.font.jetbrains_mono_variable))
            }
        } catch (_: Throwable) {
            FontFamily.Monospace
        }
    }

    @Volatile
    private var cachedCustomFont: Pair<String, FontFamily>? = null

    fun resolveFontFamily(
        context: Context,
        choice: FontChoice,
        customFontUri: String?
    ): FontFamily {
        return when (choice) {
            FontChoice.SYSTEM -> FontFamily.Default
            FontChoice.VARIABLE -> InterVariableFontFamily
            FontChoice.CUSTOM -> {
                if (customFontUri.isNullOrBlank()) {
                    InterVariableFontFamily
                } else {
                    cachedCustomFont?.takeIf { it.first == customFontUri }?.second
                        ?: InterVariableFontFamily
                }
            }
        }
    }

    /**
     * Loads and validates a custom font file strictly off the main thread, caching the resulting [FontFamily]
     * so Compose theme resolution remains disk-I/O-free for StrictMode compliance.
     */
    suspend fun ensureCustomFontLoaded(context: Context, pathOrUri: String): FontFamily =
        withContext(Dispatchers.IO) {
            loadCustomFontFamily(context, pathOrUri)
        }

    fun resolveMonospaceFamily(choice: MonospaceFontChoice): FontFamily {
        return when (choice) {
            MonospaceFontChoice.DEFAULT -> FontFamily.Monospace
            MonospaceFontChoice.VARIABLE_MONO -> JetBrainsMonoVariableFontFamily
        }
    }

    fun loadCustomFontFamily(context: Context, pathOrUri: String): FontFamily {
        val cached = cachedCustomFont
        if (cached != null && cached.first == pathOrUri) {
            return cached.second
        }

        return try {
            val file = if (pathOrUri.startsWith("/")) {
                File(pathOrUri)
            } else {
                File(context.filesDir, "fonts/$CUSTOM_FONT_FILENAME")
            }

            if (!file.exists() || file.length() == 0L || file.length() > MAX_FONT_SIZE_BYTES) {
                return InterVariableFontFamily
            }

            if (!isValidFontFile(file)) {
                return InterVariableFontFamily
            }

            val family = FontFamily(Font(file))
            cachedCustomFont = Pair(pathOrUri, family)
            family
        } catch (_: Throwable) {
            InterVariableFontFamily
        }
    }

    fun isValidFontFile(file: File): Boolean {
        if (!file.exists() || file.length() < 12 || file.length() > MAX_FONT_SIZE_BYTES) return false
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                if (read != 4) return false

                val isTrueType = (header[0] == 0.toByte() && header[1] == 1.toByte() && header[2] == 0.toByte() && header[3] == 0.toByte()) ||
                    (header[0] == 't'.code.toByte() && header[1] == 'r'.code.toByte() && header[2] == 'u'.code.toByte() && header[3] == 'e'.code.toByte()) ||
                    (header[0] == 't'.code.toByte() && header[1] == 'y'.code.toByte() && header[2] == 'p'.code.toByte() && header[3] == '1'.code.toByte())
                val isOpenType = header[0] == 'O'.code.toByte() && header[1] == 'T'.code.toByte() && header[2] == 'T'.code.toByte() && header[3] == 'O'.code.toByte()

                isTrueType || isOpenType
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun importFontFromUri(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val contentResolver = context.contentResolver
            contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                if (pfd.statSize > MAX_FONT_SIZE_BYTES) {
                    throw IllegalArgumentException("Font file exceeds 15MB limit (${pfd.statSize} bytes)")
                }
            }

            val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
            val destFile = File(fontsDir, CUSTOM_FONT_FILENAME)

            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Could not open input stream for $uri")

            if (!isValidFontFile(destFile)) {
                destFile.delete()
                throw IllegalArgumentException("File is not a valid TrueType or OpenType font")
            }

            try {
                android.graphics.Typeface.createFromFile(destFile)
            } catch (t: Throwable) {
                destFile.delete()
                throw IllegalArgumentException("Typeface parser rejected font file: ${t.message}")
            }

            cachedCustomFont = null
            destFile
        }
    }
}
