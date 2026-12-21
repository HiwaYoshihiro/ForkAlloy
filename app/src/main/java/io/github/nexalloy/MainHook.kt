package io.github.nexalloy

import android.app.Application
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XposedHelpers
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.nexalloy.common.UpdateChecker
import io.github.nexalloy.morphe.CachingResourceFinder
import io.github.nexalloy.morphe.resourceMappings

class MainHook : XposedModule() {
    lateinit var param: PackageReadyParam
    lateinit var app: Application
    var targetPackageName: String? = null

    fun shouldHook(packageName: String): Boolean {
        if (!appPatchByPackage.containsKey(packageName)) return false
        if (targetPackageName == null) targetPackageName = packageName
        return targetPackageName == packageName
    }

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        modulePath = moduleApplicationInfo.sourceDir
    }

    override fun onPackageReady(param: PackageReadyParam) {
        if (!param.isFirstPackage) return
        if (!shouldHook(param.packageName)) return
        val appInfo = appPatchByPackage[param.packageName] ?: return
        val processName = runCatching { Application.getProcessName() }.getOrNull()
        if (!appInfo.allowsProcess(processName)) return

        // Avoid initializing the patch engine in opt-in framework-only apps until requested.
        if (appInfo in communityWindowApps) {
            val prefs = getRemotePreferences(param.packageName)
            if (appInfo.patches.none { prefs.getBoolean(it.name, false) }) return
        }
        this.param = param

        runCatching {
            org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L")
        }

        runCatching {
            Utils::class.java.getDeclaredMethod("getPatchesReleaseVersion").hookMethod {
                before { it.result = BuildConfig.PATCH_VERSION }
            }
        }

        inContext(param) { app ->
            this.app = app
            UserNotice.watch(app)
            if (isReVancedPatched(param)) {
                UserNotice.show("ForkAlloy module does not work with patched app")
                return@inContext
            }

            resourceMappings = CachingResourceFinder { type, name ->
                app.resources.getIdentifier(name, type, param.packageName)
            }

            val patches = patchesForPackage(param.packageName) ?: return@inContext
            PatchExecutor(app, param, this).applyPatches(patches)
        }
    }

    private fun isReVancedPatched(param: PackageReadyParam): Boolean {
        val cl = param.classLoader
        for (name in PATCHED_MARKER_CLASSES) {
            if (runCatching { Class.forName(name, false, cl) }.isSuccess) return true
        }
        return false
    }

    private companion object {
        val PATCHED_MARKER_CLASSES = arrayOf(
            "app.morphe.extension.shared.Utils",
            "app.morphe.extension.shared.utils.Utils",
            "app.revanced.integrations.shared.Utils",
            "app.revanced.integrations.shared.utils.Utils",
        )
    }
}

context(xposed: XposedInterface)
fun inContext(lpparam: PackageReadyParam, f: (Application) -> Unit) {
    val appClazz = lpparam.applicationInfo.className?.let {
        XposedHelpers.findClass(it, lpparam.classLoader)
    } ?: Application::class.java
    appClazz.getMethod("onCreate").hookMethod {
        before {
            val app = it.thisObject as Application
            if (app.packageName != lpparam.packageName) return@before
            Utils.setContext(app)
            f(app)
            if (modulePath.startsWith("/data/app/")) {
                UpdateChecker.maybeHookNewActivity(xposed)
            }
        }
    }
}
