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

/** Felucca Unleashed real-time performance macro encoder specification (MIDI CC 56..63). */
@Immutable
data class MacroSpec(val index: Int, val label: String, val cc: Int, val defaultVal: Int = 64)

val WORKSTATION_MACROS: List<MacroSpec> = listOf(
    MacroSpec(0, "TIMB", 56, 64),
    MacroSpec(1, "ENV", 57, 64),
    MacroSpec(2, "FILT", 58, 64),
    MacroSpec(3, "CHAR", 59, 64),
    MacroSpec(4, "MOTN", 60, 64),
    MacroSpec(5, "SPAC", 61, 64),
    MacroSpec(6, "DRIV", 62, 64),
    MacroSpec(7, "PTCH", 63, 64),
)

/** Live firmware telemetry for one Workstation parameter slot (`KN1..K4` = 0..3, `K5..K8` = 4..7). */
@Immutable
data class SlotTelem(val label: String = "", val normVal: Int = -1) {
    val isPopulated: Boolean get() = label.isNotBlank() && normVal in 0..127
}

/** One slot of Felucca Unleashed's 40-slot per-track Super-Matrix (`ul_smat[NTRK][40]`). */
@Immutable
data class ModMatrixSlot(
    val slotIndex: Int,
    val src: Int = 0,
    val dst: Int = 0,
    val amt: Int = 0,
    val curve: Int = 0,
    val pol: Int = 0,
    val bypass: Boolean = false,
) {
    val isConfigured: Boolean get() = src != 0 || dst != 0
    val isActive: Boolean get() = src != 0 && dst != 0 && !bypass
}

/** Super-Matrix curve names aligned 1:1 with `ul_smat_state.h` (`SM_CRV_LIN..SM_CRV_STEP`). */
val SMAT_CURVES: List<String> = listOf("LIN", "EXP", "LOG", "S-CRV", "STEP")

/** Super-Matrix polarity names aligned 1:1 with `ul_smat_state.h` (`SM_POL_BI..SM_POL_GATE`). */
val SMAT_POLS: List<String> = listOf("BI", "UNI", "ABS", "GATE")

/** Super-Matrix modulation sources aligned bit-for-bit with `ul_smat_state.h` (`SM_SRC_OFF..SM_SRC_FLAV`). */
val SMAT_SOURCES: List<String> = listOf(
    "OFF", "LFO1", "ENV1", "VEL", "KEY", "RAND",
    "MODW", "AFTT", "EXPR", "S&H", "SLEW",
    "LFO2", "S&H2", "SLEW2", "CYC", "ENV2",
    "POLY", "SLID",
    "DRFT", "TID1", "TID2", "TID3",
    "SWM1", "SWM2", "SWM3", "SWM4", "SWM5", "SWM6", "SWM7", "SWM8",
    "EOC", "ENRG", "BUSA", "BUSB",
    "MAC1", "MAC2", "MAC3", "MAC4", "MAC5",
    "GATE", "NOTE", "CV",
    "MSEG", "ML1", "ML2", "ML3", "ML4",
    "PADX", "PADY", "PADZ",
    "ENVF", "ALT",
    "VMOD", "SLFO",
    "MAC6", "MAC7", "MAC8",
    "KMPX1", "KMPX2", "FLAV",
    "PATHX", "PATHY", "CHAOS",
)

/** Super-Matrix modulation destinations aligned bit-for-bit with `ul_smat_state.h` (`SM_DST_OFF..SM_DST_FLAV`). */
val SMAT_DESTS: List<String> = listOf(
    "OFF", "PITCH", "CUT", "SHAPE", "AMP",
    "PAN", "LEVEL", "DIST", "CHOR", "DLY", "REV",
    "L1RTE", "L1VIB", "L1DEP", "L2RTE", "L2DEP",
    "ATK", "DEC", "SUS", "REL",
    "E1", "E2", "E3", "E4", "E5", "E6", "E7", "E8",
    "CUT2", "RES2", "BLND2",
    "SUBLV", "SUBHM", "DRIFT",
    "CYCRS", "CYCFL", "MORPH",
    "IN1 A", "IN1 B", "IN1 C", "IN1 M",
    "IN2 A", "IN2 B", "IN2 C", "IN2 M",
    "VEL",
) + (1..24).map { "M$it A" } + listOf(
    "FMAMT", "FOLD", "RING", "T2SHP", "T2SMT",
    "SPICE", "MSGRT",
    "EBMIX", "EBSHP", "EBXMD", "EBCOA",
    "VCMIX", "VCFRM", "VCREL",
    "IN3 A", "IN3 B", "IN3 C", "IN3 M",
    "ARPENT", "ARPOFF", "SLFORT", "SCDUCK",
) + (25..40).map { "M$it A" } + listOf(
    "KMPX M", "KMPX E", "FLAVR", "SCNMRP",
    "WSCAN", "TUBE", "FEM", "XMORPH", "SPATAZ",
)

fun smatSourceLabel(index: Int): String = SMAT_SOURCES.getOrElse(index) { "SRC $index" }
fun smatDestLabel(index: Int): String = SMAT_DESTS.getOrElse(index) { "DST $index" }
fun smatCurveLabel(index: Int): String = SMAT_CURVES.getOrElse(index) { "CRV $index" }
fun smatPolLabel(index: Int): String = SMAT_POLS.getOrElse(index) { "POL $index" }

/** Live v5.53 Performance Quad state (BPM, CUTOFF, RESO + modulation deltas) decoded from ED_CRV op 112 sub 15. */
@Immutable
data class PerfQuadUiState(
    val trk: Int = 0,
    val bpm: Int = 120,
    val cutoff: Int = 100,
    val reso: Int = 0,
    val cutModDelta: Int = 0,
    val resModDelta: Int = 0,
    val bpmLocked: Boolean = false,
    val synced: Boolean = false,
)

/** Live v5.52 FX/Master telemetry payload decoded from ED_CRV op 112 sub 13. */
data class FxMasterTelemUi(
    val trk: Int = 0,
    val slot: Int = 0,
    val dyneqGrDb: FloatArray = FloatArray(8),
    val dyneqActiveMask: Int = 0,
    val truePeakDbtp: Float = -48f,
    val momentaryLufs: Float = -60f,
    val limiterGrDb: Float = 0f,
    val disprA: Int = 56,
    val disprB: Int = 72,
    val disprC: Int = 64,
    val activeFxType: Int = 0,
) {
    val activeDyneqBandCount: Int get() = Integer.bitCount(dyneqActiveMask and 0xFF)
}

