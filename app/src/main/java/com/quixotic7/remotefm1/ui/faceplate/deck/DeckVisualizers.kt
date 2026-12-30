// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Active-tab-gated real-time Obsidian OLED Canvas visualizers with direct touch interaction.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias
import com.quixotic7.remotefm1.ui.faceplate.smatDestLabel
import com.quixotic7.remotefm1.ui.faceplate.smatSourceLabel
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private val OLED_BG: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.oled
private val OLED_BORDER: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.border

/**
 * Tab 1 (`1 · OSC`): Precision phase oscilloscope + 24-bin harmonic analyzer on pitch-black OLED.
 * Telemetry-driven: crisp static instrument waveform when idle, live phosphor expansion on audio.
 */
@Composable
internal fun DeckSrcOscVisualizer(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean,
    height: Dp = 176.dp,
    modifier: Modifier = Modifier,
) {
    val phaseState = rememberActiveDeckPhase(isActiveTab = isActiveTab, durationMs = 2400)
    val engId by remember(ui) { derivedStateOf { resolveFrankenLuccaEngineAlias(ui.liveEngineId ?: ui.v090State.engineId) } }
    val telem = feed.telemetry
    val kn0 = (ui.slotTelem.getOrNull(0)?.normVal?.takeIf { it in 0..127 } ?: 64) / 127f
    val kn1 = (ui.slotTelem.getOrNull(1)?.normVal?.takeIf { it in 0..127 } ?: 64) / 127f
    val kn2 = (ui.slotTelem.getOrNull(2)?.normVal?.takeIf { it in 0..127 } ?: 64) / 127f
    val kn3 = (ui.slotTelem.getOrNull(3)?.normVal?.takeIf { it in 0..127 } ?: 64) / 127f
    val oledBorder = OLED_BORDER

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(OLED_BG)
            .border(1.dp, oledBorder, RoundedCornerShape(8.dp))
            .testTag("deck-vis-src-osc")
            .drawWithCache {
                val path = Path()
                val fillPath = Path()
                val fillBrush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.16f), Color.Transparent))
                val glowStroke = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val coreStroke = Stroke(width = 2.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val glowColor = accent.copy(alpha = 0.28f)
                val gridMaj = Color.White.copy(alpha = 0.11f)
                val gridMin = Color.White.copy(alpha = 0.05f)
                val barBg = Color.White.copy(alpha = 0.035f)
                val peakColor = Color.White.copy(alpha = 0.75f)
                val colLow = accent
                val colMid = DECK_ACCENT_FLT
                val colHigh = DECK_ACCENT_ENV.copy(alpha = 0.90f)
                onDrawBehind {
                    val phase = phaseState.value
                    val w = size.width
                    val h = size.height
                    val splitX = w * 0.56f
                    val pad = 10f
                    val vu = max(telem.vuL, telem.vuR).coerceIn(0f, 1f)
                    val liveDrift = if (vu > 0.02f) phase * 2f * PI.toFloat() else 0.12f * sin(phase * 2f * PI.toFloat())

                    // Subtle OLED oscilloscope graticule
                    for (g in 1..3) {
                        val gy = pad + (h - 2f * pad) * (g / 4f)
                        drawLine(if (g == 2) gridMaj else gridMin, Offset(pad, gy), Offset(splitX - pad, gy), 1f)
                    }
                    for (vx in 1..3) {
                        val gx = pad + (splitX - pad * 2f) * (vx / 4f)
                        drawLine(gridMin, Offset(gx, pad), Offset(gx, h - pad), 1f)
                    }
                    drawLine(oledBorder, Offset(splitX, 8f), Offset(splitX, h - 8f), 1.2f)

                    // Left: Multi-oscillator phase oscilloscope with gradient under-fill
                    val scopeW = (splitX - pad * 2f).coerceAtLeast(1f)
                    val midY = h * 0.5f
                    val vuAmp = (0.34f + 0.52f * vu) * (h * 0.39f)
                    path.rewind()
                    fillPath.rewind()
                    val steps = 80
                    val h8 = ui.hyper8V2State
                    val selectedOp = h8.ops.getOrElse(h8.selectedOp.coerceIn(0, 7)) { h8.ops.first() }
                    val modDepth = if (engId == 55) (selectedOp.fbAmt / 127f) * 2.4f + 0.5f else 0.4f + kn1 * 2.1f
                    val ratio = if (engId == 55) (selectedOp.coarse.coerceAtLeast(1)).toFloat() else (1f + kn2 * 3.5f)
                    val detune = 0.08f + kn3 * 0.35f

                    for (i in 0..steps) {
                        val u = i.toFloat() / steps
                        val x = pad + u * scopeW
                        val t = u * 2f * PI.toFloat() * 2f + liveDrift
                        val yNorm = if (engId == 61 && ui.vitalisWaveNodes.size >= 4) {
                            val nIdx = ((u * (ui.vitalisWaveNodes.size - 1)).toInt()).coerceIn(0, ui.vitalisWaveNodes.lastIndex)
                            val base = ui.vitalisWaveNodes[nIdx]
                            val mod = sin(t * (1f + ui.v090State.vitalisOscModAmt / 48f)) * 0.25f * (ui.v090State.vitalisOscMod.coerceIn(0, 2))
                            (base * 0.85f + mod).coerceIn(-1f, 1f)
                        } else {
                            val carrier = sin(t + sin(t * ratio) * modDepth)
                            val unison = sin(t * (1f + detune * 0.04f) + 0.7f) * 0.45f * kn0
                            ((carrier + unison) / 1.45f).coerceIn(-1f, 1f)
                        }
                        val y = midY - yNorm * vuAmp
                        if (i == 0) {
                            path.moveTo(x, y)
                            fillPath.moveTo(x, midY)
                            fillPath.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(pad + scopeW, midY)
                    fillPath.close()
                    drawPath(fillPath, fillBrush)
                    drawPath(path, glowColor, style = glowStroke)
                    drawPath(path, accent, style = coreStroke)

                    // Right: 24-bin precision spectral analyzer with peak-hold caps
                    val specX0 = splitX + pad
                    val specW = (w - specX0 - pad).coerceAtLeast(1f)
                    val bins = 24
                    val binStep = specW / bins
                    val barW = (binStep * 0.66f).coerceAtLeast(2f)
                    val maxBarH = h - pad * 2f
                    val energyScale = 0.72f + 0.28f * vu

                    for (b in 0 until bins) {
                        val harmMag = if (engId == 61 && b < ui.vitalisHarmonics.size) {
                            ui.vitalisHarmonics[b].coerceIn(0, 127) / 127f
                        } else {
                            val bf = b * (16f / bins)
                            val rolloff = 1f / (1f + bf * (0.28f + (1f - kn0) * 0.65f))
                            val formant = exp(-((bf - (2f + kn1 * 10f)).pow(2)) / (4.5f + kn2 * 6f))
                            val oddEven = if (b % 2 == 0) 1f else (0.35f + 0.65f * kn3)
                            ((rolloff * 0.65f + formant * 0.55f) * oddEven).coerceIn(0.05f, 1f)
                        }
                        val bh = (harmMag * energyScale * maxBarH).coerceAtLeast(3f)
                        val bx = specX0 + b * binStep + (binStep - barW) * 0.5f
                        val by = h - pad - bh
                        val col = when {
                            b < 6 -> colLow
                            b < 15 -> colMid
                            else -> colHigh
                        }
                        drawRoundRect(
                            color = barBg,
                            topLeft = Offset(bx, pad),
                            size = Size(barW, maxBarH),
                            cornerRadius = CornerRadius(1.5f, 1.5f),
                        )
                        drawRoundRect(
                            color = col.copy(alpha = 0.85f),
                            topLeft = Offset(bx, by),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(1.5f, 1.5f),
                        )
                        drawRect(
                            color = peakColor,
                            topLeft = Offset(bx, (by - 2.5f).coerceAtLeast(pad)),
                            size = Size(barW, 1.5f),
                        )
                    }
                }
            },
    )
}

