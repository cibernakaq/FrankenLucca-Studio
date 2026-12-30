// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Sound Lab User DSP & Neural/AI panels (split from SoundLabV100Panels.kt):
//   - #63 USER DSP .wasm Slot (ED_CRV op 124) + Hexagon NPU / LiteRT AI Accompaniment
//   - #84 RAVE-AI Neural Latent LiteRT card
//   - Hexagon Neural-INR Wavetable Preview card
package com.quixotic7.remotefm1.ui.faceplate

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ai.AiAccompanimentPlayer
import com.quixotic7.remotefm1.ai.AiCapabilities
import com.quixotic7.remotefm1.ai.AiStyle
import com.quixotic7.remotefm1.ai.AiTimbreLatentProfile
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import com.quixotic7.remotefm1.ai.HexagonQnnRunner
import com.quixotic7.remotefm1.ai.RaveArchetype
import com.quixotic7.remotefm1.ai.RaveControlParams
import com.quixotic7.remotefm1.ai.RaveNeuralBridge
import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.dsp.UserDspSafScanner
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckToggleSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val OSC_VIEW_LABELS = listOf("WAVE", "3D-WT", "SPEC", "XY")

/** `#63 USER DSP` `.wasm` Slot (`ED_CRV op 124`) + Hexagon NPU / LiteRT AI Accompaniment Panel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserDspAndAiPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val trk = ui.activePart.coerceIn(0, 7)
    val dspSt = ui.v100UserDsp
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent

    var scanEntries by remember { mutableStateOf<List<UserDspSafScanner.ScannedWasmEntry>>(emptyList()) }
    var safScanning by remember { mutableStateOf(false) }
    var sourceFilter by remember { mutableIntStateOf(0) } // 0=ALL, 1=CURATED, 2=SAF, 3=LOCAL
    var lastWasmBytes by remember { mutableStateOf<ByteArray?>(null) }
    var lastWasmName by remember { mutableStateOf("") }
    var lastSidecarJson by remember { mutableStateOf<String?>(null) }
    var pendingSidecarJson by remember { mutableStateOf<String?>(null) }

    fun triggerSafScan() {
        if (safScanning) return
        safScanning = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                UserDspSafScanner.scanAll(ctx, ctx.filesDir)
            }
            scanEntries = res.entries
            ui.v100UserDsp = ui.v100UserDsp.copy(
                safFolderLabel = res.safFolderLabel,
                error = if (res.safError.isNotEmpty() && ui.v100UserDsp.error.isEmpty()) res.safError else ui.v100UserDsp.error,
            )
            safScanning = false
        }
    }

    LaunchedEffect(Unit) {
        triggerSafScan()
    }

    // Poll real-time UserDspWasm status (ABI tag, MIDI RX, voices, MPE bend, CCs, CPU latency, trap state)
    LaunchedEffect(feed) {
        while (true) {
            val st = feed.userDspStatus()
            if (st != null) {
                val cur = ui.v100UserDsp
                val isLoaded = st.optBoolean("loaded", false)
                val tele = UserDspSafScanner.parseStatusTelemetry(st, cur.paramCcs)
                val abiId = st.optInt("abi", -1)
                val abiBadge = UserDspNative.WasmDspAbi.fromId(abiId)?.badge ?: cur.abiTag
                val errMsg = if (tele.trapped) tele.error.ifBlank { "WASM trapped" } else cur.error
                val pNamesArr = st.optJSONArray("param_names")
                val updatedNames = if (isLoaded && pNamesArr != null && pNamesArr.length() > 0) {
                    List(8) { idx ->
                        val raw = pNamesArr.optString(idx, "")
                        raw.ifBlank { cur.paramNames.getOrElse(idx) { "Param P${idx + 1}" } }
                    }
                } else {
                    cur.paramNames
                }
                if (tele.lastUs != cur.lastUs ||
                    tele.maxUs != cur.maxUs ||
                    tele.midiRx != cur.midiRx ||
                    tele.activeVoices != cur.activeVoices ||
                    tele.mpeBendRange != cur.mpeBendRange ||
                    tele.trapped != cur.trapped ||
                    (isLoaded && abiBadge != cur.abiTag) ||
                    errMsg != cur.error ||
                    updatedNames != cur.paramNames ||
                    (isLoaded && tele.paramCcs != cur.paramCcs)
                ) {
                    ui.v100UserDsp = cur.copy(
                        abiTag = if (isLoaded) abiBadge else cur.abiTag,
                        lastUs = tele.lastUs,
                        maxUs = tele.maxUs,
                        midiRx = tele.midiRx,
                        activeVoices = tele.activeVoices,
                        mpeBendRange = tele.mpeBendRange,
                        trapped = tele.trapped,
                        error = errMsg,
                        paramNames = updatedNames,
                        paramCcs = if (isLoaded) tele.paramCcs else cur.paramCcs,
                    )
                }
            }
            delay(250)
        }
    }

    // AI Companion state
    val aiCaps = remember { HexagonAiCompanion.detectCapabilities() }
    var aiStyle by remember { mutableStateOf(AiStyle.AMBIENT) }
    var aiScale by remember { mutableStateOf(PadScale.MINOR) }
    var aiRoot by remember { mutableIntStateOf(0) }
    var aiDensity by remember { mutableIntStateOf(65) }
    var aiSeed by remember { mutableIntStateOf(1) }
    var aiPattern by remember {
        mutableStateOf(
            HexagonAiCompanion.generatePattern(
                style = AiStyle.AMBIENT,
                scale = PadScale.MINOR,
                rootNote = 0,
                density = 65,
                seed = 1,
                capabilities = aiCaps,
            )
        )
    }
    var aiPlaying by remember { mutableStateOf(false) }
    var aiPlayStep by remember { mutableIntStateOf(-1) }
    val aiPlayer = remember(feed) {
        AiAccompanimentPlayer(
            sendMidi = { msg -> feed.midiToFirmware(msg) },
            onStepChanged = { st -> aiPlayStep = st },
        )
    }
    DisposableEffect(aiPlayer) {
        onDispose { aiPlayer.stop() }
    }

    fun syncAiTimbreToNeural(selectEngine: Boolean = false) {
        val prof = HexagonAiCompanion.synthesizeTimbreLatentProfile(
            style = aiStyle,
            scale = aiScale,
            rootNote = aiRoot,
            density = aiDensity,
            seed = aiSeed,
            capabilities = aiCaps,
        )
        if (selectEngine) {
            ui.selectedEngineId = WorkstationSysEx.NEURAL_ENGINE_ID
            feed.sysexToFirmware(WorkstationSysEx.engineSet(WorkstationSysEx.NEURAL_ENGINE_ID))
        }
        val curMb = ui.v100MbNeural.copy(nnModel = prof.nnModel, nnDrive = prof.nnDrive, nnBias = prof.nnBias)
        ui.v100MbNeural = curMb
        feed.neuralSet(prof.nnModel, prof.nnDrive / 100f, prof.nnBias / 100f)
        feed.sysexToFirmware(
            WorkstationSysEx.neuralTimbreLatent(
                trk = trk,
                styleId = prof.style.ordinal,
                nnModel = prof.nnModel,
                nnDrive = prof.nnDrive,
                nnBias = prof.nnBias,
                harmonicTilt = prof.harmonicTilt,
                formantShift = prof.formantShift,
                brightness = prof.brightness,
                warmth = prof.warmth,
                latent8 = prof.latent8,
            )
        )
        ui.hexNeuralWt = synthesizeHexNeuralWt32(aiStyle, prof)
        ui.neuralLatentSyncSeq++
        if (selectEngine || ui.selectedEngineId == WorkstationSysEx.NEURAL_ENGINE_ID) {
            feed.toast.show("${prof.backend.badge} → #67 NEURAL (${prof.style.label})", ToastCenter.Tone.OK, 1.8)
        }
    }

    fun resolveUriDisplayName(uri: Uri, fallback: String): String {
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

    fun loadWasmFile(
        bytes: ByteArray,
        name: String,
        sidecarJson: String? = null,
        preferredMode: Int? = null,
    ) {
        val cur = ui.v100UserDsp
        val report = UserDspNative.validateWasmAbi(bytes, sidecarJson)
        if (!report.ok) {
            ui.v100UserDsp = cur.copy(error = report.errors.firstOrNull() ?: "Invalid WASM ABI", trapped = false)
            feed.toast.show("WASM ABI invalid: ${ui.v100UserDsp.error}", ToastCenter.Tone.NEUTRAL, 2.2)
            return
        }
        val err = feed.userDspLoadBytesWithMeta(bytes, name, sidecarJson ?: "")
        if (err != null) {
            ui.v100UserDsp = cur.copy(error = err, trapped = false)
            feed.toast.show("WASM load error: $err", ToastCenter.Tone.NEUTRAL, 2.2)
            return
        }
        val nextMode = preferredMode ?: if (report.hasMidi && cur.loadedName.isEmpty()) 0 else cur.mode
        val nextNames = List(8) { idx ->
            report.meta.params.getOrNull(idx)?.name?.takeIf { it.isNotBlank() } ?: "Param P${idx + 1}"
        }
        val nextCcs = List(8) { idx ->
            report.meta.params.getOrNull(idx)?.cc ?: -1
        }
        val nextCount = report.meta.params.size.coerceIn(4, 8)
        val nextParams = List(8) { idx ->
            val metaP = report.meta.params.getOrNull(idx)
            if (metaP != null) {
                (metaP.default01 * 127f).roundToInt().coerceIn(0, 127)
            } else {
                cur.params.getOrElse(idx) { 64 }
            }
        }

        feed.userDspSetMode(nextMode)
        feed.userDspSetBypass(cur.bypass)
        feed.userDspSetMidiConfig(cur.channelMode, cur.polyVoices, cur.dryWet / 127f)
        feed.userDspSetMpeBendRange(cur.mpeBendRange)
        for (i in 0 until 8) feed.userDspSetParam(i, nextParams[i] / 127f)

        lastWasmBytes = bytes
        lastWasmName = name
        lastSidecarJson = sidecarJson
        val abiTag = report.abi?.badge ?: "WASM"
        ui.v100UserDsp = cur.copy(
            loadedName = name,
            hash7 = report.hash7,
            mode = nextMode,
            error = "",
            abiTag = abiTag,
            hasMidi = report.hasMidi,
            paramNames = nextNames,
            paramCcs = nextCcs,
            paramCountVisible = nextCount,
            params = nextParams,
            lastUs = 0,
            maxUs = 0,
            midiRx = 0,
            activeVoices = 0,
            trapped = false,
        )
        feed.sysexToFirmware(WorkstationSysEx.userDspSetHash(trk, report.hash7, nextMode))
        val dispName = report.meta.name.ifBlank { name }
        feed.toast.show("User DSP loaded: $dispName ($abiTag)", ToastCenter.Tone.OK, 1.8)
    }

    val safTreeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        if (UserDspSafScanner.setFolder(ctx, treeUri)) {
            feed.toast.show("SAF .wasm library mounted", ToastCenter.Tone.OK, 1.5)
            triggerSafScan()
        } else {
            feed.toast.show("Could not persist SAF folder permission", ToastCenter.Tone.BAD, 2.0)
        }
    }

    val wasmPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val fileName = resolveUriDisplayName(uri, "imported.wasm")
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Cannot read selected .wasm")
            val existingSidecar = File(UserDspNative.dspDir(ctx.filesDir), "${File(fileName).nameWithoutExtension}.json")
                .takeIf { it.isFile && it.canRead() }?.readText(Charsets.UTF_8)
            val companion = pendingSidecarJson ?: existingSidecar
            val wsDspDir = runCatching {
                if (com.quixotic7.remotefm1.data.WorkspaceStorage.mode(ctx) ==
                    com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL
                ) {
                    File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(ctx), "RemoteFM1/data/dsp")
                } else null
            }.getOrNull()
            val saved = UserDspNative.importWasmToDspDir(ctx.filesDir, fileName, bytes, companion, wsDspDir)
            pendingSidecarJson = null
            triggerSafScan()
            loadWasmFile(bytes, saved.name, companion)
        }.onFailure { ex ->
            val msg = ex.message ?: "Import failed"
            ui.v100UserDsp = ui.v100UserDsp.copy(error = msg)
            feed.toast.show("Import error: $msg", ToastCenter.Tone.NEUTRAL, 2.2)
        }
    }

    val jsonPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val jsonText = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("Cannot read selected .json")
            pendingSidecarJson = jsonText
            val curBytes = lastWasmBytes
            val curName = lastWasmName
            if (curBytes != null && curName.isNotBlank()) {
                val wsDspDir = runCatching {
                    if (com.quixotic7.remotefm1.data.WorkspaceStorage.mode(ctx) ==
                        com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL
                    ) {
                        File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(ctx), "RemoteFM1/data/dsp")
                    } else null
                }.getOrNull()
                UserDspNative.importWasmToDspDir(ctx.filesDir, curName, curBytes, jsonText, wsDspDir)
                pendingSidecarJson = null
                loadWasmFile(curBytes, curName, jsonText)
            } else {
                feed.toast.show("JSON sidecar ready — now pick .wasm", ToastCenter.Tone.OK, 1.8)
            }
        }.onFailure { ex ->
            feed.toast.show("JSON error: ${ex.message}", ToastCenter.Tone.NEUTRAL, 2.0)
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NpuForgeDeckCard(feed = feed, ui = ui)
        // ---- v5.24 Live Bytebeat RPN Expression Editor + Offline Lightweight TTS (EN/ES)
        BytebeatExprEditorCard(feed = feed, ui = ui)
        OfflineTtsCard(feed = feed, ui = ui)
        // ---- #63 USER DSP (.wasm) Card
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("#63 USER DSP · WASM SANDBOX", cyan)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (dspSt.abiTag.isNotEmpty()) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(cyan.copy(alpha = 0.16f))
                                .border(1.dp, cyan.copy(alpha = 0.50f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("userdsp-abi-badge"),
                        ) {
                            BasicText(
                                dspSt.abiTag,
                                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                                maxLines = 1,
                            )
                        }
                    }
                    if (dspSt.loadedName.isNotEmpty()) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (dspSt.trapped) Palette.recGlyph.copy(alpha = 0.25f) else Palette.sheetRaised)
                                .border(1.dp, if (dspSt.trapped) Palette.recGlyph else Palette.sheetBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("userdsp-cpu-badge"),
                        ) {
                            BasicText(
                                if (dspSt.trapped) "TRAP" else "${dspSt.lastUs}us / 8000us",
                                style = TextStyle(
                                    fontFamily = RfmFonts.mono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (dspSt.trapped) Palette.recGlyph else Palette.sheetMuted2,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (dspSt.loadedName.isNotEmpty() && (dspSt.hasMidi || dspSt.midiRx > 0 || dspSt.trapped)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BasicText(
                        "VOICES ${dspSt.activeVoices}/${dspSt.polyVoices} · ${if (dspSt.hasMidi) "MIDI/MPE ACTIVE" else "MIDI IN"}",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            "RX ${dspSt.midiRx} · PEAK ${dspSt.maxUs}us",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2),
                        )
                        if (dspSt.trapped && lastWasmBytes != null) {
                            V100MiniBtn("RESET TRAP", "userdsp-reset-trap") {
                                loadWasmFile(lastWasmBytes!!, lastWasmName.ifBlank { "user.wasm" }, lastSidecarJson)
                            }
                        }
                    }
                }
            }

            // SAF Library Toolbar (MOUNT SAF / RESCAN / Filter)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                V100MiniBtn(
                    if (dspSt.safFolderLabel.isNotBlank()) "SAF: ${dspSt.safFolderLabel.take(12)}" else "MOUNT SAF",
                    "userdsp-mount-saf",
                ) {
                    safTreeLauncher.launch(null)
                }
                V100MiniBtn(if (safScanning) "SCAN…" else "RESCAN SAF", "userdsp-rescan-saf") {
                    triggerSafScan()
                }
                val filters = listOf("ALL", "FAUST", "PLUGDATA", "C-DSP", "USER")
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    filters.forEachIndexed { idx, flbl ->
                        val fSel = sourceFilter == idx
                        Box(
                            Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (fSel) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                                .border(1.dp, if (fSel) cyan else Palette.sheetBorder, RoundedCornerShape(6.dp))
                                .clickable(remember { MutableInteractionSource() }, null) { sourceFilter = idx }
                                .testTag("userdsp-filter-$idx"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                flbl,
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (fSel) cyan else Palette.sheetMuted2,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(cyan)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            wasmPickerLauncher.launch(arrayOf("application/wasm", "application/octet-stream", "*/*"))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("userdsp-import-wasm"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "IMPORT .WASM",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color(0xFF0A1014)),
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (pendingSidecarJson != null) accent.copy(alpha = 0.25f) else Palette.sheetRaised)
                        .border(1.dp, if (pendingSidecarJson != null) accent else Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            jsonPickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 9.dp)
                        .testTag("userdsp-import-json"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("+.JSON", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText), maxLines = 1)
                }
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.20f))
                        .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            if (dspSt.loadedName.isEmpty()) {
                                feed.toast.show("Load a .wasm module first", ToastCenter.Tone.NEUTRAL, 1.4)
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                scope.launch {
                                    feed.userDspPushMidi(0x90, 60, 110)
                                    delay(180)
                                    feed.userDspPushMidi(0x80, 60, 0)
                                }
                            }
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("userdsp-trig"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("TRIG", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent), maxLines = 1)
                }
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            feed.userDspUnload()
                            lastWasmBytes = null
                            lastWasmName = ""
                            ui.v100UserDsp = dspSt.copy(
                                loadedName = "",
                                hash7 = 0,
                                error = "",
                                abiTag = "",
                                hasMidi = false,
                                paramNames = UserDspUiState().paramNames,
                                paramCountVisible = 4,
                                lastUs = 0,
                                maxUs = 0,
                                midiRx = 0,
                                trapped = false,
                            )
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("userdsp-unload"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("UNLOAD", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText), maxLines = 1)
                }
            }

            // v5.37: 13 Procedural C-DSP + 8 Faust WASM + 4 PlugData (hvcc) curated chip strip
            val curatedFiltered = UserDspNative.CURATED_DSP_MODULES.filter { entry ->
                when (sourceFilter) {
                    1 -> entry.fileName.endsWith("_faust.wasm")
                    2 -> entry.fileName.endsWith("_hvcc.wasm")
                    3 -> !entry.fileName.endsWith("_faust.wasm") && !entry.fileName.endsWith("_hvcc.wasm")
                    4 -> false
                    else -> true
                }
            }
            BasicText(
                "CURATED WASM: C-DSP (13) · FAUST (8) · PLUGDATA HVCC (4)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetMuted2),
            )
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                for (entry in curatedFiltered) {
                    val active = dspSt.loadedName == entry.fileName
                    val chipTag = if (entry.fileName == "demo_sine.wasm") "userdsp-load-demo" else "userdsp-curated-${entry.fileName}"
                    Box(
                        Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) cyan.copy(alpha = 0.24f) else Palette.sheetRaised)
                            .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                runCatching {
                                    val wasmBytes = ctx.assets.open("dsp/${entry.fileName}").use { it.readBytes() }
                                    val jsonName = entry.fileName.removeSuffix(".wasm") + ".json"
                                    val sidecar = runCatching {
                                        ctx.assets.open("dsp/$jsonName").bufferedReader(Charsets.UTF_8).use { it.readText() }
                                    }.getOrNull()
                                    wasmBytes to sidecar
                                }.onSuccess { (assetBytes, sidecar) ->
                                    loadWasmFile(assetBytes, entry.fileName, sidecarJson = sidecar, preferredMode = 0)
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }.onFailure { ex ->
                                    if (entry.fileName == "demo_sine.wasm") {
                                        val f = UserDspNative.ensureDemoWasm(ctx.filesDir)
                                        triggerSafScan()
                                        loadWasmFile(f.readBytes(), f.name, preferredMode = 0)
                                    } else {
                                        ui.v100UserDsp = dspSt.copy(error = ex.message ?: "Missing asset ${entry.fileName}")
                                    }
                                }
                            }
                            .padding(horizontal = 8.dp)
                            .testTag(chipTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            entry.title,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (active) cyan else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            val filteredEntries = scanEntries.filter { entry ->
                when (sourceFilter) {
                    1 -> entry.fileName.endsWith("_faust.wasm")
                    2 -> entry.fileName.endsWith("_hvcc.wasm")
                    3 -> !entry.fileName.endsWith("_faust.wasm") && !entry.fileName.endsWith("_hvcc.wasm")
                    4 -> entry.source == UserDspSafScanner.WasmSource.SAF ||
                        entry.source == UserDspSafScanner.WasmSource.LOCAL ||
                        entry.source == UserDspSafScanner.WasmSource.SHARED_FS
                    else -> true
                }
            }
            if (filteredEntries.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (entry in filteredEntries) {
                        val active = dspSt.loadedName == entry.fileName
                        val midiMark = if (entry.hasMidi) " · MIDI" else ""
                        Box(
                            Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                                .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    scope.launch {
                                        val pair = withContext(Dispatchers.IO) {
                                            UserDspSafScanner.readWasmAndSidecar(ctx, entry)
                                        }
                                        if (pair != null) {
                                            loadWasmFile(pair.first, entry.fileName, pair.second)
                                        } else {
                                            ui.v100UserDsp = dspSt.copy(error = "Cannot open ${entry.fileName}")
                                        }
                                    }
                                }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                "${entry.source.badge}: ${entry.displayName} [${entry.abiTag}$midiMark]",
                                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = if (active) cyan else Palette.sheetText),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            BasicText(
                when {
                    dspSt.trapped -> "TRAP GUARD TRIPPED: ${dspSt.error}"
                    dspSt.error.isNotEmpty() -> "Error: ${dspSt.error}"
                    dspSt.loadedName.isNotEmpty() -> "Active: ${dspSt.loadedName} (hash 0x${dspSt.hash7.toString(16)})"
                    else -> "Import Faust / Heavy .wasm or tap a procedural module above."
                },
                style = TextStyle(
                    fontFamily = RfmFonts.ui,
                    fontSize = dsp(11.5f),
                    color = if (dspSt.trapped) Palette.recGlyph else if (dspSt.error.isNotEmpty()) Palette.orange else Palette.sheetMuted2,
                ),
            )

            V100SegmentedRow(
                title = "Slot Mode",
                options = listOf("SYNTH", "INSERT"),
                selected = dspSt.mode,
                tagPrefix = "userdsp-mode",
                accent = cyan,
            ) { m ->
                ui.v100UserDsp = dspSt.copy(mode = m)
                feed.userDspSetMode(m)
                feed.sysexToFirmware(WorkstationSysEx.userDspSetBypass(trk, dspSt.bypass, m))
            }

            val pinnedCh = (if (dspSt.channelMode in 1..16) dspSt.channelMode else dspSt.pinnedChannel).coerceIn(1, 16)
            val chIndex = when {
                dspSt.channelMode == UserDspUiState.CHANNEL_ACTIVE -> 1
                dspSt.channelMode in 1..16 -> 2
                dspSt.channelMode == UserDspUiState.CHANNEL_MPE -> 3
                else -> 0
            }
            V100SegmentedRow(
                title = "MIDI Ch",
                options = listOf("ALL", "ACTIVE", "CH $pinnedCh", "MPE"),
                selected = chIndex,
                tagPrefix = "userdsp-midi-ch",
                accent = cyan,
            ) { idx ->
                val chMode = when (idx) {
                    1 -> UserDspUiState.CHANNEL_ACTIVE
                    2 -> pinnedCh
                    3 -> UserDspUiState.CHANNEL_MPE
                    else -> UserDspUiState.CHANNEL_ALL
                }
                ui.v100UserDsp = dspSt.copy(channelMode = chMode, pinnedChannel = pinnedCh)
                feed.userDspSetMidiConfig(chMode, dspSt.polyVoices, dspSt.dryWet / 127f)
            }

            if (dspSt.channelMode == UserDspUiState.CHANNEL_ACTIVE) {
                BasicText(
                    "Routing: Following Track T${trk + 1} (MIDI Ch ${trk + 1})",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetMuted2),
                )
            } else if (dspSt.channelMode in 1..16) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (chNum in 1..16) {
                        val isSel = dspSt.channelMode == chNum
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) cyan else Palette.sheetRaised)
                                .border(1.dp, if (isSel) cyan else Palette.sheetBorder, RoundedCornerShape(6.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    ui.v100UserDsp = dspSt.copy(channelMode = chNum, pinnedChannel = chNum)
                                    feed.userDspSetMidiConfig(chNum, dspSt.polyVoices, dspSt.dryWet / 127f)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("userdsp-midi-ch-num-$chNum"),
                        ) {
                            BasicText(
                                "$chNum",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (isSel) Color(0xFF0A1014) else Palette.sheetMuted2,
                                ),
                            )
                        }
                    }
                }
            }

            val polyIdx = when (dspSt.polyVoices) {
                16 -> 4
                8 -> 3
                4 -> 2
                2 -> 1
                else -> 0
            }
            V100SegmentedRow(
                title = "Polyphony",
                options = listOf("1V", "2V", "4V", "8V", "16V"),
                selected = polyIdx,
                tagPrefix = "userdsp-poly",
                accent = cyan,
            ) { idx ->
                val voices = when (idx) {
                    4 -> 16
                    3 -> 8
                    2 -> 4
                    1 -> 2
                    else -> 1
                }
                ui.v100UserDsp = dspSt.copy(polyVoices = voices)
                feed.userDspSetMidiConfig(dspSt.channelMode, voices, dspSt.dryWet / 127f)
            }

            val mpeBendIdx = when (dspSt.mpeBendRange) {
                2 -> 0
                12 -> 1
                24 -> 2
                else -> 3
            }
            V100SegmentedRow(
                title = "MPE Bend",
                options = listOf("±2", "±12", "±24", "±48"),
                selected = mpeBendIdx,
                tagPrefix = "userdsp-mpe-bend",
                accent = cyan,
            ) { idx ->
                val semis = when (idx) {
                    0 -> 2
                    1 -> 12
                    2 -> 24
                    else -> 48
                }
                ui.v100UserDsp = dspSt.copy(mpeBendRange = semis)
                feed.userDspSetMpeBendRange(semis)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Bypass User DSP", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText))
                DeckToggleSwitch(
                    checked = dspSt.bypass,
                    onCheckedChange = { b ->
                        ui.v100UserDsp = dspSt.copy(bypass = b)
                        feed.userDspSetBypass(b)
                        feed.sysexToFirmware(WorkstationSysEx.userDspSetBypass(trk, b, dspSt.mode))
                    },
                    modifier = Modifier.testTag("userdsp-bypass"),
                    accent = Palette.orange,
                    contentDesc = "Bypass User DSP",
                )
            }

            V100SliderRow("Dry / Wet", dspSt.dryWet, 0f..127f, "${(dspSt.dryWet * 100 / 127)}%", cyan, "userdsp-drywet") { next ->
                ui.v100UserDsp = dspSt.copy(dryWet = next)
                feed.userDspSetMidiConfig(dspSt.channelMode, dspSt.polyVoices, next / 127f)
            }

            val visibleParams = dspSt.paramCountVisible.coerceIn(4, 8)
            var ccPickerIdx by remember { mutableIntStateOf(-1) }
            val ccPresets = listOf(-1 to "OFF", 1 to "CC1", 2 to "CC2", 11 to "CC11", 71 to "CC71", 74 to "CC74")
            for (pIdx in 0 until visibleParams) {
                val valNow = dspSt.params.getOrElse(pIdx) { 64 }
                val pLabel = dspSt.paramNames.getOrElse(pIdx) { "Param P${pIdx + 1}" }
                val targetId = WorkstationMidiTargets.userDspTargetId(pIdx)
                val directCc = dspSt.paramCcs.getOrElse(pIdx) { -1 }
                val learnedCc = feed.learn.boundCcFor(targetId)
                val learningThis = feed.learnActive && feed.learn.selected == targetId
                val ccBadgeText = when {
                    directCc in 0..127 -> "CC $directCc"
                    learnedCc != null -> "CC $learnedCc"
                    targetId in feed.learn.bound -> "MIDI"
                    else -> "CC —"
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.weight(1f)) {
                        V100SliderRow(pLabel, valNow, 0f..127f, "$valNow", cyan, "userdsp-p-$pIdx") { next ->
                            if (feed.learnActive) {
                                feed.learn.pick(targetId)
                            } else {
                                val nextList = dspSt.params.toMutableList().apply { set(pIdx, next) }
                                ui.v100UserDsp = dspSt.copy(params = nextList)
                                feed.userDspSetParam(pIdx, next / 127f)
                                feed.sysexToFirmware(WorkstationSysEx.userDspSetParam(trk, pIdx, next, dspSt.mode))
                            }
                        }
                    }
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (directCc >= 0 || learnedCc != null || ccPickerIdx == pIdx) cyan.copy(alpha = 0.20f) else Palette.sheetRaised)
                            .border(1.dp, if (directCc >= 0 || learnedCc != null || ccPickerIdx == pIdx) cyan.copy(alpha = 0.65f) else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ccPickerIdx = if (ccPickerIdx == pIdx) -1 else pIdx
                            }
                            .padding(horizontal = 7.dp)
                            .testTag("userdsp-cc-p-$pIdx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            ccBadgeText,
                            style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (directCc >= 0) cyan else Palette.sheetMuted2),
                            maxLines = 1,
                        )
                    }
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (learningThis) Color(0xFFF5A623).copy(alpha = 0.25f) else Palette.sheetRaised)
                            .border(1.dp, if (learningThis) Color(0xFFF5A623) else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                feed.learn.startAndPick(targetId)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .padding(horizontal = 7.dp)
                            .testTag("userdsp-learn-p-$pIdx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            if (learningThis) "WAIT" else "LRN",
                            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (learningThis) Color(0xFFF5A623) else Palette.sheetText),
                            maxLines = 1,
                        )
                    }
                }
                if (ccPickerIdx == pIdx) {
                    fun applyCc(nextCc: Int) {
                        val clamped = if (nextCc < 0) -1 else nextCc.coerceIn(0, 127)
                        val nextCcs = dspSt.paramCcs.toMutableList().apply { set(pIdx, clamped) }
                        ui.v100UserDsp = dspSt.copy(paramCcs = nextCcs)
                        feed.userDspSetParamCc(pIdx, clamped)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Palette.sheetRaised)
                            .border(1.dp, cyan.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            Modifier.height(26.dp).clip(RoundedCornerShape(4.dp)).background(Palette.sheetBackground)
                                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(4.dp))
                                .clickable { applyCc(if (directCc <= 0) -1 else directCc - 1) }
                                .padding(horizontal = 8.dp).testTag("userdsp-cc-dec-$pIdx"),
                            contentAlignment = Alignment.Center,
                        ) { BasicText("−", style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = Palette.sheetText)) }
                        Box(
                            Modifier.height(26.dp).clip(RoundedCornerShape(4.dp)).background(Palette.sheetBackground)
                                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(4.dp))
                                .clickable { applyCc(if (directCc < 0) 0 else (directCc + 1).coerceAtMost(127)) }
                                .padding(horizontal = 8.dp).testTag("userdsp-cc-inc-$pIdx"),
                            contentAlignment = Alignment.Center,
                        ) { BasicText("+", style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = Palette.sheetText)) }
                        ccPresets.forEach { (ccVal, lbl) ->
                            val sel = directCc == ccVal
                            Box(
                                Modifier.height(26.dp).clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) cyan.copy(alpha = 0.25f) else Palette.sheetBackground)
                                    .border(1.dp, if (sel) cyan else Palette.sheetBorder, RoundedCornerShape(4.dp))
                                    .clickable { applyCc(ccVal) }
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) { BasicText(lbl, style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = if (sel) cyan else Palette.sheetMuted2)) }
                        }
                        BasicText(
                            "MPE ±${dspSt.mpeBendRange}st",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = cyan.copy(alpha = 0.85f)),
                        )
                    }
                }
            }
        }

        // ---- Hexagon NPU / LiteRT AI Accompaniment Card
        V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                V100SectionHeader("HEXAGON NPU / LITERT AI", accent)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("ai-backend-badge"),
                ) {
                    BasicText(
                        aiCaps.summary,
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
                        maxLines = 1,
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (st in AiStyle.entries) {
                    val active = aiStyle == st
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) accent else Palette.sheetRaised)
                            .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                aiStyle = st
                                aiPattern = HexagonAiCompanion.generatePattern(st, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                            }
                            .padding(horizontal = 10.dp)
                            .testTag("ai-style-${st.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            st.label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (active) Palette.sheetBackground else Palette.sheetText,
                            ),
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("Root / Scale", Modifier.width(82.dp), style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(12f), color = Palette.sheetText))
                V100MiniBtn(Pads4x4Spec.ROOT_NAMES[aiRoot], "ai-root-btn") {
                    aiRoot = (aiRoot + 1) % 12
                    aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                }
                V100MiniBtn(aiScale.displayName, "ai-scale-btn", Modifier.weight(1f)) {
                    aiScale = aiScale.next()
                    aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                }
            }

            V100SliderRow("Density", aiDensity, 10f..100f, "$aiDensity%", accent, "ai-density") { d ->
                aiDensity = d
                aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, d, aiSeed, capabilities = aiCaps)
            }

            // 16-step live preview for T2 Bass, T3 Chords, T4 Drums
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B0E14))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for ((trkIdx, label, color) in listOf(
                    Triple(1, "T2 BAS", cyan),
                    Triple(2, "T3 CHD", accent),
                    Triple(3, "T4 DRM", Palette.orange),
                )) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        BasicText(label, Modifier.width(46.dp), style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2))
                        for (s in 0 until 16) {
                            val active = aiPattern.events.any { it.trackIndex == trkIdx && it.step == s }
                            val playHead = aiPlaying && aiPlayStep == s
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        when {
                                            playHead && active -> Color.White
                                            playHead -> Color.White.copy(alpha = 0.25f)
                                            active -> color
                                            else -> Color.White.copy(alpha = 0.06f)
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            aiSeed += 1
                            aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                            if (ui.selectedEngineId == WorkstationSysEx.NEURAL_ENGINE_ID) {
                                syncAiTimbreToNeural(selectEngine = false)
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("ai-generate-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "GENERATE (#$aiSeed · ${aiPattern.inferenceUs}µs)",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText),
                        maxLines = 1,
                    )
                }

                Box(
                    Modifier
                        .weight(0.9f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (aiPlaying) Palette.recGlyph else accent)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            if (aiPlaying) {
                                aiPlayer.stop()
                                aiPlaying = false
                            } else {
                                aiPlaying = true
                                aiPlayer.start(scope) { aiPattern }
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("ai-play-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (aiPlaying) "STOP AI" else "PLAY AI · ${aiPattern.bpm} BPM",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (aiPlaying) Color.White else Palette.sheetBackground),
                        maxLines = 1,
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(cyan.copy(alpha = 0.16f))
                    .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        syncAiTimbreToNeural(selectEngine = true)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("ai-sync-neural-btn"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "PUSH TIMBRE LATENT → #67 NEURAL",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    maxLines = 1,
                )
            }
        }

        val aiWtProfile = remember(aiStyle, aiScale, aiRoot, aiDensity, aiSeed) {
            HexagonAiCompanion.synthesizeTimbreLatentProfile(
                style = aiStyle,
                scale = aiScale,
                rootNote = aiRoot,
                density = aiDensity,
                seed = aiSeed,
                capabilities = aiCaps,
            )
        }
        HexagonNeuralWtPreviewCard(
            ui = ui,
            feed = feed,
            style = aiStyle,
            profile = aiWtProfile,
            ddsModalGain = (64 + aiWtProfile.harmonicTilt / 2).coerceIn(32, 127),
            aiCaps = aiCaps,
            tagPrefix = "dspai-hex",
        )

        RaveNeuralLatentCard(
            ui = ui,
            feed = feed,
            resolveUriDisplayName = ::resolveUriDisplayName,
        )
    }
}

/** `#84 RAVE-AI NEURAL LATENT` LiteRT `.tflite` encoder + SAF model picker card inside Sound Lab › `DSP/AI`. */
@Composable
fun RaveNeuralLatentCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    resolveUriDisplayName: (Uri, String) -> String,
) {
    val ctx = LocalContext.current.applicationContext
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    val cyan = Color(0xFF3EE8C8)
    val violet = Color(0xFFA855F7)

    val bridge = remember { RaveNeuralBridge() }
    var raveAccelTag by remember { mutableStateOf(bridge.activeAcceleratorTag) }
    var raveModelLabel by remember { mutableStateOf(bridge.loadedModelLabel) }
    var raveIsCustom by remember { mutableStateOf(false) }
    var raveArchetype by remember { mutableStateOf(RaveArchetype.VIOLIN) }
    var raveTimbre by remember { mutableIntStateOf(50) }
    var raveBrightness by remember { mutableIntStateOf(55) }
    var raveMorph by remember { mutableIntStateOf(35) }
    var raveWarmth by remember { mutableIntStateOf(50) }
    var raveJitter by remember { mutableIntStateOf(15) }
    var raveLatent by remember { mutableStateOf(FloatArray(RaveNeuralBridge.LATENT_DIM)) }
    var raveInfUs by remember { mutableLongStateOf(0L) }
    var raveInjected by remember { mutableStateOf(false) }
    var raveError by remember { mutableStateOf("") }

    fun runInferenceAndInject(selectEngine: Boolean = false) {
        val params = RaveControlParams(
            archetype = raveArchetype,
            timbre = raveTimbre / 100f,
            brightness = raveBrightness / 100f,
            morph = raveMorph / 100f,
            warmth = raveWarmth / 100f,
            jitter = raveJitter / 100f,
            harmonicTilt = raveBrightness / 100f,
            formantShift = raveTimbre / 100f,
            seed = ui.raveLatentSyncSeq + 1,
        )
        if (selectEngine) {
            ui.selectedEngineId = WorkstationSysEx.RAVE_ENGINE_ID
            feed.sysexToFirmware(WorkstationSysEx.engineSet(WorkstationSysEx.RAVE_ENGINE_ID))
        }
        val res = bridge.inferAndInject(params, trk, feed)
        raveLatent = res.latent16
        raveInfUs = res.inferenceUs
        raveAccelTag = res.acceleratorTag
        raveModelLabel = res.modelLabel
        raveInjected = res.injectedToCore
        ui.raveLatentSyncSeq++
        if (selectEngine) {
            feed.toast.show(
                "${res.acceleratorTag} → #84 RAVE-AI (${raveArchetype.label})",
                ToastCenter.Tone.OK,
                1.8,
            )
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            bridge.initialize(ctx)
        }
        raveAccelTag = bridge.activeAcceleratorTag
        raveModelLabel = bridge.loadedModelLabel
        raveIsCustom = bridge.isCustomModelLoaded
        val initRes = bridge.inferLatent(RaveControlParams(archetype = raveArchetype))
        raveLatent = initRes.latent16
        raveInfUs = initRes.inferenceUs
    }

    DisposableEffect(bridge) {
        onDispose { bridge.close() }
    }

    val tflitePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val fileName = resolveUriDisplayName(uri, "custom_rave.tflite")
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Cannot read selected .tflite")
            if (!bridge.loadCustomModelBytes(ctx, bytes, fileName)) {
                error(bridge.lastError ?: "Invalid .tflite file")
            }
            raveError = ""
            raveAccelTag = bridge.activeAcceleratorTag
            raveModelLabel = bridge.loadedModelLabel
            raveIsCustom = bridge.isCustomModelLoaded
            runInferenceAndInject(selectEngine = false)
            feed.toast.show("RAVE .tflite loaded: $fileName (${bridge.activeAcceleratorTag})", ToastCenter.Tone.OK, 2.0)
        }.onFailure { ex ->
            val msg = ex.message ?: "TFLite import failed"
            raveError = msg
            feed.toast.show("TFLite error: $msg", ToastCenter.Tone.NEUTRAL, 2.2)
        }
    }

    V100Card {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            V100SectionHeader("#84 RAVE-AI NEURAL LATENT", violet)
            val npuCaps = remember { HexagonAiCompanion.detectCapabilities() }
            val npuBadgeCol = if (npuCaps.raveNpu64hEnabled) violet else Color(0xFF94A3B8)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(npuBadgeCol.copy(alpha = 0.16f))
                        .border(1.dp, npuBadgeCol.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                        .testTag("rave-npu-tier-badge"),
                ) {
                    BasicText(
                        if (npuCaps.raveNpu64hEnabled) "64H · ${npuCaps.npuTier.badge}" else "NPU REQUIRED — OFF",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = npuBadgeCol),
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(violet.copy(alpha = 0.18f))
                        .border(1.dp, violet.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("rave-accel-badge"),
                ) {
                    BasicText(
                        if (raveInfUs > 0L) "$raveAccelTag · ${raveInfUs}us" else raveAccelTag,
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = violet),
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(violet)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        tflitePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("rave-import-tflite"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "IMPORT .TFLITE MODEL",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color.White),
                    maxLines = 1,
                )
            }
            if (raveIsCustom) {
                V100MiniBtn("BUILT-IN", "rave-reset-tflite") {
                    bridge.resetToBuiltInModel(ctx)
                    raveAccelTag = bridge.activeAcceleratorTag
                    raveModelLabel = bridge.loadedModelLabel
                    raveIsCustom = false
                    raveError = ""
                    runInferenceAndInject(selectEngine = false)
                }
            }
        }

        BasicText(
            "Model: $raveModelLabel · Track T${trk + 1} · ${if (raveInjected) "LIVE LATENT LOCKED" else "READY"}",
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (raveError.isNotEmpty()) {
            BasicText(
                raveError,
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.recGlyph),
                maxLines = 2,
            )
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (arch in RaveArchetype.entries) {
                val active = raveArchetype == arch
                Box(
                    Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) violet else Palette.sheetRaised)
                        .border(1.dp, if (active) violet else Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            raveArchetype = arch
                            runInferenceAndInject(selectEngine = false)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("rave-archetype-${arch.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        arch.label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11f),
                            color = if (active) Color.White else Palette.sheetText,
                        ),
                    )
                }
            }
        }

        V100SliderRow("Timbre", raveTimbre, 0f..100f, "$raveTimbre%", violet, "rave-timbre") { v ->
            raveTimbre = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Brightness", raveBrightness, 0f..100f, "$raveBrightness%", violet, "rave-brightness") { v ->
            raveBrightness = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Morph", raveMorph, 0f..100f, "$raveMorph%", cyan, "rave-morph") { v ->
            raveMorph = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Warmth", raveWarmth, 0f..100f, "$raveWarmth%", cyan, "rave-warmth") { v ->
            raveWarmth = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Jitter", raveJitter, 0f..100f, "$raveJitter%", Palette.orange, "rave-jitter") { v ->
            raveJitter = v
            runInferenceAndInject(selectEngine = false)
        }

        // 16-D Latent vector meter
        Row(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0B0E14))
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (i in 0 until RaveNeuralBridge.LATENT_DIM) {
                val v = raveLatent.getOrElse(i) { 0f }
                val frac = (abs(v) / 3.0f).coerceIn(0.08f, 1.0f)
                val barCol = if (v >= 0f) violet else cyan
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(frac)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barCol.copy(alpha = if (i < 8) 0.92f else 0.55f))
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(violet.copy(alpha = 0.18f))
                .border(1.dp, violet.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                .clickable(remember { MutableInteractionSource() }, null) {
                    runInferenceAndInject(selectEngine = true)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                .testTag("rave-inject-btn"),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "SELECT #84 RAVE-AI & INJECT LATENT",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color.White),
                maxLines = 1,
            )
        }
    }
}

