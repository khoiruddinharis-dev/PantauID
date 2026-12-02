package com.pantau.cctv.core.power

import com.pantau.cctv.core.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PowerPauseReason {
    BACKGROUND,
    SCREEN_OFF,
    LOW_BATTERY,
    MANUAL_ONLY,
    WIFI_ONLY_REQUIRED
}

data class PowerPolicyState(
    val isForeground: Boolean = true,
    val isScreenInteractive: Boolean = true,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isMeteredNetwork: Boolean = false,
    val isUnmeteredWifi: Boolean = true,
    val wifiOnlyThumbnailsEnabled: Boolean = false,
    val pauseOnLowBatteryEnabled: Boolean = true,
    val conserveOnMeteredEnabled: Boolean = true,
    val manualOnlyMode: Boolean = false
) {
    val pauseReason: PowerPauseReason?
        get() = when {
            manualOnlyMode -> PowerPauseReason.MANUAL_ONLY
            !isForeground -> PowerPauseReason.BACKGROUND
            !isScreenInteractive -> PowerPauseReason.SCREEN_OFF
            pauseOnLowBatteryEnabled && batteryPercent < LOW_BATTERY_THRESHOLD && !isCharging ->
                PowerPauseReason.LOW_BATTERY
            wifiOnlyThumbnailsEnabled && !isUnmeteredWifi ->
                PowerPauseReason.WIFI_ONLY_REQUIRED
            else -> null
        }

    val canHarvest: Boolean
        get() = pauseReason == null

    fun effectiveTtlMs(baseTtlMs: Long): Long {
        val safeBase = baseTtlMs.coerceAtLeast(1_000L)
        return if (conserveOnMeteredEnabled && isMeteredNetwork) {
            safeBase * METERED_TTL_MULTIPLIER
        } else {
            safeBase
        }
    }

    companion object {
        const val LOW_BATTERY_THRESHOLD = 20
        const val METERED_TTL_MULTIPLIER = 2L
    }
}

/**
 * Pure state holder governing whether background thumbnail harvesting is permitted.
 */
class DevicePowerGuard(
    private val logger: AppLogger,
    initialState: PowerPolicyState = PowerPolicyState()
) {
    private val _policyState = MutableStateFlow(initialState)
    val policyState: StateFlow<PowerPolicyState> = _policyState.asStateFlow()

    fun updateForeground(isForeground: Boolean) {
        updateState { it.copy(isForeground = isForeground) }
    }

    fun updateScreenInteractive(isInteractive: Boolean) {
        updateState { it.copy(isScreenInteractive = isInteractive) }
    }

    fun updateBattery(percent: Int, isCharging: Boolean) {
        val clamped = percent.coerceIn(0, 100)
        updateState { it.copy(batteryPercent = clamped, isCharging = isCharging) }
    }

    fun updateMeteredNetwork(isMetered: Boolean) {
        updateState {
            it.copy(
                isMeteredNetwork = isMetered,
                isUnmeteredWifi = if (isMetered) false else it.isUnmeteredWifi
            )
        }
    }

    fun updateNetworkState(isMetered: Boolean, isUnmeteredWifi: Boolean) {
        updateState { it.copy(isMeteredNetwork = isMetered, isUnmeteredWifi = isUnmeteredWifi) }
    }

    fun updateSettingsPolicy(
        pauseOnLowBattery: Boolean,
        conserveOnMetered: Boolean,
        manualOnlyMode: Boolean,
        wifiOnlyThumbnails: Boolean = false
    ) {
        updateState {
            it.copy(
                pauseOnLowBatteryEnabled = pauseOnLowBattery,
                conserveOnMeteredEnabled = conserveOnMetered,
                manualOnlyMode = manualOnlyMode,
                wifiOnlyThumbnailsEnabled = wifiOnlyThumbnails
            )
        }
    }

    private inline fun updateState(transform: (PowerPolicyState) -> PowerPolicyState) {
        var changed = false
        var nextSnapshot: PowerPolicyState? = null
        _policyState.update { prev ->
            val next = transform(prev)
            changed = next != prev
            nextSnapshot = next
            next
        }
        if (changed) {
            nextSnapshot?.let { snap ->
                logger.info(
                    TAG,
                    "PowerPolicy updated: canHarvest=${snap.canHarvest}, reason=${snap.pauseReason}, " +
                        "battery=${snap.batteryPercent}% (charging=${snap.isCharging}), metered=${snap.isMeteredNetwork}"
                )
            }
        }
    }

    companion object {
        private const val TAG = "DevicePowerGuard"
    }
}
