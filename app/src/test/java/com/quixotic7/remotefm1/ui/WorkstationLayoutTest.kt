// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.MidiDesc
import com.quixotic7.remotefm1.midi.ControllerInput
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
import com.quixotic7.remotefm1.ui.faceplate.PadLedStyle
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.Pads4x4Geometry
import com.quixotic7.remotefm1.ui.faceplate.StepStrip16Geometry
import com.quixotic7.remotefm1.ui.faceplate.V090WorkstationState
import com.quixotic7.remotefm1.ui.faceplate.VitalisWavePreset
import com.quixotic7.remotefm1.ui.faceplate.VitalisWavetableMath
import com.quixotic7.remotefm1.ui.faceplate.WORKSTATION_MACROS
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.WorkstationTelemPoller
import com.quixotic7.remotefm1.ui.faceplate.Xyz3dPadGeometry
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertArrayEquals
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
                    assertFalse("${k.name} display vs ribbonStrip", overlaps(d, w.ribbonStrip))
                    assertFalse("${k.name} display vs wheels", overlaps(d, w.wheels))
                    assertFalse("${k.name} display vs bankSwitch", overlaps(d, w.bankSwitch))
                    assertFalse("${k.name} display vs quickNav", overlaps(d, w.quickNav))
                    assertFalse("${k.name} display vs engineSwitcher", overlaps(d, w.engineSwitcher))
                    assertFalse("${k.name} display vs viewSwitcher", overlaps(d, w.viewSwitcher))
                    assertFalse("${k.name} display vs surfaceSwitcher", overlaps(d, w.surfaceSwitcher))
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
                w.bankStepPrev?.let { allRects.add("bankStepPrev" to it) }
                w.bankStepNext?.let { allRects.add("bankStepNext" to it) }
                allRects.add("quickNav" to w.quickNav)
                w.utilityDeck?.let { allRects.add("utilityDeck" to it) }
                allRects.add("engineSwitcher" to w.engineSwitcher)
                allRects.add("viewSwitcher" to w.viewSwitcher)
                allRects.add("surfaceSwitcher" to w.surfaceSwitcher)
                allRects.add("octWell" to w.octRect)
                allRects.add("displayBay" to w.displayBay)
                allRects.add("wheels" to w.wheels)
                allRects.add("ribbonStrip" to w.ribbonStrip)
                allRects.add("keybed" to w.keybed)

                assertTrue("${k.name} scale=$scale hasValidNonOverlappingLayout", w.hasValidNonOverlappingLayout())
                assertFalse("${k.name} pageDots disabled", w.pageDots)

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

    @Test
    fun padLandscapeSwitchersPocketAndThickRibbonAndLowerKeybed() {
        val w = FaceplateLayout.workstation(FaceplateLayout.Kind.PAD_LANDSCAPE)
        assertTrue(w.hasValidNonOverlappingLayout())
        assertFalse(w.pageDots)
        // Switchers sit cleanly inside x=946..1170, y=492..566 pocket
        assertTrue(w.viewSwitcher.minX >= 946f && w.viewSwitcher.maxX <= 1170f)
        assertTrue(w.viewSwitcher.minY >= 492f && w.viewSwitcher.maxY <= 566f)
        assertTrue(w.surfaceSwitcher.minX >= 946f && w.surfaceSwitcher.maxX <= 1170f)
        assertTrue(w.surfaceSwitcher.minY >= 492f && w.surfaceSwitcher.maxY <= 566f)
        assertFalse(overlaps(w.viewSwitcher, w.surfaceSwitcher))

        assertEquals(PRect(144f, 580f, 1026f, 48f), w.ribbonStrip)
        assertEquals(PRect(144f, 634f, 1026f, 182f), w.keybed)
        assertEquals(PRect(24f, 582f, 108f, 234f), w.wheels)
        assertTrue("Expanded keybed/pad bay height >= 180dp", w.keybed.h >= 180f)
        // Compact, collision-free clearance between paramKnobs and ribbonStrip
        w.paramKnobs.forEach { pk ->
            assertTrue("paramKnob maxY (${pk.maxY}) above ribbon (${w.ribbonStrip.minY})", pk.maxY + 8f <= w.ribbonStrip.minY)
        }
    }

    @Test
    fun twoViewModesAndLegacyScreenMigrationAndProtocolBuilders() {
        assertEquals(listOf(FaceplateUi.Page.FULL, FaceplateUi.Page.CONTROLS), FaceplateUi.Page.entries)
        assertEquals(FaceplateUi.Page.FULL, FaceplateUi.Page.of("screen"))
        assertEquals(FaceplateUi.Page.FULL, FaceplateUi.Page.of("full"))
        assertEquals(FaceplateUi.Page.CONTROLS, FaceplateUi.Page.of("controls"))

        val ui = FaceplateUi()
        ui.move(1)
        assertEquals(FaceplateUi.Page.CONTROLS, ui.page)
        ui.move(1)
        assertEquals(FaceplateUi.Page.CONTROLS, ui.page)
        ui.move(-1)
        assertEquals(FaceplateUi.Page.FULL, ui.page)

        assertEquals(listOf(PadLedStyle.RAINBOW, PadLedStyle.FAMILY, PadLedStyle.BEAT_PULSE), PadLedStyle.entries)
        assertEquals(PadLedStyle.FAMILY, PadLedStyle.RAINBOW.next())

        ui.optimisticPartSelect(2)
        assertEquals(2, ui.activePart)
        assertEquals(2, ui.selectedPart)
        ui.optimisticPartSelect(99)
        assertEquals(7, ui.activePart)
        assertEquals(7, ui.selectedPart)

        // Reset op 116 (0x74)
        val rp = WorkstationSysEx.resetPage()
        val rg = WorkstationSysEx.resetGroup()
        val rt = WorkstationSysEx.resetTrack()
        assertEquals(0x74.toByte(), WorkstationSysEx.CMD_RESET)
        assertEquals(0x74.toByte(), rp[5])
        assertEquals(0.toByte(), rp[6])
        assertEquals(1.toByte(), rg[6])
        assertEquals(2.toByte(), rt[6])

        // FX Pad op 117 (0x75)
        val fx = WorkstationSysEx.fxPad(action = 1, pad = 7, fxId = 12)
        assertEquals(0x75.toByte(), WorkstationSysEx.CMD_FX_PAD)
        assertEquals(0x75.toByte(), fx[5])
        assertEquals(1.toByte(), fx[6])
        assertEquals(7.toByte(), fx[7])
        assertEquals(12.toByte(), fx[8])

        // Replies: ResetAck & FxPadAck
        val resetReply = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x74, 0x01, 0x02, 0x00, 0xF7.toByte())
        val parsedReset = parseWorkstationSysExReply(resetReply) as WorkstationSysExReply.ResetAck
        assertEquals(1, parsedReset.subop)
        assertEquals(2, parsedReset.trk)
        assertTrue(parsedReset.ok)
        ui.applyWorkstationReply(parsedReset)
        assertEquals(2, ui.activePart)

        val fxReply = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x75, 0x01, 0x07, 0x0C, 0x00, 0xF7.toByte())
        val parsedFx = parseWorkstationSysExReply(fxReply) as WorkstationSysExReply.FxPadAck
        assertEquals(1, parsedFx.action)
        assertEquals(7, parsedFx.pad)
        assertEquals(12, parsedFx.fxId)
        assertTrue(parsedFx.ok)
        ui.applyWorkstationReply(parsedFx)
    }

    @Test
    fun op118V090EncodingDecodingDefaultsAndFaunaEngine() {
        assertEquals(0x76.toByte(), WorkstationSysEx.CMD_V090)

        // Subop 0: stateV090Query()
        val q = WorkstationSysEx.stateV090Query()
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x00, 0xF7.toByte()),
            q,
        )

        // Subop 1: manualSnapshot()
        val m = WorkstationSysEx.manualSnapshot()
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x01, 0xF7.toByte()),
            m,
        )

        // Subop 2: quickRecall(act, slot)
        val qrSave = WorkstationSysEx.quickRecall(act = 0, slot = 2)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x02, 0x00, 0x02, 0xF7.toByte()),
            qrSave,
        )
        val qrLoad = WorkstationSysEx.quickRecall(act = 1, slot = 3)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x02, 0x01, 0x03, 0xF7.toByte()),
            qrLoad,
        )

        // Subop 3: setV090Config(key, value)
        val cfg = WorkstationSysEx.setV090Config(key = 6, value = 3)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x03, 0x06, 0x03, 0xF7.toByte()),
            cfg,
        )

        // Subop 4: vitalisWriteWaveChunk (14-bit signed, 8192 bias -> lo7, hi7)
        val samples = IntArray(16) { idx ->
            when (idx) {
                0 -> -8192 // -> 0 -> lo=0, hi=0
                1 -> 0     // -> 8192 -> lo=0, hi=64
                2 -> 8191  // -> 16383 -> lo=127, hi=127
                else -> idx * 100
            }
        }
        val waveFrame = WorkstationSysEx.vitalisWriteWaveChunk(slot = 1, frame = 3, chunk = 7, samples16 = samples)
        assertEquals(43, waveFrame.size)
        assertEquals(0x76.toByte(), waveFrame[5])
        assertEquals(4.toByte(), waveFrame[6])
        assertEquals(1.toByte(), waveFrame[7])
        assertEquals(3.toByte(), waveFrame[8])
        assertEquals(7.toByte(), waveFrame[9])
        assertEquals(0, waveFrame[10].toInt() and 0x7F)
        assertEquals(0, waveFrame[11].toInt() and 0x7F)
        assertEquals(0, waveFrame[12].toInt() and 0x7F)
        assertEquals(64, waveFrame[13].toInt() and 0x7F)
        assertEquals(127, waveFrame[14].toInt() and 0x7F)
        assertEquals(127, waveFrame[15].toInt() and 0x7F)
        for (i in 1 until waveFrame.lastIndex) {
            assertTrue("Wave payload 7-bit", (waveFrame[i].toInt() and 0x80) == 0)
        }

        // Subop 5: vitalisWriteHarmChunk
        val mags = IntArray(16) { it * 8 }
        val harmFrame = WorkstationSysEx.vitalisWriteHarmChunk(slot = 2, frame = 5, chunk = 1, mags16 = mags)
        assertEquals(27, harmFrame.size)
        assertEquals(5.toByte(), harmFrame[6])
        assertEquals(2.toByte(), harmFrame[7])
        assertEquals(5.toByte(), harmFrame[8])
        assertEquals(1.toByte(), harmFrame[9])
        assertEquals(120, harmFrame[10 + 15].toInt() and 0x7F)

        // Subop 6: vitalisAudioToWt
        val audioWt = WorkstationSysEx.vitalisAudioToWt(slot = 3, mode = 2, act = 0)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x06, 0x03, 0x02, 0x00, 0xF7.toByte()),
            audioWt,
        )

        // Decode subop 0 36-byte reply
        val stateReply = ByteArray(WorkstationSysEx.V090_STATE_REPLY_BYTES).apply {
            this[0] = 0xF0.toByte()
            this[1] = 0x7D; this[2] = 0x46; this[3] = 0x4C; this[4] = 0x63; this[5] = 0x76
            this[6] = 0 // subop 0
            this[7] = 2 // trk T3
            this[8] = 62 // FAUNA
            this[9] = 1 // voiceAlloc ACTIVE
            this[10] = 1 // takeover JOIN
            this[11] = 75 // voiceSpread
            this[12] = 1 // lcdTone NIGHT_DIM
            this[13] = 1 // junoVca GATE
            this[14] = 1 // junoVcfInv true
            this[15] = 3 // junoChorus I+II
            this[16] = 44 // junoLfoDly
            // modDelta0..7 (64 = 0)
            this[17] = (64 + 25).toByte()
            this[18] = (64 - 18).toByte()
            for (k in 2 until 8) this[17 + k] = 64
            // joinDir0..7
            this[25] = 1 // turnUp
            this[26] = 2 // turnDown
            for (k in 2 until 8) this[25 + k] = 0
            this[33] = 2 // vitalisUsrBank USR2
            this[34] = 1 // vitalisOscMod FM
            this[35] = 0xF7.toByte()
        }
        val parsedState = parseWorkstationSysExReply(stateReply) as WorkstationSysExReply.V090State
        assertEquals(2, parsedState.state.trk)
        assertEquals(62, parsedState.state.engineId)
        assertEquals(1, parsedState.state.voiceAlloc)
        assertEquals(1, parsedState.state.takeover)
        assertEquals(75, parsedState.state.voiceSpread)
        assertEquals(1, parsedState.state.lcdTone)
        assertEquals(1, parsedState.state.junoVca)
        assertTrue(parsedState.state.junoVcfInv)
        assertEquals(3, parsedState.state.junoChorus)
        assertEquals(44, parsedState.state.junoLfoDly)
        assertEquals(25, parsedState.state.modDelta[0])
        assertEquals(-18, parsedState.state.modDelta[1])
        assertEquals(0, parsedState.state.modDelta[7])
        assertEquals(1, parsedState.state.joinDir[0])
        assertEquals(2, parsedState.state.joinDir[1])
        assertEquals(2, parsedState.state.vitalisUsrBank)
        assertEquals(1, parsedState.state.vitalisOscMod)
        assertTrue(parsedState.state.synced)

        // Decode subop 1 & 2 replies and apply into FaceplateUi
        val ui = FaceplateUi()
        assertFalse(ui.v090State.synced)
        assertEquals(0, ui.v090State.takeover)
        assertEquals(List(8) { 0 }, ui.v090State.modDelta)
        assertEquals(List(8) { 0 }, ui.v090State.joinDir)

        ui.applyWorkstationReply(parsedState)
        assertEquals(62, ui.liveEngineId)
        assertEquals(2, ui.activePart)
        assertEquals(25, ui.v090State.modDelta[0])
        assertEquals(1, ui.v090State.joinDir[0])

        val manualReply = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x01, 0x01, 0x00, 0xF7.toByte())
        val parsedManual = parseWorkstationSysExReply(manualReply) as WorkstationSysExReply.V090ManualAck
        assertEquals(1, parsedManual.trk)
        assertTrue(parsedManual.ok)
        ui.applyWorkstationReply(parsedManual)
        assertEquals(1, ui.activePart)

        val qrReply = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x02, 0x00, 0x02, 0x00, 0x0D, 0xF7.toByte())
        val parsedQr = parseWorkstationSysExReply(qrReply) as WorkstationSysExReply.V090QuickRecallAck
        assertEquals(0, parsedQr.act)
        assertEquals(2, parsedQr.slot)
        assertTrue(parsedQr.ok)
        assertEquals(0x0D, parsedQr.validMask)
        ui.applyWorkstationReply(parsedQr)
        assertEquals(0x0D, ui.v090State.quickRecallMask)

        // #62 FAUNA registered
        val fauna = frankenLuccaEngineById(62)
        assertEquals("FAUNA", fauna?.name)
        assertEquals("Bio-Acoustic, Organic & Percussion", fauna?.family)

        // Wave Lines -> 256-sample interpolation & chunk streaming
        val ramp = FloatArray(32) { i -> -1f + 2f * i / 31f }
        val interp = VitalisWavetableMath.interpolateNodesTo256(ramp)
        assertEquals(256, interp.size)
        assertEquals(-8191, interp[0])
        assertEquals(8191, interp[255])
        for (i in 1 until 256) {
            assertTrue("Monotonic ramp sample[$i]", interp[i] >= interp[i - 1])
        }
        val waveChunks = VitalisWavetableMath.buildWaveChunkFrames(slot = 0, frame = 0, samples256 = interp)
        assertEquals(16, waveChunks.size)
        assertEquals(0.toByte(), waveChunks[0][9])
        assertEquals(15.toByte(), waveChunks[15][9])

        val harmPresets = VitalisWavetableMath.presetHarmonics(VitalisWavePreset.SQUARE)
        assertEquals(64, harmPresets.size)
        assertEquals(127, harmPresets[0])
        assertEquals(0, harmPresets[1])
        val harmChunks = VitalisWavetableMath.buildHarmChunkFrames(slot = 1, frame = 2, mags64 = harmPresets)
        assertEquals(4, harmChunks.size)

        // Poller with v090Enabled = true sends stateV090Query alongside requestTelem
        val poller = WorkstationTelemPoller(throttleMs = 120L).apply {
            telemUi = ui
            v090Enabled = true
        }
        val sent = mutableListOf<ByteArray>()
        var inbox = listOf(stateReply)
        poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 100L,
            canPollHost = true,
            setTelemEnabled = {},
            sendSysEx = { sent.add(it); true },
            takeSysEx = { val out = inbox; inbox = emptyList(); out },
        )
        assertTrue(sent.any { it.contentEquals(WorkstationSysEx.requestTelem(arm = true)) })
        assertTrue(sent.any { it.contentEquals(WorkstationSysEx.stateV090Query()) })
        assertEquals(1, poller.v090Updates)

        // Defaults check
        val def = V090WorkstationState()
        assertEquals(0, def.voiceAlloc)
        assertEquals(0, def.takeover)
        assertEquals(0, def.voiceSpread)
        assertEquals(0, def.lcdTone)
        assertFalse(def.junoVcfInv)
        assertFalse(def.synced)
    }

    @Test
    fun ribbonVisibilityAndExpandedBottomSurfaceAcrossAllKindsAndModes() {
        // Policy check: ribbon is hidden for PERF_PADS_4X4, STEP_STRIP_16, and XYZ_3D when alwaysShowRibbon == false
        assertTrue(FaceplateLayout.shouldShowRibbonStrip(HostKeybedMode.COMPACT_TEST, alwaysShowRibbon = false))
        assertTrue(FaceplateLayout.shouldShowRibbonStrip(HostKeybedMode.DUAL_ROW_8OCT, alwaysShowRibbon = false))
        assertFalse(FaceplateLayout.shouldShowRibbonStrip(HostKeybedMode.PERF_PADS_4X4, alwaysShowRibbon = false))
        assertFalse(FaceplateLayout.shouldShowRibbonStrip(HostKeybedMode.STEP_STRIP_16, alwaysShowRibbon = false))
        assertFalse(FaceplateLayout.shouldShowRibbonStrip(HostKeybedMode.XYZ_3D, alwaysShowRibbon = false))
        for (mode in HostKeybedMode.entries) {
            assertTrue(
                "$mode with alwaysShowRibbon=true must show ribbon",
                FaceplateLayout.shouldShowRibbonStrip(mode, alwaysShowRibbon = true),
            )
        }

        for (k in FaceplateLayout.Kind.entries) {
            for (scale in DisplayScalePrefs.PRESETS) {
                val w = FaceplateLayout.workstation(k, displayScale = scale)

                // Keyboard modes & alwaysShowRibbon=true preserve original w.keybed exactly
                for (mode in listOf(HostKeybedMode.COMPACT_TEST, HostKeybedMode.DUAL_ROW_8OCT)) {
                    assertEquals("${k.name} $mode keeps keybed", w.keybed, FaceplateLayout.effectiveKeybedRect(w, mode, alwaysShowRibbon = false))
                }
                for (mode in HostKeybedMode.entries) {
                    assertEquals("${k.name} $mode alwaysShowRibbon=true keeps keybed", w.keybed, FaceplateLayout.effectiveKeybedRect(w, mode, alwaysShowRibbon = true))
                }

                // Performance modes (including XYZ_3D) expand into ribbonStrip + gap when alwaysShowRibbon == false
                for (perfMode in listOf(HostKeybedMode.PERF_PADS_4X4, HostKeybedMode.STEP_STRIP_16, HostKeybedMode.XYZ_3D)) {
                    val eff = FaceplateLayout.effectiveKeybedRect(w, perfMode, alwaysShowRibbon = false)
                    assertEquals("${k.name} $perfMode x unchanged", w.keybed.x, eff.x, 0.01f)
                    assertEquals("${k.name} $perfMode w unchanged", w.keybed.w, eff.w, 0.01f)
                    assertEquals("${k.name} $perfMode top aligned to ribbonStrip", min(w.ribbonStrip.y, w.keybed.y), eff.y, 0.01f)
                    assertEquals("${k.name} $perfMode bottom aligned to keybed", w.keybed.maxY, eff.maxY, 0.01f)
                    assertTrue(
                        "${k.name} $perfMode expanded height (${eff.h}) >= keybed+ribbon (${w.keybed.h + w.ribbonStrip.h})",
                        eff.h >= w.keybed.h + w.ribbonStrip.h - 0.01f,
                    )
                    assertTrue("${k.name} $perfMode inside ref", insideRef(eff, k.ref.w, k.ref.h))
                    assertTrue(
                        "${k.name} $perfMode ratio <= 0.40",
                        eff.h / k.ref.h <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO + 0.0001f,
                    )

                    // Wheel bay stays completely intact and non-overlapping to the left
                    assertTrue("${k.name} $perfMode wheels left of eff", w.wheels.maxX <= eff.minX + 0.01f)
                    assertFalse("${k.name} $perfMode wheels vs eff", overlaps(w.wheels, eff))

                    // Zero collisions with every other control (excluding ribbonStrip which is hidden)
                    assertFalse("${k.name} $perfMode eff vs displayBay", overlaps(eff, w.displayBay))
                    assertFalse("${k.name} $perfMode eff vs display", overlaps(eff, w.display))
                    assertFalse("${k.name} $perfMode eff vs viewSwitcher", overlaps(eff, w.viewSwitcher))
                    assertFalse("${k.name} $perfMode eff vs surfaceSwitcher", overlaps(eff, w.surfaceSwitcher))
                    assertFalse("${k.name} $perfMode eff vs octWell", overlaps(eff, w.octRect))
                    w.navKnobs.forEachIndexed { idx, r -> assertFalse("${k.name} eff vs navKnob[$idx]", overlaps(eff, r)) }
                    w.paramKnobs.forEachIndexed { idx, r -> assertFalse("${k.name} eff vs paramKnob[$idx]", overlaps(eff, r)) }
                    w.partButtons.forEachIndexed { idx, r -> assertFalse("${k.name} eff vs part[$idx]", overlaps(eff, r)) }
                    w.perfButtons.forEachIndexed { idx, r -> assertFalse("${k.name} eff vs perf[$idx]", overlaps(eff, r)) }
                    w.consoleButtons.forEachIndexed { idx, slot -> assertFalse("${k.name} eff vs console[$idx]", overlaps(eff, slot.rect)) }
                }

                // Expanded rect yields taller Pads4x4 & StepStrip16 cells
                val effPads = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.PERF_PADS_4X4, alwaysShowRibbon = false)
                val basePadsGeo = Pads4x4Geometry(PSize(w.keybed.w, w.keybed.h))
                val expPadsGeo = Pads4x4Geometry(PSize(effPads.w, effPads.h))
                assertTrue(
                    "${k.name} expanded pad height (${expPadsGeo.pads[0].rect.h}) > base (${basePadsGeo.pads[0].rect.h})",
                    expPadsGeo.pads[0].rect.h > basePadsGeo.pads[0].rect.h + 4f,
                )

        val effSkiff = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.STEP_STRIP_16, alwaysShowRibbon = false)
                val baseSkiffGeo = StepStrip16Geometry(PSize(w.keybed.w, w.keybed.h))
                val expSkiffGeo = StepStrip16Geometry(PSize(effSkiff.w, effSkiff.h))
                assertTrue(
                    "${k.name} expanded skiff step height (${expSkiffGeo.steps[0].rect.h}) > base (${baseSkiffGeo.steps[0].rect.h})",
                    expSkiffGeo.steps[0].rect.h > baseSkiffGeo.steps[0].rect.h + 10f,
                )

                val effXyz = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.XYZ_3D, alwaysShowRibbon = false)
                val xyzGeo = Xyz3dPadGeometry(PSize(effXyz.w, effXyz.h))
                assertTrue("${k.name} xyz header inside bay", xyzGeo.headerRect.maxY <= effXyz.h + 0.01f)
                assertTrue("${k.name} xyz pad inside bay", xyzGeo.padRect.maxY <= effXyz.h + 0.01f)
                assertFalse("${k.name} xyz pad vs zMeter", overlaps(xyzGeo.padRect, xyzGeo.zMeterRect))
            }
        }
    }

    @Test
    fun xyz3dModeAcrossAllFourFormFactorsAndFivePillSwitcherBudget() {
        assertEquals(5, HostKeybedMode.entries.size)
        assertEquals(HostKeybedMode.XYZ_3D, HostKeybedMode.of("xyz3d"))
        assertFalse(HostKeybedMode.XYZ_3D.isKeyboard)

        for (k in FaceplateLayout.Kind.entries) {
            val w = FaceplateLayout.workstation(k)
            assertTrue("${k.name} hasValidNonOverlappingLayout", w.hasValidNonOverlappingLayout())
            assertTrue("${k.name} surfaceSwitcher min width >= 160dp for 5 pills", w.surfaceSwitcher.w >= 160f)

            val eff = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.XYZ_3D, alwaysShowRibbon = false)
            if (k == FaceplateLayout.Kind.PAD_LANDSCAPE) {
                assertEquals(236f, eff.h, 0.01f)
            } else if (k == FaceplateLayout.Kind.PAD_PORTRAIT) {
                assertEquals(290f, eff.h, 0.01f)
            }
            val geo = Xyz3dPadGeometry(PSize(eff.w, eff.h))
            assertTrue("${k.name} xyz pad width > 200", geo.padRect.w > 200f)
            assertTrue("${k.name} xyz pad height >= 100", geo.padRect.h >= 100f)
        }
    }

    @Test
    fun ergonomicRedistributionOledRailsUtilityDeckAndVocoderSysEx() {
        // PAD_LANDSCAPE ergonomics
        val padL = FaceplateLayout.workstation(FaceplateLayout.Kind.PAD_LANDSCAPE, displayScale = 1.50f)
        assertTrue(padL.hasValidNonOverlappingLayout())
        assertEquals(PRect(24f, 44f, 224f, 38f), padL.quickNav)
        assertEquals(46f, padL.octWell.height, 0.01f)
        assertTrue(padL.octWell.y >= 512f)
        val util = padL.utilityDeck!!
        assertEquals(24f, util.x, 0.01f)
        assertEquals(224f, util.w, 0.01f)
        assertTrue(util.minY >= 442f && util.maxY <= padL.octWell.y)
        assertTrue(padL.bankStepPrev != null && padL.bankStepPrev!!.maxX <= padL.bankSwitch.minX)
        assertTrue(padL.bankStepNext != null && padL.bankStepNext!!.minX >= padL.bankSwitch.maxX)

        // OLED flank rails exist inside displayBay without touching display at 1.50x in Landscape and Portrait
        for (k in listOf(FaceplateLayout.Kind.PAD_LANDSCAPE, FaceplateLayout.Kind.PAD_PORTRAIT)) {
            val w = FaceplateLayout.workstation(k, displayScale = 1.50f, srcW = 480, srcH = 360)
            val lr = w.leftBayRail!!
            val rr = w.rightBayRail!!
            assertTrue("${k.name} leftBayRail inside bay", lr.minX >= w.displayBay.minX && lr.maxX <= w.display.minX)
            assertTrue("${k.name} rightBayRail inside bay", rr.minX >= w.display.maxX && rr.maxX <= w.displayBay.maxX)
            assertFalse("${k.name} leftBayRail vs display", overlaps(lr, w.display))
            assertFalse("${k.name} rightBayRail vs display", overlaps(rr, w.display))
        }

        // Auto-hide rails when wide 16:9 display fills bay horizontally at max zoom
        val zoomedWide = FaceplateLayout.workstation(FaceplateLayout.Kind.PAD_LANDSCAPE, displayScale = 2.00f, srcW = 480, srcH = 272)
        assertEquals(null, zoomedWide.leftBayRail)
        assertEquals(null, zoomedWide.rightBayRail)

        // Vocoder SysEx op 126 encode + decode
        assertEquals(0, WorkstationSysEx.inferVocoderAudioFormat("voice.wav"))
        assertEquals(1, WorkstationSysEx.inferVocoderAudioFormat("beat.MP3"))
        assertEquals(2, WorkstationSysEx.inferVocoderAudioFormat("choir.flac"))
        assertEquals(3, WorkstationSysEx.inferVocoderAudioFormat("speech.ogg"))

        val loadFrame = WorkstationSysEx.vocoderLoadFile(trk = 1, relPath = "/data/vocoder/voc_mod.flac")
        assertEquals(0x7E.toByte(), loadFrame[5])
        assertEquals(1.toByte(), loadFrame[6])
        assertEquals(1.toByte(), loadFrame[7])
        assertEquals(2.toByte(), loadFrame[8])
        val parsedLoad = parseWorkstationSysExReply(loadFrame) as WorkstationSysExReply.VocoderDeckState
        assertTrue(parsedLoad.fileLoaded)
        assertEquals(2, parsedLoad.fmt)

        val micFrame = WorkstationSysEx.vocoderMicToggle(trk = 2, active = true)
        val parsedMic = parseWorkstationSysExReply(micFrame) as WorkstationSysExReply.VocoderDeckState
        assertTrue(parsedMic.micActive)
        assertEquals(2, parsedMic.trk)
    }

    @Test
    fun hideKeysAndWheelsLayoutExpandsDisplayAndRibbonWithoutOverlaps() {
        for (k in FaceplateLayout.Kind.entries) {
            for (scale in DisplayScalePrefs.PRESETS) {
                val normal = FaceplateLayout.workstation(k, displayScale = scale, hideKeysAndWheels = false)
                val hidden = FaceplateLayout.workstation(k, displayScale = scale, hideKeysAndWheels = true)

                assertTrue("${k.name} scale=$scale normal valid", normal.hasValidNonOverlappingLayout())
                assertTrue("${k.name} scale=$scale hidden valid", hidden.hasValidNonOverlappingLayout())
                assertTrue("${k.name} scale=$scale normal hasWheelsAndKeybed", normal.hasWheelsAndKeybed)
                assertFalse("${k.name} scale=$scale hidden omits wheels+keybed", hidden.hasWheelsAndKeybed)

                // Ribbon strip stays visible (even for 4x4 PADS / SKIFF) and grows taller + wider when keys/wheels hide
                assertTrue(FaceplateLayout.shouldShowRibbonStrip(HostKeybedMode.PERF_PADS_4X4, alwaysShowRibbon = false, hideKeysAndWheels = true))
                assertTrue(
                    "${k.name} scale=$scale hidden ribbon taller (${hidden.ribbonStrip.h} > ${normal.ribbonStrip.h})",
                    hidden.ribbonStrip.h > normal.ribbonStrip.h + 10f,
                )
                assertTrue(
                    "${k.name} scale=$scale hidden ribbon wider (${hidden.ribbonStrip.w} > ${normal.ribbonStrip.w})",
                    hidden.ribbonStrip.w > normal.ribbonStrip.w + 10f,
                )
                assertTrue(
                    "${k.name} scale=$scale expanded display bay (${hidden.displayBay.h} > ${normal.displayBay.h})",
                    hidden.displayBay.h > normal.displayBay.h + 20f,
                )
            }
            val defNormal = FaceplateLayout.workstation(k, displayScale = DisplayScalePrefs.DEFAULT, hideKeysAndWheels = false)
            val defHidden = FaceplateLayout.workstation(k, displayScale = DisplayScalePrefs.DEFAULT, hideKeysAndWheels = true)
            assertTrue(
                "${k.name} default 1.50x display grows (${defHidden.display.w}x${defHidden.display.h} > ${defNormal.display.w}x${defNormal.display.h})",
                defHidden.display.w * defHidden.display.h > defNormal.display.w * defNormal.display.h + 100f,
            )
        }

        // Guard invariant: hiding requires a recognized functional MIDI keyboard
        val ui = FaceplateUi()
        assertFalse(ui.externalMidiKeyboardConnected)
        ui.hideKeysAndWheels = true
        assertFalse(ui.effectiveHideKeysAndWheels)
        ui.externalMidiKeyboardConnected = true
        assertTrue(ui.effectiveHideKeysAndWheels)
        ui.externalMidiKeyboardConnected = false
        assertFalse(ui.effectiveHideKeysAndWheels)

        // Virtual MIDI apps (TYPE_VIRTUAL) must not unlock HIDE KB without a connected hardware USB/BLE keyboard
        assertFalse(ControllerInput.hasFunctionalHardwareMidiInput(emptyList()))
        assertFalse(
            ControllerInput.hasFunctionalHardwareMidiInput(
                listOf(
                    ControllerInput.Source("MusiKraken", "MusiKraken", connected = true, error = "", type = MidiDesc.TYPE_VIRTUAL),
                    ControllerInput.Source("MIDI Hub", "MIDI Hub", connected = true, error = "", type = MidiDesc.TYPE_VIRTUAL),
                    ControllerInput.Source("Launchkey", "Launchkey MK4", connected = false, error = "", type = MidiDesc.TYPE_USB),
                    ControllerInput.Source("KeyLab", "KeyLab", connected = true, error = "port busy", type = MidiDesc.TYPE_USB),
                ),
            ),
        )
        assertTrue(
            ControllerInput.hasFunctionalHardwareMidiInput(
                listOf(
                    ControllerInput.Source("MusiKraken", "MusiKraken", connected = true, error = "", type = MidiDesc.TYPE_VIRTUAL),
                    ControllerInput.Source("Launchkey", "Launchkey MK4", connected = true, error = "", type = MidiDesc.TYPE_USB),
                ),
            ),
        )
        assertTrue(
            ControllerInput.hasFunctionalHardwareMidiInput(
                listOf(
                    ControllerInput.Source("BLE Synth KB", "BLE Synth KB", connected = true, error = "", type = MidiDesc.TYPE_BLUETOOTH),
                ),
            ),
        )
    }
}
