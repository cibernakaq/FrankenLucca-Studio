// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// v5.35 Unified Flagship SEQ STUDIO Workspace (5 sub-tabs):
//   1. STEP & P-LOCK  (1024-step synced pager, 4v chord editor, ratchets 1..8, Step Modifiers/Stochastic Chains, MPE)
//   2. PIANO ROLL     (zoomable touch roll, Chord Conductor strip, Canon 4-Playhead overlay)
//   3. DRUM & GROOVE  (8-lane TR grid, Groove Feel NPU/CPU badge, M:N Polyrhythm ratio picker)
//   4. SONG & MIDI    (unified Song Chain + Scene Matrix + Linear MIDI / MIDI Library / SMF Hub)
//   5. GEN / FL-PAT   (C11 AI SEQ, Pattern Spice & Dice op 59, FL-PAT Mini-Notation + 12 recipes)
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.SceneMatrixPanel
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlinx.coroutines.delay

private enum class SeqStudioTab(val label: String) {
    STEP_PLOCK("STEP & P-LOCK"),
    PIANO_ROLL("PIANO ROLL"),
    DRUM_GROOVE("DRUM & GROOVE"),
    SONG_MIDI("SONG & MIDI"),
    GEN_FLPAT("GEN / FL-PAT"),
}

private val GROOVE_FEEL_LABELS = listOf(
    "STRAIGHT", "BOOM-BAP", "DILLA", "MPC 58%", "MPC 64%", "TRAP BNC",
    "NEO-SOUL", "SAMBA", "AFROBEAT", "CITY POP", "NU METAL", "JAZZ SWG",
)

private val CHORD_COND_LABELS = listOf(
    "NEO-SOUL", "CITY POP", "JAZZ 251", "PHRYG MTL", "LYDIAN", "HUAYNO", "LO-FI", "BLUES 12",
)

private val FLPAT_RECIPE_NAMES = listOf(
    "EUCLID 3/8", "BOOMBAP", "CITYPOP", "TRAP HAT", "HOUSE 4X4", "AFRO 5/16",
    "JAZZ RIDE", "ACID BASS", "CHORD STAB", "HUAYNO", "NUMETAL", "AMBIENT",
)

private val FLPAT_RECIPE_TXT = listOf(
    "bd(3,8) sn(2,8,2)",
    "bd ~ ~ bd ~ sn ~ ~",
    "c3 ~ c4 g3 ~ bb3 ~ c4",
    "hh*4 hh*2 hh*8 hh?0.6",
    "bd ~ bd ~ bd ~ bd ~",
    "cp(5,16) bd(3,16)",
    "oh ~ oh oh ~ oh ~ oh",
    "c2 c2 eb2 ~ g2 f2 c2 ~",
    "(c4,eb4,g4) ~ (f4,ab4,c5) ~",
    "a3 a3 c4 e4 d4 c4 a3 ~",
    "a1 ~ a1 ~ a1 c2 a1 ~",
    "c4?0.7 ~ e4?0.5 ~ g4?0.8 ~",
)

private val AISEQ_GENRE_NAMES = listOf(
    "BOOM-BAP", "TRAP", "CITY POP", "NU METAL", "TECHNO", "HOUSE", "NEO-SOUL", "AMBIENT",
)

private val POLY_RATIOS = listOf(1 to 1, 3 to 2, 5 to 4, 7 to 4, 9 to 8, 4 to 3)

private val SMOD_NAMES = listOf("NONE", "JUMP", "HOLD", "SKIP", "RESET", "REC4B", "INTV", "VRAMP", "OCTB")

