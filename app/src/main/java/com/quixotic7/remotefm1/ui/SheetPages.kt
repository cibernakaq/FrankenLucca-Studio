// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 App/MainScreen.swift (the sheet's pages), RFMKit UI/FirmwareTiles.swift
// (FirmwareInfoCard, FirmwareTileGrid), UI/AboutFirmware.swift, Faceplate/StatesList.swift, Faceplate/SafetyCopies.swift
// The pull-down sheet's pages, in iOS's order and wording: Controls (the firmware's data rows, Sound source, View,
// Theme, then Firmware, MIDI & audio, Settings), Firmware (its card, This firmware, the data rows, the built-in tiles,
// Imported, Get firmware / Add firmware), About this firmware, States, Safety copies, MIDI & audio (and its Audio
// output page), Settings. iOS has no dialog in the sheet: About is a page here, questions are asked in the row.
package com.quixotic7.remotefm1.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.AudioInput
import com.quixotic7.remotefm1.AudioRoute
import com.quixotic7.remotefm1.AudioState
import com.quixotic7.remotefm1.BuildConfig
import com.quixotic7.remotefm1.Mode
import com.quixotic7.remotefm1.firmware.BenchmarkReport
import com.quixotic7.remotefm1.firmware.BenchmarkStage
import com.quixotic7.remotefm1.firmware.FirmwareCenter
import com.quixotic7.remotefm1.firmware.TabletStressRunner
import com.quixotic7.remotefm1.midi.MidiControllerProfile
import com.quixotic7.remotefm1.midi.MidiControllerRegistry
import com.quixotic7.remotefm1.midi.MidiSettings
import com.quixotic7.remotefm1.midi.TouchMode
import com.quixotic7.remotefm1.midi.VelocityCurve
import com.quixotic7.remotefm1.ui.faceplate.AudioToMidiSheetPage
import com.quixotic7.remotefm1.ui.faceplate.DisplayScale
import com.quixotic7.remotefm1.ui.faceplate.AudioToMidiSheetPage
import com.quixotic7.remotefm1.ui.faceplate.DisplayScaleStore
import com.quixotic7.remotefm1.ui.faceplate.DisplayTone
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePrefs
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePreset
import com.quixotic7.remotefm1.ui.faceplate.DisplayToneStore
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.KeybedTheme
import com.quixotic7.remotefm1.ui.faceplate.KeybedThemeStore
import com.quixotic7.remotefm1.ui.faceplate.KeybedZoomPrefs
import com.quixotic7.remotefm1.ui.faceplate.KnobPrecision
import com.quixotic7.remotefm1.ui.faceplate.SoundLabPanel
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.commitV090Config
import com.quixotic7.remotefm1.ui.faceplate.displayTonePresetToV090
import com.quixotic7.remotefm1.ui.faceplate.stageVocoderAudioUri
import kotlinx.coroutines.launch
import com.quixotic7.remotefm1.ui.sheet.FirmwareEntry
import com.quixotic7.remotefm1.ui.sheet.FirmwareThumb
import com.quixotic7.remotefm1.ui.sheet.Glyph
import com.quixotic7.remotefm1.ui.sheet.SafetyItem
import com.quixotic7.remotefm1.ui.sheet.SheetAsk
import com.quixotic7.remotefm1.ui.sheet.SheetButton
import com.quixotic7.remotefm1.ui.sheet.SheetHeader
import com.quixotic7.remotefm1.ui.sheet.SheetList
import com.quixotic7.remotefm1.ui.sheet.SheetNote
import com.quixotic7.remotefm1.ui.sheet.SheetPage
import com.quixotic7.remotefm1.ui.sheet.SheetRow
import com.quixotic7.remotefm1.ui.sheet.SheetSectionTitle
import com.quixotic7.remotefm1.ui.sheet.SheetStepper
import com.quixotic7.remotefm1.ui.sheet.SheetToggle
import com.quixotic7.remotefm1.ui.sheet.StateItem
import com.quixotic7.remotefm1.ui.sheet.ThemeSwatches
import com.quixotic7.remotefm1.ui.sheet.divider
import com.quixotic7.remotefm1.ui.sheet.ui
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.color
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** the sheet's content: its main page or a sub-page */
@Composable
fun SheetContent(a: AppUi, onOpenStressBenchmark: (() -> Unit)? = null) {
    AnimatedContent(a.page, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "sheetpage") { p ->
        Box(Modifier.fillMaxSize()) {
            when (p) {
                null -> MainSheet(a)
                SheetPageId.FIRMWARE -> FirmwarePage(a)
                SheetPageId.ABOUT -> AboutPage(a)
                SheetPageId.STATES -> StatesPage(a)
                SheetPageId.SAFETY -> SafetyPage(a)
                SheetPageId.GET_FIRMWARE -> a.firmware.getFirmwarePage?.invoke { a.page = SheetPageId.FIRMWARE }
                    ?: LaterPage("Get firmware", "Firmware Configuration", "The list of firmware to download comes with the firmware milestone (A4).") { a.page = SheetPageId.FIRMWARE }
                SheetPageId.MIDI -> MidiAudioPage(a)
                SheetPageId.AUDIO_OUTPUT -> AudioOutputPage(a)
                SheetPageId.MIDI_INPUT -> MidiInputPage(a)
                SheetPageId.KEY_CHANNEL -> KeyChannelPage(a)
                SheetPageId.MIDI_MODE -> MidiModePage(a)
                SheetPageId.TRANSFER -> TransferPage(a)
                SheetPageId.SOUND_LAB -> SoundLabSheetPage(a)
                SheetPageId.MIDI_FILES -> MidiFileSheetPage(a)
                SheetPageId.AUDIO_TO_MIDI -> AudioToMidiSheetPage(a)
                SheetPageId.SETTINGS -> SettingsPage(a, onOpenStressBenchmark)
                SheetPageId.INSTALL -> a.fm1.installPage?.invoke { a.page = SheetPageId.SETTINGS }
                    ?: LaterPage("Install RemoteFM1", "Settings", "Installing RemoteFM1 on the FM-1 comes with milestone A7.") { a.page = SheetPageId.SETTINGS }
                SheetPageId.CART -> a.fm1.cartPage?.invoke { a.page = if (a.cartBackTitle == "Firmware") SheetPageId.FIRMWARE else SheetPageId.SETTINGS }
                    ?: LaterPage("Send a DX7 cartridge", "Settings", "Sending cartridges comes with milestone A7.") { a.page = SheetPageId.SETTINGS }
            }
        }
    }
}

@Composable
private fun LaterPage(title: String, back: String, note: String, go: () -> Unit) {
    SheetPage(title, back, go) { SheetNote(note) }
}

