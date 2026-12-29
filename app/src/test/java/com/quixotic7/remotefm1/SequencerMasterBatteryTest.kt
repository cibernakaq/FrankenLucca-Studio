// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ai.AiSeqScale
import com.quixotic7.remotefm1.ai.AiSeqStep
import com.quixotic7.remotefm1.ai.GrooveStyle
import com.quixotic7.remotefm1.ai.SymbolicGrooveBridge
import com.quixotic7.remotefm1.ui.faceplate.GenLabFamily
import com.quixotic7.remotefm1.ui.faceplate.GenLabMode
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.commitAiSeqStepsToFirmware
import com.quixotic7.remotefm1.ui.faceplate.deck.TESSERA_ENG_NAMES
import com.quixotic7.remotefm1.ui.faceplate.deck.TESSERA_STYLE_NAMES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v5.58 Master Android JVM Sequencer Battery:
 *   - All 40 GEN LAB PRO modes, 6 categories, live Tessera split (0..30 vs 31..39)
 *   - All 15 TESSERA ARCHITECT styles, 4 meters, 4 durations, SPEAC/SWAP/CMT 1..64B/UNDO, 32 CORDS
 *   - FL-GEN-EDIT (FL-CODE truncation + 7-bit clean, FL-GRID corners, all 6 FL-TABLE kinds)
 *   - SymbolicGrooveBridge (GROOVE2G all styles x forces, INPAINT bit-exact unmasked, commit frames)
 */
class SequencerMasterBatteryTest {

    private fun assert7BitSafe(frame: ByteArray) {
        assertEquals(0xF0.toByte(), frame.first())
        assertEquals(0xF7.toByte(), frame.last())
        for (i in 1 until frame.lastIndex) {
            val b = frame[i].toInt() and 0xFF
            assertTrue("Non-7-bit byte $b at index $i", b in 0..127)
        }
    }

    @Test
    fun all40GenLabModesAndCategoriesEncodeCleanly() {
        assertEquals(40, GenLabMode.entries.size)
        assertEquals(7, GenLabFamily.entries.size) // ALL 40 + 6 categories
        for (m in GenLabMode.entries) {
            assertEquals(m.id >= 31, m.isLiveTessera)
            val f = WorkstationSysEx.genUnifiedSetTrk(
                trk = m.id % 8,
                eng = m.id,
                runMode = if (m.isLiveTessera) 1 else 0,
                p0 = m.p1Max.coerceAtMost(127),
                p1 = m.p2Max.coerceAtMost(127),
                p2 = m.p3Max.coerceAtMost(127),
                p3 = 16,
            )
            assert7BitSafe(f)
            assertEquals(m.id, f[9].toInt() and 0x7F)
        }
    }

    @Test
    fun tesseraArchitect15Styles4MetersAndAll32CordsClean() {
        assertEquals(14, TESSERA_ENG_NAMES.size)
        assertEquals(15, TESSERA_STYLE_NAMES.size)
        for (style in 0 until 15) {
            for (meter in 0..3) {
                val f = WorkstationSysEx.tesseraArchitect(
                    subOp = 0,
                    styleOrTrk = style,
                    meterOrBars = meter,
                    durOrPrt = style % 4,
                    speac = style % 2,
                    seed = 1 + (style * 7) % 126,
                )
                assert7BitSafe(f)
            }
        }
        // SWAP, CMT 1..64B, UNDO
        assert7BitSafe(WorkstationSysEx.tesseraArchitect(subOp = 1))
        for (bars in listOf(1, 4, 8, 16, 32, 64)) {
            assert7BitSafe(WorkstationSysEx.tesseraArchitect(subOp = 2, styleOrTrk = 7, meterOrBars = bars, durOrPrt = 2))
        }
        assert7BitSafe(WorkstationSysEx.tesseraArchitect(subOp = 3, styleOrTrk = 7))

        // All 32 live cords across full signed amount extremes
        for (ci in 0 until 32) {
            val fMin = WorkstationSysEx.tesseraCord32Set(ci, true, 12 + (ci % 11), 2, -64, ci % 8, (ci + 3) % 8)
            val fMax = WorkstationSysEx.tesseraCord32Set(ci, true, 12 + (ci % 11), 3, 63, ci % 8, (ci + 5) % 8)
            assert7BitSafe(fMin)
            assert7BitSafe(fMax)
            assertEquals(ci, fMin[8].toInt() and 0x7F)
            assertEquals(0, fMin[12].toInt() and 0x7F)
            assertEquals(127, fMax[12].toInt() and 0x7F)
        }
    }

