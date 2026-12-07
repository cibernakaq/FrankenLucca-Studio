// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.midi.KeyChannel
import com.quixotic7.remotefm1.midi.MidiSettings
import com.quixotic7.remotefm1.midi.TouchMode
import com.quixotic7.remotefm1.midi.VelocityCurve
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying v2.2.1 Pro Audio/MIDI settings persistence, velocity curves,
 * MPE / Pitch-Bend SysEx framing, and bidirectional Vocoder LCD Mic SysEx notifications.
 */
class AudioSettingsAndVocoderSafetyTest {

    @Test
    fun proAudioAndMidiSettingsRoundTripAndBounds() {
        val custom = MidiSettings(
            keyChannel = KeyChannel.Channel(3),
            transpose = -1,
            keyNotesToFirmware = true,
            useLearnedMap = false,
            keyTouch = true,
            touchMode = TouchMode.DIRECT,
            expressiveVelocity = true,
            launchkeyAutoMap = true,
            launchkeyDawSync = false,
            audioSharingExclusive = false,
            audioBufferBursts = 4,
            velocityCurve = VelocityCurve.SOFT,
            mpeEnabled = true,
            pitchBendSemitones = 48,
            liveConcertMode = true,
        )
        val restored = MidiSettings.fromJson(custom.toJson())
        assertEquals(custom, restored)

        // Default values must keep Exclusive mode, 2 bursts, Linear curve, MPE off, ±2 semitones, Concert off
        val defaults = MidiSettings.fromJson("{}")
        assertTrue(defaults.audioSharingExclusive)
        assertEquals(2, defaults.audioBufferBursts)
        assertEquals(VelocityCurve.LINEAR, defaults.velocityCurve)
        assertFalse(defaults.mpeEnabled)
        assertEquals(2, defaults.pitchBendSemitones)
        assertFalse(defaults.liveConcertMode)

        // Out-of-bounds values clamp safely
        val clamped = MidiSettings.fromJson(
            """{"audioBufferBursts":99,"pitchBendSemitones":120,"velocityCurve":"invalid"}"""
        )
        assertEquals(6, clamped.audioBufferBursts)
        assertEquals(48, clamped.pitchBendSemitones)
        assertEquals(VelocityCurve.LINEAR, clamped.velocityCurve)
    }

    @Test
    fun velocityCurvesShapeLightAndStrongTouchesMonotonically() {
        assertEquals(0, VelocityCurve.SOFT.apply(0))
        assertEquals(0, VelocityCurve.LINEAR.apply(0))
        assertEquals(0, VelocityCurve.HARD.apply(0))

        for (v in listOf(1, 16, 32, 64, 96, 127)) {
            assertEquals(v, VelocityCurve.LINEAR.apply(v))
        }
        // Soft boosts mid-low hits above linear; Hard stays lighter until strong strikes
        assertTrue(VelocityCurve.SOFT.apply(64) > 64)
        assertTrue(VelocityCurve.HARD.apply(64) < 64)
        assertEquals(127, VelocityCurve.SOFT.apply(127))
        assertEquals(127, VelocityCurve.HARD.apply(127))
        assertTrue(VelocityCurve.SOFT.apply(1) in 1..15)
        assertEquals(1, VelocityCurve.HARD.apply(1))
        assertTrue(VelocityCurve.SOFT.apply(32) > VelocityCurve.HARD.apply(32))
    }

    @Test
    fun bidirectionalLcdMicSysExDecodesFromLcdFlag() {
        // Unsolicited firmware message [F0, 7D, 46, 4C, 63, 126, 2, trk=1, on=1, fromLcd=2, F7]
        val fromLcdOn = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
            WorkstationSysEx.CMD_VOCODER,
            WorkstationSysEx.SUBOP_VOCODER_MIC_TOGGLE.toByte(),
            1, 1, 2,
            0xF7.toByte(),
        )
        val decodedLcd = parseWorkstationSysExReply(fromLcdOn) as? WorkstationSysExReply.VocoderDeckState
        assertTrue(decodedLcd != null)
        assertEquals(1, decodedLcd!!.trk)
        assertTrue(decodedLcd.micActive)
        assertTrue(decodedLcd.fromLcd)

        // Host echo reply with flag 0 must NOT re-trigger permission loop (fromLcd = false)
        val echoOff = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
            WorkstationSysEx.CMD_VOCODER,
            WorkstationSysEx.SUBOP_VOCODER_MIC_TOGGLE.toByte(),
            0, 0, 0,
            0xF7.toByte(),
        )
        val decodedEcho = parseWorkstationSysExReply(echoOff) as? WorkstationSysExReply.VocoderDeckState
        assertTrue(decodedEcho != null)
        assertFalse(decodedEcho!!.micActive)
        assertFalse(decodedEcho.fromLcd)
    }

    @Test
    fun pitchBendRpnAndMpeSysExFramesAre7BitClean() {
        val route = WorkstationSysEx.setGlobalRoute(6)
        assertEquals(0xF0.toByte(), route.first())
        assertEquals(0xF7.toByte(), route.last())
        assertEquals(0x03.toByte(), route[4]) // ED_SET
        assertEquals(14.toByte(), route[6])   // G_ROUTE

        val mpe = WorkstationSysEx.setMpeConfig(trk = 0, baseCh = 1, bendSemi = 48, cc74Filt = false)
        assertEquals(0x63.toByte(), mpe[4]) // ED_CRV
        assertEquals(0x33.toByte(), mpe[5]) // op 51

        val rpn = WorkstationSysEx.pitchBendRangeRpnFrames(channel = 0, semitones = 12)
        assertEquals(4, rpn.size)
        assertEquals(101.toByte(), rpn[0][1])
        assertEquals(100.toByte(), rpn[1][1])
        assertEquals(6.toByte(), rpn[2][1])
        assertEquals(12.toByte(), rpn[2][2])
    }
}
