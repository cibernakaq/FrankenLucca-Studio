// SPDX-License-Identifier: MPL-2.0 OR GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.48 Parity SysEx encoders/models: WaveScan (94/46), MOSAIC (94/52),
// WSEQ (94/64), SEEDS (94/65), VECTOR (94/66), TONEWHEEL (94/67), SUBHARM (94/68),
// MORPHO-RD (96), Guitar Artic (98), Core page introspection (112/9..11).
package com.quixotic7.remotefm1.ui.faceplate.protocol

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx


data class WaveScanUiState(
    val trk: Int = 0,
    val targetVtl: Boolean = false,
    val enabled: Boolean = false,
    val pos: Int = 0,
    val modAmt: Int = 0,
    val slots: List<Int> = List(8) { it * 4 },
    val synced: Boolean = false,
)

data class WseqCfgUiState(
    val trk: Int = 0,
    val usrIdx: Int = 0,
    val syncDiv: Int = 0,
    val seqLen: Int = 16,
    val stepIdx: Int = 0,
    val wave: Int = 0,
    val semi: Int = 0,
    val lvl: Int = 12,
    val xfShape: Int = 0,
    val durQ4: Int = 16,
    val synced: Boolean = false,
)

data class SeedsCfgUiState(
    val trk: Int = 0,
    val customWpEn: Boolean = false,
    val autoTraj: Boolean = false,
    val loopMode: Int = 1,
    val envMode: Int = 0,
    val decay: Int = 64,
    val spread: Int = 64,
    val wpMs: List<Int> = listOf(360, 480, 600, 720),
    val wpIdx: Int = 0,
    val wpRatios: List<Int> = listOf(9, 17, 26, 34),
    val wpAmps: List<Int> = listOf(127, 96, 64, 48),
    val wpModDepth: Int = 40,
    val wpColor: Int = 64,
    val synced: Boolean = false,
)

data class VectorEnvUiState(
    val trk: Int = 0,
    val enabled: Boolean = false,
    val loopMode: Int = 1,
    val xs: List<Int> = listOf(-48, 48, 48, -48),
    val ys: List<Int> = listOf(-48, -48, 48, 48),
    val ms: List<Int> = listOf(220, 320, 420, 520),
    val synced: Boolean = false,
)

data class TonewheelB3UiState(
    val trk: Int = 0,
    val customEn: Boolean = false,
    val bars: List<Int> = listOf(8, 8, 8, 0, 0, 0, 0, 0, 0),
    val cvOverride: Int = 0,
    val leslieMic: Int = 0,
    val synced: Boolean = false,
)

data class SubharmDivUiState(
    val trk: Int = 0,
    val customEn: Boolean = false,
    val divs: List<Int> = listOf(2, 3, 4, 6),
    val lvls: List<Int> = listOf(100, 100, 100, 100),
    val synced: Boolean = false,
)

data class MorphoRdUiState(
    val trk: Int = 0,
    val impact: Int = 88,
    val traj: Int = 0,
    val manualPos: Int = 64,
    val synced: Boolean = false,
)

data class GuitarArticUiState(
    val trk: Int = 0,
    val tech: Int = 0,
    val pickPos: Int = 48,
    val depth: Int = 96,
    val flags: Int = 0x07,
    val synced: Boolean = false,
)

data class CorePageSummary(val pageIndex: Int, val name: String)
data class CorePageSlot(val normVal: Int, val label: String, val valueText: String)

data class CorePagesUiState(
    val trk: Int = 0,
    val engId: Int = 0,
    val pages: List<CorePageSummary> = emptyList(),
    val activePageIndex: Int = -1,
    val slots: List<CorePageSlot> = emptyList(),
)

data class ConvlIrUiState(
    val trk: Int = 0,
    val selectedIr: Int = 0,   // 0..7 factory, 8..11 USR1..USR4
    val loadedMask: Int = 0,   // 4-bit mask for USR1..USR4
)

data class NoteLockEntry(
    val enabled: Boolean = false,
    val cut: Int = 0,          // -64..+63
    val shp: Int = 0,          // -64..+63
    val pan: Int = 0,          // -64..+63
    val dec: Int = 0,          // -64..+63
)

data class FlavourLocksUiState(
    val trk: Int = 0,
    val flavour: Int = 0,      // 0..100%
    val sssEnabled: Boolean = true,
    val lockMask: Int = 0,     // 12-bit C..B mask
    val locks: List<NoteLockEntry> = List(12) { NoteLockEntry() },
)

object V548ParitySysEx {
    private fun frame(op: Int, vararg data: Int): ByteArray {
        val out = ByteArray(data.size + 7)
        out[0] = WorkstationSysEx.SYSEX_START
        out[1] = WorkstationSysEx.ID_NON_COMMERCIAL
        out[2] = WorkstationSysEx.HDR_F
        out[3] = WorkstationSysEx.HDR_L
        out[4] = WorkstationSysEx.CMD_C
        out[5] = (op and 0x7F).toByte()
        for (i in data.indices) out[6 + i] = (data[i] and 0x7F).toByte()
        out[out.size - 1] = WorkstationSysEx.SYSEX_END
        return out
    }

