// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.DrumChannelTarget
import com.quixotic7.remotefm1.ui.faceplate.DrumRepeatRate
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.PadLedStyle
import com.quixotic7.remotefm1.ui.faceplate.Pads4x4Geometry
import com.quixotic7.remotefm1.ui.faceplate.Pads4x4Spec
import com.quixotic7.remotefm1.ui.faceplate.Pads4x4SubMode
import com.quixotic7.remotefm1.ui.faceplate.StepStrip16Geometry
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.theme.MemPrefs
import com.quixotic7.remotefm1.ui.theme.Rgb
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Pads4x4RgbModesTest {

    @Test
    fun allSixSubModesCycleAndParseCleanly() {
        assertEquals(9, Pads4x4SubMode.entries.size)
        assertEquals(Pads4x4SubMode.SAMPLES, Pads4x4SubMode.of("sample"))
        assertEquals(Pads4x4SubMode.FX_PADS, Pads4x4SubMode.of("FX"))

        var m = Pads4x4SubMode.SCALE_CHORDS
        val visited = ArrayList<Pads4x4SubMode>()
        repeat(Pads4x4SubMode.entries.size) {
            visited.add(m)
            m = m.next()
        }
        assertEquals(Pads4x4SubMode.entries, visited)
        assertEquals(Pads4x4SubMode.SCALE_CHORDS, m)
    }

    @Test
    fun samplesSubModeCoversPresetSlotsAndMultiBankSfzNotes() {
        val bank0 = Pads4x4Spec.describePads(
            subMode = Pads4x4SubMode.SAMPLES,
            activePart = 2,
            sampleBank = 0,
        )
        assertEquals(16, bank0.size)
        // Top 8 pads: Sample preset slots 1..8
        for (i in 0 until 8) {
            assertEquals("SMPL ${i + 1}", bank0[i].label)
            assertEquals(Pads4x4Spec.PadAction.SampleSlot(slot = i, save = false, channel = 2), bank0[i].action)
        }
        // Bottom 8 pads: .sfz bank notes on active track channel 2
        val bottomLeft = bank0[12] // row 3, col 0 -> bankSlot 0
        assertEquals("SFZ 1", bottomLeft.label)
        assertEquals(Pads4x4Spec.PadAction.Notes(listOf(36), channel = 2), bottomLeft.action)

        val bank2 = Pads4x4Spec.describePads(
            subMode = Pads4x4SubMode.SAMPLES,
            activePart = 1,
            sampleBank = 2,
        )
        assertEquals(Pads4x4Spec.PadAction.Notes(listOf(52), channel = 1), bank2[12].action)
    }

    @Test
    fun fxPadsSubModeEmitsOp117SysExAcrossSixteenPunchInFxSlots() {
        val fxPads = Pads4x4Spec.describePads(subMode = Pads4x4SubMode.FX_PADS)
        assertEquals(16, fxPads.size)
        assertEquals("RPT 1/8", fxPads[0].label)
        assertEquals("DIVE", fxPads[15].label)
        for (i in 0 until 16) {
            assertEquals(Pads4x4Spec.PadAction.FxPad(pad = i, fxId = i), fxPads[i].action)
        }
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_FX_PAD, 0, 4, 4, 0xF7.toByte()),
            Pads4x4Spec.fxPadSysEx(action = 0, pad = 4, fxId = 4),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_FX_PAD, 1, 4, 4, 0xF7.toByte()),
            Pads4x4Spec.fxPadSysEx(action = 1, pad = 4, fxId = 4),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_FX_PAD, 2, 7, 7, 0xF7.toByte()),
            Pads4x4Spec.fxPadSysEx(action = 2, pad = 7, fxId = 7),
        )
    }

    @Test
    fun drumChokeGroupAndRepeatRatesWorkCleanly() {
        // Closed HH (42) and Pedal HH (44) choke Open HH (46)
        assertEquals(listOf(44, 46), Pads4x4Spec.chokeNotesForDrum(42))
        assertEquals(listOf(42, 46), Pads4x4Spec.chokeNotesForDrum(44))
        assertEquals(listOf(42, 44), Pads4x4Spec.chokeNotesForDrum(46))
        assertTrue(Pads4x4Spec.chokeNotesForDrum(36).isEmpty())
        assertTrue(Pads4x4Spec.chokeNotesForDrum(38).isEmpty())

        assertEquals(DrumRepeatRate.R_8, DrumRepeatRate.OFF.next())
        assertEquals(DrumRepeatRate.R_8T, DrumRepeatRate.R_8.next())
        assertEquals(DrumRepeatRate.R_16, DrumRepeatRate.R_8T.next())
        assertEquals(DrumRepeatRate.R_16T, DrumRepeatRate.R_16.next())
        assertEquals(DrumRepeatRate.R_32, DrumRepeatRate.R_16T.next())
        assertEquals(DrumRepeatRate.R_32T, DrumRepeatRate.R_32.next())
        assertEquals(DrumRepeatRate.R_64, DrumRepeatRate.R_32T.next())
        assertEquals(DrumRepeatRate.OFF, DrumRepeatRate.R_64.next())

        assertEquals(0L, DrumRepeatRate.OFF.pulsePeriodMs(120))
        assertEquals(250L, DrumRepeatRate.R_8.pulsePeriodMs(120))
        assertEquals(125L, DrumRepeatRate.R_16.pulsePeriodMs(120))
        assertEquals(62L, DrumRepeatRate.R_32.pulsePeriodMs(120))

        // Channel target routing preserves active track vs GM Ch 10
        assertEquals(3, DrumChannelTarget.ACTIVE_TRACK.midiChannel(3))
        assertEquals(9, DrumChannelTarget.GM_CH10.midiChannel(3))
    }

    @Test
    fun padLedStylesComputeFamilyRainbowAndBeatPulseColors() {
        val base = Rgb(0.8, 0.5, 0.25)

        // FAMILY keeps exact descriptor accent
        assertEquals(base, Pads4x4Spec.padAccentForStyle(0, base, PadLedStyle.FAMILY, 0.35f))

        // RAINBOW varies across pad indices and animation phases
        val r0 = Pads4x4Spec.padAccentForStyle(0, base, PadLedStyle.RAINBOW, 0f)
        val r5 = Pads4x4Spec.padAccentForStyle(5, base, PadLedStyle.RAINBOW, 0f)
        val r0Later = Pads4x4Spec.padAccentForStyle(0, base, PadLedStyle.RAINBOW, 0.4f)
        assertNotEquals(r0, r5)
        assertNotEquals(r0, r0Later)

        // BEAT_PULSE peaks at phase 0 and dims at phase 0.5
        val peak = Pads4x4Spec.padAccentForStyle(0, base, PadLedStyle.BEAT_PULSE, 0f)
        val trough = Pads4x4Spec.padAccentForStyle(0, base, PadLedStyle.BEAT_PULSE, 0.5f)
        assertEquals(base, peak)
        assertTrue(trough.r < peak.r && trough.g < peak.g && trough.b < peak.b)
    }

    @Test
    fun alwaysShowRibbonSettingPersistsAndControlsPadAndSkiffHeightAcrossAllKinds() {
        val prefs = MemPrefs()
        KeybedSettingsStore.resetForTest(isTablet = true)
        assertFalse(KeybedSettingsStore.alwaysShowRibbon)

        KeybedSettingsStore.setAlwaysShowRibbon(prefs, true)
        assertTrue(KeybedSettingsStore.alwaysShowRibbon)
        assertTrue(prefs.getBoolean(KeybedSettingsStore.ALWAYS_SHOW_RIBBON_PREF_KEY, false))

        KeybedSettingsStore.resetForTest(isTablet = true)
        assertFalse(KeybedSettingsStore.alwaysShowRibbon)

        KeybedSettingsStore.ensureLoaded(prefs, isTablet = true)
        assertTrue(KeybedSettingsStore.alwaysShowRibbon)

        KeybedSettingsStore.setAlwaysShowRibbon(prefs, false)
        assertFalse(KeybedSettingsStore.alwaysShowRibbon)
        assertFalse(prefs.getBoolean(KeybedSettingsStore.ALWAYS_SHOW_RIBBON_PREF_KEY, true))

        for (kind in FaceplateLayout.Kind.entries) {
            val w = FaceplateLayout.workstation(kind)

            // Default (alwaysShowRibbon = false): Pads and Skiff expand vertically into ribbonStrip
            val effPads = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.PERF_PADS_4X4, alwaysShowRibbon = false)
            val basePads = Pads4x4Geometry(PSize(w.keybed.w, w.keybed.h))
            val expPads = Pads4x4Geometry(PSize(effPads.w, effPads.h))

            assertTrue("${kind.name} wheels remain left of expanded pads", w.wheels.maxX <= effPads.minX + 0.01f)
            val padHeightDelta = expPads.pads[0].rect.h - basePads.pads[0].rect.h
            val minPadDelta = if (kind == FaceplateLayout.Kind.PAD_LANDSCAPE || kind == FaceplateLayout.Kind.PAD_PORTRAIT) 10f else 5f
            assertTrue(
                "${kind.name} pad height increase $padHeightDelta >= $minPadDelta",
                padHeightDelta >= minPadDelta,
            )
            for (i in expPads.pads.indices) {
                val p = expPads.pads[i]
                assertTrue("${kind.name} pad $i inside grid", expPads.gridRect.contains(p.rect.midX, p.rect.midY))
                assertEquals("${kind.name} pad $i hit-test", i, expPads.padAt(p.rect.midX, p.rect.midY)?.index)
            }

            // alwaysShowRibbon = true restores original keybed & pad heights
            val forcedPadsRect = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.PERF_PADS_4X4, alwaysShowRibbon = true)
            assertEquals(w.keybed, forcedPadsRect)
            val forcedPads = Pads4x4Geometry(PSize(forcedPadsRect.w, forcedPadsRect.h))
            assertEquals(basePads.pads[0].rect.h, forcedPads.pads[0].rect.h, 0.01f)

            // 16-Step Skiff also expands vertically when ribbon is hidden and restores when alwaysShowRibbon = true
            val effSkiff = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.STEP_STRIP_16, alwaysShowRibbon = false)
            val baseSkiff = StepStrip16Geometry(PSize(w.keybed.w, w.keybed.h))
            val expSkiff = StepStrip16Geometry(PSize(effSkiff.w, effSkiff.h))
            assertTrue(
                "${kind.name} skiff step height ${expSkiff.steps[0].rect.h} > ${baseSkiff.steps[0].rect.h}",
                expSkiff.steps[0].rect.h > baseSkiff.steps[0].rect.h + 10f,
            )
            val forcedSkiffRect = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.STEP_STRIP_16, alwaysShowRibbon = true)
            assertEquals(w.keybed, forcedSkiffRect)
        }

        KeybedSettingsStore.resetForTest(isTablet = true)
    }
}
