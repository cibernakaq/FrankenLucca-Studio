// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Lote 4: Smart MUTATE Configurator Popover & Reusable Inline Card (`ED_CRV op 91`).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.roundToInt

private val SMART_MUTATE_GROUPS = listOf(
    "OSC", "FLT", "ENV", "MOD", "FX", "ARP", "DEEP", "SPACE",
)

private val SMART_MUTATE_GUARDRAILS = listOf(
    "KEEP PLAYABLE",
    "LOCK PITCH",
    "LOCK FX",
)

private val GENOPATCH_TARGETS = listOf(
    "LIVE/SC",
    "ABYSSAL",
    "VISCOUS",
    "GLASS",
    "GROWL",
)

private val GENOPATCH_BRANCHES = listOf(
    "BRANCH A",
    "BRANCH B",
    "BRANCH C",
    "BREED",
)

/** Triggers Smart Mutate (`op 91 sub 2`) on the active track and requests telemetry refresh. */
fun triggerSmartMutateNow(
    ui: FaceplateUi,
    feed: PanelFeed,
    useInlineConfig: Boolean = false,
): ByteArray {
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.smartMutate
    val frame = if (useInlineConfig) {
        WorkstationSysEx.smartMutateNow(trk, st.groupMask, st.intensityPct, st.guardFlags)
    } else {
        WorkstationSysEx.smartMutateNow(trk)
    }
    ui.smartMutate = st.copy(
        undoCount = (st.undoCount + 1).coerceAtMost(127),
        origValid = true,
        mutateCount = (st.mutateCount + 1) and 0x7F,
    )
    feed.sysexToFirmware(frame)
    feed.sysexToFirmware(WorkstationSysEx.smartMutateGet(trk))
    feed.requestTelemRefresh(immediate = true)
    return frame
}

/** Modal configurator popover for Smart `MUTATE` (`ED_CRV op 91`). */
@Composable
fun MutateConfigPopover(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    onDismiss: () -> Unit,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    LaunchedEffect(trk) {
        feed.sysexToFirmware(WorkstationSysEx.smartMutateGet(trk))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                .padding(16.dp)
                .testTag("mutate-config-popover"),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0E1218))
                    .border(1.dp, Color(0xFF222A37), RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false).consume()
                        }
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        "SMART MUTATE · T${trk + 1}",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(14f),
                            letterSpacing = dsp(0.8f),
                            color = Palette.sheetText,
                        ),
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("mutate-cfg-close"),
                    ) {
                        BasicText(
                            "CLOSE",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(10.5f),
                                color = Palette.sheetText,
                            ),
                        )
                    }
                }

                SmartMutateControlsBody(
                    ui = ui,
                    feed = feed,
                    accent = theme.led.color,
                    tagPrefix = "mutate",
                )
            }
        }
    }
}

