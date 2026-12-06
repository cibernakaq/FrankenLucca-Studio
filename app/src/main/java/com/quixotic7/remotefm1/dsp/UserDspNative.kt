// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.dsp

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin Felucca User DSP ABI validator, built-in demo `.wasm` generator, `dsp/` folder manager,
 * and JNI test bridge to native `UserDspWasm` (`wasm3`) + `RtNeuralInsert` (ARM64 NEON).
 */
object UserDspNative {
    const val VAL_I32 = 0x7F
    const val VAL_I64 = 0x7E
    const val VAL_F32 = 0x7D
    const val VAL_F64 = 0x7C

    data class AbiReport(
        val ok: Boolean,
        val sizeBytes: Int,
        val hash32: Int,
        val hash7: Int,
        val memoryExported: Boolean,
        val exports: Set<String>,
        val errors: List<String>,
    )

    private class Reader(private val data: ByteArray, private var pos: Int = 0) {
        val remaining: Int get() = data.size - pos
        fun u8(): Int {
            if (pos >= data.size) throw IllegalArgumentException("WASM underrun")
            return data[pos++].toInt() and 0xFF
        }
        fun bytes(n: Int): ByteArray {
            if (n < 0 || pos + n > data.size) throw IllegalArgumentException("WASM underrun ($n)")
            val out = data.copyOfRange(pos, pos + n)
            pos += n
            return out
        }
        fun u32(): Int {
            var v = 0
            var sh = 0
            for (i in 0 until 5) {
                val b = u8()
                v = v or ((b and 0x7F) shl sh)
                if ((b and 0x80) == 0) return v
                sh += 7
            }
            throw IllegalArgumentException("LEB128 u32 overflow")
        }
        fun name(): String = String(bytes(u32()), Charsets.UTF_8)
    }

    /** Computes deterministic 32-bit FNV-1a hash of [bytes]. */
    fun fnv1a32(bytes: ByteArray): Int {
        var h = 0x811c9dc5.toInt()
        for (b in bytes) {
            h = h xor (b.toInt() and 0xFF)
            h *= 0x01000193
        }
        return h
    }

