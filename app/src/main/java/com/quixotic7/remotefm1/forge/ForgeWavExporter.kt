// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Offline NPU Studio Forge — PCM16 RIFF/WAVE + `smpl` exporter (<= 2 MiB FS1_BUF_CAP) + ED_CRV op 94 sub 54.
package com.quixotic7.remotefm1.forge

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class ForgeLoadTarget(val id: Int, val label: String) {
    SAMPLE(0, "#4 SAMPLE"),
    GRNSM(1, "#50 GRNSM"),
    SLICE(2, "#13 SLICE"),
    MOSAIC(3, "#68 MOSAIC"),
}

object ForgeWavExporter {
    const val MAX_WAV_BYTES = 2 * 1024 * 1024 // FS1_BUF_CAP
    const val TARGET_PEAK_DBFS = -1.5
    const val SAMPLE_RATE_44K = 44100
    private const val HEADER_BYTES = 12 + 24 + 68 + 8 // RIFF + fmt + smpl + data header = 112 B

    /** Normalizes float PCM to -1.5 dBFS peak and encodes mono/stereo PCM16 RIFF/WAVE + `smpl` chunk. */
    fun encodePcm16Wav(
        pcm: FloatArray,
        channels: Int = 1,
        sampleRate: Int = SAMPLE_RATE_44K,
        rootMidiNote: Int = 60,
    ): ByteArray {
        val ch = channels.coerceIn(1, 2)
        val maxDataBytes = MAX_WAV_BYTES - HEADER_BYTES
        val maxSamples = maxDataBytes / 2
        val nSamples = pcm.size.coerceAtMost(maxSamples)
        val frames = nSamples / ch
        val usedSamples = frames * ch
        val dataBytes = usedSamples * 2
        val totalBytes = HEADER_BYTES + dataBytes

        var peak = 0f
        for (i in 0 until usedSamples) {
            val v = if (pcm[i].isFinite()) abs(pcm[i]) else 0f
            if (v > peak) peak = v
        }
        val targetLin = 10.0.pow(TARGET_PEAK_DBFS / 20.0).toFloat()
        val gain = if (peak > 1e-6f) targetLin / peak else 1f

        val bb = ByteBuffer.allocate(totalBytes).order(ByteOrder.LITTLE_ENDIAN)
        // RIFF header
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt(totalBytes - 8)
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        // fmt chunk (PCM 16-bit)
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16)
        bb.putShort(1)
        bb.putShort(ch.toShort())
        bb.putInt(sampleRate)
        bb.putInt(sampleRate * ch * 2)
        bb.putShort((ch * 2).toShort())
        bb.putShort(16)
        // smpl chunk (60 B payload -> unity MIDI note)
        bb.put("smpl".toByteArray(Charsets.US_ASCII))
        bb.putInt(60)
        bb.putInt(0) // manufacturer
        bb.putInt(0) // product
        bb.putInt(max(1, (1_000_000_000.0 / sampleRate).roundToInt())) // sample period ns
        bb.putInt(rootMidiNote.coerceIn(0, 127))
        bb.putInt(0) // pitch fraction
        bb.putInt(0) // smpte format
        bb.putInt(0) // smpte offset
        bb.putInt(0) // num sample loops
        bb.putInt(0) // sampler data
        repeat(6) { bb.putInt(0) } // 24 B pad to 60 B
        // data chunk
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(dataBytes)
        for (i in 0 until usedSamples) {
            val s = if (pcm[i].isFinite()) (pcm[i] * gain).coerceIn(-1f, 1f) else 0f
            bb.putShort((s * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
        }
        return bb.array()
    }

    /** Atomically writes WAV into `<workspace>/data/samples/<name>.wav` and returns the File. */
    fun writeToWorkspace(samplesDir: File, fileName: String, wavBytes: ByteArray): File {
        require(wavBytes.size <= MAX_WAV_BYTES) { "WAV exceeds FS1_BUF_CAP ($MAX_WAV_BYTES bytes)" }
        val safeName = ForgeModelManifest.validateRelativePath(fileName)
        samplesDir.mkdirs()
        val tmp = File(samplesDir, ".$safeName.tmp")
        val dst = File(samplesDir, safeName)
        tmp.writeBytes(wavBytes)
        if (!tmp.renameTo(dst)) {
            tmp.copyTo(dst, overwrite = true)
            tmp.delete()
        }
        return dst
    }

    /** Builds `ED_CRV op 94 sub 54` payload `[94, 54, target_id, slot, filename_ascii...]` for Core C auto-load. */
    fun buildAutoLoadSysexPayload(target: ForgeLoadTarget, slot: Int, fileName: String): ByteArray {
        val safe = ForgeModelManifest.validateRelativePath(fileName).take(46)
        val out = ByteArrayOutputStream(4 + safe.length)
        out.write(94)
        out.write(54)
        out.write(target.id and 0x7F)
        out.write(slot.coerceIn(0, 3) and 0x7F)
        for (c in safe) {
            val b = c.code
            if (b in 0x20..0x7E) out.write(b)
        }
        return out.toByteArray()
    }
}
