// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ai.AiBackend
import com.quixotic7.remotefm1.ai.AiStyle
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PadScale
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class Wave2BV100Test {

    private fun assertValidSysex(bytes: ByteArray, expectedOp: Int) {
        assertTrue("Frame too short: ${bytes.size}", bytes.size >= 8)
        assertEquals(0xF0.toByte(), bytes[0])
        assertEquals(0x7D.toByte(), bytes[1])
        assertEquals(0x46.toByte(), bytes[2])
        assertEquals(0x4C.toByte(), bytes[3])
        assertEquals(0x63.toByte(), bytes[4])
        assertEquals(expectedOp.toByte(), bytes[5])
        assertEquals(0xF7.toByte(), bytes.last())
        for (i in 1 until bytes.lastIndex) {
            val v = bytes[i].toInt() and 0xFF
            assertTrue("Byte $i ($v) must be 7-bit", v in 0..127)
        }
    }

    @Test
    fun op119To124SysExFramingAndReplyDecodingMatchLockedSpec() {
        // 119: VITALIS Dual-Warp & Cubic
        val op119 = WorkstationSysEx.vitalisDualSet(trk = 2, warpBMode = 9, warpBAmt = 77, smoothCubic = true, chainOrder = 1)
        assertValidSysex(op119, 119)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 119, 1, 2, 9, 77, 1, 1, 0xF7.toByte()),
            op119,
        )
        val ui = FaceplateUi()
        val dec119 = parseWorkstationSysExReply(op119) as WorkstationSysExReply.VitalisDualState
        ui.applyWorkstationReply(dec119)
        assertEquals(9, ui.v100VitalisDual.warpBMode)
        assertEquals(77, ui.v100VitalisDual.warpBAmt)
        assertTrue(ui.v100VitalisDual.smoothCubic)
        assertEquals(1, ui.v100VitalisDual.chainOrder)

        // 120: LFO Chaos & PATH 2D
        val op120Node = WorkstationSysEx.lfoChaosSetNode(trk = 1, lfoIdx = 1, idx = 7, x = 82, y = 19)
        assertValidSysex(op120Node, 120)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 120, 1, 1, 1, 7, 82, 19, 0xF7.toByte()),
            op120Node,
        )
        val dec120 = parseWorkstationSysExReply(op120Node) as WorkstationSysExReply.LfoChaosState
        ui.applyWorkstationReply(dec120)
        assertEquals(82, ui.v100LfoPaths[1].nodesX[7])
        assertEquals(19, ui.v100LfoPaths[1].nodesY[7])

        val op120Rate = WorkstationSysEx.lfoChaosSetRate(trk = 0, lfoIdx = 0, rate = 66)
        assertValidSysex(op120Rate, 120)
        ui.applyWorkstationReply(parseWorkstationSysExReply(op120Rate)!!)
        assertEquals(66, ui.v100LfoPaths[0].rate)

        // 121: DRAW FLT 16-Band EQ
        val op121Band = WorkstationSysEx.drawFltSetBand(trk = 0, band = 5, gainP50 = 84, q = 72)
        assertValidSysex(op121Band, 121)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 121, 1, 0, 5, 84, 72, 0xF7.toByte()),
            op121Band,
        )
        ui.applyWorkstationReply(parseWorkstationSysExReply(op121Band)!!)
        assertEquals(84, ui.v100DrawFlt.bandsP50[5])
        assertEquals(72, ui.v100DrawFlt.q)

        val op121All = WorkstationSysEx.drawFltSetAll16(trk = 0, gainsP50 = IntArray(16) { 30 + it }, q = 60, on = true)
        assertValidSysex(op121All, 121)
        ui.applyWorkstationReply(parseWorkstationSysExReply(op121All)!!)
        assertTrue(ui.v100DrawFlt.enabled)
        assertEquals(45, ui.v100DrawFlt.bandsP50[15])

        // 122: MB-SPLT + CONVL + NN-TUBE/NN-TAPE
        val op122 = WorkstationSysEx.mbNeuralSet(
            trk = 0, spltMode = 2, spltFreq = 64, loByp = true,
            convlIr = 4, convlDamp = 42, nnModel = 2, nnDrive = 75, nnBias = 58,
        )
        assertValidSysex(op122, 122)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 122, 1, 0, 2, 64, 1, 4, 42, 2, 75, 58, 0xF7.toByte()),
            op122,
        )
        ui.applyWorkstationReply(parseWorkstationSysExReply(op122)!!)
        assertEquals(2, ui.v100MbNeural.spltMode)
        assertEquals(64, ui.v100MbNeural.spltFreq)
        assertTrue(ui.v100MbNeural.loByp)
        assertEquals(4, ui.v100MbNeural.convlIr)
        assertEquals(2, ui.v100MbNeural.nnModel)
        assertEquals(75, ui.v100MbNeural.nnDrive)

        // 123: SCENE MATRIX 8x4
        val op123Scene = WorkstationSysEx.sceneLaunch(2)
        assertValidSysex(op123Scene, 123)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 123, 1, 2, 0, 0, 0xF7.toByte()),
            op123Scene,
        )
        ui.applyWorkstationReply(parseWorkstationSysExReply(op123Scene)!!)
        assertEquals(2, ui.v100SceneMatrix.activeScene)
        assertEquals(List(8) { 2 }, ui.v100SceneMatrix.activeClips)

        val op123Assign = WorkstationSysEx.clipAssignPattern(trk = 6, col = 1, patSlot = 12)
        assertValidSysex(op123Assign, 123)
        ui.applyWorkstationReply(parseWorkstationSysExReply(op123Assign)!!)
        assertEquals(12, ui.v100SceneMatrix.patternSlots[6 * 4 + 1])

        // 123 act=0 full 8-track snapshot
        val op123Snap = ByteArray(10 + 48 + 1).apply {
            this[0] = 0xF0.toByte(); this[1] = 0x7D; this[2] = 0x46; this[3] = 0x4C; this[4] = 0x63
            this[5] = 123; this[6] = 0; this[7] = 127; this[8] = 2 // act=0, activeScene=-1, quant=1BAR
            for (t in 0 until 8) {
                this[9 + t] = if (t == 5) 3 else 127
                this[9 + 8 + t] = 127
            }
            for (i in 0 until 32) this[9 + 16 + i] = i.toByte()
            this[lastIndex] = 0xF7.toByte()
        }
        val dec123Snap = parseWorkstationSysExReply(op123Snap) as WorkstationSysExReply.SceneMatrixState
        assertEquals(8, dec123Snap.trackCount)
        ui.applyWorkstationReply(dec123Snap)
        assertEquals(3, ui.v100SceneMatrix.activeClips[5])

        // 124: #63 USER DSP
        val op124Param = WorkstationSysEx.userDspSetParam(trk = 0, paramIdx = 3, val0127 = 99, mode = 1)
        assertValidSysex(op124Param, 124)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 124, 1, 0, 3, 99, 1, 0xF7.toByte()),
            op124Param,
        )
        ui.applyWorkstationReply(parseWorkstationSysExReply(op124Param)!!)
        assertEquals(99, ui.v100UserDsp.params[3])
        assertEquals(1, ui.v100UserDsp.mode)

        val op124Bypass = WorkstationSysEx.userDspSetBypass(trk = 0, bypass = true, mode = 0)
        assertValidSysex(op124Bypass, 124)
        ui.applyWorkstationReply(parseWorkstationSysExReply(op124Bypass)!!)
        assertTrue(ui.v100UserDsp.bypass)
        assertEquals(0, ui.v100UserDsp.mode)
    }

    @Test
    fun hexagonAiCompanionDetectsCapabilitiesAndGeneratesScaleQuantizedPatterns() {
        val snapCap = HexagonAiCompanion.detectCapabilities(
            socModelOverride = "SM8850",
            classExists = { it.contains("CompiledModel") || it.contains("QnnDelegate") },
        )
        assertTrue(snapCap.hasHexagonNpu)
        assertTrue(snapCap.hasLiteRt)
        assertTrue(snapCap.hasQnnDelegate)
        assertEquals(AiBackend.LITERT_QNN_HTP, snapCap.backend)

        val fallbackCap = HexagonAiCompanion.detectCapabilities(
            socModelOverride = "GENERIC_ARM64",
            classExists = { false },
        )
        assertFalse(fallbackCap.hasHexagonNpu)
        assertEquals(AiBackend.LOCAL_MARKOV_LSTM, fallbackCap.backend)

        // Verify all 5 styles and scale quantization across D Dorian (root = 2)
        val root = 2
        val scale = PadScale.DORIAN
        val allowedPitchClasses = scale.intervals.map { (root + it) % 12 }.toSet()

        for (style in AiStyle.entries) {
            val pat = HexagonAiCompanion.generatePattern(
                style = style,
                scale = scale,
                rootNote = root,
                density = 75,
                seed = 3,
                capabilities = fallbackCap,
            )
            assertTrue("Expected Bass T2 events for $style", pat.eventsForTrack(1).isNotEmpty())
            assertTrue("Expected Chord T3 events for $style", pat.eventsForTrack(2).isNotEmpty())
            assertTrue("Expected Drum T4 events for $style", pat.eventsForTrack(3).isNotEmpty())

            for (ev in pat.eventsForTrack(1) + pat.eventsForTrack(2)) {
                for (note in ev.notes) {
                    assertTrue("Note $note outside D Dorian", (note % 12) in allowedPitchClasses)
                }
            }

            // Step 0 always produces valid 3-byte MIDI NoteOn/Off frames
            val ons = pat.midiMessagesForStep(0, noteOn = true)
            val offs = pat.midiMessagesForStep(0, noteOn = false)
            assertTrue(ons.isNotEmpty())
            assertEquals(ons.size, offs.size)
            for (m in ons) {
                assertEquals(3, m.size)
                assertEquals(0x90, m[0].toInt() and 0xF0)
            }
        }

        // Different seeds yield distinct variations
        val p1 = HexagonAiCompanion.generatePattern(AiStyle.TECHNO, PadScale.MINOR, seed = 1, capabilities = fallbackCap)
        val p2 = HexagonAiCompanion.generatePattern(AiStyle.TECHNO, PadScale.MINOR, seed = 9, capabilities = fallbackCap)
        assertNotEquals(p1.events, p2.events)
    }

    @Test
    fun hexagonAiSynthesizesNeuralTimbreLatentProfileAndSysEx() {
        val caps = HexagonAiCompanion.detectCapabilities(
            socModelOverride = "SM8850",
            classExists = { it.contains("CompiledModel") || it.contains("QnnDelegate") },
        )
        for (style in AiStyle.entries) {
            val prof = HexagonAiCompanion.synthesizeTimbreLatentProfile(style, PadScale.MINOR, rootNote = 2, density = 72, seed = 4, capabilities = caps)
            assertEquals(8, prof.latent8.size)
            assertTrue(prof.latent8.all { it in 0..127 })
            assertTrue(prof.nnModel in 0..2)
            assertTrue(prof.nnDrive in 0..100)
            assertTrue(prof.nnBias in 0..100)

            val frame = WorkstationSysEx.neuralTimbreLatent(
                trk = 0,
                styleId = style.ordinal,
                nnModel = prof.nnModel,
                nnDrive = prof.nnDrive,
                nnBias = prof.nnBias,
                harmonicTilt = prof.harmonicTilt,
                formantShift = prof.formantShift,
                brightness = prof.brightness,
                warmth = prof.warmth,
                latent8 = prof.latent8,
            )
            assertValidSysex(frame, 122)
            val ui = FaceplateUi()
            val reply = parseWorkstationSysExReply(frame) as WorkstationSysExReply.NeuralTimbreState
            ui.applyWorkstationReply(reply)
            assertEquals(prof.nnDrive, ui.v100MbNeural.nnDrive)
            assertEquals(1, ui.neuralLatentSyncSeq)
        }
        assertEquals("RAVE-AI", frankenLuccaEngineById(resolveFrankenLuccaEngineAlias(WorkstationSysEx.NEURAL_ENGINE_ID))?.name)
    }

    @Test
    fun userDspWasmAbiValidatorAcceptsDemoAndRejectsInvalidBinaries() {
        val demoWasm = UserDspNative.buildDemoSineWasm()
        val report = UserDspNative.validateWasmAbi(demoWasm)
        assertTrue("Expected demo_sine.wasm to pass ABI check: ${report.errors}", report.ok)
        assertTrue(report.memoryExported)
        assertTrue("fl_dsp_init" in report.exports)
        assertTrue("fl_dsp_set_param" in report.exports)
        assertTrue("fl_dsp_process" in report.exports)
        assertTrue(report.hash7 in 0..127)

        // Reject invalid magic
        val badMagic = UserDspNative.validateWasmAbi(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        assertFalse(badMagic.ok)

        // Reject empty module without exports
        val emptyMod = UserDspNative.validateWasmAbi(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))
        assertFalse(emptyMod.ok)
        assertFalse(emptyMod.memoryExported)

        // Directory management helper
        val tmpDir = Files.createTempDirectory("rfm_dsp_test").toFile()
        try {
            val saved = UserDspNative.ensureDemoWasm(tmpDir)
            assertTrue(saved.isFile)
            val listed = UserDspNative.listUserWasmFiles(tmpDir)
            assertEquals(1, listed.size)
            assertEquals("demo_sine.wasm", listed[0].name)
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
