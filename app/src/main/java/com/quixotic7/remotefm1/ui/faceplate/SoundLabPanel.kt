// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Wave 2 Track 2 (v0.9.0 Sound Lab):
//   - MANUAL snapshot + Quick Recall Q1..Q4 (tap load / long-press or Save mode save)
//   - JN-80 / Voice Panel (Voice Alloc, Takeover JUMP/JOIN, Voice Spread, Juno VCA/VCF Inv/Chorus/LFO Delay, LCD Tone sync)
//   - Vitalis Visual Wavetable Editor (Wave Lines Canvas, Harmonic Editor Bar Graph, Audio -> WT capture, FM/RM Osc)
package com.quixotic7.remotefm1.ui.faceplate

import android.content.Context
import android.content.SharedPreferences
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.abs
import kotlin.math.roundToInt

/** Maps firmware `lcdTone` (`0..2`) to host [DisplayTonePreset]. */
fun v090LcdToneToPreset(lcdTone: Int): DisplayTonePreset = when (lcdTone.coerceIn(0, 2)) {
    1 -> DisplayTonePreset.NIGHT_DIM
    2 -> DisplayTonePreset.VIVID_FULL
    else -> DisplayTonePreset.SOFT_STUDIO
}

/** Maps host [DisplayTonePreset] to firmware `lcdTone` (`0..2`). */
fun displayTonePresetToV090(preset: DisplayTonePreset): Int = when (preset) {
    DisplayTonePreset.SOFT_STUDIO -> 0
    DisplayTonePreset.NIGHT_DIM -> 1
    DisplayTonePreset.VIVID_FULL -> 2
    DisplayTonePreset.WARM_AMBER -> 0
}

/** Triggers `MANUAL` front-panel snapshot (`Op 118 subop 1`). */
fun triggerManualSnapshot(
    feed: PanelFeed,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
): ByteArray {
    val frame = WorkstationSysEx.manualSnapshot()
    sendSysEx(frame)
    feed.requestTelemRefresh(immediate = true)
    feed.requestV090Refresh(immediate = true)
    feed.toast.show("MANUAL snapshot synced", ToastCenter.Tone.NEUTRAL, 1.5)
    return frame
}

/** Triggers Quick Recall 1-4 (`act`: 0=save, 1=load, 2=query; `slot`: 0..3). */
fun triggerQuickRecall(
    ui: FaceplateUi,
    feed: PanelFeed,
    act: Int,
    slot: Int,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
): ByteArray {
    val s = slot.coerceIn(0, 3)
    val a = act.coerceIn(0, 2)
    val frame = WorkstationSysEx.quickRecall(a, s)
    sendSysEx(frame)
    if (a == WorkstationSysEx.V090_QR_SAVE) {
        ui.v090State = ui.v090State.copy(quickRecallMask = ui.v090State.quickRecallMask or (1 shl s))
        feed.toast.show("Saved Quick Recall Q${s + 1}", ToastCenter.Tone.NEUTRAL, 1.5)
    } else if (a == WorkstationSysEx.V090_QR_LOAD) {
        feed.toast.show("Loaded Quick Recall Q${s + 1}", ToastCenter.Tone.NEUTRAL, 1.5)
    }
    feed.requestTelemRefresh(immediate = true)
    feed.requestV090Refresh(immediate = true)
    return frame
}

/** Updates a v0.90 config parameter (`Op 118 subop 3`) optimistically and transmits SysEx. */
fun commitV090Config(
    ui: FaceplateUi,
    feed: PanelFeed,
    key: Int,
    value: Int,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
): ByteArray {
    ui.v090State = ui.v090State.applyConfig(key, value)
    val frame = WorkstationSysEx.setV090Config(key, value)
    sendSysEx(frame)
    return frame
}

/** Streams all 16 Wave chunks (`Op 118 subop 4`) for [ui.vitalisWaveNodes] into `USR(slot+1)` frame. */
fun streamVitalisWave(
    ui: FaceplateUi,
    feed: PanelFeed,
    slot: Int = ui.vitalisEditSlot,
    frameIdx: Int = ui.vitalisEditFrame,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
): List<ByteArray> {
    val samples = VitalisWavetableMath.interpolateNodesTo256(ui.vitalisWaveNodes)
    val frames = VitalisWavetableMath.buildWaveChunkFrames(slot, frameIdx, samples)
    for (f in frames) sendSysEx(f)
    return frames
}

