package io.github.nexalloy

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CommunityWindowAppsTest {
    @Test
    fun packagePortsAreRegisteredOnceAndRemainOptIn() {
        assertTrue(portedPatchesForPackage("unknown.package").isEmpty())
        for (app in communityWindowApps) {
            val ports = portedPatchesForPackage(app.packageName)
            val names = app.patches.map { it.name }
            assertEquals(names.distinct(), names, app.packageName)
            ports.forEach {
                assertTrue(it.name in names && !it.use, "${app.packageName} / ${it.name}")
            }
            println("PORTS ${app.packageName} | ${ports.joinToString { it.name }}")
        }
    }

    @Test
    fun newAppsAreOptInAndPackageScoped() {
        for (app in communityWindowApps) {
            assertTrue(app.patches.none { it.use }, app.packageName)
            assertTrue(app.allowedProcesses.isEmpty())
            assertTrue(app.patches.map { it.name }.containsAll(listOf("Keep screen awake", "Protect screen content")))
        }
    }

    @Test
    fun telemetryTargetsAreExplicit() {
        fun packages(name: String) = communityWindowApps.filter { app ->
            app.patches.any { it.name == name }
        }.map { it.packageName }.toSet()

        assertEquals(setOf("com.lemon.lvoverseas", "com.alibaba.aliexpresshd"), packages("Limit Firebase Analytics"))
        assertEquals(setOf("tv.twitch.android.app"), packages("Limit Crashlytics reports"))
        assertEquals(
            setOf("ai.x.grok", "com.discord", "com.lemon.lvoverseas", "com.shopee.vn"),
            packages("Limit AppsFlyer events"),
        )
    }
}
