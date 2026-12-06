// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINE_FAMILIES
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.stepFrankenLuccaEngineId
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkstationSysExTest {

    private fun assertValidSysexFrame(bytes: ByteArray, expectedSubop: Int) {
        assertTrue("Too short: ${bytes.size}", bytes.size >= 8)
        assertEquals(0xF0.toByte(), bytes[0])
        assertEquals(0x7D.toByte(), bytes[1])
        assertEquals(0x46.toByte(), bytes[2]) // 'F'
        assertEquals(0x4C.toByte(), bytes[3]) // 'L'
        assertEquals(0x63.toByte(), bytes[4]) // 'c'
        assertEquals(0x70.toByte(), bytes[5]) // 'p'
        assertEquals(expectedSubop.toByte(), bytes[6])
        assertEquals(0xF7.toByte(), bytes.last())
        for (i in 1 until bytes.lastIndex) {
            val v = bytes[i].toInt() and 0xFF
            assertTrue("Payload byte $i ($v) must be 7-bit", v in 0..127)
        }
    }

    @Test
    fun subop0Row2KnobMatchesCarril2ASpec() {
        val cw = WorkstationSysEx.knobRow2(0, 1)
        assertValidSysexFrame(cw, 0)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x00, 0x00, 65, 0xF7.toByte()),
            cw,
        )

        val ccw = WorkstationSysEx.knobRow2(3, -5)
        assertValidSysexFrame(ccw, 0)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x00, 0x03, 59, 0xF7.toByte()),
            ccw,
        )

        // Clamps k to 0..3 and delta to -64..63 (0..127)
        val clamped = WorkstationSysEx.knobRow2(9, -100)
        assertValidSysexFrame(clamped, 0)
        assertEquals(3, clamped[7].toInt())
        assertEquals(0, clamped[8].toInt())
    }

    @Test
    fun subop1EnginePrevNext() {
        val prev = WorkstationSysEx.enginePrev()
        assertValidSysexFrame(prev, 1)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x01, 63, 0xF7.toByte()),
            prev,
        )

        val next = WorkstationSysEx.engineNext()
        assertValidSysexFrame(next, 1)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x01, 65, 0xF7.toByte()),
            next,
        )
    }

    @Test
    fun subop2EngineSetById() {
        for (eng in FRANKENLUCCA_ENGINES) {
            val frame = WorkstationSysEx.engineSet(eng.id)
            assertValidSysexFrame(frame, 2)
            assertArrayEquals(
                byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x02, eng.id.toByte(), 0xF7.toByte()),
                frame,
            )
        }
    }

    @Test
    fun subop3PartSelectT1ToT4() {
        for (part in 0..3) {
            val frame = WorkstationSysEx.partSelect(part)
            assertValidSysexFrame(frame, 3)
            assertArrayEquals(
                byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x03, part.toByte(), 0xF7.toByte()),
                frame,
            )
        }
        assertEquals(3, WorkstationSysEx.partSelect(99)[7].toInt())
        assertEquals(0, WorkstationSysEx.partSelect(-2)[7].toInt())
    }

    @Test
    fun subop4ArpLatch() {
        val toggle = WorkstationSysEx.arpLatch()
        assertValidSysexFrame(toggle, 4)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x04, 2, 0xF7.toByte()),
            toggle,
        )
        assertEquals(0, WorkstationSysEx.arpLatch(false)[7].toInt())
        assertEquals(1, WorkstationSysEx.arpLatch(true)[7].toInt())
    }

    @Test
    fun subop5MutateAndUndo() {
        val mut = WorkstationSysEx.mutate()
        assertValidSysexFrame(mut, 5)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x05, 0, 0xF7.toByte()),
            mut,
        )

        val und = WorkstationSysEx.undo()
        assertValidSysexFrame(und, 5)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x05, 1, 0xF7.toByte()),
            und,
        )
    }

    @Test
    fun subop6TapTempo() {
        val tap = WorkstationSysEx.tapTempo()
        assertValidSysexFrame(tap, 6)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x06, 1, 0xF7.toByte()),
            tap,
        )
    }

    @Test
    fun frankenLucca64EnginesIn6FamiliesCompleteAndUnique() {
        assertEquals(6, FRANKENLUCCA_ENGINE_FAMILIES.size)
        assertEquals(64, FRANKENLUCCA_ENGINES.size)
        val ids = FRANKENLUCCA_ENGINES.map { it.id }.toSet()
        assertEquals(64, ids.size)
        // Expected IDs: 0 and 2..64 (1 = retired DIGITAL)
        val expected = (setOf(0) + (2..64).toSet())
        assertEquals(expected, ids)
        assertNull(frankenLuccaEngineById(1))
        assertEquals("ANALOG", frankenLuccaEngineById(0)?.name)
        assertEquals("VA PRO", frankenLuccaEngineById(56)?.name)
        assertEquals("SEEDS", frankenLuccaEngineById(57)?.name)
        assertEquals("FRODHES", frankenLuccaEngineById(58)?.name)
        assertEquals("BS-MONO", frankenLuccaEngineById(59)?.name)
        assertEquals("GRIMM", frankenLuccaEngineById(60)?.name)
        assertEquals("VITALIS", frankenLuccaEngineById(61)?.name)
        assertEquals("FAUNA", frankenLuccaEngineById(62)?.name)
        assertEquals("Mutable & Physical", frankenLuccaEngineById(62)?.family)
        assertEquals("USER DSP", frankenLuccaEngineById(63)?.name)
        assertEquals("Sample, Granular & Vocal", frankenLuccaEngineById(63)?.family)
        assertEquals("NOISE PRO", frankenLuccaEngineById(64)?.name)
        assertEquals("Sample, Granular & Vocal", frankenLuccaEngineById(64)?.family)

        // Wrap-around stepping covers all 64 engines
        assertEquals(56, stepFrankenLuccaEngineId(0, 1))
        assertEquals(40, stepFrankenLuccaEngineId(0, -1))
        assertEquals(0, stepFrankenLuccaEngineId(40, 1))
    }
}
