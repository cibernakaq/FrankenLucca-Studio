// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// #84 RAVE-AI LiteRT Neural Latent Bridge:
//   - Loads built-in `assets/models/rave_tiny_int8.tflite` (< 512 KB TFL3 FlatBuffer) or user-imported SAF `.tflite`
//   - Executes inference via Google AI Edge LiteRT CompiledModel (Hexagon NPU -> GPU -> CPU)
//   - Deterministic pure-Kotlin TFLite FlatBuffer INT8-dequantized MLP fallback (`LOCAL Q8`) for JVM tests & universal Android parity
//   - Injects continuous 16-D latent vector into native core lock-free via `PanelFeed.injectRaveLatent` -> `fl_rave_inject_latent`
package com.quixotic7.remotefm1.ai

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh

/** 8 neural timbre archetypes aligned 1:1 with `eng_rave_ai.c` (`N_RAVE_MODEL`). */
enum class RaveArchetype(val id: Int, val label: String) {
    VIOLIN(0, "VIOLIN"),
    TENOR(1, "TENOR"),
    GLASS(2, "GLASS"),
    TAKO(3, "TAKO"),
    SYNTH(4, "SYNTH"),
    GUITAR(5, "GUITAR"),
    BRASS(6, "BRASS"),
    CHOIR(7, "CHOIR");

    companion object {
        fun fromId(id: Int): RaveArchetype = entries.getOrElse(id.coerceIn(0, entries.lastIndex)) { VIOLIN }
    }
}

/** Normalized control state fed into `#84 RAVE-AI` latent encoder. */
data class RaveControlParams(
    val archetype: RaveArchetype = RaveArchetype.VIOLIN,
    val timbre: Float = 0.50f,
    val brightness: Float = 0.55f,
    val morph: Float = 0.35f,
    val warmth: Float = 0.50f,
    val jitter: Float = 0.15f,
    val harmonicTilt: Float = 0.50f,
    val formantShift: Float = 0.50f,
    val seed: Int = 1,
)

/** Result of one `#84 RAVE-AI` latent encoder pass. */
data class RaveInferenceResult(
    val latent16: FloatArray,
    val inferenceUs: Long,
    val acceleratorTag: String,
    val modelLabel: String,
    val injectedToCore: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RaveInferenceResult) return false
        return inferenceUs == other.inferenceUs &&
            acceleratorTag == other.acceleratorTag &&
            modelLabel == other.modelLabel &&
            injectedToCore == other.injectedToCore &&
            latent16.contentEquals(other.latent16)
    }

    override fun hashCode(): Int {
        var result = latent16.contentHashCode()
        result = 31 * result + inferenceUs.hashCode()
        result = 31 * result + acceleratorTag.hashCode()
        result = 31 * result + modelLabel.hashCode()
        result = 31 * result + injectedToCore.hashCode()
        return result
    }
}

/** Parsed INT8/FLOAT32 FULLY_CONNECTED layer extracted directly from a `.tflite` FlatBuffer. */
class TfliteFcLayer(
    val inDim: Int,
    val outDim: Int,
    val weightsQ8: ByteArray?,
    val weightsF32: FloatArray?,
    val weightScale: Float,
    val weightZeroPoint: Int,
    val biasF32: FloatArray,
    val fusedAct: Int, // 0=NONE, 1=RELU, 3=RELU6, 4=TANH
)

