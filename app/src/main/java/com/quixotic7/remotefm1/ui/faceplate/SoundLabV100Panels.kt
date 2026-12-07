// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Wave 2B Host UI panels (Lote 5 & Lote 6) embedded in SoundLabPanel:
//   - VITALIS Dual-Warp & Cubic Smooth (ED_CRV op 119)
//   - LFO Chaos LORENZ/ROSSLER & Interactive PATH 2D X/Y Canvas (ED_CRV op 120)
//   - 16-Band Drawable Filter DRAW FLT Canvas (ED_CRV op 121)
//   - MB-SPLT Splitter + CONVL IR + NN-TUBE/NN-TAPE Neural Amp (ED_CRV op 122)
//   - 4x4 Scene Matrix Clip Launcher (ED_CRV op 123)
//   - #63 USER DSP .wasm Slot (ED_CRV op 124) + Hexagon NPU / LiteRT AI Accompaniment
package com.quixotic7.remotefm1.ui.faceplate

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ai.AiAccompanimentPattern
import com.quixotic7.remotefm1.ai.AiAccompanimentPlayer
import com.quixotic7.remotefm1.ai.AiStyle
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.hypot
import kotlin.math.roundToInt

private val WARP_B_NAMES = listOf(
    "OFF", "SYNC", "BEND", "PINCH", "FOLD", "CHEB", "QUANT", "PWM",
    "FM", "RM", "BIT", "SKEW", "MIRR", "RECT", "STEP", "CHAOS",
)

private val CONVL_IR_NAMES = listOf(
    "Plate", "Hall", "Spring", "Room", "Cabinet", "Studio", "Cath", "Box",
)

private val CHAOS_PRESETS = listOf("Lorenz", "Rossler", "Fig-8", "Spiral")

private val DRAW_FLT_PRESETS: List<Pair<String, List<Int>>> = listOf(
    "Flat" to List(16) { 50 },
    "Tilt+" to List(16) { i -> (36 + (i * 28) / 15).coerceIn(0, 100) },
    "Scoop" to listOf(72, 66, 56, 44, 34, 28, 30, 36, 42, 48, 54, 60, 66, 70, 72, 68),
    "Vocal" to listOf(30, 34, 42, 52, 66, 74, 70, 56, 48, 62, 72, 66, 54, 46, 40, 36),
)

/** VITALIS Dual-Warp B + Cubic Smooth + Chain Order card (`ED_CRV op 119`). */
@Composable
fun VitalisDualWarpCard(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val st = ui.v100VitalisDual
    val trk = ui.activePart.coerceIn(0, 3)
    val cyan = Color(0xFF3EE8C8)
    val sliderColors = SliderDefaults.colors(
        thumbColor = cyan,
        activeTrackColor = cyan,
        inactiveTrackColor = Palette.sheetRaised,
    )

    fun push(next: VitalisDualUiState) {
        ui.v100VitalisDual = next
        feed.sysexToFirmware(
            WorkstationSysEx.vitalisDualSet(
                trk = trk,
                warpBMode = next.warpBMode,
                warpBAmt = next.warpBAmt,
                smoothCubic = next.smoothCubic,
                chainOrder = next.chainOrder,
            )
        )
    }

    V100Card {
        V100SectionHeader("VITALIS DUAL-WARP & CUBIC", cyan)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                "Warp B",
                Modifier.width(68.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText),
            )
            V100MiniBtn("−", "vitalis-warpb-prev") {
                push(st.copy(warpBMode = (st.warpBMode + 15) % 16))
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetRaised)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "${st.warpBMode}: ${WARP_B_NAMES.getOrElse(st.warpBMode) { "W${st.warpBMode}" }}",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    maxLines = 1,
                )
            }
            V100MiniBtn("+", "vitalis-warpb-next") {
                push(st.copy(warpBMode = (st.warpBMode + 1) % 16))
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                "Warp B Amt",
                Modifier.width(86.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            Slider(
                value = st.warpBAmt.toFloat(),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(0, 100)
                    if (next != st.warpBAmt) push(st.copy(warpBAmt = next))
                },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f).testTag("vitalis-warpb-amt"),
                colors = sliderColors,
            )
            BasicText(
                "${st.warpBAmt}%",
                Modifier.width(38.dp),
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11.5f), color = Palette.sheetMuted2, textAlign = TextAlign.End),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "Cubic Interpolation",
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText),
            )
            Switch(
                checked = st.smoothCubic,
                onCheckedChange = { on -> push(st.copy(smoothCubic = on)) },
                modifier = Modifier.testTag("vitalis-cubic-smooth"),
                colors = SwitchDefaults.colors(
                    checkedTrackColor = cyan,
                    checkedThumbColor = Color(0xFF0A1014),
                    uncheckedTrackColor = Palette.sheetRaised,
                    uncheckedBorderColor = Palette.sheetBorder,
                    uncheckedThumbColor = Palette.sheetMuted2,
                ),
            )
        }

        V100SegmentedRow(
            title = "Chain Order",
            options = listOf("A -> B", "B -> A"),
            selected = st.chainOrder,
            tagPrefix = "vitalis-chain",
            accent = cyan,
        ) { ord ->
            push(st.copy(chainOrder = ord))
        }
    }
}

private fun vaproShapeLabel(shape: Int): String = when {
    shape <= 10 -> "TRI"
    shape <= 52 -> "T-S"
    shape <= 74 -> "SAW"
    shape <= 116 -> "S-P"
    else -> "PLS"
}

