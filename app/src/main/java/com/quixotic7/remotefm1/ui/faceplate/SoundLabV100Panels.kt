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
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.quixotic7.remotefm1.ai.AiCapabilities
import com.quixotic7.remotefm1.ai.AiStyle
import com.quixotic7.remotefm1.ai.AiTimbreLatentProfile
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import com.quixotic7.remotefm1.ai.HexagonQnnRunner
import com.quixotic7.remotefm1.ai.NeuralWtRequest
import com.quixotic7.remotefm1.ai.RaveArchetype
import com.quixotic7.remotefm1.ai.RaveControlParams
import com.quixotic7.remotefm1.ai.RaveNeuralBridge
import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.dsp.UserDspSafScanner
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckToggleSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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

/** `MB-SPLT` Splitter + `CONVL` IR + `NN-TUBE`/`NN-TAPE` Neural Amp (`ED_CRV op 122`). */
@Composable
fun MbSplitterNeuralPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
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
        /* v5.36 Thin-Host: neural saturation runs strictly in Core (#49 IT_NNTUBE / #56 IT_NWDF), not host post-limiter */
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
        ui.hexNeuralWt = synthesizeHexNeuralWt32(latentStyle, prof)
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
                options = listOf("LP/HP", "M/S", "SUB"),
                selected = st.spltMode,
                tagPrefix = "mbsplt-mode",
                accent = cyan,
            ) { m -> commit(st.copy(spltMode = m)) }

            V100SliderRow("X-Over Freq", st.spltFreq, 0f..127f, "${st.spltFreq}", cyan, "mbsplt-freq") {
                commit(st.copy(spltFreq = it))
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Low Band Bypass", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText))
                DeckToggleSwitch(
                    checked = st.loByp,
                    onCheckedChange = { commit(st.copy(loByp = it)) },
                    modifier = Modifier.testTag("mbsplt-lobyp"),
                    accent = cyan,
                    contentDesc = "Low Band Bypass",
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
                                fontSize = dsp(11f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = dsp(8f), maxFontSize = dsp(9.5f)),
                        )
                    }
                }
            }

            V100SliderRow("IR Damp", st.convlDamp, 0f..100f, "${st.convlDamp}%", cyan, "convl-damp") {
                commit(st.copy(convlDamp = it))
            }
        }

        V100Card {
            V100SectionHeader("NN-AMP NEURAL SATURATION", accent)
            V100SegmentedRow(
                title = "Model",
                options = listOf("OFF", "NN-TUBE", "NN-TAPE", "NN-TRANS", "NN-FUZZ"),
                selected = st.nnModel.coerceIn(0, 4),
                tagPrefix = "nn-model",
                accent = accent,
            ) { m ->
                if (m > 0) ui.nnCustomSlot = (m - 1).coerceIn(0, 3)
                commit(st.copy(nnModel = m))
            }

            V100SegmentedRow(
                title = "NN-AMP Slot",
                options = listOf("NN-TUBE", "NN-TAPE", "NN-TRANS", "NN-FUZZ", "NN-HEX"),
                selected = ui.nnCustomSlot.coerceIn(0, 4),
                tagPrefix = "nn-custom-slot",
                accent = cyan,
            ) { slot ->
                ui.nnCustomSlot = slot
                if (slot < 4) {
                    commit(st.copy(nnModel = slot + 1))
                } else {
                    val hexWt = synthesizeHexNeuralWt32(latentStyle, latentProfile)
                    ui.hexNeuralWt = hexWt
                    commit(st.copy(nnModel = 1))
                    feed.sysexToFirmware(
                        WorkstationSysEx.pushHexagonNeuralWt(
                            track = trk,
                            wt32 = hexWt,
                            ddsModalGain = (64 + latentProfile.harmonicTilt / 2).coerceIn(32, 127),
                        )
                    )
                }
            }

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
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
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
                                fontSize = dsp(11f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                        )
                    }
                }
            }
            BasicText(
                "Latent8: [${latentProfile.latent8.joinToString(", ")}] · Tilt ${latentProfile.harmonicTilt} · Formant ${latentProfile.formantShift}",
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2),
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
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color(0xFF0A1014)),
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
                            fontSize = dsp(11f),
                            color = if (isNeuralActive) Palette.sheetBackground else Palette.sheetText,
                        ),
                    )
                }
            }
        }

        HexagonNeuralWtPreviewCard(
            ui = ui,
            feed = feed,
            style = latentStyle,
            profile = latentProfile,
            ddsModalGain = (64 + latentProfile.harmonicTilt / 2).coerceIn(32, 127),
            aiCaps = aiCaps,
            tagPrefix = "mbnn-hex",
        )
    }
}

