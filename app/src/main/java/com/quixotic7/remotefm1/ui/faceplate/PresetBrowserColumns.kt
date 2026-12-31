// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Extracted from PresetBrowserOverlay.kt: multi-column sidebars, patch list, and compact strips.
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.preset.CatalogEngine
import com.quixotic7.remotefm1.preset.CatalogPreset
import com.quixotic7.remotefm1.preset.Cat2
import com.quixotic7.remotefm1.preset.PresetSetlist
import com.quixotic7.remotefm1.preset.PresetSource
import com.quixotic7.remotefm1.preset.SourceFilter
import com.quixotic7.remotefm1.preset.WorkstationEngineFamily
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

@Composable
internal fun SourceFilterColumn(
    selectedSource: SourceFilter,
    counts: Map<SourceFilter, Int>,
    engineCount: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onSelect: (SourceFilter) -> Unit,
) {
    BrowserColumnShell(title = "SOURCE & FAVS", modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for ((sf, label) in BROWSER_SOURCES) {
                val count = counts[sf] ?: 0
                val active = selectedSource == sf
                val rowLabel = if (sf == SourceFilter.FACTORY) "FACTORY ($engineCount)" else label
                BrowserSidebarRow(
                    label = rowLabel,
                    count = count,
                    active = active,
                    accent = accent,
                    tag = "preset-source-${sf.name.lowercase()}",
                    onClick = { onSelect(sf) },
                )
            }
        }
    }
}

@Composable
internal fun Cat2FilterColumn(
    selectedCat2: Cat2?,
    counts: Map<Cat2, Int>,
    accent: Color,
    modifier: Modifier = Modifier,
    onSelect: (Cat2?) -> Unit,
) {
    val totalCount = counts.values.sum()
    BrowserColumnShell(title = "CATEGORY", modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BrowserSidebarRow(
                label = "ALL",
                count = totalCount,
                active = selectedCat2 == null,
                accent = accent,
                tag = "preset-cat-all",
                onClick = { onSelect(null) },
            )
            for (c in BROWSER_CAT2_ORDER) {
                val cnt = counts[c] ?: 0
                if (cnt > 0 || selectedCat2 == c) {
                    BrowserSidebarRow(
                        label = c.label,
                        count = cnt,
                        active = selectedCat2 == c,
                        accent = accent,
                        tag = "preset-cat-${c.name.lowercase()}",
                        onClick = { onSelect(if (selectedCat2 == c) null else c) },
                    )
                }
            }
            val noneCnt = counts[Cat2.NONE] ?: 0
            if (noneCnt > 0 || selectedCat2 == Cat2.NONE) {
                BrowserSidebarRow(
                    label = "UNCATEG",
                    count = noneCnt,
                    active = selectedCat2 == Cat2.NONE,
                    accent = accent,
                    tag = "preset-cat-none",
                    onClick = { onSelect(if (selectedCat2 == Cat2.NONE) null else Cat2.NONE) },
                )
            }
        }
    }
}

