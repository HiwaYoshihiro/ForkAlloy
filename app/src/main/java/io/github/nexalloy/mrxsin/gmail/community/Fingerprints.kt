package io.github.nexalloy.mrxsin.gmail.community

import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.ResourceType
import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.getResourceId
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.result.ClassData
import java.lang.reflect.Modifier

private const val GMAIL_ELIGIBILITY_PREFIX = "userTypeForFeedback;"
private const val GMAIL_ELIGIBILITY_ANCHOR = "helpMeWriteEligibility"

private val GMAIL_NON_AI_ELIGIBILITY_FIELDS = setOf(
    "adHocSchedulingV2Eligibility",
    "addToCalendarEligibility",
    "schedulingIntentDetectionEligibility",
)

private val GMAIL_FALLBACK_AI_FIELDS = listOf(
    "userTypeForFeedback",
    "aiInboxLifecycleState",
    "aiSearchOverviewLifecycleState",
    "adHocSchedulingV2Eligibility",
    "addToCalendarEligibility",
    "aiInboxEligibility",
    "aiSearchOverviewEligibility",
    "contextualSmartReplyEligibility",
    "helpMeWriteEligibility",
    "proofreadEligibility",
    "schedulingIntentDetectionEligibility",
    "sidekickEligibility",
    "sobiDelegateToGeminiEligibility",
    "summarizationEligibility",
    "voiceHmwEligibility",
    "voiceLiveEligibility",
)

internal fun gmailAiFeatureIndices(
    infoClass: Class<*>,
    paramTypes: Array<Class<*>>,
    eligibilityType: Class<*>,
): IntArray {
    val liveFieldNames = runCatching {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
        val blank = allocate.invoke(unsafe, infoClass) ?: return@runCatching null
        val dumped = blank.toString()
        val body = dumped.substringAfter('[', "").substringBeforeLast(']', "")
        body.split(", ").map { it.substringBefore('=') }.takeIf { it.size == paramTypes.size && "helpMeWriteEligibility" in it }
    }.getOrNull()

    val names = liveFieldNames ?: GMAIL_FALLBACK_AI_FIELDS.takeIf { it.size == paramTypes.size }
    if (names != null) {
        return names.indices.filter { idx ->
            paramTypes[idx] == eligibilityType && names[idx] !in GMAIL_NON_AI_ELIGIBILITY_FIELDS
        }.toIntArray()
    }
    return paramTypes.indices.filter { paramTypes[it] == eligibilityType }.toIntArray()
}

private const val SIDEKICK_CHECKER_LOG =
    "com/google/android/apps/gmail/features/sidekick/impl/SidekickEligibilityCheckerImpl"
private const val SEARCH_ENTRY_POINTS_STR =
    "Action view for open_search_sidekick_entry_point should not be null"
private const val CONVERSATION_FRAGMENT_LOG =
    "com/android/mail/ui/AbstractConversationViewFragment"
private const val ACTION_BAR_CONTROLLER_LOG =
    "com/android/mail/ui/ActionBarController"
private const val MEET_GEMINI_BUTTON_STR = "sidekick_entry_button_clicked"
private const val ACCOUNT_CLASS =
    "com.google.android.apps.gmail.libraries.accounts.android.GmailAndroidAccount"
private const val LISTENABLE_FUTURE_CLASS =
    "com.google.common.util.concurrent.ListenableFuture"
private const val DISMISSIBLE_STORAGE_BANNER_CLASS =
    "com.google.android.apps.gmail.libraries.storagealerts.impl.StorageAlertsDismissibleBannerImpl"
private const val GEMNOVA_UPSELL_LOG =
    "com/google/android/apps/gmail/featurelibraries/gemnovaupsell/impl/GemnovaUpsellImpl"
private const val WORKSPACE_OFFERS_STR = "Failed to get recommendation manager"
private const val SETTINGS_CLASS = "com.android.mail.providers.Settings"
private const val SETTINGS_BASE_CLASS = "com.google.android.apps.gmail.libraries.settings.Settings"
private val CONVERSATION_WEB_VIEW_CLIENT_LOGS = listOf(
    "com/google/android/apps/gmail/libraries/conversationview/webview/AbstractConversationWebViewClient",
    "com/android/mail/browse/cv/AbstractConversationWebViewClient",
)

private const val OP_IGET_OBJECT = 0x54
private const val OP_IGET_BOOLEAN = 0x55
private const val OP_IPUT = 0x59
private const val OP_INVOKE_VIRTUAL = 0x6e
private const val OP_INVOKE_DIRECT = 0x70
private const val OP_INVOKE_STATIC = 0x71

