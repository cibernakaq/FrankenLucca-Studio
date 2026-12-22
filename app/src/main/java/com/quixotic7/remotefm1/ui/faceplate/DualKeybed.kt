// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation keybed: Compact Test strip (default for external controller use) & Dual-Row 8-Octave (C0..C8) zoomable keyboard.
package com.quixotic7.remotefm1.ui.faceplate

import android.content.Context
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure-Kotlin MIDI note & 8-octave (C0..C8) natural/sharp mapping helpers. */
object MidiNoteUtil {
    const val MIDI_C0 = 12
    const val MIDI_C8 = 108
    const val TOTAL_NATURALS_8OCT = 57
    const val HW_MIN_MIDI = 53 // F3
    const val HW_MAX_MIDI = 79 // G5
    const val HW_KEY_COUNT = 27
    const val HW_NATURALS_COUNT = 16
    const val HW_BASE_NATURAL_INDEX = 24 // F3 in 0..56

    private val NATURAL_SEMITONES = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val PC_TO_NATURAL_STEP = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun naturalIndexToMidi(natIdx: Int): Int {
        val clamped = natIdx.coerceIn(0, TOTAL_NATURALS_8OCT - 1)
        val oct = clamped / 7
        val step = clamped % 7
        return MIDI_C0 + oct * 12 + NATURAL_SEMITONES[step]
    }

    fun midiToNaturalIndex(midi: Int): Int {
        val rel = midi.coerceIn(MIDI_C0, MIDI_C8) - MIDI_C0
        val oct = rel / 12
        val pc = rel % 12
        return (oct * 7 + PC_TO_NATURAL_STEP[pc]).coerceIn(0, TOTAL_NATURALS_8OCT - 1)
    }

    fun hasSharpAfter(midi: Int): Boolean {
        val pc = ((midi % 12) + 12) % 12
        return pc == 0 || pc == 2 || pc == 5 || pc == 7 || pc == 9
    }

    fun isNatural(midi: Int): Boolean {
        val pc = ((midi % 12) + 12) % 12
        return pc == 0 || pc == 2 || pc == 4 || pc == 5 || pc == 7 || pc == 9 || pc == 11
    }

    fun noteName(midi: Int): String {
        val m = midi.coerceIn(0, 127)
        val pc = m % 12
        val oct = (m / 12) - 1
        return "${NOTE_NAMES[pc]}$oct"
    }

    /** Returns 0..15 step index if [midi] is one of the 16 natural keys in F3..G5, else -1. */
    fun hwStepIndex(midi: Int): Int {
        if (midi !in HW_MIN_MIDI..HW_MAX_MIDI || !isNatural(midi)) return -1
        val hwIdx = midi - HW_MIN_MIDI
        return KeybedGeometry.NATURALS.indexOf(hwIdx)
    }

    fun noteOnBytes(midi: Int, velocity: Int, channel: Int = 0): ByteArray {
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf(
            (0x90 or ch).toByte(),
            midi.coerceIn(0, 127).toByte(),
            velocity.coerceIn(1, 127).toByte(),
        )
    }

    fun noteOffBytes(midi: Int, channel: Int = 0): ByteArray {
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf(
            (0x80 or ch).toByte(),
            midi.coerceIn(0, 127).toByte(),
            0.toByte(),
        )
    }

    /** True when unshifted `COMPACT_TEST` can drive `EV_KEY` (0..26, following `song.sel`) rather than MIDI channel bytes. */
    fun shouldUsePanelKey(mode: HostKeybedMode, compactOctShift: Int, hwIdx: Int): Boolean =
        mode == HostKeybedMode.COMPACT_TEST && compactOctShift == 0 && hwIdx in 0 until HW_KEY_COUNT
}

private fun drnd(v: Float): Float = Math.round(v).toFloat()

/**
 * Pure-Kotlin geometry for both Workstation keybed modes:
 * - [HostKeybedMode.COMPACT_TEST]: slim single-row audition strip (<= 25% viewport visual key height, F3..G5 default)
 * - [HostKeybedMode.DUAL_ROW_8OCT]: 2 stacked rows covering up to 8 octaves (C0..C8) with horizontal zoom (8..28 naturals/row)
 */
