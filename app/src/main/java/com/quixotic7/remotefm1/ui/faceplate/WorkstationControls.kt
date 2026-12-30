// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Workstation Desktop Mode controls (Lote 2B):
//   - MIDI/Compare/Reset triggers, Bank/QuickNav/UtilityGrid, Engine/Part/Perf/Console/Wheel bays
// Knob decks & OLED flank rails live in WorkstationKnobsAndRails.kt (same package).
package com.quixotic7.remotefm1.ui.faceplate

import com.quixotic7.remotefm1.midi.MidiTarget
import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.quixotic7.remotefm1.data.Incoming
import com.quixotic7.remotefm1.folder.Fs
import com.quixotic7.remotefm1.folder.RemoteFolderHost
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Triggers Felucca Unleashed's [GLO + EDIT] Help Overlay cleanly with guaranteed button release. */
suspend fun triggerHelpChord(feed: PanelFeed) {
    feed.button(PanelLabel.GLO, true)
    try {
        delay(35L)
        feed.button(PanelLabel.EDIT, true)
        try {
            delay(60L)
        } finally {
            feed.button(PanelLabel.EDIT, false)
        }
        delay(35L)
    } finally {
        feed.button(PanelLabel.GLO, false)
    }
}

/** Sends MIDI CC 123 (All Notes Off) across all 16 channels to the firmware and releases held screen touches. */
fun triggerMidiPanic(feed: PanelFeed) {
    feed.releaseAll()
    for (ch in 0 until 16) {
        feed.midiToFirmware(byteArrayOf((0xB0 or ch).toByte(), 123.toByte(), 0.toByte()))
    }
    feed.telemUi?.clearExternalMidiNotes()
    feed.toast.show("MIDI Panic · All Notes Off (CC 123)", ToastCenter.Tone.NEUTRAL, 1.8)
}

/** Sends a 0..127 Macro CC (CC 56..63) through [sendMidi]. */
fun sendMacroCc(sendMidi: (ByteArray) -> Unit, spec: MacroSpec, value: Int): Int {
    val clamped = value.coerceIn(0, 127)
    sendMidi(byteArrayOf(0xB0.toByte(), spec.cc.toByte(), clamped.toByte()))
    return clamped
}

/** Sends a 0..127 Macro CC (CC 56..63) directly to the firmware MIDI input. */
fun sendMacroCc(feed: PanelFeed, spec: MacroSpec, value: Int): Int =
    sendMacroCc({ feed.midiToFirmware(it) }, spec, value)

/** Toggles macro [spec] action latch (`0` <-> `127` on CC 56..63), updating [ui] and sending MIDI CC. */
fun toggleMacroAction(sendMidi: (ByteArray) -> Unit, ui: FaceplateUi, spec: MacroSpec): Int {
    val idx = spec.index
    val wasLatched = ui.macroLatched.getOrElse(idx) { ui.macroValues.getOrElse(idx) { 64 } >= 127 }
    val target = if (wasLatched) 0 else 127
    ui.setMacroValue(idx, target)
    return sendMacroCc(sendMidi, spec, target)
}

/** Toggles macro [spec] action latch (`0` <-> `127` on CC 56..63), updating [ui] and sending MIDI CC. */
fun toggleMacroAction(feed: PanelFeed, ui: FaceplateUi, spec: MacroSpec): Int =
    toggleMacroAction({ feed.midiToFirmware(it) }, ui, spec)

/**
 * Handles a tap on the `CMP` / `CMP A|B` button:
 * - When no Snapshot A exists (`!ui.compareHasA`), saves Snapshot A (`ED_CRV op 114` mode 1).
 * - Otherwise toggles A <-> B (`ED_CRV op 114` mode 2).
 */
fun triggerCompareTap(
    ui: FaceplateUi,
    sendSysEx: (ByteArray) -> Boolean,
    refreshTelem: () -> Unit = {},
): ByteArray {
    val frame = if (!ui.compareHasA) {
        ui.compareHasA = true
        ui.compareShowingA = false
        WorkstationSysEx.compareSnapshot()
    } else {
        ui.compareShowingA = !ui.compareShowingA
        WorkstationSysEx.compareToggle()
    }
    sendSysEx(frame)
    refreshTelem()
    return frame
}

fun triggerCompareTap(feed: PanelFeed, ui: FaceplateUi): ByteArray =
    triggerCompareTap(ui, { feed.sysexToFirmware(it) }, { feed.requestTelemRefresh(immediate = true) })

/** Handles a long-press on `CMP`: always saves a fresh Snapshot A via `ED_CRV op 114` mode 1. */
fun triggerCompareLongPress(
    ui: FaceplateUi,
    sendSysEx: (ByteArray) -> Boolean,
    refreshTelem: () -> Unit = {},
): ByteArray {
    ui.compareHasA = true
    ui.compareShowingA = false
    val frame = WorkstationSysEx.compareSnapshot()
    sendSysEx(frame)
    refreshTelem()
    return frame
}

fun triggerCompareLongPress(feed: PanelFeed, ui: FaceplateUi): ByteArray =
    triggerCompareLongPress(ui, { feed.sysexToFirmware(it) }, { feed.requestTelemRefresh(immediate = true) })

/** Tap `RST`: resets active UI page parameters (`ED_CRV op 116 subop 0`) and returns Mod Wheel to 0. */
fun triggerResetPage(
    feed: PanelFeed,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
    refreshTelem: () -> Unit = { feed.requestTelemRefresh(immediate = true) },
    ui: FaceplateUi? = feed.telemUi,
): ByteArray {
    ui?.resetModWheel(feed)
    val frame = WorkstationSysEx.resetPage()
    sendSysEx(frame)
    refreshTelem()
    feed.toast.show("Reset active page", ToastCenter.Tone.NEUTRAL, 1.4)
    return frame
}

/** Resets active parameter group (`ED_CRV op 116 subop 1`) and returns Mod Wheel to 0. */
fun triggerResetGroup(
    feed: PanelFeed,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
    refreshTelem: () -> Unit = { feed.requestTelemRefresh(immediate = true) },
    ui: FaceplateUi? = feed.telemUi,
): ByteArray {
    ui?.resetModWheel(feed)
    val frame = WorkstationSysEx.resetGroup()
    sendSysEx(frame)
    refreshTelem()
    feed.toast.show("Reset parameter group", ToastCenter.Tone.NEUTRAL, 1.4)
    return frame
}

/** Resets active track sound to init defaults (`ED_CRV op 116 subop 2`) and returns Mod Wheel to 0. */
fun triggerResetTrack(
    feed: PanelFeed,
    ui: FaceplateUi,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
    refreshTelem: () -> Unit = { feed.requestTelemRefresh(immediate = true) },
): ByteArray {
    ui.resetModWheel(feed)
    val trk = ui.activePart.coerceIn(0, 7)
    val frame = WorkstationSysEx.resetTrack(trk)
    sendSysEx(frame)
    refreshTelem()
    feed.toast.show("Reset Track T${trk + 1} sound", ToastCenter.Tone.NEUTRAL, 1.5)
    return frame
}

/** Hardware-style bank pill toggling the 8 under-LCD rotary knobs between PARAM 8 and MACROS 1-8. */
@Composable
fun WorkstationBankPill(
    theme: Theme,
    ui: FaceplateUi,
    scale: Float,
    modifier: Modifier = Modifier,
    feed: PanelFeed? = null,
) {
    val pad = max(2f, 2.5f * scale)
    val fontSize = max(8.5f, 10.5f * scale)
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.22f))
            .border(1.dp, theme.label.color.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(pad.dp),
    ) {
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy((2f * scale).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for ((title, bank) in listOf("PARAM 8" to FaceplateUi.KnobBank.PANEL, "MACROS 1–8" to FaceplateUi.KnobBank.MACROS)) {
                val active = ui.knobBank == bank
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(if (active) theme.key.color else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            if (feed?.learnActive == true) {
                                feed.learn.pick("BANK")
                            } else {
                                ui.knobBank = bank
                            }
                        }
                        .testTag("bank-${bank.raw}")
                        .semantics { contentDescription = "$title knob bank"; role = Role.Tab },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        title,
                        Modifier.padding(horizontal = 4.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(fontSize),
                            letterSpacing = dsp(fontSize * 0.08f),
                            color = if (active) theme.keyText.color else theme.label.color.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(7f), maxFontSize = dsp(fontSize)),
                    )
                }
            }
        }
        if (feed != null) {
            LearnOutline("BANK", 18f, theme, feed.learn)
        }
    }
}

