package io.github.nexalloy.activity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import io.github.nexalloy.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.roundToInt

/** Publish only complete images. A failed write or rename must leave the previous photo intact. */
internal fun replaceWallpaper(target: File, encode: (FileOutputStream) -> Boolean) {
    val parent = target.parentFile ?: error("Missing wallpaper directory")
    check(parent.isDirectory || parent.mkdirs() || parent.isDirectory) { "Unable to create wallpaper directory" }
    val temp = File.createTempFile(target.name, ".tmp", parent)
    try {
        FileOutputStream(temp).use { out ->
            check(encode(out) && out.channel.size() > 0L) { "Failed to encode local wallpaper" }
            out.fd.sync()
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        temp.delete()
    }
}

/** Downscale picked photos into app-private WebP files before the picker grant expires. */
internal object ForkAlloyCustomWallpaperStore {
    private const val DIR_NAME = "aster_wallpaper"
    private const val MAX_EDGE_PX = 2160
    private const val MAX_WIDTH_PX = 1440

    fun fileFor(context: Context, slot: ForkAlloyWallpaperSlot): File {
        val appCtx = context.applicationContext ?: context
        val dir = File(appCtx.filesDir, DIR_NAME)
        val fileName = when (slot) {
            ForkAlloyWallpaperSlot.Light -> "wallpaper_light.webp"
            ForkAlloyWallpaperSlot.Dark -> "wallpaper_dark.webp"
        }
        return File(dir, fileName)
    }

    fun exists(context: Context, slot: ForkAlloyWallpaperSlot): Boolean {
        val file = fileFor(context, slot)
        return file.isFile && file.length() > 0L
    }

    fun importFromUri(context: Context, sourceUri: Uri, slot: ForkAlloyWallpaperSlot): Result<Long> = runCatching {
        val appCtx = context.applicationContext ?: context
        val target = fileFor(appCtx, slot)

        val decoded = ImageDecoder.decodeBitmap(
            ImageDecoder.createSource(appCtx.contentResolver, sourceUri),
        ) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val srcW = info.size.width.coerceAtLeast(1)
            val srcH = info.size.height.coerceAtLeast(1)
            val scale = minOf(
                1f,
                MAX_EDGE_PX.toFloat() / maxOf(srcW, srcH),
                MAX_WIDTH_PX.toFloat() / minOf(srcW, srcH),
            )
            if (scale < 1f) {
                decoder.setTargetSize(
                    (srcW * scale).roundToInt().coerceAtLeast(1),
                    (srcH * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
        try {
            replaceWallpaper(target) { decoded.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, it) }
        } finally {
            decoded.recycle()
        }

        ForkAlloyWallpaperCache.clear()
        System.currentTimeMillis()
    }

    fun deleteSlot(context: Context, slot: ForkAlloyWallpaperSlot) {
        runCatching { fileFor(context, slot).delete() }
        ForkAlloyWallpaperCache.clear()
    }
}

/**
 * Computes bounded pan translation in pixels for a ContentScale.Crop image scaled by [crop],
 * guaranteeing the viewport never exposes empty margins at any zoom or aspect ratio.
 */
internal fun computeWallpaperCropTranslation(
    imageWidth: Int,
    imageHeight: Int,
    viewportWidth: Float,
    viewportHeight: Float,
    crop: ForkAlloyWallpaperCrop,
): Pair<Float, Float> {
    if (imageWidth <= 0 || imageHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
        return 0f to 0f
    }
    val normalized = crop.normalized()
    val iw = imageWidth.toFloat()
    val ih = imageHeight.toFloat()
    val baseScale = maxOf(viewportWidth / iw, viewportHeight / ih)
    val scaledW = iw * baseScale * normalized.zoom
    val scaledH = ih * baseScale * normalized.zoom
    val maxTx = ((scaledW - viewportWidth) * 0.5f).coerceAtLeast(0f)
    val maxTy = ((scaledH - viewportHeight) * 0.5f).coerceAtLeast(0f)
    return (-normalized.biasX * maxTx) to (-normalized.biasY * maxTy)
}

/**
 * Sculpted silk wallpaper cache decoded once asynchronously per appearance for Aster Panorama
 * (backed by compact 1080p WebP assets, user-selected local photos, and a procedural fallback).
 */
internal object ForkAlloyWallpaperCache {
    // Decode jobs publish only into their original snapshot. Dropping the snapshot
    // never waits on WebP decoding or a blur pass from the UI thread.
    private class Snapshot {
        @Volatile var light: Cached? = null
        @Volatile var dark: Cached? = null
        @Volatile var lightBlurred: BlurredCached? = null
        @Volatile var darkBlurred: BlurredCached? = null
    }

    @Volatile
    private var snapshot = Snapshot()

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private class Cached(
        val width: Int,
        val height: Int,
        val sampleSize: Int,
        val bitmap: ImageBitmap,
        val isStaticAsset: Boolean,
        val customSlot: ForkAlloyWallpaperSlot?,
        val customRevision: Long,
    )

    private class BlurredCached(
        val bitmap: ImageBitmap,
        val customSlot: ForkAlloyWallpaperSlot?,
        val customRevision: Long,
    )

    private fun resolveSampleSize(widthPx: Int, heightPx: Int, lowMemory: Boolean): Int =
        if (lowMemory || minOf(widthPx, heightPx) <= 720) 2 else 1

    private fun Cached.matches(
        width: Int,
        height: Int,
        sampleSize: Int,
        customSlot: ForkAlloyWallpaperSlot?,
        customRevision: Long,
    ): Boolean = this.customSlot == customSlot &&
        this.customRevision == customRevision &&
        this.sampleSize == sampleSize &&
        (isStaticAsset || (this.width == width && this.height == height))

    private fun BlurredCached.matches(
        customSlot: ForkAlloyWallpaperSlot?,
        customRevision: Long,
    ): Boolean = this.customSlot == customSlot && this.customRevision == customRevision

    private fun normalizedDimensions(widthPx: Int, heightPx: Int): Pair<Int, Int> {
        val rawW = widthPx.coerceAtLeast(360)
        val rawH = heightPx.coerceAtLeast(640)
        val scale = minOf(1f, 1080f / rawW, 1920f / rawH)
        val width = (rawW * scale).roundToInt().coerceIn(360, 1080)
        val height = (rawH * scale).roundToInt().coerceIn(640, 1920)
        return width to height
    }

    fun getCached(
        isDark: Boolean,
        widthPx: Int,
        heightPx: Int,
        lowMemory: Boolean = false,
        customSlot: ForkAlloyWallpaperSlot? = null,
        customRevision: Long = 0L,
    ): ImageBitmap? {
        val existing = (if (isDark) snapshot.dark else snapshot.light) ?: return null
        val (width, height) = normalizedDimensions(widthPx, heightPx)
        val sample = resolveSampleSize(widthPx, heightPx, lowMemory)
        return if (existing.matches(width, height, sample, customSlot, customRevision)) existing.bitmap else null
    }

    fun getCachedBlurred(
        isDark: Boolean,
        customSlot: ForkAlloyWallpaperSlot? = null,
        customRevision: Long = 0L,
    ): ImageBitmap? {
        val existing = (if (isDark) snapshot.darkBlurred else snapshot.lightBlurred) ?: return null
        return if (existing.matches(customSlot, customRevision)) existing.bitmap else null
    }

    fun warmUpAsync(
        context: Context?,
        isDark: Boolean,
        widthPx: Int,
        heightPx: Int,
        lowMemory: Boolean = false,
        includeBlurred: Boolean = false,
        customSlot: ForkAlloyWallpaperSlot? = null,
        customRevision: Long = 0L,
    ) {
        val current = snapshot
        val needMain = getCached(isDark, widthPx, heightPx, lowMemory, customSlot, customRevision) == null
        val needBlur = includeBlurred && getCachedBlurred(isDark, customSlot, customRevision) == null
        if (!needMain && !needBlur) return
        val appContext = context?.applicationContext ?: context
        warmupScope.launch {
            if (needMain && snapshot === current) {
                get(
                    context = appContext,
                    isDark = isDark,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    lowMemory = lowMemory,
                    customSlot = customSlot,
                    customRevision = customRevision,
                )
            }
            if (needBlur && snapshot === current) {
                getBlurred(
                    context = appContext,
                    isDark = isDark,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    customSlot = customSlot,
                    customRevision = customRevision,
                )
            }
        }
    }

    fun clear() {
        snapshot = Snapshot()
    }

    /**
     * Produces a compact (~135x240 RGB_565, ~64 KB) pre-blurred backdrop off the main thread.
     * Avoids allocating 40+ MB fullscreen RenderEffect blur FBOs on QHD displays while looking
     * equally smooth behind the translucent Aster Panorama rail and status bar.
     */
    fun getBlurred(
        context: Context?,
        isDark: Boolean,
        widthPx: Int,
        heightPx: Int,
        customSlot: ForkAlloyWallpaperSlot? = null,
        customRevision: Long = 0L,
    ): ImageBitmap {
        val current = snapshot
        getCachedBlurred(isDark, customSlot, customRevision)?.let { return it }
        val appContext = context?.applicationContext ?: context
        return synchronized(this) {
            getCachedBlurred(isDark, customSlot, customRevision)?.let { return@synchronized it }
            val smallW = 135
            val smallH = 240
            val source = appContext?.let { ctx ->
                decodeCustomBitmap(ctx, customSlot, customRevision, targetSampleSize = 8, preferRgb565 = false)
                    ?: runCatching {
                        val resId = if (isDark) R.drawable.forkalloy_wallpaper_dark else R.drawable.forkalloy_wallpaper_light
                        BitmapFactory.decodeResource(
                            ctx.resources,
                            resId,
                            BitmapFactory.Options().apply {
                                inPreferredConfig = Bitmap.Config.ARGB_8888
                                inScaled = false
                                inSampleSize = 8
                            },
                        )
                    }.getOrNull()
            } ?: renderSilkWallpaper(isDark = isDark, w = smallW, h = smallH)
            val argb = if (source.config == Bitmap.Config.ARGB_8888 && source.width <= 180 && source.height <= 320) {
                source
            } else {
                Bitmap.createScaledBitmap(source, smallW, smallH, true).also {
                    if (it !== source) source.recycle()
                }
            }
            val blurred565 = fastBoxBlurToRgb565(argb, radius = 6, passes = 2)
            argb.recycle()
            blurred565.prepareToDraw()
            val image = blurred565.asImageBitmap()
            val entry = BlurredCached(image, customSlot, customRevision)
            if (isDark) current.darkBlurred = entry else current.lightBlurred = entry
            image
        }
    }

    private fun decodeCustomBitmap(
        context: Context,
        slot: ForkAlloyWallpaperSlot?,
        revision: Long,
        targetSampleSize: Int,
        preferRgb565: Boolean,
    ): Bitmap? {
        if (slot == null || revision <= 0L) return null
        val file = ForkAlloyCustomWallpaperStore.fileFor(context, slot)
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inPreferredConfig = if (preferRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                    inSampleSize = targetSampleSize.coerceAtLeast(1)
                },
            )
        }.getOrNull()
    }

    private fun fastBoxBlurToRgb565(src: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val len = w * h
        var pixels = IntArray(len)
        var temp = IntArray(len)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val window = radius * 2 + 1
        val lastX = w - 1
        val lastY = h - 1

        repeat(passes) {
            // Horizontal separable pass
            for (y in 0 until h) {
                val row = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (dx in -radius..radius) {
                    val c = pixels[row + dx.coerceIn(0, lastX)]
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (x in 0 until w) {
                    temp[row + x] = (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
                    val rem = pixels[row + (x - radius).coerceIn(0, lastX)]
                    val add = pixels[row + (x + radius + 1).coerceIn(0, lastX)]
                    rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                    gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                    bSum += (add and 0xFF) - (rem and 0xFF)
                }
            }
            // Vertical separable pass
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (dy in -radius..radius) {
                    val c = temp[dy.coerceIn(0, lastY) * w + x]
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
                    val rem = temp[(y - radius).coerceIn(0, lastY) * w + x]
                    val add = temp[(y + radius + 1).coerceIn(0, lastY) * w + x]
                    rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                    gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                    bSum += (add and 0xFF) - (rem and 0xFF)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    fun get(
        context: Context?,
        isDark: Boolean,
        widthPx: Int,
        heightPx: Int,
        lowMemory: Boolean = false,
        customSlot: ForkAlloyWallpaperSlot? = null,
        customRevision: Long = 0L,
    ): ImageBitmap {
        val (width, height) = normalizedDimensions(widthPx, heightPx)
        val sample = resolveSampleSize(widthPx, heightPx, lowMemory)
        val current = snapshot
        val existing = if (isDark) current.dark else current.light
        if (existing != null && existing.matches(width, height, sample, customSlot, customRevision)) {
            return existing.bitmap
        }
        val appContext = context?.applicationContext ?: context
        return synchronized(this) {
            val cached = if (isDark) current.dark else current.light
            if (cached != null && cached.matches(width, height, sample, customSlot, customRevision)) {
                return@synchronized cached.bitmap
            }
            val decoded = appContext?.let { ctx ->
                decodeCustomBitmap(ctx, customSlot, customRevision, targetSampleSize = sample, preferRgb565 = true)
                    ?.apply { prepareToDraw() }
                    ?.asImageBitmap()
                    ?: runCatching {
                        val resId = if (isDark) R.drawable.forkalloy_wallpaper_dark else R.drawable.forkalloy_wallpaper_light
                        BitmapFactory.decodeResource(
                            ctx.resources,
                            resId,
                            BitmapFactory.Options().apply {
                                // Opaque silk wallpaper needs no alpha channel; RGB_565 halves GPU texture RAM.
                                inPreferredConfig = Bitmap.Config.RGB_565
                                inScaled = false
                                if (sample > 1) inSampleSize = sample
                            },
                        )?.apply { prepareToDraw() }?.asImageBitmap()
                    }.getOrNull()
            }
            val entry = if (decoded != null) {
                Cached(decoded.width, decoded.height, sample, decoded, isStaticAsset = true, customSlot = customSlot, customRevision = customRevision)
            } else {
                val rendered = renderSilkWallpaper(isDark = isDark, w = width, h = height)
                    .apply { prepareToDraw() }
                    .asImageBitmap()
                Cached(width, height, sample, rendered, isStaticAsset = false, customSlot = customSlot, customRevision = customRevision)
            }
            if (isDark) current.dark = entry else current.light = entry
            entry.bitmap
        }
    }

    private fun renderSilkWallpaper(isDark: Boolean, w: Int, h: Int): Bitmap {
        val wf = w.toFloat()
        val hf = h.toFloat()
        // Opaque silk wallpaper needs no alpha channel; RGB_565 halves fallback GPU texture RAM.
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // 1. Rich Forged Titanium Silk base gradient
        paint.shader = if (isDark) {
            LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(
                    0xFF070B14.toInt(),
                    0xFF0B1429.toInt(),
                    0xFF0E1A36.toInt(),
                    0xFF080B12.toInt(),
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
        } else {
            LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(
                    0xFFF5F8FD.toInt(),
                    0xFFE5EEF9.toInt(),
                    0xFFDCE7F6.toInt(),
                    0xFFF4F7FC.toInt(),
                ),
                floatArrayOf(0f, 0.32f, 0.66f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, paint)

        // 2. Sculpted sapphire/cobalt luminous swell
        paint.shader = RadialGradient(
            wf * 0.54f, hf * 0.24f, wf * 0.95f,
            if (isDark) {
                intArrayOf(0x882449A8.toInt(), 0x4413265A.toInt(), 0x00000000)
            } else {
                intArrayOf(0x6673A2F8.toInt(), 0x33B5CFFA.toInt(), 0x00EDF3FC)
            },
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, paint)

        // 3. Sweeping sculpted titanium silk ribbon 1 (upper diagonal crest)
        val ribbon1 = Path().apply {
            moveTo(-wf * 0.15f, hf * 0.38f)
            cubicTo(wf * 0.25f, hf * 0.24f, wf * 0.58f, hf * 0.02f, wf * 1.15f, hf * 0.12f)
            lineTo(wf * 1.15f, hf * 0.46f)
            cubicTo(wf * 0.62f, hf * 0.36f, wf * 0.28f, hf * 0.50f, -wf * 0.15f, hf * 0.60f)
            close()
        }
        paint.shader = LinearGradient(
            0f, hf * 0.08f, wf, hf * 0.54f,
            if (isDark) {
                intArrayOf(
                    0xFF172F66.toInt(),
                    0xFF0B142C.toInt(),
                    0xFF5F91F5.toInt(),
                    0xFF132248.toInt(),
                )
            } else {
                intArrayOf(
                    0xFFE4EDF9.toInt(),
                    0xFF5B89E2.toInt(),
                    0xFFEEF5FF.toInt(),
                    0xFF2E59C4.toInt(),
                )
            },
            floatArrayOf(0f, 0.36f, 0.64f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ribbon1, paint)

        // 4. Sweeping silk fold 2 (central counter-interlock)
        val ribbon2 = Path().apply {
            moveTo(-wf * 0.12f, hf * 0.42f)
            cubicTo(wf * 0.32f, hf * 0.38f, wf * 0.68f, hf * 0.56f, wf * 1.15f, hf * 0.44f)
            lineTo(wf * 1.15f, hf * 0.78f)
            cubicTo(wf * 0.72f, hf * 0.88f, wf * 0.30f, hf * 0.66f, -wf * 0.12f, hf * 0.72f)
            close()
        }
        paint.shader = LinearGradient(
            0f, hf * 0.38f, wf * 0.85f, hf * 0.80f,
            if (isDark) {
                intArrayOf(
                    0xFF0B1226.toInt(),
                    0xFF385AB5.toInt(),
                    0xFF1B2F63.toInt(),
                    0xFF8DB0ED.toInt(),
                    0xFF0F1A38.toInt(),
                )
            } else {
                intArrayOf(
                    0xFFEAF1FB.toInt(),
                    0xFF6F90DF.toInt(),
                    0xFF4468C4.toInt(),
                    0xFFA4C0F2.toInt(),
                    0xFFEEF3FC.toInt(),
                )
            },
            floatArrayOf(0f, 0.25f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ribbon2, paint)

        // 5. Lower architectural wave (dissolves cleanly behind status footer)
        val ribbon3 = Path().apply {
            moveTo(-wf * 0.10f, hf * 0.74f)
            cubicTo(wf * 0.38f, hf * 0.64f, wf * 0.62f, hf * 0.90f, wf * 1.15f, hf * 0.76f)
            lineTo(wf * 1.15f, hf * 1.10f)
            lineTo(-wf * 0.10f, hf * 1.10f)
            close()
        }
        paint.shader = LinearGradient(
            0f, hf * 0.68f, wf, hf * 1.05f,
            if (isDark) {
                intArrayOf(
                    0xFF1A2F63.toInt(),
                    0xFF080B12.toInt(),
                    0xFF365DC0.toInt(),
                    0xFF080B12.toInt(),
                )
            } else {
                intArrayOf(
                    0xFFEBF1FA.toInt(),
                    0xFFB9CEF2.toInt(),
                    0xFFE5EEF9.toInt(),
                    0xFFF4F7FC.toInt(),
                )
            },
            floatArrayOf(0f, 0.38f, 0.74f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ribbon3, paint)

        // 6. Crisp specular ridge highlights along each silk fold (gives glass refraction sharp bands)
        val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        fun drawRidge(path: Path, widthPx: Float, color: Int) {
            ridgePaint.strokeWidth = widthPx
            ridgePaint.color = color
            canvas.drawPath(path, ridgePaint)
        }

        val ridgeA = Path().apply {
            moveTo(-wf * 0.10f, hf * 0.39f)
            cubicTo(wf * 0.26f, hf * 0.25f, wf * 0.60f, hf * 0.04f, wf * 1.12f, hf * 0.14f)
        }
        val ridgeB = Path().apply {
            moveTo(-wf * 0.10f, hf * 0.43f)
            cubicTo(wf * 0.33f, hf * 0.39f, wf * 0.68f, hf * 0.57f, wf * 1.12f, hf * 0.45f)
        }
        val ridgeC = Path().apply {
            moveTo(-wf * 0.10f, hf * 0.73f)
            cubicTo(wf * 0.38f, hf * 0.63f, wf * 0.62f, hf * 0.89f, wf * 1.12f, hf * 0.75f)
        }

        if (isDark) {
            drawRidge(ridgeA, 34f, 0x26A8B8FF)
            drawRidge(ridgeA, 10f, 0x55DCE6FF)
            drawRidge(ridgeA, 3.5f, 0xAAFFFFFF.toInt())

            drawRidge(ridgeB, 42f, 0x2899A9F0)
            drawRidge(ridgeB, 12f, 0x5AD0DCFF)
            drawRidge(ridgeB, 4f, 0xBBFFFFFF.toInt())

            drawRidge(ridgeC, 36f, 0x22899CE8)
            drawRidge(ridgeC, 10f, 0x48C5D4FF)
            drawRidge(ridgeC, 3f, 0x99EEF4FF.toInt())
        } else {
            drawRidge(ridgeA, 38f, 0x44FFFFFF)
            drawRidge(ridgeA, 12f, 0x88FFFDF9.toInt())
            drawRidge(ridgeA, 4f, 0xDDFFFFFF.toInt())

            drawRidge(ridgeB, 44f, 0x38FFFFFF)
            drawRidge(ridgeB, 14f, 0x85FFFBF2.toInt())
            drawRidge(ridgeB, 4.5f, 0xEEFFFFFF.toInt())

            drawRidge(ridgeC, 34f, 0x30FFFFFF)
            drawRidge(ridgeC, 10f, 0x70FFFFFF)
            drawRidge(ridgeC, 3.5f, 0xCCFFFFFF.toInt())
        }

        // 7. Subtle shadow crease tucked just under each ridge for crisp depth contrast
        val shadowA = Path().apply {
            moveTo(-wf * 0.10f, hf * 0.405f)
            cubicTo(wf * 0.26f, hf * 0.265f, wf * 0.60f, hf * 0.055f, wf * 1.12f, hf * 0.155f)
        }
        val shadowB = Path().apply {
            moveTo(-wf * 0.10f, hf * 0.445f)
            cubicTo(wf * 0.33f, hf * 0.405f, wf * 0.68f, hf * 0.585f, wf * 1.12f, hf * 0.465f)
        }
        drawRidge(shadowA, 22f, if (isDark) 0x55000000 else 0x28403224)
        drawRidge(shadowB, 26f, if (isDark) 0x60000000 else 0x2A3B2E22)

        return bitmap
    }
}

private val DarkFallbackBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF070B14), Color(0xFF0B1429), Color(0xFF0E1A36), Color(0xFF080B12)),
)

private val LightFallbackBrush = Brush.linearGradient(
    colors = listOf(Color(0xFFF5F8FD), Color(0xFFE5EEF9), Color(0xFFDCE7F6), Color(0xFFF4F7FC)),
)

@Composable
internal fun ForkAlloyWallpaper(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    customSlot: ForkAlloyWallpaperSlot? = null,
    customRevision: Long = 0L,
    crop: ForkAlloyWallpaperCrop = ForkAlloyWallpaperCrop.Default,
) {
    val context = LocalContext.current.applicationContext ?: LocalContext.current
    val dm = context.resources.displayMetrics
    val widthPx = dm.widthPixels
    val heightPx = dm.heightPixels
    val lowMemory = ForkAlloyDeviceTier.isLowEndDevice(context)
    val cached = ForkAlloyWallpaperCache.getCached(
        isDark = isDark,
        widthPx = widthPx,
        heightPx = heightPx,
        lowMemory = lowMemory,
        customSlot = customSlot,
        customRevision = customRevision,
    )
    val bitmap by produceState(
        initialValue = cached,
        context,
        isDark,
        customSlot,
        customRevision,
        widthPx,
        heightPx,
        lowMemory,
    ) {
        if (cached == null) {
            value = kotlinx.coroutines.withContext(Dispatchers.Default) {
                ForkAlloyWallpaperCache.get(
                    context = context,
                    isDark = isDark,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    lowMemory = lowMemory,
                    customSlot = customSlot,
                    customRevision = customRevision,
                )
            }
        } else {
            value = cached
        }
    }
    val currentBitmap = bitmap
    val normalizedCrop = crop.normalized()
    if (currentBitmap != null) {
        val needsTransform = normalizedCrop.zoom != 1f || normalizedCrop.biasX != 0f || normalizedCrop.biasY != 0f
        Image(
            bitmap = currentBitmap,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .then(modifier)
                .then(if (normalizedCrop.dim == 0f) Modifier else Modifier.drawWithContent {
                    drawContent()
                    drawRect(Color.Black, alpha = normalizedCrop.dim)
                })
                .then(if (normalizedCrop.blurDp == 0f) Modifier else Modifier.blur(normalizedCrop.blurDp.dp))
                .then(
                    if (needsTransform) {
                        Modifier.graphicsLayer {
                            scaleX = normalizedCrop.zoom
                            scaleY = normalizedCrop.zoom
                            val (tx, ty) = computeWallpaperCropTranslation(
                                imageWidth = currentBitmap.width,
                                imageHeight = currentBitmap.height,
                                viewportWidth = size.width,
                                viewportHeight = size.height,
                                crop = normalizedCrop,
                            )
                            translationX = tx
                            translationY = ty
                        }
                    } else {
                        Modifier
                    },
                ),
            contentScale = contentScale,
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isDark) DarkFallbackBrush else LightFallbackBrush)
                .then(modifier),
        )
    }
}

@Composable
internal fun ForkAlloyBlurredWallpaper(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    customSlot: ForkAlloyWallpaperSlot? = null,
    customRevision: Long = 0L,
) {
    val context = LocalContext.current.applicationContext ?: LocalContext.current
    val dm = context.resources.displayMetrics
    val cached = ForkAlloyWallpaperCache.getCachedBlurred(
        isDark = isDark,
        customSlot = customSlot,
        customRevision = customRevision,
    )
    val bitmap by produceState(
        initialValue = cached,
        context,
        isDark,
        customSlot,
        customRevision,
        dm.widthPixels,
        dm.heightPixels,
    ) {
        if (cached == null) {
            value = kotlinx.coroutines.withContext(Dispatchers.Default) {
                ForkAlloyWallpaperCache.getBlurred(
                    context = context,
                    isDark = isDark,
                    widthPx = dm.widthPixels,
                    heightPx = dm.heightPixels,
                    customSlot = customSlot,
                    customRevision = customRevision,
                )
            }
        } else {
            value = cached
        }
    }
    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().then(modifier),
            contentScale = contentScale,
            filterQuality = FilterQuality.Medium,
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isDark) DarkFallbackBrush else LightFallbackBrush)
                .then(modifier),
        )
    }
}