/**
 * Tab 2 (`2 · FLT`): Directly touch-draggable Dual-Filter Bode frequency response curve + EQ curve.
 * Dragging horizontally sweeps Cutoff; dragging vertically sweeps Resonance of the closer filter node.
 */
@Composable
internal fun DeckFilterBodeVisualizer(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean,
    height: Dp = 176.dp,
    onDragFilter: ((isFlt2: Boolean, cut: Int, res: Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val h8 = ui.hyper8V2State
    val drawFlt = ui.v100DrawFlt
    val currentH8 by rememberUpdatedState(h8)
    val currentDragCb by rememberUpdatedState(onDragFilter)
    val oledBg = OLED_BG

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(OLED_BG)
            .border(1.dp, OLED_BORDER, RoundedCornerShape(8.dp))
            .testTag("deck-vis-flt-eq")
            .pointerInput(onDragFilter != null) {
                if (currentDragCb == null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val padX = 12f
                    val innerW = (size.width.toFloat() - 2f * padX).coerceAtLeast(1f)
                    val downNormX = ((down.position.x - padX) / innerW).coerceIn(0f, 1f)
                    val d1 = abs(downNormX - currentH8.fltCut / 127f)
                    val d2 = if (currentH8.flt2Mode != 0) abs(downNormX - currentH8.flt2Cut / 127f) else Float.MAX_VALUE
                    val targetFlt2 = d2 < d1

                    fun applyDrag(pos: Offset) {
                        val padY = 12f
                        val innerH = (size.height.toFloat() - 2f * padY).coerceAtLeast(1f)
                        val cut = (((pos.x - padX) / innerW).coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
                        val res = ((1f - ((pos.y - padY) / innerH).coerceIn(0f, 1f)) * 127f).roundToInt().coerceIn(0, 127)
                        currentDragCb?.invoke(targetFlt2, cut, res)
                    }
                    applyDrag(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        applyDrag(c.position)
                    }
                }
            }
            .drawWithCache {
                val eqPath = Path()
                val bodePath = Path()
                val fillPath = Path()
                val fillBrush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.02f)))
                val eqStrokeOn = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val eqStrokeOff = Stroke(width = 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val glowStroke = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val bodeStroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val ring1Stroke = Stroke(2.0f)
                val ring2Stroke = Stroke(1.8f)
                val gridMaj = Color.White.copy(alpha = 0.14f)
                val gridMin = Color.White.copy(alpha = 0.05f)
                val glowCol = accent.copy(alpha = 0.28f)
                onDrawBehind {
                    val w = size.width
                    val h = size.height
                    val padX = 12f
                    val padY = 12f
                    val innerW = (w - 2f * padX).coerceAtLeast(1f)
                    val innerH = (h - 2f * padY).coerceAtLeast(1f)
                    val zeroDbY = padY + innerH * 0.48f

                    for (row in 1..3) {
                        val gy = padY + innerH * (row / 4f)
                        drawLine(if (row == 2) gridMaj else gridMin, Offset(padX, gy), Offset(w - padX, gy), 1f)
                    }
                    drawLine(gridMaj, Offset(padX, zeroDbY), Offset(w - padX, zeroDbY), 1.0f)
                    for (g in 1..5) {
                        val gx = padX + innerW * (g / 6f)
                        drawLine(gridMin, Offset(gx, padY), Offset(gx, h - padY), 1f)
                    }

                    fun filterGainDb(normFreq: Float, mode: Int, cut7: Int, res7: Int, isFlt2: Boolean): Float {
                        if (!isFlt2 && mode == 0) return 0f
                        if (isFlt2 && mode == 0) return 0f
                        val cutNorm = (cut7.coerceIn(0, 127) / 127f).coerceIn(0.04f, 0.96f)
                        val q = 0.5f + (res7.coerceIn(0, 127) / 127f) * 4.5f
                        val ratio = (normFreq - cutNorm) * 6.5f
                        val resPeak = q * 0.18f * exp(-(ratio * ratio) * 2.2f)
                        val slope = if (!isFlt2 && (mode == 5 || mode == 6)) 2.1f else if (isFlt2 && mode != 2) 2.0f else 1.25f
                        return when {
                            (!isFlt2 && (mode == 1 || mode == 5)) || (isFlt2 && (mode == 1 || mode == 2)) -> {
                                val roll = if (normFreq > cutNorm) -((normFreq - cutNorm) * slope * 1.45f) else 0f
                                (roll + resPeak).coerceIn(-1.1f, 0.75f)
                            }
                            (!isFlt2 && (mode == 3 || mode == 6)) || (isFlt2 && mode == 3) -> {
                                val roll = if (normFreq < cutNorm) -((cutNorm - normFreq) * slope * 1.45f) else 0f
                                (roll + resPeak).coerceIn(-1.1f, 0.75f)
                            }
                            (!isFlt2 && mode == 2) || (isFlt2 && mode == 4) -> {
                                val bp = -abs(normFreq - cutNorm) * 2.0f
                                (bp + resPeak * 0.9f).coerceIn(-1.1f, 0.75f)
                            }
                            !isFlt2 && mode == 4 -> (-0.95f * exp(-(ratio * ratio) * 3.0f)).coerceIn(-1.1f, 0.4f)
                            else -> {
                                val comb = if (mode == 8 || mode == 9) sin(normFreq * 26f + (if (mode == 9) PI.toFloat() else 0f)) * 0.25f else 0f
                                (resPeak * 1.15f + comb).coerceIn(-0.9f, 0.8f)
                            }
                        }
                    }

                    eqPath.rewind()
                    val steps = 72
                    for (i in 0..steps) {
                        val u = i.toFloat() / steps
                        val bPos = u * 15f
                        val b0 = bPos.toInt().coerceIn(0, 15)
                        val b1 = (b0 + 1).coerceIn(0, 15)
                        val frac = bPos - b0
                        val v0 = drawFlt.bandsP50.getOrElse(b0) { 50 } / 100f
                        val v1 = drawFlt.bandsP50.getOrElse(b1) { 50 } / 100f
                        val eqDb = ((v0 + (v1 - v0) * frac) - 0.5f) * (if (drawFlt.enabled) 0.9f else 0.30f)
                        val x = padX + u * innerW
                        val y = (zeroDbY - eqDb * (innerH * 0.44f)).coerceIn(padY, h - padY)
                        if (i == 0) eqPath.moveTo(x, y) else eqPath.lineTo(x, y)
                    }
                    drawPath(
                        eqPath,
                        DECK_ACCENT_ENV.copy(alpha = if (drawFlt.enabled) 0.75f else 0.24f),
                        style = if (drawFlt.enabled) eqStrokeOn else eqStrokeOff,
                    )

                    val mix = h8.fltMix.coerceIn(0, 127) / 127f
                    val driveLift = (h8.flt2Drive.coerceIn(0, 127) / 127f) * 0.14f
                    bodePath.rewind()
                    fillPath.rewind()
                    for (i in 0..steps) {
                        val u = i.toFloat() / steps
                        val g1 = filterGainDb(u, h8.fltMode, h8.fltCut, h8.fltRes, isFlt2 = false)
                        val g2 = filterGainDb(u, h8.flt2Mode, h8.flt2Cut, h8.flt2Res, isFlt2 = true) + driveLift
                        val combined = when (h8.fltRoute) {
                            1 -> g1 * (1f - mix) + g2 * mix
                            2 -> g1
                            3 -> if (u < 0.5f) g1 else g2
                            else -> g1 + g2 * mix
                        }
                        val eqBias = if (drawFlt.enabled) {
                            val bi = (u * 15f).toInt().coerceIn(0, 15)
                            ((drawFlt.bandsP50.getOrElse(bi) { 50 } - 50) / 50f) * 0.42f
                        } else 0f
                        val x = padX + u * innerW
                        val y = (zeroDbY - (combined + eqBias) * (innerH * 0.45f)).coerceIn(padY, h - padY)
                        if (i == 0) {
                            bodePath.moveTo(x, y)
                            fillPath.moveTo(x, h - padY)
                            fillPath.lineTo(x, y)
                        } else {
                            bodePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(padX + innerW, h - padY)
                    fillPath.close()

                    drawPath(fillPath, fillBrush)
                    drawPath(bodePath, glowCol, style = glowStroke)
                    drawPath(bodePath, accent, style = bodeStroke)

                    val cut1X = padX + (h8.fltCut.coerceIn(0, 127) / 127f) * innerW
                    val res1Y = padY + (1f - h8.fltRes.coerceIn(0, 127) / 127f) * innerH
                    drawLine(accent.copy(alpha = 0.35f), Offset(cut1X, padY), Offset(cut1X, h - padY), 1.2f)
                    drawCircle(accent.copy(alpha = 0.25f), radius = 10f, center = Offset(cut1X, res1Y))
                    drawCircle(oledBg, radius = 5.5f, center = Offset(cut1X, res1Y))
                    drawCircle(accent, radius = 5.5f, center = Offset(cut1X, res1Y), style = ring1Stroke)

                    if (h8.flt2Mode != 0) {
                        val cut2X = padX + (h8.flt2Cut.coerceIn(0, 127) / 127f) * innerW
                        val res2Y = padY + (1f - h8.flt2Res.coerceIn(0, 127) / 127f) * innerH
                        drawLine(DECK_ACCENT_ENV.copy(alpha = 0.35f), Offset(cut2X, padY), Offset(cut2X, h - padY), 1.2f)
                        drawCircle(DECK_ACCENT_ENV.copy(alpha = 0.25f), radius = 9f, center = Offset(cut2X, res2Y))
                        drawCircle(oledBg, radius = 5.0f, center = Offset(cut2X, res2Y))
                        drawCircle(DECK_ACCENT_ENV, radius = 5.0f, center = Offset(cut2X, res2Y), style = ring2Stroke)
                    }
                }
            },
    )
}

/**
 * Tab 3 (`3 · ENV`): Dual/Multi-LFO animated waveform trace + modulation speed/depth envelope.
 */
@Composable
internal fun DeckEnvDualLfoVisualizer(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean,
    modifier: Modifier = Modifier,
) {
    val phaseState = rememberActiveDeckPhase(isActiveTab = isActiveTab, durationMs = 2600)
    val h8 = ui.hyper8V2State
    val lfo1 = h8.lfos.getOrElse(0) { h8.lfos.first() }
    val lfo2 = h8.lfos.getOrElse(1) { h8.lfos.first() }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(OLED_BG)
            .border(1.dp, OLED_BORDER, RoundedCornerShape(10.dp))
            .testTag("deck-vis-env-lfo"),
    ) {
        val phase = phaseState.value
        val w = size.width
        val h = size.height
        val pad = 10f
        val innerW = (w - 2f * pad).coerceAtLeast(1f)
        val midY = h * 0.5f
        val amp = h * 0.36f

        drawLine(Color.White.copy(alpha = 0.14f), Offset(pad, midY), Offset(w - pad, midY), 1f)

        fun lfoSample(shape: Int, u: Float): Float = when (shape.coerceIn(0, 7)) {
            1 -> 1f - 4f * abs((u % 1f) - 0.5f) // TRI
            2 -> 2f * (u % 1f) - 1f             // SAW
            3 -> if ((u % 1f) < 0.5f) 1f else -1f // SQR
            else -> sin(u * 2f * PI.toFloat())  // SIN / S&H / EXP
        }

        val steps = 64
        val p1 = Path()
        val p2 = Path()
        val rate1 = 1.5f + (lfo1.rate / 127f) * 3.5f
        val depth1 = (abs(lfo1.depth).coerceAtLeast(18) / 64f).coerceIn(0.25f, 1f)
        val rate2 = 1.2f + (lfo2.rate / 127f) * 3.2f
        val depth2 = (abs(lfo2.depth).coerceAtLeast(16) / 64f).coerceIn(0.20f, 1f)

        for (i in 0..steps) {
            val u = i.toFloat() / steps
            val x = pad + u * innerW
            val y1 = midY - lfoSample(lfo1.shape, u * rate1 + phase) * amp * depth1
            val y2 = midY - lfoSample(lfo2.shape, u * rate2 + phase * 1.4f) * amp * depth2
            if (i == 0) {
                p1.moveTo(x, y1)
                p2.moveTo(x, y2)
            } else {
                p1.lineTo(x, y1)
                p2.lineTo(x, y2)
            }
        }
        drawPath(p2, DECK_ACCENT_MOD.copy(alpha = 0.72f), style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p1, accent, style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))

        if (isActiveTab) {
            val dotX = pad + phase * innerW
            val dotY = midY - lfoSample(lfo1.shape, phase * rate1 + phase) * amp * depth1
            drawCircle(accent.copy(alpha = 0.30f), radius = 6.5f, center = Offset(dotX, dotY))
            drawCircle(accent, radius = 3.2f, center = Offset(dotX, dotY))
        }
    }
}

