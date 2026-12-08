// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchkeyPadBanksTest {

    private fun testTheme(): Theme = ThemeTokens(ThemeTokens.FALLBACK).presets.first()

    private fun buildDawCtrlReply(
        sub: Int = 4,
        rc: Int = 0,
        master7: Int = 108,
        bpm: Int = 138,
        playing: Boolean = true,
        recording: Boolean = false,
        clickOn: Boolean = true,
        songLoop: Boolean = true,
        offMask: Int = 0b0101,
        songSel: Int = 2,
        skiffMask16: Int = 0xA55A,
        playStep16: Int = 9,
    ): ByteArray = byteArrayOf(
        0xF0.toByte(),
        0x7D,
        0x46,
        0x4C,
        0x63,
        0x55,
        (sub and 0x7F).toByte(),
        (rc and 0x7F).toByte(),
        (master7 and 0x7F).toByte(),
        (bpm and 0x7F).toByte(),
        ((bpm ushr 7) and 0x7F).toByte(),
        if (playing) 1 else 0,
        if (recording) 1 else 0,
        if (clickOn) 1 else 0,
        if (songLoop) 1 else 0,
        (offMask and 0x0F).toByte(),
        (songSel and 0x03).toByte(),
        (skiffMask16 and 0x7F).toByte(),
        ((skiffMask16 ushr 7) and 0x7F).toByte(),
        ((skiffMask16 ushr 14) and 0x03).toByte(),
        (playStep16 and 0x7F).toByte(),
        0xF7.toByte(),
    )

    @Test
    fun fxPadHoldUsesThreeArgFrameAndPreservesPadConfig() {
        val holdDown = WorkstationSysEx.fxPadHold(padIndex = 5, down = true)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x75, 0x00, 0x05, 0xF7.toByte()),
            holdDown,
        )
        val holdUp = WorkstationSysEx.fxPadHold(padIndex = 99, down = false)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x75, 0x01, 15, 0xF7.toByte()),
            holdUp,
        )
    }

    @Test
    fun parsesOp85DawCtrlReplyAndUpdatesFaceplateUi() {
        val raw = buildDawCtrlReply(
            sub = 4,
            rc = 0,
            master7 = 111,
            bpm = 174,
            playing = true,
            recording = true,
            clickOn = true,
            songLoop = false,
            offMask = 0b1010,
            songSel = 3,
            skiffMask16 = 0xC3A5,
            playStep16 = 14,
        )
        val decoded = parseWorkstationSysExReply(raw) as WorkstationSysExReply.DawCtrlState
        assertEquals(4, decoded.sub)
        assertTrue(decoded.ok)
        assertEquals(111, decoded.masterVol7)
        assertEquals(174, decoded.bpm)
        assertTrue(decoded.playing)
        assertTrue(decoded.recording)
        assertTrue(decoded.clickOn)
        assertFalse(decoded.songLoop)
        assertEquals(0b1010, decoded.partsOffMask)
        assertEquals(3, decoded.activeTrack)
        assertEquals(0xC3A5, decoded.skiffStepMask16)
        assertEquals(14, decoded.playStep16)

        val truncated = raw.copyOf(21)
        truncated[truncated.lastIndex] = 0xF7.toByte()
        assertNull(parseWorkstationSysExReply(truncated))

        val ui = FaceplateUi()
        ui.applyWorkstationReply(decoded)
        assertEquals(111, ui.dawMasterVol7)
        assertEquals(174, ui.dawBpm)
        assertTrue(ui.dawPlaying)
        assertTrue(ui.dawRecording)
        assertTrue(ui.dawClickOn)
        assertFalse(ui.dawSongLoop)
        assertEquals(0b1010, ui.dawPartsOffMask)
        assertEquals(3, ui.activePart)
        assertEquals(0xC3A5, ui.dawSkiffStepMask16)
        assertEquals(14, ui.dawPlayStep16)

        // Stopped playhead -> 127, rc != 0 -> ok=false
        val stopped = parseWorkstationSysExReply(
            buildDawCtrlReply(rc = 1, playing = false, playStep16 = 127, skiffMask16 = 0xFFFF)
        ) as WorkstationSysExReply.DawCtrlState
        assertFalse(stopped.ok)
        assertEquals(0xFFFF, stopped.skiffStepMask16)
        assertEquals(127, stopped.playStep16)

        // FxPadAck bitmask tracking (set, toggle, clear, ignore rc != 0)
        ui.applyWorkstationReply(WorkstationSysExReply.FxPadAck(action = 0, pad = 4, fxId = 4, ok = true))
        assertEquals(1 shl 4, ui.dawFxLatchedMask)
        ui.applyWorkstationReply(WorkstationSysExReply.FxPadAck(action = 2, pad = 7, fxId = 7, ok = true))
        assertEquals((1 shl 4) or (1 shl 7), ui.dawFxLatchedMask)
        ui.applyWorkstationReply(WorkstationSysExReply.FxPadAck(action = 1, pad = 4, fxId = 4, ok = true))
        assertEquals(1 shl 7, ui.dawFxLatchedMask)
        ui.applyWorkstationReply(WorkstationSysExReply.FxPadAck(action = 0, pad = 0, fxId = 0, ok = false))
        assertEquals(1 shl 7, ui.dawFxLatchedMask)

        ui.clearWorkstationTelemetry()
        assertEquals(0, ui.dawFxLatchedMask)
        assertEquals(127, ui.dawPlayStep16)
        assertFalse(ui.dawPlaying)
    }

    @Test
    fun bankSteppingClampsAndPage3TogglesSceneMode() {
        val ctrl = LaunchkeyPadBankController()
        assertEquals(LaunchkeyPadBank.FX_PUNCH, ctrl.activeBank)
        assertEquals(LaunchkeyPadBank.FX_PUNCH, ctrl.stepBank(-1))
        assertEquals(LaunchkeyPadBank.DRUM_AT, ctrl.stepBank(1))
        assertEquals(LaunchkeyPadBank.SKIFF_OR_SCENE, ctrl.stepBank(1))
        assertEquals(LaunchkeyPadBank.RECALL_MACROS_SCALE, ctrl.stepBank(1))
        assertEquals(LaunchkeyPadBank.RECALL_MACROS_SCALE, ctrl.stepBank(1))
        assertEquals(LaunchkeyPadBank.SKIFF_OR_SCENE, ctrl.stepBank(-1))

        assertFalse(ctrl.page3SceneMode)
        assertTrue(ctrl.togglePage3SceneMode())
        assertFalse(ctrl.togglePage3SceneMode())
    }

    @Test
    fun bank0FxPunchHoldReleaseAndPolyAftertouchEmitExpectedActions() {
        val ctrl = LaunchkeyPadBankController()
        val press = ctrl.onPadNote(padIndex = 4, down = true, velocity = 100, shiftHeld = false, activeTrack = 1)
        assertEquals(2, press.size)
        val sysExDown = press[0] as LaunchkeyPadAction.FirmwareSysEx
        assertArrayEquals(WorkstationSysEx.fxPadHold(4, true), sysExDown.bytes)
        val oled = press[1] as LaunchkeyPadAction.OledFlash
        assertTrue(oled.line1.contains("LPF"))
        assertEquals(1 shl 4, ctrl.heldFxPadsMask)

        val pat = ctrl.onPadPolyAftertouch(padIndex = 4, pressure = 92, activeTrack = 1)
        assertEquals(
            listOf(LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.fxPadPressure(4, 92))),
            pat,
        )

        val release = ctrl.onPadNote(padIndex = 4, down = false, velocity = 0, shiftHeld = false, activeTrack = 1)
        assertEquals(
            listOf(LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.fxPadHold(4, false))),
            release,
        )
        assertEquals(0, ctrl.heldFxPadsMask)
    }

    @Test
    fun bank1DrumAtEmitsChannel10NotesAndPolyAt() {
        val ctrl = LaunchkeyPadBankController()
        ctrl.stepBank(1)
        assertEquals(LaunchkeyPadBank.DRUM_AT, ctrl.activeBank)

        val down = ctrl.onPadNote(padIndex = 0, down = true, velocity = 115, shiftHeld = false, activeTrack = 2)
        assertEquals(
            listOf(LaunchkeyPadAction.EngineMidi(byteArrayOf(0x99.toByte(), 36, 115))),
            down,
        )
        val pat = ctrl.onPadPolyAftertouch(padIndex = 15, pressure = 88, activeTrack = 2)
        assertEquals(
            listOf(LaunchkeyPadAction.EngineMidi(byteArrayOf(0xA9.toByte(), 51, 88))),
            pat,
        )
        val up = ctrl.onPadNote(padIndex = 0, down = false, velocity = 0, shiftHeld = false, activeTrack = 2)
        assertEquals(
            listOf(LaunchkeyPadAction.EngineMidi(byteArrayOf(0x89.toByte(), 36, 0))),
            up,
        )
    }

    @Test
    fun bank2AlternatesBetweenSkiff16StepAndSceneMatrix4x4() {
        val ctrl = LaunchkeyPadBankController()
        ctrl.stepBank(2)
        assertEquals(LaunchkeyPadBank.SKIFF_OR_SCENE, ctrl.activeBank)

        // Skiff 16-Step mode
        val skiffPress = ctrl.onPadNote(padIndex = 10, down = true, velocity = 100, shiftHeld = false, activeTrack = 0)
        assertEquals(2, skiffPress.size)
        assertEquals(LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.skiffStep(1, 10)), skiffPress[0])
        assertEquals(LaunchkeyPadAction.OledFlash("SKIFF STEP", "STEP 11 TOG"), skiffPress[1])
        assertTrue(ctrl.onPadNote(padIndex = 10, down = false, velocity = 0, shiftHeld = false, activeTrack = 0).isEmpty())
        assertTrue(ctrl.onPadPolyAftertouch(padIndex = 10, pressure = 64, activeTrack = 0).isEmpty())

        // 4x4 Scene Matrix mode (pad 11 -> trk 2, col 3)
        assertTrue(ctrl.togglePage3SceneMode())
        val scenePress = ctrl.onPadNote(padIndex = 11, down = true, velocity = 100, shiftHeld = false, activeTrack = 0)
        assertEquals(2, scenePress.size)
        assertEquals(LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.clipLaunch(2, 3)), scenePress[0])
        assertEquals(LaunchkeyPadAction.OledFlash("SCENE MATRIX", "T3 CLIP 4"), scenePress[1])
    }

    @Test
    fun bank3VaultHandlesQuickRecallMacrosAndScaleWithPolyAt() {
        val ctrl = LaunchkeyPadBankController()
        ctrl.stepBank(3)
        assertEquals(LaunchkeyPadBank.RECALL_MACROS_SCALE, ctrl.activeBank)

        // Q1..Q4 load vs Shift+save
        val loadQ2 = ctrl.onPadNote(padIndex = 1, down = true, velocity = 100, shiftHeld = false, activeTrack = 0)
        assertEquals(LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.quickRecall(1, 1)), loadQ2[0])
        val saveQ4 = ctrl.onPadNote(padIndex = 3, down = true, velocity = 100, shiftHeld = true, activeTrack = 0)
        assertEquals(LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.quickRecall(0, 3)), saveQ4[0])

        // M1..M4 latch toggles (pad 6 -> M3 = CC 58)
        val latchOn = ctrl.onPadNote(padIndex = 6, down = true, velocity = 100, shiftHeld = false, activeTrack = 2)
        assertEquals(3, latchOn.size)
        assertEquals(LaunchkeyPadAction.EngineMidi(byteArrayOf(0xB2.toByte(), 58, 127)), latchOn[0])
        assertEquals(LaunchkeyPadAction.MacroToggle(macroIndex = 2, value = 127), latchOn[1])
        assertEquals(0b0100, ctrl.latchedMacros4Mask)

        val latchOff = ctrl.onPadNote(padIndex = 6, down = true, velocity = 100, shiftHeld = false, activeTrack = 2)
        assertEquals(LaunchkeyPadAction.EngineMidi(byteArrayOf(0xB2.toByte(), 58, 0)), latchOff[0])
        assertEquals(LaunchkeyPadAction.MacroToggle(macroIndex = 2, value = 0), latchOff[1])
        assertEquals(0, ctrl.latchedMacros4Mask)

        // Scale pads 8..15 -> C4..C5 + Poly-AT on active track
        val expectedNotes = listOf(60, 62, 64, 65, 67, 69, 71, 72)
        for (i in 0..7) {
            val pad = 8 + i
            val on = ctrl.onPadNote(padIndex = pad, down = true, velocity = 99, shiftHeld = false, activeTrack = 1)
            assertEquals(
                listOf(LaunchkeyPadAction.EngineMidi(byteArrayOf(0x91.toByte(), expectedNotes[i].toByte(), 99))),
                on,
            )
            assertEquals(pad, ctrl.activeChordPad)
            val pat = ctrl.onPadPolyAftertouch(padIndex = pad, pressure = 77, activeTrack = 1)
            assertEquals(
                listOf(LaunchkeyPadAction.EngineMidi(byteArrayOf(0xA1.toByte(), expectedNotes[i].toByte(), 77))),
                pat,
            )
            val off = ctrl.onPadNote(padIndex = pad, down = false, velocity = 0, shiftHeld = false, activeTrack = 1)
            assertEquals(
                listOf(LaunchkeyPadAction.EngineMidi(byteArrayOf(0x81.toByte(), expectedNotes[i].toByte(), 0))),
                off,
            )
            assertEquals(-1, ctrl.activeChordPad)
        }
        assertTrue(ctrl.onPadPolyAftertouch(padIndex = 2, pressure = 50, activeTrack = 1).isEmpty())
    }

    @Test
    fun renderPadColorsProducesDistinct16ElementFramesAndHighlightsState() {
        val theme = testTheme()
        val ctrl = LaunchkeyPadBankController()

        val frames = mutableSetOf<List<LaunchkeyProfile.PadRgb7>>()
        for (bank in 0..3) {
            ctrl.activeBankIndex = bank
            val colors = ctrl.renderPadColors(
                theme = theme,
                activeTrack = 1,
                fxActiveMask = 0,
                skiffStepMask16 = 0b0000_0000_0001_0001,
                playStep16 = 4,
                activeClips = listOf(0, 2, -1, 1),
                quickRecallMask = 0b0011,
            )
            assertEquals(16, colors.size)
            frames.add(colors)
        }
        ctrl.activeBankIndex = 2
        ctrl.page3SceneMode = true
        val sceneColors = ctrl.renderPadColors(
            theme = theme,
            activeTrack = 1,
            fxActiveMask = 0,
            skiffStepMask16 = 0,
            playStep16 = 127,
            activeClips = listOf(0, 2, -1, 1),
            quickRecallMask = 0,
        )
        assertEquals(16, sceneColors.size)
        frames.add(sceneColors)
        assertEquals(5, frames.size)

        // Skiff playhead on step 4 is bright white (127, 127, 127)
        ctrl.page3SceneMode = false
        val skiffWithPlayhead = ctrl.renderPadColors(
            theme = theme,
            activeTrack = 0,
            fxActiveMask = 0,
            skiffStepMask16 = 0b0001,
            playStep16 = 4,
            activeClips = emptyList(),
            quickRecallMask = 0,
        )
        assertEquals(LaunchkeyProfile.PadRgb7(127, 127, 127), skiffWithPlayhead[4])

        // FX active pad changes color cleanly
        ctrl.activeBankIndex = 0
        val fxIdle = ctrl.renderPadColors(theme, 0, fxActiveMask = 0, 0, 127, emptyList(), 0)
        val fxLit = ctrl.renderPadColors(theme, 0, fxActiveMask = 1 shl 3, 0, 127, emptyList(), 0)
        assertNotEquals(fxIdle[3], fxLit[3])
    }

    @Test
    fun buildDawButtonLedPacketsEmitsExpectedCcsAndDeduplicatesWithCache() {
        val ctrl = LaunchkeyPadBankController()
        val ccMap = LaunchkeyProfile.LaunchkeyDawCcMap()
        val cache = IntArray(16) { -1 }

        val first = ctrl.buildDawButtonLedPackets(
            ccMap = ccMap,
            playing = true,
            recording = false,
            songLoop = true,
            clickOn = false,
            activeTrack = 2,
            partsOffMask = 0b0101,
            compareShowingA = true,
            cache = cache,
        )
        assertEquals(15, first.size)
        for (pkt in first) {
            assertEquals(3, pkt.size)
            assertEquals(0xBF.toByte(), pkt[0])
        }
        assertArrayEquals(byteArrayOf(0xBF.toByte(), ccMap.playCc.toByte(), 127), first[0])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), ccMap.recordCc.toByte(), 24), first[1])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), ccMap.loopCc.toByte(), 127), first[2])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), ccMap.metronomeCc.toByte(), 24), first[3])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), ccMap.captureMidiCc.toByte(), 48), first[4])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), ccMap.undoCc.toByte(), 48), first[5])
        // Fader buttons 0..3 (track select): only idx 2 is 127
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 37, 24), first[6])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 38, 24), first[7])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 39, 127), first[8])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 40, 24), first[9])
        // Fader buttons 4..7 (part mute): parts 0 & 2 off -> 12, parts 1 & 3 on -> 127
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 41, 12), first[10])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 42, 127), first[11])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 43, 12), first[12])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 44, 127), first[13])
        // Fader button 8 (Compare A/B): showing A -> 127
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 45, 127), first[14])

        // Identical state -> 0 packets
        val second = ctrl.buildDawButtonLedPackets(
            ccMap = ccMap,
            playing = true,
            recording = false,
            songLoop = true,
            clickOn = false,
            activeTrack = 2,
            partsOffMask = 0b0101,
            compareShowingA = true,
            cache = cache,
        )
        assertTrue(second.isEmpty())

        // Flip recording + compareShowingA -> only 2 packets emitted
        val third = ctrl.buildDawButtonLedPackets(
            ccMap = ccMap,
            playing = true,
            recording = true,
            songLoop = true,
            clickOn = false,
            activeTrack = 2,
            partsOffMask = 0b0101,
            compareShowingA = false,
            cache = cache,
        )
        assertEquals(2, third.size)
        assertArrayEquals(byteArrayOf(0xBF.toByte(), ccMap.recordCc.toByte(), 127), third[0])
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 45, 32), third[1])
    }
}
