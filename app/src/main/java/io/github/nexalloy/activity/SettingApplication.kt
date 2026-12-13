package io.github.nexalloy.activity

import android.app.Application
import android.os.Handler
import android.os.Looper
import io.github.libxposed.service.HookedTarget
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.concurrent.Volatile

class SettingApplication : Application(), XposedServiceHelper.OnServiceListener {

    companion object {
        @Volatile
        var mService: XposedService? = null
            private set

        @Volatile
        internal var mServiceInfo: ForkAlloyServiceInfo? = null
            private set

        private val mainHandler = Handler(Looper.getMainLooper())
        private val serviceStateListeners =
            CopyOnWriteArraySet<ServiceStateListener>()

        private fun readServiceInfo(service: XposedService): ForkAlloyServiceInfo {
            val frameworkName = runCatching { service.frameworkName }.getOrDefault("LSPosed")
            val frameworkVersion = runCatching { service.frameworkVersion }.getOrDefault("")
            val frameworkVersionCode = runCatching { service.frameworkVersionCode }.getOrDefault(0L)
            val apiVersion = runCatching { service.apiVersion }.getOrDefault(0)
            val scope = runCatching { service.scope.toSet() }.getOrDefault(emptySet())
            val runningTargets = runCatching {
                if (service.apiVersion >= 102) {
                    service.runningTargets.map { target ->
                        val process = target.processName.orEmpty()
                        val state = target.state
                        HookedTargetSnapshot(
                            packageName = process.substringBefore(':'),
                            uid = target.uid,
                            pid = target.pid,
                            processName = process,
                            stateName = state.name,
                            isStale = state == HookedTarget.State.STALE,
                            loadedVersionCode = target.loadedVersionCode,
                        )
                    }
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
            return ForkAlloyServiceInfo(
                frameworkName = frameworkName,
                frameworkVersion = frameworkVersion,
                frameworkVersionCode = frameworkVersionCode,
                apiVersion = apiVersion,
                scope = scope,
                runningTargets = runningTargets,
            )
        }

        private fun dispatchServiceState(
            listener: ServiceStateListener,
            service: XposedService?,
        ) {
            if (serviceStateListeners.contains(listener)) {
                listener.onServiceStateChanged(service)
            }
        }

        private fun notifyAllListeners(service: XposedService?) {
            for (listener in serviceStateListeners) {
                dispatchServiceState(listener, service)
            }
        }

        fun refreshServiceInfo() {
            val current = mService
            mServiceInfo = current?.let(::readServiceInfo)
            notifyAllListeners(current)
        }

        internal fun requestScopeFor(
            packageName: String,
            onResult: (approved: Boolean, message: String?) -> Unit,
        ) {
            val current = mService
            if (current == null) {
                mainHandler.post { onResult(false, null) }
                return
            }
            runCatching {
                current.requestScope(
                    listOf(packageName),
                    object : XposedService.OnScopeEventListener {
                        override fun onScopeRequestApproved(approved: MutableList<String>) {
                            refreshServiceInfo()
                            mainHandler.post { onResult(packageName in approved || approved.isNotEmpty(), null) }
                        }

                        override fun onScopeRequestFailed(message: String) {
                            refreshServiceInfo()
                            mainHandler.post { onResult(false, message) }
                        }
                    },
                )
            }.onFailure { err ->
                mainHandler.post { onResult(false, err.message ?: err.javaClass.simpleName) }
            }
        }

        internal fun removeScopeFor(packageName: String): Boolean {
            val current = mService ?: return false
            val ok = runCatching { current.removeScope(listOf(packageName)) }.isSuccess
            refreshServiceInfo()
            return ok
        }

        fun addServiceStateListener(
            listener: ServiceStateListener,
            notifyImmediately: Boolean,
        ) {
            serviceStateListeners.add(listener)
            if (notifyImmediately) {
                dispatchServiceState(listener, mService)
            }
        }

        fun removeServiceStateListener(listener: ServiceStateListener) {
            serviceStateListeners.remove(listener)
        }
    }

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    interface ServiceStateListener {
        fun onServiceStateChanged(service: XposedService?)
    }

    override fun onServiceBind(service: XposedService) {
        mService = service
        mServiceInfo = readServiceInfo(service)
        notifyAllListeners(mService)
    }

    override fun onServiceDied(service: XposedService) {
        mService = null
        mServiceInfo = null
        notifyAllListeners(null)
    }
}