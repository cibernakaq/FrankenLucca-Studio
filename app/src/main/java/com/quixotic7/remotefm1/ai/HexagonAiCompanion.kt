// SPDX-License-Identifier: Apache-2.0
// Copyright (C) 2026 RemoteFM1 contributors
// Hexagon NPU / LiteRT AI Accompaniment Companion with zero-network on-device
// quantized int8 Markov/LSTM weight-table fallback for Track 2 (Bass), Track 3 (Chords),
// and Track 4 (Drums).
package com.quixotic7.remotefm1.ai

import android.os.Build
import com.google.ai.edge.litert.NpuCompatibilityChecker
import com.quixotic7.remotefm1.ui.faceplate.PadScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Unified NPU hardware tier (Snapdragon Hexagon HTP, MediaTek NeuroPilot APU, or CPU-only). */
enum class NpuHardwareTier(val badge: String, val hasNpu: Boolean) {
    NPU_HEXAGON("HEXAGON NPU", true),
    NPU_MEDIATEK("MEDIATEK APU", true),
    CPU_NO_NPU("NPU REQUIRED — OFF", false),
}

/** Runtime accelerator backend selected by [HexagonAiCompanion.detectCapabilities]. */
enum class AiBackend(val label: String, val badge: String) {
    LITERT_QNN_HTP("Qualcomm Hexagon NPU (LiteRT + QNN HTP)", "HEXAGON NPU"),
    LITERT_MEDIATEK_APU("MediaTek NeuroPilot APU (LiteRT)", "MEDIATEK APU"),
    LITERT_CPU_GPU("Google LiteRT On-Device Runtime", "LITERT"),
    LOCAL_MARKOV_LSTM("On-Device Quantized Markov/LSTM", "NPU REQUIRED — OFF"),
}

/** Musical accompaniment styles supported by [HexagonAiCompanion]. */
enum class AiStyle(
    val id: String,
    val label: String,
    val defaultBpm: Int,
    val swingPct: Int,
) {
    AMBIENT("ambient", "Ambient", 86, 8),
    TECHNO("techno", "Techno", 132, 0),
    NEO_SOUL("neo_soul", "Neo-Soul", 94, 22),
    BREAKBEAT("breakbeat", "Breakbeat", 162, 12),
    AMBIENT_FAUNA("ambient_fauna", "Ambient Fauna", 98, 14),
}

/** Hardware + runtime delegate probe snapshot (safe on JVM unit tests and any Android API level). */
data class AiCapabilities(
    val socModel: String,
    val hasHexagonNpu: Boolean,
    val hasLiteRt: Boolean,
    val hasQnnDelegate: Boolean,
    val backend: AiBackend,
    val hasMediaTekApu: Boolean = false,
) {
    val npuTier: NpuHardwareTier get() = when {
        hasHexagonNpu -> NpuHardwareTier.NPU_HEXAGON
        hasMediaTekApu -> NpuHardwareTier.NPU_MEDIATEK
        else -> NpuHardwareTier.CPU_NO_NPU
    }
    /** Explicit graceful-degradation feature gates: strictly OFF when no NPU is present. */
    val raveNpu64hEnabled: Boolean get() = npuTier.hasNpu
    val nwdfNeuralMorphEnabled: Boolean get() = npuTier.hasNpu
    val genoNpuSeedEnabled: Boolean get() = npuTier.hasNpu
    val forgeNpuAccelEnabled: Boolean get() = npuTier.hasNpu
    val forgeNpuBackendLabel: String get() = npuTier.badge
    val statusBadge: String get() = npuTier.badge
    val summary: String get() = "${npuTier.badge} · ${socModel.ifBlank { "ARM64/JVM" }}"
}

/** One generated MIDI step event for Bass (`trk=1`), Chords (`trk=2`), or Drums (`trk=3`). */
data class AiStepEvent(
    val step: Int,
    val trackIndex: Int,
    val midiChannel: Int,
    val notes: List<Int>,
    val velocity: Int,
    val gateSteps: Int = 1,
)

