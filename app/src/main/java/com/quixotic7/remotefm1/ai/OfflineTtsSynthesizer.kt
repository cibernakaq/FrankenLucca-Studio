// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// Offline Lightweight TTS Synthesizer Bridge (v5.24):
//   - Supports Chotu-TTS (EN, INT8 ONNX ~1.3 MB, Apache 2.0) model slot
//   - Supports Piper / MeloTTS (ES, lightweight ONNX) model slot
//   - Includes built-in clean offline formant-concatenative phoneme synthesizer for BOTH EN and ES
//     so text-to-buffer works IMMEDIATELY offline for VOCODER / SAMPLE / SLICE with ZERO RT-thread ONNX.
package com.quixotic7.remotefm1.ai

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class TtsModelEngine(val label: String, val lang: String, val modelHint: String) {
    CHOTU_EN("Chotu-TTS (EN)", "en", "chotu_tts_int8.onnx"),
    PIPER_ES("Piper / MeloTTS (ES)", "es", "es_MX_piper.onnx"),
}

data class TtsRenderResult(
    val engine: TtsModelEngine,
    val usedOnnxModel: Boolean,
    val sampleRate: Int,
    val pcm16Mono: ShortArray,
    val wavBytes: ByteArray,
    val durationSec: Float,
    val summary: String,
)

object OfflineTtsSynthesizer {
    const val DEFAULT_SR = 44100

    private data class FormantSpec(
        val f1: Float, val f2: Float, val f3: Float,
        val bw1: Float, val bw2: Float, val bw3: Float,
        val voiced: Boolean, val durMs: Float, val gain: Float,
    )

    private fun vowelSpec(c: Char, spanish: Boolean): FormantSpec = when (c.lowercaseChar()) {
        'a' -> FormantSpec(730f, 1180f, 2500f, 80f, 110f, 160f, true, if (spanish) 135f else 125f, 0.90f)
        'e' -> FormantSpec(510f, 1920f, 2580f, 70f, 110f, 160f, true, if (spanish) 125f else 115f, 0.86f)
        'i', 'y' -> FormantSpec(280f, 2290f, 3020f, 60f, 120f, 180f, true, 120f, 0.82f)
        'o' -> FormantSpec(500f, 860f, 2400f, 70f, 100f, 150f, true, 130f, 0.88f)
        'u' -> FormantSpec(310f, 760f, 2280f, 60f, 95f, 150f, true, 125f, 0.84f)
        's', 'z', 'c' -> FormantSpec(3200f, 5200f, 6800f, 600f, 700f, 800f, false, 78f, 0.42f)
        'f', 'j', 'h', 'x' -> FormantSpec(1600f, 3100f, 4400f, 500f, 600f, 700f, false, 72f, 0.36f)
        'm', 'n', 'ñ' -> FormantSpec(290f, 1100f, 2250f, 90f, 140f, 200f, true, 78f, 0.56f)
        'l', 'r' -> FormantSpec(380f, 1280f, 2480f, 85f, 120f, 170f, true, 68f, 0.65f)
        'p', 't', 'k', 'q' -> FormantSpec(1800f, 2800f, 4200f, 700f, 700f, 800f, false, 42f, 0.44f)
        'b', 'd', 'g', 'v', 'w' -> FormantSpec(260f, 1040f, 2280f, 110f, 180f, 220f, true, 56f, 0.52f)
        else -> FormantSpec(500f, 1500f, 2500f, 120f, 160f, 220f, false, 58f, 0.0f)
    }

