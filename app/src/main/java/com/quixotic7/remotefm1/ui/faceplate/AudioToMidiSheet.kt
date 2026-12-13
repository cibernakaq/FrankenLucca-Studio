// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Audio-to-MIDI Studio Sheet & Sound Lab Tab (`AUDIO→MIDI`):
//   - pYIN Live Mono (~10 ms latency Live MIDI Thru via shared lock-free Oboe tap -> rfme_midi_in)
//   - pYIN Record (timestamped monophonic note capture -> STEP sequencer / .mid)
//   - Basic Pitch Poly (embedded Spotify LiteRT .tflite on NPU -> GPU -> CPU for mic or WAV/MP3/FLAC/OGG files)
package com.quixotic7.remotefm1.ui.faceplate

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.AppModel
import com.quixotic7.remotefm1.ai.AudioToMidiGrid
import com.quixotic7.remotefm1.ai.AudioToMidiMode
import com.quixotic7.remotefm1.ai.AudioToMidiNative
import com.quixotic7.remotefm1.ai.BasicPitchRunner
import com.quixotic7.remotefm1.ai.TranscribedNote
import com.quixotic7.remotefm1.data.Incoming
import com.quixotic7.remotefm1.midi.MidiFileBridge
import com.quixotic7.remotefm1.ui.AppUi
import com.quixotic7.remotefm1.ui.sheet.SheetPage
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private fun formatNoteLabel(midi: Int): String {
    if (midi !in 0..127) return "—"
    val oct = (midi / 12) - 1
    return "${Pads4x4Spec.ROOT_NAMES[midi % 12]}$oct"
}

/** Full-page pull-down sheet route opened from `Controls › Audio to MIDI`. */
@Composable
fun AudioToMidiSheetPage(a: AppUi) {
    SheetPage("Audio to MIDI", "Controls", back = { a.page = null }) {
        Spacer(Modifier.height(6.dp))
        AudioToMidiPanel(
            ui = a.ui,
            feed = a.feed,
            accent = a.themes.current.led.color,
            appUi = a,
        )
    }
}

/**
 * Shared Audio-to-MIDI panel embedded inside both `SoundLabPanel` (`AUDIO→MIDI` tab)
 * and [AudioToMidiSheetPage] (`Controls › Audio to MIDI`).
 */
