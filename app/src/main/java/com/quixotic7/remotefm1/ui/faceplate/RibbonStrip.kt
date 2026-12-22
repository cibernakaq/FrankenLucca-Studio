// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Horizontal Workstation Performance Ribbon Strip (Lote 4 Carril 4B):
//   - PITCH: spring-back bipolar pitch bend (-8192..+8191, center detent 0 / 0x2000)
//   - MOD:   sticky CC 1 modulation bar (0..127)
//   - XYZ:   dual-axis X (CC 74 Brightness) + Z (CC 71 Resonance / optional Channel Aftertouch)
//   - SPICE: MiniFreak-inspired SPICE intensity bar (CC 16, 0..127) + DICE tap (mutate) / long-press (undo)
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Four flagship horizontal ribbon strip modes. */
enum class RibbonMode(val raw: String, val badge: String, val title: String) {
    PITCH("pitch", "PITCH", "Pitch Ribbon"),
    MOD("mod", "MOD", "Modulation CC 1"),
    XYZ("xyz", "XYZ", "X CC74 / Z CC71"),
    SPICE("spice", "SPICE", "Spice & Dice");

    fun next(): RibbonMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(raw: String?): RibbonMode =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: PITCH
    }
}

/** Pure-Kotlin controller math and MIDI/SysEx encoders for [WorkstationRibbonStrip]. */
object RibbonStripSpec {
    const val PITCH_BEND_MIN = -8192
    const val PITCH_BEND_CENTER = 0
    const val PITCH_BEND_MAX = 8191
    const val PITCH_14_CENTER = PitchModSpec.PITCH_CENTER
    const val PITCH_14_MAX = PitchModSpec.PITCH_MAX

    const val CC_MOD = PitchModSpec.CC_MOD_WHEEL // CC 1
    const val CC_BRIGHTNESS_X = 74               // Filter / Brightness
    const val CC_RESONANCE_Z = 71                // Resonance / Timbre
    const val CC_SPICE = 16                      // MiniFreak-inspired Spice intensity
    const val CC_MIN = 0
    const val CC_MAX = 127

    const val DEFAULT_CENTER_DEADZONE = 0.025f

    data class XyzValues(val xCc74: Int, val zCc71: Int, val aftertouch: Int)

    /** Maps horizontal pointer X inside the ribbon track (`padPx` = end margins) to 0f (left) .. 1f (right). */
    fun xToNormalized(xPx: Float, widthPx: Float, padPx: Float = 0f): Float {
        val usable = max(1f, widthPx - 2f * padPx)
        return ((xPx - padPx) / usable).coerceIn(0f, 1f)
    }

    /** Maps vertical pointer Y inside the ribbon track (`padPx` = vertical margins) to 0f (bottom) .. 1f (top). */
    fun yToNormalized(yPx: Float, heightPx: Float, padPx: Float = 0f): Float {
        val usable = max(1f, heightPx - 2f * padPx)
        return (1f - (yPx - padPx) / usable).coerceIn(0f, 1f)
    }

    /**
     * Maps normalized horizontal ribbon position [0f..1f] to signed 14-bit pitch bend (`-8192..+8191`),
     * snapping to exact `0` within [centerDeadzone] around `0.5f`.
     */
    fun normalizedToSignedPitch(norm: Float, centerDeadzone: Float = DEFAULT_CENTER_DEADZONE): Int {
        val n = norm.coerceIn(0f, 1f)
        val dz = centerDeadzone.coerceIn(0f, 0.25f)
        if (abs(n - 0.5f) <= dz) return PITCH_BEND_CENTER
        val halfSpan = max(0.001f, 0.5f - dz)
        return if (n < 0.5f) {
            val t = (n / halfSpan).coerceIn(0f, 1f)
            ((-1f + t) * (-PITCH_BEND_MIN)).roundToInt().coerceIn(PITCH_BEND_MIN, PITCH_BEND_CENTER)
        } else {
            val t = ((n - 0.5f - dz) / halfSpan).coerceIn(0f, 1f)
            (t * PITCH_BEND_MAX).roundToInt().coerceIn(PITCH_BEND_CENTER, PITCH_BEND_MAX)
        }
    }

    /** Converts signed pitch bend (`-8192..+8191`) to unsigned 14-bit MIDI pitch bend (`0..0x3FFF`, center `0x2000`). */
    fun signedPitchToPitch14(signedPitch: Int): Int =
        (signedPitch.coerceIn(PITCH_BEND_MIN, PITCH_BEND_MAX) + PITCH_14_CENTER).coerceIn(0, PITCH_14_MAX)

    /** Converts unsigned 14-bit MIDI pitch bend (`0..0x3FFF`) to signed (`-8192..+8191`). */
    fun pitch14ToSignedPitch(value14: Int): Int =
        (value14.coerceIn(0, PITCH_14_MAX) - PITCH_14_CENTER).coerceIn(PITCH_BEND_MIN, PITCH_BEND_MAX)

