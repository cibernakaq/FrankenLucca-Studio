// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.27: #88 MODULAR-X Interactive Catenary Patch Bay Floating Drawer Card (ED_CRV op 94 sub 9..13)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val MODX_SRCS = listOf(
    "OFF", "VCO1", "VCO2", "VCO3", "NOIZ", "FOLD", "RING",
    "S&H", "SVF", "LPG", "ENV1", "ENV2", "LFO1", "LFO2",
)
private val MODX_DSTS = listOf(
    "OFF", "V1FM", "V2FM", "V3FM", "FDIN", "FDAM", "RNA",
    "RNB", "SVIN", "SVCT", "LPIN", "LPST", "VCIN", "VCCV",
)
private val MODX_CORD_COLORS = listOf(
    Color(0xFFFF6B4A), Color(0xFF3EE8C8), Color(0xFFF5B700),
    Color(0xFF56A8FF), Color(0xFFFF5E9A), Color(0xFF8BE28B),
)

private data class ModxCord(val src: Int, val dst: Int, val amt: Int)

@Composable
internal fun ModularXPatchBayCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    var selectedSrc by remember { mutableIntStateOf(0) }
    var cordAmt by remember { mutableIntStateOf(85) }
    val cords = remember {
        mutableStateListOf(
            ModxCord(1, 8, 85),
            ModxCord(8, 12, 95),
            ModxCord(10, 9, 45),
        )
    }

    fun pushCord(slot: Int, src: Int, dst: Int, amt: Int) {
        feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxSetCord(trk, slot, src, dst, amt))
    }

    DeckCard(modifier.testTag("modx-patchbay-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "MODULAR-X PATCHBAY (#88 · ${cords.size}/16 CORDS)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = accent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeckMiniBtn("PRESET CORDS", "modx-preset-cords-btn", active = false, accent = accent) {
                    feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxApplyPresetCords(trk, (ui.activePresetId?.substringAfterLast(':')?.toIntOrNull() ?: 0)))
                    feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxGetCords(trk))
                }
                DeckMiniBtn("CLEAR", "modx-clear-cords-btn", active = false, accent = Color(0xFFFF5E5E)) {
                    cords.clear()
                    selectedSrc = 0
                    feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxClearCords(trk))
                }
            }
        }

        // Source Jacks (1..13)
        BasicText("OUT JACKS (tap source, then destination)", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(9.5f), color = pal.textMuted))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (s in 1 until MODX_SRCS.size) {
                val active = selectedSrc == s
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) accent.copy(alpha = 0.25f) else pal.keycapTop)
                        .border(1.dp, if (active) accent else DECK_BORDER, RoundedCornerShape(6.dp))
                        .clickable { selectedSrc = if (active) 0 else s }
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                        .testTag("modx-src-$s"),
                ) {
                    BasicText(MODX_SRCS[s], style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, fontSize = dsp(9.5f), color = if (active) accent else pal.textPrimary))
                }
            }
        }

        // Catenary Patch Cable Canvas
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(pal.oled)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                .testTag("modx-catenary-canvas"),
        ) {
            val w = size.width
            val h = size.height
            val nS = (MODX_SRCS.size - 1).coerceAtLeast(1)
            val nD = (MODX_DSTS.size - 1).coerceAtLeast(1)
            for (i in 1..nS) {
                val x = (i - 0.5f) * w / nS
                drawCircle(color = if (selectedSrc == i) accent else Color(0xFF55606C), radius = 4f, center = Offset(x, 10f))
            }
            for (j in 1..nD) {
                val x = (j - 0.5f) * w / nD
                drawCircle(color = Color(0xFF55606C), radius = 4f, center = Offset(x, h - 10f))
            }
            cords.forEachIndexed { idx, c ->
                if (c.src in 1..nS && c.dst in 1..nD) {
                    val x0 = (c.src - 0.5f) * w / nS
                    val x1 = (c.dst - 0.5f) * w / nD
                    val sag = 18f + (idx % 4) * 11f
                    val col = MODX_CORD_COLORS[idx % MODX_CORD_COLORS.size].copy(alpha = if (c.amt >= 0) 0.90f else 0.65f)
                    val path = Path().apply {
                        moveTo(x0, 10f)
                        quadraticTo((x0 + x1) * 0.5f, (h * 0.5f) + sag * 0.6f, x1, h - 10f)
                    }
                    drawPath(path, color = col, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                }
            }
        }

        // Destination Jacks (1..13)
        BasicText("IN JACKS (tap to connect / toggle cord)", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(9.5f), color = pal.textMuted))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (d in 1 until MODX_DSTS.size) {
                val connected = cords.any { it.dst == d }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (connected) accent.copy(alpha = 0.16f) else pal.keycapTop)
                        .border(1.dp, if (connected) accent.copy(alpha = 0.7f) else DECK_BORDER, RoundedCornerShape(6.dp))
                        .clickable {
                            if (selectedSrc in 1..13) {
                                val existingIdx = cords.indexOfFirst { it.src == selectedSrc && it.dst == d }
                                if (existingIdx >= 0) {
                                    cords.removeAt(existingIdx)
                                    pushCord(existingIdx, 0, 0, 0)
                                } else if (cords.size < 16) {
                                    val slot = cords.size
                                    cords.add(ModxCord(selectedSrc, d, cordAmt))
                                    pushCord(slot, selectedSrc, d, cordAmt)
                                }
                            }
                        }
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                        .testTag("modx-dst-$d"),
                ) {
                    BasicText(MODX_DSTS[d], style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = if (connected) accent else pal.textPrimary))
                }
            }
        }

        // Cord Amount Stepper (-100..+100)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText("CORD AMT:", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(10f), color = pal.textMuted))
            for (v in listOf(-100, -50, 25, 50, 85, 100)) {
                DeckMiniBtn(if (v > 0) "+$v%" else "$v%", "modx-amt-$v", active = cordAmt == v, accent = accent) {
                    cordAmt = v
                }
            }
        }
    }
}
