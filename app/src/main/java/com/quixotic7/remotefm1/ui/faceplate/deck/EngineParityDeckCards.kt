// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.48 Engine Parity Deck Cards: #17 WSEQ, #13 SLICE, #57 SEEDS, #22 VECTOR,
// #7 TONEWHEEL (9 drawbars + C/V + Leslie), #75 SUBHARM (4 independent dividers 1..16).
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed

private val B3_FOOTAGES = listOf("16'", "5⅓'", "8'", "4'", "2⅔'", "2'", "1⅗'", "1⅓'", "1'")
private val B3_CV_LABELS = listOf("AUTO", "OFF", "V1", "V2", "V3", "C1", "C2", "C3")
private val B3_MIC_LABELS = listOf("AUTO", "CLOSE", "MID", "FAR")
private val WSEQ_DIVS = listOf("1X", "/2", "/3", "/4", "X2", "X3", "X4", "FREE")
private val WSEQ_XF = listOf("LIN", "EXP", "LOG", "EQP")
private val SEEDS_LOOPS = listOf("ONCE", "LOOP", "PING")
private val SEEDS_ENVS = listOf("CLOUD", "PLUCK", "SWELL", "SPARK")

@Composable
internal fun TonewheelDrawbarDeckCard(ui: FaceplateUi, feed: PanelFeed, accent: Color) {
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.b3State
    LaunchedEffect(trk) { feed.sysexToFirmware(V548ParitySysEx.b3Get(trk)) }

    fun push(next: TonewheelB3UiState) {
        ui.b3State = next
        feed.sysexToFirmware(V548ParitySysEx.b3Set(trk, next.customEn, next.bars, next.cvOverride, next.leslieMic))
    }

    DeckRackModule(
        title = "#7 TONEWHEEL · 9 DRAWBARS · C/V · LESLIE MIC",
        accent = accent,
        ledOn = st.customEn,
        headerTrailing = {
            DeckMiniBtn(if (st.customEn) "CUSTOM: ON" else "PRESET REG", "b3-custom-en", active = st.customEn, accent = accent) {
                push(st.copy(customEn = !st.customEn))
            }
        },
    ) {
        for (row in 0..2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0..2) {
                    val idx = row * 3 + c
                    val lv = st.bars.getOrElse(idx) { 0 }.coerceIn(0, 8)
                    Column(Modifier.weight(1f)) {
                        DeckSliderRow(B3_FOOTAGES[idx], lv, 0f..8f, "$lv", accent, "b3-bar-$idx", defaultValue = if (idx < 3) 8 else 0) { nv ->
                            val upd = st.bars.toMutableList()
                            while (upd.size < 9) upd.add(0)
                            upd[idx] = nv
                            push(st.copy(customEn = true, bars = upd))
                        }
                    }
                }
            }
        }
        DeckSegmentedRow("C/V", B3_CV_LABELS, st.cvOverride.coerceIn(0, 7), "b3-cv", accent, compactTitleWidth = true) {
            push(st.copy(customEn = true, cvOverride = it))
        }
        DeckSegmentedRow("Leslie", B3_MIC_LABELS, st.leslieMic.coerceIn(0, 3), "b3-mic", DECK_ACCENT_MOD, compactTitleWidth = true) {
            push(st.copy(customEn = true, leslieMic = it))
        }
    }
}

@Composable
internal fun SubharmDivDeckCard(ui: FaceplateUi, feed: PanelFeed, accent: Color) {
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.subharmState
    LaunchedEffect(trk) { feed.sysexToFirmware(V548ParitySysEx.subharmGet(trk)) }

    fun push(next: SubharmDivUiState) {
        ui.subharmState = next
        feed.sysexToFirmware(V548ParitySysEx.subharmSet(trk, next.customEn, next.divs, next.lvls))
    }

    DeckRackModule(
        title = "#75 SUBHARM · 4 INDEPENDENT DIVIDERS (1..16)",
        accent = accent,
        ledOn = st.customEn,
        headerTrailing = {
            DeckMiniBtn(if (st.customEn) "CUSTOM: ON" else "DIV SET", "subh-custom-en", active = st.customEn, accent = accent) {
                push(st.copy(customEn = !st.customEn))
            }
        },
    ) {
        for (k in 0 until 4) {
            val dv = st.divs.getOrElse(k) { 2 }.coerceIn(1, 16)
            val lv = st.lvls.getOrElse(k) { 100 }.coerceIn(0, 127)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    DeckSliderRow("S${k + 1} ÷N", dv, 1f..16f, "/$dv", accent, "subh-div-$k", defaultValue = listOf(2, 3, 4, 6)[k]) { nd ->
                        val d = st.divs.toMutableList(); while (d.size < 4) d.add(2)
                        d[k] = nd
                        push(st.copy(customEn = true, divs = d))
                    }
                }
                Column(Modifier.weight(1f)) {
                    DeckSliderRow("S${k + 1} LVL", lv, 0f..127f, "$lv%", DECK_ACCENT_MOD, "subh-lvl-$k", defaultValue = 100) { nl ->
                        val l = st.lvls.toMutableList(); while (l.size < 4) l.add(100)
                        l[k] = nl
                        push(st.copy(customEn = true, lvls = l))
                    }
                }
            }
        }
    }
}

