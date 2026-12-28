// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Dedicated Workstation XYZ 3D Performance Surface:
//   - Multi-touch luminous 2D XY+Z Vector/Chaos pad with crisp crosshair reticle & trail ripples
//   - 9 selectable targets: VECTOR, GRIDS, WAYPNTS (op 108 >=12ms throttle), MOSAIC, CC 85-88 (+HOLD CC88), MPE/AT, TONNETZ, BOIDS, PLATE-2D
//   - Capacitive Z-axis calibration (AUTO pressure-or-area fallback, AREA, PRESSURE, PINCH 2-finger spread) + Hold latch
package com.quixotic7.remotefm1.ui.faceplate

import android.content.SharedPreferences
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalDensity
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
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Ten selectable performance targets for [Xyz3dPadView]. */
enum class Xyz3dTarget(
    val raw: String,
    val pillLabel: String,
    val title: String,
    val xLabel: String,
    val yLabel: String,
    val zLabel: String,
    val accentHex: String,
) {
    VECTOR("vector", "VECTOR", "Vector XY+Z", "VEC X CC85", "VEC Y CC86", "DRV Z CC87", "#38BDF8"),
    GRIDS("grids", "GRIDS", "Grids Chaos/Fill", "CHAOS CC16", "DENS CC17", "FILL CC18", "#22C55E"),
    WAYPNTS("waypnts", "WAYPNTS", "Waypoints Morph", "WP X", "WP Y", "DEPTH CC87", "#F59E0B"),
    MOSAIC("mosaic", "MOSAIC", "Mosaic Grain/Pitch", "GRAIN CC85", "PITCH CC86", "DENS CC87", "#A855F7"),
    CC_MATRIX("cc85_88", "CC 85-88", "CC 85-88 Matrix", "X CC85", "Y CC86", "Z CC87", "#2DD4BF"),
    MPE_AT("mpe_at", "MPE / AT", "MPE / Aftertouch", "PITCH PB", "TIMB CC74", "AT 0xD0", "#EC4899"),
    TONNETZ("tonnetz", "TONNETZ", "Tonnetz Lattice", "ROOT PC", "RULE 0-5", "VOIC Z", "#F43F5E"),
    BOIDS("boids", "BOIDS", "Boids 3D Flock", "ATTR X", "ATTR Y", "ATTR Z", "#06B6D4"),
    PLATE_2D("plate_2d", "PLATE-2D", "Plate-2D Membrane", "STIFF P_E1", "DAMP P_E2", "MAT P_E0", "#EAB308"),
    SUPER_MORPH("super", "SUPER", "Super Knob Morph", "VEC X CC85", "CUT Y CC74", "DRV Z CC87", "#FB7185");

    val accentRgb: Rgb get() = Rgb.hex(accentHex)!!

    fun next(): Xyz3dTarget = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(raw: String?): Xyz3dTarget =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: VECTOR
    }
}

/** Capacitive Z-axis calibration source for [Xyz3dPadView]. */
enum class XyzZSource(val raw: String, val badge: String, val label: String) {
    SLIDER("slider", "Z:BAR", "Right Vertical Slider"),
    AUTO("auto", "Z:AUTO", "Auto (Pressure / Area)"),
    AREA("area", "Z:AREA", "Contact Area"),
    PRESSURE("pressure", "Z:PRES", "Touch Pressure"),
    PINCH("pinch", "Z:PINCH", "2-Finger Spread");

    fun next(): XyzZSource = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(raw: String?): XyzZSource =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: SLIDER
    }
}

/** Pure-Kotlin specification, Z calibration math, and MIDI/SysEx encoders for [Xyz3dPadView]. */
object Xyz3dPadSpec {
    const val CC_VECTOR_X = 85
    const val CC_VECTOR_Y = 86
    const val CC_VECTOR_Z = 87
    const val CC_HOLD = 88

    const val CC_GRIDS_X = 16
    const val CC_GRIDS_Y = 17
    const val CC_GRIDS_Z = 18

    const val CC_MPE_TIMBRE = 74

    const val SYSEX_OP_WAYPOINTS = 108
    const val WP_ACT_SET_XY = 1
    const val WAYPOINTS_THROTTLE_MS = 12L

    const val DEFAULT_Z_SMOOTH_ALPHA = 0.28f
    const val PRESSURE_DYNAMIC_MIN = 0.001f
    const val PRESSURE_DYNAMIC_MAX = 0.99f
    const val DEFAULT_AREA_FALLBACK = 0.35f

    /**
     * Returns true when [pressure] carries genuine dynamic range (`> 0.001f`, `< 0.99f`, and `!= 1.0f`),
     * distinguishing force-capable digitizers from flat capacitive screens that report constant `1.0f` or `0.0f`.
     */
    fun isDynamicPressure(pressure: Float): Boolean =
        pressure.isFinite() &&
            pressure > PRESSURE_DYNAMIC_MIN &&
            pressure < PRESSURE_DYNAMIC_MAX &&
            pressure != 1.0f

