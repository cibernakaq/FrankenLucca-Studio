// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Wave 2B Host UI panels (Lote 5 & Lote 6) embedded in SoundLabPanel:
//   - VITALIS Dual-Warp & Cubic Smooth (ED_CRV op 119)
//   - #56 VA PRO Tri-VCO extended analog panel (ED_CRV op 106 sub 4/5)
//   - 4x4 Scene Matrix Clip Launcher (ED_CRV op 123) + Scene Morph Bay
//   - LFO Chaos LORENZ/ROSSLER & Interactive PATH 2D X/Y Canvas (ED_CRV op 120)
//   - 16-Band Drawable Filter DRAW FLT Canvas (ED_CRV op 121)
// Shared V100 UI helpers & synthesizeHexNeuralWt32 are internal for companion files:
//   - SoundLabUserDspAiPanels.kt (USER DSP .wasm, RAVE-AI, Hexagon Neural WT)
//   - SoundLabMixerSurgePanels.kt (MB-SPLT/CONVL/NN, MIXER Bus, SURGE XT v2)
package com.quixotic7.remotefm1.ui.faceplate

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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ai.AiStyle
import com.quixotic7.remotefm1.ai.AiTimbreLatentProfile
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckToggleSwitch
import kotlinx.coroutines.launch
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val WARP_B_NAMES = listOf(
    "OFF", "SYNC", "BEND", "PINCH", "FOLD", "CHEB", "QUANT", "PWM",
    "FM", "RM", "BIT", "SKEW", "MIRR", "RECT", "STEP", "CHAOS",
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
    val trk = ui.activePart.coerceIn(0, 7)
    val cyan = Color(0xFF3EE8C8)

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

        V100SliderRow(
            title = "Warp B Amt",
            value = st.warpBAmt.coerceIn(0, 100),
            range = 0f..100f,
            display = "${st.warpBAmt}%",
            accent = cyan,
            tag = "vitalis-warpb-amt",
        ) { next ->
            if (next != st.warpBAmt) push(st.copy(warpBAmt = next))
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
            DeckToggleSwitch(
                checked = st.smoothCubic,
                onCheckedChange = { on -> push(st.copy(smoothCubic = on)) },
                modifier = Modifier.testTag("vitalis-cubic-smooth"),
                accent = cyan,
                contentDesc = "Cubic Interpolation",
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
    val trk = ui.activePart.coerceIn(0, 7)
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
                        fontSize = dsp(11f),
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
                DeckToggleSwitch(
                    checked = st.vco2Link,
                    onCheckedChange = { on -> push(st.copy(vco2Link = on)) },
                    modifier = Modifier.testTag("vapro-vco2-link"),
                    accent = cyan,
                    contentDesc = "Link VCO2 to SHAPE",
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
    val trkCount = ui.trackCount.coerceIn(1, 8)
    val hScroll = rememberScrollState()
    val curClips = List(8) { st.activeClips.getOrElse(it) { -1 } }
    val curSlots = List(32) { st.patternSlots.getOrElse(it) { it } }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("SCENE MATRIX ${trkCount}×4", accent)
                Box(
                    Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.recGlyph.copy(alpha = 0.20f))
                        .border(1.dp, Palette.recGlyph.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            for (t in 0 until trkCount) feed.sysexToFirmware(WorkstationSysEx.sceneStopTrack(t))
                            ui.v100SceneMatrix = st.copy(activeScene = -1, activeClips = List(8) { -1 })
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("scene-stop-all"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "STOP ALL",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.recGlyph),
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

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val visibleCols = trkCount.coerceAtMost(4).coerceAtLeast(1)
                val colW = ((maxWidth - 58.dp - (6.dp * (visibleCols - 1))) / visibleCols).coerceAtLeast(52.dp)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    // Pinned SCENE + S1..S4 column
                    Column(
                        Modifier.width(52.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) {
                            BasicText("SCENE", style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(11f), color = Palette.sheetMuted))
                        }
                        for (row in 0 until 4) {
                            val scenePlaying = st.activeScene == row
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (scenePlaying) accent else Palette.sheetRaised)
                                    .border(1.dp, if (scenePlaying) accent else Palette.sheetBorder, RoundedCornerShape(9.dp))
                                    .clickable(remember { MutableInteractionSource() }, null) {
                                        ui.v100SceneMatrix = st.copy(
                                            activeScene = row,
                                            activeClips = List(8) { idx -> if (idx < trkCount) row else -1 },
                                        )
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
                        }
                        Spacer(Modifier.height(28.dp))
                    }

                    // Horizontally scrollable track columns (T1..T8)
                    Row(
                        Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (trk in 0 until trkCount) {
                            val trackOff = ui.isTrackDisabled(trk)
                            Column(
                                Modifier
                                    .width(colW)
                                    .alpha(if (trackOff) 0.42f else 1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) {
                                    BasicText(
                                        if (trackOff) "T${trk + 1} OFF" else "T${trk + 1}",
                                        style = TextStyle(
                                            fontFamily = RfmFonts.hardware,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = dsp(if (trackOff) 9f else 10.5f),
                                            color = if (ui.activePart == trk) accent else Palette.sheetMuted2,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                                for (row in 0 until 4) {
                                    val playing = curClips.getOrElse(trk) { -1 } == row
                                    val pat = curSlots.getOrElse(trk * 4 + row) { trk * 4 + row }
                                    val cellColor = if (playing) Color(0xFF3EE8C8) else Palette.sheetRaised
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(cellColor.copy(alpha = if (playing) 0.25f else 1f))
                                            .border(1.dp, if (playing) Color(0xFF3EE8C8) else Palette.sheetBorder, RoundedCornerShape(9.dp))
                                            .combinedClickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = {
                                                    val nextClips = curClips.toMutableList().apply { set(trk, row) }
                                                    ui.v100SceneMatrix = st.copy(activeClips = nextClips, activeScene = -1)
                                                    feed.sysexToFirmware(WorkstationSysEx.clipLaunch(trk, row))
                                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                },
                                                onLongClick = {
                                                    val nextPat = (pat + 1) % 16
                                                    val nextPats = curSlots.toMutableList().apply { set(trk * 4 + row, nextPat) }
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
                                                fontSize = dsp(11f),
                                                color = if (playing) Color(0xFF3EE8C8) else Palette.sheetText,
                                            ),
                                        )
                                    }
                                }
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(7.dp))
                                        .clickable(remember { MutableInteractionSource() }, null) {
                                            val nextClips = curClips.toMutableList().apply { set(trk, -1) }
                                            ui.v100SceneMatrix = st.copy(activeClips = nextClips, activeScene = -1)
                                            feed.sysexToFirmware(WorkstationSysEx.sceneStopTrack(trk))
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                        .testTag("scene-stop-trk-$trk"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicText(
                                        "STOP",
                                        style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(11f), color = Palette.sheetMuted2),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            BasicText(
                "Tap cell to launch clip · Long-press cell to cycle pattern P1–P16.",
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetMuted),
            )
        }

        // v5.26: Continuous Full-Scene Morphing A<->B across all 8 tracks simultaneously
        SceneMorphBayCard(ui = ui, feed = feed, accent = accent)
    }
}

@Composable
internal fun SceneMorphBayCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val haptic = LocalHapticFeedback.current
    val ms = ui.v526SceneMorph
    val trk = ui.activePart.coerceIn(0, 7)
    val cyan = Color(0xFF3EE8C8)
    Box(Modifier.fillMaxWidth().testTag("scene-morph-bay")) {
    V100Card {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            V100SectionHeader("SCENE MORPH A↔B (8 TRACKS)", cyan)
            BasicText(
                "${(ms.pos7 * 100 / 127)}%",
                style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
            )
        }
        // Snapshot capture S1..S4
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (slot in 0 until 4) {
                val hasSnap = (ms.validMask and (1 shl slot)) != 0
                Box(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (hasSnap) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                        .border(1.dp, if (hasSnap) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            feed.sysexToFirmware(WorkstationSysEx.sceneMorphCapture(slot))
                            ui.v526SceneMorph = ms.copy(validMask = ms.validMask or (1 shl slot))
                            feed.toast.show("Captured Scene S${slot + 1}", ToastCenter.Tone.OK, 1.3)
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("scene-morph-cap-$slot"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (hasSnap) "CAP S${slot + 1} ✓" else "CAP S${slot + 1}",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (hasSnap) cyan else Palette.sheetText),
                    )
                }
            }
        }
        // A / B slot selectors
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText("A:", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetMuted))
                for (slot in 0 until 4) {
                    val sel = ms.slotA == slot
                    Box(
                        Modifier
                            .weight(1f)
                            .height(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) accent else Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.v526SceneMorph = ms.copy(slotA = slot)
                                feed.sysexToFirmware(WorkstationSysEx.sceneMorphSet(slot, ms.slotB, ms.pos7, ms.enabled))
                            }
                            .testTag("scene-morph-a-$slot"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("S${slot + 1}", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (sel) Palette.sheetBackground else Palette.sheetText))
                    }
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText("B:", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetMuted))
                for (slot in 0 until 4) {
                    val sel = ms.slotB == slot
                    Box(
                        Modifier
                            .weight(1f)
                            .height(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) cyan else Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.v526SceneMorph = ms.copy(slotB = slot)
                                feed.sysexToFirmware(WorkstationSysEx.sceneMorphSet(ms.slotA, slot, ms.pos7, ms.enabled))
                            }
                            .testTag("scene-morph-b-$slot"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("S${slot + 1}", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (sel) Palette.sheetBackground else Palette.sheetText))
                    }
                }
            }
        }
        // Continuous crossfader A <-> B
        V100SliderRow(
            title = "Morph A↔B",
            value = ms.pos7,
            range = 0f..127f,
            display = "${ms.pos7 * 100 / 127}%",
            accent = cyan,
            tag = "scene-morph-slider",
        ) { nextPos ->
            ui.v526SceneMorph = ms.copy(pos7 = nextPos, enabled = true)
            feed.sysexToFirmware(WorkstationSysEx.sceneMorphSet(ms.slotA, ms.slotB, nextPos, true))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetRaised)
                    .border(1.dp, cyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        feed.sysexToFirmware(WorkstationSysEx.sceneMorphBindXyz(trk, 100))
                        feed.toast.show("XYZ X → Scene Morph A↔B (T${trk + 1})", ToastCenter.Tone.OK, 1.5)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("scene-morph-bind-xyz"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText("XYZ → MORPH", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan))
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.25f))
                    .border(1.dp, accent, RoundedCornerShape(8.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        feed.sysexToFirmware(WorkstationSysEx.sceneMorphBake())
                        ui.v526SceneMorph = ms.copy(enabled = false)
                        feed.requestTelemRefresh(immediate = true)
                        feed.toast.show("Baked Scene Morph A↔B to all tracks", ToastCenter.Tone.OK, 1.6)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .testTag("scene-morph-bake"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText("BAKE TO TRACKS", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent))
            }
        }
    }
    }
}

