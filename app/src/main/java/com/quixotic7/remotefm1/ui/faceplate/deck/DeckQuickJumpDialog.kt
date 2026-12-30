// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Universal Quick-Jump Palette (JUMP) & Contextual Engine Shortcuts for Studio DECK (v5.52 / 5.5.3).
// Provides 1-tap search across 61 active Insert FX, 6 DECK tabs, floating drawers, and Core 800x600 pages.
package com.quixotic7.remotefm1.ui.faceplate.deck

import com.quixotic7.remotefm1.ui.faceplate.protocol.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias
import com.quixotic7.remotefm1.ui.theme.RfmFonts

enum class QuickJumpKind(val badge: String) {
    CORE_PAGE("LCD"),
    DECK_TAB("DECK"),
    DRAWER("DRWR"),
    INSERT_FX("FX"),
}

internal data class QuickJumpEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val kind: QuickJumpKind,
    val corePageId: Int = -1,
    val deckTab: StudioDeckTab? = null,
    val drawer: StudioDeckFloatingDrawer? = null,
    val fxId: Int = -1,
)

internal object QuickJumpCatalog {
    /** Complete 61 active Insert FX catalog (#1 SOFT .. #61 DYNEQ). */
    private val FX_META: List<Triple<Int, String, String>> = listOf(
        Triple(1, "SOFT", "Soft clip analog saturation"),
        Triple(2, "HARD", "Hard clip overdrive"),
        Triple(3, "FOLD", "Triangle wavefolder"),
        Triple(4, "FUZZ", "Asymmetric fuzz drive"),
        Triple(5, "CRUSH", "Bitcrusher & sample-rate decimate"),
        Triple(6, "PHASR", "Classic 4-stage phaser"),
        Triple(7, "FLANG", "Swept comb flanger"),
        Triple(8, "CHOR", "Stereo sweep chorus"),
        Triple(9, "SFLD", "Sine wavefolder"),
        Triple(10, "RECT", "Octavia full-wave rectifier"),
        Triple(11, "HARM", "Harmonic exciter v+v²/2+v³/4"),
        Triple(12, "RING", "Sine ring modulator"),
        Triple(13, "SUB", "Schmitt-trigger sub-octave"),
        Triple(14, "SLEW", "Peak-tracking slew limiter"),
        Triple(15, "FRMT", "3-band vowel formant filter"),
        Triple(16, "TAPE", "3-SVF wandering tape roll-off"),
        Triple(17, "SPIT", "Random resonant crunch"),
        Triple(18, "JUNO", "MN3009 dual-BBD chorus I/II/I+II"),
        Triple(19, "EQ3", "3-band Linkwitz-Riley DJ EQ"),
        Triple(20, "WIDE", "4-stage allpass stereo widener"),
        Triple(21, "COMP", "Feed-forward glue compressor"),
        Triple(22, "HRTH", "Hearth warm saturation"),
        Triple(23, "FLUX", "Flux modulation drive"),
        Triple(24, "COMB", "Resonant feedback comb filter"),
        Triple(25, "SCRM", "Screaming resonant filter"),
        Triple(26, "NTCH", "Notch + shelf filter"),
        Triple(27, "APAN", "Auto-panner LFO"),
        Triple(28, "WARPS", "MI Warps cross-modulator"),
        Triple(29, "FREQS", "Quadrature Bode frequency shifter"),
        Triple(30, "PITCH", "Single-voice pitch shifter"),
        Triple(31, "PIT2", "Dual-interval pitch harmonizer"),
        Triple(32, "PHAS6", "6-stage phaser"),
        Triple(33, "DELAY", "Per-track insert delay"),
        Triple(34, "LOCMP", "Lo-fi compressor"),
        Triple(35, "VINYL", "Vinyl crackle & warp simulator"),
        Triple(36, "TWID", "4-biquad stereo decorrelator"),
        Triple(37, "TDRV", "Tessera wavefolder drive"),
        Triple(38, "OTT", "Multiband upward/downward comp"),
        Triple(39, "DSTR", "Bitcrush + fold distortion"),
        Triple(40, "PHAS8", "8-stage deep phaser"),
        Triple(41, "MAXM", "Brickwall maximizer"),
        Triple(42, "TAPE+", "Jiles-Atherton hysteresis tape"),
        Triple(43, "ROTRY", "Dual-rotor Leslie speaker"),
        Triple(44, "EXCIT", "Split-band air exciter"),
        Triple(45, "SCMP", "Sidechain ducking compressor"),
        Triple(46, "ORB360", "Binaural ITD/ILD 3D panner"),
        Triple(47, "CONVL", "UPOLS NEON convolution IR (USR1..4)"),
        Triple(48, "MBSPLT", "LR4 multiband / M-S splitter"),
        Triple(49, "NNTUBE", "12AX7 WDF triode / tape preamp"),
        Triple(50, "USER", "User DSP WASM insert"),
        Triple(51, "INHARM", "Inharmonic dispersive filter"),
        Triple(52, "P12", "Prophet-12 style hack/drive/feedback"),
        Triple(53, "OTT3B", "3-band OTT compressor w/ auto-makeup"),
        Triple(54, "914FB", "Moog 914 14-band fixed filter bank"),
        Triple(55, "SPRNG", "6-stage allpass physical spring reverb"),
        Triple(56, "NWDF", "Neural Wave Digital amp modeler"),
        Triple(57, "SHFDN", "Lossless Hadamard shimmer FDN"),
        Triple(58, "SPFRZ", "16-band spectral freeze & blur"),
        Triple(59, "HTUNE", "Scale-locked real-time auto-tune"),
        Triple(60, "DISPR", "4-32 stage allpass phase disperser (chirp punch)"),
        Triple(61, "DYNEQ", "Zero-latency 8-band SIMD dynamic EQ (resonance)"),
    )

