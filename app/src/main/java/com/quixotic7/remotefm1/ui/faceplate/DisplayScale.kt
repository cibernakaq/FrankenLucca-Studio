// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Settings-controlled display scale (1x..2x, default 1.50x) for 4:3 (480x360) cores and proportional bounding.
package com.quixotic7.remotefm1.ui.faceplate

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.min

/** Display scale presets for 4:3 (480x360) firmware screens, controlled from Settings. */
enum class DisplayScale(val raw: String, val label: String, val factor: Float) {
    X1_00("1.00", "1×", 1.00f),
    X1_25("1.25", "1.25×", 1.25f),
    X1_50("1.50", "1.50×", 1.50f),
    X1_75("1.75", "1.75×", 1.75f),
    X2_00("2.00", "2×", 2.00f);

    companion object {
        const val PREF_KEY = "rfm1.displayScale"
        val DEFAULT: DisplayScale = X1_50

        fun of(raw: String?): DisplayScale =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT

        fun load(prefs: SharedPreferences?): DisplayScale =
            of(prefs?.getString(PREF_KEY, null))

        fun save(prefs: SharedPreferences?, scale: DisplayScale) {
            prefs?.edit()?.putString(PREF_KEY, scale.raw)?.apply()
        }

        fun fitScaled43(availW: Float, availH: Float, baseW: Float, baseH: Float, scale: DisplayScale): PSize =
            com.quixotic7.remotefm1.ui.faceplate.fitScaled43(availW, availH, baseW, baseH, scale)
    }
}

/**
 * Computes desired `(baseW * scale.factor, baseH * scale.factor)` and proportionally clamps it
 * if needed so the returned size never exceeds `(availW, availH)` while preserving the 4:3 aspect.
 */
fun fitScaled43(availW: Float, availH: Float, baseW: Float, baseH: Float, scale: DisplayScale): PSize {
    if (availW <= 0f || availH <= 0f || baseW <= 0f || baseH <= 0f) return PSize(0f, 0f)
    val wantW = baseW * scale.factor
    val wantH = baseH * scale.factor
    if (wantW <= availW && wantH <= availH) return PSize(wantW, wantH)
    val wRatio = availW / wantW
    val hRatio = availH / wantH
    return if (wRatio <= hRatio) {
        PSize(availW, min(availH, availW * (baseH / baseW)))
    } else {
        PSize(min(availW, availH * (baseW / baseH)), availH)
    }
}

/** Observable state holder bridging Settings (`SheetPages`) and faceplate layout (`Faceplate`). */
object DisplayScaleStore {
    var current by mutableStateOf(DisplayScale.DEFAULT)
        private set
    private var loaded = false

    fun ensureLoaded(prefs: SharedPreferences?) {
        if (!loaded && prefs != null) {
            current = DisplayScale.load(prefs)
            loaded = true
        }
    }

    fun select(prefs: SharedPreferences?, scale: DisplayScale) {
        current = scale
        loaded = true
        DisplayScale.save(prefs, scale)
    }

    internal fun resetForTest() {
        current = DisplayScale.DEFAULT
        loaded = false
    }
}
