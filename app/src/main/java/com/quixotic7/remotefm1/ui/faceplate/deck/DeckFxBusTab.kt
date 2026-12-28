// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 5 (5 · FX / BUS) — Multi-Column Hardware Effects & Mix Bus Cockpit
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import kotlin.math.roundToInt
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.MbSplitterNeuralPanel
import com.quixotic7.remotefm1.ui.faceplate.MixerBusPanel
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val PRESET_FX_MODES = listOf("AUTHENTIC", "FULL", "DRY")

@Composable
internal fun rememberDeckFxBusTabSpec(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean = true,
): DeckGeometryATabSpec {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)

    var distSend by remember(trk) { mutableIntStateOf(24) }
    var chorSend by remember(trk) { mutableIntStateOf(36) }
    var dlySend by remember(trk) { mutableIntStateOf(44) }
    var revSend by remember(trk) { mutableIntStateOf(48) }
    var insA by remember(trk) { mutableIntStateOf(64) }
    var insB by remember(trk) { mutableIntStateOf(32) }
    var insC by remember(trk) { mutableIntStateOf(72) }

    LaunchedEffect(Unit) {
        feed.sysexToFirmware(WorkstationSysEx.presetFxGet())
    }

    val contextKnobs = listOf(
        DeckContextKnobSpec("DRIVE", distSend, defaultValue = 24) { distSend = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_DIST, it)) },
        DeckContextKnobSpec("CHOR", chorSend, defaultValue = 36) { chorSend = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_CHOR, it)) },
        DeckContextKnobSpec("DELAY", dlySend, defaultValue = 44) { dlySend = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_DLY, it)) },
        DeckContextKnobSpec("REVERB", revSend, defaultValue = 48) { revSend = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_REV, it)) },
        DeckContextKnobSpec("MASTER", (feed.knobs.master * 127 / 1023), defaultValue = 88) { feed.master((it * 1023 / 127).coerceIn(0, 1023)) },
        DeckContextKnobSpec("INS A", insA, defaultValue = 64) { insA = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_IA, it)) },
        DeckContextKnobSpec("INS B", insB, defaultValue = 32) { insB = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_IB, it)) },
        DeckContextKnobSpec("INS C", insC, defaultValue = 72) { insC = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_IC, it)) },
    )

    return DeckGeometryATabSpec(
        lcdPageLabel = "LCD: FX & MIXER",
        bankATitle = "TRACK T${trk + 1} SENDS",
        bankAContent = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("DRIVE", distSend, 0f..127f, "$distSend", DECK_ACCENT_SEQ, "fx-knob-dist", defaultValue = 24, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(14) }) { v ->
                    distSend = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_DIST, v))
                }
                DeckHardwareKnob("CHOR", chorSend, 0f..127f, "$chorSend", DECK_ACCENT_OSC, "fx-knob-chor", defaultValue = 36, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(15) }) { v ->
                    chorSend = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_CHOR, v))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("DELAY", dlySend, 0f..127f, "$dlySend", DECK_ACCENT_FLT, "fx-knob-dly", defaultValue = 44, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(16) }) { v ->
                    dlySend = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_DLY, v))
                }
                DeckHardwareKnob("REVERB", revSend, 0f..127f, "$revSend", accent, "fx-knob-rev", defaultValue = 48, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(17) }) { v ->
                    revSend = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_REV, v))
                }
            }
        },
        bankB1Title = "PRESET FX FIDELITY",
        bankB1LedOn = ui.presetFxMode != 2,
        bankB1HeaderTrailing = {
            DeckMiniBtn("SYNC", "deck-preset-fx-sync", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.presetFxGet())
            }
        },
        bankB1Content = {
            DeckSegmentedRow(
                title = "Mode",
                options = PRESET_FX_MODES,
                selectedIdx = ui.presetFxMode.coerceIn(0, 2),
                tagPrefix = "deck-preset-fx",
                accent = accent,
                compactTitleWidth = true,
            ) { mode ->
                ui.presetFxMode = mode
                feed.sysexToFirmware(WorkstationSysEx.presetFxSet(mode))
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            BasicText(
                when (ui.presetFxMode) {
                    1 -> "FULL: modern multi-FX across all factory & user presets."
                    2 -> "DRY: raw oscillator/filter audition with bypassed preset FX."
                    else -> "AUTHENTIC: preserves original dry/wet fidelity on classic engines."
                },
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = LocalDeckTheme.current.textMuted),
            )
        },
        bankB2Title = "DELAY TAPS · LUFS BUS",
        bankB2LedOn = isActiveTab && ui.presetFxMode != 2,
        bankB2Content = {
            DeckFxBusVisualizer(
                ui = ui,
                feed = feed,
                distSend = distSend,
                chorSend = chorSend,
                dlySend = dlySend,
                revSend = revSend,
                accent = accent,
                isActiveTab = isActiveTab,
            )
        },
        contextTitle = "LIVE FX SENDS & MASTERING ENCODER STRIP (5 · FX / BUS)",
        contextKnobs = contextKnobs,
        lowerStripContent = {
            var fxSubTab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth().height(32.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("MB / MIXER", "914FB EQ", "FX RACK", "ROUTING").forEachIndexed { idx, lbl ->
                        DeckMiniBtn(lbl, "fx-subtab-$idx", active = fxSubTab == idx, accent = accent) { fxSubTab = idx }
                    }
                }
                when (fxSubTab) {
                    1 -> Ffb914EqCard(ui = ui, feed = feed, accent = accent)
                    2 -> FxV530RackCard(ui = ui, feed = feed, accent = accent)
                    3 -> FxRoutingV536Card(ui = ui, feed = feed, accent = accent)
                    else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(0.95f)) { MbSplitterNeuralPanel(ui = ui, feed = feed) }
                        Box(Modifier.weight(1.05f)) { MixerBusPanel(ui = ui, feed = feed) }
                    }
                }
            }
        },
    )
}

