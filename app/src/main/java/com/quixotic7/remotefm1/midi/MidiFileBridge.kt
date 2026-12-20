// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.quixotic7.remotefm1.data.DataFolder
import com.quixotic7.remotefm1.data.Incoming
import com.quixotic7.remotefm1.folder.Fs
import com.quixotic7.remotefm1.folder.RemoteFolderHost
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32

/** Prepared `.mid` payload + matching `ED_CRV op 125 sub 0` parameters ready for firmware transfer. */
data class PreparedFirmwarePayload(
    val bytes: ByteArray,
    val strat: Int,
    val assignEngines: Boolean,
    val quantDiv: Int,
    val splitLong: Boolean,
    val targetTrack: Int,
    val clearUnused: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PreparedFirmwarePayload) return false
        return bytes.contentEquals(other.bytes) &&
            strat == other.strat &&
            assignEngines == other.assignEngines &&
            quantDiv == other.quantDiv &&
            splitLong == other.splitLong &&
            targetTrack == other.targetTrack &&
            clearUnused == other.clearUnused
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + strat
        result = 31 * result + assignEngines.hashCode()
        result = 31 * result + quantDiv
        result = 31 * result + splitLong.hashCode()
        result = 31 * result + targetTrack
        result = 31 * result + clearUnused.hashCode()
        return result
    }
}

/**
 * Coordinates `.mid` parsing, interactive 1/4/7+ track mapping previews, chunked `ED_CRV op 125`
 * SysEx upload/download with Felucca Unleashed, and SAF / `/data/midi/` persistence.
 */
class MidiFileBridge {
    companion object {
        const val MAX_IMPORT_READ_BYTES = 4 shl 20 // 4 MiB guard when opening from SAF
        const val MAX_FIRMWARE_SYSEX_CAP = 128 * 1024 // ul_midi_file.h UL_SMF_SYX_CAP
        private const val CHUNK_TIMEOUT_MS = 2500L
        private const val CHUNK_ATTEMPTS = 2
    }

    var loadedFileName by mutableStateOf("")
        private set
    var loadedSmf by mutableStateOf<SmfFile?>(null)
        private set
    var loadedRawBytes by mutableStateOf<ByteArray?>(null)
        private set
    var plan by mutableStateOf<MidiImportPlan?>(null)
        private set
    var preview by mutableStateOf<MidiImportResult?>(null)
        private set

    var strategy by mutableStateOf(MidiMappingStrategy.AUTO_SMART)
        private set
    var quantizeMode by mutableStateOf(MidiQuantizeMode.AUTO)
        private set
    var assignGmEngines by mutableStateOf(true)
        private set
    var targetTrack by mutableIntStateOf(WorkstationSysEx.MIDI_TARGET_ACTIVE)
        private set
    var clearUnused by mutableStateOf(true)
        private set
    var customAssignments by mutableStateOf<Map<String, MidiTrackTarget>>(emptyMap())
        private set
    var customEngineOverrides by mutableStateOf<Map<Int, Int>>(emptyMap())
        private set
    var customPresetOverrides by mutableStateOf<Map<Int, Int>>(emptyMap())
        private set

    var exportFormat by mutableIntStateOf(1) // 1 = Type 1, 0 = Type 0
    var gmBusEnabled by mutableStateOf(false)
        private set
    var gmMasterVol by mutableIntStateOf(100)
        private set
    var gmMuteMask by mutableIntStateOf(0)
        private set
    var gmSoloMask by mutableIntStateOf(0)
        private set
    var gmActiveVoices by mutableIntStateOf(0)
        private set
    var lastGmConfig by mutableStateOf<WorkstationSysExReply.MidiFileGmConfigAck?>(null)
        private set
    var isBusy by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var lastStatus by mutableStateOf("")
        private set
    var lastError by mutableStateOf("")
        private set
    var lastExportedBytes by mutableStateOf<ByteArray?>(null)
        private set
    var lastExportedFileName by mutableStateOf("felucca_pattern.mid")
        private set
    var lastExportMeta by mutableStateOf<WorkstationSysExReply.MidiFileExportMeta?>(null)
        private set

    private val transferMutex = Mutex()

