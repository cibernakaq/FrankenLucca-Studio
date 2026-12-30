// SPDX-License-Identifier: MPL-2.0 OR GPL-3.0-only
// FL-Provenance: ORIGINAL_SOLO_AUTHORED
// Extracted from FaceplateState.kt (Wave R2 — provenance & modularity isolation).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.roundToInt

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

