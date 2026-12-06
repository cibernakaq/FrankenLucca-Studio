// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Host Lote 3C: Self-contained live Android/RfmEngine stress benchmark runner for tablets.
// Runs escalating 10-second live Oboe stages (SEEDS/VA PRO 8->16->32 voices, 4-Part Layer + INS1..3 + Reverb/FDN8,
// and Rapid SysEx Telemetry Storm), measuring real core_load_pct, core_avg_us, core_max_us, xruns, underruns,
// and buffer_size, then emitting safeMaxSummary + BenchmarkReport JSON.
package com.quixotic7.remotefm1.firmware

import android.os.SystemClock
import android.util.Log
import com.quixotic7.remotefm1.PerfGuard
import com.quixotic7.remotefm1.RfmEngine
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max

/** Telemetry snapshot for one completed escalating stage of [TabletStressRunner]. */
data class BenchmarkStage(
    val id: String,
    val name: String,
    val index: Int,
    val totalStages: Int,
    val targetVoices: Int,
    val durationMs: Long,
    val coreLoadPct: Int,
    val coreAvgUs: Int,
    val coreMaxUs: Int,
    val xruns: Int,
    val underruns: Int,
    val underrunFrames: Int,
    val bufferSize: Int,
    val framesPerBurst: Int,
    val sampleRate: Double,
    val audioRms: Double,
    val halted: Boolean,
    val passed: Boolean,
    val note: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("index", index)
        .put("totalStages", totalStages)
        .put("targetVoices", targetVoices)
        .put("durationMs", durationMs)
        .put("core_load_pct", coreLoadPct)
        .put("core_avg_us", coreAvgUs)
        .put("core_max_us", coreMaxUs)
        .put("xruns", xruns)
        .put("underruns", underruns)
        .put("underrun_frames", underrunFrames)
        .put("buffer_size", bufferSize)
        .put("frames_per_burst", framesPerBurst)
        .put("rate", sampleRate)
        .put("audio_rms", audioRms)
        .put("halted", halted)
        .put("passed", passed)
        .put("note", note)
}

/** Final aggregated report produced by [TabletStressRunner.run]. */
data class BenchmarkReport(
    val firmwarePath: String,
    val backendUsed: String,
    val passesRealTimeHeadroom: Boolean,
    val maxSafeVoices: Int,
    val recommendedBackend: String,
    val peakCoreLoadPct: Int,
    val worstCoreMaxUs: Int,
    val totalXruns: Int,
    val totalUnderruns: Int,
    val bufferSize: Int,
    val safeMaxSummary: String,
    val stages: List<BenchmarkStage>,
    val error: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("firmwarePath", firmwarePath)
        .put("backendUsed", backendUsed)
        .put("passesRealTimeHeadroom", passesRealTimeHeadroom)
        .put("maxSafeVoices", maxSafeVoices)
        .put("recommendedBackend", recommendedBackend)
        .put("peak_core_load_pct", peakCoreLoadPct)
        .put("worst_core_max_us", worstCoreMaxUs)
        .put("total_xruns", totalXruns)
        .put("total_underruns", totalUnderruns)
        .put("buffer_size", bufferSize)
        .put("safeMaxSummary", safeMaxSummary)
        .put("error", error ?: JSONObject.NULL)
        .put("stages", JSONArray().apply { stages.forEach { put(it.toJson()) } })

    fun toJsonString(pretty: Boolean = true): String =
        if (pretty) toJson().toString(2) else toJson().toString()
}

/**
 * Escalating live tablet audio & DSP stress runner backed by [RfmEngine].
 */
object TabletStressRunner {
    private const val TAG = "RFMTabletStress"
    const val DEFAULT_STAGE_DURATION_MS = 10_000L

    private const val ENGINE_FM6 = 12
    private const val ENGINE_SURGE = 53
    private const val ENGINE_VAPRO = 56
    private const val ENGINE_SEEDS = 57