    /** Maps signed pitch bend (`-8192..+8191`) back to normalized ribbon position (`0f..1f`, `0` -> `0.5f`). */
    fun signedPitchToNormalized(signedPitch: Int): Float {
        val s = signedPitch.coerceIn(PITCH_BEND_MIN, PITCH_BEND_MAX)
        return if (s <= 0) {
            0.5f + s.toFloat() / (2f * (-PITCH_BEND_MIN).toFloat())
        } else {
            0.5f + s.toFloat() / (2f * PITCH_BEND_MAX.toFloat())
        }
    }

    /** Encodes signed pitch bend (`-8192..+8191`) into a 3-byte MIDI Pitch Bend message `[0xE0|ch, lsb, msb]`. */
    fun pitchBendBytes(signedPitch: Int, channel: Int = 0): ByteArray =
        PitchModSpec.pitchBendBytes(signedPitchToPitch14(signedPitch), channel)

    /** Maps normalized position `[0f..1f]` to 7-bit MIDI CC (`0..127`). */
    fun normalizedToCc7(norm: Float): Int =
        (norm.coerceIn(0f, 1f) * CC_MAX).roundToInt().coerceIn(CC_MIN, CC_MAX)

    /** Maps 7-bit MIDI CC (`0..127`) to normalized `[0f..1f]`. */
    fun cc7ToNormalized(value7: Int): Float =
        value7.coerceIn(CC_MIN, CC_MAX).toFloat() / CC_MAX.toFloat()

    /** Encodes a 3-byte MIDI Control Change message `[0xB0|ch, cc, value7]`. */
    fun ccBytes(cc: Int, value7: Int, channel: Int = 0): ByteArray {
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf(
            (0xB0 or ch).toByte(),
            cc.coerceIn(0, 127).toByte(),
            value7.coerceIn(CC_MIN, CC_MAX).toByte(),
        )
    }

    /** Encodes sticky Modulation Wheel (`CC 1`, `0..127`). */
    fun modCcBytes(value7: Int, channel: Int = 0): ByteArray = ccBytes(CC_MOD, value7, channel)

    /** Encodes a 2-byte MIDI Channel Pressure / Aftertouch message `[0xD0|ch, pressure7]`. */
    fun channelAftertouchBytes(pressure7: Int, channel: Int = 0): ByteArray {
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf((0xD0 or ch).toByte(), pressure7.coerceIn(CC_MIN, CC_MAX).toByte())
    }

    /** Encodes dual-axis X (`CC 74`) and Z (`CC 71` / Aftertouch) values from normalized coordinates. */
    fun encodeXyz(xNorm: Float, zNorm: Float): XyzValues {
        val x7 = normalizedToCc7(xNorm)
        val z7 = normalizedToCc7(zNorm)
        return XyzValues(xCc74 = x7, zCc71 = z7, aftertouch = z7)
    }

    /** Encodes MIDI messages for XYZ ribbon position: `CC 74` (X), `CC 71` (Z), plus optional Channel Aftertouch. */
    fun xyzMidiMessages(
        xNorm: Float,
        zNorm: Float,
        channel: Int = 0,
        includeAftertouch: Boolean = false,
    ): List<ByteArray> {
        val v = encodeXyz(xNorm, zNorm)
        val out = ArrayList<ByteArray>(3)
        out.add(ccBytes(CC_BRIGHTNESS_X, v.xCc74, channel))
        out.add(ccBytes(CC_RESONANCE_Z, v.zCc71, channel))
        if (includeAftertouch) {
            out.add(channelAftertouchBytes(v.aftertouch, channel))
        }
        return out
    }

    /** Encodes Pattern Spice intensity via `ED_CRV op 59` (`act=1`) instead of hijacking `CC 16` (EN_K1). */
    fun patternSpiceSysEx(trk: Int, spicePct: Int, locked: Boolean = false): ByteArray =
        WorkstationSysEx.patternSpiceSet(trk, spicePct, locked)

    /** Encodes Dice tap trigger (`ED_CRV op 59 act=2`, Pattern Dice — never hijacks Synth Mutate). */
    fun diceMutateSysEx(trk: Int = 0): ByteArray = WorkstationSysEx.patternSpiceDice(trk)

    /** Encodes Dice long-press revert (`ED_CRV op 59 act=3`, Pattern Dice Revert). */
    fun diceUndoSysEx(trk: Int = 0): ByteArray = WorkstationSysEx.patternSpiceRevert(trk)

    fun formatPitchReadout(signedPitch: Int): String {
        val s = signedPitch.coerceIn(PITCH_BEND_MIN, PITCH_BEND_MAX)
        return when {
            s == 0 -> "CTR 0"
            s > 0 -> "+$s"
            else -> "$s"
        }
    }

    fun formatModReadout(mod7: Int): String = "CC1 ${mod7.coerceIn(CC_MIN, CC_MAX)}"

    fun formatXyzReadout(x7: Int, z7: Int): String =
        "X${x7.coerceIn(CC_MIN, CC_MAX)} Z${z7.coerceIn(CC_MIN, CC_MAX)}"

