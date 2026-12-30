// SPDX-License-Identifier: MPL-2.0 OR GPL-3.0-only
// FL-Provenance: ORIGINAL_SOLO_AUTHORED
// Extracted from FaceplateState.kt (Wave R2 — provenance & modularity isolation).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure Kotlin wavetable interpolation, preset generation, and Op 118 chunk streaming helpers for Vitalis. */
enum class VitalisWavePreset(val label: String) {
    SINE("Sine"),
    SAW("Saw"),
    SQUARE("Square"),
    FOLD("Fold"),
}

object VitalisWavetableMath {
    const val WAVE_SAMPLES = 256
    const val WAVE_CHUNK_SIZE = 16
    const val WAVE_CHUNKS = WAVE_SAMPLES / WAVE_CHUNK_SIZE // 16
    const val HARM_COUNT = 64
    const val HARM_CHUNK_SIZE = 16
    const val HARM_CHUNKS = HARM_COUNT / HARM_CHUNK_SIZE // 4
    const val DEFAULT_NODE_COUNT = 32

    /** Generates normalized control node values (`-1f..1f`) for [preset]. */
    fun presetWaveNodes(preset: VitalisWavePreset, nodeCount: Int = DEFAULT_NODE_COUNT): FloatArray {
        val count = nodeCount.coerceAtLeast(2)
        return FloatArray(count) { i ->
            val phase = i.toFloat() / (count - 1).toFloat()
            when (preset) {
                VitalisWavePreset.SINE -> sin(phase * 2.0 * PI).toFloat()
                VitalisWavePreset.SAW -> (1f - 2f * phase).coerceIn(-1f, 1f)
                VitalisWavePreset.SQUARE -> if (phase < 0.5f) 0.92f else -0.92f
                VitalisWavePreset.FOLD -> sin(sin(phase * 2.0 * PI) * 2.6).toFloat()
            }.coerceIn(-1f, 1f)
        }
    }

    /** Linearly interpolates [nodes] (`-1f..1f`) into 256 signed 14-bit samples (`-8192..8191`). */
    fun interpolateNodesTo256(nodes: FloatArray): IntArray {
        val out = IntArray(WAVE_SAMPLES)
        if (nodes.isEmpty()) return out
        if (nodes.size == 1) {
            val v = (nodes[0].coerceIn(-1f, 1f) * 8191f).roundToInt().coerceIn(-8192, 8191)
            out.fill(v)
            return out
        }
        val maxIdx = nodes.lastIndex
        for (i in 0 until WAVE_SAMPLES) {
            val pos = i.toFloat() * maxIdx.toFloat() / (WAVE_SAMPLES - 1).toFloat()
            val idx0 = pos.toInt().coerceIn(0, maxIdx)
            val idx1 = (idx0 + 1).coerceAtMost(maxIdx)
            val frac = pos - idx0
            val y = nodes[idx0] * (1f - frac) + nodes[idx1] * frac
            out[i] = (y.coerceIn(-1f, 1f) * 8191f).roundToInt().coerceIn(-8192, 8191)
        }
        return out
    }

    /** Overload accepting List<Float>. */
    fun interpolateNodesTo256(nodes: List<Float>): IntArray =
        interpolateNodesTo256(FloatArray(nodes.size) { nodes[it] })

    /** Encodes a 256-sample waveform into 16 `Op 118 subop 4` SysEx chunk frames. */
    fun buildWaveChunkFrames(slot: Int, frame: Int, samples256: IntArray): List<ByteArray> =
        (0 until WAVE_CHUNKS).map { chunk ->
            val slice = IntArray(WAVE_CHUNK_SIZE) { i ->
                val idx = chunk * WAVE_CHUNK_SIZE + i
                if (idx < samples256.size) samples256[idx] else 0
            }
            WorkstationSysEx.vitalisWriteWaveChunk(slot, frame, chunk, slice)
        }

