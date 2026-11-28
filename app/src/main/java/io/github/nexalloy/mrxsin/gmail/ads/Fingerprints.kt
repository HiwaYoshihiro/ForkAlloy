package io.github.nexalloy.mrxsin.gmail.ads

import io.github.nexalloy.morphe.findMethodListDirect
import org.luckypray.dexkit.query.enums.StringMatchType

// Repackaged in 2026.11: the ad views moved out of com.google.android.gm.ads into
// com.google.android.apps.gmail.libraries.ads. Nine View subclasses there still take
// (Context, AttributeSet) in their constructor, so the hook list is intact.
const val AD_PACKAGE = "com.google.android.apps.gmail.libraries.ads"

val adViewConstructors = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass { className("$AD_PACKAGE.", StringMatchType.StartsWith) }
            name = "<init>"
            paramTypes(listOf("android.content.Context", "android.util.AttributeSet"))
        }
    }
}
