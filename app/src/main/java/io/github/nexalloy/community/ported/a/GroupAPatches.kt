package io.github.nexalloy.community.ported.a

import android.app.Activity
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

internal fun groupAPatches(packageName: String): Array<Patch> = when (packageName) {
    "com.anthropic.claude" -> arrayOf(allowScreenshots(packageName), blockClaudeSentry())
    "cn.wps.moffice_eng" -> arrayOf(
        hideWpsCard("Hide promotions", "UserPromotionData", "a"),
        hideWpsCard("Hide VIP card", "UserVipFeatureData", "b"),
    )
    else -> emptyArray()
}

// WaggBR/Wagg13Patch_Morphe ClaudeBlockSentryTelemetryPatch.
// The obfuscated initializer writes its real ingest DSN after constructing SentryOptions.
// Clearing every DSN literal before that call leaves the SDK inert without depending on R8 names.
private val claudeSentryDsnWriters = findMethodListDirect {
    findMethod {
        matcher {
            usingStrings(".sentry.io/")
            addInvoke { name = "setDsn" }
        }
    }.filter { method ->
        !Modifier.isAbstract(method.modifiers) && method.paramTypeNames == listOf("io.sentry.SentryOptions") &&
            method.instructions.any { instruction ->
                instruction.string?.let { it.startsWith("https://") && "@" in it && ".sentry.io/" in it } == true
            }
    }
}

private fun blockClaudeSentry() = patch(
    name = "Block Sentry telemetry",
    description = "Clears Claude's embedded Sentry ingest DSN before the SDK is configured.",
    use = false,
) {
    val writers = ::claudeSentryDsnWriters.dexMethodList
    check(writers.isNotEmpty()) { "Claude Sentry configuration changed" }
    writers.forEach { writer ->
        writer.hookMethod {
            after { param ->
                val options = param.args.firstOrNull() ?: return@after
                val setDsn = options.javaClass.methods.firstOrNull {
                    it.name == "setDsn" && it.parameterTypes.contentEquals(arrayOf(String::class.java))
                }
                setDsn?.invoke(options, "")
            }
        }
    }
}

private fun allowScreenshots(packageName: String) = patch(
    name = "Allow screenshots",
    description = "Clears FLAG_SECURE from Claude activities after they resume.",
    use = false,
) {
    Activity::class.java.getDeclaredMethod("onPostResume").hookMethod {
        after { param ->
            val activity = param.thisObject as? Activity ?: return@after
            if (activity.packageName == packageName && !activity.isFinishing && !activity.isDestroyed) {
                activity.window?.clearFlags(FLAG_SECURE)
            }
        }
    }
}

// GinDoki19/GinArena-patch, WpsPromoClutterPatch — visibility predicates on the Me page.
private fun hideWpsCard(label: String, owner: String, method: String) =
    patch(label, "Hide the corresponding card on the WPS Me page.", use = false) {
        val predicate = classLoader.loadClass("cn.wps.moffice.main.local.home.me.feature.$owner")
            .getDeclaredMethod(method)
        check(predicate.returnType == Boolean::class.javaPrimitiveType)
        predicate.hookMethod { before { it.result = false } }
    }
