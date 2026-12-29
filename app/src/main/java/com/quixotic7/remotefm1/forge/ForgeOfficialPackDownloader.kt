// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Direct 1-tap GitHub Release downloader for the 3 official open-source NPU Studio Forge v2
// companion packs (P4 MOSAIC 16D, P5 Micro-Rectified-Flow, P6 Micro-Singing EN/ES).
// Reuses HttpPackDownloadTransport (HTTPS-only, redirects, cancel, streaming SHA-256).
package com.quixotic7.remotefm1.forge

import android.content.Context
import com.quixotic7.remotefm1.data.WorkspaceStorage
import com.quixotic7.remotefm1.preset.HttpPackDownloadTransport
import com.quixotic7.remotefm1.preset.PackDownloadTransport
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

data class OfficialAiPackSpec(
    val id: String,
    val title: String,
    val fileName: String,
    val targetSubdir: String,
    val licenseSpdx: String,
    val estimatedBytes: Long,
    val kindLabel: String,
) {
    val latestUrl: String
        get() = "https://github.com/cibernakaq/FrankenLucca/releases/latest/download/$fileName"
    val pinnedUrl: String
        get() = "https://github.com/cibernakaq/FrankenLucca/releases/download/v5.55/$fileName"
}

object ForgeOfficialPackDownloader {
    val OFFICIAL_PACKS: List<OfficialAiPackSpec> = listOf(
        OfficialAiPackSpec(
            id = "mosaic_embed",
            title = "P4 MOSAIC 16D Embedder",
            fileName = "frankenlucca-ai_pack-p4_mosaic_embed.zip",
            targetSubdir = "mosaic_embed",
            licenseSpdx = "Apache-2.0",
            estimatedBytes = 25_000L,
            kindLabel = "P4",
        ),
        OfficialAiPackSpec(
            id = "forge-oneshot-microflow-v1",
            title = "P5 Micro-Flow One-Shot",
            fileName = "frankenlucca-ai_pack-p5_oneshot_flow.zip",
            targetSubdir = "forge-oneshot-microflow-v1",
            licenseSpdx = "MIT",
            estimatedBytes = 135_000L,
            kindLabel = "P5",
        ),
        OfficialAiPackSpec(
            id = "forge-singing-microdiff-v1",
            title = "P6 Micro-Singing EN/ES",
            fileName = "frankenlucca-ai_pack-p6_singing_en_es.zip",
            targetSubdir = "forge-singing-microdiff-v1",
            licenseSpdx = "Apache-2.0",
            estimatedBytes = 300_000L,
            kindLabel = "P6",
        ),
        OfficialAiPackSpec(
            id = "symbolic-groove-v2",
            title = "P7 Symbolic Groove AI",
            fileName = "frankenlucca-ai_pack-p7_symbolic_groove.zip",
            targetSubdir = "symbolic-groove-v2",
            licenseSpdx = "Apache-2.0",
            estimatedBytes = 8_500L,
            kindLabel = "P7",
        ),
    )

    fun specForId(id: String): OfficialAiPackSpec? = OFFICIAL_PACKS.firstOrNull { it.id == id }

    fun isInstalled(ctx: Context, spec: OfficialAiPackSpec): Boolean {
        val dir = File(WorkspaceStorage.defaultRoot(ctx), "data/ai_models/${spec.targetSubdir}")
        return File(dir, "manifest.json").isFile
    }

    /** Download, verify `TFL3` magic inside zip, extract safely into `data/ai_models/<targetSubdir>/`. */
    fun downloadAndInstall(
        aiModelsRoot: File,
        spec: OfficialAiPackSpec,
        transport: PackDownloadTransport = HttpPackDownloadTransport(),
        onProgress: (Float, String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): File {
        aiModelsRoot.mkdirs()
        val tmpZip = File(aiModelsRoot, "${spec.fileName}.download")
        var lastErr: Throwable? = null
        try {
            var downloaded = false
            for (url in listOf(spec.latestUrl, spec.pinnedUrl)) {
                if (isCancelled()) throw InterruptedException("Download cancelled")
                val res = runCatching {
                    onProgress(0.05f, "Downloading ${spec.title}...")
                    transport.download(
                        url = url,
                        destFile = tmpZip,
                        expectedBytes = spec.estimatedBytes,
                        onProgress = { got, tot ->
                            val frac = if (tot > 0L) (got.toFloat() / tot.toFloat()).coerceIn(0f, 1f) else 0.5f
                            onProgress(0.05f + frac * 0.75f, "Downloading ${spec.kindLabel}: ${(frac * 100).toInt()}%")
                        },
                        isCancelled = isCancelled,
                    )
                }
                if (res.isSuccess) {
                    downloaded = true
                    break
                }
                lastErr = res.exceptionOrNull()
            }
            if (!downloaded) throw IllegalStateException("Failed to download ${spec.fileName}", lastErr)

            onProgress(0.85f, "Extracting & verifying ${spec.kindLabel}...")
            val outDir = File(aiModelsRoot, spec.targetSubdir)
            extractSafeZip(tmpZip, outDir)
            val manifestFile = File(outDir, "manifest.json")
            require(manifestFile.isFile) { "Downloaded archive missing manifest.json" }
            val manifest = ForgeModelManifest.parseJson(manifestFile.readText(Charsets.UTF_8))
            for (mf in manifest.files) {
                val target = File(outDir, ForgeModelManifest.validateRelativePath(mf.path))
                require(ForgeModelManifest.verifyTfl3File(target)) { "Invalid TFL3 header in ${mf.path}" }
            }
            onProgress(1f, "Installed ${spec.title} (${spec.licenseSpdx})")
            return outDir
        } finally {
            runCatching { tmpZip.delete() }
        }
    }

    internal fun extractSafeZip(zipFile: File, destDir: File) {
        destDir.mkdirs()
        val destCanonical = destDir.canonicalPath + File.separator
        ZipFile(zipFile).use { zf ->
            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                val rel = ForgeModelManifest.validateRelativePath(e.name.trimEnd('/'))
                if (e.isDirectory) {
                    File(destDir, rel).mkdirs()
                    continue
                }
                val out = File(destDir, rel)
                require(out.canonicalPath.startsWith(destCanonical)) { "Zip Slip rejected: ${e.name}" }
                out.parentFile?.mkdirs()
                zf.getInputStream(e).use { inp ->
                    FileOutputStream(out).use { fos ->
                        inp.copyTo(fos)
                    }
                }
            }
        }
    }
}
