// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Offline NPU Studio Forge — Cancellable P5 (2..8 step Rectified Flow / Diffusion)
// & P6 (Rule-based G2P + F0 -> Acoustic -> closed -> Vocoder) multi-tensor LiteRT 2.4.1 runner.
package com.quixotic7.remotefm1.forge

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import java.io.Closeable
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

enum class ForgeDelegate(val label: String) {
    NPU("NPU"),
    GPU("GPU"),
    CPU("CPU"),
}

/** Default execution order: GPU (ML Drift, GPLv3-safe hardware accel) -> opportunistic NPU -> CPU (XNNPACK). */
val DEFAULT_FORGE_DELEGATE_ORDER: List<ForgeDelegate> = listOf(
    ForgeDelegate.GPU,
    ForgeDelegate.NPU,
    ForgeDelegate.CPU,
)

data class ForgeOneShotRequest(
    val prompt: String = "warm metallic pluck",
    val seed: Long = 1337L,
    val steps: Int = 4,
    val guidance: Float = 1.0f,
)

data class ForgeSingingRequest(
    val lyrics: String = "la la lu",
    val baseMidiNote: Int = 60,
    val bpm: Int = 120,
    val seed: Long = 1337L,
    val steps: Int = 4,
)

data class ForgeEncodedSinging(
    val phonemeIds: FloatArray,
    val durations: FloatArray,
    val f0Hz: FloatArray,
)

/** Deterministic EN/ES rule-based Grapheme-to-Phoneme + MIDI F0 encoder (zero external deps). */
object ForgeG2pEncoder {
    private val VOWELS = mapOf('a' to 1f, 'e' to 2f, 'i' to 3f, 'o' to 4f, 'u' to 5f)
    private val CONS = mapOf(
        'l' to 10f, 'm' to 11f, 'n' to 12f, 'r' to 13f, 's' to 14f, 't' to 15f,
        'k' to 16f, 'p' to 17f, 'b' to 18f, 'd' to 19f, 'f' to 20f, 'g' to 21f,
        'h' to 22f, 'j' to 23f, 'v' to 24f, 'w' to 25f, 'y' to 26f, 'z' to 27f, 'c' to 16f,
    )

    fun encode(req: ForgeSingingRequest, targetLen: Int = 128): ForgeEncodedSinging {
        val len = targetLen.coerceIn(16, 1024)
        val clean = req.lyrics.lowercase().filter { it in 'a'..'z' || it == ' ' }.ifBlank { "la" }
        val symbols = mutableListOf<Float>()
        val weights = mutableListOf<Float>()
        for (ch in clean) {
            when {
                ch == ' ' -> { symbols.add(0f); weights.add(0.4f) }
                ch in VOWELS -> { symbols.add(VOWELS[ch]!!); weights.add(2.0f) }
                ch in CONS -> { symbols.add(CONS[ch]!!); weights.add(0.8f) }
            }
        }
        if (symbols.isEmpty()) { symbols.add(10f); symbols.add(1f); weights.add(0.8f); weights.add(2.0f) }

        val wSum = weights.sum().coerceAtLeast(1e-3f)
        val totalSec = (60f / req.bpm.coerceIn(40, 220)) * 2f
        val baseF0 = (440.0 * 2.0.pow((req.baseMidiNote.coerceIn(36, 84) - 69) / 12.0)).toFloat()

        val phIds = FloatArray(len)
        val durs = FloatArray(len)
        val f0 = FloatArray(len)
        var acc = 0f
        var cur = 0
        for (i in 0 until len) {
            val pos = (i.toFloat() / len.toFloat()) * wSum
            while (cur + 1 < symbols.size && acc + weights[cur] < pos) {
                acc += weights[cur]
                cur++
            }
            phIds[i] = symbols[cur]
            durs[i] = (weights[cur] / wSum) * totalSec
            // Gentle singing vibrato around MIDI pitch
            val t = (i.toFloat() / len.toFloat()) * totalSec
            val vib = if (symbols[cur] in 1f..5f) (1f + 0.012f * kotlin.math.sin(2f * PI.toFloat() * 5.2f * t)) else 1f
            f0[i] = baseF0 * vib
        }
        return ForgeEncodedSinging(phIds, durs, f0)
    }

