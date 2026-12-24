package com.mdmesh.siminventory

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.util.Log
import com.mdmesh.core.di.AgentScope
import com.mdmesh.core.sync.CheckInWorker
import com.mdmesh.core.sync.SyncStatus
import com.mdmesh.core.telemetry.SimInventorySource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Process-lifetime subscription listener; periodic check-ins remain the fallback. */
@Singleton
class SimInventoryMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: SimInventorySource,
    private val syncStatus: SyncStatus,
    @AgentScope private val scope: CoroutineScope,
) {
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val gate = SimInventoryChangeGate()
    private var started = false

    // Created and registered on the main looper, including on legacy Android versions.
    private val listener by lazy {
        object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                changes.trySend(Unit)
            }
        }
    }

    /** Called once from Application.onCreate, with registration retried after provisioning. */
    @OptIn(FlowPreview::class)
    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.IO) {
            changes.receiveAsFlow().debounce(SETTLE_MILLIS).collect {
                runCatching {
                    val observation = source.collect()
                    if (gate.needsCheckIn(observation)) {
                        CheckInWorker.scheduleSimObservation(context)
                        gate.recordScheduled(observation)
                    }
                }.onFailure { Log.w(TAG, "Unable to schedule SIM observation") }
            }
        }
        scope.launch(Dispatchers.Main.immediate) {
            // Enrollment can grant READ_PHONE_STATE after the process has started.
            syncStatus.successes.onStart { emit(Unit) }.first { register() }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun register(): Boolean {
        val manager = context.getSystemService(SubscriptionManager::class.java)
        val allowed = context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        return manager != null && allowed && runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.addOnSubscriptionsChangedListener(context.mainExecutor, listener)
            } else {
                manager.addOnSubscriptionsChangedListener(listener)
            }
        }.isSuccess
    }

    private companion object {
        const val TAG = "SimInventoryMonitor"
        const val SETTLE_MILLIS = 2_000L
    }
}
