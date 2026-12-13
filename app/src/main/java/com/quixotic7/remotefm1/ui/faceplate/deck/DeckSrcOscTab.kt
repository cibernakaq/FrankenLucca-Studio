// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 1 (1 · SRC / OSC):
//   - Adaptive engine-aware deck for #52 VOX PRO v2, #55 HYPER8 v2, #57 SEEDS, #61 VITALIS, #53 SURGE XT, #56 VA PRO / #26 J-106
//   - Universal PARAM 8 live KN1..KN8 sliders for all 69 engines
package com.quixotic7.remotefm1.ui.faceplate.deck

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.SurgeXtScenePanel
import com.quixotic7.remotefm1.ui.faceplate.VitalisWavetablePanel
import com.quixotic7.remotefm1.ui.faceplate.VoiceAndJunoPanel
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.roundToInt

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

@Composable
internal fun DeckSrcOscTab(
    ui: FaceplateUi,
    feed: PanelFeed,
    prefs: SharedPreferences,
    accent: Color,
    srcView: StudioDeckSrcView,
    onSelectSrcView: (StudioDeckSrcView) -> Unit,
) {
    val engId = resolveFrankenLuccaEngineAlias(ui.liveEngineId ?: ui.v090State.engineId)
    val engName = frankenLuccaEngineById(engId)?.name ?: "ENG #$engId"
    val trk = ui.activePart.coerceIn(0, 7)

    LaunchedEffect(trk, engId) {
        if (engId == 52) feed.sysexToFirmware(WorkstationSysEx.voxproGet(trk))
        if (engId == 55) feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
    }

    val effectiveView = if (srcView == StudioDeckSrcView.AUTO) {
        when (engId) {
            52 -> StudioDeckSrcView.VOX_PRO
            55 -> StudioDeckSrcView.HYPER8
            57 -> StudioDeckSrcView.SEEDS
            61 -> StudioDeckSrcView.VITALIS
            53 -> StudioDeckSrcView.SURGE
            else -> StudioDeckSrcView.VOICE_JN80
        }
    } else {
        srcView
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Source sub-deck switcher (also preserves soundlab-tab-voice / vitalis / surge testTags)
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (view in StudioDeckSrcView.entries) {
                val active = srcView == view
                val label = if (view == StudioDeckSrcView.AUTO) "AUTO ($engName)" else view.label
                val tag = view.legacyTag ?: "deck-src-view-${view.name.lowercase()}"
                Box(
                    Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) accent else Palette.sheetRaised)
                        .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { onSelectSrcView(view) }
                        .padding(horizontal = 10.dp)
                        .testTag(tag)
                        .semantics { role = Role.Tab; selected = active },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        when (effectiveView) {
            StudioDeckSrcView.VOX_PRO -> {
                VoxPro2DeckCard(ui = ui, feed = feed, accent = accent)
                Param8UniversalDeckCard(ui = ui, feed = feed, accent = accent)
            }
            StudioDeckSrcView.HYPER8 -> {
                Hyper8V2OscDeckCard(ui = ui, feed = feed, accent = accent)
                Param8UniversalDeckCard(ui = ui, feed = feed, accent = accent)
            }
            StudioDeckSrcView.SEEDS -> {
                SeedsDeepDeckCard(ui = ui, feed = feed, accent = accent)
                Param8UniversalDeckCard(ui = ui, feed = feed, accent = accent)
            }
            StudioDeckSrcView.VITALIS -> VitalisWavetablePanel(ui = ui, feed = feed, state = ui.v090State)
            StudioDeckSrcView.SURGE -> SurgeXtScenePanel(ui = ui, feed = feed)
            StudioDeckSrcView.VOICE_JN80 -> {
                VoiceAndJunoPanel(ui = ui, feed = feed, prefs = prefs, state = ui.v090State)
                Param8UniversalDeckCard(ui = ui, feed = feed, accent = accent)
            }
            StudioDeckSrcView.PARAM8, StudioDeckSrcView.AUTO -> {
                Param8UniversalDeckCard(ui = ui, feed = feed, accent = accent)
            }
        }
    }
}

