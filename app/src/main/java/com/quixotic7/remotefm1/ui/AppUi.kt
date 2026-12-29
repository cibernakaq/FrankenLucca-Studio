// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 App/MainScreen.swift (LaunchOptions, the view per source, the sheet's routes)
// The app screen's state around the AppModel: the faceplate (FaceplateUi, its PanelFeed on the engine), the theme,
// the screen protector, the sheet's page, the full-screen pages (Diagnostics, Bluetooth), the models of the pages
// other milestones fill in, and the launch extras for screenshots (scripts/emu_shots.sh).
package com.quixotic7.remotefm1.ui

import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.quixotic7.remotefm1.AppModel
import com.quixotic7.remotefm1.LaunchkeyButtonLedSnapshot
import com.quixotic7.remotefm1.LinkState
import com.quixotic7.remotefm1.Mode
import com.quixotic7.remotefm1.Source
import com.quixotic7.remotefm1.midi.LaunchkeyDawState
import com.quixotic7.remotefm1.midi.LaunchkeyEncoderBank
import com.quixotic7.remotefm1.midi.LaunchkeyProfile
import com.quixotic7.remotefm1.ui.faceplate.DisplayToneStore
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.PanelChip
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.PresetBrowserNavigator
import com.quixotic7.remotefm1.ui.faceplate.ScreenProtector
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.sheet.DataPagesModel
import com.quixotic7.remotefm1.ui.sheet.FM1PagesModel
import com.quixotic7.remotefm1.ui.sheet.FirmwareEntry
import com.quixotic7.remotefm1.ui.sheet.FirmwarePagesModel
import com.quixotic7.remotefm1.ui.theme.ThemeStore

/** the faceplate's launch extras (adb `am start ... --es view controls`; RemoteFM1IOS's -view, -deck, ...) */
data class UiLaunch(
    val view: String? = null,           // full | controls | screen
    val deck: String? = null,           // buttons | keys
    val knobs: String? = null,          // main | kn
    val sheet: Boolean = false,         // the sheet open
    val sheetPage: String? = null,      // firmware | about | states | safetycopies | midi | audiooutput | settings | install | cart | getfirmware
    val theme: String? = null,          // a theme's name, used without being stored
    val themeEditor: Boolean = false,
    val protector: Boolean? = null,     // on | off (stored)
    val peel: Float? = null,            // the film drawn that far peeled (0..1)
    val displayAlone: Boolean = false,
    val steps: Boolean = false,
    val page: String? = null,           // (A1's) diagnostics | bluetooth | settings
    val installDemo: String? = null,    // (A7) check | writing | finished | cutoff: the install page runs by itself (simulated)
    val cartDemo: Boolean = false,      // (A7) made-up banks on a simulated FM-1
    val fm1Prompt: String? = null,      // (A7) install | unanswered | bluetooth | update: the prompt forced
    val learn: Boolean = false,         // (A6) MIDI learn on (KN1 picked when learnPick is not given)
    val learnPick: String? = null,      // (A6) the control picked in learn mode (a MIDI target id)
    val demoMap: Boolean = false,       // (A6) a few mappings, as if learned (screenshots)
    val sheetScroll: String? = null,    // (A6) the MIDI & audio page scrolled to: knobs | omx
    val openManager: Boolean = false,   // (A6) the running firmware's web editor open
    val openReader: Boolean = false,    // (G, iOS -openreader) the screen reader open
    val modeSource: String? = null,     // (A6) the mode page's mapping (a source id)
    val updateNotice: Boolean = false,  // (F, iOS -updatenotice) the launch notice shown anyway, its dismissal ignored
) {
    companion object {
        fun from(b: Bundle?): UiLaunch {
            if (b == null) return UiLaunch()
            @Suppress("DEPRECATION")
            fun s(k: String) = b.get(k)?.toString()
            fun flag(k: String) = s(k).let { it == "true" || it == "1" || it == "on" }
            // (A8) the demos (made-up data, a simulated install, a replaced MIDI map) only in debug builds
            val dbg = com.quixotic7.remotefm1.BuildConfig.DEBUG
            fun demo(k: String) = if (dbg) s(k) else null
            fun demoFlag(k: String) = dbg && flag(k)
            return UiLaunch(
                view = s("view"), deck = s("deck"), knobs = s("knobs"), sheet = flag("sheet"), sheetPage = s("sheetpage"),
                theme = s("theme"), themeEditor = flag("themeeditor"),
                protector = s("protector")?.let { it == "on" || it == "true" || it == "1" },
                peel = s("peel")?.toFloatOrNull(), displayAlone = flag("displayalone"), steps = flag("steps"), page = s("page"),
                installDemo = demo("installdemo"), cartDemo = demoFlag("cartdemo"), fm1Prompt = demo("fm1prompt"),
                learn = flag("learn"), learnPick = s("learnpick"), demoMap = demoFlag("demomap"), sheetScroll = s("sheetscroll"),
                openManager = flag("openmanager"), openReader = flag("openreader"), modeSource = s("modesource"),
                updateNotice = flag("updatenotice"),
            )
        }
    }
}

