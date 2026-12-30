// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation Desktop Mode knobs & OLED flank rails (split from WorkstationControls.kt):
//   - WorkstationOledFlankRails (left/right assignable PAGE/PRST/etc. rails)
//   - MacroKnobView (+ MacroActionButton), WorkstationNavKnobDeck
//   - PerfQuadKnobView, Row2ParamKnobView, WorkstationParamDeck
package com.quixotic7.remotefm1.ui.faceplate

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.AppModel
import com.quixotic7.remotefm1.midi.TouchMode
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkstationOledFlankRails(
    leftRect: PRect?,
    rightRect: PRect?,
    m: FaceplateLayout.Mapper,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }

    val leftSlots = remember {
        mutableStateListOf<RailSlotAction>().apply {
            RailSlotAction.DEFAULT_LEFT.forEachIndexed { idx, def ->
                add(RailSlotAction.of(prefs.getString("rail_left_$idx", def.id), def))
            }
        }
    }
    val rightSlots = remember {
        mutableStateListOf<RailSlotAction>().apply {
            RailSlotAction.DEFAULT_RIGHT.forEachIndexed { idx, def ->
                add(RailSlotAction.of(prefs.getString("rail_right_$idx", def.id), def))
            }
        }
    }
    var favOn by remember { mutableStateOf(false) }
    var clickOn by remember { mutableStateOf(false) }
    var trackMuted by remember { mutableStateOf(false) }
    var vocMenuOpen by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<Pair<Boolean, Int>?>(null) } // (isRight, index)

    fun toggleMicAfterPermission() {
        val model = AppModel.peek()
        val nextOn = if (model != null) {
            model.toggleVocoderMic()
        } else {
            !ui.vocoderDeck.micActive
        }
        ui.vocoderDeck = ui.vocoderDeck.copy(micActive = nextOn)
        feed.sysexToFirmware(WorkstationSysEx.vocoderMicToggle(ui.activePart, nextOn))
        feed.toast.show(
            if (nextOn) "Vocoder Mic ON (Oboe live input)" else "Vocoder Mic OFF",
            if (nextOn) ToastCenter.Tone.OK else ToastCenter.Tone.NEUTRAL,
            1.8,
        )
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            toggleMicAfterPermission()
        } else {
            feed.toast.show("Microphone permission required for VOC MIC", ToastCenter.Tone.NEUTRAL, 2.2)
        }
    }

    LaunchedEffect(ui.pendingMicPermRequest) {
        if (ui.pendingMicPermRequest) {
            ui.pendingMicPermRequest = false
            val granted = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                val ok = AppModel.peek()?.setVocoderMic(true) ?: false
                ui.vocoderDeck = ui.vocoderDeck.copy(micActive = ok)
            } else {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val audioFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { stageVocoderAudioUri(ctx, uri, ui, feed) }
        }
    }

    val micGranted = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val model = AppModel.peek()
    val micActive = if (model != null) {
        val fid = model.current?.firmwareID ?: "frankenlucca"
        model.audioIn.isOn(fid) && model.audioIn.granted
    } else {
        ui.vocoderDeck.micActive
    }
    val fineActive = feed.effectivePrecision == KnobPrecision.FINE || feed.effectivePrecision == KnobPrecision.SUPER_FINE

    fun invokeAction(act: RailSlotAction) {
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        when (act) {
            RailSlotAction.PAGE_PREV -> feed.sysexToFirmware(WorkstationSysEx.pageStep(-1))
            RailSlotAction.PAGE_NEXT -> feed.sysexToFirmware(WorkstationSysEx.pageStep(1))
            RailSlotAction.PRST_PREV -> {
                ui.resetModWheel(feed)
                feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(-1))
                feed.requestTelemRefresh(immediate = true)
            }
            RailSlotAction.PRST_NEXT -> {
                ui.resetModWheel(feed)
                feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(1))
                feed.requestTelemRefresh(immediate = true)
            }
            RailSlotAction.FAV_TOGGLE -> {
                favOn = !favOn
                val eng = ui.liveEngineId ?: 0
                feed.sysexToFirmware(WorkstationSysEx.favoriteSet(eng, 0, favOn))
                feed.toast.show(if (favOn) "Preset ★ Favorite ON" else "Preset ★ Favorite OFF", ToastCenter.Tone.NEUTRAL, 1.3)
            }
            RailSlotAction.XYZ_DRAWER -> ui.xyzDrawerOpen = !ui.xyzDrawerOpen
            RailSlotAction.TRACK_MUTE -> {
                trackMuted = !trackMuted
                feed.sysexToFirmware(WorkstationSysEx.partMute(ui.activePart, 2))
            }
            RailSlotAction.CLICK_TOGGLE -> {
                clickOn = !clickOn
                feed.sysexToFirmware(WorkstationSysEx.skiffStep(2, 0))
                feed.toast.show(if (clickOn) "Metronome ON" else "Metronome OFF", ToastCenter.Tone.NEUTRAL, 1.2)
            }
            RailSlotAction.COMPARE_AB -> {
                feed.sysexToFirmware(
                    if (ui.compareHasA) WorkstationSysEx.compareToggle() else WorkstationSysEx.compareSnapshot(),
                )
            }
            RailSlotAction.VOC_POPOVER -> vocMenuOpen = true
            RailSlotAction.VOC_MIC -> {
                if (!micGranted && AppModel.peek() != null) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                else toggleMicAfterPermission()
            }
            RailSlotAction.VOC_FILE -> audioFileLauncher.launch(arrayOf("audio/*", "audio/wav", "audio/x-wav", "audio/mpeg", "audio/flac", "audio/ogg"))
            RailSlotAction.FINE_TOGGLE -> {
                val next = if (feed.knobPrecision == KnobPrecision.FINE) KnobPrecision.NORMAL else KnobPrecision.FINE
                feed.knobPrecision = next
                feed.toast.show("Knob precision: ${next.label}", ToastCenter.Tone.NEUTRAL, 1.5)
            }
            RailSlotAction.STEP1_LOCK -> {
                ui.knobStepLock = !ui.knobStepLock
                feed.toast.show(if (ui.knobStepLock) "STEP-1 Lock ON" else "STEP-1 Lock OFF", ToastCenter.Tone.NEUTRAL, 1.5)
            }
            RailSlotAction.HOLD_LATCH -> {
                ui.arpLatchActive = !ui.arpLatchActive
                feed.sysexToFirmware(WorkstationSysEx.arpLatch(null))
            }
            RailSlotAction.MANUAL_SNAP -> triggerManualSnapshot(feed)
            RailSlotAction.PANIC -> {
                feed.midiToFirmware(byteArrayOf((0xB0 or (ui.activePart and 0x0F)).toByte(), 123, 0))
                feed.toast.show("All Notes Off (Panic)", ToastCenter.Tone.NEUTRAL, 1.2)
            }
        }
    }

    fun isActive(act: RailSlotAction): Boolean = when (act) {
        RailSlotAction.FAV_TOGGLE -> favOn
        RailSlotAction.XYZ_DRAWER -> ui.xyzDrawerOpen
        RailSlotAction.TRACK_MUTE -> trackMuted
        RailSlotAction.CLICK_TOGGLE -> clickOn
        RailSlotAction.COMPARE_AB -> ui.compareHasA
        RailSlotAction.VOC_POPOVER -> micActive || ui.vocoderDeck.fileLoaded
        RailSlotAction.VOC_MIC -> micActive
        RailSlotAction.VOC_FILE -> ui.vocoderDeck.fileLoaded
        RailSlotAction.FINE_TOGGLE -> fineActive
        RailSlotAction.STEP1_LOCK -> ui.knobStepLock || feed.effectivePrecision == KnobPrecision.STEP_ONE
        RailSlotAction.HOLD_LATCH -> ui.arpLatchActive
        else -> false
    }

    fun accentFor(act: RailSlotAction): Color = when (act) {
        RailSlotAction.FAV_TOGGLE -> Color(0xFFFFB020)
        RailSlotAction.XYZ_DRAWER, RailSlotAction.VOC_FILE -> Color(0xFF3EE8C8)
        RailSlotAction.TRACK_MUTE, RailSlotAction.VOC_MIC, RailSlotAction.PANIC -> Palette.recGlyph
        RailSlotAction.CLICK_TOGGLE, RailSlotAction.COMPARE_AB, RailSlotAction.HOLD_LATCH -> theme.led.color
        else -> Palette.sheetAccent
    }

    @Composable
    fun RenderRailColumn(
        rect: PRect,
        slots: List<RailSlotAction>,
        isRight: Boolean,
        railTag: String,
    ) {
        val mapped = m.rect(rect)
        val compact = mapped.h < 160f
        val fontSize = max(6.8f, min(10f, mapped.w * 0.19f))
        Column(
            Modifier
                .place(mapped)
                .testTag(railTag),
            verticalArrangement = Arrangement.spacedBy(max(3f, 5f * m.s).dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            slots.forEachIndexed { idx, act ->
                val active = isActive(act)
                val accent = accentFor(act)
                val lbl = if (compact) act.shortLabel else act.label
                val bg = if (active) lerp(theme.bed.color, theme.hi.color, 0.72f) else theme.bed.color.copy(alpha = 0.65f)
                val brd = if (active) accent.copy(alpha = 0.80f) else theme.label.color.copy(alpha = 0.18f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(bg)
                        .border(1.dp, brd, RoundedCornerShape(9.dp))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { invokeAction(act) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                editingSlot = isRight to idx
                            },
                        )
                        .testTag(act.tag)
                        .semantics { contentDescription = "$lbl (long press to customize)"; role = Role.Button },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        lbl,
                        Modifier.padding(horizontal = 2.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(fontSize),
                            color = if (active) accent else theme.keyText.color,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize)),
                    )
                    if (act == RailSlotAction.VOC_POPOVER) {
                        androidx.compose.material3.DropdownMenu(
                            expanded = vocMenuOpen,
                            onDismissRequest = { vocMenuOpen = false },
                        ) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { BasicText(if (micActive) "VOC MIC: ON" else "VOC MIC: OFF", style = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.hardware)) },
                                onClick = { vocMenuOpen = false; invokeAction(RailSlotAction.VOC_MIC) },
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { BasicText(if (ui.vocoderDeck.fileLoaded) "LOAD VOC FILE (loaded)" else "LOAD VOC FILE…", style = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.hardware)) },
                                onClick = { vocMenuOpen = false; invokeAction(RailSlotAction.VOC_FILE) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (leftRect != null) RenderRailColumn(leftRect, leftSlots, isRight = false, railTag = "oled-left-rail")
    if (rightRect != null) RenderRailColumn(rightRect, rightSlots, isRight = true, railTag = "oled-right-rail")

    editingSlot?.let { (isRight, idx) ->
        androidx.compose.material3.DropdownMenu(
            expanded = true,
            onDismissRequest = { editingSlot = null },
        ) {
            RailSlotAction.entries.forEach { candidate ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { BasicText(candidate.label, style = TextStyle(color = Palette.sheetText, fontFamily = RfmFonts.hardware)) },
                    onClick = {
                        val key = if (isRight) "rail_right_$idx" else "rail_left_$idx"
                        prefs.edit().putString(key, candidate.id).apply()
                        if (isRight) rightSlots[idx] = candidate else leftSlots[idx] = candidate
                        editingSlot = null
                    },
                )
            }
        }
    }
}

