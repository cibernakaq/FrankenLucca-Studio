// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Sound Lab > AI SEQ panel:
//   - GROOVE2G: INT8 neural micro-timing (-24..+24 ticks) & velocity (1..127) humanizer
//   - INPAINT: Scale-aware masked melody/rhythm filler preserving unmasked steps bit-for-bit
package com.quixotic7.remotefm1.ui.faceplate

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow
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
import androidx.compose.ui.draw.clip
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
import com.quixotic7.remotefm1.ai.AiSeqMode
import com.quixotic7.remotefm1.ai.AiSeqScale
import com.quixotic7.remotefm1.ai.AiSeqStep
import com.quixotic7.remotefm1.ai.GrooveStyle
import com.quixotic7.remotefm1.ai.SymbolicGrooveBridge
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSysExReply
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val AI_SEQ_ROOT_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

private fun formatStepNoteLabel(note: Int): String {
    if (note !in 0..127) return "--"
    val oct = (note / 12) - 1
    return "${AI_SEQ_ROOT_NAMES[note % 12]}$oct"
}

private fun defaultSeedPattern16(rootPc: Int): List<AiSeqStep> {
    val base = 60 + ((rootPc % 12) + 12) % 12
    val templateNotes = intArrayOf(base, -1, base + 7, -1, base + 3, -1, base + 10, base + 7, base, -1, -1, -1, -1, -1, -1, -1)
    val templateVels = intArrayOf(112, 0, 92, 0, 102, 0, 88, 96, 108, 0, 0, 0, 0, 0, 0, 0)
    return List(16) { i ->
        val n = templateNotes[i]
        val v = templateVels[i]
        AiSeqStep(index = i, note = n, vel = v, accent = v >= 108)
    }
}

/** Sends all 16 previewed [steps] to [trk] on the firmware step sequencer (`ED_TRACK_STEP` 0x1E). */
fun commitAiSeqStepsToFirmware(
    trk: Int,
    steps: List<AiSeqStep>,
    sendSysEx: (ByteArray) -> Boolean,
): List<ByteArray> {
    val t = trk.coerceIn(0, 7)
    val frames = ArrayList<ByteArray>(steps.size)
    for (step in steps) {
        val active = step.isActive
        val frame = PresetCatalog.buildTrackStepSetFrame(
            trk = t,
            stepIndex = step.index.coerceIn(0, 63),
            noteCount = if (active) 1 else 0,
            notes = listOf(if (active) step.note.coerceIn(0, 127) else 60, 0, 0, 0),
            time = if (active) 0 else 2, // 0 = NOTE, 2 = REST
            flags = (if (step.accent) 1 else 0) or (if (step.slide) 2 else 0),
            vel = if (active) step.vel.coerceIn(1, 127) else 100,
            hitMask = 0,
            accMask = 0,
            chance = 100,
            ratchet = 1,
            nudge = (step.nudge / 3).coerceIn(-8, 7),
            cond = 0,
        )
        sendSysEx(frame)
        frames.add(frame)
    }
    return frames
}