    fun loadUri(cr: ContentResolver, uri: Uri): Result<MidiImportPlan> {
        val displayName = Incoming.name(cr, uri).ifBlank { "imported.mid" }
        return runCatching {
            val bytes = Incoming.read(cr, uri, max = MAX_IMPORT_READ_BYTES)
            loadBytes(displayName, bytes).getOrThrow()
        }.onFailure { err ->
            lastError = "Could not open \"$displayName\": ${err.message ?: "invalid MIDI file"}"
        }
    }

    fun loadBytes(fileName: String, bytes: ByteArray): Result<MidiImportPlan> = runCatching {
        val smf = SmfFile.parse(bytes)
        applyLoadedSmf(fileName.ifBlank { "imported.mid" }, smf, bytes)
    }.onFailure { err ->
        lastError = "Invalid .mid file (${fileName.ifBlank { "file" }}): ${err.message ?: "parse error"}"
    }

    fun loadSmf(fileName: String, smf: SmfFile): MidiImportPlan =
        applyLoadedSmf(fileName.ifBlank { "pattern.mid" }, smf, smf.encode())

    private fun applyLoadedSmf(fileName: String, smf: SmfFile, rawBytes: ByteArray): MidiImportPlan {
        loadedFileName = fileName
        loadedSmf = smf
        loadedRawBytes = rawBytes
        customAssignments = emptyMap()
        customEngineOverrides = emptyMap()
        customPresetOverrides = emptyMap()
        strategy = MidiProjectMapper.suggestedStrategyFor(smf)
        quantizeMode = MidiQuantizeMode.AUTO
        assignGmEngines = true
        targetTrack = WorkstationSysEx.MIDI_TARGET_ACTIVE
        clearUnused = true
        gmBusEnabled = strategy == MidiMappingStrategy.HYBRID_16CH
        gmMuteMask = 0
        gmSoloMask = 0
        lastError = ""
        val nextPlan = recomputePlan()!!
        val s = nextPlan.fileSummary
        val modeTag = if (strategy == MidiMappingStrategy.HYBRID_16CH) " · 4 Synth + GM Bus" else ""
        lastStatus = "Loaded $fileName · ${s.sourceCount} track(s) · ${s.bpm.toInt()} BPM · ${s.totalBars} bars$modeTag"
        return nextPlan
    }

    fun updateStrategy(next: MidiMappingStrategy) {
        if (strategy == next && next != MidiMappingStrategy.CUSTOM_MULTI_MAP) return
        strategy = next
        if (next != MidiMappingStrategy.CUSTOM_MULTI_MAP &&
            next != MidiMappingStrategy.LONG_SONG_SPLIT &&
            next != MidiMappingStrategy.HYBRID_16CH
        ) {
            customAssignments = emptyMap()
        } else if (next == MidiMappingStrategy.CUSTOM_MULTI_MAP && customAssignments.isEmpty()) {
            customAssignments = plan?.assignments ?: emptyMap()
        } else if (next == MidiMappingStrategy.HYBRID_16CH) {
            customAssignments = emptyMap()
        }
        val nextPlan = recomputePlan()
        gmBusEnabled = next == MidiMappingStrategy.HYBRID_16CH || (nextPlan?.gmBusCount() ?: 0) > 0
    }

    fun updateQuantizeMode(mode: MidiQuantizeMode) {
        quantizeMode = mode
        recomputePlan()
    }

    fun updateAssignGmEngines(on: Boolean) {
        assignGmEngines = on
        recomputePlan()
    }

    fun updateTargetTrack(trackIndexOrActive: Int) {
        targetTrack = if (trackIndexOrActive in 0..7) trackIndexOrActive else WorkstationSysEx.MIDI_TARGET_ACTIVE
        recomputePlan()
    }

    fun updateClearUnused(on: Boolean) {
        clearUnused = on
    }

    fun updateExportFormat(format: Int) {
        exportFormat = format.coerceIn(0, 1)
    }

    fun updateSourceTarget(sourceId: String, target: MidiTrackTarget) {
        val currentMap = (if (customAssignments.isNotEmpty()) customAssignments else plan?.assignments).orEmpty()
        val updated = LinkedHashMap(currentMap)
        updated[sourceId] = target
        customAssignments = updated
        if (target == MidiTrackTarget.GM_BUS && strategy != MidiMappingStrategy.HYBRID_16CH) {
            strategy = MidiMappingStrategy.HYBRID_16CH
        } else if (strategy != MidiMappingStrategy.LONG_SONG_SPLIT && strategy != MidiMappingStrategy.HYBRID_16CH) {
            strategy = MidiMappingStrategy.CUSTOM_MULTI_MAP
        }
        val nextPlan = recomputePlan()
        gmBusEnabled = strategy == MidiMappingStrategy.HYBRID_16CH || (nextPlan?.gmBusCount() ?: 0) > 0
    }

