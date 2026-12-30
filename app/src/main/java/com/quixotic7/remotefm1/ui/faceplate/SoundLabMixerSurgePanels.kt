// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Sound Lab Mixer, Multiband/Neural & Surge XT v2 panels (split from SoundLabV100Panels.kt):
//   - MB-SPLT Splitter + CONVL IR + NN-TUBE/NN-TAPE Neural Amp (ED_CRV op 122)
//   - 7th Sound Lab Tab (MIXER): 4-Track + 16-Channel GM Bus Mixing Console
//   - 8th Sound Lab Tab (SURGE): #53 SURGE XT v2 Dual-Scene A/B Inspector & Editor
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ai.AiStyle
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckToggleSwitch
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

private val CONVL_IR_NAMES = listOf(
    "Plate", "Hall", "Spring", "Room", "Cabinet", "Studio", "Cath", "Box",
)

/** `MB-SPLT` Splitter + `CONVL` IR + `NN-TUBE`/`NN-TAPE` Neural Amp (`ED_CRV op 122`). */
@Composable
fun MbSplitterNeuralPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.v100MbNeural
    val accent = Palette.sheetAccent
    val cyan = Color(0xFF3EE8C8)
    val aiCaps = remember { HexagonAiCompanion.detectCapabilities() }
    var latentStyle by remember { mutableStateOf(AiStyle.AMBIENT_FAUNA) }
    var latentProfile by remember {
        mutableStateOf(HexagonAiCompanion.synthesizeTimbreLatentProfile(AiStyle.AMBIENT_FAUNA, capabilities = aiCaps))
    }

    fun commit(next: MbNeuralUiState) {
        ui.v100MbNeural = next
        feed.sysexToFirmware(
            WorkstationSysEx.mbNeuralSet(
                trk = trk,
                spltMode = next.spltMode,
                spltFreq = next.spltFreq,
                loByp = next.loByp,
                convlIr = next.convlIr,
                convlDamp = next.convlDamp,
                nnModel = next.nnModel,
                nnDrive = next.nnDrive,
                nnBias = next.nnBias,
            )
        )
        /* v5.36 Thin-Host: neural saturation runs strictly in Core (#49 IT_NNTUBE / #56 IT_NWDF), not host post-limiter */
    }

    fun pushHexagonLatentToNeural(selectNeuralEngine: Boolean) {
        val prof = HexagonAiCompanion.synthesizeTimbreLatentProfile(
            style = latentStyle,
            density = 65,
            seed = ui.neuralLatentSyncSeq + 1,
            capabilities = aiCaps,
        )
        latentProfile = prof
        if (selectNeuralEngine) {
            ui.selectedEngineId = WorkstationSysEx.NEURAL_ENGINE_ID
            feed.sysexToFirmware(WorkstationSysEx.engineSet(WorkstationSysEx.NEURAL_ENGINE_ID))
        }
        val nextMb = st.copy(nnModel = prof.nnModel, nnDrive = prof.nnDrive, nnBias = prof.nnBias)
        commit(nextMb)
        feed.sysexToFirmware(
            WorkstationSysEx.neuralTimbreLatent(
                trk = trk,
                styleId = prof.style.ordinal,
                nnModel = prof.nnModel,
                nnDrive = prof.nnDrive,
                nnBias = prof.nnBias,
                harmonicTilt = prof.harmonicTilt,
                formantShift = prof.formantShift,
                brightness = prof.brightness,
                warmth = prof.warmth,
                latent8 = prof.latent8,
            )
        )
        ui.hexNeuralWt = synthesizeHexNeuralWt32(latentStyle, prof)
        ui.neuralLatentSyncSeq++
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        feed.toast.show(
            "${prof.backend.badge} → #67 NEURAL (${prof.style.label})",
            ToastCenter.Tone.OK,
            1.8,
        )
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        V100Card {
            V100SectionHeader("MB-SPLT & CONVOLUTION IR", cyan)
            V100SegmentedRow(
                title = "Splitter",
                options = listOf("LP/HP", "M/S", "SUB"),
                selected = st.spltMode,
                tagPrefix = "mbsplt-mode",
                accent = cyan,
            ) { m -> commit(st.copy(spltMode = m)) }

            V100SliderRow("X-Over Freq", st.spltFreq, 0f..127f, "${st.spltFreq}", cyan, "mbsplt-freq") {
                commit(st.copy(spltFreq = it))
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Low Band Bypass", style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12.5f), color = Palette.sheetText))
                DeckToggleSwitch(
                    checked = st.loByp,
                    onCheckedChange = { commit(st.copy(loByp = it)) },
                    modifier = Modifier.testTag("mbsplt-lobyp"),
                    accent = cyan,
                    contentDesc = "Low Band Bypass",
                )
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.sheetLine))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CONVL_IR_NAMES.forEachIndexed { idx, nm ->
                    val active = st.convlIr == idx
                    Box(
                        Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) cyan else Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                commit(st.copy(convlIr = idx))
                            }
                            .testTag("convl-ir-$idx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            nm,
                            Modifier.padding(horizontal = 2.dp),
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = dsp(8f), maxFontSize = dsp(9.5f)),
                        )
                    }
                }
            }

            V100SliderRow("IR Damp", st.convlDamp, 0f..100f, "${st.convlDamp}%", cyan, "convl-damp") {
                commit(st.copy(convlDamp = it))
            }
        }

        V100Card {
            V100SectionHeader("NN-AMP NEURAL SATURATION", accent)
            V100SegmentedRow(
                title = "Model",
                options = listOf("OFF", "NN-TUBE", "NN-TAPE", "NN-TRANS", "NN-FUZZ"),
                selected = st.nnModel.coerceIn(0, 4),
                tagPrefix = "nn-model",
                accent = accent,
            ) { m ->
                if (m > 0) ui.nnCustomSlot = (m - 1).coerceIn(0, 3)
                commit(st.copy(nnModel = m))
            }

            V100SegmentedRow(
                title = "NN-AMP Slot",
                options = listOf("NN-TUBE", "NN-TAPE", "NN-TRANS", "NN-FUZZ", "NN-HEX"),
                selected = ui.nnCustomSlot.coerceIn(0, 4),
                tagPrefix = "nn-custom-slot",
                accent = cyan,
            ) { slot ->
                ui.nnCustomSlot = slot
                if (slot < 4) {
                    commit(st.copy(nnModel = slot + 1))
                } else {
                    val hexWt = synthesizeHexNeuralWt32(latentStyle, latentProfile)
                    ui.hexNeuralWt = hexWt
                    commit(st.copy(nnModel = 1))
                    feed.sysexToFirmware(
                        WorkstationSysEx.pushHexagonNeuralWt(
                            track = trk,
                            wt32 = hexWt,
                            ddsModalGain = (64 + latentProfile.harmonicTilt / 2).coerceIn(32, 127),
                        )
                    )
                }
            }

            V100SliderRow("Drive", st.nnDrive, 0f..100f, "${st.nnDrive}%", accent, "nn-drive") {
                commit(st.copy(nnDrive = it))
            }
            V100SliderRow("Bias", st.nnBias, 0f..100f, "${st.nnBias}%", accent, "nn-bias") {
                commit(st.copy(nnBias = it))
            }
        }

        V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                V100SectionHeader("HEXAGON NPU · #67 NEURAL TIMBRE", cyan)
                BasicText(
                    aiCaps.backend.badge,
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                )
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (styleItem in AiStyle.entries) {
                    val active = latentStyle == styleItem
                    Box(
                        Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) cyan else Palette.sheetRaised)
                            .border(1.dp, if (active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                latentStyle = styleItem
                                latentProfile = HexagonAiCompanion.synthesizeTimbreLatentProfile(styleItem, capabilities = aiCaps)
                            }
                            .padding(horizontal = 9.dp)
                            .testTag("nn-latent-style-${styleItem.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            styleItem.label,
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                        )
                    }
                }
            }
            BasicText(
                "Latent8: [${latentProfile.latent8.joinToString(", ")}] · Tilt ${latentProfile.harmonicTilt} · Formant ${latentProfile.formantShift}",
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = Palette.sheetMuted2),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(cyan)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            pushHexagonLatentToNeural(selectNeuralEngine = false)
                        }
                        .testTag("neural-sync-latent"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "SYNC LATENT TO #67",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Color(0xFF0A1014)),
                    )
                }
                val isNeuralActive = ui.selectedEngineId == WorkstationSysEx.NEURAL_ENGINE_ID
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isNeuralActive) accent else Palette.sheetRaised)
                        .border(1.dp, if (isNeuralActive) accent else Palette.sheetBorder, RoundedCornerShape(9.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            pushHexagonLatentToNeural(selectNeuralEngine = true)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("neural-select-engine"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        if (isNeuralActive) "#67 ACTIVE" else "USE #67 NEURAL",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(11f),
                            color = if (isNeuralActive) Palette.sheetBackground else Palette.sheetText,
                        ),
                    )
                }
            }
        }

        HexagonNeuralWtPreviewCard(
            ui = ui,
            feed = feed,
            style = latentStyle,
            profile = latentProfile,
            ddsModalGain = (64 + latentProfile.harmonicTilt / 2).coerceIn(32, 127),
            aiCaps = aiCaps,
            tagPrefix = "mbnn-hex",
        )
    }
}

