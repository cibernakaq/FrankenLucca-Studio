// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.protocol.V548ParitySysEx
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V548ParitySysExTest {
    private fun reply(op: Int, vararg data: Int): ByteArray {
        val out = ByteArray(data.size + 7)
        out[0] = WorkstationSysEx.SYSEX_START
        out[1] = WorkstationSysEx.ID_NON_COMMERCIAL
        out[2] = WorkstationSysEx.HDR_F
        out[3] = WorkstationSysEx.HDR_L
        out[4] = WorkstationSysEx.CMD_C
        out[5] = op.toByte()
        for (i in data.indices) out[6 + i] = (data[i] and 0x7F).toByte()
        out[out.size - 1] = WorkstationSysEx.SYSEX_END
        return out
    }

    @Test
    fun parsesWaveScanMosaicB3SubharmAndCorePages() {
        val wsMsg = reply(94, 46, 2, 1, 80, 96, 1, 10, 11, 12, 13, 14, 15, 16, 17)
        val ws = parseWorkstationSysExReply(wsMsg) as WorkstationSysExReply.WaveScanState
        assertTrue(ws.state.enabled && ws.state.targetVtl)
        assertEquals(80, ws.state.pos)
        assertEquals(32, ws.state.modAmt)
        assertEquals(17, ws.state.slots[7])

        val mMsg = reply(94, 52, 1, 64)
        val mos = parseWorkstationSysExReply(mMsg) as WorkstationSysExReply.MosaicEmbedStatus
        assertTrue(mos.ready)
        assertEquals(64, mos.count)

        val b3Msg = reply(94, 67, 0, 1, 8, 6, 8, 4, 2, 0, 5, 3, 7, 6, 2)
        val b3 = parseWorkstationSysExReply(b3Msg) as WorkstationSysExReply.TonewheelB3State
        assertTrue(b3.state.customEn)
        assertEquals(5, b3.state.bars[6])
        assertEquals(2, b3.state.leslieMic)

        val shMsg = reply(94, 68, 0, 1, 3, 5, 7, 13, 120, 80, 60, 40)
        val sh = parseWorkstationSysExReply(shMsg) as WorkstationSysExReply.SubharmDivState
        assertTrue(sh.state.customEn)
        assertEquals(13, sh.state.divs[3])
        assertEquals(80, sh.state.lvls[1])

        // op 112 sub 9: Core page list
        val pgMsg = reply(112, 9, 0, 7, 1, 12, 1, 'B'.code, '3'.code, 'B'.code, 'A'.code, 'R'.code, 'S'.code)
        val pgs = parseWorkstationSysExReply(pgMsg) as WorkstationSysExReply.CoreEngPagesState
        assertEquals(1, pgs.pages.size)
        assertEquals(140, pgs.pages[0].pageIndex)
        assertEquals("B3BARS", pgs.pages[0].name)

        // All encoders produce 7-bit-safe SysEx frames
        val frames = listOf(
            V548ParitySysEx.waveScanGet(true, 0),
            V548ParitySysEx.wseqSetStep(0, 1, 2, 4, 7, 12, 2, 16),
            V548ParitySysEx.seedsSetTrajEnv(0, true, 1, 2, 64, 80, listOf(200, 300, 400, 500)),
            V548ParitySysEx.vectorSet(0, true, 2, listOf(-32, 32, 32, -32), listOf(-32, -32, 32, 32), listOf(100, 200, 300, 400)),
            V548ParitySysEx.b3Set(0, true, List(9) { 4 }, 3, 1),
            V548ParitySysEx.subharmSet(0, true, listOf(2, 3, 5, 7), listOf(100, 90, 80, 70)),
            V548ParitySysEx.corePageSlotSet(140, 2, true, 99),
        )
        for (f in frames) {
            assertEquals(WorkstationSysEx.SYSEX_START, f[0])
            assertEquals(WorkstationSysEx.SYSEX_END, f.last())
            for (i in 1 until f.lastIndex) assertTrue((f[i].toInt() and 0x80) == 0)
        }
    }
}
