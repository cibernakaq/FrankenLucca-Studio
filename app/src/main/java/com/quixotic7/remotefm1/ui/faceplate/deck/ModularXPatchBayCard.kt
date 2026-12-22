// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.30 Definitive: #88 MODULAR-X Interactive Patchbay (1968 Moog 900 -> 2026 Frontier Eurorack)
// Strictly Thin UI synced bidirectionally with core (ED_CRV op 94 sub 9..13, 18) — zero DSP in Kotlin.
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.ModxCfgUiState
import com.quixotic7.remotefm1.ui.faceplate.ModxCordUiState
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val MODX_SRCS = listOf(
    "OFF", "VCO1", "VCO2", "VCO3", "NOIZ", "FOLD", "RING",
    "S&H", "SVF", "LPG", "ENV1", "ENV2", "LFO1", "LFO2",
    "S960", "RUNG",
)
private val MODX_DSTS = listOf(
    "OFF", "V1FM", "V2FM", "V3FM", "FDIN", "FDAM", "RNA",
    "RNB", "SVIN", "SVCT", "LPIN", "LPST", "VCIN", "VCCV",
    "FBW", "SLIN",
)
private val MODX_AUDIO_SRCS = setOf(1, 2, 3, 4, 5, 6, 8, 9)
private val MODX_AUDIO_DSTS = setOf(4, 6, 7, 8, 10, 12, 15)
private val MODX_FLT_NAMES = listOf("SVF LP", "SVF BP", "SVF HP", "904A", "904C BP", "904C NT")
private val MODX_LOG_NAMES = listOf("RING", "MIN", "MAX", "XOR", "XFADE")
private val MODX_SLOPE_NAMES = listOf("DEC", "AR", "CYCLE", "SLEW")
private val MODX_QUANT_NAMES = listOf("OFF", "CHR", "PENTA", "MIN", "MAJ", "DOR", "5TH", "OCT")
private val MODX_V3M_NAMES = listOf("KEY", "FREE", "LFO", "SUBH")
private val MODX_ST_NAMES = listOf("MONO", "DRIFT", "QPAS", "WIDE")
private val MODX_SCENE_NAMES = listOf("AB", "A", "B")
private val MODX_CORD_COLORS = listOf(
    Color(0xFFFF6B4A), Color(0xFF3EE8C8), Color(0xFFF5B700),
    Color(0xFF56A8FF), Color(0xFFFF5E9A), Color(0xFF8BE28B),
)
private val MODX_AUDIO_COLOR = Color(0xFFFF9F43)
private val MODX_CV_COLOR = Color(0xFF3EE8C8)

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
    var cordScene by remember { mutableIntStateOf(0) } // 0=AB, 1=A, 2=B
    var ghostCables by remember { mutableStateOf(false) }
    var diceSeed by remember { mutableIntStateOf(1) }

    val cords: List<ModxCordUiState> = ui.modxCords
    val cfg: ModxCfgUiState = ui.modxCfg

    fun refreshFromCore() {
        feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxGetCords(trk))
        feed.sysexToFirmware(WorkstationSysEx.encodeV530ModxGetCfg(trk))
    }

    // Bidirectional live sync whenever track, engine, or preset changes
    LaunchedEffect(trk, ui.activePresetId, ui.liveEngineId) {
        refreshFromCore()
    }

    fun pushCfg(next: ModxCfgUiState) {
        ui.modxCfg = next.copy(trk = trk, synced = true)
        feed.sysexToFirmware(WorkstationSysEx.encodeV530ModxSetCfgExt(ui.modxCfg))
    }

    fun pushCord(slot: Int, src: Int, dst: Int, amt: Int, scene: Int) {
        val next = cords.toMutableList()
        val idx = next.indexOfFirst { it.slot == slot }
        if (src == 0 || dst == 0 || amt == 0) {
            if (idx >= 0) next.removeAt(idx)
        } else if (idx >= 0) {
            next[idx] = ModxCordUiState(slot, src, dst, amt, scene)
        } else {
            next.add(ModxCordUiState(slot, src, dst, amt, scene))
        }
        ui.modxCords = next
        feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxSetCord(trk, slot, src, dst, amt, scene))
    }

    fun firstFreeSlot(): Int {
        val used = cords.map { it.slot }.toSet()
        for (s in 0 until 16) if (s !in used) return s
        return -1
    }

    val srcIsAudio = selectedSrc in MODX_AUDIO_SRCS

    DeckCard(modifier.testTag("modx-patchbay-card")) {
        // Header Row
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "MODULAR-X (#88 · ${cords.size}/16 · ${MODX_FLT_NAMES.getOrElse(cfg.fltMode) { "SVF" }})",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(DECK_FONT_TITLE), color = accent),
                maxLines = 1,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("GHOST", "modx-ghost-btn", active = ghostCables, accent = Color(0xFF56A8FF)) {
                    ghostCables = !ghostCables
                }
                DeckMiniBtn("DICE", "modx-dice-btn", active = false, accent = Color(0xFFF5B700)) {
                    diceSeed = (diceSeed * 37 + 13) and 0x3FFF
                    feed.sysexToFirmware(WorkstationSysEx.encodeV530ModxMutate(trk, diceSeed))
                    refreshFromCore()
                }
                DeckMiniBtn("PRESET", "modx-preset-cords-btn", active = false, accent = accent) {
                    val pi = ui.activePresetId?.substringAfterLast(':')?.toIntOrNull() ?: 0
                    feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxApplyPresetCords(trk, pi))
                    refreshFromCore()
                }
                DeckMiniBtn("SYNC", "modx-sync-btn", active = false, accent = MODX_CV_COLOR) {
                    refreshFromCore()
                }
                DeckMiniBtn("CLR", "modx-clear-cords-btn", active = false, accent = Color(0xFFFF5E5E)) {
                    ui.modxCords = emptyList()
                    selectedSrc = 0
                    feed.sysexToFirmware(WorkstationSysEx.encodeV527ModxClearCords(trk))
                }
            }
        }

        // Source Jacks (1..15) — full-width 1:1 aligned to Canvas pin centers above cables
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (s in 1 until MODX_SRCS.size) {
                val active = selectedSrc == s
                val jCol = if (s in MODX_AUDIO_SRCS) MODX_AUDIO_COLOR else MODX_CV_COLOR
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) jCol.copy(alpha = 0.28f) else pal.keycapTop)
                        .border(1.dp, if (active) jCol else jCol.copy(alpha = 0.35f), RoundedCornerShape(5.dp))
                        .clickable { selectedSrc = if (active) 0 else s }
                        .padding(horizontal = 1.dp, vertical = 5.dp)
                        .testTag("modx-src-$s"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        MODX_SRCS[s],
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = dsp(DECK_FONT_DENSE),
                            color = if (active) jCol else pal.textPrimary,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // Catenary Patch Cable Canvas — pin centers match exact weight(1f) jack centers above & below
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(86.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(pal.oled)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(7.dp))
                .testTag("modx-catenary-canvas"),
        ) {
            val w = size.width
            val h = size.height
            val nS = (MODX_SRCS.size - 1).coerceAtLeast(1)
            val nD = (MODX_DSTS.size - 1).coerceAtLeast(1)
            val gapPx = 2.dp.toPx()
            val slotWS = (w - gapPx * (nS - 1)) / nS
            val slotWD = (w - gapPx * (nD - 1)) / nD
            fun srcX(idx1: Int): Float = (idx1 - 1) * (slotWS + gapPx) + slotWS * 0.5f
            fun dstX(idx1: Int): Float = (idx1 - 1) * (slotWD + gapPx) + slotWD * 0.5f
            for (i in 1..nS) {
                val x = srcX(i)
                val jCol = if (i in MODX_AUDIO_SRCS) MODX_AUDIO_COLOR else MODX_CV_COLOR
                drawCircle(color = if (selectedSrc == i) jCol else jCol.copy(alpha = 0.55f), radius = if (selectedSrc == i) 5.5f else 4f, center = Offset(x, 10f))
            }
            for (j in 1..nD) {
                val x = dstX(j)
                val isGuide = selectedSrc > 0 && ((srcIsAudio && j in MODX_AUDIO_DSTS) || (!srcIsAudio && j !in MODX_AUDIO_DSTS))
                val jCol = if (j in MODX_AUDIO_DSTS) MODX_AUDIO_COLOR else MODX_CV_COLOR
                drawCircle(color = if (isGuide) jCol else Color(0xFF607080), radius = if (isGuide) 5.5f else 4f, center = Offset(x, h - 10f))
            }
            val baseAlpha = if (ghostCables) 0.28f else 0.92f
            cords.forEachIndexed { idx, c ->
                if (c.src in 1..nS && c.dst in 1..nD) {
                    val x0 = srcX(c.src)
                    val x1 = dstX(c.dst)
                    val sag = 16f + (idx % 4) * 11f
                    val col = MODX_CORD_COLORS[idx % MODX_CORD_COLORS.size].copy(
                        alpha = if (c.amt >= 0) baseAlpha else baseAlpha * 0.65f,
                    )
                    val path = Path().apply {
                        moveTo(x0, 10f)
                        quadraticTo((x0 + x1) * 0.5f, (h * 0.5f) + sag * 0.55f, x1, h - 10f)
                    }
                    drawPath(path, color = col, style = Stroke(width = if (c.scene == 0) 3.4f else 2.5f, cap = StrokeCap.Round))
                }
            }
        }

        // Destination Jacks (1..15) — full-width 1:1 aligned to Canvas pin centers below cables
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (d in 1 until MODX_DSTS.size) {
                val connected = cords.any { it.dst == d }
                val guideMatch = selectedSrc > 0 && ((srcIsAudio && d in MODX_AUDIO_DSTS) || (!srcIsAudio && d !in MODX_AUDIO_DSTS))
                val jCol = if (d in MODX_AUDIO_DSTS) MODX_AUDIO_COLOR else MODX_CV_COLOR
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            when {
                                connected -> jCol.copy(alpha = 0.20f)
                                guideMatch -> jCol.copy(alpha = 0.10f)
                                else -> pal.keycapTop
                            },
                        )
                        .border(
                            if (guideMatch) 1.5.dp else 1.dp,
                            when {
                                guideMatch -> jCol
                                connected -> jCol.copy(alpha = 0.65f)
                                else -> DECK_BORDER
                            },
                            RoundedCornerShape(5.dp),
                        )
                        .clickable {
                            if (selectedSrc in 1..15) {
                                val existing = cords.firstOrNull { it.src == selectedSrc && it.dst == d }
                                if (existing != null) {
                                    pushCord(existing.slot, 0, 0, 0, 0)
                                } else {
                                    val slot = firstFreeSlot()
                                    if (slot >= 0) pushCord(slot, selectedSrc, d, cordAmt, cordScene)
                                }
                            }
                        }
                        .padding(horizontal = 1.dp, vertical = 5.dp)
                        .testTag("modx-dst-$d"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        MODX_DSTS[d],
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = if (guideMatch || connected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = dsp(DECK_FONT_DENSE),
                            color = if (connected || guideMatch) jCol else pal.textPrimary,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // Active Cord Chips (Drambo-style tap to cycle scene AB->A->B, tap X to unplug)
        if (cords.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                cords.forEach { c ->
                    val lbl = "${MODX_SRCS.getOrElse(c.src) { "?" }}→${MODX_DSTS.getOrElse(c.dst) { "?" }} ${if (c.amt > 0) "+" else ""}${c.amt}% [${MODX_SCENE_NAMES.getOrElse(c.scene) { "AB" }}]"
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(pal.keycapTop)
                            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                            .clickable { pushCord(c.slot, c.src, c.dst, c.amt, (c.scene + 1) % 3) }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(lbl, style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(DECK_FONT_CONTROL), color = pal.textPrimary), maxLines = 1)
                        BasicText(
                            "×",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(DECK_FONT_BODY), color = Color(0xFFFF6B6B)),
                            modifier = Modifier.clickable { pushCord(c.slot, 0, 0, 0, 0) },
                        )
                    }
                }
            }
        }

        // Cord Amount & Scene Selector
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            BasicText("AMT:", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(DECK_FONT_CONTROL), color = pal.textMuted))
            for (v in listOf(-100, -50, 25, 50, 85, 100)) {
                DeckMiniBtn(if (v > 0) "+$v" else "$v", "modx-amt-$v", active = cordAmt == v, accent = accent) { cordAmt = v }
            }
            BasicText("SCN:", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(DECK_FONT_CONTROL), color = pal.textMuted))
            MODX_SCENE_NAMES.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "modx-scn-$idx", active = cordScene == idx, accent = Color(0xFFF5B700)) { cordScene = idx }
            }
        }

        // EAST COAST Strip (Row 1 — 6 balanced full-width controls)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            DeckMiniBtn(
                "FLT:${MODX_FLT_NAMES.getOrElse(cfg.fltMode) { "LP" }}",
                "modx-flt-btn",
                modifier = Modifier.weight(1.25f),
                active = cfg.fltMode >= 3,
                accent = MODX_AUDIO_COLOR,
            ) {
                val nf = (cfg.fltMode + 1) % MODX_FLT_NAMES.size
                pushCfg(cfg.copy(svfMode = (cfg.svfMode and 0xF8) or nf))
            }
            DeckMiniBtn(
                "CP3:${cfg.cp3Val}",
                "modx-cp3-btn",
                modifier = Modifier.weight(1f),
                active = cfg.cp3Val > 0,
                accent = MODX_AUDIO_COLOR,
            ) {
                val next = when {
                    cfg.cp3Val < 20 -> 36
                    cfg.cp3Val < 60 -> 72
                    cfg.cp3Val < 100 -> 108
                    else -> 0
                }
                pushCfg(cfg.copy(cp3Drive = (cfg.cp3Drive and 0x80) or next))
            }
            DeckMiniBtn("ASYM", "modx-asym-btn", modifier = Modifier.weight(0.9f), active = cfg.asymFold, accent = MODX_AUDIO_COLOR) {
                pushCfg(cfg.copy(cp3Drive = cfg.cp3Drive xor 0x80))
            }
            DeckMiniBtn("SYNC", "modx-sync-osc-btn", modifier = Modifier.weight(0.9f), active = cfg.syncEn, accent = Color(0xFFFF5E9A)) {
                pushCfg(cfg.copy(svfMode = cfg.svfMode xor 0x80))
            }
            DeckMiniBtn("TZFM", "modx-tzfm-btn", modifier = Modifier.weight(0.9f), active = cfg.tzfmEn, accent = MODX_CV_COLOR) {
                pushCfg(cfg.copy(vcoCfg = cfg.vcoCfg xor 0x80))
            }
            DeckMiniBtn("PING", "modx-ping-btn", modifier = Modifier.weight(0.9f), active = cfg.pingEn, accent = Color(0xFF8BE28B)) {
                pushCfg(cfg.copy(svfMode = cfg.svfMode xor 0x40))
            }
        }

        // FRONTIER 2026 Strip (Row 2 — 6 balanced full-width controls)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            DeckMiniBtn("LOG:${MODX_LOG_NAMES.getOrElse(cfg.logicMode) { "RING" }}", "modx-log-btn", modifier = Modifier.weight(1.1f), active = cfg.logicMode > 0, accent = Color(0xFF56A8FF)) {
                val nl = (cfg.logicMode + 1) % MODX_LOG_NAMES.size
                pushCfg(cfg.copy(svfMode = (cfg.svfMode and 0xC7) or (nl shl 3)))
            }
            DeckMiniBtn("V3:${MODX_V3M_NAMES.getOrElse(cfg.vco3Mode) { "KEY" }}", "modx-v3m-btn", modifier = Modifier.weight(1f), active = cfg.vco3Mode > 0, accent = accent) {
                val nv = (cfg.vco3Mode + 1) % 4
                pushCfg(cfg.copy(vcoCfg = (cfg.vcoCfg and 0x9F) or (nv shl 5)))
            }
            DeckMiniBtn("SLP:${MODX_SLOPE_NAMES.getOrElse(cfg.env2Mode) { "DEC" }}", "modx-slp-btn", modifier = Modifier.weight(1f), active = cfg.env2Mode > 0, accent = MODX_CV_COLOR) {
                val ns = (cfg.env2Mode + 1) % 4
                pushCfg(cfg.copy(slopeCfg = (cfg.slopeCfg and 0xFC) or ns))
            }
            DeckMiniBtn("Q:${MODX_QUANT_NAMES.getOrElse(cfg.quantScale) { "OFF" }}", "modx-quant-btn", modifier = Modifier.weight(0.95f), active = cfg.quantScale > 0, accent = Color(0xFF8BE28B)) {
                val nq = (cfg.quantScale + 1) % 8
                pushCfg(cfg.copy(slopeCfg = (cfg.slopeCfg and 0x1F) or (nq shl 5)))
            }
            DeckMiniBtn("RNG:${if (cfg.rungChaos == 15) "XOR" else cfg.rungChaos}", "modx-rung-btn", modifier = Modifier.weight(0.95f), active = cfg.rungChaos > 0, accent = Color(0xFFF5B700)) {
                val nr = when (cfg.rungChaos) {
                    0 -> 3; 3 -> 8; 8 -> 15; else -> 0
                }
                pushCfg(cfg.copy(rungCfg = (cfg.rungCfg and 0xF0) or nr))
            }
            DeckMiniBtn("ST:${MODX_ST_NAMES.getOrElse(cfg.stereoDrift) { "MONO" }}", "modx-st-btn", modifier = Modifier.weight(1f), active = cfg.stereoDrift > 0, accent = Color(0xFF56A8FF)) {
                val ns = (cfg.stereoDrift + 1) % 4
                pushCfg(cfg.copy(rungCfg = (cfg.rungCfg and 0x3F) or (ns shl 6)))
            }
        }

        // Moog 960 8-Step CV Sequencer Strip (SKIP buttons + LEN + PAT + KEY TRANSP)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            BasicText("960:", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(DECK_FONT_CONTROL), color = MODX_AUDIO_COLOR))
            for (step in 0 until 8) {
                val inLen = step < cfg.seq960Len
                val skipped = ((cfg.seq960Skip ushr step) and 1) != 0
                Box(
                    Modifier
                        .width(30.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            when {
                                !inLen -> pal.keycapTop.copy(alpha = 0.35f)
                                skipped -> Color(0xFF4A2A2A)
                                else -> MODX_AUDIO_COLOR.copy(alpha = 0.28f)
                            },
                        )
                        .border(
                            1.dp,
                            when {
                                !inLen -> DECK_BORDER.copy(alpha = 0.3f)
                                skipped -> Color(0xFFFF5E5E).copy(alpha = 0.65f)
                                else -> MODX_AUDIO_COLOR
                            },
                            RoundedCornerShape(5.dp),
                        )
                        .clickable {
                            pushCfg(cfg.copy(seq960Skip = cfg.seq960Skip xor (1 shl step)))
                        }
                        .testTag("modx-s960-step-$step"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (skipped) "×" else "${step + 1}",
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(DECK_FONT_CONTROL),
                            color = if (!inLen) pal.textMuted else if (skipped) Color(0xFFFF8A8A) else MODX_AUDIO_COLOR,
                        ),
                    )
                }
            }
            DeckMiniBtn("L:${cfg.seq960Len}", "modx-s960-len", active = cfg.seq960Len != 8, accent = MODX_AUDIO_COLOR) {
                val nl = if (cfg.seq960Len >= 8) 3 else cfg.seq960Len + 1
                pushCfg(cfg.copy(seq960Cfg = (cfg.seq960Cfg and 0xF8) or ((nl - 1) and 7)))
            }
            DeckMiniBtn("P:${cfg.seq960Pat}", "modx-s960-pat", active = false, accent = MODX_AUDIO_COLOR) {
                val np = (cfg.seq960Pat + 1) and 7
                pushCfg(cfg.copy(seq960Cfg = (cfg.seq960Cfg and 0xC7) or (np shl 3)))
            }
            DeckMiniBtn("TRP", "modx-s960-trp", active = cfg.seq960Transp, accent = MODX_CV_COLOR) {
                pushCfg(cfg.copy(seq960Cfg = cfg.seq960Cfg xor 0x40))
            }
        }
    }
}
