// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.30 Algorithmic DSL Floating Drawer: FL-SCRIPT (73-engine declarative patch DSL)
// + SYNTH-DSL (Glicol/Faust-mini live-coding float32 DSP graph inside #63 USER DSP).
// Thin-host compliant: ZERO parsing/DSP logic in Kotlin; delegates strictly to core via PanelFeed.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.theme.RfmFonts

internal val FL_SCRIPT_TEMPLATES: List<Pair<String, String>> = listOf(
    "WASSERSTEIN" to """
        patch "NEON CATHEDRAL" {
          engine WASSERSTEIN
          e0 = 1; e1 = 4; e2 = 42%; e7 = 90%
          env attack=35ms decay=420ms sustain=78% release=680ms
          filter type=LP cutoff=72% res=35% env=+40%
          smat LFO1 -> E3 +38%
          fx1 SHFDN a=48 b=62 c=74 mix=34%
          fx2 NWDF model=TAPE b=48 c=64 mix=28%
        }
    """.trimIndent(),
    "VA PRO" to """
        patch "ANALOG REESE" {
          engine VA_PRO
          e0 = 48; e1 = 68; e4 = 72
          env attack=4ms decay=220ms sustain=74% release=180ms
          filter type=LP cutoff=64% res=42% env=+36%
          fx1 NWDF model=NEVE b=58 c=52 mix=46%
        }
    """.trimIndent(),
    "MORPHO-RD" to """
        patch "LIVING TORUS" {
          engine MORPHO-RD
          e0 = 0; e1 = 68; e2 = 54; e3 = 64; e4 = 76; e7 = 94
          env attack=280ms decay=600ms sustain=92% release=850ms
          fx1 SHFDN a=52 b=58 c=76 mix=38%
          fx2 SPRNG a=44 b=52 c=62 mix=24%
        }
    """.trimIndent(),
    "PIANO-PM" to """
        patch "CONCERT HALL" {
          engine PIANO-PM
          e0 = 0; e2 = 64; e4 = 72
          env attack=2ms decay=900ms sustain=18% release=420ms
          fx1 SPRNG a=36 b=60 c=58 mix=28%
          reverb = 44%
        }
    """.trimIndent(),
)

internal val SYNTH_DSL_TEMPLATES: List<Pair<String, String>> = listOf(
    "SAW FOLD" to "saw(f0) * 0.65 + tri(f0 * 0.5) * 0.35 >> fold(1.0 + p1 * 3.5) >> lpf(220 + env * 3600 * (0.2 + p2), 0.25 + p3 * 0.6) >> tanh(1.1 + p4 * 1.8) * env * vel",
    "PM BELL" to "pm(f0, sin(f0 * (1.0 + p1 * 3.0)) * (0.5 + p2 * 3.0) * env) >> lpf(380 + p3 * 4800, 0.2) >> tanh(1.05 + p4) * env * vel",
    "ACID 303" to "saw(f0) >> lpf(140 + env * 4200 * (0.15 + p2) + p1 * 900, 0.55 + p3 * 0.40) >> tanh(1.4 + p4 * 2.4) * env * vel",
    "COMB PLUCK" to "(noise() * 0.7 + saw(f0) * 0.3) >> comb(1000.0 / (f0 + 1.0), 0.65 + p2 * 0.30) >> lpf(400 + p3 * 4400, 0.22) * env * vel",
)

private val FL_CHIPS = listOf("engine ", "env attack=20ms release=300ms", "filter type=LP cutoff=70%", "smat LFO1 -> CUT +35%", "fx1 SHFDN mix=34%", "fx2 NWDF model=TAPE mix=28%", "rand(20, 90)")
private val SYNTH_CHIPS = listOf(" >> ", "saw(f0)", "sin(f0)", "tri(f0 * 0.5)", "noise()", "pm(f0, 1.5)", "lpf(1200, 0.4)", "fold(2.0)", "tanh(1.6)", "comb(2.0, 0.7)", " * env * vel")

internal fun parseDslResponse(raw: String): Pair<Boolean, String> = when {
    raw.startsWith("OK:") -> true to "Compiled OK (${raw.removePrefix("OK:")})"
    raw.startsWith("ERR:") -> false to raw.removePrefix("ERR:")
    else -> false to raw
}