@Composable
fun AudioToMidiPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color = Palette.sheetAccent,
    appUi: AppUi? = null,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val cyan = Color(0xFF3EE8C8)

    val bridge = remember(appUi) { appUi?.midiFileBridge ?: MidiFileBridge() }
    val basicPitch = remember { BasicPitchRunner.shared }

    var mode by remember { mutableStateOf(AudioToMidiMode.PYIN_LIVE) }
    var targetTrack by remember { mutableIntStateOf(ui.activePart.coerceIn(0, 7)) }
    var bpm by remember { mutableIntStateOf(ui.dawBpm.coerceIn(40, 240)) }
    var selectedScale by remember { mutableStateOf<PadScale?>(null) } // null = Chromatic
    var rootSemitone by remember { mutableIntStateOf(0) }
    var grid by remember { mutableStateOf(AudioToMidiGrid.SIXTEENTH) }
    var pitchBendEnabled by remember { mutableStateOf(true) }

    var isCapturingMic by remember { mutableStateOf(false) }
    var startedMicHere by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Ready · Shared Oboe tap & Basic Pitch LiteRT") }
    var errorText by remember { mutableStateOf("") }
    var loadedFileName by remember { mutableStateOf("") }
    var accelBadge by remember { mutableStateOf(basicPitch.activeAcceleratorTag) }

    // Live pitch badge telemetry
    var liveVoiced by remember { mutableStateOf(false) }
    var liveNote by remember { mutableIntStateOf(-1) }
    var liveHz by remember { mutableFloatStateOf(0f) }
    var liveCents by remember { mutableFloatStateOf(0f) }
    var liveConfidence by remember { mutableFloatStateOf(0f) }

    val rawNotes = remember { mutableStateListOf<TranscribedNote>() }
    val micPolyBuffer = remember { ArrayList<Float>(22050 * 8) }
    var micPolyRate by remember { mutableIntStateOf(48000) }

    // Native pYIN handle lifecycle
    val pyinPtr = remember {
        runCatching {
            AudioToMidiNative.ensureLoaded()
            AudioToMidiNative.nativePyinCreate()
        }.getOrDefault(0L)
    }

    // Initialize Basic Pitch LiteRT once in background
    LaunchedEffect(ctx) {
        val tag = withContext(Dispatchers.Default) {
            if (!basicPitch.isReady) {
                basicPitch.initialize(ctx.applicationContext)
            } else {
                basicPitch.activeAcceleratorTag
            }
        }
        accelBadge = tag
    }

    // Push pYIN configuration whenever settings change
    LaunchedEffect(pyinPtr, targetTrack, pitchBendEnabled, selectedScale, rootSemitone) {
        if (pyinPtr != 0L) {
            val scaleMask = BasicPitchRunner.computeScaleMask(selectedScale, rootSemitone)
            AudioToMidiNative.nativePyinConfigure(
                ptr = pyinPtr,
                sampleRate = AudioToMidiNative.nativePyinTapSampleRate().takeIf { it > 0 } ?: 48000,
                hopSize = 256,
                channel = targetTrack.coerceIn(0, 7),
                pitchBendEnabled = pitchBendEnabled && (mode == AudioToMidiMode.PYIN_LIVE),
                scaleMask = scaleMask,
                gateDb = -46f,
                minNoteMs = 40f,
            )
        }
    }

    fun releaseMicIfOwned() {
        if (startedMicHere) {
            if (!ui.vocoderDeck.micActive) {
                AppModel.peek()?.setVocoderMic(false)
            }
            startedMicHere = false
        }
    }

    DisposableEffect(pyinPtr) {
        onDispose {
            if (pyinPtr != 0L) {
                val evBuf = IntArray(32)
                val model = AppModel.peek()
                val n = AudioToMidiNative.nativePyinFlush(pyinPtr, model?.engine, model != null, evBuf)
                if (model == null && n > 0) {
                    for (i in 0 until n) {
                        val p = evBuf[i]
                        feed.midiToFirmware(
                            byteArrayOf((p and 0xFF).toByte(), ((p ushr 8) and 0x7F).toByte(), ((p ushr 16) and 0x7F).toByte())
                        )
                    }
                }
                AudioToMidiNative.nativePyinDestroy(pyinPtr)
            }
            releaseMicIfOwned()
        }
    }

    // Mic capture loop when isCapturingMic == true
    LaunchedEffect(isCapturingMic, mode, pyinPtr) {
        if (!isCapturingMic) return@LaunchedEffect
        errorText = ""
        val model = AppModel.peek()
        if (pyinPtr != 0L) {
            AudioToMidiNative.nativePyinReset(pyinPtr)
            AudioToMidiNative.nativePyinTapClear()
        }
        if (mode == AudioToMidiMode.BASIC_PITCH_POLY) {
            micPolyBuffer.clear()
            micPolyRate = AudioToMidiNative.nativePyinTapSampleRate().takeIf { it > 0 } ?: 48000
            val chunk = FloatArray(2048)
            val maxSamples = micPolyRate * 30 // 30s safety cap
            statusText = "Recording mic for Basic Pitch polyphonic analysis…"
            withContext(Dispatchers.Default) {
                while (isActive && isCapturingMic) {
                    val sr = AudioToMidiNative.nativePyinTapSampleRate()
                    if (sr > 0) micPolyRate = sr
                    val got = AudioToMidiNative.nativePyinReadTap(chunk, chunk.size)
                    if (got > 0) {
                        var sumSq = 0f
                        for (i in 0 until got) {
                            val s = chunk[i]
                            sumSq += s * s
                            if (micPolyBuffer.size < maxSamples) micPolyBuffer.add(s)
                        }
                        val rms = kotlin.math.sqrt(sumSq / got)
                        liveVoiced = rms > 0.008f
                        liveConfidence = (rms * 4f).coerceIn(0f, 1f)
                    }
                    delay(12L)
                }
            }
        } else if (pyinPtr != 0L) {
            val telem = FloatArray(6)
            val evBuf = IntArray(64)
            val liveThru = (mode == AudioToMidiMode.PYIN_LIVE)
            statusText = if (liveThru) "pYIN Live MIDI Thru → T${targetTrack + 1}" else "Recording pYIN notes…"
            withContext(Dispatchers.Default) {
                while (isActive && isCapturingMic) {
                    val engineObj = model?.engine
                    val nEv = AudioToMidiNative.nativePyinProcessTap(
                        ptr = pyinPtr,
                        rfmEngine = engineObj,
                        sendToEngine = liveThru && (engineObj != null),
                        telemetryOut = telem,
                        midiEventsOut = evBuf,
                    )
                    if (liveThru && engineObj == null && nEv > 0) {
                        for (i in 0 until nEv) {
                            val p = evBuf[i]
                            feed.midiToFirmware(
                                byteArrayOf((p and 0xFF).toByte(), ((p ushr 8) and 0x7F).toByte(), ((p ushr 16) and 0x7F).toByte())
                            )
                        }
                    }
                    liveHz = telem[0]
                    liveCents = telem[2]
                    liveVoiced = telem[3] > 0.5f
                    liveConfidence = telem[4]
                    liveNote = telem[5].roundToInt()
                    delay(6L)
                }
            }
        }
    }

    fun startMicCapture() {
        errorText = ""
        val model = AppModel.peek()
        if (model != null && !model.audioIn.live) {
            val ok = model.setVocoderMic(true)
            if (!ok) {
                errorText = "Unable to open microphone input."
                return
            }
            startedMicHere = true
        }
        isCapturingMic = true
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    fun stopMicCapture() {
        if (!isCapturingMic) return
        isCapturingMic = false
        releaseMicIfOwned()
        liveVoiced = false
        liveNote = -1
        liveHz = 0f
        liveCents = 0f

        if (mode == AudioToMidiMode.BASIC_PITCH_POLY) {
            val captured = micPolyBuffer.toFloatArray()
            val sr = micPolyRate
            if (captured.size < sr / 4) {
                statusText = "Recording too short (< 0.25 s)."
                return
            }
            scope.launch {
                isProcessing = true
                progress = 0.05f
                statusText = "Running Basic Pitch LiteRT (${basicPitch.activeAcceleratorTag})…"
                val res = basicPitch.transcribeAudio(
                    monoSamples = captured,
                    sampleRate = sr,
                    onProgress = { progress = it },
                )
                isProcessing = false
                progress = 0f
                res.onSuccess { bp ->
                    accelBadge = bp.acceleratorTag
                    rawNotes.clear()
                    rawNotes.addAll(bp.notes)
                    statusText = "Basic Pitch: ${bp.notes.size} note(s) in ${bp.inferenceMs} ms (${bp.acceleratorTag})"
                }.onFailure { err ->
                    errorText = err.message ?: "Basic Pitch inference failed."
                    statusText = ""
                }
            }
        } else if (pyinPtr != 0L) {
            val evBuf = IntArray(32)
            val model = AppModel.peek()
            val nEv = AudioToMidiNative.nativePyinFlush(pyinPtr, model?.engine, (mode == AudioToMidiMode.PYIN_LIVE) && model != null, evBuf)
            if (mode == AudioToMidiMode.PYIN_LIVE && model == null && nEv > 0) {
                for (i in 0 until nEv) {
                    val p = evBuf[i]
                    feed.midiToFirmware(
                        byteArrayOf((p and 0xFF).toByte(), ((p ushr 8) and 0x7F).toByte(), ((p ushr 16) and 0x7F).toByte())
                    )
                }
            }
            val taken = AudioToMidiNative.unpackRecordedNotes(AudioToMidiNative.nativePyinTakeRecordedNotes(pyinPtr))
            rawNotes.clear()
            rawNotes.addAll(taken)
            statusText = "pYIN captured ${taken.size} note(s)."
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startMicCapture()
        } else {
            errorText = "Microphone permission is required to record audio."
        }
    }

    fun handleAudioFilePicked(uri: Uri) {
        if (isCapturingMic) stopMicCapture()
        scope.launch {
            isProcessing = true
            progress = 0.05f
            errorText = ""
            val displayName = withContext(Dispatchers.IO) {
                Incoming.name(ctx.contentResolver, uri).ifBlank { "audio_clip" }
            }
            loadedFileName = displayName
            statusText = "Decoding $displayName…"

            val decoded = BasicPitchRunner.decodeAudioUriToMonoFloat(ctx, uri)
            if (decoded.isFailure) {
                isProcessing = false
                progress = 0f
                errorText = decoded.exceptionOrNull()?.message ?: "Could not decode audio file."
                statusText = ""
                return@launch
            }
            val pcm = decoded.getOrThrow()
            progress = 0.25f

            if (mode == AudioToMidiMode.PYIN_RECORD && pyinPtr != 0L) {
                val notes = withContext(Dispatchers.Default) {
                    AudioToMidiNative.nativePyinReset(pyinPtr)
                    AudioToMidiNative.nativePyinConfigure(
                        ptr = pyinPtr,
                        sampleRate = pcm.sampleRate,
                        hopSize = 256,
                        channel = targetTrack.coerceIn(0, 7),
                        pitchBendEnabled = false,
                        scaleMask = BasicPitchRunner.computeScaleMask(selectedScale, rootSemitone),
                        gateDb = -46f,
                        minNoteMs = 40f,
                    )
                    AudioToMidiNative.nativePyinProcessPcm(pyinPtr, pcm.mono, pcm.sampleRate)
                    AudioToMidiNative.unpackRecordedNotes(AudioToMidiNative.nativePyinTakeRecordedNotes(pyinPtr))
                }
                isProcessing = false
                progress = 0f
                rawNotes.clear()
                rawNotes.addAll(notes)
                statusText = "pYIN decoded ${notes.size} note(s) from $displayName (${String.format("%.1f", pcm.durationSec)} s)"
            } else {
                // Default polyphonic file transcription via Basic Pitch LiteRT
                mode = AudioToMidiMode.BASIC_PITCH_POLY
                if (!basicPitch.isReady) {
                    withContext(Dispatchers.Default) { basicPitch.initialize(ctx.applicationContext) }
                }
                statusText = "Transcribing $displayName (${basicPitch.activeAcceleratorTag})…"
                val res = basicPitch.transcribeAudio(
                    monoSamples = pcm.mono,
                    sampleRate = pcm.sampleRate,
                    onProgress = { p -> progress = 0.25f + p * 0.75f },
                )
                isProcessing = false
                progress = 0f
                res.onSuccess { bp ->
                    accelBadge = bp.acceleratorTag
                    rawNotes.clear()
                    rawNotes.addAll(bp.notes)
                    statusText = "$displayName → ${bp.notes.size} note(s) in ${bp.inferenceMs} ms (${bp.acceleratorTag})"
                }.onFailure { err ->
                    errorText = err.message ?: "Basic Pitch transcription failed."
                    statusText = ""
                }
            }
        }
    }

    val audioFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handleAudioFilePicked(uri)
    }

    // Quantized SmfFile preview computed reactively whenever rawNotes or quantization settings change
    val quantizedSmf = remember(rawNotes.toList(), targetTrack, bpm, selectedScale, rootSemitone, grid) {
        BasicPitchRunner.buildQuantizedSmf(
            notes = rawNotes,
            targetTrack = targetTrack,
            bpm = bpm.toDouble(),
            scale = selectedScale,
            rootSemitone = rootSemitone,
            grid = grid,
            trackName = "Audio2MIDI T${targetTrack + 1}",
        )
    }
    val previewNotes = quantizedSmf.tracks.firstOrNull()?.notes.orEmpty()

    fun sendToStepSeq() {
        if (previewNotes.isEmpty()) {
            feed.toast.show("Record or load audio first", ToastCenter.Tone.NEUTRAL, 1.8)
            return
        }
        scope.launch {
            isProcessing = true
            errorText = ""
            // Gracefully pause active Song Chain / sequencer playback before op 125 import
            if (ui.dawPlaying || feed.lights.playGreen > 0) {
                feed.sysexToFirmware(WorkstationSysEx.skiffStep(0, 0))
                delay(140L)
            }
            bridge.loadSmf(
                fileName = loadedFileName.ifBlank { "audio_to_midi" }.substringBeforeLast('.') + ".mid",
                smf = quantizedSmf,
            )
            bridge.updateTargetTrack(targetTrack)
            bridge.updateClearUnused(false)

            var res = bridge.importToFirmware(feed)
            val errMsg = res.exceptionOrNull()?.message.orEmpty()
            if (res.isFailure && errMsg.contains("Song Chain", ignoreCase = true)) {
                feed.sysexToFirmware(WorkstationSysEx.skiffStep(0, 0))
                delay(160L)
                res = bridge.importToFirmware(feed)
            }
            isProcessing = false
            res.onSuccess { ack ->
                statusText = "Sent ${previewNotes.size} note(s) → T${targetTrack + 1} (${ack.importedSteps} steps · ${ack.bpm} BPM)"
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }.onFailure { err ->
                errorText = err.message ?: "STEP Seq upload failed."
            }
        }
    }

    fun exportMidFile() {
        if (previewNotes.isEmpty()) {
            feed.toast.show("No transcribed notes to export", ToastCenter.Tone.NEUTRAL, 1.8)
            return
        }
        val bytes = quantizedSmf.encode(targetFormat = 1)
        val outName = loadedFileName.ifBlank { "audio_to_midi" }.substringBeforeLast('.') + ".mid"
        val saveDoc = appUi?.saveMidiDocument
        if (saveDoc != null) {
            saveDoc(outName, bytes)
            statusText = "Exported $outName (${bytes.size} B)"
        } else {
            val dir = File(ctx.cacheDir, "share/midi").apply { mkdirs() }
            val outFile = File(dir, outName)
            outFile.writeBytes(bytes)
            val shareCb = appUi?.share
            if (shareCb != null) {
                shareCb(outFile, "audio/midi")
            } else {
                feed.toast.show("Saved $outName (${bytes.size} B)", ToastCenter.Tone.OK, 2.0)
            }
            statusText = "Exported $outName (${bytes.size} B)"
        }
    }

    Column(modifier.fillMaxWidth().testTag("audio-to-midi-panel"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- Mode & Live Pitch Detector Card
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    "AUDIO → MIDI",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(10.5f),
                        letterSpacing = dsp(0.8f),
                        color = cyan,
                    ),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cyan.copy(alpha = 0.16f))
                        .border(1.dp, cyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("a2m-accel-badge"),
                ) {
                    BasicText(
                        if (mode == AudioToMidiMode.BASIC_PITCH_POLY) accelBadge else "pYIN · 10ms",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(8.8f), color = cyan),
                        maxLines = 1,
                    )
                }
            }

            // Mode selector
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Palette.sheetRaised)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (m in AudioToMidiMode.entries) {
                    val active = mode == m
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) cyan else Color.Transparent)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                if (isCapturingMic) stopMicCapture()
                                mode = m
                            }
                            .testTag("a2m-mode-${m.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            m.label,
                            Modifier.padding(horizontal = 4.dp),
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(9.2f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetMuted2,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(9.5f)),
                        )
                    }
                }
            }

            // Live detected note badge + cents meter
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF080D12))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (liveVoiced) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                        .border(1.dp, if (liveVoiced) cyan else Palette.sheetBorder, RoundedCornerShape(10.dp))
                        .testTag("a2m-live-note-badge"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (liveVoiced && liveNote in 0..127) formatNoteLabel(liveNote) else "—",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(16f),
                            color = if (liveVoiced) cyan else Palette.sheetMuted,
                        ),
                        maxLines = 1,
                    )
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        BasicText(
                            if (liveVoiced && liveHz > 1f) {
                                "${String.format("%.1f", liveHz)} Hz · ${if (liveCents >= 0f) "+" else ""}${liveCents.roundToInt()}¢"
                            } else if (isCapturingMic) {
                                "Listening on shared Oboe tap…"
                            } else {
                                "Tap Record Mic or Load Audio File"
                            },
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = Palette.sheetText),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (liveVoiced) {
                            BasicText(
                                "${(liveConfidence * 100f).roundToInt()}%",
                                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = cyan),
                                maxLines = 1,
                            )
                        }
                    }
                    // Cents tuning bar (-50..+50 cents)
                    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                        val w = size.width
                        val h = size.height
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.08f),
                            cornerRadius = CornerRadius(4f, 4f),
                        )
                        drawLine(Color.White.copy(alpha = 0.25f), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1.5f)
                        if (liveVoiced) {
                            val norm = ((liveCents / 50f).coerceIn(-1f, 1f) + 1f) * 0.5f
                            val cx = norm * w
                            val barColor = if (abs(liveCents) < 15f) cyan else Palette.orange
                            drawCircle(barColor, radius = h * 0.55f, center = Offset(cx, h * 0.5f))
                        }
                    }
                }
            }

            // Record Mic + Load Audio File buttons
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCapturingMic) Palette.recGlyph else accent)
                        .clickable(enabled = !isProcessing, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (isCapturingMic) {
                                stopMicCapture()
                            } else {
                                val granted = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) startMicCapture() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .testTag("a2m-record-mic-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isCapturingMic) Color.White else Palette.sheetBackground),
                        )
                        BasicText(
                            if (isCapturingMic) "STOP MIC" else "RECORD MIC",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10.5f),
                                color = if (isCapturingMic) Color.White else Palette.sheetBackground,
                            ),
                            maxLines = 1,
                        )
                    }
                }

                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                        .clickable(enabled = !isProcessing, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            audioFileLauncher.launch(
                                arrayOf("audio/*", "audio/wav", "audio/x-wav", "audio/mpeg", "audio/flac", "audio/ogg")
                            )
                        }
                        .testTag("a2m-load-file-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "LOAD AUDIO FILE",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = Palette.sheetText),
                        maxLines = 1,
                    )
                }
            }

            if (mode == AudioToMidiMode.PYIN_LIVE) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            "Pitch Bend (±2 st)",
                            style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText),
                        )
                        BasicText(
                            if (pitchBendEnabled) "Continuous 0xE0 microtonal pitch bend" else "Strict semitone snap (no pitch bend)",
                            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(10.5f), color = Palette.sheetMuted),
                        )
                    }
                    Switch(
                        checked = pitchBendEnabled,
                        onCheckedChange = { pitchBendEnabled = it },
                        modifier = Modifier.testTag("a2m-pitch-bend-toggle"),
                        colors = SwitchDefaults.colors(checkedTrackColor = cyan, checkedThumbColor = Color(0xFF0A1014)),
                    )
                }
            }

            if (isProcessing) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().testTag("a2m-progress"),
                    color = cyan,
                    trackColor = Palette.sheetRaised,
                )
            }
        }

        // ---- Target Track, Scale Quantize & Grid Card
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                "QUANTIZE & ROUTING",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(10.5f),
                    letterSpacing = dsp(0.8f),
                    color = accent,
                ),
            )

            // Target Track T1..T8 + BPM
            val trkCount = ui.trackCount.coerceIn(1, 8)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText("Target", Modifier.width(50.dp), style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText))
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (t in 0 until trkCount) {
                        val sel = targetTrack == t
                        Box(
                            Modifier
                                .then(if (trkCount <= 4) Modifier.weight(1f) else Modifier.widthIn(min = 38.dp))
                                .height(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) accent else Palette.sheetRaised)
                                .border(1.dp, if (sel) accent else Palette.sheetBorder, RoundedCornerShape(8.dp))
                                .clickable(remember { MutableInteractionSource() }, null) { targetTrack = t }
                                .padding(horizontal = 8.dp)
                                .testTag("a2m-trk-$t"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                "T${t + 1}",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(10.5f),
                                    color = if (sel) Palette.sheetBackground else Palette.sheetText,
                                ),
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "$bpm BPM",
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = cyan),
                    )
                }
            }

            // Grid Quantize
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText("Grid", Modifier.width(50.dp), style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText))
                for (g in AudioToMidiGrid.entries) {
                    val sel = grid == g
                    Box(
                        Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) cyan else Palette.sheetRaised)
                            .border(1.dp, if (sel) cyan else Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) { grid = g }
                            .testTag("a2m-grid-${g.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            g.label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10f),
                                color = if (sel) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                        )
                    }
                }
            }

            // Scale Quantize (Chromatic + PadScale choices + Root)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText("Scale", Modifier.width(50.dp), style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText))
                if (selectedScale != null) {
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Palette.sheetRaised)
                            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(7.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                rootSemitone = (rootSemitone + 1) % 12
                            }
                            .padding(horizontal = 9.dp)
                            .testTag("a2m-scale-root"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            Pads4x4Spec.ROOT_NAMES[rootSemitone],
                            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = cyan),
                        )
                    }
                }
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val scaleOptions: List<Pair<PadScale?, String>> = listOf(null to "Chromatic") +
                        PadScale.entries.map { it to it.displayName }
                    for ((sc, lbl) in scaleOptions) {
                        val sel = selectedScale == sc
                        Box(
                            Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (sel) accent else Palette.sheetRaised)
                                .border(1.dp, if (sel) accent else Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .clickable(remember { MutableInteractionSource() }, null) { selectedScale = sc }
                                .padding(horizontal = 9.dp)
                                .testTag("a2m-scale-${sc?.shortName?.lowercase() ?: "chrom"}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                lbl,
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(9.5f),
                                    color = if (sel) Palette.sheetBackground else Palette.sheetText,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // ---- Piano Roll Note Preview & STEP Sequencer / .mid Export Card
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    "PIANO ROLL PREVIEW (${previewNotes.size} NOTES)",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), letterSpacing = dsp(0.8f), color = cyan),
                )
                if (rawNotes.isNotEmpty()) {
                    BasicText(
                        "CLEAR",
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                rawNotes.clear()
                                statusText = "Cleared captured notes."
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("a2m-clear-btn"),
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9f), color = Palette.sheetMuted2),
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF070C10))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
                    .testTag("a2m-piano-roll"),
            ) {
                if (previewNotes.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        BasicText(
                            "No notes captured yet · Record mic or load WAV/MP3/FLAC/OGG",
                            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11.5f), color = Palette.sheetMuted, textAlign = TextAlign.Center),
                        )
                    }
                } else {
                    Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                        val w = size.width
                        val h = size.height
                        val minMidi = (previewNotes.minOf { it.note } - 2).coerceAtLeast(0)
                        val maxMidi = (previewNotes.maxOf { it.note } + 2).coerceAtMost(127)
                        val pitchSpan = max(12, maxMidi - minMidi + 1)
                        val maxTick = max(1920L, previewNotes.maxOf { it.startTick + max(60L, it.durationTicks) })

                        // Beat grid lines (every 480 ticks = 1 quarter note)
                        var beatTick = 0L
                        while (beatTick <= maxTick) {
                            val gx = (beatTick.toFloat() / maxTick.toFloat()) * w
                            drawLine(Color.White.copy(alpha = 0.08f), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                            beatTick += 480L
                        }

                        val rowH = max(4f, h / pitchSpan.toFloat())
                        for (n in previewNotes) {
                            val x0 = (n.startTick.toFloat() / maxTick.toFloat()) * w
                            val bw = max(4f, (n.durationTicks.toFloat() / maxTick.toFloat()) * w - 1f)
                            val relPitch = (maxMidi - n.note).toFloat() / pitchSpan.toFloat()
                            val y0 = relPitch * (h - rowH)
                            val alpha = (0.45f + 0.55f * (n.velocity / 127f)).coerceIn(0.35f, 1f)
                            drawRoundRect(
                                color = cyan.copy(alpha = alpha),
                                topLeft = Offset(x0, y0),
                                size = Size(bw, rowH.coerceIn(4f, 14f)),
                                cornerRadius = CornerRadius(3f, 3f),
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1.3f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (previewNotes.isNotEmpty() && !isProcessing) accent else Palette.sheetRaised)
                        .clickable(
                            enabled = previewNotes.isNotEmpty() && !isProcessing,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { sendToStepSeq() }
                        .testTag("a2m-send-step-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "SEND TO STEP SEQ (T${targetTrack + 1})",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10f),
                            color = if (previewNotes.isNotEmpty() && !isProcessing) Palette.sheetBackground else Palette.sheetMuted,
                        ),
                        maxLines = 1,
                    )
                }

                Box(
                    Modifier
                        .weight(0.7f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = previewNotes.isNotEmpty() && !isProcessing,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { exportMidFile() }
                        .testTag("a2m-export-mid-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "EXPORT .MID",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10f),
                            color = if (previewNotes.isNotEmpty() && !isProcessing) Palette.sheetText else Palette.sheetMuted,
                        ),
                        maxLines = 1,
                    )
                }
            }

            if (errorText.isNotEmpty()) {
                BasicText(
                    errorText,
                    Modifier.testTag("a2m-error"),
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(11.5f), color = Palette.orange),
                )
            } else if (statusText.isNotEmpty()) {
                BasicText(
                    statusText,
                    Modifier.testTag("a2m-status"),
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11.5f), color = Palette.sheetMuted2),
                )
            }
        }
    }
}
