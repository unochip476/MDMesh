package com.mdmesh.core.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [CheckInWorker.scheduleAfterCurrentOnce] against WorkManager's own unique-work rules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CheckInWorkerCoalesceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
    }

    @Test fun `lock task flipping again and again queues one check-in`() {
        repeat(5) { CheckInWorker.scheduleAfterCurrentOnce(context) } // waiting for a network: none has started

        val now = WorkManager.getInstance(context).getWorkInfosForUniqueWork("mdm-checkin-now").get()
        assertEquals(1, now.size)
    }
    @Test fun `SIM changes queue one pair independently of ordinary check-ins`() {
        repeat(5) { CheckInWorker.scheduleSimObservation(context) }
        CheckInWorker.scheduleNow(context)

        val manager = WorkManager.getInstance(context)
        val sim = manager.getWorkInfosForUniqueWork("mdm-checkin-sim").get()
        val now = manager.getWorkInfosForUniqueWork("mdm-checkin-now").get()
        assertEquals(2, sim.size)
        assertEquals(1, now.size)
    }
}
