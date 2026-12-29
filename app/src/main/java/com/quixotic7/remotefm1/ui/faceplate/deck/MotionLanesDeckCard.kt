// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.27: Caustic-3 Style Drawable 16-Step Motion Lanes Floating Drawer (ED_CRV op 58 act=2/3/4)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

@Composable
internal fun MotionLanesDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    var activeLane by remember { mutableIntStateOf(0) }
    var pageIdx by remember { mutableIntStateOf(0) } // 0..63 => steps 0..1023
    var smoothOn by remember { mutableStateOf(false) }
    val steps = remember(trk, activeLane, pageIdx) { mutableStateListOf(*Array(16) { 0 }) }

    LaunchedEffect(trk, activeLane, pageIdx) {
        feed.sysexToFirmware(WorkstationSysEx.encodeV527MotionLaneRead(trk, activeLane, pageIdx * 16))
    }

    fun pushLane() {
        feed.sysexToFirmware(WorkstationSysEx.encodeV527MotionLaneWrite(trk, activeLane, steps.toIntArray(), pageIdx * 16))
    }

    fun setAt(x: Float, y: Float, w: Float, h: Float) {
        val idx = ((x / w) * 16f).toInt().coerceIn(0, 15)
        val valNorm = (1f - (y / h)).coerceIn(0f, 1f)
        val signed = ((valNorm * 200f) - 100f).toInt().coerceIn(-100, 100)
        steps[idx] = signed
        pushLane()
    }

    DeckCard(modifier.testTag("motion-lanes-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "MOTION LANES (T${trk + 1} · PG ${pageIdx + 1}/64)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = accent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DeckMiniBtn("◀", "motion-page-prev", active = false, accent = accent) {
                    pageIdx = (pageIdx + 63) % 64
                }
                DeckMiniBtn("▶", "motion-page-next", active = false, accent = accent) {
                    pageIdx = (pageIdx + 1) % 64
                }
                DeckMiniBtn(if (smoothOn) "SLEW ON" else "STEP", "motion-smooth-btn", active = smoothOn, accent = Color(0xFF3EE8C8)) {
                    smoothOn = !smoothOn
                    feed.sysexToFirmware(WorkstationSysEx.seqProV555CfgRaw(trk = trk, motionSmooth = if (smoothOn) 1 else 0))
                }
                for (ln in 0 until 4) {
                    DeckMiniBtn("L${ln + 1}", "motion-lane-btn-$ln", active = activeLane == ln, accent = accent) {
                        activeLane = ln
                    }
                }
                DeckMiniBtn("CLR", "motion-lane-clear-btn", active = false, accent = Color(0xFFFF5E5E)) {
                    for (i in 0 until 16) steps[i] = 0
                    feed.sysexToFirmware(WorkstationSysEx.encodeV527MotionLaneClear(trk, activeLane, pageIdx * 16))
                }
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(pal.oled)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                .pointerInput(trk, activeLane) {
                    detectTapGestures { pos -> setAt(pos.x, pos.y, size.width.toFloat(), size.height.toFloat()) }
                }
                .pointerInput(trk, activeLane) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        setAt(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat())
                    }
                }
                .testTag("motion-lane-canvas"),
        ) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f
            val barW = w / 16f
            drawLine(color = Color(0xFF45505C), start = Offset(0f, midY), end = Offset(w, midY), strokeWidth = 1f)
            for (i in 0 until 16) {
                val v = steps[i] / 100f
                val bh = kotlin.math.abs(v) * (h * 0.44f)
                val topY = if (v >= 0f) midY - bh else midY
                val col = if (v >= 0f) accent else Color(0xFF3EE8C8)
                drawRect(
                    color = col.copy(alpha = if (i % 4 == 0) 0.90f else 0.72f),
                    topLeft = Offset(i * barW + 2f, topY),
                    size = Size((barW - 4f).coerceAtLeast(2f), bh.coerceAtLeast(2f)),
                )
            }
        }
        BasicText(
            "Drag across bars to draw bipolar modulation (-100%..+100%) synced to core motion lane ${activeLane + 1}.",
            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = pal.textMuted),
        )
    }
}
