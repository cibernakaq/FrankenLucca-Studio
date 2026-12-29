// SPDX-License-Identifier: Apache-2.0
// Copyright (C) 2026 RemoteFM1 contributors
// Real Google AI Edge LiteRT + Qualcomm QNN Hexagon HTP NPU runtime runner with
// graceful GPU -> CPU -> deterministic INT8-quantized SIREN + DDSP modal fallback.
package com.quixotic7.remotefm1.ai

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/** Request parameters for generating a 32-node neural wavetable + 24-mode DDSP bank. */
data class NeuralWtRequest(
    val modelId: Int = 0,
    val morph: Int = 50,
    val drive: Int = 35,
    val latent4: FloatArray = floatArrayOf(0.25f, -0.15f, 0.40f, 0.10f),
    val seed: Int = 1,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NeuralWtRequest) return false
        return modelId == other.modelId &&
            morph == other.morph &&
            drive == other.drive &&
            seed == other.seed &&
            latent4.contentEquals(other.latent4)
    }

    override fun hashCode(): Int {
        var result = modelId
        result = 31 * result + morph
        result = 31 * result + drive
        result = 31 * result + latent4.contentHashCode()
        result = 31 * result + seed
        return result
    }
}

/**
 * Output of [HexagonQnnRunner.generateNeuralWavetable32]:
 * - [nodes32]: 32 signed wavetable control nodes in `[-1f, +1f]`
 * - [modalAmps24]: 24 DDSP modal partial amplitudes in `[0f, 1f]`
 * - [modalDecays24]: 24 DDSP modal partial decay coefficients in `[0.05f, 1f]`
 * - [inferenceUs]: measured inference latency in microseconds
 * - [acceleratorTag]: `"HEXAGON NPU (QNN HTP)"`, `"LITERT"`, or `"LOCAL Q8"`
 */
data class NeuralWtResult(
    val nodes32: FloatArray,
    val modalAmps24: FloatArray,
    val modalDecays24: FloatArray,
    val inferenceUs: Long,
    val acceleratorTag: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NeuralWtResult) return false
        return inferenceUs == other.inferenceUs &&
            acceleratorTag == other.acceleratorTag &&
            nodes32.contentEquals(other.nodes32) &&
            modalAmps24.contentEquals(other.modalAmps24) &&
            modalDecays24.contentEquals(other.modalDecays24)
    }

    override fun hashCode(): Int {
        var result = nodes32.contentHashCode()
        result = 31 * result + modalAmps24.contentHashCode()
        result = 31 * result + modalDecays24.contentHashCode()
        result = 31 * result + inferenceUs.hashCode()
        result = 31 * result + acceleratorTag.hashCode()
        return result
    }
}

/**
 * Thread-safe on-device neural wavetable & DDSP modal predictor backed by Google AI Edge LiteRT
 * `CompiledModel` (`Accelerator.NPU` via `litert-npu-runtime-qualcomm` -> `GPU` -> `CPU`) with a
 * zero-dependency deterministic INT8-quantized SIREN + DDSP modal fallback (`LOCAL Q8`) that
 * executes cleanly on both Android devices and desktop JVM unit tests.
 */
class HexagonQnnRunner : AutoCloseable {

    private val lock = Any()
    private var environment: Environment? = null
    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()

    @Volatile
    var activeAcceleratorTag: String = TAG_LOCAL_Q8
        private set

    @Volatile
    var loadedModelChecksumHex: String? = null
        private set

