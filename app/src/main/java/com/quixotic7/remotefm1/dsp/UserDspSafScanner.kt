// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Recursive Android SAF + Local/Shared User DSP `.wasm` + `.json` sidecar scanner.
package com.quixotic7.remotefm1.dsp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.quixotic7.remotefm1.data.DataFolder
import com.quixotic7.remotefm1.data.WorkspaceMode
import com.quixotic7.remotefm1.data.WorkspaceStorage
import org.json.JSONObject
import java.io.File

/**
 * Discovers pre-compiled `.wasm` DSP modules and paired `.json` sidecars across:
 *   1. Local app `filesDir/dsp/` (`LOCAL`)
 *   2. Dedicated User DSP SAF tree (`Settings` / `Sound Lab > DSP/AI` `MOUNT FOLDER`) and/or `DataFolder` (`SAF`)
 *   3. Shared media folder `/sdcard/Documents/felucca_unleashed/dsp/` (`SHARED_FS`)
 *
 * All SAF traversal executes defensively up to [MAX_SCAN_DEPTH] subfolders with bounded reads.
 */
object UserDspSafScanner {
    private const val PREFS = "rfm.userdsp"
    private const val KEY_TREE_URI = "wasm_tree_uri"
    const val MAX_WASM_BYTES = 8L * 1024L * 1024L
    const val MAX_JSON_BYTES = 512L * 1024L
    const val MAX_SCAN_DEPTH = 2
    private const val MAX_VISITED_DIRS = 48

    enum class WasmSource(val badge: String) {
        CURATED("CURATED"),
        LOCAL("LOCAL"),
        SAF("SAF"),
        SHARED_FS("SHARED"),
    }

    data class ScannedWasmEntry(
        val id: String,
        val fileName: String,
        val displayName: String,
        val source: WasmSource,
        val abiTag: String = "",
        val hasMidi: Boolean = false,
        val ccCount: Int = 0,
        val sizeBytes: Long = 0L,
        val file: File? = null,
        val safUri: Uri? = null,
        val sidecarFile: File? = null,
        val sidecarSafUri: Uri? = null,
        val relativeFolder: String = "",
    )

    data class TelemetrySnapshot(
        val lastUs: Int = 0,
        val maxUs: Int = 0,
        val midiRx: Int = 0,
        val activeVoices: Int = 0,
        val polyVoices: Int = 1,
        val mpeBendRange: Int = 48,
        val trapped: Boolean = false,
        val error: String = "",
        val paramCcs: List<Int> = List(8) { -1 },
    )

    data class ScanResult(
        val entries: List<ScannedWasmEntry>,
        val safFolderLabel: String,
        val safError: String = "",
    )