    fun updateGmMasterVolLocal(vol: Int) {
        gmMasterVol = vol.coerceIn(0, 127)
    }

    fun updateGmChannelMuteLocal(ch: Int, muted: Boolean) {
        if (ch !in 0..15) return
        val bit = 1 shl ch
        gmMuteMask = if (muted) (gmMuteMask or bit) else (gmMuteMask and bit.inv())
    }

    fun updateTrackEngineOverride(trackIndex: Int, engineId: Int?) {
        if (trackIndex !in 0..7) return
        val next = LinkedHashMap(customEngineOverrides)
        if (engineId == null) next.remove(trackIndex) else next[trackIndex] = engineId
        customEngineOverrides = next
        recomputePlan()
    }

    fun updateTrackPresetOverride(trackIndex: Int, presetIndex: Int?) {
        if (trackIndex !in 0..7) return
        val next = LinkedHashMap(customPresetOverrides)
        if (presetIndex == null) next.remove(trackIndex) else next[trackIndex] = presetIndex.coerceIn(0, 127)
        customPresetOverrides = next
        recomputePlan()
    }

    fun resetPlan() {
        customAssignments = emptyMap()
        customEngineOverrides = emptyMap()
        customPresetOverrides = emptyMap()
        strategy = loadedSmf?.let { MidiProjectMapper.suggestedStrategyFor(it) } ?: MidiMappingStrategy.AUTO_SMART
        quantizeMode = MidiQuantizeMode.AUTO
        assignGmEngines = true
        targetTrack = WorkstationSysEx.MIDI_TARGET_ACTIVE
        clearUnused = true
        gmBusEnabled = strategy == MidiMappingStrategy.HYBRID_16CH
        gmMuteMask = 0
        gmSoloMask = 0
        recomputePlan()
    }

    private fun recomputePlan(): MidiImportPlan? {
        val smf = loadedSmf ?: return null
        val activeCustom = if (strategy == MidiMappingStrategy.CUSTOM_MULTI_MAP ||
            ((strategy == MidiMappingStrategy.LONG_SONG_SPLIT || strategy == MidiMappingStrategy.HYBRID_16CH) &&
                customAssignments.isNotEmpty())
        ) {
            customAssignments
        } else {
            null
        }
        val nextPlan = MidiProjectMapper.analyze(
            smf = smf,
            strategy = strategy,
            quantizeMode = quantizeMode,
            assignGmEngines = assignGmEngines,
            customAssignments = activeCustom,
        )
        plan = nextPlan
        preview = MidiProjectMapper.mapToProject(
            smf = smf,
            plan = nextPlan,
            engineOverrides = customEngineOverrides,
            presetOverrides = customPresetOverrides,
        )
        return nextPlan
    }