    /**
     * Initializes LiteRT `CompiledModel` from [MODEL_ASSET_NAME] in [context] assets.
     * Safe to call with `null` (selects `LOCAL Q8`); never throws on JVM unit tests or devices
     * lacking NPU/GPU/JNI native libraries.
     */
    fun initialize(context: Context?, assetName: String = MODEL_ASSET_NAME): String {
        synchronized(lock) {
            releaseNativeLocked()
            if (context == null) {
                activeAcceleratorTag = TAG_LOCAL_Q8
                loadedModelChecksumHex = null
                return activeAcceleratorTag
            }

            val modelBytes = runCatching {
                context.assets.open(assetName).use { it.readBytes() }
            }.getOrNull()

            if (modelBytes == null || !validateModelHeader(modelBytes)) {
                activeAcceleratorTag = TAG_LOCAL_Q8
                loadedModelChecksumHex = null
                return activeAcceleratorTag
            }
            loadedModelChecksumHex = computeChecksumHex(modelBytes)

            val env = try {
                Environment.create(context)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                runCatching { android.util.Log.w("HexagonQnnRunner", "LiteRT Environment.create failed: ${e.message}") }
                activeAcceleratorTag = TAG_LOCAL_Q8
                return activeAcceleratorTag
            }

            val candidates = listOf(
                Accelerator.NPU to TAG_HEXAGON_NPU,
                Accelerator.GPU to TAG_LITERT,
                Accelerator.CPU to TAG_LITERT,
            )

            for ((accel, tag) in candidates) {
                val model = try {
                    val opts = CompiledModel.Options(accel).apply {
                        if (accel == Accelerator.NPU) {
                            disableAutoFallbackToCpu()
                            qualcommOptions = CompiledModel.QualcommOptions(
                                htpPerformanceMode = CompiledModel.QualcommOptions.HtpPerformanceMode.HIGH_PERFORMANCE,
                            )
                        } else if (accel == Accelerator.GPU) {
                            disableAutoFallbackToCpu()
                        }
                    }
                    CompiledModel.create(context.assets, assetName, opts, env)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    runCatching { android.util.Log.w("HexagonQnnRunner", "LiteRT CompiledModel skipped ($tag): ${e.message}") }
                    null
                }

                if (model != null) {
                    val ins = try {
                        model.createInputBuffers()
                    } catch (e: Exception) {
                        runCatching { android.util.Log.w("HexagonQnnRunner", "createInputBuffers failed ($tag): ${e.message}") }
                        emptyList()
                    }
                    val outs = try {
                        model.createOutputBuffers()
                    } catch (e: Exception) {
                        runCatching { android.util.Log.w("HexagonQnnRunner", "createOutputBuffers failed ($tag): ${e.message}") }
                        emptyList()
                    }
                    if (ins.isNotEmpty() && outs.isNotEmpty()) {
                        environment = env
                        compiledModel = model
                        inputBuffers = ins
                        outputBuffers = outs
                        activeAcceleratorTag = tag
                        return tag
                    } else {
                        runCatching { ins.forEach { it.close() } }
                        runCatching { outs.forEach { it.close() } }
                        runCatching { model.close() }
                    }
                }
            }

            runCatching { env.close() }
            activeAcceleratorTag = TAG_LOCAL_Q8
            return activeAcceleratorTag
        }
    }

