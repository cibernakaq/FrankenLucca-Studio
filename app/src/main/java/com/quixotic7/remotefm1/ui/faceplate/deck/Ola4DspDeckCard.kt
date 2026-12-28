// SPDX-License-Identifier: GPL-3.0-only
// Ola 4+5+6 DSP Deck Card: WaveScan (#55/#61), TUBE RACK (+4 HellRaiser macros),
// DUELL VA, Additive 64/256/512, Ambisonics FOA/VBAP, 3D FEM Cavities & MOSAIC Embeddings.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

object Ola4DspSysEx {
    private fun frame(vararg data: Int): ByteArray {
        val out = ByteArray(data.size + 7)
        out[0] = 0xF0.toByte(); out[1] = 0x7D; out[2] = 0x46; out[3] = 0x4C
        out[4] = WorkstationSysEx.CMD_C; out[5] = 94
        for (i in data.indices) out[6 + i] = (data[i] and 0x7F).toByte()
        out[out.size - 1] = 0xF7.toByte()
        return out
    }

    fun waveScanCfg(targetVtl: Boolean, trk: Int, enabled: Boolean, pos: Int, modAmt: Int): ByteArray =
        frame(46, trk and 7, if (targetVtl) 1 else 0, 0, if (enabled) 1 else 0, pos and 127, (modAmt + 64).coerceIn(0, 127))

    fun tubeMacro(trk: Int, macro: Int, amt: Int): ByteArray =
        frame(47, trk and 7, 1, macro and 3, amt and 127)

    fun duellVa(trk: Int, enabled: Boolean, selfOsc: Int, wavefold: Int, bassGuard: Int, unisonN: Int, detune: Int): ByteArray =
        frame(48, trk and 7, if (enabled) 1 else 0, selfOsc and 127, wavefold and 127, bassGuard and 127, unisonN.coerceIn(1, 5), detune and 127)

    fun additiveDensity(trk: Int, mode: Int): ByteArray =
        frame(49, trk and 7, mode.coerceIn(0, 2))

    fun spatialMode(trk: Int, mode: Int, az: Int = 64, el: Int = 64): ByteArray =
        frame(50, trk and 7, mode.coerceIn(0, 3), az and 127, el and 127)

    fun femCavity(trk: Int, enabled: Boolean, cavId: Int, scale: Int = 64, damp: Int = 64, mix: Int = 64): ByteArray =
        frame(51, trk and 7, if (enabled) 1 else 0, cavId.coerceIn(0, 5), scale and 127, damp and 127, mix and 127)

    fun mosaicEmbedStatus(): ByteArray = frame(52, 0)
    fun mosaicEmbedReset(): ByteArray = frame(52, 1)
}

private val FEM_LABELS = listOf("OFF", "VIOLIN", "DREAD", "BELL", "ORGAN", "HALL", "MARIMBA")
private val SPATIAL_LABELS = listOf("STD", "FOA", "VBAP", "HOA2")

