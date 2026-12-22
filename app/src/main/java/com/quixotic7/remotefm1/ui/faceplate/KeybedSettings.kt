// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation keybed mode & horizontal zoom settings persisted to SharedPreferences ("rfm1").
package com.quixotic7.remotefm1.ui.faceplate

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.Theme
import kotlin.math.hypot
import kotlin.math.min

/** Workstation bottom surface mode: Compact Test (default), Dual-Row 8-Octave, 4×4 RGB Pads, 16-Step Skiff, or XYZ 3D Pad. */
enum class HostKeybedMode(val raw: String, val label: String) {
    COMPACT_TEST("compact", "Compact Test"),
    DUAL_ROW_8OCT("dual8", "2-Row 8-Oct"),
    PERF_PADS_4X4("pads4x4", "4×4 RGB Pads"),
    STEP_STRIP_16("skiff16", "16-Step Skiff"),
    ISOMORPHIC("iso", "Isomorphic"),
    XYZ_3D("xyz3d", "XYZ 3D Pad");

    val isKeyboard: Boolean
        get() = this == COMPACT_TEST || this == DUAL_ROW_8OCT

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
    const val DEFAULT_TABLET = 14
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

/** Independent per-row octave offsets (-4..+4) for DUAL_ROW_8OCT (0/0 = contiguous zero-overlap rows). */
object KeybedRowOctavePrefs {
    const val TOP_KEY = "rfm1.keybedTopOct"
    const val BOT_KEY = "rfm1.keybedBotOct"
    const val MIN = -4
    const val MAX = 4

    fun readTop(prefs: SharedPreferences?): Int =
        (prefs?.getInt(TOP_KEY, 0) ?: 0).coerceIn(MIN, MAX)

    fun readBottom(prefs: SharedPreferences?): Int =
        (prefs?.getInt(BOT_KEY, 0) ?: 0).coerceIn(MIN, MAX)

    fun writeTop(prefs: SharedPreferences?, value: Int) {
        prefs?.edit()?.putInt(TOP_KEY, value.coerceIn(MIN, MAX))?.apply()
    }

    fun writeBottom(prefs: SharedPreferences?, value: Int) {
        prefs?.edit()?.putInt(BOT_KEY, value.coerceIn(MIN, MAX))?.apply()
    }
}

/** Expressive Y-slide & touch pressure aftertouch preference persisted under "rfm1.keybedAftertouch". */
object KeybedAftertouchPrefs {
    const val KEY = "rfm1.keybedAftertouch"

    fun read(prefs: SharedPreferences?): Boolean =
        prefs?.getBoolean(KEY, true) ?: true

    fun write(prefs: SharedPreferences?, enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY, enabled)?.apply()
    }
}

/** Pure-Kotlin color palette for rendering physical-inspired synthesizer keys. */
data class KeybedPalette(
    val wellBg: Rgb,
    val railColor: Rgb,
    val railShadow: Rgb,
    val whiteTop: Rgb,
    val whiteBottom: Rgb,
    val whiteLip: Rgb,
    val whiteBorder: Rgb,
    val whiteLabel: Rgb,
    val whitePressedTop: Rgb,
    val whitePressedBottom: Rgb,
    val blackTop: Rgb,
    val blackBottom: Rgb,
    val blackBevel: Rgb,
    val blackHighlight: Rgb,
    val blackLabel: Rgb,
    val blackPressedTop: Rgb,
    val blackPressedBottom: Rgb,
    val activeGlow: Rgb,
)

/** Independent visual theme for the Workstation synthesizer keybed. */
enum class KeybedTheme(val raw: String, val label: String) {
    CLASSIC_IVORY("ivory", "Classic Ivory"),
    MATCH_CHASSIS("chassis", "Match Chassis"),
    DARK_SYNTH("obsidian", "Dark Obsidian"),
    WARM_AMBER("amber", "Warm Amber"),
    HIGH_CONTRAST("hc", "High Contrast");

