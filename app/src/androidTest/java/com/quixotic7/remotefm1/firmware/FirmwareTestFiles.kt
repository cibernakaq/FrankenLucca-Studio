// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.firmware

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/**
 * Shared androidTest helper for copying bundled `.rfm1` firmware assets into cache with
 * dynamic asset byte-size verification (no hardcoded asset sizes).
 */
object FirmwareTestFiles {
    const val FRANKENLUCCA_ID = "frankenlucca_unleashed"
    const val FRANKENLUCCA_NAME = "FrankenLucca Unleashed"
    const val FRANKENLUCCA_VERSION = "0.70"
    const val FRANKENLUCCA_FILE = "frankenlucca_unleashed-0.70.rfm1"
    const val FRANKENLUCCA_ASSET = "firmware/$FRANKENLUCCA_FILE"
    const val LABELS_CORE_ASSET = "firmware/labels_core.rfm1"
    const val LABELS_CORE_FILE = "labels_core.rfm1"

    private val expectedSizes = HashMap<String, Long>()

    @Synchronized
    fun assetSize(assetPath: String): Long {
        expectedSizes[assetPath]?.let { return it }
        val total = InstrumentationRegistry.getInstrumentation().context.assets.open(assetPath).use { input ->
            val buf = ByteArray(16384)
            var sum = 0L
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                sum += n
            }
            sum
        }
        check(total > 0L) { "Asset $assetPath is empty" }
        expectedSizes[assetPath] = total
        return total
    }

    @Synchronized
    fun copyAsset(ctx: Context, assetPath: String, outFile: File): File {
        val want = assetSize(assetPath)
        if (!outFile.isFile || outFile.length() != want) {
            outFile.parentFile?.mkdirs()
            val tmp = File(outFile.parentFile, "${outFile.name}.tmp.${System.nanoTime()}")
            val copied = InstrumentationRegistry.getInstrumentation().context.assets.open(assetPath).use { input ->
                tmp.outputStream().use { out -> input.copyTo(out) }
            }
            check(copied == want) { "Asset $assetPath copy size mismatch: $copied != $want" }
            if (outFile.exists()) outFile.delete()
            if (!tmp.renameTo(outFile)) {
                tmp.copyTo(outFile, overwrite = true)
                tmp.delete()
            }
        }
        return outFile
    }

    fun frankenlucca(ctx: Context, fileName: String = FRANKENLUCCA_FILE): File =
        copyAsset(ctx, FRANKENLUCCA_ASSET, File(ctx.cacheDir, fileName))

    fun labelsCore(ctx: Context, fileName: String = LABELS_CORE_FILE): File =
        copyAsset(ctx, LABELS_CORE_ASSET, File(ctx.cacheDir, fileName))
}
