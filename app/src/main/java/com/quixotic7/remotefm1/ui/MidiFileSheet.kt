// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.midi.MidiFileBridge
import com.quixotic7.remotefm1.midi.MidiImportPlan
import com.quixotic7.remotefm1.midi.MidiImportResult
import com.quixotic7.remotefm1.midi.MidiMappingStrategy
import com.quixotic7.remotefm1.midi.MidiProjectMapper
import com.quixotic7.remotefm1.midi.MidiQuantizeMode
import com.quixotic7.remotefm1.midi.MidiRole
import com.quixotic7.remotefm1.midi.MidiSourceChannelInfo
import com.quixotic7.remotefm1.midi.MidiTrackTarget
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.sheet.SheetButton
import com.quixotic7.remotefm1.ui.sheet.SheetList
import com.quixotic7.remotefm1.ui.sheet.SheetNote
import com.quixotic7.remotefm1.ui.sheet.SheetPage
import com.quixotic7.remotefm1.ui.sheet.SheetSectionTitle
import com.quixotic7.remotefm1.ui.sheet.SheetToggle
import com.quixotic7.remotefm1.ui.sheet.divider
import com.quixotic7.remotefm1.ui.sheet.ui
import com.quixotic7.remotefm1.ui.theme.Palette
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun MidiFileSheetPage(a: AppUi) {
    val bridge = a.midiFileBridge
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val backTarget = a.midiFileBack
    val backLabel = if (backTarget == SheetPageId.MIDI) "MIDI & audio" else "Controls"

    SheetPage("MIDI Files (.mid)", backLabel, back = { a.page = backTarget }) {
        Column(Modifier.fillMaxWidth().testTag("midi-file-page")) {
            val plan = bridge.plan
            val preview = bridge.preview

            SheetSectionTitle("Import .mid into Felucca", top = 10)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetButton(
                    title = if (plan == null) "Open .mid File…" else "Choose Another .mid…",
                    accent = plan == null,
                    enabled = !bridge.isBusy,
                    tag = "midi-import-pick-btn",
                ) {
                    a.pickFiles?.invoke(AppUi.PICK_MIDI)
                }
                if (plan != null) {
                    SheetButton(
                        title = "Reset Plan",
                        enabled = !bridge.isBusy,
                        tag = "midi-reset-plan-btn",
                    ) {
                        bridge.resetPlan()
                    }
                }
            }

            if (plan == null || preview == null) {
                EmptyMidiImportCard(
                    busy = bridge.isBusy,
                    onPick = { a.pickFiles?.invoke(AppUi.PICK_MIDI) },
                    onExportPattern = { scope.launch { bridge.exportFromFirmware(a.feed, scope = 0) } },
                    onExportSong = { scope.launch { bridge.exportFromFirmware(a.feed, scope = 1) } },
                )
            } else {
                LoadedMidiImportPlanner(
                    bridge = bridge,
                    plan = plan,
                    preview = preview,
                    onApply = { scope.launch { bridge.importToFirmware(a.feed) } },
                    onSendGmConfig = { frame -> scope.launch { bridge.sendGmConfig(a.feed, frame) } },
                )
            }

            if (bridge.isBusy) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { bridge.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().testTag("midi-xfer-progress"),
                    color = Palette.sheetAccent,
                    trackColor = Palette.sheetRaised,
                )
            }
            if (bridge.lastError.isNotEmpty()) {
                Text(
                    bridge.lastError,
                    Modifier.fillMaxWidth().padding(top = 8.dp).testTag("midi-file-error"),
                    style = ui(12, 600, Palette.orange),
                )
            } else if (bridge.lastStatus.isNotEmpty()) {
                Text(
                    bridge.lastStatus,
                    Modifier.fillMaxWidth().padding(top = 8.dp).testTag("midi-file-status"),
                    style = ui(12, 600, Palette.linkedDot),
                )
            }

            SheetSectionTitle("Export from Firmware", top = 22)
            Text("Format", Modifier.padding(bottom = 6.dp), style = ui(12, 600, Palette.sheetMuted))
            ChipPicker(
                options = listOf(1 to "Type 1 (4 Tracks + Tempo)", 0 to "Type 0 (Single Track)"),
                selected = bridge.exportFormat,
                tag = "midi-export-format",
            ) { fmt ->
                bridge.updateExportFormat(fmt)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    SheetButton(
                        title = "Export Pattern (.mid)",
                        accent = true,
                        enabled = !bridge.isBusy,
                        tag = "midi-export-pattern-btn",
                    ) {
                        scope.launch { bridge.exportFromFirmware(a.feed, scope = 0) }
                    }
                }
                Box(Modifier.weight(1f)) {
                    SheetButton(
                        title = "Export Song Chain",
                        enabled = !bridge.isBusy,
                        tag = "midi-export-song-btn",
                    ) {
                        scope.launch { bridge.exportFromFirmware(a.feed, scope = 1) }
                    }
                }
            }

            val exportedBytes = bridge.lastExportedBytes
            if (exportedBytes != null) {
                ExportedFileCard(
                    fileName = bridge.lastExportedFileName,
                    bytes = exportedBytes,
                    meta = bridge.lastExportMeta,
                    canSaveToDataFolder = bridge.canSaveToDataFolder(),
                    onSaveAs = { a.saveMidiDocument?.invoke(bridge.lastExportedFileName, exportedBytes) },
                    onShare = {
                        val dir = File(ctx.cacheDir, "share/midi").apply { mkdirs() }
                        val outFile = File(dir, bridge.lastExportedFileName)
                        outFile.writeBytes(exportedBytes)
                        a.share?.invoke(outFile, "audio/midi")
                    },
                    onSaveDataFolder = {
                        bridge.saveToFirmwareDataFolder(
                            ctx = ctx,
                            firmwareId = a.current?.firmwareId,
                            fileName = bridge.lastExportedFileName,
                            bytes = exportedBytes,
                        ) {}
                    },
                )
            }

            SheetNote(
                "Supports Standard MIDI Files (Type 0 & Type 1) with 1, 8, or 9+ tracks. Channel 10 maps to #10 DRUM, " +
                    "tracks exceeding 4 voices/step fold intelligently, and arrangements over 1024 steps split into Song Chain slots.",
            )
        }
    }
}