    /**
     * Normalizes finger contact area into `0f..1f` from Android `MotionEvent.getSize()` and `MotionEvent.getTouchMajor()`.
     * Prefers density-compensated `touchMajorPx` (`10..46 dp`) when present, blending with `size` (`0.02..0.24`).
     */
    fun normalizeContactArea(size: Float, touchMajorPx: Float, density: Float = 1f): Float {
        val hasMajor = touchMajorPx.isFinite() && touchMajorPx > 1.0f
        val hasSize = size.isFinite() && size > 0.001f
        val majorNorm = if (hasMajor) {
            val safeDensity = max(0.5f, if (density.isFinite()) density else 1f)
            val majorDp = touchMajorPx / safeDensity
            ((majorDp - 10f) / 36f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val sizeNorm = if (hasSize) {
            ((size - 0.02f) / 0.22f).coerceIn(0f, 1f)
        } else {
            0f
        }
        return when {
            hasMajor && hasSize -> (0.65f * majorNorm + 0.35f * sizeNorm).coerceIn(0f, 1f)
            hasMajor -> majorNorm
            hasSize -> sizeNorm
            else -> DEFAULT_AREA_FALLBACK
        }
    }

    /** Normalizes 2-finger Euclidean distance inside a pad of `(padW, padH)` into `0f..1f`. */
    fun normalizePinchSpread(
        p1x: Float,
        p1y: Float,
        p2x: Float,
        p2y: Float,
        padW: Float,
        padH: Float,
    ): Float {
        val w = max(1f, padW)
        val h = max(1f, padH)
        val dist = hypot(p2x - p1x, p2y - p1y)
        val minSpan = max(16f, min(w, h) * 0.12f)
        val maxSpan = max(minSpan + 24f, hypot(w, h) * 0.52f)
        return ((dist - minSpan) / (maxSpan - minSpan)).coerceIn(0f, 1f)
    }

    /** Resolves raw un-smoothed Z depth `0f..1f` according to [source]. */
    fun resolveRawZ(
        source: XyzZSource,
        pressure: Float,
        size: Float,
        touchMajorPx: Float,
        density: Float = 1f,
        pinchNorm: Float? = null,
        prevZ: Float = 0.5f,
    ): Float = when (source) {
        XyzZSource.AUTO -> {
            if (isDynamicPressure(pressure)) {
                pressure.coerceIn(0f, 1f)
            } else {
                normalizeContactArea(size, touchMajorPx, density)
            }
        }
        XyzZSource.AREA -> normalizeContactArea(size, touchMajorPx, density)
        XyzZSource.PRESSURE -> if (pressure.isFinite()) pressure.coerceIn(0f, 1f) else 0f
        XyzZSource.PINCH -> (pinchNorm ?: prevZ).coerceIn(0f, 1f)
        XyzZSource.SLIDER -> prevZ.coerceIn(0f, 1f)
    }

    /** Exponential smoothing filter `prev + alpha * (raw - prev)` clamped to `0f..1f`. */
    fun smoothZ(prevZ: Float, rawZ: Float, alpha: Float = DEFAULT_Z_SMOOTH_ALPHA): Float {
        val a = alpha.coerceIn(0.01f, 1f)
        val p = if (prevZ.isFinite()) prevZ.coerceIn(0f, 1f) else 0f
        val r = if (rawZ.isFinite()) rawZ.coerceIn(0f, 1f) else p
        return (p + a * (r - p)).coerceIn(0f, 1f)
    }

    /** Combines [resolveRawZ] and [smoothZ] in one pure-Kotlin step. */
    fun calibrateZ(
        source: XyzZSource,
        pressure: Float,
        size: Float,
        touchMajorPx: Float,
        density: Float = 1f,
        pinchNorm: Float? = null,
        prevZ: Float = 0.5f,
        alpha: Float = DEFAULT_Z_SMOOTH_ALPHA,
    ): Float {
        val raw = resolveRawZ(source, pressure, size, touchMajorPx, density, pinchNorm, prevZ)
        return smoothZ(prevZ, raw, alpha)
    }

    fun normalizedToCc7(norm: Float): Int =
        (norm.coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)

    fun ccBytes(cc: Int, value7: Int, channel: Int): ByteArray {
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf(
            (0xB0 or ch).toByte(),
            cc.coerceIn(0, 127).toByte(),
            value7.coerceIn(0, 127).toByte(),
        )
    }

    fun channelAftertouchBytes(pressure7: Int, channel: Int): ByteArray {
        val ch = channel.coerceIn(0, 15)
        return byteArrayOf((0xD0 or ch).toByte(), pressure7.coerceIn(0, 127).toByte())
    }

    fun pitchBendBytes(xNorm: Float, channel: Int): ByteArray {
        val signed = RibbonStripSpec.normalizedToSignedPitch(xNorm)
        return RibbonStripSpec.pitchBendBytes(signed, channel.coerceIn(0, 15))
    }

    /** Encodes `ED_CRV op 108` `WP_ACT_SET_XY` bilinear morph frame for track `trk` (`0..3`). */
    fun waypointsSetXySysEx(trk: Int, x7: Int, y7: Int): ByteArray = byteArrayOf(
        WorkstationSysEx.SYSEX_START,
        WorkstationSysEx.ID_NON_COMMERCIAL,
        WorkstationSysEx.HDR_F,
        WorkstationSysEx.HDR_L,
        WorkstationSysEx.CMD_C,
        SYSEX_OP_WAYPOINTS.toByte(),
        WP_ACT_SET_XY.toByte(),
        trk.coerceIn(0, 7).toByte(),
        x7.coerceIn(0, 127).toByte(),
        y7.coerceIn(0, 127).toByte(),
        1.toByte(),
        WorkstationSysEx.SYSEX_END,
    )

    /** Encodes Hold latch toggle CC 88 (`127` when ON, `0` when OFF) on [channel]. */
    fun holdCcBytes(latched: Boolean, channel: Int): ByteArray =
        ccBytes(CC_HOLD, if (latched) 127 else 0, channel)
}

/** Pure-Kotlin layout & hit-testing geometry for the dedicated XYZ 3D Pad surface. */
class Xyz3dPadGeometry(val size: PSize) {
    val pad: Float
    val gap: Float
    val cornerRadius: Float
    val headerRect: PRect
    val padRect: PRect
    val zMeterRect: PRect

    init {
        val w = max(80f, size.w)
        val h = max(60f, size.h)
        pad = max(4f, min(8f, min(w, h) * 0.03f))
        gap = max(4f, min(8f, min(w, h) * 0.025f))
        cornerRadius = max(6f, min(12f, min(w, h) * 0.045f))

        val headerH = (h * 0.17f).coerceIn(24f, 36f)
        headerRect = PRect(pad, pad, max(40f, w - 2f * pad), headerH)

        val zMeterW = (w * 0.085f).coerceIn(36f, 48f)
        val bodyY = headerRect.maxY + gap
        val bodyH = max(32f, h - bodyY - pad)
        val padW = max(40f, w - 2f * pad - zMeterW - gap)
        padRect = PRect(pad, bodyY, padW, bodyH)
        zMeterRect = PRect(padRect.maxX + gap, bodyY, zMeterW, bodyH)
    }

    /** Maps local pixel X inside [padRect] to normalized `0f..1f` (left..right). */
    fun xToNorm(px: Float): Float {
        val inset = min(10f, padRect.w * 0.04f)
        val usable = max(1f, padRect.w - 2f * inset)
        return ((px - inset) / usable).coerceIn(0f, 1f)
    }

    /** Maps local pixel Y inside [padRect] to normalized `0f..1f` (bottom..top). */
    fun yToNorm(py: Float): Float {
        val inset = min(10f, padRect.h * 0.05f)
        val usable = max(1f, padRect.h - 2f * inset)
        return (1f - (py - inset) / usable).coerceIn(0f, 1f)
    }
}

/**
 * Pure-Kotlin / Compose-observable controller state for [Xyz3dPadView].
 * Tracks target preset, Z calibration mode, Hold latch, active XY+Z values, and rate-limited `op 108` SysEx emission.
 */
class Xyz3dControllerState(
    initialTarget: Xyz3dTarget = Xyz3dTarget.VECTOR,
    initialZSource: XyzZSource = XyzZSource.SLIDER,
) {
    var target by mutableStateOf(initialTarget)
    var zSource by mutableStateOf(initialZSource)
    var holdEnabled by mutableStateOf(false)
    var orbitEnabled by mutableStateOf(false)
    var orbitAngleRad by mutableFloatStateOf(0f)
    var xNorm by mutableFloatStateOf(0.5f)
    var yNorm by mutableFloatStateOf(0.5f)
    var zNorm by mutableFloatStateOf(0.0f)
    var isDragging by mutableStateOf(false)

    private var lastSentX7 = -1
    private var lastSentY7 = -1
    private var lastSentZ7 = -1
    private var lastSentPitch14 = -1
    private var lastWaypointsSysExMs = Long.MIN_VALUE
    private var lastSentWpX7 = -1
    private var lastSentWpY7 = -1
    private var lastSentWpZ7 = -1
    private var hasPendingWp = false
    private var pendingWpX7 = 64
    private var pendingWpY7 = 64
    private var pendingWpZ7 = 0

    fun selectTarget(next: Xyz3dTarget) {
        if (target != next) {
            target = next
            resetDedupCache()
        }
    }

    fun cycleZSource(): XyzZSource {
        val next = zSource.next()
        zSource = next
        return next
    }

    fun selectZSource(next: XyzZSource) {
        zSource = next
    }

    fun toggleHold(
        activePart: Int,
        sendMidi: (ByteArray) -> Unit,
    ): Boolean {
        val ch = activePart.coerceIn(0, 7)
        holdEnabled = !holdEnabled
        if (target == Xyz3dTarget.CC_MATRIX) {
            sendMidi(Xyz3dPadSpec.holdCcBytes(holdEnabled, ch))
        }
        if (!holdEnabled && !isDragging && target == Xyz3dTarget.MPE_AT) {
            xNorm = 0.5f
            zNorm = 0f
            sendMidi(Xyz3dPadSpec.pitchBendBytes(0.5f, ch))
            sendMidi(Xyz3dPadSpec.channelAftertouchBytes(0, ch))
            lastSentPitch14 = RibbonStripSpec.PITCH_14_CENTER
            lastSentZ7 = 0
        }
        return holdEnabled
    }

    /** Applies a normalized `(nextX, nextY, nextZ)` gesture on [activePart] (`0..7`), throttling SysEx `>= 12 ms`. */
    fun applyPoint(
        nextX: Float,
        nextY: Float,
        nextZ: Float,
        activePart: Int,
        nowMs: Long,
        sendMidi: (ByteArray) -> Unit,
        sendSysEx: (ByteArray) -> Boolean,
        fromOrbit: Boolean = false,
    ) {
        val ch = activePart.coerceIn(0, 7)
        val cx = nextX.coerceIn(0f, 1f)
        val cy = nextY.coerceIn(0f, 1f)
        val cz = nextZ.coerceIn(0f, 1f)
        if (!fromOrbit) isDragging = true
        xNorm = cx
        yNorm = cy
        zNorm = cz

        val x7 = Xyz3dPadSpec.normalizedToCc7(cx)
        val y7 = Xyz3dPadSpec.normalizedToCc7(cy)
        val z7 = Xyz3dPadSpec.normalizedToCc7(cz)

        when (target) {
            Xyz3dTarget.VECTOR, Xyz3dTarget.MOSAIC, Xyz3dTarget.CC_MATRIX -> {
                if (x7 != lastSentX7) {
                    lastSentX7 = x7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_X, x7, ch))
                }
                if (y7 != lastSentY7) {
                    lastSentY7 = y7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Y, y7, ch))
                }
                if (z7 != lastSentZ7) {
                    lastSentZ7 = z7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, z7, ch))
                }
            }
            Xyz3dTarget.SUPER_MORPH -> {
                if (x7 != lastSentX7) {
                    lastSentX7 = x7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_X, x7, ch))
                }
                if (y7 != lastSentY7) {
                    lastSentY7 = y7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_MPE_TIMBRE, y7, ch))
                }
                if (z7 != lastSentZ7) {
                    lastSentZ7 = z7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, z7, ch))
                }
            }
            Xyz3dTarget.GRIDS -> {
                // v5.46 fix: steer GEN LAB Grids via ED_CRV op 87 ns=2 instead of CC 16..18 (which hijacked EN_K1..K3!)
                if (x7 != lastSentWpX7 || y7 != lastSentWpY7 || z7 != lastSentWpZ7) {
                    val elapsed = if (lastWaypointsSysExMs == Long.MIN_VALUE) {
                        Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS
                    } else {
                        nowMs - lastWaypointsSysExMs
                    }
                    if (elapsed >= Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS) {
                        lastWaypointsSysExMs = nowMs
                        lastSentWpX7 = x7
                        lastSentWpY7 = y7
                        lastSentWpZ7 = z7
                        hasPendingWp = false
                        sendSysEx(WorkstationSysEx.genLabXyzSteer(ch, modeSel = 2, x7 = x7, y7 = y7, z7 = z7))
                    } else {
                        pendingWpX7 = x7
                        pendingWpY7 = y7
                        pendingWpZ7 = z7
                        hasPendingWp = true
                    }
                }
            }
            Xyz3dTarget.WAYPNTS -> {
                if (x7 != lastSentWpX7 || y7 != lastSentWpY7) {
                    val elapsed = if (lastWaypointsSysExMs == Long.MIN_VALUE) {
                        Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS
                    } else {
                        nowMs - lastWaypointsSysExMs
                    }
                    if (elapsed >= Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS) {
                        lastWaypointsSysExMs = nowMs
                        lastSentWpX7 = x7
                        lastSentWpY7 = y7
                        hasPendingWp = false
                        sendSysEx(Xyz3dPadSpec.waypointsSetXySysEx(ch, x7, y7))
                    } else {
                        pendingWpX7 = x7
                        pendingWpY7 = y7
                        hasPendingWp = true
                    }
                }
                if (z7 != lastSentZ7) {
                    lastSentZ7 = z7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, z7, ch))
                }
            }
            Xyz3dTarget.MPE_AT -> {
                val signedPitch = RibbonStripSpec.normalizedToSignedPitch(cx)
                val pitch14 = RibbonStripSpec.signedPitchToPitch14(signedPitch)
                if (pitch14 != lastSentPitch14) {
                    lastSentPitch14 = pitch14
                    sendMidi(RibbonStripSpec.pitchBendBytes(signedPitch, ch))
                }
                if (y7 != lastSentY7) {
                    lastSentY7 = y7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_MPE_TIMBRE, y7, ch))
                }
                if (z7 != lastSentZ7) {
                    lastSentZ7 = z7
                    sendMidi(Xyz3dPadSpec.channelAftertouchBytes(z7, ch))
                }
            }
            Xyz3dTarget.TONNETZ -> {
                val root = (cx * 11.99f).toInt().coerceIn(0, 11)
                val rule = (cy * 5.99f).toInt().coerceIn(0, 5)
                val voicing = (cz * 3.99f).toInt().coerceIn(0, 3)
                if (root != lastSentWpX7 || rule != lastSentWpY7 || voicing != lastSentWpZ7) {
                    val elapsed = if (lastWaypointsSysExMs == Long.MIN_VALUE) {
                        Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS
                    } else {
                        nowMs - lastWaypointsSysExMs
                    }
                    if (elapsed >= Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS) {
                        lastWaypointsSysExMs = nowMs
                        lastSentWpX7 = root
                        lastSentWpY7 = rule
                        lastSentWpZ7 = voicing
                        hasPendingWp = false
                        sendSysEx(WorkstationSysEx.genLabXyzSteer(ch, modeSel = 1, x7 = root, y7 = rule, z7 = voicing))
                    } else {
                        pendingWpX7 = root
                        pendingWpY7 = rule
                        pendingWpZ7 = voicing
                        hasPendingWp = true
                    }
                }
            }
            Xyz3dTarget.BOIDS -> {
                if (x7 != lastSentWpX7 || y7 != lastSentWpY7 || z7 != lastSentWpZ7) {
                    val elapsed = if (lastWaypointsSysExMs == Long.MIN_VALUE) {
                        Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS
                    } else {
                        nowMs - lastWaypointsSysExMs
                    }
                    if (elapsed >= Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS) {
                        lastWaypointsSysExMs = nowMs
                        lastSentWpX7 = x7
                        lastSentWpY7 = y7
                        lastSentWpZ7 = z7
                        hasPendingWp = false
                        sendSysEx(WorkstationSysEx.genLabXyzSteer(ch, modeSel = 0, x7 = x7, y7 = y7, z7 = z7))
                    } else {
                        pendingWpX7 = x7
                        pendingWpY7 = y7
                        pendingWpZ7 = z7
                        hasPendingWp = true
                    }
                }
            }
            Xyz3dTarget.PLATE_2D -> {
                // v5.46 fix: route PLATE-2D non-destructively via ul_xyz_cfg (CC 85/86/87) instead of overwriting P_E0..E2!
                if (x7 != lastSentX7) {
                    lastSentX7 = x7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_X, x7, ch))
                }
                if (y7 != lastSentY7) {
                    lastSentY7 = y7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Y, y7, ch))
                }
                if (z7 != lastSentZ7) {
                    lastSentZ7 = z7
                    sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, z7, ch))
                }
            }
        }
    }

    /** Ends the current touch gesture; honors [holdEnabled] and resets `MPE_AT` pitch/aftertouch when unheld. */
    fun releaseTouch(
        activePart: Int,
        nowMs: Long,
        sendMidi: (ByteArray) -> Unit,
        sendSysEx: (ByteArray) -> Boolean,
    ) {
        val ch = activePart.coerceIn(0, 7)
        isDragging = false
        if (hasPendingWp && (target == Xyz3dTarget.WAYPNTS || target == Xyz3dTarget.TONNETZ || target == Xyz3dTarget.BOIDS || target == Xyz3dTarget.PLATE_2D)) {
            val elapsed = if (lastWaypointsSysExMs == Long.MIN_VALUE) {
                Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS
            } else {
                nowMs - lastWaypointsSysExMs
            }
            if (elapsed >= Xyz3dPadSpec.WAYPOINTS_THROTTLE_MS) {
                lastWaypointsSysExMs = nowMs
                hasPendingWp = false
                when (target) {
                    Xyz3dTarget.WAYPNTS -> {
                        lastSentWpX7 = pendingWpX7
                        lastSentWpY7 = pendingWpY7
                        sendSysEx(Xyz3dPadSpec.waypointsSetXySysEx(ch, pendingWpX7, pendingWpY7))
                    }
                    Xyz3dTarget.TONNETZ -> {
                        lastSentWpX7 = pendingWpX7
                        lastSentWpY7 = pendingWpY7
                        lastSentWpZ7 = pendingWpZ7
                        sendSysEx(WorkstationSysEx.genLabXyzSteer(ch, modeSel = 1, x7 = pendingWpX7, y7 = pendingWpY7, z7 = pendingWpZ7))
                    }
                    Xyz3dTarget.BOIDS -> {
                        lastSentWpX7 = pendingWpX7
                        lastSentWpY7 = pendingWpY7
                        lastSentWpZ7 = pendingWpZ7
                        sendSysEx(WorkstationSysEx.genLabXyzSteer(ch, modeSel = 0, x7 = pendingWpX7, y7 = pendingWpY7, z7 = pendingWpZ7))
                    }
                    Xyz3dTarget.PLATE_2D -> {
                        if (pendingWpZ7 != lastSentWpZ7) {
                            lastSentWpZ7 = pendingWpZ7
                            sendSysEx(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E0, pendingWpZ7))
                        }
                        if (pendingWpX7 != lastSentWpX7) {
                            lastSentWpX7 = pendingWpX7
                            sendSysEx(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E1, pendingWpX7))
                        }
                        if (pendingWpY7 != lastSentWpY7) {
                            lastSentWpY7 = pendingWpY7
                            sendSysEx(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E2, pendingWpY7))
                        }
                    }
                    else -> Unit
                }
            }
        }
        if (!holdEnabled) {
            xNorm = 0.5f
            yNorm = 0.5f
            zNorm = 0f
            when (target) {
                Xyz3dTarget.VECTOR, Xyz3dTarget.MOSAIC, Xyz3dTarget.CC_MATRIX, Xyz3dTarget.PLATE_2D -> {
                    if (lastSentX7 != 64) {
                        lastSentX7 = 64
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_X, 64, ch))
                    }
                    if (lastSentY7 != 64) {
                        lastSentY7 = 64
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Y, 64, ch))
                    }
                    if (lastSentZ7 != 0) {
                        lastSentZ7 = 0
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, 0, ch))
                    }
                }
                Xyz3dTarget.SUPER_MORPH -> {
                    if (lastSentX7 != 64) {
                        lastSentX7 = 64
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_X, 64, ch))
                    }
                    if (lastSentY7 != 64) {
                        lastSentY7 = 64
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_MPE_TIMBRE, 64, ch))
                    }
                    if (lastSentZ7 != 0) {
                        lastSentZ7 = 0
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, 0, ch))
                    }
                }
                Xyz3dTarget.GRIDS -> {
                    if (lastSentX7 != 64) {
                        lastSentX7 = 64
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_GRIDS_X, 64, ch))
                    }
                    if (lastSentY7 != 64) {
                        lastSentY7 = 64
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_GRIDS_Y, 64, ch))
                    }
                    if (lastSentZ7 != 0) {
                        lastSentZ7 = 0
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_GRIDS_Z, 0, ch))
                    }
                }
                Xyz3dTarget.WAYPNTS -> {
                    lastSentWpX7 = 64
                    lastSentWpY7 = 64
                    sendSysEx(Xyz3dPadSpec.waypointsSetXySysEx(ch, 64, 64))
                    if (lastSentZ7 != 0) {
                        lastSentZ7 = 0
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, 0, ch))
                    }
                }
                Xyz3dTarget.MPE_AT -> {
                    if (lastSentPitch14 != RibbonStripSpec.PITCH_14_CENTER) {
                        lastSentPitch14 = RibbonStripSpec.PITCH_14_CENTER
                        sendMidi(Xyz3dPadSpec.pitchBendBytes(0.5f, ch))
                    }
                    if (lastSentY7 != 64) {
                        lastSentY7 = 64
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_MPE_TIMBRE, 64, ch))
                    }
                    if (lastSentZ7 != 0) {
                        lastSentZ7 = 0
                        sendMidi(Xyz3dPadSpec.channelAftertouchBytes(0, ch))
                    }
                }
                Xyz3dTarget.TONNETZ, Xyz3dTarget.BOIDS -> {
                    if (lastSentZ7 != 0) {
                        lastSentZ7 = 0
                        sendMidi(Xyz3dPadSpec.ccBytes(Xyz3dPadSpec.CC_VECTOR_Z, 0, ch))
                    }
                }
            }
        }
    }

    fun readoutText(activePart: Int): String {
        val dx = Xyz3dPadSpec.normalizedToCc7(xNorm) - 64
        val dy = Xyz3dPadSpec.normalizedToCc7(yNorm) - 64
        val z7 = Xyz3dPadSpec.normalizedToCc7(zNorm)
        val xs = if (dx >= 0) "+${dx.toString().padStart(2, '0')}" else "-${(-dx).toString().padStart(2, '0')}"
        val ys = if (dy >= 0) "+${dy.toString().padStart(2, '0')}" else "-${(-dy).toString().padStart(2, '0')}"
        val trk = activePart.coerceIn(0, 7) + 1
        return "X$xs Y$ys Z${z7.toString().padStart(3, '0')} · T$trk"
    }

    private fun resetDedupCache() {
        lastSentX7 = -1
        lastSentY7 = -1
        lastSentZ7 = -1
        lastSentPitch14 = -1
        lastSentWpX7 = -1
        lastSentWpY7 = -1
        lastSentWpZ7 = -1
        hasPendingWp = false
    }
}