/**
 * Shared Smart `MUTATE` controls body used by both [MutateConfigPopover] (`tagPrefix = "mutate"`)
 * and Studio Deck Tab 6 (`tagPrefix = "deck-mut"`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartMutateControlsBody(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color = Palette.sheetAccent,
    tagPrefix: String = "mutate",
) {
    val haptic = LocalHapticFeedback.current
    val trk = ui.activePart.coerceIn(0, 7)
    val st = ui.smartMutate
    val cyan = Color(0xFF3EE8C8)
    val isPopover = tagPrefix == "mutate"

    val grpPrefix = if (isPopover) "mutate-grp" else "$tagPrefix-grp"
    val sliderTag = if (isPopover) "mutate-intensity-slider" else "$tagPrefix-intensity"
    val guardPrefix = if (isPopover) "mutate-guard" else "$tagPrefix-guard"
    val goTag = if (isPopover) "mutate-cfg-go" else "$tagPrefix-go"
    val undoTag = if (isPopover) "mutate-cfg-undo" else "$tagPrefix-undo"
    val abTag = if (isPopover) "mutate-cfg-ab" else "$tagPrefix-ab"
    val revertTag = if (isPopover) "mutate-cfg-revert" else "$tagPrefix-revert"
    var targetMode by remember { mutableIntStateOf(0) }
    var atonalityPct by remember { mutableIntStateOf(62) }

    fun pushCfg(next: SmartMutateUiState) {
        ui.smartMutate = next
        feed.sysexToFirmware(
            WorkstationSysEx.smartMutateSet(
                trk = trk,
                groupMask = next.groupMask,
                intensityPct = next.intensityPct,
                guardFlags = next.guardFlags,
            )
        )
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(
            "TARGET GROUPS",
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(10f),
                letterSpacing = dsp(0.7f),
                color = cyan,
            ),
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            SMART_MUTATE_GROUPS.forEachIndexed { idx, label ->
                val bit = 1 shl idx
                val on = (st.groupMask and bit) != 0
                com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                    label = label,
                    tag = "$grpPrefix-$idx",
                    active = on,
                    accent = cyan,
                    modifier = Modifier.semantics { selected = on; role = Role.Checkbox },
                ) {
                    val nextMask = st.groupMask xor bit
                    pushCfg(st.copy(groupMask = nextMask))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow(
            title = "Intensity",
            value = st.intensityPct.coerceIn(5, 100),
            range = 5f..100f,
            display = "${st.intensityPct}%",
            accent = accent,
            tag = sliderTag,
            defaultValue = 35,
        ) { nextPct ->
            pushCfg(st.copy(intensityPct = nextPct))
        }

        BasicText(
            "GUARDRAILS",
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(9.5f),
                letterSpacing = dsp(0.7f),
                color = com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_ENV,
            ),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            SMART_MUTATE_GUARDRAILS.forEachIndexed { idx, label ->
                val bit = 1 shl idx
                val on = (st.guardFlags and bit) != 0
                com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                    label = label,
                    tag = "$guardPrefix-$idx",
                    active = on,
                    accent = com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_ENV,
                    modifier = Modifier.weight(1f).semantics { selected = on; role = Role.Checkbox },
                ) {
                    pushCfg(st.copy(guardFlags = st.guardFlags xor bit))
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                label = "MUTATE NOW",
                tag = goTag,
                active = true,
                accent = accent,
                modifier = Modifier.weight(1.35f).semantics { contentDescription = "Mutate now"; role = Role.Button },
            ) {
                triggerSmartMutateNow(ui, feed, useInlineConfig = true)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }

            com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                label = "UNDO (${st.undoCount})",
                tag = undoTag,
                active = false,
                accent = accent,
                modifier = Modifier.weight(1f).alpha(if (st.undoCount > 0) 1f else 0.55f),
            ) {
                feed.sysexToFirmware(WorkstationSysEx.smartMutateUndo(trk))
                feed.requestTelemRefresh(immediate = true)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }

            com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                label = "A/B",
                tag = abTag,
                active = st.abActive,
                accent = cyan,
                modifier = Modifier.weight(0.75f),
            ) {
                ui.smartMutate = st.copy(abActive = !st.abActive)
                feed.sysexToFirmware(WorkstationSysEx.smartMutateAbToggle(trk))
                feed.requestTelemRefresh(immediate = true)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }

            com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                label = "REVERT",
                tag = revertTag,
                active = st.origValid,
                accent = Palette.recGlyph,
                modifier = Modifier.weight(0.9f).alpha(if (st.origValid) 1f else 0.55f),
            ) {
                feed.sysexToFirmware(WorkstationSysEx.smartMutateRevert(trk))
                feed.requestTelemRefresh(immediate = true)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }

        Spacer(Modifier.height(2.dp))

        BasicText(
            "GENOPATCH EVOLVER (PROTOTYPE)",
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(10f),
                letterSpacing = dsp(0.7f),
                color = cyan,
            ),
        )

        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            GENOPATCH_TARGETS.forEachIndexed { idx, label ->
                val on = targetMode == idx
                com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                    label = label,
                    tag = "$tagPrefix-geno-tgt-$idx",
                    active = on,
                    accent = cyan,
                    modifier = Modifier.semantics { selected = on; role = Role.Tab },
                ) {
                    targetMode = idx
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        com.quixotic7.remotefm1.ui.faceplate.deck.DeckSliderRow(
            title = "Atonality",
            value = atonalityPct.coerceIn(0, 100),
            range = 0f..100f,
            display = "${atonalityPct}%",
            accent = cyan,
            tag = "$tagPrefix-geno-aton",
            defaultValue = 62,
        ) { nextPct ->
            atonalityPct = nextPct.coerceIn(0, 100)
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            GENOPATCH_BRANCHES.forEachIndexed { idx, label ->
                com.quixotic7.remotefm1.ui.faceplate.deck.DeckMiniBtn(
                    label = label,
                    tag = "$tagPrefix-geno-br-$idx",
                    active = idx == 3,
                    accent = if (idx == 3) accent else cyan,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = label; role = Role.Button },
                ) {
                    feed.sysexToFirmware(
                        WorkstationSysEx.smartMutateGenopatch(trk, targetMode, atonalityPct, idx),
                    )
                    feed.requestTelemRefresh(immediate = true)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }
}
