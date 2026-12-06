// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Sources/RFMKit/Faceplate/Faceplate.swift (FaceplateUI, PanelChip) and
// ScreenProtector.swift (ScreenProtector)
// The faceplate's own state (the view, the deck, the knob set, the keybeds' scroll, the sheet, the display alone),
// the status chip, and the screen protector's one setting.
package com.quixotic7.remotefm1.ui.faceplate

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Display scale preference constants and safe reader for "rfm1.displayScale". */
object DisplayScalePrefs {
    const val KEY = "rfm1.displayScale"
    const val DEFAULT = 1.50f
    const val MIN = 1.00f
    const val MAX = 2.00f
    val PRESETS = listOf(1.00f, 1.25f, 1.50f, 1.75f, 2.00f)

    fun sanitize(value: Float): Float =
        if (value.isNaN() || value.isInfinite()) DEFAULT else value.coerceIn(MIN, MAX)

    fun read(prefs: SharedPreferences?): Float {
        if (prefs == null || !prefs.contains(KEY)) return DEFAULT
        val raw = try {
            prefs.getFloat(KEY, DEFAULT)
        } catch (_: ClassCastException) {
            prefs.getString(KEY, null)?.toFloatOrNull() ?: DEFAULT
        }
        return sanitize(raw)
    }
}

/** Felucca Unleashed real-time performance macro encoder specification (MIDI CC 56..63). */
data class MacroSpec(val index: Int, val label: String, val cc: Int, val defaultVal: Int = 64)

val WORKSTATION_MACROS: List<MacroSpec> = listOf(
    MacroSpec(0, "TIMB", 56, 64),
    MacroSpec(1, "ENV", 57, 64),
    MacroSpec(2, "FILT", 58, 64),
    MacroSpec(3, "CHAR", 59, 64),
    MacroSpec(4, "MOTN", 60, 64),
    MacroSpec(5, "SPAC", 61, 64),
    MacroSpec(6, "DRIV", 62, 64),
    MacroSpec(7, "PTCH", 63, 64),
)

class FaceplateUi {
    enum class Page(val raw: String) { FULL("full"), CONTROLS("controls"), SCREEN("screen");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }
    enum class Deck(val raw: String) { BUTTONS("buttons"), KEYS("keys");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }
    enum class KnobSet(val raw: String) { MAIN("main"), KN("kn");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }
    enum class KnobBank(val raw: String) { PANEL("panel"), MACROS("macros");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }

    var page by mutableStateOf(Page.FULL)
    var deck by mutableStateOf(Deck.BUTTONS)
    var knobSet by mutableStateOf(KnobSet.MAIN)
    var knobBank by mutableStateOf(KnobBank.PANEL)
    var displayScale by mutableFloatStateOf(DisplayScalePrefs.DEFAULT)
    val macroValues = mutableStateListOf(64, 64, 64, 64, 64, 64, 64, 64)
    var fullOffset by mutableFloatStateOf(-1f)     // the Full keybed's scroll (-1: its default)
    var deckOffset by mutableFloatStateOf(-1f)
    var stepNumbers by mutableStateOf(false)        // step numbers 1-16 on the naturals (Settings)
    var sheetOpen by mutableStateOf(false)
    var editorOpen by mutableStateOf(false)
    var expandedDisplay by mutableStateOf(true)     // Workstation Desktop keeps widescreen / 4:3 active; never resized on double-tap
    var firmwareName by mutableStateOf<String?>(null)   // the running firmware: the status row's word

    val word: String get() = word(firmwareName)

    /** Double-tap on the display is intentionally a no-op in Workstation Desktop mode (never resizes on double-tap). */
    @Suppress("UNUSED_PARAMETER")
    fun toggleExpandedDisplay(feed: PanelFeed) {
        // Scale is controlled solely via Settings ("rfm1.displayScale").
    }

    fun setMacroValue(index: Int, value: Int) {
        if (index in 0 until macroValues.size) {
            macroValues[index] = value.coerceIn(0, 127)
        }
    }

    /** the next or previous view (a sideways swipe: +1 / -1) */
    fun move(d: Int) {
        val i = page.ordinal + d
        if (i in Page.entries.indices) page = Page.entries[i]
    }

    companion object {
        /** the status row's word: the firmware's name in capitals, REMOTE FM1 without one */
        fun word(firmware: String?): String = firmware?.trim().orEmpty().let { if (it.isEmpty()) "REMOTE FM1" else it.uppercase() }
    }
}

/** knob fine-tuning sensitivity multiplier (Waldorf-inspired Normal / Fine / Super Fine) */
enum class KnobPrecision(val raw: String, val badge: String, val label: String, val scale: Float) {
    NORMAL("1x", "1x", "Normal (1×)", 1.0f),
    FINE("fine", "FINE", "Fine (0.25×)", 0.25f),
    SUPER_FINE("sfine", "SFINE", "Super Fine (0.10×)", 0.10f);

    fun next(): KnobPrecision = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(raw: String?): KnobPrecision = entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

/** the status chip: which way the FM-1 is played */
enum class PanelChip(val text: String) {
    EMULATOR("Emulator"), LINKED("FM-1 linked"), IN_USE("FM-1 in use"), SEARCHING("FM-1 searching")
}

/** whether the film is still on (default: on, as the FM-1 comes); remembered */
class ScreenProtector(private val prefs: SharedPreferences?) {
    var on by mutableStateOf(prefs?.getBoolean(KEY, true) ?: true)
        private set
    /** (screenshots) the film drawn this far folded at first */
    var startFold = 0f

    fun set(v: Boolean) {
        on = v
        prefs?.edit()?.putBoolean(KEY, v)?.apply()
    }

    companion object {
        const val KEY = "rfm1.screenProtector"
    }
}
