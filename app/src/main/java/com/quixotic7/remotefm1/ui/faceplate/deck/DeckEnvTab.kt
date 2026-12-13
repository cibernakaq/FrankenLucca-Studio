// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 3 (3 · ENV):
//   - Interactive visual DAHDSR Envelope Canvas (Amp Env, Mod Env, MSEG, and HYPER8 13-Env: OP 1..8 / GRP 1..5 via op 90 sub 2)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.Hyper8V2GrpEnvUiState
import com.quixotic7.remotefm1.ui.faceplate.Hyper8V2OpUiState
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val ENV_TARGETS = listOf(
    "AMP ENV", "MOD ENV", "MSEG",
    "H8 OP1", "H8 OP2", "H8 OP3", "H8 OP4", "H8 OP5", "H8 OP6", "H8 OP7", "H8 OP8",
    "H8 GRP1", "H8 GRP2", "H8 GRP3", "H8 GRP4", "H8 GRP5",
)

private val H8_GRP_DSTS = listOf("NONE", "FLT1", "FLT2", "PTCH", "FM", "FOLD", "PAN")

@Composable
internal fun DeckEnvTab(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val h8 = ui.hyper8V2State
    var targetIdx by remember { mutableIntStateOf(0) } // 0=AMP, 1=MOD, 2=MSEG, 3..10=OP1..8, 11..15=GRP1..5

    var ampDly by remember { mutableIntStateOf(0) }
    var ampAtk by remember { mutableIntStateOf(12) }
    var ampHold by remember { mutableIntStateOf(8) }
    var ampDec by remember { mutableIntStateOf(48) }
    var ampSus by remember { mutableIntStateOf(96) }
    var ampRel by remember { mutableIntStateOf(42) }

    var modDly by remember { mutableIntStateOf(0) }
    var modAtk by remember { mutableIntStateOf(24) }
    var modHold by remember { mutableIntStateOf(10) }
    var modDec by remember { mutableIntStateOf(64) }
    var modSus by remember { mutableIntStateOf(52) }
    var modRel by remember { mutableIntStateOf(56) }

    val envVals = when (targetIdx) {
        0 -> intArrayOf(ampDly, ampAtk, ampHold, ampDec, ampSus, ampRel)
        1, 2 -> intArrayOf(modDly, modAtk, modHold, modDec, modSus, modRel)
        in 3..10 -> {
            val op = h8.ops.getOrElse(targetIdx - 3) { Hyper8V2OpUiState() }
            intArrayOf(op.delay, op.atk, op.hold, op.dec, op.sus, op.rel)
        }
        else -> {
            val grp = h8.grpEnvs.getOrElse(targetIdx - 11) { Hyper8V2GrpEnvUiState() }
            intArrayOf(grp.delay, grp.atk, grp.hold, grp.dec, grp.sus, grp.rel)
        }
    }
    val curDly = envVals[0]
    val curAtk = envVals[1]
    val curHold = envVals[2]
    val curDec = envVals[3]
    val curSus = envVals[4]
    val curRel = envVals[5]

    fun applyStage(dly: Int = curDly, atk: Int = curAtk, hold: Int = curHold, dec: Int = curDec, sus: Int = curSus, rel: Int = curRel) {
        when (targetIdx) {
            0 -> {
                ampDly = dly; ampAtk = atk; ampHold = hold; ampDec = dec; ampSus = sus; ampRel = rel
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(16, atk))
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(17, dec))
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(18, sus))
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(19, rel))
            }
            1, 2 -> {
                modDly = dly; modAtk = atk; modHold = hold; modDec = dec; modSus = sus; modRel = rel
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E0, atk))
                feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E1, dec))
            }
            in 3..10 -> {
                val oi = targetIdx - 3
                val nextOps = h8.ops.toMutableList()
                nextOps[oi] = nextOps[oi].copy(delay = dly, atk = atk, hold = hold, dec = dec, sus = sus, rel = rel)
                ui.hyper8V2State = h8.copy(ops = nextOps)
            }
            in 11..15 -> {
                val gi = targetIdx - 11
                val cur = h8.grpEnvs.getOrElse(gi) { Hyper8V2GrpEnvUiState() }
                val nextGrp = cur.copy(delay = dly, atk = atk, hold = hold, dec = dec, sus = sus, rel = rel)
                val nextList = h8.grpEnvs.toMutableList().apply { set(gi, nextGrp) }
                ui.hyper8V2State = h8.copy(grpEnvs = nextList)
                feed.sysexToFirmware(
                    WorkstationSysEx.hyper8V2SetGrpEnv(
                        trk = trk,
                        grpIdx = gi,
                        delay = nextGrp.delay,
                        atk = nextGrp.atk,
                        hold = nextGrp.hold,
                        dec = nextGrp.dec,
                        sus = nextGrp.sus,
                        rel = nextGrp.rel,
                        amt = nextGrp.amt,
                        dst = nextGrp.dst,
                        velSens = nextGrp.velSens,
                    )
                )
            }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DeckCard {
            DeckSectionHeader("ENVELOPE TARGETS · DAHDSR + 13-ENV", DECK_CYAN)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ENV_TARGETS.forEachIndexed { idx, label ->
                    val active = targetIdx == idx
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) DECK_CYAN else Palette.sheetRaised)
                            .border(1.dp, if (active) DECK_CYAN else Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) { targetIdx = idx }
                            .padding(horizontal = 10.dp)
                            .testTag("env-target-$idx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(9.5f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Visual DAHDSR Curve Canvas
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF090D12))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
                    .testTag("deck-env-canvas"),
            ) {
                val w = size.width
                val h = size.height
                val padX = 12f
                val padY = 14f
                val innerW = (w - 2f * padX).coerceAtLeast(1f)
                val innerH = (h - 2f * padY).coerceAtLeast(1f)
                val baseY = padY + innerH
                val topY = padY

                for (g in 1..3) {
                    val gy = padY + innerH * g / 4f
                    drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, gy), Offset(w, gy), 1f)
                }

                val wDly = (curDly / 127f) * 0.14f
                val wAtk = 0.04f + (curAtk / 127f) * 0.22f
                val wHold = (curHold / 127f) * 0.14f
                val wDec = 0.04f + (curDec / 127f) * 0.22f
                val wSus = 0.16f
                val wRel = 0.04f + (curRel / 127f) * 0.24f
                val totalW = (wDly + wAtk + wHold + wDec + wSus + wRel).coerceAtLeast(0.01f)

                val x0 = padX
                val x1 = x0 + (wDly / totalW) * innerW
                val x2 = x1 + (wAtk / totalW) * innerW
                val x3 = x2 + (wHold / totalW) * innerW
                val x4 = x3 + (wDec / totalW) * innerW
                val x5 = x4 + (wSus / totalW) * innerW
                val x6 = (x5 + (wRel / totalW) * innerW).coerceAtMost(padX + innerW)
                val susY = baseY - (curSus / 127f) * innerH

                val fillPath = Path().apply {
                    moveTo(x0, baseY)
                    lineTo(x1, baseY)
                    lineTo(x2, topY)
                    lineTo(x3, topY)
                    lineTo(x4, susY)
                    lineTo(x5, susY)
                    lineTo(x6, baseY)
                    close()
                }
                drawPath(
                    fillPath,
                    Brush.verticalGradient(listOf(DECK_CYAN.copy(alpha = 0.34f), DECK_CYAN.copy(alpha = 0.03f))),
                )

                val strokePath = Path().apply {
                    moveTo(x0, baseY)
                    lineTo(x1, baseY)
                    lineTo(x2, topY)
                    lineTo(x3, topY)
                    lineTo(x4, susY)
                    lineTo(x5, susY)
                    lineTo(x6, baseY)
                }
                drawPath(strokePath, DECK_CYAN, style = Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))

                for ((px, py) in listOf(x1 to baseY, x2 to topY, x3 to topY, x4 to susY, x5 to susY, x6 to baseY)) {
                    drawCircle(Color(0xFF090D12), radius = 4.8f, center = Offset(px, py))
                    drawCircle(accent, radius = 3.2f, center = Offset(px, py))
                }
            }

            DeckSliderRow("Delay", curDly, 0f..127f, "$curDly", DECK_CYAN, "env-delay") { applyStage(dly = it) }
            DeckSliderRow("Attack", curAtk, 0f..127f, "$curAtk", DECK_CYAN, "env-atk") { applyStage(atk = it) }
            DeckSliderRow("Hold", curHold, 0f..127f, "$curHold", DECK_CYAN, "env-hold") { applyStage(hold = it) }
            DeckSliderRow("Decay", curDec, 0f..127f, "$curDec", accent, "env-dec") { applyStage(dec = it) }
            DeckSliderRow("Sustain", curSus, 0f..127f, "$curSus", accent, "env-sus") { applyStage(sus = it) }
            DeckSliderRow("Release", curRel, 0f..127f, "$curRel", Palette.orange, "env-rel") { applyStage(rel = it) }

            if (targetIdx in 11..15) {
                val gi = targetIdx - 11
                val grp = h8.grpEnvs.getOrElse(gi) { Hyper8V2GrpEnvUiState() }
                fun pushGrp(nextGrp: Hyper8V2GrpEnvUiState) {
                    val nextList = h8.grpEnvs.toMutableList().apply { set(gi, nextGrp) }
                    ui.hyper8V2State = h8.copy(grpEnvs = nextList)
                    feed.sysexToFirmware(
                        WorkstationSysEx.hyper8V2SetGrpEnv(
                            trk = trk,
                            grpIdx = gi,
                            delay = nextGrp.delay,
                            atk = nextGrp.atk,
                            hold = nextGrp.hold,
                            dec = nextGrp.dec,
                            sus = nextGrp.sus,
                            rel = nextGrp.rel,
                            amt = nextGrp.amt,
                            dst = nextGrp.dst,
                            velSens = nextGrp.velSens,
                        )
                    )
                }
                DeckSegmentedRow("Grp Dest", H8_GRP_DSTS, grp.dst.coerceIn(0, 6), "env-grp-dst", Palette.orange) {
                    pushGrp(grp.copy(dst = it))
                }
                DeckSliderRow(
                    "Grp Amt",
                    grp.amt,
                    -64f..63f,
                    grp.amt.let { if (it > 0) "+$it" else "$it" },
                    Palette.orange,
                    "env-grp-amt",
                ) { pushGrp(grp.copy(amt = it)) }
                DeckSliderRow("Vel Sens", grp.velSens, 0f..127f, "${grp.velSens}", DECK_CYAN, "env-grp-vel") {
                    pushGrp(grp.copy(velSens = it))
                }
            }
        }
    }
}
