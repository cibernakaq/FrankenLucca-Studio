// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// T2-C: Contextual Per-Step & Per-Note P-Lock Modal (`ED_TRACK_STEP` 0x1E + `ED_CRV op 87 ns=1` NOTE LOCK v2).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSysExReply
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.roundToInt

/** Per-step sequencer P-Lock state (`ED_TRACK_STEP` 0x1E). */
data class StepPLockUiState(
    val stepIndex: Int = 0,
    val note: Int = 60,
    val notes: List<Int> = listOf(60, 0, 0, 0),
    val vel: Int = 100,
    val time: Int = 0, // 0 = NOTE, 1 = TIE, 2 = REST
    val accent: Boolean = false,
    val slide: Boolean = false,
    val ratchet: Int = 1, // 1..8
    val probability: Int = 100, // 0..100
    val nudge: Int = 0, // -8..+7
    val noteCount: Int = 1,
    val hitMask: Int = 0,
    val accMask: Int = 0,
    val cond: Int = 0,
    val gateOvr: Int = 0, // 0 = inherit P_SGATE, 1..126 = %, 127 = TIE
    val synced: Boolean = false,
) {
    val flagsByte: Int
        get() = (if (accent) 1 else 0) or (if (slide) 2 else 0)
}

/** Per-note variation state (`NOTE LOCK v2` via `ED_CRV op 87 ns=1`). */
data class NlockVarUiState(
    val varIndex: Int = 0, // 0..15 (VAR 1..16)
    val active: Boolean = false,
    val cutOff: Int = 0, // -64..+63
    val resOff: Int = 0, // -64..+63
    val panOff: Int = 0, // -64..+63
    val tuneSt: Int = 0, // -24..+24
    val eMask: Int = 0, // bit 0..3 for E1..E4
    val eValues: List<Int> = List(8) { 0 }, // -8192..+8191
    val routeTrk: Int = 127, // 127 = SELF, 0..3 = T1..T4
    val dualSubEng: Int = 127,
    val synced: Boolean = false,
)

/** Sends `ED_TRACK_STEP` (`0x1E`) update for [state] on [trk]. */
fun commitStepPLock(
    trk: Int,
    state: StepPLockUiState,
    sendSysEx: (ByteArray) -> Boolean,
): ByteArray {
    val count = if (state.time == 2) 0 else state.noteCount.coerceIn(1, 4)
    val safeNotes = List(4) { i ->
        when {
            i == 0 -> state.note.coerceIn(0, 127)
            i < count -> state.notes.getOrElse(i) { 0 }.coerceIn(0, 127)
            else -> 0
        }
    }
    val frame = if (state.stepIndex >= 64) {
        WorkstationSysEx.seqStep10Set(
            trk = trk.coerceIn(0, 7),
            stepIdx = state.stepIndex.coerceIn(0, 1023),
            time = state.time.coerceIn(0, 2),
            noteCount = count,
            notes = safeNotes,
            hitMask = state.hitMask,
            accMask = state.accMask,
            flags = state.flagsByte,
            vel = state.vel.coerceIn(1, 127),
            chance = if (state.cond > 0) 101 + state.cond else state.probability.coerceIn(0, 100),
            ratchet = state.ratchet.coerceIn(1, 8),
            nudge64 = state.nudge.coerceIn(-64, 63),
        )
    } else {
        PresetCatalog.buildTrackStepSetFrame(
            trk = trk.coerceIn(0, 7),
            stepIndex = state.stepIndex.coerceIn(0, 63),
            noteCount = count,
            notes = safeNotes,
            time = state.time.coerceIn(0, 2),
            flags = state.flagsByte,
            vel = state.vel.coerceIn(1, 127),
            hitMask = state.hitMask,
            accMask = state.accMask,
            chance = state.probability.coerceIn(0, 100),
            ratchet = state.ratchet.coerceIn(1, 8),
            nudge = state.nudge.coerceIn(-8, 7),
            cond = state.cond.coerceIn(0, 17),
        )
    }
    sendSysEx(frame)
    if (state.gateOvr > 0) {
        sendSysEx(WorkstationSysEx.seqProV555StepGate(trk, state.stepIndex, state.gateOvr))
    }
    return frame
}

