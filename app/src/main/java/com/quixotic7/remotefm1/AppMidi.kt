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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.quixotic7.remotefm1.managers.UsbMidiDecoder
import com.quixotic7.remotefm1.midi.Action
import com.quixotic7.remotefm1.midi.ControllerInput
import com.quixotic7.remotefm1.midi.ControllerTranslationState
import com.quixotic7.remotefm1.midi.EncoderMode
import com.quixotic7.remotefm1.midi.GlobalSendKind
import com.quixotic7.remotefm1.midi.LaunchkeyDawFeedback
import com.quixotic7.remotefm1.midi.LaunchkeyDawState
import com.quixotic7.remotefm1.midi.LaunchkeyEncoderAction
import com.quixotic7.remotefm1.midi.LaunchkeyEncoderBank
import com.quixotic7.remotefm1.midi.LaunchkeyEncoderBridge
import com.quixotic7.remotefm1.midi.LaunchkeyPadAction
import com.quixotic7.remotefm1.midi.LaunchkeyPadBank
import com.quixotic7.remotefm1.midi.LaunchkeyPadBankController
import com.quixotic7.remotefm1.midi.LaunchkeyProfile
import com.quixotic7.remotefm1.midi.LearnEngine
import com.quixotic7.remotefm1.midi.MidiControllerProfile
import com.quixotic7.remotefm1.midi.MidiControllerRegistry
import com.quixotic7.remotefm1.midi.MidiMapStore
import com.quixotic7.remotefm1.midi.MidiMapping
import com.quixotic7.remotefm1.midi.MidiMessage
import com.quixotic7.remotefm1.midi.MidiMode
import com.quixotic7.remotefm1.midi.MidiSettings
import com.quixotic7.remotefm1.midi.MidiTarget
import com.quixotic7.remotefm1.midi.NavCommand
import com.quixotic7.remotefm1.midi.TouchControlKind
import com.quixotic7.remotefm1.midi.TransportCommand
import kotlin.math.roundToInt
import com.quixotic7.remotefm1.ui.faceplate.triggerCompareTap
import com.quixotic7.remotefm1.preset.Cat2
import com.quixotic7.remotefm1.ui.faceplate.EnginePanel
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.LedLevel
import com.quixotic7.remotefm1.ui.faceplate.MidiLearnMode
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.PresetBrowserNavigator
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.triggerMidiPanic
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

/** One decoded incoming Launchkey MK4 MIDI / DAW event stored in [LaunchkeyProbeLog]. */
data class LaunchkeyProbeEvent(
    val timestampMs: Long,
    val isDawPort: Boolean,
    val rawHex: String,
    val decodedLabel: String,
) {
    val portBadge: String get() = if (isDawPort) "DAW" else "MIDI"
}

/**
 * Thread-safe bounded ring buffer (default last 32 events) capturing incoming Launchkey MK4 MIDI/DAW traffic
 * for the Diagnostics Live Trace & Calibrator view.
 */
class LaunchkeyProbeLog(val capacity: Int = 32) {
    private val lock = Any()
    private val ring = ArrayDeque<LaunchkeyProbeEvent>(capacity.coerceAtLeast(1))
    @Volatile var onChanged: (() -> Unit)? = null

    fun record(
        timestampMs: Long,
        isDawPort: Boolean,
        bytes: ByteArray,
        len: Int = bytes.size,
        decodedLabel: String,
    ) {
        val hex = formatHexBytes(bytes, len)
        val entry = LaunchkeyProbeEvent(
            timestampMs = timestampMs,
            isDawPort = isDawPort,
            rawHex = hex,
            decodedLabel = decodedLabel,
        )
        synchronized(lock) {
            if (ring.size >= capacity.coerceAtLeast(1)) {
                ring.removeFirst()
            }
            ring.addLast(entry)
        }
        onChanged?.invoke()
    }

    fun snapshot(): List<LaunchkeyProbeEvent> = synchronized(lock) { ring.toList() }

    fun clear() {
        synchronized(lock) { ring.clear() }
        onChanged?.invoke()
    }

