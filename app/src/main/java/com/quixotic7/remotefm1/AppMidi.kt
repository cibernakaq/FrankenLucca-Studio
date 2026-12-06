// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 App/AppMidi.swift, and CorePlayer.swift's midiSettings and web manager parts
// (A6) the app's MIDI side, made once with the model and kept as long as the process: the faceplate's PanelFeed on the
// engine (process-wide, so a rotation keeps it and the OMX-27 plays with no activity), the learned map
// (MidiMapStore, files/midi-map.json, followed by the engine), the MIDI settings (iOS's dictionary in the app's
// preferences), the controllers' input (ControllerInput: never the FM-1, never the OMX-27 while it is in remote mode),
// MIDI learn on the faceplate (MidiLearnMode) and the OMX-27 (OmxLink, its target the same PanelFeed through
// PanelOmxTarget). A web manager's MIDI: managerAttach / managerSend / managerTake. The main thread.
// The Ableton Move (move/MoveLink.kt): its core on the engine's core thread, its projects in files/move, Sample's takes
// in files/move/takes, its settings in the preferences.
package com.quixotic7.remotefm1

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.quixotic7.remotefm1.managers.UsbMidiDecoder
import com.quixotic7.remotefm1.midi.Action
import com.quixotic7.remotefm1.midi.ControllerInput
import com.quixotic7.remotefm1.midi.ControllerTranslationState
import com.quixotic7.remotefm1.midi.EncoderMode
import com.quixotic7.remotefm1.midi.LaunchkeyDawFeedback
import com.quixotic7.remotefm1.midi.LaunchkeyDawState
import com.quixotic7.remotefm1.midi.LaunchkeyProfile
import com.quixotic7.remotefm1.midi.LearnEngine
import com.quixotic7.remotefm1.midi.MidiControllerProfile
import com.quixotic7.remotefm1.midi.MidiControllerRegistry
import com.quixotic7.remotefm1.midi.MidiMapStore
import com.quixotic7.remotefm1.midi.MidiMessage
import com.quixotic7.remotefm1.midi.MidiMode
import com.quixotic7.remotefm1.midi.MidiSettings
import com.quixotic7.remotefm1.midi.TransportCommand
import com.quixotic7.remotefm1.omx.OmxAndroidMidi
import com.quixotic7.remotefm1.omx.OmxLink
import com.quixotic7.remotefm1.omx.OmxMainClock
import com.quixotic7.remotefm1.omx.OmxPrefs
import com.quixotic7.remotefm1.omx.OmxScreen
import com.quixotic7.remotefm1.omx.PanelOmxTarget
import com.quixotic7.remotefm1.ui.faceplate.EnginePanel
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.LedLevel
import com.quixotic7.remotefm1.ui.faceplate.MidiLearnMode
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.triggerMidiPanic
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

class AppMidi(ctx: Context, private val engine: RfmEngine, private val link: RfmLink, private val prefs: SharedPreferences) {
    val feed: PanelFeed = PanelFeed(
        EnginePanel(
            engine,
            telemAllowed = { !managerOpen && !com.quixotic7.remotefm1.cart.CoreCartTransport.running },
            setTelemOut = { setTelemEnabled(it) },
            drainSysEx = { telemTake() },
        )
    )
    val store = MidiMapStore(MidiMapStore.defaultFile(ctx.filesDir))
    var settings by mutableStateOf(MidiSettings.fromJson(prefs.getString(MidiSettings.PREFS_KEY, null)))
        private set
    @Volatile private var currentSettings = settings
    @Volatile private var learnedSources: Set<String> = emptySet()
    @Volatile private var learnArmed = false
    @Volatile var activeTrack: Int = 0
    @Volatile private var profileOverrideVolatile: MidiControllerProfile? = loadControllerProfileOverride()
    var controllerProfileOverride by mutableStateOf(profileOverrideVolatile)
        private set
    var detectedControllerProfile by mutableStateOf<MidiControllerProfile?>(null)
        private set
    private val controllerStates = ConcurrentHashMap<String, ControllerTranslationState>()
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    /** Optional main-thread mirror callback when a hardware macro CC (CC 56..63) arrives from a controller. */
    var onMacroCc: ((index: Int, value: Int) -> Unit)? = null
    /** Optional main-thread mirror callback when a Row-2 controller knob (`K5..K8` -> slot `0..3`) turns. */
    var onRow2Knob: ((slot: Int, delta: Int) -> Unit)? = null
    val input = ControllerInput(ctx, prefs) { b, n -> engine.midiIn(b, 0, n) }
    private val learnEngine = object : LearnEngine {
        override fun learn(armed: Boolean) {
            learnArmed = armed
            engine.learn(armed)
        }
        override fun learnTake(msg: ByteArray) = engine.learnTake(msg)
    }
    val learn = MidiLearnMode(feed, learnEngine, store)
    val omxTarget = PanelOmxTarget(feed)
    val omx: OmxLink
    val move: com.quixotic7.remotefm1.move.MoveLink
    val launchkeyDaw = LaunchkeyDawFeedback(ctx)
    var launchkeyDawStatus by mutableStateOf<String?>(null)
        private set
    @Volatile private var dawStateProvider: (() -> LaunchkeyDawState?)? = null
    @Volatile private var dawParamLabelProvider: ((Int) -> String?)? = null
    private var lastDawPageName: String? = null
    private val fallbackTheme by lazy { ThemeTokens(ThemeTokens.FALLBACK).presets[0] }

