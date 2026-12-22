// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.DisplayScalePrefs
import com.quixotic7.remotefm1.ui.faceplate.DualKeybedGeometry
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.RibbonControllerState
import com.quixotic7.remotefm1.ui.faceplate.RibbonMode
import com.quixotic7.remotefm1.ui.faceplate.RibbonStripSpec
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class RibbonStripTest {

    private fun overlaps(a: PRect, b: PRect, eps: Float = 0.01f): Boolean {
        val ox = min(a.maxX, b.maxX) - maxOf(a.minX, b.minX)
        val oy = min(a.maxY, b.maxY) - maxOf(a.minY, b.minY)
        return ox > eps && oy > eps
    }

    @Test
    fun workstationRibbonStripPlacementAndZeroOverlapAcrossAllKindsAndScales() {
        for (kind in FaceplateLayout.Kind.entries) {
            val isTablet = kind == FaceplateLayout.Kind.PAD_LANDSCAPE || kind == FaceplateLayout.Kind.PAD_PORTRAIT
            for (scale in DisplayScalePrefs.PRESETS) {
                val w = FaceplateLayout.workstation(kind, displayScale = scale)

                assertTrue("${kind.name} scale=$scale valid non-overlapping layout", w.hasValidNonOverlappingLayout())

                // Height ergonomics: 46..50dp on tablet, 28..32dp on phone
                val expectedHRange = if (isTablet) 46f..50f else 28f..32f
                assertTrue(
                    "${kind.name} ribbon height ${w.ribbonStrip.h} in $expectedHRange",
                    w.ribbonStrip.h in expectedHRange,
                )

                // Horizontally aligned with keybed and directly above keybed & below paramKnobs
                assertEquals("${kind.name} ribbon aligned X with keybed", w.keybed.minX, w.ribbonStrip.minX, 0.01f)
                assertEquals("${kind.name} ribbon aligned width with keybed", w.keybed.w, w.ribbonStrip.w, 0.01f)
                assertTrue("${kind.name} ribbon above keybed", w.ribbonStrip.maxY <= w.keybed.minY + 0.01f)
                w.paramKnobs.forEachIndexed { idx, pk ->
                    assertTrue(
                        "${kind.name} ribbon (${w.ribbonStrip.minY}) below paramKnob[$idx] (${pk.maxY})",
                        w.ribbonStrip.minY >= pk.maxY - 0.01f,
                    )
                    assertFalse("${kind.name} ribbon vs paramKnob[$idx]", overlaps(w.ribbonStrip, pk))
                }

                // Explicit zero-overlap checks with sibling controls
                assertFalse("${kind.name} ribbon vs wheels", overlaps(w.ribbonStrip, w.wheels))
                assertFalse("${kind.name} ribbon vs octWell", overlaps(w.ribbonStrip, w.octRect))
                assertFalse("${kind.name} ribbon vs keybed", overlaps(w.ribbonStrip, w.keybed))
                assertFalse("${kind.name} ribbon vs displayBay", overlaps(w.ribbonStrip, w.displayBay))
                assertFalse("${kind.name} ribbon vs deckToggle", overlaps(w.ribbonStrip, w.deckToggle))
                assertFalse("${kind.name} ribbon vs surfaceSwitcher", overlaps(w.ribbonStrip, w.surfaceSwitcher))
                w.perfButtons.forEachIndexed { idx, pr ->
                    assertFalse("${kind.name} ribbon vs perf[$idx]", overlaps(w.ribbonStrip, pr))
                }
                w.consoleButtons.forEachIndexed { idx, slot ->
                    assertFalse("${kind.name} ribbon vs console[$idx]", overlaps(w.ribbonStrip, slot.rect))
                }

                // Bottom surface height budget & bottomGroupBottom helper invariants
                val keybedRatio = w.keybed.h / kind.ref.h
                val combinedRatio = (w.keybed.h + w.ribbonStrip.h) / kind.ref.h
                assertTrue("${kind.name} keybed ratio $keybedRatio <= 0.40", keybedRatio <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO)
                assertTrue("${kind.name} combined ratio $combinedRatio <= 0.40", combinedRatio <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO)
                assertTrue("${kind.name} bottomGroupBottom within ref", w.bottomGroupBottom <= kind.ref.h + 0.01f)
                assertTrue("${kind.name} bottomGroupBottom >= keybed.maxY", w.bottomGroupBottom >= w.keybed.maxY - 0.01f)
                assertTrue("${kind.name} bottomGroupTop <= ribbon.minY", w.bottomGroupTop <= w.ribbonStrip.minY + 0.01f)
                assertTrue("${kind.name} bottomGroupHeight positive", w.bottomGroupHeight > w.keybed.h)

                // Both keybed modes still construct valid non-overlapping key geometry inside trimmed keybed
                for (mode in HostKeybedMode.entries) {
                    val geo = DualKeybedGeometry(PSize(w.keybed.w, w.keybed.h), mode)
                    assertTrue("${kind.name} $mode header fits", geo.headerRect.maxY <= w.keybed.h + 0.01f)
                    assertTrue("${kind.name} $mode keys non-empty", geo.keys.isNotEmpty())
                }
            }
        }
    }

    @Test
    fun modeCyclingAndParsing() {
        val state = RibbonControllerState()
        assertEquals(RibbonMode.PITCH, state.mode)
        assertEquals(RibbonMode.MOD, state.cycleMode())
        assertEquals(RibbonMode.XYZ, state.cycleMode())
        assertEquals(RibbonMode.SPICE, state.cycleMode())
        assertEquals(RibbonMode.PITCH, state.cycleMode())

        assertEquals(RibbonMode.MOD, RibbonMode.of("MOD"))
        assertEquals(RibbonMode.XYZ, RibbonMode.of(" xyz "))
        assertEquals(RibbonMode.SPICE, RibbonMode.of("spice"))
        assertEquals(RibbonMode.PITCH, RibbonMode.of("unknown"))
        assertEquals(RibbonMode.PITCH, RibbonMode.of(null))
    }

    @Test
    fun pitchRibbonSignedRangeCenterDetentAndSpringSnapBack() {
        // Pure math: -8192..+8191 with center deadzone snapping to 0
        assertEquals(-8192, RibbonStripSpec.normalizedToSignedPitch(0f))
        assertEquals(-8192, RibbonStripSpec.normalizedToSignedPitch(-0.4f))
        assertEquals(0, RibbonStripSpec.normalizedToSignedPitch(0.5f))
        assertEquals(0, RibbonStripSpec.normalizedToSignedPitch(0.485f))
        assertEquals(0, RibbonStripSpec.normalizedToSignedPitch(0.515f))
        assertEquals(8191, RibbonStripSpec.normalizedToSignedPitch(1f))
        assertEquals(8191, RibbonStripSpec.normalizedToSignedPitch(1.8f))

        // 14-bit MIDI encoding: -8192 -> 0x0000, 0 -> 0x2000, +8191 -> 0x3FFF
        assertEquals(0, RibbonStripSpec.signedPitchToPitch14(-8192))
        assertEquals(0x2000, RibbonStripSpec.signedPitchToPitch14(0))
        assertEquals(0x3FFF, RibbonStripSpec.signedPitchToPitch14(8191))
        assertEquals(0, RibbonStripSpec.pitch14ToSignedPitch(0x2000))
        assertEquals(-8192, RibbonStripSpec.pitch14ToSignedPitch(0))
        assertEquals(8191, RibbonStripSpec.pitch14ToSignedPitch(0x3FFF))
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0x00, 0x40), RibbonStripSpec.pitchBendBytes(0))
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0x00, 0x00), RibbonStripSpec.pitchBendBytes(-8192))
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0x7F, 0x7F), RibbonStripSpec.pitchBendBytes(8191))

        // Controller drag + spring release snaps back to 0 / 0x2000
        val sent = mutableListOf<ByteArray>()
        val state = RibbonControllerState(RibbonMode.PITCH)
        state.applyDrag(xNorm = 0.9f, yNorm = 0.5f) { sent.add(it) }
        assertTrue("Expected positive pitch bend > 5000 (was ${state.pitchSigned})", state.pitchSigned > 5000)
        assertTrue(state.isDragging)
        assertEquals(1, sent.size)

        state.releaseDrag { sent.add(it) }
        assertFalse(state.isDragging)
        assertEquals(0, state.pitchSigned)
        assertEquals("CTR 0", state.readoutText())
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0x00, 0x40), sent.last())

        // Releasing again at center is a no-op (no duplicate center spam)
        val countBefore = sent.size
        state.releaseDrag { sent.add(it) }
        assertEquals(countBefore, sent.size)
    }

    @Test
    fun modRibbonStickyCc1Clamping0To127() {
        assertEquals(0, RibbonStripSpec.normalizedToCc7(-0.25f))
        assertEquals(0, RibbonStripSpec.normalizedToCc7(0f))
        assertEquals(64, RibbonStripSpec.normalizedToCc7(0.5f))
        assertEquals(127, RibbonStripSpec.normalizedToCc7(1f))
        assertEquals(127, RibbonStripSpec.normalizedToCc7(2.0f))

        val sent = mutableListOf<ByteArray>()
        val state = RibbonControllerState(RibbonMode.MOD)
        state.applyDrag(xNorm = 0.75f, yNorm = 0.5f) { sent.add(it) }
        assertEquals(95, state.modCc1)
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 0x01, 95), sent.last())
        assertEquals("CC1 95", state.readoutText())

        // Sticky on release (does NOT snap back to 0)
        state.releaseDrag { sent.add(it) }
        assertEquals(95, state.modCc1)
        assertEquals(1, sent.size)

        // Clamped extremes
        state.applyDrag(xNorm = 1.5f, yNorm = 0.5f) { sent.add(it) }
        assertEquals(127, state.modCc1)
        state.applyDrag(xNorm = -0.3f, yNorm = 0.5f) { sent.add(it) }
        assertEquals(0, state.modCc1)
    }

    @Test
    fun xyzRibbonDualAxisCc74AndCc71PlusOptionalAftertouch() {
        val encoded = RibbonStripSpec.encodeXyz(xNorm = 1.2f, zNorm = 0.25f)
        assertEquals(127, encoded.xCc74)
        assertEquals(32, encoded.zCc71)
        assertEquals(32, encoded.aftertouch)

        val msgsNoAt = RibbonStripSpec.xyzMidiMessages(0.5f, 1.0f, channel = 2, includeAftertouch = false)
        assertEquals(2, msgsNoAt.size)
        assertArrayEquals(byteArrayOf(0xB2.toByte(), 74, 64), msgsNoAt[0])
        assertArrayEquals(byteArrayOf(0xB2.toByte(), 71, 127), msgsNoAt[1])

        val msgsWithAt = RibbonStripSpec.xyzMidiMessages(0.0f, 0.5f, channel = 1, includeAftertouch = true)
        assertEquals(3, msgsWithAt.size)
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 74, 0), msgsWithAt[0])
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 71, 64), msgsWithAt[1])
        assertArrayEquals(byteArrayOf(0xD1.toByte(), 64), msgsWithAt[2])

        // Controller state tracks X and Z independently and resets aftertouch on release when enabled
        val sent = mutableListOf<ByteArray>()
        val state = RibbonControllerState(RibbonMode.XYZ)
        assertTrue(state.toggleXyzAftertouch())
        state.applyDrag(xNorm = 1.0f, yNorm = 0.8f) { sent.add(it) }
        assertEquals(127, state.xyzXCc74)
        assertEquals(102, state.xyzZCc71)
        assertEquals("X127 Z102", state.readoutText())
        assertTrue(sent.any { it.contentEquals(byteArrayOf(0xB0.toByte(), 74, 127)) })
        assertTrue(sent.any { it.contentEquals(byteArrayOf(0xB0.toByte(), 71, 102)) })
        assertTrue(sent.any { it.contentEquals(byteArrayOf(0xD0.toByte(), 102)) })

        state.releaseDrag { sent.add(it) }
        assertArrayEquals(byteArrayOf(0xD0.toByte(), 0), sent.last())
        assertEquals(127, state.xyzXCc74)
        assertEquals(102, state.xyzZCc71)
    }

    @Test
    fun spiceCc16AndDiceMutateUndoTriggers() {
        val sentMidi = mutableListOf<ByteArray>()
        val sentSysEx = mutableListOf<ByteArray>()
        val state = RibbonControllerState(RibbonMode.SPICE)

        state.applyDrag(xNorm = 0.6f, yNorm = 0.5f) { sentMidi.add(it) }
        assertEquals(76, state.spiceCc16)
        assertEquals("SP 76", state.readoutText())
        // v5.35: SPICE routes via ED_CRV op 59 SysEx in host — zero CC 16 (EN_K1) hijack on MIDI stream.
        assertTrue(sentMidi.isEmpty())

        // Sticky on release
        state.releaseDrag { sentMidi.add(it) }
        assertEquals(76, state.spiceCc16)

        // DICE tap -> ED_CRV op 59 Pattern Dice (never hijacks Synth Mutate)
        val mutateFrame = state.triggerDiceTap {
            sentSysEx.add(it)
            true
        }
        assertArrayEquals(WorkstationSysEx.patternSpiceDice(0), mutateFrame)
        assertArrayEquals(WorkstationSysEx.patternSpiceDice(0), sentSysEx.last())
        assertEquals(1, state.diceTriggerCount)

        // DICE long-press -> ED_CRV op 59 Pattern Dice Revert
        val undoFrame = state.triggerDiceUndo {
            sentSysEx.add(it)
            true
        }
        assertArrayEquals(WorkstationSysEx.patternSpiceRevert(0), undoFrame)
        assertArrayEquals(WorkstationSysEx.patternSpiceRevert(0), sentSysEx.last())
        assertEquals(1, state.diceUndoCount)
    }

    @Test
    fun coordinateMappingAndFormattingHelpers() {
        assertEquals(0f, RibbonStripSpec.xToNormalized(4f, 200f, padPx = 8f), 0.001f)
        assertEquals(0.5f, RibbonStripSpec.xToNormalized(100f, 200f, padPx = 8f), 0.001f)
        assertEquals(1f, RibbonStripSpec.xToNormalized(196f, 200f, padPx = 8f), 0.001f)

        assertEquals(1f, RibbonStripSpec.yToNormalized(0f, 28f, padPx = 2f), 0.001f)
        assertEquals(0.5f, RibbonStripSpec.yToNormalized(14f, 28f, padPx = 2f), 0.001f)
        assertEquals(0f, RibbonStripSpec.yToNormalized(28f, 28f, padPx = 2f), 0.001f)

        assertEquals("CTR 0", RibbonStripSpec.formatPitchReadout(0))
        assertEquals("+4096", RibbonStripSpec.formatPitchReadout(4096))
        assertEquals("-8192", RibbonStripSpec.formatPitchReadout(-8192))
    }
}
