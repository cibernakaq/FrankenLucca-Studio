// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import android.content.Context
import android.os.Build
import android.os.PerformanceHintManager
import android.os.Process
import org.json.JSONObject

/**
 * One FM-1 core engine (native/rfmcore: RFMEngine with its render-ahead core thread, the core loader, the Oboe
 * output), on the FM-1 [link] (which must outlive it) or headless (null). Control calls are for one thread (the main
 * thread or a test's); the clock's changes are serialised natively with the audio-control thread's ([streams]).
 * Close the engine only after its AudioControl has shut down.
 */
class RfmEngine(link: RfmLink? = null) : AutoCloseable {
    private var handle: Long = nativeCreate(link?.handle ?: 0L)

    /** Loads the core [id] (libfm1core_<id>.so); null on success, else the error. */
    fun load(id: String): String? = nativeLoad(handle, id).ifEmpty { null }

    /** Powers the core on from [flash] (null: a fresh flash). */
    fun boot(flash: ByteArray? = null): Boolean = nativeBoot(handle, flash)

    fun setClock(owner: Int) = nativeSetClock(handle, owner)

    /** Attached: the engine plays the link's panel and shows on the unit (Core mode); off: the link's test pattern. */
    fun attach(on: Boolean) = nativeAttach(handle, on)

    /** Tests: the echo core (its MIDI in back out as USB-MIDI packets, silence). */
    fun testLoadEcho(): Boolean = nativeTestLoadEcho(handle)

    /** FM1VST's MIDI settings: [keyChannel] (0 any, -1 off, 1..16), [transpose] octaves, key notes to the firmware, the map. */
    fun setMidi(keyChannel: Int = 0, transpose: Int = 0, keyNotesToFirmware: Boolean = false, useMap: Boolean = true) =
        nativeSetMidi(handle, keyChannel, transpose, keyNotesToFirmware, useMap)

    /** External MIDI note-on velocity curve: 0=Linear, 1=Soft, 2=Hard. */
    fun setMidiCurve(curve: Int) = nativeSetMidiCurve(handle, curve)

    /** Live Concert Mode native priority & thermal/CPU headroom boost. */
    fun setConcertMode(on: Boolean) = nativeSetConcertMode(handle, on)

    /** The core's MIDI out mode: [MIDI_OUT_OFF] (0), [MIDI_OUT_RENDER] (1, kept for [renderBlocks]), or [MIDI_OUT_CLOCK] (2, kept on every clock for web managers & host telemetry). */
    fun midiOutEnable(on: Int) = nativeMidiOutEnable(handle, on)

    fun setOffline(on: Boolean) = nativeSetOffline(handle, on)

    /**
     * Tests, with [CLOCK_AUDIO] and [setOffline] on: [count] renders of [frames] at [rate]; the core's MIDI out packets
     * (USB-MIDI, cin | b0 << 8 | b1 << 16 | b2 << 24) and the audio's RMS and peak into [level] if given.
     */
    fun renderBlocks(count: Int, frames: Int = 512, rate: Double = 44100.0, level: DoubleArray? = null): IntArray {
        val l = DoubleArray(3)
        val pk = nativeRenderBlocks(handle, count, frames, rate, l)
        if (level != null && level.size >= 2) {
            level[0] = if (l[1] > 0) kotlin.math.sqrt(l[0] / l[1]) else 0.0
            level[1] = l[2]
        }
        return pk
    }

    /** Note key 0..26 down or up, as the FM-1 sends it; [vel] 1..127, 0 the default. */
    fun key(key: Int, down: Boolean, vel: Int = 0): Boolean = nativeKey(handle, key, down, vel)

    /**
     * (Tests' synchronous path; the app uses [streams] on its audio-control thread.) Starts the Oboe stream on [deviceId] (0: Android's default, which the app never asks for: with an FM-1 on USB
     * that is the FM-1). [usbSafe]: a USB output the user picked (shared, no MMAP). [forbidden]: outputs it must not
     * end up on (the USB ones not picked; closed before a sample plays). Null on success, else the error.
     */
    fun startAudio(deviceId: Int = 0, usbSafe: Boolean = false, forbidden: IntArray = IntArray(0)): String? =
        nativeStartAudio(handle, deviceId, usbSafe, forbidden).ifEmpty { null }

    fun stopAudio(clockAfter: Int = CLOCK_TIMER) = nativeStopAudio(handle, clockAfter)

