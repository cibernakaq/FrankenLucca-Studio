// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 1 (1 · OSC / ENG) — Multi-Column Hardware Oscillator & Engine Cockpit
package com.quixotic7.remotefm1.ui.faceplate.deck

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.SlotTelem
import com.quixotic7.remotefm1.ui.faceplate.SurgeXtScenePanel
import com.quixotic7.remotefm1.ui.faceplate.VitalisWavetablePanel
import com.quixotic7.remotefm1.ui.faceplate.VoiceAndJunoPanel
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.commitV090Config
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val VOX_REG_NAMES = listOf("AUTO", "CHEST", "MIXED", "HEAD", "FALS", "FRY")
private val VOX_ARTIC_NAMES = listOf("NONE", "M/N", "L", "S/SH", "P/T/K", "B/D/G", "H")
private val VOX_DIPH_NAMES = listOf("OFF", "AI", "EI", "OI", "AU", "OU", "IA", "UA")
private val VOX_MEL_IN_NAMES = listOf("OFF", "SCOOP", "GRC+", "GRC-", "TURN")
private val VOX_MEL_OUT_NAMES = listOf("OFF", "FALL", "TVIB", "FLIP")
private val VOX_POLY_NAMES = listOf("SOLO", "SATB", "SATB+OCT")

private val H8_MOD_MODES = listOf("PM", "FM", "PW", "SYNC", "PD1", "PD2", "PD3")
private val H8_WAVE_GROUPS = listOf(
    "SINE", "TRI", "SAW", "SQR", "HALF", "ABS", "QUART", "PULSE",
    "BENT", "HOLLOW", "SUPSAW", "NOISE", "K-FOLD", "K-HYPR",
    "TX2", "TX3", "TX4", "TX5", "TX6", "TX7", "TX8", "PARAB",
    "ORG84", "ORG822", "ORGFUL", "REED", "FLUTE", "CHIME", "BELL17", "METCL",
    "SUBOCT", "FIFTH", "VOW-A", "VOW-E", "VOW-I", "VOW-O", "VOW-U", "FORM-N",
    "FORM-C", "FORM-B", "CHEB2", "CHEB3", "CHEB4", "CHEB5", "SYNCPK", "SAWWRM",
    "SAWFAT", "PLS25", "PLS12", "TRIFLD", "SINFOL", "HARD", "RESPK", "RESNT",
    "BIT4", "STAIR8", "BELLRG", "GONG", "PINK", "CRISP", "WARPS", "OCTSAW",
    "GLASSH", "HYPR", "ORG-B3", "PIPE", "STR-EN", "CELLO", "HARP", "CLAV",
    "CLARIN", "OBOE", "BASSN", "SAX", "HORN", "TINE", "MARIMB", "VIBES",
    "GONG-D", "GAMELN", "VOX-S", "VOX-A", "VOX-T", "VOX-B", "FLD-S2", "FLD-S3",
    "CHB-OD", "CHB-EV", "NS-LP", "NS-BP", "NS-AIR", "NS-VLV", "ASYM1", "ASYM2",
    "TYNE", "GLASS",
)

