// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.preset.Cat2
import com.quixotic7.remotefm1.preset.CatalogPreset
import com.quixotic7.remotefm1.preset.PresetSource
import com.quixotic7.remotefm1.preset.WorkstationEngineFamily
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import com.quixotic7.remotefm1.ui.faceplate.PresetBrowserNavCallbacks
import com.quixotic7.remotefm1.ui.faceplate.PresetBrowserNavigator
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.Theme
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchkeyEncoderBridgeTest {

    @After
    fun cleanupNavigator() {
        PresetBrowserNavigator.unregister()
    }

    private fun cc(cc: Int, value: Int, ch: Int = 1): ByteArray =
        byteArrayOf((0xB0 or ((ch - 1) and 0x0F)).toByte(), (cc and 0x7F).toByte(), (value and 0x7F).toByte())

    private fun dummyTheme(): Theme {
        val c = Rgb.hex("#2CE6FF")!!
        return Theme(
            name = "Test",
            body = Rgb.hex("#17191D")!!,
            label = Rgb.hex("#E2E7EF")!!,
            bed = Rgb.hex("#101216")!!,
            key = Rgb.hex("#24272D")!!,
            hi = Rgb.hex("#353941")!!,
            lo = Rgb.hex("#07080A")!!,
            keyText = Rgb.hex("#F1F5FA")!!,
            knob = Rgb.hex("#111317")!!,
            mark = Rgb.hex("#FF7028")!!,
            bezel = Rgb.hex("#08090C")!!,
            lcd = Rgb.hex("#0B1319")!!,
            ink = c,
            led = c,
            ledOff = Rgb.hex("#4A4E55")!!,
        )
    }

    @Test
    fun relativeEncoderFeatureCcAndDawAutoRel2cDecodeCleanly() {
        // Feature Control CC 0x45 (69) on Channel 7 (0xB6) without breaking buildFeatureControlCcs
        assertEquals(2, LaunchkeyProfile.buildFeatureControlCcs(true).size)
        assertArrayEquals(
            byteArrayOf(0xB6.toByte(), 0x45.toByte(), 0x7F.toByte()),
            LaunchkeyProfile.buildRelativeEncoderModeCc(true),
        )
        assertArrayEquals(
            byteArrayOf(0xB6.toByte(), 0x45.toByte(), 0x00.toByte()),
            LaunchkeyProfile.buildRelativeEncoderModeCc(false),
        )

        // Conservative default preserves ABSOLUTE even when isDawPort = true unless MK4_DAW_AUTO is explicitly requested
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 0, value = 1, delta = 0, isRelative = false, channel = 16)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(21, 1, ch = 16), isDawPort = true),
        )
        // isDawPort = true + MK4_DAW_AUTO uses REL2C on Launchkey MK4 encoders (ignoring 0 & 64)
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 0, value = null, delta = 1, isRelative = true, channel = 16)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(21, 1, ch = 16), encoderMode = EncoderMode.MK4_DAW_AUTO, isDawPort = true),
        )
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 3, value = null, delta = -3, isRelative = true, channel = 16)),
            translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(24, 125, ch = 16), encoderMode = EncoderMode.MK4_DAW_AUTO, isDawPort = true),
        )
        assertTrue(translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(21, 0, ch = 16), encoderMode = EncoderMode.MK4_DAW_AUTO, isDawPort = true).isEmpty())
        assertTrue(translateMidiEvent(MidiControllerProfile.NOVATION_LK_MK4, cc(21, 64, ch = 16), encoderMode = EncoderMode.MK4_DAW_AUTO, isDawPort = true).isEmpty())

        // MK4_DAW_AUTO on DAW port -> REL2C; Ch 16 without DAW port & Ch 1 User Mode -> ABSOLUTE
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 7, value = 127, delta = 0, isRelative = false, channel = 16)),
            translateMidiEvent(
                MidiControllerProfile.NOVATION_LK_MK4,
                cc(28, 127, ch = 16),
                encoderMode = EncoderMode.MK4_DAW_AUTO,
                isDawPort = false,
            ),
        )
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 7, value = null, delta = -1, isRelative = true, channel = 16)),
            translateMidiEvent(
                MidiControllerProfile.NOVATION_LK_MK4,
                cc(28, 127, ch = 16),
                encoderMode = EncoderMode.MK4_DAW_AUTO,
                isDawPort = true,
            ),
        )
        assertEquals(
            listOf(Action.KnobTurn(knobIndex = 7, value = 92, delta = 0, isRelative = false, channel = 1)),
            translateMidiEvent(
                MidiControllerProfile.NOVATION_LK_MK4,
                cc(28, 92, ch = 1),
                encoderMode = EncoderMode.MK4_DAW_AUTO,
            ),
        )
    }

    @Test
    fun encoderBridgeCyclesThreeBanksAndRoutesParamMacrosAndBrowse() {
        val bridge = LaunchkeyEncoderBridge()
        assertEquals(LaunchkeyEncoderBank.PARAM_8, bridge.bank)
        assertEquals(LaunchkeyEncoderBank.MACROS, bridge.cycleBank(1))
        assertEquals(LaunchkeyEncoderBank.BROWSE, bridge.cycleBank(1))
        assertEquals(LaunchkeyEncoderBank.PARAM_8, bridge.cycleBank(1))
        assertEquals(LaunchkeyEncoderBank.BROWSE, bridge.cycleBank(-1))
        assertEquals(LaunchkeyEncoderBank.MACROS, bridge.cycleBank(-1))
        assertEquals(LaunchkeyEncoderBank.PARAM_8, bridge.cycleBank(-1))

        // PARAM_8 routes all 8 encoders to TurnKnob
        val paramOut = bridge.onKnobTurn(0, delta = 2, value = null) { idx -> if (idx == 0) "CUTOFF" else null }
        assertEquals(
            listOf(LaunchkeyEncoderAction.TurnKnob(knobIndex = 0, delta = 2, oledLabel = "CUTOFF", oledValue = "+2")),
            paramOut,
        )

        // MACROS bank adjusts macroValues smoothly by delta * 2 (clamped 0..127)
        bridge.cycleBank(1)
        assertEquals(LaunchkeyEncoderBank.MACROS, bridge.bank)
        val macUp = bridge.onKnobTurn(2, delta = 3, value = null)
        assertEquals(
            listOf(LaunchkeyEncoderAction.SendMacro(macroIndex = 2, value = 70, oledLabel = "FILT", oledValue = "70")),
            macUp,
        )
        assertEquals(70, bridge.macroValues[2])
        val macClampLow = bridge.onKnobTurn(2, delta = -100, value = null)
        assertEquals(
            listOf(LaunchkeyEncoderAction.SendMacro(macroIndex = 2, value = 0, oledLabel = "FILT", oledValue = "0")),
            macClampLow,
        )
        val macDirect = bridge.onKnobTurn(5, delta = 0, value = 111)
        assertEquals(
            listOf(LaunchkeyEncoderAction.SendMacro(macroIndex = 5, value = 111, oledLabel = "SPAC", oledValue = "111")),
            macDirect,
        )

        // BROWSE bank: Enc 1..4 still tweak params, Enc 5..8 debounce via browseAccumulators (threshold 2)
        bridge.cycleBank(1)
        assertEquals(LaunchkeyEncoderBank.BROWSE, bridge.bank)
        val browseLowKnob = bridge.onKnobTurn(1, delta = -1, value = null) { "RESO" }
        assertEquals(
            listOf(LaunchkeyEncoderAction.TurnKnob(knobIndex = 1, delta = -1, oledLabel = "RESO", oledValue = "-1")),
            browseLowKnob,
        )

        // Single click (+1) does not trigger yet; 2nd click triggers 1 step
        assertTrue(bridge.onKnobTurn(7, delta = 1, value = null).isEmpty())
        assertEquals(listOf(LaunchkeyEncoderAction.StepPreset(1)), bridge.onKnobTurn(7, delta = 1, value = null))

        // Fast rotary spin (+5) emits 1 clean step without overshooting
        assertEquals(listOf(LaunchkeyEncoderAction.StepPreset(1)), bridge.onKnobTurn(7, delta = 5, value = null))
        assertEquals(0, bridge.browseAccumulators[3])

        // Enc 5 -> SelectTrack, Enc 6 -> StepCategory, Enc 7 -> StepEngine
        assertEquals(listOf(LaunchkeyEncoderAction.SelectTrack(1)), bridge.onKnobTurn(4, delta = 2, value = null))
        assertEquals(listOf(LaunchkeyEncoderAction.StepCategory(1)), bridge.onKnobTurn(5, delta = 2, value = null))
        assertEquals(Cat2.BASS, bridge.currentCat2())
        assertEquals(listOf(LaunchkeyEncoderAction.StepEngine(-1)), bridge.onKnobTurn(6, delta = -2, value = null))
    }

    @Test
    fun shiftOverrideTouchToPeekAndContextNavBehaveCorrectly() {
        val bridge = LaunchkeyEncoderBridge()
        assertEquals(LaunchkeyEncoderBank.PARAM_8, bridge.bank)
        bridge.shiftHeld = true

        // Shift + Enc 5..8 enters browse zone even while on PARAM_8
        assertEquals(listOf(LaunchkeyEncoderAction.StepEngine(1)), bridge.onKnobTurn(6, delta = 2, value = null))
        // Shift + Enc 0..3 still controls synth params
        assertEquals(
            listOf(LaunchkeyEncoderAction.TurnKnob(0, 1, "CUTOFF", "+1")),
            bridge.onKnobTurn(0, delta = 1, value = null) { "CUTOFF" },
        )

        // Release returns null (zero DSP mutation)
        assertNull(bridge.onTouch(TouchControlKind.ENCODER, 0, touched = false))
        assertNull(bridge.onTouch(TouchControlKind.FADER, 0, touched = false))

        // Touch in Shift/Browse Enc 5..8 peeks TRACK / CATEGORY / ENGINE / PRESET
        assertEquals(
            LaunchkeyEncoderAction.ShowOledTemp("TRACK", "T1"),
            bridge.onTouch(TouchControlKind.ENCODER, 4, touched = true),
        )
        assertEquals(
            LaunchkeyEncoderAction.ShowOledTemp("CATEGORY", "PAD"),
            bridge.onTouch(TouchControlKind.ENCODER, 5, touched = true, categoryLabel = "PAD"),
        )
        assertEquals(
            LaunchkeyEncoderAction.ShowOledTemp("ENGINE", "#53 SURGE"),
            bridge.onTouch(TouchControlKind.ENCODER, 6, touched = true, engineLabel = "#53 SURGE"),
        )
        assertEquals(
            LaunchkeyEncoderAction.ShowOledTemp("PRESET", "Warm Pad"),
            bridge.onTouch(TouchControlKind.ENCODER, 7, touched = true, presetLabel = "Warm Pad"),
        )

        // Touch in PARAM_8 & MACROS
        bridge.shiftHeld = false
        assertEquals(
            LaunchkeyEncoderAction.ShowOledTemp("CUTOFF", "74%"),
            bridge.onTouch(
                TouchControlKind.ENCODER,
                0,
                touched = true,
                paramLabel = { "CUTOFF" },
                paramValueText = { "74%" },
            ),
        )
        bridge.bank = LaunchkeyEncoderBank.MACROS
        bridge.syncMacro(0, 108)
        assertEquals(
            LaunchkeyEncoderAction.ShowOledTemp("TIMB", "108"),
            bridge.onTouch(TouchControlKind.ENCODER, 0, touched = true),
        )

        // Fader Touch 0..8 peeks MASTER / T1..T4 VOL / REVERB / DELAY / SCENE MIX / BPM
        val expectedFaderLabels = listOf("MASTER", "T1 VOL", "T2 VOL", "T3 VOL", "T4 VOL", "REVERB", "DELAY", "SCENE MIX", "BPM")
        expectedFaderLabels.forEachIndexed { idx, expected ->
            assertEquals(
                LaunchkeyEncoderAction.ShowOledTemp(expected, "90"),
                bridge.onTouch(TouchControlKind.FADER, idx, touched = true, faderValueText = { "90" }),
            )
        }

        // Context-aware Nav buttons
        assertEquals(
            listOf(LaunchkeyEncoderAction.StepPreset(1)),
            bridge.handleNavForBrowserOrSurface(NavCommand.TRACK_NEXT, browserOpen = true, shiftHeld = false),
        )
        assertEquals(
            listOf(LaunchkeyEncoderAction.StepCategory(-1)),
            bridge.handleNavForBrowserOrSurface(NavCommand.PAGE_UP, browserOpen = true, shiftHeld = false),
        )
        assertEquals(
            listOf(LaunchkeyEncoderAction.StepEngine(-1)),
            bridge.handleNavForBrowserOrSurface(NavCommand.TRACK_PREV, browserOpen = false, shiftHeld = true),
        )
        assertEquals(
            listOf(LaunchkeyEncoderAction.SwitchEncoderBank(LaunchkeyEncoderBank.BROWSE)),
            bridge.handleNavForBrowserOrSurface(NavCommand.PAGE_DOWN, browserOpen = false, shiftHeld = true),
        )
        assertEquals(
            listOf(LaunchkeyEncoderAction.SelectTrack(1)),
            bridge.handleNavForBrowserOrSurface(NavCommand.TRACK_NEXT, browserOpen = false, shiftHeld = false),
        )
        assertTrue(bridge.handleNavForBrowserOrSurface(NavCommand.PAGE_UP, browserOpen = false, shiftHeld = false).isEmpty())

        // Engine stepper wraps across all 69 consolidated FRANKENLUCCA_ENGINES cleanly
        assertEquals(69, FRANKENLUCCA_ENGINES.size)
        val nextEng = bridge.stepEngineId(FRANKENLUCCA_ENGINES.first().id, 1)
        assertEquals(FRANKENLUCCA_ENGINES[1].id, nextEng)
        val wrappedEng = bridge.stepEngineId(FRANKENLUCCA_ENGINES.last().id, 1)
        assertEquals(FRANKENLUCCA_ENGINES.first().id, wrappedEng)

        val samplePreset = CatalogPreset(
            id = "p1",
            name = "Deep Space Pad",
            shortName = "Deep Space",
            source = PresetSource.FACTORY,
            engineId = 53,
            engineName = "SURGE",
            family = WorkstationEngineFamily.WAVETABLE_HYBRID_ENSEMBLE,
            cat2 = Cat2.PAD,
        )
        val (l1, l2) = bridge.formatBrowseOled(samplePreset)
        assertEquals("T2 #53 SURGE", l1)
        assertEquals("Deep Space Pad", l2)
    }

    @Test
    fun dawOledMixedCaseEngineIdAndPadColorOverridesWork() {
        val state = LaunchkeyDawState(
            theme = dummyTheme(),
            activeTrack = 0,
            engineId = 53,
            engineName = "SURGE v2",
            presetName = "Warm Analog Pad 01",
            pageName = "FILTER",
            padBankBanner = "FX",
            mixPreservingCase = true,
        )
        val line1 = state.oledLine1()
        val line2 = state.oledLine2()
        assertEquals("T1 #53 SURGE v2", line1)
        assertTrue(line1.length <= LaunchkeyProfile.OLED_MAX_LINE_CHARS)
        assertTrue(line2.length <= LaunchkeyProfile.OLED_MAX_LINE_CHARS)
        assertTrue("Expected preset prefix and /FX indicator in '$line2'", line2.endsWith("/FX"))

        // Explicit 16-pad override colors take precedence in LaunchkeyDawSyncEngine
        val overrideColors = List(16) { idx -> LaunchkeyProfile.PadRgb7(idx * 5, 100, 120 - idx * 5) }
        val packets = LaunchkeyProfile.buildPadSysExMessages(0x14, overrideColors, useDawNoteIds = true)
        assertEquals(16, packets.size)
        assertEquals(0.toByte(), packets[0][9])
        assertEquals(100.toByte(), packets[0][10])
        assertEquals(120.toByte(), packets[0][11])
        assertEquals(75.toByte(), packets[15][9])

        val sent = ArrayList<ByteArray>()
        val transport = object : LaunchkeyDawTransport {
            override fun start(onDevicesChanged: () -> Unit) {}
            override fun stop() {}
            override fun candidates() = listOf(
                DawPortCandidate(1, "Launchkey MK4 49", portNumber = 1, portName = "Launchkey MK4 49 DAW", totalInputPortsOnDevice = 2)
            )
            override fun open(port: DawPortCandidate, onOpened: (Boolean) -> Unit) = onOpened(true)
            override fun close() {}
            override fun send(bytes: ByteArray): Boolean {
                sent.add(bytes.copyOf())
                return true
            }
        }
        val engine = LaunchkeyDawSyncEngine(transport)
        engine.syncState(state.copy(padColorsOverride = overrideColors), nowMs = 0L)
        engine.start(nowMs = 100L)
        // Enable DAW (1) + 2 feature CCs (2) + 16 pads + 1 OLED = 20
        assertEquals(20, sent.size)
        val pad0Packet = sent[3]
        assertArrayEquals(packets[0], pad0Packet)
    }

    @Test
    fun presetBrowserNavigatorRegistersStepsAndUnregistersCleanly() {
        assertFalse(PresetBrowserNavigator.isRegistered)
        assertFalse(PresetBrowserNavigator.stepPreset(1))

        val events = ArrayList<String>()
        val cb = PresetBrowserNavCallbacks(
            stepPreset = { d -> events.add("preset:$d") },
            stepCategory = { d -> events.add("cat:$d") },
            stepEngine = { d -> events.add("eng:$d") },
            commitAndClose = { events.add("close") },
        )
        PresetBrowserNavigator.register(cb)
        assertTrue(PresetBrowserNavigator.isRegistered)

        assertTrue(PresetBrowserNavigator.stepPreset(1))
        assertTrue(PresetBrowserNavigator.stepCategory(-1))
        assertTrue(PresetBrowserNavigator.stepEngine(1))
        assertTrue(PresetBrowserNavigator.commitAndClose())
        assertEquals(listOf("preset:1", "cat:-1", "eng:1", "close"), events)

        PresetBrowserNavigator.unregister(cb)
        assertFalse(PresetBrowserNavigator.isRegistered)
        assertNotNull(events)
    }
}
