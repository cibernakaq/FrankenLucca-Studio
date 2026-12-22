// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.deck.MicrotonalSpec
import com.quixotic7.remotefm1.ui.faceplate.deck.MidiLibrarySysEx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MidiLibraryBridgeTest {
    @Test
    fun microtonalSpecMirrorsAll77BuiltInScales() {
        assertEquals(77, MicrotonalSpec.SCALE_COUNT)
        assertEquals(78, MicrotonalSpec.SCALE_NAMES.size) // 12-TET + 77 built-in scales
        assertEquals("CARLOS-A", MicrotonalSpec.SCALE_NAMES[74])
        assertEquals("72EDO", MicrotonalSpec.SCALE_NAMES[77])
        assertTrue(MicrotonalSpec.periodLabelFor(47).contains("1902c"))
        val seth = MicrotonalSpec.buildSetharesSysEx(0, true)
        assertEquals(WorkstationSysEx.CMD_C.toByte(), seth[4])
        assertEquals(79.toByte(), seth[5])
        assertEquals(7.toByte(), seth[6])
        assertEquals(1.toByte(), seth[8])
    }

    @Test
    fun midiLibrarySysExFramesUseCmdCOp92Subcommands20To26AndCanonicalTransport() {
        val c = WorkstationSysEx.CMD_C.toByte()
        val sum = MidiLibrarySysEx.querySummary()
        assertEquals(c, sum[4])
        assertEquals(92.toByte(), sum[5])
        assertEquals(20.toByte(), sum[6])
        val map = MidiLibrarySysEx.setTrackMap(src = 2, dstMode = 0, dstIdx = 1, engineId = 51, presetIdx = 108, mute = false, solo = true, transpose = -12)
        assertEquals(c, map[4])
        assertEquals(92.toByte(), map[5])
        assertEquals(23.toByte(), map[6])
        assertEquals(51.toByte(), map[10])
        assertEquals(12.toByte(), map[15]) // -12 + 24 = 12
        val exp = MidiLibrarySysEx.exportToStepSeq(startBar = 1, endBar = 8, qdiv = 2)
        assertEquals(c, exp[4])
        assertEquals(92.toByte(), exp[5])
        assertEquals(26.toByte(), exp[6])
        assertEquals(2.toByte(), exp[11])
        // Transport must delegate to canonical op 92 sub 1 (0=stop, 1=play, 2=pause) & sub 3 (loop)
        val play = MidiLibrarySysEx.transport(0)
        assertEquals(c, play[4]); assertEquals(92.toByte(), play[5]); assertEquals(1.toByte(), play[6]); assertEquals(1.toByte(), play[7])
        val pause = MidiLibrarySysEx.transport(1)
        assertEquals(1.toByte(), pause[6]); assertEquals(2.toByte(), pause[7])
        val stop = MidiLibrarySysEx.transport(2)
        assertEquals(1.toByte(), stop[6]); assertEquals(0.toByte(), stop[7])
        val loop = MidiLibrarySysEx.setLoop(true, 0, 8)
        assertEquals(c, loop[4]); assertEquals(92.toByte(), loop[5]); assertEquals(3.toByte(), loop[6]); assertEquals(1.toByte(), loop[7])
    }
}