@Composable
private fun EmptyMidiImportCard(
    busy: Boolean,
    onPick: () -> Unit,
    onExportPattern: () -> Unit,
    onExportSong: () -> Unit,
) {
    SheetList(Modifier.padding(top = 12.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Ready for 1, 8, and 9+ track .mid files", style = ui(15, 700))
            Text(
                "• 1 track: drops straight into your active or chosen T1–T8 track.\n" +
                    "• 2–8 tracks: 1:1 into T1–T8 with GM → Synth Engine & Preset matching.\n" +
                    "• 9+ tracks: Smart 8-Track Fold, Role Merge, or custom T1–T8 + GM Bus.",
                style = ui(12, 400, Palette.sheetMuted2),
            )
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetButton("Open .mid…", accent = true, enabled = !busy, action = onPick)
                SheetButton("Export Pattern", enabled = !busy, action = onExportPattern)
                SheetButton("Song Chain", enabled = !busy, action = onExportSong)
            }
        }
    }
}

@Composable
private fun LoadedMidiImportPlanner(
    bridge: MidiFileBridge,
    plan: MidiImportPlan,
    preview: MidiImportResult,
    onApply: () -> Unit,
    onSendGmConfig: (ByteArray) -> Unit,
) {
    val summary = plan.fileSummary
    val sources = plan.sources
    val isComplex = sources.size > MidiProjectMapper.NTRK || summary.exceedsSinglePattern
    var showCustomize by remember(bridge.loadedFileName) { mutableStateOf(isComplex) }
    val expanded = isComplex || showCustomize

    // File Summary Pill Card
    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.sheetSurface)
            .padding(14.dp)
            .testTag("midi-file-summary"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                bridge.loadedFileName.ifBlank { "imported.mid" },
                Modifier.weight(1f),
                style = ui(15, 700),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BadgePill(
                text = when {
                    sources.size <= 1 -> "1 Track"
                    sources.size <= MidiProjectMapper.NTRK -> "${sources.size} Tracks"
                    bridge.strategy == MidiMappingStrategy.HYBRID_16CH -> "${sources.size} Tracks (8+GM)"
                    else -> "${sources.size} Tracks (9+ Fold)"
                },
                bg = Palette.sheetRaised,
                fg = Palette.sheetAccent,
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BadgePill("Type ${summary.format}", Palette.sheetRaised, Palette.sheetText)
            BadgePill("${summary.bpm.roundToInt()} BPM", Palette.sheetRaised, Palette.sheetText)
            BadgePill("${summary.totalBars} bars · ${summary.totalSixteenthSteps} steps", Palette.sheetRaised, Palette.sheetMuted2)
            if (summary.exceedsSinglePattern) {
                BadgePill(">1024 steps", Palette.orange.copy(alpha = 0.18f), Palette.orange)
            }
        }
    }

    // Quick 1-Tap Card for <= 8 tracks when not expanded
    if (sources.size <= MidiProjectMapper.NTRK && !expanded) {
        Column(
            Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Palette.sheetSurface)
                .padding(14.dp)
                .testTag("midi-quick-import-card"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Quick 1-Tap Import", style = ui(14, 700))
            if (sources.size == 1) {
                Text("Target track", style = ui(12, 500, Palette.sheetMuted))
                ChipPicker(
                    options = listOf(WorkstationSysEx.MIDI_TARGET_ACTIVE to "Auto") + (0 until 8).map { it to "T${it + 1}" },
                    selected = bridge.targetTrack,
                    tag = "midi-single-target",
                ) { bridge.updateTargetTrack(it) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    SheetButton(
                        title = "Import Now",
                        accent = true,
                        enabled = !bridge.isBusy,
                        tag = "midi-apply-import-btn",
                        action = onApply,
                    )
                }
                SheetButton(
                    title = "Customize Mapping…",
                    enabled = !bridge.isBusy,
                    tag = "midi-customize-toggle",
                ) {
                    showCustomize = true
                }
            }
        }
    } else {
        if (sources.size <= 4) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                SheetButton("Hide Mapping", tag = "midi-customize-toggle") { showCustomize = false }
            }
        }

            Text("Mapping Strategy", Modifier.padding(top = 12.dp, bottom = 6.dp), style = ui(12, 600, Palette.sheetMuted))
        ChipPicker(
            options = listOf(
                MidiMappingStrategy.HYBRID_16CH to "8 Synth + GM Bus",
                MidiMappingStrategy.AUTO_SMART to "Smart 8-Track",
                MidiMappingStrategy.CUSTOM_MULTI_MAP to "Multi-Map",
                MidiMappingStrategy.MERGE_ROLES to "Merge Roles",
                MidiMappingStrategy.LONG_SONG_SPLIT to "Long Song (>1024)",
            ),
            selected = bridge.strategy,
            tag = "midi-strategy",
        ) { bridge.updateStrategy(it) }

        Text("Step Quantize", Modifier.padding(top = 12.dp, bottom = 6.dp), style = ui(12, 600, Palette.sheetMuted))
        ChipPicker(
            options = listOf(
                MidiQuantizeMode.AUTO to "Auto",
                MidiQuantizeMode.SIXTEENTH to "1/16",
                MidiQuantizeMode.EIGHTH to "1/8",
                MidiQuantizeMode.QUARTER to "1/4",
            ),
            selected = bridge.quantizeMode,
            tag = "midi-quant",
        ) { bridge.updateQuantizeMode(it) }

        SheetList(Modifier.padding(top = 12.dp)) {
            SheetToggle(
                title = "Assign GM → Synth Engines",
                on = bridge.assignGmEngines,
                divider = true,
                tag = "midi-assign-gm-toggle",
            ) {
                bridge.updateAssignGmEngines(it)
            }
            SheetToggle(
                title = "Clear unused tracks",
                on = bridge.clearUnused,
                divider = false,
                tag = "midi-clear-unused-toggle",
            ) {
                bridge.updateClearUnused(it)
            }
        }

        if (bridge.strategy == MidiMappingStrategy.HYBRID_16CH || plan.gmBusCount() > 0) {
            GmBackingBusBar(
                gmCount = plan.gmBusCount(),
                busEnabled = bridge.gmBusEnabled,
                masterVol = bridge.gmMasterVol,
                muteMask = bridge.gmMuteMask,
                activeVoices = bridge.gmActiveVoices,
                onToggleBus = { en ->
                    onSendGmConfig(WorkstationSysEx.midiGmSetBus(en, bridge.gmMasterVol))
                },
                onSetVol = { v ->
                    bridge.updateGmMasterVolLocal(v)
                    onSendGmConfig(WorkstationSysEx.midiGmSetBus(bridge.gmBusEnabled, v))
                },
                onToggleMuteAll = {
                    val nextMute = if (bridge.gmMuteMask == 0xFFFF) 0 else 0xFFFF
                    for (c in 0..15) bridge.updateGmChannelMuteLocal(c, nextMute != 0)
                    onSendGmConfig(WorkstationSysEx.midiGmSetMuteSolo(nextMute, bridge.gmSoloMask))
                },
            )
        }

        // Per-source Track & Role Planner
        val mapTitle = if (bridge.strategy == MidiMappingStrategy.HYBRID_16CH || plan.gmBusCount() > 0) {
            "Track & Role Mapping (${sources.size} → T1–T8 + GM)"
        } else {
            "Track & Role Mapping (${sources.size} → T1–T8)"
        }
        SheetSectionTitle(mapTitle, top = 16)
        SheetList {
            sources.forEachIndexed { idx, src ->
                val target = plan.assignments[src.sourceId] ?: MidiTrackTarget.SKIP
                val mergedCount = plan.mergedCountFor(target)
                val isGmMuted = (bridge.gmMuteMask and (1 shl src.channel.coerceIn(0, 15))) != 0
                val trkIdx = target.trackIndex
                val engOverride = if (trkIdx in 0..7) bridge.customEngineOverrides[trkIdx] else null
                val prstOverride = if (trkIdx in 0..7) bridge.customPresetOverrides[trkIdx] else null
                SourceTrackMappingRow(
                    src = src,
                    target = target,
                    mergedCount = mergedCount,
                    assignGm = bridge.assignGmEngines,
                    gmMuted = isGmMuted,
                    engineOverride = engOverride,
                    presetOverride = prstOverride,
                    divider = idx < sources.size - 1,
                    onPickTarget = { nextTarget -> bridge.updateSourceTarget(src.sourceId, nextTarget) },
                    onPickEngine = { engId -> if (trkIdx in 0..7) bridge.updateTrackEngineOverride(trkIdx, engId) },
                    onPickPreset = { prstIdx -> if (trkIdx in 0..7) bridge.updateTrackPresetOverride(trkIdx, prstIdx) },
                    onToggleGmMute = {
                        val nextMuted = !isGmMuted
                        bridge.updateGmChannelMuteLocal(src.channel, nextMuted)
                        onSendGmConfig(WorkstationSysEx.midiGmSetMuteSolo(bridge.gmMuteMask, bridge.gmSoloMask))
                    },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        SheetButton(
            title = if (bridge.isBusy) "Importing…" else "Import into Firmware",
            accent = true,
            enabled = !bridge.isBusy,
            tag = "midi-apply-import-btn",
            action = onApply,
        )
    }

    // Live Preview Telemetry Strip
    PreviewTelemetryStrip(plan = plan, preview = preview)
}

@Composable
private fun GmBackingBusBar(
    gmCount: Int,
    busEnabled: Boolean,
    masterVol: Int,
    muteMask: Int,
    activeVoices: Int,
    onToggleBus: (Boolean) -> Unit,
    onSetVol: (Int) -> Unit,
    onToggleMuteAll: () -> Unit,
) {
    val allMuted = muteMask == 0xFFFF
    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.sheetSurface)
            .padding(12.dp)
            .testTag("midi-gm-bus-bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "GM Backing Bus · $gmCount ch" + if (activeVoices > 0) " · ${activeVoices}v" else "",
                style = ui(13, 700, Palette.sheetAccent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (allMuted) Palette.orange else Palette.sheetRaised)
                        .clickable { onToggleMuteAll() }
                        .testTag("midi-gm-mute-all")
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (allMuted) "Muted" else "Mute GM",
                        style = ui(11, 700, if (allMuted) Palette.sheetBackground else Palette.sheetText),
                    )
                }
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (busEnabled) Palette.linkedDot else Palette.sheetRaised)
                        .clickable { onToggleBus(!busEnabled) }
                        .testTag("midi-gm-bus-enable")
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (busEnabled) "Bus ON" else "Bus OFF",
                        style = ui(11, 700, if (busEnabled) Palette.sheetBackground else Palette.sheetText),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Backing Vol", style = ui(11, 600, Palette.sheetMuted))
            for ((v, label) in listOf(40 to "30%", 75 to "60%", 100 to "80%", 127 to "100%")) {
                val active = kotlin.math.abs(masterVol - v) <= 14
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) Palette.sheetAccent else Palette.sheetRaised)
                        .clickable { onSetVol(v) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = ui(11, 700, if (active) Palette.sheetBackground else Palette.sheetText))
                }
            }
        }
    }
}

