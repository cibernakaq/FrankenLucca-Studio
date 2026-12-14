// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 5 (5 · FX / BUS) — Multi-Column Hardware Effects & Mix Bus Cockpit
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
internal fun DeckFxBusTab(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean = true,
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

    @Composable
    fun FxChainAndPresetFxBay(modifier: Modifier = Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DeckRackModule(
                title = "FX BUS · DELAY TAPS / SHIMMER / STEREO LUFS",
                accent = accent,
                ledOn = isActiveTab && ui.presetFxMode != 2,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val nodes = listOf(
                        "DRIVE" to DECK_ACCENT_SEQ,
                        "CHOR" to DECK_ACCENT_OSC,
                        "DELAY" to DECK_ACCENT_FLT,
                        "SHIMMER" to accent,
                        "MASTER" to DECK_ACCENT_ENV,
                    )
                    nodes.forEachIndexed { idx, (lbl, col) ->
                        val active = ui.presetFxMode != 2 || idx == 4
                        Row(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) DECK_OLED else Color(0xFF0A0D12))
                                .border(1.dp, if (active) col.copy(alpha = 0.55f) else DECK_BORDER, RoundedCornerShape(5.dp))
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                lbl,
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(8.5f),
                                    color = if (active) col else Palette.sheetMuted,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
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
            }

            DeckRackModule(
                title = "PRESET FX GLOBAL FIDELITY",
                accent = accent,
                ledOn = ui.presetFxMode != 2,
                headerTrailing = {
                    DeckMiniBtn("SYNC", "deck-preset-fx-sync", accent = accent) {
                        feed.sysexToFirmware(WorkstationSysEx.presetFxGet())
                    }
                },
            ) {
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
                        1 -> "FULL: applies modern multi-FX across all factory & user presets."
                        2 -> "DRY: bypasses preset FX chains for raw oscillator/filter audition."
                        else -> "AUTHENTIC: preserves original dry/wet fidelity on classic engines."
                    },
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(10.5f), color = Palette.sheetMuted),
                )
            }
        }
    }

    @Composable
    fun FxFaderConsoleBay(modifier: Modifier = Modifier) {
        DeckRackModule(
            title = "TRACK T${trk + 1} SENDS & GLOBAL BUS FADERS",
            accent = accent,
            ledOn = isActiveTab,
            modifier = modifier,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DECK_OLED)
                    .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                    .padding(vertical = 10.dp, horizontal = 8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeckVerticalFader("DRIVE", distSend, 0f..127f, "$distSend", DECK_ACCENT_SEQ, "fx-send-dist", defaultValue = 24, height = 148.dp) { v ->
                        distSend = v
                        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(7, v))
                    }
                    DeckVerticalFader("CHOR", chorSend, 0f..127f, "$chorSend", DECK_ACCENT_OSC, "fx-send-chor", defaultValue = 36, height = 148.dp) { v ->
                        chorSend = v
                        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(8, v))
                    }
                    DeckVerticalFader("DELAY", dlySend, 0f..127f, "$dlySend", DECK_ACCENT_FLT, "fx-send-dly", defaultValue = 44, height = 148.dp) { v ->
                        dlySend = v
                        feed.sysexToFirmware(WorkstationSysEx.globalSend(1, v))
                    }
                    DeckVerticalFader("REVERB", revSend, 0f..127f, "$revSend", accent, "fx-send-rev", defaultValue = 48, height = 148.dp) { v ->
                        revSend = v
                        feed.sysexToFirmware(WorkstationSysEx.globalSend(0, v))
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
                    FxChainAndPresetFxBay(Modifier.weight(1.12f))
                    FxFaderConsoleBay(Modifier.weight(0.88f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { MbSplitterNeuralPanel(ui = ui, feed = feed) }
                    Box(Modifier.weight(1f)) { MixerBusPanel(ui = ui, feed = feed) }
                }
            } else {
                FxChainAndPresetFxBay(Modifier.fillMaxWidth())
                FxFaderConsoleBay(Modifier.fillMaxWidth())
                MbSplitterNeuralPanel(ui = ui, feed = feed)
                MixerBusPanel(ui = ui, feed = feed)
            }
        }
    }
}
