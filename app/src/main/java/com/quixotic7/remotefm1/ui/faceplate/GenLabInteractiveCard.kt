// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Interactive G3:GEN LAB Touch Surface & Controller (ED_CRV op 87 ns=2 sub=2..6):
//   - All 18 generative engines (GRIDS..GENETIC)
//   - Interactive Tonnetz triad lattice + Neo-Riemannian P/L/R/N/S/H transform buttons
//   - Interactive 16x16 Conway/HighLife/DayNight/Seeds Life 2D grid (tap cell toggle + Step Gen)
//   - Interactive GENETIC 8-individual fitness bars, 16 step-lock toggles, Evolve +1 & Rating slider
//   - Preview (sub=2) & Print -> Step (sub=3) triggers
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.roundToInt

/** All 40 `G3:GEN LAB PRO` generative engines aligned 1:1 with `seq_gen.c` (`SGEN_GRIDS..SGEN_TS_POLY`). */
enum class GenLabFamily(val label: String) {
    ALL("ALL 40"),
    RHYTHM("RHYTHM"),
    MELODY("MELODY"),
    HARMONY("HARM"),
    PHYSICS("PHYS"),
    ACADEMIC("ACAD"),
    FRONTIER("FRONT"),
}

enum class GenLabMode(
    val id: Int,
    val shortLabel: String,
    val title: String,
    val p1Label: String,
    val p2Label: String,
    val p3Label: String,
    val p1Max: Int = 127,
    val p2Max: Int = 127,
    val p3Max: Int = 127,
    val family: GenLabFamily = GenLabFamily.RHYTHM,
) {
    GRIDS(0, "GRIDS", "Grids Drum Map", "MAP X", "MAP Y", "FILL", family = GenLabFamily.RHYTHM),
    MARBL(1, "MARBL", "Marbles Deja Vu", "DEJA", "BIAS", "STEPS", 127, 127, 32, GenLabFamily.MELODY),
    TB3PO(2, "TB3PO", "TB-3PO Acid 303", "DENS", "ACCENT", "SLIDE", family = GenLabFamily.MELODY),
    HARM(3, "HARM", "Harmony Composer", "PROG", "DENS", "OCT", 5, 100, 5, GenLabFamily.HARMONY),
    CA1D(4, "CA 1D", "Wolfram 1D CA", "RULE", "DENS", "OCT", 3, 100, 3, GenLabFamily.PHYSICS),
    EUCMK(5, "EUCMK", "Euclidean + Markov", "STEPS", "PULSES", "LEAP", 32, 32, 100, GenLabFamily.RHYTHM),
    CNTPT(6, "CNTPT", "Counterpoint & Canon", "MOTION", "REF TRK", "DENS", 3, 8, 100, GenLabFamily.HARMONY),
    TONNTZ(7, "TONNTZ", "Tonnetz Lattice", "ROOT", "RULE", "VOICING", 11, 5, 3, GenLabFamily.HARMONY),
    L_SYS(8, "L-SYS", "Lindenmayer L-System", "AXIOM", "GEN", "ANGLE", 5, 4, 7, GenLabFamily.ACADEMIC),
    TINTN(9, "TINTN", "Tintinnabuli 2-Voice", "MODE", "M-DIR", "T-CHRD", 5, 4, 3, GenLabFamily.HARMONY),
    SIEVE(10, "SIEVE", "Xenakis Sieves", "EXPR", "MOD 1", "MOD 2", 5, 13, 13, GenLabFamily.ACADEMIC),
    MESSN(11, "MESSN", "Messiaen Symmetric", "MODE", "TRANSP", "PALIN", 6, 11, 5, GenLabFamily.ACADEMIC),
    V_LDR(12, "V-LDR", "Voice-Leading Graph", "PROG", "ORN %", "BASS", 5, 100, 1, GenLabFamily.HARMONY),
    LIFE2(13, "LIFE2", "Conway Life 2D 16x16", "PRESET", "RULE", "GENS", 5, 3, 32, GenLabFamily.PHYSICS),
    PENDL(14, "PENDL", "Coupled Pendulums", "COUNT", "SPREAD", "GRAV", 8, 127, 127, GenLabFamily.PHYSICS),
    BOIDS(15, "BOIDS", "Boids 3D Flock", "SEP", "ALIGN", "COHES", family = GenLabFamily.PHYSICS),
    RUNGL(16, "RUNGL", "Benjolin Rungler", "CHAOS", "RATIO", "BITS", 127, 16, 16, GenLabFamily.PHYSICS),
    GENET(17, "GENET", "Genetic Breeder", "TARGET", "MUT %", "XOVER %", 5, 100, 100, GenLabFamily.FRONTIER),
    // v5.55 Wave 4A Academic Expansion (18..26)
    ORACL(18, "ORACL", "Factor Oracle (OMax)", "RECOMB %", "MIN LRS", "REF TRK", 100, 8, 7, GenLabFamily.ACADEMIC),
    VITER(19, "VITER", "HMM + Viterbi Harmonizer", "REF TRK", "STYLE", "CCOND", 7, 1, 1, GenLabFamily.HARMONY),
    PCFG(20, "PCFG", "Rohrmeier PCFG Harmony", "DEPTH", "SEC DOM%", "BARS", 3, 100, 16, GenLabFamily.HARMONY),
    WITEK(21, "WITEK", "Witek Inverted-U Syncop.", "SYNC %", "BARS", "MODE", 100, 4, 1, GenLabFamily.RHYTHM),
    XRONO(22, "XRONO", "XronoMorph MOS / Balance", "MODE", "A", "B", 2, 32, 16, GenLabFamily.RHYTHM),
    SCHIL(23, "SCHIL", "Schillinger Resultants", "GEN A", "GEN B", "KIND", 9, 9, 1, GenLabFamily.ACADEMIC),
    HAWKS(24, "HAWKS", "Hawkes Self-Exciting", "BASE %", "EXCITE%", "DECAY %", 100, 100, 100, GenLabFamily.ACADEMIC),
    XENAK(25, "XENAK", "Xenakis Poisson/Weibull", "DIST", "SHAPE %", "RATE %", 1, 100, 100, GenLabFamily.ACADEMIC),
    PINK(26, "1/F", "Voss-McCartney 1/f Pink", "BETA %", "OCT", "DENS %", 100, 3, 100, GenLabFamily.ACADEMIC),
    // v5.55 Wave 4B Frontier Expansion (27..30)
    MAPEL(27, "MAPEL", "MAP-Elites 6x6 Archive", "DENS BIN", "SYNC BIN", "ITERS", 5, 5, 127, GenLabFamily.FRONTIER),
    CHIMR(28, "CHIMR", "Kuramoto Chimera / Izhk", "MODE", "PRESET", "DRIVE", 1, 3, 127, GenLabFamily.FRONTIER),
    HILBR(29, "HILBR", "Hilbert Curve Tonnetz", "ORDER", "VEL %", "CUT %", 4, 100, 100, GenLabFamily.FRONTIER),
    PETRI(30, "PETRI", "Haus Petri Net Tokens", "TOPO", "TOKENS", "PROB %", 2, 8, 100, GenLabFamily.FRONTIER),
    // v5.57 Unified GEN LAB PRO Live Engines (31..39, streamed via Tessera core)
    TURNG(31, "TURNG", "32-bit Turing Shift Reg", "LEN", "PROB %", "SPAN", 32, 100, 4, GenLabFamily.MELODY),
    BOUNC(32, "BOUNC", "Tabachnikov f32 Billiard", "BALLS", "SPEED", "ANGLE", 5, 64, 85, GenLabFamily.PHYSICS),
    CNSTL(33, "CNSTL", "Whitney Polar Orbits", "CENTER Y", "SIZE", "DENS %", 14, 7, 100, GenLabFamily.PHYSICS),
    SERIS(34, "SERIS", "Norgard OEIS / 12T Row", "START/M", "INTV", "LOOP", 67, 7, 16, GenLabFamily.ACADEMIC),
    ANSWR(35, "ANSWR", "Eno Prime / Continuator", "MODE", "VARY %", "FADE", 2, 100, 100, GenLabFamily.FRONTIER),
    MORPH(36, "MORPH", "Toussaint OT Swap Morph", "POS", "SLOT A", "SLOT B", 127, 7, 7, GenLabFamily.RHYTHM),
    AWAKE(37, "AWAKE", "Awake Dual Polyrhythm", "LEN A", "LEN B", "PROB %", 16, 16, 100, GenLabFamily.MELODY),
    QUAD(38, "QUAD", "4x4 Matrix Sequencer", "DIR", "PROB %", "RANGE", 4, 100, 2, GenLabFamily.RHYTHM),
    POLY(39, "POLY", "4-Voice Polyrhythm", "SPAN", "DIV 1", "DIV 2", 4, 16, 16, GenLabFamily.RHYTHM);

    val isLiveTessera: Boolean get() = id >= 31

    companion object {
        fun fromId(id: Int): GenLabMode = entries.getOrElse(id.coerceIn(0, entries.lastIndex)) { TONNTZ }
    }
}