    /**
     * Thread-safe neural wavetable + DDSP modal inference.
     * Always returns 32 finite control nodes in `[-1f, +1f]`, 24 modal amplitudes in `[0f, 1f]`,
     * and 24 modal decays in `[0.05f, 1f]`.
     */
    fun generateNeuralWavetable32(
        modelId: Int,
        morph: Int,
        drive: Int,
        latent4: FloatArray,
        seed: Int,
    ): NeuralWtResult {
        val cond = buildConditionVector(modelId, morph, drive, latent4, seed)
        val t0 = System.nanoTime()

        synchronized(lock) {
            val model = compiledModel
            val ins = inputBuffers
            val outs = outputBuffers
            if (model != null && ins.isNotEmpty() && outs.isNotEmpty()) {
                val litertResult = try {
                    ins[0].writeFloat(cond)
                    model.run(ins, outs)
                    val raw = outs[0].readFloat()
                    if (raw.size >= TOTAL_OUTPUT_FLOATS) {
                        val nodes = FloatArray(NUM_NODES) { idx ->
                            val v = raw[idx]
                            if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
                        }
                        val amps = FloatArray(NUM_MODES) { m ->
                            val v = raw[NUM_NODES + m]
                            val norm = if (v.isFinite()) 0.5f * (v + 1f) else 0f
                            norm.coerceIn(0f, 1f)
                        }
                        val decays = FloatArray(NUM_MODES) { m ->
                            val v = raw[NUM_NODES + NUM_MODES + m]
                            val norm = if (v.isFinite()) 0.05f + 0.95f * (0.5f * (v + 1f)) else 0.25f
                            norm.coerceIn(0.05f, 1f)
                        }
                        val nativeUs = (model.lastNativeInferenceDurationNanoseconds / 1000L)
                            .takeIf { it > 0L }
                            ?: ((System.nanoTime() - t0) / 1000L).coerceAtLeast(1L)
                        NeuralWtResult(
                            nodes32 = nodes,
                            modalAmps24 = amps,
                            modalDecays24 = decays,
                            inferenceUs = nativeUs,
                            acceleratorTag = activeAcceleratorTag,
                        )
                    } else {
                        null
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    runCatching { android.util.Log.w("HexagonQnnRunner", "LiteRT infer failed, falling back to LOCAL_Q8: ${e.message}") }
                    null
                }
                if (litertResult != null) return litertResult
            }
        }

        return predictLocalQ8(cond, modelId, morph, drive, seed, t0)
    }

    override fun close() {
        synchronized(lock) {
            releaseNativeLocked()
            activeAcceleratorTag = TAG_LOCAL_Q8
        }
    }

    private fun releaseNativeLocked() {
        for (b in inputBuffers) {
            runCatching { b.close() }
        }
        for (b in outputBuffers) {
            runCatching { b.close() }
        }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
        runCatching { environment?.close() }
        environment = null
    }

    companion object {
        const val MODEL_ASSET_NAME = "neural_inr_q8.tflite"
        const val TAG_HEXAGON_NPU = "HEXAGON NPU (QNN HTP)"
        const val TAG_LITERT = "LITERT"
        const val TAG_LOCAL_Q8 = "LOCAL Q8"

        const val NUM_COND_INPUTS = 8
        const val NUM_NODES = 32
        const val NUM_MODES = 24
        const val TOTAL_OUTPUT_FLOATS = NUM_NODES + NUM_MODES * 2

        private const val TFLITE_MAGIC = "TFL3"
        private const val SIREN_HIDDEN = 24

        val shared: HexagonQnnRunner by lazy { HexagonQnnRunner() }

        fun generateNeuralWavetable32(
            modelId: Int,
            morph: Int,
            drive: Int,
            latent4: FloatArray,
            seed: Int,
        ): NeuralWtResult = shared.generateNeuralWavetable32(modelId, morph, drive, latent4, seed)

        /**
         * Validates that [bytes] is a structurally plausible TFLite v3 FlatBuffer (`TFL3` magic at
         * offset `4..7`, valid root table offset within bounds). Safe for pure-JVM unit tests.
         */
        fun validateModelHeader(bytes: ByteArray): Boolean {
            if (bytes.size < 32) return false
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

        /** Computes a deterministic SHA-256 hex digest for model asset verification. */
        fun computeChecksumHex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                val v = b.toInt() and 0xFF
                sb.append("0123456789abcdef"[v ushr 4])
                sb.append("0123456789abcdef"[v and 0x0F])
            }
            return sb.toString()
        }

        // Deterministic INT8-quantized SIREN Layer 1 weights [SIREN_HIDDEN x NUM_COND_INPUTS]
        private val Q8_W1: ByteArray = ByteArray(SIREN_HIDDEN * NUM_COND_INPUTS) { idx ->
            val h = idx / NUM_COND_INPUTS
            val i = idx % NUM_COND_INPUTS
            val v = (78.0 * sin((h + 1) * (i + 1) * 0.61 + h * 0.29) +
                34.0 * cos((h + 2) * (i + 3) * 0.37)).toInt()
            v.coerceIn(-127, 127).toByte()
        }

        private val Q8_B1: ByteArray = ByteArray(SIREN_HIDDEN) { h ->
            (48.0 * sin((h + 1) * 0.73)).toInt().coerceIn(-127, 127).toByte()
        }

        // Deterministic INT8-quantized SIREN Layer 2 weights [NUM_NODES x SIREN_HIDDEN]
        private val Q8_W2: ByteArray = ByteArray(NUM_NODES * SIREN_HIDDEN) { idx ->
            val n = idx / SIREN_HIDDEN
            val h = idx % SIREN_HIDDEN
            val theta = 2.0 * Math.PI * n / NUM_NODES.toDouble()
            val harm = (h % 6) + 1
            val v = (82.0 * sin(harm * theta + h * 0.33) / kotlin.math.sqrt(harm.toDouble())).toInt()
            v.coerceIn(-127, 127).toByte()
        }

        // Deterministic INT8-quantized DDSP modal predictor weights [NUM_MODES x SIREN_HIDDEN]
        private val Q8_W_MODAL: ByteArray = ByteArray(NUM_MODES * SIREN_HIDDEN) { idx ->
            val m = idx / SIREN_HIDDEN
            val h = idx % SIREN_HIDDEN
            val v = (74.0 * cos((m + 1) * (h + 1) * 0.27) / (1.0 + 0.08 * m)).toInt()
            v.coerceIn(-127, 127).toByte()
        }

        private fun sanitizeUnit(v: Float): Float = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f

        private fun buildConditionVector(
            modelId: Int,
            morph: Int,
            drive: Int,
            latent4: FloatArray,
            seed: Int,
        ): FloatArray {
            val normModel = ((modelId and 7) - 3.5f) / 3.5f
            val normMorph = (morph.coerceIn(0, 100) / 50f) - 1f
            val normDrive = (drive.coerceIn(0, 100) / 50f) - 1f
            val l0 = sanitizeUnit(latent4.getOrElse(0) { 0f })
            val l1 = sanitizeUnit(latent4.getOrElse(1) { 0f })
            val l2 = sanitizeUnit(latent4.getOrElse(2) { 0f })
            val l3 = sanitizeUnit(latent4.getOrElse(3) { 0f })
            val seedNorm = (((seed and 0xFFFF) / 32767.5f) - 1f)
            return floatArrayOf(normModel, normMorph, normDrive, l0, l1, l2, l3, seedNorm)
        }

        private fun predictLocalQ8(
            cond: FloatArray,
            modelId: Int,
            morph: Int,
            drive: Int,
            seed: Int,
            t0Ns: Long,
        ): NeuralWtResult {
            val styleIdx = modelId and 7
            val morphF = morph.coerceIn(0, 100) / 100f
            val driveF = drive.coerceIn(0, 100) / 100f
            val seedPhase = ((seed * 2654435761L) and 0xFFFFL) / 65535f * (2f * Math.PI.toFloat())

            // Quantize conditioned input vector to INT8 [-127..127]
            val xQ8 = IntArray(NUM_COND_INPUTS) { i ->
                (cond[i].coerceIn(-1f, 1f) * 127f).toInt().coerceIn(-127, 127)
            }

            // SIREN Layer 1: sin(omega0 * (W1_q8 * x_q8 + b1_q8))
            val omega0 = 1.65f + styleIdx * 0.28f + morphF * 1.15f
            val hidden = FloatArray(SIREN_HIDDEN)
            val hiddenQ8 = IntArray(SIREN_HIDDEN)
            for (h in 0 until SIREN_HIDDEN) {
                var acc = Q8_B1[h].toInt() * 64
                val rowOff = h * NUM_COND_INPUTS
                for (i in 0 until NUM_COND_INPUTS) {
                    acc += Q8_W1[rowOff + i].toInt() * xQ8[i]
                }
                val pre = acc / (127f * 127f)
                val act = sin((omega0 * pre + h * 0.19f + seedPhase * 0.25f).toDouble()).toFloat()
                hidden[h] = act
                hiddenQ8[h] = (act * 127f).toInt().coerceIn(-127, 127)
            }

            // SIREN Layer 2 + Style Archetype Harmonic/Wavefold Shaping -> 32 signed control nodes
            val rawNodes = FloatArray(NUM_NODES)
            val driveGain = 1.0f + driveF * 2.6f
            var peak = 1e-4f
            for (n in 0 until NUM_NODES) {
                var acc = 0
                val rowOff = n * SIREN_HIDDEN
                for (h in 0 until SIREN_HIDDEN) {
                    acc += Q8_W2[rowOff + h].toInt() * hiddenQ8[h]
                }
                val nnComponent = acc / (127f * 127f * 2.4f)
                val phase = (2.0 * Math.PI * n / NUM_NODES.toDouble())
                val archWave = when (styleIdx) {
                    0 -> sin(phase) + morphF * 0.45 * sin(2.0 * phase) // Warm Sub / Tube
                    1 -> sin(phase + (1.4 + 2.2 * morphF) * sin(3.0 * phase)) // Metallic FM
                    2 -> sin(phase) * (0.55 + 0.45 * cos((2.0 + 4.0 * morphF) * phase)) // Formant Vocal
                    3 -> sin(phase * (1.0 + 2.5 * morphF)) + 0.35 * sin(5.0 * phase) // Acid Wavefold
                    4 -> 0.65 * sin(phase) + 0.45 * sin(2.76 * phase + morphF * 2.0) // Glass Bell
                    5 -> 0.50 * sin(phase) + 0.35 * sin(2.0 * phase) + (0.25 + 0.35 * morphF) * sin(4.0 * phase) // Organ
                    6 -> sin(phase) + 0.5 * morphF * cos(3.0 * phase) - 0.25 * sin(6.0 * phase) // Pluck String
                    else -> tanh((1.2 + 2.0 * morphF) * sin(phase) + 0.35 * sin(2.0 * phase)) // Sub-Bass Saturator
                }.toFloat()

                val mixed = (1f - 0.35f) * archWave + 0.35f * nnComponent
                val shaped = tanh((mixed * driveGain).toDouble()).toFloat()
                rawNodes[n] = if (shaped.isFinite()) shaped else 0f
                val a = abs(rawNodes[n])
                if (a > peak) peak = a
            }
            val normScale = if (peak > 1f) 1f / peak else 1f
            val nodes32 = FloatArray(NUM_NODES) { n ->
                (rawNodes[n] * normScale).coerceIn(-1f, 1f)
            }

            // DDSP 24-mode amplitude & decay predictor
            val modalAmps24 = FloatArray(NUM_MODES)
            val modalDecays24 = FloatArray(NUM_MODES)
            val rolloffExp = 0.65f + (1f - morphF) * 0.85f
            val brightnessTilt = 0.5f + 0.5f * driveF
            for (m in 0 until NUM_MODES) {
                var acc = 0
                val rowOff = m * SIREN_HIDDEN
                for (h in 0 until SIREN_HIDDEN) {
                    acc += Q8_W_MODAL[rowOff + h].toInt() * hiddenQ8[h]
                }
                val nnMod = 0.5f + 0.5f * tanh((acc / (127f * 127f * 1.8f)).toDouble()).toFloat()
                val harmonicDecay = 1f / (1f + m * 0.28f * rolloffExp)
                val formantBump = if (styleIdx == 2 && (m in 3..6 || m in 10..13)) 0.28f else 0f
                val metallicRing = if ((styleIdx == 1 || styleIdx == 4) && (m % 3 == 1)) 0.22f * morphF else 0f
                val amp = (harmonicDecay * (0.45f + 0.55f * nnMod) * (0.7f + 0.3f * brightnessTilt) + formantBump + metallicRing)
                modalAmps24[m] = if (amp.isFinite()) amp.coerceIn(0f, 1f) else 0f

                val baseDecay = 0.96f / (1f + m * (0.14f + (1f - morphF) * 0.10f))
                val styleDecayBoost = if (styleIdx == 4 || styleIdx == 1) 0.14f else 0f
                val dec = baseDecay + 0.12f * (nnMod - 0.5f) + styleDecayBoost
                modalDecays24[m] = if (dec.isFinite()) dec.coerceIn(0.05f, 1f) else 0.25f
            }

            val elapsedUs = ((System.nanoTime() - t0Ns) / 1000L).coerceAtLeast(1L)
            return NeuralWtResult(
                nodes32 = nodes32,
                modalAmps24 = modalAmps24,
                modalDecays24 = modalDecays24,
                inferenceUs = elapsedUs,
                acceleratorTag = TAG_LOCAL_Q8,
            )
        }
    }
}
