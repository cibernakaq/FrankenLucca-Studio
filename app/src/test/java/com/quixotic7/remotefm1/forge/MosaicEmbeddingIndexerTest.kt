// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1.forge

import com.quixotic7.remotefm1.ui.faceplate.protocol.V548ParitySysEx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class MosaicEmbeddingIndexerTest {
    @Test
    fun distinctSpectraProduceDistinctL2NormalizedEmbeddings() {
        val lowSine = FloatArray(512) { i -> sin(2.0 * PI * 180.0 * i / 44100.0).toFloat() }
        val highSine = FloatArray(512) { i -> sin(2.0 * PI * 6500.0 * i / 44100.0).toFloat() }
        val (eLow, _) = MosaicEmbeddingIndexer.computeAtomEmbedding16(lowSine, 44100)
        val (eHigh, _) = MosaicEmbeddingIndexer.computeAtomEmbedding16(highSine, 44100)

        fun norm(v: FloatArray): Float = sqrt(v.fold(0f) { acc, x -> acc + x * x })
        assertEquals(1.0f, norm(eLow), 1e-3f)
        assertEquals(1.0f, norm(eHigh), 1e-3f)
        assertTrue("High sine centroid should exceed low sine centroid", eHigh[12] > eLow[12])
    }

    @Test
    fun defaultCorpusAndSysExPutFrameAreValid7Bit() {
        val corpus = MosaicEmbeddingIndexer.buildPerceptualDefaultCorpus(64)
        assertEquals(64, corpus.size)
        val frame = V548ParitySysEx.mosaicEmbedPut(17, corpus[17])
        assertEquals(26, frame.size)
        assertEquals(0xF0.toByte(), frame[0])
        assertEquals(0xF7.toByte(), frame.last())
        assertEquals(94.toByte(), frame[5])
        assertEquals(52.toByte(), frame[6])
        assertEquals(2.toByte(), frame[7])
        assertEquals(17.toByte(), frame[8])
        for (i in 1 until frame.lastIndex) {
            assertTrue("Byte $i must be 7-bit safe", (frame[i].toInt() and 0x80) == 0)
        }
    }
}
