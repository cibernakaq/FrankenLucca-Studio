// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.preset.InMemoryFavoritesStore
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSysExReply
import com.quixotic7.remotefm1.preset.WorkstationEngineFamily
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePreset
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINE_FAMILIES
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies 100% engine ID/name/order parity across:
 * 1) `FRANKENLUCCA_ENGINES` / `FRANKENLUCCA_ENGINE_FAMILIES` (`FaceplateState.kt`)
 * 2) `packs/factory_catalog.json` & `PresetCatalog` (`PresetCatalog.kt`)
 * 3) Firmware C source (`Felucca Unleashed/firmware/src/core.h` & `engines.c`, when present in workspace)
 * Plus FaceplateUi roster cross-check, default Vivid LCD tone, flank bay rail visibility, and FAV SysEx encoding.
 */
class EngineRosterParityTest {

    private fun packAssetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/packs/$name"),
            File("app/src/main/assets/packs/$name"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Missing test asset packs/$name from cwd=${File("").absolutePath}")
    }

    private fun findFirmwareSrcDir(): File? {
        var dir: File? = File("").absoluteFile
        repeat(6) {
            val base = dir ?: return@repeat
            val candidates = listOf(
                File(base, "Felucca Unleashed/firmware/src"),
                File(base, "../Felucca Unleashed/firmware/src"),
            )
            val hit = candidates.firstOrNull {
                File(it, "core.h").isFile && File(it, "engines.c").isFile
            }
            if (hit != null) return hit
            dir = base.parentFile
        }
        return null
    }

    private fun parseFirmwareEngineOrder(fwSrc: File): Pair<Int, List<Int>> {
        val coreH = File(fwSrc, "core.h").readText()
        val engiMap = HashMap<String, Int>()
        val defRegex = Regex("""#define\s+(ENGI_[A-Z0-9_]+)\s+(\d+)u?\b""")
        for (m in defRegex.findAll(coreH)) {
            engiMap[m.groupValues[1]] = m.groupValues[2].toInt()
        }

        val nengShown = Regex("""#define\s+NENG_SHOWN\s+\((\d+)u?\s*\+\s*FELUCCA_FM4\)""")
            .find(coreH)?.groupValues?.get(1)?.toInt() ?: 72

        val enginesC = File(fwSrc, "engines.c").readText()
        val orderStart = enginesC.indexOf("ENGINE_ORDER[NENG_SHOWN]")
        assertTrue("ENGINE_ORDER[NENG_SHOWN] found in engines.c", orderStart >= 0)
        val afterDecl = enginesC.substring(orderStart)
        val unleashedStart = afterDecl.indexOf("#if FELUCCA_UNLEASHED")
        val elsePos = afterDecl.indexOf("#else", unleashedStart)
        assertTrue("FELUCCA_UNLEASHED ENGINE_ORDER block found", unleashedStart >= 0 && elsePos > unleashedStart)

        val blockLines = afterDecl.substring(unleashedStart, elsePos).lines()
        val orderIds = ArrayList<Int>(72)
        var skipFm4 = false
        for (rawLine in blockLines) {
            val noBlockComment = rawLine.replace(Regex("""/\*.*?\*/"""), "")
            val trimmed = noBlockComment.trim()
            if (trimmed.startsWith("#if FELUCCA_FM4")) {
                skipFm4 = true
                continue
            }
            if (skipFm4) {
                if (trimmed.startsWith("#endif")) skipFm4 = false
                continue
            }
            if (trimmed.startsWith("#")) continue
            for (tok in trimmed.split(",")) {
                val t = tok.trim()
                if (t.isEmpty()) continue
                val id = t.toIntOrNull() ?: engiMap[t]
                    ?: error("Unrecognized ENGINE_ORDER token '$t' in engines.c")
                orderIds.add(id)
            }
        }
        return nengShown to orderIds
    }

