// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.MidiDesc
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchkeyProfileTest {

    private fun pitchBend(lsb: Int, msb: Int, ch: Int = 1) =
        byteArrayOf((0xE0 or (ch - 1)).toByte(), lsb.toByte(), msb.toByte())

    private fun polyAt(note: Int, pressure: Int, ch: Int = 1) =
        byteArrayOf((0xA0 or (ch - 1)).toByte(), note.toByte(), pressure.toByte())

    private fun chPressure(pressure: Int, ch: Int = 1) =
        byteArrayOf((0xD0 or (ch - 1)).toByte(), pressure.toByte())

    private fun programChange(program: Int, ch: Int = 1) =
        byteArrayOf((0xC0 or (ch - 1)).toByte(), program.toByte())

    @Test
    fun detectsLaunchkeyDeviceNamesCaseInsensitively() {
        val matching = listOf(
            "Launchkey MK4 49",
            "Launchkey MK4 MIDI",
            "Launchkey 49 MK4",
            "launchkey mini mk4 25",
            "Novation Launchkey MK4",
            "LKMK4",
            "LKMK4 MIDI",
            "lkmk4 daw",
            "LK MK4",
            "lk-mk4",
        )
        for (name in matching) {
            assertTrue("Expected Launchkey match for '$name'", LaunchkeyProfile.isLaunchkey(name))
        }

        val nonMatching = listOf(
            "",
            "   ",
            "OMX-27",
            "Ableton Move",
            "FM-1",
            "RemoteFM1 Fake FM-1",
            "KeyStep 37",
            "Arturia MiniLab 3",
        )
        for (name in nonMatching) {
            assertFalse("Did not expect Launchkey match for '$name'", LaunchkeyProfile.isLaunchkey(name))
        }
    }

    @Test
    fun detectsLaunchkeyFromMidiDescFields() {
        val byName = MidiDesc(id = 1, type = MidiDesc.TYPE_USB, name = "Launchkey MK4 49")
        val byProduct = MidiDesc(id = 2, type = MidiDesc.TYPE_USB, name = "MIDI Port 1", product = "Launchkey MK4 MIDI")
        val byUsbName = MidiDesc(id = 3, type = MidiDesc.TYPE_USB, name = "USB MIDI", usbName = "LKMK4")
        val byBtName = MidiDesc(id = 4, type = MidiDesc.TYPE_BLUETOOTH, btName = "Launchkey MK4 BLE")
        val omx = MidiDesc(id = 5, type = MidiDesc.TYPE_USB, name = "OMX-27", product = "OMX-27")

        assertTrue(LaunchkeyProfile.isLaunchkey(byName))
        assertTrue(LaunchkeyProfile.isLaunchkey(byProduct))
        assertTrue(LaunchkeyProfile.isLaunchkey(byUsbName))
        assertTrue(LaunchkeyProfile.isLaunchkey(byBtName))
        assertFalse(LaunchkeyProfile.isLaunchkey(omx))
    }

    @Test
    fun mapsEncodersCc21To28ToFeluccaMacrosCc56To63() {
        for (i in 0 until 8) {
            val encCc = 21 + i
            val expectedMacroCc = 56 + i
            for (v in listOf(0, 64, 127)) {
                val out = LaunchkeyProfile.translate(cc(encCc, v, ch = 1), enabled = true, isLaunchkeySource = true)
                assertEquals(1, out.size)
                assertArrayEquals(cc(expectedMacroCc, v, ch = 1), out[0])
            }
            assertEquals(i, LaunchkeyProfile.macroIndexForEncoderCc(encCc))
            assertEquals(i, LaunchkeyProfile.macroIndexForMacroCc(expectedMacroCc))
        }
        assertNull(LaunchkeyProfile.macroIndexForEncoderCc(20))
        assertNull(LaunchkeyProfile.macroIndexForEncoderCc(29))
        assertNull(LaunchkeyProfile.macroIndexForMacroCc(55))
        assertNull(LaunchkeyProfile.macroIndexForMacroCc(64))
    }

    @Test
    fun preservesMidiChannelDuringEncoderTranslation() {
        for (ch in listOf(1, 2, 4, 10, 16)) {
            val out = LaunchkeyProfile.translate(cc(25, 99, ch = ch), enabled = true, isLaunchkeySource = true)
            assertEquals(1, out.size)
            assertArrayEquals(cc(60, 99, ch = ch), out[0])
        }
    }

    @Test
    fun disabledAutoMapLeavesCc21To28AndTransportUnmodifiedForMidiLearn() {
        for (ccNum in 21..28) {
            val raw = cc(ccNum, 77, ch = 3)
            val out = LaunchkeyProfile.translate(raw, enabled = false, isLaunchkeySource = true)
            assertEquals(1, out.size)
            assertSame(raw, out[0])
        }
        val play = cc(115, 127)
        assertSame(play, LaunchkeyProfile.translate(play, enabled = false, isLaunchkeySource = true).single())
        assertNull(LaunchkeyProfile.panelButtonFor(play, enabled = false, isLaunchkeySource = true))

        val snap = cc(104, 127)
        assertSame(snap, LaunchkeyProfile.translate(snap, enabled = false, isLaunchkeySource = true).single())
        assertNull(LaunchkeyProfile.snapshotSlotFor(snap, enabled = false, isLaunchkeySource = true))
    }

    @Test
    fun nonLaunchkeyControllersPassThroughUntouched() {
        val messages = listOf(
            cc(21, 64),
            cc(28, 127),
            cc(115, 127),
            cc(116, 127),
            cc(117, 127),
            cc(104, 127),
            noteOn(60, 100),
            pitchBend(0, 64),
        )
        for (raw in messages) {
            val out = LaunchkeyProfile.translate(raw, enabled = true, isLaunchkeySource = false)
            assertEquals(1, out.size)
            assertSame(raw, out[0])
            assertNull(LaunchkeyProfile.panelButtonFor(raw, enabled = true, isLaunchkeySource = false))
            assertNull(LaunchkeyProfile.snapshotSlotFor(raw, enabled = true, isLaunchkeySource = false))
        }
    }

    @Test
    fun expressionNotesAftertouchAndProgramChangePassThroughIntact() {
        val passThrough = listOf(
            noteOn(60, 100, ch = 1),
            noteOn(64, 96, ch = 1),       // Chord Mode -> Arp note 2
            noteOn(67, 92, ch = 1),       // Chord Mode -> Arp note 3
            noteOff(60, ch = 1),
            pitchBend(0x20, 0x60, ch = 2),
            cc(1, 88, ch = 1),            // Mod wheel
            cc(64, 127, ch = 1),          // Sustain down
            cc(64, 0, ch = 1),            // Sustain up
            polyAt(60, 110, ch = 1),      // Polyphonic Aftertouch
            chPressure(95, ch = 1),       // Channel Pressure
            programChange(12, ch = 3),    // Program Change -> Felucca Part
            cc(56, 42, ch = 1),           // Direct Macro CC
            cc(89, 50, ch = 1),           // Felucca Arp Roam
            cc(90, 2, ch = 1),            // Felucca Arp Snapshot
            cc(123, 0, ch = 1),           // All Notes Off
        )
        for (raw in passThrough) {
            val out = LaunchkeyProfile.translate(raw, enabled = true, isLaunchkeySource = true)
            assertEquals(1, out.size)
            assertArrayEquals(raw, out[0])
        }
    }

    @Test
    fun transportButtonsMapToPanelButtonsAndDoNotLeakRawCc() {
        val playDown = LaunchkeyProfile.panelButtonFor(cc(115, 127), enabled = true, isLaunchkeySource = true)
        val playUp = LaunchkeyProfile.panelButtonFor(cc(115, 0), enabled = true, isLaunchkeySource = true)
        assertEquals(LaunchkeyProfile.PanelButtonEvent(PanelLabel.PLAY, true, LaunchkeyProfile.TransportAction.PLAY), playDown)
        assertEquals(LaunchkeyProfile.PanelButtonEvent(PanelLabel.PLAY, false, LaunchkeyProfile.TransportAction.PLAY), playUp)

        val stopDown = LaunchkeyProfile.panelButtonFor(cc(116, 127), enabled = true, isLaunchkeySource = true)
        val stopUp = LaunchkeyProfile.panelButtonFor(cc(116, 0), enabled = true, isLaunchkeySource = true)
        assertEquals(LaunchkeyProfile.PanelButtonEvent(PanelLabel.PLAY, true, LaunchkeyProfile.TransportAction.STOP), stopDown)
        assertEquals(LaunchkeyProfile.PanelButtonEvent(PanelLabel.PLAY, false, LaunchkeyProfile.TransportAction.STOP), stopUp)

        val recDown = LaunchkeyProfile.panelButtonFor(cc(117, 127), enabled = true, isLaunchkeySource = true)
        val recUp = LaunchkeyProfile.panelButtonFor(cc(117, 0), enabled = true, isLaunchkeySource = true)
        assertEquals(LaunchkeyProfile.PanelButtonEvent(PanelLabel.REC, true, LaunchkeyProfile.TransportAction.RECORD), recDown)
        assertEquals(LaunchkeyProfile.PanelButtonEvent(PanelLabel.REC, false, LaunchkeyProfile.TransportAction.RECORD), recUp)

        assertTrue(LaunchkeyProfile.translate(cc(115, 127), enabled = true, isLaunchkeySource = true).isEmpty())
        assertTrue(LaunchkeyProfile.translate(cc(116, 127), enabled = true, isLaunchkeySource = true).isEmpty())
        assertTrue(LaunchkeyProfile.translate(cc(117, 127), enabled = true, isLaunchkeySource = true).isEmpty())
    }

    @Test
    fun sceneSnapshotButtonsMapToFeluccaArpSnapshots() {
        for (slot in 0..3) {
            val press = cc(104 + slot, 127, ch = 2)
            assertEquals(slot, LaunchkeyProfile.snapshotSlotFor(press, enabled = true, isLaunchkeySource = true))
            val out = LaunchkeyProfile.translate(press, enabled = true, isLaunchkeySource = true)
            assertEquals(1, out.size)
            assertArrayEquals(cc(90, slot, ch = 2), out[0])

            val release = cc(104 + slot, 0, ch = 2)
            assertNull(LaunchkeyProfile.snapshotSlotFor(release, enabled = true, isLaunchkeySource = true))
            assertTrue(LaunchkeyProfile.translate(release, enabled = true, isLaunchkeySource = true).isEmpty())
        }
        assertEquals(5, LaunchkeyProfile.snapshotSlotFor(cc(90, 5), enabled = true, isLaunchkeySource = true))
        assertNull(LaunchkeyProfile.snapshotSlotFor(cc(90, 64), enabled = true, isLaunchkeySource = true))
    }

    @Test
    fun midiSettingsFromJsonDrivesLaunchkeyAutoMapSafely() {
        val defaultSettings = MidiSettings.fromJson("""{"transpose":1}""")
        val knob1 = cc(21, 100)
        val translated = LaunchkeyProfile.translate(
            knob1,
            enabled = defaultSettings.launchkeyAutoMap,
            isLaunchkeySource = LaunchkeyProfile.isLaunchkey("Launchkey MK4 49"),
        )
        assertArrayEquals(cc(56, 100), translated.single())
    }
}