/**
 * Clean quick-preset launch bar above `MASTER / SELECT` (redundant `SEL -/+` and `VAL -/+` micro-steppers removed
 * in favor of the dedicated rotary encoders and flank `PAGE`/`PRST` rails).
 */
@Composable
fun WorkstationQuickNavBar(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    scale: Float,
    modifier: Modifier = Modifier,
    onOpenPresetBrowser: () -> Unit = {
        ui.presetBrowserPackExpanded = false
        ui.presetBrowserOpen = true
    },
) {
    val haptic = LocalHapticFeedback.current
    val fontSize = max(9f, 11f * scale)
    val corner = RoundedCornerShape(12.dp)
    val activeLabel = ui.activePresetName.takeIf { it.isNotBlank() }?.let { "PRST · $it" } ?: "PRESET BROWSER"
    Box(
        modifier
            .clip(corner)
            .background(if (ui.presetBrowserOpen) theme.hi.color else theme.bed.color.copy(alpha = 0.72f))
            .border(1.dp, theme.led.color.copy(alpha = 0.42f), corner)
            .clickable(remember { MutableInteractionSource() }, null) {
                if (feed.learnActive) {
                    feed.learn.pick("PRST")
                } else {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onOpenPresetBrowser()
                }
            }
            .padding(horizontal = max(6f, 8f * scale).dp)
            .testTag("quick-preset-browser")
            .semantics { contentDescription = "Open Universal Preset and Surge Browser"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            activeLabel,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(fontSize * 0.88f),
                letterSpacing = dsp(fontSize * 0.04f),
                color = theme.led.color,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(fontSize * 0.92f)),
        )
        LearnOutline("PRST", 12f, theme, feed.learn)
    }
}

/**
 * Balanced 2x3 (or compact 1x6) utility deck separating `MST` (top-left) from `RST` (opposite corner)
 * so accidental micro-drags or near-edge taps on `RST` never affect master output volume.
 */
@Composable
fun WorkstationUtilityGrid(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    bounds: PRect,
    scale: Float,
    modifier: Modifier = Modifier,
    onOpenSoundLab: () -> Unit = { ui.soundLabOpen = true },
) {
    val isTwoByThree = bounds.h >= 44f
    val fontSize = max(8f, if (isTwoByThree) 10f * scale else 8.5f * scale)
    val corner = RoundedCornerShape(10.dp)
    var resetDialogOpen by remember { mutableStateOf(false) }

    Box(
        modifier
            .clip(corner)
            .background(Color.Black.copy(alpha = 0.16f))
            .border(1.dp, theme.label.color.copy(alpha = 0.14f), corner)
            .padding(max(2f, 2.5f * scale).dp)
            .testTag("utility-deck"),
    ) {
        if (isTwoByThree) {
            val rowGap = max(3f, 3.5f * scale).dp
            val colGap = max(3f, 3.5f * scale).dp
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(rowGap)) {
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(colGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickMasterPill(theme, feed, fontSize, Modifier.weight(1f).fillMaxHeight())
                    QuickComparePill(theme, feed, ui, fontSize, Modifier.weight(1f).fillMaxHeight())
                    QuickModGridPill(theme, feed, ui, fontSize, Modifier.weight(1f).fillMaxHeight())
                }
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(colGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickSoundLabPill(theme, feed, ui, fontSize, {
                        ui.soundLabStartTab = 0
                        onOpenSoundLab()
                    }, Modifier.weight(1f).fillMaxHeight())
                    QuickSceneMatrixPill(theme, feed, ui, fontSize, {
                        ui.soundLabStartTab = 2
                        onOpenSoundLab()
                    }, Modifier.weight(1f).fillMaxHeight())
                    QuickResetPill(theme, feed, fontSize, { resetDialogOpen = true }, Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(max(2f, 3f * scale).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickMasterPill(theme, feed, fontSize, Modifier.weight(1.1f).fillMaxHeight())
                QuickComparePill(theme, feed, ui, fontSize, Modifier.weight(1f).fillMaxHeight())
                QuickModGridPill(theme, feed, ui, fontSize, Modifier.weight(0.95f).fillMaxHeight())
                QuickSceneMatrixPill(theme, feed, ui, fontSize, {
                    ui.soundLabStartTab = 2
                    onOpenSoundLab()
                }, Modifier.weight(0.92f).fillMaxHeight())
                QuickSoundLabPill(theme, feed, ui, fontSize, {
                    ui.soundLabStartTab = 0
                    onOpenSoundLab()
                }, Modifier.weight(0.92f).fillMaxHeight())
                QuickResetPill(theme, feed, fontSize, { resetDialogOpen = true }, Modifier.weight(0.9f).fillMaxHeight())
            }
        }
    }

    if (ui.modGridOpen) {
        ModMatrixOverlay(
            theme = theme,
            feed = feed,
            ui = ui,
            onDismiss = { ui.modGridOpen = false },
        )
    }
    if (ui.soundLabOpen) {
        SoundLabOverlayDialog(
            theme = theme,
            feed = feed,
            ui = ui,
            onDismiss = { ui.soundLabOpen = false },
        )
    }
    if (resetDialogOpen) {
        WorkstationResetDialog(
            theme = theme,
            feed = feed,
            ui = ui,
            onDismiss = { resetDialogOpen = false },
        )
    }
}

@Composable
private fun QuickSceneMatrixPill(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    fontSize: Float,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val active = ui.v100SceneMatrix.activeClips.any { it >= 0 }
    val bg = theme.bed.color.copy(alpha = 0.55f)
    val border = if (active) theme.led.color.copy(alpha = 0.65f) else Color.Transparent
    val fg = if (active) theme.led.color else theme.label.color.copy(alpha = 0.90f)
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(remember { MutableInteractionSource() }, null) {
                if (feed.learnActive) {
                    feed.learn.pick("SCN")
                } else {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onOpen()
                }
            }
            .testTag("quick-scenes")
            .semantics { contentDescription = "Open 4x4 Scene Matrix"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "SCN",
            Modifier.padding(horizontal = 2.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(fontSize * 0.90f),
                letterSpacing = dsp(fontSize * 0.04f),
                color = fg,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.0f), maxFontSize = dsp(fontSize * 0.92f)),
        )
        LearnOutline("SCN", 18f, theme, feed.learn)
    }
}

