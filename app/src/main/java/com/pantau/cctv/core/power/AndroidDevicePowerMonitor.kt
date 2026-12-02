package com.pantau.cctv.core.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.pantau.cctv.core.AppLogger

/**
 * Connects Android lifecycle, screen, battery, and metered-network callbacks to [DevicePowerGuard].
 */
class AndroidDevicePowerMonitor(
    context: Context,
    private val powerGuard: DevicePowerGuard,
    private val logger: AppLogger
) {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var started = false

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            powerGuard.updateForeground(true)
        }

        override fun onStop(owner: LifecycleOwner) {
            powerGuard.updateForeground(false)
        }
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> powerGuard.updateScreenInteractive(true)
                Intent.ACTION_SCREEN_OFF -> powerGuard.updateScreenInteractive(false)
                Intent.ACTION_BATTERY_CHANGED -> applyBatteryIntent(intent)
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshNetworkState()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            refreshNetworkState(networkCapabilities)
        }

        override fun onLost(network: Network) {
            refreshNetworkState()
        }
    }

    fun start() {
        if (started) return
        started = true

        // Seed initial state from system services
        powerGuard.updateScreenInteractive(powerManager.isInteractive)
        refreshNetworkState()
        val initialBattery = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (initialBattery in 0..100) {
            powerGuard.updateBattery(initialBattery, batteryManager.isCharging)
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        val stickyBattery = ContextCompat.registerReceiver(
            appContext,
            powerReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        if (stickyBattery != null) {
            applyBatteryIntent(stickyBattery)
        }

        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
            logger.warn(TAG, "Failed registering default network callback", e)
        }
    }

    fun stop() {
        if (!started) return
        started = false
        ProcessLifecycleOwner.get().lifecycle.removeObserver(lifecycleObserver)
        try {
            appContext.unregisterReceiver(powerReceiver)
        } catch (e: IllegalArgumentException) {
            logger.warn(TAG, "Power receiver already unregistered", e)
        }
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (e: Exception) {
            logger.warn(TAG, "Network callback already unregistered", e)
        }
    }

    private fun applyBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (level >= 0 && scale > 0) {
            val percent = ((level * 100f) / scale).toInt()
            powerGuard.updateBattery(percent, isCharging)
        }
    }

    private fun refreshNetworkState(capabilities: NetworkCapabilities? = null) {
        val activeCaps = capabilities ?: connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
        val isMetered = connectivityManager.isActiveNetworkMetered
        val hasWifi = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        powerGuard.updateNetworkState(
            isMetered = isMetered,
            isUnmeteredWifi = hasWifi && !isMetered
        )
    }

    companion object {
        private const val TAG = "AndroidPowerMonitor"
    }
}