/** `#52 VOX PRO v2` Singing + Auto-SATB Choral Deck (`ED_CRV op 89`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoxPro2DeckCard(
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

    DeckCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DeckSectionHeader("#52 VOX PRO v2 · SINGING & SATB", DECK_CYAN)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeckMiniBtn("SYNC", "voxpro-sync") {
                    feed.sysexToFirmware(WorkstationSysEx.voxproGet(trk))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                DeckMiniBtn("PRESET", "voxpro-sync-preset") {
                    feed.sysexToFirmware(WorkstationSysEx.voxproSyncPreset(trk, 0))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        DeckSegmentedRow("Register", VOX_REG_NAMES, st.regMode, "voxpro-reg", DECK_CYAN) { setField(0, it) }
        DeckSegmentedRow("Consonant", VOX_ARTIC_NAMES, st.articType, "voxpro-artic", DECK_CYAN) { setField(1, it) }
        DeckSegmentedRow("Diphthong", VOX_DIPH_NAMES, st.diphthongId, "voxpro-diph", accent) { setField(2, it) }
        DeckSegmentedRow("Melisma In", VOX_MEL_IN_NAMES, st.melismaIn, "voxpro-mel-in", Palette.orange) { setField(3, it) }
        DeckSegmentedRow("Melisma Out", VOX_MEL_OUT_NAMES, st.melismaOut, "voxpro-mel-out", Palette.orange) { setField(4, it) }
        DeckSliderRow("Melisma Amt", st.melismaAmt, 0f..127f, "${st.melismaAmt}", Palette.orange, "voxpro-mel-amt") { setField(5, it) }
        DeckSegmentedRow("AUTO-SATB", VOX_POLY_NAMES, st.polyMode, "voxpro-poly", DECK_CYAN) { setField(6, it) }

        val panDisplay = (st.stagePan - 64).let { if (it == 0) "C" else if (it > 0) "R$it" else "L${-it}" }
        DeckSliderRow("Stage Pan", st.stagePan, 0f..127f, panDisplay, DECK_CYAN, "voxpro-stage-pan") { setField(7, it) }
        DeckSliderRow("Vib Delay", st.vibDelay, 0f..127f, "${st.vibDelay}", accent, "voxpro-vib-delay") { setField(8, it) }
        DeckSliderRow("Vib Rate", st.vibRate, 0f..127f, "${st.vibRate}", accent, "voxpro-vib-rate") { setField(9, it) }
        DeckSliderRow("Vib Depth", st.vibDepth, 0f..127f, "${st.vibDepth}", accent, "voxpro-vib-depth") { setField(10, it) }
        DeckSliderRow("Humanize", st.humanize, 0f..127f, "${st.humanize}", DECK_CYAN, "voxpro-humanize") { setField(11, it) }
    }
}

/** `#55 HYPER8 v2` 8-Operator FM/PM/PW/Sync/PD Deck (`op 90 sub 4` + `op 75`). */
@Composable
private fun Hyper8V2OscDeckCard(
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

    DeckCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DeckSectionHeader("#55 HYPER8 v2 · 8-OP KERNEL", DECK_CYAN)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeckMiniBtn("ALG ${st.morphAlg0 + 1}↔${st.morphAlg7 + 1}", "hyper8-alg-badge", active = !st.customMatrix) {
                    val nextCustom = !st.customMatrix
                    ui.hyper8V2State = st.copy(customMatrix = nextCustom)
                }
                DeckMiniBtn("SYNC", "hyper8-sync") {
                    feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        // 8-Operator selector strip
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until 8) {
                val active = selOp == i
                Box(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) DECK_CYAN else Palette.sheetRaised)
                        .border(1.dp, if (active) DECK_CYAN else Palette.sheetBorder, RoundedCornerShape(7.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            ui.hyper8V2State = st.copy(selectedOp = i)
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("hyper8-op-$i"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "OP${i + 1}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        // Wave stepper (0..95)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                "Wave",
                Modifier.width(72.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            DeckMiniBtn("◀", "hyper8-wave-prev") {
                val w = (op.wave + 95) % 96
                updateOp(op.copy(wave = w), syncExt = true, syncCore = false)
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0B0E14))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                    .testTag("hyper8-wave-name"),
                contentAlignment = Alignment.Center,
            ) {
                val wName = H8_WAVE_GROUPS.getOrElse(op.wave) { "W${op.wave}" }
                BasicText(
                    "${op.wave}: $wName",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = DECK_CYAN),
                    maxLines = 1,
                )
            }
            DeckMiniBtn("▶", "hyper8-wave-next") {
                val w = (op.wave + 1) % 96
                updateOp(op.copy(wave = w), syncExt = true, syncCore = false)
            }
        }

        DeckSegmentedRow("Mod Mode", H8_MOD_MODES, op.mode.coerceIn(0, 6), "hyper8-op-mode", accent) { mode ->
            updateOp(op.copy(mode = mode), syncExt = false, syncCore = true)
        }
        DeckSliderRow("Coarse", op.coarse, 0f..31f, "${op.coarse}x", DECK_CYAN, "hyper8-op-coarse") { c ->
            updateOp(op.copy(coarse = c), syncExt = false, syncCore = true)
        }
        DeckSliderRow("Fine", op.fine, 0f..99f, "+${op.fine}", DECK_CYAN, "hyper8-op-fine") { f ->
            val nextOps = st.ops.toMutableList().apply { set(selOp, op.copy(fine = f)) }
            ui.hyper8V2State = st.copy(ops = nextOps)
        }
        DeckSliderRow("Op Level", op.level, 0f..127f, "${op.level}", accent, "hyper8-op-level") { lvl ->
            updateOp(op.copy(level = lvl), syncExt = false, syncCore = true)
        }
        DeckSliderRow(
            "Key Scale",
            op.kbdScale,
            -64f..63f,
            op.kbdScale.let { if (it > 0) "+$it" else "$it" },
            Palette.orange,
            "hyper8-op-kbdscale",
        ) { ks ->
            updateOp(op.copy(kbdScale = ks), syncExt = true, syncCore = false)
        }
        DeckSliderRow("ADAA2 FB", op.fbAmt, 0f..127f, "${op.fbAmt}", Palette.orange, "hyper8-op-fb") { fb ->
            updateOp(op.copy(fbAmt = fb), syncExt = true, syncCore = false)
        }
        val panDisp = (op.pan - 64).let { if (it == 0) "C" else if (it > 0) "R$it" else "L${-it}" }
        DeckSliderRow("Op Pan", op.pan, 0f..127f, panDisp, DECK_CYAN, "hyper8-op-pan") { p ->
            updateOp(op.copy(pan = p), syncExt = true, syncCore = false)
        }
    }
}

