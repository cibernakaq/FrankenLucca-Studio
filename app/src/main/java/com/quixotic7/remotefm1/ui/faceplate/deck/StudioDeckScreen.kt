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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.triggerManualSnapshot
import com.quixotic7.remotefm1.ui.faceplate.triggerQuickRecall
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color

private fun resolveStartTab(startTab: Int): Triple<StudioDeckTab, StudioDeckSrcView, StudioDeckSeqSub> = when (startTab) {
    1 -> Triple(StudioDeckTab.SRC_OSC, StudioDeckSrcView.VITALIS, StudioDeckSeqSub.MUTATE_ARP)
    2 -> Triple(StudioDeckTab.MUTATE_SEQ, StudioDeckSrcView.AUTO, StudioDeckSeqSub.SCENES)
    3 -> Triple(StudioDeckTab.FLT_EQ, StudioDeckSrcView.AUTO, StudioDeckSeqSub.MUTATE_ARP)
    4 -> Triple(StudioDeckTab.FX_BUS, StudioDeckSrcView.AUTO, StudioDeckSeqSub.MUTATE_ARP)
    5 -> Triple(StudioDeckTab.MUTATE_SEQ, StudioDeckSrcView.AUTO, StudioDeckSeqSub.DSP_AI)
    6 -> Triple(StudioDeckTab.FX_BUS, StudioDeckSrcView.AUTO, StudioDeckSeqSub.MUTATE_ARP)
    7 -> Triple(StudioDeckTab.SRC_OSC, StudioDeckSrcView.SURGE, StudioDeckSeqSub.MUTATE_ARP)
    8 -> Triple(StudioDeckTab.MUTATE_SEQ, StudioDeckSrcView.AUTO, StudioDeckSeqSub.AUDIO_MIDI)
    9 -> Triple(StudioDeckTab.MUTATE_SEQ, StudioDeckSrcView.AUTO, StudioDeckSeqSub.AI_SEQ)
    else -> Triple(StudioDeckTab.SRC_OSC, StudioDeckSrcView.AUTO, StudioDeckSeqSub.MUTATE_ARP)
}

