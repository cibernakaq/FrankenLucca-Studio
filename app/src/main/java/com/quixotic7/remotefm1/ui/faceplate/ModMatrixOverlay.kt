// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Lote 3 Carril 3B: Native visual SMAT 40 Mod Matrix Grid Overlay (`ED_CRV op 115`, `0x73`).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Requests all 40 SMAT slots (`0..19` and `20..39`) for [ui.activePart] via `ED_CRV op 115 subop 0`
 * and opens the visual Mod Matrix Grid overlay.
 */
fun triggerModGridOpen(
    ui: FaceplateUi,
    sendSysEx: (ByteArray) -> Boolean,
): Pair<ByteArray, ByteArray> {
    val trk = ui.activePart.coerceIn(0, 7)
    val first = WorkstationSysEx.smatReadRange(trk = trk, start = 0, count = 20)
    val second = WorkstationSysEx.smatReadRange(trk = trk, start = 20, count = 20)
    sendSysEx(first)
    sendSysEx(second)
    ui.modGridOpen = true
    return first to second
}

fun triggerModGridOpen(feed: PanelFeed, ui: FaceplateUi): Pair<ByteArray, ByteArray> =
    triggerModGridOpen(ui) { feed.sysexToFirmware(it) }

/** Applies an optimistic slot edit to [ui.modSlots] and emits `ED_CRV op 115 subop 1`. */
fun commitModMatrixSlot(
    ui: FaceplateUi,
    slot: ModMatrixSlot,
    sendSysEx: (ByteArray) -> Boolean,
): ByteArray {
    val idx = slot.slotIndex.coerceIn(0, WorkstationSysEx.SMAT_SLOT_COUNT - 1)
    val trk = ui.activePart.coerceIn(0, 7)
    val normalized = slot.copy(
        slotIndex = idx,
        amt = slot.amt.coerceIn(-100, 100),
        curve = slot.curve.coerceIn(0, SMAT_CURVES.lastIndex),
        pol = slot.pol.coerceIn(0, SMAT_POLS.lastIndex),
    )
    if (idx in 0 until ui.modSlots.size) {
        ui.modSlots[idx] = normalized
    }
    val frame = WorkstationSysEx.smatWriteSlot(trk, normalized)
    sendSysEx(frame)
    return frame
}

/** Clears a single Mod Matrix slot [slotIndex] on [ui.activePart] and emits `op 115 subop 1`. */
fun clearModMatrixSlot(
    ui: FaceplateUi,
    slotIndex: Int,
    sendSysEx: (ByteArray) -> Boolean,
): ByteArray = commitModMatrixSlot(ui, ModMatrixSlot(slotIndex = slotIndex), sendSysEx)

/** Clears all 40 Mod Matrix slots on [ui.activePart] optimistically and emits `op 115 subop 2`. */
fun clearModMatrixTrack(
    ui: FaceplateUi,
    sendSysEx: (ByteArray) -> Boolean,
): ByteArray {
    val trk = ui.activePart.coerceIn(0, 7)
    for (i in 0 until ui.modSlots.size) {
        ui.modSlots[i] = ModMatrixSlot(slotIndex = i)
    }
    val frame = WorkstationSysEx.smatClearTrack(trk)
    sendSysEx(frame)
    return frame
}

/** Filters the 40 Mod Matrix slots for `ACTIVE ONLY` vs `ALL 40` display mode. */
fun filterModMatrixSlots(slots: List<ModMatrixSlot>, activeOnly: Boolean): List<ModMatrixSlot> =
    if (!activeOnly) slots else slots.filter { it.isConfigured }

private enum class PickerTarget { SOURCE, DEST }

private enum class DestCategory(val label: String) {
    ALL("ALL"),
    VOICE("VOICE/ENV"),
    ENGINE("ENGINE"),
    FX("FX/INS"),
    MATRIX("M1-40"),
}

private fun destCategoryForIndex(idx: Int): DestCategory = when {
    idx == 0 -> DestCategory.VOICE
    idx in 1..19 || idx == 45 -> DestCategory.VOICE
    idx in 20..36 || idx in 70..83 || idx in 88..91 || idx in 108..110 -> DestCategory.ENGINE
    idx in 37..44 || idx in 84..87 -> DestCategory.FX
    idx in 46..69 || idx in 92..107 -> DestCategory.MATRIX
    else -> DestCategory.ALL
}

