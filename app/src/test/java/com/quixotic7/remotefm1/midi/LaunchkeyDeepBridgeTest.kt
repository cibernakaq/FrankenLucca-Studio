// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.LaunchkeyProbeLog
import com.quixotic7.remotefm1.MidiDesc
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchkeyDeepBridgeTest {

    @After
    fun restoreDefaultCcMap() {
        LaunchkeyProfile.resetDawCcMap()
    }

    private fun cc(cc: Int, value: Int, ch: Int = 1): ByteArray =
        byteArrayOf((0xB0 or ((ch - 1) and 0x0F)).toByte(), (cc and 0x7F).toByte(), (value and 0x7F).toByte())

    private fun polyAt(note: Int, pressure: Int, ch: Int = 1): ByteArray =
        byteArrayOf((0xA0 or ((ch - 1) and 0x0F)).toByte(), (note and 0x7F).toByte(), (pressure and 0x7F).toByte())

    private fun assertSysEx7BitClean(pkt: ByteArray, expectedOp: Int) {
        assertTrue("SysEx too short", pkt.size >= 8)
        assertEquals(0xF0.toByte(), pkt[0])
        assertEquals(0x7D.toByte(), pkt[1])
        assertEquals(0x46.toByte(), pkt[2])
        assertEquals(0x4C.toByte(), pkt[3])
        assertEquals(0x63.toByte(), pkt[4])
        assertEquals(expectedOp.toByte(), pkt[5])
        assertEquals(0xF7.toByte(), pkt.last())
        for (i in 1 until pkt.lastIndex) {
            assertTrue("Non-7-bit byte at $i", (pkt[i].toInt() and 0x80) == 0)
        }
    }

    @Test
    fun launchkeyMk4FadersCc5Through13MapToMasterTracksAndGlobalSends() {
        assertArrayEquals(
            intArrayOf(5, 6, 7, 8, 9, 10, 11, 12, 13),
            MidiControllerProfile.NOVATION_LK_MK4.faderCcs,
        )

        // CC 5 -> MasterVolume (on Ch 16 DAW port and Ch 1)
        assertEquals(
            listOf(Action.MasterVolume(value = 121, channel = 16)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(5, 121, ch = 16)),
        )
        assertEquals(
            listOf(Action.MasterVolume(value = 64, channel = 3)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(5, 64, ch = 1), activeTrack = 2),
        )

        // CC 6..9 -> TrackVolume 0..3
        for (t in 0..3) {
            assertEquals(
                listOf(Action.TrackVolume(trackIndex = t, value = 80 + t, channel = 16)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(6 + t, 80 + t, ch = 16)),
            )
        }

        // CC 10..13 -> GlobalSend REVERB, DELAY, SCENE_MIX, TEMPO_BPM
        val expectedKinds = listOf(
            10 to GlobalSendKind.REVERB,
            11 to GlobalSendKind.DELAY,
            12 to GlobalSendKind.SCENE_MIX,
            13 to GlobalSendKind.TEMPO_BPM,
        )
        for ((ccNum, kind) in expectedKinds) {
            assertEquals(
                listOf(Action.GlobalSend(kind = kind, value = 99, channel = 16)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(ccNum, 99, ch = 16)),
            )
        }
    }

    @Test
    fun faderButtonsTouchEventsAndPolyAftertouchDecodeCleanly() {
        // CC 37..45 -> FaderButton 0..8
        for (i in 0 until 9) {
            assertEquals(
                listOf(Action.FaderButton(index = i, down = true, channel = 16)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(37 + i, 127, ch = 16)),
            )
            assertEquals(
                listOf(Action.FaderButton(index = i, down = false, channel = 16)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(37 + i, 0, ch = 16)),
            )
        }

        // Channel 15 (0xBE) Touch-On / Touch-Off for faders 0x05..0x0D and encoders 0x15..0x1C
        for (f in 0 until 9) {
            assertEquals(
                listOf(Action.ControlTouch(TouchControlKind.FADER, index = f, touched = true)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(0x05 + f, 127, ch = 15)),
            )
            assertEquals(
                listOf(Action.ControlTouch(TouchControlKind.FADER, index = f, touched = false)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(0x05 + f, 0, ch = 15)),
            )
        }
        for (k in 0 until 8) {
            assertEquals(
                listOf(Action.ControlTouch(TouchControlKind.ENCODER, index = k, touched = true)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(0x15 + k, 127, ch = 15)),
            )
            assertEquals(
                listOf(Action.ControlTouch(TouchControlKind.ENCODER, index = k, touched = false)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(0x15 + k, 0, ch = 15)),
            )
        }

        // Polyphonic Aftertouch 0xA0..0xAF
        val patCh1 = translateMidiEvent(
            MidiControllerProfile.NOVATION_LK_MK4,
            polyAt(96, 88, ch = 1),
            activeTrack = 2,
            followActiveTrackCh1 = true,
        ).single() as Action.PolyAftertouch
        assertEquals(Action.PolyAftertouch(note = 96, pressure = 88, channel = 3), patCh1)
        assertArrayEquals(polyAt(96, 88, ch = 3), patCh1.toMidiBytes())

        val patCh10 = translateMidiEvent(
            MidiControllerProfile.NOVATION_LK_MK4,
            polyAt(36, 110, ch = 10),
            activeTrack = 2,
        ).single() as Action.PolyAftertouch
        assertEquals(Action.PolyAftertouch(note = 36, pressure = 110, channel = 10), patCh10)

        val patCh16 = translateMidiEvent(
            MidiControllerProfile.NOVATION_LK_MK4,
            polyAt(112, 127, ch = 16),
            activeTrack = 0,
        ).single() as Action.PolyAftertouch
        assertEquals(Action.PolyAftertouch(note = 112, pressure = 127, channel = 16), patCh16)
    }

    @Test
    fun navButtonsAndConfigurableCcMapOverrideDecodeCleanly() {
        val navCases = listOf(
            103 to NavCommand.TRACK_PREV,
            102 to NavCommand.TRACK_NEXT,
            107 to NavCommand.TRACK_PREV,
            106 to NavCommand.TRACK_NEXT,
            51 to NavCommand.PAGE_UP,
            52 to NavCommand.PAGE_DOWN,
            66 to NavCommand.PAD_BANK_UP,
            67 to NavCommand.PAD_BANK_DOWN,
            104 to NavCommand.SCENE_LAUNCH,
            105 to NavCommand.FUNCTION,
            74 to NavCommand.CAPTURE_MIDI,
            75 to NavCommand.QUANTISE,
            76 to NavCommand.METRONOME,
            77 to NavCommand.UNDO,
            118 to NavCommand.LOOP,
        )
        for ((ccNum, expectedCmd) in navCases) {
            assertEquals(
                listOf(Action.NavButton(expectedCmd, down = true, value = 127)),
                translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(ccNum, 127, ch = 16)),
            )
        }

        // Shift on Ch 16 CC 63 -> NavCommand.SHIFT; Ch 1 CC 63 stays Macro 8
        assertEquals(
            listOf(Action.NavButton(NavCommand.SHIFT, down = true, value = 127)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(63, 127, ch = 16)),
        )
        assertEquals(
            listOf(Action.Macro(macroIndex = 7, value = 90, cc = 63, channel = 1)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(63, 90, ch = 1)),
        )

        // Configurable LaunchkeyDawCcMap override (e.g. calibrator remaps 106/107 to Page Up/Down)
        LaunchkeyProfile.dawCcMap = LaunchkeyProfile.LaunchkeyDawCcMap(
            altTrackPrevCc = null,
            altTrackNextCc = null,
            pageUpCc = 106,
            pageDownCc = 107,
        )
        assertEquals(
            listOf(Action.NavButton(NavCommand.PAGE_UP, down = true, value = 127)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(106, 127, ch = 16)),
        )
        assertEquals(
            listOf(Action.NavButton(NavCommand.PAGE_DOWN, down = true, value = 127)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(107, 127, ch = 16)),
        )
    }

    @Test
    fun featureControlCcsAndWorkstationSysExFramingAreExact() {
        val enableCcs = LaunchkeyProfile.buildFeatureControlCcs(true)
        assertEquals(2, enableCcs.size)
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x73.toByte(), 0x7F.toByte()), enableCcs[0])
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x47.toByte(), 0x7F.toByte()), enableCcs[1])

        val disableCcs = LaunchkeyProfile.buildFeatureControlCcs(false)
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x73.toByte(), 0x00.toByte()), disableCcs[0])
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x47.toByte(), 0x00.toByte()), disableCcs[1])

        // op 117 action 4: fxPadPressure
        val fxP = WorkstationSysEx.fxPadPressure(padIndex = 12, pressure7 = 105)
        assertSysEx7BitClean(fxP, 117)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 117, 4, 12, 105, 0xF7.toByte()),
            fxP,
        )

        // op 85 sub 0..4
        val master = WorkstationSysEx.masterVolume(200)
        assertSysEx7BitClean(master, 85)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 85, 0, 127, 0xF7.toByte()), master)

        val send = WorkstationSysEx.globalSend(2, 88)
        assertSysEx7BitClean(send, 85)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 85, 1, 2, 88, 0xF7.toByte()), send)

        val mute = WorkstationSysEx.partMute(3, 2)
        assertSysEx7BitClean(mute, 85)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 85, 2, 3, 2, 0xF7.toByte()), mute)

        val pagePrev = WorkstationSysEx.pageStep(-1)
        val pageNext = WorkstationSysEx.pageStep(1)
        assertSysEx7BitClean(pagePrev, 85)
        assertSysEx7BitClean(pageNext, 85)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 85, 3, 63, 0xF7.toByte()), pagePrev)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 85, 3, 65, 0xF7.toByte()), pageNext)

        val skiff = WorkstationSysEx.skiffStep(0, 1)
        assertSysEx7BitClean(skiff, 85)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 85, 4, 0, 1, 0xF7.toByte()), skiff)
    }

    @Test
    fun dualPortDetectionAndProbeLogRingBufferWork() {
        val namedDesc = MidiDesc(
            id = 1,
            type = MidiDesc.TYPE_USB,
            name = "Launchkey MK4 49",
            outputPorts = listOf("Launchkey MK4 49 MIDI", "Launchkey MK4 49 DAW"),
        )
        assertFalse(isDawOutputPort(namedDesc, 0))
        assertTrue(isDawOutputPort(namedDesc, 1))

        val unnamedMk4 = MidiDesc(
            id = 2,
            type = MidiDesc.TYPE_USB,
            name = "Launchkey MK4 49",
            outputPorts = listOf(null, null),
        )
        assertFalse(isDawOutputPort(unnamedMk4, 0))
        assertTrue(isDawOutputPort(unnamedMk4, 1))

        val otherDevice = MidiDesc(
            id = 3,
            type = MidiDesc.TYPE_USB,
            name = "Arturia MiniLab 3",
            outputPorts = listOf("Port 0", "Port 1"),
        )
        assertFalse(isDawOutputPort(otherDevice, 0))
        assertFalse(isDawOutputPort(otherDevice, 1))

        val probe = LaunchkeyProbeLog(capacity = 32)
        for (i in 0 until 40) {
            probe.record(
                timestampMs = 1000L + i,
                isDawPort = i % 2 == 0,
                bytes = cc(5, i, ch = 16),
                len = 3,
                decodedLabel = "Master Vol $i",
            )
        }
        val snap = probe.snapshot()
        assertEquals(32, snap.size)
        assertEquals("Master Vol 8", snap.first().decodedLabel)
        assertEquals("DAW", snap.first().portBadge)
        assertEquals("BF 05 08", snap.first().rawHex)
        assertEquals("Master Vol 39", snap.last().decodedLabel)
        assertEquals("MIDI", snap.last().portBadge)
        assertEquals("BF 05 27", snap.last().rawHex)

        probe.clear()
        assertTrue(probe.snapshot().isEmpty())
    }
}