/**
 * STUDIO DECK · v4.1.0 — Deep Sound-Design Workstation Deck.
 * Used both inside `SoundLabOverlayDialog` (`onDismiss != null`) and `SoundLabPanel` (`embeddedInSheet = true`).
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
    val activeAccent = theme?.led?.color ?: accent

    val initial = remember(ui.soundLabStartTab) { resolveStartTab(ui.soundLabStartTab) }
    var activeTab by remember { mutableStateOf(initial.first) }
    var srcView by remember { mutableStateOf(initial.second) }
    var seqSub by remember { mutableStateOf(initial.third) }
    var qrSaveMode by remember { mutableStateOf(false) }
    var miniKbdOpen by remember { mutableStateOf(false) }

    LaunchedEffect(ui.soundLabStartTab) {
        val next = resolveStartTab(ui.soundLabStartTab)
        activeTab = next.first
        srcView = next.second
        seqSub = next.third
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
    }

    val trk = ui.activePart.coerceIn(0, 7)
    val trkCount = ui.trackCount.coerceIn(1, 8)
    val engId = ui.liveEngineId ?: ui.v090State.engineId
    val engLabel = frankenLuccaEngineById(engId)?.let { "#${it.id} ${it.name}" } ?: "#$engId"
    val presetLabel = ui.activePresetName.ifBlank { "INIT / LIVE" }
    val v090 = ui.v090State

    Column(
        modifier
            .fillMaxWidth()
            .then(if (!embeddedInSheet) Modifier.fillMaxHeight() else Modifier),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ---- Top Bar Row 1: Title, Live Mini-Scope, Mini-Kbd Toggle, DONE
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    "STUDIO DECK · v4.1.0",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(13.5f),
                        letterSpacing = dsp(0.8f),
                        color = Palette.sheetText,
                    ),
                    maxLines = 1,
                )
                BasicText(
                    "$engLabel · $presetLabel",
                    style = TextStyle(
                        fontFamily = RfmFonts.mono,
                        fontSize = dsp(10.5f),
                        color = DECK_CYAN,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            DeckMiniScope(feed = feed, ui = ui, accent = activeAccent)

            Box(
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (miniKbdOpen) DECK_CYAN else Palette.sheetRaised)
                    .border(1.dp, if (miniKbdOpen) DECK_CYAN else Palette.sheetBorder, RoundedCornerShape(8.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        miniKbdOpen = !miniKbdOpen
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .padding(horizontal = 9.dp)
                    .testTag("deck-kbd-toggle")
                    .semantics { contentDescription = "Toggle audition mini keyboard"; selected = miniKbdOpen },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "KEYS",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(9.5f),
                        color = if (miniKbdOpen) Color(0xFF0A1014) else Palette.sheetText,
                    ),
                    maxLines = 1,
                )
            }

            if (onDismiss != null) {
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(50))
                        .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                        .padding(horizontal = 12.dp)
                        .testTag("sound-lab-close"),
                    contentAlignment = Alignment.Center,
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
        }

        // ---- Top Bar Row 2: T1..T8 Switcher + Preset Steppers (< / >)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (t in 0 until trkCount) {
                    val active = trk == t
                    val disabled = ui.isTrackDisabled(t)
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) activeAccent else Palette.sheetRaised)
                            .border(1.dp, if (active) activeAccent else Palette.sheetBorder, RoundedCornerShape(7.dp))
                            .alpha(if (disabled) 0.45f else 1f)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.optimisticPartSelect(t)
                                feed.sysexToFirmware(WorkstationSysEx.partSelect(t))
                                feed.requestTelemRefresh(immediate = true)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("deck-trk-$t"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "T${t + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(9.5f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            DeckMiniBtn("◀", "deck-prst-prev") {
                ui.resetModWheel(feed)
                feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(-1))
                feed.requestTelemRefresh(immediate = true)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            DeckMiniBtn("▶", "deck-prst-next") {
                ui.resetModWheel(feed)
                feed.sysexToFirmware(WorkstationSysEx.presetStepInEngine(1))
                feed.requestTelemRefresh(immediate = true)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }

        // ---- Top Bar Row 3: MANUAL + Q1..Q4 Quick Recall + SAVE
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetAccent)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        triggerManualSnapshot(feed)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("v090-manual")
                    .semantics { contentDescription = "MANUAL snapshot"; role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "MANUAL",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(10.5f),
                        color = Palette.sheetBackground,
                    ),
                    maxLines = 1,
                )
            }

            for (slot in 0 until 4) {
                val populated = (v090.quickRecallMask and (1 shl slot)) != 0
                val bg = when {
                    qrSaveMode -> Palette.orange.copy(alpha = 0.24f)
                    populated -> Palette.sheetRaised
                    else -> Color.White.copy(alpha = 0.04f)
                }
                val brd = when {
                    qrSaveMode -> Palette.orange.copy(alpha = 0.72f)
                    populated -> activeAccent.copy(alpha = 0.72f)
                    else -> Palette.sheetBorder
                }
                Row(
                    Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .border(1.dp, brd, RoundedCornerShape(8.dp))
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
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (populated) activeAccent else Palette.sheetDim),
                    )
                    Spacer(Modifier.width(4.dp))
                    BasicText(
                        "Q${slot + 1}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10.5f),
                            color = if (populated || qrSaveMode) Palette.sheetText else Palette.sheetMuted2,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Box(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (qrSaveMode) Palette.orange else Palette.sheetRaised)
                    .border(1.dp, if (qrSaveMode) Palette.orange else Palette.sheetBorder, RoundedCornerShape(50))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        qrSaveMode = !qrSaveMode
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .padding(horizontal = 10.dp)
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
                        fontSize = dsp(9.5f),
                        color = if (qrSaveMode) Palette.sheetBackground else Palette.sheetText,
                    ),
                    maxLines = 1,
                )
            }
        }

        // ---- 6 Signal-Flow Tabs (`studio-deck-tab-0..5`)
        Row(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StudioDeckTab.entries.forEachIndexed { idx, tab ->
                val active = activeTab == tab
                Box(
                    Modifier
                        .widthIn(min = 84.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) Palette.sheetAccent else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            activeTab = tab
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("studio-deck-tab-$idx")
                        .semantics { role = Role.Tab; selected = active },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        tab.title,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (active) Palette.sheetBackground else Palette.sheetMuted2,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        // ---- Active Tab Content
        val deckScrollState = rememberScrollState()
        LaunchedEffect(activeTab) {
            deckScrollState.scrollTo(0)
        }
        val bodyMod = if (embeddedInSheet) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(deckScrollState)
        }
        Column(
            modifier = bodyMod,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeTab) {
                StudioDeckTab.SRC_OSC -> DeckSrcOscTab(
                    ui = ui,
                    feed = feed,
                    prefs = prefs,
                    accent = activeAccent,
                    srcView = srcView,
                    onSelectSrcView = { srcView = it },
                )
                StudioDeckTab.FLT_EQ -> DeckFilterEqTab(ui = ui, feed = feed, accent = activeAccent)
                StudioDeckTab.ENV -> DeckEnvTab(ui = ui, feed = feed, accent = activeAccent)
                StudioDeckTab.MOD_XYZ -> {
                    val resolvedTheme = theme ?: remember {
                        com.quixotic7.remotefm1.ui.theme.ThemeTokens(
                            com.quixotic7.remotefm1.ui.theme.ThemeTokens.FALLBACK
                        ).presets.first()
                    }
                    DeckModLfoTab(
                        theme = resolvedTheme,
                        ui = ui,
                        feed = feed,
                        accent = activeAccent,
                    )
                }
                StudioDeckTab.FX_BUS -> DeckFxBusTab(ui = ui, feed = feed, accent = activeAccent)
                StudioDeckTab.MUTATE_SEQ -> DeckMutateSeqMidiTab(
                    ui = ui,
                    feed = feed,
                    accent = activeAccent,
                    seqSub = seqSub,
                    onSelectSeqSub = { seqSub = it },
                )
            }
        }

        // ---- Audition Mini-Keyboard Strip (when toggled open)
        if (miniKbdOpen) {
            DeckMiniKeyboardStrip(feed = feed, ui = ui, accent = activeAccent)
        }
    }
}