    // ---- the audio-control thread's streams (AudioControl.kt: each call may block in Android, never the main thread)
    /** The back end AudioControl drives: this engine's Oboe streams and its clock. */
    val streams: StreamBackend = object : StreamBackend {
        override fun open(out: AudioOut, forbidden: IntArray): StreamBackend.Opened =
            open(out, forbidden, exclusive = true, bufferBursts = 2, usbSafe = false)

        override fun open(out: AudioOut, forbidden: IntArray, exclusive: Boolean, bufferBursts: Int): StreamBackend.Opened =
            open(out, forbidden, exclusive, bufferBursts, usbSafe = false)

        override fun open(out: AudioOut, forbidden: IntArray, exclusive: Boolean, bufferBursts: Int, usbSafe: Boolean): StreamBackend.Opened {
            val h = LongArray(1)
            val effectiveUsbSafe = usbSafe || out.isFm1Usb
            val err = nativeStreamOpen(handle, out.id, effectiveUsbSafe, exclusive, bufferBursts.coerceIn(2, 6), forbidden, h).ifEmpty { null }
            return StreamBackend.Opened(h[0], err)
        }
        override fun start(handle: Long): String? = nativeStreamStart(handle).ifEmpty { null }
        override fun activate(handle: Long) = nativeStreamActivate(handle)
        override fun deactivate(handle: Long) = nativeStreamDeactivate(handle)
        override fun close(handle: Long) = nativeStreamClose(handle)
        override fun info(handle: Long, refresh: Boolean): StreamBackend.Info {
            val v = LongArray(11)
            nativeStreamInfo(handle, refresh, v)
            val api = if (v[6] == 2L) "AAudio" else if (v[6] == 1L) "OpenSL ES" else "?"
            val text = "$api ${if (v[7] == 0L) "exclusive" else "shared"}, performance ${v[8]}, MMAP ${v[5]}, " +
                "${v[9]} Hz, burst ${v[10]}" + if (v[4] != 0L) ", USB careful mode" else ""
            return StreamBackend.Info(v[0], v[2] != 0L, v[3].toInt(), text)
        }
        override fun claimClock(): Boolean = clockSwap(CLOCK_TIMER, CLOCK_AUDIO)
        override fun releaseClock() { clockSwap(CLOCK_AUDIO, CLOCK_TIMER) }
    }

    /** The clock to [to] only if it is [from] now (serialised with every other clock change); true: it moved. */
    fun clockSwap(from: Int, to: Int): Boolean = nativeClockSwap(handle, from, to)

    /** Tests: every stream close blocks [closeMs] inside, every open [openMs] before it opens (0 0: normal). */
    fun testAudioHang(closeMs: Int, openMs: Int = 0) = nativeTestAudioHang(handle, closeMs, openMs)

    /** Raw JSON status string (`rfme_status`, `rfmo_status`) to skip redundant `JSONObject` parses during polling. */
    fun statusRaw(): String = nativeStatus(handle)

    /** The engine's and the audio stream's status (rfme_status, rfmo_status). */
    fun status(): JSONObject = JSONObject(statusRaw())

    fun resetStats() = nativeResetStats(handle)

    /** Tests: [frames] frames at [rate] through the render-ahead ring, [buffer] frames per render; L R interleaved. */
    fun renderOffline(frames: Int, rate: Double = 48000.0, buffer: Int = 192): FloatArray? =
        nativeRenderOffline(handle, frames, rate, buffer)

    // ---- the flash image (A2)
    val flashSize: Int get() = nativeFlashSize(handle)

    /** A copy the clock made (every 30 device s when the flash changed, after [requestFlash], a power cycle's) into
     *  [out] (flash size bytes); true when there was one. */
    fun takeFlash(out: ByteArray): Boolean = nativeTakeFlash(handle, out)

    /** Asks the clock for flash_sync and a copy at its next between hook (then [takeFlash]). */
    fun requestFlash() = nativeRequestFlash(handle)

    /** The clock stopped, flash_sync, the image now into [out], the clock given back; true: done. */
    fun finalFlash(out: ByteArray): Boolean = nativeFinalFlash(handle, out)

    /** The firmware powered off and on again from its flash (which is then offered to [takeFlash]); null or the error. */
    fun powerCycle(): String? = nativePowerCycle(handle).ifEmpty { null }

    fun unload() = nativeUnload(handle)

    // ---- the caller's clock (tests: [setClock] CLOCK_CALLER)
    class Audio(val frames: Long, val rms: Double, val peak: Int, val hash: Long)

    /** [ms] device milliseconds on this thread, the sound measured (rfme_run_ms). */
    fun run(ms: Int): Audio {
        val a = DoubleArray(4)
        nativeRunMs(handle, ms, a)
        return Audio(a[0].toLong(), a[1], a[2].toInt(), a[3].toLong())
    }

    /** A panel event as the FM-1 sends it (EV_KEY / EV_BUTTON / EV_ENC, matrix ids). */
    fun event(type: Int, index: Int, value: Int): Boolean = nativeEvent(handle, type, index, value)

    /** A button by label (B_*) down or up. */
    fun button(label: Int, down: Boolean): Boolean = nativeMatrixButton(handle, label).let { it >= 0 && event(EV_BUTTON, it, if (down) 1 else 0) }

    /** A knob by role (E_*) turned [detents]. */
    fun knob(role: Int, detents: Int): Boolean = nativeMatrixEncoder(handle, role).let { it >= 0 && event(EV_ENC, it, detents) }

    /** A parameter's value, null when the core has none by that name; [anyClock]: the clock stopped for the read. */
    fun param(name: String, anyClock: Boolean = false): Int? =
        nativeParam(handle, name, anyClock).takeIf { it != Long.MIN_VALUE }?.toInt()

    /** FNV-1a of the LCD as it is now (CALLER or NONE). */
    val lcdHash: Int get() = nativeLcdHash(handle)