@Composable
fun SeqStudioWorkspace(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    var tab by remember { mutableStateOf(SeqStudioTab.STEP_PLOCK) }

    // Poll live sequencer telemetry cleanly while workspace is open
    LaunchedEffect(trk, ui.seqBank) {
        while (true) {
            feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
            feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank))
            delay(if (ui.dawPlaying) 140L else 500L)
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .testTag("seq-studio-workspace"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Unified Sub-Tab Strip
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SeqStudioTab.entries.forEach { t ->
                val active = tab == t
                DeckMiniBtn(
                    label = t.label,
                    tag = "seq-studio-tab-${t.name.lowercase()}",
                    active = active,
                    accent = accent,
                ) { tab = t }
            }
            Spacer(Modifier.width(4.dp))
            BasicText(
                if (ui.npuGrooveActive) "NPU GROOVE" else "CPU GROOVE",
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(10f),
                    color = if (ui.npuGrooveActive) DECK_ACCENT_ENV else pal.textMuted,
                ),
            )
        }

        when (tab) {
            SeqStudioTab.STEP_PLOCK -> SeqStudioStepPLockTab(ui, feed, trk, accent)
            SeqStudioTab.PIANO_ROLL -> SeqStudioPianoRollTab(ui, feed, trk, accent)
            SeqStudioTab.DRUM_GROOVE -> SeqStudioDrumGrooveTab(ui, feed, trk, accent)
            SeqStudioTab.SONG_MIDI -> SeqStudioSongMidiHub(ui, feed, trk, accent)
            SeqStudioTab.GEN_FLPAT -> SeqStudioGenFlpatTab(ui, feed, trk, accent)
        }
    }
}