/** Streams all 4 Harmonic chunks (`Op 118 subop 5`) for [ui.vitalisHarmonics] into `USR(slot+1)` frame. */
fun streamVitalisHarmonics(
    ui: FaceplateUi,
    feed: PanelFeed,
    slot: Int = ui.vitalisEditSlot,
    frameIdx: Int = ui.vitalisEditFrame,
    sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) },
): List<ByteArray> {
    val frames = VitalisWavetableMath.buildHarmChunkFrames(slot, frameIdx, ui.vitalisHarmonics)
    for (f in frames) sendSysEx(f)
    return frames
}

private enum class SoundLabSection(val label: String, val tag: String) {
    VOICE_JN80("JN-80", "soundlab-tab-voice"),
    VITALIS_WT("VITALIS", "soundlab-tab-vitalis"),
    SCENES("SCENES", "soundlab-tab-scenes"),
    MOD_EQ("MOD/EQ", "soundlab-tab-modeq"),
    MB_NEURAL("MB/NN", "soundlab-tab-mbnn"),
    DSP_AI("DSP/AI", "soundlab-tab-dspai"),
    MIXER_BUS("MIXER", "soundlab-tab-mixer"),
    SURGE_XT("SURGE", "soundlab-tab-surge"),
    AUDIO_MIDI("AUDIO→MIDI", "soundlab-tab-audio-midi"),
    AI_SEQ("AI SEQ", "soundlab-tab-aiseq"),
}

private enum class VitalisEditorMode(val label: String, val tag: String) {
    WAVE_LINES("Wave Lines", "vitalis-mode-wave"),
    HARMONICS("Harmonics", "vitalis-mode-harm"),
}

/** Standalone modal wrapper for [SoundLabPanel] when opened directly from the Faceplate `LAB` pill without a host sheet. */
@Composable
fun SoundLabOverlayDialog(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                .padding(12.dp)
                .testTag("sound-lab-overlay"),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .heightIn(max = minOf(maxHeight, 780.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Palette.sheetBackground)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(18.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .padding(14.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        "SOUND LAB · v1.0.0",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(14f),
                            letterSpacing = dsp(0.8f),
                            color = Palette.sheetText,
                        ),
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("sound-lab-close"),
                    ) {
                        BasicText(
                            "DONE",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10.5f),
                                color = Palette.sheetText,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SoundLabPanel(feed = feed, ui = ui, accent = theme.led.color)
                }
            }
        }
    }
}

/**
 * Shared Sound Lab panel used both inside `SheetPages` (`SheetPageId.SOUND_LAB`) and `SoundLabOverlayDialog`.
 * Provides `MANUAL` snapshot, `Q1..Q4` Quick Recall, `JN-80 / Voice` controls, and the `Vitalis` Wavetable Editor.
 */
