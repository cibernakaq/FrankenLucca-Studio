// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.preset

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

enum class WavetableFormat {
    VAWT,
    WAV,
}

enum class WavetableSourceKind {
    NONE,
    EMBEDDED,
    INDEX_RESOLVED,
    UNRESOLVED,
}

/** Validated Surge XT `"vawt"` `.wt` header. */
data class VawtHeader(
    val waveSize: Int,
    val waveCount: Int,
    val flags: Int,
    val isInt16: Boolean,
    val isSample: Boolean,
    val loopSample: Boolean,
    val hasMetadata: Boolean,
    val sampleBytes: Int,
    val dataBytes: Int,
    val totalFrameBytes: Int,
) {
    /** True when compatible with FrankenLucca `#49 DWAVE` (`wsize in 16..4096`, `wcnt in 1..512`). */
    val isFirmwareCompatible: Boolean
        get() = waveSize in 16..4096 && waveCount in 1..512
}

/** Validated RIFF/WAVE `.wav` header for single-cycle or multi-frame wavetable files. */
data class WavHeader(
    val audioFormat: Int,
    val channels: Int,
    val sampleRate: Int,
    val bitsPerSample: Int,
    val dataOffset: Int,
    val dataSize: Int,
    val frameCount: Int,
) {
    val isPcmInt: Boolean get() = audioFormat == 1
    val isIeeeFloat: Boolean get() = audioFormat == 3
}

/** Indexed wavetable entry stored in [WavetableResolver] for O(1) lookup. */
data class IndexedWavetable(
    val relativePath: String,
    val stem: String,
    val format: WavetableFormat,
    val fnv1aHash: Long,
    val vawtHeader: VawtHeader? = null,
    val wavHeader: WavHeader? = null,
    private val loader: () -> ByteArray?,
) {
    @Volatile
    private var cachedBytes: ByteArray? = null

    fun readBytes(): ByteArray? {
        cachedBytes?.let { return it }
        val loaded = loader() ?: return null
        cachedBytes = loaded
        return loaded
    }
}

/** Resolved wavetable payload (either extracted from an `.fxp` or looked up via [WavetableResolver]). */
data class ResolvedWavetable(
    val refName: String,
    val format: WavetableFormat,
    val source: WavetableSourceKind,
    val vawtBytes: ByteArray,
    val header: VawtHeader,
    val fnv1aHash: Long,
    val resolvedPath: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ResolvedWavetable) return false
        return refName == other.refName &&
            format == other.format &&
            source == other.source &&
            fnv1aHash == other.fnv1aHash &&
            resolvedPath == other.resolvedPath &&
            header == other.header &&
            vawtBytes.contentEquals(other.vawtBytes)
    }

    override fun hashCode(): Int {
        var result = refName.hashCode()
        result = 31 * result + format.hashCode()
        result = 31 * result + source.hashCode()
        result = 31 * result + fnv1aHash.hashCode()
        result = 31 * result + resolvedPath.hashCode()
        result = 31 * result + header.hashCode()
        result = 31 * result + vawtBytes.contentHashCode()
        return result
    }
}

/**
 * High-speed Surge XT `.wt` (`"vawt"`) & `.wav` wavetable validator, embedded blob extractor, and
 * recursive in-memory resolver across `File` trees or SAF URI/virtual-path maps (`700+` tables in O(1)).
 */
class WavetableResolver {
    private val byRelPath = HashMap<String, IndexedWavetable>(1024)
    private val bySuffixPath = HashMap<String, IndexedWavetable>(2048)
    private val byStem = HashMap<String, IndexedWavetable>(1024)
    private val byCompactStem = HashMap<String, IndexedWavetable>(1024)
    private val byHash = HashMap<Long, IndexedWavetable>(1024)
    private val allEntries = ArrayList<IndexedWavetable>(1024)

    val size: Int get() = allEntries.size

    fun clear() {
        byRelPath.clear()
        bySuffixPath.clear()
        byStem.clear()
        byCompactStem.clear()
        byHash.clear()
        allEntries.clear()
    }

