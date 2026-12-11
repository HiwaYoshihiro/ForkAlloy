package io.github.nexalloy.revanced.instagram.download

import io.github.nexalloy.revanced.shared.MetaFieldAccessor
import io.github.nexalloy.revanced.shared.media.Dash
import java.lang.reflect.Method

internal object AudioSource {

    class Audio(val url: String, val fromMs: Long, val lengthMs: Long)

    private const val MUSIC_INFO = "com.instagram.api.schemas.MusicInfo"
    private const val TRACK_DATA = "com.instagram.api.schemas.TrackData"

    private var holders: List<MetaFieldAccessor> = emptyList()
    private var musicInfo: Class<*>? = null
    private var trackGetter: Method? = null
    private var consumptionGetter: Method? = null
    private var urlGetter: Method? = null
    private var startGetter: Method? = null
    private var lengthGetter: Method? = null

    fun bind(
        cl: ClassLoader,
        holders: List<MetaFieldAccessor>,
        track: Method,
        consumption: Method,
        url: Method,
        start: Method,
        length: Method,
    ) {
        fun viaInterface(cls: Class<*>, m: Method) = cls.getMethod(m.name)
        this.holders = holders.filter { it.isAvailable }
        val infoClass = cl.loadClass(MUSIC_INFO)
        musicInfo = infoClass
        trackGetter = viaInterface(infoClass, track)
        val boundConsumption = viaInterface(infoClass, consumption)
        consumptionGetter = boundConsumption
        urlGetter = viaInterface(cl.loadClass(TRACK_DATA), url)
        val consumptionClass = boundConsumption.returnType
        startGetter = viaInterface(consumptionClass, start)
        lengthGetter = viaInterface(consumptionClass, length)
    }

    fun of(media: Any?, parent: Any? = null): Audio? {
        media ?: return null
        if (MediaResolver.isVideo(media) || MediaResolver.videoUrl(media) != null) {
            val track = MediaResolver.dashManifest(media)?.let { Dash.bestAudio(Dash.parse(it)) } ?: return null
            return Audio(track.url, -1, -1)
        }
        return music(media) ?: parent?.let(::music)
    }

    private fun music(media: Any): Audio? {
        val info = holders.firstNotNullOfOrNull { holder ->
            val value = runCatching { holder.get(media) }.getOrNull() ?: return@firstNotNullOfOrNull null
            musicInfoOf(value)
        } ?: return null
        val track = runCatching { trackGetter?.invoke(info) }.getOrNull() ?: return null
        val url = runCatching { urlGetter?.invoke(track) as? String }.getOrNull()?.takeIf { it.startsWith("http") } ?: return null
        val part = runCatching { consumptionGetter?.invoke(info) }.getOrNull()
        val from = runCatching { startGetter?.invoke(part) as? Int }.getOrNull()
        val length = runCatching { lengthGetter?.invoke(part) as? Int }.getOrNull()
        return Audio(url, from?.toLong() ?: -1, length?.toLong() ?: -1)
    }

    private fun musicInfoOf(holder: Any): Any? {
        val type = musicInfo ?: return null
        if (type.isInstance(holder)) return holder
        val getter = holder.javaClass.methods.singleOrNull { it.parameterCount == 0 && it.returnType == type } ?: return null
        return runCatching { getter.invoke(holder) }.getOrNull()
    }
}
