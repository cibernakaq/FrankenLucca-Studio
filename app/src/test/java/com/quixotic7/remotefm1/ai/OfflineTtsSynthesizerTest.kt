// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
package com.quixotic7.remotefm1.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class OfflineTtsSynthesizerTest {

    private fun buildStereoPcm16Wav(sr: Int, left: ShortArray, right: ShortArray): ByteArray {
        val frames = minOf(left.size, right.size)
        val dataBytes = frames * 4
        val baos = ByteArrayOutputStream(44 + dataBytes)
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray(Charsets.US_ASCII))
        hdr.putInt(36 + dataBytes)
        hdr.put("WAVE".toByteArray(Charsets.US_ASCII))
        hdr.put("fmt ".toByteArray(Charsets.US_ASCII))
        hdr.putInt(16)
        hdr.putShort(1) // PCM
        hdr.putShort(2) // Stereo
        hdr.putInt(sr)
        hdr.putInt(sr * 4)
        hdr.putShort(4)
        hdr.putShort(16)
        hdr.put("data".toByteArray(Charsets.US_ASCII))
        hdr.putInt(dataBytes)
        baos.write(hdr.array())
        val data = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            data.putShort(left[i])
            data.putShort(right[i])
        }
        baos.write(data.array())
        return baos.toByteArray()
    }

    @Test
    fun normalizeAndTrimWavDownmixesTrimsSilenceAndNormalizesPeak() {
        val sr = 22050
        val padSil = sr / 4   // 250 ms leading/trailing silence
        val body = sr / 5     // 200 ms tone
        val total = padSil + body + padSil
        val l = ShortArray(total)
        val r = ShortArray(total)
        for (i in 0 until body) {
            // Stereo +/-0.25 -> mono ~0.25 -> should normalize up to ~0.84 (-1.5 dBFS)
            val s = (if (i % 40 < 20) 8192 else -8192).toShort()
            l[padSil + i] = s
            r[padSil + i] = s
        }
        val raw = buildStereoPcm16Wav(sr, l, r)
        val norm = OfflineTtsSynthesizer.normalizeAndTrimWav(raw, maxSeconds = 10)
        assertNotNull(norm)
        norm!!
        assertEquals(sr, norm.sampleRate)
        // Trimmed length should be body + ~50 ms pad (well under original 700 ms)
        assertTrue("expected trimmed < 350ms, got ${norm.durationSec}", norm.durationSec in 0.22f..0.30f)

        // Peak normalized to ~0.84 * 32767 = 27524
        val peak = norm.pcm16Mono.maxOf { abs(it.toInt()) }
        assertTrue("expected peak near 27524, got $peak", peak in 26500..28000)

        // Output RIFF/WAVE mono 16-bit header checks
        val bb = ByteBuffer.wrap(norm.wavBytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(norm.wavBytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(norm.wavBytes, 8, 4, Charsets.US_ASCII))
        assertEquals(1, bb.getShort(22).toInt())  // mono
        assertEquals(sr, bb.getInt(24))
        assertEquals(16, bb.getShort(34).toInt()) // 16-bit
        assertEquals(norm.pcm16Mono.size * 2, bb.getInt(40))
    }

    @Test
    fun normalizeAndTrimWavRejectsCorruptHeader() {
        assertNull(OfflineTtsSynthesizer.normalizeAndTrimWav(ByteArray(16)))
        assertNull(OfflineTtsSynthesizer.normalizeAndTrimWav("NOT_A_VALID_WAV_HEADER_DATA_BUFFER_0123456789".toByteArray()))
    }
}