@Composable
internal fun EngineFamilyColumn(
    engines: List<CatalogEngine>,
    engineCounts: Map<Int, Int>,
    selectedFamily: WorkstationEngineFamily?,
    selectedEngineId: Int?,
    expandedFamilies: Map<WorkstationEngineFamily, Boolean>,
    accent: Color,
    modifier: Modifier = Modifier,
    onSelectAll: () -> Unit,
    onSelectFamily: (WorkstationEngineFamily) -> Unit,
    onToggleExpand: (WorkstationEngineFamily) -> Unit,
    onSelectEngine: (Int) -> Unit,
) {
    val totalCount = engineCounts.values.sum()
    val grouped = remember(engines) {
        WorkstationEngineFamily.entries.associateWith { fam ->
            engines.filter { it.family == fam }
        }
    }

    BrowserColumnShell(title = "ENGINE / FAMILY", modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BrowserSidebarRow(
                label = "ALL (${engines.size})",
                count = totalCount,
                active = selectedFamily == null && selectedEngineId == null,
                accent = accent,
                tag = "preset-engine-all",
                onClick = onSelectAll,
            )

            for (fam in WorkstationEngineFamily.entries) {
                val famEngines = grouped[fam].orEmpty()
                val famCount = famEngines.sumOf { engineCounts[it.id] ?: 0 }
                val famActive = selectedFamily == fam && selectedEngineId == null
                val expanded = expandedFamilies[fam] == true || selectedFamily == fam ||
                    famEngines.any { it.id == selectedEngineId }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (famActive) accent else Palette.sheetRaised.copy(alpha = 0.85f))
                        .border(1.dp, if (famActive) accent else Palette.sheetBorder, RoundedCornerShape(7.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {
                            onSelectFamily(fam)
                        }
                        .padding(horizontal = 7.dp, vertical = 7.dp)
                        .testTag("preset-family-${fam.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BasicText(
                        if (expanded) "▾" else "▸",
                        Modifier
                            .clickable(remember { MutableInteractionSource() }, null) { onToggleExpand(fam) }
                            .padding(end = 2.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(13f),
                            color = if (famActive) Palette.sheetBackground else Palette.sheetMuted2,
                        ),
                    )
                    BasicText(
                        fam.label.uppercase(),
                        Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(12.5f),
                            color = if (famActive) Palette.sheetBackground else Palette.sheetText,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        "$famCount",
                        style = TextStyle(
                            fontFamily = RfmFonts.mono,
                            fontSize = dsp(12f),
                            color = if (famActive) Palette.sheetBackground else Palette.sheetMuted2,
                        ),
                        maxLines = 1,
                    )
                }

                if (expanded) {
                    for (eng in famEngines) {
                        val cnt = engineCounts[eng.id] ?: 0
                        if (cnt > 0 || selectedEngineId == eng.id) {
                            val engActive = selectedEngineId == eng.id
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (engActive) accent.copy(alpha = 0.24f) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (engActive) accent else Color.Transparent,
                                        RoundedCornerShape(6.dp),
                                    )
                                    .clickable(remember { MutableInteractionSource() }, null) {
                                        onSelectEngine(eng.id)
                                    }
                                    .padding(horizontal = 7.dp, vertical = 7.dp)
                                    .testTag("preset-engine-${eng.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                BasicText(
                                    "#${eng.id} ${eng.name}",
                                    Modifier.weight(1f),
                                    style = TextStyle(
                                        fontFamily = RfmFonts.hardware,
                                        fontSize = dsp(12.5f),
                                        color = if (engActive) accent else Palette.sheetText,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                BasicText(
                                    "$cnt",
                                    style = TextStyle(
                                        fontFamily = RfmFonts.mono,
                                        fontSize = dsp(12f),
                                        color = if (engActive) accent else Palette.sheetMuted2,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PatchListColumn(
    presets: List<CatalogPreset>,
    favorites: Set<String>,
    activePresetId: String?,
    activeSetlist: PresetSetlist? = null,
    accent: Color,
    cyan: Color,
    modifier: Modifier = Modifier,
    onSelectPreset: (CatalogPreset) -> Unit,
    onToggleFavorite: (CatalogPreset) -> Unit,
    onToggleSetlistMember: (PresetSetlist, CatalogPreset) -> Unit = { _, _ -> },
    onMoveSetlistItem: (PresetSetlist, Int, Int) -> Unit = { _, _, _ -> },
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activePresetId, presets) {
        if (activePresetId != null && presets.isNotEmpty()) {
            val idx = presets.indexOfFirst { it.id == activePresetId }
            if (idx >= 0) {
                val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == idx }
                if (!visible) listState.scrollToItem(idx)
            }
        }
    }
    BrowserColumnShell(
        title = if (activeSetlist != null) "SETLIST: ${activeSetlist.name} (${presets.size})" else "PATCHES (${presets.size})",
        modifier = modifier,
    ) {
        if (presets.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText(
                    if (activeSetlist != null) "Setlist is empty. Tap + Active above or switch to ALL to add presets."
                    else "No patches match the active filters.",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(15f), color = Palette.sheetMuted2, textAlign = TextAlign.Center),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("preset-patch-list"),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(presets, key = { it.id }) { preset ->
                    val isSelected = activePresetId == preset.id
                    val isFav = preset.id in favorites
                    val slIdx = activeSetlist?.presetKeys?.indexOf(preset.id) ?: -1
                    PatchRowCard(
                        preset = preset,
                        selected = isSelected,
                        isFavorite = isFav,
                        accent = accent,
                        cyan = cyan,
                        inSetlist = activeSetlist != null && slIdx >= 0,
                        canMoveUp = activeSetlist != null && slIdx > 0,
                        canMoveDown = activeSetlist != null && slIdx >= 0 && slIdx < activeSetlist.presetKeys.lastIndex,
                        onSelect = { onSelectPreset(preset) },
                        onToggleFavorite = { onToggleFavorite(preset) },
                        onMoveUp = { if (activeSetlist != null && slIdx > 0) onMoveSetlistItem(activeSetlist, slIdx, slIdx - 1) },
                        onMoveDown = { if (activeSetlist != null && slIdx >= 0) onMoveSetlistItem(activeSetlist, slIdx, slIdx + 1) },
                        onRemoveFromSetlist = { if (activeSetlist != null) onToggleSetlistMember(activeSetlist, preset) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PatchRowCard(
    preset: CatalogPreset,
    selected: Boolean,
    isFavorite: Boolean,
    accent: Color,
    cyan: Color,
    inSetlist: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onRemoveFromSetlist: () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else Palette.sheetRaised.copy(alpha = 0.72f))
            .border(1.dp, if (selected) accent else Palette.sheetBorder, RoundedCornerShape(9.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onSelect() }
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("preset-row-${preset.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    preset.name,
                    Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = RfmFonts.ui,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = dsp(16.5f),
                        color = if (selected) accent else Palette.sheetText,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (preset.author.isNotBlank()) {
                    BasicText(
                        preset.author,
                        style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(13f), color = Palette.sheetMuted2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                SmallMetaPill(
                    text = "#${preset.engineId} ${preset.engineName}",
                    bg = Color.Black.copy(alpha = 0.28f),
                    fg = accent,
                )
                if (preset.cat2 != Cat2.NONE) {
                    SmallMetaPill(
                        text = preset.cat2.label,
                        bg = cyan.copy(alpha = 0.14f),
                        fg = cyan,
                    )
                }
                if (preset.wtRefs.isNotEmpty()) {
                    val wtShort = preset.wtRefs.first().substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
                    SmallMetaPill(
                        text = "WT: ${wtShort.ifBlank { "1" }}",
                        bg = Palette.orange.copy(alpha = 0.15f),
                        fg = Palette.orange,
                    )
                }
                if (preset.isMetaPreset) {
                    SmallMetaPill(
                        text = "META ${preset.trackCount}T",
                        bg = accent.copy(alpha = 0.20f),
                        fg = accent,
                    )
                    if (preset.hasPattern) {
                        SmallMetaPill(
                            text = "PAT",
                            bg = Palette.playGlyph.copy(alpha = 0.16f),
                            fg = Palette.playGlyph,
                        )
                    }
                    if (preset.hasFx) {
                        SmallMetaPill(
                            text = "FX",
                            bg = cyan.copy(alpha = 0.14f),
                            fg = cyan,
                        )
                    }
                }
                if (preset.source == PresetSource.SURGE_LOCAL || preset.source == PresetSource.USER) {
                    SmallMetaPill(
                        text = preset.source.label,
                        bg = Color.White.copy(alpha = 0.08f),
                        fg = Palette.sheetMuted2,
                    )
                }
            }
        }

        if (inSetlist) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Palette.sheetRaised)
                        .clickable(enabled = canMoveUp) { onMoveUp() },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("↑", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(13f), color = if (canMoveUp) Palette.sheetText else Palette.sheetMuted))
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Palette.sheetRaised)
                        .clickable(enabled = canMoveDown) { onMoveDown() },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("↓", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(13f), color = if (canMoveDown) Palette.sheetText else Palette.sheetMuted))
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Palette.orange.copy(alpha = 0.18f))
                        .clickable { onRemoveFromSetlist() },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("×", style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(14f), color = Palette.orange))
                }
            }
        }

        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isFavorite) Color(0xFFF5B731).copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.22f))
                .border(
                    1.dp,
                    if (isFavorite) Color(0xFFF5B731).copy(alpha = 0.75f) else Palette.sheetBorder,
                    RoundedCornerShape(8.dp),
                )
                .clickable(remember { MutableInteractionSource() }, null) { onToggleFavorite() }
                .testTag("preset-fav-${preset.id}")
                .semantics {
                    contentDescription = if (isFavorite) "Remove ${preset.name} from favorites" else "Add ${preset.name} to favorites"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                if (isFavorite) "★" else "☆",
                style = TextStyle(
                    fontFamily = RfmFonts.ui,
                    fontSize = dsp(19f),
                    color = if (isFavorite) Color(0xFFF5B731) else Palette.sheetMuted2,
                ),
            )
        }
    }
}

