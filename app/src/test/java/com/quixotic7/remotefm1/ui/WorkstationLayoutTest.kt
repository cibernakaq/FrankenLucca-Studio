// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.midi.TouchMode
import com.quixotic7.remotefm1.ui.faceplate.DisplayScalePrefs
import com.quixotic7.remotefm1.ui.faceplate.DualKeybedGeometry
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KnobPrecision
import com.quixotic7.remotefm1.ui.faceplate.KnobSpec
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.WORKSTATION_MACROS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class WorkstationLayoutTest {

    private fun overlaps(a: PRect, b: PRect, eps: Float = 0.01f): Boolean {
        val ox = min(a.maxX, b.maxX) - maxOf(a.minX, b.minX)
        val oy = min(a.maxY, b.maxY) - maxOf(a.minY, b.minY)
        return ox > eps && oy > eps
    }

    private fun insideRef(r: PRect, refW: Float, refH: Float): Boolean =
        r.minX >= -0.01f && r.minY >= -0.01f && r.maxX <= refW + 0.01f && r.maxY <= refH + 0.01f

    @Test
    fun keybedNeverExceeds40PercentBudgetAcrossAllModesAndScales() {
        for (k in FaceplateLayout.Kind.entries) {
            for (scale in DisplayScalePrefs.PRESETS) {
                val w = FaceplateLayout.workstation(k, displayScale = scale)
                val ratio = w.keybed.h / k.ref.h
                assertTrue(
                    "Workstation ${k.name} scale=$scale keybed height ratio $ratio exceeds 0.40",
                    ratio <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO + 0.0001f,
                )
                assertTrue("Workstation ${k.name} keybed in bounds", insideRef(w.keybed, k.ref.w, k.ref.h))
                for (mode in HostKeybedMode.entries) {
                    val geo = DualKeybedGeometry(PSize(w.keybed.w, w.keybed.h), mode)
                    assertTrue(
                        "${k.name} scale=$scale mode=$mode header inside keybed",
                        geo.headerRect.maxY <= w.keybed.h + 0.01f,
                    )
                    assertTrue(
                        "${k.name} scale=$scale mode=$mode keys non-empty",
                        geo.keys.isNotEmpty(),
                    )
                }
            }
            for (exp in listOf(false, true)) {
                for (a43 in listOf(false, true)) {
                    val f = FaceplateLayout.full(k, expanded = exp, aspect43 = a43)
                    val ratio = f.keybed.h / k.ref.h
                    assertTrue(
                        "Legacy full ${k.name} exp=$exp a43=$a43 keybed ratio $ratio exceeds 0.40",
                        ratio <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO + 0.0001f,
                    )
                }
            }
        }
    }

    @Test
    fun wheelBayReservedToLeftOfKeybedWithoutOverlap() {
        for (k in FaceplateLayout.Kind.entries) {
            val w = FaceplateLayout.workstation(k)
            assertTrue("${k.name} wheels in bounds", insideRef(w.wheels, k.ref.w, k.ref.h))
            assertTrue(
                "${k.name} wheels height <= 40%",
                w.wheels.h / k.ref.h <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO + 0.0001f,
            )
            assertTrue("${k.name} wheels left of keybed", w.wheels.maxX <= w.keybed.minX + 0.01f)
            assertFalse("${k.name} wheels vs keybed", overlaps(w.wheels, w.keybed))
            assertFalse("${k.name} wheels vs displayBay", overlaps(w.wheels, w.displayBay))
        }
    }

    @Test
    fun displayScalesCleanlyAndDefaultsTo43WithoutCollisions() {
        val aspects = listOf(480 to 360, 480 to 272, 240 to 240)
        for (k in FaceplateLayout.Kind.entries) {
            // Empty/uninitialized dims (<= 0 or 320x320) default to 4:3 non-square
            for ((badW, badH) in listOf(0 to 0, -1 to -1, 320 to 320)) {
                val defFallback = FaceplateLayout.workstation(k, displayScale = 1.50f, srcW = badW, srcH = badH)
                assertEquals("${k.name} fallback ($badW,$badH) 4:3", 4f / 3f, defFallback.display.w / defFallback.display.h, 0.02f)
                assertTrue("${k.name} fallback non-square", defFallback.display.w > defFallback.display.h + 1f)
            }

            for ((srcW, srcH) in aspects) {
                var prevW = 0f
                for (scale in DisplayScalePrefs.PRESETS) {
                    val w = FaceplateLayout.workstation(k, displayScale = scale, srcW = srcW, srcH = srcH)
                    val d = w.display
                    val bay = w.displayBay
                    assertTrue("${k.name} scale=$scale display inside bay minX", d.minX >= bay.minX - 0.01f)
                    assertTrue("${k.name} scale=$scale display inside bay minY", d.minY >= bay.minY - 0.01f)
                    assertTrue("${k.name} scale=$scale display inside bay maxX", d.maxX <= bay.maxX + 0.01f)
                    assertTrue("${k.name} scale=$scale display inside bay maxY", d.maxY <= bay.maxY + 0.01f)
                    assertEquals("${k.name} scale=$scale aspect", srcW.toFloat() / srcH.toFloat(), d.w / d.h, 0.02f)
                    assertTrue("${k.name} scale=$scale monotonic growth ($prevW -> ${d.w})", d.w >= prevW - 0.01f)
                    prevW = d.w

                    // Zero collisions with any control
                    assertFalse("${k.name} display vs keybed", overlaps(d, w.keybed))
                    assertFalse("${k.name} display vs wheels", overlaps(d, w.wheels))
                    assertFalse("${k.name} display vs bankSwitch", overlaps(d, w.bankSwitch))
                    assertFalse("${k.name} display vs quickNav", overlaps(d, w.quickNav))
                    assertFalse("${k.name} display vs engineSwitcher", overlaps(d, w.engineSwitcher))
                    assertFalse("${k.name} display vs octWell", overlaps(d, w.octRect))
                    w.navKnobs.forEachIndexed { idx, kr ->
                        assertFalse("${k.name} display vs navKnob[$idx]", overlaps(d, kr))
                    }
                    w.paramKnobs.forEachIndexed { idx, kr ->
                        assertFalse("${k.name} display vs paramKnob[$idx]", overlaps(d, kr))
                    }
                    w.partButtons.forEachIndexed { idx, pr ->
                        assertFalse("${k.name} display vs part[$idx]", overlaps(d, pr))
                    }
                    w.perfButtons.forEachIndexed { idx, pr ->
                        assertFalse("${k.name} display vs perf[$idx]", overlaps(d, pr))
                    }
                    w.consoleButtons.forEachIndexed { idx, btn ->
                        assertFalse("${k.name} display vs console[$idx]", overlaps(d, btn.rect))
                    }
                }
            }
            // Tablet default 1.50x renders generous 4:3 (~540..600dp wide x ~405..450dp tall)
            if (k == FaceplateLayout.Kind.PAD_LANDSCAPE || k == FaceplateLayout.Kind.PAD_PORTRAIT) {
                val def = FaceplateLayout.workstation(k, displayScale = 1.50f, srcW = 480, srcH = 360)
                assertTrue("${k.name} 1.50x width ${def.display.w} in 540..600", def.display.w in 540f..600f)
                assertTrue("${k.name} 1.50x height ${def.display.h} in 405..450", def.display.h in 405f..450f)
                assertEquals("${k.name} 1.50x 4:3", 4f / 3f, def.display.w / def.display.h, 0.01f)
            }
        }
    }

    @Test
    fun eightUnderScreenKnobsInOrderAndCompleteConsoleWithoutOverlaps() {
        for (k in FaceplateLayout.Kind.entries) {
            for (scale in DisplayScalePrefs.PRESETS) {
                val w = FaceplateLayout.workstation(k, displayScale = scale)
                assertEquals("${k.name} nav knobs", 4, w.navKnobs.size)
                assertEquals("${k.name} under-LCD param knobs", 8, w.paramKnobs.size)
                assertEquals("${k.name} part buttons T1..T4", 4, w.partButtons.size)
                assertEquals("${k.name} perf buttons", 4, w.perfButtons.size)

                // All 8 param knobs sit strictly below displayBay
                w.paramKnobs.forEachIndexed { idx, pk ->
                    assertTrue(
                        "${k.name} paramKnob[$idx] (${pk.minY}) below displayBay (${w.displayBay.maxY})",
                        pk.minY >= w.displayBay.maxY - 0.01f,
                    )
                }

                // Ordering: tablets single row K1..K8 left-to-right; phones 2x4 (row0 K1..K4, row1 K5..K8)
                if (k == FaceplateLayout.Kind.PAD_LANDSCAPE || k == FaceplateLayout.Kind.PAD_PORTRAIT) {
                    for (i in 0 until 7) {
                        assertTrue(
                            "${k.name} paramKnob[$i] left of [${i + 1}]",
                            w.paramKnobs[i].maxX <= w.paramKnobs[i + 1].minX + 0.01f,
                        )
                    }
                } else {
                    for (i in 0 until 3) {
                        assertTrue(
                            "${k.name} paramKnob row0[$i] left of [${i + 1}]",
                            w.paramKnobs[i].maxX <= w.paramKnobs[i + 1].minX + 0.01f,
                        )
                        assertTrue(
                            "${k.name} paramKnob row1[${4 + i}] left of [${4 + i + 1}]",
                            w.paramKnobs[4 + i].maxX <= w.paramKnobs[4 + i + 1].minX + 0.01f,
                        )
                    }
                    assertTrue(
                        "${k.name} paramKnob row0 above row1",
                        w.paramKnobs[0].maxY <= w.paramKnobs[4].minY + 0.01f,
                    )
                }

                val labels = w.consoleButtons.mapNotNull { (it.target as? FaceplateLayout.ConsoleTarget.Label)?.label }.toSet()
                val actions = w.consoleButtons.mapNotNull { (it.target as? FaceplateLayout.ConsoleTarget.Action)?.action }.toSet()
                assertEquals("${k.name} all 12 FM-1 grid buttons present", PanelLabel.GRID.toSet(), labels)
                assertEquals("${k.name} HELP and PANIC present", FaceplateLayout.ConsoleAction.entries.toSet(), actions)

                val allRects = mutableListOf<Pair<String, PRect>>()
                w.navKnobs.forEachIndexed { i, r -> allRects.add("navKnob-$i" to r) }
                w.paramKnobs.forEachIndexed { i, r -> allRects.add("paramKnob-$i" to r) }
                w.partButtons.forEachIndexed { i, r -> allRects.add("part-$i" to r) }
                w.perfButtons.forEachIndexed { i, r -> allRects.add("perf-$i" to r) }
                w.consoleButtons.forEachIndexed { i, b -> allRects.add("console-$i" to b.rect) }
                allRects.add("bankSwitch" to w.bankSwitch)
                allRects.add("quickNav" to w.quickNav)
                allRects.add("engineSwitcher" to w.engineSwitcher)
                allRects.add("octWell" to w.octRect)
                allRects.add("displayBay" to w.displayBay)
                allRects.add("wheels" to w.wheels)
                allRects.add("keybed" to w.keybed)

                for ((name, rect) in allRects) {
                    assertTrue("${k.name} scale=$scale $name inside ref ($rect)", insideRef(rect, k.ref.w, k.ref.h))
                }
                for (i in allRects.indices) {
                    for (j in i + 1 until allRects.size) {
                        val (n1, r1) = allRects[i]
                        val (n2, r2) = allRects[j]
                        assertFalse("${k.name} scale=$scale $n1 overlaps $n2 ($r1 vs $r2)", overlaps(r1, r2))
                    }
                }
            }
        }
    }

    @Test
    fun displayScalePrefsSanitizationAndDoubleTapNoOp() {
        assertEquals(1.50f, DisplayScalePrefs.DEFAULT, 0.001f)
        assertEquals(1.50f, DisplayScalePrefs.sanitize(Float.NaN), 0.001f)
        assertEquals(1.00f, DisplayScalePrefs.sanitize(0.4f), 0.001f)
        assertEquals(2.00f, DisplayScalePrefs.sanitize(3.5f), 0.001f)
        assertEquals(1.75f, DisplayScalePrefs.sanitize(1.75f), 0.001f)

        val ui = FaceplateUi()
        assertEquals(FaceplateUi.Page.FULL, ui.page)
        assertEquals(FaceplateUi.KnobBank.PANEL, ui.knobBank)
        assertEquals(1.50f, ui.displayScale, 0.001f)
        ui.setMacroValue(0, 200)
        assertEquals(127, ui.macroValues[0])
        ui.setMacroValue(7, -10)
        assertEquals(0, ui.macroValues[7])
    }

    @Test
    fun macroSpecsAndCcKnobMath() {
        assertEquals(8, WORKSTATION_MACROS.size)
        assertEquals(listOf("TIMB", "ENV", "FILT", "CHAR", "MOTN", "SPAC", "DRIV", "PTCH"), WORKSTATION_MACROS.map { it.label })
        assertEquals((56..63).toList(), WORKSTATION_MACROS.map { it.cc })

        assertEquals(127, KnobSpec.ccValue(64, -80f, KnobPrecision.NORMAL, TouchMode.RELATIVE))
        assertEquals(0, KnobSpec.ccValue(64, 120f, KnobPrecision.NORMAL, TouchMode.RELATIVE))
        assertEquals(79, KnobSpec.ccValue(64, -80f, KnobPrecision.FINE, TouchMode.RELATIVE))
        assertEquals(64, KnobSpec.directAngleCc(0f, -20f))
        assertEquals(0, KnobSpec.directAngleCc(-20f, 20f))
        assertEquals(127, KnobSpec.directAngleCc(20f, 20f))
        assertEquals(-135f, KnobSpec.ccAngle(0), 0.01f)
        assertEquals(135f, KnobSpec.ccAngle(127), 0.01f)
        assertEquals(80, KnobSpec.ccFromAngleDelta(64, 135f, KnobPrecision.FINE))
    }
}
