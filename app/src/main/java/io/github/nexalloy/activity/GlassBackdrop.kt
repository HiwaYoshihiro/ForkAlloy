package io.github.nexalloy.activity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.nexalloy.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Lightweight flat backdrop for Standard mode without offscreen layer allocation or recording. */
internal data class SolidColorBackdrop(private val color: Color) : Backdrop {
    override val isCoordinatesDependent: Boolean get() = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        drawRect(color)
    }
}

/**
 * Authentic iOS 27 Liquid Glass studio wallpaper cache decoded once asynchronously per appearance
 * (backed by compact 1080p WebP assets with a procedural sculpted-silk fallback).
 */
internal object ForkAlloyWallpaperCache {
    @Volatile
    private var light: Cached? = null

    @Volatile
    private var dark: Cached? = null

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private class Cached(
        val width: Int,
        val height: Int,
        val bitmap: ImageBitmap,
        val isStaticAsset: Boolean,
    )

    private fun Cached.matches(width: Int, height: Int): Boolean =
        isStaticAsset || (this.width == width && this.height == height)

    private fun normalizedDimensions(widthPx: Int, heightPx: Int): Pair<Int, Int> {
        val rawW = widthPx.coerceAtLeast(360)
        val rawH = heightPx.coerceAtLeast(640)
        val scale = minOf(1f, 1080f / rawW, 1920f / rawH)
        val width = (rawW * scale).roundToInt().coerceIn(360, 1080)
        val height = (rawH * scale).roundToInt().coerceIn(640, 1920)
        return width to height
    }

    fun getCached(isDark: Boolean, widthPx: Int, heightPx: Int): ImageBitmap? {
        val existing = (if (isDark) dark else light) ?: return null
        if (existing.isStaticAsset) return existing.bitmap
        val (width, height) = normalizedDimensions(widthPx, heightPx)
        return if (existing.matches(width, height)) existing.bitmap else null
    }

    fun warmUpAsync(
        context: Context?,
        isDark: Boolean,
        widthPx: Int,
        heightPx: Int,
        lowMemory: Boolean = false,
    ) {
        if (getCached(isDark, widthPx, heightPx) != null) return
        val appContext = context?.applicationContext ?: context
        warmupScope.launch {
            get(context = appContext, isDark = isDark, widthPx = widthPx, heightPx = heightPx, lowMemory = lowMemory)
        }
    }

    fun clear() {
        synchronized(this) {
            light = null
            dark = null
        }
    }

    fun get(
        context: Context?,
        isDark: Boolean,
        widthPx: Int,
        heightPx: Int,
        lowMemory: Boolean = false,
    ): ImageBitmap {
        val existing = if (isDark) dark else light
        if (existing != null && existing.isStaticAsset) return existing.bitmap
        val (width, height) = normalizedDimensions(widthPx, heightPx)
        if (existing != null && existing.matches(width, height)) {
            return existing.bitmap
        }
        val appContext = context?.applicationContext ?: context
        return synchronized(this) {
            val cached = if (isDark) dark else light
            if (cached != null && cached.matches(width, height)) {
                return@synchronized cached.bitmap
            }
            val decoded = appContext?.let { ctx ->
                runCatching {
                    val resId = if (isDark) R.drawable.ios27_wallpaper_dark else R.drawable.ios27_wallpaper_light
                    BitmapFactory.decodeResource(
                        ctx.resources,
                        resId,
                        BitmapFactory.Options().apply {
                            // Opaque silk wallpaper needs no alpha channel; RGB_565 halves GPU texture RAM.
                            inPreferredConfig = Bitmap.Config.RGB_565
                            inScaled = false
                            if (lowMemory || minOf(widthPx, heightPx) <= 720) {
                                inSampleSize = 2
                            }
                        },
                    )?.apply { prepareToDraw() }?.asImageBitmap()
                }.getOrNull()
            }
            val entry = if (decoded != null) {
                Cached(decoded.width, decoded.height, decoded, isStaticAsset = true)
            } else {
                val rendered = renderSilkWallpaper(isDark = isDark, w = width, h = height)
                    .apply { prepareToDraw() }
                    .asImageBitmap()
                Cached(width, height, rendered, isStaticAsset = false)
            }
            if (isDark) dark = entry else light = entry
            entry.bitmap
        }
    }

