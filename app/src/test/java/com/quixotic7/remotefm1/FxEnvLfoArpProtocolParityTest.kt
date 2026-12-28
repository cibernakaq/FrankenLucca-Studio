// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.Pads4x4Spec
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.deck.FACTORY_SEQ_GENRES
import com.quixotic7.remotefm1.ui.faceplate.deck.FACTORY_SEQ_PHRASES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FxEnvLfoArpProtocolParityTest {
    @Test
    fun v536SysExEncodersMatchSub36To43() {
        val ins = WorkstationSysEx.fxRackSetIns(2, 3, 59, 64, 32, 96, 80)
        assertEquals(94, ins[5].toInt() and 0x7F)
        assertEquals(36, ins[6].toInt() and 0x7F)
        assertEquals(59, ins[9].toInt() and 0x7F)

        val insDispr = WorkstationSysEx.fxRackSetIns(1, 0, 60, 56, 72, 64, 127)
        assertEquals(60, insDispr[9].toInt() and 0x7F)
        val insDyneq = WorkstationSysEx.fxRackSetIns(3, 2, 61, 64, 64, 56, 127)
        assertEquals(61, insDyneq[9].toInt() and 0x7F)

        val rt = WorkstationSysEx.fxRackSetRoute(1, 3, 48, 5, 64, 32, 88)
        assertEquals(36, rt[6].toInt() and 0x7F)
        assertEquals(4, rt[7].toInt() and 0x7F)

        val gfx = WorkstationSysEx.globalFxSet(12, 80, 40, 2, 60, 3, 25)
        assertEquals(37, gfx[6].toInt() and 0x7F)

        val env = WorkstationSysEx.envProSet(0, 1, 10, 20, 4, -10, 12, true)
        assertEquals(38, env[6].toInt() and 0x7F)
        assertEquals(4, env[12].toInt() and 0x7F) // BOUNCE curve

        val lfo = WorkstationSysEx.lfoProSet(2, 0, polyMode = true, oneshot = true, delayMs = 15, dotted = 2, wave = 8)
        assertEquals(40, lfo[6].toInt() and 0x7F)
        assertEquals(1, lfo[10].toInt() and 0x7F) // poly
        assertEquals(2, lfo[13].toInt() and 0x7F) // 1/8D dotted

        val arp = WorkstationSysEx.arpPro536Set(0, 5, 2, 3, 96, 4, 1, true)
        assertEquals(42, arp[6].toInt() and 0x7F)
        assertEquals(1, arp[7].toInt() and 0x7F)

        val save = WorkstationSysEx.arpSnapSave(4, 7)
        val recall = WorkstationSysEx.arpSnapRecall(4, 7)
        assertEquals(2, save[7].toInt() and 0x7F)
        assertEquals(3, recall[7].toInt() and 0x7F)
        assertEquals(7, recall[9].toInt() and 0x7F)
    }

    @Test
    fun factorySeqPhrases72And8GenresParity() {
        assertEquals(72, FACTORY_SEQ_PHRASES.size)
        assertEquals(9, FACTORY_SEQ_GENRES.size) // ALL + 8 genres
        val genres = FACTORY_SEQ_PHRASES.map { it.genre }.toSet()
        assertEquals((0..7).toSet(), genres)
        assertTrue(FACTORY_SEQ_PHRASES.all { it.length in 32..128 && it.name.isNotBlank() })
        val fLast = WorkstationSysEx.encodeV525LoadSeqPhrase(0, 71)
        assertEquals(71, fLast[8].toInt() and 0x7F)
    }

    @Test
    fun fxPadLabelsFixedForV536() {
        assertEquals("REV", Pads4x4Spec.FX_PADS[3].label)
        assertEquals("REV THR", Pads4x4Spec.FX_PADS[12].label)
    }
}
