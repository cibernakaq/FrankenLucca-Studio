// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Live audio input tests against the native ARM64 FrankenLucca core (float32 ring, Oboe input, resampling).
package com.quixotic7.remotefm1.firmware

import android.Manifest
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.CoresTest
import com.quixotic7.remotefm1.RfmEngine
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class AudioInTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val r = JSONObject()
    private var name = ""

    @Before fun scan() {
        RfmEngine.scan(ctx.applicationInfo.nativeLibraryDir)
    }

    @After fun done() = CoresTest.save(name, r)

    private fun tone(frames: Int, amp: Double = 0.5) = ShortArray(frames * 2) { k ->
        (amp * 32767 * sin((k / 2) * 2 * PI * 441 / 44100)).toInt().toShort()
    }

    @Test fun nativeCoreAcceptsLiveAndResampledInput() {
        name = "ain_native"
        RfmEngine().use { e ->
            assertNull(e.load("frankenlucca"))
            assertTrue(e.boot())
            e.setClock(RfmEngine.CLOCK_CALLER)
            e.audioInSet(true, 1234, 256)
            val t = tone(2205)
            repeat(5) {
                e.audioInPush(t)
                e.run(50)
            }
            var phase = 0.0
            repeat(20) {
                val buf = FloatArray(480) { (0.5 * sin(phase)).toFloat().also { phase += 2 * PI * 441 / 48000 } }
                e.audioInPushF32(buf, null, 480, 48000.0)
                e.run(10)
            }
            assertEquals(0, e.status().getJSONObject("audio_in").getInt("dropped_frames"))
            e.audioInSet(false, 0, 0)
            r.put("pass", true)
        }
    }

    @Test fun oboeInputFeedsTheRing() {
        name = "ain_oboe"
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(ctx.packageName, Manifest.permission.RECORD_AUDIO)
        RfmEngine().use { e ->
            assertNull(e.load("frankenlucca"))
            assertTrue(e.boot())
            e.setClock(RfmEngine.CLOCK_CALLER)
            e.audioInSet(true, 2000, 512)
            val err = e.inputStart(0)
            assumeTrue("no input on this device: $err", err == null)
            try {
                SystemClock.sleep(600)
                val s = e.status().getJSONObject("audio_in")
                r.put("input", s)
                assertEquals(1, s.getInt("open"))
                assertTrue("callbacks ${s.getInt("callbacks")}", s.getInt("callbacks") > 0)
                e.run(200)
                r.put("latency_ms", e.inputLatencyMs())
            } finally {
                e.inputStop()
            }
            assertEquals(0, e.status().getJSONObject("audio_in").getInt("open"))
            r.put("pass", true)
        }
    }
}