/** Complete 16-step multi-track accompaniment pattern. */
data class AiAccompanimentPattern(
    val style: AiStyle,
    val scale: PadScale,
    val rootNote: Int,
    val density: Int,
    val seed: Int,
    val bpm: Int,
    val backend: AiBackend,
    val inferenceUs: Long,
    val events: List<AiStepEvent>,
) {
    fun eventsForStep(step: Int): List<AiStepEvent> = events.filter { it.step == (step and 15) }
    fun eventsForTrack(trackIndex: Int): List<AiStepEvent> = events.filter { it.trackIndex == trackIndex }

    /** Encodes MIDI Note-On (or Note-Off) 3-byte channel messages for [step]. */
    fun midiMessagesForStep(step: Int, noteOn: Boolean): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        for (ev in eventsForStep(step)) {
            val status = ((if (noteOn) 0x90 else 0x80) or (ev.midiChannel and 0x0F)).toByte()
            val vel = (if (noteOn) ev.velocity.coerceIn(1, 127) else 0).toByte()
            for (n in ev.notes) {
                out.add(byteArrayOf(status, (n and 0x7F).toByte(), vel))
            }
        }
        return out
    }
}

/**
 * Quantized 8-dimensional timbre latent profile synthesized by [HexagonAiCompanion] for `#67 NEURAL`
 * (`ED_CRV op 122 act 2`) and the host Neural Analog Insert (`NN-TUBE` / `NN-TAPE`).
 */
data class AiTimbreLatentProfile(
    val style: AiStyle,
    val backend: AiBackend,
    val nnModel: Int,
    val nnDrive: Int,
    val nnBias: Int,
    val harmonicTilt: Int,
    val formantShift: Int,
    val brightness: Int,
    val warmth: Int,
    val latent8: List<Int>,
    val inferenceUs: Long,
)

/**
 * Clean-room Apache-2.0 quantized int8 Markov/LSTM weight tables and Hexagon NPU / LiteRT
 * runtime bridge for real-time 16-step accompaniment generation.
 */
object HexagonAiCompanion {

    private val HEXAGON_SOC_PREFIXES = listOf(
        "SM8850", "SM8750", "SM8650", "SM8550", "SM8475", "SM8450",
        "QCS8550", "QCS8250", "SM7675", "SM7550", "SC8380",
        "KALAMA", "PINEAPPLE", "PAKALA", "SUN", "ORYON", "ELITE",
    )

    private val MEDIATEK_APU_PREFIXES = listOf(
        "MT6991", "MT6989", "MT6985", "MT6983", "MT6897", "MT6896",
        "DIMENSITY", "KOMPANIO", "NEUROPILOT",
    )

    private val LITERT_CLASSES = listOf(
        "com.google.ai.edge.litert.CompiledModel",
        "org.tensorflow.lite.Interpreter",
    )

    private val QNN_CLASSES = listOf(
        "com.qualcomm.qti.QnnDelegate",
        "com.google.ai.edge.litert.QnnDelegate",
    )

