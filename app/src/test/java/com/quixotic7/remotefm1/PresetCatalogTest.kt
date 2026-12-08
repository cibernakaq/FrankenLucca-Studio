// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.folder.FileRemoteFolder
import com.quixotic7.remotefm1.folder.Fs
import com.quixotic7.remotefm1.preset.ApplyMethod
import com.quixotic7.remotefm1.preset.BundledDataPackInstaller
import com.quixotic7.remotefm1.preset.Cat2
import com.quixotic7.remotefm1.preset.CatalogPreset
import com.quixotic7.remotefm1.preset.FxpImporter
import com.quixotic7.remotefm1.preset.InMemoryFavoritesStore
import com.quixotic7.remotefm1.preset.PackDownloadTransport
import com.quixotic7.remotefm1.preset.PackInstallState
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSource
import com.quixotic7.remotefm1.preset.PresetSysExReply
import com.quixotic7.remotefm1.preset.SourceFilter
import com.quixotic7.remotefm1.preset.VirtualSurgeFile
import com.quixotic7.remotefm1.preset.WavetableResolver
import com.quixotic7.remotefm1.preset.WorkstationEngineFamily
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.sin

class PresetCatalogTest {

    private fun packAssetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/packs/$name"),
            File("app/src/main/assets/packs/$name"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Missing test asset packs/$name from cwd=${File("").absolutePath}")
    }

    private fun makeSineVawt(waveSize: Int = 64, waveCount: Int = 2, harm: Int = 1): ByteArray {
        val frames = List(waveCount) { f ->
            ShortArray(waveSize) { i ->
                val phase = 2.0 * Math.PI * (i * (f + harm)) / waveSize
                (sin(phase) * 26000.0).toInt().toShort()
            }
        }
        return WavetableResolver.buildVawtInt16(frames)
    }

    private fun makeSampleFxpXml(
        name: String = "Test Brass",
        author: String = "UnitAuthor",
        category: String = "Brass",
        wtName: String = "Sawtooth_Window",
    ): ByteArray = """
        <?xml version="1.0" encoding="UTF-8"?>
        <patch revision="16">
          <meta name="$name" author="$author" category="$category" comment="Test fxp patch" />
          <parameters>
            <scene_mode type="0" value="0" />
            <a_osc1_type type="0" value="2" wt_name="$wtName" />
            <a_level_o1 type="2" value="0.85" />
            <a_mute_o1 type="1" value="0" />
            <a_filter1_type type="0" value="1" />
            <a_filter1_cutoff type="2" value="12.0" />
          </parameters>
        </patch>
    """.trimIndent().toByteArray(Charsets.UTF_8)