/** LFO Chaos (`LORENZ`/`ROSSLER`) & Interactive `PATH 2D` X/Y Canvas (`ED_CRV op 120`) + `DRAW FLT` (`ED_CRV op 121`). */
@Composable
fun ChaosAndDrawFilterPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LfoChaosCard(ui = ui, feed = feed)
        DrawFilterCard(ui = ui, feed = feed)
    }
}

/** LFO Chaos (`LORENZ`/`ROSSLER`) & Interactive `PATH 2D` X/Y Canvas (`ED_CRV op 120`). */
@Composable
internal fun LfoChaosCard(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val lfoIdx = ui.v100LfoIdx.coerceIn(0, 1)
    val lfoState = ui.v100LfoPaths[lfoIdx]
    val cyan = Color(0xFF3EE8C8)
    val orange = Palette.orange
    var lastSendMs by remember { mutableLongStateOf(0L) }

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
                                fontSize = dsp(11f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            V100SliderRow(
                title = "Chaos Rate",
                value = lfoState.rate.coerceIn(0, 127),
                range = 0f..127f,
                display = "${lfoState.rate}",
                accent = cyan,
                tag = "lfo-chaos-rate",
            ) { next ->
                if (next != lfoState.rate) {
                    ui.v100LfoPaths[lfoIdx] = lfoState.copy(rate = next)
                    feed.sysexToFirmware(WorkstationSysEx.lfoChaosSetRate(trk, lfoIdx, next))
                }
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
}

/** 16-Band Drawable Filter (`DRAW FLT`, `ED_CRV op 121`). */
@Composable
internal fun DrawFilterCard(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val drawState = ui.v100DrawFlt
    val cyan = Color(0xFF3EE8C8)
    val orange = Palette.orange

    V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                V100SectionHeader("DRAW FLT 16-BAND EQ", orange)
                DeckToggleSwitch(
                    checked = drawState.enabled,
                    onCheckedChange = { on ->
                        ui.v100DrawFlt = drawState.copy(enabled = on)
                        feed.sysexToFirmware(WorkstationSysEx.drawFltToggleOn(trk, on, drawState.q))
                    },
                    modifier = Modifier.testTag("draw-flt-toggle"),
                    accent = orange,
                    contentDesc = "DRAW FLT 16-Band EQ",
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

            V100SliderRow(
                title = "Filter Q",
                value = drawState.q.coerceIn(0, 100),
                range = 0f..100f,
                display = "${drawState.q}%",
                accent = orange,
                tag = "draw-flt-q",
            ) { nextQ ->
                if (nextQ != drawState.q) {
                    ui.v100DrawFlt = drawState.copy(q = nextQ)
                    feed.sysexToFirmware(WorkstationSysEx.drawFltSetBand(trk, 0, drawState.bandsP50[0], nextQ))
                }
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
                        BasicText(label, style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText))
                    }
                }
            }
        }
}

