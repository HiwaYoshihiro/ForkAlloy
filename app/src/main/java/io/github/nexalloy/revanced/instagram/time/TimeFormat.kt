package io.github.nexalloy.revanced.instagram.time

import android.content.Context
import android.text.format.DateUtils
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object TimeFormat {
    private class ThreadCache(
        var locale: Locale,
        var timeZoneId: String,
        var timeFormat: DateFormat,
        val now: Calendar,
        val then: Calendar,
        val date: Date,
    )

    private val local = ThreadLocal<ThreadCache>()

    private fun cacheFor(locale: Locale): ThreadCache {
        val tz = TimeZone.getDefault()
        val tzId = tz.id
        val existing = local.get()
        if (existing != null && existing.locale == locale && existing.timeZoneId == tzId) {
            return existing
        }
        return ThreadCache(
            locale = locale,
            timeZoneId = tzId,
            timeFormat = DateFormat.getTimeInstance(DateFormat.SHORT, locale),
            now = Calendar.getInstance(tz, locale),
            then = Calendar.getInstance(tz, locale),
            date = Date(),
        ).also(local::set)
    }

    fun exact(ctx: Context, at: Long): String {
        val locale = ctx.resources.configuration.locales[0]
        val cache = cacheFor(locale)
        cache.date.time = at
        val time = cache.timeFormat.format(cache.date)
        cache.now.timeInMillis = System.currentTimeMillis()
        cache.then.timeInMillis = at
        val sameYear = cache.now.get(Calendar.YEAR) == cache.then.get(Calendar.YEAR)
        val sameDay = sameYear && cache.now.get(Calendar.DAY_OF_YEAR) == cache.then.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return time
        var flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
        if (sameYear) flags = flags or DateUtils.FORMAT_NO_YEAR
        return DateUtils.formatDateTime(ctx, at, flags) + ", " + time
    }
}
