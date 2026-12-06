// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation keybed: Compact Test strip (default for external controller use) & Dual-Row 8-Octave (C0..C8) zoomable keyboard.
package com.quixotic7.remotefm1.ui.faceplate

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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import kotlin.math.floor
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
    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun naturalIndexToMidi(natIdx: Int): Int {
        val clamped = natIdx.coerceIn(0, TOTAL_NATURALS_8OCT - 1)
        val oct = clamped / 7
        val step = clamped % 7
        return MIDI_C0 + oct * 12 + NATURAL_SEMITONES[step]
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
            gap = KeybedGeometry.clamp(drnd(W * 0.006f), 2.5f, 8f)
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

            val shiftOct = compactOctaveShift.coerceIn(-2, 2)
            val baseNat = (MidiNoteUtil.HW_BASE_NATURAL_INDEX + shiftOct * 7)
                .coerceIn(0, MidiNoteUtil.TOTAL_NATURALS_8OCT - MidiNoteUtil.HW_NATURALS_COUNT)
            maxPanOffset = (MidiNoteUtil.HW_NATURALS_COUNT - compactVis).coerceAtLeast(0).toFloat()
            val defPan = min(maxPanOffset, 4f)
            effectivePanOffset = if (panNaturalOffset < 0f) defPan else KeybedGeometry.clamp(panNaturalOffset, 0f, maxPanOffset)

            val pitch = (stageW + gap) / compactVis
            stripScrollShiftX = -effectivePanOffset * pitch

            val startMidi = MidiNoteUtil.naturalIndexToMidi(baseNat)
            val endMidi = MidiNoteUtil.naturalIndexToMidi(baseNat + MidiNoteUtil.HW_NATURALS_COUNT - 1)
            rows = listOf(
                RowInfo(
                    row = 0,
                    stage = touchStage,
                    startNatural = baseNat,
                    countNaturals = MidiNoteUtil.HW_NATURALS_COUNT,
                    baseMidi = startMidi,
                    endMidi = endMidi,
                )
            )
            keys = buildRowKeys(
                rowIndex = 0,
                stage = touchStage,
                startNatural = baseNat,
                countNaturals = MidiNoteUtil.HW_NATURALS_COUNT,
                pitch = pitch,
                xShift = stripScrollShiftX,
                stepMode = stepMode,
            )
        } else {
            pad = KeybedGeometry.clamp(drnd(min(W, H) * 0.035f), 5f, 12f)
            gap = KeybedGeometry.clamp(drnd(W * 0.005f), 2f, 6f)
            val headerH = KeybedGeometry.clamp(drnd(H * 0.14f), 20f, 30f)
            val headerGap = KeybedGeometry.clamp(drnd(H * 0.03f), 3f, 8f)
            val rowGap = KeybedGeometry.clamp(drnd(H * 0.035f), 4f, 10f)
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
            val rowStride = if (vis >= 22) (vis / 7) * 7 else 7
            val maxBottomPan = (maxStart - rowStride).coerceAtLeast(0)
            val defaultBottomPan = (if (vis >= 22) 0 else 21).coerceIn(0, maxBottomPan)

            maxPanOffset = maxBottomPan.toFloat()
            val panInt = if (panNaturalOffset < 0f) defaultBottomPan else panNaturalOffset.roundToInt().coerceIn(0, maxBottomPan)
            effectivePanOffset = panInt.toFloat()

            val bottomStart = panInt
            val topStart = min(maxStart, bottomStart + rowStride)

            val pitch = (innerW + gap) / vis
            stripScrollShiftX = 0f

            val topInfo = RowInfo(
                row = 0,
                stage = row0Stage,
                startNatural = topStart,
                countNaturals = vis,
                baseMidi = MidiNoteUtil.naturalIndexToMidi(topStart),
                endMidi = MidiNoteUtil.naturalIndexToMidi(topStart + vis - 1),
            )
            val bottomInfo = RowInfo(
                row = 1,
                stage = row1Stage,
                startNatural = bottomStart,
                countNaturals = vis,
                baseMidi = MidiNoteUtil.naturalIndexToMidi(bottomStart),
                endMidi = MidiNoteUtil.naturalIndexToMidi(bottomStart + vis - 1),
            )
            rows = listOf(topInfo, bottomInfo)

            val allKeys = ArrayList<Key>(vis * 4)
            allKeys.addAll(buildRowKeys(0, row0Stage, topStart, vis, pitch, 0f, stepMode))
            allKeys.addAll(buildRowKeys(1, row1Stage, bottomStart, vis, pitch, 0f, stepMode))
            keys = allKeys
        }
    }

    private fun buildRowKeys(
        rowIndex: Int,
        stage: PRect,
        startNatural: Int,
        countNaturals: Int,
        pitch: Float,
        xShift: Float,
        stepMode: Boolean,
    ): List<Key> {
        val kw = max(4f, pitch - gap)
        val vg = max(2f, gap * 0.8f + 1.5f)
        val bh = max(8f, drnd(stage.h * 0.40f))
        val wh = max(10f, drnd(stage.h - bh - vg - 2f))
        val bw = max(3f, kw * 0.82f)
        val lw = max(2.5f, drnd(kw * 0.09f))
        val natCr = drnd(min(kw * 0.38f, 16f))
        val sharpCr = drnd(min(bw * 0.38f, 14f))
        val list = ArrayList<Key>(countNaturals * 2)

        for (i in 0 until countNaturals) {
            val natIdx = startNatural + i
            if (natIdx >= MidiNoteUtil.TOTAL_NATURALS_8OCT) break
            val midi = MidiNoteUtil.naturalIndexToMidi(natIdx)
            val hwIdx = if (midi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) midi - MidiNoteUtil.HW_MIN_MIDI else -1
            val stepIdx = MidiNoteUtil.hwStepIndex(midi)
            val x = stage.x + xShift + i * pitch
            list.add(
                Key(
                    midiNote = midi,
                    natural = true,
                    row = rowIndex,
                    hwKeyIndex = hwIdx,
                    stepIndex = stepIdx,
                    rect = PRect(x, stage.y + bh + vg, kw, wh),
                    radius = natCr,
                    ledW = lw,
                    ledH = max(4f, drnd(wh * (if (stepMode) 0.32f else 0.38f))),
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
                val hwIdx = if (sharpMidi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) sharpMidi - MidiNoteUtil.HW_MIN_MIDI else -1
                list.add(
                    Key(
                        midiNote = sharpMidi,
                        natural = false,
                        row = rowIndex,
                        hwKeyIndex = hwIdx,
                        stepIndex = -1,
                        rect = PRect(cx - bw / 2f, stage.y, bw, bh),
                        radius = sharpCr,
                        ledW = lw,
                        ledH = max(3.5f, drnd(bh * 0.40f)),
                    )
                )
            }
        }
        return list
    }

    fun keyAt(px: Float, py: Float): Key? {
        if (!touchStage.contains(px, py)) return null
        return keys.firstOrNull { !it.natural && it.rect.contains(px, py) }
            ?: keys.firstOrNull { it.natural && it.rect.contains(px, py) }
    }

    fun keyNear(px: Float, py: Float, slop: Float): Key? {
        keyAt(px, py)?.let { return it }
        if (!touchStage.contains(px, py)) return null
        return keys.firstOrNull {
            px >= it.rect.minX - slop && px <= it.rect.maxX + slop &&
                py >= it.rect.minY - slop * 0.5f && py <= it.rect.maxY + slop * 0.5f
        }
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
    modifier: Modifier = Modifier,
) {
    var compactOctShift by remember { mutableIntStateOf(0) }
    var holdEnabled by remember { mutableStateOf(false) }
    var panOffset by remember(mode, visibleNaturalsPerRow) { mutableFloatStateOf(-1f) }
    val latchedMidi = remember { mutableStateMapOf<Int, Boolean>() }
    val touchedMidiCounts = remember { mutableStateMapOf<Int, Int>() }
    val pointerKeys = remember { HashMap<PointerId, Pair<Int, Int>>() } // pointerId -> (midiNote, hwKeyIndex)

    val g = remember(w, h, mode, visibleNaturalsPerRow, compactOctShift, panOffset, stepNumbers) {
        DualKeybedGeometry(
            size = PSize(w, h),
            mode = mode,
            visibleNaturalsPerRow = visibleNaturalsPerRow,
            compactOctaveShift = compactOctShift,
            panNaturalOffset = panOffset,
            stepMode = stepNumbers,
        )
    }

    fun sendNoteOn(midi: Int, hwIdx: Int, vel: Int) {
        val prev = touchedMidiCounts[midi] ?: 0
        touchedMidiCounts[midi] = prev + 1
        if (prev > 0) return
        if (mode == HostKeybedMode.COMPACT_TEST && compactOctShift == 0 && hwIdx in 0 until MidiNoteUtil.HW_KEY_COUNT) {
            feed.key(hwIdx, true, vel)
        } else {
            val v = if (vel in 1..127) vel else 100
            feed.midiToFirmware(MidiNoteUtil.noteOnBytes(midi, v))
        }
    }

    fun sendNoteOff(midi: Int, hwIdx: Int) {
        val prev = touchedMidiCounts[midi] ?: 0
        if (prev <= 1) {
            touchedMidiCounts.remove(midi)
            if (mode == HostKeybedMode.COMPACT_TEST && compactOctShift == 0 && hwIdx in 0 until MidiNoteUtil.HW_KEY_COUNT) {
                feed.key(hwIdx, false)
            } else {
                feed.midiToFirmware(MidiNoteUtil.noteOffBytes(midi))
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
        for (midi in latchedMidi.keys.toList()) {
            val hwIdx = if (midi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) midi - MidiNoteUtil.HW_MIN_MIDI else -1
            sendNoteOff(midi, hwIdx)
        }
        latchedMidi.clear()
    }

    DisposableEffect(mode, compactOctShift) {
        onDispose {
            clearAllActiveNotes()
        }
    }

    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontFamily = RfmFonts.hardware, color = theme.keyText.color)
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
            val ledOff = theme.ledOff.color
            val led = theme.led.color

            for (rowInfo in g.rows) {
                val st = rowInfo.stage
                clipRect(st.x * d, st.y * d, st.maxX * d, st.maxY * d) {
                    for (k in g.keys) {
                        if (k.row != rowInfo.row) continue
                        val r = k.rect
                        val hwDown = k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT && L.keyDown(k.hwKeyIndex)
                        val midiDown = (touchedMidiCounts[k.midiNote] ?: 0) > 0 || latchedMidi[k.midiNote] == true
                        val down = hwDown || midiDown
                        val dy = if (down) 1.5f * d else 0f
                        val xPx = r.x * d
                        val yPx = r.y * d + dy
                        val wPx = r.w * d
                        val hPx = r.h * d
                        val cr = CornerRadius(k.radius * d)

                        val baseFace = if (k.natural) {
                            if (down) lerp(theme.key.color, theme.hi.color, 0.75f) else theme.key.color
                        } else {
                            if (down) lerp(theme.key.color, theme.hi.color, 0.48f)
                            else lerp(theme.key.color, theme.lo.color, 0.54f)
                        }
                        val topBevel = if (k.natural) lerp(theme.hi.color, Color.White, 0.08f)
                        else lerp(baseFace, theme.hi.color, 0.35f)
                        val dropColor = if (k.natural) theme.lo.color else lerp(theme.lo.color, Color.Black, 0.45f)
                        val dropPx = (if (down) 1.8f else if (k.natural) 3.6f else 4.2f) * d

                        drawRoundRect(dropColor, Offset(xPx, yPx + dropPx), Size(wPx, hPx), cr)
                        val keyPath = Path().apply { addRoundRect(RoundRect(xPx, yPx, xPx + wPx, yPx + hPx, cr)) }
                        clipPath(keyPath) {
                            drawRect(topBevel, Offset(xPx, yPx), Size(wPx, hPx))
                            val faceGrad = Brush.verticalGradient(
                                colors = listOf(
                                    lerp(baseFace, theme.hi.color, if (k.natural) 0.16f else 0.12f),
                                    baseFace,
                                    lerp(baseFace, if (k.natural) theme.lo.color else Color.Black, if (k.natural) 0.14f else 0.24f),
                                ),
                                startY = yPx + 2f * d,
                                endY = yPx + hPx,
                            )
                            drawRoundRect(faceGrad, Offset(xPx, yPx + 2f * d), Size(wPx, hPx), cr)
                            drawRect(
                                Color.Black.copy(alpha = if (down) 0.06f else 0.14f),
                                Offset(xPx, yPx + hPx - 2.5f * d),
                                Size(wPx, 2.5f * d),
                            )
                            if (down) {
                                val vel = if (k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT) {
                                    feed.keyVelocities[k.hwKeyIndex].let { if (it in 1..127) it else 100 }
                                } else 100
                                val vNorm = KeybedGeometry.clamp(
                                    (vel - KeybedGeometry.VEL_MIN).toFloat() / (KeybedGeometry.VEL_MAX - KeybedGeometry.VEL_MIN),
                                    0f,
                                    1f,
                                )
                                drawRect(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, led.copy(alpha = 0.10f + 0.24f * vNorm)),
                                        startY = yPx + hPx * 0.22f,
                                        endY = yPx + hPx,
                                    ),
                                    Offset(xPx, yPx),
                                    Size(wPx, hPx),
                                )
                                drawRoundRect(
                                    led.copy(alpha = 0.25f + 0.45f * vNorm),
                                    Offset(xPx, yPx),
                                    Size(wPx, hPx),
                                    cr,
                                    style = Stroke(1.4f * d),
                                )
                            } else {
                                drawRoundRect(
                                    theme.hi.color.copy(alpha = if (k.natural) 0.20f else 0.14f),
                                    Offset(xPx, yPx),
                                    Size(wPx, hPx),
                                    cr,
                                    style = Stroke(0.9f * d),
                                )
                            }
                        }

                        // LED slot
                        val hwLevel = if (k.hwKeyIndex in 0 until MidiNoteUtil.HW_KEY_COUNT) L.keys[k.hwKeyIndex] else 0
                        val level = if (midiDown) max(hwLevel, 255) else hwLevel
                        val a = LedLevel.alpha(level)
                        val showStep = stepNumbers && k.natural && k.stepIndex in 0..15
                        val nf = min(13f, max(7.5f, Math.round(r.w * 0.22f).toFloat()))
                        val spacing = Math.round(r.h * 0.06f).toFloat()
                        val textH = if (showStep) nf * 1.25f else 0f
                        val groupH = k.ledH + if (showStep) spacing + textH else 0f
                        val lx = r.x + (r.w - k.ledW) / 2f
                        val ly = r.y + (r.h - groupH) / 2f
                        if (LedLevel.lit(level)) {
                            glowRoundRect(led, lx * d, ly * d + dy, k.ledW * d, k.ledH * d, 2.5f * d, 4.5f * d)
                        } else {
                            drawRoundRect(ledOff, Offset(lx * d, ly * d + dy), Size(k.ledW * d, k.ledH * d), CornerRadius(2.5f * d))
                            if (a > 0f) {
                                drawRoundRect(led.copy(alpha = a), Offset(lx * d, ly * d + dy), Size(k.ledW * d, k.ledH * d), CornerRadius(2.5f * d))
                            }
                        }

                        if (showStep) {
                            val t = measurer.measure("${k.stepIndex + 1}", labelStyle.copy(fontSize = (nf * d).toSp()))
                            drawText(
                                t,
                                topLeft = Offset(
                                    (r.x + r.w / 2f) * d - t.size.width / 2f,
                                    (ly + k.ledH + spacing) * d + dy + (textH * d - t.size.height) / 2f,
                                ),
                            )
                        } else if (k.natural && r.w >= 20f) {
                            val isC = ((k.midiNote % 12) + 12) % 12 == 0
                            val isF = ((k.midiNote % 12) + 12) % 12 == 5
                            val showNote = isC || (isF && r.w >= 30f)
                            val bottomRoom = (r.h - k.ledH) / 2f
                            if (showNote && bottomRoom >= 11f) {
                                val lbl = MidiNoteUtil.noteName(k.midiNote)
                                val lf = min(10.5f, max(7f, Math.round(min(r.w * 0.24f, bottomRoom * 0.52f)).toFloat()))
                                val lblColor = theme.keyText.color.copy(alpha = if (down) 0.95f else if (isC) 0.85f else 0.52f)
                                val t = measurer.measure(lbl, labelStyle.copy(fontSize = (lf * d).toSp(), color = lblColor))
                                drawText(
                                    t,
                                    topLeft = Offset(
                                        (r.x + r.w / 2f) * d - t.size.width / 2f,
                                        (r.maxY - bottomRoom * 0.45f) * d + dy - t.size.height / 2f,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top header bar (Compact audition bar OR Dual-Row 8-Octave range/pan + zoom bar)
        if (mode == HostKeybedMode.COMPACT_TEST) {
            CompactHeaderBar(
                g = g,
                theme = theme,
                compactOctShift = compactOctShift,
                holdEnabled = holdEnabled,
                onOctShift = { delta ->
                    val next = (compactOctShift + delta).coerceIn(-2, 2)
                    if (next != compactOctShift) {
                        clearAllActiveNotes()
                        compactOctShift = next
                    }
                },
                onToggleHold = {
                    val next = !holdEnabled
                    holdEnabled = next
                    if (!next) {
                        for (midi in latchedMidi.keys.toList()) {
                            val hwIdx = if (midi in MidiNoteUtil.HW_MIN_MIDI..MidiNoteUtil.HW_MAX_MIDI) midi - MidiNoteUtil.HW_MIN_MIDI else -1
                            sendNoteOff(midi, hwIdx)
                        }
                        latchedMidi.clear()
                    }
                },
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
                onPanOffset = { panOffset = it },
                onStepPan = { octDelta ->
                    val cur = g.effectivePanOffset
                    panOffset = KeybedGeometry.clamp(cur + octDelta * 7f, 0f, g.maxPanOffset)
                },
                onZoomChange = onZoomChange,
            )
        }

        // Multi-touch glissando key surface
        val curGeo by rememberUpdatedState(g)
        val curHold by rememberUpdatedState(holdEnabled)
        Box(
            Modifier
                .place(g.touchStage)
                .testTag("keybed")
                .pointerInput(mode, compactOctShift) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val gg = curGeo
                            val isHold = curHold
                            for (c in ev.changes) {
                                val px = c.position.x / density + gg.touchStage.x
                                val py = c.position.y / density + gg.touchStage.y
                                val id = c.id
                                if (c.pressed && !c.previousPressed) {
                                    if (feed.learnActive) continue
                                    val key = gg.keyNear(px, py, gg.gap * 0.6f) ?: continue
                                    if (isHold && mode == HostKeybedMode.COMPACT_TEST) {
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
                                        pointerKeys[id] = key.midiNote to key.hwKeyIndex
                                        sendNoteOn(key.midiNote, key.hwKeyIndex, vel)
                                    }
                                    c.consume()
                                } else if (c.pressed) {
                                    if (isHold && mode == HostKeybedMode.COMPACT_TEST) {
                                        c.consume()
                                        continue
                                    }
                                    val key = gg.keyNear(px, py, gg.gap) ?: continue
                                    val old = pointerKeys[id]
                                    if (old != null) {
                                        if (old.first != key.midiNote) {
                                            val vel = if (feed.expressiveVelocity) gg.velocityFor(key, py) else 0
                                            pointerKeys[id] = key.midiNote to key.hwKeyIndex
                                            sendNoteOn(key.midiNote, key.hwKeyIndex, vel)
                                            sendNoteOff(old.first, old.second)
                                        }
                                    } else if (!feed.learnActive) {
                                        val vel = if (feed.expressiveVelocity) gg.velocityFor(key, py) else 0
                                        pointerKeys[id] = key.midiNote to key.hwKeyIndex
                                        sendNoteOn(key.midiNote, key.hwKeyIndex, vel)
                                    }
                                    c.consume()
                                } else if (!c.pressed && c.previousPressed) {
                                    pointerKeys.remove(id)?.let { (midi, hwIdx) ->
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
    compactOctShift: Int,
    holdEnabled: Boolean,
    onOctShift: (Int) -> Unit,
    onToggleHold: () -> Unit,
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
                    color = theme.label.color.copy(alpha = 0.88f),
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
            text = "OCT−",
            theme = theme,
            fontSize = f,
            enabled = compactOctShift > -2,
            tag = "compact-oct-down",
        ) { onOctShift(-1) }

        MiniStripButton(
            text = "OCT+",
            theme = theme,
            fontSize = f,
            enabled = compactOctShift < 2,
            tag = "compact-oct-up",
        ) { onOctShift(1) }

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
    onPanOffset: (Float) -> Unit,
    onStepPan: (Int) -> Unit,
    onZoomChange: ((Int) -> Unit)?,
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