    // Felucca Unleashed editor.c ED_SET (cmd 3) + core.h parameter indices
    private const val ED_SET = 3
    private const val SCOPE_TRACK = 0
    private const val SCOPE_GLOBAL = 1
    private const val P_ITYPE = 96
    private const val P_IMIX = 100
    private const val G_RTYPE = 24
    private const val REV_MODEL_FDN8 = 4

    private data class StagePlan(
        val id: String,
        val name: String,
        val targetVoices: Int,
        val setup: (RfmEngine) -> Unit,
        val tick: (RfmEngine, Long) -> Unit,
    )

    private val VOICE_CHORDS = listOf(
        intArrayOf(48, 52, 55, 59, 60, 64, 67, 71),
        intArrayOf(45, 48, 52, 55, 57, 60, 64, 67),
        intArrayOf(43, 47, 50, 55, 59, 62, 67, 71),
    )

    @JvmOverloads
    fun run(
        fwPath: String,
        useNativeSo: Boolean = false,
        onProgress: (BenchmarkStage) -> Unit = {},
        stageDurationMs: Long = DEFAULT_STAGE_DURATION_MS,
        audioDeviceId: Int = 0,
        nativeLibDir: String? = null,
    ): BenchmarkReport {
        val backend = if (useNativeSo) "native_so" else "wasm3"
        val stagesOut = ArrayList<BenchmarkStage>(5)

        if (!useNativeSo && !File(fwPath).isFile) {
            return errorReport(fwPath, backend, "Firmware .rfm1 file not found: $fwPath")
        }

        RfmEngine().use { engine ->
            val loadErr = if (useNativeSo) {
                if (!nativeLibDir.isNullOrBlank()) {
                    RfmEngine.scan(nativeLibDir)
                }
                val coreId = resolveNativeCoreId(fwPath)
                if (coreId == null) {
                    "No matching native .so core found for '$fwPath'"
                } else {
                    engine.load(coreId)
                }
            } else {
                engine.loadWasm(fwPath)
            }
            if (loadErr != null) {
                return errorReport(fwPath, backend, "Core load failed: $loadErr")
            }
            if (!engine.boot()) {
                return errorReport(fwPath, backend, "Core boot failed")
            }

            val audioErr = engine.startAudio(audioDeviceId)
            if (audioErr != null) {
                return errorReport(fwPath, backend, "startAudio($audioDeviceId) failed: $audioErr")
            }

            val guard = PerfGuard()
            val rgba = ByteBuffer.allocateDirect(RfmEngine.FB1_MAX_W * RfmEngine.FB1_MAX_H * 4)
            var haveFrame = 0
            val telemPackets = IntArray(256)

            try {
                // Warm up & configure scheduling profile matching backend
                val initStatus = engine.status()
                if (useNativeSo || initStatus.optString("kind") == "native") {
                    engine.setRealtime(true)
                    engine.setLatency(PerfGuard.DEFAULT_HEADROOM_US)
                } else {
                    guard.apply(engine, initStatus, File(fwPath).name)
                    engine.setRealtime(false)
                    engine.setLatency(max(PerfGuard.WASM_HEADROOM_US, guard.headroomUs))
                    engine.setPerfFrameMs(guard.frameMs)
                }
                SystemClock.sleep(400L)

                val plans = buildStagePlans(telemPackets)
                for ((idx, plan) in plans.withIndex()) {
                    releaseAllNotes(engine)
                    plan.setup(engine)
                    if (plan.id == "sysex_telem_storm") {
                        engine.midiOutEnable(RfmEngine.MIDI_OUT_CLOCK)
                    } else {
                        engine.midiOutEnable(RfmEngine.MIDI_OUT_OFF)
                    }
                    SystemClock.sleep(150L)

                    engine.resetStats()
                    val startStatus = engine.status()
                    val baseXruns = startStatus.optJSONObject("audio")?.optInt("xruns", 0) ?: 0
                    val baseUnderruns = startStatus.optInt("underruns", 0)
                    val baseUnderrunFrames = startStatus.optInt("underrun_frames", 0)

                    val t0 = SystemClock.elapsedRealtime()
                    var nextPoll = 0L
                    var maxRms = 0.0
                    var peakLoad = 0
                    var maxCoreUs = 0

                    while (true) {
                        val elapsed = SystemClock.elapsedRealtime() - t0
                        if (elapsed >= stageDurationMs) break

                        haveFrame = engine.previewDirect(haveFrame, rgba)
                        plan.tick(engine, elapsed)

                        if (elapsed >= nextPoll) {
                            nextPoll = elapsed + 66L
                            val s = engine.status()
                            if (!useNativeSo && s.optString("kind") == "wasm") {
                                guard.apply(engine, s, File(fwPath).name)
                            }
                            peakLoad = max(peakLoad, s.optInt("core_load_pct", 0))
                            maxCoreUs = max(maxCoreUs, s.optInt("core_max_us", 0))
                            val rms = s.optJSONObject("audio")?.optDouble("rms", 0.0) ?: 0.0
                            if (rms.isFinite() && rms > maxRms) maxRms = rms
                        }
                        SystemClock.sleep(16L)
                    }

                    val endStatus = engine.status()
                    val audio = endStatus.optJSONObject("audio") ?: JSONObject()
                    val stageUnderruns = max(0, endStatus.optInt("underruns", 0) - baseUnderruns)
                    val stageUnderrunFrames = max(0, endStatus.optInt("underrun_frames", 0) - baseUnderrunFrames)
                    val stageXruns = max(0, audio.optInt("xruns", 0) - baseXruns)
                    val finalLoad = max(peakLoad, endStatus.optInt("core_load_pct", 0))
                    val avgUs = endStatus.optInt("core_avg_us", 0)
                    val stageMaxUs = max(maxCoreUs, endStatus.optInt("core_max_us", 0))
                    val bufferSize = audio.optInt("buffer_size", 0)
                    val framesPerBurst = audio.optInt("frames_per_burst", 0)
                    val rate = endStatus.optDouble("rate", audio.optDouble("rate", 48000.0))
                    val halted = endStatus.optInt("halted", 0) != 0
                    val passed = !halted && stageUnderruns == 0 && stageXruns == 0 && finalLoad < 90

                    val note = buildString {
                        append(if (passed) "PASS" else "STRESS LIMIT")
                        append(" · load=$finalLoad% avg=${avgUs}us max=${stageMaxUs}us")
                        append(" · xruns=$stageXruns underruns=$stageUnderruns buf=$bufferSize")
                    }

                    val stage = BenchmarkStage(
                        id = plan.id,
                        name = plan.name,
                        index = idx + 1,
                        totalStages = plans.size,
                        targetVoices = plan.targetVoices,
                        durationMs = SystemClock.elapsedRealtime() - t0,
                        coreLoadPct = finalLoad,
                        coreAvgUs = avgUs,
                        coreMaxUs = stageMaxUs,
                        xruns = stageXruns,
                        underruns = stageUnderruns,
                        underrunFrames = stageUnderrunFrames,
                        bufferSize = bufferSize,
                        framesPerBurst = framesPerBurst,
                        sampleRate = rate,
                        audioRms = maxRms,
                        halted = halted,
                        passed = passed,
                        note = note,
                    )
                    stagesOut.add(stage)
                    onProgress(stage)
                    Log.i(TAG, "Stage ${stage.index}/${stage.totalStages} ${stage.id}: $note")
                }

                releaseAllNotes(engine)
                engine.midiOutEnable(RfmEngine.MIDI_OUT_OFF)

                val passesAll = stagesOut.all { it.passed }
                val voiceStages = stagesOut.filter { it.id.startsWith("seeds_vapro_") }
                val maxSafeVoices = voiceStages.filter { it.passed }.maxOfOrNull { it.targetVoices } ?: 0
                val peakLoadAll = stagesOut.maxOfOrNull { it.coreLoadPct } ?: 0
                val worstMaxUs = stagesOut.maxOfOrNull { it.coreMaxUs } ?: 0
                val totalXruns = stagesOut.sumOf { it.xruns }
                val totalUnderruns = stagesOut.sumOf { it.underruns }
                val bufferSize = stagesOut.lastOrNull()?.bufferSize ?: 0

                val recommended = when {
                    useNativeSo && passesAll -> "native_so"
                    !useNativeSo && passesAll -> "wasm3"
                    !useNativeSo -> "native_so (recommended for real-time headroom)"
                    else -> "native_so (cap polyphony at $maxSafeVoices voices)"
                }

                val summary = if (passesAll) {
                    "SAFE MAX: $maxSafeVoices voices + 4-Part INS1..3/FDN8 PASS " +
                        "(peak load $peakLoadAll%, max ${worstMaxUs}us, 0 xruns, 0 underruns, buf $bufferSize)"
                } else {
                    val firstFail = stagesOut.first { !it.passed }
                    "SAFE MAX: $maxSafeVoices voices (${firstFail.name} exceeded headroom: " +
                        "load ${firstFail.coreLoadPct}%, xruns=${firstFail.xruns}, underruns=${firstFail.underruns} — recommend $recommended)"
                }

                return BenchmarkReport(
                    firmwarePath = fwPath,
                    backendUsed = backend,
                    passesRealTimeHeadroom = passesAll,
                    maxSafeVoices = maxSafeVoices,
                    recommendedBackend = recommended,
                    peakCoreLoadPct = peakLoadAll,
                    worstCoreMaxUs = worstMaxUs,
                    totalXruns = totalXruns,
                    totalUnderruns = totalUnderruns,
                    bufferSize = bufferSize,
                    safeMaxSummary = summary,
                    stages = stagesOut,
                )
            } finally {
                releaseAllNotes(engine)
                engine.midiOutEnable(RfmEngine.MIDI_OUT_OFF)
                engine.stopAudio(RfmEngine.CLOCK_NONE)
            }
        }
    }