    val DECK_TAB_ENTRIES: List<QuickJumpEntry> = listOf(
        QuickJumpEntry("tab-src", "1 · SRC / OSC", "Oscillators, engines & waveforms", "osc src engine wave macro", QuickJumpKind.DECK_TAB, deckTab = StudioDeckTab.SRC_OSC),
        QuickJumpEntry("tab-flt", "2 · FLT / EQ", "Dual filter, drive & DRAW FLT EQ", "filter flt eq draw cutoff reso", QuickJumpKind.DECK_TAB, deckTab = StudioDeckTab.FLT_EQ),
        QuickJumpEntry("tab-env", "3 · ENV", "DAHDSR, MSEG touch & 13 HYPER8 envs", "env adsr dahdsr mseg attack decay", QuickJumpKind.DECK_TAB, deckTab = StudioDeckTab.ENV),
        QuickJumpEntry("tab-mod", "4 · MOD / XYZ", "LFO, chaos, STEP8, XYZ 3D & SMAT 40", "mod lfo xyz smat matrix ring", QuickJumpKind.DECK_TAB, deckTab = StudioDeckTab.MOD_XYZ),
        QuickJumpEntry("tab-fx", "5 · FX / BUS", "62-insert FX rack, DISPR/DYNEQ, True-Peak & mixer", "fx bus insert dispr dyneq master peak lufs mixer convl", QuickJumpKind.DECK_TAB, deckTab = StudioDeckTab.FX_BUS),
        QuickJumpEntry("tab-seq", "6 · MUTATE / SEQ", "MUTATE, SEQ, Linear MIDI, Scenes & DSP/AI", "seq midi mutate scene ai npu forge dsp wasm", QuickJumpKind.DECK_TAB, deckTab = StudioDeckTab.MUTATE_SEQ),
    )