private fun vaproXmodLabel(xmod: Int): String = when {
    xmod == 64 -> "OFF"
    xmod < 64 -> "FM ${64 - xmod}"
    else -> "RM ${xmod - 64}"
}

/** `#56 VA PRO` Tri-VCO extended analog panel (`ED_CRV op 106 sub 4/5`). */
@Composable
fun VaproTriVcoCard(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val st = ui.vaproTriVco
    val trk = ui.activePart.coerceIn(0, 3)
    val isVaProActive = (ui.liveEngineId ?: ui.v090State.engineId) == 56
    var expanded by remember(isVaProActive) { mutableStateOf(isVaProActive) }
    val cyan = Color(0xFF3EE8C8)

    fun push(next: VaproTriVcoUiState) {
        ui.vaproTriVco = next
        feed.sysexToFirmware(WorkstationSysEx.vaproTriVcoSet(trk = trk, state = next))
    }

    V100Card {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null) { expanded = !expanded }
                .testTag("vapro-trivco-header"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            V100SectionHeader("VA PRO TRI-VCO", cyan)
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isVaProActive) cyan.copy(alpha = 0.18f) else Palette.sheetRaised)
                    .border(
                        1.dp,
                        if (isVaProActive) cyan.copy(alpha = 0.65f) else Palette.sheetBorder,
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp)
                    .testTag("vapro-trivco-toggle"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    when {
                        isVaProActive && expanded -> "#56 ACTIVE"
                        expanded -> "#56 · HIDE"
                        else -> "#56 · EXPAND"
                    },
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(9.5f),
                        color = if (isVaProActive) cyan else Palette.sheetMuted2,
                    ),
                    maxLines = 1,
                )
            }
        }

        if (expanded) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    "Link VCO2 to SHAPE",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText),
                )
                Switch(
                    checked = st.vco2Link,
                    onCheckedChange = { on -> push(st.copy(vco2Link = on)) },
                    modifier = Modifier.testTag("vapro-vco2-link"),
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = cyan,
                        checkedThumbColor = Color(0xFF0A1014),
                        uncheckedTrackColor = Palette.sheetRaised,
                        uncheckedBorderColor = Palette.sheetBorder,
                        uncheckedThumbColor = Palette.sheetMuted2,
                    ),
                )
            }

            V100SliderRow(
                title = "VCO2 Shape",
                value = st.vco2Shape,
                range = 0f..127f,
                display = if (st.vco2Link) "LINK" else vaproShapeLabel(st.vco2Shape),
                accent = cyan,
                tag = "vapro-vco2-shape",
            ) { next ->
                push(st.copy(vco2Shape = next, vco2Link = false))
            }

            V100SegmentedRow(
                title = "VCO3 Mode",
                options = listOf("FREE", "SUB -1", "SUB -2"),
                selected = st.vco3Mode,
                tagPrefix = "vapro-vco3-mode",
                accent = cyan,
            ) { mode ->
                push(st.copy(vco3Mode = mode))
            }

            V100SliderRow(
                title = "VCO3 Shape",
                value = st.vco3Shape,
                range = 0f..127f,
                display = vaproShapeLabel(st.vco3Shape),
                accent = cyan,
                tag = "vapro-vco3-shape",
            ) { next ->
                push(st.copy(vco3Shape = next))
            }

            V100SliderRow(
                title = "VCO3 Semi",
                value = st.vco3Semi,
                range = -24f..24f,
                display = if (st.vco3Semi > 0) "+${st.vco3Semi}st" else "${st.vco3Semi}st",
                accent = cyan,
                tag = "vapro-vco3-semi",
            ) { next ->
                push(st.copy(vco3Semi = next))
            }

            V100SliderRow(
                title = "VCO3 Detune",
                value = st.vco3Detune,
                range = 0f..127f,
                display = (st.vco3Detune - 64).let { if (it > 0) "+$it" else "$it" },
                accent = cyan,
                tag = "vapro-vco3-detune",
            ) { next ->
                push(st.copy(vco3Detune = next))
            }

            V100SliderRow(
                title = "VCO3 Level",
                value = st.vco3Level,
                range = 0f..127f,
                display = "${st.vco3Level}",
                accent = cyan,
                tag = "vapro-vco3-level",
            ) { next ->
                push(st.copy(vco3Level = next))
            }

            V100SliderRow(
                title = "Noise Level",
                value = st.noiseLevel,
                range = 0f..127f,
                display = "${st.noiseLevel}",
                accent = cyan,
                tag = "vapro-noise-level",
            ) { next ->
                push(st.copy(noiseLevel = next))
            }

            V100SliderRow(
                title = "Cross Mod",
                value = st.xmod,
                range = 0f..127f,
                display = vaproXmodLabel(st.xmod),
                accent = cyan,
                tag = "vapro-xmod",
            ) { next ->
                push(st.copy(xmod = next))
            }
        }
    }
}