/**
 * Tab 4 (`4 · MOD / XYZ`): Visual signal-routing matrix / chorded splines + modulation pulse intensity bars.
 */
@Composable
internal fun DeckModMatrixVisualizer(
    ui: FaceplateUi,
    accent: Color,
    isActiveTab: Boolean,
    modifier: Modifier = Modifier,
) {
    val phaseState = rememberActiveDeckPhase(isActiveTab = isActiveTab, durationMs = 2100)
    val activeSmat = ui.modSlots.filter { it.isActive }.take(5)
    val h8Routes = ui.hyper8V2State.lfos.mapIndexedNotNull { idx, lfo ->
        if (lfo.dst == 0) null else Triple("LFO${idx + 1}", listOf("OFF", "FLT1", "FLT2", "PTCH", "FM", "MRPH", "PW", "AMP").getOrElse(lfo.dst) { "DST" }, lfo.depth)
    }

    val routes: List<Triple<String, String, Int>> = if (activeSmat.isNotEmpty()) {
        activeSmat.map { Triple(smatSourceLabel(it.src), smatDestLabel(it.dst), it.amt) }
    } else if (h8Routes.isNotEmpty()) {
        h8Routes
    } else {
        listOf(
            Triple("LFO 1", "FLT1 CUT", 42),
            Triple("ENV 1", "MORPH", 65),
            Triple("XYZ-X", "PITCH", -18),
        )
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(OLED_BG)
            .border(1.dp, OLED_BORDER, RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("deck-vis-mod-mat"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                if (activeSmat.isNotEmpty()) "SMAT 40 LIVE CHORD ROUTING (${activeSmat.size})" else "MOD BUS SPLINE PREVIEW",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = accent),
            )
            BasicText(
                "SRC → SPLINE → DST",
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = Color(0xFF94A3B8)),
            )
        }
        Canvas(Modifier.fillMaxWidth().height(112.dp)) {
            val phase = phaseState.value
            val w = size.width
            val h = size.height
            val n = routes.size.coerceAtLeast(1)
            val srcX = 48f
            val dstX = w - 110f
            val barX = w - 58f
            val barMaxW = 50f
            val rowH = h / n.toFloat()

            for (i in 0 until n) {
                val (src, dst, amt) = routes[i]
                val ySrc = rowH * (i + 0.5f)
                val yDst = rowH * (((i * 2) % n) + 0.5f)
                val col = if (amt >= 0) accent else DECK_ACCENT_ENV
                val strength = (abs(amt).coerceIn(10, 100) / 100f)

                val spline = Path().apply {
                    moveTo(srcX, ySrc)
                    val cx = (srcX + dstX) * 0.5f
                    cubicTo(cx, ySrc, cx, yDst, dstX, yDst)
                }
                drawPath(spline, col.copy(alpha = 0.25f + 0.45f * strength), style = Stroke(width = 1.6f + 1.8f * strength, cap = StrokeCap.Round))

                drawCircle(col, radius = 4.0f, center = Offset(srcX, ySrc))
                drawCircle(DECK_ACCENT_OSC, radius = 4.0f, center = Offset(dstX, yDst))

                if (isActiveTab) {
                    val t = (phase + i * 0.23f) % 1f
                    val mt = 1f - t
                    val cx = (srcX + dstX) * 0.5f
                    val px = mt * mt * mt * srcX + 3f * mt * mt * t * cx + 3f * mt * t * t * cx + t * t * t * dstX
                    val py = mt * mt * mt * ySrc + 3f * mt * mt * t * ySrc + 3f * mt * t * t * yDst + t * t * t * yDst
                    drawCircle(col.copy(alpha = 0.30f), radius = 5.5f, center = Offset(px, py))
                    drawCircle(Color.White, radius = 2.2f, center = Offset(px, py))
                }

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.06f),
                    topLeft = Offset(barX, ySrc - 3.5f),
                    size = Size(barMaxW, 7f),
                    cornerRadius = CornerRadius(2.5f, 2.5f),
                )
                drawRoundRect(
                    color = col,
                    topLeft = Offset(barX, ySrc - 3.5f),
                    size = Size((barMaxW * strength).coerceAtLeast(3f), 7f),
                    cornerRadius = CornerRadius(2.5f, 2.5f),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            routes.take(3).forEach { (src, dst, amt) ->
                BasicText(
                    "$src→$dst (${amt}%)",
                    Modifier.weight(1f),
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = Color(0xFF94A3B8)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Tab 5 (`5 · FX`): Telemetry-reactive Delay Tap profile, Shimmer gradient envelope, and Master LUFS/GR bars.
 */
@Composable
internal fun DeckFxBusVisualizer(
    ui: FaceplateUi,
    feed: PanelFeed,
    distSend: Int,
    chorSend: Int,
    dlySend: Int,
    revSend: Int,
    accent: Color,
    isActiveTab: Boolean,
    modifier: Modifier = Modifier,
) {
    val telem = feed.telemetry
    val isDry = ui.presetFxMode == 2
    val oledBorder = OLED_BORDER

    Canvas(
        modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(OLED_BG)
            .border(1.dp, oledBorder, RoundedCornerShape(8.dp))
            .testTag("deck-vis-fx-bus"),
    ) {
        val w = size.width
        val h = size.height
        val pad = 10f
        val z1End = w * 0.36f
        val z2End = w * 0.72f
        val vu = max(telem.vuL, telem.vuR).coerceIn(0f, 1f)

        drawLine(oledBorder, Offset(z1End, 8f), Offset(z1End, h - 8f), 1.2f)
        drawLine(oledBorder, Offset(z2End, 8f), Offset(z2End, h - 8f), 1.2f)
        for (g in 1..3) {
            val gy = pad + (h - 2f * pad) * (g / 4f)
            drawLine(Color.White.copy(alpha = 0.05f), Offset(pad, gy), Offset(w - pad, gy), 1f)
        }

        // Zone 1: Delay Tap-Echo Impulse Profile
        val dlyNorm = if (isDry) 0.1f else (dlySend.coerceIn(0, 127) / 127f)
        val chorNorm = if (isDry) 0.1f else (chorSend.coerceIn(0, 127) / 127f)
        val tapCount = 7
        val tapW = (z1End - pad * 2f) / tapCount
        for (t in 0 until tapCount) {
            val decay = (1f - t / tapCount.toFloat()).pow(1.22f) * (0.28f + 0.72f * dlyNorm)
            val bh = (decay * (h - pad * 2f)).coerceAtLeast(4f)
            val bx = pad + t * tapW + tapW * 0.22f
            val col = if (t % 2 == 0) DECK_ACCENT_FLT else accent
            drawRoundRect(
                color = col.copy(alpha = if (isDry) 0.22f else 0.85f),
                topLeft = Offset(bx, h - pad - bh),
                size = Size((tapW * 0.54f).coerceAtLeast(3f), bh),
                cornerRadius = CornerRadius(2f, 2f),
            )
            if (chorNorm > 0.2f && !isDry) {
                drawRect(Color.White.copy(alpha = 0.70f), Offset(bx, h - pad - bh - 2f), Size((tapW * 0.54f).coerceAtLeast(3f), 1.5f))
            }
        }

        // Zone 2: Reverb Shimmer Decay Curve w/ Gradient Fill
        val revNorm = if (isDry) 0.08f else (revSend.coerceIn(0, 127) / 127f)
        val z2X0 = z1End + pad
        val z2W = (z2End - z2X0 - pad).coerceAtLeast(1f)
        val revPath = Path()
        val revFill = Path()
        val revSteps = 36
        for (i in 0..revSteps) {
            val u = i.toFloat() / revSteps
            val env = exp(-u * (3.2f - revNorm * 2.0f)) * (0.28f + 0.72f * revNorm)
            val x = z2X0 + u * z2W
            val y = h - pad - (env.coerceIn(0.02f, 1f) * (h - pad * 2f))
            if (i == 0) {
                revPath.moveTo(x, y)
                revFill.moveTo(x, h - pad)
                revFill.lineTo(x, y)
            } else {
                revPath.lineTo(x, y)
                revFill.lineTo(x, y)
            }
        }
        revFill.lineTo(z2X0 + z2W, h - pad)
        revFill.close()
        drawPath(revFill, Brush.verticalGradient(listOf(accent.copy(alpha = if (isDry) 0.06f else 0.24f), Color.Transparent)))
        drawPath(revPath, accent.copy(alpha = if (isDry) 0.25f else 0.92f), style = Stroke(width = 2.2f, cap = StrokeCap.Round))

        // Zone 3: Precision Stereo LUFS & Compressor GR Meters (Segmented Telemetry Bars)
        val z3X0 = z2End + pad
        val z3W = (w - z3X0 - pad).coerceAtLeast(1f)
        val barH = (h - pad * 2f - 14f) / 3f
        val vuL = max(telem.vuL, 0.08f).coerceIn(0f, 1f)
        val vuR = max(telem.vuR, 0.08f).coerceIn(0f, 1f)
        val compGr = ((distSend / 127f) * 0.45f + vu * 0.40f).coerceIn(0.06f, 1f)

        val bars = listOf(vuL to DECK_ACCENT_OSC, vuR to accent, compGr to DECK_ACCENT_ENV)
        val segs = 14
        val segGap = 2f
        val segW = ((z3W - (segs - 1) * segGap) / segs).coerceAtLeast(2f)
        bars.forEachIndexed { idx, (level, col) ->
            val by = pad + idx * (barH + 7f)
            val lit = (level * segs).roundToInt().coerceIn(1, segs)
            for (s in 0 until segs) {
                val sx = z3X0 + s * (segW + segGap)
                val c = if (s < lit) (if (s >= 12) DECK_ACCENT_SEQ else col) else Color(0xFF171D27)
                drawRoundRect(c, Offset(sx, by), Size(segW, barH), CornerRadius(1.5f, 1.5f))
            }
        }
    }
}

/**
 * Tab 6 (`6 · SEQ`): Mutate 8-Axis Radar + ARP->Step 16-Step Gate Strip + NPU / Wasm Status LEDs.
 */
@Composable
internal fun DeckMutateSeqVisualizer(
    ui: FaceplateUi,
    accent: Color,
    isActiveTab: Boolean,
    modifier: Modifier = Modifier,
) {
    val mut = ui.smartMutate
    val lmid = ui.linearMidi
    val userDsp = ui.v100UserDsp
    val aiActive = userDsp.loadedName.isNotBlank() && !userDsp.bypass
    val oledBorder = OLED_BORDER

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(OLED_BG)
            .border(1.dp, oledBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("deck-vis-mut-seq"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            val w = size.width
            val h = size.height
            val splitX = w * 0.34f
            drawLine(oledBorder, Offset(splitX, 4f), Offset(splitX, h - 4f), 1.2f)

            // Left: 8-Axis Smart Mutate Polygon
            val cx = splitX * 0.5f
            val cy = h * 0.5f
            val maxR = min(splitX, h) * 0.40f
            drawCircle(Color.White.copy(alpha = 0.10f), radius = maxR, center = Offset(cx, cy), style = Stroke(1f))
            drawCircle(Color.White.copy(alpha = 0.06f), radius = maxR * 0.5f, center = Offset(cx, cy), style = Stroke(1f))

            val intensity = (mut.intensityPct.coerceIn(5, 100) / 100f)
            val radarPath = Path()
            for (k in 0 until 8) {
                val angle = (k / 8f) * 2f * PI.toFloat() - PI.toFloat() * 0.5f
                val activeBit = ((mut.groupMask ushr k) and 1) != 0
                val r = maxR * (if (activeBit) 0.32f + 0.68f * intensity else 0.16f)
                val px = cx + cos(angle) * r
                val py = cy + sin(angle) * r
                if (k == 0) radarPath.moveTo(px, py) else radarPath.lineTo(px, py)
            }
            radarPath.close()
            drawPath(radarPath, accent.copy(alpha = 0.24f))
            drawPath(radarPath, accent, style = Stroke(width = 1.8f, join = StrokeJoin.Round))

            // Right: ARP->Step 16-step gate grid
            val gx0 = splitX + 10f
            val gw = (w - gx0 - 6f).coerceAtLeast(1f)
            val cols = 16
            val cellW = gw / cols
            val playIdx = ui.dawPlayStep16
            for (s in 0 until cols) {
                val activeStep = ((ui.dawSkiffStepMask16 ushr s) and 1) != 0
                val isHead = isActiveTab && playIdx in 0..15 && s == playIdx
                val barH = if (activeStep) (h * 0.64f) else (h * 0.20f)
                val col = when {
                    isHead -> DECK_ACCENT_ENV
                    activeStep -> DECK_ACCENT_OSC
                    else -> Color(0xFF1A202B)
                }
                drawRoundRect(
                    color = col,
                    topLeft = Offset(gx0 + s * cellW + 1.5f, h - 6f - barH),
                    size = Size((cellW - 3f).coerceAtLeast(2f), barH),
                    cornerRadius = CornerRadius(2f, 2f),
                )
            }
        }

        val npuCaps = remember { com.quixotic7.remotefm1.ai.HexagonAiCompanion.detectCapabilities() }
        val npuReady = npuCaps.npuTier.hasNpu
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeckStatusLedBadge(npuCaps.statusBadge, npuReady, DECK_ACCENT_OSC, Modifier.weight(1f))
            DeckStatusLedBadge("WASM DSP", aiActive, accent, Modifier.weight(1f))
            DeckStatusLedBadge(
                if (ui.arpMode > 0) "ARP ON ${ui.arpStepCurrentLen}/${ui.arpStepMaxLen}" else "ARP ${ui.arpStepCurrentLen}/${ui.arpStepMaxLen}",
                ui.arpMode > 0,
                DECK_ACCENT_FLT,
                Modifier.weight(1f),
            )
            DeckStatusLedBadge(
                if (lmid.loaded) "MIDI ${if (lmid.state == 1) "PLAY" else "RDY"}" else "MIDI IDLE",
                lmid.loaded,
                DECK_ACCENT_ENV,
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DeckStatusLedBadge(
    label: String,
    lit: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(pal.oled)
            .border(1.dp, pal.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (lit) color else Color(0xFF334155)),
        )
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(10.5f),
                color = if (lit) Color(0xFFF1F5F9) else Color(0xFF94A3B8),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