    /** Resolves the keybed surface, rail, bevel, label, and glow colors for [chassis]. */
    fun paletteFor(chassis: Theme): KeybedPalette = when (this) {
        CLASSIC_IVORY -> KeybedPalette(
            wellBg = rgb("#181412"),
            railColor = rgb("#8B1E2B"),
            railShadow = rgb("#100B09"),
            whiteTop = rgb("#FAF6EE"),
            whiteBottom = rgb("#EFE8D8"),
            whiteLip = rgb("#C9BFA9"),
            whiteBorder = rgb("#B8AE98"),
            whiteLabel = rgb("#4A4338"),
            whitePressedTop = rgb("#EDE3CE"),
            whitePressedBottom = rgb("#FBE4BF"),
            blackTop = rgb("#2B2928"),
            blackBottom = rgb("#151413"),
            blackBevel = rgb("#090808"),
            blackHighlight = rgb("#5A5550"),
            blackLabel = rgb("#EAE2D3"),
            blackPressedTop = rgb("#403932"),
            blackPressedBottom = rgb("#26211B"),
            activeGlow = rgb("#E86E2A"),
        )
        MATCH_CHASSIS -> matchChassisPalette(chassis)
        DARK_SYNTH -> KeybedPalette(
            wellBg = rgb("#0A0D12"),
            railColor = rgb("#145E63"),
            railShadow = rgb("#06080B"),
            whiteTop = rgb("#3A4252"),
            whiteBottom = rgb("#2C3340"),
            whiteLip = rgb("#1B2029"),
            whiteBorder = rgb("#4A5366"),
            whiteLabel = rgb("#DCE4F0"),
            whitePressedTop = rgb("#374C57"),
            whitePressedBottom = rgb("#26444D"),
            blackTop = rgb("#14171D"),
            blackBottom = rgb("#080A0E"),
            blackBevel = rgb("#030406"),
            blackHighlight = rgb("#4E5A70"),
            blackLabel = rgb("#E2E8F0"),
            blackPressedTop = rgb("#1F353D"),
            blackPressedBottom = rgb("#12242B"),
            activeGlow = rgb("#2DD4BF"),
        )
        WARM_AMBER -> KeybedPalette(
            wellBg = rgb("#1A120C"),
            railColor = rgb("#C66A14"),
            railShadow = rgb("#120C07"),
            whiteTop = rgb("#FBF2DF"),
            whiteBottom = rgb("#EFE0C3"),
            whiteLip = rgb("#C9B28B"),
            whiteBorder = rgb("#B49B74"),
            whiteLabel = rgb("#4D351E"),
            whitePressedTop = rgb("#F3DFBA"),
            whitePressedBottom = rgb("#FFE1A3"),
            blackTop = rgb("#4B2E1B"),
            blackBottom = rgb("#2C190D"),
            blackBevel = rgb("#180D06"),
            blackHighlight = rgb("#7A4F32"),
            blackLabel = rgb("#F7E8CE"),
            blackPressedTop = rgb("#684127"),
            blackPressedBottom = rgb("#432715"),
            activeGlow = rgb("#F59E0B"),
        )
        HIGH_CONTRAST -> KeybedPalette(
            wellBg = rgb("#000000"),
            railColor = rgb("#B91C1C"),
            railShadow = rgb("#000000"),
            whiteTop = rgb("#FFFFFF"),
            whiteBottom = rgb("#F4F4F4"),
            whiteLip = rgb("#BDBDBD"),
            whiteBorder = rgb("#1A1A1A"),
            whiteLabel = rgb("#000000"),
            whitePressedTop = rgb("#FFF3A1"),
            whitePressedBottom = rgb("#FFE066"),
            blackTop = rgb("#1E1E1E"),
            blackBottom = rgb("#000000"),
            blackBevel = rgb("#000000"),
            blackHighlight = rgb("#A3A3A3"),
            blackLabel = rgb("#FFFFFF"),
            blackPressedTop = rgb("#4A4A4A"),
            blackPressedBottom = rgb("#262626"),
            activeGlow = rgb("#FFD600"),
        )
    }

    companion object {
        const val PREF_KEY = "rfm1.keybedTheme"
        val DEFAULT: KeybedTheme = CLASSIC_IVORY

        fun of(raw: String?): KeybedTheme =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT

        fun load(prefs: SharedPreferences?): KeybedTheme =
            of(prefs?.getString(PREF_KEY, null))

        fun save(prefs: SharedPreferences?, theme: KeybedTheme) {
            prefs?.edit()?.putString(PREF_KEY, theme.raw)?.apply()
        }

        private fun rgb(hex: String): Rgb = Rgb.hex(hex)!!

        private fun matchChassisPalette(chassis: Theme): KeybedPalette {
            val bodyLab = chassis.body.lab
            val keyLab = chassis.key.lab
            val ledLab = chassis.led.lab
            val wellBg = chassis.bed.lightness(-12.0)
            val railSrc = if (hypot(bodyLab.a, bodyLab.b) > 12.0) bodyLab else ledLab
            val whiteTop = Rgb.fromLab(92.0, bodyLab.a * 0.18, bodyLab.b * 0.18)
            val whiteBottom = Rgb.fromLab(86.0, bodyLab.a * 0.24, bodyLab.b * 0.24)
            val activeGlow = if (chassis.led.contrast(whiteBottom) < 2.2) {
                Rgb.fromLab(min(ledLab.l, 58.0), ledLab.a * 1.15, ledLab.b * 1.15)
            } else {
                chassis.led
            }
            return KeybedPalette(
                wellBg = wellBg,
                railColor = Rgb.fromLab(34.0, railSrc.a * 0.85, railSrc.b * 0.85),
                railShadow = wellBg.lightness(-8.0),
                whiteTop = whiteTop,
                whiteBottom = whiteBottom,
                whiteLip = Rgb.fromLab(69.0, bodyLab.a * 0.30, bodyLab.b * 0.30),
                whiteBorder = Rgb.fromLab(56.0, bodyLab.a * 0.28, bodyLab.b * 0.28),
                whiteLabel = Rgb.fromLab(24.0, bodyLab.a * 0.22, bodyLab.b * 0.22),
                whitePressedTop = Rgb.fromLab(84.0, bodyLab.a * 0.20 + ledLab.a * 0.30, bodyLab.b * 0.20 + ledLab.b * 0.30),
                whitePressedBottom = Rgb.fromLab(78.0, bodyLab.a * 0.20 + ledLab.a * 0.45, bodyLab.b * 0.20 + ledLab.b * 0.45),
                blackTop = Rgb.fromLab(24.0, keyLab.a * 0.42, keyLab.b * 0.42),
                blackBottom = Rgb.fromLab(13.0, keyLab.a * 0.38, keyLab.b * 0.38),
                blackBevel = Rgb.fromLab(6.0, keyLab.a * 0.28, keyLab.b * 0.28),
                blackHighlight = Rgb.fromLab(40.0, keyLab.a * 0.45, keyLab.b * 0.45),
                blackLabel = Theme.NEAR_WHITE,
                blackPressedTop = Rgb.fromLab(32.0, keyLab.a * 0.35 + ledLab.a * 0.35, keyLab.b * 0.35 + ledLab.b * 0.35),
                blackPressedBottom = Rgb.fromLab(20.0, keyLab.a * 0.35 + ledLab.a * 0.40, keyLab.b * 0.35 + ledLab.b * 0.40),
                activeGlow = activeGlow,
            )
        }
    }
}