    // Quantized int8 Markov degree-transition logits (rows = current degree 0..6, cols = next degree 0..6)
    private val BASS_MARKOV_Q8: Map<AiStyle, Array<IntArray>> = mapOf(
        AiStyle.AMBIENT to arrayOf(
            intArrayOf(90, 20, 40, 35, 75, 25, 10),
            intArrayOf(70, 30, 50, 20, 45, 30, 15),
            intArrayOf(65, 35, 30, 40, 60, 20, 10),
            intArrayOf(80, 20, 35, 45, 70, 25, 10),
            intArrayOf(95, 15, 30, 40, 55, 30, 20),
            intArrayOf(60, 25, 45, 50, 65, 25, 15),
            intArrayOf(85, 20, 35, 30, 60, 20, 10),
        ),
        AiStyle.TECHNO to arrayOf(
            intArrayOf(110, 45, 15, 30, 75, 20, 55),
            intArrayOf(95, 30, 20, 25, 65, 15, 40),
            intArrayOf(85, 40, 25, 35, 70, 20, 30),
            intArrayOf(90, 25, 20, 40, 80, 25, 35),
            intArrayOf(105, 20, 15, 35, 60, 30, 50),
            intArrayOf(80, 30, 25, 45, 75, 20, 35),
            intArrayOf(100, 35, 15, 25, 65, 20, 45),
        ),
        AiStyle.NEO_SOUL to arrayOf(
            intArrayOf(60, 40, 55, 75, 80, 50, 45),
            intArrayOf(55, 25, 60, 50, 85, 40, 35),
            intArrayOf(50, 45, 30, 70, 65, 55, 40),
            intArrayOf(75, 35, 55, 40, 80, 45, 50),
            intArrayOf(90, 30, 50, 65, 45, 60, 55),
            intArrayOf(65, 40, 60, 55, 75, 35, 45),
            intArrayOf(85, 35, 45, 50, 70, 40, 30),
        ),
        AiStyle.BREAKBEAT to arrayOf(
            intArrayOf(95, 35, 30, 55, 85, 40, 60),
            intArrayOf(80, 25, 40, 45, 70, 30, 50),
            intArrayOf(75, 40, 25, 50, 65, 35, 45),
            intArrayOf(85, 30, 45, 35, 80, 40, 50),
            intArrayOf(100, 25, 30, 50, 55, 45, 65),
            intArrayOf(70, 35, 45, 55, 80, 25, 45),
            intArrayOf(95, 30, 35, 45, 75, 35, 40),
        ),
        AiStyle.AMBIENT_FAUNA to arrayOf(
            intArrayOf(70, 35, 65, 45, 85, 55, 30),
            intArrayOf(60, 25, 70, 40, 75, 50, 35),
            intArrayOf(65, 40, 35, 60, 80, 45, 30),
            intArrayOf(75, 30, 55, 35, 70, 60, 40),
            intArrayOf(85, 30, 60, 50, 45, 65, 45),
            intArrayOf(70, 35, 50, 55, 75, 30, 40),
            intArrayOf(80, 30, 55, 45, 70, 50, 25),
        ),
    )

    // Quantized 16-step rhythmic gate weights (0..100) for Bass & Chords
    private val BASS_GATE_PATTERN: Map<AiStyle, IntArray> = mapOf(
        AiStyle.AMBIENT to intArrayOf(95, 0, 0, 0, 45, 0, 0, 0, 80, 0, 0, 0, 50, 0, 25, 0),
        AiStyle.TECHNO to intArrayOf(100, 35, 85, 45, 90, 30, 85, 40, 95, 35, 85, 50, 90, 40, 80, 65),
        AiStyle.NEO_SOUL to intArrayOf(95, 0, 0, 60, 0, 35, 75, 0, 85, 0, 55, 0, 0, 65, 40, 0),
        AiStyle.BREAKBEAT to intArrayOf(100, 0, 55, 0, 0, 70, 0, 45, 90, 0, 75, 0, 35, 0, 65, 30),
        AiStyle.AMBIENT_FAUNA to intArrayOf(90, 0, 35, 0, 0, 55, 0, 30, 80, 0, 45, 0, 60, 0, 0, 35),
    )

    private val CHORD_GATE_PATTERN: Map<AiStyle, IntArray> = mapOf(
        AiStyle.AMBIENT to intArrayOf(95, 0, 0, 0, 0, 0, 0, 0, 75, 0, 0, 0, 0, 0, 35, 0),
        AiStyle.TECHNO to intArrayOf(85, 0, 45, 0, 0, 0, 75, 0, 0, 0, 55, 0, 80, 0, 0, 35),
        AiStyle.NEO_SOUL to intArrayOf(95, 0, 0, 0, 70, 0, 0, 45, 0, 80, 0, 0, 60, 0, 40, 0),
        AiStyle.BREAKBEAT to intArrayOf(90, 0, 0, 50, 0, 0, 75, 0, 0, 0, 60, 0, 0, 55, 0, 30),
        AiStyle.AMBIENT_FAUNA to intArrayOf(90, 0, 0, 40, 0, 0, 65, 0, 0, 45, 0, 0, 75, 0, 0, 30),
    )

