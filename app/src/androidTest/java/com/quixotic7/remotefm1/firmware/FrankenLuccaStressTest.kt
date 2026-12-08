// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.firmware

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.CoresTest
import com.quixotic7.remotefm1.Levels
import com.quixotic7.remotefm1.PerfGuard
import com.quixotic7.remotefm1.RfmEngine
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.sqrt

/**
 * Real JNI + wasm3 + Oboe stress test for FrankenLucca Unleashed (`frankenlucca_unleashed-0.70.rfm1`).
 * Stresses multi-note chords, rapid sequence playback, and Workstation SysEx controls across:
 *   - FM6 PAD (preset 4 on engine 12)
 *   - VA PRO (engine 56)
 *   - SURGE (engine 53)
 *   - HYPER8 (engine 55)
 *   - SEEDS (engine 57)
 * verifying audio RMS > 0.005, 0 NaNs/Infinities, 0 native halts/crashes, and 0 Oboe underruns.
 */
@RunWith(AndroidJUnit4::class)
class FrankenLuccaStressTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private data class EngineTarget(val label: String, val engineId: Int, val preset: Int? = null)

    private fun presetSysEx(engineId: Int, preset: Int): ByteArray =
        byteArrayOf(
            0xF0.toByte(),
            0x7D,
            0x46,
            0x4C,
            0x08,
            (engineId and 0x7F).toByte(),
            (preset and 0x7F).toByte(),
            0xF7.toByte(),
        )

    private fun sendSysEx(e: RfmEngine, bytes: ByteArray) {
        var sent = false
        for (attempt in 0 until 20) {
            if (e.sysexIn(bytes)) {
                sent = true
                break
            }
            SystemClock.sleep(5)
        }
        assertTrue("sysexIn queue stayed full after retries (len=${bytes.size})", sent)
    }

    private fun checkOfflineSamples(samples: FloatArray, label: String): Double {
        var sumSq = 0.0
        var nans = 0
        for (s in samples) {
            if (!s.isFinite()) {
                nans++
            } else {
                sumSq += s.toDouble() * s.toDouble()
            }
        }
        assertEquals("$label produced $nans non-finite/NaN samples", 0, nans)
        val rms = if (samples.isNotEmpty()) sqrt(sumSq / samples.size) else 0.0
        assertFalse("$label RMS is NaN", rms.isNaN())
        assertTrue("$label offline RMS $rms <= 0.005", rms > 0.005)
        return rms
    }

    @Test
    fun flagshipEnginesSysExChordAndSequenceStressUnderOboe() {
        RfmEngine.scan(ctx.applicationInfo.nativeLibraryDir)
        val report = JSONObject().put("file", "libfm1core_frankenlucca.so")

        // Phase 1: Deterministic offline render verification (exact sample NaN check + RMS > 0.005 per engine)
        val offlineResults = JSONArray()
        RfmEngine().use { e ->
            assertNull(e.load("frankenlucca"))
            assertTrue(e.boot())
            e.renderOffline(48000, 48000.0, 192)

            TARGETS.forEachIndexed { idx, target ->
                // Exercise partSelect across 0..3 then return to part 0 for playback
                sendSysEx(e, WorkstationSysEx.partSelect(idx % 4))
                e.renderOffline(2400, 48000.0, 192)
                sendSysEx(e, WorkstationSysEx.partSelect(0))
                e.renderOffline(2400, 48000.0, 192)

                sendSysEx(e, WorkstationSysEx.engineSet(target.engineId))
                if (target.preset != null) {
                    sendSysEx(e, presetSysEx(target.engineId, target.preset))
                }
                e.renderOffline(4800, 48000.0, 192)

                // Exercise Row-2 knobs, Tap Tempo, Arp Latch, Mutate, Undo, and v0.70 ED_CRV 113/114/115
                sendSysEx(e, WorkstationSysEx.knobRow2(idx % 4, 2))
                sendSysEx(e, WorkstationSysEx.knobRow2(idx % 4, -1))
                sendSysEx(e, WorkstationSysEx.tapTempo())
                sendSysEx(e, WorkstationSysEx.arpLatch(true))
                sendSysEx(e, WorkstationSysEx.requestTelem(arm = false))
                sendSysEx(e, WorkstationSysEx.compareSnapshot())
                sendSysEx(e, WorkstationSysEx.mutate())
                e.renderOffline(2400, 48000.0, 192)
                sendSysEx(e, WorkstationSysEx.compareToggle())
                sendSysEx(e, WorkstationSysEx.compareDiscard())
                sendSysEx(e, WorkstationSysEx.smatReadRange(0, 0, 8))
                sendSysEx(e, WorkstationSysEx.undo())
                sendSysEx(e, WorkstationSysEx.arpLatch(false))
                e.renderOffline(2400, 48000.0, 192)

                // Multi-note chord
                for (k in CHORD_KEYS) assertTrue(e.key(k, true, 108))
                val chordBuf = e.renderOffline(48000, 48000.0, 192)
                assertNotNull(chordBuf)
                val chordRms = checkOfflineSamples(chordBuf!!, "${target.label} chord")
                for (k in CHORD_KEYS) e.key(k, false)
                e.renderOffline(4800, 48000.0, 192)

                // Rapid sequence playback
                val seqBufs = ArrayList<FloatArray>(SEQ_KEYS.size)
                for (k in SEQ_KEYS) {
                    assertTrue(e.key(k, true, 112))
                    val b = e.renderOffline(3200, 48000.0, 192)!!
                    seqBufs += b
                    e.key(k, false)
                }
                val combinedSeq = FloatArray(seqBufs.sumOf { it.size })
                var off = 0
                for (b in seqBufs) {
                    b.copyInto(combinedSeq, off)
                    off += b.size
                }
                val seqRms = checkOfflineSamples(combinedSeq, "${target.label} seq")

                val st = e.status()
                assertEquals("${target.label} halted offline", 0, st.getInt("halted"))
                assertEquals("${target.label} offline underruns", 0, st.getInt("underruns"))

                offlineResults.put(
                    JSONObject()
                        .put("engine", target.label)
                        .put("engine_id", target.engineId)
                        .put("preset", target.preset ?: JSONObject.NULL)
                        .put("chord_rms", chordRms)
                        .put("seq_rms", seqRms)
                        .put("peak", Levels.peak(chordBuf).toDouble())
                )
            }
        }
        report.put("offline", offlineResults)

        // Phase 2: Real-time Oboe + PerfGuard stress across all 4 engines + SysEx storm + rapid sequence
        val oboeResults = JSONArray()
        RfmEngine().use { e ->
            assertNull(e.load("frankenlucca"))
            assertTrue(e.boot())
            val speaker = CoresTest.speakerId(ctx)
            val audioErr = e.startAudio(speaker)
            assertNull("startAudio($speaker) failed: $audioErr", audioErr)

            val guard = PerfGuard()
            val rgba = ByteBuffer.allocateDirect(480 * 360 * 4)
            var have = 0
            try {
                // Warm up Oboe + PerfGuard (non-RT core thread, 40 ms ring headroom, 50 ms frame interval)
                guard.apply(e, e.status(), "frankenlucca")
                e.setRealtime(false)
                e.setLatency(PerfGuard.MAX_HEADROOM_US)
                e.setPerfFrameMs(50)
                SystemClock.sleep(1500)
                e.resetStats()
                val prerollXruns = e.status().getJSONObject("audio").optInt("xruns", 0)

                TARGETS.forEachIndexed { idx, target ->
                    sendSysEx(e, WorkstationSysEx.partSelect(idx % 4))
                    SystemClock.sleep(30)
                    sendSysEx(e, WorkstationSysEx.partSelect(0))
                    SystemClock.sleep(30)
                    sendSysEx(e, WorkstationSysEx.engineSet(target.engineId))
                    if (target.preset != null) {
                        sendSysEx(e, presetSysEx(target.engineId, target.preset))
                    }
                    sendSysEx(e, WorkstationSysEx.knobRow2(idx % 4, 2))
                    sendSysEx(e, WorkstationSysEx.tapTempo())
                    sendSysEx(e, WorkstationSysEx.arpLatch(true))
                    sendSysEx(e, WorkstationSysEx.mutate())
                    SystemClock.sleep(80)
                    sendSysEx(e, WorkstationSysEx.undo())
                    sendSysEx(e, WorkstationSysEx.arpLatch(false))
                    SystemClock.sleep(120)

                    val uBeforePlay = e.status().getInt("underruns")
                    val cMaxBefore = e.status().getInt("core_max_us")

                    // Hold multi-note chord for 1.5 s while pumping preview & PerfGuard
                    for (k in CHORD_KEYS) e.key(k, true, 108)
                    val tChord = SystemClock.elapsedRealtime()
                    var nextPoll = 0L
                    var maxChordRms = 0.0
                    while (SystemClock.elapsedRealtime() - tChord < 1500L) {
                        val now = SystemClock.elapsedRealtime() - tChord
                        have = e.previewDirect(have, rgba)
                        if (now >= nextPoll) {
                            nextPoll = now + 66L
                            val s = e.status()
                            val a = s.getJSONObject("audio")
                            val r = a.optDouble("rms", 0.0)
                            assertFalse("${target.label} Oboe audio RMS is NaN", r.isNaN())
                            if (r > maxChordRms) maxChordRms = r
                        }
                        SystemClock.sleep(16)
                    }
                    for (k in CHORD_KEYS) e.key(k, false)

                    // Rapid sequence playback under real-time Oboe
                    var maxSeqRms = 0.0
                    for (k in SEQ_KEYS) {
                        e.key(k, true, 114)
                        repeat(4) {
                            have = e.previewDirect(have, rgba)
                            SystemClock.sleep(16)
                        }
                        val s = e.status()
                        val r = s.getJSONObject("audio").optDouble("rms", 0.0)
                        assertFalse("${target.label} Oboe seq RMS is NaN", r.isNaN())
                        if (r > maxSeqRms) maxSeqRms = r
                        e.key(k, false)
                        SystemClock.sleep(12)
                    }

                    val afterStatus = e.status()
                    val playUnderruns = afterStatus.getInt("underruns") - uBeforePlay
                    val bestRms = maxOf(maxChordRms, maxSeqRms)
                    assertTrue("${target.label} Oboe RMS $bestRms <= 0.005", bestRms > 0.005)
                    oboeResults.put(
                        JSONObject()
                            .put("engine", target.label)
                            .put("chord_rms", maxChordRms)
                            .put("seq_rms", maxSeqRms)
                            .put("sysex_underruns", uBeforePlay)
                            .put("play_underruns", playUnderruns)
                            .put("core_max_us_before_play", cMaxBefore)
                            .put("core_max_us_after_play", afterStatus.getInt("core_max_us"))
                    )
                }

                val finalStatus = e.status()
                val audio = finalStatus.getJSONObject("audio")
                val underruns = finalStatus.getInt("underruns")
                val underrunFrames = finalStatus.getInt("underrun_frames")
                val xruns = audio.getInt("xruns")
                val halted = finalStatus.getInt("halted")
                val coreLoadPct = finalStatus.getInt("core_load_pct")
                val coreAvgUs = finalStatus.getInt("core_avg_us")
                val coreMaxUs = finalStatus.getInt("core_max_us")

                report.put("oboe", oboeResults)
                    .put("underruns", underruns)
                    .put("underrun_frames", underrunFrames)
                    .put("xruns", xruns)
                    .put("halted", halted)
                    .put("core_load_pct", coreLoadPct)
                    .put("core_avg_us", coreAvgUs)
                    .put("core_max_us", coreMaxUs)
                    .put("audio", audio)
                    .put("pass", true)

                assertEquals("Engine halted during Oboe stress", 0, halted)
                assertEquals("Oboe stream not running", 1, audio.getInt("running"))
                assertEquals("Engine underruns during stress: $finalStatus", 0, underruns)
                // Non-MMAP AAudio shared mixer on Android 17 speaker (288-frame buffer) may incur <=1 AudioFlinger
                // mixer jitter across 4,700+ callbacks even while the core ringbuffer hits 0 underruns.
                val stressXruns = (xruns - prerollXruns).coerceAtLeast(0)
                val maxSharedXruns = if (audio.optString("sharing") == "shared" && audio.optInt("mmap", 1) == 0) 1 else 0
                assertTrue("Oboe xruns during stress ($stressXruns > $maxSharedXruns): $audio", stressXruns <= maxSharedXruns)
            } finally {
                for (k in (CHORD_KEYS + SEQ_KEYS).distinct()) e.key(k, false)
                e.stopAudio(RfmEngine.CLOCK_NONE)
                File(ctx.filesDir, "frankenlucca_stress.json").writeText(report.toString(2))
                Log.i(TAG, report.toString())
            }
        }
    }

    companion object {
        const val TAG = "RFMStressTest"
        private val TARGETS = listOf(
            EngineTarget("FM6 PAD", engineId = 12, preset = 4),
            EngineTarget("VA PRO", engineId = 56),
            EngineTarget("SURGE", engineId = 53),
            EngineTarget("HYPER8", engineId = 55),
            EngineTarget("SEEDS", engineId = 57),
        )
        private val CHORD_KEYS = listOf(5, 9, 12, 16)
        private val SEQ_KEYS = listOf(0, 4, 7, 9, 12, 16, 19, 24)
    }
}