/** Sends `ED_CRV op 87 ns=1 sub=1` variation update (+ optional `sub=2` note bind) on [trk]. */
fun commitNlockVariation(
    trk: Int,
    v: NlockVarUiState,
    bindNote: Int?,
    sendSysEx: (ByteArray) -> Boolean,
): List<ByteArray> {
    val t = trk.coerceIn(0, 7)
    val vi = v.varIndex.coerceIn(0, 15)
    val setFrame = PresetCatalog.buildOp87NlockSetVarFrame(
        trk = t,
        varIndex = vi,
        active = v.active,
        eMask = v.eMask and 0xFF,
        eValues = v.eValues,
        envMask = 0,
        envValues = emptyList(),
        cutOff = v.cutOff,
        resOff = v.resOff,
        panOff = v.panOff,
        tuneSt = v.tuneSt,
        routeTrk = v.routeTrk,
        dualSubEng = v.dualSubEng,
        label = "VAR%02d".format(vi + 1),
    )
    sendSysEx(setFrame)
    val frames = mutableListOf(setFrame)
    if (bindNote != null) {
        val bindFrame = PresetCatalog.buildOp87NlockBindNoteFrame(
            trk = t,
            loNote = bindNote.coerceIn(0, 127),
            hiNote = bindNote.coerceIn(0, 127),
            varId = if (v.active) vi + 1 else 0,
        )
        sendSysEx(bindFrame)
        frames.add(bindFrame)
    }
    return frames
}

/** Clears step P-Lock modifiers and unbinds/clears the active `NOTE LOCK v2` variation. */
fun clearStepAndNoteLock(
    trk: Int,
    stepState: StepPLockUiState,
    varIndex: Int,
    sendSysEx: (ByteArray) -> Boolean,
): StepPLockUiState {
    val t = trk.coerceIn(0, 7)
    val vi = varIndex.coerceIn(0, 15)
    val cleared = stepState.copy(
        vel = 100,
        time = 0,
        accent = false,
        slide = false,
        ratchet = 1,
        probability = 100,
        nudge = 0,
    )
    commitStepPLock(t, cleared, sendSysEx)
    sendSysEx(PresetCatalog.buildOp87NlockBindNoteFrame(t, stepState.note, stepState.note, varId = 0))
    sendSysEx(PresetCatalog.buildOp87NlockClearFrame(t, mode = 1, varIndex = vi))
    return cleared
}

/**
 * Contextual Per-Step & Per-Note (`NOTE LOCK v2`) P-Lock Editor modal anchored cleanly over the faceplate.
 * Opened on long-press of any step `1..16` (pages `PG 1..4`) in [StepStrip16View].
 */