@Composable
private fun QuickSoundLabPill(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    fontSize: Float,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val active = ui.soundLabOpen || ui.v090State.takeover == 1 || ui.v090State.vitalisUsrBank > 0
    val bg = if (ui.soundLabOpen) lerp(theme.bed.color, theme.hi.color, 0.72f) else theme.bed.color.copy(alpha = 0.55f)
    val border = if (active) Color(0xFF3EE8C8).copy(alpha = 0.65f) else Color.Transparent
    val fg = if (active) Color(0xFF3EE8C8) else theme.label.color.copy(alpha = 0.90f)
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(remember { MutableInteractionSource() }, null) {
                if (feed.learnActive) {
                    feed.learn.pick("LAB")
                } else {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onOpen()
                }
            }
            .testTag("quick-lab")
            .semantics { contentDescription = "Open Sound Lab"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "LAB",
            Modifier.padding(horizontal = 2.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(fontSize * 0.90f),
                letterSpacing = dsp(fontSize * 0.04f),
                color = fg,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.0f), maxFontSize = dsp(fontSize * 0.92f)),
        )
        LearnOutline("LAB", 18f, theme, feed.learn)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickResetPill(
    theme: Theme,
    feed: PanelFeed,
    fontSize: Float,
    onOpenDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(theme.bed.color.copy(alpha = 0.55f))
            .border(1.dp, Palette.recGlyph.copy(alpha = 0.35f), RoundedCornerShape(50))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (feed.learnActive) {
                        feed.learn.pick("RST")
                    } else {
                        triggerResetPage(feed)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                },
                onLongClick = {
                    if (feed.learnActive) {
                        feed.learn.pick("RST")
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenDialog()
                    }
                },
            )
            .testTag("quick-reset")
            .semantics { contentDescription = "Reset page or long press for reset options"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "RST",
            Modifier.padding(horizontal = 2.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize * 0.90f),
                letterSpacing = dsp(fontSize * 0.04f),
                color = theme.label.color.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.0f), maxFontSize = dsp(fontSize * 0.92f)),
        )
        LearnOutline("RST", 18f, theme, feed.learn)
    }
}

@Composable
private fun WorkstationResetDialog(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val trkNum = ui.activePart.coerceIn(0, 7) + 1
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(min = 240.dp, max = 340.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetBackground)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .testTag("reset-dialog"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                "RESET (TRACK T$trkNum)",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(13f),
                    letterSpacing = dsp(0.8f),
                    color = Palette.sheetText,
                ),
            )
            BasicText(
                "Choose reset scope for the active firmware patch.",
                style = TextStyle(
                    fontFamily = RfmFonts.ui,
                    fontSize = dsp(12f),
                    color = Palette.sheetMuted2,
                ),
            )
            Spacer(Modifier.height(2.dp))
            ResetOptionButton(
                title = "Reset Page",
                accent = theme.led.color,
                tag = "reset-page-btn",
            ) {
                triggerResetPage(feed)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onDismiss()
            }
            ResetOptionButton(
                title = "Reset Group",
                accent = Palette.sheetAccent,
                tag = "reset-group-btn",
            ) {
                triggerResetGroup(feed)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onDismiss()
            }
            ResetOptionButton(
                title = "Reset Track Sound",
                accent = Palette.recGlyph,
                tag = "reset-track-btn",
            ) {
                triggerResetTrack(feed, ui)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onDismiss()
            }
            ResetOptionButton(
                title = "Cancel",
                accent = Palette.sheetMuted,
                isCancel = true,
                tag = "reset-cancel-btn",
            ) {
                onDismiss()
            }
        }
    }
}

@Composable
private fun ResetOptionButton(
    title: String,
    accent: Color,
    isCancel: Boolean = false,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isCancel) Color.White.copy(alpha = 0.06f) else Palette.sheetRaised)
            .border(1.dp, if (isCancel) Palette.sheetBorder else accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .testTag(tag)
            .semantics { contentDescription = title; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            title,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(12f),
                letterSpacing = dsp(0.5f),
                color = if (isCancel) Palette.sheetMuted2 else Palette.sheetText,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickModGridPill(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    fontSize: Float,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val hasActive = ui.modSlots.any { it.isActive }
    val open = ui.modGridOpen
    val bg = when {
        open -> lerp(theme.bed.color, theme.hi.color, 0.72f)
        hasActive -> theme.bed.color.copy(alpha = 0.78f)
        else -> theme.bed.color.copy(alpha = 0.55f)
    }
    val borderColor = when {
        open -> theme.led.color.copy(alpha = 0.80f)
        hasActive -> Palette.sheetAccent.copy(alpha = 0.65f)
        else -> Color.Transparent
    }
    val textColor = when {
        open -> theme.led.color
        hasActive -> Palette.sheetAccent
        else -> theme.label.color.copy(alpha = 0.88f)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(remember { MutableInteractionSource() }, null) {
                if (feed.learnActive) {
                    feed.learn.pick("MOD")
                } else {
                    triggerModGridOpen(feed, ui)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
            .testTag("quick-mod")
            .semantics { contentDescription = "Modulation Matrix 40 slots"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "MOD",
            Modifier.padding(horizontal = 2.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize * 0.92f),
                letterSpacing = dsp(fontSize * 0.04f),
                color = textColor,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize * 0.95f)),
        )
        LearnOutline("MOD", 18f, theme, feed.learn)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickComparePill(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    fontSize: Float,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val hasA = ui.compareHasA
    val showingA = ui.compareShowingA
    val label = when {
        !hasA -> "CMP"
        showingA -> "CMP A"
        else -> "CMP B"
    }
    val bg = when {
        hasA && showingA -> lerp(theme.bed.color, theme.hi.color, 0.72f)
        hasA -> theme.bed.color.copy(alpha = 0.78f)
        else -> theme.bed.color.copy(alpha = 0.55f)
    }
    val borderColor = when {
        hasA && showingA -> theme.led.color.copy(alpha = 0.75f)
        hasA -> Palette.sheetAccent.copy(alpha = 0.65f)
        else -> Color.Transparent
    }
    val textColor = when {
        hasA && showingA -> theme.led.color
        hasA -> theme.keyText.color
        else -> theme.label.color.copy(alpha = 0.85f)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (feed.learnActive) {
                        feed.learn.pick("CMP")
                    } else {
                        triggerCompareTap(feed, ui)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                },
                onLongClick = {
                    if (feed.learnActive) {
                        feed.learn.pick("CMP")
                    } else {
                        triggerCompareLongPress(feed, ui)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
            )
            .testTag("quick-compare")
            .semantics { contentDescription = "Compare A B"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            Modifier.padding(horizontal = 3.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize * 0.92f),
                letterSpacing = dsp(fontSize * 0.04f),
                color = textColor,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize * 0.95f)),
        )
        LearnOutline("CMP", 18f, theme, feed.learn)
    }
}

private const val STEP_DEBOUNCE_MS = 65L
private const val STEP_HOLD_DELAY_MS = 380L
private const val STEP_HOLD_REPEAT_MS = 110L

/**
 * Tactile stepper target with debounced single-step tap (`±1` detent guaranteed per click),
 * long-press hold auto-repeat (`380 ms` initial delay, `110 ms` repeat), and subtle haptic tick.
 */
@Composable
private fun StepRepeaterBox(
    tag: String,
    spoken: String,
    modifier: Modifier = Modifier,
    onStep: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestStep by rememberUpdatedState(onStep)
    var lastStepMs by remember { mutableLongStateOf(0L) }
    var pressed by remember { mutableStateOf(false) }

    fun fireDebouncedStep(): Boolean {
        val now = System.nanoTime() / 1_000_000L
        if (now - lastStepMs < STEP_DEBOUNCE_MS) return false
        lastStepMs = now
        latestStep()
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        return true
    }

    Box(
        modifier
            .testTag(tag)
            .semantics {
                contentDescription = spoken
                role = Role.Button
                onClick {
                    fireDebouncedStep()
                    true
                }
            }
            .pointerInput(tag) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    fireDebouncedStep()
                    var inside = true
                    var repeatJob: Job? = scope.launch {
                        delay(STEP_HOLD_DELAY_MS)
                        while (pressed && inside) {
                            latestStep()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            delay(STEP_HOLD_REPEAT_MS)
                        }
                    }
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            inside = c.position.x in 0f..this.size.width.toFloat() &&
                                c.position.y in 0f..this.size.height.toFloat()
                            if (!inside) {
                                repeatJob?.cancel()
                                repeatJob = null
                            }
                            c.consume()
                        }
                    } finally {
                        pressed = false
                        repeatJob?.cancel()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun QuickEncoderPill(
    label: String,
    knob: PanelKnob,
    theme: Theme,
    feed: PanelFeed,
    fontSize: Float,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(theme.bed.color.copy(alpha = 0.62f))
            .border(1.dp, theme.label.color.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepRepeaterBox(
            tag = "$tag-minus",
            spoken = "$label decrement",
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.04f)),
            onStep = { feed.turn(knob, -1) },
        ) {
            BasicText(
                "−",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(fontSize * 1.15f),
                    color = theme.keyText.color,
                ),
                maxLines = 1,
            )
        }
        BasicText(
            label,
            Modifier.weight(0.24f),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(fontSize * 0.90f),
                letterSpacing = dsp(fontSize * 0.04f),
                color = theme.led.color,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(fontSize * 0.92f)),
        )
        StepRepeaterBox(
            tag = "$tag-plus",
            spoken = "$label increment",
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.04f)),
            onStep = { feed.turn(knob, 1) },
        ) {
            BasicText(
                "+",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(fontSize * 1.15f),
                    color = theme.keyText.color,
                ),
                maxLines = 1,
            )
        }
    }
}

