// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Lote 4: STUDIO DECK · v4.1.0 — Full-featured 6-tab Deep Sound-Design Workstation Deck.
package com.quixotic7.remotefm1.ui.faceplate.deck

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.faceplate.AudioToMidiPanel
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.ProtectedDisplay
import com.quixotic7.remotefm1.ui.faceplate.SceneMatrixPanel
import com.quixotic7.remotefm1.ui.faceplate.SoundLabAiSeqPanel
import com.quixotic7.remotefm1.ui.faceplate.SurgeXtScenePanel
import com.quixotic7.remotefm1.ui.faceplate.UserDspAndAiPanel
import com.quixotic7.remotefm1.ui.faceplate.VitalisWavetablePanel
import com.quixotic7.remotefm1.ui.faceplate.VoiceAndJunoPanel
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias
import com.quixotic7.remotefm1.ui.faceplate.triggerManualSnapshot
import com.quixotic7.remotefm1.ui.faceplate.triggerQuickRecall
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import kotlinx.coroutines.delay

private fun resolveStartTab(startTab: Int): Pair<StudioDeckTab, StudioDeckFloatingDrawer?> = when (startTab) {
    1 -> StudioDeckTab.SRC_OSC to StudioDeckFloatingDrawer.VITALIS
    2 -> StudioDeckTab.MUTATE_SEQ to StudioDeckFloatingDrawer.SCENES
    3 -> StudioDeckTab.FLT_EQ to null
    4 -> StudioDeckTab.FX_BUS to null
    5 -> StudioDeckTab.MUTATE_SEQ to StudioDeckFloatingDrawer.DSP_AI
    6 -> StudioDeckTab.FX_BUS to null
    7 -> StudioDeckTab.SRC_OSC to StudioDeckFloatingDrawer.SURGE
    8 -> StudioDeckTab.MUTATE_SEQ to StudioDeckFloatingDrawer.AUDIO_MIDI
    9 -> StudioDeckTab.MUTATE_SEQ to StudioDeckFloatingDrawer.AI_SEQ
    else -> StudioDeckTab.SRC_OSC to null
}

