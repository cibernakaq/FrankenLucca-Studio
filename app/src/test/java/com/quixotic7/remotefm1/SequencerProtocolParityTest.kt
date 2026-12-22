// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.faceplate.RibbonStripSpec
import com.quixotic7.remotefm1.ui.faceplate.StepPLockUiState
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.commitStepPLock
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v5.35 Sequencer Protocol Parity & Regression Guard Unit Tests. */
class SequencerProtocolParityTest {

    @Test
    fun phraseLoaderAllowsAll16PhrasesIncludingCityPopAndNuMetal() {
        val f14 = WorkstationSysEx.encodeV525LoadSeqPhrase(0, 14)
        val f15 = WorkstationSysEx.encodeV525LoadSeqPhrase(0, 15)
        assertEquals(14, f14[8].toInt() and 0x7F)
        assertEquals(15, f15[8].toInt() and 0x7F)
    }

    @Test
    fun phrasePreviewAndStopFramesEncodeCorrectModes() {
        val fLoad = WorkstationSysEx.encodeV525LoadSeqPhrase(2, 7, mode = 0)
        val fPrev = WorkstationSysEx.encodeV540PreviewSeqPhrase(2, 7)
        val fStop = WorkstationSysEx.encodeV540StopPhrasePreview(2)
        // Legacy load remains 4 payload bytes (op 94, sub 6, trk, idx)
        assertEquals(6, fLoad[6].toInt() and 0x7F)
        assertEquals(2, fLoad[7].toInt() and 0x7F)
        assertEquals(7, fLoad[8].toInt() and 0x7F)
        // Preview (mode=1) and stop (mode=2) append 5th byte mode
        assertEquals(1, fPrev[9].toInt() and 0x7F)
        assertEquals(2, fStop[9].toInt() and 0x7F)
    }

    @Test
    fun transportPauseResumeCommandsAre7BitAndDistinct() {
        val cmds = (1..5).map { WorkstationSysEx.encodeV524Transport(it) }
        cmds.forEachIndexed { idx, frame ->
            assertEquals(94, frame[5].toInt() and 0x7F)
            assertEquals(0, frame[6].toInt() and 0x7F)
            assertEquals(idx + 1, frame[7].toInt() and 0x7F)
        }
    }

    @Test
    fun stepPLockPreservesAll4ChordVoicesAnd8xRatchet() {
        var sent: ByteArray? = null
        val st = StepPLockUiState(
            stepIndex = 0,
            note = 60,
            notes = listOf(60, 64, 67, 71),
            noteCount = 4,
            vel = 108,
            ratchet = 6,
            cond = 7,
            time = 0,
        )
        commitStepPLock(0, st) { sent = it; true }
        val frame = sent!!
        assertEquals(60, frame[8].toInt() and 0x7F)
        assertEquals(64, frame[9].toInt() and 0x7F)
        assertEquals(67, frame[10].toInt() and 0x7F)
        assertEquals(71, frame[11].toInt() and 0x7F)
        assertEquals(6, frame[19].toInt() and 0x7F)
        assertEquals(7, frame[21].toInt() and 0x7F)
    }

    @Test
    fun op94Sub0AndSub30To35AllBytesAre7BitSafe() {
        val frames = listOf(
            WorkstationSysEx.seqStateSync(3),
            WorkstationSysEx.seqTrackMuteToggle(7),
            WorkstationSysEx.seqBankSet(0, 63),
            WorkstationSysEx.seqStep10Set(0, 1023, 0, 4, listOf(60, 64, 67, 71), 0xFF, 0x01, 3, 120, 85, 8, -12),
            WorkstationSysEx.stepModSet(0, 511, 5, 0x05),
            WorkstationSysEx.stochChainSet(0, 2, 10, 12, -30, 72, true),
            WorkstationSysEx.chordCondSetCfg(true, 0xFF, 1),
            WorkstationSysEx.canonSetHead(0, 1, true, 1, 1, 7, 4),
            WorkstationSysEx.polyrhythmSet(0, 5, 4),
            WorkstationSysEx.stepMpeSet(0, 768, 12, 96, 88),
            WorkstationSysEx.flpatCompileExpr(0, "bd(3,8) sn(2,8,2)"),
            WorkstationSysEx.aiSeqGenerateC11(0, 0, 2, 75, 0, 1, 32),
            WorkstationSysEx.grooveFeelSet(2, 80),
            RibbonStripSpec.patternSpiceSysEx(0, 45, false),
            RibbonStripSpec.diceMutateSysEx(0),
            RibbonStripSpec.diceUndoSysEx(0),
        )
        frames.forEach { f ->
            assertEquals(0xF0.toByte(), f.first())
            assertEquals(0xF7.toByte(), f.last())
            for (i in 1 until f.lastIndex) {
                val b = f[i].toInt() and 0xFF
                assertTrue("Non-7-bit byte $b at index $i", b in 0..127)
            }
        }
    }

