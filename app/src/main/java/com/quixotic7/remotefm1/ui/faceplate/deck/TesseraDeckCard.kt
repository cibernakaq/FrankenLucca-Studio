// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.57 Flagship TESSERA ARCHITECT & CORDS DECK Card (ED_CRV op 94 sub 56 & sub 57):
//   - 13 live algorithmic generators (OFF + TURING..ANSWER) synced to 40-engine GEN LAB PRO
//   - Exact 15 Long-Form Piece styles (AUTUMN..WILD), Temporal Structure, Duration, SPEAC+ITPRA
//   - GENERATE / SWAP, COMMIT 1..64b / UNDO, CORDS 32 quick-wire & FL-GEN-EDIT sheet launcher
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

internal val TESSERA_ENG_NAMES = listOf(
    "OFF", "TURING", "EUCLID", "MARKOV", "MORPH", "ATLAS", "BOUNCE",
    "AWAKE", "POLY", "QUAD", "CONSTEL", "SERIES", "CHORD", "ANSWER",
)

// Exact 1:1 match with TS_GEN_STYLE_NAMES[15] in firmware/src/unleashed/tessera/ts_longform.c
internal val TESSERA_STYLE_NAMES = listOf(
    "AUTUMN", "SHORE", "WOZZA", "ORBIT", "LOOPS",
    "HALO", "MIRROR", "INTERLK", "CRATE", "COSMIC",
    "STATIC", "FORGE", "CHAOS", "FRACTUR", "WILD",
)

private val TESSERA_METER_MODES = listOf("4/4", "POLY 3457", "AKSAK", "AMB ENO")
private val TESSERA_DUR_MODES = listOf("8B", "16B", "32B", "PIECE MIN")
private val TESSERA_COMMIT_BARS = listOf(1, 4, 8, 16, 32, 64)

