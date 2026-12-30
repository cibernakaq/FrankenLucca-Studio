// SPDX-License-Identifier: MPL-2.0 OR GPL-3.0-only
// FL-Provenance: ORIGINAL_SOLO_AUTHORED
// Extracted from FaceplateState.kt (Wave R2 — provenance & modularity isolation).
package com.quixotic7.remotefm1.ui.faceplate

import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.preset.PresetSysExReply
import kotlin.math.roundToInt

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

    /* --- Wave R2: centralized typed ED_CRV builders (0 raw 0xF0/0x7D in UI cards) --- */

    fun crvFrame(vararg data: Int): ByteArray {
        val out = ByteArray(data.size + 6)
        out[0] = SYSEX_START
        out[1] = ID_NON_COMMERCIAL
        out[2] = HDR_F
        out[3] = HDR_L
        out[4] = CMD_C
        for (i in data.indices) out[5 + i] = (data[i] and 0x7F).toByte()
        out[out.size - 1] = SYSEX_END
        return out
    }

    fun crvAsciiFrame(op: Int, sub: Int, ascii: ByteArray): ByteArray {
        val clean = ascii.filter { it in 0..127 }.toByteArray()
        val out = ByteArray(8 + clean.size)
        out[0] = SYSEX_START
        out[1] = ID_NON_COMMERCIAL
        out[2] = HDR_F
        out[3] = HDR_L
        out[4] = CMD_C
        out[5] = (op and 0x7F).toByte()
        out[6] = (sub and 0x7F).toByte()
        System.arraycopy(clean, 0, out, 7, clean.size)
        out[out.size - 1] = SYSEX_END
        return out
    }

    fun crossMorphSet(en: Boolean, ta: Int, tb: Int, mode: Int, traj: Int, mirror: Boolean, pos: Int, rate: Int, depth: Int): ByteArray =
        crvFrame(97, 1, if (en) 1 else 0, ta.coerceIn(0, 7), tb.coerceIn(0, 7), mode.coerceIn(0, 3), traj.coerceIn(0, 3), if (mirror) 1 else 0, pos.coerceIn(0, 127), rate.coerceIn(0, 127), depth.coerceIn(0, 127))

    fun morphoRdSetFallback(trk: Int, impact: Int, traj: Int, pos: Int): ByteArray =
        crvFrame(96, 1, trk.coerceIn(0, 7), impact, traj, pos)

    fun sliceEdit(trk: Int, slIdx: Int, pitch: Int, gain: Int, rev: Int, choke: Int, tlock: Int): ByteArray =
        crvFrame(37, 6, trk, slIdx, (pitch + 24).coerceIn(0, 48), gain, rev, choke, tlock)

    fun guitarArticSet(ti: Int, tech: Int, pickPos: Int, depth: Int, flags: Int): ByteArray =
        crvFrame(98, 1, ti.coerceIn(0, 7), tech.coerceIn(0, 9), pickPos.coerceIn(0, 127), depth.coerceIn(0, 127), flags and 0x0F)

    fun microtonalSelectScale(track: Int, scaleIdx: Int): ByteArray =
        crvFrame(79, 1, track and 7, scaleIdx.coerceIn(0, 127))

    fun microtonalSethares(track: Int, on: Boolean): ByteArray =
        crvFrame(79, 7, track and 7, if (on) 1 else 0)

    fun microtonalScalaImport(sub: Int, ascii: ByteArray): ByteArray =
        crvAsciiFrame(79, sub, ascii)

    fun midiLibQuerySummary(): ByteArray = crvFrame(92, 20)

    fun midiLibPlaylistOp(act: Int, listIdx: Int, arg: Int): ByteArray =
        crvFrame(92, 22, act and 7, listIdx and 7, arg and 127)

    fun midiLibSetTrackMap(src: Int, dstMode: Int, dstIdx: Int, engineId: Int, presetIdx: Int, mute: Boolean, solo: Boolean, transpose: Int): ByteArray =
        crvFrame(92, 23, src and 15, dstMode and 3, dstIdx and 15, engineId and 127, presetIdx and 127, (presetIdx shr 7) and 1, if (mute) 1 else 0, if (solo) 1 else 0, (transpose.coerceIn(-24, 24) + 24) and 127)

    fun midiLibApplyMap(): ByteArray = crvFrame(92, 25)

    fun midiLibExportToStepSeq(startBar: Int, endBar: Int, qdiv: Int, mode: Int = 0): ByteArray {
        val sb = startBar.coerceAtLeast(1)
        val eb = if (endBar <= 0) 0 else endBar.coerceAtLeast(sb)
        return crvFrame(92, 26, sb and 127, (sb shr 7) and 127, eb and 127, (eb shr 7) and 127, qdiv and 3, mode.coerceIn(0, 2) and 3)
    }

    fun midiLibSplitToSongChain(qdiv: Int, mode: Int = 1): ByteArray =
        crvFrame(92, 27, qdiv and 3, mode.coerceIn(0, 2) and 3)

    fun morphPosOp94(pos7: Int): ByteArray =
        crvFrame(94, 53, pos7.coerceIn(0, 127))
}
