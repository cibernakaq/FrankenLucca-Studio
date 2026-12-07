// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quixotic7.remotefm1.ai.HexagonQnnRunner
import com.quixotic7.remotefm1.dsp.UserDspNative
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class UserDspAndNeuralInstrumentedTest {

    @Test
    fun userDspDemoSineExecutesInWasm3AndRejectsMalformed() {
        val wasm = UserDspNative.buildDemoSineWasm()
        val res = UserDspNative.validateAndTestNative(wasm, 0.5f, 0.9f)
        assertTrue("Expected wasm3 execution ok: $res", res.optBoolean("ok"))
        assertFalse(res.optBoolean("trapped"))
        assertTrue("Expected audible RMS from demo_sine: $res", res.optDouble("rms", 0.0) > 0.05)

        val bad = UserDspNative.validateAndTestNative(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 1, 0, 0, 0), 0.5f, 0.5f)
        assertFalse(bad.optBoolean("ok"))
    }

    @Test
    fun rtNeuralInsertProcessesTubeAndTapeWithoutNaN() {
        val n = 128
        val left = FloatArray(n) { i -> 0.6f * sin(i * 0.15f) }
        val right = FloatArray(n) { i -> 0.6f * sin(i * 0.15f) }
        UserDspNative.neuralProcessBlockNative(model = 1, drive01 = 0.7f, bias01 = 0.55f, left = left, right = right)
        assertTrue(left.all { it.isFinite() })
        assertTrue(right.all { it.isFinite() })
        assertTrue(left.any { kotlin.math.abs(it) > 0.01f })

        UserDspNative.neuralProcessBlockNative(model = 2, drive01 = 0.8f, bias01 = 0.50f, left = left, right = right)
        assertTrue(left.all { it.isFinite() })
        assertTrue(right.all { it.isFinite() })

        for (modelId in 3..4) {
            UserDspNative.neuralProcessBlockNative(model = modelId, drive01 = 0.75f, bias01 = 0.52f, left = left, right = right)
            assertTrue(left.all { it.isFinite() })
            assertTrue(right.all { it.isFinite() })
        }
    }

    @Test
    fun hexagonQnnRunnerInitializesTfliteAssetAndGeneratesBoundedWt32() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val tag = HexagonQnnRunner.shared.initialize(ctx)
        assertTrue("Unexpected backend tag: $tag", tag.isNotBlank())
        assertTrue(HexagonQnnRunner.shared.loadedModelChecksumHex?.length == 64)

        val out = HexagonQnnRunner.shared.generateNeuralWavetable32(
            modelId = 0,
            morph = 60,
            drive = 45,
            latent4 = floatArrayOf(0.3f, -0.2f, 0.4f, 0.1f),
            seed = 7,
        )
        assertTrue(out.nodes32.size == 32)
        assertTrue(out.nodes32.all { it.isFinite() && it in -1f..1f })
        assertTrue(out.nodes32.any { kotlin.math.abs(it) > 0.05f })
        assertTrue(out.modalAmps24.size == 24 && out.modalAmps24.all { it.isFinite() && it in 0f..1f })
        assertTrue(out.modalDecays24.size == 24 && out.modalDecays24.all { it.isFinite() && it in 0.05f..1f })
    }
}
