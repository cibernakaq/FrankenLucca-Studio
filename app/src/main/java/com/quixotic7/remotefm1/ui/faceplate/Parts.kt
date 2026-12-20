// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Sources/RFMKit/Faceplate/Parts.swift
// The faceplate's parts (design/README.md section 5, canvas/Screen, Knob, Buttons, Keys): the display, a knob, the
// 6 x 2 button grid, the OCT well, and the shared drawing (a cap's face with its lit edge and hard drop, a recessed
// well, an LED's glow). Each reads only the part of the PanelFeed it shows (its counters are read while drawing, so
// an LED changing redraws that part alone). Touches go to the feed (the core).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.quixotic7.remotefm1.midi.MidiTarget
import com.quixotic7.remotefm1.midi.TouchMode
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------- shared drawing

/** a size in dp as a text size (fixed: the faceplate's legends don't follow the font scale, as on iOS) */
@Composable
fun dsp(v: Float): TextUnit = with(LocalDensity.current) { v.dp.toSp() }

/** a frame at a rect of the parent's coordinate space (the faceplate's absolute layout) */
fun Modifier.place(r: PRect): Modifier = this
    .offset { IntOffset((r.x * density).roundToInt(), (r.y * density).roundToInt()) }
    .size(max(0f, r.w).dp, max(0f, r.h).dp)

/** centred on (cx, cy) with size (w, h), in dp */
fun Modifier.centredAt(cx: Float, cy: Float, w: Float, h: Float): Modifier = place(PRect(cx - w / 2, cy - h / 2, w, h))

private val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

/** a rounded rect with a soft glow round it (an LED) */
fun DrawScope.glowRoundRect(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float, blur: Float) {
    drawIntoCanvas { c ->
        glowPaint.color = color.toArgb()
        glowPaint.setShadowLayer(blur, 0f, 0f, color.toArgb())
        c.nativeCanvas.drawRoundRect(x, y, x + w, y + h, r, r, glowPaint)
        glowPaint.clearShadowLayer()
    }
}

/** a key or button face: `key` with a 2 dp `hi` top edge (the design's inset highlight), `lo` [drop] under it */
fun DrawScope.capFace(face: Color, hi: Color, lo: Color, radius: Float, drop: Float, dy: Float = 0f,
                      x: Float = 0f, w: Float = size.width, h: Float = size.height, y: Float = 0f) {
    val cr = CornerRadius(radius)
    drawRoundRect(lo, Offset(x, y + dy + drop), Size(w, h), cr)
    val p = Path().apply { addRoundRect(RoundRect(x, y + dy, x + w, y + dy + h, cr)) }
    clipPath(p) {
        drawRect(hi, Offset(x, y + dy), Size(w, h))
        drawRoundRect(face, Offset(x, y + dy + 2.dp.toPx()), Size(w, h), cr)
    }
}

/** a recessed well (keybed, button well, OCT well): `bed` with a dark inset top edge */
fun DrawScope.well(bed: Color, radius: Float, inset: Float = 2.dp.toPx(), darkness: Float = 0.18f,
                   w: Float = size.width, h: Float = size.height) {
    val cr = CornerRadius(radius)
    val p = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, cr)) }
    clipPath(p) {
        drawRect(bed, size = Size(w, h))
        drawRect(Color.Black.copy(alpha = darkness), size = Size(w, h))
        drawRoundRect(bed, Offset(0f, inset), Size(w, h), cr)
    }
}

private fun rnd(v: Float) = Math.round(v).toFloat()

// ---------------------------------------------------------------- 5.1 Display

/** geometric layout helpers for classic (240x240) and rectangular (fb1) displays */
object DisplayGeometry {
    data class BoxLayout(val lcd: PRect, val bezelRadius: Float, val lcdRadius: Float)

    private fun rndPx(v: Float) = Math.round(v).toFloat()

    /** fits [srcW]:[srcH] proportionally centred inside [availW] x [availH] */
    fun fitAspect(availW: Float, availH: Float, srcW: Int, srcH: Int): PRect {
        val sw = max(1, srcW).toFloat()
        val sh = max(1, srcH).toFloat()
        val s = min(max(0f, availW) / sw, max(0f, availH) / sh)
        val w = sw * s
        val h = sh * s
        return PRect((availW - w) / 2f, (availH - h) / 2f, w, h)
    }

    /** bezel geometry for [boxW] x [boxH] dp containing [srcW] x [srcH] px, integer-snapped when >= 92% fills inner box */
    fun layout(
        boxW: Float,
        boxH: Float,
        srcW: Int,
        srcH: Int,
        density: Float,
        edgeToEdge: Boolean = false,
    ): BoxLayout {
        val ref = min(boxW, boxH)
        val pad = if (edgeToEdge) 1.5f else max(6f, rndPx(ref * 0.045f))
        val br = if (edgeToEdge) 8f else max(10f, rndPx(ref * 0.09f))
        val lr = if (edgeToEdge) 6f else max(4f, rndPx(ref * 0.035f))
        val innerW = max(1f, boxW - 2 * pad)
        val innerH = max(1f, boxH - 2 * pad)
        val dw = max(1, srcW)
        val dh = max(1, srcH)
        val fitted = fitAspect(innerW, innerH, dw, dh)
        val k = floor(min(innerW * density / dw, innerH * density / dh))
        val useSnap = !edgeToEdge && k >= 1f && k * dw / density >= fitted.w * 0.92f && k * dh / density >= fitted.h * 0.92f
        val lw = if (useSnap) k * dw / density else fitted.w
        val lh = if (useSnap) k * dh / density else fitted.h
        val rScale = min(lw / innerW, lh / innerH)
        return BoxLayout(PRect((boxW - lw) / 2f, (boxH - lh) / 2f, lw, lh), br, lr * rScale)
    }