private val MIXER_FILTER_TOPOLOGIES = listOf("SER", "PAR", "SPLIT")

/**
 * 7th Sound Lab Tab (`MIXER`): Live 4-Track + 16-Channel `GM Bus` Mixing Console & Dual-Filter Topology (`SER / PAR / SPLIT`).
 */
@Composable
fun MixerBusPanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent
    val mix = ui.mixerState
    val gm = ui.gmBusState
    val trk = ui.activePart.coerceIn(0, 7)

    fun pushTrackMix(trackIndex: Int, nextMix: TrackMixerUiState) {
        val anySolo = nextMix.soloMask != 0
        val trackBit = 1 shl trackIndex
        val rawMuted = (nextMix.muteMask and trackBit) != 0
        val effMuted = rawMuted || (anySolo && (nextMix.soloMask and trackBit) == 0)
        val rawVol = nextMix.levels.getOrElse(trackIndex) { 100 }.coerceIn(0, 127)
        val effVol = if (effMuted) 0 else rawVol
        feed.sysexToFirmware(WorkstationSysEx.trackMixSet(trackIndex, effVol, effMuted))
        feed.midiToFirmware(byteArrayOf((0xB0 or (trackIndex and 0x0F)).toByte(), 7, effVol.toByte()))
    }

    fun applyTopology(topo: Int) {
        val next = mix.copy(filterTopology = topo.coerceIn(0, 2))
        ui.mixerState = next
        val vDual = ui.v100VitalisDual
        val chainOrder = if (topo == 1) 1 else 0
        ui.v100VitalisDual = vDual.copy(chainOrder = chainOrder)
        feed.sysexToFirmware(
            WorkstationSysEx.vitalisDualSet(
                trk = trk,
                warpBMode = vDual.warpBMode,
                warpBAmt = vDual.warpBAmt,
                smoothCubic = vDual.smoothCubic,
                chainOrder = chainOrder,
            )
        )
        val mb = ui.v100MbNeural
        val nextSplt = if (topo == 2) mb.spltMode.coerceAtLeast(1) else 0
        ui.v100MbNeural = mb.copy(spltMode = nextSplt)
        feed.sysexToFirmware(
            WorkstationSysEx.mbNeuralSet(
                trk = trk,
                spltMode = nextSplt,
                spltFreq = mb.spltFreq,
                loByp = mb.loByp,
                convlIr = mb.convlIr,
                convlDamp = mb.convlDamp,
                nnModel = mb.nnModel,
                nnDrive = mb.nnDrive,
                nnBias = mb.nnBias,
            )
        )
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // ---- Dual-Filter & Split Routing Topology
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("DUAL-FILTER TOPOLOGY · T${trk + 1}", cyan)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(cyan.copy(alpha = 0.16f))
                        .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            applyTopology((mix.filterTopology + 1) % 3)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("mixer-filter-topo-badge"),
                ) {
                    BasicText(
                        MIXER_FILTER_TOPOLOGIES.getOrElse(mix.filterTopology) { "SER" },
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                        maxLines = 1,
                    )
                }
            }
            V100SegmentedRow(
                title = "Routing",
                options = listOf("SER (F1→F2)", "PAR (F1||F2)", "SPLIT (LO/HI)"),
                selected = mix.filterTopology.coerceIn(0, 2),
                tagPrefix = "mixer-filter-topo",
                accent = cyan,
            ) { topo -> applyTopology(topo) }
        }

        // ---- Dynamic Workstation Mixer Console (4 or 8 disableable tracks)
        V100Card {
            val trkCount = ui.trackCount.coerceIn(1, 8)
            V100SectionHeader("MIXING CONSOLE", accent)
            val anySolo = mix.soloMask != 0
            for (t in 0 until trkCount) {
                val trackBit = 1 shl t
                val isSelected = trk == t
                val isOff = ui.isTrackDisabled(t)
                val isMuted = (mix.muteMask and trackBit) != 0
                val isSoloed = (mix.soloMask and trackBit) != 0
                val level = mix.levels.getOrElse(t) { 100 }.coerceIn(0, 127)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) Palette.sheetRaised.copy(alpha = 0.9f) else Color.Transparent)
                        .alpha(if (isOff) 0.58f else 1f)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier
                            .width(32.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isSelected) accent else Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.optimisticPartSelect(t)
                                feed.sysexToFirmware(WorkstationSysEx.partSelect(t))
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-select"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "T${t + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isSelected) Palette.sheetBackground else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }

                    // Track DSP Power ON/OFF toggle pill
                    Box(
                        Modifier
                            .width(34.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isOff) Palette.sheetRaised else Color(0xFF1F4E3D))
                            .border(
                                1.dp,
                                if (isOff) Palette.sheetBorder else Color(0xFF42D68A),
                                RoundedCornerShape(6.dp),
                            )
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val fullMask = (1 shl trkCount) - 1
                                val activeMaskBefore = fullMask and ui.partsOffMask.inv()
                                val turningOff = !isOff
                                val isLastActive = turningOff && activeMaskBefore == trackBit
                                if (!isLastActive) {
                                    ui.partsOffMask = ui.partsOffMask xor trackBit
                                }
                                val mode = if (isOff) WorkstationSysEx.TRACK_MODE_ON else WorkstationSysEx.TRACK_MODE_OFF
                                feed.sysexToFirmware(WorkstationSysEx.setTrackEnabled(t, mode))
                                feed.requestTelemRefresh(immediate = true)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-power"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            if (isOff) "OFF" else "ON",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isOff) Palette.sheetMuted else Color(0xFF6CF2AD),
                            ),
                            maxLines = 1,
                        )
                    }

                    // Mute indicator & toggle
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isMuted) Palette.recGlyph else Palette.sheetRaised)
                            .border(1.dp, if (isMuted) Palette.recGlyph else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val nextMask = mix.muteMask xor trackBit
                                val next = mix.copy(muteMask = nextMask)
                                ui.mixerState = next
                                pushTrackMix(t, next)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-mute"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "M",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isMuted) Color.White else Palette.sheetMuted2,
                            ),
                            maxLines = 1,
                        )
                    }

                    // Solo indicator & toggle
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSoloed) Color(0xFFF5B731) else Palette.sheetRaised)
                            .border(1.dp, if (isSoloed) Color(0xFFF5B731) else Palette.sheetBorder, RoundedCornerShape(6.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {
                                val nextMask = mix.soloMask xor trackBit
                                val next = mix.copy(soloMask = nextMask)
                                ui.mixerState = next
                                for (idx in 0 until trkCount) pushTrackMix(idx, next)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("mixer-t${t + 1}-solo"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "S",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (isSoloed) Color(0xFF0A1014) else if (anySolo) Palette.sheetMuted else Palette.sheetMuted2,
                            ),
                            maxLines = 1,
                        )
                    }

                    Box(Modifier.weight(1f)) {
                        DeckSliderRow(
                            title = "",
                            value = level.coerceIn(0, 127),
                            range = 0f..127f,
                            display = "$level",
                            accent = if (isMuted || isOff) Palette.sheetMuted else accent,
                            tag = "mixer-t${t + 1}-vol",
                            defaultValue = 100,
                        ) { nextVal ->
                            if (nextVal != level) {
                                val updatedLevels = List(8) { idx ->
                                    if (idx == t) nextVal else mix.levels.getOrElse(idx) { 100 }
                                }
                                val next = mix.copy(levels = updatedLevels)
                                ui.mixerState = next
                                pushTrackMix(t, next)
                            }
                        }
                    }
                }
            }
        }

        // ---- 16-Channel GM Backing Bus Console
        V100Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    V100SectionHeader("GM BUS MIXER", cyan)
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(Palette.sheetRaised)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        BasicText(
                            "${gm.activeVoices}V",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = cyan),
                            maxLines = 1,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    V100MiniBtn("SYNC", "mixer-gm-sync") {
                        feed.sysexToFirmware(WorkstationSysEx.midiGmQuery())
                    }
                    V100MiniBtn("PANIC", "mixer-gm-panic") {
                        feed.sysexToFirmware(WorkstationSysEx.midiGmAllNotesOff())
                    }
                    DeckToggleSwitch(
                        checked = gm.enabled,
                        onCheckedChange = { en ->
                            ui.gmBusState = gm.copy(enabled = en)
                            feed.sysexToFirmware(WorkstationSysEx.midiGmSetBus(en, gm.masterVol))
                        },
                        modifier = Modifier.testTag("mixer-gm-enable"),
                        accent = cyan,
                        contentDesc = "Enable GM Bus",
                    )
                }
            }

            V100SliderRow("GM Master", gm.masterVol, 0f..127f, "${gm.masterVol}", cyan, "mixer-gm-master-vol") { nextVol ->
                ui.gmBusState = gm.copy(masterVol = nextVol)
                feed.sysexToFirmware(WorkstationSysEx.midiGmSetBus(gm.enabled, nextVol))
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (ch in 0 until 16) {
                    val bit = 1 shl ch
                    val sel = gm.selectedCh == ch
                    val muted = (gm.muteMask and bit) != 0
                    val soloed = (gm.soloMask and bit) != 0
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                when {
                                    sel -> cyan
                                    soloed -> Color(0xFFF5B731).copy(alpha = 0.28f)
                                    muted -> Palette.recGlyph.copy(alpha = 0.25f)
                                    else -> Palette.sheetRaised
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    sel -> cyan
                                    soloed -> Color(0xFFF5B731)
                                    muted -> Palette.recGlyph
                                    else -> Palette.sheetBorder
                                },
                                RoundedCornerShape(7.dp),
                            )
                            .clickable(remember { MutableInteractionSource() }, null) {
                                ui.gmBusState = gm.copy(selectedCh = ch)
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("mixer-gm-ch-${ch + 1}"),
                    ) {
                        BasicText(
                            if (ch == 9) "DR" else "${ch + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(11f),
                                color = if (sel) Color(0xFF0A1014) else Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            val selCh = gm.selectedCh.coerceIn(0, 15)
            val selBit = 1 shl selCh
            val selMuted = (gm.muteMask and selBit) != 0
            val selSoloed = (gm.soloMask and selBit) != 0
            val selVol = gm.channelVols.getOrElse(selCh) { 100 }.coerceIn(0, 127)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    "CH ${selCh + 1}",
                    Modifier.width(42.dp),
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = Palette.sheetText),
                    maxLines = 1,
                )
                V100MiniBtn(if (selMuted) "UNMUTE" else "MUTE", "mixer-gm-ch-mute") {
                    val nextMute = gm.muteMask xor selBit
                    ui.gmBusState = gm.copy(muteMask = nextMute)
                    feed.sysexToFirmware(WorkstationSysEx.midiGmSetMuteSolo(nextMute, gm.soloMask))
                }
                V100MiniBtn(if (selSoloed) "UNSOLO" else "SOLO", "mixer-gm-ch-solo") {
                    val nextSolo = gm.soloMask xor selBit
                    ui.gmBusState = gm.copy(soloMask = nextSolo)
                    feed.sysexToFirmware(WorkstationSysEx.midiGmSetMuteSolo(gm.muteMask, nextSolo))
                }
                Box(Modifier.weight(1f)) {
                    DeckSliderRow(
                        title = "",
                        value = selVol.coerceIn(0, 127),
                        range = 0f..127f,
                        display = "$selVol",
                        accent = cyan,
                        tag = "mixer-gm-ch-vol",
                        defaultValue = 100,
                    ) { nextVal ->
                        if (nextVal != selVol) {
                            val updated = gm.channelVols.toMutableList().apply { this[selCh] = nextVal }
                            ui.gmBusState = gm.copy(channelVols = updated)
                            feed.sysexToFirmware(WorkstationSysEx.midiGmSetChannel(ch = selCh, mode = 0, vol = nextVal))
                        }
                    }
                }
            }
        }
    }
}

