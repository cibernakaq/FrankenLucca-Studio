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
import androidx.compose.runtime.mutableIntStateOf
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

/**
 * Workstation control-panel SysEx builder (`F0 7D 46 4C 63 70 <subop> ... F7`) matching Carril 2A:
 *   0 = Row 2 knob (K5..K8 -> [ARP]+K1..4): `<k 0..3> <delta+64>`
 *   1 = Engine prev/next: `<dir+64>` (63 = prev -1, 65 = next +1)
 *   2 = Engine set by id: `<engineId 0..56>`
 *   3 = Part select T1..T4: `<part 0..3>`
 *   4 = Arp Latch: `<mode>` (0 = off, 1 = on, 2 = toggle)
 *   5 = Mutate / Undo: `<op>` (0 = mutate, 1 = undo)
 *   6 = Tap Tempo: `<arg>` (1)
 */
object WorkstationSysEx {
    const val SYSEX_START: Byte = 0xF0.toByte()
    const val SYSEX_END: Byte = 0xF7.toByte()
    const val ID_NON_COMMERCIAL: Byte = 0x7D
    const val HDR_F: Byte = 0x46 // 'F'
    const val HDR_L: Byte = 0x4C // 'L'
    const val CMD_C: Byte = 0x63 // 'c'
    const val CMD_P: Byte = 0x70 // 'p'

    const val SUBOP_KNOB_ROW2 = 0
    const val SUBOP_ENGINE_STEP = 1
    const val SUBOP_ENGINE_SET = 2
    const val SUBOP_PART_SELECT = 3
    const val SUBOP_ARP_LATCH = 4
    const val SUBOP_MUTATE_UNDO = 5
    const val SUBOP_TAP_TEMPO = 6

    private fun frame(subop: Int, vararg args: Int): ByteArray {
        val out = ByteArray(8 + args.size)
        out[0] = SYSEX_START
        out[1] = ID_NON_COMMERCIAL
        out[2] = HDR_F
        out[3] = HDR_L
        out[4] = CMD_C
        out[5] = CMD_P
        out[6] = (subop and 0x7F).toByte()
        for (i in args.indices) {
            out[7 + i] = (args[i] and 0x7F).toByte()
        }
        out[out.lastIndex] = SYSEX_END
        return out
    }

    /** Subop 0: Row 2 parameter knob [k] (0..3 for K5..K8) turned by signed [delta] detents. */
    fun knobRow2(k: Int, delta: Int): ByteArray =
        frame(SUBOP_KNOB_ROW2, k.coerceIn(0, 3), delta.coerceIn(-64, 63) + 64)

    /** Subop 1: Step active track engine prev (-1) or next (+1) in display order. */
    fun engineStep(dir: Int): ByteArray {
        val step = if (dir < 0) -1 else if (dir > 0) 1 else 0
        return frame(SUBOP_ENGINE_STEP, step + 64)
    }

    fun enginePrev(): ByteArray = engineStep(-1)
    fun engineNext(): ByteArray = engineStep(1)

    /** Subop 2: Set active track engine by FrankenLucca engine ID (0..56). */
    fun engineSet(engineId: Int): ByteArray =
        frame(SUBOP_ENGINE_SET, engineId.coerceIn(0, 127))

    /** Subop 3: Select active track part T1..T4 ([part] in 0..3). */
    fun partSelect(part: Int): ByteArray =
        frame(SUBOP_PART_SELECT, part.coerceIn(0, 3))

    /** Subop 4: Arp Latch (`null` = toggle [2], `false` = off [0], `true` = on [1]). */
    fun arpLatch(on: Boolean? = null): ByteArray =
        frame(SUBOP_ARP_LATCH, when (on) { null -> 2; true -> 1; false -> 0 })

    /** Subop 5: Mutate (0) or Undo (1). */
    fun mutate(): ByteArray = frame(SUBOP_MUTATE_UNDO, 0)
    fun undo(): ByteArray = frame(SUBOP_MUTATE_UNDO, 1)

    /** Subop 6: Tap Tempo pulse. */
    fun tapTempo(): ByteArray = frame(SUBOP_TAP_TEMPO, 1)
}

/** One selectable FrankenLucca Unleashed synthesis engine (firmware ID 0..56, skipping retired DIGITAL=1). */
data class FrankenLuccaEngine(val id: Int, val name: String, val family: String)

data class FrankenLuccaFamily(val title: String, val engines: List<FrankenLuccaEngine>)

