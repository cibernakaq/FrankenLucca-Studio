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
import com.quixotic7.remotefm1.cart.CoreCartTransport
import com.quixotic7.remotefm1.midi.MidiSettings
import com.quixotic7.remotefm1.midi.TouchMode
import com.quixotic7.remotefm1.midi.VelocityCurve
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSysExReply
import org.json.JSONObject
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
    /** (fb1) dynamic RGBA preview into [buf] (up to 800 x 600 x 4) and active [dims] = [w, h]; its seq */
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
    /** True when host SysEx telemetry polling is allowed (no Web Manager or Cart transfer owns MIDI out). */
    fun canPollTelem(): Boolean = true
    /** Enables or disables engine MIDI-out capture for host telemetry. */
    fun setTelemEnabled(on: Boolean) {}
    /** Drains incoming whole SysEx frames from the firmware when telemetry owns MIDI out. */
    fun takeSysEx(): List<ByteArray> = emptyList()
    /** Wave 2B: User DSP .wasm runtime hooks on the host engine. */
    fun userDspLoad(path: String): String? = null
    fun userDspLoadBytes(bytes: ByteArray, label: String): String? = null
    fun userDspLoadBytesWithMeta(bytes: ByteArray, label: String, metaJson: String): String? = userDspLoadBytes(bytes, label)
    fun userDspUnload() {}
    fun userDspSetParam(idx: Int, v01: Float) {}
    fun userDspSetBypass(bypass: Boolean) {}
    fun userDspSetMode(mode: Int) {}
    fun userDspSetMidiConfig(channelMode: Int, polyVoices: Int, dryWet: Float) {}
    fun userDspSetMpeBendRange(semis: Int) {}
    fun userDspSetParamCc(idx: Int, cc: Int) {}
    fun userDspPushMidi(status: Int, d1: Int, d2: Int) {}
    fun userDspStatusJson(): JSONObject? = null
    fun neuralSet(model: Int, drive01: Float, bias01: Float) {}
    fun injectRaveLatent(track: Int, latent: FloatArray): Boolean = false
    fun injectRaveSpectral64(track: Int, h64: FloatArray?, n16: FloatArray?, disp: Float): Boolean = false
    fun injectNwdfProfile(track: Int, p6: FloatArray?): Boolean = false
    fun genoCmd(track: Int, cmd: Int, argA: Int = 0, argB: Int = 0): Int = -1
    fun genoStatus(track: Int, out12: IntArray): Int = 0
    fun genoMatchWavLoad(track: Int, pcm: FloatArray, sr: Int): Int = 0
    fun genoMatchWavStep(track: Int, mut01: Float): Int = 0
    fun dslEvalPatch(track: Int, src: String): String = "ERR:Core unavailable"
    fun dslCompileSynth(track: Int, src: String): String = "ERR:Core unavailable"
    fun morphoRdSet(track: Int, impact: Int, traj: Int, manualPos: Int): Int = -1
    fun xmorphSet(en: Boolean, ta: Int, tb: Int, mode: Int, traj: Int, mirror: Boolean, pos: Int, rate: Int, depth: Int): Int = -1
    fun xmorphStatus(): IntArray = IntArray(10)
    fun sarticSet(track: Int, tech: Int, pickPos: Int, depth: Int, flags: Int): Int = -1
    fun sarticTrigger(track: Int, tech: Int): Int = -1
    /** v5.26: Lock-free 40-float 60 fps RT modulation telemetry (zero alloc). */
    fun rtTelem(out: FloatArray): Int = 0
    fun rtNotes(out: IntArray): Int = 0
}

