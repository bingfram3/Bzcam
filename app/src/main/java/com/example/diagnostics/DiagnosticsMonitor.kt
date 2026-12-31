package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.model.PerformanceProfile
import com.example.model.PerformanceTelemetry

/**
 * Monitors real device memory, battery temperature, thermal throttling status,
 * camera open/capture/processing latencies, and computes an adaptive performance profile.
 */
class DiagnosticsMonitor(private val context: Context) {

    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    fun snapshot(
        current: PerformanceTelemetry,
        glVersion: String = current.glVersion
    ): PerformanceTelemetry {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else current.batteryPercent
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val batteryTempC = tempTenths / 10f

        val thermalLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            powerManager.currentThermalStatus
        } else {
            if (batteryTempC >= 43f) 3 else if (batteryTempC >= 39f) 2 else if (batteryTempC >= 36f) 1 else 0
        }

        val thermalLabel = when (thermalLevel) {
            0 -> "Nominal"
            1 -> "Light"
            2 -> "Moderate"
            3 -> "Severe"
            4 -> "Critical"
            else -> "Elevated"
        }

        val isLowRam = availMb < 650L
        val throttled = thermalLevel >= 2 || isLowRam
        val profile = when {
            thermalLevel >= 3 || availMb < 450L -> PerformanceProfile.THERMAL_SAFE
            thermalLevel >= 1 || availMb < 900L -> PerformanceProfile.BALANCED
            else -> PerformanceProfile.MAX_QUALITY
        }

        return current.copy(
            usedRamMb = usedMb,
            totalRamMb = totalMb,
            thermalStatusLabel = thermalLabel,
            thermalLevel = thermalLevel,
            batteryPercent = batteryPct,
            batteryTempC = batteryTempC,
            glVersion = glVersion,
            activeProfile = profile,
            isThermalThrottled = throttled
        )
    }

    /**
     * Scales requested burst frame count based on thermal/RAM headroom, or honors
     * the full requested count (up to 12) when [maxQualityOverride] is enabled.
     */
    fun safeBurstFrames(
        requested: Int,
        telemetry: PerformanceTelemetry,
        maxQualityOverride: Boolean = false
    ): Int {
        if (maxQualityOverride) return requested.coerceIn(1, 12)
        return when (telemetry.activeProfile) {
            PerformanceProfile.MAX_QUALITY -> requested.coerceIn(1, 12)
            PerformanceProfile.BALANCED -> requested.coerceIn(1, 6)
            PerformanceProfile.THERMAL_SAFE -> requested.coerceIn(1, 2)
        }
    }

    /**
     * Caps burst count to keep allocated ARGB burst buffers well below remaining JVM heap.
     */
    fun maxSafeHeapBurstFrames(
        frameWidth: Int,
        frameHeight: Int,
        requested: Int
    ): Int {
        val rt = Runtime.getRuntime()
        val usedHeap = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val remainingHeap = (rt.maxMemory() - usedHeap).coerceAtLeast(32L * 1024L * 1024L)
        val bytesPerFrame = (frameWidth.toLong().coerceAtLeast(640L) * frameHeight.toLong().coerceAtLeast(480L) * 4L)
        // Reserve ~55% of remaining heap for processing/Bitmap intermediates
        val budget = (remainingHeap * 0.45).toLong()
        val maxFrames = (budget / bytesPerFrame).toInt().coerceIn(1, 12)
        return requested.coerceIn(1, maxFrames)
    }
}
