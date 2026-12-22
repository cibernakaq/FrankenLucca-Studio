// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 2 (2 · FLT / EQ) — Multi-Column Hardware Filter Cockpit:
//   - Left bay: Interactive touch-draggable Bode Response OLED + Filter Topology selector
//   - Right bay: Stacked FLT1 Multimode & FLT2 ZDF 24dB Ladder encoder banks
//   - Full-width bottom bay: 16-Band Drawable Filter EQ console
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.DrawFilterCard
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.Hyper8V2UiState
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val FLT1_MODES = listOf(
    "BYPASS", "LP12", "BP12", "HP12", "NOTCH", "LP24",
    "HP24", "PEAK", "COMB+", "COMB-", "FORMNT", "MORPH",
)

private val FLT2_MODES = listOf("OFF", "LP24", "LP12", "HP24", "BP24")
private val FLT_ROUTES = listOf("SERIES", "PAR", "FLT1", "SPLIT")

@Composable
internal fun rememberDeckFilterEqTabSpec(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean = true,
): DeckGeometryATabSpec {
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.hyper8V2State

    LaunchedEffect(trk) {
        feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
        feed.sysexToFirmware(WorkstationSysEx.drawFltGet(trk))
    }

    fun pushDual(next: Hyper8V2UiState) {
        ui.hyper8V2State = next
        feed.sysexToFirmware(
            WorkstationSysEx.hyper8V2SetDualFlt(
                trk = trk,
                fltMode = next.fltMode,
                fltCut = next.fltCut,
                fltRes = next.fltRes,
                fltEnv = next.fltEnv,
                flt2Mode = next.flt2Mode,
                flt2Cut = next.flt2Cut,
                flt2Res = next.flt2Res,
                flt2Drive = next.flt2Drive,
                flt2Env = next.flt2Env,
                fltRoute = next.fltRoute,
                fltMix = next.fltMix,
            )
        )
    }

    val drawState = ui.v100DrawFlt
    val contextKnobs = listOf(
        DeckContextKnobSpec("CUT 1", st.fltCut, defaultValue = 96) { pushDual(st.copy(fltCut = it)) },
        DeckContextKnobSpec("RES 1", st.fltRes, defaultValue = 24) { pushDual(st.copy(fltRes = it)) },
        DeckContextKnobSpec("ENV 1", st.fltEnv, defaultValue = 64) { pushDual(st.copy(fltEnv = it)) },
        DeckContextKnobSpec("CUT 2", st.flt2Cut, defaultValue = 96) { pushDual(st.copy(flt2Cut = it)) },
        DeckContextKnobSpec("RES 2", st.flt2Res, defaultValue = 16) { pushDual(st.copy(flt2Res = it)) },
        DeckContextKnobSpec("DRIVE", st.flt2Drive, defaultValue = 0) { pushDual(st.copy(flt2Drive = it)) },
        DeckContextKnobSpec("ENV 2", st.flt2Env, defaultValue = 32) { pushDual(st.copy(flt2Env = it)) },
        DeckContextKnobSpec("MIX", st.fltMix, defaultValue = 64) { pushDual(st.copy(fltMix = it)) },
    )

    return DeckGeometryATabSpec(
        lcdPageLabel = "LCD: FILTER",
        bankATitle = "FILTER 1 · ZDF MULTIMODE",
        bankAContent = {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                DeckMiniBtn("◀", "flt1-mode-prev", accent = accent) {
                    pushDual(st.copy(fltMode = (st.fltMode + FLT1_MODES.size - 1) % FLT1_MODES.size))
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(31.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(DECK_OLED)
                        .border(1.dp, DECK_BORDER, RoundedCornerShape(6.dp))
                        .testTag("flt1-mode-label"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        FLT1_MODES.getOrElse(st.fltMode) { "LP12" },
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = accent),
                        maxLines = 1,
                    )
                }
                DeckMiniBtn("▶", "flt1-mode-next", accent = accent) {
                    pushDual(st.copy(fltMode = (st.fltMode + 1) % FLT1_MODES.size))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("CUTOFF", st.fltCut, 0f..127f, "${st.fltCut}", accent, "flt1-cutoff", defaultValue = 96, knobSize = 34.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(0) }) {
                    pushDual(st.copy(fltCut = it))
                }
                DeckHardwareKnob("RES", st.fltRes, 0f..127f, "${st.fltRes}", accent, "flt1-res", defaultValue = 24, knobSize = 34.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(1) }) {
                    pushDual(st.copy(fltRes = it))
                }
                DeckHardwareKnob("ENV AMT", st.fltEnv, 0f..127f, "${st.fltEnv}", DECK_ACCENT_ENV, "flt1-env", defaultValue = 64, knobSize = 34.dp, modifier = Modifier.weight(1f)) {
                    pushDual(st.copy(fltEnv = it))
                }
            }
        },
        bankB1Title = "FILTER 2 · 24dB LADDER",
        bankB1LedOn = st.flt2Mode != 0,
        bankB1HeaderTrailing = {
            DeckMiniBtn("SYNC", "flt-dual-sync", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
            }
        },
        bankB1Content = {
            DeckSegmentedRow("Mode", FLT2_MODES, st.flt2Mode.coerceIn(0, 4), "flt2-mode", accent, compactTitleWidth = true) {
                pushDual(st.copy(flt2Mode = it))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("CUT 2", st.flt2Cut, 0f..127f, "${st.flt2Cut}", DECK_ACCENT_ENV, "flt2-cutoff", defaultValue = 96, knobSize = 44.dp, modifier = Modifier.weight(1f)) {
                    pushDual(st.copy(flt2Cut = it))
                }
                DeckHardwareKnob("RES 2", st.flt2Res, 0f..127f, "${st.flt2Res}", DECK_ACCENT_ENV, "flt2-res", defaultValue = 16, knobSize = 44.dp, modifier = Modifier.weight(1f)) {
                    pushDual(st.copy(flt2Res = it))
                }
                DeckHardwareKnob("DRIVE", st.flt2Drive, 0f..127f, "${st.flt2Drive}", DECK_ACCENT_SEQ, "flt2-drive", defaultValue = 0, knobSize = 44.dp, modifier = Modifier.weight(1f)) {
                    pushDual(st.copy(flt2Drive = it))
                }
            }
        },
        bankB2Title = "TOPOLOGY & MIX STAGE",
        bankB2LedOn = isActiveTab,
        bankB2Content = {
            DeckSegmentedRow("Route", FLT_ROUTES, st.fltRoute.coerceIn(0, 3), "flt2-route", DECK_ACCENT_ENV, compactTitleWidth = true) {
                pushDual(st.copy(fltRoute = it))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("ENV 2", st.flt2Env, 0f..127f, "${st.flt2Env}", DECK_ACCENT_ENV, "flt2-env", defaultValue = 32, knobSize = 44.dp, modifier = Modifier.weight(1f)) {
                    pushDual(st.copy(flt2Env = it))
                }
                DeckHardwareKnob("MIX", st.fltMix, 0f..127f, "${st.fltMix}", accent, "flt-mix", defaultValue = 64, knobSize = 44.dp, modifier = Modifier.weight(1f)) {
                    pushDual(st.copy(fltMix = it))
                }
                DeckHardwareKnob("EQ Q", drawState.q, 0f..100f, "${drawState.q}%", accent, "flt-eq-q-knob", defaultValue = 50, knobSize = 44.dp, modifier = Modifier.weight(1f)) { q ->
                    ui.v100DrawFlt = drawState.copy(q = q)
                    feed.sysexToFirmware(WorkstationSysEx.drawFltToggleOn(trk, drawState.enabled, q))
                }
            }
        },
        contextTitle = "LIVE DUAL-FILTER & TONE SHAPER ENCODER STRIP (2 · FLT / EQ)",
        contextKnobs = contextKnobs,
        lowerStripContent = {
            var fltSubTab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth().height(32.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("BODE SCOPE", "DRAW 16-EQ", "EQ4 + SPECTRUM").forEachIndexed { idx, lbl ->
                        DeckMiniBtn(lbl, "flt-subtab-$idx", active = fltSubTab == idx, accent = accent) { fltSubTab = idx }
                    }
                }
                when (fltSubTab) {
                    1 -> DrawFilterCard(ui = ui, feed = feed)
                    2 -> Eq4SpectrumDeckCard(ui = ui, feed = feed, accent = accent, modifier = Modifier.fillMaxWidth())
                    else -> DeckFilterBodeVisualizer(ui = ui, feed = feed, accent = accent, isActiveTab = isActiveTab)
                }
            }
        },
    )
}