/** `#63 USER DSP` `.wasm` Slot (`ED_CRV op 124`) + Hexagon NPU / LiteRT AI Accompaniment Panel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserDspAndAiPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val trk = ui.activePart.coerceIn(0, 7)
    val dspSt = ui.v100UserDsp
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent

    var scanEntries by remember { mutableStateOf<List<UserDspSafScanner.ScannedWasmEntry>>(emptyList()) }
    var safScanning by remember { mutableStateOf(false) }
    var sourceFilter by remember { mutableIntStateOf(0) } // 0=ALL, 1=CURATED, 2=SAF, 3=LOCAL
    var lastWasmBytes by remember { mutableStateOf<ByteArray?>(null) }
    var lastWasmName by remember { mutableStateOf("") }
    var lastSidecarJson by remember { mutableStateOf<String?>(null) }
    var pendingSidecarJson by remember { mutableStateOf<String?>(null) }

    fun triggerSafScan() {
        if (safScanning) return
        safScanning = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                UserDspSafScanner.scanAll(ctx, ctx.filesDir)
            }
            scanEntries = res.entries
            ui.v100UserDsp = ui.v100UserDsp.copy(
                safFolderLabel = res.safFolderLabel,
                error = if (res.safError.isNotEmpty() && ui.v100UserDsp.error.isEmpty()) res.safError else ui.v100UserDsp.error,
            )
            safScanning = false
        }
    }

    LaunchedEffect(Unit) {
        triggerSafScan()
    }

    // Poll real-time UserDspWasm status (ABI tag, MIDI RX, voices, MPE bend, CCs, CPU latency, trap state)
    LaunchedEffect(feed) {
        while (true) {
            val st = feed.userDspStatus()
            if (st != null) {
                val cur = ui.v100UserDsp
                val isLoaded = st.optBoolean("loaded", false)
                val tele = UserDspSafScanner.parseStatusTelemetry(st, cur.paramCcs)
                val abiId = st.optInt("abi", -1)
                val abiBadge = UserDspNative.WasmDspAbi.fromId(abiId)?.badge ?: cur.abiTag
                val errMsg = if (tele.trapped) tele.error.ifBlank { "WASM trapped" } else cur.error
                val pNamesArr = st.optJSONArray("param_names")
                val updatedNames = if (isLoaded && pNamesArr != null && pNamesArr.length() > 0) {
                    List(8) { idx ->
                        val raw = pNamesArr.optString(idx, "")
                        raw.ifBlank { cur.paramNames.getOrElse(idx) { "Param P${idx + 1}" } }
                    }
                } else {
                    cur.paramNames
                }
                if (tele.lastUs != cur.lastUs ||
                    tele.maxUs != cur.maxUs ||
                    tele.midiRx != cur.midiRx ||
                    tele.activeVoices != cur.activeVoices ||
                    tele.mpeBendRange != cur.mpeBendRange ||
                    tele.trapped != cur.trapped ||
                    (isLoaded && abiBadge != cur.abiTag) ||
                    errMsg != cur.error ||
                    updatedNames != cur.paramNames ||
                    (isLoaded && tele.paramCcs != cur.paramCcs)
                ) {
                    ui.v100UserDsp = cur.copy(
                        abiTag = if (isLoaded) abiBadge else cur.abiTag,
                        lastUs = tele.lastUs,
                        maxUs = tele.maxUs,
                        midiRx = tele.midiRx,
                        activeVoices = tele.activeVoices,
                        mpeBendRange = tele.mpeBendRange,
                        trapped = tele.trapped,
                        error = errMsg,
                        paramNames = updatedNames,
                        paramCcs = if (isLoaded) tele.paramCcs else cur.paramCcs,
                    )
                }
            }
            delay(250)
        }
    }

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
        ui.hexNeuralWt = synthesizeHexNeuralWt32(aiStyle, prof)
        ui.neuralLatentSyncSeq++
        if (selectEngine || ui.selectedEngineId == WorkstationSysEx.NEURAL_ENGINE_ID) {
            feed.toast.show("${prof.backend.badge} → #67 NEURAL (${prof.style.label})", ToastCenter.Tone.OK, 1.8)
        }
    }

    fun resolveUriDisplayName(uri: Uri, fallback: String): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val nm = c.getString(idx)
                        if (!nm.isNullOrBlank()) return nm
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { fallback } ?: fallback
    }

    fun loadWasmFile(
        bytes: ByteArray,
        name: String,
        sidecarJson: String? = null,
        preferredMode: Int? = null,
    ) {
        val cur = ui.v100UserDsp
        val report = UserDspNative.validateWasmAbi(bytes, sidecarJson)
        if (!report.ok) {
            ui.v100UserDsp = cur.copy(error = report.errors.firstOrNull() ?: "Invalid WASM ABI", trapped = false)
            feed.toast.show("WASM ABI invalid: ${ui.v100UserDsp.error}", ToastCenter.Tone.NEUTRAL, 2.2)
            return
        }
        val err = feed.userDspLoadBytesWithMeta(bytes, name, sidecarJson ?: "")
        if (err != null) {
            ui.v100UserDsp = cur.copy(error = err, trapped = false)
            feed.toast.show("WASM load error: $err", ToastCenter.Tone.NEUTRAL, 2.2)
            return
        }
        val nextMode = preferredMode ?: if (report.hasMidi && cur.loadedName.isEmpty()) 0 else cur.mode
        val nextNames = List(8) { idx ->
            report.meta.params.getOrNull(idx)?.name?.takeIf { it.isNotBlank() } ?: "Param P${idx + 1}"
        }
        val nextCcs = List(8) { idx ->
            report.meta.params.getOrNull(idx)?.cc ?: -1
        }
        val nextCount = report.meta.params.size.coerceIn(4, 8)
        val nextParams = List(8) { idx ->
            val metaP = report.meta.params.getOrNull(idx)
            if (metaP != null) {
                (metaP.default01 * 127f).roundToInt().coerceIn(0, 127)
            } else {
                cur.params.getOrElse(idx) { 64 }
            }
        }

        feed.userDspSetMode(nextMode)
        feed.userDspSetBypass(cur.bypass)
        feed.userDspSetMidiConfig(cur.channelMode, cur.polyVoices, cur.dryWet / 127f)
        feed.userDspSetMpeBendRange(cur.mpeBendRange)
        for (i in 0 until 8) feed.userDspSetParam(i, nextParams[i] / 127f)

        lastWasmBytes = bytes
        lastWasmName = name
        lastSidecarJson = sidecarJson
        val abiTag = report.abi?.badge ?: "WASM"
        ui.v100UserDsp = cur.copy(
            loadedName = name,
            hash7 = report.hash7,
            mode = nextMode,
            error = "",
            abiTag = abiTag,
            hasMidi = report.hasMidi,
            paramNames = nextNames,
            paramCcs = nextCcs,
            paramCountVisible = nextCount,
            params = nextParams,
            lastUs = 0,
            maxUs = 0,
            midiRx = 0,
            activeVoices = 0,
            trapped = false,
        )
        feed.sysexToFirmware(WorkstationSysEx.userDspSetHash(trk, report.hash7, nextMode))
        val dispName = report.meta.name.ifBlank { name }
        feed.toast.show("User DSP loaded: $dispName ($abiTag)", ToastCenter.Tone.OK, 1.8)
    }

    val safTreeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        if (UserDspSafScanner.setFolder(ctx, treeUri)) {
            feed.toast.show("SAF .wasm library mounted", ToastCenter.Tone.OK, 1.5)
            triggerSafScan()
        } else {
            feed.toast.show("Could not persist SAF folder permission", ToastCenter.Tone.BAD, 2.0)
        }
    }

    val wasmPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val fileName = resolveUriDisplayName(uri, "imported.wasm")
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Cannot read selected .wasm")
            val existingSidecar = File(UserDspNative.dspDir(ctx.filesDir), "${File(fileName).nameWithoutExtension}.json")
                .takeIf { it.isFile && it.canRead() }?.readText(Charsets.UTF_8)
            val companion = pendingSidecarJson ?: existingSidecar
            val wsDspDir = runCatching {
                if (com.quixotic7.remotefm1.data.WorkspaceStorage.mode(ctx) ==
                    com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL
                ) {
                    File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(ctx), "RemoteFM1/data/dsp")
                } else null
            }.getOrNull()
            val saved = UserDspNative.importWasmToDspDir(ctx.filesDir, fileName, bytes, companion, wsDspDir)
            pendingSidecarJson = null
            triggerSafScan()
            loadWasmFile(bytes, saved.name, companion)
        }.onFailure { ex ->
            val msg = ex.message ?: "Import failed"
            ui.v100UserDsp = ui.v100UserDsp.copy(error = msg)
            feed.toast.show("Import error: $msg", ToastCenter.Tone.NEUTRAL, 2.2)
        }
    }

    val jsonPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val jsonText = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("Cannot read selected .json")
            pendingSidecarJson = jsonText
            val curBytes = lastWasmBytes
            val curName = lastWasmName
            if (curBytes != null && curName.isNotBlank()) {
                val wsDspDir = runCatching {
                    if (com.quixotic7.remotefm1.data.WorkspaceStorage.mode(ctx) ==
                        com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL
                    ) {
                        File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(ctx), "RemoteFM1/data/dsp")
                    } else null
                }.getOrNull()
                UserDspNative.importWasmToDspDir(ctx.filesDir, curName, curBytes, jsonText, wsDspDir)
                pendingSidecarJson = null
                loadWasmFile(curBytes, curName, jsonText)
            } else {
                feed.toast.show("JSON sidecar ready — now pick .wasm", ToastCenter.Tone.OK, 1.8)
            }
        }.onFailure { ex ->
            feed.toast.show("JSON error: ${ex.message}", ToastCenter.Tone.NEUTRAL, 2.0)
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- v5.24 Live Bytebeat RPN Expression Editor + Offline Lightweight TTS (EN/ES)
        BytebeatExprEditorCard(feed = feed, ui = ui)
        OfflineTtsCard(feed = feed, ui = ui)
        NpuForgeDeckCard(feed = feed, ui = ui)
        // ---- #63 USER DSP (.wasm) Card
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("#63 USER DSP · WASM SANDBOX", cyan)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (dspSt.abiTag.isNotEmpty()) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(cyan.copy(alpha = 0.16f))
                                .border(1.dp, cyan.copy(alpha = 0.50f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("userdsp-abi-badge"),
                        ) {
                            BasicText(
                                dspSt.abiTag,
                                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                                maxLines = 1,
                            )
                        }
                    }
                    if (dspSt.loadedName.isNotEmpty()) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (dspSt.trapped) Palette.recGlyph.copy(alpha = 0.25f) else Palette.sheetRaised)
                                .border(1.dp, if (dspSt.trapped) Palette.recGlyph else Palette.sheetBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("userdsp-cpu-badge"),
                        ) {
                            BasicText(
                                if (dspSt.trapped) "TRAP" else "${dspSt.lastUs}us / 8000us",
                                style = TextStyle(
                                    fontFamily = RfmFonts.mono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (dspSt.trapped) Palette.recGlyph else Palette.sheetMuted2,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (dspSt.loadedName.isNotEmpty() && (dspSt.hasMidi || dspSt.midiRx > 0 || dspSt.trapped)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BasicText(
                        "VOICES ${dspSt.activeVoices}/${dspSt.polyVoices} · ${if (dspSt.hasMidi) "MIDI/MPE ACTIVE" else "MIDI IN"}",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            "RX ${dspSt.midiRx} · PEAK ${dspSt.maxUs}us",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2),
                        )
                        if (dspSt.trapped && lastWasmBytes != null) {
                            V100MiniBtn("RESET TRAP", "userdsp-reset-trap") {
                                loadWasmFile(lastWasmBytes!!, lastWasmName.ifBlank { "user.wasm" }, lastSidecarJson)
                            }
                        }
                    }
                }
            }

            // SAF Library Toolbar (MOUNT SAF / RESCAN / Filter)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                V100MiniBtn(
                    if (dspSt.safFolderLabel.isNotBlank()) "SAF: ${dspSt.safFolderLabel.take(12)}" else "MOUNT SAF",
                    "userdsp-mount-saf",
                ) {
                    safTreeLauncher.launch(null)
                }
                V100MiniBtn(if (safScanning) "SCAN…" else "RESCAN SAF", "userdsp-rescan-saf") {
                    triggerSafScan()
                }
                val filters = listOf("ALL", "FAUST", "PLUGDATA", "C-DSP", "USER")
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    filters.forEachIndexed { idx, flbl ->
                        val fSel = sourceFilter == idx
                        Box(
                            Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (fSel) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                                .border(1.dp, if (fSel) cyan else Palette.sheetBorder, RoundedCornerShape(6.dp))
                                .clickable(remember { MutableInteractionSource() }, null) { sourceFilter = idx }
                                .testTag("userdsp-filter-$idx"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                flbl,
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (fSel) cyan else Palette.sheetMuted2,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(cyan)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            wasmPickerLauncher.launch(arrayOf("application/wasm", "application/octet-stream", "*/*"))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("userdsp-import-wasm"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "IMPORT .WASM",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color(0xFF0A1014)),
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (pendingSidecarJson != null) accent.copy(alpha = 0.25f) else Palette.sheetRaised)
                        .border(1.dp, if (pendingSidecarJson != null) accent else Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            jsonPickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 9.dp)
                        .testTag("userdsp-import-json"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("+.JSON", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText), maxLines = 1)
                }
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.20f))
                        .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            if (dspSt.loadedName.isEmpty()) {
                                feed.toast.show("Load a .wasm module first", ToastCenter.Tone.NEUTRAL, 1.4)
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                scope.launch {
                                    feed.userDspPushMidi(0x90, 60, 110)
                                    delay(180)
                                    feed.userDspPushMidi(0x80, 60, 0)
                                }
                            }
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("userdsp-trig"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("TRIG", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent), maxLines = 1)
                }
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            feed.userDspUnload()
                            lastWasmBytes = null
                            lastWasmName = ""
                            ui.v100UserDsp = dspSt.copy(
                                loadedName = "",
                                hash7 = 0,
                                error = "",
                                abiTag = "",
                                hasMidi = false,
                                paramNames = UserDspUiState().paramNames,
                                paramCountVisible = 4,
                                lastUs = 0,
                                maxUs = 0,
                                midiRx = 0,
                                trapped = false,
                            )
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("userdsp-unload"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("UNLOAD", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText), maxLines = 1)
                }
            }

            // v5.37: 13 Procedural C-DSP + 8 Faust WASM + 4 PlugData (hvcc) curated chip strip
            val curatedFiltered = UserDspNative.CURATED_DSP_MODULES.filter { entry ->
                when (sourceFilter) {
                    1 -> entry.fileName.endsWith("_faust.wasm")
                    2 -> entry.fileName.endsWith("_hvcc.wasm")
                    3 -> !entry.fileName.endsWith("_faust.wasm") && !entry.fileName.endsWith("_hvcc.wasm")
                    4 -> false
                    else -> true
                }
            }
            BasicText(
                "CURATED WASM: C-DSP (13) · FAUST (8) · PLUGDATA HVCC (4)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetMuted2),
            )
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                for (entry in curatedFiltered) {
                    val active = dspSt.loadedName == entry.fileName
                    val chipTag = if (entry.fileName == "demo_sine.wasm") "userdsp-load-demo" else "userdsp-curated-${entry.fileName}"
                    Box(
                        Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) cyan.copy(alpha = 0.24f) else Palette.sheetRaised)
                            .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                runCatching {
                                    val wasmBytes = ctx.assets.open("dsp/${entry.fileName}").use { it.readBytes() }
                                    val jsonName = entry.fileName.removeSuffix(".wasm") + ".json"
                                    val sidecar = runCatching {
                                        ctx.assets.open("dsp/$jsonName").bufferedReader(Charsets.UTF_8).use { it.readText() }
                                    }.getOrNull()
                                    wasmBytes to sidecar
                                }.onSuccess { (assetBytes, sidecar) ->
                                    loadWasmFile(assetBytes, entry.fileName, sidecarJson = sidecar, preferredMode = 0)
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }.onFailure { ex ->
                                    if (entry.fileName == "demo_sine.wasm") {
                                        val f = UserDspNative.ensureDemoWasm(ctx.filesDir)
                                        triggerSafScan()
                                        loadWasmFile(f.readBytes(), f.name, preferredMode = 0)
                                    } else {
                                        ui.v100UserDsp = dspSt.copy(error = ex.message ?: "Missing asset ${entry.fileName}")
                                    }
                                }
                            }
                            .padding(horizontal = 8.dp)
                            .testTag(chipTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            entry.title,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (active) cyan else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            val filteredEntries = scanEntries.filter { entry ->
                when (sourceFilter) {
                    1 -> entry.fileName.endsWith("_faust.wasm")
                    2 -> entry.fileName.endsWith("_hvcc.wasm")
                    3 -> !entry.fileName.endsWith("_faust.wasm") && !entry.fileName.endsWith("_hvcc.wasm")
                    4 -> entry.source == UserDspSafScanner.WasmSource.SAF ||
                        entry.source == UserDspSafScanner.WasmSource.LOCAL ||
                        entry.source == UserDspSafScanner.WasmSource.SHARED_FS
                    else -> true
                }
            }
            if (filteredEntries.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (entry in filteredEntries) {
                        val active = dspSt.loadedName == entry.fileName
                        val midiMark = if (entry.hasMidi) " · MIDI" else ""
                        Box(
                            Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                                .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    scope.launch {
                                        val pair = withContext(Dispatchers.IO) {
                                            UserDspSafScanner.readWasmAndSidecar(ctx, entry)
                                        }
                                        if (pair != null) {
                                            loadWasmFile(pair.first, entry.fileName, pair.second)
                                        } else {
                                            ui.v100UserDsp = dspSt.copy(error = "Cannot open ${entry.fileName}")
                                        }
                                    }
                                }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                "${entry.source.badge}: ${entry.displayName} [${entry.abiTag}$midiMark]",
                                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = if (active) cyan else Palette.sheetText),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            BasicText(
                when {
                    dspSt.trapped -> "TRAP GUARD TRIPPED: ${dspSt.error}"
                    dspSt.error.isNotEmpty() -> "Error: ${dspSt.error}"
                    dspSt.loadedName.isNotEmpty() -> "Active: ${dspSt.loadedName} (hash 0x${dspSt.hash7.toString(16)})"
                    else -> "Import Faust / Heavy .wasm or tap a procedural module above."
                },
                style = TextStyle(
                    fontFamily = RfmFonts.ui,
                    fontSize = dsp(11.5f),
                    color = if (dspSt.trapped) Palette.recGlyph else if (dspSt.error.isNotEmpty()) Palette.orange else Palette.sheetMuted2,
                ),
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

            val pinnedCh = (if (dspSt.channelMode in 1..16) dspSt.channelMode else dspSt.pinnedChannel).coerceIn(1, 16)
            val chIndex = when {
                dspSt.channelMode == UserDspUiState.CHANNEL_ACTIVE -> 1
                dspSt.channelMode in 1..16 -> 2
                dspSt.channelMode == UserDspUiState.CHANNEL_MPE -> 3
                else -> 0
            }
            V100SegmentedRow(
                title = "MIDI Ch",
                options = listOf("ALL", "ACTIVE", "CH $pinnedCh", "MPE"),
                selected = chIndex,
                tagPrefix = "userdsp-midi-ch",
                accent = cyan,
            ) { idx ->
                val chMode = when (idx) {
                    1 -> UserDspUiState.CHANNEL_ACTIVE
                    2 -> pinnedCh
                    3 -> UserDspUiState.CHANNEL_MPE
                    else -> UserDspUiState.CHANNEL_ALL
                }
                ui.v100UserDsp = dspSt.copy(channelMode = chMode, pinnedChannel = pinnedCh)
                feed.userDspSetMidiConfig(chMode, dspSt.polyVoices, dspSt.dryWet / 127f)
            }

            if (dspSt.channelMode == UserDspUiState.CHANNEL_ACTIVE) {
                BasicText(
                    "Routing: Following Track T${trk + 1} (MIDI Ch ${trk + 1})",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetMuted2),
                )
            } else if (dspSt.channelMode in 1..16) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (chNum in 1..16) {
                        val isSel = dspSt.channelMode == chNum
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) cyan else Palette.sheetRaised)
                                .border(1.dp, if (isSel) cyan else Palette.sheetBorder, RoundedCornerShape(6.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    ui.v100UserDsp = dspSt.copy(channelMode = chNum, pinnedChannel = chNum)
                                    feed.userDspSetMidiConfig(chNum, dspSt.polyVoices, dspSt.dryWet / 127f)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("userdsp-midi-ch-num-$chNum"),
                        ) {
                            BasicText(
                                "$chNum",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (isSel) Color(0xFF0A1014) else Palette.sheetMuted2,
                                ),
                            )
                        }
                    }
                }
            }

            val polyIdx = when (dspSt.polyVoices) {
                16 -> 4
                8 -> 3
                4 -> 2
                2 -> 1
                else -> 0
            }
            V100SegmentedRow(
                title = "Polyphony",
                options = listOf("1V", "2V", "4V", "8V", "16V"),
                selected = polyIdx,
                tagPrefix = "userdsp-poly",
                accent = cyan,
            ) { idx ->
                val voices = when (idx) {
                    4 -> 16
                    3 -> 8
                    2 -> 4
                    1 -> 2
                    else -> 1
                }
                ui.v100UserDsp = dspSt.copy(polyVoices = voices)
                feed.userDspSetMidiConfig(dspSt.channelMode, voices, dspSt.dryWet / 127f)
            }

            val mpeBendIdx = when (dspSt.mpeBendRange) {
                2 -> 0
                12 -> 1
                24 -> 2
                else -> 3
            }
            V100SegmentedRow(
                title = "MPE Bend",
                options = listOf("±2", "±12", "±24", "±48"),
                selected = mpeBendIdx,
                tagPrefix = "userdsp-mpe-bend",
                accent = cyan,
            ) { idx ->
                val semis = when (idx) {
                    0 -> 2
                    1 -> 12
                    2 -> 24
                    else -> 48
                }
                ui.v100UserDsp = dspSt.copy(mpeBendRange = semis)
                feed.userDspSetMpeBendRange(semis)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Bypass User DSP", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText))
                DeckToggleSwitch(
                    checked = dspSt.bypass,
                    onCheckedChange = { b ->
                        ui.v100UserDsp = dspSt.copy(bypass = b)
                        feed.userDspSetBypass(b)
                        feed.sysexToFirmware(WorkstationSysEx.userDspSetBypass(trk, b, dspSt.mode))
                    },
                    modifier = Modifier.testTag("userdsp-bypass"),
                    accent = Palette.orange,
                    contentDesc = "Bypass User DSP",
                )
            }

            V100SliderRow("Dry / Wet", dspSt.dryWet, 0f..127f, "${(dspSt.dryWet * 100 / 127)}%", cyan, "userdsp-drywet") { next ->
                ui.v100UserDsp = dspSt.copy(dryWet = next)
                feed.userDspSetMidiConfig(dspSt.channelMode, dspSt.polyVoices, next / 127f)
            }

            val visibleParams = dspSt.paramCountVisible.coerceIn(4, 8)
            var ccPickerIdx by remember { mutableIntStateOf(-1) }
            val ccPresets = listOf(-1 to "OFF", 1 to "CC1", 2 to "CC2", 11 to "CC11", 71 to "CC71", 74 to "CC74")
            for (pIdx in 0 until visibleParams) {
                val valNow = dspSt.params.getOrElse(pIdx) { 64 }
                val pLabel = dspSt.paramNames.getOrElse(pIdx) { "Param P${pIdx + 1}" }
                val targetId = WorkstationMidiTargets.userDspTargetId(pIdx)
                val directCc = dspSt.paramCcs.getOrElse(pIdx) { -1 }
                val learnedCc = feed.learn.boundCcFor(targetId)
                val learningThis = feed.learnActive && feed.learn.selected == targetId
                val ccBadgeText = when {
                    directCc in 0..127 -> "CC $directCc"
                    learnedCc != null -> "CC $learnedCc"
                    targetId in feed.learn.bound -> "MIDI"
                    else -> "CC —"
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.weight(1f)) {
                        V100SliderRow(pLabel, valNow, 0f..127f, "$valNow", cyan, "userdsp-p-$pIdx") { next ->
                            if (feed.learnActive) {
                                feed.learn.pick(targetId)
                            } else {
                                val nextList = dspSt.params.toMutableList().apply { set(pIdx, next) }
                                ui.v100UserDsp = dspSt.copy(params = nextList)
                                feed.userDspSetParam(pIdx, next / 127f)
                                feed.sysexToFirmware(WorkstationSysEx.userDspSetParam(trk, pIdx, next, dspSt.mode))
                            }
                        }
                    }
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (directCc >= 0 || learnedCc != null || ccPickerIdx == pIdx) cyan.copy(alpha = 0.20f) else Palette.sheetRaised)
                            .border(1.dp, if (directCc >= 0 || learnedCc != null || ccPickerIdx == pIdx) cyan.copy(alpha = 0.65f) else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ccPickerIdx = if (ccPickerIdx == pIdx) -1 else pIdx
                            }
                            .padding(horizontal = 7.dp)
                            .testTag("userdsp-cc-p-$pIdx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            ccBadgeText,
                            style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (directCc >= 0) cyan else Palette.sheetMuted2),
                            maxLines = 1,
                        )
                    }
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (learningThis) Color(0xFFF5A623).copy(alpha = 0.25f) else Palette.sheetRaised)
                            .border(1.dp, if (learningThis) Color(0xFFF5A623) else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                feed.learn.startAndPick(targetId)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .padding(horizontal = 7.dp)
                            .testTag("userdsp-learn-p-$pIdx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            if (learningThis) "WAIT" else "LRN",
                            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (learningThis) Color(0xFFF5A623) else Palette.sheetText),
                            maxLines = 1,
                        )
                    }
                }
                if (ccPickerIdx == pIdx) {
                    fun applyCc(nextCc: Int) {
                        val clamped = if (nextCc < 0) -1 else nextCc.coerceIn(0, 127)
                        val nextCcs = dspSt.paramCcs.toMutableList().apply { set(pIdx, clamped) }
                        ui.v100UserDsp = dspSt.copy(paramCcs = nextCcs)
                        feed.userDspSetParamCc(pIdx, clamped)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Palette.sheetRaised)
                            .border(1.dp, cyan.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            Modifier.height(26.dp).clip(RoundedCornerShape(4.dp)).background(Palette.sheetBackground)
                                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(4.dp))
                                .clickable { applyCc(if (directCc <= 0) -1 else directCc - 1) }
                                .padding(horizontal = 8.dp).testTag("userdsp-cc-dec-$pIdx"),
                            contentAlignment = Alignment.Center,
                        ) { BasicText("−", style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = Palette.sheetText)) }
                        Box(
                            Modifier.height(26.dp).clip(RoundedCornerShape(4.dp)).background(Palette.sheetBackground)
                                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(4.dp))
                                .clickable { applyCc(if (directCc < 0) 0 else (directCc + 1).coerceAtMost(127)) }
                                .padding(horizontal = 8.dp).testTag("userdsp-cc-inc-$pIdx"),
                            contentAlignment = Alignment.Center,
                        ) { BasicText("+", style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = Palette.sheetText)) }
                        ccPresets.forEach { (ccVal, lbl) ->
                            val sel = directCc == ccVal
                            Box(
                                Modifier.height(26.dp).clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) cyan.copy(alpha = 0.25f) else Palette.sheetBackground)
                                    .border(1.dp, if (sel) cyan else Palette.sheetBorder, RoundedCornerShape(4.dp))
                                    .clickable { applyCc(ccVal) }
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) { BasicText(lbl, style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = if (sel) cyan else Palette.sheetMuted2)) }
                        }
                        BasicText(
                            "MPE ±${dspSt.mpeBendRange}st",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = cyan.copy(alpha = 0.85f)),
                        )
                    }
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
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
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
                                fontSize = dsp(11f),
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
                        BasicText(label, Modifier.width(46.dp), style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2))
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
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText),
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
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = if (aiPlaying) Color.White else Palette.sheetBackground),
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
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    maxLines = 1,
                )
            }
        }

        val aiWtProfile = remember(aiStyle, aiScale, aiRoot, aiDensity, aiSeed) {
            HexagonAiCompanion.synthesizeTimbreLatentProfile(
                style = aiStyle,
                scale = aiScale,
                rootNote = aiRoot,
                density = aiDensity,
                seed = aiSeed,
                capabilities = aiCaps,
            )
        }
        HexagonNeuralWtPreviewCard(
            ui = ui,
            feed = feed,
            style = aiStyle,
            profile = aiWtProfile,
            ddsModalGain = (64 + aiWtProfile.harmonicTilt / 2).coerceIn(32, 127),
            aiCaps = aiCaps,
            tagPrefix = "dspai-hex",
        )

        RaveNeuralLatentCard(
            ui = ui,
            feed = feed,
            resolveUriDisplayName = ::resolveUriDisplayName,
        )
    }
}