/** Pure-Kotlin Tonnetz Neo-Riemannian triad representation & transform engine matching `seq_gen_theory.c`. */
object TonnetzMath {
    val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val OPS = listOf('P', 'L', 'R', 'N', 'S', 'H')

    data class Triad(val rootPc: Int, val isMinor: Boolean) {
        val label: String
            get() = "${NOTE_NAMES[Math.floorMod(rootPc, 12)]}${if (isMinor) "m" else ""}"

        val pitchClasses: IntArray
            get() {
                val r = Math.floorMod(rootPc, 12)
                return intArrayOf(r, (r + if (isMinor) 3 else 4) % 12, (r + 7) % 12)
            }
    }

    fun applyTransform(triad: Triad, op: Char): Triad {
        val r = Math.floorMod(triad.rootPc, 12)
        val m = triad.isMinor
        return when (op.uppercaseChar()) {
            'P' -> Triad(r, !m)
            'L' -> Triad((r + if (m) 8 else 4) % 12, !m)
            'R' -> Triad((r + if (m) 3 else 9) % 12, !m)
            'N' -> Triad((r + if (m) 7 else 5) % 12, !m)
            'S' -> Triad((r + if (m) 11 else 1) % 12, !m)
            'H' -> Triad((r + if (m) 4 else 8) % 12, !m)
            else -> triad
        }
    }
}

