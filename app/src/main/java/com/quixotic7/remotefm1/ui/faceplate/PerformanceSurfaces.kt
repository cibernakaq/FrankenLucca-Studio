// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation Performance Surfaces (Lote 4 Carril 4A):
//   - 4x4 RGB Pads (Scale/Chords, GM Drums 36..51, Arp Snaps 1-8 + Waypoints Favs, Waypoints Corners/Orbit)
//   - 16-Step Skiff (16 tactile illuminated step pads with PG 1..4, playhead LED sync, and STEP/TOUCH/MIDI dispatch)
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.RfmEngine
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Pure-Kotlin 4x4 Pads Logic & Geometry

/** Sub-modes for the 4×4 RGB Pad performance surface. */
enum class Pads4x4SubMode(val raw: String, val pillLabel: String, val title: String) {
    SCALE_CHORDS("scale", "SCALE", "Scale & Chords"),
    DRUMS("drum", "DRUM", "GM Drums"),
    SAMPLES("sample", "SMPL", "Samples & SFZ"),
    FX_PADS("fx", "FX", "Punch-In FX"),
    ARP_SNAPS("arp", "ARP", "Arp Snaps & Favs"),
    WAYPOINTS("wp", "WP", "Waypoints Favs"),
    SLICES("slices", "SLICE", "Slices & Lazy Chop"),
    LEVELS_16("16lvl", "16LVL", "16 Velocity Levels"),
    MUTE_LAUNCH("mute", "MUTE", "Track Mutes & Scenes");

    fun next(): Pads4x4SubMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(raw: String?): Pads4x4SubMode =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: SCALE_CHORDS
    }
}

/** Beat-synced note repeat pulse rate for [Pads4x4SubMode.DRUMS] (maps 1:1 to Core `UL_NR_*`). */
enum class DrumRepeatRate(val raw: String, val pillLabel: String, val coreId: Int) {
    OFF("off", "RPT OFF", 0),
    R_8("1/8", "RPT 1/8", 2),
    R_8T("1/8T", "RPT 1/8T", 3),
    R_16("1/16", "RPT 1/16", 4),
    R_16T("1/16T", "RPT 1/16T", 5),
    R_32("1/32", "RPT 1/32", 6),
    R_32T("1/32T", "RPT 1/32T", 7),
    R_64("1/64", "RPT 1/64", 8);

    fun next(): DrumRepeatRate = entries[(ordinal + 1) % entries.size]

    fun pulsePeriodMs(bpm: Int = 120): Long {
        if (this == OFF) return 0L
        val beatMs = 60_000L / bpm.coerceIn(40, 240)
        return when (this) {
            OFF -> 0L
            R_8 -> beatMs / 2L
            R_8T -> beatMs / 3L
            R_16 -> beatMs / 4L
            R_16T -> beatMs / 6L
            R_32 -> (beatMs / 8L).coerceAtLeast(25L)
            R_32T -> (beatMs / 12L).coerceAtLeast(20L)
            R_64 -> (beatMs / 16L).coerceAtLeast(18L)
        }
    }
}

