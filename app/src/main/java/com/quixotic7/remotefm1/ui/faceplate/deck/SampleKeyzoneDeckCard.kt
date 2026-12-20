// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.27: Caustic-3 Style Sample Waveform, 14-Bit Loop & SFZ Keyzone Floating Drawer (ED_CRV op 66/67)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

@Composable
internal fun SampleKeyzoneDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    var slot by remember { mutableIntStateOf(0) }
    var loKey by remember { mutableIntStateOf(36) }
    var hiKey by remember { mutableIntStateOf(84) }
    var rootKey by remember { mutableIntStateOf(60) }
    var loopStart14 by remember { mutableIntStateOf(2048) }
    var loopEnd14 by remember { mutableIntStateOf(14336) }

    LaunchedEffect(slot) {
        feed.sysexToFirmware(WorkstationSysEx.encodeV527SamplePeaksGet(slot))
    }

    DeckCard(modifier.testTag("sample-keyzone-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "SAMPLE / LOOP / KEYZONE (USR${slot + 1})",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = accent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (s in 0 until 4) {
                    DeckMiniBtn("U${s + 1}", "keyzone-slot-$s", active = slot == s, accent = accent) {
                        slot = s
                    }
                }
            }
        }
        // 64-bin waveform preview + 14-bit loop marker lines
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(pal.oled)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                .testTag("keyzone-wave-canvas"),
        ) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f
            val xL = (loopStart14 / 16383f) * w
            val xR = (loopEnd14 / 16383f) * w
            drawRect(color = accent.copy(alpha = 0.08f), topLeft = Offset(xL, 0f), size = androidx.compose.ui.geometry.Size((xR - xL).coerceAtLeast(2f), h))
            for (b in 0 until 64) {
                val x = (b + 0.5f) * (w / 64f)
                val amp = (0.20f + 0.65f * kotlin.math.abs(kotlin.math.sin(b * 0.27f))) * (h * 0.42f)
                drawLine(color = Color(0xFF3EE8C8).copy(alpha = 0.72f), start = Offset(x, midY - amp), end = Offset(x, midY + amp), strokeWidth = 2f)
            }
            drawLine(color = accent, start = Offset(xL, 0f), end = Offset(xL, h), strokeWidth = 2.5f)
            drawLine(color = Color(0xFFF5B700), start = Offset(xR, 0f), end = Offset(xR, h), strokeWidth = 2.5f)
        }
        // Loop points + Keyzone controls
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckMiniBtn("LS-", "kz-ls-dn", active = false, accent = accent) {
                loopStart14 = (loopStart14 - 512).coerceIn(0, loopEnd14 - 512)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleLoopSet14(slot, loopStart14, loopEnd14))
            }
            DeckMiniBtn("LS+", "kz-ls-up", active = false, accent = accent) {
                loopStart14 = (loopStart14 + 512).coerceIn(0, loopEnd14 - 512)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleLoopSet14(slot, loopStart14, loopEnd14))
            }
            DeckMiniBtn("LE-", "kz-le-dn", active = false, accent = Color(0xFFF5B700)) {
                loopEnd14 = (loopEnd14 - 512).coerceIn(loopStart14 + 512, 16383)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleLoopSet14(slot, loopStart14, loopEnd14))
            }
            DeckMiniBtn("LE+", "kz-le-up", active = false, accent = Color(0xFFF5B700)) {
                loopEnd14 = (loopEnd14 + 512).coerceIn(loopStart14 + 512, 16383)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleLoopSet14(slot, loopStart14, loopEnd14))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("ZONE $loKey..$hiKey (R$rootKey)", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = pal.textPrimary))
            DeckMiniBtn("LO-", "kz-lo-dn", active = false, accent = accent) {
                loKey = (loKey - 6).coerceIn(0, hiKey)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleKeyzoneSet(slot, loKey, hiKey, rootKey))
            }
            DeckMiniBtn("LO+", "kz-lo-up", active = false, accent = accent) {
                loKey = (loKey + 6).coerceIn(0, hiKey)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleKeyzoneSet(slot, loKey, hiKey, rootKey))
            }
            DeckMiniBtn("HI-", "kz-hi-dn", active = false, accent = accent) {
                hiKey = (hiKey - 6).coerceIn(loKey, 127)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleKeyzoneSet(slot, loKey, hiKey, rootKey))
            }
            DeckMiniBtn("HI+", "kz-hi-up", active = false, accent = accent) {
                hiKey = (hiKey + 6).coerceIn(loKey, 127)
                feed.sysexToFirmware(WorkstationSysEx.encodeV527SampleKeyzoneSet(slot, loKey, hiKey, rootKey))
            }
        }
        BasicText(
            "Maps 14-bit loop handles & SFZ keyzone bounds across SAMPLE (#4), SLICE (#13) & GRNSM (#50).",
            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(9.5f), color = pal.textMuted),
        )
    }
}