    @Test
    fun parseTransportPausedAndSeqStateSyncAndGrooveFeelReplies() {
        val pausedMsg = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 94, 0, 0, 1, 0xF7.toByte())
        val pausedRep = parseWorkstationSysExReply(pausedMsg) as? WorkstationSysExReply.TransportPausedAck
        assertNotNull(pausedRep)
        assertFalse(pausedRep!!.playing)
        assertTrue(pausedRep.paused)

        val syncMsg = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 94, 30, 5,
            1, 0, 0x05, 1, 4, 0, 2, 16, 1, 120, 0, 0x1F, 0, 2, 80,
            0xF7.toByte(),
        )
        val syncRep = parseWorkstationSysExReply(syncMsg) as? WorkstationSysExReply.SeqStateSyncReply
        assertNotNull(syncRep)
        assertTrue(syncRep!!.playing)
        assertEquals(0x85, syncRep.recMask8)
        assertEquals(256, syncRep.slen)
        assertEquals(144, syncRep.sidx)
        assertEquals(120, syncRep.bpm)
        assertEquals(2, syncRep.grooveFeelIdx)
        assertEquals(80, syncRep.grooveIntensity)
    }

    @Test
    fun lmidBatchActionEncodes7BitAndParsesMaskReply() {
        val allFrame = WorkstationSysEx.lmidBatchAction(0, 0)
        val soloFrame = WorkstationSysEx.lmidBatchAction(1, 5)
        val muteFrame = WorkstationSysEx.lmidBatchAction(3, 0)
        listOf(allFrame, soloFrame, muteFrame).forEach { f ->
            assertEquals(0xF0.toByte(), f.first())
            assertEquals(0xF7.toByte(), f.last())
            assertEquals(92.toByte(), f[5])
            assertEquals(10.toByte(), f[6])
        }
        assertEquals(1.toByte(), soloFrame[7])
        assertEquals(5.toByte(), soloFrame[8])
        val ack = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 92, 10, 0,
            0x05, 0x00, 0x01, // muteMask = bit0 | bit2 | bit14
            0x20, 0x00, 0x00, // soloMask = bit5
            0xF7.toByte(),
        )
        val rep = parseWorkstationSysExReply(ack) as? WorkstationSysExReply.LinearMidiBatchMixAck
        assertNotNull(rep)
        assertTrue(rep!!.ok)
        assertEquals((1 shl 0) or (1 shl 2) or (1 shl 14), rep.muteMask)
        assertEquals(1 shl 5, rep.soloMask)
    }

    @Test
    fun lmidExportToStepEncodes7BitBarsQuantAndMode() {
        val fAll = WorkstationSysEx.lmidExportToStep(startBar = 1, endBar = 0, quantDiv = 2, mode = 1)
        val fAct = WorkstationSysEx.lmidExportToStep(startBar = 2, endBar = 130, quantDiv = 3, mode = 0)
        val fSel = WorkstationSysEx.lmidExportToStep(startBar = 1, endBar = 4, quantDiv = 1, mode = 2)
        listOf(fAll, fAct, fSel).forEach { f ->
            assertEquals(0xF0.toByte(), f.first())
            assertEquals(0xF7.toByte(), f.last())
            assertEquals(92.toByte(), f[5])
            assertEquals(26.toByte(), f[6])
        }
        assertEquals(1.toByte(), fAll[7])  // sb_lo
        assertEquals(0.toByte(), fAll[9])  // eb_lo = 0 (auto-fit)
        assertEquals(2.toByte(), fAll[11]) // qdiv 1/16
        assertEquals(1.toByte(), fAll[12]) // mode ALL
        assertEquals(2.toByte(), fAct[7])
        assertEquals(2.toByte(), fAct[9])  // 130 & 127 = 2
        assertEquals(1.toByte(), fAct[10]) // 130 >> 7 = 1
        assertEquals(3.toByte(), fAct[11]) // qdiv 1/32
        assertEquals(0.toByte(), fAct[12]) // mode ACTIVE
        assertEquals(2.toByte(), fSel[12]) // mode SELECTED
        val mlib = com.quixotic7.remotefm1.ui.faceplate.deck.MidiLibrarySysEx.exportToStepSeq(1, 0, 2, mode = 1)
        assertEquals(92.toByte(), mlib[5])
        assertEquals(26.toByte(), mlib[6])
        assertEquals(1.toByte(), mlib[12])
    }
}
