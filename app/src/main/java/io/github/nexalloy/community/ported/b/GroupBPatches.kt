package io.github.nexalloy.community.ported.b

import io.github.nexalloy.community.ported.hideViews
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

private val githubAnalyticsSwitchReaders = findMethodListDirect {
    listOf("key_analytics_enabled", "key_crash_logging_enabled").flatMap { key ->
        findMethod {
            matcher {
                usingEqStrings(key)
                returnType = "boolean"
                paramTypes("android.content.Context")
            }
        }.filter { !Modifier.isAbstract(it.modifiers) }
    }.distinctBy { it.descriptor }
}

private fun disableGithubAnalytics() = patch(
    name = "Disable analytics",
    description = "Turns off GitHub's analytics and crash logging preference readers.",
    use = false,
) {
    val readers = ::githubAnalyticsSwitchReaders.dexMethodList
    check(readers.isNotEmpty()) { "GitHub analytics preference readers were not found" }
    readers.forEach { method ->
        method.hookMethod { before { it.result = false } }
    }
}

private val driveGeminiBooleanReaders = findMethodListDirect {
    val settings = getClassData("com.google.apps.drive.dataservice.GenAiSettings")
        ?: return@findMethodListDirect emptyList()
    // The protobuf info string contains modified UTF-8 NULs that DexKit cannot decode.
    // Only accept the inspected schema (presence bits k, enum b and eight booleans c..j).
    val instanceFields = settings.fields.filterNot { Modifier.isStatic(it.modifiers) }
    val schema = instanceFields.associate { it.name to it.typeName }
    if (schema != (('c'..'j').associate { it.toString() to "boolean" } + mapOf("b" to "int", "k" to "int"))) {
        return@findMethodListDirect emptyList()
    }
    val fields = instanceFields.filter { it.name in setOf("c", "f", "g") }
    fields.flatMap { field ->
        findMethod {
            matcher {
                addUsingField(field.descriptor)
                returnType = "boolean"
            }
        }.filter { !Modifier.isAbstract(it.modifiers) }
    }.distinctBy { it.descriptor }
}

private fun hideDriveGemini() = patch(
    name = "Hide Gemini",
    description = "Disables the three Drive GenAiSettings switches used by Gemini entry points and summaries.",
    use = false,
) {
    val readers = ::driveGeminiBooleanReaders.dexMethodList
    check(readers.isNotEmpty()) { "Drive GenAiSettings boolean readers were not found" }
    readers.forEach { method -> method.hookMethod { before { it.result = false } } }
    hideViews(
        "com.google.android.apps.docs",
        setOf("gen_ai_abuse_toolbar", "gen_ai_feedback_scroll", "gen_ai_feedback_toolbar", "gen_ai_feedback_toolbar_layout"),
    )
}

private data class ViewRule(
    val name: String,
    val description: String,
    val resourceIds: Set<String>,
)

private fun hideCatalogViews(packageName: String, rule: ViewRule) = patch(
    name = rule.name,
    description = rule.description,
    use = false,
) {
    hideViews(packageName, rule.resourceIds)
}

private val catalogViewRules = mapOf(
    "com.github.android" to listOf(
        ViewRule(
            "Hide Copilot button",
            "Hides the Copilot entry points found in this GitHub APK.",
            setOf(
                "comment_option_copilot_review_feedback",
                "compose_copilot_boa",
                "fix_with_copilot_thread_button",
                "menu_copilot_code_review_feedback_type",
            ),
        ),
    ),
    "com.google.android.apps.docs" to listOf(
        ViewRule(
            "Hide Google One banners",
            "Hides Drive's verified storage banner and get-more-storage entry point.",
            setOf("bolt_mini_storage_get_more_storage", "storage_banner", "storage_banner_container"),
        ),
        ViewRule(
            "Hide promos",
            "Hides Drive's verified storage and upsell cards.",
            setOf(
                "mini_storage_upsell_card",
                "post_celebration_upsell_card",
                "upsell_card",
                "upsell_card_container",
                "upsell_container",
                "upsell_container_arm2",
                "upsell_container_bottom",
            ),
        ),
        ViewRule(
            "Hide scan button",
            "Hides Drive's scanner floating action buttons.",
            setOf("extended_scanner_fab", "scanner_fab"),
        ),
    ),
    "com.google.android.apps.translate" to listOf(
        ViewRule(
            "Hide AI",
            "Hides Translate's verified Gemini and Practice entry points.",
            setOf(
                "gemini_text",
                "button_speak_easy",
                "practice_button",
                "practice_button_container",
                "practice_button_label",
                "practice_overlay_compose_view",
                "practice_tag_container",
                "smart_assist_promo_compose_view",
                "speakEasyWebview",
            ),
        ),
        ViewRule(
            "Remove sign-in prompts",
            "Hides Translate's sign-in entry points and prompt containers.",
            setOf("btn_signin", "express_sign_in_modal", "panel_signin", "sign_in", "sign_in_button"),
        ),
    ),
    "com.google.android.apps.maps" to listOf(
        ViewRule(
            "Remove sign-in prompts",
            "Hides Maps sign-in promo controls found in this installed APK.",
            setOf("fullscreen_login_promo_layout_scroll_view", "destination_input_sign_in_button", "sign_in"),
        ),
    ),
    "com.intsig.camscanner" to listOf(
        ViewRule(
            "Remove ads",
            "Hides CamScanner's verified ad container views.",
            setOf("ad_container", "ad_container_launch", "fl_ad_banner_container", "rv_ad_container"),
        ),
    ),
)

internal fun groupBPatches(packageName: String): Array<Patch> {
    val patches = buildList {
        if (packageName == "com.github.android") add(disableGithubAnalytics())
        if (packageName == "com.google.android.apps.docs") add(hideDriveGemini())
        catalogViewRules[packageName]?.forEach { add(hideCatalogViews(packageName, it)) }
    }
    return patches.toTypedArray()
}