private fun date(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

// ---------------------------------------------------------------- Controls (the main page)

@Composable
private fun MainSheet(a: AppUi) {
    val m = a.model
    Column(Modifier.fillMaxSize()) {
        SheetHeader("Controls") { a.closeSheet() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            SheetSectionTitle("Performance & Routing", top = 16)
            SheetList {
                val catalogCount = a.model.presetCatalog.presets.collectAsState().value.size
                val engineCount = a.model.presetCatalog.engines.collectAsState().value.size.takeIf { it > 0 }
                    ?: com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES.size
                SheetRow("Preset & Surge Browser", value = "$catalogCount presets · $engineCount engines · .fxp", tag = "row-preset-browser") {
                    a.ui.presetBrowserPackExpanded = false
                    a.ui.presetBrowserOpen = true
                    a.closeSheet()
                }
                SheetRow("MIDI Files (.mid)", value = "Import / Export", tag = "row-midi-files") {
                    a.midiFileBack = null
                    a.page = SheetPageId.MIDI_FILES
                }
                SheetRow("Audio to MIDI", value = "pYIN · Basic Pitch AI", tag = "row-audio-to-midi") {
                    a.page = SheetPageId.AUDIO_TO_MIDI
                }
                SheetRow("Audio output", value = AudioRoute.kindTitle(m.pickable, m.outputPick), divider = false, tag = "row-output-main") {
                    a.page = SheetPageId.AUDIO_OUTPUT
                }
            }
            SheetSectionTitle("Display")
            SheetList {
                SheetRow("Display tone", value = a.ui.displayTone.displayLabel, divider = false, tag = "row-display-tone") {
                    a.page = SheetPageId.SETTINGS
                }
            }
            SheetSectionTitle("Theme")
            ThemeSwatches(a.themes) { a.ui.editorOpen = true }
            SheetSectionTitle("Configuration", top = 18)
            SheetList {
                SheetRow(
                    "Firmware Configuration",
                    value = a.current?.let { "${it.name} ${it.version}" } ?: "FrankenLucca",
                    badge = 0,
                    tag = "row-firmware",
                ) { a.page = SheetPageId.FIRMWARE }
                SheetRow("MIDI & audio", tag = "row-midi") { a.page = SheetPageId.MIDI }
                SheetRow("Settings", divider = false, tag = "row-settings") { a.page = SheetPageId.SETTINGS }
            }
            if (m.message.isNotEmpty()) SheetNote(m.message, Palette.orange)
            val ctx = LocalContext.current
            val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
            val supportNowMs = remember { System.currentTimeMillis() }
            LaunchedEffect(prefs) { SupportPrefsStore.ensureLoaded(prefs, supportNowMs) }
            MainSheetSupportBanner(prefs = prefs, nowEpochMs = supportNowMs)
        }
    }
}

/** the running firmware's data: Save state…, States, Safety copies, Back up everything, Reset firmware… */
@Composable
private fun DataRows(a: AppUi, from: SheetPageId?) {
    val none = a.current == null
    val d = a.data
    var asking by remember { mutableStateOf(false) }
    SheetList {
        SheetRow("Save state…", chevron = false, enabled = !none, tag = "row-savestate") { a.openData(SheetPageId.STATES, from, saving = true) }
        SheetRow("States", value = "${d.states.size}", enabled = !none, tag = "row-states") { a.openData(SheetPageId.STATES, from) }
        SheetRow("Safety copies", value = "${d.safetyCopies.size}", enabled = !none, tag = "row-safety") { a.openData(SheetPageId.SAFETY, from) }
        SheetRow(if (d.backingUp) "Backing up…" else "Back up everything", chevron = false, tag = "row-backup") { if (!d.backingUp) d.backUp() }
        d.shareBackup?.let { SheetRow("Share the backup…", chevron = false, action = it) }
        if (asking) {
            SheetAsk("Start ${a.current?.name ?: "the firmware"} with a clean memory? A copy of the current one is kept.", "Reset",
                     cancel = { asking = false }, confirm = { asking = false; d.reset() })
        } else {
            SheetRow("Reset firmware…", divider = false, chevron = false, enabled = !none, tag = "row-reset") { asking = true }
        }
    }
    if (d.backupNote.isNotEmpty()) SheetNote(d.backupNote)
}

// ---------------------------------------------------------------- Firmware

@Composable
private fun FirmwarePage(a: AppUi) {
    val m = a.model
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val vocoderAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { stageVocoderAudioUri(ctx, uri, a.ui, a.feed) }
        }
    }
    val all = a.firmware.entries
    val c = a.current
    SheetPage("Firmware Configuration", back = { a.page = null }) {
        androidx.compose.runtime.SideEffect { Recompositions.firmwarePage++ }
        if (c != null) {
            FirmwareInfoCard(a, c)
            SheetNote("${c.version}${if (c.imported) " · imported" else ""}${if (a.running) " · running" else ""}")
            PerfNote(a)                                         // (E: PerfGuard, a firmware too heavy here)
        }
        SheetSectionTitle("Workstation & Panel", top = 12)
        SheetList {
            SheetRow("Sound Lab", value = "MANUAL · Q1–Q4 · Scenes · DSP · AI", tag = "row-sound-lab") {
                a.page = SheetPageId.SOUND_LAB
            }
            SheetToggle("Firmware's button names", a.buttonNames, divider = false, tag = "toggle-names") { a.useButtonNames(it) }
        }
        if (c != null) {
            AudioInputSection(a, c)                             // (E: ain1, iOS c47ac4f)
            SheetList(Modifier.padding(top = 10.dp)) {
                SheetRow(
                    "Vocoder Modulator (AUD FILE)",
                    value = a.ui.vocoderDeck.fileName.ifBlank { "Pick WAV / MP3 / FLAC / OGG" },
                    divider = false,
                    tag = "row-firmware-vocoder-aud-file",
                ) {
                    vocoderAudioPicker.launch(arrayOf("audio/*", "audio/wav", "audio/x-wav", "audio/mpeg", "audio/flac", "audio/ogg"))
                }
            }
        }
        SheetSectionTitle("This firmware", top = 12)
        SheetList {
            // (G, iOS f47cdd4 + dc771c8) the firmware's own web editor (the catalog's link, else the author's page the
            // app knows); RemoteFM1's is its cartridge page; the screen reader for the firmwares that speak to it
            val details = m.fw.store.details
            if (c != null && com.quixotic7.remotefm1.managers.ManagerList.editor(c.firmwareId, details) != null) {
                SheetRow("Open its editor", value = "presets, backups", tag = "row-editor") { a.overlay = Overlay.MANAGER }
            } else if (c?.firmwareId == com.quixotic7.remotefm1.cart.CoreCartTransport.FIRMWARE_ID) {
                SheetRow("Open its editor", value = "DX7 cartridges", tag = "row-editor") {
                    a.cartBackTitle = "Firmware"; a.page = SheetPageId.CART
                }
            }
            if (c != null && com.quixotic7.remotefm1.managers.ManagerList.hasReader(c.firmwareId)) {
                SheetRow("Screen reader", value = "reads the screen out", tag = "row-reader") { a.overlay = Overlay.READER }
            }
            SheetRow("About this firmware", enabled = c != null, tag = "row-about") { a.page = SheetPageId.ABOUT }
            SheetRow("Restart the firmware", divider = false, chevron = false, enabled = c != null, tag = "row-restart") { m.restartFirmware() }
        }
        SheetSectionTitle("States, Backups & Reset", top = 12)
        DataRows(a, from = SheetPageId.FIRMWARE)
        // (a Fantasy CFW that reads files) its RemoteFM1 folder
        c?.let { a.firmware.fantasy(it) }?.takeIf { it.virtual && it.usesFolder }?.let { FantasyFolderSection(a, it) }
        // Native ARM64 bundle: companion Data Packs load from Documents/felucca_unleashed/
        SheetSectionTitle("Companion Data Packs")
        val packStatus = a.model.dataPackInstaller.status()
        val packPresets by a.model.presetCatalog.presets.collectAsState()
        SheetList {
            SheetRow(
                "Surge XT Data & Expansion",
                value = if (packStatus.fullExpansionInstalled) {
                    "Full Expansion Ready (${packPresets.size} presets)"
                } else {
                    "Base 641 Ready · Tap to Expand (29 MB)"
                },
                divider = false,
                tag = "row-surge-pack",
            ) {
                a.ui.presetBrowserPackExpanded = true
                a.ui.presetBrowserOpen = true
                a.closeSheet()
            }
        }
        SheetNote(
            "FrankenLucca Studio ${BuildConfig.VERSION_NAME} runs the native ARM64 multi-core float32 Wave 3 engine directly. " +
                "Companion packs (felucca_unleashed-surge_data_pack.zip and felucca_unleashed-soundfont_pack.zip) " +
                "and .mid files load automatically from Documents/felucca_unleashed/."
        )
        if (all.isEmpty()) {
            SheetNote("Native core library was not detected in this build.")
        } else if (m.mode != Mode.CORE) {
            SheetNote("The test pattern is on (Settings · Diagnostics): the keys play nothing.")
            Box(Modifier.padding(top = 8.dp)) { SheetButton("Run the firmware") { m.useMode(Mode.CORE) } }
        }
        if (m.message.isNotEmpty()) SheetNote(m.message, Palette.orange)
    }
}

