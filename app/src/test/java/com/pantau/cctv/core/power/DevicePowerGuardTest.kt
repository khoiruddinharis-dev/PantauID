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

    @Test
    fun wifiOnlyThumbnailsPausesOnCellularAndHotspotAndAllowsUnmeteredWifi() {
        val guard = DevicePowerGuard(logger = PowerTestLogger())

        // Default wifiOnlyThumbnails=false keeps legacy 2x TTL behavior on metered networks
        guard.updateNetworkState(isMetered = true, isUnmeteredWifi = false)
        assertTrue(guard.policyState.value.canHarvest)
        assertEquals(480_000L, guard.policyState.value.effectiveTtlMs(240_000L))

        // Enabling Wi-Fi only on metered hotspot/Wi-Fi immediately pauses with WIFI_ONLY_REQUIRED
        guard.updateSettingsPolicy(
            pauseOnLowBattery = true,
            conserveOnMetered = true,
            manualOnlyMode = false,
            wifiOnlyThumbnails = true
        )
        assertFalse(guard.policyState.value.canHarvest)
        assertEquals(PowerPauseReason.WIFI_ONLY_REQUIRED, guard.policyState.value.pauseReason)

        // Cellular (unmetered flag false, non-Wi-Fi) also pauses under Wi-Fi only mode
        guard.updateNetworkState(isMetered = false, isUnmeteredWifi = false)
        assertFalse(guard.policyState.value.canHarvest)
        assertEquals(PowerPauseReason.WIFI_ONLY_REQUIRED, guard.policyState.value.pauseReason)

        // Switching to standard unmetered Wi-Fi resumes harvesting normally
        guard.updateNetworkState(isMetered = false, isUnmeteredWifi = true)
        assertTrue(guard.policyState.value.canHarvest)
        assertNull(guard.policyState.value.pauseReason)
    }
}