    /** The colours on the LCD last published. */
    val colours: Int get() = nativeColours(handle)

    /** Tests: what a device disconnect does to the Oboe stream (closed, `dead`, counted). */
    fun testDisconnect() = nativeTestDisconnect(handle)

    /** The LCD (240 x 240 RGBA) into [rgba] when it changed since [have]; returns its number. */
    fun preview(have: Int, rgba: ByteArray): Int = nativePreview(handle, have, rgba)

    // ---- A3: the faceplate's reads (ui/faceplate/PanelFeed.kt), every frame, no allocations
    /** The LCD (240 x 240 RGBA) into the direct buffer [rgba] when it changed since [have]; returns its number. */
    fun previewDirect(have: Int, rgba: java.nio.ByteBuffer): Int = nativePreviewDirect(handle, have, rgba)

    /** (fb1) Active RGBA preview (up to [FB1_MAX_W] x [FB1_MAX_H]) into direct [rgba]; fills [dims] = [w, h]. */
    fun previewEx(have: Int, rgba: java.nio.ByteBuffer, dims: IntArray): Int = nativePreviewEx(handle, have, rgba, dims)

    /** (fb1) Non-null [maxW, maxH] when the booted core exports rfm1_fb / rfm1_fb_resize; null otherwise. */
    fun fbCaps(out: IntArray = IntArray(2)): IntArray? = if (nativeFbCaps(handle, out)) out else null

    /** (fb1) Requests a framebuffer resize (e.g. 800x600) on the running core; false if unsupported. */
    fun fbResize(width: Int, height: Int): Boolean = nativeFbResize(handle, width, height)

    /** (touch1) True when the running core exports rfm1_touch. */
    fun hasTouch1(): Boolean = nativeHasTouch1(handle)

    /** (touch1) Forwards direct screen touch coordinates in core framebuffer pixel space. */
    fun touch(kind: Int, x: Int, y: Int, pointerId: Int = 0) = nativeTouch(handle, kind, x, y, pointerId)

    /** rfme_panel into [out] (56 ints, PanelFeed's layout); returns its seq (0: none yet). */
    fun panel(out: IntArray): Int = nativePanel(handle, out)
    /** v5.27: Lock-free 48-float 60 fps RT modulation telemetry (zero alloc); returns seq. */
    fun rtTelem(out: FloatArray): Int = if (out.size >= 48 && handle != 0L) nativeRtTelem(handle, out) else 0
    /** v5.27: Lock-free 9-int active notes & HOLD flags snapshot (zero alloc); returns seq. */
    fun rtNotes(out: IntArray): Int = if (out.size >= 9 && handle != 0L) nativeRtNotes(handle, out) else 0

    /** Lock-free audio/CPU telemetry: returns packed (vuL << 8) | vuR (0..255 each) and fills [out] = [cpuPct, underruns, coreLoadPct]. */
    fun telemetry(out: IntArray): Int = nativeTelemetry(handle, out)

    /** Moves when the running core or the button-names setting changed. */
    val buttonNamesGen: Int get() = nativeButtonNamesGen(handle)

    /** gen, loaded, use, then the 14 names (FM1P_B_* order), one per line. */
    fun buttonNamesText(): String = nativeButtonNames(handle)

    /** The matrix id of a button label (B_*), after boot; -1. */
    fun matrixButtonId(label: Int): Int = nativeMatrixButton(handle, label)

    /** The matrix encoder of a knob role (E_*), after boot; -1. */
    fun matrixEncoderId(role: Int): Int = nativeMatrixEncoder(handle, role)

    /** The "Firmware's button names" setting (rfme_set_button_names). */
    fun setButtonNames(use: Boolean) = nativeSetButtonNames(handle, use)

    // ---- A6: MIDI (controllers, learn, the learned map, a web manager)
    /** One channel message ([len] 1..3 bytes at [off]) as host MIDI (learn, the map, the keys, the rest to the
     *  firmware), or with [toFirmware] straight to the firmware's MIDI in. Any thread; true: queued. */
    fun midiIn(data: ByteArray, off: Int = 0, len: Int = data.size, toFirmware: Boolean = false): Boolean =
        nativeMidiIn(handle, data, off, len, toFirmware) == 1

    /** One whole SysEx (F0 .. F7) to the firmware's MIDI in; false: not one SysEx, or no room now (try again). */
    fun sysexIn(data: ByteArray): Boolean = nativeSysexIn(handle, data) == 1

    /** The learned map (5 ints per entry: src, channel 0..15, number, target, mode; MidiMap.entries) and the knob speed. */
    fun setMidiMap(entries: IntArray, speed: Float) = nativeSetMidiMap(handle, entries, entries.size / 5, speed)

    /** Learn armed: CCs and note-ons go to the learn queue instead of anywhere else. */
    fun learn(armed: Boolean) = nativeLearn(handle, armed)

    /** The next message learn took into [msg] (3 bytes); false: none. */
    fun learnTake(msg: ByteArray): Boolean = nativeLearnTake(handle, msg)

    /** The core's MIDI out packets (USB-MIDI) into [out]; how many (one reader at a time). */
    fun midiOutTake(out: IntArray): Int = nativeMidiOutTake(handle, out)

