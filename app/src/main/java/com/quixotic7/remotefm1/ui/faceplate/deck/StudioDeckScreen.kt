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
 * STUDIO DECK · v5.0.0 — Obsidian Hardware Cockpit Workstation Deck.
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
    val sectionAccent = activeTab.accent

    @Composable
    fun SignalChainRibbon(modifier: Modifier = Modifier, scrollable: Boolean = false) {
        Row(
            modifier
                .clip(RoundedCornerShape(8.dp))
                .background(DECK_OLED)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            StudioDeckTab.entries.forEachIndexed { idx, tab ->
                val active = activeTab == tab
                val tabCol = tab.accent
                Box(
                    Modifier
                        .then(if (scrollable) Modifier.widthIn(min = 68.dp) else Modifier.weight(1f))
                        .height(30.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (active) Brush.verticalGradient(listOf(Color(0xFF212937), Color(0xFF141A24)))
                            else Brush.verticalGradient(listOf(Color(0xFF12161E), Color(0xFF0E1218))),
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
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 4.dp)
                        .testTag("studio-deck-tab-$idx")
                        .semantics { role = Role.Tab; selected = active },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        tab.shortTitle,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9f),
                            letterSpacing = dsp(0.3f),
                            color = if (active) Color(0xFFF8FAFC) else Palette.sheetMuted,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
                if (idx < StudioDeckTab.entries.lastIndex) {
                    BasicText(
                        "▸",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(9f),
                            color = if (activeTab.ordinal >= idx) tab.accent.copy(alpha = 0.75f) else Color(0xFF334155),
                        ),
                    )
                }
            }
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .then(if (!embeddedInSheet) Modifier.fillMaxHeight() else Modifier),
    ) {
        val wideHeader = maxWidth >= 760.dp

        Column(
            Modifier
                .fillMaxWidth()
                .then(if (!embeddedInSheet) Modifier.fillMaxHeight() else Modifier),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // ---- Compact Console Strip 1: Identity + Scope + Signal-Chain Ribbon (wide) + Keys + Close
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DECK_BAY)
                    .border(1.dp, DECK_BORDER, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.widthIn(min = 132.dp, max = if (wideHeader) 220.dp else 260.dp)) {
                    BasicText(
                        "STUDIO DECK · v${com.quixotic7.remotefm1.BuildConfig.VERSION_NAME}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10.5f),
                            letterSpacing = dsp(0.8f),
                            color = Color(0xFFE2E8F0),
                        ),
                        maxLines = 1,
                    )
                    BasicText(
                        "$engLabel · $presetLabel",
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = dsp(9.5f),
                            color = sectionAccent,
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
                    DeckMiniBtn("DONE", "sound-lab-close", active = true, accent = sectionAccent) {
                        onDismiss()
                    }
                }
            }

            if (!wideHeader) {
                SignalChainRibbon(Modifier.fillMaxWidth(), scrollable = true)
            }

            // ---- Compact Console Strip 2: T1..T8 Illuminated Key Bank + Compact MANUAL / Q1..Q4 / SAVE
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
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                            modifier = Modifier.width(34.dp).alpha(if (disabled) 0.40f else 1f),
                        ) {
                            ui.selectPartAndAutoEnable(t, feed)
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                }

                Row(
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
                            qrSaveMode -> DECK_ACCENT_ENV.copy(alpha = 0.20f)
                            populated -> Color(0xFF1B2330)
                            else -> DECK_OLED
                        }
                        val brd = when {
                            qrSaveMode -> DECK_ACCENT_ENV.copy(alpha = 0.75f)
                            populated -> sectionAccent.copy(alpha = 0.75f)
                            else -> DECK_BORDER
                        }
                        Row(
                            Modifier
                                .width(46.dp)
                                .height(28.dp)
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
                                    .background(if (populated) sectionAccent else Color(0xFF2B3442)),
                            )
                            Spacer(Modifier.width(3.dp))
                            BasicText(
                                "Q${slot + 1}",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(9.5f),
                                    color = if (populated || qrSaveMode) Color(0xFFF1F5F9) else Palette.sheetMuted,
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

            // ---- Active Tab Content (subtle section accent per stage)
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (activeTab) {
                    StudioDeckTab.SRC_OSC -> DeckSrcOscTab(
                        ui = ui,
                        feed = feed,
                        prefs = prefs,
                        accent = StudioDeckTab.SRC_OSC.accent,
                        srcView = srcView,
                        onSelectSrcView = { srcView = it },
                        isActiveTab = activeTab == StudioDeckTab.SRC_OSC,
                    )
                    StudioDeckTab.FLT_EQ -> DeckFilterEqTab(
                        ui = ui,
                        feed = feed,
                        accent = StudioDeckTab.FLT_EQ.accent,
                        isActiveTab = activeTab == StudioDeckTab.FLT_EQ,
                    )
                    StudioDeckTab.ENV -> DeckEnvTab(
                        ui = ui,
                        feed = feed,
                        accent = StudioDeckTab.ENV.accent,
                        isActiveTab = activeTab == StudioDeckTab.ENV,
                    )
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
                            accent = StudioDeckTab.MOD_XYZ.accent,
                            isActiveTab = activeTab == StudioDeckTab.MOD_XYZ,
                        )
                    }
                    StudioDeckTab.FX_BUS -> DeckFxBusTab(
                        ui = ui,
                        feed = feed,
                        accent = StudioDeckTab.FX_BUS.accent,
                        isActiveTab = activeTab == StudioDeckTab.FX_BUS,
                    )
                    StudioDeckTab.MUTATE_SEQ -> DeckMutateSeqMidiTab(
                        ui = ui,
                        feed = feed,
                        accent = StudioDeckTab.MUTATE_SEQ.accent,
                        seqSub = seqSub,
                        onSelectSeqSub = { seqSub = it },
                        isActiveTab = activeTab == StudioDeckTab.MUTATE_SEQ,
                    )
                }
            }

            // ---- Audition Mini-Keyboard Strip (when toggled open)
            if (miniKbdOpen) {
                DeckMiniKeyboardStrip(feed = feed, ui = ui, accent = sectionAccent)
            }
        }
    }
}
