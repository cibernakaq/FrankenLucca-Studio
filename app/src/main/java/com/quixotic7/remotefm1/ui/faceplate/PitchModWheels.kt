// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation Pitch Bend (spring-return 0x2000) & Modulation (latched CC#1 0..127) touch wheels.
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure-Kotlin Pitch Bend (14-bit, center 0x2000) & Modulation (CC#1, 0..127) MIDI/geometry math. */
object PitchModSpec {
    const val PITCH_CENTER = 0x2000
    const val PITCH_MIN = 0
    const val PITCH_MAX = 0x3FFF
    const val MOD_MIN = 0
    const val MOD_MAX = 127
    const val CC_MOD_WHEEL = 1

    fun pitchBendBytes(value14: Int, channel: Int = 0): ByteArray {
        val v = value14.coerceIn(PITCH_MIN, PITCH_MAX)
        val ch = channel.coerceIn(0, 15)
        val lsb = v and 0x7F
        val msb = (v ushr 7) and 0x7F
        return byteArrayOf((0xE0 or ch).toByte(), lsb.toByte(), msb.toByte())
    }

    fun modWheelBytes(value7: Int, channel: Int = 0): ByteArray {
        val v = value7.coerceIn(MOD_MIN, MOD_MAX)
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf((0xB0 or ch).toByte(), CC_MOD_WHEEL.toByte(), v.toByte())
    }

    /** Maps normalized wheel position (0f = bottom, 0.5f = center, 1f = top) to 14-bit pitch bend with exact 0x2000 center. */
    fun normalizedToPitch14(norm: Float): Int {
        val n = norm.coerceIn(0f, 1f)
        if (abs(n - 0.5f) < 0.001f) return PITCH_CENTER
        return if (n < 0.5f) {
            (n * 2f * PITCH_CENTER).roundToInt().coerceIn(PITCH_MIN, PITCH_CENTER)
        } else {
            (PITCH_CENTER + (n - 0.5f) * 2f * (PITCH_MAX - PITCH_CENTER)).roundToInt().coerceIn(PITCH_CENTER, PITCH_MAX)
        }
    }

    fun pitch14ToNormalized(value14: Int): Float {
        val v = value14.coerceIn(PITCH_MIN, PITCH_MAX)
        return if (v <= PITCH_CENTER) {
            v.toFloat() / (PITCH_CENTER * 2f)
        } else {
            0.5f + (v - PITCH_CENTER).toFloat() / ((PITCH_MAX - PITCH_CENTER) * 2f)
        }
    }

    fun normalizedToMod7(norm: Float): Int =
        (norm.coerceIn(0f, 1f) * MOD_MAX).roundToInt().coerceIn(MOD_MIN, MOD_MAX)

    fun mod7ToNormalized(value7: Int): Float =
        value7.coerceIn(MOD_MIN, MOD_MAX).toFloat() / MOD_MAX.toFloat()

    /** Maps touch Y inside a vertical slot (`padPx` = top/bottom travel margin) to normalized 0f (bottom) .. 1f (top). */
    fun yToNormalized(yPx: Float, heightPx: Float, padPx: Float = 0f): Float {
        val usable = max(1f, heightPx - 2f * padPx)
        val t = 1f - ((yPx - padPx) / usable)
        return t.coerceIn(0f, 1f)
    }

    fun formatPitchBadge(value14: Int): String {
        val v = value14.coerceIn(PITCH_MIN, PITCH_MAX)
        if (v == PITCH_CENTER) return "0"
        val pct = ((v - PITCH_CENTER) * 100f / PITCH_CENTER).roundToInt().coerceIn(-100, 100)
        return if (pct > 0) "+$pct%" else "$pct%"
    }
}

/** Interactive Pitch Bend & Modulation wheels rendered inside [WorkstationWheelBay]. */
@Composable
fun PitchModWheelsContent(
    theme: Theme,
    scale: Float,
    feed: PanelFeed? = null,
    modifier: Modifier = Modifier,
    ui: FaceplateUi? = LocalFaceplateUi.current,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val rad = max(8f, 12f * scale)
    val padH = max(4f, 6f * scale)
    val padV = max(5f, 7f * scale)
    val labelFont = max(6.5f, 8f * scale)

    val pitchAnim = remember { Animatable(0.5f) }
    var pitchDragging by remember { mutableStateOf(false) }
    var lastSentPitch by remember { mutableIntStateOf(PitchModSpec.PITCH_CENTER) }

    val modAnim = remember { Animatable(0f) }
    var modDragging by remember { mutableStateOf(false) }
    var lastSentMod by remember { mutableIntStateOf(0) }

    val extPitchNorm = ui?.externalPitchNorm
    LaunchedEffect(extPitchNorm, pitchDragging) {
        if (extPitchNorm != null && !pitchDragging) {
            pitchAnim.animateTo(
                targetValue = extPitchNorm.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 60),
            )
        }
    }

    val extModNorm = ui?.externalModNorm
    LaunchedEffect(extModNorm, modDragging) {
        if (extModNorm != null && !modDragging) {
            val clamped = extModNorm.coerceIn(0f, 1f)
            lastSentMod = PitchModSpec.normalizedToMod7(clamped)
            modAnim.animateTo(
                targetValue = clamped,
                animationSpec = tween(durationMillis = 60),
            )
        }
    }

    val activeCh = (ui?.activePart ?: 0).coerceIn(0, 15)

    fun sendPitchIfChanged(v14: Int) {
        val clamped = v14.coerceIn(PitchModSpec.PITCH_MIN, PitchModSpec.PITCH_MAX)
        if (clamped != lastSentPitch) {
            lastSentPitch = clamped
            feed?.midiToFirmware(PitchModSpec.pitchBendBytes(clamped, activeCh))
        }
    }

    fun sendModIfChanged(v7: Int) {
        val clamped = v7.coerceIn(PitchModSpec.MOD_MIN, PitchModSpec.MOD_MAX)
        if (clamped != lastSentMod) {
            lastSentMod = clamped
            feed?.midiToFirmware(PitchModSpec.modWheelBytes(clamped, activeCh))
        }
    }

    DisposableEffect(feed, activeCh) {
        onDispose {
            if (lastSentPitch != PitchModSpec.PITCH_CENTER) {
                feed?.midiToFirmware(PitchModSpec.pitchBendBytes(PitchModSpec.PITCH_CENTER, activeCh))
                lastSentPitch = PitchModSpec.PITCH_CENTER
            }
        }
    }

    Column(
        modifier
            .drawBehind {
                val d = density
                well(theme.bed.color, rad * d, 2.5f * d, 0.22f)
            }
            .padding(horizontal = padH.dp, vertical = padV.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(max(3f, 5f * scale).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Pitch Bend wheel (spring-returns to center 0x2000 on release)
            val pitch14 = PitchModSpec.normalizedToPitch14(pitchAnim.value)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("wheel-pitch")
                    .semantics { contentDescription = "Pitch bend wheel" }
                    .pointerInput(feed) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            pitchDragging = true
                            val capPad = min(size.height * 0.14f, max(8f, size.width * 0.42f))
                            var crossedCenter = false
                            try {
                                val initNorm = PitchModSpec.yToNormalized(down.position.y, size.height.toFloat(), capPad)
                                scope.launch { pitchAnim.snapTo(initNorm) }
                                sendPitchIfChanged(PitchModSpec.normalizedToPitch14(initNorm))
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    c.consume()
                                    val n = PitchModSpec.yToNormalized(c.position.y, size.height.toFloat(), capPad)
                                    val prev14 = lastSentPitch
                                    val next14 = PitchModSpec.normalizedToPitch14(n)
                                    scope.launch { pitchAnim.snapTo(n) }
                                    sendPitchIfChanged(next14)
                                    val nowCenter = abs(next14 - PitchModSpec.PITCH_CENTER) <= 128
                                    val wasCenter = abs(prev14 - PitchModSpec.PITCH_CENTER) <= 128
                                    if (nowCenter && !wasCenter && !crossedCenter) {
                                        crossedCenter = true
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    } else if (!nowCenter) {
                                        crossedCenter = false
                                    }
                                }
                            } finally {
                                pitchDragging = false
                                scope.launch {
                                    try {
                                        pitchAnim.animateTo(
                                            targetValue = 0.5f,
                                            animationSpec = spring(
                                                dampingRatio = 0.68f,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        ) {
                                            sendPitchIfChanged(PitchModSpec.normalizedToPitch14(value))
                                        }
                                    } finally {
                                        pitchAnim.snapTo(0.5f)
                                        sendPitchIfChanged(PitchModSpec.PITCH_CENTER)
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawWheelSlot(
                        theme = theme,
                        norm = pitchAnim.value,
                        bipolar = true,
                        active = pitchDragging || abs(pitch14 - PitchModSpec.PITCH_CENTER) > 64,
                    )
                }
                if (pitchDragging) {
                    WheelValueBadge(
                        text = PitchModSpec.formatPitchBadge(pitch14),
                        theme = theme,
                        scale = scale,
                        tag = "wheel-pitch-badge",
                    )
                }
            }

            // Modulation wheel (latched CC#1 0..127 — physical mod wheels do not spring-return)
            val mod7 = PitchModSpec.normalizedToMod7(modAnim.value)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("wheel-mod")
                    .semantics { contentDescription = "Modulation wheel" }
                    .pointerInput(feed, ui) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            modDragging = true
                            val capPad = min(size.height * 0.14f, max(8f, size.width * 0.42f))
                            var latestNorm = modAnim.value
                            try {
                                val initNorm = PitchModSpec.yToNormalized(down.position.y, size.height.toFloat(), capPad)
                                latestNorm = initNorm
                                ui?.externalModNorm = initNorm
                                scope.launch { modAnim.snapTo(initNorm) }
                                sendModIfChanged(PitchModSpec.normalizedToMod7(initNorm))
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    c.consume()
                                    val n = PitchModSpec.yToNormalized(c.position.y, size.height.toFloat(), capPad)
                                    latestNorm = n
                                    ui?.externalModNorm = n
                                    val next7 = PitchModSpec.normalizedToMod7(n)
                                    scope.launch { modAnim.snapTo(n) }
                                    if (next7 != lastSentMod && (next7 == 0 || next7 == 64 || next7 == 127)) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    }
                                    sendModIfChanged(next7)
                                }
                            } finally {
                                ui?.externalModNorm = latestNorm.coerceIn(0f, 1f)
                                modDragging = false
                            }
                        }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawWheelSlot(
                        theme = theme,
                        norm = modAnim.value,
                        bipolar = false,
                        active = modDragging || mod7 > 0,
                    )
                }
                if (modDragging) {
                    WheelValueBadge(
                        text = "$mod7",
                        theme = theme,
                        scale = scale,
                        tag = "wheel-mod-badge",
                    )
                }
            }
        }

        Spacer(Modifier.height(max(2f, 3f * scale).dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(max(3f, 5f * scale).dp),
        ) {
            for (lbl in listOf("PB", "MOD")) {
                BasicText(
                    lbl,
                    Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(labelFont),
                        letterSpacing = dsp(labelFont * 0.06f),
                        color = theme.label.color.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(labelFont)),
                )
            }
        }
    }
}