    fun formatSpiceReadout(spice7: Int): String = "SP ${spice7.coerceIn(CC_MIN, CC_MAX)}"
}

/**
 * Pure-Kotlin / Compose-observable controller state for [WorkstationRibbonStrip].
 * Manages mode cycling, per-mode parameter tracking, spring-back pitch release, and Dice SysEx triggers.
 */
class RibbonControllerState(initialMode: RibbonMode = RibbonMode.PITCH) {
    var mode by mutableStateOf(initialMode)
    var pitchSigned by mutableIntStateOf(RibbonStripSpec.PITCH_BEND_CENTER)
    var modCc1 by mutableIntStateOf(0)
    var xyzXCc74 by mutableIntStateOf(64)
    var xyzZCc71 by mutableIntStateOf(64)
    var xyzAftertouchEnabled by mutableStateOf(false)
    /** CS-80 style Relative-Zero pitch ribbon: touch-down sets Δpitch = 0, horizontal drag glides smoothly. */
    var pitchRelativeMode by mutableStateOf(false)
    private var pitchAnchorX = 0.5f
    var spiceCc16 by mutableIntStateOf(0)
    var diceTriggerCount by mutableIntStateOf(0)
    var diceUndoCount by mutableIntStateOf(0)
    var isDragging by mutableStateOf(false)
    private var lastSentAftertouch = -1

    fun cycleMode(): RibbonMode {
        val next = mode.next()
        mode = next
        return next
    }

    fun selectMode(next: RibbonMode) {
        mode = next
    }

    fun toggleXyzAftertouch(): Boolean {
        xyzAftertouchEnabled = !xyzAftertouchEnabled
        return xyzAftertouchEnabled
    }

    fun togglePitchRelativeMode(): Boolean {
        pitchRelativeMode = !pitchRelativeMode
        return pitchRelativeMode
    }

    fun beginDrag(xNorm: Float) {
        isDragging = true
        pitchAnchorX = xNorm.coerceIn(0f, 1f)
    }

    /** Applies a normalized `(xNorm, yNorm)` drag gesture for the active [mode], emitting changed MIDI bytes. */
    fun applyDrag(
        xNorm: Float,
        yNorm: Float,
        channel: Int = 0,
        sendMidi: (ByteArray) -> Unit,
    ) {
        isDragging = true
        when (mode) {
            RibbonMode.PITCH -> {
                val effNorm = if (pitchRelativeMode) (0.5f + (xNorm - pitchAnchorX)).coerceIn(0f, 1f) else xNorm
                val nextPitch = RibbonStripSpec.normalizedToSignedPitch(effNorm)
                if (nextPitch != pitchSigned) {
                    pitchSigned = nextPitch
                    sendMidi(RibbonStripSpec.pitchBendBytes(nextPitch, channel))
                }
            }
            RibbonMode.MOD -> {
                val nextMod = RibbonStripSpec.normalizedToCc7(xNorm)
                if (nextMod != modCc1) {
                    modCc1 = nextMod
                    sendMidi(RibbonStripSpec.modCcBytes(nextMod, channel))
                }
            }
            RibbonMode.XYZ -> {
                val xyz = RibbonStripSpec.encodeXyz(xNorm, yNorm)
                if (xyz.xCc74 != xyzXCc74) {
                    xyzXCc74 = xyz.xCc74
                    sendMidi(RibbonStripSpec.ccBytes(RibbonStripSpec.CC_BRIGHTNESS_X, xyz.xCc74, channel))
                }
                if (xyz.zCc71 != xyzZCc71) {
                    xyzZCc71 = xyz.zCc71
                    sendMidi(RibbonStripSpec.ccBytes(RibbonStripSpec.CC_RESONANCE_Z, xyz.zCc71, channel))
                }
                if (xyzAftertouchEnabled && xyz.aftertouch != lastSentAftertouch) {
                    lastSentAftertouch = xyz.aftertouch
                    sendMidi(RibbonStripSpec.channelAftertouchBytes(xyz.aftertouch, channel))
                }
            }
            RibbonMode.SPICE -> {
                val nextSpice = RibbonStripSpec.normalizedToCc7(xNorm)
                if (nextSpice != spiceCc16) {
                    spiceCc16 = nextSpice
                    // Note: routed via Pattern Spice SysEx (op 59) in host, zero CC 16 EN_K1 hijack.
                }
            }
        }
    }

    /** Ends an active ribbon drag; spring-returns `PITCH` to center `0` (`0x2000`) while keeping `MOD`/`SPICE` sticky. */
    fun releaseDrag(channel: Int = 0, sendMidi: (ByteArray) -> Unit) {
        isDragging = false
        when (mode) {
            RibbonMode.PITCH -> {
                if (pitchSigned != RibbonStripSpec.PITCH_BEND_CENTER) {
                    pitchSigned = RibbonStripSpec.PITCH_BEND_CENTER
                    sendMidi(RibbonStripSpec.pitchBendBytes(RibbonStripSpec.PITCH_BEND_CENTER, channel))
                }
            }
            RibbonMode.XYZ -> {
                if (xyzAftertouchEnabled && lastSentAftertouch != 0) {
                    lastSentAftertouch = 0
                    sendMidi(RibbonStripSpec.channelAftertouchBytes(0, channel))
                }
            }
            RibbonMode.MOD, RibbonMode.SPICE -> Unit
        }
    }

