package io.github.nexalloy.revanced.instagram.reels

import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import app.morphe.extension.shared.Logger
import java.lang.reflect.Modifier

private const val TAG = "[Fancy reels]"

/** Delay before the first action, so the bar has been laid out and a tab is clickable. */
internal const val START_DELAY_MS = 1_500L

/** How long one reel may play before the next one is pulled in. */
internal const val SCROLL_INTERVAL_MS = 6_000L

/** Anything shorter than this fraction of the screen is a strip, not the reel pager. */
private const val FULL_HEIGHT_FRACTION = 0.6f

/**
 * Drives the tab bar from the outside.
 *
 * Instagram already owns "open this destination" - the tab's own click, which goes bar -> delegate
 * -> pager. Both features press that instead of poking at models, so nothing here depends on an
 * obfuscated tab-switching method. Auto-scroll then keeps the visible reel pager moving, found by
 * walking the view tree rather than by naming a binder.
 *
 * The pager types are reached reflectively on purpose: Instagram's own ViewPager2 and RecyclerView
 * live in its dex, not in this module, and the two patches must not add a dependency the app does
 * not have.
 */
internal object ReelsTabs {

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var bar: View? = null
    @Volatile private var reelsIndex: Int = -1
    @Volatile private var onReels = false
    @Volatile private var running = false

    var openOnLaunch = false
    var autoScroll = false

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
        if (!running) {
            running = true
            handler.postDelayed(pump, START_DELAY_MS)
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

    private val pump = object : Runnable {
        override fun run() {
            val target = bar
            if (target != null) {
                runCatching {
                    if (!onReels && openOnLaunch) openReels(target)
                    if (onReels && autoScroll) advance(target)
                }.onFailure { Logger.printException({ "$TAG tick failed" }, it) }
            }
            handler.postDelayed(this, SCROLL_INTERVAL_MS)
        }
    }

    /**
     * Presses the Reels tab. `isSelected` is the bar's own state, written when the pager reports
     * the page, so it tells us both that the press landed and that reels are on screen.
     */
    private fun openReels(bar: View) {
        val views = tabViews(bar) ?: return
        val tab = views.getOrNull(reelsIndex) as? View ?: return
        if (tab.isSelected) {
            onReels = true
            return
        }
        tab.performClick()
        Logger.printInfo { "$TAG pressed the Reels tab" }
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

    private fun advance(bar: View) {
        val root = bar.rootView ?: return
        val pager = findPager(root, bar) ?: return
        when (pager.javaClass.name) {
            "androidx.viewpager2.widget.ViewPager2" -> {
                val current = pager.callInt("getCurrentItem") ?: return
                val adapter = pager.call("getAdapter")
                val count = adapter?.callInt("getItemCount") ?: 0
                if (current + 1 < count) {
                    pager.javaClass.getMethod("setCurrentItem", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
                        .invoke(pager, current + 1, true)
                }
            }
            "androidx.recyclerview.widget.RecyclerView" -> {
                pager.javaClass.getMethod("smoothScrollBy", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                    .invoke(pager, 0, pager.height)
            }
        }
    }

    private fun Any.call(name: String): Any? = runCatching {
        javaClass.getMethod(name).invoke(this)
    }.getOrNull()

    private fun Any.callInt(name: String): Int? = call(name) as? Int

    /**
     * The full-height scroller that is not an ancestor of the tab bar: the bar lives inside the
     * main tab pager, so skipping ancestors leaves the reel pager.
     */
    private fun findPager(root: View, bar: View): View? {
        val minHeight = (root.height * FULL_HEIGHT_FRACTION).toInt()
        var found: View? = null

        fun walk(view: View) {
            if (found != null) return
            val scroller = view.javaClass.name == "androidx.viewpager2.widget.ViewPager2" ||
                view.javaClass.name == "androidx.recyclerview.widget.RecyclerView"
            if (view !== bar && isAncestorOf(view, bar)) return
            if (scroller && view !== bar && view.height >= minHeight) {
                val adapter = view.call("getAdapter")
                val count = adapter?.callInt("getItemCount") ?: 0
                if (count > 1) {
                    found = view
                    return
                }
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) walk(view.getChildAt(i))
            }
        }

        walk(root)
        return found
    }

    private fun isAncestorOf(candidate: View, child: View): Boolean {
        var parent = child.parent
        while (parent != null) {
            if (parent === candidate) return true
            parent = parent.parent
        }
        return false
    }
}
