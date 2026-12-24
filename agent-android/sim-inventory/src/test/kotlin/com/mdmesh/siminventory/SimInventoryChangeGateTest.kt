package com.mdmesh.siminventory

import com.mdmesh.core.telemetry.SimInventoryObservation
import com.mdmesh.proto.SimSubscriptionInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimInventoryChangeGateTest {
    private val gate = SimInventoryChangeGate()

    private fun observation(vararg ids: String, complete: Boolean = true) =
        SimInventoryObservation(ids.map { SimSubscriptionInfo(iccid = it) }, complete)

    @Test fun `initial inventory and membership changes request a pair`() {
        val empty = observation()
        val one = observation("123")
        assertTrue(gate.needsCheckIn(empty))
        gate.recordScheduled(empty)
        assertFalse(gate.needsCheckIn(empty))
        assertTrue(gate.needsCheckIn(one))
        gate.recordScheduled(one)
        assertFalse(gate.needsCheckIn(one))
        assertTrue(gate.needsCheckIn(empty))
    }

    @Test fun `unknown inventory is not interpreted as removal`() {
        val one = observation("123")
        gate.recordScheduled(one)
        val unknown = observation(complete = false)
        assertTrue(gate.needsCheckIn(unknown))
        gate.recordScheduled(unknown)
        assertFalse(gate.needsCheckIn(unknown))
        assertTrue(gate.needsCheckIn(one))
        assertTrue(gate.needsCheckIn(observation()))
    }

    @Test fun `order and duplicate callbacks do not request another pair`() {
        gate.recordScheduled(observation("123", "456"))
        assertFalse(gate.needsCheckIn(observation("456", "123", "456")))
        assertTrue(gate.needsCheckIn(observation("123", "789")))
    }

    @Test fun `failed scheduling does not consume the change`() {
        val one = observation("123")
        assertTrue(gate.needsCheckIn(one))
        assertTrue(gate.needsCheckIn(one))
    }
}