    // op 94 sub 46: WaveScan
    fun waveScanGet(targetVtl: Boolean, trk: Int): ByteArray =
        frame(94, 46, trk and 7, if (targetVtl) 1 else 0, 2)

    fun waveScanCfg(targetVtl: Boolean, trk: Int, enabled: Boolean, pos: Int, modAmt: Int): ByteArray =
        frame(94, 46, trk and 7, if (targetVtl) 1 else 0, 0, if (enabled) 1 else 0, pos.coerceIn(0, 127), (modAmt + 64).coerceIn(0, 127))

    fun waveScanSlots(targetVtl: Boolean, trk: Int, slots8: List<Int>): ByteArray {
        val args = IntArray(12)
        args[0] = 46; args[1] = trk and 7; args[2] = if (targetVtl) 1 else 0; args[3] = 1
        for (i in 0 until 8) args[4 + i] = (slots8.getOrElse(i) { 0 }).coerceIn(0, 127)
        return frame(94, *args)
    }

    // op 94 sub 52 mode 2: MOSAIC 16-dim embedding upload (20-byte body -> 26-byte SysEx)
    fun mosaicEmbedPut(slot: Int, v16: FloatArray): ByteArray {
        val args = IntArray(19)
        args[0] = 52
        args[1] = 2
        args[2] = slot.coerceIn(0, 127)
        for (d in 0 until 16) {
            val f = if (d < v16.size) v16[d].coerceIn(-1f, 1f) else 0f
            args[3 + d] = (64f + f * 63f + 0.5f).toInt().coerceIn(0, 127)
        }
        return frame(94, *args)
    }

    // op 94 sub 64: #17 WSEQ
    fun wseqGetCfg(trk: Int, usrIdx: Int): ByteArray = frame(94, 64, trk and 7, 0, usrIdx and 3)
    fun wseqGetStep(trk: Int, usrIdx: Int, step: Int): ByteArray = frame(94, 64, trk and 7, 1, usrIdx and 3, step.coerceIn(0, 15))
    fun wseqSetStep(trk: Int, usrIdx: Int, step: Int, wave: Int, semi: Int, lvl: Int, xf: Int, durQ4: Int): ByteArray =
        frame(94, 64, trk and 7, 2, usrIdx and 3, step.coerceIn(0, 15), wave.coerceIn(0, 9), (semi + 24).coerceIn(0, 48), lvl.coerceIn(0, 15), xf.coerceIn(0, 3), durQ4.coerceIn(2, 64))
    fun wseqSetCfg(trk: Int, usrIdx: Int, len: Int, syncDiv: Int): ByteArray =
        frame(94, 64, trk and 7, 3, usrIdx and 3, len.coerceIn(1, 16), syncDiv.coerceIn(0, 7))

    // op 94 sub 65: #57 SEEDS
    fun seedsGetCfg(trk: Int): ByteArray = frame(94, 65, trk and 7, 0)
    fun seedsGetWp(trk: Int, wpIdx: Int): ByteArray = frame(94, 65, trk and 7, 1, wpIdx and 3)
    fun seedsSetTrajEnv(trk: Int, autoTraj: Boolean, loopMode: Int, envMode: Int, decay: Int, spread: Int, ms4: List<Int>): ByteArray {
        val args = IntArray(16)
        args[0] = 65; args[1] = trk and 7; args[2] = 2
        args[3] = if (autoTraj) 1 else 0; args[4] = loopMode.coerceIn(0, 2)
        args[5] = envMode.coerceIn(0, 3); args[6] = decay.coerceIn(0, 127); args[7] = spread.coerceIn(0, 127)
        for (i in 0 until 4) {
            val m = ms4.getOrElse(i) { 400 }.coerceIn(20, 4000)
            args[8 + i * 2] = m and 0x7F
            args[9 + i * 2] = (m ushr 7) and 0x7F
        }
        return frame(94, *args)
    }
    fun seedsSetWp(trk: Int, wpIdx: Int, r4: List<Int>, a4: List<Int>, modDepth: Int, color: Int): ByteArray {
        val args = IntArray(14)
        args[0] = 65; args[1] = trk and 7; args[2] = 3; args[3] = wpIdx and 3
        for (i in 0 until 4) args[4 + i] = r4.getOrElse(i) { 32 }.coerceIn(0, 127)
        for (i in 0 until 4) args[8 + i] = a4.getOrElse(i) { 96 }.coerceIn(0, 127)
        args[12] = modDepth.coerceIn(0, 127); args[13] = color.coerceIn(0, 127)
        return frame(94, *args)
    }

    // op 94 sub 66: #22 VECTOR
    fun vectorGet(trk: Int): ByteArray = frame(94, 66, trk and 7, 0)
    fun vectorSet(trk: Int, enabled: Boolean, loopMode: Int, x4: List<Int>, y4: List<Int>, ms4: List<Int>): ByteArray {
        val args = IntArray(21)
        args[0] = 66; args[1] = trk and 7; args[2] = 1
        args[3] = if (enabled) 1 else 0; args[4] = loopMode.coerceIn(0, 2)
        for (i in 0 until 4) args[5 + i] = (x4.getOrElse(i) { 0 } + 64).coerceIn(0, 127)
        for (i in 0 until 4) args[9 + i] = (y4.getOrElse(i) { 0 } + 64).coerceIn(0, 127)
        for (i in 0 until 4) {
            val m = ms4.getOrElse(i) { 300 }.coerceIn(10, 4000)
            args[13 + i * 2] = m and 0x7F
            args[14 + i * 2] = (m ushr 7) and 0x7F
        }
        return frame(94, *args)
    }