    /** Generates 64 harmonic magnitudes (`0..127`) for [preset]. */
    fun presetHarmonics(preset: VitalisWavePreset, count: Int = HARM_COUNT): IntArray {
        val n = count.coerceAtLeast(1)
        return IntArray(n) { k ->
            when (preset) {
                VitalisWavePreset.SINE -> if (k == 0) 127 else 0
                VitalisWavePreset.SAW -> (127.0 / (k + 1)).roundToInt().coerceIn(0, 127)
                VitalisWavePreset.SQUARE -> if (k % 2 == 0) (127.0 / (k + 1)).roundToInt().coerceIn(0, 127) else 0
                VitalisWavePreset.FOLD -> {
                    val harmonic = k + 1
                    val raw = abs(sin(harmonic * 0.72)) * (127.0 / sqrt(harmonic.toDouble()))
                    raw.roundToInt().coerceIn(0, 127)
                }
            }
        }
    }

    /** Encodes 64 harmonic magnitudes (`0..127`) into 4 `Op 118 subop 5` SysEx chunk frames. */
    fun buildHarmChunkFrames(slot: Int, frame: Int, mags64: IntArray): List<ByteArray> =
        (0 until HARM_CHUNKS).map { chunk ->
            val slice = IntArray(HARM_CHUNK_SIZE) { i ->
                val idx = chunk * HARM_CHUNK_SIZE + i
                if (idx < mags64.size) mags64[idx] else 0
            }
            WorkstationSysEx.vitalisWriteHarmChunk(slot, frame, chunk, slice)
        }

    /** Overload accepting List<Int>. */
    fun buildHarmChunkFrames(slot: Int, frame: Int, mags64: List<Int>): List<ByteArray> =
        buildHarmChunkFrames(slot, frame, IntArray(mags64.size) { mags64[it] })
}

/** One selectable FrankenLucca Unleashed synthesis engine (firmware ID 0..84, skipping retired DIGITAL=1). */
@Immutable
data class FrankenLuccaEngine(val id: Int, val name: String, val family: String)

data class FrankenLuccaFamily(val title: String, val engines: List<FrankenLuccaEngine>)