    // ---- speed (iOS 836a983, 3828820, 14c9b96, dfbc827: PerfGuard and the battery)
    /** The ring's headroom beyond one host buffer (rfme_set_latency; 6 ms by default, PerfGuard's per firmware). */
    fun setLatency(headroomUs: Int, minBufferFrames: Int = 0) = nativeSetLatency(handle, headroomUs, minBufferFrames)

    /** The core thread at audio priority (true, the default) or an ordinary high-priority thread (a Wasm core). */
    fun setRealtime(on: Boolean) = nativeSetRealtime(handle, on)

    private var batteryFrameMs = PerfGuard.DEFAULT_FRAME_MS
    private var perfFrameMs = PerfGuard.DEFAULT_FRAME_MS

    /** (the battery) how often the firmware redraws its screen: 15 ms normally, slower when nobody sees it; the
     *  slower of this and PerfGuard's rate is used (iOS CorePlayer.setFrameMs) */
    fun setFrameMs(ms: Int) {
        batteryFrameMs = ms
        nativeSetFrameMs(handle, maxOf(ms, perfFrameMs))
    }

    /** (PerfGuard) the screen rate this firmware keeps up with */
    fun setPerfFrameMs(ms: Int) {
        perfFrameMs = ms
        nativeSetFrameMs(handle, maxOf(batteryFrameMs, ms))
    }

    // ---- (ain1) live audio input (iOS 23bba90, c47ac4f)
    /** The running core: 0 takes no input, 1 its manifest "wants" ain1, 2 "needs" it. */
    val audioInMode: Int get() = nativeAinMode(handle)

    /** Input live or off; [latencyFrames] the round trip at 44.1 kHz (0 unknown); [targetFrames] the ring's level (0 keeps it). */
    fun audioInSet(on: Boolean, latencyFrames: Int, targetFrames: Int = 0) = nativeAinSet(handle, on, latencyFrames, targetFrames)

    /** Tests: interleaved stereo int16 at 44.1 kHz into the input ring. */
    fun audioInPush(stereo: ShortArray, frames: Int = stereo.size / 2) = nativeAinPush(handle, stereo, frames)

    /** Tests: float input at [rate] ([right] null: mono) through the engine's resampler to 44.1 kHz. */
    fun audioInPushF32(left: FloatArray, right: FloatArray?, frames: Int, rate: Double) =
        nativeAinPushF32(handle, left, right, frames, rate)

    /** (may block in Android: never the main thread) the input on [deviceId] (0: the default mic) feeding the
     *  engine's input ring; null or the error. RECORD_AUDIO must be granted. */
    fun inputStart(deviceId: Int = 0, preset: Int = 0, gain: Float = 2.5f): String? =
        nativeInputStart(handle, deviceId, preset, gain).ifEmpty { null }

    /** Real-time lock-free microphone input gain update (`0.5f..8.0f`). */
    fun inputSetGain(gain: Float) = nativeInputSetGain(handle, gain.coerceIn(0.5f, 8.0f))

    /** Non-blocking microphone input peak level (`0f..1f+`). */
    fun inputPeak(): Float = nativeInputPeak(handle)

    /** (may block) the input closed */
    fun inputStop() = nativeInputStop(handle)

    /** (may block) the input's own latency in ms; -1 unknown, -2 no input */
    fun inputLatencyMs(): Double = nativeInputLatencyMs(handle)

    // ---- tests: a phone's audio callback and CPU on the emulator
    /** rfme_render of [buffer] frames at [rate] every buffer period by the wall clock (the clock AUDIO) until [testPacedStop] */
    fun testPacedStart(buffer: Int, rate: Double = 48000.0): Boolean = nativeTestPacedStart(handle, buffer, rate)
    fun testPacedStop() = nativeTestPacedStop(handle)
    /** the core thread's every chunk takes [factor] times as long (a slower CPU) */
    fun testSlowdown(factor: Float) = nativeTestSlowdown(handle, factor)

    /** Tests, with [CLOCK_AUDIO] and [setOffline] on: [renderBlocks] with each MIDI out packet's frame (pairs: frame
     *  from the first render's start, packet) */
    fun renderMidiAt(count: Int, frames: Int = 512, rate: Double = 48000.0): IntArray =
        nativeRenderMidiAt(handle, count, frames, rate)

    // ---- Wave 2B: User DSP .wasm runner + Neural Analog Insert
    /** Loads a User DSP `.wasm` file at [path] into the engine's wasm3 sandbox; null on success, else error. */
    fun userDspLoad(path: String): String? = nativeUserDspLoad(handle, path).ifEmpty { null }

    /** Loads User DSP `.wasm` bytes into the engine's wasm3 sandbox; null on success, else error. */
    fun userDspLoadBytes(bytes: ByteArray, label: String = "user.wasm"): String? =
        nativeUserDspLoadBytes(handle, bytes, label).ifEmpty { null }

    /** Loads User DSP `.wasm` bytes with optional Faust/Heavy/Felucca metadata JSON; null on success, else error. */
    fun userDspLoadBytesWithMeta(bytes: ByteArray, label: String = "user.wasm", metaJson: String = ""): String? =
        nativeUserDspLoadBytesWithMeta(handle, bytes, label, metaJson).ifEmpty { null }

