package io.github.nexalloy

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.os.Bundle
import android.os.Process
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XposedBridge
import java.util.concurrent.atomic.AtomicInteger

/**
 * Module status messages belong to the person using the patched app, but patching is not
 * something only a foreground launch does: a push notification, a widget refresh or the system
 * waking a package up all run the same entry point and apply the same patches. The message used
 * to be a plain toast, so it landed on top of whatever was actually on screen. That is how
 * "ForkAlloy is initializing, please wait..." ended up over a running game.
 *
 * Every message the module raises on its own is now gated on the patched app being in front.
 * A withheld message is logged instead of dropped silently, and the report file keeps the
 * patch failures, so nothing is lost for someone who goes looking.
 */
internal object UserNotice {
    private val resumedActivities = AtomicInteger()
    private val shownCount = AtomicInteger()
    private val withheldCount = AtomicInteger()

    @Volatile
    private var watched: Application? = null

    /** Counts resumed host activities once per process; cheap and cannot lag a fast app switch. */
    fun watch(app: Application) {
        if (watched === app) return
        synchronized(this) {
            if (watched === app) return
            watched = app
            runCatching {
                app.registerActivityLifecycleCallbacks(
                    object : Application.ActivityLifecycleCallbacks {
                        override fun onActivityCreated(activity: Activity, state: Bundle?) {}
                        override fun onActivityStarted(activity: Activity) {}
                        override fun onActivityResumed(activity: Activity) {
                            resumedActivities.incrementAndGet()
                        }

                        override fun onActivityPaused(activity: Activity) {
                            // A resumed count left above the real one would keep toasts alive
                            // for a backgrounded app, so never let it go negative either.
                            while (true) {
                                val current = resumedActivities.get()
                                if (current == 0) return
                                if (resumedActivities.compareAndSet(current, current - 1)) return
                            }
                        }

                        override fun onActivityStopped(activity: Activity) {}
                        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
                        override fun onActivityDestroyed(activity: Activity) {}
                    }
                )
            }.onFailure { XposedBridge.log(it) }
        }
    }

    /**
     * True when this process has a resumed activity, or when the system still rates it as
     * foreground/visible. Unknown answers stay visible: silencing a message we cannot judge
     * would hide real failures on a ROM whose process list is restricted.
     */
    fun isHostVisible(): Boolean {
        if (resumedActivities.get() > 0) return true
        return when (processImportance()) {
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
        XposedBridge.log("[ForkAlloy] not shown, host app is in the background: $message")
        Logger.printInfo { "Notice withheld, host app is in the background: $message" }
    }

    /** One line for the diagnostics report, so a missing popup is explainable afterwards. */
    fun summary(): String {
        val state = if (isHostVisible()) "in front" else "in the background"
        return "${shownCount.get()} shown / ${withheldCount.get()} withheld (host $state)"
    }

    private fun processImportance(): Int? = runCatchingOrNull {
        val context = Utils.getContext() ?: return@runCatchingOrNull null
        val manager = context.getSystemService(ActivityManager::class.java)
            ?: return@runCatchingOrNull null
        manager.runningAppProcesses
            ?.firstOrNull { it.pid == Process.myPid() }
            ?.importance
    }
}
