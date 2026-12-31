// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Batch 4B: Surge XT-style Multi-Column Universal Preset & Category Browser Overlay
// Supports all 70 FrankenLucca engines, Surge XT Base (641) & Full (3,563), mounted .fxp folders,
// arbitrary .fxp/.u2p SAF import, Favorites ★, query qualifiers (AUTH=/CAT=/ENG=/TAG=/WT=),
// and 1-tap Expansion Pack download/install with live progress.
package com.quixotic7.remotefm1.ui.faceplate

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.quixotic7.remotefm1.data.DataFolder
import com.quixotic7.remotefm1.data.Incoming
import com.quixotic7.remotefm1.folder.RemoteFolderHost
import com.quixotic7.remotefm1.preset.BundledDataPackInstaller
import com.quixotic7.remotefm1.preset.CatalogEngine
import com.quixotic7.remotefm1.preset.CatalogPreset
import com.quixotic7.remotefm1.preset.Cat2
import com.quixotic7.remotefm1.preset.FxpImporter
import com.quixotic7.remotefm1.preset.NamedSetlistStore
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSource
import com.quixotic7.remotefm1.preset.SourceFilter
import com.quixotic7.remotefm1.preset.WorkstationEngineFamily
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal val BROWSER_CAT2_ORDER: List<Cat2> = listOf(
    Cat2.BASS,
    Cat2.BRASS,
    Cat2.CHORD,
    Cat2.DRUM,
    Cat2.FX,
    Cat2.KEYS,
    Cat2.LEAD,
    Cat2.MPE,
    Cat2.ORGAN,
    Cat2.PAD,
    Cat2.PERC,
    Cat2.PLUCK,
    Cat2.POLY,
    Cat2.SEQ,
    Cat2.SPLIT,
    Cat2.STRING,
    Cat2.VOCAL,
    Cat2.WIND,
    Cat2.OTHER,
    Cat2.INIT,
)

internal val BROWSER_SOURCES: List<Pair<SourceFilter, String>> = listOf(
    SourceFilter.ALL to "ALL",
    SourceFilter.FAVORITES to "FAVORITES ★",
    SourceFilter.META_PRESETS to "META (.F12)",
    SourceFilter.FACTORY to "FACTORY",
    SourceFilter.SURGE_BASE to "SURGE XT BASE",
    SourceFilter.SURGE_FULL to "SURGE XT FULL",
    SourceFilter.SURGE_LOCAL to "MOUNTED (.FXP)",
    SourceFilter.USER to "USER (.FXP/.U2P)",
)

/** Hardware controller callbacks registered while [PresetBrowserOverlay] is open. */
data class PresetBrowserNavCallbacks(
    val stepPreset: (delta: Int) -> Unit,
    val stepCategory: (delta: Int) -> Unit,
    val stepEngine: (delta: Int) -> Unit,
    val commitAndClose: () -> Unit,
)

/**
 * Pure-Kotlin external navigation bridge allowing hardware MIDI controllers (e.g. Launchkey MK4 encoders/nav)
 * to step presets, categories, and engines inside the currently open [PresetBrowserOverlay].
 */
object PresetBrowserNavigator {
    @Volatile
    private var activeCallbacks: PresetBrowserNavCallbacks? = null

    val isRegistered: Boolean
        get() = activeCallbacks != null

    fun register(callbacks: PresetBrowserNavCallbacks) {
        activeCallbacks = callbacks
    }

    fun unregister(callbacks: PresetBrowserNavCallbacks? = null) {
        if (callbacks == null || activeCallbacks === callbacks) {
            activeCallbacks = null
        }
    }

    fun stepPreset(delta: Int): Boolean {
        val cb = activeCallbacks ?: return false
        cb.stepPreset(delta)
        return true
    }

    fun stepCategory(delta: Int): Boolean {
        val cb = activeCallbacks ?: return false
        cb.stepCategory(delta)
        return true
    }

    fun stepEngine(delta: Int): Boolean {
        val cb = activeCallbacks ?: return false
        cb.stepEngine(delta)
        return true
    }

    fun commitAndClose(): Boolean {
        val cb = activeCallbacks ?: return false
        cb.commitAndClose()
        return true
    }
}

/**
 * Full-screen responsive Surge XT-style Multi-Column Universal Preset & Category Browser.
 */