    @Test
    fun all69ConsolidatedEnginesMatchFactoryCatalogAndFamilies() {
        assertEquals(8, FRANKENLUCCA_ENGINE_FAMILIES.size)
        assertEquals(73, FRANKENLUCCA_ENGINES.size)

        val ids = FRANKENLUCCA_ENGINES.map { it.id }
        assertEquals("No duplicate engine IDs in FRANKENLUCCA_ENGINES", 73, ids.distinct().size)
        assertFalse("Retired DIGITAL engine id=1 must not appear in selectable roster", 1 in ids)
        assertEquals("LYRIC-VOX", frankenLuccaEngineById(54)?.name)
        assertEquals("MODULAR-X", frankenLuccaEngineById(88)?.name)
        assertEquals("PIANO-PM", frankenLuccaEngineById(89)?.name)
        assertEquals("ADDITIVE-64", frankenLuccaEngineById(90)?.name)
        assertEquals("WASSERSTEIN", frankenLuccaEngineById(91)?.name)
        assertEquals("PHISEM", frankenLuccaEngineById(92)?.name)
        assertEquals("ITER-MOD", frankenLuccaEngineById(93)?.name)
        assertEquals("QUANTUM", frankenLuccaEngineById(94)?.name)
        assertEquals("PORT-HAM", frankenLuccaEngineById(95)?.name)
        assertEquals("MORPHO-RD", frankenLuccaEngineById(96)?.name)

        // Verify Flagship-First & Batch 3 Tier-1 legal renames + Wave 5 #71..#73 + Wave 7 #74..#84 engines
        assertEquals("SURGE", FRANKENLUCCA_ENGINES.first().name)
        assertEquals("P5", frankenLuccaEngineById(32)?.name)
        assertEquals("POLY-600", frankenLuccaEngineById(48)?.name)
        assertEquals("J-106", frankenLuccaEngineById(26)?.name)
        assertEquals("CS-POLY", frankenLuccaEngineById(18)?.name)
        assertEquals("VA PRO", frankenLuccaEngineById(56)?.name)
        assertEquals("BS-MONO", frankenLuccaEngineById(59)?.name)
        assertFalse("Retired SVF-ANALOG id=41 must not appear in selectable roster", 41 in ids)
        assertFalse("Retired BASS-DRIVE id=42 must not appear in selectable roster", 42 in ids)
        assertEquals("TONEWHEEL", frankenLuccaEngineById(7)?.name)
        assertEquals("MOSAIC", frankenLuccaEngineById(68)?.name)
        assertEquals("ATTRACTOR", frankenLuccaEngineById(69)?.name)
        assertEquals("SPECTRA", frankenLuccaEngineById(70)?.name)
        assertEquals("TZFM-LPG", frankenLuccaEngineById(71)?.name)
        assertEquals("WIND-BOW", frankenLuccaEngineById(72)?.name)
        assertEquals("TEXTURA", frankenLuccaEngineById(73)?.name)
        assertEquals("BRASS-LIP", frankenLuccaEngineById(74)?.name)
        assertEquals("SUBHARM", frankenLuccaEngineById(75)?.name)
        assertEquals("GENDYN", frankenLuccaEngineById(76)?.name)
        assertEquals("CHEBYSHEV", frankenLuccaEngineById(77)?.name)
        assertEquals("GLISSON", frankenLuccaEngineById(78)?.name)
        assertEquals("LPC-BEND", frankenLuccaEngineById(79)?.name)
        assertEquals("BYTEBEAT", frankenLuccaEngineById(80)?.name)
        assertEquals("PHASE-VOC", frankenLuccaEngineById(81)?.name)
        assertEquals("PLATE-2D", frankenLuccaEngineById(82)?.name)
        assertEquals("WAVELET", frankenLuccaEngineById(83)?.name)
        assertEquals("RAVE-AI", frankenLuccaEngineById(84)?.name)
        assertEquals("TAPE-TRON", frankenLuccaEngineById(85)?.name)
        assertEquals("COLLIDE-NL", frankenLuccaEngineById(86)?.name)
        assertEquals("SWARM-3D", frankenLuccaEngineById(87)?.name)
        assertEquals("Flagship Hybrid & Wavetable", frankenLuccaEngineById(68)?.family)
        assertEquals("FM, Phase & Chaos", frankenLuccaEngineById(69)?.family)
        assertEquals("Flagship Hybrid & Wavetable", frankenLuccaEngineById(70)?.family)
        assertEquals("FM, Phase & Chaos", frankenLuccaEngineById(71)?.family)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(72)?.family)
        assertEquals("Bio-Acoustic, Organic & Percussion", frankenLuccaEngineById(73)?.family)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(74)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(75)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(76)?.family)
        assertEquals("FM, Phase & Chaos", frankenLuccaEngineById(77)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(78)?.family)
        assertEquals("Granular, Sampler & Vocoder", frankenLuccaEngineById(79)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(80)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(81)?.family)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(82)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(83)?.family)
        assertEquals("Modular, AI & User WASM", frankenLuccaEngineById(84)?.family)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(85)?.family)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(86)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(87)?.family)

        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(89)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(90)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(91)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(92)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(93)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(94)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(95)?.family)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(96)?.family)

        // Compare against factory_catalog.json & PresetCatalog (55, 58, 63, 64, 65, 67, 69, 70, or 72)
        val factoryJson = packAssetFile("factory_catalog.json").readText()
        val root = JSONObject(factoryJson)
        val jsonEngineCount = root.getInt("engine_count")
        assertTrue("Expected 55, 58, 63, 64, 65, 67, 69, 70, 72, or 73 engines in factory_catalog.json, got $jsonEngineCount", jsonEngineCount in setOf(55, 58, 63, 64, 65, 67, 69, 70, 72, 73))

        val catalog = PresetCatalog(favoritesStore = InMemoryFavoritesStore())
        catalog.loadFactoryCatalogJson(factoryJson)
        val catalogEngines = catalog.engines.value
        assertEquals(FRANKENLUCCA_ENGINES.size, catalogEngines.size)

        val filteredOrder = ids.filter { id -> catalogEngines.any { it.id == id } }
        assertEquals(
            "FRANKENLUCCA_ENGINES rank order must match factory_catalog.json",
            catalogEngines.map { it.id },
            filteredOrder,
        )
        for (ce in catalogEngines) {
            val fe = frankenLuccaEngineById(ce.id)
            assertNotNull("Missing engine id=${ce.id} (${ce.name}) in FaceplateState", fe)
            assertEquals("Engine name parity for id=${ce.id}", ce.name, fe!!.name)
            assertEquals(
                "Family parity for id=${ce.id}",
                WorkstationEngineFamily.fromEngineId(ce.id),
                ce.family,
            )
        }
    }

    @Test
    fun parityWithFirmwareEnginesCWhenWorkspacePresent() {
        val fwSrc = findFirmwareSrcDir() ?: return
        val (nengShown, fwOrder) = parseFirmwareEngineOrder(fwSrc)
        assertEquals(73, nengShown)
        assertEquals(73, fwOrder.size)
        assertEquals(
            "FRANKENLUCCA_ENGINES must match firmware ENGINE_ORDER 1:1",
            fwOrder,
            FRANKENLUCCA_ENGINES.map { it.id },
        )
    }

    @Test
    fun faceplateUiContractsAndVividDefaultAndBayRailsAndFavSysEx() {
        assertEquals(DisplayTonePreset.VIVID_FULL, DisplayTonePreset.DEFAULT)
        assertEquals(1.00f, DisplayTonePreset.DEFAULT.saturation, 0.0001f)
        assertEquals(1.00f, DisplayTonePreset.DEFAULT.brightness, 0.0001f)
        assertEquals(1.00f, DisplayTonePreset.DEFAULT.contrast, 0.0001f)

        val ui = FaceplateUi()
        ui.applyPresetSysExReply(
            PresetSysExReply.Op83LibSummary(
                libCount = 100,
                wtUsed = 4,
                engineCount = 97, // NENGINES = 97 (0..96 with retired IDs)
                activeCat = 0,
                sx2Mask = 0,
            ),
        )
        assertFalse(ui.engineRosterMismatch)
        assertEquals(73, ui.allSelectableEngines().size)

        // Future firmware adding engine #97 must NOT be silently hidden
        ui.verifyEngineRosterCount(98)
        assertTrue(ui.engineRosterMismatch)
        assertEquals(74, ui.allSelectableEngines().size)
        assertEquals(97, ui.allSelectableEngines().last().id)

        // External MIDI wheel & note hooks
        ui.onExternalPitchBend(0x3FFF)
        assertEquals(1.0f, ui.externalPitchNorm, 0.001f)
        ui.onExternalPitchBend(0x2000)
        assertEquals(0.5f, ui.externalPitchNorm, 0.001f)
        ui.onExternalModWheel(127)
        assertEquals(1.0f, ui.externalModNorm, 0.001f)
        ui.onExternalMidiNote(36, true)
        ui.onExternalMidiNote(96, true)
        assertEquals(listOf(36, 96), ui.externalMidiNotes.toList())
        ui.onExternalMidiNote(36, false)
        assertEquals(listOf(96), ui.externalMidiNotes.toList())
        ui.clearExternalMidiNotes()
        assertTrue(ui.externalMidiNotes.isEmpty())

        // ED_CRV op 86 FAV SysEx encoding check (engine=68 MOSAIC, preset=29, on=true -> mode=1)
        val favFrame = WorkstationSysEx.favoriteSet(engineId = 68, presetIndex = 29, on = true)
        assertEquals(11, favFrame.size)
        assertEquals(0x63, favFrame[4].toInt() and 0xFF)
        assertEquals(86, favFrame[5].toInt() and 0xFF)
        assertEquals(0, favFrame[6].toInt() and 0xFF)
        assertEquals(68, favFrame[7].toInt() and 0xFF)
        assertEquals(29, favFrame[8].toInt() and 0xFF)
        assertEquals(1, favFrame[9].toInt() and 0xFF)
        val extFavFrame = WorkstationSysEx.favoriteSetExternal("Surge Bass", on = false)
        assertEquals(14, extFavFrame.size)
        assertEquals(86, extFavFrame[5].toInt() and 0xFF)
        assertEquals(1, extFavFrame[6].toInt() and 0xFF)
        assertEquals(2, extFavFrame[7].toInt() and 0xFF)

        // Flank bay rails remain visible across all layouts/scales when HIDE KB is active
        for (kind in FaceplateLayout.Kind.entries) {
            for (scale in listOf(1.0f, 1.5f, 2.0f)) {
                val hiddenLayout = FaceplateLayout.workstation(kind, displayScale = scale, hideKeysAndWheels = true)
                assertNotNull("$kind scale=$scale leftBayRail must stay visible", hiddenLayout.leftBayRail)
                assertNotNull("$kind scale=$scale rightBayRail must stay visible", hiddenLayout.rightBayRail)
                assertTrue("$kind scale=$scale hidden layout must be non-overlapping", hiddenLayout.hasValidNonOverlappingLayout())

                val fullLayout = FaceplateLayout.workstation(kind, displayScale = scale, hideKeysAndWheels = false)
                assertTrue("$kind scale=$scale full layout must be non-overlapping", fullLayout.hasValidNonOverlappingLayout())
            }
        }
    }
}