/** the running firmware's card at the top of the Firmware page */
@Composable
private fun FirmwareInfoCard(a: AppUi, e: FirmwareEntry) {
    val info = a.firmware.card(e)
    var more by remember(e.id) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.sheetSurface)
        .padding(14.dp).testTag("firmware-card"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FirmwareThumb(a.firmware.thumbnail(e.firmwareId), e.firmwareId, info.name, 12,
                          Modifier.size(92.dp).border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp)))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(info.name, style = TextStyle(fontFamily = com.quixotic7.remotefm1.ui.theme.RfmFonts.title,
                                                  fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Palette.sheetText), maxLines = 2)
                Text(listOf(info.version, if (a.running) "running" else "").filter { it.isNotEmpty() }.joinToString(" · "),
                     style = ui(13, 600, Palette.sheetAccent))
                if (info.fantasy) FantasyBadge(Modifier.padding(vertical = 2.dp))
                if (info.author.isNotEmpty()) Text("by ${info.author}", style = ui(13, 500, Palette.sheetMuted2), maxLines = 2)
                if (info.tag.isNotEmpty()) Text(info.tag, Modifier.padding(top = 3.dp), style = ui(13, 600), maxLines = 3)
            }
        }
        if (info.about.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(info.about, style = ui(13, 400, Palette.sheetMuted), maxLines = if (more) Int.MAX_VALUE else 3,
                     overflow = TextOverflow.Ellipsis)
                if (info.about.length > 140) Text(if (more) "Less" else "More", Modifier.clickable { more = !more },
                                                  style = ui(13, 700, Palette.sheetAccent))
            }
        }
        info.source?.let { u ->
            Row(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(50)).background(Palette.sheetAccent)
                .clickable { runCatching { uri.openUri(u) } }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph("code", Palette.sheetBackground, 14)
                Text(if ("github" in u) "View source on GitHub" else "View source", Modifier.weight(1f),
                     style = ui(15, 700, Palette.sheetBackground))
                Glyph("up-right", Palette.sheetBackground, 13)
            }
        }
    }
}

/** the firmware list as a grid of boxes (a tap switches; a long press offers an imported one's Delete inline) */
@Composable
private fun FirmwareTileGrid(a: AppUi, cores: List<FirmwareEntry>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = maxOf(1, ((maxWidth.value + 10) / (110 + 10)).toInt()).coerceAtMost(6)
        val tw = (maxWidth.value - (cols - 1) * 10) / cols
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (row in cores.chunked(cols)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in row) FirmwareTile(a, c, tw)
                }
            }
        }
    }
}

@Composable
private fun FirmwareTile(a: AppUi, c: FirmwareEntry, w: Float) {
    val on = c.id == a.model.selected
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.width(w.dp).clip(shape).background(if (on) Palette.sheetRaised else Palette.sheetSurface)
        .clickable { a.model.select(c.id) }.testTag("tile-fw-${c.id}").padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            FirmwareThumb(a.firmware.thumbnail(c.firmwareId), c.firmwareId, c.name, 14,
                          Modifier.fillMaxWidth().border(if (on) 2.5.dp else 1.dp, if (on) Palette.sheetAccent else Palette.sheetBorder,
                                                         RoundedCornerShape(14.dp)))
            if (on) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(RoundedCornerShape(50))
                .background(Palette.sheetAccent), contentAlignment = Alignment.Center) { Glyph("check", Palette.sheetBackground, 11) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(c.name, style = ui(13, 700, if (on) Palette.sheetAccent else Palette.sheetText), maxLines = 1)
            Text(c.version, style = ui(11, 500, Palette.sheetMuted2), maxLines = 1)
        }
    }
}

/** About this firmware (a page: no dialogs in the sheet) */
@Composable
private fun AboutPage(a: AppUi) {
    val c = a.current
    SheetPage("About this firmware", "Firmware", back = { a.page = SheetPageId.FIRMWARE }) {
        if (c == null) return@SheetPage
        val (rows, text) = a.firmware.about(c)
        SheetSectionTitle("${c.name} ${c.version}", top = 12)
        if (a.firmware.fantasy(c)?.virtual == true) Box(Modifier.padding(bottom = 10.dp)) { FantasyBadge() }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.sheetSurface).padding(16.dp),
               verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for ((k, v) in rows) Row {
                Text(k, Modifier.width(96.dp), style = ui(12, 500, Palette.sheetMuted).copy(fontFamily = FontFamily.Monospace))
                Text(v, style = ui(12, 500).copy(fontFamily = FontFamily.Monospace))
            }
        }
        SheetSectionTitle("FrankenLucca Studio")
        SheetNote(text)
        a.firmware.delete(c)?.let { del -> Box(Modifier.padding(top = 12.dp)) { SheetButton("Delete ${c.name} ${c.version}") { del(); a.page = SheetPageId.FIRMWARE } } }
    }
}

// ---------------------------------------------------------------- States, Safety copies

private val SheetPageId?.backTitle get() = if (this == null) "Controls" else "Firmware Configuration"

@Composable
private fun StatesPage(a: AppUi) {
    val c = a.current
    val d = a.data
    SheetPage("States", a.dataBack.backTitle, back = { a.page = a.dataBack }) {
        SheetSectionTitle(c?.let { "${it.name} ${it.version}" } ?: "Firmware", top = 12)
        StatesList(a, c?.name ?: "", d.states)
        SheetNote("A state is the firmware's memory (its patches, banks, sequences) with MASTER, the octave and the keys' " +
                  "touch, under a name. A state saved here opens in FrankenLucca Studio or RemoteFM1 on an iPhone or iPad, and the other way. " +
                  "Loading keeps a safety copy of the current memory first. Share… sends one as a .rfm1state file.")
        SheetList(Modifier.padding(top = 12.dp)) {
            SheetRow("Safety copies", value = "${d.safetyCopies.size}", divider = false) { a.page = SheetPageId.SAFETY; a.saveOpen = false }
        }
        if (d.message.isNotEmpty()) SheetNote(d.message)
    }
}

/** Save as… (a name, "<Firmware> <date>" to start with), the states newest first, Load asked again inline, and per
 *  state Rename, Share… and Delete (asked again) */
@Composable
private fun StatesList(a: AppUi, firmware: String, states: List<StateItem>) {
    val d = a.data
    var saving by remember { mutableStateOf(a.saveOpen) }
    var saveName by remember { mutableStateOf(if (a.saveOpen) d.defaultName(firmware) else "") }
    var ask by remember { mutableStateOf<String?>(null) }           // "load:<id>" / "delete:<id>"
    var editing by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    SheetList {
        if (saving) {
            NameField(saveName, { saveName = it }, "Save", cancel = { saving = false }) { saving = false; d.saveState(saveName) }
        } else {
            SheetRow("Save as…", divider = false, chevron = false, tag = "row-saveas") { saveName = d.defaultName(firmware); saving = true }
        }
    }
    if (states.isEmpty()) {
        SheetNote("No states of $firmware yet. Save as… keeps the firmware's memory under a name.")
        return
    }
    SheetList(Modifier.padding(top = 12.dp)) {
        states.forEachIndexed { i, s ->
            val div = i < states.size - 1
            Box(Modifier.divider(div)) {
                when {
                    ask == "load:${s.id}" -> Column {
                        SheetAsk(s.loadQuestion.ifEmpty { "Load \"${s.name}\"? A safety copy of the current memory is kept first." },
                                 s.loadAction.ifEmpty { if (s.note.isEmpty()) "Load" else "Load anyway" }, { ask = null }) { ask = null; d.loadState(s) }
                        // (F, iOS 9494ebe) a newer version's state: its own version, here or from GitHub
                        s.otherVersion?.let { t ->
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp), horizontalArrangement = Arrangement.End) {
                                SheetButton(t, accent = true, tag = "load-other") { ask = null; d.loadOtherVersion(s) }
                            }
                        }
                    }
                    ask == "delete:${s.id}" -> SheetAsk("Delete \"${s.name}\" from the library?", "Delete", { ask = null }) {
                        ask = null; editing = null; d.deleteState(s)
                    }
                    editing == s.id -> Column {
                        NameField(editName, { editName = it }, "Rename", cancel = { editing = null }) { editing = null; d.renameState(s, editName) }
                        Row(Modifier.fillMaxWidth()) {
                            d.shareState?.let { sh ->
                                Text("Share…", Modifier.height(40.dp).clickable { sh(s) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                     style = ui(14, 700, Palette.sheetAccent))
                            }
                            Spacer(Modifier.weight(1f))
                            Text("Delete…", Modifier.height(40.dp).clickable { ask = "delete:${s.id}" }.padding(horizontal = 16.dp, vertical = 10.dp),
                                 style = ui(14, 700, Palette.red))
                        }
                    }
                    else -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(s.name, style = ui(15, 600), maxLines = 1)
                            Text(listOf(date(s.date), s.version, s.note).filter { it.isNotEmpty() }.joinToString(" · "),
                                 style = ui(12, 500, if (s.note.isEmpty()) Palette.sheetMuted2 else Palette.orange), maxLines = 1)
                        }
                        Text("…", Modifier.size(40.dp, 44.dp).clickable { editName = s.name; editing = s.id; ask = null }.padding(top = 8.dp),
                             style = ui(18, 700, Palette.sheetMuted))
                        Text("Load", Modifier.height(44.dp).clickable { ask = "load:${s.id}"; editing = null }.padding(horizontal = 6.dp, vertical = 12.dp),
                             style = ui(14, 700, Palette.sheetAccent))
                    }
                }
            }
        }
    }
}