/** Musical scales for [Pads4x4SubMode.SCALE_CHORDS]. */
enum class PadScale(val shortName: String, val displayName: String, val intervals: IntArray) {
    MAJOR("MAJ", "Major", intArrayOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR("MIN", "Minor", intArrayOf(0, 2, 3, 5, 7, 8, 10)),
    DORIAN("DOR", "Dorian", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
    PHRYGIAN("PHR", "Phrygian", intArrayOf(0, 1, 3, 5, 7, 8, 10)),
    LYDIAN("LYD", "Lydian", intArrayOf(0, 2, 4, 6, 7, 9, 11)),
    MIXOLYDIAN("MIX", "Mixolydian", intArrayOf(0, 2, 4, 5, 7, 9, 10)),
    HARM_MINOR("HRM", "Harm Min", intArrayOf(0, 2, 3, 5, 7, 8, 11)),
    PENT_MINOR("PEN", "Min Pent", intArrayOf(0, 3, 5, 7, 10));

    fun next(): PadScale = entries[(ordinal + 1) % entries.size]
}

/** MIDI channel routing target for [Pads4x4SubMode.DRUMS]. */
enum class DrumChannelTarget(val raw: String, val pillLabel: String) {
    ACTIVE_TRACK("act", "ACT"),
    GM_CH10("ch10", "CH 10");

    fun next(): DrumChannelTarget = if (this == ACTIVE_TRACK) GM_CH10 else ACTIVE_TRACK

    fun midiChannel(activePart: Int): Int =
        if (this == GM_CH10) 9 else activePart.coerceIn(0, 7)
}

/** Pure-Kotlin specification, MIDI/SysEx encoders, and pad descriptors for the 4×4 RGB Pads surface. */
object Pads4x4Spec {
    const val PAD_COUNT = 16
    const val GRID_COLS = 4
    const val GRID_ROWS = 4
    const val VEL_MIN = 20
    const val VEL_MAX = 127
    const val DEFAULT_VEL = 104

    const val CC_ARP_SNAP = 90
    const val CC_SCENE_BASE = 80
    const val SYSEX_OP_WAYPOINTS = 108

    const val WP_ACT_SET_XY = 1
    const val WP_ACT_CAPTURE = 2
    const val WP_ACT_SET_ORBIT = 3
    const val WP_ACT_SAVE_FAV = 11
    const val WP_ACT_RECALL_FAV = 12

    val ROOT_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    data class DrumPadSpec(val midiNote: Int, val label: String, val accentHex: String)
    data class FxPadSpec(val fxId: Int, val label: String, val category: String, val accentHex: String)

    val HIHAT_CHOKE_GROUP: IntArray = intArrayOf(42, 44, 46)

    val FX_PADS: List<FxPadSpec> = listOf(
        FxPadSpec(0, "RPT 1/8", "RPT", "#38BDF8"),
        FxPadSpec(1, "RPT 1/16", "RPT", "#0EA5E9"),
        FxPadSpec(2, "RPT 1/32", "RPT", "#2DD4BF"),
        FxPadSpec(3, "REV", "TIME", "#A855F7"),
        FxPadSpec(4, "LPF SWP", "FILT", "#F59E0B"),
        FxPadSpec(5, "HPF SWP", "FILT", "#F97316"),
        FxPadSpec(6, "TAPE STP", "TIME", "#EF4444"),
        FxPadSpec(7, "FREEZE", "TIME", "#60A5FA"),
        FxPadSpec(8, "OCT UP", "PITCH", "#22C55E"),
        FxPadSpec(9, "OCT DN", "PITCH", "#10B981"),
        FxPadSpec(10, "FLANGE", "MOD", "#EC4899"),
        FxPadSpec(11, "PHASER", "MOD", "#F472B6"),
        FxPadSpec(12, "REV THR", "THR", "#C084FC"),
        FxPadSpec(13, "ECH THR", "THR", "#818CF8"),
        FxPadSpec(14, "VIBRATO", "MOD", "#FB923C"),
        FxPadSpec(15, "DIVE", "PITCH", "#FF6B35"),
    )

    val GM_DRUMS: List<DrumPadSpec> = listOf(
        DrumPadSpec(36, "KICK", "#FF6B35"),
        DrumPadSpec(37, "RIM", "#F59E0B"),
        DrumPadSpec(38, "SNARE", "#FBBF24"),
        DrumPadSpec(39, "CLAP", "#F97316"),
        DrumPadSpec(40, "ESNR", "#FB923C"),
        DrumPadSpec(41, "FLTOM", "#10B981"),
        DrumPadSpec(42, "CHH", "#38BDF8"),
        DrumPadSpec(43, "MTOM", "#34D399"),
        DrumPadSpec(44, "PHH", "#0EA5E9"),
        DrumPadSpec(45, "LTOM", "#2DD4BF"),
        DrumPadSpec(46, "OHH", "#60A5FA"),
        DrumPadSpec(47, "LMTOM", "#22C55E"),
        DrumPadSpec(48, "HMTOM", "#A855F7"),
        DrumPadSpec(49, "CRASH", "#EC4899"),
        DrumPadSpec(50, "HTOM", "#C084FC"),
        DrumPadSpec(51, "RIDE", "#F472B6"),
    )

    sealed class PadAction {
        data class Notes(val midiNotes: List<Int>, val channel: Int = 0) : PadAction()
        data class SampleSlot(val slot: Int, val save: Boolean = false, val channel: Int = 0) : PadAction()
        data class FxPad(val pad: Int, val fxId: Int) : PadAction()
        data class ArpSnapshot(val slot: Int, val save: Boolean = false, val channel: Int = 0) : PadAction()
        data class WaypointsFav(val slot: Int, val save: Boolean = false) : PadAction()
        data class WaypointsCorner(val corner: Int, val capture: Boolean = false) : PadAction()
        data class WaypointsOrbit(val orbitOn: Boolean, val shape: Int) : PadAction()
        data class SliceChop(val sliceIdx: Int, val midiNote: Int, val channel: Int = 0) : PadAction()
        data class FixedVelNote(val midiNote: Int, val fixedVel: Int, val channel: Int = 0) : PadAction()
        data class TrackMuteToggle(val trackIdx: Int) : PadAction()
        data class SceneLaunch(val sceneIdx: Int, val channel: Int = 0) : PadAction()
    }

    data class PadDescriptor(
        val index: Int,
        val row: Int,
        val col: Int,
        val label: String,
        val subLabel: String,
        val accent: Rgb,
        val action: PadAction,
    )

    private val SCALE_ROOT_ACCENT = Rgb.hex("#FF8A4C")!!
    private val SCALE_NOTE_ACCENT = Rgb.hex("#38BDF8")!!
    private val SCALE_CHORD_ACCENT = Rgb.hex("#A855F7")!!
    private val ARP_ACCENT = Rgb.hex("#2DD4BF")!!
    private val WP_FAV_ACCENT = Rgb.hex("#F59E0B")!!
    private val WP_CORNER_ACCENT = Rgb.hex("#EC4899")!!
    private val WP_ORBIT_ACCENT = Rgb.hex("#60A5FA")!!
    private val SAMPLE_SLOT_ACCENT = Rgb.hex("#34D399")!!
    private val SFZ_NOTE_ACCENT = Rgb.hex("#FBBF24")!!

    /** Returns MIDI note `36..99` for `.sfz` sampler bank [bank] (`0..3`) and pad index (`0..7`). */
    fun sfzBankNoteMidi(bank: Int, slot: Int): Int =
        (36 + bank.coerceIn(0, 3) * 8 + slot.coerceIn(0, 7)).coerceIn(0, 127)

    /** Returns GM Hi-Hat choke group peers for [midiNote] (`42`/`44`/`46`), or empty if non-choking. */
    fun chokeNotesForDrum(midiNote: Int): List<Int> =
        if (midiNote in HIHAT_CHOKE_GROUP) HIHAT_CHOKE_GROUP.filter { it != midiNote } else emptyList()

    /** Computes display LED color for pad [index] given [style] and normalized animation [phase] (`0f..1f`). */
    fun padAccentForStyle(index: Int, descAccent: Rgb, style: PadLedStyle, phase: Float): Rgb {
        val p = phase.coerceIn(0f, 1f)
        return when (style) {
            PadLedStyle.FAMILY -> descAccent
            PadLedStyle.RAINBOW -> {
                val row = (index / GRID_COLS).coerceIn(0, 3)
                val col = (index % GRID_COLS).coerceIn(0, 3)
                val hue = ((row * 32f + col * 52f + p * 360f) % 360f + 360f) % 360f
                hsvToRgb(hue, 0.86f, 0.96f)
            }
            PadLedStyle.BEAT_PULSE -> {
                val pulse = 0.56 + 0.44 * ((1.0 + cos(p * 2.0 * PI)) * 0.5)
                Rgb(
                    r = (descAccent.r * pulse).coerceIn(0.0, 1.0),
                    g = (descAccent.g * pulse).coerceIn(0.0, 1.0),
                    b = (descAccent.b * pulse).coerceIn(0.0, 1.0),
                )
            }
        }
    }

    private fun hsvToRgb(h: Float, s: Float, v: Float): Rgb {
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (rf, gf, bf) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Rgb(
            (rf + m).toDouble().coerceIn(0.0, 1.0),
            (gf + m).toDouble().coerceIn(0.0, 1.0),
            (bf + m).toDouble().coerceIn(0.0, 1.0),
        )
    }

    private val UPPER_ROMAN = arrayOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII")
    private val LOWER_ROMAN = arrayOf("i", "ii", "iii", "iv", "v", "vi", "vii", "viii")

    fun rootName(rootPc: Int): String = ROOT_NAMES[((rootPc % 12) + 12) % 12]

    /** Maps local touch Y inside [rect] to velocity [VEL_MIN]..[VEL_MAX] (`20..127`, top = soft, bottom = loud). */
    fun velocityAtY(ly: Float, rect: PRect): Int {
        val t = ((ly - rect.minY) / max(1f, rect.h)).coerceIn(0f, 1f)
        return (VEL_MIN + (t * (VEL_MAX - VEL_MIN)).roundToInt()).coerceIn(VEL_MIN, VEL_MAX)
    }

    /** Computes MIDI note number `0..127` for scale [degree] (`0` = root in [octave]). */
    fun scaleNoteMidi(rootPc: Int, octave: Int, scale: PadScale, degree: Int): Int {
        val pc = ((rootPc % 12) + 12) % 12
        val baseMidi = (octave.coerceIn(0, 7) + 1) * 12 + pc
        val n = scale.intervals.size
        val octOff = Math.floorDiv(degree, n)
        val idx = Math.floorMod(degree, n)
        return (baseMidi + octOff * 12 + scale.intervals[idx]).coerceIn(0, 127)
    }

    /** Computes diatonic triad `[root, third, fifth]` in [scale] starting at [degree]. */
    fun triadNotesForDegree(rootPc: Int, octave: Int, scale: PadScale, degree: Int): List<Int> =
        listOf(
            scaleNoteMidi(rootPc, octave, scale, degree),
            scaleNoteMidi(rootPc, octave, scale, degree + 2),
            scaleNoteMidi(rootPc, octave, scale, degree + 4),
        ).distinct()

    /** Roman numeral chord label (e.g. `I`, `ii`, `vii°`, `VIII`) from interval structure. */
    fun romanNumeralForTriad(degree: Int, notes: List<Int>): String {
        val idx = degree.coerceIn(0, 7)
        if (notes.size < 3) return UPPER_ROMAN[idx]
        val d3 = notes[1] - notes[0]
        val d5 = notes[2] - notes[0]
        return when {
            d3 == 3 && d5 == 6 -> "${LOWER_ROMAN[idx]}°"
            d3 == 4 && d5 == 8 -> "${UPPER_ROMAN[idx]}+"
            d3 == 3 -> LOWER_ROMAN[idx]
            else -> UPPER_ROMAN[idx]
        }
    }

    /** Short chord quality badge (e.g. `Cmaj`, `Dm`, `Bdim`). */
    fun chordName(notes: List<Int>): String {
        if (notes.isEmpty()) return ""
        val root = ROOT_NAMES[notes[0] % 12]
        if (notes.size < 3) return root
        val d3 = notes[1] - notes[0]
        val d5 = notes[2] - notes[0]
        val suffix = when {
            d3 == 3 && d5 == 6 -> "dim"
            d3 == 4 && d5 == 8 -> "aug"
            d3 == 3 -> "m"
            else -> "maj"
        }
        return "$root$suffix"
    }

    /** Returns the GM Drum pad (`36..51`) for grid [row] (`0..3`, top-to-bottom) and [col] (`0..3`). */
    fun drumSpecForCell(row: Int, col: Int): DrumPadSpec {
        val r = row.coerceIn(0, 3)
        val c = col.coerceIn(0, 3)
        val idx = (3 - r) * 4 + c
        return GM_DRUMS[idx]
    }

    /** Builds the 16 pad descriptors (`row 0..3`, `col 0..3`) for [subMode]. */
    fun describePads(
        subMode: Pads4x4SubMode,
        rootPc: Int = 0,
        octave: Int = 3,
        scale: PadScale = PadScale.MAJOR,
        drumTarget: DrumChannelTarget = DrumChannelTarget.ACTIVE_TRACK,
        activePart: Int = 0,
        saveArmed: Boolean = false,
        sampleBank: Int = 0,
    ): List<PadDescriptor> {
        val out = ArrayList<PadDescriptor>(PAD_COUNT)
        val actCh = activePart.coerceIn(0, 7)
        for (row in 0 until GRID_ROWS) {
            for (col in 0 until GRID_COLS) {
                val index = row * GRID_COLS + col
                val pad = when (subMode) {
                    Pads4x4SubMode.SCALE_CHORDS -> {
                        if (row <= 1) {
                            // Top 2 rows: diatonic triads (row 1 = I..IV, row 0 = V..VIII)
                            val deg = (1 - row) * 4 + col
                            val triad = triadNotesForDegree(rootPc, octave, scale, deg)
                            val roman = romanNumeralForTriad(deg, triad)
                            val quality = chordName(triad)
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = roman,
                                subLabel = quality,
                                accent = if (deg == 0 || deg == 7) SCALE_ROOT_ACCENT else SCALE_CHORD_ACCENT,
                                action = PadAction.Notes(triad, channel = actCh),
                            )
                        } else {
                            // Bottom 2 rows: single scale notes (row 3 = 1..4, row 2 = 5..8)
                            val deg = (3 - row) * 4 + col
                            val note = scaleNoteMidi(rootPc, octave, scale, deg)
                            val name = MidiNoteUtil.noteName(note)
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = name,
                                subLabel = "DEG ${deg + 1}",
                                accent = if (deg == 0 || deg == 7) SCALE_ROOT_ACCENT else SCALE_NOTE_ACCENT,
                                action = PadAction.Notes(listOf(note), channel = actCh),
                            )
                        }
                    }

                    Pads4x4SubMode.DRUMS -> {
                        val drum = drumSpecForCell(row, col)
                        val ch = drumTarget.midiChannel(actCh)
                        PadDescriptor(
                            index = index,
                            row = row,
                            col = col,
                            label = drum.label,
                            subLabel = "${drum.midiNote}",
                            accent = Rgb.hex(drum.accentHex) ?: SCALE_ROOT_ACCENT,
                            action = PadAction.Notes(listOf(drum.midiNote), channel = ch),
                        )
                    }

                    Pads4x4SubMode.SAMPLES -> {
                        if (row <= 1) {
                            val slot = row * 4 + col
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = "SMPL ${slot + 1}",
                                subLabel = if (saveArmed) "SAVE" else "SLOT",
                                accent = SAMPLE_SLOT_ACCENT,
                                action = PadAction.SampleSlot(slot = slot, save = saveArmed, channel = actCh),
                            )
                        } else {
                            val bankSlot = (3 - row) * 4 + col
                            val note = sfzBankNoteMidi(sampleBank, bankSlot)
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = "SFZ ${bankSlot + 1}",
                                subLabel = MidiNoteUtil.noteName(note),
                                accent = SFZ_NOTE_ACCENT,
                                action = PadAction.Notes(listOf(note), channel = actCh),
                            )
                        }
                    }

                    Pads4x4SubMode.FX_PADS -> {
                        val spec = FX_PADS[index]
                        PadDescriptor(
                            index = index,
                            row = row,
                            col = col,
                            label = spec.label,
                            subLabel = spec.category,
                            accent = Rgb.hex(spec.accentHex) ?: SCALE_ROOT_ACCENT,
                            action = PadAction.FxPad(pad = index, fxId = spec.fxId),
                        )
                    }

                    Pads4x4SubMode.ARP_SNAPS -> {
                        if (row <= 1) {
                            val slot = row * 4 + col
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = "ARP ${slot + 1}",
                                subLabel = if (saveArmed) "SAVE" else "SNAP",
                                accent = ARP_ACCENT,
                                action = PadAction.ArpSnapshot(slot = slot, save = saveArmed, channel = actCh),
                            )
                        } else {
                            val slot = (row - 2) * 4 + col
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = "WP ${slot + 1}",
                                subLabel = if (saveArmed) "SAVE" else "FAV",
                                accent = WP_FAV_ACCENT,
                                action = PadAction.WaypointsFav(slot = slot, save = saveArmed),
                            )
                        }
                    }

                    Pads4x4SubMode.WAYPOINTS -> {
                        when (row) {
                            0, 1 -> {
                                val slot = row * 4 + col
                                PadDescriptor(
                                    index = index,
                                    row = row,
                                    col = col,
                                    label = "WP ${slot + 1}",
                                    subLabel = if (saveArmed) "SAVE" else "FAV",
                                    accent = WP_FAV_ACCENT,
                                    action = PadAction.WaypointsFav(slot = slot, save = saveArmed),
                                )
                            }
                            2 -> {
                                val cornerNames = arrayOf("CRN A", "CRN B", "CRN C", "CRN D")
                                PadDescriptor(
                                    index = index,
                                    row = row,
                                    col = col,
                                    label = cornerNames[col],
                                    subLabel = if (saveArmed) "CAP" else "MORPH",
                                    accent = WP_CORNER_ACCENT,
                                    action = PadAction.WaypointsCorner(corner = col, capture = saveArmed),
                                )
                            }
                            else -> {
                                val orbLabels = arrayOf("ORB OFF", "CIRCLE", "FIG 8", "WANDER")
                                val orbShapes = intArrayOf(0, 0, 1, 3)
                                PadDescriptor(
                                    index = index,
                                    row = row,
                                    col = col,
                                    label = orbLabels[col],
                                    subLabel = "ORBIT",
                                    accent = WP_ORBIT_ACCENT,
                                    action = PadAction.WaypointsOrbit(orbitOn = col != 0, shape = orbShapes[col]),
                                )
                            }
                        }
                    }