/**
 * STUDIO DECK · v5.1.0 — Geometry A Center-LCD Hardware Cockpit.
 * Keeps the interactive 800x600 Unleashed LCD alive at center-stage alongside an invariant SBC/DIY Core Nav bay,
 * symmetrical Wings (Bank A / B1 / B2), full-width 8-encoder Context strip, and lower-half deep sub-panels.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudioDeckScreen(
    feed: PanelFeed,
    ui: FaceplateUi,
    accent: Color = Palette.sheetAccent,
    theme: Theme? = null,
    embeddedInSheet: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
    val haptic = LocalHapticFeedback.current

    val initial = remember(ui.soundLabStartTab) { resolveStartTab(ui.soundLabStartTab) }
    var activeTab by remember { mutableStateOf(initial.first) }
    var openDrawer by remember { mutableStateOf(initial.second) }
    var quickJumpOpen by remember { mutableStateOf(false) }
    var qrSaveMode by remember { mutableStateOf(false) }
    var miniKbdOpen by remember { mutableStateOf(false) }
    var lcdSync by remember { mutableStateOf(true) }
    var encoderBankMode by remember { mutableIntStateOf(0) }

    val resolvedTheme = theme ?: remember { ThemeTokens(ThemeTokens.FALLBACK).presets.first() }
    val deckPalette = remember(resolvedTheme) { DeckThemePalette.fromTheme(resolvedTheme) }

    CompositionLocalProvider(LocalDeckTheme provides deckPalette) {
    val pal = LocalDeckTheme.current

    fun syncFirmwarePageForTab(tab: StudioDeckTab) {
        val btn = when (tab) {
            StudioDeckTab.SRC_OSC -> PanelLabel.EDIT
            StudioDeckTab.FLT_EQ -> PanelLabel.EDIT
            StudioDeckTab.ENV -> PanelLabel.ENV
            StudioDeckTab.MOD_XYZ -> PanelLabel.LFO
            StudioDeckTab.FX_BUS -> PanelLabel.FX
            StudioDeckTab.MUTATE_SEQ -> PanelLabel.SEQ
        }
        feed.button(btn, true)
        feed.button(btn, false)
    }

    LaunchedEffect(Unit) {
        // v5.48: sync live 8-slot telemetry cleanly on mount (and align LCD if lcdSync enabled)
        if (lcdSync) syncFirmwarePageForTab(activeTab)
        feed.sysexToFirmware(WorkstationSysEx.requestTelem(arm = true))
    }

    LaunchedEffect(ui.soundLabStartTab) {
        val next = resolveStartTab(ui.soundLabStartTab)
        activeTab = next.first
        openDrawer = next.second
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
        feed.sysexToFirmware(WorkstationSysEx.presetFxGet())
        feed.sysexToFirmware(WorkstationSysEx.smartMutateGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.arpProGet(trk))
        feed.sysexToFirmware(WorkstationSysEx.faunaV2Get(trk))
        feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
    }

    LaunchedEffect(feed, ui.activePart, ui.dawPlaying, ui.transportPaused) {
        val trk = ui.activePart.coerceIn(0, 7)
        feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
        while (ui.dawPlaying) {
            delay(120L)
            feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
        }
    }

    val trk = ui.activePart.coerceIn(0, 7)
    val trkCount = ui.trackCount.coerceIn(1, 8)
    val engId = ui.liveEngineId ?: ui.v090State.engineId
    val engLabel = frankenLuccaEngineById(engId)?.let { "#${it.id} ${it.name}" } ?: "#$engId"
    val presetLabel = ui.activePresetName.ifBlank { "INIT / LIVE" }
    val v090 = ui.v090State
    val sectionAccent = activeTab.accent

    val activeSpec = when (activeTab) {
        StudioDeckTab.SRC_OSC -> rememberDeckSrcOscTabSpec(
            ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent,
            onOpenDrawer = { openDrawer = it },
            isActiveTab = activeTab == StudioDeckTab.SRC_OSC,
        )
        StudioDeckTab.FLT_EQ -> rememberDeckFilterEqTabSpec(
            ui = ui, feed = feed, accent = StudioDeckTab.FLT_EQ.accent,
            isActiveTab = activeTab == StudioDeckTab.FLT_EQ,
        )
        StudioDeckTab.ENV -> rememberDeckEnvTabSpec(
            ui = ui, feed = feed, accent = StudioDeckTab.ENV.accent,
            isActiveTab = activeTab == StudioDeckTab.ENV,
        )
        StudioDeckTab.MOD_XYZ -> rememberDeckModLfoTabSpec(
            theme = resolvedTheme, ui = ui, feed = feed, accent = StudioDeckTab.MOD_XYZ.accent,
            isActiveTab = activeTab == StudioDeckTab.MOD_XYZ,
        )
        StudioDeckTab.FX_BUS -> rememberDeckFxBusTabSpec(
            ui = ui, feed = feed, accent = StudioDeckTab.FX_BUS.accent,
            isActiveTab = activeTab == StudioDeckTab.FX_BUS,
        )
        StudioDeckTab.MUTATE_SEQ -> rememberDeckMutateSeqMidiTabSpec(
            ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent,
            onOpenDrawer = { openDrawer = it },
            isActiveTab = activeTab == StudioDeckTab.MUTATE_SEQ,
        )
    }

    fun defaultDrawerForContext(): StudioDeckFloatingDrawer = when (activeTab) {
        StudioDeckTab.SRC_OSC -> when (resolveFrankenLuccaEngineAlias(engId)) {
            7 -> StudioDeckFloatingDrawer.TONEWHEEL
            13 -> StudioDeckFloatingDrawer.SLICE_PRO
            17 -> StudioDeckFloatingDrawer.WSEQ
            22 -> StudioDeckFloatingDrawer.VECTOR_ENV
            52 -> StudioDeckFloatingDrawer.VOX_PRO
            55 -> StudioDeckFloatingDrawer.HYPER8
            57 -> StudioDeckFloatingDrawer.SEEDS
            61 -> StudioDeckFloatingDrawer.VITALIS
            62 -> StudioDeckFloatingDrawer.FAUNA_BIOLAB
            53 -> StudioDeckFloatingDrawer.SURGE
            63 -> StudioDeckFloatingDrawer.DSP_AI
            75 -> StudioDeckFloatingDrawer.SUBHARM
            88 -> StudioDeckFloatingDrawer.MODULAR_X
            else -> StudioDeckFloatingDrawer.VOICE_JN80
        }
        StudioDeckTab.MUTATE_SEQ -> StudioDeckFloatingDrawer.LINEAR_MIDI
        else -> StudioDeckFloatingDrawer.PARAM8
    }

    @Composable
    fun DrawerSwitcherBar(drawer: StudioDeckFloatingDrawer?) {
        // v5.33: Group 22 floating drawers into 4 clear categories (SOUND, MOD & FX, SEQ & PLAY, MIX & TOOLS)
        val groups = listOf(
            "SOUND" to listOf(
                StudioDeckFloatingDrawer.VOX_PRO,
                StudioDeckFloatingDrawer.HYPER8,
                StudioDeckFloatingDrawer.SEEDS,
                StudioDeckFloatingDrawer.VITALIS,
                StudioDeckFloatingDrawer.SURGE,
                StudioDeckFloatingDrawer.VOICE_JN80,
                StudioDeckFloatingDrawer.FAUNA_BIOLAB,
                StudioDeckFloatingDrawer.MODULAR_X,
                StudioDeckFloatingDrawer.TONEWHEEL,
                StudioDeckFloatingDrawer.SUBHARM,
                StudioDeckFloatingDrawer.WSEQ,
                StudioDeckFloatingDrawer.SLICE_PRO,
                StudioDeckFloatingDrawer.VECTOR_ENV,
                StudioDeckFloatingDrawer.CORE_PAGES,
                StudioDeckFloatingDrawer.SAMPLE_KEYZONE,
                StudioDeckFloatingDrawer.PARAM8,
            ),
            "MOD & FX" to listOf(
                StudioDeckFloatingDrawer.CROSS_MORPH,
                StudioDeckFloatingDrawer.MICROTONAL,
                StudioDeckFloatingDrawer.MOTION_LANES,
                StudioDeckFloatingDrawer.GENO_DNA,
            ),
            "SEQ & PLAY" to listOf(
                StudioDeckFloatingDrawer.SEQ_STUDIO,
                StudioDeckFloatingDrawer.LINEAR_MIDI,
                StudioDeckFloatingDrawer.MIDI_LIB,
                StudioDeckFloatingDrawer.SCENES,
                StudioDeckFloatingDrawer.AI_SEQ,
            ),
            "MIX & TOOLS" to listOf(
                StudioDeckFloatingDrawer.MIXER_8CH,
                StudioDeckFloatingDrawer.DSP_AI,
                StudioDeckFloatingDrawer.AUDIO_MIDI,
                StudioDeckFloatingDrawer.DSL_SCRIPT,
            ),
        )
        var drawerGroupIdx by remember(drawer) {
            mutableIntStateOf(
                groups.indexOfFirst { (_, list) -> drawer != null && drawer in list }.coerceAtLeast(0),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(pal.bay)
                .border(1.dp, pal.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                groups.forEachIndexed { idx, (label, _) ->
                    DeckMiniBtn(
                        label = label,
                        tag = "drawer-group-$idx",
                        active = drawerGroupIdx == idx,
                        accent = sectionAccent,
                    ) {
                        drawerGroupIdx = idx
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (item in groups[drawerGroupIdx].second) {
                    val selectedItem = drawer == item
                    val itemTag = item.legacyTag ?: item.btnTag
                    DeckMiniBtn(
                        label = item.label,
                        tag = itemTag,
                        active = selectedItem,
                        accent = item.tab.accent,
                        modifier = Modifier.semantics { role = Role.Tab; selected = selectedItem },
                    ) {
                        openDrawer = item
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
            }
        }
    }

    @Composable
    fun FloatingDrawerBody(drawer: StudioDeckFloatingDrawer) {
        when (drawer) {
            StudioDeckFloatingDrawer.VOX_PRO -> VoxPro2DeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.HYPER8 -> Hyper8V2OscDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.SEEDS -> SeedsDeepDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.VITALIS -> VitalisWavetablePanel(ui = ui, feed = feed, state = ui.v090State)
            StudioDeckFloatingDrawer.SURGE -> SurgeXtScenePanel(ui = ui, feed = feed)
            StudioDeckFloatingDrawer.VOICE_JN80 -> VoiceAndJunoPanel(ui = ui, feed = feed, prefs = prefs, state = ui.v090State)
            StudioDeckFloatingDrawer.PARAM8 -> Param8UniversalDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.FAUNA_BIOLAB -> FaunaBioLabDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.MODULAR_X -> ModularXPatchBayCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.TONEWHEEL -> TonewheelDrawbarDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.SUBHARM -> SubharmDivDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.WSEQ -> WseqDeepDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.SLICE_PRO -> SliceProDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.VECTOR_ENV -> VectorEnvDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.CORE_PAGES -> DynamicCorePagesDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.MIXER_8CH -> Mixer8ChDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.MOTION_LANES -> MotionLanesDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.SAMPLE_KEYZONE -> SampleKeyzoneDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.SRC_OSC.accent)
            StudioDeckFloatingDrawer.LINEAR_MIDI -> LinearMidiPlayerCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.SCENES -> SceneMatrixPanel(ui = ui, feed = feed)
            StudioDeckFloatingDrawer.DSP_AI -> UserDspAndAiPanel(ui = ui, feed = feed)
            StudioDeckFloatingDrawer.AUDIO_MIDI -> AudioToMidiPanel(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.AI_SEQ -> SoundLabAiSeqPanel(ui = ui, feed = feed)
            StudioDeckFloatingDrawer.GENO_DNA -> GenoDnaDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.DSL_SCRIPT -> DslScriptDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.CROSS_MORPH -> CrossMorphDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.MICROTONAL -> MicrotonalDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.MIDI_LIB -> MidiLibraryDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.SEQ_STUDIO -> SeqStudioWorkspace(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
            StudioDeckFloatingDrawer.TESSERA -> TesseraDeckCard(ui = ui, feed = feed, accent = StudioDeckTab.MUTATE_SEQ.accent)
        }
    }

    @Composable
    fun SignalChainRibbon(modifier: Modifier = Modifier, scrollable: Boolean = false) {
        Row(
            modifier
                .clip(RoundedCornerShape(8.dp))
                .background(pal.bay)
                .border(1.dp, pal.border, RoundedCornerShape(8.dp))
                .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            StudioDeckTab.entries.forEachIndexed { idx, tab ->
                val active = activeTab == tab
                val tabCol = tab.accent
                Box(
                    Modifier
                        .then(if (scrollable) Modifier.widthIn(min = 74.dp) else Modifier.weight(1f))
                        .height(34.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (active) Brush.verticalGradient(listOf(pal.keycapActiveTop, pal.keycapActiveBot))
                            else Brush.verticalGradient(listOf(pal.keycapTop, pal.keycapBot)),
                        )
                        .border(1.dp, if (active) tabCol.copy(alpha = 0.72f) else Color.Transparent, RoundedCornerShape(5.dp))
                        .drawBehind {
                            drawLine(
                                color = if (active) tabCol else tabCol.copy(alpha = 0.28f),
                                start = Offset(6f, 2.2f),
                                end = Offset((size.width - 6f).coerceAtLeast(6f), 2.2f),
                                strokeWidth = 2.6f,
                                cap = StrokeCap.Round,
                            )
                        }
                        .clickable(remember { MutableInteractionSource() }, null) {
                            activeTab = tab
                            if (lcdSync) syncFirmwarePageForTab(tab)
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 2.dp)
                        .testTag("studio-deck-tab-$idx")
                        .semantics { role = Role.Tab; selected = active },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        tab.shortTitle,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10.5f),
                            letterSpacing = dsp(0.0f),
                            color = if (active) pal.keycapActiveText else pal.keycapText,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (idx < StudioDeckTab.entries.lastIndex) {
                    BasicText(
                        "▸",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(9.5f),
                            color = if (activeTab.ordinal >= idx) pal.textAccent(tab.accent).copy(alpha = 0.78f) else pal.ledOff,
                        ),
                    )
                }
            }
        }
    }

    @Composable
    fun QuickRecallRow(modifier: Modifier = Modifier) {
        Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeckMiniBtn(
                label = "MANUAL",
                tag = "v090-manual",
                active = true,
                accent = sectionAccent,
                modifier = Modifier.semantics { contentDescription = "MANUAL snapshot"; role = Role.Button },
            ) {
                triggerManualSnapshot(feed)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }

            for (slot in 0 until 4) {
                val populated = (v090.quickRecallMask and (1 shl slot)) != 0
                val bg = when {
                    qrSaveMode -> DECK_ACCENT_ENV.copy(alpha = 0.22f)
                    populated -> pal.keycapActiveTop
                    else -> pal.keycapTop
                }
                val brd = when {
                    qrSaveMode -> DECK_ACCENT_ENV.copy(alpha = 0.75f)
                    populated -> sectionAccent.copy(alpha = 0.75f)
                    else -> pal.keycapBorder
                }
                Row(
                    Modifier
                        .width(44.dp)
                        .height(31.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(bg)
                        .border(1.dp, brd, RoundedCornerShape(6.dp))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                val act = if (qrSaveMode) WorkstationSysEx.V090_QR_SAVE else WorkstationSysEx.V090_QR_LOAD
                                triggerQuickRecall(ui, feed, act, slot)
                                if (qrSaveMode) qrSaveMode = false
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            },
                            onLongClick = {
                                triggerQuickRecall(ui, feed, WorkstationSysEx.V090_QR_SAVE, slot)
                                qrSaveMode = false
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                        )
                        .testTag("v090-qr-${slot + 1}")
                        .semantics { contentDescription = "Quick Recall Q${slot + 1}"; role = Role.Button },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (populated) sectionAccent else pal.ledOff),
                    )
                    Spacer(Modifier.width(3.dp))
                    BasicText(
                        "Q${slot + 1}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11f),
                            color = if (populated || qrSaveMode) pal.keycapActiveText else pal.keycapText,
                        ),
                        maxLines = 1,
                    )
                }
            }

            DeckMiniBtn(
                label = if (qrSaveMode) "SAVE*" else "SAVE",
                tag = "v090-qr-save-mode",
                active = qrSaveMode,
                accent = DECK_ACCENT_ENV,
                modifier = Modifier.semantics {
                    contentDescription = "Quick Recall Save mode"
                    selected = qrSaveMode
                    role = Role.Switch
                },
            ) {
                qrSaveMode = !qrSaveMode
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }
    }

    @Composable
    fun TrackBankRow(modifier: Modifier = Modifier) {
        Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (t in 0 until trkCount) {
                val active = trk == t
                val disabled = ui.isTrackDisabled(t)
                DeckMiniBtn(
                    label = "T${t + 1}",
                    tag = "deck-trk-$t",
                    active = active,
                    accent = sectionAccent,
                    modifier = Modifier.width(30.dp).alpha(if (disabled) 0.42f else 1f),
                ) {
                    ui.selectPartAndAutoEnable(t, feed)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .then(if (!embeddedInSheet) Modifier.fillMaxHeight() else Modifier),
    ) {
        val outerMaxWidth = maxWidth
        val wideHeader = outerMaxWidth >= 980.dp
        val deckScrollState = rememberScrollState()
        val drawerScrollState = rememberScrollState()
        LaunchedEffect(activeTab, openDrawer, miniKbdOpen) {
            deckScrollState.scrollTo(0)
        }
        LaunchedEffect(openDrawer, activeTab) {
            drawerScrollState.scrollTo(0)
        }
        val dismissDrawer: () -> Unit = { openDrawer = null }

        Column(
            Modifier
                .fillMaxWidth()
                .then(if (!embeddedInSheet) Modifier.fillMaxHeight() else Modifier),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // ---- Top Signal-Flow Hardware Bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DECK_BAY)
                    .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(Modifier.widthIn(min = 128.dp, max = 188.dp)) {
                    BasicText(
                        "DECK · v${com.quixotic7.remotefm1.BuildConfig.VERSION_NAME}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(12f),
                            letterSpacing = dsp(0.6f),
                            color = pal.textPrimary,
                        ),
                        maxLines = 1,
                    )
                    BasicText(
                        "$engLabel · $presetLabel",
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = dsp(11f),
                            color = pal.textAccent(sectionAccent),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                DeckMiniBtn("◀", "deck-prst-prev", accent = sectionAccent) {
                    ui.resetModWheel(feed)
                    feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(-1))
                    feed.requestTelemRefresh(immediate = true)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                DeckMiniBtn("▶", "deck-prst-next", accent = sectionAccent) {
                    ui.resetModWheel(feed)
                    feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(1))
                    feed.requestTelemRefresh(immediate = true)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }

                DeckMiniScope(feed = feed, ui = ui, accent = sectionAccent)

                if (wideHeader) {
                    SignalChainRibbon(Modifier.weight(1f), scrollable = false)
                } else {
                    Spacer(Modifier.weight(1f))
                }

                DeckMiniBtn("CMP A/B", "deck-cmp-ab", active = false, accent = DECK_ACCENT_ENV) {
                    feed.sysexToFirmware(WorkstationSysEx.smartMutateAbToggle(trk))
                    feed.requestTelemRefresh(immediate = true)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                DeckMiniBtn("UNDO", "deck-undo-btn", active = false, accent = DECK_ACCENT_FLT) {
                    feed.sysexToFirmware(WorkstationSysEx.smartMutateUndo(trk))
                    feed.requestTelemRefresh(immediate = true)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }

                DeckMiniBtn(
                    label = if (lcdSync) "LCD SYNC" else "LCD FREE",
                    tag = "deck-lcd-sync",
                    active = lcdSync,
                    accent = DECK_ACCENT_FX,
                    modifier = Modifier.semantics {
                        contentDescription = "Auto-sync Unleashed LCD page with Deck tab"
                        selected = lcdSync
                        role = Role.Switch
                    },
                ) {
                    lcdSync = !lcdSync
                    if (lcdSync) syncFirmwarePageForTab(activeTab)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }

                if (outerMaxWidth >= 1040.dp) {
                    TrackBankRow()
                }

                DeckMiniBtn(
                    label = "KEYS",
                    tag = "deck-kbd-toggle",
                    active = miniKbdOpen,
                    accent = sectionAccent,
                    modifier = Modifier.semantics {
                        contentDescription = "Toggle audition mini keyboard"
                        selected = miniKbdOpen
                    },
                ) {
                    miniKbdOpen = !miniKbdOpen
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }

                if (onDismiss != null) {
                    DeckMiniBtn("WS", "sound-lab-close", active = true, accent = DECK_ACCENT_SEQ) {
                        onDismiss()
                    }
                }
            }

            // ---- v5.35 Persistent Global Transport + Bar:Beat:Step Bar (all 6 DECK tabs)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DECK_BAY.copy(alpha = 0.88f))
                    .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("deck-global-transport-bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DeckMiniBtn(
                    label = when {
                        ui.dawPlaying -> "PAUSE"
                        ui.transportPaused -> "RESUME"
                        else -> "PLAY"
                    },
                    tag = "deck-tr-play-pause",
                    active = ui.dawPlaying || ui.transportPaused,
                    accent = if (ui.transportPaused) DECK_ACCENT_FLT else DECK_ACCENT_ENV,
                ) {
                    val cmd = when {
                        ui.dawPlaying -> 4 // PAUSE
                        ui.transportPaused -> 5 // RESUME
                        else -> 1 // PLAY
                    }
                    when (cmd) {
                        4 -> { ui.dawPlaying = false; ui.transportPaused = true }
                        5, 1 -> { ui.dawPlaying = true; ui.transportPaused = false }
                    }
                    feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(cmd))
                    feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                DeckMiniBtn("STOP", "deck-tr-stop", active = false, accent = pal.textMuted) {
                    ui.dawPlaying = false
                    ui.transportPaused = false
                    ui.seqPhrasePreviewId = -1
                    feed.sysexToFirmware(WorkstationSysEx.encodeV524Transport(2))
                    feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                val recArmed = ((ui.seqRecMask8 ushr trk) and 1) != 0
                DeckMiniBtn("REC", "deck-tr-rec", active = recArmed, accent = Color(0xFFFF4D6A)) {
                    feed.button(PanelLabel.REC, true)
                    feed.button(PanelLabel.REC, false)
                    feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
                }
                val bar = (ui.seqIdx / 16) + 1
                val beat = ((ui.seqIdx % 16) / 4) + 1
                val stp = (ui.seqIdx % 4) + 1
                BasicText(
                    "${ui.dawBpm} BPM · $bar:$beat:$stp · ST ${ui.seqIdx + 1}/${ui.seqSlen}",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = pal.textPrimary),
                )
                BasicText(
                    if (ui.npuGrooveActive) "NPU GROOVE" else "CPU GROOVE",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = if (ui.npuGrooveActive) DECK_ACCENT_ENV else pal.textMuted),
                )
                Spacer(Modifier.weight(1f))
                DeckMiniBtn(
                    label = "SEQ STUDIO",
                    tag = "deck-open-seq-studio",
                    active = openDrawer == StudioDeckFloatingDrawer.SEQ_STUDIO,
                    accent = DECK_ACCENT_SEQ,
                ) {
                    openDrawer = if (openDrawer == StudioDeckFloatingDrawer.SEQ_STUDIO) null else StudioDeckFloatingDrawer.SEQ_STUDIO
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }

            if (!wideHeader || outerMaxWidth < 1040.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(DECK_BAY.copy(alpha = 0.72f))
                        .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!wideHeader) SignalChainRibbon(Modifier.weight(1f), scrollable = true)
                    TrackBankRow(if (wideHeader) Modifier.weight(1f) else Modifier)
                    DeckMiniBtn(
                        label = if (openDrawer != null) "DRAWERS ✓" else "DRAWERS ↗",
                        tag = "deck-drawers-open",
                        active = openDrawer != null,
                        accent = sectionAccent,
                    ) {
                        openDrawer = if (openDrawer != null) null else defaultDrawerForContext()
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    DeckMiniBtn(
                        label = "JUMP",
                        tag = "deck-quick-jump-btn",
                        active = quickJumpOpen,
                        accent = DECK_ACCENT_FLT,
                    ) {
                        feed.sysexToFirmware(WorkstationSysEx.listVisibleCorePages(trk, 127))
                        quickJumpOpen = true
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    if (embeddedInSheet) QuickRecallRow()
                }
            }

            if (!embeddedInSheet && wideHeader) {
                // ---- GEOMETRY A: UPPER 3-ZONE HARDWARE COCKPIT (Symmetrical Wings + Exact 4:3 Zero-Sidebar Center LCD)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(352.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Left Wing: Fixed Core Nav + Tab Bank A
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DeckFixedCoreNavBay(feed = feed, ui = ui, engName = engLabel, presetLabel = presetLabel)
                        DeckRackModule(
                            title = activeSpec.bankATitle,
                            accent = sectionAccent,
                            ledOn = true,
                            modifier = Modifier.weight(1f),
                            content = activeSpec.bankAContent,
                        )
                    }

                    // Center Stage: Exact 4:3 Full-Bleed Live 800x600 Unleashed LCD (Zero sidebars, zero interior controls)
                    BoxWithConstraints(
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DECK_OLED)
                            .border(1.5.dp, sectionAccent.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
                            .testTag("deck-lcd-live"),
                        contentAlignment = Alignment.Center,
                    ) {
                        val maxW = maxWidth.value.coerceAtLeast(160f)
                        val maxH = maxHeight.value.coerceAtLeast(120f)
                        ProtectedDisplay(
                            feed = feed,
                            theme = resolvedTheme,
                            size = maxW,
                            height = maxH,
                            ui = ui,
                            tone = ui.displayTone,
                            edgeToEdge = true,
                        )
                    }

                    // Right Wing: Tab Bank B1 + Tab Bank B2
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DeckRackModule(
                            title = activeSpec.bankB1Title,
                            accent = sectionAccent,
                            ledOn = activeSpec.bankB1LedOn,
                            headerTrailing = activeSpec.bankB1HeaderTrailing,
                            modifier = Modifier.weight(1f),
                            content = activeSpec.bankB1Content,
                        )
                        DeckRackModule(
                            title = activeSpec.bankB2Title,
                            accent = sectionAccent,
                            ledOn = activeSpec.bankB2LedOn,
                            headerTrailing = activeSpec.bankB2HeaderTrailing,
                            modifier = Modifier.weight(1f),
                            content = activeSpec.bankB2Content,
                        )
                    }
                }

                // ---- EXTERNAL LCD UTILITY & QUICK-RECALL BAR (Moved outside Center LCD bezel)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(DECK_BAY)
                        .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DeckMiniBtn(
                            label = activeSpec.lcdPageLabel,
                            tag = "deck-lcd-badge",
                            active = lcdSync,
                            accent = sectionAccent,
                        ) {
                            syncFirmwarePageForTab(activeTab)
                        }
                        DeckMiniBtn(
                            label = if (openDrawer != null) "DRAWERS ✓" else "DRAWERS ↗",
                            tag = "deck-drawers-open",
                            active = openDrawer != null,
                            accent = sectionAccent,
                        ) {
                            openDrawer = if (openDrawer != null) null else defaultDrawerForContext()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        DeckMiniBtn(
                            label = "JUMP",
                            tag = "deck-quick-jump-btn",
                            active = quickJumpOpen,
                            accent = DECK_ACCENT_FLT,
                        ) {
                            feed.sysexToFirmware(WorkstationSysEx.listVisibleCorePages(trk, 127))
                            quickJumpOpen = true
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        val ctxChips = remember(engId) { QuickJumpCatalog.contextualChipsForEngine(engId) }
                        ctxChips.forEach { chip ->
                            DeckMiniBtn(
                                label = if (chip.kind == QuickJumpKind.INSERT_FX) chip.title.substringAfter(" ") else chip.title.substringBefore(" "),
                                tag = "deck-ctx-${chip.id}",
                                active = false,
                                accent = sectionAccent,
                            ) {
                                when (chip.kind) {
                                    QuickJumpKind.DRAWER -> openDrawer = chip.drawer
                                    QuickJumpKind.DECK_TAB -> chip.deckTab?.let { activeTab = it }
                                    QuickJumpKind.INSERT_FX -> {
                                        activeTab = StudioDeckTab.FX_BUS
                                        feed.sysexToFirmware(WorkstationSysEx.fxRackSetIns(1, trk, chip.fxId, 64, 64, 64, 127))
                                    }
                                    QuickJumpKind.CORE_PAGE -> if (chip.corePageId >= 0) {
                                        feed.sysexToFirmware(WorkstationSysEx.jumpToCorePage(chip.corePageId))
                                    }
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                    }
                    QuickRecallRow()
                    DeckMiniBtn(
                        label = "RST",
                        tag = "deck-lcd-rst",
                        active = false,
                        accent = DECK_ACCENT_SEQ,
                    ) {
                        ui.resetModWheel(feed)
                        feed.sysexToFirmware(WorkstationSysEx.resetPage())
                        feed.requestTelemRefresh(immediate = true)
                    }
                }

                // ---- v5.37 ZERO-SCROLL LOWER HALF: Always-visible 98dp 8-Encoder Context Strip + Sub-Tabbed Body
                if (miniKbdOpen) {
                    DeckMiniKeyboardStrip(feed = feed, ui = ui, accent = sectionAccent, height = 176.dp)
                } else {
                    Box(Modifier.fillMaxWidth().height(98.dp)) {
                        DeckContextEncoderStrip(
                            title = activeSpec.contextTitle,
                            accent = sectionAccent,
                            mode = encoderBankMode,
                            onSelectMode = { encoderBankMode = it },
                            contextKnobs = activeSpec.contextKnobs,
                            ui = ui,
                            feed = feed,
                        )
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(deckScrollState),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        activeSpec.lowerStripContent(this)
                    }
                }
            } else {
                // ---- COMPACT / EMBEDDED SHEET FALLBACK (Stacked Hardware Layout)
                val bodyMod = if (embeddedInSheet) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().weight(1f).verticalScroll(deckScrollState)
                Column(bodyMod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val activeCompactDrawer = openDrawer
                    if (activeCompactDrawer != null) {
                        DrawerSwitcherBar(activeCompactDrawer)
                        FloatingDrawerBody(activeCompactDrawer)
                    } else {
                        DeckRackModule(title = activeSpec.bankATitle, accent = sectionAccent, content = activeSpec.bankAContent)
                        DeckRackModule(
                            title = activeSpec.bankB1Title, accent = sectionAccent,
                            ledOn = activeSpec.bankB1LedOn, headerTrailing = activeSpec.bankB1HeaderTrailing,
                            content = activeSpec.bankB1Content,
                        )
                        DeckRackModule(
                            title = activeSpec.bankB2Title, accent = sectionAccent,
                            ledOn = activeSpec.bankB2LedOn, headerTrailing = activeSpec.bankB2HeaderTrailing,
                            content = activeSpec.bankB2Content,
                        )
                        DeckContextEncoderStrip(
                            title = activeSpec.contextTitle,
                            accent = sectionAccent,
                            mode = encoderBankMode,
                            onSelectMode = { encoderBankMode = it },
                            contextKnobs = activeSpec.contextKnobs,
                            ui = ui,
                            feed = feed,
                        )
                        activeSpec.lowerStripContent(this)
                    }
                }
                if (miniKbdOpen) {
                    DeckMiniKeyboardStrip(feed = feed, ui = ui, accent = sectionAccent, height = 100.dp)
                }
            }
        }

        // ---- FLOATING POPUP DEEP STUDIO DRAWER MODAL (Spacious 90% x 86% Overlay across ALL 6 Tabs)
        val modalDrawer = openDrawer
        if (!embeddedInSheet && wideHeader && modalDrawer != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color(0xB805070B))
                    .clickable(remember { MutableInteractionSource() }, null) { dismissDrawer() },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth(0.90f)
                        .fillMaxHeight(0.86f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(pal.chassis)
                        .border(1.5.dp, sectionAccent.copy(alpha = 0.82f), RoundedCornerShape(14.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {}
                        .testTag("deck-floating-drawer"),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(pal.bay)
                            .border(1.dp, pal.border, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(modalDrawer.tab.accent),
                        )
                        BasicText(
                            "DEEP STUDIO DRAWER · ${modalDrawer.label} · $engLabel",
                            Modifier.weight(1f),
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(12.5f),
                                letterSpacing = dsp(0.75f),
                                color = pal.textAccent(modalDrawer.tab.accent),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        DeckMiniBtn(
                            label = "✕ HARDWARE",
                            tag = "deck-src-back-hw",
                            active = false,
                            accent = DECK_ACCENT_ENV,
                        ) {
                            dismissDrawer()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        DeckMiniBtn(
                            label = "✕ CLOSE",
                            tag = "deck-drawer-close",
                            active = true,
                            accent = DECK_ACCENT_SEQ,
                        ) {
                            dismissDrawer()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(drawerScrollState)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DrawerSwitcherBar(modalDrawer)
                        FloatingDrawerBody(modalDrawer)
                    }
                }
            }
            if (quickJumpOpen) {
                DeckQuickJumpDialog(
                    dynamicCorePages = ui.quickJumpPages,
                    accent = sectionAccent,
                    onDismiss = { quickJumpOpen = false },
                    onSelect = { entry ->
                        when (entry.kind) {
                            QuickJumpKind.CORE_PAGE -> if (entry.corePageId >= 0) {
                                feed.sysexToFirmware(WorkstationSysEx.jumpToCorePage(entry.corePageId))
                            }
                            QuickJumpKind.DECK_TAB -> entry.deckTab?.let { activeTab = it }
                            QuickJumpKind.DRAWER -> openDrawer = entry.drawer
                            QuickJumpKind.INSERT_FX -> {
                                activeTab = StudioDeckTab.FX_BUS
                                feed.sysexToFirmware(WorkstationSysEx.fxRackSetIns(1, trk, entry.fxId, 64, 64, 64, 127))
                            }
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    },
                )
            }
        }
    }
    }
}