    fun userDspUnload() = nativeUserDspUnload(handle)
    fun userDspSetParam(idx: Int, v01: Float) = nativeUserDspSetParam(handle, idx, v01.coerceIn(0f, 1f))
    fun userDspSetBypass(bypass: Boolean) = nativeUserDspSetBypass(handle, bypass)
    fun userDspSetMode(mode: Int) = nativeUserDspSetMode(handle, mode)
    fun userDspSetMidiConfig(channelMode: Int, polyVoices: Int, dryWet: Float) =
        nativeUserDspSetMidiConfig(handle, channelMode, polyVoices, dryWet.coerceIn(0f, 1f))
    fun userDspSetMpeBendRange(semis: Int) =
        nativeUserDspSetMpeBendRange(handle, semis.coerceIn(2, 48))
    fun userDspSetParamCc(idx: Int, cc: Int) =
        nativeUserDspSetParamCc(handle, idx, cc)
    fun userDspPushMidi(status: Int, d1: Int, d2: Int) =
        nativeUserDspPushMidi(handle, status and 0xFF, d1 and 0x7F, d2 and 0x7F)
    fun userDspStatus(): JSONObject = JSONObject(nativeUserDspStatus(handle))
    fun userDspStatusJson(): JSONObject? = runCatching { userDspStatus() }.getOrNull()
    fun neuralSet(model: Int, drive01: Float, bias01: Float) =
        nativeNeuralSet(handle, model, drive01.coerceIn(0f, 1f), bias01.coerceIn(0f, 1f))

    /** Runs the Core C 3-tier 32-voice DSP stress benchmark (0=Quick, 1=Detailed, 2=Maximum) and returns JSON. */
    fun runStressBenchmark(tier: Int): String = nativeStressBenchRun(handle, tier.coerceIn(0, 2))

    /** Lock-free RAVE-AI latent vector injection into native core (`fl_rave_inject_latent`). */
    fun injectRaveLatent(track: Int, latent: FloatArray): Boolean =
        nativeRaveInjectLatent(handle, track.coerceIn(0, 7), latent)

    fun injectRaveSpectral64(track: Int, h64: FloatArray?, n16: FloatArray?, disp: Float): Boolean =
        nativeRaveInjectSpectral64(handle, track.coerceIn(0, 7), h64, n16, disp)

    fun injectNwdfProfile(track: Int, p6: FloatArray?): Boolean =
        nativeNwdfInjectProfile(handle, track.coerceIn(0, 7), p6)

    fun genoCmd(track: Int, cmd: Int, argA: Int = 0, argB: Int = 0): Int =
        nativeGenoCmd(handle, track.coerceIn(0, 7), cmd, argA, argB)

    fun genoStatus(track: Int, out12: IntArray): Int =
        nativeGenoStatus(handle, track.coerceIn(0, 7), out12)

    fun genoMatchWavLoad(track: Int, pcm: FloatArray, sr: Int): Int =
        nativeGenoMatchWavLoad(handle, track.coerceIn(0, 7), pcm, sr)

    fun genoMatchWavStep(track: Int, mut01: Float): Int =
        nativeGenoMatchWavStep(handle, track.coerceIn(0, 7), mut01)

    fun dslEvalPatch(track: Int, src: String): String =
        nativeDslEvalPatch(handle, track.coerceIn(0, 7), src)

    fun dslCompileSynth(track: Int, src: String): String =
        nativeDslCompileSynth(handle, track.coerceIn(0, 7), src)

    fun morphoRdSet(track: Int, impact: Int, traj: Int, manualPos: Int): Int =
        nativeMorphoRdSet(handle, track.coerceIn(0, 7), impact.coerceIn(0, 127), traj.coerceIn(0, 3), manualPos.coerceIn(0, 127))

    fun xmorphSet(en: Boolean, ta: Int, tb: Int, mode: Int, traj: Int, mirror: Boolean, pos: Int, rate: Int, depth: Int): Int =
        nativeXmorphSet(
            handle, if (en) 1 else 0, ta.coerceIn(0, 7), tb.coerceIn(0, 7),
            mode.coerceIn(0, 3), traj.coerceIn(0, 3), if (mirror) 1 else 0,
            pos.coerceIn(0, 127), rate.coerceIn(0, 127), depth.coerceIn(0, 127)
        )

    fun xmorphStatus(): IntArray = nativeXmorphStatus(handle)

    fun sarticSet(track: Int, tech: Int, pickPos: Int, depth: Int, flags: Int): Int =
        nativeSarticSet(handle, track.coerceIn(0, 7), tech.coerceIn(0, 9), pickPos.coerceIn(0, 127), depth.coerceIn(0, 127), flags and 0x0F)

    fun sarticTrigger(track: Int, tech: Int): Int =
        nativeSarticTrigger(handle, track.coerceIn(0, 7), tech.coerceIn(0, 9))

    override fun close() {
        if (handle != 0L) {
            nativeDestroy(handle)
            handle = 0L
        }
    }