    companion object {
        fun formatHexBytes(bytes: ByteArray, len: Int = bytes.size): String {
            val safeLen = len.coerceIn(0, bytes.size)
            if (safeLen == 0) return ""
            val sb = StringBuilder(safeLen * 3 - 1)
            for (i in 0 until safeLen) {
                if (i > 0) sb.append(' ')
                val v = bytes[i].toInt() and 0xFF
                sb.append(HEX_CHARS[v ushr 4])
                sb.append(HEX_CHARS[v and 0x0F])
            }
            return sb.toString()
        }

        fun describeActions(actions: List<Action>): String {
            if (actions.isEmpty()) return "Consumed"
            return actions.joinToString("; ") { describeAction(it) }
        }

        fun describeAction(action: Action): String = when (action) {
            is Action.KnobTurn -> "K${action.knobIndex + 1} ${action.value ?: "d${action.delta}"}"
            is Action.PickupPending -> "K${action.knobIndex + 1} Pickup (${action.hardwareValue}->${action.targetValue})"
            is Action.Macro -> "Macro ${action.macroIndex + 1} ${action.value}"
            is Action.TrackVolume -> "T${action.trackIndex + 1} Vol ${action.value}"
            is Action.MasterVolume -> "Master Vol ${action.value}"
            is Action.GlobalSend -> "Send ${action.kind.name} ${action.value}"
            is Action.FaderButton -> "FaderBtn ${action.index + 1} ${if (action.down) "DN" else "UP"}"
            is Action.ControlTouch -> "Touch ${action.kind.name} ${action.index + 1} ${if (action.touched) "ON" else "OFF"}"
            is Action.NavButton -> "Nav ${action.command.name} ${if (action.down) "DN" else "UP"}"
            is Action.DrumPad -> "DrumPad ${action.padIndex + 1} v${action.velocity} ${if (action.down) "ON" else "OFF"}"
            is Action.GridPad -> "Grid (${action.row},${action.col}) v${action.velocity}"
            is Action.Transport -> "Transport ${action.command.name} ${if (action.down) "DN" else "UP"}"
            is Action.ArpSnapshot -> "ArpSnap ${action.slot + 1}"
            is Action.Note -> "Note ${action.note} v${action.velocity} ch${action.channel}"
            is Action.PitchBend -> "Bend ${action.value14} ch${action.channel}"
            is Action.ModWheel -> "Mod ${action.value} ch${action.channel}"
            is Action.Sustain -> "Sustain ${if (action.down) "DN" else "UP"} ch${action.channel}"
            is Action.PolyAftertouch -> "PolyAT n${action.note} p${action.pressure} ch${action.channel}"
            is Action.PassThrough -> "Pass ch${action.channel}"
        }

        private const val HEX_CHARS = "0123456789ABCDEF"
    }
}