private val SEEDS_PARAM_LABELS = listOf(
    "Density", "Scatter", "Grain Size", "Resonator",
    "Kernels", "Feedback", "Spread", "Morph",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberDeckSrcOscTabSpec(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    onOpenDrawer: (StudioDeckFloatingDrawer) -> Unit,
    isActiveTab: Boolean = true,
): DeckGeometryATabSpec {
    val engId = resolveFrankenLuccaEngineAlias(ui.liveEngineId ?: ui.v090State.engineId)
    val engName = frankenLuccaEngineById(engId)?.name ?: "ENG #$engId"
    val trk = ui.activePart.coerceIn(0, 7)
    val state = ui.v090State
    var slotBump by remember(trk, engId) { mutableIntStateOf(0) }

    LaunchedEffect(trk, engId) {
        if (engId == 52) feed.sysexToFirmware(WorkstationSysEx.voxproGet(trk))
        if (engId == 55) feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
        if (engId == 96) feed.sysexToFirmware(V548ParitySysEx.morphoRdGet(trk))
        if (GuitarArticSpec.isStringEngine(engId)) feed.sysexToFirmware(V548ParitySysEx.guitarArticGet(trk))
    }

    val defaultEngineDrawer = when (engId) {
        7 -> StudioDeckFloatingDrawer.TONEWHEEL
        13 -> StudioDeckFloatingDrawer.SLICE_PRO
        17 -> StudioDeckFloatingDrawer.WSEQ
        22 -> StudioDeckFloatingDrawer.VECTOR_ENV
        52 -> StudioDeckFloatingDrawer.VOX_PRO
        55 -> StudioDeckFloatingDrawer.HYPER8
        57 -> StudioDeckFloatingDrawer.SEEDS
        61 -> StudioDeckFloatingDrawer.VITALIS
        62 -> StudioDeckFloatingDrawer.FAUNA_BIOLAB
        53 -> StudioDeckFloatingDrawer.SURGE
        63 -> StudioDeckFloatingDrawer.DSP_AI
        75 -> StudioDeckFloatingDrawer.SUBHARM
        88 -> StudioDeckFloatingDrawer.MODULAR_X
        else -> StudioDeckFloatingDrawer.VOICE_JN80
    }

    val row1Knobs = PanelKnob.KN
    val contextKnobs = remember(slotBump, trk, engId, ui.slotTelem.size) {
        (0 until 8).map { i ->
            val slot = ui.slotTelem.getOrNull(i)
            val lbl = (slot?.label?.takeIf { it.isNotBlank() } ?: "KN${i + 1}").uppercase()
            val v = slot?.normVal?.takeIf { it in 0..127 } ?: 64
            DeckContextKnobSpec(
                label = lbl,
                value = v,
                display = "$v",
                defaultValue = 64,
            ) { next ->
                val d = (next - v).coerceIn(-16, 16)
                if (d != 0) {
                    if (i < 4) feed.turn(row1Knobs[i], d)
                    else feed.sysexToFirmware(WorkstationSysEx.knobRow2(i - 4, d))
                    ui.slotTelem[i] = SlotTelem(label = lbl, normVal = next)
                    slotBump++
                }
            }
        }
    }

    return DeckGeometryATabSpec(
        lcdPageLabel = "LCD: EDIT > SRC",
        bankATitle = "OSC CORE · $engName (E1–E8)",
        bankAContent = {
            if (slotBump < 0) Unit
            for (row in 0..1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (c in 0..3) {
                        val i = row * 4 + c
                        val slot = ui.slotTelem.getOrNull(i)
                        val lbl = (slot?.label?.takeIf { it.isNotBlank() } ?: "E${i + 1}").uppercase()
                        val v = slot?.normVal?.takeIf { it in 0..127 } ?: 64
                        DeckHardwareKnob(
                            label = lbl,
                            value = v,
                            range = 0f..127f,
                            display = "$v",
                            accent = accent,
                            tag = "deck-osc-banka-$i",
                            defaultValue = 64,
                            knobSize = 27.dp,
                            modifier = Modifier.weight(1f),
                            modDeltaProvider = { ui.modRings.getOrElse(i) { 0f } },
                        ) { next ->
                            val d = (next - v).coerceIn(-16, 16)
                            if (d != 0) {
                                if (i < 4) feed.turn(row1Knobs[i], d)
                                else feed.sysexToFirmware(WorkstationSysEx.knobRow2(i - 4, d))
                                ui.slotTelem[i] = SlotTelem(label = lbl, normVal = next)
                                slotBump++
                            }
                        }
                    }
                }
            }
        },
        bankB1Title = "VOICE & JUNO ANALOG",
        bankB1LedOn = isActiveTab,
        bankB1Content = {
            DeckSegmentedRow("Alloc", listOf("STEAL", "ACTIVE"), state.voiceAlloc.coerceIn(0, 1), "deck-v090-alloc", accent, compactTitleWidth = true) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VOICE_ALLOC, idx)
            }
            DeckSegmentedRow("Catch", listOf("JUMP", "JOIN"), state.takeover.coerceIn(0, 1), "deck-v090-catch", accent, compactTitleWidth = true) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_TAKEOVER, idx)
            }
            DeckSliderRow("Spread", state.voiceSpread, 0f..100f, "${state.voiceSpread}%", accent, "deck-v090-spread", defaultValue = 0) {
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VOICE_SPREAD, it)
            }
        },
        bankB2Title = "CHORUS & VOICE STAGE",
        bankB2LedOn = state.junoChorus != 0 || state.junoVcfInv,
        bankB2Content = {
            DeckSegmentedRow("Chorus", listOf("OFF", "I", "II", "I+II"), state.junoChorus.coerceIn(0, 3), "deck-v090-chorus", accent, compactTitleWidth = true) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_CHORUS, idx)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn(
                    label = if (state.junoVca == 0) "VCA: ENV" else "VCA: GATE",
                    tag = "deck-v090-vca",
                    active = state.junoVca == 0,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                ) {
                    commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_VCA, if (state.junoVca == 0) 1 else 0)
                }
                DeckMiniBtn(
                    label = if (state.junoVcfInv) "VCF INV" else "VCF NORM",
                    tag = "deck-v090-vcf-inv",
                    active = state.junoVcfInv,
                    accent = DECK_ACCENT_ENV,
                    modifier = Modifier.weight(1f),
                ) {
                    commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_VCF_INV, if (!state.junoVcfInv) 1 else 0)
                }
            }
            DeckSliderRow("LFO Dly", state.junoLfoDly, 0f..127f, "${state.junoLfoDly}", accent, "deck-v090-lfo-dly", defaultValue = 0) {
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_LFO_DLY, it)
            }
        },
        contextTitle = "LIVE PARAMETER & MACRO ENCODER STRIP (1 · SRC / OSC)",
        contextKnobs = contextKnobs,
        lowerStripContent = {
            DeckRackModule(
                title = "OSCILLATOR WAVEFORM & HARMONIC SCOPE",
                accent = accent,
                ledOn = isActiveTab,
                headerTrailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (defaultEngineDrawer != StudioDeckFloatingDrawer.VOICE_JN80) {
                            DeckMiniBtn("OPEN ${defaultEngineDrawer.label} ↗", "deck-src-open-active", active = true, accent = accent) {
                                onOpenDrawer(defaultEngineDrawer)
                            }
                        }
                        DeckMiniBtn("PARAM 8 ↗", "deck-src-open-param8", active = false, accent = DECK_ACCENT_FLT) {
                            onOpenDrawer(StudioDeckFloatingDrawer.PARAM8)
                        }
                        DeckMiniBtn("CORE PAGES ↗", "deck-src-open-core-pages", active = false, accent = accent) {
                            onOpenDrawer(StudioDeckFloatingDrawer.CORE_PAGES)
                        }
                    }
                },
            ) {
                DeckSrcOscVisualizer(ui = ui, feed = feed, accent = accent, isActiveTab = isActiveTab, height = 128.dp)
            }
            if (ui.liveEngineId == 96) {
                val ms = ui.morphoRdState
                var mrdImp by remember(ui.activePart, ms.synced, ms.impact) { mutableIntStateOf(if (ms.synced && ms.trk == ui.activePart) ms.impact else 88) }
                var mrdTraj by remember(ui.activePart, ms.synced, ms.traj) { mutableIntStateOf(if (ms.synced && ms.trk == ui.activePart) ms.traj else 0) }
                var mrdPos by remember(ui.activePart, ms.synced, ms.manualPos) { mutableIntStateOf(if (ms.synced && ms.trk == ui.activePart) ms.manualPos else 64) }
                fun pushMrd() {
                    val rc = feed.morphoRdSet(ui.activePart, mrdImp, mrdTraj, mrdPos)
                    if (rc < 0) {
                        feed.sysexToFirmware(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 96, 1, ui.activePart.coerceIn(0, 7).toByte(), mrdImp.toByte(), mrdTraj.toByte(), mrdPos.toByte(), 0xF7.toByte()))
                    }
                }
                DeckRackModule(title = "MORPHO-RD · IMPACT & A↔B TRAJECTORY", accent = Color(0xFF2DD4BF), ledOn = true) {
                    DeckSegmentedRow("Traj", listOf("EVOLVE", "PING-PONG", "SINE", "MANUAL"), mrdTraj, "mrd-traj", Color(0xFF2DD4BF), compactTitleWidth = true) {
                        mrdTraj = it; pushMrd()
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            DeckSliderRow("Impact", mrdImp, 0f..127f, "${(mrdImp * 100) / 127}%", accent, "mrd-impact", defaultValue = 88) {
                                mrdImp = it; pushMrd()
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            DeckSliderRow("Pos A↔B", mrdPos, 0f..127f, "${(mrdPos * 100) / 127}%", Color(0xFF2DD4BF), "mrd-pos", defaultValue = 64) {
                                mrdPos = it; pushMrd()
                            }
                        }
                    }
                }
            }
            if (engId == 63) {
                val wasmNames = remember {
                    listOf(
                        "F:BAMBOO" to 22, "F:BROOK" to 23, "F:CREAK" to 24, "F:CHIME" to 25,
                        "PD:BELL" to 26, "PD:PLUCK" to 27, "PD:ACID" to 28, "PD:CHIME" to 29,
                        "F:RAIN" to 30, "F:ROOSTR" to 31, "F:THUNDR" to 32, "F:KNOCK" to 33,
                    )
                }
                DeckRackModule(
                    title = "#63 USER DSP · EMBEDDED FAUST & PLUGDATA WASM",
                    accent = Color(0xFF38BDF8),
                    ledOn = true,
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        for ((lbl, prIdx) in wasmNames) {
                            DeckMiniBtn(
                                label = lbl,
                                tag = "udsp-wasm-preset-$prIdx",
                                active = false,
                                accent = Color(0xFF38BDF8),
                            ) {
                                feed.midiToFirmware(byteArrayOf((0xC0 or trk).toByte(), prIdx.toByte()))
                            }
                        }
                    }
                }
            }
            if (GuitarArticSpec.isStringEngine(ui.liveEngineId ?: -1)) {
                GuitarArticDeckCard(ui = ui, feed = feed, accent = accent)
            }
        },
    )
}