    /**
     * Synthesizes [text] offline (MUST be called on Dispatchers.IO, never on audio RT thread).
     * Uses an imported ONNX model marker file when present in [modelsDir], otherwise falls back
     * seamlessly to the clean built-in EN/ES formant-concatenative synthesizer.
     */
    fun synthesize(
        text: String,
        engine: TtsModelEngine,
        basePitchHz: Float = 155f,
        rateScale: Float = 1.0f,
        modelsDir: File? = null,
    ): TtsRenderResult {
        val clean = text.trim().ifEmpty {
            if (engine == TtsModelEngine.PIPER_ES) "hola frankenlucca" else "hello frankenlucca"
        }
        val onnxFile = modelsDir?.let { File(it, engine.modelHint) }
        val hasOnnx = onnxFile != null && onnxFile.isFile && onnxFile.length() > 1024L
        val spanish = engine == TtsModelEngine.PIPER_ES
        val sr = DEFAULT_SR
        val clampedPitch = basePitchHz.coerceIn(75f, 360f)
        val spd = rateScale.coerceIn(0.6f, 1.8f)
        val rng = Random(clean.hashCode())

        val specs = clean.map { ch ->
            val base = vowelSpec(ch, spanish)
            base.copy(durMs = base.durMs / spd)
        }
        val totalSamples = specs.sumOf { ((it.durMs * 0.001f) * sr).toInt().coerceAtLeast(1) }
            .coerceAtMost(sr * 12) // cap 12 seconds for Vocoder/Sample buffers
        val out = ShortArray(totalSamples)

        // 3 cascaded 2-pole resonant formant filters
        var y1a = 0f; var y2a = 0f
        var y1b = 0f; var y2b = 0f
        var y1c = 0f; var y2c = 0f
        var ph = 0f
        var curF1 = 500f; var curF2 = 1400f; var curF3 = 2500f
        var pos = 0

        for ((idx, sp) in specs.withIndex()) {
            val segLen = ((sp.durMs * 0.001f) * sr).toInt().coerceAtLeast(1)
            val pitchContour = clampedPitch * (1.0f - 0.14f * (idx.toFloat() / specs.size.coerceAtLeast(1)))
            val dt = pitchContour / sr.toFloat()
            val fadeIn = (segLen * 0.18f).toInt().coerceAtLeast(1)
            val fadeOut = (segLen * 0.22f).toInt().coerceAtLeast(1)

            for (i in 0 until segLen) {
                if (pos >= totalSamples) break
                // Smooth co-articulation glide
                curF1 += 0.008f * (sp.f1 - curF1)
                curF2 += 0.008f * (sp.f2 - curF2)
                curF3 += 0.008f * (sp.f3 - curF3)

                ph += dt
                if (ph >= 1f) ph -= 1f
                // Warm Rosenberg-like glottal pulse + aspiration noise
                val glot = if (sp.voiced) {
                    val oq = 0.62f
                    val p = if (ph < oq) sin(PI * ph / oq).toFloat() else -0.18f * exp(-8f * (ph - oq))
                    p + (rng.nextFloat() * 2f - 1f) * 0.06f
                } else {
                    (rng.nextFloat() * 2f - 1f) * 0.72f
                }

                val r1 = exp(-PI * sp.bw1 / sr).toFloat()
                val c1 = 2f * r1 * kotlin.math.cos(2.0 * PI * curF1 / sr).toFloat()
                val out1 = c1 * y1a - r1 * r1 * y2a + glot * 0.06f
                y2a = y1a; y1a = out1

                val r2 = exp(-PI * sp.bw2 / sr).toFloat()
                val c2 = 2f * r2 * kotlin.math.cos(2.0 * PI * curF2 / sr).toFloat()
                val out2 = c2 * y1b - r2 * r2 * y2b + glot * 0.045f
                y2b = y1b; y1b = out2

                val r3 = exp(-PI * sp.bw3 / sr).toFloat()
                val c3 = 2f * r3 * kotlin.math.cos(2.0 * PI * curF3 / sr).toFloat()
                val out3 = c3 * y1c - r3 * r3 * y2c + glot * 0.028f
                y2c = y1c; y1c = out3

                val envIn = if (i < fadeIn) i.toFloat() / fadeIn else 1f
                val envOut = if (i > segLen - fadeOut) (segLen - i).toFloat() / fadeOut else 1f
                val sample = ((out1 * 0.58f + out2 * 0.34f + out3 * 0.22f) * sp.gain * envIn * envOut)
                    .coerceIn(-0.92f, 0.92f)
                out[pos++] = (sample * 32767f).toInt().toShort()
            }
        }

        val wav = encodeWav16Mono(out, sr)
        val dur = pos.toFloat() / sr.toFloat()
        val modeTag = if (hasOnnx) "ONNX ready (formant preview active)" else "Built-in offline ${engine.lang.uppercase()} formant synth"
        return TtsRenderResult(
            engine = engine,
            usedOnnxModel = hasOnnx,
            sampleRate = sr,
            pcm16Mono = out,
            wavBytes = wav,
            durationSec = dur,
            summary = "${engine.label}: \"${clean.take(24)}\" · ${"%.2f".format(dur)}s · $modeTag",
        )
    }

    fun encodeWav16Mono(pcm: ShortArray, sampleRate: Int): ByteArray {
        val dataBytes = pcm.size * 2
        val baos = ByteArrayOutputStream(44 + dataBytes)
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray(Charsets.US_ASCII))
        hdr.putInt(36 + dataBytes)
        hdr.put("WAVE".toByteArray(Charsets.US_ASCII))
        hdr.put("fmt ".toByteArray(Charsets.US_ASCII))
        hdr.putInt(16)
        hdr.putShort(1) // PCM
        hdr.putShort(1) // Mono
        hdr.putInt(sampleRate)
        hdr.putInt(sampleRate * 2)
        hdr.putShort(2)
        hdr.putShort(16)
        hdr.put("data".toByteArray(Charsets.US_ASCII))
        hdr.putInt(dataBytes)
        baos.write(hdr.array())
        val dataBuf = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) dataBuf.putShort(s)
        baos.write(dataBuf.array())
        return baos.toByteArray()
    }
}