/** Parsed TFLite FlatBuffer MLP plan used by the deterministic `LOCAL Q8` fallback interpreter. */
class TfliteMlpPlan(
    val inDim: Int,
    val outDim: Int,
    val layers: List<TfliteFcLayer>,
) {
    fun run(features: FloatArray): FloatArray {
        var cur = FloatArray(inDim) { i ->
            val v = features.getOrElse(i) { 0f }
            if (v.isFinite()) v else 0f
        }
        for (layer in layers) {
            val next = FloatArray(layer.outDim)
            val wq = layer.weightsQ8
            val wf = layer.weightsF32
            val scale = layer.weightScale
            val zp = layer.weightZeroPoint
            val cols = layer.inDim
            for (r in 0 until layer.outDim) {
                var acc = layer.biasF32.getOrElse(r) { 0f }
                val rowOff = r * cols
                if (wq != null) {
                    var qDot = 0f
                    for (c in 0 until cols) {
                        val w = wq[rowOff + c].toInt() - zp
                        qDot += w * cur[c]
                    }
                    acc += qDot * scale
                } else if (wf != null) {
                    for (c in 0 until cols) {
                        acc += wf[rowOff + c] * cur[c]
                    }
                }
                next[r] = when (layer.fusedAct) {
                    1 -> if (acc < 0f) 0f else acc
                    3 -> acc.coerceIn(0f, 6f)
                    4 -> tanh(acc.toDouble()).toFloat()
                    else -> acc
                }
            }
            cur = next
        }
        return FloatArray(RaveNeuralBridge.LATENT_DIM) { i ->
            val raw = if (i < cur.size) cur[i] * 1.85f else 0f
            if (raw.isFinite()) raw.coerceIn(-3.0f, 3.0f) else 0f
        }
    }
}

/**
 * Thread-safe `#84 RAVE-AI` latent encoder runner backed by Google AI Edge LiteRT
 * (`Accelerator.NPU` -> `GPU` -> `CPU`) with a deterministic FlatBuffer INT8-dequantized MLP
 * interpreter fallback (`LOCAL Q8`) that works identically on Android and JVM unit tests.
 */
class RaveNeuralBridge : AutoCloseable {

    private val lock = Any()
    private var environment: Environment? = null
    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()
    private var parsedPlan: TfliteMlpPlan? = null
    private var modelHashSeed: Int = 0x52415645

    @Volatile
    var activeAcceleratorTag: String = TAG_LOCAL_Q8
        private set

    @Volatile
    var loadedModelLabel: String = DEFAULT_MODEL_LABEL
        private set

    @Volatile
    var loadedModelBytesCount: Int = 0
        private set

    @Volatile
    var isCustomModelLoaded: Boolean = false
        private set

    @Volatile
    var lastError: String? = null
        private set

    /**
     * Initializes LiteRT `CompiledModel` from [assetName] in [context] assets.
     * Safe to call with `null` in JVM unit tests (activates `LOCAL Q8` fallback).
     */
    fun initialize(context: Context?, assetName: String = MODEL_ASSET_NAME): String {
        synchronized(lock) {
            releaseNativeLocked()
            lastError = null
            isCustomModelLoaded = false
            loadedModelLabel = assetName.substringAfterLast('/')
            if (context == null) {
                parsedPlan = null
                loadedModelBytesCount = 0
                activeAcceleratorTag = TAG_LOCAL_Q8
                return activeAcceleratorTag
            }

            val bytes = runCatching {
                context.assets.open(assetName).use { it.readBytes() }
            }.getOrNull()

            if (bytes == null || !validateTfliteHeader(bytes)) {
                parsedPlan = null
                loadedModelBytesCount = 0
                activeAcceleratorTag = TAG_LOCAL_Q8
                lastError = "Missing or invalid RAVE TFLite asset ($assetName)"
                return activeAcceleratorTag
            }

            loadedModelBytesCount = bytes.size
            modelHashSeed = sha256Seed(bytes)
            parsedPlan = parseTfliteMlpPlan(bytes)

            val accel = tryInitLiteRtLocked(context) { opts, env ->
                CompiledModel.create(context.assets, assetName, opts, env)
            }
            activeAcceleratorTag = accel ?: TAG_LOCAL_Q8
            return activeAcceleratorTag
        }
    }

    /**
     * Loads a user-imported `.tflite` model (e.g., via SAF `OpenDocument`) into LiteRT and/or
     * the FlatBuffer INT8 fallback interpreter. Returns `true` when [bytes] has a valid `"TFL3"` header.
     */
    fun loadCustomModelBytes(context: Context?, bytes: ByteArray, displayName: String): Boolean {
        synchronized(lock) {
            if (!validateTfliteHeader(bytes)) {
                lastError = "Invalid .tflite FlatBuffer (missing TFL3 header)"
                return false
            }
            releaseNativeLocked()
            lastError = null
            isCustomModelLoaded = true
            loadedModelLabel = displayName.ifBlank { "custom_rave.tflite" }
            loadedModelBytesCount = bytes.size
            modelHashSeed = sha256Seed(bytes)
            parsedPlan = parseTfliteMlpPlan(bytes)

            if (context != null) {
                val cacheFile = runCatching {
                    File(context.cacheDir, "rave_user_active.tflite").apply { writeBytes(bytes) }
                }.getOrNull()
                if (cacheFile != null) {
                    val accel = tryInitLiteRtLocked(context) { opts, env ->
                        CompiledModel.create(cacheFile.absolutePath, opts, env)
                    }
                    activeAcceleratorTag = accel ?: TAG_LOCAL_Q8
                    return true
                }
            }
            activeAcceleratorTag = TAG_LOCAL_Q8
            return true
        }
    }

