// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.protocol.CorePageSummary
import com.quixotic7.remotefm1.ui.faceplate.deck.QuickJumpCatalog
import com.quixotic7.remotefm1.ui.faceplate.deck.QuickJumpKind
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FxMasterTelemAndQuickJumpTest {
    @Test
    fun op112Sub13EncodesAndDecodesFxMasterTelemetry() {
        val req = WorkstationSysEx.queryFxMasterTelem(trk = 2, slot = 1)
        assertEquals(0x70, req[5].toInt() and 0x7F)
        assertEquals(13, req[6].toInt() and 0x7F)
        assertEquals(2, req[7].toInt() and 0x7F)
        assertEquals(1, req[8].toInt() and 0x7F)

        val replyBytes = ByteArray(27).also { b ->
            b[0] = 0xF0.toByte(); b[1] = 0x7D; b[2] = 0x46; b[3] = 0x4C; b[4] = 0x63
            b[5] = 112; b[6] = 13; b[7] = 2; b[8] = 1
            for (k in 0 until 8) b[9 + k] = (if (k == 4) 64 else 0).toByte()
            b[17] = 0x10; b[18] = 0x00 // band 4 active
            b[19] = 110 // true peak near -1.2 dBTP
            b[20] = 95  // momentary LUFS near -15.1
            b[21] = 14  // limiter GR ~2 dB
            b[22] = 56; b[23] = 72; b[24] = 64; b[25] = 61
            b[26] = 0xF7.toByte()
        }
        val parsed = parseWorkstationSysExReply(replyBytes) as? WorkstationSysExReply.FxMasterTelem
        assertNotNull(parsed)
        val t = parsed!!.telem
        assertEquals(2, t.trk)
        assertEquals(1, t.slot)
        assertEquals(61, t.activeFxType)
        assertEquals(1, t.activeDyneqBandCount)
        assertTrue(t.dyneqGrDb[4] < -5.5f && t.dyneqGrDb[4] > -6.5f)
        assertTrue(t.truePeakDbtp > -2.0f && t.truePeakDbtp < 0.0f)
        assertTrue(t.momentaryLufs > -16.5f && t.momentaryLufs < -14.0f)
        assertTrue(t.limiterGrDb > 1.5f && t.limiterGrDb < 2.5f)
    }

    @Test
    fun op112Sub14EncodesJumpAndParsesVisiblePages() {
        val j = WorkstationSysEx.jumpToCorePage(140)
        assertEquals(112, j[5].toInt() and 0x7F)
        assertEquals(14, j[6].toInt() and 0x7F)
        assertEquals(0, j[7].toInt() and 0x7F)
        assertEquals(12, j[8].toInt() and 0x7F)
        assertEquals(1, j[9].toInt() and 0x7F)

        val l = WorkstationSysEx.listVisibleCorePages(3, 127)
        assertEquals(14, l[6].toInt() and 0x7F)
        assertEquals(1, l[7].toInt() and 0x7F)
        assertEquals(3, l[8].toInt() and 0x7F)
        assertEquals(127, l[9].toInt() and 0x7F)

        val ackBytes = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 112, 14, 0, 12, 1, 1, 0xF7.toByte())
        val ack = parseWorkstationSysExReply(ackBytes) as? WorkstationSysExReply.QuickJumpAck
        assertNotNull(ack)
        assertEquals(140, ack!!.pageIdx)
        assertTrue(ack.ok)
    }

    @Test
    fun quickJumpCatalogCoversAll61FxAndContextualChips() {
        assertEquals(61, QuickJumpCatalog.FX_ENTRIES.size)
        assertTrue(QuickJumpCatalog.search("dispr").any { it.fxId == 60 })
        assertTrue(QuickJumpCatalog.search("dyneq").any { it.fxId == 61 })
        assertTrue(QuickJumpCatalog.search("npu").any { it.kind == QuickJumpKind.DRAWER })
        val dyn = listOf(CorePageSummary(120, "TUBE R"), CorePageSummary(125, "FEM 3D"))
        assertTrue(QuickJumpCatalog.search("fem", dynamicCorePages = dyn).any { it.corePageId == 125 })
        assertTrue(QuickJumpCatalog.contextualChipsForEngine(61).any { it.id == "drw-vitalis" })
        assertTrue(QuickJumpCatalog.contextualChipsForEngine(7).any { it.id == "drw-b3" })
    }
}
