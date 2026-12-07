// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quixotic7.remotefm1.ai.HexagonQnnRunner
import com.quixotic7.remotefm1.dsp.UserDspNative
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class UserDspAndNeuralInstrumentedTest {

    @Test
    fun userDspDemoSineExecutesInWasm3AndRejectsMalformed() {
        val wasm = UserDspNative.buildDemoSineWasm()
        val res = UserDspNative.validateAndTestNative(wasm, 0.5f, 0.9f)
        assertTrue("Expected wasm3 execution ok: $res", res.optBoolean("ok"))
        assertFalse(res.optBoolean("trapped"))
        assertTrue("Expected audible RMS from demo_sine: $res", res.optDouble("rms", 0.0) > 0.05)

        val bad = UserDspNative.validateAndTestNative(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 1, 0, 0, 0), 0.5f, 0.5f)
        assertFalse(bad.optBoolean("ok"))
    }

    @Test
    fun rtNeuralInsertProcessesTubeAndTapeWithoutNaN() {
        val n = 128
        val left = FloatArray(n) { i -> 0.6f * sin(i * 0.15f) }
        val right = FloatArray(n) { i -> 0.6f * sin(i * 0.15f) }
        UserDspNative.neuralProcessBlockNative(model = 1, drive01 = 0.7f, bias01 = 0.55f, left = left, right = right)
        assertTrue(left.all { it.isFinite() })
        assertTrue(right.all { it.isFinite() })
        assertTrue(left.any { kotlin.math.abs(it) > 0.01f })

        UserDspNative.neuralProcessBlockNative(model = 2, drive01 = 0.8f, bias01 = 0.50f, left = left, right = right)
        assertTrue(left.all { it.isFinite() })
        assertTrue(right.all { it.isFinite() })

        for (modelId in 3..4) {
            UserDspNative.neuralProcessBlockNative(model = modelId, drive01 = 0.75f, bias01 = 0.52f, left = left, right = right)
            assertTrue(left.all { it.isFinite() })
            assertTrue(right.all { it.isFinite() })
        }
    }

    @Test
    fun hexagonQnnRunnerInitializesTfliteAssetAndGeneratesBoundedWt32() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val tag = HexagonQnnRunner.shared.initialize(ctx)
        assertTrue("Unexpected backend tag: $tag", tag.isNotBlank())
        assertTrue(HexagonQnnRunner.shared.loadedModelChecksumHex?.length == 64)

        val out = HexagonQnnRunner.shared.generateNeuralWavetable32(
            modelId = 0,
            morph = 60,
            drive = 45,
            latent4 = floatArrayOf(0.3f, -0.2f, 0.4f, 0.1f),
            seed = 7,
        )
        assertTrue(out.nodes32.size == 32)
        assertTrue(out.nodes32.all { it.isFinite() && it in -1f..1f })
        assertTrue(out.nodes32.any { kotlin.math.abs(it) > 0.05f })
        assertTrue(out.modalAmps24.size == 24 && out.modalAmps24.all { it.isFinite() && it in 0f..1f })
        assertTrue(out.modalDecays24.size == 24 && out.modalDecays24.all { it.isFinite() && it in 0.05f..1f })
    }

    @Test
    fun userDspLoadsAndTriggersAll12ProceduralExamplesWithMidi() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

        // 1) All 12 curated procedural modules from assets/dsp/
        for (entry in UserDspNative.CURATED_PROCEDURAL_DSP) {
            val bytes = ctx.assets.open("dsp/${entry.fileName}").use { it.readBytes() }
            val res = UserDspNative.testWasmMidiNative(
                bytes = bytes,
                metaJson = "",
                note = 60,
                velocity = 110,
                pitchBend14 = 8192,
                cc1 = 64,
                frames = 2048,
            )
            assertTrue("${entry.fileName} failed: $res", res.optBoolean("ok"))
            assertEquals("${entry.fileName} ABI mismatch: $res", 0, res.optInt("abi", -1))
            assertFalse("${entry.fileName} trapped: $res", res.optBoolean("trapped"))
            assertTrue("${entry.fileName} midi_rx < 1: $res", res.optInt("midi_rx", 0) >= 1)
            val peak = res.optDouble("peak", 0.0)
            val rms = res.optDouble("rms", 0.0)
            val lastUs = res.optInt("last_us", Int.MAX_VALUE)
            assertTrue("${entry.fileName} peak out of range ($peak): $res", peak in 0.01..1.20)
            assertTrue("${entry.fileName} rms too low ($rms): $res", rms > 0.005)
            assertTrue("${entry.fileName} last_us >= 8000 ($lastUs): $res", lastUs < 8000)
        }

        // 2) Mock FAUST WASM module with env.sinf host import + JSON freq/gain/gate MIDI trigger
        val faustJson = """
            {
              "name": "MockFaustTone",
              "size": 32,
              "ui": [{
                "type": "vgroup",
                "label": "Synth",
                "items": [
                  {"type": "hslider", "label": "freq", "index": 0, "init": 440.0, "min": 20.0, "max": 2000.0},
                  {"type": "hslider", "label": "gain", "index": 1, "init": 0.5, "min": 0.0, "max": 1.0},
                  {"type": "button", "label": "gate", "index": 2, "init": 0.0, "min": 0.0, "max": 1.0}
                ]
              }]
            }
        """.trimIndent()
        val faustRes = UserDspNative.testWasmMidiNative(
            bytes = buildMockFaustSynthWasm(),
            metaJson = faustJson,
            note = 69,
            velocity = 120,
            pitchBend14 = 8192,
            cc1 = 64,
            frames = 1024,
        )
        assertTrue("Mock FAUST WASM failed: $faustRes", faustRes.optBoolean("ok"))
        assertEquals("Expected FAUST ABI (2): $faustRes", 2, faustRes.optInt("abi", -1))
        assertFalse(faustRes.optBoolean("trapped"))
        assertTrue("Mock FAUST midi_rx < 1: $faustRes", faustRes.optInt("midi_rx", 0) >= 1)
        assertTrue("Mock FAUST audible RMS expected: $faustRes", faustRes.optDouble("rms", 0.0) > 0.05)

        // 3) Mock HEAVY hvcc module with hv_mock_new / hv_process / hv_sendMessageToReceiverFFF
        val hvccRes = UserDspNative.testWasmMidiNative(
            bytes = buildMockHvccSynthWasm(),
            metaJson = "",
            note = 60,
            velocity = 110,
            pitchBend14 = 8192,
            cc1 = 64,
            frames = 1024,
        )
        assertTrue("Mock HEAVY hvcc failed: $hvccRes", hvccRes.optBoolean("ok"))
        assertEquals("Expected HEAVY ABI (1): $hvccRes", 1, hvccRes.optInt("abi", -1))
        assertFalse(hvccRes.optBoolean("trapped"))
        assertTrue("Mock HEAVY midi_rx < 1: $hvccRes", hvccRes.optInt("midi_rx", 0) >= 1)
        assertTrue("Mock HEAVY audible RMS expected: $hvccRes", hvccRes.optDouble("rms", 0.0) > 0.05)
    }

    private fun lebU32(n: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var v = n
        while (true) {
            val b = v and 0x7F
            v = v ushr 7
            if (v != 0) out.write(b or 0x80) else { out.write(b); break }
        }
        return out.toByteArray()
    }

    private fun lebS32(n: Int): ByteArray {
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

    private fun f32Le(v: Float): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array()
    private fun wasmSec(id: Int, payload: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        write(id); write(lebU32(payload.size)); write(payload)
    }.toByteArray()
    private fun wasmStr(s: String): ByteArray = s.toByteArray(Charsets.UTF_8).let { lebU32(it.size) + it }

    private fun buildMockFaustSynthWasm(): ByteArray {
        val i32 = 0x7F
        val f32 = 0x7D
        // Types:
        // 0: (f32) -> f32          [import env.sinf]
        // 1: () -> i32             [getSize]
        // 2: (i32) -> i32          [getNumInputs, getNumOutputs]
        // 3: (i32, i32) -> ()      [init]
        // 4: (i32, i32, f32) -> () [setParamValue]
        // 5: (i32, i32, i32, i32) -> () [compute]
        val typeSec = wasmSec(
            1,
            lebU32(6) +
                byteArrayOf(0x60, 1, f32.toByte(), 1, f32.toByte()) +
                byteArrayOf(0x60, 0, 1, i32.toByte()) +
                byteArrayOf(0x60, 1, i32.toByte(), 1, i32.toByte()) +
                byteArrayOf(0x60, 2, i32.toByte(), i32.toByte(), 0) +
                byteArrayOf(0x60, 3, i32.toByte(), i32.toByte(), f32.toByte(), 0) +
                byteArrayOf(0x60, 4, i32.toByte(), i32.toByte(), i32.toByte(), i32.toByte(), 0),
        )
        // Import func 0: env.sinf : type 0
        val impSec = wasmSec(2, lebU32(1) + wasmStr("env") + wasmStr("sinf") + byteArrayOf(0x00) + lebU32(0))
        // Defined funcs 1..6: getSize, getNumInputs, getNumOutputs, init, setParamValue, compute
        val funcSec = wasmSec(3, lebU32(6) + byteArrayOf(1, 2, 2, 3, 4, 5))
        // Memory: 2..4 pages
        val memSec = wasmSec(5, lebU32(1) + byteArrayOf(0x01) + lebU32(2) + lebU32(4))
        val expSec = wasmSec(
            7,
            ByteArrayOutputStream().apply {
                write(lebU32(8))
                write(wasmStr("memory")); write(0x02); write(lebU32(0))
                write(wasmStr("getSize")); write(0x00); write(lebU32(1))
                write(wasmStr("getNumInputs")); write(0x00); write(lebU32(2))
                write(wasmStr("getNumOutputs")); write(0x00); write(lebU32(3))
                write(wasmStr("init")); write(0x00); write(lebU32(4))
                write(wasmStr("setParamValue")); write(0x00); write(lebU32(5))
                write(wasmStr("compute")); write(0x00); write(lebU32(6))
                write(wasmStr("instanceInit")); write(0x00); write(lebU32(4))
            }.toByteArray(),
        )

        fun i32c(v: Int) = byteArrayOf(0x41) + lebS32(v)
        fun f32c(v: Float) = byteArrayOf(0x43) + f32Le(v)
        fun lget(i: Int) = byteArrayOf(0x20) + lebU32(i)
        fun lset(i: Int) = byteArrayOf(0x21) + lebU32(i)
        fun ltee(i: Int) = byteArrayOf(0x22) + lebU32(i)
        fun i32Load(off: Int) = byteArrayOf(0x28, 0x02) + lebU32(off)
        fun i32Store(off: Int) = byteArrayOf(0x36, 0x02) + lebU32(off)
        fun f32Load(off: Int) = byteArrayOf(0x2A, 0x02) + lebU32(off)
        fun f32Store(off: Int) = byteArrayOf(0x38, 0x02) + lebU32(off)

        // getSize() -> 32
        val bGetSize = byteArrayOf(0x00) + i32c(32) + byteArrayOf(0x0B)
        // getNumInputs(dsp) -> 0
        val bGetIn = byteArrayOf(0x00) + i32c(0) + byteArrayOf(0x0B)
        // getNumOutputs(dsp) -> 2
        val bGetOut = byteArrayOf(0x00) + i32c(2) + byteArrayOf(0x0B)
        // init(dsp, sr)
        val bInit = ByteArrayOutputStream().apply {
            write(0x00)
            write(lget(0)); write(lget(1)); write(i32Store(0))
            write(lget(0)); write(f32c(0.0f)); write(f32Store(4))
            write(lget(0)); write(f32c(440.0f)); write(f32Store(8))
            write(lget(0)); write(f32c(0.5f)); write(f32Store(12))
            write(lget(0)); write(f32c(0.0f)); write(f32Store(16))
            write(0x0B)
        }.toByteArray()
        // setParamValue(dsp, idx, val)
        val bSetParam = ByteArrayOutputStream().apply {
            write(0x00)
            // if idx == 0 -> [dsp+8]=val
            write(lget(1)); write(i32c(0)); write(0x46)
            write(byteArrayOf(0x04, 0x40)); write(lget(0)); write(lget(2)); write(f32Store(8)); write(0x0B)
            // if idx == 1 -> [dsp+12]=val
            write(lget(1)); write(i32c(1)); write(0x46)
            write(byteArrayOf(0x04, 0x40)); write(lget(0)); write(lget(2)); write(f32Store(12)); write(0x0B)
            // if idx == 2 -> [dsp+16]=val
            write(lget(1)); write(i32c(2)); write(0x46)
            write(byteArrayOf(0x04, 0x40)); write(lget(0)); write(lget(2)); write(f32Store(16)); write(0x0B)
            write(0x0B)
        }.toByteArray()
        // compute(dsp=0, count=1, inputs=2, outputs=3)
        // locals: 4..6 i32 (i, outL, outR), 7..10 f32 (phase, dphase, amp, sample)
        val bCompute = ByteArrayOutputStream().apply {
            write(lebU32(2))
            write(lebU32(3)); write(i32)
            write(lebU32(4)); write(f32)
            // if count <= 0 return
            write(lget(1)); write(i32c(0)); write(0x4C)
            write(byteArrayOf(0x04, 0x40, 0x0F, 0x0B))
            // outL = i32.load(outputs + 0), outR = i32.load(outputs + 4)
            write(lget(3)); write(i32Load(0)); write(lset(5))
            write(lget(3)); write(i32Load(4)); write(lset(6))
            // phase = f32.load(dsp + 4)
            write(lget(0)); write(f32Load(4)); write(lset(7))
            // dphase = f32.load(dsp + 8) / f32.convert_i32_s(i32.load(dsp + 0))
            write(lget(0)); write(f32Load(8))
            write(lget(0)); write(i32Load(0)); write(0xB2)
            write(0x95); write(lset(8))
            // amp = f32.load(dsp + 12) * f32.load(dsp + 16) * 0.5
            write(lget(0)); write(f32Load(12))
            write(lget(0)); write(f32Load(16)); write(0x94)
            write(f32c(0.5f)); write(0x94); write(lset(9))
            // i = 0
            write(i32c(0)); write(lset(4))
            // loop
            write(byteArrayOf(0x03, 0x40))
            // sample = amp * sinf(6.2831855f * phase)
            write(lget(9))
            write(f32c(6.2831855f)); write(lget(7)); write(0x94)
            write(0x10); write(lebU32(0)) // call func 0 (env.sinf)
            write(0x94); write(lset(10))
            // outL[i] = sample
            write(lget(5)); write(lget(4)); write(i32c(2)); write(0x74); write(0x6A)
            write(lget(10)); write(f32Store(0))
            // outR[i] = sample
            write(lget(6)); write(lget(4)); write(i32c(2)); write(0x74); write(0x6A)
            write(lget(10)); write(f32Store(0))
            // phase += dphase; if phase >= 1.0f phase -= 1.0f
            write(lget(7)); write(lget(8)); write(0x92); write(ltee(7))
            write(f32c(1.0f)); write(0x60)
            write(byteArrayOf(0x04, 0x40)); write(lget(7)); write(f32c(1.0f)); write(0x93); write(lset(7)); write(0x0B)
            // i++; if i < count br 0
            write(lget(4)); write(i32c(1)); write(0x6A); write(ltee(4))
            write(lget(1)); write(0x48); write(byteArrayOf(0x0D, 0x00))
            write(0x0B)
            // store phase
            write(lget(0)); write(lget(7)); write(f32Store(4))
            write(0x0B)
        }.toByteArray()

        val bodies = listOf(bGetSize, bGetIn, bGetOut, bInit, bSetParam, bCompute)
        val codeSec = wasmSec(
            10,
            ByteArrayOutputStream().apply {
                write(lebU32(bodies.size))
                for (b in bodies) {
                    write(lebU32(b.size)); write(b)
                }
            }.toByteArray(),
        )
        return ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))
            write(typeSec); write(impSec); write(funcSec); write(memSec); write(expSec); write(codeSec)
        }.toByteArray()
    }

    private fun buildMockHvccSynthWasm(): ByteArray {
        val i32 = 0x7F
        val f32 = 0x7D
        val f64 = 0x7C
        // Types:
        // 0: (f64) -> i32                      [hv_mock_new]
        // 1: (i32) -> i32                      [hv_getNumInputChannels, hv_getNumOutputChannels, hv_stringToHash]
        // 2: (i32, i32, f64, f32, f32, f32) -> () [hv_sendMessageToReceiverFFF]
        // 3: (i32, i32, i32, i32) -> i32       [hv_process]
        val typeSec = wasmSec(
            1,
            lebU32(4) +
                byteArrayOf(0x60, 1, f64.toByte(), 1, i32.toByte()) +
                byteArrayOf(0x60, 1, i32.toByte(), 1, i32.toByte()) +
                byteArrayOf(0x60, 6, i32.toByte(), i32.toByte(), f64.toByte(), f32.toByte(), f32.toByte(), f32.toByte(), 0) +
                byteArrayOf(0x60, 4, i32.toByte(), i32.toByte(), i32.toByte(), i32.toByte(), 1, i32.toByte()),
        )
        // Funcs 0..5: new, numIn, numOut, str2Hash, sendFFF, process
        val funcSec = wasmSec(3, lebU32(6) + byteArrayOf(0, 1, 1, 1, 2, 3))
        val memSec = wasmSec(5, lebU32(1) + byteArrayOf(0x01) + lebU32(2) + lebU32(4))
        val expSec = wasmSec(
            7,
            ByteArrayOutputStream().apply {
                write(lebU32(7))
                write(wasmStr("memory")); write(0x02); write(lebU32(0))
                write(wasmStr("hv_mock_new")); write(0x00); write(lebU32(0))
                write(wasmStr("hv_getNumInputChannels")); write(0x00); write(lebU32(1))
                write(wasmStr("hv_getNumOutputChannels")); write(0x00); write(lebU32(2))
                write(wasmStr("hv_stringToHash")); write(0x00); write(lebU32(3))
                write(wasmStr("hv_sendMessageToReceiverFFF")); write(0x00); write(lebU32(4))
                write(wasmStr("hv_process")); write(0x00); write(lebU32(5))
            }.toByteArray(),
        )

        fun i32c(v: Int) = byteArrayOf(0x41) + lebS32(v)
        fun f32c(v: Float) = byteArrayOf(0x43) + f32Le(v)
        fun lget(i: Int) = byteArrayOf(0x20) + lebU32(i)
        fun lset(i: Int) = byteArrayOf(0x21) + lebU32(i)
        fun ltee(i: Int) = byteArrayOf(0x22) + lebU32(i)
        fun i32Load(off: Int) = byteArrayOf(0x28, 0x02) + lebU32(off)
        fun i32Load8u(off: Int) = byteArrayOf(0x2D, 0x00) + lebU32(off)
        fun f32Load(off: Int) = byteArrayOf(0x2A, 0x02) + lebU32(off)
        fun f32Store(off: Int) = byteArrayOf(0x38, 0x02) + lebU32(off)

        // hv_mock_new(sr) -> 16
        val bNew = ByteArrayOutputStream().apply {
            write(0x00)
            write(i32c(16)); write(f32c(0.0f)); write(f32Store(0))
            write(i32c(20)); write(f32c(0.0f)); write(f32Store(0))
            write(i32c(16)); write(0x0B)
        }.toByteArray()
        val bNumIn = byteArrayOf(0x00) + i32c(0) + byteArrayOf(0x0B)
        val bNumOut = byteArrayOf(0x00) + i32c(2) + byteArrayOf(0x0B)
        // hv_stringToHash(strPtr): return i32.load8_u(strPtr + 5) ('n'=110 for __hv_notein)
        val bHash = ByteArrayOutputStream().apply {
            write(0x00)
            write(lget(0)); write(i32Load8u(5)); write(0x0B)
        }.toByteArray()
        // hv_sendMessageToReceiverFFF(ctx=0, hash=1, ts=2, f0=3, f1=4, f2=5)
        val bSendFFF = ByteArrayOutputStream().apply {
            write(0x00)
            // if hash == 110 ('n') && f1 > 0 -> mem[20] = 0.45f
            write(lget(1)); write(i32c(110)); write(0x46)
            write(byteArrayOf(0x04, 0x40))
            write(lget(4)); write(f32c(0.0f)); write(0x5E)
            write(byteArrayOf(0x04, 0x40)); write(i32c(20)); write(f32c(0.45f)); write(f32Store(0)); write(0x0B)
            write(0x0B)
            write(0x0B)
        }.toByteArray()
        // hv_process(ctx=0, inPtrs=1, outPtrs=2, nframes=3) -> nframes
        // locals: 4..6 i32 (i, outL, outR), 7..9 f32 (phase, amp, sample)
        val bProcess = ByteArrayOutputStream().apply {
            write(lebU32(2))
            write(lebU32(3)); write(i32)
            write(lebU32(3)); write(f32)
            write(lget(3)); write(i32c(0)); write(0x4C)
            write(byteArrayOf(0x04, 0x40)); write(i32c(0)); write(0x0F); write(0x0B)
            write(lget(2)); write(i32Load(0)); write(lset(5))
            write(lget(2)); write(i32Load(4)); write(lset(6))
            write(i32c(16)); write(f32Load(0)); write(lset(7))
            write(i32c(20)); write(f32Load(0)); write(lset(8))
            write(i32c(0)); write(lset(4))
            write(byteArrayOf(0x03, 0x40))
            // sample = (phase - 0.5f) * 2.0f * amp
            write(lget(7)); write(f32c(0.5f)); write(0x93)
            write(f32c(2.0f)); write(0x94)
            write(lget(8)); write(0x94); write(lset(9))
            write(lget(5)); write(lget(4)); write(i32c(2)); write(0x74); write(0x6A); write(lget(9)); write(f32Store(0))
            write(lget(6)); write(lget(4)); write(i32c(2)); write(0x74); write(0x6A); write(lget(9)); write(f32Store(0))
            write(lget(7)); write(f32c(0.01f)); write(0x92); write(ltee(7))
            write(f32c(1.0f)); write(0x60)
            write(byteArrayOf(0x04, 0x40)); write(lget(7)); write(f32c(1.0f)); write(0x93); write(lset(7)); write(0x0B)
            write(lget(4)); write(i32c(1)); write(0x6A); write(ltee(4))
            write(lget(3)); write(0x48); write(byteArrayOf(0x0D, 0x00)); write(0x0B)
            write(i32c(16)); write(lget(7)); write(f32Store(0))
            write(lget(3)); write(0x0B)
        }.toByteArray()

        val bodies = listOf(bNew, bNumIn, bNumOut, bHash, bSendFFF, bProcess)
        val codeSec = wasmSec(
            10,
            ByteArrayOutputStream().apply {
                write(lebU32(bodies.size))
                for (b in bodies) {
                    write(lebU32(b.size)); write(b)
                }
            }.toByteArray(),
        )
        return ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))
            write(typeSec); write(funcSec); write(memSec); write(expSec); write(codeSec)
        }.toByteArray()
    }
}
