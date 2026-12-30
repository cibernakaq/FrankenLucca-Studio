// SPDX-License-Identifier: MPL-2.0 OR GPL-3.0-only
// FL-Provenance: ORIGINAL_SOLO_AUTHORED
// Extracted from FaceplateState.kt (Wave R2 — provenance & modularity isolation).
package com.quixotic7.remotefm1.ui.faceplate

import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.preset.PresetSysExReply
import com.quixotic7.remotefm1.ui.faceplate.protocol.*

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
    data class WaveScanState(val state: com.quixotic7.remotefm1.ui.faceplate.protocol.WaveScanUiState) : WorkstationSysExReply()
    data class MosaicEmbedStatus(val ready: Boolean, val count: Int) : WorkstationSysExReply()
    data class WseqCfgState(val trk: Int, val usrIdx: Int, val syncDiv: Int, val seqLen: Int) : WorkstationSysExReply()
    data class WseqStepState(val trk: Int, val usrIdx: Int, val step: Int, val wave: Int, val semi: Int, val lvl: Int, val xf: Int, val durQ4: Int) : WorkstationSysExReply()
    data class SeedsCfgState(val trk: Int, val customWpEn: Boolean, val autoTraj: Boolean, val loopMode: Int, val envMode: Int, val decay: Int, val spread: Int, val ms4: List<Int>) : WorkstationSysExReply()
    data class SeedsWpState(val trk: Int, val wpIdx: Int, val r4: List<Int>, val a4: List<Int>, val modDepth: Int, val color: Int) : WorkstationSysExReply()
    data class VectorEnvState(val state: com.quixotic7.remotefm1.ui.faceplate.protocol.VectorEnvUiState) : WorkstationSysExReply()
    data class TonewheelB3State(val state: com.quixotic7.remotefm1.ui.faceplate.protocol.TonewheelB3UiState) : WorkstationSysExReply()
    data class SubharmDivState(val state: com.quixotic7.remotefm1.ui.faceplate.protocol.SubharmDivUiState) : WorkstationSysExReply()
    data class MorphoRdState(val state: com.quixotic7.remotefm1.ui.faceplate.protocol.MorphoRdUiState) : WorkstationSysExReply()
    data class GuitarArticState(val state: com.quixotic7.remotefm1.ui.faceplate.protocol.GuitarArticUiState) : WorkstationSysExReply()
    data class CoreEngPagesState(val trk: Int, val engId: Int, val pages: List<com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary>) : WorkstationSysExReply()
    data class CorePageSlotsState(val pageIndex: Int, val slots: List<com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSlot>) : WorkstationSysExReply()
    data class ConvlIrStatus(val trk: Int, val selectedIr: Int, val loadedMask: Int) : WorkstationSysExReply()
    data class FlavourStatus(val trk: Int, val flavour: Int, val sssEnabled: Boolean, val lockMask: Int) : WorkstationSysExReply()
    data class NoteLockStatus(val trk: Int, val pc12: Int, val entry: com.quixotic7.remotefm1.ui.faceplate.protocol.NoteLockEntry) : WorkstationSysExReply()
    data class ModRingsStatus(val trk: Int, val deltas: FloatArray) : WorkstationSysExReply()
    data class FxMasterTelem(val telem: FxMasterTelemUi) : WorkstationSysExReply()
    data class QuickJumpAck(val pageIdx: Int, val ok: Boolean) : WorkstationSysExReply()
    data class QuickJumpPages(val trk: Int, val fam: Int, val pages: List<com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary>) : WorkstationSysExReply()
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
                val pages = ArrayList<com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary>(cnt)
                var o = 10
                for (i in 0 until cnt) {
                    if (o + 8 >= msg.size) break
                    val pi = (msg[o].toInt() and 0x7F) or ((msg[o + 1].toInt() and 1) shl 7)
                    val chars = CharArray(6) { j -> (msg[o + 2 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' } }
                    pages.add(com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary(pi, String(chars).trim()))
                    o += 8
                }
                return WorkstationSysExReply.CoreEngPagesState(trk, engId, pages)
            }
            if ((subPre == 10 || subPre == 11) && msg.size >= 10) {
                val pi = (msg[7].toInt() and 0x7F) or ((msg[8].toInt() and 1) shl 7)
                val cnt = (msg[9].toInt() and 0x7F).coerceAtMost(4)
                val slots = ArrayList<com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSlot>(cnt)
                var o = 10
                for (i in 0 until cnt) {
                    if (o + 13 >= msg.size) break
                    val v7 = msg[o].toInt() and 0x7F
                    val lb = String(CharArray(6) { j -> (msg[o + 1 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' } }).trim()
                    val vt = String(CharArray(6) { j -> (msg[o + 7 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' } }).trim()
                    slots.add(com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSlot(v7, lb, vt))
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
                    val pages = ArrayList<com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary>(cnt)
                    var o = 11
                    for (i in 0 until cnt) {
                        if (o + 9 >= msg.size) break
                        val pi = (msg[o].toInt() and 0x7F) or ((msg[o + 1].toInt() and 1) shl 7)
                        val chars = CharArray(6) { j ->
                            (msg[o + 3 + j].toInt() and 0x7F).let { if (it in 0x20..0x7E) it.toChar() else ' ' }
                        }
                        pages.add(com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary(pi, String(chars).trim()))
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
                        com.quixotic7.remotefm1.ui.faceplate.protocol.WaveScanUiState(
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
                        com.quixotic7.remotefm1.ui.faceplate.protocol.VectorEnvUiState(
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
                        com.quixotic7.remotefm1.ui.faceplate.protocol.TonewheelB3UiState(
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
                        com.quixotic7.remotefm1.ui.faceplate.protocol.SubharmDivUiState(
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
                            entry = com.quixotic7.remotefm1.ui.faceplate.protocol.NoteLockEntry(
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
                com.quixotic7.remotefm1.ui.faceplate.protocol.MorphoRdUiState(
                    trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                    impact = msg[8].toInt() and 0x7F, traj = msg[9].toInt() and 3, manualPos = msg[10].toInt() and 0x7F, synced = true,
                )
            )
        }
        98.toByte() -> {
            if (msg.size < 13) return null
            WorkstationSysExReply.GuitarArticState(
                com.quixotic7.remotefm1.ui.faceplate.protocol.GuitarArticUiState(
                    trk = (msg[7].toInt() and 0x7F).coerceIn(0, 7),
                    tech = msg[8].toInt() and 0x7F, pickPos = msg[9].toInt() and 0x7F, depth = msg[10].toInt() and 0x7F, flags = msg[11].toInt() and 15, synced = true,
                )
            )
        }
        else -> null
    }
}