/**
 * Shared crisp 32-node Hexagon NPU `Neural-INR` wavetable preview & `WAVE / 3D-WT / SPEC / XY`
 * visualizer card embedded in both `MB/NN` and `DSP/AI` Sound Lab tabs.
 */
@Composable
fun HexagonNeuralWtPreviewCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    style: AiStyle,
    profile: AiTimbreLatentProfile,
    ddsModalGain: Int,
    aiCaps: AiCapabilities,
    tagPrefix: String,
) {
    val haptic = LocalHapticFeedback.current
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val trk = ui.activePart.coerceIn(0, 7)
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent

    val autoWt = remember(style, profile) { synthesizeHexNeuralWt32(style, profile) }
    val hasCustomWt = ui.hexNeuralWt.any { abs(it) > 0.001f }
    val wt32 = if (hasCustomWt) ui.hexNeuralWt else autoWt
    var liveAccelTag by remember { mutableStateOf(aiCaps.backend.badge) }
    var lastInfUs by remember { mutableLongStateOf(0L) }

    V100Card {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            V100SectionHeader("HEXAGON NEURAL-INR 32-NODE WT", cyan)
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(cyan.copy(alpha = 0.14f))
                    .border(1.dp, cyan.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                BasicText(
                    if (lastInfUs > 0L) "$liveAccelTag · ${lastInfUs}us" else liveAccelTag,
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    maxLines = 1,
                )
            }
        }

        V100SegmentedRow(
            title = "Osc View",
            options = OSC_VIEW_LABELS,
            selected = ui.oscViewMode.coerceIn(0, 3),
            tagPrefix = "$tagPrefix-osc-view",
            accent = cyan,
        ) { mode ->
            ui.oscViewMode = mode
            feed.sysexToFirmware(WorkstationSysEx.setOscViewMode(trk, mode))
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF070C10))
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                .pointerInput(trk, autoWt) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun applyDrag(xPx: Float, yPx: Float) {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val idx = ((xPx / w) * 31f).roundToInt().coerceIn(0, 31)
                            val amp = (1f - (yPx / h) * 2f).coerceIn(-1f, 1f)
                            val base = if (ui.hexNeuralWt.any { abs(it) > 0.001f }) ui.hexNeuralWt else autoWt
                            val copy = base.copyOf()
                            copy[idx] = amp
                            ui.hexNeuralWt = copy
                        }
                        applyDrag(down.position.x, down.position.y)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull() ?: break
                            if (!ch.pressed) break
                            applyDrag(ch.position.x, ch.position.y)
                            ch.consume()
                        }
                    }
                }
                .testTag("$tagPrefix-wt-canvas"),
        ) {
            Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
                val w = size.width
                val h = size.height
                val midY = h * 0.5f
                drawLine(Color(0xFF1D2830), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())
                when (ui.oscViewMode.coerceIn(0, 3)) {
                    1 -> {
                        // 3D-WT stacked wavetable slices
                        for (slice in 4 downTo 0) {
                            val yOff = (slice - 2) * (h * 0.085f)
                            val xInset = slice * (w * 0.025f)
                            val span = (w - xInset * 2f).coerceAtLeast(1f)
                            val alpha = (0.28f + (4 - slice) * 0.16f).coerceIn(0f, 1f)
                            val path = Path()
                            for (i in wt32.indices) {
                                val x = xInset + (i / 31f) * span
                                val damp = 1f - slice * 0.08f
                                val y = midY + yOff - wt32[i] * damp * (h * 0.28f)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, cyan.copy(alpha = alpha), style = Stroke(width = (1.8f - slice * 0.15f).dp.toPx(), cap = StrokeCap.Round))
                        }
                    }
                    2 -> {
                        // SPEC: 16 harmonic magnitude bars via DFT on 32-node wt
                        val mags = FloatArray(16) { k ->
                            val harm = k + 1
                            var re = 0f
                            var im = 0f
                            for (n in wt32.indices) {
                                val ang = 2f * PI.toFloat() * harm * n / 32f
                                re += wt32[n] * cos(ang)
                                im -= wt32[n] * sin(ang)
                            }
                            hypot(re, im) / 16f
                        }
                        val peakMag = mags.maxOrNull()?.coerceAtLeast(0.05f) ?: 1f
                        val barW = (w / 16f) * 0.65f
                        val stepW = w / 16f
                        for (k in 0 until 16) {
                            val norm = (mags[k] / peakMag).coerceIn(0.04f, 1f)
                            val bh = norm * (h - 4f)
                            drawRoundRect(
                                color = if (k < 4) cyan else accent,
                                topLeft = Offset(k * stepW + (stepW - barW) * 0.5f, h - bh),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(2.dp.toPx()),
                            )
                        }
                    }
                    3 -> {
                        // XY quadrature Lissajous phase trace
                        val cx = w * 0.5f
                        val cy = h * 0.5f
                        val r = minOf(cx, cy) * 0.88f
                        val path = Path()
                        for (i in 0..32) {
                            val idx = i % 32
                            val x = cx + wt32[idx] * r
                            val y = cy - wt32[(idx + 8) % 32] * r
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawCircle(Color(0xFF1A252D), r, Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                        drawPath(path, cyan, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    else -> {
                        // WAVE: 32-node smooth waveform & control points
                        val path = Path()
                        for (i in wt32.indices) {
                            val x = (i / 31f) * w
                            val y = midY - wt32[i].coerceIn(-1f, 1f) * (h * 0.44f)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, cyan, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        for (i in wt32.indices) {
                            val x = (i / 31f) * w
                            val y = midY - wt32[i].coerceIn(-1f, 1f) * (h * 0.44f)
                            drawCircle(accent, radius = 2.2.dp.toPx(), center = Offset(x, y))
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cyan.copy(alpha = 0.16f))
                    .border(1.dp, cyan.copy(alpha = 0.60f), RoundedCornerShape(8.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        ui.hexNeuralWt = wt32.copyOf()
                        feed.sysexToFirmware(WorkstationSysEx.pushHexagonNeuralWt(trk, wt32, ddsModalGain))
                        feed.toast.show("Streamed Hexagon WT → T${trk + 1} Core", ToastCenter.Tone.OK, 1.5)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("$tagPrefix-stream-wt-btn"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "Stream Hexagon WT → Core",
                    Modifier.padding(horizontal = 6.dp),
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    maxLines = 1,
                )
            }

            V100MiniBtn("SYNC NPU", "$tagPrefix-regen-wt-btn") {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                scope.launch {
                    val res = withContext(Dispatchers.Default) {
                        val runner = HexagonQnnRunner.shared
                        if (runner.loadedModelChecksumHex == null) {
                            runner.initialize(ctx)
                        }
                        val l4 = FloatArray(4) { idx ->
                            ((profile.latent8.getOrElse(idx) { 64 } - 64) / 63f).coerceIn(-1f, 1f)
                        }
                        runner.generateNeuralWavetable32(
                            modelId = style.ordinal,
                            morph = profile.formantShift * 100 / 127,
                            drive = profile.nnDrive,
                            latent4 = l4,
                            seed = trk + 1,
                        )
                    }
                    ui.hexNeuralWt = res.nodes32
                    liveAccelTag = res.acceleratorTag
                    lastInfUs = res.inferenceUs
                    feed.sysexToFirmware(WorkstationSysEx.pushHexagonNeuralWt(trk, res.nodes32, ddsModalGain))
                }
            }
        }
    }
}