    /** Triggers MiniFreak-inspired `DICE` tap (`WorkstationSysEx.mutate()`). */
    fun triggerDiceTap(sendSysEx: (ByteArray) -> Boolean): ByteArray {
        diceTriggerCount++
        val frame = RibbonStripSpec.diceMutateSysEx()
        sendSysEx(frame)
        return frame
    }

    /** Triggers `DICE` long-press revert (`WorkstationSysEx.undo()`). */
    fun triggerDiceUndo(sendSysEx: (ByteArray) -> Boolean): ByteArray {
        diceUndoCount++
        val frame = RibbonStripSpec.diceUndoSysEx()
        sendSysEx(frame)
        return frame
    }

    fun currentNormalizedX(): Float = when (mode) {
        RibbonMode.PITCH -> RibbonStripSpec.signedPitchToNormalized(pitchSigned)
        RibbonMode.MOD -> RibbonStripSpec.cc7ToNormalized(modCc1)
        RibbonMode.XYZ -> RibbonStripSpec.cc7ToNormalized(xyzXCc74)
        RibbonMode.SPICE -> RibbonStripSpec.cc7ToNormalized(spiceCc16)
    }

    fun currentNormalizedZ(): Float = when (mode) {
        RibbonMode.XYZ -> RibbonStripSpec.cc7ToNormalized(xyzZCc71)
        RibbonMode.SPICE -> RibbonStripSpec.cc7ToNormalized(spiceCc16)
        RibbonMode.MOD -> RibbonStripSpec.cc7ToNormalized(modCc1)
        RibbonMode.PITCH -> 0.5f
    }

    fun readoutText(): String = when (mode) {
        RibbonMode.PITCH -> RibbonStripSpec.formatPitchReadout(pitchSigned)
        RibbonMode.MOD -> RibbonStripSpec.formatModReadout(modCc1)
        RibbonMode.XYZ -> RibbonStripSpec.formatXyzReadout(xyzXCc74, xyzZCc71)
        RibbonMode.SPICE -> RibbonStripSpec.formatSpiceReadout(spiceCc16)
    }
}

