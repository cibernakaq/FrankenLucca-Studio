// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation keybed mode & horizontal zoom settings persisted to SharedPreferences ("rfm1").
package com.quixotic7.remotefm1.ui.faceplate

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Workstation keybed mode: Compact Test (default for external controller use) vs Dual-Row 8-Octave keyboard. */
enum class HostKeybedMode(val raw: String, val label: String) {
    COMPACT_TEST("compact", "Compact Test"),
    DUAL_ROW_8OCT("dual8", "2-Row 8-Oct");

    companion object {
        const val PREF_KEY = "rfm1.keybedMode"
        val DEFAULT: HostKeybedMode = COMPACT_TEST

        fun of(raw: String?): HostKeybedMode =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT

        fun load(prefs: SharedPreferences?): HostKeybedMode =
            of(prefs?.getString(PREF_KEY, null))

        fun save(prefs: SharedPreferences?, mode: HostKeybedMode) {
            prefs?.edit()?.putString(PREF_KEY, mode.raw)?.apply()
        }
    }
}

/** Horizontal zoom preference (visible natural keys per row: 8..28) persisted under "rfm1.keybedZoom". */
object KeybedZoomPrefs {
    const val KEY = "rfm1.keybedZoom"
    const val MIN = 8
    const val MAX = 28
    const val STEP = 2
    const val DEFAULT_TABLET = 15
    const val DEFAULT_PHONE = 10

    fun defaultFor(tablet: Boolean): Int = if (tablet) DEFAULT_TABLET else DEFAULT_PHONE

    fun sanitize(value: Int, fallback: Int = DEFAULT_TABLET): Int =
        if (value <= 0) fallback.coerceIn(MIN, MAX) else value.coerceIn(MIN, MAX)

    fun stepBy(current: Int, delta: Int): Int =
        (current + delta).coerceIn(MIN, MAX)

    fun read(prefs: SharedPreferences?, tablet: Boolean = true): Int {
        val def = defaultFor(tablet)
        if (prefs == null || !prefs.contains(KEY)) return def
        val raw = try {
            prefs.getInt(KEY, def)
        } catch (_: ClassCastException) {
            prefs.getString(KEY, null)?.toIntOrNull() ?: def
        }
        return sanitize(raw, def)
    }

    fun write(prefs: SharedPreferences?, value: Int) {
        prefs?.edit()?.putInt(KEY, value.coerceIn(MIN, MAX))?.apply()
    }
}

/** Observable state holder bridging Settings (`SheetPages`) and Workstation faceplate (`Faceplate`). */
object KeybedSettingsStore {
    var mode by mutableStateOf(HostKeybedMode.DEFAULT)
        private set
    var visibleNaturalsPerRow by mutableIntStateOf(KeybedZoomPrefs.DEFAULT_TABLET)
        private set
    private var loaded = false

    fun ensureLoaded(prefs: SharedPreferences?, isTablet: Boolean = true) {
        if (!loaded) {
            if (prefs != null) {
                reload(prefs, isTablet)
                loaded = true
            } else {
                visibleNaturalsPerRow = KeybedZoomPrefs.defaultFor(isTablet)
            }
        }
    }

    fun reload(prefs: SharedPreferences?, isTablet: Boolean = true) {
        if (prefs == null) return
        mode = HostKeybedMode.load(prefs)
        visibleNaturalsPerRow = KeybedZoomPrefs.read(prefs, tablet = isTablet)
        loaded = true
    }

    fun selectMode(prefs: SharedPreferences?, next: HostKeybedMode) {
        mode = next
        loaded = true
        HostKeybedMode.save(prefs, next)
    }

    fun setZoom(prefs: SharedPreferences?, count: Int) {
        val clamped = count.coerceIn(KeybedZoomPrefs.MIN, KeybedZoomPrefs.MAX)
        visibleNaturalsPerRow = clamped
        loaded = true
        KeybedZoomPrefs.write(prefs, clamped)
    }

    internal fun resetForTest(isTablet: Boolean = true) {
        mode = HostKeybedMode.DEFAULT
        visibleNaturalsPerRow = KeybedZoomPrefs.defaultFor(isTablet)
        loaded = false
    }
}
