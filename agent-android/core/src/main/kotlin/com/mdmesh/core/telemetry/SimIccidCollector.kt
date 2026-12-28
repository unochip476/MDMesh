package com.mdmesh.core.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.mdmesh.proto.SimServiceInfo
import com.mdmesh.proto.SimSubscriptionInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal data class SimInventoryObservation(
    val subscriptions: List<SimSubscriptionInfo> = emptyList(),
    val complete: Boolean = false,
)

/**
 * Best-effort snapshot of ACTIVE SIM subscriptions with slot and carrier metadata.
 * Android's slotIndex is not an IMEI index and subscriptionId is not persistent.
 * Inactive eSIM profiles are not enumerated. Fail-safe on devices without telephony,
 * without READ_PHONE_STATE, or when OEM / OS rules raise SecurityException.
 */
@Singleton
class SimIccidCollector internal constructor(
    private val context: Context,
    private val readCompleteSubscriptions: (SubscriptionManager) -> List<SubscriptionInfo>?,
    private val readActiveSubscriptions: (SubscriptionManager) -> List<SubscriptionInfo>?,
    private val readSimSerialNumber: (TelephonyManager, Int) -> String?,
    private val readAbsentSlots: (TelephonyManager) -> List<Boolean>? =
        { tm -> authoritativeAbsentSlots(context, tm) },
) {
    @Inject
    @SuppressLint("MissingPermission", "HardwareIds")
    constructor(@ApplicationContext context: Context) : this(
        context = context,
        readCompleteSubscriptions = { sm ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                sm.completeActiveSubscriptionInfoList
            } else {
                null
            }
        },
        readActiveSubscriptions = { sm -> sm.activeSubscriptionInfoList },
        readSimSerialNumber = { tm, subId ->
            @Suppress("DEPRECATION")
            tm.createForSubscriptionId(subId).simSerialNumber
        },
    )

    fun collect(): List<SimSubscriptionInfo> =
        collectObservation().subscriptions

    internal fun collectObservation(): SimInventoryObservation {
        if (!hasTelephonyFeature() || !hasReadPhoneStatePermission()) {
            return SimInventoryObservation()
        }
        val tm = runCatching {
            context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        }.getOrNull()
        val subscriptions = runCatching {
            context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        }.getOrNull()
        return if (tm == null || subscriptions == null) {
            SimInventoryObservation()
        } else {
            observe(tm, subscriptions)
        }
    }

    private fun observe(
        tm: TelephonyManager,
        subscriptions: SubscriptionManager,
    ): SimInventoryObservation {
        val active = activeSubscriptions(subscriptions)
        val records = active.records.map { sub -> mapSubscription(tm, sub) }
        val complete = active.authoritative && SimIdentityMapper.isComplete(
            records,
            runCatching { readAbsentSlots(tm) }.getOrNull(),
        )
        val sims = SimIdentityMapper.unique(records.filterNotNull()).map {
            SimSubscriptionInfo(
                iccid = it.iccid,
                slotIndex = it.slotIndex,
                subscriptionId = it.subscriptionId,
                embedded = it.embedded,
                carrierName = it.carrierName,
                service = it.subscriptionId?.let { id -> SimServiceCollector.read(tm, id) }
                    ?: SimServiceInfo(),
            )
        }
        return SimInventoryObservation(sims, complete)
    }

    private fun hasTelephonyFeature(): Boolean {
        val pm = runCatching { context.packageManager }.getOrNull() ?: return false
        return pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC)) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_SUBSCRIPTION))
    }

    private fun hasReadPhoneStatePermission(): Boolean =
        runCatching {
            context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    private data class ActiveRead(
        val records: List<SubscriptionInfo>,
        val authoritative: Boolean,
    )

    private fun activeSubscriptions(subscriptions: SubscriptionManager): ActiveRead {
        val complete = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { readCompleteSubscriptions(subscriptions) }.getOrNull()
        } else {
            null
        }
        return if (!complete.isNullOrEmpty()) {
            ActiveRead(complete, true)
        } else {
            val fallback = runCatching { readActiveSubscriptions(subscriptions) }.getOrNull()
            ActiveRead(
                fallback.orEmpty(),
                complete != null && fallback != null && fallback.isEmpty(),
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun mapSubscription(tm: TelephonyManager, sub: SubscriptionInfo): SimIdentity? {
        val subId = runCatching { sub.subscriptionId }.getOrNull()
        val fromTm = if (subId != null && subId >= 0) {
            runCatching { readSimSerialNumber(tm, subId) }.getOrNull()
        } else {
            null
        }
        val fromSub = runCatching { sub.iccId }.getOrNull()
        val embedded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { sub.isEmbedded }.getOrNull()
        } else {
            null
        }
        return SimIdentityMapper.create(
            iccid = IccidSanitizer.validOrNull(fromTm) ?: fromSub,
            slotIndex = runCatching { sub.simSlotIndex }.getOrNull(),
            subscriptionId = subId,
            embedded = embedded,
            carrierName = runCatching { sub.carrierName?.toString() }.getOrNull(),
        )
    }
}

/** Only a Device Owner on Android 11+ can confirm absence across logical slots. */
@SuppressLint("MissingPermission")
private fun authoritativeAbsentSlots(
    context: Context,
    tm: TelephonyManager,
): List<Boolean>? {
    val dpm = context.getSystemService(DevicePolicyManager::class.java)
    val allowed = dpm?.isDeviceOwnerApp(context.packageName) == true &&
        context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && allowed) {
        val count = tm.activeModemCount
        if (count > 0) {
            List(count) { slot -> tm.getSimState(slot) == TelephonyManager.SIM_STATE_ABSENT }
        } else {
            null
        }
    } else {
        null
    }
}
