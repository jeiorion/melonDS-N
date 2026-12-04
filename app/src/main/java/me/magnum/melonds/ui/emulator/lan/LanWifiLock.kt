package me.magnum.melonds.ui.emulator.lan

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import me.magnum.melonds.MelonLan

/**
 * Keeps Wi-Fi in low-latency mode while a LAN session is active. By default Android puts the Wi-Fi radio to sleep
 * between packets (power save), which adds tens or hundreds of milliseconds of latency: far more than the emulated
 * DS wireless protocol tolerates. The low-latency mode (Android 10+) only applies while the app is in the foreground
 * with the screen on, which is when the emulator runs anyway.
 */
class LanWifiLock(context: Context) {
    private val wifiLock: WifiManager.WifiLock? = try {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiManager.createWifiLock(mode, "melonDS:LAN").apply { setReferenceCounted(false) }
    } catch (e: Exception) {
        null
    }

    /**
     * Acquires the lock if a LAN session is active, releases it otherwise.
     */
    fun update() {
        val lock = wifiLock ?: return
        try {
            if (MelonLan.isSessionActive()) {
                if (!lock.isHeld) lock.acquire()
            } else {
                if (lock.isHeld) lock.release()
            }
        } catch (e: Exception) {
            // Never let the Wi-Fi lock break the emulator
        }
    }

    fun release() {
        val lock = wifiLock ?: return
        try {
            if (lock.isHeld) lock.release()
        } catch (e: Exception) {
            // Ignore
        }
    }
}