private data class XyzTouchOrb(
    val pointerId: Int,
    val xNorm: Float,
    val yNorm: Float,
    val zNorm: Float,
)

private data class XyzTrailRipple(
    val xNorm: Float,
    val yNorm: Float,
    val zNorm: Float,
    val createdMs: Long,
)

private const val RIPPLE_LIFETIME_MS = 460L

/**
 * Dedicated multi-touch luminous 2D XY+Z performance pad for [HostKeybedMode.XYZ_3D].
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Xyz3dPadView(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    w: Float,
    h: Float,
    keybedTheme: KeybedTheme = KeybedThemeStore.current,
    controller: Xyz3dControllerState = remember { Xyz3dControllerState() },
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val activePartState by rememberUpdatedState(ui.activePart.coerceIn(0, 7))
    val geo = remember(w, h) { Xyz3dPadGeometry(PSize(w, h)) }
    val kp = remember(keybedTheme, theme) { keybedTheme.paletteFor(theme) }
    val targetAccent = controller.target.accentRgb.color
    val ledAccent = theme.led.color

    val activeOrbs = remember { mutableStateMapOf<Int, XyzTouchOrb>() }
    val ripples = remember { mutableStateListOf<XyzTrailRipple>() }
    var rippleFrameMs by remember { mutableLongStateOf(0L) }
    var lastRippleSpawnMs by remember { mutableLongStateOf(0L) }

    // Auto-query engine-aware valid XYZ destinations (ED_CRV op 62 act=2) whenever engine or track changes
    LaunchedEffect(ui.liveEngineId, activePartState) {
        feed.sysexToFirmware(WorkstationSysEx.xyzQuerySchema(activePartState))
    }

    // Animate trail ripples smoothly while any ripple is still alive
    val hasRipples = ripples.isNotEmpty()
    LaunchedEffect(hasRipples) {
        while (ripples.isNotEmpty()) {
            withFrameNanos {
                val now = SystemClock.uptimeMillis()
                rippleFrameMs = now
                ripples.removeAll { now - it.createdMs > RIPPLE_LIFETIME_MS }
            }
        }
    }

    // v5.28 MAGNETIC ORBIT physics mode: gentle elliptical drift around center when enabled and idle
    LaunchedEffect(controller.orbitEnabled, controller.isDragging) {
        if (!controller.orbitEnabled || controller.isDragging) return@LaunchedEffect
        var lastNs = 0L
        while (controller.orbitEnabled && !controller.isDragging) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) * 1e-9f).coerceIn(0f, 0.05f)
                    controller.orbitAngleRad = (controller.orbitAngleRad + dt * 1.15f) % (kotlin.math.PI.toFloat() * 2f)
                    val ox = 0.5f + 0.30f * kotlin.math.cos(controller.orbitAngleRad)
                    val oy = 0.5f + 0.26f * kotlin.math.sin(controller.orbitAngleRad * 1.5f)
                    val oz = 0.35f + 0.25f * kotlin.math.sin(controller.orbitAngleRad * 0.7f)
                    controller.applyPoint(
                        nextX = ox,
                        nextY = oy,
                        nextZ = oz,
                        activePart = activePartState,
                        nowMs = SystemClock.uptimeMillis(),
                        sendMidi = { feed.midiToFirmware(it) },
                        sendSysEx = { feed.sysexToFirmware(it) },
                        fromOrbit = true,
                    )
                }
                lastNs = ns
            }
        }
    }

    // Ensure MPE/AT bends return to center on dispose unless HOLD is latched
    DisposableEffect(feed, controller) {
        onDispose {
            if (!controller.holdEnabled && controller.target == Xyz3dTarget.MPE_AT) {
                val ch = activePartState
                feed.midiToFirmware(Xyz3dPadSpec.pitchBendBytes(0.5f, ch))
                feed.midiToFirmware(Xyz3dPadSpec.channelAftertouchBytes(0, ch))
            }
        }
    }

    val outerCorner = RoundedCornerShape(geo.cornerRadius.dp)
    val wellBg = lerp(kp.wellBg.color, theme.bed.color, 0.25f)
    val compact = w < 480f || h < 160f

    Box(
        modifier
            .size(w.dp, h.dp)
            .clip(outerCorner)
            .background(wellBg)
            .border(1.2.dp, theme.hi.color.copy(alpha = 0.24f), outerCorner)
            .testTag("xyz3d-surface"),
    ) {
        // 1. Header bar: Target Preset pills (with edge fade scroll cues) + Z-source selector + ORBIT + HOLD latch
        val headerFont = if (compact) 8.5f else 10.5f
        val pillGap = if (compact) 2.5.dp else 5.dp
        val targetScroll = rememberScrollState()
        Row(
            Modifier
                .offset(geo.headerRect.x.dp, geo.headerRect.y.dp)
                .size(geo.headerRect.w.dp, geo.headerRect.h.dp)
                .testTag("xyz3d-header"),
            horizontalArrangement = Arrangement.spacedBy(pillGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .horizontalScroll(targetScroll),
                    horizontalArrangement = Arrangement.spacedBy(pillGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (t in Xyz3dTarget.entries) {
                        val selected = controller.target == t
                        val tColor = t.accentRgb.color
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .widthIn(min = if (compact) 40.dp else 56.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) lerp(theme.key.color, tColor, 0.32f) else Color.Black.copy(alpha = 0.34f))
                                .border(
                                    1.1.dp,
                                    if (selected) tColor.copy(alpha = 0.90f) else theme.label.color.copy(alpha = 0.16f),
                                    RoundedCornerShape(50),
                                )
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    controller.selectTarget(t)
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    feed.toast.show("XYZ: ${t.title}", ToastCenter.Tone.NEUTRAL, 1.4)
                                }
                                .padding(horizontal = if (compact) 4.dp else 8.dp)
                                .testTag("xyz-target-${t.raw}")
                                .semantics {
                                    contentDescription = "XYZ target ${t.title}"
                                    role = Role.Tab
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                t.pillLabel,
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(headerFont),
                                    letterSpacing = dsp(headerFont * 0.04f),
                                    color = if (selected) Color.White else theme.label.color.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center,
                                ),
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(minFontSize = dsp(9.5f), maxFontSize = dsp(headerFont)),
                            )
                        }
                    }
                }
                if (targetScroll.canScrollBackward) {
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .width(12.dp)
                            .fillMaxHeight()
                            .background(Brush.horizontalGradient(listOf(wellBg.copy(alpha = 0.92f), Color.Transparent))),
                    )
                }
                if (targetScroll.canScrollForward) {
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(14.dp)
                            .fillMaxHeight()
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, wellBg.copy(alpha = 0.94f)))),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        BasicText(
                            "›",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(if (compact) 8f else 10f),
                                color = theme.label.color.copy(alpha = 0.65f),
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Capacitive Z-Source cycle pill
            Box(
                Modifier
                    .fillMaxHeight()
                    .widthIn(min = if (compact) 44.dp else 60.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .border(1.dp, targetAccent.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        val next = controller.cycleZSource()
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        feed.toast.show("Z-Axis: ${next.label}", ToastCenter.Tone.NEUTRAL, 1.5)
                    }
                    .padding(horizontal = if (compact) 4.dp else 8.dp)
                    .testTag("xyz-zsource-pill")
                    .semantics {
                        contentDescription = "Z axis source ${controller.zSource.label}"
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    controller.zSource.badge,
                    style = TextStyle(
                        fontFamily = RfmFonts.mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(headerFont * 0.90f),
                        color = ledAccent,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(9.5f), maxFontSize = dsp(headerFont * 0.95f)),
                )
            }

            // v5.28 MAGNETIC ORBIT physics toggle pill
            Box(
                Modifier
                    .fillMaxHeight()
                    .widthIn(min = if (compact) 38.dp else 54.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (controller.orbitEnabled) targetAccent.copy(alpha = 0.34f) else Color.Black.copy(alpha = 0.38f))
                    .border(
                        1.1.dp,
                        if (controller.orbitEnabled) targetAccent else theme.label.color.copy(alpha = 0.22f),
                        RoundedCornerShape(50),
                    )
                    .clickable(remember { MutableInteractionSource() }, null) {
                        controller.orbitEnabled = !controller.orbitEnabled
                        if (controller.orbitEnabled) controller.isDragging = false
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        feed.toast.show(
                            if (controller.orbitEnabled) "XYZ Magnetic Orbit ON" else "XYZ Magnetic Orbit OFF",
                            ToastCenter.Tone.NEUTRAL,
                            1.3,
                        )
                    }
                    .padding(horizontal = if (compact) 4.dp else 8.dp)
                    .testTag("xyz-orbit-pill")
                    .semantics {
                        contentDescription = if (controller.orbitEnabled) "XYZ Magnetic Orbit on" else "XYZ Magnetic Orbit off"
                        role = Role.Switch
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "ORBIT",
                    style = TextStyle(
                        fontFamily = RfmFonts.mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(headerFont * 0.88f),
                        color = if (controller.orbitEnabled) ledAccent else theme.label.color.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }

            // HOLD latch pill (emits CC 88 in CC 85-88 mode)
            Box(
                Modifier
                    .fillMaxHeight()
                    .widthIn(min = if (compact) 40.dp else 52.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (controller.holdEnabled) targetAccent.copy(alpha = 0.34f) else Color.Black.copy(alpha = 0.38f))
                    .border(
                        1.1.dp,
                        if (controller.holdEnabled) targetAccent else theme.label.color.copy(alpha = 0.22f),
                        RoundedCornerShape(50),
                    )
                    .clickable(remember { MutableInteractionSource() }, null) {
                        val latched = controller.toggleHold(activePartState) { feed.midiToFirmware(it) }
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        feed.toast.show(
                            if (latched) "XYZ Hold LATCHED" else "XYZ Hold Released",
                            ToastCenter.Tone.NEUTRAL,
                            1.3,
                        )
                    }
                    .padding(horizontal = if (compact) 4.dp else 8.dp)
                    .testTag("xyz-hold-pill")
                    .semantics {
                        contentDescription = if (controller.holdEnabled) "XYZ Hold latched" else "XYZ Hold off"
                        role = Role.Switch
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 2.5.dp else 4.dp),
                ) {
                    Box(
                        Modifier
                            .size(if (compact) 5.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (controller.holdEnabled) targetAccent else theme.label.color.copy(alpha = 0.35f)),
                    )
                    BasicText(
                        "HOLD",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(headerFont),
                            color = if (controller.holdEnabled) Color.White else theme.label.color.copy(alpha = 0.80f),
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(9.5f), maxFontSize = dsp(headerFont)),
                    )
                }
            }
        }

        // 2. Multi-touch luminous 2D XY+Z pad canvas
        val padCorner = RoundedCornerShape(max(6f, geo.cornerRadius - 2f).dp)
        Box(
            Modifier
                .offset(geo.padRect.x.dp, geo.padRect.y.dp)
                .size(geo.padRect.w.dp, geo.padRect.h.dp)
                .clip(padCorner)
                .background(Color(0xFF070A0F))
                .border(
                    1.2.dp,
                    if (controller.isDragging) targetAccent.copy(alpha = 0.72f) else theme.hi.color.copy(alpha = 0.22f),
                    padCorner,
                )
                .testTag("xyz3d-pad")
                .semantics { contentDescription = "${controller.target.title} 3D XY+Z performance pad" }
                .pointerInteropFilter { event ->
                    val padWPx = geo.padRect.w * density
                    val padHPx = geo.padRect.h * density
                    val action = event.actionMasked
                    val actionIdx = event.actionIndex
                    val now = SystemClock.uptimeMillis()

                    when (action) {
                        MotionEvent.ACTION_DOWN,
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            // v5.26: Claim ONLY the pointer that landed inside this pad (ignore held keybed fingers!)
                            val downPid = event.getPointerId(actionIdx)
                            val downX = event.getX(actionIdx)
                            val downY = event.getY(actionIdx)
                            val inside = downX >= 0f && downX <= padWPx && downY >= 0f && downY <= padHPx
                            if (!inside) {
                                return@pointerInteropFilter activeOrbs.isNotEmpty()
                            }
                            val nx = geo.xToNorm(downX / density)
                            val ny = geo.yToNorm(downY / density)
                            val nextZ = Xyz3dPadSpec.calibrateZ(
                                source = controller.zSource,
                                pressure = event.getPressure(actionIdx),
                                size = event.getSize(actionIdx),
                                touchMajorPx = event.getTouchMajor(actionIdx),
                                density = density,
                                pinchNorm = null,
                                prevZ = activeOrbs[downPid]?.zNorm ?: controller.zNorm,
                            )
                            activeOrbs[downPid] = XyzTouchOrb(downPid, nx, ny, nextZ)
                            val ownedOrbs = activeOrbs.values.toList()
                            val leadX: Float
                            val leadY: Float
                            val leadZ: Float
                            if (controller.zSource == XyzZSource.PINCH && ownedOrbs.size >= 2) {
                                leadX = (ownedOrbs[0].xNorm + ownedOrbs[1].xNorm) * 0.5f
                                leadY = (ownedOrbs[0].yNorm + ownedOrbs[1].yNorm) * 0.5f
                                val pinchRaw = Xyz3dPadSpec.normalizePinchSpread(
                                    ownedOrbs[0].xNorm * padWPx,
                                    (1f - ownedOrbs[0].yNorm) * padHPx,
                                    ownedOrbs[1].xNorm * padWPx,
                                    (1f - ownedOrbs[1].yNorm) * padHPx,
                                    padWPx,
                                    padHPx,
                                )
                                leadZ = Xyz3dPadSpec.smoothZ(controller.zNorm, pinchRaw)
                            } else {
                                val orb = ownedOrbs.first()
                                leadX = orb.xNorm
                                leadY = orb.yNorm
                                leadZ = if (controller.zSource == XyzZSource.SLIDER) controller.zNorm else orb.zNorm
                            }
                            controller.applyPoint(
                                nextX = leadX,
                                nextY = leadY,
                                nextZ = leadZ,
                                activePart = activePartState,
                                nowMs = now,
                                sendMidi = { feed.midiToFirmware(it) },
                                sendSysEx = { feed.sysexToFirmware(it) },
                            )
                            lastRippleSpawnMs = now
                            rippleFrameMs = now
                            ripples.add(XyzTrailRipple(leadX, leadY, leadZ, now))
                            if (ripples.size > 18) ripples.removeAt(0)
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (activeOrbs.isEmpty()) return@pointerInteropFilter false
                            var updatedAny = false
                            for (i in 0 until event.pointerCount) {
                                val pid = event.getPointerId(i)
                                val existing = activeOrbs[pid] ?: continue
                                updatedAny = true
                                val pxDp = event.getX(i) / density
                                val pyDp = event.getY(i) / density
                                val nx = geo.xToNorm(pxDp)
                                val ny = geo.yToNorm(pyDp)
                                val nextZ = Xyz3dPadSpec.calibrateZ(
                                    source = controller.zSource,
                                    pressure = event.getPressure(i),
                                    size = event.getSize(i),
                                    touchMajorPx = event.getTouchMajor(i),
                                    density = density,
                                    pinchNorm = null,
                                    prevZ = existing.zNorm,
                                )
                                activeOrbs[pid] = XyzTouchOrb(pid, nx, ny, nextZ)
                            }
                            if (!updatedAny) return@pointerInteropFilter false
                            val ownedOrbs = activeOrbs.values.toList()
                            val leadX: Float
                            val leadY: Float
                            val leadZ: Float
                            if (controller.zSource == XyzZSource.PINCH && ownedOrbs.size >= 2) {
                                leadX = (ownedOrbs[0].xNorm + ownedOrbs[1].xNorm) * 0.5f
                                leadY = (ownedOrbs[0].yNorm + ownedOrbs[1].yNorm) * 0.5f
                                val pinchRaw = Xyz3dPadSpec.normalizePinchSpread(
                                    ownedOrbs[0].xNorm * padWPx,
                                    (1f - ownedOrbs[0].yNorm) * padHPx,
                                    ownedOrbs[1].xNorm * padWPx,
                                    (1f - ownedOrbs[1].yNorm) * padHPx,
                                    padWPx,
                                    padHPx,
                                )
                                leadZ = Xyz3dPadSpec.smoothZ(controller.zNorm, pinchRaw)
                            } else {
                                val orb = ownedOrbs.first()
                                leadX = orb.xNorm
                                leadY = orb.yNorm
                                leadZ = if (controller.zSource == XyzZSource.SLIDER) controller.zNorm else orb.zNorm
                            }
                            controller.applyPoint(
                                nextX = leadX,
                                nextY = leadY,
                                nextZ = leadZ,
                                activePart = activePartState,
                                nowMs = now,
                                sendMidi = { feed.midiToFirmware(it) },
                                sendSysEx = { feed.sysexToFirmware(it) },
                            )
                            if (now - lastRippleSpawnMs >= 45L) {
                                lastRippleSpawnMs = now
                                rippleFrameMs = now
                                ripples.add(XyzTrailRipple(leadX, leadY, leadZ, now))
                                if (ripples.size > 18) ripples.removeAt(0)
                            }
                            true
                        }
                        MotionEvent.ACTION_POINTER_UP -> {
                            val upPid = event.getPointerId(actionIdx)
                            if (activeOrbs.remove(upPid) != null && activeOrbs.isEmpty()) {
                                controller.releaseTouch(
                                    activePart = activePartState,
                                    nowMs = now,
                                    sendMidi = { feed.midiToFirmware(it) },
                                    sendSysEx = { feed.sysexToFirmware(it) },
                                )
                                return@pointerInteropFilter true
                            }
                            activeOrbs.isNotEmpty()
                        }
                        MotionEvent.ACTION_UP,
                        MotionEvent.ACTION_CANCEL -> {
                            val hadAny = activeOrbs.isNotEmpty()
                            activeOrbs.clear()
                            if (hadAny) {
                                controller.releaseTouch(
                                    activePart = activePartState,
                                    nowMs = now,
                                    sendMidi = { feed.midiToFirmware(it) },
                                    sendSysEx = { feed.sysexToFirmware(it) },
                                )
                            }
                            hadAny
                        }
                        else -> false
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawXyz3dPad(
                    xNorm = controller.xNorm,
                    yNorm = controller.yNorm,
                    zNorm = controller.zNorm,
                    isDragging = controller.isDragging,
                    holdEnabled = controller.holdEnabled,
                    accent = targetAccent,
                    ledAccent = ledAccent,
                    orbs = activeOrbs.values.toList(),
                    ripples = ripples,
                    nowMs = rippleFrameMs,
                )
            }

            // Corner HUD axis labels: prefer real engine parameter labels from ED_CRV op 62 act=2
            val hudFont = if (compact) 7.5f else 9f
            val schemaNow = ui.xyzSchema?.takeIf { it.trk == activePartState }
            val hudX = schemaNow?.let { s -> s.candidates.firstOrNull { it.first == s.xDst }?.second } ?: controller.target.xLabel
            val hudY = schemaNow?.let { s -> s.candidates.firstOrNull { it.first == s.yDst }?.second } ?: controller.target.yLabel
            BasicText(
                "$hudY ↑ · $hudX →",
                Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(hudFont),
                    color = theme.label.color.copy(alpha = 0.65f),
                ),
                maxLines = 1,
            )

            if (controller.target == Xyz3dTarget.WAYPNTS) {
                for ((cornerLabel, align) in listOf(
                    "C" to Alignment.TopStart,
                    "D" to Alignment.TopEnd,
                    "A" to Alignment.BottomStart,
                    "B" to Alignment.BottomEnd,
                )) {
                    val topPad = if (align == Alignment.TopStart) 18.dp else 5.dp
                    BasicText(
                        cornerLabel,
                        Modifier
                            .align(align)
                            .padding(start = 8.dp, end = 8.dp, top = topPad, bottom = 5.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(hudFont + 1f),
                            color = targetAccent.copy(alpha = 0.72f),
                        ),
                        maxLines = 1,
                    )
                }
            }

            BasicText(
                controller.readoutText(activePartState),
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                    .testTag("xyz3d-readout"),
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(hudFont),
                    color = if (controller.isDragging || controller.holdEnabled) targetAccent else ledAccent.copy(alpha = 0.85f),
                ),
                maxLines = 1,
            )
        }

        // 3. Interactive right-side vertical Z-intensity slider bar (independent multi-touch!)
        Box(
            Modifier
                .offset(geo.zMeterRect.x.dp, geo.zMeterRect.y.dp)
                .size(geo.zMeterRect.w.dp, geo.zMeterRect.h.dp)
                .clip(padCorner)
                .background(Color(0xFF070A0F))
                .border(1.2.dp, if (controller.zSource == XyzZSource.SLIDER) targetAccent.copy(alpha = 0.55f) else theme.hi.color.copy(alpha = 0.25f), padCorner)
                .pointerInteropFilter { ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                            val hPx = max(1f, geo.zMeterRect.h * density)
                            val nz = (1f - (ev.y / hPx)).coerceIn(0f, 1f)
                            controller.zNorm = nz
                            controller.applyPoint(
                                nextX = controller.xNorm,
                                nextY = controller.yNorm,
                                nextZ = nz,
                                activePart = activePartState,
                                nowMs = SystemClock.uptimeMillis(),
                                sendMidi = { feed.midiToFirmware(it) },
                                sendSysEx = { feed.sysexToFirmware(it) },
                            )
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
                        else -> false
                    }
                }
                .testTag("xyz3d-zmeter")
                .semantics { contentDescription = "Interactive Z intensity slider ${Xyz3dPadSpec.normalizedToCc7(controller.zNorm)}" },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawZDepthMeter(
                    zNorm = controller.zNorm,
                    active = controller.isDragging || controller.holdEnabled || controller.zSource == XyzZSource.SLIDER,
                    accent = targetAccent,
                    labelColor = theme.label.color,
                )
            }
            BasicText(
                "Z\n${(controller.zNorm * 100f).toInt()}",
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(if (compact) 6.5f else 8f),
                    color = theme.label.color.copy(alpha = 0.90f),
                    textAlign = TextAlign.Center,
                ),
                maxLines = 2,
            )
        }
    }
}

private fun DrawScope.drawXyz3dPad(
    xNorm: Float,
    yNorm: Float,
    zNorm: Float,
    isDragging: Boolean,
    holdEnabled: Boolean,
    accent: Color,
    ledAccent: Color,
    orbs: List<XyzTouchOrb>,
    ripples: List<XyzTrailRipple>,
    nowMs: Long,
) {
    val w = size.width
    val h = size.height
    if (w < 8f || h < 8f) return

    val insetX = min(10f * density, w * 0.04f)
    val insetY = min(10f * density, h * 0.05f)
    val usableW = max(4f, w - 2f * insetX)
    val usableH = max(4f, h - 2f * insetY)

    fun toScreen(nx: Float, ny: Float): Offset {
        val sx = insetX + nx.coerceIn(0f, 1f) * usableW
        val sy = insetY + (1f - ny.coerceIn(0f, 1f)) * usableH
        return Offset(sx, sy)
    }

    val center = toScreen(xNorm, yNorm)
    val z = zNorm.coerceIn(0f, 1f)

    // Luminous radial glow field following the active reticle
    val fieldRadius = max(w, h) * (0.34f + 0.28f * z)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (if (isDragging || holdEnabled) 0.30f else 0.14f) + 0.16f * z),
                accent.copy(alpha = 0.04f),
                Color.Transparent,
            ),
            center = center,
            radius = fieldRadius,
        ),
    )

    // 4x4 grid lines + center axes
    for (i in 1..3) {
        val frac = i / 4f
        val isMid = i == 2
        val gx = insetX + frac * usableW
        val gy = insetY + frac * usableH
        val alpha = if (isMid) 0.24f else 0.10f
        val stroke = if (isMid) 1.3f * density else 0.9f * density
        drawLine(Color.White.copy(alpha = alpha), Offset(gx, insetY), Offset(gx, insetY + usableH), stroke)
        drawLine(Color.White.copy(alpha = alpha), Offset(insetX, gy), Offset(insetX + usableW, gy), stroke)
    }

    // Expanding trail ripples
    for (r in ripples) {
        val age = (nowMs - r.createdMs).coerceIn(0L, RIPPLE_LIFETIME_MS)
        val t = age.toFloat() / RIPPLE_LIFETIME_MS.toFloat()
        val alpha = (1f - t) * (0.45f + 0.35f * r.zNorm)
        if (alpha > 0.01f) {
            val pos = toScreen(r.xNorm, r.yNorm)
            val rad = (8f + t * 34f + r.zNorm * 14f) * density
            drawCircle(
                color = accent.copy(alpha = alpha),
                radius = rad,
                center = pos,
                style = Stroke(width = (2.0f - 1.2f * t) * density),
            )
        }
    }

    // Crisp crosshair lines through lead cursor
    val crossAlpha = if (isDragging || holdEnabled) 0.65f else 0.32f
    drawLine(
        color = accent.copy(alpha = crossAlpha),
        start = Offset(insetX, center.y),
        end = Offset(insetX + usableW, center.y),
        strokeWidth = 1.2f * density,
    )
    drawLine(
        color = accent.copy(alpha = crossAlpha),
        start = Offset(center.x, insetY),
        end = Offset(center.x, insetY + usableH),
        strokeWidth = 1.2f * density,
    )

    // Secondary multi-touch finger orbs
    for (idx in 1 until orbs.size) {
        val orb = orbs[idx]
        val pos = toScreen(orb.xNorm, orb.yNorm)
        val orbR = (8f + 10f * orb.zNorm) * density
        drawCircle(ledAccent.copy(alpha = 0.28f), radius = orbR * 1.5f, center = pos)
        drawCircle(ledAccent.copy(alpha = 0.85f), radius = orbR, center = pos, style = Stroke(width = 1.5f * density))
    }

    // Primary luminous reticle scaled by Z depth
    val reticleR = (10f + 16f * z) * density
    drawCircle(
        color = accent.copy(alpha = if (isDragging || holdEnabled) 0.36f else 0.18f),
        radius = reticleR * 1.75f,
        center = center,
    )
    drawCircle(
        color = accent,
        radius = reticleR,
        center = center,
        style = Stroke(width = (1.8f + 1.4f * z) * density),
    )
    drawCircle(
        color = if (isDragging || holdEnabled) Color.White else ledAccent,
        radius = (3.8f + 2.5f * z) * density,
        center = center,
    )
}

private fun DrawScope.drawZDepthMeter(
    zNorm: Float,
    active: Boolean,
    accent: Color,
    labelColor: Color,
) {
    val w = size.width
    val h = size.height
    if (w < 6f || h < 12f) return

    val padX = max(3f * density, w * 0.18f)
    val topY = 6f * density
    val botY = h - 18f * density
    val usableH = max(4f, botY - topY)
    val barW = max(3f, w - 2f * padX)
    val segs = 12
    val gapY = 2f * density
    val segH = max(1.5f, (usableH - gapY * (segs - 1)) / segs)
    val z = zNorm.coerceIn(0f, 1f)

    for (i in 0 until segs) {
        val level = (i + 0.35f) / segs
        val lit = z >= level
        val sy = botY - (i + 1) * segH - i * gapY
        drawRoundRect(
            color = if (lit) {
                accent.copy(alpha = if (active) 0.96f else 0.78f)
            } else {
                labelColor.copy(alpha = 0.14f)
            },
            topLeft = Offset(padX, sy),
            size = Size(barW, segH),
            cornerRadius = CornerRadius(1.5f * density),
        )
    }

    // Crisp level needle
    val lineY = botY - z * usableH
    drawLine(
        color = if (active) Color.White else accent,
        start = Offset(padX - 1f * density, lineY),
        end = Offset(padX + barW + 1f * density, lineY),
        strokeWidth = 1.6f * density,
    )
}

/** Pure-Kotlin geometry, sizing, safe-region snap, and persistence spec for [FloatingSquareXyzDrawer]. */
object XyzDrawerSpec {
    val SIZE_DP = floatArrayOf(275f, 350f, 425f)
    val SIZE_LABELS = arrayOf("S", "M", "L")
    const val HEADER_DP = 32f
    const val PAD_DP = 6f
    const val EDGE_MARGIN_DP = 10f
    const val DEFAULT_X_NORM = 0.96f
    const val DEFAULT_Y_NORM = 0.96f
    const val DEFAULT_SIZE_IDX = 1

