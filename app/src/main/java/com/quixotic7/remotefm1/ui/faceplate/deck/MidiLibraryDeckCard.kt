// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// v5.32 MIDI Library Manager Deck Card (mirrored to Core C FAM_SEQ 9D via ED_CRV op 92 sub 20..26).
package com.quixotic7.remotefm1.ui.faceplate.deck

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.data.WorkspaceStorage
import com.quixotic7.remotefm1.folder.Fs
import com.quixotic7.remotefm1.folder.RemoteFolderHost
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import java.nio.ByteBuffer
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.theme.RfmFonts

object MidiLibrarySysEx {
    val PLAYLIST_NAMES = listOf("ALL", "FAVS", "LIVE 1", "LIVE 2", "LIVE 3", "ROCK", "ELECTRO", "MICRO")
    val QUANT_LABELS = listOf("1/4", "1/8", "1/16", "1/32")

    fun querySummary(): ByteArray =
        byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 92, 20, 0xF7.toByte())

    fun playlistOp(act: Int, listIdx: Int, arg: Int): ByteArray =
        byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 92, 22, (act and 7).toByte(), (listIdx and 7).toByte(), (arg and 127).toByte(), 0xF7.toByte())

    fun setTrackMap(src: Int, dstMode: Int, dstIdx: Int, engineId: Int, presetIdx: Int, mute: Boolean, solo: Boolean, transpose: Int): ByteArray {
        val tr = (transpose.coerceIn(-24, 24) + 24) and 127
        return byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 92, 23,
            (src and 15).toByte(), (dstMode and 3).toByte(), (dstIdx and 15).toByte(),
            (engineId and 127).toByte(), (presetIdx and 127).toByte(), ((presetIdx shr 7) and 1).toByte(),
            (if (mute) 1 else 0).toByte(), (if (solo) 1 else 0).toByte(), tr.toByte(),
            0xF7.toByte(),
        )
    }

    fun applyMap(): ByteArray =
        byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 92, 25, 0xF7.toByte())

    fun exportToStepSeq(startBar: Int, endBar: Int, qdiv: Int, mode: Int = 0): ByteArray {
        val sb = startBar.coerceAtLeast(1)
        val eb = if (endBar <= 0) 0 else endBar.coerceAtLeast(sb)
        return byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 92, 26,
            (sb and 127).toByte(), ((sb shr 7) and 127).toByte(),
            (eb and 127).toByte(), ((eb shr 7) and 127).toByte(),
            (qdiv and 3).toByte(), (mode.coerceIn(0, 2) and 3).toByte(), 0xF7.toByte(),
        )
    }

    fun splitToSongChain(qdiv: Int, mode: Int = 1): ByteArray =
        byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 92, 27, (qdiv and 3).toByte(), (mode.coerceIn(0, 2) and 3).toByte(), 0xF7.toByte())

    /** Linear MIDI transport delegated to canonical WorkstationSysEx (op 92 sub 1: 0=stop, 1=play, 2=pause). */
    fun transport(act: Int): ByteArray = when (act) {
        0 -> WorkstationSysEx.lmidTransport(1)
        1 -> WorkstationSysEx.lmidTransport(2)
        else -> WorkstationSysEx.lmidTransport(0)
    }

    fun setLoop(enabled: Boolean, startBar: Int = 0, endBar: Int = 0): ByteArray =
        WorkstationSysEx.lmidSetLoop(enabled, startBar, endBar)
}

