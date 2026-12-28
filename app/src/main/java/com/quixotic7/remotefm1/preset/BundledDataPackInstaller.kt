// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.preset

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.quixotic7.remotefm1.folder.Fs
import com.quixotic7.remotefm1.folder.RemoteFolder
import com.quixotic7.remotefm1.folder.RemoteFolderHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

sealed class PackInstallState {
    object Idle : PackInstallState()
    data class Checking(val message: String = "Checking sound packs...") : PackInstallState()
    data class Downloading(val bytesReceived: Long, val totalBytes: Long) : PackInstallState()
    data class Extracting(val entriesDone: Int, val entriesTotal: Int, val currentFile: String) : PackInstallState()
    data class Mounting(val filesScanned: Int, val currentDir: String) : PackInstallState()
    data class Done(val summary: InstallSummary) : PackInstallState()
    data class Error(val message: String) : PackInstallState()
}

data class InstallSummary(
    val packKind: String,
    val filesExtracted: Int,
    val presetsLoaded: Int,
    val wavetablesIndexed: Int,
    val sha256: String,
    val skippedAlreadyInstalled: Boolean = false,
    val syncedToRemoteFolder: Boolean = false,
    val coreRescanSent: Boolean = false,
)

data class SurgeMountResult(
    val rootPath: String,
    val fxpCount: Int,
    val wavetableCount: Int,
)

data class VirtualSurgeFile(
    val relativePath: String,
    val byteLoader: () -> ByteArray?,
)

data class PackAvailabilityStatus(
    val basePackInstalled: Boolean,
    val basePackSha256: String,
    val fullExpansionInstalled: Boolean,
    val fullExpansionSha256: String,
    val localExpansionZipFound: File?,
    val mountedSurgeDataPath: String,
    val remoteFolderMounted: Boolean,
    val presetCount: Int,
    val wavetableCount: Int,
)

interface PackDownloadTransport {
    fun download(
        url: String,
        destFile: File,
        expectedBytes: Long,
        onProgress: (received: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean,
    ): String // returns lowercase SHA-256 hex
}

class HttpPackDownloadTransport(
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 60_000,
) : PackDownloadTransport {
    override fun download(
        url: String,
        destFile: File,
        expectedBytes: Long,
        onProgress: (received: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean,
    ): String {
        require(url.startsWith("https://", ignoreCase = true)) { "Expansion URL must use HTTPS" }
        var currentUrl = url
        var redirects = 0
        var conn: HttpURLConnection? = null
        while (redirects < 6) {
            val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "FrankenLucca-Studio-Android")
            }
            val code = c.responseCode
            if (code in 301..308) {
                val next = c.getHeaderField("Location")
                c.disconnect()
                if (next.isNullOrBlank()) throw IOException("Redirect without Location ($code)")
                val resolved = URL(URL(currentUrl), next).toString()
                require(resolved.startsWith("https://", ignoreCase = true)) { "Insecure redirect rejected: $resolved" }
                currentUrl = resolved
                redirects++
                continue
            }
            if (code !in 200..299) {
                c.disconnect()
                throw IOException("HTTP $code downloading Surge expansion pack")
            }
            conn = c
            break
        }
        val activeConn = conn ?: throw IOException("Too many HTTP redirects")
        try {
            val total = activeConn.contentLengthLong.takeIf { it > 0L } ?: expectedBytes
            val md = MessageDigest.getInstance("SHA-256")
            var received = 0L
            destFile.parentFile?.mkdirs()
            activeConn.inputStream.use { input ->
                FileOutputStream(destFile).use { out ->
                    val buf = ByteArray(65536)
                    while (true) {
                        if (isCancelled()) throw IOException("Cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n > 0) {
                            out.write(buf, 0, n)
                            md.update(buf, 0, n)
                            received += n
                            onProgress(received, total)
                        }
                    }
                    out.flush()
                }
            }
            return md.digest().toHexLower()
        } finally {
            activeConn.disconnect()
        }
    }
}

/**
 * First-run non-blocking Surge Base Data Pack extractor, 1-tap Full Expansion Pack installer
 * (local `/sdcard/`, SAF picker, or GitHub Releases HTTPS), and direct original Surge XT
 * `resources/data` folder mounter.
 */