    companion object {
        const val CLOCK_NONE = 0
        const val CLOCK_AUDIO = 1
        const val CLOCK_TIMER = 2
        const val CLOCK_CALLER = 3
        // RFMCore.h RFMC_EV_*, RFMEngine.h RFME_B_* / RFME_E_*
        const val EV_KEY = 1
        const val EV_BUTTON = 2
        const val EV_ENC = 3
        const val B_FX = 0; const val B_SEL = 1; const val B_ENV = 2; const val B_LFO = 3; const val B_EDIT = 4
        const val B_GLO = 5; const val B_HOME = 6; const val B_SAVE = 7; const val B_ARP = 8; const val B_SEQ = 9
        const val B_PLAY = 10; const val B_REC = 11; const val B_OCTDN = 12; const val B_OCTUP = 13
        const val E_SELECT = 0; const val E_ALGO = 1; const val E_PRESETS = 2; const val E_K1 = 3; const val E_K2 = 4
        const val E_K3 = 5; const val E_K4 = 6
        const val FB1_MAX_W = 800
        const val FB1_MAX_H = 600
        const val FB1_WIDE_W = 800
        const val FB1_WIDE_H = 600
        const val TOUCH_DOWN = 0
        const val TOUCH_MOVE = 1
        const val TOUCH_UP = 2
        const val TOUCH_CANCEL = 3
        const val MIDI_OUT_OFF = 0
        const val MIDI_OUT_RENDER = 1
        const val MIDI_OUT_CLOCK = 2

        init {
            NativeLibs.loadCore()
        }

        /** Finds the cores in [dir] (the app's nativeLibraryDir); returns how many. */
        fun scan(dir: String): Int = nativeScan(dir)

        /** {"cores": [{id, name, version, ...}], "errors": "..."} */
        fun cores(): JSONObject = JSONObject(nativeCores())

        @JvmStatic private external fun nativeScan(dir: String): Int
        @JvmStatic private external fun nativeCores(): String
        @JvmStatic private external fun nativeCreate(link: Long): Long
        @JvmStatic private external fun nativeAttach(h: Long, on: Boolean)
        @JvmStatic private external fun nativeTestLoadEcho(h: Long): Boolean
        @JvmStatic private external fun nativeSetMidi(h: Long, keyChannel: Int, transpose: Int, keyNotes: Boolean, useMap: Boolean)
        @JvmStatic private external fun nativeMidiOutEnable(h: Long, on: Int)
        @JvmStatic private external fun nativeSetOffline(h: Long, on: Boolean)
        @JvmStatic private external fun nativeRenderBlocks(h: Long, count: Int, frames: Int, rate: Double, level: DoubleArray): IntArray
        @JvmStatic private external fun nativeDestroy(h: Long)
        @JvmStatic private external fun nativeLoad(h: Long, id: String): String
        @JvmStatic private external fun nativeBoot(h: Long, flash: ByteArray?): Boolean
        @JvmStatic private external fun nativeSetClock(h: Long, owner: Int)
        @JvmStatic private external fun nativeKey(h: Long, key: Int, down: Boolean, vel: Int): Boolean
        @JvmStatic private external fun nativeStartAudio(h: Long, device: Int, usbSafe: Boolean, forbidden: IntArray): String
        @JvmStatic private external fun nativeStopAudio(h: Long, clockAfter: Int)
        @JvmStatic private external fun nativeStatus(h: Long): String
        @JvmStatic private external fun nativeResetStats(h: Long)
        @JvmStatic private external fun nativeRenderOffline(h: Long, frames: Int, rate: Double, buffer: Int): FloatArray?
        @JvmStatic private external fun nativePreview(h: Long, have: Int, rgba: ByteArray): Int
        @JvmStatic private external fun nativeFlashSize(h: Long): Int
        @JvmStatic private external fun nativeTakeFlash(h: Long, out: ByteArray): Boolean
        @JvmStatic private external fun nativeRequestFlash(h: Long)
        @JvmStatic private external fun nativeFinalFlash(h: Long, out: ByteArray): Boolean
        @JvmStatic private external fun nativePowerCycle(h: Long): String
        @JvmStatic private external fun nativeUnload(h: Long)
        @JvmStatic private external fun nativeRunMs(h: Long, ms: Int, out: DoubleArray)
        @JvmStatic private external fun nativeEvent(h: Long, type: Int, index: Int, value: Int): Boolean
        @JvmStatic private external fun nativeMatrixButton(h: Long, label: Int): Int
        @JvmStatic private external fun nativeMatrixEncoder(h: Long, role: Int): Int
        @JvmStatic private external fun nativeParam(h: Long, name: String, anyClock: Boolean): Long
        @JvmStatic private external fun nativeLcdHash(h: Long): Int
        @JvmStatic private external fun nativeColours(h: Long): Int
        @JvmStatic private external fun nativeTestDisconnect(h: Long)
        @JvmStatic private external fun nativeStreamOpen(h: Long, device: Int, usbSafe: Boolean, exclusive: Boolean,
                                                        bufferBursts: Int, forbidden: IntArray, out: LongArray): String
        @JvmStatic private external fun nativeStreamStart(s: Long): String
        @JvmStatic private external fun nativeStreamActivate(s: Long)
        @JvmStatic private external fun nativeStreamDeactivate(s: Long)
        @JvmStatic private external fun nativeStreamClose(s: Long)
        @JvmStatic private external fun nativeStreamInfo(s: Long, refresh: Boolean, out: LongArray)
        @JvmStatic private external fun nativeClockSwap(h: Long, from: Int, to: Int): Boolean
        @JvmStatic private external fun nativeTestAudioHang(h: Long, closeMs: Int, openMs: Int)
        @JvmStatic private external fun nativePreviewDirect(h: Long, have: Int, rgba: java.nio.ByteBuffer): Int
        @JvmStatic private external fun nativePreviewEx(h: Long, have: Int, rgba: java.nio.ByteBuffer, dims: IntArray): Int
        @JvmStatic private external fun nativeFbCaps(h: Long, out: IntArray): Boolean
        @JvmStatic private external fun nativeFbResize(h: Long, w: Int, height: Int): Boolean
        @JvmStatic private external fun nativeHasTouch1(h: Long): Boolean
        @JvmStatic private external fun nativeTouch(h: Long, kind: Int, x: Int, y: Int, pointerId: Int)
        @JvmStatic private external fun nativePanel(h: Long, out: IntArray): Int
        @JvmStatic private external fun nativeRtTelem(h: Long, out: FloatArray): Int
        @JvmStatic private external fun nativeRtNotes(h: Long, out: IntArray): Int
        @JvmStatic private external fun nativeTelemetry(h: Long, out: IntArray): Int
        @JvmStatic private external fun nativeButtonNamesGen(h: Long): Int
        @JvmStatic private external fun nativeButtonNames(h: Long): String
        @JvmStatic private external fun nativeSetButtonNames(h: Long, use: Boolean)
        @JvmStatic private external fun nativeMidiIn(h: Long, data: ByteArray, off: Int, len: Int, toFirmware: Boolean): Int
        @JvmStatic private external fun nativeSysexIn(h: Long, data: ByteArray): Int
        @JvmStatic private external fun nativeSetMidiMap(h: Long, entries: IntArray, n: Int, speed: Float)
        @JvmStatic private external fun nativeLearn(h: Long, armed: Boolean)
        @JvmStatic private external fun nativeLearnTake(h: Long, msg: ByteArray): Boolean
        @JvmStatic private external fun nativeMidiOutTake(h: Long, out: IntArray): Int
        @JvmStatic private external fun nativeSetMidiCurve(h: Long, curve: Int)
        @JvmStatic private external fun nativeSetConcertMode(h: Long, on: Boolean)
        @JvmStatic private external fun nativeSetLatency(h: Long, headroomUs: Int, minBuffer: Int)
        @JvmStatic private external fun nativeSetRealtime(h: Long, on: Boolean)
        @JvmStatic private external fun nativeSetFrameMs(h: Long, ms: Int)
        @JvmStatic private external fun nativeAinMode(h: Long): Int
        @JvmStatic private external fun nativeAinSet(h: Long, on: Boolean, latency: Int, target: Int)
        @JvmStatic private external fun nativeAinPush(h: Long, stereo: ShortArray, frames: Int)
        @JvmStatic private external fun nativeInputStart(h: Long, device: Int, preset: Int, gain: Float): String
        @JvmStatic private external fun nativeInputSetGain(h: Long, gain: Float)
        @JvmStatic private external fun nativeInputPeak(h: Long): Float
        @JvmStatic private external fun nativeAinPushF32(h: Long, l: FloatArray, r: FloatArray?, frames: Int, rate: Double)
        @JvmStatic private external fun nativeInputStop(h: Long)
        @JvmStatic private external fun nativeInputLatencyMs(h: Long): Double
        @JvmStatic private external fun nativeTestPacedStart(h: Long, buffer: Int, rate: Double): Boolean
        @JvmStatic private external fun nativeTestPacedStop(h: Long)
        @JvmStatic private external fun nativeTestSlowdown(h: Long, f: Float)
        @JvmStatic private external fun nativeRenderMidiAt(h: Long, count: Int, frames: Int, rate: Double): IntArray
        @JvmStatic private external fun nativeUserDspLoad(h: Long, path: String): String
        @JvmStatic private external fun nativeUserDspLoadBytes(h: Long, bytes: ByteArray, label: String): String
        @JvmStatic private external fun nativeUserDspLoadBytesWithMeta(h: Long, bytes: ByteArray, label: String, metaJson: String): String
        @JvmStatic private external fun nativeUserDspUnload(h: Long)
        @JvmStatic private external fun nativeUserDspSetParam(h: Long, idx: Int, v01: Float)
        @JvmStatic private external fun nativeUserDspSetBypass(h: Long, bypass: Boolean)
        @JvmStatic private external fun nativeUserDspSetMode(h: Long, mode: Int)
        @JvmStatic private external fun nativeUserDspSetMidiConfig(h: Long, channelMode: Int, polyVoices: Int, dryWet: Float)
        @JvmStatic private external fun nativeUserDspSetMpeBendRange(h: Long, semis: Int)
        @JvmStatic private external fun nativeUserDspSetParamCc(h: Long, idx: Int, cc: Int)
        @JvmStatic private external fun nativeUserDspPushMidi(h: Long, status: Int, d1: Int, d2: Int)
        @JvmStatic private external fun nativeUserDspStatus(h: Long): String
        @JvmStatic private external fun nativeNeuralSet(h: Long, model: Int, drive01: Float, bias01: Float)
        @JvmStatic private external fun nativeStressBenchRun(h: Long, tier: Int): String
        @JvmStatic private external fun nativeRaveInjectLatent(h: Long, track: Int, latent: FloatArray): Boolean
        @JvmStatic private external fun nativeRaveInjectSpectral64(h: Long, track: Int, h64: FloatArray?, n16: FloatArray?, disp: Float): Boolean
        @JvmStatic private external fun nativeNwdfInjectProfile(h: Long, track: Int, p6: FloatArray?): Boolean
        @JvmStatic private external fun nativeGenoCmd(h: Long, track: Int, cmd: Int, argA: Int, argB: Int): Int
        @JvmStatic private external fun nativeGenoStatus(h: Long, track: Int, out12: IntArray): Int
        @JvmStatic private external fun nativeGenoMatchWavLoad(h: Long, track: Int, pcm: FloatArray, sr: Int): Int
        @JvmStatic private external fun nativeGenoMatchWavStep(h: Long, track: Int, mut01: Float): Int
        @JvmStatic private external fun nativeDslEvalPatch(h: Long, track: Int, src: String): String
        @JvmStatic private external fun nativeDslCompileSynth(h: Long, track: Int, src: String): String
        @JvmStatic private external fun nativeMorphoRdSet(h: Long, track: Int, impact: Int, traj: Int, manualPos: Int): Int
        @JvmStatic private external fun nativeXmorphSet(h: Long, en: Int, ta: Int, tb: Int, mode: Int, traj: Int, mirror: Int, pos: Int, rate: Int, depth: Int): Int
        @JvmStatic private external fun nativeXmorphStatus(h: Long): IntArray
        @JvmStatic private external fun nativeSarticSet(h: Long, track: Int, tech: Int, pickPos: Int, depth: Int, flags: Int): Int
        @JvmStatic private external fun nativeSarticTrigger(h: Long, track: Int, tech: Int): Int
    }
}

