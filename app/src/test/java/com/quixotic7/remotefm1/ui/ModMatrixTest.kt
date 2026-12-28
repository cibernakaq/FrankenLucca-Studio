// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.ModMatrixSlot
import com.quixotic7.remotefm1.ui.faceplate.SMAT_CURVES
import com.quixotic7.remotefm1.ui.faceplate.SMAT_DESTS
import com.quixotic7.remotefm1.ui.faceplate.SMAT_POLS
import com.quixotic7.remotefm1.ui.faceplate.SMAT_SOURCES
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.clearModMatrixSlot
import com.quixotic7.remotefm1.ui.faceplate.clearModMatrixTrack
import com.quixotic7.remotefm1.ui.faceplate.commitModMatrixSlot
import com.quixotic7.remotefm1.ui.faceplate.filterModMatrixSlots
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.triggerModGridOpen
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ModMatrixTest {

    private fun buildOp115ReadRangeReply(
        trk: Int,
        start: Int,
        slots: List<ModMatrixSlot>,
    ): ByteArray {
        val out = ByteArray(11 + slots.size * 7)
        out[0] = 0xF0.toByte()
        out[1] = 0x7D
        out[2] = 0x46
        out[3] = 0x4C
        out[4] = 0x63
        out[5] = 0x73
        out[6] = 0x00
        out[7] = (trk and 0x7F).toByte()
        out[8] = (start and 0x7F).toByte()
        out[9] = (slots.size and 0x7F).toByte()
        slots.forEachIndexed { i, s ->
            val base = 10 + i * 7
            val clampedAmt = s.amt.coerceIn(-100, 100)
            out[base] = (s.src and 0x7F).toByte()
            out[base + 1] = (s.dst and 0x7F).toByte()
            out[base + 2] = (s.curve and 0x7F).toByte()
            out[base + 3] = (s.pol and 0x7F).toByte()
            out[base + 4] = (abs(clampedAmt) and 0x7F).toByte()
            out[base + 5] = if (clampedAmt < 0) 1 else 0
            out[base + 6] = if (s.bypass) 1 else 0
        }
        out[out.lastIndex] = 0xF7.toByte()
        return out
    }

    private fun buildOp115WriteSlotReply(
        trk: Int,
        slot: ModMatrixSlot,
        rc: Int = 0,
    ): ByteArray {
        val clampedAmt = slot.amt.coerceIn(-100, 100)
        return byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x73,
            0x01,
            (trk and 0x7F).toByte(),
            (slot.slotIndex and 0x7F).toByte(),
            (slot.src and 0x7F).toByte(),
            (slot.dst and 0x7F).toByte(),
            (slot.curve and 0x7F).toByte(),
            (slot.pol and 0x7F).toByte(),
            (abs(clampedAmt) and 0x7F).toByte(),
            if (clampedAmt < 0) 1 else 0,
            if (slot.bypass) 1 else 0,
            (rc and 0x7F).toByte(),
            0xF7.toByte(),
        )
    }

    private fun buildOp115ClearReply(trk: Int, rc: Int = 0): ByteArray =
        byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x73,
            0x02,
            (trk and 0x7F).toByte(),
            (rc and 0x7F).toByte(),
            0xF7.toByte(),
        )

    @Test
    fun smatTablesMatchUlSmatStateHeaderBitForBit() {
        assertEquals(63, SMAT_SOURCES.size)
        assertEquals("OFF", SMAT_SOURCES[0])
        assertEquals("LFO1", SMAT_SOURCES[1])
        assertEquals("POLY", SMAT_SOURCES[16])
        assertEquals("SLID", SMAT_SOURCES[17])
        assertEquals("MSEG", SMAT_SOURCES[42])
        assertEquals("KMPX1", SMAT_SOURCES[57])
        assertEquals("KMPX2", SMAT_SOURCES[58])
        assertEquals("FLAV", SMAT_SOURCES[59])
        assertEquals("PATHX", SMAT_SOURCES[60])
        assertEquals("PATHY", SMAT_SOURCES[61])
        assertEquals("CHAOS", SMAT_SOURCES[62])

        assertEquals(117, SMAT_DESTS.size)
        assertEquals("OFF", SMAT_DESTS[0])
        assertEquals("PITCH", SMAT_DESTS[1])
        assertEquals("L1VIB", SMAT_DESTS[12])
        assertEquals("L1DEP", SMAT_DESTS[13])
        assertEquals("E1", SMAT_DESTS[20])
        assertEquals("E8", SMAT_DESTS[27])
        assertEquals("VEL", SMAT_DESTS[45])
        assertEquals("M1 A", SMAT_DESTS[46])
        assertEquals("M24 A", SMAT_DESTS[69])
        assertEquals("FMAMT", SMAT_DESTS[70])
        assertEquals("SCDUCK", SMAT_DESTS[91])
        assertEquals("SCNMRP", SMAT_DESTS[111])
        assertEquals("WSCAN", SMAT_DESTS[112])
        assertEquals("TUBE", SMAT_DESTS[113])
        assertEquals("FEM", SMAT_DESTS[114])
        assertEquals("XMORPH", SMAT_DESTS[115])
        assertEquals("SPATAZ", SMAT_DESTS[116])
        assertEquals("M25 A", SMAT_DESTS[92])
        assertEquals("M40 A", SMAT_DESTS[107])
        assertEquals("KMPX M", SMAT_DESTS[108])
        assertEquals("KMPX E", SMAT_DESTS[109])
        assertEquals("FLAVR", SMAT_DESTS[110])

        assertEquals(listOf("LIN", "EXP", "LOG", "S-CRV", "STEP"), SMAT_CURVES)
        assertEquals(listOf("BI", "UNI", "ABS", "GATE"), SMAT_POLS)
    }

    @Test
    fun op115RequestEncodingAndSignedAmtRoundtrip() {
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x73, 0x00, 0x02, 0x00, 20, 0xF7.toByte()),
            WorkstationSysEx.smatReadRange(trk = 2, start = 0, count = 20),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x73, 0x00, 0x02, 20, 20, 0xF7.toByte()),
            WorkstationSysEx.smatReadRange(trk = 2, start = 20, count = 20),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x73, 0x02, 0x03, 0xF7.toByte()),
            WorkstationSysEx.smatClearTrack(trk = 3),
        )

        // Signed amtMag/amtNeg roundtrip across -100..+100
        for (amt in listOf(-100, -75, -1, 0, 1, 54, 100)) {
            val slot = ModMatrixSlot(
                slotIndex = 17,
                src = 42,
                dst = 28,
                amt = amt,
                curve = 3,
                pol = 2,
                bypass = amt < 0,
            )
            val req = WorkstationSysEx.smatWriteSlot(trk = 1, slot = slot)
            assertEquals(17, req.size)
            assertEquals(0x73.toByte(), req[5])
            assertEquals(0x01.toByte(), req[6])
            assertEquals(1, req[7].toInt())
            assertEquals(17, req[8].toInt())
            assertEquals(42, req[9].toInt())
            assertEquals(28, req[10].toInt())
            assertEquals(3, req[11].toInt())
            assertEquals(2, req[12].toInt())
            assertEquals(abs(amt), req[13].toInt())
            assertEquals(if (amt < 0) 1 else 0, req[14].toInt())
            assertEquals(if (amt < 0) 1 else 0, req[15].toInt())
            assertEquals(0xF7.toByte(), req[16])

            // Simulate firmware reply echo with rc=0 and verify exact roundtrip
            val repBytes = buildOp115WriteSlotReply(trk = 1, slot = slot, rc = 0)
            val decoded = parseWorkstationSysExReply(repBytes) as WorkstationSysExReply.ModMatrixSlotUpdated
            assertTrue(decoded.ok)
            assertEquals(1, decoded.trk)
            assertEquals(slot, decoded.slot)
        }

        // Clamping out-of-range inputs
        val clampedReq = WorkstationSysEx.smatWriteSlot(
            trk = 9,
            slot = 99,
            src = 5,
            dst = 6,
            curve = 99,
            pol = -2,
            amt = -250,
            bypass = true,
        )
        assertEquals(7, clampedReq[7].toInt())
        assertEquals(39, clampedReq[8].toInt())
        assertEquals(4, clampedReq[11].toInt())
        assertEquals(0, clampedReq[12].toInt())
        assertEquals(100, clampedReq[13].toInt())
        assertEquals(1, clampedReq[14].toInt())
        assertEquals(1, clampedReq[15].toInt())
    }

    @Test
    fun op115BulkRangeDecoderHandlesTwo20SlotChunksAndMalformedGuards() {
        val first20 = (0 until 20).map { i ->
            ModMatrixSlot(
                slotIndex = i,
                src = (i + 1) % SMAT_SOURCES.size,
                dst = (i * 3 + 1) % SMAT_DESTS.size,
                amt = if (i % 2 == 0) i * 5 else -i * 5,
                curve = i % SMAT_CURVES.size,
                pol = i % SMAT_POLS.size,
                bypass = i % 4 == 0,
            )
        }
        val second20 = (20 until 40).map { i ->
            ModMatrixSlot(
                slotIndex = i,
                src = if (i == 39) 59 else 0,
                dst = if (i == 39) 110 else 0,
                amt = if (i == 39) -100 else 0,
                curve = 4,
                pol = 3,
                bypass = false,
            )
        }

        val frame0 = buildOp115ReadRangeReply(trk = 2, start = 0, slots = first20)
        val frame20 = buildOp115ReadRangeReply(trk = 2, start = 20, slots = second20)
        assertEquals(151, frame0.size)
        assertEquals(151, frame20.size)

        val rep0 = parseWorkstationSysExReply(frame0) as WorkstationSysExReply.ModMatrixRange
        val rep20 = parseWorkstationSysExReply(frame20) as WorkstationSysExReply.ModMatrixRange
        assertEquals(2, rep0.trk)
        assertEquals(0, rep0.start)
        assertEquals(first20, rep0.slots)
        assertEquals(20, rep20.start)
        assertEquals(second20, rep20.slots)

        // Malformed guards
        assertNull(parseWorkstationSysExReply(frame0.copyOf(frame0.size - 1)))
        assertNull(parseWorkstationSysExReply(frame0.copyOf().also { it[7] = 8 })) // trk=8 invalid
        assertNull(parseWorkstationSysExReply(frame0.copyOf().also { it[8] = 40 })) // start=40 invalid
        assertNull(parseWorkstationSysExReply(frame0.copyOf().also { it[8] = 25 })) // 25+20 > 40 invalid
        assertNull(parseWorkstationSysExReply(frame0.copyOf().also { it[10] = 0x80.toByte() })) // non-7-bit
        assertNull(parseWorkstationSysExReply(frame0.copyOf().also { it[2] = 0x00 })) // bad header

        val badWrite = buildOp115WriteSlotReply(0, ModMatrixSlot(0), 0)
        assertNull(parseWorkstationSysExReply(badWrite.copyOf(17)))
        assertNull(parseWorkstationSysExReply(badWrite.copyOf().also { it[8] = 40 }))
        assertNull(parseWorkstationSysExReply(badWrite.copyOf().also { it[7] = 8 }))

        val badClear = buildOp115ClearReply(0, 0)
        assertNull(parseWorkstationSysExReply(badClear.copyOf(9)))
        assertNull(parseWorkstationSysExReply(badClear.copyOf().also { it[6] = 3 })) // unknown subop
        assertNull(parseWorkstationSysExReply(badClear.copyOf().also { it[7] = 8 })) // invalid trk
    }

    @Test
    fun faceplateUiApplyWorkstationReplyUpdatesModSlotsAndClearState() {
        val ui = FaceplateUi()
        assertEquals(40, ui.modSlots.size)
        assertFalse(ui.modGridOpen)
        assertTrue(ui.modSlots.all { it.src == 0 && it.dst == 0 && it.amt == 0 && !it.bypass })

        val first20 = (0 until 20).map { i ->
            ModMatrixSlot(slotIndex = i, src = i + 1, dst = i + 2, amt = 50 - i * 4, curve = 1, pol = 0, bypass = false)
        }
        val second20 = (20 until 40).map { i ->
            ModMatrixSlot(slotIndex = i, src = 0, dst = 0, amt = 0, curve = 0, pol = 0, bypass = false)
        }

        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp115ReadRangeReply(1, 0, first20))!!)
        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp115ReadRangeReply(1, 20, second20))!!)
        assertEquals(1, ui.activePart)
        assertEquals(first20[5], ui.modSlots[5])
        assertEquals(second20[19], ui.modSlots[39])

        // Slot write reply ok=true updates slot; ok=false does not overwrite
        val updated = ModMatrixSlot(slotIndex = 39, src = 59, dst = 110, amt = -88, curve = 4, pol = 3, bypass = true)
        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp115WriteSlotReply(1, updated, rc = 0))!!)
        assertEquals(updated, ui.modSlots[39])

        val failedUpdate = updated.copy(amt = 12, bypass = false)
        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp115WriteSlotReply(1, failedUpdate, rc = 1))!!)
        assertEquals(updated, ui.modSlots[39])

        // Clear reply ok=false leaves intact; ok=true wipes all 40 slots
        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp115ClearReply(1, rc = 1))!!)
        assertEquals(updated, ui.modSlots[39])

        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp115ClearReply(1, rc = 0))!!)
        assertTrue(ui.modSlots.all { it.src == 0 && it.dst == 0 && it.amt == 0 && !it.bypass })

        // Core unload clearWorkstationTelemetry resets modSlots
        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp115WriteSlotReply(2, updated, rc = 0))!!)
        assertEquals(updated, ui.modSlots[39])
        ui.clearWorkstationTelemetry()
        assertTrue(ui.modSlots.all { it.src == 0 && it.dst == 0 && it.amt == 0 && !it.bypass })
    }

    @Test
    fun modMatrixActionsEmitSysExOptimisticallyAndFilterActiveSlots() {
        val ui = FaceplateUi().apply { activePart = 2 }
        val sent = mutableListOf<ByteArray>()

        val (r1, r2) = triggerModGridOpen(ui) { sent.add(it); true }
        assertTrue(ui.modGridOpen)
        assertEquals(2, sent.size)
        assertArrayEquals(WorkstationSysEx.smatReadRange(2, 0, 20), r1)
        assertArrayEquals(WorkstationSysEx.smatReadRange(2, 20, 20), r2)

        val edited = ModMatrixSlot(slotIndex = 4, src = 42, dst = 28, amt = -64, curve = 3, pol = 0, bypass = false)
        commitModMatrixSlot(ui, edited) { sent.add(it); true }
        assertEquals(edited, ui.modSlots[4])
        assertArrayEquals(WorkstationSysEx.smatWriteSlot(2, edited), sent.last())

        // Bypassed configured slot remains visible in ACTIVE ONLY so user can un-bypass
        val bypassed = edited.copy(bypass = true)
        commitModMatrixSlot(ui, bypassed) { sent.add(it); true }
        val activeOnly = filterModMatrixSlots(ui.modSlots, activeOnly = true)
        assertEquals(1, activeOnly.size)
        assertEquals(4, activeOnly[0].slotIndex)
        assertEquals(40, filterModMatrixSlots(ui.modSlots, activeOnly = false).size)

        clearModMatrixSlot(ui, 4) { sent.add(it); true }
        assertEquals(ModMatrixSlot(slotIndex = 4), ui.modSlots[4])
        assertTrue(filterModMatrixSlots(ui.modSlots, activeOnly = true).isEmpty())

        commitModMatrixSlot(ui, edited) { sent.add(it); true }
        assertEquals(1, filterModMatrixSlots(ui.modSlots, activeOnly = true).size)
        val clrFrame = clearModMatrixTrack(ui) { sent.add(it); true }
        assertArrayEquals(WorkstationSysEx.smatClearTrack(2), clrFrame)
        assertTrue(ui.modSlots.all { !it.isConfigured })
    }
}
