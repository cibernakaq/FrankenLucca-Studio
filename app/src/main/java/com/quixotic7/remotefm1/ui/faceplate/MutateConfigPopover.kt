// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Lote 4: Smart MUTATE Configurator Popover & Reusable Inline Card (`ED_CRV op 91`).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
                    .background(Palette.sheetBackground)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(18.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {}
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SMART_MUTATE_GROUPS.forEachIndexed { idx, label ->
                val bit = 1 shl idx
                val on = (st.groupMask and bit) != 0
                Box(
                    Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (on) cyan else Palette.sheetRaised)
                        .border(1.dp, if (on) cyan else Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            val nextMask = st.groupMask xor bit
                            pushCfg(st.copy(groupMask = nextMask))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("$grpPrefix-$idx")
                        .semantics { selected = on; role = Role.Checkbox },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(10f),
                            color = if (on) Color(0xFF0A1014) else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                "Intensity",
                Modifier.width(74.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.ui,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = dsp(12f),
                    color = Palette.sheetText,
                ),
            )
            Slider(
                value = st.intensityPct.coerceIn(5, 100).toFloat(),
                onValueChange = { raw ->
                    val nextPct = raw.roundToInt().coerceIn(5, 100)
                    if (nextPct != st.intensityPct) {
                        pushCfg(st.copy(intensityPct = nextPct))
                    }
                },
                valueRange = 5f..100f,
                modifier = Modifier.weight(1f).testTag(sliderTag),
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = Palette.sheetRaised,
                ),
            )
            BasicText(
                "${st.intensityPct}%",
                Modifier.width(42.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontSize = dsp(11.5f),
                    color = Palette.sheetMuted2,
                    textAlign = TextAlign.End,
                ),
            )
        }

        BasicText(
            "GUARDRAILS",
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(10f),
                letterSpacing = dsp(0.7f),
                color = Palette.orange,
            ),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SMART_MUTATE_GUARDRAILS.forEachIndexed { idx, label ->
                val bit = 1 shl idx
                val on = (st.guardFlags and bit) != 0
                Box(
                    Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (on) Palette.orange.copy(alpha = 0.22f) else Palette.sheetRaised)
                        .border(1.dp, if (on) Palette.orange else Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            pushCfg(st.copy(guardFlags = st.guardFlags xor bit))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = 4.dp)
                        .testTag("$guardPrefix-$idx")
                        .semantics { selected = on; role = Role.Checkbox },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9f),
                            color = if (on) Palette.orange else Palette.sheetMuted2,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .weight(1.35f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        triggerSmartMutateNow(ui, feed, useInlineConfig = true)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .testTag(goTag)
                    .semantics { contentDescription = "Mutate now"; role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "MUTATE NOW",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(10.5f),
                        color = Color(0xFF0A1014),
                    ),
                    maxLines = 1,
                )
            }

            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Palette.sheetRaised)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(9.dp))
                    .alpha(if (st.undoCount > 0) 1f else 0.55f)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        feed.sysexToFirmware(WorkstationSysEx.smartMutateUndo(trk))
                        feed.requestTelemRefresh(immediate = true)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag(undoTag),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "UNDO (${st.undoCount})",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(9.5f),
                        color = Palette.sheetText,
                    ),
                    maxLines = 1,
                )
            }

            Box(
                Modifier
                    .weight(0.75f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (st.abActive) cyan else Palette.sheetRaised)
                    .border(1.dp, if (st.abActive) cyan else Palette.sheetBorder, RoundedCornerShape(9.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        ui.smartMutate = st.copy(abActive = !st.abActive)
                        feed.sysexToFirmware(WorkstationSysEx.smartMutateAbToggle(trk))
                        feed.requestTelemRefresh(immediate = true)
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag(abTag),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "A/B",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(10f),
                        color = if (st.abActive) Color(0xFF0A1014) else Palette.sheetText,
                    ),
                    maxLines = 1,
                )
            }

            Box(
                Modifier
                    .weight(0.9f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (st.origValid) Palette.recGlyph.copy(alpha = 0.22f) else Palette.sheetRaised)
                    .border(
                        1.dp,
                        if (st.origValid) Palette.recGlyph.copy(alpha = 0.7f) else Palette.sheetBorder,
                        RoundedCornerShape(9.dp),
                    )
                    .alpha(if (st.origValid) 1f else 0.55f)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        feed.sysexToFirmware(WorkstationSysEx.smartMutateRevert(trk))
                        feed.requestTelemRefresh(immediate = true)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .testTag(revertTag),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "REVERT",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(9.5f),
                        color = if (st.origValid) Palette.recGlyph else Palette.sheetMuted2,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