/**
 * Android 12+ (API 31) ADPF [PerformanceHintManager] bridge for reporting host/engine render work duration cleanly
 * when supported by the device (complements native API 33+ APerformanceHint_* sessions in libfm1core / librfmcore).
 */
internal class AdpfHintBridge(private val ctx: Context, private val sdkInt: Int = Build.VERSION.SDK_INT) {
    private var probed = false
    private var session: Any? = null
    private var lastTargetNs = 0L

    val active: Boolean get() = session != null

    fun report(status: JSONObject) {
        if (!supportsApi(sdkInt) || Build.VERSION.SDK_INT < 31) return
        val booted = status.optInt("booted", 0) != 0
        val audioClock = status.optInt("clock", 0) == RfmEngine.CLOCK_AUDIO
        if (!booted || !audioClock) return

        val targetNs = computeTargetNs(status.optInt("ring_target", 0), status.optDouble("rate", 48000.0))
        val s = ensureSession(targetNs) ?: return
        val avgUs = status.optInt("core_avg_us", 0).let { if (it > 0) it else status.optInt("render_avg_us", 0) }
        val workNs = computeWorkNs(avgUs, targetNs)
        if (workNs <= 0L) return
        runCatching {
            if (targetNs != lastTargetNs) {
                s.updateTargetWorkDuration(targetNs)
                lastTargetNs = targetNs
            }
            s.reportActualWorkDuration(workNs)
        }
    }

