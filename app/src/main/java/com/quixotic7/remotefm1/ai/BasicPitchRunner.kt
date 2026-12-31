// SPDX-License-Identifier: Apache-2.0
// Copyright (C) 2026 RemoteFM1 contributors
// Audio-to-MIDI engine:
//   1. AudioToMidiNative: JNI bridge to native lock-free Oboe tap (RFMOboeInput) + monophonic pYIN (AudioToMidiPyin)
//   2. BasicPitchRunner: On-device polyphonic Audio-to-MIDI using Spotify's Apache-2.0 Basic Pitch LiteRT (.tflite)
//      model via Google AI Edge LiteRT CompiledModel (Hexagon NPU -> GPU -> CPU) + MediaCodec audio decoder +
//      scale/grid quantization + Standard MIDI File (SmfFile) export for MidiFileBridge (ED_CRV op 125).
package com.quixotic7.remotefm1.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import com.quixotic7.remotefm1.midi.SmfFile
import com.quixotic7.remotefm1.midi.SmfNote
import com.quixotic7.remotefm1.midi.SmfTempoEvent
import com.quixotic7.remotefm1.midi.SmfTrack
import com.quixotic7.remotefm1.ui.faceplate.PadScale
import com.quixotic7.remotefm1.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** JNI bridge to native shared Oboe tap (`rfmi_tap_*`) and monophonic `AudioToMidiPyin`. */
object AudioToMidiNative {
    @Volatile
    private var loaded = false

    fun ensureLoaded() {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    com.quixotic7.remotefm1.NativeLibs.loadCore()
                    loaded = true
                }
            }
        }
    }

    @JvmStatic external fun nativePyinCreate(): Long
    @JvmStatic external fun nativePyinDestroy(ptr: Long)
    @JvmStatic external fun nativePyinReset(ptr: Long)
    @JvmStatic external fun nativePyinConfigure(
        ptr: Long,
        sampleRate: Int,
        hopSize: Int,
        channel: Int,
        pitchBendEnabled: Boolean,
        scaleMask: Int,
        gateDb: Float,
        minNoteMs: Float,
    )
    @JvmStatic external fun nativePyinTapClear()
    @JvmStatic external fun nativePyinTapAvailable(): Int
    @JvmStatic external fun nativePyinTapSampleRate(): Int
    @JvmStatic external fun nativePyinReadTap(dst: FloatArray, maxFrames: Int): Int
    @JvmStatic external fun nativePyinProcessTap(
        ptr: Long,
        rfmEngine: Any?,
        sendToEngine: Boolean,
        telemetryOut: FloatArray,
        midiEventsOut: IntArray,
    ): Int
    @JvmStatic external fun nativePyinFlush(
        ptr: Long,
        rfmEngine: Any?,
        sendToEngine: Boolean,
        midiEventsOut: IntArray,
    ): Int
    @JvmStatic external fun nativePyinProcessPcm(ptr: Long, pcm: FloatArray, sampleRate: Int)
    @JvmStatic external fun nativePyinTakeRecordedNotes(ptr: Long): DoubleArray

    /** Decodes packed `[note, vel, startSec, durSec]` double arrays from [nativePyinTakeRecordedNotes]. */
    fun unpackRecordedNotes(flat: DoubleArray): List<TranscribedNote> {
        val count = flat.size / 4
        if (count <= 0) return emptyList()
        val out = ArrayList<TranscribedNote>(count)
        for (i in 0 until count) {
            val midi = flat[i * 4 + 0].roundToInt().coerceIn(0, 127)
            val vel = flat[i * 4 + 1].roundToInt().coerceIn(1, 127)
            val start = max(0.0, flat[i * 4 + 2])
            val dur = max(0.02, flat[i * 4 + 3])
            out.add(TranscribedNote(midi = midi, velocity = vel, startSec = start, durationSec = dur))
        }
        return out
    }
}

enum class AudioToMidiMode(val label: String, val shortLabel: String) {
    PYIN_LIVE("pYIN Live Mono", "pYIN LIVE"),
    PYIN_RECORD("pYIN Record", "pYIN REC"),
    BASIC_PITCH_POLY("Basic Pitch Poly", "BASIC PITCH"),
}

enum class AudioToMidiGrid(val label: String, val stepTicks: Long) {
    FREE("Free", 0L),
    SIXTEENTH("1/16", 120L),
    EIGHTH("1/8", 240L),
    QUARTER("1/4", 480L),
}

data class TranscribedNote(
    val midi: Int,
    val velocity: Int,
    val startSec: Double,
    val durationSec: Double,
    val pitchBendCents: Float = 0f,
)

data class DecodedAudioPcm(
    val mono: FloatArray,
    val sampleRate: Int,
    val durationSec: Double,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedAudioPcm) return false
        return sampleRate == other.sampleRate && durationSec == other.durationSec && mono.contentEquals(other.mono)
    }

    override fun hashCode(): Int {
        var r = mono.contentHashCode()
        r = 31 * r + sampleRate
        r = 31 * r + durationSec.hashCode()
        return r
    }
}

