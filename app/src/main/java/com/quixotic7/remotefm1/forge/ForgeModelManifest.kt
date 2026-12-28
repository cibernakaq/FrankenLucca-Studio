// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Offline NPU Studio Forge — User-supplied model pack manifest v1 & validator.
package com.quixotic7.remotefm1.forge

import java.io.File
import java.io.RandomAccessFile

enum class ForgeModelKind(val raw: String) {
    P5_ONESHOT("P5_ONESHOT"),
    P6_SINGING("P6_SINGING");

    companion object {
        fun parse(raw: String): ForgeModelKind = when (raw.trim().uppercase()) {
            "P5_ONESHOT", "P5", "ONESHOT" -> P5_ONESHOT
            "P6_SINGING", "P6", "SINGING" -> P6_SINGING
            else -> throw IllegalArgumentException("Unsupported Forge model kind: $raw")
        }
    }
}

data class ForgeModelFile(
    val role: String,       // e.g. "denoiser", "acoustic", "vocoder"
    val path: String,       // relative .tflite path inside pack folder
    val sha256: String = "",
)

data class ForgeInputContract(
    val latentIndex: Int = 0,
    val timestepIndex: Int = -1,
    val conditioningIndex: Int = -1,
    val phonemeIndex: Int = 0,
    val f0Index: Int = -1,
    val durationIndex: Int = -1,
    val latentSize: Int = 1024,
    val conditioningDim: Int = 64,
    val odeSolver: String = "rectified_flow_euler",
)

