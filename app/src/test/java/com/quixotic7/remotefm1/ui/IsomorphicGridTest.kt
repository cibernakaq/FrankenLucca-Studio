// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.IsomorphicGridMath
import com.quixotic7.remotefm1.ui.faceplate.IsomorphicLabelMode
import com.quixotic7.remotefm1.ui.faceplate.IsomorphicLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsomorphicGridTest {
    @Test
    fun fourthsAndWickiHaydenMatchExactIntervalGeometry() {
        // 4ths (LinnStrument): +1 right, +5 up
        assertEquals(48, IsomorphicGridMath.noteAt(0, 0, 48, IsomorphicLayout.FOURTHS))
        assertEquals(49, IsomorphicGridMath.noteAt(1, 0, 48, IsomorphicLayout.FOURTHS))
        assertEquals(53, IsomorphicGridMath.noteAt(0, 1, 48, IsomorphicLayout.FOURTHS))
        // Wicki-Hayden: +2 right, +7 up
        assertEquals(50, IsomorphicGridMath.noteAt(1, 0, 48, IsomorphicLayout.WICKI_HAYDEN))
        assertEquals(55, IsomorphicGridMath.noteAt(0, 1, 48, IsomorphicLayout.WICKI_HAYDEN))
        // Harmonic Table: +7 right, +4 up
        assertEquals(55, IsomorphicGridMath.noteAt(1, 0, 48, IsomorphicLayout.HARMONIC_TABLE))
        assertEquals(52, IsomorphicGridMath.noteAt(0, 1, 48, IsomorphicLayout.HARMONIC_TABLE))
        // Janko: +2 right, +1 up
        assertEquals(50, IsomorphicGridMath.noteAt(1, 0, 48, IsomorphicLayout.JANKO))
        assertEquals(49, IsomorphicGridMath.noteAt(0, 1, 48, IsomorphicLayout.JANKO))
    }

    @Test
    fun xenCustomRespectsUserStepsAndClampsMidiRange() {
        assertEquals(57, IsomorphicGridMath.noteAt(2, 1, 48, IsomorphicLayout.XEN_CUSTOM, customStepX = 3, customStepY = 3))
        assertEquals(127, IsomorphicGridMath.noteAt(20, 20, 84, IsomorphicLayout.XEN_CUSTOM, customStepX = 7, customStepY = 7))
        assertEquals(0, IsomorphicGridMath.noteAt(0, 0, -5, IsomorphicLayout.FOURTHS))
    }

    @Test
    fun smartLabelsFormatNoteDegreeAndCentsAccurately() {
        assertEquals("C3", IsomorphicGridMath.formatLabel(48, 48, IsomorphicLabelMode.NOTE))
        assertEquals("G3", IsomorphicGridMath.formatLabel(55, 48, IsomorphicLabelMode.NOTE))
        assertEquals("d7", IsomorphicGridMath.formatLabel(55, 48, IsomorphicLabelMode.DEGREE, periodSteps = 12))
        assertEquals("d0", IsomorphicGridMath.formatLabel(67, 48, IsomorphicLabelMode.DEGREE, periodSteps = 19))
        assertEquals("+700c", IsomorphicGridMath.formatLabel(55, 48, IsomorphicLabelMode.CENTS, periodSteps = 12))
        assertTrue(IsomorphicGridMath.isRoot(60, 0, 12))
        assertFalse(IsomorphicGridMath.isRoot(61, 0, 12))
    }
}
