// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// Offline Android System Neural TTS Bridge (v5.30):
//   - Thin Host compliant: ZERO DSP / formant synthesis in Kotlin.
//   - Uses android.speech.tts.TextToSpeech.synthesizeToFile() on Dispatchers.IO for real
//     human offline Spanish/English speech (0 MB extra APK size, zero ONNX dependencies).
//   - Pure JVM WAV normalizer/trimmer prepares clean mono PCM16 for Vocoder (voc_mod.wav)
//     and #54 TTS-VOX PSOLA (tts_slot.wav).
package com.quixotic7.remotefm1.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class TtsModelEngine(val label: String, val lang: String, val localeTag: String) {
    ANDROID_ES("Android Neural TTS (ES)", "es", "es-ES"),
    ANDROID_EN("Android Neural TTS (EN)", "en", "en-US"),
}

data class NormalizedWav(
    val sampleRate: Int,
    val pcm16Mono: ShortArray,
    val wavBytes: ByteArray,
    val durationSec: Float,
)

data class TtsRenderResult(
    val ok: Boolean,
    val engine: TtsModelEngine,
    val sampleRate: Int,
    val pcm16Mono: ShortArray,
    val wavBytes: ByteArray,
    val durationSec: Float,
    val summary: String,
    val errorMessage: String? = null,
)

object OfflineTtsSynthesizer {
    const val DEFAULT_SR = 44100
    private const val SILENCE_THRESH = 0.008f
    private const val PAD_MS = 25
    private const val TARGET_PEAK = 0.84f /* ~ -1.5 dBFS */