                    Pads4x4SubMode.SLICES -> {
                        // Row 3..0 bottom-up maps slices 0..15 (MIDI 60..75); top-right long-press/save arms Lazy Chop
                        val slIdx = (3 - row) * 4 + col
                        val midi = (60 + slIdx).coerceIn(0, 127)
                        PadDescriptor(
                            index = index,
                            row = row,
                            col = col,
                            label = "S${slIdx + 1}",
                            subLabel = if (saveArmed) "CHOP" else MidiNoteUtil.noteName(midi),
                            accent = if (saveArmed) WP_CORNER_ACCENT else SAMPLE_SLOT_ACCENT,
                            action = PadAction.SliceChop(sliceIdx = slIdx, midiNote = midi, channel = actCh),
                        )
                    }

                    Pads4x4SubMode.LEVELS_16 -> {
                        val lvlIdx = (3 - row) * 4 + col
                        val fixedVel = (20 + (lvlIdx * (127 - 20)) / 15).coerceIn(20, 127)
                        val note = scaleNoteMidi(rootPc, octave, scale, 0)
                        PadDescriptor(
                            index = index,
                            row = row,
                            col = col,
                            label = "$fixedVel",
                            subLabel = "V${lvlIdx + 1}",
                            accent = if (lvlIdx >= 12) SCALE_ROOT_ACCENT else SCALE_NOTE_ACCENT,
                            action = PadAction.FixedVelNote(midiNote = note, fixedVel = fixedVel, channel = actCh),
                        )
                    }

                    Pads4x4SubMode.MUTE_LAUNCH -> {
                        if (row <= 1) {
                            val trkIdx = row * 4 + col
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = "MUTE T${trkIdx + 1}",
                                subLabel = "TRK",
                                accent = WP_CORNER_ACCENT,
                                action = PadAction.TrackMuteToggle(trackIdx = trkIdx),
                            )
                        } else {
                            val scIdx = (row - 2) * 4 + col
                            PadDescriptor(
                                index = index,
                                row = row,
                                col = col,
                                label = "SCN ${scIdx + 1}",
                                subLabel = "LAUNCH",
                                accent = ARP_ACCENT,
                                action = PadAction.SceneLaunch(sceneIdx = scIdx, channel = actCh),
                            )
                        }
                    }
                }
                out.add(pad)
            }
        }
        return out
    }

    /** Encodes Arp Snapshot recall/save MIDI CC 90 (`0..7` recall, `64..71` save) matching `midi_control.c`. */
    fun arpSnapCcBytes(slot: Int, save: Boolean = false, channel: Int = 0): ByteArray {
        val s = slot.coerceIn(0, 7)
        val val7 = (if (save) 64 + s else s).coerceIn(0, 127)
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf((0xB0 or ch).toByte(), CC_ARP_SNAP.toByte(), val7.toByte())
    }

    /** Encodes scene / quick trigger CC 80..87 (`CC_SCENE_BASE + slot`). */
    fun sceneCcBytes(slot: Int, value: Int = 127, channel: Int = 0): ByteArray {
        val cc = (CC_SCENE_BASE + slot.coerceIn(0, 7)).coerceIn(0, 127)
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf((0xB0 or ch).toByte(), cc.toByte(), value.coerceIn(0, 127).toByte())
    }

    /** Encodes `ED_CRV op 108` Waypoints Fav recall (`act=12`) or save (`act=11`). */
    fun waypointsFavSysEx(trk: Int, slot: Int, save: Boolean = false): ByteArray =
        edCrvFrame(
            SYSEX_OP_WAYPOINTS,
            if (save) WP_ACT_SAVE_FAV else WP_ACT_RECALL_FAV,
            trk.coerceIn(0, 7),
            slot.coerceIn(0, 7),
        )

    /** Encodes `ED_CRV op 108` Waypoints corner jump (`act=1`) or corner capture (`act=2`). */
    fun waypointsCornerSysEx(trk: Int, corner: Int, capture: Boolean = false): ByteArray {
        val t = trk.coerceIn(0, 7)
        val c = corner.coerceIn(0, 3)
        return if (capture) {
            edCrvFrame(SYSEX_OP_WAYPOINTS, WP_ACT_CAPTURE, t, c)
        } else {
            val x = if (c == 1 || c == 3) 127 else 0
            val y = if (c >= 2) 127 else 0
            edCrvFrame(SYSEX_OP_WAYPOINTS, WP_ACT_SET_XY, t, x, y, 1)
        }
    }

    /** Encodes `ED_CRV op 108` Waypoints Orbit LFO (`act=3`). */
    fun waypointsOrbitSysEx(trk: Int, orbitOn: Boolean, shape: Int, rate: Int = 48, amt: Int = 65): ByteArray =
        edCrvFrame(
            SYSEX_OP_WAYPOINTS,
            WP_ACT_SET_ORBIT,
            trk.coerceIn(0, 7),
            if (orbitOn) 1 else 0,
            rate.coerceIn(0, 127),
            amt.coerceIn(0, 100),
            shape.coerceIn(0, 3),
        )

    /** Encodes Punch-In FX pad SysEx (`op 117`, `action`: `0`=ON, `1`=OFF, `2`=TOGGLE, `3`=CONFIG). */
    fun fxPadSysEx(action: Int, pad: Int, fxId: Int): ByteArray =
        WorkstationSysEx.fxPad(action, pad, fxId)

    private fun edCrvFrame(op: Int, vararg args: Int): ByteArray {
        val out = ByteArray(7 + args.size)
        out[0] = WorkstationSysEx.SYSEX_START
        out[1] = WorkstationSysEx.ID_NON_COMMERCIAL
        out[2] = WorkstationSysEx.HDR_F
        out[3] = WorkstationSysEx.HDR_L
        out[4] = WorkstationSysEx.CMD_C
        out[5] = (op and 0x7F).toByte()
        for (i in args.indices) {
            out[6 + i] = (args[i] and 0x7F).toByte()
        }
        out[out.lastIndex] = WorkstationSysEx.SYSEX_END
        return out
    }
}

/** Pure-Kotlin layout & hit-testing geometry for the 4×4 RGB Pad bay. */
class Pads4x4Geometry(val size: PSize) {
    data class PadCell(val index: Int, val row: Int, val col: Int, val rect: PRect, val radius: Float)

    val pad: Float
    val gap: Float
    val radius: Float
    val headerRect: PRect
    val gridRect: PRect
    val pads: List<PadCell>

    init {
        val W = max(60f, size.w)
        val H = max(60f, size.h)
        radius = Math.round(min(W, H) * 0.06f).toFloat()
        pad = KeybedGeometry.clamp(Math.round(min(W, H) * 0.035f).toFloat(), 5f, 12f)
        gap = KeybedGeometry.clamp(min(W, H) * 0.028f, 3f, 8f)
        val headerH = KeybedGeometry.clamp(Math.round(H * 0.16f).toFloat(), 20f, 30f)
        val headerGap = KeybedGeometry.clamp(Math.round(H * 0.025f).toFloat(), 3f, 8f)
        val innerW = max(40f, W - 2f * pad)

        headerRect = PRect(pad, pad * 0.75f, innerW, headerH)
        val gridTop = headerRect.maxY + headerGap
        val gridH = max(40f, H - gridTop - pad * 0.75f)
        gridRect = PRect(pad, gridTop, innerW, gridH)

        val cellW = (innerW - 3f * gap) / 4f
        val cellH = (gridH - 3f * gap) / 4f
        val cellRadius = KeybedGeometry.clamp(min(cellW, cellH) * 0.16f, 4f, 12f)

        val list = ArrayList<PadCell>(Pads4x4Spec.PAD_COUNT)
        for (row in 0 until 4) {
            for (col in 0 until 4) {
                val x = gridRect.x + col * (cellW + gap)
                val y = gridRect.y + row * (cellH + gap)
                list.add(PadCell(row * 4 + col, row, col, PRect(x, y, cellW, cellH), cellRadius))
            }
        }
        pads = list
    }

    fun padAt(px: Float, py: Float): PadCell? {
        if (!gridRect.contains(px, py)) return null
        return pads.firstOrNull { it.rect.contains(px, py) }
    }

    fun padNear(px: Float, py: Float, slop: Float = gap * 0.5f): PadCell? {
        padAt(px, py)?.let { return it }
        if (!gridRect.contains(px, py)) return null
        return pads.firstOrNull {
            px >= it.rect.minX - slop && px <= it.rect.maxX + slop &&
                py >= it.rect.minY - slop && py <= it.rect.maxY + slop
        }
    }

    fun velocityFor(cell: PadCell, py: Float): Int = Pads4x4Spec.velocityAtY(py, cell.rect)
}

// ---------------------------------------------------------------- Pure-Kotlin 16-Step Skiff Logic & Geometry

/** Dispatch target for [StepStrip16View] pads. */
enum class SkiffTriggerMode(val raw: String, val pillLabel: String) {
    STEP("step", "STEP"),
    TOUCH("touch", "TOUCH"),
    MIDI("midi", "MIDI");

    fun next(): SkiffTriggerMode = entries[(ordinal + 1) % entries.size]
}

/** Pure-Kotlin step-mapping, touch coordinate, and velocity math for the 16-Step Skiff. */
object StepStripSpec {
    const val STEP_COUNT = 16
    const val PAGE_COUNT = 4
    const val VEL_MIN = 20
    const val VEL_MAX = 127

    fun hwKeyIndexForStep(step: Int): Int =
        KeybedGeometry.NATURALS[step.coerceIn(0, STEP_COUNT - 1)]

    fun midiNoteForStep(step: Int): Int =
        MidiNoteUtil.HW_MIN_MIDI + hwKeyIndexForStep(step)

    fun displayStepNumber(step: Int, page: Int): Int =
        page.coerceIn(0, PAGE_COUNT - 1) * STEP_COUNT + step.coerceIn(0, STEP_COUNT - 1) + 1

