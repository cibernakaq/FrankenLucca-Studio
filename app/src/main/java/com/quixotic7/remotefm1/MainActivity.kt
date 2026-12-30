// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.quixotic7.remotefm1.data.DataFolder
import com.quixotic7.remotefm1.data.Incoming
import com.quixotic7.remotefm1.data.StateFile
import com.quixotic7.remotefm1.firmware.FirmwareCenter
import java.io.File
import kotlinx.coroutines.launch
import com.quixotic7.remotefm1.cart.AndroidCartTransport
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.quixotic7.remotefm1.ui.AppUi
import com.quixotic7.remotefm1.ui.MainScreen
import com.quixotic7.remotefm1.ui.Overlay
import com.quixotic7.remotefm1.ui.SheetPageId
import com.quixotic7.remotefm1.ui.UiLaunch

/**
 * The app's one activity: the faceplate (ui/MainScreen.kt) edge to edge, the system bars hidden as on iOS. Launch
 * extras (adb `am start --ez` / `--es`): fake, fakeble, virtual (debug), source fm1|tablet, mode pattern|core,
 * core <id>, sound, output <kind>, page diagnostics|bluetooth|settings, and the faceplate's (UiLaunch): view, deck,
 * knobs, sheet, sheetpage, theme, themeeditor, protector on|off, peel 0..1, displayalone, steps.
 */
