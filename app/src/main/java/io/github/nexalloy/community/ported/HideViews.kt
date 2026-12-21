package io.github.nexalloy.community.ported

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import io.github.nexalloy.hookMethod

// Multiple patches in the same process share one Activity callback and one layout observer.
private val hiddenIds = mutableMapOf<String, Set<String>>()

@Synchronized
internal fun hideViews(packageName: String, ids: Set<String>) {
    val previous = hiddenIds[packageName]
    if (previous != null) {
        hiddenIds[packageName] = previous + ids
        return
    }
    Activity::class.java.getDeclaredMethod("onPostCreate", Bundle::class.java).hookMethod {
        after { param ->
            val activity = param.thisObject as? Activity ?: return@after
            if (activity.packageName != packageName || activity.isFinishing || activity.isDestroyed) return@after
            val root = activity.window?.decorView ?: return@after
            val targets = hiddenIds[packageName].orEmpty().mapNotNullTo(hashSetOf()) {
                root.resources.getIdentifier(it, "id", packageName).takeIf { id -> id != 0 }
            }
            if (targets.isEmpty()) return@after
            val listener = ViewTreeObserver.OnGlobalLayoutListener { hideChildren(root, targets) }
            root.viewTreeObserver.addOnGlobalLayoutListener(listener)
            root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) {
                    val observer = v.viewTreeObserver
                    if (observer.isAlive) observer.removeOnGlobalLayoutListener(listener)
                    v.removeOnAttachStateChangeListener(this)
                }
            })
            listener.onGlobalLayout()
        }
    }
    hiddenIds[packageName] = ids
}

// Recycled list items may have the same ID. A single findViewById misses later rows.
private fun hideChildren(view: View, ids: Set<Int>) {
    if (view.visibility == View.GONE) return
    if (view.id in ids) {
        view.visibility = View.GONE
    } else if (view is ViewGroup) {
        for (i in 0 until view.childCount) hideChildren(view.getChildAt(i), ids)
    }
}
