// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// v5.32 Full Expressive Isomorphic Grid Surface:
//   - 5 layouts: 4THS (LinnStrument), WICKI-HAYDEN, HARMONIC TABLE, JANKO, XEN-CUSTOM (stepX/stepY)
//   - 4 densities: 6x4, 8x5 (default), 10x5, 12x6
//   - 3 label modes: NOTE (C4), DEGREE (d0..dN), CENTS (+0c..+1200c)
//   - Multitouch polyphonic play, Y-slide (CC74/AT), optional X-slide pitch bend, HOLD/LATCH, OCT-/+
package com.quixotic7.remotefm1.ui.faceplate

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.roundToInt

enum class IsomorphicLayout(val id: String, val label: String, val stepX: Int, val stepY: Int) {
    FOURTHS("4ths", "4THS", 1, 5),
    WICKI_HAYDEN("wicki", "WICKI", 2, 7),
    HARMONIC_TABLE("harm", "HARM", 7, 4),
    JANKO("janko", "JANKO", 2, 1),
    XEN_CUSTOM("xen", "XEN", 1, 4);

    fun next(): IsomorphicLayout = entries[(ordinal + 1) % entries.size]
}

enum class IsomorphicLabelMode(val label: String) {
    NOTE("NOTE"),
    DEGREE("DEG"),
    CENTS("CENTS");

    fun next(): IsomorphicLabelMode = entries[(ordinal + 1) % entries.size]
}

object IsomorphicGridMath {
    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun noteAt(
        col: Int,
        rowFromBottom: Int,
        baseNote: Int,
        layout: IsomorphicLayout,
        customStepX: Int = layout.stepX,
        customStepY: Int = layout.stepY,
    ): Int {
        val sx = if (layout == IsomorphicLayout.XEN_CUSTOM) customStepX.coerceIn(1, 12) else layout.stepX
        val sy = if (layout == IsomorphicLayout.XEN_CUSTOM) customStepY.coerceIn(1, 12) else layout.stepY
        return (baseNote + col * sx + rowFromBottom * sy).coerceIn(0, 127)
    }

    fun formatLabel(note: Int, baseNote: Int, mode: IsomorphicLabelMode, periodSteps: Int = 12): String {
        val safeP = periodSteps.coerceAtLeast(1)
        return when (mode) {
            IsomorphicLabelMode.NOTE -> {
                val n = note.coerceIn(0, 127)
                "${NOTE_NAMES[n % 12]}${n / 12 - 1}"
            }
            IsomorphicLabelMode.DEGREE -> {
                val d = ((note - baseNote) % safeP + safeP) % safeP
                "d$d"
            }
            IsomorphicLabelMode.CENTS -> {
                val d = ((note - baseNote) % safeP + safeP) % safeP
                val c = (d * 1200.0 / safeP).roundToInt()
                "+${c}c"
            }
        }
    }

    fun isRoot(note: Int, rootPc: Int, periodSteps: Int = 12): Boolean {
        val safeP = periodSteps.coerceAtLeast(1)
        return ((note - rootPc) % safeP + safeP) % safeP == 0
    }
}

