package io.github.nexalloy.revanced.instagram.ghost

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.IdentityHashMap

private const val MENTIONS_BTN_TAG = "ie_story_mentions_btn"

@Volatile private var sCachedStoryOptionsId = 0
@Volatile private var sStoryOptionsIdResolved = false

val GhostViewStoryMentions = patch(
    name = "View story mentions",
    description = "Adds a button in story options to view (and open) all tagged users " +
            "— including mentions hidden from the story viewer.",
) {
    View::class.java.getDeclaredMethod("onAttachedToWindow").hookMethod {
        after { param ->
            val view = param.thisObject as? View ?: return@after
            val viewId = view.id
            if (viewId == View.NO_ID) return@after

            var targetId = sCachedStoryOptionsId
            if (!sStoryOptionsIdResolved) {
                val ctx = view.context ?: return@after
                @SuppressLint("DiscouragedApi")
                val id = ctx.resources.getIdentifier(
                    "reel_viewer_options_container", "id", ctx.packageName
                ).takeIf { it != 0 }
                    ?: ctx.resources.getIdentifier("story_viewer_options", "id", ctx.packageName)
                sCachedStoryOptionsId = id
                sStoryOptionsIdResolved = true
                targetId = id
            }

            if (targetId == 0 || viewId != targetId) return@after
            val container = view as? ViewGroup ?: return@after
            val ctx = view.context ?: return@after

            injectMentionsButton(container, ctx)
        }
    }
}

private fun injectMentionsButton(container: ViewGroup, ctx: Context) {
    if (container.findViewWithTag<View>(MENTIONS_BTN_TAG) != null) return

    val btn = ImageButton(ctx).apply {
        tag = MENTIONS_BTN_TAG
        setImageResource(android.R.drawable.ic_dialog_info)
        setColorFilter(Color.WHITE)
        background = null
        contentDescription = "View story mentions"

        val size = dp(ctx, 36)
        layoutParams = LinearLayout.LayoutParams(size, size)

        setOnClickListener {
            val mediaObj = findMediaObject(container) ?: run {
                showMentionsDialog(ctx, emptyList())
                return@setOnClickListener
            }
            val mentions = extractMentions(mediaObj)
            showMentionsDialog(ctx, mentions)
        }
    }

    container.post {
        if (container.findViewWithTag<View>(MENTIONS_BTN_TAG) == null) {
            container.addView(btn)
        }
    }
}

private fun findMediaObject(root: ViewGroup): Any? {
    var v: View? = root
    repeat(6) {
        val tag = v?.tag
        if (tag != null && !tag.javaClass.name.startsWith("android") &&
            !tag.javaClass.name.startsWith("java")
        ) return tag
        v = (v?.parent as? View)
    }
    return null
}

private fun extractMentions(obj: Any): List<String> {
    val results = mutableSetOf<String>()
    val visited = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())

    fun isSkippableClass(cls: Class<*>): Boolean {
        if (cls.isPrimitive || cls.isEnum) return true
        val n = cls.name
        return n.startsWith("java.") || n.startsWith("javax.") ||
            n.startsWith("android.") || n.startsWith("androidx.") || n.startsWith("kotlin.")
    }

    fun scanObject(target: Any?, depth: Int) {
        if (target == null || depth > 3) return
        if (target is Context || target is View) return
        val cls = target.javaClass
        if (isSkippableClass(cls)) return
        if (!visited.add(target)) return

        for (f in cls.declaredFields) {
            if (Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            try {
                val value = f.get(target) ?: continue
                when {
                    f.type == String::class.java -> {
                        val s = value as String
                        if (s.startsWith("@") || (s.isNotEmpty() && !s.contains(" ") &&
                                    f.name.lowercase().contains("user"))
                        ) results.add(s.trimStart('@'))
                    }
                    value is Iterable<*> -> value.forEach { scanObject(it, depth + 1) }
                    value is Array<*> -> value.forEach { scanObject(it, depth + 1) }
                    else -> {
                        if (value is Context || value is View || isSkippableClass(value.javaClass)) continue
                        val userField = runCatching {
                            value.javaClass.getDeclaredField("username")
                                .also { it.isAccessible = true }
                        }.getOrNull()
                        if (userField != null && !Modifier.isStatic(userField.modifiers)) {
                            val username = userField.get(value) as? String
                            if (!username.isNullOrBlank()) results.add(username)
                        }
                    }
                }
            } catch (_: Throwable) {}
        }
    }

    scanObject(obj, 0)
    return results.toList().sorted()
}

private fun findActivity(context: Context): Activity? {
    var current: Context? = context
    var hops = 0
    while (current != null && hops < 16) {
        if (current is Activity) return current
        val next = (current as? ContextWrapper)?.baseContext
        if (next === current) return null
        current = next
        hops++
    }
    return null
}

private fun showMentionsDialog(ctx: Context, mentions: List<String>) {
    val activity = findActivity(ctx) ?: return
    if (activity.isFinishing || activity.isDestroyed) return

    if (mentions.isEmpty()) {
        runCatching {
            AlertDialog.Builder(activity)
                .setTitle("Story Mentions")
                .setMessage("No mentions found in this story.")
                .setPositiveButton("OK", null)
                .show()
        }
        return
    }

    val items = mentions.map { "@$it" }.toTypedArray()
    runCatching {
        AlertDialog.Builder(activity)
            .setTitle("Story Mentions (${items.size})")
            .setItems(items) { _, which ->
                val encoded = Uri.encode(mentions[which])
                try {
                    val deepLink = Intent(Intent.ACTION_VIEW, Uri.parse("instagram://user?username=$encoded"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    activity.startActivity(deepLink)
                } catch (_: Exception) {
                    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://instagram.com/$encoded"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { activity.startActivity(web) }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }
}

private fun dp(ctx: Context, v: Int): Int =
    (v * ctx.resources.displayMetrics.density).toInt()