private fun DexKitBridge.singleClassLogging(tag: String): ClassData =
    findMethod {
        matcher {
            name = "<clinit>"
            usingEqStrings(tag)
        }
    }.mapNotNull { it.declaredClass }.distinctBy { it.name }.single()

// region Hide AI

private fun DexKitBridge.gmailEligibilityInfo(): Pair<ClassData, List<String>> {
    val match = findMethod {
        matcher {
            name = "toString"
            returnType = "java.lang.String"
            paramCount = 0
            usingStrings(listOf(GMAIL_ELIGIBILITY_PREFIX), StringMatchType.StartsWith)
        }
    }.singleOrNull() ?: findMethod {
        matcher { usingStrings(listOf(GMAIL_ELIGIBILITY_PREFIX), StringMatchType.StartsWith) }
    }.first()
    val fields = match.usingStrings
        .first { it.startsWith(GMAIL_ELIGIBILITY_PREFIX) }
        .split(';')
    val infoClass = match.declaredClass ?: error("GenAI eligibility info class not found")
    return infoClass to fields
}

internal val gmailGenAiEligibilityCtorFingerprint = findMethodDirect {
    val (infoClass, fieldNames) = gmailEligibilityInfo()
    infoClass.methods.single { it.name == "<init>" && it.paramCount == fieldNames.size }
}

internal val gmailGenAiIneligibleFieldFingerprint = findFieldDirect {
    val ctor = gmailGenAiEligibilityCtorFingerprint()
    val (_, fieldNames) = gmailEligibilityInfo()
    val anchorIdx = fieldNames.indexOf(GMAIL_ELIGIBILITY_ANCHOR)
    check(anchorIdx >= 0) { "Missing $GMAIL_ELIGIBILITY_ANCHOR in $fieldNames" }
    val eligibilityType = ctor.paramTypeNames[anchorIdx]
    val eligibilityClass = getClassData(eligibilityType)
        ?: error("GenAI eligibility class $eligibilityType not found")
    eligibilityClass.fields.single { Modifier.isStatic(it.modifiers) && it.typeName == eligibilityType }
}

internal val gmailSidekickFutureFingerprint = findMethodDirect {
    val checker = singleClassLogging(SIDEKICK_CHECKER_LOG)
    checker.methods.single {
        Modifier.isPrivate(it.modifiers) &&
            it.returnTypeName == LISTENABLE_FUTURE_CLASS &&
            it.paramTypeNames == listOf(ACCOUNT_CLASS)
    }
}

internal val gmailSidekickIsGoogleAccountFingerprint = findMethodDirect {
    val futureMethod = gmailSidekickFutureFingerprint()
    futureMethod.instructions.firstNotNullOfOrNull { insn ->
        if (insn.opcode != OP_INVOKE_STATIC) return@firstNotNullOfOrNull null
        insn.methodRef?.takeIf { ref ->
            ref.returnTypeName == "boolean" &&
                ref.paramTypeNames == listOf(ACCOUNT_CLASS, "boolean")
        }
    } ?: error("Sidekick isGoogleAccount call not found")
}

internal val gmailSearchBarGeminiTestFingerprint = findMethodDirect {
    val entryMethods = findMethod {
        matcher { usingEqStrings(SEARCH_ENTRY_POINTS_STR) }
    }
    check(entryMethods.isNotEmpty()) { "Search bar entry points not found" }

    val stateClassNames = entryMethods.flatMap { m ->
        m.instructions.mapNotNull { insn ->
            if (insn.opcode == OP_IGET_BOOLEAN) insn.fieldRef?.declaredClassName else null
        }
    }.distinct().filter { className ->
        getClassData(className)?.methods?.any { m ->
            m.name == "<init>" && m.paramTypeNames == listOf("boolean", "boolean", "boolean", "boolean")
        } == true
    }
    val stateClassName = stateClassNames.single()
    val stateCtor = getClassData(stateClassName)!!.methods.single {
        it.name == "<init>" && it.paramTypeNames == listOf("boolean", "boolean", "boolean", "boolean")
    }

    val callers = findMethod {
        matcher { addInvoke(stateCtor.descriptor) }
    }
    callers.flatMap { caller ->
        caller.instructions.mapNotNull { insn ->
            if (insn.opcode != OP_INVOKE_VIRTUAL) return@mapNotNull null
            insn.methodRef?.takeIf { ref ->
                ref.returnTypeName == "boolean" &&
                    ref.paramCount == 2 &&
                    ref.paramTypeNames[1] == "boolean"
            }
        }
    }.distinctBy { it.descriptor }.single()
}

internal val gmailConversationToolbarGeminiTestFingerprint = findMethodDirect {
    val fragment = singleClassLogging(CONVERSATION_FRAGMENT_LOG)
    fragment.methods.single {
        !Modifier.isStatic(it.modifiers) &&
            it.returnTypeName == "boolean" &&
            it.paramTypeNames == listOf("boolean")
    }
}

