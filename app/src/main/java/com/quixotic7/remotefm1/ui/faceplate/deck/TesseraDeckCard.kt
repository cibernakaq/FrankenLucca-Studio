// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.55 Flagship Tessera Suite DECK Card (ED_CRV op 94 sub 56):
//   - All 13 live algorithmic generators (OFF + TURING..ANSWER)
//   - Per-generator controls, 15 Long-Form Piece styles, GENERATE & COMMIT -> STEPS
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

private val TESSERA_ENG_NAMES = listOf(
    "OFF", "TURING", "EUCLID", "MARKOV", "MORPH", "ATLAS", "BOUNCE",
    "AWAKE", "POLY", "QUAD", "CONSTEL", "SERIES", "CHORD", "ANSWER",
)

private val TESSERA_STYLE_NAMES = listOf(
    "DRONE", "MINIMAL", "AMBIENT", "IDM", "TECHNO", "DUB", "ACID",
    "BREAKS", "ELECTRO", "HOUSE", "TRANCE", "JAZZ", "FUGUE", "CHORAL", "CINEMA",
)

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
    var seed by remember { mutableIntStateOf(17) }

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
                "TESSERA SUITE · T${trk + 1} (13 GENERATORS + LONG-FORM)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textAccent(accent)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("COMMIT → STEPS", "tessera-commit-btn", active = true, accent = DECK_ACCENT_ENV) {
                    feed.sysexToFirmware(WorkstationSysEx.tesseraCommitToSteps(trk))
                    feed.toast.show("Tessera T${trk + 1} committed to Step Sequencer", ToastCenter.Tone.OK, 1.8)
                }
            }
        }

        // Generator selector strip (OFF + 13 generators)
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
            DeckHardwareKnob(l0, p0, 0f..127f, "$p0", accent, "tessera-p0", defaultValue = 8, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                p0 = it; push()
            }
            DeckHardwareKnob(l1, p1, 0f..127f, "$p1", DECK_ACCENT_OSC, "tessera-p1", defaultValue = 25, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                p1 = it; push()
            }
            DeckHardwareKnob(l2, p2, 0f..127f, "$p2", DECK_ACCENT_MOD, "tessera-p2", defaultValue = 2, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                p2 = it; push()
            }
            DeckHardwareKnob(l3, p3, 0f..127f, "$p3", DECK_CYAN, "tessera-p3", defaultValue = 40, knobSize = 36.dp, modifier = Modifier.weight(1f)) {
                p3 = it; push()
            }
        }

        Spacer(Modifier.height(2.dp))
        BasicText(
            "LONG-FORM PIECE GENERATOR (15 STYLES × 8 TRACKS)",
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = pal.textMuted),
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckMiniBtn("SEED #$seed", "tessera-seed-btn", accent = accent) {
                seed = (seed % 126) + 1
            }
            DeckMiniBtn("GENERATE PIECE", "tessera-gen-piece-btn", active = true, accent = accent, modifier = Modifier.weight(1f)) {
                feed.sysexToFirmware(WorkstationSysEx.tesseraGeneratePiece(styleIdx, seed))
                feed.toast.show("Tessera generated ${TESSERA_STYLE_NAMES[styleIdx]} (seed #$seed)", ToastCenter.Tone.OK, 2.0)
            }
        }
    }
}