    fun close() {
        val s = session
        if (s != null && Build.VERSION.SDK_INT >= 31) {
            runCatching { (s as PerformanceHintManager.Session).close() }
        }
        session = null
        lastTargetNs = 0L
        probed = false
    }

    @androidx.annotation.RequiresApi(31)
    private fun ensureSession(targetNs: Long): PerformanceHintManager.Session? {
        (session as? PerformanceHintManager.Session)?.let { return it }
        if (probed) return null
        probed = true
        val mgr = runCatching { ctx.getSystemService(PerformanceHintManager::class.java) }.getOrNull() ?: return null
        val tids = intArrayOf(Process.myTid())
        val created = runCatching { mgr.createHintSession(tids, targetNs) }.getOrNull() ?: return null
        session = created
        lastTargetNs = targetNs
        return created
    }

    companion object {
        fun supportsApi(sdkInt: Int): Boolean = sdkInt >= 31

        fun computeTargetNs(ringTargetFrames: Int, rateHz: Double): Long {
            val rate = if (rateHz >= 8000.0 && rateHz <= 384000.0) rateHz else 48000.0
            val frames = if (ringTargetFrames > 0) ringTargetFrames else 256
            return ((frames.toDouble() / rate) * 1_000_000_000.0).toLong().coerceIn(1_000_000L, 50_000_000L)
        }

        fun computeWorkNs(avgUs: Int, targetNs: Long): Long =
            if (avgUs <= 0) 0L else (avgUs.toLong() * 1000L).coerceIn(100_000L, targetNs * 4L)
    }
}