    /** Deterministic Box-Muller Gaussian latent noise $x_0 \sim \mathcal{N}(0, I)$. */
    fun sampleGaussianLatent(size: Int, seed: Long): FloatArray {
        val out = FloatArray(size.coerceAtLeast(1))
        var s = seed xor -0x61c8864680b583ebL
        fun nextU(): Float {
            s += -0x61c8864680b583ebL
            var z = s
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            z = z xor (z ushr 31)
            val u = ((z ushr 40) and 0xFFFFFFL).toFloat() / 16777216f
            return u.coerceIn(1e-6f, 0.999999f)
        }
        var i = 0
        while (i < out.size) {
            val u1 = nextU()
            val u2 = nextU()
            val mag = sqrt(-2.0 * ln(u1.toDouble())).toFloat()
            val th = (2.0 * PI * u2.toDouble()).toFloat()
            out[i] = mag * cos(th)
            if (i + 1 < out.size) out[i + 1] = mag * kotlin.math.sin(th)
            i += 2
        }
        return out
    }

    /** Deterministic hashed prompt conditioning vector normalized to unit RMS. */
    fun encodePromptConditioning(prompt: String, dim: Int = 64): FloatArray {
        val v = FloatArray(dim.coerceAtLeast(4))
        val tokens = prompt.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }.ifEmpty { listOf("synth") }
        for (tok in tokens) {
            var h = 2166136261u
            for (ch in tok) h = (h xor ch.code.toUInt()) * 16777619u
            for (k in 0 until 4) {
                val idx = ((h + k.toUInt() * 7919u).toInt() and Int.MAX_VALUE) % v.size
                val sign = if (((h shr k) and 1u) == 0u) 1f else -1f
                v[idx] += sign
            }
        }
        var rms = 0f
        for (x in v) rms += x * x
        val inv = if (rms > 1e-6f) 1f / sqrt(rms / v.size) else 1f
        return FloatArray(v.size) { (v[it] * inv).coerceIn(-4f, 4f) }
    }
}

interface ForgeModelHandle : Closeable {
    val delegate: ForgeDelegate
    fun runTensor(input: FloatArray, step: Int, totalSteps: Int): FloatArray
    fun runMultiTensor(inputs: Map<Int, FloatArray>, step: Int, totalSteps: Int): FloatArray =
        runTensor(inputs[0] ?: FloatArray(0), step, totalSteps)
}

interface ForgeInferenceBackend {
    fun openModel(
        modelFile: File,
        delegateOrder: List<ForgeDelegate> = DEFAULT_FORGE_DELEGATE_ORDER,
    ): ForgeModelHandle
}

data class SiliconDelegateProbe(
    val delegate: ForgeDelegate,
    val available: Boolean,
    val compileMs: Long,
    val inferMs: Long,
    val detail: String,
)

enum class SiliconVendor(val label: String) {
    QUALCOMM("qualcomm"),
    MEDIATEK("mediatek"),
    UNKNOWN("unknown"),
}

private val QUALCOMM_REGEX = Regex("qcom|qualcomm|\\bsm\\d|\\bsdm|\\bqcs", RegexOption.IGNORE_CASE)
private val MEDIATEK_REGEX = Regex("mediatek|dimensity|\\bmt\\d", RegexOption.IGNORE_CASE)

fun detectSiliconVendor(socLabel: String): SiliconVendor = when {
    QUALCOMM_REGEX.containsMatchIn(socLabel) -> SiliconVendor.QUALCOMM
    MEDIATEK_REGEX.containsMatchIn(socLabel) -> SiliconVendor.MEDIATEK
    else -> SiliconVendor.UNKNOWN
}

fun formatThrowableChain(ex: Throwable, maxLen: Int = 320): String =
    generateSequence(ex) { it.cause }
        .take(5)
        .map { t ->
            val m = t.message?.trim().orEmpty()
            if (m.isNotEmpty()) "${t.javaClass.simpleName}: $m" else t.javaClass.simpleName
        }
        .joinToString(" <- ")
        .take(maxLen)