class DualKeybedGeometry(
    val size: PSize,
    val mode: HostKeybedMode,
    visibleNaturalsPerRow: Int = KeybedZoomPrefs.DEFAULT_TABLET,
    val compactOctaveShift: Int = 0,
    val panNaturalOffset: Float = -1f,
    stepMode: Boolean = false,
    val topRowOctOffset: Int = 0,
    val bottomRowOctOffset: Int = 0,
    val fwOctave: Int = 0,
) {
    data class Key(
        val midiNote: Int,
        val natural: Boolean,
        val row: Int,           // 0 = top (or sole row), 1 = bottom
        val hwKeyIndex: Int,    // 0..26 when midiNote in 53..79, else -1
        val stepIndex: Int,     // 0..15 when natural in F3..G5, else -1
        val rect: PRect,        // in DualKeybedGeometry coordinates (0..size.w, 0..size.h)
        val radius: Float,
        val ledW: Float,
        val ledH: Float,
    )

    data class RowInfo(
        val row: Int,
        val stage: PRect,
        val startNatural: Int,
        val countNaturals: Int,
        val baseMidi: Int,
        val endMidi: Int,
        val railHeight: Float = RAIL_HEIGHT_DP,
    )

    val pad: Float
    val gap: Float
    val radius: Float
    val headerRect: PRect
    val touchStage: PRect
    val visibleNaturals: Int
    val maxPanOffset: Float
    val effectivePanOffset: Float
    val rows: List<RowInfo>
    val keys: List<Key>

    /** Top-row base MIDI first, bottom-row base MIDI second (in DUAL_ROW_8OCT). */
    val rowBaseMidis: List<Int> get() = rows.map { it.baseMidi }

    private val stripScrollShiftX: Float

    init {
        val W = max(40f, size.w)
        val H = max(40f, size.h)
        radius = drnd(min(W, H) * 0.06f)

        if (mode == HostKeybedMode.COMPACT_TEST) {
            pad = KeybedGeometry.clamp(drnd(min(W, H) * 0.04f), 5f, 12f)
            gap = KeybedGeometry.clamp(W * 0.0022f, 1.5f, 2.5f)
            val headerH = KeybedGeometry.clamp(drnd(H * 0.17f), 20f, 32f)
            val headerGap = KeybedGeometry.clamp(drnd(H * 0.03f), 4f, 8f)
            val targetStageFrac = if (H < 170f) 0.68f else 0.72f
            val availForStage = max(32f, H - pad * 1.4f - headerH - headerGap)
            val stageH = min(drnd(H * targetStageFrac), availForStage)
            val stageY = H - pad * 0.7f - stageH
            val stageW = max(32f, W - 2f * pad)

            headerRect = PRect(pad, max(3f, stageY - headerGap - headerH), stageW, headerH)
            touchStage = PRect(pad, stageY, stageW, stageH)

            val compactVis = if (W >= 480f) MidiNoteUtil.HW_NATURALS_COUNT
            else visibleNaturalsPerRow.coerceIn(KeybedZoomPrefs.MIN, MidiNoteUtil.HW_NATURALS_COUNT)
            visibleNaturals = compactVis

            val totalShiftOct = (compactOctaveShift + fwOctave).coerceIn(-3, 3)
            val baseNat = (MidiNoteUtil.HW_BASE_NATURAL_INDEX + totalShiftOct * 7)
                .coerceIn(0, MidiNoteUtil.TOTAL_NATURALS_8OCT - MidiNoteUtil.HW_NATURALS_COUNT)
            maxPanOffset = (MidiNoteUtil.HW_NATURALS_COUNT - compactVis).coerceAtLeast(0).toFloat()
            val defPan = min(maxPanOffset, 4f)
            effectivePanOffset = if (panNaturalOffset < 0f) defPan else KeybedGeometry.clamp(panNaturalOffset, 0f, maxPanOffset)

            val pitch = (stageW + gap) / compactVis
            stripScrollShiftX = -effectivePanOffset * pitch

            val railH = min(RAIL_HEIGHT_DP, stageH * 0.08f)
            val startMidi = MidiNoteUtil.naturalIndexToMidi(baseNat)
            val endMidi = MidiNoteUtil.naturalIndexToMidi(baseNat + MidiNoteUtil.HW_NATURALS_COUNT - 1)
            val hwBase = if (compactOctaveShift == 0) startMidi else null
            rows = listOf(
                RowInfo(
                    row = 0,
                    stage = touchStage,
                    startNatural = baseNat,
                    countNaturals = MidiNoteUtil.HW_NATURALS_COUNT,
                    baseMidi = startMidi,
                    endMidi = endMidi,
                    railHeight = railH,
                )
            )
            keys = buildRowKeys(
                rowIndex = 0,
                stage = touchStage,
                railH = railH,
                startNatural = baseNat,
                countNaturals = MidiNoteUtil.HW_NATURALS_COUNT,
                pitch = pitch,
                xShift = stripScrollShiftX,
                stepMode = stepMode,
                hwBaseMidi = hwBase,
            )
        } else {
            pad = KeybedGeometry.clamp(drnd(min(W, H) * 0.035f), 5f, 12f)
            gap = KeybedGeometry.clamp(W * 0.0020f, 1.4f, 2.4f)
            val headerH = KeybedGeometry.clamp(drnd(H * 0.14f), 20f, 30f)
            val headerGap = KeybedGeometry.clamp(drnd(H * 0.03f), 3f, 8f)
            val rowGap = KeybedGeometry.clamp(drnd(H * 0.045f), 6f, 12f)
            val innerW = max(32f, W - 2f * pad)

            headerRect = PRect(pad, pad * 0.75f, innerW, headerH)
            val rowsTop = headerRect.maxY + headerGap
            val availRowsH = max(44f, H - rowsTop - pad * 0.75f)
            val rowH = (availRowsH - rowGap) / 2f

            val row0Stage = PRect(pad, rowsTop, innerW, rowH)
            val row1Stage = PRect(pad, row0Stage.maxY + rowGap, innerW, rowH)
            touchStage = PRect(pad, rowsTop, innerW, row1Stage.maxY - rowsTop)

            val vis = visibleNaturalsPerRow.coerceIn(KeybedZoomPrefs.MIN, KeybedZoomPrefs.MAX)
            visibleNaturals = vis

            val maxStart = (MidiNoteUtil.TOTAL_NATURALS_8OCT - vis).coerceAtLeast(0)
            // Contiguous ZERO-overlap default stride (e.g. tablet vis=14 -> Bottom C2..B3, Top C4..B5)
            val rowStride = vis
            val maxBottomPan = (maxStart - rowStride).coerceAtLeast(0)
            val defaultBottomPan = (if (vis >= 22) 0 else 14).coerceIn(0, maxBottomPan)

            maxPanOffset = maxBottomPan.toFloat()
            val panInt = if (panNaturalOffset < 0f) defaultBottomPan else panNaturalOffset.roundToInt().coerceIn(0, maxBottomPan)
            effectivePanOffset = panInt.toFloat()

            val botOff = bottomRowOctOffset.coerceIn(KeybedRowOctavePrefs.MIN, KeybedRowOctavePrefs.MAX) * 7
            val topOff = topRowOctOffset.coerceIn(KeybedRowOctavePrefs.MIN, KeybedRowOctavePrefs.MAX) * 7
            val bottomStart = (panInt + botOff).coerceIn(0, maxStart)
            val topStart = (panInt + rowStride + topOff).coerceIn(0, maxStart)

            val pitch = (innerW + gap) / vis
            stripScrollShiftX = 0f

            val railH = min(RAIL_HEIGHT_DP, rowH * 0.08f)
            val topInfo = RowInfo(
                row = 0,
                stage = row0Stage,
                startNatural = topStart,
                countNaturals = vis,
                baseMidi = MidiNoteUtil.naturalIndexToMidi(topStart),
                endMidi = MidiNoteUtil.naturalIndexToMidi(topStart + vis - 1),
                railHeight = railH,
            )
            val bottomInfo = RowInfo(
                row = 1,
                stage = row1Stage,
                startNatural = bottomStart,
                countNaturals = vis,
                baseMidi = MidiNoteUtil.naturalIndexToMidi(bottomStart),
                endMidi = MidiNoteUtil.naturalIndexToMidi(bottomStart + vis - 1),
                railHeight = railH,
            )
            rows = listOf(topInfo, bottomInfo)

            val allKeys = ArrayList<Key>(vis * 4)
            allKeys.addAll(buildRowKeys(0, row0Stage, railH, topStart, vis, pitch, 0f, stepMode))
            allKeys.addAll(buildRowKeys(1, row1Stage, railH, bottomStart, vis, pitch, 0f, stepMode))
            keys = allKeys
        }
    }

    private fun buildRowKeys(
        rowIndex: Int,
        stage: PRect,
        railH: Float,
        startNatural: Int,
        countNaturals: Int,
        pitch: Float,
        xShift: Float,
        stepMode: Boolean,
        hwBaseMidi: Int? = null,
    ): List<Key> {
        val keyTop = stage.y + railH
        val keyH = max(10f, stage.h - railH)
        val kw = max(4f, pitch - gap)
        val bw = max(3f, pitch * 0.58f)
        val bh = max(8f, keyH * 0.60f)
        val lw = max(2.5f, drnd(kw * 0.09f))
        val natCr = 3f
        val sharpCr = 2.5f
        val list = ArrayList<Key>(countNaturals * 2)

        for (i in 0 until countNaturals) {
            val natIdx = startNatural + i
            if (natIdx >= MidiNoteUtil.TOTAL_NATURALS_8OCT) break
            val midi = MidiNoteUtil.naturalIndexToMidi(natIdx)
            val hwIdx = if (hwBaseMidi != null) {
                (midi - hwBaseMidi).takeIf { it in 0 until MidiNoteUtil.HW_KEY_COUNT } ?: -1
            } else if (midi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) midi - MidiNoteUtil.HW_MIN_MIDI else -1
            val stepIdx = if (hwBaseMidi != null) (if (i in 0..15) i else -1) else MidiNoteUtil.hwStepIndex(midi)
            val x = stage.x + xShift + i * pitch
            list.add(
                Key(
                    midiNote = midi,
                    natural = true,
                    row = rowIndex,
                    hwKeyIndex = hwIdx,
                    stepIndex = stepIdx,
                    rect = PRect(x, keyTop, kw, keyH),
                    radius = natCr,
                    ledW = lw,
                    ledH = max(4f, drnd(keyH * (if (stepMode) 0.32f else 0.38f))),
                )
            )
        }
        for (i in 0 until countNaturals - 1) {
            val natIdx = startNatural + i
            if (natIdx >= MidiNoteUtil.TOTAL_NATURALS_8OCT) break
            val midi = MidiNoteUtil.naturalIndexToMidi(natIdx)
            val sharpMidi = midi + 1
            if (MidiNoteUtil.hasSharpAfter(midi) && sharpMidi <= MidiNoteUtil.MIDI_C8) {
                val cx = stage.x + xShift + (i + 1) * pitch - gap / 2f
                val hwIdx = if (hwBaseMidi != null) {
                    (sharpMidi - hwBaseMidi).takeIf { it in 0 until MidiNoteUtil.HW_KEY_COUNT } ?: -1
                } else if (sharpMidi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) sharpMidi - MidiNoteUtil.HW_MIN_MIDI else -1
                list.add(
                    Key(
                        midiNote = sharpMidi,
                        natural = false,
                        row = rowIndex,
                        hwKeyIndex = hwIdx,
                        stepIndex = -1,
                        rect = PRect(cx - bw / 2f, keyTop, bw, bh),
                        radius = sharpCr,
                        ledW = lw,
                        ledH = max(3.5f, drnd(bh * 0.40f)),
                    )
                )
            }
        }
        return list
    }

    fun keyAt(px: Float, py: Float, rowFilter: Int? = null): Key? {
        if (rowFilter == null && !touchStage.contains(px, py)) return null
        val pool = if (rowFilter != null) keys.filter { it.row == rowFilter } else keys
        return pool.firstOrNull { !it.natural && it.rect.contains(px, py) }
            ?: pool.firstOrNull { it.natural && it.rect.contains(px, py) }
    }

    fun keyNear(px: Float, py: Float, slop: Float, rowFilter: Int? = null): Key? {
        keyAt(px, py, rowFilter)?.let { return it }
        if (rowFilter == null && !touchStage.contains(px, py)) return null
        val pool = if (rowFilter != null) keys.filter { it.row == rowFilter } else keys
        if (rowFilter != null) {
            // Strict row-lock: clamp Y into the locked row so vertical drift/aftertouch glides smoothly along the row
            val st = rows.firstOrNull { it.row == rowFilter }?.stage
            val cy = if (st != null) py.coerceIn(st.minY + 1f, st.maxY - 1f) else py
            keyAt(px, cy, rowFilter)?.let { return it }
            fun Key.nearX() = px >= rect.minX - slop && px <= rect.maxX + slop
            return pool.firstOrNull { !it.natural && it.nearX() }
                ?: pool.firstOrNull { it.natural && it.nearX() }
        }
        // Unfiltered (touch-down): choose the vertically nearest key across rowGap (no bias toward Row 0 / +1 oct!)
        fun Key.near() =
            px >= rect.minX - slop && px <= rect.maxX + slop &&
                py >= rect.minY - slop * 0.8f && py <= rect.maxY + slop * 0.8f
        fun vDist(k: Key): Float = when {
            py < k.rect.minY -> k.rect.minY - py
            py > k.rect.maxY -> py - k.rect.maxY
            else -> 0f
        }
        return pool.filter { it.near() }.minWithOrNull(
            compareBy<Key>({ vDist(it) }, { if (it.natural) 1 else 0 }, { abs(px - it.rect.midX) })
        )
    }

    fun velocityFor(key: Key, py: Float): Int = KeybedGeometry.velocityAtY(py, key.rect)

    fun octaveRangeText(): String {
        if (rows.isEmpty()) return ""
        return if (mode == HostKeybedMode.COMPACT_TEST) {
            val r = rows[0]
            "${MidiNoteUtil.noteName(r.baseMidi)}–${MidiNoteUtil.noteName(r.endMidi)}"
        } else {
            val top = rows[0]
            val bot = rows[1]
            "${MidiNoteUtil.noteName(bot.baseMidi)}–${MidiNoteUtil.noteName(top.endMidi)}"
        }
    }

    /** Normalized [0..1] window span on the 8-octave (57-natural) pan ribbon for [rowIndex]. */
    fun rowSpanNormalized(rowIndex: Int): Pair<Float, Float> {
        val r = rows.getOrNull(rowIndex) ?: return 0f to 1f
        val start = r.startNatural.toFloat() / MidiNoteUtil.TOTAL_NATURALS_8OCT
        val end = min(MidiNoteUtil.TOTAL_NATURALS_8OCT, r.startNatural + r.countNaturals).toFloat() / MidiNoteUtil.TOTAL_NATURALS_8OCT
        return start.coerceIn(0f, 1f) to end.coerceIn(0f, 1f)
    }

    fun panOffsetForStripNormalized(t: Float): Float {
        if (maxPanOffset <= 0f) return 0f
        return KeybedGeometry.clamp(t.coerceIn(0f, 1f) * maxPanOffset, 0f, maxPanOffset)
    }

    companion object {
        const val RAIL_HEIGHT_DP = 2f
    }
}

