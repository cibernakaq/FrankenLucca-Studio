// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Extracted from PresetBrowserOverlay.kt: top bar, dialogs, setlists strip, expansion bar, and shared pills.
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.quixotic7.remotefm1.preset.PackInstallState
import com.quixotic7.remotefm1.preset.PresetSetlist
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

@Composable
internal fun BrowserTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    filteredCount: Int,
    activeTrack: Int,
    trackCount: Int = 8,
    onSelectTrack: (Int) -> Unit,
    packPanelOpen: Boolean,
    hasExpansionOrMount: Boolean,
    compact: Boolean,
    accent: Color,
    cyan: Color,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit,
    onImportFxp: () -> Unit,
    onSaveMeta: () -> Unit,
    isSavingMeta: Boolean,
    sortAz: Boolean,
    onToggleSortAz: () -> Unit,
    engOnly: Boolean,
    onToggleEngOnly: () -> Unit,
    keepOpen: Boolean = true,
    onToggleKeepOpen: () -> Unit = {},
    onTogglePackPanel: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                "PRESET BROWSER ($filteredCount)",
                Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(if (compact) 15.5f else 18f),
                    letterSpacing = dsp(0.7f),
                    color = Palette.sheetText,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Active Track target selector T1..T8
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.sheetSurface)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (t in 0 until trackCount.coerceIn(1, 8)) {
                    val active = activeTrack == t
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) accent else Color.Transparent)
                            .clickable(remember { MutableInteractionSource() }, null) { onSelectTrack(t) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("preset-browser-trk-${t + 1}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "T${t + 1}",
                            style = TextStyle(
                                fontFamily = RfmFonts.hardware,
                                fontWeight = FontWeight.Bold,
                                fontSize = dsp(12f),
                                color = if (active) Palette.sheetBackground else Palette.sheetMuted2,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("preset-browser-close")
                    .semantics { contentDescription = "Close preset browser"; role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "CLOSE",
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(13f),
                        color = Palette.sheetText,
                    ),
                    maxLines = 1,
                )
            }
        }

        // Search input + Prev/Next + Import + Save .F12 + Surge Pack
        val searchBox: @Composable (Modifier) -> Unit = { boxMod ->
            Row(
                boxMod
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF0C1016))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        BasicText(
                            if (compact) "Search or AUTH= CAT= ENG= TAG=" else "Search presets or AUTH= CAT= ENG= TAG= WT=",
                            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(15f), color = Palette.sheetMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        cursorBrush = SolidColor(cyan),
                        textStyle = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(15f), color = Palette.sheetText),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {}),
                        modifier = Modifier.fillMaxWidth().testTag("preset-browser-search"),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Palette.sheetRaised)
                            .clickable(remember { MutableInteractionSource() }, null) { onQueryChange("") }
                            .testTag("preset-browser-search-clear"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "X",
                            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(12f), color = Palette.sheetText),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        val actionPills: @Composable () -> Unit = {
            ActionPillButton(
                if (sortAz) "A-Z" else "ORIG",
                "preset-browser-sort-toggle",
                if (sortAz) accent.copy(alpha = 0.22f) else Palette.sheetRaised,
                if (sortAz) accent else Palette.sheetText,
                border = if (sortAz) accent.copy(alpha = 0.65f) else Palette.sheetBorder,
                onClick = onToggleSortAz,
            )
            ActionPillButton(
                if (engOnly) "ENG" else "ALL",
                "preset-browser-eng-toggle",
                if (engOnly) cyan.copy(alpha = 0.22f) else Palette.sheetRaised,
                if (engOnly) cyan else Palette.sheetText,
                border = if (engOnly) cyan.copy(alpha = 0.65f) else Palette.sheetBorder,
                onClick = onToggleEngOnly,
            )
            ActionPillButton(
                if (keepOpen) "KEEP OPEN" else "AUTO CLOSE",
                "preset-browser-keep-open",
                if (keepOpen) accent.copy(alpha = 0.20f) else Palette.sheetRaised,
                if (keepOpen) accent else Palette.sheetMuted2,
                border = if (keepOpen) accent.copy(alpha = 0.65f) else Palette.sheetBorder,
                onClick = onToggleKeepOpen,
            )
            ActionPillButton("◀ PREV", "preset-browser-prev", Palette.sheetRaised, Palette.sheetText, onClick = onStepPrev)
            ActionPillButton("NEXT ▶", "preset-browser-next", Palette.sheetRaised, Palette.sheetText, onClick = onStepNext)
            ActionPillButton(
                if (compact) "IMPORT" else "Import .fxp/.u2p/.f12",
                "preset-import-fxp",
                cyan.copy(alpha = 0.16f),
                cyan,
                border = cyan.copy(alpha = 0.55f),
                onClick = onImportFxp,
            )
            ActionPillButton(
                if (isSavingMeta) "SAVING…" else "SAVE .F12",
                "preset-save-f12",
                accent.copy(alpha = 0.18f),
                accent,
                border = accent.copy(alpha = 0.65f),
                enabled = !isSavingMeta,
                onClick = onSaveMeta,
            )
            ActionPillButton(
                if (compact) "PACK" else "Surge Pack / Folder",
                "preset-pack-toggle",
                if (packPanelOpen) accent else Palette.sheetRaised,
                if (packPanelOpen) Palette.sheetBackground else if (hasExpansionOrMount) cyan else Palette.sheetText,
                border = if (packPanelOpen) accent else if (hasExpansionOrMount) cyan.copy(alpha = 0.55f) else Palette.sheetBorder,
                onClick = onTogglePackPanel,
            )
        }

        if (compact) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                searchBox(Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    actionPills()
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                searchBox(Modifier.weight(1f))
                actionPills()
            }
        }
    }
}

