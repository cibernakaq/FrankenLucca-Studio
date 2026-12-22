// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.dsp.UserDspNative
import com.quixotic7.remotefm1.dsp.UserDspNative.VAL_F32
import com.quixotic7.remotefm1.dsp.UserDspNative.VAL_F64
import com.quixotic7.remotefm1.dsp.UserDspNative.VAL_I32
import com.quixotic7.remotefm1.dsp.UserDspNative.WasmDspAbi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class UserDspNativeAbiTest {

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

    private fun customSection(name: String, body: String): ByteArray =
        sec(0, str(name) + body.toByteArray(Charsets.UTF_8))

    private fun buildMinimalWasm(
        typeEntries: List<Pair<List<Int>, List<Int>>>,
        funcTypeIndices: List<Int>,
        exports: List<Pair<String, Pair<Int, Int>>>,
        customSections: List<Pair<String, String>> = emptyList(),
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
            write(u32Leb(1))
            write(0x00)
            write(u32Leb(2))
        }.toByteArray()

        val expPayload = ByteArrayOutputStream().apply {
            write(u32Leb(exports.size))
            for ((nm, kd) in exports) {
                write(str(nm))
                write(kd.first)
                write(u32Leb(kd.second))
            }
        }.toByteArray()

        val codePayload = ByteArrayOutputStream().apply {
            write(u32Leb(funcTypeIndices.size))
            repeat(funcTypeIndices.size) {
                // minimal body: 0 locals, end (0x0B) or unreachable (0x00, 0x0B)
                val body = byteArrayOf(0x00, 0x00, 0x0B)
                write(u32Leb(body.size))
                write(body)
            }
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))
            write(sec(1, typePayload))
            write(sec(3, funcPayload))
            write(sec(5, memPayload))
            write(sec(7, expPayload))
            write(sec(10, codePayload))
            for ((nm, body) in customSections) {
                write(customSection(nm, body))
            }
        }.toByteArray()
    }

    private fun resolveAssetsDspDir(): File {
        val candidates = listOf(
            File("src/main/assets/dsp"),
            File("app/src/main/assets/dsp"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate assets/dsp from ${File(".").absolutePath}")
    }

    @Test
    fun validateWasmAbiDetectsFeluccaWithMidiAndMeta() {
        val metaJson = """
            {"name":"TestModal","source":"c","midi":true,"params":[
              {"idx":0,"name":"Pitch","min":0,"max":1,"def":0.5,"cc":null},
              {"idx":1,"name":"Decay","min":0,"max":1,"def":0.35,"cc":74},
              {"idx":2,"name":"Drive","min":0,"max":1,"def":0.25,"cc":null},
              {"idx":3,"name":"Mix","min":0,"max":1,"def":1.0,"cc":null}
            ]}
        """.trimIndent()
        val wasm = buildMinimalWasm(
            typeEntries = listOf(
                listOf(VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_F32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_I32) to emptyList(),
            ),
            funcTypeIndices = listOf(0, 1, 2, 3),
            exports = listOf(
                "memory" to (2 to 0),
                "fl_dsp_init" to (0 to 0),
                "fl_dsp_set_param" to (0 to 1),
                "fl_dsp_process" to (0 to 2),
                "fl_dsp_midi" to (0 to 3),
            ),
            customSections = listOf(".felucca_meta" to metaJson),
        )

        val extracted = UserDspNative.extractCustomSection(wasm, ".felucca_meta")
        assertEquals(metaJson, extracted)
        assertNull(UserDspNative.extractCustomSection(wasm, ".missing"))

        val report = UserDspNative.validateWasmAbi(wasm)
        assertTrue("Expected FELUCCA ABI ok: ${report.errors}", report.ok)
        assertEquals(WasmDspAbi.FELUCCA, report.abi)
        assertTrue(report.hasMidi)
        assertTrue(report.memoryExported)
        assertEquals("TestModal", report.meta.name)
        assertEquals(4, report.meta.params.size)
        assertEquals("Decay", report.meta.params[1].name)
        assertEquals(74, report.meta.params[1].cc)
    }

    @Test
    fun validateWasmAbiDetectsHvccHeavy() {
        val wasm = buildMinimalWasm(
            typeEntries = listOf(
                listOf(VAL_F64) to listOf(VAL_I32),
                listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32) to listOf(VAL_I32),
                listOf(VAL_I32, VAL_I32, VAL_F64, VAL_I32, VAL_I32) to listOf(VAL_I32),
            ),
            funcTypeIndices = listOf(0, 1, 2),
            exports = listOf(
                "memory" to (2 to 0),
                "hv_pd_synth_new" to (0 to 0),
                "hv_process" to (0 to 1),
                "hv_sendMessageToReceiverV" to (0 to 2),
            ),
        )

        val report = UserDspNative.validateWasmAbi(wasm)
        assertTrue("Expected HEAVY hvcc ABI ok: ${report.errors}", report.ok)
        assertEquals(WasmDspAbi.HVCC_HEAVY, report.abi)
        assertTrue(report.hasMidi)
        assertTrue(report.memoryExported)
    }

    @Test
    fun validateWasmAbiDetectsFaustWasmAndParsesFaustUiJson() {
        val faustJson = """
            {
              "name": "FaustLead",
              "size": 128,
              "ui": [
                {
                  "type": "vgroup",
                  "label": "FaustLead",
                  "items": [
                    {"type": "hslider", "label": "freq", "address": "/FaustLead/freq", "index": 0, "init": 440.0, "min": 20.0, "max": 2000.0},
                    {"type": "hslider", "label": "gain", "address": "/FaustLead/gain", "index": 1, "init": 0.5, "min": 0.0, "max": 1.0},
                    {"type": "button", "label": "gate", "address": "/FaustLead/gate", "index": 2, "init": 0.0, "min": 0.0, "max": 1.0},
                    {"type": "hslider", "label": "Cutoff", "address": "/FaustLead/Cutoff", "index": 3, "init": 1100.0, "min": 100.0, "max": 2100.0, "meta": [{"midi": "ctrl 74"}]},
                    {"type": "hslider", "label": "Reso", "address": "/FaustLead/Reso", "index": 4, "init": 0.25, "min": 0.0, "max": 1.0}
                  ]
                }
              ]
            }
        """.trimIndent()

        val wasm = buildMinimalWasm(
            typeEntries = listOf(
                listOf(VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList(),
                listOf(VAL_I32, VAL_I32, VAL_F32) to emptyList(),
            ),
            funcTypeIndices = listOf(0, 1, 2),
            exports = listOf(
                "memory" to (2 to 0),
                "init" to (0 to 0),
                "compute" to (0 to 1),
                "setParamValue" to (0 to 2),
            ),
        )

        val report = UserDspNative.validateWasmAbi(wasm, faustJson)
        assertTrue("Expected FAUST WASM ABI ok: ${report.errors}", report.ok)
        assertEquals(WasmDspAbi.FAUST_WASM, report.abi)
        assertTrue(report.hasMidi)
        assertEquals("FaustLead", report.meta.name)
        assertEquals("faust", report.meta.source)
        assertEquals(2, report.meta.params.size)
        assertEquals("Cutoff", report.meta.params[0].name)
        assertEquals(3, report.meta.params[0].idx)
        assertEquals(74, report.meta.params[0].cc)
        assertEquals(0.5f, report.meta.params[0].default01, 0.01f)
        assertEquals("Reso", report.meta.params[1].name)
    }

    @Test
    fun allBundledAssetWasmFilesPassAbiValidationAndExposeNamedParams() {
        val dspDir = resolveAssetsDspDir()
        assertEquals(25, UserDspNative.CURATED_DSP_MODULES.size)
        assertEquals(12, UserDspNative.CURATED_PROCEDURAL_DSP.size)
        assertEquals(8, UserDspNative.CURATED_FAUST_DSP.size)
        assertEquals(4, UserDspNative.CURATED_PLUGDATA_DSP.size)
        val faustFiles = UserDspNative.CURATED_FAUST_DSP.map { it.fileName }.toSet()
        val plugdataFiles = UserDspNative.CURATED_PLUGDATA_DSP.map { it.fileName }.toSet()

        for (entry in UserDspNative.CURATED_DSP_MODULES) {
            val file = File(dspDir, entry.fileName)
            assertTrue("Missing asset ${file.absolutePath}", file.isFile)
            val bytes = file.readBytes()
            val sidecarFile = File(dspDir, entry.fileName.removeSuffix(".wasm") + ".json")
            val sidecarJson = if (sidecarFile.isFile) sidecarFile.readText() else null
            val report = UserDspNative.validateWasmAbi(bytes, sidecarJson)
            assertTrue("Asset ${entry.fileName} failed validation: ${report.errors}", report.ok)
            val wantAbi = when (entry.fileName) {
                in faustFiles -> WasmDspAbi.FAUST_WASM
                in plugdataFiles -> WasmDspAbi.HVCC_HEAVY
                else -> WasmDspAbi.FELUCCA
            }
            assertEquals("Expected $wantAbi for ${entry.fileName}", wantAbi, report.abi)
            assertTrue(report.memoryExported)
            if (entry.fileName !in plugdataFiles) {
                assertNotNull(UserDspNative.extractCustomSection(bytes, ".felucca_meta"))
            }
            assertTrue(
                "Expected non-blank param names for ${entry.fileName}",
                report.meta.params.all { it.name.isNotBlank() },
            )
            if (entry.fileName == "demo_sine.wasm" || entry.fileName in faustFiles || entry.fileName in plugdataFiles) {
                assertTrue("Expected >= 3 params for ${entry.fileName}", report.meta.params.size >= 3)
                if (entry.fileName in faustFiles) {
                    assertTrue("Expected MIDI support on ${entry.fileName}", report.hasMidi)
                }
            } else {
                assertTrue(
                    "Expected >= 4 params for ${entry.fileName}, got ${report.meta.params.size}",
                    report.meta.params.size >= 4,
                )
                assertTrue("Expected MIDI support on ${entry.fileName}", report.hasMidi)
            }
        }
    }

    @Test
    fun importAndSharedDirectoryScannerDeduplicateByName() {
        val filesDir = Files.createTempDirectory("rfm_user_dsp_files").toFile()
        val sharedDir = Files.createTempDirectory("rfm_shared_dsp_files").toFile()
        try {
            val demoBytes = UserDspNative.buildDemoSineWasm()
            val imported = UserDspNative.importWasmToDspDir(filesDir, "custom_fx.wasm", demoBytes, "{\"name\":\"CustomFX\"}")
            assertTrue(imported.isFile)
            assertEquals("{\"name\":\"CustomFX\"}", UserDspNative.readSidecarJson(imported))

            // Same filename in sharedDir should be shadowed by filesDir/dsp/, while unique file is included
            File(sharedDir, "custom_fx.wasm").writeBytes(demoBytes)
            File(sharedDir, "external_faust.wasm").writeBytes(demoBytes)

            val merged = UserDspNative.listAllUserWasmFiles(filesDir, sharedDir)
            assertEquals(listOf("custom_fx.wasm", "external_faust.wasm"), merged.map { it.name })
            assertEquals(imported.absolutePath, merged[0].absolutePath)

            // Non-existent shared dir returns empty cleanly
            assertTrue(UserDspNative.listSharedDspWasmFiles(File(sharedDir, "does_not_exist")).isEmpty())
        } finally {
            filesDir.deleteRecursively()
            sharedDir.deleteRecursively()
        }
    }
}
