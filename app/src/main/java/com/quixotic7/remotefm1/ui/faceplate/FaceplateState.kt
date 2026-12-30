// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Sources/RFMKit/Faceplate/Faceplate.swift (FaceplateUI, PanelChip) and
// ScreenProtector.swift (ScreenProtector)
// The faceplate's own state (the view, the deck, the knob set, the keybeds' scroll, the sheet, the display alone),
// the status chip, and the screen protector's one setting.
package com.quixotic7.remotefm1.ui.faceplate

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.preset.PresetSysExReply
import com.quixotic7.remotefm1.ui.faceplate.protocol.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Display scale preference constants and safe reader for "rfm1.displayScale". */
object DisplayScalePrefs {
    const val KEY = "rfm1.displayScale"
    const val DEFAULT = 1.50f
    const val MIN = 1.00f
    const val MAX = 2.00f
    val PRESETS = listOf(1.00f, 1.25f, 1.50f, 1.75f, 2.00f)

    fun sanitize(value: Float): Float =
        if (value.isNaN() || value.isInfinite()) DEFAULT else value.coerceIn(MIN, MAX)

    fun read(prefs: SharedPreferences?): Float {
        if (prefs == null || !prefs.contains(KEY)) return DEFAULT
        val raw = try {
            prefs.getFloat(KEY, DEFAULT)
        } catch (_: ClassCastException) {
            prefs.getString(KEY, null)?.toFloatOrNull() ?: DEFAULT
        }
        return sanitize(raw)
    }
}

