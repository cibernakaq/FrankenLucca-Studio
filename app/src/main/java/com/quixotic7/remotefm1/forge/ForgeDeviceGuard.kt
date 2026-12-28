// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Offline NPU Studio Forge — Thermal, RAM headroom, and playback auto-pause guards.
package com.quixotic7.remotefm1.forge

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

data class ForgeGuardStatus(
    val allowed: Boolean,
    val reason: String,
    val shouldPausePlayback: Boolean,
    val thermalStatus: Int,
    val availRamMb: Long,
)

object ForgeDeviceGuard {
    const val RAM_HEADROOM_MB = 512L
    const val AUTO_PAUSE_THRESHOLD_MB = 500
    const val THERMAL_SEVERE = 3 // PowerManager.THERMAL_STATUS_SEVERE

    fun evaluate(
        estimatedPeakRamMb: Int,
        thermalStatus: Int,
        availRamMb: Long,
    ): ForgeGuardStatus {
        if (thermalStatus >= THERMAL_SEVERE) {
            return ForgeGuardStatus(
                allowed = false,
                reason = "Device thermal status SEVERE ($thermalStatus) — cooling down",
                shouldPausePlayback = false,
                thermalStatus = thermalStatus,
                availRamMb = availRamMb,
            )
        }
        val requiredMb = estimatedPeakRamMb.toLong() + RAM_HEADROOM_MB
        if (availRamMb < requiredMb) {
            return ForgeGuardStatus(
                allowed = false,
                reason = "Insufficient RAM: ${availRamMb} MB free, need ${requiredMb} MB",
                shouldPausePlayback = false,
                thermalStatus = thermalStatus,
                availRamMb = availRamMb,
            )
        }
        val pause = estimatedPeakRamMb >= AUTO_PAUSE_THRESHOLD_MB
        return ForgeGuardStatus(
            allowed = true,
            reason = if (pause) "OK (auto-pausing audio for peak RAM)" else "OK",
            shouldPausePlayback = pause,
            thermalStatus = thermalStatus,
            availRamMb = availRamMb,
        )
    }

    fun checkDevice(ctx: Context, estimatedPeakRamMb: Int): ForgeGuardStatus {
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.currentThermalStatus ?: 0
            }.getOrDefault(0)
        } else 0
        val availMb = runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            mi.availMem / (1024L * 1024L)
        }.getOrDefault(2048L)
        return evaluate(estimatedPeakRamMb, thermal, availMb)
    }
}
