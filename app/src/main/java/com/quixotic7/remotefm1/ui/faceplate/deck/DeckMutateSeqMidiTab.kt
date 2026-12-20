// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 6 (6 · MUTATE / SEQ / MIDI):
//   - Smart MUTATE inline deck (ED_CRV op 91)
//   - ARP -> STEP Multi-Copy & Undo (ED_CRV op 70, NSTEP = 1024)
//   - Linear MIDI Track Player (ED_CRV op 92): SAF .mid import, chunked pack7 upload, timeline seek, Loop A-B, 16-source router, EXTRACT A-B -> STEP
//   - Quick sub-panels for SCENES, DSP/AI, AUDIO->MIDI, and AI SEQ
package com.quixotic7.remotefm1.ui.faceplate.deck

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.AudioToMidiPanel
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.LinearMidiSourceUiState
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.SceneMatrixPanel
import com.quixotic7.remotefm1.ui.faceplate.SmartMutateControlsBody
import com.quixotic7.remotefm1.ui.faceplate.SoundLabAiSeqPanel
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.UserDspAndAiPanel
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val ARP_REP_OPTIONS = listOf(
    1 to "×1",
    2 to "×2",
    3 to "×3",
    4 to "×4",
    8 to "×8",
    0 to "FILL",
)

private val LMID_QDIV_NAMES = listOf("1/4", "1/8", "1/16", "1/32")

private val FACTORY_SEQ_PHRASES = listOf(
    "ARP 32",
    "ACID 32",
    "HOUSE 32",
    "BASS 64",
    "CHORD 64",
    "FUNK 64",
    "LEAD 64",
    "OSTIN 96",
    "AMB 128",
    "POLY 128",
)