/**
 * Interactive Workstation keybed supporting [HostKeybedMode.COMPACT_TEST] and [HostKeybedMode.DUAL_ROW_8OCT].
 */
@Composable
fun DualKeybedView(
    theme: Theme,
    feed: PanelFeed,
    w: Float,
    h: Float,
    stepNumbers: Boolean,
    mode: HostKeybedMode,
    visibleNaturalsPerRow: Int,
    onZoomChange: ((Int) -> Unit)? = null,
    keybedTheme: KeybedTheme = KeybedThemeStore.current,
    activePart: Int = 0,
    modifier: Modifier = Modifier,
    ui: FaceplateUi? = LocalFaceplateUi.current,
) {
    val ch = activePart.coerceIn(0, 7)
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
    var compactOctShift by remember { mutableIntStateOf(0) }
    var holdEnabled by remember { mutableStateOf(false) }
    var aftertouchEnabled by remember(prefs) { mutableStateOf(KeybedAftertouchPrefs.read(prefs)) }
    val curAftertouchEnabled by rememberUpdatedState(aftertouchEnabled)
    var panOffset by remember(mode, visibleNaturalsPerRow) { mutableFloatStateOf(-1f) }
    val latchedMidi = remember { mutableStateMapOf<Int, Boolean>() }
    val touchedMidiCounts = remember { mutableStateMapOf<Int, Int>() }
    val touchedHwKeys = remember { mutableMapOf<Int, Int>() }
    val pointerKeys = remember { HashMap<PointerId, Triple<Int, Int, Int>>() } // pointerId -> (midiNote, hwKeyIndex, row)
    val pointerDownY = remember { HashMap<PointerId, Float>() }
    val activeAftertouch = remember { mutableStateMapOf<Int, Int>() }
    var lastChanPressureSent by remember { mutableIntStateOf(-1) }
    val topOctOff = KeybedSettingsStore.topRowOctOffset
    val botOctOff = KeybedSettingsStore.bottomRowOctOffset
    val fwOct = if (mode == HostKeybedMode.COMPACT_TEST) feed.fwOctave else 0

    val g = remember(w, h, mode, visibleNaturalsPerRow, compactOctShift, panOffset, stepNumbers, topOctOff, botOctOff, fwOct) {
        DualKeybedGeometry(
            size = PSize(w, h),
            mode = mode,
            visibleNaturalsPerRow = visibleNaturalsPerRow,
            compactOctaveShift = compactOctShift,
            panNaturalOffset = panOffset,
            stepMode = stepNumbers,
            topRowOctOffset = topOctOff,
            bottomRowOctOffset = botOctOff,
            fwOctave = fwOct,
        )
    }
    val curGeo by rememberUpdatedState(g)
    val curHold by rememberUpdatedState(holdEnabled)

    val extNotes = ui?.externalMidiNotes
    val followExternalRange = ui?.followExternalMidiRange == true
    val latestExtNote = extNotes?.lastOrNull()
    val extCount = extNotes?.size ?: 0
    LaunchedEffect(latestExtNote, extCount, followExternalRange, mode, visibleNaturalsPerRow) {
        if (!followExternalRange || latestExtNote == null) return@LaunchedEffect
        val visible = curGeo.keys.any { k ->
            if (k.midiNote != latestExtNote) return@any false
            val st = curGeo.rows.getOrNull(k.row)?.stage ?: curGeo.touchStage
            k.rect.minX >= st.minX - 1f && k.rect.maxX <= st.maxX + 1f
        }
        if (visible) return@LaunchedEffect
        val natIdx = MidiNoteUtil.midiToNaturalIndex(latestExtNote)
        if (mode == HostKeybedMode.DUAL_ROW_8OCT) {
            val vis = curGeo.visibleNaturals
            val rowStride = vis
            val cand = if (natIdx >= rowStride + vis / 2) natIdx - rowStride - vis / 2 else natIdx - vis / 2
            val targetPan = KeybedGeometry.clamp(cand.toFloat(), 0f, curGeo.maxPanOffset)
            val startPan = curGeo.effectivePanOffset
            if (abs(targetPan - startPan) > 0.05f) {
                animate(
                    initialValue = startPan,
                    targetValue = targetPan,
                    animationSpec = tween(durationMillis = 150),
                ) { v, _ -> panOffset = v }
            }
        } else {
            if (curGeo.maxPanOffset > 0f) {
                val relNat = natIdx - MidiNoteUtil.HW_BASE_NATURAL_INDEX
                val targetPan = KeybedGeometry.clamp(relNat - curGeo.visibleNaturals / 2f, 0f, curGeo.maxPanOffset)
                val startPan = curGeo.effectivePanOffset
                if (abs(targetPan - startPan) > 0.05f) {
                    animate(
                        initialValue = startPan,
                        targetValue = targetPan,
                        animationSpec = tween(durationMillis = 140),
                    ) { v, _ -> panOffset = v }
                }
            }
        }
    }

    fun sendNoteOn(midi: Int, hwIdx: Int, vel: Int) {
        val prev = touchedMidiCounts[midi] ?: 0
        touchedMidiCounts[midi] = prev + 1
        if (prev > 0) return
        if (MidiNoteUtil.shouldUsePanelKey(mode, compactOctShift, hwIdx)) {
            touchedHwKeys[midi] = hwIdx
            feed.key(hwIdx, true, vel)
        } else {
            val v = if (vel in 1..127) vel else 100
            feed.midiToFirmware(MidiNoteUtil.noteOnBytes(midi, v, channel = ch))
        }
    }

    fun emitAftertouch(midi: Int, level7: Int) {
        val clamped = level7.coerceIn(0, 127)
        val prev = activeAftertouch[midi] ?: 0
        if (clamped == prev) return
        if (clamped == 0) activeAftertouch.remove(midi) else activeAftertouch[midi] = clamped
        val chan = ch and 0x0F
        feed.midiToFirmware(
            byteArrayOf((0xA0 or chan).toByte(), (midi and 0x7F).toByte(), clamped.toByte())
        )
        val chMax = activeAftertouch.values.maxOrNull() ?: 0
        if (chMax != lastChanPressureSent) {
            lastChanPressureSent = chMax
            feed.midiToFirmware(byteArrayOf((0xD0 or chan).toByte(), chMax.toByte()))
        }
    }

    fun sendNoteOff(midi: Int, hwIdx: Int) {
        if (activeAftertouch.containsKey(midi)) {
            emitAftertouch(midi, 0)
        }
        val prev = touchedMidiCounts[midi] ?: 0
        if (prev <= 1) {
            touchedMidiCounts.remove(midi)
            val storedHw = touchedHwKeys.remove(midi)
            if (storedHw != null) {
                feed.key(storedHw, false)
            } else if (MidiNoteUtil.shouldUsePanelKey(mode, compactOctShift, hwIdx)) {
                feed.key(hwIdx, false)
            } else {
                feed.midiToFirmware(MidiNoteUtil.noteOffBytes(midi, channel = ch))
            }
        } else {
            touchedMidiCounts[midi] = prev - 1
        }
    }

    fun clearAllActiveNotes() {
        for ((_, pair) in pointerKeys) {
            sendNoteOff(pair.first, pair.second)
        }
        pointerKeys.clear()
        pointerDownY.clear()
        for (midi in latchedMidi.keys.toList()) {
            val hwIdx = if (midi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) midi - MidiNoteUtil.HW_MIN_MIDI else -1
            sendNoteOff(midi, hwIdx)
        }
        latchedMidi.clear()
        for (midi in touchedMidiCounts.keys.toList()) {
            val hwIdx = if (midi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) midi - MidiNoteUtil.HW_MIN_MIDI else -1
            touchedMidiCounts[midi] = 1
            sendNoteOff(midi, hwIdx)
        }
        for (midi in activeAftertouch.keys.toList()) {
            emitAftertouch(midi, 0)
        }
        lastChanPressureSent = -1
    }

    DisposableEffect(mode, compactOctShift, ch, topOctOff, botOctOff) {
        onDispose {
            clearAllActiveNotes()
        }
    }

    val measurer = rememberTextMeasurer()
    val kp = remember(keybedTheme, theme) { keybedTheme.paletteFor(theme) }
    val labelStyle = TextStyle(fontFamily = RfmFonts.hardware, color = kp.whiteLabel.color)
    val desc = if (mode == HostKeybedMode.COMPACT_TEST) {
        "Compact audition keyboard ${g.octaveRangeText()}"
    } else {
        "Dual-row 8-octave keyboard ${g.octaveRangeText()}"
    }

    Box(
        modifier
            .size(w.dp, h.dp)
            .testTag("dual-keybed")
            .semantics { contentDescription = desc },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val d = density
            well(theme.bed.color, g.radius * d, 3f * d, 0.22f)
            feed.lights.version
            val L = feed.lights
            val strongBorder = keybedTheme == KeybedTheme.HIGH_CONTRAST
            val darkNatSurface = keybedTheme == KeybedTheme.DARK_SYNTH

            for (rowInfo in g.rows) {
                val st = rowInfo.stage
                val stagePath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = st.x * d,
                            top = st.y * d,
                            right = st.maxX * d,
                            bottom = st.maxY * d,
                            topLeftCornerRadius = CornerRadius(2f * d),
                            topRightCornerRadius = CornerRadius(2f * d),
                            bottomRightCornerRadius = CornerRadius(4f * d),
                            bottomLeftCornerRadius = CornerRadius(4f * d),
                        )
                    )
                }
                clipPath(stagePath) {
                    // Keybed well recess (provides subtle dark gap between white keys)
                    drawRect(
                        kp.wellBg.color,
                        Offset(st.x * d, st.y * d),
                        Size(st.w * d, st.h * d),
                    )

                    val rowKeys = g.keys.filter { it.row == rowInfo.row }
                    // Pass 1: White / Natural keys
                    for (k in rowKeys) {
                        if (!k.natural) continue
                        val hwDown = k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT && L.keyDown(k.hwKeyIndex)
                        val extDown = extNotes != null && extNotes.contains(k.midiNote)
                        val midiDown = (touchedMidiCounts[k.midiNote] ?: 0) > 0 || latchedMidi[k.midiNote] == true || extDown
                        val down = hwDown || midiDown
                        val hwLevel = if (k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT) L.keys[k.hwKeyIndex] else 0
                        val vel = when {
                            extDown -> 118
                            k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT ->
                                feed.keyVelocities[k.hwKeyIndex].let { if (it in 1..127) it else 100 }
                            else -> 100
                        }
                        drawNaturalSynthKey(
                            k = k,
                            d = d,
                            kp = kp,
                            down = down,
                            hwLevel = hwLevel,
                            vel = vel,
                            stepNumbers = stepNumbers,
                            strongBorder = strongBorder,
                            darkSurface = darkNatSurface,
                            measurer = measurer,
                            labelStyle = labelStyle,
                        )
                    }

                    // Pass 2: Black / Sharp keys elevated on top of white keys
                    for (k in rowKeys) {
                        if (k.natural) continue
                        val hwDown = k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT && L.keyDown(k.hwKeyIndex)
                        val extDown = extNotes != null && extNotes.contains(k.midiNote)
                        val midiDown = (touchedMidiCounts[k.midiNote] ?: 0) > 0 || latchedMidi[k.midiNote] == true || extDown
                        val down = hwDown || midiDown
                        val hwLevel = if (k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT) L.keys[k.hwKeyIndex] else 0
                        val vel = when {
                            extDown -> 118
                            k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT ->
                                feed.keyVelocities[k.hwKeyIndex].let { if (it in 1..127) it else 100 }
                            else -> 100
                        }
                        drawSharpSynthKey(
                            k = k,
                            d = d,
                            kp = kp,
                            down = down,
                            hwLevel = hwLevel,
                            vel = vel,
                            strongBorder = strongBorder,
                        )
                    }

                    // Pass 3: Subtle Polyphonic Aftertouch visual top glow bar per modulated key
                    // + v5.27: Live sounding/latched note LED dots from core rtNotes[4..7]
                    val rnSeq = feed.rtNotesSeq
                    if (rnSeq >= 0) {
                        for (k in rowKeys) {
                            val mn = k.midiNote
                            if (mn !in 0..127) continue
                            val wordIdx = 4 + (mn ushr 5)
                            val bit = (feed.rtNotes[wordIdx] ushr (mn and 31)) and 1
                            if (bit != 0) {
                                val cx = (k.rect.x + k.rect.w * 0.5f) * d
                                val cy = (k.rect.y + rowInfo.railHeight + if (k.natural) k.rect.h * 0.72f else k.rect.h * 0.62f) * d
                                drawCircle(color = Color(0xFFF5B700).copy(alpha = 0.90f), radius = max(2.2f, 2.6f * d), center = Offset(cx, cy))
                            }
                        }
                    }
                    if (activeAftertouch.isNotEmpty()) {
                        for (k in rowKeys) {
                            val atVal = activeAftertouch[k.midiNote] ?: 0
                            if (atVal <= 0) continue
                            val atNorm = (atVal / 127f).coerceIn(0f, 1f)
                            val inset = if (k.natural) 2f * d else 1.5f * d
                            val barW = max(2f * d, k.rect.w * d - 2f * inset)
                            val barH = max(2.2f * d, min(5.5f * d, k.rect.h * d * 0.08f))
                            drawRoundRect(
                                color = kp.activeGlow.color.copy(alpha = 0.35f + 0.60f * atNorm),
                                topLeft = Offset(k.rect.x * d + inset, (k.rect.y + rowInfo.railHeight + 1.5f) * d),
                                size = Size(barW * (0.25f + 0.75f * atNorm), barH),
                                cornerRadius = CornerRadius(1.2f * d),
                            )
                        }
                    }

                    // Upper keybed rail / felt strip accent along the top edge (keys hinge underneath)
                    val railPx = rowInfo.railHeight * d
                    drawRect(
                        kp.railColor.color,
                        Offset(st.x * d, st.y * d),
                        Size(st.w * d, railPx),
                    )
                    drawRect(
                        Color.White.copy(alpha = 0.14f),
                        Offset(st.x * d, st.y * d),
                        Size(st.w * d, max(0.75f, 0.5f * d)),
                    )
                    drawRect(
                        kp.railShadow.color.copy(alpha = 0.65f),
                        Offset(st.x * d, st.y * d + railPx - max(0.75f, 0.6f * d)),
                        Size(st.w * d, max(0.75f, 0.6f * d)),
                    )
                }
            }
            if (g.rows.size == 2) {
                val divY = ((g.rows[0].stage.maxY + g.rows[1].stage.minY) * 0.5f) * d
                drawRect(
                    color = theme.hi.color.copy(alpha = 0.28f),
                    topLeft = Offset(g.rows[0].stage.x * d, divY - 0.75f * d),
                    size = Size(g.rows[0].stage.w * d, max(1f, 1.5f * d)),
                )
            }
        }

        fun toggleHold() {
            val next = !holdEnabled
            holdEnabled = next
            if (!next) {
                for (midi in latchedMidi.keys.toList()) {
                    val hwIdx = if (midi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) midi - MidiNoteUtil.HW_MIN_MIDI else -1
                    sendNoteOff(midi, hwIdx)
                }
                latchedMidi.clear()
            }
        }

        fun toggleAftertouch() {
            val next = !aftertouchEnabled
            aftertouchEnabled = next
            KeybedAftertouchPrefs.write(prefs, next)
            if (!next) {
                for (midi in activeAftertouch.keys.toList()) {
                    emitAftertouch(midi, 0)
                }
            }
        }

        // Top header bar (Compact audition bar OR Dual-Row 8-Octave range/pan + zoom bar)
        if (mode == HostKeybedMode.COMPACT_TEST) {
            CompactHeaderBar(
                g = g,
                theme = theme,
                holdEnabled = holdEnabled,
                coreHoldActive = feed.rtNotesSeq >= 0 && (feed.rtNotes[8] and 0x3FF) != 0,
                onReleaseHold = {
                    if (holdEnabled) toggleHold()
                    feed.midiToFirmware(byteArrayOf((0xB0 or (activePart.coerceIn(0, 7))).toByte(), 123.toByte(), 0.toByte()))
                },
                onToggleHold = ::toggleHold,
                aftertouchEnabled = aftertouchEnabled,
                onToggleAftertouch = ::toggleAftertouch,
                onPanStep = { delta ->
                    if (g.maxPanOffset > 0f) {
                        val cur = g.effectivePanOffset
                        panOffset = KeybedGeometry.clamp(cur + delta * 2f, 0f, g.maxPanOffset)
                    }
                },
            )
        } else {
            DualRangeZoomBar(
                g = g,
                theme = theme,
                visibleNaturalsPerRow = visibleNaturalsPerRow,
                holdEnabled = holdEnabled,
                coreHoldActive = feed.rtNotesSeq >= 0 && (feed.rtNotes[8] and 0x3FF) != 0,
                onReleaseHold = {
                    if (holdEnabled) toggleHold()
                    feed.midiToFirmware(byteArrayOf((0xB0 or (activePart.coerceIn(0, 7))).toByte(), 123.toByte(), 0.toByte()))
                },
                onToggleHold = ::toggleHold,
                aftertouchEnabled = aftertouchEnabled,
                onToggleAftertouch = ::toggleAftertouch,
                onPanOffset = { panOffset = it },
                onStepPan = { octDelta ->
                    val cur = g.effectivePanOffset
                    panOffset = KeybedGeometry.clamp(cur + octDelta * 7f, 0f, g.maxPanOffset)
                },
                onZoomChange = onZoomChange,
                topRowOctOffset = topOctOff,
                bottomRowOctOffset = botOctOff,
                onTopRowOctDelta = { KeybedSettingsStore.setTopRowOctOffset(prefs, topOctOff + it) },
                onBottomRowOctDelta = { KeybedSettingsStore.setBottomRowOctOffset(prefs, botOctOff + it) },
            )
        }

        // Multi-touch glissando & expressive Y-slide/pressure Aftertouch key surface
        Box(
            Modifier
                .place(g.touchStage)
                .testTag("keybed")
                .pointerInput(mode, compactOctShift, ch) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val gg = curGeo
                            val isHold = curHold
                            val isAt = curAftertouchEnabled
                            for (c in ev.changes) {
                                val px = c.position.x / density + gg.touchStage.x
                                val py = c.position.y / density + gg.touchStage.y
                                val id = c.id
                                if (c.pressed && !c.previousPressed) {
                                    if (feed.learnActive) continue
                                    val key = gg.keyNear(px, py, gg.gap * 0.6f) ?: continue
                                    if (isHold) {
                                        if (latchedMidi[key.midiNote] == true) {
                                            latchedMidi.remove(key.midiNote)
                                            sendNoteOff(key.midiNote, key.hwKeyIndex)
                                        } else {
                                            val vel = if (feed.expressiveVelocity) gg.velocityFor(key, py) else 0
                                            latchedMidi[key.midiNote] = true
                                            sendNoteOn(key.midiNote, key.hwKeyIndex, vel)
                                        }
                                    } else {
                                        val vel = if (feed.expressiveVelocity) gg.velocityFor(key, py) else 0
                                        pointerKeys[id] = Triple(key.midiNote, key.hwKeyIndex, key.row)
                                        pointerDownY[id] = py
                                        sendNoteOn(key.midiNote, key.hwKeyIndex, vel)
                                    }
                                    c.consume()
                                } else if (c.pressed) {
                                    if (isHold) {
                                        c.consume()
                                        continue
                                    }
                                    val old = pointerKeys[id]
                                    val key = gg.keyNear(px, py, gg.gap, rowFilter = old?.third) ?: continue
                                    if (old != null) {
                                        if (old.first != key.midiNote) {
                                            val vel = if (feed.expressiveVelocity) gg.velocityFor(key, py) else 0
                                            pointerKeys[id] = Triple(key.midiNote, key.hwKeyIndex, key.row)
                                            pointerDownY[id] = py
                                            sendNoteOn(key.midiNote, key.hwKeyIndex, vel)
                                            sendNoteOff(old.first, old.second)
                                        } else if (isAt) {
                                            val downY = pointerDownY[id] ?: py
                                            val rawSlide = ((abs(py - downY) - 14f) / max(22f, key.rect.h * 0.55f)).coerceIn(0f, 1f)
                                            val slideNorm = rawSlide * rawSlide
                                            // Standard capacitive touchscreens report constant pressure == 1.0f.
                                            val isDynamicPressure = c.pressure > 0.001f && c.pressure < 0.99f && c.pressure != 1.0f
                                            val pressNorm = if (isDynamicPressure) {
                                                ((c.pressure - 0.55f) / 0.45f).coerceIn(0f, 1f)
                                            } else {
                                                0f
                                            }
                                            val at7 = (max(slideNorm, pressNorm) * 127f).roundToInt().coerceIn(0, 127)
                                            val curAt = activeAftertouch[key.midiNote] ?: 0
                                            if (abs(at7 - curAt) >= 2 || (at7 == 0 && curAt != 0) || (at7 == 127 && curAt != 127)) {
                                                emitAftertouch(key.midiNote, at7)
                                            }
                                        }
                                    } else if (!feed.learnActive) {
                                        val vel = if (feed.expressiveVelocity) gg.velocityFor(key, py) else 0
                                        pointerKeys[id] = Triple(key.midiNote, key.hwKeyIndex, key.row)
                                        pointerDownY[id] = py
                                        sendNoteOn(key.midiNote, key.hwKeyIndex, vel)
                                    }
                                    c.consume()
                                } else if (!c.pressed && c.previousPressed) {
                                    pointerDownY.remove(id)
                                    pointerKeys.remove(id)?.let { (midi, hwIdx, _) ->
                                        sendNoteOff(midi, hwIdx)
                                    }
                                    c.consume()
                                }
                            }
                        }
                    }
                },
        )
    }
}