@Composable
fun SoundLabPanel(
    feed: PanelFeed,
    ui: FaceplateUi,
    accent: Color = Palette.sheetAccent,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
    val haptic = LocalHapticFeedback.current
    var section by remember {
        mutableStateOf(SoundLabSection.entries.getOrElse(ui.soundLabStartTab) { SoundLabSection.VOICE_JN80 })
    }
    var qrSaveMode by remember { mutableStateOf(false) }

    LaunchedEffect(ui.soundLabStartTab) {
        section = SoundLabSection.entries.getOrElse(ui.soundLabStartTab) { SoundLabSection.VOICE_JN80 }
    }

    LaunchedEffect(feed, ui.activePart) {
        val trk = ui.activePart.coerceIn(0, 7)
        feed.sysexToFirmware(WorkstationSysEx.stateV090Query())
        feed.sysexToFirmware(WorkstationSysEx.quickRecall(WorkstationSysEx.V090_QR_QUERY, 0))
        feed.sysexToFirmware(WorkstationSysEx.vaproTriVcoGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.vitalisDualGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.drawFltGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.mbNeuralGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.sceneMatrixGet())
        feed.sysexToFirmware(WorkstationSysEx.userDspGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.midiGmQuery())
        feed.sysexToFirmware(PresetCatalog.buildOp84QueryFrame(trk))
    }

    val v090 = ui.v090State

    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---- MANUAL Snapshot & Quick Recall 1-4 Card
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.sheetAccent)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            triggerManualSnapshot(feed)
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 14.dp)
                        .testTag("v090-manual")
                        .semantics { contentDescription = "MANUAL snapshot"; role = Role.Button },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "MANUAL",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(12f),
                            letterSpacing = dsp(0.7f),
                            color = Palette.sheetBackground,
                        ),
                        maxLines = 1,
                    )
                }
                BasicText(
                    "Sync live panel to T${ui.activePart + 1}",
                    Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = RfmFonts.ui,
                        fontSize = dsp(12f),
                        color = Palette.sheetMuted2,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (qrSaveMode) Palette.orange else Palette.sheetRaised)
                        .border(
                            1.dp,
                            if (qrSaveMode) Palette.orange else Palette.sheetBorder,
                            RoundedCornerShape(50),
                        )
                        .clickable(remember { MutableInteractionSource() }, null) {
                            qrSaveMode = !qrSaveMode
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 11.dp)
                        .testTag("v090-qr-save-mode")
                        .semantics {
                            contentDescription = "Quick Recall Save mode"
                            selected = qrSaveMode
                            role = Role.Switch
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (qrSaveMode) "SAVE ON" else "SAVE",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10f),
                            color = if (qrSaveMode) Palette.sheetBackground else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (slot in 0 until 4) {
                    val populated = (v090.quickRecallMask and (1 shl slot)) != 0
                    QuickRecallSlotButton(
                        slot = slot,
                        populated = populated,
                        saveMode = qrSaveMode,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        onTap = {
                            val act = if (qrSaveMode) WorkstationSysEx.V090_QR_SAVE else WorkstationSysEx.V090_QR_LOAD
                            triggerQuickRecall(ui, feed, act, slot)
                            if (qrSaveMode) qrSaveMode = false
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        },
                        onLongPress = {
                            triggerQuickRecall(ui, feed, WorkstationSysEx.V090_QR_SAVE, slot)
                            qrSaveMode = false
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                    )
                }
            }
            BasicText(
                if (qrSaveMode) "Tap Q1–Q4 to store current sound in that slot."
                else "Tap Q1–Q4 to recall · Long-press (or toggle SAVE) to store.",
                style = TextStyle(
                    fontFamily = RfmFonts.ui,
                    fontSize = dsp(11f),
                    color = Palette.sheetMuted,
                ),
            )
        }

        // ---- Section Switcher: Scrollable Workstation Sound Lab Tabs
        Row(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
                .horizontalScroll(rememberScrollState())
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (tab in SoundLabSection.entries) {
                val active = section == tab
                Box(
                    Modifier
                        .widthIn(min = 60.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) Palette.sheetAccent else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) { section = tab }
                        .padding(horizontal = 10.dp)
                        .testTag(tab.tag)
                        .semantics { role = Role.Tab; selected = active },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        tab.label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10f),
                            letterSpacing = dsp(0.3f),
                            color = if (active) Palette.sheetBackground else Palette.sheetMuted2,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        when (section) {
            SoundLabSection.VOICE_JN80 -> VoiceAndJunoPanel(ui = ui, feed = feed, prefs = prefs, state = v090)
            SoundLabSection.VITALIS_WT -> VitalisWavetablePanel(ui = ui, feed = feed, state = v090)
            SoundLabSection.SCENES -> SceneMatrixPanel(ui = ui, feed = feed)
            SoundLabSection.MOD_EQ -> ChaosAndDrawFilterPanel(ui = ui, feed = feed)
            SoundLabSection.MB_NEURAL -> MbSplitterNeuralPanel(ui = ui, feed = feed)
            SoundLabSection.DSP_AI -> UserDspAndAiPanel(ui = ui, feed = feed)
            SoundLabSection.MIXER_BUS -> MixerBusPanel(ui = ui, feed = feed)
            SoundLabSection.SURGE_XT -> SurgeXtScenePanel(ui = ui, feed = feed)
            SoundLabSection.AUDIO_MIDI -> AudioToMidiPanel(ui = ui, feed = feed, accent = accent)
            SoundLabSection.AI_SEQ -> SoundLabAiSeqPanel(ui = ui, feed = feed)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickRecallSlotButton(
    slot: Int,
    populated: Boolean,
    saveMode: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val bg = when {
        saveMode -> Palette.orange.copy(alpha = 0.22f)
        populated -> Palette.sheetRaised
        else -> Color.White.copy(alpha = 0.04f)
    }
    val border = when {
        saveMode -> Palette.orange.copy(alpha = 0.70f)
        populated -> accent.copy(alpha = 0.70f)
        else -> Palette.sheetBorder
    }
    Row(
        modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .padding(horizontal = 8.dp)
            .testTag("v090-qr-${slot + 1}")
            .semantics { contentDescription = "Quick Recall Q${slot + 1}"; role = Role.Button },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (populated) accent else Palette.sheetDim),
        )
        Spacer(Modifier.width(6.dp))
        BasicText(
            "Q${slot + 1}",
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(12f),
                color = if (populated || saveMode) Palette.sheetText else Palette.sheetMuted2,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun VoiceAndJunoPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
    prefs: SharedPreferences,
    state: V090WorkstationState,
) {
    val isVaProActive = (ui.liveEngineId ?: state.engineId) == 56
    val sliderColors = SliderDefaults.colors(
        thumbColor = Palette.sheetAccent,
        activeTrackColor = Palette.sheetAccent,
        inactiveTrackColor = Palette.sheetRaised,
    )

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (isVaProActive) {
            VaproTriVcoCard(ui = ui, feed = feed)
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                "VOICE & TAKEOVER",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(10.5f),
                    letterSpacing = dsp(0.8f),
                    color = Palette.sheetAccent,
                ),
            )

            LabSegmentedRow(
                title = "Voice Alloc",
                options = listOf("STEAL", "ACTIVE"),
                selected = state.voiceAlloc,
                tagPrefix = "v090-voice-alloc",
            ) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VOICE_ALLOC, idx)
            }

            LabSegmentedRow(
                title = "Takeover",
                options = listOf("JUMP", "JOIN"),
                selected = state.takeover,
                tagPrefix = "v090-takeover",
            ) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_TAKEOVER, idx)
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BasicText(
                    "Voice Spread",
                    Modifier.width(96.dp),
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(13f), color = Palette.sheetText),
                )
                Slider(
                    value = state.voiceSpread.toFloat(),
                    onValueChange = { raw ->
                        val next = raw.roundToInt().coerceIn(0, 100)
                        if (next != ui.v090State.voiceSpread) {
                            commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VOICE_SPREAD, next)
                        }
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f).testTag("v090-voice-spread"),
                    colors = sliderColors,
                )
                BasicText(
                    "${state.voiceSpread}%",
                    Modifier.width(42.dp),
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(12f), color = Palette.sheetMuted2, textAlign = TextAlign.End),
                )
            }

            LabSegmentedRow(
                title = "LCD Tone",
                options = listOf("Soft", "Night", "Vivid"),
                selected = state.lcdTone,
                tagPrefix = "v090-lcd-tone",
            ) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_LCD_TONE, idx)
                val preset = v090LcdToneToPreset(idx)
                DisplayToneStore.selectPreset(prefs, preset)
                ui.displayTone = DisplayToneStore.current
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.sheetLine))

            BasicText(
                "JN-80 ANALOG PANEL",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(10.5f),
                    letterSpacing = dsp(0.8f),
                    color = Palette.sheetAccent,
                ),
            )

            LabSegmentedRow(
                title = "Juno VCA",
                options = listOf("ENV", "GATE"),
                selected = state.junoVca,
                tagPrefix = "v090-juno-vca",
            ) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_VCA, idx)
            }

            Row(
                Modifier.fillMaxWidth().height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    "Juno VCF Invert",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(13f), color = Palette.sheetText),
                )
                Switch(
                    checked = state.junoVcfInv,
                    onCheckedChange = { on ->
                        commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_VCF_INV, if (on) 1 else 0)
                    },
                    modifier = Modifier.testTag("v090-juno-vcf-inv"),
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = Palette.sheetAccent,
                        checkedThumbColor = Color.White,
                        uncheckedTrackColor = Palette.sheetRaised,
                        uncheckedBorderColor = Palette.sheetBorder,
                        uncheckedThumbColor = Palette.sheetMuted2,
                    ),
                )
            }

            LabSegmentedRow(
                title = "Juno Chorus",
                options = listOf("OFF", "I", "II", "I+II"),
                selected = state.junoChorus,
                tagPrefix = "v090-juno-chorus",
            ) { idx ->
                commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_CHORUS, idx)
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BasicText(
                    "LFO Delay",
                    Modifier.width(96.dp),
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(13f), color = Palette.sheetText),
                )
                Slider(
                    value = state.junoLfoDly.toFloat(),
                    onValueChange = { raw ->
                        val next = raw.roundToInt().coerceIn(0, 127)
                        if (next != ui.v090State.junoLfoDly) {
                            commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_JUNO_LFO_DLY, next)
                        }
                    },
                    valueRange = 0f..127f,
                    modifier = Modifier.weight(1f).testTag("v090-juno-lfo-dly"),
                    colors = sliderColors,
                )
                BasicText(
                    "${state.junoLfoDly}",
                    Modifier.width(42.dp),
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(12f), color = Palette.sheetMuted2, textAlign = TextAlign.End),
                )
            }
        }

        if (!isVaProActive) {
            VaproTriVcoCard(ui = ui, feed = feed)
        }
    }
}

