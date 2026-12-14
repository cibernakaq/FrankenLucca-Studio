// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.dsp

import com.quixotic7.remotefm1.midi.MidiTarget
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserDspSafScannerTest {
    @Test
    fun sidecarJsonFileNameMatchesWasmStemCaseInsensitively() {
        assertEquals("reverb_hall.json", UserDspSafScanner.sidecarJsonFileName("Reverb_Hall.wasm"))
        assertEquals("my.synth.v2.json", UserDspSafScanner.sidecarJsonFileName("MY.Synth.v2.WASM"))
    }

    @Test
    fun mergeAndDeduplicatePrioritizesLocalOverSafAndShared() {
        val shared = UserDspSafScanner.ScannedWasmEntry(
            id = "SHARED:1",
            fileName = "AcidBass.wasm",
            displayName = "Acid Shared",
            source = UserDspSafScanner.WasmSource.SHARED_FS,
            abiTag = "FAUST WASM",
        )
        val saf = UserDspSafScanner.ScannedWasmEntry(
            id = "SAF:1",
            fileName = "acidbass.wasm",
            displayName = "Acid SAF",
            source = UserDspSafScanner.WasmSource.SAF,
            abiTag = "FAUST WASM",
        )
        val safUnique = UserDspSafScanner.ScannedWasmEntry(
            id = "SAF:2",
            fileName = "Granular.wasm",
            displayName = "Granular Cloud",
            source = UserDspSafScanner.WasmSource.SAF,
            abiTag = "HEAVY hvcc",
            hasMidi = true,
            ccCount = 3,
        )
        val local = UserDspSafScanner.ScannedWasmEntry(
            id = "LOCAL:1",
            fileName = "ACIDBASS.WASM",
            displayName = "Acid Local",
            source = UserDspSafScanner.WasmSource.LOCAL,
            abiTag = "FAUST WASM",
        )

        val merged = UserDspSafScanner.mergeAndDeduplicate(listOf(local), listOf(saf, safUnique), listOf(shared))
        assertEquals(2, merged.size)
        assertEquals("Acid Local", merged[0].displayName)
        assertEquals(UserDspSafScanner.WasmSource.LOCAL, merged[0].source)
        assertEquals("Granular Cloud", merged[1].displayName)
        assertEquals(UserDspSafScanner.WasmSource.SAF, merged[1].source)
        assertTrue(merged[1].hasMidi)
        assertEquals(3, merged[1].ccCount)
    }

    @Test
    fun parseStatusTelemetryExtractsVoicesMpeBendAndCcs() {
        val raw = JSONObject(
            """
            {
              "loaded": true,
              "last_us": 240,
              "max_us": 512,
              "midi_rx": 42,
              "active_voices": 6,
              "poly_voices": 16,
              "mpe_bend_range": 24,
              "trapped": false,
              "error": "",
              "param_ccs": [74, 71, -1, 1, -1, -1, 11, -1]
            }
            """.trimIndent()
        )
        val tele = UserDspSafScanner.parseStatusTelemetry(raw)
        assertEquals(240, tele.lastUs)
        assertEquals(512, tele.maxUs)
        assertEquals(42, tele.midiRx)
        assertEquals(6, tele.activeVoices)
        assertEquals(16, tele.polyVoices)
        assertEquals(24, tele.mpeBendRange)
        assertFalse(tele.trapped)
        assertEquals(listOf(74, 71, -1, 1, -1, -1, 11, -1), tele.paramCcs)
    }

    @Test
    fun udspMidiTargetsAreRegisteredForUniversalLearn() {
        for (i in 1..8) {
            val t = MidiTarget.named("UDSP$i")
            assertNotNull("Missing MidiTarget UDSP$i", t)
            assertTrue("UDSP$i should take encoder mode", t!!.takesMode)
        }
    }
}