    /** Validates a `.wasm` binary against the Felucca User DSP ABI on the JVM without native code. */
    fun validateWasmAbi(bytes: ByteArray): AbiReport {
        val hash32 = fnv1a32(bytes)
        val hash7 = hash32 and 0x7F
        val errors = mutableListOf<String>()
        if (bytes.size < 8 ||
            bytes[0] != 0x00.toByte() ||
            bytes[1] != 0x61.toByte() ||
            bytes[2] != 0x73.toByte() ||
            bytes[3] != 0x6D.toByte()
        ) {
            return AbiReport(false, bytes.size, hash32, hash7, false, emptySet(), listOf("Missing WASM magic"))
        }
        val ver = (bytes[4].toInt() and 0xFF) or
            ((bytes[5].toInt() and 0xFF) shl 8) or
            ((bytes[6].toInt() and 0xFF) shl 16) or
            ((bytes[7].toInt() and 0xFF) shl 24)
        if (ver != 1) {
            return AbiReport(false, bytes.size, hash32, hash7, false, emptySet(), listOf("Unsupported WASM version $ver"))
        }

        val types = mutableListOf<Pair<List<Int>, List<Int>>>()
        val importFuncTypes = mutableListOf<Int>()
        val funcTypes = mutableListOf<Int>()
        var memories = 0
        val exports = linkedMapOf<String, Pair<Int, Int>>()

        try {
            val r = Reader(bytes, 8)
            while (r.remaining > 0) {
                val sid = r.u8()
                val slen = r.u32()
                val sr = Reader(r.bytes(slen))
                when (sid) {
                    1 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            if (sr.u8() != 0x60) throw IllegalArgumentException("Invalid type form")
                            val np = sr.u32()
                            val p = List(np) { sr.u8() }
                            val nr = sr.u32()
                            val res = List(nr) { sr.u8() }
                            types.add(p to res)
                        }
                    }
                    2 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            sr.name()
                            sr.name()
                            val kind = sr.u8()
                            when (kind) {
                                0 -> importFuncTypes.add(sr.u32())
                                1 -> { sr.u8(); val f = sr.u8(); sr.u32(); if ((f and 1) != 0) sr.u32() }
                                2 -> { val f = sr.u8(); sr.u32(); if ((f and 1) != 0) sr.u32() }
                                3 -> { sr.u8(); sr.u8() }
                                else -> throw IllegalArgumentException("Unknown import kind $kind")
                            }
                        }
                    }
                    3 -> {
                        val cnt = sr.u32()
                        repeat(cnt) { funcTypes.add(sr.u32()) }
                    }
                    5 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            val flags = sr.u8()
                            sr.u32()
                            if ((flags and 1) != 0) sr.u32()
                            memories++
                        }
                    }
                    7 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            val nm = sr.name()
                            val kind = sr.u8()
                            val idx = sr.u32()
                            exports[nm] = kind to idx
                        }
                    }
                }
            }
        } catch (e: Exception) {
            errors.add("Malformed WASM: ${e.message}")
            return AbiReport(false, bytes.size, hash32, hash7, false, exports.keys.toSet(), errors)
        }

        if (memories == 0) errors.add("No linear memory declared")
        val memExp = exports["memory"]?.let { it.first == 2 && it.second == 0 } ?: false
        if (!memExp) errors.add("Linear memory not exported as 'memory'")

        val allFuncs = importFuncTypes + funcTypes
        val required = mapOf(
            "fl_dsp_init" to (listOf(VAL_I32) to emptyList<Int>()),
            "fl_dsp_set_param" to (listOf(VAL_I32, VAL_F32) to emptyList<Int>()),
            "fl_dsp_process" to (listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList<Int>()),
        )
        for ((name, sig) in required) {
            val exp = exports[name]
            if (exp == null) {
                errors.add("Missing export '$name'")
                continue
            }
            if (exp.first != 0) {
                errors.add("Export '$name' is not a function")
                continue
            }
            val ti = allFuncs.getOrNull(exp.second)
            val actual = if (ti != null) types.getOrNull(ti) else null
            if (actual != sig) {
                errors.add("Export '$name' signature mismatch")
            }
        }
        return AbiReport(errors.isEmpty(), bytes.size, hash32, hash7, memExp, exports.keys.toSet(), errors)
    }

    /** Generates a standalone zero-import demo sine/insert `.wasm` binary (matching `dsp2felucca.py --demo-sine`). */
    fun buildDemoSineWasm(): ByteArray {
        fun u32(n: Int): ByteArray {
            val out = ByteArrayOutputStream()
            var v = n
            while (true) {
                val b = v and 0x7F
                v = v ushr 7
                if (v != 0) out.write(b or 0x80) else { out.write(b); break }
            }
            return out.toByteArray()
        }
        fun s32(n: Int): ByteArray {
            val out = ByteArrayOutputStream()
            var v = n
            while (true) {
                val b = v and 0x7F
                v = v shr 7
                val done = (v == 0 && (b and 0x40) == 0) || (v == -1 && (b and 0x40) != 0)
                out.write(if (done) b else (b or 0x80))
                if (done) break
            }
            return out.toByteArray()
        }
        fun f32(v: Float): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array()
        fun sec(id: Int, payload: ByteArray): ByteArray = ByteArrayOutputStream().apply {
            write(id); write(u32(payload.size)); write(payload)
        }.toByteArray()
        fun str(s: String): ByteArray = s.toByteArray(Charsets.UTF_8).let { u32(it.size) + it }
        fun i32c(v: Int) = byteArrayOf(0x41) + s32(v)
        fun f32c(v: Float) = byteArrayOf(0x43) + f32(v)
        fun f32Store(off: Int = 0) = byteArrayOf(0x38, 0x02) + u32(off)
        fun f32Load(off: Int = 0) = byteArrayOf(0x2A, 0x02) + u32(off)
        fun lget(i: Int) = byteArrayOf(0x20) + u32(i)
        fun lset(i: Int) = byteArrayOf(0x21) + u32(i)
        fun ltee(i: Int) = byteArrayOf(0x22) + u32(i)

        val typeSec = sec(
            1,
            u32(3) +
                byteArrayOf(0x60, 1, VAL_I32.toByte(), 0) +
                byteArrayOf(0x60, 2, VAL_I32.toByte(), VAL_F32.toByte(), 0) +
                byteArrayOf(0x60, 5, VAL_I32.toByte(), VAL_I32.toByte(), VAL_I32.toByte(), VAL_I32.toByte(), VAL_I32.toByte(), 0),
        )
        val funcSec = sec(3, u32(3) + byteArrayOf(0, 1, 2))
        val memSec = sec(5, u32(1) + byteArrayOf(0x01) + u32(2) + u32(2))
        val expPayload = ByteArrayOutputStream().apply {
            write(u32(4))
            write(str("memory")); write(0x02); write(u32(0))
            write(str("fl_dsp_init")); write(0x00); write(u32(0))
            write(str("fl_dsp_set_param")); write(0x00); write(u32(1))
            write(str("fl_dsp_process")); write(0x00); write(u32(2))
        }.toByteArray()
        val expSec = sec(7, expPayload)

        val b0 = ByteArrayOutputStream().apply {
            write(0x00)
            write(lget(0)); write(i32c(0)); write(0x4C)
            write(byteArrayOf(0x04, 0x40)); write(i32c(48000)); write(lset(0)); write(0x0B)
            write(i32c(0)); write(lget(0)); write(0xB2); write(f32Store(0))
            write(i32c(0)); write(f32c(0f)); write(f32Store(4))
            write(i32c(0)); write(f32c(0.5f)); write(f32Store(16))
            write(i32c(0)); write(f32c(0.35f)); write(f32Store(20))
            write(i32c(0)); write(f32c(1.0f)); write(f32Store(24))
            write(0x0B)
        }.toByteArray()

        val b1 = ByteArrayOutputStream().apply {
            write(0x00)
            write(lget(0)); write(i32c(8)); write(0x49)
            write(byteArrayOf(0x04, 0x40))
            write(i32c(16)); write(lget(0)); write(i32c(2)); write(byteArrayOf(0x74, 0x6A))
            write(lget(1)); write(f32c(1.0f)); write(0x96); write(f32c(0.0f)); write(0x97)
            write(f32Store(0))
            write(0x0B); write(0x0B)
        }.toByteArray()

        val b2 = ByteArrayOutputStream().apply {
            write(u32(2))
            write(u32(2)); write(VAL_I32)
            write(u32(6)); write(VAL_F32)
            write(lget(4)); write(i32c(0)); write(0x4C)
            write(byteArrayOf(0x04, 0x40, 0x0F, 0x0B))
            write(f32c(2.0f))
            write(f32c(110.0f)); write(i32c(0)); write(f32Load(16)); write(f32c(770.0f)); write(byteArrayOf(0x94.toByte(), 0x92.toByte()))
            write(0x94)
            write(i32c(0)); write(f32Load(0)); write(f32c(1.0f)); write(0x97)
            write(0x95); write(lset(8))
            write(i32c(0)); write(f32Load(4)); write(lset(7))
            write(i32c(0)); write(f32Load(20)); write(f32c(0.5f)); write(0x94); write(lset(9))
            write(i32c(0)); write(f32Load(24)); write(lset(10))
            write(i32c(0)); write(lset(5))
            write(byteArrayOf(0x03, 0x40))
            write(lget(5)); write(i32c(2)); write(0x74); write(lset(6))
            write(lget(7)); write(f32c(1.0f)); write(lget(7)); write(byteArrayOf(0x8B.toByte(), 0x93.toByte()))
            write(0x94); write(f32c(4.0f)); write(0x94); write(ltee(11))
            write(f32c(0.775f)); write(f32c(0.225f)); write(lget(11)); write(byteArrayOf(0x8B.toByte(), 0x94.toByte(), 0x92.toByte(), 0x94.toByte()))
            write(lget(9)); write(0x94); write(lset(12))
            write(lget(2)); write(lget(6)); write(0x6A)
            write(lget(0)); write(0x45); write(byteArrayOf(0x04, VAL_F32.toByte()))
            write(f32c(0.0f)); write(0x05)
            write(lget(0)); write(lget(6)); write(0x6A); write(f32Load(0)); write(lget(10)); write(0x94)
            write(0x0B); write(lget(12)); write(0x92); write(f32Store(0))
            write(lget(3)); write(lget(6)); write(0x6A)
            write(lget(1)); write(0x45); write(byteArrayOf(0x04, VAL_F32.toByte()))
            write(f32c(0.0f)); write(0x05)
            write(lget(1)); write(lget(6)); write(0x6A); write(f32Load(0)); write(lget(10)); write(0x94)
            write(0x0B); write(lget(12)); write(0x92); write(f32Store(0))
            write(lget(7)); write(lget(8)); write(0x92); write(ltee(7))
            write(f32c(1.0f)); write(0x60); write(byteArrayOf(0x04, 0x40))
            write(lget(7)); write(f32c(2.0f)); write(0x93); write(lset(7)); write(0x0B)
            write(lget(5)); write(i32c(1)); write(0x6A); write(ltee(5))
            write(lget(4)); write(0x48); write(byteArrayOf(0x0D, 0x00)); write(0x0B)
            write(i32c(0)); write(lget(7)); write(f32Store(4)); write(0x0B)
        }.toByteArray()

        val codePayload = ByteArrayOutputStream().apply {
            write(u32(3))
            for (b in listOf(b0, b1, b2)) {
                write(u32(b.size)); write(b)
            }
        }.toByteArray()
        val codeSec = sec(10, codePayload)

        return ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))
            write(typeSec); write(funcSec); write(memSec); write(expSec); write(codeSec)
        }.toByteArray()
    }

    /** Returns the app's `dsp/` directory for User DSP `.wasm` files, creating it if needed. */
    fun dspDir(filesDir: File): File = File(filesDir, "dsp").apply { if (!exists()) mkdirs() }

    /** Lists `.wasm` files inside `filesDir/dsp/`. */
    fun listUserWasmFiles(filesDir: File): List<File> =
        dspDir(filesDir).listFiles { f -> f.isFile && f.extension.equals("wasm", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    /** Ensures a starter `demo_sine.wasm` exists in `filesDir/dsp/` for instant offline testing. */
    fun ensureDemoWasm(filesDir: File): File {
        val f = File(dspDir(filesDir), "demo_sine.wasm")
        if (!f.isFile || f.length() == 0L) {
            f.writeBytes(buildDemoSineWasm())
        }
        return f
    }

    fun validateAndTestNative(bytes: ByteArray, param0: Float = 0.5f, param1: Float = 0.8f): JSONObject {
        System.loadLibrary("rfmcore")
        return JSONObject(nativeValidateAndTestWasm(bytes, param0, param1))
    }

    fun neuralProcessBlockNative(model: Int, drive01: Float, bias01: Float, left: FloatArray, right: FloatArray? = null): Boolean {
        System.loadLibrary("rfmcore")
        return nativeNeuralProcessBlock(model, drive01, bias01, left, right)
    }

    @JvmStatic
    external fun nativeValidateAndTestWasm(bytes: ByteArray, param0: Float, param1: Float): String

    @JvmStatic
    external fun nativeNeuralProcessBlock(model: Int, drive01: Float, bias01: Float, left: FloatArray, right: FloatArray?): Boolean
}
