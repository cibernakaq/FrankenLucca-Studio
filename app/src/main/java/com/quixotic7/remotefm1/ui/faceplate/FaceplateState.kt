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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class FaceplateUi {
    enum class Page(val raw: String) { FULL("full"), CONTROLS("controls"), SCREEN("screen");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }
    enum class Deck(val raw: String) { BUTTONS("buttons"), KEYS("keys");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }
    enum class KnobSet(val raw: String) { MAIN("main"), KN("kn");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }

    var page by mutableStateOf(Page.FULL)
    var deck by mutableStateOf(Deck.BUTTONS)
    var knobSet by mutableStateOf(KnobSet.MAIN)
    var fullOffset by mutableFloatStateOf(-1f)     // the Full keybed's scroll (-1: its default)
    var deckOffset by mutableFloatStateOf(-1f)
    var stepNumbers by mutableStateOf(false)        // step numbers 1-16 on the naturals (Settings)
    var sheetOpen by mutableStateOf(false)
    var editorOpen by mutableStateOf(false)
    var expandedDisplay by mutableStateOf(false)    // inline expanded screen inside the faceplate (4:3 480x360 or fb1 widescreen)
    var firmwareName by mutableStateOf<String?>(null)   // the running firmware: the status row's word

    val word: String get() = word(firmwareName)

    /** toggles inline expanded display inside the faceplate without entering fullscreen; 4:3 cores keep 480x360 */
    fun toggleExpandedDisplay(feed: PanelFeed) {
        val next = !expandedDisplay
        expandedDisplay = next
        if (feed.supportsFb1) {
            val caps = feed.fbCaps
            val is43 = (caps != null && caps[1] >= 360) || (feed.displayWidth == 480 && feed.displayHeight > 280)
            if (is43) {
                feed.fbResize(com.quixotic7.remotefm1.RfmEngine.FB1_WIDE_W, com.quixotic7.remotefm1.RfmEngine.FB1_WIDE_H)
            } else {
                feed.fbResize(
                    if (next) com.quixotic7.remotefm1.RfmEngine.FB1_WIDE_W else 240,
                    if (next) (caps?.getOrNull(1)?.coerceAtMost(com.quixotic7.remotefm1.RfmEngine.FB1_MAX_H) ?: 272) else 240,
                )
            }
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