/** Flanking `<` / `>` stepper button beside [WorkstationBankPill] for instant `K1..K8` page nudging. */
@Composable
fun WorkstationBankStepButton(
    dir: Int,
    theme: Theme,
    feed: PanelFeed,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val isPrev = dir < 0
    val glyph = if (isPrev) "<" else ">"
    val tag = if (isPrev) "bank-step-prev" else "bank-step-next"
    val spoken = if (isPrev) "Previous parameter page" else "Next parameter page"
    val fontSize = max(9f, 11.5f * scale)
    StepRepeaterBox(
        tag = tag,
        spoken = spoken,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.24f))
            .border(1.dp, theme.label.color.copy(alpha = 0.20f), RoundedCornerShape(50)),
        onStep = { feed.turn(PanelKnob.SELECT, if (isPrev) -1 else 1) },
    ) {
        BasicText(
            glyph,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(fontSize),
                color = theme.keyText.color,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}

/** Stages a picked SAF audio URI (`WAV/MP3/FLAC/OGG`) into `/data/vocoder/voc_mod.<ext>` and notifies firmware. */
suspend fun stageVocoderAudioUri(
    ctx: Context,
    uri: Uri,
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val result = withContext(Dispatchers.IO) {
        runCatching {
            val cr = ctx.contentResolver
            val rawName = Incoming.name(cr, uri).ifBlank { "voc_mod.wav" }
            val mime = cr.getType(uri).orEmpty()
            val fmt = WorkstationSysEx.inferVocoderAudioFormat(if (rawName.contains('.')) rawName else mime)
            val ext = WorkstationSysEx.vocoderExtensionForFormat(fmt)
            val bytes = Incoming.read(cr, uri, max = 32 shl 20)
            if (bytes.isEmpty()) error("Selected audio file is empty")

            // 1. Always stage a local copy inside app filesDir/felucca_unleashed/vocoder/
            val localDir = File(ctx.filesDir, "felucca_unleashed/vocoder").apply { mkdirs() }
            for (oldExt in listOf("wav", "mp3", "flac", "ogg")) {
                if (oldExt != ext) File(localDir, "voc_mod.$oldExt").delete()
            }
            File(localDir, "voc_mod.$ext").writeBytes(bytes)

            // 2. Stream raw bytes into RemoteFM1/data/felucca_unleashed/vocoder/voc_mod.<ext> (fs1 /data/vocoder/)
            val folder = RemoteFolderHost.folder
            if (folder != null) {
                folder.mkdir("data/felucca_unleashed/vocoder")
                for (oldExt in listOf("wav", "mp3", "flac", "ogg")) {
                    if (oldExt != ext) folder.delete("data/felucca_unleashed/vocoder/voc_mod.$oldExt")
                }
                val relPath = "data/felucca_unleashed/vocoder/voc_mod.$ext"
                val chunkMax = Fs.MAX_LEN
                var off = 0
                while (off < bytes.size) {
                    val len = min(chunkMax, bytes.size - off)
                    val bb = ByteBuffer.wrap(bytes, off, len)
                    val rc = folder.write(relPath, if (off == 0) -1L else off.toLong(), bb, len)
                    if (rc < 0) error("fs1 write failed ($rc)")
                    off += len
                }
                RemoteFolderHost.noteChanged()
            }

            Triple(rawName, "/data/vocoder/voc_mod.$ext", fmt)
        }
    }

    result.onSuccess { (displayName, virtualPath, fmt) ->
        ui.vocoderDeck = ui.vocoderDeck.copy(
            fileLoaded = true,
            fileName = displayName,
            virtualPath = virtualPath,
            fmt = fmt,
        )
        feed.sysexToFirmware(WorkstationSysEx.vocoderLoadFile(ui.activePart, virtualPath, fmt))
        feed.toast.show("Vocoder FILE: $displayName → $virtualPath", ToastCenter.Tone.OK, 2.2)
    }.onFailure { err ->
        feed.toast.show("Vocoder file error: ${err.message ?: "unreadable"}", ToastCenter.Tone.NEUTRAL, 2.2)
    }
}

/**
 * Left & Right OLED Flank Rails placed in the unused vertical margins inside `displayBay`:
 * - Left Rail: `PAGE −`, `PAGE +`, `PRST −`, `PRST +`, `STEP-1` lock toggle
 * Curated daily-use OLED Side-Rail Quick Buttons (v5.46) with user-customizable slots persisted in SharedPreferences:
 * - Left Rail defaults:  `PAGE −`, `PAGE +` (`op 85 sub=3`), `PRST −`, `PRST +`, `FAV ★` (`op 86`)
 * - Right Rail defaults: `XYZ` (floating drawer), `MUTE` (active track), `CLICK` (metronome), `CMP` (Compare A/B), `VOC` (popover: Mic / File)
 * Long-press any rail slot to customize its action from the full [RailSlotAction] catalog.
 */
enum class RailSlotAction(val id: String, val label: String, val shortLabel: String, val tag: String) {
    PAGE_PREV("page_prev", "PAGE −", "PG−", "rail-page-minus"),
    PAGE_NEXT("page_next", "PAGE +", "PG+", "rail-page-plus"),
    PRST_PREV("prst_prev", "PRST −", "PR−", "rail-preset-minus"),
    PRST_NEXT("prst_next", "PRST +", "PR+", "rail-preset-plus"),
    FAV_TOGGLE("fav", "FAV ★", "★", "rail-fav"),
    XYZ_DRAWER("xyz", "XYZ 3D", "XYZ", "rail-xyz"),
    TRACK_MUTE("mute", "MUTE", "MUTE", "rail-mute"),
    CLICK_TOGGLE("click", "CLICK", "CLK", "rail-click"),
    COMPARE_AB("cmp", "CMP A/B", "CMP", "rail-cmp"),
    VOC_POPOVER("voc", "VOC", "VOC", "rail-voc"),
    VOC_MIC("voc_mic", "VOC MIC", "MIC", "rail-voc-mic"),
    VOC_FILE("voc_file", "VOC FILE", "FILE", "rail-aud-file"),
    FINE_TOGGLE("fine", "FINE", "FINE", "rail-fine"),
    STEP1_LOCK("step1", "STEP-1", "1-ST", "rail-step-lock"),
    HOLD_LATCH("hold", "LATCH", "HOLD", "rail-hold"),
    MANUAL_SNAP("snap", "MANUAL", "MAN", "rail-snap"),
    PANIC("panic", "PANIC", "PNC", "rail-panic");

    companion object {
        val DEFAULT_LEFT = listOf(PAGE_PREV, PAGE_NEXT, PRST_PREV, PRST_NEXT, FAV_TOGGLE)
        val DEFAULT_RIGHT = listOf(XYZ_DRAWER, TRACK_MUTE, CLICK_TOGGLE, COMPARE_AB, VOC_POPOVER)
        fun of(raw: String?, fallback: RailSlotAction): RailSlotAction =
            entries.firstOrNull { it.id == raw } ?: fallback
    }
}

@Composable
private fun RailStepperPill(
    label: String,
    tag: String,
    spoken: String,
    theme: Theme,
    fontSize: Float,
    modifier: Modifier = Modifier,
    learnTargetId: String? = null,
    feed: PanelFeed? = null,
    onStep: () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(theme.bed.color.copy(alpha = 0.65f))
            .border(1.dp, theme.label.color.copy(alpha = 0.18f), RoundedCornerShape(9.dp)),
    ) {
        StepRepeaterBox(
            tag = tag,
            spoken = spoken,
            modifier = Modifier.fillMaxSize(),
            onStep = {
                if (feed?.learnActive == true && learnTargetId != null) {
                    feed.learn.pick(learnTargetId)
                } else {
                    onStep()
                }
            },
        ) {
            BasicText(
                label,
                Modifier.padding(horizontal = 2.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(fontSize),
                    letterSpacing = dsp(fontSize * 0.03f),
                    color = theme.keyText.color,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize)),
            )
        }
        if (feed != null && learnTargetId != null) {
            LearnOutline(learnTargetId, 9f, theme, feed.learn)
        }
    }
}

