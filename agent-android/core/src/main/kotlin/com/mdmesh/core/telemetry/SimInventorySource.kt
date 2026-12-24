package com.mdmesh.core.telemetry

import com.mdmesh.proto.SimSubscriptionInfo

/** Extension boundary for collecting active SIM subscriptions. */
interface SimInventorySource {
    fun collect(): SimInventoryObservation
}

/** Best-effort inventory plus evidence that it is safe to compare active ICCID sets. */
data class SimInventoryObservation(
    val subscriptions: List<SimSubscriptionInfo> = emptyList(),
    val complete: Boolean = false,
)
