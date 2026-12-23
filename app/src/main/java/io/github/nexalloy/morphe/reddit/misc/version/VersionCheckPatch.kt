package io.github.nexalloy.morphe.reddit.misc.version

import io.github.nexalloy.morphe.compareAppVersions
import io.github.nexalloy.patch
import kotlin.properties.Delegates

var is_2025_48_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_04_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_11_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_15_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_16_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_18_0_or_greater: Boolean by Delegates.notNull()
    private set

var is_2026_46_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_47_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_48_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_49_0_or_greater: Boolean by Delegates.notNull()
    private set
var is_2026_50_0_or_greater: Boolean by Delegates.notNull()
    private set

val VersionCheck = patch(name = "<RedditVersionCheck>") {
    val versionName = appContext.packageManager
        .getPackageInfo(appContext.packageName, 0).versionName!!

    fun isEqualsOrGreaterThan(version: String): Boolean =
        compareAppVersions(versionName, version) >= 0

    is_2025_48_0_or_greater = isEqualsOrGreaterThan("2025.48.0")
    is_2026_04_0_or_greater = isEqualsOrGreaterThan("2026.04.0")
    is_2026_11_0_or_greater = isEqualsOrGreaterThan("2026.11.0")
    is_2026_15_0_or_greater = isEqualsOrGreaterThan("2026.15.0")
    is_2026_16_0_or_greater = isEqualsOrGreaterThan("2026.16.0")
    is_2026_18_0_or_greater = isEqualsOrGreaterThan("2026.18.0")
    is_2026_46_0_or_greater = isEqualsOrGreaterThan("2026.46.0")
    is_2026_47_0_or_greater = isEqualsOrGreaterThan("2026.47.0")
    is_2026_48_0_or_greater = isEqualsOrGreaterThan("2026.48.0")
    is_2026_49_0_or_greater = isEqualsOrGreaterThan("2026.49.0")
    is_2026_50_0_or_greater = isEqualsOrGreaterThan("2026.50.0")
}