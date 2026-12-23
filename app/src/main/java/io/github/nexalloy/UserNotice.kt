package io.github.nexalloy

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.os.Bundle
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XposedBridge
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Module status messages belong to the person using the patched app, but patching is not
 * something only a foreground launch does: a push notification, a widget refresh or the system
 * waking a package up all run the same entry point and apply the same patches. The message used
 * to be a plain toast, so it landed on top of whatever was actually on screen. That is how
 * "ForkAlloy is initializing, please wait..." ended up over a running game.
 *
 * Every message the module raises on its own is now gated on the patched app being in front.
 * Withheld messages are suppressed from toast and LSPosed logs to keep background wakeups quiet,
 * while the diagnostics report retains the shown/withheld counts.
 */
internal object UserNotice {
    private val visibleActivities = Collections.newSetFromMap(WeakHashMap<Activity, Boolean>())
    private val shownCount = AtomicInteger()
    private val withheldCount = AtomicInteger()

    @Volatile
    private var hasVisibleActivity = false

    @Volatile
    private var callbacksRegistered = false

    @Volatile
    private var watched: Application? = null

    /** Tracks started/resumed host activities by identity once per process. */
    fun watch(app: Application) {
        if (watched === app) return
        synchronized(this) {
            if (watched === app) return
            watched = app
            runCatching {
                app.registerActivityLifecycleCallbacks(
                    object : Application.ActivityLifecycleCallbacks {
                        override fun onActivityCreated(activity: Activity, state: Bundle?) {}
                        override fun onActivityStarted(activity: Activity) = markVisible(activity)
                        override fun onActivityResumed(activity: Activity) = markVisible(activity)
                        override fun onActivityPaused(activity: Activity) {}
                        override fun onActivityStopped(activity: Activity) = markHidden(activity)
                        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
                        override fun onActivityDestroyed(activity: Activity) = markHidden(activity)
                    }
                )
                callbacksRegistered = true
            }.onFailure { XposedBridge.log(it) }
        }
    }

    private fun markVisible(activity: Activity) {
        synchronized(visibleActivities) {
            visibleActivities.add(activity)
            hasVisibleActivity = true
        }
    }

    private fun markHidden(activity: Activity) {
        synchronized(visibleActivities) {
            visibleActivities.remove(activity)
            hasVisibleActivity = visibleActivities.isNotEmpty()
        }
    }

    /**
     * True when this process has a visible activity in a foreground/visible importance band,
     * or when the system reports foreground importance without lifecycle tracking yet.
     * Unknown answers stay visible so real failures are not hidden on restricted ROMs.
     */
    fun isHostVisible(): Boolean {
        val importance = processImportance()
        if (importance != null && importance >= ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE) {
            return false
        }
        if (callbacksRegistered) {
            if (hasVisibleActivity) {
                return importance == null ||
                    importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
                    importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
            }
            return importance == null ||
                importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }
        return when (importance) {
            null -> true
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND,
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> true
            else -> false
        }
    }

    /** Shows a module status message, but only to someone already looking at the app. */
    fun show(message: String) {
        if (isHostVisible()) {
            shownCount.incrementAndGet()
            Utils.showToastLong(message)
            return
        }
        withheldCount.incrementAndGet()
        Logger.printDebug { "Notice withheld, host app is in the background: $message" }
    }

    /** One line for the diagnostics report, so a missing popup is explainable afterwards. */
    fun summary(): String {
        val state = if (isHostVisible()) "in front" else "in the background"
        return "${shownCount.get()} shown / ${withheldCount.get()} withheld (host $state)"
    }

    private fun processImportance(): Int? = runCatchingOrNull {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        state.importance.takeIf { it > 0 }
    }
}
