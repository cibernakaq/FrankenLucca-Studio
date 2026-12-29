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
import androidx.compose.runtime.DisposableEffect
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

internal data class FactorySeqPhrase(
    val id: Int,
    val name: String,
    val length: Int,
    val div: Int,
    val genre: Int,
)

internal val FACTORY_SEQ_GENRES = listOf(
    "ALL", "ELECTRO", "HIP-HOP", "FUNK-POP", "ROCK-MTL", "JAZZ-DUB", "LATIN", "WORLD", "CLASSIC",
)

private val DIV_ORDER_LABELS = listOf("1/4", "1/8", "1/16", "1/32", "8T", "16T", "1/2", "1/1", "2BAR", "4BAR")
private val ARP_VEL_CONTOURS = listOf("PLAYED", "FLAT", "CRESC", "DECR", "ACC4", "HUMAN")
private val ARP_CLK_SYNCS = listOf("KEY", "BEAT", "BAR")

internal val FACTORY_SEQ_PHRASES = listOf(
    FactorySeqPhrase(0, "ARPEGGIO 32", 32, 2, 0),
    FactorySeqPhrase(1, "ACID 303 32", 32, 2, 0),
    FactorySeqPhrase(2, "STAB HOUSE 32", 32, 2, 0),
    FactorySeqPhrase(3, "BASS GROOVE 64", 64, 2, 2),
    FactorySeqPhrase(4, "POLY CHORDS 64", 64, 2, 4),
    FactorySeqPhrase(5, "FUNK CLAV 64", 64, 2, 2),
    FactorySeqPhrase(6, "MELODIC LEAD 64", 64, 2, 0),
    FactorySeqPhrase(7, "OSTINATO 96", 96, 2, 7),
    FactorySeqPhrase(8, "AMBIENT EVO 128", 128, 1, 7),
    FactorySeqPhrase(9, "POLYRHYTHM 128", 128, 2, 7),
    FactorySeqPhrase(10, "BOOM-BAP 88", 32, 2, 1),
    FactorySeqPhrase(11, "TRAP 140", 32, 2, 1),
    FactorySeqPhrase(12, "UK DRILL 142", 32, 2, 1),
    FactorySeqPhrase(13, "LO-FI 76", 32, 2, 1),
    FactorySeqPhrase(14, "CITY POP 116", 32, 2, 2),
    FactorySeqPhrase(15, "NU METAL 96", 32, 2, 3),
    FactorySeqPhrase(16, "TECHNO RMBL 32", 32, 2, 0),
    FactorySeqPhrase(17, "BERLIN SEQ 64", 64, 2, 0),
    FactorySeqPhrase(18, "TRANCE GATE 64", 64, 2, 0),
    FactorySeqPhrase(19, "DNB REESE 64", 64, 2, 0),
    FactorySeqPhrase(20, "JUNGLE BREAK 32", 32, 2, 0),
    FactorySeqPhrase(21, "DUB TECHNO 64", 64, 2, 0),
    FactorySeqPhrase(22, "GARAGE 2STP 32", 32, 2, 0),
    FactorySeqPhrase(23, "IDM GLITCH 64", 64, 2, 0),
    FactorySeqPhrase(24, "PSY ROLL 32", 32, 2, 0),
    FactorySeqPhrase(25, "HARDSTYLE 32", 32, 2, 0),
    FactorySeqPhrase(26, "WEST G-FUNK 64", 64, 2, 1),
    FactorySeqPhrase(27, "PHONK COWB 32", 32, 2, 1),
    FactorySeqPhrase(28, "808 SLIDE 64", 64, 2, 1),
    FactorySeqPhrase(29, "NEO BOOM 64", 64, 2, 1),
    FactorySeqPhrase(30, "REGGAETON 32", 32, 2, 1),
    FactorySeqPhrase(31, "GRIME 140 32", 32, 2, 1),
    FactorySeqPhrase(32, "DISCO OCT 32", 32, 2, 2),
    FactorySeqPhrase(33, "SYNTHWAVE 64", 64, 2, 2),
    FactorySeqPhrase(34, "ITALO BASS 32", 32, 2, 2),
    FactorySeqPhrase(35, "NEW JACK 32", 32, 2, 2),
    FactorySeqPhrase(36, "FRENCH HOS 64", 64, 2, 2),
    FactorySeqPhrase(37, "ELECTRO BOOG 64", 64, 2, 2),
    FactorySeqPhrase(38, "CLASSIC RCK 64", 64, 2, 3),
    FactorySeqPhrase(39, "POST PUNK 64", 64, 2, 3),
    FactorySeqPhrase(40, "THRASH GAL 32", 32, 2, 3),
    FactorySeqPhrase(41, "DJENT 7-8 56", 56, 2, 3),
    FactorySeqPhrase(42, "SHOEGAZE 64", 64, 2, 3),
    FactorySeqPhrase(43, "PROG 5-4 80", 80, 2, 3),
    FactorySeqPhrase(44, "STNR DOOM 64", 64, 1, 3),
    FactorySeqPhrase(45, "II-V-I JAZZ 64", 64, 2, 4),
    FactorySeqPhrase(46, "WALK BASS 64", 64, 1, 4),
    FactorySeqPhrase(47, "NEO SOUL 64", 64, 2, 4),
    FactorySeqPhrase(48, "BOSSA NOVA 64", 64, 2, 4),
    FactorySeqPhrase(49, "AFROBEAT 64", 64, 2, 4),
    FactorySeqPhrase(50, "REGGAE 1DRP 32", 32, 2, 4),
    FactorySeqPhrase(51, "DUB SKANK 32", 32, 2, 4),
    FactorySeqPhrase(52, "BLUES 12BAR 96", 96, 1, 4),
    FactorySeqPhrase(53, "HUAYNO AND 64", 64, 2, 5),
    FactorySeqPhrase(54, "CHARANGO RP 32", 32, 2, 5),
    FactorySeqPhrase(55, "MARINERA 6-8 48", 48, 2, 5),
    FactorySeqPhrase(56, "CUMBIA BJO 32", 32, 2, 5),
    FactorySeqPhrase(57, "SALSA MONT 64", 64, 2, 5),
    FactorySeqPhrase(58, "TANGO HABN 64", 64, 2, 5),
    FactorySeqPhrase(59, "SAMBA PART 32", 32, 2, 5),
    FactorySeqPhrase(60, "BOLERO 64", 64, 2, 5),
    FactorySeqPhrase(61, "BALKAN 7-8 56", 56, 2, 6),
    FactorySeqPhrase(62, "KOPANITSA 11 44", 44, 2, 6),
    FactorySeqPhrase(63, "HIJAZ MAQAM 64", 64, 2, 6),
    FactorySeqPhrase(64, "RAGA TALA 64", 64, 2, 6),
    FactorySeqPhrase(65, "GAMELAN KT 64", 64, 2, 6),
    FactorySeqPhrase(66, "CELTIC JIG 48", 48, 2, 6),
    FactorySeqPhrase(67, "FLAMENCO 12 48", 48, 2, 6),
    FactorySeqPhrase(68, "BAROQUE INV 64", 64, 2, 7),
    FactorySeqPhrase(69, "PASSACAGLIA 64", 64, 1, 7),
    FactorySeqPhrase(70, "MINIMAL PLS 64", 64, 2, 7),
    FactorySeqPhrase(71, "EUCLID 7-5 64", 64, 2, 7),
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
    var arpRateVal by remember(trk) { mutableIntStateOf(2) }
    var mutInt by remember(trk) { mutableIntStateOf(25) }

    fun setUserDspParam(idx: Int, v: Int) {
        val clamped = v.coerceIn(0, 127)
        val next = udsp.params.toMutableList().also { if (idx in it.indices) it[idx] = clamped }
        ui.v100UserDsp = udsp.copy(params = next)
        feed.userDspSetParam(idx, clamped / 127f)
        feed.sysexToFirmware(WorkstationSysEx.userDspSetParam(trk, idx, clamped, udsp.mode))
    }

    val contextKnobs = listOf(
        DeckContextKnobSpec("MUT INT", mutInt, 0f..100f, "$mutInt%", defaultValue = 25) {
            mutInt = it
            feed.sysexToFirmware(WorkstationSysEx.smartMutateSet(trk, ui.smartMutate.groupMask.takeIf { m -> m != 0 } ?: 0x1F, it, ui.smartMutate.guardFlags))
        },
        DeckContextKnobSpec("SWING", swingPct, 0f..100f, "$swingPct%", defaultValue = 50) { swingPct = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_SSWING, it)) },
        DeckContextKnobSpec("GATE", gatePct, 1f..127f, "$gatePct", defaultValue = 64) { gatePct = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_SGATE, it)) },
        DeckContextKnobSpec("ARP RATE", arpRateVal, 0f..9f, DIV_ORDER_LABELS.getOrElse(arpRateVal) { "$arpRateVal" }, defaultValue = 2) { arpRateVal = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_ARATE, it.coerceIn(0, 9))) },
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
                DeckHardwareKnob("SWING", swingPct, 0f..100f, "$swingPct%", accent, "seq-wing-swing", defaultValue = 50, knobSize = 31.dp, modifier = Modifier.weight(1f)) {
                    swingPct = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_SSWING, it))
                }
                DeckHardwareKnob("GATE", gatePct, 1f..127f, "$gatePct", accent, "seq-wing-gate", defaultValue = 64, knobSize = 31.dp, modifier = Modifier.weight(1f)) {
                    gatePct = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_SGATE, it))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("ARP RATE", arpRateVal, 0f..9f, DIV_ORDER_LABELS.getOrElse(arpRateVal) { "$arpRateVal" }, accent, "seq-wing-arprate", defaultValue = 2, knobSize = 31.dp, modifier = Modifier.weight(1f)) {
                    arpRateVal = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_ARATE, it.coerceIn(0, 9)))
                }
                DeckHardwareKnob("STEPS", ui.arpStepCurrentLen, 1f..1024f, "${ui.arpStepCurrentLen}", DECK_ACCENT_OSC, "seq-wing-steps", defaultValue = 16, knobSize = 31.dp, modifier = Modifier.weight(1f)) { v ->
                    ui.arpStepCurrentLen = v.coerceIn(1, 1024)
                    feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_SLEN, v.coerceIn(1, 1024)))
                }
            }
            var cleanAllArmed by remember { mutableStateOf(false) }
            LaunchedEffect(cleanAllArmed) {
                if (cleanAllArmed) {
                    delay(3000L)
                    cleanAllArmed = false
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("CLEAN T${trk + 1}", "seq-clean-trk", Modifier.weight(1f), active = false, accent = DECK_ACCENT_SEQ) {
                    feed.sysexToFirmware(WorkstationSysEx.seqClearTrack(trk))
                    feed.requestTelemRefresh(immediate = true)
                    feed.toast.show("Cleared T${trk + 1} steps (sound kept)", ToastCenter.Tone.OK, 1.4)
                }
                DeckMiniBtn(
                    if (cleanAllArmed) "CONFIRM ALL!" else "CLEAN ALL",
                    "seq-clean-all",
                    Modifier.weight(1f),
                    active = cleanAllArmed,
                    accent = Color(0xFFEF4444),
                ) {
                    if (!cleanAllArmed) {
                        cleanAllArmed = true
                        feed.toast.show("Tap CLEAN ALL again to clear T1..T8 steps", ToastCenter.Tone.NEUTRAL, 2.2)
                    } else {
                        cleanAllArmed = false
                        feed.sysexToFirmware(WorkstationSysEx.seqClearAll())
                        feed.requestTelemRefresh(immediate = true)
                        feed.toast.show("Cleared ALL tracks' steps (sounds kept)", ToastCenter.Tone.OK, 1.8)
                    }
                }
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
                DeckMiniBtn("GENO-DNA", "deck-open-geno-dna", active = false, accent = accent, modifier = Modifier.weight(1f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.GENO_DNA)
                }
                DeckMiniBtn("SCRIPT", "deck-open-dsl-script", active = false, accent = Color(0xFF2DD4BF), modifier = Modifier.weight(0.9f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.DSL_SCRIPT)
                }
                DeckMiniBtn("X-MORPH", "deck-open-cross-morph", active = false, accent = Color(0xFFFF8631), modifier = Modifier.weight(0.95f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.CROSS_MORPH)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("MICROTONAL (77)", "deck-open-microtonal", active = false, accent = DECK_CYAN, modifier = Modifier.weight(1f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.MICROTONAL)
                }
                DeckMiniBtn("MIDI LIB (PLAYLISTS)", "deck-open-midi-lib", active = false, accent = accent, modifier = Modifier.weight(1f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.MIDI_LIB)
                }
                DeckMiniBtn("TESSERA (13)", "deck-open-tessera", active = false, accent = DECK_CYAN, modifier = Modifier.weight(0.85f)) {
                    onOpenDrawer(StudioDeckFloatingDrawer.TESSERA)
                }
            }
        },
        contextTitle = "LIVE SEQUENCER & USERDSP WASM P1–P4 ENCODER STRIP (6 · SEQ / AI)",
        contextKnobs = contextKnobs,
        lowerStripContent = {
            val hapticStrip = LocalHapticFeedback.current
            var seqSubTab by remember { mutableIntStateOf(0) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth().height(32.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("MUTATE / COPY", "72 PHRASES", "ARP PRO", "LOOPER / MORPH", "FL-AUTO").forEachIndexed { idx, lbl ->
                        DeckMiniBtn(lbl, "seq-subtab-$idx", active = seqSubTab == idx, accent = accent) { seqSubTab = idx }
                    }
                }
                when (seqSubTab) {
                    4 -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlAutoDeckCard(ui = ui, feed = feed, accent = accent, modifier = Modifier.fillMaxWidth())
                        Ola4DspDeckCard(ui = ui, feed = feed, accent = accent, modifier = Modifier.fillMaxWidth())
                    }
                    1 -> DeckRackModule(title = "FACTORY SEQUENCES (72 · 8 GENRES · 32–128) · T${trk + 1}", accent = DECK_CYAN, modifier = Modifier.fillMaxWidth()) {
                        var genreSel by remember { mutableIntStateOf(0) }
                        var selectedPhraseId by remember { mutableIntStateOf(0) }
                        var autoPreview by remember { mutableStateOf(false) }
                        val filtered = if (genreSel == 0) FACTORY_SEQ_PHRASES else FACTORY_SEQ_PHRASES.filter { it.genre == genreSel - 1 }
                        val selectedPhrase = FACTORY_SEQ_PHRASES.firstOrNull { it.id == selectedPhraseId } ?: FACTORY_SEQ_PHRASES.first()
                        val isPreviewing = ui.seqPhrasePreviewId >= 0
                        DisposableEffect(trk) {
                            onDispose {
                                if (ui.seqPhrasePreviewId >= 0) {
                                    ui.seqPhrasePreviewId = -1
                                    feed.sysexToFirmware(WorkstationSysEx.encodeV540StopPhrasePreview(trk))
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DeckMiniBtn(
                                label = if (autoPreview) "AUTO: ON" else "AUTO: OFF",
                                tag = "deck-seq-phrase-auto",
                                active = autoPreview,
                                accent = DECK_CYAN,
                            ) {
                                autoPreview = !autoPreview
                            }
                            DeckMiniBtn(
                                label = if (isPreviewing) "■ STOP" else "▶ PREVIEW",
                                tag = "deck-seq-phrase-preview",
                                active = isPreviewing,
                                accent = if (isPreviewing) Color(0xFFF59E0B) else DECK_CYAN,
                            ) {
                                if (isPreviewing) {
                                    ui.seqPhrasePreviewId = -1
                                    feed.sysexToFirmware(WorkstationSysEx.encodeV540StopPhrasePreview(trk))
                                } else {
                                    ui.seqPhrasePreviewId = selectedPhrase.id
                                    feed.sysexToFirmware(WorkstationSysEx.encodeV540PreviewSeqPhrase(trk, selectedPhrase.id))
                                }
                                feed.requestTelemRefresh(immediate = true)
                                hapticStrip.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            DeckMiniBtn(
                                label = "LOAD → T${trk + 1}",
                                tag = "deck-seq-phrase-load",
                                active = true,
                                accent = DECK_ACCENT_ENV,
                            ) {
                                ui.seqPhrasePreviewId = -1
                                feed.sysexToFirmware(WorkstationSysEx.encodeV525LoadSeqPhrase(trk, selectedPhrase.id, mode = 0))
                                feed.requestTelemRefresh(immediate = true)
                                hapticStrip.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                feed.toast.show("Loaded ${selectedPhrase.name} -> T${trk + 1}", ToastCenter.Tone.OK, 1.5)
                            }
                            DeckMiniBtn(
                                label = "SAVE → USR",
                                tag = "deck-seq-phrase-save-usr",
                                active = false,
                                accent = DECK_ACCENT_OSC,
                            ) {
                                feed.sysexToFirmware(WorkstationSysEx.encodeV545SaveUsrPhrase(trk))
                                hapticStrip.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                feed.toast.show("Saved T${trk + 1} pattern -> USR phrase", ToastCenter.Tone.OK, 1.8)
                            }
                            val statusText = if (isPreviewing) {
                                val pName = FACTORY_SEQ_PHRASES.firstOrNull { it.id == ui.seqPhrasePreviewId }?.name ?: selectedPhrase.name
                                "AUDITION: $pName"
                            } else {
                                "SELECTED: ${selectedPhrase.name} (${selectedPhrase.length} st)"
                            }
                            val statusAccent = if (isPreviewing) Color(0xFFF59E0B) else DECK_CYAN
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(LocalDeckTheme.current.keycapTop)
                                    .border(1.dp, statusAccent.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    statusText,
                                    style = TextStyle(
                                        fontFamily = RfmFonts.mono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = dsp(10f),
                                        color = statusAccent,
                                    ),
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FACTORY_SEQ_GENRES.forEachIndexed { gIdx, gName ->
                                DeckMiniBtn(
                                    label = gName,
                                    tag = "deck-seq-genre-$gIdx",
                                    active = genreSel == gIdx,
                                    accent = accent,
                                ) {
                                    genreSel = gIdx
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            filtered.forEach { ph ->
                                val isSel = ph.id == selectedPhraseId
                                val isPrevThis = ph.id == ui.seqPhrasePreviewId
                                DeckMiniBtn(
                                    label = ph.name,
                                    tag = "deck-seq-phrase-${ph.id}",
                                    active = isSel || isPrevThis,
                                    accent = if (isPrevThis) Color(0xFFF59E0B) else DECK_CYAN,
                                ) {
                                    selectedPhraseId = ph.id
                                    if (autoPreview) {
                                        ui.seqPhrasePreviewId = ph.id
                                        feed.sysexToFirmware(WorkstationSysEx.encodeV540PreviewSeqPhrase(trk, ph.id))
                                        feed.requestTelemRefresh(immediate = true)
                                    }
                                    hapticStrip.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                            }
                        }
                    }
                    2 -> ArpPro536Card(ui = ui, feed = feed, accent = accent)
                    3 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeckResampleLooperCard(ui = ui, feed = feed, accent = accent, modifier = Modifier.weight(1.1f))
                        DeckSceneMorphCompactCard(ui = ui, feed = feed, accent = accent, modifier = Modifier.weight(0.9f))
                    }
                    else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeckRackModule(title = "SMART MUTATE · T${trk + 1}", accent = accent, modifier = Modifier.weight(1.06f)) {
                            SmartMutateControlsBody(ui = ui, feed = feed, accent = accent, tagPrefix = "deck-mut")
                        }
                        Box(Modifier.weight(0.94f)) {
                            ArpToStepMultiCopyCard(ui = ui, feed = feed, accent = accent)
                        }
                    }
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
                style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (recActive || rtState == 2) Color(0xFFFF6B6B) else DECK_CYAN),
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
            BasicText("${ms.pos7 * 100 / 127}%", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = cyan))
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
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = DECK_CYAN),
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
    var uploadPct by remember { mutableIntStateOf(0) }
    var soloMulti by remember { mutableStateOf(false) } // v5.41: Exclusive Solo by default
    val pal = LocalDeckTheme.current

    LaunchedEffect(feed, st.loaded, st.state, uploadBusy) {
        while (!uploadBusy && st.loaded && st.state == 1) {
            delay(250L)
            feed.sysexToFirmware(WorkstationSysEx.lmidGetStatus())
        }
    }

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

    suspend fun sendUploadStep(
        frame: ByteArray,
        expectAct: Int,
        expectSeq: Int = -1,
    ): com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply.LinearMidiUploadAck? {
        repeat(4) {
            val gen0 = feed.lmidUploadAckGen
            val sent = withContext(Dispatchers.Main) { feed.sysexToFirmware(frame) }
            if (!sent) {
                delay(8L)
                return@repeat
            }
            var waited = 0L
            while (waited < 250L) {
                if (feed.lmidUploadAckGen != gen0) {
                    val ack = feed.lastLmidUploadAck
                    if (ack != null && ack.act == expectAct && (expectSeq < 0 || ack.seq == expectSeq)) {
                        return ack
                    }
                }
                delay(2L)
                waited += 2L
            }
        }
        return null
    }

    fun uploadMidBytes(fileName: String, bytes: ByteArray) {
        if (bytes.isEmpty() || uploadBusy) return
        uploadBusy = true
        uploadPct = 0
        scope.launch {
            try {
                val beginAck = sendUploadStep(WorkstationSysEx.lmidUploadBegin(bytes.size), expectAct = 0)
                if (beginAck == null || !beginAck.ok) {
                    withContext(Dispatchers.Main) {
                        ui.linearMidi = ui.linearMidi.copy(loaded = false, state = 0)
                        feed.toast.show("Linear MIDI begin failed: $fileName", ToastCenter.Tone.NEUTRAL, 2.2)
                    }
                    return@launch
                }
                val chunkBytes = 192
                var off = 0
                var seq = 0
                while (off < bytes.size) {
                    val len = minOf(chunkBytes, bytes.size - off)
                    val frame = WorkstationSysEx.lmidUploadChunk(seq, bytes, off, len)
                    val chunkAck = sendUploadStep(frame, expectAct = 1, expectSeq = seq)
                    if (chunkAck == null || !chunkAck.ok) {
                        withContext(Dispatchers.Main) {
                            ui.linearMidi = ui.linearMidi.copy(loaded = false, state = 0)
                            feed.toast.show("Linear MIDI upload failed at $uploadPct%: $fileName", ToastCenter.Tone.NEUTRAL, 2.4)
                        }
                        return@launch
                    }
                    off += len
                    seq++
                    uploadPct = ((off * 100L) / bytes.size).toInt().coerceIn(0, 100)
                }
                val commitAck = sendUploadStep(WorkstationSysEx.lmidUploadCommit(), expectAct = 2)
                if (commitAck == null || !commitAck.ok) {
                    withContext(Dispatchers.Main) {
                        ui.linearMidi = ui.linearMidi.copy(loaded = false, state = 0)
                        feed.toast.show("Linear MIDI load failed: $fileName", ToastCenter.Tone.NEUTRAL, 2.4)
                    }
                    return@launch
                }
                withContext(Dispatchers.Main) {
                    ui.linearMidi = ui.linearMidi.copy(
                        loaded = true,
                        state = 0,
                        fileName = fileName,
                        numSources = commitAck.numSources,
                        totalBars = commitAck.totalBars,
                        sources = emptyList(),
                    )
                    feed.toast.show(
                        "Loaded Linear MIDI: $fileName (${commitAck.numSources} trks, ${commitAck.totalBars} bars)",
                        ToastCenter.Tone.OK,
                        2.0,
                    )
                    feed.sysexToFirmware(WorkstationSysEx.lmidGetStatus())
                }
                val nSrc = commitAck.numSources.coerceIn(1, 16)
                for (si in 0 until nSrc) {
                    delay(15L)
                    withContext(Dispatchers.Main) {
                        feed.sysexToFirmware(WorkstationSysEx.lmidGetTrackInfo(si))
                    }
                }
            } finally {
                uploadBusy = false
                uploadPct = 0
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
                        if (uploadBusy) "LOADING ${uploadPct}%" else "LOAD .MID",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color(0xFF0A1014)),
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
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = if (st.loaded) pal.textAccent(DECK_CYAN) else pal.textMuted),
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
                scope.launch {
                    delay(20L)
                    withContext(Dispatchers.Main) {
                        feed.sysexToFirmware(WorkstationSysEx.lmidGetStatus())
                    }
                }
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
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = pal.textPrimary),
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
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = pal.textPrimary),
            )
            DeckMiniBtn("+", "lmid-loop-b-next") {
                val nextB = st.loopEndBar + 1
                ui.linearMidi = st.copy(loopEndBar = nextB)
                feed.sysexToFirmware(WorkstationSysEx.lmidSetLoop(st.loopEnabled, st.loopStartBar, nextB))
            }
        }

        // v5.41: Quick mix toolbar (ALL / ONLY SEL / MUTE ALL / SOLO: EXCL | MULTI)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            DeckMiniBtn("ALL TRACKS", "lmid-all-on", Modifier.weight(1f), active = false, accent = DECK_CYAN) {
                val cleared = st.sources.map { it.copy(mute = false, solo = false) }
                ui.linearMidi = st.copy(sources = cleared)
                feed.sysexToFirmware(WorkstationSysEx.lmidBatchAction(0, 0))
            }
            DeckMiniBtn("ONLY SEL", "lmid-only-sel", Modifier.weight(1f), active = false, accent = Color(0xFFF5B731)) {
                val sel = st.selectedSourceIdx.coerceIn(0, 15)
                val updated = st.sources.map { it.copy(solo = it.srcIdx == sel, mute = if (it.srcIdx == sel) false else it.mute) }
                ui.linearMidi = st.copy(sources = updated)
                feed.sysexToFirmware(WorkstationSysEx.lmidBatchAction(1, sel))
            }
            DeckMiniBtn("MUTE ALL", "lmid-mute-all", Modifier.weight(0.9f), active = false, accent = Palette.recGlyph) {
                val updated = st.sources.map { it.copy(mute = true, solo = false) }
                ui.linearMidi = st.copy(sources = updated)
                feed.sysexToFirmware(WorkstationSysEx.lmidBatchAction(3, 0))
            }
            DeckMiniBtn(
                if (soloMulti) "SOLO: MULTI" else "SOLO: EXCL",
                "lmid-solo-mode",
                Modifier.weight(1.05f),
                active = soloMulti,
                accent = Color(0xFFF5B731),
            ) {
                soloMulti = !soloMulti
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
                        BasicText("M", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color.White))
                    }
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (src.solo) Color(0xFFF5B731) else pal.keycapTop)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                if (!soloMulti) {
                                    val alreadySole = src.solo && st.sources.count { it.solo } == 1
                                    val nextList = (0 until rowCount).map { idx ->
                                        val base = st.sources.firstOrNull { it.srcIdx == idx } ?: LinearMidiSourceUiState(srcIdx = idx)
                                        base.copy(
                                            solo = if (alreadySole) false else (idx == i),
                                            mute = if (!alreadySole && idx == i) false else base.mute,
                                        )
                                    }
                                    ui.linearMidi = st.copy(sources = nextList)
                                    feed.sysexToFirmware(WorkstationSysEx.lmidBatchAction(1, i))
                                } else {
                                    updateSourceRoute(src.copy(solo = !src.solo, mute = if (!src.solo) false else src.mute))
                                }
                            }
                            .testTag("lmid-src-solo-$i"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "S",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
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
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Color(0xFFCBD5E1), textAlign = TextAlign.Center),
                    )
                    DeckMiniBtn("+", "lmid-src-tr-inc-$i") {
                        updateSourceRoute(src.copy(transpose = (src.transpose + 1).coerceIn(-24, 24)))
                    }
                }
            }
        }

        // Quantize + v5.42 Multi-track Import (ALL / ACTIVE) + single-track EXTRACT A-B -> STEP
        DeckSegmentedRow("Quant", LMID_QDIV_NAMES, st.extractQuantDiv.coerceIn(0, 3), "lmid-qdiv", DECK_CYAN) { q ->
            ui.linearMidi = st.copy(extractQuantDiv = q)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val sb = if (st.loopEnabled) st.loopStartBar + 1 else 1
            val eb = if (st.loopEnabled) st.loopEndBar + 1 else 0
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(DECK_CYAN)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        feed.sysexToFirmware(WorkstationSysEx.lmidExportToStep(sb, eb, st.extractQuantDiv, mode = 1))
                        feed.requestTelemRefresh(immediate = true)
                        feed.toast.show(
                            "Imported ALL tracks → Step Seq (${LMID_QDIV_NAMES[st.extractQuantDiv.coerceIn(0, 3)]})",
                            ToastCenter.Tone.OK,
                            1.8,
                        )
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .testTag("lmid-import-all"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "IMPORT ALL → T1..T8",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = Color(0xFF0A1014)),
                    maxLines = 1,
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF1F2A33))
                    .border(1.dp, DECK_CYAN, RoundedCornerShape(9.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        feed.sysexToFirmware(WorkstationSysEx.lmidExportToStep(sb, eb, st.extractQuantDiv, mode = 0))
                        feed.requestTelemRefresh(immediate = true)
                        feed.toast.show(
                            "Imported ACTIVE tracks (Mute/Solo) → Step Seq",
                            ToastCenter.Tone.OK,
                            1.8,
                        )
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .testTag("lmid-import-active"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "IMPORT ACTIVE → STEP",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = DECK_CYAN),
                    maxLines = 1,
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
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
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color(0xFF0A1014)),
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ArpPro536Card(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val haptic = LocalHapticFeedback.current
    var mode by remember(trk) { mutableIntStateOf(ui.arpMode) }
    var rate by remember(trk) { mutableIntStateOf(2) }
    var oct by remember(trk) { mutableIntStateOf(1) }
    var gate by remember(trk) { mutableIntStateOf(96) }
    var velContour by remember(trk) { mutableIntStateOf(0) }
    var clkSync by remember(trk) { mutableIntStateOf(0) }
    var legato by remember(trk) { mutableIntStateOf(0) }
    var saveArm by remember { mutableIntStateOf(0) }

    fun pushArp() {
        ui.arpMode = mode
        feed.sysexToFirmware(
            WorkstationSysEx.arpPro536Set(trk, mode, rate, oct, gate, velContour, clkSync, legato == 1)
        )
    }

    DeckRackModule(
        title = "ARP PRO & 8 SNAPSHOTS · T${trk + 1} (V5.36)",
        accent = accent,
        ledOn = mode > 0,
        modifier = modifier.fillMaxWidth().testTag("arp-pro-536-card"),
        headerTrailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DeckMiniBtn(if (legato == 1) "LEGATO" else "STD GATE", "arp536-legato", active = legato == 1, accent = DECK_ACCENT_ENV) {
                    legato = 1 - legato; pushArp()
                }
                DeckMiniBtn(if (saveArm == 1) "SAVE ARM" else "RECALL", "arp536-snap-arm", active = saveArm == 1, accent = Color(0xFFFF8631)) {
                    saveArm = 1 - saveArm
                }
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckHardwareKnob("MODE", mode, 0f..29f, if (mode == 0) "OFF" else "M$mode", accent, "arp536-mode", defaultValue = 0, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                mode = it.coerceIn(0, 29); pushArp()
            }
            DeckHardwareKnob("RATE", rate, 0f..9f, DIV_ORDER_LABELS.getOrElse(rate) { "$rate" }, DECK_ACCENT_FLT, "arp536-rate", defaultValue = 2, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                rate = it.coerceIn(0, 9); pushArp()
            }
            DeckHardwareKnob("OCT", oct, 1f..4f, "${oct}O", DECK_ACCENT_OSC, "arp536-oct", defaultValue = 1, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                oct = it.coerceIn(1, 4); pushArp()
            }
            DeckHardwareKnob("GATE", gate, 1f..127f, "$gate", DECK_ACCENT_ENV, "arp536-gate", defaultValue = 96, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                gate = it.coerceIn(1, 127); pushArp()
            }
        }
        DeckSegmentedRow("Vel", ARP_VEL_CONTOURS, velContour, "arp536-vel", accent, compactTitleWidth = true) {
            velContour = it; pushArp()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                DeckSegmentedRow("Sync", ARP_CLK_SYNCS, clkSync, "arp536-sync", DECK_ACCENT_FLT, compactTitleWidth = true) {
                    clkSync = it; pushArp()
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (0 until 8).forEach { s ->
                DeckMiniBtn("S${s + 1}", "arp536-snap-$s", active = false, accent = accent, modifier = Modifier.weight(1f)) {
                    feed.sysexToFirmware(
                        if (saveArm == 1) WorkstationSysEx.arpSnapSave(trk, s)
                        else WorkstationSysEx.arpSnapRecall(trk, s)
                    )
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    feed.toast.show("ARP Snap ${s + 1} ${if (saveArm == 1) "Saved" else "Recalled"}", ToastCenter.Tone.OK, 1.2)
                    if (saveArm == 1) saveArm = 0
                }
            }
        }
    }
}
