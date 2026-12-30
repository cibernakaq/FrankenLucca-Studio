// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.49 Interactive 8-Node Touch MSEG Canvas (Pigments 6 / Serum 2 UX) inside DECK > MOD.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.abs
import kotlin.math.roundToInt

private val MSEG_MODE_LABELS = listOf("OFF", "1-SHOT", "LOOP", "PING")

@Composable
internal fun MsegTouchCanvasCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val pal = LocalDeckTheme.current
    var mode by remember(trk) { mutableIntStateOf(2) }
    var selPt by remember(trk) { mutableIntStateOf(0) }
    val levels = remember(trk) { mutableStateListOf(0, 90, 50, 75, -20, 40, -60, 0) }
    val curves = remember(trk) { mutableStateListOf(0, 0, 0, 0, 0, 0, 0, 0) }

    fun pushMsegPoint(idx: Int, lvl: Int, crv: Int) {
        val data = intArrayOf(
            41, trk and 7, mode and 3, idx and 7,
            (lvl + 100).coerceIn(0, 127), 32, (crv + 64).coerceIn(0, 127),
        )
        val out = ByteArray(data.size + 7)
        out[0] = WorkstationSysEx.SYSEX_START
        out[1] = WorkstationSysEx.ID_NON_COMMERCIAL
        out[2] = WorkstationSysEx.HDR_F
        out[3] = WorkstationSysEx.HDR_L
        out[4] = WorkstationSysEx.CMD_C
        out[5] = 94
        for (i in data.indices) out[6 + i] = (data[i] and 0x7F).toByte()
        out[out.size - 1] = WorkstationSysEx.SYSEX_END
        feed.sysexToFirmware(out)
    }

    DeckCard(modifier.fillMaxWidth().testTag("mseg-touch-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "MSEG 8-POINT TOUCH CANVAS · PT ${selPt + 1}",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = pal.textAccent(accent)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                MSEG_MODE_LABELS.forEachIndexed { idx, lbl ->
                    DeckMiniBtn(lbl, "mseg-mode-$idx", active = mode == idx, accent = accent) {
                        mode = idx
                        pushMsegPoint(selPt, levels[selPt], curves[selPt])
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(pal.oled)
                .border(1.dp, pal.border, RoundedCornerShape(8.dp))
                .testTag("mseg-touch-canvas")
                .pointerInput(trk) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        var activeIdx = 0
                        var bestDist = Float.MAX_VALUE
                        for (i in 0 until 8) {
                            val px = (i / 7f) * (w - 16f) + 8f
                            val d = abs(down.position.x - px)
                            if (d < bestDist) { bestDist = d; activeIdx = i }
                        }
                        selPt = activeIdx
                        fun apply(py: Float) {
                            val norm = (1f - ((py - 8f) / (h - 16f))).coerceIn(0f, 1f)
                            val v = (norm * 200f - 100f).roundToInt().coerceIn(-100, 100)
                            levels[activeIdx] = v
                            pushMsegPoint(activeIdx, v, curves[activeIdx])
                        }
                        apply(down.position.y)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            apply(c.position.y)
                        }
                    }
                }
                .drawWithCache {
                    val path = Path()
                    val stroke = Stroke(width = 2.6f, cap = StrokeCap.Round)
                    val gridColor = Color.White.copy(alpha = 0.14f)
                    onDrawBehind {
                        val w = size.width
                        val h = size.height
                        val pad = 8f
                        val midY = h * 0.5f
                        drawLine(gridColor, Offset(pad, midY), Offset(w - pad, midY), 1f)
                        path.rewind()
                        for (i in 0 until 8) {
                            val x = pad + (i / 7f) * (w - 2f * pad)
                            val y = pad + (1f - (levels[i] + 100f) / 200f) * (h - 2f * pad)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = accent, style = stroke)
                        for (i in 0 until 8) {
                            val x = pad + (i / 7f) * (w - 2f * pad)
                            val y = pad + (1f - (levels[i] + 100f) / 200f) * (h - 2f * pad)
                            drawCircle(
                                color = if (i == selPt) Color.White else accent,
                                radius = if (i == selPt) 6f else 4.2f,
                                center = Offset(x, y),
                            )
                        }
                    }
                },
        )
        DeckSliderRow(
            title = "CURVE P${selPt + 1}",
            value = curves[selPt],
            range = -64f..63f,
            display = "${curves[selPt]}",
            accent = accent,
            tag = "mseg-curve-slider",
            defaultValue = 0,
        ) { nv ->
            curves[selPt] = nv
            pushMsegPoint(selPt, levels[selPt], nv)
        }
    }
}
