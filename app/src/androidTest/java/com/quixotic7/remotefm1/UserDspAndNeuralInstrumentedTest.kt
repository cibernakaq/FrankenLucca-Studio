// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import androidx.test.ext.junit.runners.AndroidJUnit4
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
    }
}