@Composable
private fun CompactHeaderBar(
    g: DualKeybedGeometry,
    theme: Theme,
    holdEnabled: Boolean,
    coreHoldActive: Boolean = false,
    onReleaseHold: () -> Unit = {},
    onToggleHold: () -> Unit,
    aftertouchEnabled: Boolean,
    onToggleAftertouch: () -> Unit,
    onPanStep: (Int) -> Unit,
) {
    val hr = g.headerRect
    val f = KeybedGeometry.clamp(hr.h * 0.42f, 7.5f, 11.5f)
    Row(
        Modifier
            .place(hr)
            .testTag("compact-keybed-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.24f))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "TEST · ${g.octaveRangeText()}",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(f),
                    letterSpacing = dsp(f * 0.06f),
                    color = Color(0xFFF2F5F8).copy(alpha = 0.94f),
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(f)),
            )
        }

        if (g.maxPanOffset > 0f) {
            MiniStripButton("◀", theme, f, tag = "compact-pan-prev") { onPanStep(-1) }
            MiniStripButton("▶", theme, f, tag = "compact-pan-next") { onPanStep(1) }
        }

        Spacer(Modifier.weight(1f))

        MiniStripButton(
            text = if (aftertouchEnabled) "AT ●" else "AT",
            theme = theme,
            fontSize = f,
            active = aftertouchEnabled,
            tag = "keybed-at-toggle",
        ) { onToggleAftertouch() }

        if (coreHoldActive || holdEnabled) {
            MiniStripButton(
                text = "REL HOLD",
                theme = theme,
                fontSize = f,
                active = true,
                tag = "keybed-rel-hold",
            ) { onReleaseHold() }
        }
        MiniStripButton(
            text = if (holdEnabled) "HOLD ●" else "HOLD",
            theme = theme,
            fontSize = f,
            active = holdEnabled,
            tag = "compact-hold",
        ) { onToggleHold() }
    }
}