fun probeVendorRuntimeLibs(
    nativeLibDir: String,
    extraDirs: List<File> = listOf(File("/vendor/lib64"), File("/odm/lib64"), File("/system/vendor/lib64")),
): String {
    val appLibs = runCatching {
        File(nativeLibDir).listFiles()
            ?.map { it.name }
            ?.filter { it.startsWith("libLiteRt") && it.endsWith(".so") }
            ?.sorted()
            .orEmpty()
    }.getOrDefault(emptyList())
    val targets = listOf("libQnnHtp.so", "libQnnSystem.so", "libcdsprpc.so", "libneuron_adapter.so")
    val foundVendor = targets.filter { name ->
        extraDirs.any { dir -> runCatching { File(dir, name).exists() }.getOrDefault(false) }
    }
    return "AppLibs=[${appLibs.joinToString(",")}] | VendorQnn=[${foundVendor.joinToString(",")}]"
}

private fun preloadVendorLiteRtLibs(vendor: SiliconVendor): String {
    val libs = when (vendor) {
        SiliconVendor.QUALCOMM -> listOf("LiteRtDispatch_Qualcomm", "LiteRtCompilerPlugin_Qualcomm")
        SiliconVendor.MEDIATEK -> listOf("LiteRtDispatch_MediaTek", "LiteRtCompilerPlugin_MediaTek")
        SiliconVendor.UNKNOWN -> emptyList()
    }
    if (libs.isEmpty()) return "none (vendor=${vendor.label})"
    return libs.joinToString("; ") { lib ->
        runCatching {
            System.loadLibrary(lib)
            "$lib=OK"
        }.getOrElse { ex ->
            "$lib=ERR(${formatThrowableChain(ex, 120)})"
        }
    }
}

private val LITERT_LOG_REGEX = Regex("litert|qnn|htp|hexagon|compiler|dispatch|delegate|cdsp", RegexOption.IGNORE_CASE)

/** Captures the last matching LiteRT/QNN/HTP lines from this app's own logcat ring buffer. */
fun captureOwnLiteRtLogcat(maxLines: Int = 8): List<String> = runCatching {
    val proc = ProcessBuilder("logcat", "-d", "-v", "brief", "-t", "150")
        .redirectErrorStream(true)
        .start()
    try {
        val text = proc.inputStream.bufferedReader().use { it.readText() }
        proc.waitFor(1500L, TimeUnit.MILLISECONDS)
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && LITERT_LOG_REGEX.containsMatchIn(it) }
            .toList()
            .takeLast(maxLines.coerceIn(1, 24))
            .map { it.take(200) }
    } finally {
        proc.destroy()
    }
}.getOrDefault(emptyList())

data class SiliconProbeReport(
    val socLabel: String,
    val nativeLibDir: String,
    val modelUsed: String,
    val results: List<SiliconDelegateProbe>,
    val preloadDiag: String = "",
    val vendorLibsDiag: String = "",
    val fp32Summary: String = "",
    val nativeLogLines: List<String> = emptyList(),
) {
    fun activeHardwareSummary(): String {
        val npu = results.firstOrNull { it.delegate == ForgeDelegate.NPU && it.available }
        if (npu != null) return "NPU · ${npu.inferMs}ms"
        val gpu = results.firstOrNull { it.delegate == ForgeDelegate.GPU && it.available }
        if (gpu != null) return "GPU · ${gpu.inferMs}ms"
        val cpu = results.firstOrNull { it.delegate == ForgeDelegate.CPU && it.available }
        if (cpu != null) return "CPU · ${cpu.inferMs}ms"
        return "CPU XNNPACK"
    }

    fun formatClipboardText(): String = buildString {
        appendLine("FrankenLucca Silicon Probe (LiteRT 2.4.1)")
        appendLine("SoC: $socLabel")
        appendLine("Model: $modelUsed")
        appendLine("NativeLibDir: $nativeLibDir")
        if (preloadDiag.isNotBlank()) appendLine("Preload: $preloadDiag")
        if (vendorLibsDiag.isNotBlank()) appendLine("Libs: $vendorLibsDiag")
        results.forEach { r ->
            val status = if (r.available) "OK (${r.compileMs}ms compile, ${r.inferMs}ms infer)" else "UNAVAILABLE"
            appendLine("  ${r.delegate.label}: $status — ${r.detail}")
        }
        if (fp32Summary.isNotBlank()) appendLine("FP32: $fp32Summary")
        if (nativeLogLines.isNotEmpty()) {
            appendLine("NativeLog:")
            nativeLogLines.forEach { appendLine("  $it") }
        }
    }.trimEnd()
}

