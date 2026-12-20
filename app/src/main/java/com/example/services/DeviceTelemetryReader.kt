package com.example.services

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.util.Locale

data class DeviceTelemetrySnapshot(
    val batteryPct: Int,
    val isCharging: Boolean,
    val networkLabel: String,
    val freeStorageGb: Double,
    val totalStorageGb: Double,
    val deviceLabel: String,
    val androidVersion: String
) {
    fun toCompactLine(): String =
        "Battery ${if (batteryPct >= 0) "$batteryPct%" else "N/A"}" +
            (if (isCharging) " (Charging)" else "") +
            " • $networkLabel • ${String.format(Locale.US, "%.1f", freeStorageGb)} GB free"
}

/**
 * Reads genuine on-device Android telemetry using standard system services without extra runtime permissions.
 */
object DeviceTelemetryReader {

    fun capture(context: Context): DeviceTelemetrySnapshot {
        val (batteryPct, charging) = readBattery(context)
        val network = readNetworkLabel(context)
        val (freeGb, totalGb) = readStorageGb()
        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        val device = listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Android Device" }
        val androidVer = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}"
        return DeviceTelemetrySnapshot(
            batteryPct = batteryPct,
            isCharging = charging,
            networkLabel = network,
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            deviceLabel = device,
            androidVersion = androidVer
        )
    }

    private fun readBattery(context: Context): Pair<Int, Boolean> {
        return runCatching {
            val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
            }
            val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            pct to charging
        }.getOrDefault(-1 to false)
    }

    private fun readNetworkLabel(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "Network Unknown"
            val active = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(active) ?: return "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Online"
            }
        }.getOrDefault("Offline")
    }

    private fun readStorageGb(): Pair<Double, Double> {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeBytes = stat.availableBytes.toDouble()
            val totalBytes = stat.totalBytes.toDouble()
            val gb = 1024.0 * 1024.0 * 1024.0
            (freeBytes / gb) to (totalBytes / gb)
        }.getOrDefault(0.0 to 0.0)
    }

    fun formatDailyBriefing(
        telemetry: DeviceTelemetrySnapshot,
        agentName: String,
        providerName: String,
        memoryCount: Int,
        cachedRunsCount: Int,
        accessibilityConnected: Boolean
    ): String = buildString {
        appendLine("IRONMAN Live System Briefing")
        appendLine("• Device: ${telemetry.deviceLabel} (${telemetry.androidVersion})")
        appendLine("• Power & Net: ${telemetry.toCompactLine()}")
        appendLine("• Active Brain: $agentName via $providerName")
        appendLine("• Control Service: ${if (accessibilityConnected) "Connected" else "Standby"}")
        append("• Knowledge: $memoryCount memory note(s), $cachedRunsCount cached autonomous run(s)")
    }
}
