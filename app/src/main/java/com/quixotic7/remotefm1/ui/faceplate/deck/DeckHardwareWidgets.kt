// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Anodized Obsidian Hardware Rack Widget Kit for Studio Deck v5.0.0+
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.SlotTelem
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val RACK_CHASSIS_TOP = Color(0xFF141922)
private val RACK_CHASSIS_MID = Color(0xFF10141C)
private val RACK_CHASSIS_BOT = Color(0xFF0B0E14)
private val RACK_HEADER_BG = Color(0xFF090C11)
private val RACK_BORDER = Color(0xFF222A37)

/**
 * Machined matte Obsidian hardware bay with slim section-accent top edge LED bar,
 * precision dark title strip, illuminated status LED, and optional trailing keycaps.
 */
@Composable
internal fun DeckRackModule(
    title: String,
    accent: Color = DECK_CYAN,
    ledOn: Boolean = true,
    modifier: Modifier = Modifier,
    headerTrailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val pal = LocalDeckTheme.current
    val shape = RoundedCornerShape(10.dp)
    val bgBrush = Brush.verticalGradient(listOf(pal.rackTop, pal.rackMid, pal.rackBot))
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, pal.border, shape)
            .drawBehind {
                // Crisp subtle top hairline accent bar (zero cartoon screws)
                drawLine(
                    color = accent.copy(alpha = if (ledOn) 0.75f else 0.22f),
                    start = Offset(10f, 1.0f),
                    end = Offset(size.width - 10f, 1.0f),
                    strokeWidth = 1.8f,
                    cap = StrokeCap.Round,
                )
            },
    ) {
        // Machined title bar with crisp status LED
        Row(
            Modifier
                .fillMaxWidth()
                .background(pal.rackHeader)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (ledOn) accent else pal.ledOff),
            )
            BasicText(
                title,
                Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(11.5f),
                    letterSpacing = dsp(0.75f),
                    color = if (ledOn) pal.textAccent(accent) else pal.textMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            headerTrailing()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(pal.border.copy(alpha = 0.7f)))
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            content = content,
        )
    }
}

/**
 * Machined rotary encoder inspired by ASM Leviasynth / Waldorf Iridium:
 * 25-segment discrete LED collar, radial-lit aluminum cap, center-detent bipolar support,
 * drag halo feedback, and recessed pitch-black OLED readout pill.
 */