@Composable
private fun DualRangeZoomBar(
    g: DualKeybedGeometry,
    theme: Theme,
    visibleNaturalsPerRow: Int,
    holdEnabled: Boolean,
    coreHoldActive: Boolean = false,
    onReleaseHold: () -> Unit = {},
    onToggleHold: () -> Unit,
    aftertouchEnabled: Boolean,
    onToggleAftertouch: () -> Unit,
    onPanOffset: (Float) -> Unit,
    onStepPan: (Int) -> Unit,
    onZoomChange: ((Int) -> Unit)?,
    topRowOctOffset: Int = 0,
    bottomRowOctOffset: Int = 0,
    onTopRowOctDelta: (Int) -> Unit = {},
    onBottomRowOctDelta: (Int) -> Unit = {},
) {
    val hr = g.headerRect
    val f = KeybedGeometry.clamp(hr.h * 0.42f, 7.5f, 11f)
    val curGeo by rememberUpdatedState(g)

    Row(
        Modifier
            .place(hr)
            .testTag("dual-keybed-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.24f))
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                g.octaveRangeText(),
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

        MiniStripButton(
            text = "◀",
            theme = theme,
            fontSize = f,
            enabled = g.effectivePanOffset > 0.01f,
            tag = "dual-range-prev",
        ) { onStepPan(-1) }

        // Interactive 8-octave (C0..C8) range/pan ribbon
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.26f))
                .border(1.dp, theme.hi.color.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                .testTag("dual-range-strip")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val wPx = max(1f, size.width.toFloat())
                        onPanOffset(curGeo.panOffsetForStripNormalized(down.position.x / wPx))
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            onPanOffset(curGeo.panOffsetForStripNormalized(c.position.x / wPx))
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val wPx = size.width
                val hPx = size.height
                // 8 octave dividers C0..C7
                for (oct in 1 until 8) {
                    val x = wPx * (oct * 7f / MidiNoteUtil.TOTAL_NATURALS_8OCT)
                    drawLine(
                        color = theme.label.color.copy(alpha = 0.18f),
                        start = Offset(x, 2f * density),
                        end = Offset(x, hPx - 2f * density),
                        strokeWidth = 1f * density,
                    )
                }
                // Highlighted row spans: Row 0 (top) in upper half, Row 1 (bottom) in lower half
                val (topStart, topEnd) = curGeo.rowSpanNormalized(0)
                val (botStart, botEnd) = curGeo.rowSpanNormalized(1)
                val led = theme.led.color
                val halfH = (hPx - 5f * density) / 2f
                drawRoundRect(
                    color = led.copy(alpha = 0.55f),
                    topLeft = Offset(topStart * wPx, 2f * density),
                    size = Size(max(4f * density, (topEnd - topStart) * wPx), max(2f, halfH)),
                    cornerRadius = CornerRadius(2f * density),
                )
                drawRoundRect(
                    color = theme.hi.color.copy(alpha = 0.65f),
                    topLeft = Offset(botStart * wPx, 3f * density + halfH),
                    size = Size(max(4f * density, (botEnd - botStart) * wPx), max(2f, halfH)),
                    cornerRadius = CornerRadius(2f * density),
                )
            }
        }

        MiniStripButton(
            text = "▶",
            theme = theme,
            fontSize = f,
            enabled = g.effectivePanOffset < g.maxPanOffset - 0.01f,
            tag = "dual-range-next",
        ) { onStepPan(1) }

        MiniStripButton(
            text = "T${if (topRowOctOffset >= 0) "+" else ""}$topRowOctOffset−",
            theme = theme,
            fontSize = f,
            enabled = topRowOctOffset > KeybedRowOctavePrefs.MIN,
            active = topRowOctOffset != 0,
            tag = "dual-top-oct-dn",
        ) { onTopRowOctDelta(-1) }
        MiniStripButton(
            text = "T+",
            theme = theme,
            fontSize = f,
            enabled = topRowOctOffset < KeybedRowOctavePrefs.MAX,
            active = topRowOctOffset != 0,
            tag = "dual-top-oct-up",
        ) { onTopRowOctDelta(1) }
        MiniStripButton(
            text = "B${if (bottomRowOctOffset >= 0) "+" else ""}$bottomRowOctOffset−",
            theme = theme,
            fontSize = f,
            enabled = bottomRowOctOffset > KeybedRowOctavePrefs.MIN,
            active = bottomRowOctOffset != 0,
            tag = "dual-bot-oct-dn",
        ) { onBottomRowOctDelta(-1) }
        MiniStripButton(
            text = "B+",
            theme = theme,
            fontSize = f,
            enabled = bottomRowOctOffset < KeybedRowOctavePrefs.MAX,
            active = bottomRowOctOffset != 0,
            tag = "dual-bot-oct-up",
        ) { onBottomRowOctDelta(1) }

        MiniStripButton(
            text = if (aftertouchEnabled) "AT ●" else "AT",
            theme = theme,
            fontSize = f,
            active = aftertouchEnabled,
            tag = "keybed-at-toggle",
        ) { onToggleAftertouch() }

        MiniStripButton(
            text = if (holdEnabled) "HOLD ●" else "HOLD",
            theme = theme,
            fontSize = f,
            active = holdEnabled,
            tag = "dual-hold",
        ) { onToggleHold() }

        if (onZoomChange != null) {
            MiniStripButton(
                text = "−",
                theme = theme,
                fontSize = f,
                enabled = visibleNaturalsPerRow < KeybedZoomPrefs.MAX,
                tag = "dual-zoom-minus",
            ) {
                onZoomChange(KeybedZoomPrefs.stepBy(visibleNaturalsPerRow, KeybedZoomPrefs.STEP))
            }
            BasicText(
                "${visibleNaturalsPerRow}K",
                Modifier.padding(horizontal = 2.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontSize = dsp(max(7f, f * 0.88f)),
                    color = theme.label.color.copy(alpha = 0.82f),
                ),
                maxLines = 1,
            )
            MiniStripButton(
                text = "+",
                theme = theme,
                fontSize = f,
                enabled = visibleNaturalsPerRow > KeybedZoomPrefs.MIN,
                tag = "dual-zoom-plus",
            ) {
                onZoomChange(KeybedZoomPrefs.stepBy(visibleNaturalsPerRow, -KeybedZoomPrefs.STEP))
            }
        }
    }
}