@Composable
private fun NameField(text: String, set: (String) -> Unit, action: String, cancel: () -> Unit, confirm: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(text, set, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Palette.sheetRaised)
            .padding(horizontal = 10.dp, vertical = 10.dp).testTag("name-field"),
                       textStyle = ui(15, 600), singleLine = true, cursorBrush = SolidColor(Palette.sheetAccent),
                       keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { confirm() }))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SheetButton("Cancel", action = cancel)
            SheetButton(action, accent = true, enabled = text.isNotBlank(), tag = "name-confirm", action = confirm)
        }
    }
}

@Composable
private fun SafetyPage(a: AppUi) {
    val d = a.data
    var asking by remember { mutableStateOf<String?>(null) }
    SheetPage("Safety copies", a.dataBack.backTitle, back = { a.page = a.dataBack }) {
        SheetSectionTitle(a.current?.let { "${it.name} ${it.version}" } ?: "Firmware", top = 12)
        val copies = d.safetyCopies
        if (copies.isEmpty()) {
            SheetNote("No safety copies yet: one is kept before an update, a delete, a reset or a restore, and every few " +
                      "minutes while the memory changes.")
        } else {
            SheetList {
                copies.forEachIndexed { i, s: SafetyItem ->
                    Box(Modifier.divider(i < copies.size - 1)) {
                        if (asking == s.id) {
                            SheetAsk("Restore the copy of ${date(s.date)}? A copy of the current memory is kept first.", "Restore",
                                     { asking = null }) { asking = null; d.restore(s) }
                        } else Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
                                   verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(date(s.date), style = ui(15, 600), maxLines = 1)
                                Text(s.reason + if (s.version.isEmpty()) "" else " · ${s.version}", style = ui(12, 500, Palette.sheetMuted2), maxLines = 1)
                            }
                            Text("Restore", Modifier.height(44.dp).clickable { asking = s.id }.padding(horizontal = 6.dp, vertical = 12.dp),
                                 style = ui(14, 700, Palette.sheetAccent))
                        }
                    }
                }
            }
        }
        SheetNote("A copy of the firmware's memory is kept before an update, a delete, a reset or a restore, and while you " +
                  "play: the last 10 saves and one a day for a week. Restore puts a copy back (the current memory is kept " +
                  "as a copy first).")
        if (d.message.isNotEmpty()) SheetNote(d.message)
    }
}

// ---------------------------------------------------------------- MIDI & audio

