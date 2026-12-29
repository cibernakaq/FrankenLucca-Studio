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

    @Test
    fun embeddedInt8ProbeAssetHasValidTfl3Header() {
        val asset = File("src/main/assets/forge/probe_int8.tflite")
        assertTrue("Missing embedded INT8 probe TFLite asset: ${asset.absolutePath}", asset.isFile)
        assertTrue("INT8 probe asset unexpectedly large: ${asset.length()} bytes", asset.length() < 4096L)
        assertTrue("Invalid TFL3 magic header", ForgeModelManifest.verifyTfl3File(asset))
    }

    @Test
    fun clipboardReportIncludesFp32SummaryAndNativeLogLines() {
        val rep = SiliconProbeReport(
            socLabel = "SM8850P (OPD2514 / qcom / QTI)",
            nativeLibDir = "/lib/arm64",
            modelUsed = "probe_int8.tflite",
            results = emptyList(),
            fp32Summary = "microflow_oneshot_v2.tflite — NPU:OFF | GPU:OK 1ms | CPU:OK 1ms",
            nativeLogLines = listOf("E/LiteRt: HTP skel version mismatch", "W/QNN: fallback disabled"),
        )
        val txt = rep.formatClipboardText()
        assertTrue(txt.contains("Model: probe_int8.tflite"))
        assertTrue(txt.contains("FP32: microflow_oneshot_v2.tflite — NPU:OFF | GPU:OK 1ms | CPU:OK 1ms"))
        assertTrue(txt.contains("NativeLog:"))
        assertTrue(txt.contains("HTP skel version mismatch"))
        assertTrue(txt.contains("W/QNN: fallback disabled"))
    }

    @Test
    fun formatThrowableChainUnwrapsNestedNativeCause() {
        val root = UnsatisfiedLinkError("dlopen failed: library \"libQnnHtp.so\" not found")
        val wrapped = IllegalStateException("Unable to load LiteRT model microflow_oneshot_v2.tflite", root)
        val formatted = formatThrowableChain(wrapped)
        assertTrue("Must contain wrapper: $formatted", formatted.contains("IllegalStateException"))
        assertTrue("Must unwrap root cause: $formatted", formatted.contains("libQnnHtp.so"))
    }

    @Test
    fun detectSiliconVendorClassifiesQualcommAndMediaTek() {
        assertEquals(SiliconVendor.QUALCOMM, detectSiliconVendor("SM8850P (OPD2514 / qcom)"))
        assertEquals(SiliconVendor.MEDIATEK, detectSiliconVendor("MT6991 (Dimensity 9400 / mediatek)"))
        assertEquals(SiliconVendor.UNKNOWN, detectSiliconVendor("Generic Emulator"))
    }

    @Test
    fun probeVendorRuntimeLibsAndClipboardIncludeDiagLines() {
        val tmpDir = kotlin.io.path.createTempDirectory("fl-libs-test").toFile()
        val fakeVendor = kotlin.io.path.createTempDirectory("fl-vendor-test").toFile()
        try {
            File(tmpDir, "libLiteRtDispatch_Qualcomm.so").writeBytes(ByteArray(4))
            File(tmpDir, "libLiteRt.so").writeBytes(ByteArray(4))
            File(fakeVendor, "libQnnHtp.so").writeBytes(ByteArray(4))
            val diag = probeVendorRuntimeLibs(tmpDir.absolutePath, listOf(fakeVendor))
            assertTrue("Missing app lib in $diag", diag.contains("libLiteRtDispatch_Qualcomm.so"))
            assertTrue("Missing vendor QNN lib in $diag", diag.contains("libQnnHtp.so"))

            val rep = SiliconProbeReport(
                socLabel = "SM8850P (OPD2514 / qcom)",
                nativeLibDir = tmpDir.absolutePath,
                modelUsed = "probe.tflite",
                results = emptyList(),
                preloadDiag = "LiteRtDispatch_Qualcomm=OK",
                vendorLibsDiag = diag,
            )
            val txt = rep.formatClipboardText()
            assertTrue(txt.contains("Preload: LiteRtDispatch_Qualcomm=OK"))
            assertTrue(txt.contains("Libs: $diag"))
        } finally {
            tmpDir.deleteRecursively()
            fakeVendor.deleteRecursively()
        }
    }

    @Test
    fun defaultDelegateOrderPrioritizesGpuOverOpportunisticNpu() {
        assertEquals(
            listOf(ForgeDelegate.GPU, ForgeDelegate.NPU, ForgeDelegate.CPU),
            DEFAULT_FORGE_DELEGATE_ORDER,
        )
    }

    @Test
    fun probeInvokesPostNpuCallbackBeforeGpuAndCpuRun() {
        val events = mutableListOf<String>()
        val fakeBackend = object : ForgeInferenceBackend {
            override fun openModel(modelFile: File, delegateOrder: List<ForgeDelegate>): ForgeModelHandle {
                val target = delegateOrder.first()
                events.add("open:${target.label}")
                if (target == ForgeDelegate.NPU) {
                    throw IllegalStateException("proprietary QNN runtime not bundled")
                }
                return object : ForgeModelHandle {
                    override val delegate: ForgeDelegate = target
                    override fun runTensor(input: FloatArray, step: Int, totalSteps: Int): FloatArray = input
                    override fun close() = Unit
                }
            }
        }
        val tmp = File.createTempFile("probe-order", ".tflite").apply { writeBytes(ByteArray(16)) }
        try {
            val rep = runSiliconAcceleratorProbe(
                backend = fakeBackend,
                modelFile = tmp,
                socLabel = "SM8850P",
                nativeLibDir = "/lib/arm64",
                onAfterNpuProbe = { events.add("after:NPU") },
            )
            assertEquals(listOf("open:NPU", "after:NPU", "open:GPU", "open:CPU"), events)
            assertTrue(rep.activeHardwareSummary().startsWith("GPU · "))

            val npuOk = rep.copy(
                results = listOf(SiliconDelegateProbe(ForgeDelegate.NPU, true, 10, 1, "active")) + rep.results.drop(1)
            )
            assertEquals("NPU · 1ms", npuOk.activeHardwareSummary())

            val cpuOnly = rep.copy(
                results = rep.results.map {
                    if (it.delegate == ForgeDelegate.GPU) it.copy(available = false) else it
                }
            )
            assertTrue(cpuOnly.activeHardwareSummary().startsWith("CPU · "))
        } finally {
            tmp.delete()
        }
    }
}
