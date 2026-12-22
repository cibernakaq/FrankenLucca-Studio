// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.24 Sound Lab Additions:
//   - Live Bytebeat RPN Expression Compiler/Editor (ED_CRV op 94 sub 4 -> #80 BYTEBEAT USER EXP)
//   - Offline Lightweight TTS Panel (Chotu-TTS EN + Piper/MeloTTS ES -> 16-bit WAV Vocoder/Sample buffer)
package com.quixotic7.remotefm1.ui.faceplate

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.quixotic7.remotefm1.ai.OfflineTtsSynthesizer
import com.quixotic7.remotefm1.ai.TtsModelEngine
import com.quixotic7.remotefm1.folder.Fs
import com.quixotic7.remotefm1.folder.RemoteFolderHost
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.min

private val BYTEBEAT_PRESET_EXPRS = listOf(
    "42 Melody" to "t*((t>>12|t>>8)&63&t>>4)",
    "Sierpinski" to "(t&(t>>5))*2+(t&255)>>1",
    "Acid Byte" to "(t*(1+(t>>8&5)))^((t>>3)+64)",
    "Bell Chime" to "((t*3)^(t*5))>>2",
    "Float Sin" to "sin(t*2)*64+tri(t)*48",
    "Ternary Gate" to "(t&256)?(t*(3+(a>>5))):(t>>2)",
)

private val BYTEBEAT_OUT_MODES = listOf("BYTE", "SBYTE", "FLOAT")
private val BYTEBEAT_CLK_MODES = listOf("KEY", "LOCK", "11K", "SYNC")