@Composable
internal fun DeckHardwareKnob(
    label: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color = DECK_CYAN,
    tag: String,
    defaultValue: Int = range.start.roundToInt(),
    bipolar: Boolean = range.start < 0f,
    knobSize: Dp = 54.dp,
    modifier: Modifier = Modifier,
    modDeltaProvider: (() -> Float)? = null,
    onChange: (Int) -> Unit,
) {
    val span = (range.endInclusive - range.start).coerceAtLeast(1f)
    val norm = ((value.toFloat() - range.start) / span).coerceIn(0f, 1f)
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)
    val pal = LocalDeckTheme.current
    val isDragging = remember { mutableStateOf(false) }

    Column(
        modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(11f),
                letterSpacing = dsp(0.35f),
                color = pal.textMuted,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Canvas(
            Modifier
                .size(knobSize)
                .testTag(tag)
                .semantics {
                    contentDescription = label
                    stateDescription = display
                }
                .pointerInput(range.start, range.endInclusive, defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            val clamped = defaultValue.coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                            if (clamped != currentValue) currentOnChange(clamped)
                        },
                    )
                }
                .pointerInput(range.start, range.endInclusive) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isDragging.value = true
                        try {
                            var acc = (currentValue.toFloat() - range.start) / span
                            var prevPos = down.position
                            val pxPerFullTurn = 110f
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                val dx = c.position.x - prevPos.x
                                val dy = c.position.y - prevPos.y
                                prevPos = c.position
                                val deltaNorm = (dx - dy) / pxPerFullTurn
                                if (abs(deltaNorm) > 0.0001f) {
                                    acc = (acc + deltaNorm).coerceIn(0f, 1f)
                                    val next = (range.start + acc * span).roundToInt()
                                        .coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                                    if (next != currentValue) currentOnChange(next)
                                }
                                c.consume()
                            }
                        } finally {
                            isDragging.value = false
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val rOuter = minOf(w, h) * 0.46f

            // Touch halo while active
            if (isDragging.value) {
                drawCircle(accent.copy(alpha = 0.14f), radius = rOuter + 2.5f, center = Offset(cx, cy))
            }

            // v5.26: 60 fps live modulation delta arc (read strictly inside DrawScope = 0 recompositions)
            val rtMod = modDeltaProvider?.invoke() ?: 0f
            if (abs(rtMod) > 0.01f) {
                val anchorDeg = 135f + norm * 270f
                val targetDeg = (anchorDeg + rtMod.coerceIn(-1f, 1f) * 180f).coerceIn(135f, 405f)
                val sweep = targetDeg - anchorDeg
                if (abs(sweep) > 0.8f) {
                    val mPad = rOuter * 0.01f
                    val mCol = Color(0xFF3EE8C8)
                    drawArc(
                        color = mCol.copy(alpha = 0.30f),
                        startAngle = anchorDeg,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(cx - rOuter - mPad, cy - rOuter - mPad),
                        size = Size((rOuter + mPad) * 2f, (rOuter + mPad) * 2f),
                        style = Stroke(4.5f, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = mCol,
                        startAngle = anchorDeg,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(cx - rOuter - mPad, cy - rOuter - mPad),
                        size = Size((rOuter + mPad) * 2f, (rOuter + mPad) * 2f),
                        style = Stroke(2.2f, cap = StrokeCap.Round),
                    )
                }
            }

            // 25 discrete LED ring segments across 270 degrees (135°..405°)
            val ledCount = 25
            val ringInner = rOuter * 0.84f
            val ringOuter = rOuter * 0.99f
            val centerIdx = 12
            val activeIdx = (norm * (ledCount - 1)).roundToInt().coerceIn(0, ledCount - 1)
            for (i in 0 until ledCount) {
                val deg = 135f + (i.toFloat() / (ledCount - 1)) * 270f
                val rad = (deg * PI / 180.0).toFloat()
                val lit = if (bipolar) {
                    (i in minOf(centerIdx, activeIdx)..maxOf(centerIdx, activeIdx))
                } else {
                    i <= activeIdx
                }
                val isCenter = bipolar && i == centerIdx
                val col = when {
                    lit -> accent
                    isCenter -> pal.tickColor.copy(alpha = 0.45f)
                    else -> pal.knobRim
                }
                val p0 = Offset(cx + cos(rad) * ringInner, cy + sin(rad) * ringInner)
                val p1 = Offset(cx + cos(rad) * ringOuter, cy + sin(rad) * ringOuter)
                if (lit) {
                    drawLine(accent.copy(alpha = 0.28f), p0, p1, strokeWidth = 4.2f, cap = StrokeCap.Round)
                }
                drawLine(col, p0, p1, strokeWidth = 2.0f, cap = StrokeCap.Round)
            }

            // Recessed shadow ring under physical aluminum cap
            val capR = rOuter * 0.72f
            drawCircle(Color.Black.copy(alpha = 0.60f), radius = capR + 2.2f, center = Offset(cx, cy + 1.5f))

            // Machined metal body with subtle top-lit radial gradient
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(pal.knobTop, pal.knobMid, pal.knobBot),
                    center = Offset(cx - capR * 0.22f, cy - capR * 0.25f),
                    radius = capR * 1.4f,
                ),
                radius = capR,
                center = Offset(cx, cy),
            )
            // Specular metallic bezel rim
            drawCircle(
                color = if (isDragging.value) accent.copy(alpha = 0.65f) else pal.border,
                radius = capR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.1f),
            )
            // Subtle inner bevel ring
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = capR * 0.80f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.8f),
            )

            // Crisp pointer line + glowing tip pip
            val angleRad = ((135f + norm * 270f) * PI / 180.0).toFloat()
            val pInner = Offset(cx + cos(angleRad) * (capR * 0.30f), cy + sin(angleRad) * (capR * 0.30f))
            val pOuter = Offset(cx + cos(angleRad) * (capR * 0.88f), cy + sin(angleRad) * (capR * 0.88f))
            drawLine(accent, start = pInner, end = pOuter, strokeWidth = 2.4f, cap = StrokeCap.Round)
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(DECK_OLED)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                display,
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(11f),
                    color = accent,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Console-grade vertical fader with deep recessed trough, scale ticks,
 * brushed metallic double-bevel cap, and 12-segment LED ladder meter.
 */