private const val P_IDX_ITYPE = 96
private const val P_IDX_IA = 97
private const val P_IDX_IB = 98
private const val P_IDX_IC = 99
private const val P_IDX_IMIX = 100
private val NWDF_MODELS = listOf("TWEED", "BRIT", "NEVE", "TAPE", "FUZZ")
private val NWDF_MODEL_VALS = listOf(0, 1, 2, 3, 4)

private val FFB914_LABELS = listOf(
    "LP100", "125", "175", "250", "350", "500", "700",
    "1k", "1.4k", "2k", "2.8k", "4k", "5.8k", "HP7.5",
)

@Composable
internal fun Ffb914EqCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    val ffb = ui.ffb914State

    LaunchedEffect(trk) {
        feed.sysexToFirmware(WorkstationSysEx.encodeV530Ffb914Get(trk))
    }

    DeckCard(modifier.fillMaxWidth().testTag("ffb914-eq-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "MOOG 914 FIXED FILTER BANK (FX #54 · 914FB · ${if (ffb.custom) "CUSTOM" else "CURVE"})",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeckMiniBtn("LOAD INS 1", "ffb914-load-btn", active = false, accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_ITYPE, 54))
                    feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IMIX, 96))
                }
                DeckMiniBtn("SYNC", "ffb914-sync-btn", active = false, accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.encodeV530Ffb914Get(trk))
                }
                DeckMiniBtn("RESET", "ffb914-reset-btn", active = false, accent = Color(0xFFFF5E5E)) {
                    ui.ffb914State = ffb.copy(custom = false, bands = List(14) { 64 })
                    feed.sysexToFirmware(WorkstationSysEx.encodeV530Ffb914Reset(trk))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (b in 0 until 14) {
                val val7 = ffb.bands.getOrElse(b) { 64 }.coerceIn(0, 127)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(pal.keycapTop)
                        .border(1.dp, DECK_BORDER, RoundedCornerShape(5.dp))
                        .pointerInput(trk, b) {
                            detectVerticalDragGestures { _, dragAmount ->
                                val curVal = (ui.ffb914State.bands.getOrElse(b) { 64 }).coerceIn(0, 127)
                                val next = (curVal - (dragAmount * 1.4f)).roundToInt().coerceIn(0, 127)
                                if (next != curVal) {
                                    val copy = ui.ffb914State.bands.toMutableList()
                                    while (copy.size < 14) copy.add(64)
                                    copy[b] = next
                                    ui.ffb914State = ui.ffb914State.copy(trk = trk, custom = true, bands = copy)
                                    feed.sysexToFirmware(WorkstationSysEx.encodeV530Ffb914SetBand(trk, b, next))
                                }
                            }
                        }
                        .clickable {
                            val next = when {
                                val7 < 24 -> 48
                                val7 < 60 -> 64
                                val7 < 92 -> 108
                                else -> 12
                            }
                            val copy = ffb.bands.toMutableList()
                            while (copy.size < 14) copy.add(64)
                            copy[b] = next
                            ui.ffb914State = ffb.copy(trk = trk, custom = true, bands = copy)
                            feed.sysexToFirmware(WorkstationSysEx.encodeV530Ffb914SetBand(trk, b, next))
                        }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                ) {
                    Box(
                        Modifier
                            .width(10.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        val hFrac = (val7 / 127f).coerceIn(0.06f, 1f)
                        Box(
                            Modifier
                                .width(10.dp)
                                .height((34f * hFrac).dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (ffb.custom) accent else accent.copy(alpha = 0.55f)),
                        )
                    }
                    BasicText(
                        FFB914_LABELS[b],
                        style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = pal.textPrimary),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FxV530RackCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    val caps = remember { HexagonAiCompanion.detectCapabilities() }
    var activeFx by remember(trk) { mutableIntStateOf(55) }
    var nwdfModel by remember(trk) { mutableIntStateOf(0) }
    var pA by remember(trk) { mutableIntStateOf(48) }
    var pB by remember(trk) { mutableIntStateOf(56) }
    var pC by remember(trk) { mutableIntStateOf(64) }
    var pMix by remember(trk) { mutableIntStateOf(48) }

    fun loadFx(typeId: Int, a: Int = pA, b: Int = pB, c: Int = pC, mix: Int = pMix) {
        activeFx = typeId; pA = a; pB = b; pC = c; pMix = mix
        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_ITYPE, typeId))
        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IA, a))
        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IB, b))
        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IC, c))
        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IMIX, mix))
    }

    DeckCard(modifier.fillMaxWidth().testTag("fx-v530-rack-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "INSERT 1 · V5.51 FX RACK (SPRNG..DYNEQ)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
            )
            val npuFg = if (caps.nwdfNeuralMorphEnabled) accent else pal.textMuted
            Box(
                Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(npuFg.copy(alpha = 0.16f))
                    .border(1.dp, npuFg.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("nwdf-npu-badge"),
            ) {
                BasicText(
                    if (caps.nwdfNeuralMorphEnabled) "NWDF · ${caps.npuTier.badge}" else "NWDF · NPU OFF",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = npuFg),
                    maxLines = 1,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckMiniBtn("#55 SPRNG", "fx-load-sprng", active = activeFx == 55, accent = accent, modifier = Modifier.weight(1f)) {
                loadFx(55, 52, 48, 66, 44)
            }
            DeckMiniBtn("#56 NWDF", "fx-load-nwdf", active = activeFx == 56, accent = accent, modifier = Modifier.weight(1f)) {
                loadFx(56, NWDF_MODEL_VALS[nwdfModel], 54, 62, 72)
                if (caps.nwdfNeuralMorphEnabled) {
                    HexagonAiCompanion.applyNwdfNeuralProfile(feed, trk, nwdfModel, pC / 127f, caps)
                }
            }
            DeckMiniBtn("#57 SHFDN", "fx-load-shfdn", active = activeFx == 57, accent = accent, modifier = Modifier.weight(1f)) {
                loadFx(57, 46, 62, 76, 42)
            }
            DeckMiniBtn("#58 SPFRZ", "fx-load-spfrz", active = activeFx == 58, accent = accent, modifier = Modifier.weight(1f)) {
                loadFx(58, 64, 58, 64, 64)
            }
            DeckMiniBtn("#59 HTUNE", "fx-load-htune", active = activeFx == 59, accent = accent, modifier = Modifier.weight(1f)) {
                loadFx(59, 96, 24, 100, 100)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckMiniBtn("#60 DISPR", "fx-load-dispr", active = activeFx == 60, accent = accent, modifier = Modifier.weight(1f)) {
                loadFx(60, 56, 72, 64, 127)
            }
            DeckMiniBtn("#61 DYNEQ", "fx-load-dyneq", active = activeFx == 61, accent = accent, modifier = Modifier.weight(1f)) {
                loadFx(61, 64, 64, 56, 127)
            }
        }
        if (activeFx == 56) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NWDF_MODELS.forEachIndexed { idx, label ->
                    DeckMiniBtn(label, "nwdf-mdl-$label", active = nwdfModel == idx, accent = accent, modifier = Modifier.weight(1f)) {
                        nwdfModel = idx
                        val aVal = NWDF_MODEL_VALS[idx]
                        pA = aVal
                        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IA, aVal))
                        if (caps.nwdfNeuralMorphEnabled) {
                            HexagonAiCompanion.applyNwdfNeuralProfile(feed, trk, idx, pC / 127f, caps)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val labels = when (activeFx) {
                55 -> Triple("DRIP", "TENS", "DAMP")
                56 -> Triple("MODEL", "DRIVE", "TONE")
                57 -> Triple("SIZE", "SHIM", "DAMP")
                58 -> Triple("FREZ", "BLUR", "SHFT")
                59 -> Triple("RTUN", "HUMN", "MIX")
                60 -> Triple("FREQ", "PNCH", "STAG")
                61 -> Triple("DPTH", "FREQ", "SHRP")
                else -> Triple("A", "B", "C")
            }
            DeckHardwareKnob(labels.first, pA, 0f..127f, "$pA", accent, "fx530-pa", knobSize = 40.dp, modifier = Modifier.weight(1f)) { v ->
                pA = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IA, v))
            }
            DeckHardwareKnob(labels.second, pB, 0f..127f, "$pB", accent, "fx530-pb", knobSize = 40.dp, modifier = Modifier.weight(1f)) { v ->
                pB = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IB, v))
            }
            DeckHardwareKnob(labels.third, pC, 0f..127f, "$pC", accent, "fx530-pc", knobSize = 40.dp, modifier = Modifier.weight(1f)) { v ->
                pC = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IC, v))
            }
            DeckHardwareKnob("MIX", pMix, 0f..127f, "$pMix", accent, "fx530-pmix", knobSize = 40.dp, modifier = Modifier.weight(1f)) { v ->
                pMix = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(P_IDX_IMIX, v))
            }
        }
    }
}