@Composable
fun StepPLockOverlay(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    initialStepIndex: Int,
    onStepIndexChanged: (Int) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val cyan = Color(0xFF3EE8C8)
    val accent = theme.led.color
    val trk = ui.activePart.coerceIn(0, 7)

    var stepIndex by remember(initialStepIndex) { mutableIntStateOf(initialStepIndex.coerceIn(0, 1023)) }
    var stepState by remember { mutableStateOf(StepPLockUiState(stepIndex = stepIndex)) }
    var selectedVar by remember { mutableIntStateOf(0) }
    var varState by remember { mutableStateOf(NlockVarUiState(varIndex = 0)) }
    var bindToStepNote by remember { mutableStateOf(true) }
    var activeVarMask by remember { mutableIntStateOf(0) }

    fun queryStepAndVar(sIdx: Int, vIdx: Int) {
        feed.sysexToFirmware(PresetCatalog.buildTrackStepQueryFrame(trk, sIdx))
        feed.sysexToFirmware(PresetCatalog.buildOp87NlockSummaryFrame(trk))
        feed.sysexToFirmware(PresetCatalog.buildOp87NlockQueryVarFrame(trk, vIdx))
    }

    LaunchedEffect(trk, stepIndex, selectedVar) {
        queryStepAndVar(stepIndex, selectedVar)
    }

    DisposableEffect(trk) {
        val prev = feed.telemPoller.onPresetReply
        feed.telemPoller.onPresetReply = { reply ->
            prev?.invoke(reply)
            when (reply) {
                is PresetSysExReply.StepStateReply -> {
                    if (reply.trk == trk && reply.stepIndex == stepIndex) {
                        val firstNote = reply.notes.firstOrNull()?.takeIf { it in 0..127 } ?: 60
                        stepState = StepPLockUiState(
                            stepIndex = reply.stepIndex,
                            note = if (reply.noteCount > 0) firstNote else stepState.note,
                            notes = List(4) { i -> if (i < reply.noteCount) reply.notes.getOrElse(i) { 0 }.coerceIn(0, 127) else 0 },
                            vel = reply.vel.coerceIn(1, 127),
                            time = reply.time.coerceIn(0, 2),
                            accent = (reply.flags and 1) != 0,
                            slide = (reply.flags and 2) != 0,
                            ratchet = reply.ratchet.coerceIn(1, 8),
                            probability = reply.chance.coerceIn(0, 100),
                            nudge = reply.nudge.coerceIn(-8, 7),
                            noteCount = reply.noteCount,
                            hitMask = reply.hitMask,
                            accMask = reply.accMask,
                            cond = reply.cond,
                            synced = true,
                        )
                    }
                }
                is PresetSysExReply.Op87NlockSummary -> {
                    if (reply.trk == trk) {
                        activeVarMask = reply.actMask
                    }
                }
                is PresetSysExReply.Op87NlockVarState -> {
                    if (reply.trk == trk && reply.varIndex == selectedVar) {
                        varState = NlockVarUiState(
                            varIndex = reply.varIndex,
                            active = reply.active,
                            cutOff = reply.cutOff.coerceIn(-64, 63),
                            resOff = reply.resOff.coerceIn(-64, 63),
                            panOff = reply.panOff.coerceIn(-64, 63),
                            tuneSt = reply.tuneSt.coerceIn(-24, 24),
                            eMask = reply.eMask,
                            eValues = reply.eValues,
                            routeTrk = reply.routeTrk,
                            dualSubEng = reply.dualSubEng,
                            synced = true,
                        )
                    }
                }
                else -> Unit
            }
        }
        onDispose {
            if (feed.telemPoller.onPresetReply !== prev) {
                feed.telemPoller.onPresetReply = prev
            }
        }
    }

    fun updateStep(next: StepPLockUiState) {
        stepState = next
        commitStepPLock(trk, next) { feed.sysexToFirmware(it) }
        feed.requestTelemRefresh()
    }

    fun updateVar(next: NlockVarUiState, sendBind: Boolean = bindToStepNote) {
        val activated = next.copy(active = true)
        varState = activated
        activeVarMask = activeVarMask or (1 shl activated.varIndex)
        commitNlockVariation(
            trk = trk,
            v = activated,
            bindNote = if (sendBind) stepState.note else null,
        ) { feed.sysexToFirmware(it) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.74f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
                .padding(12.dp)
                .testTag("step-plock-overlay"),
            contentAlignment = Alignment.Center,
        ) {
            val wide = maxWidth >= 680.dp
            Column(
                Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxWidth()
                    .heightIn(max = minOf(maxHeight, 740.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Palette.sheetBackground)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(18.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // ---- Header
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            "STEP ${stepIndex + 1} / 1024 · PG ${(stepIndex / 16) + 1} · T${trk + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(13.5f),
                                letterSpacing = dsp(0.6f),
                                color = Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                        BasicText(
                            "Per-Step Sequencer P-Lock & NOTE LOCK v2 (ED_CRV op 87 ns=1)",
                            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetMuted2),
                            maxLines = 1,
                        )
                    }

                    PLockPill("◀", "plock-step-prev", Palette.sheetRaised, Palette.sheetText) {
                        val prevIdx = (stepIndex + 1023) % 1024
                        stepIndex = prevIdx
                        stepState = stepState.copy(stepIndex = prevIdx, synced = false)
                        onStepIndexChanged(prevIdx)
                    }
                    PLockPill("▶", "plock-step-next", Palette.sheetRaised, Palette.sheetText) {
                        val nextIdx = (stepIndex + 1) % 1024
                        stepIndex = nextIdx
                        stepState = stepState.copy(stepIndex = nextIdx, synced = false)
                        onStepIndexChanged(nextIdx)
                    }
                    PLockPill(
                        "CLR LOCK",
                        "plock-clear",
                        Palette.recGlyph.copy(alpha = 0.20f),
                        Palette.recGlyph,
                        border = Palette.recGlyph.copy(alpha = 0.55f),
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        stepState = clearStepAndNoteLock(trk, stepState, selectedVar) { feed.sysexToFirmware(it) }
                        varState = NlockVarUiState(varIndex = selectedVar, active = false)
                        activeVarMask = activeVarMask and (1 shl selectedVar).inv()
                        feed.toast.show("Cleared Step ${stepIndex + 1} & VAR ${selectedVar + 1}", ToastCenter.Tone.NEUTRAL, 1.6)
                    }
                    PLockPill("CLOSE", "plock-close", Color.White.copy(alpha = 0.12f), Palette.sheetText) {
                        onDismiss()
                    }
                }

                // ---- Scrollable Body (2 columns on tablet, 1 column on phone)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (wide) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.weight(1f)) {
                                StepParamsCard(
                                    stepState = stepState,
                                    accent = accent,
                                    onUpdate = ::updateStep,
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                NoteLockV2Card(
                                    trk = trk,
                                    trackCount = ui.trackCount.coerceIn(1, 8),
                                    stepNote = stepState.note,
                                    selectedVar = selectedVar,
                                    activeVarMask = activeVarMask,
                                    varState = varState,
                                    bindToStepNote = bindToStepNote,
                                    cyan = cyan,
                                    accent = accent,
                                    onSelectVar = { vi ->
                                        selectedVar = vi
                                        varState = varState.copy(varIndex = vi, synced = false)
                                    },
                                    onToggleBind = { on ->
                                        bindToStepNote = on
                                        feed.sysexToFirmware(
                                            PresetCatalog.buildOp87NlockBindNoteFrame(
                                                trk = trk,
                                                loNote = stepState.note,
                                                hiNote = stepState.note,
                                                varId = if (on) selectedVar + 1 else 0,
                                            )
                                        )
                                    },
                                    onUpdateVar = { next -> updateVar(next) },
                                    onSetRoute = { rTrk ->
                                        val next = varState.copy(routeTrk = rTrk, active = true)
                                        varState = next
                                        activeVarMask = activeVarMask or (1 shl selectedVar)
                                        feed.sysexToFirmware(
                                            PresetCatalog.buildOp87NlockSetRouteFrame(trk, selectedVar, rTrk)
                                        )
                                    },
                                )
                            }
                        }
                    } else {
                        StepParamsCard(
                            stepState = stepState,
                            accent = accent,
                            onUpdate = ::updateStep,
                        )
                        NoteLockV2Card(
                            trk = trk,
                            trackCount = ui.trackCount.coerceIn(1, 8),
                            stepNote = stepState.note,
                            selectedVar = selectedVar,
                            activeVarMask = activeVarMask,
                            varState = varState,
                            bindToStepNote = bindToStepNote,
                            cyan = cyan,
                            accent = accent,
                            onSelectVar = { vi ->
                                selectedVar = vi
                                varState = varState.copy(varIndex = vi, synced = false)
                            },
                            onToggleBind = { on ->
                                bindToStepNote = on
                                feed.sysexToFirmware(
                                    PresetCatalog.buildOp87NlockBindNoteFrame(
                                        trk = trk,
                                        loNote = stepState.note,
                                        hiNote = stepState.note,
                                        varId = if (on) selectedVar + 1 else 0,
                                    )
                                )
                            },
                            onUpdateVar = { next -> updateVar(next) },
                            onSetRoute = { rTrk ->
                                val next = varState.copy(routeTrk = rTrk, active = true)
                                varState = next
                                activeVarMask = activeVarMask or (1 shl selectedVar)
                                feed.sysexToFirmware(
                                    PresetCatalog.buildOp87NlockSetRouteFrame(trk, selectedVar, rTrk)
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepParamsCard(
    stepState: StepPLockUiState,
    accent: Color,
    onUpdate: (StepPLockUiState) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            "STEP P-LOCK PARAMETERS",
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), letterSpacing = dsp(0.7f), color = accent),
        )

        // Note / Pitch
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            BasicText(
                "Note",
                Modifier.width(56.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            PLockPill("-OCT", "plock-note-oct-dn", Palette.sheetRaised, Palette.sheetText) {
                val n0 = (stepState.note - 12).coerceIn(0, 127)
                onUpdate(stepState.copy(note = n0, notes = stepState.notes.toMutableList().also { it[0] = n0 }, time = 0))
            }
            PLockPill("-1", "plock-note-dn", Palette.sheetRaised, Palette.sheetText) {
                val n0 = (stepState.note - 1).coerceIn(0, 127)
                onUpdate(stepState.copy(note = n0, notes = stepState.notes.toMutableList().also { it[0] = n0 }, time = 0))
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetRaised)
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val chordTag = if (stepState.noteCount > 1) " +${stepState.noteCount - 1}v" else ""
                BasicText(
                    "${MidiNoteUtil.noteName(stepState.note)} (${stepState.note})$chordTag",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = accent),
                    maxLines = 1,
                )
            }
            PLockPill("+1", "plock-note-up", Palette.sheetRaised, Palette.sheetText) {
                val n0 = (stepState.note + 1).coerceIn(0, 127)
                onUpdate(stepState.copy(note = n0, notes = stepState.notes.toMutableList().also { it[0] = n0 }, time = 0))
            }
            PLockPill("+OCT", "plock-note-oct-up", Palette.sheetRaised, Palette.sheetText) {
                val n0 = (stepState.note + 12).coerceIn(0, 127)
                onUpdate(stepState.copy(note = n0, notes = stepState.notes.toMutableList().also { it[0] = n0 }, time = 0))
            }
        }

        // Gate / Tie + Accent + Slide
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            BasicText(
                "Gate",
                Modifier.width(56.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            for ((idx, lbl) in listOf(0 to "NOTE", 1 to "TIE", 2 to "REST")) {
                val active = stepState.time == idx
                PLockPill(
                    lbl,
                    "plock-gate-$idx",
                    if (active) accent else Palette.sheetRaised,
                    if (active) Palette.sheetBackground else Palette.sheetText,
                    border = if (active) accent else Palette.sheetBorder,
                ) {
                    onUpdate(stepState.copy(time = idx))
                }
            }
            Spacer(Modifier.weight(1f))
            PLockPill(
                "ACC",
                "plock-accent",
                if (stepState.accent) Palette.orange else Palette.sheetRaised,
                if (stepState.accent) Palette.sheetBackground else Palette.sheetMuted2,
            ) {
                onUpdate(stepState.copy(accent = !stepState.accent))
            }
            PLockPill(
                "SLD",
                "plock-slide",
                if (stepState.slide) Palette.orange else Palette.sheetRaised,
                if (stepState.slide) Palette.sheetBackground else Palette.sheetMuted2,
            ) {
                onUpdate(stepState.copy(slide = !stepState.slide))
            }
        }

        // Ratchet 1x..8x + Trig Condition selector
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                "Ratchet",
                Modifier.width(56.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            for (r in 1..8) {
                val active = stepState.ratchet == r
                PLockPill(
                    "${r}x",
                    "plock-ratchet-$r",
                    if (active) accent else Palette.sheetRaised,
                    if (active) Palette.sheetBackground else Palette.sheetText,
                    border = if (active) accent else Palette.sheetBorder,
                ) {
                    onUpdate(stepState.copy(ratchet = r))
                }
            }
        }
        val condLabels = listOf(
            "ANY", "1:2", "2:2", "1:3", "2:3", "3:3", "1:4", "2:4", "3:4", "4:4",
            "FILL", "!FL", "PRE", "!PRE", "1ST", "!1ST", "NEI", "!NEI",
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                "Cond",
                Modifier.width(56.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
            )
            PLockPill("◀", "plock-cond-prev", Palette.sheetRaised, Palette.sheetText) {
                onUpdate(stepState.copy(cond = (stepState.cond + 17) % 18))
            }
            Box(
                Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetRaised).border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    condLabels.getOrElse(stepState.cond.coerceIn(0, 17)) { "ANY" },
                    style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = accent),
                )
            }
            PLockPill("▶", "plock-cond-next", Palette.sheetRaised, Palette.sheetText) {
                onUpdate(stepState.copy(cond = (stepState.cond + 1) % 18))
            }
        }
        PLockSliderRow(
            title = "Gate Ovr",
            value = stepState.gateOvr.toFloat(),
            range = 0f..127f,
            display = when (stepState.gateOvr) { 0 -> "TRK"; 127 -> "TIE"; else -> "${stepState.gateOvr}%" },
            accent = accent,
            tag = "plock-gate-ovr",
            onValueChangeInt = { onUpdate(stepState.copy(gateOvr = it.coerceIn(0, 127))) },
        )

        // Velocity 1..127
        PLockSliderRow(
            title = "Velocity",
            value = stepState.vel.toFloat(),
            range = 1f..127f,
            display = "${stepState.vel}",
            accent = accent,
            tag = "plock-vel",
        ) { next ->
            if (next != stepState.vel) onUpdate(stepState.copy(vel = next))
        }

        // Probability 0..100%
        PLockSliderRow(
            title = "Prob",
            value = stepState.probability.toFloat(),
            range = 0f..100f,
            display = "${stepState.probability}%",
            accent = accent,
            tag = "plock-prob",
        ) { next ->
            if (next != stepState.probability) onUpdate(stepState.copy(probability = next))
        }

        // Micro-Nudge -8..+7
        PLockSliderRow(
            title = "Nudge",
            value = stepState.nudge.toFloat(),
            range = -8f..7f,
            display = if (stepState.nudge > 0) "+${stepState.nudge}" else "${stepState.nudge}",
            accent = accent,
            tag = "plock-nudge",
        ) { next ->
            if (next != stepState.nudge) onUpdate(stepState.copy(nudge = next))
        }
    }
}