data class BasicPitchResult(
    val notes: List<TranscribedNote>,
    val acceleratorTag: String,
    val inferenceMs: Long,
    val frameCount: Int,
    val audioDurationSec: Double,
)

/**
 * Polyphonic Audio-to-MIDI engine powered by Spotify's Apache-2.0 Basic Pitch (`nmp.tflite`)
 * running on Google AI Edge LiteRT (`NPU -> GPU -> CPU`).
 */
class BasicPitchRunner : AutoCloseable {

    private val lock = Any()
    private var environment: Environment? = null
    private var compiledModel: CompiledModel? = null
    private var useSignatureMap: Boolean = false
    private var inBuffer: TensorBuffer? = null
    private var outOnsetBuffer: TensorBuffer? = null
    private var outNoteBuffer: TensorBuffer? = null
    private var outContourBuffer: TensorBuffer? = null
    private var positionalOutBuffers: List<TensorBuffer> = emptyList()
    private var positionalOnsetIdx: Int = 0
    private var positionalNoteIdx: Int = 1
    private var positionalContourIdx: Int = 2

    @Volatile
    var activeAcceleratorTag: String = TAG_UNINITIALIZED
        private set

    @Volatile
    var lastError: String? = null
        private set

    val isReady: Boolean
        get() = compiledModel != null

    /**
     * Initializes LiteRT [CompiledModel] from [MODEL_ASSET_NAME] in [context] assets.
     * Tries Qualcomm Hexagon NPU (`Accelerator.NPU` with `disableAutoFallbackToCpu()`), then GPU, then CPU.
     * Safe to call with `null` in pure-JVM unit tests.
     */
    @SuppressLint("RestrictedApi")
    fun initialize(context: Context?, assetName: String = MODEL_ASSET_NAME): String {
        synchronized(lock) {
            releaseNativeLocked()
            lastError = null
            if (context == null) {
                activeAcceleratorTag = TAG_UNINITIALIZED
                return activeAcceleratorTag
            }

            val modelBytes = runCatching {
                context.assets.open(assetName).use { it.readBytes() }
            }.getOrNull()

            if (modelBytes == null || !validateModelHeader(modelBytes)) {
                activeAcceleratorTag = TAG_UNINITIALIZED
                lastError = "Missing or invalid Basic Pitch TFLite asset ($assetName)"
                return activeAcceleratorTag
            }

            val env = LiteRtRuntimeManager.createEnvironment(context) ?: run {
                activeAcceleratorTag = TAG_UNINITIALIZED
                lastError = "LiteRT Environment init failed"
                return activeAcceleratorTag
            }

            val candidates = listOf(
                Accelerator.NPU to TAG_HEXAGON_NPU,
                Accelerator.GPU to TAG_LITERT_GPU,
                Accelerator.CPU to TAG_LITERT_CPU,
            )

            for ((accel, tag) in candidates) {
                val model = try {
                    val opts = CompiledModel.Options(accel).apply {
                        if (accel == Accelerator.NPU) {
                            disableAutoFallbackToCpu()
                            qualcommOptions = CompiledModel.QualcommOptions(
                                htpPerformanceMode = CompiledModel.QualcommOptions.HtpPerformanceMode.HIGH_PERFORMANCE,
                            )
                        } else if (accel == Accelerator.GPU) {
                            disableAutoFallbackToCpu()
                        }
                    }
                    CompiledModel.create(context.assets, assetName, opts, env)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    runCatching { android.util.Log.w("BasicPitchRunner", "LiteRT init skipped ($tag): ${e.message}") }
                    null
                }

                if (model != null) {
                    if (bindModelBuffersLocked(model)) {
                        environment = env
                        compiledModel = model
                        activeAcceleratorTag = tag
                        return tag
                    } else {
                        runCatching { model.close() }
                    }
                }
            }

            runCatching { env.close() }
            activeAcceleratorTag = TAG_UNINITIALIZED
            lastError = "Unable to initialize LiteRT model on NPU, GPU, or CPU."
            return activeAcceleratorTag
        }
    }