    private fun buildStagePlans(telemPackets: IntArray): List<StagePlan> {
        var lastChordStep = -1L
        var lastSysExStep = -1L

        return listOf(
            // Stage 1: 8 voices (VA PRO + SEEDS)
            StagePlan(
                id = "seeds_vapro_8",
                name = "SEEDS / VA PRO · 8 Voices",
                targetVoices = 8,
                setup = { e ->
                    configureTrackEngine(e, 0, ENGINE_VAPRO)
                    configureTrackEngine(e, 1, ENGINE_SEEDS)
                    triggerVoices(e, parts = 2, voicesPerPart = 4, chordIndex = 0)
                },
                tick = { e, elapsed ->
                    val step = elapsed / 2500L
                    if (step != lastChordStep) {
                        lastChordStep = step
                        releaseAllNotes(e)
                        triggerVoices(e, parts = 2, voicesPerPart = 4, chordIndex = step.toInt())
                    }
                },
            ),
            // Stage 2: 16 voices across 4 parts
            StagePlan(
                id = "seeds_vapro_16",
                name = "SEEDS / VA PRO · 16 Voices",
                targetVoices = 16,
                setup = { e ->
                    lastChordStep = -1L
                    configureTrackEngine(e, 0, ENGINE_VAPRO)
                    configureTrackEngine(e, 1, ENGINE_SEEDS)
                    configureTrackEngine(e, 2, ENGINE_VAPRO)
                    configureTrackEngine(e, 3, ENGINE_SEEDS)
                    triggerVoices(e, parts = 4, voicesPerPart = 4, chordIndex = 0)
                },
                tick = { e, elapsed ->
                    val step = elapsed / 2000L
                    if (step != lastChordStep) {
                        lastChordStep = step
                        releaseAllNotes(e)
                        triggerVoices(e, parts = 4, voicesPerPart = 4, chordIndex = step.toInt())
                    }
                },
            ),
            // Stage 3: 32 voices across 4 parts (8 voices per part)
            StagePlan(
                id = "seeds_vapro_32",
                name = "SEEDS / VA PRO · 32 Voices",
                targetVoices = 32,
                setup = { e ->
                    lastChordStep = -1L
                    configureTrackEngine(e, 0, ENGINE_SEEDS)
                    configureTrackEngine(e, 1, ENGINE_VAPRO)
                    configureTrackEngine(e, 2, ENGINE_SEEDS)
                    configureTrackEngine(e, 3, ENGINE_VAPRO)
                    triggerVoices(e, parts = 4, voicesPerPart = 8, chordIndex = 0)
                },
                tick = { e, elapsed ->
                    val step = elapsed / 1500L
                    if (step != lastChordStep) {
                        lastChordStep = step
                        releaseAllNotes(e)
                        triggerVoices(e, parts = 4, voicesPerPart = 8, chordIndex = step.toInt())
                    }
                },
            ),
            // Stage 4: 4-Part Layer + INS1..3 + Reverb/FDN8
            StagePlan(
                id = "layer4_ins_fdn8",
                name = "4-Part Layer + INS1..3 + Reverb/FDN8",
                targetVoices = 24,
                setup = { e ->
                    lastChordStep = -1L
                    configureTrackEngine(e, 0, ENGINE_FM6)
                    configureTrackEngine(e, 1, ENGINE_SURGE)
                    configureTrackEngine(e, 2, ENGINE_VAPRO)
                    configureTrackEngine(e, 3, ENGINE_SEEDS)
                    enableFxChain(e)
                    triggerVoices(e, parts = 4, voicesPerPart = 6, chordIndex = 0)
                },
                tick = { e, elapsed ->
                    val step = elapsed / 1200L
                    if (step != lastChordStep) {
                        lastChordStep = step
                        val macroVal = ((step * 23L) % 128L).toInt()
                        for (cc in 56..63) {
                            sendCc(e, ch = 0, cc = cc, value = macroVal)
                        }
                    }
                },
            ),
            // Stage 5: Rapid SysEx Telemetry Storm under heavy 4-Part + INS1..3 + FDN8 load
            StagePlan(
                id = "sysex_telem_storm",
                name = "Rapid SysEx Telemetry Storm",
                targetVoices = 24,
                setup = { e ->
                    lastChordStep = -1L
                    lastSysExStep = -1L
                    enableFxChain(e)
                    triggerVoices(e, parts = 4, voicesPerPart = 6, chordIndex = 1)
                },
                tick = { e, elapsed ->
                    val step = elapsed / 50L
                    if (step != lastSysExStep) {
                        lastSysExStep = step
                        when ((step % 4L).toInt()) {
                            0 -> sendSysExWithRetry(e, WorkstationSysEx.requestTelem(arm = false))
                            1 -> sendSysExWithRetry(e, WorkstationSysEx.knobRow2((step % 4L).toInt(), 1))
                            2 -> sendSysExWithRetry(e, WorkstationSysEx.smatReadRange(0, 0, 20))
                            else -> sendSysExWithRetry(e, WorkstationSysEx.compareQuery())
                        }
                        while (e.midiOutTake(telemPackets) > 0) {
                            // drain outgoing SysEx telemetry replies
                        }
                    }
                },
            ),
        )
    }

