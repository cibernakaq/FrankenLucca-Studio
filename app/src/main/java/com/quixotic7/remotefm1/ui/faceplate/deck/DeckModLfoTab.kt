// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Studio Deck Tab 4 (4 · MOD / LFO + XYZ):
//   - LFO 1 & 2 Chaos / PATH 2D XY Canvas (ED_CRV op 120)
//   - HYPER8 3-LFO + 8-Step Programmable Step-LFO bars (ED_CRV op 90 sub 3)
//   - SMAT 40 active slot summary & quick matrix launcher
//   - Spacious Ergonomic 3D XYZ Morph Pad (Xyz3dPadView)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.Hyper8V2LfoUiState
import com.quixotic7.remotefm1.ui.faceplate.KeybedThemeStore
import com.quixotic7.remotefm1.ui.faceplate.LfoChaosCard
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.Xyz3dPadView
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.faceplate.smatDestLabel
import com.quixotic7.remotefm1.ui.faceplate.smatSourceLabel
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import kotlin.math.abs
import kotlin.math.roundToInt

private val H8_LFO_SHAPES = listOf("SIN", "TRI", "SAW", "SQR", "S&H", "RND", "EXP", "STEP8")
private val H8_LFO_DSTS = listOf("OFF", "FLT1", "FLT2", "PTCH", "FM", "MRPH", "PW", "AMP")