    const val PREF_X = "rfm1.xyzDrawer.x"
    const val PREF_Y = "rfm1.xyzDrawer.y"
    const val PREF_SIZE = "rfm1.xyzDrawer.sizeIdx"
    const val PREF_TRANSLUCENT = "rfm1.xyzDrawer.translucent"

    fun clampSizeIdx(idx: Int): Int = idx.coerceIn(0, SIZE_DP.lastIndex)

    fun padSizeDp(sizeIdx: Int, containerW: Float, containerH: Float): Float {
        val desired = SIZE_DP[clampSizeIdx(sizeIdx)]
        val maxFit = min(
            max(140f, containerW - 2f * EDGE_MARGIN_DP - 2f * PAD_DP),
            max(140f, containerH - HEADER_DP - 2f * EDGE_MARGIN_DP - 2f * PAD_DP),
        )
        return min(desired, maxFit).coerceAtLeast(140f)
    }

    fun drawerWidthDp(padDp: Float): Float = padDp + 2f * PAD_DP
    fun drawerHeightDp(padDp: Float): Float = padDp + HEADER_DP + 2f * PAD_DP

    fun resolveTopLeftDp(
        xNorm: Float,
        yNorm: Float,
        drawerW: Float,
        drawerH: Float,
        containerW: Float,
        containerH: Float,
    ): Pair<Float, Float> {
        val maxX = max(EDGE_MARGIN_DP, containerW - drawerW - EDGE_MARGIN_DP)
        val maxY = max(EDGE_MARGIN_DP, containerH - drawerH - EDGE_MARGIN_DP)
        val x = (EDGE_MARGIN_DP + xNorm.coerceIn(0f, 1f) * max(0f, maxX - EDGE_MARGIN_DP)).coerceIn(EDGE_MARGIN_DP, maxX)
        val y = (EDGE_MARGIN_DP + yNorm.coerceIn(0f, 1f) * max(0f, maxY - EDGE_MARGIN_DP)).coerceIn(EDGE_MARGIN_DP, maxY)
        return x to y
    }