@Composable
private fun SourceTrackMappingRow(
    src: MidiSourceChannelInfo,
    target: MidiTrackTarget,
    mergedCount: Int,
    assignGm: Boolean,
    gmMuted: Boolean,
    engineOverride: Int?,
    presetOverride: Int?,
    divider: Boolean,
    onPickTarget: (MidiTrackTarget) -> Unit,
    onPickEngine: (Int?) -> Unit,
    onPickPreset: (Int?) -> Unit,
    onToggleGmMute: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .divider(divider)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("midi-source-row-${src.sourceId}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                src.name,
                Modifier.weight(1f),
                style = ui(14, 700),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            RoleBadge(src.role)
            if (target == MidiTrackTarget.GM_BUS) {
                BadgePill(
                    text = if (gmMuted) "GM MUTE" else "GM SF2",
                    bg = if (gmMuted) Palette.orange.copy(alpha = 0.2f) else Palette.linkedDot.copy(alpha = 0.16f),
                    fg = if (gmMuted) Palette.orange else Palette.linkedDot,
                )
            } else if (mergedCount > 1 && target != MidiTrackTarget.SKIP) {
                BadgePill("Merged ×$mergedCount", Palette.sheetAccent.copy(alpha = 0.16f), Palette.sheetAccent)
            }
        }
        val resolvedEngObj = engineOverride?.let { id -> FRANKENLUCCA_ENGINES.firstOrNull { it.id == id } }
        val engineLabel = when {
            target == MidiTrackTarget.GM_BUS -> "GM SoundFont #${(src.program.coerceAtLeast(0))}"
            resolvedEngObj != null -> "#${resolvedEngObj.id} ${resolvedEngObj.name}" +
                (presetOverride?.let { " · P$it" } ?: "")
            assignGm -> "#${src.suggestedEngine.engineId} ${src.suggestedEngine.engineName}" +
                (presetOverride?.let { " · P$it" } ?: "")
            else -> "Keep track sound"
        }
        Text(
            "Ch ${src.channel + 1} · ${src.noteCount} notes · ${src.peakPolyphony}v peak · $engineLabel",
            style = ui(12, 400, Palette.sheetMuted2),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (t in MidiTrackTarget.entries) {
                val on = t == target
                Box(
                    Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (on) Palette.sheetAccent else Palette.sheetRaised)
                        .clickable { onPickTarget(t) }
                        .testTag("midi-src-${src.sourceId}-${t.name}")
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t.label,
                        style = ui(12, 700, if (on) Palette.sheetBackground else Palette.sheetText),
                    )
                }
            }
            if (target == MidiTrackTarget.GM_BUS) {
                Box(
                    Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (gmMuted) Palette.orange else Palette.sheetRaised)
                        .clickable { onToggleGmMute() }
                        .testTag("midi-src-${src.sourceId}-gm-mute")
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (gmMuted) "Muted" else "Mute",
                        style = ui(11, 700, if (gmMuted) Palette.sheetBackground else Palette.sheetText),
                    )
                }
            }
        }
        if (target.trackIndex in 0..7) {
            var showEngChips by remember(src.sourceId) { mutableStateOf(false) }
            val activeEngId = engineOverride ?: src.suggestedEngine.engineId
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (engineOverride != null) Palette.sheetAccent.copy(alpha = 0.22f) else Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable { showEngChips = !showEngChips }
                        .testTag("midi-src-${src.sourceId}-engine-btn")
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "ENG: ${FRANKENLUCCA_ENGINES.firstOrNull { it.id == activeEngId }?.name ?: "#$activeEngId"} ▾",
                        style = ui(11, 700, if (engineOverride != null) Palette.sheetAccent else Palette.sheetText),
                    )
                }
                val pVal = presetOverride ?: 0
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.sheetRaised)
                        .clickable { onPickPreset((pVal - 1).coerceAtLeast(0)) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("P-", style = ui(11, 700, Palette.sheetText))
                }
                Text(
                    if (presetOverride != null) "P$presetOverride" else "Auto",
                    style = ui(11, 600, if (presetOverride != null) Palette.linkedDot else Palette.sheetMuted),
                )
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.sheetRaised)
                        .clickable { onPickPreset((pVal + 1).coerceAtMost(127)) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("P+", style = ui(11, 700, Palette.sheetText))
                }
                if (engineOverride != null || presetOverride != null) {
                    Box(
                        Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Palette.sheetRaised)
                            .clickable {
                                onPickEngine(null)
                                onPickPreset(null)
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Reset", style = ui(11, 600, Palette.sheetMuted2))
                    }
                }
            }
            if (showEngChips) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (eng in FRANKENLUCCA_ENGINES) {
                        val isSel = eng.id == activeEngId
                        Box(
                            Modifier
                                .height(26.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSel) Palette.sheetAccent else Palette.sheetRaised)
                                .clickable {
                                    onPickEngine(eng.id)
                                    showEngChips = false
                                }
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${eng.id} ${eng.name}",
                                style = ui(10, 700, if (isSel) Palette.sheetBackground else Palette.sheetText),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewTelemetryStrip(plan: MidiImportPlan, preview: MidiImportResult) {
    val tel = preview.telemetry
    val hasDrums = preview.tracks.any { it.isDrum && it.steps.any { st -> !st.isEmpty } }
    Column(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.sheetRaised)
            .padding(12.dp)
            .testTag("midi-preview-telemetry"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Resulting T1–T8 Preview", style = ui(12, 700, Palette.sheetAccent))
            if (hasDrums) {
                Text("Ch10 → DRUM", style = ui(11, 700, Palette.linkedDot))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (trk in preview.tracks) {
                val maxV = trk.steps.maxOfOrNull { it.notes.size } ?: 0
                val activeSteps = trk.steps.count { !it.isEmpty }
                val engText = trk.engineId?.let { "#$it" } ?: "keep"
                Column(Modifier.weight(1f)) {
                    Text("T${trk.trackIndex + 1} ($engText)", style = ui(11, 700))
                    Text(
                        if (activeSteps == 0) "Empty" else "$maxV/4v · ${trk.stepLen}st",
                        style = ui(11, 400, Palette.sheetMuted2),
                    )
                }
            }
        }
        val notesLine = buildString {
            append("${tel.keptNotes}/${tel.totalSourceNotes} notes kept")
            if (tel.gmBusChannelCount > 0) append(" · +${tel.gmBusChannelCount} GM Bus ch")
            if (tel.droppedNotes > 0) append(" · ${tel.droppedNotes} dropped (>4v cap)")
            if (preview.songChain.isNotEmpty()) append(" · ${preview.songChain.size} chain slots")
            if (tel.overflowTruncatedSteps > 0) append(" · ${tel.overflowTruncatedSteps} overflow steps")
        }
        Text(
            notesLine,
            style = ui(11, 500, if (tel.droppedNotes > 0 || tel.overflowTruncatedSteps > 0) Palette.orange else Palette.sheetMuted),
        )
    }
}

@Composable
private fun ExportedFileCard(
    fileName: String,
    bytes: ByteArray,
    meta: com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply.MidiFileExportMeta?,
    canSaveToDataFolder: Boolean,
    onSaveAs: () -> Unit,
    onShare: () -> Unit,
    onSaveDataFolder: () -> Unit,
) {
    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.sheetSurface)
            .padding(14.dp)
            .testTag("midi-exported-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(fileName, style = ui(15, 700))
        val detail = if (meta != null) {
            "${bytes.size} bytes · ${meta.tracks} tracks · ${meta.bars} bars · CRC ${meta.crc32.toString(16).uppercase()}"
        } else {
            "${bytes.size} bytes"
        }
        Text(detail, style = ui(12, 500, Palette.sheetMuted2).copy(fontFamily = FontFamily.Monospace))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                SheetButton("Save .mid File…", accent = true, tag = "midi-export-save-btn", action = onSaveAs)
            }
            Box(Modifier.weight(1f)) {
                SheetButton("Share .mid…", tag = "midi-export-share-btn", action = onShare)
            }
        }
        if (canSaveToDataFolder) {
            SheetButton(
                title = "Save to Firmware /data/midi/",
                tag = "midi-export-datafolder-btn",
                action = onSaveDataFolder,
            )
        }
    }
}

@Composable
private fun RoleBadge(role: MidiRole) {
    val (label, color) = when (role) {
        MidiRole.DRUM -> "DRUM" to Palette.orange
        MidiRole.BASS -> "BASS" to Palette.sheetAccent
        MidiRole.LEAD -> "LEAD" to Palette.linkedDot
        MidiRole.CHORDS_PAD -> "CHORDS" to Palette.sheetText
        MidiRole.ARP_FX -> "ARP" to Palette.sheetMuted2
        MidiRole.EMPTY -> "EMPTY" to Palette.sheetMuted
    }
    BadgePill(label, Palette.sheetRaised, color)
}

@Composable
private fun BadgePill(text: String, bg: Color, fg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, Palette.sheetBorder.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = ui(11, 700, fg), maxLines = 1)
    }
}
