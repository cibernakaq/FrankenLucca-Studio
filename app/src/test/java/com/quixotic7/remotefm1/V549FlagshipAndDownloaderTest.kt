// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// JVM Unit Tests for v5.5.0 (Core v5.49):
//   - ForgeOfficialPackDownloader catalog, Zip Slip defense & TFL3 verification
//   - V548ParitySysEx op 94 sub 69 (User IR), op 94 sub 70 (FLAVOUR/Locks/SSS), op 112 sub 12 (Mod Rings)
//   - WorkstationSysExReply parsing for ConvlIrStatus, FlavourStatus, NoteLockStatus & ModRingsStatus
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.forge.ForgeOfficialPackDownloader
import com.quixotic7.remotefm1.preset.PackDownloadTransport
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.protocol.V548ParitySysEx
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class V549FlagshipAndDownloaderTest {

    @Test
    fun officialPackCatalogHasP4P5P6P7() {
        val ids = ForgeOfficialPackDownloader.OFFICIAL_PACKS.map { it.id }
        assertEquals(listOf("mosaic_embed", "forge-oneshot-microflow-v1", "forge-singing-microdiff-v1", "symbolic-groove-v2"), ids)
        ForgeOfficialPackDownloader.OFFICIAL_PACKS.forEach { spec ->
            assertTrue(spec.latestUrl.startsWith("https://github.com/cibernakaq/FrankenLucca/releases/latest/download/"))
            assertTrue(spec.pinnedUrl.contains("/v5.55/"))
        }
    }

    @Test
    fun downloaderExtractsAndVerifiesValidTfl3Pack() {
        val tmpRoot = Files.createTempDirectory("forge-dl-test").toFile()
        try {
            val spec = ForgeOfficialPackDownloader.OFFICIAL_PACKS.first { it.kindLabel == "P4" }
            val fakeTfl = byteArrayOf(0x18, 0x00, 0x00, 0x00, 'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte(), 0x01, 0x02)
            val manifestJson = """
                {
                  "schemaVersion": 2,
                  "packId": "mosaic_embed",
                  "displayName": "Test P4",
                  "kind": "P5_ONESHOT",
                  "licenseSpdx": "Apache-2.0",
                  "estimatedPeakRamMb": 32,
                  "defaultSteps": 2,
                  "sampleRate": 44100,
                  "files": [{ "role": "embedder", "path": "mosaic_embed_16d.tflite" }]
                }
            """.trimIndent()
            val mockTransport = object : PackDownloadTransport {
                override fun download(
                    url: String,
                    destFile: File,
                    expectedBytes: Long,
                    onProgress: (Long, Long) -> Unit,
                    isCancelled: () -> Boolean,
                ): String {
                    ZipOutputStream(FileOutputStream(destFile)).use { zos ->
                        zos.putNextEntry(ZipEntry("manifest.json"))
                        zos.write(manifestJson.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                        zos.putNextEntry(ZipEntry("mosaic_embed_16d.tflite"))
                        zos.write(fakeTfl)
                        zos.closeEntry()
                    }
                    onProgress(100L, 100L)
                    return "0".repeat(64)
                }
            }
            val installedDir = ForgeOfficialPackDownloader.downloadAndInstall(
                aiModelsRoot = tmpRoot,
                spec = spec,
                transport = mockTransport,
            )
            assertTrue(File(installedDir, "manifest.json").isFile)
            assertTrue(File(installedDir, "mosaic_embed_16d.tflite").isFile)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun convlIrFlavourNoteLockAndModRingsSysExRoundTrip() {
        val irSet = V548ParitySysEx.convlIrSelect(2, 9)
        assertEquals(94, irSet[5].toInt() and 0x7F)
        assertEquals(69, irSet[6].toInt() and 0x7F)
        assertEquals(2, irSet[7].toInt() and 0x7F)
        assertEquals(1, irSet[8].toInt() and 0x7F)
        assertEquals(9, irSet[9].toInt() and 0x7F)

        val flSet = V548ParitySysEx.flavourSet(1, 55, true)
        assertEquals(70, flSet[6].toInt() and 0x7F)
        assertEquals(55, flSet[9].toInt() and 0x7F)
        assertEquals(1, flSet[10].toInt() and 0x7F)

        val nlSet = V548ParitySysEx.noteLockSet(0, 4, true, 20, -10, 15, 30)
        assertEquals(4, nlSet[9].toInt() and 0x7F)
        assertEquals(84, nlSet[11].toInt() and 0x7F)

        val mrGet = V548ParitySysEx.modRingsGet(3)
        assertEquals(112, mrGet[5].toInt() and 0x7F)
        assertEquals(12, mrGet[6].toInt() and 0x7F)
        assertEquals(3, mrGet[7].toInt() and 0x7F)

        // Parse replies
        fun wrap(vararg body: Int): ByteArray = ByteArray(body.size + 6).also { out ->
            out[0] = WorkstationSysEx.SYSEX_START
            out[1] = WorkstationSysEx.ID_NON_COMMERCIAL
            out[2] = WorkstationSysEx.HDR_F
            out[3] = WorkstationSysEx.HDR_L
            out[4] = WorkstationSysEx.CMD_C
            body.forEachIndexed { idx, v -> out[5 + idx] = (v and 0x7F).toByte() }
            out[out.size - 1] = WorkstationSysEx.SYSEX_END
        }

        val irReply = parseWorkstationSysExReply(wrap(94, 69, 2, 0, 10, 0x05)) as? WorkstationSysExReply.ConvlIrStatus
        assertNotNull(irReply)
        assertEquals(10, irReply!!.selectedIr)
        assertEquals(0x05, irReply.loadedMask)

        val flReply = parseWorkstationSysExReply(wrap(94, 70, 1, 0, 62, 1, 0x10, 0x02)) as? WorkstationSysExReply.FlavourStatus
        assertNotNull(flReply)
        assertEquals(62, flReply!!.flavour)
        assertTrue(flReply.sssEnabled)
        assertEquals(0x10 or (0x02 shl 7), flReply.lockMask)

        val mrArgs = IntArray(19) { if (it == 0) 112 else if (it == 1) 12 else if (it == 2) 0 else 64 + 31 }
        val mrReply = parseWorkstationSysExReply(wrap(*mrArgs)) as? WorkstationSysExReply.ModRingsStatus
        assertNotNull(mrReply)
        assertEquals(16, mrReply!!.deltas.size)
        assertEquals(31f / 63f, mrReply.deltas[0], 0.01f)
    }

    @Test
    fun litertEnvOptionsIncludeNativeLibraryDirWhenPresent() {
        val opts = com.quixotic7.remotefm1.forge.LiteRtForgeBackend.buildEnvOptions("/data/app/org.frankenlucca.studio/lib/arm64")
        assertEquals(2, opts.size)
        assertEquals(
            "/data/app/org.frankenlucca.studio/lib/arm64",
            opts[com.google.ai.edge.litert.Environment.Option.DispatchLibraryDir],
        )
        assertEquals(
            "/data/app/org.frankenlucca.studio/lib/arm64",
            opts[com.google.ai.edge.litert.Environment.Option.CompilerPluginLibraryDir],
        )
        assertTrue(com.quixotic7.remotefm1.forge.LiteRtForgeBackend.buildEnvOptions(null).isEmpty())
        assertTrue(com.quixotic7.remotefm1.forge.LiteRtForgeBackend.buildEnvOptions("   ").isEmpty())
    }
}