/**
 * Pure-Kotlin state & SysEx dispatcher for [GenLabInteractiveCard] (`ED_CRV op 87 ns=2 sub=2..6`).
 * Testable directly on JVM without Compose or Android runtime.
 */
class GenLabControllerState(
    initialMode: GenLabMode = GenLabMode.TONNTZ,
) {
    var mode by mutableStateOf(initialMode)
    var seed by mutableIntStateOf(1)
    var param1 by mutableIntStateOf(0)
    var param2 by mutableIntStateOf(1)
    var param3 by mutableIntStateOf(2)

    // Tonnetz state
    var tonnetzRoot by mutableIntStateOf(0)
    var tonnetzIsMinor by mutableStateOf(false)
    var tonnetzRule by mutableIntStateOf(0)
    var tonnetzVoicing by mutableIntStateOf(0)
    var lastTonnetzOp by mutableStateOf<Char?>(null)

    // Life 2D 16x16 toroidal grid (row bitmasks)
    val lifeRows = mutableStateListOf<Int>().apply {
        repeat(16) { add(0) }
        // Seed canonical Glider at (2, 2)
        this[2] = 1 shl 3
        this[3] = 1 shl 4
        this[4] = (1 shl 2) or (1 shl 3) or (1 shl 4)
    }
    var lifeGeneration by mutableIntStateOf(0)

    // GENETIC breeder state (8 individuals, 16 step locks)
    val geneticFitness = mutableStateListOf(78, 72, 65, 60, 54, 48, 42, 36)
    val geneticRatings = mutableStateListOf(80, 65, 50, 50, 45, 40, 35, 30)
    var selectedGeneticIdx by mutableIntStateOf(0)
    var geneticLockMask by mutableIntStateOf(0)
    var geneticGen by mutableIntStateOf(1)

    fun lifeCell(x: Int, y: Int): Boolean {
        val cx = x.coerceIn(0, 15)
        val cy = y.coerceIn(0, 15)
        return ((lifeRows[cy] ushr cx) and 1) != 0
    }

    fun aliveCellCount(): Int {
        var cnt = 0
        for (y in 0 until 16) cnt += Integer.bitCount(lifeRows[y] and 0xFFFF)
        return cnt
    }

    fun isStepLocked(step: Int): Boolean = ((geneticLockMask ushr (step and 15)) and 1) != 0

    fun selectMode(next: GenLabMode, trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        mode = next
        param1 = param1.coerceIn(0, next.p1Max)
        param2 = param2.coerceIn(0, next.p2Max)
        param3 = param3.coerceIn(0, next.p3Max)
        sendSysEx(WorkstationSysEx.genLabSetMode(trk, next.id, param1, param2, param3, seed))
    }

    fun updateParamsAndPreview(
        trk: Int,
        p1: Int = param1,
        p2: Int = param2,
        p3: Int = param3,
        nextSeed: Int = seed,
        sendSysEx: (ByteArray) -> Boolean,
    ) {
        param1 = p1.coerceIn(0, mode.p1Max)
        param2 = p2.coerceIn(0, mode.p2Max)
        param3 = p3.coerceIn(0, mode.p3Max)
        seed = nextSeed.coerceIn(1, 127)
        sendSysEx(WorkstationSysEx.genLabSetMode(trk, mode.id, param1, param2, param3, seed))
    }

    fun applyTonnetzTransform(op: Char, trk: Int, sendSysEx: (ByteArray) -> Boolean): TonnetzMath.Triad {
        val next = TonnetzMath.applyTransform(TonnetzMath.Triad(tonnetzRoot, tonnetzIsMinor), op)
        mode = GenLabMode.TONNTZ
        tonnetzRoot = next.rootPc
        tonnetzIsMinor = next.isMinor
        lastTonnetzOp = op.uppercaseChar()
        sendSysEx(WorkstationSysEx.genLabXyzSteer(trk, modeSel = 1, x7 = tonnetzRoot, y7 = tonnetzRule, z7 = tonnetzVoicing))
        return next
    }

    fun selectTonnetzTriad(rootPc: Int, isMinor: Boolean, trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        mode = GenLabMode.TONNTZ
        tonnetzRoot = Math.floorMod(rootPc, 12)
        tonnetzIsMinor = isMinor
        lastTonnetzOp = null
        sendSysEx(WorkstationSysEx.genLabXyzSteer(trk, modeSel = 1, x7 = tonnetzRoot, y7 = tonnetzRule, z7 = tonnetzVoicing))
    }

    fun toggleLifeCell(x: Int, y: Int, trk: Int, sendSysEx: (ByteArray) -> Boolean): Boolean {
        val cx = x.coerceIn(0, 15)
        val cy = y.coerceIn(0, 15)
        mode = GenLabMode.LIFE2
        val bit = 1 shl cx
        val nextRow = lifeRows[cy] xor bit
        lifeRows[cy] = nextRow
        sendSysEx(WorkstationSysEx.genLabLife2dToggle(trk, cx, cy))
        return (nextRow and bit) != 0
    }

    // Thin-host trigger: Conway CA evolution runs strictly in portable C11 core via op 87 ns=2 sub=4 act=1
    fun stepLifeGeneration(trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        mode = GenLabMode.LIFE2
        lifeGeneration++
        sendSysEx(WorkstationSysEx.genLabLife2dStepGen(trk))
    }

    fun resetLifeGrid(trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        mode = GenLabMode.LIFE2
        for (y in 0 until 16) lifeRows[y] = 0
        lifeRows[2] = 1 shl 3
        lifeRows[3] = 1 shl 4
        lifeRows[4] = (1 shl 2) or (1 shl 3) or (1 shl 4)
        lifeGeneration = 0
        sendSysEx(WorkstationSysEx.genLabLife2dReset(trk))
    }

    // Thin-host trigger: Genetic fitness & breeding run strictly in portable C11 core via op 87 ns=2 sub=5 act=0
    fun evolveGenetic(trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        mode = GenLabMode.GENET
        geneticGen = (geneticGen % 32) + 1
        sendSysEx(WorkstationSysEx.genLabGeneticEvolve(trk))
    }

    fun toggleGeneticStepLock(step: Int, trk: Int, sendSysEx: (ByteArray) -> Boolean): Boolean {
        val s = step and 15
        mode = GenLabMode.GENET
        val bit = 1 shl s
        geneticLockMask = geneticLockMask xor bit
        sendSysEx(WorkstationSysEx.genLabGeneticToggleLock(trk, s))
        return (geneticLockMask and bit) != 0
    }

    fun setGeneticRating(index: Int, rating: Int, trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        val idx = index.coerceIn(0, 7)
        val r = rating.coerceIn(0, 100)
        mode = GenLabMode.GENET
        selectedGeneticIdx = idx
        geneticRatings[idx] = r
        sendSysEx(WorkstationSysEx.genLabGeneticSetRating(trk, idx, r))
    }

    fun preview(trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        sendSysEx(WorkstationSysEx.genLabSetMode(trk, mode.id, param1, param2, param3, seed))
    }

    fun printToStep(trk: Int, sendSysEx: (ByteArray) -> Boolean) {
        sendSysEx(WorkstationSysEx.genLabPrintToStep(trk))
    }
}

