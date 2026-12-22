// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.DrumChannelTarget
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KeybedGeometry
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.PadScale
import com.quixotic7.remotefm1.ui.faceplate.Pads4x4Geometry
import com.quixotic7.remotefm1.ui.faceplate.Pads4x4Spec
import com.quixotic7.remotefm1.ui.faceplate.Pads4x4SubMode
import com.quixotic7.remotefm1.ui.faceplate.SkiffTriggerMode
import com.quixotic7.remotefm1.ui.faceplate.StepStrip16Geometry
import com.quixotic7.remotefm1.ui.faceplate.StepStripSpec
import com.quixotic7.remotefm1.ui.theme.MemPrefs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class PerformanceSurfacesTest {

    private fun overlaps(a: PRect, b: PRect, eps: Float = 0.01f): Boolean {
        val ox = min(a.maxX, b.maxX) - maxOf(a.minX, b.minX)
        val oy = min(a.maxY, b.maxY) - maxOf(a.minY, b.minY)
        return ox > eps && oy > eps
    }

    @Test
    fun hostKeybedModeAllFiveModesPersistenceRoundtrip() {
        assertEquals(6, HostKeybedMode.entries.size)
        assertEquals(HostKeybedMode.COMPACT_TEST, HostKeybedMode.DEFAULT)
        assertEquals("compact", HostKeybedMode.COMPACT_TEST.raw)
        assertEquals("dual8", HostKeybedMode.DUAL_ROW_8OCT.raw)
        assertEquals("pads4x4", HostKeybedMode.PERF_PADS_4X4.raw)
        assertEquals("skiff16", HostKeybedMode.STEP_STRIP_16.raw)
        assertEquals("iso", HostKeybedMode.ISOMORPHIC.raw)
        assertEquals("xyz3d", HostKeybedMode.XYZ_3D.raw)
        assertEquals(6, HostKeybedMode.entries.map { it.raw }.toSet().size)
        assertEquals(6, HostKeybedMode.entries.map { it.label }.toSet().size)

        assertTrue(HostKeybedMode.COMPACT_TEST.isKeyboard)
        assertTrue(HostKeybedMode.DUAL_ROW_8OCT.isKeyboard)
        assertFalse(HostKeybedMode.PERF_PADS_4X4.isKeyboard)
        assertFalse(HostKeybedMode.STEP_STRIP_16.isKeyboard)
        assertFalse(HostKeybedMode.XYZ_3D.isKeyboard)

        assertEquals(HostKeybedMode.PERF_PADS_4X4, HostKeybedMode.of(" PADS4X4 "))
        assertEquals(HostKeybedMode.STEP_STRIP_16, HostKeybedMode.of("skiff16"))
        assertEquals(HostKeybedMode.XYZ_3D, HostKeybedMode.of(" XYZ3D "))
        assertEquals(HostKeybedMode.COMPACT_TEST, HostKeybedMode.of("unknown"))
        assertEquals(HostKeybedMode.COMPACT_TEST, HostKeybedMode.of(null))

        val prefs = MemPrefs()
        assertEquals(HostKeybedMode.COMPACT_TEST, HostKeybedMode.load(prefs))

        for (mode in HostKeybedMode.entries) {
            KeybedSettingsStore.selectMode(prefs, mode)
            assertEquals(mode, KeybedSettingsStore.mode)
            assertEquals(mode.raw, prefs.getString(HostKeybedMode.PREF_KEY, null))

            KeybedSettingsStore.resetForTest(isTablet = true)
            assertEquals(HostKeybedMode.COMPACT_TEST, KeybedSettingsStore.mode)

            KeybedSettingsStore.ensureLoaded(prefs, isTablet = true)
            assertEquals(mode, KeybedSettingsStore.mode)
        }
        KeybedSettingsStore.resetForTest(isTablet = true)
    }

    @Test
    fun pads4x4ScaleNotesTriadsAndVelocityCurve() {
        // Y velocity curve: top = 20, bottom = 127, clamped outside (v5.33 ghost notes)
        val padRect = PRect(10f, 20f, 80f, 40f)
        assertEquals(20, Pads4x4Spec.velocityAtY(20f, padRect))
        assertEquals(20, Pads4x4Spec.velocityAtY(0f, padRect))
        assertEquals(127, Pads4x4Spec.velocityAtY(60f, padRect))
        assertEquals(127, Pads4x4Spec.velocityAtY(90f, padRect))
        val mid = Pads4x4Spec.velocityAtY(40f, padRect)
        assertTrue("midpoint vel=$mid in 72..75", mid in 72..75)

        // C Major scale in octave 3: C3=48 .. C4=60
        val cMajNotes = (0..7).map { Pads4x4Spec.scaleNoteMidi(0, 3, PadScale.MAJOR, it) }
        assertEquals(listOf(48, 50, 52, 53, 55, 57, 59, 60), cMajNotes)

        // Diatonic triads in C Major: I, ii, iii, IV, V, vi, vii°, VIII
        val triads = (0..7).map { deg ->
            val notes = Pads4x4Spec.triadNotesForDegree(0, 3, PadScale.MAJOR, deg)
            Pads4x4Spec.romanNumeralForTriad(deg, notes) to notes
        }
        assertEquals("I", triads[0].first)
        assertEquals(listOf(48, 52, 55), triads[0].second)
        assertEquals("ii", triads[1].first)
        assertEquals(listOf(50, 53, 57), triads[1].second)
        assertEquals("vii°", triads[6].first)
        assertEquals(listOf(59, 62, 65), triads[6].second)
        assertEquals("VIII", triads[7].first)
        assertEquals(listOf(60, 64, 67), triads[7].second)

        // Describe 16 pads in SCALE_CHORDS mode
        val desc = Pads4x4Spec.describePads(Pads4x4SubMode.SCALE_CHORDS, rootPc = 0, octave = 3, scale = PadScale.MAJOR)
        assertEquals(16, desc.size)
        // Bottom-left pad (row=3, col=0 -> index 12) = C3
        val bottomLeft = desc[12]
        assertEquals("C3", bottomLeft.label)
        assertEquals(Pads4x4Spec.PadAction.Notes(listOf(48), channel = 0), bottomLeft.action)
        // Row=1, col=0 (index 4) = Triad I
        assertEquals("I", desc[4].label)
        assertEquals(Pads4x4Spec.PadAction.Notes(listOf(48, 52, 55), channel = 0), desc[4].action)
    }

    @Test
    fun pads4x4GmDrumsArpSnapsAndWaypointsEncoding() {
        // GM Drums 36..51 mapped bottom-to-top
        val activePads = Pads4x4Spec.describePads(
            subMode = Pads4x4SubMode.DRUMS,
            drumTarget = DrumChannelTarget.ACTIVE_TRACK,
            activePart = 2,
        )
        assertEquals(16, activePads.size)
        val drumNotes = activePads.map { (it.action as Pads4x4Spec.PadAction.Notes).midiNotes.single() }.toSet()
        assertEquals((36..51).toSet(), drumNotes)
        assertEquals("KICK", activePads[12].label) // row 3, col 0 -> 36
        assertEquals(Pads4x4Spec.PadAction.Notes(listOf(36), channel = 2), activePads[12].action)
        assertEquals("RIDE", activePads[3].label)  // row 0, col 3 -> 51
        assertEquals(Pads4x4Spec.PadAction.Notes(listOf(51), channel = 2), activePads[3].action)

        // Ch 10 routing uses MIDI channel index 9
        val ch10Pads = Pads4x4Spec.describePads(
            subMode = Pads4x4SubMode.DRUMS,
            drumTarget = DrumChannelTarget.GM_CH10,
            activePart = 2,
        )
        assertEquals(9, (ch10Pads[12].action as Pads4x4Spec.PadAction.Notes).channel)

        // ARP_SNAPS: top 8 = ARP 1..8 (CC 90), bottom 8 = WP 1..8 (op 108 / CC 80..87)
        val arpPads = Pads4x4Spec.describePads(Pads4x4SubMode.ARP_SNAPS, activePart = 1)
        assertEquals("ARP 1", arpPads[0].label)
        assertEquals("ARP 8", arpPads[7].label)
        assertEquals("WP 1", arpPads[8].label)
        assertEquals("WP 8", arpPads[15].label)
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 90, 3), Pads4x4Spec.arpSnapCcBytes(3, save = false, channel = 1))
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 90, 67), Pads4x4Spec.arpSnapCcBytes(3, save = true, channel = 1))
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 85, 64), Pads4x4Spec.sceneCcBytes(5, 64, channel = 0))

        // Waypoints SysEx frames (ED_CRV op 108)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 108, 12, 1, 4, 0xF7.toByte()),
            Pads4x4Spec.waypointsFavSysEx(trk = 1, slot = 4, save = false),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 108, 11, 2, 7, 0xF7.toByte()),
            Pads4x4Spec.waypointsFavSysEx(trk = 2, slot = 7, save = true),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 108, 1, 0, 127, 127, 1, 0xF7.toByte()),
            Pads4x4Spec.waypointsCornerSysEx(trk = 0, corner = 3, capture = false),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 108, 3, 0, 1, 48, 65, 1, 0xF7.toByte()),
            Pads4x4Spec.waypointsOrbitSysEx(trk = 0, orbitOn = true, shape = 1),
        )

        // WAYPOINTS submode covers 8 Favs + 4 Corners + 4 Orbit presets
        val wpPads = Pads4x4Spec.describePads(Pads4x4SubMode.WAYPOINTS)
        assertEquals("WP 1", wpPads[0].label)
        assertEquals("CRN A", wpPads[8].label)
        assertEquals("ORB OFF", wpPads[12].label)
        assertEquals("WANDER", wpPads[15].label)

        // v5.33: Tracks 5..8 (activePart = 7) no longer clamped to 3
        val t8Pads = Pads4x4Spec.describePads(Pads4x4SubMode.DRUMS, activePart = 7)
        val t8Act = t8Pads.first().action as Pads4x4Spec.PadAction.Notes
        assertEquals(7, t8Act.channel)

        // v5.33: SLICES, LEVELS_16, MUTE_LAUNCH pad modes
        val slicePads = Pads4x4Spec.describePads(Pads4x4SubMode.SLICES, activePart = 4)
        assertEquals(16, slicePads.size)
        assertTrue(slicePads.first().action is Pads4x4Spec.PadAction.SliceChop)
        val lvlPads = Pads4x4Spec.describePads(Pads4x4SubMode.LEVELS_16, activePart = 2)
        assertEquals(16, lvlPads.size)
        val vels = lvlPads.map { (it.action as Pads4x4Spec.PadAction.FixedVelNote).fixedVel }.sorted()
        assertEquals(20, vels.first())
        assertEquals(127, vels.last())
        val mutePads = Pads4x4Spec.describePads(Pads4x4SubMode.MUTE_LAUNCH)
        assertEquals(16, mutePads.size)
        assertTrue(mutePads.take(8).all { it.action is Pads4x4Spec.PadAction.TrackMuteToggle })
        assertTrue(mutePads.drop(8).all { it.action is Pads4x4Spec.PadAction.SceneLaunch })
    }

    @Test
    fun pads4x4GeometryNonOverlapAndHitTestingAcrossAllLayouts() {
        for (kind in FaceplateLayout.Kind.entries) {
            val w = FaceplateLayout.workstation(kind)
            val g = Pads4x4Geometry(PSize(w.keybed.w, w.keybed.h))
            assertEquals("${kind.name} 16 pads", 16, g.pads.size)
            assertFalse("${kind.name} header vs grid", overlaps(g.headerRect, g.gridRect))
            assertTrue("${kind.name} grid inside keybed", g.gridRect.maxY <= w.keybed.h + 0.01f)
            assertTrue("${kind.name} grid width inside keybed", g.gridRect.maxX <= w.keybed.w + 0.01f)

            for (i in g.pads.indices) {
                val p = g.pads[i]
                assertTrue("${kind.name} pad $i inside grid", g.gridRect.contains(p.rect.midX, p.rect.midY))
                assertEquals("${kind.name} hit pad $i", i, g.padAt(p.rect.midX, p.rect.midY)?.index)
                for (j in i + 1 until g.pads.size) {
                    assertFalse("${kind.name} pad $i vs $j", overlaps(p.rect, g.pads[j].rect))
                }
            }
            assertNull("${kind.name} header is not a pad", g.padAt(g.headerRect.midX, g.headerRect.midY))
        }
    }

    @Test
    fun stepStrip16StepMappingTouchPointsAndHitTesting() {
        assertEquals(SkiffTriggerMode.STEP, SkiffTriggerMode.entries.first())
        assertEquals(3, SkiffTriggerMode.entries.size)

        for (step in 0 until 16) {
            assertEquals(KeybedGeometry.NATURALS[step], StepStripSpec.hwKeyIndexForStep(step))
            assertEquals(53 + KeybedGeometry.NATURALS[step], StepStripSpec.midiNoteForStep(step))
            assertEquals(step + 1, StepStripSpec.displayStepNumber(step, page = 0))
            assertEquals(step + 17, StepStripSpec.displayStepNumber(step, page = 1))
            assertEquals(step + 49, StepStripSpec.displayStepNumber(step, page = 3))

            // Verify rfm1_touch footer bar mapping matches firmware formula: scol = ((x - 12) * 16) / (sw - 24)
            for ((fbW, fbH) in listOf(240 to 240, 480 to 272, 480 to 360)) {
                val (tx, ty) = StepStripSpec.footerTouchPoint(step, fbW, fbH)
                val bw = fbW - 24
                val decodedCol = (((tx - 12).coerceIn(0, bw)) * 16) / bw
                assertEquals("fb=${fbW}x$fbH step=$step", step, decodedCol)
                assertTrue("fb=${fbW}x$fbH y in footer", ty in (fbH - 16) until fbH)
            }
        }

        for (kind in FaceplateLayout.Kind.entries) {
            val w = FaceplateLayout.workstation(kind)
            val g = StepStrip16Geometry(PSize(w.keybed.w, w.keybed.h))
            assertEquals("${kind.name} 16 steps", 16, g.steps.size)
            assertFalse("${kind.name} header vs strip", overlaps(g.headerRect, g.stripRect))
            assertTrue("${kind.name} strip inside keybed", g.stripRect.maxY <= w.keybed.h + 0.01f)
            assertTrue("${kind.name} beat group gap > inner gap", g.groupGap > g.gap)

            for (i in g.steps.indices) {
                val c = g.steps[i]
                assertEquals("${kind.name} hit step $i", i, g.stepAt(c.rect.midX, c.rect.midY)?.stepIndex)
                for (j in i + 1 until g.steps.size) {
                    assertFalse("${kind.name} step $i vs $j", overlaps(c.rect, g.steps[j].rect))
                }
            }
            // Slop near inter-step gap hits adjacent step
            val gapX = g.steps[0].rect.maxX + g.gap * 0.4f
            assertNotNull("${kind.name} stepNear in gap", g.stepNear(gapX, g.steps[0].rect.midY))
            assertNull("${kind.name} header is not a step", g.stepAt(g.headerRect.midX, g.headerRect.midY))

            val c0 = g.steps[0]
            assertEquals(20, g.velocityFor(c0, c0.rect.minY))
            assertEquals(127, g.velocityFor(c0, c0.rect.maxY))
        }
    }
}
