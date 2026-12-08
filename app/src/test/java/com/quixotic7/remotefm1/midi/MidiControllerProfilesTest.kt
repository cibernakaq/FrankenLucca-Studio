// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.MidiDesc
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MidiControllerProfilesTest {

    private fun ccMsg(cc: Int, value: Int, ch: Int = 1): ByteArray =
        byteArrayOf((0xB0 or (ch - 1)).toByte(), cc.toByte(), value.toByte())

    private fun noteOnMsg(note: Int, vel: Int = 100, ch: Int = 1): ByteArray =
        byteArrayOf((0x90 or (ch - 1)).toByte(), note.toByte(), vel.toByte())

    private fun noteOffMsg(note: Int, ch: Int = 1): ByteArray =
        byteArrayOf((0x80 or (ch - 1)).toByte(), note.toByte(), 0)

    private fun pitchBendMsg(lsb: Int, msb: Int, ch: Int = 1): ByteArray =
        byteArrayOf((0xE0 or (ch - 1)).toByte(), lsb.toByte(), msb.toByte())

    @Test
    fun detectsAllSevenNamedControllersAndMiniLab37PlusGenericFallback() {
        assertEquals(7, MidiControllerRegistry.namedProfiles().size)
        assertEquals(8, MidiControllerRegistry.allProfiles().size)

        val cases = listOf(
            "Novation Launchkey 49 MK4" to MidiControllerProfile.NOVATION_LK_MK4,
            "Launchkey Mini MK4 25" to MidiControllerProfile.NOVATION_LK_MK4,
            "LKMK4 MIDI" to MidiControllerProfile.NOVATION_LK_MK4,
            "Novation Launchpad X" to MidiControllerProfile.NOVATION_LP_X,
            "Launchpad Mini MK3" to MidiControllerProfile.NOVATION_LP_X,
            "MiniLab 37" to MidiControllerProfile.ARTURIA_MINILAB37,
            "Arturia MiniLab 3" to MidiControllerProfile.ARTURIA_MINILAB37,
            "Arturia KeyLab Essential 49 MK3" to MidiControllerProfile.ARTURIA_KEYLAB_ESSENTIAL,
            "Arturia KeyStep 37" to MidiControllerProfile.ARTURIA_KEYLAB_ESSENTIAL,
            "Akai MPK Mini MK3" to MidiControllerProfile.AKAI_MPK,
            "MPK249" to MidiControllerProfile.AKAI_MPK,
            "M-Audio Oxygen Pro 49" to MidiControllerProfile.MAUDIO_OXYGEN_PRO,
            "Oxygen Pro Mini" to MidiControllerProfile.MAUDIO_OXYGEN_PRO,
            "Nektar Impact LX49+" to MidiControllerProfile.NEKTAR_IMPACT,
            "Impact LX61+" to MidiControllerProfile.NEKTAR_IMPACT,
            "Unknown USB Keyboard" to MidiControllerProfile.GENERIC_CC,
            "" to MidiControllerProfile.GENERIC_CC,
            null to MidiControllerProfile.GENERIC_CC,
        )
        for ((name, expected) in cases) {
            assertEquals("Detection mismatch for '$name'", expected, MidiControllerRegistry.detect(name))
        }

        // MidiDesc inspection across product / usbName / btName
        val viaUsb = MidiDesc(id = 10, type = MidiDesc.TYPE_USB, name = "MIDI Port", usbName = "MiniLab 37")
        val viaBt = MidiDesc(id = 11, type = MidiDesc.TYPE_BLUETOOTH, btName = "Launchkey MK4 BLE")
        assertEquals(MidiControllerProfile.ARTURIA_MINILAB37, MidiControllerRegistry.detect(viaUsb))
        assertEquals(MidiControllerProfile.NOVATION_LK_MK4, MidiControllerRegistry.detect(viaBt))
    }

    @Test
    fun launchkeyMk4EncodersPickupRelativeFadersPadsAndTransport() {
        // Encoders CC 21..28 -> K1..K8 (absolute)
        for (i in 0 until 8) {
            val actions = translateMidiEvent(
                profile = MidiControllerProfile.NOVATION_LK_MK4,
                msg = ccMsg(21 + i, 95),
            )
            assertEquals(listOf(Action.KnobTurn(knobIndex = i, value = 95, delta = 0, isRelative = false, channel = 1)), actions)
        }

        // Relative detent support (REL64 & REL2C)
        val relUp = translateMidiEvent(
            profile = MidiControllerProfile.NOVATION_LK_MK4,
            msg = ccMsg(22, 66),
            encoderMode = EncoderMode.REL64,
        )
        assertEquals(listOf(Action.KnobTurn(knobIndex = 1, value = null, delta = 2, isRelative = true, channel = 1)), relUp)

        val relDown2c = translateMidiEvent(
            profile = MidiControllerProfile.NOVATION_LK_MK4,
            msg = ccMsg(23, 126),
            encoderMode = EncoderMode.REL2C,
        )
        assertEquals(listOf(Action.KnobTurn(knobIndex = 2, value = null, delta = -2, isRelative = true, channel = 1)), relDown2c)

        // Soft-pickup tracker: blocks jump until hardware crosses target value
        val pickupState = ControllerTranslationState(pickupEnabled = true, pickupTolerance = 3)
        pickupState.syncTargetKnob(0, 80)
        val pending1 = translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(21, 20), state = pickupState)
        assertEquals(listOf(Action.PickupPending(knobIndex = 0, hardwareValue = 20, targetValue = 80, channel = 1)), pending1)
        val caught = translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(21, 82), state = pickupState)
        assertEquals(1, caught.size)
        assertTrue(caught[0] is Action.KnobTurn)
        assertEquals(82, (caught[0] as Action.KnobTurn).value)

        // Faders CC 5 -> MasterVolume; CC 6..9 -> T1..T4 Vol; CC 10..13 -> Global Sends; CC 57..60 -> Macros 1..4
        assertEquals(
            listOf(Action.MasterVolume(value = 110, channel = 1)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(5, 110)),
        )
        for (t in 0..3) {
            val vol = translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(6 + t, 110))
            val expected = Action.TrackVolume(trackIndex = t, value = 110, channel = 1)
            assertEquals(listOf(expected), vol)
            assertArrayEquals(ccMsg(80 + t, 110, ch = 1), expected.toMidiBytes())
        }
        val expectedSends = listOf(
            GlobalSendKind.REVERB,
            GlobalSendKind.DELAY,
            GlobalSendKind.SCENE_MIX,
            GlobalSendKind.TEMPO_BPM,
        )
        expectedSends.forEachIndexed { idx, kind ->
            val send = translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(10 + idx, 90))
            assertEquals(listOf(Action.GlobalSend(kind = kind, value = 90, channel = 1)), send)
        }
        for (m in 0..3) {
            val mac = translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(57 + m, 77))
            assertEquals(listOf(Action.Macro(macroIndex = m, value = 77, cc = 56 + m, channel = 1)), mac)
        }

        // Pads Ch 10 (36..51) -> DrumPad 0..15
        val padHit = translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, noteOnMsg(51, 120, ch = 10))
        assertEquals(listOf(Action.DrumPad(padIndex = 15, note = 51, velocity = 120, down = true, channel = 10)), padHit)

        // Transport CC 115..117 & Loop CC 118
        assertEquals(
            listOf(Action.Transport(TransportCommand.PLAY, down = true, value = 127)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(115, 127)),
        )
        assertEquals(
            listOf(Action.Transport(TransportCommand.STOP, down = true, value = 127)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(116, 127)),
        )
        assertEquals(
            listOf(Action.Transport(TransportCommand.REC, down = true, value = 127)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(117, 127)),
        )
        assertEquals(
            listOf(Action.NavButton(NavCommand.LOOP, down = true, value = 127)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, ccMsg(118, 127)),
        )
        assertEquals(PanelLabel.PLAY, Action.Transport(TransportCommand.PLAY, true).toPanelLabel())
    }

    @Test
    fun miniLab37EncodersFadersPadsAndStripsMatchExactMap() {
        val expectedEncCcs = intArrayOf(74, 71, 76, 77, 93, 18, 19, 16)
        expectedEncCcs.forEachIndexed { idx, cc ->
            val out = translateMidiEvent("MiniLab 37", ccMsg(cc, 40 + idx))
            assertEquals(listOf(Action.KnobTurn(knobIndex = idx, value = 40 + idx, delta = 0, isRelative = false, channel = 1)), out)
        }

        val expectedFaderCcs = intArrayOf(82, 83, 85, 17)
        expectedFaderCcs.forEachIndexed { trk, cc ->
            val out = translateMidiEvent("Arturia MiniLab 3", ccMsg(cc, 90 + trk))
            assertEquals(listOf(Action.TrackVolume(trackIndex = trk, value = 90 + trk, channel = 1)), out)
        }

        // Pads Ch 10 (36..51) -> Finger Drumming (press & release)
        val pad = translateMidiEvent("MiniLab 37", noteOnMsg(36, 105, ch = 10))
        assertEquals(listOf(Action.DrumPad(padIndex = 0, note = 36, velocity = 105, down = true, channel = 10)), pad)
        val padUp = translateMidiEvent("MiniLab 37", noteOffMsg(36, ch = 10))
        assertEquals(listOf(Action.DrumPad(padIndex = 0, note = 36, velocity = 0, down = false, channel = 10)), padUp)

        // Pitch & Mod strips
        val bend = translateMidiEvent("MiniLab 37", pitchBendMsg(0x00, 0x40))
        assertEquals(listOf(Action.PitchBend(lsb = 0x00, msb = 0x40, value14 = 8192, channel = 1)), bend)

        val mod = translateMidiEvent("MiniLab 37", ccMsg(1, 88))
        assertEquals(listOf(Action.ModWheel(value = 88, channel = 1)), mod)
    }

    @Test
    fun launchpadXKeyLabKeyStepAkaiOxygenAndNektarTranslationsWork() {
        // Launchpad X: Programmer grid 11..88 + Macro row CC 21..28 + CC 19 Play
        val lpGrid = translateMidiEvent("Launchpad X", noteOnMsg(23, 110, ch = 1))
        assertEquals(listOf(Action.GridPad(row = 1, col = 2, stepIndex = 10, note = 23, velocity = 110, down = true, channel = 1)), lpGrid)
        assertEquals(
            listOf(Action.Macro(macroIndex = 4, value = 100, cc = 60, channel = 1)),
            translateMidiEvent("Launchpad Mini MK3", ccMsg(25, 100)),
        )
        assertEquals(
            listOf(Action.Transport(TransportCommand.PLAY, down = true, value = 127)),
            translateMidiEvent("Launchpad X", ccMsg(19, 127)),
        )

        // Arturia KeyLab Essential MK3 & KeyStep 37
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 7, value = 64, delta = 0, isRelative = false, channel = 1)),
            translateMidiEvent("Arturia KeyLab Essential 61 MK3", ccMsg(21, 64)),
        )
        assertEquals(
            listOf(Action.Macro(macroIndex = 7, value = 127, cc = 63, channel = 1)),
            translateMidiEvent("Arturia KeyLab Essential 49 MK3", ccMsg(30, 127)),
        )
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 3, value = 55, delta = 0, isRelative = false, channel = 1)),
            translateMidiEvent("KeyStep 37", ccMsg(77, 55)),
        )

        // Akai MPK
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 0, value = 101, delta = 0, isRelative = false, channel = 1)),
            translateMidiEvent("Akai MPK Mini MK3", ccMsg(70, 101)),
        )
        assertEquals(
            listOf(Action.DrumPad(padIndex = 4, note = 40, velocity = 99, down = true, channel = 10)),
            translateMidiEvent("MPK249", noteOnMsg(40, 99, ch = 10)),
        )

        // M-Audio Oxygen Pro
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 7, value = 88, delta = 0, isRelative = false, channel = 1)),
            translateMidiEvent("M-Audio Oxygen Pro 49", ccMsg(78, 88)),
        )
        assertEquals(
            listOf(Action.TrackVolume(trackIndex = 2, value = 72, channel = 1)),
            translateMidiEvent("Oxygen Pro Mini", ccMsg(14, 72)),
        )

        // Nektar Impact
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 1, value = 33, delta = 0, isRelative = false, channel = 1)),
            translateMidiEvent("Nektar Impact LX61+", ccMsg(72, 33)),
        )
        assertEquals(
            listOf(Action.TrackVolume(trackIndex = 3, value = 120, channel = 1)),
            translateMidiEvent("Impact LX49+", ccMsg(44, 120)),
        )
    }

    @Test
    fun followActiveTrackCh1RemapsCh1NotesAndExpressionsToT1ThroughT4() {
        for (trk in 0..3) {
            val expectedCh = trk + 1
            val note = translateMidiEvent(
                profile = MidiControllerProfile.ARTURIA_MINILAB37,
                msg = noteOnMsg(60, 100, ch = 1),
                activeTrack = trk,
                followActiveTrackCh1 = true,
            ).single() as Action.Note
            assertEquals(expectedCh, note.channel)
            assertArrayEquals(noteOnMsg(60, 100, ch = expectedCh), note.toMidiBytes())

            val macro = translateMidiEvent(
                profile = MidiControllerProfile.GENERIC_CC,
                msg = ccMsg(56, 90, ch = 1),
                activeTrack = trk,
                followActiveTrackCh1 = true,
            ).single() as Action.Macro
            assertEquals(expectedCh, macro.channel)
            assertArrayEquals(ccMsg(56, 90, ch = expectedCh), macro.toMidiBytes())

            // Channel 10 Drum Pads are never remapped away from Ch 10
            val pad = translateMidiEvent(
                profile = MidiControllerProfile.ARTURIA_MINILAB37,
                msg = noteOnMsg(38, 115, ch = 10),
                activeTrack = trk,
                followActiveTrackCh1 = true,
            ).single() as Action.DrumPad
            assertEquals(10, pad.channel)
        }

        // Disabled followActiveTrackCh1 keeps Channel 1 intact
        val ch1Fixed = translateMidiEvent(
            profile = MidiControllerProfile.ARTURIA_MINILAB37,
            msg = noteOnMsg(60, 100, ch = 1),
            activeTrack = 3,
            followActiveTrackCh1 = false,
        ).single() as Action.Note
        assertEquals(1, ch1Fixed.channel)
    }

    @Test
    fun genericFallbackAndAutoLearnHelperWorkCleanly() {
        // Generic CC 56..63 -> Macros 1..8
        val macro = translateMidiEvent(MidiControllerProfile.GENERIC_CC, ccMsg(63, 120), activeTrack = 2).single()
        assertEquals(Action.Macro(macroIndex = 7, value = 120, cc = 63, channel = 3), macro)

        // Generic CC 7 -> TrackVolume on active track
        val vol = translateMidiEvent(MidiControllerProfile.GENERIC_CC, ccMsg(7, 99, ch = 1), activeTrack = 2).single()
        assertEquals(Action.TrackVolume(trackIndex = 2, value = 99, channel = 3), vol)

        // Panic CC 123
        val panic = translateMidiEvent(MidiControllerProfile.GENERIC_CC, ccMsg(123, 0)).single()
        assertEquals(Action.Transport(TransportCommand.PANIC, down = true, value = 0), panic)

        // Auto-Learn suggestion helper
        val relSuggestion = MidiControllerRegistry.suggestAutoLearn(
            msg = ccMsg(22, 65, ch = 1),
            recentValues = listOf(65, 65, 66),
        )
        assertNotNull(relSuggestion)
        assertEquals("cc:1:22", relSuggestion?.src)
        assertEquals("KN2", relSuggestion?.suggestedTarget)
        assertEquals(MidiMode.REL64, relSuggestion?.suggestedMode)

        // Disabled auto-map passes raw message through for MIDI Learn
        val raw = ccMsg(21, 77, ch = 1)
        val disabled = translateMidiEvent(
            profile = MidiControllerProfile.NOVATION_LK_MK4,
            msg = raw,
            activeTrack = 1,
            followActiveTrackCh1 = true,
            enabled = false,
        )
        assertEquals(listOf(Action.PassThrough(ccMsg(21, 77, ch = 2), channel = 2)), disabled)
        assertFalse((disabled.single() as Action.PassThrough).bytes.isEmpty())
    }
}
