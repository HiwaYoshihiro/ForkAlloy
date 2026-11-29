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
 * component list is still assembled in one place, its elements are still there, but the caption is
 * now a *provider* object rather than a string, and the class that builds the extra row no longer
 * exists under a findable name.
 *
 * So this swaps the provider instead. The column's own model holds one field of the provider type;
 * replacing it with a literal provider holding "caption\nOct 2, 3:45 PM" renders the timestamp in
 * exactly the same place, with the same typography, because it is the same text either way.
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

    val render = ::captionTextRendererFingerprint.method
    val providerType = render.parameterTypes[1]
    val providerCtor = ::literalTextProviderFingerprint.constructor.apply { isAccessible = true }
    val takenAt = ::mediaTakenAtGetterFingerprint.method.apply { isAccessible = true }

    val ctx = appContext
    val columnClass = column.returnType

    column.hookMethod {
        after { param ->
            runCatching {
                @Suppress("UNCHECKED_CAST")
                val parts = param.result as? List<Any?> ?: return@runCatching
                val media = param.args.getOrNull(mediaIndex) ?: return@runCatching
                val seconds = takenAt.invoke(media) as? Long ?: return@runCatching
                if (seconds <= 0) return@runCatching

                val editable = parts as? MutableList<Any?> ?: parts.toMutableList()
                var replaced = 0
                for (index in editable.indices) {
                    val item = editable[index] ?: continue
                    val field = captionProviderField(item.javaClass, providerType) ?: continue
                    val old = runCatching { render.invoke(null, ctx, field.get(item)) as? CharSequence }
                        .getOrNull() ?: continue
                    if (old.isEmpty()) continue

                    val stamp = TimeFormat.exact(ctx, seconds * 1000)
                    val merged = "${old}\n$stamp"
                    field.set(item, providerCtor.newInstance(merged))
                    replaced++
                }
                if (editable !== parts) param.result = editable

                if (replaced == 0) {
                    Logger.printInfo { "$TAG no caption provider on ${columnClass.name}" }
                }
            }.onFailure { Logger.printException({ "$TAG couldn't add the time" }, it) }
        }
    }
}
