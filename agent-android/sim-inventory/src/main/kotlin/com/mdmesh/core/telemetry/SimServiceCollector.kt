package com.mdmesh.core.telemetry

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.os.Build
import android.telephony.AccessNetworkConstants
import android.telephony.NetworkRegistrationInfo
import android.telephony.ServiceState
import android.telephony.TelephonyManager
import com.mdmesh.proto.SimServiceInfo

/** Best-effort subscription-scoped read. Unavailable service information never invalidates ICCID. */
internal object SimServiceCollector {
    @SuppressLint("MissingPermission")
    fun read(telephony: TelephonyManager, subscriptionId: Int): SimServiceInfo {
        val state = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val scoped = telephony.createForSubscriptionId(subscriptionId)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    scoped.getServiceState(TelephonyManager.INCLUDE_LOCATION_DATA_NONE)
                } else {
                    scoped.serviceState
                }
            } else null
        }.getOrNull()
        return state?.let { readState(it) } ?: SimServiceInfo()
    }

    private fun readState(state: ServiceState): SimServiceInfo {
        val voice = runCatching { state.state }.getOrNull()
        val data = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) dataRegistration(state) else null
        }.getOrNull()
        val roaming = runCatching { state.roaming }.getOrNull()
        return SimServiceMapper.from(voice, data, roaming)
    }

    @TargetApi(Build.VERSION_CODES.R)
    @Suppress("DEPRECATION")
    private fun dataRegistration(state: ServiceState): Boolean? {
        val cellularData = state.networkRegistrationInfoList.filter {
            it.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WWAN &&
                (it.domain and NetworkRegistrationInfo.DOMAIN_PS) != 0
        }
        // No report from the modem is not evidence that packet service is unavailable.
        return cellularData.takeIf { it.isNotEmpty() }?.any {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                it.isNetworkRegistered
            } else {
                it.isRegistered
            }
        }
    }
}

/** Map public Android states without relying on localized carrier labels. */
internal object SimServiceMapper {
    fun from(voice: Int?, dataRegistered: Boolean?, roaming: Boolean?): SimServiceInfo {
        val voiceState = when (voice) {
            ServiceState.STATE_IN_SERVICE -> "inService"
            ServiceState.STATE_OUT_OF_SERVICE -> "outOfService"
            ServiceState.STATE_EMERGENCY_ONLY -> "emergencyOnly"
            ServiceState.STATE_POWER_OFF -> "powerOff"
            else -> null
        }
        return SimServiceInfo(
            voiceState = voiceState,
            dataRegistered = dataRegistered,
            roaming = roaming.takeIf { voiceState == "inService" || dataRegistered == true },
        )
    }
}