    fun folderUri(ctx: Context): Uri? {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TREE_URI, null)
            ?: return null
        val u = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val held = ctx.contentResolver.persistedUriPermissions.any {
            it.uri == u && it.isReadPermission
        }
        return if (held) u else null
    }

    fun setFolder(ctx: Context, treeUri: Uri): Boolean {
        val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val ro = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val ok = runCatching { ctx.contentResolver.takePersistableUriPermission(treeUri, rw) }.isSuccess ||
            runCatching { ctx.contentResolver.takePersistableUriPermission(treeUri, ro) }.isSuccess
        if (!ok) return false
        val old = folderUri(ctx)
        if (old != null && old != treeUri) {
            runCatching { ctx.contentResolver.releasePersistableUriPermission(old, rw) }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TREE_URI, treeUri.toString()).apply()
        return true
    }

    fun clearFolder(ctx: Context) {
        val old = folderUri(ctx)
        if (old != null) {
            runCatching {
                ctx.contentResolver.releasePersistableUriPermission(
                    old,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_TREE_URI).apply()
    }

    fun queryTreeLabel(ctx: Context, treeUri: Uri?): String {
        treeUri ?: return ""
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            ctx.contentResolver.query(docUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull() ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "SAF Folder"
    }

    /** Pure Kotlin helper: extracts lowercase `.json` sidecar lookup key for `<stem>.wasm`. */
    fun sidecarJsonFileName(wasmFileName: String): String {
        val dot = wasmFileName.lastIndexOf('.')
        val stem = if (dot > 0) wasmFileName.substring(0, dot) else wasmFileName
        return "${stem.lowercase()}.json"
    }

    /** Pure Kotlin helper: merges & deduplicates entries prioritizing `LOCAL` > `SAF` > `SHARED_FS`. */
    fun mergeAndDeduplicate(vararg lists: List<ScannedWasmEntry>): List<ScannedWasmEntry> {
        val byName = linkedMapOf<String, ScannedWasmEntry>()
        val priority = mapOf(
            WasmSource.CURATED to 0,
            WasmSource.LOCAL to 1,
            WasmSource.SAF to 2,
            WasmSource.SHARED_FS to 3,
        )
        for (list in lists) {
            for (e in list) {
                val key = e.fileName.lowercase()
                val existing = byName[key]
                if (existing == null || (priority[e.source] ?: 99) < (priority[existing.source] ?: 99)) {
                    byName[key] = e
                }
            }
        }
        return byName.values.sortedWith(
            compareBy<ScannedWasmEntry> { priority[it.source] ?: 99 }.thenBy { it.fileName.lowercase() }
        )
    }

    /** Pure Kotlin helper: parses extended `UserDspWasm::statusJson()` telemetry payload cleanly. */
    fun parseStatusTelemetry(json: JSONObject?, fallbackCcs: List<Int> = List(8) { -1 }): TelemetrySnapshot {
        json ?: return TelemetrySnapshot(paramCcs = fallbackCcs)
        val ccArr = json.optJSONArray("param_ccs")
        val ccs = List(8) { i ->
            if (ccArr != null && i < ccArr.length()) ccArr.optInt(i, -1) else fallbackCcs.getOrElse(i) { -1 }
        }
        return TelemetrySnapshot(
            lastUs = json.optInt("last_us", 0).coerceAtLeast(0),
            maxUs = json.optInt("max_us", 0).coerceAtLeast(0),
            midiRx = json.optInt("midi_rx", 0).coerceAtLeast(0),
            activeVoices = json.optInt("active_voices", 0).coerceAtLeast(0),
            polyVoices = json.optInt("poly_voices", 1).coerceIn(1, 32),
            mpeBendRange = json.optInt("mpe_bend_range", 48).coerceIn(2, 48),
            trapped = json.optBoolean("trapped", false),
            error = json.optString("error", ""),
            paramCcs = ccs,
        )
    }

    /** Executes recursive local + SAF + shared scan. Must be called from an IO coroutine/worker thread. */
    fun scanAll(
        ctx: Context,
        filesDir: File,
        sharedDir: File = File(UserDspNative.SHARED_DSP_DIR_PATH),
    ): ScanResult {
        val wsEntries = if (WorkspaceStorage.mode(ctx) == WorkspaceMode.DEFAULT_APP_EXTERNAL) {
            val wsRoot = WorkspaceStorage.defaultRoot(ctx)
            listOf(
                File(wsRoot, "data/dsp") to "data/dsp",
                File(wsRoot, "RemoteFM1/data/${WorkspaceStorage.CORE_FW_ID}/dsp") to "data/dsp",
                File(wsRoot, "RemoteFM1/data/dsp") to "data/dsp",
            ).filter { it.first.isDirectory }.flatMap { (dir, rel) ->
                UserDspNative.listUserWasmFiles(dir.parentFile ?: dir).filter { it.parentFile?.name == "dsp" }.mapNotNull { f ->
                    buildFileEntry(f, WasmSource.LOCAL, relativeFolder = rel)
                }
            }
        } else emptyList()
        val localEntries = UserDspNative.listUserWasmFiles(filesDir).mapNotNull { f ->
            buildFileEntry(f, WasmSource.LOCAL, relativeFolder = "dsp")
        } + wsEntries
        val sharedEntries = UserDspNative.listSharedDspWasmFiles(sharedDir).mapNotNull { f ->
            buildFileEntry(f, WasmSource.SHARED_FS, relativeFolder = "Documents/felucca_unleashed/dsp")
        }

        val dedicatedUri = folderUri(ctx)
        val dataFolderUri = DataFolder.uri(ctx)
        val primarySafUri = dedicatedUri ?: dataFolderUri
        val safLabel = queryTreeLabel(ctx, primarySafUri)
        val safEntries = ArrayList<ScannedWasmEntry>()
        var safErr = ""

        val safRoots = listOfNotNull(dedicatedUri, dataFolderUri?.takeIf { it != dedicatedUri })
        for (treeUri in safRoots) {
            runCatching {
                scanSafTree(ctx, treeUri, safEntries)
            }.onFailure { ex ->
                if (safErr.isEmpty()) safErr = ex.message ?: "SAF read failed"
            }
        }

        val merged = mergeAndDeduplicate(localEntries, safEntries, sharedEntries)
        return ScanResult(entries = merged, safFolderLabel = safLabel, safError = safErr)
    }

    private fun buildFileEntry(f: File, source: WasmSource, relativeFolder: String): ScannedWasmEntry? {
        val len = f.length()
        if (!f.isFile || !f.canRead() || len !in 8L..MAX_WASM_BYTES) return null
        val sidecarFile = f.parentFile?.let { File(it, "${f.nameWithoutExtension}.json") }
            ?.takeIf { it.isFile && it.canRead() && it.length() in 1L..MAX_JSON_BYTES }
        val bytes = runCatching { f.readBytes() }.getOrNull() ?: return null
        val jsonText = sidecarFile?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
        val report = UserDspNative.validateWasmAbi(bytes, jsonText)
        val ccCount = report.meta.params.count { it.cc in 0..127 }
        return ScannedWasmEntry(
            id = "${source.name}:${f.absolutePath}",
            fileName = f.name,
            displayName = report.meta.name.ifBlank { f.nameWithoutExtension },
            source = source,
            abiTag = report.abi?.badge ?: "?",
            hasMidi = report.hasMidi || report.meta.hasMidi,
            ccCount = ccCount,
            sizeBytes = len,
            file = f,
            sidecarFile = sidecarFile,
            relativeFolder = relativeFolder,
        )
    }

    private fun scanSafTree(ctx: Context, treeUri: Uri, out: MutableList<ScannedWasmEntry>) {
        val cr = ctx.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Triple<String, String, Int>>()
        queue.add(Triple(rootDocId, "", 0))
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_VISITED_DIRS) {
            val (dirDocId, relPath, depth) = queue.removeFirst()
            visited++
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
            val wasmDocs = ArrayList<Triple<String, String, Long>>()
            val jsonDocs = HashMap<String, Pair<String, Long>>()

            cr.query(
                childrenUri,
                arrayOf(
                    Document.COLUMN_DOCUMENT_ID,
                    Document.COLUMN_DISPLAY_NAME,
                    Document.COLUMN_MIME_TYPE,
                    Document.COLUMN_SIZE,
                ),
                null,
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val docId = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2) ?: ""
                    val size = if (c.isNull(3)) 0L else c.getLong(3)
                    val isDir = mime == Document.MIME_TYPE_DIR
                    if (isDir) {
                        if (depth < MAX_SCAN_DEPTH && !name.startsWith(".")) {
                            val subRel = if (relPath.isEmpty()) name else "$relPath/$name"
                            queue.add(Triple(docId, subRel, depth + 1))
                        }
                    } else if (name.endsWith(".wasm", ignoreCase = true) && size in 8L..MAX_WASM_BYTES) {
                        wasmDocs.add(Triple(docId, name, size))
                    } else if (name.endsWith(".json", ignoreCase = true) && size in 1L..MAX_JSON_BYTES) {
                        jsonDocs[name.lowercase()] = docId to size
                    }
                }
            }

            for ((docId, name, size) in wasmDocs) {
                val safUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val sidecarId = jsonDocs[sidecarJsonFileName(name)]?.first
                val sidecarUri = sidecarId?.let { DocumentsContract.buildDocumentUriUsingTree(treeUri, it) }
                val bytes = runCatching {
                    cr.openInputStream(safUri)?.use { it.readBytes() }
                }.getOrNull() ?: continue
                if (bytes.size.toLong() > MAX_WASM_BYTES) continue
                val sidecarText = sidecarUri?.let { su ->
                    runCatching {
                        cr.openInputStream(su)?.use {
                            val raw = it.readBytes()
                            if (raw.size.toLong() <= MAX_JSON_BYTES) raw.toString(Charsets.UTF_8) else null
                        }
                    }.getOrNull()
                }
                val report = UserDspNative.validateWasmAbi(bytes, sidecarText)
                if (!report.ok) continue
                val ccCount = report.meta.params.count { it.cc in 0..127 }
                out.add(
                    ScannedWasmEntry(
                        id = "SAF:$docId",
                        fileName = name,
                        displayName = report.meta.name.ifBlank { File(name).nameWithoutExtension },
                        source = WasmSource.SAF,
                        abiTag = report.abi?.badge ?: "WASM",
                        hasMidi = report.hasMidi || report.meta.hasMidi,
                        ccCount = ccCount,
                        sizeBytes = size,
                        safUri = safUri,
                        sidecarSafUri = sidecarUri,
                        relativeFolder = relPath.ifEmpty { "/" },
                    )
                )
            }
        }
    }

    /** Reads `.wasm` bytes and optional sidecar `.json` from either a `File` or SAF `Uri` on an IO thread. */
    fun readWasmAndSidecar(ctx: Context, entry: ScannedWasmEntry): Pair<ByteArray, String?>? {
        val bytes = when {
            entry.file != null -> runCatching { entry.file.readBytes() }.getOrNull()
            entry.safUri != null -> runCatching {
                ctx.contentResolver.openInputStream(entry.safUri)?.use { it.readBytes() }
            }.getOrNull()
            else -> null
        } ?: return null

        val jsonText = when {
            entry.sidecarFile != null -> runCatching { entry.sidecarFile.readText(Charsets.UTF_8) }.getOrNull()
            entry.sidecarSafUri != null -> runCatching {
                ctx.contentResolver.openInputStream(entry.sidecarSafUri)?.use {
                    val raw = it.readBytes()
                    if (raw.size.toLong() <= MAX_JSON_BYTES) raw.toString(Charsets.UTF_8) else null
                }
            }.getOrNull()
            else -> null
        }
        return bytes to jsonText
    }
}