    /** maps a pointer coordinate in compositor pixels inside a [boxW]x[boxH] dp DisplayView to core framebuffer [srcW]x[srcH] */
    fun mapToLcd(
        xPx: Float,
        yPx: Float,
        boxW: Float,
        boxH: Float,
        srcW: Int,
        srcH: Int,
        density: Float,
        edgeToEdge: Boolean = false,
    ): IntOffset {
        val dw = max(1, srcW)
        val dh = max(1, srcH)
        val d = max(0.5f, density)
        val geo = layout(boxW, boxH, dw, dh, d, edgeToEdge = edgeToEdge)
        val ox = geo.lcd.x * d
        val oy = geo.lcd.y * d
        val lw = max(1f, geo.lcd.w * d)
        val lh = max(1f, geo.lcd.h * d)
        val lx = (((xPx - ox) / lw).coerceIn(0f, 0.9999f) * dw).toInt().coerceIn(0, dw - 1)
        val ly = (((yPx - oy) / lh).coerceIn(0f, 0.9999f) * dh).toInt().coerceIn(0, dh - 1)
        return IntOffset(lx, ly)
    }
}

/** the bezel and the core's framebuffer (240 x 240 classic or fb1 rectangular), nearest-neighbour, snapped to whole
 *  device pixels when that keeps at least 92 % of the fitted room */
@Composable
fun DisplayView(
    feed: PanelFeed,
    theme: Theme,
    size: Float,
    modifier: Modifier = Modifier,
    height: Float = size,
    tone: DisplayTone = DisplayTone.DEFAULT,
    edgeToEdge: Boolean = false,
) {
    val density = LocalDensity.current.density
    val colorFilter = remember(tone) { tone.colorFilter() }
    Canvas(modifier.size(size.dp, height.dp).semantics { contentDescription = "FM-1 display" }) {
        val pxW = this.size.width
        val pxH = this.size.height
        val u = pxW / max(1f, size)                           // px per dp
        val dw = max(1, feed.displayWidth)
        val dh = max(1, feed.displayHeight)
        val layoutW = if (feed.frames == 0 && dw == 240 && dh == 240) 800 else dw
        val layoutH = if (feed.frames == 0 && dw == 240 && dh == 240) 600 else dh
        val geo = DisplayGeometry.layout(size, height, layoutW, layoutH, density, edgeToEdge = edgeToEdge)
        drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(0f, 4 * u), Size(pxW, pxH),
                      CornerRadius(geo.bezelRadius * u))
        drawRoundRect(theme.bezel.color, Offset.Zero, Size(pxW, pxH), CornerRadius(geo.bezelRadius * u))
        val ox = geo.lcd.x * u
        val oy = geo.lcd.y * u
        val lw = geo.lcd.w * u
        val lh = geo.lcd.h * u
        val clip = Path().apply { addRoundRect(RoundRect(ox, oy, ox + lw, oy + lh, CornerRadius(geo.lcdRadius * u))) }
        feed.frames                                             // (redrawn on each frame)
        clipPath(clip) {
            drawRect(Color.Black, Offset(ox, oy), Size(lw, lh))
            drawImage(feed.image, srcOffset = IntOffset.Zero,
                      srcSize = androidx.compose.ui.unit.IntSize(dw, dh),
                      dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                      dstSize = androidx.compose.ui.unit.IntSize(lw.roundToInt(), lh.roundToInt()),
                      filterQuality = FilterQuality.None,
                      colorFilter = colorFilter)
        }
    }
}

// ---------------------------------------------------------------- 5.2 Knob

object KnobSpec {
    const val DEGREES_PER_DETENT = 18f          // (20 detents a turn)
    const val POINTS_PER_DETENT = 9f
    const val DIRECT_POINTS_PER_DETENT = 4.5f
    const val MASTER_SWEEP_POINTS = 220f
    const val DIRECT_MASTER_SWEEP_POINTS = 110f
    const val CC_SWEEP_POINTS = 160f
    const val DIRECT_CC_SWEEP_POINTS = 80f
    const val STEP_LOCK_THRESHOLD_POINTS = 22f
    const val STEP_LOCK_ANGULAR_DEG = 24f

    fun angle(k: PanelKnob, f: KnobFeed): Float =
        if (k == PanelKnob.MASTER) -135f + f.master / 1023f * 270f else f.turns[k.ordinal] * DEGREES_PER_DETENT

    /** pointer angle in degrees (-135..+135) for a 0..127 MIDI CC value */
    fun ccAngle(value: Int): Float = -135f + (value.coerceIn(0, 127) / 127f) * 270f

    /** the detents a vertical drag of [dy] dp has turned (up = clockwise), toward zero */
    fun detents(dy: Float): Int = (-dy / POINTS_PER_DETENT).toInt()