/** `#52 VOX PRO v2` Singing + Auto-SATB Choral Deck (`ED_CRV op 89`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VoxPro2DeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.voxpro2State

    fun setField(fieldId: Int, value: Int) {
        ui.voxpro2State = st.withField(fieldId, value)
        feed.sysexToFirmware(WorkstationSysEx.voxproSetField(trk, fieldId, value))
    }

    DeckRackModule(
        title = "#52 VOX PRO v2 · SINGING & SATB",
        accent = accent,
        headerTrailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("SYNC", "voxpro-sync", accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.voxproGet(trk))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                DeckMiniBtn("PRESET", "voxpro-sync-preset", accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.voxproSyncPreset(trk, 0))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        },
    ) {
        DeckSegmentedRow("Register", VOX_REG_NAMES, st.regMode, "voxpro-reg", accent) { setField(0, it) }
        DeckSegmentedRow("Consonant", VOX_ARTIC_NAMES, st.articType, "voxpro-artic", accent) { setField(1, it) }
        DeckSegmentedRow("Diphthong", VOX_DIPH_NAMES, st.diphthongId, "voxpro-diph", DECK_ACCENT_MOD) { setField(2, it) }
        DeckSegmentedRow("Melisma In", VOX_MEL_IN_NAMES, st.melismaIn, "voxpro-mel-in", DECK_ACCENT_ENV) { setField(3, it) }
        DeckSegmentedRow("Melisma Out", VOX_MEL_OUT_NAMES, st.melismaOut, "voxpro-mel-out", DECK_ACCENT_ENV) { setField(4, it) }
        DeckSegmentedRow("AUTO-SATB", VOX_POLY_NAMES, st.polyMode, "voxpro-poly", accent) { setField(6, it) }

        val panDisplay = (st.stagePan - 64).let { if (it == 0) "C" else if (it > 0) "R$it" else "L${-it}" }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DeckHardwareKnob("MEL AMT", st.melismaAmt, 0f..127f, "${st.melismaAmt}", DECK_ACCENT_ENV, "voxpro-mel-amt", knobSize = 48.dp, modifier = Modifier.weight(1f)) { setField(5, it) }
            DeckHardwareKnob("PAN", st.stagePan, 0f..127f, panDisplay, accent, "voxpro-stage-pan", defaultValue = 64, knobSize = 48.dp, modifier = Modifier.weight(1f)) { setField(7, it) }
            DeckHardwareKnob("VIB DLY", st.vibDelay, 0f..127f, "${st.vibDelay}", DECK_ACCENT_MOD, "voxpro-vib-delay", knobSize = 48.dp, modifier = Modifier.weight(1f)) { setField(8, it) }
            DeckHardwareKnob("VIB RTE", st.vibRate, 0f..127f, "${st.vibRate}", DECK_ACCENT_MOD, "voxpro-vib-rate", knobSize = 48.dp, modifier = Modifier.weight(1f)) { setField(9, it) }
            DeckHardwareKnob("VIB DPT", st.vibDepth, 0f..127f, "${st.vibDepth}", DECK_ACCENT_MOD, "voxpro-vib-depth", knobSize = 48.dp, modifier = Modifier.weight(1f)) { setField(10, it) }
            DeckHardwareKnob("HUMAN", st.humanize, 0f..127f, "${st.humanize}", accent, "voxpro-humanize", knobSize = 48.dp, modifier = Modifier.weight(1f)) { setField(11, it) }
        }
    }
}

/** `#55 HYPER8 v2` 8-Operator FM/PM/PW/Sync/PD Deck (`op 90 sub 4` + `op 75`). */
@Composable
internal fun Hyper8V2OscDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.hyper8V2State
    val selOp = st.selectedOp.coerceIn(0, 7)
    val op = st.ops.getOrElse(selOp) { com.quixotic7.remotefm1.ui.faceplate.Hyper8V2OpUiState() }

    fun updateOp(nextOp: com.quixotic7.remotefm1.ui.faceplate.Hyper8V2OpUiState, syncExt: Boolean, syncCore: Boolean) {
        val nextOps = st.ops.toMutableList().apply { set(selOp, nextOp) }
        ui.hyper8V2State = st.copy(ops = nextOps)
        if (syncCore) {
            feed.sysexToFirmware(
                WorkstationSysEx.hyper8SetOp(trk, selOp, nextOp.wave, nextOp.mode, nextOp.coarse, nextOp.level)
            )
        }
        if (syncExt) {
            feed.sysexToFirmware(
                WorkstationSysEx.hyper8V2SetOpExt(trk, selOp, nextOp.wave, nextOp.kbdScale, nextOp.fbAmt, nextOp.pan)
            )
        }
    }

    DeckRackModule(
        title = "#55 HYPER8 v2 · 8-OP KERNEL",
        accent = accent,
        headerTrailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("ALG ${st.morphAlg0 + 1}↔${st.morphAlg7 + 1}", "hyper8-alg-badge", active = !st.customMatrix, accent = accent) {
                    val nextCustom = !st.customMatrix
                    ui.hyper8V2State = st.copy(customMatrix = nextCustom)
                }
                DeckMiniBtn("SYNC", "hyper8-sync", accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until 8) {
                DeckMiniBtn(
                    label = "OP${i + 1}",
                    tag = "hyper8-op-$i",
                    active = selOp == i,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                ) {
                    ui.hyper8V2State = st.copy(selectedOp = i)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                "WAVE",
                Modifier.width(46.dp),
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = LocalDeckTheme.current.textMuted),
            )
            DeckMiniBtn("◀", "hyper8-wave-prev", accent = accent) {
                val w = (op.wave + 95) % 96
                updateOp(op.copy(wave = w), syncExt = true, syncCore = false)
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(DECK_OLED)
                    .border(1.dp, DECK_BORDER, RoundedCornerShape(6.dp))
                    .testTag("hyper8-wave-name"),
                contentAlignment = Alignment.Center,
            ) {
                val wName = H8_WAVE_GROUPS.getOrElse(op.wave) { "W${op.wave}" }
                BasicText(
                    "${op.wave}: $wName",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
                    maxLines = 1,
                )
            }
            DeckMiniBtn("▶", "hyper8-wave-next", accent = accent) {
                val w = (op.wave + 1) % 96
                updateOp(op.copy(wave = w), syncExt = true, syncCore = false)
            }
        }

        DeckSegmentedRow("Mod Mode", H8_MOD_MODES, op.mode.coerceIn(0, 6), "hyper8-op-mode", accent) { mode ->
            updateOp(op.copy(mode = mode), syncExt = false, syncCore = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DeckHardwareKnob("COARSE", op.coarse, 0f..31f, "${op.coarse}x", accent, "hyper8-op-coarse", knobSize = 48.dp, modifier = Modifier.weight(1f)) {
                updateOp(op.copy(coarse = it), syncExt = false, syncCore = true)
            }
            DeckHardwareKnob("FINE", op.fine, 0f..99f, "+${op.fine}", accent, "hyper8-op-fine", knobSize = 48.dp, modifier = Modifier.weight(1f)) { f ->
                val nextOps = st.ops.toMutableList().apply { set(selOp, op.copy(fine = f)) }
                ui.hyper8V2State = st.copy(ops = nextOps)
            }
            DeckHardwareKnob("LEVEL", op.level, 0f..127f, "${op.level}", DECK_ACCENT_FLT, "hyper8-op-level", knobSize = 48.dp, modifier = Modifier.weight(1f)) {
                updateOp(op.copy(level = it), syncExt = false, syncCore = true)
            }
            DeckHardwareKnob(
                "KEY SCL",
                op.kbdScale,
                -64f..63f,
                op.kbdScale.let { if (it > 0) "+$it" else "$it" },
                DECK_ACCENT_ENV,
                "hyper8-op-kbdscale",
                defaultValue = 0,
                bipolar = true,
                knobSize = 48.dp,
                modifier = Modifier.weight(1f),
            ) { updateOp(op.copy(kbdScale = it), syncExt = true, syncCore = false) }
            DeckHardwareKnob("ADAA2 FB", op.fbAmt, 0f..127f, "${op.fbAmt}", DECK_ACCENT_SEQ, "hyper8-op-fb", knobSize = 48.dp, modifier = Modifier.weight(1f)) {
                updateOp(op.copy(fbAmt = it), syncExt = true, syncCore = false)
            }
            val panDisp = (op.pan - 64).let { if (it == 0) "C" else if (it > 0) "R$it" else "L${-it}" }
            DeckHardwareKnob("PAN", op.pan, 0f..127f, panDisp, accent, "hyper8-op-pan", defaultValue = 64, knobSize = 48.dp, modifier = Modifier.weight(1f)) {
                updateOp(op.copy(pan = it), syncExt = true, syncCore = false)
            }
        }
        WaveScanDeckSection(ui = ui, feed = feed, targetVtl = false, accent = accent)
    }
}