/** the app's engine as the faceplate sees it */
class EnginePanel(
    private val e: RfmEngine,
    private val telemAllowed: () -> Boolean = { true },
    private val setTelemOut: (Boolean) -> Unit = {},
    private val drainSysEx: () -> List<ByteArray> = { emptyList() },
) : PanelEngine {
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
    override fun canPollTelem(): Boolean = telemAllowed()
    override fun setTelemEnabled(on: Boolean) = setTelemOut(on)
    override fun takeSysEx(): List<ByteArray> = drainSysEx()
    override fun userDspLoad(path: String) = e.userDspLoad(path)
    override fun userDspLoadBytes(bytes: ByteArray, label: String) = e.userDspLoadBytes(bytes, label)
    override fun userDspLoadBytesWithMeta(bytes: ByteArray, label: String, metaJson: String) =
        e.userDspLoadBytesWithMeta(bytes, label, metaJson)
    override fun userDspUnload() = e.userDspUnload()
    override fun userDspSetParam(idx: Int, v01: Float) = e.userDspSetParam(idx, v01)
    override fun userDspSetBypass(bypass: Boolean) = e.userDspSetBypass(bypass)
    override fun userDspSetMode(mode: Int) = e.userDspSetMode(mode)
    override fun userDspSetMidiConfig(channelMode: Int, polyVoices: Int, dryWet: Float) =
        e.userDspSetMidiConfig(channelMode, polyVoices, dryWet)
    override fun userDspSetMpeBendRange(semis: Int) = e.userDspSetMpeBendRange(semis)
    override fun userDspSetParamCc(idx: Int, cc: Int) = e.userDspSetParamCc(idx, cc)
    override fun userDspPushMidi(status: Int, d1: Int, d2: Int) = e.userDspPushMidi(status, d1, d2)
    override fun userDspStatusJson(): JSONObject? = e.userDspStatusJson()
    override fun neuralSet(model: Int, drive01: Float, bias01: Float) = e.neuralSet(model, drive01, bias01)
    override fun injectRaveLatent(track: Int, latent: FloatArray): Boolean = e.injectRaveLatent(track, latent)
    override fun injectRaveSpectral64(track: Int, h64: FloatArray?, n16: FloatArray?, disp: Float): Boolean =
        e.injectRaveSpectral64(track, h64, n16, disp)
    override fun injectNwdfProfile(track: Int, p6: FloatArray?): Boolean = e.injectNwdfProfile(track, p6)
    override fun genoCmd(track: Int, cmd: Int, argA: Int, argB: Int): Int = e.genoCmd(track, cmd, argA, argB)
    override fun genoStatus(track: Int, out12: IntArray): Int = e.genoStatus(track, out12)
    override fun genoMatchWavLoad(track: Int, pcm: FloatArray, sr: Int): Int = e.genoMatchWavLoad(track, pcm, sr)
    override fun genoMatchWavStep(track: Int, mut01: Float): Int = e.genoMatchWavStep(track, mut01)
    override fun dslEvalPatch(track: Int, src: String): String = e.dslEvalPatch(track, src)
    override fun dslCompileSynth(track: Int, src: String): String = e.dslCompileSynth(track, src)
    override fun morphoRdSet(track: Int, impact: Int, traj: Int, manualPos: Int): Int = e.morphoRdSet(track, impact, traj, manualPos)
    override fun xmorphSet(en: Boolean, ta: Int, tb: Int, mode: Int, traj: Int, mirror: Boolean, pos: Int, rate: Int, depth: Int): Int =
        e.xmorphSet(en, ta, tb, mode, traj, mirror, pos, rate, depth)
    override fun xmorphStatus(): IntArray = e.xmorphStatus()
    override fun sarticSet(track: Int, tech: Int, pickPos: Int, depth: Int, flags: Int): Int =
        e.sarticSet(track, tech, pickPos, depth, flags)
    override fun sarticTrigger(track: Int, tech: Int): Int = e.sarticTrigger(track, tech)
    override fun rtTelem(out: FloatArray): Int = e.rtTelem(out)
    override fun rtNotes(out: IntArray): Int = e.rtNotes(out)
}

/**
 * Pure Kotlin (JVM-testable) Workstation SysEx telemetry poller (`ED_CRV` ops 112/113/114).
 * Manages core-boot / page-tap / knob-change throttled `requestTelem()` scheduling, incoming SysEx
 * decoding into [telemUi], and priority yielding whenever a Web Manager or Cart transport owns MIDI out.
 */
class WorkstationTelemPoller(private val throttleMs: Long = PanelFeed.TELEM_THROTTLE_MS) {
    var telemUi: FaceplateUi? = null
    var telemPaused: Boolean = false
    var v090Enabled: Boolean = false
    var onReply: ((WorkstationSysExReply) -> Unit)? = null
    var onMidiFileReply: ((WorkstationSysExReply) -> Unit)? = null
    var onPresetReply: ((PresetSysExReply) -> Unit)? = null
    var telemUpdates: Int = 0
        private set
    var v090Updates: Int = 0
        private set
    @Volatile var lmidUploadAckGen: Long = 0L
        private set
    @Volatile var lastLmidUploadAck: WorkstationSysExReply.LinearMidiUploadAck? = null
        private set

    private var telemEnabled = false
    private var lastBooted = false
    private var lastNamesGen = -1
    private var firstTelemArrived = false
    private var dirty = false
    private var v090Dirty = false
    private var lastReqMs = -1L
    private var lastV090ReqMs = -1L
    private val armRetryMs = maxOf(throttleMs * 3L, 360L)
    private val v090IntervalMs = maxOf(throttleMs * 2L, 250L)

    fun requestRefresh(immediate: Boolean = false) {
        dirty = true
        if (immediate) lastReqMs = -1L
    }