/** All 56 selectable FrankenLucca Unleashed engines grouped in the 6 synthesis families (`engines.c` ENGINE_ORDER). */
val FRANKENLUCCA_ENGINE_FAMILIES: List<FrankenLuccaFamily> = listOf(
    FrankenLuccaFamily(
        "Analog & Bass",
        listOf(
            FrankenLuccaEngine(0, "ANALOG", "Analog & Bass"),
            FrankenLuccaEngine(56, "VA PRO", "Analog & Bass"),
            FrankenLuccaEngine(32, "P5 REV4", "Analog & Bass"),
            FrankenLuccaEngine(48, "P600", "Analog & Bass"),
            FrankenLuccaEngine(24, "PROPHET", "Analog & Bass"),
            FrankenLuccaEngine(44, "RODEO", "Analog & Bass"),
            FrankenLuccaEngine(45, "MARE", "Analog & Bass"),
            FrankenLuccaEngine(26, "JUNO", "Analog & Bass"),
            FrankenLuccaEngine(41, "SEM", "Analog & Bass"),
            FrankenLuccaEngine(42, "HADES", "Analog & Bass"),
            FrankenLuccaEngine(18, "CS80", "Analog & Bass"),
            FrankenLuccaEngine(28, "ACID", "Analog & Bass"),
            FrankenLuccaEngine(20, "SUPER", "Analog & Bass"),
            FrankenLuccaEngine(6, "TRIO", "Analog & Bass"),
        ),
    ),
    FrankenLuccaFamily(
        "FM, PD & Organ",
        listOf(
            FrankenLuccaEngine(12, "FM6", "FM, PD & Organ"),
            FrankenLuccaEngine(46, "FMX", "FM, PD & Organ"),
            FrankenLuccaEngine(55, "HYPER8", "FM, PD & Organ"),
            FrankenLuccaEngine(31, "TONE", "FM, PD & Organ"),
            FrankenLuccaEngine(27, "CZ", "FM, PD & Organ"),
            FrankenLuccaEngine(2, "PHASE", "FM, PD & Organ"),
            FrankenLuccaEngine(7, "WHEEL", "FM, PD & Organ"),
        ),
    ),
    FrankenLuccaFamily(
        "Wavetable, Hybrid & Ensemble",
        listOf(
            FrankenLuccaEngine(29, "WAVE", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(49, "DWAVE", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(53, "SURGE", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(47, "HYBRID", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(17, "WSEQ", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(22, "VECTOR", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(15, "VPS", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(21, "TERRAIN", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(16, "STRINGS", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(43, "ENSEMB", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(33, "ADDTV", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(23, "SID", "Wavetable, Hybrid & Ensemble"),
            FrankenLuccaEngine(3, "LOFI", "Wavetable, Hybrid & Ensemble"),
        ),
    ),
    FrankenLuccaFamily(
        "Mutable & Physical",
        listOf(
            FrankenLuccaEngine(35, "PLAITS", "Mutable & Physical"),
            FrankenLuccaEngine(38, "BRAIDS", "Mutable & Physical"),
            FrankenLuccaEngine(36, "ELEM", "Mutable & Physical"),
            FrankenLuccaEngine(37, "RINGS", "Mutable & Physical"),
            FrankenLuccaEngine(39, "BEADS", "Mutable & Physical"),
            FrankenLuccaEngine(25, "PL:LIT", "Mutable & Physical"),
            FrankenLuccaEngine(9, "PHYS", "Mutable & Physical"),
            FrankenLuccaEngine(51, "PHYS 2", "Mutable & Physical"),
        ),
    ),
    FrankenLuccaFamily(
        "Sample, Granular & Vocal",
        listOf(
            FrankenLuccaEngine(4, "SAMPLE", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(14, "ADPCM", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(13, "SLICE", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(8, "GRAIN", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(30, "STRETCH", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(50, "GRNSM", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(5, "VOICE", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(52, "VOX PRO", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(54, "VOX SING", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(19, "DRONE", "Sample, Granular & Vocal"),
            FrankenLuccaEngine(11, "NOISE", "Sample, Granular & Vocal"),
        ),
    ),
    FrankenLuccaFamily(
        "Drums & Percussion",
        listOf(
            FrankenLuccaEngine(10, "DRUM", "Drums & Percussion"),
            FrankenLuccaEngine(34, "DRUM-X", "Drums & Percussion"),
            FrankenLuccaEngine(40, "HEX", "Drums & Percussion"),
        ),
    ),
)

val FRANKENLUCCA_ENGINES: List<FrankenLuccaEngine> = FRANKENLUCCA_ENGINE_FAMILIES.flatMap { it.engines }

fun frankenLuccaEngineById(id: Int?): FrankenLuccaEngine? =
    if (id == null) null else FRANKENLUCCA_ENGINES.firstOrNull { it.id == id }

fun stepFrankenLuccaEngineId(currentId: Int?, dir: Int): Int {
    val idx = if (currentId == null) 0 else FRANKENLUCCA_ENGINES.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    val step = if (dir < 0) -1 else 1
    val next = (idx + step + FRANKENLUCCA_ENGINES.size) % FRANKENLUCCA_ENGINES.size
    return FRANKENLUCCA_ENGINES[next].id
}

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
    val row2Turns = mutableStateListOf(0, 0, 0, 0)
    var selectedPart by mutableIntStateOf(0)
    var arpLatchActive by mutableStateOf(false)
    var selectedEngineId by mutableStateOf<Int?>(null)
    var enginePickerOpen by mutableStateOf(false)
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
        /** the status row's word: the firmware's name in capitals, FRANKENLUCCA STUDIO without one */
        fun word(firmware: String?): String = firmware?.trim().orEmpty().let { if (it.isEmpty()) "FRANKENLUCCA STUDIO" else it.uppercase() }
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