/**
 * Full-screen dark flagship `SMAT 40` Mod Matrix Grid overlay inspired by MiniFreak / Iridium.
 * Wrapped in a platform-width `Dialog` by default so it floats cleanly over any faceplate view.
 */
@Composable
fun ModMatrixOverlay(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    onDismiss: () -> Unit,
    useDialog: Boolean = true,
) {
    val content: @Composable () -> Unit = {
        ModMatrixOverlayContent(
            theme = theme,
            feed = feed,
            ui = ui,
            onDismiss = onDismiss,
        )
    }
    if (useDialog) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            content()
        }
    } else {
        content()
    }
}

@Composable
private fun ModMatrixOverlayContent(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var activeOnly by remember { mutableStateOf(false) }
    var pickerSlot by remember { mutableStateOf<Int?>(null) }
    var pickerTarget by remember { mutableStateOf(PickerTarget.SOURCE) }
    var gridMode by remember { mutableStateOf(false) }

    val sendSysEx: (ByteArray) -> Boolean = { feed.sysexToFirmware(it) }
    val allSlots = ui.modSlots.toList()
    val visibleSlots = remember(allSlots, activeOnly) { filterModMatrixSlots(allSlots, activeOnly) }
    val activeCount = remember(allSlots) { allSlots.count { it.isActive } }
    val configuredCount = remember(allSlots) { allSlots.count { it.isConfigured } }
    val listState = rememberLazyListState()

    LaunchedEffect(ui.focusedModSlot, visibleSlots.size) {
        val target = ui.focusedModSlot
        if (target >= 0) {
            val pos = visibleSlots.indexOfFirst { it.slotIndex == target }
            if (pos >= 0) {
                listState.animateScrollToItem(pos)
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
            .padding(12.dp)
            .testTag("mod-matrix-overlay"),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxWidth < 600.dp
        val cardBg = Color(0xFF101318)
        val rowBg = Color(0xFF171B22)
        val accent = theme.led.color
        val secondaryAccent = Palette.sheetAccent

        Column(
            Modifier
                .widthIn(max = 940.dp)
                .fillMaxWidth()
                .heightIn(max = minOf(maxHeight, 700.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .clickable(remember { MutableInteractionSource() }, null) {} // consume taps inside panel
                .padding(if (compact) 10.dp else 14.dp),
        ) {
            // Header row: Title, Track T1..T4 switcher, Filter, Clear Track, Close
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BasicText(
                            "SMAT 40 MOD MATRIX",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontSize = dsp(if (compact) 12f else 14f),
                                letterSpacing = dsp(0.8f),
                                color = Palette.sheetText,
                            ),
                            maxLines = 1,
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            BasicText(
                                "$activeCount/40 ON",
                                style = TextStyle(
                                    fontFamily = RfmFonts.mono,
                                    fontSize = dsp(9.5f),
                                    color = accent,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                    BasicText(
                        "PART T${ui.activePart + 1} · $configuredCount ROUTED",
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontSize = dsp(9.5f),
                            color = Palette.sheetMuted,
                        ),
                        maxLines = 1,
                    )
                }

                // Close pill
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("mod-close")
                        .semantics { contentDescription = "Close Mod Matrix"; role = Role.Button },
                ) {
                    BasicText(
                        "CLOSE",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(10f),
                            color = Palette.sheetText,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Toolbar: T1..T4 track tabs | ALL 40 / ACTIVE ONLY | REFRESH | CLEAR TRACK
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Track selector T1..T8
                Row(
                    Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(8.dp))
                        .background(rowBg)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val trkCount = ui.trackCount.coerceIn(1, 8)
                    for (trk in 0 until trkCount) {
                        val sel = ui.activePart == trk
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) secondaryAccent else Color.Transparent)
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    ui.activePart = trk
                                    sendSysEx(WorkstationSysEx.partSelect(trk))
                                    sendSysEx(WorkstationSysEx.smatReadRange(trk, 0, 20))
                                    sendSysEx(WorkstationSysEx.smatReadRange(trk, 20, 20))
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                                .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = 5.dp)
                                .testTag("mod-trk-${trk + 1}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                "T${trk + 1}",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontSize = dsp(9.5f),
                                    color = if (sel) Palette.sheetBackground else Palette.sheetMuted2,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Filter toggle: ALL 40 / ACTIVE ONLY
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (activeOnly) accent.copy(alpha = 0.20f) else rowBg)
                        .border(
                            1.dp,
                            if (activeOnly) accent.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.12f),
                            RoundedCornerShape(8.dp),
                        )
                        .clickable(remember { MutableInteractionSource() }, null) {
                            activeOnly = !activeOnly
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 6.dp)
                        .testTag("mod-filter-toggle"),
                ) {
                    BasicText(
                        if (activeOnly) "ACTIVE ONLY" else "ALL 40",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(9.5f),
                            color = if (activeOnly) accent else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.weight(1f))

                // v5.27: LIST | GRID toggle pill (8 x 13 tactile modulation grid with live 60 fps glow)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (gridMode) secondaryAccent.copy(alpha = 0.22f) else rowBg)
                        .border(1.dp, if (gridMode) secondaryAccent else Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            gridMode = !gridMode
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = 6.dp)
                        .testTag("mod-grid-toggle"),
                ) {
                    BasicText(
                        if (gridMode) "GRID" else "LIST",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(9.5f),
                            color = if (gridMode) secondaryAccent else Palette.sheetText,
                        ),
                        maxLines = 1,
                    )
                }

                // Refresh button
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(rowBg)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            val trk = ui.activePart.coerceIn(0, 7)
                            sendSysEx(WorkstationSysEx.smatReadRange(trk, 0, 20))
                            sendSysEx(WorkstationSysEx.smatReadRange(trk, 20, 20))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = 6.dp)
                        .testTag("mod-refresh"),
                ) {
                    BasicText(
                        if (compact) "SYNC" else "REFRESH",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(9.5f),
                            color = Palette.sheetMuted2,
                        ),
                        maxLines = 1,
                    )
                }

                // Clear Track button
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.red.copy(alpha = 0.22f))
                        .border(1.dp, Palette.red.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            clearModMatrixTrack(ui, sendSysEx)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = 6.dp)
                        .testTag("mod-clear-track"),
                ) {
                    BasicText(
                        if (compact) "CLR TRK" else "CLEAR TRACK",
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(9.5f),
                            color = Color(0xFFFF8F85),
                        ),
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // v5.27: Tactile 8 x 13 Modulation Grid (with live 60 fps rtTelem[28..35] glow) or classic List
            if (gridMode) {
                val rtSeq = feed.rtTelemSeq
                val srcNames = listOf("LFO1", "LFO2", "ENV1", "MSEG", "XYZ-X", "XYZ-Y", "XYZ-Z", "FLAV")
                val srcIds = listOf(1, 11, 2, 42, 47, 48, 49, 59)
                val dstIds = listOf(2, 29, 3, 1, 4, 5, 9, 10, 70, 20, 21, 22, 23)
                val dstLabels = listOf("CUT", "RES2", "SHP", "PIT", "AMP", "PAN", "DLY", "REV", "FM", "E1", "E2", "E3", "E4")
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(rowBg)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(8.dp)
                        .testTag("mod-matrix-grid"),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.weight(1.2f))
                        for (dl in dstLabels) {
                            BasicText(
                                dl,
                                Modifier.weight(1f),
                                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(8f), color = Palette.sheetMuted2, textAlign = TextAlign.Center),
                                maxLines = 1,
                            )
                        }
                    }
                    srcNames.forEachIndexed { sr, sname ->
                        val glow = if (rtSeq >= 0) kotlin.math.abs(feed.rtTelem[28 + sr]).coerceIn(0f, 1f) else 0f
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText(
                                sname,
                                Modifier.weight(1.2f),
                                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(8.5f), color = accent.copy(alpha = 0.55f + 0.45f * glow)),
                                maxLines = 1,
                            )
                            dstIds.forEachIndexed { di, dstId ->
                                val srcId = srcIds[sr]
                                val matched = allSlots.firstOrNull { it.src == srcId && it.dst == dstId && it.isActive }
                                val cellCol = if (matched != null) {
                                    if (matched.amt >= 0) secondaryAccent.copy(alpha = 0.35f + 0.55f * glow)
                                    else Color(0xFFFF7070).copy(alpha = 0.35f + 0.55f * glow)
                                } else Color(0xFF1A2029)
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(cellCol)
                                        .border(1.dp, if (matched != null) secondaryAccent else Color.White.copy(alpha = 0.06f), RoundedCornerShape(4.dp))
                                        .clickable(remember { MutableInteractionSource() }, null) {
                                            if (matched != null) {
                                                commitModMatrixSlot(ui, matched.copy(src = 0, dst = 0, amt = 0), sendSysEx)
                                            } else {
                                                val free = allSlots.firstOrNull { !it.isConfigured } ?: allSlots.lastOrNull()
                                                if (free != null) {
                                                    commitModMatrixSlot(ui, free.copy(src = srcId, dst = dstId, amt = 50, bypass = false), sendSysEx)
                                                }
                                            }
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                        .testTag("mod-grid-$sr-$di"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (matched != null) {
                                        BasicText(
                                            "${matched.amt}",
                                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(7.5f), color = Color.White),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (visibleSlots.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(rowBg)
                        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicText(
                            "No active modulation slots on T${ui.activePart + 1}.",
                            style = TextStyle(
                                fontFamily = RfmFonts.ui,
                                fontSize = dsp(12.5f),
                                color = Palette.sheetMuted2,
                                textAlign = TextAlign.Center,
                            ),
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(secondaryAccent)
                                .clickable(remember { MutableInteractionSource() }, null) { activeOnly = false }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            BasicText(
                                "SHOW ALL 40",
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontSize = dsp(10f),
                                    color = Palette.sheetBackground,
                                ),
                            )
                        }
                    }
                }
            } else {
                val viaQuickIds = remember { intArrayOf(0, 6, 7, 3, 2, 1, 11, 49) }
                val viaQuickLabels = remember { arrayOf("VIA:-", "MODW", "AFTT", "VEL", "ENV1", "LFO1", "LFO2", "PADZ") }
                val viaStateMap = remember(ui.activePart) { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("mod-slot-list"),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(visibleSlots, key = { it.slotIndex }) { slot ->
                        val viaIdx = viaStateMap[slot.slotIndex] ?: 0
                        ModMatrixSlotCard(
                            slot = slot,
                            focused = slot.slotIndex == ui.focusedModSlot,
                            compact = compact,
                            accent = accent,
                            secondaryAccent = secondaryAccent,
                            rowBg = rowBg,
                            viaLabel = viaQuickLabels[viaIdx],
                            viaActive = viaIdx != 0,
                            onCycleVia = {
                                val nextIdx = (viaIdx + 1) % viaQuickIds.size
                                viaStateMap[slot.slotIndex] = nextIdx
                                sendSysEx(WorkstationSysEx.smatSetVia(ui.activePart, slot.slotIndex, viaQuickIds[nextIdx]))
                            },
                            onPickSource = {
                                pickerSlot = slot.slotIndex
                                pickerTarget = PickerTarget.SOURCE
                            },
                            onPickDest = {
                                pickerSlot = slot.slotIndex
                                pickerTarget = PickerTarget.DEST
                            },
                            onCommit = { updated ->
                                commitModMatrixSlot(ui, updated, sendSysEx)
                            },
                            onClear = {
                                viaStateMap.remove(slot.slotIndex)
                                sendSysEx(WorkstationSysEx.smatSetVia(ui.activePart, slot.slotIndex, 0))
                                clearModMatrixSlot(ui, slot.slotIndex, sendSysEx)
                            },
                        )
                    }
                }
            }
        }

        // Source / Destination picker sub-modal
        val targetSlotIdx = pickerSlot
        if (targetSlotIdx != null && targetSlotIdx in 0 until ui.modSlots.size) {
            val currentSlot = ui.modSlots[targetSlotIdx]
            ModParamPickerModal(
                target = pickerTarget,
                slot = currentSlot,
                accent = accent,
                secondaryAccent = secondaryAccent,
                onSelectIndex = { chosenIdx ->
                    val updated = when (pickerTarget) {
                        PickerTarget.SOURCE -> {
                            val autoAmt = if (currentSlot.amt == 0 && chosenIdx != 0) 25 else currentSlot.amt
                            currentSlot.copy(src = chosenIdx, amt = autoAmt)
                        }
                        PickerTarget.DEST -> {
                            val autoAmt = if (currentSlot.amt == 0 && chosenIdx != 0) 25 else currentSlot.amt
                            currentSlot.copy(dst = chosenIdx, amt = autoAmt)
                        }
                    }
                    commitModMatrixSlot(ui, updated, sendSysEx)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    pickerSlot = null
                },
                onDismiss = { pickerSlot = null },
            )
        }
    }
}