@Composable
fun BytebeatExprEditorCard(
    feed: PanelFeed,
    ui: FaceplateUi,
    modifier: Modifier = Modifier,
) {
    val accent = Palette.sheetAccent
    var expr by remember { mutableStateOf("t*((t>>12|t>>8)&63&t>>4)") }
    var outMode by remember { mutableIntStateOf(0) }
    var clkMode by remember { mutableIntStateOf(0) }
    var chaos by remember { mutableIntStateOf(0) }
    var seed by remember { mutableIntStateOf(42) }
    var opCount by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Vars: t, a, b, c, d • Ops: + - * / % & | ^ << >> < > == ? : • sin cos tri abs tanh") }

    LaunchedEffect(Unit) {
        // Sync active Bytebeat expression & JIANT-BYTE config when opening card
        feed.sysexToFirmware(WorkstationSysEx.encodeV525GetBytebeatExpr())
        feed.sysexToFirmware(WorkstationSysEx.encodeV527BytebeatCfgGet())
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("bytebeat-expr-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "BYTEBEAT LIVE EXPRESSION (#80 USER EXP)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = accent),
            )
            if (opCount > 0) {
                BasicText(
                    "$opCount ops",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = Palette.sheetMuted2),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((label, formula) in BYTEBEAT_PRESET_EXPRS) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(6.dp))
                        .clickable { expr = formula }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    BasicText(label, style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetText))
                }
            }
        }
        // v5.27 JIANT-BYTE: Output mode (BYTE/SBYTE/FLOAT), Clock mode (KEY/LOCK/11K/SYNC), Chaos & Seed+Mutate
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BYTEBEAT_OUT_MODES.forEachIndexed { idx, label ->
                val active = outMode == idx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else Palette.sheetRaised)
                        .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(6.dp))
                        .clickable {
                            outMode = idx
                            feed.sysexToFirmware(WorkstationSysEx.encodeV527BytebeatCfgSet(outMode, clkMode, chaos))
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("bytebeat-out-$label"),
                ) {
                    BasicText(label, style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, fontSize = dsp(10f), color = if (active) accent else Palette.sheetText))
                }
            }
            BasicText("CLK:", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(10f), color = Palette.sheetMuted2))
            BYTEBEAT_CLK_MODES.forEachIndexed { idx, label ->
                val active = clkMode == idx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else Palette.sheetRaised)
                        .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(6.dp))
                        .clickable {
                            clkMode = idx
                            feed.sysexToFirmware(WorkstationSysEx.encodeV527BytebeatCfgSet(outMode, clkMode, chaos))
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("bytebeat-clk-$label"),
                ) {
                    BasicText(label, style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, fontSize = dsp(10f), color = if (active) accent else Palette.sheetText))
                }
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Palette.sheetRaised)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(6.dp))
                    .clickable {
                        chaos = (chaos + 16) % 128
                        feed.sysexToFirmware(WorkstationSysEx.encodeV527BytebeatCfgSet(outMode, clkMode, chaos))
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("bytebeat-chaos-btn"),
            ) {
                BasicText("CHAOS $chaos", style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = Palette.sheetText))
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .clickable {
                        seed = (seed + 7) and 0x3FFF
                        feed.sysexToFirmware(WorkstationSysEx.engineSet(80))
                        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E0, 16))
                        feed.sysexToFirmware(WorkstationSysEx.encodeV527BytebeatGenerate(seed))
                        feed.sysexToFirmware(WorkstationSysEx.encodeV525GetBytebeatExpr())
                        ui.selectedEngineId = 80
                        status = "Generated seed #$seed (256-sample filtered)"
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("bytebeat-seed-btn"),
            ) {
                BasicText("SEED", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = accent))
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .clickable {
                        seed = (seed + 13) and 0x3FFF
                        feed.sysexToFirmware(WorkstationSysEx.engineSet(80))
                        feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E0, 16))
                        feed.sysexToFirmware(WorkstationSysEx.encodeV527BytebeatMutate(seed))
                        feed.sysexToFirmware(WorkstationSysEx.encodeV525GetBytebeatExpr())
                        ui.selectedEngineId = 80
                        status = "Mutated formula (seed #$seed)"
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("bytebeat-muta-btn"),
            ) {
                BasicText("MUTA", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = accent))
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Palette.sheetRaised)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            BasicTextField(
                value = expr,
                onValueChange = { expr = it.take(95) },
                singleLine = true,
                cursorBrush = SolidColor(accent),
                textStyle = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(12.5f), color = Palette.sheetText),
                modifier = Modifier.fillMaxWidth().testTag("bytebeat-expr-input"),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                status,
                Modifier.weight(1f).padding(end = 8.dp),
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(10.5f), color = Palette.sheetMuted2),
                maxLines = 2,
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.22f))
                    .border(1.dp, accent, RoundedCornerShape(8.dp))
                    .clickable {
                        val clean = expr.trim()
                        if (clean.isEmpty()) {
                            status = "Expression cannot be empty."
                        } else {
                            feed.sysexToFirmware(WorkstationSysEx.engineSet(80))
                            feed.sysexToFirmware(WorkstationSysEx.trackParamSet(WorkstationSysEx.P_E0, 16))
                            val ok = feed.sysexToFirmware(WorkstationSysEx.encodeV524BytebeatExpr(clean))
                            ui.selectedEngineId = 80
                            if (ok) opCount = clean.count { it in "+-*/%&|^<>?:~" }.coerceAtLeast(1)
                            status = if (ok) "Compiled & routed to BYTEBEAT USER EXP (P_E0=16)" else "Send failed (check core running)"
                            feed.toast.show(status, if (ok) ToastCenter.Tone.OK else ToastCenter.Tone.NEUTRAL, 1.8)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("bytebeat-compile-btn"),
            ) {
                BasicText("Compile & Play", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent))
            }
        }
    }
}

