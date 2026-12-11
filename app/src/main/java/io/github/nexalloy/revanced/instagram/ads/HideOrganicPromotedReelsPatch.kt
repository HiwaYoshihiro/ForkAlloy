package io.github.nexalloy.revanced.instagram.ads

import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.MetaFieldAccessor

val HidePaidPartnershipReels = patch(
    name = "Hide paid partnership Reels",
    description = "Hides reels labeled Paid partnership in the Reels tab. These are the creator's own (organic) " +
        "reels, not ads. Reels you open yourself still show.",
    use = false,
) {
    val paid = MetaFieldAccessor(
        ::reelsMediaPojoFieldFingerprint.fieldOrNull,
        ::mediaPaidPartnershipFieldFingerprint.fieldOrNull,
        ::mediaPaidPartnershipGetterFingerprint.methodOrNull,
    )
    check(paid.isAvailable) { "no paid partnership accessor found" }
    dependsOn(ReelsPageFilterHook)
    addReelsRule("paid partnership") { media -> paid.get(media) == true }
}

private val BOOST_RAN = setOf("boosted", "finished")

val HideBoostedReels = patch(
    name = "Hide boosted Reels",
    description = "Hides reels their creator paid to boost in the Reels tab. These are the creator's own (organic) " +
        "reels, not ads. Reels you open yourself still show.",
    use = false,
) {
    val boosted = MetaFieldAccessor(
        ::reelsMediaPojoFieldFingerprint.fieldOrNull,
        ::mediaBoostedStatusFieldFingerprint.fieldOrNull,
        ::mediaBoostedStatusGetterFingerprint.methodOrNull,
    )
    check(boosted.isAvailable) { "no boosted status accessor found" }
    dependsOn(ReelsPageFilterHook)
    addReelsRule("boosted") { media -> (boosted.get(media) as? String)?.lowercase() in BOOST_RAN }
}
