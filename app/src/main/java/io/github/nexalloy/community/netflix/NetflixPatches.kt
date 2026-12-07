package io.github.nexalloy.community.netflix

import android.app.Activity
import android.content.pm.ActivityInfo
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.UsingType
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier
import java.util.WeakHashMap

const val NETFLIX_PACKAGE_NAME = "com.netflix.mediaclient"

private const val OP_INVOKE_VIRTUAL = 0x6e
private const val OP_INVOKE_INTERFACE = 0x72

private fun DexKitBridge.findNetflixProfileBoolGetters(
    legacyMethodName: String,
    jsonKey: String,
): List<MethodData> {
    val byName = findMethod {
        matcher {
            name = legacyMethodName
            returnType = "boolean"
            paramCount = 0
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
    if (byName.isNotEmpty()) return byName

    val serializers = findMethod {
        matcher {
            usingEqStrings("disableVideoMerchAutoPlay", "autoPlayOn")
            addInvoke {
                declaredClass = "org.json.JSONObject"
                name = "put"
            }
        }
    }
    val refs = serializers.flatMap { m ->
        val code = m.instructions
        code.indices.mapNotNull { idx ->
            if (code[idx].string != jsonKey) return@mapNotNull null
            (idx - 1 downTo maxOf(0, idx - 3)).firstNotNullOfOrNull { prev ->
                val insn = code[prev]
                if (insn.opcode != OP_INVOKE_VIRTUAL && insn.opcode != OP_INVOKE_INTERFACE) {
                    return@firstNotNullOfOrNull null
                }
                insn.methodRef?.takeIf { ref ->
                    ref.returnTypeName == "boolean" && ref.paramCount == 0
                }
            }
        }
    }.distinctBy { it.descriptor }

    val concrete = mutableListOf<MethodData>()
    for (ref in refs) {
        if (!Modifier.isAbstract(ref.modifiers)) {
            concrete += ref
        }
        val owner = ref.declaredClassName
        val subImpls = findMethod {
            matcher {
                name = ref.name
                returnType = "boolean"
                paramCount = 0
                declaredClass { superClass = owner }
            }
        }.filter { !Modifier.isAbstract(it.modifiers) }
        concrete += subImpls
    }
    return concrete.distinctBy { it.descriptor }
}

internal val netflixDisablePreviewAutoplayFingerprint = findMethodListDirect {
    findNetflixProfileBoolGetters("disableVideoMerchAutoPlay", "disableVideoMerchAutoPlay")
}

internal val netflixIsAutoPlayEnabledFingerprint = findMethodListDirect {
    findNetflixProfileBoolGetters("isAutoPlayEnabled", "autoPlayOn")
}

internal val netflixShouldDisablePipFieldFingerprint = findFieldDirect {
    findField {
        matcher {
            name = "shouldDisablePip"
            type = "boolean"
        }
    }.single()
}

internal val netflixShouldDisablePipCtorsFingerprint = findMethodListDirect {
    val field = netflixShouldDisablePipFieldFingerprint()
    field.declaredClass.methods.filter { it.name == "<init>" }
}

internal val netflixGetShouldDisablePipFingerprint = findMethodListDirect {
    findMethod {
        matcher {
            name = "getShouldDisablePip"
            returnType = "boolean"
            paramCount = 0
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

internal val netflixScreenBrightnessFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "void"
            paramTypes("android.content.Context", "float")
            addUsingField(
                FieldMatcher().declaredClass("android.view.WindowManager\$LayoutParams").name("screenBrightness"),
                UsingType.Write,
            )
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}

val DisableAutoplay = patch(
    name = "Disable autoplay",
    description = "Stops browse preview trailers and next-episode auto-advance without changing account settings.",
) {
    val previewGetters = ::netflixDisablePreviewAutoplayFingerprint.dexMethodList
    val nextEpisodeGetters = ::netflixIsAutoPlayEnabledFingerprint.dexMethodList
    check(previewGetters.isNotEmpty() || nextEpisodeGetters.isNotEmpty()) {
        "No Netflix autoplay getters found"
    }
    previewGetters.forEach { m ->
        m.hookMethod { before { it.result = true } }
    }
    nextEpisodeGetters.forEach { m ->
        m.hookMethod { before { it.result = false } }
    }
}

val EnablePictureInPicture = patch(
    name = "Enable Picture-in-Picture",
    description = "Forces DeviceConfigData.shouldDisablePip off so Picture-in-Picture stays available.",
) {
    var landed = 0

    if (layer("netflix:pip:field") {
            val pipField = ::netflixShouldDisablePipFieldFingerprint.field.apply { isAccessible = true }
            val ctors = ::netflixShouldDisablePipCtorsFingerprint.dexMethodList
            check(ctors.isNotEmpty()) { "No constructors found for shouldDisablePip owner" }
            ctors.forEach { ctor ->
                ctor.hookMethod {
                    after { param ->
                        val target = param.thisObject ?: return@after
                        pipField.setBoolean(target, false)
                    }
                }
            }
        }
    ) landed++

    if (layer("netflix:pip:getter") {
            val getters = ::netflixGetShouldDisablePipFingerprint.dexMethodList
            check(getters.isNotEmpty()) { "No getShouldDisablePip getter on this build" }
            getters.forEach { getter ->
                getter.hookMethod { before { it.result = false } }
            }
        }
    ) landed++

    check(landed > 0) { "No Netflix Picture-in-Picture hook resolved" }
}

val RespectRotationLock = patch(
    name = "Respect rotation lock",
    description = "Swaps sensor orientation requests for user orientations so playback obeys system rotation lock.",
) {
    Activity::class.java.getDeclaredMethod("setRequestedOrientation", Int::class.javaPrimitiveType).hookMethod {
        before { param ->
            val activity = param.thisObject as? Activity ?: return@before
            val requested = param.args[0] as? Int ?: return@before
            NetflixRotationLock.record(activity, requested)
            param.args[0] = NetflixRotationLock.userOrientation(requested)
        }
    }
    Activity::class.java.getDeclaredMethod("getRequestedOrientation").hookMethod {
        after { param ->
            val activity = param.thisObject as? Activity ?: return@after
            val actual = param.result as? Int ?: return@after
            param.result = NetflixRotationLock.reportedOrientation(activity, actual)
        }
    }
}

val KeepScreenBrightness = patch(
    name = "Keep screen brightness",
    description = "Prevents Netflix playback from overriding your device's screen brightness.",
    use = false,
) {
    ::netflixScreenBrightnessFingerprint.method.hookMethod {
        before { it.result = null }
    }
}

internal object NetflixRotationLock {
    private val requestedByActivity = WeakHashMap<Activity, Int>()

    fun record(activity: Activity, orientation: Int) {
        synchronized(requestedByActivity) {
            requestedByActivity[activity] = orientation
        }
    }

    fun reportedOrientation(activity: Activity, actual: Int): Int {
        val requested = synchronized(requestedByActivity) { requestedByActivity[activity] }
        return if (requested != null && userOrientation(requested) == actual) requested else actual
    }

    fun userOrientation(orientation: Int): Int = when (orientation) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        ActivityInfo.SCREEN_ORIENTATION_SENSOR -> ActivityInfo.SCREEN_ORIENTATION_USER
        ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        else -> orientation
    }
}

val NetflixPatches = arrayOf<Patch>(
    DisableAutoplay,
    EnablePictureInPicture,
    RespectRotationLock,
    KeepScreenBrightness,
)
