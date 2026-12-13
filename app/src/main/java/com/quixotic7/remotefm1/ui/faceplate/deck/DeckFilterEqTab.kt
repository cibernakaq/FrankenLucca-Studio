// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 2 (2 · FLT / EQ):
//   - Primary Filter (FLT1 12 modes) + Dual ZDF Ladder Filter (FLT2 Series/Parallel/FLT1/Split, Drive) via ED_CRV op 90 sub 1
//   - Drawable 16-Band DRAW FLT EQ + Filter Q (ED_CRV op 121)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DeckCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DeckSectionHeader("FILTER 1 · MULTIMODE", DECK_CYAN)
                DeckMiniBtn("SYNC", "flt-dual-sync") {
                    feed.sysexToFirmware(WorkstationSysEx.hyper8V2Get(trk))
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    "FLT1 Mode",
                    Modifier.width(78.dp),
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
                )
                DeckMiniBtn("◀", "flt1-mode-prev") {
                    pushDual(st.copy(fltMode = (st.fltMode + FLT1_MODES.size - 1) % FLT1_MODES.size))
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0B0E14))
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .testTag("flt1-mode-label"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        FLT1_MODES.getOrElse(st.fltMode) { "LP12" },
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = DECK_CYAN),
                        maxLines = 1,
                    )
                }
                DeckMiniBtn("▶", "flt1-mode-next") {
                    pushDual(st.copy(fltMode = (st.fltMode + 1) % FLT1_MODES.size))
                }
            }

            DeckSliderRow("FLT1 Cutoff", st.fltCut, 0f..127f, "${st.fltCut}", DECK_CYAN, "flt1-cutoff") {
                pushDual(st.copy(fltCut = it))
            }
            DeckSliderRow("FLT1 Reso", st.fltRes, 0f..127f, "${st.fltRes}", DECK_CYAN, "flt1-res") {
                pushDual(st.copy(fltRes = it))
            }
            DeckSliderRow("FLT1 Env", st.fltEnv, 0f..127f, "${st.fltEnv}", accent, "flt1-env") {
                pushDual(st.copy(fltEnv = it))
            }
        }

        DeckCard {
            DeckSectionHeader("FILTER 2 · ZDF 24dB LADDER & TOPOLOGY", Palette.orange)
            DeckSegmentedRow("Topology", FLT_ROUTES, st.fltRoute.coerceIn(0, 3), "flt2-route", Palette.orange) {
                pushDual(st.copy(fltRoute = it))
            }
            DeckSegmentedRow("FLT2 Mode", FLT2_MODES, st.flt2Mode.coerceIn(0, 4), "flt2-mode", DECK_CYAN) {
                pushDual(st.copy(flt2Mode = it))
            }
            DeckSliderRow("FLT2 Cutoff", st.flt2Cut, 0f..127f, "${st.flt2Cut}", Palette.orange, "flt2-cutoff") {
                pushDual(st.copy(flt2Cut = it))
            }
            DeckSliderRow("FLT2 Reso", st.flt2Res, 0f..127f, "${st.flt2Res}", Palette.orange, "flt2-res") {
                pushDual(st.copy(flt2Res = it))
            }
            DeckSliderRow("ADAA2 Drive", st.flt2Drive, 0f..127f, "${st.flt2Drive}", accent, "flt2-drive") {
                pushDual(st.copy(flt2Drive = it))
            }
            DeckSliderRow("FLT2 Env", st.flt2Env, 0f..127f, "${st.flt2Env}", accent, "flt2-env") {
                pushDual(st.copy(flt2Env = it))
            }
            DeckSliderRow("FLT1/2 Mix", st.fltMix, 0f..127f, "${st.fltMix}", DECK_CYAN, "flt-mix") {
                pushDual(st.copy(fltMix = it))
            }
        }

        DrawFilterCard(ui = ui, feed = feed)
    }
}