@Composable
private fun BrowserColumnShell(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(12.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            title,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(12f),
                letterSpacing = dsp(0.7f),
                color = Palette.sheetMuted2,
            ),
            maxLines = 1,
        )
        Box(Modifier.fillMaxWidth().weight(1f)) {
            content()
        }
    }
}

@Composable
private fun BrowserSidebarRow(
    label: String,
    count: Int,
    active: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) accent else Palette.sheetRaised.copy(alpha = 0.65f))
            .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(7.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag)
            .semantics {
                this.selected = active
                role = Role.Tab
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            label,
            Modifier.weight(1f),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(13f),
                color = if (active) Palette.sheetBackground else Palette.sheetText,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        BasicText(
            "$count",
            style = TextStyle(
                fontFamily = RfmFonts.mono,
                fontSize = dsp(12.5f),
                color = if (active) Palette.sheetBackground else Palette.sheetMuted2,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun CompactSourceStrip(
    selectedSource: SourceFilter,
    counts: Map<SourceFilter, Int>,
    engineCount: Int,
    accent: Color,
    onSelect: (SourceFilter) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        for ((sf, label) in BROWSER_SOURCES) {
            val active = selectedSource == sf
            val count = counts[sf] ?: 0
            val chipLabel = if (sf == SourceFilter.FACTORY) "FACTORY ($engineCount)" else label
            CompactChip("$chipLabel ($count)", active, accent, "preset-source-${sf.name.lowercase()}") { onSelect(sf) }
        }
    }
}

@Composable
internal fun CompactCat2Strip(
    selectedCat2: Cat2?,
    counts: Map<Cat2, Int>,
    accent: Color,
    onSelect: (Cat2?) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        CompactChip("ALL (${counts.values.sum()})", selectedCat2 == null, accent, "preset-cat-all") { onSelect(null) }
        for (c in BROWSER_CAT2_ORDER) {
            val cnt = counts[c] ?: 0
            if (cnt > 0 || selectedCat2 == c) {
                CompactChip("${c.label} ($cnt)", selectedCat2 == c, accent, "preset-cat-${c.name.lowercase()}") {
                    onSelect(if (selectedCat2 == c) null else c)
                }
            }
        }
    }
}

@Composable
internal fun CompactEngineStrip(
    engines: List<CatalogEngine>,
    engineCounts: Map<Int, Int>,
    selectedFamily: WorkstationEngineFamily?,
    selectedEngineId: Int?,
    accent: Color,
    onSelectAll: () -> Unit,
    onSelectFamily: (WorkstationEngineFamily) -> Unit,
    onSelectEngine: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        CompactChip("ALL ENG", selectedFamily == null && selectedEngineId == null, accent, "preset-engine-all", onSelectAll)
        for (fam in WorkstationEngineFamily.entries) {
            CompactChip(
                fam.label.uppercase(),
                selectedFamily == fam && selectedEngineId == null,
                accent,
                "preset-family-${fam.name.lowercase()}",
            ) { onSelectFamily(fam) }
        }
        for (eng in engines) {
            val cnt = engineCounts[eng.id] ?: 0
            if (cnt > 0 || selectedEngineId == eng.id) {
                CompactChip(
                    "#${eng.id} ${eng.name} ($cnt)",
                    selectedEngineId == eng.id,
                    accent,
                    "preset-engine-${eng.id}",
                ) { onSelectEngine(eng.id) }
            }
        }
    }
}

@Composable
private fun CompactChip(
    label: String,
    active: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent else Palette.sheetSurface)
            .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(8.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 9.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(12f),
                color = if (active) Palette.sheetBackground else Palette.sheetText,
            ),
            maxLines = 1,
        )
    }
}