@Composable
fun MidiLibraryDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    var activeList by remember { mutableIntStateOf(0) }
    var playingState by remember { mutableIntStateOf(0) } // 0=STOP, 1=PLAY, 2=PAUSE
    var loopOn by remember { mutableStateOf(false) }
    var autoNext by remember { mutableStateOf(true) }
    var selSrc by remember { mutableIntStateOf(0) }
    var dstTrack by remember { mutableIntStateOf(0) }
    var engCursor by remember { mutableIntStateOf(0) }
    var presetIdx by remember { mutableIntStateOf(0) }
    var startBar by remember { mutableIntStateOf(1) }
    var endBar by remember { mutableIntStateOf(8) }
    var qdiv by remember { mutableIntStateOf(2) }
    var status by remember { mutableStateOf("Ready · data/midi/ (tap + .MID)") }
    val ctx = LocalContext.current

    fun resolveUriName(uri: Uri, fallback: String): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val nm = c.getString(idx)
                        if (!nm.isNullOrBlank()) return nm
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { fallback } ?: fallback
    }

    val importMidiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        var pending = 0
        var saved = 0
        var failed = 0
        val targets = uris.mapIndexedNotNull { idx, uri ->
            val rawName = resolveUriName(uri, "imported_${idx + 1}.mid")
            val bytes = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            val isSmf = bytes != null && bytes.size >= 14 &&
                bytes[0] == 'M'.code.toByte() && bytes[1] == 'T'.code.toByte() &&
                bytes[2] == 'h'.code.toByte() && bytes[3] == 'd'.code.toByte()
            val isExt = rawName.lowercase().endsWith(".mid") || rawName.lowercase().endsWith(".midi")
            if (bytes != null && (isSmf || isExt)) (rawName to bytes) else { failed++; null }
        }
        if (targets.isEmpty()) {
            status = "No valid .mid/.midi files selected"
            return@rememberLauncherForActivityResult
        }
        pending = targets.size
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        targets.forEach { (name, bytes) ->
            val safeName = name.trim().replace('/', '_').replace('\\', '_').replace(':', '_').let {
                if (it.lowercase().endsWith(".mid") || it.lowercase().endsWith(".midi")) it else "$it.mid"
            }
            RemoteFolderHost.io.execute {
                val ok = runCatching {
                    val wsRoot = WorkspaceStorage.defaultRoot(ctx)
                    if (WorkspaceStorage.mode(ctx) == com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL) {
                        WorkspaceStorage.ensureDefaultLayout(wsRoot)
                    }
                    RemoteFolderHost.refresh(ctx)
                    val folder = RemoteFolderHost.folder
                    if (folder != null) {
                        folder.mkdir("data")
                        folder.mkdir("data/${WorkspaceStorage.CORE_FW_ID}")
                        folder.mkdir("data/${WorkspaceStorage.CORE_FW_ID}/midi")
                        val rc = folder.write("data/${WorkspaceStorage.CORE_FW_ID}/midi/$safeName", -1L, ByteBuffer.wrap(bytes), bytes.size)
                        if (rc < 0 && rc != Fs.PENDING) error("write rc=$rc")
                    } else {
                        val tree = WorkspaceStorage.activeTree(ctx) ?: error("No workspace")
                        tree.write("data/midi/$safeName", bytes)
                    }
                    RemoteFolderHost.noteChanged()
                }.isSuccess
                mainHandler.post {
                    if (ok) saved++ else failed++
                    pending--
                    if (pending == 0) {
                        feed.sysexToFirmware(MidiLibrarySysEx.querySummary())
                        status = if (failed == 0) {
                            "Imported $saved .mid -> /data/midi/"
                        } else {
                            "Imported $saved .mid ($failed failed) -> /data/midi/"
                        }
                    }
                }
            }
        }
    }

    val engines = FRANKENLUCCA_ENGINES
    val curEng = engines.getOrNull(engCursor) ?: engines.first()

    DeckCard(modifier = modifier.fillMaxWidth().testTag("deck-midi-lib-card")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    "MIDI LIBRARY MANAGER · ${MidiLibrarySysEx.PLAYLIST_NAMES[activeList]}",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DeckMiniBtn("+ .MID", "mlib-import-mid-btn", active = false, accent = accent) {
                        importMidiLauncher.launch(arrayOf("audio/midi", "audio/x-midi", "application/octet-stream", "*/*"))
                    }
                    DeckMiniBtn("PLAY", "mlib-play-btn", active = playingState == 1, accent = accent) {
                        playingState = 1; feed.sysexToFirmware(MidiLibrarySysEx.transport(0)); status = "Linear MIDI playing"
                    }
                    DeckMiniBtn("PAUSE", "mlib-pause-btn", active = playingState == 2, accent = accent) {
                        playingState = 2; feed.sysexToFirmware(MidiLibrarySysEx.transport(1)); status = "Linear MIDI paused"
                    }
                    DeckMiniBtn("STOP", "mlib-stop-btn", active = playingState == 0, accent = accent) {
                        playingState = 0; feed.sysexToFirmware(MidiLibrarySysEx.transport(2)); status = "Linear MIDI stopped"
                    }
                    DeckMiniBtn("LOOP", "mlib-loop-btn", active = loopOn, accent = accent) {
                        loopOn = !loopOn; feed.sysexToFirmware(MidiLibrarySysEx.setLoop(loopOn, (startBar - 1).coerceAtLeast(0), endBar.coerceAtLeast(startBar)))
                    }
                    DeckMiniBtn("AUTO", "mlib-autonext-btn", active = autoNext, accent = accent) {
                        autoNext = !autoNext; feed.sysexToFirmware(MidiLibrarySysEx.playlistOp(5, activeList, if (autoNext) 1 else 0))
                    }
                }
            }

            // Playlist chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MidiLibrarySysEx.PLAYLIST_NAMES.forEachIndexed { idx, nm ->
                    val active = idx == activeList
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) accent else pal.oled)
                            .border(1.dp, if (active) accent else pal.textMuted.copy(alpha = 0.30f), RoundedCornerShape(4.dp))
                            .clickable {
                                activeList = idx
                                feed.sysexToFirmware(MidiLibrarySysEx.playlistOp(0, idx, 0))
                                status = "Playlist: $nm"
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("mlib-list-$idx"),
                    ) {
                        BasicText(
                            nm,
                            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (active) Color.Black else pal.textPrimary),
                        )
                    }
                }
            }

            // Track -> Engine/Preset Mapper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeckMiniBtn("S${selSrc + 1}", "mlib-src-btn", active = false, accent = accent) {
                    selSrc = (selSrc + 1) % 16
                }
                DeckMiniBtn("-> T${dstTrack + 1}", "mlib-dst-btn", active = false, accent = accent) {
                    dstTrack = (dstTrack + 1) % 8
                }
                DeckMiniBtn("#${curEng.id} ${curEng.name}", "mlib-eng-btn", active = false, accent = accent) {
                    engCursor = (engCursor + 1) % engines.size
                }
                DeckMiniBtn("P$presetIdx", "mlib-prst-btn", active = false, accent = accent) {
                    presetIdx = (presetIdx + 1) % 32
                }
                DeckMiniBtn("APPLY MAP", "mlib-apply-map-btn", active = true, accent = accent) {
                    feed.sysexToFirmware(MidiLibrarySysEx.setTrackMap(selSrc, 0, dstTrack, curEng.id, presetIdx, mute = false, solo = false, transpose = 0))
                    feed.sysexToFirmware(MidiLibrarySysEx.applyMap())
                    status = "S${selSrc + 1} -> T${dstTrack + 1} (${curEng.name} P$presetIdx)"
                }
            }

            // On-demand Export to 1024-step sequencer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeckMiniBtn("BAR $startBar..", "mlib-sbar-btn", active = false, accent = accent) {
                    startBar = (startBar % 32) + 1
                    if (endBar < startBar) endBar = startBar
                }
                DeckMiniBtn("..$endBar", "mlib-ebar-btn", active = false, accent = accent) {
                    endBar = ((endBar - startBar + 1) % 32) + startBar
                }
                DeckMiniBtn("Q ${MidiLibrarySysEx.QUANT_LABELS[qdiv]}", "mlib-qdiv-btn", active = false, accent = accent) {
                    qdiv = (qdiv + 1) % 4
                }
                DeckMiniBtn("IMPORT ALL", "mlib-export-all-btn", active = true, accent = accent) {
                    feed.sysexToFirmware(MidiLibrarySysEx.exportToStepSeq(startBar, endBar, qdiv, mode = 1))
                    status = "Imported ALL tracks B$startBar..$endBar (${MidiLibrarySysEx.QUANT_LABELS[qdiv]}) -> Step Seq"
                }
                DeckMiniBtn("IMPORT ACT", "mlib-export-seq-btn", active = false, accent = accent) {
                    feed.sysexToFirmware(MidiLibrarySysEx.exportToStepSeq(startBar, endBar, qdiv, mode = 0))
                    status = "Imported ACTIVE tracks B$startBar..$endBar (${MidiLibrarySysEx.QUANT_LABELS[qdiv]}) -> Step Seq"
                }
                DeckMiniBtn("SPLIT→SONG", "mlib-split-song-btn", active = false, accent = DECK_ACCENT_ENV) {
                    feed.sysexToFirmware(MidiLibrarySysEx.splitToSongChain(qdiv, mode = 1))
                    status = "Split long MIDI (${MidiLibrarySysEx.QUANT_LABELS[qdiv]}) -> SONG CHAIN"
                }
            }

            BasicText(
                status,
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 10.sp, color = pal.textMuted),
            )
        }
    }
}