@Composable
fun OfflineTtsCard(
    feed: PanelFeed,
    ui: FaceplateUi? = null,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = Palette.sheetAccent
    val cyan = Color(0xFF3EE8C8)

    var engine by remember { mutableStateOf(TtsModelEngine.ANDROID_ES) }
    var text by remember { mutableStateOf("hola frankenlucca") }
    var pitchHz by remember { mutableFloatStateOf(155f) }
    var busy by remember { mutableStateOf(false) }
    var lastWavBytes by remember { mutableStateOf<ByteArray?>(null) }
    var lastWavKey by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Android Neural TTS (offline WAV) -> Vocoder & #54 PSOLA · Direct text -> #54 Klatt-80") }

    fun stageWavToFolder(relPath: String, bytes: ByteArray): Boolean {
        val folder = RemoteFolderHost.folder ?: return false
        return runCatching {
            folder.mkdir("data/felucca_unleashed/vocoder")
            var off = 0
            while (off < bytes.size) {
                val len = min(Fs.MAX_LEN, bytes.size - off)
                val bb = ByteBuffer.wrap(bytes, off, len)
                val rc = folder.write(relPath, if (off == 0) -1L else off.toLong(), bb, len)
                if (rc < 0) error("write rc=$rc")
                off += len
            }
            RemoteFolderHost.noteChanged()
            true
        }.getOrDefault(false)
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("offline-tts-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            "OFFLINE NEURAL TTS -> VOCODER & #54 LYRIC-VOX",
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = cyan),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (opt in TtsModelEngine.entries) {
                val active = opt == engine
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) cyan.copy(alpha = 0.22f) else Palette.sheetRaised)
                        .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(6.dp))
                        .clickable {
                            engine = opt
                            if (text == "hola frankenlucca" && opt == TtsModelEngine.ANDROID_EN) text = "hello frankenlucca"
                            if (text == "hello frankenlucca" && opt == TtsModelEngine.ANDROID_ES) text = "hola frankenlucca"
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    BasicText(
                        opt.label,
                        style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(11.5f), color = if (active) cyan else Palette.sheetText),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Palette.sheetRaised)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(120) },
                singleLine = true,
                cursorBrush = SolidColor(cyan),
                textStyle = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(12.5f), color = Palette.sheetText),
                modifier = Modifier.fillMaxWidth().testTag("offline-tts-input"),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText("Pitch", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11f), color = Palette.sheetMuted))
            for ((hz, lbl) in listOf(110f to "Low", 155f to "Mid", 220f to "High")) {
                val active = pitchHz == hz
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) accent.copy(alpha = 0.2f) else Palette.sheetRaised)
                        .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(6.dp))
                        .clickable { pitchHz = hz }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    BasicText(lbl, style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(10.5f), color = if (active) accent else Palette.sheetText))
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(cyan.copy(alpha = 0.22f))
                    .border(1.dp, cyan, RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) {
                        busy = true
                        status = "Synthesizing with Android Neural TTS…"
                        val reqKey = "${engine.name}|$pitchHz|${text.trim()}"
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val r = OfflineTtsSynthesizer.synthesizeWithAndroidTts(
                                    context = ctx,
                                    text = text,
                                    engine = engine,
                                    basePitchHz = pitchHz,
                                )
                                if (!r.ok) return@withContext Triple(r, "", false)
                                val outDir = File(ctx.filesDir, "vocoder").apply { mkdirs() }
                                val outFile = File(outDir, "tts_${engine.lang}_latest.wav")
                                outFile.writeBytes(r.wavBytes)
                                val stagedVoc = stageWavToFolder("data/felucca_unleashed/vocoder/voc_mod.wav", r.wavBytes)
                                Triple(r, outFile.name, stagedVoc)
                            }
                            busy = false
                            val r = res.first
                            if (!r.ok) {
                                status = r.errorMessage ?: r.summary
                                feed.toast.show("TTS unavailable — try Send Text (#54 HNM)", ToastCenter.Tone.BAD, 3.0)
                                return@launch
                            }
                            lastWavBytes = r.wavBytes
                            lastWavKey = reqKey
                            if (res.third) {
                                val trk = ui?.activePart?.coerceIn(0, 7) ?: 0
                                ui?.let {
                                    it.vocoderDeck = it.vocoderDeck.copy(
                                        fileLoaded = true,
                                        fileName = res.second,
                                        virtualPath = "/data/vocoder/voc_mod.wav",
                                        fmt = WorkstationSysEx.VOC_FMT_WAV,
                                    )
                                }
                                feed.sysexToFirmware(WorkstationSysEx.vocoderLoadFile(trk, "/data/vocoder/voc_mod.wav", WorkstationSysEx.VOC_FMT_WAV))
                                status = "${r.summary} -> voc_mod.wav (Vocoder ready)"
                            } else {
                                status = "${r.summary} -> vocoder/${res.second}"
                            }
                            feed.toast.show("TTS staged: voc_mod.wav", ToastCenter.Tone.OK, 2.0)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("offline-tts-render-btn"),
            ) {
                BasicText(
                    if (busy) "Rendering…" else "To Vocoder (WAV)",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                )
            }
        }
        BasicText(
            status,
            Modifier.fillMaxWidth(),
            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(10.5f), color = Palette.sheetMuted2),
            maxLines = 2,
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.2f))
                    .border(1.dp, accent, RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) {
                        val reqKey = "${engine.name}|$pitchHz|${text.trim()}"
                        val cached = if (lastWavKey == reqKey) lastWavBytes else null
                        busy = true
                        status = "Preparing Android Neural TTS for #54 PSOLA…"
                        scope.launch {
                            val pair = withContext(Dispatchers.IO) {
                                val wavBytes: ByteArray
                                var err: String? = null
                                var sum = ""
                                if (cached != null) {
                                    wavBytes = cached
                                } else {
                                    val r = OfflineTtsSynthesizer.synthesizeWithAndroidTts(
                                        context = ctx,
                                        text = text,
                                        engine = engine,
                                        basePitchHz = pitchHz,
                                    )
                                    if (!r.ok) {
                                        return@withContext Triple(null as ByteArray?, false, r.errorMessage ?: r.summary)
                                    }
                                    wavBytes = r.wavBytes
                                    sum = r.summary
                                }
                                val staged = stageWavToFolder("data/felucca_unleashed/vocoder/tts_slot.wav", wavBytes)
                                Triple(wavBytes, staged, err ?: sum)
                            }
                            busy = false
                            val bytes = pair.first
                            if (bytes == null) {
                                status = pair.third
                                feed.toast.show("TTS unavailable — try Send Text (#54 HNM)", ToastCenter.Tone.BAD, 3.0)
                                return@launch
                            }
                            val trk = ui?.activePart?.coerceIn(0, 7) ?: 0
                            feed.sysexToFirmware(WorkstationSysEx.engineSet(54))
                            if (pair.second) {
                                feed.sysexToFirmware(WorkstationSysEx.encodeV526TtsVoxLoadWav(trk))
                            }
                            ui?.selectedEngineId = 54
                            lastWavBytes = bytes
                            lastWavKey = reqKey
                            status = if (pair.second) "Loaded tts_slot.wav into #54 LYRIC-VOX (PSOLA WAV mode)" else "Switched to #54 LYRIC-VOX (HNM-6F mode)"
                            feed.toast.show(status, ToastCenter.Tone.OK, 2.2)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("offline-tts-send-engine54-btn"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "Sing WAV (#54 PSOLA)",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = accent),
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cyan.copy(alpha = 0.14f))
                    .border(1.dp, cyan.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) {
                        val trk = ui?.activePart?.coerceIn(0, 7) ?: 0
                        val lang = if (engine == TtsModelEngine.ANDROID_ES) 0 else 1
                        val clean = text.trim().ifEmpty {
                            if (lang == 0) "HOLA FRANKENLUCCA" else "HELLO FRANKENLUCCA"
                        }
                        feed.sysexToFirmware(WorkstationSysEx.engineSet(54))
                        feed.sysexToFirmware(WorkstationSysEx.encodeV526TtsVoxSetText(trk, lang, advMode = 3, speed = 60, text = clean))
                        ui?.selectedEngineId = 54
                        status = "Sent \"${clean.take(28)}\" to #54 LYRIC-VOX (HNM-6F AUTO · ${if (lang == 0) "ES" else "EN"})"
                        feed.toast.show("#54 LYRIC-VOX text updated", ToastCenter.Tone.OK, 2.0)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("offline-tts-send-klatt-btn"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "Send Text (#54 HNM)",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10.5f), color = cyan),
                )
            }
        }
    }
}
