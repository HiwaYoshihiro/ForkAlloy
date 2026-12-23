package io.github.nexalloy.revanced.facebook.ad

import io.github.nexalloy.RequireAppVersion
import io.github.nexalloy.morphe.findMethodDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData
import io.github.nexalloy.revanced.facebook.download.DexStream
import org.luckypray.dexkit.query.enums.StringMatchType
import java.lang.reflect.Modifier

private const val AFFILIATE_EYEBROW = "AFFILIATE_EYEBROW"
internal const val FLOATING_CARD_PLUGIN =
    "com.facebook.feedback.comments.plugins.indicatorpill.organicaffiliatefloatingcta.OrganicAffiliateFloatingCtaPlugin"
private const val OP_SGET_OBJECT = 0x62
private const val OP_SPUT_OBJECT = 0x69
private val OP_INVOKE_STATIC = setOf(0x71, 0x77)

val affiliateReelCardCheckFingerprint = findMethodDirect {
    val overlay = findClass { matcher { addMethod { name = "<clinit>"; usingEqStrings(AFFILIATE_EYEBROW) } } }
        .single { Modifier.isFinal(it.modifiers) && it.superClass?.name == "java.lang.Enum" }
    val clinit = DexStream.of(overlay.methods.single { it.name == "<clinit>" }) ?: error("Could not read ${overlay.name}.<clinit>")
    val named = clinit.indexOfString(AFFILIATE_EYEBROW)
    val eyebrow = clinit.items.drop(named + 1).filterIsInstance<DexStream.Item.Field>()
        .first { it.opcode == OP_SPUT_OBJECT && it.field.typeName == overlay.name }.field
    val users = findMethod { matcher { addUsingField(eyebrow.descriptor) } }
    val checks = users.flatMap { m ->
        val items = DexStream.of(m)?.items ?: return@flatMap emptyList()
        items.indices.mapNotNull { at ->
            val read = items[at] as? DexStream.Item.Field ?: return@mapNotNull null
            if (read.opcode != OP_SGET_OBJECT || read.field.descriptor != eyebrow.descriptor) return@mapNotNull null
            val add = items.getOrNull(at + 1) as? DexStream.Item.Call ?: return@mapNotNull null
            if (add.callee.name != "add") return@mapNotNull null
            (at - 1 downTo maxOf(0, at - 4)).asSequence().mapNotNull { items[it] as? DexStream.Item.Call }
                .firstOrNull()?.takeIf { it.opcode in OP_INVOKE_STATIC && it.callee.returnTypeName == "boolean" }?.callee
        }
    }.distinctBy { it.descriptor }
    checks.singleOrNull() ?: error("Expected 1 reel product card check, found ${checks.size}")
}

val affiliateFooterIdFingerprint = findMethodDirect {
    val checks = findMethod {
        matcher { name("isFooterHidden$", StringMatchType.StartsWith); returnType = "boolean" }
    }
    val lookups = checks.flatMap { m ->
        DexStream.of(m)?.calls().orEmpty().filter { it.opcode in OP_INVOKE_STATIC && it.callee.returnTypeName == "java.lang.String" }
            .map { it.callee }
    }.distinctBy { it.descriptor }
    lookups.singleOrNull() ?: error("Expected 1 footer id lookup, found ${lookups.size}")
}

/**
 * 588 turned the floating-CTA plugins into bare markers: the class now only holds its enum value
 * and is registered in one switch. So the card is hidden where the registry decides whether the
 * plugin runs at all, not by nulling a reader that no longer exists.
 *
 * The registry tells us the index two ways: a switch from index to plugin class name, and a
 * boolean gate that switches on the same index. The patch reads the name switch to learn which
 * index belongs to the affiliate plugin, then turns that index off in the gate.
 */
@get:RequireAppVersion(minVersion = "588.0.0.0.0")
internal val affiliatePluginNameFingerprint = findMethodDirect {
    findMethod {
        matcher { usingEqStrings(FLOATING_CARD_PLUGIN); paramTypes("int"); returnType = "java.lang.String" }
    }.single()
}

@get:RequireAppVersion(minVersion = "588.0.0.0.0")
val affiliateCommentCardFingerprint = findMethodDirect {
    val registry = affiliatePluginNameFingerprint().declaredClassName
        ?: error("Floating CTA registry has no declaring class")
    findMethod {
        matcher {
            declaredClass(registry)
            returnType = "boolean"
            paramCount = 3
            paramTypes(null, null, "int")
        }
    }.single()
}

/**
 * The comment CTA kinds, found as the enum that lists the shop surfaces.
 */
private fun DexKitBridge.ctaKindEnum(): ClassData = findClass {
    matcher { addMethod { usingEqStrings("AFFILIATE_BANNER", "PRODUCT_TAGGING", "STOREFRONT") } }
}.single { it.superClass?.name == "java.lang.Enum" }

/**
 * "Is this CTA suppressed?" 588 replaced the list filter with a per-CTA query: one abstract
 * declaration on the interface and exactly one implementation. Asking it about a shop CTA is the
 * same thing the old filter did, and it applies everywhere the CTA would be drawn.
 */
@get:RequireAppVersion(minVersion = "588.0.0.0.0")
val affiliateCtaFilterFingerprint = findMethodDirect {
    val kind = ctaKindEnum().name
    findMethod {
        matcher { paramTypes(kind, "java.lang.String"); returnType = "boolean" }
    }.single { !Modifier.isAbstract(it.modifiers) }
}
