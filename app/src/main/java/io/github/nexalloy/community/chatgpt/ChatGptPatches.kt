package io.github.nexalloy.community.chatgpt

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

const val CHATGPT_PACKAGE_NAME = "com.openai.chatgpt"

private const val OP_INVOKE_STATIC = 0x71

private data class ComposableSpec(
    val tag: String,
    val expectedParams: Int,
    val isStatic: Boolean = true,
)

private fun DexKitBridge.resolveComposables(specs: List<ComposableSpec>): List<MethodData> {
    val result = mutableListOf<MethodData>()
    for (spec in specs) {
        val candidates = findMethod {
            matcher {
                returnType = "void"
                usingEqStrings(spec.tag)
            }
        }.filter { !Modifier.isAbstract(it.modifiers) && Modifier.isStatic(it.modifiers) == spec.isStatic }

        val exact = candidates.filter { it.paramCount == spec.expectedParams }
        if (exact.isNotEmpty()) {
            result += exact
        } else {
            // Fallback when ChatGPT adds/removes a composable param across releases:
            // composables always carry a Compose Composer parameter.
            result += candidates.filter { m ->
                m.paramTypeNames.any { it.endsWith(".Composer") || it == "androidx.compose.runtime.Composer" }
            }
        }
    }
    return result.distinctBy { it.descriptor }
}

private val AD_COMPOSABLES = listOf(
    ComposableSpec("AdCard", 13),
    ComposableSpec("AdHeader", 12),
    ComposableSpec("AdDisclosureBadge", 7),
    ComposableSpec("HorizontalAdCardSurface", 7),
    ComposableSpec("AdFollowUpQuestion", 6),
    ComposableSpec("SearchAdsContent", 16),
    ComposableSpec("SearchAdsOverlayContent", 5, isStatic = false),
)

private val UPGRADE_COMPOSABLES = listOf(
    ComposableSpec("SettingsUpgradeBanner", 6),
    ComposableSpec("LibraryUpgradeBanner", 7),
    ComposableSpec("ImageGenInlineUpsellFooter", 7),
    ComposableSpec("CollegePlanPromotion", 11),
    ComposableSpec("DotsUpgradeDialog", 7),
)

private val FOLLOWUP_COMPOSABLES = listOf(
    ComposableSpec("FollowupPromptsContent", 8),
    ComposableSpec("FollowupPromptsContent", 6),
    ComposableSpec("NativeSuggestedFollowups", 5),
    ComposableSpec("ValdiSuggestedFollowups", 5),
)

private val UPGRADE_VALDI_COMPONENTS = setOf(
    "PromoTrialIntroSheet",
    "NoPaymentTrialBottomSheetContent",
    "NoPaymentTrialExpiryBottomSheet",
    "UpsellProgressButton",
    "ReferralInviteBottomSheetHost",
)

private val FOLLOWUP_VALDI_COMPONENTS = setOf(
    "FollowUpFloatingActionButton",
)

// region Fingerprints

internal val chatgptValdiGateFingerprint = findMethodDirect {
    val callers = findMethod {
        matcher { usingEqStrings("PromoTrialIntroSheet") }
    }
    callers.firstNotNullOfOrNull { caller ->
        val code = caller.instructions
        val at = code.indexOfFirst { it.string == "PromoTrialIntroSheet" }
        if (at < 0) return@firstNotNullOfOrNull null
        (at + 1 until minOf(at + 6, code.size)).firstNotNullOfOrNull { idx ->
            val insn = code[idx]
            if (insn.opcode != OP_INVOKE_STATIC) return@firstNotNullOfOrNull null
            insn.methodRef?.takeIf { ref ->
                ref.returnTypeName == "boolean" &&
                    ref.paramCount == 3 &&
                    ref.paramTypeNames[0] == "java.lang.String" &&
                    ref.paramTypeNames[1] == "boolean"
            }
        }
    } ?: error("ChatGPT Valdi isAvailable gate not found via PromoTrialIntroSheet")
}