/** Curated host LCD color calibration presets for GPU-accelerated ColorMatrix rendering. */
enum class DisplayTonePreset(
    val raw: String,
    val label: String,
    val saturation: Float,
    val brightness: Float,
    val contrast: Float,
    val redGain: Float = 1.0f,
    val greenGain: Float = 1.0f,
    val blueGain: Float = 1.0f,
) {
    SOFT_STUDIO("soft_studio", "Soft Studio", 0.78f, 0.86f, 0.95f),
    NIGHT_DIM("night_dim", "Night Dim", 0.68f, 0.74f, 0.92f),
    VIVID_FULL("vivid_full", "Vivid 100%", 1.00f, 1.00f, 1.00f),
    WARM_AMBER("warm_amber", "Warm Amber", 0.75f, 0.85f, 0.95f, redGain = 1.04f, greenGain = 0.97f, blueGain = 0.84f);

    fun toTone(): DisplayTone = DisplayTone(
        preset = this,
        saturation = saturation,
        brightness = brightness,
        contrast = contrast,
        redGain = redGain,
        greenGain = greenGain,
        blueGain = blueGain,
    )

    companion object {
        val DEFAULT: DisplayTonePreset = VIVID_FULL

        fun of(raw: String?): DisplayTonePreset =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}

/** Calibrated host LCD tone parameters converted into a 4x5 GPU ColorMatrix without CPU pixel copies. */
@Immutable
data class DisplayTone(
    val preset: DisplayTonePreset = DisplayTonePreset.DEFAULT,
    val saturation: Float = preset.saturation,
    val brightness: Float = preset.brightness,
    val contrast: Float = preset.contrast,
    val redGain: Float = preset.redGain,
    val greenGain: Float = preset.greenGain,
    val blueGain: Float = preset.blueGain,
) {
    val isPresetExact: Boolean
        get() = abs(saturation - preset.saturation) < 0.005f &&
            abs(brightness - preset.brightness) < 0.005f &&
            abs(contrast - preset.contrast) < 0.005f &&
            abs(redGain - preset.redGain) < 0.005f &&
            abs(greenGain - preset.greenGain) < 0.005f &&
            abs(blueGain - preset.blueGain) < 0.005f

    val isIdentity: Boolean
        get() = abs(saturation - 1f) < 0.0005f &&
            abs(brightness - 1f) < 0.0005f &&
            abs(contrast - 1f) < 0.0005f &&
            abs(redGain - 1f) < 0.0005f &&
            abs(greenGain - 1f) < 0.0005f &&
            abs(blueGain - 1f) < 0.0005f

    val displayLabel: String
        get() = if (isPresetExact) preset.label else "${preset.label} (Custom)"

    fun colorMatrix(): ColorMatrix {
        val s = DisplayTonePrefs.sanitizeSaturation(saturation)
        val b = DisplayTonePrefs.sanitizeBrightness(brightness)
        val c = DisplayTonePrefs.sanitizeContrast(contrast)
        val invSat = 1f - s
        val rW = 0.213f * invSat
        val gW = 0.715f * invSat
        val bW = 0.072f * invSat

        val gR = redGain * b * c
        val gG = greenGain * b * c
        val gB = blueGain * b * c
        val tBase = 127.5f * (1f - c) * b
        val tR = redGain * tBase
        val tG = greenGain * tBase
        val tB = blueGain * tBase

        return ColorMatrix(
            floatArrayOf(
                gR * (rW + s), gR * gW, gR * bW, 0f, tR,
                gG * rW, gG * (gW + s), gG * bW, 0f, tG,
                gB * rW, gB * gW, gB * (bW + s), 0f, tB,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }

    fun colorFilter(): ColorFilter? = if (isIdentity) null else ColorFilter.colorMatrix(colorMatrix())

    companion object {
        val DEFAULT: DisplayTone = DisplayTonePreset.DEFAULT.toTone()
    }
}

/** SharedPreferences reader/writer for [DisplayTone] under `"rfm1"`. */
object DisplayTonePrefs {
    const val KEY_PRESET = "rfm1.displayTone.preset"
    const val KEY_SATURATION = "rfm1.displayTone.saturation"
    const val KEY_BRIGHTNESS = "rfm1.displayTone.brightness"
    const val MIN_SATURATION = 0.40f
    const val MAX_SATURATION = 1.00f
    const val MIN_BRIGHTNESS = 0.50f
    const val MAX_BRIGHTNESS = 1.00f
    const val MIN_CONTRAST = 0.80f
    const val MAX_CONTRAST = 1.05f

    fun sanitizeSaturation(value: Float, fallback: Float = DisplayTonePreset.DEFAULT.saturation): Float =
        if (value.isNaN() || value.isInfinite()) fallback else value.coerceIn(MIN_SATURATION, MAX_SATURATION)

    fun sanitizeBrightness(value: Float, fallback: Float = DisplayTonePreset.DEFAULT.brightness): Float =
        if (value.isNaN() || value.isInfinite()) fallback else value.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)

    fun sanitizeContrast(value: Float, fallback: Float = DisplayTonePreset.DEFAULT.contrast): Float =
        if (value.isNaN() || value.isInfinite()) fallback else value.coerceIn(MIN_CONTRAST, MAX_CONTRAST)

    private fun readFloat(prefs: SharedPreferences, key: String, fallback: Float): Float = try {
        prefs.getFloat(key, fallback)
    } catch (_: ClassCastException) {
        prefs.getString(key, null)?.toFloatOrNull() ?: fallback
    }

    fun read(prefs: SharedPreferences?): DisplayTone {
        if (prefs == null) return DisplayTone.DEFAULT
        val preset = DisplayTonePreset.of(prefs.getString(KEY_PRESET, null))
        val sat = if (prefs.contains(KEY_SATURATION)) {
            sanitizeSaturation(readFloat(prefs, KEY_SATURATION, preset.saturation), preset.saturation)
        } else {
            preset.saturation
        }
        val bri = if (prefs.contains(KEY_BRIGHTNESS)) {
            sanitizeBrightness(readFloat(prefs, KEY_BRIGHTNESS, preset.brightness), preset.brightness)
        } else {
            preset.brightness
        }
        return preset.toTone().copy(saturation = sat, brightness = bri)
    }

    fun write(prefs: SharedPreferences?, tone: DisplayTone) {
        prefs?.edit()
            ?.putString(KEY_PRESET, tone.preset.raw)
            ?.putFloat(KEY_SATURATION, sanitizeSaturation(tone.saturation, tone.preset.saturation))
            ?.putFloat(KEY_BRIGHTNESS, sanitizeBrightness(tone.brightness, tone.preset.brightness))
            ?.apply()
    }
}

/** Observable state holder bridging Settings (`SheetPages`) and `DisplayView` (`Parts`). */
object DisplayToneStore {
    var current by mutableStateOf(DisplayTone.DEFAULT)
        private set
    private var loaded = false

    fun ensureLoaded(prefs: SharedPreferences?) {
        if (!loaded && prefs != null) {
            current = DisplayTonePrefs.read(prefs)
            loaded = true
        }
    }

    fun reload(prefs: SharedPreferences?) {
        if (prefs != null) {
            current = DisplayTonePrefs.read(prefs)
            loaded = true
        }
    }

    fun selectPreset(prefs: SharedPreferences?, preset: DisplayTonePreset) {
        val next = preset.toTone()
        current = next
        loaded = true
        DisplayTonePrefs.write(prefs, next)
    }

    fun setSaturation(prefs: SharedPreferences?, saturation: Float) {
        val next = current.copy(saturation = DisplayTonePrefs.sanitizeSaturation(saturation, current.preset.saturation))
        current = next
        loaded = true
        DisplayTonePrefs.write(prefs, next)
    }

    fun setBrightness(prefs: SharedPreferences?, brightness: Float) {
        val next = current.copy(brightness = DisplayTonePrefs.sanitizeBrightness(brightness, current.preset.brightness))
        current = next
        loaded = true
        DisplayTonePrefs.write(prefs, next)
    }

    internal fun resetForTest() {
        current = DisplayTone.DEFAULT
        loaded = false
    }
}


/** LED illumination style for the 4×4 RGB Performance Pads. */
enum class PadLedStyle(val raw: String, val label: String) {
    RAINBOW("rainbow", "Rainbow"),
    FAMILY("family", "Family"),
    BEAT_PULSE("beat_pulse", "Beat Pulse");

    fun next(): PadLedStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(raw: String?): PadLedStyle =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: RAINBOW
    }
}

val LocalFaceplateUi = staticCompositionLocalOf<FaceplateUi?> { null }

/** Registry and helpers for extended Workstation MIDI Learn / controller target IDs. */
object WorkstationMidiTargets {
    val ROW2_KNOBS = listOf("K5", "K6", "K7", "K8")
    val MACRO_KNOBS = listOf("M1", "M2", "M3", "M4", "M5", "M6", "M7", "M8")
    val USER_DSP_PARAMS = (1..8).map { "UDSP$it" }
    val PART_BUTTONS = (1..8).map { "T$it" }
    val ACTION_BUTTONS = listOf(
        "PANIC", "PRST", "ENG-", "ENG+", "RST", "CMP", "MOD",
        "HOLD", "TAP", "MUTATE", "UNDO", "SCN", "LAB", "BANK",
        "PAGE-", "PAGE+", "PRST-", "PRST+",
    )
    val PADS = (1..16).map { "PAD$it" }
    val ALL_EXTENDED: Set<String> = (ROW2_KNOBS + MACRO_KNOBS + USER_DSP_PARAMS + PART_BUTTONS + ACTION_BUTTONS + PADS).toSet()

    fun padTargetId(padIndex0: Int): String = "PAD${padIndex0.coerceIn(0, 15) + 1}"

    fun userDspTargetId(paramIndex0: Int): String = "UDSP${paramIndex0.coerceIn(0, 7) + 1}"

    fun normalizeTargetId(raw: String?): String {
        val clean = raw?.trim()?.uppercase().orEmpty()
            .replace("−", "-")
            .replace("_", "")
        return when (clean) {
            "ENGPREV" -> "ENG-"
            "ENGNEXT" -> "ENG+"
            "PAGEPREV" -> "PAGE-"
            "PAGENEXT" -> "PAGE+"
            "PRSTPREV" -> "PRST-"
            "PRSTNEXT" -> "PRST+"
            else -> clean
        }
    }

    fun isExtendedTarget(id: String?): Boolean {
        val norm = normalizeTargetId(id)
        if (norm in ALL_EXTENDED) return true
        return norm.startsWith("KN") && norm.length == 3 && norm[2] in '5'..'8'
    }
}

class FaceplateUi {
    enum class Page(val raw: String, val title: String) {
        FULL("full", "Workstation");

        companion object {
            fun of(s: String?): Page? = when (s?.trim()?.lowercase()) {
                "full", "screen", "workstation", "ws", "controls", "ctrl" -> FULL
                else -> null
            }
        }
    }
    enum class Deck(val raw: String) { BUTTONS("buttons"), KEYS("keys");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }
    enum class KnobSet(val raw: String) { MAIN("main"), KN("kn");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }
    enum class KnobBank(val raw: String) { PANEL("panel"), MACROS("macros");
        companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } } }

    var page by mutableStateOf(Page.FULL)
    var deck by mutableStateOf(Deck.BUTTONS)
    var knobSet by mutableStateOf(KnobSet.MAIN)
    var knobBank by mutableStateOf(KnobBank.PANEL)
    var padLedStyle by mutableStateOf(PadLedStyle.RAINBOW)
    var displayScale by mutableFloatStateOf(DisplayScalePrefs.DEFAULT)
    var displayTone by mutableStateOf(DisplayTone.DEFAULT)
    val macroValues = mutableStateListOf(64, 64, 64, 64, 64, 64, 64, 64)
    val macroLatched = mutableStateListOf(false, false, false, false, false, false, false, false)
    val row2Turns = mutableStateListOf(0, 0, 0, 0)
    val slotTelem = mutableStateListOf(
        SlotTelem(), SlotTelem(), SlotTelem(), SlotTelem(),
        SlotTelem(), SlotTelem(), SlotTelem(), SlotTelem(),
    )
    var activePart by mutableIntStateOf(0)
    var arpLatchActive by mutableStateOf(false)
    var liveEngineId by mutableStateOf<Int?>(null)
    var xyzSchema by mutableStateOf<WorkstationSysExReply.XyzEngineSchema?>(null)
    var compareHasA by mutableStateOf(false)
    var compareShowingA by mutableStateOf(false)
    var telemArmed by mutableStateOf(false)
    var externalPitchNorm by mutableFloatStateOf(0.5f)
    var externalModNorm by mutableFloatStateOf(0f)
    val externalMidiNotes = mutableStateListOf<Int>()
    var followExternalMidiRange by mutableStateOf(true)
    var onExtendedMidiTarget: ((com.quixotic7.remotefm1.midi.MidiTarget, Int, Boolean) -> Unit)? = null
    var firmwareEngineCount by mutableStateOf<Int?>(null)
    var engineRosterMismatch by mutableStateOf(false)
    val dynamicEngines = mutableStateListOf<FrankenLuccaEngine>()
    private val lastExtCcValues = HashMap<String, Int>()
    var dawMasterVol7 by mutableIntStateOf(127)
    var dawBpm by mutableIntStateOf(120)
    var dawPlaying by mutableStateOf(false)
    var dawRecording by mutableStateOf(false)
    var dawClickOn by mutableStateOf(false)
    var dawSongLoop by mutableStateOf(false)
    var trackCount by mutableIntStateOf(8)
    var trackConfigSynced by mutableStateOf(false)
    var dawPartsOffMask by mutableIntStateOf(0xF0)
    var partsOffMask: Int
        get() = dawPartsOffMask
        set(value) { dawPartsOffMask = value and 0xFF }
    var dawSkiffStepMask16 by mutableIntStateOf(0)
    var dawPlayStep16 by mutableIntStateOf(127)
    var dawFxLatchedMask by mutableIntStateOf(0)
    var selectedPart: Int
        get() = activePart
        set(value) { activePart = value.coerceIn(0, (trackCount - 1).coerceIn(0, 7)) }

    fun isTrackDisabled(track: Int): Boolean = ((dawPartsOffMask ushr track.coerceIn(0, 7)) and 1) != 0
    var selectedEngineId: Int?
        get() = liveEngineId
        set(value) { liveEngineId = value }
    var enginePickerOpen by mutableStateOf(false)
    var presetBrowserOpen by mutableStateOf(false)
    var presetBrowserPackExpanded by mutableStateOf(false)
    var activePresetId by mutableStateOf<String?>(null)
    var activePresetName by mutableStateOf("")
    var transportPaused by mutableStateOf(false)
    var seqPhrasePreviewId by mutableIntStateOf(-1)
    // v5.35 unified sequencer telemetry (synced via ED_CRV op 94 sub 30..35)
    var seqBank by mutableIntStateOf(0)
    var seqPageActiveMask by mutableIntStateOf(0)
    var seqPageAccentMask by mutableIntStateOf(0)
    var seqIdx by mutableIntStateOf(0)
    var seqSlen by mutableIntStateOf(16)
    var seqRecMask8 by mutableIntStateOf(0)
    var seqArbMask by mutableIntStateOf(0x1F)
    var grooveFeelIdx by mutableIntStateOf(0)
    var grooveIntensity by mutableIntStateOf(0)
    var npuGrooveActive by mutableStateOf(false)
    var chordCondOn by mutableStateOf(false)
    var chordCondFollowMask by mutableIntStateOf(0)
    var chordCondPreset by mutableIntStateOf(1)
    var canonOn by mutableStateOf(false)
    var polyNum by mutableIntStateOf(1)
    var polyDen by mutableIntStateOf(1)
    var surge2State by mutableStateOf(Surge2InspectUiState())
    var modGridOpen by mutableStateOf(false)
    var soundLabOpen by mutableStateOf(false)
    var xyzDrawerOpen by mutableStateOf(false)
    var soundLabStartTab by mutableIntStateOf(0)
    var genLabOpen by mutableStateOf(false)
    var genLabModeIdx by mutableIntStateOf(7) // default TONNTZ (7)
    var genLabSeed by mutableIntStateOf(1)
    var raveLatentSyncSeq by mutableIntStateOf(0)
    var knobStepLock by mutableStateOf(false)
    var vocoderDeck by mutableStateOf(VocoderDeckUiState())
    var pendingMicPermRequest by mutableStateOf(false)
    var neuralLatentSyncSeq by mutableIntStateOf(0)
    var v090State by mutableStateOf(V090WorkstationState())
    var v100VitalisDual by mutableStateOf(VitalisDualUiState())
    var v100LfoIdx by mutableIntStateOf(0)
    val v100LfoPaths = mutableStateListOf(LfoChaosUiState(), LfoChaosUiState(preset = 1))
    var v100DrawFlt by mutableStateOf(DrawFltUiState())
    var v100MbNeural by mutableStateOf(MbNeuralUiState())
    var v100SceneMatrix by mutableStateOf(SceneMatrixUiState())
    var v526Resample by mutableStateOf(ResampleUiState())
    var v526SceneMorph by mutableStateOf(SceneMorphUiState())
    var v100UserDsp by mutableStateOf(UserDspUiState())
    var vaproTriVco by mutableStateOf(VaproTriVcoUiState())
    var oscViewMode by mutableIntStateOf(0) // 0=WAVE, 1=3D-WT, 2=SPEC, 3=XY
    var hexNeuralWt by mutableStateOf(FloatArray(32))
    var nnCustomSlot by mutableIntStateOf(0) // 0=NN-TUBE, 1=NN-TAPE, 2=NN-TRANS, 3=NN-FUZZ, 4=NN-HEX
    var focusedModSlot by mutableIntStateOf(-1)
    var onOpenModSlot: ((Int) -> Unit)? = null
    var mixerState by mutableStateOf(TrackMixerUiState())
    var gmBusState by mutableStateOf(GmBusUiState())
    var presetFxMode by mutableIntStateOf(0) // 0=AUTHENTIC, 1=FULL, 2=DRY
    var voxpro2State by mutableStateOf(VoxPro2UiState())
    var hyper8V2State by mutableStateOf(Hyper8V2UiState())
    var faunaV2State by mutableStateOf(FaunaV2UiState())
    var modxCords by mutableStateOf<List<ModxCordUiState>>(emptyList())
    var modxCfg by mutableStateOf(ModxCfgUiState())
    var waveScanH8 by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.WaveScanUiState(targetVtl = false))
    var waveScanVtl by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.WaveScanUiState(targetVtl = true))
    var mosaicEmbedReady by mutableStateOf(false)
    var mosaicEmbedCount by mutableIntStateOf(0)
    var wseqState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.WseqCfgUiState())
    var seedsState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.SeedsCfgUiState())
    var vectorEnvState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.VectorEnvUiState())
    var b3State by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.TonewheelB3UiState())
    var subharmState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.SubharmDivUiState())
    var morphoRdState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.MorphoRdUiState())
    var guitarArticState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.GuitarArticUiState())
    var corePagesState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.CorePagesUiState())
    var convlIrState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.ConvlIrUiState())
    var flavourLocksState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.protocol.FlavourLocksUiState())
    var modRings by mutableStateOf(FloatArray(16))
    var fxMasterTelem by mutableStateOf(FxMasterTelemUi())
    var quickJumpPages by mutableStateOf<List<com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary>>(emptyList())
    var perfQuad by mutableStateOf(PerfQuadUiState())
    var modxSyncSeq by mutableIntStateOf(0)
    var ffb914State by mutableStateOf(Ffb914UiState())
    var smartMutate by mutableStateOf(SmartMutateUiState())
    var mutateConfigOpen by mutableStateOf(false)
    var linearMidi by mutableStateOf(LinearMidiUiState())
    var arpStepLastCap by mutableIntStateOf(0)
    var availableUpdate by mutableStateOf<com.quixotic7.remotefm1.firmware.UpdateNotice?>(null)
    var updateDialogOpen by mutableStateOf(false)
    var arpStepUndoValid by mutableStateOf(false)
    var arpStepMaxLen by mutableIntStateOf(1024)
    var arpStepCurrentLen by mutableIntStateOf(16)
    var arpMode by mutableIntStateOf(0)
    var vitalisEditSlot by mutableIntStateOf(0)
    var vitalisEditFrame by mutableIntStateOf(0)
    var vitalisAudioMode by mutableIntStateOf(0)
    val vitalisWaveNodes = mutableStateListOf<Float>().apply {
        val init = VitalisWavetableMath.presetWaveNodes(VitalisWavePreset.SINE)
        for (v in init) add(v)
    }
    val vitalisHarmonics = mutableStateListOf<Int>().apply {
        val init = VitalisWavetableMath.presetHarmonics(VitalisWavePreset.SAW)
        for (v in init) add(v)
    }
    val modSlots = mutableStateListOf<ModMatrixSlot>().apply {
        repeat(WorkstationSysEx.SMAT_SLOT_COUNT) { add(ModMatrixSlot(slotIndex = it)) }
    }
    val smatSlots: List<ModMatrixSlot> get() = modSlots

    /**
     * Returns up to 2 `(slotIndex, badge)` pairs for `PARAM 8` knob [knobIndex] (`0..7` for `KN1..K8`)
     * matching active `SMAT 40` assignments mapped to the knob's live parameter or canonical `P_CUT..P_E7` slot.
     */
    fun modBadgesForKnob(knobIndex: Int): List<Pair<Int, String>> {
        if (knobIndex !in 0 until WorkstationSysEx.SLOT_COUNT) return emptyList()
        val liveLabel = slotTelem.getOrNull(knobIndex)?.label
        val targetDests = smatDestIdsForKnob(knobIndex, liveLabel)
        if (targetDests.isEmpty()) return emptyList()
        val out = ArrayList<Pair<Int, String>>(2)
        for (slot in modSlots) {
            if (!slot.isActive) continue
            if (slot.dst in targetDests) {
                out.add(slot.slotIndex to smatSourceBadge(slot.src))
                if (out.size >= 2) break
            }
        }
        return out
    }

    /** Focuses [slotIdx] and opens `ModMatrixOverlay`, syncing live slots when [feed] is supplied. */
    fun openModSlot(slotIdx: Int, feed: PanelFeed? = null) {
        val clamped = slotIdx.coerceIn(0, WorkstationSysEx.SMAT_SLOT_COUNT - 1)
        focusedModSlot = clamped
        val trk = activePart.coerceIn(0, 7)
        feed?.sysexToFirmware(WorkstationSysEx.smatReadRange(trk = trk, start = 0, count = 20))
        feed?.sysexToFirmware(WorkstationSysEx.smatReadRange(trk = trk, start = 20, count = 20))
        modGridOpen = true
        onOpenModSlot?.invoke(clamped)
    }
    var fullOffset by mutableFloatStateOf(-1f)     // the Full keybed's scroll (-1: its default)
    var deckOffset by mutableFloatStateOf(-1f)
    var stepNumbers by mutableStateOf(false)        // step numbers 1-16 on the naturals (Settings)
    var externalMidiKeyboardConnected by mutableStateOf(false)
    var hideKeysAndWheels by mutableStateOf(false)
    val effectiveHideKeysAndWheels: Boolean
        get() = externalMidiKeyboardConnected && hideKeysAndWheels
    var sheetOpen by mutableStateOf(false)
    var editorOpen by mutableStateOf(false)
    var expandedDisplay by mutableStateOf(true)     // Workstation Desktop keeps widescreen / 4:3 active; never resized on double-tap
    var firmwareName by mutableStateOf<String?>(null)   // the running firmware: the status row's word

    val word: String get() = word(firmwareName)

    /** Double-tap on the display is intentionally a no-op in Workstation Desktop mode (never resizes on double-tap). */
    @Suppress("UNUSED_PARAMETER")
    fun toggleExpandedDisplay(feed: PanelFeed) {
        // Scale is controlled solely via Settings ("rfm1.displayScale").
    }

    fun setMacroValue(index: Int, value: Int) {
        if (index in 0 until macroValues.size) {
            val clamped = value.coerceIn(0, 127)
            macroValues[index] = clamped
            macroLatched[index] = clamped >= 127
        }
    }

    fun setMacroLatched(index: Int, latched: Boolean) {
        if (index in 0 until macroLatched.size) {
            macroLatched[index] = latched
        }
    }

    fun stepRow2Turn(slot: Int, delta: Int) {
        if (slot in 0 until row2Turns.size) {
            row2Turns[slot] = row2Turns[slot] + delta
        }
    }

    /** Atomically updates both [selectedPart] and [activePart] immediately upon user part tap. */
    fun optimisticPartSelect(part: Int) {
        val clamped = part.coerceIn(0, (trackCount - 1).coerceIn(0, 7))
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            activePart = clamped
            selectedPart = clamped
        }
    }

    /**
     * Selects [part] optimistically, auto-enables it when currently disabled (e.g. `T5..T8` after boot),
     * and emits the corresponding `setTrackEnabled(ON)` + `partSelect` SysEx frames to firmware.
     */
    fun selectPartAndAutoEnable(part: Int, feed: PanelFeed) {
        selectPartAndAutoEnable(
            part = part,
            sysexSender = { feed.sysexToFirmware(it) },
            requestTelem = { feed.requestTelemRefresh(immediate = true) },
        )
    }

    /** Pure-Kotlin testable core for [selectPartAndAutoEnable]. */
    fun selectPartAndAutoEnable(
        part: Int,
        sysexSender: (ByteArray) -> Boolean,
        requestTelem: () -> Unit = {},
    ) {
        val clamped = part.coerceIn(0, (trackCount - 1).coerceIn(0, 7))
        val wasDisabled = isTrackDisabled(clamped)
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            activePart = clamped
            selectedPart = clamped
            if (wasDisabled) {
                partsOffMask = partsOffMask and (1 shl clamped).inv()
            }
        }
        if (wasDisabled) {
            sysexSender(WorkstationSysEx.setTrackEnabled(clamped, WorkstationSysEx.TRACK_MODE_ON))
        }
        sysexSender(WorkstationSysEx.partSelect(clamped))
        requestTelem()
    }

    /** Applies a decoded `ED_CRV` 112/113/114/115 reply from the running firmware. */
    fun applyWorkstationReply(reply: WorkstationSysExReply) {
        when (reply) {
            is WorkstationSysExReply.Telemetry -> {
                activePart = reply.trk.coerceIn(0, 7)
                liveEngineId = reply.engineId
                arpLatchActive = reply.arpLatch
                compareHasA = reply.compareHasA
                compareShowingA = reply.compareShowingA
                telemArmed = true
                for (i in 0 until WorkstationSysEx.SLOT_COUNT) {
                    slotTelem[i] = reply.slots.getOrElse(i) { SlotTelem() }
                }
            }
            is WorkstationSysExReply.Compare -> {
                activePart = reply.trk.coerceIn(0, 7)
                compareHasA = reply.hasA
                compareShowingA = reply.showingA
            }
            is WorkstationSysExReply.XyzEngineSchema -> {
                xyzSchema = reply
            }
            is WorkstationSysExReply.Control -> {
                if (reply.ok) {
                    activePart = reply.trk.coerceIn(0, 7)
                    liveEngineId = reply.engineId
                    arpLatchActive = reply.arpLatch
                }
            }
            is WorkstationSysExReply.ModMatrixRange -> {
                activePart = reply.trk.coerceIn(0, 7)
                for (slot in reply.slots) {
                    if (slot.slotIndex in 0 until modSlots.size) {
                        modSlots[slot.slotIndex] = slot
                    }
                }
            }
            is WorkstationSysExReply.ModMatrixSlotUpdated -> {
                if (reply.ok && reply.slot.slotIndex in 0 until modSlots.size) {
                    activePart = reply.trk.coerceIn(0, 7)
                    modSlots[reply.slot.slotIndex] = reply.slot
                }
            }
            is WorkstationSysExReply.ModMatrixCleared -> {
                if (reply.ok) {
                    activePart = reply.trk.coerceIn(0, 7)
                    for (i in 0 until modSlots.size) {
                        modSlots[i] = ModMatrixSlot(slotIndex = i)
                    }
                }
            }
            is WorkstationSysExReply.ResetAck -> {
                if (reply.ok) {
                    activePart = reply.trk.coerceIn(0, 7)
                }
            }
            is WorkstationSysExReply.FxPadAck -> {
                if (reply.ok && reply.pad in 0..15) {
                    val bit = 1 shl reply.pad
                    dawFxLatchedMask = when (reply.action) {
                        0 -> dawFxLatchedMask or bit
                        1 -> dawFxLatchedMask and bit.inv()
                        2 -> dawFxLatchedMask xor bit
                        else -> dawFxLatchedMask
                    }
                }
            }
            is WorkstationSysExReply.DawCtrlState -> {
                dawMasterVol7 = reply.masterVol7.coerceIn(0, 127)
                if (reply.bpm > 0) dawBpm = reply.bpm
                dawPlaying = reply.playing
                dawRecording = reply.recording
                dawClickOn = reply.clickOn
                dawSongLoop = reply.songLoop
                if (reply.hasExtendedTrackInfo) {
                    trackCount = reply.trackCount.coerceIn(1, 8)
                    trackConfigSynced = true
                } else if (!trackConfigSynced) {
                    trackCount = 4
                }
                dawPartsOffMask = reply.partsOffMask and 0xFF
                activePart = reply.activeTrack.coerceIn(0, (trackCount - 1).coerceIn(0, 7))
                dawSkiffStepMask16 = reply.skiffStepMask16 and 0xFFFF
                dawPlayStep16 = if (reply.playStep16 in 0..15) reply.playStep16 else 127
            }
            is WorkstationSysExReply.TrackConfigState -> {
                if (reply.ok) {
                    trackCount = reply.trackCount.coerceIn(1, 8)
                    trackConfigSynced = true
                    dawPartsOffMask = reply.partsOffMask and 0xFF
                    activePart = activePart.coerceIn(0, (trackCount - 1).coerceIn(0, 7))
                }
            }
            is WorkstationSysExReply.V090State -> {
                activePart = reply.state.trk.coerceIn(0, 7)
                liveEngineId = reply.state.engineId
                v090State = reply.state.copy(
                    quickRecallMask = v090State.quickRecallMask,
                    vitalisOscModAmt = v090State.vitalisOscModAmt,
                    synced = true,
                )
            }
            is WorkstationSysExReply.V090ManualAck -> {
                if (reply.ok) {
                    activePart = reply.trk.coerceIn(0, 7)
                }
            }
            is WorkstationSysExReply.V090QuickRecallAck -> {
                v090State = v090State.copy(quickRecallMask = reply.validMask)
            }
            is WorkstationSysExReply.V090ConfigAck -> {
                if (reply.ok) {
                    v090State = v090State.applyConfig(reply.key, reply.value)
                }
            }
            is WorkstationSysExReply.V090VitalisAck -> Unit
            is WorkstationSysExReply.VitalisDualState -> {
                v100VitalisDual = VitalisDualUiState(
                    warpBMode = reply.warpBMode,
                    warpBAmt = reply.warpBAmt,
                    smoothCubic = reply.smoothCubic,
                    chainOrder = reply.chainOrder,
                )
            }
            is WorkstationSysExReply.LfoChaosState -> {
                val li = reply.lfoIdx.coerceIn(0, 1)
                val cur = v100LfoPaths[li]
                v100LfoPaths[li] = when (reply.act) {
                    1 -> {
                        val nx = cur.nodesX.toMutableList().apply { set(reply.idx, reply.x) }
                        val ny = cur.nodesY.toMutableList().apply { set(reply.idx, reply.y) }
                        cur.copy(nodesX = nx, nodesY = ny)
                    }
                    2 -> cur.copy(
                        preset = reply.idx,
                        nodesX = LfoChaosUiState.defaultChaosNodesX(reply.idx),
                        nodesY = LfoChaosUiState.defaultChaosNodesY(reply.idx),
                    )
                    3 -> cur.copy(rate = reply.x)
                    else -> cur
                }
            }
            is WorkstationSysExReply.DrawFltState -> {
                v100DrawFlt = when (reply.act) {
                    1 -> {
                        val b = v100DrawFlt.bandsP50.toMutableList().apply {
                            set(reply.bandOrOn.coerceIn(0, 15), reply.gainP50)
                        }
                        v100DrawFlt.copy(bandsP50 = b, q = reply.q)
                    }
                    2 -> v100DrawFlt.copy(
                        enabled = reply.bandOrOn != 0,
                        q = reply.q,
                        bandsP50 = if (reply.all16.size == 16) reply.all16 else v100DrawFlt.bandsP50,
                    )
                    3 -> v100DrawFlt.copy(enabled = reply.bandOrOn != 0, q = reply.q)
                    else -> v100DrawFlt
                }
            }
            is WorkstationSysExReply.MbNeuralState -> {
                v100MbNeural = MbNeuralUiState(
                    spltMode = reply.spltMode,
                    spltFreq = reply.spltFreq,
                    loByp = reply.loByp,
                    convlIr = reply.convlIr,
                    convlDamp = reply.convlDamp,
                    nnModel = reply.nnModel,
                    nnDrive = reply.nnDrive,
                    nnBias = reply.nnBias,
                )
            }
            is WorkstationSysExReply.SceneMatrixState -> {
                val baseClips = if (v100SceneMatrix.activeClips.size >= 8) {
                    v100SceneMatrix.activeClips
                } else {
                    List(8) { idx -> v100SceneMatrix.activeClips.getOrElse(idx) { -1 } }
                }
                val baseSlots = if (v100SceneMatrix.patternSlots.size >= 32) {
                    v100SceneMatrix.patternSlots
                } else {
                    List(32) { idx -> v100SceneMatrix.patternSlots.getOrElse(idx) { idx } }
                }
                v100SceneMatrix = when (reply.act) {
                    0 -> {
                        val n = reply.trackCount.coerceIn(0, 8)
                        val nextClips = List(8) { t ->
                            if (t < n) reply.playingCols.getOrElse(t) { -1 } else baseClips[t]
                        }
                        val nextSlots = List(32) { idx ->
                            val t = idx / 4
                            if (t < n) reply.patternSlots.getOrElse(idx) { baseSlots[idx] } else baseSlots[idx]
                        }
                        v100SceneMatrix.copy(
                            activeScene = reply.trkOrScene,
                            quant = reply.colOrVal.coerceIn(0, 3),
                            activeClips = nextClips,
                            patternSlots = nextSlots,
                        )
                    }
                    1 -> {
                        val sc = reply.trkOrScene.coerceIn(0, 3)
                        v100SceneMatrix.copy(activeScene = sc, activeClips = List(8) { sc })
                    }
                    2 -> {
                        val trk = reply.trkOrScene.coerceIn(0, 7)
                        val col = reply.colOrVal.coerceIn(0, 3)
                        val next = baseClips.toMutableList().apply { set(trk, col) }
                        v100SceneMatrix.copy(activeClips = next, activeScene = -1)
                    }
                    3 -> v100SceneMatrix.copy(quant = reply.colOrVal.coerceIn(0, 3))
                    4 -> {
                        val trk = reply.trkOrScene.coerceIn(0, 7)
                        val next = baseClips.toMutableList().apply { set(trk, -1) }
                        v100SceneMatrix.copy(activeClips = next)
                    }
                    5 -> {
                        val trk = reply.trkOrScene.coerceIn(0, 7)
                        val col = reply.colOrVal.coerceIn(0, 3)
                        val next = baseSlots.toMutableList().apply { set(trk * 4 + col, reply.patSlot) }
                        v100SceneMatrix.copy(patternSlots = next)
                    }
                    else -> v100SceneMatrix
                }
            }
            is WorkstationSysExReply.UserDspState -> {
                v100UserDsp = when (reply.act) {
                    1 -> {
                        val np = v100UserDsp.params.toMutableList().apply { set(reply.paramIdx.coerceIn(0, 7), reply.value.coerceIn(0, 127)) }
                        v100UserDsp.copy(params = np, mode = reply.mode)
                    }
                    2 -> v100UserDsp.copy(bypass = reply.value != 0, mode = reply.mode)
                    3 -> v100UserDsp.copy(hash7 = reply.value and 0x7F, mode = reply.mode)
                    else -> v100UserDsp
                }
            }
            is WorkstationSysExReply.VaproTriVcoState -> {
                vaproTriVco = reply.state
            }
            is WorkstationSysExReply.MidiFileImportAck,
            is WorkstationSysExReply.MidiFileExportMeta,
            is WorkstationSysExReply.MidiFileChunk -> Unit
            is WorkstationSysExReply.MidiFileGmConfigAck -> {
                gmBusState = gmBusState.copy(
                    enabled = reply.busEnabled,
                    masterVol = reply.masterVol,
                    activeVoices = reply.activeVoices,
                    muteMask = reply.muteMask,
                    soloMask = reply.soloMask,
                    channelVols = if (reply.channelVols.size == 16) reply.channelVols else gmBusState.channelVols,
                )
            }
            is WorkstationSysExReply.VocoderDeckState -> {
                if (reply.ok) {
                    vocoderDeck = when (reply.act) {
                        WorkstationSysEx.SUBOP_VOCODER_LOAD_FILE -> vocoderDeck.copy(fileLoaded = true, fmt = reply.fmt)
                        WorkstationSysEx.SUBOP_VOCODER_MIC_TOGGLE -> vocoderDeck.copy(micActive = reply.micActive)
                        else -> vocoderDeck.copy(fileLoaded = reply.fileLoaded, fmt = reply.fmt, micActive = reply.micActive)
                    }
                    if (reply.act == WorkstationSysEx.SUBOP_VOCODER_MIC_TOGGLE && reply.fromLcd) {
                        com.quixotic7.remotefm1.AppModel.peek()?.onFirmwareVocoderMicSync(reply.micActive) {
                            pendingMicPermRequest = true
                        }
                    }
                }
            }
            is WorkstationSysExReply.NeuralTimbreState -> {
                if (reply.ok) {
                    v100MbNeural = v100MbNeural.copy(
                        nnModel = reply.nnModel,
                        nnDrive = reply.nnDrive,
                        nnBias = reply.nnBias,
                    )
                    neuralLatentSyncSeq++
                }
            }
            is WorkstationSysExReply.PresetFxState -> {
                if (reply.ok) {
                    presetFxMode = reply.mode.coerceIn(0, 2)
                }
            }
            is WorkstationSysExReply.ModxCordsState -> {
                modxCords = reply.cords
                modxSyncSeq++
            }
            is WorkstationSysExReply.ModxCfgState -> {
                modxCfg = reply.cfg
                modxSyncSeq++
            }
            is WorkstationSysExReply.Ffb914State -> {
                ffb914State = Ffb914UiState(
                    trk = reply.trk,
                    custom = reply.custom,
                    bands = reply.bands,
                    synced = true,
                )
            }
            is WorkstationSysExReply.ModxMutateAck -> {
                modxSyncSeq++
            }
            is WorkstationSysExReply.WaveScanState -> {
                if (reply.state.targetVtl) waveScanVtl = reply.state else waveScanH8 = reply.state
            }
            is WorkstationSysExReply.MosaicEmbedStatus -> {
                mosaicEmbedReady = reply.ready
                mosaicEmbedCount = reply.count
            }
            is WorkstationSysExReply.WseqCfgState -> {
                wseqState = wseqState.copy(trk = reply.trk, usrIdx = reply.usrIdx, syncDiv = reply.syncDiv, seqLen = reply.seqLen, synced = true)
            }
            is WorkstationSysExReply.WseqStepState -> {
                wseqState = wseqState.copy(trk = reply.trk, usrIdx = reply.usrIdx, stepIdx = reply.step, wave = reply.wave, semi = reply.semi, lvl = reply.lvl, xfShape = reply.xf, durQ4 = reply.durQ4, synced = true)
            }
            is WorkstationSysExReply.SeedsCfgState -> {
                seedsState = seedsState.copy(trk = reply.trk, customWpEn = reply.customWpEn, autoTraj = reply.autoTraj, loopMode = reply.loopMode, envMode = reply.envMode, decay = reply.decay, spread = reply.spread, wpMs = reply.ms4, synced = true)
            }
            is WorkstationSysExReply.SeedsWpState -> {
                seedsState = seedsState.copy(trk = reply.trk, wpIdx = reply.wpIdx, wpRatios = reply.r4, wpAmps = reply.a4, wpModDepth = reply.modDepth, wpColor = reply.color, synced = true)
            }
            is WorkstationSysExReply.VectorEnvState -> vectorEnvState = reply.state
            is WorkstationSysExReply.TonewheelB3State -> b3State = reply.state
            is WorkstationSysExReply.SubharmDivState -> subharmState = reply.state
            is WorkstationSysExReply.MorphoRdState -> morphoRdState = reply.state
            is WorkstationSysExReply.GuitarArticState -> guitarArticState = reply.state
            is WorkstationSysExReply.CoreEngPagesState -> {
                corePagesState = corePagesState.copy(trk = reply.trk, engId = reply.engId, pages = reply.pages)
            }
            is WorkstationSysExReply.CorePageSlotsState -> {
                corePagesState = corePagesState.copy(activePageIndex = reply.pageIndex, slots = reply.slots)
            }
            is WorkstationSysExReply.ConvlIrStatus -> {
                convlIrState = com.quixotic7.remotefm1.ui.faceplate.protocol.ConvlIrUiState(reply.trk, reply.selectedIr, reply.loadedMask)
            }
            is WorkstationSysExReply.FlavourStatus -> {
                flavourLocksState = flavourLocksState.copy(trk = reply.trk, flavour = reply.flavour, sssEnabled = reply.sssEnabled, lockMask = reply.lockMask)
            }
            is WorkstationSysExReply.NoteLockStatus -> {
                val updated = flavourLocksState.locks.toMutableList().also { it[reply.pc12] = reply.entry }
                val m = if (reply.entry.enabled) (flavourLocksState.lockMask or (1 shl reply.pc12)) else (flavourLocksState.lockMask and (1 shl reply.pc12).inv())
                flavourLocksState = flavourLocksState.copy(trk = reply.trk, lockMask = m, locks = updated)
            }
            is WorkstationSysExReply.ModRingsStatus -> {
                modRings = reply.deltas
            }
            is WorkstationSysExReply.FxMasterTelem -> {
                fxMasterTelem = reply.telem
            }
            is WorkstationSysExReply.QuickJumpPages -> {
                quickJumpPages = reply.pages
            }
            is WorkstationSysExReply.QuickJumpAck -> Unit
            is WorkstationSysExReply.PerfQuad -> {
                perfQuad = reply.state
                if (reply.state.bpm in 40..240) dawBpm = reply.state.bpm
            }
            is WorkstationSysExReply.VoxPro2State -> {
                if (reply.ok) {
                    voxpro2State = reply.state
                }
            }
            is WorkstationSysExReply.FaunaV2State -> {
                if (reply.ok && reply.sub == 0) {
                    faunaV2State = reply.state
                }
            }
            is WorkstationSysExReply.Hyper8V2State -> {
                when (reply.sub) {
                    0 -> reply.summary?.let { sum ->
                        hyper8V2State = hyper8V2State.copy(
                            trk = sum.trk,
                            fltMode = sum.fltMode,
                            fltCut = sum.fltCut,
                            fltRes = sum.fltRes,
                            fltEnv = sum.fltEnv,
                            flt2Mode = sum.flt2Mode,
                            flt2Cut = sum.flt2Cut,
                            flt2Res = sum.flt2Res,
                            flt2Drive = sum.flt2Drive,
                            flt2Env = sum.flt2Env,
                            fltRoute = sum.fltRoute,
                            fltMix = sum.fltMix,
                            synced = true,
                        )
                    }
                    1 -> hyper8V2State = hyper8V2State.copy(
                        trk = reply.trk,
                        fltMode = reply.arg0.coerceIn(0, 11),
                        flt2Mode = reply.arg1.coerceIn(0, 4),
                        fltRoute = reply.arg2.coerceIn(0, 3),
                        fltMix = reply.arg3.coerceIn(0, 127),
                        synced = true,
                    )
                    2 -> {
                        val idx = reply.arg0.coerceIn(0, 4)
                        val updated = hyper8V2State.grpEnvs.toMutableList()
                        updated[idx] = updated[idx].copy(
                            dst = reply.arg1.coerceIn(0, 6),
                            amt = reply.arg2.coerceIn(-64, 63),
                        )
                        hyper8V2State = hyper8V2State.copy(trk = reply.trk, grpEnvs = updated, synced = true)
                    }
                    4 -> {
                        val oi = reply.arg0.coerceIn(0, 7)
                        val updated = hyper8V2State.ops.toMutableList()
                        updated[oi] = updated[oi].copy(
                            wave = reply.arg1.coerceIn(0, 95),
                            fbAmt = reply.arg2.coerceIn(0, 127),
                            pan = reply.arg3.coerceIn(0, 127),
                        )
                        hyper8V2State = hyper8V2State.copy(trk = reply.trk, ops = updated, synced = true)
                    }
                }
            }
            is WorkstationSysExReply.SmartMutateState -> {
                smartMutate = reply.state
            }
            is WorkstationSysExReply.LinearMidiStatus -> {
                linearMidi = linearMidi.copy(
                    loaded = reply.loaded,
                    state = reply.state,
                    format = reply.format,
                    numSources = reply.numSources,
                    loopEnabled = reply.loopEnabled,
                    tsNum = reply.tsNum,
                    tsDen = reply.tsDen,
                    ppqn = reply.ppqn,
                    curBar = reply.curBar,
                    totalBars = reply.totalBars,
                    curBeat = reply.curBeat,
                    bpmX10 = reply.bpmX10,
                    loopStartBar = reply.loopStartBar,
                    loopEndBar = reply.loopEndBar,
                    curTick = reply.curTick,
                    totalTicks = reply.totalTicks,
                )
            }
            is WorkstationSysExReply.LinearMidiTransportAck -> {
                if (reply.ok) linearMidi = linearMidi.copy(state = reply.state)
            }
            is WorkstationSysExReply.LinearMidiSeekAck -> {
                if (reply.ok) linearMidi = linearMidi.copy(curBar = reply.curBar)
            }
            is WorkstationSysExReply.LinearMidiLoopAck -> {
                if (reply.ok) {
                    linearMidi = linearMidi.copy(
                        loopEnabled = reply.loopEnabled,
                        loopStartBar = reply.loopStartBar,
                        loopEndBar = reply.loopEndBar,
                    )
                }
            }
            is WorkstationSysExReply.LinearMidiRouteAck -> Unit
            is WorkstationSysExReply.LinearMidiTrackInfo -> {
                if (reply.ok) {
                    val list = linearMidi.sources.toMutableList()
                    val idx = list.indexOfFirst { it.srcIdx == reply.source.srcIdx }
                    if (idx >= 0) {
                        list[idx] = reply.source
                    } else {
                        list.add(reply.source)
                        list.sortBy { it.srcIdx }
                    }
                    linearMidi = linearMidi.copy(sources = list)
                }
            }
            is WorkstationSysExReply.LinearMidiUploadAck -> {
                if (reply.ok && reply.act == 2) {
                    linearMidi = linearMidi.copy(
                        loaded = true,
                        numSources = reply.numSources,
                        totalBars = reply.totalBars,
                        curBar = 0,
                        curBeat = 0,
                        loopStartBar = 0,
                        loopEndBar = reply.totalBars.coerceAtLeast(1),
                    )
                }
            }
            is WorkstationSysExReply.LinearMidiExtractAck -> {
                if (reply.ok) {
                    arpStepLastCap = reply.outNotes
                    arpStepCurrentLen = reply.outSlen
                }
            }
            is WorkstationSysExReply.LinearMidiUnloadAck -> {
                if (reply.ok) {
                    linearMidi = LinearMidiUiState()
                }
            }
            is WorkstationSysExReply.LinearMidiBatchMixAck -> {
                if (reply.ok) {
                    val updated = (0 until maxOf(linearMidi.numSources, linearMidi.sources.size).coerceIn(0, 16)).map { i ->
                        val base = linearMidi.sources.firstOrNull { it.srcIdx == i } ?: LinearMidiSourceUiState(srcIdx = i)
                        base.copy(
                            mute = ((reply.muteMask ushr i) and 1) != 0,
                            solo = ((reply.soloMask ushr i) and 1) != 0,
                        )
                    }
                    linearMidi = linearMidi.copy(sources = updated)
                }
            }
            is WorkstationSysExReply.ArpProState -> {
                arpStepLastCap = reply.lastCap
                arpStepUndoValid = reply.undoValid
                arpStepCurrentLen = reply.stepLen
            }
            is WorkstationSysExReply.TransportPausedAck -> {
                dawPlaying = reply.playing
                transportPaused = reply.paused
            }
            is WorkstationSysExReply.SeqStateSyncReply -> {
                dawPlaying = reply.playing
                transportPaused = reply.paused
                seqRecMask8 = reply.recMask8
                seqBank = reply.bank
                seqSlen = reply.slen.coerceIn(1, 1024)
                seqIdx = reply.sidx.coerceIn(0, 1023)
                dawBpm = reply.bpm.coerceIn(30, 300)
                seqArbMask = reply.arbMask
                npuGrooveActive = reply.npuGrooveActive
                grooveFeelIdx = reply.grooveFeelIdx
                grooveIntensity = reply.grooveIntensity
            }
            is WorkstationSysExReply.SeqStep10PageSummary -> {
                if (reply.trk == activePart.coerceIn(0, 7)) {
                    seqBank = reply.bank
                    seqPageActiveMask = reply.activeMask
                    seqPageAccentMask = reply.accentMask
                    seqIdx = reply.seqIdx
                    seqSlen = reply.slen.coerceIn(1, 1024)
                }
            }
            is WorkstationSysExReply.GrooveFeelReply -> {
                grooveFeelIdx = reply.feelIdx
                grooveIntensity = reply.intensity
                npuGrooveActive = reply.npuActive
            }
            is WorkstationSysExReply.ChordCondReply -> {
                chordCondOn = reply.enabled
                chordCondFollowMask = reply.followMask
                chordCondPreset = reply.presetIdx
            }
            is WorkstationSysExReply.CanonPolyMpeReply -> {
                if (reply.trk == activePart.coerceIn(0, 7)) {
                    canonOn = reply.canonOn
                    polyNum = reply.polyNum.coerceIn(1, 16)
                    polyDen = reply.polyDen.coerceIn(1, 16)
                }
            }
        }
    }

    /** Applies a decoded `ED_CRV op 83` / `op 84` Surge XT & preset-library reply. */
    fun applyPresetSysExReply(reply: PresetSysExReply) {
        when (reply) {
            is PresetSysExReply.Op84Summary -> {
                val curA = surge2State.sceneA
                val curB = surge2State.sceneB
                val nextAOscs = List(3) { idx ->
                    val old = curA.oscs.getOrElse(idx) { Surge2OscUiState() }
                    old.copy(type = reply.sceneAOscTypes.getOrElse(idx) { old.type }.coerceIn(0, 11))
                }
                val nextBOscs = List(3) { idx ->
                    val old = curB.oscs.getOrElse(idx) { Surge2OscUiState() }
                    old.copy(type = reply.sceneBOscTypes.getOrElse(idx) { old.type }.coerceIn(0, 11))
                }
                surge2State = surge2State.copy(
                    trk = reply.track.coerceIn(0, 7),
                    sx2Active = reply.sx2Active,
                    sceneMode = reply.sceneMode.coerceIn(0, 3),
                    splitKey = reply.splitKey.coerceIn(0, 127),
                    sceneMix = reply.sceneMix.coerceIn(0, 127),
                    sceneA = curA.copy(
                        oscs = nextAOscs,
                        flt1Type = reply.sceneAFlt1Type.coerceIn(0, 10),
                        flt1Cutoff = reply.sceneAFlt1Cutoff.coerceIn(0, 127),
                        flt1Res = reply.sceneAFlt1Res.coerceIn(0, 127),
                        wtSlot0 = reply.wtSlotA0,
                    ),
                    sceneB = curB.copy(
                        oscs = nextBOscs,
                        wtSlot0 = reply.wtSlotB0,
                    ),
                    synced = true,
                )
            }
            is PresetSysExReply.Op84SetFieldAck -> {
                if (!reply.ok) return
                var next = surge2State.copy(
                    trk = reply.track.coerceIn(0, 7),
                    sx2Active = reply.sx2Active,
                    synced = true,
                )
                val fid = reply.fieldId
                val v = reply.rawValue
                when (fid) {
                    0 -> next = next.copy(sceneMode = v.coerceIn(0, 3))
                    1 -> next = next.copy(splitKey = v.coerceIn(0, 127))
                    2 -> next = next.copy(sceneMix = v.coerceIn(0, 127))
                    3 -> next = next.copy(sx2Active = v != 0)
                    in 16..55 -> {
                        val s = (fid - 16) / 20
                        val f = (fid - 16) % 20
                        val curSc = next.scene(s)
                        val updatedSc = when (f) {
                            1 -> curSc.copy(flt1Type = v.coerceIn(0, 10))
                            2 -> curSc.copy(flt1Cutoff = v.coerceIn(0, 127))
                            3 -> curSc.copy(flt1Res = v.coerceIn(0, 127))
                            10 -> curSc.copy(wsType = v.coerceIn(0, 5))
                            11 -> curSc.copy(wsDrive = v.coerceIn(0, 127))
                            else -> curSc
                        }
                        next = next.withScene(s, updatedSc)
                    }
                    in 56..127 -> {
                        val so = (fid - 56) / 12
                        val p = (fid - 56) % 12
                        val s = so / 3
                        val o = so % 3
                        val curSc = next.scene(s)
                        val curOsc = curSc.oscs.getOrElse(o) { Surge2OscUiState() }
                        val updatedOsc = when (p) {
                            0 -> curOsc.copy(type = v.coerceIn(0, 11))
                            1 -> curOsc.copy(active = v != 0)
                            2 -> curOsc.copy(level = v.coerceIn(0, 127))
                            3 -> curOsc.copy(pitch = (v - 48).coerceIn(-48, 48))
                            else -> curOsc
                        }
                        val nextOscs = curSc.oscs.toMutableList().apply { set(o, updatedOsc) }
                        next = next.withScene(s, curSc.copy(oscs = nextOscs))
                    }
                }
                surge2State = next
            }
            is PresetSysExReply.Op83LibSummary -> {
                verifyEngineRosterCount(reply.engineCount)
            }
            is PresetSysExReply.Op83LibLoadAck -> {
                if (reply.ok) {
                    activePart = reply.track.coerceIn(0, 7)
                    liveEngineId = reply.engineId
                }
            }
            is PresetSysExReply.Op83BindWtAck -> {
                if (reply.ok) {
                    val curSc = surge2State.scene(reply.scene)
                    if (reply.osc == 0) {
                        surge2State = surge2State.withScene(reply.scene, curSc.copy(wtSlot0 = reply.cacheSlot))
                    }
                }
            }
            else -> Unit
        }
    }

    /** Clears live firmware telemetry when a core unloads or switches. */
    fun clearWorkstationTelemetry() {
        for (i in 0 until slotTelem.size) {
            slotTelem[i] = SlotTelem()
        }
        for (i in 0 until modSlots.size) {
            modSlots[i] = ModMatrixSlot(slotIndex = i)
        }
        v090State = V090WorkstationState()
        vaproTriVco = VaproTriVcoUiState()
        surge2State = Surge2InspectUiState()
        presetFxMode = 0
        voxpro2State = VoxPro2UiState()
        hyper8V2State = Hyper8V2UiState()
        faunaV2State = FaunaV2UiState()
        modxCords = emptyList()
        modxCfg = ModxCfgUiState()
        modxSyncSeq = 0
        ffb914State = Ffb914UiState()
        smartMutate = SmartMutateUiState()
        mutateConfigOpen = false
        linearMidi = LinearMidiUiState()
        arpStepLastCap = 0
        arpStepUndoValid = false
        arpStepCurrentLen = 16
        compareHasA = false
        compareShowingA = false
        telemArmed = false
        dawMasterVol7 = 127
        dawBpm = 120
        perfQuad = PerfQuadUiState()
        dawPlaying = false
        dawRecording = false
        dawClickOn = false
        dawSongLoop = false
        trackCount = 8
        trackConfigSynced = false
        dawPartsOffMask = 0xF0
        dawSkiffStepMask16 = 0
        dawPlayStep16 = 127
        dawFxLatchedMask = 0
        firmwareEngineCount = null
        engineRosterMismatch = false
        dynamicEngines.clear()
        clearExternalMidiNotes()
        externalPitchNorm = 0.5f
        externalModNorm = 0f
        lastExtCcValues.clear()
    }

    /** Updates smooth wheel/ribbon visual state from an external 14-bit Pitch Bend message (`0..16383`). */
    fun onExternalPitchBend(v14: Int) {
        val clamped = v14.coerceIn(0, 0x3FFF)
        val norm = if (clamped <= 0x2000) {
            clamped.toFloat() / (0x2000 * 2f)
        } else {
            0.5f + (clamped - 0x2000).toFloat() / ((0x3FFF - 0x2000) * 2f)
        }
        externalPitchNorm = norm.coerceIn(0f, 1f)
    }

    /** Updates smooth Mod wheel/ribbon visual state from an external 7-bit CC#1 message (`0..127`). */
    fun onExternalModWheel(v7: Int) {
        externalModNorm = (v7.coerceIn(0, 127) / 127f).coerceIn(0f, 1f)
    }

    /** Resets the Mod Wheel (UI + firmware CC#1) strictly on RST, engine change, or preset change. */
    fun resetModWheel(feed: PanelFeed? = null, channel: Int = activePart.coerceIn(0, 7)) {
        externalModNorm = 0f
        feed?.midiToFirmware(PitchModSpec.modWheelBytes(0, channel.coerceIn(0, 15)))
    }

    /** Mirrors an incoming external MIDI note-on/off across the full 0..127 range onto the keybed highlight list. */
    fun onExternalMidiNote(note: Int, on: Boolean) {
        val n = note.coerceIn(0, 127)
        if (on) {
            if (!externalMidiNotes.contains(n)) externalMidiNotes.add(n)
        } else {
            externalMidiNotes.removeAll { it == n }
        }
    }

    /** Clears all externally held MIDI note highlights (e.g. on Panic or MIDI device disconnect). */
    fun clearExternalMidiNotes() {
        if (externalMidiNotes.isNotEmpty()) externalMidiNotes.clear()
    }

    /**
     * Cross-checks firmware `NENGINES` reported by `ED_CRV op 83 sub 0` against [FRANKENLUCCA_ENGINES].
     * Synthesizes placeholder entries when firmware exposes newer IDs so engines are never silently hidden.
     */
    fun verifyEngineRosterCount(nengines: Int) {
        if (nengines <= 0) return
        firmwareEngineCount = nengines
        val knownMaxId = FRANKENLUCCA_ENGINES.maxOfOrNull { it.id } ?: 87
        val expectedNengines = knownMaxId + 1
        engineRosterMismatch = nengines != expectedNengines
        dynamicEngines.clear()
        if (nengines > expectedNengines) {
            for (id in expectedNengines until nengines) {
                dynamicEngines.add(FrankenLuccaEngine(id, "ENG #$id", "Firmware Extra"))
            }
        }
    }

    fun allSelectableEngines(): List<FrankenLuccaEngine> =
        if (dynamicEngines.isEmpty()) FRANKENLUCCA_ENGINES else FRANKENLUCCA_ENGINES + dynamicEngines

    fun stepSelectableEngineId(currentId: Int?, dir: Int): Int {
        val all = allSelectableEngines()
        if (all.isEmpty()) return 0
        val resolved = currentId?.let { resolveFrankenLuccaEngineAlias(it) }
        val idx = if (resolved == null) 0 else all.indexOfFirst { it.id == resolved }.coerceAtLeast(0)
        val step = if (dir < 0) -1 else 1
        return all[(idx + step + all.size) % all.size].id
    }

    /**
     * Executes an extended Workstation [MidiTarget] action (`K5..K8`, `M1..M8`, `T1..T4`, `PANIC`, `PRST`,
     * `ENG-/+`, `RST`, `CMP`, `MOD`, `HOLD`, `TAP`, `MUTATE`, `UNDO`, `SCN`, `LAB`, `BANK`, `PAGE-/+`,
     * `PRST-/+`, `PAD1..PAD16`). Returns `true` when [targetId] matched a Workstation control.
     */
    fun dispatchExtendedMidiTarget(
        targetId: String,
        value: Int,
        down: Boolean,
        feed: PanelFeed,
        isEncoder: Boolean = false,
    ): Boolean {
        val id = WorkstationMidiTargets.normalizeTargetId(targetId)
        if (id.isEmpty()) return false

        // Row 2 knobs K5..K8 (or KN5..KN8)
        val row2Slot = when (id) {
            "K5", "KN5" -> 0
            "K6", "KN6" -> 1
            "K7", "KN7" -> 2
            "K8", "KN8" -> 3
            else -> -1
        }
        if (row2Slot in 0..3) {
            val delta = if (isEncoder) {
                value.coerceIn(-63, 63)
            } else {
                val prev = lastExtCcValues[id]
                lastExtCcValues[id] = value.coerceIn(0, 127)
                if (prev == null) 0 else {
                    val diff = value.coerceIn(0, 127) - prev
                    when {
                        diff > 1 -> (diff / 2).coerceAtLeast(1)
                        diff < -1 -> (diff / 2).coerceAtMost(-1)
                        diff != 0 -> diff
                        else -> 0
                    }
                }
            }
            if (delta != 0) {
                stepRow2Turn(row2Slot, delta)
                feed.sysexToFirmware(WorkstationSysEx.knobRow2(row2Slot, delta))
                feed.requestTelemRefresh()
            }
            return true
        }

        // Macros M1..M8 (CC 56..63)
        val macroIdx = if (id.startsWith("M") && id.length == 2 && id[1] in '1'..'8') {
            id[1] - '1'
        } else {
            -1
        }
        if (macroIdx in 0..7) {
            val spec = WORKSTATION_MACROS[macroIdx]
            val next = if (isEncoder) {
                (macroValues[macroIdx] + value * 2).coerceIn(0, 127)
            } else {
                value.coerceIn(0, 127)
            }
            setMacroValue(macroIdx, next)
            val ch = if (v100UserDsp.loadedName.isNotEmpty() && v100UserDsp.channelMode in 1..16) {
                (v100UserDsp.channelMode - 1).coerceIn(0, 15)
            } else {
                0
            }
            feed.midiToFirmware(byteArrayOf((0xB0 or ch).toByte(), spec.cc.toByte(), next.toByte()))
            return true
        }

        // User DSP parameters UDSP1..UDSP8
        val udspIdx = if (id.startsWith("UDSP") && id.length == 5 && id[4] in '1'..'8') {
            id[4] - '1'
        } else {
            -1
        }
        if (udspIdx in 0..7) {
            val curList = v100UserDsp.params
            val curVal = curList.getOrElse(udspIdx) { 64 }
            val next = if (isEncoder) {
                (curVal + value * 2).coerceIn(0, 127)
            } else {
                value.coerceIn(0, 127)
            }
            val nextParams = curList.toMutableList().apply { set(udspIdx, next) }
            v100UserDsp = v100UserDsp.copy(params = nextParams)
            UserDspNative.setParam(udspIdx, next / 127f)
            feed.userDspSetParam(udspIdx, next / 127f)
            feed.sysexToFirmware(WorkstationSysEx.userDspSetParam(activePart, udspIdx, next, v100UserDsp.mode))
            return true
        }

        // Performance Pads PAD1..PAD16 (GM drum/clip notes 36..51 on selected routing / activePart)
        if (id.startsWith("PAD")) {
            val padNum = id.removePrefix("PAD").toIntOrNull()
            if (padNum != null && padNum in 1..16) {
                val note = 36 + (padNum - 1)
                val ch = if (v100UserDsp.loadedName.isNotEmpty()) {
                    UserDspUiState.resolveEffectiveMidiChannel0(v100UserDsp.channelMode, activePart)
                } else {
                    activePart.coerceIn(0, 7)
                }
                if (down) {
                    val vel = value.coerceIn(1, 127)
                    feed.midiToFirmware(byteArrayOf((0x90 or ch).toByte(), note.toByte(), vel.toByte()))
                } else {
                    feed.midiToFirmware(byteArrayOf((0x80 or ch).toByte(), note.toByte(), 0))
                }
                return true
            }
        }

        // Part buttons T1..T8
        if (id.length == 2 && id[0] == 'T' && id[1] in '1'..'8') {
            if (down) {
                val part = id[1] - '1'
                if (part < trackCount) {
                    optimisticPartSelect(part)
                    feed.sysexToFirmware(WorkstationSysEx.partSelect(part))
                    feed.requestTelemRefresh(immediate = true)
                }
            }
            return true
        }

        // Instant push/toggle actions
        return when (id) {
            "PANIC" -> {
                if (down) {
                    triggerMidiPanic(feed)
                    clearExternalMidiNotes()
                }
                true
            }
            "PRST" -> {
                if (down) {
                    presetBrowserPackExpanded = false
                    presetBrowserOpen = !presetBrowserOpen
                }
                true
            }
            "ENG-" -> {
                if (down) {
                    val next = stepSelectableEngineId(selectedEngineId, -1)
                    selectedEngineId = next
                    resetModWheel(feed)
                    feed.sysexToFirmware(WorkstationSysEx.engineStep(-1))
                    feed.requestTelemRefresh(immediate = true)
                }
                true
            }
            "ENG+" -> {
                if (down) {
                    val next = stepSelectableEngineId(selectedEngineId, 1)
                    selectedEngineId = next
                    resetModWheel(feed)
                    feed.sysexToFirmware(WorkstationSysEx.engineStep(1))
                    feed.requestTelemRefresh(immediate = true)
                }
                true
            }
            "RST" -> {
                if (down) triggerResetPage(feed, ui = this)
                true
            }
            "CMP" -> {
                if (down) triggerCompareTap(feed, this)
                true
            }
            "MOD" -> {
                if (down) modGridOpen = !modGridOpen
                true
            }
            "HOLD" -> {
                if (down) {
                    arpLatchActive = !arpLatchActive
                    feed.sysexToFirmware(WorkstationSysEx.arpLatch(null))
                }
                true
            }
            "TAP" -> {
                if (down) feed.sysexToFirmware(WorkstationSysEx.tapTempo())
                true
            }
            "MUTATE" -> {
                if (down) feed.sysexToFirmware(WorkstationSysEx.mutate())
                true
            }
            "UNDO" -> {
                if (down) feed.sysexToFirmware(WorkstationSysEx.undo())
                true
            }
            "SCN" -> {
                if (down) {
                    soundLabStartTab = 2
                    soundLabOpen = true
                }
                true
            }
            "LAB" -> {
                if (down) {
                    soundLabStartTab = 0
                    soundLabOpen = true
                }
                true
            }
            "BANK" -> {
                if (down) {
                    knobBank = if (knobBank == KnobBank.PANEL) KnobBank.MACROS else KnobBank.PANEL
                }
                true
            }
            "PAGE-" -> {
                if (down) feed.turn(PanelKnob.SELECT, -1)
                true
            }
            "PAGE+" -> {
                if (down) feed.turn(PanelKnob.SELECT, 1)
                true
            }
            "PRST-" -> {
                if (down) {
                    resetModWheel(feed)
                    feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(-1))
                    feed.requestTelemRefresh(immediate = true)
                }
                true
            }
            "PRST+" -> {
                if (down) {
                    resetModWheel(feed)
                    feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(1))
                    feed.requestTelemRefresh(immediate = true)
                }
                true
            }
            else -> false
        }
    }

    /** the next or previous view (a sideways swipe: +1 / -1) */
    fun move(d: Int) {
        val i = page.ordinal + d
        if (i in Page.entries.indices) page = Page.entries[i]
    }

    companion object {
        /** the status row's word: the firmware's name in capitals, FRANKENLUCCA STUDIO without one */
        fun word(firmware: String?): String = firmware?.trim().orEmpty().let { if (it.isEmpty()) "FRANKENLUCCA STUDIO" else it.uppercase() }

        /** Concise 2-char badge for a `SMAT 40` source index (`L1`, `L2`, `E1`, `E2`, `CY`, `AT`, `VL`, `CH`, ...). */
        fun smatSourceBadge(src: Int): String = when (src) {
            1 -> "L1"
            2 -> "E1"
            3 -> "VL"
            4 -> "KY"
            5 -> "RN"
            6 -> "MW"
            7, 16 -> "AT"
            8 -> "EX"
            9 -> "SH"
            10 -> "SL"
            11 -> "L2"
            12 -> "S2"
            13 -> "W2"
            14 -> "CY"
            15 -> "E2"
            17 -> "SD"
            18 -> "DR"
            19 -> "T1"
            20 -> "T2"
            21 -> "T3"
            in 22..29 -> "W${src - 21}"
            30 -> "EC"
            31 -> "EN"
            32 -> "BA"
            33 -> "BB"
            in 34..38 -> "M${src - 33}"
            39 -> "GT"
            40 -> "NT"
            41 -> "CV"
            42 -> "MS"
            in 43..46 -> "X${src - 42}"
            47 -> "PX"
            48 -> "PY"
            49 -> "PZ"
            50 -> "EF"
            51 -> "AL"
            52 -> "VM"
            53 -> "SF"
            in 54..56 -> "M${src - 48}"
            57 -> "K1"
            58 -> "K2"
            59 -> "FL"
            60 -> "PX"
            61 -> "PY"
            62 -> "CH"
            else -> smatSourceLabel(src).take(2).uppercase()
        }

        /** Maps `PARAM 8` knob index (`0..7`) + optional live telemetry label to matching `SMAT_DESTS` IDs. */
        fun smatDestIdsForKnob(knobIndex: Int, slotLabel: String?): Set<Int> {
            val lbl = slotLabel?.trim()?.uppercase().orEmpty()
            val isGeneric = lbl.isEmpty() || lbl in setOf("KN1", "KN2", "KN3", "KN4", "K1", "K2", "K3", "K4", "K5", "K6", "K7", "K8")
            val engineDst = 20 + knobIndex.coerceIn(0, 7) // SM_DST_E1..SM_DST_E8
            if (isGeneric) {
                return when (knobIndex) {
                    0 -> setOf(20, 2)       // E1 / CUT
                    1 -> setOf(21, 3)       // E2 / SHAPE
                    2 -> setOf(22, 1)       // E3 / PITCH
                    3 -> setOf(23, 4, 6)    // E4 / AMP / LEVEL
                    4 -> setOf(24, 28)      // E5 / CUT2
                    5 -> setOf(25, 29)      // E6 / RES2
                    6 -> setOf(26, 30)      // E7 / BLND2
                    7 -> setOf(27, 36)      // E8 / MORPH
                    else -> emptySet()
                }
            }
            return when {
                lbl == "CUT2" || lbl == "FC2" -> setOf(28)
                lbl == "RES2" || lbl == "Q2" -> setOf(29)
                lbl == "BLND2" || lbl == "BLD2" -> setOf(30)
                lbl == "CUT" || lbl == "CUTOFF" || lbl == "FREQ" || lbl == "LPF" || lbl == "HPF" || lbl == "BPF" || lbl == "FILT" ->
                    setOf(2, engineDst)
                lbl == "SHAPE" || lbl == "SHP" || lbl == "WAVE" || lbl == "PWM" || lbl == "TIMB" ->
                    setOf(3, engineDst)
                lbl == "PITCH" || lbl == "TUNE" || lbl == "DETUNE" || lbl == "TRANS" || lbl == "DTN" ->
                    setOf(1, engineDst)
                lbl == "AMP" -> setOf(4)
                lbl == "PAN" -> setOf(5)
                lbl == "LEVEL" || lbl == "LVL" || lbl == "LEV" -> setOf(6, 4)
                lbl == "DIST" || lbl == "DRIVE" || lbl == "DRV" -> setOf(7, engineDst)
                lbl == "CHOR" || lbl == "CHO" -> setOf(8)
                lbl == "DLY" || lbl == "DELAY" -> setOf(9)
                lbl == "REV" || lbl == "REVERB" -> setOf(10)
                lbl == "L1RTE" || lbl == "LRATE" -> setOf(11)
                lbl == "L1VIB" || lbl == "VIB" -> setOf(12)
                lbl == "L1DEP" || lbl == "LDEP" -> setOf(13)
                lbl == "L2RTE" -> setOf(14)
                lbl == "L2DEP" -> setOf(15)
                lbl == "ATK" || lbl == "ATTACK" -> setOf(16)
                lbl == "DEC" || lbl == "DECAY" -> setOf(17)
                lbl == "SUS" || lbl == "SUSTAIN" -> setOf(18)
                lbl == "REL" || lbl == "RELEASE" -> setOf(19)
                lbl == "MORPH" || lbl == "MRPH" -> setOf(36, engineDst)
                lbl == "SUBLV" || lbl == "SUB" -> setOf(31, engineDst)
                lbl == "SUBHM" -> setOf(32, engineDst)
                lbl == "DRIFT" -> setOf(33, engineDst)
                lbl == "FOLD" -> setOf(71, engineDst)
                lbl == "RING" -> setOf(72, engineDst)
                lbl == "SPICE" -> setOf(75)
                lbl == "FMAMT" -> setOf(70, engineDst)
                lbl.startsWith("E") && lbl.length == 2 && lbl[1] in '1'..'8' ->
                    setOf(20 + (lbl[1] - '1'))
                else -> {
                    val exact = SMAT_DESTS.indexOfFirst { it.equals(lbl, ignoreCase = true) }
                    if (exact > 0) setOf(exact, engineDst) else setOf(engineDst)
                }
            }
        }
    }
}