@Composable
fun Ola4DspDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    var wsTargetVtl by remember { mutableStateOf(true) }
    var wsOn by remember { mutableStateOf(false) }
    var wsPos by remember { mutableIntStateOf(0) }
    var activeMacro by remember { mutableIntStateOf(-1) }
    var addMode by remember { mutableIntStateOf(0) }
    var duellOn by remember { mutableStateOf(false) }
    var duellUni by remember { mutableIntStateOf(1) }
    var spatialMode by remember { mutableIntStateOf(0) }
    var spatAz by remember { mutableIntStateOf(64) }
    var spatEl by remember { mutableIntStateOf(64) }
    var femIdx by remember { mutableIntStateOf(0) }
    var femSize by remember { mutableIntStateOf(64) }
    var femDamp by remember { mutableIntStateOf(64) }
    var femMix by remember { mutableIntStateOf(64) }
    var mosaicStatus by remember { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.bay)
            .border(1.dp, pal.border, RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            "WAVE SCAN · TUBE RACK · DUELL VA · ADD 512 · FOA/FEM",
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = pal.textAccent(accent)),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckMiniBtn(if (wsTargetVtl) "VTL" else "H8", "ola4-wstgt", active = wsOn, accent = accent) {
                wsTargetVtl = !wsTargetVtl
                feed.sysexToFirmware(Ola4DspSysEx.waveScanCfg(wsTargetVtl, trk, wsOn, wsPos, 32))
            }
            DeckMiniBtn(if (wsOn) "WSCAN: ON" else "WSCAN: OFF", "ola4-wscan", active = wsOn, accent = accent) {
                wsOn = !wsOn
                feed.sysexToFirmware(Ola4DspSysEx.waveScanCfg(wsTargetVtl, trk, wsOn, wsPos, 32))
            }
            DeckMiniBtn("POS $wsPos", "ola4-wpos", active = wsOn, accent = accent) {
                wsPos = (wsPos + 32) % 128
                feed.sysexToFirmware(Ola4DspSysEx.waveScanCfg(wsTargetVtl, trk, wsOn, wsPos, 32))
            }
            DeckMiniBtn(listOf("64P", "256P", "512P")[addMode], "ola4-add", active = addMode > 0, accent = accent) {
                addMode = (addMode + 1) % 3
                feed.sysexToFirmware(Ola4DspSysEx.additiveDensity(trk, addMode))
            }
            DeckMiniBtn(if (duellOn) "DUELL ${duellUni}x" else "DUELL OFF", "ola4-duell", active = duellOn, accent = accent) {
                duellOn = !duellOn
                duellUni = if (duellOn) 5 else 1
                feed.sysexToFirmware(Ola4DspSysEx.duellVa(trk, duellOn, if (duellOn) 110 else 0, if (duellOn) 48 else 0, if (duellOn) 80 else 0, duellUni, 22))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("ABYSS", "WARP", "FRACTURE", "SPYRAL").forEachIndexed { i, lbl ->
                val act = activeMacro == i
                DeckMiniBtn(lbl, "ola4-hr-$i", active = act, accent = pal.textAccent(Color(0xFFFF8631)), modifier = Modifier.weight(1f)) {
                    activeMacro = if (act) -1 else i
                    feed.sysexToFirmware(Ola4DspSysEx.tubeMacro(trk, i, if (act) 0 else 96))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            DeckMiniBtn("SPAT: ${SPATIAL_LABELS[spatialMode]}", "ola5-spatial", active = spatialMode > 0, accent = pal.textAccent(Color(0xFF2DD4BF)), modifier = Modifier.weight(1f)) {
                spatialMode = (spatialMode + 1) % SPATIAL_LABELS.size
                feed.sysexToFirmware(Ola4DspSysEx.spatialMode(trk, spatialMode, spatAz, spatEl))
            }
            DeckMiniBtn("FEM: ${FEM_LABELS[femIdx]}", "ola5-fem", active = femIdx > 0, accent = accent, modifier = Modifier.weight(1.2f)) {
                femIdx = (femIdx + 1) % FEM_LABELS.size
                feed.sysexToFirmware(Ola4DspSysEx.femCavity(trk, femIdx > 0, (femIdx - 1).coerceAtLeast(0), femSize, femDamp, femMix))
            }
            DeckMiniBtn(
                label = if (ui.mosaicEmbedReady) "MOSAIC EMBED (${ui.mosaicEmbedCount})" else "INDEX MOSAIC (64)",
                tag = "ola6-mosaic-index",
                active = ui.mosaicEmbedReady,
                accent = pal.textAccent(Color(0xFF2DD4BF)),
                modifier = Modifier.weight(1.2f),
            ) {
                mosaicStatus = "Indexing 64 atoms..."
                scope.launch {
                    val (corpus, label) = withContext(Dispatchers.IO) {
                        val tfl = com.quixotic7.remotefm1.forge.MosaicEmbeddingIndexer.findOptionalTfliteEmbedder(ctx)
                        val wavFile = runCatching {
                            val dir = java.io.File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(ctx), "data/samples")
                            dir.listFiles()?.filter { it.isFile && it.extension.equals("wav", ignoreCase = true) }?.maxByOrNull { it.lastModified() }
                        }.getOrNull()
                        val decoded = wavFile?.let { wf ->
                            runCatching { decodeWavMonoFloat(wf.readBytes(), 44100 * 8) }.getOrNull()
                        }
                        if (decoded != null && decoded.first.size >= 512) {
                            val pcm = decoded.first
                            val sr = decoded.second
                            if (tfl != null) {
                                val atoms = ArrayList<FloatArray>(64)
                                val step = (pcm.size / 64).coerceAtLeast(1)
                                var usedDel = "PERCEPT"
                                for (s in 0 until 64) {
                                    val st = (s * step).coerceIn(0, (pcm.size - 512).coerceAtLeast(0))
                                    val atom = FloatArray(512) { idx -> pcm[(st + idx).coerceAtMost(pcm.lastIndex)] }
                                    val pair = com.quixotic7.remotefm1.forge.MosaicEmbeddingIndexer.runOptionalTfliteAtom(ctx, tfl, atom)
                                    if (pair != null) { atoms.add(pair.first); usedDel = pair.second }
                                    else atoms.add(com.quixotic7.remotefm1.forge.MosaicEmbeddingIndexer.computeAtomEmbedding16(atom, sr).first)
                                }
                                atoms to "${wavFile.name} [$usedDel]"
                            } else {
                                com.quixotic7.remotefm1.forge.MosaicEmbeddingIndexer.indexMonoPcm(pcm, sr, 64) to "${wavFile.name} [16D]"
                            }
                        } else {
                            com.quixotic7.remotefm1.forge.MosaicEmbeddingIndexer.buildPerceptualDefaultCorpus(64) to "Perceptual 16D (64 atoms)"
                        }
                    }
                    corpus.forEachIndexed { idx, v16 ->
                        feed.sysexToFirmware(V548ParitySysEx.mosaicEmbedPut(idx, v16))
                    }
                    feed.sysexToFirmware(Ola4DspSysEx.mosaicEmbedStatus())
                    mosaicStatus = "Uploaded: $label"
                }
            }
            DeckMiniBtn("DL P4", "ola6-mosaic-dl", active = false, accent = accent) {
                val spec = com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.specForId("mosaic_embed") ?: return@DeckMiniBtn
                mosaicStatus = "Downloading P4 MOSAIC..."
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val root = java.io.File(com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(ctx), "data/ai_models")
                            com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader.downloadAndInstall(
                                aiModelsRoot = root,
                                spec = spec,
                                onProgress = { _, msg -> mosaicStatus = msg },
                            )
                        }
                    }.onSuccess {
                        mosaicStatus = "P4 installed (${spec.licenseSpdx}) — tap INDEX"
                    }.onFailure { ex ->
                        mosaicStatus = "P4 DL err: ${ex.message}"
                    }
                }
            }
            DeckMiniBtn("CLR", "ola6-mosaic-clear", active = false, accent = accent) {
                feed.sysexToFirmware(Ola4DspSysEx.mosaicEmbedReset())
                feed.sysexToFirmware(Ola4DspSysEx.mosaicEmbedStatus())
                mosaicStatus = "Spectral fallback active"
            }
        }
        if (mosaicStatus.isNotEmpty() || ui.mosaicEmbedReady) {
            BasicText(
                text = if (mosaicStatus.isNotEmpty()) mosaicStatus else "MOSAIC EMBED ACTIVE (${ui.mosaicEmbedCount} atoms)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(9.5f), color = pal.textMuted),
            )
        }
        if (spatialMode > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    DeckSliderRow("AZIM", spatAz, 0f..127f, "${((spatAz - 64) * 180) / 64}°", accent, "ola5-az", defaultValue = 64) {
                        spatAz = it
                        feed.sysexToFirmware(Ola4DspSysEx.spatialMode(trk, spatialMode, spatAz, spatEl))
                    }
                }
                Column(Modifier.weight(1f)) {
                    DeckSliderRow("ELEV", spatEl, 0f..127f, "${((spatEl - 64) * 90) / 64}°", accent, "ola5-el", defaultValue = 64) {
                        spatEl = it
                        feed.sysexToFirmware(Ola4DspSysEx.spatialMode(trk, spatialMode, spatAz, spatEl))
                    }
                }
            }
        }
        if (femIdx > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    DeckSliderRow("SIZE", femSize, 0f..127f, "$femSize", accent, "ola5-fem-size", defaultValue = 64) {
                        femSize = it
                        feed.sysexToFirmware(Ola4DspSysEx.femCavity(trk, true, femIdx - 1, femSize, femDamp, femMix))
                    }
                }
                Column(Modifier.weight(1f)) {
                    DeckSliderRow("DAMP", femDamp, 0f..127f, "$femDamp", accent, "ola5-fem-damp", defaultValue = 64) {
                        femDamp = it
                        feed.sysexToFirmware(Ola4DspSysEx.femCavity(trk, true, femIdx - 1, femSize, femDamp, femMix))
                    }
                }
                Column(Modifier.weight(1f)) {
                    DeckSliderRow("MIX", femMix, 0f..127f, "$femMix", accent, "ola5-fem-mix", defaultValue = 64) {
                        femMix = it
                        feed.sysexToFirmware(Ola4DspSysEx.femCavity(trk, true, femIdx - 1, femSize, femDamp, femMix))
                    }
                }
            }
        }
    }
}