    fun requestV090Refresh(immediate: Boolean = false) {
        v090Dirty = true
        if (immediate) lastV090ReqMs = -1L
    }

    fun reset() {
        dirty = false
        v090Dirty = false
        lastReqMs = -1L
        lastV090ReqMs = -1L
        lastBooted = false
        lastNamesGen = -1
        firstTelemArrived = false
        telemEnabled = false
        telemUi?.clearWorkstationTelemetry()
    }

    fun poll(
        booted: Boolean,
        namesGen: Int,
        nowMs: Long,
        canPollHost: Boolean,
        setTelemEnabled: (Boolean) -> Unit,
        sendSysEx: (ByteArray) -> Boolean,
        takeSysEx: () -> List<ByteArray>,
    ): Boolean {
        val ready = booted && namesGen > 0
        if (ready && (!lastBooted || namesGen != lastNamesGen)) {
            lastBooted = true
            lastNamesGen = namesGen
            firstTelemArrived = false
            telemUi?.clearWorkstationTelemetry()
            dirty = true
            v090Dirty = true
            lastReqMs = -1L
            lastV090ReqMs = -1L
        } else if (!booted && lastBooted) {
            lastBooted = false
            lastNamesGen = -1
            firstTelemArrived = false
            dirty = false
            v090Dirty = false
            telemUi?.clearWorkstationTelemetry()
        }

        val allowed = ready && !telemPaused && !CoreCartTransport.running && canPollHost
        if (allowed != telemEnabled) {
            telemEnabled = allowed
            setTelemEnabled(allowed)
            if (allowed) {
                dirty = true
                v090Dirty = true
                lastReqMs = -1L
                lastV090ReqMs = -1L
            }
        }
        if (!allowed) return false

        if (!firstTelemArrived && (lastReqMs < 0L || nowMs - lastReqMs >= armRetryMs)) {
            dirty = true
        }

        if (dirty && (lastReqMs < 0L || nowMs - lastReqMs >= throttleMs)) {
            if (sendSysEx(WorkstationSysEx.requestTelem(arm = true))) {
                dirty = false
            }
            lastReqMs = nowMs
        }

        val v090Due = v090Enabled && (
            (v090Dirty && (lastV090ReqMs < 0L || nowMs - lastV090ReqMs >= throttleMs)) ||
                (lastV090ReqMs < 0L || nowMs - lastV090ReqMs >= v090IntervalMs)
            )
        if (v090Due) {
            if (sendSysEx(WorkstationSysEx.stateV090Query())) {
                v090Dirty = false
            }
            sendSysEx(WorkstationSysEx.perfQuadQuery())
            lastV090ReqMs = nowMs
        }

        var gotTelem = false
        val msgs = takeSysEx()
        for (msg in msgs) {
            val reply = parseWorkstationSysExReply(msg)
            if (reply == null) {
                val presetReply = PresetCatalog.parseOp83Or84Reply(msg)
                if (presetReply != null) {
                    telemUi?.applyPresetSysExReply(presetReply)
                    if ((presetReply is PresetSysExReply.Op83LibLoadAck && presetReply.ok) ||
                        (presetReply is PresetSysExReply.Op83StreamCommitAck && presetReply.ok)
                    ) {
                        dirty = true
                        v090Dirty = true
                    }
                    onPresetReply?.invoke(presetReply)
                }
                continue
            }
            telemUi?.applyWorkstationReply(reply)
            when (reply) {
                is WorkstationSysExReply.Telemetry -> {
                    firstTelemArrived = true
                    telemUpdates++
                    gotTelem = true
                }
                is WorkstationSysExReply.Compare -> if (reply.ok) {
                    dirty = true
                    v090Dirty = true
                }
                is WorkstationSysExReply.XyzEngineSchema,
                is WorkstationSysExReply.WaveScanState,
                is WorkstationSysExReply.MosaicEmbedStatus,
                is WorkstationSysExReply.WseqCfgState,
                is WorkstationSysExReply.WseqStepState,
                is WorkstationSysExReply.SeedsCfgState,
                is WorkstationSysExReply.SeedsWpState,
                is WorkstationSysExReply.VectorEnvState,
                is WorkstationSysExReply.TonewheelB3State,
                is WorkstationSysExReply.SubharmDivState,
                is WorkstationSysExReply.MorphoRdState,
                is WorkstationSysExReply.GuitarArticState,
                is WorkstationSysExReply.CoreEngPagesState,
                is WorkstationSysExReply.CorePageSlotsState,
                is WorkstationSysExReply.ConvlIrStatus,
                is WorkstationSysExReply.FlavourStatus,
                is WorkstationSysExReply.NoteLockStatus,
                is WorkstationSysExReply.ModRingsStatus,
                is WorkstationSysExReply.FxMasterTelem,
                is WorkstationSysExReply.QuickJumpPages,
                is WorkstationSysExReply.PerfQuad -> Unit
                is WorkstationSysExReply.QuickJumpAck -> if (reply.ok) {
                    dirty = true
                    v090Dirty = true
                }
                is WorkstationSysExReply.ResetAck -> if (reply.ok) {
                    dirty = true
                    v090Dirty = true
                }
                is WorkstationSysExReply.Control -> if (reply.ok) {
                    v090Dirty = true
                }
                is WorkstationSysExReply.DawCtrlState -> if (reply.ok && (reply.sub == 2 || reply.sub == 3)) {
                    dirty = true
                    v090Dirty = true
                }
                is WorkstationSysExReply.TrackConfigState -> if (reply.ok && reply.sub == 1) {
                    dirty = true
                    v090Dirty = true
                }
                is WorkstationSysExReply.V090State -> {
                    v090Updates++
                }
                is WorkstationSysExReply.V090ManualAck,
                is WorkstationSysExReply.V090QuickRecallAck -> {
                    dirty = true
                    v090Dirty = true
                }
                is WorkstationSysExReply.V090ConfigAck,
                is WorkstationSysExReply.V090VitalisAck -> {
                    v090Dirty = true
                }
                is WorkstationSysExReply.ModMatrixRange,
                is WorkstationSysExReply.ModMatrixSlotUpdated,
                is WorkstationSysExReply.ModMatrixCleared,
                is WorkstationSysExReply.FxPadAck,
                is WorkstationSysExReply.VitalisDualState,
                is WorkstationSysExReply.LfoChaosState,
                is WorkstationSysExReply.DrawFltState,
                is WorkstationSysExReply.MbNeuralState,
                is WorkstationSysExReply.NeuralTimbreState,
                is WorkstationSysExReply.VocoderDeckState,
                is WorkstationSysExReply.SceneMatrixState,
                is WorkstationSysExReply.UserDspState,
                is WorkstationSysExReply.VaproTriVcoState,
                is WorkstationSysExReply.MidiFileExportMeta,
                is WorkstationSysExReply.MidiFileChunk,
                is WorkstationSysExReply.MidiFileGmConfigAck,
                is WorkstationSysExReply.PresetFxState,
                is WorkstationSysExReply.VoxPro2State,
                is WorkstationSysExReply.Hyper8V2State,
                is WorkstationSysExReply.FaunaV2State,
                is WorkstationSysExReply.ModxCordsState,
                is WorkstationSysExReply.ModxCfgState,
                is WorkstationSysExReply.Ffb914State,
                is WorkstationSysExReply.ModxMutateAck,
                is WorkstationSysExReply.LinearMidiStatus,
                is WorkstationSysExReply.LinearMidiTransportAck,
                is WorkstationSysExReply.LinearMidiSeekAck,
                is WorkstationSysExReply.LinearMidiLoopAck,
                is WorkstationSysExReply.LinearMidiRouteAck,
                is WorkstationSysExReply.LinearMidiBatchMixAck,
                is WorkstationSysExReply.LinearMidiTrackInfo,
                is WorkstationSysExReply.LinearMidiUnloadAck,
                is WorkstationSysExReply.TransportPausedAck,
                is WorkstationSysExReply.SeqStateSyncReply,
                is WorkstationSysExReply.SeqStep10PageSummary,
                is WorkstationSysExReply.GrooveFeelReply,
                is WorkstationSysExReply.ChordCondReply,
                is WorkstationSysExReply.CanonPolyMpeReply -> {
                    onMidiFileReply?.invoke(reply)
                }
                is WorkstationSysExReply.LinearMidiUploadAck -> {
                    lastLmidUploadAck = reply
                    lmidUploadAckGen++
                    onMidiFileReply?.invoke(reply)
                }
                is WorkstationSysExReply.SmartMutateState,
                is WorkstationSysExReply.ArpProState,
                is WorkstationSysExReply.LinearMidiExtractAck,
                is WorkstationSysExReply.MidiFileImportAck -> {
                    dirty = true
                    v090Dirty = true
                    onMidiFileReply?.invoke(reply)
                }
            }
            onReply?.invoke(reply)
        }
        return gotTelem
    }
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

/** live audio, CPU & RAM telemetry read from the engine/OS every frame (isolated so only the status pill recomposes) */
class TelemetryFeed {
    var vuL by mutableFloatStateOf(0f)
        internal set
    var vuR by mutableFloatStateOf(0f)
        internal set
    var cpuPct by mutableIntStateOf(0)
        internal set
    var coreLoadPct by mutableIntStateOf(0)
        internal set
    var ramPct by mutableIntStateOf(0)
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