    /**
     * Synthesizes [text] offline via Android System Neural TTS (`TextToSpeech.synthesizeToFile`).
     * MUST be called off the main / audio RT thread (e.g. `Dispatchers.IO`).
     */
    suspend fun synthesizeWithAndroidTts(
        context: Context,
        text: String,
        engine: TtsModelEngine,
        basePitchHz: Float = 155f,
        rateScale: Float = 1.0f,
    ): TtsRenderResult {
        val clean = text.trim().ifEmpty {
            if (engine == TtsModelEngine.ANDROID_ES) "hola frankenlucca" else "hello frankenlucca"
        }
        val appCtx = context.applicationContext
        val initDeferred = CompletableDeferred<Int>()
        var tts: TextToSpeech? = null
        val tmpFile = File.createTempFile("fl_tts_", ".wav", appCtx.cacheDir)

        return try {
            tts = TextToSpeech(appCtx) { status ->
                if (!initDeferred.isCompleted) initDeferred.complete(status)
            }
            val initStatus = withTimeoutOrNull(8_000L) { initDeferred.await() }
            if (initStatus != TextToSpeech.SUCCESS) {
                return failResult(engine, "Android TTS unavailable (status=$initStatus). Install Speech Services or use Send Text (#54 Klatt).")
            }

            val candidates = if (engine == TtsModelEngine.ANDROID_ES) {
                listOf(Locale.forLanguageTag("es-ES"), Locale.forLanguageTag("es-MX"), Locale.forLanguageTag("es"))
            } else {
                listOf(Locale.US, Locale.UK, Locale.ENGLISH)
            }

            var langReady = false
            for (loc in candidates) {
                val rc = tts.setLanguage(loc)
                if (rc != TextToSpeech.LANG_MISSING_DATA && rc != TextToSpeech.LANG_NOT_SUPPORTED) {
                    langReady = true
                    break
                }
            }
            if (!langReady) {
                return failResult(engine, "Offline ${engine.lang.uppercase()} voice pack not installed in Android TTS settings.")
            }

            // Prefer an offline voice matching the selected language when available.
            val offlineVoice = runCatching {
                tts.voices
                    ?.filter { it.locale.language.equals(engine.lang, ignoreCase = true) && !it.isNetworkConnectionRequired }
                    ?.sortedByDescending { it.quality }
                    ?.firstOrNull()
            }.getOrNull()
            if (offlineVoice != null) {
                runCatching { tts.voice = offlineVoice }
            }

            val pitch = (basePitchHz / 155f).coerceIn(0.6f, 1.6f)
            val rate = rateScale.coerceIn(0.6f, 1.6f)
            tts.setPitch(pitch)
            tts.setSpeechRate(rate)

            val doneDeferred = CompletableDeferred<Boolean>()
            val uid = "fl_tts_${UUID.randomUUID()}"
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == uid && !doneDeferred.isCompleted) doneDeferred.complete(true)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == uid && !doneDeferred.isCompleted) doneDeferred.complete(false)
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == uid && !doneDeferred.isCompleted) doneDeferred.complete(false)
                }
            })

            val synthRc = tts.synthesizeToFile(clean, Bundle(), tmpFile, uid)
            if (synthRc != TextToSpeech.SUCCESS) {
                return failResult(engine, "TTS synthesizeToFile failed (rc=$synthRc).")
            }

            val completed = withTimeoutOrNull(12_000L) { doneDeferred.await() }
            if (completed != true || !tmpFile.isFile || tmpFile.length() < 44L) {
                return failResult(engine, "Android TTS timed out or produced empty audio. Check offline voice data.")
            }

            val norm = normalizeAndTrimWav(tmpFile.readBytes(), maxSeconds = 10)
                ?: return failResult(engine, "Could not decode WAV output from Android TTS.")

            val voiceTag = offlineVoice?.name?.take(18)?.let { " · $it" } ?: ""
            TtsRenderResult(
                ok = true,
                engine = engine,
                sampleRate = norm.sampleRate,
                pcm16Mono = norm.pcm16Mono,
                wavBytes = norm.wavBytes,
                durationSec = norm.durationSec,
                summary = "${engine.label}: \"${clean.take(24)}\" · ${"%.2f".format(norm.durationSec)}s · ${norm.sampleRate} Hz$voiceTag",
            )
        } catch (t: Throwable) {
            failResult(engine, t.message ?: "Android TTS error")
        } finally {
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
            runCatching { if (tmpFile.exists()) tmpFile.delete() }
        }
    }

    private fun failResult(engine: TtsModelEngine, msg: String): TtsRenderResult = TtsRenderResult(
        ok = false,
        engine = engine,
        sampleRate = DEFAULT_SR,
        pcm16Mono = ShortArray(0),
        wavBytes = ByteArray(0),
        durationSec = 0f,
        summary = msg,
        errorMessage = msg,
    )

    /**
     * Pure JVM helper: parses RIFF/WAVE (PCM 8/16/24/32-bit or IEEE float32, mono/stereo/multi),
     * downmixes to mono, trims leading/trailing silence (keeping 25 ms pad), normalizes peak to
     * -1.5 dBFS (0.84), clamps to [maxSeconds], and re-encodes as clean PCM 16-bit mono WAV.
     */
    fun normalizeAndTrimWav(rawWav: ByteArray, maxSeconds: Int = 10): NormalizedWav? {
        if (rawWav.size < 44) return null
        val bb = ByteBuffer.wrap(rawWav).order(ByteOrder.LITTLE_ENDIAN)
        if (rawWav[0].toInt().toChar() != 'R' || rawWav[1].toInt().toChar() != 'I' ||
            rawWav[2].toInt().toChar() != 'F' || rawWav[3].toInt().toChar() != 'F' ||
            rawWav[8].toInt().toChar() != 'W' || rawWav[9].toInt().toChar() != 'A' ||
            rawWav[10].toInt().toChar() != 'V' || rawWav[11].toInt().toChar() != 'E'
        ) return null

        var pos = 12
        var fmtTag = 1
        var nCh = 1
        var sr = DEFAULT_SR
        var bits = 16
        var dataOff = -1
        var dataLen = 0

        while (pos + 8 <= rawWav.size) {
            val id = String(rawWav, pos, 4, Charsets.US_ASCII)
            val csz = bb.getInt(pos + 4)
            val bodyOff = pos + 8
            val safeSz = if (csz < 0 || bodyOff + csz > rawWav.size) rawWav.size - bodyOff else csz
            if (id == "fmt " && safeSz >= 16) {
                fmtTag = bb.getShort(bodyOff).toInt() and 0xFFFF
                nCh = bb.getShort(bodyOff + 2).toInt() and 0xFFFF
                sr = bb.getInt(bodyOff + 4)
                bits = bb.getShort(bodyOff + 14).toInt() and 0xFFFF
            } else if (id == "data" && safeSz > 0) {
                dataOff = bodyOff
                dataLen = safeSz
            }
            if (csz < 0) break
            pos = bodyOff + safeSz + (safeSz and 1)
        }

        if (dataOff < 0 || dataLen <= 0 || nCh <= 0 || sr !in 4000..192000) return null
        if (fmtTag != 1 && fmtTag != 3) return null
        val bps = when (bits) {
            8 -> 1
            16 -> 2
            24 -> 3
            32 -> 4
            else -> return null
        }
        val frameBytes = bps * nCh
        val nFrames = dataLen / frameBytes
        if (nFrames <= 0) return null

        val mono = FloatArray(nFrames)
        val invCh = 1f / nCh.toFloat()
        for (i in 0 until nFrames) {
            var sum = 0f
            val base = dataOff + i * frameBytes
            for (c in 0 until nCh) {
                val p = base + c * bps
                val v = when {
                    fmtTag == 3 && bps == 4 -> bb.getFloat(p)
                    bps == 2 -> bb.getShort(p).toFloat() / 32768f
                    bps == 1 -> ((rawWav[p].toInt() and 0xFF) - 128).toFloat() / 128f
                    bps == 3 -> {
                        val w = ((rawWav[p].toInt() and 0xFF) shl 8) or
                            ((rawWav[p + 1].toInt() and 0xFF) shl 16) or
                            ((rawWav[p + 2].toInt() and 0xFF) shl 24)
                        w.toFloat() / 2147483648f
                    }
                    else -> bb.getInt(p).toFloat() / 2147483648f
                }
                sum += if (v.isFinite()) v else 0f
            }
            mono[i] = sum * invCh
        }

        var first = 0
        while (first < nFrames && abs(mono[first]) < SILENCE_THRESH) first++
        var last = nFrames - 1
        while (last > first && abs(mono[last]) < SILENCE_THRESH) last--

        val padSmp = (sr * PAD_MS) / 1000
        val trimStart: Int
        val trimEnd: Int
        if (first >= last) {
            trimStart = 0
            trimEnd = min(nFrames, sr / 4)
        } else {
            trimStart = max(0, first - padSmp)
            trimEnd = min(nFrames, last + 1 + padSmp)
        }

        val maxFrames = sr * maxSeconds.coerceAtLeast(1)
        val outLen = min(trimEnd - trimStart, maxFrames).coerceAtLeast(1)
        var peak = 0f
        for (i in 0 until outLen) {
            val a = abs(mono[trimStart + i])
            if (a > peak) peak = a
        }
        val gain = if (peak > 1e-4f) (TARGET_PEAK / peak).coerceAtMost(8f) else 1f
        val pcm16 = ShortArray(outLen)
        for (i in 0 until outLen) {
            val s = (mono[trimStart + i] * gain).coerceIn(-1f, 1f)
            pcm16[i] = (s * 32767f).toInt().toShort()
        }
        return NormalizedWav(
            sampleRate = sr,
            pcm16Mono = pcm16,
            wavBytes = encodeWav16Mono(pcm16, sr),
            durationSec = outLen.toFloat() / sr.toFloat(),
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