    /** Maps step `0..15` onto the firmware LCD footer bar in framebuffer pixels (`rfm1_touch` `TOUCH_Z_FOOT`). */
    fun footerTouchPoint(step: Int, fbWidth: Int, fbHeight: Int): Pair<Int, Int> {
        val w = max(48, fbWidth)
        val h = max(48, fbHeight)
        val bw = max(16, w - 24)
        val s = step.coerceIn(0, STEP_COUNT - 1)
        val x = 12 + ((s + 0.5f) / STEP_COUNT * bw).roundToInt().coerceIn(0, bw - 1)
        val y = (h - 6).coerceIn(0, h - 1)
        return x to y
    }

    fun velocityAtY(ly: Float, rect: PRect): Int {
        val t = ((ly - rect.minY) / max(1f, rect.h)).coerceIn(0f, 1f)
        return (VEL_MIN + (t * (VEL_MAX - VEL_MIN)).roundToInt()).coerceIn(VEL_MIN, VEL_MAX)
    }
}

/** Pure-Kotlin geometry and hit-testing for the horizontal 16-Step Skiff strip. */
class StepStrip16Geometry(val size: PSize) {
    data class StepCell(
        val stepIndex: Int,
        val hwKeyIndex: Int,
        val midiNote: Int,
        val rect: PRect,
        val radius: Float,
    )

    val pad: Float
    val gap: Float
    val groupGap: Float
    val radius: Float
    val headerRect: PRect
    val stripRect: PRect
    val steps: List<StepCell>

    init {
        val W = max(80f, size.w)
        val H = max(50f, size.h)
        radius = Math.round(min(W, H) * 0.06f).toFloat()
        pad = KeybedGeometry.clamp(Math.round(min(W, H) * 0.04f).toFloat(), 5f, 12f)
        gap = KeybedGeometry.clamp(W * 0.0045f, 2f, 5f)
        groupGap = gap * 1.9f
        val headerH = KeybedGeometry.clamp(Math.round(H * 0.18f).toFloat(), 20f, 30f)
        val headerGap = KeybedGeometry.clamp(Math.round(H * 0.04f).toFloat(), 4f, 10f)
        val innerW = max(64f, W - 2f * pad)

        headerRect = PRect(pad, pad * 0.75f, innerW, headerH)
        val targetStageH = min(Math.round(H * 0.66f).toFloat(), max(34f, H - headerRect.maxY - headerGap - pad * 0.75f))
        val stripTop = headerRect.maxY + headerGap + max(0f, (H - headerRect.maxY - headerGap - pad * 0.75f - targetStageH) * 0.35f)
        stripRect = PRect(pad, stripTop, innerW, targetStageH)

        // 16 cells with 3 group gaps (after steps 3, 7, 11) and 12 inner gaps
        val totalGaps = 12f * gap + 3f * groupGap
        val cellW = max(3f, (innerW - totalGaps) / StepStripSpec.STEP_COUNT)
        val cellRadius = KeybedGeometry.clamp(min(cellW, targetStageH) * 0.16f, 3f, 10f)

        val list = ArrayList<StepCell>(StepStripSpec.STEP_COUNT)
        var x = stripRect.x
        for (s in 0 until StepStripSpec.STEP_COUNT) {
            list.add(
                StepCell(
                    stepIndex = s,
                    hwKeyIndex = StepStripSpec.hwKeyIndexForStep(s),
                    midiNote = StepStripSpec.midiNoteForStep(s),
                    rect = PRect(x, stripRect.y, cellW, targetStageH),
                    radius = cellRadius,
                )
            )
            x += cellW + if (s % 4 == 3) groupGap else gap
        }
        steps = list
    }

    fun stepAt(px: Float, py: Float): StepCell? {
        if (!stripRect.contains(px, py)) return null
        return steps.firstOrNull { it.rect.contains(px, py) }
    }

    fun stepNear(px: Float, py: Float, slop: Float = groupGap * 0.55f): StepCell? {
        stepAt(px, py)?.let { return it }
        if (!stripRect.contains(px, py)) return null
        return steps.firstOrNull {
            px >= it.rect.minX - slop && px <= it.rect.maxX + slop &&
                py >= it.rect.minY - slop * 0.5f && py <= it.rect.maxY + slop * 0.5f
        }
    }

    fun velocityFor(cell: StepCell, py: Float): Int = StepStripSpec.velocityAtY(py, cell.rect)
}

// ---------------------------------------------------------------- Workstation Bottom Surface Dispatcher

/** Dispatches the Workstation bottom bay (`m.rect(L.keybed)`) across all 4 [HostKeybedMode] surfaces. */
@Composable
fun WorkstationBottomSurface(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    w: Float,
    h: Float,
    mode: HostKeybedMode,
    visibleNaturalsPerRow: Int,
    onZoomChange: ((Int) -> Unit)?,
    keybedTheme: KeybedTheme,
    modifier: Modifier = Modifier,
) {
    when (mode) {
        HostKeybedMode.COMPACT_TEST, HostKeybedMode.DUAL_ROW_8OCT -> {
            DualKeybedView(
                theme = theme,
                feed = feed,
                w = w,
                h = h,
                stepNumbers = ui.stepNumbers,
                mode = mode,
                activePart = ui.activePart.coerceIn(0, 7),
                visibleNaturalsPerRow = visibleNaturalsPerRow,
                onZoomChange = onZoomChange,
                keybedTheme = keybedTheme,
                modifier = modifier,
            )
        }
        HostKeybedMode.PERF_PADS_4X4 -> {
            Pads4x4View(
                theme = theme,
                feed = feed,
                ui = ui,
                w = w,
                h = h,
                keybedTheme = keybedTheme,
                modifier = modifier,
            )
        }
        HostKeybedMode.STEP_STRIP_16 -> {
            StepStrip16View(
                theme = theme,
                feed = feed,
                ui = ui,
                w = w,
                h = h,
                keybedTheme = keybedTheme,
                modifier = modifier,
            )
        }
        else -> Unit
    }
}

// ---------------------------------------------------------------- Compose UI: 4x4 RGB Pads

