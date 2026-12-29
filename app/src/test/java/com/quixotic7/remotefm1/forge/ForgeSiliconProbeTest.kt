// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1.forge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ForgeSiliconProbeTest {
    @Test
    fun probeReportsExactDelegateStatusWithoutMaskingFallback() {
        val fakeBackend = object : ForgeInferenceBackend {
            override fun openModel(modelFile: File, delegateOrder: List<ForgeDelegate>): ForgeModelHandle {
                val target = delegateOrder.first()
                if (target == ForgeDelegate.NPU) {
                    throw IllegalStateException("QNN HTP dispatch lib unavailable")
                }
                return object : ForgeModelHandle {
                    override val delegate: ForgeDelegate = target
                    override fun runTensor(input: FloatArray, step: Int, totalSteps: Int): FloatArray = input
                    override fun close() = Unit
                }
            }
        }
        val tmp = File.createTempFile("probe-unit", ".tflite").apply { writeBytes(ByteArray(16)) }
        try {
            val rep = runSiliconAcceleratorProbe(fakeBackend, tmp, "TestSoC", "/lib/arm64", inputSize = 16)
            assertEquals(3, rep.results.size)
            assertFalse(rep.results[0].available)
            assertEquals(ForgeDelegate.NPU, rep.results[0].delegate)
            assertTrue(rep.results[0].detail.contains("QNN HTP"))
            assertTrue(rep.results[1].available)
            assertEquals(ForgeDelegate.GPU, rep.results[1].delegate)
            assertTrue(rep.results[2].available)
            assertEquals(ForgeDelegate.CPU, rep.results[2].delegate)
            val txt = rep.formatClipboardText()
            assertTrue(txt.contains("SoC: TestSoC"))
            assertTrue(txt.contains("NPU: UNAVAILABLE"))
            assertTrue(txt.contains("GPU: OK"))
            assertTrue(txt.contains("CPU: OK"))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun embeddedProbeAssetHasValidTfl3Header() {
        val asset = File("src/main/assets/forge/probe_identity.tflite")
        assertTrue("Missing embedded probe TFLite asset: ${asset.absolutePath}", asset.isFile)
        assertTrue("Invalid TFL3 magic header", ForgeModelManifest.verifyTfl3File(asset))
    }
}
