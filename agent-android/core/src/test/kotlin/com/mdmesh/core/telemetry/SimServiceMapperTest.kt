package com.mdmesh.core.telemetry

import android.telephony.ServiceState
import com.mdmesh.proto.SimServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SimServiceMapperTest {
    @Test fun `maps documented voice states`() {
        val states = mapOf(
            ServiceState.STATE_IN_SERVICE to "inService",
            ServiceState.STATE_OUT_OF_SERVICE to "outOfService",
            ServiceState.STATE_EMERGENCY_ONLY to "emergencyOnly",
            ServiceState.STATE_POWER_OFF to "powerOff",
        )
        states.forEach { (state, expected) ->
            assertEquals(expected, SimServiceMapper.from(state, null, null).voiceState)
        }
    }

    @Test fun `unreadable states are not reported as no service`() {
        assertEquals(SimServiceInfo(), SimServiceMapper.from(null, null, false))
        assertNull(SimServiceMapper.from(Int.MAX_VALUE, null, true).voiceState)
    }

    @Test fun `data registration remains independent of voice service`() {
        val service = SimServiceMapper.from(ServiceState.STATE_OUT_OF_SERVICE, true, true)
        assertEquals(SimServiceInfo("outOfService", true, true), service)
    }

    @Test fun `roaming is unknown without known registration`() {
        assertEquals(
            SimServiceInfo("emergencyOnly", false, null),
            SimServiceMapper.from(ServiceState.STATE_EMERGENCY_ONLY, false, false),
        )
        assertEquals(
            SimServiceInfo("inService", null, false),
            SimServiceMapper.from(ServiceState.STATE_IN_SERVICE, null, false),
        )
    }
}