/**
 * Interactive `G3:GEN LAB` generative sequencer touch surface (`ED_CRV op 87 ns=2 sub=2..6`).
 * Embeddable inside `Pads4x4View` / `StepStrip16View` quick overlay or Sound Lab.
 */
@Composable
fun GenLabInteractiveCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    theme: Theme? = null,
    controller: GenLabControllerState = remember { GenLabControllerState(GenLabMode.fromId(ui.genLabModeIdx)) },
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    val accent = theme?.led?.color ?: Palette.sheetAccent
    val cyan = Color(0xFF3EE8C8)
    val violet = Color(0xFFA855F7)

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(14.dp))
            .padding(10.dp)
            .testTag("genlab-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header + Track badge + Run Mode + FL-GEN-EDIT + Preview / Print -> Step + Close
        var runMode by remember(trk) { mutableIntStateOf(0) } // 0=PRINT, 1=LIVE, 2=AUTO-S
        var showGenEdit by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            BasicText(
                "GEN LAB PRO · T${trk + 1}",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(10f),
                    letterSpacing = dsp(0.5f),
                    color = cyan,
                ),
            )
            Spacer(Modifier.weight(1f))
            GenLabActionPill(listOf("PRINT", "LIVE", "AUTO-S")[runMode], Palette.sheetRaised, cyan, "genlab-runmode") {
                runMode = (runMode + 1) % 3
                feed.sysexToFirmware(
                    WorkstationSysEx.genUnifiedSetTrk(trk, controller.mode.id, runMode, controller.param1, controller.param2, controller.param3, controller.seed),
                )
            }
            GenLabActionPill("EDIT", if (showGenEdit) violet else Palette.sheetRaised, if (showGenEdit) Color.White else Palette.sheetText, "genlab-edit") {
                showGenEdit = !showGenEdit
            }
            GenLabActionPill("PREVIEW", Palette.sheetRaised, Palette.sheetText, "genlab-preview") {
                controller.preview(trk) { feed.sysexToFirmware(it) }
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                feed.toast.show("GEN LAB: Preview ${controller.mode.shortLabel}", ToastCenter.Tone.NEUTRAL, 1.3)
            }
            GenLabActionPill("PRINT → STEP", accent, Palette.sheetBackground, "genlab-print") {
                controller.printToStep(trk) { feed.sysexToFirmware(it) }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                feed.toast.show("Printed ${controller.mode.shortLabel} → T${trk + 1}", ToastCenter.Tone.OK, 1.5)
            }
            if (onClose != null) {
                GenLabActionPill("✕", Palette.sheetRaised, Palette.sheetMuted2, "genlab-close") {
                    onClose()
                }
            }
        }

        if (showGenEdit) {
            com.quixotic7.remotefm1.ui.faceplate.deck.UniversalGenEditorSheet(
                trk = trk,
                initialTab = when (controller.mode) {
                    GenLabMode.QUAD, GenLabMode.LIFE2 -> 1
                    GenLabMode.SERIS, GenLabMode.AWAKE, GenLabMode.POLY -> 2
                    else -> 0
                },
                initialEng = controller.mode.id,
                feed = feed,
                accent = cyan,
                onClose = { showGenEdit = false },
            )
        }

        // Category filter pills + scrollable 40-engine selector strip (GRIDS .. POLY)
        var familyFilter by remember { mutableStateOf(GenLabFamily.ALL) }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (fam in GenLabFamily.entries) {
                val active = familyFilter == fam
                Box(
                    Modifier
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) violet else Palette.sheetRaised)
                        .border(1.dp, if (active) violet else Palette.sheetBorder, RoundedCornerShape(6.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { familyFilter = fam }
                        .padding(horizontal = 7.dp)
                        .testTag("genlab-family-${fam.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        fam.label,
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(8f), color = if (active) Color.White else Palette.sheetMuted2),
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("genlab-mode-strip"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val shown = if (familyFilter == GenLabFamily.ALL) GenLabMode.entries else GenLabMode.entries.filter { it.family == familyFilter }
            for (m in shown) {
                val selected = controller.mode == m
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) cyan else Palette.sheetRaised)
                        .border(1.dp, if (selected) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            ui.genLabModeIdx = m.id
                            if (m.isLiveTessera) {
                                feed.sysexToFirmware(
                                    WorkstationSysEx.genUnifiedSetTrk(trk, m.id, 1, controller.param1, controller.param2, controller.param3, controller.seed),
                                )
                            } else {
                                controller.selectMode(m, trk) { feed.sysexToFirmware(it) }
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("genlab-mode-${m.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        m.shortLabel,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9f),
                            color = if (selected) Color(0xFF0A1014) else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        // Mode-specific interactive surface
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (controller.mode) {
                GenLabMode.TONNTZ -> TonnetzLatticeSection(controller, trk, feed, cyan, violet)
                GenLabMode.LIFE2 -> Life2dGridSection(controller, trk, feed, cyan)
                GenLabMode.GENET -> GeneticBreederSection(controller, trk, feed, accent, cyan)
                GenLabMode.MAPEL -> MapElitesGridSection(controller, trk, feed, cyan, violet)
                else -> GenericGenLabParamsSection(controller, trk, feed, cyan)
            }
        }
    }
}

@Composable
private fun TonnetzLatticeSection(
    controller: GenLabControllerState,
    trk: Int,
    feed: PanelFeed,
    cyan: Color,
    violet: Color,
) {
    val activeTriad = TonnetzMath.Triad(controller.tonnetzRoot, controller.tonnetzIsMinor)
    val activePcs = activeTriad.pitchClasses.toSet()

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            "TONNETZ TRIAD: ${activeTriad.label}" +
                (controller.lastTonnetzOp?.let { " ($it)" } ?: ""),
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = cyan),
        )
        BasicText(
            "Rule ${controller.tonnetzRule} · Voic ${controller.tonnetzVoicing}",
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = Palette.sheetMuted2),
        )
    }

    // Interactive Neo-Riemannian P / L / R / N / S / H transform buttons
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (op in TonnetzMath.OPS) {
            val previewNext = TonnetzMath.applyTransform(activeTriad, op)
            val isLast = controller.lastTonnetzOp == op
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isLast) violet else Palette.sheetRaised)
                    .border(1.dp, if (isLast) violet else Palette.sheetBorder, RoundedCornerShape(8.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        controller.applyTonnetzTransform(op, trk) { feed.sysexToFirmware(it) }
                    }
                    .testTag("genlab-tonnetz-op-$op"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "$op → ${previewNext.label}",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(8.5f),
                        color = if (isLast) Color.White else Palette.sheetText,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(9f)),
                )
            }
        }
    }

    // 2x6 Interactive Triad Lattice (Row 0: Major triads along Fifths/Chromatic, Row 1: Minor triads)
    val fifthsOrder = listOf(0, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10, 5)
    for ((rowIdx, isMin) in listOf(0 to false, 1 to true)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (col in 0 until 12) {
                val pc = fifthsOrder[(col + rowIdx * 3) % 12]
                val triad = TonnetzMath.Triad(pc, isMin)
                val isSelected = controller.tonnetzRoot == pc && controller.tonnetzIsMinor == isMin
                val sharesTone = pc in activePcs
                Box(
                    Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                isSelected -> cyan
                                sharesTone -> violet.copy(alpha = 0.25f)
                                else -> Palette.sheetRaised
                            }
                        )
                        .border(
                            1.dp,
                            when {
                                isSelected -> cyan
                                sharesTone -> violet.copy(alpha = 0.7f)
                                else -> Palette.sheetBorder
                            },
                            RoundedCornerShape(6.dp),
                        )
                        .clickable(remember { MutableInteractionSource() }, null) {
                            controller.selectTonnetzTriad(pc, isMin, trk) { feed.sysexToFirmware(it) }
                        }
                        .testTag("genlab-tonnetz-cell-${pc}-${if (isMin) "m" else "M"}"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        triad.label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(8f),
                            color = if (isSelected) Color(0xFF0A1014) else Palette.sheetText,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(8.5f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun Life2dGridSection(
    controller: GenLabControllerState,
    trk: Int,
    feed: PanelFeed,
    cyan: Color,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            "LIFE 2D · GEN ${controller.lifeGeneration} · ${controller.aliveCellCount()} ALIVE",
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = cyan),
        )
        Spacer(Modifier.weight(1f))
        GenLabActionPill("STEP GEN", cyan, Color(0xFF0A1014), "genlab-life-step") {
            controller.stepLifeGeneration(trk) { feed.sysexToFirmware(it) }
        }
        GenLabActionPill("RESET", Palette.sheetRaised, Palette.sheetText, "genlab-life-reset") {
            controller.resetLifeGrid(trk) { feed.sysexToFirmware(it) }
        }
    }

    // 16x16 Interactive Cellular Automata Grid
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0B0E14))
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
            .padding(4.dp)
            .testTag("genlab-life-grid"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (y in 0 until 16) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (x in 0 until 16) {
                    val alive = controller.lifeCell(x, y)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (alive) cyan else Color.White.copy(alpha = 0.07f))
                            .clickable(remember(x, y) { MutableInteractionSource() }, null) {
                                controller.toggleLifeCell(x, y, trk) { feed.sysexToFirmware(it) }
                            }
                            .testTag("genlab-life-cell-$x-$y"),
                    )
                }
            }
        }
    }
}