    fun resetToBuiltInModel(context: Context?): String = initialize(context, MODEL_ASSET_NAME)

    /** Runs one latent inference pass for [params], returning a bounded 16-D float vector in `[-3f, 3f]`. */
    fun inferLatent(params: RaveControlParams): RaveInferenceResult {
        val t0Ns = System.nanoTime()
        val features = buildFeatureVector(params)

        synchronized(lock) {
            val model = compiledModel
            val inBuf = inputBuffers.firstOrNull()
            val outBuf = outputBuffers.firstOrNull()
            if (model != null && inBuf != null && outBuf != null) {
                val ran = runCatching {
                    val inArr = inBuf.readFloat()
                    val writeArr = if (inArr.size == features.size) {
                        features
                    } else {
                        FloatArray(inArr.size) { idx -> features.getOrElse(idx) { 0f } }
                    }
                    inBuf.writeFloat(writeArr)
                    model.run(inputBuffers, outputBuffers)
                    val rawOut = outBuf.readFloat()
                    FloatArray(LATENT_DIM) { idx ->
                        val v = if (idx < rawOut.size) rawOut[idx] * 1.85f else 0f
                        if (v.isFinite()) v.coerceIn(-3.0f, 3.0f) else 0f
                    }
                }.getOrNull()
                if (ran != null) {
                    val us = ((System.nanoTime() - t0Ns) / 1000L).coerceAtLeast(1L)
                    return RaveInferenceResult(
                        latent16 = ran,
                        inferenceUs = us,
                        acceleratorTag = activeAcceleratorTag,
                        modelLabel = loadedModelLabel,
                    )
                }
            }

            val plan = parsedPlan
            val latent = if (plan != null) {
                plan.run(features)
            } else {
                fallbackDeterministicLatent(features, modelHashSeed, params.seed)
            }
            val us = ((System.nanoTime() - t0Ns) / 1000L).coerceAtLeast(1L)
            return RaveInferenceResult(
                latent16 = latent,
                inferenceUs = us,
                acceleratorTag = TAG_LOCAL_Q8,
                modelLabel = loadedModelLabel,
            )
        }
    }

    /** Runs inference for [params] and immediately injects the 16-D latent vector into [track] (`0..7`). */
    fun inferAndInject(
        params: RaveControlParams,
        track: Int,
        injectLatent: (track: Int, latent: FloatArray) -> Boolean,
    ): RaveInferenceResult {
        val res = inferLatent(params)
        val ok = injectLatent(track.coerceIn(0, 7), res.latent16)
        return res.copy(injectedToCore = ok)
    }

    /** Runs inference for [params] and immediately injects the 16-D latent vector (plus 64H+16N seqlock tensor when NPU is active) into [track] (`0..7`). */
    fun inferAndInject(params: RaveControlParams, track: Int, feed: PanelFeed): RaveInferenceResult {
        val t = track.coerceIn(0, 7)
        val res = inferAndInject(params, t) { tr, z -> feed.injectRaveLatent(tr, z) }
        val caps = HexagonAiCompanion.detectCapabilities()
        if (caps.raveNpu64hEnabled) {
            val h64 = FloatArray(64) { k ->
                val zVal = res.latent16[k % res.latent16.size]
                val roll = 1.0f / (1.0f + k * 0.08f)
                (kotlin.math.abs(zVal) * 0.48f * roll + 0.08f * roll).coerceIn(0f, 1.5f)
            }
            val n16 = FloatArray(16) { b ->
                val zVal = res.latent16[b % res.latent16.size]
                (kotlin.math.abs(zVal) * 0.22f).coerceIn(0f, 0.9f)
            }
            val disp = (0.18f + 0.32f * params.harmonicTilt).coerceIn(0f, 1f)
            feed.injectRaveSpectral64(t, h64, n16, disp)
        }
        return res
    }

