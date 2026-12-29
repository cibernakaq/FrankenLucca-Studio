// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.ai.RaveArchetype
import com.quixotic7.remotefm1.ai.RaveControlParams
import com.quixotic7.remotefm1.ai.RaveNeuralBridge
import com.quixotic7.remotefm1.ui.faceplate.ButtonNames
import com.quixotic7.remotefm1.ui.faceplate.GenLabControllerState
import com.quixotic7.remotefm1.ui.faceplate.GenLabMode
import com.quixotic7.remotefm1.ui.faceplate.PanelEngine
import com.quixotic7.remotefm1.ui.faceplate.TonnetzMath
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

class GenLabAndRaveTest {

    private fun assetFile(relPath: String): File {
        val candidates = listOf(
            File("src/main/assets/$relPath"),
            File("app/src/main/assets/$relPath"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Missing test asset $relPath from cwd=${File("").absolutePath}")
    }

    @Test
    fun genLabAll31ModesAndOp87Ns2Sub2To6SysExAndInteractiveState() {
        assertEquals(40, GenLabMode.entries.size)
        assertEquals(0, GenLabMode.GRIDS.id)
        assertEquals(17, GenLabMode.GENET.id)
        assertEquals(18, GenLabMode.ORACL.id)
        assertEquals(27, GenLabMode.MAPEL.id)
        assertEquals(30, GenLabMode.PETRI.id)
        assertEquals(31, GenLabMode.TURNG.id)
        assertEquals(39, GenLabMode.POLY.id)
        assertEquals((0..39).toList(), GenLabMode.entries.map { it.id })

        // Verify ED_CRV op 87 ns=2 sub=2..6 byte framing (7-bit clean)
        val sent = mutableListOf<ByteArray>()
        val ctrl = GenLabControllerState()

        ctrl.selectMode(GenLabMode.LIFE2, trk = 2) { sent.add(it); true }
        assertEquals(87.toByte(), sent.last()[5])
        assertEquals(2.toByte(), sent.last()[6]) // ns=2
        assertEquals(2.toByte(), sent.last()[7]) // sub=2
        assertEquals(2.toByte(), sent.last()[8]) // trk=2
        assertEquals(13.toByte(), sent.last()[9]) // LIFE2=13

        // Life 2D cell toggle (sub=4, act=0) + Step Gen (sub=4, act=1)
        val initialAlive = ctrl.aliveCellCount()
        assertEquals(5, initialAlive) // canonical Glider has 5 cells
        assertTrue(ctrl.toggleLifeCell(9, 11, trk = 1) { sent.add(it); true })
        assertEquals(6, ctrl.aliveCellCount())
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 2, 4, 1, 0, 9, 11, 0xF7.toByte()),
            sent.last(),
        )
        ctrl.stepLifeGeneration(trk = 1) { sent.add(it); true }
        assertEquals(1, ctrl.lifeGeneration)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 2, 4, 1, 1, 0xF7.toByte()),
            sent.last(),
        )

        // Tonnetz Neo-Riemannian P/L/R/N/S/H involutions & sub=6 SysEx
        val cMaj = TonnetzMath.Triad(0, false)
        assertEquals(TonnetzMath.Triad(0, true), TonnetzMath.applyTransform(cMaj, 'P'))
        assertEquals(TonnetzMath.Triad(4, true), TonnetzMath.applyTransform(cMaj, 'L'))
        assertEquals(TonnetzMath.Triad(9, true), TonnetzMath.applyTransform(cMaj, 'R'))
        for (op in TonnetzMath.OPS) {
            val twice = TonnetzMath.applyTransform(TonnetzMath.applyTransform(cMaj, op), op)
            assertEquals("Neo-Riemannian $op must be an involution", cMaj, twice)
        }
        val transformed = ctrl.applyTonnetzTransform('L', trk = 3) { sent.add(it); true }
        assertEquals("Em", transformed.label)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 2, 6, 3, 1, 4, 0, 0, 0xF7.toByte()),
            sent.last(),
        )

        // GENETIC breeder sub=5 (evolve act=0, lock act=1, rating act=2) + Print -> Step sub=3
        assertTrue(ctrl.toggleGeneticStepLock(step = 5, trk = 0) { sent.add(it); true })
        assertTrue(ctrl.isStepLocked(5))
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 2, 5, 0, 1, 5, 0xF7.toByte()),
            sent.last(),
        )

        ctrl.setGeneticRating(index = 2, rating = 91, trk = 0) { sent.add(it); true }
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 2, 5, 0, 2, 2, 91, 0xF7.toByte()),
            sent.last(),
        )

        ctrl.evolveGenetic(trk = 0) { sent.add(it); true }
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 2, 5, 0, 0, 0xF7.toByte()),
            sent.last(),
        )

        ctrl.printToStep(trk = 3) { sent.add(it); true }
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 2, 3, 3, 0xF7.toByte()),
            sent.last(),
        )

        for (pkt in sent) {
            assertEquals(WorkstationSysEx.SYSEX_START, pkt[0])
            assertEquals(WorkstationSysEx.SYSEX_END, pkt.last())
            for (i in 1 until pkt.lastIndex) {
                assertTrue("SysEx byte must be 7-bit", (pkt[i].toInt() and 0x80) == 0)
            }
        }
    }

    @Test
    fun raveTinyInt8TfliteHasValidTfl3HeaderUnder512KbAndDrivesBridge() {
        val modelFile = assetFile(RaveNeuralBridge.MODEL_ASSET_NAME)
        val bytes = modelFile.readBytes()
        assertTrue(
            "rave_tiny_int8.tflite (${bytes.size} B) must be strictly < 512 KB",
            bytes.size in 1024 until RaveNeuralBridge.MAX_MODEL_BYTES,
        )
        assertTrue("rave_tiny_int8.tflite must carry valid TFL3 FlatBuffer identifier", RaveNeuralBridge.validateTfliteHeader(bytes))

        val plan = RaveNeuralBridge.parseTfliteMlpPlan(bytes)
        assertNotNull("FlatBuffer MLP plan must parse cleanly", plan)
        assertEquals(16, plan!!.inDim)
        assertEquals(16, plan.outDim)
        assertEquals(3, plan.layers.size)
        assertTrue("Layer 0 must contain INT8 quantized weights", plan.layers[0].weightsQ8 != null)

        // Reject invalid header
        assertFalse(RaveNeuralBridge.validateTfliteHeader(byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)))

        val injectedCalls = mutableListOf<Pair<Int, FloatArray>>()
        val fakeEngine = object : PanelEngine {
            override fun event(type: Int, index: Int, value: Int) = true
            override fun matrixButton(label: Int) = -1
            override fun matrixEncoder(role: Int) = -1
            override fun panel(out: IntArray) = 0
            override fun preview(have: Int, buf: ByteBuffer) = 0
            override val buttonNamesGen = 1
            override fun buttonNames() = ButtonNames.STANDARD
            override fun injectRaveLatent(track: Int, latent: FloatArray): Boolean {
                injectedCalls.add(track to latent.copyOf())
                return true
            }
        }
        val bridge = RaveNeuralBridge()
        assertEquals(RaveNeuralBridge.TAG_LOCAL_Q8, bridge.initialize(null))
        assertTrue(bridge.loadCustomModelBytes(null, bytes, "rave_tiny_int8.tflite"))
        assertEquals(bytes.size, bridge.loadedModelBytesCount)

        val latents = RaveArchetype.entries.map { arch ->
            val res = bridge.inferAndInject(
                RaveControlParams(archetype = arch, timbre = 0.7f, brightness = 0.8f, morph = 0.4f),
                track = 2,
                injectLatent = fakeEngine::injectRaveLatent,
            )
            assertTrue(res.injectedToCore)
            assertEquals(16, res.latent16.size)
            assertTrue(res.latent16.all { it.isFinite() && it in -3.0f..3.0f })
            assertTrue(res.latent16.any { abs(it) > 0.05f })
            res.latent16
        }

        assertEquals(RaveArchetype.entries.size, injectedCalls.size)
        assertTrue(injectedCalls.all { it.first == 2 && it.second.size == 16 })
        // Distinct archetypes produce distinct latent vectors
        val diff01 = latents[0].indices.sumOf { i -> abs(latents[0][i] - latents[1][i]).toDouble() }
        assertTrue("VIOLIN vs TENOR latent vectors must differ ($diff01)", diff01 > 0.25)

        bridge.close()
    }
}