@Composable
private fun GeneticBreederSection(
    controller: GenLabControllerState,
    trk: Int,
    feed: PanelFeed,
    accent: Color,
    cyan: Color,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            "GENETIC GEN ${controller.geneticGen} · IND #${controller.selectedGeneticIdx + 1}",
            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(9.5f), color = accent),
        )
        Spacer(Modifier.weight(1f))
        GenLabActionPill("EVOLVE +1", accent, Palette.sheetBackground, "genlab-genetic-evolve") {
            controller.evolveGenetic(trk) { feed.sysexToFirmware(it) }
        }
    }

    // 8-individual fitness bar selector
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0B0E14))
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (i in 0 until 8) {
            val fit = controller.geneticFitness[i].coerceIn(10, 100)
            val sel = controller.selectedGeneticIdx == i
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(remember(i) { MutableInteractionSource() }, null) {
                        controller.selectedGeneticIdx = i
                    }
                    .testTag("genlab-genetic-ind-$i"),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(fit / 100f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (sel) cyan else accent.copy(alpha = 0.72f))
                        .border(1.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape(3.dp)),
                )
            }
        }
    }

    // Rating slider for selected individual (sub=5, act=2)
    val curRating = controller.geneticRatings[controller.selectedGeneticIdx]
    DeckSliderRow(
        title = "Rating #${controller.selectedGeneticIdx + 1}",
        value = curRating.coerceIn(0, 100),
        range = 0f..100f,
        display = "$curRating%",
        accent = cyan,
        tag = "genlab-genetic-rating",
        defaultValue = 50,
    ) { next ->
        if (next != curRating) {
            controller.setGeneticRating(controller.selectedGeneticIdx, next, trk) { feed.sysexToFirmware(it) }
        }
    }

    // 16 Step-Lock toggle pills (sub=5, act=1)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (s in 0 until 16) {
            val locked = controller.isStepLocked(s)
            Box(
                Modifier
                    .weight(1f)
                    .height(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (locked) Palette.orange else Palette.sheetRaised)
                    .border(1.dp, if (locked) Palette.orange else Palette.sheetBorder, RoundedCornerShape(4.dp))
                    .clickable(remember(s) { MutableInteractionSource() }, null) {
                        controller.toggleGeneticStepLock(s, trk) { feed.sysexToFirmware(it) }
                    }
                    .testTag("genlab-lock-$s"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "${s + 1}",
                    style = TextStyle(
                        fontFamily = RfmFonts.mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(7.5f),
                        color = if (locked) Color(0xFF0A1014) else Palette.sheetMuted2,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MapElitesGridSection(
    controller: GenLabControllerState,
    trk: Int,
    feed: PanelFeed,
    cyan: Color,
    violet: Color,
) {
    val selDens = controller.param1.coerceIn(0, 5)
    val selSync = controller.param2.coerceIn(0, 5)
    BasicText(
        "MAP-ELITES 6×6 · DENS $selDens × SYNC $selSync (Mouret & Clune 2015)",
        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = cyan),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0B0E14))
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
            .padding(4.dp)
            .testTag("genlab-mapel-grid"),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (sy in 5 downTo 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (dx in 0..5) {
                    val active = dx == selDens && sy == selSync
                    Box(
                        Modifier
                            .weight(1f)
                            .height(22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) cyan else violet.copy(alpha = 0.14f + (dx + sy) * 0.03f))
                            .border(1.dp, if (active) Color.White else Palette.sheetBorder, RoundedCornerShape(4.dp))
                            .clickable(remember(dx, sy) { MutableInteractionSource() }, null) {
                                controller.updateParamsAndPreview(trk, p1 = dx, p2 = sy, p3 = controller.param3.coerceIn(16, 127)) {
                                    feed.sysexToFirmware(it)
                                }
                            }
                            .testTag("genlab-mapel-$dx-$sy"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "$dx,$sy",
                            style = TextStyle(
                                fontFamily = RfmFonts.mono,
                                fontSize = dsp(7.5f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                        )
                    }
                }
            }
        }
    }
    GenLabParamSlider("ITERS", controller.param3.coerceIn(16, 127), 127, cyan, "genlab-mapel-iters", min = 16) { v ->
        controller.updateParamsAndPreview(trk, p1 = selDens, p2 = selSync, p3 = v) { feed.sysexToFirmware(it) }
    }
    GenLabParamSlider("SEED", controller.seed, 127, Palette.sheetAccent, "genlab-seed", min = 1) { v ->
        controller.updateParamsAndPreview(trk, nextSeed = v) { feed.sysexToFirmware(it) }
    }
}

