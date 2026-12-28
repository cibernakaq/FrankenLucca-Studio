// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// P4 Neural Audio Mosaicking (#68 MOSAIC v2) — 16-dim perceptual + optional LiteRT embedder.
// Produces L2-normalized 16D vectors aligned with firmware/src/unleashed/lote24/eng_mosaic.c:
//   [0..7]  log-band MFCC/spectral tilt
//   [8..11] 4-quadrant pitch-class chroma (cos/sin 1x & 2x)
//   [12]    spectral centroid (-1..+1)
//   [13]    spectral flatness (-1..+1)
//   [14]    spectral flux / transient energy
//   [15]    RMS presence
package com.quixotic7.remotefm1.forge

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.quixotic7.remotefm1.data.WorkspaceStorage
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

object MosaicEmbeddingIndexer {
    const val EMBED_DIM = 16
    const val CORPUS_ATOMS = 64
    const val DEFAULT_ATOM_LEN = 512

    /** Computes a deterministic L2-normalized 16-dim perceptual embedding from a mono PCM atom. */
    fun computeAtomEmbedding16(atom: FloatArray, sampleRate: Int = 44100, prevSpectrum: FloatArray? = null): Pair<FloatArray, FloatArray> {
        val n = atom.size.coerceAtLeast(32)
        val bins = 32
        val mag = FloatArray(bins)
        var rmsAcc = 0.0
        for (i in 0 until n) rmsAcc += atom[i] * atom[i]
        val rms = sqrt(rmsAcc / n).toFloat()

        // Compact 32-bin Hann-windowed DFT spanning 60 Hz .. Nyquist/2 (zero heap FFT dependency)
        val sr = sampleRate.coerceAtLeast(8000).toFloat()
        val fMin = 60f
        val fMax = (sr * 0.45f).coerceAtLeast(2000f)
        val logRatio = ln((fMax / fMin).toDouble()).toFloat()
        var magSum = 1e-8f
        var logSum = 0.0
        var centNum = 0f
        for (b in 0 until bins) {
            val frac = b.toFloat() / (bins - 1).toFloat()
            val freq = fMin * kotlin.math.exp((frac * logRatio).toDouble()).toFloat()
            val w = 2.0 * PI * freq / sr
            var re = 0.0
            var im = 0.0
            val stride = (n / 128).coerceAtLeast(1)
            for (i in 0 until n step stride) {
                val win = 0.5f - 0.5f * cos(2.0 * PI * i / (n - 1).coerceAtLeast(1)).toFloat()
                val s = atom[i] * win
                val ang = w * i
                re += s * cos(ang)
                im -= s * sin(ang)
            }
            val m = sqrt(re * re + im * im).toFloat()
            mag[b] = m
            magSum += m
            logSum += ln((m + 1e-6f).toDouble())
            centNum += frac * m
        }

        val centroid01 = (centNum / magSum).coerceIn(0f, 1f)
        val geoMean = kotlin.math.exp(logSum / bins).toFloat()
        val arithMean = magSum / bins
        val flatness01 = (geoMean / (arithMean + 1e-6f)).coerceIn(0f, 1f)

        var flux = 0f
        if (prevSpectrum != null && prevSpectrum.size == bins) {
            for (b in 0 until bins) {
                val diff = mag[b] - prevSpectrum[b]
                if (diff > 0f) flux += diff
            }
            flux = (flux / magSum).coerceIn(0f, 1f)
        } else {
            flux = (flatness01 * 0.5f).coerceIn(0f, 1f)
        }

        // Peak bin -> pitch-class phase proxy for chroma quadrants
        var peakBin = 0
        var peakVal = -1f
        for (b in 0 until bins) {
            if (mag[b] > peakVal) { peakVal = mag[b]; peakBin = b }
        }
        val pitchRad = (peakBin.toFloat() / bins.toFloat()) * 2f * PI.toFloat()

        // 8 log-band energy DCT (MFCC-style compact envelope)
        val bandE = FloatArray(8) { g ->
            val start = g * 4
            var e = 0f
            for (j in 0 until 4) e += mag[start + j]
            ln((e / magSum + 1e-4f).toDouble()).toFloat()
        }
        val v = FloatArray(EMBED_DIM)
        for (d in 0 until 8) {
            var cSum = 0f
            for (g in 0 until 8) {
                cSum += bandE[g] * cos(PI * d * (g + 0.5) / 8.0).toFloat()
            }
            v[d] = if (d == 0) 0.55f else cSum * 0.25f
        }
        v[8] = cos(pitchRad)
        v[9] = sin(pitchRad)
        v[10] = cos(pitchRad * 2f)
        v[11] = sin(pitchRad * 2f)
        v[12] = centroid01 * 2f - 1f
        v[13] = flatness01 * 2f - 1f
        v[14] = (centroid01 - 0.5f) * (flux + 0.25f)
        v[15] = (rms * 2f).coerceIn(0f, 1f)
        return normalizeL2(v) to mag
    }