@Composable
internal fun TesseraDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    var engMode by remember(trk) { mutableIntStateOf(1) }
    var p0 by remember(trk) { mutableIntStateOf(8) }
    var p1 by remember(trk) { mutableIntStateOf(25) }
    var p2 by remember(trk) { mutableIntStateOf(2) }
    var p3 by remember(trk) { mutableIntStateOf(40) }
    var styleIdx by remember { mutableIntStateOf(0) }
    var meterMode by remember { mutableIntStateOf(0) }
    var durMode by remember { mutableIntStateOf(1) }
    var speacOn by remember { mutableStateOf(true) }
    var seed by remember { mutableIntStateOf(17) }
    var commitBarsIdx by remember { mutableIntStateOf(0) }
    var cordIdx by remember { mutableIntStateOf(0) }
    var cordAmt by remember { mutableIntStateOf(32) }
    var showEditor by remember { mutableStateOf(false) }

    fun push() {
        feed.sysexToFirmware(WorkstationSysEx.tesseraSetTrk(trk, engMode, p0, p1, p2, p3))
    }

    val (l0, l1, l2, l3) = when (engMode) {
        1 -> listOf("LEN", "PROB%", "SPAN", "SEED")
        2 -> listOf("STEPS", "PULSE", "ROT", "SPAN")
        3 -> listOf("LEAP%", "DENS%", "SPAN", "SEED")
        4 -> listOf("POS", "SLOT A", "SLOT B", "SPAN")
        5 -> listOf("MAP X", "MAP Y", "DENS%", "CHAOS")
        6 -> listOf("BALLS", "SPEED", "ANGLE", "SPAN")
        else -> listOf("SEED", "SPAN", "DENS%", "VAR")
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.bay)
            .border(1.dp, pal.border, RoundedCornerShape(10.dp))
            .padding(10.dp)
            .testTag("tessera-deck-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "TESSERA ARCHITECT & CORDS · T${trk + 1} (8 TRK · 32 CORDS)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = pal.textAccent(accent)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DeckMiniBtn("EDIT", "tessera-open-editor", active = showEditor, accent = DECK_ACCENT_MOD) {
                    showEditor = !showEditor
                }
                val bars = TESSERA_COMMIT_BARS[commitBarsIdx]
                DeckMiniBtn("CMT ${bars}B", "tessera-commit-btn", active = true, accent = DECK_ACCENT_ENV) {
                    feed.sysexToFirmware(WorkstationSysEx.tesseraArchitect(subOp = 2, styleOrTrk = trk, meterOrBars = bars, durOrPrt = 0))
                    feed.toast.show("Committed ${bars}b → T${trk + 1}", ToastCenter.Tone.OK, 1.5)
                }
                DeckMiniBtn("UNDO", "tessera-undo-btn", accent = pal.textMuted) {
                    feed.sysexToFirmware(WorkstationSysEx.tesseraArchitect(subOp = 3, styleOrTrk = trk))
                    feed.toast.show("Undid T${trk + 1} commit", ToastCenter.Tone.NEUTRAL, 1.2)
                }
            }
        }

        if (showEditor) {
            UniversalGenEditorSheet(
                trk = trk,
                initialTab = if (engMode == 9) 1 else if (engMode in listOf(7, 8, 11)) 2 else 0,
                initialEng = if (engMode == 11) 127 else 10,
                feed = feed,
                accent = accent,
                onClose = { showEditor = false },
            )
        }

        // Generator selector strip (OFF + 13 live engines)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TESSERA_ENG_NAMES.forEachIndexed { idx, name ->
                DeckMiniBtn(name, "tessera-eng-$idx", active = engMode == idx, accent = accent) {
                    engMode = idx
                    push()
                }
            }
        }

        // 4 Generator Parameter Knobs
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DeckHardwareKnob(l0, p0, 0f..127f, "$p0", accent, "tessera-p0", defaultValue = 8, knobSize = 34.dp, modifier = Modifier.weight(1f)) {
                p0 = it; push()
            }
            DeckHardwareKnob(l1, p1, 0f..127f, "$p1", DECK_ACCENT_OSC, "tessera-p1", defaultValue = 25, knobSize = 34.dp, modifier = Modifier.weight(1f)) {
                p1 = it; push()
            }
            DeckHardwareKnob(l2, p2, 0f..127f, "$p2", DECK_ACCENT_MOD, "tessera-p2", defaultValue = 2, knobSize = 34.dp, modifier = Modifier.weight(1f)) {
                p2 = it; push()
            }
            DeckHardwareKnob(l3, p3, 0f..127f, "$p3", DECK_CYAN, "tessera-p3", defaultValue = 40, knobSize = 34.dp, modifier = Modifier.weight(1f)) {
                p3 = it; push()
            }
        }

        Spacer(Modifier.height(1.dp))
        BasicText(
            "ARCHITECT (15 STYLES · METER · DURATION · HSMM/SPEAC/ITPRA)",
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = pal.textMuted),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TESSERA_STYLE_NAMES.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "tessera-style-$idx", active = styleIdx == idx, accent = DECK_CYAN) {
                    styleIdx = idx
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TESSERA_METER_MODES.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "tessera-meter-$idx", active = meterMode == idx, accent = accent) { meterMode = idx }
            }
            TESSERA_DUR_MODES.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "tessera-dur-$idx", active = durMode == idx, accent = DECK_ACCENT_MOD) { durMode = idx }
            }
            DeckMiniBtn(if (speacOn) "SPEAC ON" else "SPEAC OFF", "tessera-speac-btn", active = speacOn, accent = DECK_ACCENT_ENV) {
                speacOn = !speacOn
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckMiniBtn("SEED #$seed", "tessera-seed-btn", accent = accent) { seed = (seed % 126) + 1 }
            DeckMiniBtn("${TESSERA_COMMIT_BARS[commitBarsIdx]}B", "tessera-bars-btn", accent = DECK_ACCENT_ENV) {
                commitBarsIdx = (commitBarsIdx + 1) % TESSERA_COMMIT_BARS.size
            }
            DeckMiniBtn("GENERATE", "tessera-gen-piece-btn", active = true, accent = accent, modifier = Modifier.weight(1f)) {
                feed.sysexToFirmware(WorkstationSysEx.tesseraArchitect(0, styleIdx, meterMode, durMode, if (speacOn) 1 else 0, seed))
                feed.toast.show("Architect generated ${TESSERA_STYLE_NAMES[styleIdx]} (${TESSERA_METER_MODES[meterMode]})", ToastCenter.Tone.OK, 2.0)
            }
            DeckMiniBtn("SWAP", "tessera-swap-btn", accent = DECK_CYAN) {
                feed.sysexToFirmware(WorkstationSysEx.tesseraArchitect(subOp = 1))
                feed.toast.show("Swapped A/B piece snapshot", ToastCenter.Tone.NEUTRAL, 1.3)
            }
        }

        // CORDS 32 quick-wire row
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckMiniBtn("CORD #${cordIdx + 1}/32", "tessera-cord-idx", accent = accent) {
                cordIdx = (cordIdx + 1) % 32
            }
            Row(Modifier.weight(1f)) {
                DeckSliderRow(
                    title = "TIDE→CUT",
                    value = cordAmt,
                    range = -64f..63f,
                    display = "${if (cordAmt >= 0) "+" else ""}$cordAmt%",
                    accent = DECK_CYAN,
                    tag = "tessera-cord-amt",
                    onChange = { nv ->
                        cordAmt = nv
                        feed.sysexToFirmware(WorkstationSysEx.tesseraCord32Set(cordIdx, nv != 0, 12 + (cordIdx % 3), 2, nv, trk, trk))
                    },
                )
            }
        }
    }
}