/** knob fine-tuning sensitivity multiplier (Waldorf-inspired Normal / Fine / Super Fine / 1-Step Lock) */
enum class KnobPrecision(val raw: String, val badge: String, val label: String, val scale: Float) {
    NORMAL("1x", "1x", "Normal (1×)", 1.0f),
    FINE("fine", "FINE", "Fine (0.25×)", 0.25f),
    SUPER_FINE("sfine", "SFINE", "Super Fine (0.10×)", 0.10f),
    STEP_ONE("step1", "1-STEP", "1-Step Lock (±1)", 1.0f);

    fun next(): KnobPrecision = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(raw: String?): KnobPrecision = entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

/** Returns true when [knob] should lock strictly to at most ±1 detent per gesture. */
fun isKnobStepLocked(knob: PanelKnob, knobStepLock: Boolean, precision: KnobPrecision): Boolean =
    (knob == PanelKnob.PRESETS || knob == PanelKnob.SELECT) &&
        (knobStepLock || precision == KnobPrecision.STEP_ONE)

/** the status chip: execution backend on tablet/phone or FM-1 hardware link status */
enum class PanelChip(val text: String) {
    NATIVE_MC("NATIVE MC"),
    WASM("WASM"),
    LINKED("FM-1 linked"),
    IN_USE("FM-1 in use"),
    SEARCHING("FM-1 searching");

    fun label(mcCores: Int = 0): String =
        if (this == NATIVE_MC && mcCores >= 2) "NATIVE ${mcCores}C" else text

    companion object {
        fun forLocalCore(kind: String?): PanelChip =
            if (kind.equals("native", ignoreCase = true)) NATIVE_MC else WASM

        fun formatLocalCore(kind: String?, mcCores: Int = 0): String =
            forLocalCore(kind).label(mcCores)
    }
}

/** whether the film is still on (default: off; screen sticker overlay removed); remembered */
class ScreenProtector(private val prefs: SharedPreferences?) {
    var on by mutableStateOf(prefs?.getBoolean(KEY, false) ?: false)
        private set
    /** (screenshots) the film drawn this far folded at first */
    var startFold = 0f

    fun set(v: Boolean) {
        on = v
        prefs?.edit()?.putBoolean(KEY, v)?.apply()
    }

    companion object {
        const val KEY = "rfm1.screenProtector"
    }
}