    @Test
    fun flGenEditCodeGridAndAll6TableKindsEncodeCleanly() {
        // Code truncation at 120 chars & 7-bit safety
        val longExpr = "3@0 & ".repeat(40)
        val fCode = WorkstationSysEx.genEditorSendCode(trk = 5, eng = 10, expr = longExpr)
        assert7BitSafe(fCode)
        assertEquals(120, fCode[10].toInt() and 0x7F)
        for (eng in listOf(4, 8, 10, 13, 20, 127)) {
            assert7BitSafe(WorkstationSysEx.genEditorSendCode(0, eng, "3@0 | 4@1"))
        }
        // Grid corners for QUAD 4x4 (kind=0) and LIFE 16x16 (kind=1)
        assert7BitSafe(WorkstationSysEx.genEditorSetGrid(0, 0, 0, 0, 0))
        assert7BitSafe(WorkstationSysEx.genEditorSetGrid(7, 0, 3, 3, 13))
        assert7BitSafe(WorkstationSysEx.genEditorSetGrid(0, 1, 0, 0, 1))
        assert7BitSafe(WorkstationSysEx.genEditorSetGrid(7, 1, 15, 15, 1))
        // All 6 table kinds
        for (kind in 0..5) {
            assert7BitSafe(WorkstationSysEx.genEditorSetTable(kind % 8, kind, 0, 0))
            assert7BitSafe(WorkstationSysEx.genEditorSetTable(kind % 8, kind, 7, 100))
        }
    }

    @Test
    fun symbolicGrooveBridgeAllStylesAndInpaintAllScales() {
        val bridge = SymbolicGrooveBridge()
        val seed = List(16) { i ->
            if (i % 2 == 0) AiSeqStep(index = i, note = 60 + (i % 7), vel = 100, accent = (i % 4 == 0))
            else AiSeqStep(index = i, note = -1, vel = 0)
        }
        // GROOVE2G across all GrooveStyle x strengths 0/50/100
        for (style in GrooveStyle.entries) {
            for (strength in listOf(0, 50, 100)) {
                val res = bridge.humanizeGroove(seed, style, strength, seed = 7)
                assertEquals(16, res.steps.size)
                res.steps.forEach { st ->
                    assertTrue("Nudge out of bounds: ${st.nudge}", st.nudge in -24..24)
                    if (st.isActive) assertTrue("Vel out of bounds: ${st.vel}", st.vel in 1..127)
                }
                val (nudges, velOffs) = bridge.extractGrooveTensor16(seed, style, strength, seed = 7)
                assertEquals(16, nudges.size)
                assertEquals(16, velOffs.size)
            }
        }
        // INPAINT preserves unmasked steps 0..7 bit-for-bit across all scales
        for (scale in AiSeqScale.entries) {
            val res = bridge.inpaintSteps(seed, maskStart = 8, maskEnd = 15, rootPc = 0, scale = scale, density = 80, seed = 11)
            assertEquals(16, res.steps.size)
            for (i in 0..7) {
                assertEquals("Unmasked step $i mutated for $scale", seed[i], res.steps[i])
            }
        }
        // Commit emits 16 7-bit-safe firmware frames
        val frames = commitAiSeqStepsToFirmware(trk = 3, steps = seed) { true }
        assertEquals(16, frames.size)
        frames.forEach { assert7BitSafe(it) }
    }
}