@Composable
private fun MidiAudioPage(a: AppUi) {
    val m = a.model
    val midi = m.midi
    val ms = midi.settings
    val scroll = rememberScrollState()
    var knobsAt by remember { mutableStateOf(-1) }
    // (screenshots: -sheetscroll knobs)
    LaunchedEffect(knobsAt) {
        val to = when (a.launch.sheetScroll) { "knobs" -> knobsAt; else -> -1 }
        if (to >= 0) scroll.scrollTo(to)
    }
    SheetPage("MIDI & audio", back = { a.page = null }, scroll = scroll) {
        val ain = m.audioIn
        val fid = m.current?.firmwareID ?: "frankenlucca"
        var micUiTick by remember { mutableStateOf(0) }
        var micPreset by remember { mutableStateOf(ain.inputPreset()) }
        var micGain by remember { mutableStateOf(ain.micGain()) }
        var micPermNote by remember { mutableStateOf("") }
        val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                micPermNote = ""
                m.setVocoderMic(true)
            } else {
                micPermNote = "Allow Microphone access in Android Settings › Apps › FrankenLucca Studio › Permissions."
            }
            micUiTick++
        }
        micUiTick

        SheetSectionTitle("Audio", top = 12)
        SheetList {
            SheetToggle("Sound", m.soundOn, tag = "toggle-sound") { m.setSound(it) }
            SheetRow("Audio output", value = AudioRoute.kindTitle(m.pickable, m.outputPick), tag = "row-output") {
                a.page = SheetPageId.AUDIO_OUTPUT
            }
            SheetSegmented(
                "Audio driver",
                listOf("Exclusive", "Shared"),
                if (ms.audioSharingExclusive) 0 else 1,
                tag = "audio-sharing",
            ) { idx ->
                midi.update(ms.copy(audioSharingExclusive = idx == 0))
            }
            SheetStepper(
                "Audio Buffer (Latency vs Stability)",
                ms.audioBufferBursts,
                2..6,
                text = { "$it bursts (~${it * 4} ms)" },
                divider = false,
            ) { bursts ->
                midi.update(ms.copy(audioBufferBursts = bursts))
            }
        }
        LiveAudioLines(m)
        SheetNote("Exclusive opens direct AAudio MMAP for lowest jitter (recommended). Audio Buffer controls latency vs stability (~8 ms at 2 bursts up to ~24 ms at 6 bursts); raise to 3–6 on older tablets to eliminate clicks. Switch to Shared if another app shares audio.")

        SheetSectionTitle("Microphone (Vocoder input)")
        val micEnabled = ain.isOn(fid) && ain.granted
        val ports = remember(micEnabled, micUiTick) { ain.ports() }
        SheetList {
            SheetToggle("Enable Vocoder microphone", micEnabled, tag = "toggle-vocoder-mic-setting") { want ->
                if (want && !ain.granted) {
                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    m.setVocoderMic(want)
                    a.ui.vocoderDeck = a.ui.vocoderDeck.copy(micActive = want && ain.granted)
                    a.feed.sysexToFirmware(WorkstationSysEx.vocoderMicToggle(a.ui.activePart, want && ain.granted))
                    micUiTick++
                }
            }
            if (ports.isNotEmpty()) {
                val nowPort = ain.portInUse
                ports.forEachIndexed { idx, p ->
                    SheetRow(
                        p.name,
                        chevron = false,
                        check = p.id == nowPort || (nowPort == 0 && idx == 0),
                        tag = "mic-port-${p.id}",
                    ) {
                        ain.set(fid, true, p.id)
                        m.audioInChanged()
                        micUiTick++
                    }
                }
            } else {
                SheetRow("Input device", value = "System default mic", chevron = false) {}
            }
            SheetSegmented(
                "Input preset",
                AudioInput.MicPreset.entries.map { it.label },
                AudioInput.MicPreset.entries.indexOf(micPreset).coerceAtLeast(0),
                tag = "mic-preset",
            ) { idx ->
                val p = AudioInput.MicPreset.entries[idx]
                micPreset = p
                ain.setInputPreset(p)
                m.audioInChanged()
                micUiTick++
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Input preamp gain", style = ui(15, 600))
                    Text(String.format("%.1f×", micGain), style = ui(13, 700, Palette.sheetAccent), modifier = Modifier.testTag("mic-gain-val"))
                }
                Slider(
                    value = micGain,
                    onValueChange = { v ->
                        micGain = v
                        ain.setMicGain(v)
                    },
                    valueRange = AudioInput.MIN_GAIN..AudioInput.MAX_GAIN,
                    modifier = Modifier.fillMaxWidth().testTag("slider-mic-gain"),
                    colors = SliderDefaults.colors(
                        thumbColor = Palette.sheetAccent,
                        activeTrackColor = Palette.sheetAccent,
                        inactiveTrackColor = Palette.sheetRaised,
                    ),
                )
                Live {
                    val lvl = ain.peak.coerceIn(0f, 1f)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Mic level", style = ui(12, 500, Palette.sheetMuted2))
                        Canvas(Modifier.weight(1f).height(8.dp).testTag("mic-level-meter")) {
                            val cr = CornerRadius(4f * density)
                            drawRoundRect(Palette.sheetRaised, Offset.Zero, size, cr)
                            if (lvl > 0.01f) {
                                val col = if (lvl >= 0.92f) Palette.recGlyph else if (lvl >= 0.68f) Palette.orange else Palette.linkedDot
                                drawRoundRect(col, Offset.Zero, Size(size.width * lvl, size.height), cr)
                            }
                        }
                        Text("${(lvl * 100f).roundToInt()}%", style = ui(12, 600, Palette.sheetMuted))
                    }
                }
            }
        }
        val micWhy = micPermNote.ifEmpty { ain.problem }
        if (micWhy.isNotEmpty()) SheetNote(micWhy, Palette.orange)
        SheetNote("Use Mic or Voice for built-in tablet MEMS microphones (with mono auto-fallback), or Unproc for external USB audio interfaces. Raise Input preamp gain if the 20-band Vocoder bars respond weakly.")

        SheetSectionTitle("Performance")
        SheetList {
            SheetToggle("Live Concert Mode", ms.liveConcertMode, divider = false, tag = "toggle-concert-mode") { on ->
                midi.update(ms.copy(liveConcertMode = on))
            }
        }
        SheetNote("Keeps the screen awake, locks sustained CPU performance scheduling, requests exclusive AudioFocus, and tightens ADPF render-ahead headroom while preserving Android UI & USB MIDI responsiveness.")

        SheetSectionTitle("MIDI")
        SheetList {
            SheetRow("MIDI input", value = midiInputValue(midi.input), tag = "row-midiinput") { a.page = SheetPageId.MIDI_INPUT }
            KeyChannelRows(ms.keyChannel, ms.keyNotesToFirmware, { midi.update(ms.copy(keyNotesToFirmware = it)) }) {
                a.page = SheetPageId.KEY_CHANNEL
            }
            SheetStepper("Transpose", ms.transpose, -2..2, text = { if (it == 0) "0" else "${if (it > 0) "+" else "−"}${kotlin.math.abs(it)} oct" }) {
                midi.update(ms.copy(transpose = it))
            }
            SheetSegmented(
                "Velocity curve",
                VelocityCurve.entries.map { it.label },
                VelocityCurve.entries.indexOf(ms.velocityCurve).coerceAtLeast(0),
                tag = "midi-velcurve",
            ) { idx ->
                midi.update(ms.copy(velocityCurve = VelocityCurve.entries[idx]))
            }
            SheetToggle("MPE mode (Lower Zone)", ms.mpeEnabled, tag = "toggle-mpe") { on ->
                val nextSemi = if (on && ms.pitchBendSemitones < 24) 48 else ms.pitchBendSemitones
                midi.update(ms.copy(mpeEnabled = on, pitchBendSemitones = nextSemi))
            }
            SheetSegmented(
                "Pitch bend",
                MidiSettings.PITCH_BEND_OPTIONS.map { "±$it" },
                MidiSettings.PITCH_BEND_OPTIONS.indexOf(ms.pitchBendSemitones).let { if (it >= 0) it else 0 },
                tag = "midi-pitchbend",
            ) { idx ->
                midi.update(ms.copy(pitchBendSemitones = MidiSettings.PITCH_BEND_OPTIONS[idx]))
            }
            SheetSegmented(
                "Mod Wheel range",
                MidiSettings.MOD_WHEEL_RANGE_OPTIONS.map { "$it%" },
                MidiSettings.MOD_WHEEL_RANGE_OPTIONS.indexOf(ms.modWheelRangePct).let { if (it >= 0) it else 2 },
                tag = "midi-mwrange",
            ) { idx ->
                val pct = MidiSettings.MOD_WHEEL_RANGE_OPTIONS[idx]
                midi.update(ms.copy(modWheelRangePct = pct))
                a.feed.sysexToFirmware(WorkstationSysEx.encodeV524MwRangeSet(pct))
            }
            SheetRow("MIDI Files (.mid)", value = "Import / Export", tag = "row-midi-files-section") {
                a.midiFileBack = SheetPageId.MIDI
                a.page = SheetPageId.MIDI_FILES
            }
            SheetRow("Bluetooth MIDI devices", divider = false, tag = "row-bluetooth") { a.overlay = Overlay.BLUETOOTH }
        }
        SheetNote("Keys from MIDI: notes on that channel (or any) play the keys, transposed by octaves. Notes on other " +
                  "channels, notes outside the keys, every note when Off, and whatever the learned knobs don't take go to " +
                  "the firmware's MIDI in.")
        ConnectedControllerProfileCard(midi)
        Box(Modifier.onGloballyPositioned { knobsAt = it.positionInParent().y.toInt() }) {
            Column {
                MidiMapSection(midi.store, ms.useLearnedMap, { midi.update(ms.copy(useLearnedMap = it)) }, a.feed.names,
                               pickMode = { a.modeSource = it; a.page = SheetPageId.MIDI_MODE }, learn = { midi.startLearn(a.ui) })
            }
        }
    }
}

@Composable
private fun MidiInputPage(a: AppUi) {
    SheetPage("MIDI input", "MIDI & audio", back = { a.page = SheetPageId.MIDI }) { MidiInputList(a.model.midi.input) }
}

@Composable
private fun KeyChannelPage(a: AppUi) {
    val midi = a.model.midi
    SheetPage("Keys from MIDI", "MIDI & audio", back = { a.page = SheetPageId.MIDI }) {
        KeyChannelList(midi.settings.keyChannel) { midi.update(midi.settings.copy(keyChannel = it)) }
    }
}

@Composable
private fun MidiModePage(a: AppUi) {
    SheetPage("How it turns", "MIDI & audio", back = { a.page = SheetPageId.MIDI }) {
        MidiModeList(a.model.midi.store, a.modeSource ?: "")
    }
}

/** the outputs to choose from (Android has no system route picker: a page, a check on the chosen one) */
@Composable
private fun AudioOutputPage(a: AppUi) {
    val m = a.model
    SheetPage("Audio output", "MIDI & audio", back = { a.page = SheetPageId.MIDI }) {
        val outs = m.pickable
        val kinds = AudioRoute.kinds(outs)
        SheetList(Modifier.padding(top = 12.dp)) {
            kinds.forEachIndexed { i, k ->
                SheetRow(AudioRoute.kindTitle(outs, k), chevron = false, check = m.outputPick == k, divider = i < kinds.size - 1,
                         tag = "output-$k") {
                    if (m.outputPick == k) m.forceReopenAudio() else m.chooseOutput(k)
                }
            }
        }
        if (m.soundOn) Live { SheetNote("Playing on ${AudioRoute.name(m.outputList, m.playingOn)}.") }
        SheetSectionTitle("USB Audio", top = 14)
        SheetList {
            SheetToggle("Allow USB Audio Routing", m.usbAudio, tag = "toggle-usbaudio") { m.useUsbAudio(it) }
            SheetToggle("USB Audio Safe Mode", m.usbSafeMode, divider = false, tag = "toggle-usbsafe") { m.useUsbSafeMode(it) }
        }
        SheetNote(
            "USB headphones, USB-C DACs, and USB speakers route automatically through Android system audio. " +
                "Turn on USB Audio Safe Mode (Shared mixer, MMAP off) only if a specific USB interface crackles or stalls, or when bridging an FM-1 USB interface.",
            if (m.usbSafeMode) Palette.orange else Palette.sheetMuted,
        )
    }
}