@Composable
fun IsomorphicGridSurface(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    w: Float,
    h: Float,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
    val measurer = rememberTextMeasurer()

    var layout by remember {
        mutableStateOf(
            IsomorphicLayout.entries.firstOrNull { it.id == prefs.getString("iso.layout", "4ths") }
                ?: IsomorphicLayout.FOURTHS,
        )
    }
    var densityIdx by remember { mutableIntStateOf(prefs.getInt("iso.density", 1).coerceIn(0, 3)) }
    var labelMode by remember {
        mutableStateOf(
            IsomorphicLabelMode.entries.firstOrNull { it.name == prefs.getString("iso.label", "NOTE") }
                ?: IsomorphicLabelMode.NOTE,
        )
    }
    var customX by remember { mutableIntStateOf(prefs.getInt("iso.stepX", 1).coerceIn(1, 12)) }
    var customY by remember { mutableIntStateOf(prefs.getInt("iso.stepY", 4).coerceIn(1, 12)) }
    var octOffset by remember { mutableIntStateOf(prefs.getInt("iso.oct", 0).coerceIn(-3, 3)) }
    var holdEnabled by remember { mutableStateOf(false) }
    var xSlideBend by remember { mutableStateOf(false) }
    val activeNotes = remember { mutableStateMapOf<Int, Int>() } // note -> refCount
    val heldNotes = remember { mutableStateMapOf<Int, Boolean>() }
    val pointerNote = remember { mutableStateMapOf<PointerId, Pair<Int, Float>>() } // pointer -> (note, downX)

    val densities = listOf(6 to 4, 8 to 5, 10 to 5, 12 to 6)
    val (cols, rows) = densities[densityIdx]
    val baseNote = (48 + octOffset * 12).coerceIn(12, 84)
    val accent = Color(0xFFFF8631)
    val bg = theme.body.color
    val surf = theme.key.color
    val txt = theme.label.color

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("isomorphic-grid-surface"),
    ) {
        // Compact control rail above grid (zero overlap with 4:3 core LCD)
        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IsoPill(layout.label, accent, txt, active = true, tag = "iso-layout-btn") {
                val next = layout.next()
                layout = next
                prefs.edit().putString("iso.layout", next.id).apply()
            }
            if (layout == IsomorphicLayout.XEN_CUSTOM) {
                IsoPill("X:$customX", accent, txt, active = false, tag = "iso-stepx-btn") {
                    customX = (customX % 12) + 1
                    prefs.edit().putInt("iso.stepX", customX).apply()
                }
                IsoPill("Y:$customY", accent, txt, active = false, tag = "iso-stepy-btn") {
                    customY = (customY % 12) + 1
                    prefs.edit().putInt("iso.stepY", customY).apply()
                }
            }
            IsoPill("${cols}x$rows", accent, txt, active = false, tag = "iso-density-btn") {
                densityIdx = (densityIdx + 1) % densities.size
                prefs.edit().putInt("iso.density", densityIdx).apply()
            }
            IsoPill(labelMode.label, accent, txt, active = false, tag = "iso-label-btn") {
                val next = labelMode.next()
                labelMode = next
                prefs.edit().putString("iso.label", next.name).apply()
            }
            IsoPill("OCT-", accent, txt, active = false, tag = "iso-oct-dn") {
                octOffset = (octOffset - 1).coerceIn(-3, 3)
                prefs.edit().putInt("iso.oct", octOffset).apply()
            }
            IsoPill("OCT+", accent, txt, active = false, tag = "iso-oct-up") {
                octOffset = (octOffset + 1).coerceIn(-3, 3)
                prefs.edit().putInt("iso.oct", octOffset).apply()
            }
            IsoPill("X-BND", accent, txt, active = xSlideBend, tag = "iso-xbend-btn") {
                xSlideBend = !xSlideBend
            }
            IsoPill(if (holdEnabled) "HOLD●" else "HOLD", accent, txt, active = holdEnabled, tag = "iso-hold-btn") {
                holdEnabled = !holdEnabled
                if (!holdEnabled) {
                    heldNotes.keys.toList().forEach { n -> feed.midiToFirmware(byteArrayOf(0x80.toByte(), (n and 127).toByte(), 0)) }
                    heldNotes.clear()
                    activeNotes.clear()
                }
            }
            IsoPill("CLR", accent, txt, active = false, tag = "iso-clear-btn") {
                heldNotes.keys.toList().forEach { n -> feed.midiToFirmware(byteArrayOf(0x80.toByte(), (n and 127).toByte(), 0)) }
                activeNotes.keys.toList().forEach { n -> feed.midiToFirmware(byteArrayOf(0x80.toByte(), (n and 127).toByte(), 0)) }
                heldNotes.clear()
                activeNotes.clear()
                pointerNote.clear()
            }
        }

        // Multitouch expressive isomorphic grid canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 2.dp)
                .clip(RoundedCornerShape(6.dp))
                .pointerInput(cols, rows, baseNote, layout, customX, customY, holdEnabled, xSlideBend) {
                    awaitEachGesture {
                        while (true) {
                            val event = awaitPointerEvent()
                            val cellW = size.width.toFloat() / cols
                            val cellH = size.height.toFloat() / rows
                            for (ch in event.changes) {
                                val id = ch.id
                                if (ch.pressed && !ch.previousPressed) {
                                    val c = (ch.position.x / cellW).toInt().coerceIn(0, cols - 1)
                                    val rTop = (ch.position.y / cellH).toInt().coerceIn(0, rows - 1)
                                    val rBot = rows - 1 - rTop
                                    val note = IsomorphicGridMath.noteAt(c, rBot, baseNote, layout, customX, customY)
                                    val vel = ((1f - (ch.position.y % cellH) / cellH) * 56f + 68f).toInt().coerceIn(32, 127)
                                    if (holdEnabled && heldNotes.containsKey(note)) {
                                        feed.midiToFirmware(byteArrayOf(0x80.toByte(), (note and 127).toByte(), 0))
                                        heldNotes.remove(note)
                                        activeNotes.remove(note)
                                    } else {
                                        feed.midiToFirmware(byteArrayOf(0x90.toByte(), (note and 127).toByte(), (vel and 127).toByte()))
                                        activeNotes[note] = (activeNotes[note] ?: 0) + 1
                                        if (holdEnabled) heldNotes[note] = true
                                    }
                                    pointerNote[id] = note to ch.position.x
                                    ch.consume()
                                } else if (ch.pressed && ch.previousPressed) {
                                    val prev = pointerNote[id]
                                    if (prev != null) {
                                        val localY = (ch.position.y % cellH) / cellH
                                        val cc74 = ((1f - localY) * 127f).toInt().coerceIn(0, 127)
                                        feed.midiToFirmware(byteArrayOf(0xB0.toByte(), 74, (cc74 and 127).toByte()))
                                        if (xSlideBend) {
                                            val dxSemi = (ch.position.x - prev.second) / cellW
                                            val bend = (8192 + (dxSemi * 4096f / 2f).toInt()).coerceIn(0, 16383)
                                            feed.midiToFirmware(byteArrayOf(0xE0.toByte(), (bend and 127).toByte(), ((bend shr 7) and 127).toByte()))
                                        }
                                    }
                                    ch.consume()
                                } else if (!ch.pressed && ch.previousPressed) {
                                    val prev = pointerNote.remove(id)
                                    if (prev != null && !holdEnabled) {
                                        val n = prev.first
                                        val cnt = (activeNotes[n] ?: 1) - 1
                                        if (cnt <= 0) {
                                            activeNotes.remove(n)
                                            feed.midiToFirmware(byteArrayOf(0x80.toByte(), (n and 127).toByte(), 0))
                                        } else {
                                            activeNotes[n] = cnt
                                        }
                                    }
                                    if (xSlideBend) feed.midiToFirmware(byteArrayOf(0xE0.toByte(), 0, 64))
                                    ch.consume()
                                }
                            }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                },
        ) {
            val cw = size.width / cols
            val ch = size.height / rows
            val gap = 3f
            for (rTop in 0 until rows) {
                val rBot = rows - 1 - rTop
                for (c in 0 until cols) {
                    val note = IsomorphicGridMath.noteAt(c, rBot, baseNote, layout, customX, customY)
                    val isRoot = IsomorphicGridMath.isRoot(note, baseNote % 12)
                    val isPressed = activeNotes.containsKey(note) || heldNotes.containsKey(note)
                    val isFifth = ((note - baseNote) % 12 + 12) % 12 == 7
                    val fill: Color = when {
                        isPressed -> accent
                        isRoot -> accent.copy(alpha = 0.28f)
                        isFifth -> Color(0xFF42A5F5).copy(alpha = 0.18f)
                        else -> surf
                    }
                    val stroke: Color = if (isRoot || isPressed) accent else txt.copy(alpha = 0.22f)
                    val tl = Offset(c * cw + gap * 0.5f, rTop * ch + gap * 0.5f)
                    val sz = Size((cw - gap).coerceAtLeast(4f), (ch - gap).coerceAtLeast(4f))
                    drawRoundRect(fill, tl, sz, CornerRadius(6f, 6f))
                    drawRoundRect(stroke, tl, sz, CornerRadius(6f, 6f), style = Stroke(width = if (isRoot) 2f else 1f))
                    val lbl = IsomorphicGridMath.formatLabel(note, baseNote, labelMode)
                    val res = measurer.measure(
                        lbl,
                        style = TextStyle(
                            fontFamily = RfmFonts.ui,
                            fontSize = if (cols >= 10) 8.sp else 10.sp,
                            fontWeight = if (isRoot || isPressed) FontWeight.Bold else FontWeight.Medium,
                            color = if (isPressed) Color.Black else txt,
                        ),
                    )
                    drawText(
                        res,
                        topLeft = Offset(tl.x + (sz.width - res.size.width) * 0.5f, tl.y + (sz.height - res.size.height) * 0.5f),
                    )
                }
            }
        }
    }
}

@Composable
private fun IsoPill(
    label: String,
    accent: Color,
    txt: Color,
    active: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) accent.copy(alpha = 0.26f) else Color.Black.copy(alpha = 0.28f))
            .border(1.dp, if (active) accent else txt.copy(alpha = 0.30f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (active) accent else txt),
        )
    }
}