/** `#84 RAVE-AI NEURAL LATENT` LiteRT `.tflite` encoder + SAF model picker card inside Sound Lab › `DSP/AI`. */
@Composable
fun RaveNeuralLatentCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    resolveUriDisplayName: (Uri, String) -> String,
) {
    val ctx = LocalContext.current.applicationContext
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    val cyan = Color(0xFF3EE8C8)
    val violet = Color(0xFFA855F7)

    val bridge = remember { RaveNeuralBridge() }
    var raveAccelTag by remember { mutableStateOf(bridge.activeAcceleratorTag) }
    var raveModelLabel by remember { mutableStateOf(bridge.loadedModelLabel) }
    var raveIsCustom by remember { mutableStateOf(false) }
    var raveArchetype by remember { mutableStateOf(RaveArchetype.VIOLIN) }
    var raveTimbre by remember { mutableIntStateOf(50) }
    var raveBrightness by remember { mutableIntStateOf(55) }
    var raveMorph by remember { mutableIntStateOf(35) }
    var raveWarmth by remember { mutableIntStateOf(50) }
    var raveJitter by remember { mutableIntStateOf(15) }
    var raveLatent by remember { mutableStateOf(FloatArray(RaveNeuralBridge.LATENT_DIM)) }
    var raveInfUs by remember { mutableLongStateOf(0L) }
    var raveInjected by remember { mutableStateOf(false) }
    var raveError by remember { mutableStateOf("") }

    fun runInferenceAndInject(selectEngine: Boolean = false) {
        val params = RaveControlParams(
            archetype = raveArchetype,
            timbre = raveTimbre / 100f,
            brightness = raveBrightness / 100f,
            morph = raveMorph / 100f,
            warmth = raveWarmth / 100f,
            jitter = raveJitter / 100f,
            harmonicTilt = raveBrightness / 100f,
            formantShift = raveTimbre / 100f,
            seed = ui.raveLatentSyncSeq + 1,
        )
        if (selectEngine) {
            ui.selectedEngineId = WorkstationSysEx.RAVE_ENGINE_ID
            feed.sysexToFirmware(WorkstationSysEx.engineSet(WorkstationSysEx.RAVE_ENGINE_ID))
        }
        val res = bridge.inferAndInject(params, trk, feed)
        raveLatent = res.latent16
        raveInfUs = res.inferenceUs
        raveAccelTag = res.acceleratorTag
        raveModelLabel = res.modelLabel
        raveInjected = res.injectedToCore
        ui.raveLatentSyncSeq++
        if (selectEngine) {
            feed.toast.show(
                "${res.acceleratorTag} → #84 RAVE-AI (${raveArchetype.label})",
                ToastCenter.Tone.OK,
                1.8,
            )
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            bridge.initialize(ctx)
        }
        raveAccelTag = bridge.activeAcceleratorTag
        raveModelLabel = bridge.loadedModelLabel
        raveIsCustom = bridge.isCustomModelLoaded
        val initRes = bridge.inferLatent(RaveControlParams(archetype = raveArchetype))
        raveLatent = initRes.latent16
        raveInfUs = initRes.inferenceUs
    }

    DisposableEffect(bridge) {
        onDispose { bridge.close() }
    }

    val tflitePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val fileName = resolveUriDisplayName(uri, "custom_rave.tflite")
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Cannot read selected .tflite")
            if (!bridge.loadCustomModelBytes(ctx, bytes, fileName)) {
                error(bridge.lastError ?: "Invalid .tflite file")
            }
            raveError = ""
            raveAccelTag = bridge.activeAcceleratorTag
            raveModelLabel = bridge.loadedModelLabel
            raveIsCustom = bridge.isCustomModelLoaded
            runInferenceAndInject(selectEngine = false)
            feed.toast.show("RAVE .tflite loaded: $fileName (${bridge.activeAcceleratorTag})", ToastCenter.Tone.OK, 2.0)
        }.onFailure { ex ->
            val msg = ex.message ?: "TFLite import failed"
            raveError = msg
            feed.toast.show("TFLite error: $msg", ToastCenter.Tone.NEUTRAL, 2.2)
        }
    }

    V100Card {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            V100SectionHeader("#84 RAVE-AI NEURAL LATENT", violet)
            val npuCaps = remember { HexagonAiCompanion.detectCapabilities() }
            val npuBadgeCol = if (npuCaps.raveNpu64hEnabled) violet else Color(0xFF94A3B8)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(npuBadgeCol.copy(alpha = 0.16f))
                        .border(1.dp, npuBadgeCol.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                        .testTag("rave-npu-tier-badge"),
                ) {
                    BasicText(
                        if (npuCaps.raveNpu64hEnabled) "64H · ${npuCaps.npuTier.badge}" else "NPU REQUIRED — OFF",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = npuBadgeCol),
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(violet.copy(alpha = 0.18f))
                        .border(1.dp, violet.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("rave-accel-badge"),
                ) {
                    BasicText(
                        if (raveInfUs > 0L) "$raveAccelTag · ${raveInfUs}us" else raveAccelTag,
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = violet),
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(violet)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        tflitePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("rave-import-tflite"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "IMPORT .TFLITE MODEL",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color.White),
                    maxLines = 1,
                )
            }
            if (raveIsCustom) {
                V100MiniBtn("BUILT-IN", "rave-reset-tflite") {
                    bridge.resetToBuiltInModel(ctx)
                    raveAccelTag = bridge.activeAcceleratorTag
                    raveModelLabel = bridge.loadedModelLabel
                    raveIsCustom = false
                    raveError = ""
                    runInferenceAndInject(selectEngine = false)
                }
            }
        }

        BasicText(
            "Model: $raveModelLabel · Track T${trk + 1} · ${if (raveInjected) "LIVE LATENT LOCKED" else "READY"}",
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (raveError.isNotEmpty()) {
            BasicText(
                raveError,
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.recGlyph),
                maxLines = 2,
            )
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (arch in RaveArchetype.entries) {
                val active = raveArchetype == arch
                Box(
                    Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) violet else Palette.sheetRaised)
                        .border(1.dp, if (active) violet else Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            raveArchetype = arch
                            runInferenceAndInject(selectEngine = false)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("rave-archetype-${arch.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        arch.label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11f),
                            color = if (active) Color.White else Palette.sheetText,
                        ),
                    )
                }
            }
        }

        V100SliderRow("Timbre", raveTimbre, 0f..100f, "$raveTimbre%", violet, "rave-timbre") { v ->
            raveTimbre = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Brightness", raveBrightness, 0f..100f, "$raveBrightness%", violet, "rave-brightness") { v ->
            raveBrightness = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Morph", raveMorph, 0f..100f, "$raveMorph%", cyan, "rave-morph") { v ->
            raveMorph = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Warmth", raveWarmth, 0f..100f, "$raveWarmth%", cyan, "rave-warmth") { v ->
            raveWarmth = v
            runInferenceAndInject(selectEngine = false)
        }
        V100SliderRow("Jitter", raveJitter, 0f..100f, "$raveJitter%", Palette.orange, "rave-jitter") { v ->
            raveJitter = v
            runInferenceAndInject(selectEngine = false)
        }

        // 16-D Latent vector meter
        Row(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0B0E14))
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (i in 0 until RaveNeuralBridge.LATENT_DIM) {
                val v = raveLatent.getOrElse(i) { 0f }
                val frac = (abs(v) / 3.0f).coerceIn(0.08f, 1.0f)
                val barCol = if (v >= 0f) violet else cyan
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(frac)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barCol.copy(alpha = if (i < 8) 0.92f else 0.55f))
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(violet.copy(alpha = 0.18f))
                .border(1.dp, violet.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                .clickable(remember { MutableInteractionSource() }, null) {
                    runInferenceAndInject(selectEngine = true)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                .testTag("rave-inject-btn"),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "SELECT #84 RAVE-AI & INJECT LATENT",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color.White),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun V100Card(content: @Composable () -> Unit) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckCard {
        content()
    }
}