internal val gmailActionBarGeminiShowFingerprint = findMethodDirect {
    val controller = singleClassLogging(ACTION_BAR_CONTROLLER_LOG)
    controller.methods.single { m ->
        m.returnTypeName == "void" &&
            m.paramTypeNames == listOf("boolean") &&
            m.invokes.any { it.declaredClassName == "android.view.MenuItem" && it.name == "setVisible" } &&
            m.invokes.any { it.declaredClassName == "android.view.MenuItem" && it.name == "setEnabled" }
    }
}

internal val gmailMeetGeminiBindFingerprint = findMethodDirect {
    val meetClass = findMethod {
        matcher { usingEqStrings(MEET_GEMINI_BUTTON_STR) }
    }.single().declaredClass!!
    meetClass.methods.single {
        it.returnTypeName == "void" && it.paramTypeNames == listOf("boolean", "boolean")
    }
}

// endregion

// region Hide upsells

internal val gmailDismissibleStorageBannerBindFingerprint = findMethodDirect {
    val bannerClass = getClassData(DISMISSIBLE_STORAGE_BANNER_CLASS)
        ?: error("$DISMISSIBLE_STORAGE_BANNER_CLASS not found")
    bannerClass.methods.single {
        !Modifier.isStatic(it.modifiers) &&
            it.name != "<init>" &&
            it.returnTypeName == "void" &&
            it.paramCount == 2
    }
}

internal val gmailDismissibleStorageBannerFieldFingerprint = findFieldDirect {
    val bind = gmailDismissibleStorageBannerBindFingerprint()
    val stateClass = bind.paramTypeNames[0]
    bind.instructions.firstNotNullOfOrNull { insn ->
        if (insn.opcode != OP_IGET_OBJECT) return@firstNotNullOfOrNull null
        insn.fieldRef?.takeIf { it.declaredClassName == stateClass }
    } ?: error("Storage banner state field read not found")
}

internal val gmailAccountMenuStorageCardFingerprint = findMethodDirect {
    val titleResId = getResourceId(ResourceType.STRING, "og_bento_storage_card_title")
    findMethod {
        matcher {
            paramCount = 0
            addUsingNumber(titleResId)
        }
    }.single { m ->
        m.returnTypeName != "void" &&
            m.returnTypeName !in PRIMITIVE_TYPES
    }
}

private val PRIMITIVE_TYPES = setOf(
    "boolean", "byte", "char", "short", "int", "long", "float", "double",
)

internal val gmailGemnovaUpsellBannerFingerprint = findMethodDirect {
    val upsell = singleClassLogging(GEMNOVA_UPSELL_LOG)
    upsell.methods.single {
        it.returnTypeName == "void" &&
            it.paramTypeNames == listOf("android.view.ViewStub", ACCOUNT_CLASS)
    }
}

internal val gmailGemnovaUpsellCardFingerprint = findMethodDirect {
    val upsell = singleClassLogging(GEMNOVA_UPSELL_LOG)
    upsell.methods.single {
        it.returnTypeName == "void" &&
            it.paramCount == 5 &&
            it.paramTypeNames[0] == ACCOUNT_CLASS
    }
}

internal val gmailWorkspaceOffersBuilderFingerprint = findMethodDirect {
    findMethod {
        matcher { usingEqStrings(WORKSPACE_OFFERS_STR) }
    }.single {
        it.paramCount == 2 && it.paramTypeNames[0] == "android.accounts.Account"
    }
}

internal val gmailWorkspaceOffersWrapperClassFingerprint = findClassDirect {
    val offers = gmailWorkspaceOffersBuilderFingerprint()
    val code = offers.instructions
    val failureIdx = code.indexOfFirst { it.string == WORKSPACE_OFFERS_STR }
    check(failureIdx >= 0) { "Workspace offers failure log missing" }
    val ctorRef = code.drop(failureIdx).firstNotNullOfOrNull { insn ->
        if (insn.opcode != OP_INVOKE_DIRECT) return@firstNotNullOfOrNull null
        insn.methodRef?.takeIf {
            it.name == "<init>" && it.paramTypeNames == listOf("java.util.List")
        }
    } ?: error("Workspace offers empty-list wrapper constructor not found")
    ctorRef.declaredClass!!
}

// endregion

// region Turn off Smart Compose

internal val gmailSmartComposeEnabledFingerprint = findMethodDirect {
    findMethod {
        matcher {
            usingEqStrings("sc_enabled")
            returnType = "boolean"
            paramCount = 0
            addInvoke {
                declaredClass = "android.content.SharedPreferences"
                name = "getBoolean"
            }
        }
    }.single()
}