    fun normFromTopLeftDp(
        xDp: Float,
        yDp: Float,
        drawerW: Float,
        drawerH: Float,
        containerW: Float,
        containerH: Float,
    ): Pair<Float, Float> {
        val spanX = max(1f, containerW - drawerW - 2f * EDGE_MARGIN_DP)
        val spanY = max(1f, containerH - drawerH - 2f * EDGE_MARGIN_DP)
        val xn = ((xDp - EDGE_MARGIN_DP) / spanX).coerceIn(0f, 1f)
        val yn = ((yDp - EDGE_MARGIN_DP) / spanY).coerceIn(0f, 1f)
        return xn to yn
    }

    /** Returns true when `(x, y, w, h)` overlaps the protected 4:3 core framebuffer rect. */
    fun overlapsRect(x: Float, y: Float, w: Float, h: Float, r: PRect): Boolean =
        x < r.maxX && x + w > r.x && y < r.maxY && y + h > r.y

    /** Snaps an initial drawer norm outside [lcd] (preferring bottom-right, then bottom-left, then right). */
    fun snapOutsideLcd(
        xNorm: Float,
        yNorm: Float,
        drawerW: Float,
        drawerH: Float,
        containerW: Float,
        containerH: Float,
        lcd: PRect?,
    ): Pair<Float, Float> {
        if (lcd == null) return xNorm.coerceIn(0f, 1f) to yNorm.coerceIn(0f, 1f)
        val (cx, cy) = resolveTopLeftDp(xNorm, yNorm, drawerW, drawerH, containerW, containerH)
        if (!overlapsRect(cx, cy, drawerW, drawerH, lcd)) return xNorm.coerceIn(0f, 1f) to yNorm.coerceIn(0f, 1f)
        val candidates = listOf(1f to 1f, 0f to 1f, 1f to 0f, 0f to 0f)
        for ((xn, yn) in candidates) {
            val (px, py) = resolveTopLeftDp(xn, yn, drawerW, drawerH, containerW, containerH)
            if (!overlapsRect(px, py, drawerW, drawerH, lcd)) return xn to yn
        }
        return 1f to 1f
    }

