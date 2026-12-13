// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.dsp

import com.quixotic7.remotefm1.dsp.UserDspNative.VAL_F32
import com.quixotic7.remotefm1.dsp.UserDspNative.VAL_I32
import com.quixotic7.remotefm1.dsp.UserDspNative.WasmDspAbi
import com.quixotic7.remotefm1.ui.faceplate.ButtonNames
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelEngine
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.UserDspUiState
import com.quixotic7.remotefm1.ui.faceplate.WorkstationMidiTargets
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class UserDspWasmMidiMpeTest {

    private fun u32Leb(n: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var v = n
        while (true) {
            val b = v and 0x7F
            v = v ushr 7
            if (v != 0) out.write(b or 0x80) else { out.write(b); break }
        }
        return out.toByteArray()
    }

    private fun sec(id: Int, payload: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        write(id); write(u32Leb(payload.size)); write(payload)
    }.toByteArray()

    private fun str(s: String): ByteArray = s.toByteArray(Charsets.UTF_8).let { u32Leb(it.size) + it }

    private fun buildMinimalWasm(
        typeEntries: List<Pair<List<Int>, List<Int>>>,
        funcTypeIndices: List<Int>,
        exports: List<Pair<String, Pair<Int, Int>>>,
    ): ByteArray {
        val typePayload = ByteArrayOutputStream().apply {
            write(u32Leb(typeEntries.size))
            for ((params, rets) in typeEntries) {
                write(0x60)
                write(u32Leb(params.size))
                for (p in params) write(p)
                write(u32Leb(rets.size))
                for (r in rets) write(r)
            }
        }.toByteArray()

        val funcPayload = ByteArrayOutputStream().apply {
            write(u32Leb(funcTypeIndices.size))
            for (ti in funcTypeIndices) write(u32Leb(ti))
        }.toByteArray()

        val memPayload = ByteArrayOutputStream().apply {
            write(u32Leb(1)); write(0x00); write(u32Leb(2))
        }.toByteArray()

        val expPayload = ByteArrayOutputStream().apply {
            write(u32Leb(exports.size))
            for ((nm, kd) in exports) {
                write(str(nm)); write(kd.first); write(u32Leb(kd.second))
            }
        }.toByteArray()

        val codePayload = ByteArrayOutputStream().apply {
            write(u32Leb(funcTypeIndices.size))
            repeat(funcTypeIndices.size) {
                val body = byteArrayOf(0x00, 0x0B)
                write(u32Leb(body.size)); write(body)
            }
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))
            write(sec(1, typePayload))
            write(sec(3, funcPayload))
            write(sec(5, memPayload))
            write(sec(7, expPayload))
            write(sec(10, codePayload))
        }.toByteArray()
    }

    private class RecordingEngine : PanelEngine {
        val paramCalls = mutableListOf<Pair<Int, Float>>()
        val midiMsgs = mutableListOf<ByteArray>()
        val sysexMsgs = mutableListOf<ByteArray>()

        override fun event(type: Int, index: Int, value: Int): Boolean = true
        override fun matrixButton(label: Int): Int = -1
        override fun matrixEncoder(role: Int): Int = -1
        override fun panel(out: IntArray): Int = 0
        override fun preview(have: Int, buf: ByteBuffer): Int = 0
        override val buttonNamesGen: Int = 1
        override fun buttonNames(): ButtonNames = ButtonNames.STANDARD

        override fun midiIn(bytes: ByteArray, toFirmware: Boolean) {
            midiMsgs.add(bytes.copyOf())
        }

        override fun sysexIn(bytes: ByteArray): Boolean {
            sysexMsgs.add(bytes.copyOf())
            return false // avoid scheduling telemPoller timers in pure JVM test
        }

        override fun userDspSetParam(idx: Int, v01: Float) {
            paramCalls.add(idx to v01)
        }
    }

    private fun allocateFeedWithHost(host: PanelEngine): PanelFeed {
        val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as sun.misc.Unsafe
        val feed = unsafe.allocateInstance(PanelFeed::class.java) as PanelFeed
        val hostField = PanelFeed::class.java.getDeclaredField("host")
        hostField.isAccessible = true
        hostField.set(feed, host)
        return feed
    }

    @Test
    fun udspMidiLearnTargetsAreRegisteredAndDispatchToNativeAndFirmware() {
        assertEquals(8, WorkstationMidiTargets.USER_DSP_PARAMS.size)
        for (i in 0..7) {
            val id = WorkstationMidiTargets.userDspTargetId(i)
            assertEquals("UDSP${i + 1}", id)
            assertTrue(id in WorkstationMidiTargets.ALL_EXTENDED)
            assertTrue(WorkstationMidiTargets.isExtendedTarget(id.lowercase()))
        }

        val engine = RecordingEngine()
        val feed = allocateFeedWithHost(engine)
        val ui = FaceplateUi()
        ui.optimisticPartSelect(2)

        val observedNative = mutableListOf<Pair<Int, Float>>()
        val prevCb = UserDspNative.onParamChanged
        UserDspNative.onParamChanged = { idx, v01 -> observedNative.add(idx to v01) }
        try {
            // Absolute CC -> UDSP4 (index 3)
            assertTrue(ui.dispatchExtendedMidiTarget("UDSP4", 100, true, feed, isEncoder = false))
            assertEquals(100, ui.v100UserDsp.params[3])
            assertEquals(1, engine.paramCalls.size)
            assertEquals(3, engine.paramCalls[0].first)
            assertEquals(100f / 127f, engine.paramCalls[0].second, 1e-4f)
            assertEquals(1, observedNative.size)
            assertEquals(3, observedNative[0].first)
            assertArrayEquals(
                WorkstationSysEx.userDspSetParam(2, 3, 100, ui.v100UserDsp.mode),
                engine.sysexMsgs.single(),
            )

            // Relative encoder -> UDSP4 (+3 detents -> +6)
            assertTrue(ui.dispatchExtendedMidiTarget("UDSP4", 3, true, feed, isEncoder = true))
            assertEquals(106, ui.v100UserDsp.params[3])
            assertEquals(106f / 127f, engine.paramCalls.last().second, 1e-4f)
        } finally {
            UserDspNative.onParamChanged = prevCb
        }
    }

    @Test
    fun channelModesResolveAllActiveCh1To16AndMpeAndRouteExtendedControls() {
        assertEquals(0, UserDspUiState.CHANNEL_ALL)
        assertEquals(17, UserDspUiState.CHANNEL_MPE)
        assertEquals(18, UserDspUiState.CHANNEL_ACTIVE)
        assertEquals(UserDspNative.CHANNEL_ACTIVE, UserDspUiState.CHANNEL_ACTIVE)

        assertEquals(2, UserDspUiState.resolveEffectiveMidiChannel0(UserDspUiState.CHANNEL_ACTIVE, 2))
        assertEquals(9, UserDspUiState.resolveEffectiveMidiChannel0(10, 0))
        assertEquals("ALL", UserDspUiState.formatChannelLabel(UserDspUiState.CHANNEL_ALL, 1))
        assertEquals("MPE", UserDspUiState.formatChannelLabel(UserDspUiState.CHANNEL_MPE, 1))
        assertEquals("CH 12", UserDspUiState.formatChannelLabel(12, 1))
        assertTrue(UserDspUiState.formatChannelLabel(UserDspUiState.CHANNEL_ACTIVE, 2).contains("T3"))

        val engine = RecordingEngine()
        val feed = allocateFeedWithHost(engine)
        val ui = FaceplateUi()
        ui.optimisticPartSelect(1)
        ui.v100UserDsp = UserDspUiState(loadedName = "custom_synth.wasm", channelMode = 11)

        // PAD1 and M1 follow pinned CH 11 (ch0 = 10) when module is loaded & pinned
        assertTrue(ui.dispatchExtendedMidiTarget("PAD1", 110, true, feed))
        assertArrayEquals(byteArrayOf((0x90 or 10).toByte(), 36, 110), engine.midiMsgs.last())

        assertTrue(ui.dispatchExtendedMidiTarget("M1", 90, true, feed))
        assertArrayEquals(byteArrayOf((0xB0 or 10).toByte(), 56, 90), engine.midiMsgs.last())

        // ACTIVE mode follows activePart (track 2 -> ch0 = 1)
        ui.v100UserDsp = ui.v100UserDsp.copy(channelMode = UserDspUiState.CHANNEL_ACTIVE)
        assertTrue(ui.dispatchExtendedMidiTarget("PAD2", 100, true, feed))
        assertArrayEquals(byteArrayOf((0x90 or 1).toByte(), 37, 100), engine.midiMsgs.last())
    }

    @Test
    fun validatorDetectsFeluccaTransportExportAndFaustClockChanpressMetadata() {
        val feluccaWithTransport = buildMinimalWasm(
            typeEntries = listOf(
                listOf(VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_F32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_F32, VAL_I32, VAL_F32) to emptyList(),
            ),
            funcTypeIndices = listOf(0, 1, 2, 3, 4),
            exports = listOf(
                "memory" to (2 to 0),
                "fl_dsp_init" to (0 to 0),
                "fl_dsp_set_param" to (0 to 1),
                "fl_dsp_process" to (0 to 2),
                "fl_dsp_midi" to (0 to 3),
                "fl_dsp_transport" to (0 to 4),
            ),
        )
        val okReport = UserDspNative.validateWasmAbi(feluccaWithTransport)
        assertTrue(okReport.ok)
        assertEquals(WasmDspAbi.FELUCCA, okReport.abi)
        assertTrue(okReport.hasMidi)
        assertTrue(okReport.hasTransport)

        val badTransport = buildMinimalWasm(
            typeEntries = listOf(
                listOf(VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_F32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_I32) to emptyList(), // wrong fl_dsp_transport signature
            ),
            funcTypeIndices = listOf(0, 1, 2, 3),
            exports = listOf(
                "memory" to (2 to 0),
                "fl_dsp_init" to (0 to 0),
                "fl_dsp_set_param" to (0 to 1),
                "fl_dsp_process" to (0 to 2),
                "fl_dsp_transport" to (0 to 3),
            ),
        )
        val badReport = UserDspNative.validateWasmAbi(badTransport)
        assertFalse(badReport.ok)
        assertTrue(badReport.errors.any { "fl_dsp_transport" in it })

        // Faust WASM with clock + chanpress metadata in sidecar JSON
        val faustWasm = buildMinimalWasm(
            typeEntries = listOf(
                listOf(VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_F32) to emptyList(),
                listOf(VAL_I32) to listOf(VAL_I32),
            ),
            funcTypeIndices = listOf(0, 1, 2, 3, 3),
            exports = listOf(
                "memory" to (2 to 0),
                "init" to (0 to 0),
                "compute" to (0 to 1),
                "setParamValue" to (0 to 2),
                "getNumInputs" to (0 to 3),
                "getNumOutputs" to (0 to 4),
            ),
        )
        val faustMeta = """
            {
              "name": "ClockedMpePatch",
              "ui": [{
                "type": "vgroup",
                "label": "Main",
                "items": [
                  {"type": "button", "label": "SyncPulse", "index": 0, "meta": [{"midi": "clock"}]},
                  {"type": "hslider", "label": "Pressure", "index": 1, "min": 0, "max": 1, "init": 0, "meta": [{"midi": "chanpress"}]}
                ]
              }]
            }
        """.trimIndent()
        val faustReport = UserDspNative.validateWasmAbi(faustWasm, faustMeta)
        assertTrue(faustReport.ok)
        assertEquals(WasmDspAbi.FAUST_WASM, faustReport.abi)
        assertTrue(faustReport.hasMidi)
    }
}