    fun updateRamPct(pct: Int) {
        val c = pct.coerceIn(0, 100)
        if (c != ramPct) ramPct = c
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

class PanelFeed(
    host: PanelEngine?,
    private val clockMs: () -> Long = { SystemClock.uptimeMillis() },
) {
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
    var velocityCurve by mutableStateOf(VelocityCurve.LINEAR)
    /** active per-key press velocity (1..127, 0 when unpressed) for keybed glow feedback */
    val keyVelocities = IntArray(27)
    /** the running firmware's button names, read again when the engine's core or setting changes */
    var names by mutableStateOf(ButtonNames.STANDARD)
        private set
    /** (A6) who holds a key or a button: this screen's touches */
    enum class Source { SCREEN }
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
    /** increments whenever an `ED_CRV op 113` live telemetry packet is decoded */
    var telemSeq by mutableIntStateOf(0)
        private set
    val telemPoller = WorkstationTelemPoller(TELEM_THROTTLE_MS).apply {
        v090Enabled = true
    }
    /** Workstation UI state updated automatically by [poll] when SysEx replies arrive */
    var telemUi: FaceplateUi?
        get() = telemPoller.telemUi
        set(value) { telemPoller.telemUi = value }
    /** pauses telemetry polling while ThemeEditor or another modal blocks faceplate interaction */
    var telemPaused: Boolean
        get() = telemPoller.telemPaused
        set(value) { telemPoller.telemPaused = value }
    /** optional listener invoked on every decoded `ED_CRV` 112/113/114 reply */
    var onWorkstationReply: ((WorkstationSysExReply) -> Unit)?
        get() = telemPoller.onReply
        set(value) { telemPoller.onReply = value }
    /** secondary listener invoked on `ED_CRV op 125` MIDI file import/export replies without replacing [onWorkstationReply] */
    var onMidiFileReply: ((WorkstationSysExReply) -> Unit)?
        get() = telemPoller.onMidiFileReply
        set(value) { telemPoller.onMidiFileReply = value }
    val lmidUploadAckGen: Long get() = telemPoller.lmidUploadAckGen
    val lastLmidUploadAck: WorkstationSysExReply.LinearMidiUploadAck? get() = telemPoller.lastLmidUploadAck

    private val rgba: ByteBuffer = ByteBuffer.allocateDirect(RfmEngine.FB1_MAX_W * RfmEngine.FB1_MAX_H * 4).order(ByteOrder.nativeOrder())
    private val previewDims = IntArray(2) { 240 }
    private val panelBuf = IntArray(56)
    private val telemetryBuf = IntArray(3)
    /** v5.26: Zero-alloc 60 fps RT modulation telemetry (read ONLY inside Canvas DrawScope). */
    val rtTelem = FloatArray(48)
    private val rtTelemTmp = FloatArray(48)
    private var rtTelemRawSeq = 0
    var rtTelemSeq by mutableIntStateOf(0)
    val rtNotes = IntArray(9)
    private val rtNotesTmp = IntArray(9)
    private var rtNotesRawSeq = 0
    var rtNotesSeq by mutableIntStateOf(0)
        internal set

    /** Firmware `song.octave` (-3..+3) decoded reactively from `rtNotes[8]` bits 10..14 (bit 14 = valid). */
    val fwOctave: Int
        get() = if (rtNotesSeq > 0 && (rtNotes[8] and (1 shl 14)) != 0) {
            (((rtNotes[8] ushr 10) and 0x0F) - 4).coerceIn(-3, 3)
        } else {
            0
        }

    /** Call strictly inside Canvas DrawScope to avoid Composable recompositions. */
    fun readWsKnobModDelta(index: Int): Int {
        rtTelemSeq
        if (index !in 0..7) return 0
        return (rtTelem[index] * 64f).toInt().coerceIn(-64, 63)
    }

    /** Call strictly inside Canvas DrawScope to avoid Composable recompositions. */
    fun readDeckModDelta(index: Int): Float {
        rtTelemSeq
        if (index !in 0..19) return 0f
        return rtTelem[8 + index].coerceIn(-1f, 1f)
    }
    private var settingsSynced = false
    private var touchModeOverridden = false
    private var velocityOverridden = false
    private var panelSeq = 0
    private var previewSeq = 0
    private var namesGen = -1
    private val keyTouches = IntArray(27)
    private var screenLabels = 0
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
        telemPoller.reset()
    }

    fun updateTouchMode(mode: TouchMode) {
        touchMode = mode
        touchModeOverridden = true
    }

    fun updateExpressiveVelocity(on: Boolean) {
        expressiveVelocity = on
        velocityOverridden = true
    }

    fun updateVelocityCurve(curve: VelocityCurve) {
        velocityCurve = curve
    }

    internal fun syncSettingsFromPrefs(prefs: SharedPreferences?) {
        if (settingsSynced || prefs == null) return
        settingsSynced = true
        val json = prefs.getString(MidiSettings.PREFS_KEY, null) ?: return
        val s = MidiSettings.fromJson(json)
        if (!touchModeOverridden) touchMode = s.touchMode
        if (!velocityOverridden) expressiveVelocity = s.expressiveVelocity
        velocityCurve = s.velocityCurve
    }

    /** (fb1) request a display resolution (e.g. 480x272 or 240x240) when the booted core supports fb1 */
    fun fbResize(w: Int, h: Int): Boolean = host?.fbResize(w, h) == true

    /** (touch1) forward a direct screen touch in core framebuffer pixel coordinates */
    fun touch(kind: Int, x: Int, y: Int, pointerId: Int = 0) {
        if (hasTouch1) {
            host?.touch(kind, x, y, pointerId)
            if (kind == RfmEngine.TOUCH_DOWN || kind == RfmEngine.TOUCH_UP) requestTelemRefresh()
        }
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

    /** a finger down on note key [k] (several fingers on one key: one press) */
    fun keyDown(k: Int, source: Source = Source.SCREEN, vel: Int = 0) {
        if (k !in 0 until 27) return
        val was = keyHeld(k)
        keyTouches[k]++
        if (was) return
        val clampedVel = if (vel > 0) velocityCurve.apply(vel) else 0
        keyVelocities[k] = if (clampedVel > 0) clampedVel else velocityCurve.apply(100)
        lights.touchedKeys = lights.touchedKeys or (1 shl k)
        lights.changed()
        host?.key(k, true, clampedVel)
    }

    fun keyUp(k: Int, source: Source = Source.SCREEN) {
        if (k !in 0 until 27) return
        if (keyTouches[k] == 0) return
        keyTouches[k]--
        if (keyHeld(k)) return
        keyVelocities[k] = 0
        lights.touchedKeys = lights.touchedKeys and (1 shl k).inv()
        lights.changed()
        host?.key(k, false, 0)
    }

    private fun keyHeld(k: Int) = keyTouches[k] > 0

    /** held by this source (tests, the views) */
    fun holdsKey(k: Int, source: Source = Source.SCREEN) = k in 0 until 27 && keyTouches[k] > 0
    fun holds(l: PanelLabel, source: Source = Source.SCREEN) = (screenLabels and (1 shl l.ordinal)) != 0

    /** a button by its label, through the panel's btn_id (the firmware's own map) */
    fun button(l: PanelLabel, down: Boolean, source: Source = Source.SCREEN) {
        val bit = 1 shl l.ordinal
        val was = (screenLabels and bit) != 0
        if (was == down) return
        screenLabels = if (down) screenLabels or bit else screenLabels and bit.inv()
        val held = (screenLabels and bit) != 0
        lights.touchedLabels = if (held) lights.touchedLabels or bit else lights.touchedLabels and bit.inv()
        lights.changed()
        val id = host?.matrixButton(l.ordinal) ?: -1
        event(RfmEngine.EV_BUTTON, id, if (held) 1 else 0)
        requestTelemRefresh()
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
        localUntil[k.ordinal] = clockMs() + LOCAL_HOLD_MS
        requestTelemRefresh()
        if (source == Source.SCREEN) onKnobTouched?.invoke(k)
    }

    /** the MASTER pot, absolute 0..1023 */
    fun master(v: Int, source: Source = Source.SCREEN) {
        val c = v.coerceIn(0, 1023)
        knobs.master = c
        knobs.masterKnown = true
        knobs.changed()
        localUntil[PanelKnob.MASTER.ordinal] = clockMs() + LOCAL_HOLD_MS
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

    /** Wave 2B: User DSP `.wasm` + Neural Analog Insert host hooks. */
    fun userDspLoad(path: String): String? = host?.userDspLoad(path)
    fun userDspLoadBytes(bytes: ByteArray, label: String = "user.wasm"): String? = host?.userDspLoadBytes(bytes, label)
    fun userDspLoadBytesWithMeta(bytes: ByteArray, label: String = "user.wasm", metaJson: String = ""): String? =
        host?.userDspLoadBytesWithMeta(bytes, label, metaJson)
    fun userDspUnload() { host?.userDspUnload() }
    fun userDspSetParam(idx: Int, v01: Float) { host?.userDspSetParam(idx, v01) }
    fun userDspSetBypass(bypass: Boolean) { host?.userDspSetBypass(bypass) }
    fun userDspSetMode(mode: Int) { host?.userDspSetMode(mode) }
    fun userDspSetMidiConfig(channelMode: Int, polyVoices: Int, dryWet: Float) {
        host?.userDspSetMidiConfig(channelMode, polyVoices, dryWet)
    }
    fun userDspSetMpeBendRange(semis: Int) { host?.userDspSetMpeBendRange(semis) }
    fun userDspSetParamCc(idx: Int, cc: Int) { host?.userDspSetParamCc(idx, cc) }
    fun userDspPushMidi(status: Int, d1: Int, d2: Int) { host?.userDspPushMidi(status, d1, d2) }
    fun userDspStatusJson(): JSONObject? = host?.userDspStatusJson()
    fun userDspStatus(): JSONObject? = userDspStatusJson()
    fun neuralSet(model: Int, drive01: Float, bias01: Float) { host?.neuralSet(model, drive01, bias01) }
    fun injectRaveLatent(track: Int, latent: FloatArray): Boolean = host?.injectRaveLatent(track, latent) ?: false
    fun injectRaveSpectral64(track: Int, h64: FloatArray?, n16: FloatArray?, disp: Float): Boolean =
        host?.injectRaveSpectral64(track, h64, n16, disp) ?: false
    fun injectNwdfProfile(track: Int, p6: FloatArray?): Boolean = host?.injectNwdfProfile(track, p6) ?: false
    fun genoCmd(track: Int, cmd: Int, argA: Int = 0, argB: Int = 0): Int = host?.genoCmd(track, cmd, argA, argB) ?: -1
    fun genoStatus(track: Int, out12: IntArray): Int = host?.genoStatus(track, out12) ?: 0
    fun genoMatchWavLoad(track: Int, pcm: FloatArray, sr: Int): Int = host?.genoMatchWavLoad(track, pcm, sr) ?: 0
    fun genoMatchWavStep(track: Int, mut01: Float): Int = host?.genoMatchWavStep(track, mut01) ?: 0
    fun dslEvalPatch(track: Int, src: String): String = host?.dslEvalPatch(track, src) ?: "ERR:Core unavailable"
    fun dslCompileSynth(track: Int, src: String): String = host?.dslCompileSynth(track, src) ?: "ERR:Core unavailable"
    fun morphoRdSet(track: Int, impact: Int, traj: Int, manualPos: Int): Int = host?.morphoRdSet(track, impact, traj, manualPos) ?: -1
    fun xmorphSet(en: Boolean, ta: Int, tb: Int, mode: Int, traj: Int, mirror: Boolean, pos: Int, rate: Int, depth: Int): Int =
        host?.xmorphSet(en, ta, tb, mode, traj, mirror, pos, rate, depth) ?: -1
    fun xmorphStatus(): IntArray = host?.xmorphStatus() ?: IntArray(10)
    fun sarticSet(track: Int, tech: Int, pickPos: Int, depth: Int, flags: Int): Int =
        host?.sarticSet(track, tech, pickPos, depth, flags) ?: -1
    fun sarticTrigger(track: Int, tech: Int): Int = host?.sarticTrigger(track, tech) ?: -1

    /** one whole SysEx frame (F0 .. F7) straight to the firmware's MIDI in */
    fun sysexToFirmware(bytes: ByteArray): Boolean {
        if (bytes.size < 2 || bytes[0] != 0xF0.toByte() || bytes.last() != 0xF7.toByte()) return false
        val ok = host?.sysexIn(bytes) == true
        if (ok && bytes.size >= 7 && bytes[4] == WorkstationSysEx.CMD_C) {
            when (bytes[5]) {
                WorkstationSysEx.CMD_P, WorkstationSysEx.CMD_RESET -> {
                    requestTelemRefresh()
                    requestV090Refresh()
                }
                WorkstationSysEx.CMD_V090 -> {
                    val subop = bytes[6].toInt() and 0x7F
                    if (subop == WorkstationSysEx.SUBOP_V090_MANUAL || subop == WorkstationSysEx.SUBOP_V090_QUICK_RECALL) {
                        requestTelemRefresh(immediate = true)
                        requestV090Refresh(immediate = true)
                    } else if (subop == WorkstationSysEx.SUBOP_V090_SET_CONFIG || subop == WorkstationSysEx.SUBOP_V090_VITALIS_AUDIO_WT) {
                        requestV090Refresh(immediate = true)
                    }
                }
                WorkstationSysEx.CMD_SMART_MUTATE -> {
                    val subop = bytes[6].toInt() and 0x7F
                    if (subop in 2..5) {
                        requestTelemRefresh(immediate = true)
                        requestV090Refresh(immediate = true)
                    }
                }
                WorkstationSysEx.CMD_ARP_PRO -> {
                    val act = bytes[6].toInt() and 0x7F
                    if (act == 2 || act == 3) {
                        requestTelemRefresh(immediate = true)
                    }
                }
                WorkstationSysEx.CMD_PRESET_FX -> {
                    if ((bytes[6].toInt() and 0x7F) == 1) {
                        requestTelemRefresh(immediate = true)
                    }
                }
            }
        }
        return ok
    }

    /** Schedules a throttled `WorkstationSysEx.requestTelem()` on the next [poll] cycle. */
    fun requestTelemRefresh(immediate: Boolean = false) {
        telemPoller.requestRefresh(immediate)
    }

    /** Schedules a throttled `WorkstationSysEx.stateV090Query()` on the next [poll] cycle. */
    fun requestV090Refresh(immediate: Boolean = false) {
        telemPoller.requestV090Refresh(immediate)
    }

    /** Clears live Workstation telemetry state (e.g. on core unload or switch). */
    fun resetWorkstationTelemetry() {
        telemPoller.reset()
    }

    /** MASTER's pickup mark: a pot (0..1023) waiting to reach MASTER; first: say so (the OMX-27's K5) */
    fun pickupAt(pot: Int, at: Int, first: Boolean) {
        pickup.show(pot, clockMs())
        if (first) toast.show(PickupFeed.text(at), seconds = 3.0)
    }

    // ---- out

    /** reads the engine's newest panel state and screen (cheap when nothing changed) */
    fun poll() {
        val h = host ?: return
        pollPanel(h)
        telemetry.update(h.telemetry(telemetryBuf), telemetryBuf)
        val tmSeq = h.rtTelem(rtTelemTmp)
        if (tmSeq != rtTelemRawSeq && tmSeq != 0) {
            rtTelemRawSeq = tmSeq
            var moved = false
            for (i in 0 until 48) {
                if (abs(rtTelemTmp[i] - rtTelem[i]) > 0.002f) {
                    rtTelem[i] = rtTelemTmp[i]
                    moved = true
                }
            }
            if (moved) rtTelemSeq++
        }
        val ntSeq = h.rtNotes(rtNotesTmp)
        if (ntSeq != rtNotesRawSeq && ntSeq != 0) {
            rtNotesRawSeq = ntSeq
            var changed = false
            for (i in 0 until 9) {
                if (rtNotesTmp[i] != rtNotes[i]) {
                    rtNotes[i] = rtNotesTmp[i]
                    changed = true
                }
            }
            if (changed) rtNotesSeq++
        }
        val now = clockMs()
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
        pollWorkstationTelem(h, g, now)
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

    private var lastModRingsPoll = 0L

    private fun pollWorkstationTelem(h: PanelEngine, namesGenNow: Int, now: Long) {
        val got = telemPoller.poll(
            booted = lights.booted,
            namesGen = namesGenNow,
            nowMs = now,
            canPollHost = h.canPollTelem(),
            setTelemEnabled = { h.setTelemEnabled(it) },
            sendSysEx = { h.sysexIn(it) },
            takeSysEx = { h.takeSysEx() },
        )
        if (got) telemSeq++
        if (lights.booted && now - lastModRingsPoll >= 120L) {
            lastModRingsPoll = now
            // Omit track byte -> core returns GET_MOD_RINGS for the active song.sel track
            h.sysexIn(byteArrayOf(
                WorkstationSysEx.SYSEX_START, WorkstationSysEx.ID_NON_COMMERCIAL,
                WorkstationSysEx.HDR_F, WorkstationSysEx.HDR_L, WorkstationSysEx.CMD_C,
                112, 12, WorkstationSysEx.SYSEX_END,
            ))
        }
    }

    private fun pollPanel(h: PanelEngine) {
        lastPanelPoll = clockMs()
        val seq = h.panel(panelBuf)
        if (seq != panelSeq) {
            panelSeq = seq
            apply(panelBuf, lastPanelPoll)
        } else if (lights.booted && panelBuf[I_BOOTED] == 0) {
            apply(panelBuf, lastPanelPoll)
        }
    }

    /** the panel state alone (the LEDs, what is held, the knobs), unless it was read in the last [ageMs] (the
     *  OMX-27 reads the LEDs with no faceplate on screen) */
    fun pollPanel(ageMs: Long) {
        val h = host ?: return
        if (clockMs() - lastPanelPoll >= ageMs) pollPanel(h)
    }

    /** a panel snapshot (RfmEngine.panel's 56 ints) applied (tests call it directly; [now] in ms) */
    fun apply(p: IntArray, now: Long = clockMs()) {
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
        val t = now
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
        const val TELEM_THROTTLE_MS = 120L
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