@Composable
internal fun DeckVerticalFader(
    label: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color = DECK_CYAN,
    tag: String,
    defaultValue: Int = ((range.start + range.endInclusive) * 0.5f).roundToInt(),
    height: Dp = 112.dp,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit,
) {
    val span = (range.endInclusive - range.start).coerceAtLeast(1f)
    val norm = ((value.toFloat() - range.start) / span).coerceIn(0f, 1f)
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)

    val pal = LocalDeckTheme.current

    Column(
        modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(11f),
                letterSpacing = dsp(0.35f),
                color = pal.textMuted,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Canvas(
            Modifier
                .width(46.dp)
                .height(height)
                .testTag(tag)
                .semantics {
                    contentDescription = label
                    stateDescription = display
                }
                .pointerInput(range.start, range.endInclusive, defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            val clamped = defaultValue.coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                            if (clamped != currentValue) currentOnChange(clamped)
                        },
                    )
                }
                .pointerInput(range.start, range.endInclusive) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        fun applyY(y: Float) {
                            val pad = 10f
                            val usable = (size.height.toFloat() - 2f * pad).coerceAtLeast(1f)
                            val n = (1f - ((y - pad) / usable)).coerceIn(0f, 1f)
                            val next = (range.start + n * span).roundToInt()
                                .coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                            if (next != currentValue) currentOnChange(next)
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
            val padY = 10f
            val trackH = (h - 2f * padY).coerceAtLeast(1f)
            val trackX = w * 0.38f

            // Calibrated dB-style scale ticks
            for (t in 0..8) {
                val ty = padY + trackH * (t / 8f)
                val tickLen = if (t % 2 == 0) 6.5f else 3.5f
                drawLine(
                    color = pal.tickColor.copy(alpha = if (t % 4 == 0) 0.45f else 0.22f),
                    start = Offset(trackX - 9f - tickLen, ty),
                    end = Offset(trackX - 7f, ty),
                    strokeWidth = 1f,
                )
            }

            // Recessed track slot
            drawRoundRect(
                color = pal.oled,
                topLeft = Offset(trackX - 3.5f, padY),
                size = Size(7f, trackH),
                cornerRadius = CornerRadius(3.5f, 3.5f),
            )
            // Illuminated active groove
            val thumbY = padY + (1f - norm) * trackH
            drawRoundRect(
                color = accent.copy(alpha = 0.65f),
                topLeft = Offset(trackX - 2f, thumbY),
                size = Size(4f, (padY + trackH - thumbY).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(2f, 2f),
            )

            // 12-segment precision LED meter bar beside slot
            val ledX = w * 0.74f
            val ledW = 7f
            val segGap = 2.0f
            val segsTotal = 12
            val segH = ((trackH - (segsTotal - 1) * segGap) / segsTotal).coerceAtLeast(1.5f)
            val litSegs = (norm * segsTotal).roundToInt().coerceIn(0, segsTotal)
            for (s in 0 until segsTotal) {
                val segFromBottom = (segsTotal - 1) - s
                val sy = padY + s * (segH + segGap)
                val lit = segFromBottom < litSegs
                val ledCol = when {
                    s == 0 -> DECK_ACCENT_SEQ
                    s <= 2 -> DECK_ACCENT_ENV
                    else -> accent
                }
                drawRoundRect(
                    color = if (lit) ledCol else pal.oledOffSeg,
                    topLeft = Offset(ledX, sy),
                    size = Size(ledW, segH),
                    cornerRadius = CornerRadius(1.2f, 1.2f),
                )
            }

            // Sculpted brushed-aluminum double-bevel fader cap
            val capW = 22f
            val capH = 14f
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.55f),
                topLeft = Offset(trackX - capW * 0.5f, thumbY - capH * 0.5f + 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3f, 3f),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(pal.sliderCapTop, pal.sliderCapMid, pal.sliderCapBot),
                    startY = thumbY - capH * 0.5f,
                    endY = thumbY + capH * 0.5f,
                ),
                topLeft = Offset(trackX - capW * 0.5f, thumbY - capH * 0.5f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3f, 3f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                topLeft = Offset(trackX - capW * 0.5f, thumbY - capH * 0.5f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(width = 0.8f),
            )
            drawLine(
                color = accent,
                start = Offset(trackX - capW * 0.36f, thumbY),
                end = Offset(trackX + capW * 0.36f, thumbY),
                strokeWidth = 2.0f,
                cap = StrokeCap.Round,
            )
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(DECK_OLED)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                display,
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(10.5f),
                    color = accent,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Active-gated animated phase driver (0f..1f) that runs ONLY when [isActiveTab] is true,
 * ensuring zero hidden background CPU/GPU animation drain on inactive tabs.
 */
@Composable
internal fun rememberActiveDeckPhase(
    isActiveTab: Boolean,
    durationMs: Int = 2800,
): State<Float> {
    if (!isActiveTab) {
        return remember { mutableStateOf(0f) }
    }
    val transition = rememberInfiniteTransition(label = "deck_active_phase_$durationMs")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs.coerceAtLeast(250), easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )
}