/** `#57 SEEDS` Deep Macro / Particle / Resonator / Kernels parameter bank (`E1..E8`). */
@Composable
private fun SeedsDeepDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val localVals = remember(ui.activePart) {
        androidx.compose.runtime.mutableStateListOf<Int>().apply {
            for (i in 0 until 8) add(ui.slotTelem.getOrNull(i)?.normVal?.takeIf { it in 0..127 } ?: 64)
        }
    }
    DeckCard {
        DeckSectionHeader("#57 SEEDS · GRANULAR & KERNELS (E1–E8)", DECK_CYAN)
        for (i in 0 until 8) {
            val slotLbl = ui.slotTelem.getOrNull(i)?.label?.takeIf { it.isNotBlank() } ?: SEEDS_PARAM_LABELS[i]
            DeckSliderRow(
                title = slotLbl,
                value = localVals[i],
                range = 0f..127f,
                display = "${localVals[i]}",
                accent = if (i < 4) DECK_CYAN else accent,
                tag = "seeds-e$i",
            ) { next ->
                localVals[i] = next
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E0 + i, next))
                feed.requestTelemRefresh()
            }
        }
    }
}

/** Universal live `PARAM 8` (`KN1..KN8`) direct telemetry strip for all 69 engines. */
@Composable
internal fun Param8UniversalDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    var localSlotFallback by remember(ui.activePart, ui.liveEngineId) { mutableIntStateOf(0) }
    val row1Knobs = PanelKnob.KN

    DeckCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DeckSectionHeader("PARAM 8 · LIVE KN1–KN8", accent)
            DeckMiniBtn("SYNC", "deck-param8-sync") {
                feed.requestTelemRefresh(immediate = true)
            }
        }
        for (i in 0 until 8) {
            val slot = ui.slotTelem.getOrNull(i)
            val label = slot?.label?.takeIf { it.isNotBlank() } ?: "KN${i + 1}"
            val val7 = (slot?.normVal?.takeIf { it in 0..127 } ?: 64)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    label,
                    Modifier.width(74.dp),
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(10.5f), color = Palette.sheetText),
                    maxLines = 1,
                )
                Slider(
                    value = val7.toFloat(),
                    onValueChange = { raw ->
                        val next = raw.roundToInt().coerceIn(0, 127)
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
                    },
                    valueRange = 0f..127f,
                    modifier = Modifier.weight(1f).testTag("deck-param8-slider-$i"),
                    colors = SliderDefaults.colors(
                        thumbColor = if (i < 4) accent else DECK_CYAN,
                        activeTrackColor = if (i < 4) accent else DECK_CYAN,
                        inactiveTrackColor = Palette.sheetRaised,
                    ),
                )
                BasicText(
                    "$val7",
                    Modifier.width(34.dp),
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2, textAlign = TextAlign.End),
                )
            }
        }
    }
}