    /** Recursively indexes all `.wt` and `.wav` files under [rootDir]. */
    fun indexDirectory(rootDir: File, validateHeaders: Boolean = true): Int {
        if (!rootDir.exists() || !rootDir.isDirectory) return 0
        var added = 0
        val stack = ArrayDeque<File>()
        stack.addLast(rootDir)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            children.sortBy { it.name.lowercase() }
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    stack.addLast(child)
                } else if (child.isFile) {
                    val fmt = formatForName(child.name) ?: continue
                    val rel = rootDir.toPath().relativize(child.toPath()).toString().replace('\\', '/')
                    if (validateHeaders) {
                        val bytes = runCatching { child.readBytes() }.getOrNull() ?: continue
                        if (registerBytes(rel, bytes, fmt)) added++
                    } else {
                        if (registerLazy(rel, fmt) { runCatching { child.readBytes() }.getOrNull() }) added++
                    }
                }
            }
        }
        return added
    }

    /**
     * Indexes a SAF URI or virtual relative-path map (`relPath -> ByteArray`) recursively.
     * Supports arbitrary subdirectory paths (`"Factory Wavetables/Basic/B3Waves.wt"`).
     */
    fun indexEntries(entries: Map<String, ByteArray>): Int {
        var added = 0
        for ((path, bytes) in entries) {
            val fmt = formatForName(path) ?: continue
            if (registerBytes(path, bytes, fmt)) added++
        }
        return added
    }

    /**
     * Indexes a lazy SAF URI / document provider map (`relPath -> () -> ByteArray?`).
     * Validates headers lazily or eagerly when bytes are provided.
     */
    fun indexLazyEntries(entries: Map<String, () -> ByteArray?>, validateImmediately: Boolean = false): Int {
        var added = 0
        for ((path, loader) in entries) {
            val fmt = formatForName(path) ?: continue
            if (validateImmediately) {
                val bytes = loader() ?: continue
                if (registerBytes(path, bytes, fmt)) added++
            } else {
                if (registerLazy(path, fmt, loader)) added++
            }
        }
        return added
    }

    private fun registerBytes(rawPath: String, bytes: ByteArray, fmt: WavetableFormat): Boolean {
        val vawt = if (fmt == WavetableFormat.VAWT) parseVawtHeader(bytes) else null
        val wav = if (fmt == WavetableFormat.WAV) parseWavHeader(bytes) else null
        if (vawt == null && wav == null) return false
        val hash = fnv1a32(bytes)
        val entry = makeEntry(rawPath, fmt, hash, vawt, wav) { bytes }
        putEntry(entry)
        return true
    }

    private fun registerLazy(rawPath: String, fmt: WavetableFormat, loader: () -> ByteArray?): Boolean {
        val hash = fnv1a32(normalizePath(rawPath).toByteArray(Charsets.UTF_8))
        val entry = makeEntry(rawPath, fmt, hash, null, null, loader)
        putEntry(entry)
        return true
    }

    private fun makeEntry(
        rawPath: String,
        fmt: WavetableFormat,
        hash: Long,
        vawt: VawtHeader?,
        wav: WavHeader?,
        loader: () -> ByteArray?,
    ): IndexedWavetable {
        val normPath = normalizePath(rawPath)
        val fileName = normPath.substringAfterLast('/')
        val stem = fileName.substringBeforeLast('.')
        return IndexedWavetable(
            relativePath = normPath,
            stem = stem,
            format = fmt,
            fnv1aHash = hash,
            vawtHeader = vawt,
            wavHeader = wav,
            loader = loader,
        )
    }

    private fun putEntry(entry: IndexedWavetable) {
        allEntries.add(entry)
        byRelPath[entry.relativePath] = entry
        val noExt = entry.relativePath.substringBeforeLast('.')
        byRelPath.putIfAbsent(noExt, entry)

        val parts = entry.relativePath.split('/')
        for (i in parts.indices) {
            val suffix = parts.subList(i, parts.size).joinToString("/")
            bySuffixPath.putIfAbsent(suffix, entry)
            bySuffixPath.putIfAbsent(suffix.substringBeforeLast('.'), entry)
        }

        val stemKey = entry.stem.lowercase()
        byStem.putIfAbsent(stemKey, entry)
        val compact = compactKey(stemKey)
        if (compact.isNotEmpty()) {
            byCompactStem.putIfAbsent(compact, entry)
        }
        byHash.putIfAbsent(entry.fnv1aHash, entry)
    }

    /** Resolves a wavetable by relative path, stem, normalized stem, or FNV-1a hash in O(1). */
    fun find(reference: String?, fnv1aHash: Long? = null): IndexedWavetable? {
        if (fnv1aHash != null && fnv1aHash != 0L) {
            byHash[fnv1aHash]?.let { return it }
        }
        val ref = reference?.trim().orEmpty()
        if (ref.isEmpty()) return null

        val norm = normalizePath(ref)
        byRelPath[norm]?.let { return it }
        val normNoExt = norm.substringBeforeLast('.')
        byRelPath[normNoExt]?.let { return it }

        bySuffixPath[norm]?.let { return it }
        bySuffixPath[normNoExt]?.let { return it }

        val fileName = norm.substringAfterLast('/')
        val stem = fileName.substringBeforeLast('.')
        byStem[stem]?.let { return it }

        val compact = compactKey(stem)
        if (compact.isNotEmpty()) {
            byCompactStem[compact]?.let { return it }
        }
        return null
    }

    /** Resolves [reference] and returns validated `"vawt"` bytes ready for `ED_CRV op 128` / `WTBL`. */
    fun resolveToVawt(reference: String?, fnv1aHash: Long? = null): ResolvedWavetable? {
        val hit = find(reference, fnv1aHash) ?: return null
        val raw = hit.readBytes() ?: return null
        val vawtBytes = when (hit.format) {
            WavetableFormat.VAWT -> {
                if (parseVawtHeader(raw) == null) return null
                raw
            }
            WavetableFormat.WAV -> wavToVawtBytes(raw) ?: return null
        }
        val hdr = parseVawtHeader(vawtBytes) ?: return null
        return ResolvedWavetable(
            refName = reference?.takeIf { it.isNotBlank() } ?: hit.stem,
            format = hit.format,
            source = WavetableSourceKind.INDEX_RESOLVED,
            vawtBytes = vawtBytes,
            header = hdr,
            fnv1aHash = fnv1a32(vawtBytes),
            resolvedPath = hit.relativePath,
        )
    }

    companion object {
        private const val FNV_OFFSET_BASIS = 0x811C9DC5L
        private const val FNV_PRIME = 0x01000193L
        private const val MASK_32 = 0xFFFFFFFFL

        fun formatForName(name: String): WavetableFormat? = when (name.substringAfterLast('.', "").lowercase()) {
            "wt" -> WavetableFormat.VAWT
            "wav" -> WavetableFormat.WAV
            else -> null
        }

        fun normalizePath(path: String): String =
            path.trim()
                .replace('\\', '/')
                .trimStart('/')
                .replace(Regex("/+"), "/")
                .lowercase()

        fun compactKey(stem: String): String =
            stem.lowercase().replace(Regex("[^a-z0-9]"), "")

        /** Unsigned 32-bit FNV-1a hash matching firmware `dwv_fnv32()`. */
        fun fnv1a32(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Long {
            val end = (offset + length).coerceIn(0, data.size)
            var h = FNV_OFFSET_BASIS
            for (i in offset.coerceAtLeast(0) until end) {
                h = h xor (data[i].toLong() and 0xFFL)
                h = (h * FNV_PRIME) and MASK_32
            }
            return if (h == 0L) 1L else h
        }

        /**
         * Decodes and validates a Surge XT `"vawt"` `.wt` header (or a zero-magic `00 00 00 00`
         * embedded `.wt` header when [allowZeroMagic] is true):
         * `magic[4]`, `uint32 wsize`, `uint16 wcnt`, `uint16 flags`.
         * Returns `null` if magic, bounds, or buffer length are invalid.
         */
        fun parseVawtHeader(
            bytes: ByteArray,
            offset: Int = 0,
            length: Int = bytes.size - offset,
            allowZeroMagic: Boolean = false,
        ): VawtHeader? {
            if (offset < 0 || length < 12 || offset + length > bytes.size) return null
            val isVawtMagic = bytes[offset] == 'v'.code.toByte() &&
                bytes[offset + 1] == 'a'.code.toByte() &&
                bytes[offset + 2] == 'w'.code.toByte() &&
                bytes[offset + 3] == 't'.code.toByte()
            val isZeroMagic = allowZeroMagic &&
                bytes[offset] == 0.toByte() &&
                bytes[offset + 1] == 0.toByte() &&
                bytes[offset + 2] == 0.toByte() &&
                bytes[offset + 3] == 0.toByte()
            if (!isVawtMagic && !isZeroMagic) return null

            val bb = ByteBuffer.wrap(bytes, offset, length).order(ByteOrder.LITTLE_ENDIAN)
            val wsizeLong = bb.getInt(offset + 4).toLong() and 0xFFFFFFFFL
            val wcnt = bb.getShort(offset + 8).toInt() and 0xFFFF
            val flags = bb.getShort(offset + 10).toInt() and 0xFFFF
            if (isZeroMagic) {
                if (wsizeLong < 16L || wsizeLong > 4096L || wcnt <= 0 || wcnt > 512) return null
                if ((flags and 0xFFF0) != 0 || (flags and 0x04) !in setOf(0, 4)) return null
            } else {
                if (wsizeLong < 4L || wsizeLong > 65536L || wcnt <= 0 || wcnt > 4096) return null
            }
            val wsize = wsizeLong.toInt()
            val isInt16 = (flags and 0x04) != 0
            val sampleBytes = if (isInt16) 2 else 4
            val frameDataBytesLong = wsizeLong * wcnt.toLong() * sampleBytes.toLong()
            if (frameDataBytesLong <= 0L || frameDataBytesLong > Int.MAX_VALUE - 12L) return null
            val totalFrameBytes = 12 + frameDataBytesLong.toInt()
            if (totalFrameBytes > length) return null
            return VawtHeader(
                waveSize = wsize,
                waveCount = wcnt,
                flags = flags,
                isInt16 = isInt16,
                isSample = (flags and 0x01) != 0,
                loopSample = (flags and 0x02) != 0,
                hasMetadata = (flags and 0x08) != 0,
                sampleBytes = sampleBytes,
                dataBytes = frameDataBytesLong.toInt(),
                totalFrameBytes = totalFrameBytes,
            )
        }

        /** Normalizes a `'vawt'` or `\x00\x00\x00\x00` wavetable slice to start with `'vawt'`. */
        fun normalizeToVawt(bytes: ByteArray): ByteArray? {
            val hdr = parseVawtHeader(bytes, allowZeroMagic = true) ?: return null
            val copy = bytes.copyOfRange(0, hdr.totalFrameBytes)
            copy[0] = 'v'.code.toByte()
            copy[1] = 'a'.code.toByte()
            copy[2] = 'w'.code.toByte()
            copy[3] = 't'.code.toByte()
            return copy
        }

        /** Decodes and validates a RIFF/WAVE `.wav` header (PCM 8/16/24-bit or IEEE float32). */
        fun parseWavHeader(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): WavHeader? {
            if (offset < 0 || length < 44 || offset + length > bytes.size) return null
            if (!matchesAscii(bytes, offset, "RIFF") || !matchesAscii(bytes, offset + 8, "WAVE")) {
                return null
            }
            val bb = ByteBuffer.wrap(bytes, offset, length).order(ByteOrder.LITTLE_ENDIAN)
            var pos = offset + 12
            val end = offset + length
            var fmtFound = false
            var audioFmt = 0
            var channels = 0
            var sampleRate = 0
            var bitsPerSample = 0
            var dataOffset = -1
            var dataSize = 0

            while (pos + 8 <= end) {
                val cszLong = bb.getInt(pos + 4).toLong() and 0xFFFFFFFFL
                if (cszLong > (end - (pos + 8)).toLong()) {
                    // Clamp malformed trailing data chunk only if we're in "data"
                    if (matchesAscii(bytes, pos, "data")) {
                        dataOffset = pos + 8
                        dataSize = end - dataOffset
                        break
                    }
                    return null
                }
                val csz = cszLong.toInt()
                if (matchesAscii(bytes, pos, "fmt ") && csz >= 16 && pos + 8 + 16 <= end) {
                    audioFmt = bb.getShort(pos + 8).toInt() and 0xFFFF
                    channels = bb.getShort(pos + 10).toInt() and 0xFFFF
                    sampleRate = bb.getInt(pos + 12)
                    bitsPerSample = bb.getShort(pos + 22).toInt() and 0xFFFF
                    fmtFound = true
                } else if (matchesAscii(bytes, pos, "data")) {
                    dataOffset = pos + 8
                    dataSize = csz
                    break
                }
                val padded = (csz + 1) and -2
                if (pos + 8 + padded <= pos) return null
                pos += 8 + padded
            }

            if (!fmtFound || dataOffset < 0 || channels <= 0 || sampleRate <= 0) return null
            if (audioFmt != 1 && audioFmt != 3) return null
            if (audioFmt == 1 && bitsPerSample !in setOf(8, 16, 24, 32)) return null
            if (audioFmt == 3 && bitsPerSample != 32) return null
            val bytesPerFrame = channels * (bitsPerSample / 8)
            if (bytesPerFrame <= 0 || dataSize < bytesPerFrame) return null
            val frameCount = dataSize / bytesPerFrame
            if (frameCount < 16) return null

            return WavHeader(
                audioFormat = audioFmt,
                channels = channels,
                sampleRate = sampleRate,
                bitsPerSample = bitsPerSample,
                dataOffset = dataOffset,
                dataSize = dataSize,
                frameCount = frameCount,
            )
        }

        /**
         * Converts a validated `.wav` wavetable into a Surge XT `"vawt"` (`int16` `flags=4`) payload
         * compatible with FrankenLucca `#49 DWAVE` and `#53 SURGE v2`.
         */
        fun wavToVawtBytes(wavBytes: ByteArray, defaultFrameSize: Int = 256): ByteArray? {
            val hdr = parseWavHeader(wavBytes) ?: return null
            val bb = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
            val totalFrames = hdr.frameCount
            val bpf = hdr.channels * (hdr.bitsPerSample / 8)
            val mono = FloatArray(totalFrames)
            for (i in 0 until totalFrames) {
                val base = hdr.dataOffset + i * bpf
                val sample = when {
                    hdr.isIeeeFloat -> java.lang.Float.intBitsToFloat(bb.getInt(base))
                    hdr.bitsPerSample == 8 -> ((wavBytes[base].toInt() and 0xFF) - 128) / 128.0f
                    hdr.bitsPerSample == 16 -> bb.getShort(base).toFloat() / 32768.0f
                    hdr.bitsPerSample == 24 -> {
                        val b0 = wavBytes[base].toInt() and 0xFF
                        val b1 = wavBytes[base + 1].toInt() and 0xFF
                        val b2 = wavBytes[base + 2].toInt()
                        val s24 = (b2 shl 16) or (b1 shl 8) or b0
                        s24.toFloat() / 8388608.0f
                    }
                    else -> bb.getInt(base).toFloat() / 2147483648.0f
                }
                mono[i] = if (sample.isFinite()) sample.coerceIn(-1.0f, 1.0f) else 0.0f
            }

            // Detect standard Surge/Serum frame size (2048, 1024, 512, 256, 128, 64) or single-cycle
            val frameSize = when {
                totalFrames % 2048 == 0 && totalFrames >= 2048 -> 2048
                totalFrames % 1024 == 0 && totalFrames >= 1024 -> 1024
                totalFrames % 512 == 0 && totalFrames >= 512 -> 512
                totalFrames % defaultFrameSize == 0 && totalFrames >= defaultFrameSize -> defaultFrameSize
                totalFrames <= 4096 -> totalFrames
                else -> defaultFrameSize.coerceIn(16, 4096)
            }
            val waveCount = (totalFrames / frameSize).coerceIn(1, 512)
            val outSize = 12 + frameSize * waveCount * 2
            val out = ByteArray(outSize)
            val ob = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            out[0] = 'v'.code.toByte()
            out[1] = 'a'.code.toByte()
            out[2] = 'w'.code.toByte()
            out[3] = 't'.code.toByte()
            ob.putInt(4, frameSize)
            ob.putShort(8, waveCount.toShort())
            ob.putShort(10, 4.toShort()) // flags & 4 = int16
            var wp = 12
            for (f in 0 until waveCount) {
                val baseIdx = f * frameSize
                for (n in 0 until frameSize) {
                    val v = (mono[baseIdx + n] * 32767.0f).toInt().coerceIn(-32767, 32767)
                    out[wp++] = (v and 0xFF).toByte()
                    out[wp++] = ((v ushr 8) and 0xFF).toByte()
                }
            }
            return out
        }

        /**
         * Scans raw bytes (e.g. payload following `</patch>` in a Surge `.fxp`) for consecutive
         * `"vawt"` or `\x00\x00\x00\x00` wavetable segments, patching the magic to `"vawt"` and
         * returning each validated segment as a separate `ByteArray`.
         */
        fun extractRawVawtSegments(bytes: ByteArray, startOffset: Int = 0, endOffset: Int = bytes.size): List<ByteArray> {
            if (startOffset < 0 || endOffset > bytes.size || startOffset + 12 > endOffset) return emptyList()
            val result = ArrayList<ByteArray>()
            var pos = startOffset
            while (pos + 12 <= endOffset) {
                val isVawt = bytes[pos] == 'v'.code.toByte() &&
                    bytes[pos + 1] == 'a'.code.toByte() &&
                    bytes[pos + 2] == 'w'.code.toByte() &&
                    bytes[pos + 3] == 't'.code.toByte()
                val isZero = bytes[pos] == 0.toByte() &&
                    bytes[pos + 1] == 0.toByte() &&
                    bytes[pos + 2] == 0.toByte() &&
                    bytes[pos + 3] == 0.toByte()
                if (isVawt || isZero) {
                    val hdr = parseVawtHeader(bytes, pos, endOffset - pos, allowZeroMagic = isZero)
                    if (hdr != null) {
                        val copy = bytes.copyOfRange(pos, pos + hdr.totalFrameBytes)
                        copy[0] = 'v'.code.toByte()
                        copy[1] = 'a'.code.toByte()
                        copy[2] = 'w'.code.toByte()
                        copy[3] = 't'.code.toByte()
                        result.add(copy)
                        pos += hdr.totalFrameBytes
                        continue
                    }
                }
                pos++
            }
            return result
        }

        /**
         * Decodes an embedded `<wavetable>` base64 text payload into validated `"vawt"` bytes
         * (converting `.wav` payloads automatically to `"vawt"` when applicable).
         */
        fun decodeEmbeddedBlob(base64Text: String): Pair<WavetableFormat, ByteArray>? {
            val cleaned = base64Text.replace(Regex("\\s+"), "")
            if (cleaned.isEmpty()) return null
            val decoded = runCatching { Base64.getDecoder().decode(cleaned) }.getOrNull() ?: return null
            normalizeToVawt(decoded)?.let { normalized ->
                return WavetableFormat.VAWT to normalized
            }
            if (parseWavHeader(decoded) != null) {
                val vawt = wavToVawtBytes(decoded) ?: return null
                return WavetableFormat.WAV to vawt
            }
            return null
        }

        /** Builds a minimal valid `"vawt"` byte array from signed 16-bit frames (useful for tests & synth tools). */
        fun buildVawtInt16(frames: List<ShortArray>, flags: Int = 4): ByteArray {
            require(frames.isNotEmpty()) { "At least 1 frame required" }
            val wsize = frames[0].size
            require(wsize in 4..4096) { "Invalid waveSize=$wsize" }
            val wcnt = frames.size
            val out = ByteArray(12 + wsize * wcnt * 2)
            val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            out[0] = 'v'.code.toByte()
            out[1] = 'a'.code.toByte()
            out[2] = 'w'.code.toByte()
            out[3] = 't'.code.toByte()
            bb.putInt(4, wsize)
            bb.putShort(8, wcnt.toShort())
            bb.putShort(10, (flags or 0x04).toShort())
            var pos = 12
            for (frame in frames) {
                require(frame.size == wsize) { "All frames must have length $wsize" }
                for (s in frame) {
                    val v = s.toInt()
                    out[pos++] = (v and 0xFF).toByte()
                    out[pos++] = ((v ushr 8) and 0xFF).toByte()
                }
            }
            return out
        }

        private fun matchesAscii(bytes: ByteArray, offset: Int, tag: String): Boolean {
            if (offset < 0 || offset + tag.length > bytes.size) return false
            for (i in tag.indices) {
                if (bytes[offset + i] != tag[i].code.toByte()) return false
            }
            return true
        }
    }
}