/**
 * Macro rotary encoder (TIMB, ENV, FILT, CHAR, MOTN, SPAC, DRIV, PTCH -> MIDI CC 56..63)
 * with glowing bipolar LED ring arc around the cap and slim latching `M1..M8` action button.
 */
@Composable
fun MacroKnobView(
    spec: MacroSpec,
    size: Float,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    modifier: Modifier = Modifier,
    labelWidth: Float? = null,
) {
    val lf = max(9f, Math.round(size * 0.17f).toFloat())
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    var dragging by remember(spec.index) { mutableStateOf(false) }
    val value = ui.macroValues[spec.index]
    val stacked = size >= 34f
    val capSize = if (stacked) size * 0.68f else size
    val cellW = if (stacked) size + 28f else size + 44f
    val cellH = lf + 6f + size + 6f
    val knobTopOffset = if (stacked) lf + 2f else lf + 4f

    val macroTargetId = "M${spec.index + 1}"
    val dragModifier = Modifier.pointerInput(spec, feed, ui, capSize, knobTopOffset) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            if (feed.learnActive) {
                feed.learn.pick(macroTargetId)
                return@awaitEachGesture
            }
            val centerX = this.size.width / 2f
            val centerY = (knobTopOffset + capSize / 2f) * density
            var activePrecision = feed.knobPrecision
            var anchorPos = down.position
            var startVal = ui.macroValues[spec.index]
            var lastSent = startVal
            var accumAngleDeg = 0f
            var prevAngleDeg: Float? = null
            var axis = 0 // 0=undecided, 1=vertical, 3=direct angular
            dragging = true
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    val twoFinger = ev.changes.count { it.pressed } >= 2
                    val nextPrec = if (twoFinger) {
                        if (feed.knobPrecision == KnobPrecision.NORMAL) KnobPrecision.FINE else KnobPrecision.SUPER_FINE
                    } else {
                        feed.knobPrecision
                    }
                    if (nextPrec != activePrecision) {
                        activePrecision = nextPrec
                        anchorPos = c.position
                        startVal = ui.macroValues[spec.index]
                        accumAngleDeg = 0f
                        prevAngleDeg = KnobSpec.pointerAngleDeg(
                            (c.position.x - centerX) / density,
                            (c.position.y - centerY) / density,
                        )
                    }
                    feed.activeModifierPrecision = if (twoFinger) nextPrec else null

                    val dy = (c.position.y - anchorPos.y) / density
                    val totalDx = (c.position.x - down.position.x) / density
                    val totalDy = (c.position.y - down.position.y) / density
                    if (!c.pressed) break
                    c.consume()

                    val mode = feed.touchMode
                    if (axis == 0) {
                        if (max(abs(totalDx), abs(totalDy)) <= 5f) continue
                        if (mode == TouchMode.DIRECT) {
                            val curDxC = (c.position.x - centerX) / density
                            val curDyC = (c.position.y - centerY) / density
                            if (hypot(curDxC, curDyC) >= capSize * 0.18f) {
                                axis = 3
                                prevAngleDeg = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                            } else {
                                axis = 1
                            }
                        } else {
                            axis = 1
                        }
                    }

                    val next = if (axis == 3) {
                        val curDxC = (c.position.x - centerX) / density
                        val curDyC = (c.position.y - centerY) / density
                        if (activePrecision == KnobPrecision.NORMAL) {
                            KnobSpec.directAngleCc(curDxC, curDyC)
                        } else {
                            val curA = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                            val prevA = prevAngleDeg ?: curA
                            accumAngleDeg += KnobSpec.shortestAngleDelta(prevA, curA)
                            prevAngleDeg = curA
                            KnobSpec.ccFromAngleDelta(startVal, accumAngleDeg, activePrecision)
                        }
                    } else {
                        KnobSpec.ccValue(startVal, dy, activePrecision, mode)
                    }
                    if (next != lastSent) {
                        lastSent = next
                        ui.setMacroValue(spec.index, next)
                        sendMacroCc(feed, spec, next)
                        if (next == 64 || next == 0 || next == 127) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                }
            } finally {
                dragging = false
                feed.activeModifierPrecision = null
            }
        }
    }

    @Composable
    fun KnobBodySection(lw: Float, spacerH: Float, sectionModifier: Modifier) {
        Column(sectionModifier, horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                spec.label,
                Modifier.width(lw.dp).height(lf.dp).wrapContentHeight(Alignment.CenterVertically, unbounded = true),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(lf),
                    letterSpacing = dsp(lf * 0.08f),
                    color = theme.label.color,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(lf * 0.5f), maxFontSize = dsp(lf)),
            )
            Spacer(Modifier.height(spacerH.dp))
            Box(contentAlignment = Alignment.BottomCenter) {
                Canvas(Modifier.size(capSize.dp)) {
                    val deg = KnobSpec.ccAngle(value)
                    // Bipolar glowing LED ring centered at 12 o'clock (Canvas 270 deg)
                    val sweep = (value.coerceIn(0, 127) - 64) / 63.5f * 135f
                    drawRotaryKnobCap(
                        sizeDp = capSize,
                        theme = theme,
                        pointerDeg = deg,
                        arcStartDeg = 270f,
                        arcSweepDeg = if (abs(sweep) < 2f) 3f else sweep,
                        directRing = feed.touchMode == TouchMode.DIRECT,
                    )
                }
                LearnRing(macroTargetId, capSize, theme, feed.learn)
                if (dragging) {
                    val signed = value - 64
                    val txt = if (signed > 0) "+$signed" else "$signed"
                    Box(
                        Modifier
                            .offset(y = 3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Palette.sheetBackground.copy(alpha = 0.92f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                            .testTag("macro-value-badge"),
                    ) {
                        BasicText(
                            txt,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontSize = dsp(max(7f, Math.round(capSize * 0.16f).toFloat())),
                                color = theme.led.color,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (stacked) {
        val lw = max(capSize, min(size + 28, labelWidth ?: (size + 28)) - 2)
        val btnH = min(16f, max(13f, cellH - (lf + 2f + capSize + 4f)))
        Column(
            modifier
                .size(cellW.dp, cellH.dp)
                .testTag("knob-macro-${spec.label}")
                .semantics { contentDescription = "${spec.label} macro CC ${spec.cc} value $value" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            KnobBodySection(lw = lw, spacerH = 2f, sectionModifier = Modifier.fillMaxWidth().weight(1f).then(dragModifier))
            Spacer(Modifier.height(2.dp))
            MacroActionButton(
                spec = spec,
                theme = theme,
                feed = feed,
                ui = ui,
                width = max(34f, size * 0.86f),
                height = btnH,
                fontSize = max(7.5f, min(9.5f, size * 0.19f)),
            )
        }
    } else {
        val lw = max(capSize, min(size + 16, labelWidth ?: (size + 16)) - 2)
        Row(
            modifier
                .size(cellW.dp, cellH.dp)
                .testTag("knob-macro-${spec.label}")
                .semantics { contentDescription = "${spec.label} macro CC ${spec.cc} value $value" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            KnobBodySection(
                lw = lw,
                spacerH = 4f,
                sectionModifier = Modifier.width((size + 16f).dp).fillMaxHeight().then(dragModifier),
            )
            MacroActionButton(
                spec = spec,
                theme = theme,
                feed = feed,
                ui = ui,
                width = 24f,
                height = 20f,
                fontSize = 8f,
            )
        }
    }
}

/** Slim `M1..M8` latching toggle button (`0` <-> `127` on CC 56..63) aligned to its Macro knob. */
@Composable
private fun MacroActionButton(
    spec: MacroSpec,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    width: Float,
    height: Float,
    fontSize: Float,
) {
    val haptic = LocalHapticFeedback.current
    val latched = ui.macroLatched.getOrElse(spec.index) { false }
    val faceColor = if (latched) lerp(theme.key.color, theme.hi.color, 0.72f) else theme.key.color
    val borderColor = if (latched) theme.led.color.copy(alpha = 0.85f) else theme.label.color.copy(alpha = 0.20f)
    val textColor = if (latched) theme.led.color else theme.keyText.color
    Box(
        Modifier
            .size(width.dp, height.dp)
            .clip(RoundedCornerShape(50))
            .background(faceColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(remember { MutableInteractionSource() }, null) {
                if (feed.learnActive) {
                    feed.learn.pick("M${spec.index + 1}")
                } else {
                    toggleMacroAction(feed, ui, spec)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
            .testTag("macro-btn-${spec.index + 1}")
            .semantics {
                contentDescription = "M${spec.index + 1} ${spec.label} macro toggle"
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "M${spec.index + 1}",
            Modifier.padding(horizontal = 2.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize),
                letterSpacing = dsp(fontSize * 0.05f),
                color = textColor,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(fontSize)),
        )
    }
}

/** Always-accessible Master & Navigation rotary knobs (MASTER, SELECT, PRESETS, ALGORITHM) beside the screen. */
@Composable
fun WorkstationNavKnobDeck(
    rects: List<PRect>,
    knobSize: Float,
    m: FaceplateLayout.Mapper,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi? = null,
) {
    val scaledSize = knobSize * m.s
    val cell = FaceplateLayout.knobCell(scaledSize)
    val stepLock = ui?.knobStepLock == true || feed.effectivePrecision == KnobPrecision.STEP_ONE
    val pq = ui?.perfQuad ?: PerfQuadUiState()
    val r0 = rects.getOrNull(0)
    if (r0 != null) {
        val mapped = m.rect(r0)
        KnobView(
            knob = PanelKnob.MASTER,
            size = scaledSize,
            theme = theme,
            feed = feed,
            labelWidth = mapped.w,
            stepLock = stepLock,
            modifier = Modifier.centredAt(mapped.midX, mapped.midY, cell.w, cell.h),
        )
    }
    val bpmNorm = (((pq.bpm - 40) * 127) / 200).coerceIn(0, 127)
    val bpmLbl = if (pq.bpmLocked) "BPM 🔒" else "BPM ${pq.bpm}"
    rects.getOrNull(1)?.let { r ->
        val mapped = m.rect(r)
        PerfQuadKnobView(
            tagLabel = "BPM",
            displayLabel = bpmLbl,
            normVal = bpmNorm,
            rawVal = pq.bpm,
            rawMin = 40,
            rawMax = 240,
            modDelta = 0,
            size = scaledSize,
            theme = theme,
            feed = feed,
            stepLock = stepLock,
            labelWidth = mapped.w,
            modifier = Modifier.centredAt(mapped.midX, mapped.midY, cell.w, cell.h),
            onDelta = { d ->
                feed.sysexToFirmware(WorkstationSysEx.perfQuadBpmDelta(d))
                if (ui != null && !pq.bpmLocked) {
                    val nb = (ui.perfQuad.bpm + d).coerceIn(40, 240)
                    ui.perfQuad = ui.perfQuad.copy(bpm = nb, synced = true)
                    ui.dawBpm = nb
                }
            },
        )
    }
    rects.getOrNull(2)?.let { r ->
        val mapped = m.rect(r)
        PerfQuadKnobView(
            tagLabel = "CUTOFF",
            displayLabel = "CUTOFF",
            normVal = pq.cutoff,
            rawVal = pq.cutoff,
            rawMin = 0,
            rawMax = 127,
            modDelta = pq.cutModDelta,
            size = scaledSize,
            theme = theme,
            feed = feed,
            stepLock = stepLock,
            labelWidth = mapped.w,
            modifier = Modifier.centredAt(mapped.midX, mapped.midY, cell.w, cell.h),
            onDelta = { d ->
                feed.sysexToFirmware(WorkstationSysEx.perfQuadCutoffDelta(d))
                if (ui != null) {
                    ui.perfQuad = ui.perfQuad.copy(cutoff = (ui.perfQuad.cutoff + d).coerceIn(0, 127), synced = true)
                }
            },
        )
    }
    rects.getOrNull(3)?.let { r ->
        val mapped = m.rect(r)
        PerfQuadKnobView(
            tagLabel = "RESO",
            displayLabel = "RESO",
            normVal = pq.reso,
            rawVal = pq.reso,
            rawMin = 0,
            rawMax = 127,
            modDelta = pq.resModDelta,
            size = scaledSize,
            theme = theme,
            feed = feed,
            stepLock = stepLock,
            labelWidth = mapped.w,
            modifier = Modifier.centredAt(mapped.midX, mapped.midY, cell.w, cell.h),
            onDelta = { d ->
                feed.sysexToFirmware(WorkstationSysEx.perfQuadResoDelta(d))
                if (ui != null) {
                    ui.perfQuad = ui.perfQuad.copy(reso = (ui.perfQuad.reso + d).coerceIn(0, 127), synced = true)
                }
            },
        )
    }
}

@Composable
fun PerfQuadKnobView(
    tagLabel: String,
    displayLabel: String,
    normVal: Int,
    rawVal: Int,
    rawMin: Int,
    rawMax: Int,
    modDelta: Int,
    size: Float,
    theme: Theme,
    feed: PanelFeed,
    stepLock: Boolean,
    modifier: Modifier = Modifier,
    labelWidth: Float? = null,
    onDelta: (Int) -> Unit,
) {
    val lf = FaceplateLayout.knobLabelHeight(size)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    var dragging by remember(tagLabel) { mutableStateOf(false) }
    var holdLocal by remember(tagLabel) { mutableStateOf(false) }
    var localRaw by remember(tagLabel) { mutableIntStateOf(rawVal) }
    LaunchedEffect(dragging) {
        if (dragging) {
            holdLocal = true
        } else if (holdLocal) {
            delay(180L)
            holdLocal = false
        }
    }
    LaunchedEffect(rawVal, dragging) {
        if (!dragging && !holdLocal) localRaw = rawVal
    }
    val span = max(1, rawMax - rawMin)
    val shownNorm = if (dragging || holdLocal) (((localRaw - rawMin) * 127) / span).coerceIn(0, 127) else normVal.coerceIn(0, 127)
    val shownLabel = if (tagLabel == "BPM" && (dragging || holdLocal) && !displayLabel.contains("🔒")) "BPM $localRaw" else displayLabel
    val latestOnDelta by rememberUpdatedState(onDelta)
    val latestStepLock by rememberUpdatedState(stepLock)

    Column(
        modifier
            .size((size + 28).dp, (lf + 6 + size + 6).dp)
            .testTag("knob-$tagLabel")
            .semantics { contentDescription = "$shownLabel knob" }
            .pointerInput(tagLabel, feed) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (feed.learnActive) {
                        feed.learn.pick(tagLabel)
                        return@awaitEachGesture
                    }
                    val centerX = this.size.width / 2f
                    val centerY = (lf + 6f + size / 2f) * density
                    var activePrecision = if (latestStepLock) KnobPrecision.STEP_ONE else feed.knobPrecision
                    var anchorPos = down.position
                    var sentDetents = 0
                    var accumAngleDeg = 0f
                    var prevAngleDeg: Float? = null
                    var axis = 0
                    localRaw = rawVal
                    dragging = true
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val twoFinger = ev.changes.count { it.pressed } >= 2
                            val nextPrec = when {
                                latestStepLock -> KnobPrecision.STEP_ONE
                                twoFinger -> if (feed.knobPrecision == KnobPrecision.NORMAL) KnobPrecision.FINE else KnobPrecision.SUPER_FINE
                                else -> feed.knobPrecision
                            }
                            if (nextPrec != activePrecision) {
                                activePrecision = nextPrec
                                anchorPos = c.position
                                sentDetents = 0
                                accumAngleDeg = 0f
                                prevAngleDeg = KnobSpec.pointerAngleDeg(
                                    (c.position.x - centerX) / density,
                                    (c.position.y - centerY) / density,
                                )
                            }
                            feed.activeModifierPrecision = if (twoFinger) nextPrec else null

                            val dy = (c.position.y - anchorPos.y) / density
                            val totalDx = (c.position.x - down.position.x) / density
                            val totalDy = (c.position.y - down.position.y) / density
                            if (!c.pressed) break
                            c.consume()

                            val mode = feed.touchMode
                            if (axis == 0) {
                                if (max(abs(totalDx), abs(totalDy)) <= 5f) continue
                                if (mode == TouchMode.DIRECT) {
                                    val curDxC = (c.position.x - centerX) / density
                                    val curDyC = (c.position.y - centerY) / density
                                    if (hypot(curDxC, curDyC) >= size * 0.28f && abs(totalDx) > abs(totalDy) * 0.9f) {
                                        axis = 3
                                        prevAngleDeg = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                    } else {
                                        axis = 1
                                    }
                                } else {
                                    axis = 1
                                }
                            }

                            val target = if (axis == 3) {
                                val curDxC = (c.position.x - centerX) / density
                                val curDyC = (c.position.y - centerY) / density
                                val curA = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                val prevA = prevAngleDeg ?: curA
                                accumAngleDeg += KnobSpec.shortestAngleDelta(prevA, curA)
                                prevAngleDeg = curA
                                KnobSpec.angularDetents(accumAngleDeg, activePrecision)
                            } else {
                                KnobSpec.detents(dy, activePrecision, mode)
                            }
                            if (target != sentDetents) {
                                val delta = target - sentDetents
                                sentDetents = target
                                localRaw = (localRaw + delta).coerceIn(rawMin, rawMax)
                                latestOnDelta(delta)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                    } finally {
                        dragging = false
                        feed.activeModifierPrecision = null
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lw = max(size, min(size + 28, labelWidth ?: (size + 28)) - 2)
        KnobLabelBadge(
            label = shownLabel,
            widthDp = lw,
            labelHeightDp = lf,
            theme = theme,
            illuminated = true,
            glowColor = theme.led.color,
        )
        Spacer(Modifier.height(3.dp))
        Box(contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.size(size.dp)) {
                drawRotaryKnobCap(
                    sizeDp = size,
                    theme = theme,
                    pointerDeg = KnobSpec.ccAngle(shownNorm),
                    arcStartDeg = 135f,
                    arcSweepDeg = max(3f, (shownNorm / 127f) * 270f),
                    directRing = false,
                    modDelta = modDelta,
                    joinDir = 0,
                    joinActive = false,
                )
            }
            LearnRing(tagLabel, size, theme, feed.learn)
            val eff = feed.effectivePrecision
            if (dragging && eff != KnobPrecision.NORMAL) {
                Box(
                    Modifier
                        .offset(y = 3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Palette.sheetBackground.copy(alpha = 0.92f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("knob-precision-badge"),
                ) {
                    BasicText(
                        eff.badge,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(max(7f, Math.round(size * 0.14f).toFloat())),
                            letterSpacing = dsp(0.5f),
                            color = Palette.sheetAccent,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Row 2 LCD parameter rotary encoder (K5..K8 -> `[ARP]+K1..4` slots) driven via
 * `WorkstationSysEx.knobRow2(slotIndex, delta)` (`F0 7D 46 4C 63 70 00 <k> <delta+64> F7`).
 */
@Composable
fun Row2ParamKnobView(
    slotIndex: Int,
    label: String,
    size: Float,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    modifier: Modifier = Modifier,
    labelWidth: Float? = null,
    labelOverride: String? = null,
    syncedNormVal: Int? = null,
    modDelta: Int = 0,
    joinDir: Int = 0,
    joinActive: Boolean = false,
) {
    val lf = FaceplateLayout.knobLabelHeight(size)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    var dragging by remember(slotIndex) { mutableStateOf(false) }
    var holdLocal by remember(slotIndex) { mutableStateOf(false) }
    LaunchedEffect(dragging) {
        if (dragging) {
            holdLocal = true
        } else if (holdLocal) {
            delay(180L)
            holdLocal = false
        }
    }
    LaunchedEffect(feed.telemSeq) {
        if (!dragging) holdLocal = false
    }
    val turns = ui.row2Turns.getOrElse(slotIndex) { 0 }
    val shownLabel = labelOverride?.takeIf { it.isNotBlank() } ?: label
    val hasSyncedTelemetry = !labelOverride.isNullOrBlank() || (syncedNormVal != null && syncedNormVal in 0..127)
    val useSyncedRing = syncedNormVal != null && syncedNormVal in 0..127 && !dragging && !holdLocal

    Column(
        modifier
            .size((size + 28).dp, (lf + 6 + size + 6).dp)
            .testTag("knob-$label")
            .semantics { contentDescription = "$shownLabel Row 2 parameter knob" }
            .pointerInput(slotIndex, feed, ui) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (feed.learnActive) {
                        feed.learn.pick(label)
                        return@awaitEachGesture
                    }
                    val centerX = this.size.width / 2f
                    val centerY = (lf + 6f + size / 2f) * density
                    var activePrecision = feed.knobPrecision
                    var anchorPos = down.position
                    var sentDetents = 0
                    var accumAngleDeg = 0f
                    var prevAngleDeg: Float? = null
                    var axis = 0 // 0=undecided, 1=vertical, 3=direct angular
                    dragging = true
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val twoFinger = ev.changes.count { it.pressed } >= 2
                            val nextPrec = if (twoFinger) {
                                if (feed.knobPrecision == KnobPrecision.NORMAL) KnobPrecision.FINE else KnobPrecision.SUPER_FINE
                            } else {
                                feed.knobPrecision
                            }
                            if (nextPrec != activePrecision) {
                                activePrecision = nextPrec
                                anchorPos = c.position
                                sentDetents = 0
                                accumAngleDeg = 0f
                                prevAngleDeg = KnobSpec.pointerAngleDeg(
                                    (c.position.x - centerX) / density,
                                    (c.position.y - centerY) / density,
                                )
                            }
                            feed.activeModifierPrecision = if (twoFinger) nextPrec else null

                            val dy = (c.position.y - anchorPos.y) / density
                            val totalDx = (c.position.x - down.position.x) / density
                            val totalDy = (c.position.y - down.position.y) / density
                            if (!c.pressed) break
                            c.consume()

                            val mode = feed.touchMode
                            if (axis == 0) {
                                if (max(abs(totalDx), abs(totalDy)) <= 5f) continue
                                if (mode == TouchMode.DIRECT) {
                                    val curDxC = (c.position.x - centerX) / density
                                    val curDyC = (c.position.y - centerY) / density
                                    if (hypot(curDxC, curDyC) >= size * 0.28f && abs(totalDx) > abs(totalDy) * 0.9f) {
                                        axis = 3
                                        prevAngleDeg = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                    } else {
                                        axis = 1
                                    }
                                } else {
                                    axis = 1
                                }
                            }

                            val target = if (axis == 3) {
                                val curDxC = (c.position.x - centerX) / density
                                val curDyC = (c.position.y - centerY) / density
                                val curA = KnobSpec.pointerAngleDeg(curDxC, curDyC)
                                val prevA = prevAngleDeg ?: curA
                                accumAngleDeg += KnobSpec.shortestAngleDelta(prevA, curA)
                                prevAngleDeg = curA
                                KnobSpec.angularDetents(accumAngleDeg, activePrecision)
                            } else {
                                KnobSpec.detents(dy, activePrecision, mode)
                            }
                            if (target != sentDetents) {
                                val delta = target - sentDetents
                                sentDetents = target
                                if (slotIndex in 0 until ui.row2Turns.size) {
                                    ui.row2Turns[slotIndex] = ui.row2Turns[slotIndex] + delta
                                }
                                feed.sysexToFirmware(WorkstationSysEx.knobRow2(slotIndex, delta))
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                    } finally {
                        dragging = false
                        feed.activeModifierPrecision = null
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lw = max(size, min(size + 28, labelWidth ?: (size + 28)) - 2)
        KnobLabelBadge(
            label = shownLabel,
            widthDp = lw,
            labelHeightDp = lf,
            theme = theme,
            illuminated = hasSyncedTelemetry || dragging,
            glowColor = theme.led.color,
        )
        Spacer(Modifier.height(3.dp))
        Box(contentAlignment = Alignment.BottomCenter) {
            val syncedDisplay = if (useSyncedRing) syncedNormVal else null
            Canvas(Modifier.size(size.dp)) {
                if (syncedDisplay != null) {
                    val clamped = syncedDisplay.coerceIn(0, 127)
                    drawRotaryKnobCap(
                        sizeDp = size,
                        theme = theme,
                        pointerDeg = KnobSpec.ccAngle(clamped),
                        arcStartDeg = 135f,
                        arcSweepDeg = max(3f, (clamped / 127f) * 270f),
                        directRing = false,
                        modDelta = modDelta,
                        joinDir = joinDir,
                        joinActive = joinActive,
                    )
                } else {
                    val deg = turns * KnobSpec.DEGREES_PER_DETENT
                    val wrapped = ((deg % 360f) + 360f) % 360f
                    val canvasAngle = (wrapped + 270f) % 360f
                    drawRotaryKnobCap(
                        sizeDp = size,
                        theme = theme,
                        pointerDeg = deg,
                        arcStartDeg = canvasAngle - 16f,
                        arcSweepDeg = 32f,
                        directRing = false,
                        modDelta = modDelta,
                        joinDir = joinDir,
                        joinActive = joinActive,
                    )
                }
            }
            LearnRing(label, size, theme, feed.learn)
            val eff = feed.effectivePrecision
            if (dragging && eff != KnobPrecision.NORMAL) {
                Box(
                    Modifier
                        .offset(y = 3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Palette.sheetBackground.copy(alpha = 0.92f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("knob-precision-badge"),
                ) {
                    BasicText(
                        eff.badge,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(max(7f, Math.round(size * 0.14f).toFloat())),
                            letterSpacing = dsp(0.5f),
                            color = Palette.sheetAccent,
                        ),
                        maxLines = 1,
                    )
                }
            } else if (joinActive && joinDir != 0) {
                KnobJoinCatchBadge(joinDir = joinDir, knobSize = size)
            }
        }
    }
}

/**
 * Dedicated 8-knob bar directly under the 4:3 LCD:
 *   - PARAM 8 (default): K1..K4 drive Row 1 (`PanelKnob.KN`), K5..K8 drive Row 2 (`WorkstationSysEx.knobRow2`)
 *   - MACROS 1-8: MIDI CC 56..63 (`TIMB..PTCH`) synced with Launchkey MK4.
 */
@Composable
fun WorkstationParamDeck(
    rects: List<PRect>,
    knobSize: Float,
    m: FaceplateLayout.Mapper,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
) {
    val scaledSize = knobSize * m.s
    val cell = FaceplateLayout.knobCell(scaledSize)
    val v090 = ui.v090State
    val joinActive = v090.takeover == 1
    if (ui.knobBank == FaceplateUi.KnobBank.PANEL) {
        PanelKnob.KN.forEachIndexed { idx, knob ->
            val r = rects.getOrNull(idx) ?: return@forEachIndexed
            val mapped = m.rect(r)
            val telem = ui.slotTelem.getOrNull(idx)
            val liveLabel = telem?.label?.takeIf { it.isNotBlank() }
            val liveNorm = if (liveLabel != null && telem.normVal in 0..127) telem.normVal else null
            KnobView(
                knob = knob,
                size = scaledSize,
                theme = theme,
                feed = feed,
                labelWidth = mapped.w,
                labelOverride = liveLabel,
                syncedNormVal = liveNorm,
                modDelta = v090.modDelta.getOrElse(idx) { 0 },
                joinDir = v090.joinDir.getOrElse(idx) { 0 },
                joinActive = joinActive,
                modifier = Modifier.centredAt(mapped.midX, mapped.midY, cell.w, cell.h),
            )
        }
        for (slot in 0 until 4) {
            val idx = 4 + slot
            val r = rects.getOrNull(idx) ?: continue
            val mapped = m.rect(r)
            val telem = ui.slotTelem.getOrNull(idx)
            val liveLabel = telem?.label?.takeIf { it.isNotBlank() }
            val liveNorm = if (liveLabel != null && telem.normVal in 0..127) telem.normVal else null
            Row2ParamKnobView(
                slotIndex = slot,
                label = "K${5 + slot}",
                labelOverride = liveLabel,
                syncedNormVal = liveNorm,
                modDelta = v090.modDelta.getOrElse(idx) { 0 },
                joinDir = v090.joinDir.getOrElse(idx) { 0 },
                joinActive = joinActive,
                size = scaledSize,
                theme = theme,
                feed = feed,
                ui = ui,
                labelWidth = mapped.w,
                modifier = Modifier.centredAt(mapped.midX, mapped.midY, cell.w, cell.h),
            )
        }
    } else {
        WORKSTATION_MACROS.forEachIndexed { idx, spec ->
            val r = rects.getOrNull(idx) ?: return@forEachIndexed
            val mapped = m.rect(r)
            MacroKnobView(
                spec = spec,
                size = scaledSize,
                theme = theme,
                feed = feed,
                ui = ui,
                labelWidth = mapped.w,
                modifier = Modifier.centredAt(mapped.midX, mapped.midY, cell.w, cell.h),
            )
        }
    }
}
