// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Lote4StudioDeckSysExTest {

    private fun frame(op: Int, vararg args: Int): ByteArray {
        val out = ByteArray(7 + args.size)
        out[0] = 0xF0.toByte()
        out[1] = 0x7D
        out[2] = 0x46
        out[3] = 0x4C
        out[4] = 0x63
        out[5] = (op and 0x7F).toByte()
        for (i in args.indices) out[6 + i] = (args[i] and 0x7F).toByte()
        out[out.lastIndex] = 0xF7.toByte()
        return out
    }

    private fun assertValidSysex(bytes: ByteArray, expectedOp: Int) {
        assertTrue("Too short: ${bytes.size}", bytes.size >= 8)
        assertEquals(0xF0.toByte(), bytes[0])
        assertEquals(0x7D.toByte(), bytes[1])
        assertEquals(0x46.toByte(), bytes[2])
        assertEquals(0x4C.toByte(), bytes[3])
        assertEquals(0x63.toByte(), bytes[4])
        assertEquals((expectedOp and 0x7F).toByte(), bytes[5])
        assertEquals(0xF7.toByte(), bytes.last())
        for (i in 1 until bytes.lastIndex) {
            val v = bytes[i].toInt() and 0xFF
            assertTrue("Byte $i ($v) must be 7-bit safe", v in 0..127)
        }
    }

    @Test
    fun op88PresetFxRoundTrip() {
        val get = WorkstationSysEx.presetFxGet()
        assertValidSysex(get, 88)
        assertArrayEquals(frame(88, 0), get)

        val set = WorkstationSysEx.presetFxSet(2)
        assertValidSysex(set, 88)
        assertArrayEquals(frame(88, 1, 2), set)

        val reply = parseWorkstationSysExReply(frame(88, 1, 0, 2)) as WorkstationSysExReply.PresetFxState
        assertTrue(reply.ok)
        assertEquals(2, reply.mode)

        val ui = FaceplateUi()
        ui.applyWorkstationReply(reply)
        assertEquals(2, ui.presetFxMode)
    }

    @Test
    fun op89VoxProV2RoundTrip() {
        val get = WorkstationSysEx.voxproGet(3)
        assertValidSysex(get, 89)
        assertArrayEquals(frame(89, 0, 3), get)

        val setField = WorkstationSysEx.voxproSetField(3, 6, 2)
        assertValidSysex(setField, 89)
        assertArrayEquals(frame(89, 1, 3, 6, 2), setField)

        val sync = WorkstationSysEx.voxproSyncPreset(3, 5)
        assertValidSysex(sync, 89)
        assertArrayEquals(frame(89, 2, 3, 5), sync)

        val replyBytes = frame(89, 1, 0, 3, 2, 4, 5, 1, 3, 99, 2, 80, 20, 70, 55, 40)
        val parsed = parseWorkstationSysExReply(replyBytes) as WorkstationSysExReply.VoxPro2State
        assertTrue(parsed.ok)
        assertEquals(3, parsed.state.trk)
        assertEquals(2, parsed.state.regMode)
        assertEquals(4, parsed.state.articType)
        assertEquals(5, parsed.state.diphthongId)
        assertEquals(1, parsed.state.melismaIn)
        assertEquals(3, parsed.state.melismaOut)
        assertEquals(99, parsed.state.melismaAmt)
        assertEquals(2, parsed.state.polyMode)
        assertEquals(80, parsed.state.stagePan)
        assertEquals(20, parsed.state.vibDelay)
        assertEquals(70, parsed.state.vibRate)
        assertEquals(55, parsed.state.vibDepth)
        assertEquals(40, parsed.state.humanize)

        val ui = FaceplateUi()
        ui.applyWorkstationReply(parsed)
        assertTrue(ui.voxpro2State.synced)
        assertEquals(2, ui.voxpro2State.polyMode)
    }

    @Test
    fun op90Hyper8V2RoundTrip() {
        val get = WorkstationSysEx.hyper8V2Get(1)
        assertValidSysex(get, 90)
        assertArrayEquals(frame(90, 0, 1), get)

        val dualFlt = WorkstationSysEx.hyper8V2SetDualFlt(1, 5, 90, 30, 40, 1, 80, 25, 12, 18, 3, 72)
        assertValidSysex(dualFlt, 90)
        assertArrayEquals(frame(90, 1, 1, 5, 90, 30, 40, 1, 80, 25, 12, 18, 3, 72), dualFlt)

        val grpEnv = WorkstationSysEx.hyper8V2SetGrpEnv(1, 2, 4, 10, 8, 50, 75, 40, -12, 3, 88)
        assertValidSysex(grpEnv, 90)
        assertArrayEquals(frame(90, 2, 1, 2, 4, 10, 8, 50, 75, 40, 52, 3, 88), grpEnv)

        val lfo = WorkstationSysEx.hyper8V2SetLfo(1, 1, 2, 60, -20, 4, 1, 15)
        assertValidSysex(lfo, 90)
        assertArrayEquals(frame(90, 3, 1, 1, 2, 60, 44, 4, 1, 15), lfo)

        val stepLfo = WorkstationSysEx.hyper8V2SetLfo3Steps(1, listOf(10, -10, 63, -64, 0, 20, -20, 30))
        assertValidSysex(stepLfo, 90)
        assertArrayEquals(frame(90, 3, 1, 3, 74, 54, 127, 0, 64, 84, 44, 94), stepLfo)

        val opExt = WorkstationSysEx.hyper8V2SetOpExt(1, 4, 72, -16, 45, 90)
        assertValidSysex(opExt, 90)
        assertArrayEquals(frame(90, 4, 1, 4, 72, 48, 45, 90), opExt)

        val sumReply = parseWorkstationSysExReply(
            frame(90, 0, 1, 96, 12, 48, 5, 90, 30, 40, 1, 80, 25, 12, 18, 3, 72)
        ) as WorkstationSysExReply.Hyper8V2State
        assertNotNull(sumReply.summary)
        val ui = FaceplateUi()
        ui.applyWorkstationReply(sumReply)
        assertEquals(5, ui.hyper8V2State.fltMode)
        assertEquals(1, ui.hyper8V2State.flt2Mode)
        assertEquals(3, ui.hyper8V2State.fltRoute)
        assertEquals(72, ui.hyper8V2State.fltMix)
    }

    @Test
    fun op91SmartMutateRoundTrip() {
        val get = WorkstationSysEx.smartMutateGet(2)
        assertValidSysex(get, 91)
        assertArrayEquals(frame(91, 0, 2), get)

        val set = WorkstationSysEx.smartMutateSet(2, 0xFF, 60, 5)
        assertValidSysex(set, 91)
        assertArrayEquals(frame(91, 1, 2, 0x7F, 1, 60, 5), set)

        val nowShort = WorkstationSysEx.smartMutateNow(2)
        assertValidSysex(nowShort, 91)
        assertArrayEquals(frame(91, 2, 2), nowShort)

        val nowFull = WorkstationSysEx.smartMutateNow(2, 0x95, 50, 3)
        assertValidSysex(nowFull, 91)
        assertArrayEquals(frame(91, 2, 2, 0x15, 1, 50, 3), nowFull)

        assertArrayEquals(frame(91, 3, 2), WorkstationSysEx.smartMutateUndo(2))
        assertArrayEquals(frame(91, 4, 2), WorkstationSysEx.smartMutateAbToggle(2))
        assertArrayEquals(frame(91, 5, 2), WorkstationSysEx.smartMutateRevert(2))

        val reply = parseWorkstationSysExReply(frame(91, 2, 0x15, 1, 50, 3, 4, 1, 1, 7)) as WorkstationSysExReply.SmartMutateState
        val ui = FaceplateUi()
        ui.applyWorkstationReply(reply)
        assertEquals(0x95, ui.smartMutate.groupMask)
        assertEquals(50, ui.smartMutate.intensityPct)
        assertEquals(3, ui.smartMutate.guardFlags)
        assertEquals(4, ui.smartMutate.undoCount)
        assertTrue(ui.smartMutate.abActive)
        assertTrue(ui.smartMutate.origValid)
        assertEquals(7, ui.smartMutate.mutateCount)
    }

    @Test
    fun op92LinearMidiRoundTrip() {
        assertArrayEquals(frame(92, 0), WorkstationSysEx.lmidGetStatus())
        assertArrayEquals(frame(92, 1, 1), WorkstationSysEx.lmidTransport(1))
        assertArrayEquals(frame(92, 2, 128 and 0x7F, 128 ushr 7), WorkstationSysEx.lmidSeekBar(128))
        assertArrayEquals(frame(92, 3, 1, 4, 0, 12, 0), WorkstationSysEx.lmidSetLoop(true, 4, 12))
        assertArrayEquals(frame(92, 4, 2, 0, 3, 1, 0, 24 - 5, 9), WorkstationSysEx.lmidSetRoute(2, 0, 3, true, false, -5, 9))
        assertArrayEquals(frame(92, 5, 2), WorkstationSysEx.lmidGetTrackInfo(2))
        assertArrayEquals(frame(92, 6, 0, 0x20, 0x02, 0, 0), WorkstationSysEx.lmidUploadBegin(288))
        assertArrayEquals(frame(92, 6, 2), WorkstationSysEx.lmidUploadCommit())
        assertArrayEquals(frame(92, 7, 1, 2, 0, 6, 0, 3, 2), WorkstationSysEx.lmidExtractAbToStep(1, 2, 6, 3, 2))
        assertArrayEquals(frame(92, 8), WorkstationSysEx.lmidUnload())

        val rawChunk = byteArrayOf(0x4D, 0x54, 0x68, 0x64, 0x80.toByte(), 0xFF.toByte(), 0x00, 0x06)
        val chunkFrame = WorkstationSysEx.lmidUploadChunk(130, rawChunk)
        assertValidSysex(chunkFrame, 92)
        assertEquals(6, chunkFrame[6].toInt())
        assertEquals(1, chunkFrame[7].toInt())
        assertEquals(130 and 0x7F, chunkFrame[8].toInt())
        assertEquals(130 ushr 7, chunkFrame[9].toInt())
        assertEquals(rawChunk.size, chunkFrame[10].toInt())

        // Decode status reply (sub 0)
        val statusReply = parseWorkstationSysExReply(
            frame(
                92, 0,
                1, 1, 1, 6, 1, 4, 4,
                480 and 0x7F, 480 ushr 7,
                3, 0, 32, 0, 2,
                1200 and 0x7F, 1200 ushr 7,
                2, 0, 10, 0,
                10, 1, 0, 0,
                0, 2, 0, 0,
            )
        ) as WorkstationSysExReply.LinearMidiStatus
        val ui = FaceplateUi()
        ui.applyWorkstationReply(statusReply)
        assertTrue(ui.linearMidi.loaded)
        assertEquals(1, ui.linearMidi.state)
        assertEquals(6, ui.linearMidi.numSources)
        assertTrue(ui.linearMidi.loopEnabled)
        assertEquals(480, ui.linearMidi.ppqn)
        assertEquals(3, ui.linearMidi.curBar)
        assertEquals(32, ui.linearMidi.totalBars)
        assertEquals(1200, ui.linearMidi.bpmX10)

        // Decode track info reply (sub 5)
        val infoReply = parseWorkstationSysExReply(
            frame(
                92, 5, 0, 2, 1, 0, 4, 0, 1, 24 + 7, 5, 11, 0, 5,
                50, 1, 0, 0,
                'B'.code, 'a'.code, 's'.code, 's'.code, 0,
            )
        ) as WorkstationSysExReply.LinearMidiTrackInfo
        ui.applyWorkstationReply(infoReply)
        assertEquals(1, ui.linearMidi.sources.size)
        assertEquals("Bass", ui.linearMidi.sources[0].name)
        assertEquals(7, ui.linearMidi.sources[0].transpose)
        assertTrue(ui.linearMidi.sources[0].solo)
        assertEquals(178L, ui.linearMidi.sources[0].noteCount)

        // Unload resets state
        val unloadReply = parseWorkstationSysExReply(frame(92, 8, 0)) as WorkstationSysExReply.LinearMidiUnloadAck
        ui.applyWorkstationReply(unloadReply)
        assertFalse(ui.linearMidi.loaded)
    }

    @Test
    fun op70ArpProCaptureAndUndo() {
        val cap = WorkstationSysEx.arpCaptureToStep(2, reps = 4, append = true)
        assertValidSysex(cap, 70)
        assertArrayEquals(frame(70, 2, 2, 4, 1), cap)

        val undo = WorkstationSysEx.arpUndoCapture(2)
        assertValidSysex(undo, 70)
        assertArrayEquals(frame(70, 3, 2), undo)

        val sl = 320
        val reply = parseWorkstationSysExReply(
            frame(70, 2, 15, 25, 10, 5, 16, 64, sl and 0x7F, sl ushr 7, 1)
        ) as WorkstationSysExReply.ArpProState
        val ui = FaceplateUi()
        ui.applyWorkstationReply(reply)
        assertEquals(64, ui.arpStepLastCap)
        assertEquals(320, ui.arpStepCurrentLen)
        assertTrue(ui.arpStepUndoValid)
        assertEquals(1024, ui.arpStepMaxLen)
    }
}