@Composable
internal fun rememberDeckMutateSeqMidiTabSpec(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    onOpenDrawer: (StudioDeckFloatingDrawer) -> Unit,
    isActiveTab: Boolean = true,
): DeckGeometryATabSpec {
    val trk = ui.activePart.coerceIn(0, 7)

    LaunchedEffect(trk) {
        feed.sysexToFirmware(WorkstationSysEx.smartMutateGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.arpProGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.lmidGetStatus())
    }

    val udsp = ui.v100UserDsp
    var swingPct by remember(trk) { mutableIntStateOf(50) }
    var gatePct by remember(trk) { mutableIntStateOf(68) }
    var arpRateVal by remember(trk) { mutableIntStateOf(64) }
    var mutInt by remember(trk) { mutableIntStateOf(25) }

    fun setUserDspParam(idx: Int, v: Int) {
        val clamped = v.coerceIn(0, 127)
        val next = udsp.params.toMutableList().also { if (idx in it.indices) it[idx] = clamped }
        ui.v100UserDsp = udsp.copy(params = next)
        feed.userDspSetParam(idx, clamped / 127f)
        feed.sysexToFirmware(WorkstationSysEx.userDspSetParam(trk, idx, clamped, udsp.mode))
    }

    val contextKnobs = listOf(
        DeckContextKnobSpec("MUT INT", mutInt, defaultValue = 25) { mutInt = it },
        DeckContextKnobSpec("SWING", swingPct, 0f..100f, "$swingPct%", defaultValue = 50) { swingPct = it },
        DeckContextKnobSpec("GATE", gatePct, 0f..100f, "$gatePct%", defaultValue = 68) { gatePct = it },
        DeckContextKnobSpec("ARP RATE", arpRateVal, defaultValue = 64) { arpRateVal = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(12, it)) },
        DeckContextKnobSpec("UDSP P1", udsp.params[0], defaultValue = 64) { v -> setUserDspParam(0, v) },
        DeckContextKnobSpec("UDSP P2", udsp.params[1], defaultValue = 64) { v -> setUserDspParam(1, v) },
        DeckContextKnobSpec("UDSP P3", udsp.params[2], defaultValue = 64) { v -> setUserDspParam(2, v) },
        DeckContextKnobSpec("UDSP P4", udsp.params[3], defaultValue = 64) { v -> setUserDspParam(3, v) },
    )

    return DeckGeometryATabSpec(
        lcdPageLabel = "LCD: SEQ & ARP",
        bankATitle = "CLOCK, ARP & 1024-STEP",
        bankAContent = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("SWING", swingPct, 0f..100f, "$swingPct%", accent, "seq-wing-swing", defaultValue = 50, knobSize = 31.dp, modifier = Modifier.weight(1f)) { swingPct = it }
                DeckHardwareKnob("GATE", gatePct, 0f..100f, "$gatePct%", accent, "seq-wing-gate", defaultValue = 68, knobSize = 31.dp, modifier = Modifier.weight(1f)) { gatePct = it }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("ARP RATE", arpRateVal, 0f..127f, "$arpRateVal", accent, "seq-wing-arprate", defaultValue = 64, knobSize = 31.dp, modifier = Modifier.weight(1f)) {
                    arpRateVal = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(12, it))
                }
                DeckHardwareKnob("STEPS", ui.arpStepCurrentLen, 1f..1024f, "${ui.arpStepCurrentLen}", DECK_ACCENT_OSC, "seq-wing-steps", defaultValue = 16, knobSize = 31.dp, modifier = Modifier.weight(1f)) { }
            }
        },
        bankB1Title = "MUTATE RADAR · NPU STATUS",
        bankB1LedOn = isActiveTab,
        bankB1Content = {
            DeckMutateSeqVisualizer(ui = ui, accent = accent, isActiveTab = isActiveTab)
        },
        bankB2Title = "USERDSP WASM (${udsp.polyVoices}V / ±${udsp.mpeBendRange})",
        bankB2LedOn = udsp.loadedName.isNotBlank() || isActiveTab,
        bankB2Content = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("P1", udsp.params[0], 0f..127f, "${udsp.params[0]}", DECK_ACCENT_OSC, "seq-wing-p1", defaultValue = 64, knobSize = 42.dp, modifier = Modifier.weight(1f)) { v ->
                    setUserDspParam(0, v)
                }
                DeckHardwareKnob("P2", udsp.params[1], 0f..127f, "${udsp.params[1]}", DECK_ACCENT_OSC, "seq-wing-p2", defaultValue = 64, knobSize = 42.dp, modifier = Modifier.weight(1f)) { v ->
                    setUserDspParam(1, v)
                }
                DeckHardwareKnob("P3", udsp.params[2], 0f..127f, "${udsp.params[2]}", DECK_ACCENT_OSC, "seq-wing-p3", defaultValue = 64, knobSize = 42.dp, modifier = Modifier.weight(1f)) { v ->
                    setUserDspParam(2, v)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("OPEN DSP/AI", "seq-wing-open-dsp", active = false, accent = DECK_ACCENT_OSC, modifier = Modifier.weight(1f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.DSP_AI)
                }
                DeckMiniBtn("LINEAR MIDI", "seq-wing-open-lmid", active = false, accent = accent, modifier = Modifier.weight(1f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.LINEAR_MIDI)
                }
            }
        },
        contextTitle = "LIVE SEQUENCER & USERDSP WASM P1–P4 ENCODER STRIP (6 · SEQ / AI)",
        contextKnobs = contextKnobs,
        lowerStripContent = {
            val hapticStrip = LocalHapticFeedback.current
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckRackModule(title = "SMART MUTATE · T${trk + 1}", accent = accent, modifier = Modifier.weight(1.06f)) {
                        SmartMutateControlsBody(ui = ui, feed = feed, accent = accent, tagPrefix = "deck-mut")
                    }
                    Box(Modifier.weight(0.94f)) {
                        ArpToStepMultiCopyCard(ui = ui, feed = feed, accent = accent)
                    }
                }
                DeckRackModule(title = "FACTORY SEQUENCES (32–128) · T${trk + 1}", accent = DECK_CYAN, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FACTORY_SEQ_PHRASES.forEachIndexed { idx, name ->
                            DeckMiniBtn(
                                label = name,
                                tag = "deck-seq-phrase-$idx",
                                active = false,
                                accent = DECK_CYAN,
                            ) {
                                feed.sysexToFirmware(WorkstationSysEx.encodeV525LoadSeqPhrase(trk, idx))
                                feed.requestTelemRefresh(immediate = true)
                                hapticStrip.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                feed.toast.show("Loaded $name -> T${trk + 1}", ToastCenter.Tone.OK, 1.5)
                            }
                        }
                    }
                }
                // v5.26: Internal Resampling / Audio Looper (2-8 bars -> SLICE #13 / GRNSM #50) + compact Scene Morph A<->B strip
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckResampleLooperCard(ui = ui, feed = feed, accent = accent, modifier = Modifier.weight(1.1f))
                    DeckSceneMorphCompactCard(ui = ui, feed = feed, accent = accent, modifier = Modifier.weight(0.9f))
                }
            }
        },
    )
}