/** 4x4 Scene Matrix Clip Launcher (`ED_CRV op 123`). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SceneMatrixPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val st = ui.v100SceneMatrix
    val accent = Palette.sheetAccent

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("SCENE MATRIX 4×4", accent)
                Box(
                    Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.recGlyph.copy(alpha = 0.20f))
                        .border(1.dp, Palette.recGlyph.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            for (t in 0 until 4) feed.sysexToFirmware(WorkstationSysEx.sceneStopTrack(t))
                            ui.v100SceneMatrix = st.copy(activeScene = -1, activeClips = listOf(-1, -1, -1, -1))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("scene-stop-all"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "STOP ALL",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = Palette.recGlyph),
                    )
                }
            }

            V100SegmentedRow(
                title = "Quantize",
                options = listOf("FREE", "1/4", "1 BAR", "4 BAR"),
                selected = st.quant,
                tagPrefix = "scene-quant",
                accent = accent,
            ) { q ->
                ui.v100SceneMatrix = st.copy(quant = q)
                feed.sysexToFirmware(WorkstationSysEx.sceneSetQuant(q))
            }

            // Track column headers
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
                    BasicText("SCENE", style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(9.5f), color = Palette.sheetMuted))
                }
                for (t in 0 until 4) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        BasicText(
                            "T${t + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10.5f),
                                color = if (ui.activePart == t) accent else Palette.sheetMuted2,
                            ),
                        )
                    }
                }
            }

            // 4 Scene rows x 4 Track clips
            for (row in 0 until 4) {
                val scenePlaying = st.activeScene == row
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(52.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (scenePlaying) accent else Palette.sheetRaised)
                            .border(1.dp, if (scenePlaying) accent else Palette.sheetBorder, RoundedCornerShape(9.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.v100SceneMatrix = st.copy(activeScene = row, activeClips = List(4) { row })
                                feed.sysexToFirmware(WorkstationSysEx.sceneLaunch(row))
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("scene-launch-$row"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "S${row + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11.5f),
                                color = if (scenePlaying) Palette.sheetBackground else Palette.sheetText,
                            ),
                        )
                    }

                    for (trk in 0 until 4) {
                        val playing = st.activeClips.getOrElse(trk) { -1 } == row
                        val pat = st.patternSlots.getOrElse(trk * 4 + row) { trk * 4 + row }
                        val cellColor = if (playing) Color(0xFF3EE8C8) else Palette.sheetRaised
                        Box(
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(cellColor.copy(alpha = if (playing) 0.25f else 1f))
                                .border(1.dp, if (playing) Color(0xFF3EE8C8) else Palette.sheetBorder, RoundedCornerShape(9.dp))
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        val nextClips = st.activeClips.toMutableList().apply { set(trk, row) }
                                        ui.v100SceneMatrix = st.copy(activeClips = nextClips, activeScene = -1)
                                        feed.sysexToFirmware(WorkstationSysEx.clipLaunch(trk, row))
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    },
                                    onLongClick = {
                                        val nextPat = (pat + 1) % 16
                                        val nextPats = st.patternSlots.toMutableList().apply { set(trk * 4 + row, nextPat) }
                                        ui.v100SceneMatrix = st.copy(patternSlots = nextPats)
                                        feed.sysexToFirmware(WorkstationSysEx.clipAssignPattern(trk, row, nextPat))
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                )
                                .testTag("scene-clip-$trk-$row"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                "P${pat + 1}",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(10.5f),
                                    color = if (playing) Color(0xFF3EE8C8) else Palette.sheetText,
                                ),
                            )
                        }
                    }
                }
            }

            // Per-track STOP row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.width(52.dp))
                for (trk in 0 until 4) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(7.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val nextClips = st.activeClips.toMutableList().apply { set(trk, -1) }
                                ui.v100SceneMatrix = st.copy(activeClips = nextClips, activeScene = -1)
                                feed.sysexToFirmware(WorkstationSysEx.sceneStopTrack(trk))
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("scene-stop-trk-$trk"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "STOP",
                            style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(9f), color = Palette.sheetMuted2),
                        )
                    }
                }
            }
            BasicText(
                "Tap cell to launch clip · Long-press cell to cycle pattern P1–P16.",
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetMuted),
            )
        }
    }
}

/** LFO Chaos (`LORENZ`/`ROSSLER`) & Interactive `PATH 2D` X/Y Canvas (`ED_CRV op 120`) + `DRAW FLT` (`ED_CRV op 121`). */
@Composable
fun ChaosAndDrawFilterPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val trk = ui.activePart.coerceIn(0, 3)
    val lfoIdx = ui.v100LfoIdx.coerceIn(0, 1)
    val lfoState = ui.v100LfoPaths[lfoIdx]
    val drawState = ui.v100DrawFlt
    val cyan = Color(0xFF3EE8C8)
    val orange = Palette.orange
    var lastSendMs by remember { mutableLongStateOf(0L) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- LFO Chaos & PATH 2D Card
        V100Card {
            V100SectionHeader("LFO CHAOS & PATH 2D", cyan)
            V100SegmentedRow(
                title = "Target LFO",
                options = listOf("LFO 1", "LFO 2"),
                selected = lfoIdx,
                tagPrefix = "lfo-chaos-idx",
                accent = cyan,
            ) { idx -> ui.v100LfoIdx = idx }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CHAOS_PRESETS.forEachIndexed { pid, label ->
                    val active = lfoState.preset == pid
                    Box(
                        Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) cyan else Palette.sheetRaised)
                            .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.v100LfoPaths[lfoIdx] = lfoState.copy(
                                    preset = pid,
                                    nodesX = LfoChaosUiState.defaultChaosNodesX(pid),
                                    nodesY = LfoChaosUiState.defaultChaosNodesY(pid),
                                )
                                feed.sysexToFirmware(WorkstationSysEx.lfoChaosSetPreset(trk, lfoIdx, pid))
                            }
                            .testTag("lfo-chaos-preset-$pid"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("Chaos Rate", Modifier.width(82.dp), style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(12f), color = Palette.sheetText))
                Slider(
                    value = lfoState.rate.toFloat(),
                    onValueChange = { raw ->
                        val next = raw.roundToInt().coerceIn(0, 100)
                        if (next != lfoState.rate) {
                            ui.v100LfoPaths[lfoIdx] = lfoState.copy(rate = next)
                            feed.sysexToFirmware(WorkstationSysEx.lfoChaosSetRate(trk, lfoIdx, next))
                        }
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f).testTag("lfo-chaos-rate"),
                    colors = SliderDefaults.colors(thumbColor = cyan, activeTrackColor = cyan, inactiveTrackColor = Palette.sheetRaised),
                )
                BasicText("${lfoState.rate}%", Modifier.width(36.dp), style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11.5f), color = Palette.sheetMuted2, textAlign = TextAlign.End))
            }

            // Interactive 16-node PATH 2D XY Canvas
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0B0E14))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
                    .testTag("lfo-path2d-canvas")
                    .pointerInput(trk, lfoIdx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val cur = ui.v100LfoPaths[lfoIdx]
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            var selectedNode = 0
                            var bestDist = Float.MAX_VALUE
                            for (i in 0 until 16) {
                                val nx = cur.nodesX[i] / 100f * w
                                val ny = (1f - cur.nodesY[i] / 100f) * h
                                val d = hypot(down.position.x - nx, down.position.y - ny)
                                if (d < bestDist) {
                                    bestDist = d
                                    selectedNode = i
                                }
                            }
                            fun updateNode(pos: Offset, forceSend: Boolean) {
                                val nx = ((pos.x / w) * 100f).roundToInt().coerceIn(0, 100)
                                val ny = ((1f - pos.y / h) * 100f).roundToInt().coerceIn(0, 100)
                                val stateNow = ui.v100LfoPaths[lfoIdx]
                                val xs = stateNow.nodesX.toMutableList().apply { set(selectedNode, nx) }
                                val ys = stateNow.nodesY.toMutableList().apply { set(selectedNode, ny) }
                                ui.v100LfoPaths[lfoIdx] = stateNow.copy(nodesX = xs, nodesY = ys)
                                val now = System.currentTimeMillis()
                                if (forceSend || now - lastSendMs >= 55L) {
                                    lastSendMs = now
                                    feed.sysexToFirmware(WorkstationSysEx.lfoChaosSetNode(trk, lfoIdx, selectedNode, nx, ny))
                                }
                            }
                            updateNode(down.position, forceSend = true)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) {
                                    updateNode(c.position, forceSend = true)
                                    break
                                }
                                c.consume()
                                updateNode(c.position, forceSend = false)
                            }
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                drawLine(Color.White.copy(alpha = 0.12f), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
                drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1f)
                val path = Path()
                for (i in 0 until 16) {
                    val px = (lfoState.nodesX[i].coerceIn(0, 100) / 100f) * w
                    val py = (1f - lfoState.nodesY[i].coerceIn(0, 100) / 100f) * h
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, cyan.copy(alpha = 0.30f), style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, cyan, style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                for (i in 0 until 16) {
                    val px = (lfoState.nodesX[i].coerceIn(0, 100) / 100f) * w
                    val py = (1f - lfoState.nodesY[i].coerceIn(0, 100) / 100f) * h
                    drawCircle(if (i == 0) orange else cyan, radius = if (i == 0) 5f else 3.5f, center = Offset(px, py))
                }
            }
        }

        // ---- 16-Band Drawable Filter (DRAW FLT) Card
        V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                V100SectionHeader("DRAW FLT 16-BAND EQ", orange)
                Switch(
                    checked = drawState.enabled,
                    onCheckedChange = { on ->
                        ui.v100DrawFlt = drawState.copy(enabled = on)
                        feed.sysexToFirmware(WorkstationSysEx.drawFltToggleOn(trk, on, drawState.q))
                    },
                    modifier = Modifier.testTag("draw-flt-toggle"),
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = orange,
                        checkedThumbColor = Color.White,
                        uncheckedTrackColor = Palette.sheetRaised,
                        uncheckedBorderColor = Palette.sheetBorder,
                        uncheckedThumbColor = Palette.sheetMuted2,
                    ),
                )
            }

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0B0E14))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
                    .testTag("draw-flt-canvas")
                    .pointerInput(trk) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            var prevBand = -1
                            var prevVal = 50
                            fun applyBand(pos: Offset) {
                                val band = ((pos.x / w).coerceIn(0f, 0.9999f) * 16f).toInt().coerceIn(0, 15)
                                val g = ((1f - (pos.y / h).coerceIn(0f, 1f)) * 100f).roundToInt().coerceIn(0, 100)
                                val cur = ui.v100DrawFlt
                                val nextBands = cur.bandsP50.toMutableList()
                                if (prevBand < 0 || prevBand == band) {
                                    nextBands[band] = g
                                    feed.sysexToFirmware(WorkstationSysEx.drawFltSetBand(trk, band, g, cur.q))
                                } else {
                                    val lo = minOf(prevBand, band)
                                    val hi = maxOf(prevBand, band)
                                    for (b in lo..hi) {
                                        val t = (b - prevBand).toFloat() / (band - prevBand).toFloat()
                                        val v = (prevVal + (g - prevVal) * t).roundToInt().coerceIn(0, 100)
                                        nextBands[b] = v
                                        feed.sysexToFirmware(WorkstationSysEx.drawFltSetBand(trk, b, v, cur.q))
                                    }
                                }
                                ui.v100DrawFlt = cur.copy(bandsP50 = nextBands)
                                prevBand = band
                                prevVal = g
                            }
                            applyBand(down.position)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                applyBand(c.position)
                            }
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                drawLine(Color.White.copy(alpha = 0.20f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.2f)
                val step = w / 16f
                val barW = step * 0.72f
                for (i in 0 until 16) {
                    val v = drawState.bandsP50.getOrElse(i) { 50 }.coerceIn(0, 100)
                    val x = i * step + (step - barW) / 2f
                    val y = (1f - v / 100f) * h
                    val top = minOf(y, midY)
                    val bh = kotlin.math.abs(y - midY).coerceAtLeast(3f)
                    val barCol = if (v >= 50) orange else cyan
                    drawRoundRect(
                        color = barCol.copy(alpha = if (drawState.enabled) 0.90f else 0.40f),
                        topLeft = Offset(x, top),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("Filter Q", Modifier.width(68.dp), style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(12f), color = Palette.sheetText))
                Slider(
                    value = drawState.q.toFloat(),
                    onValueChange = { raw ->
                        val nextQ = raw.roundToInt().coerceIn(0, 100)
                        if (nextQ != drawState.q) {
                            ui.v100DrawFlt = drawState.copy(q = nextQ)
                            feed.sysexToFirmware(WorkstationSysEx.drawFltSetBand(trk, 0, drawState.bandsP50[0], nextQ))
                        }
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f).testTag("draw-flt-q"),
                    colors = SliderDefaults.colors(thumbColor = orange, activeTrackColor = orange, inactiveTrackColor = Palette.sheetRaised),
                )
                BasicText("${drawState.q}%", Modifier.width(36.dp), style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11.5f), color = Palette.sheetMuted2, textAlign = TextAlign.End))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, curve) in DRAW_FLT_PRESETS) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Palette.sheetRaised)
                            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.v100DrawFlt = drawState.copy(bandsP50 = curve, enabled = true)
                                feed.sysexToFirmware(WorkstationSysEx.drawFltSetAll16(trk, curve.toIntArray(), drawState.q, on = true))
                            }
                            .testTag("draw-flt-preset-${label.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(label, style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = Palette.sheetText))
                    }
                }
            }
        }
    }
}