    private fun resolveNativeCoreId(fwPath: String): String? {
        val arr = RfmEngine.cores().optJSONArray("cores") ?: return null
        val available = (0 until arr.length()).map { arr.getJSONObject(it).optString("id") }.filter { it.isNotBlank() }
        if (available.isEmpty()) return null
        if (!fwPath.contains('/') && !fwPath.contains('\\') && !fwPath.endsWith(".rfm1", ignoreCase = true)) {
            return available.firstOrNull { it.equals(fwPath, ignoreCase = true) }
        }
        val stem = File(fwPath).nameWithoutExtension.substringBefore('-').lowercase()
        return available.firstOrNull { it.equals(stem, ignoreCase = true) }
            ?: available.firstOrNull { stem.contains(it, ignoreCase = true) }
            ?: available.firstOrNull { it == "felucca" }
    }

    private fun configureTrackEngine(e: RfmEngine, part: Int, engineId: Int) {
        sendSysExWithRetry(e, WorkstationSysEx.partSelect(part))
        sendSysExWithRetry(e, WorkstationSysEx.engineSet(engineId))
    }

    private fun enableFxChain(e: RfmEngine) {
        // Select FDN8 Reverb (G_RTYPE = 4)
        sendSysExWithRetry(e, edSet(SCOPE_GLOBAL, G_RTYPE, REV_MODEL_FDN8))
        for (trk in 0 until 4) {
            sendSysExWithRetry(e, WorkstationSysEx.partSelect(trk))
            // INS1 (ED_SET P_ITYPE=2, P_IMIX=96)
            sendSysExWithRetry(e, edSet(SCOPE_TRACK, P_ITYPE, 2))
            sendSysExWithRetry(e, edSet(SCOPE_TRACK, P_IMIX, 96))
            // INS2 (ED_CRV op 20: [20, trk, type, a, b, c, mix])
            sendSysExWithRetry(e, edCrv(20, trk, 2, 72, 64, 48, 96))
            // INS3 (ED_CRV op 64: [64, 1=set, trk, type, a, b, c, mix])
            sendSysExWithRetry(e, edCrv(64, 1, trk, 2, 80, 64, 48, 96))
            // Reverb Send CC 91
            sendCc(e, ch = trk, cc = 91, value = 96)
        }
        sendSysExWithRetry(e, WorkstationSysEx.partSelect(0))
    }