    init {
        store.follow { e, sp ->
            engine.setMidiMap(e, sp)
            learnedSources = store.mappings.mapTo(HashSet()) { it.src }
        }
        input.onMidiBytes = { desc, bytes, len -> routeControllerMidi(desc, bytes, len) }
        applySettings()
        val omxPrefs = object : OmxPrefs {
            override fun string(key: String) = prefs.getString(key, null)
            override fun setString(key: String, v: String) = prefs.edit().putString(key, v).apply()
            override fun bool(key: String) = prefs.getBoolean(key, false)
            override fun setBool(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()
        }
        val screen = OmxScreen.of(ctx)
        omx = OmxLink(omxTarget, OmxAndroidMidi(ctx), OmxMainClock(), omxPrefs) { screen.render(it) }
        omx.log = { android.util.Log.i("RFMOmx", it) }
        input.exclude = { d -> omx.ownsDevice(d.id, d.displayName) }
        omx.onActive = { input.reconnect() }
        omx.onToast = { t, ok -> feed.toast.show(t, if (ok) ToastCenter.Tone.OK else ToastCenter.Tone.NEUTRAL) }
        feed.onKnobTouched = { omx.knobUsed(it) }
        omx.auto()
        move = makeMove(ctx)
        move.auto()
        launchkeyDaw.onStatusChanged = { label -> mainHandler.post { launchkeyDawStatus = label } }
        launchkeyDaw.start()
        launchkeyDaw.setEnabled(settings.launchkeyDawSync)
    }

    // ---------------------------------------------------------------- the settings (iOS CorePlayer.midiSettings)
    fun update(s: MidiSettings) {
        if (s == settings) return
        settings = s
        currentSettings = s
        prefs.edit().putString(MidiSettings.PREFS_KEY, s.toJson()).apply()
        applySettings()
    }

    private fun loadControllerProfileOverride(): MidiControllerProfile? {
        val raw = prefs.getString(PREF_CONTROLLER_PROFILE, null)?.trim()
        if (raw.isNullOrEmpty() || raw.equals("auto", ignoreCase = true)) return null
        return MidiControllerProfile.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }

    /** Persists a manual controller profile override, or `null` for automatic plug-and-play detection. */
    fun setControllerProfile(profile: MidiControllerProfile?) {
        profileOverrideVolatile = profile
        controllerProfileOverride = profile
        prefs.edit().putString(PREF_CONTROLLER_PROFILE, profile?.name ?: "auto").apply()
    }

    /** Returns the active profile (manual override, last MIDI RX detection, connected USB/BLE detection, or Generic CC). */
    fun resolvedControllerProfile(): MidiControllerProfile {
        controllerProfileOverride?.let { return it }
        detectedControllerProfile?.let { return it }
        val connected = input.sources.firstOrNull { it.connected }
        return if (connected != null) MidiControllerRegistry.detect(connected.name) else MidiControllerProfile.GENERIC_CC
    }

    private fun routeControllerMidi(desc: MidiDesc, bytes: ByteArray, len: Int) {
        if (len <= 0) return
        val msg = bytes.copyOf(len)
        val ms = currentSettings
        val detected = MidiControllerRegistry.detect(desc)
        if (detectedControllerProfile != detected) {
            mainHandler.post { detectedControllerProfile = detected }
        }
        val rawLearned = ms.useLearnedMap && MidiMessage.of(msg)?.source?.let { it in learnedSources } == true
        val autoMap = ms.launchkeyAutoMap && !learnArmed && !rawLearned
        if (!autoMap) {
            engine.midiIn(msg, 0, msg.size)
            return
        }

        val profile = profileOverrideVolatile ?: detected
        val state = controllerStates.getOrPut(desc.displayName) { ControllerTranslationState() }
        val actions = MidiControllerRegistry.translateMidiEvent(
            profile = profile,
            msg = msg,
            activeTrack = activeTrack.coerceIn(0, 3),
            followActiveTrackCh1 = true,
            encoderMode = EncoderMode.ABSOLUTE,
            state = state,
            enabled = true,
        )
        for (action in actions) {
            when (action) {
                is Action.KnobTurn -> {
                    val delta = action.delta.coerceIn(-24, 24)
                    if (delta != 0) {
                        if (action.knobIndex in 0..3) {
                            val k = PanelKnob.KN[action.knobIndex]
                            mainHandler.post { feed.turn(k, delta) }
                        } else if (action.knobIndex in 4..7) {
                            val slot = action.knobIndex - 4
                            mainHandler.post {
                                feed.sysexToFirmware(WorkstationSysEx.knobRow2(slot, delta))
                                onRow2Knob?.invoke(slot, delta)
                            }
                        }
                        if (profile == MidiControllerProfile.NOVATION_LK_MK4 || LaunchkeyProfile.isLaunchkey(desc)) {
                            val label = dawParamLabelProvider?.invoke(action.knobIndex)
                                ?: LaunchkeyProfile.MACRO_NAMES.getOrElse(action.knobIndex) { "K${action.knobIndex + 1}" }
                            val valText = action.value?.toString() ?: "${if (action.delta > 0) "+" else ""}${action.delta}"
                            launchkeyDaw.showTempParam(label, valText)
                        }
                    }
                }
                is Action.Macro -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    onMacroCc?.let { cb -> mainHandler.post { cb(action.macroIndex, action.value) } }
                    if (profile == MidiControllerProfile.NOVATION_LK_MK4 || LaunchkeyProfile.isLaunchkey(desc)) {
                        val label = LaunchkeyProfile.MACRO_NAMES.getOrElse(action.macroIndex) { "MAC ${action.macroIndex + 1}" }
                        launchkeyDaw.showTempParam(label, "${action.value}")
                    }
                }
                is Action.TrackVolume -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    if (profile == MidiControllerProfile.NOVATION_LK_MK4 || LaunchkeyProfile.isLaunchkey(desc)) {
                        launchkeyDaw.showTempParam("T${action.trackIndex + 1} VOL", "${action.value}")
                    }
                }
                is Action.DrumPad -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                }
                is Action.GridPad -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                }
                is Action.ArpSnapshot -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    if (profile == MidiControllerProfile.NOVATION_LK_MK4 || LaunchkeyProfile.isLaunchkey(desc)) {
                        launchkeyDaw.showTempParam("ARP SNAP", "SLOT ${action.slot + 1}")
                    }
                }
                is Action.Note -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                }
                is Action.PitchBend -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                }
                is Action.ModWheel -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                }
                is Action.Sustain -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                }
                is Action.PassThrough -> {
                    engine.midiIn(action.bytes, 0, action.bytes.size)
                }
                is Action.Transport -> {
                    when (action.command) {
                        TransportCommand.TAP -> if (action.down) {
                            mainHandler.post { feed.sysexToFirmware(WorkstationSysEx.tapTempo()) }
                        }
                        TransportCommand.PANIC -> if (action.down) {
                            mainHandler.post { triggerMidiPanic(feed) }
                        }
                        else -> action.toPanelLabel()?.let { label ->
                            mainHandler.post {
                                if (action.command != TransportCommand.STOP ||
                                    !action.down ||
                                    LedLevel.lit(feed.lights.playGreen)
                                ) {
                                    feed.button(label, action.down)
                                }
                            }
                        }
                    }
                }
                is Action.PickupPending -> {}
            }
        }
    }

    private fun applySettings() {
        val m = settings
        engine.setMidi(m.keyChannel.engineValue, m.transpose, m.keyNotesToFirmware, m.useLearnedMap)
        link.setKeyTouch(m.keyTouchFlags)
        launchkeyDaw.setEnabled(m.launchkeyDawSync)
    }

    /** Attaches live UI state & slot-label providers for Launchkey MK4 DAW pad & OLED feedback. */
    fun attachUiState(stateProvider: () -> LaunchkeyDawState?, paramLabelProvider: (Int) -> String?) {
        dawStateProvider = stateProvider
        dawParamLabelProvider = paramLabelProvider
    }

    /** Periodic main-thread sync pushing updated Theme/Track/Surface/OLED frames to Launchkey MK4 DAW port. */
    fun syncLaunchkeyDaw(nowMs: Long = android.os.SystemClock.elapsedRealtime()) {
        val state = dawStateProvider?.invoke() ?: LaunchkeyDawState(
            theme = fallbackTheme,
            activeTrack = activeTrack.coerceIn(0, 3),
        )
        val prevPage = lastDawPageName
        if (prevPage != null && prevPage != state.pageName) {
            launchkeyDaw.showTempParam("PAGE", state.pageName, nowMs)
        }
        lastDawPageName = state.pageName
        launchkeyDaw.syncState(state, nowMs)
        launchkeyDaw.tick(nowMs)
    }

    /** Learn: the sheet closes, the faceplate picks controls (a MIDI input on: All when it was None) */
    fun startLearn(ui: FaceplateUi) {
        if (input.selection == ControllerInput.Selection.None) input.select(ControllerInput.Selection.All)
        learn.start(ui)
    }

    /** the app going away: the OMX's LEDs and screen cleared, the Move's project saved, Launchkey DAW disabled */
    fun willClose() { omx.willClose(); move.flush(); launchkeyDaw.willClose() }

    private fun makeMove(ctx: Context): com.quixotic7.remotefm1.move.MoveLink {
        val p = object : com.quixotic7.remotefm1.move.MovePrefs {
            override fun string(key: String) = prefs.getString(key, null)
            override fun setString(key: String, v: String?) = prefs.edit().putString(key, v).apply()
            override fun bool(key: String) = prefs.getBoolean(key, false)
            override fun setBool(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()
            override fun int(key: String, def: Int) = prefs.getInt(key, def)
            override fun setInt(key: String, v: Int) = prefs.edit().putInt(key, v).apply()
        }
        val dir = java.io.File(ctx.filesDir, "move")
        val app = ctx.applicationContext
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        // move.local: an mDNS question of our own, under a multicast lock (Android's resolver may not answer .local)
        val mdns: (String) -> String? = { name ->
            val wifi = app.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            val lock = wifi?.createMulticastLock("RemoteFM1 Move")?.apply { setReferenceCounted(false); acquire() }
            try { com.quixotic7.remotefm1.move.MoveMdns.resolve(name) } finally { lock?.release() }
        }
        val m = com.quixotic7.remotefm1.move.MoveLink(
            attach = { engine.moveAttach(it) },
            settings = com.quixotic7.remotefm1.move.MoveSettings(p),
            projects = com.quixotic7.remotefm1.move.MoveProjects(dir, com.quixotic7.remotefm1.move.MoveNative.FileCodec),
            takes = com.quixotic7.remotefm1.move.MoveTakes(java.io.File(dir, "takes")),
            library = com.quixotic7.remotefm1.move.MoveLibrary(java.io.File(dir, "library.bin"),
                com.quixotic7.remotefm1.move.MoveNative.libraryMax),
            mdns = mdns,
            main = { f -> handler.post(f) },
        )
        m.log = { android.util.Log.i("RFMMove", it) }
        m.onToast = { t, ok -> feed.toast.show(t, if (ok) ToastCenter.Tone.OK else ToastCenter.Tone.NEUTRAL) }
        return m
    }

    /** -demomap (screenshots): a few mappings, as if learned */
    fun demoMap() {
        store.clear()
        store.bind("cc:1:21", "KN1", MidiMode.ABS)
        store.bind("cc:1:22", "KN2", MidiMode.REL64)
        store.bind("cc:1:7", "MASTER")
        store.bind("note:10:36", "PLAY")
    }

    // ---------------------------------------------------------------- a web manager (iOS section 18 step 5) & host telemetry
    private var decoder = UsbMidiDecoder()
    private var telemDecoder = UsbMidiDecoder()
    private val packets = IntArray(256)
    var managerOpen = false
        private set
    @Volatile private var telemWanted = false

    /** a web manager open: the firmware's MIDI out kept on every clock (and handed to managerTake), or not */
    fun managerAttach(on: Boolean) {
        managerOpen = on
        if (on) {
            engine.midiOutEnable(RfmEngine.MIDI_OUT_CLOCK)
            decoder = UsbMidiDecoder()
            while (engine.midiOutTake(packets) > 0) {}      // (nothing old)
        } else {
            val keepTelem = telemWanted && !com.quixotic7.remotefm1.cart.CoreCartTransport.running
            engine.midiOutEnable(RfmEngine.MIDI_OUT_OFF)
            while (engine.midiOutTake(packets) > 0) {}      // drain stale manager packets before restoring telemetry
            decoder = UsbMidiDecoder()
            telemDecoder = UsbMidiDecoder()
            if (keepTelem) {
                engine.midiOutEnable(RfmEngine.MIDI_OUT_CLOCK)
                feed.requestTelemRefresh(immediate = true)
            }
        }
    }

    /** Host Workstation telemetry attachment; ignored whenever a Web Manager or CoreCartTransport owns MIDI out. */
    fun setTelemEnabled(on: Boolean) {
        telemWanted = on
        if (managerOpen || com.quixotic7.remotefm1.cart.CoreCartTransport.running) return
        engine.midiOutEnable(if (on) RfmEngine.MIDI_OUT_CLOCK else RfmEngine.MIDI_OUT_OFF)
        telemDecoder = UsbMidiDecoder()
    }

    /** Syncs MIDI-out capture when RemoteFM1 in-app cartridge mode starts or stops. */
    fun onCoreCartRunningChanged(running: Boolean) {
        if (managerOpen) return
        if (running) {
            engine.midiOutEnable(RfmEngine.MIDI_OUT_OFF)
            telemDecoder = UsbMidiDecoder()
        } else if (telemWanted) {
            engine.midiOutEnable(RfmEngine.MIDI_OUT_CLOCK)
            telemDecoder = UsbMidiDecoder()
        }
    }

    /** Drains incoming whole SysEx telemetry messages when neither Web Manager nor Cart transfer owns MIDI out. */
    fun telemTake(): List<ByteArray> {
        if (managerOpen || !telemWanted || com.quixotic7.remotefm1.cart.CoreCartTransport.running) return emptyList()
        var out: ArrayList<ByteArray>? = null
        while (true) {
            val n = engine.midiOutTake(packets)
            if (n == 0) break
            for (i in 0 until n) {
                telemDecoder.feed(packets[i])?.let { msg ->
                    if (msg.isNotEmpty() && msg[0] == 0xF0.toByte()) {
                        (out ?: ArrayList<ByteArray>().also { o -> out = o }).add(msg)
                    }
                }
            }
            if (n < packets.size) break
        }
        return out ?: emptyList()
    }

    /** one message from the page to the firmware's MIDI in: SysEx whole (retried while the queue is full), else as the
     *  firmware's own MIDI in (not the keys, not the learned map). false: not sent */
    suspend fun managerSend(bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes[0].toInt() and 0x80 == 0) return false
        if (bytes[0] == 0xF0.toByte()) {
            repeat(200) {
                if (engine.sysexIn(bytes)) return true
                if (bytes.last() != 0xF7.toByte() || bytes.size > 12_000) return false
                delay(5)
            }
            return false
        }
        var ok = true
        var i = 0
        while (i < bytes.size) {                               // (several short messages in one send)
            val st = bytes[i].toInt() and 0xFF
            val n = UsbMidiDecoder.messageLength(st)
            if (st and 0x80 == 0 || i + n > bytes.size) return false
            ok = engine.midiIn(bytes, i, n, toFirmware = true) && ok
            i += n
        }
        return ok
    }

    /** what the firmware sent since the last call, as whole messages */
    fun managerTake(): List<ByteArray> {
        var out: ArrayList<ByteArray>? = null
        while (true) {
            val n = engine.midiOutTake(packets)
            if (n == 0) break
            for (i in 0 until n) decoder.feed(packets[i])?.let { (out ?: ArrayList<ByteArray>().also { o -> out = o }).add(it) }
            if (n < packets.size) break
        }
        return out ?: emptyList()
    }

    companion object {
        const val PREF_CONTROLLER_PROFILE = "rfm1.controllerProfile"
    }
}