@Composable
private fun RailTogglePill(
    label: String,
    active: Boolean,
    accent: Color,
    theme: Theme,
    fontSize: Float,
    tag: String,
    spoken: String,
    modifier: Modifier = Modifier,
    learnTargetId: String? = null,
    feed: PanelFeed? = null,
    onClick: () -> Unit,
) {
    val bg = if (active) lerp(theme.bed.color, accent, 0.24f) else theme.bed.color.copy(alpha = 0.65f)
    val border = if (active) accent.copy(alpha = 0.85f) else theme.label.color.copy(alpha = 0.18f)
    val fg = if (active) accent else theme.keyText.color
    Box(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(9.dp))
            .clickable(remember { MutableInteractionSource() }, null) {
                if (feed?.learnActive == true && learnTargetId != null) {
                    feed.learn.pick(learnTargetId)
                } else {
                    onClick()
                }
            }
            .testTag(tag)
            .semantics {
                contentDescription = spoken
                role = Role.Button
                selected = active
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            Modifier.padding(horizontal = 2.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(fontSize),
                letterSpacing = dsp(fontSize * 0.03f),
                color = fg,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize)),
        )
        if (feed != null && learnTargetId != null) {
            LearnOutline(learnTargetId, 9f, theme, feed.learn)
        }
    }
}

@Composable
private fun QuickMasterPill(
    theme: Theme,
    feed: PanelFeed,
    fontSize: Float,
    modifier: Modifier = Modifier,
) {
    feed.knobs.version
    val pct = (feed.knobs.master.coerceIn(0, 1023) / 1023f * 100f).roundToInt()
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(theme.bed.color.copy(alpha = 0.55f))
            .testTag("quick-master")
            .pointerInput(feed) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (feed.learnActive) {
                        feed.learn.pick("MASTER")
                        return@awaitEachGesture
                    }
                    val startMaster = feed.knobs.master
                    var anchorPos = down.position
                    var dragStarted = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        val totalDx = (c.position.x - down.position.x) / density
                        val totalDy = (c.position.y - down.position.y) / density
                        if (!dragStarted) {
                            if (hypot(totalDx, totalDy) < 10f) continue
                            dragStarted = true
                            anchorPos = c.position
                        }
                        val dx = (c.position.x - anchorPos.x) / density
                        val dy = (c.position.y - anchorPos.y) / density
                        val delta = dx - dy
                        val next = (startMaster + (delta * feed.effectivePrecision.scale / 140f * 1023f).roundToInt())
                            .coerceIn(0, 1023)
                        feed.master(next)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "MST $pct%",
            Modifier.padding(horizontal = 4.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize),
                letterSpacing = dsp(fontSize * 0.04f),
                color = theme.led.color,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize)),
        )
        LearnOutline("MASTER", 18f, theme, feed.learn)
    }
}

