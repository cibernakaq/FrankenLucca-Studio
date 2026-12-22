// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ui.faceplate.deck.FL_SCRIPT_TEMPLATES
import com.quixotic7.remotefm1.ui.faceplate.deck.GenoStatusSnapshot
import com.quixotic7.remotefm1.ui.faceplate.deck.SYNTH_DSL_TEMPLATES
import com.quixotic7.remotefm1.ui.faceplate.deck.decodeWavMonoFloat
import com.quixotic7.remotefm1.ui.faceplate.deck.parseDslResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DslBridgeTest {
    @Test
    fun templatesAndResponseParserWork() {
        assertEquals(4, FL_SCRIPT_TEMPLATES.size)
        assertEquals(4, SYNTH_DSL_TEMPLATES.size)
        assertTrue(FL_SCRIPT_TEMPLATES.any { it.second.contains("WASSERSTEIN") })
        assertTrue(SYNTH_DSL_TEMPLATES.all { it.second.contains(">>") })

        val ok = parseDslResponse("OK:12")
        assertTrue(ok.first)
        assertTrue(ok.second.contains("12"))

        val err = parseDslResponse("ERR:3:Unknown engine")
        assertFalse(err.first)
        assertEquals("3:Unknown engine", err.second)
    }

    @Test
    fun genoStatusDecodesHasParentsBit() {
        val raw = IntArray(12)
        raw[0] = 5
        raw[1] = 0x05
        raw[2] = 3
        raw[3] = 2 or (0b00101010 shl 8) or (1 shl 16)
        raw[4] = 880
        val snap = GenoStatusSnapshot.parse(raw, 1)
        assertTrue(snap.initialized)
        assertTrue(snap.hasParents)
        assertEquals(2, snap.undoCount)
        assertTrue(snap.isStarred(1))
        assertEquals(88.0f, snap.branchFitnessPct[0], 0.01f)
    }

    @Test
    fun wavDecoderParses16BitMonoPcm() {
        val n = 256
        val bb = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt(36 + n * 2)
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16)
        bb.putShort(1) // PCM
        bb.putShort(1) // mono
        bb.putInt(44100)
        bb.putInt(44100 * 2)
        bb.putShort(2)
        bb.putShort(16)
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(n * 2)
        for (i in 0 until n) bb.putShort(((i - 128) * 100).toShort())

        val decoded = decodeWavMonoFloat(bb.array())
        assertNotNull(decoded)
        assertEquals(n, decoded!!.first.size)
        assertEquals(44100, decoded.second)
    }
}