@Composable
private fun V100SectionHeader(title: String, color: Color) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckSectionHeader(title = title, color = color)
}

@Composable
private fun V100MiniBtn(label: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
        label = label,
        tag = tag,
        modifier = modifier,
        onClick = onClick,
    )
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
private fun V100SegmentedRow(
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

private val OSC_VIEW_LABELS = listOf("WAVE", "3D-WT", "SPEC", "XY")
private val MIXER_FILTER_TOPOLOGIES = listOf("SER", "PAR", "SPLIT")

/** Synthesizes a normalized 32-node `Neural-INR` wavetable from a Hexagon AI timbre latent profile. */
private fun synthesizeHexNeuralWt32(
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

/**
 * Shared crisp 32-node Hexagon NPU `Neural-INR` wavetable preview & `WAVE / 3D-WT / SPEC / XY`
 * visualizer card embedded in both `MB/NN` and `DSP/AI` Sound Lab tabs.
 */
@Composable
fun HexagonNeuralWtPreviewCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    style: AiStyle,
    profile: AiTimbreLatentProfile,
    ddsModalGain: Int,
    aiCaps: AiCapabilities,
    tagPrefix: String,
) {
    val haptic = LocalHapticFeedback.current
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val trk = ui.activePart.coerceIn(0, 7)
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent

    val autoWt = remember(style, profile) { synthesizeHexNeuralWt32(style, profile) }
    val hasCustomWt = ui.hexNeuralWt.any { abs(it) > 0.001f }
    val wt32 = if (hasCustomWt) ui.hexNeuralWt else autoWt
    var liveAccelTag by remember { mutableStateOf(aiCaps.backend.badge) }
    var lastInfUs by remember { mutableLongStateOf(0L) }

    V100Card {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            V100SectionHeader("HEXAGON NEURAL-INR 32-NODE WT", cyan)
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(cyan.copy(alpha = 0.14f))
                    .border(1.dp, cyan.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                BasicText(
                    if (lastInfUs > 0L) "$liveAccelTag · ${lastInfUs}us" else liveAccelTag,
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    maxLines = 1,
                )
            }
        }

        V100SegmentedRow(
            title = "Osc View",
            options = OSC_VIEW_LABELS,
            selected = ui.oscViewMode.coerceIn(0, 3),
            tagPrefix = "$tagPrefix-osc-view",
            accent = cyan,
        ) { mode ->
            ui.oscViewMode = mode
            feed.sysexToFirmware(WorkstationSysEx.setOscViewMode(trk, mode))
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF070C10))
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                .pointerInput(trk, autoWt) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun applyDrag(xPx: Float, yPx: Float) {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val idx = ((xPx / w) * 31f).roundToInt().coerceIn(0, 31)
                            val amp = (1f - (yPx / h) * 2f).coerceIn(-1f, 1f)
                            val base = if (ui.hexNeuralWt.any { abs(it) > 0.001f }) ui.hexNeuralWt else autoWt
                            val copy = base.copyOf()
                            copy[idx] = amp
                            ui.hexNeuralWt = copy
                        }
                        applyDrag(down.position.x, down.position.y)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull() ?: break
                            if (!ch.pressed) break
                            applyDrag(ch.position.x, ch.position.y)
                            ch.consume()
                        }
                    }
                }
                .testTag("$tagPrefix-wt-canvas"),
        ) {
            Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
                val w = size.width
                val h = size.height
                val midY = h * 0.5f
                drawLine(Color(0xFF1D2830), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())
                when (ui.oscViewMode.coerceIn(0, 3)) {
                    1 -> {
                        // 3D-WT stacked wavetable slices
                        for (slice in 4 downTo 0) {
                            val yOff = (slice - 2) * (h * 0.085f)
                            val xInset = slice * (w * 0.025f)
                            val span = (w - xInset * 2f).coerceAtLeast(1f)
                            val alpha = (0.28f + (4 - slice) * 0.16f).coerceIn(0f, 1f)
                            val path = Path()
                            for (i in wt32.indices) {
                                val x = xInset + (i / 31f) * span
                                val damp = 1f - slice * 0.08f
                                val y = midY + yOff - wt32[i] * damp * (h * 0.28f)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, cyan.copy(alpha = alpha), style = Stroke(width = (1.8f - slice * 0.15f).dp.toPx(), cap = StrokeCap.Round))
                        }
                    }
                    2 -> {
                        // SPEC: 16 harmonic magnitude bars via DFT on 32-node wt
                        val mags = FloatArray(16) { k ->
                            val harm = k + 1
                            var re = 0f
                            var im = 0f
                            for (n in wt32.indices) {
                                val ang = 2f * PI.toFloat() * harm * n / 32f
                                re += wt32[n] * cos(ang)
                                im -= wt32[n] * sin(ang)
                            }
                            hypot(re, im) / 16f
                        }
                        val peakMag = mags.maxOrNull()?.coerceAtLeast(0.05f) ?: 1f
                        val barW = (w / 16f) * 0.65f
                        val stepW = w / 16f
                        for (k in 0 until 16) {
                            val norm = (mags[k] / peakMag).coerceIn(0.04f, 1f)
                            val bh = norm * (h - 4f)
                            drawRoundRect(
                                color = if (k < 4) cyan else accent,
                                topLeft = Offset(k * stepW + (stepW - barW) * 0.5f, h - bh),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(2.dp.toPx()),
                            )
                        }
                    }
                    3 -> {
                        // XY quadrature Lissajous phase trace
                        val cx = w * 0.5f
                        val cy = h * 0.5f
                        val r = minOf(cx, cy) * 0.88f
                        val path = Path()
                        for (i in 0..32) {
                            val idx = i % 32
                            val x = cx + wt32[idx] * r
                            val y = cy - wt32[(idx + 8) % 32] * r
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawCircle(Color(0xFF1A252D), r, Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                        drawPath(path, cyan, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    else -> {
                        // WAVE: 32-node smooth waveform & control points
                        val path = Path()
                        for (i in wt32.indices) {
                            val x = (i / 31f) * w
                            val y = midY - wt32[i].coerceIn(-1f, 1f) * (h * 0.44f)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, cyan, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        for (i in wt32.indices) {
                            val x = (i / 31f) * w
                            val y = midY - wt32[i].coerceIn(-1f, 1f) * (h * 0.44f)
                            drawCircle(accent, radius = 2.2.dp.toPx(), center = Offset(x, y))
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cyan.copy(alpha = 0.16f))
                    .border(1.dp, cyan.copy(alpha = 0.60f), RoundedCornerShape(8.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        ui.hexNeuralWt = wt32.copyOf()
                        feed.sysexToFirmware(WorkstationSysEx.pushHexagonNeuralWt(trk, wt32, ddsModalGain))
                        feed.toast.show("Streamed Hexagon WT → T${trk + 1} Core", ToastCenter.Tone.OK, 1.5)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("$tagPrefix-stream-wt-btn"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "Stream Hexagon WT → Core",
                    Modifier.padding(horizontal = 6.dp),
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                    maxLines = 1,
                )
            }

            V100MiniBtn("SYNC NPU", "$tagPrefix-regen-wt-btn") {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                scope.launch {
                    val res = withContext(Dispatchers.Default) {
                        val runner = HexagonQnnRunner.shared
                        if (runner.loadedModelChecksumHex == null) {
                            runner.initialize(ctx)
                        }
                        val l4 = FloatArray(4) { idx ->
                            ((profile.latent8.getOrElse(idx) { 64 } - 64) / 63f).coerceIn(-1f, 1f)
                        }
                        runner.generateNeuralWavetable32(
                            modelId = style.ordinal,
                            morph = profile.formantShift * 100 / 127,
                            drive = profile.nnDrive,
                            latent4 = l4,
                            seed = trk + 1,
                        )
                    }
                    ui.hexNeuralWt = res.nodes32
                    liveAccelTag = res.acceleratorTag
                    lastInfUs = res.inferenceUs
                    feed.sysexToFirmware(WorkstationSysEx.pushHexagonNeuralWt(trk, res.nodes32, ddsModalGain))
                }
            }
        }
    }
}

/**
 * 7th Sound Lab Tab (`MIXER`): Live 4-Track + 16-Channel `GM Bus` Mixing Console & Dual-Filter Topology (`SER / PAR / SPLIT`).
 */
@Composable
fun MixerBusPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent
    val mix = ui.mixerState
    val gm = ui.gmBusState
    val trk = ui.activePart.coerceIn(0, 7)

    fun pushTrackMix(trackIndex: Int, nextMix: TrackMixerUiState) {
        val anySolo = nextMix.soloMask != 0
        val trackBit = 1 shl trackIndex
        val rawMuted = (nextMix.muteMask and trackBit) != 0
        val effMuted = rawMuted || (anySolo && (nextMix.soloMask and trackBit) == 0)
        val rawVol = nextMix.levels.getOrElse(trackIndex) { 100 }.coerceIn(0, 127)
        val effVol = if (effMuted) 0 else rawVol
        feed.sysexToFirmware(WorkstationSysEx.trackMixSet(trackIndex, effVol, effMuted))
        feed.midiToFirmware(byteArrayOf((0xB0 or (trackIndex and 0x0F)).toByte(), 7, effVol.toByte()))
    }

    fun applyTopology(topo: Int) {
        val next = mix.copy(filterTopology = topo.coerceIn(0, 2))
        ui.mixerState = next
        val vDual = ui.v100VitalisDual
        val chainOrder = if (topo == 1) 1 else 0
        ui.v100VitalisDual = vDual.copy(chainOrder = chainOrder)
        feed.sysexToFirmware(
            WorkstationSysEx.vitalisDualSet(
                trk = trk,
                warpBMode = vDual.warpBMode,
                warpBAmt = vDual.warpBAmt,
                smoothCubic = vDual.smoothCubic,
                chainOrder = chainOrder,
            )
        )
        val mb = ui.v100MbNeural
        val nextSplt = if (topo == 2) mb.spltMode.coerceAtLeast(1) else 0
        ui.v100MbNeural = mb.copy(spltMode = nextSplt)
        feed.sysexToFirmware(
            WorkstationSysEx.mbNeuralSet(
                trk = trk,
                spltMode = nextSplt,
                spltFreq = mb.spltFreq,
                loByp = mb.loByp,
                convlIr = mb.convlIr,
                convlDamp = mb.convlDamp,
                nnModel = mb.nnModel,
                nnDrive = mb.nnDrive,
                nnBias = mb.nnBias,
            )
        )
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // ---- Dual-Filter & Split Routing Topology
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("DUAL-FILTER TOPOLOGY · T${trk + 1}", cyan)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(cyan.copy(alpha = 0.16f))
                        .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            applyTopology((mix.filterTopology + 1) % 3)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("mixer-filter-topo-badge"),
                ) {
                    BasicText(
                        MIXER_FILTER_TOPOLOGIES.getOrElse(mix.filterTopology) { "SER" },
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                        maxLines = 1,
                    )
                }
            }
            V100SegmentedRow(
                title = "Routing",
                options = listOf("SER (F1→F2)", "PAR (F1||F2)", "SPLIT (LO/HI)"),
                selected = mix.filterTopology.coerceIn(0, 2),
                tagPrefix = "mixer-filter-topo",
                accent = cyan,
            ) { topo -> applyTopology(topo) }
        }

        // ---- Dynamic Workstation Mixer Console (4 or 8 disableable tracks)
        V100Card {
            val trkCount = ui.trackCount.coerceIn(1, 8)
            V100SectionHeader("MIXING CONSOLE", accent)
            val anySolo = mix.soloMask != 0
            for (t in 0 until trkCount) {
                val trackBit = 1 shl t
                val isSelected = trk == t
                val isOff = ui.isTrackDisabled(t)
                val isMuted = (mix.muteMask and trackBit) != 0
                val isSoloed = (mix.soloMask and trackBit) != 0
                val level = mix.levels.getOrElse(t) { 100 }.coerceIn(0, 127)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) Palette.sheetRaised.copy(alpha = 0.9f) else Color.Transparent)
                        .alpha(if (isOff) 0.58f else 1f)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier
                            .width(32.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isSelected) accent else Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.optimisticPartSelect(t)
                                feed.sysexToFirmware(WorkstationSysEx.partSelect(t))
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-select"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "T${t + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isSelected) Palette.sheetBackground else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }

                    // Track DSP Power ON/OFF toggle pill
                    Box(
                        Modifier
                            .width(34.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isOff) Palette.sheetRaised else Color(0xFF1F4E3D))
                            .border(
                                1.dp,
                                if (isOff) Palette.sheetBorder else Color(0xFF42D68A),
                                RoundedCornerShape(6.dp),
                            )
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val fullMask = (1 shl trkCount) - 1
                                val activeMaskBefore = fullMask and ui.partsOffMask.inv()
                                val turningOff = !isOff
                                val isLastActive = turningOff && activeMaskBefore == trackBit
                                if (!isLastActive) {
                                    ui.partsOffMask = ui.partsOffMask xor trackBit
                                }
                                val mode = if (isOff) WorkstationSysEx.TRACK_MODE_ON else WorkstationSysEx.TRACK_MODE_OFF
                                feed.sysexToFirmware(WorkstationSysEx.setTrackEnabled(t, mode))
                                feed.requestTelemRefresh(immediate = true)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-power"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            if (isOff) "OFF" else "ON",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isOff) Palette.sheetMuted else Color(0xFF6CF2AD),
                            ),
                            maxLines = 1,
                        )
                    }

                    // Mute indicator & toggle
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isMuted) Palette.recGlyph else Palette.sheetRaised)
                            .border(1.dp, if (isMuted) Palette.recGlyph else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val nextMask = mix.muteMask xor trackBit
                                val next = mix.copy(muteMask = nextMask)
                                ui.mixerState = next
                                pushTrackMix(t, next)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-mute"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "M",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isMuted) Color.White else Palette.sheetMuted2,
                            ),
                            maxLines = 1,
                        )
                    }

                    // Solo indicator & toggle
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSoloed) Color(0xFFF5B731) else Palette.sheetRaised)
                            .border(1.dp, if (isSoloed) Color(0xFFF5B731) else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val nextMask = mix.soloMask xor trackBit
                                val next = mix.copy(soloMask = nextMask)
                                ui.mixerState = next
                                for (idx in 0 until trkCount) pushTrackMix(idx, next)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-solo"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "S",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isSoloed) Color(0xFF0A1014) else if (anySolo) Palette.sheetMuted else Palette.sheetMuted2,
                            ),
                            maxLines = 1,
                        )
                    }

                    Box(Modifier.weight(1f)) {
                        DeckSliderRow(
                            title = "",
                            value = level.coerceIn(0, 127),
                            range = 0f..127f,
                            display = "$level",
                            accent = if (isMuted || isOff) Palette.sheetMuted else accent,
                            tag = "mixer-t${t + 1}-vol",
                            defaultValue = 100,
                        ) { nextVal ->
                            if (nextVal != level) {
                                val updatedLevels = List(8) { idx ->
                                    if (idx == t) nextVal else mix.levels.getOrElse(idx) { 100 }
                                }
                                val next = mix.copy(levels = updatedLevels)
                                ui.mixerState = next
                                pushTrackMix(t, next)
                            }
                        }
                    }
                }
            }
        }

        // ---- 16-Channel GM Backing Bus Console
        V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    V100SectionHeader("GM BUS MIXER", cyan)
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(Palette.sheetRaised)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        BasicText(
                            "${gm.activeVoices}V",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = cyan),
                            maxLines = 1,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    V100MiniBtn("SYNC", "mixer-gm-sync") {
                        feed.sysexToFirmware(WorkstationSysEx.midiGmQuery())
                    }
                    V100MiniBtn("PANIC", "mixer-gm-panic") {
                        feed.sysexToFirmware(WorkstationSysEx.midiGmAllNotesOff())
                    }
                    DeckToggleSwitch(
                        checked = gm.enabled,
                        onCheckedChange = { en ->
                            ui.gmBusState = gm.copy(enabled = en)
                            feed.sysexToFirmware(WorkstationSysEx.midiGmSetBus(en, gm.masterVol))
                        },
                        modifier = Modifier.testTag("mixer-gm-enable"),
                        accent = cyan,
                        contentDesc = "Enable GM Bus",
                    )
                }
            }

            V100SliderRow("GM Master", gm.masterVol, 0f..127f, "${gm.masterVol}", cyan, "mixer-gm-master-vol") { nextVol ->
                ui.gmBusState = gm.copy(masterVol = nextVol)
                feed.sysexToFirmware(WorkstationSysEx.midiGmSetBus(gm.enabled, nextVol))
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (ch in 0 until 16) {
                    val bit = 1 shl ch
                    val sel = gm.selectedCh == ch
                    val muted = (gm.muteMask and bit) != 0
                    val soloed = (gm.soloMask and bit) != 0
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                when {
                                    sel -> cyan
                                    soloed -> Color(0xFFF5B731).copy(alpha = 0.28f)
                                    muted -> Palette.recGlyph.copy(alpha = 0.25f)
                                    else -> Palette.sheetRaised
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    sel -> cyan
                                    soloed -> Color(0xFFF5B731)
                                    muted -> Palette.recGlyph
                                    else -> Palette.sheetBorder
                                },
                                RoundedCornerShape(7.dp),
                            )
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.gmBusState = gm.copy(selectedCh = ch)
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("mixer-gm-ch-${ch + 1}"),
                    ) {
                        BasicText(
                            if (ch == 9) "DR" else "${ch + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (sel) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            val selCh = gm.selectedCh.coerceIn(0, 15)
            val selBit = 1 shl selCh
            val selMuted = (gm.muteMask and selBit) != 0
            val selSoloed = (gm.soloMask and selBit) != 0
            val selVol = gm.channelVols.getOrElse(selCh) { 100 }.coerceIn(0, 127)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    "CH ${selCh + 1}",
                    Modifier.width(42.dp),
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText),
                    maxLines = 1,
                )
                V100MiniBtn(if (selMuted) "UNMUTE" else "MUTE", "mixer-gm-ch-mute") {
                    val nextMute = gm.muteMask xor selBit
                    ui.gmBusState = gm.copy(muteMask = nextMute)
                    feed.sysexToFirmware(WorkstationSysEx.midiGmSetMuteSolo(nextMute, gm.soloMask))
                }
                V100MiniBtn(if (selSoloed) "UNSOLO" else "SOLO", "mixer-gm-ch-solo") {
                    val nextSolo = gm.soloMask xor selBit
                    ui.gmBusState = gm.copy(soloMask = nextSolo)
                    feed.sysexToFirmware(WorkstationSysEx.midiGmSetMuteSolo(gm.muteMask, nextSolo))
                }
                Box(Modifier.weight(1f)) {
                    DeckSliderRow(
                        title = "",
                        value = selVol.coerceIn(0, 127),
                        range = 0f..127f,
                        display = "$selVol",
                        accent = cyan,
                        tag = "mixer-gm-ch-vol",
                        defaultValue = 100,
                    ) { nextVal ->
                        if (nextVal != selVol) {
                            val updated = gm.channelVols.toMutableList().apply { this[selCh] = nextVal }
                            ui.gmBusState = gm.copy(channelVols = updated)
                            feed.sysexToFirmware(WorkstationSysEx.midiGmSetChannel(ch = selCh, mode = 0, vol = nextVal))
                        }
                    }
                }
            }
        }
    }
}

