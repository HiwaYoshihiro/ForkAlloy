package io.github.nexalloy.revanced.shared.hook

import de.robv.android.xposed.XC_MethodHook
import io.github.nexalloy.ScopedScopeTracker
import io.github.nexalloy.hookMethod
import io.github.nexalloy.scopedMemberDispatcherFor
import java.lang.reflect.Member

/**
 * Installs a framework method hook scoped to one or more outer methods via [ScopedMemberDispatcher].
 * Avoids dynamic runtime `hookMethod`/`unhook` churn and skips ThreadLocal checks when inactive.
 */
class ScopedFrameworkHook(
    target: Member,
    private val before: ((XC_MethodHook.MethodHookParam) -> Unit)? = null,
    private val after: ((XC_MethodHook.MethodHookParam) -> Unit)? = null,
) {
    private val tracker = ScopedScopeTracker()

    init {
        val dispatcher = scopedMemberDispatcherFor(target)
        tracker.registerInnerBinding(
            dispatcher = dispatcher,
            before = before?.let { cb -> { param -> cb(param) } },
            after = after?.let { cb -> { param -> cb(param) } },
        )
    }

    fun installOn(scope: Member) {
        scope.hookMethod {
            before { tracker.enterOuter(it) }
            after { tracker.exitOuter() }
        }
    }
}