/** `MB-SPLT` Splitter + `CONVL` IR + `NN-TUBE`/`NN-TAPE` Neural Amp (`ED_CRV op 122`). */
@Composable
fun MbSplitterNeuralPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 3)
    val st = ui.v100MbNeural
    val accent = Palette.sheetAccent
    val cyan = Color(0xFF3EE8C8)
    val aiCaps = remember { HexagonAiCompanion.detectCapabilities() }
    var latentStyle by remember { mutableStateOf(AiStyle.AMBIENT_FAUNA) }
    var latentProfile by remember {
        mutableStateOf(HexagonAiCompanion.synthesizeTimbreLatentProfile(AiStyle.AMBIENT_FAUNA, capabilities = aiCaps))
    }

    fun commit(next: MbNeuralUiState) {
        ui.v100MbNeural = next
        feed.sysexToFirmware(
            WorkstationSysEx.mbNeuralSet(
                trk = trk,
                spltMode = next.spltMode,
                spltFreq = next.spltFreq,
                loByp = next.loByp,
                convlIr = next.convlIr,
                convlDamp = next.convlDamp,
                nnModel = next.nnModel,
                nnDrive = next.nnDrive,
                nnBias = next.nnBias,
            )
        )
        feed.neuralSet(next.nnModel, next.nnDrive / 100f, next.nnBias / 100f)
    }

    fun pushHexagonLatentToNeural(selectNeuralEngine: Boolean) {
        val prof = HexagonAiCompanion.synthesizeTimbreLatentProfile(
            style = latentStyle,
            density = 65,
            seed = ui.neuralLatentSyncSeq + 1,
            capabilities = aiCaps,
        )
        latentProfile = prof
        if (selectNeuralEngine) {
            ui.selectedEngineId = WorkstationSysEx.NEURAL_ENGINE_ID
            feed.sysexToFirmware(WorkstationSysEx.engineSet(WorkstationSysEx.NEURAL_ENGINE_ID))
        }
        val nextMb = st.copy(nnModel = prof.nnModel, nnDrive = prof.nnDrive, nnBias = prof.nnBias)
        commit(nextMb)
        feed.sysexToFirmware(
            WorkstationSysEx.neuralTimbreLatent(
                trk = trk,
                styleId = prof.style.ordinal,
                nnModel = prof.nnModel,
                nnDrive = prof.nnDrive,
                nnBias = prof.nnBias,
                harmonicTilt = prof.harmonicTilt,
                formantShift = prof.formantShift,
                brightness = prof.brightness,
                warmth = prof.warmth,
                latent8 = prof.latent8,
            )
        )
        ui.neuralLatentSyncSeq++
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        feed.toast.show(
            "${prof.backend.badge} → #67 NEURAL (${prof.style.label})",
            ToastCenter.Tone.OK,
            1.8,
        )
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        V100Card {
            V100SectionHeader("MB-SPLT & CONVOLUTION IR", cyan)
            V100SegmentedRow(
                title = "Splitter",
                options = listOf("OFF", "2-BAND", "3-BAND"),
                selected = st.spltMode,
                tagPrefix = "mbsplt-mode",
                accent = cyan,
            ) { m -> commit(st.copy(spltMode = m)) }

            V100SliderRow("X-Over Freq", st.spltFreq, 0f..127f, "${st.spltFreq}", cyan, "mbsplt-freq") {
                commit(st.copy(spltFreq = it))
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Low Band Bypass", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText))
                Switch(
                    checked = st.loByp,
                    onCheckedChange = { commit(st.copy(loByp = it)) },
                    modifier = Modifier.testTag("mbsplt-lobyp"),
                    colors = SwitchDefaults.colors(checkedTrackColor = cyan, checkedThumbColor = Color(0xFF0A1014)),
                )
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.sheetLine))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CONVL_IR_NAMES.forEachIndexed { idx, nm ->
                    val active = st.convlIr == idx
                    Box(
                        Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) cyan else Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                commit(st.copy(convlIr = idx))
                            }
                            .testTag("convl-ir-$idx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            nm,
                            Modifier.padding(horizontal = 2.dp),
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(8.5f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(9f)),
                        )
                    }
                }
            }

            V100SliderRow("IR Damp", st.convlDamp, 0f..100f, "${st.convlDamp}%", cyan, "convl-damp") {
                commit(st.copy(convlDamp = it))
            }
        }

        V100Card {
            V100SectionHeader("NN-TUBE / NN-TAPE NEURAL AMP", accent)
            V100SegmentedRow(
                title = "Model",
                options = listOf("OFF", "NN-TUBE", "NN-TAPE"),
                selected = st.nnModel,
                tagPrefix = "nn-model",
                accent = accent,
            ) { m -> commit(st.copy(nnModel = m)) }

            V100SliderRow("Drive", st.nnDrive, 0f..100f, "${st.nnDrive}%", accent, "nn-drive") {
                commit(st.copy(nnDrive = it))
            }
            V100SliderRow("Bias", st.nnBias, 0f..100f, "${st.nnBias}%", accent, "nn-bias") {
                commit(st.copy(nnBias = it))
            }
        }

        V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                V100SectionHeader("HEXAGON NPU · #67 NEURAL TIMBRE", cyan)
                BasicText(
                    aiCaps.backend.badge,
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9f), color = cyan),
                )
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (styleItem in AiStyle.entries) {
                    val active = latentStyle == styleItem
                    Box(
                        Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) cyan else Palette.sheetRaised)
                            .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                latentStyle = styleItem
                                latentProfile = HexagonAiCompanion.synthesizeTimbreLatentProfile(styleItem, capabilities = aiCaps)
                            }
                            .padding(horizontal = 9.dp)
                            .testTag("nn-latent-style-${styleItem.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            styleItem.label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(9.5f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                        )
                    }
                }
            }
            BasicText(
                "Latent8: [${latentProfile.latent8.joinToString(", ")}] · Tilt ${latentProfile.harmonicTilt} · Formant ${latentProfile.formantShift}",
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = Palette.sheetMuted2),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(cyan)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            pushHexagonLatentToNeural(selectNeuralEngine = false)
                        }
                        .testTag("neural-sync-latent"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "SYNC LATENT TO #67",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = Color(0xFF0A1014)),
                    )
                }
                val isNeuralActive = ui.selectedEngineId == WorkstationSysEx.NEURAL_ENGINE_ID
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isNeuralActive) accent else Palette.sheetRaised)
                        .border(1.dp, if (isNeuralActive) accent else Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            pushHexagonLatentToNeural(selectNeuralEngine = true)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("neural-select-engine"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (isNeuralActive) "#67 ACTIVE" else "USE #67 NEURAL",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (isNeuralActive) Palette.sheetBackground else Palette.sheetText,
                        ),
                    )
                }
            }
        }
    }
}

