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
}