/** Pure helper that probes NPU/GPU/CPU sequentially without cross-delegate CPU fallback masking. */
fun runSiliconAcceleratorProbe(
    backend: ForgeInferenceBackend,
    modelFile: File,
    socLabel: String,
    nativeLibDir: String,
    inputSize: Int = 16,
    preloadDiag: String = "",
    vendorLibsDiag: String = "",
    onAfterNpuProbe: (() -> Unit)? = null,
): SiliconProbeReport {
    val sampleIn = FloatArray(inputSize.coerceAtLeast(1)) { (it + 1) * 0.05f }
    val results = listOf(ForgeDelegate.NPU, ForgeDelegate.GPU, ForgeDelegate.CPU).map { del ->
        val t0 = System.nanoTime()
        val probe = runCatching {
            backend.openModel(modelFile, listOf(del)).use { handle ->
                val compileMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
                val t1 = System.nanoTime()
                handle.runTensor(sampleIn, 1, 1)
                val inferMs = ((System.nanoTime() - t1) / 1_000_000L).coerceAtLeast(0L)
                SiliconDelegateProbe(
                    delegate = del,
                    available = handle.delegate == del,
                    compileMs = compileMs,
                    inferMs = inferMs,
                    detail = if (handle.delegate == del) "active" else "redirected to ${handle.delegate.label}",
                )
            }
        }.getOrElse { ex ->
            val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
            SiliconDelegateProbe(
                delegate = del,
                available = false,
                compileMs = elapsedMs,
                inferMs = 0L,
                detail = formatThrowableChain(ex, maxLen = 320),
            )
        }
        if (del == ForgeDelegate.NPU) onAfterNpuProbe?.invoke()
        probe
    }
    return SiliconProbeReport(
        socLabel = socLabel,
        nativeLibDir = nativeLibDir,
        modelUsed = modelFile.name,
        results = results,
        preloadDiag = preloadDiag,
        vendorLibsDiag = vendorLibsDiag,
    )
}

