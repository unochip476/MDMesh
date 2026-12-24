package com.mdmesh.core.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.mdmesh.proto.SimServiceInfo
import com.mdmesh.proto.SimSubscriptionInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Best-effort snapshot of ACTIVE subscriptions only, with reported slot metadata.
 * Android's slotIndex is not an IMEI index and subscriptionId is not persistent.
 * This cannot enumerate inactive eSIM profiles.
 */
@Singleton
class SimIccidCollector @Inject constructor(
    @ApplicationContext private val context: Context,
) : SimInventorySource {
    @SuppressLint("MissingPermission", "HardwareIds")
    @Suppress("DEPRECATION")
    override fun collect(): SimInventoryObservation {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE)
            as? TelephonyManager
        val subscriptions = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE)
            as? SubscriptionManager
        if (tm == null || subscriptions == null) return SimInventoryObservation()

        val active = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                subscriptions.completeActiveSubscriptionInfoList
            } else {
                subscriptions.activeSubscriptionInfoList
            }
        }.getOrNull()
        val records = active?.map { sub ->
            val fromTm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    tm.createForSubscriptionId(sub.subscriptionId).simSerialNumber
                }.getOrNull()
            } else null
            val fromSub = runCatching { sub.iccId }.getOrNull()
            SimIdentityMapper.create(
                IccidSanitizer.validOrNull(fromTm) ?: fromSub,
                runCatching { sub.simSlotIndex }.getOrNull(),
                runCatching { sub.subscriptionId }.getOrNull(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                    runCatching { sub.isEmbedded }.getOrNull() else null,
                runCatching { sub.carrierName?.toString() }.getOrNull(),
            )
        }
        val absentSlots = runCatching { authoritativeAbsentSlots(tm) }.getOrNull()
        val subscriptionsInfo = SimIdentityMapper.unique(records.orEmpty().filterNotNull()).map {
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
        return SimInventoryObservation(subscriptionsInfo, SimIdentityMapper.isComplete(records, absentSlots))
    }

    /** Null means absence is not trustworthy. On older Android, keep best-effort inventory only. */
    @SuppressLint("MissingPermission")
    private fun authoritativeAbsentSlots(tm: TelephonyManager): List<Boolean>? {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val allowed = dpm?.isDeviceOwnerApp(context.packageName) == true &&
            context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && allowed) tm.activeModemCount else 0
        return count.takeIf { it > 0 }?.let {
            // The slot-indexed API was introduced before Android 11.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                List(it) { slot -> tm.getSimState(slot) == TelephonyManager.SIM_STATE_ABSENT }
            } else null
        }
    }
}
