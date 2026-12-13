// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1.ai

import com.quixotic7.remotefm1.ui.faceplate.commitAiSeqStepsToFirmware
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class SymbolicGrooveTest {

    @Test
    fun validatesBundledSymbolicGrooveTfliteAssetSizeAndTfl3Header() {
        val candidates = listOf(
            File("src/main/assets/${SymbolicGrooveBridge.MODEL_ASSET_NAME}"),
            File("app/src/main/assets/${SymbolicGrooveBridge.MODEL_ASSET_NAME}"),
        )
        val assetFile = candidates.firstOrNull { it.isFile }
            ?: error("Missing bundled asset ${SymbolicGrooveBridge.MODEL_ASSET_NAME}")

        val bytes = assetFile.readBytes()
        assertTrue(
            "Expected non-empty .tflite strictly < 1.5 MB, got ${bytes.size} bytes",
            bytes.size in 64 until SymbolicGrooveBridge.MAX_MODEL_BYTES,
        )
        assertTrue("Expected valid TFL3 FlatBuffer header", SymbolicGrooveBridge.validateModelHeader(bytes))
        assertEquals('T'.code.toByte(), bytes[4])
        assertEquals('F'.code.toByte(), bytes[5])
        assertEquals('L'.code.toByte(), bytes[6])
        assertEquals('3'.code.toByte(), bytes[7])

        assertFalse(SymbolicGrooveBridge.validateModelHeader(byteArrayOf()))
        assertFalse(SymbolicGrooveBridge.validateModelHeader(ByteArray(128) { 0x55 }))

        val bridge = SymbolicGrooveBridge()
        val tag = bridge.initialize(null)
        assertTrue(tag == SymbolicGrooveBridge.TAG_LOCAL_Q8 || tag == SymbolicGrooveBridge.TAG_NATIVE_JNI)
        bridge.close()
    }

    @Test
    fun groove2gRespectsVelocityAndNudgeBoundsAcrossAllFiveStyles() {
        val bridge = SymbolicGrooveBridge()
        val inputSteps = List(16) { i ->
            if (i % 2 == 0 || i == 3 || i == 7 || i == 11 || i == 15) {
                AiSeqStep(index = i, note = 60 + (i % 7), vel = if (i % 4 == 0) 114 else 92, accent = (i % 4 == 0))
            } else {
                AiSeqStep(index = i, note = -1, vel = 0)
            }
        }

        // Strength = 0 preserves input velocities and yields 0 nudge
        val zeroRes = bridge.humanizeGroove(inputSteps, GrooveStyle.MPC_SWING, strength = 0, seed = 42)
        for (i in inputSteps.indices) {
            assertEquals(inputSteps[i].vel, zeroRes.steps[i].vel)
            assertEquals(0, zeroRes.steps[i].nudge)
        }

        // Strength = 85 across all 5 styles stays strictly bounded & deterministic
        val styleResults = GrooveStyle.entries.map { style ->
            val a = bridge.humanizeGroove(inputSteps, style, strength = 85, seed = 2026)
            val b = bridge.humanizeGroove(inputSteps, style, strength = 85, seed = 2026)
            assertEquals(12, a.activeCount)
            assertEquals(a.steps, b.steps)

            for (s in a.steps) {
                if (s.isActive) {
                    assertTrue("Velocity out of [1..127]: ${s.vel}", s.vel in 1..127)
                    assertTrue("Nudge out of [-24..24]: ${s.nudge}", s.nudge in -24..24)
                    if (style == GrooveStyle.TIGHT_TECHNO) {
                        assertTrue("Techno nudge too wide: ${s.nudge}", abs(s.nudge) <= 6)
                    }
                } else {
                    assertEquals(0, s.vel)
                    assertEquals(0, s.nudge)
                }
            }
            a
        }

        // MPC_SWING delays odd 16th steps positively
        assertTrue(styleResults[GrooveStyle.MPC_SWING.ordinal].steps[3].nudge > 0)
        assertTrue(styleResults[GrooveStyle.MPC_SWING.ordinal].steps[7].nudge > 0)

        // Distinct styles produce measurably different timing/velocity profiles
        for (i in styleResults.indices) {
            for (j in i + 1 until styleResults.size) {
                val diff = styleResults[i].steps.indices.sumOf { k ->
                    abs(styleResults[i].steps[k].nudge - styleResults[j].steps[k].nudge) +
                        abs(styleResults[i].steps[k].vel - styleResults[j].steps[k].vel)
                }
                assertTrue("Styles $i and $j should differ meaningfully (diff=$diff)", diff > 15)
            }
        }
        bridge.close()
    }

    @Test
    fun inpaintPreservesUnmaskedStepsBitForBitAndQuantizesTonalScales() {
        val bridge = SymbolicGrooveBridge()
        // Include deliberate out-of-scale pitches (C#4=61, F#4=66) outside the masked range
        val baseSteps = List(32) { i ->
            when (i) {
                0 -> AiSeqStep(i, note = 60, vel = 111)
                3 -> AiSeqStep(i, note = 61, vel = 77)
                7 -> AiSeqStep(i, note = 67, vel = 93)
                24 -> AiSeqStep(i, note = 66, vel = 84)
                28 -> AiSeqStep(i, note = 64, vel = 105)
                else -> AiSeqStep(i, note = -1, vel = 0)
            }
        }

        val maskStart = 8
        val maskEnd = 23

        for (scale in AiSeqScale.entries) {
            val rootPc = (scale.id * 5) % 12
            val scaleMask = SymbolicGrooveBridge.buildScaleMask(rootPc, scale.id)

            val resA = bridge.inpaintSteps(
                steps = baseSteps,
                maskStart = maskStart,
                maskEnd = maskEnd,
                rootPc = rootPc,
                scale = scale,
                density = 75,
                seed = 777,
            )
            val resB = bridge.inpaintSteps(
                steps = baseSteps,
                maskStart = maskStart,
                maskEnd = maskEnd,
                rootPc = rootPc,
                scale = scale,
                density = 75,
                seed = 777,
            )

            assertEquals(resA.filledCount, resB.filledCount)
            assertEquals(resA.steps, resB.steps)
            assertTrue("Expected at least 4 filled steps for density 75", resA.filledCount >= 4)

            for (i in baseSteps.indices) {
                val out = resA.steps[i]
                if (i !in maskStart..maskEnd) {
                    assertEquals("Unmasked note changed at step $i", baseSteps[i].note, out.note)
                    assertEquals("Unmasked vel changed at step $i", baseSteps[i].vel, out.vel)
                    assertFalse(out.inpainted)
                } else {
                    assertTrue(out.inpainted)
                    if (out.isActive) {
                        assertTrue("Note out of [24..108]: ${out.note}", out.note in 24..108)
                        assertTrue("Vel out of [1..127]: ${out.vel}", out.vel in 1..127)
                        if (scale.isTonal) {
                            val pc = out.note % 12
                            assertTrue(
                                "Out-of-scale pitch ${out.note} (pc=$pc) for ${scale.displayName} root=$rootPc",
                                (scaleMask and (1 shl pc)) != 0,
                            )
                        }
                    } else {
                        assertEquals(-1, out.note)
                        assertEquals(0, out.vel)
                    }
                }
            }
        }
        bridge.close()
    }

    @Test
    fun commitAiSeqStepsToFirmwareEmitsValidEdTrackStepSysExFrames() {
        val bridge = SymbolicGrooveBridge()
        val seedSteps = List(16) { i ->
            if (i % 4 == 0) AiSeqStep(i, 60 + (i / 4) * 2, 104, accent = (i == 0))
            else AiSeqStep(i, -1, 0)
        }
        val inpainted = bridge.inpaintSteps(
            steps = seedSteps,
            maskStart = 8,
            maskEnd = 15,
            rootPc = 0,
            scale = AiSeqScale.MINOR,
            density = 70,
            seed = 123,
        )
        val grooved = bridge.humanizeGroove(inpainted.steps, GrooveStyle.MPC_SWING, strength = 80, seed = 123)

        val sent = ArrayList<ByteArray>()
        val frames = commitAiSeqStepsToFirmware(trk = 2, steps = grooved.steps) { frame ->
            sent.add(frame)
            true
        }
        assertEquals(16, frames.size)
        assertEquals(16, sent.size)
        for ((idx, frame) in frames.withIndex()) {
            assertEquals(0xF0.toByte(), frame.first())
            assertEquals(0xF7.toByte(), frame.last())
            assertEquals(0x1E.toByte(), frame[4]) // ED_TRACK_STEP
            assertEquals(2.toByte(), frame[5])    // track 2
            assertEquals(idx.toByte(), frame[6])  // step index
        }
        bridge.close()
    }
}