class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel
    internal lateinit var appUi: AppUi
    private var picking = AppUi.PICK_FIRMWARE
    // the document pickers (Add firmware…, Restore from backup…) and the Your data folder
    // (G, iOS PickerFolder) each picker opens where its kind last picked from
    private val pick = registerForActivityResult(PickerFolder.Open({ PickerFolder.of(this, folderKey(picking)).initial })) { uris ->
        if (uris.isNotEmpty()) PickerFolder.of(this, folderKey(picking)).remember(uris)
        picked(uris)
    }
    // (G) a web editor's file input: the app's picker, in the folder last picked from
    private var editorPicked: ((List<Uri>) -> Unit)? = null
    private var editorMultiple = true
    private val editorPick = registerForActivityResult(PickerFolder.Open({ PickerFolder.of(this, PickerFolder.EDITOR).initial })) { uris ->
        val done = editorPicked
        editorPicked = null
        done?.invoke(if (editorMultiple) uris else uris.take(1))
    }

    private fun folderKey(kind: String) = when (kind) {
        AppUi.PICK_BACKUP -> PickerFolder.RESTORE
        AppUi.PICK_CART -> PickerFolder.CART
        AppUi.PICK_MIDI -> PickerFolder.MIDI
        else -> PickerFolder.FIRMWARE
    }
    private var pendingMidiExportBytes: ByteArray? = null
    private val saveMidi = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/midi")) { u ->
        val bytes = pendingMidiExportBytes
        pendingMidiExportBytes = null
        if (u != null && bytes != null) {
            runCatching {
                contentResolver.openOutputStream(u)?.use { it.write(bytes) }
            }.onFailure { err ->
                model.midi.feed.toast.show(
                    "Save failed: ${err.message ?: "error"}",
                    com.quixotic7.remotefm1.ui.faceplate.ToastCenter.Tone.NEUTRAL,
                )
            }.onSuccess {
                model.midi.feed.toast.show(
                    "Saved .mid file",
                    com.quixotic7.remotefm1.ui.faceplate.ToastCenter.Tone.OK,
                )
            }
        }
    }
    // (iOS ca42bbc) the background image: the photo picker (no storage permission)
    private val photo = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) appUi.backgroundPicked { contentResolver.openInputStream(u)?.use { it.readBytes() } }
    }
    private val ioExec = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "MainIo") }

    private val folder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            ioExec.execute {
                val (ok, mig) = com.quixotic7.remotefm1.data.WorkspaceStorage.onSafFolderPicked(applicationContext, u, migrateExisting = true)
                com.quixotic7.remotefm1.folder.RemoteFolderHost.refresh(applicationContext)
                runOnUiThread {
                    if (!isDestroyed) {
                        appUi.appData.folderPicked(ok)
                        if (ok && mig != null && mig.copied > 0) {
                            appUi.feed.toast.show(
                                "Workspace migrated: ${mig.copied} files copied safely",
                                com.quixotic7.remotefm1.ui.faceplate.ToastCenter.Tone.OK,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        model = AppModel.get(this, LaunchOptions.from(intent.extras))
        model.playingListener = { playing, text -> PlaybackService.update(applicationContext, playing, text) }
        PlaybackService.update(applicationContext, model.playing, model.playingText)
        appUi = AppUi(this, model, UiLaunch.from(intent.extras))
        appUi.pickFiles = { kind ->
            picking = kind
            val mimes = when (kind) {
                AppUi.PICK_BACKUP -> arrayOf("application/zip", "application/octet-stream", StateFile.MIME, "*/*")
                AppUi.PICK_MIDI -> arrayOf("audio/midi", "audio/x-midi", "application/x-midi", "application/octet-stream", "*/*")
                else -> arrayOf("*/*")
            }
            pick.launch(mimes)
        }
        appUi.pickFolder = {
            val initDocs = runCatching {
                android.provider.DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents",
                    "primary:Documents",
                )
            }.getOrNull()
            folder.launch(initDocs)
        }
        appUi.pickBackground = {
            photo.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        appUi.share = { f, mime -> shareFile(f, mime) }
        appUi.saveMidiDocument = { suggestedName, bytes ->
            pendingMidiExportBytes = bytes
            saveMidi.launch(suggestedName)
        }
        com.quixotic7.remotefm1.managers.ManagerBridge.picker = { multiple, done ->
            editorPicked?.invoke(emptyList())
            editorPicked = done
            editorMultiple = multiple
            runCatching { editorPick.launch(arrayOf("*/*")) }.onFailure { editorPicked = null; done(emptyList()) }
        }
        com.quixotic7.remotefm1.managers.ManagerBridge.share = { f, mime -> shareFile(f, mime) }
        var linkAwake = false
        var concertAwake = model.midi.settings.liveConcertMode
        fun updateKeepScreenOn() {
            runOnUiThread {
                if (linkAwake || concertAwake) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        appUi.appFm1.keepAwake = { on ->
            linkAwake = on
            updateKeepScreenOn()
        }
        model.onConcertWindowChanged = { on ->
            concertAwake = on
            updateKeepScreenOn()
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= 24) {
                    runCatching { window.setSustainedPerformanceMode(on) }
                }
            }
        }
        handle(intent)
        setContent { MainScreen(appUi) { askNotifications() } }
    }

    // (A5) back in the foreground: the States mirror synced (off the main thread)
    override fun onStart() {
        super.onStart()
        model.mirrorSync()
        model.battery.becameActive()                    // (G: the battery) back: the firmware runs again if it stopped
        com.quixotic7.remotefm1.folder.RemoteFolderHost.noteChanged()   // (files may have come into the RemoteFM1 folder)
    }

    override fun onResume() {
        super.onResume()
        ioExec.execute {
            if (com.quixotic7.remotefm1.data.WorkspaceStorage.mode(applicationContext) ==
                com.quixotic7.remotefm1.data.WorkspaceMode.DEFAULT_APP_EXTERNAL
            ) {
                if (com.quixotic7.remotefm1.data.WorkspaceStorage.hasAllFilesAccess()) {
                    val target = com.quixotic7.remotefm1.data.WorkspaceStorage.defaultRoot(applicationContext)
                    com.quixotic7.remotefm1.data.WorkspaceStorage.ensureDefaultLayout(target)
                    val legacy = com.quixotic7.remotefm1.data.WorkspaceStorage.legacyAppExternalRoot(applicationContext)
                    if (legacy.isDirectory && legacy != target) {
                        com.quixotic7.remotefm1.data.WorkspaceStorage.copyNonDestructive(
                            com.quixotic7.remotefm1.data.FileTree(legacy),
                            com.quixotic7.remotefm1.data.FileTree(target),
                        )
                    }
                }
                com.quixotic7.remotefm1.folder.RemoteFolderHost.refresh(applicationContext)
            }
            com.quixotic7.remotefm1.folder.RemoteFolderHost.noteChanged()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.quixotic7.remotefm1.ai.LiteRtRuntimeManager.onTrimMemory(level)
    }

    override fun onDestroy() {
        if (::appUi.isInitialized) {
            appUi.appFm1.keepAwake = {}
            appUi.dispose()
        }
        if (::model.isInitialized) {
            model.onConcertWindowChanged = null
        }
        com.quixotic7.remotefm1.managers.ManagerBridge.picker = null
        com.quixotic7.remotefm1.managers.ManagerBridge.share = null
        ioExec.shutdown()
        super.onDestroy()
    }

    // the app goes to the background: the flash saved (iOS's didEnterBackground); the sound and link go on
    override fun onStop() {
        super.onStop()
        model.didEnterBackground()
        if (!isChangingConfigurations) model.battery.enteredBackground()   // (G: the battery's checks every 15 s)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
        when (intent.getStringExtra("page")) {
            "diagnostics" -> appUi.overlay = Overlay.DIAGNOSTICS
            "bluetooth" -> appUi.overlay = Overlay.BLUETOOTH
            "settings" -> appUi.openSheet(SheetPageId.SETTINGS)
            "midifiles" -> {
                appUi.midiFileBack = null
                appUi.openSheet(SheetPageId.MIDI_FILES)
            }
        }
    }

    // a USB device the manifest's filter matched (the FM-1 plugged in): logged; Android's MIDI service opens it and
    // RfmMidi finds it as a MIDI device (no USB permission is needed for that)
    private fun handle(i: Intent?) {
        open(i)
        if (i?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            val d: UsbDevice? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            Log.i(AppModel.TAG, "USB attached: ${d?.let { "%04x:%04x %s / %s".format(it.vendorId, it.productId, it.manufacturerName, it.productName) }}")
            if (model.source == Source.FM1) model.link.rescan()
        }
    }

    private fun picked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        when (picking) {
            AppUi.PICK_BACKUP -> appUi.appData.restoreFrom(uris)
            AppUi.PICK_MIDI -> {
                appUi.midiFileBridge.loadUri(contentResolver, uris[0])
                appUi.openSheet(SheetPageId.MIDI_FILES)
            }
            AppUi.PICK_CART -> {
                val slot = appUi.cartReplaceSlot
                appUi.cartReplaceSlot = null
                val s = appUi.appFm1.cart
                kotlinx.coroutines.MainScope().launch {
                    if (slot != null) s.replace(slot, AndroidCartTransport.read(this@MainActivity, uris[0]))
                    else uris.forEach { s.add(AndroidCartTransport.read(this@MainActivity, it)) }
                }
            }
        }
    }

    /** a file through the share sheet (the FileProvider: the cache's share/) */
    private fun shareFile(f: File, mime: String) {
        val u = FileProvider.getUriForFile(this, "$packageName.files", f)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, f.name))
    }

    // a file opened with the app: a .rfm1state (imported, its States page), else an .rfm1 (added and played)
    private fun open(i: Intent?) {
        if (i == null || i.action == Intent.ACTION_MAIN || i.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) return
        val uris = Incoming.uris(i)
        // (F, iOS 9494ebe) a .rfm1transfer: everything imported, the From another device page
        val xfer = uris.filter { com.quixotic7.remotefm1.ui.Transfers.isTransfer(Incoming.name(contentResolver, it)) || i.type == com.quixotic7.remotefm1.data.TransferFile.MIME }
        if (xfer.isNotEmpty()) {
            xfer.forEach { com.quixotic7.remotefm1.ui.Transfers.open(appUi, this, it) }
            return
        }
        val states = uris.filter { Incoming.name(contentResolver, it).lowercase().endsWith(".${StateFile.EXTENSION}") }
        if (states.isNotEmpty()) {
            ioExec.execute {
                var note = ""
                var selId: String? = null
                for (u in states) {
                    Incoming.importState(contentResolver, u, model.stateLib).onSuccess { r ->
                        val c = model.catalog.firstOrNull { it.firmwareID == r.state.firmwareID }
                        if (c != null && c.id != model.selected) selId = c.id
                        note = Incoming.notice(r, c != null, model.fw.store.available.value.any { it.id == r.state.firmwareID })
                    }.onFailure { note = it.message ?: "Not imported." }
                }
                runOnUiThread {
                    if (!isDestroyed) {
                        selId?.let { model.select(it) }
                        model.showMessage(note)
                        appUi.openData(SheetPageId.STATES, null)
                        appUi.ui.sheetOpen = true
                    }
                }
            }
            return
        }
        // (A7) a DX7 cartridge: the cartridge page
        val syx = uris.filter { Incoming.name(contentResolver, it).lowercase().endsWith(".syx") || i.type?.contains("syx") == true || i.type?.contains("sysex") == true }
        if (syx.isNotEmpty()) {
            syx.forEach { appUi.appFm1.openSyx(this, it) }
            return
        }
        // Standard MIDI Files (.mid / .midi): MIDI Files planner sheet
        val midiMime = i.type?.lowercase() in setOf("audio/midi", "audio/x-midi", "application/x-midi")
        val midiUris = uris.filter { u ->
            val n = Incoming.name(contentResolver, u).lowercase()
            n.endsWith(".mid") || n.endsWith(".midi") || midiMime
        }
        if (midiUris.isNotEmpty()) {
            appUi.midiFileBridge.loadUri(contentResolver, midiUris[0])
            appUi.midiFileBack = null
            appUi.openSheet(SheetPageId.MIDI_FILES)
            return
        }
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
    }
}