// ---------------------------------------------------------------- Settings

@Composable
private fun SettingsPage(a: AppUi, onOpenStressBenchmark: (() -> Unit)? = null) {
    val d = a.data
    val midi = a.model.midi
    val ms = midi.settings
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
    val isTablet = a.deviceWord == "tablet"
    remember(prefs) { DisplayScaleStore.ensureLoaded(prefs) }
    remember(prefs) { DisplayToneStore.ensureLoaded(prefs) }
    remember(prefs, isTablet) { KeybedSettingsStore.ensureLoaded(prefs, isTablet = isTablet) }
    remember(prefs) { KeybedThemeStore.ensureLoaded(prefs) }
    remember(prefs) { SupportPrefsStore.ensureLoaded(prefs) }
    var confirmResetStudio by remember { mutableStateOf(false) }
    SheetPage("Settings", back = { a.page = null }) {
        BackgroundSection(a)
        SheetSectionTitle("Display")
        SheetList {
            SheetSegmented(
                "Screen scale (800×600)",
                DisplayScale.entries.map { it.label },
                DisplayScale.entries.indexOf(DisplayScaleStore.current).coerceAtLeast(0),
                divider = true,
                tag = "screen-scale",
            ) { idx ->
                DisplayScaleStore.select(prefs, DisplayScale.entries[idx])
            }
            DisplayToneControls(
                tone = DisplayToneStore.current,
                onSelectPreset = { preset ->
                    DisplayToneStore.selectPreset(prefs, preset)
                    commitV090Config(a.ui, a.feed, WorkstationSysEx.V090_CFG_LCD_TONE, displayTonePresetToV090(preset))
                },
                onSaturationChange = { DisplayToneStore.setSaturation(prefs, it) },
                onBrightnessChange = { DisplayToneStore.setBrightness(prefs, it) },
            )
        }
        SheetNote("Scales the 800×600 (4:3) display from 1× to 2× (default 1.50×). Display tone calibrates saturation, brightness, and contrast on the GPU; Soft Studio is available for comfortable dark-room viewing.")
        SheetSectionTitle("Keys")
        SheetList {
            WorkstationSurfacePickerRow(
                selected = KeybedSettingsStore.mode,
                onSelect = { KeybedSettingsStore.selectMode(prefs, it) },
            )
            KeybedZoomStepperRow(
                value = KeybedSettingsStore.visibleNaturalsPerRow,
                onChange = { KeybedSettingsStore.setZoom(prefs, it) },
            )
            KeybedThemePickerRow(
                selected = KeybedThemeStore.current,
                onSelect = { KeybedThemeStore.select(prefs, it) },
            )
            SheetToggle("Step numbers on the keys", a.ui.stepNumbers, tag = "toggle-steps") { a.useStepNumbers(it) }
            SheetToggle(
                "Always show touch strip",
                KeybedSettingsStore.alwaysShowRibbon,
                tag = "toggle-always-ribbon",
            ) {
                KeybedSettingsStore.setAlwaysShowRibbon(prefs, it)
            }
            SheetToggle("Expressive touch velocity", ms.expressiveVelocity, divider = false, tag = "toggle-expressivevel") {
                midi.update(ms.copy(expressiveVelocity = it))
                a.feed.updateExpressiveVelocity(it)
            }
        }
        SheetNote("Compact Test keeps a slim audition strip for external MIDI keyboards. 2-Row 8-Oct gives two stacked rows across C0–C8 with adjustable horizontal zoom (8–28 keys/row). 4×4 RGB Pads switches the bay to Scale/Chords, GM Drums, Arp Snapshots, or Waypoints Favs. 16-Step Skiff offers 16 illuminated sequencer step pads. Always show touch strip keeps the ribbon visible above Pads and Skiff instead of expanding them vertically. Step numbers show 1–16 on F3–G5.")
        SheetSectionTitle("Knobs")
        SheetList {
            SheetSegmented(
                "Touch mode",
                TouchMode.entries.map { it.label },
                TouchMode.entries.indexOf(a.feed.touchMode).coerceAtLeast(0),
                tag = "touchmode",
            ) { idx ->
                val mode = TouchMode.entries[idx]
                midi.update(ms.copy(touchMode = mode))
                a.feed.updateTouchMode(mode)
            }
            SheetSegmented(
                "Precision",
                KnobPrecision.entries.map { it.badge },
                KnobPrecision.entries.indexOf(a.feed.knobPrecision).coerceAtLeast(0),
                divider = false,
                tag = "precision",
            ) { idx ->
                a.feed.knobPrecision = KnobPrecision.entries[idx]
            }
        }
        SheetNote("Relative turns incrementally from the touch point. Direct tracks dial angle or fast vertical sweep. Hold a second finger on a knob for temporary Fine control.")
        SheetSectionTitle("Diagnostics")
        SheetList {
            SheetRow("Diagnostics", tag = "row-diagnostics") { a.overlay = Overlay.DIAGNOSTICS }
            SheetRow(
                "Stress Benchmark",
                value = "32-voice Oboe DSP & SysEx audit",
                tag = "row-stress-benchmark",
            ) {
                if (onOpenStressBenchmark != null) {
                    onOpenStressBenchmark()
                } else {
                    a.overlay = Overlay.DIAGNOSTICS
                }
            }
            TabletStressBenchmarkRow(a)
        }
        SheetNote("Diagnostics has the link, the core, the unit's HELLO_R, the test pattern mode, and the live Oboe Stress Benchmark.")
        SheetSectionTitle("Workspace & Storage")
        val wsCtx = LocalContext.current
        var wsLoc by remember { mutableStateOf(com.quixotic7.remotefm1.data.WorkspaceStorage.activeLocationLabel(wsCtx)) }
        val wsSafLost = com.quixotic7.remotefm1.data.WorkspaceStorage.hasSafPermissionLost(wsCtx)
        SheetList {
            SheetRow("Change workspace folder…", value = if (wsSafLost) "Re-authorize" else "Safe copy", chevron = false, tag = "row-workspace-pick", enabled = a.pickFolder != null) {
                a.pickFolder?.invoke()
                wsLoc = com.quixotic7.remotefm1.data.WorkspaceStorage.activeLocationLabel(wsCtx)
            }
            SheetRow("Use recommended default folder", divider = com.quixotic7.remotefm1.data.WorkspaceStorage.mode(wsCtx) == com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL && !com.quixotic7.remotefm1.data.WorkspaceStorage.hasAllFilesAccess(), chevron = false, tag = "row-workspace-default") {
                com.quixotic7.remotefm1.data.WorkspaceStorage.selectDefaultWorkspace(wsCtx)
                com.quixotic7.remotefm1.folder.RemoteFolderHost.refresh(wsCtx)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && !com.quixotic7.remotefm1.data.WorkspaceStorage.hasAllFilesAccess()) {
                    runCatching { wsCtx.startActivity(com.quixotic7.remotefm1.data.WorkspaceStorage.allFilesAccessIntent(wsCtx)) }
                        .onFailure { runCatching { wsCtx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
                }
                wsLoc = com.quixotic7.remotefm1.data.WorkspaceStorage.activeLocationLabel(wsCtx)
            }
            if (com.quixotic7.remotefm1.data.WorkspaceStorage.mode(wsCtx) == com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL && !com.quixotic7.remotefm1.data.WorkspaceStorage.hasAllFilesAccess()) {
                SheetRow("Grant /Documents folder access…", divider = false, chevron = true, tag = "row-workspace-allfiles") {
                    runCatching { wsCtx.startActivity(com.quixotic7.remotefm1.data.WorkspaceStorage.allFilesAccessIntent(wsCtx)) }
                        .onFailure { runCatching { wsCtx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
                }
            }
        }
        SheetNote("$wsLoc. Holds States/, Backups/, Config/, and data/ (midi, projects, patterns, presets, tunings). With file access enabled, default is /sdcard/Documents/FrankenLuccaWorkspace; otherwise falls back to app-private Android/data/. Switching copies files safely without deleting the source.")
        SheetSectionTitle("Your data")
        SheetList {
            SheetRow(if (d.backingUp) "Backing up…" else "Back up everything", chevron = false) { if (!d.backingUp) d.backUp() }
            d.shareBackup?.let { SheetRow("Share the backup…", chevron = false, action = it) }
            SheetRow("Restore from backup…", chevron = false, enabled = d.restoreBackup != null) { d.restoreBackup?.invoke() }
            // (F, iOS 9494ebe) one .rfm1transfer for another phone, tablet, iPhone or iPad
            d.sendTransfer?.let { SheetRow("Send to another device…", chevron = false, tag = "row-transfer", action = it) }
            SheetRow("Folder for backups…", divider = false, chevron = false, enabled = a.pickFolder != null) { a.pickFolder?.invoke() }
        }
        SheetNote(d.backupNote.ifEmpty {
            "Back up everything writes every state, each firmware's current memory and the newest safety copies into " +
                "one backup. Restore adds a backup's states to the library; nothing is overwritten."
        })
        if (d.sendTransfer != null) SheetNote("Send to another device makes one file with every state, each firmware's current " +
            "memory and the firmware files they need. Send it or save it, then open it on the other device (Android, iPhone " +
            "or iPad): everything is added there, and its current memory loads with one tap.")
        SheetSectionTitle("Studio Preferences")
        SheetList {
            SheetRow("Reset Studio Settings…", divider = false, chevron = false, tag = "row-reset-studio") {
                confirmResetStudio = true
            }
        }
        SheetNote("Restores Android Studio settings (audio routing, display scale & tone, keybed layout, MIDI profile, and learned MIDI map) without deleting States/, RemoteFM1/, or Companion Data Packs.")
        SupportAndCommunitySection(prefs = prefs)
    }
    if (confirmResetStudio) {
        AlertDialog(
            onDismissRequest = { confirmResetStudio = false },
            title = { Text("Reset Studio Settings?") },
            text = {
                Text(
                    "Restores all Android Studio preferences (Audio routing & buffer, Display scale & tone, Keybed layout, " +
                        "Knob touch settings, MIDI controller profile, and Universal MIDI Learn map) to defaults. " +
                        "Your States/, Safety copies, Backups, RemoteFM1/, and Companion Data Packs are NOT deleted."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmResetStudio = false
                    a.model.resetStudioSettings()
                    DisplayScaleStore.select(prefs, DisplayScale.DEFAULT)
                    DisplayToneStore.reload(prefs)
                    KeybedSettingsStore.selectMode(prefs, HostKeybedMode.COMPACT_TEST)
                    KeybedSettingsStore.setZoom(prefs, if (isTablet) KeybedZoomPrefs.DEFAULT_TABLET else KeybedZoomPrefs.MIN)
                    KeybedSettingsStore.setAlwaysShowRibbon(prefs, false)
                    KeybedThemeStore.select(prefs, KeybedTheme.of(null))
                    a.useButtonNames(true)
                    a.useStepNumbers(false)
                    a.feed.updateTouchMode(TouchMode.RELATIVE)
                    a.feed.updateExpressiveVelocity(true)
                    a.feed.updateVelocityCurve(VelocityCurve.LINEAR)
                    a.feed.knobPrecision = KnobPrecision.NORMAL
                    a.feed.toast.show("Studio settings restored to defaults", ToastCenter.Tone.NEUTRAL, 2.4)
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetStudio = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

/** (G, RemoteFM1IOS dfbc827 + e527b74: the battery) what the app does when you leave it or lock the screen: one row a
 *  choice, a check on the chosen */
@Composable
private fun BackgroundSection(a: AppUi) {
    val b = a.model.battery
    val now = b.policy
    SheetSectionTitle("When you leave the app", top = 12)
    SheetList {
        for (mode in com.quixotic7.remotefm1.BackgroundMode.entries.filter { it.userSelectable }) {
            SheetRow(mode.title, chevron = false, check = mode == now.mode, tag = "bg-${mode.raw}") { b.use(now.copy(mode = mode)) }
        }
        SheetToggle("Stop after 10 quiet minutes", now.idleStop, divider = false, tag = "toggle-idlestop") { b.use(now.copy(idleStop = it)) }
    }
    SheetNote(now.mode.detail + " Quiet: no key, knob, MIDI or sound. Pause in the notification stops it too; it saves " +
              "first and plays again when you come back." + (if (b.lastStop.isEmpty()) "" else " Last stopped: ${b.lastStop}."))
}

/** (G, iOS 14c9b96: the status read only in small Live views) what reads the engine's status, polled every 66 ms, in
 *  a scope of its own: only these lines recompose with it, not the page */
@Composable
private fun Live(content: @Composable () -> Unit) = content()

@Composable
private fun KeybedZoomStepperRow(
    value: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .divider(true)
            .testTag("keybed-zoom")
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Keys per row (Zoom)", Modifier.weight(1f), style = ui(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$value keys", style = ui(15, 500, Palette.sheetMuted2))
        Row(Modifier.clip(RoundedCornerShape(50)).background(Palette.sheetRaised), verticalAlignment = Alignment.CenterVertically) {
            val canMinus = value > KeybedZoomPrefs.MIN
            Box(
                Modifier
                    .size(44.dp, 32.dp)
                    .clickable(enabled = canMinus) { onChange(KeybedZoomPrefs.stepBy(value, -KeybedZoomPrefs.STEP)) }
                    .testTag("keybed-zoom-minus"),
                contentAlignment = Alignment.Center,
            ) {
                Glyph("minus", if (canMinus) Palette.sheetText else Palette.sheetDim, 13)
            }
            Box(Modifier.size(1.dp, 18.dp).background(Palette.sheetLine))
            val canPlus = value < KeybedZoomPrefs.MAX
            Box(
                Modifier
                    .size(44.dp, 32.dp)
                    .clickable(enabled = canPlus) { onChange(KeybedZoomPrefs.stepBy(value, KeybedZoomPrefs.STEP)) }
                    .testTag("keybed-zoom-plus"),
                contentAlignment = Alignment.Center,
            ) {
                Glyph("plus", if (canPlus) Palette.sheetText else Palette.sheetDim, 13)
            }
        }
    }
}

@Composable
private fun ConnectedControllerProfileCard(midi: com.quixotic7.remotefm1.AppMidi) {
    val overrideProfile = midi.controllerProfileOverride
    val resolvedProfile = midi.resolvedControllerProfile()
    val connectedDevices = midi.input.sources.filter { it.connected }.map { it.name }
    val selectedKey = overrideProfile?.name ?: "AUTO"
    val options: List<Pair<String, String>> = listOf("AUTO" to "Auto") +
        MidiControllerRegistry.allProfiles().map { it.name to it.shortName }

    SheetSectionTitle("Connected Controller Profile")
    SheetList {
        Column(
            Modifier
                .fillMaxWidth()
                .divider(false)
                .testTag("controller-profile-card")
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (overrideProfile == null) "Plug & Play Profile (Auto)" else "Controller Profile (Manual)",
                    Modifier.weight(1f),
                    style = ui(15, 600),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    resolvedProfile.shortName,
                    style = ui(13, 600, Palette.sheetAccent),
                    maxLines = 1,
                )
            }
            Text(
                if (connectedDevices.isEmpty()) {
                    "Connected: None (Ch 1 follows active track T1..T4, Ch 10 pads ready)"
                } else {
                    "Connected: ${connectedDevices.joinToString(", ")}"
                },
                style = ui(12, 400, Palette.sheetMuted2),
            )
            Text(
                resolvedProfile.summary,
                style = ui(12, 400, Palette.sheetMuted),
            )
            ChipPicker(
                options = options,
                selected = selectedKey,
                tag = "controller-profile",
            ) { key ->
                val next = if (key == "AUTO") null else MidiControllerProfile.entries.firstOrNull { it.name == key }
                midi.setControllerProfile(next)
            }
        }
    }
}

@Composable
private fun TabletStressBenchmarkRow(a: AppUi) {
    val ctx = LocalContext.current
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var running by remember { mutableStateOf(false) }
    var stages by remember { mutableStateOf<List<BenchmarkStage>>(emptyList()) }
    var report by remember { mutableStateOf<BenchmarkReport?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val activeReport = report
    val activeError = errorMsg

    Column(
        Modifier
            .fillMaxWidth()
            .divider(false)
            .testTag("stress-benchmark-card")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tablet Stress Benchmark", style = ui(15, 600))
                Text(
                    if (running) {
                        val last = stages.lastOrNull()
                        if (last != null) {
                            "Stage ${last.index}/${last.totalStages}: ${last.name} · ${last.coreLoadPct}% load · ${last.xruns} xruns"
                        } else {
                            "Running live Oboe stress stages (8→32 voices + SysEx storm)…"
                        }
                    } else if (activeReport != null) {
                        activeReport.safeMaxSummary
                    } else {
                        "Tests real Oboe DSP headroom, voice polyphony, xruns, and SysEx load."
                    },
                    style = ui(12, 400, if (activeError != null) Palette.orange else Palette.sheetMuted2),
                    modifier = Modifier.testTag("stress-benchmark-summary"),
                )
            }
            SheetButton(
                title = if (running) "Running…" else "Run",
                enabled = !running,
                tag = "btn-run-stress-benchmark",
            ) {
                val target = a.model.fw.loadTarget(a.model.selected)
                    ?: a.model.catalog.firstOrNull()?.let { c ->
                        if (c.imported) FirmwareCenter.LoadTarget.Wasm(c.path, c) else FirmwareCenter.LoadTarget.Native(c.id)
                    }
                if (target == null) {
                    errorMsg = "No loaded or imported firmware core found."
                    return@SheetButton
                }
                val (fwPath, useNative) = when (target) {
                    is FirmwareCenter.LoadTarget.Wasm -> target.path to false
                    is FirmwareCenter.LoadTarget.Native -> target.id to true
                }
                val didSuspend = a.model.mode == Mode.CORE && !a.model.suspended
                if (didSuspend) a.model.suspendForBattery("stress benchmark")
                running = true
                stages = emptyList()
                report = null
                errorMsg = null
                val nativeLibDir = ctx.applicationInfo.nativeLibraryDir
                Thread({
                    var res: BenchmarkReport? = null
                    var err: String? = null
                    try {
                        res = TabletStressRunner.run(
                            fwPath = fwPath,
                            useNativeSo = useNative,
                            onProgress = { stage ->
                                mainHandler.post { stages = stages + stage }
                            },
                            nativeLibDir = nativeLibDir,
                        )
                    } catch (t: Throwable) {
                        err = t.message ?: t.javaClass.simpleName
                    } finally {
                        mainHandler.post {
                            if (didSuspend) a.model.resumeFromBattery()
                            report = res
                            errorMsg = err ?: res?.error
                            running = false
                        }
                    }
                }, "TabletStressBenchmark").apply { isDaemon = true }.start()
            }
        }
        if (activeError != null) {
            Text(activeError, style = ui(12, 500, Palette.orange), modifier = Modifier.testTag("stress-benchmark-error"))
        }
        if (stages.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (st in stages) {
                    val mark = if (st.passed) "PASS" else "FAIL"
                    Text(
                        "${st.index}/${st.totalStages} ${st.name}: ${st.coreLoadPct}% load, peak ${st.coreMaxUs}µs, ${st.xruns} xruns [$mark]",
                        style = ui(11, 400, if (st.passed) Palette.sheetMuted2 else Palette.orange),
                    )
                }
            }
        }
    }
}

@Composable
private fun DisplayToneControls(
    tone: DisplayTone,
    onSelectPreset: (DisplayTonePreset) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
) {
    val sliderColors = SliderDefaults.colors(
        thumbColor = Palette.sheetAccent,
        activeTrackColor = Palette.sheetAccent,
        inactiveTrackColor = Palette.sheetRaised,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .divider(true)
            .testTag("display-tone-presets")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Display tone", Modifier.weight(1f), style = ui(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tone.displayLabel, style = ui(13, 500, Palette.sheetMuted2), maxLines = 1)
        }
        ChipPicker(
            options = DisplayTonePreset.entries.map { it.raw to it.label },
            selected = tone.preset.raw,
            tag = "display-tone-preset",
        ) { raw ->
            onSelectPreset(DisplayTonePreset.of(raw))
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .divider(true)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Saturation", Modifier.width(86.dp), style = ui(14, 600), maxLines = 1)
        Slider(
            value = tone.saturation,
            onValueChange = onSaturationChange,
            modifier = Modifier.weight(1f).testTag("display-tone-saturation"),
            valueRange = DisplayTonePrefs.MIN_SATURATION..DisplayTonePrefs.MAX_SATURATION,
            colors = sliderColors,
        )
        Text(
            "${(tone.saturation * 100f).roundToInt()}%",
            Modifier.width(42.dp),
            style = ui(13, 500, Palette.sheetMuted2),
            maxLines = 1,
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .divider(false)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Brightness", Modifier.width(86.dp), style = ui(14, 600), maxLines = 1)
        Slider(
            value = tone.brightness,
            onValueChange = onBrightnessChange,
            modifier = Modifier.weight(1f).testTag("display-tone-brightness"),
            valueRange = DisplayTonePrefs.MIN_BRIGHTNESS..DisplayTonePrefs.MAX_BRIGHTNESS,
            colors = sliderColors,
        )
        Text(
            "${(tone.brightness * 100f).roundToInt()}%",
            Modifier.width(42.dp),
            style = ui(13, 500, Palette.sheetMuted2),
            maxLines = 1,
        )
    }
}

@Composable
private fun WorkstationSurfacePickerRow(
    selected: HostKeybedMode,
    onSelect: (HostKeybedMode) -> Unit,
) {
    val selectedIdx = HostKeybedMode.entries.indexOf(selected).coerceAtLeast(0)
    Column(
        Modifier
            .fillMaxWidth()
            .divider(true)
            .testTag("keybed-mode")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Workstation keyboard", Modifier.weight(1f), style = ui(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(selected.label, style = ui(13, 500, Palette.sheetMuted2), maxLines = 1)
        }
        ChipPicker(
            options = HostKeybedMode.entries.mapIndexed { idx, mode -> idx to mode.label },
            selected = selectedIdx,
            tag = "keybed-mode",
        ) { idx ->
            onSelect(HostKeybedMode.entries[idx])
        }
    }
}

@Composable
private fun KeybedThemePickerRow(
    selected: KeybedTheme,
    onSelect: (KeybedTheme) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .divider(true)
            .testTag("keybed-theme")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Keyboard theme", Modifier.weight(1f), style = ui(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(selected.label, style = ui(13, 500, Palette.sheetMuted2), maxLines = 1)
        }
        ChipPicker(
            options = KeybedTheme.entries.map { it.raw to it.label },
            selected = selected.raw,
            tag = "keybed-theme",
        ) { raw ->
            onSelect(KeybedTheme.of(raw))
        }
    }
}

@Composable
private fun SoundLabSheetPage(a: AppUi) {
    SheetPage("Sound Lab", back = { a.page = null }) {
        Spacer(Modifier.height(6.dp))
        SoundLabPanel(feed = a.feed, ui = a.ui, accent = a.themes.current.led.color, theme = a.themes.current)
    }
}

@Composable
private fun LiveAudioLines(m: com.quixotic7.remotefm1.AppModel) {
    AudioRoute.hint(m.outputList, m.playingOn)?.let { SheetNote(it) }
    val st = m.audioState
    SheetNote(if (m.mode == Mode.CORE && m.soundOn) st.line + m.engineStatus.let { s ->
        val rate = s.optDouble("rate")
        if (rate > 0) "; %.1f ms ahead, %d underruns".format(s.optInt("latency_frames") * 1000.0 / rate, s.optInt("underruns")) else ""
    } else "No sound: the firmware runs on a timer.",
              if (st is AudioState.Failed || st is AudioState.Busy) Palette.orange else Palette.sheetMuted)
}