@Composable
fun PresetBrowserOverlay(
    theme: Theme,
    feed: PanelFeed,
    ui: FaceplateUi,
    catalog: PresetCatalog,
    installer: BundledDataPackInstaller,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val cyan = Color(0xFF3EE8C8)
    val accent = theme.led.color

    val allPresets by catalog.presets.collectAsState()
    val allEngines by catalog.engines.collectAsState()
    val favorites by catalog.favorites.collectAsState()
    val setlists by NamedSetlistStore.setlists.collectAsState()
    val revision by catalog.revision.collectAsState()
    val installState by installer.state.collectAsState()

    var query by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf(SourceFilter.ALL) }
    var selectedCat2 by remember { mutableStateOf<Cat2?>(null) }
    var selectedCatTop by remember { mutableStateOf<String?>(null) }
    var selectedSubcat by remember { mutableStateOf<String?>(null) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var keepOpen by remember { mutableStateOf(true) }
    var selectedFamily by remember { mutableStateOf<WorkstationEngineFamily?>(null) }
    var selectedEngineId by remember { mutableStateOf<Int?>(ui.selectedEngineId?.takeIf { it >= 0 }) }
    var activeSetlistId by remember { mutableStateOf<String?>(null) }
    var setlistDialogMode by remember { mutableStateOf<String?>(null) } // "new" or "rename"
    var setlistNameDraft by remember { mutableStateOf("") }
    var packPanelOpen by remember { mutableStateOf(ui.presetBrowserPackExpanded) }
    var isApplying by remember { mutableStateOf(false) }
    var isSavingMeta by remember { mutableStateOf(false) }
    var saveMetaDialogOpen by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var sortAz by remember { mutableStateOf(true) }

    LaunchedEffect(ui.presetBrowserPackExpanded) {
        if (ui.presetBrowserPackExpanded) {
            packPanelOpen = true
        }
    }

    val expandedFamilies = remember {
        mutableStateMapOf<WorkstationEngineFamily, Boolean>().apply {
            for (fam in WorkstationEngineFamily.entries) put(fam, false)
        }
    }

    val filtered = remember(
        allPresets,
        favorites,
        revision,
        selectedSource,
        selectedCat2,
        selectedCatTop,
        selectedSubcat,
        selectedTag,
        selectedEngineId,
        selectedFamily,
        query,
        sortAz,
    ) {
        catalog.filter(
            source = selectedSource,
            cat2 = selectedCat2,
            engineId = selectedEngineId,
            family = selectedFamily,
            query = query,
            sortAz = sortAz,
            catTop = selectedCatTop,
            subcat = selectedSubcat,
            tag = selectedTag,
        )
    }

    val catTopCounts = remember(allPresets, favorites, revision, selectedSource, selectedEngineId, selectedFamily, query, selectedTag) {
        catalog.countByCatTop(selectedSource, selectedEngineId, selectedFamily, query, selectedTag)
    }
    val subcatCounts = remember(allPresets, favorites, revision, selectedSource, selectedCatTop, selectedEngineId, selectedFamily, query, selectedTag) {
        if (selectedCatTop == null) emptyMap()
        else catalog.countBySubcat(selectedSource, selectedCatTop, selectedEngineId, selectedFamily, query, selectedTag)
    }
    val tagCounts = remember(allPresets, favorites, revision, selectedSource, selectedCatTop, selectedSubcat, selectedEngineId, selectedFamily, query) {
        catalog.countByTag(selectedSource, selectedCatTop, selectedSubcat, selectedEngineId, selectedFamily, query)
    }

    val activeSetlist = remember(setlists, activeSetlistId) {
        activeSetlistId?.let { id -> setlists.firstOrNull { it.id == id } }
    }
    val displayedPresets = remember(filtered, allPresets, activeSetlist, query) {
        if (activeSetlist == null) filtered
        else {
            val byId = allPresets.associateBy { it.id }
            val ordered = activeSetlist.presetKeys.mapNotNull { byId[it] }
            if (query.isBlank()) ordered
            else {
                val q = query.trim().lowercase()
                ordered.filter {
                    it.name.lowercase().contains(q) ||
                        it.engineName.lowercase().contains(q) ||
                        it.cat2.label.lowercase().contains(q)
                }
            }
        }
    }

    val sourceCounts = remember(
        allPresets,
        favorites,
        revision,
        selectedCat2,
        selectedEngineId,
        selectedFamily,
        query,
    ) {
        catalog.countBySource(
            cat2 = selectedCat2,
            engineId = selectedEngineId,
            family = selectedFamily,
            query = query,
        )
    }

    val cat2Counts = remember(
        allPresets,
        favorites,
        revision,
        selectedSource,
        selectedEngineId,
        selectedFamily,
        query,
    ) {
        catalog.countByCat2(
            source = selectedSource,
            engineId = selectedEngineId,
            family = selectedFamily,
            query = query,
        )
    }

    val engineCounts = remember(
        allPresets,
        favorites,
        revision,
        selectedSource,
        selectedCat2,
        selectedFamily,
        query,
    ) {
        catalog.countByEngine(
            source = selectedSource,
            cat2 = selectedCat2,
            family = selectedFamily,
            query = query,
        )
    }

    val engineRoster: List<CatalogEngine> = remember(allEngines, ui.dynamicEngines.size) {
        val base = if (allEngines.isNotEmpty()) {
            allEngines
        } else {
            FRANKENLUCCA_ENGINES.mapIndexed { idx, e ->
                CatalogEngine(
                    id = e.id,
                    name = e.name,
                    familyRaw = e.family,
                    family = WorkstationEngineFamily.fromEngineId(e.id),
                    rank = idx,
                    presetCount = 0,
                )
            }
        }
        val knownIds = base.mapTo(HashSet()) { it.id }
        val extras = ui.dynamicEngines.filter { it.id !in knownIds }.mapIndexed { idx, e ->
            CatalogEngine(
                id = e.id,
                name = e.name,
                familyRaw = e.family,
                family = WorkstationEngineFamily.fromEngineId(e.id),
                rank = base.size + idx,
                presetCount = 0,
            )
        }
        if (extras.isEmpty()) base else base + extras
    }

    val packStatus = remember(revision, installState, allPresets.size) {
        installer.status()
    }

    fun togglePresetFavorite(preset: CatalogPreset) {
        val added = catalog.toggleFavorite(preset.id)
        if (preset.source == PresetSource.FACTORY && preset.engineId in 0..127 && preset.factoryIndex >= 0) {
            feed.sysexToFirmware(WorkstationSysEx.favoriteSet(preset.engineId, preset.factoryIndex, added))
        } else {
            feed.sysexToFirmware(WorkstationSysEx.favoriteSetExternal(preset.name, added))
        }
    }

    fun auditionPreset(preset: CatalogPreset, rawBytesOverride: ByteArray? = null) {
        if (isApplying) return
        val trk = ui.activePart.coerceIn(0, 7)
        ui.resetModWheel(feed)
        ui.activePresetId = preset.id
        ui.activePresetName = preset.name
        ui.selectedEngineId = preset.engineId
        if (preset.wtRefs.isNotEmpty()) {
            val curA = ui.surge2State.sceneA
            ui.surge2State = ui.surge2State.copy(sceneA = curA.copy(wtName0 = preset.wtRefs.first()))
        }
        isApplying = true
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                catalog.applyPreset(
                    preset = preset,
                    track = trk,
                    sendSysEx = { frame -> feed.sysexToFirmware(frame) },
                    readBytesFn = rawBytesOverride?.let { bytes -> { bytes } },
                )
            }
            isApplying = false
            if (res.ok) {
                feed.requestTelemRefresh(immediate = true)
                feed.requestV090Refresh(immediate = true)
                if (preset.engineId == FxpImporter.ENGINE_ID_SURGE) {
                    feed.sysexToFirmware(PresetCatalog.buildOp84QueryFrame(trk))
                }
                val wtNote = if (res.wavetablesBound > 0) " · ${res.wavetablesBound} WT" else ""
                val msg = "T${trk + 1}: ${preset.name} (${preset.engineName}$wtNote)"
                statusBanner = msg
                feed.toast.show(msg, ToastCenter.Tone.OK, 1.8)
                if (!keepOpen) {
                    ui.presetBrowserOpen = false
                    onDismiss()
                }
            } else {
                val err = res.error.ifBlank { "Failed to load ${preset.name}" }
                statusBanner = err
                feed.toast.show(err, ToastCenter.Tone.NEUTRAL, 2.2)
            }
        }
    }

    val currentStepPreset by rememberUpdatedState<(Int) -> Unit> { delta ->
        if (delta != 0) {
            val stepDir = if (delta < 0) -1 else 1
            catalog.stepAdjacent(filtered, ui.activePresetId, stepDir)?.let { target ->
                auditionPreset(target)
            }
        }
    }
    val currentStepCategory by rememberUpdatedState<(Int) -> Unit> { delta ->
        if (delta != 0) {
            val options = buildList<Cat2?> {
                add(null)
                for (c in BROWSER_CAT2_ORDER) {
                    if ((cat2Counts[c] ?: 0) > 0 || selectedCat2 == c) add(c)
                }
            }
            if (options.isNotEmpty()) {
                val curIdx = options.indexOf(selectedCat2).coerceAtLeast(0)
                val step = if (delta < 0) -1 else 1
                val nextIdx = (curIdx + step + options.size) % options.size
                selectedCat2 = options[nextIdx]
            }
        }
    }
    val currentStepEngine by rememberUpdatedState<(Int) -> Unit> { delta ->
        if (delta != 0) {
            val nonEmptyEngines = engineRoster.filter {
                (engineCounts[it.id] ?: 0) > 0 || it.id == selectedEngineId
            }
            val sourceList = if (nonEmptyEngines.isNotEmpty()) nonEmptyEngines else engineRoster
            val options = listOf<Int?>(null) + sourceList.map { it.id }
            if (options.isNotEmpty()) {
                val curIdx = options.indexOf(selectedEngineId).coerceAtLeast(0)
                val step = if (delta < 0) -1 else 1
                val nextIdx = (curIdx + step + options.size) % options.size
                selectedEngineId = options[nextIdx]
                selectedFamily = null
            }
        }
    }
    val currentCommitAndClose by rememberUpdatedState<() -> Unit> {
        ui.presetBrowserOpen = false
        onDismiss()
    }

    DisposableEffect(Unit) {
        val callbacks = PresetBrowserNavCallbacks(
            stepPreset = { d -> currentStepPreset(d) },
            stepCategory = { d -> currentStepCategory(d) },
            stepEngine = { d -> currentStepEngine(d) },
            commitAndClose = { currentCommitAndClose() },
        )
        PresetBrowserNavigator.register(callbacks)
        onDispose {
            PresetBrowserNavigator.unregister(callbacks)
        }
    }

    val importPresetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val importedResult = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = ctx.contentResolver
                    val rawName = Incoming.name(cr, uri).ifBlank { "imported_preset.fxp" }
                    val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val bytes = Incoming.read(cr, uri, max = 16 shl 20)
                    require(bytes.isNotEmpty()) { "Selected file is empty" }

                    val presetsDir = File(installer.internalRoot, "presets").apply { mkdirs() }
                    val lower = safeName.lowercase()
                    val head = String(bytes, 0, minOf(bytes.size, 32), Charsets.US_ASCII)
                    val isContainer = lower.endsWith(".u2p") || lower.endsWith(".u1p") ||
                        lower.endsWith(".ulb") || lower.endsWith(".u2b") ||
                        lower.endsWith(".f12") || lower.endsWith(".u3p") ||
                        head.startsWith("ULP2") || head.startsWith("ULB2") ||
                        head.startsWith("ULP1") || head.startsWith("ULB1") ||
                        head.startsWith("F12T") || head.startsWith("ULP3")

                    val targetFile = File(presetsDir, if (File(presetsDir, safeName).exists() && !lower.startsWith("user_")) "user_$safeName" else safeName)
                    targetFile.writeBytes(bytes)

                    if (isContainer) {
                        val parsed = catalog.parsePresetContainerBytes(targetFile.name, bytes, PresetSource.USER, targetFile.absolutePath)
                        require(parsed.isNotEmpty()) { "No valid presets inside ${targetFile.name}" }
                        catalog.scanPresetDirectory(presetsDir, source = PresetSource.USER, replaceExistingUser = true)
                        parsed.first() to bytes
                    } else {
                        // Treat as Surge XT .fxp / XML patch and validate via FxpImporter
                        val meta = PresetCatalog.extractFxpQuickMeta(bytes, targetFile.name, "")
                        catalog.scanPresetDirectory(presetsDir, source = PresetSource.USER, replaceExistingUser = true)
                        val match = catalog.presets.value.firstOrNull {
                            it.filePath.equals(targetFile.absolutePath, ignoreCase = true)
                        } ?: CatalogPreset(
                            id = "user:${targetFile.absolutePath.lowercase()}",
                            name = meta.name,
                            shortName = meta.name.take(12),
                            source = PresetSource.USER,
                            engineId = FxpImporter.ENGINE_ID_SURGE,
                            engineName = "SURGE",
                            family = WorkstationEngineFamily.WAVETABLE_HYBRID_ENSEMBLE,
                            cat2 = meta.cat2,
                            author = meta.author,
                            categoryRaw = meta.category,
                            tags = meta.tags,
                            filePath = targetFile.absolutePath,
                            wtRefs = meta.wtRefs,
                            sceneMode = meta.sceneMode,
                        )
                        match to bytes
                    }
                }
            }
            importedResult.onSuccess { (preset, bytes) ->
                selectedSource = SourceFilter.ALL
                selectedCat2 = null
                selectedFamily = null
                selectedEngineId = null
                auditionPreset(preset, rawBytesOverride = bytes)
            }.onFailure { err ->
                val msg = "Import error: ${err.message ?: "invalid preset file"}"
                statusBanner = msg
                feed.toast.show(msg, ToastCenter.Tone.NEUTRAL, 2.5)
            }
        }
    }

    val expansionZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    installer.installExpansionFromUri(
                        ctx = ctx,
                        uri = uri,
                        expectedSha256 = null,
                        sendSysEx = { frame -> feed.sysexToFirmware(frame) },
                    )
                }
            }
            res.onSuccess { summary ->
                val msg = "Expansion installed: ${summary.presetsLoaded} presets · ${summary.wavetablesIndexed} WT"
                statusBanner = msg
                feed.toast.show(msg, ToastCenter.Tone.OK, 2.4)
            }.onFailure { err ->
                val msg = "ZIP install error: ${err.message ?: "failed"}"
                statusBanner = msg
                feed.toast.show(msg, ToastCenter.Tone.NEUTRAL, 2.5)
            }
        }
    }

    val surgeFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    installer.mountOriginalSurgeDataSafTree(ctx, treeUri)
                }
            }
            res.onSuccess { mountRes ->
                val msg = "Mounted Surge XT folder: ${mountRes.fxpCount} .fxp · ${mountRes.wavetableCount} WT"
                statusBanner = msg
                selectedSource = SourceFilter.SURGE_LOCAL
                feed.toast.show(msg, ToastCenter.Tone.OK, 2.5)
            }.onFailure { err ->
                val msg = "Mount error: ${err.message ?: "unreadable folder"}"
                statusBanner = msg
                feed.toast.show(msg, ToastCenter.Tone.NEUTRAL, 2.5)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
                .padding(10.dp)
                .testTag("preset-browser-overlay"),
            contentAlignment = Alignment.Center,
        ) {
            val wideTablet = maxWidth >= 720.dp
            val mediumTablet = maxWidth in 520.dp..719.dp

            Column(
                Modifier
                    .widthIn(max = 1240.dp)
                    .fillMaxWidth()
                    .heightIn(max = minOf(maxHeight, 840.dp))
                    .fillMaxHeight(0.96f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Palette.sheetBackground)
                    .border(1.dp, Palette.sheetBorder, RoundedCornerShape(18.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // ---- Top Search & Action Bar
                BrowserTopBar(
                    query = query,
                    onQueryChange = { query = it },
                    filteredCount = displayedPresets.size,
                    activeTrack = ui.activePart,
                    trackCount = ui.trackCount.coerceIn(1, 8),
                    onSelectTrack = { trk ->
                        ui.optimisticPartSelect(trk)
                        feed.sysexToFirmware(WorkstationSysEx.partSelect(trk))
                    },
                    packPanelOpen = packPanelOpen,
                    hasExpansionOrMount = packStatus.fullExpansionInstalled || packStatus.mountedSurgeDataPath.isNotEmpty(),
                    compact = !wideTablet,
                    accent = accent,
                    cyan = cyan,
                    onStepPrev = {
                        catalog.stepAdjacent(displayedPresets, ui.activePresetId, -1)?.let { auditionPreset(it) }
                    },
                    onStepNext = {
                        catalog.stepAdjacent(displayedPresets, ui.activePresetId, 1)?.let { auditionPreset(it) }
                    },
                    onImportFxp = { importPresetLauncher.launch(arrayOf("*/*")) },
                    onSaveMeta = { saveMetaDialogOpen = true },
                    isSavingMeta = isSavingMeta,
                    sortAz = sortAz,
                    onToggleSortAz = { sortAz = !sortAz },
                    engOnly = selectedEngineId != null,
                    onToggleEngOnly = {
                        selectedEngineId = if (selectedEngineId != null) null else ui.selectedEngineId?.takeIf { it >= 0 }
                    },
                    keepOpen = keepOpen,
                    onToggleKeepOpen = { keepOpen = !keepOpen },
                    onTogglePackPanel = {
                        packPanelOpen = !packPanelOpen
                        ui.presetBrowserPackExpanded = packPanelOpen
                    },
                    onDismiss = onDismiss,
                )

                // ---- Surge XT-style Hierarchical Taxonomy v2 Strip (CAT_TOP -> SUBCAT + Character Tags)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("preset-taxonomy-strip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ActionPillButton(
                        "ALL",
                        "preset-tax-cat-all",
                        if (selectedCatTop == null) accent.copy(alpha = 0.24f) else Palette.sheetRaised,
                        if (selectedCatTop == null) accent else Palette.sheetMuted2,
                        border = if (selectedCatTop == null) accent else Palette.sheetBorder,
                        onClick = { selectedCatTop = null; selectedSubcat = null },
                    )
                    for (ct in com.quixotic7.remotefm1.preset.CatalogTaxonomy.TOP_ORDER) {
                        val c = catTopCounts[ct] ?: 0
                        if (c > 0 || selectedCatTop == ct) {
                            val active = selectedCatTop == ct
                            ActionPillButton(
                                "$ct ($c)",
                                "preset-tax-cat-${ct.lowercase().replace('/', '-')}",
                                if (active) accent.copy(alpha = 0.26f) else Palette.sheetSurface,
                                if (active) accent else Palette.sheetText,
                                border = if (active) accent else Palette.sheetBorder,
                                onClick = {
                                    selectedCatTop = if (active) null else ct
                                    selectedSubcat = null
                                },
                            )
                        }
                    }
                    if (selectedCatTop != null && subcatCounts.isNotEmpty()) {
                        BasicText("›", style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(14f), color = Palette.sheetMuted))
                        for ((sc, c) in subcatCounts.entries.sortedByDescending { it.value }.take(8)) {
                            val active = selectedSubcat == sc
                            ActionPillButton(
                                "$sc ($c)",
                                "preset-tax-sub-${sc.lowercase().replace(Regex("[^a-z0-9]+"), "-")}",
                                if (active) cyan.copy(alpha = 0.24f) else Palette.sheetSurface,
                                if (active) cyan else Palette.sheetMuted2,
                                border = if (active) cyan else Palette.sheetBorder,
                                onClick = { selectedSubcat = if (active) null else sc },
                            )
                        }
                    }
                    val topTags = tagCounts.entries.sortedByDescending { it.value }.take(8)
                    if (topTags.isNotEmpty()) {
                        BasicText("│", style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(13f), color = Palette.sheetBorder))
                        for ((tg, c) in topTags) {
                            val active = selectedTag == tg
                            ActionPillButton(
                                "#$tg $c",
                                "preset-tax-tag-${tg.lowercase()}",
                                if (active) cyan.copy(alpha = 0.22f) else Color.Transparent,
                                if (active) cyan else Palette.sheetMuted2,
                                border = if (active) cyan.copy(alpha = 0.7f) else Palette.sheetBorder.copy(alpha = 0.6f),
                                onClick = { selectedTag = if (active) null else tg },
                            )
                        }
                    }
                }

                if (saveMetaDialogOpen) {
                    SaveMetaPresetDialog(
                        defaultName = ui.activePresetName.ifBlank { "felucca_meta" },
                        busy = isSavingMeta,
                        accent = accent,
                        cyan = cyan,
                        onSave = { rawName, isUlp3 ->
                            if (!isSavingMeta) {
                                isSavingMeta = true
                                scope.launch {
                                    val saveRes = withContext(Dispatchers.IO) {
                                        val bytesRes = PresetCatalog.exportMetaFromFirmware(feed = feed, isUlp3 = isUlp3)
                                        bytesRes.mapCatching { bytes ->
                                            val ext = if (isUlp3) "u3p" else "f12"
                                            val clean = rawName.trim()
                                                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                                                .removeSuffix(".f12")
                                                .removeSuffix(".u3p")
                                                .ifBlank { "felucca_meta" }
                                            val fileName = "$clean.$ext"
                                            val presetsDir = File(installer.internalRoot, "presets").apply { mkdirs() }
                                            File(presetsDir, fileName).writeBytes(bytes)

                                            val folder = RemoteFolderHost.folder
                                            if (folder != null) {
                                                folder.mkdir("data")
                                                folder.mkdir("data/felucca_unleashed")
                                                folder.mkdir("data/felucca_unleashed/presets")
                                                folder.write(
                                                    "data/felucca_unleashed/presets/$fileName",
                                                    -1L,
                                                    java.nio.ByteBuffer.wrap(bytes),
                                                    bytes.size,
                                                )
                                                RemoteFolderHost.noteChanged()
                                            } else {
                                                DataFolder.tree(ctx)?.let { tree ->
                                                    tree.write("RemoteFM1/data/felucca_unleashed/presets/$fileName", bytes)
                                                    RemoteFolderHost.noteChanged()
                                                }
                                            }
                                            catalog.scanPresetDirectory(
                                                presetsDir,
                                                source = PresetSource.USER,
                                                replaceExistingUser = true,
                                            )
                                            fileName to bytes.size
                                        }
                                    }
                                    isSavingMeta = false
                                    saveRes.onSuccess { (fileName, byteCount) ->
                                        saveMetaDialogOpen = false
                                        selectedSource = SourceFilter.META_PRESETS
                                        val msg = "Saved $fileName ($byteCount B)"
                                        statusBanner = msg
                                        feed.toast.show(msg, ToastCenter.Tone.OK, 2.2)
                                    }.onFailure { err ->
                                        val msg = "Save failed: ${err.message ?: "firmware export error"}"
                                        statusBanner = msg
                                        feed.toast.show(msg, ToastCenter.Tone.NEUTRAL, 2.5)
                                    }
                                }
                            }
                        },
                        onDismiss = { if (!isSavingMeta) saveMetaDialogOpen = false },
                    )
                }

                // ---- Optional Surge XT Expansion & Mount Bar
                if (packPanelOpen) {
                    ExpansionAndMountBar(
                        status = packStatus,
                        installState = installState,
                        cyan = cyan,
                        accent = accent,
                        onDownloadOrInstallLocal = {
                            installer.installOrDownloadFullExpansionAsync(
                                preferLocalZip = true,
                                sendSysEx = { frame -> feed.sysexToFirmware(frame) },
                            )
                        },
                        onInstallZipSaf = {
                            expansionZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                        },
                        onMountFolderSaf = { surgeFolderLauncher.launch(null) },
                        onUnmountFolder = { installer.unmountOriginalSurgeData() },
                        onCancelInstall = { installer.cancelCurrentOperation() },
                    )
                }

                // ---- Status Banner (active preset / apply result)
                val activeBanner = statusBanner ?: ui.activePresetName.takeIf { it.isNotBlank() }?.let {
                    "T${ui.activePart + 1} Active: $it"
                }
                if (activeBanner != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Palette.sheetSurface)
                            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        BasicText(
                            activeBanner,
                            Modifier.weight(1f),
                            style = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(10.5f), color = cyan),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isApplying) {
                            BasicText(
                                "SENDING…",
                                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(9.5f), color = Palette.orange),
                                maxLines = 1,
                            )
                        }
                    }
                }

                // ---- Named Setlists Bar (Multi-Bank Favorites)
                SetlistsStripBar(
                    setlists = setlists,
                    activeSetlist = activeSetlist,
                    activePresetId = ui.activePresetId,
                    accent = accent,
                    cyan = cyan,
                    onSelectAll = { activeSetlistId = null },
                    onSelectGeneralFavs = {
                        activeSetlistId = null
                        selectedSource = SourceFilter.FAVORITES
                    },
                    onSelectSetlist = { sl ->
                        activeSetlistId = if (activeSetlistId == sl.id) null else sl.id
                    },
                    onNewSetlist = {
                        setlistNameDraft = ""
                        setlistDialogMode = "new"
                    },
                    onRenameSetlist = { sl ->
                        setlistNameDraft = sl.name
                        setlistDialogMode = "rename"
                    },
                    onDeleteSetlist = { sl ->
                        NamedSetlistStore.delete(sl.id)
                        if (activeSetlistId == sl.id) activeSetlistId = null
                    },
                    onToggleActiveInSetlist = { sl, presetId ->
                        if (NamedSetlistStore.contains(sl.id, presetId)) {
                            NamedSetlistStore.removePreset(sl.id, presetId)
                        } else {
                            NamedSetlistStore.addPreset(sl.id, presetId)
                        }
                    },
                )

                if (setlistDialogMode != null) {
                    val isRename = setlistDialogMode == "rename" && activeSetlist != null
                    SetlistNameDialog(
                        title = if (isRename) "Rename Setlist" else "New Setlist",
                        initial = setlistNameDraft,
                        accent = accent,
                        onConfirm = { name ->
                            if (isRename) {
                                NamedSetlistStore.rename(activeSetlist!!.id, name)
                            } else {
                                val created = NamedSetlistStore.create(name)
                                ui.activePresetId?.let { NamedSetlistStore.addPreset(created.id, it) }
                                activeSetlistId = created.id
                            }
                            setlistDialogMode = null
                        },
                        onDismiss = { setlistDialogMode = null },
                    )
                }

                // ---- Multi-Column Browser Area
                if (wideTablet) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SourceFilterColumn(
                            selectedSource = selectedSource,
                            counts = sourceCounts,
                            engineCount = engineRoster.size,
                            accent = accent,
                            modifier = Modifier.width(164.dp).fillMaxHeight(),
                            onSelect = { selectedSource = it },
                        )
                        Cat2FilterColumn(
                            selectedCat2 = selectedCat2,
                            counts = cat2Counts,
                            accent = cyan,
                            modifier = Modifier.width(142.dp).fillMaxHeight(),
                            onSelect = { selectedCat2 = it },
                        )
                        EngineFamilyColumn(
                            engines = engineRoster,
                            engineCounts = engineCounts,
                            selectedFamily = selectedFamily,
                            selectedEngineId = selectedEngineId,
                            expandedFamilies = expandedFamilies,
                            accent = accent,
                            modifier = Modifier.width(194.dp).fillMaxHeight(),
                            onSelectAll = {
                                selectedFamily = null
                                selectedEngineId = null
                            },
                            onSelectFamily = { fam ->
                                selectedFamily = fam
                                selectedEngineId = null
                                expandedFamilies[fam] = true
                            },
                            onToggleExpand = { fam ->
                                expandedFamilies[fam] = !(expandedFamilies[fam] ?: false)
                            },
                            onSelectEngine = { engId ->
                                selectedEngineId = engId
                                selectedFamily = null
                            },
                        )
                        PatchListColumn(
                            presets = displayedPresets,
                            favorites = favorites,
                            activePresetId = ui.activePresetId,
                            activeSetlist = activeSetlist,
                            accent = accent,
                            cyan = cyan,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onSelectPreset = { auditionPreset(it) },
                            onToggleFavorite = { togglePresetFavorite(it) },
                            onToggleSetlistMember = { sl, p ->
                                if (NamedSetlistStore.contains(sl.id, p.id)) NamedSetlistStore.removePreset(sl.id, p.id)
                                else NamedSetlistStore.addPreset(sl.id, p.id)
                            },
                            onMoveSetlistItem = { sl, from, to -> NamedSetlistStore.movePreset(sl.id, from, to) },
                        )
                    }
                } else if (mediumTablet) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactSourceStrip(selectedSource, sourceCounts, engineRoster.size, accent) { selectedSource = it }
                        CompactCat2Strip(selectedCat2, cat2Counts, cyan) { selectedCat2 = it }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EngineFamilyColumn(
                                engines = engineRoster,
                                engineCounts = engineCounts,
                                selectedFamily = selectedFamily,
                                selectedEngineId = selectedEngineId,
                                expandedFamilies = expandedFamilies,
                                accent = accent,
                                modifier = Modifier.width(180.dp).fillMaxHeight(),
                                onSelectAll = {
                                    selectedFamily = null
                                    selectedEngineId = null
                                },
                                onSelectFamily = { fam ->
                                    selectedFamily = fam
                                    selectedEngineId = null
                                    expandedFamilies[fam] = true
                                },
                                onToggleExpand = { fam ->
                                    expandedFamilies[fam] = !(expandedFamilies[fam] ?: false)
                                },
                                onSelectEngine = { engId ->
                                    selectedEngineId = engId
                                    selectedFamily = null
                                },
                            )
                            PatchListColumn(
                                presets = displayedPresets,
                                favorites = favorites,
                                activePresetId = ui.activePresetId,
                                activeSetlist = activeSetlist,
                                accent = accent,
                                cyan = cyan,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onSelectPreset = { auditionPreset(it) },
                                onToggleFavorite = { togglePresetFavorite(it) },
                                onToggleSetlistMember = { sl, p ->
                                    if (NamedSetlistStore.contains(sl.id, p.id)) NamedSetlistStore.removePreset(sl.id, p.id)
                                    else NamedSetlistStore.addPreset(sl.id, p.id)
                                },
                                onMoveSetlistItem = { sl, from, to -> NamedSetlistStore.movePreset(sl.id, from, to) },
                            )
                        }
                    }
                } else {
                    // Phone / narrow portrait layout
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CompactSourceStrip(selectedSource, sourceCounts, engineRoster.size, accent) { selectedSource = it }
                        CompactCat2Strip(selectedCat2, cat2Counts, cyan) { selectedCat2 = it }
                        CompactEngineStrip(
                            engines = engineRoster,
                            engineCounts = engineCounts,
                            selectedFamily = selectedFamily,
                            selectedEngineId = selectedEngineId,
                            accent = accent,
                            onSelectAll = { selectedFamily = null; selectedEngineId = null },
                            onSelectFamily = { fam -> selectedFamily = fam; selectedEngineId = null },
                            onSelectEngine = { engId -> selectedEngineId = engId; selectedFamily = null },
                        )
                        PatchListColumn(
                            presets = displayedPresets,
                            favorites = favorites,
                            activePresetId = ui.activePresetId,
                            activeSetlist = activeSetlist,
                            accent = accent,
                            cyan = cyan,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            onSelectPreset = { auditionPreset(it) },
                            onToggleFavorite = { togglePresetFavorite(it) },
                            onToggleSetlistMember = { sl, p ->
                                if (NamedSetlistStore.contains(sl.id, p.id)) NamedSetlistStore.removePreset(sl.id, p.id)
                                else NamedSetlistStore.addPreset(sl.id, p.id)
                            },
                            onMoveSetlistItem = { sl, from, to -> NamedSetlistStore.movePreset(sl.id, from, to) },
                        )
                    }
                }
            }
        }
    }
}
