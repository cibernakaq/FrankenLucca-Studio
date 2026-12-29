// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.57 Universal Formal-Language, Grid & Table Editor (FL-GEN-EDIT, ED_CRV op 94 sub 57 act 2/3/4).
// Strictly thin host: all parsing, validation & synthesis state live in Felucca Unleashed C11 core.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val CODE_TARGET_IDS = listOf(10 to "SIEVES", 4 to "CA1D", 13 to "LIFE2D", 8 to "L-SYS", 20 to "PCFG", 127 to "FORM")
private val TABLE_KIND_LABELS = listOf("ROW12", "AWAKE A", "AWAKE B", "POLY", "PIECE", "USER 12T")

@Composable
internal fun UniversalGenEditorSheet(
    trk: Int,
    initialTab: Int = 0,
    initialEng: Int = 10,
    feed: PanelFeed,
    accent: Color,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var codeEng by remember { mutableIntStateOf(if (CODE_TARGET_IDS.any { it.first == initialEng }) initialEng else 10) }
    var expr by remember { mutableStateOf("3@0 & 4@1 | !5@2") }
    var gridKind by remember { mutableIntStateOf(0) } // 0=QUAD 4x4, 1=LIFE 16x16
    val quad = remember(trk) { mutableStateListOf(*Array(16) { (it * 3) % 7 }) }
    val life = remember(trk) { mutableStateListOf(*Array(256) { it == 18 || it == 35 || it == 49 || it == 50 || it == 51 }) }
    var tableKind by remember { mutableIntStateOf(0) }
    val tableVals = remember(trk, tableKind) {
        mutableStateListOf(
            *Array(if (tableKind == 0 || tableKind == 5) 12 else if (tableKind == 4) 8 else if (tableKind == 3) 8 else 16) {
                when (tableKind) {
                    0 -> (it * 7) % 12
                    3 -> if (it < 4) listOf(3, 4, 5, 7)[it] else listOf(0, 2, 4, 7)[it - 4]
                    4 -> 60
                    5 -> 64
                    else -> (it + 1) % 8
                }
            },
        )
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.chassis)
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(10.dp)
            .testTag("fl-gen-edit-sheet"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText(
                "FL-GEN-EDIT · T${trk + 1} (CORE C11)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = pal.textAccent(accent)),
            )
            DeckMiniBtn("CLOSE", "fl-gen-edit-close", accent = pal.textMuted, onClick = onClose)
        }

        // Mode Tabs: FL-CODE / FL-GRID / FL-TABLE
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("FL-CODE", "FL-GRID", "FL-TABLE").forEachIndexed { idx, label ->
                DeckMiniBtn(label, "fl-gen-edit-tab-$idx", active = tab == idx, accent = accent, modifier = Modifier.weight(1f)) {
                    tab = idx
                }
            }
        }

        when (tab) {
            0 -> {
                // FL-CODE
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CODE_TARGET_IDS.forEach { (id, label) ->
                        DeckMiniBtn(label, "fl-code-eng-$id", active = codeEng == id, accent = DECK_CYAN) {
                            codeEng = id
                            expr = when (id) {
                                10 -> "3@0 & 4@1 | !5@2"
                                4 -> "R30"
                                13 -> "B3/S23"
                                8 -> "F:F[+F]F"
                                20 -> "I IV V I"
                                else -> "A:8 B:4 A:4 C:4"
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(pal.bay)
                        .border(1.dp, pal.border, RoundedCornerShape(7.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                ) {
                    BasicTextField(
                        value = expr,
                        onValueChange = { if (it.length <= 120) expr = it },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(12f), color = pal.textPrimary),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth().testTag("fl-code-input"),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeckMiniBtn("COMPILE → CORE", "fl-code-compile", active = true, accent = DECK_ACCENT_ENV, modifier = Modifier.weight(1f)) {
                        feed.sysexToFirmware(WorkstationSysEx.genEditorSendCode(trk, codeEng, expr))
                        feed.toast.show("Compiled on Core C11: $expr", ToastCenter.Tone.OK, 1.5)
                    }
                }
            }

            1 -> {
                // FL-GRID (QUAD 4x4 / LIFE 16x16)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DeckMiniBtn("QUAD 4×4", "fl-grid-quad", active = gridKind == 0, accent = accent, modifier = Modifier.weight(1f)) { gridKind = 0 }
                    DeckMiniBtn("LIFE 16×16", "fl-grid-life", active = gridKind == 1, accent = DECK_CYAN, modifier = Modifier.weight(1f)) { gridKind = 1 }
                }
                if (gridKind == 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (y in 0 until 4) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (x in 0 until 4) {
                                    val i = y * 4 + x
                                    val v = quad[i]
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(accent.copy(alpha = 0.14f + (v / 14f) * 0.65f))
                                            .border(1.dp, pal.border, RoundedCornerShape(5.dp))
                                            .clickable(remember { MutableInteractionSource() }, null) {
                                                val nv = (v + 1) % 14
                                                quad[i] = nv
                                                feed.sysexToFirmware(WorkstationSysEx.genEditorSetGrid(trk, 0, x, y, nv))
                                            }
                                            .testTag("fl-quad-$x-$y"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        BasicText("$v", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = pal.textPrimary))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                        for (y in 0 until 16) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                                for (x in 0 until 16) {
                                    val i = y * 16 + x
                                    val on = life[i]
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (on) DECK_CYAN else pal.bay)
                                            .clickable(remember { MutableInteractionSource() }, null) {
                                                val nv = !on
                                                life[i] = nv
                                                feed.sysexToFirmware(WorkstationSysEx.genEditorSetGrid(trk, 1, x, y, if (nv) 1 else 0))
                                            }
                                            .testTag("fl-life-$x-$y"),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // FL-TABLE (6 kinds wired end-to-end)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TABLE_KIND_LABELS.forEachIndexed { idx, label ->
                        DeckMiniBtn(label, "fl-table-kind-$idx", active = tableKind == idx, accent = DECK_ACCENT_MOD) {
                            tableKind = idx
                        }
                    }
                }
                val maxV = when (tableKind) { 0 -> 11; 1, 2 -> 15; 3 -> 16; 4 -> 100; else -> 127 }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    tableVals.forEachIndexed { idx, v ->
                        DeckSliderRow(
                            title = "#${idx + 1}",
                            value = v,
                            range = 0f..maxV.toFloat(),
                            display = "$v",
                            accent = accent,
                            tag = "fl-table-row-$idx",
                            onChange = { nv ->
                                tableVals[idx] = nv
                                feed.sysexToFirmware(WorkstationSysEx.genEditorSetTable(trk, tableKind, idx, nv))
                            },
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