private val SURGE_SCENE_MODE_NAMES = listOf("Single", "Dual", "KeySplit", "ChSplit")

private val SURGE_OSC_MODE_NAMES = listOf(
    "CLAS", "MODRN", "WTBL", "WINDW", "SINE", "FM2",
    "FM3", "STRING", "TWIST", "ALIAS", "SHNOISE", "AUDIOIN",
)

private val SURGE_FLT1_TYPE_NAMES = listOf(
    "LP12", "LP24", "LADDER", "OBXD", "K35", "DIODE",
    "HP", "BP", "NOTCH", "COMB", "WARP",
)

private val SURGE_WS_TYPE_NAMES = listOf(
    "OFF", "TANH", "ASYM", "FOLD", "SINE", "FUZZ",
)

private fun formatMidiNoteName(note: Int): String {
    val n = note.coerceIn(0, 127)
    val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val oct = (n / 12) - 1
    return "${names[n % 12]}$oct ($n)"
}

/**
 * 8th Sound Lab Tab (`SURGE`): `#53 SURGE XT v2` Dual-Scene A/B Inspector & Editor (`ED_CRV op 84`).
 */
@Composable
fun SurgeXtScenePanel(
    ui: FaceplateUi,
    feed: PanelFeed,
) {
    val haptic = LocalHapticFeedback.current
    val cyan = Color(0xFF3EE8C8)
    val accent = Palette.sheetAccent
    val st = ui.surge2State
    val trk = ui.activePart.coerceIn(0, 7)
    val selScene = st.selectedScene.coerceIn(0, 1)
    val scene = st.scene(selScene)

    fun sendOp84Field(fieldId: Int, rawValue: Int) {
        feed.sysexToFirmware(PresetCatalog.buildOp84SetFieldFrame(trk, fieldId, rawValue))
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- Global Dual-Scene Header & Mode Controls
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    V100SectionHeader("SURGE XT v2 · DUAL SCENE", cyan)
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (st.sx2Active) cyan.copy(alpha = 0.20f) else Palette.sheetRaised)
                            .border(1.dp, if (st.sx2Active) cyan else Palette.sheetBorder, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("surge-sx2-badge"),
                    ) {
                        BasicText(
                            if (st.sx2Active) "SX2 ON" else "SX2 IDLE",
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = if (st.sx2Active) cyan else Palette.sheetMuted2),
                            maxLines = 1,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    V100MiniBtn("SYNC", "surge-op84-sync") {
                        feed.sysexToFirmware(PresetCatalog.buildOp84QueryFrame(trk))
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    V100MiniBtn("BROWSE", "surge-open-browser") {
                        ui.presetBrowserPackExpanded = false
                        ui.presetBrowserOpen = true
                    }
                }
            }

            V100SegmentedRow(
                title = "Scene Mode",
                options = SURGE_SCENE_MODE_NAMES,
                selected = st.sceneMode.coerceIn(0, 3),
                tagPrefix = "surge-scene-mode",
                accent = cyan,
            ) { mode ->
                ui.surge2State = st.copy(sceneMode = mode, sx2Active = true)
                sendOp84Field(PresetCatalog.SX2_FIELD_SCENE_MODE, mode)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }

            V100SliderRow(
                title = "Split Key",
                value = st.splitKey,
                range = 0f..127f,
                display = formatMidiNoteName(st.splitKey),
                accent = cyan,
                tag = "surge-split-key",
            ) { next ->
                ui.surge2State = st.copy(splitKey = next, sx2Active = true)
                sendOp84Field(PresetCatalog.SX2_FIELD_SPLIT_KEY, next)
            }

            val mixDisplay = when {
                st.sceneMix <= 4 -> "A 100%"
                st.sceneMix >= 123 -> "B 100%"
                else -> "${100 - (st.sceneMix * 100 / 127)}/${st.sceneMix * 100 / 127}"
            }
            V100SliderRow(
                title = "Scene Mix",
                value = st.sceneMix,
                range = 0f..127f,
                display = mixDisplay,
                accent = accent,
                tag = "surge-scene-mix",
            ) { next ->
                ui.surge2State = st.copy(sceneMix = next, sx2Active = true)
                sendOp84Field(PresetCatalog.SX2_FIELD_SCENE_MIX, next)
            }
        }

        // ---- Scene A / B Inspector & Editor
        V100Card {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V100SectionHeader("SCENE ${if (selScene == 0) "A" else "B"} ARCHITECTURE", accent)
                val wtBadgeText = when {
                    scene.wtSlot0 >= 0 && scene.wtName0.isNotBlank() -> "WT: ${scene.wtName0} (#${scene.wtSlot0})"
                    scene.wtSlot0 >= 0 -> "WT Slot #${scene.wtSlot0}"
                    scene.wtName0.isNotBlank() -> "WT: ${scene.wtName0}"
                    else -> "WT: ROM / Unbound"
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (scene.wtSlot0 >= 0) Palette.orange.copy(alpha = 0.18f) else Palette.sheetRaised)
                        .border(
                            1.dp,
                            if (scene.wtSlot0 >= 0) Palette.orange.copy(alpha = 0.65f) else Palette.sheetBorder,
                            RoundedCornerShape(50),
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("surge-wt-indicator"),
                ) {
                    BasicText(
                        wtBadgeText,
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontSize = dsp(11f),
                            color = if (scene.wtSlot0 >= 0) Palette.orange else Palette.sheetMuted2,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            V100SegmentedRow(
                title = "Edit Scene",
                options = listOf("SCENE A", "SCENE B"),
                selected = selScene,
                tagPrefix = "surge-scene-select",
                accent = accent,
            ) { scIdx ->
                ui.surge2State = st.copy(selectedScene = scIdx)
            }

            // Oscillators 1..3
            for (oscIdx in 0 until 3) {
                val osc = scene.oscs.getOrElse(oscIdx) { Surge2OscUiState() }
                val oscName = SURGE_OSC_MODE_NAMES.getOrElse(osc.type) { "CLAS" }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.sheetRaised.copy(alpha = 0.55f))
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (osc.active) cyan else Palette.sheetRaised)
                                .border(1.dp, if (osc.active) cyan else Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    val nextActive = !osc.active
                                    val updatedOscs = scene.oscs.toMutableList().apply {
                                        set(oscIdx, osc.copy(active = nextActive))
                                    }
                                    ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                                    sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 1), if (nextActive) 1 else 0)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("surge-osc${oscIdx + 1}-active"),
                        ) {
                            BasicText(
                                "OSC ${oscIdx + 1}",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = dsp(11f),
                                    color = if (osc.active) Color(0xFF0A1014) else Palette.sheetMuted2,
                                ),
                            )
                        }

                        V100MiniBtn("◀", "surge-osc${oscIdx + 1}-mode-prev") {
                            val nextType = (osc.type + SURGE_OSC_MODE_NAMES.size - 1) % SURGE_OSC_MODE_NAMES.size
                            val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(type = nextType)) }
                            ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                            sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 0), nextType)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF0B0E14))
                                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(7.dp))
                                .testTag("surge-osc${oscIdx + 1}-mode"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                "${osc.type}: $oscName",
                                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = cyan),
                                maxLines = 1,
                            )
                        }
                        V100MiniBtn("▶", "surge-osc${oscIdx + 1}-mode-next") {
                            val nextType = (osc.type + 1) % SURGE_OSC_MODE_NAMES.size
                            val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(type = nextType)) }
                            ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                            sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 0), nextType)
                        }
                    }

                    V100SliderRow(
                        title = "Osc ${oscIdx + 1} Level",
                        value = osc.level,
                        range = 0f..127f,
                        display = "${osc.level}",
                        accent = cyan,
                        tag = "surge-osc${oscIdx + 1}-level",
                    ) { nextLvl ->
                        val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(level = nextLvl)) }
                        ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                        sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 2), nextLvl)
                    }

                    V100SliderRow(
                        title = "Osc ${oscIdx + 1} Pitch",
                        value = osc.pitch,
                        range = -48f..48f,
                        display = if (osc.pitch > 0) "+${osc.pitch}st" else "${osc.pitch}st",
                        accent = accent,
                        tag = "surge-osc${oscIdx + 1}-pitch",
                    ) { nextPitch ->
                        val updatedOscs = scene.oscs.toMutableList().apply { set(oscIdx, osc.copy(pitch = nextPitch)) }
                        ui.surge2State = st.withScene(selScene, scene.copy(oscs = updatedOscs)).copy(sx2Active = true)
                        sendOp84Field(PresetCatalog.sx2OscField(selScene, oscIdx, 3), nextPitch + 48)
                    }
                }
            }

            // Filter 1 Type, Cutoff, Resonance
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    "Filter 1",
                    Modifier.width(72.dp),
                    style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(12f), color = Palette.sheetText),
                )
                V100MiniBtn("◀", "surge-flt1-type-prev") {
                    val nextType = (scene.flt1Type + SURGE_FLT1_TYPE_NAMES.size - 1) % SURGE_FLT1_TYPE_NAMES.size
                    ui.surge2State = st.withScene(selScene, scene.copy(flt1Type = nextType)).copy(sx2Active = true)
                    sendOp84Field(PresetCatalog.sx2SceneField(selScene, 1), nextType)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .testTag("surge-flt1-type"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        SURGE_FLT1_TYPE_NAMES.getOrElse(scene.flt1Type) { "LP12" },
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = accent),
                        maxLines = 1,
                    )
                }
                V100MiniBtn("▶", "surge-flt1-type-next") {
                    val nextType = (scene.flt1Type + 1) % SURGE_FLT1_TYPE_NAMES.size
                    ui.surge2State = st.withScene(selScene, scene.copy(flt1Type = nextType)).copy(sx2Active = true)
                    sendOp84Field(PresetCatalog.sx2SceneField(selScene, 1), nextType)
                }
            }

            V100SliderRow(
                title = "Flt 1 Cutoff",
                value = scene.flt1Cutoff,
                range = 0f..127f,
                display = "${scene.flt1Cutoff}",
                accent = accent,
                tag = "surge-flt1-cutoff",
            ) { next ->
                ui.surge2State = st.withScene(selScene, scene.copy(flt1Cutoff = next)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 2), next)
            }

            V100SliderRow(
                title = "Flt 1 Reso",
                value = scene.flt1Res,
                range = 0f..127f,
                display = "${scene.flt1Res}",
                accent = accent,
                tag = "surge-flt1-res",
            ) { next ->
                ui.surge2State = st.withScene(selScene, scene.copy(flt1Res = next)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 3), next)
            }

            // Waveshaper
            V100SegmentedRow(
                title = "Shaper",
                options = SURGE_WS_TYPE_NAMES,
                selected = scene.wsType.coerceIn(0, SURGE_WS_TYPE_NAMES.lastIndex),
                tagPrefix = "surge-ws-type",
                accent = Palette.orange,
            ) { nextWs ->
                ui.surge2State = st.withScene(selScene, scene.copy(wsType = nextWs)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 10), nextWs)
            }

            V100SliderRow(
                title = "WS Drive",
                value = scene.wsDrive,
                range = 0f..127f,
                display = "${scene.wsDrive}",
                accent = Palette.orange,
                tag = "surge-ws-drive",
            ) { nextDrive ->
                ui.surge2State = st.withScene(selScene, scene.copy(wsDrive = nextDrive)).copy(sx2Active = true)
                sendOp84Field(PresetCatalog.sx2SceneField(selScene, 11), nextDrive)
            }
        }
    }
}