@Composable
internal fun WseqDeepDeckCard(ui: FaceplateUi, feed: PanelFeed, accent: Color) {
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.wseqState
    LaunchedEffect(trk) {
        feed.sysexToFirmware(V548ParitySysEx.wseqGetCfg(trk, st.usrIdx))
        feed.sysexToFirmware(V548ParitySysEx.wseqGetStep(trk, st.usrIdx, st.stepIdx))
    }

    DeckRackModule(title = "#17 WSEQ · USER SEQUENCES (USR1–USR4)", accent = accent, ledOn = true) {
        DeckSegmentedRow("USR", listOf("USR1", "USR2", "USR3", "USR4"), st.usrIdx.coerceIn(0, 3), "wseq-usr", accent, compactTitleWidth = true) { u ->
            ui.wseqState = st.copy(usrIdx = u)
            feed.sysexToFirmware(V548ParitySysEx.wseqGetCfg(trk, u))
            feed.sysexToFirmware(V548ParitySysEx.wseqGetStep(trk, u, st.stepIdx))
        }
        DeckSegmentedRow("Sync", WSEQ_DIVS, st.syncDiv.coerceIn(0, 7), "wseq-div", DECK_ACCENT_SEQ, compactTitleWidth = true) { dv ->
            ui.wseqState = st.copy(syncDiv = dv)
            feed.sysexToFirmware(V548ParitySysEx.wseqSetCfg(trk, st.usrIdx, st.seqLen, dv))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                DeckSliderRow("LEN", st.seqLen.coerceIn(1, 16), 1f..16f, "${st.seqLen}", accent, "wseq-len", defaultValue = 16) { nl ->
                    ui.wseqState = st.copy(seqLen = nl)
                    feed.sysexToFirmware(V548ParitySysEx.wseqSetCfg(trk, st.usrIdx, nl, st.syncDiv))
                }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow("STEP", st.stepIdx + 1, 1f..16f, "${st.stepIdx + 1}", accent, "wseq-step", defaultValue = 1) { ns ->
                    val si = (ns - 1).coerceIn(0, 15)
                    ui.wseqState = st.copy(stepIdx = si)
                    feed.sysexToFirmware(V548ParitySysEx.wseqGetStep(trk, st.usrIdx, si))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                DeckSliderRow("SEMI", st.semi.coerceIn(-24, 24), -24f..24f, "${st.semi}", accent, "wseq-semi", defaultValue = 0) { sm ->
                    ui.wseqState = st.copy(semi = sm)
                    feed.sysexToFirmware(V548ParitySysEx.wseqSetStep(trk, st.usrIdx, st.stepIdx, st.wave, sm, st.lvl, st.xfShape, st.durQ4))
                }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow("LVL", st.lvl.coerceIn(0, 15), 0f..15f, "${st.lvl}", accent, "wseq-lvl", defaultValue = 12) { lv ->
                    ui.wseqState = st.copy(lvl = lv)
                    feed.sysexToFirmware(V548ParitySysEx.wseqSetStep(trk, st.usrIdx, st.stepIdx, st.wave, st.semi, lv, st.xfShape, st.durQ4))
                }
            }
        }
        DeckSegmentedRow("XF", WSEQ_XF, st.xfShape.coerceIn(0, 3), "wseq-xf", accent, compactTitleWidth = true) { xf ->
            ui.wseqState = st.copy(xfShape = xf)
            feed.sysexToFirmware(V548ParitySysEx.wseqSetStep(trk, st.usrIdx, st.stepIdx, st.wave, st.semi, st.lvl, xf, st.durQ4))
        }
    }
}

