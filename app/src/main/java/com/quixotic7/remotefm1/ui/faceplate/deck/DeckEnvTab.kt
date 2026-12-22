// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 3 (3 · ENV) — Multi-Column Hardware Envelope Cockpit:
//   - Touch-draggable visual DAHDSR Envelope OLED (left bay) + 6-stage hardware fader/encoder bank (right bay)
//   - Supports AMP ENV, MOD ENV, MSEG, and HYPER8 13-Env (OP 1..8 / GRP 1..5 via op 90 sub 2)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.Hyper8V2GrpEnvUiState
import com.quixotic7.remotefm1.ui.faceplate.Hyper8V2OpUiState
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import kotlin.math.roundToInt

private val ENV_TARGETS = listOf(
    "AMP ENV", "MOD ENV", "MSEG",
    "H8 OP1", "H8 OP2", "H8 OP3", "H8 OP4", "H8 OP5", "H8 OP6", "H8 OP7", "H8 OP8",
    "H8 GRP1", "H8 GRP2", "H8 GRP3", "H8 GRP4", "H8 GRP5",
)

private val H8_GRP_DSTS = listOf("NONE", "FLT1", "FLT2", "PTCH", "FM", "FOLD", "PAN")

@Composable
internal fun rememberDeckEnvTabSpec(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean = true,
): DeckGeometryATabSpec {
    val envPhaseState = rememberActiveDeckPhase(isActiveTab = isActiveTab, durationMs = 2800)
    val trk = ui.activePart.coerceIn(0, 7)
    val h8 = ui.hyper8V2State
    var targetIdx by remember(trk) { mutableIntStateOf(0) } // 0=AMP, 1=MOD, 2=MSEG, 3..10=OP1..8, 11..15=GRP1..5

    var ampDly by remember(trk) { mutableIntStateOf(0) }
    var ampAtk by remember(trk) { mutableIntStateOf(12) }
    var ampHold by remember(trk) { mutableIntStateOf(8) }
    var ampDec by remember(trk) { mutableIntStateOf(48) }
    var ampSus by remember(trk) { mutableIntStateOf(96) }
    var ampRel by remember(trk) { mutableIntStateOf(42) }

    var modDly by remember(trk) { mutableIntStateOf(0) }
    var modAtk by remember(trk) { mutableIntStateOf(24) }
    var modHold by remember(trk) { mutableIntStateOf(10) }
    var modDec by remember(trk) { mutableIntStateOf(64) }
    var modSus by remember(trk) { mutableIntStateOf(52) }
    var modRel by remember(trk) { mutableIntStateOf(56) }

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
                if (dly != ampDly || hold != ampHold) {
                    ampDly = dly; ampHold = hold
                    feed.sysexToFirmware(WorkstationSysEx.envProSet(trk, 0, dly, hold, 0, 0, 0, false))
                }
                if (atk != ampAtk) { ampAtk = atk; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_ATK, atk)) }
                if (dec != ampDec) { ampDec = dec; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_DEC, dec)) }
                if (sus != ampSus) { ampSus = sus; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_SUS, sus)) }
                if (rel != ampRel) { ampRel = rel; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_REL, rel)) }
            }
            1 -> {
                modDly = dly; modAtk = atk; modHold = hold; modDec = dec; modSus = sus; modRel = rel
                feed.sysexToFirmware(WorkstationSysEx.envProSet(trk, 1, dly, hold, 0, 0, 0, false))
            }
            2 -> {
                modDly = dly; modAtk = atk; modHold = hold; modDec = dec; modSus = sus; modRel = rel
                feed.sysexToFirmware(WorkstationSysEx.msegProSet(trk, 2, atk.coerceIn(0, 127), 0, 7))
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

    val currentTargetIdx by rememberUpdatedState(targetIdx)
    val contextKnobs = listOf(
        DeckContextKnobSpec("DELAY", curDly, defaultValue = 0) { applyStage(dly = it) },
        DeckContextKnobSpec("ATTACK", curAtk, defaultValue = 12) { applyStage(atk = it) },
        DeckContextKnobSpec("HOLD", curHold, defaultValue = 8) { applyStage(hold = it) },
        DeckContextKnobSpec("DECAY", curDec, defaultValue = 48) { applyStage(dec = it) },
        DeckContextKnobSpec("SUSTAIN", curSus, defaultValue = 96) { applyStage(sus = it) },
        DeckContextKnobSpec("RELEASE", curRel, defaultValue = 42) { applyStage(rel = it) },
        DeckContextKnobSpec("ENV2 DLY", modDly, defaultValue = 0) { modDly = it; feed.sysexToFirmware(WorkstationSysEx.envProSet(trk, 1, it, modHold, 0, 0, 0, false)) },
        DeckContextKnobSpec("ENV2 HLD", modHold, defaultValue = 0) { modHold = it; feed.sysexToFirmware(WorkstationSysEx.envProSet(trk, 1, modDly, it, 0, 0, 0, false)) },
    )

    return DeckGeometryATabSpec(
        lcdPageLabel = "LCD: ENV",
        bankATitle = "DAHDSR ATTACK & DECAY",
        bankAContent = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("DELAY", curDly, 0f..127f, "$curDly", accent, "env-delay", defaultValue = 0, knobSize = 31.dp, modifier = Modifier.weight(1f)) { applyStage(dly = it) }
                DeckHardwareKnob("ATTACK", curAtk, 0f..127f, "$curAtk", accent, "env-atk", defaultValue = 12, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(8) }) { applyStage(atk = it) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("HOLD", curHold, 0f..127f, "$curHold", accent, "env-hold", defaultValue = 8, knobSize = 31.dp, modifier = Modifier.weight(1f)) { applyStage(hold = it) }
                DeckHardwareKnob("DECAY", curDec, 0f..127f, "$curDec", DECK_ACCENT_FLT, "env-dec", defaultValue = 48, knobSize = 31.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(9) }) { applyStage(dec = it) }
            }
        },
        bankB1Title = "SUSTAIN, RELEASE & MOD",
        bankB1LedOn = isActiveTab,
        bankB1Content = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                DeckHardwareKnob("SUSTAIN", curSus, 0f..127f, "$curSus", DECK_ACCENT_FLT, "env-sus", defaultValue = 96, knobSize = 44.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(10) }) { applyStage(sus = it) }
                DeckHardwareKnob("RELEASE", curRel, 0f..127f, "$curRel", DECK_ACCENT_SEQ, "env-rel", defaultValue = 42, knobSize = 44.dp, modifier = Modifier.weight(1f), modDeltaProvider = { feed.readDeckModDelta(11) }) { applyStage(rel = it) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("PLUCK", "env-shape-pluck", accent = accent, modifier = Modifier.weight(1f)) {
                    applyStage(dly = 0, atk = 2, hold = 0, dec = 44, sus = 16, rel = 24)
                }
                DeckMiniBtn("PAD", "env-shape-pad", accent = accent, modifier = Modifier.weight(1f)) {
                    applyStage(dly = 4, atk = 58, hold = 12, dec = 72, sus = 98, rel = 74)
                }
                DeckMiniBtn("ORGAN", "env-shape-organ", accent = accent, modifier = Modifier.weight(1f)) {
                    applyStage(dly = 0, atk = 2, hold = 0, dec = 12, sus = 127, rel = 12)
                }
            }
        },
        bankB2Title = if (targetIdx in 11..15) "HYPER8 GRP ${targetIdx - 10} ROUTING" else "DUAL-LFO TRACE & DYNAMICS",
        bankB2LedOn = isActiveTab,
        bankB2Content = {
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
                DeckSegmentedRow("Dest", H8_GRP_DSTS, grp.dst.coerceIn(0, 6), "env-grp-dst", accent, compactTitleWidth = true) {
                    pushGrp(grp.copy(dst = it))
                }
                DeckSliderRow(
                    "Grp Amt",
                    grp.amt,
                    -64f..63f,
                    grp.amt.let { if (it > 0) "+$it" else "$it" },
                    accent,
                    "env-grp-amt",
                ) { pushGrp(grp.copy(amt = it)) }
                DeckSliderRow("Vel Sens", grp.velSens, 0f..127f, "${grp.velSens}", DECK_ACCENT_OSC, "env-grp-vel") {
                    pushGrp(grp.copy(velSens = it))
                }
            } else {
                DeckEnvDualLfoVisualizer(ui = ui, feed = feed, accent = accent, isActiveTab = isActiveTab)
            }
        },
        contextTitle = "LIVE ENVELOPE & DYNAMICS ENCODER STRIP (3 · ENV)",
        contextKnobs = contextKnobs,
        lowerStripContent = {
            DeckRackModule(
                title = "16-TARGET ENVELOPE MATRIX & TOUCH DAHDSR CURVE",
                accent = accent,
                ledOn = isActiveTab,
            ) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ENV_TARGETS.forEachIndexed { idx, label ->
                        DeckMiniBtn(
                            label = label,
                            tag = "env-target-$idx",
                            active = targetIdx == idx,
                            accent = accent,
                        ) { targetIdx = idx }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val oledBg = DECK_OLED
                    Canvas(
                        Modifier
                            .weight(1.1f)
                            .height(106.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DECK_OLED)
                            .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                            .testTag("deck-env-canvas")
                            .pointerInput(currentTargetIdx) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val zone = ((down.position.x / w).coerceIn(0f, 0.99f) * 3f).toInt()
                                    var prev = down.position
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!c.pressed) break
                                        c.consume()
                                        val dx = ((c.position.x - prev.x) / (w * 0.35f) * 127f).roundToInt()
                                        val dy = ((prev.y - c.position.y) / h * 127f).roundToInt()
                                        prev = c.position
                                        when (zone) {
                                            0 -> if (dx != 0) applyStage(atk = (curAtk + dx).coerceIn(0, 127))
                                            1 -> applyStage(
                                                dec = (curDec + dx).coerceIn(0, 127),
                                                sus = (curSus + dy).coerceIn(0, 127),
                                            )
                                            else -> if (dx != 0) applyStage(rel = (curRel + dx).coerceIn(0, 127))
                                        }
                                    }
                                }
                            },
                    ) {
                        val w = size.width
                        val h = size.height
                        val padX = 14f
                        val padY = 12f
                        val innerW = (w - 2f * padX).coerceAtLeast(1f)
                        val innerH = (h - 2f * padY).coerceAtLeast(1f)
                        val baseY = padY + innerH
                        val topY = padY

                        for (g in 1..3) {
                            val gy = padY + innerH * g / 4f
                            drawLine(Color.White.copy(alpha = 0.06f), Offset(padX, gy), Offset(w - padX, gy), 1f)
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

                        for (vx in listOf(x1, x2, x3, x4, x5)) {
                            drawLine(Color.White.copy(alpha = 0.05f), Offset(vx, padY), Offset(vx, baseY), 1f)
                        }

                        val fillPath = Path().apply {
                            moveTo(x0, baseY); lineTo(x1, baseY); lineTo(x2, topY); lineTo(x3, topY)
                            lineTo(x4, susY); lineTo(x5, susY); lineTo(x6, baseY); close()
                        }
                        drawPath(fillPath, Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.02f))))

                        val strokePath = Path().apply {
                            moveTo(x0, baseY); lineTo(x1, baseY); lineTo(x2, topY); lineTo(x3, topY)
                            lineTo(x4, susY); lineTo(x5, susY); lineTo(x6, baseY)
                        }
                        drawPath(strokePath, accent.copy(alpha = 0.30f), style = Stroke(width = 6.0f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(strokePath, accent, style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))

                        for ((px, py) in listOf(x1 to baseY, x2 to topY, x3 to topY, x4 to susY, x5 to susY, x6 to baseY)) {
                            drawCircle(oledBg, radius = 4.5f, center = Offset(px, py))
                            drawCircle(accent, radius = 4.5f, center = Offset(px, py), style = Stroke(1.8f))
                        }
                    }

                    Row(Modifier.weight(0.9f), horizontalArrangement = Arrangement.SpaceEvenly) {
                        DeckVerticalFader("DLY", curDly, 0f..127f, "$curDly", accent, "env-vf-dly", defaultValue = 0, height = 74.dp) { applyStage(dly = it) }
                        DeckVerticalFader("ATK", curAtk, 0f..127f, "$curAtk", accent, "env-vf-atk", defaultValue = 12, height = 74.dp) { applyStage(atk = it) }
                        DeckVerticalFader("HLD", curHold, 0f..127f, "$curHold", accent, "env-vf-hld", defaultValue = 8, height = 74.dp) { applyStage(hold = it) }
                        DeckVerticalFader("DEC", curDec, 0f..127f, "$curDec", DECK_ACCENT_FLT, "env-vf-dec", defaultValue = 48, height = 74.dp) { applyStage(dec = it) }
                        DeckVerticalFader("SUS", curSus, 0f..127f, "$curSus", DECK_ACCENT_FLT, "env-vf-sus", defaultValue = 96, height = 74.dp) { applyStage(sus = it) }
                        DeckVerticalFader("REL", curRel, 0f..127f, "$curRel", DECK_ACCENT_SEQ, "env-vf-rel", defaultValue = 42, height = 74.dp) { applyStage(rel = it) }
                    }
                }
            }
        },
    )
}
