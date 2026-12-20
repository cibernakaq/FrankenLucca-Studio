// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 5 (5 · FX / BUS) — Multi-Column Hardware Effects & Mix Bus Cockpit
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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

    LaunchedEffect(Unit) {
        feed.sysexToFirmware(WorkstationSysEx.presetFxGet())
    }

    val contextKnobs = listOf(
        DeckContextKnobSpec("DRIVE", distSend, defaultValue = 24) { distSend = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(7, it)) },
        DeckContextKnobSpec("CHOR", chorSend, defaultValue = 36) { chorSend = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(8, it)) },
        DeckContextKnobSpec("DELAY", dlySend, defaultValue = 44) { dlySend = it; feed.sysexToFirmware(WorkstationSysEx.globalSend(1, it)) },
        DeckContextKnobSpec("REVERB", revSend, defaultValue = 48) { revSend = it; feed.sysexToFirmware(WorkstationSysEx.globalSend(0, it)) },
        DeckContextKnobSpec("MASTER", (feed.knobs.master * 127 / 1023), defaultValue = 88) { feed.master((it * 1023 / 127).coerceIn(0, 1023)) },
        DeckContextKnobSpec("TONE", 64, defaultValue = 64) { feed.sysexToFirmware(WorkstationSysEx.trackParamSet(9, it)) },
        DeckContextKnobSpec("CONVL", 32, defaultValue = 32) { feed.sysexToFirmware(WorkstationSysEx.trackParamSet(10, it)) },
        DeckContextKnobSpec("WIDTH", 72, defaultValue = 64) { feed.sysexToFirmware(WorkstationSysEx.trackParamSet(11, it)) },
    )

    return DeckGeometryATabSpec(
        lcdPageLabel = "LCD: FX & MIXER",
        bankATitle = "TRACK T${trk + 1} SENDS",
        bankAContent = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("DRIVE", distSend, 0f..127f, "$distSend", DECK_ACCENT_SEQ, "fx-knob-dist", defaultValue = 24, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(14) }) { v ->
                    distSend = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(7, v))
                }
                DeckHardwareKnob("CHOR", chorSend, 0f..127f, "$chorSend", DECK_ACCENT_OSC, "fx-knob-chor", defaultValue = 36, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(15) }) { v ->
                    chorSend = v; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(8, v))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("DELAY", dlySend, 0f..127f, "$dlySend", DECK_ACCENT_FLT, "fx-knob-dly", defaultValue = 44, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(16) }) { v ->
                    dlySend = v; feed.sysexToFirmware(WorkstationSysEx.globalSend(1, v))
                }
                DeckHardwareKnob("REVERB", revSend, 0f..127f, "$revSend", accent, "fx-knob-rev", defaultValue = 48, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(17) }) { v ->
                    revSend = v; feed.sysexToFirmware(WorkstationSysEx.globalSend(0, v))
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(0.95f)) { MbSplitterNeuralPanel(ui = ui, feed = feed) }
                Box(Modifier.weight(1.05f)) { MixerBusPanel(ui = ui, feed = feed) }
            }
        },
    )
}