/** Real LiteRT 2.4.1 file-path mmap backend with vendor-gated NPU preload + ML Drift GPU + honest CPU probing. */
class LiteRtForgeBackend(
    private val context: Context? = null,
) : ForgeInferenceBackend {
    companion object {
        /** Builds Environment.Option map pointing LiteRT to packaged NPU dispatch & compiler plugin libs. */
        fun buildEnvOptions(nativeLibraryDir: String?): Map<Environment.Option, String> {
            val dir = nativeLibraryDir?.trim().orEmpty()
            if (dir.isEmpty()) return emptyMap()
            return mapOf(
                Environment.Option.DispatchLibraryDir to dir,
                Environment.Option.CompilerPluginLibraryDir to dir,
            )
        }
    }

    private fun currentSocLabel(): String = runCatching {
        val h = android.os.Build.HARDWARE.orEmpty()
        val m = android.os.Build.MODEL.orEmpty()
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val mfr = android.os.Build.SOC_MANUFACTURER.orEmpty()
            val tail = if (mfr.isNotBlank()) "$m / $h / $mfr" else "$m / $h"
            "${android.os.Build.SOC_MODEL} ($tail)"
        } else {
            "$m / $h"
        }
    }.getOrDefault("JVM/Desktop")

    fun probeAccelerators(modelFile: File, inputSize: Int = 16): SiliconProbeReport {
        val soc = currentSocLabel()
        val vendor = detectSiliconVendor(soc)
        val libDir = context?.applicationInfo?.nativeLibraryDir.orEmpty()
        val preloadDiag = preloadVendorLiteRtLibs(vendor)
        val vendorLibsDiag = probeVendorRuntimeLibs(libDir)
        return runSiliconAcceleratorProbe(
            backend = this,
            modelFile = modelFile,
            socLabel = soc,
            nativeLibDir = libDir,
            inputSize = inputSize,
            preloadDiag = preloadDiag,
            vendorLibsDiag = vendorLibsDiag,
        )
    }

    /** Probes pure-INT8 model first (capturing native logcat right after the NPU attempt), plus optional FP32 comparison summary. */
    fun probeAcceleratorsDual(
        int8ModelFile: File,
        fp32ModelFile: File?,
        inputSize: Int = 16,
    ): SiliconProbeReport {
        val soc = currentSocLabel()
        val vendor = detectSiliconVendor(soc)
        val libDir = context?.applicationInfo?.nativeLibraryDir.orEmpty()
        val preloadDiag = preloadVendorLiteRtLibs(vendor)
        val vendorLibsDiag = probeVendorRuntimeLibs(libDir)
        var npuLogLines: List<String> = emptyList()
        val int8Rep = runSiliconAcceleratorProbe(
            backend = this,
            modelFile = int8ModelFile,
            socLabel = soc,
            nativeLibDir = libDir,
            inputSize = inputSize,
            preloadDiag = preloadDiag,
            vendorLibsDiag = vendorLibsDiag,
            onAfterNpuProbe = { npuLogLines = captureOwnLiteRtLogcat(maxLines = 8) },
        )
        val logLines = npuLogLines.ifEmpty { captureOwnLiteRtLogcat(maxLines = 8) }
        val fp32Summary = if (fp32ModelFile != null && fp32ModelFile.isFile) {
            val fp32Rep = runSiliconAcceleratorProbe(
                backend = this,
                modelFile = fp32ModelFile,
                socLabel = int8Rep.socLabel,
                nativeLibDir = int8Rep.nativeLibDir,
                inputSize = inputSize,
                preloadDiag = int8Rep.preloadDiag,
                vendorLibsDiag = int8Rep.vendorLibsDiag,
            )
            "${fp32ModelFile.name} — " + fp32Rep.results.joinToString(" | ") { r ->
                "${r.delegate.label}:${if (r.available) "OK ${r.inferMs}ms" else "OFF"}"
            }
        } else {
            ""
        }
        return int8Rep.copy(fp32Summary = fp32Summary, nativeLogLines = logLines)
    }

    override fun openModel(modelFile: File, delegateOrder: List<ForgeDelegate>): ForgeModelHandle {
        require(modelFile.isFile) { "Model file missing: ${modelFile.absolutePath}" }
        val vendor = detectSiliconVendor(currentSocLabel())
        preloadVendorLiteRtLibs(vendor)
        val envCustom = context?.let { ctx ->
            val opts = buildEnvOptions(ctx.applicationInfo?.nativeLibraryDir)
            runCatching {
                if (opts.isNotEmpty()) Environment.create(ctx, opts) else Environment.create(ctx)
            }.getOrNull()
        }
        val errors = mutableListOf<String>()
        var lastErr: Throwable? = null
        for (del in delegateOrder) {
            val acc = when (del) {
                ForgeDelegate.NPU -> Accelerator.NPU
                ForgeDelegate.GPU -> Accelerator.GPU
                ForgeDelegate.CPU -> Accelerator.CPU
            }
            val envCandidates: List<Environment?> = if (del == ForgeDelegate.NPU) {
                val envDefault = context?.let { ctx -> runCatching { Environment.create(ctx) }.getOrNull() }
                listOfNotNull(envCustom, envDefault).ifEmpty { listOf(null) }
            } else {
                listOf(envCustom)
            }
            for ((attemptIdx, env) in envCandidates.withIndex()) {
                val res = runCatching {
                    val opts = CompiledModel.Options(acc).apply {
                        if (del == ForgeDelegate.NPU) {
                            disableAutoFallbackToCpu()
                            if (vendor == SiliconVendor.QUALCOMM) {
                                qualcommOptions = CompiledModel.QualcommOptions(
                                    htpPerformanceMode = CompiledModel.QualcommOptions.HtpPerformanceMode.HIGH_PERFORMANCE,
                                )
                            }
                        } else if (del == ForgeDelegate.GPU) {
                            disableAutoFallbackToCpu()
                        }
                    }
                    val cm = if (env != null) {
                        CompiledModel.create(modelFile.absolutePath, opts, env)
                    } else {
                        CompiledModel.create(modelFile.absolutePath, opts)
                    }
                    LiteRtModelHandle(cm, env, del)
                }
                if (res.isSuccess) {
                    if (envCustom != null && envCustom !== env) runCatching { envCustom.close() }
                    return res.getOrThrow()
                }
                val ex = res.exceptionOrNull()
                if (ex != null) {
                    lastErr = ex
                    val envTag = if (attemptIdx == 0) "customEnv" else "defaultEnv"
                    errors.add("${del.label}/$envTag: ${formatThrowableChain(ex, 160)}")
                }
                if (env != null && env !== envCustom) runCatching { env.close() }
            }
        }
        runCatching { envCustom?.close() }
        val detail = if (errors.isNotEmpty()) errors.joinToString(" | ") else "no backend attempt succeeded"
        throw IllegalStateException("Unable to load LiteRT model ${modelFile.name} [$detail]", lastErr)
    }

    private class LiteRtModelHandle(
        private val model: CompiledModel,
        private val env: Environment?,
        override val delegate: ForgeDelegate,
    ) : ForgeModelHandle {
        override fun runTensor(input: FloatArray, step: Int, totalSteps: Int): FloatArray =
            runMultiTensor(mapOf(0 to input), step, totalSteps)

        override fun runMultiTensor(inputs: Map<Int, FloatArray>, step: Int, totalSteps: Int): FloatArray {
            val inBufs = model.createInputBuffers()
            val outBufs = model.createOutputBuffers()
            return try {
                for ((idx, arr) in inputs) {
                    if (idx in inBufs.indices) {
                        val fitted = fitBuffer(arr, arr.size)
                        val wroteFloat = runCatching { inBufs[idx].writeFloat(fitted) }.isSuccess
                        if (!wroteFloat) {
                            val q = ByteArray(fitted.size) { i ->
                                (fitted[i] * 64f).toInt().coerceIn(-127, 127).toByte()
                            }
                            inBufs[idx].writeInt8(q)
                        }
                    }
                }
                model.run(inBufs, outBufs)
                if (outBufs.isNotEmpty()) {
                    runCatching { outBufs[0].readFloat() }.getOrElse {
                        val q = outBufs[0].readInt8()
                        FloatArray(q.size) { i -> q[i].toFloat() / 64f }
                    }
                } else {
                    FloatArray(0)
                }
            } finally {
                inBufs.forEach { runCatching { it.close() } }
                outBufs.forEach { runCatching { it.close() } }
            }
        }

        private fun fitBuffer(src: FloatArray, target: Int): FloatArray {
            if (src.size == target || target <= 0) return src
            return FloatArray(target) { i -> if (i < src.size) src[i] else 0f }
        }

        override fun close() {
            runCatching { model.close() }
            runCatching { env?.close() }
        }
    }
}