    /** detents for [dy] dp scaled by [precision] and [touchMode] */
    fun detents(dy: Float, precision: KnobPrecision, touchMode: TouchMode = TouchMode.RELATIVE): Int {
        val pts = if (touchMode == TouchMode.DIRECT) DIRECT_POINTS_PER_DETENT else POINTS_PER_DETENT
        return (-dy * precision.scale / pts).toInt()
    }

    /** MASTER after a drag of [dy] from [start] */
    fun master(start: Int, dy: Float): Int = start + (-dy / MASTER_SWEEP_POINTS * 1023).toInt()

    /** MASTER after a drag of [dy] from [start], scaled by [precision] and [touchMode], clamped to 0..1023 */
    fun master(start: Int, dy: Float, precision: KnobPrecision, touchMode: TouchMode = TouchMode.RELATIVE): Int =
        scaledSweep(start, dy, 1023, MASTER_SWEEP_POINTS, DIRECT_MASTER_SWEEP_POINTS, precision, touchMode)

    /** 0..127 MIDI CC value after a drag of [dy] from [start], scaled by [precision] and [touchMode] */
    fun ccValue(start: Int, dy: Float, precision: KnobPrecision = KnobPrecision.NORMAL, touchMode: TouchMode = TouchMode.RELATIVE): Int =
        scaledSweep(start, dy, 127, CC_SWEEP_POINTS, DIRECT_CC_SWEEP_POINTS, precision, touchMode)

    private fun scaledSweep(start: Int, dy: Float, maxVal: Int, relPts: Float, dirPts: Float,
                            precision: KnobPrecision, touchMode: TouchMode): Int {
        val sweep = if (touchMode == TouchMode.DIRECT) dirPts else relPts
        return (start + (-dy * precision.scale / sweep * maxVal.toFloat()).toInt()).coerceIn(0, maxVal)
    }

    /** angle in degrees around the knob center (0 = 12 o'clock, +90 = 3 o'clock, -90 = 9 o'clock) */
    fun pointerAngleDeg(dxFromCenter: Float, dyFromCenter: Float): Float =
        Math.toDegrees(atan2(dxFromCenter.toDouble(), (-dyFromCenter).toDouble())).toFloat()

    /** shortest signed angular step in (-180..180] degrees */
    fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var d = (toDeg - fromDeg) % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /** Direct-mode absolute MASTER value (0..1023) from touch coordinates relative to knob center */
    fun directAngleMaster(dxFromCenter: Float, dyFromCenter: Float): Int =
        directAngleScaled(dxFromCenter, dyFromCenter, 1023)

    /** Direct-mode absolute 0..127 MIDI CC value from touch coordinates relative to knob center */
    fun directAngleCc(dxFromCenter: Float, dyFromCenter: Float): Int =
        directAngleScaled(dxFromCenter, dyFromCenter, 127)

    private fun directAngleScaled(dxFromCenter: Float, dyFromCenter: Float, maxVal: Int): Int {
        val deg = pointerAngleDeg(dxFromCenter, dyFromCenter).coerceIn(-135f, 135f)
        return ((deg + 135f) / 270f * maxVal.toFloat()).roundToInt().coerceIn(0, maxVal)
    }

    /** Direct-mode precision MASTER value from cumulative angular delta around the knob */
    fun masterFromAngleDelta(start: Int, accumDeg: Float, precision: KnobPrecision): Int =
        (start + (accumDeg * precision.scale / 270f * 1023f).roundToInt()).coerceIn(0, 1023)

    /** Direct-mode precision 0..127 CC value from cumulative angular delta around the knob */
    fun ccFromAngleDelta(start: Int, accumDeg: Float, precision: KnobPrecision): Int =
        (start + (accumDeg * precision.scale / 270f * 127f).roundToInt()).coerceIn(0, 127)

    /** detents from cumulative angular drag around the knob center */
    fun angularDetents(accumDeg: Float, precision: KnobPrecision = KnobPrecision.NORMAL): Int =
        (accumDeg * precision.scale / DEGREES_PER_DETENT).toInt()

    /**
     * Step-locked (`STEP-1`) vertical drag detent for `PRESETS` and `SELECT`: moving at least [thresholdDp]
     * fires strictly 1 detent (`-1` or `+1`) and will never cascade multiple presets on a flick.
     */
    fun stepLockDetent(
        dy: Float,
        alreadyStepped: Boolean,
        thresholdDp: Float = STEP_LOCK_THRESHOLD_POINTS,
    ): Int {
        if (alreadyStepped) return 0
        return when {
            dy <= -thresholdDp -> 1
            dy >= thresholdDp -> -1
            else -> 0
        }
    }

    /** Step-locked (`STEP-1`) angular drag detent for Direct mode: fires at most ±1 detent per gesture. */
    fun stepLockAngularDetent(
        accumDeg: Float,
        alreadyStepped: Boolean,
        thresholdDeg: Float = STEP_LOCK_ANGULAR_DEG,
    ): Int {
        if (alreadyStepped) return 0
        return when {
            accumDeg >= thresholdDeg -> 1
            accumDeg <= -thresholdDeg -> -1
            else -> 0
        }
    }
}

