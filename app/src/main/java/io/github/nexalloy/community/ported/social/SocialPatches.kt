package io.github.nexalloy.community.ported.social

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

internal fun socialPatches(packageName: String): Array<Patch> = when (packageName) {
    "com.deepseek.chat" -> arrayOf(disableTracking, disableUpdatePrompts)
    "ai.x.grok" -> arrayOf(limitGrokAnalytics, limitHightouch)
    "com.discord" -> arrayOf(externalLinks)
    else -> emptyArray()
}

// Adapted from hxreborn/morphe-patches DeepSeek tracking and update signatures.
// Resolve Unit inside the target loader because R8 renames the bundled Kotlin runtime.
private val unitMarker = findMethodListDirect {
    findMethod {
        matcher {
            name = "toString"
            returnType = "java.lang.String"
            paramCount = 0
            usingEqStrings("kotlin.Unit")
        }
    }
}

private val automaticCheck = findMethodListDirect {
    val owner = findMethod {
        matcher {
            usingEqStrings("check_update")
            returnType = "java.lang.Object"
        }
    }.singleOrNull()?.declaredClassName ?: return@findMethodListDirect emptyList()
    findMethod {
        matcher {
            declaredClass = owner
            paramCount = 3
            returnType = "java.lang.Object"
        }
    }.filter { it.paramTypeNames.take(2) == listOf("java.lang.String", "long") &&
        Modifier.isPublic(it.modifiers) && Modifier.isFinal(it.modifiers) }
}

private val monitorInit = findMethodListDirect {
    val owner = findMethod {
        matcher {
            usingEqStrings("675113")
            returnType = "com.apm.insight.MonitorCrash"
        }
    }.singleOrNull()?.declaredClassName ?: return@findMethodListDirect emptyList()
    findMethod {
        matcher {
            declaredClass = owner
            returnType = "java.lang.Object"
            usingStrings("call to 'resume' before 'invoke' with coroutine")
        }
    }
}

private val sendEvents = findMethodListDirect {
    findMethod {
        matcher {
            returnType = "java.lang.Object"
            paramCount = 2
            usingStrings(" events=")
        }
    }.filter { it.paramTypeNames.first() == "java.util.List" }
}

private fun appUnit(type: Class<*>): Any {
    val field = type.declaredFields.single { Modifier.isStatic(it.modifiers) && it.type == type }
    field.isAccessible = true
    return checkNotNull(field.get(null)).also { check(it.toString() == "kotlin.Unit") }
}

private val disableTracking = patch(
    name = "Disable tracking",
    description = "Skip DeepSeek's analytics initialization and telemetry batch uploads.",
    use = false,
) {
    val unit = appUnit(classLoader.loadClass(::unitMarker.dexMethodList.single().className))
    val targets = listOf(::monitorInit.dexMethodList.single(), ::sendEvents.dexMethodList.single())
    targets.forEach { target -> target.hookMethod { before { it.result = unit } } }
}

private val disableUpdatePrompts = patch(
    name = "Disable update prompts",
    description = "Skip DeepSeek's automatic update check while keeping manual checks available.",
    use = false,
) {
    val unit = appUnit(classLoader.loadClass(::unitMarker.dexMethodList.single().className))
    ::automaticCheck.dexMethodList.single().hookMethod { before { it.result = unit } }
}

private val externalLinks = patch(
    name = "Open links externally",
    description = "Open web links sent to Android Custom Tabs in a full browser window.",
    use = false,
) {
    Activity::class.java.getDeclaredMethod(
        "startActivityForResult", Intent::class.java, Int::class.javaPrimitiveType, Bundle::class.java,
    ).hookMethod {
        before { param ->
            val activity = param.thisObject as? Activity ?: return@before
            val intent = param.args.firstOrNull() as? Intent ?: return@before
            if (activity.packageName != "com.discord" || intent.action != Intent.ACTION_VIEW ||
                intent.scheme !in setOf("http", "https") || intent.component != null ||
                !intent.hasExtra("android.support.customtabs.extra.SESSION")) return@before
            param.args[0] = Intent(intent).apply {
                removeExtra("android.support.customtabs.extra.SESSION")
                removeExtra("android.support.customtabs.extra.SESSION_ID")
            }
        }
    }
}

// XXLC/grok-morphe-patches telemetry signatures, resolved without pinned R8 names.
private val grokEvents = findMethodListDirect {
    findMethod {
        matcher {
            returnType = "void"
            paramTypes("java.lang.Double", "java.lang.String", "java.util.Map")
            usingStrings("GrokAnalyticsImpl", "trackEvent: ")
        }
    }
}

private val hightouchQueue = findMethodListDirect {
    findMethod {
        matcher {
            returnType = "void"
            paramCount = 1
            usingStrings("opt-out", "Created payload %s.", "Running payload %s.")
        }
    }
}

private val limitGrokAnalytics = patch(
    name = "Limit Grok analytics",
    description = "Suppress event logging through Grok's internal analytics tracker.",
    use = false,
) {
    ::grokEvents.dexMethodList.single().hookMethod { before { it.result = null } }
}

private val limitHightouch = patch(
    name = "Limit Hightouch analytics",
    description = "Skip enqueueing Hightouch analytics payloads.",
    use = false,
) {
    ::hightouchQueue.dexMethodList.single().hookMethod { before { it.result = null } }
}
