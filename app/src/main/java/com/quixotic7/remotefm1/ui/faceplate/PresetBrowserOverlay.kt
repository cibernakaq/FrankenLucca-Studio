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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
import com.quixotic7.remotefm1.preset.PackInstallState
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSetlist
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

private val BROWSER_CAT2_ORDER: List<Cat2> = listOf(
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

private val BROWSER_SOURCES: List<Pair<SourceFilter, String>> = listOf(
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

@Composable
private fun BrowserTopBar(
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
private fun SaveMetaPresetDialog(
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
private fun ActionPillButton(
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
private fun ExpansionAndMountBar(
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
private fun SourceFilterColumn(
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
private fun Cat2FilterColumn(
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
private fun EngineFamilyColumn(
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
private fun PatchListColumn(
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
private fun SetlistsStripBar(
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
private fun SetlistNameDialog(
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
private fun SmallMetaPill(text: String, bg: Color, fg: Color) {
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
private fun CompactSourceStrip(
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
private fun CompactCat2Strip(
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
private fun CompactEngineStrip(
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