@Composable
internal fun DslScriptDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val pal = LocalDeckTheme.current
    val context = LocalContext.current
    var mode by remember { mutableIntStateOf(0) } // 0 = FL-SCRIPT, 1 = SYNTH-DSL
    var flCode by remember { mutableStateOf(FL_SCRIPT_TEMPLATES.first().second) }
    var sdslCode by remember { mutableStateOf(SYNTH_DSL_TEMPLATES.first().second) }
    var statusText by remember { mutableStateOf("Ready · Edit script and tap COMPILE & PLAY") }
    var statusOk by remember { mutableStateOf(true) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val txt = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }.orEmpty()
            if (txt.isNotBlank()) {
                if (mode == 0) flCode = txt else sdslCode = txt
                statusOk = true; statusText = "Loaded ${txt.length} chars"
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val txt = if (mode == 0) flCode else sdslCode
            context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
            statusOk = true; statusText = "Saved script"
        }
    }

    DeckCard(modifier = Modifier.fillMaxWidth().testTag("dsl-script-card")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText(
                "ALGORITHMIC DSL · T${trk + 1}",
                style = TextStyle(color = pal.textPrimary, fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = 14.sp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeckMiniBtn("FL-SCRIPT (73 ENG)", "dsl-mode-patch", active = mode == 0, accent = accent) { mode = 0 }
                DeckMiniBtn("SYNTH-DSL (LIVE)", "dsl-mode-synth", active = mode == 1, accent = Color(0xFF2DD4BF)) { mode = 1 }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Curated templates
        val templates = if (mode == 0) FL_SCRIPT_TEMPLATES else SYNTH_DSL_TEMPLATES
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            templates.forEach { (label, body) ->
                DeckMiniBtn(label, "dsl-tmpl-$label", active = false, accent = accent) {
                    if (mode == 0) flCode = body else sdslCode = body
                    statusOk = true; statusText = "Template: $label"
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Code editor box
        val code = if (mode == 0) flCode else sdslCode
        Box(
            Modifier
                .fillMaxWidth()
                .height(142.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(pal.oled)
                .border(1.dp, if (statusOk) pal.border else Color(0xFFFF5E5E), RoundedCornerShape(8.dp))
                .padding(10.dp),
        ) {
            BasicTextField(
                value = code,
                onValueChange = { if (mode == 0) flCode = it else sdslCode = it },
                textStyle = TextStyle(color = pal.textPrimary, fontFamily = RfmFonts.mono, fontSize = 12.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth().testTag("dsl-code-editor"),
            )
        }

        Spacer(Modifier.height(6.dp))

        // Quick-insert token chips
        val chips = if (mode == 0) FL_CHIPS else SYNTH_CHIPS
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            chips.forEach { tok ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(pal.bay)
                        .border(1.dp, pal.border, RoundedCornerShape(5.dp))
                        .clickable {
                            if (mode == 0) flCode = if (flCode.endsWith("\n")) "$flCode$tok" else "$flCode\n$tok"
                            else sdslCode += tok
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                ) {
                    BasicText(tok.trim(), style = TextStyle(color = pal.textPrimary, fontFamily = RfmFonts.mono, fontSize = 10.sp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Status banner + action buttons
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckMiniBtn("COMPILE & PLAY", "dsl-compile-btn", active = true, accent = accent, modifier = Modifier.weight(1.4f)) {
                val raw = if (mode == 0) feed.dslEvalPatch(trk, flCode) else feed.dslCompileSynth(trk, sdslCode)
                val (ok, msg) = parseDslResponse(raw)
                statusOk = ok
                statusText = msg
            }
            DeckMiniBtn("LOAD", "dsl-load-btn", active = false, accent = accent, modifier = Modifier.weight(0.7f)) {
                openLauncher.launch(arrayOf("text/*", "*/*"))
            }
            DeckMiniBtn("SAVE", "dsl-save-btn", active = false, accent = accent, modifier = Modifier.weight(0.7f)) {
                saveLauncher.launch(if (mode == 0) "patch.flp" else "graph.fldsp")
            }
        }

        Spacer(Modifier.height(6.dp))

        BasicText(
            statusText,
            style = TextStyle(
                color = if (statusOk) Color(0xFF2DD4BF) else Color(0xFFFF6B6B),
                fontFamily = RfmFonts.mono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier.testTag("dsl-status-banner"),
        )
    }
}