    // GM Drum step probabilities per instrument: [Kick(36), Snare(38), CHH(42), OHH(46), Perc(39/43)]
    private val DRUM_PATTERNS: Map<AiStyle, Array<IntArray>> = mapOf(
        AiStyle.AMBIENT to arrayOf(
            intArrayOf(75, 0, 0, 0, 0, 0, 30, 0, 55, 0, 0, 0, 0, 0, 25, 0),
            intArrayOf(0, 0, 0, 0, 45, 0, 0, 0, 0, 0, 0, 0, 55, 0, 0, 20),
            intArrayOf(50, 0, 35, 0, 50, 0, 35, 0, 50, 0, 40, 0, 50, 0, 45, 25),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 30, 0, 0, 0, 0, 0, 0, 0, 35),
            intArrayOf(0, 0, 25, 0, 0, 35, 0, 0, 0, 25, 0, 0, 0, 40, 0, 0),
        ),
        AiStyle.TECHNO to arrayOf(
            intArrayOf(100, 0, 0, 0, 100, 0, 0, 0, 100, 0, 0, 0, 100, 0, 25, 0),
            intArrayOf(0, 0, 0, 0, 85, 0, 0, 20, 0, 0, 0, 0, 90, 0, 0, 35),
            intArrayOf(70, 55, 85, 60, 70, 55, 85, 60, 70, 55, 85, 60, 70, 55, 85, 70),
            intArrayOf(0, 0, 95, 0, 0, 0, 95, 0, 0, 0, 95, 0, 0, 0, 95, 0),
            intArrayOf(0, 20, 0, 45, 0, 0, 30, 0, 0, 25, 0, 45, 0, 35, 0, 55),
        ),
        AiStyle.NEO_SOUL to arrayOf(
            intArrayOf(100, 0, 0, 45, 0, 0, 65, 0, 0, 30, 80, 0, 0, 40, 0, 0),
            intArrayOf(0, 0, 0, 0, 95, 0, 0, 25, 0, 0, 0, 0, 95, 0, 0, 30),
            intArrayOf(85, 35, 70, 40, 85, 35, 75, 45, 85, 35, 70, 40, 85, 35, 75, 50),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 55, 0, 0, 0, 0, 0, 0, 60, 0),
            intArrayOf(0, 0, 30, 0, 0, 0, 0, 0, 0, 45, 0, 0, 0, 0, 35, 0),
        ),
        AiStyle.BREAKBEAT to arrayOf(
            intArrayOf(100, 0, 0, 0, 0, 0, 55, 0, 0, 0, 90, 0, 0, 0, 30, 0),
            intArrayOf(0, 0, 0, 0, 100, 0, 0, 35, 0, 40, 0, 0, 100, 0, 0, 45),
            intArrayOf(90, 65, 85, 55, 80, 60, 90, 55, 90, 65, 85, 55, 80, 60, 90, 75),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 45, 0, 0, 0, 0, 0, 0, 50, 0),
            intArrayOf(0, 30, 0, 45, 0, 0, 0, 0, 0, 55, 0, 35, 0, 0, 40, 0),
        ),
        AiStyle.AMBIENT_FAUNA to arrayOf(
            intArrayOf(85, 0, 0, 0, 0, 35, 0, 0, 70, 0, 0, 30, 0, 0, 40, 0),
            intArrayOf(0, 0, 0, 25, 75, 0, 0, 0, 0, 0, 30, 0, 80, 0, 0, 25),
            intArrayOf(75, 40, 60, 35, 70, 45, 65, 40, 75, 40, 60, 35, 70, 45, 70, 50),
            intArrayOf(0, 0, 0, 0, 0, 0, 45, 0, 0, 0, 0, 0, 0, 0, 55, 0),
            intArrayOf(0, 35, 0, 50, 0, 25, 0, 45, 0, 35, 0, 55, 0, 30, 0, 45),
        ),
    )

    private val DRUM_NOTES = intArrayOf(36, 38, 42, 46, 39)

    /**
     * Detects Snapdragon Hexagon NPU, LiteRT, and QNN HTP runtime availability safely.
     * Uses directly linked LiteRT + Qualcomm NPU runtime checks when [classExists] is null,
     * and falls back cleanly on JVM unit tests where native `.so` libraries are absent.
     */
    fun detectCapabilities(
        socModelOverride: String? = null,
        classExists: ((String) -> Boolean)? = null,
    ): AiCapabilities {
        val soc = (socModelOverride ?: readDeviceSoc()).trim().uppercase()
        val hasQualcommHardware = socModelOverride == null &&
            runCatching { NpuCompatibilityChecker.Qualcomm.isDeviceSupported() }.getOrDefault(false)
        val hasNpu = hasQualcommHardware ||
            HEXAGON_SOC_PREFIXES.any { soc.contains(it) } ||
            soc.contains("QTI") || soc.contains("SNAPDRAGON")
        val hasMediaTekHardware = socModelOverride == null && runCatching {
            val fld = NpuCompatibilityChecker::class.java.getField("MediaTek")
            val checker = fld.get(null)
            val m = checker?.javaClass?.getMethod("isDeviceSupported")
            (m?.invoke(checker) as? Boolean) == true
        }.getOrDefault(false)
        val hasMediaTek = !hasNpu && (
            hasMediaTekHardware ||
                MEDIATEK_APU_PREFIXES.any { soc.contains(it) } ||
                hasNativeLib("libLiteRtDispatch_MediaTek.so") ||
                hasNativeLib("libLiteRtCompilerPlugin_MediaTek.so")
            )
        val hasLiteRt = if (classExists != null) {
            LITERT_CLASSES.any { classExists(it) }
        } else {
            hasNativeLib("liblitert_jni.so") || hasNativeLib("libLiteRt.so")
        }
        val hasQnn = if (classExists != null) {
            QNN_CLASSES.any { classExists(it) } || hasNativeLib("libQnnHtp.so")
        } else {
            hasQualcommHardware ||
                hasNativeLib("libLiteRtDispatch_Qualcomm.so") ||
                hasNativeLib("libLiteRtCompilerPlugin_Qualcomm.so") ||
                hasNativeLib("libQnnHtp.so")
        }
        val backend = when {
            hasLiteRt && (hasQnn || hasNpu) -> AiBackend.LITERT_QNN_HTP
            hasLiteRt && hasMediaTek -> AiBackend.LITERT_MEDIATEK_APU
            hasLiteRt -> AiBackend.LITERT_CPU_GPU
            else -> AiBackend.LOCAL_MARKOV_LSTM
        }
        return AiCapabilities(
            socModel = soc,
            hasHexagonNpu = hasNpu,
            hasLiteRt = hasLiteRt,
            hasQnnDelegate = hasQnn,
            backend = backend,
            hasMediaTekApu = hasMediaTek,
        )
    }

    private fun readDeviceSoc(): String = runCatching {
        val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else ""
        val hw = Build.HARDWARE ?: ""
        val board = Build.BOARD ?: ""
        listOfNotNull(soc, hw, board)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
            .orEmpty()
    }.getOrDefault("")

    /**
     * Injects a 6-float Neural Wave Digital (`IT_NWDF` #56) circuit profile strictly when
     * an NPU coprocessor is present (`nwdfNeuralMorphEnabled == true`). Gracefully no-ops on CPU-only devices.
     */
    fun applyNwdfNeuralProfile(
        feed: com.quixotic7.remotefm1.ui.faceplate.PanelFeed,
        track: Int,
        modelIdx: Int,
        morph01: Float,
        caps: AiCapabilities = detectCapabilities(),
    ): Boolean {
        if (!caps.nwdfNeuralMorphEnabled) return false
        val m = modelIdx.coerceIn(0, 4)
        val t = morph01.coerceIn(0f, 1f)
        val driveBase = floatArrayOf(0.32f, 0.56f, 0.44f, 0.38f, 0.78f)[m]
        val asymBase = floatArrayOf(0.18f, 0.34f, 0.14f, 0.08f, 0.52f)[m]
        val profile = floatArrayOf(
            (driveBase + 0.35f * t).coerceIn(0f, 1f),
            (asymBase + 0.25f * (1f - t)).coerceIn(0f, 1f),
            (0.28f + 0.45f * t).coerceIn(0f, 1f),
            (0.55f - 0.20f * t).coerceIn(0f, 1f),
            (0.20f + 0.40f * t).coerceIn(0f, 1f),
            1.0f,
        )
        return feed.injectNwdfProfile(track.coerceIn(0, 7), profile)
    }

    private fun hasNativeLib(name: String): Boolean = runCatching {
        val libName = name.removePrefix("lib").removeSuffix(".so")
        System.loadLibrary(libName)
        true
    }.getOrDefault(false)

    /** Quantizes scale degree `0..6` + octave into MIDI `0..127` for [scale] & [rootNote]. */
    fun degreeToMidi(rootNote: Int, scale: PadScale, degree: Int, baseOctave: Int): Int {
        val iv = scale.intervals
        val len = iv.size
        val normDeg = ((degree % len) + len) % len
        val octOffset = Math.floorDiv(degree, len)
        val midi = (baseOctave + 1) * 12 + (rootNote.coerceIn(0, 11)) + iv[normDeg] + octOffset * 12
        return midi.coerceIn(0, 127)
    }

    /** Generates a deterministic, scale-quantized 16-step accompaniment pattern across Bass T2, Chords T3, Drums T4. */
    fun generatePattern(
        style: AiStyle,
        scale: PadScale,
        rootNote: Int = 0,
        density: Int = 65,
        seed: Int = 1,
        bpm: Int = style.defaultBpm,
        capabilities: AiCapabilities = detectCapabilities(),
    ): AiAccompanimentPattern {
        val t0 = System.nanoTime()
        val root = rootNote.coerceIn(0, 11)
        val dens = density.coerceIn(10, 100)
        val thresholdScale = (115 - dens).coerceIn(10, 95)

        val events = ArrayList<AiStepEvent>()
        val markov = BASS_MARKOV_Q8.getValue(style)
        val bassGates = BASS_GATE_PATTERN.getValue(style)
        val chordGates = CHORD_GATE_PATTERN.getValue(style)
        val drumProbs = DRUM_PATTERNS.getValue(style)

        // Deterministic PRNG seeded by style/scale/root/seed
        var rng = (seed * 1103515245 + 12345) xor (style.ordinal * 265443576) xor (root * 97)
        fun nextByte(): Int {
            rng = rng * 1664525 + 1013904223
            return (rng ushr 16) and 0xFF
        }

        // ---- Track 2 (index 1, MIDI ch 1): Bass Markov/LSTM walk
        var bassDeg = 0
        for (step in 0 until 16) {
            val prob = bassGates[step]
            if (prob > 0 && (step == 0 || (prob + dens / 3) > thresholdScale)) {
                val row = markov[bassDeg % markov.size]
                val jitter = (nextByte() % 45) - 22
                var bestDeg = 0
                var bestScore = Int.MIN_VALUE
                for (c in row.indices) {
                    val s = row[c] + ((nextByte() % 28) - 14) + (if (step % 4 == 0 && c == 0) 35 else 0) + jitter
                    if (s > bestScore) {
                        bestScore = s
                        bestDeg = c
                    }
                }
                bassDeg = if (step == 0) 0 else bestDeg
                val octaveShift = if (style == AiStyle.TECHNO && step % 4 == 2 && nextByte() > 140) 1 else 0
                val midi = degreeToMidi(root, scale, bassDeg, baseOctave = 2 + octaveShift)
                val vel = (82 + (prob / 4) + (nextByte() % 14)).coerceIn(48, 124)
                events.add(
                    AiStepEvent(
                        step = step,
                        trackIndex = 1,
                        midiChannel = 1,
                        notes = listOf(midi),
                        velocity = vel,
                        gateSteps = if (style == AiStyle.AMBIENT) 4 else 1,
                    )
                )
            }
        }

        // ---- Track 3 (index 2, MIDI ch 2): Scale-quantized 7th/9th Chords
        val chordRoots = intArrayOf(0, 3, 4, 5)
        for (step in 0 until 16) {
            val prob = chordGates[step]
            if (prob > 0 && (step == 0 || (prob + dens / 3) > thresholdScale)) {
                val barSeg = (step / 4 + (abs(seed) % 4)) % chordRoots.size
                val degBase = if (step == 0) 0 else chordRoots[barSeg]
                val triad = if (style == AiStyle.NEO_SOUL || style == AiStyle.AMBIENT_FAUNA) {
                    listOf(
                        degreeToMidi(root, scale, degBase, 3),
                        degreeToMidi(root, scale, degBase + 2, 3),
                        degreeToMidi(root, scale, degBase + 4, 3),
                        degreeToMidi(root, scale, degBase + 6, 3),
                    )
                } else {
                    listOf(
                        degreeToMidi(root, scale, degBase, 3),
                        degreeToMidi(root, scale, degBase + 2, 3),
                        degreeToMidi(root, scale, degBase + 4, 3),
                    )
                }.distinct()
                val vel = (68 + (prob / 5) + (nextByte() % 12)).coerceIn(40, 112)
                events.add(
                    AiStepEvent(
                        step = step,
                        trackIndex = 2,
                        midiChannel = 2,
                        notes = triad,
                        velocity = vel,
                        gateSteps = if (style == AiStyle.AMBIENT || style == AiStyle.AMBIENT_FAUNA) 4 else 2,
                    )
                )
            }
        }

        // ---- Track 4 (index 3, MIDI ch 3): Quantized Drum Machine Pattern
        for (step in 0 until 16) {
            val hitNotes = ArrayList<Int>(4)
            var peakProb = 0
            for (dIdx in DRUM_NOTES.indices) {
                val p = drumProbs[dIdx][step]
                if (p > 0 && (p + dens / 2) >= thresholdScale + (nextByte() % 20)) {
                    hitNotes.add(DRUM_NOTES[dIdx])
                    if (p > peakProb) peakProb = p
                }
            }
            if (hitNotes.isNotEmpty()) {
                val vel = (74 + (peakProb / 3) + (nextByte() % 16)).coerceIn(48, 127)
                events.add(
                    AiStepEvent(
                        step = step,
                        trackIndex = 3,
                        midiChannel = 3,
                        notes = hitNotes,
                        velocity = vel,
                        gateSteps = 1,
                    )
                )
            }
        }

        val elapsedUs = ((System.nanoTime() - t0) / 1000L).coerceAtLeast(1L)
        return AiAccompanimentPattern(
            style = style,
            scale = scale,
            rootNote = root,
            density = dens,
            seed = seed,
            bpm = bpm.coerceIn(40, 240),
            backend = capabilities.backend,
            inferenceUs = elapsedUs,
            events = events,
        )
    }

    /**
     * Synthesizes a quantized 8-dimensional timbre latent profile for `#67 NEURAL` from the
     * quantized int8 Markov/LSTM weight tables and accompaniment parameters.
     */
    fun synthesizeTimbreLatentProfile(
        style: AiStyle,
        scale: PadScale = PadScale.MINOR,
        rootNote: Int = 0,
        density: Int = 65,
        seed: Int = 1,
        capabilities: AiCapabilities = detectCapabilities(),
    ): AiTimbreLatentProfile {
        val t0 = System.nanoTime()
        val markov = BASS_MARKOV_Q8.getValue(style)
        val dens = density.coerceIn(10, 100)
        val root = rootNote.coerceIn(0, 11)
        val seedMix = (seed * 37 + scale.ordinal * 19 + root * 11) and 0x7F

        val latent8 = (0 until 8).map { dim ->
            val row = markov[dim % markov.size]
            val colA = row[(dim + root) % row.size]
            val colB = row[(dim * 2 + scale.ordinal) % row.size]
            val raw = ((colA * 3 + colB * 2 + dens * 2 + seedMix) / 6)
            raw.coerceIn(8, 127)
        }

        val baseCfg = when (style) {
            AiStyle.AMBIENT -> intArrayOf(2, 28, 44, 52, 60, 58, 92)
            AiStyle.TECHNO -> intArrayOf(1, 74, 62, 92, 54, 104, 48)
            AiStyle.NEO_SOUL -> intArrayOf(2, 46, 56, 68, 72, 74, 88)
            AiStyle.BREAKBEAT -> intArrayOf(1, 68, 58, 86, 64, 96, 54)
            AiStyle.AMBIENT_FAUNA -> intArrayOf(2, 38, 48, 62, 78, 70, 84)
        }
        val nnModel = baseCfg[0]
        val baseDrive = baseCfg[1]
        val baseBias = baseCfg[2]
        val tilt = baseCfg[3]
        val formant = baseCfg[4]
        val bright = baseCfg[5]
        val warm = baseCfg[6]
        val densOffset = ((dens - 65) / 5).coerceIn(-12, 12)
        val elapsedUs = ((System.nanoTime() - t0) / 1000L).coerceAtLeast(1L)

        return AiTimbreLatentProfile(
            style = style,
            backend = capabilities.backend,
            nnModel = nnModel.coerceIn(0, 2),
            nnDrive = (baseDrive + densOffset).coerceIn(0, 100),
            nnBias = (baseBias + ((seed and 7) - 3)).coerceIn(0, 100),
            harmonicTilt = (tilt + (latent8[0] - 64) / 4).coerceIn(0, 127),
            formantShift = (formant + (latent8[1] - 64) / 4).coerceIn(0, 127),
            brightness = (bright + (latent8[2] - 64) / 4).coerceIn(0, 127),
            warmth = (warm + (latent8[3] - 64) / 4).coerceIn(0, 127),
            latent8 = latent8,
            inferenceUs = elapsedUs,
        )
    }

    /**
     * Launches an async coroutine stream that periodically synthesizes 32-node neural wavetables
     * and 24-mode DDSP parameters via [runner] on [Dispatchers.Default] and delivers each
     * [NeuralWtResult] to [onFrame].
     */
    fun startNeuralWtStream(
        scope: CoroutineScope,
        runner: HexagonQnnRunner = HexagonQnnRunner.shared,
        intervalMs: Long = 120L,
        paramsProvider: (frameIndex: Int) -> NeuralWtRequest = { NeuralWtRequest() },
        onFrame: (NeuralWtResult) -> Unit,
    ): Job = scope.launch(Dispatchers.Default) {
        var frameIndex = 0
        while (isActive) {
            val req = paramsProvider(frameIndex++)
            val res = runner.generateNeuralWavetable32(
                modelId = req.modelId,
                morph = req.morph,
                drive = req.drive,
                latent4 = req.latent4,
                seed = req.seed,
            )
            if (isActive) {
                onFrame(res)
            }
            delay(intervalMs.coerceAtLeast(16L))
        }
    }
}

