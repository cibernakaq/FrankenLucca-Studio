// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Sound Lab > AI SEQ bridge:
//   - GROOVE2G: Micro-timing (-24..+24 ticks) & velocity (1..127) humanizer
//   - INPAINT: Scale-aware masked melody/rhythm filler preserving unmasked steps bit-for-bit
// Backed by Google AI Edge LiteRT (`symbolic_groove_int8.tflite` on NPU/GPU/CPU) +
// native C++ `SymbolicGrooveEngine` JNI (`librfmcore.so`), with pure-JVM INT8 fallback for unit tests.
package com.quixotic7.remotefm1.ai

import android.annotation.SuppressLint
import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

enum class AiSeqMode(val label: String) {
    GROOVE2G("GROOVE2G"),
    INPAINT("INPAINT"),
}

enum class GrooveStyle(val id: Int, val shortLabel: String, val displayName: String) {
    MPC_SWING(0, "MPC", "MPC Swing"),
    NEO_SOUL(1, "NEO-SOUL", "Neo-Soul"),
    JAZZ_RUBATO(2, "RUBATO", "Jazz Rubato"),
    TIGHT_TECHNO(3, "TECHNO", "Tight Techno"),
    BRAZILIAN_GINGA(4, "GINGA", "Brazilian Ginga"),
}