/**
 * Horizontal Workstation Performance Ribbon Strip (`PITCH` / `MOD` / `XYZ` / `SPICE-DICE`)
 * positioned directly above the keybed.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkstationRibbonStrip(
    theme: Theme,
    feed: PanelFeed? = null,
    scale: Float = 1f,
    keybedTheme: KeybedTheme = KeybedThemeStore.current,
    controller: RibbonControllerState = remember { RibbonControllerState() },
    modifier: Modifier = Modifier,
    ui: FaceplateUi? = LocalFaceplateUi.current,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val activeChannel by rememberUpdatedState((ui?.activePart ?: 0).coerceIn(0, 7))
    val kp = remember(keybedTheme, theme) { keybedTheme.paletteFor(theme) }
    val glowAccent = kp.activeGlow.color
    val ledAccent = theme.led.color

    val pitchAnim = remember { Animatable(0.5f) }
    val modAnim = remember { Animatable(RibbonStripSpec.cc7ToNormalized(controller.modCc1)) }
    var diceFlash by remember { mutableStateOf(false) }

    val extPitchNorm = ui?.externalPitchNorm
    LaunchedEffect(extPitchNorm, controller.isDragging) {
        if (extPitchNorm != null && !controller.isDragging) {
            val clamped = extPitchNorm.coerceIn(0f, 1f)
            controller.pitchSigned = RibbonStripSpec.pitch14ToSignedPitch(PitchModSpec.normalizedToPitch14(clamped))
            pitchAnim.animateTo(
                targetValue = clamped,
                animationSpec = tween(durationMillis = 60),
            )
        }
    }

    val extModNorm = ui?.externalModNorm
    LaunchedEffect(extModNorm, controller.isDragging) {
        if (extModNorm != null && !controller.isDragging) {
            val clamped = extModNorm.coerceIn(0f, 1f)
            controller.modCc1 = RibbonStripSpec.normalizedToCc7(clamped)
            modAnim.animateTo(
                targetValue = clamped,
                animationSpec = tween(durationMillis = 60),
            )
        }
    }

    LaunchedEffect(diceFlash) {
        if (diceFlash) {
            delay(180L)
            diceFlash = false
        }
    }

    DisposableEffect(feed, controller) {
        onDispose {
            if (controller.pitchSigned != RibbonStripSpec.PITCH_BEND_CENTER) {
                controller.pitchSigned = RibbonStripSpec.PITCH_BEND_CENTER
                feed?.midiToFirmware(
                    RibbonStripSpec.pitchBendBytes(RibbonStripSpec.PITCH_BEND_CENTER, channel = activeChannel),
                )
            }
        }
    }

    val corner = RoundedCornerShape(max(7f, 10f * scale).dp)
    val shellBg = lerp(kp.wellBg.color, theme.bed.color, 0.28f)
    val borderTint = if (controller.isDragging) glowAccent.copy(alpha = 0.62f) else theme.hi.color.copy(alpha = 0.22f)

    BoxWithConstraints(
        modifier
            .clip(corner)
            .background(shellBg)
            .border(1.2.dp, borderTint, corner)
            .testTag("ribbon-strip"),
    ) {
        val tall = maxHeight.value >= 40f
        val padH = if (tall) max(5f, 6f * scale) else max(3f, 4f * scale)
        val padV = if (tall) max(3f, 4f * scale) else max(2f, 2.5f * scale)
        val fontSize = if (tall) max(12f, 12.5f * scale) else max(9.5f, 10.5f * scale)
        val minFontSize = if (tall) 10f else 8f
        val modeMinW = if (tall) max(68f, 76f * scale) else max(54f, 60f * scale)
        val readoutMinW = if (tall) max(66f, 76f * scale) else max(52f, 58f * scale)
        val diceMinW = if (tall) max(62f, 70f * scale) else max(48f, 54f * scale)
        val dotSize = if (tall) max(6f, 7f * scale) else max(5f, 5.5f * scale)

        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = padH.dp, vertical = padV.dp),
            horizontalArrangement = Arrangement.spacedBy(max(4f, 6f * scale).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 1. Left mode selector pill (cycles PITCH -> MOD -> XYZ -> SPICE)
            val modePillCorner = RoundedCornerShape(50)
            Row(
                Modifier
                    .fillMaxHeight()
                    .widthIn(min = modeMinW.dp)
                    .clip(modePillCorner)
                    .background(theme.key.color.copy(alpha = 0.90f))
                    .border(1.2.dp, glowAccent.copy(alpha = 0.52f), modePillCorner)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        if (controller.mode == RibbonMode.PITCH && controller.pitchSigned != 0) {
                            controller.releaseDrag(channel = activeChannel) { feed?.midiToFirmware(it) }
                            scope.launch { pitchAnim.snapTo(0.5f) }
                        }
                        val next = controller.cycleMode()
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        feed?.toast?.show("Ribbon: ${next.title}", ToastCenter.Tone.NEUTRAL, 1.4)
                    }
                    .padding(horizontal = if (tall) max(8f, 10f * scale).dp else max(5f, 7f * scale).dp)
                    .testTag("ribbon-mode-pill")
                    .semantics {
                        contentDescription = "Ribbon mode ${controller.mode.title}"
                        role = Role.Button
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(max(4f, 5f * scale).dp, Alignment.CenterHorizontally),
            ) {
                Box(
                    Modifier
                        .size(dotSize.dp)
                        .clip(CircleShape)
                        .background(if (controller.mode == RibbonMode.SPICE) Palette.sheetAccent else glowAccent),
                )
                BasicText(
                    controller.mode.badge,
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(fontSize),
                        letterSpacing = dsp(fontSize * 0.06f),
                        color = theme.keyText.color,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(minFontSize), maxFontSize = dsp(fontSize)),
                )
            }

            // CS-80 Relative-Zero toggle pill (only shown when PITCH ribbon mode is active)
            if (controller.mode == RibbonMode.PITCH) {
                val relActive = controller.pitchRelativeMode
                val relCorner = RoundedCornerShape(50)
                Box(
                    Modifier
                        .fillMaxHeight()
                        .clip(relCorner)
                        .background(if (relActive) glowAccent.copy(alpha = 0.24f) else theme.key.color.copy(alpha = 0.72f))
                        .border(1.dp, if (relActive) glowAccent else theme.hi.color.copy(alpha = 0.28f), relCorner)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            val on = controller.togglePitchRelativeMode()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            feed?.toast?.show(if (on) "Ribbon: CS-80 Relative-Zero" else "Ribbon: Absolute Pitch", ToastCenter.Tone.NEUTRAL, 1.4)
                        }
                        .padding(horizontal = max(5f, 7f * scale).dp)
                        .testTag("ribbon-rel-toggle"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (relActive) "REL" else "ABS",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(minFontSize),
                            color = if (relActive) glowAccent else theme.keyText.color.copy(alpha = 0.80f),
                        ),
                        maxLines = 1,
                    )
                }
            }

            // 2. Interactive horizontal touch ribbon track (multi-pointer safe: tracks only its own pointer id)
            val activeMode = controller.mode
            val trackCorner = RoundedCornerShape(max(5f, 7f * scale).dp)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(trackCorner)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .border(
                        1.dp,
                        if (controller.isDragging) glowAccent.copy(alpha = 0.62f) else theme.hi.color.copy(alpha = 0.16f),
                        trackCorner,
                    )
                    .testTag("ribbon-track")
                    .semantics { contentDescription = "${activeMode.title} touch ribbon" }
                    .pointerInput(activeMode, feed, controller) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val trackPadPx = min(size.width * 0.03f, max(3f, size.height * 0.22f))
                            var prevCenterSnap = controller.pitchSigned == 0
                            var prevEdge = -1
                            try {
                                val initX = RibbonStripSpec.xToNormalized(down.position.x, size.width.toFloat(), trackPadPx)
                                val initY = RibbonStripSpec.yToNormalized(down.position.y, size.height.toFloat(), 2f)
                                controller.beginDrag(initX)
                                if (activeMode == RibbonMode.PITCH) {
                                    scope.launch { pitchAnim.snapTo(if (controller.pitchRelativeMode) 0.5f else initX) }
                                } else if (activeMode == RibbonMode.MOD) {
                                    ui?.externalModNorm = initX
                                    scope.launch { modAnim.snapTo(initX) }
                                }
                                controller.applyDrag(initX, initY, channel = activeChannel) { feed?.midiToFirmware(it) }
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    c.consume()
                                    val nx = RibbonStripSpec.xToNormalized(c.position.x, size.width.toFloat(), trackPadPx)
                                    val ny = RibbonStripSpec.yToNormalized(c.position.y, size.height.toFloat(), 2f)
                                    if (activeMode == RibbonMode.PITCH) {
                                        val dispX = RibbonStripSpec.signedPitchToNormalized(controller.pitchSigned)
                                        scope.launch { pitchAnim.snapTo(if (controller.pitchRelativeMode) dispX else nx) }
                                    } else if (activeMode == RibbonMode.MOD) {
                                        ui?.externalModNorm = nx
                                        scope.launch { modAnim.snapTo(nx) }
                                    }
                                    controller.applyDrag(nx, ny, channel = activeChannel) { feed?.midiToFirmware(it) }

                                    if (activeMode == RibbonMode.PITCH) {
                                        val nowCenter = controller.pitchSigned == 0
                                        if (nowCenter && !prevCenterSnap) {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                        prevCenterSnap = nowCenter
                                    } else {
                                        val v7 = when (activeMode) {
                                            RibbonMode.MOD -> controller.modCc1
                                            RibbonMode.SPICE -> controller.spiceCc16
                                            RibbonMode.XYZ -> controller.xyzXCc74
                                            RibbonMode.PITCH -> 64
                                        }
                                        val edge = if (v7 == 0 || v7 == 127) v7 else -1
                                        if (edge != -1 && edge != prevEdge) {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                        prevEdge = edge
                                    }
                                }
                            } finally {
                                if (activeMode == RibbonMode.PITCH) {
                                    val startNorm = RibbonStripSpec.signedPitchToNormalized(controller.pitchSigned)
                                    controller.isDragging = false
                                    scope.launch {
                                        try {
                                            pitchAnim.snapTo(startNorm)
                                            pitchAnim.animateTo(
                                                targetValue = 0.5f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.65f,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                            ) {
                                                val s = RibbonStripSpec.normalizedToSignedPitch(value)
                                                if (s != controller.pitchSigned) {
                                                    controller.pitchSigned = s
                                                    feed?.midiToFirmware(RibbonStripSpec.pitchBendBytes(s, channel = activeChannel))
                                                }
                                            }
                                        } finally {
                                            pitchAnim.snapTo(0.5f)
                                            controller.releaseDrag(channel = activeChannel) { feed?.midiToFirmware(it) }
                                        }
                                    }
                                } else {
                                    controller.releaseDrag(channel = activeChannel) { feed?.midiToFirmware(it) }
                                }
                            }
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val xNorm = when (activeMode) {
                        RibbonMode.PITCH -> pitchAnim.value
                        RibbonMode.MOD -> if (controller.isDragging) controller.currentNormalizedX() else modAnim.value
                        else -> controller.currentNormalizedX()
                    }
                    val zNorm = controller.currentNormalizedZ()
                    val extActive = (activeMode == RibbonMode.PITCH && controller.pitchSigned != 0) ||
                        (activeMode == RibbonMode.MOD && controller.modCc1 > 0)
                    drawRibbonTrack(
                        mode = activeMode,
                        xNorm = xNorm,
                        zNorm = zNorm,
                        active = controller.isDragging || extActive,
                        glowAccent = glowAccent,
                        ledAccent = ledAccent,
                        labelColor = theme.label.color,
                    )
                }
            }

            // 3. LED cursor readout badge (tap in XYZ mode toggles Channel Aftertouch Z-axis)
            Box(
                Modifier
                    .fillMaxHeight()
                    .widthIn(min = readoutMinW.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(
                        1.dp,
                        if (activeMode == RibbonMode.XYZ && controller.xyzAftertouchEnabled) {
                            glowAccent.copy(alpha = 0.60f)
                        } else {
                            theme.label.color.copy(alpha = 0.18f)
                        },
                        RoundedCornerShape(50),
                    )
                    .then(
                        if (activeMode == RibbonMode.XYZ) {
                            Modifier.clickable(remember { MutableInteractionSource() }, null) {
                                val at = controller.toggleXyzAftertouch()
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                feed?.toast?.show(
                                    if (at) "XYZ Z-Axis: CC 71 + Aftertouch" else "XYZ Z-Axis: CC 71 Resonance",
                                    ToastCenter.Tone.NEUTRAL,
                                    1.5,
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = if (tall) max(8f, 10f * scale).dp else max(5f, 7f * scale).dp)
                    .testTag("ribbon-readout"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    controller.readoutText(),
                    style = TextStyle(
                        fontFamily = RfmFonts.mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(fontSize * 0.90f),
                        color = if (controller.isDragging) glowAccent else ledAccent,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(minFontSize * 0.9f), maxFontSize = dsp(fontSize * 0.95f)),
                )
            }

            // 4. MiniFreak-inspired DICE tap pill (SPICE mode: tap = Mutate, long-press = Undo)
            if (activeMode == RibbonMode.SPICE) {
                val diceCorner = RoundedCornerShape(50)
                val diceBg = if (diceFlash) {
                    lerp(theme.key.color, Palette.sheetAccent, 0.72f)
                } else {
                    lerp(theme.key.color, Palette.sheetAccent, 0.26f)
                }
                Box(
                    Modifier
                        .fillMaxHeight()
                        .widthIn(min = diceMinW.dp)
                        .clip(diceCorner)
                        .background(diceBg)
                        .border(
                            1.2.dp,
                            if (diceFlash) Palette.sheetAccent else Palette.sheetAccent.copy(alpha = 0.68f),
                            diceCorner,
                        )
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                diceFlash = true
                                controller.triggerDiceTap { feed?.sysexToFirmware(it) == true }
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            },
                            onLongClick = {
                                diceFlash = true
                                controller.triggerDiceUndo { feed?.sysexToFirmware(it) == true }
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                feed?.toast?.show("Dice Undo", ToastCenter.Tone.NEUTRAL, 1.4)
                            },
                        )
                        .padding(horizontal = if (tall) max(8f, 10f * scale).dp else max(6f, 8f * scale).dp)
                        .testTag("ribbon-dice-pill")
                        .semantics {
                            contentDescription = "Dice mutate, long press undo"
                            role = Role.Button
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "DICE",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(fontSize),
                            letterSpacing = dsp(fontSize * 0.06f),
                            color = if (diceFlash) Palette.sheetBackground else ledAccent,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(minFontSize), maxFontSize = dsp(fontSize)),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawRibbonTrack(
    mode: RibbonMode,
    xNorm: Float,
    zNorm: Float,
    active: Boolean,
    glowAccent: Color,
    ledAccent: Color,
    labelColor: Color,
) {
    val w = size.width
    val h = size.height
    if (w < 8f || h < 6f) return

    val padX = min(w * 0.03f, max(3f * density, h * 0.22f))
    val usableW = max(4f, w - 2f * padX)
    val cx = padX + xNorm.coerceIn(0f, 1f) * usableW
    val midX = padX + 0.5f * usableW

    // Groove ticks (25%, 50%, 75%)
    for (frac in floatArrayOf(0.25f, 0.5f, 0.75f)) {
        val tx = padX + frac * usableW
        val isCenter = frac == 0.5f
        val tickH = if (isCenter && mode == RibbonMode.PITCH) h * 0.84f else h * 0.50f
        drawLine(
            color = labelColor.copy(alpha = if (isCenter && mode == RibbonMode.PITCH) 0.64f else 0.24f),
            start = Offset(tx, (h - tickH) * 0.5f),
            end = Offset(tx, (h + tickH) * 0.5f),
            strokeWidth = if (isCenter && mode == RibbonMode.PITCH) 1.75f * density else 1.1f * density,
        )
    }

    when (mode) {
        RibbonMode.PITCH -> {
            val barLeft = min(midX, cx)
            val barRight = max(midX, cx)
            val barW = barRight - barLeft
            val barH = max(4f * density, h * 0.44f)
            val barY = (h - barH) * 0.5f
            if (barW > 1f) {
                drawRoundRect(
                    color = glowAccent.copy(alpha = if (active) 0.40f else 0.26f),
                    topLeft = Offset(barLeft, barY - 2.5f * density),
                    size = Size(barW, barH + 5f * density),
                    cornerRadius = CornerRadius(barH * 0.5f),
                )
                drawRoundRect(
                    color = glowAccent.copy(alpha = if (active) 0.92f else 0.70f),
                    topLeft = Offset(barLeft, barY),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barH * 0.5f),
                )
            }
            // Taller glow cursor bar
            val thumbW = max(4f * density, min(10f * density, h * 0.24f))
            val thumbH = h * 0.88f
            val thumbTop = (h - thumbH) * 0.5f
            drawRoundRect(
                color = glowAccent.copy(alpha = if (active) 0.52f else 0.30f),
                topLeft = Offset(cx - thumbW * 0.5f - 2f * density, thumbTop - 1f * density),
                size = Size(thumbW + 4f * density, thumbH + 2f * density),
                cornerRadius = CornerRadius(thumbW * 0.6f),
            )
            drawRoundRect(
                color = if (abs(xNorm - 0.5f) <= RibbonStripSpec.DEFAULT_CENTER_DEADZONE) ledAccent else Color.White,
                topLeft = Offset(cx - thumbW * 0.5f, thumbTop),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW * 0.5f),
            )
        }

        RibbonMode.MOD -> {
            val fillW = max(0f, cx - padX)
            val barH = max(4f * density, h * 0.48f)
            val barY = (h - barH) * 0.5f
            if (fillW > 1f) {
                drawRoundRect(
                    color = glowAccent.copy(alpha = if (active) 0.36f else 0.22f),
                    topLeft = Offset(padX, barY - 2.5f * density),
                    size = Size(fillW, barH + 5f * density),
                    cornerRadius = CornerRadius(barH * 0.5f),
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(glowAccent.copy(alpha = 0.50f), glowAccent.copy(alpha = 0.95f)),
                        startX = padX,
                        endX = cx,
                    ),
                    topLeft = Offset(padX, barY),
                    size = Size(fillW, barH),
                    cornerRadius = CornerRadius(barH * 0.5f),
                )
            }
            val thumbW = max(4f * density, min(9f * density, h * 0.22f))
            val thumbH = h * 0.88f
            val thumbTop = (h - thumbH) * 0.5f
            drawRoundRect(
                color = glowAccent.copy(alpha = if (active) 0.52f else 0.30f),
                topLeft = Offset(cx - thumbW * 0.5f - 2f * density, thumbTop - 1f * density),
                size = Size(thumbW + 4f * density, thumbH + 2f * density),
                cornerRadius = CornerRadius(thumbW * 0.6f),
            )
            drawRoundRect(
                color = if (active) Color.White else ledAccent,
                topLeft = Offset(cx - thumbW * 0.5f, thumbTop),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW * 0.5f),
            )
        }

        RibbonMode.XYZ -> {
            val z = zNorm.coerceIn(0f, 1f)
            val cy = (h - 2f * density) * (1f - z) + 1f * density
            // Vertical Z glow fill from bottom
            val zFillH = max(2f, h - cy)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(glowAccent.copy(alpha = if (active) 0.48f else 0.30f), glowAccent.copy(alpha = 0.10f)),
                    startY = cy,
                    endY = h,
                ),
                topLeft = Offset(padX, cy),
                size = Size(usableW, zFillH),
            )
            // Crosshair lines
            drawLine(
                color = glowAccent.copy(alpha = 0.56f),
                start = Offset(padX, cy),
                end = Offset(padX + usableW, cy),
                strokeWidth = 1.4f * density,
            )
            drawLine(
                color = glowAccent.copy(alpha = 0.56f),
                start = Offset(cx, 2f * density),
                end = Offset(cx, h - 2f * density),
                strokeWidth = 1.4f * density,
            )
            // Dual-axis orb
            val orbR = max(4f * density, min(h * 0.36f, (0.22f + 0.16f * z) * h))
            drawCircle(
                color = glowAccent.copy(alpha = if (active) 0.50f else 0.32f),
                radius = orbR * 1.75f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = if (active) Color.White else ledAccent,
                radius = orbR * 0.78f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = glowAccent,
                radius = orbR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f * density),
            )
        }

        RibbonMode.SPICE -> {
            val spiceColor = lerp(glowAccent, Palette.sheetAccent, 0.55f)
            val segCount = 16
            val segGap = 2.5f * density
            val segW = max(2f, (usableW - segGap * (segCount - 1)) / segCount)
            val segH = max(5f, h * 0.56f)
            val segY = (h - segH) * 0.5f
            val activeLevel = xNorm.coerceIn(0f, 1f)
            for (i in 0 until segCount) {
                val thresh = (i + 0.35f) / segCount
                val lit = activeLevel >= thresh
                val sx = padX + i * (segW + segGap)
                drawRoundRect(
                    color = if (lit) {
                        lerp(spiceColor, ledAccent, i.toFloat() / (segCount - 1).coerceAtLeast(1) * 0.45f)
                            .copy(alpha = if (active) 0.96f else 0.82f)
                    } else {
                        labelColor.copy(alpha = 0.16f)
                    },
                    topLeft = Offset(sx, segY),
                    size = Size(segW, segH),
                    cornerRadius = CornerRadius(2f * density),
                )
            }
            val thumbW = max(4f * density, min(9f * density, h * 0.22f))
            val thumbH = h * 0.88f
            val thumbTop = (h - thumbH) * 0.5f
            drawRoundRect(
                color = Palette.sheetAccent.copy(alpha = if (active) 0.52f else 0.32f),
                topLeft = Offset(cx - thumbW * 0.5f - 2f * density, thumbTop - 1f * density),
                size = Size(thumbW + 4f * density, thumbH + 2f * density),
                cornerRadius = CornerRadius(thumbW * 0.6f),
            )
            drawRoundRect(
                color = if (active) Color.White else Palette.sheetAccent,
                topLeft = Offset(cx - thumbW * 0.5f, thumbTop),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW * 0.5f),
            )
        }
    }
}
