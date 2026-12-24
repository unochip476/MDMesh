package com.mdmesh.core.telemetry

/** Observed active subscription, not a persistent SIM-to-slot binding. */
internal data class SimIdentity(
    val iccid: String?,
    val slotIndex: Int?,
    val subscriptionId: Int?,
    val embedded: Boolean?,
    val carrierName: String?,
)

/** Pure assembly logic: testable without Android framework or an attached SIM. */
internal object SimIdentityMapper {
    fun create(iccid: String?, slotIndex: Int?, subscriptionId: Int?,
               embedded: Boolean?, carrierName: String?): SimIdentity? {
        val value = IccidSanitizer.validOrNull(iccid)
        return SimIdentity(value, slotIndex?.takeIf { it >= 0 },
            subscriptionId?.takeIf { it >= 0 }, embedded,
            carrierName?.trim()?.takeIf { it.isNotEmpty() })
    }

    /**
     * A failed list query, an unreadable ICCID or an unaccounted-for non-absent logical slot
     * is incomplete evidence. Do not equate any of these with a SIM removal.
     */
    fun isComplete(records: List<SimIdentity?>?, absentSlots: List<Boolean>?): Boolean {
        if (records == null || absentSlots.isNullOrEmpty()) return false
        val valid = records.all { it?.iccid != null && it.slotIndex != null && it.slotIndex in absentSlots.indices }
        val accountedFor = absentSlots.indices.all { slot ->
            val reported = records.any { it?.slotIndex == slot }
            if (reported) !absentSlots[slot] else absentSlots[slot]
        }
        val identities = records.filterNotNull()
        val dedupConsistent = identities.mapNotNull { it.iccid }.toSet() ==
            unique(identities).mapNotNull { it.iccid }.toSet()
        return valid && accountedFor && dedupConsistent
    }

    fun unique(records: Iterable<SimIdentity>): List<SimIdentity> =
        records.distinctBy {
            when {
                it.subscriptionId != null -> "subscription:${it.subscriptionId}"
                it.iccid != null -> "iccid:${it.iccid}"
                else -> "slot:${it.slotIndex}:${it.embedded}:${it.carrierName}"
            }
        }
}