enum class AiSeqScale(
    val id: Int,
    val shortName: String,
    val displayName: String,
    val intervals: IntArray,
    val isTonal: Boolean = true,
) {
    MAJOR(0, "MAJ", "Major", intArrayOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR(1, "MIN", "Minor", intArrayOf(0, 2, 3, 5, 7, 8, 10)),
    DORIAN(2, "DOR", "Dorian", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
    PHRYGIAN(3, "PHR", "Phrygian", intArrayOf(0, 1, 3, 5, 7, 8, 10)),
    LYDIAN(4, "LYD", "Lydian", intArrayOf(0, 2, 4, 6, 7, 9, 11)),
    MIXOLYDIAN(5, "MIX", "Mixolydian", intArrayOf(0, 2, 4, 5, 7, 9, 10)),
    HARM_MINOR(6, "HRM", "Harm Min", intArrayOf(0, 2, 3, 5, 7, 8, 11)),
    PENT_MINOR(7, "PEN-", "Min Pent", intArrayOf(0, 3, 5, 7, 10)),
    PENT_MAJOR(8, "PEN+", "Maj Pent", intArrayOf(0, 2, 4, 7, 9)),
    MEL_MINOR(9, "MEL", "Mel Min", intArrayOf(0, 2, 3, 5, 7, 9, 11)),
    BLUES(10, "BLU", "Blues", intArrayOf(0, 3, 5, 6, 7, 10)),
    HIRAJOSHI(11, "HIR", "Hirajoshi", intArrayOf(0, 2, 3, 7, 8)),
    PHRYG_DOM(12, "PHD", "Phryg Dom", intArrayOf(0, 1, 4, 5, 7, 8, 10)),
    WHOLE_TONE(13, "WHT", "Whole Tone", intArrayOf(0, 2, 4, 6, 8, 10)),
    OCTATONIC(14, "OCT", "Octatonic", intArrayOf(0, 1, 3, 4, 6, 7, 9, 10)),
    CHROMATIC(15, "CHR", "Chromatic", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), isTonal = false);

    companion object {
        fun fromId(id: Int): AiSeqScale = entries.firstOrNull { it.id == id } ?: MAJOR
    }
}

data class AiSeqStep(
    val index: Int,
    val note: Int,
    val vel: Int,
    val nudge: Int = 0,
    val accent: Boolean = false,
    val slide: Boolean = false,
    val inpainted: Boolean = false,
) {
    val isActive: Boolean get() = note in 0..127 && vel > 0
}

data class GrooveHumanizeResult(
    val steps: List<AiSeqStep>,
    val activeCount: Int,
    val acceleratorTag: String,
    val inferenceUs: Long,
)

data class InpaintResult(
    val steps: List<AiSeqStep>,
    val filledCount: Int,
    val acceleratorTag: String,
    val inferenceUs: Long,
)

/**
 * Thread-safe bridge for `Sound Lab > AI SEQ` combining:
 * 1. Google AI Edge LiteRT (`assets/models/symbolic_groove_int8.tflite` on Hexagon NPU -> GPU -> CPU)
 * 2. Native C++17 `SymbolicGrooveEngine` via `librfmcore.so` JNI
 * 3. Deterministic pure-JVM INT8 quantized fallback when running in host JVM unit tests.
 */
class SymbolicGrooveBridge : AutoCloseable {

    private val lock = Any()
    private var environment: Environment? = null
    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()

    @Volatile
    var activeAcceleratorTag: String = TAG_LOCAL_Q8
        private set

    @Volatile
    var hasValidModelAsset: Boolean = false
        private set

    @Volatile
    var modelByteSize: Int = 0
        private set

    @Volatile
    var lastError: String? = null
        private set

    /**
     * Probes LiteRT / NPU availability and reads [assetName] (`assets/models/symbolic_groove_int8.tflite`).
     * Safe to call with `null` in pure-JVM tests; never throws.
     */
    @SuppressLint("RestrictedApi")
    fun initialize(context: Context?, assetName: String = MODEL_ASSET_NAME): String {
        synchronized(lock) {
            releaseLiteRtLocked()
            lastError = null
            if (context == null) {
                activeAcceleratorTag = if (isNativeReady()) TAG_NATIVE_JNI else TAG_LOCAL_Q8
                return activeAcceleratorTag
            }

            val installedP7 = runCatching {
                java.io.File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(context), "data/ai_models/symbolic-groove-v2/models/symbolic_groove_v2.tflite")
            }.getOrNull()?.takeIf { it.isFile }
            val modelBytes = installedP7?.let { runCatching { it.readBytes() }.getOrNull() }
                ?: runCatching { context.assets.open(assetName).use { it.readBytes() } }.getOrNull()
            val isP7External = installedP7 != null && modelBytes != null

            if (modelBytes == null || !validateModelHeader(modelBytes) || modelBytes.size >= MAX_MODEL_BYTES) {
                hasValidModelAsset = false
                modelByteSize = modelBytes?.size ?: 0
                activeAcceleratorTag = if (isNativeReady()) TAG_NATIVE_JNI else TAG_LOCAL_Q8
                lastError = "Missing or invalid $assetName"
                return activeAcceleratorTag
            }

            hasValidModelAsset = true
            modelByteSize = modelBytes.size

            val env = LiteRtRuntimeManager.createEnvironment(context) ?: run {
                lastError = "LiteRT Environment init failed"
                activeAcceleratorTag = if (isNativeReady()) TAG_NATIVE_JNI else TAG_LOCAL_Q8
                return activeAcceleratorTag
            }

            // Hexagon NPU is deferred pending open-source licensing; LiteRT runs strictly on GPU (Adreno/Mali) -> CPU XNNPACK.
            val candidates = listOf(
                Accelerator.GPU to TAG_LITERT_GPU,
                Accelerator.CPU to TAG_LITERT_CPU,
            )

            for ((accel, tag) in candidates) {
                val model = try {
                    val opts = CompiledModel.Options(accel).apply {
                        if (accel == Accelerator.GPU) {
                            disableAutoFallbackToCpu()
                        }
                    }
                    if (isP7External) {
                        CompiledModel.create(installedP7.absolutePath, opts, env)
                    } else {
                        CompiledModel.create(context.assets, assetName, opts, env)
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    runCatching { android.util.Log.w("SymbolicGrooveBridge", "LiteRT model skipped ($tag): ${e.message}") }
                    null
                }

                if (model != null) {
                    val ins = runCatching { model.createInputBuffers() }.getOrElse { emptyList() }
                    val outs = runCatching { model.createOutputBuffers() }.getOrElse { emptyList() }
                    if (ins.isNotEmpty() && outs.isNotEmpty()) {
                        environment = env
                        compiledModel = model
                        inputBuffers = ins
                        outputBuffers = outs
                        activeAcceleratorTag = tag
                        return tag
                    } else {
                        ins.forEach { runCatching { it.close() } }
                        outs.forEach { runCatching { it.close() } }
                        runCatching { model.close() }
                    }
                }
            }

            runCatching { env.close() }
            activeAcceleratorTag = if (isNativeReady()) TAG_NATIVE_JNI else TAG_LOCAL_Q8
            return activeAcceleratorTag
        }
    }

    /** Optionally runs the 64-dim INT8 LiteRT model to extract quantized modulation priors. */
    private fun runLiteRtGroovePriors(
        notes: IntArray,
        vels: IntArray,
        modeParam: Int,
        strength: Int,
        seed: Int,
    ): ByteArray? {
        synchronized(lock) {
            val model = compiledModel ?: return null
            val ins = inputBuffers
            val outs = outputBuffers
            if (ins.isEmpty() || outs.isEmpty()) return null
            return try {
                val feat = ByteArray(LITERT_IO_DIM)
                val n = minOf(notes.size, LITERT_IO_DIM)
                for (i in 0 until n) {
                    val v = if (notes[i] in 0..127 && vels[i] > 0) {
                        ((vels[i] - 64) * 2).coerceIn(-127, 127)
                    } else {
                        -96 + ((i * 7 + modeParam * 19 + seed) and 0x1F)
                    }
                    feat[i] = v.toByte()
                }
                for (i in n until LITERT_IO_DIM) {
                    feat[i] = (((strength - 50) * 2 + i * 5) and 0x7F).toByte()
                }
                ins[0].writeInt8(feat)
                model.run(ins, outs)
                outs[0].readInt8()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                runCatching { android.util.Log.w("SymbolicGrooveBridge", "LiteRT groove prior infer failed: ${e.message}") }
                null
            }
        }
    }

    /**
     * Runs `GROOVE2G` micro-timing (`-24..+24` ticks) & velocity (`1..127`) humanization.
     */
    fun humanizeGroove(
        steps: List<AiSeqStep>,
        style: GrooveStyle,
        strength: Int,
        seed: Int,
    ): GrooveHumanizeResult {
        val n = steps.size.coerceIn(1, MAX_STEPS)
        val notes = IntArray(n) { i -> steps[i].note }
        val vels = IntArray(n) { i -> steps[i].vel }
        val outVels = IntArray(n)
        val outNudges = IntArray(n)

        val t0 = System.nanoTime()
        val liteRtPriors = runLiteRtGroovePriors(notes, vels, style.id, strength, seed)
        val usedTag: String
        val activeCount: Int

        if (isNativeReady()) {
            val res = runCatching {
                nativeHumanizeGroove(notes, vels, style.id, strength, seed, outVels, outNudges)
            }.getOrElse { -1 }
            if (res >= 0) {
                activeCount = res
                usedTag = if (liteRtPriors != null) activeAcceleratorTag else TAG_NATIVE_JNI
            } else {
                activeCount = humanizeGrooveJvm(notes, vels, style.id, strength, seed, outVels, outNudges)
                usedTag = TAG_LOCAL_Q8
            }
        } else {
            activeCount = humanizeGrooveJvm(notes, vels, style.id, strength, seed, outVels, outNudges)
            usedTag = if (liteRtPriors != null) activeAcceleratorTag else TAG_LOCAL_Q8
        }

        // Blend subtle LiteRT INT8 prior modulation when LiteRT runtime produced a valid [64] vector
        if (liteRtPriors != null && liteRtPriors.size >= n && strength > 0) {
            for (i in 0 until n) {
                if (notes[i] in 0..127 && vels[i] > 0) {
                    val q = liteRtPriors[i].toInt()
                    val velAdj = (q / 32) * strength / 100
                    val tickAdj = (q / 48) * strength / 100
                    outVels[i] = (outVels[i] + velAdj).coerceIn(1, 127)
                    outNudges[i] = (outNudges[i] + tickAdj).coerceIn(-24, 24)
                }
            }
        }

        val elapsedUs = ((System.nanoTime() - t0) / 1000L).coerceAtLeast(1L)
        val outSteps = List(n) { i ->
            val src = steps[i]
            val active = src.note in 0..127 && outVels[i] > 0
            src.copy(
                vel = if (active) outVels[i].coerceIn(1, 127) else 0,
                nudge = if (active) outNudges[i].coerceIn(-24, 24) else 0,
                inpainted = false,
            )
        }
        return GrooveHumanizeResult(
            steps = outSteps,
            activeCount = activeCount,
            acceleratorTag = usedTag,
            inferenceUs = elapsedUs,
        )
    }

    /**
     * Runs `INPAINT` on `[maskStart, maskEnd]`, preserving all unmasked steps bit-for-bit.
     */
    fun inpaintSteps(
        steps: List<AiSeqStep>,
        maskStart: Int,
        maskEnd: Int,
        rootPc: Int,
        scale: AiSeqScale,
        density: Int,
        seed: Int,
    ): InpaintResult {
        val n = steps.size.coerceIn(1, MAX_STEPS)
        val inNotes = IntArray(n) { i -> steps[i].note }
        val inVels = IntArray(n) { i -> steps[i].vel }
        val outNotes = IntArray(n)
        val outVels = IntArray(n)
        val outFlags = IntArray(n)

        val t0 = System.nanoTime()
        val liteRtPriors = runLiteRtGroovePriors(inNotes, inVels, scale.id, density, seed)
        val usedTag: String
        val filledCount: Int

        if (isNativeReady()) {
            val res = runCatching {
                nativeInpaintSteps(
                    inNotes,
                    inVels,
                    maskStart,
                    maskEnd,
                    rootPc,
                    scale.id,
                    density,
                    seed,
                    outNotes,
                    outVels,
                    outFlags,
                )
            }.getOrElse { -1 }
            if (res >= 0) {
                filledCount = res
                usedTag = if (liteRtPriors != null) activeAcceleratorTag else TAG_NATIVE_JNI
            } else {
                filledCount = inpaintStepsJvm(
                    inNotes, inVels, maskStart, maskEnd, rootPc, scale.id, density, 75, seed,
                    outNotes, outVels, outFlags,
                )
                usedTag = TAG_LOCAL_Q8
            }
        } else {
            filledCount = inpaintStepsJvm(
                inNotes, inVels, maskStart, maskEnd, rootPc, scale.id, density, 75, seed,
                outNotes, outVels, outFlags,
            )
            usedTag = if (liteRtPriors != null) activeAcceleratorTag else TAG_LOCAL_Q8
        }

        val elapsedUs = ((System.nanoTime() - t0) / 1000L).coerceAtLeast(1L)
        val lo = maskStart.coerceIn(0, n - 1)
        val hi = maskEnd.coerceIn(0, n - 1)
        val outSteps = List(n) { i ->
            val masked = i in lo..hi
            if (!masked) {
                // Bit-for-bit unmasked preservation
                steps[i].copy(
                    note = inNotes[i],
                    vel = inVels[i],
                    inpainted = false,
                )
            } else {
                val flags = outFlags[i]
                val active = (flags and FLAG_ACTIVE) != 0 && outNotes[i] in MIN_MIDI..MAX_MIDI && outVels[i] > 0
                AiSeqStep(
                    index = i,
                    note = if (active) outNotes[i] else -1,
                    vel = if (active) outVels[i].coerceIn(1, 127) else 0,
                    nudge = 0,
                    accent = (flags and FLAG_ACCENT) != 0,
                    slide = (flags and FLAG_SLIDE) != 0,
                    inpainted = true,
                )
            }
        }
        return InpaintResult(
            steps = outSteps,
            filledCount = filledCount,
            acceleratorTag = usedTag,
            inferenceUs = elapsedUs,
        )
    }

    /** Extracts a 16-step (nudges, velOffsets) pair to push directly into the C11 Core seqlock (`op 94 sub 35 sub 5`). */
    fun extractGrooveTensor16(steps: List<AiSeqStep>, style: GrooveStyle, strength: Int, seed: Int): Pair<IntArray, IntArray> {
        val res = humanizeGroove(steps.take(16), style, strength, seed)
        val nudges = IntArray(16) { i -> res.steps.getOrNull(i)?.nudge ?: 0 }
        val velOffs = IntArray(16) { i ->
            val src = steps.getOrNull(i)?.vel ?: 96
            val dst = res.steps.getOrNull(i)?.vel ?: src
            if (src > 0 && dst > 0) (dst - src).coerceIn(-63, 63) else 0
        }
        return nudges to velOffs
    }

    override fun close() {
        synchronized(lock) {
            releaseLiteRtLocked()
            activeAcceleratorTag = if (isNativeReady()) TAG_NATIVE_JNI else TAG_LOCAL_Q8
        }
    }

    private fun releaseLiteRtLocked() {
        inputBuffers.forEach { runCatching { it.close() } }
        outputBuffers.forEach { runCatching { it.close() } }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
        runCatching { environment?.close() }
        environment = null
    }

    companion object {
        const val MODEL_ASSET_NAME = "models/symbolic_groove_int8.tflite"
        const val MAX_MODEL_BYTES = 1_500_000
        const val MAX_STEPS = 64
        const val MIN_MIDI = 24
        const val MAX_MIDI = 108
        const val LITERT_IO_DIM = 64

        const val FLAG_ACTIVE = 1 shl 0
        const val FLAG_ACCENT = 1 shl 1
        const val FLAG_SLIDE = 1 shl 2
        const val FLAG_INPAINTED = 1 shl 3

        const val TAG_HEXAGON_NPU = "HEXAGON NPU"
        const val TAG_LITERT_GPU = "LITERT GPU"
        const val TAG_LITERT_CPU = "LITERT CPU"
        const val TAG_NATIVE_JNI = "NATIVE Q8"
        const val TAG_LOCAL_Q8 = "LOCAL Q8"

        val shared: SymbolicGrooveBridge by lazy { SymbolicGrooveBridge() }

        @Volatile
        private var nativeAttempted = false

        @Volatile
        private var nativeLoaded = false

        fun isNativeReady(): Boolean {
            if (!nativeAttempted) {
                synchronized(this) {
                    if (!nativeAttempted) {
                        nativeAttempted = true
                        nativeLoaded = try {
                            com.quixotic7.remotefm1.NativeLibs.loadCore()
                            true
                        } catch (e: UnsatisfiedLinkError) {
                            runCatching { android.util.Log.w("SymbolicGrooveBridge", "rfmcore unavailable: ${e.message}") }
                            false
                        }
                    }
                }
            }
            return nativeLoaded
        }

        @JvmStatic
        external fun nativeHumanizeGroove(
            notes: IntArray,
            vels: IntArray,
            style: Int,
            strength: Int,
            seed: Int,
            outVels: IntArray,
            outNudges: IntArray,
        ): Int

        @JvmStatic
        external fun nativeInpaintSteps(
            inNotes: IntArray,
            inVels: IntArray,
            maskStart: Int,
            maskEnd: Int,
            rootPc: Int,
            scaleId: Int,
            density: Int,
            seed: Int,
            outNotes: IntArray,
            outVels: IntArray,
            outFlags: IntArray,
        ): Int

        /** Validates `"TFL3"` FlatBuffer magic + root table/vtable bounds. Pure-JVM safe. */
        fun validateModelHeader(bytes: ByteArray): Boolean {
            if (bytes.size < 64) return false
            if (bytes[4].toInt().toChar() != 'T' ||
                bytes[5].toInt().toChar() != 'F' ||
                bytes[6].toInt().toChar() != 'L' ||
                bytes[7].toInt().toChar() != '3'
            ) {
                return false
            }
            val rootOffset = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            if (rootOffset < 8L || rootOffset >= (bytes.size - 4).toLong()) return false
            val soffset = ByteBuffer.wrap(bytes, rootOffset.toInt(), 4).order(ByteOrder.LITTLE_ENDIAN).int
            val vtablePos = rootOffset.toInt() - soffset
            return vtablePos in 8 until bytes.size
        }

        fun buildScaleMask(rootPc: Int, scaleId: Int): Int {
            val r = ((rootPc % 12) + 12) % 12
            val scale = AiSeqScale.fromId(scaleId)
            var mask = 0
            for (interval in scale.intervals) {
                mask = mask or (1 shl ((interval + r) % 12))
            }
            return mask
        }

        fun isTonalScale(scaleId: Int): Boolean = AiSeqScale.fromId(scaleId).isTonal

        fun snapNoteToScale(rawMidi: Int, rootPc: Int, scaleId: Int): Int {
            val clamped = rawMidi.coerceIn(MIN_MIDI, MAX_MIDI)
            val mask = buildScaleMask(rootPc, scaleId)
            if ((mask and (1 shl (clamped % 12))) != 0) return clamped
            for (d in 1..12) {
                val down = clamped - d
                val up = clamped + d
                val downOk = down >= MIN_MIDI && ((mask and (1 shl (down % 12))) != 0)
                val upOk = up <= MAX_MIDI && ((mask and (1 shl (up % 12))) != 0)
                if (downOk && upOk) {
                    return if (abs(down - 60) <= abs(up - 60)) down else up
                }
                if (downOk) return down
                if (upOk) return up
            }
            return clamped
        }

        // ---- Pure-JVM INT8 quantized fallback matching SymbolicGrooveEngine.cpp ----

        private const val IN_DIM = 12
        private const val HID_DIM = 16
        private const val OUT_DIM = 4

        private val STYLE_SWING_TICKS = arrayOf(
            intArrayOf(0, 14, 2, 16, 0, 14, 2, 15, 0, 14, 2, 16, 0, 14, 2, 15),
            intArrayOf(0, 18, 6, 15, 10, 17, 5, 19, 0, 16, 7, 14, 11, 18, 6, 20),
            intArrayOf(-4, 10, -2, 12, 4, 14, 6, 8, -3, 9, -5, 11, 5, 13, 3, -6),
            intArrayOf(0, 2, -1, 3, 0, 2, -1, 3, 0, 2, -1, 3, 0, 2, -1, 4),
            intArrayOf(0, 9, -4, -12, 3, 11, -3, -10, 0, 8, -5, -13, 4, 10, -4, -11),
        )

        private val STYLE_ACCENT_CURVE = arrayOf(
            intArrayOf(14, -14, 4, -10, 10, -12, 6, -8, 12, -14, 4, -10, 11, -12, 7, -6),
            intArrayOf(12, -22, -4, -16, 16, -20, -2, -18, 10, -22, -4, -14, 18, -19, 2, -16),
            intArrayOf(10, -10, 8, -6, 6, -8, 12, -4, 9, -11, 7, -5, 8, -7, 14, -3),
            intArrayOf(16, -6, 12, -4, 14, -6, 12, -2, 16, -6, 12, -4, 14, -5, 13, 4),
            intArrayOf(14, -12, 6, 15, -4, -14, 10, -8, 12, -12, 8, 16, -4, -10, 12, 8),
        )

        private val METRIC_SALIENCE = intArrayOf(100, 32, 68, 44, 86, 34, 72, 48, 92, 30, 66, 46, 84, 36, 74, 54)
        private val STYLE_SIN = intArrayOf(0, 74, 120, -74, -120)
        private val STYLE_COS = intArrayOf(127, 103, -40, 103, -40)

        private fun mixHash32(x0: UInt): UInt {
            var x = x0
            x = x xor (x shr 16)
            x *= 0x7FEB352Du
            x = x xor (x shr 15)
            x *= 0x846CA68Bu
            x = x xor (x shr 16)
            return x
        }

        private fun hashToQ8(seed: Int, a: Int, b: Int, c: Int): Int {
            val h = mixHash32(
                seed.toUInt() xor
                    (a.toUInt() * 0x9E3779B9u) xor
                    (b.toUInt() * 0x85EBCA6Bu) xor
                    (c.toUInt() * 0xC2B2AE35u),
            )
            return ((h and 0xFFu).toInt() - 128).coerceIn(-127, 127)
        }

        private val DEFAULT_W1 = IntArray(HID_DIM * IN_DIM) { idx ->
            val j = idx / IN_DIM
            val i = idx % IN_DIM
            val s = mixHash32(0xA511E9B3u xor (j * 31 + i * 17).toUInt())
            var v = (s % 161u).toInt() - 80
            if ((j % 4) == (i % 4)) v += if (v >= 0) 28 else -28
            v.coerceIn(-127, 127)
        }

        private val DEFAULT_B1 = IntArray(HID_DIM) { j ->
            if (j % 3 == 0) 18 else if (j % 2 == 0) 6 else -8
        }

        private val DEFAULT_W2 = IntArray(OUT_DIM * HID_DIM) { idx ->
            val k = idx / HID_DIM
            val j = idx % HID_DIM
            val s = mixHash32(0x3C6EF372u xor (k * 43 + j * 13).toUInt())
            val sign = if (((j + k) and 1) == 0) 1 else -1
            val mag = 24 + (s % 72u).toInt()
            (sign * mag).coerceIn(-127, 127)
        }

        private val DEFAULT_B2 = intArrayOf(0, 0, 8, 12)

        private fun runInt8MlpJvm(feat: IntArray): IntArray {
            val hid = IntArray(HID_DIM)
            for (j in 0 until HID_DIM) {
                var acc = DEFAULT_B1[j] shl 6
                val off = j * IN_DIM
                for (i in 0 until IN_DIM) {
                    acc += DEFAULT_W1[off + i] * feat[i]
                }
                hid[j] = (acc shr 7).coerceIn(0, 127)
            }
            val out = IntArray(OUT_DIM)
            for (k in 0 until OUT_DIM) {
                var acc = DEFAULT_B2[k] shl 6
                val off = k * HID_DIM
                for (j in 0 until HID_DIM) {
                    acc += DEFAULT_W2[off + j] * hid[j]
                }
                out[k] = (acc shr 7).coerceIn(-127, 127)
            }
            return out
        }

        fun humanizeGrooveJvm(
            notes: IntArray,
            vels: IntArray,
            style: Int,
            strength: Int,
            seed: Int,
            outVels: IntArray,
            outNudges: IntArray,
        ): Int {
            val n = minOf(notes.size, vels.size, outVels.size, outNudges.size, MAX_STEPS)
            val st = style.coerceIn(0, GrooveStyle.entries.lastIndex)
            val str = strength.coerceIn(0, 100)
            var activeCount = 0
            var prevActiveNote = 60

            for (i in 0 until n) {
                val note = notes[i]
                val vel = vels[i]
                if (note !in 0..127 || vel <= 0) {
                    outVels[i] = 0
                    outNudges[i] = 0
                    continue
                }
                activeCount++
                val step16 = i and 15
                val baseVel = vel.coerceIn(1, 127)
                val accent = baseVel >= 110
                val feat = intArrayOf(
                    step16 * 16 - 120,
                    if ((step16 and 1) != 0) 127 else -127,
                    if ((step16 and 3) == 0) 127 else if ((step16 and 3) == 2) 48 else -96,
                    if ((step16 and 7) == 0) 127 else -64,
                    STYLE_SIN[st],
                    STYLE_COS[st],
                    ((baseVel - 64) * 2).coerceIn(-127, 127),
                    ((note % 12) * 21 - 115).coerceIn(-127, 127),
                    if (accent) 96 else -40,
                    ((note - prevActiveNote) * 6).coerceIn(-127, 127),
                    hashToQ8(seed, i, st, 1),
                    hashToQ8(seed, i, note, 2),
                )
                val scores = runInt8MlpJvm(feat)
                val swingBase = STYLE_SWING_TICKS[st][step16]
                val accentBase = STYLE_ACCENT_CURVE[st][step16]
                val jitterTicks = when (st) {
                    GrooveStyle.TIGHT_TECHNO.id -> scores[1] / 64
                    GrooveStyle.JAZZ_RUBATO.id -> scores[1] / 14
                    else -> scores[1] / 22
                }
                val velJitter = if (st == GrooveStyle.NEO_SOUL.id) scores[0] / 9 else scores[0] / 12
                val fullSwing = (swingBase + jitterTicks).coerceIn(-24, 24)
                val fullAccent = (accentBase + velJitter + (if (accent) 10 else 0)).coerceIn(-32, 32)
                val scaledNudge = (fullSwing * str + (if (fullSwing >= 0) 50 else -50)) / 100
                val scaledVelDelta = (fullAccent * str + (if (fullAccent >= 0) 50 else -50)) / 100
                outNudges[i] = if (str == 0) 0 else scaledNudge.coerceIn(-24, 24)
                outVels[i] = if (str == 0) baseVel else (baseVel + scaledVelDelta).coerceIn(1, 127)
                prevActiveNote = note
            }
            return activeCount
        }

        fun inpaintStepsJvm(
            inNotes: IntArray,
            inVels: IntArray,
            maskStart: Int,
            maskEnd: Int,
            rootPc: Int,
            scaleId: Int,
            density: Int,
            strength: Int,
            seed: Int,
            outNotes: IntArray,
            outVels: IntArray,
            outFlags: IntArray,
        ): Int {
            val n = minOf(inNotes.size, inVels.size, outNotes.size, outVels.size, outFlags.size, MAX_STEPS)
            if (n <= 0) return 0
            val mStart = maskStart.coerceIn(0, n - 1)
            val mEnd = maskEnd.coerceIn(0, n - 1)
            val rPc = ((rootPc % 12) + 12) % 12
            val sId = scaleId.coerceIn(0, AiSeqScale.entries.lastIndex)
            val dens = density.coerceIn(10, 100)
            val str = strength.coerceIn(0, 100)

            for (i in 0 until n) {
                outNotes[i] = inNotes[i]
                outVels[i] = inVels[i]
                val active = inNotes[i] in 0..127 && inVels[i] > 0
                outFlags[i] = if (active) FLAG_ACTIVE else 0
            }
            if (mStart > mEnd) return 0

            val scaleMask = buildScaleMask(rPc, sId)
            val scaleNotes = ArrayList<Int>(64)
            for (midi in MIN_MIDI..MAX_MIDI) {
                if ((scaleMask and (1 shl (midi % 12))) != 0) scaleNotes.add(midi)
            }
            if (scaleNotes.isEmpty()) scaleNotes.add(60 + rPc)

            fun findScaleIdx(midi: Int): Int {
                val snapped = snapNoteToScale(midi, rPc, sId)
                var bestIdx = 0
                var bestDiff = Int.MAX_VALUE
                for (idx in scaleNotes.indices) {
                    val d = abs(scaleNotes[idx] - snapped)
                    if (d < bestDiff) {
                        bestDiff = d
                        bestIdx = idx
                    }
                }
                return bestIdx
            }

            var prevAnchor = -1
            for (i in (mStart - 1) downTo 0) {
                if (inNotes[i] in 0..127 && inVels[i] > 0) {
                    prevAnchor = inNotes[i]
                    break
                }
            }
            var nextAnchor = -1
            for (i in (mEnd + 1) until n) {
                if (inNotes[i] in 0..127 && inVels[i] > 0) {
                    nextAnchor = inNotes[i]
                    break
                }
            }

            val defaultHome = snapNoteToScale(60 + rPc, rPc, sId)
            val startRef = when {
                prevAnchor >= 0 -> snapNoteToScale(prevAnchor, rPc, sId)
                nextAnchor >= 0 -> snapNoteToScale(nextAnchor, rPc, sId)
                else -> defaultHome
            }
            val endRef = if (nextAnchor >= 0) snapNoteToScale(nextAnchor, rPc, sId) else startRef

            var cursorScaleIdx = findScaleIdx(startRef)
            val endScaleIdx = findScaleIdx(endRef)
            val minAnchorIdx = findScaleIdx((startRef - 12).coerceIn(MIN_MIDI, MAX_MIDI))
            val maxAnchorIdx = findScaleIdx((startRef + 12).coerceIn(MIN_MIDI, MAX_MIDI))

            var strongestStep = mStart
            var strongestSal = -1
            for (i in mStart..mEnd) {
                val sal = METRIC_SALIENCE[i and 15]
                if (sal > strongestSal) {
                    strongestSal = sal
                    strongestStep = i
                }
            }

            var filledCount = 0
            val maskLen = (mEnd - mStart) + 1
            for (i in mStart..mEnd) {
                val step16 = i and 15
                val salience = METRIC_SALIENCE[step16]
                val feat = intArrayOf(
                    step16 * 16 - 120,
                    if ((step16 and 1) != 0) 127 else -127,
                    if ((step16 and 3) == 0) 127 else -64,
                    ((dens - 50) * 2).coerceIn(-127, 127),
                    (rPc * 20 - 110).coerceIn(-127, 127),
                    (sId * 16 - 120).coerceIn(-127, 127),
                    ((str - 50) * 2).coerceIn(-127, 127),
                    ((scaleNotes[cursorScaleIdx] - 60) * 4).coerceIn(-127, 127),
                    ((endScaleIdx - cursorScaleIdx) * 16).coerceIn(-127, 127),
                    ((salience - 50) * 2).coerceIn(-127, 127),
                    hashToQ8(seed, i, sId, rPc + 11),
                    hashToQ8(seed xor 0x517CC1B7, i, dens, str + 7),
                )
                val scores = runInt8MlpJvm(feat)
                val jitter01 = (hashToQ8(seed, i, 77, dens) + 128) * 100 / 256
                val prob = ((dens * 75 + salience * 25) / 100 + scores[3] / 8).coerceIn(5, 100)
                var active = (dens >= 95) || (jitter01 < prob)
                if (!active && (i == strongestStep || i == mEnd) && filledCount == 0) active = true

                if (!active) {
                    outNotes[i] = -1
                    outVels[i] = 0
                    outFlags[i] = FLAG_INPAINTED
                    continue
                }

                val rawStep = scores[1] + feat[10] / 2
                var delta = when {
                    rawStep > 88 -> 3
                    rawStep > 46 -> 2
                    rawStep > 10 -> 1
                    rawStep < -88 -> -3
                    rawStep < -46 -> -2
                    rawStep < -10 -> -1
                    else -> 0
                }
                val posInMask = i - mStart
                if (maskLen >= 2 && posInMask * 2 >= maskLen) {
                    val diffToEnd = endScaleIdx - cursorScaleIdx
                    if (diffToEnd > 2 && delta < 1) delta = 1
                    else if (diffToEnd < -2 && delta > -1) delta = -1
                    else if (i == mEnd && abs(diffToEnd) <= 3 && str >= 40) {
                        delta = if (diffToEnd > 0) 1 else if (diffToEnd < 0) -1 else 0
                    }
                }
                if (str < 25) delta = delta.coerceIn(-1, 1)
                else if (str < 60) delta = delta.coerceIn(-2, 2)

                val nextIdx = (cursorScaleIdx + delta)
                    .coerceIn(minAnchorIdx, maxAnchorIdx)
                    .coerceIn(0, scaleNotes.lastIndex)
                val chosenMidi = scaleNotes[nextIdx].coerceIn(MIN_MIDI, MAX_MIDI)
                val chosenVel = (68 + (salience * 34) / 100 + scores[0] / 8).coerceIn(42, 124)
                val isAccent = (salience >= 84 && chosenVel >= 92) || (scores[2] > 60 && chosenVel >= 88)
                val isSlide = (filledCount > 0) && (abs(nextIdx - cursorScaleIdx) == 1) && (scores[2] > 24) && (str >= 50)

                var flags = FLAG_ACTIVE or FLAG_INPAINTED
                if (isAccent) flags = flags or FLAG_ACCENT
                if (isSlide) flags = flags or FLAG_SLIDE

                outNotes[i] = chosenMidi
                outVels[i] = chosenVel
                outFlags[i] = flags

                cursorScaleIdx = nextIdx
                filledCount++
            }
            return filledCount
        }
    }
}