@Composable
private fun NoteLockV2Card(
    trk: Int,
    trackCount: Int = 8,
    stepNote: Int,
    selectedVar: Int,
    activeVarMask: Int,
    varState: NlockVarUiState,
    bindToStepNote: Boolean,
    cyan: Color,
    accent: Color,
    onSelectVar: (Int) -> Unit,
    onToggleBind: (Boolean) -> Unit,
    onUpdateVar: (NlockVarUiState) -> Unit,
    onSetRoute: (Int) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "NOTE LOCK v2 (VAR ${selectedVar + 1})",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), letterSpacing = dsp(0.7f), color = cyan),
            )
            PLockPill(
                label = if (bindToStepNote) "BIND ${MidiNoteUtil.noteName(stepNote)} ON" else "BIND NOTE OFF",
                tag = "plock-nlock-bind",
                bg = if (bindToStepNote) cyan.copy(alpha = 0.22f) else Palette.sheetRaised,
                fg = if (bindToStepNote) cyan else Palette.sheetMuted2,
                border = if (bindToStepNote) cyan else Palette.sheetBorder,
            ) {
                onToggleBind(!bindToStepNote)
            }
        }

        // VAR 1..16 scrollable strip
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (vi in 0 until 16) {
                val selected = selectedVar == vi
                val populated = (activeVarMask and (1 shl vi)) != 0
                PLockPill(
                    label = "V${vi + 1}",
                    tag = "plock-var-${vi + 1}",
                    bg = when {
                        selected -> cyan
                        populated -> cyan.copy(alpha = 0.16f)
                        else -> Palette.sheetRaised
                    },
                    fg = when {
                        selected -> Palette.sheetBackground
                        populated -> cyan
                        else -> Palette.sheetMuted2
                    },
                    border = if (selected || populated) cyan.copy(alpha = 0.70f) else Palette.sheetBorder,
                ) {
                    onSelectVar(vi)
                }
            }
        }

        // Route Track (SELF, T1..T8)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                "Route",
                Modifier.width(52.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(11.5f), color = Palette.sheetText),
            )
            val routeOptions = listOf(127 to "SELF") + (0 until trackCount.coerceIn(1, 8)).map { it to "T${it + 1}" }
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for ((rVal, rLabel) in routeOptions) {
                    val active = (varState.routeTrk == rVal) || (rVal == 127 && varState.routeTrk !in 0 until trackCount)
                    PLockPill(
                        label = if (rVal == trk) "$rLabel*" else rLabel,
                        tag = "plock-route-$rLabel",
                        bg = if (active) accent else Palette.sheetRaised,
                        fg = if (active) Palette.sheetBackground else Palette.sheetText,
                        border = if (active) accent else Palette.sheetBorder,
                    ) {
                        onSetRoute(rVal)
                    }
                }
            }
        }

        // CUT / RES / PAN / TUNE
        PLockSliderRow(
            title = "CUT",
            value = varState.cutOff.toFloat(),
            range = -64f..63f,
            display = signedLabel(varState.cutOff),
            accent = cyan,
            tag = "plock-nlock-cut",
        ) { next ->
            if (next != varState.cutOff) onUpdateVar(varState.copy(cutOff = next))
        }
        PLockSliderRow(
            title = "RES",
            value = varState.resOff.toFloat(),
            range = -64f..63f,
            display = signedLabel(varState.resOff),
            accent = cyan,
            tag = "plock-nlock-res",
        ) { next ->
            if (next != varState.resOff) onUpdateVar(varState.copy(resOff = next))
        }
        PLockSliderRow(
            title = "PAN",
            value = varState.panOff.toFloat(),
            range = -64f..63f,
            display = signedLabel(varState.panOff),
            accent = cyan,
            tag = "plock-nlock-pan",
        ) { next ->
            if (next != varState.panOff) onUpdateVar(varState.copy(panOff = next))
        }
        PLockSliderRow(
            title = "TUNE",
            value = varState.tuneSt.toFloat(),
            range = -24f..24f,
            display = "${signedLabel(varState.tuneSt)}st",
            accent = cyan,
            tag = "plock-nlock-tune",
        ) { next ->
            if (next != varState.tuneSt) onUpdateVar(varState.copy(tuneSt = next))
        }

        // E1..E4 Engine Param Overrides
        BasicText(
            "ENGINE PARAMS (E1–E4 OVERRIDE)",
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = Palette.sheetMuted2),
        )
        for (ei in 0 until 4) {
            val bit = 1 shl ei
            val enabled = (varState.eMask and bit) != 0
            val curVal = varState.eValues.getOrElse(ei) { 0 }.coerceIn(-8192, 8191)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PLockPill(
                    label = "E${ei + 1}",
                    tag = "plock-nlock-e${ei + 1}-toggle",
                    bg = if (enabled) cyan.copy(alpha = 0.22f) else Palette.sheetRaised,
                    fg = if (enabled) cyan else Palette.sheetMuted2,
                    border = if (enabled) cyan else Palette.sheetBorder,
                ) {
                    val nextMask = if (enabled) (varState.eMask and bit.inv()) else (varState.eMask or bit)
                    onUpdateVar(varState.copy(eMask = nextMask))
                }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    DeckSliderRow(
                        title = "",
                        value = curVal.coerceIn(-8192, 8191),
                        range = -8192f..8191f,
                        display = if (enabled) signedLabel(curVal) else "OFF",
                        accent = cyan,
                        tag = "plock-nlock-e${ei + 1}",
                        defaultValue = 0,
                    ) { nextVal ->
                        val nextList = varState.eValues.toMutableList().apply {
                            while (size <= ei) add(0)
                            set(ei, nextVal)
                        }
                        onUpdateVar(varState.copy(eMask = varState.eMask or bit, eValues = nextList))
                    }
                }
            }
        }
    }
}

@Composable
private fun PLockSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color = Palette.sheetAccent,
    tag: String,
    onValueChangeInt: (Int) -> Unit,
) {
    val lo = range.start.roundToInt()
    val hi = range.endInclusive.roundToInt().coerceAtLeast(lo + 1)
    DeckSliderRow(
        title = title,
        value = value.roundToInt().coerceIn(lo, hi),
        range = range,
        display = display,
        accent = accent,
        tag = tag,
        onChange = onValueChangeInt,
    )
}

@Composable
private fun PLockPill(
    label: String,
    tag: String,
    bg: Color,
    fg: Color,
    border: Color = Palette.sheetBorder,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 8.dp)
            .testTag(tag)
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = fg),
            maxLines = 1,
        )
    }
}

private fun signedLabel(v: Int): String = if (v > 0) "+$v" else "$v"