@Composable
private fun VitalisWavetablePanel(
    ui: FaceplateUi,
    feed: PanelFeed,
    state: V090WorkstationState,
) {
    val haptic = LocalHapticFeedback.current
    var editorMode by remember { mutableStateOf(VitalisEditorMode.WAVE_LINES) }
    val slot = ui.vitalisEditSlot.coerceIn(0, 3)
    val frameIdx = ui.vitalisEditFrame.coerceIn(0, 7)
    val sliderColors = SliderDefaults.colors(
        thumbColor = Palette.sheetAccent,
        activeTrackColor = Palette.sheetAccent,
        inactiveTrackColor = Palette.sheetRaised,
    )

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Bank & Target Slot + Frame row
        LabSegmentedRow(
            title = "WT Bank",
            options = listOf("FACT", "USR1", "USR2", "USR3", "USR4"),
            selected = state.vitalisUsrBank,
            tagPrefix = "vitalis-bank",
        ) { bank ->
            commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VITALIS_USR_BANK, bank)
            if (bank in 1..4) ui.vitalisEditSlot = bank - 1
        }

        LabSegmentedRow(
            title = "Edit Target",
            options = listOf("USR1", "USR2", "USR3", "USR4"),
            selected = slot,
            tagPrefix = "vitalis-slot",
        ) { s ->
            ui.vitalisEditSlot = s
            commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VITALIS_USR_BANK, s + 1)
        }

        // Frame selector F1..F8
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                "Frame",
                Modifier.width(52.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            for (f in 0 until 8) {
                val active = frameIdx == f
                Box(
                    Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) Palette.sheetAccent else Palette.sheetRaised)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            ui.vitalisEditFrame = f
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .testTag("vitalis-frame-$f"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "F${f + 1}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10f),
                            color = if (active) Palette.sheetBackground else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        // FM / RM Osc toggle + amount
        LabSegmentedRow(
            title = "FM / RM Osc",
            options = listOf("OFF", "FM", "RM"),
            selected = state.vitalisOscMod,
            tagPrefix = "vitalis-osc-mod",
        ) { mode ->
            commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VITALIS_OSC_MOD, mode)
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                "Osc Mod Amt",
                Modifier.width(96.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            Slider(
                value = state.vitalisOscModAmt.toFloat(),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(0, 127)
                    if (next != ui.v090State.vitalisOscModAmt) {
                        commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VITALIS_OSC_MOD_AMT, next)
                    }
                },
                valueRange = 0f..127f,
                modifier = Modifier.weight(1f).testTag("vitalis-osc-mod-amt"),
                colors = sliderColors,
            )
            BasicText(
                "${state.vitalisOscModAmt}",
                Modifier.width(36.dp),
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(12f), color = Palette.sheetMuted2, textAlign = TextAlign.End),
            )
        }

        // Sub-editor switcher: Wave Lines | Harmonics
        Row(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Palette.sheetRaised)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (m in VitalisEditorMode.entries) {
                val active = editorMode == m
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) Color(0xFF3EE8C8) else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) { editorMode = m }
                        .testTag(m.tag),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        m.label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11f),
                            color = if (active) Color(0xFF0A1014) else Palette.sheetMuted2,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        if (editorMode == VitalisEditorMode.WAVE_LINES) {
            WaveLinesEditorCanvas(
                nodes = ui.vitalisWaveNodes,
                onChanged = { streamVitalisWave(ui, feed, slot, frameIdx) },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (preset in VitalisWavePreset.entries) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Palette.sheetRaised)
                            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val next = VitalisWavetableMath.presetWaveNodes(preset, ui.vitalisWaveNodes.size)
                                for (i in next.indices) ui.vitalisWaveNodes[i] = next[i]
                                streamVitalisWave(ui, feed, slot, frameIdx)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("vitalis-wave-preset-${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            preset.label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10.5f),
                                color = Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            HarmonicBarEditorCanvas(
                harmonics = ui.vitalisHarmonics,
                onChanged = { streamVitalisHarmonics(ui, feed, slot, frameIdx) },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (preset in VitalisWavePreset.entries) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Palette.sheetRaised)
                            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val next = VitalisWavetableMath.presetHarmonics(preset, ui.vitalisHarmonics.size)
                                for (i in next.indices) ui.vitalisHarmonics[i] = next[i]
                                streamVitalisHarmonics(ui, feed, slot, frameIdx)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("vitalis-harm-preset-${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            preset.label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10.5f),
                                color = Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.sheetLine))

        // Audio -> Wavetable section
        BasicText(
            "AUDIO -> WAVETABLE",
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(10.5f),
                letterSpacing = dsp(0.8f),
                color = Color(0xFF3EE8C8),
            ),
        )
        LabSegmentedRow(
            title = "Extract Mode",
            options = listOf("Blend", "Pitch Splice", "Vocode"),
            selected = ui.vitalisAudioMode,
            tagPrefix = "vitalis-audiowt-mode",
        ) { mode ->
            ui.vitalisAudioMode = mode.coerceIn(0, 2)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF3EE8C8))
                .clickable(remember { MutableInteractionSource() }, null) {
                    if (ui.v090State.vitalisUsrBank == 0) {
                        commitV090Config(ui, feed, WorkstationSysEx.V090_CFG_VITALIS_USR_BANK, slot + 1)
                    }
                    feed.sysexToFirmware(WorkstationSysEx.vitalisAudioToWt(slot, ui.vitalisAudioMode, act = 0))
                    feed.toast.show("Audio -> WT captured into USR${slot + 1}", ToastCenter.Tone.NEUTRAL, 1.8)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                .testTag("vitalis-audiowt-trigger")
                .semantics { contentDescription = "Trigger Audio to Wavetable extraction"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "EXTRACT AUDIO -> USR${slot + 1}",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(11.5f),
                    letterSpacing = dsp(0.6f),
                    color = Color(0xFF0A1014),
                ),
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    VitalisDualWarpCard(ui = ui, feed = feed)
}

