// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Zero-weight-bundle JVM unit tests for NPU Studio Forge (Wave 3.2).
package com.quixotic7.remotefm1.forge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class ForgeManifestAndRunnerTest {

    private class FakeBackend : ForgeInferenceBackend {
        val events = ArrayList<String>()
        override fun openModel(modelFile: File, delegateOrder: List<ForgeDelegate>): ForgeModelHandle {
            val tag = modelFile.nameWithoutExtension
            events.add("open:$tag")
            return object : ForgeModelHandle {
                override val delegate: ForgeDelegate = ForgeDelegate.NPU
                override fun runTensor(input: FloatArray, step: Int, totalSteps: Int): FloatArray {
                    events.add("run:$tag:$step/$totalSteps")
                    return FloatArray(input.size) { i -> (input[i] * 0.5f) + 0.1f * sin(i * 0.05f) }
                }
                override fun close() {
                    events.add("close:$tag")
                }
            }
        }
    }

    private val p5Json = """
        {
          "schemaVersion": 1,
          "packId": "test-p5-pack",
          "displayName": "Test P5 OneShot",
          "kind": "P5_ONESHOT",
          "licenseSpdx": "Apache-2.0",
          "licenseNotice": "Test only",
          "estimatedPeakRamMb": 680,
          "defaultSteps": 4,
          "sampleRate": 44100,
          "files": [{"role": "denoiser", "path": "p5_demo.tflite"}]
        }
    """.trimIndent()

    private val p6Json = """
        {
          "schemaVersion": 1,
          "packId": "test-p6-pack",
          "displayName": "Test P6 Singing",
          "kind": "P6_SINGING",
          "licenseSpdx": "MIT",
          "licenseNotice": "Test only",
          "estimatedPeakRamMb": 520,
          "defaultSteps": 3,
          "sampleRate": 44100,
          "files": [
            {"role": "acoustic", "path": "acoustic.tflite"},
            {"role": "vocoder", "path": "vocoder.tflite"}
          ]
        }
    """.trimIndent()

    @Test
    fun manifestValidatesTfl3TraversalStepsAndLicenseGate() {
        val m = ForgeModelManifest.parseJson(p5Json)
        assertEquals("test-p5-pack", m.packId)
        assertEquals(ForgeModelKind.P5_ONESHOT, m.kind)
        assertEquals(4, m.defaultSteps)

        val validTfl = byteArrayOf(0, 0, 0, 0, 'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte())
        val badTfl = byteArrayOf(0, 0, 0, 0, 'B'.code.toByte(), 'A'.code.toByte(), 'D'.code.toByte(), '0'.code.toByte())
        assertTrue(ForgeModelManifest.hasValidTfl3Magic(validTfl))
        assertFalse(ForgeModelManifest.hasValidTfl3Magic(badTfl))

        // Path traversal rejected
        try {
            ForgeModelManifest.validateRelativePath("../escape.tflite")
            fail("Expected traversal rejection")
        } catch (_: IllegalArgumentException) {}

        // Out-of-range steps rejected
        val badSteps = p5Json.replace("\"defaultSteps\": 4", "\"defaultSteps\": 12")
        try {
            ForgeModelManifest.parseJson(badSteps)
            fail("Expected steps range error")
        } catch (_: IllegalArgumentException) {}

        // Non-OSI weights blocked from APK assets
        val propAsset = p5Json.replace("Apache-2.0", "Proprietary-NC")
        try {
            ForgeModelManifest.parseJson(propAsset, isFromApkAssets = true)
            fail("Expected GPL-3.0 asset license rejection")
        } catch (_: IllegalArgumentException) {}
    }

    @Test
    fun deviceGuardHandlesThermalRamAndAutoPause() {
        val hot = ForgeDeviceGuard.evaluate(estimatedPeakRamMb = 400, thermalStatus = ForgeDeviceGuard.THERMAL_SEVERE, availRamMb = 4096)
        assertFalse(hot.allowed)

        val lowRam = ForgeDeviceGuard.evaluate(estimatedPeakRamMb = 700, thermalStatus = 0, availRamMb = 900)
        assertFalse(lowRam.allowed)

        val okSmall = ForgeDeviceGuard.evaluate(estimatedPeakRamMb = 300, thermalStatus = 0, availRamMb = 2048)
        assertTrue(okSmall.allowed)
        assertFalse(okSmall.shouldPausePlayback)

        val okLarge = ForgeDeviceGuard.evaluate(estimatedPeakRamMb = 650, thermalStatus = 0, availRamMb = 2048)
        assertTrue(okLarge.allowed)
        assertTrue(okLarge.shouldPausePlayback)
    }

    @Test
    fun p5LoopAndCancellationAndP6SequentialCloseOrder() {
        val backend = FakeBackend()
        val runner = NpuForgeRunner(backend)
        val tmpDir = File("build/tmp_forge_test")
        val p5 = ForgeModelManifest.parseJson(p5Json)
        val res5 = runner.runP5OneShot(p5, tmpDir, FloatArray(16) { 0.5f }, steps = 4)
        assertEquals(4, res5.stepsExecuted)
        assertEquals(ForgeDelegate.NPU, res5.delegateUsed)

        // Cancellation
        val cancel = AtomicBoolean(true)
        try {
            runner.runP5OneShot(p5, tmpDir, FloatArray(16), steps = 4, cancelFlag = cancel)
            fail("Expected InterruptedException")
        } catch (_: InterruptedException) {}

        // P6 must CLOSE acoustic BEFORE OPENING vocoder
        backend.events.clear()
        val p6 = ForgeModelManifest.parseJson(p6Json)
        val res6 = runner.runP6Singing(p6, tmpDir, FloatArray(16) { 0.3f }, steps = 3)
        assertEquals(3, res6.stepsExecuted)
        val closeAcousticIdx = backend.events.indexOf("close:acoustic")
        val openVocoderIdx = backend.events.indexOf("open:vocoder")
        assertTrue("Expected acoustic closed before vocoder opened: ${backend.events}",
            closeAcousticIdx >= 0 && openVocoderIdx > closeAcousticIdx)
    }

    @Test
    fun wavExporterProducesValidRiffSmplNormalizedAndClamped() {
        val pcm = FloatArray(4096) { i -> 0.4f * sin(i * 0.05f) }
        val wav = ForgeWavExporter.encodePcm16Wav(pcm, channels = 1, sampleRate = 44100, rootMidiNote = 64)
        assertTrue(wav.size <= ForgeWavExporter.MAX_WAV_BYTES)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("smpl", String(wav, 36, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 104, 4, Charsets.US_ASCII))

        val bb = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(64, bb.getInt(44 + 12)) // unity MIDI note
        var maxAbs = 0
        for (i in 0 until 4096) {
            val s = abs(bb.getShort(112 + i * 2).toInt())
            if (s > maxAbs) maxAbs = s
        }
        val expected = (10.0.pow(ForgeWavExporter.TARGET_PEAK_DBFS / 20.0) * 32767.0).toInt()
        assertTrue("Peak $maxAbs should be near $expected", abs(maxAbs - expected) <= 4)

        // Clamp test: > 2 MiB float input
        val huge = FloatArray(1_500_000) { 0.25f }
        val clamped = ForgeWavExporter.encodePcm16Wav(huge, channels = 1, sampleRate = 44100)
        assertTrue(clamped.size <= ForgeWavExporter.MAX_WAV_BYTES)

        // SysEx ED_CRV op 94 sub 54 payload
        val syx = ForgeWavExporter.buildAutoLoadSysexPayload(ForgeLoadTarget.SLICE, 2, "forge_demo.wav")
        assertEquals(94, syx[0].toInt() and 0xFF)
        assertEquals(54, syx[1].toInt() and 0xFF)
        assertEquals(2, syx[2].toInt() and 0xFF)
        assertEquals(2, syx[3].toInt() and 0xFF)
        assertEquals("forge_demo.wav", String(syx, 4, syx.size - 4, Charsets.US_ASCII))
    }

    @Test
    fun schemaV2MultiTensorFlowAndG2pEncodingWork() {
        val v2Json = """
            {
              "schemaVersion": 2,
              "packId": "test-p5-v2",
              "displayName": "Flow V2",
              "kind": "P5_ONESHOT",
              "licenseSpdx": "Apache-2.0",
              "licenseNotice": "Test",
              "estimatedPeakRamMb": 400,
              "defaultSteps": 4,
              "sampleRate": 44100,
              "files": [{"role": "denoiser", "path": "flow.tflite"}],
              "inputContract": {
                "latentIndex": 0,
                "timestepIndex": 1,
                "conditioningIndex": 2,
                "latentSize": 64,
                "conditioningDim": 16,
                "odeSolver": "rectified_flow_euler"
              }
            }
        """.trimIndent()
        val m = ForgeModelManifest.parseJson(v2Json)
        assertEquals(2, m.schemaVersion)
        assertEquals(1, m.inputContract.timestepIndex)
        assertEquals(2, m.inputContract.conditioningIndex)
        assertEquals(64, m.inputContract.latentSize)

        val seenTimesteps = ArrayList<Float>()
        var sawCond = false
        val multiBackend = object : ForgeInferenceBackend {
            override fun openModel(modelFile: File, delegateOrder: List<ForgeDelegate>): ForgeModelHandle =
                object : ForgeModelHandle {
                    override val delegate: ForgeDelegate = ForgeDelegate.NPU
                    override fun runTensor(input: FloatArray, step: Int, totalSteps: Int): FloatArray =
                        FloatArray(input.size) { 0.1f }
                    override fun runMultiTensor(inputs: Map<Int, FloatArray>, step: Int, totalSteps: Int): FloatArray {
                        inputs[1]?.firstOrNull()?.let { seenTimesteps.add(it) }
                        if ((inputs[2]?.size ?: 0) == 16) sawCond = true
                        return FloatArray(inputs[0]?.size ?: 0) { 0.25f }
                    }
                    override fun close() {}
                }
        }
        val runner = NpuForgeRunner(multiBackend)
        val res = runner.runP5OneShotPrompt(
            m, File("build/tmp_forge_test"),
            ForgeOneShotRequest(prompt = "bright glass bell", seed = 42L, steps = 4),
        )
        assertEquals(4, res.stepsExecuted)
        assertEquals(4, seenTimesteps.size)
        assertTrue("Expected conditioning tensor bound", sawCond)
        assertEquals(0.0f, seenTimesteps[0], 1e-4f)
        assertEquals(0.75f, seenTimesteps[3], 1e-4f)

        // Deterministic Box-Muller seed check
        val g1 = ForgeG2pEncoder.sampleGaussianLatent(64, 99L)
        val g2 = ForgeG2pEncoder.sampleGaussianLatent(64, 99L)
        assertTrue(g1.contentEquals(g2))

        // EN/ES G2P + MIDI F0 vibrato check
        val sing = ForgeG2pEncoder.encode(ForgeSingingRequest(lyrics = "hola mundo", baseMidiNote = 69, bpm = 120), targetLen = 64)
        assertEquals(64, sing.phonemeIds.size)
        assertEquals(64, sing.f0Hz.size)
        assertTrue("F0 should center near A4 (440 Hz)", sing.f0Hz.average() in 420.0..460.0)
    }
}