@Composable
private fun MiniStripButton(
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

private fun keySilhouettePath(left: Float, top: Float, right: Float, bottom: Float, cr: CornerRadius): Path =
    Path().apply {
        addRoundRect(
            RoundRect(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                topLeftCornerRadius = CornerRadius.Zero,
                topRightCornerRadius = CornerRadius.Zero,
                bottomRightCornerRadius = cr,
                bottomLeftCornerRadius = cr,
            )
        )
    }

private fun keyActiveStrength(down: Boolean, hwLevel: Int, vel: Int): Float {
    if (down) {
        val vNorm = KeybedGeometry.clamp(
            (vel - KeybedGeometry.VEL_MIN).toFloat() / (KeybedGeometry.VEL_MAX - KeybedGeometry.VEL_MIN),
            0f,
            1f,
        )
        return 0.65f + 0.35f * vNorm
    }
    val activeAlpha = LedLevel.alpha(hwLevel)
    return if (LedLevel.lit(hwLevel) || activeAlpha > 0.05f) max(0.35f, activeAlpha) else 0f
}

private fun DrawScope.drawActiveKeyBar(
    glow: Color,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    radius: Float,
    blur: Float,
    lit: Boolean,
    strength: Float,
) {
    if (lit) {
        glowRoundRect(glow.copy(alpha = 0.92f * strength), x, y, w, h, radius, blur)
    } else {
        drawRoundRect(glow.copy(alpha = 0.80f * strength), Offset(x, y), Size(w, h), CornerRadius(radius))
    }
}

private fun DrawScope.drawNaturalSynthKey(
    k: DualKeybedGeometry.Key,
    d: Float,
    kp: KeybedPalette,
    down: Boolean,
    hwLevel: Int,
    vel: Int,
    stepNumbers: Boolean,
    strongBorder: Boolean,
    darkSurface: Boolean,
    measurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    val r = k.rect
    val dy = if (down) 1.4f * d else 0f
    val xPx = r.x * d
    val yPx = r.y * d + dy
    val wPx = r.w * d
    val bottomPx = r.maxY * d
    val hPx = max(4f * d, bottomPx - yPx)
    val cr = CornerRadius(k.radius * d)
    val keyPath = keySilhouettePath(xPx, yPx, xPx + wPx, bottomPx, cr)

    val topCol = if (down) kp.whitePressedTop.color else kp.whiteTop.color
    val botCol = if (down) kp.whitePressedBottom.color else kp.whiteBottom.color
    val lipH = min(hPx * 0.25f, (if (down) 2.2f else 3.6f) * d)
    val lipTop = bottomPx - lipH
    val activeStrength = keyActiveStrength(down, hwLevel, vel)

    clipPath(keyPath) {
        // Clean vertical plane gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topCol, botCol),
                startY = yPx,
                endY = lipTop,
            ),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, hPx),
        )

        // Subtle top-edge shadow where key hinges under the upper rail
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    kp.railShadow.color.copy(alpha = if (down) 0.52f else 0.28f),
                    Color.Transparent,
                ),
                startY = yPx,
                endY = yPx + min(6f * d, hPx * 0.20f),
            ),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, min(6f * d, hPx * 0.20f)),
        )

        // Visible lower key-front lip / bevel (3..4.dp darker bottom lip for 3D depth)
        drawRect(
            color = kp.whiteLip.color,
            topLeft = Offset(xPx, lipTop),
            size = Size(wPx, lipH),
        )
        drawRect(
            color = Color.White.copy(alpha = if (darkSurface) 0.14f else 0.45f),
            topLeft = Offset(xPx, lipTop - max(0.6f, 0.7f * d)),
            size = Size(wPx, max(0.6f, 0.7f * d)),
        )

        // Active highlight/tint + subtle top/bottom glow bar ONLY when pressed/held/active step
        if (activeStrength > 0f) {
            val glow = kp.activeGlow.color
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        glow.copy(alpha = 0.08f * activeStrength),
                        glow.copy(alpha = 0.22f * activeStrength),
                    ),
                    startY = yPx,
                    endY = lipTop,
                ),
                topLeft = Offset(xPx, yPx),
                size = Size(wPx, lipTop - yPx),
            )
            val topBarH = min(2.2f * d, hPx * 0.08f)
            drawRect(
                color = glow.copy(alpha = 0.65f * activeStrength),
                topLeft = Offset(xPx + 1f * d, yPx),
                size = Size(max(1f, wPx - 2f * d), topBarH),
            )
            val barInset = max(2f * d, wPx * 0.14f)
            val barW = max(2f * d, wPx - 2f * barInset)
            val barH = min(2.6f * d, max(1.5f * d, hPx * 0.08f))
            val barY = lipTop - barH - 1.5f * d
            drawActiveKeyBar(glow, xPx + barInset, barY, barW, barH, 1.3f * d, 4f * d, down || LedLevel.lit(hwLevel), activeStrength)
            drawPath(
                path = keyPath,
                color = glow.copy(alpha = 0.72f * activeStrength),
                style = Stroke(width = 1.2f * d),
            )
        } else {
            drawPath(
                path = keyPath,
                color = kp.whiteBorder.color.copy(alpha = if (strongBorder) 0.85f else 0.42f),
                style = Stroke(width = (if (strongBorder) 1.2f else 0.8f) * d),
            )
        }

        // v5.29 High-contrast illuminated scale guide pip (drawn even with idle DIM backlight; hidden only while pressed)
        val pc = ((k.midiNote % 12) + 12) % 12
        val isRoot = pc == 0
        val inMajorScale = pc == 0 || pc == 2 || pc == 4 || pc == 5 || pc == 7 || pc == 9 || pc == 11
        if (!down && inMajorScale && r.w >= 14f) {
            val pipY = max(yPx + hPx * 0.68f, lipTop - min(hPx * 0.24f, 17.5f * d))
            val pipCenter = Offset(xPx + wPx * 0.5f, pipY)
            val pipR = (if (isRoot) 3.0f else 2.1f) * d
            val baseColor = if (darkSurface) Color(0xFF3EE8C8) else Color(0xFF058C65)
            if (isRoot) {
                drawCircle(
                    color = baseColor.copy(alpha = 0.26f),
                    radius = pipR * 1.9f,
                    center = pipCenter,
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = if (darkSurface) 0.45f else 0.25f),
                radius = pipR + 0.65f * d,
                center = pipCenter,
            )
            drawCircle(
                color = if (isRoot) baseColor else baseColor.copy(alpha = if (darkSurface) 0.85f else 0.82f),
                radius = pipR,
                center = pipCenter,
            )
        }
    }

    // Clean note name or step number near bottom (above the front lip)
    val showStep = stepNumbers && k.stepIndex in 0..15
    val bottomBaselineY = lipTop - 3f * d
    if (showStep && r.w >= 12f) {
        val nf = min(11.5f, max(7f, Math.round(r.w * 0.25f).toFloat()))
        val lblColor = if (activeStrength > 0f) lerp(kp.whiteLabel.color, kp.activeGlow.color, 0.35f) else kp.whiteLabel.color
        val t = measurer.measure("${k.stepIndex + 1}", labelStyle.copy(fontSize = (nf * d).toSp(), color = lblColor))
        drawText(
            t,
            topLeft = Offset(
                xPx + wPx / 2f - t.size.width / 2f,
                bottomBaselineY - t.size.height,
            ),
        )
    } else if (r.w >= 15f) {
        val pc = ((k.midiNote % 12) + 12) % 12
        val isC = pc == 0
        val isF = pc == 5
        val showNote = isC || (isF && r.w >= 24f) || (k.stepIndex == 0)
        if (showNote) {
            val lbl = MidiNoteUtil.noteName(k.midiNote)
            val lf = min(10f, max(6.8f, Math.round(r.w * 0.24f).toFloat()))
            val lblAlpha = when {
                down -> 1.0f
                isC -> 0.92f
                else -> 0.65f
            }
            val lblColor = kp.whiteLabel.color.copy(alpha = lblAlpha)
            val t = measurer.measure(lbl, labelStyle.copy(fontSize = (lf * d).toSp(), color = lblColor))
            drawText(
                t,
                topLeft = Offset(
                    xPx + wPx / 2f - t.size.width / 2f,
                    bottomBaselineY - t.size.height,
                ),
            )
        }
    }
}