@Composable
internal fun rememberDeckModLfoTabSpec(
    theme: Theme,
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    isActiveTab: Boolean = true,
): DeckGeometryATabSpec {
    val trk = ui.activePart.coerceIn(0, 7)
    val h8 = ui.hyper8V2State
    val lfoIdx = h8.selectedLfo.coerceIn(0, 2)
    val lfo = h8.lfos.getOrElse(lfoIdx) { Hyper8V2LfoUiState() }

    fun pushLfo(next: Hyper8V2LfoUiState) {
        val nextList = h8.lfos.toMutableList().apply { set(lfoIdx, next) }
        ui.hyper8V2State = h8.copy(lfos = nextList)
        feed.sysexToFirmware(
            WorkstationSysEx.hyper8V2SetLfo(
                trk = trk,
                lfoIdx = lfoIdx,
                shape = next.shape,
                rate = next.rate,
                depth = next.depth,
                dst = next.dst,
                phaseMode = next.phaseMode,
                fadeIn = next.fadeIn,
            )
        )
    }

    val activeSlots = ui.modSlots.filter { it.isActive }
    var atSens by remember(trk) { mutableIntStateOf(2) }
    var atAmt by remember(trk) { mutableIntStateOf(0) }
    var lfoRate by remember(trk) { mutableIntStateOf(42) }
    val contextKnobs = listOf(
        DeckContextKnobSpec("RATE", lfo.rate, defaultValue = 48) { pushLfo(lfo.copy(rate = it)) },
        DeckContextKnobSpec("DEPTH", lfo.depth, -64f..63f, lfo.depth.let { if (it > 0) "+$it" else "$it" }, defaultValue = 0) { pushLfo(lfo.copy(depth = it)) },
        DeckContextKnobSpec("FADE IN", lfo.fadeIn, defaultValue = 0) { pushLfo(lfo.copy(fadeIn = it)) },
        DeckContextKnobSpec("SHAPE", lfo.shape, 0f..7f, H8_LFO_SHAPES.getOrElse(lfo.shape) { "SIN" }, defaultValue = 0) { pushLfo(lfo.copy(shape = it)) },
        DeckContextKnobSpec("DEST", lfo.dst, 0f..7f, H8_LFO_DSTS.getOrElse(lfo.dst) { "OFF" }, defaultValue = 0) { pushLfo(lfo.copy(dst = it)) },
        DeckContextKnobSpec("AT SENS", atSens, 0f..10f, "$atSens", defaultValue = 2) { atSens = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_ATSNS, it)) },
        DeckContextKnobSpec("AT AMT", atAmt, -64f..63f, atAmt.let { if (it > 0) "+$it" else "$it" }, defaultValue = 0) { atAmt = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_ATAMT, it)) },
        DeckContextKnobSpec("LFO RATE", lfoRate, defaultValue = 42) { lfoRate = it; feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_LRATE, it)) },
    )

    return DeckGeometryATabSpec(
        lcdPageLabel = "LCD: LFO & SMAT",
        bankATitle = "HYPER8 3-LFO & SHAPE",
        bankAContent = {
            DeckSegmentedRow("Slot", listOf("LFO 1", "LFO 2", "LFO 3"), lfoIdx, "h8-lfo-slot", accent, compactTitleWidth = true) {
                ui.hyper8V2State = h8.copy(selectedLfo = it)
            }
            DeckSegmentedRow("Shape", H8_LFO_SHAPES, lfo.shape.coerceIn(0, 7), "h8-lfo-shape", accent, compactTitleWidth = true) {
                pushLfo(lfo.copy(shape = it))
            }
            DeckSegmentedRow("Dest", H8_LFO_DSTS, lfo.dst.coerceIn(0, 7), "h8-lfo-dst", DECK_ACCENT_ENV, compactTitleWidth = true) {
                pushLfo(lfo.copy(dst = it))
            }
            DeckSegmentedRow("Phase", listOf("FREE", "KEY SYNC"), lfo.phaseMode.coerceIn(0, 1), "h8-lfo-phase", accent, compactTitleWidth = true) {
                pushLfo(lfo.copy(phaseMode = it))
            }
        },
        bankB1Title = "LFO RATE, DEPTH & FADE",
        bankB1LedOn = lfo.dst != 0,
        bankB1Content = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                DeckHardwareKnob("RATE", lfo.rate, 0f..127f, "${lfo.rate}", accent, "h8-lfo-rate", defaultValue = 48, knobSize = 44.dp, modifier = Modifier.weight(1f)) {
                    pushLfo(lfo.copy(rate = it))
                }
                DeckHardwareKnob(
                    "DEPTH",
                    lfo.depth,
                    -64f..63f,
                    lfo.depth.let { if (it > 0) "+$it" else "$it" },
                    DECK_ACCENT_OSC,
                    "h8-lfo-depth",
                    defaultValue = 0,
                    bipolar = true,
                    knobSize = 44.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    pushLfo(lfo.copy(depth = it))
                }
                DeckHardwareKnob("FADE IN", lfo.fadeIn, 0f..127f, "${lfo.fadeIn}", DECK_ACCENT_ENV, "h8-lfo-fade", defaultValue = 0, knobSize = 44.dp, modifier = Modifier.weight(1f)) {
                    pushLfo(lfo.copy(fadeIn = it))
                }
            }
        },
        bankB2Title = "SMAT 40 QUICK SUMMARY (${activeSlots.size})",
        bankB2LedOn = activeSlots.isNotEmpty(),
        bankB2Content = {
            if (activeSlots.isEmpty()) {
                BasicText(
                    "No active modulation slots on T${trk + 1}. Use Patch Bay below to assign.",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11.5f), color = LocalDeckTheme.current.textMuted),
                )
            } else {
                for (slot in activeSlots.take(3)) {
                    BasicText(
                        "M${slot.slotIndex + 1}: ${smatSourceLabel(slot.src)} → ${smatDestLabel(slot.dst)} (${slot.amt}%)",
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11.5f), color = LocalDeckTheme.current.textPrimary),
                    )
                }
            }
        },
        contextTitle = "LIVE MACRO & MODULATION ENCODER STRIP (4 · MOD / XYZ)",
        contextKnobs = contextKnobs,
        lowerStripContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeckRackModule(title = "3D XYZ MORPH PAD", accent = accent, ledOn = isActiveTab, modifier = Modifier.weight(1.02f)) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val padW = maxWidth.value.coerceAtLeast(240f)
                        Xyz3dPadView(
                            theme = theme,
                            feed = feed,
                            ui = ui,
                            w = padW,
                            h = 152f,
                            keybedTheme = KeybedThemeStore.current,
                            modifier = Modifier.testTag("deck-xyz-pad"),
                        )
                    }
                }
                DeckRackModule(
                    title = "8-STEP LFO & SMAT 40 PATCH BAY",
                    accent = accent,
                    ledOn = isActiveTab,
                    modifier = Modifier.weight(0.98f),
                    headerTrailing = {
                        DeckMiniBtn("OPEN SMAT 40", "deck-smat-open", active = true, accent = accent) {
                            ui.openModSlot(0, feed)
                        }
                    },
                ) {
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .height(106.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DECK_OLED)
                            .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                            .testTag("hyper8-steplfo-canvas")
                            .pointerInput(trk) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    fun applyStep(pos: Offset) {
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val stepIdx = ((pos.x / w).coerceIn(0f, 0.9999f) * 8f).toInt().coerceIn(0, 7)
                                        val bipolar = ((1f - (pos.y / h).coerceIn(0f, 1f)) * 127f - 64f).roundToInt().coerceIn(-64, 63)
                                        val steps = ui.hyper8V2State.lfo3Steps.toMutableList()
                                        steps[stepIdx] = bipolar
                                        ui.hyper8V2State = ui.hyper8V2State.copy(lfo3Steps = steps)
                                        feed.sysexToFirmware(WorkstationSysEx.hyper8V2SetLfo3Steps(trk, steps))
                                    }
                                    applyStep(down.position)
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!c.pressed) break
                                        c.consume()
                                        applyStep(c.position)
                                    }
                                }
                            },
                    ) {
                        val w = size.width
                        val h = size.height
                        val midY = h * 0.5f
                        drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, midY), Offset(w, midY), 1.0f)
                        val stepW = w / 8f
                        val barW = stepW * 0.70f
                        for (i in 0 until 8) {
                            val v = h8.lfo3Steps.getOrElse(i) { 0 }.coerceIn(-64, 63)
                            val x = i * stepW + (stepW - barW) * 0.5f
                            val frac = abs(v) / 64f
                            val bh = (frac * (h * 0.45f)).coerceAtLeast(3f)
                            val top = if (v >= 0) midY - bh else midY
                            drawRoundRect(
                                color = if (v >= 0) accent else DECK_ACCENT_ENV,
                                topLeft = Offset(x, top),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(2.5f, 2.5f),
                            )
                        }
                    }
                    LfoChaosCard(ui = ui, feed = feed)
                }
            }
                CoreLfoProCard(ui = ui, feed = feed, accent = accent)
                TapToMapQuickBar(ui = ui, feed = feed, accent = accent)
                MsegTouchCanvasCard(ui = ui, feed = feed, accent = accent)
                FlavourAndNoteLocksCard(ui = ui, feed = feed, accent = accent)
            }
        },
    )
}