    /**
     * Builds the exact `.mid` byte payload and `op 125 sub 0` parameters that guarantee parity
     * between the Android preview and the firmware sequencer.
     */
    fun preparePayloadForFirmware(): PreparedFirmwarePayload? {
        val smf = loadedSmf ?: return null
        val curPlan = plan ?: return null
        val curPreview = preview ?: return null

        val quantDiv = curPreview.tracks.firstOrNull()?.stepDiv ?: MidiProjectMapper.SDIV_SIXTEENTH
        val splitLong = curPlan.strategy == MidiMappingStrategy.LONG_SONG_SPLIT
        val raw = loadedRawBytes

        val isHybrid = curPlan.strategy == MidiMappingStrategy.HYBRID_16CH || curPlan.gmBusCount() > 0
        if (isHybrid) {
            val noSkipped = curPlan.sources.none { curPlan.assignments[it.sourceId] == MidiTrackTarget.SKIP }
            val bytes = if (raw != null && raw.size <= MAX_FIRMWARE_SYSEX_CAP && noSkipped && customAssignments.isEmpty()) {
                raw
            } else {
                curPreview.normalizedSmf.encode(targetFormat = 1)
            }
            return PreparedFirmwarePayload(
                bytes = bytes,
                strat = WorkstationSysEx.MIDI_STRAT_HYBRID_16CH,
                assignEngines = curPlan.assignGmEngines,
                quantDiv = quantDiv,
                splitLong = splitLong,
                targetTrack = WorkstationSysEx.MIDI_TARGET_ACTIVE,
                clearUnused = clearUnused,
            )
        }

        val canUseRawDirect = raw != null &&
            raw.size <= MAX_FIRMWARE_SYSEX_CAP &&
            smf.tracks.count { it.notes.isNotEmpty() } <= MidiProjectMapper.NTRK &&
            curPlan.sources.size <= MidiProjectMapper.NTRK &&
            curPlan.strategy == MidiMappingStrategy.AUTO_SMART &&
            customAssignments.isEmpty()

        if (canUseRawDirect) {
            return PreparedFirmwarePayload(
                bytes = raw,
                strat = WorkstationSysEx.MIDI_STRAT_AUTO,
                assignEngines = curPlan.assignGmEngines,
                quantDiv = quantDiv,
                splitLong = splitLong,
                targetTrack = if (curPlan.sources.size == 1) targetTrack else WorkstationSysEx.MIDI_TARGET_ACTIVE,
                clearUnused = clearUnused,
            )
        }

        val mappedBytes = curPreview.normalizedSmf.encode(targetFormat = 1)
        val nonEmptyTracks = curPreview.tracks.filter { trk -> trk.steps.any { !it.isEmpty } }
        val resolvedTarget = if (nonEmptyTracks.size == 1) {
            nonEmptyTracks[0].trackIndex
        } else {
            WorkstationSysEx.MIDI_TARGET_ACTIVE
        }
        val resolvedStrat = if (nonEmptyTracks.size <= 1) {
            WorkstationSysEx.MIDI_STRAT_AUTO
        } else {
            WorkstationSysEx.MIDI_STRAT_EXACT4
        }

        return PreparedFirmwarePayload(
            bytes = mappedBytes,
            strat = resolvedStrat,
            assignEngines = curPlan.assignGmEngines,
            quantDiv = quantDiv,
            splitLong = splitLong,
            targetTrack = resolvedTarget,
            clearUnused = clearUnused,
        )
    }

    /** Uploads the prepared `.mid` via `ED_CRV op 125 sub 2 (dir=1)` chunks and applies with `sub 0`. */
    suspend fun importToFirmware(feed: PanelFeed): Result<WorkstationSysExReply.MidiFileImportAck> =
        importToFirmware(
            sendSysEx = { feed.sysexToFirmware(it) },
            getListener = { feed.onMidiFileReply },
            setListener = { feed.onMidiFileReply = it },
            onImported = { ack ->
                feed.requestTelemRefresh(immediate = true)
                feed.requestV090Refresh(immediate = true)
                feed.toast.show("MIDI imported (${ack.importedTracks}T · ${ack.bpm} BPM)", ToastCenter.Tone.OK, 2.2)
            },
            onErrorToast = { msg -> feed.toast.show(msg, ToastCenter.Tone.NEUTRAL, 2.2) },
        )

