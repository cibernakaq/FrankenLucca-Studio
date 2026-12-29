// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.StepPLockUiState
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.commitStepPLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v5.55 / v5.56 Sequencer Deck Parity & Sentinel Non-Clobbering Unit Tests. */
class V555SequencerUiParityTest {

    private fun assert7BitSafe(frame: ByteArray) {
        assertEquals(0xF0.toByte(), frame.first())
        assertEquals(0xF7.toByte(), frame.last())
        for (i in 1 until frame.lastIndex) {
            val b = frame[i].toInt() and 0xFF
            assertTrue("Non-7-bit byte $b at index $i", b in 0..127)
        }
    }

    @Test
    fun tesseraOp94Sub56EncodesAllGeneratorsPieceAndCommit() {
        for (mode in 0..13) {
            val f = WorkstationSysEx.tesseraSetTrk(trk = mode % 8, mode = mode, p0 = 12, p1 = 60, p2 = 3, p3 = 45)
            assert7BitSafe(f)
            assertEquals(94, f[5].toInt() and 0x7F)
            assertEquals(56, f[6].toInt() and 0x7F)
            assertEquals(1, f[7].toInt() and 0x7F)
            assertEquals(mode % 8, f[8].toInt() and 0x7F)
            assertEquals(mode, f[9].toInt() and 0x7F)
        }
        val gen = WorkstationSysEx.tesseraGeneratePiece(style = 14, seed = 99)
        assert7BitSafe(gen)
        assertEquals(2, gen[7].toInt() and 0x7F)
        assertEquals(14, gen[8].toInt() and 0x7F)
        assertEquals(99, gen[9].toInt() and 0x7F)

        val commit = WorkstationSysEx.tesseraCommitToSteps(trk = 7)
        assert7BitSafe(commit)
        assertEquals(3, commit[7].toInt() and 0x7F)
        assertEquals(7, commit[8].toInt() and 0x7F)
    }

    @Test
    fun stepPLockSupports17ElektronConditionsAndConditionalGateOverride() {
        // cond = 0..17 all stay 7-bit safe and preserve exact condition value
        for (cond in 0..17) {
            val frames = mutableListOf<ByteArray>()
            val st = StepPLockUiState(stepIndex = 5, note = 60, vel = 100, cond = cond, gateOvr = 0)
            commitStepPLock(0, st) { frames.add(it); true }
            assertEquals("gateOvr=0 must emit only step frame", 1, frames.size)
            assert7BitSafe(frames[0])
            assertEquals(cond, frames[0][21].toInt() and 0x7F)
        }

        // gateOvr > 0 (e.g. 75% and 127=TIE) emits op 94 sub 55 act 2 with 10-bit step index
        val framesTie = mutableListOf<ByteArray>()
        val stTie = StepPLockUiState(stepIndex = 769, note = 64, vel = 110, cond = 17, gateOvr = 127)
        commitStepPLock(3, stTie) { framesTie.add(it); true }
        assertEquals(2, framesTie.size)
        val gFrame = framesTie[1]
        assert7BitSafe(gFrame)
        assertEquals(94, gFrame[5].toInt() and 0x7F)
        assertEquals(55, gFrame[6].toInt() and 0x7F)
        assertEquals(2, gFrame[7].toInt() and 0x7F)
        assertEquals(3, gFrame[8].toInt() and 0x7F)
        val decodedStep = (gFrame[9].toInt() and 0x7F) or ((gFrame[10].toInt() and 0x07) shl 7)
        assertEquals(769, decodedStep)
        assertEquals(127, gFrame[11].toInt() and 0x7F)
    }

    @Test
    fun seqProV555CfgRawUses7FSentinelAndEncodes8BitMidiOutMask() {
        val smoothOnly = WorkstationSysEx.seqProV555CfgRaw(trk = 2, motionSmooth = 1)
        assert7BitSafe(smoothOnly)
        assertEquals(94, smoothOnly[5].toInt() and 0x7F)
        assertEquals(55, smoothOnly[6].toInt() and 0x7F)
        assertEquals(1, smoothOnly[7].toInt() and 0x7F)
        assertEquals(2, smoothOnly[8].toInt() and 0x7F)
        assertEquals(0x7F, smoothOnly[9].toInt() and 0x7F)  // aksak unchanged
        assertEquals(0x7F, smoothOnly[10].toInt() and 0x7F) // FS2002 unchanged
        assertEquals(1, smoothOnly[11].toInt() and 0x7F)    // smooth ON
        assertEquals(0x7F, smoothOnly[12].toInt() and 0x7F) // clk unchanged
        assertEquals(0x7F, smoothOnly[13].toInt() and 0x7F) // mask unchanged

        val track8Out = WorkstationSysEx.seqProV555CfgRaw(
            trk = 7, aksakMode = 7, adaptiveSwing = 1, midiClkOut = 1, midiOutMask = 0x85,
        )
        assert7BitSafe(track8Out)
        assertEquals(7, track8Out[9].toInt() and 0x7F)
        assertEquals(1, track8Out[10].toInt() and 0x7F)
        assertEquals(0x7F, track8Out[11].toInt() and 0x7F) // motionSmooth preserved
        assertEquals(1, track8Out[12].toInt() and 0x7F)
        assertEquals(0x05, track8Out[13].toInt() and 0x7F) // lo7
        assertEquals(0x01, track8Out[14].toInt() and 0x7F) // hi1 (Track 8)

        for (spd in 0..9) {
            val dr = WorkstationSysEx.seqProV555CanonDrift(trk = 0, head = spd % 4, speedIdx = spd, driftPct = -50 + spd * 11)
            assert7BitSafe(dr)
            assertEquals(3, dr[7].toInt() and 0x7F)
            assertEquals(spd, dr[10].toInt() and 0x7F)
        }
        for (ri in 0..3) {
            val mm = WorkstationSysEx.seqProV555MetricMod(ri)
            assert7BitSafe(mm)
            assertEquals(4, mm[7].toInt() and 0x7F)
            assertEquals(ri, mm[8].toInt() and 0x7F)
        }
    }

    @Test
    fun motionLanesPaginationCoversPages1To64With7BitSafety() {
        val page1 = 0
        val page64 = 63 * 16 // 1008
        val values = IntArray(16) { it * 12 - 90 }

        val r64 = WorkstationSysEx.encodeV527MotionLaneRead(trk = 1, lane = 2, baseStep = page64)
        assert7BitSafe(r64)
        assertEquals(page64, (r64[9].toInt() and 0x7F) or ((r64[10].toInt() and 0x7F) shl 7))

        val w1 = WorkstationSysEx.encodeV527MotionLaneWrite(trk = 1, lane = 2, values = values, baseStep = page1)
        assert7BitSafe(w1)
        val w64 = WorkstationSysEx.encodeV527MotionLaneWrite(trk = 1, lane = 2, values = values, baseStep = page64)
        assert7BitSafe(w64)
        assertEquals(w1.size + 2, w64.size)
        val wBase = (w64[w64.lastIndex - 2].toInt() and 0x7F) or ((w64[w64.lastIndex - 1].toInt() and 0x7F) shl 7)
        assertEquals(page64, wBase)

        val c64 = WorkstationSysEx.encodeV527MotionLaneClear(trk = 1, lane = 2, baseStep = page64)
        assert7BitSafe(c64)
        val cBase = (c64[9].toInt() and 0x7F) or ((c64[10].toInt() and 0x7F) shl 7)
        assertEquals(page64, cBase)
    }
}
