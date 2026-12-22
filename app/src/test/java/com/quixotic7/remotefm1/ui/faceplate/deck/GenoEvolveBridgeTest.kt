// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1.ui.faceplate.deck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenoEvolveBridgeTest {

    @Test
    fun parsesTelemetryPacketAndMasksCorrectly() {
        val raw = intArrayOf(
            4,                                // generation
            GenoStatusSnapshot.LOCK_OSC or GenoStatusSnapshot.LOCK_ENV, // lockMask
            3,                                // activeBranch
            2 or (0b00101010 shl 8),          // undoCount=2, stars on B1, B3, B5
            850, 920, 410, 775, 630, 880, 120, 500,
        )
        val snap = GenoStatusSnapshot.parse(raw, rc = 1)
        assertTrue(snap.initialized)
        assertEquals(4, snap.generation)
        assertEquals(3, snap.activeBranch)
        assertEquals(2, snap.undoCount)
        assertTrue(snap.isLocked(GenoStatusSnapshot.LOCK_OSC))
        assertFalse(snap.isLocked(GenoStatusSnapshot.LOCK_FLT))
        assertTrue(snap.isLocked(GenoStatusSnapshot.LOCK_ENV))
        assertFalse(snap.isLocked(GenoStatusSnapshot.LOCK_FX))
        assertTrue(snap.isStarred(1))
        assertTrue(snap.isStarred(3))
        assertTrue(snap.isStarred(5))
        assertFalse(snap.isStarred(0))
        assertEquals(85.0f, snap.branchFitnessPct[0], 0.01f)
        assertEquals(92.0f, snap.branchFitnessPct[1], 0.01f)
        assertEquals(77.5f, snap.branchFitnessPct[3], 0.01f)
    }

    @Test
    fun clampsOutOfRangeFitnessValues() {
        val raw = IntArray(12) { 0 }
        raw[4] = -50
        raw[5] = 1800
        val snap = GenoStatusSnapshot.parse(raw, rc = 0)
        assertFalse(snap.initialized)
        assertEquals(0.0f, snap.branchFitnessPct[0], 0.01f)
        assertEquals(100.0f, snap.branchFitnessPct[1], 0.01f)
    }
}