    internal suspend fun importToFirmware(
        sendSysEx: (ByteArray) -> Boolean,
        getListener: () -> ((WorkstationSysExReply) -> Unit)?,
        setListener: (((WorkstationSysExReply) -> Unit)?) -> Unit,
        onImported: (WorkstationSysExReply.MidiFileImportAck) -> Unit = {},
        onErrorToast: (String) -> Unit = {},
    ): Result<WorkstationSysExReply.MidiFileImportAck> =
        transferMutex.withLock {
            val prepared = preparePayloadForFirmware()
                ?: return@withLock Result.failure(IllegalStateException("No MIDI file loaded."))
            if (prepared.bytes.size > MAX_FIRMWARE_SYSEX_CAP) {
                val msg = "MIDI file exceeds 128 KiB firmware SysEx limit (${prepared.bytes.size} bytes)."
                lastError = msg
                return@withLock Result.failure(IllegalStateException(msg))
            }

            isBusy = true
            progress = 0f
            lastError = ""
            lastStatus = "Uploading ${prepared.bytes.size} bytes to firmware…"

            return@withLock try {
                val chunkSize = WorkstationSysEx.MIDI_CHUNK_RAW_BYTES
                val totalChunks = ((prepared.bytes.size + chunkSize - 1) / chunkSize).coerceAtLeast(1)
                var off = 0
                var seq = 0
                while (off < prepared.bytes.size) {
                    val len = minOf(chunkSize, prepared.bytes.size - off)
                    val frame = WorkstationSysEx.midiWriteChunk(seq, prepared.bytes, off, len)
                    val ack = sendAndAwait(sendSysEx, getListener, setListener, frame) { r ->
                        r is WorkstationSysExReply.MidiFileChunk &&
                            r.dir == WorkstationSysEx.MIDI_DIR_WRITE &&
                            r.seq == seq
                    } as WorkstationSysExReply.MidiFileChunk
                    if (!ack.ok) {
                        throw IllegalStateException("Firmware rejected chunk #$seq (rc=${ack.statusCode}).")
                    }
                    off += len
                    seq++
                    progress = seq.toFloat() / (totalChunks + 1).toFloat()
                }

                lastStatus = "Applying pattern & assigning engines…"
                val applyFrame = WorkstationSysEx.midiImportApply(
                    srcMode = WorkstationSysEx.MIDI_SRC_RX_BUF,
                    strat = prepared.strat,
                    assignEngines = prepared.assignEngines,
                    quantDiv = prepared.quantDiv,
                    splitLong = prepared.splitLong,
                    targetTrack = prepared.targetTrack,
                    clearUnused = prepared.clearUnused,
                )
                val ack = sendAndAwait(sendSysEx, getListener, setListener, applyFrame) { r ->
                    r is WorkstationSysExReply.MidiFileImportAck
                } as WorkstationSysExReply.MidiFileImportAck

                if (!ack.ok) {
                    val reason = when (ack.statusCode) {
                        2 -> "Stop Song Chain playback before importing a MIDI file."
                        else -> "Firmware MIDI import failed (rc=${ack.statusCode})."
                    }
                    throw IllegalStateException(reason)
                }

                val engOv = LinkedHashMap(customEngineOverrides)
                val prstOv = LinkedHashMap(customPresetOverrides)
                val allOverrideTracks = (engOv.keys + prstOv.keys).sorted()
                for (ti in allOverrideTracks) {
                    val engId = engOv[ti] ?: preview?.tracks?.firstOrNull { it.trackIndex == ti }?.engineId
                    sendSysEx(WorkstationSysEx.partSelect(ti))
                    if (engId != null) {
                        sendSysEx(WorkstationSysEx.engineSet(engId))
                    }
                    val pIdx = prstOv[ti]
                    if (engId != null && pIdx != null) {
                        sendSysEx(com.quixotic7.remotefm1.preset.PresetCatalog.buildRomPresetSysEx(engId, pIdx))
                    }
                }
                progress = 1f
                val chainText = if (ack.chainSections > 0) " · ${ack.chainSections} chain sections" else ""
                val truncText = if (ack.truncated) " (truncated)" else ""
                lastStatus = "Imported ${ack.importedTracks} track(s) · ${ack.bpm} BPM · ${ack.importedSteps} steps$chainText$truncText"
                onImported(ack)
                Result.success(ack)
            } catch (t: Throwable) {
                val msg = t.message ?: "MIDI import failed."
                lastError = msg
                lastStatus = ""
                onErrorToast(msg)
                Result.failure(t)
            } finally {
                isBusy = false
            }
        }

    /** Sends an `ED_CRV op 125 sub 3` GM Backing Bus command and updates local GM Bus state from the firmware reply. */
    suspend fun sendGmConfig(feed: PanelFeed, frame: ByteArray): Result<WorkstationSysExReply.MidiFileGmConfigAck> =
        sendGmConfig(
            sendSysEx = { feed.sysexToFirmware(it) },
            getListener = { feed.onMidiFileReply },
            setListener = { feed.onMidiFileReply = it },
            frame = frame,
        )

    internal suspend fun sendGmConfig(
        sendSysEx: (ByteArray) -> Boolean,
        getListener: () -> ((WorkstationSysExReply) -> Unit)?,
        setListener: (((WorkstationSysExReply) -> Unit)?) -> Unit,
        frame: ByteArray,
    ): Result<WorkstationSysExReply.MidiFileGmConfigAck> = transferMutex.withLock {
        return@withLock try {
            val ack = sendAndAwait(sendSysEx, getListener, setListener, frame) { r ->
                r is WorkstationSysExReply.MidiFileGmConfigAck
            } as WorkstationSysExReply.MidiFileGmConfigAck
            if (!ack.ok) {
                throw IllegalStateException("Firmware rejected GM Bus config (rc=${ack.statusCode}).")
            }
            lastGmConfig = ack
            gmBusEnabled = ack.busEnabled
            gmMasterVol = ack.masterVol
            gmMuteMask = ack.muteMask
            gmSoloMask = ack.soloMask
            gmActiveVoices = ack.activeVoices
            Result.success(ack)
        } catch (t: Throwable) {
            lastError = t.message ?: "GM Bus SysEx failed."
            Result.failure(t)
        }
    }

