// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.31 CROSS-MORPH Floating Drawer — Real-time Same-Engine & Cross-Engine Morphing (Track A <-> Track B).
// Thin-host compliant: ZERO DSP/morphing math in Kotlin; delegates strictly to core via ED_CRV op 97 / PanelFeed.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal object CrossMorphSpec {
    val MODE_LABELS = listOf("EQ-PWR", "SPEC-4B", "WASSER-OT", "X-VOC")
    val TRAJ_LABELS = listOf("MANUAL", "PING-PONG", "SINE", "NOTE ABA")

    fun encodeSysEx(
        en: Boolean,
        ta: Int,
        tb: Int,
        mode: Int,
        traj: Int,
        mirror: Boolean,
        pos: Int,
        rate: Int,
        depth: Int,
    ): ByteArray = byteArrayOf(
        0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 97, 1,
        if (en) 1 else 0,
        ta.coerceIn(0, 7).toByte(),
        tb.coerceIn(0, 7).toByte(),
        mode.coerceIn(0, 3).toByte(),
        traj.coerceIn(0, 3).toByte(),
        if (mirror) 1 else 0,
        pos.coerceIn(0, 127).toByte(),
        rate.coerceIn(0, 127).toByte(),
        depth.coerceIn(0, 127).toByte(),
        0xF7.toByte(),
    )
}

@Composable
internal fun CrossMorphDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val pal = LocalDeckTheme.current
    var enabled by remember { mutableStateOf(false) }
    var trkA by remember { mutableIntStateOf(ui.activePart.coerceIn(0, 7)) }
    var trkB by remember { mutableIntStateOf(((ui.activePart + 1) % 8).coerceIn(0, 7)) }
    var mode by remember { mutableIntStateOf(2) } // WASSER-OT default for flagship morphing
    var traj by remember { mutableIntStateOf(1) } // PING-PONG A<->B
    var mirror by remember { mutableStateOf(true) }
    var pos by remember { mutableIntStateOf(64) }
    var rate by remember { mutableIntStateOf(44) }
    var depth by remember { mutableIntStateOf(127) }

    fun push() {
        val rc = feed.xmorphSet(enabled, trkA, trkB, mode, traj, mirror, pos, rate, depth)
        if (rc < 0) {
            feed.sysexToFirmware(CrossMorphSpec.encodeSysEx(enabled, trkA, trkB, mode, traj, mirror, pos, rate, depth))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.bay)
            .border(1.dp, pal.border, RoundedCornerShape(10.dp))
            .padding(12.dp)
            .testTag("cross-morph-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    "CROSS-MORPH · TRACK A ↔ TRACK B",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = pal.textPrimary),
                )
                BasicText(
                    "Same- or cross-engine continuous morphing (e.g. Electric Guitar ↔ Strings ↔ Percussion)",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 11.sp, color = pal.textMuted),
                )
            }
            DeckMiniBtn(
                label = if (enabled) "ACTIVE" else "BYPASS",
                tag = "xmorph-enable",
                active = enabled,
                accent = Color(0xFF2DD4BF),
            ) {
                enabled = !enabled
                push()
            }
        }

        // Visual trajectory preview
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(pal.oled)
                .border(1.dp, pal.border, RoundedCornerShape(6.dp)),
        ) {
            val w = size.width
            val h = size.height
            val path = Path()
            val steps = 64
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val yNorm = when (traj) {
                    1 -> if (u < 0.5f) u * 2f else 2f - u * 2f
                    2 -> 0.5f - 0.5f * cos(2.0 * PI * u).toFloat()
                    3 -> sin(PI * u).toFloat()
                    else -> pos / 127f
                } * (depth / 127f)
                val x = 8f + u * (w - 16f)
                val y = h - 7f - yNorm * (h - 14f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawLine(pal.border, Offset(8f, h * 0.5f), Offset(w - 8f, h * 0.5f), strokeWidth = 1f)
            drawPath(path, if (enabled) accent else pal.textMuted, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText("SOURCE TRACK A", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = pal.textMuted))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (t in 0..7) {
                        DeckMiniBtn("T${t + 1}", "xmorph-a-$t", active = trkA == t, accent = accent, modifier = Modifier.weight(1f)) {
                            trkA = t
                            if (trkB == trkA) trkB = (trkA + 1) % 8
                            push()
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText("TARGET TRACK B (AUTO-ENABLED)", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = pal.textMuted))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (t in 0..7) {
                        DeckMiniBtn("T${t + 1}", "xmorph-b-$t", active = trkB == t, accent = Color(0xFF2DD4BF), modifier = Modifier.weight(1f)) {
                            if (t != trkA) {
                                trkB = t
                                push()
                            }
                        }
                    }
                }
            }
        }

        DeckSegmentedRow("Mode", CrossMorphSpec.MODE_LABELS, mode, "xmorph-mode", accent, compactTitleWidth = true) {
            mode = it
            push()
        }
        DeckSegmentedRow("Traj", CrossMorphSpec.TRAJ_LABELS, traj, "xmorph-traj", Color(0xFF2DD4BF), compactTitleWidth = true) {
            traj = it
            push()
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckHardwareKnob("POS A↔B", pos, 0f..127f, "${(pos * 100) / 127}%", accent, "xmorph-pos", defaultValue = 64, knobSize = 40.dp, modifier = Modifier.weight(1f)) {
                pos = it
                push()
            }
            DeckHardwareKnob("RATE", rate, 0f..127f, "$rate", Color(0xFF2DD4BF), "xmorph-rate", defaultValue = 44, knobSize = 40.dp, modifier = Modifier.weight(1f)) {
                rate = it
                push()
            }
            DeckHardwareKnob("DEPTH", depth, 0f..127f, "${(depth * 100) / 127}%", accent, "xmorph-depth", defaultValue = 127, knobSize = 40.dp, modifier = Modifier.weight(1f)) {
                depth = it
                push()
            }
            DeckMiniBtn(
                label = if (mirror) "MIDI MIRROR ON" else "MIDI MIRROR OFF",
                tag = "xmorph-mirror",
                active = mirror,
                accent = accent,
                modifier = Modifier.weight(1.2f),
            ) {
                mirror = !mirror
                push()
            }
        }
    }
}