private fun DrawScope.drawSharpSynthKey(
    k: DualKeybedGeometry.Key,
    d: Float,
    kp: KeybedPalette,
    down: Boolean,
    hwLevel: Int,
    vel: Int,
    strongBorder: Boolean,
) {
    val r = k.rect
    val dy = if (down) 1.0f * d else 0f
    val xPx = r.x * d
    val yPx = r.y * d + dy
    val wPx = r.w * d
    val hPx = r.h * d
    val bottomPx = yPx + hPx
    val cr = CornerRadius(k.radius * d)

    // Cast drop shadow on the right/bottom onto white keys
    val sdx = (if (down) 1.0f else 2.2f) * d
    val sdy = (if (down) 1.4f else 3.0f) * d
    drawPath(
        keySilhouettePath(xPx + sdx * 0.4f, yPx + sdy * 0.35f, xPx + wPx + sdx * 1.25f, bottomPx + sdy * 1.25f, cr),
        Color.Black.copy(alpha = if (down) 0.12f else 0.18f),
    )
    drawPath(
        keySilhouettePath(xPx + sdx * 0.25f, yPx + sdy * 0.25f, xPx + wPx + sdx * 0.85f, bottomPx + sdy * 0.85f, cr),
        Color.Black.copy(alpha = if (down) 0.18f else 0.28f),
    )

    val keyPath = keySilhouettePath(xPx, yPx, xPx + wPx, bottomPx, cr)
    val topCol = if (down) kp.blackPressedTop.color else kp.blackTop.color
    val botCol = if (down) kp.blackPressedBottom.color else kp.blackBottom.color
    val bevelH = min(hPx * 0.24f, (if (down) 3.2f else 5.2f) * d)
    val bevelTop = bottomPx - bevelH
    val activeStrength = keyActiveStrength(down, hwLevel, vel)

    clipPath(keyPath) {
        // Upper playing surface gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topCol, botCol),
                startY = yPx,
                endY = bevelTop,
            ),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, hPx),
        )

        // Subtle hinge shadow under upper rail
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(kp.railShadow.color.copy(alpha = 0.45f), Color.Transparent),
                startY = yPx,
                endY = yPx + min(4f * d, hPx * 0.18f),
            ),
            topLeft = Offset(xPx, yPx),
            size = Size(wPx, min(4f * d, hPx * 0.18f)),
        )

        // Front bevel face
        drawRect(
            color = kp.blackBevel.color,
            topLeft = Offset(xPx, bevelTop),
            size = Size(wPx, bevelH),
        )
        drawRect(
            color = kp.blackHighlight.color.copy(alpha = if (down) 0.65f else 0.48f),
            topLeft = Offset(xPx + 0.8f * d, bevelTop),
            size = Size(max(1f, wPx - 1.6f * d), max(0.6f, 0.8f * d)),
        )

        // Crisp highlight edge when pressed/held/active; subtle edge rim otherwise
        if (activeStrength > 0f) {
            val glow = kp.activeGlow.color
            drawRect(
                color = glow.copy(alpha = 0.16f * activeStrength),
                topLeft = Offset(xPx, yPx),
                size = Size(wPx, bevelTop - yPx),
            )
            val barInset = max(1.5f * d, wPx * 0.18f)
            val barW = max(2f * d, wPx - 2f * barInset)
            val barH = min(2.2f * d, max(1.4f * d, bevelH * 0.48f))
            val barY = bevelTop + (bevelH - barH) / 2f
            drawActiveKeyBar(glow, xPx + barInset, barY, barW, barH, 1.1f * d, 3.5f * d, down || LedLevel.lit(hwLevel), activeStrength)
            drawPath(
                path = keyPath,
                color = glow.copy(alpha = 0.85f * activeStrength),
                style = Stroke(width = 1.3f * d),
            )
        } else {
            drawPath(
                path = keyPath,
                color = kp.blackHighlight.color.copy(alpha = if (strongBorder) 0.78f else 0.42f),
                style = Stroke(width = (if (strongBorder) 1.1f else 0.8f) * d),
            )
        }
    }
}
