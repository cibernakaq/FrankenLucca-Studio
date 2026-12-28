// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.31 Guitar & String Articulations Card (10 techniques + Pick Position + Triple-Way live control).
// Thin-host compliant: ZERO DSP logic in Kotlin; delegates strictly to core via ED_CRV op 98 / PanelFeed.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.theme.RfmFonts

internal object GuitarArticSpec {
    val TECH_LABELS = listOf(
        "PICK ALT", "FINGER", "PALM MUTE", "STRUM D/U", "RASGUEO",
        "LEGATO", "SLIDE", "PINCH HRM", "NAT HRM", "TREM/DEAD",
    )
    const val FLAG_LATCH = 1
    const val FLAG_AT_PM = 2
    const val FLAG_MW_PINCH = 4
    const val FLAG_KEYSWITCH = 8

    fun isStringEngine(engId: Int): Boolean = engId == 51 || engId == 37 || engId == 95

    fun encodeSetSysEx(ti: Int, tech: Int, pickPos: Int, depth: Int, flags: Int): ByteArray = byteArrayOf(
        0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 98, 1,
        ti.coerceIn(0, 7).toByte(),
        tech.coerceIn(0, 9).toByte(),
        pickPos.coerceIn(0, 127).toByte(),
        depth.coerceIn(0, 127).toByte(),
        (flags and 0x0F).toByte(),
        0xF7.toByte(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GuitarArticDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val pal = LocalDeckTheme.current
    val gs = ui.guitarArticState
    val syncedHere = gs.synced && gs.trk == trk
    var tech by remember(trk, syncedHere, gs.tech) { mutableIntStateOf(if (syncedHere) gs.tech else 0) }
    var pickPos by remember(trk, syncedHere, gs.pickPos) { mutableIntStateOf(if (syncedHere) gs.pickPos else 48) }
    var depth by remember(trk, syncedHere, gs.depth) { mutableIntStateOf(if (syncedHere) gs.depth else 96) }
    var flags by remember(trk, syncedHere, gs.flags) { mutableIntStateOf(if (syncedHere) gs.flags else 0x0F) } // Latch + AT->PM + MW->Pinch + KS C1..A1

    fun push() {
        val rc = feed.sarticSet(trk, tech, pickPos, depth, flags)
        if (rc < 0) feed.sysexToFirmware(GuitarArticSpec.encodeSetSysEx(trk, tech, pickPos, depth, flags))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.bay)
            .border(1.dp, pal.border, RoundedCornerShape(10.dp))
            .padding(10.dp)
            .testTag("guitar-artic-card"),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "GUITAR / STRING ARTICULATIONS · T${trk + 1}",
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = pal.textPrimary),
            )
            BasicText(
                "KS: C1–A1 · AT→PM · MW→PINCH",
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 10.sp, color = pal.textMuted),
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            GuitarArticSpec.TECH_LABELS.forEachIndexed { idx, lbl ->
                DeckMiniBtn(lbl, "sartic-tech-$idx", active = tech == idx, accent = accent) {
                    tech = idx
                    push()
                    feed.sarticTrigger(trk, idx)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1.2f)) {
                DeckSliderRow(
                    title = "Pick",
                    value = pickPos,
                    range = 0f..127f,
                    display = if (pickPos < 42) "BRIDGE" else if (pickPos > 84) "NECK" else "MID",
                    accent = accent,
                    tag = "sartic-pickpos",
                    defaultValue = 48,
                ) {
                    pickPos = it
                    push()
                }
            }
            Box(Modifier.weight(1f)) {
                DeckSliderRow(
                    title = "Depth",
                    value = depth,
                    range = 0f..127f,
                    display = "$depth",
                    accent = Color(0xFF2DD4BF),
                    tag = "sartic-depth",
                    defaultValue = 96,
                ) {
                    depth = it
                    push()
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            DeckMiniBtn("LATCH", "sartic-flag-latch", active = (flags and GuitarArticSpec.FLAG_LATCH) != 0, accent = accent) {
                flags = flags xor GuitarArticSpec.FLAG_LATCH; push()
            }
            DeckMiniBtn("AT→PALM MUTE", "sartic-flag-at", active = (flags and GuitarArticSpec.FLAG_AT_PM) != 0, accent = accent) {
                flags = flags xor GuitarArticSpec.FLAG_AT_PM; push()
            }
            DeckMiniBtn("MW→PINCH HRM", "sartic-flag-mw", active = (flags and GuitarArticSpec.FLAG_MW_PINCH) != 0, accent = accent) {
                flags = flags xor GuitarArticSpec.FLAG_MW_PINCH; push()
            }
            DeckMiniBtn("KEYSWITCH C1–A1", "sartic-flag-ks", active = (flags and GuitarArticSpec.FLAG_KEYSWITCH) != 0, accent = Color(0xFF2DD4BF)) {
                flags = flags xor GuitarArticSpec.FLAG_KEYSWITCH; push()
            }
            if ((ui.liveEngineId ?: -1) == 51) {
                DeckMiniBtn("E-CHAR REPIQUE", "sartic-echar-repique", active = tech == 9, accent = Color(0xFFF59E0B)) {
                    tech = 9
                    depth = 112
                    push()
                    feed.sarticTrigger(trk, 9)
                }
            }
        }
    }
}