/** Live DAW transport, mute, and compare flags mirrored onto Launchkey MK4 button LEDs. */
data class LaunchkeyButtonLedSnapshot(
    val playing: Boolean = false,
    val recording: Boolean = false,
    val songLoop: Boolean = false,
    val clickOn: Boolean = false,
    val partsOffMask: Int = 0,
    val compareShowingA: Boolean = false,
)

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
    @Volatile private var learnedNativeSources: Set<String> = emptySet()
    @Volatile private var learnedExtended: Map<String, MidiMapping> = emptyMap()
    private val extendedAbsPrev = ConcurrentHashMap<String, Int>()
    private val extendedRelAccum = ConcurrentHashMap<String, Int>()
    @Volatile private var learnArmed = false
    @Volatile var activeTrack: Int = 0
    /** Optional explicit FaceplateUi handle for mirroring external PB/MW/notes and extended MIDI Learn targets. */
    @Volatile var faceplateUi: FaceplateUi? = null
    private fun activeFaceplateUi(): FaceplateUi? = faceplateUi ?: feed.telemUi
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
    /** Optional main-thread hook for Launchkey MK4 fader buttons (`0..8`) ready for Batch 2 surface wiring. */
    var onFaderButton: ((index: Int, down: Boolean) -> Unit)? = null
    /** Optional main-thread hook for Launchkey MK4 DAW navigation/workflow buttons ready for Batch 2 wiring. */
    var onNavButton: ((command: NavCommand, down: Boolean) -> Unit)? = null
    /** Callback fired when audio driver mode, buffer bursts, or concert mode changes in [MidiSettings]. */
    var onAudioPerfChanged: (() -> Unit)? = null
    val launchkeyProbe = LaunchkeyProbeLog()
    var launchkeyProbeVersion by mutableIntStateOf(0)
        private set
    val input = ControllerInput(ctx, prefs) { b, n -> engine.midiIn(b, 0, n) }
    private val learnEngine = object : LearnEngine {
        override fun learn(armed: Boolean) {
            learnArmed = armed
            engine.learn(armed)
        }
        override fun learnTake(msg: ByteArray) = engine.learnTake(msg)
    }
    val learn = MidiLearnMode(feed, learnEngine, store)
    val launchkeyDaw = LaunchkeyDawFeedback(ctx)
    val padBanks = LaunchkeyPadBankController()
    val encoderBridge = LaunchkeyEncoderBridge()
    private val dawButtonLedCache = IntArray(LaunchkeyPadBankController.DAW_BUTTON_LED_COUNT) { -1 }
    var launchkeyDawStatus by mutableStateOf<String?>(null)
        private set
    @Volatile private var dawStateProvider: (() -> LaunchkeyDawState?)? = null
    @Volatile private var dawParamLabelProvider: ((Int) -> String?)? = null
    @Volatile private var dawParamValueTextProvider: ((Int) -> String?)? = null
    @Volatile private var dawFaderValueTextProvider: ((Int) -> String?)? = null
    @Volatile private var dawEngineLabelProvider: (() -> String)? = null
    @Volatile private var dawPresetLabelProvider: (() -> String)? = null
    @Volatile private var dawBrowserOpenProvider: (() -> Boolean)? = null
    @Volatile private var dawButtonLedSnapshotProvider: (() -> LaunchkeyButtonLedSnapshot)? = null
    @Volatile private var dawActiveClipsProvider: (() -> List<Int>)? = null
    var onSyncEncoderBank: ((LaunchkeyEncoderBank) -> Unit)? = null
    var onStepCategory: ((delta: Int, cat2: Cat2?) -> Unit)? = null
    var onStepEngine: ((delta: Int) -> Unit)? = null
    var onStepPreset: ((delta: Int) -> Unit)? = null
    var onQuantisePressed: (() -> Unit)? = null
    private var lastDawPageName: String? = null
    private val fallbackTheme by lazy { ThemeTokens(ThemeTokens.FALLBACK).presets[0] }

    init {
        store.follow { e, sp ->
            engine.setMidiMap(e, sp)
            val allMappings = store.mappings
            learnedSources = allMappings.mapTo(HashSet()) { it.src }
            val nativeSet = HashSet<String>()
            val extMap = HashMap<String, MidiMapping>()
            for (mp in allMappings) {
                val target = MidiTarget.named(mp.target) ?: continue
                if (target.isNative) {
                    nativeSet.add(mp.src)
                } else {
                    extMap[mp.src] = mp
                }
            }
            learnedNativeSources = nativeSet
            learnedExtended = extMap
        }
        input.onMidiPortBytes = { desc, portIndex, isDawPort, bytes, len ->
            routeControllerMidi(desc, portIndex, isDawPort, bytes, len)
        }
        input.onAllDisconnected = {
            activeFaceplateUi()?.clearExternalMidiNotes()
        }
        launchkeyProbe.onChanged = { mainHandler.post { launchkeyProbeVersion++ } }
        applySettings()
        // Conservative Class-Compliant MIDI mode: do not force Launchkey MK4 DAW SysEx (9F 0C 7F) or REL2C CC 0x45.
        launchkeyDawStatus = null
    }

    // ---------------------------------------------------------------- the settings (iOS CorePlayer.midiSettings)
    fun update(s: MidiSettings) {
        if (s == settings) return
        val audioOrPerfChanged = s.audioSharingExclusive != settings.audioSharingExclusive ||
            s.audioBufferBursts != settings.audioBufferBursts ||
            s.liveConcertMode != settings.liveConcertMode
        settings = s
        currentSettings = s
        prefs.edit().putString(MidiSettings.PREFS_KEY, s.toJson()).apply()
        applySettings()
        if (audioOrPerfChanged) onAudioPerfChanged?.invoke()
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

    private fun globalSendIndex(kind: GlobalSendKind): Int = when (kind) {
        GlobalSendKind.REVERB -> 0
        GlobalSendKind.DELAY -> 1
        GlobalSendKind.SCENE_MIX -> 2
        GlobalSendKind.TEMPO_BPM -> 3
        GlobalSendKind.VOCODER_MIX -> 4
    }

    /** Restores Android Studio MIDI settings, profile override, input filter, and learned MIDI map to clean defaults. */
    fun resetStudioSettings() {
        val defaults = MidiSettings()
        val audioOrPerfChanged = defaults.audioSharingExclusive != settings.audioSharingExclusive ||
            defaults.audioBufferBursts != settings.audioBufferBursts ||
            defaults.liveConcertMode != settings.liveConcertMode
        settings = defaults
        currentSettings = defaults
        prefs.edit()
            .remove(MidiSettings.PREFS_KEY)
            .remove(PREF_CONTROLLER_PROFILE)
            .apply()
        profileOverrideVolatile = null
        controllerProfileOverride = null
        input.select(ControllerInput.Selection.All)
        store.clear()
        store.setSpeed(1.0)
        extendedAbsPrev.clear()
        extendedRelAccum.clear()
        applySettings()
        if (audioOrPerfChanged) onAudioPerfChanged?.invoke()
    }

    /** Conservative Class-Compliant mode: DAW SysEx handshake (`9F 0C 7F`) & relative takeover remain disabled. */
    fun resendLaunchkeyDawInit(): Boolean = false

    private fun dispatchPadActions(actions: List<LaunchkeyPadAction>, syncMacros: Boolean = true) {
        for (padAct in actions) {
            when (padAct) {
                is LaunchkeyPadAction.FirmwareSysEx -> mainHandler.post {
                    feed.sysexToFirmware(padAct.bytes)
                }
                is LaunchkeyPadAction.EngineMidi -> {
                    engine.midiIn(padAct.bytes, 0, padAct.bytes.size)
                }
                is LaunchkeyPadAction.MacroToggle -> {
                    if (syncMacros) encoderBridge.syncMacro(padAct.macroIndex, padAct.value)
                    onMacroCc?.let { cb -> mainHandler.post { cb(padAct.macroIndex, padAct.value) } }
                }
                is LaunchkeyPadAction.OledFlash -> launchkeyDaw.showTempParam(padAct.line1, padAct.line2)
                LaunchkeyPadAction.RequestBankSync -> mainHandler.post { syncLaunchkeyDaw() }
            }
        }
    }

    private fun dispatchEncoderActions(actions: List<LaunchkeyEncoderAction>, isLaunchkey: Boolean) {
        for (encAct in actions) {
            when (encAct) {
                is LaunchkeyEncoderAction.TurnKnob -> {
                    val delta = encAct.delta.coerceIn(-24, 24)
                    if (delta != 0) {
                        if (encAct.knobIndex in 0..3) {
                            val k = PanelKnob.KN[encAct.knobIndex]
                            mainHandler.post { feed.turn(k, delta) }
                        } else if (encAct.knobIndex in 4..7) {
                            val slot = encAct.knobIndex - 4
                            mainHandler.post {
                                feed.sysexToFirmware(WorkstationSysEx.knobRow2(slot, delta))
                                onRow2Knob?.invoke(slot, delta)
                            }
                        }
                        if (isLaunchkey) {
                            launchkeyDaw.showTempParam(encAct.oledLabel, encAct.oledValue)
                        }
                    }
                }
                is LaunchkeyEncoderAction.SendMacro -> {
                    val out = byteArrayOf(
                        (0xB0 or (activeTrack.coerceIn(0, 3) and 0x0F)).toByte(),
                        (56 + encAct.macroIndex).toByte(),
                        encAct.value.coerceIn(0, 127).toByte(),
                    )
                    engine.midiIn(out, 0, out.size)
                    onMacroCc?.let { cb -> mainHandler.post { cb(encAct.macroIndex, encAct.value) } }
                    if (isLaunchkey) launchkeyDaw.showTempParam(encAct.oledLabel, encAct.oledValue)
                }
                is LaunchkeyEncoderAction.SelectTrack -> mainHandler.post {
                    val trk = encAct.track.coerceIn(0, 3)
                    activeTrack = trk
                    encoderBridge.syncTrack(trk)
                    feed.sysexToFirmware(WorkstationSysEx.partSelect(trk))
                    if (isLaunchkey) launchkeyDaw.showTempParam("TRACK", "T${trk + 1}")
                }
                is LaunchkeyEncoderAction.StepCategory -> mainHandler.post {
                    val cat2 = encoderBridge.currentCat2()
                    onStepCategory?.invoke(encAct.delta, cat2)
                    if (isLaunchkey) launchkeyDaw.showTempParam("CATEGORY", encoderBridge.currentCat2Label())
                }
                is LaunchkeyEncoderAction.StepEngine -> mainHandler.post {
                    onStepEngine?.invoke(encAct.delta)
                }
                is LaunchkeyEncoderAction.StepPreset -> mainHandler.post {
                    onStepPreset?.invoke(encAct.delta)
                }
                is LaunchkeyEncoderAction.CommitBrowse -> mainHandler.post {
                    PresetBrowserNavigator.commitAndClose()
                    if (isLaunchkey) launchkeyDaw.showTempParam("PRESET", encAct.presetId ?: "LOCKED")
                }
                is LaunchkeyEncoderAction.ShowOledTemp -> {
                    if (isLaunchkey) launchkeyDaw.showTempParam(encAct.line1, encAct.line2)
                }
                is LaunchkeyEncoderAction.SwitchEncoderBank -> mainHandler.post {
                    onSyncEncoderBank?.invoke(encAct.bank)
                    if (isLaunchkey) launchkeyDaw.showTempParam("ENC BANK", encAct.bank.label)
                }
            }
        }
    }

    private fun routeControllerMidi(
        desc: MidiDesc,
        @Suppress("UNUSED_PARAMETER") portIndex: Int,
        isDawPort: Boolean,
        bytes: ByteArray,
        len: Int,
    ) {
        if (len <= 0) return
        val msg = bytes.copyOf(len)
        val ms = currentSettings
        val detected = MidiControllerRegistry.detect(desc)
        if (detectedControllerProfile != detected) {
            mainHandler.post { detectedControllerProfile = detected }
        }
        val profile = profileOverrideVolatile ?: detected
        val isLaunchkey = profile == MidiControllerProfile.NOVATION_LK_MK4 || LaunchkeyProfile.isLaunchkey(desc)
        val parsedMsg = MidiMessage.of(msg)
        val srcKey = parsedMsg?.source
        val extMapping = if (ms.useLearnedMap && !learnArmed && srcKey != null) learnedExtended[srcKey] else null
        if (extMapping != null && parsedMsg != null) {
            val extTarget = MidiTarget.named(extMapping.target)
            if (extTarget != null && !extTarget.isNative) {
                if (isLaunchkey) {
                    launchkeyProbe.record(System.currentTimeMillis(), isDawPort, msg, msg.size, "LEARNED ${extTarget.id}")
                }
                dispatchExtendedLearnedMapping(extMapping, extTarget, parsedMsg, store.map.speed)
                return
            }
        }
        val rawLearned = ms.useLearnedMap && srcKey != null && srcKey in learnedNativeSources
        val autoMap = ms.launchkeyAutoMap && !learnArmed && !rawLearned
        if (!autoMap) {
            if (isLaunchkey) {
                launchkeyProbe.record(System.currentTimeMillis(), isDawPort, msg, msg.size, "RAW PASS (class-compliant)")
            }
            engine.midiIn(msg, 0, msg.size)
            if (!learnArmed) mirrorRawUiAction(msg)
            return
        }

        // Conservative Class-Compliant mode: Launchkey 49 MK4 operates as a standard USB MIDI controller
        // (notes, Pitch Bend, Mod Wheel, Sustain, AT, Ch 10 pads, free CCs mappable via Universal MIDI Learn).
        val effectiveProfile = if (isLaunchkey) MidiControllerProfile.GENERIC_CC else profile

        val state = controllerStates.getOrPut(desc.displayName) { ControllerTranslationState() }
        val actions = MidiControllerRegistry.translateMidiEvent(
            profile = effectiveProfile,
            msg = msg,
            activeTrack = activeTrack.coerceIn(0, 3),
            followActiveTrackCh1 = true,
            encoderMode = EncoderMode.ABSOLUTE,
            state = state,
            enabled = true,
            isDawPort = false,
        )
        if (isLaunchkey) {
            launchkeyProbe.record(
                timestampMs = System.currentTimeMillis(),
                isDawPort = isDawPort,
                bytes = msg,
                len = msg.size,
                decodedLabel = LaunchkeyProbeLog.describeActions(actions),
            )
        }
        for (action in actions) {
            when (action) {
                is Action.KnobTurn -> {
                    if (isLaunchkey) {
                        val encActions = encoderBridge.onKnobTurn(
                            knobIndex = action.knobIndex,
                            delta = action.delta,
                            value = if (action.isRelative) null else action.value,
                            paramLabel = { idx -> dawParamLabelProvider?.invoke(idx) },
                        )
                        dispatchEncoderActions(encActions, isLaunchkey = true)
                    } else {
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
                        }
                    }
                }
                is Action.Macro -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    encoderBridge.syncMacro(action.macroIndex, action.value)
                    onMacroCc?.let { cb -> mainHandler.post { cb(action.macroIndex, action.value) } }
                    if (isLaunchkey) {
                        val label = LaunchkeyProfile.MACRO_NAMES.getOrElse(action.macroIndex) { "MAC ${action.macroIndex + 1}" }
                        launchkeyDaw.showTempParam(label, "${action.value}")
                    }
                }
                is Action.TrackVolume -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    if (isLaunchkey) {
                        launchkeyDaw.showTempParam("T${action.trackIndex + 1} VOL", "${action.value}")
                    }
                }
                is Action.MasterVolume -> {
                    mainHandler.post { feed.sysexToFirmware(WorkstationSysEx.masterVolume(action.value)) }
                    if (isLaunchkey) {
                        launchkeyDaw.showTempParam("MASTER", "${action.value}")
                    }
                }
                is Action.GlobalSend -> {
                    val which = globalSendIndex(action.kind)
                    mainHandler.post { feed.sysexToFirmware(WorkstationSysEx.globalSend(which, action.value)) }
                    if (isLaunchkey) {
                        val label = LaunchkeyProfile.GLOBAL_SEND_NAMES.getOrElse(which) { action.kind.name }
                        val valText = if (action.kind == GlobalSendKind.TEMPO_BPM) {
                            "${40 + (action.value.coerceIn(0, 127) * 200) / 127} BPM"
                        } else {
                            "${action.value}"
                        }
                        launchkeyDaw.showTempParam(label, valText)
                    }
                }
                is Action.FaderButton -> {
                    mainHandler.post {
                        if (action.down) {
                            when (action.index) {
                                in 0..3 -> {
                                    val trk = action.index
                                    activeTrack = trk
                                    encoderBridge.syncTrack(trk)
                                    feed.sysexToFirmware(WorkstationSysEx.partSelect(trk))
                                    if (isLaunchkey) launchkeyDaw.showTempParam("TRACK", "T${trk + 1}")
                                }
                                in 4..7 -> {
                                    val trk = action.index - 4
                                    feed.sysexToFirmware(WorkstationSysEx.partMute(trk, 2))
                                    if (isLaunchkey) launchkeyDaw.showTempParam("T${trk + 1} MUTE", "TOGGLE")
                                }
                                8 -> {
                                    feed.sysexToFirmware(WorkstationSysEx.compareToggle())
                                    if (isLaunchkey) launchkeyDaw.showTempParam("COMPARE", "A / B")
                                }
                            }
                        }
                        onFaderButton?.invoke(action.index, action.down)
                    }
                }
                is Action.ControlTouch -> {
                    if (action.touched && isLaunchkey) {
                        val peek = encoderBridge.onTouch(
                            kind = action.kind,
                            index = action.index,
                            touched = true,
                            paramLabel = { idx -> dawParamLabelProvider?.invoke(idx) },
                            paramValueText = { idx ->
                                dawParamValueTextProvider?.invoke(idx)
                                    ?: state.targetKnobValues.getOrNull(idx)?.toString()
                            },
                            faderValueText = { idx -> dawFaderValueTextProvider?.invoke(idx) },
                            engineLabel = dawEngineLabelProvider?.invoke().orEmpty(),
                            presetLabel = dawPresetLabelProvider?.invoke().orEmpty(),
                        )
                        if (peek != null) {
                            launchkeyDaw.showTempParam(peek.line1, peek.line2)
                        }
                    }
                }
                is Action.NavButton -> {
                    if (action.command == NavCommand.SHIFT) {
                        encoderBridge.shiftHeld = action.down
                    }
                    mainHandler.post {
                        if (action.down) {
                            val browserOpen = dawBrowserOpenProvider?.invoke() == true || PresetBrowserNavigator.isRegistered
                            when (action.command) {
                                NavCommand.TRACK_PREV,
                                NavCommand.TRACK_NEXT -> {
                                    val navActions = encoderBridge.handleNavForBrowserOrSurface(
                                        cmd = action.command,
                                        browserOpen = browserOpen,
                                        shiftHeld = encoderBridge.shiftHeld,
                                    )
                                    dispatchEncoderActions(navActions, isLaunchkey = isLaunchkey)
                                }
                                NavCommand.PAGE_UP,
                                NavCommand.PAGE_DOWN -> {
                                    val navActions = encoderBridge.handleNavForBrowserOrSurface(
                                        cmd = action.command,
                                        browserOpen = browserOpen,
                                        shiftHeld = encoderBridge.shiftHeld,
                                    )
                                    if (navActions.isNotEmpty()) {
                                        dispatchEncoderActions(navActions, isLaunchkey = isLaunchkey)
                                    } else {
                                        val dir = if (action.command == NavCommand.PAGE_UP) -1 else 1
                                        feed.sysexToFirmware(WorkstationSysEx.pageStep(dir))
                                        if (isLaunchkey) launchkeyDaw.showTempParam("PAGE", if (dir < 0) "PREV" else "NEXT")
                                    }
                                }
                                NavCommand.PAD_BANK_UP -> {
                                    val bank = padBanks.stepBank(1)
                                    if (bank == LaunchkeyPadBank.SKIFF_OR_SCENE) {
                                        feed.sysexToFirmware(WorkstationSysEx.skiffStep(0, 0))
                                    }
                                    if (isLaunchkey) launchkeyDaw.showTempParam(bank.bannerLine1, bank.bannerLine2)
                                    syncLaunchkeyDaw()
                                }
                                NavCommand.PAD_BANK_DOWN -> {
                                    val bank = padBanks.stepBank(-1)
                                    if (bank == LaunchkeyPadBank.SKIFF_OR_SCENE) {
                                        feed.sysexToFirmware(WorkstationSysEx.skiffStep(0, 0))
                                    }
                                    if (isLaunchkey) launchkeyDaw.showTempParam(bank.bannerLine1, bank.bannerLine2)
                                    syncLaunchkeyDaw()
                                }
                                NavCommand.UNDO -> {
                                    feed.sysexToFirmware(WorkstationSysEx.undo())
                                    if (isLaunchkey) launchkeyDaw.showTempParam("UNDO", "OK")
                                }
                                NavCommand.SCENE_LAUNCH -> {
                                    if (browserOpen) {
                                        PresetBrowserNavigator.commitAndClose()
                                        if (isLaunchkey) launchkeyDaw.showTempParam("PRESET", "SELECTED")
                                    } else if (padBanks.activeBank == LaunchkeyPadBank.SKIFF_OR_SCENE && padBanks.page3SceneMode) {
                                        feed.sysexToFirmware(WorkstationSysEx.sceneLaunch(activeTrack.coerceIn(0, 3)))
                                        if (isLaunchkey) launchkeyDaw.showTempParam("SCENE", "LAUNCH ALL")
                                    } else if (isLaunchkey) {
                                        launchkeyDaw.showTempParam("SCENE", "LAUNCH")
                                    }
                                }
                                NavCommand.FUNCTION -> {
                                    if (padBanks.activeBank == LaunchkeyPadBank.SKIFF_OR_SCENE) {
                                        val sceneMode = padBanks.togglePage3SceneMode()
                                        if (isLaunchkey) {
                                            launchkeyDaw.showTempParam(
                                                "PAD 3/4",
                                                if (sceneMode) "4x4 SCENES" else "16-STEP SKIFF",
                                            )
                                        }
                                        syncLaunchkeyDaw()
                                    } else if (isLaunchkey) {
                                        launchkeyDaw.showTempParam("FUNC", "PRESS")
                                    }
                                }
                                NavCommand.CAPTURE_MIDI -> {
                                    feed.sysexToFirmware(WorkstationSysEx.skiffStep(4, 0))
                                    if (isLaunchkey) launchkeyDaw.showTempParam("CAPTURE", "RETRO REC")
                                }
                                NavCommand.QUANTISE -> {
                                    onQuantisePressed?.invoke()
                                    if (isLaunchkey) launchkeyDaw.showTempParam("QUANTISE", "1/16 SNAP")
                                }
                                NavCommand.METRONOME -> {
                                    feed.sysexToFirmware(WorkstationSysEx.skiffStep(2, 0))
                                    if (isLaunchkey) launchkeyDaw.showTempParam("METRO", "TOGGLE")
                                }
                                NavCommand.LOOP -> {
                                    feed.sysexToFirmware(WorkstationSysEx.skiffStep(3, 0))
                                    if (isLaunchkey) launchkeyDaw.showTempParam("LOOP", "TOGGLE")
                                }
                                NavCommand.SHIFT -> {
                                    if (isLaunchkey) launchkeyDaw.showTempParam("SHIFT", "HELD")
                                }
                            }
                        }
                        onNavButton?.invoke(action.command, action.down)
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
                    if (isLaunchkey) {
                        launchkeyDaw.showTempParam("ARP SNAP", "SLOT ${action.slot + 1}")
                    }
                }
                is Action.Note -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    mainHandler.post { activeFaceplateUi()?.onExternalMidiNote(action.note, action.down) }
                }
                is Action.PitchBend -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    mainHandler.post { activeFaceplateUi()?.onExternalPitchBend(action.value14) }
                }
                is Action.ModWheel -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                    mainHandler.post { activeFaceplateUi()?.onExternalModWheel(action.value) }
                }
                is Action.Sustain -> {
                    val out = action.toMidiBytes()
                    engine.midiIn(out, 0, out.size)
                }
                is Action.PolyAftertouch -> {
                    val padIdx = if (isLaunchkey && isDawPort) {
                        LaunchkeyProfile.padIndexForDawNote(action.note)
                            ?: if (action.note in 36..51) action.note - 36 else null
                    } else {
                        null
                    }
                    if (padIdx != null) {
                        val patActions = padBanks.onPadPolyAftertouch(
                            padIndex = padIdx,
                            pressure = action.pressure,
                            activeTrack = activeTrack.coerceIn(0, 3),
                        )
                        dispatchPadActions(patActions, syncMacros = false)
                    } else {
                        val out = action.toMidiBytes()
                        engine.midiIn(out, 0, out.size)
                    }
                }
                is Action.PassThrough -> {
                    engine.midiIn(action.bytes, 0, action.bytes.size)
                    mirrorRawUiAction(action.bytes)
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
        engine.setMidiCurve(m.velocityCurve.code)
        engine.setConcertMode(m.liveConcertMode)
        feed.updateVelocityCurve(m.velocityCurve)
        link.setKeyTouch(m.keyTouchFlags)
        launchkeyDaw.setEnabled(m.launchkeyDawSync)
        syncFirmwareMidiPerfSettings()
    }

    /** Pushes MPE zone routing & Pitch Bend RPN 00 00 range to the booted firmware safely. */
    fun syncFirmwareMidiPerfSettings() {
        if (engine.status().optInt("booted", 0) == 0) return
        val m = settings
        engine.sysexIn(WorkstationSysEx.setGlobalRoute(if (m.mpeEnabled) 6 else 0))
        engine.sysexIn(WorkstationSysEx.setMpeConfig(trk = activeTrack.coerceIn(0, 3), bendSemi = m.pitchBendSemitones))
        val chCount = if (m.mpeEnabled) 16 else 4
        for (ch in 0 until chCount) {
            for (pkt in WorkstationSysEx.pitchBendRangeRpnFrames(ch, m.pitchBendSemitones)) {
                engine.midiIn(pkt, 0, pkt.size, toFirmware = true)
            }
        }
    }

    /** Attaches live UI state & slot-label providers for Launchkey MK4 DAW pad, OLED, touch-to-peek, and browse feedback. */
    fun attachUiState(stateProvider: () -> LaunchkeyDawState?, paramLabelProvider: (Int) -> String?) {
        dawStateProvider = stateProvider
        dawParamLabelProvider = paramLabelProvider
    }

    /** Attaches extended Launchkey MK4 bridge providers (value text, button LED telemetry, and browser/engine steppers). */
    fun attachWorkstationBridge(
        paramValueText: (Int) -> String?,
        faderValueText: (Int) -> String?,
        engineLabel: () -> String,
        presetLabel: () -> String,
        browserOpen: () -> Boolean,
        buttonLedSnapshot: () -> LaunchkeyButtonLedSnapshot,
        activeClips: () -> List<Int>,
        syncEncoderBank: (LaunchkeyEncoderBank) -> Unit,
        stepCategory: (delta: Int, cat2: Cat2?) -> Unit,
        stepEngine: (delta: Int) -> Unit,
        stepPreset: (delta: Int) -> Unit,
        quantisePressed: () -> Unit,
    ) {
        dawParamValueTextProvider = paramValueText
        dawFaderValueTextProvider = faderValueText
        dawEngineLabelProvider = engineLabel
        dawPresetLabelProvider = presetLabel
        dawBrowserOpenProvider = browserOpen
        dawButtonLedSnapshotProvider = buttonLedSnapshot
        dawActiveClipsProvider = activeClips
        onSyncEncoderBank = syncEncoderBank
        onStepCategory = stepCategory
        onStepEngine = stepEngine
        onStepPreset = stepPreset
        onQuantisePressed = quantisePressed
    }

    /** Mirrors raw MIDI Pitch Bend, Mod Wheel (CC 1), and Note On/Off to the live UI faceplate. */
    private fun mirrorRawUiAction(msg: ByteArray) {
        if (msg.size < 3) return
        val status = msg[0].toInt() and 0xF0
        val d1 = msg[1].toInt() and 0x7F
        val d2 = msg[2].toInt() and 0x7F
        when (status) {
            0xE0 -> {
                val v14 = d1 or (d2 shl 7)
                mainHandler.post { activeFaceplateUi()?.onExternalPitchBend(v14) }
            }
            0xB0 -> if (d1 == 1) {
                mainHandler.post { activeFaceplateUi()?.onExternalModWheel(d2) }
            }
            0x90 -> {
                val on = d2 > 0
                mainHandler.post { activeFaceplateUi()?.onExternalMidiNote(d1, on) }
            }
            0x80 -> {
                mainHandler.post { activeFaceplateUi()?.onExternalMidiNote(d1, false) }
            }
        }
    }

    /** Executes a Universal MIDI Learn mapping targeting a non-native Workstation UI / SysEx control. */
    private fun dispatchExtendedLearnedMapping(
        mapping: MidiMapping,
        target: MidiTarget,
        msg: MidiMessage,
        speed: Double,
    ) {
        val mode = mapping.mode ?: MidiMode.ABS
        val rawVal = msg.value.coerceIn(0, 127)
        val deltaSteps: Int = if (msg.kind == MidiMessage.Kind.CC) {
            when (mode) {
                MidiMode.REL64 -> ((rawVal - 64) * speed).roundToInt()
                MidiMode.REL2C -> {
                    val signed = if (rawVal <= 63) rawVal else rawVal - 128
                    (signed * speed).roundToInt()
                }
                MidiMode.RELSIGN -> {
                    val mag = rawVal and 0x3F
                    val signed = if ((rawVal and 0x40) != 0) -mag else mag
                    (signed * speed).roundToInt()
                }
                MidiMode.ABS -> {
                    val prev = extendedAbsPrev.put(mapping.src, rawVal)
                    if (prev == null) 0 else ((rawVal - prev) * speed).roundToInt()
                }
            }
        } else {
            0
        }

        mainHandler.post {
            val ui = activeFaceplateUi()
            when {
                target.isExtendedEncoder && target.extIndex in 0..3 -> {
                    val slot = target.extIndex
                    val stepDelta = if (mode == MidiMode.ABS) {
                        val acc = (extendedRelAccum[mapping.src] ?: 0) + deltaSteps
                        val det = acc / 4
                        extendedRelAccum[mapping.src] = acc - det * 4
                        det
                    } else {
                        deltaSteps
                    }.coerceIn(-16, 16)
                    if (stepDelta != 0) {
                        feed.sysexToFirmware(WorkstationSysEx.knobRow2(slot, stepDelta))
                        onRow2Knob?.invoke(slot, stepDelta)
                        ui?.onExtendedMidiTarget?.invoke(target, rawVal, true)
                    }
                }
                target.isMacro && target.extIndex in 0..7 -> {
                    val idx = target.extIndex
                    val nextVal = if (mode == MidiMode.ABS) {
                        rawVal
                    } else {
                        val cur = ui?.macroValues?.getOrElse(idx) { 64 } ?: 64
                        (cur + deltaSteps).coerceIn(0, 127)
                    }
                    val trk = activeTrack.coerceIn(0, 3)
                    feed.midiToFirmware(byteArrayOf((0xB0 or trk).toByte(), (56 + idx).toByte(), nextVal.toByte()))
                    ui?.setMacroValue(idx, nextVal)
                    onMacroCc?.invoke(idx, nextVal)
                    ui?.onExtendedMidiTarget?.invoke(target, nextVal, true)
                }
                target.id.startsWith("T") && target.id.length == 2 && target.extIndex in 0..3 -> {
                    val trk = target.extIndex
                    val down = if (msg.kind == MidiMessage.Kind.NOTE) msg.on else rawVal >= 64
                    if (down) {
                        ui?.optimisticPartSelect(trk)
                        feed.sysexToFirmware(WorkstationSysEx.partSelect(trk))
                        feed.requestTelemRefresh(immediate = true)
                    }
                    ui?.onExtendedMidiTarget?.invoke(target, rawVal, down)
                }
                target.id.startsWith("PAD_") && target.extIndex in 0..15 -> {
                    val down = if (msg.kind == MidiMessage.Kind.NOTE) msg.on else rawVal >= 64
                    feed.sysexToFirmware(WorkstationSysEx.fxPadHold(target.extIndex, down))
                    ui?.onExtendedMidiTarget?.invoke(target, rawVal, down)
                }
                target.isExtendedButton -> {
                    val down = if (msg.kind == MidiMessage.Kind.NOTE) msg.on else rawVal >= 64
                    if (down) {
                        when (target.id) {
                            "PANIC" -> triggerMidiPanic(feed)
                            "PRST" -> ui?.let { it.presetBrowserOpen = !it.presetBrowserOpen }
                            "ENG_PREV" -> {
                                feed.sysexToFirmware(WorkstationSysEx.enginePrev())
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "ENG_NEXT" -> {
                                feed.sysexToFirmware(WorkstationSysEx.engineNext())
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "CMP" -> ui?.let { triggerCompareTap(feed, it) }
                            "MOD" -> ui?.let { it.modGridOpen = !it.modGridOpen }
                            "RST" -> {
                                feed.sysexToFirmware(WorkstationSysEx.resetPage())
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "HOLD" -> {
                                feed.sysexToFirmware(WorkstationSysEx.arpLatch(null))
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "TAP" -> feed.sysexToFirmware(WorkstationSysEx.tapTempo())
                            "MUTATE" -> {
                                feed.sysexToFirmware(WorkstationSysEx.mutate())
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "UNDO" -> {
                                feed.sysexToFirmware(WorkstationSysEx.undo())
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "SCN" -> {
                                val nextScene = ((ui?.v100SceneMatrix?.activeScene ?: 0) + 1) and 3
                                feed.sysexToFirmware(WorkstationSysEx.sceneLaunch(nextScene))
                            }
                            "LAB" -> ui?.let { it.soundLabOpen = !it.soundLabOpen }
                            "BANK" -> ui?.let {
                                it.knobBank = if (it.knobBank == FaceplateUi.KnobBank.PANEL) {
                                    FaceplateUi.KnobBank.MACROS
                                } else {
                                    FaceplateUi.KnobBank.PANEL
                                }
                            }
                            "PAGE_PREV" -> {
                                feed.sysexToFirmware(WorkstationSysEx.pageStep(-1))
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "PAGE_NEXT" -> {
                                feed.sysexToFirmware(WorkstationSysEx.pageStep(1))
                                feed.requestTelemRefresh(immediate = true)
                            }
                            "PRST_PREV" -> onStepPreset?.invoke(-1)
                            "PRST_NEXT" -> onStepPreset?.invoke(1)
                        }
                    }
                    ui?.onExtendedMidiTarget?.invoke(target, rawVal, down)
                }
            }
        }
    }

    /** Periodic main-thread sync (no-op in Conservative Class-Compliant Launchkey mode). */
    fun syncLaunchkeyDaw(nowMs: Long = android.os.SystemClock.elapsedRealtime()) {
        val state = dawStateProvider?.invoke()
        if (state != null) {
            encoderBridge.syncTrack(state.activeTrack)
        }
        // Launchkey MK4 runs in Class-Compliant mode: no DAW SysEx or LED/OLED takeover packets are transmitted.
    }

    /** Learn: the sheet closes, the faceplate picks controls (a MIDI input on: All when it was None) */
    fun startLearn(ui: FaceplateUi) {
        if (input.selection == ControllerInput.Selection.None) input.select(ControllerInput.Selection.All)
        learn.start(ui)
    }

    /** the app going away: Launchkey DAW disabled */
    fun willClose() { launchkeyDaw.willClose() }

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