    fun normalizeL2(v: FloatArray): FloatArray {
        var s = 0f
        for (x in v) s += x * x
        if (s < 1e-8f) return FloatArray(v.size) { if (it == 0) 1f else 0f }
        val inv = 1f / sqrt(s)
        return FloatArray(v.size) { v[it] * inv }
    }

    /** Slices mono PCM into up to 64 atoms and computes aligned 16-dim perceptual embeddings. */
    fun indexMonoPcm(pcm: FloatArray, sampleRate: Int = 44100, atomCount: Int = CORPUS_ATOMS): List<FloatArray> {
        val count = atomCount.coerceIn(1, 128)
        if (pcm.isEmpty()) return buildPerceptualDefaultCorpus(count)
        val out = ArrayList<FloatArray>(count)
        var prevSpec: FloatArray? = null
        val step = (pcm.size / count).coerceAtLeast(1)
        val len = DEFAULT_ATOM_LEN.coerceAtMost(pcm.size)
        for (slot in 0 until count) {
            val start = (slot * step).coerceIn(0, (pcm.size - len).coerceAtLeast(0))
            val atom = FloatArray(len) { idx -> pcm[(start + idx).coerceAtMost(pcm.lastIndex)] }
            val (emb, spec) = computeAtomEmbedding16(atom, sampleRate, prevSpec)
            prevSpec = spec
            out.add(emb)
        }
        return out
    }

    /**
     * Generates a rich 64-atom perceptual embedding corpus spanning dark->bright centroid
     * and low->high pitch registers so MOSAIC cosine k-NN works immediately without external assets.
     */
    fun buildPerceptualDefaultCorpus(atomCount: Int = CORPUS_ATOMS): List<FloatArray> {
        val count = atomCount.coerceIn(1, 128)
        val out = ArrayList<FloatArray>(count)
        for (slot in 0 until count) {
            val qx = (slot % 8).toFloat() / 7f
            val qy = (slot / 8).toFloat() / 7f
            val tilt = (qx - 0.5f) * 1.8f
            val pitchRad = qy * 2f * PI.toFloat()
            val v = FloatArray(EMBED_DIM)
            for (d in 0 until 8) {
                val b = (d.toFloat() / 7f) - 0.5f
                v[d] = if (d == 0) 0.55f else (tilt * b * 1.6f + (qy - 0.5f) * cos(d * 0.9f) * 0.35f)
            }
            v[8] = cos(pitchRad)
            v[9] = sin(pitchRad)
            v[10] = cos(pitchRad * 2f)
            v[11] = sin(pitchRad * 2f)
            v[12] = qx * 2f - 1f
            v[13] = ((slot % 5).toFloat() / 4f) * 2f - 1f
            v[14] = (qx - 0.5f) * 0.65f
            v[15] = 0.5f
            out.add(normalizeL2(v))
        }
        return out
    }

    /** Optional user-supplied LiteRT `.tflite` embedder scan under `data/ai_models/mosaic_embed/`. */
    fun findOptionalTfliteEmbedder(ctx: Context): File? {
        val root = WorkspaceStorage.defaultRoot(ctx)
        val dir = File(root, "data/ai_models/mosaic_embed")
        if (!dir.isDirectory) return null
        return dir.listFiles()?.firstOrNull { it.isFile && it.extension.equals("tflite", ignoreCase = true) }
    }

    /** Tries optional LiteRT NPU/GPU/CPU embedder for a single atom, returning null cleanly on miss. */
    fun runOptionalTfliteAtom(ctx: Context, modelFile: File, atom: FloatArray): Pair<FloatArray, String>? {
        val envOpts = LiteRtForgeBackend.buildEnvOptions(ctx.applicationInfo?.nativeLibraryDir)
        val env = runCatching {
            if (envOpts.isNotEmpty()) Environment.create(ctx, envOpts) else Environment.create(ctx)
        }.getOrNull() ?: return null
        try {
            for ((acc, label) in listOf(Accelerator.NPU to "NPU", Accelerator.GPU to "GPU", Accelerator.CPU to "CPU")) {
                val res = runCatching {
                    val opts = CompiledModel.Options(acc).apply {
                        if (acc == Accelerator.NPU || acc == Accelerator.GPU) disableAutoFallbackToCpu()
                    }
                    CompiledModel.create(modelFile.absolutePath, opts, env).use { cm ->
                        val inBufs = cm.createInputBuffers()
                        val outBufs = cm.createOutputBuffers()
                        try {
                            val fitted = if (atom.size >= 512) atom.copyOf(512) else FloatArray(512) { atom.getOrElse(it) { 0f } }
                            if (inBufs.isNotEmpty()) inBufs[0].writeFloat(fitted)
                            cm.run(inBufs, outBufs)
                            val raw = if (outBufs.isNotEmpty()) outBufs[0].readFloat() else return@use null
                            val v16 = FloatArray(EMBED_DIM) { idx -> raw.getOrElse(idx) { 0f } }
                            normalizeL2(v16) to label
                        } finally {
                            inBufs.forEach { runCatching { it.close() } }
                            outBufs.forEach { runCatching { it.close() } }
                        }
                    }
                }.getOrNull()
                if (res != null) return res
            }
            return null
        } finally {
            runCatching { env.close() }
        }
    }
}