    private fun bindModelBuffersLocked(model: CompiledModel): Boolean {
        // Prefer named SignatureDef binding ("serving_default": input_2 -> onset, note, contour)
        val sigBound = runCatching {
            val inp = model.createInputBuffer("serving_default", "input_2")
            val onset = model.createOutputBuffer("serving_default", "onset")
            val note = model.createOutputBuffer("serving_default", "note")
            val contour = model.createOutputBuffer("serving_default", "contour")
            inBuffer = inp
            outOnsetBuffer = onset
            outNoteBuffer = note
            outContourBuffer = contour
            positionalOutBuffers = listOf(onset, note, contour)
            useSignatureMap = true
            true
        }.getOrElse { false }

        if (sigBound) return true

        // Fallback to positional subgraph buffers (verified on nmp.tflite: [0]=onset, [1]=note, [2]=contour)
        return runCatching {
            val ins = model.createInputBuffers()
            val outs = model.createOutputBuffers()
            if (ins.isEmpty() || outs.size < 3) {
                ins.forEach { runCatching { it.close() } }
                outs.forEach { runCatching { it.close() } }
                return false
            }
            // Identify contour ([1, 172, 264] = 45408 floats) vs onset/note ([1, 172, 88] = 15136 floats)
            var contourIdx = -1
            val noteOrOnsetIndices = ArrayList<Int>(2)
            for (i in outs.indices) {
                val sz = outs[i].readFloat().size
                if (sz == ANNOT_N_FRAMES * NUM_CONTOUR_BINS) {
                    contourIdx = i
                } else if (sz == ANNOT_N_FRAMES * NUM_PITCH_BINS) {
                    noteOrOnsetIndices.add(i)
                }
            }
            if (contourIdx < 0 || noteOrOnsetIndices.size < 2) {
                ins.forEach { runCatching { it.close() } }
                outs.forEach { runCatching { it.close() } }
                return false
            }
            inBuffer = ins[0]
            positionalOutBuffers = outs
            positionalOnsetIdx = noteOrOnsetIndices[0]
            positionalNoteIdx = noteOrOnsetIndices[1]
            positionalContourIdx = contourIdx
            outOnsetBuffer = outs[positionalOnsetIdx]
            outNoteBuffer = outs[positionalNoteIdx]
            outContourBuffer = outs[positionalContourIdx]
            useSignatureMap = false
            true
        }.getOrElse { false }
    }

    /**
     * Runs polyphonic Basic Pitch inference over arbitrary-length mono audio at [sampleRate]
     * on [Dispatchers.Default], resampling to `22050 Hz` and chunking into `43844`-sample overlapping windows.
     */
    suspend fun transcribeAudio(
        monoSamples: FloatArray,
        sampleRate: Int,
        onsetThresh: Float = DEFAULT_ONSET_THRESH,
        frameThresh: Float = DEFAULT_FRAME_THRESH,
        minNoteMs: Float = DEFAULT_MIN_NOTE_MS,
        includeContours: Boolean = true,
        onProgress: ((Float) -> Unit)? = null,
    ): Result<BasicPitchResult> = withContext(Dispatchers.Default) {
        if (monoSamples.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Audio buffer is empty."))
        }
        val audio22k = resampleTo22050Mono(monoSamples, sampleRate)
        val audioDurationSec = audio22k.size.toDouble() / BASIC_PITCH_SAMPLE_RATE.toDouble()
        val windows = windowAudioTo22050Chunks(audio22k)
        if (windows.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No inference windows produced."))
        }

        val t0Ns = System.nanoTime()
        val windowOnsets = ArrayList<FloatArray>(windows.size)
        val windowNotes = ArrayList<FloatArray>(windows.size)
        val windowContours = if (includeContours) ArrayList<FloatArray>(windows.size) else null

        for (i in windows.indices) {
            val outTriple = runSingleWindow(windows[i])
                ?: return@withContext Result.failure(
                    IllegalStateException(lastError ?: "Basic Pitch LiteRT model is not initialized.")
                )
            windowOnsets.add(outTriple.first)
            windowNotes.add(outTriple.second)
            windowContours?.add(outTriple.third)
            onProgress?.invoke((i + 1).toFloat() / windows.size.toFloat())
        }

        val totalFrames = kotlin.math.ceil(audio22k.size.toDouble() / FFT_HOP.toDouble()).toInt().coerceAtLeast(1)
        val mergedOnsets = unwrapWindows(windowOnsets, NUM_PITCH_BINS, totalFrames)
        val mergedNotes = unwrapWindows(windowNotes, NUM_PITCH_BINS, totalFrames)
        val mergedContours = windowContours?.let { unwrapWindows(it, NUM_CONTOUR_BINS, totalFrames) }

        val minNoteFrames = max(2, ((minNoteMs / 1000.0) * ANNOTATIONS_FPS).roundToInt())
        val notes = posteriorPeakDecoder(
            noteMatrix = mergedNotes,
            onsetMatrix = mergedOnsets,
            contourMatrix = mergedContours,
            numFrames = totalFrames,
            onsetThresh = onsetThresh,
            frameThresh = frameThresh,
            minNoteLenFrames = minNoteFrames,
        )
        val elapsedMs = ((System.nanoTime() - t0Ns) / 1_000_000L).coerceAtLeast(1L)

        Result.success(
            BasicPitchResult(
                notes = notes,
                acceleratorTag = activeAcceleratorTag,
                inferenceMs = elapsedMs,
                frameCount = totalFrames,
                audioDurationSec = audioDurationSec,
            )
        )
    }