@Composable
private fun WaveLinesEditorCanvas(
    nodes: MutableList<Float>,
    onChanged: () -> Unit,
) {
    val count = nodes.size.coerceAtLeast(2)
    var lastStreamMs by remember { mutableLongStateOf(0L) }
    val cyan = Color(0xFF3EE8C8)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0B0E14))
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
            .testTag("vitalis-wave-canvas")
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var prevIdx = -1
                    var prevVal = 0f
                    fun applyAt(pos: Offset) {
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val padY = 10f
                        val usableH = (h - 2f * padY).coerceAtLeast(1f)
                        val normX = (pos.x / w).coerceIn(0f, 1f)
                        val idx = (normX * (count - 1)).roundToInt().coerceIn(0, count - 1)
                        val normY = (1f - 2f * ((pos.y - padY) / usableH)).coerceIn(-1f, 1f)
                        if (prevIdx < 0) {
                            nodes[idx] = normY
                        } else {
                            val lo = minOf(prevIdx, idx)
                            val hi = maxOf(prevIdx, idx)
                            if (lo == hi) {
                                nodes[idx] = normY
                            } else {
                                for (k in lo..hi) {
                                    val t = (k - prevIdx).toFloat() / (idx - prevIdx).toFloat()
                                    nodes[k] = (prevVal + (normY - prevVal) * t).coerceIn(-1f, 1f)
                                }
                            }
                        }
                        prevIdx = idx
                        prevVal = normY
                    }
                    applyAt(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        applyAt(c.position)
                        val now = System.currentTimeMillis()
                        if (now - lastStreamMs >= 110L) {
                            lastStreamMs = now
                            onChanged()
                        }
                    }
                    onChanged()
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val padY = 10f
        val midY = h / 2f
        val amp = (h - 2f * padY) / 2f
        // Grid lines
        val gridColor = Color.White.copy(alpha = 0.08f)
        for (g in 1..3) {
            val gx = w * g / 4f
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
        }
        drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.2f)

        val path = Path()
        for (i in 0 until count) {
            val x = w * i.toFloat() / (count - 1).toFloat()
            val y = midY - nodes[i].coerceIn(-1f, 1f) * amp
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, cyan.copy(alpha = 0.28f), style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, cyan, style = Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in 0 until count) {
            val x = w * i.toFloat() / (count - 1).toFloat()
            val y = midY - nodes[i].coerceIn(-1f, 1f) * amp
            drawCircle(Color(0xFF0B0E14), radius = 3.6f, center = Offset(x, y))
            drawCircle(cyan, radius = 2.4f, center = Offset(x, y))
        }
    }
}

