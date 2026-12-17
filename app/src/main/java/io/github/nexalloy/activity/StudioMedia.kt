package io.github.nexalloy.activity

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.net.Uri
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal data class Studio(val prefs: ForkAlloyUiPreferences, val style: StudioStyle, val glass: Boolean)
internal val LocalStudio = staticCompositionLocalOf<Studio> { error("Missing ManagerTheme") }
internal val LocalStudioAnimations = compositionLocalOf { true }

internal fun Context.studioFile(name: String): File {
    require(name.matches(Regex("asset-[0-9a-f-]{36}")))
    return File(File(filesDir, "studio"), name)
}

// A single theme image may be shared by many visible rows. Share static pixels,
// but give each animated drawable its own callback and a smaller decode size.
private val stills = object : android.util.LruCache<String, android.graphics.Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: android.graphics.Bitmap) = value.allocationByteCount
}
private val decoderDispatcher = Dispatchers.IO.limitedParallelism(2)

private fun decode(file: File, panel: Boolean = false): Drawable =
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val longest = maxOf(info.size.width, info.size.height)
        val cap = if (panel) 720 else if (info.isAnimated) 1080 else 1920
        if (longest > cap) decoder.setTargetSampleSize((longest + cap - 1) / cap)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

internal fun Context.importStudioAsset(slot: String, uri: Uri): String {
    require(slot in studioSlots && uri.scheme == "content")
    val file = studioFile("asset-" + java.util.UUID.randomUUID())
    file.parentFile?.mkdirs()
    val limit = (if (slot == "music") 48 else if (slot == "font") 12 else 24) * 1024 * 1024
    try {
        requireNotNull(contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { out ->
                val buffer = ByteArray(32768)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= limit)
                    out.write(buffer, 0, count)
                }
            }
        }
        when (slot) {
            "font" -> requireNotNull(Typeface.Builder(file).build())
            "music" -> {
                val player = MediaPlayer()
                try {
                    player.setDataSource(file.path)
                    player.prepare()
                    require(player.duration > 0)
                } finally { player.release() }
            }
            else -> decode(file)
        }
        return file.name
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

@Composable
internal fun studioFont(name: String?): FontFamily? {
    if (name == null) return null
    val context = LocalContext.current
    return key(name) {
        produceState<FontFamily?>(null) {
            value = withContext(Dispatchers.IO) {
                runCatching { Typeface.Builder(context.studioFile(name)).build()?.let { FontFamily(it) } }.getOrNull()
            }
        }.value
    }
}

@Composable
internal fun StudioImage(name: String, panel: Boolean = false) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val image = key(name, panel) {
        produceState<Drawable?>(null) {
            value = withContext(decoderDispatcher) {
                runCatching {
                    val id = "$name:$panel"
                    val cached = stills.get(id)
                    if (cached != null) android.graphics.drawable.BitmapDrawable(context.resources, cached)
                    else decode(context.studioFile(name), panel).also {
                        if (it is android.graphics.drawable.BitmapDrawable) stills.put(id, it.bitmap)
                    }
                }.getOrNull()
            }
        }.value
    } ?: return
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
        update = { it.setImageDrawable(image) }, modifier = Modifier.fillMaxSize(),
    )
    if (image is AnimatedImageDrawable && LocalStudioAnimations.current) DisposableEffect(image, owner) {
        image.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) image.start()
            if (event == Lifecycle.Event.ON_PAUSE) image.stop()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); image.stop() }
    }
}

@Composable
internal fun StudioMusic(name: String?, volume: Float, loop: Boolean) {
    if (name == null) return
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    DisposableEffect(owner, name, volume, loop) {
        val player = MediaPlayer()
        var ready = false
        var released = false
        var completed = false
        fun play() {
            if (!released && ready && !completed && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                player.start()
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) play()
            if (event == Lifecycle.Event.ON_PAUSE && ready && player.isPlaying) player.pause()
        }
        owner.lifecycle.addObserver(observer)
        player.setOnErrorListener { _, _, _ -> ready = false; true }
        player.setOnCompletionListener { completed = true }
        player.setOnPreparedListener { ready = true; play() }
        runCatching {
            player.setDataSource(context.studioFile(name).path)
            player.isLooping = loop
            player.setVolume(volume, volume)
            player.prepareAsync()
        }
        onDispose {
            released = true
            owner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
}