    private fun renderSilkWallpaper(isDark: Boolean, w: Int, h: Int): Bitmap {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // 1. Rich sculptural base gradient
        paint.shader = if (isDark) {
            LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(
                    0xFF1A1E2E.toInt(),
                    0xFF0E111B.toInt(),
                    0xFF1E2235.toInt(),
                    0xFF090B12.toInt(),
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
        } else {
            LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(
                    0xFFD7C8B5.toInt(),
                    0xFFEBE4DA.toInt(),
                    0xFFC2B7AA.toInt(),
                    0xFF8C8994.toInt(),
                ),
                floatArrayOf(0f, 0.32f, 0.66f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, paint)

        // 2. Sculpted upper-left luminous swell (provides rich warm/cool contrast under top cards)
        paint.shader = RadialGradient(
            wf * 0.16f, hf * 0.18f, wf * 0.95f,
            if (isDark) {
                intArrayOf(0xFF474E72.toInt(), 0x88242A44.toInt(), 0x00000000)
            } else {
                intArrayOf(0xFFFFF6E8.toInt(), 0xCCE8DAC6.toInt(), 0x00FFFFFF)
            },
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, paint)

        // 3. Sweeping sculpted silk ribbon 1 (upper diagonal crest)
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
                    0xFF393E5C.toInt(),
                    0xFF121521.toInt(),
                    0xFF565E86.toInt(),
                    0xFF171B2A.toInt(),
                )
            } else {
                intArrayOf(
                    0xFFF8F1E7.toInt(),
                    0xFFAE9C89.toInt(),
                    0xFFFFFBF4.toInt(),
                    0xFF776B62.toInt(),
                )
            },
            floatArrayOf(0f, 0.36f, 0.64f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ribbon1, paint)

        // 4. Sweeping silk fold 2 (central S-curve — sits right under Regular/Clear cards!)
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
                    0xFF141826.toInt(),
                    0xFF454D70.toInt(),
                    0xFF1B1F30.toInt(),
                    0xFF6A739C.toInt(),
                    0xFF0E111A.toInt(),
                )
            } else {
                intArrayOf(
                    0xFF8A7A6B.toInt(),
                    0xFFF5EFE6.toInt(),
                    0xFFB4A89B.toInt(),
                    0xFFFFFBF5.toInt(),
                    0xFF6B6A75.toInt(),
                )
            },
            floatArrayOf(0f, 0.25f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ribbon2, paint)

        // 5. Lower sculptural wave (sits behind bottom controls and floating bar)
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
                    0xFF2B3149.toInt(),
                    0xFF0D1018.toInt(),
                    0xFF3E4566.toInt(),
                    0xFF131623.toInt(),
                )
            } else {
                intArrayOf(
                    0xFFE5DDD3.toInt(),
                    0xFF5D5F6D.toInt(),
                    0xFFABA9B4.toInt(),
                    0xFF7B7D8B.toInt(),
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
    colors = listOf(Color(0xFF1A1E2E), Color(0xFF0E111B), Color(0xFF1E2235), Color(0xFF090B12)),
)

private val LightFallbackBrush = Brush.linearGradient(
    colors = listOf(Color(0xFFD7C8B5), Color(0xFFEBE4DA), Color(0xFFC2B7AA), Color(0xFF8C8994)),
)

@Composable
internal fun ForkAlloyWallpaper(
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalGlassColors.current.isDark,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current.applicationContext ?: LocalContext.current
    val dm = context.resources.displayMetrics
    val widthPx = dm.widthPixels
    val heightPx = dm.heightPixels
    val lowMemory = ForkAlloyDeviceTier.isLowEndDevice(context)
    val cached = ForkAlloyWallpaperCache.getCached(isDark = isDark, widthPx = widthPx, heightPx = heightPx)
    val bitmap by produceState(initialValue = cached, context, isDark) {
        if (value == null) {
            value = kotlinx.coroutines.withContext(Dispatchers.Default) {
                ForkAlloyWallpaperCache.get(
                    context = context,
                    isDark = isDark,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    lowMemory = lowMemory,
                )
            }
        }
    }
    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().then(modifier),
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