data class ForgeModelManifest(
    val schemaVersion: Int,
    val packId: String,
    val displayName: String,
    val kind: ForgeModelKind,
    val licenseSpdx: String,
    val licenseNotice: String,
    val estimatedPeakRamMb: Int,
    val defaultSteps: Int,
    val sampleRate: Int,
    val files: List<ForgeModelFile>,
    val isFromApkAssets: Boolean = false,
    val inputContract: ForgeInputContract = ForgeInputContract(),
) {
    companion object {
        const val MIN_STEPS = 2
        const val MAX_STEPS = 8
        const val TARGET_SAMPLE_RATE = 44100
        private val ALLOWED_PACK_ID = Regex("^[a-zA-Z0-9._-]{1,64}$")
        private val OSI_SPDX_ALLOW = setOf("GPL-3.0-only", "GPL-3.0-or-later", "MIT", "Apache-2.0", "BSD-3-Clause", "BSD-2-Clause", "CC0-1.0")
        private val TFL3_MAGIC = byteArrayOf('T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte())

        fun validateRelativePath(rel: String): String {
            val trimmed = rel.trim()
            require(trimmed.isNotEmpty()) { "Empty model file path" }
            require(!trimmed.startsWith("/") && !trimmed.startsWith("\\")) { "Absolute path rejected: $trimmed" }
            require(!trimmed.contains("..")) { "Path traversal rejected: $trimmed" }
            require(!trimmed.contains("\\")) { "Backslash rejected in manifest path: $trimmed" }
            require(!trimmed.contains(":")) { "Drive prefix rejected: $trimmed" }
            return trimmed
        }

        fun hasValidTfl3Magic(header: ByteArray): Boolean {
            if (header.size < 8) return false
            return header[4] == TFL3_MAGIC[0] &&
                header[5] == TFL3_MAGIC[1] &&
                header[6] == TFL3_MAGIC[2] &&
                header[7] == TFL3_MAGIC[3]
        }

        fun verifyTfl3File(file: File): Boolean {
            if (!file.isFile || file.length() < 8L) return false
            return runCatching {
                RandomAccessFile(file, "r").use { raf ->
                    val buf = ByteArray(8)
                    raf.readFully(buf)
                    hasValidTfl3Magic(buf)
                }
            }.getOrDefault(false)
        }

        fun parseJson(jsonText: String, isFromApkAssets: Boolean = false): ForgeModelManifest {
            val map = parseFlatJsonObject(jsonText)
            val schema = (map["schemaVersion"] as? Number)?.toInt() ?: 1
            require(schema == 1 || schema == 2) { "Unsupported manifest schemaVersion: $schema" }
            val packId = (map["packId"] as? String)?.trim().orEmpty()
            require(ALLOWED_PACK_ID.matches(packId)) { "Invalid packId: $packId" }
            val displayName = (map["displayName"] as? String)?.trim().orEmpty().ifEmpty { packId }
            val kind = ForgeModelKind.parse((map["kind"] as? String).orEmpty())
            val licenseSpdx = (map["licenseSpdx"] as? String)?.trim().orEmpty()
            require(licenseSpdx.isNotEmpty()) { "Missing required licenseSpdx" }
            val licenseNotice = (map["licenseNotice"] as? String)?.trim().orEmpty()
            val peakRam = ((map["estimatedPeakRamMb"] as? Number)?.toInt() ?: 512).coerceIn(32, 4096)
            val steps = (map["defaultSteps"] as? Number)?.toInt() ?: 4
            require(steps in MIN_STEPS..MAX_STEPS) { "defaultSteps must be in $MIN_STEPS..$MAX_STEPS (got $steps)" }
            val sampleRate = (map["sampleRate"] as? Number)?.toInt() ?: TARGET_SAMPLE_RATE
            require(sampleRate in 16000..48000) { "Unsupported sampleRate: $sampleRate" }

            if (isFromApkAssets) {
                require(licenseSpdx in OSI_SPDX_ALLOW) {
                    "GPL-3.0 policy: non-OSI weights ($licenseSpdx) are forbidden inside APK assets"
                }
            }

            @Suppress("UNCHECKED_CAST")
            val rawFiles = (map["files"] as? List<Map<String, Any?>>)
                ?: throw IllegalArgumentException("Manifest missing files array")
            require(rawFiles.isNotEmpty()) { "Manifest files array is empty" }
            val files = rawFiles.map { item ->
                val role = (item["role"] as? String)?.trim().orEmpty()
                require(role.isNotEmpty()) { "Model file missing role" }
                val path = validateRelativePath((item["path"] as? String).orEmpty())
                val sha = (item["sha256"] as? String)?.trim().orEmpty()
                ForgeModelFile(role = role, path = path, sha256 = sha)
            }
            if (kind == ForgeModelKind.P6_SINGING) {
                val roles = files.map { it.role.lowercase() }.toSet()
                require("acoustic" in roles && "vocoder" in roles) {
                    "P6_SINGING pack requires both 'acoustic' and 'vocoder' files"
                }
            }
            val contract = (map["inputContract"] as? Map<*, *>)?.let { cm ->
                ForgeInputContract(
                    latentIndex = (cm["latentIndex"] as? Number)?.toInt() ?: 0,
                    timestepIndex = (cm["timestepIndex"] as? Number)?.toInt() ?: -1,
                    conditioningIndex = (cm["conditioningIndex"] as? Number)?.toInt() ?: -1,
                    phonemeIndex = (cm["phonemeIndex"] as? Number)?.toInt() ?: 0,
                    f0Index = (cm["f0Index"] as? Number)?.toInt() ?: -1,
                    durationIndex = (cm["durationIndex"] as? Number)?.toInt() ?: -1,
                    latentSize = ((cm["latentSize"] as? Number)?.toInt() ?: 1024).coerceIn(64, 16384),
                    conditioningDim = ((cm["conditioningDim"] as? Number)?.toInt() ?: 64).coerceIn(4, 512),
                    odeSolver = (cm["odeSolver"] as? String)?.trim().orEmpty().ifEmpty { "rectified_flow_euler" },
                )
            } ?: ForgeInputContract()
            return ForgeModelManifest(
                schemaVersion = schema,
                packId = packId,
                displayName = displayName,
                kind = kind,
                licenseSpdx = licenseSpdx,
                licenseNotice = licenseNotice,
                estimatedPeakRamMb = peakRam,
                defaultSteps = steps,
                sampleRate = sampleRate,
                files = files,
                isFromApkAssets = isFromApkAssets,
                inputContract = contract,
            )
        }

        // Minimal dependency-free JSON parser (works identically on Android and pure JVM unit tests)
        private fun parseFlatJsonObject(src: String): Map<String, Any?> {
            var i = 0
            fun skipWs() {
                while (i < src.length && src[i].isWhitespace()) i++
            }
            fun parseString(): String {
                require(i < src.length && src[i] == '"') { "Expected string at $i" }
                i++
                val sb = StringBuilder()
                while (i < src.length) {
                    val c = src[i++]
                    if (c == '"') return sb.toString()
                    if (c == '\\' && i < src.length) {
                        when (val esc = src[i++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            else -> sb.append(esc)
                        }
                    } else {
                        sb.append(c)
                    }
                }
                throw IllegalArgumentException("Unterminated string")
            }
            lateinit var parseValue: () -> Any?
            fun parseArray(): List<Any?> {
                i++ // '['
                val out = ArrayList<Any?>()
                skipWs()
                if (i < src.length && src[i] == ']') { i++; return out }
                while (true) {
                    skipWs()
                    out.add(parseValue())
                    skipWs()
                    if (i < src.length && src[i] == ',') { i++; continue }
                    if (i < src.length && src[i] == ']') { i++; return out }
                    throw IllegalArgumentException("Expected ',' or ']' at $i")
                }
            }
            fun parseObject(): Map<String, Any?> {
                i++ // '{'
                val out = LinkedHashMap<String, Any?>()
                skipWs()
                if (i < src.length && src[i] == '}') { i++; return out }
                while (true) {
                    skipWs()
                    val k = parseString()
                    skipWs()
                    require(i < src.length && src[i] == ':') { "Expected ':' at $i" }
                    i++
                    skipWs()
                    out[k] = parseValue()
                    skipWs()
                    if (i < src.length && src[i] == ',') { i++; continue }
                    if (i < src.length && src[i] == '}') { i++; return out }
                    throw IllegalArgumentException("Expected ',' or '}' at $i")
                }
            }
            fun parseNumber(): Number {
                val start = i
                if (i < src.length && src[i] == '-') i++
                while (i < src.length && (src[i].isDigit() || src[i] == '.' || src[i] == 'e' || src[i] == 'E' || src[i] == '+' || src[i] == '-')) i++
                val tok = src.substring(start, i)
                return if (tok.contains('.') || tok.contains('e', true)) tok.toDouble() else tok.toLong()
            }
            parseValue = {
                skipWs()
                when {
                    i >= src.length -> throw IllegalArgumentException("Unexpected EOF")
                    src[i] == '"' -> parseString()
                    src[i] == '{' -> parseObject()
                    src[i] == '[' -> parseArray()
                    src.startsWith("true", i) -> { i += 4; true }
                    src.startsWith("false", i) -> { i += 5; false }
                    src.startsWith("null", i) -> { i += 4; null }
                    else -> parseNumber()
                }
            }
            skipWs()
            require(i < src.length && src[i] == '{') { "Manifest must be a JSON object" }
            return parseObject()
        }
    }
}
