// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Offline NPU Studio Forge — Streaming SAF model pack importer (64 KiB chunks, zero heap bloat).
package com.quixotic7.remotefm1.forge

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.quixotic7.remotefm1.data.WorkspaceStorage
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class InstalledForgePack(
    val manifest: ForgeModelManifest,
    val directory: File,
    val licenseAccepted: Boolean,
)

object ForgeModelPackImporter {
    private const val STREAM_BUF_BYTES = 64 * 1024
    private const val PREFS = "rfm.forge"
    private const val KEY_ACCEPTED_PREFIX = "lic_ok_"

    fun isLicenseAccepted(ctx: Context, packId: String): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACCEPTED_PREFIX + packId, false)

    fun acceptLicense(ctx: Context, packId: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ACCEPTED_PREFIX + packId, true).apply()
    }

    fun scanInstalledPacks(ctx: Context, root: File = WorkspaceStorage.defaultRoot(ctx)): List<InstalledForgePack> {
        val out = ArrayList<InstalledForgePack>()
        for (base in WorkspaceStorage.forgeModelSearchDirs(root)) {
            if (!base.isDirectory) continue
            base.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.forEach { dir ->
                val mf = File(dir, "manifest.json")
                if (mf.isFile && mf.canRead()) {
                    runCatching {
                        val manifest = ForgeModelManifest.parseJson(mf.readText(Charsets.UTF_8))
                        val allPresent = manifest.files.all { File(dir, it.path).isFile }
                        if (allPresent) {
                            out.add(InstalledForgePack(manifest, dir, isLicenseAccepted(ctx, manifest.packId)))
                        }
                    }
                }
            }
        }
        return out
    }

    /** Copies a .zip SAF document into `data/ai_models/<packId>/` using 64 KiB streaming chunks. */
    fun importZipFromUri(
        ctx: Context,
        zipUri: Uri,
        root: File = WorkspaceStorage.defaultRoot(ctx),
        onProgress: (String) -> Unit = {},
    ): InstalledForgePack {
        val stageDir = File(root, "data/ai_models/.staging_${System.currentTimeMillis()}")
        stageDir.mkdirs()
        try {
            val buf = ByteArray(STREAM_BUF_BYTES)
            ctx.contentResolver.openInputStream(zipUri)?.use { raw ->
                ZipInputStream(raw).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) { zis.closeEntry(); continue }
                        val safeName = ForgeModelManifest.validateRelativePath(entry.name.replace('\\', '/'))
                        val outFile = File(stageDir, safeName)
                        outFile.parentFile?.mkdirs()
                        onProgress("Extracting $safeName")
                        streamCopy(zis, outFile, buf)
                        zis.closeEntry()
                    }
                }
            } ?: error("Cannot open selected model pack zip")

            return finalizeStagedPack(ctx, stageDir, root)
        } catch (t: Throwable) {
            stageDir.deleteRecursively()
            throw t
        }
    }

    /** Copies a SAF OpenDocumentTree folder into `data/ai_models/<packId>/` in 64 KiB chunks. */
    fun importTreeFromUri(
        ctx: Context,
        treeUri: Uri,
        root: File = WorkspaceStorage.defaultRoot(ctx),
        onProgress: (String) -> Unit = {},
    ): InstalledForgePack {
        val stageDir = File(root, "data/ai_models/.staging_${System.currentTimeMillis()}")
        stageDir.mkdirs()
        try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
            val buf = ByteArray(STREAM_BUF_BYTES)
            ctx.contentResolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val safeName = ForgeModelManifest.validateRelativePath(name)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    onProgress("Copying $safeName")
                    ctx.contentResolver.openInputStream(docUri)?.use { ins ->
                        streamCopy(ins, File(stageDir, safeName), buf)
                    }
                }
            } ?: error("Cannot enumerate selected model folder")
            return finalizeStagedPack(ctx, stageDir, root)
        } catch (t: Throwable) {
            stageDir.deleteRecursively()
            throw t
        }
    }

    private fun finalizeStagedPack(ctx: Context, stageDir: File, root: File): InstalledForgePack {
        val mf = File(stageDir, "manifest.json")
        require(mf.isFile) { "Pack missing manifest.json" }
        val manifest = ForgeModelManifest.parseJson(mf.readText(Charsets.UTF_8))
        for (f in manifest.files) {
            val fp = File(stageDir, f.path)
            require(fp.isFile) { "Pack missing file: ${f.path}" }
            require(ForgeModelManifest.verifyTfl3File(fp)) { "Invalid TFL3 model header: ${f.path}" }
        }
        val dst = File(root, "data/ai_models/${manifest.packId}")
        if (dst.exists()) dst.deleteRecursively()
        dst.parentFile?.mkdirs()
        if (!stageDir.renameTo(dst)) {
            stageDir.copyRecursively(dst, overwrite = true)
            stageDir.deleteRecursively()
        }
        return InstalledForgePack(manifest, dst, isLicenseAccepted(ctx, manifest.packId))
    }

    private fun streamCopy(input: InputStream, dst: File, buf: ByteArray) {
        dst.parentFile?.mkdirs()
        FileOutputStream(dst).use { out ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            out.fd.sync()
        }
    }
}
