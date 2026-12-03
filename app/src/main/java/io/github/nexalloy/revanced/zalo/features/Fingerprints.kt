package io.github.nexalloy.revanced.zalo.features

import io.github.nexalloy.morphe.findMethodDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

/**
 * Zalo reads every server-side feature switch through one of two shapes of static config getter:
 *
 *   `int get(String key)`               — used where the caller has no default to fall back on
 *   `int get(String key, int fallback)` — used where the caller passes its own default
 *
 * Both are keyed by string, and those keys are stable across Zalo releases because the server
 * contract depends on them. That makes the key the reliable anchor and the getter method the thing
 * worth resolving once — the same reasoning `remoteConfigIntGetterFingerprint` in the ads package
 * already uses.
 *
 * Resolving through an *invoke site* rather than by the method's own shape matters: the getters are
 * obfuscated (`Lbth;->W`, `Lxfl;->f`) and there are many of them, so matching "any static
 * String->int method" would be ambiguous. Asking which one a given key is read through is not.
 */
private fun MethodData.isKeyedIntGetter(parameterCount: Int): Boolean =
    isMethod && Modifier.isStatic(modifiers) &&
        paramTypeNames.size == parameterCount &&
        paramTypeNames[0] == "java.lang.String" &&
        (parameterCount == 1 || paramTypeNames[1] == "int") &&
        returnTypeName == "int"

private fun DexKitBridge.getterReachedFrom(key: String, parameterCount: Int): MethodData =
    findMethod { matcher { usingEqStrings(key) } }
        .flatMap { site -> site.invokes }
        .filter { it.isKeyedIntGetter(parameterCount) }
        .distinctBy { it.descriptor }
        .singleOrNull()
        ?: error("no static String->int config getter is reached from \"$key\"")

private const val BUBBLE_CHAT_HIDE_KEY = "features@bubble_chat@hide_entry_point"
private const val ZCLOUD_BASIC_ENABLE_KEY = "zalo_cloud@zcloud_basic@enable"

/** `Lbth;->W(Ljava/lang/String;)I` on Zalo 26.11.02. */
val zaloSingleArgIntConfigGetterFingerprint = findMethodDirect {
    getterReachedFrom(BUBBLE_CHAT_HIDE_KEY, parameterCount = 1)
}

/** `Lxfl;->f(Ljava/lang/String;I)I` on Zalo 26.11.02. */
val zaloDefaultedIntConfigGetterFingerprint = findMethodDirect {
    getterReachedFrom(ZCLOUD_BASIC_ENABLE_KEY, parameterCount = 2)
}

/** Feature keys the patches below rewrite. Kept together so a key change is one edit. */
internal object ZaloFeatureKeys {
    const val HIDE_BUBBLE_CHAT_ENTRY = BUBBLE_CHAT_HIDE_KEY
    const val ZCLOUD_BASIC_ENABLE = ZCLOUD_BASIC_ENABLE_KEY
    const val ZCLOUD_EXCLUDE_BACKUP_MEDIA = "zalo_cloud@zcloud_basic@enable_exclude_backup_media"
}