/** `#57 SEEDS` Deep 4-waypoint trajectory, seed envelope & spread deck (`ED_CRV op 94 sub 65`). */
@Composable
internal fun SeedsDeepDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    SeedsDeepDeckCardV2(ui = ui, feed = feed, accent = accent)
}

/** Universal live `PARAM 8` (`KN1..KN8`) 4×2 hardware encoder bank for all 69 engines. */
@Composable
internal fun Param8UniversalDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    var localSlotFallback by remember(ui.activePart, ui.liveEngineId) { mutableIntStateOf(0) }
    val row1Knobs = PanelKnob.KN

    DeckRackModule(
        title = "PARAM 8 · LIVE ENCODER BANK (KN1–KN8)",
        accent = accent,
        headerTrailing = {
            DeckMiniBtn("SYNC", "deck-param8-sync", accent = accent) {
                feed.requestTelemRefresh(immediate = true)
            }
        },
    ) {
        for (row in 0..1) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (c in 0..3) {
                    val i = row * 4 + c
                    val slot = ui.slotTelem.getOrNull(i)
                    val label = slot?.label?.takeIf { it.isNotBlank() } ?: "KN${i + 1}"
                    val val7 = (slot?.normVal?.takeIf { it in 0..127 } ?: 64)
                    DeckHardwareKnob(
                        label = label.uppercase(),
                        value = val7,
                        range = 0f..127f,
                        display = "$val7",
                        accent = if (row == 0) accent else DECK_ACCENT_FLT,
                        tag = "deck-param8-slider-$i",
                        defaultValue = 64,
                        knobSize = 52.dp,
                        modifier = Modifier.weight(1f),
                        modDeltaProvider = { ui.modRings.getOrElse(i) { 0f } },
                    ) { next ->
                        val delta = (next - val7).coerceIn(-16, 16)
                        if (delta != 0) {
                            if (i < 4) {
                                feed.turn(row1Knobs[i], delta)
                            } else {
                                feed.sysexToFirmware(WorkstationSysEx.knobRow2(i - 4, delta))
                            }
                            ui.slotTelem[i] = com.quixotic7.remotefm1.ui.faceplate.SlotTelem(label = label, normVal = next)
                            localSlotFallback++
                        }
                    }
                }
            }
        }
    }
}