/** Shared bold hardware knob label with optional illuminated LED pill backdrop + perimeter glow. */
@Composable
fun KnobLabelBadge(
    label: String,
    widthDp: Float,
    labelHeightDp: Float,
    theme: Theme,
    illuminated: Boolean = false,
    glowColor: Color = theme.led.color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val minFont = max(9.5f, labelHeightDp * 0.85f)
    val pillH = labelHeightDp + 3f
    val textColor = if (illuminated) lerp(theme.keyText.color, glowColor, 0.35f) else theme.label.color
    Box(
        modifier
            .width(widthDp.dp)
            .height(pillH.dp)
            .then(
                if (illuminated) {
                    Modifier.drawBehind {
                        val cr = 5f * density
                        glowRoundRect(
                            color = glowColor.copy(alpha = 0.44f),
                            x = 0f,
                            y = 0f,
                            w = this.size.width,
                            h = this.size.height,
                            r = cr,
                            blur = 5f * density,
                        )
                        drawRoundRect(
                            color = lerp(theme.bed.color, Color.Black, 0.35f),
                            topLeft = Offset.Zero,
                            size = this.size,
                            cornerRadius = CornerRadius(cr, cr),
                        )
                        drawRoundRect(
                            color = glowColor.copy(alpha = 0.80f),
                            topLeft = Offset.Zero,
                            size = this.size,
                            cornerRadius = CornerRadius(cr, cr),
                            style = Stroke(width = 1f * density),
                        )
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            Modifier.padding(horizontal = if (illuminated) 4.dp else 1.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(labelHeightDp),
                letterSpacing = dsp(labelHeightDp * 0.04f),
                color = textColor,
                textAlign = TextAlign.Center,
                shadow = if (illuminated) Shadow(glowColor.copy(alpha = 0.55f), blurRadius = 3f * density) else null,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(minFont), maxFontSize = dsp(labelHeightDp)),
        )
    }
}

/** a knob: its label above, the body; vertical drag (or Direct angular drag) turns it, a sideways swipe goes to [onSwipe] */
@Composable
fun KnobView(knob: PanelKnob, size: Float, theme: Theme, feed: PanelFeed, modifier: Modifier = Modifier,
             labelWidth: Float? = null, onSwipe: ((Int) -> Unit)? = null,
             labelOverride: String? = null, syncedNormVal: Int? = null,
             modDelta: Int = 0, joinDir: Int = 0, joinActive: Boolean = false,
             stepLock: Boolean = false) {
    val lf = FaceplateLayout.knobLabelHeight(size)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    var dragging by remember(knob) { mutableStateOf(false) }
    var holdLocal by remember(knob) { mutableStateOf(false) }
    val stepLockActive by rememberUpdatedState(isKnobStepLocked(knob, stepLock, feed.effectivePrecision))
    LaunchedEffect(dragging) {
        if (dragging) {
            holdLocal = true
        } else if (holdLocal) {
            delay(180L)
            holdLocal = false
        }
    }
    LaunchedEffect(feed.telemSeq) {
        if (!dragging) holdLocal = false
    }
    val shownLabel = labelOverride?.takeIf { it.isNotBlank() } ?: knob.label.uppercase()
    val hasSyncedTelemetry = !labelOverride.isNullOrBlank() || (syncedNormVal != null && syncedNormVal in 0..127)
    val useSyncedRing = syncedNormVal != null && syncedNormVal in 0..127 && !dragging && !holdLocal
    Column(
        modifier
            .size((size + 28).dp, (lf + 6 + size + 6).dp)
            .testTag("knob-${knob.label}")
            .semantics { contentDescription = "$shownLabel knob" }
            .pointerInput(knob, feed, onSwipe != null) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (feed.learnActive) { feed.learn.pick(MidiTarget.knob(knob).id); return@awaitEachGesture }
                    val centerX = this.size.width / 2f
                    val centerY = (lf + 6f + size / 2f) * density
                    val initR = hypot((down.position.x - centerX) / density, (down.position.y - centerY) / density)
                    var activePrecision = feed.knobPrecision
                    var anchorPos = down.position
                    var startMaster = feed.knobs.master
                    var sentDetents = 0
                    var stepLockSent = false
                    var accumAngleDeg = 0f
                    var prevAngleDeg: Float? = null
                    var axis = 0 // 0=undecided, 1=vertical sweep, 2=sideways swipe, 3=direct angular
                    dragging = true
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val twoFinger = ev.changes.count { it.pressed } >= 2
                            val nextPrec = if (twoFinger) {
                                if (feed.knobPrecision == KnobPrecision.NORMAL) KnobPrecision.FINE else KnobPrecision.SUPER_FINE
                            } else {
                                feed.knobPrecision
                            }
                            if (nextPrec != activePrecision) {
                                activePrecision = nextPrec
                                anchorPos = c.position
                                startMaster = feed.knobs.master
                                sentDetents = 0
                                accumAngleDeg = 0f
                                prevAngleDeg = KnobSpec.pointerAngleDeg(
                                    (c.position.x - centerX) / density,
                                    (c.position.y - centerY) / density,
                                )
                            }
                            feed.activeModifierPrecision = if (twoFinger) nextPrec else null

                            val dx = (c.position.x - anchorPos.x) / density
                            val dy = (c.position.y - anchorPos.y) / density
                            val totalDx = (c.position.x - down.position.x) / density
                            val totalDy = (c.position.y - down.position.y) / density
                            if (!c.pressed) {
                                if (axis == 2 && abs(totalDx) > 40) onSwipe?.invoke(if (totalDx < 0) 1 else -1)
                                break
                            }
                            c.consume()
                            val mode = feed.touchMode
                            if (axis == 0) {
                                if (max(abs(totalDx), abs(totalDy)) <= 6) continue
                                val wantSwipe = onSwipe != null && when (mode) {
                                    TouchMode.RELATIVE -> abs(totalDx) > abs(totalDy) * 1.2f
                                    TouchMode.DIRECT -> initR < size * 0.25f && abs(totalDx) > abs(totalDy) * 1.4f
                                }
                                if (wantSwipe) {
                                    axis = 2
                                } else if (mode == TouchMode.DIRECT) {
                                    val curDxC = (c.position.x - centerX) / density
                                    val curDyC = (c.position.y - centerY) / density
                                    val curR = hypot(curDxC, curDyC)
                                    if (knob == PanelKnob.MASTER && curR >= size * 0.18f) {
                                        axis = 3
                                        prevAngleDeg = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                    } else if (knob != PanelKnob.MASTER && curR >= size * 0.28f && abs(totalDx) > abs(totalDy) * 0.9f) {
                                        axis = 3
                                        prevAngleDeg = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                    } else {
                                        axis = 1
                                    }
                                } else {
                                    axis = 1
                                }
                            }
                            if (axis == 2) continue

                            if (knob == PanelKnob.MASTER) {
                                if (axis == 3) {
                                    val curDxC = (c.position.x - centerX) / density
                                    val curDyC = (c.position.y - centerY) / density
                                    if (activePrecision == KnobPrecision.NORMAL || activePrecision == KnobPrecision.STEP_ONE) {
                                        feed.master(KnobSpec.directAngleMaster(curDxC, curDyC))
                                    } else {
                                        val curA = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                        val prevA = prevAngleDeg ?: curA
                                        accumAngleDeg += KnobSpec.shortestAngleDelta(prevA, curA)
                                        prevAngleDeg = curA
                                        feed.master(KnobSpec.masterFromAngleDelta(startMaster, accumAngleDeg, activePrecision))
                                    }
                                } else {
                                    feed.master(KnobSpec.master(startMaster, dy, activePrecision, mode))
                                }
                            } else if (stepLockActive) {
                                val lockedStep = if (axis == 3) {
                                    val curDxC = (c.position.x - centerX) / density
                                    val curDyC = (c.position.y - centerY) / density
                                    val curA = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                    val prevA = prevAngleDeg ?: curA
                                    accumAngleDeg += KnobSpec.shortestAngleDelta(prevA, curA)
                                    prevAngleDeg = curA
                                    KnobSpec.stepLockAngularDetent(accumAngleDeg, stepLockSent)
                                } else {
                                    KnobSpec.stepLockDetent(dy, stepLockSent)
                                }
                                if (lockedStep != 0) {
                                    feed.turn(knob, lockedStep)
                                    stepLockSent = true
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                            } else {
                                val target = if (axis == 3) {
                                    val curDxC = (c.position.x - centerX) / density
                                    val curDyC = (c.position.y - centerY) / density
                                    val curA = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                    val prevA = prevAngleDeg ?: curA
                                    accumAngleDeg += KnobSpec.shortestAngleDelta(prevA, curA)
                                    prevAngleDeg = curA
                                    KnobSpec.angularDetents(accumAngleDeg, activePrecision)
                                } else {
                                    KnobSpec.detents(dy, activePrecision, mode)
                                }
                                if (target != sentDetents) {
                                    feed.turn(knob, target - sentDetents)
                                    sentDetents = target
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                            }
                        }
                    } finally {
                        dragging = false
                        feed.activeModifierPrecision = null
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lw = max(size, min(size + 28, labelWidth ?: (size + 28)) - 2)
        KnobLabelBadge(
            label = shownLabel,
            widthDp = lw,
            labelHeightDp = lf,
            theme = theme,
            illuminated = hasSyncedTelemetry || dragging,
            glowColor = theme.led.color,
        )
        Spacer(Modifier.height(3.dp))
        Box(contentAlignment = Alignment.BottomCenter) {
            KnobBody(
                knob = knob,
                size = size,
                theme = theme,
                feed = feed,
                syncedNormVal = if (useSyncedRing) syncedNormVal else null,
                modDelta = modDelta,
                joinDir = joinDir,
                joinActive = joinActive,
            )
            val eff = feed.effectivePrecision
            val showStepLockBadge = isKnobStepLocked(knob, stepLock, eff)
            if (dragging && (eff != KnobPrecision.NORMAL || showStepLockBadge)) {
                Box(
                    Modifier
                        .offset(y = 3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Palette.sheetBackground.copy(alpha = 0.92f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("knob-precision-badge"),
                ) {
                    BasicText(
                        if (showStepLockBadge) KnobPrecision.STEP_ONE.badge else eff.badge,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(max(7f, rnd(size * 0.14f))),
                            letterSpacing = dsp(0.5f),
                            color = Palette.sheetAccent,
                        ),
                        maxLines = 1,
                    )
                }
            } else if (joinActive && joinDir != 0) {
                KnobJoinCatchBadge(joinDir = joinDir, knobSize = size)
            }
        }
    }
}

@Composable
fun KnobJoinCatchBadge(joinDir: Int, knobSize: Float, modifier: Modifier = Modifier) {
    val glyph = if (joinDir == 1) "▲" else "▼"
    val spoken = if (joinDir == 1) "Turn up to catch value" else "Turn down to catch value"
    val amber = Color(0xFFFFB020)
    Box(
        modifier
            .offset(y = 3.dp)
            .clip(RoundedCornerShape(50))
            .background(Palette.sheetBackground.copy(alpha = 0.92f))
            .border(1.dp, amber.copy(alpha = 0.80f), RoundedCornerShape(50))
            .padding(horizontal = 4.dp, vertical = 0.5.dp)
            .testTag("knob-join-badge")
            .semantics { contentDescription = spoken },
    ) {
        BasicText(
            glyph,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(max(7f, rnd(knobSize * 0.15f))),
                color = amber,
            ),
            maxLines = 1,
        )
    }
}

@Composable
fun KnobBody(
    knob: PanelKnob,
    size: Float,
    theme: Theme,
    feed: PanelFeed,
    syncedNormVal: Int? = null,
    modDelta: Int = 0,
    joinDir: Int = 0,
    joinActive: Boolean = false,
) {
    Box(Modifier.size(size.dp)) {
        KnobFace(knob, size, theme, feed, syncedNormVal, modDelta, joinDir, joinActive)
        LearnRing(MidiTarget.knob(knob).id, size, theme, feed.learn)
        if (knob == PanelKnob.MASTER) PotMark(size, theme, feed.pickup)
    }
}

/** Shared rotary knob cap + glowing LED ring arc + Vital-inspired modulation arc + JOIN catch marker renderer. */
fun DrawScope.drawRotaryKnobCap(
    sizeDp: Float,
    theme: Theme,
    pointerDeg: Float,
    arcStartDeg: Float? = null,
    arcSweepDeg: Float? = null,
    directRing: Boolean = false,
    modDelta: Int = 0,
    joinDir: Int = 0,
    joinActive: Boolean = false,
) {
    val px = this.size.width
    val u = px / 100f
    val ringPad = 4.5f * u
    val arcBox = Offset(ringPad, ringPad)
    val arcSize = Size(px - 2f * ringPad, px - 2f * ringPad)
    val trackStroke = Stroke(5.2f * u, cap = StrokeCap.Round)
    // Subtle outer LED track (-135..+135 in pointer space = 135..405 in Canvas degrees)
    drawArc(
        color = theme.ledOff.color.copy(alpha = 0.45f),
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = arcBox,
        size = arcSize,
        style = trackStroke,
    )
    if (arcStartDeg != null && arcSweepDeg != null && abs(arcSweepDeg) > 0.5f) {
        drawArc(
            color = theme.led.color.copy(alpha = 0.34f),
            startAngle = arcStartDeg,
            sweepAngle = arcSweepDeg,
            useCenter = false,
            topLeft = arcBox,
            size = arcSize,
            style = Stroke(9.0f * u, cap = StrokeCap.Round),
        )
        drawArc(
            color = theme.led.color,
            startAngle = arcStartDeg,
            sweepAngle = arcSweepDeg,
            useCenter = false,
            topLeft = arcBox,
            size = arcSize,
            style = trackStroke,
        )
    }
    // Live PARAM 8 modulation arc (Vital-inspired outer cyan/mint modulation ring)
    if (modDelta != 0) {
        val anchorDeg = if (arcStartDeg == 135f && arcSweepDeg != null) {
            (135f + arcSweepDeg).coerceIn(135f, 405f)
        } else {
            val wrapped = ((pointerDeg % 360f) + 360f) % 360f
            val canvasA = (wrapped + 270f) % 360f
            if (canvasA < 135f) canvasA + 360f else canvasA
        }.coerceIn(135f, 405f)
        val rawTarget = (anchorDeg + (modDelta.coerceIn(-64, 63) / 64f) * 180f).coerceIn(135f, 405f)
        var modSweep = rawTarget - anchorDeg
        if (abs(modSweep) < 3.5f) {
            modSweep = if (modDelta > 0) min(3.5f, 405f - anchorDeg) else -min(3.5f, anchorDeg - 135f)
        }
        if (abs(modSweep) > 0.4f) {
            val modPad = 1.6f * u
            val modBox = Offset(modPad, modPad)
            val modSize = Size(px - 2f * modPad, px - 2f * modPad)
            val modCyan = Color(0xFF3EE8C8)
            drawArc(
                color = modCyan.copy(alpha = 0.28f),
                startAngle = anchorDeg,
                sweepAngle = modSweep,
                useCenter = false,
                topLeft = modBox,
                size = modSize,
                style = Stroke(5.2f * u, cap = StrokeCap.Round),
            )
            drawArc(
                color = modCyan,
                startAngle = anchorDeg,
                sweepAngle = modSweep,
                useCenter = false,
                topLeft = modBox,
                size = modSize,
                style = Stroke(2.4f * u, cap = StrokeCap.Round),
            )
        }
    }
    // JOIN takeover directional catch arc & arrowhead (amber ▲ / ▼)
    if (joinActive && joinDir != 0) {
        val amber = Color(0xFFFFB020)
        val joinPad = 1.5f * u
        val joinBox = Offset(joinPad, joinPad)
        val joinSize = Size(px - 2f * joinPad, px - 2f * joinPad)
        val startA = if (joinDir == 1) 310f else 230f
        val sweepA = if (joinDir == 1) 70f else -70f
        drawArc(
            color = amber.copy(alpha = 0.34f),
            startAngle = startA,
            sweepAngle = sweepA,
            useCenter = false,
            topLeft = joinBox,
            size = joinSize,
            style = Stroke(6.0f * u, cap = StrokeCap.Round),
        )
        drawArc(
            color = amber,
            startAngle = startA,
            sweepAngle = sweepA,
            useCenter = false,
            topLeft = joinBox,
            size = joinSize,
            style = Stroke(2.8f * u, cap = StrokeCap.Round),
        )
        val tipRad = Math.toRadians((startA + sweepA).toDouble())
        val rTip = px / 2f - joinPad
        val cx = px / 2f
        val cy = px / 2f
        val tx = cx + (rTip * cos(tipRad)).toFloat()
        val ty = cy + (rTip * sin(tipRad)).toFloat()
        val tangentDir = if (joinDir == 1) 1.0 else -1.0
        val tangX = (-sin(tipRad) * tangentDir).toFloat()
        val tangY = (cos(tipRad) * tangentDir).toFloat()
        val normX = cos(tipRad).toFloat()
        val normY = sin(tipRad).toFloat()
        val arrowLen = 7.2f * u
        val arrowHalfW = 4.2f * u
        val arrow = Path().apply {
            moveTo(tx + tangX * arrowLen * 0.45f, ty + tangY * arrowLen * 0.45f)
            lineTo(tx - tangX * arrowLen * 0.55f + normX * arrowHalfW, ty - tangY * arrowLen * 0.55f + normY * arrowHalfW)
            lineTo(tx - tangX * arrowLen * 0.55f - normX * arrowHalfW, ty - tangY * arrowLen * 0.55f - normY * arrowHalfW)
            close()
        }
        drawPath(arrow, amber)
    }
    val bodyInset = 7.5f * u
    val r = px / 2f - bodyInset
    val c = Offset(px / 2f, px / 2f)
    drawCircle(Color.Black.copy(alpha = 0.30f), r, c + Offset(0f, max(2.5f, rnd(sizeDp * 0.055f)) * density))
    drawCircle(theme.knob.color, r, c)
    drawCircle(
        Color.White.copy(alpha = 0.16f),
        r - 4.5f * u,
        c,
        style = Stroke(7f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.0f * u, 3.7f * u))),
    )
    drawCircle(theme.knob.color, r - 12.5f * u, c)
    drawCircle(Color.White.copy(alpha = 0.07f), r - 12.5f * u, c)
    if (directRing) {
        drawArc(
            theme.mark.color.copy(alpha = 0.24f),
            startAngle = 135f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(bodyInset + 2.5f * u, bodyInset + 2.5f * u),
            size = Size((r - 2.5f * u) * 2f, (r - 2.5f * u) * 2f),
            style = Stroke(2.0f * u),
        )
    }
    rotate(pointerDeg, c) {
        drawRoundRect(
            theme.mark.color,
            Offset(c.x - 3.2f * u, c.y - r + 8f * u),
            Size(6.4f * u, max(10f * u, r * 0.48f)),
            CornerRadius(3.2f * u),
        )
    }
}

@Composable
private fun KnobFace(
    knob: PanelKnob,
    size: Float,
    theme: Theme,
    feed: PanelFeed,
    syncedNormVal: Int? = null,
    modDelta: Int = 0,
    joinDir: Int = 0,
    joinActive: Boolean = false,
) {
    Canvas(Modifier.size(size.dp)) {
        feed.knobs.version
        val deg: Float
        val arcStart: Float?
        val arcSweep: Float?
        if (syncedNormVal != null && knob != PanelKnob.MASTER) {
            val clamped = syncedNormVal.coerceIn(0, 127)
            deg = KnobSpec.ccAngle(clamped)
            arcStart = 135f
            arcSweep = max(3f, (clamped / 127f) * 270f)
        } else {
            deg = KnobSpec.angle(knob, feed.knobs)
            if (knob == PanelKnob.MASTER) {
                arcStart = 135f
                arcSweep = (feed.knobs.master.coerceIn(0, 1023) / 1023f) * 270f
            } else {
                val wrapped = ((deg % 360f) + 360f) % 360f
                val canvasAngle = (wrapped + 270f) % 360f
                arcStart = canvasAngle - 16f
                arcSweep = 32f
            }
        }
        val rtIdx = when (knob) {
            PanelKnob.K1 -> 0
            PanelKnob.K2 -> 1
            PanelKnob.K3 -> 2
            PanelKnob.K4 -> 3
            else -> -1
        }
        val rtMod = if (rtIdx >= 0) feed.readWsKnobModDelta(rtIdx) else 0
        val effMod = if (rtMod != 0) rtMod else modDelta
        drawRotaryKnobCap(
            sizeDp = size,
            theme = theme,
            pointerDeg = deg,
            arcStartDeg = arcStart,
            arcSweepDeg = arcSweep,
            directRing = knob == PanelKnob.MASTER && feed.touchMode == TouchMode.DIRECT,
            modDelta = effMod,
            joinDir = joinDir,
            joinActive = joinActive,
        )
    }
}

// ---------------------------------------------------------------- 5.4 Buttons

/** one button of the grid or the OCT well; lit by the firmware's LED for it, pressed while touched */
@Composable
fun PanelButton(label: PanelLabel, theme: Theme, feed: PanelFeed, w: Float, h: Float, radius: Float, font: Float,
                drop: Float = 4f, modifier: Modifier = Modifier) {
    val ic = max(7f, rnd(h * 0.17f))
    Box(
        modifier
            .size(w.dp, h.dp)
            .testTag("button-${label.legend}")
            .semantics { contentDescription = label.spoken }
            .pointerInput(label) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (feed.learnActive) { feed.learn.pick(MidiTarget.button(label).id); return@awaitEachGesture }
                    if (!feed.holds(label)) feed.button(label, true)
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Main)
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) break
                        c.consume()
                    }
                    feed.button(label, false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            feed.lights.version
            val level = feed.lights.buttons[label.ordinal]
            val lit = LedLevel.lit(level)
            val down = feed.lights.labelDown(label.ordinal)
            capFace(if (lit || down) theme.hi.color else theme.key.color, theme.hi.color, theme.lo.color,
                    radius * density, drop * density, if (down) density else 0f)
        }
        ButtonLegend(label, theme, feed, ic, font)
        LearnOutline(MidiTarget.button(label).id, radius, theme, feed.learn)
    }
}

