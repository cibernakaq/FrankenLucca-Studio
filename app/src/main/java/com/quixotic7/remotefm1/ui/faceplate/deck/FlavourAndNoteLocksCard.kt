// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.49 Global Voice FLAVOUR (analog dispersion) + Iridium-style Per-Note Parameter Locks
// + Seamless Sound Switching (SSS) toggle — wired live to ED_CRV op 94 sub 70.
package com.quixotic7.remotefm1.ui.faceplate.deck
import com.quixotic7.remotefm1.ui.faceplate.protocol.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val PITCH_CLASS_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

@Composable
internal fun FlavourAndNoteLocksCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val pal = LocalDeckTheme.current
    val st = ui.flavourLocksState
    var selPc by remember(trk) { mutableIntStateOf(0) }

    LaunchedEffect(trk) {
        feed.sysexToFirmware(V548ParitySysEx.flavourGet(trk))
        feed.sysexToFirmware(V548ParitySysEx.noteLockGet(trk, selPc))
    }

    val cur = st.locks.getOrElse(selPc) { NoteLockEntry() }
    val curEnabled = ((st.lockMask shr selPc) and 1) != 0

    DeckCard(modifier.fillMaxWidth().testTag("flavour-locks-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "VOICE FLAVOUR · PER-NOTE LOCKS · SSS · T${trk + 1}",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = pal.textAccent(accent)),
            )
            DeckMiniBtn(
                label = if (st.sssEnabled) "SSS: ON" else "SSS: OFF",
                tag = "sss-toggle-btn",
                active = st.sssEnabled,
                accent = accent,
            ) {
                val next = !st.sssEnabled
                ui.flavourLocksState = st.copy(sssEnabled = next)
                feed.sysexToFirmware(V548ParitySysEx.flavourSet(trk, st.flavour, next))
            }
        }

        DeckSliderRow(
            title = "FLAVOUR",
            value = st.flavour,
            range = 0f..100f,
            display = "${st.flavour}%",
            accent = accent,
            tag = "flavour-amt-slider",
            defaultValue = 0,
        ) { nv ->
            ui.flavourLocksState = st.copy(flavour = nv)
            feed.sysexToFirmware(V548ParitySysEx.flavourSet(trk, nv, st.sssEnabled))
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PITCH_CLASS_NAMES.forEachIndexed { idx, name ->
                val isSel = selPc == idx
                val isLocked = ((st.lockMask shr idx) and 1) != 0
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            when {
                                isSel -> accent
                                isLocked -> accent.copy(alpha = 0.28f)
                                else -> pal.oled
                            },
                        )
                        .border(1.dp, if (isSel || isLocked) accent else pal.border, RoundedCornerShape(5.dp))
                        .clickable {
                            selPc = idx
                            feed.sysexToFirmware(V548ParitySysEx.noteLockGet(trk, idx))
                        }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        name,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (isSel) pal.oled else pal.textPrimary,
                        ),
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "KEY ${PITCH_CLASS_NAMES[selPc]} LOCK",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(10f), color = pal.textMuted),
            )
            DeckMiniBtn(
                label = if (curEnabled) "LOCK ON" else "LOCK OFF",
                tag = "notelock-enable-btn",
                active = curEnabled,
                accent = accent,
            ) {
                val nextEn = !curEnabled
                val newMask = if (nextEn) (st.lockMask or (1 shl selPc)) else (st.lockMask and (1 shl selPc).inv())
                val updated = st.locks.toMutableList().also { it[selPc] = cur.copy(enabled = nextEn) }
                ui.flavourLocksState = st.copy(lockMask = newMask, locks = updated)
                feed.sysexToFirmware(V548ParitySysEx.noteLockSet(trk, selPc, nextEn, cur.cut, cur.shp, cur.pan, cur.dec))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            fun push(cut: Int = cur.cut, shp: Int = cur.shp, pan: Int = cur.pan, dec: Int = cur.dec) {
                val entry = NoteLockEntry(enabled = true, cut = cut, shp = shp, pan = pan, dec = dec)
                val updated = st.locks.toMutableList().also { it[selPc] = entry }
                ui.flavourLocksState = st.copy(lockMask = st.lockMask or (1 shl selPc), locks = updated)
                feed.sysexToFirmware(V548ParitySysEx.noteLockSet(trk, selPc, true, cut, shp, pan, dec))
            }
            DeckHardwareKnob("CUT", cur.cut, -64f..63f, "${cur.cut}", DECK_ACCENT_FLT, "nl-cut", defaultValue = 0, bipolar = true, knobSize = 36.dp, modifier = Modifier.weight(1f)) { push(cut = it) }
            DeckHardwareKnob("SHP", cur.shp, -64f..63f, "${cur.shp}", DECK_ACCENT_OSC, "nl-shp", defaultValue = 0, bipolar = true, knobSize = 36.dp, modifier = Modifier.weight(1f)) { push(shp = it) }
            DeckHardwareKnob("PAN", cur.pan, -64f..63f, "${cur.pan}", accent, "nl-pan", defaultValue = 0, bipolar = true, knobSize = 36.dp, modifier = Modifier.weight(1f)) { push(pan = it) }
            DeckHardwareKnob("DEC", cur.dec, -64f..63f, "${cur.dec}", DECK_ACCENT_ENV, "nl-dec", defaultValue = 0, bipolar = true, knobSize = 36.dp, modifier = Modifier.weight(1f)) { push(dec = it) }
        }
    }
}
