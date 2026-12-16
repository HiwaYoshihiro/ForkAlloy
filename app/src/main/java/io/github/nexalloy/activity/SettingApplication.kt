package io.github.nexalloy.activity

import android.app.Application
import android.os.Handler
import android.os.Looper
import io.github.libxposed.service.HookedTarget
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val serviceIo = Dispatchers.IO.limitedParallelism(1)
        private var refreshJob: Job? = null
        private val serviceStateListeners =
            CopyOnWriteArraySet<ServiceStateListener>()

        private fun readServiceInfo(service: XposedService): ForkAlloyServiceInfo {
            val frameworkName = runCatching { service.frameworkName }.getOrDefault("LSPosed")
            val frameworkVersion = runCatching { service.frameworkVersion }.getOrDefault("")
            val frameworkVersionCode = runCatching { service.frameworkVersionCode }.getOrDefault(0L)
            val apiVersion = runCatching { service.apiVersion }.getOrDefault(0)
            val scope = runCatching { service.scope.toSet() }.getOrDefault(emptySet())
            val runningTargets = runCatching {
                if (apiVersion >= 102) {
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
            scope.launch {
                val current = mService ?: return@launch
                // A queued refresh supersedes older reads, including a read still in Binder.
                refreshJob?.cancel()
                refreshJob = scope.launch {
                    val info = withContext(serviceIo) { readServiceInfo(current) }
                    if (current === mService && info != mServiceInfo) {
                        mServiceInfo = info
                        notifyAllListeners(current)
                    }
                }
            }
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
            scope.launch(serviceIo) {
                fun finish(ok: Boolean, message: String?) {
                    mainHandler.post {
                        refreshServiceInfo()
                        onResult(ok && current === mService, message)
                    }
                }
                if (current !== mService) return@launch finish(false, null)
                try {
                    current.requestScope(listOf(packageName), object : XposedService.OnScopeEventListener {
                        override fun onScopeRequestApproved(approved: MutableList<String>) =
                            finish(packageName in approved, null)

                        override fun onScopeRequestFailed(message: String) = finish(false, message)
                    })
                } catch (err: Exception) {
                    finish(false, err.message ?: err.javaClass.simpleName)
                }
            }
        }

        internal fun removeScopeFor(packageName: String, onResult: (Boolean) -> Unit) {
            scope.launch {
                val current = mService ?: return@launch onResult(false)
                val ok = withContext(serviceIo) {
                    current === mService && runCatching { current.removeScope(listOf(packageName)) }.isSuccess
                }
                refreshServiceInfo()
                onResult(ok && current === mService)
            }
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
        scope.launch {
            if (mService !== service) {
                mService = service
                mServiceInfo = null
                notifyAllListeners(service)
            }
            refreshServiceInfo()
        }
    }

    override fun onServiceDied(service: XposedService) {
        scope.launch {
            if (mService !== service) return@launch
            refreshJob?.cancel()
            mService = null
            mServiceInfo = null
            notifyAllListeners(null)
        }
    }
}
