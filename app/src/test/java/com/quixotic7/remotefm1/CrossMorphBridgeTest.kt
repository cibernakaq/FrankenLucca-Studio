// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.deck.CrossMorphSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossMorphBridgeTest {
    @Test
    fun modeAndTrajectoryLabelsMatchCore() {
        assertEquals(4, CrossMorphSpec.MODE_LABELS.size)
        assertEquals(4, CrossMorphSpec.TRAJ_LABELS.size)
        assertEquals("EQ-PWR", CrossMorphSpec.MODE_LABELS[0])
        assertEquals("SPEC-4B", CrossMorphSpec.MODE_LABELS[1])
        assertEquals("WASSER-OT", CrossMorphSpec.MODE_LABELS[2])
        assertEquals("X-VOC", CrossMorphSpec.MODE_LABELS[3])
        assertEquals("PING-PONG", CrossMorphSpec.TRAJ_LABELS[1])
        assertEquals("NOTE ABA", CrossMorphSpec.TRAJ_LABELS[3])
    }

    @Test
    fun sysexEncodesEdCrvOp97Cleanly() {
        val msg = CrossMorphSpec.encodeSysEx(
            en = true, ta = 0, tb = 3, mode = 2, traj = 1, mirror = true, pos = 64, rate = 50, depth = 120,
        )
        assertEquals(0xF0.toByte(), msg.first())
        assertEquals(0xF7.toByte(), msg.last())
        assertEquals(99.toByte(), msg[4])
        assertEquals(97.toByte(), msg[5])
        assertEquals(1.toByte(), msg[6])
        assertEquals(1.toByte(), msg[7]) // enabled
        assertEquals(0.toByte(), msg[8]) // trk A
        assertEquals(3.toByte(), msg[9]) // trk B
        assertEquals(2.toByte(), msg[10]) // WASSER-OT
        assertEquals(1.toByte(), msg[11]) // PING-PONG
        assertTrue(msg.drop(1).dropLast(1).all { (it.toInt() and 0x80) == 0 })
    }
}