@Composable
private fun SeqStudioStepPLockTab(ui: FaceplateUi, feed: PanelFeed, trk: Int, accent: Color) {
    val pal = LocalDeckTheme.current
    val maxBank = ((ui.seqSlen.coerceIn(1, 1024) - 1) / 16).coerceIn(0, 63)
    var selStep by remember(trk, ui.seqBank) { mutableIntStateOf(0) }
    var modType by remember(trk) { mutableIntStateOf(0) }
    var mpeCc74 by remember(trk) { mutableIntStateOf(64) }
    var mpePress by remember(trk) { mutableIntStateOf(0) }
    var stepNoteCache by remember(trk, ui.seqBank) { mutableStateOf(IntArray(16) { 60 }) }

    DeckCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText("1024-STEP PAGER", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textPrimary))
            Spacer(Modifier.weight(1f))
            DeckMiniBtn("◀ PG", "seq-studio-pg-prev", accent = accent) {
                val nb = (ui.seqBank - 1).coerceIn(0, maxBank)
                ui.seqBank = nb
                feed.sysexToFirmware(WorkstationSysEx.seqBankSet(trk, nb))
                feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, nb))
            }
            BasicText(
                "PG ${ui.seqBank + 1}/${maxBank + 1} (${ui.seqSlen} st)",
                style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = pal.textAccent(accent)),
            )
            DeckMiniBtn("PG ▶", "seq-studio-pg-next", accent = accent) {
                val nb = (ui.seqBank + 1).coerceIn(0, maxBank)
                ui.seqBank = nb
                feed.sysexToFirmware(WorkstationSysEx.seqBankSet(trk, nb))
                feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, nb))
            }
        }
        Spacer(Modifier.height(6.dp))
        // v5.37 Keyboard-Free Top SEQ UTIL Action Bar
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText("UTIL:", style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = pal.textAccent(accent)))
            val refreshPage = {
                feed.sysexToFirmware(WorkstationSysEx.seqStateSync(trk))
                feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank))
            }
            DeckMiniBtn("CLR ALL", "seq-util-clr-all", accent = DECK_ACCENT_FX) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 0)); refreshPage()
            }
            DeckMiniBtn("CLR PG", "seq-util-clr-pg", accent = DECK_ACCENT_FX) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 14, ui.seqBank)); refreshPage()
            }
            DeckMiniBtn("CPY PG", "seq-util-cpy-pg", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 17, ui.seqBank))
            }
            DeckMiniBtn("PST PG", "seq-util-pst-pg", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 18, ui.seqBank)); refreshPage()
            }
            DeckMiniBtn("◀ SHF", "seq-util-shf-l", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 2)); refreshPage()
            }
            DeckMiniBtn("SHF ▶", "seq-util-shf-r", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 3)); refreshPage()
            }
            DeckMiniBtn("REV", "seq-util-rev", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 1)); refreshPage()
            }
            DeckMiniBtn("×2", "seq-util-dbl", accent = DECK_ACCENT_OSC) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 7)); refreshPage()
            }
            DeckMiniBtn("÷2", "seq-util-hlf", accent = DECK_ACCENT_OSC) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 8)); refreshPage()
            }
            DeckMiniBtn("UNDO", "seq-util-undo", accent = DECK_ACCENT_MOD) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 20)); refreshPage()
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until 16) {
                val absStep = ui.seqBank * 16 + i
                val isActive = ((ui.seqPageActiveMask ushr i) and 1) != 0
                val isAcc = ((ui.seqPageAccentMask ushr i) and 1) != 0
                val isPlay = ui.dawPlaying && ui.seqIdx == absStep
                val isSel = selStep == i
                val bg = when {
                    isPlay -> DECK_ACCENT_ENV
                    isAcc -> accent
                    isActive -> accent.copy(alpha = 0.65f)
                    else -> pal.keycapTop
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(bg)
                        .border(if (isSel) 2.dp else 1.dp, if (isSel) pal.textPrimary else pal.border, RoundedCornerShape(5.dp))
                        .clickable {
                            selStep = i
                            val nextTime = if (isActive) 2 else 0
                            val cachedNote = stepNoteCache[i].coerceIn(12, 108)
                            feed.sysexToFirmware(
                                WorkstationSysEx.seqStep10Set(
                                    trk, absStep, nextTime, if (isActive) 0 else 1, listOf(cachedNote, 0, 0, 0),
                                    0, 0, 0, 100, 100, 1, 0,
                                ),
                            )
                            feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank))
                        }
                        .testTag("seq-studio-step-$i"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("${absStep + 1}", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = if (isActive || isPlay) Color.White else pal.textMuted))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // v5.37 Selected-Step Utility Row (no keyboard required)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val absSel = ui.seqBank * 16 + selStep
            val refreshSt = { feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank)) }
            BasicText("STEP ${absSel + 1}:", style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = pal.textMuted))
            DeckMiniBtn("CLR ST", "seq-util-clr-st", accent = DECK_ACCENT_FX) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtilStep(trk, 13, absSel)); refreshSt()
            }
            DeckMiniBtn("CPY ST", "seq-util-cpy-st", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtilStep(trk, 15, absSel))
            }
            DeckMiniBtn("PST ST", "seq-util-pst-st", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtilStep(trk, 16, absSel)); refreshSt()
            }
            DeckMiniBtn("CLR LCK", "seq-util-clr-lck", accent = DECK_ACCENT_MOD) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtilStep(trk, 19, absSel)); refreshSt()
            }
            DeckMiniBtn("CLR ALL LCK", "seq-util-clr-all-lck", accent = DECK_ACCENT_MOD) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 19, 127, 0)); refreshSt()
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText("STEP ${ui.seqBank * 16 + selStep + 1} MOD:", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = pal.textMuted))
            SMOD_NAMES.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "seq-smod-$idx", active = modType == idx, accent = accent) {
                    modType = idx
                    feed.sysexToFirmware(WorkstationSysEx.stepModSet(trk, ui.seqBank * 16 + selStep, idx, if (idx == 5) 0x05 else 1))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DeckHardwareKnob("MPE CC74", mpeCc74, 0f..127f, "$mpeCc74", accent, "seq-mpe-cc74", defaultValue = 64, knobSize = 30.dp) {
                mpeCc74 = it
                feed.sysexToFirmware(WorkstationSysEx.stepMpeSet(trk, ui.seqBank * 16 + selStep, 0, it, mpePress))
            }
            DeckHardwareKnob("MPE PRESS", mpePress, 0f..127f, "$mpePress", accent, "seq-mpe-press", defaultValue = 0, knobSize = 30.dp) {
                mpePress = it
                feed.sysexToFirmware(WorkstationSysEx.stepMpeSet(trk, ui.seqBank * 16 + selStep, 0, mpeCc74, it))
            }
            Spacer(Modifier.weight(1f))
            DeckMiniBtn("STOCH CHAIN", "seq-stoch-chain", accent = DECK_ACCENT_MOD) {
                val src = ui.seqBank * 16 + selStep
                val dst = (src + 2) % ui.seqSlen.coerceAtLeast(16)
                feed.sysexToFirmware(WorkstationSysEx.stochChainSet(trk, 0, src, dst, 30, 0, true))
            }
        }
    }
}