@Composable
internal fun TapToMapQuickBar(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val pal = LocalDeckTheme.current
    val sources = listOf(1 to "LFO1", 2 to "LFO2", 3 to "ENV2", 5 to "MSEG", 10 to "VEL", 11 to "AT", 12 to "MOD")
    val dests = listOf(1 to "CUT", 2 to "RES", 3 to "SHP", 4 to "PIT", 5 to "PAN", 6 to "AMP", 8 to "E1", 9 to "E2")
    var armSrc by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Tap source -> tap dest to bind SMAT 40") }

    DeckCard(Modifier.fillMaxWidth().testTag("tap-to-map-bar")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BasicText("TAP-TO-MAP (SMAT 40)", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = pal.textAccent(accent)))
            BasicText(status, style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(9.5f), color = pal.textMuted))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            sources.forEach { (id, lbl) ->
                DeckMiniBtn(lbl, "t2m-src-$id", active = armSrc == id, accent = accent, modifier = Modifier.weight(1f)) {
                    armSrc = if (armSrc == id) 0 else id
                    status = if (armSrc != 0) "Armed $lbl -> pick destination" else "Cancelled"
                }
            }
        }
        if (armSrc != 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                dests.forEach { (id, lbl) ->
                    DeckMiniBtn(lbl, "t2m-dst-$id", active = false, accent = DECK_ACCENT_ENV, modifier = Modifier.weight(1f)) {
                        val freeSlot = ui.smatSlots.indexOfFirst { it.src == 0 || it.dst == 0 }.takeIf { it >= 0 } ?: 0
                        feed.sysexToFirmware(WorkstationSysEx.smatWriteSlot(trk, freeSlot, armSrc, id, 0, 0, 45, false))
                        status = "Mapped slot M${freeSlot + 1} -> $lbl (+45%)"
                        armSrc = 0
                    }
                }
            }
        }
    }
}

