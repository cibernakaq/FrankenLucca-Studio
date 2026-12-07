// SPDX-License-Identifier: Apache-2.0
package com.quixotic7.remotefm1.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class HexagonQnnRunnerTest {

    @Test
    fun generatesFiniteBoundedOutputsAndValidMetadataWithoutAndroidContext() {
        val runner = HexagonQnnRunner()
        val initTag = runner.initialize(null)
        assertEquals(HexagonQnnRunner.TAG_LOCAL_Q8, initTag)

        val validTags = setOf(
            HexagonQnnRunner.TAG_HEXAGON_NPU,
            HexagonQnnRunner.TAG_LITERT,
            HexagonQnnRunner.TAG_LOCAL_Q8,
        )

        for (modelId in 0..7) {
            val res = runner.generateNeuralWavetable32(
                modelId = modelId,
                morph = 50,
                drive = 45,
                latent4 = floatArrayOf(0.3f, -0.4f, 0.7f, -0.1f),
                seed = 7,
            )
            assertEquals(32, res.nodes32.size)
            assertEquals(24, res.modalAmps24.size)
            assertEquals(24, res.modalDecays24.size)
            assertTrue("inferenceUs must be >= 1", res.inferenceUs >= 1L)
            assertTrue("Unexpected accelerator tag: ${res.acceleratorTag}", res.acceleratorTag in validTags)

            assertTrue(
                "All nodes32 must be finite in [-1, 1] for model $modelId",
                res.nodes32.all { it.isFinite() && it in -1f..1f },
            )
            assertTrue(
                "All modalAmps24 must be finite in [0, 1] for model $modelId",
                res.modalAmps24.all { it.isFinite() && it in 0f..1f },
            )
            assertTrue(
                "All modalDecays24 must be finite in [0.05, 1] for model $modelId",
                res.modalDecays24.all { it.isFinite() && it in 0.05f..1f },
            )
            assertTrue(
                "Expected non-silent wavetable for model $modelId",
                res.nodes32.any { abs(it) > 0.05f },
            )
        }
        runner.close()
    }

    @Test
    fun sanitizesNonFiniteAndOutOfRangeInputs() {
        val runner = HexagonQnnRunner()
        val res = runner.generateNeuralWavetable32(
            modelId = -99,
            morph = 999,
            drive = -50,
            latent4 = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY),
            seed = Int.MIN_VALUE,
        )
        assertEquals(32, res.nodes32.size)
        assertEquals(24, res.modalAmps24.size)
        assertEquals(24, res.modalDecays24.size)
        assertTrue(res.nodes32.all { it.isFinite() && it in -1f..1f })
        assertTrue(res.modalAmps24.all { it.isFinite() && it in 0f..1f })
        assertTrue(res.modalDecays24.all { it.isFinite() && it in 0.05f..1f })
        runner.close()
    }

    @Test
    fun producesDeterministicAndDistinctTimbresAcrossStylesAndMorphs() {
        val runner = HexagonQnnRunner()
        val latent = floatArrayOf(0.2f, 0.6f, -0.35f, 0.15f)

        val a1 = runner.generateNeuralWavetable32(0, 25, 30, latent, seed = 42)
        val a2 = runner.generateNeuralWavetable32(0, 25, 30, latent, seed = 42)
        assertArrayEquals(a1.nodes32, a2.nodes32, 1e-6f)
        assertArrayEquals(a1.modalAmps24, a2.modalAmps24, 1e-6f)
        assertArrayEquals(a1.modalDecays24, a2.modalDecays24, 1e-6f)

        // Distinct styles must produce clearly different timbres
        val waveforms = (0..7).map { style ->
            runner.generateNeuralWavetable32(style, 60, 40, latent, seed = 5).nodes32
        }
        for (i in waveforms.indices) {
            for (j in i + 1 until waveforms.size) {
                val l1Diff = waveforms[i].indices.sumOf { k -> abs(waveforms[i][k] - waveforms[j][k]).toDouble() }
                assertTrue("Styles $i and $j should produce distinct wavetables (diff=$l1Diff)", l1Diff > 0.5)
            }
        }

        // Sweeping morph must meaningfully transform wavetable shape
        val m0 = runner.generateNeuralWavetable32(1, 0, 40, latent, seed = 5)
        val m100 = runner.generateNeuralWavetable32(1, 100, 40, latent, seed = 5)
        val morphDiff = m0.nodes32.indices.sumOf { k -> abs(m0.nodes32[k] - m100.nodes32[k]).toDouble() }
        assertTrue("Morph 0 vs 100 must yield distinct timbres (diff=$morphDiff)", morphDiff > 0.5)
        runner.close()
    }

    @Test
    fun validatesBundledTfliteAssetHeaderAndRejectsCorruptBuffers() {
        val candidatePaths = listOf(
            File("src/main/assets/${HexagonQnnRunner.MODEL_ASSET_NAME}"),
            File("app/src/main/assets/${HexagonQnnRunner.MODEL_ASSET_NAME}"),
        )
        val assetFile = candidatePaths.firstOrNull { it.isFile }
            ?: error("Missing bundled asset ${HexagonQnnRunner.MODEL_ASSET_NAME}")

        val bytes = assetFile.readBytes()
        assertTrue("Expected valid TFL3 FlatBuffer header", HexagonQnnRunner.validateModelHeader(bytes))
        val checksum = HexagonQnnRunner.computeChecksumHex(bytes)
        assertEquals(64, checksum.length)

        assertFalse(HexagonQnnRunner.validateModelHeader(byteArrayOf()))
        assertFalse(HexagonQnnRunner.validateModelHeader(ByteArray(64) { 0x12 }))
    }

    @Test
    fun supportsConcurrentInferenceAndAsyncNeuralWtStream() {
        val runner = HexagonQnnRunner()
        val threads = 4
        val pool = Executors.newFixedThreadPool(threads)
        val errors = Collections.synchronizedList(mutableListOf<Throwable>())
        val latch = CountDownLatch(threads * 10)

        for (t in 0 until threads) {
            pool.submit {
                for (iter in 0 until 10) {
                    try {
                        val res = runner.generateNeuralWavetable32(
                            modelId = (t + iter) and 7,
                            morph = (iter * 11) % 101,
                            drive = 50,
                            latent4 = floatArrayOf(0.1f * t, -0.2f, 0.3f, 0.05f * iter),
                            seed = iter + 1,
                        )
                        assertEquals(32, res.nodes32.size)
                        assertTrue(res.nodes32.all { it.isFinite() && it in -1f..1f })
                    } catch (e: Throwable) {
                        errors.add(e)
                    } finally {
                        latch.countDown()
                    }
                }
            }
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        pool.shutdownNow()
        assertTrue("Concurrent runner errors: $errors", errors.isEmpty())

        // Async stream via HexagonAiCompanion.startNeuralWtStream
        val frames = Collections.synchronizedList(mutableListOf<NeuralWtResult>())
        runBlocking {
            val doneLatch = CountDownLatch(3)
            val job = HexagonAiCompanion.startNeuralWtStream(
                scope = this,
                runner = runner,
                intervalMs = 20L,
                paramsProvider = { idx ->
                    NeuralWtRequest(
                        modelId = idx and 7,
                        morph = (idx * 25) % 101,
                        drive = 40,
                        latent4 = floatArrayOf(0.25f, -0.15f, 0.35f, 0.1f),
                        seed = idx + 1,
                    )
                },
                onFrame = { res ->
                    frames.add(res)
                    doneLatch.countDown()
                },
            )
            assertTrue("Expected at least 3 streamed frames", doneLatch.await(5, TimeUnit.SECONDS))
            job.cancel()
            job.join()
        }

        assertTrue(frames.size >= 3)
        for (f in frames) {
            assertEquals(32, f.nodes32.size)
            assertTrue(f.nodes32.all { it.isFinite() && it in -1f..1f })
            assertTrue(f.modalAmps24.all { it.isFinite() && it in 0f..1f })
            assertTrue(f.modalDecays24.all { it.isFinite() && it in 0.05f..1f })
        }

        // Real detectCapabilities() probe must also execute safely on JVM without crashing
        val caps = HexagonAiCompanion.detectCapabilities()
        assertTrue(caps.backend in AiBackend.entries)
        runner.close()
    }
}