    /** Exports active pattern (`scope=0`) or Song Chain (`scope=1`) from firmware via `op 125 sub 1 + sub 2 dir 0`. */
    suspend fun exportFromFirmware(
        feed: PanelFeed,
        scope: Int,
        format: Int = exportFormat,
        suggestedName: String? = null,
    ): Result<ByteArray> = exportFromFirmware(
        sendSysEx = { feed.sysexToFirmware(it) },
        getListener = { feed.onMidiFileReply },
        setListener = { feed.onMidiFileReply = it },
        scope = scope,
        format = format,
        suggestedName = suggestedName,
        onExported = { fileName, bytes ->
            feed.toast.show("Exported $fileName (${bytes.size} B)", ToastCenter.Tone.OK, 2.0)
        },
        onErrorToast = { msg -> feed.toast.show(msg, ToastCenter.Tone.NEUTRAL, 2.2) },
    )

    internal suspend fun exportFromFirmware(
        sendSysEx: (ByteArray) -> Boolean,
        getListener: () -> ((WorkstationSysExReply) -> Unit)?,
        setListener: (((WorkstationSysExReply) -> Unit)?) -> Unit,
        scope: Int,
        format: Int = exportFormat,
        suggestedName: String? = null,
        onExported: (String, ByteArray) -> Unit = { _, _ -> },
        onErrorToast: (String) -> Unit = {},
    ): Result<ByteArray> = transferMutex.withLock {
        isBusy = true
        progress = 0f
        lastError = ""
        lastStatus = if (scope == 1) "Preparing Song Chain export…" else "Preparing active pattern export…"

        return@withLock try {
            val prepFrame = WorkstationSysEx.midiExportPrepare(scope = scope, format = format, writeFs1 = false)
            val meta = sendAndAwait(sendSysEx, getListener, setListener, prepFrame) { r ->
                r is WorkstationSysExReply.MidiFileExportMeta
            } as WorkstationSysExReply.MidiFileExportMeta

            if (!meta.ok || meta.totalBytes <= 0) {
                val hint = if (scope == 1) {
                    "Nothing to export — verify firmware is running and Song Chain has rows."
                } else {
                    "Nothing to export — verify firmware is running and pattern has steps."
                }
                throw IllegalStateException(hint)
            }

            val out = ByteArrayOutputStream(meta.totalBytes)
            val chunkReq = WorkstationSysEx.MIDI_CHUNK_RAW_BYTES
            var offset = 0
            while (offset < meta.totalBytes) {
                val want = minOf(chunkReq, meta.totalBytes - offset)
                val reqFrame = WorkstationSysEx.midiReadChunk(offset, want)
                val chunk = sendAndAwait(sendSysEx, getListener, setListener, reqFrame) { r ->
                    r is WorkstationSysExReply.MidiFileChunk &&
                        r.dir == WorkstationSysEx.MIDI_DIR_READ &&
                        r.offset == offset
                } as WorkstationSysExReply.MidiFileChunk

                if (!chunk.ok || chunk.data.isEmpty()) {
                    throw IllegalStateException("Firmware chunk read failed at offset $offset (rc=${chunk.statusCode}).")
                }
                out.write(chunk.data)
                offset += chunk.data.size
                progress = (offset.toFloat() / meta.totalBytes.toFloat()).coerceIn(0f, 1f)
            }

            val bytes = out.toByteArray()
            if (bytes.size != meta.totalBytes) {
                throw IllegalStateException("Export size mismatch (${bytes.size} / ${meta.totalBytes} bytes).")
            }
            if (meta.crc32 != 0L) {
                val actualCrc = CRC32().apply { update(bytes) }.value and 0xFFFF_FFFFL
                if (actualCrc != (meta.crc32 and 0xFFFF_FFFFL)) {
                    throw IllegalStateException("Export CRC mismatch (got 0x${actualCrc.toString(16)}, expected 0x${meta.crc32.toString(16)}).")
                }
            }

            val fileName = suggestedName?.takeIf { it.isNotBlank() }
                ?: if (scope == 1) "felucca_song_chain.mid" else "felucca_pattern.mid"
            lastExportedBytes = bytes
            lastExportedFileName = fileName
            lastExportMeta = meta
            progress = 1f
            lastStatus = "Exported ${bytes.size} B · ${meta.tracks} tracks · ${meta.bars} bars · CRC ${meta.crc32.toString(16).uppercase()}"
            onExported(fileName, bytes)
            Result.success(bytes)
        } catch (t: Throwable) {
            val msg = t.message ?: "MIDI export failed."
            lastError = msg
            lastStatus = ""
            onErrorToast(msg)
            Result.failure(t)
        } finally {
            isBusy = false
        }
    }