@Composable
private fun DeckResampleLooperCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val rs = ui.v526Resample
    val recActive = rs.state == 1 || rs.state == 2
    val stateTxt = when (rs.state) {
        1 -> "ARMED"
        2 -> "REC ${rs.pct}%"
        3 -> "DONE"
        else -> "IDLE"
    }
    val pct = feed.rtTelem[37].toInt().coerceIn(0, 100)
    val rtState = feed.rtTelem[38].toInt()
    val shownPct = if (rtState == 2) pct else rs.pct
    DeckRackModule(
        title = "RESAMPLE LOOPER (2–8 BARS)",
        accent = Color(0xFFFF6B6B),
        modifier = modifier.testTag("deck-resample-card"),
        headerTrailing = {
            BasicText(
                if (rtState == 2) "REC $shownPct%" else stateTxt,
                style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = if (recActive || rtState == 2) Color(0xFFFF6B6B) else DECK_CYAN),
            )
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for (b in listOf(2, 4, 8)) {
                DeckMiniBtn("${b}B", "deck-resamp-bar-$b", active = rs.bars == b, accent = DECK_CYAN, modifier = Modifier.weight(1f)) {
                    ui.v526Resample = rs.copy(bars = b)
                }
            }
            for (s in 0 until 4) {
                DeckMiniBtn("R${s + 1}", "deck-resamp-slot-$s", active = rs.slot == s, accent = accent, modifier = Modifier.weight(0.85f)) {
                    ui.v526Resample = rs.copy(slot = s)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DeckMiniBtn("SLICE #13", "deck-resamp-dest-slice", active = rs.dest == 0, accent = DECK_CYAN, modifier = Modifier.weight(1f)) {
                ui.v526Resample = rs.copy(dest = 0)
            }
            DeckMiniBtn("GRNSM #50", "deck-resamp-dest-grnsm", active = rs.dest == 1, accent = DECK_CYAN, modifier = Modifier.weight(1f)) {
                ui.v526Resample = rs.copy(dest = 1)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DeckMiniBtn("ARM / REC", "deck-resamp-arm", active = true, accent = Color(0xFFFF6B6B), modifier = Modifier.weight(1f)) {
                feed.sysexToFirmware(WorkstationSysEx.encodeV526Resample(1, rs.bars, rs.slot, rs.dest))
                ui.v526Resample = rs.copy(state = 1, pct = 0)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            DeckMiniBtn("STOP & LOAD", "deck-resamp-stop", active = false, accent = DECK_CYAN, modifier = Modifier.weight(1f)) {
                feed.sysexToFirmware(WorkstationSysEx.encodeV526Resample(2))
                ui.v526Resample = rs.copy(state = 3, pct = 100)
                feed.toast.show("Loaded RAM${rs.slot + 1} → ${if (rs.dest == 0) "SLICE #13" else "GRNSM #50"}", ToastCenter.Tone.OK, 1.8)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            DeckMiniBtn("CLR", "deck-resamp-cancel", active = false, accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.encodeV526Resample(3))
                ui.v526Resample = rs.copy(state = 0, pct = 0)
            }
        }
    }
}

@Composable
private fun DeckSceneMorphCompactCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val ms = ui.v526SceneMorph
    val cyan = Color(0xFF3EE8C8)
    DeckRackModule(
        title = "SCENE MORPH A↔B",
        accent = cyan,
        modifier = modifier.testTag("deck-scene-morph-strip"),
        headerTrailing = {
            BasicText("${ms.pos7 * 100 / 127}%", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = cyan))
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DeckMiniBtn("CAP A", "deck-sm-cap-a", active = (ms.validMask and (1 shl ms.slotA)) != 0, accent = accent, modifier = Modifier.weight(1f)) {
                feed.sysexToFirmware(WorkstationSysEx.sceneMorphCapture(ms.slotA))
                ui.v526SceneMorph = ms.copy(validMask = ms.validMask or (1 shl ms.slotA))
            }
            DeckMiniBtn("CAP B", "deck-sm-cap-b", active = (ms.validMask and (1 shl ms.slotB)) != 0, accent = cyan, modifier = Modifier.weight(1f)) {
                feed.sysexToFirmware(WorkstationSysEx.sceneMorphCapture(ms.slotB))
                ui.v526SceneMorph = ms.copy(validMask = ms.validMask or (1 shl ms.slotB))
            }
            DeckMiniBtn("BAKE", "deck-sm-bake", active = false, accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.sceneMorphBake())
                ui.v526SceneMorph = ms.copy(enabled = false)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (p in listOf(0, 32, 64, 96, 127)) {
                DeckMiniBtn(
                    label = if (p == 0) "A" else if (p == 127) "B" else "$p",
                    tag = "deck-sm-pos-$p",
                    active = ms.enabled && ms.pos7 == p,
                    accent = cyan,
                    modifier = Modifier.weight(1f),
                ) {
                    ui.v526SceneMorph = ms.copy(pos7 = p, enabled = true)
                    feed.sysexToFirmware(WorkstationSysEx.sceneMorphSet(ms.slotA, ms.slotB, p, true))
                }
            }
        }
    }
}

/** `ARP -> STEP` Multi-Copy & Undo (`ED_CRV op 70`, `NSTEP = 1024`). */
@Composable
private fun ArpToStepMultiCopyCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    var reps by remember { mutableIntStateOf(1) }
    var append by remember { mutableStateOf(false) }

    DeckRackModule(
        title = "ARP → STEP MULTI-COPY",
        accent = DECK_CYAN,
        headerTrailing = {
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DECK_OLED)
                    .border(1.dp, DECK_BORDER, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
                    .testTag("deck-arp-capacity"),
            ) {
                BasicText(
                    "LEN ${ui.arpStepCurrentLen} / NSTEP=${ui.arpStepMaxLen}",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9f), color = DECK_CYAN),
                    maxLines = 1,
                )
            }
        },
    ) {

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for ((repVal, label) in ARP_REP_OPTIONS) {
                val active = reps == repVal
                val tagSuffix = if (repVal == 0) "fill" else "$repVal"
                DeckMiniBtn(
                    label = label,
                    tag = "deck-arp-rep-$tagSuffix",
                    active = active,
                    accent = DECK_ACCENT_OSC,
                    modifier = Modifier.weight(1f),
                ) {
                    reps = repVal
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DeckMiniBtn(
                label = if (append) "MODE: APPEND" else "MODE: OVERWRITE",
                tag = "deck-arp-append",
                active = append,
                accent = DECK_ACCENT_ENV,
            ) {
                append = !append
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }

            DeckMiniBtn(
                label = "COPY TO STEP",
                tag = "deck-arp-copy-go",
                active = true,
                accent = accent,
                modifier = Modifier.weight(1f),
            ) {
                feed.sysexToFirmware(WorkstationSysEx.arpCaptureToStep(trk, reps, append))
                feed.requestTelemRefresh(immediate = true)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }

            DeckMiniBtn(
                label = "UNDO",
                tag = "deck-arp-copy-undo",
                active = false,
                accent = accent,
                modifier = Modifier.alpha(if (ui.arpStepUndoValid) 1f else 0.55f),
            ) {
                feed.sysexToFirmware(WorkstationSysEx.arpUndoCapture(trk))
                feed.requestTelemRefresh(immediate = true)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }
    }
}

/** `LINEAR MIDI TRACK PLAYER` (`ED_CRV op 92`). */
@Composable
internal fun LinearMidiPlayerCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val st = ui.linearMidi
    val trk = ui.activePart.coerceIn(0, 7)
    var uploadBusy by remember { mutableStateOf(false) }
    val pal = LocalDeckTheme.current

    fun resolveName(uri: Uri): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val s = c.getString(idx)
                        if (!s.isNullOrBlank()) return s
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "track.mid" } ?: "track.mid"
    }

    fun uploadMidBytes(fileName: String, bytes: ByteArray) {
        if (bytes.isEmpty() || uploadBusy) return
        uploadBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.Main) {
                    feed.sysexToFirmware(WorkstationSysEx.lmidUploadBegin(bytes.size))
                }
                val chunkBytes = 192
                var off = 0
                var seq = 0
                while (off < bytes.size) {
                    val len = minOf(chunkBytes, bytes.size - off)
                    val frame = WorkstationSysEx.lmidUploadChunk(seq, bytes, off, len)
                    withContext(Dispatchers.Main) {
                        feed.sysexToFirmware(frame)
                    }
                    off += len
                    seq++
                    if (seq % 8 == 0) delay(4L)
                }
                withContext(Dispatchers.Main) {
                    feed.sysexToFirmware(WorkstationSysEx.lmidUploadCommit())
                    ui.linearMidi = ui.linearMidi.copy(loaded = true, fileName = fileName)
                    feed.sysexToFirmware(WorkstationSysEx.lmidGetStatus())
                    for (si in 0 until 16) {
                        feed.sysexToFirmware(WorkstationSysEx.lmidGetTrackInfo(si))
                    }
                    feed.toast.show("Loaded Linear MIDI: $fileName", ToastCenter.Tone.OK, 1.8)
                }
            } finally {
                uploadBusy = false
            }
        }
    }

    val midPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val nm = resolveName(uri)
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read .mid")
            uploadMidBytes(nm, bytes)
        }.onFailure { ex ->
            feed.toast.show("MIDI load failed: ${ex.message}", ToastCenter.Tone.NEUTRAL, 2.0)
        }
    }

    fun updateSourceRoute(src: LinearMidiSourceUiState) {
        val nextList = st.sources.toMutableList()
        val idx = nextList.indexOfFirst { it.srcIdx == src.srcIdx }
        if (idx >= 0) nextList[idx] = src else nextList.add(src)
        ui.linearMidi = st.copy(sources = nextList)
        feed.sysexToFirmware(
            WorkstationSysEx.lmidSetRoute(
                srcIdx = src.srcIdx,
                dstMode = src.dstMode,
                dstIdx = src.dstIdx,
                mute = src.mute,
                solo = src.solo,
                transpose = src.transpose,
                chRemap = src.chRemap,
            )
        )
    }

    DeckRackModule(
        title = "LINEAR MIDI TRACK PLAYER",
        accent = DECK_CYAN,
        ledOn = st.state == 1,
        headerTrailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(DECK_CYAN)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            midPicker.launch(arrayOf("audio/midi", "audio/x-midi", "*/*"))
                        }
                        .padding(horizontal = 9.dp)
                        .testTag("lmid-pick-file"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (uploadBusy) "LOADING…" else "LOAD .MID",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = Color(0xFF0A1014)),
                        maxLines = 1,
                    )
                }
                DeckMiniBtn("UNLOAD", "lmid-unload") {
                    feed.sysexToFirmware(WorkstationSysEx.lmidUnload())
                    ui.linearMidi = com.quixotic7.remotefm1.ui.faceplate.LinearMidiUiState()
                }
            }
        },
    ) {

        val statusLine = if (st.loaded) {
            val nm = st.fileName.ifBlank { "SMF Type ${st.format}" }
            val stateLbl = when (st.state) {
                1 -> "PLAY"
                2 -> "PAUSE"
                else -> "STOP"
            }
            "$nm · $stateLbl · Bar ${st.curBar + 1}/${st.totalBars.coerceAtLeast(1)}.${st.curBeat + 1} · ${st.bpmX10 / 10.0} BPM"
        } else {
            "No Linear MIDI loaded · Pick .mid (SMF 0/1) for unlimited playback"
        }
        BasicText(
            statusLine,
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = if (st.loaded) pal.textAccent(DECK_CYAN) else pal.textMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Seek timeline slider
        val maxBar = (st.totalBars - 1).coerceAtLeast(1)
        DeckSliderRow(
            title = "Seek",
            value = st.curBar.coerceIn(0, maxBar),
            range = 0f..maxBar.toFloat(),
            display = "B${st.curBar + 1}",
            accent = DECK_CYAN,
            tag = "lmid-seek",
            defaultValue = 0,
        ) { b ->
            if (b != st.curBar) {
                ui.linearMidi = st.copy(curBar = b)
                feed.sysexToFirmware(WorkstationSysEx.lmidSeekBar(b))
            }
        }

        // Transport row: PLAY / PAUSE / STOP
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckMiniBtn("▶ PLAY", "lmid-play", Modifier.weight(1f), active = st.state == 1, accent = DECK_CYAN) {
                ui.linearMidi = st.copy(state = 1)
                feed.sysexToFirmware(WorkstationSysEx.lmidTransport(1))
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            DeckMiniBtn("⏸ PAUSE", "lmid-pause", Modifier.weight(1f), active = st.state == 2, accent = Palette.orange) {
                ui.linearMidi = st.copy(state = 2)
                feed.sysexToFirmware(WorkstationSysEx.lmidTransport(2))
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            DeckMiniBtn("⏹ STOP", "lmid-stop", Modifier.weight(1f), active = st.state == 0, accent = DECK_ACCENT_SEQ) {
                ui.linearMidi = st.copy(state = 0, curBar = 0)
                feed.sysexToFirmware(WorkstationSysEx.lmidTransport(0))
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }

        // Loop A-B markers
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            DeckMiniBtn(
                if (st.loopEnabled) "LOOP A-B ON" else "LOOP A-B",
                "lmid-loop-toggle",
                active = st.loopEnabled,
                accent = Palette.orange,
            ) {
                val nextEn = !st.loopEnabled
                ui.linearMidi = st.copy(loopEnabled = nextEn)
                feed.sysexToFirmware(WorkstationSysEx.lmidSetLoop(nextEn, st.loopStartBar, st.loopEndBar))
            }
            DeckMiniBtn("−", "lmid-loop-a-prev") {
                val nextA = (st.loopStartBar - 1).coerceAtLeast(0)
                ui.linearMidi = st.copy(loopStartBar = nextA)
                feed.sysexToFirmware(WorkstationSysEx.lmidSetLoop(st.loopEnabled, nextA, st.loopEndBar))
            }
            BasicText(
                "A:${st.loopStartBar + 1}",
                Modifier.testTag("lmid-loop-a"),
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = pal.textPrimary),
            )
            DeckMiniBtn("+", "lmid-loop-a-next") {
                val nextA = (st.loopStartBar + 1).coerceAtMost(st.loopEndBar.coerceAtLeast(1))
                ui.linearMidi = st.copy(loopStartBar = nextA)
                feed.sysexToFirmware(WorkstationSysEx.lmidSetLoop(st.loopEnabled, nextA, st.loopEndBar))
            }
            Spacer(Modifier.weight(1f))
            DeckMiniBtn("−", "lmid-loop-b-prev") {
                val nextB = (st.loopEndBar - 1).coerceAtLeast(st.loopStartBar + 1)
                ui.linearMidi = st.copy(loopEndBar = nextB)
                feed.sysexToFirmware(WorkstationSysEx.lmidSetLoop(st.loopEnabled, st.loopStartBar, nextB))
            }
            BasicText(
                "B:${st.loopEndBar + 1}",
                Modifier.testTag("lmid-loop-b"),
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = pal.textPrimary),
            )
            DeckMiniBtn("+", "lmid-loop-b-next") {
                val nextB = st.loopEndBar + 1
                ui.linearMidi = st.copy(loopEndBar = nextB)
                feed.sysexToFirmware(WorkstationSysEx.lmidSetLoop(st.loopEnabled, st.loopStartBar, nextB))
            }
        }

        // Scrollable 16-source Router Table
        val rowCount = maxOf(st.numSources, st.sources.size).coerceIn(1, 16)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 200.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(pal.oled)
                .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (i in 0 until rowCount) {
                val src = st.sources.firstOrNull { it.srcIdx == i } ?: LinearMidiSourceUiState(srcIdx = i)
                val selected = st.selectedSourceIdx == i
                val dstLabel = when (src.dstMode) {
                    0 -> "T${src.dstIdx.coerceIn(0, 7) + 1}"
                    1 -> "GM BUS"
                    else -> "OFF"
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) pal.keycapActiveTop else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            ui.linearMidi = st.copy(selectedSourceIdx = i)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("lmid-src-row-$i"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    BasicText(
                        "${i + 1}. ${src.name}",
                        Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = RfmFonts.ui,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = dsp(11f),
                            color = if (selected) DECK_CYAN else Color(0xFFF1F5F9),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    DeckMiniBtn(dstLabel, "lmid-src-dst-$i", active = src.dstMode != 2, accent = DECK_CYAN) {
                        val (nextMode, nextIdx) = when {
                            src.dstMode == 1 -> 0 to 0
                            src.dstMode == 0 && src.dstIdx < 7 -> 0 to (src.dstIdx + 1)
                            src.dstMode == 0 -> 2 to 0
                            else -> 1 to 0
                        }
                        updateSourceRoute(src.copy(dstMode = nextMode, dstIdx = nextIdx))
                    }
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (src.mute) Palette.recGlyph else pal.keycapTop)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                updateSourceRoute(src.copy(mute = !src.mute))
                            }
                            .testTag("lmid-src-mute-$i"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("M", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9f), color = Color.White))
                    }
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (src.solo) Color(0xFFF5B731) else pal.keycapTop)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                updateSourceRoute(src.copy(solo = !src.solo))
                            }
                            .testTag("lmid-src-solo-$i"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "S",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(9f),
                                color = if (src.solo) Color(0xFF0A1014) else pal.keycapText,
                            ),
                        )
                    }
                    DeckMiniBtn("−", "lmid-src-tr-dec-$i") {
                        updateSourceRoute(src.copy(transpose = (src.transpose - 1).coerceIn(-24, 24)))
                    }
                    BasicText(
                        "${if (src.transpose > 0) "+" else ""}${src.transpose}",
                        Modifier.width(24.dp),
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = Color(0xFFCBD5E1), textAlign = TextAlign.Center),
                    )
                    DeckMiniBtn("+", "lmid-src-tr-inc-$i") {
                        updateSourceRoute(src.copy(transpose = (src.transpose + 1).coerceIn(-24, 24)))
                    }
                }
            }
        }

        // Quantize + EXTRACT A-B -> STEP
        DeckSegmentedRow("Quant", LMID_QDIV_NAMES, st.extractQuantDiv.coerceIn(0, 3), "lmid-qdiv", DECK_CYAN) { q ->
            ui.linearMidi = st.copy(extractQuantDiv = q)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent)
                .clickable(remember { MutableInteractionSource() }, null) {
                    feed.sysexToFirmware(
                        WorkstationSysEx.lmidExtractAbToStep(
                            srcIdx = st.selectedSourceIdx,
                            startBar = st.loopStartBar,
                            endBar = st.loopEndBar,
                            dstTrk = trk,
                            quantDiv = st.extractQuantDiv,
                        )
                    )
                    feed.requestTelemRefresh(immediate = true)
                    feed.toast.show(
                        "Extracted Src ${st.selectedSourceIdx + 1} [B${st.loopStartBar + 1}..B${st.loopEndBar + 1}] → T${trk + 1}",
                        ToastCenter.Tone.OK,
                        1.8,
                    )
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                .testTag("lmid-extract-step"),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "EXTRACT A–B → STEP (T${trk + 1})",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = Color(0xFF0A1014)),
                maxLines = 1,
            )
        }
    }
}