@Composable
internal fun SaveMetaPresetDialog(
    defaultName: String,
    busy: Boolean,
    accent: Color,
    cyan: Color,
    onSave: (name: String, isUlp3: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(defaultName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "felucca_meta" }) }
    var isUlp3 by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(min = 260.dp, max = 380.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.sheetBackground)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .testTag("save-meta-dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                "SAVE META-PRESET (.F12 / ULP3)",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(12.5f), color = Palette.sheetText),
            )
            BasicText(
                "Exports live multi-track engines, routing, FX & patterns via ED_CRV op 87 ns=0 into SAF + preset catalog.",
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11.5f), color = Palette.sheetMuted2),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0C1016))
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    cursorBrush = SolidColor(cyan),
                    textStyle = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(12f), color = Palette.sheetText),
                    modifier = Modifier.fillMaxWidth().testTag("save-meta-name"),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionPillButton(
                    label = ".F12 PROJECT",
                    tag = "save-meta-fmt-f12",
                    bg = if (!isUlp3) accent else Palette.sheetRaised,
                    fg = if (!isUlp3) Palette.sheetBackground else Palette.sheetText,
                    border = if (!isUlp3) accent else Palette.sheetBorder,
                    enabled = !busy,
                    onClick = { isUlp3 = false },
                )
                ActionPillButton(
                    label = ".U3P ULP3 META",
                    tag = "save-meta-fmt-ulp3",
                    bg = if (isUlp3) cyan else Palette.sheetRaised,
                    fg = if (isUlp3) Palette.sheetBackground else Palette.sheetText,
                    border = if (isUlp3) cyan else Palette.sheetBorder,
                    enabled = !busy,
                    onClick = { isUlp3 = true },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                ActionPillButton("CANCEL", "save-meta-cancel", Palette.sheetRaised, Palette.sheetMuted2, enabled = !busy, onClick = onDismiss)
                Spacer(Modifier.width(8.dp))
                ActionPillButton(
                    label = if (busy) "EXPORTING…" else "EXPORT & SAVE",
                    tag = "save-meta-confirm",
                    bg = accent,
                    fg = Palette.sheetBackground,
                    border = accent,
                    enabled = !busy,
                    onClick = { onSave(name, isUlp3) },
                )
            }
        }
    }
}