    val DRAWER_ENTRIES: List<QuickJumpEntry> = listOf(
        QuickJumpEntry("drw-vitalis", "VITALIS WT", "Spectral wavetable, WaveScan & IFFT editor", "vitalis wavetable wavescan ifft", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.VITALIS),
        QuickJumpEntry("drw-hyper8", "HYPER8 v2", "8-op FM, WaveScan & 13 DAHDSR", "hyper8 fm wavescan morph", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.HYPER8),
        QuickJumpEntry("drw-surge", "SURGE XT v2", "Dual-scene hybrid synth", "surge xt scene hybrid", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.SURGE),
        QuickJumpEntry("drw-b3", "B3 BARS", "#7 TONEWHEEL 9 drawbars, C/V & Leslie", "tonewheel b3 organ drawbar leslie", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.TONEWHEEL),
        QuickJumpEntry("drw-subharm", "SUBHARM", "#75 SUBHARM 4 independent dividers", "subharm divider subharmonic", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.SUBHARM),
        QuickJumpEntry("drw-wseq", "WSEQ", "#17 WSEQ wave sequencer", "wseq wave sequence", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.WSEQ),
        QuickJumpEntry("drw-slice", "SLICE PRO", "#13 SLICE lazy chop & RAM1..4", "slice chop sampler ram", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.SLICE_PRO),
        QuickJumpEntry("drw-seeds", "SEEDS", "#57 SEEDS 4-seed particle clouds", "seeds particle cloud morph", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.SEEDS),
        QuickJumpEntry("drw-vec", "VECTOR", "#22 VECTOR 4-corner orbit synth", "vector orbit x y", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.VECTOR_ENV),
        QuickJumpEntry("drw-vox", "VOX PRO / LYRICS", "#52 VOX PRO & #54 LYRIC-VOX", "vox lyric vocal choir singing g2p", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.VOX_PRO),
        QuickJumpEntry("drw-fauna", "FAUNA BIOLAB", "#62 FAUNA bioacoustics & species", "fauna bird mammal bioacoustic", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.FAUNA_BIOLAB),
        QuickJumpEntry("drw-modx", "MODULAR-X", "#88 MODULAR-X patchbay", "modular patch cable", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.MODULAR_X),
        QuickJumpEntry("drw-scenes", "SCENES 4x8", "Clip & Scene matrix launcher", "scene clip matrix launch", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.SCENES),
        QuickJumpEntry("drw-dspai", "DSP / AI FORGE", "UserDspWasm, NPU Studio Forge & PROBE SILICON", "npu gpu forge probe silicon wasm faust plugdata ai p4 p5 p6", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.DSP_AI),
        QuickJumpEntry("drw-a2m", "AUDIO -> MIDI", "pYIN + Basic Pitch transcription", "audio midi pitch transcribe", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.AUDIO_MIDI),
        QuickJumpEntry("drw-aiseq", "AI SEQ", "Generative C11 AI Sequencer", "ai seq generative", QuickJumpKind.DRAWER, drawer = StudioDeckFloatingDrawer.AI_SEQ),
    )

    val FX_ENTRIES: List<QuickJumpEntry> = FX_META.map { (id, name, desc) ->
        QuickJumpEntry(
            id = "fx-$id",
            title = "#$id $name",
            subtitle = desc,
            keywords = "fx insert $id $name $desc".lowercase(),
            kind = QuickJumpKind.INSERT_FX,
            fxId = id,
        )
    }

    fun allEntries(dynamicCorePages: List<CorePageSummary> = emptyList()): List<QuickJumpEntry> {
        val coreEntries = dynamicCorePages.map { pg ->
            QuickJumpEntry(
                id = "pg-${pg.pageIndex}",
                title = pg.name.ifBlank { "PAGE ${pg.pageIndex}" },
                subtitle = "Core 800×600 LCD page #${pg.pageIndex}",
                keywords = "lcd page ${pg.pageIndex} ${pg.name}".lowercase(),
                kind = QuickJumpKind.CORE_PAGE,
                corePageId = pg.pageIndex,
            )
        }
        return DECK_TAB_ENTRIES + DRAWER_ENTRIES + FX_ENTRIES + coreEntries
    }