@Composable
fun Pads4x4View(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    w: Float,
    h: Float,
    keybedTheme: KeybedTheme = KeybedThemeStore.current,
    modifier: Modifier = Modifier,
) {
    var subMode by remember { mutableStateOf(Pads4x4SubMode.SCALE_CHORDS) }
    var rootPc by remember { mutableIntStateOf(0) }
    var octave by remember { mutableIntStateOf(3) }
    var scale by remember { mutableStateOf(PadScale.MAJOR) }
    var drumTarget by remember { mutableStateOf(DrumChannelTarget.ACTIVE_TRACK) }
    var drumRepeatRate by remember { mutableStateOf(DrumRepeatRate.OFF) }
    var sampleBank by remember { mutableIntStateOf(0) }
    var fxLatchMode by remember { mutableStateOf(false) }
    var saveArmed by remember { mutableStateOf(false) }
    var hiHatChokeFlash by remember { mutableStateOf(false) }

    val pressedPadVel = remember { mutableStateMapOf<Int, Int>() }
    val flashPadTick = remember { mutableStateMapOf<Int, Long>() }
    val latchedFxPads = remember { mutableStateMapOf<Int, Int>() } // pad -> fxId
    val pointerPads = remember { HashMap<PointerId, Pair<Int, Pads4x4Spec.PadAction>>() }
    val heldMidiCounts = remember { HashMap<Pair<Int, Int>, Int>() } // (channel, midiNote) -> count

    val g = remember(w, h) { Pads4x4Geometry(PSize(w, h)) }
    val kp = remember(keybedTheme, theme) { keybedTheme.paletteFor(theme) }
    val descriptors = remember(subMode, rootPc, octave, scale, drumTarget, ui.activePart, saveArmed, sampleBank) {
        Pads4x4Spec.describePads(
            subMode = subMode,
            rootPc = rootPc,
            octave = octave,
            scale = scale,
            drumTarget = drumTarget,
            activePart = ui.activePart,
            saveArmed = saveArmed,
            sampleBank = sampleBank,
        )
    }

    val ledPhase = if (ui.padLedStyle == PadLedStyle.FAMILY) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "pads_rgb_led")
        val duration = if (ui.padLedStyle == PadLedStyle.BEAT_PULSE) 500 else 2800
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pads_rgb_phase",
        )
        anim
    }

    fun sendMidiNoteOn(channel: Int, midi: Int, vel: Int) {
        if (subMode == Pads4x4SubMode.DRUMS) {
            val choked = Pads4x4Spec.chokeNotesForDrum(midi)
            if (choked.isNotEmpty()) {
                for (peer in choked) {
                    val peerKey = channel to peer
                    if (heldMidiCounts.remove(peerKey) != null) {
                        feed.midiToFirmware(MidiNoteUtil.noteOffBytes(peer, channel))
                    }
                }
                hiHatChokeFlash = true
            }
        }
        val key = channel to midi
        val prev = heldMidiCounts[key] ?: 0
        heldMidiCounts[key] = prev + 1
        if (prev == 0) {
            feed.midiToFirmware(MidiNoteUtil.noteOnBytes(midi, vel, channel))
        }
    }

    fun sendMidiNoteOff(channel: Int, midi: Int) {
        val key = channel to midi
        val prev = heldMidiCounts[key] ?: 0
        if (prev <= 1) {
            heldMidiCounts.remove(key)
            feed.midiToFirmware(MidiNoteUtil.noteOffBytes(midi, channel))
        } else {
            heldMidiCounts[key] = prev - 1
        }
    }

    fun releaseAction(action: Pads4x4Spec.PadAction) {
        when (action) {
            is Pads4x4Spec.PadAction.Notes -> {
                for (n in action.midiNotes) sendMidiNoteOff(action.channel, n)
            }
            is Pads4x4Spec.PadAction.FxPad -> {
                if (!fxLatchMode) {
                    feed.sysexToFirmware(Pads4x4Spec.fxPadSysEx(action = 1, pad = action.pad, fxId = action.fxId))
                }
            }
            is Pads4x4Spec.PadAction.SliceChop -> {
                sendMidiNoteOff(action.channel, action.midiNote)
            }
            is Pads4x4Spec.PadAction.FixedVelNote -> {
                sendMidiNoteOff(action.channel, action.midiNote)
            }
            else -> {}
        }
        if (drumRepeatRate != DrumRepeatRate.OFF) {
            val n = when (action) {
                is Pads4x4Spec.PadAction.Notes -> action.midiNotes.firstOrNull()
                is Pads4x4Spec.PadAction.SliceChop -> action.midiNote
                is Pads4x4Spec.PadAction.FixedVelNote -> action.midiNote
                else -> null
            }
            if (n != null) {
                feed.sysexToFirmware(
                    WorkstationSysEx.beatNoteRepeat(
                        trk = ui.activePart.coerceIn(0, 7),
                        rate = drumRepeatRate.coreId,
                        vel = 0,
                        note = n,
                        gateOn = false,
                    ),
                )
            }
        }
    }

    fun clearAllLatchedFx() {
        for ((pad, fxId) in latchedFxPads.entries.toList()) {
            feed.sysexToFirmware(Pads4x4Spec.fxPadSysEx(action = 1, pad = pad, fxId = fxId))
        }
        latchedFxPads.clear()
    }

    fun releaseAllPads() {
        for ((_, pair) in pointerPads) {
            releaseAction(pair.second)
        }
        pointerPads.clear()
        for ((ch, midi) in heldMidiCounts.keys.toList()) {
            feed.midiToFirmware(MidiNoteUtil.noteOffBytes(midi, ch))
        }
        heldMidiCounts.clear()
        pressedPadVel.clear()
    }

    fun triggerActionDown(padIdx: Int, action: Pads4x4Spec.PadAction, vel: Int) {
        pressedPadVel[padIdx] = vel
        when (action) {
            is Pads4x4Spec.PadAction.Notes -> {
                if (drumRepeatRate != DrumRepeatRate.OFF && subMode == Pads4x4SubMode.DRUMS) {
                    action.midiNotes.firstOrNull()?.let { n ->
                        feed.sysexToFirmware(
                            WorkstationSysEx.beatNoteRepeat(
                                trk = ui.activePart.coerceIn(0, 7),
                                rate = drumRepeatRate.coreId,
                                vel = vel,
                                note = n,
                                gateOn = true,
                            ),
                        )
                    }
                } else {
                    for (n in action.midiNotes) sendMidiNoteOn(action.channel, n, vel)
                }
            }
            is Pads4x4Spec.PadAction.SampleSlot -> {
                // v5.35: never emit CC 80..87 (hijacks Track 1..4 P_LEVEL in midi_control.c)
                feed.sysexToFirmware(WorkstationSysEx.sceneLaunch(action.slot))
                flashPadTick[padIdx] = System.currentTimeMillis()
                val verb = if (action.save) "Saved" else "Triggered"
                feed.toast.show("Sample Slot ${action.slot + 1} $verb", ToastCenter.Tone.NEUTRAL, 1.3)
                if (action.save) saveArmed = false
            }
            is Pads4x4Spec.PadAction.FxPad -> {
                if (fxLatchMode) {
                    if (latchedFxPads.containsKey(action.pad)) {
                        latchedFxPads.remove(action.pad)
                        feed.sysexToFirmware(Pads4x4Spec.fxPadSysEx(action = 1, pad = action.pad, fxId = action.fxId))
                    } else {
                        latchedFxPads[action.pad] = action.fxId
                        feed.sysexToFirmware(Pads4x4Spec.fxPadSysEx(action = 0, pad = action.pad, fxId = action.fxId))
                    }
                } else {
                    feed.sysexToFirmware(Pads4x4Spec.fxPadSysEx(action = 0, pad = action.pad, fxId = action.fxId))
                }
                flashPadTick[padIdx] = System.currentTimeMillis()
            }
            is Pads4x4Spec.PadAction.ArpSnapshot -> {
                val trk = ui.activePart.coerceIn(0, 7)
                feed.sysexToFirmware(
                    if (action.save) WorkstationSysEx.arpSnapSave(trk, action.slot)
                    else WorkstationSysEx.arpSnapRecall(trk, action.slot)
                )
                flashPadTick[padIdx] = System.currentTimeMillis()
                val verb = if (action.save) "Saved" else "Recalled"
                feed.toast.show("Arp Snap ${action.slot + 1} $verb", ToastCenter.Tone.NEUTRAL, 1.3)
                if (action.save) saveArmed = false
            }
            is Pads4x4Spec.PadAction.WaypointsFav -> {
                val trk = ui.activePart.coerceIn(0, 7)
                feed.sysexToFirmware(Pads4x4Spec.waypointsFavSysEx(trk, action.slot, action.save))
                flashPadTick[padIdx] = System.currentTimeMillis()
                val verb = if (action.save) "Saved" else "Recalled"
                feed.toast.show("Waypoint Fav ${action.slot + 1} $verb", ToastCenter.Tone.NEUTRAL, 1.3)
                if (action.save) saveArmed = false
            }
            is Pads4x4Spec.PadAction.WaypointsCorner -> {
                val trk = ui.activePart.coerceIn(0, 7)
                feed.sysexToFirmware(Pads4x4Spec.waypointsCornerSysEx(trk, action.corner, action.capture))
                flashPadTick[padIdx] = System.currentTimeMillis()
                val cornerName = listOf("A", "B", "C", "D")[action.corner.coerceIn(0, 3)]
                feed.toast.show(
                    if (action.capture) "Captured Corner $cornerName" else "Morph -> Corner $cornerName",
                    ToastCenter.Tone.NEUTRAL,
                    1.3,
                )
                if (action.capture) saveArmed = false
            }
            is Pads4x4Spec.PadAction.WaypointsOrbit -> {
                val trk = ui.activePart.coerceIn(0, 7)
                feed.sysexToFirmware(Pads4x4Spec.waypointsOrbitSysEx(trk, action.orbitOn, action.shape))
                flashPadTick[padIdx] = System.currentTimeMillis()
            }
            is Pads4x4Spec.PadAction.SliceChop -> {
                val trk = ui.activePart.coerceIn(0, 7)
                if (saveArmed) {
                    // Lazy Chop: pad 0 arms/disarms, any other pad taps a live chop boundary
                    if (action.sliceIdx == 0) {
                        feed.sysexToFirmware(WorkstationSysEx.sliceLazyChop(trk, cmd = 1))
                        feed.toast.show("Lazy Chop Armed — tap pads on beat", ToastCenter.Tone.OK, 1.5)
                    } else {
                        feed.sysexToFirmware(WorkstationSysEx.sliceLazyChop(trk, cmd = 2))
                    }
                } else {
                    sendMidiNoteOn(action.channel, action.midiNote, vel)
                }
                flashPadTick[padIdx] = System.currentTimeMillis()
            }
            is Pads4x4Spec.PadAction.FixedVelNote -> {
                sendMidiNoteOn(action.channel, action.midiNote, action.fixedVel)
                flashPadTick[padIdx] = System.currentTimeMillis()
            }
            is Pads4x4Spec.PadAction.TrackMuteToggle -> {
                // v5.35: atomic mute toggle preserving level, pan & FX sends (zero CC 80..87 hijack)
                feed.sysexToFirmware(WorkstationSysEx.seqTrackMuteToggle(action.trackIdx))
                feed.requestTelemRefresh(immediate = true)
                flashPadTick[padIdx] = System.currentTimeMillis()
            }
            is Pads4x4Spec.PadAction.SceneLaunch -> {
                feed.sysexToFirmware(WorkstationSysEx.sceneLaunch(action.sceneIdx))
                flashPadTick[padIdx] = System.currentTimeMillis()
            }
        }
    }

    LaunchedEffect(flashPadTick.size) {
        if (flashPadTick.isNotEmpty()) {
            delay(220L)
            val cutoff = System.currentTimeMillis() - 180L
            for (k in flashPadTick.keys.toList()) {
                if ((flashPadTick[k] ?: 0L) <= cutoff) flashPadTick.remove(k)
            }
        }
    }

    LaunchedEffect(hiHatChokeFlash) {
        if (hiHatChokeFlash) {
            delay(220L)
            hiHatChokeFlash = false
        }
    }

    // Core BPM-synced Note Repeat is ticked in firmware/src/fx.c (ul_nr_tick_block); sync rate changes below.
    LaunchedEffect(drumRepeatRate, ui.activePart) {
        if (drumRepeatRate == DrumRepeatRate.OFF) {
            feed.sysexToFirmware(WorkstationSysEx.beatNoteRepeat(ui.activePart.coerceIn(0, 7), 0, 0, 0, false))
        }
    }

    DisposableEffect(subMode, rootPc, octave, scale, drumTarget, ui.activePart, sampleBank) {
        onDispose {
            releaseAllPads()
            if (subMode == Pads4x4SubMode.FX_PADS) {
                clearAllLatchedFx()
            }
        }
    }

    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val curGeo by rememberUpdatedState(g)
    val curDesc by rememberUpdatedState(descriptors)

    Box(
        modifier
            .size(w.dp, h.dp)
            .testTag("pads-4x4")
            .semantics { contentDescription = "4 by 4 RGB Performance Pads (${subMode.title})" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val d = density
            well(theme.bed.color, g.radius * d, 3f * d, 0.24f)
            for (i in 0 until Pads4x4Spec.PAD_COUNT) {
                val cell = g.pads[i]
                val desc = descriptors[i]
                val vel = pressedPadVel[i]
                val down = vel != null
                val flashed = flashPadTick.containsKey(i) || latchedFxPads.containsKey(i)
                val styledAccent = Pads4x4Spec.padAccentForStyle(i, desc.accent, ui.padLedStyle, ledPhase).color
                drawRgbPad(
                    cell = cell,
                    desc = desc,
                    d = d,
                    kp = kp,
                    theme = theme,
                    down = down,
                    vel = vel ?: Pads4x4Spec.DEFAULT_VEL,
                    flashed = flashed,
                    measurer = measurer,
                    overrideAccent = styledAccent,
                )
            }
        }

        // Header pill row inside the pad bay
        PadsHeaderBar(
            g = g,
            theme = theme,
            subMode = subMode,
            rootPc = rootPc,
            octave = octave,
            scale = scale,
            drumTarget = drumTarget,
            drumRepeatRate = drumRepeatRate,
            hiHatChokeFlash = hiHatChokeFlash,
            sampleBank = sampleBank,
            fxLatchMode = fxLatchMode,
            ledStyle = ui.padLedStyle,
            activePart = ui.activePart,
            saveArmed = saveArmed,
            genLabOpen = ui.genLabOpen,
            onSelectSubMode = { next ->
                if (next != subMode) {
                    releaseAllPads()
                    if (subMode == Pads4x4SubMode.FX_PADS) clearAllLatchedFx()
                    saveArmed = false
                    subMode = next
                }
            },
            onCycleRoot = {
                releaseAllPads()
                rootPc = (rootPc + 1) % 12
            },
            onCycleScale = {
                releaseAllPads()
                scale = scale.next()
            },
            onOctaveDelta = { delta ->
                releaseAllPads()
                octave = (octave + delta).coerceIn(1, 5)
            },
            onToggleDrumChannel = {
                releaseAllPads()
                drumTarget = drumTarget.next()
            },
            onCycleDrumRepeat = {
                drumRepeatRate = drumRepeatRate.next()
                feed.sysexToFirmware(
                    WorkstationSysEx.beatNoteRepeat(
                        trk = ui.activePart.coerceIn(0, 7),
                        rate = drumRepeatRate.coreId,
                        vel = Pads4x4Spec.DEFAULT_VEL,
                        note = 36,
                        gateOn = false,
                    ),
                )
            },
            onCycleSampleBank = {
                releaseAllPads()
                sampleBank = (sampleBank + 1) % 4
            },
            onToggleFxLatch = {
                if (fxLatchMode) clearAllLatchedFx()
                fxLatchMode = !fxLatchMode
            },
            onClearFx = {
                clearAllLatchedFx()
            },
            onCycleLedStyle = {
                ui.padLedStyle = ui.padLedStyle.next()
            },
            onToggleSaveArm = { saveArmed = !saveArmed },
            onToggleGenLab = { ui.genLabOpen = !ui.genLabOpen },
        )

        // Multi-touch pad grid
        Box(
            Modifier
                .place(g.gridRect)
                .testTag("pads-grid")
                .pointerInput(subMode) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val gg = curGeo
                            val dd = curDesc
                            for (c in ev.changes) {
                                val px = c.position.x / density + gg.gridRect.x
                                val py = c.position.y / density + gg.gridRect.y
                                val id = c.id
                                if (c.pressed && !c.previousPressed) {
                                    if (feed.learnActive) continue
                                    val cell = gg.padNear(px, py) ?: continue
                                    val desc = dd[cell.index]
                                    val vel = if (feed.expressiveVelocity) gg.velocityFor(cell, py) else Pads4x4Spec.DEFAULT_VEL
                                    pointerPads[id] = cell.index to desc.action
                                    triggerActionDown(cell.index, desc.action, vel)
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    c.consume()
                                } else if (c.pressed) {
                                    c.consume()
                                } else if (!c.pressed && c.previousPressed) {
                                    pointerPads.remove(id)?.let { (idx, action) ->
                                        if (pointerPads.values.none { it.first == idx }) {
                                            pressedPadVel.remove(idx)
                                        }
                                        releaseAction(action)
                                    }
                                    c.consume()
                                }
                            }
                        }
                    }
                },
        )

        if (ui.genLabOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.80f))
                    .padding(6.dp)
                    .testTag("pads-genlab-overlay"),
                contentAlignment = Alignment.TopCenter,
            ) {
                GenLabInteractiveCard(
                    ui = ui,
                    feed = feed,
                    theme = theme,
                    onClose = { ui.genLabOpen = false },
                )
            }
        }
    }
}