private val SURGE_SCENE_MODE_NAMES = listOf("Single", "Dual", "KeySplit", "ChSplit")

private val SURGE_OSC_MODE_NAMES = listOf(
    "CLAS", "MODRN", "WTBL", "WINDW", "SINE", "FM2",
    "FM3", "STRING", "TWIST", "ALIAS", "SHNOISE", "AUDIOIN",
)

private val SURGE_FLT1_TYPE_NAMES = listOf(
    "LP12", "LP24", "LADDER", "OBXD", "K35", "DIODE",
    "HP", "BP", "NOTCH", "COMB", "WARP",
)

private val SURGE_WS_TYPE_NAMES = listOf(
    "OFF", "TANH", "ASYM", "FOLD", "SINE", "FUZZ",
)

private fun formatMidiNoteName(note: Int): String {
    val n = note.coerceIn(0, 127)
    val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val oct = (n / 12) - 1
    return "${names[n % 12]}$oct ($n)"
}

/**
 * 8th Sound Lab Tab (`SURGE`): `#53 SURGE XT v2` Dual-Scene A/B Inspector & Editor (`ED_CRV op 84`).
 */
@Composable
fun SurgeXtScenePanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent
    val st = ui.surge2State
    val trk = ui.activePart.coerceIn(0, 7)
    val selScene = st.selectedScene.coerceIn(0, 1)
    val scene = st.scene(selScene)

    fun sendOp84Field(fieldId: Int, rawValue: Int) {
        feed.sysexToFirmware(PresetCatalog.buildOp84SetFieldFrame(trk, fieldId, rawValue))
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- Global Dual-Scene Header & Mode Controls
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    V100SectionHeader("SURGE XT v2 · DUAL SCENE", cyan)
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (st.sx2Active) cyan.copy(alpha = 0.20f) else Palette.sheetRaised)
                            .border(1.dp, if (st.sx2Active) cyan else Palette.sheetBorder, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("surge-sx2-badge"),
                    ) {
                        BasicText(
                            if (st.sx2Active) "SX2 ON" else "SX2 IDLE",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = if (st.sx2Active) cyan else Palette.sheetMuted2),
                            maxLines = 1,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    V100MiniBtn("SYNC", "surge-op84-sync") {
                        feed.sysexToFirmware(PresetCatalog.buildOp84QueryFrame(trk))
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    V100MiniBtn("BROWSE", "surge-open-browser") {
                        ui.presetBrowserPackExpanded = false
                        ui.presetBrowserOpen = true
                    }
                }
            }

            V100SegmentedRow(
                title = "Scene Mode",
                options = SURGE_SCENE_MODE_NAMES,
                selected = st.sceneMode.coerceIn(0, 3),
                tagPrefix = "surge-scene-mode",
                accent = cyan,
            ) { mode ->
                ui.surge2State = st.copy(sceneMode = mode, sx2Active = true)
                sendOp84Field(PresetCatalog.SX2_FIELD_SCENE_MODE, mode)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }

            V100SliderRow(
                title = "Split Key",
                value = st.splitKey,
                range = 0f..127f,
                display = formatMidiNoteName(st.splitKey),
                accent = cyan,
                tag = "surge-split-key",
            ) { next ->
                ui.surge2State = st.copy(splitKey = next, sx2Active = true)
                sendOp84Field(PresetCatalog.SX2_FIELD_SPLIT_KEY, next)
            }

            val mixDisplay = when {
                st.sceneMix <= 4 -> "A 100%"
                st.sceneMix >= 123 -> "B 100%"
                else -> "${100 - (st.sceneMix * 100 / 127)}/${st.sceneMix * 100 / 127}"
            }
            V100SliderRow(
                title = "Scene Mix",
                value = st.sceneMix,
                range = 0f..127f,
                display = mixDisplay,
                accent = accent,
                tag = "surge-scene-mix",
            ) { next ->
                ui.surge2State = st.copy(sceneMix = next, sx2Active = true)
                sendOp84Field(PresetCatalog.SX2_FIELD_SCENE_MIX, next)
            }
        }

        // ---- Scene A / B Inspector & Editor
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("SCENE ${if (selScene == 0) "A" else "B"} ARCHITECTURE", accent)
                val wtBadgeText = when {
                    scene.wtSlot0 >= 0 && scene.wtName0.isNotBlank() -> "WT: ${scene.wtName0} (#${scene.wtSlot0})"
                    scene.wtSlot0 >= 0 -> "WT Slot #${scene.wtSlot0}"
                    scene.wtName0.isNotBlank() -> "WT: ${scene.wtName0}"
                    else -> "WT: ROM / Unbound"
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (scene.wtSlot0 >= 0) Palette.orange.copy(alpha = 0.18f) else Palette.sheetRaised)
                        .border(
                            1.dp,
                            if (scene.wtSlot0 >= 0) Palette.orange.copy(alpha = 0.65f) else Palette.sheetBorder,
                            RoundedCornerShape(50),
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("surge-wt-indicator"),
                ) {
                    BasicText(
                        wtBadgeText,
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontSize = dsp(11f),
                            color = if (scene.wtSlot0 >= 0) Palette.orange else Palette.sheetMuted2,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            V100SegmentedRow(
                title = "Edit Scene",
                options = listOf("SCENE A", "SCENE B"),
                selected = selScene,
                tagPrefix = "surge-scene-select",
                accent = accent,
            ) { scIdx ->
                ui.surge2State = st.copy(selectedScene = scIdx)
            }

            // Oscillators 1..3
            for (oscIdx in 0 until 3) {
                val osc = scene.oscs.getOrElse(oscIdx) { Surge2OscUiState() }
                val oscName = SURGE_OSC_MODE_NAMES.getOrElse(osc.type) { "CLAS" }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.sheetRaised.copy(alpha = 0.55f))
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (osc.active) cyan else Palette.sheetRaised)
                                .border(1.dp, if (osc.active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    val nextActive = !osc.active
                                    val updatedOscs = scene.oscs.toMutableList().apply {
                                        set(oscIdx, osc.copy(active = nextActive))
                                    }
                                    ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                                    sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 1), if (nextActive) 1 else 0)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("surge-osc${oscIdx + 1}-active"),
                        ) {
                            BasicText(
                                "OSC ${oscIdx + 1}",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (osc.active) Color(0xFF0A1014) else Palette.sheetMuted2,
                                ),
                            )
                        }

                        V100MiniBtn("◀", "surge-osc${oscIdx + 1}-mode-prev") {
                            val nextType = (osc.type + SURGE_OSC_MODE_NAMES.size - 1) % SURGE_OSC_MODE_NAMES.size
                            val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(type = nextType)) }
                            ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                            sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 0), nextType)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF0B0E14))
                                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .testTag("surge-osc${oscIdx + 1}-mode"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                "${osc.type}: $oscName",
                                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                                maxLines = 1,
                            )
                        }
                        V100MiniBtn("▶", "surge-osc${oscIdx + 1}-mode-next") {
                            val nextType = (osc.type + 1) % SURGE_OSC_MODE_NAMES.size
                            val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(type = nextType)) }
                            ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                            sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 0), nextType)
                        }
                    }

                    V100SliderRow(
                        title = "Osc ${oscIdx + 1} Level",
                        value = osc.level,
                        range = 0f..127f,
                        display = "${osc.level}",
                        accent = cyan,
                        tag = "surge-osc${oscIdx + 1}-level",
                    ) { nextLvl ->
                        val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(level = nextLvl)) }
                        ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                        sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 2), nextLvl)
                    }

                    V100SliderRow(
                        title = "Osc ${oscIdx + 1} Pitch",
                        value = osc.pitch,
                        range = -48f..48f,
                        display = if (osc.pitch > 0) "+${osc.pitch}st" else "${osc.pitch}st",
                        accent = accent,
                        tag = "surge-osc${oscIdx + 1}-pitch",
                    ) { nextPitch ->
                        val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(pitch = nextPitch)) }
                        ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                        sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 3), nextPitch + 48)
                    }
                }
            }

            // Filter 1 Type, Cutoff, Resonance
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    "Filter 1",
                    Modifier.width(72.dp),
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
                )
                V100MiniBtn("◀", "surge-flt1-type-prev") {
                    val nextType = (scene.flt1Type + SURGE_FLT1_TYPE_NAMES.size - 1) % SURGE_FLT1_TYPE_NAMES.size
                    ui.surge2State = st.withScene(selScene, scene.copy(flt1Type = nextType)).copy(sx2Active = true)
                    sendOp84Field(PresetCatalog.sx2SceneField(selScene, 1), nextType)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .testTag("surge-flt1-type"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        SURGE_FLT1_TYPE_NAMES.getOrElse(scene.flt1Type) { "LP12" },
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
                        maxLines = 1,
                    )
                }
                V100MiniBtn("▶", "surge-flt1-type-next") {
                    val nextType = (scene.flt1Type + 1) % SURGE_FLT1_TYPE_NAMES.size
                    ui.surge2State = st.withScene(selScene, scene.copy(flt1Type = nextType)).copy(sx2Active = true)
                    sendOp84Field(PresetCatalog.sx2SceneField(selScene, 1), nextType)
                }
            }

            V100SliderRow(
                title = "Flt 1 Cutoff",
                value = scene.flt1Cutoff,
                range = 0f..127f,
                display = "${scene.flt1Cutoff}",
                accent = accent,
                tag = "surge-flt1-cutoff",
            ) { next ->
                ui.surge2State = st.withScene(selScene, scene.copy(flt1Cutoff = next)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 2), next)
            }

            V100SliderRow(
                title = "Flt 1 Reso",
                value = scene.flt1Res,
                range = 0f..127f,
                display = "${scene.flt1Res}",
                accent = accent,
                tag = "surge-flt1-res",
            ) { next ->
                ui.surge2State = st.withScene(selScene, scene.copy(flt1Res = next)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 3), next)
            }

            // Waveshaper
            V100SegmentedRow(
                title = "Shaper",
                options = SURGE_WS_TYPE_NAMES,
                selected = scene.wsType.coerceIn(0, SURGE_WS_TYPE_NAMES.lastIndex),
                tagPrefix = "surge-ws-type",
                accent = Palette.orange,
            ) { nextWs ->
                ui.surge2State = st.withScene(selScene, scene.copy(wsType = nextWs)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 10), nextWs)
            }

            V100SliderRow(
                title = "WS Drive",
                value = scene.wsDrive,
                range = 0f..127f,
                display = "${scene.wsDrive}",
                accent = Palette.orange,
                tag = "surge-ws-drive",
            ) { nextDrive ->
                ui.surge2State = st.withScene(selScene, scene.copy(wsDrive = nextDrive)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 11), nextDrive)
            }
        }
    }
}