@Composable
internal fun SliceProDeckCard(ui: FaceplateUi, feed: PanelFeed, accent: Color) {
    val trk = ui.activePart.coerceIn(0, 7)
    var slIdx by remember(trk) { mutableIntStateOf(0) }
    var pitch by remember(trk) { mutableIntStateOf(0) }
    var gain by remember(trk) { mutableIntStateOf(100) }
    var rev by remember(trk) { mutableIntStateOf(0) }
    var choke by remember(trk) { mutableIntStateOf(0) }
    var tlock by remember(trk) { mutableIntStateOf(0) }
    var lazyArm by remember(trk) { mutableIntStateOf(0) }

    fun pushSlice() {
        val f = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 37, 6, trk.toByte(), slIdx.toByte(), (pitch + 24).coerceIn(0, 48).toByte(), gain.toByte(), rev.toByte(), choke.toByte(), tlock.toByte(), 0xF7.toByte())
        feed.sysexToFirmware(f)
    }

    DeckRackModule(title = "#13 SLICE · PER-SLICE EDIT, TIME-LOCK & LAZY CHOP", accent = accent, ledOn = tlock != 0 || lazyArm != 0) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                DeckSliderRow("SLICE", slIdx + 1, 1f..32f, "${slIdx + 1}", accent, "slice-idx", defaultValue = 1) { slIdx = it - 1 }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow("PITCH", pitch, -24f..24f, "${pitch}st", accent, "slice-pitch", defaultValue = 0) { pitch = it; pushSlice() }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow("GAIN", gain, 0f..127f, "$gain", accent, "slice-gain", defaultValue = 100) { gain = it; pushSlice() }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DeckMiniBtn(if (rev != 0) "REV: ON" else "REV: OFF", "slice-rev", active = rev != 0, accent = accent, modifier = Modifier.weight(1f)) { rev = if (rev == 0) 1 else 0; pushSlice() }
            DeckMiniBtn("CHOKE $choke", "slice-choke", active = choke > 0, accent = accent, modifier = Modifier.weight(1f)) { choke = (choke + 1) % 5; pushSlice() }
            DeckMiniBtn(if (tlock != 0) "TLOCK: ON" else "TLOCK: OFF", "slice-tlock", active = tlock != 0, accent = DECK_ACCENT_MOD, modifier = Modifier.weight(1f)) { tlock = if (tlock == 0) 1 else 0; pushSlice() }
            DeckMiniBtn(if (lazyArm != 0) "LAZY ARM" else "LAZY OFF", "slice-lazy", active = lazyArm != 0, accent = DECK_ACCENT_SEQ, modifier = Modifier.weight(1f)) {
                lazyArm = if (lazyArm == 0) 1 else 0
                feed.sysexToFirmware(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 37, 7, trk.toByte(), lazyArm.toByte(), 0xF7.toByte()))
            }
            DeckMiniBtn("TAP CHOP", "slice-tap", active = lazyArm != 0, accent = DECK_ACCENT_SEQ, modifier = Modifier.weight(1f)) {
                feed.sysexToFirmware(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 37, 7, trk.toByte(), 2, 0xF7.toByte()))
            }
        }
    }
}