    private suspend fun sendAndAwait(
        sendSysEx: (ByteArray) -> Boolean,
        getListener: () -> ((WorkstationSysExReply) -> Unit)?,
        setListener: (((WorkstationSysExReply) -> Unit)?) -> Unit,
        frame: ByteArray,
        matcher: (WorkstationSysExReply) -> Boolean,
    ): WorkstationSysExReply {
        var lastTimeout: Throwable? = null
        val prevListener = getListener()
        try {
            for (attempt in 0 until CHUNK_ATTEMPTS) {
                val deferred = CompletableDeferred<WorkstationSysExReply>()
                setListener { reply ->
                    prevListener?.invoke(reply)
                    if (!deferred.isCompleted && matcher(reply)) {
                        deferred.complete(reply)
                    }
                }
                if (!sendSysEx(frame)) {
                    throw IllegalStateException("Firmware MIDI SysEx channel is unavailable.")
                }
                try {
                    return withTimeout(CHUNK_TIMEOUT_MS) { deferred.await() }
                } catch (t: Throwable) {
                    lastTimeout = t
                }
            }
        } finally {
            setListener(prevListener)
        }
        throw lastTimeout ?: IllegalStateException("Timed out waiting for firmware SysEx reply.")
    }

    /** Returns true when the user has picked a SAF folder so `/data/midi/` can be written directly. */
    fun canSaveToDataFolder(): Boolean = RemoteFolderHost.ready

    /** Writes [bytes] into the mounted firmware folder (`RemoteFM1/data/<firmwareId>/midi/<fileName>`). */
    fun saveToFirmwareDataFolder(
        ctx: Context,
        firmwareId: String?,
        fileName: String,
        bytes: ByteArray,
        onComplete: (Result<String>) -> Unit,
    ) {
        val safeName = sanitizeMidiFileName(fileName)
        val main = Handler(Looper.getMainLooper())
        RemoteFolderHost.io.execute {
            val res = runCatching {
                val folder = RemoteFolderHost.folder
                val fwId = firmwareId?.takeIf { it.isNotBlank() } ?: "felucca"
                if (folder != null) {
                    folder.mkdir("data")
                    folder.mkdir("data/$fwId")
                    folder.mkdir("data/$fwId/midi")
                    val path = "data/$fwId/midi/$safeName"
                    val rc = folder.write(path, -1L, ByteBuffer.wrap(bytes), bytes.size)
                    if (rc < 0 && rc != Fs.PENDING) {
                        throw IllegalStateException("Folder write failed ($rc).")
                    }
                    RemoteFolderHost.noteChanged()
                    "/data/midi/$safeName"
                } else {
                    val tree = DataFolder.tree(ctx)
                        ?: throw IllegalStateException("Pick a backup folder in Settings › Your data first.")
                    val rel = "RemoteFM1/data/$fwId/midi/$safeName"
                    tree.write(rel, bytes)
                    RemoteFolderHost.noteChanged()
                    rel
                }
            }
            main.post {
                res.onSuccess { path ->
                    lastError = ""
                    lastStatus = "Saved to firmware folder: $path"
                }.onFailure { err ->
                    lastError = err.message ?: "Could not save to firmware folder."
                }
                onComplete(res)
            }
        }
    }
}

internal fun sanitizeMidiFileName(name: String): String {
    val clean = name.trim().replace('/', '_').replace('\\', '_').replace(':', '_')
        .ifBlank { "felucca_export.mid" }
    return if (clean.lowercase().endsWith(".mid") || clean.lowercase().endsWith(".midi")) {
        clean
    } else {
        "$clean.mid"
    }
}
