// SPDX-License-Identifier: Apache-2.0
package com.quixotic7.remotefm1.ai

import com.quixotic7.remotefm1.midi.MidiFileBridge
import com.quixotic7.remotefm1.midi.SmfFile
import com.quixotic7.remotefm1.ui.faceplate.PadScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class BasicPitchRunnerTest {

    @Test
    fun validatesBundledBasicPitchTfliteAssetSizeAndHeader() {
        val candidatePaths = listOf(
            File("src/main/assets/${BasicPitchRunner.MODEL_ASSET_NAME}"),
            File("app/src/main/assets/${BasicPitchRunner.MODEL_ASSET_NAME}"),
        )
        val assetFile = candidatePaths.firstOrNull { it.isFile }
            ?: error("Missing bundled asset ${BasicPitchRunner.MODEL_ASSET_NAME}")

        val bytes = assetFile.readBytes()
        assertTrue("Expected non-empty model <= 10 MB, got ${bytes.size}", bytes.size in 32..BasicPitchRunner.MAX_BUNDLED_MODEL_BYTES)
        assertTrue("Expected valid TFL3 FlatBuffer header", BasicPitchRunner.validateModelHeader(bytes))
        assertEquals('T'.code.toByte(), bytes[4])
        assertEquals('F'.code.toByte(), bytes[5])
        assertEquals('L'.code.toByte(), bytes[6])
        assertEquals('3'.code.toByte(), bytes[7])

        assertFalse(BasicPitchRunner.validateModelHeader(byteArrayOf()))
        assertFalse(BasicPitchRunner.validateModelHeader(ByteArray(64) { 0x42 }))

        val runner = BasicPitchRunner()
        assertEquals(BasicPitchRunner.TAG_UNINITIALIZED, runner.initialize(null))
        runner.close()
    }

    @Test
    fun posteriorPeakDecoderExtractsPolyphonicNotesAndFiltersShortGlitches() {
        val frames = 80
        val noteMat = FloatArray(frames * BasicPitchRunner.NUM_PITCH_BINS)
        val onsetMat = FloatArray(frames * BasicPitchRunner.NUM_PITCH_BINS)
        val contourMat = FloatArray(frames * BasicPitchRunner.NUM_CONTOUR_BINS)

        fun setNote(t: Int, midi: Int, noteProb: Float, onsetProb: Float = 0f, contourShift: Int = 0) {
            val k = midi - BasicPitchRunner.MIDI_OFFSET
            noteMat[t * BasicPitchRunner.NUM_PITCH_BINS + k] = noteProb
            if (onsetProb > 0f) onsetMat[t * BasicPitchRunner.NUM_PITCH_BINS + k] = onsetProb
            val cBin = (k * BasicPitchRunner.CONTOUR_BINS_PER_SEMITONE + 1 + contourShift)
                .coerceIn(0, BasicPitchRunner.NUM_CONTOUR_BINS - 1)
            contourMat[t * BasicPitchRunner.NUM_CONTOUR_BINS + cBin] = 0.9f
        }

        // C4 (60) + E4 (64) + G4 (67) triad from frame 10..42
        for (t in 10..42) {
            val onset = if (t == 10) 0.92f else 0.05f
            setNote(t, 60, 0.88f, onset, contourShift = 0)
            setNote(t, 64, 0.85f, onset, contourShift = 1) // +33.3 cents
            setNote(t, 67, 0.82f, onset, contourShift = 0)
        }
        // Short 3-frame glitch at MIDI 72 (should be filtered by minNoteLenFrames = 8)
        for (t in 55..57) {
            setNote(t, 72, 0.90f, if (t == 55) 0.90f else 0.1f)
        }

        val decoded = BasicPitchRunner.posteriorPeakDecoder(
            noteMatrix = noteMat,
            onsetMatrix = onsetMat,
            contourMatrix = contourMat,
            numFrames = frames,
            onsetThresh = 0.50f,
            frameThresh = 0.30f,
            minNoteLenFrames = 8,
        )

        assertEquals(3, decoded.size)
        assertEquals(listOf(60, 64, 67), decoded.map { it.midi })

        val frameSec = BasicPitchRunner.FFT_HOP.toDouble() / BasicPitchRunner.BASIC_PITCH_SAMPLE_RATE.toDouble()
        for (n in decoded) {
            assertEquals(10.0 * frameSec, n.startSec, 0.02)
            assertEquals(33.0 * frameSec, n.durationSec, 0.03)
            assertTrue("Expected strong velocity, got ${n.velocity}", n.velocity in 90..127)
        }
        assertTrue("Expected positive contour cents on E4, got ${decoded[1].pitchBendCents}", decoded[1].pitchBendCents > 20f)
    }

    @Test
    fun resamplerAndWindowUnwrapPreserveDurationAndFrameAlignment() {
        val sr48 = 48000
        val lenSec = 2.5
        val pcm48 = FloatArray((sr48 * lenSec).toInt()) { i ->
            kotlin.math.sin(2.0 * Math.PI * 440.0 * i / sr48).toFloat() * 0.5f
        }
        val pcm22k = BasicPitchRunner.resampleTo22050Mono(pcm48, sr48)
        assertEquals(BasicPitchRunner.BASIC_PITCH_SAMPLE_RATE * lenSec, pcm22k.size.toDouble(), 10.0)

        val windows = BasicPitchRunner.windowAudioTo22050Chunks(pcm22k)
        assertTrue("Expected at least 2 overlapping windows for 2.5s", windows.size >= 2)
        for (w in windows) {
            assertEquals(BasicPitchRunner.N_SAMPLES, w.size)
        }

        // Inject constant 0.75f activation in every frame of bin 40 across all windows and verify unwrap
        val winNotes = windows.map {
            FloatArray(BasicPitchRunner.ANNOT_N_FRAMES * BasicPitchRunner.NUM_PITCH_BINS).also { mat ->
                for (t in 0 until BasicPitchRunner.ANNOT_N_FRAMES) {
                    mat[t * BasicPitchRunner.NUM_PITCH_BINS + 40] = 0.75f
                }
            }
        }
        val totalFrames = kotlin.math.ceil(pcm22k.size.toDouble() / BasicPitchRunner.FFT_HOP).toInt()
        val unwrapped = BasicPitchRunner.unwrapWindows(winNotes, BasicPitchRunner.NUM_PITCH_BINS, totalFrames)
        assertEquals(totalFrames * BasicPitchRunner.NUM_PITCH_BINS, unwrapped.size)
        for (f in 2 until totalFrames - 2) {
            assertEquals(0.75f, unwrapped[f * BasicPitchRunner.NUM_PITCH_BINS + 40], 1e-4f)
        }
    }

    @Test
    fun scaleQuantizationAndSmfBridgeCompatibilityWorkForBasicPitchAndPyin() {
        // C#4 (61) -> D4 (62) or C4 (60) in C Major; F#4 (66) -> F4 (65) or G4 (67)
        val cMajMask = BasicPitchRunner.computeScaleMask(PadScale.MAJOR, 0)
        assertEquals(0b101010110101, cMajMask)
        val snappedCSharp = BasicPitchRunner.snapMidiToScale(61, PadScale.MAJOR, 0)
        assertTrue(snappedCSharp == 60 || snappedCSharp == 62)

        // Unpack synthetic pYIN output + combine with BasicPitch buildQuantizedSmf
        val pyinPacked = doubleArrayOf(
            61.0, 104.0, 0.02, 0.24,
            64.0, 98.0, 0.51, 0.22,
            67.0, 112.0, 1.00, 0.45,
        )
        val pyinNotes = AudioToMidiNative.unpackRecordedNotes(pyinPacked)
        assertEquals(3, pyinNotes.size)

        val smf = BasicPitchRunner.buildQuantizedSmf(
            notes = pyinNotes,
            targetTrack = 1,
            bpm = 120.0,
            scale = PadScale.MAJOR,
            rootSemitone = 0,
            grid = AudioToMidiGrid.SIXTEENTH,
        )

        val encoded = smf.encode(targetFormat = 1)
        val reparsed = SmfFile.parse(encoded)
        assertEquals(3, reparsed.totalNotes)
        val notes = reparsed.tracks.first().notes
        assertTrue(notes.all { it.channel == 1 })
        assertTrue(notes.all { it.startTick % 120L == 0L })
        assertTrue(notes.all { it.durationTicks >= 120L && it.durationTicks % 120L == 0L })
        assertTrue(notes.all { (cMajMask and (1 shl (it.note % 12))) != 0 })

        // Verify MidiFileBridge accepts the generated SmfFile and prepares op 125 payload cleanly
        val bridge = MidiFileBridge()
        val plan = bridge.loadSmf("audio_to_midi.mid", reparsed)
        assertEquals(1, plan.sources.size)
        val payload = bridge.preparePayloadForFirmware()
        assertNotNull(payload)
        assertTrue(payload!!.bytes.size in 20..MidiFileBridge.MAX_FIRMWARE_SYSEX_CAP)
        assertTrue(abs(plan.fileSummary.bpm - 120.0) < 0.5)
    }
}
