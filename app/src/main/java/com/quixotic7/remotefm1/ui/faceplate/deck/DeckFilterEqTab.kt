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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
internal fun DeckFilterEqTab(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean = true,
) {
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

    @Composable
    fun BodeAndTopologyBay(modifier: Modifier = Modifier) {
        DeckRackModule(
            title = "BODE RESPONSE · DRAG CUT/RES NODES",
            accent = accent,
            ledOn = isActiveTab,
            modifier = modifier,
            headerTrailing = {
                DeckMiniBtn("SYNC", "flt-dual-sync", accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
                }
            },
        ) {
            DeckFilterBodeVisualizer(
                ui = ui,
                feed = feed,
                accent = accent,
                isActiveTab = isActiveTab,
                height = 192.dp,
                onDragFilter = { isFlt2, cut, res ->
                    if (isFlt2) {
                        pushDual(st.copy(flt2Cut = cut, flt2Res = res))
                    } else {
                        pushDual(st.copy(fltCut = cut, fltRes = res))
                    }
                },
            )
            DeckSegmentedRow("Topology", FLT_ROUTES, st.fltRoute.coerceIn(0, 3), "flt2-route", DECK_ACCENT_ENV) {
                pushDual(st.copy(fltRoute = it))
            }
        }
    }

    @Composable
    fun DualFilterControlsBay(modifier: Modifier = Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DeckRackModule(
                title = "FILTER 1 · MULTIMODE",
                accent = accent,
                ledOn = st.fltMode != 0,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BasicText(
                        "MODE",
                        Modifier.width(46.dp),
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = Palette.sheetMuted2),
                    )
                    DeckMiniBtn("◀", "flt1-mode-prev", accent = accent) {
                        pushDual(st.copy(fltMode = (st.fltMode + FLT1_MODES.size - 1) % FLT1_MODES.size))
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(DECK_OLED)
                            .border(1.dp, DECK_BORDER, RoundedCornerShape(6.dp))
                            .testTag("flt1-mode-label"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            FLT1_MODES.getOrElse(st.fltMode) { "LP12" },
                            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = accent),
                            maxLines = 1,
                        )
                    }
                    DeckMiniBtn("▶", "flt1-mode-next", accent = accent) {
                        pushDual(st.copy(fltMode = (st.fltMode + 1) % FLT1_MODES.size))
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeckHardwareKnob("CUTOFF", st.fltCut, 0f..127f, "${st.fltCut}", accent, "flt1-cutoff", defaultValue = 96, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(fltCut = it))
                    }
                    DeckHardwareKnob("RESONANCE", st.fltRes, 0f..127f, "${st.fltRes}", accent, "flt1-res", defaultValue = 24, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(fltRes = it))
                    }
                    DeckHardwareKnob("ENV AMT", st.fltEnv, 0f..127f, "${st.fltEnv}", DECK_ACCENT_ENV, "flt1-env", defaultValue = 64, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(fltEnv = it))
                    }
                }
            }

            DeckRackModule(
                title = "FILTER 2 · ZDF 24dB LADDER",
                accent = DECK_ACCENT_ENV,
                ledOn = st.flt2Mode != 0,
            ) {
                DeckSegmentedRow("FLT2 Mode", FLT2_MODES, st.flt2Mode.coerceIn(0, 4), "flt2-mode", accent) {
                    pushDual(st.copy(flt2Mode = it))
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeckHardwareKnob("CUT 2", st.flt2Cut, 0f..127f, "${st.flt2Cut}", DECK_ACCENT_ENV, "flt2-cutoff", defaultValue = 96, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(flt2Cut = it))
                    }
                    DeckHardwareKnob("RES 2", st.flt2Res, 0f..127f, "${st.flt2Res}", DECK_ACCENT_ENV, "flt2-res", defaultValue = 16, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(flt2Res = it))
                    }
                    DeckHardwareKnob("DRIVE", st.flt2Drive, 0f..127f, "${st.flt2Drive}", DECK_ACCENT_SEQ, "flt2-drive", defaultValue = 0, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(flt2Drive = it))
                    }
                    DeckHardwareKnob("ENV 2", st.flt2Env, 0f..127f, "${st.flt2Env}", DECK_ACCENT_ENV, "flt2-env", defaultValue = 32, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(flt2Env = it))
                    }
                    DeckHardwareKnob("MIX", st.fltMix, 0f..127f, "${st.fltMix}", accent, "flt-mix", defaultValue = 64, modifier = Modifier.weight(1f)) {
                        pushDual(st.copy(fltMix = it))
                    }
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 680.dp
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BodeAndTopologyBay(Modifier.weight(1.05f))
                    DualFilterControlsBay(Modifier.weight(0.95f))
                }
            } else {
                BodeAndTopologyBay(Modifier.fillMaxWidth())
                DualFilterControlsBay(Modifier.fillMaxWidth())
            }
            DrawFilterCard(ui = ui, feed = feed)
        }
    }
}
