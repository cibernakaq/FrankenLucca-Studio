// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.deck.GuitarArticSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuitarArticBridgeTest {
    @Test
    fun tenTechniquesAndStringEngineGating() {
        assertEquals(10, GuitarArticSpec.TECH_LABELS.size)
        assertEquals("PICK ALT", GuitarArticSpec.TECH_LABELS[0])
        assertEquals("PALM MUTE", GuitarArticSpec.TECH_LABELS[2])
        assertEquals("RASGUEO", GuitarArticSpec.TECH_LABELS[4])
        assertEquals("PINCH HRM", GuitarArticSpec.TECH_LABELS[7])
        assertEquals("NAT HRM", GuitarArticSpec.TECH_LABELS[8])
        assertEquals("TREM/DEAD", GuitarArticSpec.TECH_LABELS[9])
        assertTrue(GuitarArticSpec.isStringEngine(51)) // PHYS 2
        assertTrue(GuitarArticSpec.isStringEngine(37)) // RINGS
        assertTrue(GuitarArticSpec.isStringEngine(95)) // PORT-HAM
        assertFalse(GuitarArticSpec.isStringEngine(10)) // DRUM
    }

    @Test
    fun sysexEncodesEdCrvOp98Cleanly() {
        val msg = GuitarArticSpec.encodeSetSysEx(ti = 2, tech = 7, pickPos = 32, depth = 110, flags = 0x0F)
        assertEquals(0xF0.toByte(), msg.first())
        assertEquals(0xF7.toByte(), msg.last())
        assertEquals(99.toByte(), msg[4])
        assertEquals(98.toByte(), msg[5])
        assertEquals(1.toByte(), msg[6])
        assertEquals(2.toByte(), msg[7])
        assertEquals(7.toByte(), msg[8])
        assertEquals(32.toByte(), msg[9])
        assertEquals(110.toByte(), msg[10])
        assertEquals(0x0F.toByte(), msg[11])
        assertTrue(msg.drop(1).dropLast(1).all { (it.toInt() and 0x80) == 0 })
    }
}
