package app.nebula.vpn.ui.appearance

import android.content.Context
import android.graphics.*
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.*
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.nebula.vpn.core.model.*
import app.nebula.vpn.ui.phone.*
import app.nebula.vpn.ui.theme.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal suspend fun readDesign(context: Context, uri: Uri, limit: Int): ByteArray = withContext(Dispatchers.IO) {
    require(uri.scheme == "content")
    context.contentResolver.openInputStream(uri)!!.use { input ->
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(output.size() + n <= limit)
            output.write(buffer, 0, n)
        }
        output.toByteArray()
    }
}

internal suspend fun pickWallpaper(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    require(uri.scheme == "content")
    val ext = when (context.contentResolver.getType(uri)) {
        "video/mp4" -> ".mp4"
        "image/gif" -> ".gif"
        else -> ".img"
    }
    val file = File.createTempFile("design_", ext, context.cacheDir)
    try {
        context.contentResolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use { out ->
                val buffer = ByteArray(32768)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= 48 * 1024 * 1024)
                    out.write(buffer, 0, n)
                }
            }
        }
        if (ext == ".mp4") require(videoFrame(file.path) != null)
        else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            require(options.outWidth > 0 && options.outHeight > 0 &&
                options.outWidth.toLong() * options.outHeight <= if (ext == ".gif") 4000000L else 50000000L)
        }
        file.path
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

private fun videoFrame(path: String): Bitmap? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(path)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            r.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 1280)
        } else {
            r.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
    } finally { r.release() }
}

internal suspend fun wallpaperAccent(path: String): String? = withContext(Dispatchers.IO) {
    if (path.endsWith(".mp4")) videoFrame(path)?.let { WallpaperColorExtractor.extractPaletteFromBitmap(it).firstOrNull() }
    else WallpaperColorExtractor.extractPaletteFromFile(path).firstOrNull()
}

@Composable
internal fun canAnimate() = LocalAmbientAnimationsActive.current && !LocalReduceMotion.current &&
    !LocalThemeConfig.current.liteUiMode

@Composable
internal fun ThemeBackdrop(t: ThemeConfig, phase: Phase, active: Boolean, media: Boolean, page: Int = 0) {
    val moving = active && canAnimate()
    val path = t.backgroundImageUri
    if (!media || path == null) {
        PolarisSky(phase, moving, Modifier.fillMaxSize(), t.scenery)
        return
    }
    val blur = !LocalInterface.current.simple && DeviceCapabilityDetector.supportsRenderEffect() && !t.liteUiMode && t.backgroundBlurRadius > 0
    val scale = if (moving && t.backgroundParallax) 1.04f + page * .008f else 1f
    val layer = Modifier.fillMaxSize().scale(scale).alpha(t.backgroundOpacity.coerceIn(.1f, 1f))
        .then(if (blur) Modifier.blur(t.backgroundBlurRadius.dp) else Modifier)
    val context = LocalContext.current
    var local by remember(path) { mutableStateOf(false) }
    LaunchedEffect(path) {
        local = withContext(Dispatchers.IO) { runCatching { File(path).isFile }.getOrDefault(false) }
    }
    val playing = moving && t.backgroundAnimated
    key(path) {
        when {
            local && path.endsWith(".mp4") -> {
                var still by remember(path, playing) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(path, playing) {
                    if (!playing) still = withContext(Dispatchers.IO) { runCatching { videoFrame(path) }.getOrNull() }
                }
                if (playing) AndroidView(factory = { LoopView(it, path) }, modifier = layer,
                    onRelease = { it.stop() }, update = {})
                else AsyncImage(still, null, layer, contentScale = ContentScale.Crop)
            }
            local && path.endsWith(".gif") && playing -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    var gifDrawable by remember(path) { mutableStateOf<Drawable?>(null) }
                    LaunchedEffect(path) {
                        gifDrawable = withContext(Dispatchers.IO) {
                            runCatching {
                                ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
                                    val maxDim = maxOf(info.size.width, info.size.height)
                                    if (maxDim > 1080) {
                                        decoder.setTargetSize(
                                            maxOf(1, info.size.width * 1080 / maxDim),
                                            maxOf(1, info.size.height * 1080 / maxDim)
                                        )
                                    }
                                }.also {
                                    if (it is AnimatedImageDrawable) it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                }
                            }.getOrNull()
                        }
                    }
                    gifDrawable?.let { animated ->
                        AndroidView(
                            factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
                            modifier = layer,
                            update = { if (it.drawable !== animated) it.setImageDrawable(animated) },
                            onRelease = { it.setImageDrawable(null) }
                        )
                        DisposableEffect(animated) {
                            (animated as? android.graphics.drawable.Animatable)?.start()
                            onDispose { (animated as? android.graphics.drawable.Animatable)?.stop() }
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    var movie by remember(path) { mutableStateOf<Movie?>(null) }
                    @Suppress("DEPRECATION")
                    LaunchedEffect(path) {
                        movie = withContext(Dispatchers.IO) { runCatching { Movie.decodeFile(path) }.getOrNull() }
                    }
                    movie?.let { clip ->
                        AndroidView(factory = { GifView(it, clip) }, modifier = layer)
                    }
                }
            }
            else -> AsyncImage(remember(path) {
                ImageRequest.Builder(context).data(path).size(1080, 2400).build()
            }, null, layer, contentScale = when (t.backgroundFitMode) {
                "FIT" -> ContentScale.Fit
                "FILL" -> ContentScale.FillBounds
                "CENTER" -> ContentScale.Inside
                else -> ContentScale.Crop
            })
        }
    }
    val dark = NebulaTheme.colors.isDark
    val dim = (.36f + .60f * t.backgroundDimAlpha + if (!blur && t.backgroundBlurRadius > 0) .1f else 0f)
        .coerceIn(.36f, .96f)
    Box(Modifier.fillMaxSize().background((if (dark) Color.Black else Color.White).copy(dim)))
}

@Suppress("DEPRECATION")
private class GifView(context: Context, val clip: Movie) : View(context) {
    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }
    override fun onDraw(canvas: Canvas) {
        val scale = maxOf(width.toFloat() / clip.width(), height.toFloat() / clip.height())
        canvas.translate((width - clip.width() * scale) / 2, (height - clip.height() * scale) / 2)
        canvas.scale(scale, scale)
        clip.setTime((android.os.SystemClock.uptimeMillis() % clip.duration().coerceAtLeast(1)).toInt())
        clip.draw(canvas, 0f, 0f)
        postInvalidateDelayed(40)
    }
}

private class LoopView(context: Context, val path: String) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    init { surfaceTextureListener = this }
    fun stop() { player?.release(); player = null }
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        stop()
        val surface = Surface(texture)
        try {
            val p = MediaPlayer()
            player = p
            p.setSurface(surface)
            p.setVolume(0f, 0f)
            p.setDataSource(path)
            p.isLooping = true
            p.setOnErrorListener { _, _, _ -> stop(); true }
            p.setOnPreparedListener {
                if (player === it) {
                    fit(it.videoWidth, it.videoHeight)
                    it.start()
                }
            }
            p.prepareAsync()
        } catch (_: Exception) { stop() } finally { surface.release() }
    }
    private fun fit(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || width <= 0 || height <= 0) return
        val ratio = (w.toFloat() / h) / (width.toFloat() / height)
        setTransform(Matrix().apply { setScale(maxOf(1f, ratio), maxOf(1f, 1f / ratio), width / 2f, height / 2f) })
    }
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { stop(); return true }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) {
        player?.let { fit(it.videoWidth, it.videoHeight) }
    }
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}
}
