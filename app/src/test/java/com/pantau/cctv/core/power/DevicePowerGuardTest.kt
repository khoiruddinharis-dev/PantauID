package com.pantau.cctv.core.power

import com.pantau.cctv.core.AppLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class PowerTestLogger : AppLogger {
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}

class DevicePowerGuardTest {

    @Test
    fun pausesOnBackgroundScreenOffOrLowBatteryUnlessCharging() {
        val guard = DevicePowerGuard(logger = PowerTestLogger())
        assertTrue(guard.policyState.value.canHarvest)
        assertNull(guard.policyState.value.pauseReason)

        guard.updateForeground(false)
        assertFalse(guard.policyState.value.canHarvest)
        assertEquals(PowerPauseReason.BACKGROUND, guard.policyState.value.pauseReason)

        guard.updateForeground(true)
        guard.updateScreenInteractive(false)
        assertFalse(guard.policyState.value.canHarvest)
        assertEquals(PowerPauseReason.SCREEN_OFF, guard.policyState.value.pauseReason)

        guard.updateScreenInteractive(true)
        guard.updateBattery(percent = 19, isCharging = false)
        assertFalse(guard.policyState.value.canHarvest)
        assertEquals(PowerPauseReason.LOW_BATTERY, guard.policyState.value.pauseReason)

        // Charging overrides low battery restriction safely
        guard.updateBattery(percent = 15, isCharging = true)
        assertTrue(guard.policyState.value.canHarvest)
    }

    @Test
    fun meteredNetworkDoublesEffectiveTtl() {
        val guard = DevicePowerGuard(logger = PowerTestLogger())
        val baseTtl = 240_000L

        assertEquals(240_000L, guard.policyState.value.effectiveTtlMs(baseTtl))

        guard.updateMeteredNetwork(true)
        assertEquals(480_000L, guard.policyState.value.effectiveTtlMs(baseTtl))
    }
}