class BundledDataPackInstaller(
    val internalRoot: File,
    val catalog: PresetCatalog,
    private val prefs: SharedPreferences? = null,
    private val assetOpener: ((String) -> InputStream?)? = null,
    private val remoteFolderProvider: () -> RemoteFolder? = { RemoteFolderHost.folder },
    private val onRemoteFolderChanged: () -> Unit = { RemoteFolderHost.noteChanged() },
    private val downloadTransport: PackDownloadTransport = HttpPackDownloadTransport(),
) {
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "rfm-pack-installer").apply { isDaemon = true }
    }
    private val cancelFlag = AtomicBoolean(false)
    private val installLock = Any()

    private val _state = MutableStateFlow<PackInstallState>(PackInstallState.Idle)
    val state: StateFlow<PackInstallState> = _state.asStateFlow()

    @Volatile
    var mountedSurgePath: String = prefs?.getString(KEY_MOUNTED_SURGE_PATH, "").orEmpty()
        private set

    fun cancelCurrentOperation() {
        cancelFlag.set(true)
    }

    /** Returns current installation & mount status across internal storage and SAF folder. */
    fun status(extraSearchDirs: List<File> = emptyList()): PackAvailabilityStatus {
        val baseSha = readStamp(STAMP_BASE_INTERNAL)
        val fullSha = readStamp(STAMP_FULL_INTERNAL)
        return PackAvailabilityStatus(
            basePackInstalled = baseSha.isNotEmpty() && File(internalRoot, "presets").isDirectory,
            basePackSha256 = baseSha,
            fullExpansionInstalled = fullSha.isNotEmpty() || File(internalRoot, "surge_full_catalog.json").isFile,
            fullExpansionSha256 = fullSha,
            localExpansionZipFound = detectLocalExpansionPack(extraSearchDirs),
            mountedSurgeDataPath = mountedSurgePath,
            remoteFolderMounted = remoteFolderProvider() != null,
            presetCount = catalog.presets.value.size,
            wavetableCount = catalog.wavetableResolver.size,
        )
    }

    /**
     * Launches first-run non-blocking extraction of `assets/packs/felucca_unleashed-surge_data_pack.zip`
     * on a background worker thread, followed by core rescan (`ED_CRV op 73 sub 6 act=1`).
     */
    fun ensureBasePackAsync(
        sendSysEx: ((ByteArray) -> Boolean)? = null,
        onComplete: ((Result<InstallSummary>) -> Unit)? = null,
    ) {
        worker.execute {
            val res = runCatching { ensureBasePackSync(sendSysEx) }
            res.onFailure { err ->
                _state.value = PackInstallState.Error(err.message ?: "Base pack install failed")
            }
            onComplete?.invoke(res)
        }
    }

    /**
     * Ensures the bundled Surge Base Pack is extracted once per SHA-256 to [internalRoot]
     * (and synced to any mounted [RemoteFolder] under `data/felucca_unleashed/`), refreshes
     * [catalog], and triggers `ED_CRV op 73 sub 6 act=1`.
     */
    fun ensureBasePackSync(sendSysEx: ((ByteArray) -> Boolean)? = null): InstallSummary = synchronized(installLock) {
        cancelFlag.set(false)
        _state.value = PackInstallState.Checking("Checking bundled Surge Base Pack...")

        // Ensure factory_catalog.json & surge_catalog.json are loaded even before/without zip
        loadAssetCatalogsIfMissing()

        val opener = assetOpener
            ?: throw IOException("No asset opener configured for $BASE_PACK_ASSET_PATH")

        val tempZip = File(internalRoot, ".tmp_base_pack.zip")
        internalRoot.mkdirs()
        val sha: String
        try {
            val stream = BASE_PACK_ASSET_CANDIDATES.firstNotNullOfOrNull { cand -> opener(cand) }
                ?: throw IOException("Missing bundled asset: ${BASE_PACK_ASSET_CANDIDATES.joinToString(" or ")}")
            stream.use { input ->
                sha = copyStreamWithSha256(input, tempZip, null)
            }

            val internalAlreadyCurrent = readStamp(STAMP_BASE_INTERNAL) == sha &&
                File(internalRoot, "presets").isDirectory &&
                File(internalRoot, "wavetables").isDirectory

            val rf = remoteFolderProvider()
            val rfId = rf?.location.orEmpty()
            val rfStampKey = if (rfId.isNotEmpty()) "${sha}@$rfId" else ""
            val remoteAlreadyCurrent = rf == null || (
                readStamp(STAMP_BASE_REMOTE) == rfStampKey &&
                    remoteHasBasePack(rf)
                )

            if (internalAlreadyCurrent && remoteAlreadyCurrent) {
                refreshCatalogFromDisk(rf)
                val summary = InstallSummary(
                    packKind = "base",
                    filesExtracted = 0,
                    presetsLoaded = catalog.presets.value.size,
                    wavetablesIndexed = catalog.wavetableResolver.size,
                    sha256 = sha,
                    skippedAlreadyInstalled = true,
                    syncedToRemoteFolder = rf != null,
                    coreRescanSent = false,
                )
                _state.value = PackInstallState.Done(summary)
                return@synchronized summary
            }

            var extractedCount = 0
            if (!internalAlreadyCurrent) {
                extractedCount = extractZipToDir(tempZip, internalRoot)
                writeStamp(STAMP_BASE_INTERNAL, sha)
            }

            var syncedRemote = false
            if (rf != null && !remoteAlreadyCurrent) {
                if (syncDirectoryToRemoteFolder(internalRoot, rf)) {
                    writeStamp(STAMP_BASE_REMOTE, rfStampKey)
                    onRemoteFolderChanged()
                    syncedRemote = true
                }
            }

            refreshCatalogFromDisk(rf)
            val rescanSent = sendSysEx?.invoke(PresetCatalog.buildFs1RescanSysEx()) == true
            val summary = InstallSummary(
                packKind = "base",
                filesExtracted = extractedCount,
                presetsLoaded = catalog.presets.value.size,
                wavetablesIndexed = catalog.wavetableResolver.size,
                sha256 = sha,
                skippedAlreadyInstalled = false,
                syncedToRemoteFolder = syncedRemote,
                coreRescanSent = rescanSent,
            )
            _state.value = PackInstallState.Done(summary)
            summary
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    /**
     * Scans standard Android local folders (`/sdcard/Download/`, `/sdcard/Documents/felucca_unleashed/`,
     * public Downloads/Documents, and [extraSearchDirs]) for `felucca_unleashed-surge_full_expansion_pack.zip`.
     */
    fun detectLocalExpansionPack(extraSearchDirs: List<File> = emptyList()): File? {
        val candidates = LinkedHashSet<File>()
        for (dir in extraSearchDirs) {
            candidates.add(File(dir, FULL_EXPANSION_FILENAME))
        }
        candidates.add(File("/sdcard/Download/$FULL_EXPANSION_FILENAME"))
        candidates.add(File("/sdcard/Documents/felucca_unleashed/$FULL_EXPANSION_FILENAME"))
        candidates.add(File(internalRoot, FULL_EXPANSION_FILENAME))
        runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.let {
                candidates.add(File(it, FULL_EXPANSION_FILENAME))
            }
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)?.let {
                candidates.add(File(File(it, "felucca_unleashed"), FULL_EXPANSION_FILENAME))
            }
        }
        return candidates.firstOrNull { isReadableZipFile(it) }
    }

    /**
     * Installs the Surge XT Full Expansion Pack (`3,563` presets + `1,097` `.wt` + `200` tunings)
     * from an [InputStream] (SAF file picker, local `/sdcard/` file, or downloaded archive).
     */
    fun installExpansionZip(
        inputStream: InputStream,
        expectedSha256: String? = FULL_EXPANSION_EXPECTED_SHA256,
        sendSysEx: ((ByteArray) -> Boolean)? = null,
    ): InstallSummary = synchronized(installLock) {
        cancelFlag.set(false)
        internalRoot.mkdirs()
        _state.value = PackInstallState.Checking("Validating Surge Full Expansion ZIP...")
        val tempZip = File(internalRoot, ".tmp_full_expansion.zip")
        try {
            val sha = copyStreamWithSha256(inputStream, tempZip, null)
            if (!expectedSha256.isNullOrBlank() && !sha.equals(expectedSha256.trim(), ignoreCase = true)) {
                throw IOException("SHA-256 mismatch (got $sha, expected $expectedSha256)")
            }
            return@synchronized installExpansionZipFileLocked(tempZip, sha, sendSysEx)
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    /** Installs the Full Expansion Pack from a local [File] (e.g. detected on `/sdcard/`). */
    fun installExpansionZipFile(
        zipFile: File,
        expectedSha256: String? = FULL_EXPANSION_EXPECTED_SHA256,
        sendSysEx: ((ByteArray) -> Boolean)? = null,
    ): InstallSummary {
        require(zipFile.isFile) { "Expansion ZIP not found: ${zipFile.absolutePath}" }
        return FileInputStream(zipFile).use { input ->
            installExpansionZip(input, expectedSha256 = expectedSha256, sendSysEx = sendSysEx)
        }
    }

    /** Installs the Full Expansion Pack from an Android SAF [Uri]. */
    fun installExpansionFromUri(
        ctx: Context,
        uri: Uri,
        expectedSha256: String? = FULL_EXPANSION_EXPECTED_SHA256,
        sendSysEx: ((ByteArray) -> Boolean)? = null,
    ): InstallSummary {
        val stream = ctx.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open expansion pack URI: $uri")
        return stream.use { installExpansionZip(it, expectedSha256 = expectedSha256, sendSysEx = sendSysEx) }
    }

    /**
     * Downloads the Surge Full Expansion Pack (`30.4 MB`) from GitHub Releases over HTTPS with
     * live progress + SHA-256 verification and installs it immediately.
     */
    fun downloadAndInstallExpansionPack(
        url: String = FULL_EXPANSION_RELEASE_URL,
        expectedSha256: String = FULL_EXPANSION_EXPECTED_SHA256,
        expectedBytes: Long = FULL_EXPANSION_EXPECTED_BYTES,
        sendSysEx: ((ByteArray) -> Boolean)? = null,
    ): InstallSummary = synchronized(installLock) {
        cancelFlag.set(false)
        internalRoot.mkdirs()
        val tempZip = File(internalRoot, ".tmp_download_full_expansion.zip")
        try {
            _state.value = PackInstallState.Downloading(0L, expectedBytes)
            val sha = downloadTransport.download(
                url = url,
                destFile = tempZip,
                expectedBytes = expectedBytes,
                onProgress = { rec, tot -> _state.value = PackInstallState.Downloading(rec, tot) },
                isCancelled = { cancelFlag.get() },
            )
            if (expectedSha256.isNotBlank() && !sha.equals(expectedSha256.trim(), ignoreCase = true)) {
                throw IOException("Downloaded expansion SHA-256 mismatch ($sha)")
            }
            return@synchronized installExpansionZipFileLocked(tempZip, sha, sendSysEx)
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    /** Non-blocking 1-tap Full Expansion Pack installer (auto-detects local ZIP first or downloads HTTPS). */
    fun installOrDownloadFullExpansionAsync(
        preferLocalZip: Boolean = true,
        extraSearchDirs: List<File> = emptyList(),
        sendSysEx: ((ByteArray) -> Boolean)? = null,
        onComplete: ((Result<InstallSummary>) -> Unit)? = null,
    ) {
        worker.execute {
            val res = runCatching {
                val localZip = if (preferLocalZip) detectLocalExpansionPack(extraSearchDirs) else null
                if (localZip != null) {
                    installExpansionZipFile(localZip, expectedSha256 = null, sendSysEx = sendSysEx)
                } else {
                    downloadAndInstallExpansionPack(sendSysEx = sendSysEx)
                }
            }
            res.onFailure { err ->
                _state.value = PackInstallState.Error(err.message ?: "Expansion install failed")
            }
            onComplete?.invoke(res)
        }
    }

    /**
     * Mounts an original desktop Surge XT `resources/data` directory (or `resources/` parent)
     * in place, indexing `wavetables/` + `wavetables_3rdparty/` into [WavetableResolver] and
     * `patches_factory/` + `patches_3rdparty/` `.fxp` files into [PresetCatalog].
     */
    fun mountOriginalSurgeDataDir(dir: File): SurgeMountResult = synchronized(installLock) {
        require(dir.exists() && dir.isDirectory) { "Surge XT folder does not exist: ${dir.absolutePath}" }
        val dataRoot = resolveSurgeDataRoot(dir)
        _state.value = PackInstallState.Mounting(0, dataRoot.absolutePath)

        val wtDirs = listOfNotNull(
            File(dataRoot, "wavetables").takeIf { it.isDirectory },
            File(dataRoot, "wavetables_3rdparty").takeIf { it.isDirectory },
        )
        var wtAdded = 0
        if (wtDirs.isNotEmpty()) {
            for (wd in wtDirs) {
                wtAdded += catalog.wavetableResolver.indexDirectory(wd, validateHeaders = false)
            }
        } else {
            wtAdded += catalog.wavetableResolver.indexDirectory(dataRoot, validateHeaders = false)
        }

        val patchDirs = listOfNotNull(
            File(dataRoot, "patches_factory").takeIf { it.isDirectory },
            File(dataRoot, "patches_3rdparty").takeIf { it.isDirectory },
        ).ifEmpty { listOf(dataRoot) }

        val entries = ArrayList<SurgeLocalFxpEntry>(1024)
        for (pd in patchDirs) {
            collectFxpFiles(dataRoot, pd, entries)
        }
        val fxpCount = catalog.indexMountedSurgeFxpFiles(entries, replaceExisting = true)
        mountedSurgePath = dataRoot.absolutePath
        prefs?.edit()?.putString(KEY_MOUNTED_SURGE_PATH, mountedSurgePath)?.apply()
        val res = SurgeMountResult(mountedSurgePath, fxpCount, wtAdded)
        _state.value = PackInstallState.Done(
            InstallSummary(
                packKind = "surge_mount",
                filesExtracted = 0,
                presetsLoaded = fxpCount,
                wavetablesIndexed = wtAdded,
                sha256 = "",
            )
        )
        res
    }

    /**
     * Mounts an original Surge XT `resources/data` SAF document tree picked via
     * `ACTION_OPEN_DOCUMENT_TREE` in place without copying gigabytes of wavetables/patches.
     */
    fun mountOriginalSurgeDataSafTree(ctx: Context, treeUri: Uri): SurgeMountResult = synchronized(installLock) {
        val cr = ctx.contentResolver
        val treeRootId = DocumentsContract.getTreeDocumentId(treeUri)
        _state.value = PackInstallState.Mounting(0, treeUri.toString())
        val collected = ArrayList<VirtualSurgeFile>(2048)
        traverseSafTree(cr, treeUri, treeRootId, "", collected)
        val result = mountOriginalSurgeDataVirtualEntries(collected, label = treeUri.toString())
        prefs?.edit()?.putString(KEY_MOUNTED_SURGE_PATH, treeUri.toString())?.apply()
        result
    }

    /**
     * Pure-JVM mount helper taking relative paths + lazy byte loaders (used by both SAF mounting
     * and JVM unit tests for Surge XT `resources/data` directory trees).
     */
    fun mountOriginalSurgeDataVirtualEntries(
        entries: List<VirtualSurgeFile>,
        label: String = "mounted_surge_data",
    ): SurgeMountResult = synchronized(installLock) {
        val normalized = entries.map { e ->
            val p = e.relativePath.replace('\\', '/').trimStart('/')
            val stripped = if (p.startsWith("data/", ignoreCase = true) &&
                (p.contains("/patches_", ignoreCase = true) || p.contains("/wavetables", ignoreCase = true))
            ) {
                p.substringAfter('/')
            } else {
                p
            }
            stripped to e.byteLoader
        }

        val wtMap = LinkedHashMap<String, () -> ByteArray?>()
        val fxpList = ArrayList<SurgeLocalFxpEntry>()
        for ((rel, loader) in normalized) {
            val lower = rel.lowercase()
            if ((lower.startsWith("wavetables/") || lower.startsWith("wavetables_3rdparty/") || !lower.contains("patches_")) &&
                (lower.endsWith(".wt") || lower.endsWith(".wav"))
            ) {
                wtMap[rel] = loader
            } else if (lower.endsWith(".fxp")) {
                val folderHint = rel.substringBeforeLast('/', "")
                    .removePrefix("patches_factory/")
                    .removePrefix("patches_3rdparty/")
                fxpList.add(SurgeLocalFxpEntry(rel, folderHint, loader))
            }
        }

        val wtAdded = catalog.wavetableResolver.indexLazyEntries(wtMap, validateImmediately = false)
        val fxpCount = catalog.indexMountedSurgeFxpFiles(fxpList, replaceExisting = true)
        mountedSurgePath = label
        SurgeMountResult(rootPath = label, fxpCount = fxpCount, wavetableCount = wtAdded)
    }

    fun unmountOriginalSurgeData() {
        catalog.clearMountedSurgeLocal()
        mountedSurgePath = ""
        prefs?.edit()?.remove(KEY_MOUNTED_SURGE_PATH)?.apply()
    }

    // ---- Internal Helpers --------------------------------------------------------------------

    private fun installExpansionZipFileLocked(
        zipFile: File,
        sha: String,
        sendSysEx: ((ByteArray) -> Boolean)?,
    ): InstallSummary {
        val extracted = extractZipToDir(zipFile, internalRoot, requireValidPack = true)
        writeStamp(STAMP_FULL_INTERNAL, sha)

        val rf = remoteFolderProvider()
        var syncedRemote = false
        if (rf != null) {
            if (syncDirectoryToRemoteFolder(internalRoot, rf)) {
                writeStamp(STAMP_FULL_REMOTE, "${sha}@${rf.location}")
                onRemoteFolderChanged()
                syncedRemote = true
            }
        }

        refreshCatalogFromDisk(rf)
        val rescanSent = sendSysEx?.invoke(PresetCatalog.buildFs1RescanSysEx()) == true
        val summary = InstallSummary(
            packKind = "full_expansion",
            filesExtracted = extracted,
            presetsLoaded = catalog.presets.value.size,
            wavetablesIndexed = catalog.wavetableResolver.size,
            sha256 = sha,
            skippedAlreadyInstalled = false,
            syncedToRemoteFolder = syncedRemote,
            coreRescanSent = rescanSent,
        )
        _state.value = PackInstallState.Done(summary)
        return summary
    }

    private fun loadAssetCatalogsIfMissing() {
        val opener = assetOpener ?: return
        runCatching {
            opener(PresetCatalog.ASSET_FACTORY_CATALOG)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()?.let { catalog.loadFactoryCatalogJson(it) }
        val hasSurge = catalog.presets.value.any {
            it.source == PresetSource.SURGE_BASE || it.source == PresetSource.SURGE_FULL
        }
        if (!hasSurge) {
            runCatching {
                opener(PresetCatalog.ASSET_SURGE_CATALOG)?.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()?.let { catalog.loadSurgeCatalogJson(it, isFullExpansion = false) }
        }
    }

    private fun refreshCatalogFromDisk(rf: RemoteFolder?) {
        val bundledFactory = runCatching {
            assetOpener?.invoke(PresetCatalog.ASSET_FACTORY_CATALOG)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()
        val factoryFile = File(internalRoot, "factory_catalog.json")
        if (bundledFactory != null) {
            runCatching { factoryFile.writeText(bundledFactory, Charsets.UTF_8) }
            runCatching { catalog.loadFactoryCatalogJson(bundledFactory) }
        } else if (factoryFile.isFile) {
            runCatching { catalog.loadFactoryCatalogJson(factoryFile.readText(Charsets.UTF_8)) }
        }
        val fullCatalog = File(internalRoot, "surge_full_catalog.json")
        val baseCatalog = File(internalRoot, "surge_catalog.json")
        if (fullCatalog.isFile) {
            runCatching { catalog.loadSurgeCatalogJson(fullCatalog.readText(Charsets.UTF_8), isFullExpansion = true) }
        } else if (baseCatalog.isFile) {
            runCatching { catalog.loadSurgeCatalogJson(baseCatalog.readText(Charsets.UTF_8), isFullExpansion = false) }
        }

        val wtDir = File(internalRoot, "wavetables")
        if (wtDir.isDirectory) {
            catalog.indexWavetableDirectory(wtDir, validateHeaders = false)
        }
        val presetsDir = File(internalRoot, "presets")
        if (presetsDir.isDirectory) {
            catalog.scanPresetDirectory(presetsDir, source = PresetSource.USER, replaceExistingUser = true)
        }
        if (rf != null) {
            runCatching { catalog.scanRemoteFolderPresets(rf, "$REMOTE_FOLDER_DATA_SUBDIR/presets", replaceExistingUser = false) }
        }
    }

    private fun extractZipToDir(
        zipFile: File,
        destDir: File,
        requireValidPack: Boolean = false,
    ): Int {
        destDir.mkdirs()
        val destCanonical = destDir.canonicalFile
        var totalEntries = 0
        var hasPackMarker = false

        ZipFile(zipFile).use { zf ->
            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                if (!e.isDirectory) {
                    totalEntries++
                    val n = e.name.lowercase()
                    if (n.endsWith(".u2p") || n.endsWith(".u1p") || n.endsWith("surge_full_catalog.json") || n.endsWith("surge_catalog.json")) {
                        hasPackMarker = true
                    }
                }
            }
        }
        if (requireValidPack && !hasPackMarker) {
            throw IOException("ZIP does not appear to be a FrankenLucca Surge pack")
        }

        var done = 0
        val buf = ByteArray(32768)
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                if (cancelFlag.get()) throw IOException("Cancelled")
                val rel = entry.name.replace('\\', '/').trimStart('/')
                if (rel.isNotEmpty() && !rel.startsWith("__MACOSX/")) {
                    val outFile = File(destCanonical, rel)
                    val outCanonical = outFile.canonicalFile
                    if (!isUnder(outCanonical, destCanonical)) {
                        throw IOException("Blocked unsafe ZIP entry path: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outCanonical.mkdirs()
                    } else {
                        outCanonical.parentFile?.mkdirs()
                        FileOutputStream(outCanonical).use { fos ->
                            while (true) {
                                val n = zis.read(buf)
                                if (n < 0) break
                                if (n > 0) fos.write(buf, 0, n)
                            }
                        }
                        done++
                        if (done == 1 || done % 25 == 0 || done == totalEntries) {
                            _state.value = PackInstallState.Extracting(done, maxOf(done, totalEntries), rel)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return done
    }

    private fun syncDirectoryToRemoteFolder(srcDir: File, rf: RemoteFolder): Boolean {
        if (!srcDir.isDirectory) return false
        val subDirs = listOf("presets", "wavetables", "tunings", "text")
        for (sub in subDirs) {
            rf.mkdir("$REMOTE_FOLDER_DATA_SUBDIR/$sub")
        }
        var ok = true
        val stack = ArrayDeque<File>()
        stack.addLast(srcDir)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.name.startsWith(".")) continue
                val rel = srcDir.toPath().relativize(child.toPath()).toString().replace('\\', '/')
                val rfRel = "$REMOTE_FOLDER_DATA_SUBDIR/$rel"
                if (child.isDirectory) {
                    rf.mkdir(rfRel)
                    stack.addLast(child)
                } else if (child.isFile) {
                    val bytes = runCatching { child.readBytes() }.getOrNull() ?: continue
                    val written = rf.write(rfRel, -1L, ByteBuffer.wrap(bytes), bytes.size)
                    if (written < 0) ok = false
                }
            }
        }
        return ok
    }

    private fun remoteHasBasePack(rf: RemoteFolder): Boolean {
        val st = LongArray(3)
        return rf.stat("$REMOTE_FOLDER_DATA_SUBDIR/surge_catalog.json", st) == 0 && st[0] > 0L
    }

    private fun copyStreamWithSha256(
        input: InputStream,
        destFile: File,
        totalHint: Long?,
    ): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(65536)
        var total = 0L
        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).use { out ->
            while (true) {
                if (cancelFlag.get()) throw IOException("Cancelled")
                val n = input.read(buf)
                if (n < 0) break
                if (n > 0) {
                    out.write(buf, 0, n)
                    md.update(buf, 0, n)
                    total += n
                    if (totalHint != null && totalHint > 0L) {
                        _state.value = PackInstallState.Downloading(total, totalHint)
                    }
                }
            }
            out.flush()
        }
        return md.digest().toHexLower()
    }

    private fun resolveSurgeDataRoot(dir: File): File {
        val nestedData = File(dir, "data")
        if (nestedData.isDirectory &&
            (File(nestedData, "patches_factory").isDirectory || File(nestedData, "wavetables").isDirectory)
        ) {
            return nestedData
        }
        return dir
    }

    private fun collectFxpFiles(
        dataRoot: File,
        curDir: File,
        out: MutableList<SurgeLocalFxpEntry>,
    ) {
        val children = curDir.listFiles()?.sortedBy { it.name.lowercase() } ?: return
        for (child in children) {
            if (child.name.startsWith(".")) continue
            if (child.isDirectory) {
                collectFxpFiles(dataRoot, child, out)
            } else if (child.isFile && child.name.endsWith(".fxp", ignoreCase = true)) {
                val rel = dataRoot.toPath().relativize(child.toPath()).toString().replace('\\', '/')
                val folderHint = rel.substringBeforeLast('/', "")
                    .removePrefix("patches_factory/")
                    .removePrefix("patches_3rdparty/")
                out.add(
                    SurgeLocalFxpEntry(
                        relativePath = rel,
                        folderHint = folderHint,
                        byteLoader = { runCatching { child.readBytes() }.getOrNull() },
                    )
                )
            }
        }
    }

    private fun traverseSafTree(
        cr: ContentResolver,
        treeUri: Uri,
        docId: String,
        prefix: String,
        out: MutableList<VirtualSurgeFile>,
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val rows = ArrayList<Triple<String, String, Boolean>>()
        cr.query(
            childrenUri,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                if (name.startsWith(".")) continue
                rows.add(Triple(id, name, mime == Document.MIME_TYPE_DIR))
            }
        }
        for ((id, name, isDir) in rows) {
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            if (isDir) {
                traverseSafTree(cr, treeUri, id, rel, out)
            } else {
                val lower = name.lowercase()
                if (lower.endsWith(".fxp") || lower.endsWith(".wt") || lower.endsWith(".wav")) {
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    out.add(
                        VirtualSurgeFile(
                            relativePath = rel,
                            byteLoader = {
                                runCatching {
                                    cr.openInputStream(fileUri)?.use { it.readBytes() }
                                }.getOrNull()
                            },
                        )
                    )
                }
            }
        }
    }

    private fun readStamp(name: String): String {
        val fileVal = runCatching {
            val f = File(internalRoot, name)
            if (f.isFile) f.readText(Charsets.UTF_8).trim() else ""
        }.getOrDefault("")
        if (fileVal.isNotEmpty()) return fileVal
        return prefs?.getString("pack_stamp_$name", "").orEmpty()
    }

    private fun writeStamp(name: String, value: String) {
        runCatching {
            internalRoot.mkdirs()
            File(internalRoot, name).writeText(value, Charsets.UTF_8)
        }
        prefs?.edit()?.putString("pack_stamp_$name", value)?.apply()
    }

    private fun isUnder(target: File, base: File): Boolean =
        target == base || target.path.startsWith(base.path + File.separator)

    private fun isReadableZipFile(file: File): Boolean {
        if (!file.isFile || !file.canRead() || file.length() < 22L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val hdr = ByteArray(2)
                fis.read(hdr) == 2 && hdr[0] == 'P'.code.toByte() && hdr[1] == 'K'.code.toByte()
            }
        }.getOrDefault(false)
    }

    companion object {
        const val PRIMARY_BASE_PACK_ASSET_PATH = "packs/frankenlucca-surge_data_pack.zip"
        const val BASE_PACK_ASSET_PATH = "packs/felucca_unleashed-surge_data_pack.zip"
        const val PRIMARY_FULL_EXPANSION_FILENAME = "frankenlucca-surge_full_expansion_pack.zip"
        const val FULL_EXPANSION_FILENAME = "felucca_unleashed-surge_full_expansion_pack.zip"
        val BASE_PACK_ASSET_CANDIDATES = listOf(PRIMARY_BASE_PACK_ASSET_PATH, BASE_PACK_ASSET_PATH)
        val FULL_EXPANSION_CANDIDATES = listOf(PRIMARY_FULL_EXPANSION_FILENAME, FULL_EXPANSION_FILENAME)
        const val FULL_EXPANSION_EXPECTED_BYTES = 30_448_371L
        const val FULL_EXPANSION_EXPECTED_SHA256 = "0c2ff3c0ee147046ee5dc677fbc9c75c60616ff6b4ee6b361b341e8b5a5e2897"
        const val FULL_EXPANSION_RELEASE_URL =
            "https://github.com/cibernakaq/FrankenLucca/releases/download/v2.50/felucca_unleashed-surge_full_expansion_pack.zip"
        const val REMOTE_FOLDER_DATA_SUBDIR = "data/felucca_unleashed"

        private const val STAMP_BASE_INTERNAL = ".base_pack_sha256"
        private const val STAMP_BASE_REMOTE = ".base_pack_remote"
        private const val STAMP_FULL_INTERNAL = ".full_pack_sha256"
        private const val STAMP_FULL_REMOTE = ".full_pack_remote"
        private const val KEY_MOUNTED_SURGE_PATH = "surge_mounted_data_path"

        fun android(ctx: Context, catalog: PresetCatalog): BundledDataPackInstaller {
            val appCtx = ctx.applicationContext
            val prefs = appCtx.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
            val internalRoot = File(appCtx.filesDir, "frankenlucca_data")
            return BundledDataPackInstaller(
                internalRoot = internalRoot,
                catalog = catalog,
                prefs = prefs,
                assetOpener = { path -> runCatching { appCtx.assets.open(path) }.getOrNull() },
            )
        }
    }
}

private fun ByteArray.toHexLower(): String {
    val hex = CharArray(size * 2)
    val digits = "0123456789abcdef"
    for (i in indices) {
        val v = this[i].toInt() and 0xFF
        hex[i * 2] = digits[v ushr 4]
        hex[i * 2 + 1] = digits[v and 0x0F]
    }
    return String(hex)
}
