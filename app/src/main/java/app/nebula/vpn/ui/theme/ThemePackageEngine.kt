package app.nebula.vpn.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import app.nebula.vpn.core.model.BackgroundType
import app.nebula.vpn.core.model.NebulaThemePackage
import app.nebula.vpn.core.model.ThemeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class ThemeImportPreview(
    val config: ThemeConfig,
    val author: String,
    val formatVersion: Int,
    val hasEmbeddedWallpaper: Boolean,
    val embeddedWallpaperBase64: String? = null,
    val wasClamped: Boolean = false
)

object ThemePackageEngine {

    const val MAX_THEME_JSON_BYTES = 10 * 1024 * 1024 // 10MB max with embedded wallpaper
    const val MAX_TEXT_JSON_BYTES = 512 * 1024 // 512KB max without wallpaper

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    /**
     * Serializes a ThemeConfig into a .nebulatheme JSON file for export (never embedding external URLs).
     */
    suspend fun exportThemePackage(
        context: Context,
        config: ThemeConfig,
        includeWallpaper: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val clampedConfig = config.clamped()

            var wallpaperBase64: String? = null
            if (includeWallpaper && !clampedConfig.backgroundImageUri.isNullOrBlank()) {
                val wpFile = File(clampedConfig.backgroundImageUri!!)
                if (wpFile.exists() && wpFile.length() < 5 * 1024 * 1024L) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(wpFile.absolutePath, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 2400) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bitmap = BitmapFactory.decodeFile(wpFile.absolutePath, opts)
                    if (bitmap != null) {
                        val out = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
                        wallpaperBase64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        bitmap.recycle()
                    }
                }
            }

            val pack = NebulaThemePackage(
                format = "nebulatheme",
                formatVersion = 2,
                author = "Nebula User",
                createdAt = System.currentTimeMillis(),
                config = clampedConfig.copy(
                    backgroundImageUri = if (wallpaperBase64 != null) "embedded" else null,
                    customFontUri = null
                ),
                embeddedWallpaperBase64 = wallpaperBase64
            )