/** the sheet's pages (null: its main page, "Controls") */
enum class SheetPageId(val raw: String) {
    FIRMWARE("firmware"), ABOUT("about"), STATES("states"), SAFETY("safetycopies"), GET_FIRMWARE("getfirmware"),
    MIDI("midi"), AUDIO_OUTPUT("audiooutput"), SETTINGS("settings"), INSTALL("install"), CART("cart"),
    MIDI_INPUT("midiinput"), KEY_CHANNEL("keychannel"), MIDI_MODE("midimode"),
    TRANSFER("transfer"),
    SOUND_LAB("soundlab"),
    MIDI_FILES("midifiles"),          // (F, iOS 9494ebe) From another device: an opened .rfm1transfer
    AUDIO_TO_MIDI("audiomidi");       // Audio-to-MIDI (pYIN Live/Record + Basic Pitch LiteRT)

    companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } }
}

/** a page over everything (iOS's full-screen covers) */
enum class Overlay { DIAGNOSTICS, BLUETOOTH, STRESS_BENCHMARK, MANAGER, READER }

class AppUi(ctx: Context, val model: AppModel, val launch: UiLaunch) {
    private val prefs = ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
    val ui = FaceplateUi()
    /** (A6: process-wide, in AppMidi, so the OMX-27 and MIDI learn keep it across a rotation) */
    val feed: PanelFeed = model.midi.feed
    private val presetApplyExec: java.util.concurrent.ExecutorService =
        java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "LkPresetApply") }
    /** (A6) the MIDI mode page's mapping (its source id) */
    var modeSource by mutableStateOf<String?>(launch.modeSource)
    val themes = ThemeStore(prefs, ThemeStore.tokens(ctx), launch.theme)
    /** (iOS ca42bbc) skins: the user's background image (files/Skins) and a firmware's own */
    val skins = com.quixotic7.remotefm1.ui.theme.SkinStore(
        prefs, java.io.File(ctx.filesDir, "Skins"), com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder,
        fileFor = { sha -> model.fw.library.path(sha).takeIf { it.isFile }?.path },
        background = com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.background,
        post = com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.post)
    /** (MainActivity) the photo picker for the background image; [skinFailed]: the last pick wasn't an image */
    var pickBackground: (() -> Unit)? = null
    var skinFailed by mutableStateOf(false)
    val protector = ScreenProtector(prefs)
    var page by mutableStateOf<SheetPageId?>(null)
    var overlay by mutableStateOf<Overlay?>(null)
    /** where States and Safety copies go back to (null: the main page) */
    var dataBack by mutableStateOf<SheetPageId?>(SheetPageId.FIRMWARE)
    var saveOpen by mutableStateOf(false)
    var buttonNames by mutableStateOf(prefs.getBoolean(KEY_BUTTON_NAMES, true))
        private set
    /** "This phone" or "This tablet" */
    val deviceWord: String = if (ctx.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone"
    /** (F) the firmware lists' sort and Get firmware's filter */
    val listPrefs = FirmwareListPrefs.of(ctx)
    /** (F) the firmware sidebar (a swipe in from the left edge) */
    var sidebarOpen by mutableStateOf(false)
    /** (F) an opened .rfm1transfer: what came in, or why it wasn't read (the From another device page) */
    var transfer by mutableStateOf<com.quixotic7.remotefm1.data.TransferFile.Report?>(null)
    var transferNote by mutableStateOf("")

    /** (MainActivity) a document picker: [PICK_FIRMWARE], [PICK_BACKUP], [PICK_CART], [PICK_MIDI]; the share sheet for a file */
    var pickFiles: ((String) -> Unit)? = null
    var share: ((java.io.File, String) -> Unit)? = null
    /** (MainActivity) SAF CreateDocument launcher for exporting `.mid` files anywhere */
    var saveMidiDocument: ((suggestedName: String, bytes: ByteArray) -> Unit)? = null
    /** (MainActivity) the folder picker for Your data */
    var pickFolder: (() -> Unit)? = null
    /** MIDI File import/export planner & `ED_CRV op 125` transfer bridge */
    val midiFileBridge = com.quixotic7.remotefm1.midi.MidiFileBridge()
    var midiFileBack by mutableStateOf<SheetPageId?>(SheetPageId.MIDI)

    // the pages other milestones fill in: A4's firmware/ and A5's data/ wired (WiredPages.kt); A7: install/ + cart/
    var firmware: FirmwarePagesModel = AppFirmwarePages(this)
    val appData = AppDataPages(this, ctx)
    var data: DataPagesModel = appData
    val appFm1 = AppFm1Pages(this, ctx, prefs, launch)
    var fm1: FM1PagesModel = appFm1
    /** (the cartridge page) Replace…: the bank slot the picked file goes to; null: added to the list */
    var cartReplaceSlot: Int? = null
    /** (dc771c8) where the cartridge page goes back to: Settings, or Firmware when opened as RemoteFM1's editor */
    var cartBackTitle by mutableStateOf("Settings")

    init {
        model.engine.setButtonNames(buttonNames)
        loadView(model.source)
        launch.view?.let { FaceplateUi.Page.of(it) }?.let { ui.page = it }
        launch.deck?.let { FaceplateUi.Deck.of(it) }?.let { ui.deck = it }
        launch.knobs?.let { FaceplateUi.KnobSet.of(it) }?.let { ui.knobSet = it }
        ui.stepNumbers = launch.steps || prefs.getBoolean(KEY_STEPS, false)
        DisplayToneStore.ensureLoaded(prefs)
        ui.displayTone = DisplayToneStore.current
        launch.protector?.let { protector.set(it) }
        launch.peel?.let { protector.startFold = it }
        page = SheetPageId.of(launch.sheetPage)
        if (launch.sheet || page != null) ui.sheetOpen = true
        if (launch.themeEditor) ui.editorOpen = true
        if (launch.displayAlone) ui.expandedDisplay = true
        if (launch.demoMap) model.midi.demoMap()
        if (launch.learn) {
            model.midi.startLearn(ui)
            model.midi.learn.pick(launch.learnPick ?: "KN1")
        }
        if (launch.openManager) overlay = Overlay.MANAGER
        if (launch.openReader) overlay = Overlay.READER
        when (launch.page) {
            "diagnostics" -> overlay = Overlay.DIAGNOSTICS
            "bluetooth" -> overlay = Overlay.BLUETOOTH
            "stress" -> overlay = Overlay.STRESS_BENCHMARK
            "settings" -> { page = SheetPageId.SETTINGS; ui.sheetOpen = true }
            "midifiles" -> { midiFileBack = null; page = SheetPageId.MIDI_FILES; ui.sheetOpen = true }
            "audiomidi" -> { page = SheetPageId.AUDIO_TO_MIDI; ui.sheetOpen = true }
        }
        val weakUi = java.lang.ref.WeakReference(this)
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        model.midi.attachUiState(
            stateProvider = {
                val u = weakUi.get() ?: return@attachUiState null
                val activeTheme = u.skin?.theme ?: u.themes.current
                val engId = u.ui.liveEngineId
                val engineName = frankenLuccaEngineById(engId)?.name
                    ?: u.current?.name
                    ?: u.ui.word
                val surfaceMode = when (KeybedSettingsStore.mode) {
                    HostKeybedMode.PERF_PADS_4X4 -> when {
                        engId in setOf(10, 34, 40) -> LaunchkeyProfile.LaunchkeySurfaceMode.DRUM
                        u.ui.arpLatchActive -> LaunchkeyProfile.LaunchkeySurfaceMode.ARP
                        else -> LaunchkeyProfile.LaunchkeySurfaceMode.SCALE
                    }
                    HostKeybedMode.STEP_STRIP_16 -> LaunchkeyProfile.LaunchkeySurfaceMode.SKIFF
                    HostKeybedMode.XYZ_3D -> LaunchkeyProfile.LaunchkeySurfaceMode.WP
                    HostKeybedMode.COMPACT_TEST, HostKeybedMode.DUAL_ROW_8OCT, HostKeybedMode.ISOMORPHIC -> LaunchkeyProfile.LaunchkeySurfaceMode.KEYS
                }
                val pageName = when {
                    u.model.midi.encoderBridge.bank == LaunchkeyEncoderBank.BROWSE -> "BROWSE"
                    u.ui.modGridOpen -> "MOD MATRIX"
                    u.ui.soundLabOpen -> "SOUND LAB"
                    u.ui.knobBank == FaceplateUi.KnobBank.MACROS -> "MACROS"
                    u.ui.knobSet == FaceplateUi.KnobSet.KN -> "KN1-4"
                    else -> u.ui.page.title
                }
                val presetName = when {
                    u.ui.activePresetName.isNotBlank() -> u.ui.activePresetName
                    u.model.mode == Mode.PATTERN -> "TEST PATTERN"
                    u.ui.compareShowingA -> "COMPARE A"
                    u.ui.arpLatchActive -> "ARP LATCH"
                    else -> KeybedSettingsStore.mode.label
                }
                val trk = u.ui.activePart.coerceIn(0, 7)
                val padColors = u.model.midi.padBanks.renderPadColors(
                    theme = activeTheme,
                    activeTrack = trk,
                    fxActiveMask = u.ui.dawFxLatchedMask,
                    skiffStepMask16 = u.ui.dawSkiffStepMask16,
                    playStep16 = u.ui.dawPlayStep16,
                    activeClips = u.ui.v100SceneMatrix.activeClips,
                    quickRecallMask = u.ui.v090State.quickRecallMask,
                )
                LaunchkeyDawState(
                    theme = activeTheme,
                    activeTrack = trk,
                    surfaceMode = surfaceMode,
                    engineName = engineName,
                    presetName = presetName,
                    pageName = pageName,
                    latchedFxMask = u.ui.dawFxLatchedMask,
                    engineId = engId,
                    padColorsOverride = padColors,
                    padBankBanner = u.model.midi.padBanks.activeBank.shortTitle,
                )
            },
            paramLabelProvider = { idx ->
                weakUi.get()?.ui?.slotTelem?.getOrNull(idx)?.label?.takeIf { it.isNotBlank() }
            },
        )
        model.midi.attachWorkstationBridge(
            paramValueText = { idx ->
                val t = weakUi.get()?.ui?.slotTelem?.getOrNull(idx)
                if (t != null && t.label.isNotBlank() && t.normVal in 0..127) "${t.normVal}" else null
            },
            faderValueText = { idx ->
                val u = weakUi.get() ?: return@attachWorkstationBridge null
                when (idx) {
                    0 -> "${u.ui.dawMasterVol7}"
                    in 1..4 -> "${u.ui.mixerState.levels.getOrElse(idx - 1) { 100 }}"
                    7 -> "${u.ui.surge2State.sceneMix}"
                    8 -> "${u.ui.dawBpm} BPM"
                    else -> null
                }
            },
            engineLabel = {
                val u = weakUi.get() ?: return@attachWorkstationBridge "ENGINE"
                frankenLuccaEngineById(u.ui.liveEngineId)?.let { "#${it.id} ${it.name}" }
                    ?: (u.ui.liveEngineId?.let { "#$it" } ?: "ENGINE")
            },
            presetLabel = {
                weakUi.get()?.ui?.activePresetName?.ifBlank { "PRESET" } ?: "PRESET"
            },
            browserOpen = { weakUi.get()?.ui?.presetBrowserOpen == true },
            buttonLedSnapshot = {
                val u = weakUi.get() ?: return@attachWorkstationBridge LaunchkeyButtonLedSnapshot()
                LaunchkeyButtonLedSnapshot(
                    playing = u.ui.dawPlaying || u.feed.lights.playGreen > 0,
                    recording = u.ui.dawRecording || u.feed.lights.buttons[PanelLabel.REC.ordinal] > 0,
                    songLoop = u.ui.dawSongLoop,
                    clickOn = u.ui.dawClickOn,
                    partsOffMask = u.ui.dawPartsOffMask,
                    compareShowingA = u.ui.compareShowingA,
                )
            },
            activeClips = { weakUi.get()?.ui?.v100SceneMatrix?.activeClips.orEmpty() },
            syncEncoderBank = { bank ->
                val u = weakUi.get() ?: return@attachWorkstationBridge
                when (bank) {
                    LaunchkeyEncoderBank.PARAM_8 -> u.ui.knobBank = FaceplateUi.KnobBank.PANEL
                    LaunchkeyEncoderBank.MACROS -> u.ui.knobBank = FaceplateUi.KnobBank.MACROS
                    LaunchkeyEncoderBank.BROWSE -> Unit
                }
            },
            stepCategory = { delta, cat2 ->
                if (!PresetBrowserNavigator.stepCategory(delta)) {
                    weakUi.get()?.model?.midi?.launchkeyDaw?.showTempParam("CATEGORY", cat2?.label ?: "ALL")
                }
            },
            stepEngine = { delta ->
                val u = weakUi.get() ?: return@attachWorkstationBridge
                if (!PresetBrowserNavigator.stepEngine(delta)) {
                    val nextId = u.model.midi.encoderBridge.stepEngineId(u.ui.liveEngineId, delta)
                    u.ui.liveEngineId = nextId
                    u.feed.sysexToFirmware(WorkstationSysEx.engineSet(nextId))
                    val eng = frankenLuccaEngineById(nextId)
                    u.model.midi.launchkeyDaw.showTempParam(
                        "ENGINE",
                        if (eng != null) "#${eng.id} ${eng.name}" else "#$nextId",
                    )
                }
            },
            stepPreset = { delta ->
                val u = weakUi.get() ?: return@attachWorkstationBridge
                if (PresetBrowserNavigator.stepPreset(delta)) return@attachWorkstationBridge
                val list = u.model.presetCatalog.filter(
                    cat2 = u.model.midi.encoderBridge.currentCat2(),
                    engineId = null,
                )
                if (list.isEmpty()) return@attachWorkstationBridge
                val curIdx = u.ui.activePresetId?.let { id -> list.indexOfFirst { it.id == id } } ?: -1
                val step = if (delta < 0) -1 else 1
                val nextIdx = if (curIdx < 0) {
                    if (step > 0) 0 else list.lastIndex
                } else {
                    (curIdx + step + list.size) % list.size
                }
                val preset = list[nextIdx]
                val trk = u.ui.activePart.coerceIn(0, 7)
                u.ui.activePresetId = preset.id
                u.ui.activePresetName = preset.name
                u.ui.selectedEngineId = preset.engineId
                val (l1, l2) = u.model.midi.encoderBridge.formatBrowseOled(preset)
                u.model.midi.launchkeyDaw.showTempParam(l1, l2)
                presetApplyExec.execute {
                    val res = u.model.presetCatalog.applyPreset(
                        preset = preset,
                        track = trk,
                        sendSysEx = { frame -> mainHandler.post { u.feed.sysexToFirmware(frame) } },
                    )
                    if (res.ok) {
                        mainHandler.post {
                            u.feed.requestTelemRefresh(immediate = true)
                            u.feed.requestV090Refresh(immediate = true)
                        }
                    }
                }
            },
            quantisePressed = {
                val u = weakUi.get() ?: return@attachWorkstationBridge
                val nextQuant = (u.ui.v100SceneMatrix.quant + 1) % 4
                u.feed.sysexToFirmware(WorkstationSysEx.sceneSetQuant(nextQuant))
            },
        )
    }

    val current: FirmwareEntry? get() = firmware.entries.firstOrNull { it.id == model.selected }

    /** (iOS ca42bbc) the image behind the faceplate: the playing firmware's own skin, else the user's background */
    val skin: com.quixotic7.remotefm1.ui.theme.Skin?
        get() = skins.skin(if (model.mode == Mode.CORE) model.selected else null)

    /** (the photo picker's result) read and stored off the main thread */
    fun backgroundPicked(read: () -> ByteArray?) {
        com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.background {
            val ok = runCatching { read()?.let { skins.setImage(it) } }.getOrNull() ?: false
            com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.post { skinFailed = !ok }
        }
    }

    val chip: PanelChip
        get() = if (model.source != Source.FM1) {
            PanelChip.forLocalCore(model.current?.kind)
        } else when (model.state) {
            is LinkState.InUse -> PanelChip.IN_USE
            is LinkState.Connected -> PanelChip.LINKED
            else -> PanelChip.SEARCHING
        }

    val chipText: String
        get() {
            val c = chip
            val cores = if (c == PanelChip.NATIVE_MC) model.engineStatus.optInt("mc_cores", 0) else 0
            return c.label(cores)
        }

    // (G, iOS 391497e: no page reads what moves at every 66 ms poll) set by the model only on change
    val running: Boolean get() = model.coreRunning

    fun openSheet(p: SheetPageId? = null) {
        page = p
        ui.sheetOpen = true
    }

    fun closeSheet() {
        ui.sheetOpen = false
    }

    /** States (Save state…: its field open) or Safety copies, back to [from] */
    fun openData(p: SheetPageId, from: SheetPageId?, saving: Boolean = false) {
        dataBack = from
        saveOpen = saving
        page = p
    }

    fun useButtonNames(on: Boolean) {
        buttonNames = on
        prefs.edit().putBoolean(KEY_BUTTON_NAMES, on).apply()
        model.engine.setButtonNames(on)
    }

    fun useStepNumbers(on: Boolean) {
        ui.stepNumbers = on
        prefs.edit().putBoolean(KEY_STEPS, on).apply()
    }

    // ---- the view per sound source (iOS: the last view used with that source)
    private fun viewKey(s: Source) = "rfm1.view.${if (s == Source.FM1) "fm1" else "phone"}"

    fun dispose() {
        presetApplyExec.shutdownNow()
    }

    fun saveView() {
        prefs.edit().putString(viewKey(model.source), "${ui.page.raw},${ui.deck.raw},${ui.knobSet.raw}").apply()
    }

    private fun loadView(s: Source) {
        val v = prefs.getString(viewKey(s), "")!!.split(",")
        ui.page = FaceplateUi.Page.of(v.getOrNull(0)) ?: FaceplateUi.Page.FULL
        ui.deck = FaceplateUi.Deck.of(v.getOrNull(1)) ?: FaceplateUi.Deck.BUTTONS
        ui.knobSet = FaceplateUi.KnobSet.of(v.getOrNull(2)) ?: FaceplateUi.KnobSet.MAIN
    }

    /** the sound source picked on the sheet (the last view of that source comes back) */
    fun pick(s: Source) {
        if (s == model.source) {
            if (s == Source.FM1) model.useSource(s)
            return
        }
        saveView()
        model.useSource(s)
        loadView(s)
    }

    companion object {
        const val KEY_BUTTON_NAMES = "rfm1.buttonNames"
        const val KEY_STEPS = "rfm1.stepNumbers"
        const val PICK_FIRMWARE = "firmware"
        const val PICK_BACKUP = "backup"
        const val PICK_CART = "cart"
        const val PICK_MIDI = "midi"            // Standard MIDI Files (.mid / .midi)
    }
}