@Composable
private fun SeqStudioPianoRollTab(ui: FaceplateUi, feed: PanelFeed, trk: Int, accent: Color) {
    val pal = LocalDeckTheme.current
    val baseNotes = listOf(72, 71, 69, 67, 65, 64, 62, 60) // C5..C4
    var followMask by remember { mutableIntStateOf(ui.chordCondFollowMask) }

    DeckCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText("CHORD CONDUCTOR", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textPrimary))
            DeckMiniBtn(if (ui.chordCondOn) "ON" else "OFF", "seq-ccond-toggle", active = ui.chordCondOn, accent = accent) {
                val next = !ui.chordCondOn
                ui.chordCondOn = next
                feed.sysexToFirmware(WorkstationSysEx.chordCondSetCfg(next, followMask or (1 shl trk)))
            }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CHORD_COND_LABELS.forEachIndexed { idx, nm ->
                    DeckMiniBtn(nm, "seq-ccond-p-$idx", active = ui.chordCondPreset == idx, accent = DECK_ACCENT_FLT) {
                        ui.chordCondPreset = idx
                        feed.sysexToFirmware(WorkstationSysEx.chordCondLoadPreset(idx))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // Compact 8-pitch x 16-step Piano Roll grid
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (n in baseNotes) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    BasicText(
                        "${n}",
                        Modifier.width(26.dp),
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = pal.textMuted),
                    )
                    for (s in 0 until 16) {
                        val absStep = ui.seqBank * 16 + s
                        val isPlay = ui.dawPlaying && ui.seqIdx == absStep
                        Box(
                            Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isPlay) DECK_ACCENT_ENV.copy(alpha = 0.5f) else pal.keycapTop)
                                .border(0.5.dp, pal.border, RoundedCornerShape(3.dp))
                                .clickable {
                                    feed.sysexToFirmware(
                                        WorkstationSysEx.seqStep10Set(
                                            trk, absStep, 0, 1, listOf(n, 0, 0, 0),
                                            0, 0, 0, 104, 100, 1, 0,
                                        ),
                                    )
                                    feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank))
                                },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        var canonSpeedIdx by remember(trk) { mutableIntStateOf(3) } // 1x default
        var canonDriftPct by remember(trk) { mutableIntStateOf(0) }
        val canonSpdLabels = listOf("1/4×", "1/2×", "3/4×", "1×", "1.5×", "2×", "4:5", "5:4", "√2", "φ")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BasicText("CANON 4-HEAD", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = pal.textPrimary))
            DeckMiniBtn(if (ui.canonOn) "CANON ON" else "CANON OFF", "seq-canon-toggle", active = ui.canonOn, accent = DECK_ACCENT_MOD) {
                val next = !ui.canonOn
                ui.canonOn = next
                feed.sysexToFirmware(WorkstationSysEx.canonSetMaster(trk, next))
                if (next) {
                    feed.sysexToFirmware(WorkstationSysEx.canonSetHead(trk, 0, true, canonSpeedIdx, 0, 0, 0))
                    feed.sysexToFirmware(WorkstationSysEx.canonSetHead(trk, 1, true, 4, 1, 7, 2))
                }
            }
            canonSpdLabels.forEachIndexed { sIdx, lbl ->
                DeckMiniBtn(lbl, "seq-canon-spd-$sIdx", active = canonSpeedIdx == sIdx, accent = DECK_CYAN) {
                    canonSpeedIdx = sIdx
                    feed.sysexToFirmware(WorkstationSysEx.seqProV555CanonDrift(trk, 0, sIdx, canonDriftPct))
                }
            }
            DeckHardwareKnob("DRIFT", canonDriftPct, -50f..50f, "$canonDriftPct%", DECK_ACCENT_MOD, "seq-canon-drift", defaultValue = 0, knobSize = 26.dp) {
                canonDriftPct = it
                feed.sysexToFirmware(WorkstationSysEx.seqProV555CanonDrift(trk, 0, canonSpeedIdx, it))
            }
        }
    }
}