@Composable
internal fun ActionPillButton(
    label: String,
    tag: String,
    bg: Color,
    fg: Color,
    border: Color = Palette.sheetBorder,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) bg else bg.copy(alpha = 0.45f))
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(horizontal = 9.dp)
            .testTag(tag)
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(12f),
                color = if (enabled) fg else fg.copy(alpha = 0.45f),
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun ExpansionAndMountBar(
    status: com.quixotic7.remotefm1.preset.PackAvailabilityStatus,
    installState: PackInstallState,
    cyan: Color,
    accent: Color,
    onDownloadOrInstallLocal: () -> Unit,
    onInstallZipSaf: () -> Unit,
    onMountFolderSaf: () -> Unit,
    onUnmountFolder: () -> Unit,
    onCancelInstall: () -> Unit,
) {
    val busy = installState is PackInstallState.Checking ||
        installState is PackInstallState.Downloading ||
        installState is PackInstallState.Extracting ||
        installState is PackInstallState.Mounting

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, cyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("preset-pack-panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText(
                    "SURGE XT DATA PACKS & FOLDER MOUNT",
                    style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), letterSpacing = dsp(0.6f), color = cyan),
                )
                val baseText = if (status.basePackInstalled) "Base: 641 Factory + 221 WT ready" else "Base: Catalog loaded (${status.presetCount} presets)"
                val fullText = when {
                    status.fullExpansionInstalled -> "Full Expansion: 3,563 Presets + 1,097 WT installed"
                    status.localExpansionZipFound != null -> "Local Expansion ZIP found: ${status.localExpansionZipFound.name}"
                    else -> "Full Expansion (3,563 Presets + 1,097 WT): Ready to download (29 MB)"
                }
                BasicText(
                    "$baseText · $fullText",
                    style = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(11.5f), color = Palette.sheetText),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (status.mountedSurgeDataPath.isNotEmpty()) {
                    BasicText(
                        "Mounted Surge XT Folder: ${status.mountedSurgeDataPath}",
                        style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = Palette.sheetMuted2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!status.fullExpansionInstalled) {
                val dlLabel = if (status.localExpansionZipFound != null) {
                    "Install Local Pack (29 MB)"
                } else {
                    "Download Full Pack (29 MB)"
                }
                ActionPillButton(
                    label = dlLabel,
                    tag = "preset-pack-download",
                    bg = accent,
                    fg = Palette.sheetBackground,
                    border = accent,
                    enabled = !busy,
                    onClick = onDownloadOrInstallLocal,
                )
            }
            ActionPillButton(
                label = "Install .zip (SAF)",
                tag = "preset-pack-install-zip",
                bg = Palette.sheetRaised,
                fg = Palette.sheetText,
                enabled = !busy,
                onClick = onInstallZipSaf,
            )
            ActionPillButton(
                label = "Mount Surge Data Folder (SAF)",
                tag = "preset-pack-mount-folder",
                bg = Palette.sheetRaised,
                fg = cyan,
                border = cyan.copy(alpha = 0.50f),
                enabled = !busy,
                onClick = onMountFolderSaf,
            )
            if (status.mountedSurgeDataPath.isNotEmpty()) {
                ActionPillButton(
                    label = "Unmount",
                    tag = "preset-pack-unmount",
                    bg = Palette.recGlyph.copy(alpha = 0.20f),
                    fg = Palette.recGlyph,
                    border = Palette.recGlyph.copy(alpha = 0.55f),
                    enabled = !busy,
                    onClick = onUnmountFolder,
                )
            }
        }

        // Live PackInstallState progress
        when (installState) {
            is PackInstallState.Idle -> Unit
            is PackInstallState.Checking -> {
                BasicText(installState.message, style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = cyan))
            }
            is PackInstallState.Downloading -> {
                val total = installState.totalBytes.coerceAtLeast(1L)
                val frac = (installState.bytesReceived.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val rxMb = installState.bytesReceived / (1024f * 1024f)
                val totMb = total / (1024f * 1024f)
                PackProgressRow(
                    progress = frac,
                    text = "Downloading Full Expansion: %.1f / %.1f MB (%d%%)".format(rxMb, totMb, (frac * 100f).toInt()),
                    barColor = accent,
                    onCancel = onCancelInstall,
                )
            }
            is PackInstallState.Extracting -> {
                val total = installState.entriesTotal.coerceAtLeast(1)
                val frac = (installState.entriesDone.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                PackProgressRow(
                    progress = frac,
                    text = "Extracting ${installState.entriesDone}/$total: ${installState.currentFile.substringAfterLast('/')}",
                    barColor = cyan,
                    onCancel = onCancelInstall,
                )
            }
            is PackInstallState.Mounting -> {
                BasicText(
                    "Mounting Surge XT folder (${installState.filesScanned} files)...",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = cyan),
                )
            }
            is PackInstallState.Done -> {
                val s = installState.summary
                BasicText(
                    "Ready (${s.packKind}): ${s.presetsLoaded} presets · ${s.wavetablesIndexed} wavetables",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = cyan),
                )
            }
            is PackInstallState.Error -> {
                BasicText(
                    "Error: ${installState.message}",
                    style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = Palette.orange),
                )
            }
        }
    }
}