@Composable
private fun ButtonLegend(label: PanelLabel, theme: Theme, feed: PanelFeed, ic: Float, font: Float) {
    feed.lights.version
    val level = feed.lights.buttons[label.ordinal]
    val lit = LedLevel.lit(level)
    val down = feed.lights.labelDown(label.ordinal)
    val tint = if (lit) 1f else LedLevel.alpha(level) * 0.5f
    val legend = if (tint > 0) lerp(theme.keyText.color, theme.led.color, tint) else theme.keyText.color
    Column(Modifier.offset(y = if (down) 1.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (label == PanelLabel.PLAY) {
            val g = feed.lights.playGreen
            Canvas(Modifier.size(ic.dp)) {
                val s = this.size.width
                val p = Path().apply { moveTo(s * 0.2f, s * 0.1f); lineTo(s * 0.9f, s * 0.5f); lineTo(s * 0.2f, s * 0.9f); close() }
                if (LedLevel.lit(g)) {
                    drawIntoCanvas { c ->
                        glowPaint.color = Palette.playGlyph.toArgb()
                        glowPaint.setShadowLayer(4 * density, 0f, 0f, Palette.playGlyph.toArgb())
                        c.nativeCanvas.drawPath(p.asAndroidPath(), glowPaint)
                        glowPaint.clearShadowLayer()
                    }
                } else drawPath(p, Palette.playGlyph)
            }
            Spacer(Modifier.height(3.dp))
        } else if (label == PanelLabel.REC) {
            Box(Modifier.size(ic.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size((ic * 0.8f).dp)) { drawCircle(Palette.recGlyph) }
            }
            Spacer(Modifier.height(3.dp))
        }
        BasicText(
            feed.names.label(label),
            Modifier.padding(horizontal = 3.dp),
            style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(font), letterSpacing = dsp(font * 0.06f),
                              color = legend, textAlign = TextAlign.Center,
                              shadow = if (lit) Shadow(theme.led.color, blurRadius = 4 * LocalDensity.current.density) else null),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(font * 0.5f), maxFontSize = dsp(font)),
        )
    }
}