data class ForgeGenerationResult(
    val pcm: FloatArray,
    val sampleRate: Int,
    val delegateUsed: ForgeDelegate,
    val stepsExecuted: Int,
)

class NpuForgeRunner(
    private val backend: ForgeInferenceBackend = LiteRtForgeBackend(),
) {
    /** Backwards-compatible v1 P5 One-Shot entrypoint. */
    fun runP5OneShot(
        manifest: ForgeModelManifest,
        packDir: File,
        seedVector: FloatArray,
        steps: Int,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ForgeGenerationResult {
        require(manifest.kind == ForgeModelKind.P5_ONESHOT) { "Expected P5_ONESHOT manifest" }
        val clampedSteps = steps.coerceIn(ForgeModelManifest.MIN_STEPS, ForgeModelManifest.MAX_STEPS)
        val mainFile = manifest.files.first()
        val modelPath = File(packDir, ForgeModelManifest.validateRelativePath(mainFile.path))
        var state = seedVector.copyOf()
        var usedDelegate = ForgeDelegate.CPU
        var doneSteps = 0

        backend.openModel(modelPath).use { handle ->
            usedDelegate = handle.delegate
            for (s in 1..clampedSteps) {
                if (cancelFlag.get()) throw InterruptedException("Forge P5 cancelled at step $s")
                onProgress((s - 1).toFloat() / clampedSteps.toFloat(), "P5 step $s/$clampedSteps (${handle.delegate.label})")
                state = handle.runTensor(state, s, clampedSteps)
                doneSteps = s
            }
        }
        onProgress(1f, "P5 complete")
        return ForgeGenerationResult(state, manifest.sampleRate, usedDelegate, doneSteps)
    }

    /** v2 P5 One-Shot Rectified-Flow ODE runner with Box-Muller latent + prompt conditioning + timestep tensor. */
    fun runP5OneShotPrompt(
        manifest: ForgeModelManifest,
        packDir: File,
        req: ForgeOneShotRequest,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ForgeGenerationResult {
        require(manifest.kind == ForgeModelKind.P5_ONESHOT) { "Expected P5_ONESHOT manifest" }
        val c = manifest.inputContract
        val clampedSteps = req.steps.coerceIn(ForgeModelManifest.MIN_STEPS, ForgeModelManifest.MAX_STEPS)
        val mainFile = manifest.files.first()
        val modelPath = File(packDir, ForgeModelManifest.validateRelativePath(mainFile.path))
        var state = ForgeG2pEncoder.sampleGaussianLatent(c.latentSize, req.seed)
        val cond = ForgeG2pEncoder.encodePromptConditioning(req.prompt, c.conditioningDim)
        val dt = 1f / clampedSteps.toFloat()
        var usedDelegate = ForgeDelegate.CPU
        var doneSteps = 0

        backend.openModel(modelPath).use { handle ->
            usedDelegate = handle.delegate
            for (s in 1..clampedSteps) {
                if (cancelFlag.get()) throw InterruptedException("Forge P5 cancelled at step $s")
                val tVal = (s - 1).toFloat() * dt
                onProgress(tVal, "P5 flow $s/$clampedSteps (${handle.delegate.label})")
                val inputs = LinkedHashMap<Int, FloatArray>()
                inputs[c.latentIndex] = state
                if (c.timestepIndex >= 0) inputs[c.timestepIndex] = floatArrayOf(tVal)
                if (c.conditioningIndex >= 0) inputs[c.conditioningIndex] = cond
                val vPred = handle.runMultiTensor(inputs, s, clampedSteps)
                state = if (vPred.size == state.size && c.odeSolver.contains("flow", ignoreCase = true)) {
                    // Rectified-Flow Euler update: x_{k+1} = x_k + dt * v_theta(x_k, t_k, c)
                    FloatArray(state.size) { i -> state[i] + dt * req.guidance * vPred[i] }
                } else {
                    vPred
                }
                doneSteps = s
            }
        }
        onProgress(1f, "P5 complete")
        return ForgeGenerationResult(expandToAudiblePcm(state, manifest.sampleRate, 0.55f), manifest.sampleRate, usedDelegate, doneSteps)
    }

    /** Upsample compact latent waveform outputs (<4096 samples) into a smooth playable one-shot/stem. */
    private fun expandToAudiblePcm(raw: FloatArray, sr: Int, targetSec: Float): FloatArray {
        if (raw.size >= 4096 || raw.isEmpty()) return raw
        val targetN = (sr * targetSec).toInt().coerceIn(4096, 65536)
        val out = FloatArray(targetN)
        val last = (raw.size - 1).coerceAtLeast(1)
        for (i in 0 until targetN) {
            val u = (i.toFloat() / targetN.toFloat())
            val p = u * last
            val i0 = p.toInt().coerceIn(0, last)
            val i1 = (i0 + 1).coerceAtMost(last)
            val frac = p - i0
            val sample = raw[i0] * (1f - frac) + raw[i1] * frac
            val env = kotlin.math.exp(-u * 2.6f) * (if (i < 128) i / 128f else 1f)
            out[i] = sample * env
        }
        return out
    }

    /** Backwards-compatible v1 P6 Neural Singing entrypoint (strict sequential close). */
    fun runP6Singing(
        manifest: ForgeModelManifest,
        packDir: File,
        phonemeFeatures: FloatArray,
        steps: Int,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ForgeGenerationResult = runP6SingingInternal(
        manifest = manifest,
        packDir = packDir,
        inputs = mapOf(0 to phonemeFeatures.copyOf()),
        steps = steps,
        cancelFlag = cancelFlag,
        onProgress = onProgress,
    )

    /** v2 P6 Neural Singing entrypoint with real EN/ES G2P + MIDI F0 + duration tensors. */
    fun runP6SingingLyrics(
        manifest: ForgeModelManifest,
        packDir: File,
        req: ForgeSingingRequest,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ForgeGenerationResult {
        val c = manifest.inputContract
        val enc = ForgeG2pEncoder.encode(req, targetLen = c.latentSize.coerceAtMost(256))
        val inputs = LinkedHashMap<Int, FloatArray>()
        inputs[c.phonemeIndex] = enc.phonemeIds
        if (c.f0Index >= 0) inputs[c.f0Index] = enc.f0Hz
        if (c.durationIndex >= 0) inputs[c.durationIndex] = enc.durations
        return runP6SingingInternal(manifest, packDir, inputs, req.steps, cancelFlag, onProgress)
    }

    private fun runP6SingingInternal(
        manifest: ForgeModelManifest,
        packDir: File,
        inputs: Map<Int, FloatArray>,
        steps: Int,
        cancelFlag: AtomicBoolean,
        onProgress: (Float, String) -> Unit,
    ): ForgeGenerationResult {
        require(manifest.kind == ForgeModelKind.P6_SINGING) { "Expected P6_SINGING manifest" }
        val clampedSteps = steps.coerceIn(ForgeModelManifest.MIN_STEPS, ForgeModelManifest.MAX_STEPS)
        val acousticEntry = manifest.files.first { it.role.equals("acoustic", ignoreCase = true) }
        val vocoderEntry = manifest.files.first { it.role.equals("vocoder", ignoreCase = true) }
        val acousticFile = File(packDir, ForgeModelManifest.validateRelativePath(acousticEntry.path))
        val vocoderFile = File(packDir, ForgeModelManifest.validateRelativePath(vocoderEntry.path))

        var melFeatures = inputs[manifest.inputContract.phonemeIndex]?.copyOf() ?: FloatArray(0)
        var usedDelegate = ForgeDelegate.CPU
        var doneSteps = 0

        // Stage 1: Acoustic model — guaranteed closed BEFORE Stage 2 opens
        val acousticHandle = backend.openModel(acousticFile)
        try {
            usedDelegate = acousticHandle.delegate
            for (s in 1..clampedSteps) {
                if (cancelFlag.get()) throw InterruptedException("Forge P6 acoustic cancelled at step $s")
                onProgress(0.5f * (s - 1).toFloat() / clampedSteps.toFloat(), "P6 acoustic $s/$clampedSteps")
                val stepInputs = LinkedHashMap(inputs)
                stepInputs[manifest.inputContract.phonemeIndex] = melFeatures
                if (manifest.inputContract.timestepIndex >= 0) {
                    stepInputs[manifest.inputContract.timestepIndex] = floatArrayOf((s - 1).toFloat() / clampedSteps.toFloat())
                }
                melFeatures = acousticHandle.runMultiTensor(stepInputs, s, clampedSteps)
                doneSteps = s
            }
        } finally {
            acousticHandle.close()
        }

        if (cancelFlag.get()) throw InterruptedException("Forge P6 cancelled before vocoder")

        // Stage 2: Vocoder model
        val pcm: FloatArray
        val vocoderHandle = backend.openModel(vocoderFile)
        try {
            onProgress(0.75f, "P6 vocoder (${vocoderHandle.delegate.label})")
            pcm = vocoderHandle.runTensor(melFeatures, 1, 1)
        } finally {
            vocoderHandle.close()
        }
        onProgress(1f, "P6 complete")
        return ForgeGenerationResult(expandToAudiblePcm(pcm, manifest.sampleRate, 0.80f), manifest.sampleRate, usedDelegate, doneSteps)
    }
}