    private fun triggerVoices(e: RfmEngine, parts: Int, voicesPerPart: Int, chordIndex: Int) {
        val chord = VOICE_CHORDS[chordIndex.mod(VOICE_CHORDS.size)]
        val count = voicesPerPart.coerceIn(1, chord.size)
        for (ch in 0 until parts.coerceIn(1, 4)) {
            for (i in 0 until count) {
                val note = chord[i]
                val msg = byteArrayOf((0x90 or ch).toByte(), note.toByte(), 108.toByte())
                e.midiIn(msg, 0, msg.size, toFirmware = true)
            }
        }
    }

    private fun releaseAllNotes(e: RfmEngine) {
        for (ch in 0 until 4) {
            sendCc(e, ch = ch, cc = 123, value = 0)
            sendCc(e, ch = ch, cc = 120, value = 0)
        }
    }

    private fun sendCc(e: RfmEngine, ch: Int, cc: Int, value: Int) {
        val msg = byteArrayOf((0xB0 or (ch and 0x0F)).toByte(), (cc and 0x7F).toByte(), (value and 0x7F).toByte())
        e.midiIn(msg, 0, msg.size, toFirmware = true)
    }

    private fun edSet(scope: Int, paramId: Int, value: Int): ByteArray {
        val v14 = (value.coerceIn(-8192, 8191) + 8192)
        return byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, ED_SET.toByte(),
            (scope and 0x7F).toByte(),
            (paramId and 0x7F).toByte(),
            (v14 and 0x7F).toByte(),
            ((v14 shr 7) and 0x7F).toByte(),
            0xF7.toByte(),
        )
    }

    private fun edCrv(op: Int, vararg args: Int): ByteArray {
        val out = ByteArray(7 + args.size)
        out[0] = 0xF0.toByte()
        out[1] = 0x7D
        out[2] = 0x46
        out[3] = 0x4C
        out[4] = 99
        out[5] = (op and 0x7F).toByte()
        for (i in args.indices) out[6 + i] = (args[i] and 0x7F).toByte()
        out[out.lastIndex] = 0xF7.toByte()
        return out
    }

    private fun sendSysExWithRetry(e: RfmEngine, bytes: ByteArray) {
        for (attempt in 0 until 12) {
            if (e.sysexIn(bytes)) return
            SystemClock.sleep(3L)
        }
    }

    private fun errorReport(fwPath: String, backend: String, message: String): BenchmarkReport =
        BenchmarkReport(
            firmwarePath = fwPath,
            backendUsed = backend,
            passesRealTimeHeadroom = false,
            maxSafeVoices = 0,
            recommendedBackend = backend,
            peakCoreLoadPct = 0,
            worstCoreMaxUs = 0,
            totalXruns = 0,
            totalUnderruns = 0,
            bufferSize = 0,
            safeMaxSummary = "BENCHMARK FAILED: $message",
            stages = emptyList(),
            error = message,
        )
}
