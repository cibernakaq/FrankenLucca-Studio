// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Offline NPU Studio Forge — Flagship Compose Card inside DECK > DSP/AI (UserDspAndAiPanel).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import com.quixotic7.remotefm1.data.WorkspaceStorage
import com.quixotic7.remotefm1.forge.ForgeDeviceGuard
import com.quixotic7.remotefm1.forge.ForgeLoadTarget
import com.quixotic7.remotefm1.forge.ForgeModelKind
import com.quixotic7.remotefm1.forge.ForgeModelManifest
import com.quixotic7.remotefm1.forge.ForgeModelPackImporter
import com.quixotic7.remotefm1.forge.ForgeOneShotRequest
import com.quixotic7.remotefm1.forge.ForgeSingingRequest
import com.quixotic7.remotefm1.forge.ForgeWavExporter
import com.quixotic7.remotefm1.forge.InstalledForgePack
import com.quixotic7.remotefm1.forge.LiteRtForgeBackend
import com.quixotic7.remotefm1.forge.NpuForgeRunner
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NpuForgeDeckCard(
    feed: PanelFeed,
    ui: FaceplateUi,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val caps = remember { HexagonAiCompanion.detectCapabilities() }
    val runner = remember(ctx) { NpuForgeRunner(LiteRtForgeBackend(ctx)) }
    val cancelFlag = remember { AtomicBoolean(false) }

    var mode by remember { mutableStateOf(ForgeModelKind.P5_ONESHOT) }
    var packs by remember { mutableStateOf(ForgeModelPackImporter.scanInstalledPacks(ctx)) }
    var selectedPack by remember { mutableStateOf<InstalledForgePack?>(packs.firstOrNull()) }
    var pendingLicensePack by remember { mutableStateOf<InstalledForgePack?>(null) }
    var steps by remember { mutableIntStateOf(4) }
    var target by remember { mutableStateOf(ForgeLoadTarget.SAMPLE) }
    var slot by remember { mutableIntStateOf(0) }
    var p5Prompt by remember { mutableStateOf("warm metallic pluck") }
    var p5Seed by remember { mutableStateOf("1337") }
    var p6Lyrics by remember { mutableStateOf("la lu le") }
    var p6MidiNote by remember { mutableIntStateOf(60) }
    var p6Bpm by remember { mutableIntStateOf(120) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var probeReport by remember { mutableStateOf<com.quixotic7.remotefm1.forge.SiliconProbeReport?>(null) }
    var statusText by remember {
        mutableStateOf(
            if (caps.hasLiteRt) "Ready — LiteRT GPU (ML Drift) + CPU XNNPACK active; import or download a pack"
            else "NPU REQUIRED — OFF (CPU/GPU fallback if pack imported)"
        )
    }

    val zipImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            statusText = "Importing model pack..."
            runCatchingCancellable {
                withContext(Dispatchers.IO) {
                    ForgeModelPackImporter.importZipFromUri(ctx, uri) { msg ->
                        statusText = msg
                    }
                }
            }.onSuccess { installed ->
                packs = ForgeModelPackImporter.scanInstalledPacks(ctx)
                selectedPack = installed
                if (!installed.licenseAccepted) pendingLicensePack = installed
                statusText = "Imported ${installed.manifest.displayName} (${installed.manifest.licenseSpdx})"
            }.onFailure { ex ->
                statusText = "Import failed: ${ex.message}"
            }
            busy = false
        }
    }

    val treeImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            statusText = "Copying model folder..."
            runCatchingCancellable {
                withContext(Dispatchers.IO) {
                    ForgeModelPackImporter.importTreeFromUri(ctx, uri) { msg ->
                        statusText = msg
                    }
                }
            }.onSuccess { installed ->
                packs = ForgeModelPackImporter.scanInstalledPacks(ctx)
                selectedPack = installed
                if (!installed.licenseAccepted) pendingLicensePack = installed
                statusText = "Imported ${installed.manifest.displayName}"
            }.onFailure { ex ->
                statusText = "Folder import failed: ${ex.message}"
            }
            busy = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.sheetRaised)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "STUDIO FORGE (AI · GPU/NPU)",
                style = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.ui, fontWeight = FontWeight.Bold, fontSize = 13.sp),
            )
            val badgeActive = probeReport != null || caps.hasLiteRt || caps.forgeNpuAccelEnabled
            val badgeLabel = probeReport?.activeHardwareSummary()
                ?: if (caps.hasLiteRt) "GPU · ML DRIFT" else caps.forgeNpuBackendLabel
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (badgeActive) Palette.sheetAccent.copy(alpha = 0.22f) else Palette.sheetBorder)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                BasicText(
                    text = badgeLabel,
                    style = TextStyle(
                        color = if (badgeActive) Palette.sheetAccent else Palette.sheetMuted,
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                    ),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ForgeChip("ONE-SHOT (P5)", mode == ForgeModelKind.P5_ONESHOT) {
                mode = ForgeModelKind.P5_ONESHOT
                selectedPack = packs.firstOrNull { it.manifest.kind == mode } ?: selectedPack
            }
            ForgeChip("SINGING (P6)", mode == ForgeModelKind.P6_SINGING) {
                mode = ForgeModelKind.P6_SINGING
                selectedPack = packs.firstOrNull { it.manifest.kind == mode } ?: selectedPack
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ForgeChip("IMPORT .ZIP (SAF)", false) { if (!busy) zipImportLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
            ForgeChip("IMPORT FOLDER (SAF)", false) { if (!busy) treeImportLauncher.launch(null) }
            ForgeChip(
                if (mode == ForgeModelKind.P5_ONESHOT) "DL P5 (GITHUB)" else "DL P6 (GITHUB)",
                true,
            ) {
                if (busy) return@ForgeChip
                val specId = if (mode == ForgeModelKind.P5_ONESHOT) "forge-oneshot-microflow-v1" else "forge-singing-microdiff-v1"
                val spec = com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.specForId(specId) ?: return@ForgeChip
                cancelFlag.set(false)
                busy = true
                progress = 0.05f
                statusText = "Downloading ${spec.title}..."
                scope.launch {
                    runCatchingCancellable {
                        withContext(Dispatchers.IO) {
                            val root = File(WorkspaceStorage.defaultRoot(ctx), "data/ai_models")
                            com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.downloadAndInstall(
                                aiModelsRoot = root,
                                spec = spec,
                                onProgress = { p, msg -> progress = p; statusText = msg },
                                isCancelled = { cancelFlag.get() },
                            )
                        }
                    }.onSuccess {
                        packs = ForgeModelPackImporter.scanInstalledPacks(ctx)
                        selectedPack = packs.firstOrNull { it.manifest.packId == spec.id }
                        if (selectedPack != null && !selectedPack!!.licenseAccepted) pendingLicensePack = selectedPack
                        statusText = "Installed ${spec.title} (${spec.licenseSpdx})"
                        progress = 1f
                    }.onFailure { ex ->
                        statusText = "Download failed: ${ex.message}"
                        progress = 0f
                    }
                    busy = false
                }
            }
            ForgeChip("DL P7 (GROOVE)", false) {
                if (busy) return@ForgeChip
                val spec = com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.specForId("symbolic-groove-v2") ?: return@ForgeChip
                cancelFlag.set(false)
                busy = true
                progress = 0.05f
                statusText = "Downloading ${spec.title}..."
                scope.launch {
                    runCatchingCancellable {
                        withContext(Dispatchers.IO) {
                            val root = File(WorkspaceStorage.defaultRoot(ctx), "data/ai_models")
                            com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.downloadAndInstall(
                                aiModelsRoot = root,
                                spec = spec,
                                onProgress = { p, msg -> progress = p; statusText = msg },
                                isCancelled = { cancelFlag.get() },
                            )
                        }
                    }.onSuccess {
                        packs = ForgeModelPackImporter.scanInstalledPacks(ctx)
                        statusText = "Installed ${spec.title} (${spec.licenseSpdx}) — active in AI SEQ"
                        progress = 1f
                    }.onFailure { ex ->
                        statusText = "P7 download failed: ${ex.message}"
                        progress = 0f
                    }
                    busy = false
                }
            }
            ForgeChip("VERIFY PACK", false) {
                val p = selectedPack
                if (p == null) {
                    statusText = "Select or download a pack first"
                    return@ForgeChip
                }
                scope.launch {
                    val msg = withContext(Dispatchers.IO) {
                        val bad = p.manifest.files.firstOrNull { mf ->
                            !ForgeModelManifest.verifyTfl3File(File(p.directory, mf.path))
                        }
                        if (bad != null) "INVALID TFL3: ${bad.path}"
                        else "OK: ${p.manifest.packId} TFL3 valid (${caps.forgeNpuBackendLabel})"
                    }
                    statusText = msg
                }
            }
            ForgeChip("REFRESH", false) {
                packs = ForgeModelPackImporter.scanInstalledPacks(ctx)
                if (selectedPack == null) selectedPack = packs.firstOrNull()
                statusText = "${packs.size} pack(s) in data/ai_models/"
            }
        }

        val matchingPacks = packs.filter { it.manifest.kind == mode }
        if (matchingPacks.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                matchingPacks.forEach { p ->
                    ForgeChip(p.manifest.displayName, selectedPack?.manifest?.packId == p.manifest.packId) {
                        selectedPack = p
                        if (!p.licenseAccepted) pendingLicensePack = p
                    }
                }
            }
        }

        pendingLicensePack?.let { lp ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetBorder.copy(alpha = 0.45f))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = "External pack license: ${lp.manifest.licenseSpdx}. ${lp.manifest.licenseNotice}",
                    style = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.ui, fontSize = 11.sp),
                )
                ForgeChip("ACCEPT LICENSE", true) {
                    ForgeModelPackImporter.acceptLicense(ctx, lp.manifest.packId)
                    packs = ForgeModelPackImporter.scanInstalledPacks(ctx)
                    selectedPack = packs.firstOrNull { it.manifest.packId == lp.manifest.packId }
                    pendingLicensePack = null
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ForgeLoadTarget.entries.forEach { t ->
                ForgeChip(t.label, target == t) { target = t }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("SLOT:", style = TextStyle(color = Palette.sheetMuted, fontFamily = RfmFonts.hardware, fontSize = 11.sp))
            (0..3).forEach { s ->
                ForgeChip("${s + 1}", slot == s) { slot = s }
            }
            BasicText("STEPS:", style = TextStyle(color = Palette.sheetMuted, fontFamily = RfmFonts.hardware, fontSize = 11.sp))
            listOf(2, 4, 6, 8).forEach { st ->
                ForgeChip("$st", steps == st) { steps = st }
            }
        }
        val activeKind = selectedPack?.manifest?.kind ?: mode
        if (activeKind == ForgeModelKind.P5_ONESHOT) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(
                    value = p5Prompt,
                    onValueChange = { p5Prompt = it.take(80) },
                    singleLine = true,
                    textStyle = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.ui, fontSize = 11.sp),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(Palette.sheetBorder.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 6.dp),
                )
                ForgeChip("SEED $p5Seed", false) { p5Seed = ((System.nanoTime() xor 0x5A3C9EL) and 0xFFFFL).toString() }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(
                    value = p6Lyrics,
                    onValueChange = { p6Lyrics = it.take(64) },
                    singleLine = true,
                    textStyle = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.ui, fontSize = 11.sp),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(Palette.sheetBorder.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 6.dp),
                )
                ForgeChip("N:$p6MidiNote", false) { p6MidiNote = if (p6MidiNote >= 72) 48 else p6MidiNote + 2 }
                ForgeChip("${p6Bpm}BPM", false) { p6Bpm = if (p6Bpm >= 160) 80 else p6Bpm + 20 }
            }
        }

        if (busy || progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Palette.sheetBorder),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(6.dp)
                        .background(Palette.sheetAccent),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ForgeChip(if (busy) "RUNNING..." else "GENERATE", !busy && selectedPack != null) {
                val pack = selectedPack
                if (busy || pack == null) return@ForgeChip
                if (!ForgeModelPackImporter.isLicenseAccepted(ctx, pack.manifest.packId)) {
                    pendingLicensePack = pack
                    return@ForgeChip
                }
                val guard = ForgeDeviceGuard.checkDevice(ctx, pack.manifest.estimatedPeakRamMb)
                if (!guard.allowed) {
                    statusText = guard.reason
                    return@ForgeChip
                }
                if (guard.shouldPausePlayback) {
                    feed.sysexToFirmware(WorkstationSysEx.forgePausePlayback())
                }
                cancelFlag.set(false)
                busy = true
                progress = 0f
                scope.launch {
                    runCatchingCancellable {
                        withContext(Dispatchers.IO) {
                            val seedNum = p5Seed.toLongOrNull() ?: 1337L
                            val clampedSt = steps.coerceIn(ForgeModelManifest.MIN_STEPS, ForgeModelManifest.MAX_STEPS)
                            val gen = if (pack.manifest.kind == ForgeModelKind.P5_ONESHOT) {
                                runner.runP5OneShotPrompt(
                                    pack.manifest, pack.directory,
                                    ForgeOneShotRequest(prompt = p5Prompt, seed = seedNum, steps = clampedSt),
                                    cancelFlag,
                                ) { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                            } else {
                                runner.runP6SingingLyrics(
                                    pack.manifest, pack.directory,
                                    ForgeSingingRequest(lyrics = p6Lyrics, baseMidiNote = p6MidiNote, bpm = p6Bpm, seed = seedNum, steps = clampedSt),
                                    cancelFlag,
                                ) { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                            }
                            val wavBytes = ForgeWavExporter.encodePcm16Wav(gen.pcm, channels = 1, sampleRate = ForgeWavExporter.SAMPLE_RATE_44K, rootMidiNote = 60)
                            val fname = "forge_${System.currentTimeMillis() % 1_000_000L}.wav"
                            val samplesDir = File(WorkspaceStorage.defaultRoot(ctx), "data/samples")
                            ForgeWavExporter.writeToWorkspace(samplesDir, fname, wavBytes)
                            // v5.48: also mirror into active SAF_USER_TREE if configured
                            if (WorkspaceStorage.mode(ctx) == com.quixotic7.remotefm1.data.WorkspaceMode.SAF_USER_TREE) {
                                runCatching {
                                    WorkspaceStorage.activeTree(ctx)?.write("data/samples/$fname", wavBytes)
                                }
                            }
                            val payload = ForgeWavExporter.buildAutoLoadSysexPayload(target, slot, fname)
                            feed.sysexToFirmware(WorkstationSysEx.forgeAutoLoadWav(payload))
                            fname to gen.delegateUsed.label
                        }
                    }.onSuccess { (fname, del) ->
                        statusText = "Loaded $fname -> ${target.label} slot ${slot + 1} ($del)"
                        progress = 1f
                    }.onFailure { ex ->
                        statusText = if (ex is InterruptedException) "Cancelled" else "Forge error: ${ex.message}"
                        progress = 0f
                    }
                    busy = false
                }
            }
            if (busy) {
                ForgeChip("CANCEL", false) { cancelFlag.set(true) }
            }
        }

        BasicText(
            text = statusText,
            style = TextStyle(color = Palette.sheetMuted, fontFamily = RfmFonts.hardware, fontSize = 10.sp),
        )

        // v5.56 1-Tap Dual Silicon Delegate Probe (pure-INT8 + FP32 comparison + NativeLog) + Copy Report
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ForgeChip("PROBE SILICON", false) {
                if (busy) return@ForgeChip
                busy = true
                statusText = "Probing INT8 + FP32 NPU / GPU / CPU..."
                scope.launch {
                    val rep = withContext(Dispatchers.IO) {
                        val int8File = File(ctx.cacheDir, "probe_int8.tflite")
                        runCatching {
                            ctx.assets.open("forge/probe_int8.tflite").use { inp ->
                                int8File.outputStream().use { out -> inp.copyTo(out) }
                            }
                        }
                        val fp32Candidate = selectedPack?.let { p ->
                            p.manifest.files.firstOrNull()?.let { File(p.directory, it.path) }
                        }?.takeIf { it.isFile } ?: run {
                            val probeFile = File(ctx.cacheDir, "probe_identity.tflite")
                            runCatching {
                                ctx.assets.open("forge/probe_identity.tflite").use { inp ->
                                    probeFile.outputStream().use { out -> inp.copyTo(out) }
                                }
                            }
                            probeFile
                        }
                        LiteRtForgeBackend(ctx).probeAcceleratorsDual(int8File, fp32Candidate, inputSize = 16)
                    }
                    probeReport = rep
                    statusText = "INT8 " + rep.results.joinToString(" | ") { r ->
                        "${r.delegate.label}:${if (r.available) "OK ${r.inferMs}ms" else "OFF"}"
                    }
                    busy = false
                }
            }
            if (probeReport != null) {
                ForgeChip("COPY REPORT", true) {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("FrankenLucca Silicon Probe", probeReport!!.formatClipboardText()))
                    statusText = "Probe report copied to clipboard"
                }
            }
        }
        probeReport?.let { rep ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetBackground.copy(alpha = 0.65f))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BasicText(
                    text = "SoC: ${rep.socLabel} · ${rep.modelUsed}",
                    style = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                )
                if (rep.preloadDiag.isNotBlank()) {
                    BasicText(
                        text = "Preload: ${rep.preloadDiag}",
                        style = TextStyle(color = Palette.sheetMuted, fontFamily = RfmFonts.mono, fontSize = 8.5.sp),
                    )
                }
                if (rep.vendorLibsDiag.isNotBlank()) {
                    BasicText(
                        text = "Libs: ${rep.vendorLibsDiag}",
                        style = TextStyle(color = Palette.sheetMuted, fontFamily = RfmFonts.mono, fontSize = 8.5.sp),
                    )
                }
                rep.results.forEach { r ->
                    val line = if (r.available) "${r.delegate.label}: OK (${r.compileMs}ms cmp, ${r.inferMs}ms inf)"
                               else "${r.delegate.label}: OFF — ${r.detail}"
                    BasicText(
                        text = line,
                        style = TextStyle(
                            color = if (r.available) Palette.sheetAccent else Palette.sheetMuted,
                            fontFamily = RfmFonts.mono,
                            fontSize = 9.5.sp,
                        ),
                    )
                }
                val npuRes = rep.results.firstOrNull { it.delegate == com.quixotic7.remotefm1.forge.ForgeDelegate.NPU }
                val gpuRes = rep.results.firstOrNull { it.delegate == com.quixotic7.remotefm1.forge.ForgeDelegate.GPU && it.available }
                if (npuRes != null && !npuRes.available && gpuRes != null) {
                    BasicText(
                        text = "Note: GPU ML Drift (${gpuRes.inferMs}ms) is active primary; direct QNN NPU requires proprietary vendor libs not bundled in GPL-3.0 APKs.",
                        style = TextStyle(color = Palette.sheetAccent, fontFamily = RfmFonts.mono, fontSize = 8.5.sp),
                    )
                }
                if (rep.fp32Summary.isNotBlank()) {
                    BasicText(
                        text = "FP32: ${rep.fp32Summary}",
                        style = TextStyle(color = Palette.sheetMuted, fontFamily = RfmFonts.mono, fontSize = 8.5.sp),
                    )
                }
                if (rep.nativeLogLines.isNotEmpty()) {
                    BasicText(
                        text = "NativeLog (last ${minOf(4, rep.nativeLogLines.size)} of ${rep.nativeLogLines.size}; full in COPY):",
                        style = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                    )
                    rep.nativeLogLines.takeLast(4).forEach { ln ->
                        BasicText(
                            text = ln,
                            style = TextStyle(color = Palette.sheetMuted, fontFamily = RfmFonts.mono, fontSize = 8.sp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForgeChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) Palette.sheetAccent else Palette.sheetBorder.copy(alpha = 0.65f))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (active) Palette.sheetBackground else Palette.sheetText,
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
            ),
        )
    }
}