@Composable
private fun PadsHeaderBar(
    g: Pads4x4Geometry,
    theme: Theme,
    subMode: Pads4x4SubMode,
    rootPc: Int,
    octave: Int,
    scale: PadScale,
    drumTarget: DrumChannelTarget,
    drumRepeatRate: DrumRepeatRate,
    hiHatChokeFlash: Boolean,
    sampleBank: Int,
    fxLatchMode: Boolean,
    ledStyle: PadLedStyle,
    activePart: Int,
    saveArmed: Boolean,
    genLabOpen: Boolean,
    onSelectSubMode: (Pads4x4SubMode) -> Unit,
    onCycleRoot: () -> Unit,
    onCycleScale: () -> Unit,
    onOctaveDelta: (Int) -> Unit,
    onToggleDrumChannel: () -> Unit,
    onCycleDrumRepeat: () -> Unit,
    onCycleSampleBank: () -> Unit,
    onToggleFxLatch: () -> Unit,
    onClearFx: () -> Unit,
    onCycleLedStyle: () -> Unit,
    onToggleSaveArm: () -> Unit,
    onToggleGenLab: () -> Unit,
) {
    val hr = g.headerRect
    val f = KeybedGeometry.clamp(hr.h * 0.40f, 7f, 11f)
    Row(
        Modifier
            .place(hr)
            .testTag("pads-header-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (m in Pads4x4SubMode.entries) {
            SurfaceHeaderPill(
                text = m.pillLabel,
                theme = theme,
                fontSize = f,
                active = m == subMode,
                tag = "pads-mode-${m.raw}",
            ) { onSelectSubMode(m) }
        }

        Spacer(Modifier.weight(1f))

        when (subMode) {
            Pads4x4SubMode.SCALE_CHORDS -> {
                SurfaceHeaderPill(
                    text = "${Pads4x4Spec.rootName(rootPc)}$octave ${scale.shortName}",
                    theme = theme,
                    fontSize = f,
                    active = false,
                    tag = "pads-scale-badge",
                ) { onCycleRoot() }
                SurfaceHeaderPill(
                    text = scale.shortName,
                    theme = theme,
                    fontSize = f,
                    active = false,
                    tag = "pads-scale-cycle",
                ) { onCycleScale() }
                SurfaceHeaderPill(
                    text = "−",
                    theme = theme,
                    fontSize = f,
                    enabled = octave > 1,
                    tag = "pads-oct-down",
                ) { onOctaveDelta(-1) }
                SurfaceHeaderPill(
                    text = "+",
                    theme = theme,
                    fontSize = f,
                    enabled = octave < 5,
                    tag = "pads-oct-up",
                ) { onOctaveDelta(1) }
            }
            Pads4x4SubMode.DRUMS -> {
                SurfaceHeaderPill(
                    text = drumTarget.pillLabel,
                    theme = theme,
                    fontSize = f,
                    active = drumTarget == DrumChannelTarget.GM_CH10,
                    tag = "pads-drum-ch",
                ) { onToggleDrumChannel() }
                SurfaceHeaderPill(
                    text = drumRepeatRate.pillLabel,
                    theme = theme,
                    fontSize = f,
                    active = drumRepeatRate != DrumRepeatRate.OFF,
                    tag = "pads-drum-repeat",
                ) { onCycleDrumRepeat() }
                SurfaceBadgePill(
                    text = if (hiHatChokeFlash) "HH CHK*" else "HH CHK",
                    theme = theme,
                    fontSize = f,
                    tag = "pads-drum-choke",
                )
            }
            Pads4x4SubMode.SAMPLES -> {
                SurfaceHeaderPill(
                    text = "BANK ${sampleBank + 1}",
                    theme = theme,
                    fontSize = f,
                    active = false,
                    tag = "pads-sample-bank",
                ) { onCycleSampleBank() }
                SurfaceHeaderPill(
                    text = if (saveArmed) "SAVE ●" else "SAVE",
                    theme = theme,
                    fontSize = f,
                    active = saveArmed,
                    tag = "pads-save-arm",
                ) { onToggleSaveArm() }
            }
            Pads4x4SubMode.FX_PADS -> {
                SurfaceHeaderPill(
                    text = if (fxLatchMode) "LATCH" else "MOM",
                    theme = theme,
                    fontSize = f,
                    active = fxLatchMode,
                    tag = "pads-fx-latch",
                ) { onToggleFxLatch() }
                SurfaceHeaderPill(
                    text = "CLR FX",
                    theme = theme,
                    fontSize = f,
                    active = false,
                    tag = "pads-fx-clear",
                ) { onClearFx() }
            }
            Pads4x4SubMode.SLICES -> {
                SurfaceHeaderPill(
                    text = "BANK ${sampleBank + 1}",
                    theme = theme,
                    fontSize = f,
                    active = false,
                    tag = "pads-slice-bank",
                ) { onCycleSampleBank() }
                SurfaceHeaderPill(
                    text = if (saveArmed) "CHOP ●" else "CHOP",
                    theme = theme,
                    fontSize = f,
                    active = saveArmed,
                    tag = "pads-slice-chop",
                ) { onToggleSaveArm() }
            }
            Pads4x4SubMode.LEVELS_16 -> {
                SurfaceBadgePill(
                    text = "16 VEL",
                    theme = theme,
                    fontSize = f,
                    tag = "pads-16lvl-badge",
                )
            }
            Pads4x4SubMode.MUTE_LAUNCH -> {
                SurfaceBadgePill(
                    text = "T1-8 / S1-8",
                    theme = theme,
                    fontSize = f,
                    tag = "pads-mute-launch-badge",
                )
            }
            Pads4x4SubMode.ARP_SNAPS, Pads4x4SubMode.WAYPOINTS -> {
                SurfaceBadgePill(
                    text = "T${activePart.coerceIn(0, 7) + 1}",
                    theme = theme,
                    fontSize = f,
                    tag = "pads-track-badge",
                )
                SurfaceHeaderPill(
                    text = if (saveArmed) "SAVE ●" else "SAVE",
                    theme = theme,
                    fontSize = f,
                    active = saveArmed,
                    tag = "pads-save-arm",
                ) { onToggleSaveArm() }
            }
        }
        SurfaceHeaderPill(
            text = when (ledStyle) {
                PadLedStyle.RAINBOW -> "LED:RNB"
                PadLedStyle.FAMILY -> "LED:FAM"
                PadLedStyle.BEAT_PULSE -> "LED:PLS"
            },
            theme = theme,
            fontSize = f,
            active = ledStyle != PadLedStyle.FAMILY,
            tag = "pads-led-style",
        ) { onCycleLedStyle() }
        SurfaceHeaderPill(
            text = "GEN LAB",
            theme = theme,
            fontSize = f,
            active = genLabOpen,
            tag = "pads-gen-lab",
        ) { onToggleGenLab() }
    }
}

