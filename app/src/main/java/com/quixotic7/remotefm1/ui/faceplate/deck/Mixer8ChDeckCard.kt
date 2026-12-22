// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.27: Caustic-3 Style 8-Channel Mixer Floating Drawer (60 fps VU via rtTelem[40..47], ED_CRV op 94 sub 8)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
internal fun Mixer8ChDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val levels = remember { mutableStateListOf(104, 104, 104, 104, 104, 104, 104, 104) }
    val pans = remember { mutableStateListOf(64, 64, 64, 64, 64, 64, 64, 64) }
    val mutes = remember { mutableStateListOf(false, false, false, false, false, false, false, false) }
    val solos = remember { mutableStateListOf(false, false, false, false, false, false, false, false) }
    val revSends = remember { mutableStateListOf(32, 24, 24, 24, 24, 24, 24, 24) }
    val dlySends = remember { mutableStateListOf(16, 16, 16, 16, 16, 16, 16, 16) }
    val choSends = remember { mutableStateListOf(12, 12, 12, 12, 12, 12, 12, 12) }
    val micLive = remember { mutableIntStateOf(0) }
    val micHtune = remember { mutableIntStateOf(0) }
    val micThrow = remember { mutableIntStateOf(0) }
    val vinylOn = remember { mutableIntStateOf(0) }
    val rev = remember { mutableIntStateOf(0) }
    val rtSeq = feed.rtTelemSeq

    fun pushMicBus() {
        feed.sysexToFirmware(
            WorkstationSysEx.liveMicBus(
                enabled = micLive.intValue != 0,
                htuneOn = micHtune.intValue != 0,
                throwOn = micThrow.intValue != 0,
            ),
        )
    }

    fun pushVinyl() {
        feed.sysexToFirmware(
            WorkstationSysEx.masterVinylDuck(vinylOn = vinylOn.intValue != 0, vinylAmt = 64),
        )
    }

    LaunchedEffect(Unit) {
        feed.sysexToFirmware(WorkstationSysEx.encodeV527MixerGet())
    }

    fun pushChannel(ch: Int) {
        feed.sysexToFirmware(
            WorkstationSysEx.encodeV527MixerSet(
                trk = ch,
                lvl = levels[ch],
                pan = pans[ch],
                mute = mutes[ch],
                cho = choSends[ch],
                dly = dlySends[ch],
                rev = revSends[ch],
            ),
        )
    }

    DeckCard(modifier.testTag("mixer-8ch-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "8-CHANNEL MIXER (LIVE VU)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = accent),
            )
            DeckMiniBtn("SYNC", "mixer-sync-btn", active = false, accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.encodeV527MixerGet())
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (ch in 0 until 8) {
                val selected = ui.activePart == ch
                val vu = if (rtSeq >= 0) feed.rtTelem[40 + ch].coerceIn(0f, 1f) else 0f
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) accent.copy(alpha = 0.08f) else pal.keycapTop)
                        .border(1.dp, if (selected) accent.copy(alpha = 0.65f) else DECK_BORDER, RoundedCornerShape(6.dp))
                        .padding(vertical = 5.dp, horizontal = 3.dp)
                        .testTag("mixer-strip-${ch + 1}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BasicText(
                        "T${ch + 1}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11f),
                            color = if (selected) accent else pal.textPrimary,
                        ),
                        modifier = Modifier.clickable {
                            ui.activePart = ch
                            feed.sysexToFirmware(WorkstationSysEx.partSelect(ch))
                        },
                    )
                    // Vertical fader + 60 fps live VU bar
                    Canvas(
                        Modifier
                            .width(26.dp)
                            .height(78.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pal.oled)
                            .pointerInput(ch) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    val delta = (-dragAmount * 0.9f).toInt()
                                    if (delta != 0) {
                                        levels[ch] = (levels[ch] + delta).coerceIn(0, 127)
                                        rev.intValue++
                                        pushChannel(ch)
                                    }
                                }
                            }
                            .testTag("mixer-fader-${ch + 1}"),
                    ) {
                        val w = size.width
                        val h = size.height
                        val vuH = (h - 6f) * vu
                        val vuCol = if (vu > 0.85f) Color(0xFFFF4D4D) else if (vu > 0.62f) Color(0xFFF5B700) else Color(0xFF3EE8C8)
                        drawRect(color = vuCol.copy(alpha = 0.85f), topLeft = Offset(3f, h - 3f - vuH), size = Size(6f, vuH))
                        val fNorm = levels[ch] / 127f
                        val capY = (h - 8f) * (1f - fNorm) + 4f
                        drawLine(color = Color(0xFF55606C), start = Offset(w * 0.68f, 6f), end = Offset(w * 0.68f, h - 6f), strokeWidth = 2f)
                        drawRect(color = if (selected) accent else Color(0xFFE0E6EC), topLeft = Offset(w * 0.45f, capY - 4f), size = Size(w * 0.46f, 8f))
                    }
                    BasicText("${levels[ch]}", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = pal.textMuted))
                    // Mute + Solo row (v5.33)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (mutes[ch]) Color(0xFFFF5E5E).copy(alpha = 0.25f) else pal.oled)
                                .border(1.dp, if (mutes[ch]) Color(0xFFFF5E5E) else DECK_BORDER, RoundedCornerShape(4.dp))
                                .clickable {
                                    mutes[ch] = !mutes[ch]
                                    pushChannel(ch)
                                }
                                .padding(vertical = 3.dp)
                                .testTag("mixer-mute-${ch + 1}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText("M", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = if (mutes[ch]) Color(0xFFFF5E5E) else pal.textMuted))
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (solos[ch]) Color(0xFFF5B700).copy(alpha = 0.25f) else pal.oled)
                                .border(1.dp, if (solos[ch]) Color(0xFFF5B700) else DECK_BORDER, RoundedCornerShape(4.dp))
                                .clickable {
                                    solos[ch] = !solos[ch]
                                    val anySolo = solos.any { it }
                                    for (k in 0 until 8) {
                                        mutes[k] = anySolo && !solos[k]
                                        pushChannel(k)
                                    }
                                }
                                .padding(vertical = 3.dp)
                                .testTag("mixer-solo-${ch + 1}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText("S", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = if (solos[ch]) Color(0xFFF5B700) else pal.textMuted))
                        }
                    }
                    // PAN stepper (L63..C..R63)
                    val panTxt = when {
                        pans[ch] < 64 -> "L${64 - pans[ch]}"
                        pans[ch] > 64 -> "R${pans[ch] - 64}"
                        else -> "C"
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(pal.oled)
                            .clickable {
                                pans[ch] = when {
                                    pans[ch] == 64 -> 16
                                    pans[ch] < 64 -> 112
                                    else -> 64
                                }
                                pushChannel(ch)
                            }
                            .padding(vertical = 2.dp)
                            .testTag("mixer-pan-${ch + 1}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(panTxt, style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = pal.textMuted))
                    }
                    // Compact REV send toggle
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(pal.oled)
                            .clickable {
                                revSends[ch] = (revSends[ch] + 32) % 128
                                pushChannel(ch)
                            }
                            .padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("R${revSends[ch]}", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = pal.textMuted))
                    }
                }
            }
        }
        // v5.33 Live MC Vocal Bus + Master Vinyl Sim strip
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(pal.keycapTop)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                "MC BUS",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = accent),
            )
            DeckMiniBtn("MIC LIVE", "mixer-mic-live", active = micLive.intValue != 0, accent = Color(0xFFFF5E5E)) {
                micLive.intValue = if (micLive.intValue == 0) 1 else 0
                pushMicBus()
            }
            DeckMiniBtn("HTUNE", "mixer-mic-htune", active = micHtune.intValue != 0, accent = accent) {
                micHtune.intValue = if (micHtune.intValue == 0) 1 else 0
                pushMicBus()
            }
            DeckMiniBtn("THROW", "mixer-mic-throw", active = micThrow.intValue != 0, accent = Color(0xFFF5B700)) {
                micThrow.intValue = if (micThrow.intValue == 0) 1 else 0
                pushMicBus()
            }
            DeckMiniBtn("VINYL", "mixer-master-vinyl", active = vinylOn.intValue != 0, accent = Color(0xFFC084FC)) {
                vinylOn.intValue = if (vinylOn.intValue == 0) 1 else 0
                pushVinyl()
            }
        }
    }
}