/**
 * Animated signal-flow bus arrow between rack modules. Pulse animation is strictly gated by [isActive].
 */
@Composable
internal fun DeckSignalArrow(
    isActive: Boolean,
    accent: Color = DECK_CYAN,
    label: String? = null,
    vertical: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val pulseState = rememberActiveDeckPhase(isActiveTab = isActive, durationMs = 1500)
    if (vertical) {
        Column(
            modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!label.isNullOrBlank()) {
                BasicText(
                    label,
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(8.5f),
                        letterSpacing = dsp(0.6f),
                        color = accent.copy(alpha = 0.85f),
                    ),
                    maxLines = 1,
                )
            }
            Canvas(Modifier.width(24.dp).height(18.dp)) {
                val p = pulseState.value
                val cx = size.width * 0.5f
                val y0 = 1f
                val y1 = size.height - 2f
                drawLine(accent.copy(alpha = 0.35f), Offset(cx, y0), Offset(cx, y1 - 3f), strokeWidth = 2.2f)
                if (isActive) {
                    val dotY = y0 + (y1 - 4f - y0) * p
                    drawCircle(accent.copy(alpha = 0.35f), radius = 4.2f, center = Offset(cx, dotY))
                    drawCircle(accent, radius = 2.2f, center = Offset(cx, dotY))
                }
                val head = Path().apply {
                    moveTo(cx - 4.5f, y1 - 5.5f)
                    lineTo(cx, y1)
                    lineTo(cx + 4.5f, y1 - 5.5f)
                }
                drawPath(head, accent, style = Stroke(width = 2.0f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    } else {
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!label.isNullOrBlank()) {
                BasicText(
                    label,
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(8.5f),
                        letterSpacing = dsp(0.5f),
                        color = accent.copy(alpha = 0.85f),
                    ),
                    maxLines = 1,
                )
            }
            Canvas(Modifier.width(34.dp).height(14.dp)) {
                val p = pulseState.value
                val cy = size.height * 0.5f
                val x0 = 1f
                val x1 = size.width - 2f
                drawLine(accent.copy(alpha = 0.35f), Offset(x0, cy), Offset(x1 - 3f, cy), strokeWidth = 2.0f)
                if (isActive) {
                    val dotX = x0 + (x1 - 4f - x0) * p
                    drawCircle(accent.copy(alpha = 0.35f), radius = 3.8f, center = Offset(dotX, cy))
                    drawCircle(accent, radius = 2.0f, center = Offset(dotX, cy))
                }
                val head = Path().apply {
                    moveTo(x1 - 5f, cy - 4f)
                    lineTo(x1, cy)
                    lineTo(x1 - 5f, cy + 4f)
                }
                drawPath(head, accent, style = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/**
 * Invariant SBC / DIY 1:1 Core Hardware Navigation rack (`MASTER`, `SELECT`, `PRESETS`, `ALGO` + `PAGE-/+`, `PRST-/+`)
 * pinned to Upper-Left Wing across every Studio Deck tab for hardware muscle memory.
 */
@Composable
internal fun DeckFixedCoreNavBay(
    feed: PanelFeed,
    ui: FaceplateUi,
    engName: String,
    presetLabel: String,
    modifier: Modifier = Modifier,
) {
    var algoVal by remember { mutableStateOf(64) }
    var selectVal by remember { mutableStateOf(64) }
    var presetVal by remember { mutableStateOf(64) }
    val master127 = ((feed.knobs.master.coerceIn(0, 1023) / 1023f) * 127f).roundToInt().coerceIn(0, 127)
    val masterPct = ((feed.knobs.master.coerceIn(0, 1023) * 100f) / 1023f).roundToInt().coerceIn(0, 100)

    DeckRackModule(
        title = "FIXED CORE NAV (SBC / DIY 1:1)",
        accent = DECK_ACCENT_OSC,
        ledOn = true,
        modifier = modifier.testTag("deck-core-nav"),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DeckHardwareKnob(
                label = "MASTER",
                value = master127,
                range = 0f..127f,
                display = "$masterPct%",
                accent = DECK_ACCENT_OSC,
                tag = "deck-core-master",
                defaultValue = 88,
                knobSize = 31.dp,
                modifier = Modifier.weight(1f),
            ) { next ->
                val raw = ((next / 127f) * 1023f).roundToInt().coerceIn(0, 1023)
                feed.master(raw)
                feed.requestTelemRefresh()
            }
            DeckHardwareKnob(
                label = "SELECT",
                value = selectVal,
                range = 0f..127f,
                display = ui.activePart.let { "T${it + 1}" },
                accent = DECK_ACCENT_OSC,
                tag = "deck-core-select",
                defaultValue = 64,
                knobSize = 31.dp,
                modifier = Modifier.weight(1f),
            ) { next ->
                val d = (next - selectVal).coerceIn(-6, 6)
                selectVal = next
                if (d != 0) feed.turn(PanelKnob.SELECT, d)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DeckHardwareKnob(
                label = "PRESETS",
                value = presetVal,
                range = 0f..127f,
                display = presetLabel.take(6).ifBlank { "INIT" },
                accent = DECK_ACCENT_OSC,
                tag = "deck-core-presets",
                defaultValue = 64,
                knobSize = 31.dp,
                modifier = Modifier.weight(1f),
            ) { next ->
                val d = (next - presetVal).coerceIn(-6, 6)
                presetVal = next
                if (d != 0) feed.turn(PanelKnob.PRESETS, d)
            }
            DeckHardwareKnob(
                label = "ALGO",
                value = algoVal,
                range = 0f..127f,
                display = engName.take(6),
                accent = DECK_ACCENT_OSC,
                tag = "deck-core-algo",
                defaultValue = 64,
                knobSize = 31.dp,
                modifier = Modifier.weight(1f),
            ) { next ->
                val d = (next - algoVal).coerceIn(-6, 6)
                algoVal = next
                if (d != 0) feed.turn(PanelKnob.ALGORITHM, d)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DeckMiniBtn("PG-", "deck-core-page-prev", accent = DECK_ACCENT_OSC, modifier = Modifier.weight(1f)) {
                feed.turn(PanelKnob.SELECT, -1)
            }
            DeckMiniBtn("PG+", "deck-core-page-next", accent = DECK_ACCENT_OSC, modifier = Modifier.weight(1f)) {
                feed.turn(PanelKnob.SELECT, 1)
            }
            DeckMiniBtn("PR-", "deck-core-prst-prev", accent = DECK_ACCENT_OSC, modifier = Modifier.weight(1f)) {
                ui.resetModWheel(feed)
                feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(-1))
                feed.requestTelemRefresh(immediate = true)
            }
            DeckMiniBtn("PR+", "deck-core-prst-next", accent = DECK_ACCENT_OSC, modifier = Modifier.weight(1f)) {
                ui.resetModWheel(feed)
                feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(1))
                feed.requestTelemRefresh(immediate = true)
            }
        }
    }
}

/**
 * Full-width 8-encoder context / PARAM 8 / MACROS strip (`E1..E8`) sitting directly below the 3-Zone Upper Bay.
 */
internal data class DeckContextKnobSpec(
    val label: String,
    val value: Int,
    val range: ClosedFloatingPointRange<Float> = 0f..127f,
    val display: String = "$value",
    val defaultValue: Int = 64,
    val onChange: (Int) -> Unit,
)

@Composable
internal fun DeckContextEncoderStrip(
    title: String,
    accent: Color,
    mode: Int,
    onSelectMode: (Int) -> Unit,
    contextKnobs: List<DeckContextKnobSpec>,
    ui: FaceplateUi,
    feed: PanelFeed,
    modifier: Modifier = Modifier,
) {
    val row1Knobs = PanelKnob.KN
    val macroVals = remember(ui.activePart) {
        androidx.compose.runtime.mutableStateListOf<Int>().apply { repeat(8) { add(64) } }
    }
    var paramSyncTick by remember { mutableStateOf(0) }

    DeckRackModule(
        title = title,
        accent = accent,
        ledOn = true,
        modifier = modifier,
        headerTrailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("CONTEXT", "PARAM 8", "MACROS").forEachIndexed { idx, lbl ->
                    DeckMiniBtn(
                        label = lbl,
                        tag = "deck-enc-mode-$idx",
                        active = mode == idx,
                        accent = accent,
                    ) { onSelectMode(idx) }
                }
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until 8) {
                when (mode) {
                    1 -> {
                        val slot = ui.slotTelem.getOrNull(i)
                        val lbl = slot?.label?.takeIf { it.isNotBlank() } ?: "KN${i + 1}"
                        val val7 = (slot?.normVal?.takeIf { it in 0..127 } ?: 64)
                        DeckHardwareKnob(
                            label = lbl.uppercase(),
                            value = val7,
                            range = 0f..127f,
                            display = "$val7",
                            accent = DECK_ACCENT_OSC,
                            tag = "deck-ctx-enc-$i",
                            defaultValue = 64,
                            knobSize = 40.dp,
                            modifier = Modifier.weight(1f),
                        ) { next ->
                            val d = (next - val7).coerceIn(-16, 16)
                            if (d != 0) {
                                if (i < 4) feed.turn(row1Knobs[i], d)
                                else feed.sysexToFirmware(WorkstationSysEx.knobRow2(i - 4, d))
                                ui.slotTelem[i] = SlotTelem(label = lbl, normVal = next)
                                paramSyncTick++
                            }
                        }
                    }
                    2 -> {
                        val macroNames = listOf("TIMB", "ENV", "FILT", "CHAR", "MOTN", "SPAC", "DRIV", "PTCH")
                        val mv = macroVals[i]
                        DeckHardwareKnob(
                            label = macroNames[i],
                            value = mv,
                            range = 0f..127f,
                            display = "${((mv - 64) * 100 / 63)}%",
                            accent = DECK_ACCENT_ENV,
                            tag = "deck-ctx-enc-$i",
                            defaultValue = 64,
                            bipolar = true,
                            knobSize = 40.dp,
                            modifier = Modifier.weight(1f),
                        ) { next ->
                            macroVals[i] = next
                            val ch = ui.activePart.coerceIn(0, 7)
                            feed.midiToFirmware(byteArrayOf((0xB0 or ch).toByte(), (56 + i).toByte(), next.coerceIn(0, 127).toByte()))
                        }
                    }
                    else -> {
                        val spec = contextKnobs.getOrNull(i)
                        if (spec != null) {
                            DeckHardwareKnob(
                                label = spec.label,
                                value = spec.value,
                                range = spec.range,
                                display = spec.display,
                                accent = accent,
                                tag = "deck-ctx-enc-$i",
                                defaultValue = spec.defaultValue,
                                bipolar = spec.range.start < 0f,
                                knobSize = 40.dp,
                                modifier = Modifier.weight(1f),
                                onChange = spec.onChange,
                            )
                        } else {
                            val slot = ui.slotTelem.getOrNull(i)
                            val lbl = slot?.label?.takeIf { it.isNotBlank() } ?: "E${i + 1}"
                            val val7 = (slot?.normVal?.takeIf { it in 0..127 } ?: 64)
                            DeckHardwareKnob(
                                label = lbl.uppercase(),
                                value = val7,
                                range = 0f..127f,
                                display = "$val7",
                                accent = accent,
                                tag = "deck-ctx-enc-$i",
                                defaultValue = 64,
                                knobSize = 40.dp,
                                modifier = Modifier.weight(1f),
                            ) { next ->
                                val d = (next - val7).coerceIn(-16, 16)
                                if (d != 0) {
                                    if (i < 4) feed.turn(row1Knobs[i], d)
                                    else feed.sysexToFirmware(WorkstationSysEx.knobRow2(i - 4, d))
                                    ui.slotTelem[i] = SlotTelem(label = lbl, normVal = next)
                                    paramSyncTick++
                                }
                            }
                        }
                    }
                }
            }
        }
        if (paramSyncTick < 0) Unit
    }
}