private fun DrawScope.drawRgbPad(
    cell: Pads4x4Geometry.PadCell,
    desc: Pads4x4Spec.PadDescriptor,
    d: Float,
    kp: KeybedPalette,
    theme: Theme,
    down: Boolean,
    vel: Int,
    flashed: Boolean,
    measurer: TextMeasurer,
    overrideAccent: Color = desc.accent.color,
) {
    val r = cell.rect
    val dy = if (down) 1.3f * d else 0f
    val xPx = r.x * d
    val yPx = r.y * d + dy
    val wPx = r.w * d
    val hPx = max(6f * d, r.h * d - dy)
    val cr = CornerRadius(cell.radius * d)
    val accent = overrideAccent
    val active = down || flashed
    val velNorm = ((vel - Pads4x4Spec.VEL_MIN).toFloat() / (Pads4x4Spec.VEL_MAX - Pads4x4Spec.VEL_MIN)).coerceIn(0f, 1f)
    val glowStrength = if (down) 0.65f + 0.35f * velNorm else if (flashed) 0.78f else 0f

    // Subtle drop recess
    drawRoundRect(
        color = Color.Black.copy(alpha = if (down) 0.25f else 0.48f),
        topLeft = Offset(xPx, r.y * d + 2.2f * d),
        size = Size(wPx, r.h * d),
        cornerRadius = cr,
    )

    val padPath = Path().apply { addRoundRect(RoundRect(xPx, yPx, xPx + wPx, yPx + hPx, cr)) }
    val baseTop = lerp(theme.key.color, kp.wellBg.color, 0.35f)
    val baseBot = lerp(theme.lo.color, kp.wellBg.color, 0.55f)
    val topCol = if (active) lerp(baseTop, accent, 0.36f * glowStrength) else lerp(baseTop, accent, 0.12f)
    val botCol = if (active) lerp(baseBot, accent, 0.24f * glowStrength) else lerp(baseBot, accent, 0.08f)

    clipPath(padPath) {
        drawRect(
            brush = Brush.verticalGradient(colors = listOf(topCol, botCol), startY = yPx, endY = yPx + hPx),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, hPx),
        )
        // Top highlight bevel
        drawRect(
            color = Color.White.copy(alpha = if (active) 0.24f else 0.10f),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, max(1f, 1.2f * d)),
        )
        // Inner RGB glow wash when pressed
        if (active) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.42f * glowStrength), Color.Transparent),
                    center = Offset(xPx + wPx / 2f, yPx + hPx / 2f),
                    radius = max(wPx, hPx) * 0.75f,
                ),
                topLeft = Offset(xPx, yPx),
                size = Size(wPx, hPx),
            )
        }
        // Bottom RGB LED accent bar
        val barH = max(2f * d, min(3.5f * d, hPx * 0.12f))
        val barW = max(6f * d, wPx * 0.56f)
        val barX = xPx + (wPx - barW) / 2f
        val barY = yPx + hPx - barH - 2.5f * d
        if (active) {
            glowRoundRect(accent.copy(alpha = 0.95f), barX, barY, barW, barH, barH * 0.5f, 5f * d)
        } else {
            drawRoundRect(
                color = accent.copy(alpha = 0.58f),
                topLeft = Offset(barX, barY),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barH * 0.5f),
            )
        }
    }

    // Perimeter RGB border
    drawRoundRect(
        color = accent.copy(alpha = if (active) 0.92f else 0.34f),
        topLeft = Offset(xPx, yPx),
        size = Size(wPx, hPx),
        cornerRadius = cr,
        style = Stroke(width = (if (active) 1.6f else 1.0f) * d),
    )

    // Primary pad label + subtle sub-label
    val lblFont = KeybedGeometry.clamp(min(r.w * 0.20f, r.h * 0.30f), 7f, 12.5f)
    val subFont = KeybedGeometry.clamp(lblFont * 0.68f, 5.5f, 8.5f)
    val mainStyle = TextStyle(
        fontFamily = RfmFonts.hardware,
        fontSize = (lblFont * d).toSp(),
        color = if (active) Color.White else theme.keyText.color.copy(alpha = 0.92f),
    )
    val mainLayout = measurer.measure(desc.label, mainStyle)
    val showSub = r.h >= 28f && desc.subLabel.isNotBlank()
    val mainY = if (showSub) {
        yPx + hPx * 0.40f - mainLayout.size.height / 2f
    } else {
        yPx + hPx * 0.44f - mainLayout.size.height / 2f
    }
    drawText(
        mainLayout,
        topLeft = Offset(xPx + (wPx - mainLayout.size.width) / 2f, mainY),
    )
    if (showSub) {
        val subStyle = TextStyle(
            fontFamily = RfmFonts.mono,
            fontSize = (subFont * d).toSp(),
            color = accent.copy(alpha = if (active) 0.96f else 0.76f),
        )
        val subLayout = measurer.measure(desc.subLabel, subStyle)
        drawText(
            subLayout,
            topLeft = Offset(
                xPx + (wPx - subLayout.size.width) / 2f,
                yPx + hPx * 0.67f - subLayout.size.height / 2f,
            ),
        )
    }
}

// ---------------------------------------------------------------- Compose UI: 16-Step Skiff

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StepStrip16View(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    w: Float,
    h: Float,
    keybedTheme: KeybedTheme = KeybedThemeStore.current,
    modifier: Modifier = Modifier,
) {
    var page by remember { mutableIntStateOf(0) }
    var triggerMode by remember { mutableStateOf(SkiffTriggerMode.STEP) }
    var lastSelectedStep by remember { mutableIntStateOf(-1) }
    var pLockStepIndex by remember { mutableStateOf<Int?>(null) }
    val pointerSteps = remember { HashMap<PointerId, Int>() }
    val pressedSteps = remember { mutableStateMapOf<Int, Int>() }
    val scope = rememberCoroutineScope()

    val g = remember(w, h) { StepStrip16Geometry(PSize(w, h)) }
    val kp = remember(keybedTheme, theme) { keybedTheme.paletteFor(theme) }
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val curGeo by rememberUpdatedState(g)
    val curMode by rememberUpdatedState(triggerMode)
    val curPage by rememberUpdatedState(page)

    fun triggerStepDown(step: Int, vel: Int, mode: SkiffTriggerMode) {
        val hwKey = StepStripSpec.hwKeyIndexForStep(step)
        val midi = StepStripSpec.midiNoteForStep(step)
        pressedSteps[step] = vel
        lastSelectedStep = step
        when (mode) {
            SkiffTriggerMode.STEP -> {
                if (feed.host != null) {
                    feed.key(hwKey, true, vel)
                } else {
                    feed.midiToFirmware(MidiNoteUtil.noteOnBytes(midi, vel, ui.activePart.coerceIn(0, 7)))
                }
            }
            SkiffTriggerMode.TOUCH -> {
                val fbW = feed.displayWidth.coerceAtLeast(240)
                val fbH = feed.displayHeight.coerceAtLeast(240)
                val (tx, ty) = StepStripSpec.footerTouchPoint(step, fbW, fbH)
                if (feed.hasTouch1) {
                    feed.touch(RfmEngine.TOUCH_DOWN, tx, ty, pointerId = 0)
                } else {
                    feed.key(hwKey, true, vel)
                }
            }
            SkiffTriggerMode.MIDI -> {
                feed.midiToFirmware(MidiNoteUtil.noteOnBytes(midi, vel, ui.activePart.coerceIn(0, 7)))
            }
        }
    }

    fun triggerStepUp(step: Int, mode: SkiffTriggerMode) {
        val hwKey = StepStripSpec.hwKeyIndexForStep(step)
        val midi = StepStripSpec.midiNoteForStep(step)
        pressedSteps.remove(step)
        when (mode) {
            SkiffTriggerMode.STEP -> {
                if (feed.host != null) {
                    feed.key(hwKey, false)
                } else {
                    feed.midiToFirmware(MidiNoteUtil.noteOffBytes(midi, ui.activePart.coerceIn(0, 7)))
                }
            }
            SkiffTriggerMode.TOUCH -> {
                val fbW = feed.displayWidth.coerceAtLeast(240)
                val fbH = feed.displayHeight.coerceAtLeast(240)
                val (tx, ty) = StepStripSpec.footerTouchPoint(step, fbW, fbH)
                if (feed.hasTouch1) {
                    feed.touch(RfmEngine.TOUCH_UP, tx, ty, pointerId = 0)
                } else {
                    feed.key(hwKey, false)
                }
            }
            SkiffTriggerMode.MIDI -> {
                feed.midiToFirmware(MidiNoteUtil.noteOffBytes(midi, ui.activePart.coerceIn(0, 7)))
            }
        }
    }

    fun releaseAllSteps() {
        for ((_, step) in pointerSteps) {
            triggerStepUp(step, triggerMode)
        }
        pointerSteps.clear()
        pressedSteps.clear()
    }

    DisposableEffect(triggerMode) {
        onDispose { releaseAllSteps() }
    }

    Box(
        modifier
            .size(w.dp, h.dp)
            .testTag("step-strip-16")
            .semantics { contentDescription = "16-Step Skiff sequencer surface, page ${page + 1}" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val d = density
            well(theme.bed.color, g.radius * d, 3f * d, 0.24f)
            feed.lights.version
            val L = feed.lights
            for (cell in g.steps) {
                val hwLevel = L.keys[cell.hwKeyIndex]
                val hwDown = L.keyDown(cell.hwKeyIndex)
                val localVel = pressedSteps[cell.stepIndex]
                val down = hwDown || localVel != null
                val selected = cell.stepIndex == lastSelectedStep
                val stepNum = StepStripSpec.displayStepNumber(cell.stepIndex, page)
                drawSkiffStepPad(
                    cell = cell,
                    stepNumber = stepNum,
                    d = d,
                    kp = kp,
                    theme = theme,
                    down = down,
                    selected = selected,
                    hwLevel = hwLevel,
                    measurer = measurer,
                )
            }
        }

        // Top Skiff header bar
        SkiffHeaderBar(
            g = g,
            theme = theme,
            feed = feed,
            page = page,
            triggerMode = triggerMode,
            genLabOpen = ui.genLabOpen,
            onPrevPage = { page = (page + StepStripSpec.PAGE_COUNT - 1) % StepStripSpec.PAGE_COUNT },
            onNextPage = { page = (page + 1) % StepStripSpec.PAGE_COUNT },
            onCycleTriggerMode = {
                releaseAllSteps()
                triggerMode = triggerMode.next()
            },
            onToggleGenLab = { ui.genLabOpen = !ui.genLabOpen },
        )

        // Touch surface over the 16 step pads (combinedClickable in STEP mode; expressive pointerInput in TOUCH/MIDI)
        if (triggerMode == SkiffTriggerMode.STEP) {
            Box(
                Modifier
                    .place(g.stripRect)
                    .testTag("skiff-strip"),
            ) {
                for (cell in g.steps) {
                    val localRect = PRect(
                        x = cell.rect.x - g.stripRect.x,
                        y = cell.rect.y - g.stripRect.y,
                        w = cell.rect.w,
                        h = cell.rect.h,
                    )
                    val absStep = StepStripSpec.displayStepNumber(cell.stepIndex, page) - 1
                    Box(
                        Modifier
                            .place(localRect)
                            .combinedClickable(
                                interactionSource = remember(cell.stepIndex) { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (!feed.learnActive) {
                                        triggerStepDown(cell.stepIndex, 104, SkiffTriggerMode.STEP)
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        scope.launch {
                                            delay(30L)
                                            triggerStepUp(cell.stepIndex, SkiffTriggerMode.STEP)
                                        }
                                    }
                                },
                                onLongClick = {
                                    if (!feed.learnActive) {
                                        lastSelectedStep = cell.stepIndex
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        pLockStepIndex = absStep
                                    }
                                },
                            )
                            .testTag("skiff-step-${cell.stepIndex + 1}")
                            .semantics {
                                contentDescription = "Step ${absStep + 1}, tap to toggle or long-press for P-Lock"
                                role = Role.Button
                            },
                    )
                }
            }
        } else {
            Box(
                Modifier
                    .place(g.stripRect)
                    .testTag("skiff-strip")
                    .pointerInput(Unit) {
                        var longPressJob: Job? = null
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val gg = curGeo
                                val md = curMode
                                val pg = curPage
                                for (c in ev.changes) {
                                    val px = c.position.x / density + gg.stripRect.x
                                    val py = c.position.y / density + gg.stripRect.y
                                    val id = c.id
                                    if (c.pressed && !c.previousPressed) {
                                        if (feed.learnActive) continue
                                        val cell = gg.stepNear(px, py) ?: continue
                                        val vel = if (feed.expressiveVelocity) gg.velocityFor(cell, py) else 104
                                        pointerSteps[id] = cell.stepIndex
                                        triggerStepDown(cell.stepIndex, vel, md)
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        longPressJob?.cancel()
                                        val targetCell = cell
                                        longPressJob = scope.launch {
                                            delay(viewConfiguration.longPressTimeoutMillis)
                                            if (pointerSteps[id] == targetCell.stepIndex) {
                                                pointerSteps.remove(id)
                                                triggerStepUp(targetCell.stepIndex, md)
                                                lastSelectedStep = targetCell.stepIndex
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                pLockStepIndex = StepStripSpec.displayStepNumber(targetCell.stepIndex, pg) - 1
                                            }
                                        }
                                        c.consume()
                                    } else if (c.pressed) {
                                        val cell = gg.stepNear(px, py) ?: continue
                                        val old = pointerSteps[id]
                                        if (old != null && old != cell.stepIndex) {
                                            longPressJob?.cancel()
                                            longPressJob = null
                                            val vel = if (feed.expressiveVelocity) gg.velocityFor(cell, py) else 104
                                            pointerSteps[id] = cell.stepIndex
                                            triggerStepUp(old, md)
                                            triggerStepDown(cell.stepIndex, vel, md)
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                        c.consume()
                                    } else if (!c.pressed && c.previousPressed) {
                                        longPressJob?.cancel()
                                        longPressJob = null
                                        pointerSteps.remove(id)?.let { step ->
                                            triggerStepUp(step, md)
                                        }
                                        c.consume()
                                    }
                                }
                            }
                        }
                    },
            )
        }

        val activePLockStep = pLockStepIndex
        if (activePLockStep != null) {
            StepPLockOverlay(
                theme = theme,
                feed = feed,
                ui = ui,
                initialStepIndex = activePLockStep,
                onStepIndexChanged = { nextIdx ->
                    page = (nextIdx / StepStripSpec.STEP_COUNT).coerceIn(0, StepStripSpec.PAGE_COUNT - 1)
                    lastSelectedStep = nextIdx % StepStripSpec.STEP_COUNT
                    pLockStepIndex = nextIdx
                },
                onDismiss = { pLockStepIndex = null },
            )
        } else if (ui.genLabOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.80f))
                    .padding(6.dp)
                    .testTag("skiff-genlab-overlay"),
                contentAlignment = Alignment.TopCenter,
            ) {
                GenLabInteractiveCard(
                    ui = ui,
                    feed = feed,
                    theme = theme,
                    onClose = { ui.genLabOpen = false },
                )
            }
        }
    }
}