/** `#63 USER DSP` `.wasm` Slot (`ED_CRV op 124`) + Hexagon NPU / LiteRT AI Accompaniment Panel. */
@Composable
fun UserDspAndAiPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val trk = ui.activePart.coerceIn(0, 3)
    val dspSt = ui.v100UserDsp
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent

    var wasmFiles by remember { mutableStateOf(UserDspNative.listUserWasmFiles(ctx.filesDir)) }

    // AI Companion state
    val aiCaps = remember { HexagonAiCompanion.detectCapabilities() }
    var aiStyle by remember { mutableStateOf(AiStyle.AMBIENT) }
    var aiScale by remember { mutableStateOf(PadScale.MINOR) }
    var aiRoot by remember { mutableIntStateOf(0) }
    var aiDensity by remember { mutableIntStateOf(65) }
    var aiSeed by remember { mutableIntStateOf(1) }
    var aiPattern by remember {
        mutableStateOf(
            HexagonAiCompanion.generatePattern(
                style = AiStyle.AMBIENT,
                scale = PadScale.MINOR,
                rootNote = 0,
                density = 65,
                seed = 1,
                capabilities = aiCaps,
            )
        )
    }
    var aiPlaying by remember { mutableStateOf(false) }
    var aiPlayStep by remember { mutableIntStateOf(-1) }
    val aiPlayer = remember(feed) {
        AiAccompanimentPlayer(
            sendMidi = { msg -> feed.midiToFirmware(msg) },
            onStepChanged = { st -> aiPlayStep = st },
        )
    }
    DisposableEffect(aiPlayer) {
        onDispose { aiPlayer.stop() }
    }

    fun syncAiTimbreToNeural(selectEngine: Boolean = false) {
        val prof = HexagonAiCompanion.synthesizeTimbreLatentProfile(
            style = aiStyle,
            scale = aiScale,
            rootNote = aiRoot,
            density = aiDensity,
            seed = aiSeed,
            capabilities = aiCaps,
        )
        if (selectEngine) {
            ui.selectedEngineId = WorkstationSysEx.NEURAL_ENGINE_ID
            feed.sysexToFirmware(WorkstationSysEx.engineSet(WorkstationSysEx.NEURAL_ENGINE_ID))
        }
        val curMb = ui.v100MbNeural.copy(nnModel = prof.nnModel, nnDrive = prof.nnDrive, nnBias = prof.nnBias)
        ui.v100MbNeural = curMb
        feed.neuralSet(prof.nnModel, prof.nnDrive / 100f, prof.nnBias / 100f)
        feed.sysexToFirmware(
            WorkstationSysEx.neuralTimbreLatent(
                trk = trk,
                styleId = prof.style.ordinal,
                nnModel = prof.nnModel,
                nnDrive = prof.nnDrive,
                nnBias = prof.nnBias,
                harmonicTilt = prof.harmonicTilt,
                formantShift = prof.formantShift,
                brightness = prof.brightness,
                warmth = prof.warmth,
                latent8 = prof.latent8,
            )
        )
        ui.neuralLatentSyncSeq++
        if (selectEngine || ui.selectedEngineId == WorkstationSysEx.NEURAL_ENGINE_ID) {
            feed.toast.show("${prof.backend.badge} → #67 NEURAL (${prof.style.label})", ToastCenter.Tone.OK, 1.8)
        }
    }

    fun loadWasmFile(bytes: ByteArray, name: String) {
        val report = UserDspNative.validateWasmAbi(bytes)
        if (!report.ok) {
            ui.v100UserDsp = dspSt.copy(error = report.errors.firstOrNull() ?: "Invalid WASM ABI")
            feed.toast.show("WASM ABI invalid: ${ui.v100UserDsp.error}", ToastCenter.Tone.NEUTRAL, 2.2)
            return
        }
        val err = feed.userDspLoadBytes(bytes, name)
        if (err != null) {
            ui.v100UserDsp = dspSt.copy(error = err)
            feed.toast.show("WASM load error: $err", ToastCenter.Tone.NEUTRAL, 2.2)
            return
        }
        feed.userDspSetMode(dspSt.mode)
        feed.userDspSetBypass(dspSt.bypass)
        for (i in 0 until 8) feed.userDspSetParam(i, dspSt.params[i] / 127f)
        ui.v100UserDsp = dspSt.copy(loadedName = name, hash7 = report.hash7, error = "")
        feed.sysexToFirmware(WorkstationSysEx.userDspSetHash(trk, report.hash7, dspSt.mode))
        feed.toast.show("User DSP loaded: $name", ToastCenter.Tone.OK, 1.8)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- #63 USER DSP (.wasm) Card
        V100Card {
            V100SectionHeader("#63 USER DSP · WASM SANDBOX", cyan)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(cyan)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            val f = UserDspNative.ensureDemoWasm(ctx.filesDir)
                            wasmFiles = UserDspNative.listUserWasmFiles(ctx.filesDir)
                            loadWasmFile(f.readBytes(), f.name)
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("userdsp-load-demo"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "LOAD DEMO SINE .WASM",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = Color(0xFF0A1014)),
                    )
                }
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            feed.userDspUnload()
                            ui.v100UserDsp = dspSt.copy(loadedName = "", hash7 = 0, error = "")
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("userdsp-unload"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("UNLOAD", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = Palette.sheetText))
                }
            }

            if (wasmFiles.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (wf in wasmFiles) {
                        val active = dspSt.loadedName == wf.name
                        Box(
                            Modifier
                                .height(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                                .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    loadWasmFile(wf.readBytes(), wf.name)
                                }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(wf.name, style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = if (active) cyan else Palette.sheetText))
                        }
                    }
                }
            }

            BasicText(
                when {
                    dspSt.error.isNotEmpty() -> "Error: ${dspSt.error}"
                    dspSt.loadedName.isNotEmpty() -> "Active: ${dspSt.loadedName} (hash 0x${dspSt.hash7.toString(16)})"
                    else -> "Drop compiled Faust/hvcc .wasm into files/dsp/ or load Demo Sine."
                },
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11.5f), color = if (dspSt.error.isNotEmpty()) Palette.orange else Palette.sheetMuted2),
            )

            V100SegmentedRow(
                title = "Slot Mode",
                options = listOf("SYNTH", "INSERT"),
                selected = dspSt.mode,
                tagPrefix = "userdsp-mode",
                accent = cyan,
            ) { m ->
                ui.v100UserDsp = dspSt.copy(mode = m)
                feed.userDspSetMode(m)
                feed.sysexToFirmware(WorkstationSysEx.userDspSetBypass(trk, dspSt.bypass, m))
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Bypass User DSP", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText))
                Switch(
                    checked = dspSt.bypass,
                    onCheckedChange = { b ->
                        ui.v100UserDsp = dspSt.copy(bypass = b)
                        feed.userDspSetBypass(b)
                        feed.sysexToFirmware(WorkstationSysEx.userDspSetBypass(trk, b, dspSt.mode))
                    },
                    modifier = Modifier.testTag("userdsp-bypass"),
                    colors = SwitchDefaults.colors(checkedTrackColor = Palette.orange, checkedThumbColor = Color.White),
                )
            }

            for (pIdx in 0 until 4) {
                val valNow = dspSt.params.getOrElse(pIdx) { 64 }
                V100SliderRow("Param P${pIdx + 1}", valNow, 0f..127f, "$valNow", cyan, "userdsp-p-$pIdx") { next ->
                    val nextList = dspSt.params.toMutableList().apply { set(pIdx, next) }
                    ui.v100UserDsp = dspSt.copy(params = nextList)
                    feed.userDspSetParam(pIdx, next / 127f)
                    feed.sysexToFirmware(WorkstationSysEx.userDspSetParam(trk, pIdx, next, dspSt.mode))
                }
            }
        }

        // ---- Hexagon NPU / LiteRT AI Accompaniment Card
        V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                V100SectionHeader("HEXAGON NPU / LITERT AI", accent)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("ai-backend-badge"),
                ) {
                    BasicText(
                        aiCaps.summary,
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9f), color = accent),
                        maxLines = 1,
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (st in AiStyle.entries) {
                    val active = aiStyle == st
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) accent else Palette.sheetRaised)
                            .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                aiStyle = st
                                aiPattern = HexagonAiCompanion.generatePattern(st, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                            }
                            .padding(horizontal = 10.dp)
                            .testTag("ai-style-${st.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            st.label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10f),
                                color = if (active) Palette.sheetBackground else Palette.sheetText,
                            ),
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("Root / Scale", Modifier.width(82.dp), style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(12f), color = Palette.sheetText))
                V100MiniBtn(Pads4x4Spec.ROOT_NAMES[aiRoot], "ai-root-btn") {
                    aiRoot = (aiRoot + 1) % 12
                    aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                }
                V100MiniBtn(aiScale.displayName, "ai-scale-btn", Modifier.weight(1f)) {
                    aiScale = aiScale.next()
                    aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                }
            }

            V100SliderRow("Density", aiDensity, 10f..100f, "$aiDensity%", accent, "ai-density") { d ->
                aiDensity = d
                aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, d, aiSeed, capabilities = aiCaps)
            }

            // 16-step live preview for T2 Bass, T3 Chords, T4 Drums
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B0E14))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for ((trkIdx, label, color) in listOf(
                    Triple(1, "T2 BAS", cyan),
                    Triple(2, "T3 CHD", accent),
                    Triple(3, "T4 DRM", Palette.orange),
                )) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        BasicText(label, Modifier.width(46.dp), style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9f), color = Palette.sheetMuted2))
                        for (s in 0 until 16) {
                            val active = aiPattern.events.any { it.trackIndex == trkIdx && it.step == s }
                            val playHead = aiPlaying && aiPlayStep == s
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        when {
                                            playHead && active -> Color.White
                                            playHead -> Color.White.copy(alpha = 0.25f)
                                            active -> color
                                            else -> Color.White.copy(alpha = 0.06f)
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            aiSeed += 1
                            aiPattern = HexagonAiCompanion.generatePattern(aiStyle, aiScale, aiRoot, aiDensity, aiSeed, capabilities = aiCaps)
                            if (ui.selectedEngineId == WorkstationSysEx.NEURAL_ENGINE_ID) {
                                syncAiTimbreToNeural(selectEngine = false)
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("ai-generate-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "GENERATE (#$aiSeed · ${aiPattern.inferenceUs}µs)",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = Palette.sheetText),
                        maxLines = 1,
                    )
                }

                Box(
                    Modifier
                        .weight(0.9f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (aiPlaying) Palette.recGlyph else accent)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            if (aiPlaying) {
                                aiPlayer.stop()
                                aiPlaying = false
                            } else {
                                aiPlaying = true
                                aiPlayer.start(scope) { aiPattern }
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("ai-play-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (aiPlaying) "STOP AI" else "PLAY AI · ${aiPattern.bpm} BPM",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = if (aiPlaying) Color.White else Palette.sheetBackground),
                        maxLines = 1,
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(cyan.copy(alpha = 0.16f))
                    .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        syncAiTimbreToNeural(selectEngine = true)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("ai-sync-neural-btn"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "PUSH TIMBRE LATENT → #67 NEURAL",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = cyan),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun V100Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
private fun V100SectionHeader(title: String, color: Color) {
    BasicText(
        title,
        style = TextStyle(
            fontFamily = RfmFonts.hardware,
            fontWeight = FontWeight.Bold,
            fontSize = dsp(10.5f),
            letterSpacing = dsp(0.8f),
            color = color,
        ),
    )
}

@Composable
private fun V100MiniBtn(label: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Palette.sheetRaised)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = Palette.sheetText), maxLines = 1)
    }
}

@Composable
private fun V100SliderRow(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color,
    tag: String,
    onChange: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            title,
            Modifier.width(86.dp),
            style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { raw ->
                val next = raw.roundToInt().coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                if (next != value) onChange(next)
            },
            valueRange = range,
            modifier = Modifier.weight(1f).testTag(tag),
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Palette.sheetRaised),
        )
        BasicText(
            display,
            Modifier.width(46.dp),
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11.5f), color = Palette.sheetMuted2, textAlign = TextAlign.End),
            maxLines = 1,
        )
    }
}

@Composable
private fun V100SegmentedRow(
    title: String,
    options: List<String>,
    selected: Int,
    tagPrefix: String,
    accent: Color,
    onSelect: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            title,
            Modifier.width(78.dp),
            style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier
                .weight(1f)
                .height(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Palette.sheetRaised)
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { idx, label ->
                val active = selected == idx
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) accent else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(idx) }
                        .testTag("$tagPrefix-$idx"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label,
                        Modifier.padding(horizontal = 3.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (active) Color(0xFF0A1014) else Palette.sheetMuted2,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(10f)),
                    )
                }
            }
        }
    }
}