@Composable
private fun HarmonicBarEditorCanvas(
    harmonics: MutableList<Int>,
    onChanged: () -> Unit,
) {
    val count = harmonics.size.coerceAtLeast(1)
    var lastStreamMs by remember { mutableLongStateOf(0L) }
    val barColor = Palette.sheetAccent
    val cyan = Color(0xFF3EE8C8)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0B0E14))
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
            .testTag("vitalis-harm-canvas")
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var prevIdx = -1
                    var prevVal = 0
                    fun applyAt(pos: Offset) {
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val normX = (pos.x / w).coerceIn(0f, 0.9999f)
                        val idx = (normX * count).toInt().coerceIn(0, count - 1)
                        val mag = ((1f - (pos.y / h).coerceIn(0f, 1f)) * 127f).roundToInt().coerceIn(0, 127)
                        if (prevIdx < 0) {
                            harmonics[idx] = mag
                        } else {
                            val lo = minOf(prevIdx, idx)
                            val hi = maxOf(prevIdx, idx)
                            if (lo == hi) {
                                harmonics[idx] = mag
                            } else {
                                for (k in lo..hi) {
                                    val t = (k - prevIdx).toFloat() / (idx - prevIdx).toFloat()
                                    harmonics[k] = (prevVal + (mag - prevVal) * t).roundToInt().coerceIn(0, 127)
                                }
                            }
                        }
                        prevIdx = idx
                        prevVal = mag
                    }
                    applyAt(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        applyAt(c.position)
                        val now = System.currentTimeMillis()
                        if (now - lastStreamMs >= 110L) {
                            lastStreamMs = now
                            onChanged()
                        }
                    }
                    onChanged()
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val pad = 6f
        val innerW = (w - 2f * pad).coerceAtLeast(1f)
        val innerH = (h - 2f * pad).coerceAtLeast(1f)
        val step = innerW / count.toFloat()
        val barW = (step * 0.72f).coerceAtLeast(2f)
        // Subtle 25/50/75% guides
        val grid = Color.White.copy(alpha = 0.08f)
        for (q in 1..3) {
            val gy = pad + innerH * q / 4f
            drawLine(grid, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
        }
        for (i in 0 until count) {
            val mag = harmonics[i].coerceIn(0, 127)
            val x = pad + i * step + (step - barW) / 2f
            val bh = (mag / 127f) * innerH
            val y = pad + innerH - bh
            drawRoundRect(
                color = Color.White.copy(alpha = 0.06f),
                topLeft = Offset(x, pad),
                size = Size(barW, innerH),
                cornerRadius = CornerRadius(2f, 2f),
            )
            if (mag > 0) {
                drawRoundRect(
                    color = if (i == 0) cyan else barColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, bh.coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(2f, 2f),
                )
            }
        }
    }
}

@Composable
private fun LabSegmentedRow(
    title: String,
    options: List<String>,
    selected: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            title,
            Modifier.width(90.dp),
            style = TextStyle(
                fontFamily = RfmFonts.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = dsp(12.5f),
                color = Palette.sheetText,
            ),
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
                        .background(if (active) Palette.sheetAccent else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(idx) }
                        .testTag("$tagPrefix-$idx")
                        .semantics { this.selected = active; role = Role.Tab },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label,
                        Modifier.padding(horizontal = 3.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10f),
                            color = if (active) Palette.sheetBackground else Palette.sheetMuted2,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(7f), maxFontSize = dsp(10.5f)),
                    )
                }
            }
        }
    }
}
