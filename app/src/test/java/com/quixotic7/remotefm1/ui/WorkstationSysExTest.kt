// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.BuildConfig
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINE_FAMILIES
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_RETIRED_ENGINE_IDS
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.ModxCfgUiState
import com.quixotic7.remotefm1.ui.faceplate.RailSlotAction
import com.quixotic7.remotefm1.ui.faceplate.RibbonStripSpec
import com.quixotic7.remotefm1.ui.faceplate.VaproTriVcoUiState
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.XyzZSource
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.stepFrankenLuccaEngineId
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkstationSysExTest {

    private fun assertValidSysexFrame(bytes: ByteArray, expectedSubop: Int) {
        assertTrue("Too short: ${bytes.size}", bytes.size >= 8)
        assertEquals(0xF0.toByte(), bytes[0])
        assertEquals(0x7D.toByte(), bytes[1])
        assertEquals(0x46.toByte(), bytes[2]) // 'F'
        assertEquals(0x4C.toByte(), bytes[3]) // 'L'
        assertEquals(0x63.toByte(), bytes[4]) // 'c'
        assertEquals(0x70.toByte(), bytes[5]) // 'p'
        assertEquals(expectedSubop.toByte(), bytes[6])
        assertEquals(0xF7.toByte(), bytes.last())
        for (i in 1 until bytes.lastIndex) {
            val v = bytes[i].toInt() and 0xFF
            assertTrue("Payload byte $i ($v) must be 7-bit", v in 0..127)
        }
    }

    @Test
    fun subop0Row2KnobMatchesCarril2ASpec() {
        val cw = WorkstationSysEx.knobRow2(0, 1)
        assertValidSysexFrame(cw, 0)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x00, 0x00, 65, 0xF7.toByte()),
            cw,
        )

        val ccw = WorkstationSysEx.knobRow2(3, -5)
        assertValidSysexFrame(ccw, 0)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x00, 0x03, 59, 0xF7.toByte()),
            ccw,
        )

        // Clamps k to 0..3 and delta to -64..63 (0..127)
        val clamped = WorkstationSysEx.knobRow2(9, -100)
        assertValidSysexFrame(clamped, 0)
        assertEquals(3, clamped[7].toInt())
        assertEquals(0, clamped[8].toInt())
    }

    @Test
    fun subop1EnginePrevNext() {
        val prev = WorkstationSysEx.enginePrev()
        assertValidSysexFrame(prev, 1)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x01, 63, 0xF7.toByte()),
            prev,
        )

        val next = WorkstationSysEx.engineNext()
        assertValidSysexFrame(next, 1)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x01, 65, 0xF7.toByte()),
            next,
        )
    }

    @Test
    fun subop2EngineSetById() {
        for (eng in FRANKENLUCCA_ENGINES) {
            val frame = WorkstationSysEx.engineSet(eng.id)
            assertValidSysexFrame(frame, 2)
            assertArrayEquals(
                byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x02, eng.id.toByte(), 0xF7.toByte()),
                frame,
            )
        }
    }

    @Test
    fun subop3PartSelectT1ToT8() {
        for (part in 0..7) {
            val frame = WorkstationSysEx.partSelect(part)
            assertValidSysexFrame(frame, 3)
            assertArrayEquals(
                byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x03, part.toByte(), 0xF7.toByte()),
                frame,
            )
        }
        assertEquals(7, WorkstationSysEx.partSelect(99)[7].toInt())
        assertEquals(0, WorkstationSysEx.partSelect(-2)[7].toInt())
    }

    @Test
    fun subop4ArpLatch() {
        val toggle = WorkstationSysEx.arpLatch()
        assertValidSysexFrame(toggle, 4)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x04, 2, 0xF7.toByte()),
            toggle,
        )
        assertEquals(0, WorkstationSysEx.arpLatch(false)[7].toInt())
        assertEquals(1, WorkstationSysEx.arpLatch(true)[7].toInt())
    }

    @Test
    fun subop5MutateAndUndo() {
        val mut = WorkstationSysEx.mutate()
        assertValidSysexFrame(mut, 5)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x05, 0, 0xF7.toByte()),
            mut,
        )

        val und = WorkstationSysEx.undo()
        assertValidSysexFrame(und, 5)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x05, 1, 0xF7.toByte()),
            und,
        )
    }

    @Test
    fun subop6TapTempo() {
        val tap = WorkstationSysEx.tapTempo()
        assertValidSysexFrame(tap, 6)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x06, 1, 0xF7.toByte()),
            tap,
        )
    }

    @Test
    fun subop7PresetStepInEngine() {
        val prev = WorkstationSysEx.presetStepInEngine(-1)
        assertValidSysexFrame(prev, WorkstationSysEx.SUBOP_PRESET_STEP_IN_ENGINE)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x07, 63, 0xF7.toByte()),
            prev,
        )

        val next = WorkstationSysEx.presetStepInEngine(1)
        assertValidSysexFrame(next, WorkstationSysEx.SUBOP_PRESET_STEP_IN_ENGINE)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x07, 65, 0xF7.toByte()),
            next,
        )

        val zero = WorkstationSysEx.presetStepInEngine(0)
        assertValidSysexFrame(zero, WorkstationSysEx.SUBOP_PRESET_STEP_IN_ENGINE)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70, 0x07, 64, 0xF7.toByte()),
            zero,
        )
    }

    @Test
    fun frankenLucca69ConsolidatedEnginesIn8FamiliesCompleteAndUnique() {
        assertEquals(8, FRANKENLUCCA_ENGINE_FAMILIES.size)
        assertEquals(73, FRANKENLUCCA_ENGINES.size)
        val ids = FRANKENLUCCA_ENGINES.map { it.id }.toSet()
        assertEquals(73, ids.size)
        val retiredIds = FRANKENLUCCA_RETIRED_ENGINE_IDS
        assertFalse("Un-retired #54 LYRIC-VOX must not be in retired set", 54 in retiredIds)
        assertEquals("LYRIC-VOX", frankenLuccaEngineById(54)?.name)
        val expected = ((0..96).toSet() - retiredIds - 1)
        assertEquals(expected, ids)
        assertNull(frankenLuccaEngineById(1))
        assertEquals("ANALOG", frankenLuccaEngineById(0)?.name)
        assertEquals("VA PRO", frankenLuccaEngineById(56)?.name)
        assertEquals("SEEDS", frankenLuccaEngineById(57)?.name)
        assertEquals("FRODHES", frankenLuccaEngineById(58)?.name)
        assertEquals("BS-MONO", frankenLuccaEngineById(59)?.name)
        assertEquals("GRIMM", frankenLuccaEngineById(60)?.name)
        assertEquals("VITALIS", frankenLuccaEngineById(61)?.name)
        assertEquals("FAUNA", frankenLuccaEngineById(62)?.name)
        assertEquals("Bio-Acoustic, Organic & Percussion", frankenLuccaEngineById(62)?.family)
        assertEquals("USER DSP", frankenLuccaEngineById(63)?.name)
        assertEquals("Modular, AI & User WASM", frankenLuccaEngineById(63)?.family)
        assertEquals("NOISE PRO", frankenLuccaEngineById(64)?.name)
        assertEquals("Bio-Acoustic, Organic & Percussion", frankenLuccaEngineById(64)?.family)
        assertEquals("PULSAR", frankenLuccaEngineById(65)?.name)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(65)?.family)
        assertEquals("SCANNED", frankenLuccaEngineById(66)?.name)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(66)?.family)
        assertNull(frankenLuccaEngineById(67))
        assertEquals("TZFM-LPG", frankenLuccaEngineById(71)?.name)
        assertEquals("FM, Phase & Chaos", frankenLuccaEngineById(71)?.family)
        assertEquals("WIND-BOW", frankenLuccaEngineById(72)?.name)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(72)?.family)
        assertEquals("TEXTURA", frankenLuccaEngineById(73)?.name)
        assertEquals("Bio-Acoustic, Organic & Percussion", frankenLuccaEngineById(73)?.family)
        assertEquals("BRASS-LIP", frankenLuccaEngineById(74)?.name)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(74)?.family)
        assertEquals("PLATE-2D", frankenLuccaEngineById(82)?.name)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(82)?.family)
        assertEquals("RAVE-AI", frankenLuccaEngineById(84)?.name)
        assertEquals("Modular, AI & User WASM", frankenLuccaEngineById(84)?.family)
        assertEquals("WAVELET", frankenLuccaEngineById(83)?.name)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(83)?.family)
        assertEquals("TAPE-TRON", frankenLuccaEngineById(85)?.name)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(85)?.family)
        assertEquals("COLLIDE-NL", frankenLuccaEngineById(86)?.name)
        assertEquals("Physical Modeling, Winds & Keys", frankenLuccaEngineById(86)?.family)
        assertEquals("SWARM-3D", frankenLuccaEngineById(87)?.name)
        assertEquals("Spectral & Experimental", frankenLuccaEngineById(87)?.family)
        assertEquals("MODULAR-X", frankenLuccaEngineById(88)?.name)
        assertEquals("Modular, AI & User WASM", frankenLuccaEngineById(88)?.family)

        // Stepping from first flagship engine (SURGE=53) advances to VITALIS=61, wrapping cleanly at MORPHO-RD=96; MODULAR-X=88 follows PLAITS=35
        assertEquals(61, stepFrankenLuccaEngineId(53, 1))
        assertEquals(96, stepFrankenLuccaEngineId(53, -1))
        assertEquals(53, stepFrankenLuccaEngineId(96, 1))
        assertEquals(88, stepFrankenLuccaEngineId(35, 1))
        // Retired aliases step smoothly from consolidated parent
        assertEquals(32, com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias(24))
        assertEquals(48, stepFrankenLuccaEngineId(24, 1))
    }

    @Test
    fun op106Sub4AndSub5VaProTriVcoFramingAndReplyDecoding() {
        val query = WorkstationSysEx.vaproTriVcoGet(trk = 2)
        assertEquals(0xF0.toByte(), query[0])
        assertEquals(0x7D.toByte(), query[1])
        assertEquals(0x46.toByte(), query[2])
        assertEquals(0x4C.toByte(), query[3])
        assertEquals(0x63.toByte(), query[4])
        assertEquals(106.toByte(), query[5])
        assertEquals(5.toByte(), query[6])
        assertEquals(2.toByte(), query[7])
        assertEquals(0xF7.toByte(), query.last())
        assertEquals(9, query.size)

        val setFrame = WorkstationSysEx.vaproTriVcoSet(
            trk = 1,
            vco2Shape = 92,
            vco2Link = false,
            vco3Shape = 110,
            vco3Semi = -12,
            vco3Detune = 71,
            vco3Level = 88,
            noiseLevel = 34,
            xmod = 104,
            vco3Mode = 2,
        )
        assertArrayEquals(
            byteArrayOf(
                0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
                106, 4, 1,
                92, 0, 110, 12, 71, 88, 34, 104, 2,
                0xF7.toByte(),
            ),
            setFrame,
        )
        for (i in 1 until setFrame.lastIndex) {
            val v = setFrame[i].toInt() and 0xFF
            assertTrue("Payload byte $i ($v) must be 7-bit", v in 0..127)
        }

        val ui = FaceplateUi()
        val decoded = parseWorkstationSysExReply(setFrame) as WorkstationSysExReply.VaproTriVcoState
        assertEquals(4, decoded.sub)
        assertEquals(1, decoded.trk)
        ui.applyWorkstationReply(decoded)
        assertEquals(
            VaproTriVcoUiState(
                vco2Shape = 92,
                vco2Link = false,
                vco3Shape = 110,
                vco3Semi = -12,
                vco3Detune = 71,
                vco3Level = 88,
                noiseLevel = 34,
                xmod = 104,
                vco3Mode = 2,
            ),
            ui.vaproTriVco,
        )

        // Reply with sub=5 and trailing rc byte decodes identically and clamps ranges
        val replySub5 = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
            106, 5, 3,
            127, 1, 0, 48, 64, 100, 15, 32, 1, 0,
            0xF7.toByte(),
        )
        val decoded5 = parseWorkstationSysExReply(replySub5) as WorkstationSysExReply.VaproTriVcoState
        assertEquals(5, decoded5.sub)
        assertEquals(3, decoded5.trk)
        assertTrue(decoded5.state.vco2Link)
        assertEquals(24, decoded5.state.vco3Semi)
        assertEquals(1, decoded5.state.vco3Mode)

        // Clamping of out-of-range inputs preserves 7-bit SysEx safety
        val clamped = WorkstationSysEx.vaproTriVcoSet(
            trk = 9,
            vco2Shape = 250,
            vco2Link = true,
            vco3Shape = -5,
            vco3Semi = -99,
            vco3Detune = 200,
            vco3Level = -1,
            noiseLevel = 500,
            xmod = 999,
            vco3Mode = 8,
        )
        assertArrayEquals(
            byteArrayOf(
                0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
                106, 4, 7,
                127, 1, 0, 0, 127, 0, 127, 127, 2,
                0xF7.toByte(),
            ),
            clamped,
        )

        // Non-Tri-VCO op 106 subops (0..3) are ignored cleanly
        val sub1 = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
            106, 1, 0, 0, 28, 64, 24, 48, 96, 0, 96, 20, 24,
            0xF7.toByte(),
        )
        assertNull(parseWorkstationSysExReply(sub1))
    }

    @Test
    fun buildConfigMatchesHostVersionMetadata() {
        assertEquals(86, BuildConfig.VERSION_CODE)
        assertEquals("5.5.15", BuildConfig.VERSION_NAME)
        val xyzQ = WorkstationSysEx.xyzQuerySchema(0)
        assertEquals(62, xyzQ[5].toInt() and 0x7F)
        assertEquals(2, xyzQ[6].toInt() and 0x7F)
        val morph = RibbonStripSpec.morphPosSysEx(96)
        assertEquals(94, morph[5].toInt() and 0x7F)
        assertEquals(53, morph[6].toInt() and 0x7F)
        assertEquals(XyzZSource.SLIDER, XyzZSource.of(null))
        assertEquals(5, RailSlotAction.DEFAULT_LEFT.size)
        assertEquals(5, RailSlotAction.DEFAULT_RIGHT.size)
        assertTrue(RailSlotAction.FAV_TOGGLE in RailSlotAction.DEFAULT_LEFT)
        assertTrue(RailSlotAction.VOC_POPOVER in RailSlotAction.DEFAULT_RIGHT)
    }

    @Test
    fun v545FlAutoOla4Ola5SysExAndTaxonomyAre7BitSafe() {
        fun assert7Bit(frame: ByteArray) {
            assertEquals(0xF0.toByte(), frame.first())
            assertEquals(0xF7.toByte(), frame.last())
            for (i in 1 until frame.size - 1) assertTrue("byte $i not 7-bit", (frame[i].toInt() and 0x80) == 0)
        }
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.FlAutoSysEx.setEnabled(true))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.FlAutoSysEx.setRule(0, true, 0, false, 4, 0))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.FlAutoSysEx.compileScript("EVERY 4 BARS TRK 1 NEXT_PRST\n"))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.waveScanCfg(false, 0, true, 64, 32))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.waveScanCfg(true, 0, true, 96, -16))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.tubeMacro(0, 2, 100))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.duellVa(0, true, 120, 48, 80, 5, 22))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.additiveDensity(0, 2))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.spatialMode(0, 1, 64, 64))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.femCavity(0, true, 2, 64, 64, 96))
        assert7Bit(com.quixotic7.remotefm1.ui.faceplate.deck.Ola4DspSysEx.mosaicEmbedStatus())
        val (top, sub) = com.quixotic7.remotefm1.preset.CatalogTaxonomy.fromSurgeCategory("Basses/Acid")
        assertEquals("BASS", top)
        assertEquals("ACID", sub)
    }

    @Test
    fun v530ModxAndFfb914SysExAre7BitSafeAndRoundTrip() {
        fun assert7Bit(frame: ByteArray) {
            assertEquals(0xF0.toByte(), frame.first())
            assertEquals(0xF7.toByte(), frame.last())
            for (i in 1 until frame.lastIndex) {
                val b = frame[i].toInt() and 0xFF
                assertTrue("SysEx byte $i ($b) must be 7-bit", b in 0..127)
            }
        }

        // MODX set cord with new S960 (14) -> FBW (14) and Scene B (2)
        val setCord = WorkstationSysEx.encodeV527ModxSetCord(trk = 2, slot = 5, src = 14, dst = 14, amt = 76, scene = 2)
        assert7Bit(setCord)
        assertEquals(94.toByte(), setCord[5])
        assertEquals(10.toByte(), setCord[6])
        assertEquals(2.toByte(), setCord[12])

        // MODX extended cfg round-trip with MSB set across all 7 bitfields
        val cfg = ModxCfgUiState(
            trk = 1,
            vco1Oct = 2,
            vco2Oct = 3,
            vco3Oct = 1,
            svfMode = 0xC3,   // bit 7 hard sync + bit 6 ping + 904A
            shRate = 55,
            lfo2Rate = 64,
            env2Dec = 77,
            cp3Drive = 0xB4,  // bit 7 asym fold + drive 52
            vcoCfg = 0xB8,    // bit 7 TZFM
            slopeCfg = 0xE2,  // bit 7 quant
            rungCfg = 0xCF,   // bit 7 stereo QPAS + XOR Rungler
            seq960Cfg = 0xC7, // bit 7 drift + transp + len 8
            seq960Skip = 0x91,// bit 7 skip step 8 + step 1
        )
        val cfgFrame = WorkstationSysEx.encodeV530ModxSetCfgExt(cfg)
        assert7Bit(cfgFrame)
        val parsedCfg = parseWorkstationSysExReply(cfgFrame) as WorkstationSysExReply.ModxCfgState
        assertEquals(cfg.svfMode, parsedCfg.cfg.svfMode)
        assertEquals(cfg.cp3Drive, parsedCfg.cfg.cp3Drive)
        assertEquals(cfg.vcoCfg, parsedCfg.cfg.vcoCfg)
        assertEquals(cfg.slopeCfg, parsedCfg.cfg.slopeCfg)
        assertEquals(cfg.rungCfg, parsedCfg.cfg.rungCfg)
        assertEquals(cfg.seq960Cfg, parsedCfg.cfg.seq960Cfg)
        assertEquals(cfg.seq960Skip, parsedCfg.cfg.seq960Skip)
        assertTrue(parsedCfg.cfg.tzfmEn && parsedCfg.cfg.syncEn && parsedCfg.cfg.asymFold && parsedCfg.cfg.seq960Drift)

        // MODX cords reply decode (with scene packed in dst bits 5..6)
        val cordsMsg = mutableListOf<Byte>(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 94, 9, 0, 1)
        cordsMsg.add(14); cordsMsg.add(((2 shl 5) or 14).toByte()); cordsMsg.add(90) // S960 -> FBW +80% [B]
        repeat(15) { cordsMsg.add(0); cordsMsg.add(0); cordsMsg.add(50) }
        cordsMsg.add(0xF7.toByte())
        val parsedCords = parseWorkstationSysExReply(cordsMsg.toByteArray()) as WorkstationSysExReply.ModxCordsState
        assertEquals(1, parsedCords.cords.size)
        assertEquals(14, parsedCords.cords[0].src)
        assertEquals(14, parsedCords.cords[0].dst)
        assertEquals(80, parsedCords.cords[0].amt)
        assertEquals(2, parsedCords.cords[0].scene)

        // DICE PATCH mutate + FFB914 14-band SysEx
        val dice = WorkstationSysEx.encodeV530ModxMutate(trk = 0, seed = 0x1234)
        assert7Bit(dice)
        assertEquals(18.toByte(), dice[6])

        val ffbGet = WorkstationSysEx.encodeV530Ffb914Get(trk = 0)
        val ffbSet = WorkstationSysEx.encodeV530Ffb914SetBand(trk = 0, band = 13, value = 108)
        val ffbRst = WorkstationSysEx.encodeV530Ffb914Reset(trk = 0)
        assert7Bit(ffbGet); assert7Bit(ffbSet); assert7Bit(ffbRst)
        val ffbReply = (listOf<Byte>(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 94, 17, 0, 0, 1) +
            List(14) { i -> (i * 8).coerceIn(0, 127).toByte() } + listOf(0xF7.toByte())).toByteArray()
        val parsedFfb = parseWorkstationSysExReply(ffbReply) as WorkstationSysExReply.Ffb914State
        assertTrue(parsedFfb.custom)
        assertEquals(14, parsedFfb.bands.size)
        assertEquals(104, parsedFfb.bands[13])
    }

    @Test
    fun op125Sub3GmBusFramingAndReplyDecoding() {
        fun assertMidiFileFrame(bytes: ByteArray, expectedSubop: Int) {
            assertTrue("Too short: ${bytes.size}", bytes.size >= 9)
            assertEquals(0xF0.toByte(), bytes[0])
            assertEquals(0x7D.toByte(), bytes[1])
            assertEquals(0x46.toByte(), bytes[2])
            assertEquals(0x4C.toByte(), bytes[3])
            assertEquals(0x63.toByte(), bytes[4])
            assertEquals(WorkstationSysEx.CMD_MIDI_FILE, bytes[5])
            assertEquals(expectedSubop.toByte(), bytes[6])
            assertEquals(0xF7.toByte(), bytes.last())
            for (i in 1 until bytes.lastIndex) {
                val v = bytes[i].toInt() and 0xFF
                assertTrue("Payload byte $i ($v) must be 7-bit", v in 0..127)
            }
        }

        val q = WorkstationSysEx.midiGmQuery()
        assertMidiFileFrame(q, WorkstationSysEx.SUBOP_MIDI_GM_CONFIG)
        assertEquals(WorkstationSysEx.MIDI_GM_ACT_QUERY.toByte(), q[7])

        val setBus = WorkstationSysEx.midiGmSetBus(enabled = true, masterVol = 110)
        assertMidiFileFrame(setBus, WorkstationSysEx.SUBOP_MIDI_GM_CONFIG)
        assertEquals(1.toByte(), setBus[8])
        assertEquals(110.toByte(), setBus[9])

        val setCh = WorkstationSysEx.midiGmSetChannel(ch = 5, mode = WorkstationSysEx.MIDI_GM_MODE_BUS, prog = 48, vol = 95, pan = -20)
        assertMidiFileFrame(setCh, WorkstationSysEx.SUBOP_MIDI_GM_CONFIG)
        assertEquals(5.toByte(), setCh[8])
        assertEquals(0.toByte(), setCh[9])
        assertEquals(48.toByte(), setCh[10])
        assertEquals(95.toByte(), setCh[11])
        assertEquals(44.toByte(), setCh[12])

        val ms = WorkstationSysEx.midiGmSetMuteSolo(muteMask = 0x9234, soloMask = 0x4002)
        assertMidiFileFrame(ms, WorkstationSysEx.SUBOP_MIDI_GM_CONFIG)
        assertEquals(0x34.toByte(), ms[8])
        assertEquals(0x24.toByte(), ms[9])
        assertEquals(0x02.toByte(), ms[10])

        val reply = ByteArray(82)
        reply[0] = 0xF0.toByte(); reply[1] = 0x7D; reply[2] = 0x46; reply[3] = 0x4C; reply[4] = 0x63
        reply[5] = WorkstationSysEx.CMD_MIDI_FILE
        reply[6] = WorkstationSysEx.SUBOP_MIDI_GM_CONFIG.toByte()
        reply[7] = 0 // rc
        reply[8] = 1 // busEnabled
        reply[9] = 110 // masterVol
        reply[10] = 18 // activeVoices
        reply[11] = ms[8]; reply[12] = ms[9]; reply[13] = ms[10]
        reply[14] = ms[11]; reply[15] = ms[12]; reply[16] = ms[13]
        for (c in 0 until 16) {
            reply[17 + c] = if (c == 5) 0 else 1
            reply[33 + c] = (c * 4).toByte()
            reply[49 + c] = 100
            reply[65 + c] = if (c == 5) 44 else 64
        }
        reply[81] = 0xF7.toByte()

        val decoded = parseWorkstationSysExReply(reply) as? WorkstationSysExReply.MidiFileGmConfigAck
        assertTrue(decoded != null && decoded.ok)
        assertTrue(decoded!!.busEnabled)
        assertEquals(110, decoded.masterVol)
        assertEquals(18, decoded.activeVoices)
        assertEquals(0x9234, decoded.muteMask)
        assertEquals(0x4002, decoded.soloMask)
        assertEquals(0, decoded.channelModes[5])
        assertEquals(20, decoded.channelProgs[5])
        assertEquals(-20, decoded.channelPans[5])
    }

    @Test
    fun v230OscViewModeAndHexagonNeuralWtFramesStay7BitSafe() {
        fun assertCmd(bytes: ByteArray, expectedCmd: Byte) {
            assertTrue("Too short: ${bytes.size}", bytes.size >= 8)
            assertEquals(0xF0.toByte(), bytes[0])
            assertEquals(0x7D.toByte(), bytes[1])
            assertEquals(0x46.toByte(), bytes[2])
            assertEquals(0x4C.toByte(), bytes[3])
            assertEquals(0x63.toByte(), bytes[4])
            assertEquals(expectedCmd, bytes[5])
            assertEquals(0xF7.toByte(), bytes.last())
            for (i in 1 until bytes.lastIndex) {
                val v = bytes[i].toInt() and 0xFF
                assertTrue("Payload byte $i ($v) must be 7-bit", v in 0..0x7F)
            }
        }

        val osc = WorkstationSysEx.setOscViewMode(track = 2, mode = 1)
        assertCmd(osc, WorkstationSysEx.CMD_OSC_VIEW_MODE)
        assertEquals(9, osc.size)
        assertEquals(2, osc[6].toInt())
        assertEquals(1, osc[7].toInt())

        val wt32 = FloatArray(32) { i -> kotlin.math.sin(2.0 * kotlin.math.PI * i / 32.0).toFloat() }
        val wt = WorkstationSysEx.pushHexagonNeuralWt(track = 1, wt32 = wt32, ddsModalGain = 92)
        assertCmd(wt, WorkstationSysEx.CMD_HEX_NEURAL_WT)
        assertEquals(41, wt.size)
        assertEquals(1, wt[6].toInt())
        assertEquals(92, wt[7].toInt())
        assertEquals(64, wt[8].toInt())
    }

    @Test
    fun dynamic8TrackConfigOp87Ns4Op85ExtendedAndOp125RolesT5ToT8() {
        val qCfg = WorkstationSysEx.queryTrackConfig()
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 4, 0, 0xF7.toByte()),
            qCfg,
        )

        val toggleT5 = WorkstationSysEx.setTrackEnabled(track = 4, mode = WorkstationSysEx.TRACK_MODE_TOGGLE)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 4, 1, 4, 2, 0xF7.toByte()),
            toggleT5,
        )

        // op 87 ns=4 sub=0 query reply: [offLo7, offHi1, onLo7, onHi1] ntrk=8, off=0xF0 (T5..T8 OFF), on=0x0F (T1..T4 ON)
        val ui = FaceplateUi()
        val cfgReply = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 4, 0,
            0, // rc=0
            8, // ntrk=8
            (0xF0 and 0x7F).toByte(), 1, // offLo7, offHi1=1 -> 0xF0
            (0x0F and 0x7F).toByte(), 0, // onLo7, onHi1=0 -> 0x0F
            0xF7.toByte(),
        )
        val parsedCfg = parseWorkstationSysExReply(cfgReply) as WorkstationSysExReply.TrackConfigState
        assertEquals(8, parsedCfg.trackCount)
        assertEquals(0xF0, parsedCfg.partsOffMask)
        assertEquals(0x0F, parsedCfg.partsOnMask)
        ui.applyWorkstationReply(parsedCfg)
        assertEquals(8, ui.trackCount)
        assertTrue(ui.trackConfigSynced)
        assertTrue(ui.isTrackDisabled(4))

        // op 87 ns=4 sub=1 toggle T5 ON reply: [offLo7, offHi1, onLo7, onHi1] off=0xE0 (T6..T8 OFF), on=0x1F (T1..T5 ON)
        val togReply = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 4, 1,
            0, 8,
            (0xE0 and 0x7F).toByte(), 1, // offLo7, offHi1=1 -> 0xE0
            (0x1F and 0x7F).toByte(), 0, // onLo7, onHi1=0 -> 0x1F
            0xF7.toByte(),
        )
        val parsedTog = parseWorkstationSysExReply(togReply) as WorkstationSysExReply.TrackConfigState
        assertEquals(0xE0, parsedTog.partsOffMask)
        assertEquals(0x1F, parsedTog.partsOnMask)
        ui.applyWorkstationReply(parsedTog)
        assertEquals(0xE0, ui.partsOffMask)
        assertEquals(false, ui.isTrackDisabled(4))
        assertTrue(ui.isTrackDisabled(5))

        // op 87 ns=4 sub=1 enable T8 reply: verifies bit-7 flip (offHi1=0, onHi1=1 -> off=0x70, on=0x8F)
        val t8OnReply = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 87, 4, 1,
            0, 8,
            (0x70 and 0x7F).toByte(), 0, // offLo7, offHi1=0 -> 0x70
            (0x8F and 0x7F).toByte(), 1, // onLo7, onHi1=1 -> 0x8F
            0xF7.toByte(),
        )
        val parsedT8 = parseWorkstationSysExReply(t8OnReply) as WorkstationSysExReply.TrackConfigState
        assertEquals(0x70, parsedT8.partsOffMask)
        assertEquals(0x8F, parsedT8.partsOnMask)
        ui.applyWorkstationReply(parsedT8)
        assertEquals(false, ui.isTrackDisabled(7))

        // op 85 sub=4 25-byte extended reply carries trackCount=8 & full 8-bit off mask + activeTrack=5
        val ext85 = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 85, 4, 0,
            100, 125, 0, 1, 0, 0, 1,
            (0xE0 and 0x0F).toByte(), 5,
            0, 0, 0, 127,
            8, (0xE0 and 0x7F).toByte(), 1,
            0xF7.toByte(),
        )
        val parsed85 = parseWorkstationSysExReply(ext85) as WorkstationSysExReply.DawCtrlState
        assertTrue(parsed85.hasExtendedTrackInfo)
        assertEquals(8, parsed85.trackCount)
        assertEquals(0xE0, parsed85.partsOffMask)
        assertEquals(5, parsed85.activeTrack)
        ui.applyWorkstationReply(parsed85)
        assertEquals(5, ui.activePart)

        // op 125 sub=0 32-byte 8-track import ack + op 125 sub=3 GM modes 6..9 (T5..T8) preserving 5 (MUTE)
        val ack125 = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 125, 0, 0, 8,
            120, 0, 64, 0, 1, 0,
            10, 12, 14, 16, 18, 20, 22, 24,
            1, 2, 3, 4, 1, 2, 3, 4,
            0xF7.toByte(),
        )
        val parsed125 = parseWorkstationSysExReply(ack125) as WorkstationSysExReply.MidiFileImportAck
        assertEquals(8, parsed125.notesPerTrack.size)
        assertEquals(24, parsed125.notesPerTrack[7])
        assertEquals(8, parsed125.rolesPerTrack.size)

        val gmReply = ByteArray(82)
        gmReply[0] = 0xF0.toByte(); gmReply[1] = 0x7D; gmReply[2] = 0x46; gmReply[3] = 0x4C; gmReply[4] = 0x63
        gmReply[5] = WorkstationSysEx.CMD_MIDI_FILE
        gmReply[6] = WorkstationSysEx.SUBOP_MIDI_GM_CONFIG.toByte()
        gmReply[7] = 0; gmReply[8] = 1; gmReply[9] = 100; gmReply[10] = 8
        for (c in 0 until 16) {
            gmReply[17 + c] = when (c) {
                0 -> 6 // T5
                1 -> 7 // T6
                2 -> 8 // T7
                3 -> 9 // T8
                4 -> 5 // MUTE preserved
                else -> 0
            }.toByte()
            gmReply[49 + c] = 100
            gmReply[65 + c] = 64
        }
        gmReply[81] = 0xF7.toByte()
        val parsedGm = parseWorkstationSysExReply(gmReply) as WorkstationSysExReply.MidiFileGmConfigAck
        assertEquals(listOf(6, 7, 8, 9, 5), parsedGm.channelModes.take(5))
    }

    @Test
    fun op91Sub6GenopatchEvolverFramingAndClampingStay7BitSafe() {
        val frame = WorkstationSysEx.smartMutateGenopatch(trk = 2, targetMode = 3, atonalityPct = 65, branchIdx = 4)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_SMART_MUTATE, 6, 2, 3, 65, 4, 0xF7.toByte()),
            frame,
        )
        val clamped = WorkstationSysEx.smartMutateGenopatch(trk = 99, targetMode = 12, atonalityPct = 200, branchIdx = 99)
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_SMART_MUTATE, 6, 7, 4, 100, 7, 0xF7.toByte()),
            clamped,
        )
    }

    @Test
    fun op94Sub5To7V525FramingAndClamping() {
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_V524_CTRL, 5, 0xF7.toByte()),
            WorkstationSysEx.encodeV525GetBytebeatExpr(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_V524_CTRL, 6, 2, 71, 0xF7.toByte()),
            WorkstationSysEx.encodeV525LoadSeqPhrase(trk = 2, phraseIdx = 99),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_V524_CTRL, 7, 1, 0xF7.toByte()),
            WorkstationSysEx.encodeV525AttrChaosModGet(trk = 1),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_V524_CTRL, 7, 3, 84, 52, 58, 96, 72, 44, 78, 38, 0xF7.toByte()),
            WorkstationSysEx.encodeV525AttrChaosModSet(3, 84, 52, 58, 96, 72, 44, 78, 38),
        )
    }

    @Test
    fun v526TtsWavResampleAndSceneMorphFraming() {
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 74, 2, 3, 0xF7.toByte()),
            WorkstationSysEx.encodeV526TtsVoxLoadWav(trk = 3),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 95, 1, 4, 2, 1, 0xF7.toByte()),
            WorkstationSysEx.encodeV526Resample(sub = 1, bars = 4, slot = 2, dest = 1),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 95, 2, 0xF7.toByte()),
            WorkstationSysEx.encodeV526Resample(sub = 2),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 123, 6, 2, 0xF7.toByte()),
            WorkstationSysEx.sceneMorphCapture(slot = 2),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 123, 7, 0, 1, 96, 1, 0xF7.toByte()),
            WorkstationSysEx.sceneMorphSet(slotA = 0, slotB = 1, pos7 = 96, enabled = true),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 123, 8, 0xF7.toByte()),
            WorkstationSysEx.sceneMorphQuery(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 123, 9, 0xF7.toByte()),
            WorkstationSysEx.sceneMorphBake(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 123, 10, 1, 80, 0xF7.toByte()),
            WorkstationSysEx.sceneMorphBindXyz(trk = 1, amt = 80),
        )
    }

    @Test
    fun v530TtsVoxSetTextFramingClampAndAsciiSanitize() {
        val frame = WorkstationSysEx.encodeV526TtsVoxSetText(
            trk = 2,
            lang = 0,
            advMode = 3,
            speed = 60,
            text = "Hola Mundo!",
        )
        assertArrayEquals(
            byteArrayOf(
                0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
                74, 1, 2, 0, 3, 60, 11,
                'H'.code.toByte(), 'O'.code.toByte(), 'L'.code.toByte(), 'A'.code.toByte(),
                ' '.code.toByte(), 'M'.code.toByte(), 'U'.code.toByte(), 'N'.code.toByte(),
                'D'.code.toByte(), 'O'.code.toByte(), '!'.code.toByte(),
                0xF7.toByte(),
            ),
            frame,
        )
        val longFrame = WorkstationSysEx.encodeV526TtsVoxSetText(
            trk = 99,
            lang = 5,
            advMode = 9,
            speed = 200,
            text = "a".repeat(80),
        )
        assertEquals(74, longFrame[5].toInt() and 0xFF)
        assertEquals(1, longFrame[6].toInt() and 0xFF)
        assertEquals(7, longFrame[7].toInt() and 0xFF)
        assertEquals(1, longFrame[8].toInt() and 0xFF)
        assertEquals(4, longFrame[9].toInt() and 0xFF)
        assertEquals(127, longFrame[10].toInt() and 0xFF)
        assertEquals(60, longFrame[11].toInt() and 0xFF)
        assertEquals(13 + 60, longFrame.size)
        for (i in 12 until 72) {
            assertTrue("byte $i must be 7-bit safe", (longFrame[i].toInt() and 0x80) == 0)
        }
    }
}