private val FX_TOPO_LABELS = listOf("SERIAL", "PARALLEL", "M/S", "SPLIT")

@Composable
internal fun FxRoutingV536Card(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    var slotSel by remember(trk) { mutableIntStateOf(1) }
    var insType by remember(trk, slotSel) { mutableIntStateOf(0) }
    var topo by remember(trk) { mutableIntStateOf(0) }
    var splitIdx by remember(trk) { mutableIntStateOf(48) }
    var dlyToRev by remember(trk) { mutableIntStateOf(0) }
    var choToDly by remember(trk) { mutableIntStateOf(0) }
    var width by remember(trk) { mutableIntStateOf(64) }

    fun pushRoute() {
        feed.sysexToFirmware(WorkstationSysEx.fxRackSetRoute(trk, topo, splitIdx, 0, dlyToRev, choToDly, width))
    }

    DeckCard(modifier.fillMaxWidth().testTag("fx-routing-v536-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "FX ROUTING & 62-INSERT SELECTOR · T${trk + 1} (V5.51)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..3).forEach { s ->
                    DeckMiniBtn("INS $s", "fxr-slot-$s", active = slotSel == s, accent = accent) {
                        slotSel = s
                    }
                }
            }
        }
        DeckSegmentedRow("Topology", FX_TOPO_LABELS, topo, "fxr-topo", accent, compactTitleWidth = true) {
            topo = it; pushRoute()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckHardwareKnob("INS #", insType, 0f..61f, "#$insType", accent, "fxr-ins-type", knobSize = 38.dp, modifier = Modifier.weight(1f)) { v ->
                insType = v.coerceIn(0, 61)
                feed.sysexToFirmware(WorkstationSysEx.fxRackSetIns(slotSel, trk, insType, 64, 48, 64, 80))
            }
            DeckHardwareKnob("SPLIT", splitIdx, 0f..127f, "$splitIdx", DECK_ACCENT_FLT, "fxr-split", defaultValue = 48, knobSize = 38.dp, modifier = Modifier.weight(1f)) { v ->
                splitIdx = v; pushRoute()
            }
            DeckHardwareKnob("DLY→REV", dlyToRev, 0f..127f, "$dlyToRev", DECK_ACCENT_OSC, "fxr-d2r", defaultValue = 0, knobSize = 38.dp, modifier = Modifier.weight(1f)) { v ->
                dlyToRev = v; pushRoute()
            }
            DeckHardwareKnob("CHO→DLY", choToDly, 0f..127f, "$choToDly", DECK_ACCENT_ENV, "fxr-c2d", defaultValue = 0, knobSize = 38.dp, modifier = Modifier.weight(1f)) { v ->
                choToDly = v; pushRoute()
            }
            DeckHardwareKnob("WIDTH", width, 0f..127f, "$width", accent, "fxr-width", defaultValue = 64, knobSize = 38.dp, modifier = Modifier.weight(1f)) { v ->
                width = v; pushRoute()
            }
        }
        // v5.49 IT_CONVL UPOLS User .wav IR picker (USR1..USR4 + 8 factory incl. CHARCAB)
        val irCtx = androidx.compose.ui.platform.LocalContext.current
        val irSt = ui.convlIrState
        var irUsrSlot by remember(trk) { mutableIntStateOf(0) }
        val irPicker = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            runCatching {
                val resolver = irCtx.contentResolver
                val rawName = uri.lastPathSegment?.substringAfterLast('/')?.replace(Regex("[^a-zA-Z0-9._-]"), "_") ?: "user_ir.wav"
                val safeName = if (rawName.endsWith(".wav", true)) rawName else "$rawName.wav"
                val irDir = java.io.File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(irCtx), "data/irs").apply { mkdirs() }
                resolver.openInputStream(uri)?.use { inp ->
                    java.io.FileOutputStream(java.io.File(irDir, safeName)).use { out -> inp.copyTo(out) }
                }
                feed.sysexToFirmware(V548ParitySysEx.convlIrLoadWav(trk, irUsrSlot, safeName))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText("CONVL IR:", style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(9.5f), color = LocalDeckTheme.current.textMuted))
            listOf("HALL", "PLT", "SPR", "CHAR").forEachIndexed { idx, lbl ->
                DeckMiniBtn(lbl, "ir-fac-$idx", active = irSt.selectedIr == idx, accent = accent) {
                    ui.convlIrState = irSt.copy(selectedIr = idx)
                    feed.sysexToFirmware(V548ParitySysEx.convlIrSelect(trk, idx))
                }
            }
            (0..3).forEach { s ->
                val isLoaded = ((irSt.loadedMask shr s) and 1) != 0
                DeckMiniBtn("U${s + 1}${if (isLoaded) "*" else ""}", "ir-usr-$s", active = irSt.selectedIr == (8 + s), accent = DECK_ACCENT_ENV) {
                    irUsrSlot = s
                    ui.convlIrState = irSt.copy(selectedIr = 8 + s)
                    feed.sysexToFirmware(V548ParitySysEx.convlIrSelect(trk, 8 + s))
                }
            }
            DeckMiniBtn("LOAD .WAV", "ir-load-wav", active = false, accent = accent) {
                irPicker.launch(arrayOf("audio/wav", "audio/x-wav", "application/octet-stream"))
            }
        }
    }
}