@Composable
private fun SeqStudioDrumGrooveTab(ui: FaceplateUi, feed: PanelFeed, trk: Int, accent: Color) {
    val pal = LocalDeckTheme.current
    val laneNames = listOf("BD", "SN", "CP", "HH", "OH", "LT", "MT", "HT")
    val aksakLabels = listOf("ISO", "2+2+3", "3+2+2", "2+3+2", "2223", "3222", "3+3+2", "22322")
    var selLane by remember(trk) { mutableIntStateOf(0) }
    var nrRate by remember { mutableIntStateOf(0) }
    var aksakMode by remember(trk) { mutableIntStateOf(0) }
    var adaptiveSwing by remember(trk) { mutableStateOf(false) }
    var midiClkOut by remember { mutableStateOf(false) }
    var midiNoteOut by remember(trk) { mutableStateOf(false) }
    var drumMaskCache by remember(trk, ui.seqBank) { mutableStateOf(IntArray(16) { 0 }) }

    fun pushV555Cfg() {
        val outMask = if (midiNoteOut) (1 shl trk) else 0
        feed.sysexToFirmware(
            WorkstationSysEx.seqProV555CfgRaw(
                trk = trk,
                aksakMode = aksakMode,
                adaptiveSwing = if (adaptiveSwing) 1 else 0,
                midiClkOut = if (midiClkOut) 1 else 0,
                midiOutMask = outMask,
            ),
        )
    }

    DeckCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText("GROOVE FEEL", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textPrimary))
            BasicText(
                if (ui.npuGrooveActive) "[GPU AI]" else "[CPU CORE]",
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = if (ui.npuGrooveActive) DECK_ACCENT_ENV else pal.textMuted),
            )
            DeckMiniBtn(if (adaptiveSwing) "FS2002 ON" else "LIN SWG", "seq-fs2002-toggle", active = adaptiveSwing, accent = DECK_CYAN) {
                adaptiveSwing = !adaptiveSwing
                pushV555Cfg()
            }
            DeckMiniBtn(if (midiClkOut) "CLK OUT" else "CLK OFF", "seq-midi-clk-toggle", active = midiClkOut, accent = DECK_ACCENT_OSC) {
                midiClkOut = !midiClkOut
                pushV555Cfg()
            }
            DeckMiniBtn(if (midiNoteOut) "MIDI OUT" else "INT ONLY", "seq-midi-note-toggle", active = midiNoteOut, accent = DECK_ACCENT_OSC) {
                midiNoteOut = !midiNoteOut
                pushV555Cfg()
            }
            Spacer(Modifier.weight(1f))
            DeckHardwareKnob("INT", ui.grooveIntensity, 0f..100f, "${ui.grooveIntensity}%", accent, "seq-groove-int", defaultValue = 0, knobSize = 28.dp) {
                ui.grooveIntensity = it
                feed.sysexToFirmware(WorkstationSysEx.grooveFeelSet(ui.grooveFeelIdx, it))
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("AKSAK:", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = pal.textMuted))
            aksakLabels.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "seq-aksak-$idx", active = aksakMode == idx, accent = DECK_CYAN) {
                    aksakMode = idx
                    pushV555Cfg()
                }
            }
            BasicText("METRIC:", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = pal.textMuted))
            listOf("3:2", "2:3", "4:3", "3:4").forEachIndexed { ri, nm ->
                DeckMiniBtn(nm, "seq-metric-mod-$ri", accent = DECK_ACCENT_MOD) {
                    feed.sysexToFirmware(WorkstationSysEx.seqProV555MetricMod(ri))
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            GROOVE_FEEL_LABELS.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "seq-groove-$idx", active = ui.grooveFeelIdx == idx, accent = accent) {
                    ui.grooveFeelIdx = idx
                    if (ui.grooveIntensity == 0 && idx > 0) ui.grooveIntensity = 65
                    feed.sysexToFirmware(WorkstationSysEx.grooveFeelSet(idx, ui.grooveIntensity))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText("POLY M:N:", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = pal.textPrimary))
            POLY_RATIOS.forEach { (num, den) ->
                val active = ui.polyNum == num && ui.polyDen == den
                DeckMiniBtn("$num:$den", "seq-poly-$num-$den", active = active, accent = DECK_ACCENT_OSC) {
                    ui.polyNum = num; ui.polyDen = den
                    feed.sysexToFirmware(WorkstationSysEx.polyrhythmSet(trk, num, den))
                }
            }
            DeckMiniBtn("M${ui.polyNum}+", "seq-poly-m-inc", accent = DECK_ACCENT_OSC) {
                ui.polyNum = (ui.polyNum % 16) + 1
                feed.sysexToFirmware(WorkstationSysEx.polyrhythmSet(trk, ui.polyNum, ui.polyDen))
            }
            DeckMiniBtn("N${ui.polyDen}+", "seq-poly-n-inc", accent = DECK_ACCENT_OSC) {
                ui.polyDen = (ui.polyDen % 16) + 1
                feed.sysexToFirmware(WorkstationSysEx.polyrhythmSet(trk, ui.polyNum, ui.polyDen))
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            laneNames.forEachIndexed { li, lnm ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    BasicText(
                        lnm,
                        Modifier
                            .width(26.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (selLane == li) accent.copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { selLane = li },
                        style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = pal.textAccent(accent)),
                    )
                    for (s in 0 until 16) {
                        val absStep = ui.seqBank * 16 + s
                        val laneOn = ((drumMaskCache[s] ushr li) and 1) != 0
                        Box(
                            Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        ui.dawPlaying && ui.seqIdx == absStep -> DECK_ACCENT_ENV.copy(alpha = 0.55f)
                                        laneOn -> accent.copy(alpha = 0.78f)
                                        else -> pal.keycapTop
                                    }
                                )
                                .border(0.5.dp, pal.border, RoundedCornerShape(3.dp))
                                .clickable {
                                    // Non-destructive bit toggle: preserves all 7 other drum lanes!
                                    val nextMask = drumMaskCache[s] xor (1 shl li)
                                    val updated = drumMaskCache.copyOf()
                                    updated[s] = nextMask
                                    drumMaskCache = updated
                                    feed.sysexToFirmware(
                                        WorkstationSysEx.seqStep10Set(
                                            trk, absStep, if (nextMask == 0) 2 else 0, 0, listOf(0, 0, 0, 0),
                                            nextMask, 0, 0, 108, 100, 1, 0,
                                        ),
                                    )
                                },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // v5.37 DRUM Lane Utility Strip (no keyboard required)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText("LN ${laneNames[selLane]}:", style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = pal.textAccent(accent)))
            val refreshDrum = { feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank)) }
            DeckMiniBtn("CLR LN", "seq-drum-clr-ln", accent = DECK_ACCENT_FX) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 9, selLane)); refreshDrum()
            }
            DeckMiniBtn("REV LN", "seq-drum-rev-ln", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 10, selLane)); refreshDrum()
            }
            DeckMiniBtn("FILL LN", "seq-drum-fill-ln", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 11, selLane)); refreshDrum()
            }
            DeckMiniBtn("RND LN", "seq-drum-rnd-ln", accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 12, selLane)); refreshDrum()
            }
            DeckMiniBtn("BASIC BEAT", "seq-drum-basic-beat", accent = DECK_ACCENT_OSC) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 6, 0)); refreshDrum()
            }
            DeckMiniBtn("UNDO", "seq-drum-undo", accent = DECK_ACCENT_MOD) {
                feed.sysexToFirmware(WorkstationSysEx.seqUtil(trk, 20, 0)); refreshDrum()
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText("NOTE REPEAT:", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = pal.textMuted))
            listOf("OFF", "1/4", "1/8", "1/8T", "1/16", "1/16T", "1/32").forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "seq-nr-$idx", active = nrRate == idx, accent = DECK_ACCENT_FX) {
                    nrRate = idx
                    feed.sysexToFirmware(WorkstationSysEx.beatNoteRepeat(trk, idx, 100, 36, idx > 0))
                }
            }
        }
    }
}