@Composable
private fun PackProgressRow(
    progress: Float,
    text: String,
    barColor: Color,
    onCancel: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText(
                text,
                Modifier.weight(1f),
                style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10f), color = Palette.sheetText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Palette.recGlyph.copy(alpha = 0.22f))
                    .clickable(remember { MutableInteractionSource() }, null) { onCancel() }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("preset-pack-cancel"),
            ) {
                BasicText("CANCEL", style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9f), color = Palette.recGlyph))
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Palette.sheetRaised),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
internal fun SetlistsStripBar(
    setlists: List<PresetSetlist>,
    activeSetlist: PresetSetlist?,
    activePresetId: String?,
    accent: Color,
    cyan: Color,
    onSelectAll: () -> Unit,
    onSelectGeneralFavs: () -> Unit,
    onSelectSetlist: (PresetSetlist) -> Unit,
    onNewSetlist: () -> Unit,
    onRenameSetlist: (PresetSetlist) -> Unit,
    onDeleteSetlist: (PresetSetlist) -> Unit,
    onToggleActiveInSetlist: (PresetSetlist, String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("preset-setlists-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            "SETLISTS",
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(10f), color = Palette.sheetMuted),
        )
        SmallSetlistChip("ALL", activeSetlist == null, Palette.sheetRaised, Palette.sheetText, accent) { onSelectAll() }
        SmallSetlistChip("★ Favs", false, Color(0xFFF5B731).copy(alpha = 0.16f), Color(0xFFF5B731), Color(0xFFF5B731)) { onSelectGeneralFavs() }
        for (sl in setlists) {
            val isOn = activeSetlist?.id == sl.id
            SmallSetlistChip(
                "${sl.name} (${sl.presetKeys.size})",
                isOn,
                Palette.sheetRaised,
                Palette.sheetText,
                cyan,
            ) { onSelectSetlist(sl) }
        }
        SmallSetlistChip("+ New", false, accent.copy(alpha = 0.18f), accent, accent) { onNewSetlist() }
        if (activeSetlist != null) {
            if (!activePresetId.isNullOrBlank()) {
                val hasIt = activePresetId in activeSetlist.presetKeys
                SmallSetlistChip(
                    if (hasIt) "− Active" else "+ Active",
                    hasIt,
                    Palette.sheetRaised,
                    if (hasIt) Palette.orange else cyan,
                    if (hasIt) Palette.orange else cyan,
                ) { onToggleActiveInSetlist(activeSetlist, activePresetId) }
            }
            SmallSetlistChip("Rename", false, Palette.sheetRaised, Palette.sheetMuted2, accent) { onRenameSetlist(activeSetlist) }
            SmallSetlistChip("Delete", false, Palette.orange.copy(alpha = 0.16f), Palette.orange, Palette.orange) { onDeleteSetlist(activeSetlist) }
        }
    }
}

@Composable
private fun SmallSetlistChip(
    text: String,
    active: Boolean,
    bg: Color,
    fg: Color,
    activeBorder: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) activeBorder.copy(alpha = 0.22f) else bg)
            .border(1.dp, if (active) activeBorder else Palette.sheetBorder, RoundedCornerShape(6.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = dsp(11.5f), color = if (active) activeBorder else fg),
            maxLines = 1,
        )
    }
}

@Composable
internal fun SetlistNameDialog(
    title: String,
    initial: String,
    accent: Color,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetBorder, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(title, style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(14f), color = accent))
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
                    onValueChange = { text = it.take(36) },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = TextStyle(fontFamily = RfmFonts.ui, fontSize = dsp(14f), color = Palette.sheetText),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm(text) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SmallSetlistChip("Cancel", false, Palette.sheetRaised, Palette.sheetMuted2, accent, onDismiss)
                Spacer(Modifier.width(8.dp))
                SmallSetlistChip("Save", true, accent.copy(alpha = 0.2f), accent, accent) { onConfirm(text) }
            }
        }
    }
}

@Composable
internal fun SmallMetaPill(text: String, bg: Color, fg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        BasicText(
            text,
            style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11f), color = fg),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
