package com.mdmesh.siminventory

import com.mdmesh.core.telemetry.SimInventoryObservation

/** ICCID membership or a change in observation availability triggers check-ins. */
internal class SimInventoryChangeGate {
    private var hasScheduled = false
    private var lastScheduled: Set<String>? = null

    fun needsCheckIn(observation: SimInventoryObservation): Boolean =
        !hasScheduled || lastScheduled != identifiers(observation)

    fun recordScheduled(observation: SimInventoryObservation) {
        hasScheduled = true
        lastScheduled = identifiers(observation)
    }

    // Unknown is distinct from a confirmed empty set; try once when availability changes.
    private fun identifiers(observation: SimInventoryObservation): Set<String>? =
        if (observation.complete) observation.subscriptions.mapNotNull { it.iccid }.toSet() else null
}