private val CORE_LFO_WAVES = listOf("SIN", "TRI", "SAW", "SQR", "S&H", "CHAO", "SHPR", "PRLN", "LRNZ", "RSLR", "PATH")
private val CORE_LFO_DOTTED = listOf("STD", "1/4D", "1/8D", "1/16D")

@Composable
internal fun CoreLfoProCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    var selLfo by remember(trk) { mutableIntStateOf(0) }
    var polyMode by remember(trk, selLfo) { mutableIntStateOf(0) }
    var oneshot by remember(trk, selLfo) { mutableIntStateOf(0) }
    var delayMs by remember(trk, selLfo) { mutableIntStateOf(0) }
    var dotted by remember(trk, selLfo) { mutableIntStateOf(0) }
    var wave by remember(trk, selLfo) { mutableIntStateOf(0) }
    var rate by remember(trk, selLfo) { mutableIntStateOf(42) }

    fun push() {
        feed.sysexToFirmware(
            WorkstationSysEx.lfoProSet(trk, selLfo, polyMode == 1, oneshot == 1, delayMs, dotted, wave)
        )
    }

    DeckCard(modifier.fillMaxWidth().testTag("core-lfo-pro-card")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "CORE LFO 1 / LFO 2 PRO · T${trk + 1} (POLY · ONE-SHOT · DOTTED)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DeckMiniBtn("LFO 1", "core-lfo-sel-0", active = selLfo == 0, accent = accent) { selLfo = 0 }
                DeckMiniBtn("LFO 2", "core-lfo-sel-1", active = selLfo == 1, accent = accent) { selLfo = 1 }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckMiniBtn(if (polyMode == 1) "POLY" else "GLOBAL", "core-lfo-poly", active = polyMode == 1, accent = accent) {
                polyMode = 1 - polyMode; push()
            }
            DeckMiniBtn(if (oneshot == 1) "1-SHOT" else "LOOP", "core-lfo-1shot", active = oneshot == 1, accent = DECK_ACCENT_ENV) {
                oneshot = 1 - oneshot; push()
            }
            Box(Modifier.weight(1f)) {
                DeckSegmentedRow("Sync", CORE_LFO_DOTTED, dotted, "core-lfo-dot", DECK_ACCENT_FLT, compactTitleWidth = true) {
                    dotted = it; push()
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckHardwareKnob("RATE", rate, 0f..127f, "$rate", accent, "core-lfo-rate", defaultValue = 42, knobSize = 36.dp, modifier = Modifier.weight(1f)) { v ->
                rate = v
                if (selLfo == 0) feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_LRATE, v))
                else push()
            }
            DeckHardwareKnob("WAVE", wave, 0f..10f, CORE_LFO_WAVES.getOrElse(wave) { "SIN" }, DECK_ACCENT_OSC, "core-lfo-wave", defaultValue = 0, knobSize = 36.dp, modifier = Modifier.weight(1f)) { v ->
                wave = v.coerceIn(0, 10)
                if (selLfo == 0) feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_LWAVE, wave.coerceAtMost(5)))
                push()
            }
            DeckHardwareKnob("DELAY", delayMs, 0f..127f, "${delayMs * 10}ms", DECK_ACCENT_ENV, "core-lfo-delay", defaultValue = 0, knobSize = 36.dp, modifier = Modifier.weight(1f)) { v ->
                delayMs = v; push()
            }
        }
    }
}