/** All 69 consolidated FrankenLucca Unleashed engines grouped in 8 Flagship-First families (`engines.c` ENGINE_ORDER). */
val FRANKENLUCCA_ENGINE_FAMILIES: List<FrankenLuccaFamily> = listOf(
    FrankenLuccaFamily(
        "Flagship Hybrid & Wavetable",
        listOf(
            FrankenLuccaEngine(53, "SURGE", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(61, "VITALIS", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(29, "WAVE", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(55, "HYPER8", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(57, "SEEDS", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(70, "SPECTRA", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(17, "WSEQ", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(22, "VECTOR", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(15, "VPS", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(21, "TERRAIN", "Flagship Hybrid & Wavetable"),
            FrankenLuccaEngine(68, "MOSAIC", "Flagship Hybrid & Wavetable"),
        ),
    ),
    FrankenLuccaFamily(
        "Virtual Analog & Classics",
        listOf(
            FrankenLuccaEngine(32, "P5", "Virtual Analog & Classics"),
            FrankenLuccaEngine(48, "POLY-600", "Virtual Analog & Classics"),
            FrankenLuccaEngine(26, "J-106", "Virtual Analog & Classics"),
            FrankenLuccaEngine(18, "CS-POLY", "Virtual Analog & Classics"),
            FrankenLuccaEngine(56, "VA PRO", "Virtual Analog & Classics"),
            FrankenLuccaEngine(41, "SVF-ANALOG", "Virtual Analog & Classics"),
            FrankenLuccaEngine(42, "BASS-DRIVE", "Virtual Analog & Classics"),
            FrankenLuccaEngine(59, "BS-MONO", "Virtual Analog & Classics"),
            FrankenLuccaEngine(44, "RODEO", "Virtual Analog & Classics"),
            FrankenLuccaEngine(45, "MARE", "Virtual Analog & Classics"),
            FrankenLuccaEngine(0, "ANALOG", "Virtual Analog & Classics"),
            FrankenLuccaEngine(16, "STRINGS", "Virtual Analog & Classics"),
            FrankenLuccaEngine(23, "SID", "Virtual Analog & Classics"),
            FrankenLuccaEngine(3, "LOFI", "Virtual Analog & Classics"),
        ),
    ),
    FrankenLuccaFamily(
        "FM, Phase & Chaos",
        listOf(
            FrankenLuccaEngine(46, "FMX", "FM, Phase & Chaos"),
            FrankenLuccaEngine(12, "FM6", "FM, Phase & Chaos"),
            FrankenLuccaEngine(31, "TONE", "FM, Phase & Chaos"),
            FrankenLuccaEngine(27, "CZ", "FM, Phase & Chaos"),
            FrankenLuccaEngine(77, "CHEBYSHEV", "FM, Phase & Chaos"),
            FrankenLuccaEngine(71, "TZFM-LPG", "FM, Phase & Chaos"),
            FrankenLuccaEngine(69, "ATTRACTOR", "FM, Phase & Chaos"),
        ),
    ),
    FrankenLuccaFamily(
        "Physical Modeling, Winds & Keys",
        listOf(
            FrankenLuccaEngine(58, "FRODHES", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(7, "TONEWHEEL", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(85, "TAPE-TRON", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(89, "PIANO-PM", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(51, "PHYS 2", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(72, "WIND-BOW", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(74, "BRASS-LIP", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(82, "PLATE-2D", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(86, "COLLIDE-NL", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(37, "RINGS", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(36, "ELEM", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(38, "BRAIDS", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(66, "SCANNED", "Physical Modeling, Winds & Keys"),
            FrankenLuccaEngine(65, "PULSAR", "Physical Modeling, Winds & Keys"),
        ),
    ),
    FrankenLuccaFamily(
        "Granular, Sampler & Vocoder",
        listOf(
            FrankenLuccaEngine(50, "GRNSM", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(39, "BEADS", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(4, "SAMPLE", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(13, "SLICE", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(60, "GRIMM", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(52, "VOX PRO", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(54, "LYRIC-VOX", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(79, "LPC-BEND", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(19, "DRONE", "Granular, Sampler & Vocoder"),
            FrankenLuccaEngine(47, "HYBRID", "Granular, Sampler & Vocoder"),
        ),
    ),
    FrankenLuccaFamily(
        "Bio-Acoustic, Organic & Percussion",
        listOf(
            FrankenLuccaEngine(62, "FAUNA", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(73, "TEXTURA", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(64, "NOISE PRO", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(34, "DRUM-X", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(40, "HEX", "Bio-Acoustic, Organic & Percussion"),
            FrankenLuccaEngine(10, "DRUM", "Bio-Acoustic, Organic & Percussion"),
        ),
    ),
    FrankenLuccaFamily(
        "Modular, AI & User WASM",
        listOf(
            FrankenLuccaEngine(35, "PLAITS", "Modular, AI & User WASM"),
            FrankenLuccaEngine(88, "MODULAR-X", "Modular, AI & User WASM"),
            FrankenLuccaEngine(67, "NEURAL", "Modular, AI & User WASM"),
            FrankenLuccaEngine(84, "RAVE-AI", "Modular, AI & User WASM"),
            FrankenLuccaEngine(63, "USER DSP", "Modular, AI & User WASM"),
        ),
    ),
    FrankenLuccaFamily(
        "Spectral & Experimental",
        listOf(
            FrankenLuccaEngine(75, "SUBHARM", "Spectral & Experimental"),
            FrankenLuccaEngine(76, "GENDYN", "Spectral & Experimental"),
            FrankenLuccaEngine(78, "GLISSON", "Spectral & Experimental"),
            FrankenLuccaEngine(80, "BYTEBEAT", "Spectral & Experimental"),
            FrankenLuccaEngine(81, "PHASE-VOC", "Spectral & Experimental"),
            FrankenLuccaEngine(83, "WAVELET", "Spectral & Experimental"),
            FrankenLuccaEngine(87, "SWARM-3D", "Spectral & Experimental"),
            FrankenLuccaEngine(90, "ADDITIVE-64", "Spectral & Experimental"),
            FrankenLuccaEngine(91, "WASSERSTEIN", "Spectral & Experimental"),
            FrankenLuccaEngine(92, "PHISEM", "Spectral & Experimental"),
            FrankenLuccaEngine(93, "ITER-MOD", "Spectral & Experimental"),
            FrankenLuccaEngine(94, "QUANTUM", "Spectral & Experimental"),
            FrankenLuccaEngine(95, "PORT-HAM", "Spectral & Experimental"),
            FrankenLuccaEngine(96, "MORPHO-RD", "Spectral & Experimental"),
        ),
    ),
)

val FRANKENLUCCA_RETIRED_ENGINE_IDS: Set<Int> = setOf(
    2, 3, 5, 6, 8, 9, 11, 14, 20, 24, 25, 28, 30, 31, 33, 41, 42, 43, 44, 46, 47, 49, 67
)

fun isRetiredFrankenLuccaEngine(id: Int): Boolean = id in FRANKENLUCCA_RETIRED_ENGINE_IDS

val FRANKENLUCCA_ENGINES: List<FrankenLuccaEngine> =
    FRANKENLUCCA_ENGINE_FAMILIES.flatMap { it.engines }.filterNot { isRetiredFrankenLuccaEngine(it.id) }

/** Maps all 23 retired legacy engine IDs to their consolidated parent engine ID (`core.h ul_engine_resolve_alias`). */
fun resolveFrankenLuccaEngineAlias(id: Int): Int = when (id) {
    2 -> 27   // PHASE -> CZ
    3 -> 23   // LOFI -> SID
    5 -> 52   // VOICE -> VOX PRO
    6 -> 56   // TRIO -> VA PRO
    8 -> 50   // GRAIN -> GRNSM
    9 -> 51   // PHYS -> PHYS 2
    11 -> 64  // NOISE -> NOISE PRO
    14 -> 4   // ADPCM -> SAMPLE
    20 -> 56  // SUPER -> VA PRO
    24 -> 32  // PROPHET -> P5
    25 -> 35  // PL:LIT -> PLAITS
    28 -> 59  // ACID -> BS-MONO
    30 -> 50  // STRETCH -> GRNSM
    31 -> 55  // TONE -> HYPER8
    33 -> 70  // ADDTV -> SPECTRA
    41 -> 56  // SVF-ANALOG -> VA PRO
    42 -> 59  // BASS-DRIVE -> BS-MONO
    43 -> 16  // ENSEMB -> STRINGS
    44 -> 56  // RODEO -> VA PRO
    46 -> 55  // FMX -> HYPER8
    47 -> 53  // HYBRID -> SURGE
    49 -> 29  // DWAVE -> WAVE
    67 -> 84  // NEURAL -> RAVE-AI
    else -> id
}

fun frankenLuccaEngineById(id: Int?): FrankenLuccaEngine? =
    if (id == null) null else FRANKENLUCCA_ENGINES.firstOrNull { it.id == id }

fun stepFrankenLuccaEngineId(currentId: Int?, dir: Int): Int {
    val resolved = currentId?.let { resolveFrankenLuccaEngineAlias(it) }
    val idx = if (resolved == null) 0 else FRANKENLUCCA_ENGINES.indexOfFirst { it.id == resolved }.coerceAtLeast(0)
    val step = if (dir < 0) -1 else 1
    val next = (idx + step + FRANKENLUCCA_ENGINES.size) % FRANKENLUCCA_ENGINES.size
    return FRANKENLUCCA_ENGINES[next].id
}