            val jsonString = json.encodeToString(NebulaThemePackage.serializer(), pack)
            val exportDir = File(context.cacheDir, "theme_exports").apply { mkdirs() }
            val sanitizeName = clampedConfig.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "nebula_theme" }.lowercase()
            val exportFile = File(exportDir, "${sanitizeName}.nebulatheme")

            FileOutputStream(exportFile).use { fos ->
                fos.write(jsonString.toByteArray(Charsets.UTF_8))
            }

            exportFile
        }
    }

    /**
     * Validates schema, security rules, and file size WITHOUT mutating stored state or disk files yet.
     */
    fun inspectThemeJson(jsonContent: String): Result<ThemeImportPreview> {
        return runCatching {
            if (jsonContent.length > MAX_THEME_JSON_BYTES) {
                throw IllegalArgumentException("Theme file exceeds maximum size limit (10MB)")
            }

            // Security: Strictly reject external HTTP / HTTPS URLs, scripts, and HTML/file payloads
            val forbiddenPatterns = listOf("http://", "https://", "<script", "javascript:", "file:///")
            for (pattern in forbiddenPatterns) {
                if (jsonContent.contains(pattern, ignoreCase = true)) {
                    throw SecurityException("Theme package contains disallowed reference ($pattern).")
                }
            }

            try {
                val pack = json.decodeFromString<NebulaThemePackage>(jsonContent)
                if (pack.format.isNotBlank() && !pack.format.equals("nebulatheme", ignoreCase = true)) {
                    throw IllegalArgumentException("Unsupported theme package format: ${pack.format}")
                }
                if (pack.formatVersion !in 1..2) {
                    throw IllegalArgumentException("Unsupported .nebulatheme schema version: ${pack.formatVersion}")
                }
                if (pack.embeddedWallpaperBase64.isNullOrBlank() && jsonContent.length > MAX_TEXT_JSON_BYTES) {
                    throw IllegalArgumentException("Theme JSON without wallpaper exceeds 512KB limit.")
                }

                val rawSanitized = pack.config.copy(
                    backgroundImageUri = null,
                    customFontUri = null
                )
                val migrated = rawSanitized.migrated()
                val wasClamped = detectClampedOrGuarded(rawSanitized, migrated)
                val hasWp = !pack.embeddedWallpaperBase64.isNullOrBlank()
                ThemeImportPreview(
                    config = if (hasWp) migrated.copy(backgroundType = BackgroundType.USER_IMAGE) else migrated,
                    author = pack.author.take(48).ifBlank { "Nebula User" },
                    formatVersion = pack.formatVersion,
                    hasEmbeddedWallpaper = hasWp,
                    embeddedWallpaperBase64 = pack.embeddedWallpaperBase64,
                    wasClamped = wasClamped
                )
            } catch (sec: SecurityException) {
                throw sec
            } catch (arg: IllegalArgumentException) {
                throw arg
            } catch (_: Exception) {
                if (jsonContent.length > MAX_TEXT_JSON_BYTES) {
                    throw IllegalArgumentException("Theme config exceeds 512KB limit.")
                }
                val rawConfig = json.decodeFromString<ThemeConfig>(jsonContent).copy(
                    backgroundImageUri = null,
                    customFontUri = null
                )
                val migrated = rawConfig.migrated()
                ThemeImportPreview(
                    config = migrated,
                    author = "Unknown",
                    formatVersion = 1,
                    hasEmbeddedWallpaper = false,
                    embeddedWallpaperBase64 = null,
                    wasClamped = detectClampedOrGuarded(rawConfig, migrated)
                )
            }
        }
    }

    private fun detectClampedOrGuarded(raw: ThemeConfig, migrated: ThemeConfig): Boolean {
        val numericClamped = raw.uiScale != migrated.uiScale ||
            raw.fontScale != migrated.fontScale ||
            raw.fontWeightOffset != migrated.fontWeightOffset ||
            raw.connectControlScale != migrated.connectControlScale ||
            raw.connectControlGlowIntensity != migrated.connectControlGlowIntensity ||
            raw.connectAnimationSpeed != migrated.connectAnimationSpeed ||
            raw.cornerRadiusDp != migrated.cornerRadiusDp ||
            raw.cardCornerRadiusDp != migrated.cardCornerRadiusDp ||
            raw.buttonCornerRadiusDp != migrated.buttonCornerRadiusDp ||
            raw.chipCornerRadiusDp != migrated.chipCornerRadiusDp ||
            raw.cardBorderWidthDp != migrated.cardBorderWidthDp ||
            raw.cardElevationDp != migrated.cardElevationDp ||
            raw.glassContainerAlpha != migrated.glassContainerAlpha ||
            raw.glassBlurRadius != migrated.glassBlurRadius ||
            raw.backgroundBlurRadius != migrated.backgroundBlurRadius ||
            raw.backgroundDimAlpha != migrated.backgroundDimAlpha ||
            raw.backgroundOpacity != migrated.backgroundOpacity ||
            raw.motionDurationMultiplier != migrated.motionDurationMultiplier ||
            raw.iconScale != migrated.iconScale ||
            raw.letterSpacingMultiplier != migrated.letterSpacingMultiplier ||
            raw.lineSpacingMultiplier != migrated.lineSpacingMultiplier
        val guardOverridden = raw.homeModuleVisibility["CONNECT_CONTROL"] == false ||
            raw.navigationTabVisibility["HOME"] == false ||
            raw.navigationTabVisibility["SETTINGS"] == false
        return numericClamped || guardOverridden
    }

    /**
     * Reads a .nebulatheme URI off the main thread for preview before applying.
     */
    suspend fun inspectThemeFromUri(context: Context, uri: Uri): Result<ThemeImportPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > MAX_THEME_JSON_BYTES) {
                    throw IllegalArgumentException("Theme file exceeds maximum size limit (10MB)")
                }
                bytes.toString(Charsets.UTF_8)
            } ?: throw IllegalStateException("Unable to read content from URI $uri")
            inspectThemeJson(content).getOrThrow()
        }
    }

    /**
     * Materializes an approved [ThemeImportPreview] onto local storage safely off the main thread.
     */
    suspend fun materializePreview(context: Context, preview: ThemeImportPreview): Result<ThemeConfig> = withContext(Dispatchers.IO) {
        runCatching {
            var cfg = preview.config.migrated().clamped()
            val b64 = preview.embeddedWallpaperBase64
            if (!b64.isNullOrBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    val wpFile = File(context.filesDir, "custom_wallpaper.jpg")
                    FileOutputStream(wpFile).use { it.write(bytes) }
                    cfg = cfg.copy(
                        backgroundType = BackgroundType.USER_IMAGE,
                        backgroundImageUri = wpFile.absolutePath
                    )
                }
            }
            cfg
        }
    }

    /**
     * Direct validate-and-apply helper preserved for unit tests and CLI import callers.
     */
    fun importThemeJson(context: Context, jsonContent: String): Result<ThemeConfig> {
        return runCatching {
            val preview = inspectThemeJson(jsonContent).getOrThrow()
            var cfg = preview.config.migrated().clamped()
            val b64 = preview.embeddedWallpaperBase64
            if (!b64.isNullOrBlank()) {
                try {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    val wpFile = File(context.filesDir, "custom_wallpaper.jpg")
                    FileOutputStream(wpFile).use { it.write(bytes) }
                    cfg = cfg.copy(
                        backgroundType = BackgroundType.USER_IMAGE,
                        backgroundImageUri = wpFile.absolutePath
                    )
                } catch (_: Exception) {
                    // Keep theme tokens even if embedded wallpaper bytes fail
                }
            }
            cfg
        }
    }

    suspend fun importThemeFromUri(context: Context, uri: Uri): Result<ThemeConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val preview = inspectThemeFromUri(context, uri).getOrThrow()
            materializePreview(context, preview).getOrThrow()
        }
    }
}