/** Observable state holder for [KeybedTheme] persisted under "rfm1.keybedTheme". */
object KeybedThemeStore {
    var current by mutableStateOf(KeybedTheme.DEFAULT)
        private set
    private var loaded = false

    fun ensureLoaded(prefs: SharedPreferences?) {
        if (!loaded && prefs != null) {
            reload(prefs)
        }
    }

    fun reload(prefs: SharedPreferences?) {
        if (prefs == null) return
        current = KeybedTheme.load(prefs)
        loaded = true
    }

    fun select(prefs: SharedPreferences?, theme: KeybedTheme) {
        current = theme
        loaded = true
        KeybedTheme.save(prefs, theme)
    }

    internal fun resetForTest() {
        current = KeybedTheme.DEFAULT
        loaded = false
    }
}

/** Observable state holder bridging Settings (`SheetPages`) and Workstation faceplate (`Faceplate`). */
object KeybedSettingsStore {
    const val ALWAYS_SHOW_RIBBON_PREF_KEY = "rfm1.alwaysShowRibbon"

    var mode by mutableStateOf(HostKeybedMode.DEFAULT)
        private set
    var visibleNaturalsPerRow by mutableIntStateOf(KeybedZoomPrefs.DEFAULT_TABLET)
        private set
    var alwaysShowRibbon by mutableStateOf(false)
        private set
    var topRowOctOffset by mutableIntStateOf(0)
        private set
    var bottomRowOctOffset by mutableIntStateOf(0)
        private set
    private var loaded = false

    fun ensureLoaded(prefs: SharedPreferences?, isTablet: Boolean = true) {
        KeybedThemeStore.ensureLoaded(prefs)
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
        alwaysShowRibbon = prefs.getBoolean(ALWAYS_SHOW_RIBBON_PREF_KEY, false)
        topRowOctOffset = KeybedRowOctavePrefs.readTop(prefs)
        bottomRowOctOffset = KeybedRowOctavePrefs.readBottom(prefs)
        KeybedThemeStore.reload(prefs)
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

    fun setAlwaysShowRibbon(prefs: SharedPreferences?, alwaysShow: Boolean) {
        alwaysShowRibbon = alwaysShow
        loaded = true
        prefs?.edit()?.putBoolean(ALWAYS_SHOW_RIBBON_PREF_KEY, alwaysShow)?.apply()
    }

    fun setTopRowOctOffset(prefs: SharedPreferences?, offset: Int) {
        val clamped = offset.coerceIn(KeybedRowOctavePrefs.MIN, KeybedRowOctavePrefs.MAX)
        topRowOctOffset = clamped
        loaded = true
        KeybedRowOctavePrefs.writeTop(prefs, clamped)
    }

    fun setBottomRowOctOffset(prefs: SharedPreferences?, offset: Int) {
        val clamped = offset.coerceIn(KeybedRowOctavePrefs.MIN, KeybedRowOctavePrefs.MAX)
        bottomRowOctOffset = clamped
        loaded = true
        KeybedRowOctavePrefs.writeBottom(prefs, clamped)
    }

    internal fun resetForTest(isTablet: Boolean = true) {
        mode = HostKeybedMode.DEFAULT
        visibleNaturalsPerRow = KeybedZoomPrefs.defaultFor(isTablet)
        alwaysShowRibbon = false
        topRowOctOffset = 0
        bottomRowOctOffset = 0
        KeybedThemeStore.resetForTest()
        loaded = false
    }
}