    fun loadPosition(prefs: SharedPreferences?): Triple<Float, Float, Int> {
        val x = prefs?.getFloat(PREF_X, DEFAULT_X_NORM)?.takeIf { it.isFinite() } ?: DEFAULT_X_NORM
        val y = prefs?.getFloat(PREF_Y, DEFAULT_Y_NORM)?.takeIf { it.isFinite() } ?: DEFAULT_Y_NORM
        val s = clampSizeIdx(prefs?.getInt(PREF_SIZE, DEFAULT_SIZE_IDX) ?: DEFAULT_SIZE_IDX)
        return Triple(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), s)
    }

    fun savePosition(prefs: SharedPreferences?, xNorm: Float, yNorm: Float, sizeIdx: Int) {
        prefs?.edit()
            ?.putFloat(PREF_X, xNorm.coerceIn(0f, 1f))
            ?.putFloat(PREF_Y, yNorm.coerceIn(0f, 1f))
            ?.putInt(PREF_SIZE, clampSizeIdx(sizeIdx))
            ?.apply()
    }
}

/**
 * Floating 1:1 square draggable XYZ 3D morph drawer (`v5.25`).
 * Renders on top of the active bottom surface so `KEYS`/`2ROW`/`PADS`/`SKIFF` stay playable simultaneously.
 */