@Composable
private fun SeqStudioSongMidiHub(ui: FaceplateUi, feed: PanelFeed, trk: Int, accent: Color) {
    val pal = LocalDeckTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DeckCard {
            BasicText("UNIFIED SONG & MIDI HUB", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textPrimary))
            Spacer(Modifier.height(4.dp))
            LinearMidiPlayerCard(ui = ui, feed = feed, accent = accent)
            Spacer(Modifier.height(6.dp))
            MidiLibraryDeckCard(ui = ui, feed = feed, accent = DECK_ACCENT_FX)
        }
        SceneMatrixPanel(ui = ui, feed = feed)
    }
}

@Composable
private fun SeqStudioGenFlpatTab(ui: FaceplateUi, feed: PanelFeed, trk: Int, accent: Color) {
    val pal = LocalDeckTheme.current
    var expr by remember { mutableStateOf(FLPAT_RECIPE_TXT[0]) }
    var aiGenre by remember { mutableIntStateOf(2) } // CITY POP
    var aiRole by remember { mutableIntStateOf(0) }  // DRUM
    var aiSeed by remember { mutableIntStateOf(1) }
    var spicePct by remember(trk) { mutableIntStateOf(0) }

    DeckCard {
        BasicText("FL-PAT MINI-NOTATION (LIVE C11 COMPILER)", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textPrimary))
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(pal.oled)
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = expr,
                    onValueChange = { expr = it.take(96) },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11.5f), color = pal.textPrimary),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth().testTag("flpat-expr-input"),
                )
            }
            DeckMiniBtn("COMPILE → T${trk + 1}", "flpat-compile-btn", active = true, accent = accent) {
                feed.sysexToFirmware(WorkstationSysEx.flpatCompileExpr(trk, expr))
                feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FLPAT_RECIPE_NAMES.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "flpat-recipe-$idx", accent = DECK_ACCENT_OSC) {
                    expr = FLPAT_RECIPE_TXT[idx]
                    feed.sysexToFirmware(WorkstationSysEx.flpatLoadRecipe(trk, idx))
                    feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText("C11 AI SEQ", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = pal.textPrimary))
            listOf("DRUM", "BASS", "CHORD", "MEL").forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "aiseq-role-$idx", active = aiRole == idx, accent = DECK_ACCENT_FLT) { aiRole = idx }
            }
            DeckMiniBtn("GEN → T${trk + 1}", "aiseq-c11-gen", active = true, accent = DECK_ACCENT_ENV) {
                aiSeed = (aiSeed + 1) % 127
                feed.sysexToFirmware(WorkstationSysEx.aiSeqGenerateC11(trk, aiRole, aiGenre, 70, 0, aiSeed, ui.seqSlen.coerceIn(16, 64)))
                feed.sysexToFirmware(WorkstationSysEx.seqStep10PageSummary(trk, ui.seqBank))
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            AISEQ_GENRE_NAMES.forEachIndexed { idx, nm ->
                DeckMiniBtn(nm, "aiseq-genre-$idx", active = aiGenre == idx, accent = DECK_ACCENT_MOD) { aiGenre = idx }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DeckHardwareKnob("SPICE", spicePct, 0f..100f, "$spicePct%", accent, "seq-spice-knob", defaultValue = 0, knobSize = 30.dp) {
                spicePct = it
                feed.sysexToFirmware(WorkstationSysEx.patternSpiceSet(trk, it, false))
            }
            DeckMiniBtn("DICE PAT", "seq-spice-dice", active = true, accent = DECK_ACCENT_FX) {
                feed.sysexToFirmware(WorkstationSysEx.patternSpiceDice(trk))
            }
            DeckMiniBtn("REVERT", "seq-spice-revert", accent = pal.textMuted) {
                feed.sysexToFirmware(WorkstationSysEx.patternSpiceRevert(trk))
            }
            Spacer(Modifier.weight(1f))
            BasicText("OP 59", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = pal.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