internal val chatgptAdComposablesFingerprint = findMethodListDirect {
    resolveComposables(AD_COMPOSABLES)
}

internal val chatgptUpgradeComposablesFingerprint = findMethodListDirect {
    resolveComposables(UPGRADE_COMPOSABLES)
}

internal val chatgptUpgradeRowBuilderFingerprint = findMethodDirect {
    val rowClass = findClass {
        matcher {
            usingEqStrings("subscription_upsell")
            addMethod { name = "getKey" }
        }
    }.single().name

    findMethod {
        matcher {
            returnType = rowClass
            paramCount = 0
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}

internal val chatgptFollowUpComposablesFingerprint = findMethodListDirect {
    resolveComposables(FOLLOWUP_COMPOSABLES)
}

// endregion

internal object ChatGptValdiGateRegistry {
    private val hiddenComponents: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
    @Volatile
    private var hooked = false

    fun block(components: Collection<String>, installHook: () -> Unit) {
        hiddenComponents.addAll(components)
        if (!hooked) {
            synchronized(this) {
                if (!hooked) {
                    installHook()
                    hooked = true
                }
            }
        }
    }

    fun isHidden(name: Any?): Boolean = name is String && name in hiddenComponents
}

// region Patches

val HideAds = patch(
    name = "Hide ads",
    description = "Hides sponsored ad cards and search ads in ChatGPT.",
) {
    val composables = ::chatgptAdComposablesFingerprint.dexMethodList
    check(composables.isNotEmpty()) { "No ChatGPT ad composables resolved" }
    composables.forEach { method ->
        method.hookMethod { before { it.result = null } }
    }
}

val HideUpgradePrompts = patch(
    name = "Hide upgrade prompts",
    description = "Hides ChatGPT Plus trial popups, upgrade banners, and the settings upsell row.",
) {
    var landed = 0

    if (layer("chatgpt:upgrade:valdi") {
            ChatGptValdiGateRegistry.block(UPGRADE_VALDI_COMPONENTS) {
                ::chatgptValdiGateFingerprint.method.hookMethod {
                    before { param ->
                        if (ChatGptValdiGateRegistry.isHidden(param.args.getOrNull(0))) {
                            param.result = false
                        }
                    }
                }
            }
        }
    ) landed++

    if (layer("chatgpt:upgrade:composables") {
            val composables = ::chatgptUpgradeComposablesFingerprint.dexMethodList
            check(composables.isNotEmpty()) { "No ChatGPT upgrade composables resolved" }
            composables.forEach { m ->
                m.hookMethod { before { it.result = null } }
            }
        }
    ) landed++

    if (layer("chatgpt:upgrade:settings-row") {
            ::chatgptUpgradeRowBuilderFingerprint.method.hookMethod {
                before { it.result = null }
            }
        }
    ) landed++

    check(landed > 0) { "No ChatGPT Hide upgrade prompts hook resolved" }
}

val HideFollowUps = patch(
    name = "Hide follow-up suggestions",
    description = "Hides suggested follow-up prompts under answers and the floating follow-up button.",
    use = false,
) {
    var landed = 0

    if (layer("chatgpt:followups:valdi") {
            ChatGptValdiGateRegistry.block(FOLLOWUP_VALDI_COMPONENTS) {
                ::chatgptValdiGateFingerprint.method.hookMethod {
                    before { param ->
                        if (ChatGptValdiGateRegistry.isHidden(param.args.getOrNull(0))) {
                            param.result = false
                        }
                    }
                }
            }
        }
    ) landed++

    if (layer("chatgpt:followups:composables") {
            val composables = ::chatgptFollowUpComposablesFingerprint.dexMethodList
            check(composables.isNotEmpty()) { "No ChatGPT follow-up composables resolved" }
            composables.forEach { m ->
                m.hookMethod { before { it.result = null } }
            }
        }
    ) landed++

    check(landed > 0) { "No ChatGPT Hide follow-up suggestions hook resolved" }
}

val ChatGptPatches = arrayOf<Patch>(
    HideAds,
    HideUpgradePrompts,
    HideFollowUps,
)

// endregion