    private fun makeUlp1Bytes(engine: Int, cat1: Int, name: String): ByteArray {
        val rec = ByteArray(80)
        "ULP1".toByteArray(Charsets.US_ASCII).copyInto(rec, 0)
        rec[4] = engine.toByte()
        rec[5] = ((cat1 and 0x0F) shl 1).toByte()
        val ascii = name.uppercase().toByteArray(Charsets.US_ASCII)
        ascii.copyInto(rec, 68, 0, minOf(12, ascii.size))
        return rec
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    @Test
    fun loadsFactory70EnginesAndSurgeBase641PresetsWithRealUlb2Banks() {
        val catalog = PresetCatalog(favoritesStore = InMemoryFavoritesStore())

        val factoryCount = catalog.loadFactoryCatalogJson(packAssetFile("factory_catalog.json").readText(Charsets.UTF_8))
        val surgeCount = catalog.loadSurgeCatalogJson(packAssetFile("surge_catalog.json").readText(Charsets.UTF_8))

        assertEquals(70, catalog.engines.value.size)
        assertEquals(2081, factoryCount)
        assertEquals(641, surgeCount)
        assertEquals(2081 + 641, catalog.presets.value.size)

        // All 6 Workstation families must be represented across the 70 engines
        val familiesPresent = catalog.engines.value.map { it.family }.toSet()
        assertEquals(WorkstationEngineFamily.entries.toSet(), familiesPresent)

        // Verify newest 70-engine additions (MOSAIC 68, ATTRACTOR 69, SPECTRA 70) and P600 255 presets
        val engineIds = catalog.engines.value.map { it.id }.toSet()
        assertTrue(68 in engineIds && 69 in engineIds && 70 in engineIds)
        assertEquals(255, catalog.filter(source = SourceFilter.FACTORY, engineId = 48).size)

        // Extract and verify real ULB2 bank records from felucca_unleashed-surge_data_pack.zip
        val baseZip = packAssetFile("felucca_unleashed-surge_data_pack.zip")
        var bassBankBytes: ByteArray? = null
        ZipFile(baseZip).use { zf ->
            bassBankBytes = zf.getInputStream(zf.getEntry("presets/SX_BASSES.u2p")).readBytes()
        }
        val bank = bassBankBytes!!
        val records = PresetCatalog.extractUlb2Records(bank)
        assertEquals(59, records.size)

        val parsedFromBank = catalog.parsePresetContainerBytes("SX_BASSES.u2p", bank, PresetSource.SURGE_BASE)
        assertEquals(59, parsedFromBank.size)
        assertEquals("Attacky", parsedFromBank[0].name)
        assertEquals("Claes", parsedFromBank[0].author)
        assertEquals(Cat2.BASS, parsedFromBank[0].cat2)
        assertEquals(53, parsedFromBank[0].engineId)
        assertTrue(parsedFromBank[1].wtRefs.any { it.contains("Sawtooth_Window", ignoreCase = true) })

        val decoded1 = FxpImporter.decodeUlp2(records[1])
        assertEquals(53, decoded1.engineId)
        assertTrue("WTBL" in decoded1.chunks)
        assertTrue("SX2P" in decoded1.chunks)

        // Verify ULB1 / ULP1 binary container parsing too
        val ulb1 = ByteArrayOutputStream().apply {
            write("ULB1".toByteArray(Charsets.US_ASCII))
            val hdr = ByteArray(4)
            ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN).putShort(0, 2).putShort(2, 80)
            write(hdr)
            write(makeUlp1Bytes(engine = 0, cat1 = 1, name = "USER BASS"))
            write(makeUlp1Bytes(engine = 12, cat1 = 2, name = "USER FM LD"))
        }.toByteArray()
        val parsedUlb1 = catalog.parsePresetContainerBytes("MY_BANK.u1p", ulb1, PresetSource.USER)
        assertEquals(2, parsedUlb1.size)
        assertEquals("USER BASS", parsedUlb1[0].name)
        assertEquals(Cat2.BASS, parsedUlb1[0].cat2)
        assertEquals(0, parsedUlb1[0].engineId)
        assertEquals("USER FM LD", parsedUlb1[1].name)
        assertEquals(Cat2.LEAD, parsedUlb1[1].cat2)
        assertEquals(12, parsedUlb1[1].engineId)
    }

    @Test
    fun filteringQualifiersCountsFavoritesAndStepAdjacentWorkEndToEnd() {
        val favStore = InMemoryFavoritesStore()
        val catalog = PresetCatalog(favoritesStore = favStore)
        catalog.loadFactoryCatalogJson(packAssetFile("factory_catalog.json").readText(Charsets.UTF_8))
        catalog.loadSurgeCatalogJson(packAssetFile("surge_catalog.json").readText(Charsets.UTF_8))

        // Surge XT qualifiers: AUTH=, CAT=, ENG=, TAG=
        val evilDragonFx = catalog.filter(source = SourceFilter.SURGE, query = "AUTH=EvilDragon CAT=FX")
        assertTrue(evilDragonFx.isNotEmpty())
        assertTrue(evilDragonFx.all { it.author.contains("EvilDragon", true) && it.cat2 == Cat2.FX })

        val brassClaes = catalog.filter(
            source = SourceFilter.SURGE,
            cat2 = Cat2.BRASS,
            query = "AUTH=Claes",
        )
        assertEquals(14, brassClaes.size)

        val engFiltered = catalog.filter(query = "ENG=VITALIS CAT=PAD")
        assertTrue(engFiltered.isNotEmpty())
        assertTrue(engFiltered.all { it.engineId == 61 && it.cat2 == Cat2.PAD })

        val wtTagFiltered = catalog.filter(source = SourceFilter.SURGE, query = "WT=Sawtooth_Window")
        assertTrue(wtTagFiltered.isNotEmpty())
        assertTrue(wtTagFiltered.any { it.name == "Bass one" })

        // Live counts
        val catCounts = catalog.countByCat2(source = SourceFilter.SURGE)
        assertEquals(14, catCounts[Cat2.BRASS])
        assertEquals(11, catCounts[Cat2.CHORD])
        assertTrue((catCounts[Cat2.POLY] ?: 0) > 50)
        assertTrue((catCounts[Cat2.SEQ] ?: 0) > 20)

        val engCounts = catalog.countByEngine(source = SourceFilter.FACTORY)
        assertEquals(70, engCounts.size)
        assertEquals(255, engCounts[48])

        // Favorites persistence & filtering
        val target = brassClaes[0]
        assertFalse(catalog.isFavorite(target.id))
        assertTrue(catalog.toggleFavorite(target.id))
        assertTrue(catalog.isFavorite(target.id))
        assertEquals(setOf(target.id), favStore.load())

        val favList = catalog.filter(source = SourceFilter.FAVORITES)
        assertEquals(listOf(target), favList)

        // stepAdjacent wraps forwards and backwards inside active filteredList
        val list3 = brassClaes.take(3)
        assertEquals(list3[1], catalog.stepAdjacent(list3, list3[0].id, +1))
        assertEquals(list3[0], catalog.stepAdjacent(list3, list3[2].id, +1)) // wrap forward
        assertEquals(list3[2], catalog.stepAdjacent(list3, list3[0].id, -1)) // wrap backward
        assertEquals(list3[0], catalog.stepAdjacent(list3, "missing-id", +1))
        assertEquals(list3[2], catalog.stepAdjacent(list3, "missing-id", -1))
        assertNull(catalog.stepAdjacent(emptyList(), target.id, +1))
    }

