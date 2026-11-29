package io.github.nexalloy.revanced.instagram.time

import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.instagram.download.MediaDownloadCore

private const val TAG = "[Reel time]"

/**
 * Adds "posted at" under a reel's caption.
 *
 * The old version appended a component to the caption column. 457 restructured that column: the
 * component list is still assembled in one place, but the caption is no longer a plain String that
 * a row could sit next to - it is a provider object that renders itself, and the class that used to
 * build the extra row is gone.
 *
 * So this swaps the provider instead. The column's own model holds exactly one field of the provider
 * type; replacing it with a literal provider holding "Oct 2, 3:45 PM · caption" renders the timestamp
 * in the same place with the same typography, because it is the same text either way - and it needs
 * no viewer config, no listener and no extra view node.
 */
val ShowReelTime = patch(
    name = "Show a reel's exact time",
    description = "Adds the date and time a reel was posted under the author's name, like " +
        "Oct 2, 3:45 PM.",
) {
    dependsOn(MediaDownloadCore)
    val column = ::reelCaptionColumnFingerprint.method
    val mediaIndex = column.parameterTypes.indexOfFirst { it.name == "com.instagram.feed.media.Media" }
    check(mediaIndex >= 0) { "reel caption column no longer takes the Media" }

    val literalCtor = ::literalTextProviderFingerprint.constructor.apply { isAccessible = true }
    val providerType = literalCtor.declaringClass.superclass
        ?: error("the literal provider has no interface")
    val render = renderMethod(providerType) ?: error("the caption provider cannot render itself")
    val takenAt = ::mediaTakenAtGetterFingerprint.method.apply { isAccessible = true }

    val ctx = appContext
    val resources = ctx.resources
    // The provider lives on each component in the returned list, not on the list type itself.
    val providerFields = HashMap<Class<*>, List<java.lang.reflect.Field>>()
    fun fieldsOf(item: Any) = providerFields.getOrPut(item.javaClass) { scanProviderFields(item.javaClass, providerType) }

    // logcat is unusable on this device, so the patch leaves a trail in its own file.
    val trail = java.io.File(ctx.filesDir, "forkalloy-reeltime.txt")
    fun mark(text: String) = runCatching {
        trail.appendText(text + "\n")
    }

    mark("installed; column=${column.declaringClass.name}.${column.name} provider=${providerType.name} render=${render.name}")

    column.hookMethod {
        after { param ->
            runCatching {
                mark("hit parts=${(param.result as? List<*>)?.size}")
                @Suppress("UNCHECKED_CAST")
                val parts = param.result as? List<Any?> ?: return@runCatching
                val media = param.args.getOrNull(mediaIndex) ?: return@runCatching
                val seconds = takenAt.invoke(media) as? Long ?: return@runCatching
                if (seconds <= 0) return@runCatching

                val stamp = TimeFormat.exact(ctx, seconds * 1000)
                var replaced = 0
                for (item in parts) {
                    if (item == null) continue
                    for (field in fieldsOf(item)) {
                        if (!field.declaringClass.isInstance(item)) continue
                        val old = runCatching { render.invoke(field.get(item), resources) as? CharSequence }
                            .getOrNull() ?: continue
                        if (old.isEmpty()) continue
                        // The caption row is a single truncated line, so anything appended after
                        // the caption would be the first thing the ellipsis eats. Leading with the
                        // stamp is what keeps it readable, and it matches how the feed row does it.
                        field.set(item, literalCtor.newInstance("$stamp \u00b7 $old"))
                        replaced++
                        break
                    }
                }
                mark("replaced=$replaced fields=${if (parts.isNotEmpty()) fieldsOf(parts.first { it != null }!!).size else 0}")
                if (replaced == 0) {
                    Logger.printInfo { "$TAG no caption provider among ${parts.size} parts" }
                }
            }.onFailure { Logger.printException({ "$TAG couldn't add the time" }, it) }
        }
    }
}

/**
 * Every field of the provider type reachable from one component, so the hook does not depend on
 * which class in the hierarchy happens to hold the caption after a rebuild.
 */
private fun scanProviderFields(start: Class<*>, providerType: Class<*>): List<java.lang.reflect.Field> {
    val out = ArrayList<java.lang.reflect.Field>()
    fun scan(type: Class<*>?, depth: Int) {
        if (type == null || type == Any::class.java || depth > 2) return
        for (field in type.declaredFields) {
            if (java.lang.reflect.Modifier.isStatic(field.modifiers)) continue
            if (field.type.isAssignableFrom(providerType) || providerType.isAssignableFrom(field.type)) {
                field.isAccessible = true
                out.add(field)
            } else if (depth < 2 && field.type.name.startsWith("X.")) {
                scan(field.type, depth + 1)
            }
        }
    }
    scan(start, 0)
    return out
}