    private fun runSingleWindow(window43844: FloatArray): Triple<FloatArray, FloatArray, FloatArray>? {
        synchronized(lock) {
            val model = compiledModel ?: return null
            val inp = inBuffer ?: return null
            val onsetBuf = outOnsetBuffer ?: return null
            val noteBuf = outNoteBuffer ?: return null
            val contourBuf = outContourBuffer ?: return null
            return try {
                inp.writeFloat(window43844)
                if (useSignatureMap) {
                    model.run(
                        mapOf("input_2" to inp),
                        mapOf("onset" to onsetBuf, "note" to noteBuf, "contour" to contourBuf),
                        "serving_default",
                    )
                } else {
                    model.run(listOf(inp), positionalOutBuffers)
                }
                Triple(onsetBuf.readFloat(), noteBuf.readFloat(), contourBuf.readFloat())
            } catch (t: Throwable) {
                lastError = "Basic Pitch inference error: ${t.message ?: t.javaClass.simpleName}"
                null
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            releaseNativeLocked()
            activeAcceleratorTag = TAG_UNINITIALIZED
        }
    }

    private fun releaseNativeLocked() {
        runCatching { inBuffer?.close() }
        inBuffer = null
        val closed = HashSet<TensorBuffer>()
        for (b in listOfNotNull(outOnsetBuffer, outNoteBuffer, outContourBuffer) + positionalOutBuffers) {
            if (closed.add(b)) runCatching { b.close() }
        }
        outOnsetBuffer = null
        outNoteBuffer = null
        outContourBuffer = null
        positionalOutBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
        runCatching { environment?.close() }
        environment = null
    }

    companion object {
        const val MODEL_ASSET_NAME = "models/basic_pitch.tflite"
        const val MAX_BUNDLED_MODEL_BYTES = 10 * 1024 * 1024

        const val TAG_HEXAGON_NPU = "HEXAGON NPU (QNN)"
        const val TAG_LITERT_GPU = "LITERT GPU"
        const val TAG_LITERT_CPU = "LITERT CPU"
        const val TAG_UNINITIALIZED = "UNINITIALIZED"

        const val BASIC_PITCH_SAMPLE_RATE = 22050
        const val N_SAMPLES = 43844
        const val FFT_HOP = 256
        const val ANNOT_N_FRAMES = 172
        const val N_OVERLAPPING_FRAMES = 30
        const val HALF_OVERLAP_FRAMES = N_OVERLAPPING_FRAMES / 2
        const val OVERLAP_SAMPLES = N_OVERLAPPING_FRAMES * FFT_HOP // 7680
        const val HOP_SAMPLES = N_SAMPLES - OVERLAP_SAMPLES // 36164
        const val MIDI_OFFSET = 21
        const val NUM_PITCH_BINS = 88
        const val NUM_CONTOUR_BINS = 264
        const val CONTOUR_BINS_PER_SEMITONE = 3
        const val ANNOTATIONS_FPS = BASIC_PITCH_SAMPLE_RATE.toDouble() / FFT_HOP.toDouble()

        const val DEFAULT_ONSET_THRESH = 0.50f
        const val DEFAULT_FRAME_THRESH = 0.30f
        const val DEFAULT_MIN_NOTE_MS = 110f

        val shared: BasicPitchRunner by lazy { BasicPitchRunner() }

        /** Validates `TFL3` FlatBuffer header & root vtable bounds. Pure-JVM safe. */
        fun validateModelHeader(bytes: ByteArray): Boolean {
            if (bytes.size < 32) return false
            if (bytes[4].toInt().toChar() != 'T' ||
                bytes[5].toInt().toChar() != 'F' ||
                bytes[6].toInt().toChar() != 'L' ||
                bytes[7].toInt().toChar() != '3'
            ) {
                return false
            }
            val rootOffset = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            if (rootOffset < 8L || rootOffset >= (bytes.size - 4).toLong()) return false
            val soffset = ByteBuffer.wrap(bytes, rootOffset.toInt(), 4).order(ByteOrder.LITTLE_ENDIAN).int
            val vtablePos = rootOffset.toInt() - soffset
            return vtablePos in 8 until bytes.size
        }

        /** Resamples arbitrary-rate mono float audio to 22,050 Hz with pre-LPF anti-aliasing when downsampling. */
        fun resampleTo22050Mono(samples: FloatArray, srcRate: Int): FloatArray {
            if (samples.isEmpty()) return FloatArray(0)
            val sr = srcRate.coerceIn(8000, 192000)
            if (sr == BASIC_PITCH_SAMPLE_RATE) return samples.copyOf()

            val src = if (sr > BASIC_PITCH_SAMPLE_RATE * 1.6) {
                // Gentle zero-phase 3-tap lowpass [0.25, 0.5, 0.25] before downsampling from 44.1/48 kHz
                FloatArray(samples.size) { i ->
                    val prev = samples[(i - 1).coerceAtLeast(0)]
                    val cur = samples[i]
                    val next = samples[(i + 1).coerceAtMost(samples.lastIndex)]
                    0.25f * prev + 0.5f * cur + 0.25f * next
                }
            } else {
                samples
            }

            val ratio = sr.toDouble() / BASIC_PITCH_SAMPLE_RATE.toDouble()
            val outLen = max(1, floor(src.size.toDouble() / ratio).toInt())
            val out = FloatArray(outLen)
            for (i in 0 until outLen) {
                val pos = i.toDouble() * ratio
                val idx = pos.toInt().coerceIn(0, src.lastIndex)
                val frac = (pos - idx).toFloat()
                val next = src[(idx + 1).coerceAtMost(src.lastIndex)]
                out[i] = src[idx] + frac * (next - src[idx])
            }
            return out
        }

        /**
         * Splits 22,050 Hz mono audio into overlapping [N_SAMPLES] (`43844`) windows with `3840`-sample
         * leading zero-padding so interior frame `HALF_OVERLAP_FRAMES` (`15`) aligns cleanly to sample `0`.
         */
        fun windowAudioTo22050Chunks(audio22k: FloatArray): List<FloatArray> {
            if (audio22k.isEmpty()) return emptyList()
            val prePad = OVERLAP_SAMPLES / 2 // 3840
            val padded = FloatArray(prePad + audio22k.size)
            System.arraycopy(audio22k, 0, padded, prePad, audio22k.size)

            val chunks = ArrayList<FloatArray>()
            var start = 0
            while (start < padded.size) {
                val win = FloatArray(N_SAMPLES)
                val copyLen = min(N_SAMPLES, padded.size - start)
                System.arraycopy(padded, start, win, 0, copyLen)
                chunks.add(win)
                if (start + copyLen >= padded.size && start + HOP_SAMPLES >= padded.size) break
                start += HOP_SAMPLES
            }
            return chunks
        }

        /**
         * Stitches overlapping `[ANNOT_N_FRAMES x binsPerFrame]` window posteriors back into a continuous
         * `[totalFrames x binsPerFrame]` timeline using exact sample-aligned frame mapping.
         */
        fun unwrapWindows(
            windows: List<FloatArray>,
            binsPerFrame: Int,
            totalFrames: Int,
        ): FloatArray {
            if (windows.isEmpty() || totalFrames <= 0) return FloatArray(0)
            val out = FloatArray(totalFrames * binsPerFrame)
            val weights = FloatArray(totalFrames)
            val prePad = OVERLAP_SAMPLES / 2 // 3840

            for (wIdx in windows.indices) {
                val win = windows[wIdx]
                val winStartSample = wIdx * HOP_SAMPLES
                val tStart = HALF_OVERLAP_FRAMES
                val tEnd = ANNOT_N_FRAMES - HALF_OVERLAP_FRAMES
                for (t in tStart until tEnd) {
                    val samplePos = winStartSample + t * FFT_HOP - prePad
                    if (samplePos < 0) continue
                    val gFrame = (samplePos.toDouble() / FFT_HOP.toDouble()).roundToInt()
                    if (gFrame !in 0 until totalFrames) continue
                    val srcOff = t * binsPerFrame
                    if (srcOff + binsPerFrame > win.size) continue
                    val dstOff = gFrame * binsPerFrame
                    for (b in 0 until binsPerFrame) {
                        out[dstOff + b] += win[srcOff + b]
                    }
                    weights[gFrame] += 1f
                }
            }

            for (f in 0 until totalFrames) {
                val w = weights[f]
                if (w > 1f) {
                    val inv = 1f / w
                    val off = f * binsPerFrame
                    for (b in 0 until binsPerFrame) {
                        out[off + b] *= inv
                    }
                }
            }
            return out
        }

        /**
         * Converts Basic Pitch `note` `[frames x 88]`, `onset` `[frames x 88]`, and optional `contour`
         * `[frames x 264]` posterior matrices into clean polyphonic [TranscribedNote] events.
         */
        fun posteriorPeakDecoder(
            noteMatrix: FloatArray,
            onsetMatrix: FloatArray,
            contourMatrix: FloatArray? = null,
            numFrames: Int,
            onsetThresh: Float = DEFAULT_ONSET_THRESH,
            frameThresh: Float = DEFAULT_FRAME_THRESH,
            minNoteLenFrames: Int = 9,
            energyTol: Int = 3,
        ): List<TranscribedNote> {
            if (numFrames <= 0 || noteMatrix.size < numFrames * NUM_PITCH_BINS || onsetMatrix.size < numFrames * NUM_PITCH_BINS) {
                return emptyList()
            }

            val remaining = noteMatrix.copyOf(numFrames * NUM_PITCH_BINS)
            val notes = ArrayList<TranscribedNote>()
            val frameSec = FFT_HOP.toDouble() / BASIC_PITCH_SAMPLE_RATE.toDouble()

            fun noteAt(t: Int, k: Int): Float = remaining[t * NUM_PITCH_BINS + k]
            fun onsetAt(t: Int, k: Int): Float = onsetMatrix[t * NUM_PITCH_BINS + k]

            // Pass 1: Onset-seeded peaks (latest-to-earliest or earliest-to-latest with onset collision guard)
            val onsetPeaks = ArrayList<Triple<Int, Int, Float>>() // (t, k, peakVal)
            for (t in 0 until numFrames) {
                for (k in 0 until NUM_PITCH_BINS) {
                    val v = onsetAt(t, k)
                    if (v < onsetThresh) continue
                    val prev = if (t > 0) onsetAt(t - 1, k) else 0f
                    val next = if (t + 1 < numFrames) onsetAt(t + 1, k) else 0f
                    if (v >= prev && v > next || (v >= prev && v == next && t == 0)) {
                        onsetPeaks.add(Triple(t, k, v))
                    }
                }
            }

            // Sort peaks from highest onset activation downward (matching Basic Pitch's greedy peak decoding)
            onsetPeaks.sortByDescending { it.third }

            for ((startT, k, onsetPeak) in onsetPeaks) {
                // Must have frame support near onset
                val startFrameVal = max(
                    noteAt(startT, k),
                    if (startT + 1 < numFrames) noteAt(startT + 1, k) else 0f
                )
                if (startFrameVal < frameThresh * 0.7f) continue

                var t = startT
                var belowCount = 0
                var lastActiveT = startT
                var peakNoteAct = startFrameVal
                while (t < numFrames) {
                    if (t > startT && onsetAt(t, k) >= onsetThresh &&
                        (t == numFrames - 1 || onsetAt(t, k) >= onsetAt(t + 1, k)) &&
                        onsetAt(t, k) >= onsetAt(t - 1, k)
                    ) {
                        // A distinct re-onset on the same pitch ends the previous note cleanly
                        break
                    }
                    val act = noteAt(t, k)
                    if (act >= frameThresh) {
                        belowCount = 0
                        lastActiveT = t
                        if (act > peakNoteAct) peakNoteAct = act
                    } else {
                        belowCount++
                        if (belowCount > energyTol) break
                    }
                    t++
                }

                val endT = (lastActiveT + 1).coerceAtMost(numFrames)
                val lenFrames = endT - startT
                if (lenFrames >= minNoteLenFrames) {
                    for (clr in startT until endT) {
                        remaining[clr * NUM_PITCH_BINS + k] = 0f
                    }
                    val bendCents = computeMeanContourCents(contourMatrix, numFrames, startT, endT, k)
                    val vel = ((0.35f * onsetPeak + 0.65f * peakNoteAct).coerceIn(0.15f, 1f) * 100f + 27f)
                        .roundToInt().coerceIn(24, 127)
                    notes.add(
                        TranscribedNote(
                            midi = MIDI_OFFSET + k,
                            velocity = vel,
                            startSec = startT * frameSec,
                            durationSec = lenFrames * frameSec,
                            pitchBendCents = bendCents,
                        )
                    )
                }
            }

            // Pass 2: Melodia-trick pass for sustained legato notes without sharp onset spikes
            while (true) {
                var bestT = -1
                var bestK = -1
                var bestVal = frameThresh
                for (t in 0 until numFrames) {
                    val rowOff = t * NUM_PITCH_BINS
                    for (k in 0 until NUM_PITCH_BINS) {
                        val v = remaining[rowOff + k]
                        if (v > bestVal) {
                            bestVal = v
                            bestT = t
                            bestK = k
                        }
                    }
                }
                if (bestT < 0 || bestK < 0) break

                var startT = bestT
                var below = 0
                while (startT > 0) {
                    val prev = noteAt(startT - 1, bestK)
                    if (prev >= frameThresh) {
                        startT--
                        below = 0
                    } else {
                        below++
                        if (below > energyTol) break
                        startT--
                    }
                }
                while (startT < bestT && noteAt(startT, bestK) < frameThresh) startT++

                var endT = bestT + 1
                below = 0
                var lastActive = bestT
                while (endT < numFrames) {
                    val cur = noteAt(endT, bestK)
                    if (cur >= frameThresh) {
                        lastActive = endT
                        below = 0
                    } else {
                        below++
                        if (below > energyTol) break
                    }
                    endT++
                }
                val finalEnd = (lastActive + 1).coerceAtMost(numFrames)
                val lenFrames = finalEnd - startT
                for (clr in startT until finalEnd) {
                    remaining[clr * NUM_PITCH_BINS + bestK] = 0f
                }
                if (lenFrames >= minNoteLenFrames) {
                    val bendCents = computeMeanContourCents(contourMatrix, numFrames, startT, finalEnd, bestK)
                    val vel = (bestVal.coerceIn(0.15f, 1f) * 95f + 27f).roundToInt().coerceIn(24, 127)
                    notes.add(
                        TranscribedNote(
                            midi = MIDI_OFFSET + bestK,
                            velocity = vel,
                            startSec = startT * frameSec,
                            durationSec = lenFrames * frameSec,
                            pitchBendCents = bendCents,
                        )
                    )
                }
            }

            notes.sortWith(compareBy<TranscribedNote> { it.startSec }.thenBy { it.midi })
            return notes
        }

        private fun computeMeanContourCents(
            contourMatrix: FloatArray?,
            numFrames: Int,
            startT: Int,
            endT: Int,
            noteBin: Int,
        ): Float {
            if (contourMatrix == null || contourMatrix.size < numFrames * NUM_CONTOUR_BINS) return 0f
            val centerBin = noteBin * CONTOUR_BINS_PER_SEMITONE + 1
            val loBin = (centerBin - 2).coerceAtLeast(0)
            val hiBin = (centerBin + 2).coerceAtMost(NUM_CONTOUR_BINS - 1)
            var sumW = 0f
            var sumOffset = 0f
            for (t in startT until endT) {
                val off = t * NUM_CONTOUR_BINS
                for (b in loBin..hiBin) {
                    val w = contourMatrix[off + b]
                    if (w > 0.05f) {
                        sumW += w
                        sumOffset += w * (b - centerBin)
                    }
                }
            }
            if (sumW <= 1e-5f) return 0f
            return (sumOffset / sumW) * (100f / CONTOUR_BINS_PER_SEMITONE.toFloat())
        }

        /** Computes a 12-bit chromatic pitch-class mask for [scale] rooted at [rootSemitone] (`0=C..11=B`). */
        fun computeScaleMask(scale: PadScale?, rootSemitone: Int): Int {
            if (scale == null) return 0x0FFF
            val r = ((rootSemitone % 12) + 12) % 12
            var mask = 0
            for (interval in scale.intervals) {
                val pc = (r + interval) % 12
                mask = mask or (1 shl pc)
            }
            return mask
        }

        /** Snaps [midi] to the nearest note belonging to [scale] rooted at [rootSemitone] (null = Chromatic). */
        fun snapMidiToScale(midi: Int, scale: PadScale?, rootSemitone: Int): Int {
            val clamped = midi.coerceIn(0, 127)
            if (scale == null) return clamped
            val mask = computeScaleMask(scale, rootSemitone)
            val pc = clamped % 12
            if ((mask and (1 shl pc)) != 0) return clamped
            for (d in 1..6) {
                if (clamped + d <= 127 && (mask and (1 shl ((clamped + d) % 12))) != 0) return clamped + d
                if (clamped - d >= 0 && (mask and (1 shl ((clamped - d) % 12))) != 0) return clamped - d
            }
            return clamped
        }

        /**
         * Quantizes [notes] against [scale], [rootSemitone], and [grid], returning an [SmfFile] ready for
         * [com.quixotic7.remotefm1.midi.MidiFileBridge.loadSmf] or `.mid` export.
         */
        fun buildQuantizedSmf(
            notes: List<TranscribedNote>,
            targetTrack: Int = 0,
            bpm: Double = 120.0,
            scale: PadScale? = null,
            rootSemitone: Int = 0,
            grid: AudioToMidiGrid = AudioToMidiGrid.SIXTEENTH,
            trackName: String = "Audio-to-MIDI",
        ): SmfFile {
            val safeCh = targetTrack.coerceIn(0, 7)
            val safeBpm = bpm.coerceIn(40.0, 240.0)
            val ppqn = SmfFile.DEFAULT_PPQN
            val ticksPerSec = ppqn.toDouble() * (safeBpm / 60.0)

            val smfNotes = ArrayList<SmfNote>(notes.size)
            val seen = HashSet<Pair<Long, Int>>()

            for (n in notes) {
                val quantizedPitch = snapMidiToScale(n.midi, scale, rootSemitone)
                val rawStart = max(0L, (n.startSec * ticksPerSec).roundToLong())
                val rawDur = max(60L, (n.durationSec * ticksPerSec).roundToLong())

                val step = grid.stepTicks
                val startTick = if (step > 0L) {
                    ((rawStart + step / 2L) / step) * step
                } else {
                    rawStart
                }
                val durTicks = if (step > 0L) {
                    max(step, ((rawDur + step / 2L) / step) * step)
                } else {
                    rawDur
                }

                if (seen.add(startTick to quantizedPitch)) {
                    smfNotes.add(
                        SmfNote(
                            channel = safeCh,
                            note = quantizedPitch,
                            velocity = n.velocity.coerceIn(1, 127),
                            startTick = startTick,
                            durationTicks = durTicks,
                        )
                    )
                }
            }

            smfNotes.sortWith(compareBy<SmfNote> { it.startTick }.thenBy { it.note })

            val microsPerQuarter = (60_000_000.0 / safeBpm).roundToInt().coerceAtLeast(100_000)
            val tempo = SmfTempoEvent(tick = 0L, microsPerQuarter = microsPerQuarter, bpm = safeBpm)
            val trk = SmfTrack(
                index = 0,
                name = trackName,
                channelsUsed = if (smfNotes.isEmpty()) emptySet() else setOf(safeCh),
                notes = smfNotes,
                tempoMap = listOf(tempo),
            )
            return SmfFile(
                format = 1,
                ppqn = ppqn,
                tracks = listOf(trk),
                tempoMap = listOf(tempo),
            )
        }

        /**
         * Decodes a SAF audio URI (`WAV` / `MP3` / `FLAC` / `OGG`) on Android using `MediaExtractor` +
         * `MediaCodec` into downmixed mono float PCM in `[-1f, +1f]`.
         */
        suspend fun decodeAudioUriToMonoFloat(
            ctx: Context,
            uri: Uri,
            maxSeconds: Int = 90,
        ): Result<DecodedAudioPcm> = withContext(Dispatchers.IO) {
            runCatchingCancellable {
                val extractor = MediaExtractor()
                var codec: MediaCodec? = null
                try {
                    extractor.setDataSource(ctx, uri, null)
                    var audioTrack = -1
                    var format: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val tf = extractor.getTrackFormat(i)
                        val mime = tf.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("audio/")) {
                            audioTrack = i
                            format = tf
                            break
                        }
                    }
                    if (audioTrack < 0 || format == null) {
                        error("No audio track found in selected file.")
                    }
                    extractor.selectTrack(audioTrack)
                    val mime = format.getString(MediaFormat.KEY_MIME)!!
                    codec = MediaCodec.createDecoderByType(mime)
                    codec.configure(format, null, null, 0)
                    codec.start()

                    var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    var pcmEncoding = if (Build.VERSION.SDK_INT >= 24 && format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    } else {
                        AudioFormat.ENCODING_PCM_16BIT
                    }

                    val maxFrames = sampleRate * maxSeconds
                    val pcmBytesOut = ByteArrayOutputStream(65536)
                    val info = MediaCodec.BufferInfo()
                    var inputDone = false
                    var outputDone = false
                    var totalFrames = 0

                    while (!outputDone && totalFrames < maxFrames) {
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)!!
                                val readSize = extractor.readSampleData(inBuf, 0)
                                if (readSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val outFmt = codec.outputFormat
                                if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                }
                                if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                                }
                                if (Build.VERSION.SDK_INT >= 24 && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                    pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                }
                            }
                            outIdx >= 0 -> {
                                val outBuf = codec.getOutputBuffer(outIdx)
                                if (outBuf != null && info.size > 0) {
                                    outBuf.position(info.offset)
                                    outBuf.limit(info.offset + info.size)
                                    val chunk = ByteArray(info.size)
                                    outBuf.get(chunk)
                                    pcmBytesOut.write(chunk)
                                    val bytesPerSample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                                    totalFrames += info.size / (bytesPerSample * channels)
                                }
                                codec.releaseOutputBuffer(outIdx, false)
                                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    outputDone = true
                                }
                            }
                        }
                    }

                    val rawBytes = pcmBytesOut.toByteArray()
                    if (rawBytes.isEmpty()) error("Decoded audio stream is empty.")
                    val mono = pcmBytesToMonoFloat(rawBytes, channels, pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT)
                    DecodedAudioPcm(
                        mono = mono,
                        sampleRate = sampleRate,
                        durationSec = mono.size.toDouble() / sampleRate.toDouble(),
                    )
                } finally {
                    runCatching { codec?.stop() }
                    runCatching { codec?.release() }
                    runCatching { extractor.release() }
                }
            }
        }

        /** Converts raw little-endian interleaved PCM16 or PCMF32 bytes to mono floats in `[-1f, 1f]`. */
        fun pcmBytesToMonoFloat(rawBytes: ByteArray, channels: Int, isFloat32: Boolean): FloatArray {
            val ch = channels.coerceAtLeast(1)
            val bytesPerFrame = (if (isFloat32) 4 else 2) * ch
            val frameCount = rawBytes.size / bytesPerFrame
            if (frameCount <= 0) return FloatArray(0)
            val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
            val out = FloatArray(frameCount)
            val invCh = 1f / ch.toFloat()
            if (isFloat32) {
                for (i in 0 until frameCount) {
                    var sum = 0f
                    for (c in 0 until ch) sum += bb.float
                    out[i] = (sum * invCh).coerceIn(-1f, 1f)
                }
            } else {
                val inv16 = 1f / 32768f
                for (i in 0 until frameCount) {
                    var sum = 0f
                    for (c in 0 until ch) sum += bb.short.toFloat() * inv16
                    out[i] = (sum * invCh).coerceIn(-1f, 1f)
                }
            }
            return out
        }
    }
}