@Composable
private fun SkiffHeaderBar(
    g: StepStrip16Geometry,
    theme: Theme,
    feed: PanelFeed,
    page: Int,
    triggerMode: SkiffTriggerMode,
    genLabOpen: Boolean,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onCycleTriggerMode: () -> Unit,
    onToggleGenLab: () -> Unit,
) {
    feed.lights.version
    val playing = LedLevel.lit(feed.lights.playGreen)
    val hr = g.headerRect
    val f = KeybedGeometry.clamp(hr.h * 0.42f, 7.5f, 11f)
    Row(
        Modifier
            .place(hr)
            .testTag("skiff-header-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.24f))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (playing) Palette.playGlyph else theme.label.color.copy(alpha = 0.30f))
            )
            BasicText(
                "16-STEP SKIFF",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(f),
                    letterSpacing = dsp(f * 0.05f),
                    color = theme.label.color.copy(alpha = 0.90f),
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(f)),
            )
        }

        SurfaceHeaderPill(text = "◀", theme = theme, fontSize = f, tag = "skiff-page-prev") { onPrevPage() }
        SurfaceHeaderPill(
            text = "PG ${page + 1}",
            theme = theme,
            fontSize = f,
            active = page > 0,
            tag = "skiff-page-badge",
        ) { onNextPage() }
        SurfaceHeaderPill(text = "▶", theme = theme, fontSize = f, tag = "skiff-page-next") { onNextPage() }

        Spacer(Modifier.weight(1f))

        SurfaceHeaderPill(
            text = "MODE: ${triggerMode.pillLabel}",
            theme = theme,
            fontSize = f,
            active = triggerMode != SkiffTriggerMode.STEP,
            tag = "skiff-trigger-mode",
        ) { onCycleTriggerMode() }
        SurfaceHeaderPill(
            text = "GEN LAB",
            theme = theme,
            fontSize = f,
            active = genLabOpen,
            tag = "skiff-gen-lab",
        ) { onToggleGenLab() }
    }
}

private fun DrawScope.drawSkiffStepPad(
    cell: StepStrip16Geometry.StepCell,
    stepNumber: Int,
    d: Float,
    kp: KeybedPalette,
    theme: Theme,
    down: Boolean,
    selected: Boolean,
    hwLevel: Int,
    measurer: TextMeasurer,
) {
    val r = cell.rect
    val dy = if (down) 1.4f * d else 0f
    val xPx = r.x * d
    val yPx = r.y * d + dy
    val wPx = r.w * d
    val hPx = max(8f * d, r.h * d - dy)
    val cr = CornerRadius(cell.radius * d)

    val litPlayhead = LedLevel.lit(hwLevel)
    val ledAlpha = LedLevel.alpha(hwLevel)
    val populated = !litPlayhead && ledAlpha > 0.05f
    val beatDown = cell.stepIndex % 4 == 0
    val glowCol = kp.activeGlow.color
    val playCol = theme.led.color

    // Drop recess
    drawRoundRect(
        color = Color.Black.copy(alpha = if (down) 0.25f else 0.45f),
        topLeft = Offset(xPx, r.y * d + 2.5f * d),
        size = Size(wPx, r.h * d),
        cornerRadius = cr,
    )

    val faceTop = when {
        down -> lerp(theme.key.color, glowCol, 0.35f)
        litPlayhead -> lerp(theme.key.color, playCol, 0.30f)
        populated -> lerp(theme.key.color, theme.hi.color, 0.24f)
        beatDown -> lerp(theme.key.color, theme.hi.color, 0.12f)
        else -> theme.key.color
    }
    val faceBot = lerp(faceTop, theme.lo.color, 0.42f)

    val padPath = Path().apply { addRoundRect(RoundRect(xPx, yPx, xPx + wPx, yPx + hPx, cr)) }
    clipPath(padPath) {
        drawRect(
            brush = Brush.verticalGradient(colors = listOf(faceTop, faceBot), startY = yPx, endY = yPx + hPx),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, hPx),
        )
        drawRect(
            color = Color.White.copy(alpha = if (down || litPlayhead) 0.24f else 0.12f),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, max(1f, 1.2f * d)),
        )

        // Tactile LED window near top of each step key
        val ledW = max(4f * d, wPx * 0.54f)
        val ledH = KeybedGeometry.clamp(hPx * 0.12f, 3f * d, 7f * d)
        val ledX = xPx + (wPx - ledW) / 2f
        val ledY = yPx + max(4f * d, hPx * 0.12f)
        when {
            down || litPlayhead -> {
                val c = if (litPlayhead) playCol else glowCol
                glowRoundRect(c, ledX, ledY, ledW, ledH, ledH * 0.5f, 5f * d)
            }
            populated -> {
                drawRoundRect(
                    color = playCol.copy(alpha = max(0.35f, ledAlpha)),
                    topLeft = Offset(ledX, ledY),
                    size = Size(ledW, ledH),
                    cornerRadius = CornerRadius(ledH * 0.5f),
                )
            }
            else -> {
                drawRoundRect(
                    color = theme.ledOff.color.copy(alpha = 0.65f),
                    topLeft = Offset(ledX, ledY),
                    size = Size(ledW, ledH),
                    cornerRadius = CornerRadius(ledH * 0.5f),
                )
            }
        }
    }

    val borderColor = when {
        down -> glowCol.copy(alpha = 0.92f)
        litPlayhead -> playCol.copy(alpha = 0.92f)
        selected -> theme.hi.color.copy(alpha = 0.65f)
        else -> theme.hi.color.copy(alpha = 0.20f)
    }
    drawRoundRect(
        color = borderColor,
        topLeft = Offset(xPx, yPx),
        size = Size(wPx, hPx),
        cornerRadius = cr,
        style = Stroke(width = (if (down || litPlayhead) 1.6f else 1.0f) * d),
    )

    // Step number label (1..16 / 17..32 ...)
    if (r.w >= 11f) {
        val nf = KeybedGeometry.clamp(min(r.w * 0.34f, r.h * 0.22f), 6.5f, 11.5f)
        val txtColor = when {
            down || litPlayhead -> Color.White
            beatDown -> theme.keyText.color.copy(alpha = 0.95f)
            else -> theme.keyText.color.copy(alpha = 0.72f)
        }
        val t = measurer.measure(
            "$stepNumber",
            TextStyle(fontFamily = RfmFonts.hardware, fontSize = (nf * d).toSp(), color = txtColor),
        )
        drawText(
            t,
            topLeft = Offset(
                xPx + (wPx - t.size.width) / 2f,
                yPx + hPx * 0.66f - t.size.height / 2f,
            ),
        )
    }
}

// ---------------------------------------------------------------- Shared Header Pills

@Composable
private fun SurfaceHeaderPill(
    text: String,
    theme: Theme,
    fontSize: Float,
    enabled: Boolean = true,
    active: Boolean = false,
    tag: String,
    onClick: () -> Unit,
) {
    val bg = when {
        active -> theme.led.color.copy(alpha = 0.90f)
        enabled -> theme.key.color
        else -> Color.Black.copy(alpha = 0.16f)
    }
    val fg = when {
        active -> Palette.sheetBackground
        enabled -> theme.keyText.color
        else -> theme.label.color.copy(alpha = 0.32f)
    }
    Box(
        Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, theme.hi.color.copy(alpha = if (enabled) 0.20f else 0.06f), RoundedCornerShape(50))
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) { onClick() }
            .padding(horizontal = 7.dp)
            .testTag(tag)
            .semantics { role = Role.Button; contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize),
                letterSpacing = dsp(fontSize * 0.04f),
                color = fg,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun SurfaceBadgePill(
    text: String,
    theme: Theme,
    fontSize: Float,
    tag: String,
) {
    Box(
        Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.24f))
            .padding(horizontal = 7.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize),
                letterSpacing = dsp(fontSize * 0.04f),
                color = theme.label.color.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}
