// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.DisplayScale
import com.quixotic7.remotefm1.ui.faceplate.DisplayScaleStore
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.fitScaled43
import com.quixotic7.remotefm1.ui.theme.MemPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayScaleTest {
    @Test fun enumFactorsAndDefault() {
        assertEquals(5, DisplayScale.entries.size)
        assertEquals(DisplayScale.X1_50, DisplayScale.DEFAULT)
        assertEquals(1.00f, DisplayScale.X1_00.factor, 0.0001f)
        assertEquals(1.25f, DisplayScale.X1_25.factor, 0.0001f)
        assertEquals(1.50f, DisplayScale.X1_50.factor, 0.0001f)
        assertEquals(1.75f, DisplayScale.X1_75.factor, 0.0001f)
        assertEquals(2.00f, DisplayScale.X2_00.factor, 0.0001f)

        assertEquals(listOf("1.00", "1.25", "1.50", "1.75", "2.00"), DisplayScale.entries.map { it.raw })
        assertEquals(listOf("1×", "1.25×", "1.50×", "1.75×", "2×"), DisplayScale.entries.map { it.label })

        assertEquals(DisplayScale.X1_00, DisplayScale.of("1.00"))
        assertEquals(DisplayScale.X1_75, DisplayScale.of(" 1.75 "))
        assertEquals(DisplayScale.X1_50, DisplayScale.of(null))
        assertEquals(DisplayScale.X1_50, DisplayScale.of("unknown"))
    }

    @Test fun prefsLoadAndSaveAndStore() {
        DisplayScaleStore.resetForTest()
        assertEquals(DisplayScale.X1_50, DisplayScaleStore.current)

        val prefs = MemPrefs()
        assertEquals(DisplayScale.X1_50, DisplayScale.load(prefs))
        assertEquals(DisplayScale.X1_50, DisplayScale.load(null))

        DisplayScale.save(prefs, DisplayScale.X2_00)
        assertEquals("2.00", prefs.getString(DisplayScale.PREF_KEY, null))
        assertEquals(DisplayScale.X2_00, DisplayScale.load(prefs))

        DisplayScaleStore.ensureLoaded(prefs)
        assertEquals(DisplayScale.X2_00, DisplayScaleStore.current)

        DisplayScaleStore.select(prefs, DisplayScale.X1_25)
        assertEquals(DisplayScale.X1_25, DisplayScaleStore.current)
        assertEquals(DisplayScale.X1_25, DisplayScale.load(prefs))
        DisplayScaleStore.resetForTest()
    }

    @Test fun fitScaled43UnclampedAndProportionalClamp() {
        val baseW = 400f
        val baseH = 300f

        // Unclamped across all 5 scales
        for (scale in DisplayScale.entries) {
            val res = fitScaled43(1200f, 900f, baseW, baseH, scale)
            assertEquals(baseW * scale.factor, res.w, 0.001f)
            assertEquals(baseH * scale.factor, res.h, 0.001f)
            assertEquals(4f / 3f, res.w / res.h, 0.0001f)
        }

        // Width-limited clamp (wants 800x600, available 600x500 -> 600x450)
        val wClamp = fitScaled43(600f, 500f, baseW, baseH, DisplayScale.X2_00)
        assertEquals(600f, wClamp.w, 0.001f)
        assertEquals(450f, wClamp.h, 0.001f)
        assertTrue(wClamp.w <= 600f && wClamp.h <= 500f)
        assertEquals(4f / 3f, wClamp.w / wClamp.h, 0.0001f)

        // Height-limited clamp (wants 700x525, available 800x360 -> 480x360)
        val hClamp = fitScaled43(800f, 360f, baseW, baseH, DisplayScale.X1_75)
        assertEquals(480f, hClamp.w, 0.001f)
        assertEquals(360f, hClamp.h, 0.001f)
        assertTrue(hClamp.w <= 800f && hClamp.h <= 360f)
        assertEquals(4f / 3f, hClamp.w / hClamp.h, 0.0001f)

        // Exact tight fit on OPD2514-like 1.50x target
        val exact = DisplayScale.fitScaled43(600f, 450f, baseW, baseH, DisplayScale.X1_50)
        assertEquals(600f, exact.w, 0.001f)
        assertEquals(450f, exact.h, 0.001f)

        // Degenerate bounds
        assertEquals(PSize(0f, 0f), fitScaled43(0f, 300f, baseW, baseH, DisplayScale.X1_50))
        assertEquals(PSize(0f, 0f), fitScaled43(300f, -10f, baseW, baseH, DisplayScale.X1_50))
    }

    @Test fun workstationDisplayRect43TabletSizingAndFallback() {
        val bay = PRect(262f, 46f, 670f, 422f)
        val def = FaceplateLayout.workstationDisplayRect(bay, FaceplateLayout.Kind.PAD_LANDSCAPE, 1.50f, 480, 360)
        assertEquals(552f, def.w, 0.05f)
        assertEquals(414f, def.h, 0.05f)
        assertEquals(4f / 3f, def.w / def.h, 0.001f)

        // 320x320 or <=0 falls back to 480x360 (4:3)
        val emptyShell = FaceplateLayout.workstationDisplayRect(bay, FaceplateLayout.Kind.PAD_LANDSCAPE, 1.50f, 320, 320)
        assertEquals(def.w, emptyShell.w, 0.05f)
        assertEquals(def.h, emptyShell.h, 0.05f)

        val zeroDims = FaceplateLayout.workstationDisplayRect(bay, FaceplateLayout.Kind.PAD_LANDSCAPE, 1.50f, 0, 0)
        assertEquals(def.w, zeroDims.w, 0.05f)
        assertEquals(def.h, zeroDims.h, 0.05f)
    }
}