/** Decoded Workstation SysEx replies from FrankenLucca Unleashed (`ED_CRV` ops 112..118). */
sealed class WorkstationSysExReply {
    /** `ED_CRV op 113` (`0x71`): live 8-slot parameter labels/values + active track/engine/arp/compare state. */
    data class Telemetry(
        val trk: Int,
        val engineId: Int,
        val arpLatch: Boolean,
        val compareHasA: Boolean,
        val compareShowingA: Boolean,
        val slots: List<SlotTelem>,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 114` (`0x72`): Compare A/B snapshot & toggle state. */
    data class Compare(
        val trk: Int,
        val hasA: Boolean,
        val showingA: Boolean,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 112` (`0x70`): Workstation control-panel action reply. */
    data class Control(
        val subop: Int,
        val trk: Int,
        val engineId: Int,
        val ok: Boolean,
        val arpLatch: Boolean,
        val bpm: Int,
        val undoAvail: Boolean,
        val mutateCount: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 115 subop 0` (`0x73 0x00`): bulk range of Mod Matrix slots for [trk]. */
    data class ModMatrixRange(
        val trk: Int,
        val start: Int,
        val slots: List<ModMatrixSlot>,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 115 subop 1` (`0x73 0x01`): single Mod Matrix slot write acknowledgement. */
    data class ModMatrixSlotUpdated(
        val trk: Int,
        val slot: ModMatrixSlot,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 115 subop 2` (`0x73 0x02`): track Mod Matrix cleared acknowledgement. */
    data class ModMatrixCleared(
        val trk: Int,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 116` (`0x74`): reset page / group / track acknowledgement. */
    data class ResetAck(
        val subop: Int,
        val trk: Int,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 117` (`0x75`): Instant FX Pad acknowledgement. */
    data class FxPadAck(
        val action: Int,
        val pad: Int,
        val fxId: Int,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 85` (`0x55`): Workstation DAW controller live status & 16-step Skiff mask reply. */
    data class DawCtrlState(
        val sub: Int,
        val ok: Boolean,
        val masterVol7: Int,
        val bpm: Int,
        val playing: Boolean,
        val recording: Boolean,
        val clickOn: Boolean,
        val songLoop: Boolean,
        val partsOffMask: Int,
        val activeTrack: Int,
        val skiffStepMask16: Int,
        val playStep16: Int,
        val trackCount: Int = 4,
        val hasExtendedTrackInfo: Boolean = false,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 87 ns=4` (`0x57 0x04`): Dynamic track count (`NTRK`) & per-track enable/disable masks. */
    data class TrackConfigState(
        val sub: Int,
        val ok: Boolean,
        val trackCount: Int,
        val partsOffMask: Int,
        val partsOnMask: Int,
        val trackOff: Boolean = false,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 118 subop 0` (`0x76 0x00`): full v0.90 workstation state snapshot. */
    data class V090State(
        val state: V090WorkstationState,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 118 subop 1` (`0x76 0x01`): MANUAL front-panel snapshot acknowledgement. */
    data class V090ManualAck(
        val trk: Int,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 118 subop 2` (`0x76 0x02`): Quick Recall 1-4 save/load/query reply. */
    data class V090QuickRecallAck(
        val act: Int,
        val slot: Int,
        val ok: Boolean,
        val validMask: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 118 subop 3` (`0x76 0x03`): v0.90 configuration write acknowledgement. */
    data class V090ConfigAck(
        val key: Int,
        val value: Int,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 118 subops 4..6` (`0x76 0x04..0x06`): Vitalis wavetable / audio-to-WT acknowledgement. */
    data class V090VitalisAck(
        val subop: Int,
        val slot: Int,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 119` (`0x77`): Vitalis Dual-Warp & Cubic Smooth state/ack. */
    data class VitalisDualState(
        val act: Int,
        val trk: Int,
        val warpBMode: Int,
        val warpBAmt: Int,
        val smoothCubic: Boolean,
        val chainOrder: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 120` (`0x78`): LFO Chaos (LORENZ/ROSSLER) & PATH 2D node/preset/rate state/ack. */
    data class LfoChaosState(
        val act: Int,
        val trk: Int,
        val lfoIdx: Int,
        val idx: Int,
        val x: Int,
        val y: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 121` (`0x79`): DRAW FLT 16-Band EQ state/ack. */
    data class DrawFltState(
        val act: Int,
        val trk: Int,
        val bandOrOn: Int,
        val gainP50: Int,
        val q: Int,
        val all16: List<Int> = emptyList(),
    ) : WorkstationSysExReply()

    /** `ED_CRV op 122` (`0x7A`): MB-SPLT Splitter + CONVL IR + NN-TUBE/NN-TAPE Neural Amp state/ack. */
    data class MbNeuralState(
        val act: Int,
        val trk: Int,
        val spltMode: Int,
        val spltFreq: Int,
        val loByp: Boolean,
        val convlIr: Int,
        val convlDamp: Int,
        val nnModel: Int,
        val nnDrive: Int,
        val nnBias: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 123` (`0x7B`): SCENE MATRIX state/ack (4 or 8 tracks × 4 scenes). */
    data class SceneMatrixState(
        val act: Int,
        val trkOrScene: Int,
        val colOrVal: Int,
        val patSlot: Int,
        val playingCols: List<Int> = emptyList(),
        val queuedCols: List<Int> = emptyList(),
        val patternSlots: List<Int> = emptyList(),
        val trackCount: Int = 0,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 124` (`0x7C`): `#63 USER DSP` Faust/Plugdata `.wasm` state/ack. */
    data class UserDspState(
        val act: Int,
        val trk: Int,
        val paramIdx: Int,
        val value: Int,
        val mode: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 106 sub 4/5` (`0x6A`): `#56 VA PRO` Tri-VCO state/ack. */
    data class VaproTriVcoState(
        val sub: Int,
        val trk: Int,
        val state: VaproTriVcoUiState,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 125 sub 0` (`0x7D 0x00`): SMF `.mid` import apply acknowledgement. */
    data class MidiFileImportAck(
        val ok: Boolean,
        val statusCode: Int,
        val importedTracks: Int,
        val importedSteps: Int,
        val bpmX10: Int,
        val bpm: Int = bpmX10 / 10,
        val chainSections: Int = 0,
        val truncated: Boolean = false,
        val notesPerTrack: List<Int> = emptyList(),
        val rolesPerTrack: List<Int> = emptyList(),
    ) : WorkstationSysExReply()

    /** `ED_CRV op 125 sub 1` (`0x7D 0x01`): SMF `.mid` export preparation metadata. */
    data class MidiFileExportMeta(
        val ok: Boolean,
        val statusCode: Int,
        val totalBytes: Int,
        val tracks: Int,
        val bars: Int,
        val totalSteps: Int = 0,
        val crc32: Long = 0L,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 125 sub 2` (`0x7D 0x02`): SMF `.mid` 7-bit packed chunk read/write response. */
    data class MidiFileChunk(
        val dir: Int,
        val ok: Boolean,
        val statusCode: Int,
        val offset: Int,
        val rawLength: Int,
        val data: ByteArray,
        val seq: Int = 0,
        val rxLen: Int = 0,
    ) : WorkstationSysExReply() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is MidiFileChunk) return false
            return dir == other.dir &&
                ok == other.ok &&
                statusCode == other.statusCode &&
                offset == other.offset &&
                rawLength == other.rawLength &&
                seq == other.seq &&
                rxLen == other.rxLen &&
                data.contentEquals(other.data)
        }

        override fun hashCode(): Int {
            var result = dir
            result = 31 * result + ok.hashCode()
            result = 31 * result + statusCode
            result = 31 * result + offset
            result = 31 * result + rawLength
            result = 31 * result + seq
            result = 31 * result + rxLen
            result = 31 * result + data.contentHashCode()
            return result
        }
    }

    /** `ED_CRV op 125 sub 3` (`0x7D 0x03`): 16-Channel GM Backing Bus configuration & status ack. */
    data class MidiFileGmConfigAck(
        val ok: Boolean,
        val statusCode: Int,
        val busEnabled: Boolean,
        val masterVol: Int,
        val activeVoices: Int,
        val muteMask: Int,
        val soloMask: Int,
        val channelModes: List<Int>,
        val channelProgs: List<Int>,
        val channelVols: List<Int>,
        val channelPans: List<Int>,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 126` (`0x7E`): Vocoder FILE modulator deck / Oboe live mic state ack. */
    data class VocoderDeckState(
        val act: Int,
        val trk: Int,
        val fmt: Int,
        val micActive: Boolean,
        val fileLoaded: Boolean,
        val ok: Boolean,
        val fromLcd: Boolean = false,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 0`: Transport state ack `[94, 0, playing, paused]`. */
    data class TransportPausedAck(
        val playing: Boolean,
        val paused: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 30 sub 5`: Unified v5.35 Sequencer Telemetry & Transport State Sync. */
    data class SeqStateSyncReply(
        val playing: Boolean,
        val paused: Boolean,
        val recMask8: Int,
        val bank: Int,
        val slen: Int,
        val sidx: Int,
        val bpm: Int,
        val arbMask: Int,
        val npuGrooveActive: Boolean,
        val grooveFeelIdx: Int,
        val grooveIntensity: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 30 sub 2`: 16-step active/accent bitmask for bank `0..63` (1024-step safe). */
    data class SeqStep10PageSummary(
        val trk: Int,
        val bank: Int,
        val activeMask: Int,
        val accentMask: Int,
        val seqIdx: Int,
        val slen: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 35 sub 1`: Non-destructive Groove Feel state reply. */
    data class GrooveFeelReply(
        val feelIdx: Int,
        val intensity: Int,
        val npuActive: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 32`: Chord Conductor state reply. */
    data class ChordCondReply(
        val enabled: Boolean,
        val followMask: Int,
        val presetIdx: Int,
        val curSlot: Int,
        val count: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 33`: Canon/Polyrhythm/MPE state reply. */
    data class CanonPolyMpeReply(
        val sub: Int,
        val trk: Int,
        val canonOn: Boolean,
        val polyNum: Int,
        val polyDen: Int,
        val mpeCount: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 122 act 2` (`0x7A 0x02`): `#67 NEURAL` Hexagon NPU latent timbre profile ack. */
    data class NeuralTimbreState(
        val trk: Int,
        val styleId: Int,
        val nnModel: Int,
        val nnDrive: Int,
        val nnBias: Int,
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 9`: `#88 MODULAR-X` live 16 patch cords reply (bidirectional sync). */
    data class ModxCordsState(
        val trk: Int,
        val activeCount: Int,
        val cords: List<ModxCordUiState>,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 13`: `#88 MODULAR-X` extended East Coast + Frontier 2026 module config. */
    data class ModxCfgState(
        val cfg: ModxCfgUiState,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 17`: `IT_FFB914` Moog 914 Fixed Filter Bank 14-band custom state. */
    data class Ffb914State(
        val act: Int,
        val trk: Int,
        val custom: Boolean,
        val bands: List<Int>,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 94 sub 18`: `#88 MODULAR-X` DICE PATCH mutate ack. */
    data class ModxMutateAck(
        val trk: Int,
        val activeCount: Int,
    ) : WorkstationSysExReply()

    /** v5.48 Parity replies (`op 94 sub 46/52/64..68`, `op 96`, `op 98`, `op 112 sub 9..11`). */
    data class WaveScanState(val state: com.quixotic7.remotefm1.ui.faceplate.deck.WaveScanUiState) : WorkstationSysExReply()
    data class MosaicEmbedStatus(val ready: Boolean, val count: Int) : WorkstationSysExReply()
    data class WseqCfgState(val trk: Int, val usrIdx: Int, val syncDiv: Int, val seqLen: Int) : WorkstationSysExReply()
    data class WseqStepState(val trk: Int, val usrIdx: Int, val step: Int, val wave: Int, val semi: Int, val lvl: Int, val xf: Int, val durQ4: Int) : WorkstationSysExReply()
    data class SeedsCfgState(val trk: Int, val customWpEn: Boolean, val autoTraj: Boolean, val loopMode: Int, val envMode: Int, val decay: Int, val spread: Int, val ms4: List<Int>) : WorkstationSysExReply()
    data class SeedsWpState(val trk: Int, val wpIdx: Int, val r4: List<Int>, val a4: List<Int>, val modDepth: Int, val color: Int) : WorkstationSysExReply()
    data class VectorEnvState(val state: com.quixotic7.remotefm1.ui.faceplate.deck.VectorEnvUiState) : WorkstationSysExReply()
    data class TonewheelB3State(val state: com.quixotic7.remotefm1.ui.faceplate.deck.TonewheelB3UiState) : WorkstationSysExReply()
    data class SubharmDivState(val state: com.quixotic7.remotefm1.ui.faceplate.deck.SubharmDivUiState) : WorkstationSysExReply()
    data class MorphoRdState(val state: com.quixotic7.remotefm1.ui.faceplate.deck.MorphoRdUiState) : WorkstationSysExReply()
    data class GuitarArticState(val state: com.quixotic7.remotefm1.ui.faceplate.deck.GuitarArticUiState) : WorkstationSysExReply()
    data class CoreEngPagesState(val trk: Int, val engId: Int, val pages: List<com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSummary>) : WorkstationSysExReply()
    data class CorePageSlotsState(val pageIndex: Int, val slots: List<com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSlot>) : WorkstationSysExReply()
    data class ConvlIrStatus(val trk: Int, val selectedIr: Int, val loadedMask: Int) : WorkstationSysExReply()
    data class FlavourStatus(val trk: Int, val flavour: Int, val sssEnabled: Boolean, val lockMask: Int) : WorkstationSysExReply()
    data class NoteLockStatus(val trk: Int, val pc12: Int, val entry: com.quixotic7.remotefm1.ui.faceplate.deck.NoteLockEntry) : WorkstationSysExReply()
    data class ModRingsStatus(val trk: Int, val deltas: FloatArray) : WorkstationSysExReply()
    data class FxMasterTelem(val telem: FxMasterTelemUi) : WorkstationSysExReply()
    data class QuickJumpAck(val pageIdx: Int, val ok: Boolean) : WorkstationSysExReply()
    data class QuickJumpPages(val trk: Int, val fam: Int, val pages: List<com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSummary>) : WorkstationSysExReply()
    data class PerfQuad(val state: PerfQuadUiState, val ok: Boolean) : WorkstationSysExReply()

    /** `ED_CRV op 88` (`0x58`): Global `PRESET FX` mode (`0=AUTHENTIC, 1=FULL, 2=DRY`). */
    data class PresetFxState(
        val sub: Int,
        val ok: Boolean,
        val mode: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 89` (`0x59`): `#52 VOX PRO v2` singing/choral configuration reply. */
    data class VoxPro2State(
        val sub: Int,
        val ok: Boolean,
        val state: VoxPro2UiState,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 90` (`0x5A`) & `op 75`: `#55 HYPER8 v2` dual filter / 5-group env / 3-LFO / per-op ext reply. */
    data class Hyper8V2State(
        val sub: Int,
        val trk: Int,
        val summary: Hyper8V2UiState? = null,
        val arg0: Int = 0,
        val arg1: Int = 0,
        val arg2: Int = 0,
        val arg3: Int = 0,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 62 act=2/3`: Engine-aware XYZ candidate list & current SM_DST assignments. */
    data class XyzEngineSchema(
        val trk: Int,
        val engId: Int,
        val xDst: Int,
        val yDst: Int,
        val zDst: Int,
        val candidates: List<Pair<Int, String>>,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 91` (`0x5B`): Smart `MUTATE` bitmask / intensity / guardrails / A-B / undo reply. */
    data class SmartMutateState(
        val trk: Int,
        val state: SmartMutateUiState,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 0` (`0x5C 0x00`): Linear MIDI Track Player live transport & bar status. */
    data class LinearMidiStatus(
        val loaded: Boolean,
        val state: Int, // 0=STOPPED, 1=PLAYING, 2=PAUSED
        val format: Int,
        val numSources: Int,
        val loopEnabled: Boolean,
        val tsNum: Int,
        val tsDen: Int,
        val ppqn: Int,
        val curBar: Int,
        val totalBars: Int,
        val curBeat: Int,
        val bpmX10: Int,
        val loopStartBar: Int,
        val loopEndBar: Int,
        val curTick: Long,
        val totalTicks: Long,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 93` (`0x5D`): `#62 FAUNA v2` Bio-Lab deep bioacoustic configuration reply. */
    data class FaunaV2State(
        val sub: Int,
        val ok: Boolean,
        val state: FaunaV2UiState,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 1` (`0x5C 0x01`): Linear MIDI transport ack. */
    data class LinearMidiTransportAck(
        val ok: Boolean,
        val state: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 2` (`0x5C 0x02`): Linear MIDI seek bar ack. */
    data class LinearMidiSeekAck(
        val ok: Boolean,
        val curBar: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 3` (`0x5C 0x03`): Linear MIDI Loop A-B ack. */
    data class LinearMidiLoopAck(
        val ok: Boolean,
        val loopEnabled: Boolean,
        val loopStartBar: Int,
        val loopEndBar: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 4` (`0x5C 0x04`): Linear MIDI source route ack. */
    data class LinearMidiRouteAck(
        val ok: Boolean,
        val srcIdx: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 5` (`0x5C 0x05`): Linear MIDI source track info & routing state. */
    data class LinearMidiTrackInfo(
        val ok: Boolean,
        val source: LinearMidiSourceUiState,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 6` (`0x5C 0x06`): Linear MIDI chunked upload begin/chunk/commit ack. */
    data class LinearMidiUploadAck(
        val act: Int, // 0=begin, 1=chunk, 2=commit
        val ok: Boolean,
        val seq: Int = 0,
        val rxLen: Long = 0L,
        val numSources: Int = 0,
        val totalBars: Int = 0,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 7` (`0x5C 0x07`): Linear MIDI `EXTRACT A-B -> STEP` ack. */
    data class LinearMidiExtractAck(
        val ok: Boolean,
        val srcIdx: Int,
        val dstTrk: Int,
        val outSlen: Int,
        val outNotes: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 8` (`0x5C 0x08`): Linear MIDI unload ack. */
    data class LinearMidiUnloadAck(
        val ok: Boolean,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 92 sub 10` (`0x5C 0x0A`): v5.41 batch track-mix (ALL/SOLO_EXCL/SOLO_MULTI/MUTE_ALL) ack. */
    data class LinearMidiBatchMixAck(
        val ok: Boolean,
        val muteMask: Int,
        val soloMask: Int,
    ) : WorkstationSysExReply()

    /** `ED_CRV op 70` (`0x46`): Arp Pro & `ARP -> STEP` capture/undo reply. */
    data class ArpProState(
        val trk: Int,
        val ratchProb: Int,
        val octProb: Int,
        val mutate: Int,
        val euclidK: Int,
        val histCnt: Int,
        val lastCap: Int,
        val stepLen: Int,
        val undoValid: Boolean,
    ) : WorkstationSysExReply()
}

/** Live `#52 VOX PRO v2` expressive singing & SATB choral state (`ED_CRV op 89`). */
data class VoxPro2UiState(
    val trk: Int = 0,
    val regMode: Int = 0,     // 0=AUTO, 1=CHEST, 2=MIXED, 3=HEAD, 4=FALSETTO, 5=FRY
    val articType: Int = 0,   // 0=NONE, 1=M/N, 2=L, 3=S/SH, 4=P/T/K, 5=B/D/G, 6=H
    val diphthongId: Int = 0, // 0=OFF, 1=AI, 2=EI, 3=OI, 4=AU, 5=OU, 6=IA, 7=UA
    val melismaIn: Int = 0,   // 0=OFF, 1=SCOOP, 2=GRC+, 3=GRC-, 4=TURN
    val melismaOut: Int = 0,  // 0=OFF, 1=FALL, 2=TVIB, 3=FLIP
    val melismaAmt: Int = 64, // 0..127
    val polyMode: Int = 0,    // 0=SOLO, 1=SATB, 2=SATB+OCT
    val stagePan: Int = 64,   // 0..127
    val vibDelay: Int = 32,   // 0..127
    val vibRate: Int = 64,    // 0..127
    val vibDepth: Int = 48,   // 0..127
    val humanize: Int = 32,   // 0..127
    val synced: Boolean = false,
) {
    fun withField(fieldId: Int, value: Int): VoxPro2UiState = when (fieldId) {
        0 -> copy(regMode = value.coerceIn(0, 5))
        1 -> copy(articType = value.coerceIn(0, 6))
        2 -> copy(diphthongId = value.coerceIn(0, 7))
        3 -> copy(melismaIn = value.coerceIn(0, 4))
        4 -> copy(melismaOut = value.coerceIn(0, 3))
        5 -> copy(melismaAmt = value.coerceIn(0, 127))
        6 -> copy(polyMode = value.coerceIn(0, 2))
        7 -> copy(stagePan = value.coerceIn(0, 127))
        8 -> copy(vibDelay = value.coerceIn(0, 127))
        9 -> copy(vibRate = value.coerceIn(0, 127))
        10 -> copy(vibDepth = value.coerceIn(0, 127))
        11 -> copy(humanize = value.coerceIn(0, 127))
        else -> this
    }
}

/** Per-operator state for `#55 HYPER8 v2` (`ED_CRV op 90 sub 4` + `op 75`). */
@Immutable
data class Hyper8V2OpUiState(
    val wave: Int = 0,       // 0..95
    val mode: Int = 0,       // 0..6 (PM, FM, PW, SYNC, PD1, PD2, PD3)
    val coarse: Int = 1,     // 0..31
    val fine: Int = 0,       // 0..99
    val level: Int = 100,    // 0..127
    val kbdScale: Int = 0,   // -64..+63
    val fbAmt: Int = 0,      // 0..127
    val pan: Int = 64,       // 0..127
    val delay: Int = 0,      // 0..127
    val atk: Int = 0,        // 0..127
    val hold: Int = 0,       // 0..127
    val dec: Int = 40,       // 0..127
    val sus: Int = 100,      // 0..127
    val rel: Int = 30,       // 0..127
)

/** Assignable Group DAHDSR state for `#55 HYPER8 v2` (`ED_CRV op 90 sub 2`). */
data class Hyper8V2GrpEnvUiState(
    val delay: Int = 0,
    val atk: Int = 8,
    val hold: Int = 0,
    val dec: Int = 48,
    val sus: Int = 80,
    val rel: Int = 40,
    val amt: Int = 0,        // -64..+63
    val dst: Int = 0,        // 0..6
    val velSens: Int = 64,   // 0..127
)

/** Polyphonic per-voice LFO state for `#55 HYPER8 v2` (`ED_CRV op 90 sub 3`). */
data class Hyper8V2LfoUiState(
    val shape: Int = 0,      // 0..7 (SIN..STEP8)
    val rate: Int = 48,      // 0..127
    val depth: Int = 0,      // -64..+63
    val dst: Int = 0,        // 0..7
    val phaseMode: Int = 0,  // 0=FREE, 1=KEY_SYNC
    val fadeIn: Int = 0,     // 0..127
)

/** Live `#55 HYPER8 v2` state (`ED_CRV op 90`). */
data class Hyper8V2UiState(
    val trk: Int = 0,
    val selectedOp: Int = 0,
    val selectedEnv: Int = 0, // 0..7 = Op 1..8, 8..12 = Grp 1..5
    val selectedLfo: Int = 0, // 0..2
    val customMatrix: Boolean = false,
    val morphAlg0: Int = 0,
    val morphAlg7: Int = 7,
    val fltMode: Int = 1,     // 0..11 (H8F_*)
    val fltCut: Int = 96,
    val fltRes: Int = 24,
    val fltEnv: Int = 32,
    val flt2Mode: Int = 0,    // 0..4 (H8_FLT2_*)
    val flt2Cut: Int = 96,
    val flt2Res: Int = 20,
    val flt2Drive: Int = 16,
    val flt2Env: Int = 24,
    val fltRoute: Int = 0,    // 0..3 (SERIES, PARALLEL, FLT1_ONLY, SPLIT)
    val fltMix: Int = 64,     // 0..127
    val ops: List<Hyper8V2OpUiState> = List(8) { idx ->
        Hyper8V2OpUiState(level = if (idx == 0) 115 else 80)
    },
    val grpEnvs: List<Hyper8V2GrpEnvUiState> = List(5) { Hyper8V2GrpEnvUiState() },
    val lfos: List<Hyper8V2LfoUiState> = List(3) { idx ->
        Hyper8V2LfoUiState(shape = if (idx == 2) 7 else idx)
    },
    val lfo3Steps: List<Int> = listOf(48, 24, -12, 36, -32, 16, 56, -24),
    val synced: Boolean = false,
)

/** Live Smart `MUTATE` configuration & history state (`ED_CRV op 91`). */
data class SmartMutateUiState(
    val groupMask: Int = 0x1F,
    val intensityPct: Int = 35,
    val guardFlags: Int = 1,
    val undoCount: Int = 0,
    val abActive: Boolean = false,
    val origValid: Boolean = false,
    val mutateCount: Int = 0,
)

/** Live `#62 FAUNA v2` Bio-Lab sculpting configuration (`ED_CRV op 93`). */
data class FaunaV2UiState(
    val trk: Int = 0,
    val active: Boolean = false,
    val speciesB: Int = 0,       // 0..36
    val hybridMorph: Int = 0,    // 0..127
    val subharm: Int = 12,       // 0..127
    val chaos: Int = 16,         // 0..127
    val breathFire: Int = 24,    // 0..127
    val clickRattle: Int = 20,   // 0..127
    val phraseShape: Int = 64,   // 0..127
    val tractSize: Int = 64,     // 0..127
    val formantQ: Int = 64,      // 0..127
    val stereoW: Int = 36,       // 0..127
    val synced: Boolean = false,
) {
    fun withKey(key: Int, value: Int): FaunaV2UiState {
        val v = value.coerceIn(0, 127)
        return when (key) {
            0 -> copy(active = v != 0)
            1 -> copy(speciesB = value.coerceIn(0, 36), active = true)
            2 -> copy(hybridMorph = v, active = true)
            3 -> copy(subharm = v, active = true)
            4 -> copy(chaos = v, active = true)
            5 -> copy(breathFire = v, active = true)
            6 -> copy(clickRattle = v, active = true)
            7 -> copy(phraseShape = v, active = true)
            8 -> copy(tractSize = v, active = true)
            9 -> copy(formantQ = v, active = true)
            10 -> copy(stereoW = v, active = true)
            else -> this
        }
    }
}

/** Live Linear MIDI source routing entry (`ED_CRV op 92 sub 4/5`). */
data class LinearMidiSourceUiState(
    val srcIdx: Int,
    val used: Boolean = false,
    val dstMode: Int = 1,    // 0=TRK (T1..T8), 1=GM BUS, 2=OFF
    val dstIdx: Int = 0,     // 0..7 (TRK) or 0..15 (GM)
    val mute: Boolean = false,
    val solo: Boolean = false,
    val transpose: Int = 0,  // -24..+24
    val chRemap: Int = 0,    // 0..15
    val program: Int = 0,
    val isDrum: Boolean = false,
    val primaryCh: Int = 0,
    val noteCount: Long = 0L,
    val name: String = "Track ${srcIdx + 1}",
)

/** Live Linear MIDI Track Player state (`ED_CRV op 92`). */
data class LinearMidiUiState(
    val loaded: Boolean = false,
    val fileName: String = "",
    val state: Int = 0, // 0=STOPPED, 1=PLAYING, 2=PAUSED
    val format: Int = 1,
    val numSources: Int = 0,
    val loopEnabled: Boolean = false,
    val tsNum: Int = 4,
    val tsDen: Int = 4,
    val ppqn: Int = 480,
    val curBar: Int = 0,
    val totalBars: Int = 0,
    val curBeat: Int = 0,
    val bpmX10: Int = 1200,
    val loopStartBar: Int = 0,
    val loopEndBar: Int = 4,
    val curTick: Long = 0L,
    val totalTicks: Long = 0L,
    val selectedSourceIdx: Int = 0,
    val extractQuantDiv: Int = 2, // 0=1/4, 1=1/8, 2=1/16, 3=1/32
    val sources: List<LinearMidiSourceUiState> = emptyList(),
)

/** Live Vocoder modulator deck state (SAF audio file path + Oboe Mic-In toggle). */
data class VocoderDeckUiState(
    val fileLoaded: Boolean = false,
    val fileName: String = "",
    val virtualPath: String = "",
    val fmt: Int = 0,
    val micActive: Boolean = false,
)

/** Live v1.0.0 Vitalis Dual-Warp & Cubic Smooth state (`ED_CRV op 119`). */
data class VitalisDualUiState(
    val warpBMode: Int = 0,
    val warpBAmt: Int = 0,
    val smoothCubic: Boolean = false,
    val chainOrder: Int = 0,
)

/** Live LFO Chaos (`LORENZ`/`ROSSLER`) & 16-node PATH 2D state (`ED_CRV op 120`). */
data class LfoChaosUiState(
    val preset: Int = 0, // 0=Lorenz, 1=Rossler, 2=Figure-8, 3=Spiral
    val rate: Int = 45,  // 0..100
    val nodesX: List<Int> = defaultChaosNodesX(0),
    val nodesY: List<Int> = defaultChaosNodesY(0),
) {
    companion object {
        fun defaultChaosNodesX(preset: Int): List<Int> = List(16) { i ->
            val t = i / 15.0 * 2.0 * PI
            when (preset) {
                1 -> (50.0 + 38.0 * kotlin.math.cos(t) + 8.0 * kotlin.math.sin(2.0 * t)).roundToInt().coerceIn(0, 100)
                2 -> (50.0 + 42.0 * kotlin.math.sin(t)).roundToInt().coerceIn(0, 100)
                3 -> (50.0 + (12.0 + 34.0 * (i / 15.0)) * kotlin.math.cos(t * 1.5)).roundToInt().coerceIn(0, 100)
                else -> (50.0 + 36.0 * kotlin.math.sin(t) * kotlin.math.cos(t * 0.5)).roundToInt().coerceIn(0, 100)
            }
        }

        fun defaultChaosNodesY(preset: Int): List<Int> = List(16) { i ->
            val t = i / 15.0 * 2.0 * PI
            when (preset) {
                1 -> (50.0 + 36.0 * kotlin.math.sin(t)).roundToInt().coerceIn(0, 100)
                2 -> (50.0 + 38.0 * kotlin.math.sin(2.0 * t)).roundToInt().coerceIn(0, 100)
                3 -> (50.0 + (12.0 + 34.0 * (i / 15.0)) * kotlin.math.sin(t * 1.5)).roundToInt().coerceIn(0, 100)
                else -> (50.0 + 38.0 * kotlin.math.cos(t) + 10.0 * kotlin.math.sin(3.0 * t)).roundToInt().coerceIn(0, 100)
            }
        }
    }
}

/** Live 16-Band Drawable Filter (`DRAW FLT`) state (`ED_CRV op 121`). */
data class DrawFltUiState(
    val enabled: Boolean = false,
    val q: Int = 50,
    val bandsP50: List<Int> = List(16) { 50 },
)

/** v5.30: `#88 MODULAR-X` patch cord (pure UI model, mirrors C `ul_modx_cord_t`). */
data class ModxCordUiState(
    val slot: Int,
    val src: Int,
    val dst: Int,
    val amt: Int,
    val scene: Int = 0, // 0=AB, 1=A (MW=0), 2=B (MW=127)
)

/** v5.30: `#88 MODULAR-X` module config (mirrors C `ul_modx_cfg_t` packed bytes). */
data class ModxCfgUiState(
    val trk: Int = 0,
    val vco1Oct: Int = 2,
    val vco2Oct: Int = 2,
    val vco3Oct: Int = 1,
    val svfMode: Int = 0,     // bits 0..2 flt | 3..5 logic | 6 ping | 7 hard sync
    val shRate: Int = 48,
    val lfo2Rate: Int = 24,
    val env2Dec: Int = 42,
    val cp3Drive: Int = 0,    // bits 0..6 drive 0..127 | 7 asym fold
    val vcoCfg: Int = 0x14,   // bits 0..2 v2w | 3..4 v3w | 5..6 v3m | 7 tzfm
    val slopeCfg: Int = 0x08, // bits 0..1 mode | 2..4 rise | 5..7 quant
    val rungCfg: Int = 0x14,  // bits 0..3 chaos | 4..5 clk | 6..7 stereo drift
    val seq960Cfg: Int = 0x47,// bits 0..2 len-1 | 3..5 pat | 6 transp | 7 clk_drift
    val seq960Skip: Int = 0,  // 8-bit SKIP mask
    val synced: Boolean = false,
) {
    val fltMode: Int get() = svfMode and 7
    val logicMode: Int get() = (svfMode ushr 3) and 7
    val pingEn: Boolean get() = ((svfMode ushr 6) and 1) != 0
    val syncEn: Boolean get() = ((svfMode ushr 7) and 1) != 0
    val cp3Val: Int get() = cp3Drive and 0x7F
    val asymFold: Boolean get() = ((cp3Drive ushr 7) and 1) != 0
    val vco2Wave: Int get() = vcoCfg and 7
    val vco3Wave: Int get() = (vcoCfg ushr 3) and 3
    val vco3Mode: Int get() = (vcoCfg ushr 5) and 3
    val tzfmEn: Boolean get() = ((vcoCfg ushr 7) and 1) != 0
    val env2Mode: Int get() = slopeCfg and 3
    val env2Rise: Int get() = (slopeCfg ushr 2) and 7
    val quantScale: Int get() = (slopeCfg ushr 5) and 7
    val rungChaos: Int get() = rungCfg and 15
    val rungClk: Int get() = (rungCfg ushr 4) and 3
    val stereoDrift: Int get() = (rungCfg ushr 6) and 3
    val seq960Len: Int get() = (seq960Cfg and 7) + 1
    val seq960Pat: Int get() = (seq960Cfg ushr 3) and 7
    val seq960Transp: Boolean get() = ((seq960Cfg ushr 6) and 1) != 0
    val seq960Drift: Boolean get() = ((seq960Cfg ushr 7) and 1) != 0
}

/** v5.30: Moog 914 Fixed Filter Bank (`IT_FFB914` #54) 14-band UI state. */
data class Ffb914UiState(
    val trk: Int = 0,
    val custom: Boolean = false,
    val bands: List<Int> = List(14) { 64 },
    val synced: Boolean = false,
)

/** Live `MB-SPLT` Splitter + `CONVL` IR + Neural Amp (`OFF`, `NN-TUBE`, `NN-TAPE`, `NN-TRANS`, `NN-FUZZ`) state (`ED_CRV op 122`). */
data class MbNeuralUiState(
    val spltMode: Int = 0,     // 0=OFF, 1=2-BAND, 2=3-BAND
    val spltFreq: Int = 48,    // 0..127
    val loByp: Boolean = false,
    val convlIr: Int = 0,      // 0..7
    val convlDamp: Int = 35,   // 0..100
    val nnModel: Int = 0,      // 0=OFF, 1=NN-TUBE, 2=NN-TAPE, 3=NN-TRANS, 4=NN-FUZZ
    val nnDrive: Int = 35,     // 0..100
    val nnBias: Int = 50,      // 0..100
)

/** Live 8-Track Mixing Console & Dual-Filter Topology state (`MIXER BUS` 7th Sound Lab tab). */
data class TrackMixerUiState(
    val levels: List<Int> = List(8) { 100 },
    val pans: List<Int> = List(8) { 64 },
    val muteMask: Int = 0,
    val soloMask: Int = 0,
    val filterTopology: Int = 0, // 0=SER, 1=PAR, 2=SPLIT
)

/** Live per-oscillator state for `#53 SURGE XT v2` (`ED_CRV op 84`). */
data class Surge2OscUiState(
    val type: Int = 0,      // 0..11 (SG2_CLAS..SG2_AUDIOIN)
    val active: Boolean = true,
    val level: Int = 100,   // 0..127
    val pitch: Int = 0,     // -48..48 semitones
)

/** Live per-scene state for `#53 SURGE XT v2` (`ED_CRV op 84`). */
data class Surge2SceneUiState(
    val oscs: List<Surge2OscUiState> = listOf(
        Surge2OscUiState(type = 0, active = true, level = 100, pitch = 0),
        Surge2OscUiState(type = 0, active = false, level = 0, pitch = 0),
        Surge2OscUiState(type = 0, active = false, level = 0, pitch = 0),
    ),
    val flt1Type: Int = 0,     // 0..10 (SG2_FLT_*)
    val flt1Cutoff: Int = 96,  // 0..127
    val flt1Res: Int = 16,     // 0..127
    val wsType: Int = 0,       // 0..5 (SG2_WS_*)
    val wsDrive: Int = 0,      // 0..127
    val wtSlot0: Int = -1,     // -1 if unbound
    val wtName0: String = "",
)

/** Live `#53 SURGE XT v2` Dual-Scene inspector state (`ED_CRV op 84`). */
data class Surge2InspectUiState(
    val trk: Int = 0,
    val sx2Active: Boolean = false,
    val sceneMode: Int = 0,    // 0=Single, 1=Dual, 2=KeySplit, 3=ChSplit
    val splitKey: Int = 60,    // 0..127
    val sceneMix: Int = 64,    // 0..127
    val selectedScene: Int = 0, // 0=A, 1=B
    val sceneA: Surge2SceneUiState = Surge2SceneUiState(),
    val sceneB: Surge2SceneUiState = Surge2SceneUiState(),
    val synced: Boolean = false,
) {
    fun scene(idx: Int): Surge2SceneUiState = if ((idx and 1) == 0) sceneA else sceneB

    fun withScene(idx: Int, next: Surge2SceneUiState): Surge2InspectUiState =
        if ((idx and 1) == 0) copy(sceneA = next) else copy(sceneB = next)
}

/** Live 16-Channel GM Backing Bus summary state (`ED_CRV op 125 sub 3`). */
data class GmBusUiState(
    val enabled: Boolean = false,
    val masterVol: Int = 100,
    val activeVoices: Int = 0,
    val muteMask: Int = 0,
    val soloMask: Int = 0,
    val selectedCh: Int = 0,
    val channelVols: List<Int> = List(16) { 100 },
)

/** Live 8x4 Scene Matrix state (`ED_CRV op 123`). */
data class SceneMatrixUiState(
    val activeScene: Int = -1,
    val activeClips: List<Int> = List(8) { idx -> if (idx == 0) 0 else -1 }, // active column 0..3 per track T1..T8, -1 = stopped
    val quant: Int = 2, // 0=FREE, 1=1/4, 2=1BAR, 3=4BAR
    val patternSlots: List<Int> = List(32) { it }, // 8x4 grid pat_slot 0..127 (trk * 4 + col)
)

/** v5.26 Internal Resampling Looper UI state (`ED_CRV op 95`). */
data class ResampleUiState(
    val state: Int = 0, // 0=IDLE, 1=ARMED, 2=REC, 3=DONE
    val bars: Int = 4,
    val slot: Int = 0, // 0..3 -> RAM1..RAM4
    val dest: Int = 0, // 0=SLICE #13, 1=GRNSM #50
    val pct: Int = 0,
    val peak7: Int = 0,
)

/** v5.26 Continuous Full-Scene Morphing A<->B state (`ED_CRV op 123 act 6..10`). */
data class SceneMorphUiState(
    val validMask: Int = 0,
    val slotA: Int = 0,
    val slotB: Int = 1,
    val pos7: Int = 0,
    val enabled: Boolean = false,
)

/** Live `#63 USER DSP` `.wasm` state (`ED_CRV op 124`). */
data class UserDspUiState(
    val loadedName: String = "",
    val bypass: Boolean = false,
    val mode: Int = 1, // 0=SYNTH, 1=INSERT
    val hash7: Int = 0,
    val params: List<Int> = listOf(64, 45, 127, 64, 64, 64, 64, 64),
    val error: String = "",
    val abiTag: String = "",
    val hasMidi: Boolean = false,
    val channelMode: Int = 0, // 0=ALL, 1..16=CH, 17=MPE, 18=ACTIVE
    val pinnedChannel: Int = 1, // 1..16 pinned channel when CH mode is selected
    val polyVoices: Int = 1,  // 1, 2, 4
    val dryWet: Int = 127,    // 0..127
    val paramNames: List<String> = listOf(
        "Param P1", "Param P2", "Param P3", "Param P4",
        "Param P5", "Param P6", "Param P7", "Param P8",
    ),
    val paramCcs: List<Int> = List(8) { -1 },
    val paramCountVisible: Int = 4,
    val lastUs: Int = 0,
    val maxUs: Int = 0,
    val midiRx: Int = 0,
    val activeVoices: Int = 0,
    val mpeBendRange: Int = 48,
    val safFolderLabel: String = "",
    val trapped: Boolean = false,
) {
    companion object {
        const val CHANNEL_ALL = 0
        const val CHANNEL_MPE = 17
        const val CHANNEL_ACTIVE = 18

        fun resolveEffectiveMidiChannel0(channelMode: Int, activePart: Int): Int = when {
            channelMode in 1..16 -> (channelMode - 1).coerceIn(0, 15)
            else -> activePart.coerceIn(0, 15)
        }

        fun formatChannelLabel(channelMode: Int, activePart: Int): String = when {
            channelMode == CHANNEL_ALL -> "ALL"
            channelMode == CHANNEL_MPE -> "MPE"
            channelMode == CHANNEL_ACTIVE -> "ACTIVE (T${activePart.coerceIn(0, 7) + 1} · Ch ${(activePart.coerceIn(0, 7) % 16) + 1})"
            channelMode in 1..16 -> "CH $channelMode"
            else -> "ALL"
        }
    }
}

/** Live `#56 VA PRO` Tri-VCO extended state (`ED_CRV op 106 sub 4/5`). */
data class VaproTriVcoUiState(
    val vco2Shape: Int = 64,      // 0..127
    val vco2Link: Boolean = true, // false = independent vco2Shape, true = link to SHAPE
    val vco3Shape: Int = 0,       // 0..127
    val vco3Semi: Int = -12,      // -24..+24 st (wire: vco3Semi + 24 -> 0..48)
    val vco3Detune: Int = 64,     // 0..127 (64 = 0 ct)
    val vco3Level: Int = 0,       // 0..127
    val noiseLevel: Int = 0,      // 0..127
    val xmod: Int = 64,           // 0..127 (64 = OFF, <64 = FM, >64 = Ring)
    val vco3Mode: Int = 0,        // 0 = FREE, 1 = SUB-1, 2 = SUB-2
)

/** Live v0.90 Workstation configuration, PARAM 8 modulation deltas, JOIN takeover cues, and Vitalis bank state. */
data class V090WorkstationState(
    val trk: Int = 0,
    val engineId: Int = 0,
    val voiceAlloc: Int = 0,          // 0 = STEAL, 1 = ACTIVE
    val takeover: Int = 0,            // 0 = JUMP, 1 = JOIN
    val voiceSpread: Int = 0,         // 0..100
    val lcdTone: Int = 0,             // 0..2
    val junoVca: Int = 0,             // 0 = ENV, 1 = GATE
    val junoVcfInv: Boolean = false,  // false/true
    val junoChorus: Int = 0,          // 0 = OFF, 1 = I, 2 = II, 3 = I+II
    val junoLfoDly: Int = 0,          // 0..127
    val modDelta: List<Int> = List(WorkstationSysEx.SLOT_COUNT) { 0 }, // signed -64..+63 (64 = 0)
    val joinDir: List<Int> = List(WorkstationSysEx.SLOT_COUNT) { 0 },  // 0=ok, 1=turnUp, 2=turnDown
    val vitalisUsrBank: Int = 0,      // 0..4
    val vitalisOscMod: Int = 0,       // 0..2 (0=OFF, 1=FM, 2=RM)
    val vitalisOscModAmt: Int = 64,   // 0..127
    val quickRecallMask: Int = 0,     // 4-bit mask for Q1..Q4
    val synced: Boolean = false,
) {
    fun applyConfig(key: Int, value: Int): V090WorkstationState = when (key) {
        WorkstationSysEx.V090_CFG_VOICE_ALLOC -> copy(voiceAlloc = value.coerceIn(0, 1))
        WorkstationSysEx.V090_CFG_TAKEOVER -> copy(takeover = value.coerceIn(0, 1))
        WorkstationSysEx.V090_CFG_VOICE_SPREAD -> copy(voiceSpread = value.coerceIn(0, 100))
        WorkstationSysEx.V090_CFG_LCD_TONE -> copy(lcdTone = value.coerceIn(0, 2))
        WorkstationSysEx.V090_CFG_JUNO_VCA -> copy(junoVca = value.coerceIn(0, 1))
        WorkstationSysEx.V090_CFG_JUNO_VCF_INV -> copy(junoVcfInv = value != 0)
        WorkstationSysEx.V090_CFG_JUNO_CHORUS -> copy(junoChorus = value.coerceIn(0, 3))
        WorkstationSysEx.V090_CFG_JUNO_LFO_DLY -> copy(junoLfoDly = value.coerceIn(0, 127))
        WorkstationSysEx.V090_CFG_VITALIS_USR_BANK -> copy(vitalisUsrBank = value.coerceIn(0, 4))
        WorkstationSysEx.V090_CFG_VITALIS_OSC_MOD -> copy(vitalisOscMod = value.coerceIn(0, 2))
        WorkstationSysEx.V090_CFG_VITALIS_OSC_MOD_AMT -> copy(vitalisOscModAmt = value.coerceIn(0, 127))
        else -> this
    }
}

/**
 * Workstation control-panel, telemetry & Compare A/B SysEx builder (`F0 7D 46 4C 63 <op> ... F7`):
 * - `op 112` (`0x70`): control-panel subops 0..6 (Row 2 knob, engine step/set, part select, arp latch, mutate/undo, tap)
 * - `op 113` (`0x71`): live telemetry (`0` = arm auto-push + reply, `1` = one-shot snapshot, `2` = disarm)
 * - `op 114` (`0x72`): Compare A/B (`0` = query, `1` = snapshot A, `2` = toggle A/B, `3` = discard A)
 * - `op 115` (`0x73`): SMAT 40 Mod Matrix bulk (`0` = read range, `1` = write slot, `2` = clear track)
 * - `op 116` (`0x74`): Reset (`0` = page, `1` = group, `2` = track)
 * - `op 117` (`0x75`): Instant FX Pad (`[action, pad, fxId]`)
 * - `op 118` (`0x76`): v0.90 Workstation (`0` = state query, `1` = MANUAL, `2` = Quick Recall, `3` = config, `4` = Vitalis wave, `5` = Vitalis harmonics, `6` = Audio->WT)
 */
object WorkstationSysEx {
    const val SYSEX_START: Byte = 0xF0.toByte()
    const val SYSEX_END: Byte = 0xF7.toByte()
    const val ID_NON_COMMERCIAL: Byte = 0x7D
    const val HDR_F: Byte = 0x46 // 'F'
    const val HDR_L: Byte = 0x4C // 'L'
    const val CMD_C: Byte = 0x63 // 'c' (ED_CRV = 99)
    const val CMD_P: Byte = 0x70 // 'p' (op 112)
    const val CMD_TELEM: Byte = 0x71 // 'q' (op 113)
    const val CMD_COMPARE: Byte = 0x72 // 'r' (op 114)
    const val CMD_SMAT: Byte = 0x73 // 's' (op 115)
    const val CMD_RESET: Byte = 0x74 // 't' (op 116)
    const val CMD_FX_PAD: Byte = 0x75 // 'u' (op 117)
    const val CMD_V090: Byte = 0x76 // 'v' (op 118)
    const val CMD_VITALIS_DUAL: Byte = 0x77 // (op 119)
    const val CMD_LFO_CHAOS: Byte = 0x78 // (op 120)
    const val CMD_DRAW_FLT: Byte = 0x79 // (op 121)
    const val CMD_MB_NEURAL: Byte = 0x7A // (op 122)
    const val CMD_SCENE_MATRIX: Byte = 0x7B // (op 123)
    const val CMD_USER_DSP: Byte = 0x7C // (op 124)
    const val CMD_MIDI_FILE: Byte = 0x7D // (op 125)
    const val CMD_VOCODER: Byte = 0x7E // (op 126) Vocoder FILE modulator deck & Mic toggle
    const val CMD_HEX_NEURAL_WT: Byte = 0x7F // (op 127) Hexagon Neural-INR 32-node wavetable push
    const val CMD_OSC_VIEW_MODE: Byte = 0x52 // (op 82, 7-bit safe alias for logical op 128) Osc visualizer mode
    const val CMD_DAW_CTRL: Byte = 0x55 // (op 85) Workstation DAW controller master/sends/mute/page/skiff
    const val CMD_VAPRO: Byte = 0x6A // (op 106)
    /** ED_CRV op 70 (`0x46`): Arp Pro & `ARP -> STEP` capture/undo. */
    const val CMD_ARP_PRO: Byte = 70.toByte()
    /** ED_CRV op 88 (`0x58`): Global `PRESET FX` mode (`0=AUTHENTIC, 1=FULL, 2=DRY`). */
    const val CMD_PRESET_FX: Byte = 88.toByte()
    /** ED_CRV op 89 (`0x59`): `#52 VOX PRO v2` singing/choral configuration. */
    const val CMD_VOXPRO_V2: Byte = 89.toByte()
    /** ED_CRV op 90 (`0x5A`): `#55 HYPER8 v2` dual filter, 5 group DAHDSRs, 3 LFOs & per-op ext. */
    const val CMD_HYPER8_V2: Byte = 90.toByte()
    /** ED_CRV op 75 (`0x4B`): `#55 HYPER8` classic operator / morph / custom matrix bridge. */
    const val CMD_HYPER8_OP75: Byte = 75.toByte()
    /** ED_CRV op 91 (`0x5B`): Smart `MUTATE` bitmask / intensity / guardrails / A-B / undo. */
    const val CMD_SMART_MUTATE: Byte = 91.toByte()
    /** ED_CRV op 92 (`0x5C`): Linear MIDI Track Player (`sub 0..8`). */
    const val CMD_LINEAR_MIDI: Byte = 92.toByte()
    /** ED_CRV op 93 (`0x5D`): `#62 FAUNA v2` Bio-Lab deep bioacoustic state (`sub 0..2`). */
    const val CMD_FAUNA_V2: Byte = 93.toByte()
    /** ED_CRV op 94 sub 15: Set SMAT 40 VIA secondary depth modulator source (`0 = OFF`). */
    fun smatSetVia(trk: Int, slot: Int, viaSrc: Int): ByteArray =
        cmdFrame(94, 15, trk.coerceIn(0, 7), slot.coerceIn(0, 39), viaSrc.coerceIn(0, 127))

    /** ED_CRV op 94 sub 16: Set Capture ELASTIC SYNC & LOOP VARY probability. */
    fun captureSetElasticVary(trk: Int, elastic: Boolean, varyPct: Int): ByteArray =
        cmdFrame(94, 16, trk.coerceIn(0, 7), if (elastic) 1 else 0, varyPct.coerceIn(0, 100))

    /** ED_CRV op 94 (`0x5E`): v5.24 Control Hub (transport pause/resume, MW range, SMAT key-range, PARTS DIVIDE). */
    const val CMD_V524_CTRL: Byte = 94.toByte()

    /** v5.47 NPU Studio Forge: pause active playback before high-RAM offline inference (`op 94 sub 0 act 4`). */
    fun forgePausePlayback(): ByteArray = cmdFrame(CMD_V524_CTRL, 0, 4)

    /** v5.47 NPU Studio Forge WAV auto-load: `[94, 54, target(0..3), slot(0..3), filename_ascii...]`. */
    fun forgeAutoLoadWav(payload: ByteArray): ByteArray =
        cmdFrame(CMD_V524_CTRL, *payload.drop(1).map { it.toInt() and 0x7F }.toIntArray())
    /** ED_CRV op 86 (`0x56`): persistent Favorites query/set/toggle across all NENGINES + external hashes. */
    const val CMD_FAV_SYNC: Byte = 0x56
    /** ED_CRV op 87 (`0x57`): multiplexer (ns=2 GEN LAB, ns=4 track config & per-track enable/disable). */
    const val CMD_META_NLOCK: Byte = 0x57
    const val OP87_NS_GEN_LAB = 2
    const val OP87_NS_TRACK_CFG = 4
    const val ED_SET: Byte = 0x03
    const val SCOPE_TRACK = 0
    const val P_LEVEL = 0
    const val P_ATK = 1
    const val P_DEC = 2
    const val P_SUS = 3
    const val P_REL = 4
    const val P_ED_FLT = 5
    const val P_LRATE = 9
    const val P_LWAVE = 10
    const val P_LPHASE = 11
    const val P_LFADE = 12
    const val P_LD_PIT = 13
    const val P_LD_FLT = 14
    const val P_LD_SHP = 15
    const val P_LD_AMP = 16
    const val P_AMODE = 17
    const val P_ARATE = 18
    const val P_AOCT = 19
    const val P_AGATE = 20
    const val P_ASWING = 21
    const val P_APROB = 22
    const val P_SLEN = 29
    const val P_SDIV = 30
    const val P_SSWING = 31
    const val P_SGATE = 32
    const val P_DIST = 33
    const val P_CHOR = 34
    const val P_DLY = 35
    const val P_REV = 36
    const val P_VOICE = 37
    const val P_GLIDE = 38
    const val P_PAN = 39
    const val P_MUTE = 40
    const val P_LSYNC = 91
    const val P_LTRIG = 92
    const val P_LPOL = 93
    const val P_SPRD = 95
    const val P_ITYPE = 96
    const val P_IA = 97
    const val P_IB = 98
    const val P_IC = 99
    const val P_IMIX = 100
    const val P_FTYPE = 101
    const val P_ESYNC = 102
    const val P_ATSNS = 103
    const val P_ATDST = 104
    const val P_ATAMT = 105
    const val P_E0 = 106
    const val P_E1 = 107
    const val P_E2 = 108
    const val TRACK_MODE_ON = 0
    const val TRACK_MODE_OFF = 1
    const val TRACK_MODE_TOGGLE = 2
    const val SUBOP_FAV_INTERNAL = 0
    const val SUBOP_FAV_EXTERNAL_HASH = 1

    const val NEURAL_ENGINE_ID = 67
    const val RAVE_ENGINE_ID = 84
    const val SUBOP_VOCODER_QUERY = 0
    const val SUBOP_VOCODER_LOAD_FILE = 1
    const val SUBOP_VOCODER_MIC_TOGGLE = 2
    const val VOC_FMT_WAV = 0
    const val VOC_FMT_MP3 = 1
    const val VOC_FMT_FLAC = 2
    const val VOC_FMT_OGG = 3

    const val SUBOP_MIDI_IMPORT_APPLY = 0
    const val SUBOP_MIDI_EXPORT_PREP = 1
    const val SUBOP_MIDI_CHUNK_XFER = 2
    const val SUBOP_MIDI_GM_CONFIG = 3
    const val MIDI_DIR_READ = 0
    const val MIDI_DIR_WRITE = 1
    const val MIDI_SRC_RX_BUF = 0
    const val MIDI_SRC_FS1 = 1
    const val MIDI_SRC_RESET = 2
    const val MIDI_STRAT_AUTO = 0
    const val MIDI_STRAT_EXACT4 = 1
    const val MIDI_STRAT_MERGE_ROLE = 2
    const val MIDI_STRAT_HYBRID_16CH = 3
    const val MIDI_TARGET_ACTIVE = 0x7F
    const val MIDI_CHUNK_RAW_BYTES = 96

    const val MIDI_GM_ACT_QUERY = 0
    const val MIDI_GM_ACT_SET_BUS = 1
    const val MIDI_GM_ACT_SET_CH = 2
    const val MIDI_GM_ACT_SET_MUTE_SOLO = 3
    const val MIDI_GM_ACT_ALL_NOTES_OFF = 4

    const val MIDI_GM_MODE_BUS = 0
    const val MIDI_GM_MODE_T1 = 1
    const val MIDI_GM_MODE_T2 = 2
    const val MIDI_GM_MODE_T3 = 3
    const val MIDI_GM_MODE_T4 = 4
    const val MIDI_GM_MODE_MUTE = 5
    const val MIDI_GM_MODE_T5 = 6
    const val MIDI_GM_MODE_T6 = 7
    const val MIDI_GM_MODE_T7 = 8
    const val MIDI_GM_MODE_T8 = 9

    /** Maps track index `0..7` to firmware GM channel mode (`1..4` for `T1..T4`, `6..9` for `T5..T8`, preserving `MUTE = 5`). */
    fun gmModeForTrack(trackIndex: Int): Int = when (trackIndex) {
        in 0..3 -> trackIndex + 1
        in 4..7 -> trackIndex + 2
        else -> MIDI_GM_MODE_BUS
    }

    const val SUBOP_VAPRO_TRIVCO_SET = 4
    const val SUBOP_VAPRO_TRIVCO_GET = 5

    const val SUBOP_KNOB_ROW2 = 0
    const val SUBOP_ENGINE_STEP = 1
    const val SUBOP_ENGINE_SET = 2
    const val SUBOP_PART_SELECT = 3
    const val SUBOP_ARP_LATCH = 4
    const val SUBOP_MUTATE_UNDO = 5
    const val SUBOP_TAP_TEMPO = 6
    const val SUBOP_PRESET_STEP_IN_ENGINE = 7

    const val SUBOP_SMAT_READ_RANGE = 0
    const val SUBOP_SMAT_WRITE_SLOT = 1
    const val SUBOP_SMAT_CLEAR_TRK = 2
    const val SMAT_SLOT_COUNT = 40

    const val SUBOP_RESET_PAGE = 0
    const val SUBOP_RESET_GROUP = 1
    const val SUBOP_RESET_TRACK = 2

    const val FX_PAD_ACT_PRESSURE = 4
    const val SUBOP_DAW_MASTER_VOL = 0
    const val SUBOP_DAW_GLOBAL_SEND = 1
    const val SUBOP_DAW_PART_MUTE = 2
    const val SUBOP_DAW_PAGE_STEP = 3
    const val SUBOP_DAW_SKIFF_STEP = 4

    const val SUBOP_V090_STATE = 0
    const val SUBOP_V090_MANUAL = 1
    const val SUBOP_V090_QUICK_RECALL = 2
    const val SUBOP_V090_SET_CONFIG = 3
    const val SUBOP_V090_VITALIS_WAVE = 4
    const val SUBOP_V090_VITALIS_HARM = 5
    const val SUBOP_V090_VITALIS_AUDIO_WT = 6

    const val V090_QR_SAVE = 0
    const val V090_QR_LOAD = 1
    const val V090_QR_QUERY = 2

    const val V090_CFG_VOICE_ALLOC = 0
    const val V090_CFG_TAKEOVER = 1
    const val V090_CFG_VOICE_SPREAD = 2
    const val V090_CFG_LCD_TONE = 3
    const val V090_CFG_JUNO_VCA = 4
    const val V090_CFG_JUNO_VCF_INV = 5
    const val V090_CFG_JUNO_CHORUS = 6
    const val V090_CFG_JUNO_LFO_DLY = 7
    const val V090_CFG_VITALIS_USR_BANK = 8
    const val V090_CFG_VITALIS_OSC_MOD = 9
    const val V090_CFG_VITALIS_OSC_MOD_AMT = 10

    const val TELEM_MODE_ARM = 0
    const val TELEM_MODE_SNAPSHOT = 1
    const val TELEM_MODE_DISARM = 2

    const val COMPARE_MODE_QUERY = 0
    const val COMPARE_MODE_SNAPSHOT = 1
    const val COMPARE_MODE_TOGGLE = 2
    const val COMPARE_MODE_DISCARD = 3

    const val SLOT_COUNT = 8
    const val TELEM_REPLY_BYTES = 67
    const val COMPARE_REPLY_BYTES = 11
    const val CONTROL_REPLY_BYTES = 16
    const val V090_STATE_REPLY_BYTES = 36
    const val V090_MANUAL_REPLY_BYTES = 10
    const val V090_QUICK_RECALL_REPLY_BYTES = 12
    const val DAW_CTRL_REPLY_BYTES = 22

    private fun cmdFrame(op: Byte, vararg args: Int): ByteArray {
        val out = ByteArray(7 + args.size)
        out[0] = SYSEX_START
        out[1] = ID_NON_COMMERCIAL
        out[2] = HDR_F
        out[3] = HDR_L
        out[4] = CMD_C
        out[5] = op
        for (i in args.indices) {
            out[6 + i] = (args[i] and 0x7F).toByte()
        }
        out[out.lastIndex] = SYSEX_END
        return out
    }

    private fun frame(subop: Int, vararg args: Int): ByteArray =
        cmdFrame(CMD_P, subop, *args)

    /** Subop 0: Row 2 parameter knob [k] (0..3 for K5..K8) turned by signed [delta] detents. */
    fun knobRow2(k: Int, delta: Int): ByteArray =
        frame(SUBOP_KNOB_ROW2, k.coerceIn(0, 3), delta.coerceIn(-64, 63) + 64)

    /** Subop 1: Step active track engine prev (-1) or next (+1) in display order. */
    fun engineStep(dir: Int): ByteArray {
        val step = if (dir < 0) -1 else if (dir > 0) 1 else 0
        return frame(SUBOP_ENGINE_STEP, step + 64)
    }

    fun enginePrev(): ByteArray = engineStep(-1)
    fun engineNext(): ByteArray = engineStep(1)

    /** Subop 2: Set active track engine by FrankenLucca engine ID (0..73). */
    fun engineSet(engineId: Int): ByteArray =
        frame(SUBOP_ENGINE_SET, engineId.coerceIn(0, 127))

    /** Subop 3: Select active track part T1..T8 ([part] in 0..7). */
    fun partSelect(part: Int): ByteArray =
        frame(SUBOP_PART_SELECT, part.coerceIn(0, 7))

    /** Subop 4: Arp Latch (`null` = toggle [2], `false` = off [0], `true` = on [1]). */
    fun arpLatch(on: Boolean? = null): ByteArray =
        frame(SUBOP_ARP_LATCH, when (on) { null -> 2; true -> 1; false -> 0 })

    /** Subop 5: Mutate (0) or Undo (1). */
    fun mutate(): ByteArray = frame(SUBOP_MUTATE_UNDO, 0)
    fun undo(): ByteArray = frame(SUBOP_MUTATE_UNDO, 1)

    /** Subop 6: Tap Tempo pulse. */
    fun tapTempo(): ByteArray = frame(SUBOP_TAP_TEMPO, 1)

    /** Subop 7: Step preset prev (-1) or next (+1) strictly inside the active track's current engine. */
    fun presetStepInEngine(dir: Int): ByteArray {
        val step = if (dir < 0) -1 else if (dir > 0) 1 else 0
        return frame(SUBOP_PRESET_STEP_IN_ENGINE, step + 64)
    }

    /** Subop 8: Set/cycle HOME 8-control mode (0=8ENG, 1=4P4, 2=MIX, 127=cycle). */
    fun homeKnobMode(mode: Int): ByteArray =
        frame(8, mode.coerceIn(0, 127))

    /** Op 113 (`0x71`): Request live Workstation telemetry (`arm = true` -> mode 0 arm+snapshot, `false` -> mode 1 one-shot). */
    fun requestTelem(arm: Boolean = true): ByteArray =
        cmdFrame(CMD_TELEM, if (arm) TELEM_MODE_ARM else TELEM_MODE_SNAPSHOT)

    /** Op 113 (`0x71`, mode 2): Disarm auto-push telemetry. */
    fun disarmTelem(): ByteArray =
        cmdFrame(CMD_TELEM, TELEM_MODE_DISARM)

    /** Op 114 (`0x72`, mode 0): Query Compare A/B state. */
    fun compareQuery(): ByteArray =
        cmdFrame(CMD_COMPARE, COMPARE_MODE_QUERY)

    /** Op 114 (`0x72`, mode 1): Save Snapshot A of active track. */
    fun compareSnapshot(): ByteArray =
        cmdFrame(CMD_COMPARE, COMPARE_MODE_SNAPSHOT)

    /** Op 114 (`0x72`, mode 2): Toggle Compare A <-> B on active track. */
    fun compareToggle(): ByteArray =
        cmdFrame(CMD_COMPARE, COMPARE_MODE_TOGGLE)

    /** Op 114 (`0x72`, mode 3): Discard/revert Snapshot A on active track. */
    fun compareDiscard(): ByteArray =
        cmdFrame(CMD_COMPARE, COMPARE_MODE_DISCARD)

    /** Op 87 (`0x57`, ns=4, sub=0): Query dynamic firmware track count (`NTRK`) & per-track enable bitmasks. */
    fun queryTrackConfig(): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_TRACK_CFG, 0)

    /**
     * Op 87 (`0x57`, ns=4, sub=1): Enable (`0`), disable (`1`), or toggle (`2`) track [track] (`0..7`),
     * enforcing firmware `MIN 1 PART ON`.
     */
    fun setTrackEnabled(track: Int, mode: Int = TRACK_MODE_TOGGLE): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_TRACK_CFG, 1, track.coerceIn(0, 7), mode.coerceIn(0, 2))

    /** Op 115 (`0x73`, subop 0): Read Mod Matrix slots `[start .. start + count - 1]` for track [trk] (`0..7`). */
    fun smatReadRange(trk: Int, start: Int = 0, count: Int = 20): ByteArray =
        cmdFrame(
            CMD_SMAT,
            SUBOP_SMAT_READ_RANGE,
            trk.coerceIn(0, 7),
            start.coerceIn(0, SMAT_SLOT_COUNT - 1),
            count.coerceIn(1, SMAT_SLOT_COUNT),
        )

    /** Op 115 (`0x73`, subop 1): Write one Mod Matrix slot on track [trk] (`0..7`). */
    fun smatWriteSlot(
        trk: Int,
        slot: Int,
        src: Int,
        dst: Int,
        curve: Int,
        pol: Int,
        amt: Int,
        bypass: Boolean,
    ): ByteArray {
        val clampedAmt = amt.coerceIn(-100, 100)
        val amtMag = kotlin.math.abs(clampedAmt)
        val amtNeg = if (clampedAmt < 0) 1 else 0
        return cmdFrame(
            CMD_SMAT,
            SUBOP_SMAT_WRITE_SLOT,
            trk.coerceIn(0, 7),
            slot.coerceIn(0, SMAT_SLOT_COUNT - 1),
            src.coerceIn(0, 127),
            dst.coerceIn(0, 127),
            curve.coerceIn(0, SMAT_CURVES.lastIndex),
            pol.coerceIn(0, SMAT_POLS.lastIndex),
            amtMag,
            amtNeg,
            if (bypass) 1 else 0,
        )
    }

    /** Op 115 (`0x73`, subop 1): Write [slot] on track [trk] (`0..7`). */
    fun smatWriteSlot(trk: Int, slot: ModMatrixSlot): ByteArray =
        smatWriteSlot(trk, slot.slotIndex, slot.src, slot.dst, slot.curve, slot.pol, slot.amt, slot.bypass)

    /** Op 115 (`0x73`, subop 2): Clear all 40 Mod Matrix slots on track [trk] (`0..7`). */
    fun smatClearTrack(trk: Int): ByteArray =
        cmdFrame(CMD_SMAT, SUBOP_SMAT_CLEAR_TRK, trk.coerceIn(0, 7))

    /** Op 116 (`0x74`, subop 0): Reset active UI page parameters to defaults. */
    fun resetPage(): ByteArray = cmdFrame(CMD_RESET, SUBOP_RESET_PAGE)

    /** Op 116 (`0x74`, subop 1): Reset active parameter group to defaults. */
    fun resetGroup(): ByteArray = cmdFrame(CMD_RESET, SUBOP_RESET_GROUP)

    /** Op 116 (`0x74`, subop 2): Reset active track to init defaults. */
    fun resetTrack(): ByteArray = cmdFrame(CMD_RESET, SUBOP_RESET_TRACK)

    /** Op 116 (`0x74`, subop 2): Reset specified track [trk] (`0..7`) to init defaults. */
    fun resetTrack(trk: Int): ByteArray = cmdFrame(CMD_RESET, SUBOP_RESET_TRACK, trk.coerceIn(0, 7))

    /** Op 117 (`0x75`): Instant FX Pad trigger/toggle/query (`[action, pad, fxId]`). */
    fun fxPad(action: Int, pad: Int, fxId: Int): ByteArray =
        cmdFrame(CMD_FX_PAD, action.coerceIn(0, 127), pad.coerceIn(0, 127), fxId.coerceIn(0, 127))

    /** Op 117 (`0x75`, n=3): Momentary punch-in FX hold/release preserving each pad's configured `PF_DEF` / custom `fx_id`. */
    fun fxPadHold(padIndex: Int, down: Boolean): ByteArray =
        cmdFrame(CMD_FX_PAD, if (down) 0 else 1, padIndex.coerceIn(0, 15))

    /** Op 117 (`0x75`, action=4): Continuous Poly-Aftertouch pad pressure (`0..127`) for FX Pad [padIndex] (`0..15`). */
    fun fxPadPressure(padIndex: Int, pressure7: Int): ByteArray =
        cmdFrame(CMD_FX_PAD, FX_PAD_ACT_PRESSURE, padIndex.coerceIn(0, 15), pressure7.coerceIn(0, 127))

    /** Op 85 (`0x55`, sub=0): Set workstation Master Output Volume (`0..127`). */
    fun masterVolume(val7: Int): ByteArray =
        cmdFrame(CMD_DAW_CTRL, SUBOP_DAW_MASTER_VOL, val7.coerceIn(0, 127))

    /** Op 85 (`0x55`, sub=1): Set Global Send (`0=REVERB, 1=DELAY, 2=SCENE_MIX, 3=TEMPO_BPM, 4=VOCODER_MIX`) to `0..127`. */
    fun globalSend(which: Int, val7: Int): ByteArray =
        cmdFrame(CMD_DAW_CTRL, SUBOP_DAW_GLOBAL_SEND, which.coerceIn(0, 127), val7.coerceIn(0, 127))

    /** Op 85 (`0x55`, sub=2): Set/toggle track mute (`trk` 0..7; `mode` 0=unmute, 1=mute, 2=toggle). */
    fun partMute(trk: Int, mode: Int = 2): ByteArray =
        cmdFrame(CMD_DAW_CTRL, SUBOP_DAW_PART_MUTE, trk.coerceIn(0, 7), mode.coerceIn(0, 2))

    /** Op 85 (`0x55`, sub=3): Step workstation parameter page (`dir` -1 prev / +1 next, biased by +64). */
    fun pageStep(dir: Int): ByteArray {
        val step = if (dir < 0) -1 else if (dir > 0) 1 else 0
        return cmdFrame(CMD_DAW_CTRL, SUBOP_DAW_PAGE_STEP, step + 64)
    }

    /** Op 85 (`0x55`, sub=4): Step or trigger skiff / pad-bank control (`act`, `step` 0..127). */
    fun skiffStep(act: Int, step: Int): ByteArray =
        cmdFrame(CMD_DAW_CTRL, SUBOP_DAW_SKIFF_STEP, act.coerceIn(0, 127), step.coerceIn(0, 127))

    /** Op 118 (`0x76`, subop 0): Query full v0.90 workstation state (allocation, takeover, JN-80, mod deltas, join dirs, Vitalis). */
    fun stateV090Query(): ByteArray =
        cmdFrame(CMD_V090, SUBOP_V090_STATE)

    /** Op 118 (`0x76`, subop 1): Sync firmware track parameters to live panel controls (MANUAL snapshot). */
    fun manualSnapshot(): ByteArray =
        cmdFrame(CMD_V090, SUBOP_V090_MANUAL)

    /** Op 118 (`0x76`, subop 2): Quick Recall 1-4 (`act`: 0=save, 1=load, 2=query; `slot`: 0..3). */
    fun quickRecall(act: Int, slot: Int): ByteArray =
        cmdFrame(CMD_V090, SUBOP_V090_QUICK_RECALL, act.coerceIn(0, 2), slot.coerceIn(0, 3))

    /** Op 118 (`0x76`, subop 3): Set v0.90 configuration parameter (`key` 0..10, `value` 0..127). */
    fun setV090Config(key: Int, value: Int): ByteArray =
        cmdFrame(CMD_V090, SUBOP_V090_SET_CONFIG, key.coerceIn(0, 127), value.coerceIn(0, 127))

    /** Op 118 (`0x76`, subop 4): Write 16 signed 14-bit samples (`8192` bias -> `lo7`, `hi7`) into Vitalis USR(slot+1). */
    fun vitalisWriteWaveChunk(slot: Int, frame: Int, chunk: Int, samples16: IntArray): ByteArray {
        val args = IntArray(3 + 32)
        args[0] = slot.coerceIn(0, 3)
        args[1] = frame.coerceIn(0, 7)
        args[2] = chunk.coerceIn(0, 15)
        for (i in 0 until 16) {
            val sample = if (i < samples16.size) samples16[i] else 0
            val biased = (sample.coerceIn(-8192, 8191) + 8192) and 0x3FFF
            args[3 + i * 2] = biased and 0x7F
            args[3 + i * 2 + 1] = (biased ushr 7) and 0x7F
        }
        return cmdFrame(CMD_V090, SUBOP_V090_VITALIS_WAVE, *args)
    }

    /** Op 118 (`0x76`, subop 5): Write 16 harmonic magnitudes (`0..127`) into Vitalis USR(slot+1). */
    fun vitalisWriteHarmChunk(slot: Int, frame: Int, chunk: Int, mags16: IntArray): ByteArray {
        val args = IntArray(3 + 16)
        args[0] = slot.coerceIn(0, 3)
        args[1] = frame.coerceIn(0, 7)
        args[2] = chunk.coerceIn(0, 3)
        for (i in 0 until 16) {
            val mag = if (i < mags16.size) mags16[i] else 0
            args[3 + i] = mag.coerceIn(0, 127)
        }
        return cmdFrame(CMD_V090, SUBOP_V090_VITALIS_HARM, *args)
    }

    /** Op 118 (`0x76`, subop 6): Trigger firmware Audio -> Wavetable extraction into USR(slot+1). */
    fun vitalisAudioToWt(slot: Int, mode: Int, act: Int = 0): ByteArray =
        cmdFrame(
            CMD_V090,
            SUBOP_V090_VITALIS_AUDIO_WT,
            slot.coerceIn(0, 3),
            mode.coerceIn(0, 2),
            act.coerceIn(0, 127),
        )

    // ---- Wave 2B Locked SysEx Protocol (ops 119..124)

    /** Op 119 (`0x77`): Query Vitalis Dual-Warp & Cubic Smooth for [trk]. */
    fun vitalisDualGet(trk: Int): ByteArray =
        cmdFrame(CMD_VITALIS_DUAL, 0, trk.coerceIn(0, 7), 0, 0, 0, 0)

    /** Op 119 (`0x77`): Set Vitalis Dual-Warp & Cubic Smooth (`[119, 1, trk, warpBMode, warpBAmt, smoothCubic, chainOrder]`). */
    fun vitalisDualSet(
        trk: Int,
        warpBMode: Int,
        warpBAmt: Int,
        smoothCubic: Boolean,
        chainOrder: Int,
    ): ByteArray = cmdFrame(
        CMD_VITALIS_DUAL,
        1,
        trk.coerceIn(0, 7),
        warpBMode.coerceIn(0, 15),
        warpBAmt.coerceIn(0, 100),
        if (smoothCubic) 1 else 0,
        chainOrder.coerceIn(0, 1),
    )

    /** Op 120 (`0x78`): Query LFO Chaos / Path 2D (`[120, 0, trk, lfoIdx, 0, 0, 0]`). */
    fun lfoChaosGet(trk: Int, lfoIdx: Int): ByteArray =
        cmdFrame(CMD_LFO_CHAOS, 0, trk.coerceIn(0, 7), lfoIdx.coerceIn(0, 1), 0, 0, 0)

    /** Op 120 (`0x78`, act=1): Set Path 2D node (`[120, 1, trk, lfoIdx, idx(0..15), x(0..100), y(0..100)]`). */
    fun lfoChaosSetNode(trk: Int, lfoIdx: Int, idx: Int, x: Int, y: Int): ByteArray =
        cmdFrame(
            CMD_LFO_CHAOS,
            1,
            trk.coerceIn(0, 7),
            lfoIdx.coerceIn(0, 1),
            idx.coerceIn(0, 15),
            x.coerceIn(0, 100),
            y.coerceIn(0, 100),
        )

    /** Op 120 (`0x78`, act=2): Select LFO Chaos / Path preset (`[120, 2, trk, lfoIdx, presetId, 0, 0]`). */
    fun lfoChaosSetPreset(trk: Int, lfoIdx: Int, presetId: Int): ByteArray =
        cmdFrame(CMD_LFO_CHAOS, 2, trk.coerceIn(0, 7), lfoIdx.coerceIn(0, 1), presetId.coerceIn(0, 15), 0, 0)

    /** Op 120 (`0x78`, act=3): Set LFO Chaos rate (`[120, 3, trk, lfoIdx, 0, rate(0..100), 0]`). */
    fun lfoChaosSetRate(trk: Int, lfoIdx: Int, rate: Int): ByteArray =
        cmdFrame(CMD_LFO_CHAOS, 3, trk.coerceIn(0, 7), lfoIdx.coerceIn(0, 1), 0, rate.coerceIn(0, 100), 0)

    /** Op 121 (`0x79`, act=0): Query DRAW FLT 16-Band EQ (`[121, 0, trk, 0, 50, 50]`). */
    fun drawFltGet(trk: Int): ByteArray =
        cmdFrame(CMD_DRAW_FLT, 0, trk.coerceIn(0, 7), 0, 50, 50)

    /** Op 121 (`0x79`, act=1): Set single DRAW FLT band (`[121, 1, trk, band(0..15), gainP50(0..100), q(0..100)]`). */
    fun drawFltSetBand(trk: Int, band: Int, gainP50: Int, q: Int): ByteArray =
        cmdFrame(
            CMD_DRAW_FLT,
            1,
            trk.coerceIn(0, 7),
            band.coerceIn(0, 15),
            gainP50.coerceIn(0, 100),
            q.coerceIn(0, 100),
        )

    /** Op 121 (`0x79`, act=2): Set all 16 DRAW FLT bands (`[121, 2, trk, on, g0, q, g0..g15]`). */
    fun drawFltSetAll16(trk: Int, gainsP50: IntArray, q: Int, on: Boolean = true): ByteArray {
        val clamped = IntArray(16) { i -> (if (i < gainsP50.size) gainsP50[i] else 50).coerceIn(0, 100) }
        val args = IntArray(5 + 16)
        args[0] = 2
        args[1] = trk.coerceIn(0, 7)
        args[2] = if (on) 1 else 0
        args[3] = clamped[0]
        args[4] = q.coerceIn(0, 100)
        for (i in 0 until 16) args[5 + i] = clamped[i]
        return cmdFrame(CMD_DRAW_FLT, *args)
    }

    /** Op 121 (`0x79`, act=3): Toggle DRAW FLT on/off (`[121, 3, trk, on(0/1), 50, q]`). */
    fun drawFltToggleOn(trk: Int, on: Boolean, q: Int = 50): ByteArray =
        cmdFrame(CMD_DRAW_FLT, 3, trk.coerceIn(0, 7), if (on) 1 else 0, 50, q.coerceIn(0, 100))

    /** Op 122 (`0x7A`, act=0): Query MB-SPLT + CONVL + NN-TUBE/NN-TAPE state (`[122, 0, trk, ...]`). */
    fun mbNeuralGet(trk: Int): ByteArray =
        cmdFrame(CMD_MB_NEURAL, 0, trk.coerceIn(0, 7), 0, 0, 0, 0, 0, 0, 0, 0)

    /** Op 122 (`0x7A`, act=1): Set MB-SPLT + CONVL + NN-TUBE/NN-TAPE (`[122, 1, trk, spltMode, spltFreq, loByp, convlIr, convlDamp, nnModel, nnDrive, nnBias]`). */
    fun mbNeuralSet(
        trk: Int,
        spltMode: Int,
        spltFreq: Int,
        loByp: Boolean,
        convlIr: Int,
        convlDamp: Int,
        nnModel: Int,
        nnDrive: Int,
        nnBias: Int,
    ): ByteArray = cmdFrame(
        CMD_MB_NEURAL,
        1,
        trk.coerceIn(0, 7),
        spltMode.coerceIn(0, 2),
        spltFreq.coerceIn(0, 127),
        if (loByp) 1 else 0,
        convlIr.coerceIn(0, 7),
        convlDamp.coerceIn(0, 100),
        nnModel.coerceIn(0, 4),
        nnDrive.coerceIn(0, 100),
        nnBias.coerceIn(0, 100),
    )

    /** Op 123 (`0x7B`, act=0): Query Scene Matrix (`[123, 0, 0, 0, 0]`). */
    fun sceneMatrixGet(): ByteArray = cmdFrame(CMD_SCENE_MATRIX, 0, 0, 0, 0)

    /** Op 123 (`0x7B`, act=1): Launch scene row (`[123, 1, scene(0..3), 0, 0]`). */
    fun sceneLaunch(scene: Int): ByteArray = cmdFrame(CMD_SCENE_MATRIX, 1, scene.coerceIn(0, 3), 0, 0)

    /** Op 123 (`0x7B`, act=2): Launch clip cell (`[123, 2, trk(0..7), col(0..3), 0]`). */
    fun clipLaunch(trk: Int, col: Int): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 2, trk.coerceIn(0, 7), col.coerceIn(0, 3), 0)

    /** Op 123 (`0x7B`, act=3): Set launch quantize (`[123, 3, 0, quant(0..3), 0]`). */
    fun sceneSetQuant(quant: Int): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 3, 0, quant.coerceIn(0, 3), 0)

    /** Op 123 (`0x7B`, act=4): Stop track in Scene Matrix (`[123, 4, trk(0..7), 0, 0]`). */
    fun sceneStopTrack(trk: Int): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 4, trk.coerceIn(0, 7), 0, 0)

    /** Op 123 (`0x7B`, act=5): Assign pattern slot to Scene Matrix cell (`[123, 5, trk(0..7), col, patSlot]`). */
    fun clipAssignPattern(trk: Int, col: Int, patSlot: Int): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 5, trk.coerceIn(0, 7), col.coerceIn(0, 3), patSlot.coerceIn(0, 127))

    /** Op 124 (`0x7C`, act=0): Query `#63 USER DSP` state (`[124, 0, trk, 0, 0, 0]`). */
    fun userDspGet(trk: Int): ByteArray =
        cmdFrame(CMD_USER_DSP, 0, trk.coerceIn(0, 7), 0, 0, 0)

    /** Op 124 (`0x7C`, act=1): Set User DSP parameter (`[124, 1, trk, paramIdx(0..7), val(0..127), mode(0/1)]`). */
    fun userDspSetParam(trk: Int, paramIdx: Int, val0127: Int, mode: Int): ByteArray =
        cmdFrame(CMD_USER_DSP, 1, trk.coerceIn(0, 7), paramIdx.coerceIn(0, 7), val0127.coerceIn(0, 127), mode.coerceIn(0, 1))

    /** Op 124 (`0x7C`, act=2): Set User DSP bypass (`[124, 2, trk, 0, bypass(0/1), mode(0/1)]`). */
    fun userDspSetBypass(trk: Int, bypass: Boolean, mode: Int): ByteArray =
        cmdFrame(CMD_USER_DSP, 2, trk.coerceIn(0, 7), 0, if (bypass) 1 else 0, mode.coerceIn(0, 1))

    /** Op 124 (`0x7C`, act=3): Set User DSP `.wasm` module hash (`[124, 3, trk, 0, hash7, mode(0/1)]`). */
    fun userDspSetHash(trk: Int, hash7: Int, mode: Int): ByteArray =
        cmdFrame(CMD_USER_DSP, 3, trk.coerceIn(0, 7), 0, hash7 and 0x7F, mode.coerceIn(0, 1))

    /** Op 106 (`0x6A`, sub=5): Query `#56 VA PRO` Tri-VCO state (`[106, 5, trk]`). */
    fun vaproTriVcoGet(trk: Int): ByteArray =
        cmdFrame(CMD_VAPRO, SUBOP_VAPRO_TRIVCO_GET, trk.coerceIn(0, 7))

    /**
     * Op 106 (`0x6A`, sub=4): Set `#56 VA PRO` Tri-VCO parameters
     * (`[106, 4, trk, vco2Shape, vco2Link, vco3Shape, vco3Semi+24, vco3Detune, vco3Level, noiseLevel, xmod, vco3Mode]`).
     */
    fun vaproTriVcoSet(
        trk: Int,
        vco2Shape: Int,
        vco2Link: Boolean,
        vco3Shape: Int,
        vco3Semi: Int,
        vco3Detune: Int,
        vco3Level: Int,
        noiseLevel: Int,
        xmod: Int,
        vco3Mode: Int,
    ): ByteArray = cmdFrame(
        CMD_VAPRO,
        SUBOP_VAPRO_TRIVCO_SET,
        trk.coerceIn(0, 7),
        vco2Shape.coerceIn(0, 127),
        if (vco2Link) 1 else 0,
        vco3Shape.coerceIn(0, 127),
        vco3Semi.coerceIn(-24, 24) + 24,
        vco3Detune.coerceIn(0, 127),
        vco3Level.coerceIn(0, 127),
        noiseLevel.coerceIn(0, 127),
        xmod.coerceIn(0, 127),
        vco3Mode.coerceIn(0, 2),
    )

    fun vaproTriVcoSet(trk: Int, state: VaproTriVcoUiState): ByteArray =
        vaproTriVcoSet(
            trk = trk,
            vco2Shape = state.vco2Shape,
            vco2Link = state.vco2Link,
            vco3Shape = state.vco3Shape,
            vco3Semi = state.vco3Semi,
            vco3Detune = state.vco3Detune,
            vco3Level = state.vco3Level,
            noiseLevel = state.noiseLevel,
            xmod = state.xmod,
            vco3Mode = state.vco3Mode,
        )

    // ---- v1.14 Standard MIDI File (.mid) Bidirectional Bridge (`ED_CRV op 125` / `0x7D`)

    /**
     * Packs [length] raw 8-bit bytes from [raw] starting at [offset] into 7-bit SysEx-safe bytes (`0..127`).
     * Each group of up to 7 raw bytes becomes 1 MSB-mask byte + up to 7 masked 7-bit data bytes.
     */
    fun pack7Bit(raw: ByteArray, offset: Int = 0, length: Int = raw.size - offset): IntArray {
        val safeOff = offset.coerceIn(0, raw.size)
        val safeLen = length.coerceIn(0, raw.size - safeOff)
        if (safeLen == 0) return IntArray(0)
        val groupCount = (safeLen + 6) / 7
        val out = IntArray(safeLen + groupCount)
        var inPos = 0
        var outPos = 0
        while (inPos < safeLen) {
            val count = minOf(7, safeLen - inPos)
            var msb = 0
            for (i in 0 until count) {
                if ((raw[safeOff + inPos + i].toInt() and 0x80) != 0) {
                    msb = msb or (1 shl i)
                }
            }
            out[outPos++] = msb
            for (i in 0 until count) {
                out[outPos++] = raw[safeOff + inPos + i].toInt() and 0x7F
            }
            inPos += count
        }
        return out
    }

    /**
     * Unpacks 7-bit SysEx-safe bytes produced by [pack7Bit] back into raw 8-bit bytes.
     * When [expectedRawLength] >= 0, stops cleanly at that exact byte count.
     */
    fun unpack7Bit(
        packed: ByteArray,
        offset: Int = 0,
        packedLength: Int = packed.size - offset,
        expectedRawLength: Int = -1,
    ): ByteArray {
        val safeOff = offset.coerceIn(0, packed.size)
        val safeLen = packedLength.coerceIn(0, packed.size - safeOff)
        if (safeLen < 2 || expectedRawLength == 0) return ByteArray(0)
        val out = java.io.ByteArrayOutputStream(if (expectedRawLength > 0) expectedRawLength else safeLen)
        var pos = safeOff
        val end = safeOff + safeLen
        while (pos + 1 < end && (expectedRawLength < 0 || out.size() < expectedRawLength)) {
            val msb = packed[pos++].toInt() and 0x7F
            val remPacked = end - pos
            val remRaw = if (expectedRawLength >= 0) expectedRawLength - out.size() else 7
            val count = minOf(7, remPacked, remRaw)
            for (i in 0 until count) {
                val lo = packed[pos++].toInt() and 0x7F
                val hi = if ((msb and (1 shl i)) != 0) 0x80 else 0
                out.write(lo or hi)
            }
        }
        return out.toByteArray()
    }

    /**
     * Op 125 (`0x7D`, sub=0): Apply uploaded `.mid` buffer or `/data/midi` temp file into workstation tracks.
     * Matches `editor_crv.c` `ed_crv_v114_op125` (`sub == 0`).
     */
    fun midiImportApply(
        srcMode: Int = MIDI_SRC_RX_BUF,
        strat: Int = MIDI_STRAT_AUTO,
        assignEngines: Boolean = true,
        quantDiv: Int = 2,
        splitLong: Boolean = true,
        targetTrack: Int = MIDI_TARGET_ACTIVE,
        clearUnused: Boolean = true,
    ): ByteArray {
        val safeTarget = if (targetTrack in 0..7) targetTrack else MIDI_TARGET_ACTIVE
        return cmdFrame(
            CMD_MIDI_FILE,
            SUBOP_MIDI_IMPORT_APPLY,
            srcMode.coerceIn(0, 2),
            strat.coerceIn(0, 3),
            if (assignEngines) 1 else 0,
            quantDiv.coerceIn(0, 3),
            if (splitLong) 1 else 0,
            safeTarget,
            if (clearUnused) 1 else 0,
        )
    }

    /**
     * Op 125 (`0x7D`, sub=1): Prepare active pattern (`scope=0`) or Song Chain (`scope=1`) `.mid` export
     * (`format=0` Type 0, `format=1` Type 1).
     */
    fun midiExportPrepare(
        scope: Int = 0,
        format: Int = 1,
        writeFs1: Boolean = false,
    ): ByteArray = cmdFrame(
        CMD_MIDI_FILE,
        SUBOP_MIDI_EXPORT_PREP,
        scope.coerceIn(0, 1),
        format.coerceIn(0, 1),
        if (writeFs1) 1 else 0,
    )

    /** Op 125 (`0x7D`, sub=2, dir=0): Request chunk of exported `.mid` starting at 21-bit [offset] (1..256 raw bytes). */
    fun midiReadChunk(offset: Int, maxRawBytes: Int = MIDI_CHUNK_RAW_BYTES): ByteArray {
        val safeOff = offset.coerceIn(0, 0x1F_FFFF)
        val safeReq = maxRawBytes.coerceIn(1, 256)
        return cmdFrame(
            CMD_MIDI_FILE,
            SUBOP_MIDI_CHUNK_XFER,
            MIDI_DIR_READ,
            (safeOff ushr 14) and 0x7F,
            (safeOff ushr 7) and 0x7F,
            safeOff and 0x7F,
            safeReq and 0x7F,
            (safeReq ushr 7) and 0x7F,
        )
    }

    /** Op 125 (`0x7D`, sub=2, dir=1): Upload one 7-bit packed `.mid` chunk with sequential 14-bit [seq]. */
    fun midiWriteChunk(
        seq: Int,
        rawBytes: ByteArray,
        rawOffset: Int = 0,
        rawLength: Int = rawBytes.size - rawOffset,
    ): ByteArray {
        val safeSeq = seq.coerceIn(0, 0x3FFF)
        val safeSrcOff = rawOffset.coerceIn(0, rawBytes.size)
        val safeLen = rawLength.coerceIn(0, minOf(256, rawBytes.size - safeSrcOff))
        val packed = pack7Bit(rawBytes, safeSrcOff, safeLen)
        val args = IntArray(6 + packed.size)
        args[0] = SUBOP_MIDI_CHUNK_XFER
        args[1] = MIDI_DIR_WRITE
        args[2] = safeSeq and 0x7F
        args[3] = (safeSeq ushr 7) and 0x7F
        args[4] = safeLen and 0x7F
        args[5] = (safeLen ushr 7) and 0x7F
        for (i in packed.indices) {
            args[6 + i] = packed[i]
        }
        return cmdFrame(CMD_MIDI_FILE, *args)
    }

    /** Builds the sequential `op 125 sub 2` write chunks (`seq = 0, 1, ...`) followed by `op 125 sub 0` apply frame. */
    fun midiUploadFrames(
        midBytes: ByteArray,
        srcMode: Int = MIDI_SRC_RX_BUF,
        strat: Int = MIDI_STRAT_AUTO,
        assignEngines: Boolean = true,
        quantDiv: Int = 2,
        splitLong: Boolean = true,
        targetTrack: Int = MIDI_TARGET_ACTIVE,
        clearUnused: Boolean = true,
        chunkSize: Int = MIDI_CHUNK_RAW_BYTES,
    ): List<ByteArray> {
        val safeChunk = chunkSize.coerceIn(16, 256)
        val frames = ArrayList<ByteArray>((midBytes.size / safeChunk) + 2)
        var off = 0
        var seq = 0
        while (off < midBytes.size) {
            val len = minOf(safeChunk, midBytes.size - off)
            frames.add(midiWriteChunk(seq, midBytes, off, len))
            off += len
            seq++
        }
        if (midBytes.isEmpty()) {
            frames.add(midiImportApply(srcMode = MIDI_SRC_RESET))
        } else {
            frames.add(
                midiImportApply(
                    srcMode = srcMode,
                    strat = strat,
                    assignEngines = assignEngines,
                    quantDiv = quantDiv,
                    splitLong = splitLong,
                    targetTrack = targetTrack,
                    clearUnused = clearUnused,
                )
            )
        }
        return frames
    }

    /** Op 125 (`0x7D`, sub=3, act=0): Query 16-channel GM Backing Bus configuration & active voice count. */
    fun midiGmQuery(): ByteArray =
        cmdFrame(CMD_MIDI_FILE, SUBOP_MIDI_GM_CONFIG, MIDI_GM_ACT_QUERY)

    /** Op 125 (`0x7D`, sub=3, act=1): Enable/disable GM Backing Bus and set backing master volume (`0..127`). */
    fun midiGmSetBus(enabled: Boolean, masterVol: Int = 100): ByteArray = cmdFrame(
        CMD_MIDI_FILE,
        SUBOP_MIDI_GM_CONFIG,
        MIDI_GM_ACT_SET_BUS,
        if (enabled) 1 else 0,
        masterVol.coerceIn(0, 127),
    )

    /** Op 125 (`0x7D`, sub=3, act=2): Configure per-channel mode (`0=BUS, 1..4=T1..T4, 5=MUTE, 6..9=T5..T8`), GM program, volume, pan (`-64..63`). */
    fun midiGmSetChannel(
        ch: Int,
        mode: Int,
        prog: Int = 0,
        vol: Int = 100,
        pan: Int = 0,
    ): ByteArray = cmdFrame(
        CMD_MIDI_FILE,
        SUBOP_MIDI_GM_CONFIG,
        MIDI_GM_ACT_SET_CH,
        ch.coerceIn(0, 15),
        mode.coerceIn(0, 9),
        prog.coerceIn(0, 127),
        vol.coerceIn(0, 127),
        pan.coerceIn(-64, 63) + 64,
    )

    /** Op 125 (`0x7D`, sub=3, act=3): Set 16-bit GM Backing Bus channel mute & solo bitmasks. */
    fun midiGmSetMuteSolo(muteMask: Int, soloMask: Int): ByteArray = cmdFrame(
        CMD_MIDI_FILE,
        SUBOP_MIDI_GM_CONFIG,
        MIDI_GM_ACT_SET_MUTE_SOLO,
        muteMask and 0x7F,
        (muteMask ushr 7) and 0x7F,
        (muteMask ushr 14) and 0x03,
        soloMask and 0x7F,
        (soloMask ushr 7) and 0x7F,
        (soloMask ushr 14) and 0x03,
    )

    /** Op 125 (`0x7D`, sub=3, act=4): Stop all sounding voices on the 16-channel GM Backing Bus. */
    fun midiGmAllNotesOff(): ByteArray =
        cmdFrame(CMD_MIDI_FILE, SUBOP_MIDI_GM_CONFIG, MIDI_GM_ACT_ALL_NOTES_OFF)

    /** Infers Vocoder modulator format code (`0=WAV, 1=MP3, 2=FLAC, 3=OGG`) from filename or MIME type. */
    fun inferVocoderAudioFormat(nameOrMime: String): Int {
        val s = nameOrMime.lowercase()
        return when {
            s.endsWith(".mp3") || s.contains("mpeg") || s.contains("mp3") -> VOC_FMT_MP3
            s.endsWith(".flac") || s.contains("flac") -> VOC_FMT_FLAC
            s.endsWith(".ogg") || s.endsWith(".oga") || s.endsWith(".opus") || s.contains("ogg") || s.contains("vorbis") -> VOC_FMT_OGG
            else -> VOC_FMT_WAV
        }
    }

    /** Canonical file extension for Vocoder format code (`0..3`). */
    fun vocoderExtensionForFormat(fmt: Int): String = when (fmt) {
        VOC_FMT_MP3 -> "mp3"
        VOC_FMT_FLAC -> "flac"
        VOC_FMT_OGG -> "ogg"
        else -> "wav"
    }

    /**
     * Op 126 (`0x7E`, sub=1): Notify firmware that a SAF modulator file was staged at `/data/vocoder/voc_mod.<ext>`
     * so the Vocoder `FILE` modulator deck loads it immediately (`[126, 1, trk, fmt, ...ascii7(relPath)]`).
     */
    fun vocoderLoadFile(
        trk: Int,
        relPath: String = "/data/vocoder/voc_mod.wav",
        fmt: Int = inferVocoderAudioFormat(relPath),
    ): ByteArray {
        val ascii = relPath.take(64).map { ch -> ch.code and 0x7F }
        val args = IntArray(3 + ascii.size)
        args[0] = SUBOP_VOCODER_LOAD_FILE
        args[1] = trk.coerceIn(0, 7)
        args[2] = fmt.coerceIn(VOC_FMT_WAV, VOC_FMT_OGG)
        for (i in ascii.indices) args[3 + i] = ascii[i]
        return cmdFrame(CMD_VOCODER, *args)
    }

    /** Op 126 (`0x7E`, sub=2): Notify firmware of Oboe live Vocoder Mic-In toggle (`[126, 2, trk, on(0/1)]`). */
    fun vocoderMicToggle(trk: Int, active: Boolean): ByteArray =
        cmdFrame(CMD_VOCODER, SUBOP_VOCODER_MIC_TOGGLE, trk.coerceIn(0, 7), if (active) 1 else 0)

    /** Global SysEx (`ED_SET = 3`, scope 1, id 14 = `G_ROUTE`): `0 = CH1-4`, `6 = ROUTE_MPE`. */
    fun setGlobalRoute(routeVal: Int): ByteArray {
        val u = (routeVal.coerceIn(0, 127) + 8192)
        return byteArrayOf(
            SYSEX_START,
            ID_NON_COMMERCIAL,
            HDR_F,
            HDR_L,
            0x03, // ED_SET
            0x01, // scope 1 (global song.g[])
            14,   // G_ROUTE
            (u and 0x7F).toByte(),
            ((u ushr 7) and 0x7F).toByte(),
            SYSEX_END,
        )
    }

    /** Op 51 (`0x33`, act=1): Configure MPE lower-zone base channel, bend range & target track (`[51, 1, trk, baseCh, bendSemi, mpeTrk, cc74Filt]`). */
    fun setMpeConfig(trk: Int = 0, baseCh: Int = 1, bendSemi: Int = 48, cc74Filt: Boolean = false): ByteArray =
        cmdFrame(
            0x33,
            1,
            trk.coerceIn(0, 7),
            baseCh.coerceIn(0, 15),
            bendSemi.coerceIn(1, 96),
            trk.coerceIn(0, 7),
            if (cc74Filt) 1 else 0,
        )

    /** Standard MIDI RPN 00 00 Pitch Bend Sensitivity frames (`CC 101=0, CC 100=0, CC 6=semi, CC 38=0`). */
    fun pitchBendRangeRpnFrames(channel: Int, semitones: Int): List<ByteArray> {
        val ch = channel.coerceIn(0, 15)
        val semi = semitones.coerceIn(1, 96)
        val status = (0xB0 or ch).toByte()
        return listOf(
            byteArrayOf(status, 101, 0),
            byteArrayOf(status, 100, 0),
            byteArrayOf(status, 6, semi.toByte()),
            byteArrayOf(status, 38, 0),
        )
    }

    /**
     * Op 122 (`0x7A`, act=2): Push Hexagon NPU / quantized timbre latent profile to `#67 NEURAL`
     * (`[122, 2, trk, styleId, nnModel, nnDrive, nnBias, tilt, formant, bright, warm, latent0..latent7]`).
     */
    fun neuralTimbreLatent(
        trk: Int,
        styleId: Int,
        nnModel: Int,
        nnDrive: Int,
        nnBias: Int,
        harmonicTilt: Int,
        formantShift: Int,
        brightness: Int,
        warmth: Int,
        latent8: List<Int>,
    ): ByteArray {
        val args = IntArray(18)
        args[0] = 2
        args[1] = trk.coerceIn(0, 7)
        args[2] = styleId.coerceIn(0, 127)
        args[3] = nnModel.coerceIn(0, 4)
        args[4] = nnDrive.coerceIn(0, 100)
        args[5] = nnBias.coerceIn(0, 100)
        args[6] = harmonicTilt.coerceIn(0, 127)
        args[7] = formantShift.coerceIn(0, 127)
        args[8] = brightness.coerceIn(0, 127)
        args[9] = warmth.coerceIn(0, 127)
        for (i in 0 until 8) {
            args[10 + i] = latent8.getOrElse(i) { 64 }.coerceIn(0, 127)
        }
        return cmdFrame(CMD_MB_NEURAL, *args)
    }

    /**
     * Op 127 (`0x7F`): Push Hexagon NPU `Neural-INR` 32-node wavetable & DDS modal gain to `#67 NEURAL`
     * (`[127, track, ddsModalGain, wt0..wt31]`, all 7-bit quantized `0..127` centered at `64`).
     */
    fun pushHexagonNeuralWt(
        track: Int,
        wt32: FloatArray,
        ddsModalGain: Int = 84,
    ): ByteArray {
        val args = IntArray(2 + 32)
        args[0] = track.coerceIn(0, 7)
        args[1] = ddsModalGain.coerceIn(0, 127)
        for (i in 0 until 32) {
            val v = if (i < wt32.size && wt32[i].isFinite()) wt32[i].coerceIn(-1f, 1f) else 0f
            args[2 + i] = (v * 63f + 64f).roundToInt().coerceIn(0, 127)
        }
        return cmdFrame(CMD_HEX_NEURAL_WT, *args)
    }

    /**
     * Logical Op 128 (`0x52` 7-bit safe `ED_CRV` op): Set oscillator visualizer mode (`0=WAVE`, `1=3D-WT`, `2=SPEC`, `3=XY`).
     */
    fun setOscViewMode(track: Int, mode: Int): ByteArray =
        cmdFrame(CMD_OSC_VIEW_MODE, track.coerceIn(0, 7), mode.coerceIn(0, 3))

    /** Standard editor track mix frame (`ED_TRACK_MIX = 0x1C`): set per-track level (`0..127`) & mute (`0/1`). */
    fun trackMixSet(track: Int, level: Int, mute: Boolean): ByteArray {
        val v14 = level.coerceIn(0, 127) + 8192
        return byteArrayOf(
            SYSEX_START,
            ID_NON_COMMERCIAL,
            HDR_F,
            HDR_L,
            0x1C, // ED_TRACK_MIX
            track.coerceIn(0, 7).toByte(),
            (v14 and 0x7F).toByte(),
            ((v14 ushr 7) and 0x7F).toByte(),
            if (mute) 1 else 0,
            SYSEX_END,
        )
    }

    /** ED_CRV op 86 sub 0 (`0x63 0x56 0x00`): set/clear factory/user preset favorite `[86, 0, eng, pre, mode(1=on,2=off)]`. */
    fun favoriteSet(engineId: Int, presetIndex: Int, on: Boolean): ByteArray =
        cmdFrame(
            CMD_FAV_SYNC,
            SUBOP_FAV_INTERNAL,
            engineId.coerceIn(0, 127),
            presetIndex.coerceIn(0, 127),
            if (on) 1 else 2,
        )

    /** Uppercase 32-bit FNV-1a hash matching firmware `fav_fnv1a_32()` / `ul_ext_fav_hash_of()`. */
    fun favFnv1a32(name: String): Long {
        var h = 0x811C9DC5L
        val upper = name.trim().uppercase()
        for (ch in upper) {
            h = (h xor (ch.code.toLong() and 0xFFL)) and 0xFFFFFFFFL
            h = (h * 0x01000193L) and 0xFFFFFFFFL
        }
        return if (h == 0L) 1L else h
    }

    /** ED_CRV op 86 sub 1 (`0x63 0x56 0x01`): set/clear external library preset favorite by uppercase FNV-1a hash. */
    fun favoriteSetExternal(name: String, on: Boolean): ByteArray {
        val h = favFnv1a32(name)
        return cmdFrame(
            CMD_FAV_SYNC,
            SUBOP_FAV_EXTERNAL_HASH,
            if (on) 1 else 2,
            (h and 0x7FL).toInt(),
            ((h ushr 7) and 0x7FL).toInt(),
            ((h ushr 14) and 0x7FL).toInt(),
            ((h ushr 21) and 0x7FL).toInt(),
            ((h ushr 28) and 0x0FL).toInt(),
        )
    }

    /** `ED_SET` (`0x03`) per-track parameter write (`scope=0`, 14-bit signed offset `+8192`). */
    fun trackParamSet(paramId: Int, value: Int): ByteArray {
        val v14 = value.coerceIn(-8192, 8191) + 8192
        return byteArrayOf(
            SYSEX_START,
            ID_NON_COMMERCIAL,
            HDR_F,
            HDR_L,
            ED_SET,
            SCOPE_TRACK.toByte(),
            (paramId and 0x7F).toByte(),
            (v14 and 0x7F).toByte(),
            ((v14 ushr 7) and 0x7F).toByte(),
            SYSEX_END,
        )
    }

    /** `ED_CRV op 87 ns=2 sub=2`: Select GEN LAB mode (`0..17`) and optional params `[p1, p2, p3, seed]`, building preview. */
    fun genLabSetMode(
        trk: Int,
        mode: Int,
        p1: Int? = null,
        p2: Int? = null,
        p3: Int? = null,
        seed: Int? = null,
    ): ByteArray {
        val t = trk.coerceIn(0, 7)
        val m = mode.coerceIn(0, 17)
        return if (p1 != null && p2 != null && p3 != null && seed != null) {
            cmdFrame(
                CMD_META_NLOCK,
                OP87_NS_GEN_LAB,
                2,
                t,
                m,
                p1.coerceIn(0, 127),
                p2.coerceIn(0, 127),
                p3.coerceIn(0, 127),
                seed.coerceIn(1, 127),
            )
        } else {
            cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 2, t, m)
        }
    }

    /** `ED_CRV op 87 ns=2 sub=3`: Print GEN LAB preview pattern into track [trk] step sequencer. */
    fun genLabPrintToStep(trk: Int): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 3, trk.coerceIn(0, 7))

    /** `ED_CRV op 87 ns=2 sub=4 act=0`: Toggle 16x16 Life 2D cell `(x, y)` (`0..15`) and refresh preview. */
    fun genLabLife2dToggle(trk: Int, x: Int, y: Int): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 4, trk.coerceIn(0, 7), 0, x.coerceIn(0, 15), y.coerceIn(0, 15))

    /** `ED_CRV op 87 ns=2 sub=4 act=1`: Advance Life 2D by 1 generation and refresh preview. */
    fun genLabLife2dStepGen(trk: Int): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 4, trk.coerceIn(0, 7), 1)

    /** `ED_CRV op 87 ns=2 sub=4 act=2`: Reset custom Life 2D grid back to preset seed. */
    fun genLabLife2dReset(trk: Int): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 4, trk.coerceIn(0, 7), 2)

    /** `ED_CRV op 87 ns=2 sub=5 act=0`: Evolve GENETIC population +1 generation. */
    fun genLabGeneticEvolve(trk: Int): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 5, trk.coerceIn(0, 7), 0)

    /** `ED_CRV op 87 ns=2 sub=5 act=1`: Toggle GENETIC step lock (`0..15`). */
    fun genLabGeneticToggleLock(trk: Int, step: Int): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 5, trk.coerceIn(0, 7), 1, step.coerceIn(0, 15))

    /** `ED_CRV op 87 ns=2 sub=5 act=2`: Set GENETIC individual [index] (`0..7`) rating (`0..100`). */
    fun genLabGeneticSetRating(trk: Int, index: Int, rating: Int): ByteArray =
        cmdFrame(CMD_META_NLOCK, OP87_NS_GEN_LAB, 5, trk.coerceIn(0, 7), 2, index.coerceIn(0, 7), rating.coerceIn(0, 100))

    /** `ED_CRV op 87 ns=2 sub=6`: Steer BOIDS (`modeSel=0`) or TONNETZ (`modeSel=1`) via XYZ coordinates. */
    fun genLabXyzSteer(trk: Int, modeSel: Int, x7: Int, y7: Int, z7: Int): ByteArray =
        cmdFrame(
            CMD_META_NLOCK,
            OP87_NS_GEN_LAB,
            6,
            trk.coerceIn(0, 7),
            modeSel.coerceIn(0, 1),
            x7.coerceIn(0, 127),
            y7.coerceIn(0, 127),
            z7.coerceIn(0, 127),
        )

    // ---- Lote 4 Studio Deck & Smart Tools SysEx (`op 70`, `op 75`, `op 88..92`)

    /** Op 88 (`0x58`, sub=0): Query global `PRESET FX` mode (`0=AUTHENTIC, 1=FULL, 2=DRY`). */
    fun presetFxGet(): ByteArray = cmdFrame(CMD_PRESET_FX, 0)

    /** Op 88 (`0x58`, sub=1): Set global `PRESET FX` mode (`0=AUTHENTIC, 1=FULL, 2=DRY`). */
    fun presetFxSet(mode: Int): ByteArray = cmdFrame(CMD_PRESET_FX, 1, mode.coerceIn(0, 2))

    /** Op 89 (`0x59`, sub=0): Query `#52 VOX PRO v2` state for track [trk] (`0..7`). */
    fun voxproGet(trk: Int): ByteArray = cmdFrame(CMD_VOXPRO_V2, 0, trk.coerceIn(0, 7))

    /** Op 89 (`0x59`, sub=1): Set single `#52 VOX PRO v2` field [fieldId] (`0..11`) to [value] (`0..127`). */
    fun voxproSetField(trk: Int, fieldId: Int, value: Int): ByteArray =
        cmdFrame(CMD_VOXPRO_V2, 1, trk.coerceIn(0, 7), fieldId.coerceIn(0, 11), value.coerceIn(0, 127))

    /** Op 89 (`0x59`, sub=2): Sync `#52 VOX PRO v2` state from built-in vocal preset [presetIdx]. */
    fun voxproSyncPreset(trk: Int, presetIdx: Int): ByteArray =
        cmdFrame(CMD_VOXPRO_V2, 2, trk.coerceIn(0, 7), presetIdx.coerceIn(0, 127))

    /** Op 90 (`0x5A`, sub=0): Query `#55 HYPER8 v2` dual filter & engine summary for [trk]. */
    fun hyper8V2Get(trk: Int): ByteArray = cmdFrame(CMD_HYPER8_V2, 0, trk.coerceIn(0, 7))

    /** Op 90 (`0x5A`, sub=1): Configure `#55 HYPER8 v2` Dual Voice Filter (`FLT1` + ZDF `FLT2` + routing). */
    fun hyper8V2SetDualFlt(
        trk: Int,
        fltMode: Int,
        fltCut: Int,
        fltRes: Int,
        fltEnv: Int,
        flt2Mode: Int,
        flt2Cut: Int,
        flt2Res: Int,
        flt2Drive: Int,
        flt2Env: Int,
        fltRoute: Int,
        fltMix: Int,
    ): ByteArray = cmdFrame(
        CMD_HYPER8_V2,
        1,
        trk.coerceIn(0, 7),
        fltMode.coerceIn(0, 11),
        fltCut.coerceIn(0, 127),
        fltRes.coerceIn(0, 127),
        fltEnv.coerceIn(0, 127),
        flt2Mode.coerceIn(0, 4),
        flt2Cut.coerceIn(0, 127),
        flt2Res.coerceIn(0, 127),
        flt2Drive.coerceIn(0, 127),
        flt2Env.coerceIn(0, 127),
        fltRoute.coerceIn(0, 3),
        fltMix.coerceIn(0, 127),
    )

    /** Op 90 (`0x5A`, sub=2): Configure one of 5 assignable `#55 HYPER8 v2` Group DAHDSRs (`grpIdx` 0..4). */
    fun hyper8V2SetGrpEnv(
        trk: Int,
        grpIdx: Int,
        delay: Int,
        atk: Int,
        hold: Int,
        dec: Int,
        sus: Int,
        rel: Int,
        amt: Int,
        dst: Int,
        velSens: Int,
    ): ByteArray = cmdFrame(
        CMD_HYPER8_V2,
        2,
        trk.coerceIn(0, 7),
        grpIdx.coerceIn(0, 4),
        delay.coerceIn(0, 127),
        atk.coerceIn(0, 127),
        hold.coerceIn(0, 127),
        dec.coerceIn(0, 127),
        sus.coerceIn(0, 127),
        rel.coerceIn(0, 127),
        amt.coerceIn(-64, 63) + 64,
        dst.coerceIn(0, 6),
        velSens.coerceIn(0, 127),
    )

    /** Op 90 (`0x5A`, sub=3): Configure `#55 HYPER8 v2` Polyphonic LFO (`lfoIdx` 0..2). */
    fun hyper8V2SetLfo(
        trk: Int,
        lfoIdx: Int,
        shape: Int,
        rate: Int,
        depth: Int,
        dst: Int,
        phaseMode: Int,
        fadeIn: Int,
    ): ByteArray = cmdFrame(
        CMD_HYPER8_V2,
        3,
        trk.coerceIn(0, 7),
        lfoIdx.coerceIn(0, 2),
        shape.coerceIn(0, 7),
        rate.coerceIn(0, 127),
        depth.coerceIn(-64, 63) + 64,
        dst.coerceIn(0, 7),
        if (phaseMode != 0) 1 else 0,
        fadeIn.coerceIn(0, 127),
    )

    /** Op 90 (`0x5A`, sub=3, idx=3): Set all 8 programmable Step-LFO levels (`-64..+63`) for `#55 HYPER8 v2`. */
    fun hyper8V2SetLfo3Steps(trk: Int, steps8: List<Int>): ByteArray {
        val args = IntArray(3 + 8)
        args[0] = 3
        args[1] = trk.coerceIn(0, 7)
        args[2] = 3
        for (i in 0 until 8) {
            args[3 + i] = steps8.getOrElse(i) { 0 }.coerceIn(-64, 63) + 64
        }
        return cmdFrame(CMD_HYPER8_V2, *args)
    }

    /** Op 90 (`0x5A`, sub=4): Set `#55 HYPER8 v2` per-op extended parameters (`wave`, `kbdScale`, `fbAmt`, `pan`). */
    fun hyper8V2SetOpExt(
        trk: Int,
        opIdx: Int,
        wave: Int,
        kbdScale: Int,
        fbAmt: Int,
        pan: Int,
    ): ByteArray = cmdFrame(
        CMD_HYPER8_V2,
        4,
        trk.coerceIn(0, 7),
        opIdx.coerceIn(0, 7),
        wave.coerceIn(0, 95),
        kbdScale.coerceIn(-64, 63) + 64,
        fbAmt.coerceIn(0, 127),
        pan.coerceIn(0, 127),
    )

    /** Op 75 (`0x4B`, act=2): Set `#55 HYPER8` operator core params (`wave`, `mode`, `coarse`, `level`). */
    fun hyper8SetOp(trk: Int, opIdx: Int, wave: Int, mode: Int, coarse: Int, level: Int): ByteArray =
        cmdFrame(
            CMD_HYPER8_OP75,
            2,
            trk.coerceIn(0, 7),
            opIdx.coerceIn(0, 7),
            wave.coerceIn(0, 95),
            mode.coerceIn(0, 6),
            coarse.coerceIn(0, 31),
            level.coerceIn(0, 127),
        )

    /** Op 91 (`0x5B`, sub=0): Query Smart `MUTATE` configuration & history for [trk]. */
    fun smartMutateGet(trk: Int): ByteArray = cmdFrame(CMD_SMART_MUTATE, 0, trk.coerceIn(0, 7))

    /** Op 93 (`0x5D`, sub=0): Query `#62 FAUNA v2` Bio-Lab configuration for [trk] (`0..7`). */
    fun faunaV2Get(trk: Int): ByteArray = cmdFrame(CMD_FAUNA_V2, 0, trk.coerceIn(0, 7))
    /** v5.24: Transport command (1=PLAY, 2=STOP, 3=RESTART, 4=PAUSE, 5=RESUME). */
    fun encodeV524Transport(cmd: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 0, cmd.coerceIn(1, 5))

    /** v5.24 sub 4: Live Bytebeat math expression push [94, 4, len, ascii...] (<= 95 chars). */
    fun encodeV524BytebeatExpr(expr: String): ByteArray {
        val clean = expr.trim().take(95).toByteArray(Charsets.US_ASCII)
        val out = ByteArray(clean.size + 2)
        out[0] = 4.toByte()
        out[1] = clean.size.toByte()
        for (i in clean.indices) out[2 + i] = (clean[i].toInt() and 0x7F).toByte()
        return cmdFrame(CMD_V524_CTRL, *out.map { it.toInt() and 0x7F }.toIntArray())
    }
    /** v5.26: Load staged neural `tts_slot.wav` into #54 LYRIC-VOX PSOLA buffer (`ED_CRV op 74 act=2`). */
    fun encodeV526TtsVoxLoadWav(trk: Int = 0): ByteArray =
        cmdFrame(74.toByte(), 2, trk.coerceIn(0, 7))
    /** v5.30: Push text directly to #54 LYRIC-VOX real-time HNM-6F DDSP engine (`ED_CRV op 74 act=1`). */
    fun encodeV526TtsVoxSetText(
        trk: Int = 0,
        lang: Int = 0,
        advMode: Int = 3,
        speed: Int = 60,
        text: String,
    ): ByteArray {
        val raw = text.trim().uppercase().take(60).toByteArray(Charsets.US_ASCII)
        val args = IntArray(6 + raw.size)
        args[0] = 1
        args[1] = trk.coerceIn(0, 7)
        args[2] = lang.coerceIn(0, 1)
        args[3] = advMode.coerceIn(0, 4)
        args[4] = speed.coerceIn(0, 127)
        args[5] = raw.size
        for (i in raw.indices) {
            val b = raw[i].toInt() and 0x7F
            args[6 + i] = if (b in 0x20..0x7E) b else 0x20
        }
        return cmdFrame(74.toByte(), *args)
    }
    /** v5.26: Internal Resampling / Audio Looper (`ED_CRV op 95`): sub 0=get, 1=arm, 2=stop+commit, 3=cancel, 4=route. */
    fun encodeV526Resample(sub: Int, bars: Int = 4, slot: Int = 0, dest: Int = 0): ByteArray = when (sub) {
        1 -> cmdFrame(95.toByte(), 1, bars.coerceIn(2, 8), slot.coerceIn(0, 3), dest.coerceIn(0, 1))
        4 -> cmdFrame(95.toByte(), 4, slot.coerceIn(0, 3), dest.coerceIn(0, 1))
        else -> cmdFrame(95.toByte(), sub.coerceIn(0, 4))
    }
    /** v5.26: Continuous Full-Scene Morphing A<->B (`ED_CRV op 123 act 6..10`). */
    fun sceneMorphCapture(slot: Int): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 6, slot.coerceIn(0, 3))
    fun sceneMorphSet(slotA: Int, slotB: Int, pos7: Int, enabled: Boolean): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 7, slotA.coerceIn(0, 3), slotB.coerceIn(0, 3), pos7.coerceIn(0, 127), if (enabled) 1 else 0)
    fun sceneMorphQuery(): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 8)
    fun sceneMorphBake(): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 9)
    fun sceneMorphBindXyz(trk: Int, amt: Int = 100): ByteArray =
        cmdFrame(CMD_SCENE_MATRIX, 10, trk.coerceIn(0, 7), amt.coerceIn(0, 100))
    /** v5.24: Global Mod Wheel range (0..200%, encoded as pct/2 in 0..100). */
    fun encodeV524MwRangeSet(pct: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 1, 1, (pct.coerceIn(0, 200) / 2))
    /** v5.24: SMAT 40 per-slot key-range gating (6-st semi-octave steps). */
    fun encodeV524SmatKeyRange(trk: Int, slot: Int, lo: Int, hi: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 2, trk.coerceIn(0, 7), slot.coerceIn(0, 39), lo.coerceIn(0, 127), hi.coerceIn(0, 127))
    /** v5.24: PARTS DIVIDE zone (3..8 zones). */
    fun encodeV524PartsDivide(trk: Int, lo: Int, hi: Int, octOffset: Int = 0): ByteArray =
        cmdFrame(CMD_V524_CTRL, 3, trk.coerceIn(0, 7), lo.coerceIn(0, 127), hi.coerceIn(0, 127), (octOffset + 64).coerceIn(0, 127))
    /** v5.25 sub 5: Query active Bytebeat expression [94, 5]. */
    fun encodeV525GetBytebeatExpr(): ByteArray = cmdFrame(CMD_V524_CTRL, 5)
    /** v5.25/v5.40 sub 6: Built-in 32..128-step SEQ phrase [94, 6, trk, phraseIdx, mode(0=LOAD,1=PREVIEW,2=STOP)]. */
    fun encodeV525LoadSeqPhrase(trk: Int, phraseIdx: Int, mode: Int = 0): ByteArray =
        if (mode == 0) cmdFrame(CMD_V524_CTRL, 6, trk.coerceIn(0, 7), phraseIdx.coerceIn(0, 71))
        else cmdFrame(CMD_V524_CTRL, 6, trk.coerceIn(0, 7), phraseIdx.coerceIn(0, 71), mode.coerceIn(0, 2))
    fun encodeV540PreviewSeqPhrase(trk: Int, phraseIdx: Int): ByteArray =
        encodeV525LoadSeqPhrase(trk, phraseIdx, mode = 1)
    fun encodeV540StopPhrasePreview(trk: Int): ByteArray =
        encodeV525LoadSeqPhrase(trk, 0, mode = 2)
    /** v5.45 sub 6 mode=3: Save track [trk]'s current STEP sequence as a custom USR phrase in `/data/phrases/`. */
    fun encodeV545SaveUsrPhrase(trk: Int, name: String = ""): ByteArray {
        val clean = name.trim().take(20).map { ch -> (ch.code and 0x7F).coerceIn(32, 126) }
        val args = IntArray(4 + clean.size)
        args[0] = 6; args[1] = trk.coerceIn(0, 7); args[2] = 0; args[3] = 3
        clean.forEachIndexed { idx, b -> args[4 + idx] = b }
        return cmdFrame(CMD_V524_CTRL, *args)
    }
    /** v5.45 op 94 sub 30 cmd 9: Clear single track [trk] STEP sequence (preserving sound/engine/FX). */
    fun seqClearTrack(trk: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 30, 9, trk.coerceIn(0, 7))
    /** v5.45 op 94 sub 30 cmd 9 scope=127: Clear ALL tracks T1..T8 STEP sequences (preserving sounds/engines/FX). */
    fun seqClearAll(): ByteArray = cmdFrame(CMD_V524_CTRL, 30, 9, 127)

    // --- v5.36 Collision-Free SysEx Encoders (ED_CRV op 94 sub 36..43) ---
    fun fxRackSetIns(slot: Int, trk: Int, typeId: Int, a: Int, b: Int, c: Int, mix: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 36, slot.coerceIn(1, 3), trk.coerceIn(0, 7), typeId.coerceIn(0, 61), a.coerceIn(0, 127), b.coerceIn(0, 127), c.coerceIn(0, 127), mix.coerceIn(0, 127))

    /** v5.52 ED_CRV op 112 sub 13: Live #61 DYNEQ 8-band GR, #60 DISPR state, and 4x FIR True-Peak / LUFS M / GR. */
    fun queryFxMasterTelem(trk: Int, slot: Int = 0): ByteArray =
        cmdFrame(CMD_P, 13, trk.coerceIn(0, 7), slot.coerceIn(0, 2))

    /** v5.52 ED_CRV op 112 sub 14 act 0: Jump directly to any Core 800x600 LCD page index. */
    fun jumpToCorePage(pageIdx: Int): ByteArray {
        val p = pageIdx.coerceIn(0, 255)
        return cmdFrame(CMD_P, 14, 0, p and 0x7F, (p shr 7) and 1)
    }

    /** v5.52 ED_CRV op 112 sub 14 act 1: List visible Core pages (fam=127 for ALL families). */
    fun listVisibleCorePages(trk: Int, fam: Int = 127): ByteArray =
        cmdFrame(CMD_P, 14, 1, trk.coerceIn(0, 7), fam.coerceIn(0, 127))

    /** v5.53 ED_CRV op 112 sub 15: Query live Performance Quad (BPM, CUTOFF, RESO, mod deltas, lock). */
    fun perfQuadQuery(): ByteArray =
        cmdFrame(CMD_P, 15, 0, 64)

    /** v5.53 ED_CRV op 112 sub 15: Relative adjust (1=BPM, 2=CUTOFF, 3=RESO), delta clamped [-63..+63]. */
    fun perfQuadAdjust(act: Int, delta: Int): ByteArray =
        cmdFrame(CMD_P, 15, act.coerceIn(1, 3), (delta.coerceIn(-63, 63) + 64))

    fun perfQuadBpmDelta(delta: Int): ByteArray = perfQuadAdjust(1, delta)
    fun perfQuadCutoffDelta(delta: Int): ByteArray = perfQuadAdjust(2, delta)
    fun perfQuadResoDelta(delta: Int): ByteArray = perfQuadAdjust(3, delta)

    fun fxRackSetRoute(trk: Int, topo: Int, splitIdx: Int, sendPre: Int, dlyToRev: Int, choToDly: Int, masterWidth: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 36, 4, trk.coerceIn(0, 7), topo.coerceIn(0, 3), splitIdx.coerceIn(0, 127), sendPre.coerceIn(0, 7), dlyToRev.coerceIn(0, 127), choToDly.coerceIn(0, 127), masterWidth.coerceIn(0, 127))

    fun globalFxSet(rtype: Int, rsize: Int, rdamp: Int, dtime: Int, dfdbk: Int, drlvl: Int, drrev: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 37, 1, rtype.coerceIn(0, 16), rsize.coerceIn(0, 127), rdamp.coerceIn(0, 127), dtime.coerceIn(0, 9), dfdbk.coerceIn(0, 127), drlvl.coerceIn(0, 5), drrev.coerceIn(0, 127))

    fun envProSet(trk: Int, envIdx: Int, delayMs: Int, holdMs: Int, curve: Int, velToAtk: Int, keyToDec: Int, relTrig: Boolean): ByteArray =
        cmdFrame(CMD_V524_CTRL, 38, 1, trk.coerceIn(0, 7), envIdx.coerceIn(0, 1), delayMs.coerceIn(0, 127), holdMs.coerceIn(0, 127), curve.coerceIn(0, 4), (velToAtk + 64).coerceIn(0, 127), (keyToDec + 64).coerceIn(0, 127), if (relTrig) 1 else 0)

    fun envFollowerProSet(trk: Int, src: Int, atk: Int, rel: Int, gain: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 38, 2, trk.coerceIn(0, 7), src.coerceIn(0, 9), atk.coerceIn(0, 127), rel.coerceIn(0, 127), gain.coerceIn(0, 127))

    fun msegProSet(trk: Int, mode: Int, rate: Int, syncDiv: Int, loopEnd: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 39, 1, trk.coerceIn(0, 7), mode.coerceIn(0, 3), rate.coerceIn(0, 127), syncDiv.coerceIn(0, 8), loopEnd.coerceIn(1, 7))

    fun lfoProSet(trk: Int, lfoIdx: Int, polyMode: Boolean, oneshot: Boolean, delayMs: Int, dotted: Int, wave: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 40, 1, trk.coerceIn(0, 7), lfoIdx.coerceIn(0, 1), if (polyMode) 1 else 0, if (oneshot) 1 else 0, delayMs.coerceIn(0, 127), dotted.coerceIn(0, 3), wave.coerceIn(0, 10))

    fun smatSlotExtSet(trk: Int, slot: Int, ctrlSrc: Int, ctrlAmt: Int, viaSrc: Int, keyLo: Int, keyHi: Int, slew: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 41, 1, trk.coerceIn(0, 7), slot.coerceIn(0, 39), ctrlSrc.coerceIn(0, 127), (ctrlAmt + 64).coerceIn(0, 127), viaSrc.coerceIn(0, 127), keyLo.coerceIn(0, 127), keyHi.coerceIn(0, 127), slew.coerceIn(0, 127))

    fun arpPro536Set(trk: Int, mode: Int, rate: Int, oct: Int, gate: Int, velContour: Int, clkSync: Int, legato: Boolean): ByteArray =
        cmdFrame(CMD_V524_CTRL, 42, 1, trk.coerceIn(0, 7), mode.coerceIn(0, 29), rate.coerceIn(0, 9), oct.coerceIn(1, 4), gate.coerceIn(1, 127), velContour.coerceIn(0, 5), clkSync.coerceIn(0, 2), if (legato) 1 else 0)

    fun arpSnapSave(trk: Int, slot: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 42, 2, trk.coerceIn(0, 7), slot.coerceIn(0, 7))

    fun arpSnapRecall(trk: Int, slot: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 42, 3, trk.coerceIn(0, 7), slot.coerceIn(0, 7))

    fun arpLaneStepSet(trk: Int, step: Int, gate: Int, accent: Boolean, octOff: Int, ratch: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 42, 4, trk.coerceIn(0, 7), step.coerceIn(0, 15), gate.coerceIn(0, 127), if (accent) 1 else 0, (octOff + 2).coerceIn(0, 4), ratch.coerceIn(1, 4))

    fun fxPadExtTrigger(padId: Int, down: Boolean): ByteArray =
        cmdFrame(CMD_V524_CTRL, 43, if (down) 1 else 2, padId.coerceIn(0, 26))

    /** v5.37 ED_CRV op 94 sub 44: Keyboard-Free SEQ UTIL (CLR/CPY/PST/SHF/REV/x2/÷2/LANE/UNDO). */
    fun seqUtil(trk: Int, act: Int, arg0: Int = 0, arg1: Int = 0): ByteArray =
        cmdFrame(CMD_V524_CTRL, 44, trk.coerceIn(0, 7), act.coerceIn(0, 20), arg0.coerceIn(0, 127), arg1.coerceIn(0, 127))

    fun seqUtilStep(trk: Int, act: Int, absStep: Int): ByteArray {
        val s = absStep.coerceIn(0, 1023)
        return seqUtil(trk, act, s and 0x7F, (s ushr 7) and 0x07)
    }
    /** v5.25 sub 7: GET ATTRACTOR CHAOS MOD [94, 7, trk]. */
    fun encodeV525AttrChaosModGet(trk: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 7, trk.coerceIn(0, 7))
    /** v5.25 sub 7: SET ATTRACTOR CHAOS MOD [94, 7, trk, depth, rate, pit, flt, fld, amp, pan, sub]. */
    fun encodeV525AttrChaosModSet(
        trk: Int,
        depth: Int,
        rate: Int,
        pit: Int,
        flt: Int,
        fld: Int,
        amp: Int,
        pan: Int,
        sub: Int,
    ): ByteArray = cmdFrame(
        CMD_V524_CTRL, 7, trk.coerceIn(0, 7),
        depth.coerceIn(0, 127), rate.coerceIn(0, 127), pit.coerceIn(0, 127), flt.coerceIn(0, 127),
        fld.coerceIn(0, 127), amp.coerceIn(0, 127), pan.coerceIn(0, 127), sub.coerceIn(0, 127),
    )
    /** v5.27 sub 14: JIANT-BYTE Bytebeat VM get config [94, 14, 0]. */
    fun encodeV527BytebeatCfgGet(): ByteArray = cmdFrame(CMD_V524_CTRL, 14, 0)
    /** v5.27 sub 14: JIANT-BYTE Bytebeat VM set config [94, 14, 1, outMode(0..2), clkMode(0..3), chaos(0..127)]. */
    fun encodeV527BytebeatCfgSet(outMode: Int, clkMode: Int, chaos: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 14, 1, outMode.coerceIn(0, 2), clkMode.coerceIn(0, 3), chaos.coerceIn(0, 127))
    /** v5.27 sub 14: JIANT-BYTE deterministic expression generator [94, 14, 2, seedLo7, seedHi7]. */
    fun encodeV527BytebeatGenerate(seed: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 14, 2, seed and 0x7F, (seed ushr 7) and 0x7F)
    /** v5.27 sub 14: JIANT-BYTE mutate active expression [94, 14, 3, seedLo7, seedHi7]. */
    fun encodeV527BytebeatMutate(seed: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 14, 3, seed and 0x7F, (seed ushr 7) and 0x7F)
    /** v5.27/v5.30 sub 9..13, 17, 18: #88 MODULAR-X Patchbay & IT_FFB914 914FB remote control. */
    fun encodeV527ModxGetCords(trk: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 9, trk.coerceIn(0, 7))
    fun encodeV527ModxSetCord(trk: Int, slot: Int, src: Int, dst: Int, amt: Int, scene: Int = 0): ByteArray =
        cmdFrame(
            CMD_V524_CTRL,
            10,
            trk.coerceIn(0, 7),
            slot.coerceIn(0, 15),
            src.coerceIn(0, 15),
            dst.coerceIn(0, 15),
            ((amt.coerceIn(-100, 100) + 100) / 2),
            scene.coerceIn(0, 2),
        )
    fun encodeV527ModxClearCords(trk: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 11, trk.coerceIn(0, 7))
    fun encodeV527ModxApplyPresetCords(trk: Int, presetIdx: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 12, trk.coerceIn(0, 7), presetIdx.coerceIn(0, 127))
    fun encodeV530ModxGetCfg(trk: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 13, trk.coerceIn(0, 7))
    fun encodeV527ModxSetCfg(trk: Int, v1o: Int, v2o: Int, v3o: Int, svfMode: Int, shRate: Int, lfo2Rate: Int, env2Dec: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 13, trk.coerceIn(0, 7), v1o.coerceIn(0, 4), v2o.coerceIn(0, 4), v3o.coerceIn(0, 4), svfMode.coerceIn(0, 5), shRate.coerceIn(0, 127), lfo2Rate.coerceIn(0, 127), env2Dec.coerceIn(0, 127))
    /** v5.30 extended 7-bit-safe MODULAR-X cfg set with dedicated hi_bits byte. */
    fun encodeV530ModxSetCfgExt(cfg: ModxCfgUiState): ByteArray {
        val hi = (((cfg.svfMode ushr 7) and 1) shl 0) or
            (((cfg.cp3Drive ushr 7) and 1) shl 1) or
            (((cfg.vcoCfg ushr 7) and 1) shl 2) or
            (((cfg.slopeCfg ushr 7) and 1) shl 3) or
            (((cfg.rungCfg ushr 7) and 1) shl 4) or
            (((cfg.seq960Cfg ushr 7) and 1) shl 5) or
            (((cfg.seq960Skip ushr 7) and 1) shl 6)
        return cmdFrame(
            CMD_V524_CTRL, 13,
            cfg.trk.coerceIn(0, 7),
            cfg.vco1Oct.coerceIn(0, 4),
            cfg.vco2Oct.coerceIn(0, 4),
            cfg.vco3Oct.coerceIn(0, 4),
            cfg.svfMode and 0x7F,
            cfg.shRate.coerceIn(0, 127),
            cfg.lfo2Rate.coerceIn(0, 127),
            cfg.env2Dec.coerceIn(0, 127),
            cfg.cp3Drive and 0x7F,
            cfg.vcoCfg and 0x7F,
            cfg.slopeCfg and 0x7F,
            cfg.rungCfg and 0x7F,
            cfg.seq960Cfg and 0x7F,
            cfg.seq960Skip and 0x7F,
            hi and 0x7F,
        )
    }
    /** v5.30 sub 18: #88 MODULAR-X deterministic DICE PATCH mutator. */
    fun encodeV530ModxMutate(trk: Int, seed: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 18, trk.coerceIn(0, 7), seed and 0x7F, (seed ushr 7) and 0x7F)
    /** v5.30 sub 17: Moog 914 Fixed Filter Bank (`IT_FFB914` #54) 14-band custom control. */
    fun encodeV530Ffb914Get(trk: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 17, 0, trk.coerceIn(0, 7))
    fun encodeV530Ffb914SetBand(trk: Int, band: Int, value: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 17, 1, trk.coerceIn(0, 7), band.coerceIn(0, 13), value.coerceIn(0, 127))
    fun encodeV530Ffb914Reset(trk: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 17, 3, trk.coerceIn(0, 7))
    /** v5.27 sub 8: 8-channel Mixer bulk get/set. */
    fun encodeV527MixerGet(): ByteArray = cmdFrame(CMD_V524_CTRL, 8, 0)
    fun encodeV527MixerSet(trk: Int, lvl: Int, pan: Int, mute: Boolean, cho: Int, dly: Int, rev: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 8, 1, trk.coerceIn(0, 7), lvl.coerceIn(0, 127), pan.coerceIn(0, 127), if (mute) 1 else 0, cho.coerceIn(0, 127), dly.coerceIn(0, 127), rev.coerceIn(0, 127))
    /** v5.27 op 58 act=2/3/4: 16-step Motion Lane bulk read/write/clear. */
    fun encodeV527MotionLaneRead(trk: Int, lane: Int, baseStep: Int = 0): ByteArray =
        cmdFrame(58, 2, trk.coerceIn(0, 7), lane.coerceIn(0, 3), baseStep and 0x7F, (baseStep ushr 7) and 0x7F)
    fun encodeV527MotionLaneWrite(trk: Int, lane: Int, values: IntArray, baseStep: Int = 0): ByteArray {
        val hasBase = baseStep > 0
        val args = IntArray(if (hasBase) 21 else 19)
        args[0] = 3; args[1] = trk.coerceIn(0, 7); args[2] = lane.coerceIn(0, 3)
        for (i in 0 until 16) {
            val v = if (i < values.size) values[i].coerceIn(-100, 100) else 0
            args[3 + i] = ((v + 100) / 2).coerceIn(0, 100)
        }
        if (hasBase) {
            val b = baseStep.coerceIn(0, 1023)
            args[19] = b and 0x7F
            args[20] = (b ushr 7) and 0x7F
        }
        return cmdFrame(58.toByte(), *args)
    }
    fun encodeV527MotionLaneClear(trk: Int, lane: Int, baseStep: Int = -1): ByteArray =
        if (baseStep >= 0) {
            val b = baseStep.coerceIn(0, 1023)
            cmdFrame(58, 4, trk.coerceIn(0, 7), lane.coerceIn(0, 3), b and 0x7F, (b ushr 7) and 0x7F)
        } else {
            cmdFrame(58, 4, trk.coerceIn(0, 7), lane.coerceIn(0, 3))
        }
    /** v5.27 op 66 act=3/4/5 & op 67 act=2: Sample waveform peaks, SFZ keyzones & 14-bit loop handles. */
    fun encodeV527SamplePeaksGet(slot: Int): ByteArray = cmdFrame(66, 3, slot.coerceIn(0, 3))
    fun encodeV527SampleKeyzoneSet(zone: Int, loKey: Int, hiKey: Int, rootKey: Int): ByteArray =
        cmdFrame(66, 5, zone.coerceIn(0, 15), 0, loKey.coerceIn(0, 127), hiKey.coerceIn(0, 127), rootKey.coerceIn(0, 127))
    fun encodeV527SampleLoopSet14(slot: Int, loopStart14: Int, loopEnd14: Int): ByteArray {
        val ls = loopStart14.coerceIn(0, 16383)
        val le = loopEnd14.coerceIn(0, 16383)
        return cmdFrame(67, 2, slot.coerceIn(0, 3), ls and 0x7F, (ls ushr 7) and 0x7F, le and 0x7F, (le ushr 7) and 0x7F)
    }
    /** v5.27 op 62 act=1: XYZ Touch Matrix destination mapping & slew. */
    fun xyzQuerySchema(trk: Int): ByteArray = cmdFrame(62, 2, trk.coerceIn(0, 7))
    fun xyzAutoApply(trk: Int): ByteArray = cmdFrame(62, 3, trk.coerceIn(0, 7))

    fun encodeV527XyzMap(
        trk: Int, xOff: Int, yOff: Int, z: Int, hold: Boolean,
        xDst: Int, xAmt: Int, yDst: Int, yAmt: Int, zDst: Int, zAmt: Int, slew: Int,
    ): ByteArray = cmdFrame(
        62, 1, trk.coerceIn(0, 7),
        (xOff + 64).coerceIn(0, 127), (yOff + 64).coerceIn(0, 127), z.coerceIn(0, 127), if (hold) 1 else 0,
        xDst.coerceIn(0, 127), kotlin.math.abs(xAmt).coerceIn(0, 100), if (xAmt < 0) 1 else 0,
        yDst.coerceIn(0, 127), kotlin.math.abs(yAmt).coerceIn(0, 100), if (yAmt < 0) 1 else 0,
        zDst.coerceIn(0, 127), kotlin.math.abs(zAmt).coerceIn(0, 100), if (zAmt < 0) 1 else 0,
        slew.coerceIn(0, 100),
    )

    /** Op 93 (`0x5D`, sub=1): Set single `#62 FAUNA v2` key (`0..10`) to [value] (`0..127`). */
    fun faunaV2SetKey(trk: Int, key: Int, value: Int): ByteArray =
        cmdFrame(CMD_FAUNA_V2, 1, trk.coerceIn(0, 7), key.coerceIn(0, 10), value.coerceIn(0, 127))

    /** Op 93 (`0x5D`, sub=2): Push complete `#62 FAUNA v2` Bio-Lab state for [trk]. */
    fun faunaV2SetAll(trk: Int, state: FaunaV2UiState): ByteArray = cmdFrame(
        CMD_FAUNA_V2,
        2,
        trk.coerceIn(0, 7),
        if (state.active) 1 else 0,
        state.speciesB.coerceIn(0, 36),
        state.hybridMorph.coerceIn(0, 127),
        state.subharm.coerceIn(0, 127),
        state.chaos.coerceIn(0, 127),
        state.breathFire.coerceIn(0, 127),
        state.clickRattle.coerceIn(0, 127),
        state.phraseShape.coerceIn(0, 127),
        state.tractSize.coerceIn(0, 127),
        state.formantQ.coerceIn(0, 127),
        state.stereoW.coerceIn(0, 127),
    )

    /** Op 91 (`0x5B`, sub=1): Configure Smart `MUTATE` bitmask (`0..255`), intensity (`5..100%`), guardrails (`0..7`). */
    fun smartMutateSet(trk: Int, groupMask: Int, intensityPct: Int, guardFlags: Int): ByteArray {
        val m = groupMask and 0xFF
        return cmdFrame(
            CMD_SMART_MUTATE,
            1,
            trk.coerceIn(0, 7),
            m and 0x7F,
            (m ushr 7) and 0x01,
            intensityPct.coerceIn(5, 100),
            guardFlags and 0x07,
        )
    }

    /** Op 91 (`0x5B`, sub=2): Execute Smart `MUTATE` immediately (using stored config or optional inline overrides). */
    fun smartMutateNow(
        trk: Int,
        groupMask: Int? = null,
        intensityPct: Int? = null,
        guardFlags: Int? = null,
    ): ByteArray {
        val t = trk.coerceIn(0, 7)
        return if (groupMask != null && intensityPct != null && guardFlags != null) {
            val m = groupMask and 0xFF
            cmdFrame(
                CMD_SMART_MUTATE,
                2,
                t,
                m and 0x7F,
                (m ushr 7) and 0x01,
                intensityPct.coerceIn(5, 100),
                guardFlags and 0x07,
            )
        } else {
            cmdFrame(CMD_SMART_MUTATE, 2, t)
        }
    }

    /** Op 91 (`0x5B`, sub=3): Undo last Smart `MUTATE` on [trk]. */
    fun smartMutateUndo(trk: Int): ByteArray = cmdFrame(CMD_SMART_MUTATE, 3, trk.coerceIn(0, 7))

    /** Op 91 (`0x5B`, sub=4): Toggle Smart `MUTATE` A/B comparison on [trk]. */
    fun smartMutateAbToggle(trk: Int): ByteArray = cmdFrame(CMD_SMART_MUTATE, 4, trk.coerceIn(0, 7))

    /** Op 91 (`0x5B`, sub=5): Revert [trk] back to pre-mutation original sound. */
    fun smartMutateRevert(trk: Int): ByteArray = cmdFrame(CMD_SMART_MUTATE, 5, trk.coerceIn(0, 7))

    /** Op 91 (`0x5B`, sub=6): Prototype Genopatch Evolver — target(0..4), atonality(0..100%), branch(0..7). */
    fun smartMutateGenopatch(
        trk: Int,
        targetMode: Int,
        atonalityPct: Int,
        branchIdx: Int,
    ): ByteArray = cmdFrame(
        CMD_SMART_MUTATE,
        6,
        trk.coerceIn(0, 7),
        targetMode.coerceIn(0, 4),
        atonalityPct.coerceIn(0, 100),
        branchIdx.coerceIn(0, 7),
    )

    /** Op 92 (`0x5C`, sub=0): Query Linear MIDI Track Player transport & bar/tick status. */
    fun lmidGetStatus(): ByteArray = cmdFrame(CMD_LINEAR_MIDI, 0)

    /** v5.33 Op 37 act 4: Core BPM-synced Note Repeat. */
    fun beatNoteRepeat(trk: Int, rate: Int, vel: Int, note: Int, gateOn: Boolean): ByteArray =
        cmdFrame(37, 4, trk.coerceIn(0, 7), rate.coerceIn(0, 8), vel.coerceIn(0, 127), note.coerceIn(0, 127), if (gateOn) 1 else 0)

    /** v5.33 Op 37 act 5: Named MPC / J-Dilla Groove Template. */
    fun beatGrooveTpl(trk: Int, tpl: Int, amtPct: Int = 100): ByteArray =
        cmdFrame(37, 5, trk.coerceIn(0, 7), tpl.coerceIn(0, 7), amtPct.coerceIn(0, 100))

    /** v5.33 Op 37 act 6: Per-slice pitch (-24..+24), gain, reverse, choke (0..4), time-lock. */
    fun slicePadCfg(trk: Int, slice: Int, pitchSt: Int, gain: Int, rev: Boolean, choke: Int, timeLock: Boolean): ByteArray =
        cmdFrame(
            37, 6,
            trk.coerceIn(0, 7),
            slice.coerceIn(0, 31),
            (pitchSt.coerceIn(-24, 24) + 24),
            gain.coerceIn(0, 127),
            if (rev) 1 else 0,
            choke.coerceIn(0, 4),
            if (timeLock) 1 else 0,
        )

    /** v5.33 Op 37 act 7: SLICE Lazy Chop (0=disarm, 1=arm, 2=tap). */
    fun sliceLazyChop(trk: Int, cmd: Int): ByteArray =
        cmdFrame(37, 7, trk.coerceIn(0, 7), cmd.coerceIn(0, 2))

    /** v5.33 Op 37 act 8: Live MC Vocal Bus + #59 IT_HTUNE + Throw. */
    fun liveMicBus(
        enabled: Boolean,
        htuneOn: Boolean,
        htuneRetune: Int = 110,
        throwOn: Boolean = false,
        gateThr: Int = 18,
        compAmt: Int = 56,
    ): ByteArray = cmdFrame(
        37, 8,
        if (enabled) 1 else 0,
        if (htuneOn) 1 else 0,
        htuneRetune.coerceIn(0, 127),
        if (throwOn) 1 else 0,
        gateThr.coerceIn(0, 127),
        compAmt.coerceIn(0, 127),
    )

    /** v5.33 Op 37 act 9: Master Vinyl Sim + Ducking release & per-track bypass bitmask. */
    fun masterVinylDuck(
        vinylOn: Boolean,
        vinylAmt: Int = 64,
        duckRel: Int = 64,
        bypassMask: Int = 0,
    ): ByteArray = cmdFrame(
        37, 9,
        if (vinylOn) 1 else 0,
        vinylAmt.coerceIn(0, 127),
        duckRel.coerceIn(0, 127),
        bypassMask and 0x7F,
        (bypassMask ushr 7) and 1,
    )

    /** v5.33 Op 37 act 10: Perform PF_DJFX / PF_BRAKE. */
    fun perfDjfxBrake(djfxOn: Boolean, brakeOn: Boolean): ByteArray =
        cmdFrame(37, 10, if (djfxOn) 1 else 0, if (brakeOn) 1 else 0)

    /** Op 92 (`0x5C`, sub=1): Linear MIDI transport (`0=stop, 1=play, 2=pause`). */
    fun lmidTransport(cmd: Int): ByteArray = cmdFrame(CMD_LINEAR_MIDI, 1, cmd.coerceIn(0, 2))

    /** Op 92 (`0x5C`, sub=2): Seek Linear MIDI playback to 0-based [bar]. */
    fun lmidSeekBar(bar: Int): ByteArray {
        val b = bar.coerceIn(0, 0x3FFF)
        return cmdFrame(CMD_LINEAR_MIDI, 2, b and 0x7F, (b ushr 7) and 0x7F)
    }

    /** Op 92 (`0x5C`, sub=3): Configure Linear MIDI Loop A-B markers (`enabled`, `startBar`, `endBar`). */
    fun lmidSetLoop(enabled: Boolean, startBar: Int, endBar: Int): ByteArray {
        val sb = startBar.coerceIn(0, 0x3FFF)
        val eb = endBar.coerceIn(0, 0x3FFF)
        return cmdFrame(
            CMD_LINEAR_MIDI,
            3,
            if (enabled) 1 else 0,
            sb and 0x7F,
            (sb ushr 7) and 0x7F,
            eb and 0x7F,
            (eb ushr 7) and 0x7F,
        )
    }

    /** Op 92 (`0x5C`, sub=4): Route Linear MIDI source [srcIdx] (`0..15`) to `T1..T8` (`0`), `GM BUS` (`1`), or `OFF` (`2`). */
    fun lmidSetRoute(
        srcIdx: Int,
        dstMode: Int,
        dstIdx: Int,
        mute: Boolean,
        solo: Boolean,
        transpose: Int = 0,
        chRemap: Int = 0,
    ): ByteArray = cmdFrame(
        CMD_LINEAR_MIDI,
        4,
        srcIdx.coerceIn(0, 15),
        dstMode.coerceIn(0, 2),
        dstIdx.coerceIn(0, 15),
        if (mute) 1 else 0,
        if (solo) 1 else 0,
        transpose.coerceIn(-24, 24) + 24,
        chRemap.coerceIn(0, 15),
    )

    /** Op 92 (`0x5C`, sub=5): Query Linear MIDI source info & routing for [srcIdx] (`0..15`). */
    fun lmidGetTrackInfo(srcIdx: Int): ByteArray = cmdFrame(CMD_LINEAR_MIDI, 5, srcIdx.coerceIn(0, 15))

    /** Op 92 (`0x5C`, sub=6, act=0): Begin chunked Linear MIDI upload of [totalBytes] raw `.mid` bytes. */
    fun lmidUploadBegin(totalBytes: Int): ByteArray {
        val sz = totalBytes.coerceIn(0, 0x0FFF_FFFF)
        return cmdFrame(
            CMD_LINEAR_MIDI,
            6,
            0,
            sz and 0x7F,
            (sz ushr 7) and 0x7F,
            (sz ushr 14) and 0x7F,
            (sz ushr 21) and 0x7F,
        )
    }

    /** Op 92 (`0x5C`, sub=6, act=1): Upload one 7-bit packed Linear MIDI `.mid` chunk (`1..256` raw bytes). */
    fun lmidUploadChunk(
        seq: Int,
        rawBytes: ByteArray,
        rawOffset: Int = 0,
        rawLength: Int = rawBytes.size - rawOffset,
    ): ByteArray {
        val safeSeq = seq.coerceIn(0, 0x3FFF)
        val safeOff = rawOffset.coerceIn(0, rawBytes.size)
        val safeLen = rawLength.coerceIn(0, minOf(256, rawBytes.size - safeOff))
        val packed = pack7Bit(rawBytes, safeOff, safeLen)
        val args = IntArray(6 + packed.size)
        args[0] = 6
        args[1] = 1
        args[2] = safeSeq and 0x7F
        args[3] = (safeSeq ushr 7) and 0x7F
        args[4] = safeLen and 0x7F
        args[5] = (safeLen ushr 7) and 0x7F
        for (i in packed.indices) args[6 + i] = packed[i]
        return cmdFrame(CMD_LINEAR_MIDI, *args)
    }

    /** Op 92 (`0x5C`, sub=6, act=2): Commit uploaded Linear MIDI `.mid` buffer and parse timeline/sources. */
    fun lmidUploadCommit(): ByteArray = cmdFrame(CMD_LINEAR_MIDI, 6, 2)

    /** Op 92 (`0x5C`, sub=7): Extract Linear MIDI bars `[startBar..endBar]` of [srcIdx] into step sequencer [dstTrk]. */
    fun lmidExtractAbToStep(
        srcIdx: Int,
        startBar: Int,
        endBar: Int,
        dstTrk: Int,
        quantDiv: Int = 2,
    ): ByteArray {
        val sb = startBar.coerceIn(0, 0x3FFF)
        val eb = endBar.coerceIn(0, 0x3FFF)
        return cmdFrame(
            CMD_LINEAR_MIDI,
            7,
            srcIdx.coerceIn(0, 15),
            sb and 0x7F,
            (sb ushr 7) and 0x7F,
            eb and 0x7F,
            (eb ushr 7) and 0x7F,
            dstTrk.coerceIn(0, 7),
            quantDiv.coerceIn(0, 3),
        )
    }

    /** Op 92 (`0x5C`, sub=8): Unload active Linear MIDI track & release heap buffers. */
    fun lmidUnload(): ByteArray = cmdFrame(CMD_LINEAR_MIDI, 8)

    /** Op 92 (`0x5C`, sub=10): v5.41 batch track-mix (0=ALL_ON, 1=SOLO_EXCL, 2=SOLO_MULTI, 3=MUTE_ALL, 4=UNMUTE_ALL). */
    fun lmidBatchAction(action: Int, arg: Int = 0): ByteArray =
        cmdFrame(CMD_LINEAR_MIDI, 10, action.coerceIn(0, 4), arg.coerceIn(0, 15))

    /** Op 92 (`0x5C`, sub=26): v5.42 export Linear MIDI to Step Seq (mode: 0=ACTIVE, 1=ALL, 2=SEL->TSEL; endBar=0 auto-fits). */
    fun lmidExportToStep(startBar: Int, endBar: Int, quantDiv: Int, mode: Int = 0): ByteArray {
        val sb = startBar.coerceAtLeast(1)
        val eb = if (endBar <= 0) 0 else endBar.coerceAtLeast(sb)
        return cmdFrame(
            CMD_LINEAR_MIDI,
            26,
            sb and 127,
            (sb shr 7) and 127,
            eb and 127,
            (eb shr 7) and 127,
            quantDiv.coerceIn(0, 3),
            mode.coerceIn(0, 2),
        )
    }

    /** Op 70 (`0x46`, act=0): Query Arp Pro & `ARP -> STEP` status for [trk]. */
    fun arpProGet(trk: Int): ByteArray = cmdFrame(CMD_ARP_PRO, 0, trk.coerceIn(0, 7))

    /** Op 70 (`0x46`, act=2): Capture Arp buffer into Step Sequencer with [reps] (`0=FILL, 1..8`) and [append]. */
    fun arpCaptureToStep(trk: Int, reps: Int = 1, append: Boolean = false): ByteArray =
        cmdFrame(CMD_ARP_PRO, 2, trk.coerceIn(0, 7), reps.coerceIn(0, 8), if (append) 1 else 0)

    /** Op 70 (`0x46`, act=3): Undo last `ARP -> STEP` capture on [trk]. */
    fun arpUndoCapture(trk: Int): ByteArray = cmdFrame(CMD_ARP_PRO, 3, trk.coerceIn(0, 7))

    // ---------------------------------------------------------------- v5.35 Sequencer Overhaul (ED_CRV op 59 + op 94 sub 30..35) ---

    /** `ED_CRV op 59`: Pattern Spice & Dice (`act=0:get, 1:set, 2:dice, 3:revert`). */
    fun patternSpiceSet(trk: Int, spicePct: Int, locked: Boolean = false): ByteArray =
        cmdFrame(59, 1, trk.coerceIn(0, 7), spicePct.coerceIn(0, 100), if (locked) 1 else 0)
    fun patternSpiceDice(trk: Int): ByteArray = cmdFrame(59, 2, trk.coerceIn(0, 7))
    fun patternSpiceRevert(trk: Int): ByteArray = cmdFrame(59, 3, trk.coerceIn(0, 7))

    /** `ED_CRV op 94 sub 30`: 10-bit 0..1023 Step/Motion/Sync Protocol. */
    fun seqStateSync(trk: Int = 0): ByteArray = cmdFrame(CMD_V524_CTRL, 30, 5, trk.coerceIn(0, 7))
    fun seqTrackMuteToggle(trk: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 30, 6, trk.coerceIn(0, 7))
    fun seqBankSet(trk: Int, bank: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 30, 7, trk.coerceIn(0, 7), bank.coerceIn(0, 63))
    fun seqArbMaskSet(mask: Int): ByteArray = cmdFrame(CMD_V524_CTRL, 30, 8, 0, mask and 0x1F)
    fun seqStep10Get(trk: Int, stepIdx: Int): ByteArray {
        val s = stepIdx.coerceIn(0, 1023)
        return cmdFrame(CMD_V524_CTRL, 30, 0, trk.coerceIn(0, 7), s and 0x7F, (s ushr 7) and 7)
    }
    fun seqStep10Set(
        trk: Int, stepIdx: Int, time: Int, noteCount: Int, notes: List<Int>,
        hitMask: Int, accMask: Int, flags: Int, vel: Int, chance: Int, ratchet: Int, nudge64: Int,
    ): ByteArray {
        val s = stepIdx.coerceIn(0, 1023)
        return cmdFrame(
            CMD_V524_CTRL, 30, 1, trk.coerceIn(0, 7), s and 0x7F, (s ushr 7) and 7,
            time.coerceIn(0, 2), noteCount.coerceIn(0, 4),
            notes.getOrElse(0) { 0 }.coerceIn(0, 127),
            notes.getOrElse(1) { 0 }.coerceIn(0, 127),
            notes.getOrElse(2) { 0 }.coerceIn(0, 127),
            notes.getOrElse(3) { 0 }.coerceIn(0, 127),
            hitMask and 0x7F, (hitMask ushr 7) and 1,
            accMask and 0x7F, (accMask ushr 7) and 1,
            flags and 0x7F, vel.coerceIn(1, 127), chance.coerceIn(0, 127),
            ratchet.coerceIn(1, 8), (nudge64 + 64).coerceIn(0, 127),
        )
    }
    fun seqStep10PageSummary(trk: Int, bank: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 30, 2, trk.coerceIn(0, 7), bank.coerceIn(0, 63))
    fun seqMotion10Set(trk: Int, stepIdx: Int, paramId: Int, value: Int): ByteArray {
        val s = stepIdx.coerceIn(0, 1023)
        return cmdFrame(CMD_V524_CTRL, 30, 4, trk.coerceIn(0, 7), s and 0x7F, (s ushr 7) and 7, paramId.coerceIn(0, 127), (value + 64).coerceIn(0, 127))
    }

    /** `ED_CRV op 94 sub 31`: Step Modifiers & Stochastic Chains. */
    fun stepModSet(trk: Int, stepIdx: Int, type: Int, param: Int): ByteArray {
        val s = stepIdx.coerceIn(0, 1023)
        return cmdFrame(CMD_V524_CTRL, 31, 1, trk.coerceIn(0, 7), s and 0x7F, (s ushr 7) and 7, type.coerceIn(0, 8), param.coerceIn(0, 127))
    }
    fun stochChainSet(trk: Int, slot: Int, src: Int, dst: Int, dprob: Int, altNote: Int, active: Boolean): ByteArray {
        val sr = src.coerceIn(0, 1023); val ds = dst.coerceIn(0, 1023)
        return cmdFrame(CMD_V524_CTRL, 31, 2, trk.coerceIn(0, 7), slot.coerceIn(0, 15), sr and 0x7F, (sr ushr 7) and 7, ds and 0x7F, (ds ushr 7) and 7, (dprob + 64).coerceIn(0, 127), altNote.coerceIn(0, 127), if (active) 1 else 0)
    }

    /** `ED_CRV op 94 sub 32`: Chord Conductor. */
    fun chordCondSetCfg(enabled: Boolean, followMask: Int, voiceLead: Int = 1): ByteArray =
        cmdFrame(CMD_V524_CTRL, 32, 1, if (enabled) 1 else 0, followMask and 0x7F, (followMask ushr 7) and 1, voiceLead.coerceIn(0, 2))
    fun chordCondLoadPreset(presetIdx: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 32, 2, presetIdx.coerceIn(0, 7))
    fun chordCondSetSlot(slot: Int, root: Int, quality: Int, inversion: Int, bars: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 32, 3, slot.coerceIn(0, 15), root.coerceIn(0, 11), quality.coerceIn(0, 17), inversion.coerceIn(0, 3), bars.coerceIn(1, 8))

    /** `ED_CRV op 94 sub 33`: Canon 4-Playhead + M:N Polyrhythm + Per-Note MPE Step Lanes. */
    fun canonSetMaster(trk: Int, on: Boolean): ByteArray =
        cmdFrame(CMD_V524_CTRL, 33, 0, trk.coerceIn(0, 7), if (on) 1 else 0)
    fun canonSetHead(trk: Int, head: Int, enabled: Boolean, speedIdx: Int, dir: Int, transpose: Int, offset: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 33, 1, trk.coerceIn(0, 7), head.coerceIn(0, 3), if (enabled) 1 else 0, speedIdx.coerceIn(0, 9), dir.coerceIn(0, 2), (transpose + 24).coerceIn(0, 48), offset.coerceIn(0, 127))
    fun polyrhythmSet(trk: Int, num: Int, den: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 33, 2, trk.coerceIn(0, 7), num.coerceIn(1, 16), den.coerceIn(1, 16))
    fun stepMpeSet(trk: Int, stepIdx: Int, pitchSemi: Int, cc74: Int, pressure: Int): ByteArray {
        val s = stepIdx.coerceIn(0, 1023)
        return cmdFrame(CMD_V524_CTRL, 33, 3, trk.coerceIn(0, 7), s and 0x7F, (s ushr 7) and 7, (pitchSemi + 24).coerceIn(0, 48), cc74.coerceIn(0, 127), pressure.coerceIn(0, 127))
    }

    /** `ED_CRV op 94 sub 34`: FL-PAT Mini-Notation Compiler & Recipe Loader. */
    fun flpatCompileExpr(trk: Int, expr: String): ByteArray {
        val bytes = expr.take(96).map { it.code and 0x7F }.toIntArray()
        return cmdFrame(CMD_V524_CTRL, 34, trk.coerceIn(0, 7), 0, *bytes)
    }
    fun flpatLoadRecipe(trk: Int, recipeIdx: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 34, trk.coerceIn(0, 7), 1, recipeIdx.coerceIn(0, 11))

    /** `ED_CRV op 94 sub 35`: Portable C11 AI SEQ & Non-Destructive Groove Feel. */
    fun aiSeqGenerateC11(trk: Int, role: Int, genre: Int, density: Int, root: Int, seed: Int, slen: Int = 16): ByteArray =
        cmdFrame(CMD_V524_CTRL, 35, 0, trk.coerceIn(0, 7), role.coerceIn(0, 3), genre.coerceIn(0, 7), density.coerceIn(0, 100), root.coerceIn(0, 11), seed.coerceIn(0, 127), slen.coerceIn(16, 64))
    fun grooveFeelSet(feelIdx: Int, intensity: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 35, 1, feelIdx.coerceIn(0, 11), intensity.coerceIn(0, 100))
    fun aiSeqPushGrooveTensor(gpuFlag: Boolean, intensity: Int, nudges16: IntArray, velOffs16: IntArray): ByteArray {
        val args = IntArray(3 + 32)
        args[0] = 5
        args[1] = if (gpuFlag) 1 else 0
        args[2] = intensity.coerceIn(0, 100)
        for (i in 0 until 16) {
            args[3 + i] = ((nudges16.getOrElse(i) { 0 }) + 64).coerceIn(0, 127)
            args[19 + i] = ((velOffs16.getOrElse(i) { 0 }) + 64).coerceIn(0, 127)
        }
        return cmdFrame(CMD_V524_CTRL, 35, *args)
    }
    fun aiSeqCoreInpaint(trk: Int, maskStart: Int, maskEnd: Int, density: Int, seed: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 35, 6, trk.coerceIn(0, 7), maskStart.coerceIn(0, 63), maskEnd.coerceIn(0, 63), density.coerceIn(10, 100), seed.coerceIn(0, 127))
    fun aiSeqCoreHumanize(trk: Int, style: Int, strength: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 35, 7, trk.coerceIn(0, 7), style.coerceIn(0, 4), strength.coerceIn(0, 100))

    /** `ED_CRV op 94 sub 55`: v5.55 Aksak, FS2002 Swing, Step Gate, Motion Smooth, MIDI Clock/Note Out, Canon Drift, Metric Mod. */
    fun seqProV555Cfg(trk: Int, aksakMode: Int, adaptiveSwing: Boolean, motionSmooth: Boolean, midiClkOut: Boolean, midiOutMask: Int): ByteArray =
        seqProV555CfgRaw(
            trk = trk,
            aksakMode = aksakMode.coerceIn(0, 7),
            adaptiveSwing = if (adaptiveSwing) 1 else 0,
            motionSmooth = if (motionSmooth) 1 else 0,
            midiClkOut = if (midiClkOut) 1 else 0,
            midiOutMask = midiOutMask and 0xFF,
        )
    /** Sentinel-safe variant (`0x7F` / `-1` keeps field unchanged on Core) + full 8-track `midiOutMask` bit 7. */
    fun seqProV555CfgRaw(
        trk: Int,
        aksakMode: Int = 0x7F,
        adaptiveSwing: Int = 0x7F,
        motionSmooth: Int = 0x7F,
        midiClkOut: Int = 0x7F,
        midiOutMask: Int = -1,
    ): ByteArray {
        val ak = if (aksakMode == 0x7F) 0x7F else aksakMode.coerceIn(0, 7)
        val sw = if (adaptiveSwing == 0x7F) 0x7F else if (adaptiveSwing != 0) 1 else 0
        val ms = if (motionSmooth == 0x7F) 0x7F else if (motionSmooth != 0) 1 else 0
        val ck = if (midiClkOut == 0x7F) 0x7F else if (midiClkOut != 0) 1 else 0
        val lo = if (midiOutMask < 0) 0x7F else midiOutMask and 0x7F
        val hi = if (midiOutMask < 0) 0 else (midiOutMask ushr 7) and 1
        return cmdFrame(CMD_V524_CTRL, 55, 1, trk.coerceIn(0, 7), ak, sw, ms, ck, lo, hi)
    }
    fun seqProV555StepGate(trk: Int, stepIdx: Int, gate: Int): ByteArray {
        val s = stepIdx.coerceIn(0, 1023)
        return cmdFrame(CMD_V524_CTRL, 55, 2, trk.coerceIn(0, 7), s and 0x7F, (s ushr 7) and 7, gate.coerceIn(0, 127))
    }
    fun seqProV555CanonDrift(trk: Int, head: Int, speedIdx: Int, driftPct: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 55, 3, trk.coerceIn(0, 7), head.coerceIn(0, 3), speedIdx.coerceIn(0, 9), (driftPct + 64).coerceIn(0, 127))
    fun seqProV555MetricMod(ratioIdx: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 55, 4, ratioIdx.coerceIn(0, 3))

    /** `ED_CRV op 94 sub 56`: v5.55 Tessera Suite direct host bridge. */
    fun tesseraSetTrk(trk: Int, mode: Int, p0: Int, p1: Int, p2: Int, p3: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 56, 1, trk.coerceIn(0, 7), mode.coerceIn(0, 13), p0.coerceIn(0, 127), p1.coerceIn(0, 127), p2.coerceIn(0, 127), p3.coerceIn(0, 127))
    fun tesseraGeneratePiece(style: Int, seed: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 56, 2, style.coerceIn(0, 14), seed.coerceIn(1, 127))
    fun tesseraCommitToSteps(trk: Int): ByteArray =
        cmdFrame(CMD_V524_CTRL, 56, 3, trk.coerceIn(0, 7))

    /** `ED_CRV op 94 sub 57`: v5.57 Unified GEN LAB PRO (40 engines), FL-GEN-EDIT & Tessera Architect. */
    fun genUnifiedSetTrk(trk: Int, eng: Int, runMode: Int, p0: Int = 64, p1: Int = 64, p2: Int = 64, p3: Int = 16): ByteArray =
        cmdFrame(
            CMD_V524_CTRL, 57, 1,
            trk.coerceIn(0, 7),
            eng.coerceIn(0, 39),
            runMode.coerceIn(0, 2),
            p0.coerceIn(0, 127),
            p1.coerceIn(0, 127),
            p2.coerceIn(0, 127),
            p3.coerceIn(0, 127),
        )

    fun genEditorSendCode(trk: Int, eng: Int, expr: String): ByteArray {
        val clean = expr.take(120).map { ch -> (ch.code and 0x7F) }
        val args = IntArray(4 + clean.size)
        args[0] = 2
        args[1] = trk.coerceIn(0, 7)
        args[2] = eng.coerceIn(0, 127)
        args[3] = clean.size
        clean.forEachIndexed { i, b -> args[4 + i] = b }
        return cmdFrame(CMD_V524_CTRL, 57, *args)
    }

    fun genEditorSetGrid(trk: Int, kind: Int, x: Int, y: Int, value: Int): ByteArray =
        cmdFrame(
            CMD_V524_CTRL, 57, 3,
            trk.coerceIn(0, 7),
            kind.coerceIn(0, 1),
            x.coerceIn(0, 15),
            y.coerceIn(0, 15),
            value.coerceIn(0, 127),
        )

    fun genEditorSetTable(trk: Int, kind: Int, idx: Int, value: Int): ByteArray =
        cmdFrame(
            CMD_V524_CTRL, 57, 4,
            trk.coerceIn(0, 7),
            kind.coerceIn(0, 5),
            idx.coerceIn(0, 15),
            value.coerceIn(0, 127),
        )

    fun tesseraArchitect(
        subOp: Int,
        styleOrTrk: Int = 0,
        meterOrBars: Int = 0,
        durOrPrt: Int = 0,
        speac: Int = 1,
        seed: Int = 17,
    ): ByteArray =
        cmdFrame(
            CMD_V524_CTRL, 57, 5,
            subOp.coerceIn(0, 4),
            styleOrTrk.coerceIn(0, 14),
            meterOrBars.coerceIn(0, 64),
            durOrPrt.coerceIn(0, 3),
            speac.coerceIn(0, 1),
            seed.coerceIn(1, 127),
        )

    fun tesseraCord32Set(
        idx: Int,
        on: Boolean,
        src: Int,
        dst: Int,
        amt: Int,
        srcTrk: Int = 0,
        dstTrk: Int = 0,
    ): ByteArray =
        cmdFrame(
            CMD_V524_CTRL, 57, 6,
            idx.coerceIn(0, 31),
            if (on) 1 else 0,
            src.coerceIn(0, 30),
            dst.coerceIn(0, 63),
            (amt + 64).coerceIn(0, 127),
            srcTrk.coerceIn(0, 7),
            dstTrk.coerceIn(0, 7),
        )

    fun parseReply(msg: ByteArray): WorkstationSysExReply? = parseWorkstationSysExReply(msg)
}

/** Pure Kotlin decoder for `ED_CRV` ops 112 (`0x70`) .. 117 (`0x75`) SysEx replies. */
fun parseWorkstationSysExReply(msg: ByteArray): WorkstationSysExReply? {
    if (msg.size < 8) return null
    if (msg[0] != WorkstationSysEx.SYSEX_START || msg[msg.lastIndex] != WorkstationSysEx.SYSEX_END) return null
    if (msg[1] != WorkstationSysEx.ID_NON_COMMERCIAL ||
        msg[2] != WorkstationSysEx.HDR_F ||
        msg[3] != WorkstationSysEx.HDR_L ||
        msg[4] != WorkstationSysEx.CMD_C
    ) return null
    for (i in 1 until msg.lastIndex) {
        if ((msg[i].toInt() and 0x80) != 0) return null
    }
    return when (msg[5]) {
        WorkstationSysEx.CMD_TELEM -> {
            if (msg.size < WorkstationSysEx.TELEM_REPLY_BYTES) return null
            val trk = (msg[6].toInt() and 0x7F).coerceIn(0, 7)
            val engId = msg[7].toInt() and 0x7F
            val arpLatch = (msg[8].toInt() and 0x7F) != 0
            val cmpState = msg[9].toInt() and 0x7F
            val hasA = (cmpState and 0x01) != 0
            val showingA = (cmpState and 0x02) != 0
            val slots = ArrayList<SlotTelem>(WorkstationSysEx.SLOT_COUNT)
            for (k in 0 until WorkstationSysEx.SLOT_COUNT) {
                val base = 10 + k * 7
                val normVal = (msg[base].toInt() and 0x7F).coerceIn(0, 127)
                val chars = CharArray(6)
                var len = 0
                for (j in 0 until 6) {
                    val b = msg[base + 1 + j].toInt() and 0x7F
                    if (b == 0) break
                    chars[len++] = if (b in 0x20..0x7E) b.toChar() else ' '
                }
                val label = String(chars, 0, len).trimEnd(' ')
                slots.add(SlotTelem(label = label, normVal = normVal))
            }
            WorkstationSysExReply.Telemetry(
                trk = trk,
                engineId = engId,
                arpLatch = arpLatch,
                compareHasA = hasA,
                compareShowingA = showingA,
                slots = slots,
            )
        }
        WorkstationSysEx.CMD_COMPARE -> {
            if (msg.size < WorkstationSysEx.COMPARE_REPLY_BYTES) return null
            val trk = (msg[6].toInt() and 0x7F).coerceIn(0, 7)
            val hasA = (msg[7].toInt() and 0x7F) != 0
            val showingA = (msg[8].toInt() and 0x7F) != 0
            val ok = (msg[9].toInt() and 0x7F) == 0
            WorkstationSysExReply.Compare(
                trk = trk,
                hasA = hasA,
                showingA = showingA,
                ok = ok,
            )
        }
        WorkstationSysEx.CMD_P -> {
            val subPre = msg[6].toInt() and 0x7F
            if (subPre == 9 && msg.size >= 11) {
                val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                val engId = msg[8].toInt() and 0x7F
                val cnt = (msg[9].toInt() and 0x7F).coerceAtMost(12)
                val pages = ArrayList<com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSummary>(cnt)
                var o = 10
                for (i in 0 until cnt) {
                    if (o + 8 >= msg.size) break
                    val pi = (msg[o].toInt() and 0x7F) or ((msg[o + 1].toInt() and 1) shl 7)
                    val chars = CharArray(6) { j -> (msg[o + 2 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' } }
                    pages.add(com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSummary(pi, String(chars).trim()))
                    o += 8
                }
                return WorkstationSysExReply.CoreEngPagesState(trk, engId, pages)
            }
            if ((subPre == 10 || subPre == 11) && msg.size >= 10) {
                val pi = (msg[7].toInt() and 0x7F) or ((msg[8].toInt() and 1) shl 7)
                val cnt = (msg[9].toInt() and 0x7F).coerceAtMost(4)
                val slots = ArrayList<com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSlot>(cnt)
                var o = 10
                for (i in 0 until cnt) {
                    if (o + 13 >= msg.size) break
                    val v7 = msg[o].toInt() and 0x7F
                    val lb = String(CharArray(6) { j -> (msg[o + 1 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' } }).trim()
                    val vt = String(CharArray(6) { j -> (msg[o + 7 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' } }).trim()
                    slots.add(com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSlot(v7, lb, vt))
                    o += 13
                }
                return WorkstationSysExReply.CorePageSlotsState(pi, slots)
            }
            if (msg.size >= 25 && (msg[6].toInt() and 0x7F) == 12) {
                val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                val deltas = FloatArray(16) { i -> ((msg[8 + i].toInt() and 0x7F) - 64) / 63f }
                return WorkstationSysExReply.ModRingsStatus(trk, deltas)
            }
            if (msg.size >= 26 && (msg[6].toInt() and 0x7F) == 13) {
                val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                val slot = (msg[8].toInt() and 0x7F).coerceIn(0, 2)
                val grDb = FloatArray(8) { k -> -((msg[9 + k].toInt() and 0x7F) * (12f / 127f)) }
                val actMask = (msg[17].toInt() and 0x7F) or ((msg[18].toInt() and 1) shl 7)
                val tpDbtp = -48f + (msg[19].toInt() and 0x7F) * (54f / 127f)
                val lufsM = -60f + (msg[20].toInt() and 0x7F) * (60f / 127f)
                val limGr = (msg[21].toInt() and 0x7F) * (18f / 127f)
                val disprA = msg[22].toInt() and 0x7F
                val disprB = msg[23].toInt() and 0x7F
                val disprC = msg[24].toInt() and 0x7F
                val fxType = msg[25].toInt() and 0x7F
                return WorkstationSysExReply.FxMasterTelem(
                    FxMasterTelemUi(
                        trk = trk, slot = slot, dyneqGrDb = grDb, dyneqActiveMask = actMask,
                        truePeakDbtp = tpDbtp, momentaryLufs = lufsM, limiterGrDb = limGr,
                        disprA = disprA, disprB = disprB, disprC = disprC, activeFxType = fxType,
                    )
                )
            }
            if ((msg[6].toInt() and 0x7F) == 14 && msg.size >= 11) {
                val act = msg[7].toInt() and 0x7F
                if (act == 0 && msg.size >= 12) {
                    val pi = (msg[8].toInt() and 0x7F) or ((msg[9].toInt() and 1) shl 7)
                    val ok = (msg[10].toInt() and 0x7F) != 0
                    return WorkstationSysExReply.QuickJumpAck(pi, ok)
                }
                if (act == 1 && msg.size >= 12) {
                    val trk = (msg[8].toInt() and 0x7F).coerceIn(0, 7)
                    val fam = msg[9].toInt() and 0x7F
                    val cnt = (msg[10].toInt() and 0x7F).coerceAtMost(16)
                    val pages = ArrayList<com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSummary>(cnt)
                    var o = 11
                    for (i in 0 until cnt) {
                        if (o + 9 >= msg.size) break
                        val pi = (msg[o].toInt() and 0x7F) or ((msg[o + 1].toInt() and 1) shl 7)
                        val chars = CharArray(6) { j ->
                            (msg[o + 3 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' }
                        }
                        pages.add(com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSummary(pi, String(chars).trim()))
                        o += 9
                    }
                    return WorkstationSysExReply.QuickJumpPages(trk, fam, pages)
                }
            }
            if ((msg[6].toInt() and 0x7F) == 15 && msg.size >= 17) {
                val trk = msg[7].toInt() and 7
                val bpm = ((msg[8].toInt() and 0x7F) or ((msg[9].toInt() and 0x7F) shl 7)).coerceIn(40, 240)
                val cut = (msg[10].toInt() and 0x7F).coerceIn(0, 127)
                val res = (msg[11].toInt() and 0x7F).coerceIn(0, 127)
                val cutMod = (msg[12].toInt() and 0x7F) - 64
                val resMod = (msg[13].toInt() and 0x7F) - 64
                val bpmLocked = (msg[14].toInt() and 1) != 0
                val ok = (msg[15].toInt() and 1) != 0
                return WorkstationSysExReply.PerfQuad(
                    PerfQuadUiState(trk, bpm, cut, res, cutMod, resMod, bpmLocked, synced = true),
                    ok = ok,
                )
            }
            if (msg.size < WorkstationSysEx.CONTROL_REPLY_BYTES) return null
            val sub = msg[6].toInt() and 0x7F
            val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
            val engId = msg[8].toInt() and 0x7F
            val ok = (msg[9].toInt() and 0x7F) == 0
            val arpLatch = (msg[10].toInt() and 0x7F) != 0
            val bpm = (msg[11].toInt() and 0x7F) or ((msg[12].toInt() and 0x7F) shl 7)
            val undoAvail = (msg[13].toInt() and 0x7F) != 0
            val mutateCount = msg[14].toInt() and 0x7F
            WorkstationSysExReply.Control(
                subop = sub,
                trk = trk,
                engineId = engId,
                ok = ok,
                arpLatch = arpLatch,
                bpm = bpm,
                undoAvail = undoAvail,
                mutateCount = mutateCount,
            )
        }
        WorkstationSysEx.CMD_SMAT -> {
            when (msg[6].toInt() and 0x7F) {
                WorkstationSysEx.SUBOP_SMAT_READ_RANGE -> {
                    if (msg.size < 11) return null
                    val trk = msg[7].toInt() and 0x7F
                    val start = msg[8].toInt() and 0x7F
                    val actualCount = msg[9].toInt() and 0x7F
                    if (trk !in 0..7 || start >= WorkstationSysEx.SMAT_SLOT_COUNT) return null
                    if (actualCount > WorkstationSysEx.SMAT_SLOT_COUNT || start + actualCount > WorkstationSysEx.SMAT_SLOT_COUNT) return null
                    if (msg.size < 11 + actualCount * 7) return null
                    val slots = ArrayList<ModMatrixSlot>(actualCount)
                    for (i in 0 until actualCount) {
                        val base = 10 + i * 7
                        val src = msg[base].toInt() and 0x7F
                        val dst = msg[base + 1].toInt() and 0x7F
                        val curve = (msg[base + 2].toInt() and 0x7F).coerceIn(0, SMAT_CURVES.lastIndex)
                        val pol = (msg[base + 3].toInt() and 0x7F).coerceIn(0, SMAT_POLS.lastIndex)
                        val amtMag = (msg[base + 4].toInt() and 0x7F).coerceIn(0, 100)
                        val amtNeg = (msg[base + 5].toInt() and 0x7F) != 0
                        val bypass = (msg[base + 6].toInt() and 0x7F) != 0
                        val amt = if (amtNeg && amtMag > 0) -amtMag else amtMag
                        slots.add(
                            ModMatrixSlot(
                                slotIndex = start + i,
                                src = src,
                                dst = dst,
                                amt = amt,
                                curve = curve,
                                pol = pol,
                                bypass = bypass,
                            )
                        )
                    }
                    WorkstationSysExReply.ModMatrixRange(trk = trk, start = start, slots = slots)
                }
                WorkstationSysEx.SUBOP_SMAT_WRITE_SLOT -> {
                    if (msg.size < 18) return null
                    val trk = msg[7].toInt() and 0x7F
                    val slotIdx = msg[8].toInt() and 0x7F
                    if (trk !in 0..7 || slotIdx !in 0 until WorkstationSysEx.SMAT_SLOT_COUNT) return null
                    val src = msg[9].toInt() and 0x7F
                    val dst = msg[10].toInt() and 0x7F
                    val curve = (msg[11].toInt() and 0x7F).coerceIn(0, SMAT_CURVES.lastIndex)
                    val pol = (msg[12].toInt() and 0x7F).coerceIn(0, SMAT_POLS.lastIndex)
                    val amtMag = (msg[13].toInt() and 0x7F).coerceIn(0, 100)
                    val amtNeg = (msg[14].toInt() and 0x7F) != 0
                    val bypass = (msg[15].toInt() and 0x7F) != 0
                    val ok = (msg[16].toInt() and 0x7F) == 0
                    val amt = if (amtNeg && amtMag > 0) -amtMag else amtMag
                    WorkstationSysExReply.ModMatrixSlotUpdated(
                        trk = trk,
                        slot = ModMatrixSlot(
                            slotIndex = slotIdx,
                            src = src,
                            dst = dst,
                            amt = amt,
                            curve = curve,
                            pol = pol,
                            bypass = bypass,
                        ),
                        ok = ok,
                    )
                }
                WorkstationSysEx.SUBOP_SMAT_CLEAR_TRK -> {
                    if (msg.size < 10) return null
                    val trk = msg[7].toInt() and 0x7F
                    if (trk !in 0..7) return null
                    val ok = (msg[8].toInt() and 0x7F) == 0
                    WorkstationSysExReply.ModMatrixCleared(trk = trk, ok = ok)
                }
                else -> null
            }
        }
        WorkstationSysEx.CMD_RESET -> {
            if (msg.size < 10) return null
            val subop = msg[6].toInt() and 0x7F
            val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
            val ok = (msg[8].toInt() and 0x7F) == 0
            WorkstationSysExReply.ResetAck(subop = subop, trk = trk, ok = ok)
        }
        WorkstationSysEx.CMD_FX_PAD -> {
            if (msg.size < 11) return null
            val action = msg[6].toInt() and 0x7F
            val pad = msg[7].toInt() and 0x7F
            val fxId = msg[8].toInt() and 0x7F
            val ok = (msg[9].toInt() and 0x7F) == 0
            WorkstationSysExReply.FxPadAck(action = action, pad = pad, fxId = fxId, ok = ok)
        }
        WorkstationSysEx.CMD_DAW_CTRL -> {
            if (msg.size < WorkstationSysEx.DAW_CTRL_REPLY_BYTES) return null
            val sub = msg[6].toInt() and 0x7F
            val rc = msg[7].toInt() and 0x7F
            val masterVol7 = (msg[8].toInt() and 0x7F).coerceIn(0, 127)
            val bpm = (msg[9].toInt() and 0x7F) or ((msg[10].toInt() and 0x7F) shl 7)
            val playing = (msg[11].toInt() and 0x7F) != 0
            val recording = (msg[12].toInt() and 0x7F) != 0
            val clickOn = (msg[13].toInt() and 0x7F) != 0
            val songLoop = (msg[14].toInt() and 0x7F) != 0
            val hasExt = msg.size >= 25
            val trackCount = if (hasExt) (msg[21].toInt() and 0x7F).coerceIn(1, 8) else 4
            val partsOffMask = if (hasExt) {
                val offLo7 = msg[22].toInt() and 0x7F
                val offHi1 = msg[23].toInt() and 0x01
                (offLo7 or (offHi1 shl 7)) and 0xFF
            } else {
                msg[15].toInt() and 0x7F
            }
            val activeTrack = (msg[16].toInt() and 0x7F).coerceIn(0, 7)
            val stepLo7 = msg[17].toInt() and 0x7F
            val stepMid7 = msg[18].toInt() and 0x7F
            val stepHi2 = msg[19].toInt() and 0x03
            val skiffStepMask16 = stepLo7 or (stepMid7 shl 7) or (stepHi2 shl 14)
            val rawPlayStep = msg[20].toInt() and 0x7F
            val playStep16 = if (rawPlayStep in 0..15) rawPlayStep else 127
            WorkstationSysExReply.DawCtrlState(
                sub = sub,
                ok = rc == 0,
                masterVol7 = masterVol7,
                bpm = bpm,
                playing = playing,
                recording = recording,
                clickOn = clickOn,
                songLoop = songLoop,
                partsOffMask = partsOffMask,
                activeTrack = activeTrack,
                skiffStepMask16 = skiffStepMask16,
                playStep16 = playStep16,
                trackCount = trackCount,
                hasExtendedTrackInfo = hasExt,
            )
        }
        WorkstationSysEx.CMD_META_NLOCK -> {
            if (msg.size < 15) return null
            val ns = msg[6].toInt() and 0x7F
            if (ns != WorkstationSysEx.OP87_NS_TRACK_CFG) return null
            val sub = msg[7].toInt() and 0x7F
            if (sub != 0 && sub != 1) return null
            val rc = msg[8].toInt() and 0x7F
            val ntrk = (msg[9].toInt() and 0x7F).let { if (it in 1..8) it else 4 }
            val offLo7 = msg[10].toInt() and 0x7F
            val offHi1 = msg[11].toInt() and 0x01
            val onLo7 = msg[12].toInt() and 0x7F
            val onHi1 = msg[13].toInt() and 0x01
            val partsOffMask = (offLo7 or (offHi1 shl 7)) and 0xFF
            val partsOnMask = (onLo7 or (onHi1 shl 7)) and 0xFF
            WorkstationSysExReply.TrackConfigState(
                sub = sub,
                ok = rc == 0,
                trackCount = ntrk,
                partsOffMask = partsOffMask,
                partsOnMask = partsOnMask,
                trackOff = false,
            )
        }
        WorkstationSysEx.CMD_V090 -> {
            when (msg[6].toInt() and 0x7F) {
                WorkstationSysEx.SUBOP_V090_STATE -> {
                    if (msg.size < WorkstationSysEx.V090_STATE_REPLY_BYTES) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val engId = msg[8].toInt() and 0x7F
                    val voiceAlloc = (msg[9].toInt() and 0x7F).coerceIn(0, 1)
                    val takeover = (msg[10].toInt() and 0x7F).coerceIn(0, 1)
                    val voiceSpread = (msg[11].toInt() and 0x7F).coerceIn(0, 100)
                    val lcdTone = (msg[12].toInt() and 0x7F).coerceIn(0, 2)
                    val junoVca = (msg[13].toInt() and 0x7F).coerceIn(0, 1)
                    val junoVcfInv = (msg[14].toInt() and 0x7F) != 0
                    val junoChorus = (msg[15].toInt() and 0x7F).coerceIn(0, 3)
                    val junoLfoDly = (msg[16].toInt() and 0x7F).coerceIn(0, 127)
                    val modDelta = List(WorkstationSysEx.SLOT_COUNT) { k ->
                        ((msg[17 + k].toInt() and 0x7F) - 64).coerceIn(-64, 63)
                    }
                    val joinDir = List(WorkstationSysEx.SLOT_COUNT) { k ->
                        (msg[25 + k].toInt() and 0x7F).coerceIn(0, 2)
                    }
                    val vitalisUsrBank = (msg[33].toInt() and 0x7F).coerceIn(0, 4)
                    val vitalisOscMod = (msg[34].toInt() and 0x7F).coerceIn(0, 2)
                    WorkstationSysExReply.V090State(
                        V090WorkstationState(
                            trk = trk,
                            engineId = engId,
                            voiceAlloc = voiceAlloc,
                            takeover = takeover,
                            voiceSpread = voiceSpread,
                            lcdTone = lcdTone,
                            junoVca = junoVca,
                            junoVcfInv = junoVcfInv,
                            junoChorus = junoChorus,
                            junoLfoDly = junoLfoDly,
                            modDelta = modDelta,
                            joinDir = joinDir,
                            vitalisUsrBank = vitalisUsrBank,
                            vitalisOscMod = vitalisOscMod,
                            synced = true,
                        )
                    )
                }
                WorkstationSysEx.SUBOP_V090_MANUAL -> {
                    if (msg.size < WorkstationSysEx.V090_MANUAL_REPLY_BYTES) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val ok = (msg[8].toInt() and 0x7F) == 0
                    WorkstationSysExReply.V090ManualAck(trk = trk, ok = ok)
                }
                WorkstationSysEx.SUBOP_V090_QUICK_RECALL -> {
                    if (msg.size < WorkstationSysEx.V090_QUICK_RECALL_REPLY_BYTES) return null
                    val act = (msg[7].toInt() and 0x7F).coerceIn(0, 2)
                    val slot = (msg[8].toInt() and 0x7F).coerceIn(0, 3)
                    val ok = (msg[9].toInt() and 0x7F) == 0
                    val validMask = msg[10].toInt() and 0x0F
                    WorkstationSysExReply.V090QuickRecallAck(act = act, slot = slot, ok = ok, validMask = validMask)
                }
                WorkstationSysEx.SUBOP_V090_SET_CONFIG -> {
                    if (msg.size < 11) return null
                    val key = msg[7].toInt() and 0x7F
                    val value = msg[8].toInt() and 0x7F
                    val ok = (msg[9].toInt() and 0x7F) == 0
                    WorkstationSysExReply.V090ConfigAck(key = key, value = value, ok = ok)
                }
                WorkstationSysEx.SUBOP_V090_VITALIS_WAVE,
                WorkstationSysEx.SUBOP_V090_VITALIS_HARM,
                WorkstationSysEx.SUBOP_V090_VITALIS_AUDIO_WT -> {
                    if (msg.size < 10) return null
                    val sub = msg[6].toInt() and 0x7F
                    val slot = (msg[7].toInt() and 0x7F).coerceIn(0, 3)
                    val ok = (msg[msg.lastIndex - 1].toInt() and 0x7F) == 0
                    WorkstationSysExReply.V090VitalisAck(subop = sub, slot = slot, ok = ok)
                }
                else -> null
            }
        }
        WorkstationSysEx.CMD_VITALIS_DUAL -> {
            if (msg.size < 13) return null
            WorkstationSysExReply.VitalisDualState(
                act = msg[6].toInt() and 0x7F,
                trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                warpBMode = (msg[8].toInt() and 0x7F).coerceIn(0, 15),
                warpBAmt = (msg[9].toInt() and 0x7F).coerceIn(0, 100),
                smoothCubic = (msg[10].toInt() and 0x7F) != 0,
                chainOrder = (msg[11].toInt() and 0x7F).coerceIn(0, 1),
            )
        }
        WorkstationSysEx.CMD_LFO_CHAOS -> {
            if (msg.size < 13) return null
            WorkstationSysExReply.LfoChaosState(
                act = msg[6].toInt() and 0x7F,
                trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                lfoIdx = (msg[8].toInt() and 0x7F).coerceIn(0, 1),
                idx = (msg[9].toInt() and 0x7F).coerceIn(0, 15),
                x = (msg[10].toInt() and 0x7F).coerceIn(0, 100),
                y = (msg[11].toInt() and 0x7F).coerceIn(0, 100),
            )
        }
        WorkstationSysEx.CMD_DRAW_FLT -> {
            if (msg.size < 12) return null
            val act = msg[6].toInt() and 0x7F
            val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
            val bandOrOn = msg[8].toInt() and 0x7F
            val gainP50 = (msg[9].toInt() and 0x7F).coerceIn(0, 100)
            val q = (msg[10].toInt() and 0x7F).coerceIn(0, 100)
            val all16 = if (act == 2 && msg.size >= 28) {
                List(16) { i -> (msg[11 + i].toInt() and 0x7F).coerceIn(0, 100) }
            } else {
                emptyList()
            }
            WorkstationSysExReply.DrawFltState(act, trk, bandOrOn, gainP50, q, all16)
        }
        WorkstationSysEx.CMD_MB_NEURAL -> {
            if (msg.size < 13) return null
            val act = msg[6].toInt() and 0x7F
            if (act == 2) {
                WorkstationSysExReply.NeuralTimbreState(
                    trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                    styleId = msg[8].toInt() and 0x7F,
                    nnModel = (msg[9].toInt() and 0x7F).coerceIn(0, 4),
                    nnDrive = (msg[10].toInt() and 0x7F).coerceIn(0, 100),
                    nnBias = (msg[11].toInt() and 0x7F).coerceIn(0, 100),
                    ok = (msg[msg.lastIndex - 1].toInt() and 0x7F) == 0 || msg.size >= 24,
                )
            } else {
                if (msg.size < 17) return null
                WorkstationSysExReply.MbNeuralState(
                    act = act,
                    trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                    spltMode = (msg[8].toInt() and 0x7F).coerceIn(0, 2),
                    spltFreq = (msg[9].toInt() and 0x7F).coerceIn(0, 127),
                    loByp = (msg[10].toInt() and 0x7F) != 0,
                    convlIr = (msg[11].toInt() and 0x7F).coerceIn(0, 7),
                    convlDamp = (msg[12].toInt() and 0x7F).coerceIn(0, 100),
                    nnModel = (msg[13].toInt() and 0x7F).coerceIn(0, 4),
                    nnDrive = (msg[14].toInt() and 0x7F).coerceIn(0, 100),
                    nnBias = (msg[15].toInt() and 0x7F).coerceIn(0, 100),
                )
            }
        }
        WorkstationSysEx.CMD_VOCODER -> {
            if (msg.size < 10) return null
            val act = msg[6].toInt() and 0x7F
            val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
            val arg = msg[8].toInt() and 0x7F
            when (act) {
                WorkstationSysEx.SUBOP_VOCODER_LOAD_FILE -> WorkstationSysExReply.VocoderDeckState(
                    act = act,
                    trk = trk,
                    fmt = arg.coerceIn(0, 3),
                    micActive = false,
                    fileLoaded = true,
                    ok = true,
                )
                WorkstationSysEx.SUBOP_VOCODER_MIC_TOGGLE -> WorkstationSysExReply.VocoderDeckState(
                    act = act,
                    trk = trk,
                    fmt = 0,
                    micActive = arg != 0,
                    fileLoaded = false,
                    ok = true,
                    fromLcd = msg.size >= 11 && (msg[9].toInt() and 0x7F) == 2,
                )
                else -> WorkstationSysExReply.VocoderDeckState(
                    act = act,
                    trk = trk,
                    fmt = arg.coerceIn(0, 3),
                    micActive = msg.size >= 11 && (msg[9].toInt() and 0x7F) != 0,
                    fileLoaded = msg.size >= 12 && (msg[10].toInt() and 0x7F) != 0,
                    ok = true,
                )
            }
        }
        WorkstationSysEx.CMD_SCENE_MATRIX -> {
            if (msg.size < 11) return null
            val act = msg[6].toInt() and 0x7F
            if (act == 0) {
                val activeSceneRaw = msg[7].toInt() and 0x7F
                val activeScene = if (activeSceneRaw == 127) -1 else activeSceneRaw.coerceIn(0, 3)
                val quant = (msg[8].toInt() and 0x7F).coerceIn(0, 3)
                val payloadAfterQuant = msg.lastIndex - 9
                val ntrk = when {
                    payloadAfterQuant >= 48 -> 8
                    payloadAfterQuant >= 24 -> 4
                    else -> 0
                }
                if (ntrk > 0) {
                    val playingCols = List(ntrk) { t ->
                        val v = msg[9 + t].toInt() and 0x7F
                        if (v == 127) -1 else v.coerceIn(0, 3)
                    }
                    val queuedCols = List(ntrk) { t ->
                        val v = msg[9 + ntrk + t].toInt() and 0x7F
                        if (v == 127) -1 else v.coerceIn(0, 3)
                    }
                    val patternSlots = List(ntrk * 4) { idx ->
                        msg[9 + ntrk * 2 + idx].toInt() and 0x7F
                    }
                    return WorkstationSysExReply.SceneMatrixState(
                        act = 0,
                        trkOrScene = activeScene,
                        colOrVal = quant,
                        patSlot = 0,
                        playingCols = playingCols,
                        queuedCols = queuedCols,
                        patternSlots = patternSlots,
                        trackCount = ntrk,
                    )
                }
            }
            WorkstationSysExReply.SceneMatrixState(
                act = act,
                trkOrScene = msg[7].toInt() and 0x7F,
                colOrVal = msg[8].toInt() and 0x7F,
                patSlot = msg[9].toInt() and 0x7F,
            )
        }
        WorkstationSysEx.CMD_USER_DSP -> {
            if (msg.size < 12) return null
            WorkstationSysExReply.UserDspState(
                act = msg[6].toInt() and 0x7F,
                trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                paramIdx = (msg[8].toInt() and 0x7F).coerceIn(0, 7),
                value = msg[9].toInt() and 0x7F,
                mode = (msg[10].toInt() and 0x7F).coerceIn(0, 1),
            )
        }
        WorkstationSysEx.CMD_VAPRO -> {
            val sub = msg[6].toInt() and 0x7F
            if (sub != WorkstationSysEx.SUBOP_VAPRO_TRIVCO_SET && sub != WorkstationSysEx.SUBOP_VAPRO_TRIVCO_GET) {
                return null
            }
            if (msg.size < 18) return null
            WorkstationSysExReply.VaproTriVcoState(
                sub = sub,
                trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                state = VaproTriVcoUiState(
                    vco2Shape = (msg[8].toInt() and 0x7F).coerceIn(0, 127),
                    vco2Link = (msg[9].toInt() and 0x7F) != 0,
                    vco3Shape = (msg[10].toInt() and 0x7F).coerceIn(0, 127),
                    vco3Semi = ((msg[11].toInt() and 0x7F) - 24).coerceIn(-24, 24),
                    vco3Detune = (msg[12].toInt() and 0x7F).coerceIn(0, 127),
                    vco3Level = (msg[13].toInt() and 0x7F).coerceIn(0, 127),
                    noiseLevel = (msg[14].toInt() and 0x7F).coerceIn(0, 127),
                    xmod = (msg[15].toInt() and 0x7F).coerceIn(0, 127),
                    vco3Mode = (msg[16].toInt() and 0x7F).coerceIn(0, 2),
                ),
            )
        }
        WorkstationSysEx.CMD_MIDI_FILE -> {
            when (msg[6].toInt() and 0x7F) {
                WorkstationSysEx.SUBOP_MIDI_IMPORT_APPLY -> {
                    if (msg.size < 16) return null
                    val rc = msg[7].toInt() and 0x7F
                    val effTracks = msg[8].toInt() and 0x7F
                    val bpm = (msg[9].toInt() and 0x7F) or ((msg[10].toInt() and 0x7F) shl 7)
                    val maxSteps = (msg[11].toInt() and 0x7F) or ((msg[12].toInt() and 0x7F) shl 7)
                    val chainSections = msg[13].toInt() and 0x7F
                    val truncated = (msg[14].toInt() and 1) != 0
                    val notesPerTrack = when {
                        msg.size >= 32 -> List(8) { idx -> msg[15 + idx].toInt() and 0x7F }
                        msg.size >= 20 -> List(4) { idx -> msg[15 + idx].toInt() and 0x7F }
                        else -> emptyList()
                    }
                    val rolesPerTrack = when {
                        msg.size >= 32 -> List(8) { idx -> msg[23 + idx].toInt() and 0x7F }
                        msg.size >= 24 -> List(4) { idx -> msg[19 + idx].toInt() and 0x7F }
                        else -> emptyList()
                    }
                    WorkstationSysExReply.MidiFileImportAck(
                        ok = rc == 0,
                        statusCode = rc,
                        importedTracks = effTracks,
                        importedSteps = maxSteps,
                        bpmX10 = bpm * 10,
                        bpm = bpm,
                        chainSections = chainSections,
                        truncated = truncated,
                        notesPerTrack = notesPerTrack,
                        rolesPerTrack = rolesPerTrack,
                    )
                }
                WorkstationSysEx.SUBOP_MIDI_EXPORT_PREP -> {
                    if (msg.size < 14) return null
                    val okFlag = msg[7].toInt() and 0x7F
                    val totalBytes = ((msg[8].toInt() and 0x7F) shl 14) or
                        ((msg[9].toInt() and 0x7F) shl 7) or
                        (msg[10].toInt() and 0x7F)
                    val tracks = msg[11].toInt() and 0x7F
                    val bars = if (msg.size >= 15) {
                        (msg[12].toInt() and 0x7F) or ((msg[13].toInt() and 0x7F) shl 7)
                    } else {
                        msg[12].toInt() and 0x7F
                    }
                    val totalSteps = if (msg.size >= 17) {
                        (msg[14].toInt() and 0x7F) or ((msg[15].toInt() and 0x7F) shl 7)
                    } else {
                        0
                    }
                    var crc32 = 0L
                    if (msg.size >= 22) {
                        for (k in 0 until 5) {
                            crc32 = crc32 or (((msg[16 + k].toInt() and 0x7F).toLong()) shl (k * 7))
                        }
                    }
                    WorkstationSysExReply.MidiFileExportMeta(
                        ok = okFlag != 0,
                        statusCode = if (okFlag != 0) 0 else 1,
                        totalBytes = totalBytes,
                        tracks = tracks,
                        bars = bars,
                        totalSteps = totalSteps,
                        crc32 = crc32,
                    )
                }
                WorkstationSysEx.SUBOP_MIDI_CHUNK_XFER -> {
                    if (msg.size < 15) return null
                    val dir = msg[7].toInt() and 0x7F
                    val rc = msg[8].toInt() and 0x7F
                    if (dir == WorkstationSysEx.MIDI_DIR_READ) {
                        val offset = ((msg[9].toInt() and 0x7F) shl 14) or
                            ((msg[10].toInt() and 0x7F) shl 7) or
                            (msg[11].toInt() and 0x7F)
                        val rawLen = (msg[12].toInt() and 0x7F) or ((msg[13].toInt() and 0x7F) shl 7)
                        val payloadLen = (msg.lastIndex - 14).coerceAtLeast(0)
                        val data = if (payloadLen > 0 && rawLen > 0) {
                            WorkstationSysEx.unpack7Bit(msg, 14, payloadLen, expectedRawLength = rawLen)
                        } else {
                            ByteArray(0)
                        }
                        WorkstationSysExReply.MidiFileChunk(
                            dir = dir,
                            ok = rc == 0,
                            statusCode = rc,
                            offset = offset,
                            rawLength = rawLen,
                            data = data,
                        )
                    } else if (dir == WorkstationSysEx.MIDI_DIR_WRITE) {
                        val seq = (msg[9].toInt() and 0x7F) or ((msg[10].toInt() and 0x7F) shl 7)
                        val rxLen = ((msg[11].toInt() and 0x7F) shl 14) or
                            ((msg[12].toInt() and 0x7F) shl 7) or
                            (msg[13].toInt() and 0x7F)
                        WorkstationSysExReply.MidiFileChunk(
                            dir = dir,
                            ok = rc == 0,
                            statusCode = rc,
                            offset = rxLen,
                            rawLength = 0,
                            data = ByteArray(0),
                            seq = seq,
                            rxLen = rxLen,
                        )
                    } else {
                        null
                    }
                }
                WorkstationSysEx.SUBOP_MIDI_GM_CONFIG -> {
                    if (msg.size < 82) return null
                    val rc = msg[7].toInt() and 0x7F
                    val busEnabled = (msg[8].toInt() and 0x7F) != 0
                    val masterVol = (msg[9].toInt() and 0x7F).coerceIn(0, 127)
                    val activeVoices = (msg[10].toInt() and 0x7F).coerceIn(0, 32)
                    val muteMask = (msg[11].toInt() and 0x7F) or
                        ((msg[12].toInt() and 0x7F) shl 7) or
                        ((msg[13].toInt() and 0x03) shl 14)
                    val soloMask = (msg[14].toInt() and 0x7F) or
                        ((msg[15].toInt() and 0x7F) shl 7) or
                        ((msg[16].toInt() and 0x03) shl 14)
                    val modes = List(16) { ch -> (msg[17 + ch].toInt() and 0x7F).coerceIn(0, 9) }
                    val progs = List(16) { ch -> msg[33 + ch].toInt() and 0x7F }
                    val vols = List(16) { ch -> (msg[49 + ch].toInt() and 0x7F).coerceIn(0, 127) }
                    val pans = List(16) { ch -> ((msg[65 + ch].toInt() and 0x7F) - 64).coerceIn(-64, 63) }
                    WorkstationSysExReply.MidiFileGmConfigAck(
                        ok = rc == 0,
                        statusCode = rc,
                        busEnabled = busEnabled,
                        masterVol = masterVol,
                        activeVoices = activeVoices,
                        muteMask = muteMask,
                        soloMask = soloMask,
                        channelModes = modes,
                        channelProgs = progs,
                        channelVols = vols,
                        channelPans = pans,
                    )
                }
                else -> null
            }
        }
        WorkstationSysEx.CMD_PRESET_FX -> {
            if (msg.size < 10) return null
            val sub = msg[6].toInt() and 0x7F
            val ok = (msg[7].toInt() and 0x7F) == 0
            val mode = (msg[8].toInt() and 0x7F).coerceIn(0, 2)
            WorkstationSysExReply.PresetFxState(sub = sub, ok = ok, mode = mode)
        }
        WorkstationSysEx.CMD_VOXPRO_V2 -> {
            if (msg.size < 22) return null
            val sub = msg[6].toInt() and 0x7F
            val ok = (msg[7].toInt() and 0x7F) == 0
            val trk = (msg[8].toInt() and 0x7F).coerceIn(0, 7)
            WorkstationSysExReply.VoxPro2State(
                sub = sub,
                ok = ok,
                state = VoxPro2UiState(
                    trk = trk,
                    regMode = (msg[9].toInt() and 0x7F).coerceIn(0, 5),
                    articType = (msg[10].toInt() and 0x7F).coerceIn(0, 6),
                    diphthongId = (msg[11].toInt() and 0x7F).coerceIn(0, 7),
                    melismaIn = (msg[12].toInt() and 0x7F).coerceIn(0, 4),
                    melismaOut = (msg[13].toInt() and 0x7F).coerceIn(0, 3),
                    melismaAmt = (msg[14].toInt() and 0x7F).coerceIn(0, 127),
                    polyMode = (msg[15].toInt() and 0x7F).coerceIn(0, 2),
                    stagePan = (msg[16].toInt() and 0x7F).coerceIn(0, 127),
                    vibDelay = (msg[17].toInt() and 0x7F).coerceIn(0, 127),
                    vibRate = (msg[18].toInt() and 0x7F).coerceIn(0, 127),
                    vibDepth = (msg[19].toInt() and 0x7F).coerceIn(0, 127),
                    humanize = (msg[20].toInt() and 0x7F).coerceIn(0, 127),
                    synced = true,
                ),
            )
        }
        WorkstationSysEx.CMD_HYPER8_V2 -> {
            val sub = msg[6].toInt() and 0x7F
            val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
            when (sub) {
                0 -> {
                    if (msg.size < 23) return null
                    WorkstationSysExReply.Hyper8V2State(
                        sub = sub,
                        trk = trk,
                        summary = Hyper8V2UiState(
                            trk = trk,
                            fltMode = (msg[11].toInt() and 0x7F).coerceIn(0, 11),
                            fltCut = (msg[12].toInt() and 0x7F).coerceIn(0, 127),
                            fltRes = (msg[13].toInt() and 0x7F).coerceIn(0, 127),
                            fltEnv = (msg[14].toInt() and 0x7F).coerceIn(0, 127),
                            flt2Mode = (msg[15].toInt() and 0x7F).coerceIn(0, 4),
                            flt2Cut = (msg[16].toInt() and 0x7F).coerceIn(0, 127),
                            flt2Res = (msg[17].toInt() and 0x7F).coerceIn(0, 127),
                            flt2Drive = (msg[18].toInt() and 0x7F).coerceIn(0, 127),
                            flt2Env = (msg[19].toInt() and 0x7F).coerceIn(0, 127),
                            fltRoute = (msg[20].toInt() and 0x7F).coerceIn(0, 3),
                            fltMix = (msg[21].toInt() and 0x7F).coerceIn(0, 127),
                            synced = true,
                        ),
                    )
                }
                1 -> {
                    if (msg.size < 13) return null
                    WorkstationSysExReply.Hyper8V2State(
                        sub = sub,
                        trk = trk,
                        arg0 = (msg[8].toInt() and 0x7F).coerceIn(0, 11),
                        arg1 = (msg[9].toInt() and 0x7F).coerceIn(0, 4),
                        arg2 = (msg[10].toInt() and 0x7F).coerceIn(0, 3),
                        arg3 = (msg[11].toInt() and 0x7F).coerceIn(0, 127),
                    )
                }
                2 -> {
                    if (msg.size < 12) return null
                    WorkstationSysExReply.Hyper8V2State(
                        sub = sub,
                        trk = trk,
                        arg0 = (msg[8].toInt() and 0x7F).coerceIn(0, 4),
                        arg1 = (msg[9].toInt() and 0x7F).coerceIn(0, 6),
                        arg2 = ((msg[10].toInt() and 0x7F) - 64).coerceIn(-64, 63),
                    )
                }
                3 -> {
                    if (msg.size < 11) return null
                    WorkstationSysExReply.Hyper8V2State(
                        sub = sub,
                        trk = trk,
                        arg0 = msg[8].toInt() and 0x7F,
                        arg1 = msg[9].toInt() and 0x7F,
                    )
                }
                4 -> {
                    if (msg.size < 13) return null
                    WorkstationSysExReply.Hyper8V2State(
                        sub = sub,
                        trk = trk,
                        arg0 = (msg[8].toInt() and 0x7F).coerceIn(0, 7),
                        arg1 = (msg[9].toInt() and 0x7F).coerceIn(0, 95),
                        arg2 = (msg[10].toInt() and 0x7F).coerceIn(0, 127),
                        arg3 = (msg[11].toInt() and 0x7F).coerceIn(0, 127),
                    )
                }
                else -> null
            }
        }
        62.toByte() -> {
            if (msg.size < 14) return null
            val act = msg[6].toInt() and 0x7F
            if (act != 2 && act != 3) return null
            val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
            val engId = msg[8].toInt() and 0x7F
            val xDst = msg[9].toInt() and 0x7F
            val yDst = msg[10].toInt() and 0x7F
            val zDst = msg[11].toInt() and 0x7F
            val nCand = (msg[12].toInt() and 0x1F)
            val cands = ArrayList<Pair<Int, String>>(nCand)
            var off = 13
            for (i in 0 until nCand) {
                if (off + 7 > msg.size - 1) break
                val id = msg[off].toInt() and 0x7F
                val sb = StringBuilder(6)
                for (c in 0 until 6) {
                    val ch = msg[off + 1 + c].toInt() and 0x7F
                    if (ch in 32..126) sb.append(ch.toChar())
                }
                val lbl = sb.toString().trim().ifEmpty { "D$id" }
                cands.add(id to lbl)
                off += 7
            }
            WorkstationSysExReply.XyzEngineSchema(trk, engId, xDst, yDst, zDst, cands)
        }
        WorkstationSysEx.CMD_SMART_MUTATE -> {
            if (msg.size < 16) return null
            val trk = (msg[6].toInt() and 0x7F).coerceIn(0, 7)
            val maskLo = msg[7].toInt() and 0x7F
            val maskHi = msg[8].toInt() and 0x01
            val mask = (maskLo or (maskHi shl 7)) and 0xFF
            val inten = (msg[9].toInt() and 0x7F).coerceIn(5, 100)
            val guard = msg[10].toInt() and 0x07
            val undoCount = msg[11].toInt() and 0x7F
            val abActive = (msg[12].toInt() and 0x7F) != 0
            val origValid = (msg[13].toInt() and 0x7F) != 0
            val mutateCount = msg[14].toInt() and 0x7F
            WorkstationSysExReply.SmartMutateState(
                trk = trk,
                state = SmartMutateUiState(
                    groupMask = mask,
                    intensityPct = inten,
                    guardFlags = guard,
                    undoCount = undoCount,
                    abActive = abActive,
                    origValid = origValid,
                    mutateCount = mutateCount,
                ),
            )
        }
        WorkstationSysEx.CMD_LINEAR_MIDI -> {
            fun u14(idx: Int): Int =
                (msg[idx].toInt() and 0x7F) or ((msg[idx + 1].toInt() and 0x7F) shl 7)
            fun u28(idx: Int): Long =
                (msg[idx].toInt() and 0x7F).toLong() or
                    ((msg[idx + 1].toInt() and 0x7F).toLong() shl 7) or
                    ((msg[idx + 2].toInt() and 0x7F).toLong() shl 14) or
                    ((msg[idx + 3].toInt() and 0x7F).toLong() shl 21)

            when (msg[6].toInt() and 0x7F) {
                0 -> {
                    if (msg.size < 36) return null
                    WorkstationSysExReply.LinearMidiStatus(
                        loaded = (msg[7].toInt() and 0x7F) != 0,
                        state = (msg[8].toInt() and 0x7F).coerceIn(0, 2),
                        format = msg[9].toInt() and 0x7F,
                        numSources = (msg[10].toInt() and 0x7F).coerceIn(0, 16),
                        loopEnabled = (msg[11].toInt() and 0x7F) != 0,
                        tsNum = (msg[12].toInt() and 0x7F).coerceAtLeast(1),
                        tsDen = (msg[13].toInt() and 0x7F).coerceAtLeast(1),
                        ppqn = u14(14).coerceAtLeast(1),
                        curBar = u14(16),
                        totalBars = u14(18),
                        curBeat = msg[20].toInt() and 0x7F,
                        bpmX10 = u14(21),
                        loopStartBar = u14(23),
                        loopEndBar = u14(25),
                        curTick = u28(27),
                        totalTicks = u28(31),
                    )
                }
                1 -> {
                    if (msg.size < 10) return null
                    WorkstationSysExReply.LinearMidiTransportAck(
                        ok = (msg[7].toInt() and 0x7F) == 0,
                        state = (msg[8].toInt() and 0x7F).coerceIn(0, 2),
                    )
                }
                2 -> {
                    if (msg.size < 11) return null
                    WorkstationSysExReply.LinearMidiSeekAck(
                        ok = (msg[7].toInt() and 0x7F) == 0,
                        curBar = u14(8),
                    )
                }
                3 -> {
                    if (msg.size < 14) return null
                    WorkstationSysExReply.LinearMidiLoopAck(
                        ok = (msg[7].toInt() and 0x7F) == 0,
                        loopEnabled = (msg[8].toInt() and 0x7F) != 0,
                        loopStartBar = u14(9),
                        loopEndBar = u14(11),
                    )
                }
                4 -> {
                    if (msg.size < 10) return null
                    WorkstationSysExReply.LinearMidiRouteAck(
                        ok = (msg[7].toInt() and 0x7F) == 0,
                        srcIdx = (msg[8].toInt() and 0x7F).coerceIn(0, 15),
                    )
                }
                5 -> {
                    if (msg.size < 25) return null
                    val ok = (msg[7].toInt() and 0x7F) == 0
                    val si = (msg[8].toInt() and 0x7F).coerceIn(0, 15)
                    val used = (msg[9].toInt() and 0x7F) != 0
                    val dstMode = (msg[10].toInt() and 0x7F).coerceIn(0, 2)
                    val dstIdx = (msg[11].toInt() and 0x7F).coerceIn(0, 15)
                    val mute = (msg[12].toInt() and 0x7F) != 0
                    val solo = (msg[13].toInt() and 0x7F) != 0
                    val transpose = ((msg[14].toInt() and 0x7F) - 24).coerceIn(-24, 24)
                    val chRemap = (msg[15].toInt() and 0x7F).coerceIn(0, 15)
                    val program = msg[16].toInt() and 0x7F
                    val isDrum = (msg[17].toInt() and 0x7F) != 0
                    val primaryCh = (msg[18].toInt() and 0x7F).coerceIn(0, 15)
                    val noteCount = u28(19)
                    val nameSb = StringBuilder()
                    for (i in 23 until msg.lastIndex) {
                        val b = msg[i].toInt() and 0x7F
                        if (b == 0) break
                        if (b in 0x20..0x7E) nameSb.append(b.toChar())
                    }
                    val name = nameSb.toString().ifBlank { "Track ${si + 1}" }
                    WorkstationSysExReply.LinearMidiTrackInfo(
                        ok = ok,
                        source = LinearMidiSourceUiState(
                            srcIdx = si,
                            used = used,
                            dstMode = dstMode,
                            dstIdx = dstIdx,
                            mute = mute,
                            solo = solo,
                            transpose = transpose,
                            chRemap = chRemap,
                            program = program,
                            isDrum = isDrum,
                            primaryCh = primaryCh,
                            noteCount = noteCount,
                            name = name,
                        ),
                    )
                }
                6 -> {
                    if (msg.size < 10) return null
                    val act = msg[7].toInt() and 0x7F
                    val ok = (msg[8].toInt() and 0x7F) == 0
                    when (act) {
                        0 -> WorkstationSysExReply.LinearMidiUploadAck(act = 0, ok = ok)
                        1 -> {
                            if (msg.size < 16) return null
                            WorkstationSysExReply.LinearMidiUploadAck(
                                act = 1,
                                ok = ok,
                                seq = u14(9),
                                rxLen = u28(11),
                            )
                        }
                        2 -> {
                            if (msg.size < 13) return null
                            WorkstationSysExReply.LinearMidiUploadAck(
                                act = 2,
                                ok = ok,
                                numSources = (msg[9].toInt() and 0x7F).coerceIn(0, 16),
                                totalBars = u14(10),
                            )
                        }
                        else -> null
                    }
                }
                7 -> {
                    if (msg.size < 15) return null
                    WorkstationSysExReply.LinearMidiExtractAck(
                        ok = (msg[7].toInt() and 0x7F) == 0,
                        srcIdx = (msg[8].toInt() and 0x7F).coerceIn(0, 15),
                        dstTrk = (msg[9].toInt() and 0x7F).coerceIn(0, 7),
                        outSlen = u14(10),
                        outNotes = u14(12),
                    )
                }
                8 -> WorkstationSysExReply.LinearMidiUnloadAck(ok = (msg[7].toInt() and 0x7F) == 0)
                10 -> {
                    if (msg.size < 15) return null
                    val mm = (msg[8].toInt() and 0x7F) or
                        ((msg[9].toInt() and 0x7F) shl 7) or
                        ((msg[10].toInt() and 0x03) shl 14)
                    val sm = (msg[11].toInt() and 0x7F) or
                        ((msg[12].toInt() and 0x7F) shl 7) or
                        ((msg[13].toInt() and 0x03) shl 14)
                    WorkstationSysExReply.LinearMidiBatchMixAck(
                        ok = (msg[7].toInt() and 0x7F) == 0,
                        muteMask = mm,
                        soloMask = sm,
                    )
                }
                else -> null
            }
        }
        WorkstationSysEx.CMD_ARP_PRO -> {
            if (msg.size < 17) return null
            WorkstationSysExReply.ArpProState(
                trk = (msg[6].toInt() and 0x7F).coerceIn(0, 7),
                ratchProb = (msg[7].toInt() and 0x7F).coerceIn(0, 100),
                octProb = (msg[8].toInt() and 0x7F).coerceIn(0, 100),
                mutate = (msg[9].toInt() and 0x7F).coerceIn(0, 100),
                euclidK = (msg[10].toInt() and 0x7F).coerceIn(0, 16),
                histCnt = msg[11].toInt() and 0x7F,
                lastCap = msg[12].toInt() and 0x7F,
                stepLen = (msg[13].toInt() and 0x7F) or ((msg[14].toInt() and 0x7F) shl 7),
                undoValid = (msg[15].toInt() and 0x7F) != 0,
            )
        }
        WorkstationSysEx.CMD_FAUNA_V2 -> {
            val sub = msg[6].toInt() and 0x7F
            val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
            when (sub) {
                0 -> {
                    if (msg.size < 20) return null
                    WorkstationSysExReply.FaunaV2State(
                        sub = sub,
                        ok = true,
                        state = FaunaV2UiState(
                            trk = trk,
                            active = (msg[8].toInt() and 0x7F) != 0,
                            speciesB = (msg[9].toInt() and 0x7F).coerceIn(0, 36),
                            hybridMorph = (msg[10].toInt() and 0x7F).coerceIn(0, 127),
                            subharm = (msg[11].toInt() and 0x7F).coerceIn(0, 127),
                            chaos = (msg[12].toInt() and 0x7F).coerceIn(0, 127),
                            breathFire = (msg[13].toInt() and 0x7F).coerceIn(0, 127),
                            clickRattle = (msg[14].toInt() and 0x7F).coerceIn(0, 127),
                            phraseShape = (msg[15].toInt() and 0x7F).coerceIn(0, 127),
                            tractSize = (msg[16].toInt() and 0x7F).coerceIn(0, 127),
                            formantQ = (msg[17].toInt() and 0x7F).coerceIn(0, 127),
                            stereoW = (msg[18].toInt() and 0x7F).coerceIn(0, 127),
                            synced = true,
                        ),
                    )
                }
                1 -> {
                    if (msg.size < 12) return null
                    WorkstationSysExReply.FaunaV2State(
                        sub = sub,
                        ok = (msg[10].toInt() and 0x7F) == 0,
                        state = FaunaV2UiState(trk = trk),
                    )
                }
                2 -> {
                    if (msg.size < 10) return null
                    WorkstationSysExReply.FaunaV2State(
                        sub = sub,
                        ok = (msg[8].toInt() and 0x7F) == 0,
                        state = FaunaV2UiState(trk = trk),
                    )
                }
                else -> null
            }
        }
        WorkstationSysEx.CMD_V524_CTRL -> {
            val sub = msg[6].toInt() and 0x7F
            when (sub) {
                0 -> {
                    if (msg.size < 10) return null
                    WorkstationSysExReply.TransportPausedAck(
                        playing = (msg[7].toInt() and 1) != 0,
                        paused = (msg[8].toInt() and 1) != 0,
                    )
                }
                30 -> {
                    if (msg.size < 9) return null
                    when (msg[7].toInt() and 0x7F) {
                        2 -> {
                            if (msg.size < 22) return null
                            val actLo = (msg[10].toInt() and 0x7F) or ((msg[11].toInt() and 1) shl 7)
                            val actHi = (msg[12].toInt() and 0x7F) or ((msg[13].toInt() and 1) shl 7)
                            val accLo = (msg[14].toInt() and 0x7F) or ((msg[15].toInt() and 1) shl 7)
                            val accHi = (msg[16].toInt() and 0x7F) or ((msg[17].toInt() and 1) shl 7)
                            WorkstationSysExReply.SeqStep10PageSummary(
                                trk = (msg[8].toInt() and 0x7F).coerceIn(0, 7),
                                bank = msg[9].toInt() and 63,
                                activeMask = actLo or (actHi shl 8),
                                accentMask = accLo or (accHi shl 8),
                                seqIdx = (msg[18].toInt() and 0x7F) or ((msg[19].toInt() and 7) shl 7),
                                slen = (msg[20].toInt() and 0x7F) or ((msg[21].toInt() and 7) shl 7),
                            )
                        }
                        5 -> {
                            if (msg.size < 24) return null
                            WorkstationSysExReply.SeqStateSyncReply(
                                playing = (msg[8].toInt() and 1) != 0,
                                paused = (msg[9].toInt() and 1) != 0,
                                recMask8 = (msg[10].toInt() and 0x7F) or ((msg[11].toInt() and 1) shl 7),
                                bank = msg[12].toInt() and 63,
                                slen = (msg[13].toInt() and 0x7F) or ((msg[14].toInt() and 7) shl 7),
                                sidx = (msg[15].toInt() and 0x7F) or ((msg[16].toInt() and 7) shl 7),
                                bpm = (msg[17].toInt() and 0x7F) or ((msg[18].toInt() and 7) shl 7),
                                arbMask = msg[19].toInt() and 0x7F,
                                npuGrooveActive = (msg[20].toInt() and 1) != 0,
                                grooveFeelIdx = msg[21].toInt() and 15,
                                grooveIntensity = msg[22].toInt() and 0x7F,
                            )
                        }
                        else -> null
                    }
                }
                32 -> {
                    if (msg.size < 14) return null
                    WorkstationSysExReply.ChordCondReply(
                        enabled = (msg[7].toInt() and 1) != 0,
                        followMask = (msg[8].toInt() and 0x7F) or ((msg[9].toInt() and 1) shl 7),
                        presetIdx = msg[10].toInt() and 7,
                        curSlot = msg[11].toInt() and 15,
                        count = msg[12].toInt() and 31,
                    )
                }
                33 -> {
                    if (msg.size < 15) return null
                    WorkstationSysExReply.CanonPolyMpeReply(
                        sub = msg[7].toInt() and 7,
                        trk = (msg[8].toInt() and 0x7F).coerceIn(0, 7),
                        canonOn = (msg[9].toInt() and 1) != 0,
                        polyNum = msg[10].toInt() and 31,
                        polyDen = msg[11].toInt() and 31,
                        mpeCount = msg[12].toInt() and 0x7F,
                    )
                }
                35 -> {
                    if (msg.size < 12 || (msg[7].toInt() and 0x7F) != 1) return null
                    WorkstationSysExReply.GrooveFeelReply(
                        feelIdx = msg[8].toInt() and 15,
                        intensity = msg[9].toInt() and 0x7F,
                        npuActive = (msg[10].toInt() and 1) != 0,
                    )
                }
                9 -> {
                    if (msg.size < 10 + 16 * 3) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val activeCnt = msg[8].toInt() and 0x7F
                    val list = mutableListOf<ModxCordUiState>()
                    for (k in 0 until 16) {
                        val base = 9 + k * 3
                        val src = msg[base].toInt() and 0x7F
                        val dstRaw = msg[base + 1].toInt() and 0x7F
                        val dst = dstRaw and 0x1F
                        val scene = ((dstRaw ushr 5) and 3).coerceIn(0, 2)
                        val amt = ((msg[base + 2].toInt() and 0x7F) * 2 - 100).coerceIn(-100, 100)
                        if (src > 0 && dst > 0 && amt != 0) {
                            list.add(ModxCordUiState(slot = k, src = src, dst = dst, amt = amt, scene = scene))
                        }
                    }
                    WorkstationSysExReply.ModxCordsState(trk = trk, activeCount = activeCnt, cords = list)
                }
                13 -> {
                    if (msg.size < 16) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val v1o = (msg[8].toInt() and 7).coerceIn(0, 4)
                    val v2o = (msg[9].toInt() and 7).coerceIn(0, 4)
                    val v3o = (msg[10].toInt() and 7).coerceIn(0, 4)
                    val svfLo = msg[11].toInt() and 0x7F
                    val sh = msg[12].toInt() and 0x7F
                    val lfo2 = msg[13].toInt() and 0x7F
                    val env2 = msg[14].toInt() and 0x7F
                    val hasExt = msg.size >= 23
                    val hi = if (hasExt) (msg[21].toInt() and 0x7F) else 0
                    WorkstationSysExReply.ModxCfgState(
                        ModxCfgUiState(
                            trk = trk,
                            vco1Oct = v1o,
                            vco2Oct = v2o,
                            vco3Oct = v3o,
                            svfMode = svfLo or (((hi ushr 0) and 1) shl 7),
                            shRate = sh,
                            lfo2Rate = lfo2,
                            env2Dec = env2,
                            cp3Drive = if (hasExt) ((msg[15].toInt() and 0x7F) or (((hi ushr 1) and 1) shl 7)) else 0,
                            vcoCfg = if (hasExt) ((msg[16].toInt() and 0x7F) or (((hi ushr 2) and 1) shl 7)) else 0x14,
                            slopeCfg = if (hasExt) ((msg[17].toInt() and 0x7F) or (((hi ushr 3) and 1) shl 7)) else 0x08,
                            rungCfg = if (hasExt) ((msg[18].toInt() and 0x7F) or (((hi ushr 4) and 1) shl 7)) else 0x14,
                            seq960Cfg = if (hasExt) ((msg[19].toInt() and 0x7F) or (((hi ushr 5) and 1) shl 7)) else 0x47,
                            seq960Skip = if (hasExt) ((msg[20].toInt() and 0x7F) or (((hi ushr 6) and 1) shl 7)) else 0,
                            synced = true,
                        )
                    )
                }
                17 -> {
                    if (msg.size < 25) return null
                    val act = msg[7].toInt() and 3
                    val trk = (msg[8].toInt() and 0x7F).coerceIn(0, 7)
                    val custom = (msg[9].toInt() and 1) != 0
                    val bands = List(14) { i -> (msg[10 + i].toInt() and 0x7F).coerceIn(0, 127) }
                    WorkstationSysExReply.Ffb914State(act = act, trk = trk, custom = custom, bands = bands)
                }
                18 -> {
                    if (msg.size < 10) return null
                    WorkstationSysExReply.ModxMutateAck(
                        trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                        activeCount = msg[8].toInt() and 0x7F,
                    )
                }
                46 -> {
                    if (msg.size < 11) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val en = (msg[8].toInt() and 1) != 0
                    val pos = msg[9].toInt() and 0x7F
                    val hasExt = msg.size >= 21
                    val modAmt = if (hasExt) (msg[10].toInt() and 0x7F) - 64 else 0
                    val tgtVtl = hasExt && (msg[11].toInt() and 1) != 0
                    val slots = if (hasExt) List(8) { i -> msg[12 + i].toInt() and 0x7F } else List(8) { it * 4 }
                    WorkstationSysExReply.WaveScanState(
                        com.quixotic7.remotefm1.ui.faceplate.deck.WaveScanUiState(
                            trk = trk, targetVtl = tgtVtl, enabled = en, pos = pos, modAmt = modAmt, slots = slots, synced = true,
                        )
                    )
                }
                52 -> {
                    if (msg.size < 10) return null
                    WorkstationSysExReply.MosaicEmbedStatus(ready = (msg[7].toInt() and 1) != 0, count = msg[8].toInt() and 0x7F)
                }
                64 -> {
                    if (msg.size < 12) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val act = msg[8].toInt() and 3
                    if (act == 1 && msg.size >= 17) {
                        WorkstationSysExReply.WseqStepState(
                            trk = trk, usrIdx = msg[9].toInt() and 3, step = msg[10].toInt() and 15,
                            wave = msg[11].toInt() and 0x7F, semi = (msg[12].toInt() and 0x7F) - 24,
                            lvl = msg[13].toInt() and 15, xf = msg[14].toInt() and 3, durQ4 = msg[15].toInt() and 0x7F,
                        )
                    } else {
                        WorkstationSysExReply.WseqCfgState(
                            trk = trk, usrIdx = msg[9].toInt() and 3,
                            syncDiv = msg[10].toInt() and 7, seqLen = (msg[11].toInt() and 0x7F).coerceIn(1, 16),
                        )
                    }
                }
                65 -> {
                    if (msg.size < 10) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val act = msg[8].toInt() and 3
                    if (act == 1 && msg.size >= 21) {
                        WorkstationSysExReply.SeedsWpState(
                            trk = trk, wpIdx = msg[9].toInt() and 3,
                            r4 = List(4) { i -> msg[10 + i].toInt() and 0x7F },
                            a4 = List(4) { i -> msg[14 + i].toInt() and 0x7F },
                            modDepth = msg[18].toInt() and 0x7F, color = msg[19].toInt() and 0x7F,
                        )
                    } else if (msg.size >= 24) {
                        val ms4 = List(4) { i -> (msg[15 + i * 2].toInt() and 0x7F) or ((msg[16 + i * 2].toInt() and 0x7F) shl 7) }
                        WorkstationSysExReply.SeedsCfgState(
                            trk = trk, customWpEn = (msg[9].toInt() and 1) != 0, autoTraj = (msg[10].toInt() and 1) != 0,
                            loopMode = msg[11].toInt() and 3, envMode = msg[12].toInt() and 3,
                            decay = msg[13].toInt() and 0x7F, spread = msg[14].toInt() and 0x7F, ms4 = ms4,
                        )
                    } else null
                }
                66 -> {
                    if (msg.size < 28) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    WorkstationSysExReply.VectorEnvState(
                        com.quixotic7.remotefm1.ui.faceplate.deck.VectorEnvUiState(
                            trk = trk, enabled = (msg[9].toInt() and 1) != 0, loopMode = msg[10].toInt() and 3,
                            xs = List(4) { i -> (msg[11 + i].toInt() and 0x7F) - 64 },
                            ys = List(4) { i -> (msg[15 + i].toInt() and 0x7F) - 64 },
                            ms = List(4) { i -> (msg[19 + i * 2].toInt() and 0x7F) or ((msg[20 + i * 2].toInt() and 0x7F) shl 7) },
                            synced = true,
                        )
                    )
                }
                67 -> {
                    if (msg.size < 20) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    WorkstationSysExReply.TonewheelB3State(
                        com.quixotic7.remotefm1.ui.faceplate.deck.TonewheelB3UiState(
                            trk = trk, customEn = (msg[8].toInt() and 1) != 0,
                            bars = List(9) { i -> (msg[9 + i].toInt() and 0x7F).coerceIn(0, 8) },
                            cvOverride = msg[18].toInt() and 7, leslieMic = msg[19].toInt() and 3, synced = true,
                        )
                    )
                }
                68 -> {
                    if (msg.size < 18) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    WorkstationSysExReply.SubharmDivState(
                        com.quixotic7.remotefm1.ui.faceplate.deck.SubharmDivUiState(
                            trk = trk, customEn = (msg[8].toInt() and 1) != 0,
                            divs = List(4) { i -> (msg[9 + i].toInt() and 0x7F).coerceIn(1, 16) },
                            lvls = List(4) { i -> msg[13 + i].toInt() and 0x7F }, synced = true,
                        )
                    )
                }
                69 -> {
                    if (msg.size < 12) return null
                    WorkstationSysExReply.ConvlIrStatus(
                        trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                        selectedIr = msg[9].toInt() and 0x7F,
                        loadedMask = msg[10].toInt() and 0x0F,
                    )
                }
                70 -> {
                    if (msg.size < 13) return null
                    val trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7)
                    val act = msg[8].toInt() and 0x7F
                    if (act == 2 && msg.size >= 16) {
                        WorkstationSysExReply.NoteLockStatus(
                            trk = trk,
                            pc12 = (msg[9].toInt() and 0x7F).coerceIn(0, 11),
                            entry = com.quixotic7.remotefm1.ui.faceplate.deck.NoteLockEntry(
                                enabled = (msg[10].toInt() and 1) != 0,
                                cut = (msg[11].toInt() and 0x7F) - 64,
                                shp = (msg[12].toInt() and 0x7F) - 64,
                                pan = (msg[13].toInt() and 0x7F) - 64,
                                dec = (msg[14].toInt() and 0x7F) - 64,
                            ),
                        )
                    } else {
                        WorkstationSysExReply.FlavourStatus(
                            trk = trk,
                            flavour = (msg[9].toInt() and 0x7F).coerceIn(0, 100),
                            sssEnabled = (msg[10].toInt() and 1) != 0,
                            lockMask = (msg[11].toInt() and 0x7F) or ((msg[12].toInt() and 0x1F) shl 7),
                        )
                    }
                }
                else -> null
            }
        }
        96.toByte() -> {
            if (msg.size < 12) return null
            WorkstationSysExReply.MorphoRdState(
                com.quixotic7.remotefm1.ui.faceplate.deck.MorphoRdUiState(
                    trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                    impact = msg[8].toInt() and 0x7F, traj = msg[9].toInt() and 3, manualPos = msg[10].toInt() and 0x7F, synced = true,
                )
            )
        }
        98.toByte() -> {
            if (msg.size < 13) return null
            WorkstationSysExReply.GuitarArticState(
                com.quixotic7.remotefm1.ui.faceplate.deck.GuitarArticUiState(
                    trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                    tech = msg[8].toInt() and 0x7F, pickPos = msg[9].toInt() and 0x7F, depth = msg[10].toInt() and 0x7F, flags = msg[11].toInt() and 15, synced = true,
                )
            )
        }
        else -> null
    }
}

/** Pure Kotlin wavetable interpolation, preset generation, and Op 118 chunk streaming helpers for Vitalis. */
enum class VitalisWavePreset(val label: String) {
    SINE("Sine"),
    SAW("Saw"),
    SQUARE("Square"),
    FOLD("Fold"),
}

object VitalisWavetableMath {
    const val WAVE_SAMPLES = 256
    const val WAVE_CHUNK_SIZE = 16
    const val WAVE_CHUNKS = WAVE_SAMPLES / WAVE_CHUNK_SIZE // 16
    const val HARM_COUNT = 64
    const val HARM_CHUNK_SIZE = 16
    const val HARM_CHUNKS = HARM_COUNT / HARM_CHUNK_SIZE // 4
    const val DEFAULT_NODE_COUNT = 32

    /** Generates normalized control node values (`-1f..1f`) for [preset]. */
    fun presetWaveNodes(preset: VitalisWavePreset, nodeCount: Int = DEFAULT_NODE_COUNT): FloatArray {
        val count = nodeCount.coerceAtLeast(2)
        return FloatArray(count) { i ->
            val phase = i.toFloat() / (count - 1).toFloat()
            when (preset) {
                VitalisWavePreset.SINE -> sin(phase * 2.0 * PI).toFloat()
                VitalisWavePreset.SAW -> (1f - 2f * phase).coerceIn(-1f, 1f)
                VitalisWavePreset.SQUARE -> if (phase < 0.5f) 0.92f else -0.92f
                VitalisWavePreset.FOLD -> sin(sin(phase * 2.0 * PI) * 2.6).toFloat()
            }.coerceIn(-1f, 1f)
        }
    }

    /** Linearly interpolates [nodes] (`-1f..1f`) into 256 signed 14-bit samples (`-8192..8191`). */
    fun interpolateNodesTo256(nodes: FloatArray): IntArray {
        val out = IntArray(WAVE_SAMPLES)
        if (nodes.isEmpty()) return out
        if (nodes.size == 1) {
            val v = (nodes[0].coerceIn(-1f, 1f) * 8191f).roundToInt().coerceIn(-8192, 8191)
            out.fill(v)
            return out
        }
        val maxIdx = nodes.lastIndex
        for (i in 0 until WAVE_SAMPLES) {
            val pos = i.toFloat() * maxIdx.toFloat() / (WAVE_SAMPLES - 1).toFloat()
            val idx0 = pos.toInt().coerceIn(0, maxIdx)
            val idx1 = (idx0 + 1).coerceAtMost(maxIdx)
            val frac = pos - idx0
            val y = nodes[idx0] * (1f - frac) + nodes[idx1] * frac
            out[i] = (y.coerceIn(-1f, 1f) * 8191f).roundToInt().coerceIn(-8192, 8191)
        }
        return out
    }

    /** Overload accepting List<Float>. */
    fun interpolateNodesTo256(nodes: List<Float>): IntArray =
        interpolateNodesTo256(FloatArray(nodes.size) { nodes[it] })

    /** Encodes a 256-sample waveform into 16 `Op 118 subop 4` SysEx chunk frames. */
    fun buildWaveChunkFrames(slot: Int, frame: Int, samples256: IntArray): List<ByteArray> =
        (0 until WAVE_CHUNKS).map { chunk ->
            val slice = IntArray(WAVE_CHUNK_SIZE) { i ->
                val idx = chunk * WAVE_CHUNK_SIZE + i
                if (idx < samples256.size) samples256[idx] else 0
            }
            WorkstationSysEx.vitalisWriteWaveChunk(slot, frame, chunk, slice)
        }

    /** Generates 64 harmonic magnitudes (`0..127`) for [preset]. */
    fun presetHarmonics(preset: VitalisWavePreset, count: Int = HARM_COUNT): IntArray {
        val n = count.coerceAtLeast(1)
        return IntArray(n) { k ->
            when (preset) {
                VitalisWavePreset.SINE -> if (k == 0) 127 else 0
                VitalisWavePreset.SAW -> (127.0 / (k + 1)).roundToInt().coerceIn(0, 127)
                VitalisWavePreset.SQUARE -> if (k % 2 == 0) (127.0 / (k + 1)).roundToInt().coerceIn(0, 127) else 0
                VitalisWavePreset.FOLD -> {
                    val harmonic = k + 1
                    val raw = abs(sin(harmonic * 0.72)) * (127.0 / sqrt(harmonic.toDouble()))
                    raw.roundToInt().coerceIn(0, 127)
                }
            }
        }
    }

    /** Encodes 64 harmonic magnitudes (`0..127`) into 4 `Op 118 subop 5` SysEx chunk frames. */
    fun buildHarmChunkFrames(slot: Int, frame: Int, mags64: IntArray): List<ByteArray> =
        (0 until HARM_CHUNKS).map { chunk ->
            val slice = IntArray(HARM_CHUNK_SIZE) { i ->
                val idx = chunk * HARM_CHUNK_SIZE + i
                if (idx < mags64.size) mags64[idx] else 0
            }
            WorkstationSysEx.vitalisWriteHarmChunk(slot, frame, chunk, slice)
        }

    /** Overload accepting List<Int>. */
    fun buildHarmChunkFrames(slot: Int, frame: Int, mags64: List<Int>): List<ByteArray> =
        buildHarmChunkFrames(slot, frame, IntArray(mags64.size) { mags64[it] })
}

/** One selectable FrankenLucca Unleashed synthesis engine (firmware ID 0..84, skipping retired DIGITAL=1). */
@Immutable
data class FrankenLuccaEngine(val id: Int, val name: String, val family: String)

data class FrankenLuccaFamily(val title: String, val engines: List<FrankenLuccaEngine>)

/** All 69 consolidated FrankenLucca Unleashed engines grouped in 8 Flagship-First families (`engines.c` ENGINE_ORDER). */
val FRANKENLUCCA_ENGINE_FAMILIES: List<FrankenLuccaFamily> = listOf(
    FrankenLuccaFamily(
        "Flagship Hybrid & Wavetable",
        listOf(
            FrankenLuccaEngine(53, "SURGE", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(61, "VITALIS", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(29, "WAVE", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(55, "HYPER8", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(57, "SEEDS", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(70, "SPECTRA", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(17, "WSEQ", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(22, "VECTOR", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(15, "VPS", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(21, "TERRAIN", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(68, "MOSAIC", "Flagship Hybrid & Wavetable"),
        ),
    ),
    FrankenLuccaFamily(
        "Virtual Analog & Classics",
        listOf(
            FrankenLuccaEngine(32, "P5", "Virtual Analog & Classics"),
            FrankenLuccaEngine(48, "POLY-600", "Virtual Analog & Classics"),
            FrankenLuccaEngine(26, "J-106", "Virtual Analog & Classics"),
            FrankenLuccaEngine(18, "CS-POLY", "Virtual Analog & Classics"),
            FrankenLuccaEngine(56, "VA PRO", "Virtual Analog & Classics"),
            FrankenLuccaEngine(41, "SVF-ANALOG", "Virtual Analog & Classics"),
            FrankenLuccaEngine(42, "BASS-DRIVE", "Virtual Analog & Classics"),
            FrankenLuccaEngine(59, "BS-MONO", "Virtual Analog & Classics"),
            FrankenLuccaEngine(44, "RODEO", "Virtual Analog & Classics"),
            FrankenLuccaEngine(45, "MARE", "Virtual Analog & Classics"),
            FrankenLuccaEngine(0, "ANALOG", "Virtual Analog & Classics"),
            FrankenLuccaEngine(16, "STRINGS", "Virtual Analog & Classics"),
            FrankenLuccaEngine(23, "SID", "Virtual Analog & Classics"),
            FrankenLuccaEngine(3, "LOFI", "Virtual Analog & Classics"),
        ),
    ),
    FrankenLuccaFamily(
        "FM, Phase & Chaos",
        listOf(
            FrankenLuccaEngine(46, "FMX", "FM, Phase & Chaos"),
            FrankenLuccaEngine(12, "FM6", "FM, Phase & Chaos"),
            FrankenLuccaEngine(31, "TONE", "FM, Phase & Chaos"),
            FrankenLuccaEngine(27, "CZ", "FM, Phase & Chaos"),
            FrankenLuccaEngine(77, "CHEBYSHEV", "FM, Phase & Chaos"),
            FrankenLuccaEngine(71, "TZFM-LPG", "FM, Phase & Chaos"),
            FrankenLuccaEngine(69, "ATTRACTOR", "FM, Phase & Chaos"),
        ),
    ),
    FrankenLuccaFamily(
        "Physical Modeling, Winds & Keys",
        listOf(
            FrankenLuccaEngine(58, "FRODHES", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(7, "TONEWHEEL", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(85, "TAPE-TRON", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(89, "PIANO-PM", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(51, "PHYS 2", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(72, "WIND-BOW", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(74, "BRASS-LIP", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(82, "PLATE-2D", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(86, "COLLIDE-NL", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(37, "RINGS", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(36, "ELEM", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(38, "BRAIDS", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(66, "SCANNED", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(65, "PULSAR", "Physical Modeling, Winds & Keys"),
        ),
    ),
    FrankenLuccaFamily(
        "Granular, Sampler & Vocoder",
        listOf(
            FrankenLuccaEngine(50, "GRNSM", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(39, "BEADS", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(4, "SAMPLE", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(13, "SLICE", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(60, "GRIMM", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(52, "VOX PRO", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(54, "LYRIC-VOX", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(79, "LPC-BEND", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(19, "DRONE", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(47, "HYBRID", "Granular, Sampler & Vocoder"),
        ),
    ),
    FrankenLuccaFamily(
        "Bio-Acoustic, Organic & Percussion",
        listOf(
            FrankenLuccaEngine(62, "FAUNA", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(73, "TEXTURA", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(64, "NOISE PRO", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(34, "DRUM-X", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(40, "HEX", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(10, "DRUM", "Bio-Acoustic, Organic & Percussion"),
        ),
    ),
    FrankenLuccaFamily(
        "Modular, AI & User WASM",
        listOf(
            FrankenLuccaEngine(35, "PLAITS", "Modular, AI & User WASM"),
            FrankenLuccaEngine(88, "MODULAR-X", "Modular, AI & User WASM"),
            FrankenLuccaEngine(67, "NEURAL", "Modular, AI & User WASM"),
            FrankenLuccaEngine(84, "RAVE-AI", "Modular, AI & User WASM"),
            FrankenLuccaEngine(63, "USER DSP", "Modular, AI & User WASM"),
        ),
    ),
    FrankenLuccaFamily(
        "Spectral & Experimental",
        listOf(
            FrankenLuccaEngine(75, "SUBHARM", "Spectral & Experimental"),
            FrankenLuccaEngine(76, "GENDYN", "Spectral & Experimental"),
            FrankenLuccaEngine(78, "GLISSON", "Spectral & Experimental"),
            FrankenLuccaEngine(80, "BYTEBEAT", "Spectral & Experimental"),
            FrankenLuccaEngine(81, "PHASE-VOC", "Spectral & Experimental"),
            FrankenLuccaEngine(83, "WAVELET", "Spectral & Experimental"),
            FrankenLuccaEngine(87, "SWARM-3D", "Spectral & Experimental"),
            FrankenLuccaEngine(90, "ADDITIVE-64", "Spectral & Experimental"),
            FrankenLuccaEngine(91, "WASSERSTEIN", "Spectral & Experimental"),
            FrankenLuccaEngine(92, "PHISEM", "Spectral & Experimental"),
            FrankenLuccaEngine(93, "ITER-MOD", "Spectral & Experimental"),
            FrankenLuccaEngine(94, "QUANTUM", "Spectral & Experimental"),
            FrankenLuccaEngine(95, "PORT-HAM", "Spectral & Experimental"),
            FrankenLuccaEngine(96, "MORPHO-RD", "Spectral & Experimental"),
        ),
    ),
)

val FRANKENLUCCA_RETIRED_ENGINE_IDS: Set<Int> = setOf(
    2, 3, 5, 6, 8, 9, 11, 14, 20, 24, 25, 28, 30, 31, 33, 41, 42, 43, 44, 46, 47, 49, 67
)

fun isRetiredFrankenLuccaEngine(id: Int): Boolean = id in FRANKENLUCCA_RETIRED_ENGINE_IDS

val FRANKENLUCCA_ENGINES: List<FrankenLuccaEngine> =
    FRANKENLUCCA_ENGINE_FAMILIES.flatMap { it.engines }.filterNot { isRetiredFrankenLuccaEngine(it.id) }

/** Maps all 23 retired legacy engine IDs to their consolidated parent engine ID (`core.h ul_engine_resolve_alias`). */
fun resolveFrankenLuccaEngineAlias(id: Int): Int = when (id) {
    2 -> 27   // PHASE -> CZ
    3 -> 23   // LOFI -> SID
    5 -> 52   // VOICE -> VOX PRO
    6 -> 56   // TRIO -> VA PRO
    8 -> 50   // GRAIN -> GRNSM
    9 -> 51   // PHYS -> PHYS 2
    11 -> 64  // NOISE -> NOISE PRO
    14 -> 4   // ADPCM -> SAMPLE
    20 -> 56  // SUPER -> VA PRO
    24 -> 32  // PROPHET -> P5
    25 -> 35  // PL:LIT -> PLAITS
    28 -> 59  // ACID -> BS-MONO
    30 -> 50  // STRETCH -> GRNSM
    31 -> 55  // TONE -> HYPER8
    33 -> 70  // ADDTV -> SPECTRA
    41 -> 56  // SVF-ANALOG -> VA PRO
    42 -> 59  // BASS-DRIVE -> BS-MONO
    43 -> 16  // ENSEMB -> STRINGS
    44 -> 56  // RODEO -> VA PRO
    46 -> 55  // FMX -> HYPER8
    47 -> 53  // HYBRID -> SURGE
    49 -> 29  // DWAVE -> WAVE
    67 -> 84  // NEURAL -> RAVE-AI
    else -> id
}

fun frankenLuccaEngineById(id: Int?): FrankenLuccaEngine? =
    if (id == null) null else FRANKENLUCCA_ENGINES.firstOrNull { it.id == id }

fun stepFrankenLuccaEngineId(currentId: Int?, dir: Int): Int {
    val resolved = currentId?.let { resolveFrankenLuccaEngineAlias(it) }
    val idx = if (resolved == null) 0 else FRANKENLUCCA_ENGINES.indexOfFirst { it.id == resolved }.coerceAtLeast(0)
    val step = if (dir < 0) -1 else 1
    val next = (idx + step + FRANKENLUCCA_ENGINES.size) % FRANKENLUCCA_ENGINES.size
    return FRANKENLUCCA_ENGINES[next].id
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
    var waveScanH8 by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.WaveScanUiState(targetVtl = false))
    var waveScanVtl by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.WaveScanUiState(targetVtl = true))
    var mosaicEmbedReady by mutableStateOf(false)
    var mosaicEmbedCount by mutableIntStateOf(0)
    var wseqState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.WseqCfgUiState())
    var seedsState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.SeedsCfgUiState())
    var vectorEnvState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.VectorEnvUiState())
    var b3State by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.TonewheelB3UiState())
    var subharmState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.SubharmDivUiState())
    var morphoRdState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.MorphoRdUiState())
    var guitarArticState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.GuitarArticUiState())
    var corePagesState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.CorePagesUiState())
    var convlIrState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.ConvlIrUiState())
    var flavourLocksState by mutableStateOf(com.quixotic7.remotefm1.ui.faceplate.deck.FlavourLocksUiState())
    var modRings by mutableStateOf(FloatArray(16))
    var fxMasterTelem by mutableStateOf(FxMasterTelemUi())
    var quickJumpPages by mutableStateOf<List<com.quixotic7.remotefm1.ui.faceplate.deck.CorePageSummary>>(emptyList())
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
                convlIrState = com.quixotic7.remotefm1.ui.faceplate.deck.ConvlIrUiState(reply.trk, reply.selectedIr, reply.loadedMask)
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