@Composable
fun FloatingSquareXyzDrawer(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    containerW: Float,
    containerH: Float,
    prefs: SharedPreferences?,
    displayRect: PRect? = null,
    controller: Xyz3dControllerState = remember { Xyz3dControllerState(initialTarget = Xyz3dTarget.SUPER_MORPH) },
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density.coerceAtLeast(1f)
    val initial = remember(prefs) { XyzDrawerSpec.loadPosition(prefs) }
    var sizeIdx by remember(prefs) { mutableIntStateOf(initial.third) }
    var translucent by remember(prefs) { mutableStateOf(prefs?.getBoolean(XyzDrawerSpec.PREF_TRANSLUCENT, false) ?: false) }

    val padDp = XyzDrawerSpec.padSizeDp(sizeIdx, containerW, containerH)
    val drawerW = XyzDrawerSpec.drawerWidthDp(padDp)
    val drawerH = XyzDrawerSpec.drawerHeightDp(padDp)

    var xNorm by remember(prefs) {
        val snapped = XyzDrawerSpec.snapOutsideLcd(initial.first, initial.second, drawerW, drawerH, containerW, containerH, displayRect)
        mutableFloatStateOf(snapped.first)
    }
    var yNorm by remember(prefs) {
        val snapped = XyzDrawerSpec.snapOutsideLcd(initial.first, initial.second, drawerW, drawerH, containerW, containerH, displayRect)
        mutableFloatStateOf(snapped.second)
    }

    val (posX, posY) = XyzDrawerSpec.resolveTopLeftDp(xNorm, yNorm, drawerW, drawerH, containerW, containerH)
    var dragOriginX by remember { mutableFloatStateOf(posX) }
    var dragOriginY by remember { mutableFloatStateOf(posY) }
    val curW by rememberUpdatedState(drawerW)
    val curH by rememberUpdatedState(drawerH)
    val curCW by rememberUpdatedState(containerW)
    val curCH by rememberUpdatedState(containerH)
    val curPosX by rememberUpdatedState(posX)
    val curPosY by rememberUpdatedState(posY)

    val accent = controller.target.accentRgb.color
    val shape = RoundedCornerShape(12.dp)
    val bgAlpha = if (translucent) 0.72f else 0.94f
    var mapMode by remember { mutableStateOf(false) }
    var xDst by remember { mutableIntStateOf(1) }
    var yDst by remember { mutableIntStateOf(2) }
    var zDst by remember { mutableIntStateOf(3) }
    var mapAmt by remember { mutableIntStateOf(65) }
    var mapSlew by remember { mutableIntStateOf(12) }

    Column(
        modifier
            .offset(posX.dp, posY.dp)
            .size(drawerW.dp, drawerH.dp)
            .shadow(14.dp, shape)
            .alpha(bgAlpha)
            .clip(shape)
            .background(theme.bed.color)
            .border(1.5.dp, accent.copy(alpha = 0.75f), shape)
            .padding(XyzDrawerSpec.PAD_DP.dp)
            .testTag("floating-xyz-drawer"),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // Draggable header bar
        Row(
            Modifier
                .fillMaxWidth()
                .height(XyzDrawerSpec.HEADER_DP.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            dragOriginX = curPosX
                            dragOriginY = curPosY
                        },
                        onDragEnd = {
                            XyzDrawerSpec.savePosition(prefs, xNorm, yNorm, sizeIdx)
                        },
                        onDragCancel = {
                            XyzDrawerSpec.savePosition(prefs, xNorm, yNorm, sizeIdx)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragOriginX += dragAmount.x / density
                            dragOriginY += dragAmount.y / density
                            val (nx, ny) = XyzDrawerSpec.normFromTopLeftDp(dragOriginX, dragOriginY, curW, curH, curCW, curCH)
                            xNorm = nx
                            yNorm = ny
                        },
                    )
                }
                .padding(horizontal = 4.dp)
                .testTag("xyz-drawer-handle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                "⋮⋮ XYZ 1:1",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(11f),
                    color = accent,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            DrawerHeaderPill(
                label = XyzDrawerSpec.SIZE_LABELS[sizeIdx],
                active = false,
                accent = accent,
                labelColor = theme.label.color,
                tag = "xyz-drawer-size",
            ) {
                sizeIdx = (sizeIdx + 1) % XyzDrawerSpec.SIZE_DP.size
                XyzDrawerSpec.savePosition(prefs, xNorm, yNorm, sizeIdx)
            }
            DrawerHeaderPill(
                label = if (translucent) "72%" else "94%",
                active = translucent,
                accent = accent,
                labelColor = theme.label.color,
                tag = "xyz-drawer-alpha",
            ) {
                translucent = !translucent
                prefs?.edit()?.putBoolean(XyzDrawerSpec.PREF_TRANSLUCENT, translucent)?.apply()
            }
            DrawerHeaderPill(
                label = "MAP",
                active = mapMode,
                accent = Color(0xFF3EE8C8),
                labelColor = theme.label.color,
                tag = "xyz-drawer-map",
            ) {
                mapMode = !mapMode
            }
            DrawerHeaderPill(
                label = "×",
                active = false,
                accent = accent,
                labelColor = theme.label.color,
                tag = "xyz-drawer-close",
            ) {
                onClose()
            }
        }

        if (mapMode) {
            // v5.46: Engine-aware XYZ destination/amount/slew picker using TRUE SM_DST_* indices from Core op 62 act=2
            val trueFallback = listOf(
                0 to "OFF", 1 to "PITCH", 2 to "CUT", 3 to "SHP",
                4 to "AMP", 5 to "PAN", 7 to "DIST", 10 to "REV",
            )
            val dstLabels = ui.xyzSchema?.takeIf { it.trk == ui.activePart && it.candidates.isNotEmpty() }
                ?.candidates?.take(8)
                ?: trueFallback
            Column(
                Modifier
                    .size(padDp.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF14181E))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(10.dp)
                    .testTag("xyz-map-panel"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText("XYZ ROUTING (OP 62)", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color(0xFF3EE8C8)))
                fun sendMap() {
                    feed.sysexToFirmware(
                        WorkstationSysEx.encodeV527XyzMap(
                            trk = ui.activePart,
                            xOff = ((controller.xNorm - 0.5f) * 126f).toInt(),
                            yOff = ((controller.yNorm - 0.5f) * 126f).toInt(),
                            z = (controller.zNorm * 127f).toInt(),
                            hold = controller.holdEnabled,
                            xDst = xDst, xAmt = mapAmt, yDst = yDst, yAmt = mapAmt, zDst = zDst, zAmt = mapAmt, slew = mapSlew,
                        ),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("X→", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = theme.label.color))
                    for ((id, lbl) in dstLabels.take(4)) {
                        DrawerHeaderPill(lbl, xDst == id, accent, theme.label.color, "xyz-map-x-$lbl") { xDst = id; sendMap() }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Y→", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = theme.label.color))
                    for ((id, lbl) in dstLabels.take(4)) {
                        DrawerHeaderPill(lbl, yDst == id, accent, theme.label.color, "xyz-map-y-$lbl") { yDst = id; sendMap() }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Z→", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = theme.label.color))
                    for ((id, lbl) in dstLabels.drop(4)) {
                        DrawerHeaderPill(lbl, zDst == id, accent, theme.label.color, "xyz-map-z-$lbl") { zDst = id; sendMap() }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("AMT:", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = theme.label.color))
                    for (a in listOf(-65, 35, 65, 100)) {
                        DrawerHeaderPill("$a%", mapAmt == a, accent, theme.label.color, "xyz-map-amt-$a") { mapAmt = a; sendMap() }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    DrawerHeaderPill("SLEW $mapSlew", false, accent, theme.label.color, "xyz-map-slew") {
                        mapSlew = (mapSlew + 20) % 100; sendMap()
                    }
                    DrawerHeaderPill("OPEN SMAT 40 ↗", true, Color(0xFF3EE8C8), theme.label.color, "xyz-open-smat") {
                        ui.modGridOpen = true
                    }
                }
            }
        } else {
            // Exact 1:1 square interactive XYZ surface
            Xyz3dPadView(
                theme = theme,
                feed = feed,
                ui = ui,
                w = padDp,
                h = padDp,
                keybedTheme = KeybedThemeStore.current,
                controller = controller,
            )
        }
    }
}

@Composable
private fun DrawerHeaderPill(
    label: String,
    active: Boolean,
    accent: Color,
    labelColor: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) accent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.22f))
            .border(1.dp, if (active) accent else labelColor.copy(alpha = 0.22f), RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(11f),
                color = if (active) accent else labelColor,
            ),
            maxLines = 1,
        )
    }
}
