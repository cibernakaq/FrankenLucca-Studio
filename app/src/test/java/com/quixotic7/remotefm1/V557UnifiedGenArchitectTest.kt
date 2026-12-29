// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.GenLabFamily
import com.quixotic7.remotefm1.ui.faceplate.GenLabMode
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.deck.TESSERA_ENG_NAMES
import com.quixotic7.remotefm1.ui.faceplate.deck.TESSERA_STYLE_NAMES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v5.57 Unified GEN LAB PRO (40 engines), FL-GEN-EDIT & Tessera Architect parity tests. */
class V557UnifiedGenArchitectTest {

    private fun assert7BitSafe(frame: ByteArray) {
        assertEquals(0xF0.toByte(), frame.first())
        assertEquals(0xF7.toByte(), frame.last())
        for (i in 1 until frame.lastIndex) {
            val b = frame[i].toInt() and 0xFF
            assertTrue("Non-7-bit byte $b at index $i", b in 0..127)
        }
    }

    @Test
    fun genLabProExposesAll40EnginesAnd6Categories() {
        assertEquals(40, GenLabMode.entries.size)
        GenLabMode.entries.forEachIndexed { idx, mode ->
            assertEquals("Engine id mismatch for $mode", idx, mode.id)
        }
        assertTrue(GenLabMode.TURNG.isLiveTessera)
        assertTrue(GenLabMode.POLY.isLiveTessera)
        assertEquals(7, GenLabFamily.entries.size) // ALL 40 + 6 categories
        assertEquals(14, TESSERA_ENG_NAMES.size)
        assertEquals(
            listOf(
                "AUTUMN", "SHORE", "WOZZA", "ORBIT", "LOOPS",
                "HALO", "MIRROR", "INTERLK", "CRATE", "COSMIC",
                "STATIC", "FORGE", "CHAOS", "FRACTUR", "WILD",
            ),
            TESSERA_STYLE_NAMES,
        )
    }

    @Test
    fun op94Sub57EncodesAllSixActions7BitSafely() {
        val f1 = WorkstationSysEx.genUnifiedSetTrk(trk = 3, eng = 31, runMode = 1, p0 = 16, p1 = 50, p2 = 2, p3 = 99)
        assert7BitSafe(f1)
        assertEquals(94, f1[5].toInt() and 0x7F)
        assertEquals(57, f1[6].toInt() and 0x7F)
        assertEquals(1, f1[7].toInt() and 0x7F)
        assertEquals(3, f1[8].toInt() and 0x7F)
        assertEquals(31, f1[9].toInt() and 0x7F)
        assertEquals(1, f1[10].toInt() and 0x7F)

        val f2 = WorkstationSysEx.genEditorSendCode(trk = 0, eng = 10, expr = "3@0 & 4@1 | !5@2")
        assert7BitSafe(f2)
        assertEquals(2, f2[7].toInt() and 0x7F)
        assertEquals(10, f2[9].toInt() and 0x7F)
        assertEquals(16, f2[10].toInt() and 0x7F)

        val f3 = WorkstationSysEx.genEditorSetGrid(trk = 1, kind = 1, x = 15, y = 12, value = 1)
        assert7BitSafe(f3)
        assertEquals(3, f3[7].toInt() and 0x7F)
        assertEquals(15, f3[10].toInt() and 0x7F)
        assertEquals(12, f3[11].toInt() and 0x7F)

        val f4 = WorkstationSysEx.genEditorSetTable(trk = 2, kind = 5, idx = 11, value = 80)
        assert7BitSafe(f4)
        assertEquals(4, f4[7].toInt() and 0x7F)
        assertEquals(5, f4[9].toInt() and 0x7F)

        val f5 = WorkstationSysEx.tesseraArchitect(subOp = 0, styleOrTrk = 14, meterOrBars = 3, durOrPrt = 2, speac = 1, seed = 77)
        assert7BitSafe(f5)
        assertEquals(5, f5[7].toInt() and 0x7F)
        assertEquals(14, f5[9].toInt() and 0x7F)

        val f6 = WorkstationSysEx.tesseraCord32Set(idx = 31, on = true, src = 12, dst = 2, amt = -40, srcTrk = 2, dstTrk = 7)
        assert7BitSafe(f6)
        assertEquals(6, f6[7].toInt() and 0x7F)
        assertEquals(31, f6[8].toInt() and 0x7F)
        assertEquals(24, f6[12].toInt() and 0x7F) // -40 + 64
        assertEquals(7, f6[14].toInt() and 0x7F)
    }
}