private val FAUNA_V2_SPECIES = listOf(
    "SONGBIRD", "CICADA", "CRICKET", "TREEFROG", "BULLFROG", "WOLF HWL", "GROWL", "CETACEAN",
    "AYAYMAMA", "OWL HOOT", "BARN OWL", "LION ROAR", "BELLOW", "BOVINE MOO", "CANID BARK", "BEE BUZZ",
    "MACAW", "HOWLER", "SIREN", "DOLPHIN", "WHALE", "PRIMATE", "WATERFOWL", "MYTH:DRGN",
    "MYTH:KRKN", "MYTH:PHNX", "MYTH:BNSH", "MYTH:QZT", "ROOSTER", "DUCK", "GOOSE", "HEN",
    "CHIMP", "GIBBON", "TITI MONO", "MYTH:GRIF", "MYTH:AMRU",
)

/** `#62 FAUNA v2` Bio-Lab Deep Bioacoustic & Mythic Hybrid Floating Drawer (`ED_CRV op 93`). */
@Composable
internal fun FaunaBioLabDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val haptic = LocalHapticFeedback.current
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.faunaV2State

    LaunchedEffect(trk) {
        feed.sysexToFirmware(WorkstationSysEx.faunaV2Get(trk))
    }

    fun setKey(key: Int, value: Int) {
        ui.faunaV2State = st.withKey(key, value)
        feed.sysexToFirmware(WorkstationSysEx.faunaV2SetKey(trk, key, value))
    }

    DeckRackModule(
        title = "#62 FAUNA v2 · BIO-LAB SCULPTOR",
        accent = accent,
        modifier = Modifier.testTag("fauna-biolab-card"),
        headerTrailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                DeckMiniBtn(
                    label = if (st.active) "BIO ON" else "BYPASS",
                    tag = "fauna-active-toggle",
                    active = st.active,
                    accent = accent,
                ) {
                    setKey(0, if (st.active) 0 else 1)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                DeckMiniBtn("SYNC", "fauna-sync-btn", accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.faunaV2Get(trk))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        },
    ) {
        // Species B selector for dual-species bio-morphing
        val spName = FAUNA_V2_SPECIES.getOrElse(st.speciesB) { "SP ${st.speciesB}" }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                "SPECIES B (#${st.speciesB} $spName)",
                Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(11f),
                    color = pal.textAccent(accent),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DeckMiniBtn("◀ SP-B", "fauna-spb-prev", accent = accent) {
                val nextSp = if (st.speciesB <= 0) FAUNA_V2_SPECIES.lastIndex else st.speciesB - 1
                setKey(1, nextSp)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            DeckMiniBtn("SP-B ▶", "fauna-spb-next", accent = accent) {
                val nextSp = (st.speciesB + 1) % FAUNA_V2_SPECIES.size
                setKey(1, nextSp)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DeckHardwareKnob("MORPH", st.hybridMorph, 0f..127f, "${st.hybridMorph * 100 / 127}%", accent, "fauna-morph", knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(2, it) }
            DeckHardwareKnob("SUBHARM", st.subharm, 0f..127f, "${st.subharm}", DECK_ACCENT_MOD, "fauna-subharm", knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(3, it) }
            DeckHardwareKnob("CHAOS", st.chaos, 0f..127f, "${st.chaos}", DECK_ACCENT_FX, "fauna-chaos", knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(4, it) }
            DeckHardwareKnob("BREATH", st.breathFire, 0f..127f, "${st.breathFire}", DECK_ACCENT_FLT, "fauna-breath", knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(5, it) }
            DeckHardwareKnob("CLICK", st.clickRattle, 0f..127f, "${st.clickRattle}", DECK_ACCENT_ENV, "fauna-click", knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(6, it) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DeckHardwareKnob("PHRASE", st.phraseShape, 0f..127f, "${st.phraseShape}", accent, "fauna-phrase", defaultValue = 64, knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(7, it) }
            DeckHardwareKnob("TRACT", st.tractSize, 0f..127f, "${st.tractSize}", DECK_ACCENT_FLT, "fauna-tract", defaultValue = 64, knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(8, it) }
            DeckHardwareKnob("FORM Q", st.formantQ, 0f..127f, "${st.formantQ}", DECK_ACCENT_FLT, "fauna-formq", defaultValue = 64, knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(9, it) }
            DeckHardwareKnob("STEREO", st.stereoW, 0f..127f, "${st.stereoW}", DECK_ACCENT_FX, "fauna-stereo", defaultValue = 36, knobSize = 46.dp, modifier = Modifier.weight(1f)) { setKey(10, it) }
        }
    }
}
