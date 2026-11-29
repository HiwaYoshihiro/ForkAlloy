package io.github.nexalloy.revanced.instagram.reels

import android.os.Handler
import android.os.Looper
import android.view.View
import app.morphe.extension.shared.Logger
import java.lang.reflect.Modifier

private const val TAG = "[Fancy reels]"

/** Delay before the first press, so the bar has been laid out and a tab is clickable. */
internal const val START_DELAY_MS = 1_500L

/** Interval between attempts while waiting for the bar to be ready. */
private const val RETRY_MS = 1_000L

/**
 * Presses the Reels tab once the bar exists.
 *
 * Instagram already has "open this destination" - the tab's own click, which goes bar -> delegate
 * -> pager. This presses that instead of naming an obfuscated tab-switching method, and it waits
 * for the bar's own `isSelected` to flip rather than assuming the press landed.
 *
 * Auto-scroll is **not** driven from here: Instagram ships its own `ClipsAutoScroller`, switched on
 * by [disableAutoScrollCheck]'s counterpart in the patch. A timer of our own would fight it.
 */
internal object ReelsTabs {

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var bar: View? = null
    @Volatile private var reelsIndex: Int = -1
    @Volatile private var opened = false
    @Volatile private var pumping = false

    var openOnLaunch = false

    fun onTabsSet(bar: View, models: List<*>?) {
        if (models.isNullOrEmpty()) return
        val index = indexOfReels(models)
        if (index < 0) {
            Logger.printInfo { "$TAG no Reels entry among ${models.size} tabs" }
            return
        }
        this.bar = bar
        this.reelsIndex = index
        Logger.printInfo { "$TAG Reels is tab $index of ${models.size}" }
        if (!pumping) {
            pumping = true
            handler.postDelayed(press, START_DELAY_MS)
        }
    }

    /** Each tab model carries exactly one String: the destination it opens. */
    private fun indexOfReels(models: List<*>): Int {
        models.forEachIndexed { index, model ->
            val id = identifierOf(model)
            if (id != null && id.contains("clips", ignoreCase = true)) return index
        }
        return -1
    }

    private fun identifierOf(model: Any?): String? {
        model ?: return null
        var c: Class<*>? = model.javaClass
        while (c != null && c != Any::class.java) {
            val strings = c.declaredFields.filter {
                it.type == String::class.java && !Modifier.isStatic(it.modifiers)
            }
            if (strings.size == 1) {
                return runCatching {
                    strings[0].isAccessible = true
                    strings[0].get(model) as? String
                }.getOrNull()
            }
            c = c.superclass
        }
        return null
    }

    private val press = object : Runnable {
        override fun run() {
            val target = bar
            if (target != null && !opened && openOnLaunch) {
                runCatching { opened = openReels(target) }
                    .onFailure { Logger.printException({ "$TAG couldn't press the tab" }, it) }
            }
            if (!opened) handler.postDelayed(this, RETRY_MS)
        }
    }

    private fun openReels(bar: View): Boolean {
        val views = tabViews(bar) ?: return false
        val tab = views.getOrNull(reelsIndex) as? View ?: return false
        if (tab.isSelected) return true
        tab.performClick()
        Logger.printInfo { "$TAG pressed the Reels tab" }
        return true
    }

    /** The bar holds the views it built in one list field. */
    private fun tabViews(bar: View): List<*>? {
        var c: Class<*>? = bar.javaClass
        while (c != null && c != Any::class.java) {
            val lists = c.declaredFields.filter {
                List::class.java.isAssignableFrom(it.type) && !Modifier.isStatic(it.modifiers)
            }
            if (lists.size == 1) {
                return runCatching {
                    lists[0].isAccessible = true
                    lists[0].get(bar) as? List<*>
                }.getOrNull()
            }
            c = c.superclass
        }
        return null
    }
}