/** the 6 x 2 grid in its well (Buttons.dc.html); its size is [FaceplateLayout.Buttons.size]'s */
@Composable
fun ButtonGrid(theme: Theme, feed: PanelFeed, bw: Float, bh: Float, gap: Float, modifier: Modifier = Modifier) {
    val radius = rnd(bh * 0.24f)
    val font = max(10f, rnd(bh * 0.26f))
    val wellR = rnd(bh * 0.34f) + 6
    Box(modifier.size((6 * bw + 5 * gap + 20).dp, (2 * bh + gap + 20).dp)
        .drawBehind { well(theme.bed.color, wellR * density) }) {
        for (r in 0..1) for (i in 0..5) {
            val l = PanelLabel.GRID[r * 6 + i]
            val x = 10 + i * (bw + gap)
            val y = 10 + r * (bh + gap)
            PanelButton(l, theme, feed, bw, bh, radius, font, modifier = Modifier.offset(x.dp, y.dp))
            if (feed.names.isRenamed(l)) {
                // the printed name small above the top row / below the bottom row (in the well's margin)
                BasicText(l.legend, Modifier.offset(x.dp, (if (r == 0) y - 9 else y + bh).dp).width(bw.dp).height(9.dp)
                    .wrapContentSize(Alignment.Center),
                          style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(7f), letterSpacing = dsp(0.4f),
                                            color = theme.label.color.copy(alpha = 0.75f), textAlign = TextAlign.Center),
                          maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- 5.5 OCT- / OCT+

@Composable
fun OctWell(theme: Theme, feed: PanelFeed, w: Float, h: Float, pad: Float, gap: Float, radius: Float, buttonRadius: Float,
            font: Float, modifier: Modifier = Modifier) {
    Row(modifier.size(w.dp, h.dp).drawBehind { well(theme.bed.color, radius * density) }.padding(pad.dp)) {
        val bw = (w - 2 * pad - gap) / 2
        val bh = h - 2 * pad
        PanelButton(PanelLabel.OCT_DOWN, theme, feed, bw, bh, buttonRadius, font, drop = 3f)
        Spacer(Modifier.width(gap.dp))
        PanelButton(PanelLabel.OCT_UP, theme, feed, bw, bh, buttonRadius, font, drop = 3f)
    }
}
