// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Reusable 8-slot WaveScan editor embedded directly in #55 HYPER8 and #61 VITALIS panels.
package com.quixotic7.remotefm1.ui.faceplate.deck
import com.quixotic7.remotefm1.ui.faceplate.protocol.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

@Composable
internal fun WaveScanDeckSection(
    ui: FaceplateUi,
    feed: PanelFeed,
    targetVtl: Boolean,
    accent: Color,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val pal = LocalDeckTheme.current
    val maxWave = if (targetVtl) 63 else 95
    val ws = if (targetVtl) ui.waveScanVtl else ui.waveScanH8
    var selSlot by remember(trk, targetVtl) { mutableIntStateOf(0) }

    LaunchedEffect(trk, targetVtl) {
        feed.sysexToFirmware(V548ParitySysEx.waveScanGet(targetVtl, trk))
    }

    fun pushCfg(enabled: Boolean = ws.enabled, pos: Int = ws.pos, modAmt: Int = ws.modAmt) {
        val next = ws.copy(trk = trk, targetVtl = targetVtl, enabled = enabled, pos = pos, modAmt = modAmt, synced = true)
        if (targetVtl) ui.waveScanVtl = next else ui.waveScanH8 = next
        feed.sysexToFirmware(V548ParitySysEx.waveScanCfg(targetVtl, trk, enabled, pos, modAmt))
    }

    fun pushSlots(slots: List<Int>) {
        val next = ws.copy(trk = trk, targetVtl = targetVtl, slots = slots, synced = true)
        if (targetVtl) ui.waveScanVtl = next else ui.waveScanH8 = next
        feed.sysexToFirmware(V548ParitySysEx.waveScanSlots(targetVtl, trk, slots))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(pal.bay)
            .border(1.dp, pal.border, RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                if (targetVtl) "WAVESCAN · #61 VITALIS (8 SLOTS)" else "WAVESCAN · #55 HYPER8 (8 SLOTS)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = pal.textAccent(accent)),
            )
            DeckMiniBtn(
                label = if (ws.enabled) "SCAN: ON" else "SCAN: OFF",
                tag = "wavescan-toggle-${if (targetVtl) "vtl" else "h8"}",
                active = ws.enabled,
                accent = accent,
            ) { pushCfg(enabled = !ws.enabled) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (s in 0 until 8) {
                val wIdx = ws.slots.getOrElse(s) { 0 }
                DeckMiniBtn(
                    label = "S${s + 1}:$wIdx",
                    tag = "wavescan-slot-$s",
                    active = selSlot == s,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                ) { selSlot = s }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                DeckSliderRow(
                    "S${selSlot + 1} WAVE",
                    ws.slots.getOrElse(selSlot) { 0 }.coerceIn(0, maxWave),
                    0f..maxWave.toFloat(),
                    "#${ws.slots.getOrElse(selSlot) { 0 }}",
                    accent,
                    "wavescan-slot-wave",
                    defaultValue = selSlot * 4,
                ) { nextW ->
                    val upd = ws.slots.toMutableList()
                    while (upd.size < 8) upd.add(0)
                    upd[selSlot] = nextW.coerceIn(0, maxWave)
                    pushSlots(upd)
                }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow(
                    "POS",
                    ws.pos.coerceIn(0, 127),
                    0f..127f,
                    "${(ws.pos * 100) / 127}%",
                    accent,
                    "wavescan-pos",
                    defaultValue = 0,
                ) { pushCfg(pos = it) }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow(
                    "MOD",
                    ws.modAmt.coerceIn(-64, 63),
                    -64f..63f,
                    "${if (ws.modAmt >= 0) "+" else ""}${ws.modAmt}",
                    DECK_ACCENT_MOD,
                    "wavescan-mod",
                    defaultValue = 0,
                ) { pushCfg(modAmt = it) }
            }
        }
    }
}
