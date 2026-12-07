// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.firmware

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.RfmEngine
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Device-side native JNI regression test ensuring the persistent silence bug
 * (`#67 NEURAL` + `VOC_EXT` without live mic + engine switch + flash reboot) can NEVER return.
 */
@RunWith(AndroidJUnit4::class)
class NativeAudioNonSilenceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sendSysEx(e: RfmEngine, bytes: ByteArray) {
        var sent = false
        for (attempt in 0 until 25) {
            if (e.sysexIn(bytes)) {
                sent = true
                break
            }
            SystemClock.sleep(4)
        }
        assertTrue("sysexIn queue stayed full", sent)
        e.renderOffline(frames = 2400, rate = 48000.0, buffer = 192)
    }

    private fun renderAndAssertAudible(e: RfmEngine, label: String, minRms: Double = 0.008): Double {
        e.key(7, true, 108)
        val pcm = e.renderOffline(frames = 12000, rate = 48000.0, buffer = 192)!!
        e.key(7, false, 0)
        e.renderOffline(frames = 2400, rate = 48000.0, buffer = 192)
        var sumSq = 0.0
        var nans = 0
        for (s in pcm) {
            if (!s.isFinite()) {
                nans++
            } else {
                sumSq += s.toDouble() * s.toDouble()
            }
        }
        assertEquals("$label emitted $nans non-finite samples", 0, nans)
        val rms = sqrt(sumSq / pcm.size)
        assertTrue("$label must NEVER be silent (rms=$rms < $minRms)", rms >= minRms)
        return rms
    }

    @Test
    fun neuralVocoderExtWithoutMicAndFlashRebootNeverSilenceAudio() {
        RfmEngine.scan(ctx.applicationInfo.nativeLibraryDir)
        val flashSize: Int
        val savedFlash: ByteArray

        RfmEngine().use { e ->
            assertNull(e.load("frankenlucca"))
            assertTrue(e.boot())
            e.renderOffline(frames = 48000, rate = 48000.0, buffer = 192)
            flashSize = e.flashSize
            assertTrue("Expected native flash image", flashSize > 0)

            // 1. Select #67 NEURAL and verify healthy baseline output
            sendSysEx(e, WorkstationSysEx.partSelect(0))
            sendSysEx(e, WorkstationSysEx.engineSet(WorkstationSysEx.NEURAL_ENGINE_ID))
            renderAndAssertAudible(e, "NEURAL baseline")

            // 2. Enable VOCODER EXT without starting Oboe mic input -> must safely pass dry signal
            sendSysEx(e, WorkstationSysEx.vocoderMicToggle(0, true))
            renderAndAssertAudible(e, "NEURAL + VOC_EXT (no mic)")

            // 3. Switch to #65 PULSAR, #53 SURGE, #56 VA PRO, and #0 ANALOG -> none may silence!
            for ((engId, name) in listOf(65 to "PULSAR", 53 to "SURGE", 56 to "VA_PRO", 0 to "ANALOG")) {
                sendSysEx(e, WorkstationSysEx.engineSet(engId))
                renderAndAssertAudible(e, "$name after VOC_EXT")
            }

            // 4. Push live audio input while VOC_EXT is active -> must stay audible and finite
            sendSysEx(e, WorkstationSysEx.vocoderMicToggle(0, true))
            val mod = FloatArray(1024) { idx -> (0.35 * sin(2.0 * PI * 220.0 * idx / 48000.0)).toFloat() }
            repeat(8) { e.audioInPushF32(mod, null, mod.size, 48000.0) }
            renderAndAssertAudible(e, "VOC_EXT with live pushF32", minRms = 0.003)

            savedFlash = ByteArray(flashSize)
            assertTrue(e.finalFlash(savedFlash))
        }

        // 5. Cold reboot from saved Flash (even if VOC_EXT was active at shutdown) -> must NEVER be silent
        RfmEngine().use { e2 ->
            assertNull(e2.load("frankenlucca"))
            assertTrue(e2.boot(savedFlash))
            e2.renderOffline(frames = 48000, rate = 48000.0, buffer = 192)
            renderAndAssertAudible(e2, "Cold Flash reboot after VOC_EXT")
        }
    }
}