@Composable
internal fun V100Card(content: @Composable () -> Unit) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckCard {
        content()
    }
}

@Composable
internal fun V100SectionHeader(title: String, color: Color) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckSectionHeader(title = title, color = color)
}

@Composable
internal fun V100MiniBtn(label: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
        label = label,
        tag = tag,
        modifier = modifier,
        onClick = onClick,
    )
}

@Composable
internal fun V100SliderRow(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color,
    tag: String,
    onChange: (Int) -> Unit,
) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow(
        title = title,
        value = value,
        range = range,
        display = display,
        accent = accent,
        tag = tag,
        onChange = onChange,
    )
}

@Composable
internal fun V100SegmentedRow(
    title: String,
    options: List<String>,
    selected: Int,
    tagPrefix: String,
    accent: Color,
    onSelect: (Int) -> Unit,
) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckSegmentedRow(
        title = title,
        options = options,
        selectedIdx = selected,
        tagPrefix = tagPrefix,
        accent = accent,
        onSelect = onSelect,
    )
}

/** Synthesizes a normalized 32-node `Neural-INR` wavetable from a Hexagon AI timbre latent profile. */
internal fun synthesizeHexNeuralWt32(
    style: AiStyle,
    profile: AiTimbreLatentProfile,
): FloatArray {
    val tilt = (profile.harmonicTilt - 64) / 64f
    val formant = (profile.formantShift - 64) / 64f
    val bright = profile.brightness / 127f
    val warm = profile.warmth / 127f
    val raw = FloatArray(32) { i ->
        val ph = i.toFloat() / 32f * 2f * PI.toFloat()
        var acc = 0f
        for (h in 1..6) {
            val lIdx = (h - 1) % profile.latent8.size.coerceAtLeast(1)
            val lMod = ((profile.latent8.getOrElse(lIdx) { 64 } - 64) / 64f) * 0.45f
            val weight = when (style) {
                AiStyle.TECHNO -> (if (h % 2 == 1) 1f else 0.55f) / h
                AiStyle.BREAKBEAT -> (1f / (0.65f + h * 0.65f))
                AiStyle.NEO_SOUL -> ((1f - 0.12f * h).coerceAtLeast(0.1f)) * (1f + warm * 0.4f)
                else -> (1f / h) * (1f - 0.25f * warm + 0.35f * bright * (h / 6f))
            }
            val tiltGain = (1f + tilt * (h - 3) * 0.14f).coerceIn(0.15f, 1.8f)
            acc += (weight * tiltGain) * sin(h * ph + lMod * PI.toFloat() + formant * 0.7f * h)
        }
        acc + 0.15f * warm * cos(2f * ph)
    }
    var peak = 0.001f
    for (v in raw) {
        val a = abs(v)
        if (a > peak) peak = a
    }
    val scale = 0.94f / peak
    for (i in raw.indices) raw[i] = (raw[i] * scale).coerceIn(-1f, 1f)
    return raw
}