@Composable
private fun GenericGenLabParamsSection(
    controller: GenLabControllerState,
    trk: Int,
    feed: PanelFeed,
    cyan: Color,
) {
    val m = controller.mode
    BasicText(
        "${m.shortLabel} · ${m.title}",
        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = cyan),
    )
    GenLabParamSlider(m.p1Label, controller.param1, m.p1Max, cyan, "genlab-p1") { v ->
        controller.updateParamsAndPreview(trk, p1 = v) { feed.sysexToFirmware(it) }
    }
    GenLabParamSlider(m.p2Label, controller.param2, m.p2Max, cyan, "genlab-p2") { v ->
        controller.updateParamsAndPreview(trk, p2 = v) { feed.sysexToFirmware(it) }
    }
    GenLabParamSlider(m.p3Label, controller.param3, m.p3Max, cyan, "genlab-p3") { v ->
        controller.updateParamsAndPreview(trk, p3 = v) { feed.sysexToFirmware(it) }
    }
    GenLabParamSlider("SEED", controller.seed, 127, Palette.sheetAccent, "genlab-seed", min = 1) { v ->
        controller.updateParamsAndPreview(trk, nextSeed = v) { feed.sysexToFirmware(it) }
    }
}

@Composable
private fun GenLabParamSlider(
    label: String,
    value: Int,
    max: Int,
    accent: Color,
    tag: String,
    min: Int = 0,
    onChange: (Int) -> Unit,
) {
    val hi = max.coerceAtLeast(min + 1)
    DeckSliderRow(
        title = label,
        value = value.coerceIn(min, hi),
        range = min.toFloat()..hi.toFloat(),
        display = "$value",
        accent = accent,
        tag = tag,
        onChange = onChange,
    )
}

@Composable
private fun GenLabActionPill(
    label: String,
    bg: Color,
    fg: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(7.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(8.5f), color = fg),
            maxLines = 1,
        )
    }
}