    override fun close() {
        synchronized(lock) {
            releaseNativeLocked()
        }
    }

    private fun tryInitLiteRtLocked(
        context: Context,
        createModel: (CompiledModel.Options, Environment) -> CompiledModel,
    ): String? {
        val env = try {
            Environment.create(context)
        } catch (e: Exception) {
            runCatching { android.util.Log.w("RaveNeuralBridge", "LiteRT Environment.create failed: ${e.message}") }
            return null
        }

        val candidates = listOf(
            Accelerator.NPU to TAG_HEXAGON_NPU,
            Accelerator.GPU to TAG_LITERT_GPU,
            Accelerator.CPU to TAG_LITERT_CPU,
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
                createModel(opts, env)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                runCatching { android.util.Log.w("RaveNeuralBridge", "LiteRT model skipped ($tag): ${e.message}") }
                null
            }
            if (model != null) {
                val bound = runCatching {
                    val ins = model.createInputBuffers()
                    val outs = model.createOutputBuffers()
                    if (ins.isEmpty() || outs.isEmpty()) {
                        ins.forEach { runCatching { it.close() } }
                        outs.forEach { runCatching { it.close() } }
                        false
                    } else {
                        environment = env
                        compiledModel = model
                        inputBuffers = ins
                        outputBuffers = outs
                        true
                    }
                }.getOrElse { false }
                if (bound) return tag
                runCatching { model.close() }
            }
        }
        runCatching { env.close() }
        return null
    }

    private fun releaseNativeLocked() {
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
        const val MODEL_ASSET_NAME = "models/rave_tiny_int8.tflite"
        const val DEFAULT_MODEL_LABEL = "rave_tiny_int8.tflite"
        const val MAX_MODEL_BYTES = 512 * 1024
        const val FEATURE_DIM = 16
        const val LATENT_DIM = 16

        const val TAG_HEXAGON_NPU = "HEXAGON NPU (QNN HTP)"
        const val TAG_LITERT_GPU = "LITERT GPU"
        const val TAG_LITERT_CPU = "LITERT CPU"
        const val TAG_LOCAL_Q8 = "LOCAL Q8"

        private const val TENSOR_FLOAT32 = 0
        private const val TENSOR_INT8 = 9
        private const val OP_FULLY_CONNECTED = 9
        private const val OPT_FULLY_CONNECTED = 8

        /** Returns true iff [bytes] starts with a valid TFLite `"TFL3"` FlatBuffer header and sane root offset. */
        fun validateTfliteHeader(bytes: ByteArray): Boolean {
            if (bytes.size < 16) return false
            if (bytes[4] != 'T'.code.toByte() ||
                bytes[5] != 'F'.code.toByte() ||
                bytes[6] != 'L'.code.toByte() ||
                bytes[7] != '3'.code.toByte()
            ) {
                return false
            }
            val root = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
            return root in 8 until bytes.size - 4
        }

        /** Maps [RaveControlParams] into the 16-element normalized feature vector expected by `rave_tiny_int8.tflite`. */
        fun buildFeatureVector(params: RaveControlParams): FloatArray {
            val f = FloatArray(FEATURE_DIM)
            f[params.archetype.id.coerceIn(0, 7)] = 1.0f
            f[8] = (params.timbre.coerceIn(0f, 1f) * 2f) - 1f
            f[9] = (params.brightness.coerceIn(0f, 1f) * 2f) - 1f
            f[10] = (params.morph.coerceIn(0f, 1f) * 2f) - 1f
            f[11] = (params.warmth.coerceIn(0f, 1f) * 2f) - 1f
            f[12] = (params.jitter.coerceIn(0f, 1f) * 2f) - 1f
            f[13] = (params.harmonicTilt.coerceIn(0f, 1f) * 2f) - 1f
            f[14] = (params.formantShift.coerceIn(0f, 1f) * 2f) - 1f
            f[15] = sin(params.seed.toDouble() * 0.73).toFloat()
            return f
        }

        /** Parses a `FULLY_CONNECTED` MLP chain from a `"TFL3"` FlatBuffer without native dependencies. */
        fun parseTfliteMlpPlan(bytes: ByteArray): TfliteMlpPlan? {
            if (!validateTfliteHeader(bytes)) return null
            return runCatching {
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val root = bb.getInt(0)

                fun fieldOff(tbl: Int, slot: Int): Int {
                    val vt = tbl - bb.getInt(tbl)
                    if (vt < 0 || vt + 4 > bytes.size) return 0
                    val vtLen = bb.getShort(vt).toInt() and 0xFFFF
                    if (4 + 2 * slot >= vtLen) return 0
                    val rel = bb.getShort(vt + 4 + 2 * slot).toInt() and 0xFFFF
                    return if (rel == 0) 0 else tbl + rel
                }

                fun readOffsetVector(tbl: Int, slot: Int): IntArray {
                    val f = fieldOff(tbl, slot)
                    if (f == 0) return IntArray(0)
                    val vec = f + bb.getInt(f)
                    val cnt = bb.getInt(vec)
                    return IntArray(cnt) { i ->
                        val elem = vec + 4 + 4 * i
                        elem + bb.getInt(elem)
                    }
                }

                fun readInt32Vector(tbl: Int, slot: Int): IntArray {
                    val f = fieldOff(tbl, slot)
                    if (f == 0) return IntArray(0)
                    val vec = f + bb.getInt(f)
                    val cnt = bb.getInt(vec)
                    return IntArray(cnt) { i -> bb.getInt(vec + 4 + 4 * i) }
                }

                fun readFloat32Vector(tbl: Int, slot: Int): FloatArray {
                    val f = fieldOff(tbl, slot)
                    if (f == 0) return FloatArray(0)
                    val vec = f + bb.getInt(f)
                    val cnt = bb.getInt(vec)
                    return FloatArray(cnt) { i -> bb.getFloat(vec + 4 + 4 * i) }
                }

                fun readInt64Vector(tbl: Int, slot: Int): LongArray {
                    val f = fieldOff(tbl, slot)
                    if (f == 0) return LongArray(0)
                    val vec = f + bb.getInt(f)
                    val cnt = bb.getInt(vec)
                    return LongArray(cnt) { i -> bb.getLong(vec + 4 + 8 * i) }
                }

                fun readBufferBytes(bufTbl: Int): ByteArray? {
                    val f = fieldOff(bufTbl, 0)
                    if (f == 0) return null
                    val vec = f + bb.getInt(f)
                    val cnt = bb.getInt(vec)
                    return bytes.copyOfRange(vec + 4, vec + 4 + cnt)
                }

                val opcodeTbls = readOffsetVector(root, 1)
                val subgraphTbls = readOffsetVector(root, 2)
                val bufferTbls = readOffsetVector(root, 4)
                if (subgraphTbls.isEmpty()) return null

                val opcodeBuiltins = IntArray(opcodeTbls.size) { idx ->
                    val oc = opcodeTbls[idx]
                    val f3 = fieldOff(oc, 3)
                    val bc = if (f3 != 0) bb.getInt(f3) else 0
                    if (bc != 0) bc else {
                        val f0 = fieldOff(oc, 0)
                        if (f0 != 0) bb.get(f0).toInt() else 0
                    }
                }

                val sg = subgraphTbls[0]
                val tensorTbls = readOffsetVector(sg, 0)
                val sgInputs = readInt32Vector(sg, 1)
                val sgOutputs = readInt32Vector(sg, 2)
                val opTbls = readOffsetVector(sg, 3)
                if (sgInputs.isEmpty() || sgOutputs.isEmpty() || opTbls.isEmpty()) return null

                val layers = ArrayList<TfliteFcLayer>(opTbls.size)
                for (op in opTbls) {
                    val fCodeIdx = fieldOff(op, 0)
                    val ocIdx = if (fCodeIdx != 0) bb.getInt(fCodeIdx) else 0
                    if (opcodeBuiltins.getOrElse(ocIdx) { -1 } != OP_FULLY_CONNECTED) return null

                    val opIns = readInt32Vector(op, 1)
                    if (opIns.size < 2) return null
                    val wTbl = tensorTbls[opIns[1]]
                    val wShape = readInt32Vector(wTbl, 0)
                    if (wShape.size != 2) return null
                    val outDim = wShape[0]
                    val inDim = wShape[1]
                    val wType = fieldOff(wTbl, 1).let { if (it != 0) bb.get(it).toInt() and 0xFF else 0 }
                    val wBufIdx = fieldOff(wTbl, 2).let { if (it != 0) bb.getInt(it) else 0 }
                    val wRaw = readBufferBytes(bufferTbls[wBufIdx]) ?: return null

                    var scale = 1.0f
                    var zp = 0
                    val qOff = fieldOff(wTbl, 4)
                    if (qOff != 0) {
                        val qTbl = qOff + bb.getInt(qOff)
                        val scales = readFloat32Vector(qTbl, 2)
                        val zps = readInt64Vector(qTbl, 3)
                        if (scales.isNotEmpty()) scale = scales[0]
                        if (zps.isNotEmpty()) zp = zps[0].toInt()
                    }

                    val wQ8: ByteArray?
                    val wF32: FloatArray?
                    when (wType) {
                        TENSOR_INT8 -> {
                            if (wRaw.size < outDim * inDim) return null
                            wQ8 = wRaw
                            wF32 = null
                        }
                        TENSOR_FLOAT32 -> {
                            if (wRaw.size < outDim * inDim * 4) return null
                            val wbb = ByteBuffer.wrap(wRaw).order(ByteOrder.LITTLE_ENDIAN)
                            wQ8 = null
                            wF32 = FloatArray(outDim * inDim) { wbb.getFloat() }
                        }
                        else -> return null
                    }

                    val biasF32 = if (opIns.size >= 3 && opIns[2] >= 0) {
                        val bTbl = tensorTbls[opIns[2]]
                        val bBufIdx = fieldOff(bTbl, 2).let { if (it != 0) bb.getInt(it) else 0 }
                        val bRaw = readBufferBytes(bufferTbls[bBufIdx])
                        if (bRaw != null && bRaw.size >= outDim * 4) {
                            val bbb = ByteBuffer.wrap(bRaw).order(ByteOrder.LITTLE_ENDIAN)
                            FloatArray(outDim) { bbb.getFloat() }
                        } else {
                            FloatArray(outDim)
                        }
                    } else {
                        FloatArray(outDim)
                    }

                    val optType = fieldOff(op, 3).let { if (it != 0) bb.get(it).toInt() and 0xFF else 0 }
                    var fusedAct = 0
                    if (optType == OPT_FULLY_CONNECTED) {
                        val optOff = fieldOff(op, 4)
                        if (optOff != 0) {
                            val optTbl = optOff + bb.getInt(optOff)
                            val actOff = fieldOff(optTbl, 0)
                            if (actOff != 0) fusedAct = bb.get(actOff).toInt()
                        }
                    }

                    layers.add(TfliteFcLayer(inDim, outDim, wQ8, wF32, scale, zp, biasF32, fusedAct))
                }

                if (layers.isEmpty()) return null
                TfliteMlpPlan(
                    inDim = layers.first().inDim,
                    outDim = layers.last().outDim,
                    layers = layers,
                )
            }.getOrNull()
        }

        private fun sha256Seed(bytes: ByteArray): Int {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return ((digest[0].toInt() and 0xFF) shl 24) or
                ((digest[1].toInt() and 0xFF) shl 16) or
                ((digest[2].toInt() and 0xFF) shl 8) or
                (digest[3].toInt() and 0xFF)
        }

        private fun fallbackDeterministicLatent(features: FloatArray, modelSeed: Int, ctrlSeed: Int): FloatArray {
            val phase = ((modelSeed xor (ctrlSeed * 0x45D9F3B)) and 0xFFFF) / 65535f * (2f * PI.toFloat())
            return FloatArray(LATENT_DIM) { z ->
                var acc = 0f
                for (i in features.indices) {
                    acc += features[i] * sin(((z + 1) * (i + 1) * 0.31f + phase).toDouble()).toFloat() * 0.45f
                }
                (tanh(acc.toDouble()).toFloat() * 1.85f).coerceIn(-3.0f, 3.0f)
            }
        }
    }
}