@Composable
fun SoundLabAiSeqPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val bridge = remember { SymbolicGrooveBridge.shared }
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent
    val trk = ui.activePart.coerceIn(0, 7)

    var mode by remember { mutableStateOf(AiSeqMode.GROOVE2G) }
    var style by remember { mutableStateOf(GrooveStyle.MPC_SWING) }
    var strength by remember { mutableIntStateOf(72) }
    var density by remember { mutableIntStateOf(68) }
    var rootPc by remember { mutableIntStateOf(0) }
    var scale by remember { mutableStateOf(AiSeqScale.MINOR) }
    var maskStart by remember { mutableIntStateOf(8) }
    var maskEnd by remember { mutableIntStateOf(15) }
    var seed by remember { mutableIntStateOf(1) }

    var baseSteps by remember { mutableStateOf(defaultSeedPattern16(0)) }
    var previewSteps by remember { mutableStateOf(defaultSeedPattern16(0)) }
    var accelBadge by remember { mutableStateOf(bridge.activeAcceleratorTag) }
    var inferenceUs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var playStep by remember { mutableIntStateOf(-1) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(ctx) {
        val tag = withContext(Dispatchers.Default) {
            bridge.initialize(ctx.applicationContext)
        }
        accelBadge = tag
    }

    // Sync initial 16 steps from active firmware track
    LaunchedEffect(trk) {
        for (s in 0 until 16) {
            feed.sysexToFirmware(PresetCatalog.buildTrackStepQueryFrame(trk, s))
        }
    }

    DisposableEffect(trk) {
        val prev = feed.telemPoller.onPresetReply
        feed.telemPoller.onPresetReply = { reply ->
            prev?.invoke(reply)
            if (reply is PresetSysExReply.StepStateReply && reply.trk == trk && reply.stepIndex in 0..15) {
                val idx = reply.stepIndex
                val active = reply.time != 2 && reply.noteCount > 0 && (reply.notes.firstOrNull() ?: -1) in 0..127
                val noteVal = if (active) reply.notes.first().coerceIn(0, 127) else -1
                val velVal = if (active) reply.vel.coerceIn(1, 127) else 0
                val updated = baseSteps.toMutableList()
                updated[idx] = AiSeqStep(
                    index = idx,
                    note = noteVal,
                    vel = velVal,
                    nudge = (reply.nudge.coerceIn(-8, 7) * 3),
                    accent = (reply.flags and 1) != 0,
                    slide = (reply.flags and 2) != 0,
                    inpainted = false,
                )
                baseSteps = updated
            }
        }
        onDispose {
            feed.telemPoller.onPresetReply = prev
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            playJob?.cancel()
            playJob = null
        }
    }

    fun recomputePreview() {
        when (mode) {
            AiSeqMode.GROOVE2G -> {
                val res = bridge.humanizeGroove(
                    steps = baseSteps,
                    style = style,
                    strength = strength,
                    seed = seed,
                )
                previewSteps = res.steps
                accelBadge = res.acceleratorTag
                inferenceUs = res.inferenceUs
            }
            AiSeqMode.INPAINT -> {
                val lo = minOf(maskStart, maskEnd).coerceIn(0, 15)
                val hi = maxOf(maskStart, maskEnd).coerceIn(0, 15)
                val res = bridge.inpaintSteps(
                    steps = baseSteps,
                    maskStart = lo,
                    maskEnd = hi,
                    rootPc = rootPc,
                    scale = scale,
                    density = density,
                    seed = seed,
                )
                previewSteps = res.steps
                accelBadge = res.acceleratorTag
                inferenceUs = res.inferenceUs
            }
        }
    }

    LaunchedEffect(mode, style, strength, density, rootPc, scale, maskStart, maskEnd, seed, baseSteps) {
        recomputePreview()
    }

    fun stopPreviewPlayback() {
        playJob?.cancel()
        playJob = null
        isPlaying = false
        playStep = -1
        feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(2))
    }

    fun togglePreviewPlayback() {
        if (isPlaying) {
            stopPreviewPlayback()
            return
        }
        // v5.55: Audition the ACTUAL previewed buffer inside Core (no destructive overwrite with aiSeqGenerateC11!)
        isPlaying = true
        if (mode == AiSeqMode.GROOVE2G) {
            val (nudges, velOffs) = bridge.extractGrooveTensor16(baseSteps, style, strength, seed)
            val gpuActive = accelBadge.contains("GPU", ignoreCase = true)
            feed.sysexToFirmware(WorkstationSysEx.aiSeqPushGrooveTensor(gpuActive, strength, nudges, velOffs))
        }
        commitAiSeqStepsToFirmware(trk, previewSteps) { frame -> feed.sysexToFirmware(frame) }
        feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(1))
        playJob = scope.launch {
            while (isActive) {
                feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
                playStep = ui.seqIdx % 16
                delay(120L)
            }
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .testTag("ai-seq-panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ---- Header Card: Mode Switch + Accelerator Badge + Seed ----
        AiSeqCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    "AI SEQ · SYMBOLIC GROOVE",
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
                        .background(Palette.sheetRaised)
                        .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("ai-seq-accel-badge"),
                ) {
                    BasicText(
                        "$accelBadge · ${inferenceUs}µs",
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = dsp(9.5f),
                            color = cyan,
                        ),
                        maxLines = 1,
                    )
                }
            }

            // GROOVE2G vs INPAINT mode switch
            AiSeqSegmentedRow(
                title = "Mode",
                options = AiSeqMode.entries.map { it.label },
                selected = mode.ordinal,
                tagPrefix = "ai-seq-mode",
                accent = cyan,
                onSelect = { idx ->
                    mode = AiSeqMode.entries[idx]
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                },
            )

            if (mode == AiSeqMode.GROOVE2G) {
                AiSeqSegmentedRow(
                    title = "Style",
                    options = GrooveStyle.entries.map { it.shortLabel },
                    selected = style.ordinal,
                    tagPrefix = "ai-seq-style",
                    accent = accent,
                    onSelect = { idx ->
                        style = GrooveStyle.entries[idx]
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    },
                )
                AiSeqSliderRow(
                    title = "Strength",
                    value = strength,
                    range = 0f..100f,
                    display = "$strength%",
                    accent = cyan,
                    tag = "ai-seq-strength",
                    onChange = { strength = it },
                )
            } else {
                AiSeqSliderRow(
                    title = "Density",
                    value = density,
                    range = 10f..100f,
                    display = "$density%",
                    accent = cyan,
                    tag = "ai-seq-density",
                    onChange = { density = it },
                )

                // Root + Scale pills
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicText(
                        "Scale",
                        Modifier.width(78.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.ui,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = dsp(12f),
                            color = Palette.sheetText,
                        ),
                    )
                    AiSeqMiniBtn(
                        label = "ROOT ${AI_SEQ_ROOT_NAMES[rootPc]}",
                        tag = "ai-seq-root",
                        modifier = Modifier.weight(0.75f),
                    ) {
                        rootPc = (rootPc + 1) % 12
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    AiSeqMiniBtn(
                        label = scale.displayName,
                        tag = "ai-seq-scale",
                        modifier = Modifier.weight(1.25f),
                    ) {
                        val nextId = (scale.id + 1) % AiSeqScale.entries.size
                        scale = AiSeqScale.fromId(nextId)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }

                // Masked Step [Start..End] range selector
                val lo = minOf(maskStart, maskEnd)
                val hi = maxOf(maskStart, maskEnd)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BasicText(
                        "Mask",
                        Modifier.width(78.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.ui,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = dsp(12f),
                            color = Palette.sheetText,
                        ),
                    )
                    AiSeqMiniBtn("-", "ai-seq-mask-start-dec") {
                        maskStart = (lo - 1).coerceIn(0, hi)
                    }
                    BasicText(
                        "S${lo + 1}",
                        Modifier.width(30.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11.5f),
                            color = Palette.orange,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    AiSeqMiniBtn("+", "ai-seq-mask-start-inc") {
                        maskStart = (lo + 1).coerceIn(0, hi)
                    }
                    BasicText(
                        "..",
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2),
                    )
                    AiSeqMiniBtn("-", "ai-seq-mask-end-dec") {
                        maskEnd = (hi - 1).coerceIn(lo, 15)
                    }
                    BasicText(
                        "S${hi + 1}",
                        Modifier.width(30.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11.5f),
                            color = Palette.orange,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    AiSeqMiniBtn("+", "ai-seq-mask-end-inc") {
                        maskEnd = (hi + 1).coerceIn(lo, 15)
                    }
                }

                // Quick mask presets
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "1-4" to (0 to 3),
                        "5-8" to (4 to 7),
                        "9-16" to (8 to 15),
                        "13-16" to (12 to 15),
                        "ALL 16" to (0 to 15),
                    ).forEach { (lbl, pair) ->
                        val active = lo == pair.first && hi == pair.second
                        Box(
                            Modifier
                                .height(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) Palette.orange else Palette.sheetRaised)
                                .border(1.dp, if (active) Palette.orange else Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    maskStart = pair.first
                                    maskEnd = pair.second
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                lbl,
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(9.5f),
                                    color = if (active) Palette.sheetBackground else Palette.sheetMuted2,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // ---- 16-Step Live Preview Strip ----
        AiSeqCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    "16-STEP LIVE PREVIEW · T${trk + 1}",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(10f),
                        letterSpacing = dsp(0.6f),
                        color = Palette.sheetText,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiSeqMiniBtn("DL P7", "ai-seq-dl-p7") {
                        val spec = com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.specForId("symbolic-groove-v2") ?: return@AiSeqMiniBtn
                        scope.launch {
                            feed.toast.show("Downloading P7 Symbolic Groove...", ToastCenter.Tone.NEUTRAL, 2.0)
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    val root = java.io.File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(ctx), "data/ai_models")
                                    com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.downloadAndInstall(root, spec)
                                }
                            }
                            if (res.isSuccess) {
                                accelBadge = withContext(Dispatchers.Default) { bridge.initialize(ctx.applicationContext) }
                                feed.toast.show("P7 installed ($accelBadge)", ToastCenter.Tone.OK, 2.0)
                            } else {
                                feed.toast.show("P7 download failed", ToastCenter.Tone.BAD, 2.0)
                            }
                        }
                    }
                    AiSeqMiniBtn("PUSH CORE", "ai-seq-push-core") {
                        if (mode == AiSeqMode.GROOVE2G) {
                            val (nudges, velOffs) = bridge.extractGrooveTensor16(baseSteps, style, strength, seed)
                            feed.sysexToFirmware(WorkstationSysEx.aiSeqPushGrooveTensor(accelBadge.contains("GPU", ignoreCase = true), strength, nudges, velOffs))
                            feed.sysexToFirmware(WorkstationSysEx.aiSeqCoreHumanize(trk, style.id, strength))
                        } else {
                            val lo2 = minOf(maskStart, maskEnd)
                            val hi2 = maxOf(maskStart, maskEnd)
                            feed.sysexToFirmware(WorkstationSysEx.aiSeqCoreInpaint(trk, lo2, hi2, density, seed))
                        }
                        feed.toast.show("Pushed to C11 Core seqlock (op 94 sub 35)", ToastCenter.Tone.OK, 1.8)
                    }
                    AiSeqMiniBtn("SEED #$seed", "ai-seq-seed") {
                        seed = (seed % 999) + 1
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    AiSeqMiniBtn("RESET", "ai-seq-reset") {
                        baseSteps = defaultSeedPattern16(rootPc)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
            }

            val lo = minOf(maskStart, maskEnd)
            val hi = maxOf(maskStart, maskEnd)

            // 2 rows of 8 steps for crisp legibility on tablet & phone widths
            for (rowIdx in 0 until 2) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (col in 0 until 8) {
                        val sIdx = rowIdx * 8 + col
                        val step = previewSteps.getOrElse(sIdx) { AiSeqStep(sIdx, -1, 0) }
                        val isMasked = mode == AiSeqMode.INPAINT && (sIdx in lo..hi)
                        val isPlayingHere = playStep == sIdx
                        val borderCol = when {
                            isPlayingHere -> Color.White
                            isMasked -> Palette.orange
                            step.isActive -> cyan.copy(alpha = 0.7f)
                            else -> Palette.sheetBorder
                        }
                        val bgCol = when {
                            isMasked && step.isActive -> Palette.orange.copy(alpha = 0.22f)
                            isMasked -> Palette.orange.copy(alpha = 0.09f)
                            step.isActive -> cyan.copy(alpha = 0.14f)
                            else -> Palette.sheetRaised
                        }

                        Column(
                            Modifier
                                .weight(1f)
                                .height(62.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bgCol)
                                .border(if (isMasked || isPlayingHere) 1.5.dp else 1.dp, borderCol, RoundedCornerShape(8.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    // Tap toggles base step active/rest (in INPAINT mode, taps outside mask edit anchors)
                                    val updated = baseSteps.toMutableList()
                                    val cur = updated[sIdx]
                                    updated[sIdx] = if (cur.isActive) {
                                        cur.copy(note = -1, vel = 0, accent = false)
                                    } else {
                                        val fallbackNote = SymbolicGrooveBridge.snapNoteToScale(60 + rootPc, rootPc, scale.id)
                                        cur.copy(note = fallbackNote, vel = 100, accent = (sIdx % 4 == 0))
                                    }
                                    baseSteps = updated
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                                .padding(horizontal = 3.dp, vertical = 4.dp)
                                .testTag("ai-seq-step-$sIdx"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                BasicText(
                                    "${sIdx + 1}",
                                    style = TextStyle(
                                        fontFamily = RfmFonts.mono,
                                        fontSize = dsp(8.5f),
                                        color = if (isMasked) Palette.orange else Palette.sheetMuted,
                                    ),
                                )
                                if (mode == AiSeqMode.GROOVE2G && step.isActive && step.nudge != 0) {
                                    val sign = if (step.nudge > 0) "+" else ""
                                    BasicText(
                                        "$sign${step.nudge}",
                                        style = TextStyle(
                                            fontFamily = RfmFonts.mono,
                                            fontSize = dsp(8f),
                                            color = cyan,
                                        ),
                                    )
                                } else if (isMasked && step.inpainted) {
                                    BasicText(
                                        "AI",
                                        style = TextStyle(
                                            fontFamily = RfmFonts.hardware,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = dsp(7.5f),
                                            color = Palette.orange,
                                        ),
                                    )
                                }
                            }

                            BasicText(
                                formatStepNoteLabel(step.note),
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(10f),
                                    color = if (step.isActive) Palette.sheetText else Palette.sheetMuted,
                                ),
                                maxLines = 1,
                            )

                            // Velocity meter bar
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Palette.sheetBackground.copy(alpha = 0.6f)),
                            ) {
                                if (step.isActive) {
                                    val frac = (step.vel / 127f).coerceIn(0.08f, 1f)
                                    Box(
                                        Modifier
                                            .fillMaxWidth(frac)
                                            .fillMaxHeight()
                                            .background(if (isMasked) Palette.orange else cyan),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            // PREVIEW + COMMIT TO STEP buttons
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPlaying) Palette.orange else Palette.sheetRaised)
                        .border(1.dp, if (isPlaying) Palette.orange else cyan, RoundedCornerShape(10.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            togglePreviewPlayback()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("ai-seq-preview"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (isPlaying) "STOP PREVIEW" else "PREVIEW",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10.5f),
                            color = if (isPlaying) Palette.sheetBackground else cyan,
                        ),
                        maxLines = 1,
                    )
                }

                Box(
                    Modifier
                        .weight(1.25f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(cyan)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            commitAiSeqStepsToFirmware(trk, previewSteps) { frame ->
                                feed.sysexToFirmware(frame)
                            }
                            baseSteps = previewSteps.map { it.copy(inpainted = false) }
                            feed.requestTelemRefresh(immediate = true)
                            feed.toast.show(
                                "Committed ${previewSteps.count { it.isActive }} steps to T${trk + 1} (${mode.label})",
                                ToastCenter.Tone.OK,
                                1.8,
                            )
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .testTag("ai-seq-commit"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "COMMIT TO STEP (T${trk + 1})",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10.5f),
                            color = Color(0xFF0A1014),
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiSeqCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
private fun AiSeqMiniBtn(
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Palette.sheetRaised)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(10f),
                color = Palette.sheetText,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun AiSeqSliderRow(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color,
    tag: String,
    onChange: (Int) -> Unit,
) {
    DeckSliderRow(
        title = title,
        value = value.coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt()),
        range = range,
        display = display,
        accent = accent,
        tag = tag,
        onChange = onChange,
    )
}

@Composable
private fun AiSeqSegmentedRow(
    title: String,
    options: List<String>,
    selected: Int,
    tagPrefix: String,
    accent: Color,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            title,
            Modifier.width(78.dp),
            style = TextStyle(
                fontFamily = RfmFonts.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = dsp(12f),
                color = Palette.sheetText,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier
                .weight(1f)
                .height(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Palette.sheetRaised)
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { idx, label ->
                val active = selected == idx
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) accent else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(idx) }
                        .testTag("$tagPrefix-$idx"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label,
                        Modifier.padding(horizontal = 3.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (active) Color(0xFF0A1014) else Palette.sheetMuted2,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(10f)),
                    )
                }
            }
        }
    }
}