@Composable
private fun ModMatrixSlotCard(
    slot: ModMatrixSlot,
    focused: Boolean,
    compact: Boolean,
    accent: Color,
    secondaryAccent: Color,
    rowBg: Color,
    viaLabel: String,
    viaActive: Boolean,
    onCycleVia: () -> Unit,
    onPickSource: () -> Unit,
    onPickDest: () -> Unit,
    onCommit: (ModMatrixSlot) -> Unit,
    onClear: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val idx = slot.slotIndex
    val active = slot.isActive
    val bypassed = slot.bypass
    val borderColor = when {
        focused -> secondaryAccent
        active -> accent.copy(alpha = 0.42f)
        bypassed && slot.isConfigured -> Palette.orange.copy(alpha = 0.35f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val cardAlphaBg = if (focused) Color(0xFF1E2934) else if (active) Color(0xFF1A2029) else rowBg

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cardAlphaBg)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("mod-slot-$idx"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Row 1: Slot # | Source Pill -> Dest Pill | Bypass | Clear Slot
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Slot number badge
            Row(
                Modifier
                    .width(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                active -> accent
                                bypassed && slot.isConfigured -> Palette.orange
                                else -> Palette.sheetDim
                            }
                        )
                )
                BasicText(
                    "%02d".format(idx + 1),
                    style = TextStyle(
                        fontFamily = RfmFonts.mono,
                        fontSize = dsp(9.5f),
                        color = if (active) Palette.sheetText else Palette.sheetMuted,
                    ),
                    maxLines = 1,
                )
            }

            // Source selector pill
            SelectorPill(
                prefix = "SRC",
                value = smatSourceLabel(slot.src),
                populated = slot.src != 0,
                accent = accent,
                tag = "mod-src-$idx",
                onClick = onPickSource,
                modifier = Modifier.weight(1f),
            )

            BasicText(
                "→",
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontSize = dsp(10.5f),
                    color = if (active) accent else Palette.sheetDim,
                ),
            )

            // Destination selector pill
            SelectorPill(
                prefix = "DST",
                value = smatDestLabel(slot.dst),
                populated = slot.dst != 0,
                accent = secondaryAccent,
                tag = "mod-dst-$idx",
                onClick = onPickDest,
                modifier = Modifier.weight(1f),
            )

            // BYPASS toggle
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (bypassed) Palette.orange.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        1.dp,
                        if (bypassed) Palette.orange.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.12f),
                        RoundedCornerShape(6.dp),
                    )
                    .clickable(remember { MutableInteractionSource() }, null) {
                        onCommit(slot.copy(bypass = !slot.bypass))
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .padding(horizontal = 7.dp, vertical = 5.dp)
                    .testTag("mod-bypass-$idx"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    if (bypassed) "BYP" else "ON",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(8.5f),
                        color = if (bypassed) Palette.orange else if (active) accent else Palette.sheetMuted,
                    ),
                    maxLines = 1,
                )
            }

            // CLEAR SLOT button
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        onClear()
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .padding(horizontal = 7.dp, vertical = 5.dp)
                    .testTag("mod-clear-$idx"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "CLR",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(8.5f),
                        color = Palette.sheetMuted2,
                    ),
                    maxLines = 1,
                )
            }
        }

        // Row 2: Bipolar Slider (-100..+100) + Curve pill + Polarity pill
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BipolarAmountSlider(
                amt = slot.amt,
                accent = if (bypassed) Palette.sheetMuted else accent,
                negativeAccent = if (bypassed) Palette.sheetMuted else secondaryAccent,
                tag = "mod-amt-$idx",
                onAmtChange = { nextAmt ->
                    if (nextAmt != slot.amt) {
                        onCommit(slot.copy(amt = nextAmt))
                    }
                },
                modifier = Modifier.weight(1f).height(26.dp),
            )

            // Signed numeric readout + quick zero tap
            Box(
                Modifier
                    .width(if (compact) 46.dp else 52.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        if (slot.amt != 0) {
                            onCommit(slot.copy(amt = 0))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val txt = when {
                    slot.amt > 0 -> "+${slot.amt}%"
                    else -> "${slot.amt}%"
                }
                BasicText(
                    txt,
                    style = TextStyle(
                        fontFamily = RfmFonts.mono,
                        fontSize = dsp(9.5f),
                        color = when {
                            bypassed -> Palette.sheetMuted
                            slot.amt > 0 -> accent
                            slot.amt < 0 -> secondaryAccent
                            else -> Palette.sheetMuted
                        },
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }

            // Curve selector pill (LIN/EXP/LOG/S-CRV/STEP)
            Box(
                Modifier
                    .width(if (compact) 54.dp else 62.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        val nextCurve = (slot.curve + 1) % SMAT_CURVES.size
                        onCommit(slot.copy(curve = nextCurve))
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("mod-curve-$idx"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    smatCurveLabel(slot.curve),
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(8.5f),
                        color = Palette.sheetText,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }

            // Polarity selector pill (BI/UNI/ABS/GATE)
            Box(
                Modifier
                    .width(if (compact) 46.dp else 54.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        val nextPol = (slot.pol + 1) % SMAT_POLS.size
                        onCommit(slot.copy(pol = nextPol))
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("mod-pol-$idx"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    smatPolLabel(slot.pol),
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(8.5f),
                        color = Palette.sheetMuted2,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }

            // v5.28 VIA secondary depth modulator pill (ED_CRV op 94 sub 15)
            Box(
                Modifier
                    .width(if (compact) 46.dp else 54.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (viaActive) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        1.dp,
                        if (viaActive) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f),
                        RoundedCornerShape(6.dp),
                    )
                    .clickable(remember { MutableInteractionSource() }, null) {
                        onCycleVia()
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    .testTag("mod-via-$idx"),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    viaLabel,
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(8.0f),
                        color = if (viaActive) accent else Palette.sheetMuted2,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SelectorPill(
    prefix: String,
    value: String,
    populated: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (populated) accent.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.28f))
            .border(
                1.dp,
                if (populated) accent.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.10f),
                RoundedCornerShape(6.dp),
            )
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            prefix,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(7.5f),
                color = Palette.sheetMuted,
            ),
            maxLines = 1,
        )
        BasicText(
            value,
            Modifier.weight(1f),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(9.5f),
                color = if (populated) Palette.sheetText else Palette.sheetMuted,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(9.5f)),
        )
    }
}

@Composable
private fun BipolarAmountSlider(
    amt: Int,
    accent: Color,
    negativeAccent: Color,
    tag: String,
    onAmtChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var latestAmt by remember(amt) { mutableStateOf(amt) }
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.40f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(6.dp))
            .testTag(tag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val w = this.size.width.toFloat().coerceAtLeast(1f)
                    fun computeAmt(px: Float): Int =
                        (((px / w).coerceIn(0f, 1f) - 0.5f) * 200f).roundToInt().coerceIn(-100, 100)

                    var lastSent = computeAmt(down.position.x)
                    if (lastSent != latestAmt) {
                        latestAmt = lastSent
                        onAmtChange(lastSent)
                        if (lastSent == 0) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        val next = computeAmt(c.position.x)
                        if (next != lastSent) {
                            lastSent = next
                            latestAmt = next
                            onAmtChange(next)
                            if (next == 0 || abs(next) == 100) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val midX = size.width / 2f
            val trackH = size.height * 0.44f
            val trackY = (size.height - trackH) / 2f
            val cr = CornerRadius(3f * density)

            // Center rail
            drawRoundRect(
                color = Color.White.copy(alpha = 0.08f),
                topLeft = Offset(4f * density, trackY),
                size = Size((size.width - 8f * density).coerceAtLeast(1f), trackH),
                cornerRadius = cr,
            )

            // Bipolar fill bar from center
            val clamped = amt.coerceIn(-100, 100)
            val usableHalf = ((size.width - 8f * density) / 2f).coerceAtLeast(1f)
            if (clamped != 0) {
                val barW = (abs(clamped) / 100f) * usableHalf
                val barX = if (clamped > 0) midX else midX - barW
                drawRoundRect(
                    color = (if (clamped > 0) accent else negativeAccent).copy(alpha = 0.78f),
                    topLeft = Offset(barX, trackY),
                    size = Size(barW, trackH),
                    cornerRadius = cr,
                )
            }

            // Center 0 tick
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(midX, 3f * density),
                end = Offset(midX, size.height - 3f * density),
                strokeWidth = 1.2f * density,
            )

            // Thumb marker
            val thumbX = midX + (clamped / 100f) * usableHalf
            drawCircle(
                color = if (clamped == 0) Palette.sheetMuted2 else Palette.sheetText,
                radius = 4.5f * density,
                center = Offset(thumbX, size.height / 2f),
            )
        }
    }
}

@Composable
private fun ModParamPickerModal(
    target: PickerTarget,
    slot: ModMatrixSlot,
    accent: Color,
    secondaryAccent: Color,
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var destCategory by remember(target) { mutableStateOf(DestCategory.ALL) }
    val allItems = if (target == PickerTarget.SOURCE) SMAT_SOURCES else SMAT_DESTS
    val currentVal = if (target == PickerTarget.SOURCE) slot.src else slot.dst
    val activeAccent = if (target == PickerTarget.SOURCE) accent else secondaryAccent
    val indexedItems = remember(target, destCategory) {
        allItems.mapIndexed { idx, name -> idx to name }.filter { (idx, _) ->
            target == PickerTarget.SOURCE || destCategory == DestCategory.ALL || destCategoryForIndex(idx) == destCategory
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
            .padding(16.dp)
            .testTag("mod-picker-modal"),
        contentAlignment = Alignment.Center,
    ) {
        val cols = if (maxWidth < 460.dp) 3 else 5
        Column(
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .heightIn(max = minOf(maxHeight, 560.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF151922))
                .border(1.dp, activeAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    "SLOT ${"%02d".format(slot.slotIndex + 1)} · ${if (target == PickerTarget.SOURCE) "SOURCE" else "DESTINATION"}",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(12f),
                        color = activeAccent,
                    ),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    BasicText(
                        "BACK",
                        style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(9.5f), color = Palette.sheetText),
                    )
                }
            }

            if (target == PickerTarget.DEST) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (cat in DestCategory.entries) {
                        val sel = destCategory == cat
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) activeAccent else Color.White.copy(alpha = 0.08f))
                                .clickable(remember { MutableInteractionSource() }, null) { destCategory = cat }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                cat.label,
                                style = TextStyle(
                                    fontFamily = RfmFonts.hardware,
                                    fontSize = dsp(8.5f),
                                    color = if (sel) Palette.sheetBackground else Palette.sheetMuted2,
                                ),
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(8.5f)),
                            )
                        }
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                for (row in indexedItems.chunked(cols)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        for ((idx, label) in row) {
                            val selected = idx == currentVal
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) activeAccent else Color.White.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        if (selected) activeAccent else Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(7.dp),
                                    )
                                    .clickable(remember { MutableInteractionSource() }, null) { onSelectIndex(idx) }
                                    .padding(horizontal = 4.dp)
                                    .testTag("mod-pick-${target.name.lowercase()}-$idx"),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    label,
                                    style = TextStyle(
                                        fontFamily = RfmFonts.hardware,
                                        fontSize = dsp(9.5f),
                                        color = if (selected) Palette.sheetBackground else Palette.sheetText,
                                        textAlign = TextAlign.Center,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(9.5f)),
                                )
                            }
                        }
                        repeat(cols - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
