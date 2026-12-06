// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.firmware

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest

/**
 * Shared androidTest helper for copying bundled `.rfm1` firmware assets into cache with
 * dynamic asset byte-size verification (no hardcoded asset sizes).
 */
object FirmwareTestFiles {
    const val FRANKENLUCCA_ID = "frankenlucca_unleashed"
    const val FRANKENLUCCA_NAME = "FrankenLucca Unleashed"
    const val FRANKENLUCCA_VERSION = "0.80"
    const val FRANKENLUCCA_FILE = "frankenlucca_unleashed-0.80.rfm1"
    const val FRANKENLUCCA_ASSET = "firmware/$FRANKENLUCCA_FILE"
    const val LABELS_CORE_ASSET = "firmware/labels_core.rfm1"
    const val LABELS_CORE_FILE = "labels_core.rfm1"

    private val expectedSizes = HashMap<String, Long>()
    private val expectedSha256s = HashMap<String, String>()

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
    fun assetSha256(assetPath: String): String {
        expectedSha256s[assetPath]?.let { return it }
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        InstrumentationRegistry.getInstrumentation().context.assets.open(assetPath).use { input ->
            val buf = ByteArray(16384)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
                total += n
            }
        }
        check(total > 0L) { "Asset $assetPath is empty" }
        expectedSizes.putIfAbsent(assetPath, total)
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        expectedSha256s[assetPath] = hex
        return hex
    }

    @Suppress("UNUSED_PARAMETER")
    fun frankenluccaSha256(ctx: Context): String = assetSha256(FRANKENLUCCA_ASSET)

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