    // op 94 sub 67: #7 TONEWHEEL 9 drawbars + C/V + Leslie
    fun b3Get(trk: Int): ByteArray = frame(94, 67, trk and 7, 0)
    fun b3Set(trk: Int, customEn: Boolean, bars9: List<Int>, cvOvr: Int, micOvr: Int): ByteArray {
        val args = IntArray(15)
        args[0] = 67; args[1] = trk and 7; args[2] = 1; args[3] = if (customEn) 1 else 0
        for (i in 0 until 9) args[4 + i] = bars9.getOrElse(i) { 0 }.coerceIn(0, 8)
        args[13] = cvOvr.coerceIn(0, 7); args[14] = micOvr.coerceIn(0, 3)
        return frame(94, *args)
    }

    // op 94 sub 68: #75 SUBHARM 4 dividers + levels
    fun subharmGet(trk: Int): ByteArray = frame(94, 68, trk and 7, 0)
    fun subharmSet(trk: Int, customEn: Boolean, div4: List<Int>, lvl4: List<Int>): ByteArray {
        val args = IntArray(12)
        args[0] = 68; args[1] = trk and 7; args[2] = 1; args[3] = if (customEn) 1 else 0
        for (i in 0 until 4) args[4 + i] = div4.getOrElse(i) { 2 }.coerceIn(1, 16)
        for (i in 0 until 4) args[8 + i] = lvl4.getOrElse(i) { 100 }.coerceIn(0, 127)
        return frame(94, *args)
    }

    // op 96: MORPHO-RD get
    fun morphoRdGet(trk: Int): ByteArray = frame(96, 0, trk and 7)

    // op 98: Guitar Artic get
    fun guitarArticGet(trk: Int): ByteArray = frame(98, 0, trk and 7)

    // op 112 sub 9/10/11: Dynamic Core FAM_EDIT page introspection
    fun corePagesGet(trk: Int): ByteArray = frame(112, 9, trk and 7)
    fun corePageSlotsGet(pageIdx: Int): ByteArray = frame(112, 10, pageIdx and 0x7F, (pageIdx ushr 7) and 1)
    fun corePageSlotSet(pageIdx: Int, slot: Int, absMode: Boolean, val7: Int): ByteArray =
        frame(112, 11, pageIdx and 0x7F, (pageIdx ushr 7) and 1, slot.coerceIn(0, 3), if (absMode) 1 else 0, val7.coerceIn(0, 127))

    // v5.49 op 112 sub 12: Live Modulation Rings (16 bytes, 64 = neutral)
    fun modRingsGet(trk: Int): ByteArray = frame(112, 12, trk and 7)

    // v5.49 op 94 sub 69: IT_CONVL UPOLS User IR select / file load from data/irs/<fname>
    fun convlIrGet(trk: Int): ByteArray = frame(94, 69, trk and 7, 0)
    fun convlIrSelect(trk: Int, irId: Int): ByteArray = frame(94, 69, trk and 7, 1, irId.coerceIn(0, 11))
    fun convlIrLoadWav(trk: Int, usrSlot: Int, fileName: String): ByteArray {
        val clean = fileName.trim().filter { it.code in 0x20..0x7E && it != '/' && it != '\\' }.take(40)
        val args = IntArray(4 + clean.length)
        args[0] = 69; args[1] = trk and 7; args[2] = 2; args[3] = usrSlot.coerceIn(0, 3)
        for (i in clean.indices) args[4 + i] = clean[i].code and 0x7F
        return frame(94, *args)
    }

    // v5.49 op 94 sub 70: Global Voice FLAVOUR, Per-Note Parameter Locks & SSS toggle
    fun flavourGet(trk: Int): ByteArray = frame(94, 70, trk and 7, 0)
    fun flavourSet(trk: Int, flavourPct: Int, sssEnabled: Boolean): ByteArray =
        frame(94, 70, trk and 7, 1, flavourPct.coerceIn(0, 100), if (sssEnabled) 1 else 0)
    fun noteLockGet(trk: Int, pc12: Int): ByteArray = frame(94, 70, trk and 7, 2, pc12.coerceIn(0, 11))
    fun noteLockSet(trk: Int, pc12: Int, enabled: Boolean, cut: Int, shp: Int, pan: Int, dec: Int): ByteArray =
        frame(
            94, 70, trk and 7, 3, pc12.coerceIn(0, 11), if (enabled) 1 else 0,
            (cut + 64).coerceIn(0, 127), (shp + 64).coerceIn(0, 127),
            (pan + 64).coerceIn(0, 127), (dec + 64).coerceIn(0, 127),
        )
}
