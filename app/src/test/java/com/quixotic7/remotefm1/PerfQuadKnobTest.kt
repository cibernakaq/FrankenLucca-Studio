// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerfQuadKnobTest {
    @Test
    fun op112Sub15EncodesQueryAndClampedDeltas() {
        val q = WorkstationSysEx.perfQuadQuery()
        assertEquals(0x70, q[5].toInt() and 0x7F)
        assertEquals(15, q[6].toInt() and 0x7F)
        assertEquals(0, q[7].toInt() and 0x7F)
        assertEquals(64, q[8].toInt() and 0x7F)

        val bpmUp = WorkstationSysEx.perfQuadBpmDelta(5)
        assertEquals(1, bpmUp[7].toInt() and 0x7F)
        assertEquals(69, bpmUp[8].toInt() and 0x7F)

        val cutClampHi = WorkstationSysEx.perfQuadCutoffDelta(200)
        assertEquals(2, cutClampHi[7].toInt() and 0x7F)
        assertEquals(127, cutClampHi[8].toInt() and 0x7F)

        val resClampLo = WorkstationSysEx.perfQuadResoDelta(-200)
        assertEquals(3, resClampLo[7].toInt() and 0x7F)
        assertEquals(1, resClampLo[8].toInt() and 0x7F)
    }

    @Test
    fun op112Sub15Decodes14BitBpmModAndLockIntoFaceplateUi() {
        val bpm = 178
        val msg = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
            112, 15,
            3,                       // track T4
            (bpm and 0x7F).toByte(),
            ((bpm shr 7) and 0x7F).toByte(),
            92,                      // cutoff
            48,                      // reso
            80,                      // cutMod = +16
            50,                      // resMod = -14
            1,                       // bpmLocked = true
            0,                       // ok = false
            0xF7.toByte(),
        )
        val parsed = parseWorkstationSysExReply(msg) as? WorkstationSysExReply.PerfQuad
        assertNotNull(parsed)
        assertFalse(parsed!!.ok)
        assertEquals(3, parsed.state.trk)
        assertEquals(178, parsed.state.bpm)
        assertEquals(92, parsed.state.cutoff)
        assertEquals(48, parsed.state.reso)
        assertEquals(16, parsed.state.cutModDelta)
        assertEquals(-14, parsed.state.resModDelta)
        assertTrue(parsed.state.bpmLocked)
        assertTrue(parsed.state.synced)

        val ui = FaceplateUi()
        ui.applyWorkstationReply(parsed)
        assertEquals(178, ui.dawBpm)
        assertEquals(92, ui.perfQuad.cutoff)
        assertEquals(48, ui.perfQuad.reso)
        assertTrue(ui.perfQuad.bpmLocked)

        ui.clearWorkstationTelemetry()
        assertFalse(ui.perfQuad.synced)
        assertEquals(120, ui.perfQuad.bpm)
    }

    @Test
    fun legacyPanelKnobEnumRemainsIntactForExternalMidi() {
        assertEquals(listOf(PanelKnob.MASTER, PanelKnob.SELECT, PanelKnob.PRESETS, PanelKnob.ALGORITHM), PanelKnob.MAIN)
    }
}
