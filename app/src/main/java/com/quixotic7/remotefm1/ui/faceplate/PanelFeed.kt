// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Sources/RFMKit/Faceplate/PanelFeed.swift
// The on-screen panel's link to a core (the app's engine):
//   in    touches go in through rfme_event, the same queue and between hook as the FM-1's events: note keys 0..26,
//         buttons by label through the panel's btn_id map, encoder detents by knob role, MASTER absolute
//   out   the core's LCD (one Bitmap, updated in place), its LEDs, the knobs' turns and MASTER, read from the engine's
//         lock-free snapshot (rfme_panel, rfme_preview) by poll(), which the faceplate calls every frame
// What changes is split into small state counters, so an LED changing redraws the keybed or the buttons, not the whole
// faceplate.
// A6 (iOS M8): touches have a source (this screen, the OMX-27): each holds keys and buttons of its own, and
// releaseAll(source) lets go of that one's only. MIDI learn's state (LearnFeed, run by MidiLearnMode), the faceplate's
// toast (ToastCenter) and MASTER's pickup mark (PickupFeed: a learned pot or the OMX's K5 away from MASTER) live here
// too, so every part of the faceplate can read them.
package com.quixotic7.remotefm1.ui.faceplate

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.quixotic7.remotefm1.RfmEngine
import com.quixotic7.remotefm1.midi.MidiSettings
import com.quixotic7.remotefm1.midi.TouchMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** something that owns an engine the faceplate can play and read (the app's RfmEngine; a fake in tests) */
interface PanelEngine {
    fun event(type: Int, index: Int, value: Int): Boolean
    /** Note key 0..26 down or up with optional velocity 1..127 (0 = engine default). */
    fun key(index: Int, down: Boolean, vel: Int = 0): Boolean =
        event(RfmEngine.EV_KEY, index, if (down) 1 else 0)
    fun matrixButton(label: Int): Int
    fun matrixEncoder(role: Int): Int
    /** rfme_panel into [out] (56 ints: see RfmEngine.panel); its seq */
    fun panel(out: IntArray): Int
    /** Lock-free telemetry: returns packed (vuL << 8) | vuR (0..255 each) and fills [out] = [cpuPct, underruns, coreLoadPct]. */
    fun telemetry(out: IntArray): Int = 0
    /** the LCD into [buf] (RGBA, 240 x 240) when it changed since [have]; its number */
    fun preview(have: Int, buf: ByteBuffer): Int
    /** (fb1) dynamic RGBA preview into [buf] (up to 480 x 360 x 4) and active [dims] = [w, h]; its seq */
    fun previewEx(have: Int, buf: ByteBuffer, dims: IntArray): Int {
        dims[0] = 240
        dims[1] = 240
        return preview(have, buf)
    }
    /** (fb1) [maxW, maxH] if supported, or null */
    fun fbCaps(): IntArray? = null
    /** (fb1) request a framebuffer resize on the running core */
    fun fbResize(w: Int, h: Int): Boolean = false
    /** (touch1) whether the core supports direct screen touch */
    fun hasTouch1(): Boolean = false
    /** (touch1) send screen touch event (pixel coordinates in core framebuffer space) */
    fun touch(kind: Int, x: Int, y: Int, pointerId: Int = 0) {}
    val buttonNamesGen: Int
    fun buttonNames(): ButtonNames
    /** (A6) one channel message to the engine's MIDI in (toFirmware: straight to the firmware's) */
    fun midiIn(bytes: ByteArray, toFirmware: Boolean) {}
    /** (A6/Workstation) one whole SysEx (F0 .. F7) straight to the firmware's MIDI in */
    fun sysexIn(bytes: ByteArray): Boolean = false
}

/** the app's engine as the faceplate sees it */
class EnginePanel(private val e: RfmEngine) : PanelEngine {
    override fun event(type: Int, index: Int, value: Int) = e.event(type, index, value)
    override fun key(index: Int, down: Boolean, vel: Int) = e.key(index, down, vel)
    override fun matrixButton(label: Int) = e.matrixButtonId(label)
    override fun matrixEncoder(role: Int) = e.matrixEncoderId(role)
    override fun panel(out: IntArray) = e.panel(out)
    override fun telemetry(out: IntArray) = e.telemetry(out)
    override fun preview(have: Int, buf: ByteBuffer) = e.previewDirect(have, buf)
    override fun previewEx(have: Int, buf: ByteBuffer, dims: IntArray) = e.previewEx(have, buf, dims)
    override fun fbCaps(): IntArray? = e.fbCaps()
    override fun fbResize(w: Int, h: Int): Boolean = e.fbResize(w, h)
    override fun hasTouch1(): Boolean = e.hasTouch1()
    override fun touch(kind: Int, x: Int, y: Int, pointerId: Int) = e.touch(kind, x, y, pointerId)
    override val buttonNamesGen get() = e.buttonNamesGen
    override fun buttonNames(): ButtonNames = PanelFeed.parseNames(e.buttonNamesText())
    override fun midiIn(bytes: ByteArray, toFirmware: Boolean) { e.midiIn(bytes, toFirmware = toFirmware) }
    override fun sysexIn(bytes: ByteArray): Boolean = e.sysexIn(bytes)
}

/** LED brightness (fm1core.h FM1P_LED_*) as the faceplate draws it */
object LedLevel {
    const val LIT_MIN = 176

    /** the share of the lit colour over the off colour: FM1VST's ledAlpha (FAINT .2, DIM .38, MID .62, LIT 1) */
    fun alpha(v: Int): Float {
        val xs = floatArrayOf(0f, 12f, 40f, 96f, 255f)
        val ys = floatArrayOf(0f, 0.2f, 0.38f, 0.62f, 1f)
        val x = v.toFloat()
        for (i in 1 until 5) if (x <= xs[i]) return ys[i - 1] + (ys[i] - ys[i - 1]) * (x - xs[i - 1]) / (xs[i] - xs[i - 1])
        return 1f
    }

    fun lit(v: Int) = v >= LIT_MIN
}

/** the LEDs and what is held (arrays read while drawing; [version] moves when any changed) */
class PanelLights {
    val keys = IntArray(27)
    val buttons = IntArray(14)                  // by label (PanelLabel)
    var playGreen = 0
    var heldKeys = 0                            // the core's (the unit's, the screen's, host notes)
    var heldLabels = 0
    var touchedKeys = 0                         // held on this screen now (drawn at once)
    var touchedLabels = 0
    var booted = false
    var version by mutableIntStateOf(0)
        internal set

    fun keyDown(k: Int) = ((heldKeys or touchedKeys) and (1 shl k)) != 0
    fun labelDown(l: Int) = ((heldLabels or touchedLabels) and (1 shl l)) != 0
    internal fun changed() { version++ }
}

/** live audio & CPU telemetry read from the engine every frame (isolated so only the status pill recomposes) */
class TelemetryFeed {
    var vuL by mutableFloatStateOf(0f)
        internal set
    var vuR by mutableFloatStateOf(0f)
        internal set
    var cpuPct by mutableIntStateOf(0)
        internal set
    var coreLoadPct by mutableIntStateOf(0)
        internal set
    var underruns by mutableIntStateOf(0)
        internal set

    fun update(packedVu: Int, stats: IntArray) {
        val l = ((packedVu ushr 8) and 0xFF) / 255f
        val r = (packedVu and 0xFF) / 255f
        if (abs(l - vuL) > 0.004f || (l == 0f && vuL != 0f)) vuL = l
        if (abs(r - vuR) > 0.004f || (r == 0f && vuR != 0f)) vuR = r
        if (stats.size >= 3) {
            if (stats[0] != cpuPct) cpuPct = stats[0]
            if (stats[1] != underruns) underruns = stats[1]
            if (stats[2] != coreLoadPct) coreLoadPct = stats[2]
        }
    }
}

/** the knobs: clockwise detents per role since power-on (pointer angles), MASTER */
class KnobFeed {
    val turns = IntArray(7)
    var master = 724                            // (a core's power-on value when the host gives none)
    var masterKnown = false
    var version by mutableIntStateOf(0)
        internal set
    internal fun changed() { version++ }
}

class PanelFeed(host: PanelEngine?) {
    var host: PanelEngine? = host
        private set

    /** the core's screen: one bitmap per active resolution updated in place; [frames] moves with each new frame */
    var bitmap: Bitmap by mutableStateOf(Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888))
        private set
    var image: ImageBitmap by mutableStateOf(bitmap.asImageBitmap())
        private set
    var displayWidth by mutableIntStateOf(240)
        private set
    var displayHeight by mutableIntStateOf(240)
        private set
    var fbCaps by mutableStateOf<IntArray?>(null)
        private set
    val supportsFb1: Boolean get() = fbCaps != null
    var hasTouch1 by mutableStateOf(false)
        private set
    var frames by mutableIntStateOf(0)
        private set
    val lights = PanelLights()
    val knobs = KnobFeed()
    val telemetry = TelemetryFeed()
    /** touch-input UX modes (synced from MidiSettings on faceplate mount & settings changes) */
    var touchMode by mutableStateOf(TouchMode.RELATIVE)
    var knobPrecision by mutableStateOf(KnobPrecision.NORMAL)
    var activeModifierPrecision by mutableStateOf<KnobPrecision?>(null)
    val effectivePrecision: KnobPrecision get() = activeModifierPrecision ?: knobPrecision
    var expressiveVelocity by mutableStateOf(true)
    /** active per-key press velocity (1..127, 0 when unpressed) for keybed glow feedback */
    val keyVelocities = IntArray(27)
    /** the running firmware's button names, read again when the engine's core or setting changes */
    var names by mutableStateOf(ButtonNames.STANDARD)
        private set
    /** (A6) who holds a key or a button: this screen's touches, or the OMX-27 */
    enum class Source { SCREEN, OMX }
    /** (A6) MIDI learn's state: while on, a touch picks a control instead of playing it */
    val learn = LearnFeed()
    val toast = ToastCenter()
    val pickup = PickupFeed()
    val learnActive: Boolean get() = learn.active
    /** every poll (MIDI learn takes its messages here) */
    var onTick: (() -> Unit)? = null
    /** each new screen frame (A4's thumbnails): the RGBA buffer, valid during the call */
    var onFrame: ((ByteBuffer) -> Unit)? = null
    /** a knob turned (or MASTER moved) by a touch on this screen */
    var onKnobTouched: ((PanelKnob) -> Unit)? = null

    private val rgba: ByteBuffer = ByteBuffer.allocateDirect(RfmEngine.FB1_MAX_W * RfmEngine.FB1_MAX_H * 4).order(ByteOrder.nativeOrder())
    private val previewDims = IntArray(2) { 240 }
    private val panelBuf = IntArray(56)
    private val telemetryBuf = IntArray(3)
    private var settingsSynced = false
    private var touchModeOverridden = false
    private var velocityOverridden = false
    private var panelSeq = 0
    private var previewSeq = 0
    private var namesGen = -1
    private val keyTouches = IntArray(27)
    private var omxKeys = 0                                     // the OMX-27's
    private var screenLabels = 0
    private var omxLabels = 0
    private var lastPanelPoll = -1L
    private var masterPot = -1                                  // (rfme_panel's, as last seen)
    private var pickupSeq: Int? = null
    private val localUntil = LongArray(8)

    fun attach(h: PanelEngine?) {
        host = h
        fbCaps = h?.fbCaps()
        hasTouch1 = h?.hasTouch1() == true
        panelSeq = 0
        previewSeq = 0
        namesGen = -1
        pickupSeq = null
    }

    fun updateTouchMode(mode: TouchMode) {
        touchMode = mode
        touchModeOverridden = true
    }

    fun updateExpressiveVelocity(on: Boolean) {
        expressiveVelocity = on
        velocityOverridden = true
    }

    internal fun syncSettingsFromPrefs(prefs: SharedPreferences?) {
        if (settingsSynced || prefs == null) return
        settingsSynced = true
        val json = prefs.getString(MidiSettings.PREFS_KEY, null) ?: return
        val s = MidiSettings.fromJson(json)
        if (!touchModeOverridden) touchMode = s.touchMode
        if (!velocityOverridden) expressiveVelocity = s.expressiveVelocity
    }

    /** (fb1) request a display resolution (e.g. 480x272 or 240x240) when the booted core supports fb1 */
    fun fbResize(w: Int, h: Int): Boolean = host?.fbResize(w, h) == true

    /** (touch1) forward a direct screen touch in core framebuffer pixel coordinates */
    fun touch(kind: Int, x: Int, y: Int, pointerId: Int = 0) {
        if (hasTouch1) host?.touch(kind, x, y, pointerId)
    }

    // ---- in (the same path as the FM-1's events)

    private fun event(type: Int, index: Int, value: Int) {
        if (index < 0) return
        host?.event(type, index, value)
    }

    /** convenience wrapper for key down/up with optional velocity (1..127; 0 = engine default) */
    fun key(k: Int, down: Boolean, vel: Int = 0, source: Source = Source.SCREEN) {
        if (down) keyDown(k, source, vel) else keyUp(k, source)
    }

    /** a finger (or the OMX-27) down on note key [k] (several fingers on one key: one press) */
    fun keyDown(k: Int, source: Source = Source.SCREEN, vel: Int = 0) {
        if (k !in 0 until 27) return
        val was = keyHeld(k)
        when (source) {
            Source.SCREEN -> keyTouches[k]++
            Source.OMX -> omxKeys = omxKeys or (1 shl k)
        }
        if (was) return
        val clampedVel = if (vel > 0) vel.coerceIn(1, 127) else 0
        keyVelocities[k] = if (clampedVel > 0) clampedVel else 100
        lights.touchedKeys = lights.touchedKeys or (1 shl k)
        lights.changed()
        if (source == Source.SCREEN) {
            host?.key(k, true, clampedVel)
        } else {
            event(RfmEngine.EV_KEY, k, 1)
        }
    }

    fun keyUp(k: Int, source: Source = Source.SCREEN) {
        if (k !in 0 until 27) return
        when (source) {
            Source.SCREEN -> { if (keyTouches[k] == 0) return; keyTouches[k]-- }
            Source.OMX -> { if (omxKeys and (1 shl k) == 0) return; omxKeys = omxKeys and (1 shl k).inv() }
        }
        if (keyHeld(k)) return
        keyVelocities[k] = 0
        lights.touchedKeys = lights.touchedKeys and (1 shl k).inv()
        lights.changed()
        if (source == Source.SCREEN) {
            host?.key(k, false, 0)
        } else {
            event(RfmEngine.EV_KEY, k, 0)
        }
    }

    private fun keyHeld(k: Int) = keyTouches[k] > 0 || omxKeys and (1 shl k) != 0

    /** held by this source (tests, the views) */
    fun holdsKey(k: Int, source: Source = Source.SCREEN) =
        k in 0 until 27 && if (source == Source.SCREEN) keyTouches[k] > 0 else omxKeys and (1 shl k) != 0
    fun holds(l: PanelLabel, source: Source = Source.SCREEN) =
        ((if (source == Source.SCREEN) screenLabels else omxLabels) and (1 shl l.ordinal)) != 0

    /** a button by its label, through the panel's btn_id (the firmware's own map); down while any source holds it */
    fun button(l: PanelLabel, down: Boolean, source: Source = Source.SCREEN) {
        val bit = 1 shl l.ordinal
        val mine = if (source == Source.SCREEN) screenLabels else omxLabels
        if (((mine and bit) != 0) == down) return
        val was = ((screenLabels or omxLabels) and bit) != 0
        val now = if (down) mine or bit else mine and bit.inv()
        if (source == Source.SCREEN) screenLabels = now else omxLabels = now
        val held = ((screenLabels or omxLabels) and bit) != 0
        if (held == was) return
        lights.touchedLabels = if (held) lights.touchedLabels or bit else lights.touchedLabels and bit.inv()
        lights.changed()
        val id = host?.matrixButton(l.ordinal) ?: -1
        event(RfmEngine.EV_BUTTON, id, if (held) 1 else 0)
    }

    /** detents of an encoder (+ clockwise), by its knob role */
    fun turn(k: PanelKnob, detents: Int, source: Source = Source.SCREEN) {
        if (k == PanelKnob.MASTER || detents == 0) return
        val id = host?.matrixEncoder(k.ordinal) ?: -1
        var left = detents
        while (left != 0) {                                     // (int16 per event)
            val d = left.coerceIn(-1000, 1000)
            event(RfmEngine.EV_ENC, id, d)
            left -= d
        }
        knobs.turns[k.ordinal] += detents                       // (drawn at once; the snapshots confirm it)
        knobs.changed()
        localUntil[k.ordinal] = SystemClock.uptimeMillis() + LOCAL_HOLD_MS
        if (source == Source.SCREEN) onKnobTouched?.invoke(k)
    }

    /** the MASTER pot, absolute 0..1023 */
    fun master(v: Int, source: Source = Source.SCREEN) {
        val c = v.coerceIn(0, 1023)
        knobs.master = c
        knobs.masterKnown = true
        knobs.changed()
        localUntil[PanelKnob.MASTER.ordinal] = SystemClock.uptimeMillis() + LOCAL_HOLD_MS
        event(EV_MASTER, 0, c)
        if (source == Source.SCREEN) onKnobTouched?.invoke(PanelKnob.MASTER)
    }

    /** everything this source holds let go (the screen: the faceplate went away; the OMX-27: it left REMOTE mode) */
    fun releaseAll(source: Source = Source.SCREEN) {
        for (k in 0 until 27) if (holdsKey(k, source)) {
            if (source == Source.SCREEN) keyTouches[k] = 1
            keyUp(k, source)
        }
        for (l in PanelLabel.entries) if (holds(l, source)) button(l, false, source)
    }

    /** one channel message straight to the firmware's MIDI in (not mapped, no keys: the OMX-27's Keyboard view) */
    fun midiToFirmware(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        host?.midiIn(bytes, true)
    }

    /** one whole SysEx frame (F0 .. F7) straight to the firmware's MIDI in */
    fun sysexToFirmware(bytes: ByteArray): Boolean {
        if (bytes.size < 2 || bytes[0] != 0xF0.toByte() || bytes.last() != 0xF7.toByte()) return false
        return host?.sysexIn(bytes) == true
    }

    /** MASTER's pickup mark: a pot (0..1023) waiting to reach MASTER; first: say so (the OMX-27's K5) */
    fun pickupAt(pot: Int, at: Int, first: Boolean) {
        pickup.show(pot, SystemClock.uptimeMillis())
        if (first) toast.show(PickupFeed.text(at), seconds = 3.0)
    }

    // ---- out

    /** reads the engine's newest panel state and screen (cheap when nothing changed) */
    fun poll() {
        val h = host ?: return
        pollPanel(h)
        telemetry.update(h.telemetry(telemetryBuf), telemetryBuf)
        val now = SystemClock.uptimeMillis()
        pickup.expire(now)
        toast.expire(now)
        val g = h.buttonNamesGen
        if (g != namesGen) {
            namesGen = g
            fbCaps = h.fbCaps()
            hasTouch1 = h.hasTouch1()
            val n = h.buttonNames()
            if (n != names) names = n
        }
        onTick?.invoke()
        rgba.clear()
        val s = h.previewEx(previewSeq, rgba, previewDims)
        if (s != previewSeq && s != 0) {
            previewSeq = s
            val pw = previewDims[0].coerceIn(1, RfmEngine.FB1_MAX_W)
            val ph = previewDims[1].coerceIn(1, RfmEngine.FB1_MAX_H)
            if (pw != displayWidth || ph != displayHeight) {
                val nb = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                bitmap = nb
                image = nb.asImageBitmap()
                displayWidth = pw
                displayHeight = ph
            }
            rgba.limit(pw * ph * 4)
            rgba.rewind()
            bitmap.copyPixelsFromBuffer(rgba)
            frames++
            if (pw == 240 && ph == 240) {
                rgba.rewind()
                onFrame?.invoke(rgba)
            }
        }
    }

    private fun pollPanel(h: PanelEngine) {
        lastPanelPoll = SystemClock.uptimeMillis()
        val seq = h.panel(panelBuf)
        if (seq != panelSeq) {
            panelSeq = seq
            apply(panelBuf)
        } else if (lights.booted && panelBuf[I_BOOTED] == 0) {
            apply(panelBuf)
        }
    }

    /** the panel state alone (the LEDs, what is held, the knobs), unless it was read in the last [ageMs] (the
     *  OMX-27 reads the LEDs with no faceplate on screen) */
    fun pollPanel(ageMs: Long) {
        val h = host ?: return
        if (SystemClock.uptimeMillis() - lastPanelPoll >= ageMs) pollPanel(h)
    }

    /** a panel snapshot (RfmEngine.panel's 56 ints) applied (tests call it directly; [now] in ms) */
    fun apply(p: IntArray, now: Long = SystemClock.uptimeMillis()) {
        // a learned MASTER pot waiting: its mark, and a word each time one starts waiting
        if (p[I_MASTER_POT] != masterPot) {
            masterPot = p[I_MASTER_POT]
            if (masterPot >= 0) pickup.show(masterPot, now) else pickup.hide()
        }
        val ps = p[I_PICKUP_SEQ]
        if (pickupSeq != null && pickupSeq != ps && p[I_MASTER_POT] >= 0) toast.show(PickupFeed.text(p[I_MASTER]), seconds = 3.0)
        pickupSeq = ps
        val booted = p[I_BOOTED] != 0
        var changed = false
        if (booted != lights.booted) { lights.booted = booted; changed = true }
        for (i in 0 until 27) {
            val v = if (booted) p[I_KEY_LED + i] else 0
            if (lights.keys[i] != v) { lights.keys[i] = v; changed = true }
        }
        for (i in 0 until 14) {
            val v = if (booted) p[I_BTN_LED + i] else 0
            if (lights.buttons[i] != v) { lights.buttons[i] = v; changed = true }
        }
        if (p[I_PLAY_GREEN] != lights.playGreen) { lights.playGreen = p[I_PLAY_GREEN]; changed = true }
        if (p[I_KEYS] != lights.heldKeys) { lights.heldKeys = p[I_KEYS]; changed = true }
        if (p[I_LABELS] != lights.heldLabels) { lights.heldLabels = p[I_LABELS]; changed = true }
        if (changed) lights.changed()
        if (!booted) return
        val t = SystemClock.uptimeMillis()
        var kc = false
        for (r in 0 until 7) {
            if (localUntil[r] > t) continue                   // (a turn here not applied yet)
            if (knobs.turns[r] != p[I_ENC + r]) { knobs.turns[r] = p[I_ENC + r]; kc = true }
        }
        if (localUntil[PanelKnob.MASTER.ordinal] <= t && (p[I_MASTER] != knobs.master || !knobs.masterKnown)) {
            knobs.master = p[I_MASTER]
            knobs.masterKnown = true
            kc = true
        }
        if (kc) knobs.changed()
    }

    companion object {
        const val EV_MASTER = 4                     // RFMC_EV_MASTER
        const val LOCAL_HOLD_MS = 250L
        // RfmEngine.panel's layout
        const val I_SEQ = 0
        const val I_KEYS = 1
        const val I_LABELS = 2
        const val I_ENC = 3
        const val I_MASTER = 10
        const val I_BOOTED = 11
        const val I_PLAY_GREEN = 12
        const val I_MASTER_POT = 13
        const val I_PICKUP_SEQ = 14
        const val I_KEY_LED = 15
        const val I_BTN_LED = 42

        /** RfmEngine.buttonNamesText's lines into the names (ButtonNames' rules) */
        fun parseNames(text: String): ButtonNames {
            val l = text.split("\n")
            if (l.size < 17) return ButtonNames.STANDARD
            val loaded = l[1] == "1"
            val use = l[2] == "1"
            return ButtonNames(if (loaded) l.subList(3, 17) else null, use)
        }
    }
}