internal val gmailSmartReplyEnabledFingerprint = findMethodDirect {
    findMethod {
        matcher {
            usingEqStrings("sr-enabled")
            returnType = "boolean"
            paramCount = 0
            addInvoke {
                declaredClass = "android.content.SharedPreferences"
                name = "getBoolean"
            }
        }
    }.single()
}

// endregion

// region Block remote images

private fun DexKitBridge.settingsClassWithCursorCtor(): String =
    listOf(SETTINGS_CLASS, SETTINGS_BASE_CLASS).firstOrNull { className ->
        findMethod {
            matcher {
                declaredClass = className
                name = "<init>"
                paramTypes("android.database.Cursor")
            }
        }.isNotEmpty()
    } ?: error("Gmail Settings(Cursor) constructor not found in $SETTINGS_CLASS or $SETTINGS_BASE_CLASS")

internal val gmailSettingsShowImagesFieldFingerprint = findFieldDirect {
    val owner = settingsClassWithCursorCtor()
    val cursorCtor = findMethod {
        matcher {
            declaredClass = owner
            name = "<init>"
            paramTypes("android.database.Cursor")
        }
    }.single()
    val code = cursorCtor.instructions
    val at = code.indexOfFirst { it.string == "show_images" }
    check(at >= 0) { "Settings(Cursor) does not read show_images" }
    code.drop(at).firstNotNullOfOrNull { insn ->
        if (insn.opcode != OP_IPUT) return@firstNotNullOfOrNull null
        insn.fieldRef?.takeIf { it.declaredClassName == owner && it.typeName == "int" }
    } ?: error("Settings show_images int field not found on $owner")
}

internal val gmailSettingsShowImagesCtorsFingerprint = findMethodListDirect {
    val field = gmailSettingsShowImagesFieldFingerprint()
    val owner = field.declaredClassName
    val settingsClass = getClassData(owner) ?: error("$owner not found")
    settingsClass.methods.filter { m ->
        m.name == "<init>" && m.instructions.any { insn ->
            insn.opcode == OP_IPUT &&
                insn.fieldRef?.declaredClassName == owner &&
                insn.fieldRef?.name == field.name
        }
    }
}

// endregion

// region Strip link trackers

internal val gmailConversationWebViewOverrideFingerprint = findMethodDirect {
    val client = CONVERSATION_WEB_VIEW_CLIENT_LOGS.firstNotNullOfOrNull { tag ->
        findMethod {
            matcher {
                name = "<clinit>"
                usingEqStrings(tag)
            }
        }.mapNotNull { it.declaredClass }.distinctBy { it.name }.singleOrNull()
    } ?: error("Gmail AbstractConversationWebViewClient class not found")
    client.methods.single {
        it.name == "shouldOverrideUrlLoading" &&
            it.paramTypeNames == listOf("android.webkit.WebView", "java.lang.String")
    }
}

// endregion

// region Remove telemetry

private const val LINK_CLICK_STR = "Failed to log interaction of type MESSAGE_LINK_CLICK"
private const val SURVEY_HOST_STR = "scone-pa.googleapis.com"
private const val SURVEY_FEEDBACK_HOST_STR = "feedback-pa.googleapis.com"
private const val GROWTHKIT_FAILED_STR = "GrowthKit failed to start."

internal val gmailLinkClickLogFingerprint = findMethodDirect {
    findMethod {
        matcher {
            usingEqStrings(LINK_CLICK_STR)
            returnType = "void"
            paramTypes("java.lang.String")
        }
    }.single()
}

internal val gmailSurveyHostGetterFingerprint = findMethodDirect {
    findMethod {
        matcher {
            usingEqStrings(SURVEY_HOST_STR, SURVEY_FEEDBACK_HOST_STR)
            returnType = "java.lang.String"
            paramCount = 0
        }
    }.single()
}

internal val gmailGrowthKitStartFingerprint = findMethodDirect {
    val failed = findMethod {
        matcher { usingEqStrings(GROWTHKIT_FAILED_STR) }
    }.single()
    val code = failed.instructions
    val at = code.indexOfFirst { it.string == GROWTHKIT_FAILED_STR }
    check(at >= 0) { "GrowthKit failure string index missing" }
    val ref = code.subList(0, at).lastOrNull { it.opcode == Opcode.SGET_OBJECT.opCode }?.fieldRef
        ?: error("GrowthKit starter singleton field not found before failure log")
    listOfNotNull(ref.declaredClass, ref.type)
        .flatMap { cls ->
            cls.methods.filter { m ->
                !Modifier.isStatic(m.modifiers) &&
                    m.paramCount == 0 &&
                    m.returnTypeName == LISTENABLE_FUTURE_CLASS
            }
        }
        .distinctBy { it.descriptor }
        .single()
}

// endregion