@Composable
private fun WheelValueBadge(text: String, theme: Theme, scale: Float, tag: String) {
    val f = max(6.5f, 8.5f * scale)
    Box(
        Modifier
            .padding(top = 2.dp)
            .clip(RoundedCornerShape(50))
            .background(Palette.sheetBackground.copy(alpha = 0.92f))
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .testTag(tag),
    ) {
        BasicText(
            text,
            style = TextStyle(
                fontFamily = RfmFonts.mono,
                fontSize = dsp(f),
                color = theme.led.color,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(f)),
        )
    }
}

private fun DrawScope.drawWheelSlot(
    theme: Theme,
    norm: Float,
    bipolar: Boolean,
    active: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w < 4f || h < 12f) return

    val slotPadX = w * 0.14f
    val slotW = max(4f, w - 2f * slotPadX)
    val slotCr = CornerRadius(slotW * 0.28f)
    val trackTop = 2f * density
    val trackH = max(8f, h - 4f * density)

    // Recessed slot housing
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(slotPadX, trackTop),
        size = Size(slotW, trackH),
        cornerRadius = slotCr,
    )
    drawRoundRect(
        color = theme.hi.color.copy(alpha = 0.12f),
        topLeft = Offset(slotPadX, trackTop),
        size = Size(slotW, trackH),
        cornerRadius = slotCr,
        style = Stroke(1f * density),
    )

    // Travel margin so the wheel cap stays cleanly inside the slot at 0f and 1f
    val capH = min(trackH * 0.28f, max(16f * density, slotW * 0.92f))
    val travelTop = trackTop + capH * 0.5f
    val travelH = max(4f, trackH - capH)
    val centerY = travelTop + travelH * 0.5f
    val capCenterY = travelTop + (1f - norm.coerceIn(0f, 1f)) * travelH

    // Crisp center tick (and quarter ticks for modulation)
    val tickColor = theme.label.color.copy(alpha = if (bipolar) 0.55f else 0.28f)
    drawLine(
        color = tickColor,
        start = Offset(slotPadX * 0.35f, centerY),
        end = Offset(w - slotPadX * 0.35f, centerY),
        strokeWidth = if (bipolar) 1.5f * density else 1f * density,
    )
    if (!bipolar) {
        for (frac in floatArrayOf(0.25f, 0.75f)) {
            val ty = travelTop + travelH * frac
            drawLine(
                color = theme.label.color.copy(alpha = 0.18f),
                start = Offset(slotPadX * 0.55f, ty),
                end = Offset(slotPadX, ty),
                strokeWidth = 1f * density,
            )
            drawLine(
                color = theme.label.color.copy(alpha = 0.18f),
                start = Offset(w - slotPadX, ty),
                end = Offset(w - slotPadX * 0.55f, ty),
                strokeWidth = 1f * density,
            )
        }
    }

    // Active LED accent bar inside the slot
    val ledColor = theme.led.color
    val barW = max(2f * density, slotW * 0.24f)
    val barX = (w - barW) * 0.5f
    if (bipolar) {
        val barTop = min(centerY, capCenterY)
        val barBottom = max(centerY, capCenterY)
        if (barBottom - barTop > 1f) {
            drawRoundRect(
                color = ledColor.copy(alpha = if (active) 0.75f else 0.45f),
                topLeft = Offset(barX, barTop),
                size = Size(barW, barBottom - barTop),
                cornerRadius = CornerRadius(barW * 0.5f),
            )
        }
    } else {
        val bottomY = travelTop + travelH
        val fillH = max(0f, bottomY - capCenterY)
        if (fillH > 1f) {
            drawRoundRect(
                color = ledColor.copy(alpha = if (active) 0.72f else 0.40f),
                topLeft = Offset(barX, capCenterY),
                size = Size(barW, fillH),
                cornerRadius = CornerRadius(barW * 0.5f),
            )
        }
    }

    // Sculpted ribbed wheel cap highlight
    val capW = max(6f, slotW - 2f * density)
    val capX = (w - capW) * 0.5f
    val capY = capCenterY - capH * 0.5f
    val capCr = CornerRadius(min(capW, capH) * 0.26f)
    val capBase = if (active) lerp(theme.key.color, theme.hi.color, 0.28f) else theme.key.color

    // Drop shadow under cap
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.50f),
        topLeft = Offset(capX, capY + 2.5f * density),
        size = Size(capW, capH),
        cornerRadius = capCr,
    )

    val capPath = Path().apply {
        addRoundRect(RoundRect(capX, capY, capX + capW, capY + capH, capCr))
    }
    clipPath(capPath) {
        val drumBrush = Brush.verticalGradient(
            colors = listOf(
                lerp(capBase, theme.hi.color, 0.42f),
                capBase,
                lerp(capBase, theme.lo.color, 0.48f),
            ),
            startY = capY,
            endY = capY + capH,
        )
        drawRect(drumBrush, Offset(capX, capY), Size(capW, capH))

        // Ribbed horizontal wheel grip lines + specular highlights
        val ribCount = 5
        for (i in 1..ribCount) {
            val ry = capY + capH * (i.toFloat() / (ribCount + 1))
            val isCenterRib = i == (ribCount + 1) / 2
            drawLine(
                color = if (isCenterRib) ledColor.copy(alpha = if (active) 0.95f else 0.72f)
                else Color.Black.copy(alpha = 0.36f),
                start = Offset(capX + capW * 0.14f, ry),
                end = Offset(capX + capW * 0.86f, ry),
                strokeWidth = if (isCenterRib) 1.6f * density else 1.1f * density,
            )
            if (!isCenterRib) {
                drawLine(
                    color = theme.hi.color.copy(alpha = 0.28f),
                    start = Offset(capX + capW * 0.16f, ry + 1.1f * density),
                    end = Offset(capX + capW * 0.84f, ry + 1.1f * density),
                    strokeWidth = 0.7f * density,
                )
            }
        }
    }
    drawRoundRect(
        color = theme.hi.color.copy(alpha = if (active) 0.45f else 0.24f),
        topLeft = Offset(capX, capY),
        size = Size(capW, capH),
        cornerRadius = capCr,
        style = Stroke(1f * density),
    )
}
