// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// External .rfm1 firmware cartridges were retired in FrankenLucca Studio 2.0.0; this keeps the shared JVM
// model/metadata interface compiling cleanly while refusing .rfm1 imports without native wasm3 cartridge JNI.
package com.quixotic7.remotefm1.firmware

import java.io.File
import java.security.MessageDigest

/** Firmware metadata shape for catalog/data/transfer helpers. */
data class Rfm1Info(
    val id: String, val name: String, val version: String, val family: String, val license: String,
    val sha256: String, val abi: Int, val flashSize: Int, val memoryBytes: Int, val fileSize: Long, val loadUs: Long,
    val isVirtual: Boolean = false, val usesFolder: Boolean = false, val folders: String = "",
)

/** Checker interface kept for JVM unit tests; Android runtime uses the native ARM64 core only. */
interface Rfm1Checker {
    fun check(path: String): Result<Rfm1Info>
    fun text(path: String, what: String): String
}

class Rfm1Refused(reason: String) : Exception(reason)

object Rfm1Native : Rfm1Checker {
    private const val RETIRED_MSG =
        "External .rfm1 cartridges are retired in FrankenLucca Studio 2.0.0 (native ARM64 core only)."

    override fun check(path: String): Result<Rfm1Info> = Result.failure(Rfm1Refused(RETIRED_MSG))

    fun setMemoryBudget(@Suppress("UNUSED_PARAMETER") bytes: Long) {}

    override fun text(path: String, what: String): String = ""

    fun sha256(path: String): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        File(path).inputStream().use { input ->
            val buf = ByteArray(16384)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")
}