@Composable
internal fun VectorEnvDeckCard(ui: FaceplateUi, feed: PanelFeed, accent: Color) {
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.vectorEnvState
    var stage by remember(trk) { mutableIntStateOf(0) }
    LaunchedEffect(trk) { feed.sysexToFirmware(V548ParitySysEx.vectorGet(trk)) }

    fun push(next: VectorEnvUiState) {
        ui.vectorEnvState = next
        feed.sysexToFirmware(V548ParitySysEx.vectorSet(trk, next.enabled, next.loopMode, next.xs, next.ys, next.ms))
    }

    DeckRackModule(
        title = "#22 VECTOR · 4-STAGE XY ENVELOPE",
        accent = accent,
        ledOn = st.enabled,
        headerTrailing = {
            DeckMiniBtn(if (st.enabled) "ENV4: ON" else "ENV4: AUTO", "vec-env-en", active = st.enabled, accent = accent) {
                push(st.copy(enabled = !st.enabled))
            }
        },
    ) {
        DeckSegmentedRow("Loop", SEEDS_LOOPS, st.loopMode.coerceIn(0, 2), "vec-loop", accent, compactTitleWidth = true) { push(st.copy(loopMode = it)) }
        DeckSegmentedRow("Stage", listOf("S1", "S2", "S3", "S4"), stage, "vec-stage", accent, compactTitleWidth = true) { stage = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                DeckSliderRow("X", st.xs.getOrElse(stage) { 0 }, -64f..63f, "${st.xs.getOrElse(stage) { 0 }}", accent, "vec-x", defaultValue = 0) { nx ->
                    val upd = st.xs.toMutableList(); while (upd.size < 4) upd.add(0); upd[stage] = nx
                    push(st.copy(enabled = true, xs = upd))
                }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow("Y", st.ys.getOrElse(stage) { 0 }, -64f..63f, "${st.ys.getOrElse(stage) { 0 }}", accent, "vec-y", defaultValue = 0) { ny ->
                    val upd = st.ys.toMutableList(); while (upd.size < 4) upd.add(0); upd[stage] = ny
                    push(st.copy(enabled = true, ys = upd))
                }
            }
            Column(Modifier.weight(1f)) {
                DeckSliderRow("MS", st.ms.getOrElse(stage) { 300 }, 10f..4000f, "${st.ms.getOrElse(stage) { 300 }}ms", DECK_ACCENT_MOD, "vec-ms", defaultValue = 320) { nm ->
                    val upd = st.ms.toMutableList(); while (upd.size < 4) upd.add(300); upd[stage] = nm
                    push(st.copy(enabled = true, ms = upd))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeedsDeepDeckCardV2(ui: FaceplateUi, feed: PanelFeed, accent: Color) {
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.seedsState
    LaunchedEffect(trk) {
        feed.sysexToFirmware(V548ParitySysEx.seedsGetCfg(trk))
        feed.sysexToFirmware(V548ParitySysEx.seedsGetWp(trk, st.wpIdx))
    }

    fun pushTraj(next: SeedsCfgUiState) {
        ui.seedsState = next
        feed.sysexToFirmware(V548ParitySysEx.seedsSetTrajEnv(trk, next.autoTraj, next.loopMode, next.envMode, next.decay, next.spread, next.wpMs))
    }

    fun pushWp(next: SeedsCfgUiState) {
        ui.seedsState = next
        feed.sysexToFirmware(V548ParitySysEx.seedsSetWp(trk, next.wpIdx, next.wpRatios, next.wpAmps, next.wpModDepth, next.wpColor))
    }

    DeckRackModule(
        title = "#57 SEEDS · 4-WAYPOINT TRAJECTORY & SEED ENV",
        accent = accent,
        ledOn = st.autoTraj || st.customWpEn,
        headerTrailing = {
            DeckMiniBtn(if (st.autoTraj) "TRAJ: ON" else "TRAJ: MAN", "seeds-traj", active = st.autoTraj, accent = accent) {
                pushTraj(st.copy(autoTraj = !st.autoTraj))
            }
        },
    ) {
        DeckSegmentedRow("Loop", SEEDS_LOOPS, st.loopMode.coerceIn(0, 2), "seeds-loop", accent, compactTitleWidth = true) { pushTraj(st.copy(loopMode = it)) }
        DeckSegmentedRow("Env", SEEDS_ENVS, st.envMode.coerceIn(0, 3), "seeds-env", DECK_ACCENT_ENV, compactTitleWidth = true) { pushTraj(st.copy(envMode = it)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) { DeckSliderRow("DECAY", st.decay, 0f..127f, "${st.decay}", accent, "seeds-dec", defaultValue = 64) { pushTraj(st.copy(decay = it)) } }
            Column(Modifier.weight(1f)) { DeckSliderRow("SPREAD", st.spread, 0f..127f, "${st.spread}", DECK_ACCENT_MOD, "seeds-sprd", defaultValue = 64) { pushTraj(st.copy(spread = it)) } }
        }
        DeckSegmentedRow("WP", listOf("WP1", "WP2", "WP3", "WP4"), st.wpIdx.coerceIn(0, 3), "seeds-wp", accent, compactTitleWidth = true) { wi ->
            ui.seedsState = st.copy(wpIdx = wi)
            feed.sysexToFirmware(V548ParitySysEx.seedsGetWp(trk, wi))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                val ms = st.wpMs.getOrElse(st.wpIdx) { 400 }
                DeckSliderRow("WP MS", ms, 20f..4000f, "${ms}ms", accent, "seeds-wpms", defaultValue = 480) { nm ->
                    val upd = st.wpMs.toMutableList(); while (upd.size < 4) upd.add(400); upd[st.wpIdx] = nm
                    pushTraj(st.copy(wpMs = upd))
                }
            }
            Column(Modifier.weight(1f)) { DeckSliderRow("MOD", st.wpModDepth, 0f..127f, "${st.wpModDepth}", accent, "seeds-wpmod", defaultValue = 40) { pushWp(st.copy(wpModDepth = it)) } }
            Column(Modifier.weight(1f)) { DeckSliderRow("COLOR", st.wpColor, 0f..127f, "${st.wpColor}", DECK_ACCENT_FLT, "seeds-wpcol", defaultValue = 64) { pushWp(st.copy(wpColor = it)) } }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (k in 0 until 4) {
                val r = st.wpRatios.getOrElse(k) { 32 }
                val a = st.wpAmps.getOrElse(k) { 96 }
                DeckMiniBtn("O${k + 1} R:$r A:$a", "seeds-o$k", active = a > 0, accent = accent) {
                    val nr = st.wpRatios.toMutableList(); while (nr.size < 4) nr.add(32); nr[k] = (nr[k] + 12) % 128
                    pushWp(st.copy(customWpEn = true, wpRatios = nr))
                }
            }
        }
    }
}