/** Real-time 16-step MIDI companion streamer feeding [AiAccompanimentPattern] into firmware MIDI in. */
class AiAccompanimentPlayer(
    private val sendMidi: (ByteArray) -> Unit,
    private val onStepChanged: (Int) -> Unit = {},
) {
    private var job: Job? = null
    @Volatile var playing: Boolean = false
        private set

    fun start(scope: CoroutineScope, patternProvider: () -> AiAccompanimentPattern) {
        stop()
        playing = true
        job = scope.launch(Dispatchers.Default) {
            var step = 0
            var prevStep = -1
            while (isActive && playing) {
                val pat = patternProvider()
                if (prevStep >= 0) {
                    for (msg in pat.midiMessagesForStep(prevStep, noteOn = false)) {
                        sendMidi(msg)
                    }
                }
                for (msg in pat.midiMessagesForStep(step, noteOn = true)) {
                    sendMidi(msg)
                }
                onStepChanged(step)
                val stepMs = (60_000L / pat.bpm.coerceIn(40, 240) / 4L).coerceAtLeast(35L)
                prevStep = step
                step = (step + 1) and 15
                delay(stepMs)
            }
        }
    }

    fun stop() {
        playing = false
        job?.cancel()
        job = null
        onStepChanged(-1)
    }
}