    fun search(
        query: String,
        filterKind: QuickJumpKind? = null,
        dynamicCorePages: List<CorePageSummary> = emptyList(),
        limit: Int = 40,
    ): List<QuickJumpEntry> {
        val pool = allEntries(dynamicCorePages).let { list ->
            if (filterKind != null) list.filter { it.kind == filterKind } else list
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return pool.take(limit)
        val scored = pool.mapNotNull { entry ->
            val t = entry.title.lowercase()
            val s = entry.subtitle.lowercase()
            val k = entry.keywords
            val score = when {
                t == q -> 0
                t.startsWith(q) -> 1
                t.contains(q) -> 2
                s.contains(q) -> 3
                k.contains(q) -> 4
                else -> return@mapNotNull null
            }
            score to entry
        }
        return scored.sortedWith(compareBy({ it.first }, { it.second.title })).take(limit).map { it.second }
    }

    /** Returns 2-3 high-signal contextual shortcut chips for the active engine. */
    fun contextualChipsForEngine(engineId: Int): List<QuickJumpEntry> {
        val eid = resolveFrankenLuccaEngineAlias(engineId)
        val fxDispr = FX_ENTRIES.first { it.fxId == 60 }
        val fxDyneq = FX_ENTRIES.first { it.fxId == 61 }
        return when (eid) {
            7 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-b3" }, fxDyneq)
            13 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-slice" }, fxDispr)
            17 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-wseq" }, fxDyneq)
            22 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-vec" }, fxDyneq)
            52, 54 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-vox" }, fxDyneq)
            53 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-surge" }, fxDyneq)
            55 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-hyper8" }, fxDispr)
            57 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-seeds" }, fxDyneq)
            59 -> listOf(fxDispr, fxDyneq)
            61 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-vitalis" }, fxDispr)
            62 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-fauna" }, fxDyneq)
            63 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-dspai" }, fxDyneq)
            75 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-subharm" }, fxDispr)
            88 -> listOf(DRAWER_ENTRIES.first { it.id == "drw-modx" }, fxDispr)
            else -> listOf(fxDispr, fxDyneq, DRAWER_ENTRIES.first { it.id == "drw-dspai" })
        }
    }
}

@Composable
internal fun DeckQuickJumpDialog(
    dynamicCorePages: List<CorePageSummary>,
    accent: Color,
    onDismiss: () -> Unit,
    onSelect: (QuickJumpEntry) -> Unit,
) {
    val pal = LocalDeckTheme.current
    var query by remember { mutableStateOf("") }
    var filterIdx by remember { mutableIntStateOf(0) }
    val filterKind = when (filterIdx) {
        1 -> QuickJumpKind.INSERT_FX
        2 -> QuickJumpKind.DRAWER
        3 -> QuickJumpKind.CORE_PAGE
        else -> null
    }
    val matches = remember(query, filterKind, dynamicCorePages) {
        QuickJumpCatalog.search(query, filterKind, dynamicCorePages, limit = 48)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 640.dp)
                .fillMaxWidth(0.88f)
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(pal.bay)
                .border(1.5.dp, accent.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                .padding(12.dp)
                .testTag("deck-quick-jump-dialog"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    "QUICK JUMP · 61 FX / DECK / 185 LCD",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = accent),
                )
                DeckMiniBtn("CLOSE", "qj-close", active = false, accent = accent, onClick = onDismiss)
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(pal.oled)
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (query.isEmpty()) {
                    BasicText(
                        "Search dispr, dyneq, tube, wavescan, npu, b3...",
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(12f), color = pal.textMuted),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(12f), color = pal.textPrimary),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth().testTag("qj-search-input"),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL", "FX (61)", "DRAWERS", "LCD").forEachIndexed { idx, lbl ->
                    DeckMiniBtn(lbl, "qj-filter-$idx", active = filterIdx == idx, accent = accent) {
                        filterIdx = idx
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(matches, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(pal.rackMid)
                            .border(1.dp, pal.border.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .clickable {
                                onSelect(entry)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("qj-item-${entry.id}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                entry.title,
                                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textPrimary),
                                maxLines = 1,
                            )
                            BasicText(
                                entry.subtitle,
                                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = pal.textMuted),
                                maxLines = 1,
                            )
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            BasicText(
                                entry.kind.badge,
                                style = TextStyle(fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = dsp(9f), color = accent),
                            )
                        }
                    }
                }
            }
        }
    }
}