/** Quick Engine Switcher (`ENG - | ENGINE PICKER | ENG +`) placed directly on the Workstation console. */
@Composable
fun WorkstationEngineSwitcher(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val fontSize = max(8f, 10f * scale)
    val allEngines = ui.allSelectableEngines()
    val selected = allEngines.firstOrNull { it.id == ui.selectedEngineId } ?: frankenLuccaEngineById(ui.selectedEngineId)
    val centerTitle = selected?.name ?: "ENGINE"
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.20f))
            .border(1.dp, theme.label.color.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(max(2f, 3f * scale).dp),
        horizontalArrangement = Arrangement.spacedBy(max(2f, 3f * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(0.26f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(7.dp))
                .background(theme.key.color)
                .clickable(remember { MutableInteractionSource() }, null) {
                    if (feed.learnActive) {
                        feed.learn.pick("ENG-")
                    } else {
                        ui.resetModWheel(feed)
                        feed.sysexToFirmware(WorkstationSysEx.enginePrev())
                        ui.selectedEngineId = ui.stepSelectableEngineId(ui.selectedEngineId, -1)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                .testTag("engine-prev")
                .semantics { contentDescription = "Previous synth engine"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "< ENG",
                Modifier.padding(horizontal = 2.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(fontSize * 0.85f),
                    color = theme.keyText.color,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(fontSize * 0.9f)),
            )
            LearnOutline("ENG-", 7f, theme, feed.learn)
        }
        Box(
            Modifier
                .weight(0.48f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(7.dp))
                .background(if (ui.enginePickerOpen) theme.hi.color else theme.bed.color.copy(alpha = 0.65f))
                .border(1.dp, if (ui.engineRosterMismatch) Palette.sheetAccent else theme.led.color.copy(alpha = 0.35f), RoundedCornerShape(7.dp))
                .clickable(remember { MutableInteractionSource() }, null) {
                    ui.enginePickerOpen = !ui.enginePickerOpen
                }
                .testTag("engine-picker")
                .semantics { contentDescription = "Open ${allEngines.size}-engine picker"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                centerTitle,
                Modifier.padding(horizontal = 3.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(fontSize),
                    letterSpacing = dsp(fontSize * 0.04f),
                    color = theme.led.color,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(fontSize)),
            )
        }
        Box(
            Modifier
                .weight(0.26f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(7.dp))
                .background(theme.key.color)
                .clickable(remember { MutableInteractionSource() }, null) {
                    if (feed.learnActive) {
                        feed.learn.pick("ENG+")
                    } else {
                        ui.resetModWheel(feed)
                        feed.sysexToFirmware(WorkstationSysEx.engineNext())
                        ui.selectedEngineId = ui.stepSelectableEngineId(ui.selectedEngineId, 1)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                .testTag("engine-next")
                .semantics { contentDescription = "Next synth engine"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "ENG >",
                Modifier.padding(horizontal = 2.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(fontSize * 0.85f),
                    color = theme.keyText.color,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(fontSize * 0.9f)),
            )
            LearnOutline("ENG+", 7f, theme, feed.learn)
        }
    }
}

/** Direct Part Select strip (`T1..T4` or banked `T1..T4 | T5..T8` when `NTRK > 4`) emitting `WorkstationSysEx.partSelect` and long-press `op 87 ns=4` enable toggle. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkstationPartStrip(
    rects: List<PRect>,
    m: FaceplateLayout.Mapper,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
) {
    if (rects.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val trkCount = ui.trackCount.coerceIn(1, 8)
    if (trkCount <= 4) {
        for (part in 0 until trkCount) {
            val raw = rects.getOrNull(part) ?: continue
            val r = m.rect(raw)
            val radius = min(10f * m.s, r.h * 0.24f)
            val font = max(8.5f, min(12f * m.s, r.h * 0.32f))
            WorkstationPartPill(
                part = part,
                modifier = Modifier.place(r),
                radius = radius,
                fontSize = font,
                dropPx = 3f * m.s,
                theme = theme,
                feed = feed,
                ui = ui,
                onHaptic = { haptic.performHapticFeedback(it) },
            )
        }
        return
    }

    var bank by remember { mutableIntStateOf(if (ui.selectedPart >= 4) 1 else 0) }
    LaunchedEffect(ui.selectedPart) {
        val targetBank = if (ui.selectedPart in 4..7) 1 else if (ui.selectedPart in 0..3) 0 else bank
        if (targetBank != bank) bank = targetBank
    }

    val minX = rects.minOf { it.x }
    val minY = rects.minOf { it.y }
    val maxX = rects.maxOf { it.x + it.w }
    val maxY = rects.maxOf { it.y + it.h }
    val unionRect = m.rect(PRect(minX, minY, maxX - minX, maxY - minY))
    val gapDp = max(2f, 2.8f * m.s).dp
    val radius = min(10f * m.s, unionRect.h * 0.24f)
    val font = max(8f, min(11.5f * m.s, unionRect.h * 0.30f))

    Row(
        Modifier
            .place(unionRect)
            .testTag("part-strip-banked"),
        horizontalArrangement = Arrangement.spacedBy(gapDp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (slot in 0 until 4) {
            val part = bank * 4 + slot
            if (part < trkCount) {
                WorkstationPartPill(
                    part = part,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    radius = radius,
                    fontSize = font,
                    dropPx = 3f * m.s,
                    theme = theme,
                    feed = feed,
                    ui = ui,
                    onHaptic = { haptic.performHapticFeedback(it) },
                )
            } else {
                Spacer(Modifier.weight(1f).fillMaxHeight())
            }
        }
        val bankFont = max(6.5f, min(8.8f * m.s, unionRect.h * 0.21f))
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .weight(0.76f)
                .fillMaxHeight()
                .testTag("part-bank-toggle")
                .semantics {
                    contentDescription = if (bank == 0) "Switch track bank to T5 to T8" else "Switch track bank to T1 to T4"
                    role = Role.Button
                }
                .clickable(interactionSource = interaction, indication = null) {
                    bank = if (bank == 0) 1 else 0
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                capFace(
                    face = lerp(theme.key.color, theme.lo.color, 0.22f),
                    hi = theme.hi.color,
                    lo = theme.lo.color,
                    radius = radius * density,
                    drop = 3f * m.s * density,
                    dy = 0f,
                )
            }
            Column(
                Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val b0Color = if (bank == 0) theme.led.color else theme.keyText.color.copy(alpha = 0.42f)
                val b1Color = if (bank == 1) theme.led.color else theme.keyText.color.copy(alpha = 0.42f)
                BasicText(
                    "1-4",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(bankFont),
                        fontWeight = if (bank == 0) FontWeight.Bold else FontWeight.Medium,
                        color = b0Color,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
                BasicText(
                    "5-8",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(bankFont),
                        fontWeight = if (bank == 1) FontWeight.Bold else FontWeight.Medium,
                        color = b1Color,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkstationPartPill(
    part: Int,
    modifier: Modifier,
    radius: Float,
    fontSize: Float,
    dropPx: Float,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    onHaptic: (HapticFeedbackType) -> Unit,
) {
    val active = ui.selectedPart == part
    val disabled = ui.isTrackDisabled(part)
    val interaction = remember { MutableInteractionSource() }
    val faceColor = when {
        active && disabled -> lerp(theme.hi.color, theme.key.color, 0.45f)
        active -> theme.hi.color
        disabled -> theme.key.color.copy(alpha = 0.56f)
        else -> theme.key.color
    }
    val labelColor = when {
        active && disabled -> theme.led.color.copy(alpha = 0.65f)
        active -> theme.led.color
        disabled -> theme.keyText.color.copy(alpha = 0.44f)
        else -> theme.keyText.color
    }
    Box(
        modifier
            .testTag("part-t${part + 1}")
            .semantics {
                contentDescription = if (disabled) "Select part T${part + 1} (disabled)" else "Select part T${part + 1}"
                role = Role.Tab
                selected = active
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    if (feed.learnActive) {
                        feed.learn.pick("T${part + 1}")
                        return@combinedClickable
                    }
                    ui.selectPartAndAutoEnable(part, feed)
                    onHaptic(HapticFeedbackType.SegmentTick)
                },
                onLongClick = {
                    if (feed.learnActive) return@combinedClickable
                    val n = ui.trackCount.coerceIn(1, 8)
                    val fullMask = (1 shl n) - 1
                    val activeMaskBefore = fullMask and ui.partsOffMask.inv()
                    val turningOff = (ui.partsOffMask and (1 shl part)) == 0
                    val isLastActive = turningOff && activeMaskBefore == (1 shl part)
                    if (!isLastActive) {
                        ui.partsOffMask = ui.partsOffMask xor (1 shl part)
                    }
                    feed.sysexToFirmware(WorkstationSysEx.setTrackEnabled(part, WorkstationSysEx.TRACK_MODE_TOGGLE))
                    feed.requestTelemRefresh(immediate = true)
                    onHaptic(HapticFeedbackType.LongPress)
                    feed.toast.show(
                        when {
                            isLastActive -> "At least 1 track must stay ON"
                            turningOff -> "T${part + 1} OFF (0% DSP)"
                            else -> "T${part + 1} ON"
                        },
                        ToastCenter.Tone.NEUTRAL,
                        1.4,
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            capFace(
                face = faceColor,
                hi = theme.hi.color,
                lo = theme.lo.color,
                radius = radius * density,
                drop = dropPx * density,
                dy = 0f,
            )
            val dotRadius = max(1.6f, min(2.4f, size.minDimension * 0.08f))
            val dotCenter = Offset(size.width - dotRadius * 2.3f, dotRadius * 2.3f)
            if (disabled) {
                drawCircle(
                    color = Color(0xFF9C5E4E).copy(alpha = 0.72f),
                    radius = dotRadius,
                    center = dotCenter,
                )
            } else if (ui.trackCount > 4) {
                drawCircle(
                    color = Color(0xFF42D68A).copy(alpha = if (active) 0.95f else 0.65f),
                    radius = dotRadius,
                    center = dotCenter,
                )
            }
        }
        BasicText(
            "T${part + 1}",
            Modifier.padding(horizontal = 2.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(fontSize),
                letterSpacing = dsp(fontSize * 0.05f),
                color = labelColor,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(fontSize)),
        )
        LearnOutline("T${part + 1}", radius, theme, feed.learn)
    }
}

/** Flagship performance actions: `LATCH` (Arp Hold), `TAP` (Tap Tempo), `MUTATE`, and `UNDO`. */
@Composable
fun WorkstationPerformanceStrip(
    rects: List<PRect>,
    m: FaceplateLayout.Mapper,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val learnIds = listOf("HOLD", "TAP", "MUTATE", "UNDO")
    val items = listOf(
        Triple("LATCH", "perf-latch", "Arpeggiator latch toggle"),
        Triple("TAP", "perf-tap", "Tap tempo"),
        Triple("MUTATE", "perf-mutate", "Mutate pattern"),
        Triple("UNDO", "perf-undo", "Undo last change"),
    )
    items.forEachIndexed { idx, (legend, tag, spoken) ->
        val raw = rects.getOrNull(idx) ?: return@forEachIndexed
        val r = m.rect(raw)
        val radius = min(10f * m.s, r.h * 0.24f)
        val font = max(7.5f, min(11.5f * m.s, r.h * 0.28f))
        var pressed by remember(tag) { mutableStateOf(false) }
        val active = idx == 0 && ui.arpLatchActive
        val faceColor = when {
            active || pressed -> lerp(theme.key.color, theme.hi.color, 0.72f)
            idx == 2 -> lerp(theme.key.color, Palette.sheetAccent, 0.14f)
            else -> theme.key.color
        }
        Box(Modifier.place(r)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag(tag)
                    .semantics { contentDescription = spoken; role = Role.Button }
                    .pointerInput(idx, feed, ui) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            down.consume()
                            if (feed.learnActive) {
                                feed.learn.pick(learnIds[idx])
                                return@awaitEachGesture
                            }
                            pressed = true
                            var inside = true
                            var longPressed = false
                            val longJob: Job? = if (idx == 2) {
                                scope.launch {
                                    delay(420L)
                                    if (pressed && inside) {
                                        longPressed = true
                                        pressed = false
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        ui.mutateConfigOpen = true
                                        feed.sysexToFirmware(WorkstationSysEx.smartMutateGet(ui.activePart.coerceIn(0, 7)))
                                    }
                                }
                            } else {
                                null
                            }
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                val c = ev.changes.firstOrNull { it.id == down.id }
                                if (c == null || !c.pressed) break
                                inside = c.position.x in 0f..this.size.width.toFloat() && c.position.y in 0f..this.size.height.toFloat()
                                c.consume()
                            }
                            longJob?.cancel()
                            pressed = false
                            if (inside && !longPressed) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                when (idx) {
                                    0 -> {
                                        ui.arpLatchActive = !ui.arpLatchActive
                                        feed.sysexToFirmware(WorkstationSysEx.arpLatch(null))
                                    }
                                    1 -> feed.sysexToFirmware(WorkstationSysEx.tapTempo())
                                    2 -> triggerSmartMutateNow(ui, feed)
                                    3 -> feed.sysexToFirmware(WorkstationSysEx.undo())
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
            Canvas(Modifier.fillMaxSize()) {
                capFace(
                    face = faceColor,
                    hi = theme.hi.color,
                    lo = theme.lo.color,
                    radius = radius * density,
                    drop = 3f * m.s * density,
                    dy = if (pressed) density else 0f,
                )
            }
            Row(
                Modifier.offset(y = if (pressed) 1.dp else 0.dp).padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (idx == 0) {
                    Box(
                        Modifier
                            .size(max(4f, r.h * 0.14f).dp)
                            .clip(CircleShape)
                            .background(if (active) theme.led.color else theme.ledOff.color.copy(alpha = 0.55f))
                    )
                }
                BasicText(
                    legend,
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(font),
                        letterSpacing = dsp(font * 0.05f),
                        color = if (active) theme.led.color else theme.keyText.color,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(font)),
                )
            }
            LearnOutline(learnIds[idx], radius, theme, feed.learn)
        }
            if (idx == 2) {
                val badgeSize = max(16f, min(20f, r.h * 0.48f))
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(badgeSize.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(1.dp, Palette.sheetAccent.copy(alpha = 0.72f), CircleShape)
                        .pointerInput(feed, ui) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    c.consume()
                                    if (!c.pressed) {
                                        if (!feed.learnActive) {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            ui.mutateConfigOpen = true
                                            feed.sysexToFirmware(WorkstationSysEx.smartMutateGet(ui.activePart.coerceIn(0, 7)))
                                        }
                                        break
                                    }
                                }
                            }
                        }
                        .testTag("perf-mutate-cfg")
                        .semantics { contentDescription = "Configure Smart Mutate"; role = Role.Button },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "⚙",
                        style = TextStyle(
                            fontFamily = RfmFonts.ui,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(max(8.5f, badgeSize * 0.56f)),
                            color = Palette.sheetAccent,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
    if (ui.mutateConfigOpen) {
        MutateConfigPopover(
            theme = theme,
            feed = feed,
            ui = ui,
            onDismiss = { ui.mutateConfigOpen = false },
        )
    }
}

/** In-faceplate compact overlay listing all 64 FrankenLucca engines grouped into 6 synthesis families for 1-tap switching. */
@Composable
fun WorkstationEnginePickerOverlay(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    val normQuery = searchQuery.trim().lowercase()
    val isLight = Palette.sheetBackground.red * 0.299f + Palette.sheetBackground.green * 0.587f + Palette.sheetBackground.blue * 0.114f > 0.55f
    val tileBg = if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.08f)
    val tileBrd = if (isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.12f)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
            .padding(16.dp)
            .testTag("engine-picker-overlay"),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxWidth < 520.dp
        val cols = if (compact) 3 else if (maxWidth >= 820.dp) 5 else 4
        Column(
            Modifier
                .widthIn(max = 960.dp)
                .heightIn(max = minOf(maxHeight, 740.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetBackground)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .clickable(remember { MutableInteractionSource() }, null) {} // consume taps inside card
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    "FRANKENLUCCA ENGINES (${ui.allSelectableEngines().size})",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(17f),
                        letterSpacing = dsp(0.8f),
                        color = Palette.sheetText,
                    ),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(tileBg)
                        .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("engine-picker-close"),
                ) {
                    BasicText(
                        "CLOSE",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(13f),
                            color = Palette.sheetText,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            // Instant search bar (v5.33)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(tileBg)
                    .border(1.dp, tileBrd, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                if (searchQuery.isEmpty()) {
                    BasicText(
                        "Search engines by name or family...",
                        style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(12.5f), color = Palette.sheetMuted),
                    )
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(12.5f), color = Palette.sheetText),
                    modifier = Modifier.fillMaxWidth().testTag("engine-picker-search"),
                )
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (family in FRANKENLUCCA_ENGINE_FAMILIES + listOfNotNull(
                    if (ui.dynamicEngines.isNotEmpty()) FrankenLuccaFamily("Firmware Extra", ui.dynamicEngines.toList()) else null,
                )) {
                    val filtered = if (normQuery.isEmpty()) family.engines
                    else family.engines.filter {
                        it.name.lowercase().contains(normQuery) || family.title.lowercase().contains(normQuery)
                    }
                    if (filtered.isEmpty()) continue
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        BasicText(
                            "${family.title.uppercase()} (${filtered.size})",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(13f),
                                letterSpacing = dsp(0.6f),
                                color = Palette.sheetAccent,
                            ),
                        )
                        for (row in filtered.chunked(cols)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                for (eng in row) {
                                    val selected = ui.selectedEngineId == eng.id
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) Palette.sheetAccent else tileBg)
                                            .border(
                                                1.dp,
                                                if (selected) Palette.sheetAccent else tileBrd,
                                                RoundedCornerShape(8.dp),
                                            )
                                            .clickable(remember { MutableInteractionSource() }, null) {
                                                ui.resetModWheel(feed)
                                                feed.sysexToFirmware(WorkstationSysEx.engineSet(eng.id))
                                                ui.selectedEngineId = eng.id
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onDismiss()
                                            }
                                            .padding(horizontal = 4.dp, vertical = 3.dp)
                                            .testTag("engine-item-${eng.id}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            BasicText(
                                                eng.name,
                                                style = TextStyle(
                                                    fontFamily = RfmFonts.hardware,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = dsp(13f),
                                                    color = if (selected) Palette.sheetBackground else Palette.sheetText,
                                                    textAlign = TextAlign.Center,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                autoSize = TextAutoSize.StepBased(minFontSize = dsp(9.5f), maxFontSize = dsp(13.5f)),
                                            )
                                            BasicText(
                                                family.title,
                                                style = TextStyle(
                                                    fontFamily = RfmFonts.ui,
                                                    fontSize = dsp(9.5f),
                                                    color = (if (selected) Palette.sheetBackground else Palette.sheetMuted).copy(alpha = 0.85f),
                                                    textAlign = TextAlign.Center,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                repeat(cols - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Renders the Workstation Console Strip: direct PanelLabel buttons + 1-tap HELP, PANIC & PRST. */
@Composable
fun WorkstationConsoleStrip(
    slots: List<FaceplateLayout.ConsoleButtonSlot>,
    m: FaceplateLayout.Mapper,
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi? = LocalFaceplateUi.current,
    onOpenPresetBrowser: () -> Unit = {
        ui?.let {
            it.presetBrowserPackExpanded = false
            it.presetBrowserOpen = true
        }
    },
) {
    for (slot in slots) {
        val r = m.rect(slot.rect)
        val radius = slot.radius * m.s
        val font = slot.font * m.s
        when (val target = slot.target) {
            is FaceplateLayout.ConsoleTarget.Label -> {
                if (target.label == PanelLabel.PLAY) {
                    WorkstationPlayPauseButton(
                        theme = theme,
                        feed = feed,
                        ui = ui,
                        w = r.w,
                        h = r.h,
                        radius = radius,
                        font = font,
                        drop = 3.5f * m.s,
                        modifier = Modifier.place(r),
                    )
                } else {
                    PanelButton(
                        label = target.label,
                        theme = theme,
                        feed = feed,
                        w = r.w,
                        h = r.h,
                        radius = radius,
                        font = font,
                        drop = 3.5f * m.s,
                        modifier = Modifier.place(r),
                    )
                }
            }
            is FaceplateLayout.ConsoleTarget.Action -> {
                WorkstationActionButton(
                    action = target.action,
                    theme = theme,
                    feed = feed,
                    w = r.w,
                    h = r.h,
                    radius = radius,
                    font = font,
                    drop = 3.5f * m.s,
                    ui = ui,
                    onOpenPresetBrowser = onOpenPresetBrowser,
                    modifier = Modifier.place(r),
                )
            }
        }
    }
}

/** Dedicated PLAY/PAUSE toggle button paired with separate STOP button in Workstation mode. */
@Composable
private fun WorkstationPlayPauseButton(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi?,
    w: Float,
    h: Float,
    radius: Float,
    font: Float,
    drop: Float = 3.5f,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    feed.lights.version
    val playing = LedLevel.lit(feed.lights.playGreen)
    val paused = ui?.transportPaused == true
    val faceColor = when {
        paused -> lerp(theme.key.color, Palette.orange, if (pressed) 0.45f else 0.24f)
        playing -> lerp(theme.key.color, Palette.playGlyph, if (pressed) 0.45f else 0.20f)
        else -> if (pressed) theme.hi.color else theme.key.color
    }
    Box(
        modifier
            .size(w.dp, h.dp)
            .testTag("button-PLAY")
            .semantics {
                contentDescription = when {
                    paused -> "Resume sequence"
                    playing -> "Pause sequence"
                    else -> "Play sequence"
                }
                role = Role.Button
            }
            .pointerInput(feed, ui) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (feed.learnActive) {
                        feed.learn.pick(MidiTarget.button(PanelLabel.PLAY).id)
                        return@awaitEachGesture
                    }
                    pressed = true
                    var inside = true
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Main)
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) break
                        inside = c.position.x in 0f..this.size.width.toFloat() && c.position.y in 0f..this.size.height.toFloat()
                        c.consume()
                    }
                    pressed = false
                    if (inside) {
                        val nowPlaying = LedLevel.lit(feed.lights.playGreen)
                        val nowPaused = ui?.transportPaused == true
                        when {
                            nowPaused -> {
                                ui.transportPaused = false
                                feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(5))
                            }
                            nowPlaying -> {
                                ui?.transportPaused = true
                                feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(4))
                            }
                            else -> {
                                ui?.transportPaused = false
                                feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(1))
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            capFace(
                face = faceColor,
                hi = theme.hi.color,
                lo = theme.lo.color,
                radius = radius * density,
                drop = drop * density,
                dy = if (pressed) density else 0f,
            )
        }
        BasicText(
            if (playing && !paused) "❚❚" else "▶",
            Modifier.offset(y = if (pressed) 1.dp else 0.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(max(10f, font * 1.15f)),
                color = if (paused) Palette.orange else Palette.playGlyph,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
        LearnOutline(MidiTarget.button(PanelLabel.PLAY).id, radius, theme, feed.learn)
    }
}

/** Dedicated 1-tap Workstation Action Button (HELP [GLO+EDIT], PANIC CC 123, PRST browser, STOP). */
@Composable
fun WorkstationActionButton(
    action: FaceplateLayout.ConsoleAction,
    theme: Theme,
    feed: PanelFeed,
    w: Float,
    h: Float,
    radius: Float,
    font: Float,
    drop: Float = 3.5f,
    ui: FaceplateUi? = null,
    modifier: Modifier = Modifier,
    onOpenPresetBrowser: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var pressed by remember(action) { mutableStateOf(false) }
    val faceColor = when (action) {
        FaceplateLayout.ConsoleAction.PANIC -> lerp(theme.key.color, Palette.recGlyph, if (pressed) 0.42f else 0.16f)
        FaceplateLayout.ConsoleAction.HELP -> lerp(theme.key.color, theme.hi.color, if (pressed) 0.8f else 0.25f)
        FaceplateLayout.ConsoleAction.PRESETS -> lerp(theme.key.color, theme.led.color, if (pressed) 0.40f else 0.18f)
        FaceplateLayout.ConsoleAction.STOP -> lerp(theme.key.color, Palette.orange, if (pressed) 0.42f else 0.14f)
    }
    Box(
        modifier
            .size(w.dp, h.dp)
            .testTag("button-${action.legend}")
            .semantics { contentDescription = action.spoken; role = Role.Button }
            .pointerInput(action, feed, ui, onOpenPresetBrowser) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (feed.learnActive) {
                        feed.learn.pick(action.legend)
                        return@awaitEachGesture
                    }
                    pressed = true
                    var inside = true
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Main)
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) break
                        inside = c.position.x in 0f..this.size.width.toFloat() && c.position.y in 0f..this.size.height.toFloat()
                        c.consume()
                    }
                    pressed = false
                    if (inside) {
                        when (action) {
                            FaceplateLayout.ConsoleAction.HELP -> scope.launch { triggerHelpChord(feed) }
                            FaceplateLayout.ConsoleAction.PANIC -> triggerMidiPanic(feed)
                            FaceplateLayout.ConsoleAction.PRESETS -> onOpenPresetBrowser()
                            FaceplateLayout.ConsoleAction.STOP -> {
                                ui?.transportPaused = false
                                ui?.seqPhrasePreviewId = -1
                                feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(2))
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            capFace(
                face = faceColor,
                hi = theme.hi.color,
                lo = theme.lo.color,
                radius = radius * density,
                drop = drop * density,
                dy = if (pressed) density else 0f,
            )
        }
        Row(
            Modifier.offset(y = if (pressed) 1.dp else 0.dp).padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (action == FaceplateLayout.ConsoleAction.PANIC) {
                Canvas(Modifier.size(max(5f, h * 0.13f).dp)) {
                    drawCircle(Palette.recGlyph)
                }
            }
            BasicText(
                if (action == FaceplateLayout.ConsoleAction.STOP) "■" else action.legend,
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(if (action == FaceplateLayout.ConsoleAction.STOP) max(9f, font * 1.05f) else font),
                    letterSpacing = dsp(font * 0.06f),
                    color = when (action) {
                        FaceplateLayout.ConsoleAction.HELP, FaceplateLayout.ConsoleAction.PRESETS -> theme.led.color
                        FaceplateLayout.ConsoleAction.STOP -> Palette.orange
                        else -> theme.keyText.color
                    },
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(max(6.5f, font * 0.5f)), maxFontSize = dsp(font)),
            )
        }
        LearnOutline(action.legend, radius, theme, feed.learn)
    }
}

/** Workstation left-side Pitch Bend & Modulation wheel bay (Lote 4). */
@Composable
fun WorkstationWheelBay(
    theme: Theme,
    r: PRect,
    scale: Float,
    feed: PanelFeed? = null,
    modifier: Modifier = Modifier,
    ui: FaceplateUi? = LocalFaceplateUi.current,
) {
    PitchModWheelsContent(
        theme = theme,
        scale = scale,
        feed = feed,
        ui = ui,
        modifier = modifier
            .place(r)
            .testTag("wheel-bay"),
    )
}
