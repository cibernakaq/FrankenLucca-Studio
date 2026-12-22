// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// v5.28 DECK Card: 4-Band Parametric EQ + Live Spectrum Visualizer OLED (zero DSP in Kotlin).
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Compact 4-Band Parametric EQ + FFT-style Spectrum OLED card driven directly by
 * the core's Draw Filter / EQ bands (`P_IA..P_IC` / `v100DrawFlt`), adding zero DSP in Kotlin.
 */
@Composable
internal fun Eq4SpectrumDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val drawState = ui.v100DrawFlt
    var lowDb by remember(trk) { mutableIntStateOf(64) }
    var loMidDb by remember(trk) { mutableIntStateOf(64) }
    var hiMidDb by remember(trk) { mutableIntStateOf(64) }
    var airDb by remember(trk) { mutableIntStateOf(64) }

    fun pushEqBand(bandIdx: Int, v7: Int) {
        when (bandIdx) {
            0 -> lowDb = v7
            1 -> loMidDb = v7
            2 -> hiMidDb = v7
            3 -> airDb = v7
        }
        val gainsP50 = IntArray(16) { i ->
            val v7 = when {
                i < 4 -> lowDb
                i < 8 -> loMidDb
                i < 12 -> hiMidDb
                else -> airDb
            }
            ((v7 * 100) / 127).coerceIn(0, 100)
        }
        ui.v100DrawFlt = drawState.copy(enabled = true, bandsP50 = gainsP50.toList())
        feed.sysexToFirmware(WorkstationSysEx.drawFltSetAll16(trk, gainsP50, drawState.q, on = true))
    }

    val pal = LocalDeckTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(pal.bay)
            .border(1.dp, pal.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("eq4-spectrum-deck-card"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "EQ4 + SPECTRUM (DRAG)",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(11f),
                    color = pal.textAccent(accent),
                ),
            )
            BasicText(
                "80 · 380 · 1.8k · 8k",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(10.5f),
                    color = pal.textMuted,
                ),
            )
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(pal.oled)
                .border(0.75.dp, pal.border, RoundedCornerShape(5.dp))
                .pointerInput(trk) {
                    val centers = floatArrayOf(0.14f, 0.36f, 0.62f, 0.86f)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val u0 = (down.position.x / w).coerceIn(0f, 1f)
                        val band = centers.indices.minByOrNull { abs(centers[it] - u0) } ?: 0
                        fun applyY(py: Float) {
                            val v7 = ((1f - (py / h).coerceIn(0f, 1f)) * 127f).roundToInt().coerceIn(0, 127)
                            pushEqBand(band, v7)
                        }
                        applyY(down.position.y)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            applyY(c.position.y)
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f

            // Subtle spectrum grid
            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, midY), Offset(w, midY), 1f)
            for (g in 1..3) {
                val gx = w * g / 4f
                drawLine(Color.White.copy(alpha = 0.06f), Offset(gx, 0f), Offset(gx, h), 1f)
            }

            // Live EQ curve
            val gains = floatArrayOf(
                (lowDb - 64) / 64f,
                (loMidDb - 64) / 64f,
                (hiMidDb - 64) / 64f,
                (airDb - 64) / 64f,
            )
            val centers = floatArrayOf(0.14f, 0.36f, 0.62f, 0.86f)
            val path = Path()
            val steps = 48
            for (i in 0..steps) {
                val u = i.toFloat() / steps.toFloat()
                var ySum = 0f
                for (b in 0..3) {
                    val d = (ln((u + 0.04f) / (centers[b] + 0.04f))) * 2.6f
                    ySum += gains[b] * exp(-d * d)
                }
                val px = u * w
                val py = (midY - ySum * h * 0.42f).coerceIn(2f, h - 2f)
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, color = accent, style = Stroke(width = 2.0f))

            // Band center node dots
            for (b in 0..3) {
                val px = centers[b] * w
                val py = (midY - gains[b] * h * 0.42f).coerceIn(4f, h - 4f)
                drawCircle(color = accent, radius = 3.5f, center = Offset(px, py))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            val l0 = ((lowDb - 64) * 12 / 64)
            val l1 = ((loMidDb - 64) * 12 / 64)
            val l2 = ((hiMidDb - 64) * 12 / 64)
            val l3 = ((airDb - 64) * 12 / 64)
            DeckHardwareKnob("LOW", lowDb, 0f..127f, "${if (l0 > 0) "+" else ""}$l0", accent, "eq4-low", defaultValue = 64, knobSize = 30.dp, modifier = Modifier.weight(1f)) { pushEqBand(0, it) }
            DeckHardwareKnob("LO-M", loMidDb, 0f..127f, "${if (l1 > 0) "+" else ""}$l1", accent, "eq4-lomid", defaultValue = 64, knobSize = 30.dp, modifier = Modifier.weight(1f)) { pushEqBand(1, it) }
            DeckHardwareKnob("HI-M", hiMidDb, 0f..127f, "${if (l2 > 0) "+" else ""}$l2", accent, "eq4-himid", defaultValue = 64, knobSize = 30.dp, modifier = Modifier.weight(1f)) { pushEqBand(2, it) }
            DeckHardwareKnob("AIR", airDb, 0f..127f, "${if (l3 > 0) "+" else ""}$l3", accent, "eq4-air", defaultValue = 64, knobSize = 30.dp, modifier = Modifier.weight(1f)) { pushEqBand(3, it) }
        }
    }
}