    @Test
    fun applyPresetDispatchesRomLibIndexUlp2WithWavetableCacheAndOp84Replies() {
        val catalog = PresetCatalog(favoritesStore = InMemoryFavoritesStore())
        catalog.loadFactoryCatalogJson(packAssetFile("factory_catalog.json").readText(Charsets.UTF_8))
        catalog.loadSurgeCatalogJson(packAssetFile("surge_catalog.json").readText(Charsets.UTF_8))

        // 1. ROM preset -> ED_TRACK (0x1B) + ED_PRESET (0x08)
        val romPreset = catalog.filter(source = SourceFilter.FACTORY, engineId = 0).first()
        val romFrames = ArrayList<ByteArray>()
        val romRes = catalog.applyPreset(romPreset, track = 2, sendSysEx = { romFrames.add(it); true })
        assertTrue(romRes.ok)
        assertEquals(ApplyMethod.ROM_ED_PRESET, romRes.method)
        assertEquals(2, romFrames.size)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x1B, 0x02, 0xF7.toByte()), romFrames[0])
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x08, 0x00, romPreset.factoryIndex.toByte(), 0xF7.toByte()),
            romFrames[1],
        )

        // 1b. P600 preset index >= 128 -> Guru-600 14-bit preset frame
        val p600High = catalog.filter(source = SourceFilter.FACTORY, engineId = 48).first { it.factoryIndex == 200 }
        val p6Frames = ArrayList<ByteArray>()
        val p6Res = catalog.applyPreset(p600High, track = 1, sendSysEx = { p6Frames.add(it); true })
        assertTrue(p6Res.ok)
        assertEquals(ApplyMethod.ROM_P600_EXT, p6Res.method)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x47, 0x36, 0x09, (200 and 0x7F).toByte(), (200 ushr 7).toByte(), 0xF7.toByte()),
            p6Frames[1],
        )

        // 2. Known firmware libIndex -> fast op 83 sub 1
        val libPreset = romPreset.copy(
            id = "user:lib:300",
            source = PresetSource.USER,
            factoryIndex = -1,
            libIndex = 300,
        )
        val libFrames = ArrayList<ByteArray>()
        val libRes = catalog.applyPreset(libPreset, track = 3, sendSysEx = { libFrames.add(it); true })
        assertTrue(libRes.ok)
        assertEquals(ApplyMethod.FIRMWARE_LIB_INDEX, libRes.method)
        assertEquals(1, libFrames.size)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 83, 1, 3, (300 and 0x7F).toByte(), (300 ushr 7).toByte(), 0xF7.toByte()),
            libFrames[0],
        )

        // 3. Real Surge ULP2 preset + .wt streaming + WT cache reuse on second apply
        val baseZip = packAssetFile("felucca_unleashed-surge_data_pack.zip")
        var bassBankBytes: ByteArray? = null
        var sawWinWtBytes: ByteArray? = null
        ZipFile(baseZip).use { zf ->
            bassBankBytes = zf.getInputStream(zf.getEntry("presets/SX_BASSES.u2p")).readBytes()
            sawWinWtBytes = zf.getInputStream(zf.getEntry("wavetables/Sawtooth_Window.wt")).readBytes()
        }
        catalog.registerBankLoader("SX_BASSES.u2p") { bassBankBytes }
        catalog.wavetableResolver.indexEntries(mapOf("Sawtooth_Window.wt" to sawWinWtBytes!!))

        val bassOne = catalog.filter(source = SourceFilter.SURGE, query = "Bass one").first { it.name == "Bass one" }
        val sent1 = ArrayList<ByteArray>()
        val res1 = catalog.applyPreset(bassOne, track = 0, sendSysEx = { sent1.add(it); true })
        assertTrue(res1.ok)
        assertEquals(ApplyMethod.STREAM_ULP2, res1.method)
        assertEquals(1, res1.wavetablesBound)
        assertEquals(1, res1.wavetablesStreamed)
        // Must include op 83 sub 5 (cache bind), kind=2 WT stream (sub 2/3/4), and kind=0 ULP2 stream (sub 2/3/4)
        assertTrue(sent1.any { it[5] == 83.toByte() && it[6] == 5.toByte() })
        assertTrue(sent1.any { it[5] == 83.toByte() && it[6] == 2.toByte() && it[7] == 2.toByte() })
        assertTrue(sent1.any { it[5] == 83.toByte() && it[6] == 2.toByte() && it[7] == 0.toByte() })

        // Re-applying same preset must probe op 83 sub 5 and skip re-streaming cached .wt!
        val sent2 = ArrayList<ByteArray>()
        val res2 = catalog.applyPreset(bassOne, track = 0, sendSysEx = { sent2.add(it); true })
        assertTrue(res2.ok)
        assertEquals(1, res2.wavetablesBound)
        assertEquals(0, res2.wavetablesStreamed)
        assertFalse(sent2.any { it[5] == 83.toByte() && it[6] == 2.toByte() && it[7] == 2.toByte() })

        // 4. ED_CRV op 83 & op 84 SysEx builders and reply parsing
        val q84 = PresetCatalog.buildOp84QueryFrame(track = 2)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 84, 0, 2, 0xF7.toByte()), q84)

        val set84 = PresetCatalog.buildOp84SetFieldFrame(track = 1, fieldId = PresetCatalog.sx2SceneField(0, 2), rawValue = 110)
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 84, 1, 1, 18, 110, 0, 0xF7.toByte()), set84)

        val op84SummaryReply = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 84, 0,
            1, 1, 2, 60, 72,
            2, 4, 0, 3, 95, 22,
            0, 5, 0, 3, 0,
            0xF7.toByte(),
        )
        val parsed84 = PresetCatalog.parseOp83Or84Reply(op84SummaryReply) as PresetSysExReply.Op84Summary
        assertEquals(1, parsed84.track)
        assertTrue(parsed84.sx2Active)
        assertEquals(2, parsed84.sceneMode)
        assertEquals(60, parsed84.splitKey)
        assertEquals(72, parsed84.sceneMix)
        assertEquals(listOf(2, 4, 0), parsed84.sceneAOscTypes)
        assertEquals(2, parsed84.wtSlotA0)
        assertEquals(-1, parsed84.wtSlotB0)

        val op83SummaryReply = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 83, 0,
            (641 and 0x7F).toByte(), (641 ushr 7).toByte(), 12, 70, 3, 5,
            0xF7.toByte(),
        )
        val parsed83 = PresetCatalog.parseOp83Or84Reply(op83SummaryReply) as PresetSysExReply.Op83LibSummary
        assertEquals(641, parsed83.libCount)
        assertEquals(12, parsed83.wtUsed)
        assertEquals(70, parsed83.engineCount)
    }

    @Test
    fun bundledDataPackInstallerExtractsSyncsRemoteFolderInstallsExpansionAndMountsSurgeData() {
        val tempRoot = Files.createTempDirectory("fl-pack-test").toFile()
        try {
            val internalDir = File(tempRoot, "internal_data")
            val remoteDir = File(tempRoot, "remote_fm1")
            val remoteFolder = FileRemoteFolder(remoteDir)
            var remoteChangedCount = 0

            val baseZipFile = packAssetFile("felucca_unleashed-surge_data_pack.zip")
            val factoryFile = packAssetFile("factory_catalog.json")
            val surgeFile = packAssetFile("surge_catalog.json")

            val catalog = PresetCatalog(favoritesStore = InMemoryFavoritesStore())
            val installer = BundledDataPackInstaller(
                internalRoot = internalDir,
                catalog = catalog,
                assetOpener = { path ->
                    when (path) {
                        BundledDataPackInstaller.BASE_PACK_ASSET_PATH -> FileInputStream(baseZipFile)
                        PresetCatalog.ASSET_FACTORY_CATALOG -> FileInputStream(factoryFile)
                        PresetCatalog.ASSET_SURGE_CATALOG -> FileInputStream(surgeFile)
                        else -> null
                    }
                },
                remoteFolderProvider = { remoteFolder },
                onRemoteFolderChanged = { remoteChangedCount++ },
            )

            // 1. First boot base pack extraction + RemoteFolder sync + ED_CRV op 73 sub 6 act=1
            val sentSysEx = ArrayList<ByteArray>()
            val firstSummary = installer.ensureBasePackSync(sendSysEx = { sentSysEx.add(it); true })
            assertFalse(firstSummary.skippedAlreadyInstalled)
            assertTrue(firstSummary.filesExtracted > 200)
            assertTrue(firstSummary.syncedToRemoteFolder)
            assertTrue(firstSummary.coreRescanSent)
            assertEquals(1, remoteChangedCount)
            assertEquals(2081 + 641, catalog.presets.value.size)
            assertEquals(221, catalog.wavetableResolver.size)
            assertTrue(File(internalDir, "presets/SX_BASSES.u2p").isFile)
            assertTrue(File(internalDir, "wavetables/Sawtooth_Window.wt").isFile)

            // Verify synced into RemoteFM1/data/felucca_unleashed/
            val st = LongArray(3)
            assertEquals(0, remoteFolder.stat("data/felucca_unleashed/presets/SX_BASSES.u2p", st))
            assertTrue(st[0] > 1000L)
            assertArrayEquals(PresetCatalog.buildFs1RescanSysEx(), sentSysEx.single())

            // 2. Second run with same SHA skips extraction
            val secondSummary = installer.ensureBasePackSync(sendSysEx = { true })
            assertTrue(secondSummary.skippedAlreadyInstalled)
            assertEquals(0, secondSummary.filesExtracted)

            // 3. Full Expansion Pack detection + simulated HTTPS download + SHA-256 verification
            val dlDir = File(tempRoot, "downloads").apply { mkdirs() }
            val expansionBytes = ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zos ->
                    val fakeFullCatalog = """
                        {"schema":2,"engine":53,"engine_name":"SURGE","pack":"full_expansion","count":2,"wavetable_count":1,"presets":[
                          {"id":0,"bank":"SX_BASSES.u2p","index":0,"name":"Attacky","short_name":"ATTACKY","author":"Claes","category":"Bass","cat2":1,"cat_name":"BASS","tags":"Bass","osc":[0,0,0],"scene_mode":0,"wt":[],"smat_count":2,"fx":[]},
                          {"id":1,"bank":"SX_PADS.u2p","index":0,"name":"Expanded Cloud","short_name":"EXPANDED CL","author":"3rdParty","category":"Pad","cat2":3,"cat_name":"PAD","tags":"3rdParty","osc":[2,0,0],"scene_mode":1,"wt":["Sawtooth_Window.wt"],"smat_count":4,"fx":[33]}
                        ]}
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    zos.putNextEntry(ZipEntry("surge_full_catalog.json"))
                    zos.write(fakeFullCatalog)
                    zos.closeEntry()
                }
            }.toByteArray()
            val expSha = sha256Hex(expansionBytes)

            val localZip = File(dlDir, BundledDataPackInstaller.FULL_EXPANSION_FILENAME)
            localZip.writeBytes(expansionBytes)
            assertEquals(localZip, installer.detectLocalExpansionPack(extraSearchDirs = listOf(dlDir)))

            // Bad SHA rejected cleanly
            try {
                installer.installExpansionZipFile(localZip, expectedSha256 = "0000deadbeef")
                fail("Expected SHA-256 mismatch to throw")
            } catch (_: Exception) {
                // expected
            }

            // Mock HTTPS transport download + install
            val mockInstaller = BundledDataPackInstaller(
                internalRoot = internalDir,
                catalog = catalog,
                downloadTransport = object : PackDownloadTransport {
                    override fun download(
                        url: String,
                        destFile: File,
                        expectedBytes: Long,
                        onProgress: (Long, Long) -> Unit,
                        isCancelled: () -> Boolean,
                    ): String {
                        destFile.writeBytes(expansionBytes)
                        onProgress(expansionBytes.size.toLong(), expansionBytes.size.toLong())
                        return expSha
                    }
                },
            )
            val expSummary = mockInstaller.downloadAndInstallExpansionPack(
                expectedSha256 = expSha,
                expectedBytes = expansionBytes.size.toLong(),
                sendSysEx = { true },
            )
            assertEquals("full_expansion", expSummary.packKind)
            assertTrue(expSummary.coreRescanSent)
            assertTrue(mockInstaller.state.value is PackInstallState.Done)
            val fullHits = catalog.filter(source = SourceFilter.SURGE_FULL, query = "Expanded Cloud")
            assertEquals(1, fullHits.size)
            assertEquals(PresetSource.SURGE_FULL, fullHits[0].source)

            // 4. Direct original Surge XT resources/data folder mounter + FXP apply
            val surgeRoot = File(tempRoot, "SurgeXT/resources/data")
            File(surgeRoot, "wavetables/Custom").mkdirs()
            File(surgeRoot, "patches_factory/Leads").mkdirs()
            File(surgeRoot, "patches_3rdparty/A_Author/Brass").mkdirs()

            val customWt = makeSineVawt(waveSize = 64, waveCount = 3, harm = 2)
            File(surgeRoot, "wavetables/Custom/MegaTable.wt").writeBytes(customWt)
            File(surgeRoot, "patches_3rdparty/A_Author/Brass/MountedHorn.fxp").writeBytes(
                makeSampleFxpXml(name = "Mounted Horn", author = "A_Author", category = "Brass", wtName = "MegaTable")
            )

            val mountRes = installer.mountOriginalSurgeDataDir(File(tempRoot, "SurgeXT/resources"))
            assertEquals(1, mountRes.fxpCount)
            assertEquals(1, mountRes.wavetableCount)

            val mountedPresets = catalog.filter(source = SourceFilter.SURGE_LOCAL, query = "AUTH=A_Author CAT=Brass")
            assertEquals(1, mountedPresets.size)
            val mounted = mountedPresets[0]
            assertEquals("Mounted Horn", mounted.name)
            assertEquals(Cat2.BRASS, mounted.cat2)

            val fxpFrames = ArrayList<ByteArray>()
            val fxpApply = catalog.applyPreset(mounted, track = 1, sendSysEx = { fxpFrames.add(it); true })
            assertTrue(fxpApply.ok)
            assertEquals(ApplyMethod.STREAM_FXP_TRANSPILER, fxpApply.method)
            assertEquals(1, fxpApply.wavetablesBound)
            assertEquals(1, fxpApply.wavetablesStreamed)
            assertTrue(fxpFrames.any { it[5] == 83.toByte() && it[6] == 5.toByte() }) // cache bind
            assertTrue(fxpFrames.any { it[5] == 83.toByte() && it[6] == 2.toByte() && it[7] == 2.toByte() }) // WT upload
            assertTrue(fxpFrames.any { it[5] == 83.toByte() && it[6] == 2.toByte() && it[7] == 0.toByte() }) // ULP2_APPLY

            // Virtual/SAF tree mount path also works cleanly
            installer.unmountOriginalSurgeData()
            assertTrue(catalog.filter(source = SourceFilter.SURGE_LOCAL).isEmpty())
            val virtRes = installer.mountOriginalSurgeDataVirtualEntries(
                listOf(
                    VirtualSurgeFile("wavetables_3rdparty/Test/VirtWT.wt") { customWt },
                    VirtualSurgeFile("patches_3rdparty/Virt/Pads/VirtPad.fxp") {
                        makeSampleFxpXml(name = "Virt Pad", author = "VirtAuthor", category = "Pads", wtName = "VirtWT")
                    },
                )
            )
            assertEquals(1, virtRes.fxpCount)
            assertEquals(1, virtRes.wavetableCount)
            assertEquals(1, catalog.filter(source = SourceFilter.SURGE_LOCAL, query = "VirtPad").size +
                catalog.filter(source = SourceFilter.SURGE_LOCAL, query = "Virt Pad").size)
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
