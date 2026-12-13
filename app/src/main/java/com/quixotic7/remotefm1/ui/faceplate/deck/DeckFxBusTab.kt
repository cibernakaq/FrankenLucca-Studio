// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 5 (5 · FX / BUS):
//   - PRESET FX Global Switch (AUTHENTIC / FULL / DRY) via ED_CRV op 88
//   - Track & Global Sends (DIST / CHOR / DLY / REV)
//   - MB-SPLT / CONVL IR / NN-AMP Neural Saturation (MbSplitterNeuralPanel)
//   - 8-Track + 16-Channel GM Bus Mixing Console (MixerBusPanel)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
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
internal fun DeckFxBusTab(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)

    var distSend by remember(trk) { mutableIntStateOf(24) }
    var chorSend by remember(trk) { mutableIntStateOf(36) }
    var dlySend by remember(trk) { mutableIntStateOf(44) }
    var revSend by remember(trk) { mutableIntStateOf(48) }

    LaunchedEffect(Unit) {
        feed.sysexToFirmware(WorkstationSysEx.presetFxGet())
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- Global PRESET FX Switch (op 88)
        DeckCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DeckSectionHeader("PRESET FX GLOBAL MODE", DECK_CYAN)
                DeckMiniBtn("SYNC", "deck-preset-fx-sync") {
                    feed.sysexToFirmware(WorkstationSysEx.presetFxGet())
                }
            }
            DeckSegmentedRow(
                title = "Preset FX",
                options = PRESET_FX_MODES,
                selectedIdx = ui.presetFxMode.coerceIn(0, 2),
                tagPrefix = "deck-preset-fx",
                accent = DECK_CYAN,
            ) { mode ->
                ui.presetFxMode = mode
                feed.sysexToFirmware(WorkstationSysEx.presetFxSet(mode))
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            BasicText(
                when (ui.presetFxMode) {
                    1 -> "FULL: applies full modern multi-FX on every factory & user preset."
                    2 -> "DRY: bypasses preset FX chains for raw dry oscillator/filter audition."
                    else -> "AUTHENTIC: preserves original dry/wet fidelity on classic engines."
                },
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetMuted),
            )
        }

        // ---- Track FX Sends & Global Send Bus
        DeckCard {
            DeckSectionHeader("TRACK T${trk + 1} SENDS & GLOBAL BUS", accent)
            DeckSliderRow("Drive/Dist", distSend, 0f..127f, "$distSend", Palette.orange, "fx-send-dist") { v ->
                distSend = v
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(7, v))
            }
            DeckSliderRow("Chorus", chorSend, 0f..127f, "$chorSend", DECK_CYAN, "fx-send-chor") { v ->
                chorSend = v
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(8, v))
            }
            DeckSliderRow("Delay", dlySend, 0f..127f, "$dlySend", DECK_CYAN, "fx-send-dly") { v ->
                dlySend = v
                feed.sysexToFirmware(WorkstationSysEx.globalSend(1, v))
            }
            DeckSliderRow("Reverb", revSend, 0f..127f, "$revSend", accent, "fx-send-rev") { v ->
                revSend = v
                feed.sysexToFirmware(WorkstationSysEx.globalSend(0, v))
            }
        }

        MbSplitterNeuralPanel(ui = ui, feed = feed)
        MixerBusPanel(ui = ui, feed = feed)
    }
}
