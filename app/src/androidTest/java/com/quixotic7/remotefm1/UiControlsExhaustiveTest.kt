// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.preset.BundledDataPackInstaller
import com.quixotic7.remotefm1.preset.InMemoryFavoritesStore
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.Overlay
import com.quixotic7.remotefm1.ui.SheetPageId
import com.quixotic7.remotefm1.ui.faceplate.DisplayScale
import com.quixotic7.remotefm1.ui.faceplate.DisplayScaleStore
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePrefs
import com.quixotic7.remotefm1.ui.faceplate.DisplayToneStore
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.FaceplateView
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.KeybedZoomPrefs
import com.quixotic7.remotefm1.ui.faceplate.KnobPrecision
import com.quixotic7.remotefm1.ui.faceplate.LinearMidiSourceUiState
import com.quixotic7.remotefm1.ui.faceplate.LinearMidiUiState
import com.quixotic7.remotefm1.ui.faceplate.PadLedStyle
import com.quixotic7.remotefm1.ui.faceplate.PanelChip
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.PitchModSpec
import com.quixotic7.remotefm1.ui.faceplate.RailSlotAction
import com.quixotic7.remotefm1.ui.faceplate.ScreenProtector
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Exhaustive Compose instrumentation regression suite for all interactive Workstation (`WS`),
 * `DECK` toggle, `MUTATE` configurator, `PADS` 4x4, and `LAB` (Studio Deck v4.1.0) controls.
 */
@RunWith(AndroidJUnit4::class)
class UiControlsExhaustiveTest {
    @get:Rule val rule = createComposeRule()

    private val ctx: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val tokens by lazy {
        ThemeTokens(ctx.assets.open("tokens.json").bufferedReader().readText())
    }

    @Before
    @After
    fun resetStores() {
        DisplayScaleStore.resetForTest()
        DisplayToneStore.resetForTest()
        KeybedSettingsStore.resetForTest(isTablet = true)
        ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE).edit()
            .remove(DisplayScale.PREF_KEY)
            .remove(DisplayTonePrefs.KEY_PRESET)
            .remove(DisplayTonePrefs.KEY_SATURATION)
            .remove(DisplayTonePrefs.KEY_BRIGHTNESS)
            .remove(HostKeybedMode.PREF_KEY)
            .remove(KeybedZoomPrefs.KEY)
            .commit()
    }

    private fun tick(ms: Long = 300) = rule.mainClock.advanceTimeBy(ms)

    private fun SemanticsNodeInteraction.scrollToWithClock(): SemanticsNodeInteraction {
        rule.mainClock.autoAdvance = true
        try {
            performScrollTo()
        } finally {
            rule.mainClock.autoAdvance = false
        }
        tick()
        return this
    }

    private fun buildSampleCatalog(): Pair<PresetCatalog, BundledDataPackInstaller> {
        val cat = PresetCatalog(favoritesStore = InMemoryFavoritesStore())
        cat.loadFactoryCatalogJson(
            """
            {
              "engines": [
                {"id": 53, "name": "SURGE", "family": "Wavetable, Hybrid & Ensemble", "rank": 0, "npresets": 1},
                {"id": 56, "name": "VA PRO", "family": "Analog & Bass", "rank": 1, "npresets": 2}
              ],
              "presets": [
                {"engine": 53, "engine_name": "SURGE", "family": "Wavetable, Hybrid & Ensemble", "index": 0, "name": "Warm Surge Pad", "cat2": 3, "cat_name": "PAD"},
                {"engine": 56, "engine_name": "VA PRO", "family": "Analog & Bass", "index": 0, "name": "Init Saw Lead", "cat2": 2, "cat_name": "LEAD"},
                {"engine": 56, "engine_name": "VA PRO", "family": "Analog & Bass", "index": 1, "name": "Jupiter Acid Bass", "cat2": 1, "cat_name": "BASS"}
              ]
            }
            """.trimIndent(),
        )
        val tmpRoot = File(ctx.cacheDir, "ui_controls_exhaustive_test").apply { mkdirs() }
        val installer = BundledDataPackInstaller(internalRoot = tmpRoot, catalog = cat)
        return cat to installer
    }

    private fun showWorkstation(
        ui: FaceplateUi = FaceplateUi(),
        poll: Boolean = true,
    ): Pair<RecordingEngine, PanelFeed> {
        val e = RecordingEngine()
        val feed = PanelFeed(e)
        val (catalog, installer) = buildSampleCatalog()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.size(1194.dp, 834.dp)) {
                FaceplateView(
                    feed = feed,
                    ui = remember { ui },
                    theme = tokens.presets[0],
                    chip = PanelChip.NATIVE_MC,
                    protector = remember { ScreenProtector(null) },
                    kind = FaceplateLayout.Kind.PAD_LANDSCAPE,
                    presetCatalog = catalog,
                    dataPackInstaller = installer,
                    poll = poll,
                )
            }
        }
        tick()
        return e to feed
    }

    @Test
    fun wsControlsTransportPanicResetRailsRibbonAndWheelsWork() {
        val ui = FaceplateUi()
        val (e, feed) = showWorkstation(ui)

        // ---- 1. PRST open / select / close (QuickNav pill & console PRST button)
        rule.onNodeWithTag("quick-preset-browser", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("preset-browser-overlay").assertIsDisplayed()
        rule.onNodeWithTag("preset-row-rom:56:1").performClick()
        rule.waitUntil(3000) {
            e.sysexEvents.any { it.contentEquals(PresetCatalog.buildRomPresetSysEx(56, 1)) }
        }
        assertEquals("rom:56:1", ui.activePresetId)
        assertEquals("Jupiter Acid Bass", ui.activePresetName)
        rule.onNodeWithTag("preset-browser-close").performClick()
        tick()
        assertTrue(rule.onAllNodesWithTag("preset-browser-overlay").fetchSemanticsNodes().isEmpty())

        // Console PRST button also opens Preset Browser
        rule.onNodeWithTag("button-PRST", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick()
        rule.onNodeWithTag("preset-browser-overlay").assertIsDisplayed()
        rule.onNodeWithTag("preset-browser-close").performClick()
        tick()

        // ---- 2. PLAY (v5.24 transport SysEx), REC, HELP, OCT-/OCT+, HOME, SAVE, EDIT console buttons
        e.sysexEvents.clear()
        rule.onNodeWithTag("button-PLAY", useUnmergedTree = true)
            .assertIsDisplayed()
            .performTouchInput { down(center); up() }
        tick(120)
        assertTrue(
            "Expected v5.24 transport Play SysEx for PLAY",
            e.sysexEvents.any { it.contentEquals(WorkstationSysEx.encodeV524Transport(1)) },
        )

        e.events.clear()
        for (lbl in listOf(
            PanelLabel.REC,
            PanelLabel.HOME,
            PanelLabel.SAVE,
            PanelLabel.EDIT,
            PanelLabel.OCT_DOWN,
            PanelLabel.OCT_UP,
        )) {
            rule.onNodeWithTag("button-${lbl.legend}", useUnmergedTree = true)
                .assertIsDisplayed()
                .performTouchInput { down(center); up() }
            tick(120)
            val id = lbl.ordinal + 100
            val btnEvents = e.of(RfmEngine.EV_BUTTON)
            assertTrue("Expected press for ${lbl.legend}", btnEvents.any { it.second == id && it.third == 1 })
            assertTrue("Expected release for ${lbl.legend}", btnEvents.any { it.second == id && it.third == 0 })
        }

        // HELP chord [GLO + EDIT]
        e.events.clear()
        rule.onNodeWithTag("button-HELP", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick(250)
        val gloId = PanelLabel.GLO.ordinal + 100
        val editId = PanelLabel.EDIT.ordinal + 100
        assertTrue(e.of(RfmEngine.EV_BUTTON).any { it.second == gloId && it.third == 1 })
        assertTrue(e.of(RfmEngine.EV_BUTTON).any { it.second == editId && it.third == 1 })
        assertTrue(e.of(RfmEngine.EV_BUTTON).any { it.second == gloId && it.third == 0 })

        // ---- 3. PANIC sends CC 123 across all 16 MIDI channels
        e.midiEvents.clear()
        rule.onNodeWithTag("button-PANIC", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick()
        val panicChannels = e.midiEvents
            .filter { (b, toFw) -> toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xB0 && (b[1].toInt() and 0xFF) == 123 }
            .map { (b, _) -> b[0].toInt() and 0x0F }
            .toSet()
        assertEquals((0 until 16).toSet(), panicChannels)

        // ---- 4. RST short-tap + long-press dialog (Page / Group / Track / Cancel)
        e.sysexEvents.clear()
        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.resetPage()) })

        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).performTouchInput { longClick() }
        tick()
        rule.onNodeWithTag("reset-dialog").assertIsDisplayed()
        rule.onNodeWithTag("reset-cancel-btn").performClick()
        tick()
        assertTrue(rule.onAllNodesWithTag("reset-dialog").fetchSemanticsNodes().isEmpty())

        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).performTouchInput { longClick() }
        tick()
        rule.onNodeWithTag("reset-group-btn").performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.resetGroup()) })

        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).performTouchInput { longClick() }
        tick()
        rule.onNodeWithTag("reset-track-btn").performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.resetTrack(0)) })

        // ---- 5. Side-rail buttons (OLED left/right rails) & bank steppers & utility pills & ribbon
        rule.onNodeWithTag("oled-left-rail", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("oled-right-rail", useUnmergedTree = true).assertIsDisplayed()
        e.sysexEvents.clear()
        rule.onNodeWithTag("rail-page-plus", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick(120)
        rule.onNodeWithTag("rail-page-minus", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick(120)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.pageStep(1)) })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.pageStep(-1)) })

        e.sysexEvents.clear()
        rule.onNodeWithTag("rail-preset-minus", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick(120)
        rule.onNodeWithTag("rail-preset-plus", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick(120)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.presetStepInEngine(-1)) })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.presetStepInEngine(1)) })

        for (def in RailSlotAction.DEFAULT_LEFT + RailSlotAction.DEFAULT_RIGHT) {
            rule.onNodeWithTag(def.tag, useUnmergedTree = true).assertIsDisplayed()
        }

        if (rule.onAllNodesWithTag("rail-step-lock", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            val stepLockBefore = ui.knobStepLock
            rule.onNodeWithTag("rail-step-lock", useUnmergedTree = true).performClick()
            tick()
            assertEquals(!stepLockBefore, ui.knobStepLock)
        }

        if (rule.onAllNodesWithTag("rail-fine", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag("rail-fine", useUnmergedTree = true).performClick()
            tick()
            assertEquals(KnobPrecision.FINE, feed.knobPrecision)
            rule.onNodeWithTag("rail-fine", useUnmergedTree = true).performClick()
            tick()
        }

        if (rule.onAllNodesWithTag("rail-hold", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag("rail-hold", useUnmergedTree = true).performClick()
            tick()
            assertTrue(ui.arpLatchActive)
            assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.arpLatch(null)) })
        }

        if (rule.onAllNodesWithTag("rail-snap", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            e.sysexEvents.clear()
            rule.onNodeWithTag("rail-snap", useUnmergedTree = true).performClick()
            tick()
            assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.manualSnapshot()) })
        }

        // Compare A/B & Mod Matrix quick pills
        e.sysexEvents.clear()
        rule.onNodeWithTag("quick-compare", useUnmergedTree = true).performClick()
        tick()
        assertTrue(ui.compareHasA)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.compareSnapshot()) })
        rule.onNodeWithTag("quick-compare", useUnmergedTree = true).performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.compareToggle()) })

        rule.onNodeWithTag("quick-mod", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("mod-matrix-overlay").assertIsDisplayed()
        rule.onNodeWithTag("mod-close").performClick()
        tick()

        // Keybed AT toggle (Poly + Channel Aftertouch)
        rule.onNodeWithTag("keybed-at-toggle", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("keybed-at-toggle", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()

        // Ribbon mode pill & track drag
        rule.onNodeWithTag("ribbon-strip", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("ribbon-mode-pill", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("ribbon-track", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.25f, centerY))
            moveTo(Offset(width * 0.75f, centerY))
            up()
        }
        tick()

        // ---- 6. Pitch Wheel spring-back vs Mod Wheel non-return on release & strict reset contract
        e.midiEvents.clear()
        rule.onNodeWithTag("wheel-pitch", useUnmergedTree = true).performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.12f))
            up()
        }
        tick(2000)
        val pitchEvents = e.midiEvents.filter { (b, toFw) -> toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xE0 }
        assertTrue("Pitch wheel emitted bend events", pitchEvents.isNotEmpty())
        val maxPitch = pitchEvents.maxOf { (b, _) -> (b[1].toInt() and 0x7F) or ((b[2].toInt() and 0x7F) shl 7) }
        val finalPitchBytes = pitchEvents.last().first
        val finalPitch = (finalPitchBytes[1].toInt() and 0x7F) or ((finalPitchBytes[2].toInt() and 0x7F) shl 7)
        assertTrue("Pitch wheel bent above center ($maxPitch)", maxPitch > PitchModSpec.PITCH_CENTER)
        assertEquals("Pitch wheel spring-returned to 0x2000", PitchModSpec.PITCH_CENTER, finalPitch)

        // Mod Wheel latches high on finger lift AND stays latched across idle + non-reset actions
        e.midiEvents.clear()
        rule.onNodeWithTag("wheel-mod", useUnmergedTree = true).performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.12f))
            up()
        }
        tick(2000)
        assertTrue("Mod Wheel must NOT return on finger release (was ${ui.externalModNorm})", ui.externalModNorm > 0.6f)
        val latchedModBeforeTap = ui.externalModNorm

        // Non-reset action (TAP / PLAY / Part Select) must NOT reset Mod Wheel
        rule.onNodeWithTag("perf-tap", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick(500)
        assertEquals("Mod Wheel stayed latched after perf-tap", latchedModBeforeTap, ui.externalModNorm, 0.001f)

        // Reset #1: RST resets Mod Wheel strictly to 0 and emits CC#1 = 0
        e.midiEvents.clear()
        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).performClick()
        tick(300)
        assertEquals(0f, ui.externalModNorm, 0.001f)
        val modAfterRst = e.midiEvents.lastOrNull { (b, toFw) ->
            toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xB0 && (b[1].toInt() and 0xFF) == 1
        }
        assertEquals(0, (modAfterRst?.first?.get(2)?.toInt() ?: -1) and 0x7F)

        // Reset #2: Engine change resets Mod Wheel strictly to 0
        rule.onNodeWithTag("wheel-mod", useUnmergedTree = true).performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.12f))
            up()
        }
        tick(300)
        assertTrue(ui.externalModNorm > 0.6f)
        e.midiEvents.clear()
        rule.onNodeWithTag("engine-next", useUnmergedTree = true).performClick()
        tick(300)
        assertEquals(0f, ui.externalModNorm, 0.001f)
        assertEquals(
            0,
            (e.midiEvents.lastOrNull { (b, toFw) ->
                toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xB0 && (b[1].toInt() and 0xFF) == 1
            }?.first?.get(2)?.toInt() ?: -1) and 0x7F,
        )

        // Reset #3: Preset change (both rail PRST+ and Preset Browser selection) resets Mod Wheel strictly to 0
        rule.onNodeWithTag("wheel-mod", useUnmergedTree = true).performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.12f))
            up()
        }
        tick(300)
        assertTrue(ui.externalModNorm > 0.6f)
        rule.onNodeWithTag("rail-preset-plus", useUnmergedTree = true).performTouchInput { down(center); up() }
        tick(300)
        assertEquals(0f, ui.externalModNorm, 0.001f)

        rule.onNodeWithTag("wheel-mod", useUnmergedTree = true).performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.12f))
            up()
        }
        tick(300)
        assertTrue(ui.externalModNorm > 0.6f)
        rule.onNodeWithTag("quick-preset-browser", useUnmergedTree = true).performClick()
        tick()
        // v5.28: Browser defaults to ENG ONLY — toggle ENG|ALL so rom:56:0 (VA PRO) is visible
        rule.onNodeWithTag("preset-browser-eng-toggle").performClick()
        tick()
        rule.onNodeWithTag("preset-row-rom:56:0").performClick()
        tick(500)
        assertEquals(0f, ui.externalModNorm, 0.001f)
        rule.onNodeWithTag("preset-browser-close").performClick()
        tick()
    }

    @Test
    fun mutateShortTapAndMutateConfigPopoverEmitAllSmartMutateSysEx() {
        val ui = FaceplateUi()
        val (e, _) = showWorkstation(ui, poll = false)

        // Short tap on MUTATE triggers immediate smartMutateNow without opening popover
        e.sysexEvents.clear()
        rule.onNodeWithTag("perf-mutate", useUnmergedTree = true)
            .assertIsDisplayed()
            .performTouchInput { down(center); up() }
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.smartMutateNow(0)) })
        assertFalse(ui.mutateConfigOpen)
        assertTrue(rule.onAllNodesWithTag("mutate-config-popover").fetchSemanticsNodes().isEmpty())

        // Gear badge opens MutateConfigPopover
        e.sysexEvents.clear()
        rule.onNodeWithTag("perf-mutate-cfg", useUnmergedTree = true)
            .assertIsDisplayed()
            .performTouchInput { down(center); up() }
        tick()
        assertTrue(ui.mutateConfigOpen)
        rule.onNodeWithTag("mutate-config-popover").assertIsDisplayed()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.smartMutateGet(0)) })

        // Toggle all 8 group masks (0..7)
        for (idx in 0 until 8) {
            val beforeMask = ui.smartMutate.groupMask
            rule.onNodeWithTag("mutate-grp-$idx").assertIsDisplayed().performClick()
            tick()
            assertEquals("Group bit $idx toggled", beforeMask xor (1 shl idx), ui.smartMutate.groupMask)
        }

        // Intensity slider drag -> updates intensityPct & sends smartMutateSet
        val pctBefore = ui.smartMutate.intensityPct
        e.sysexEvents.clear()
        rule.onNodeWithTag("mutate-intensity-slider").assertIsDisplayed().performTouchInput {
            down(Offset(width * 0.75f, centerY))
            moveTo(Offset(width * 0.88f, centerY))
            up()
        }
        tick()
        assertTrue(
            "Expected intensityPct to change or smartMutateSet emitted (was $pctBefore, now ${ui.smartMutate.intensityPct})",
            ui.smartMutate.intensityPct != pctBefore ||
                e.sysexEvents.any { b -> b.size >= 8 && b[5] == WorkstationSysEx.CMD_SMART_MUTATE && b[6] == 1.toByte() },
        )

        // Toggle all 3 guardrails (0..2)
        for (idx in 0 until 3) {
            val beforeGuard = ui.smartMutate.guardFlags
            rule.onNodeWithTag("mutate-guard-$idx").assertIsDisplayed().performClick()
            tick()
            assertEquals("Guardrail bit $idx toggled", beforeGuard xor (1 shl idx), ui.smartMutate.guardFlags)
        }

        // GO / UNDO / A/B / REVERT
        e.sysexEvents.clear()
        rule.onNodeWithTag("mutate-cfg-go").assertIsDisplayed().performClick()
        tick()
        val expectedGo = WorkstationSysEx.smartMutateNow(
            0,
            ui.smartMutate.groupMask,
            ui.smartMutate.intensityPct,
            ui.smartMutate.guardFlags,
        )
        assertTrue("GO emitted inline smartMutateNow", e.sysexEvents.any { it.contentEquals(expectedGo) })

        rule.onNodeWithTag("mutate-cfg-undo").assertIsDisplayed().performClick()
        tick()
        assertTrue("UNDO emitted smartMutateUndo", e.sysexEvents.any { it.contentEquals(WorkstationSysEx.smartMutateUndo(0)) })

        val abBefore = ui.smartMutate.abActive
        rule.onNodeWithTag("mutate-cfg-ab").assertIsDisplayed().performClick()
        tick()
        assertEquals(!abBefore, ui.smartMutate.abActive)
        assertTrue("A/B emitted smartMutateAbToggle", e.sysexEvents.any { it.contentEquals(WorkstationSysEx.smartMutateAbToggle(0)) })

        rule.onNodeWithTag("mutate-cfg-revert").assertIsDisplayed().performClick()
        tick()
        assertTrue("REVERT emitted smartMutateRevert", e.sysexEvents.any { it.contentEquals(WorkstationSysEx.smartMutateRevert(0)) })

        // Close popover
        rule.onNodeWithTag("mutate-cfg-close").assertIsDisplayed().performClick()
        tick()
        assertFalse(ui.mutateConfigOpen)
        assertTrue(rule.onAllNodesWithTag("mutate-config-popover").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun deckTogglePartAutoEnableAndPads4x4AllModesAndGridWork() {
        val ui = FaceplateUi()
        val (e, _) = showWorkstation(ui, poll = false)

        // ---- 1. DECK Toggle pill (replaces removed CTRL ViewSwitcher) + T5..T8 auto-enable + HIDE KB rails
        assertEquals(FaceplateUi.Page.FULL, ui.page)
        assertEquals(DisplayScale.X1_50, DisplayScaleStore.current)
        rule.onNodeWithTag("deck-toggle", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertTrue(ui.soundLabOpen)
        rule.onNodeWithTag("sound-lab-overlay").assertIsDisplayed()
        rule.onNodeWithTag("sound-lab-close", useUnmergedTree = true).performClick()
        tick()
        assertFalse(ui.soundLabOpen)

        // Tapping disabled T5 auto-enables it and selects track 4
        assertTrue(ui.isTrackDisabled(4))
        e.sysexEvents.clear()
        rule.onNodeWithTag("part-bank-toggle", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("part-t5", useUnmergedTree = true).performClick()
        tick()
        assertEquals(4, ui.selectedPart)
        assertFalse(ui.isTrackDisabled(4))
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.setTrackEnabled(4, WorkstationSysEx.TRACK_MODE_ON)) })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.partSelect(4)) })

        // Left/right screen-side quick nav rails stay visible when HIDE KB is active
        rule.runOnUiThread { ui.externalMidiKeyboardConnected = true }
        tick()
        rule.onNodeWithTag("keybed-hide-toggle", useUnmergedTree = true).performClick()
        tick()
        assertTrue(ui.effectiveHideKeysAndWheels)
        rule.onNodeWithTag("oled-left-rail", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("oled-right-rail", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("keybed-hide-toggle", useUnmergedTree = true).performClick()
        tick()
        rule.runOnUiThread { ui.externalMidiKeyboardConnected = false }
        tick()

        // ---- 2. PADS 4x4 Surface & All Sub-Modes
        rule.onNodeWithTag("surface-pads4x4", useUnmergedTree = true).performClick()
        tick()
        assertEquals(HostKeybedMode.PERF_PADS_4X4, KeybedSettingsStore.mode)
        rule.onNodeWithTag("pads-4x4", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("pads-grid", useUnmergedTree = true).assertIsDisplayed()

        // Scale/Chords mode: cycle root, scale, octave, hit pad -> MIDI Note On/Off
        e.midiEvents.clear()
        rule.onNodeWithTag("pads-scale-badge", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-scale-cycle", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-oct-up", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-oct-down", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-grid", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.12f, height * 0.12f))
            up()
        }
        tick()
        assertTrue(e.midiEvents.any { (b, toFw) -> toFw && (b[0].toInt() and 0xF0) == 0x90 })
        assertTrue(e.midiEvents.any { (b, toFw) -> toFw && (b[0].toInt() and 0xF0) == 0x80 })

        // Drums mode (with Core Note Repeat active after 3 clicks -> SysEx op 37 act 4)
        e.midiEvents.clear()
        e.sysexEvents.clear()
        rule.onNodeWithTag("pads-mode-drum", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-drum-ch", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-drum-repeat", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-drum-repeat", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-drum-repeat", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-grid", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.12f, height * 0.85f))
            up()
        }
        tick()
        assertTrue(
            e.midiEvents.any { (b, toFw) -> toFw && (b[0].toInt() and 0xF0) == 0x90 } ||
                e.sysexEvents.any { b -> b.size >= 8 && b[5] == 37.toByte() && b[6] == 4.toByte() },
        )

        // Samples mode (v5.35: dispatches Scene Matrix SysEx op 123 — zero CC 80..87 hijack)
        e.midiEvents.clear()
        e.sysexEvents.clear()
        rule.onNodeWithTag("pads-mode-sample", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-sample-bank", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-save-arm", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("pads-grid", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.12f, height * 0.12f))
            up()
        }
        tick()
        assertTrue(e.sysexEvents.any { b -> b.size >= 8 && b[5] == WorkstationSysEx.CMD_SCENE_MATRIX })
        assertFalse(e.midiEvents.any { (b, toFw) -> toFw && (b[0].toInt() and 0xF0) == 0xB0 })

        // FX Pads mode (momentary + latch + clear)
        e.sysexEvents.clear()
        rule.onNodeWithTag("pads-mode-fx", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-grid", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.12f, height * 0.12f))
            up()
        }
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.fxPad(0, 0, 0)) })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.fxPad(1, 0, 0)) })

        e.sysexEvents.clear()
        rule.onNodeWithTag("pads-fx-latch", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-grid", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.12f, height * 0.12f))
            up()
        }
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.fxPad(0, 0, 0)) })
        assertFalse(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.fxPad(1, 0, 0)) })
        rule.onNodeWithTag("pads-fx-clear", useUnmergedTree = true).performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.fxPad(1, 0, 0)) })

        // Arp Snaps & Waypoints modes + LED style + GenLab overlay
        rule.onNodeWithTag("pads-mode-arp", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-mode-wp", useUnmergedTree = true).performClick()
        tick()
        val styleBefore = ui.padLedStyle
        rule.onNodeWithTag("pads-led-style", useUnmergedTree = true).performClick()
        tick()
        assertEquals(styleBefore.next(), ui.padLedStyle)

        rule.onNodeWithTag("pads-gen-lab", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-genlab-overlay", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("pads-gen-lab", useUnmergedTree = true).performClick()
        tick()
    }

    @Test
    fun labStudioDeckAllSixTabsKeysPresetFxArpStepLinearMidiEnvAndXyzWork() {
        val ui = FaceplateUi()
        ui.linearMidi = LinearMidiUiState(
            loaded = true,
            fileName = "demo_song.mid",
            totalBars = 16,
            curBar = 0,
            bpmX10 = 1200,
            numSources = 2,
            sources = listOf(
                LinearMidiSourceUiState(srcIdx = 0, name = "Lead Synth", dstMode = 0, dstIdx = 0),
                LinearMidiSourceUiState(srcIdx = 1, name = "Bass Line", dstMode = 0, dstIdx = 1),
            ),
        )
        val (e, _) = showWorkstation(ui, poll = false)

        // Verify WS top-bar update pill visibility & click triggers updateDialogOpen
        ui.availableUpdate = com.quixotic7.remotefm1.firmware.UpdateNotice(
            newBuild = 41,
            newVersion = "5.2.0",
            url = "https://github.com/cibernakaq/FrankenLucca-Studio/releases/latest",
            firmware = emptyList(),
            signature = "b41|v5.2.0|",
        )
        tick()
        rule.onNodeWithTag("ws-update-pill", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertTrue(ui.updateDialogOpen)
        ui.updateDialogOpen = false
        ui.availableUpdate = null
        tick()

        // Open LAB Studio Deck (Geometry A Center-LCD Cockpit)
        rule.onNodeWithTag("quick-lab", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("sound-lab-overlay").assertIsDisplayed()
        rule.onNodeWithTag("deck-mini-scope", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-lcd-live", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-core-nav", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-lcd-sync", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("deck-lcd-sync", useUnmergedTree = true).performClick()
        tick()

        // Audition mini-keyboard toggle (KEYS) replaces ONLY lower half; center LCD remains visible
        rule.onNodeWithTag("deck-kbd-toggle", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("deck-lcd-live", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-mini-kbd", useUnmergedTree = true).assertIsDisplayed()
        e.midiEvents.clear()
        rule.onNodeWithTag("deck-mini-kbd", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.2f, height * 0.8f))
            up()
        }
        tick()
        assertTrue(e.midiEvents.any { (b, toFw) -> toFw && (b[0].toInt() and 0xF0) == 0x90 })
        assertTrue(e.midiEvents.any { (b, toFw) -> toFw && (b[0].toInt() and 0xF0) == 0x80 })
        rule.onNodeWithTag("deck-kbd-toggle", useUnmergedTree = true).performClick()
        tick()
        assertTrue(rule.onAllNodesWithTag("deck-mini-kbd", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Tab 0 (1 · SRC / OSC) — open Drawers via permanent DRAWERS ↗ launcher, switch to PARAM 8, close reveals Center LCD again
        rule.onNodeWithTag("studio-deck-tab-0", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("deck-drawers-open", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("deck-floating-drawer", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-src-view-param8", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("deck-floating-drawer", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-param8-sync", useUnmergedTree = true).assertIsDisplayed().performClick()
        rule.onNodeWithTag("deck-param8-slider-0", useUnmergedTree = true).assertIsDisplayed()
        // Switch inside drawer bar to FAUNA LAB floating drawer (`ED_CRV op 93`) and verify control emission
        e.sysexEvents.clear()
        rule.onNodeWithTag("deck-src-view-fauna", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("fauna-biolab-card", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("fauna-active-toggle", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertTrue(e.sysexEvents.any { b -> b.size >= 8 && b[5] == WorkstationSysEx.CMD_FAUNA_V2 && b[6] == 1.toByte() })
        rule.onNodeWithTag("deck-src-back-hw", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertTrue(rule.onAllNodesWithTag("deck-floating-drawer", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("deck-lcd-live", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-enc-mode-1", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("deck-enc-mode-0", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()

        // Tab 1 (2 · FLT / EQ) — confirm DRAWERS ↗ is also accessible from Filter tab
        rule.onNodeWithTag("studio-deck-tab-1", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("deck-drawers-open", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("deck-floating-drawer", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("deck-drawer-close", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertTrue(rule.onAllNodesWithTag("deck-floating-drawer", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        e.sysexEvents.clear()
        rule.onNodeWithTag("flt1-mode-next", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("flt2-route-1", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("flt-subtab-1", useUnmergedTree = true).scrollToWithClock().assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("draw-flt-canvas", useUnmergedTree = true).scrollToWithClock().assertIsDisplayed()
        rule.onNodeWithTag("draw-flt-toggle", useUnmergedTree = true).scrollToWithClock().performClick()
        rule.onNodeWithTag("draw-flt-q", useUnmergedTree = true).scrollToWithClock().assertExists()
        tick()
        assertTrue(e.sysexEvents.any { b -> b.size >= 8 && b[5] == WorkstationSysEx.CMD_HYPER8_V2 && b[6] == 1.toByte() })

        // Tab 2 (3 · ENV) & ENV Canvas
        rule.onNodeWithTag("studio-deck-tab-2", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("deck-env-canvas", useUnmergedTree = true).assertIsDisplayed()
        e.sysexEvents.clear()
        rule.onNodeWithTag("env-atk", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.75f, centerY))
            moveTo(Offset(width * 0.88f, centerY))
            up()
        }
        tick()
        assertTrue(e.sysexEvents.any { b -> b.size >= 7 && b[4] == WorkstationSysEx.ED_SET })
        rule.onNodeWithTag("env-target-11", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("env-grp-dst-1", useUnmergedTree = true).performClick()
        tick()
        assertTrue(e.sysexEvents.any { b -> b.size >= 8 && b[5] == WorkstationSysEx.CMD_HYPER8_V2 && b[6] == 2.toByte() })

        // Tab 3 (4 · MOD / XYZ) & XYZ Pad
        rule.onNodeWithTag("studio-deck-tab-3", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("deck-xyz-pad", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("xyz3d-pad", useUnmergedTree = true).assertIsDisplayed()
        e.midiEvents.clear()
        rule.onNodeWithTag("xyz3d-pad", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.2f, height * 0.8f))
            moveTo(Offset(width * 0.8f, height * 0.2f))
            up()
        }
        Thread.sleep(520L)
        tick(500)
        assertTrue("XYZ pad emitted MIDI CC events", e.midiEvents.any { (b, toFw) -> toFw && (b[0].toInt() and 0xF0) == 0xB0 })
        rule.onNodeWithTag("xyz-zsource-pill", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("xyz-hold-pill", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertTrue("Studio Deck remained open", ui.soundLabOpen)
        rule.onNodeWithTag("lfo-path2d-canvas", useUnmergedTree = true).scrollToWithClock().assertIsDisplayed()
        rule.onNodeWithTag("hyper8-steplfo-canvas", useUnmergedTree = true).scrollToWithClock().assertIsDisplayed()
        rule.onNodeWithTag("deck-smat-open", useUnmergedTree = true).scrollToWithClock().assertIsDisplayed()

        // Tab 4 (5 · FX / BUS) & PRESET FX (AUTHENTIC / FULL / DRY)
        rule.onNodeWithTag("studio-deck-tab-4", useUnmergedTree = true).performClick()
        tick()
        e.sysexEvents.clear()
        rule.onNodeWithTag("deck-preset-fx-1", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertEquals(1, ui.presetFxMode)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.presetFxSet(1)) })
        rule.onNodeWithTag("deck-preset-fx-2", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertEquals(2, ui.presetFxMode)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.presetFxSet(2)) })
        rule.onNodeWithTag("deck-preset-fx-0", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertEquals(0, ui.presetFxMode)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.presetFxSet(0)) })

        // Tab 5 (6 · MUT / SEQ)
        rule.onNodeWithTag("studio-deck-tab-5", useUnmergedTree = true).performClick()
        tick()

        // ARP -> STEP repeat pills, OVERWRITE/APPEND toggle, COPY TO STEP, UNDO
        for (suffix in listOf("1", "2", "3", "4", "8", "fill")) {
            rule.onNodeWithTag("deck-arp-rep-$suffix", useUnmergedTree = true)
                .scrollToWithClock()
                .assertIsDisplayed()
                .performClick()
            tick()
        }
        // Currently selected rep = 0 (FILL); toggle OVERWRITE -> APPEND
        rule.onNodeWithTag("deck-arp-append", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        rule.onNodeWithText("MODE: APPEND", useUnmergedTree = true).assertIsDisplayed()

        e.sysexEvents.clear()
        rule.onNodeWithTag("deck-arp-copy-go", useUnmergedTree = true).performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.arpCaptureToStep(0, 0, true)) })
        rule.onNodeWithTag("deck-arp-copy-undo", useUnmergedTree = true).performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.arpUndoCapture(0)) })

        // LINEAR MIDI floating drawer (opened via DRAWERS ↗ on Tab 5)
        rule.onNodeWithTag("deck-drawers-open", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("deck-seq-sub-linear_midi", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("deck-floating-drawer", useUnmergedTree = true).assertIsDisplayed()
        e.sysexEvents.clear()
        rule.onNodeWithTag("lmid-play", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertEquals(1, ui.linearMidi.state)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.lmidTransport(1)) })

        rule.onNodeWithTag("lmid-pause", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertEquals(2, ui.linearMidi.state)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.lmidTransport(2)) })

        rule.onNodeWithTag("lmid-stop", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertEquals(0, ui.linearMidi.state)
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.lmidTransport(0)) })

        rule.onNodeWithTag("lmid-loop-toggle", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("lmid-src-mute-0", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("lmid-src-solo-0", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("lmid-extract-step", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        assertTrue(e.sysexEvents.any { b -> b.size >= 8 && b[5] == WorkstationSysEx.CMD_LINEAR_MIDI && b[6] == 7.toByte() })

        // Remaining sub-tabs inside Tab 5 (SCENES, DSP/AI, AUDIO->MIDI, AI SEQ)
        rule.onNodeWithTag("soundlab-tab-scenes", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("scene-launch-0", useUnmergedTree = true).assertExists()

        rule.onNodeWithTag("drawer-group-3", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("soundlab-tab-dspai", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("deck-floating-drawer", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("userdsp-mount-saf", useUnmergedTree = true).scrollToWithClock().assertExists()
        rule.onNodeWithTag("userdsp-rescan-saf", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        rule.onNodeWithTag("userdsp-poly-3", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        assertEquals(8, ui.v100UserDsp.polyVoices)
        rule.onNodeWithTag("userdsp-mpe-bend-1", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        assertEquals(12, ui.v100UserDsp.mpeBendRange)
        rule.onNodeWithTag("userdsp-mpe-bend-3", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        assertEquals(48, ui.v100UserDsp.mpeBendRange)
        rule.onNodeWithTag("userdsp-bypass", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        assertTrue(ui.v100UserDsp.bypass)
        rule.onNodeWithTag("userdsp-bypass", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        assertFalse(ui.v100UserDsp.bypass)
        rule.onNodeWithTag("userdsp-cc-p-0", useUnmergedTree = true).scrollToWithClock().performClick()
        tick()
        rule.onNodeWithTag("userdsp-cc-inc-0", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(0, ui.v100UserDsp.paramCcs[0])
        rule.onNodeWithTag("userdsp-cc-dec-0", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(-1, ui.v100UserDsp.paramCcs[0])
        rule.onNodeWithTag("userdsp-learn-p-0", useUnmergedTree = true).scrollToWithClock().assertExists()

        rule.onNodeWithTag("soundlab-tab-audio-midi", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("audio-to-midi-panel", useUnmergedTree = true).assertExists()

        rule.onNodeWithTag("drawer-group-2", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("soundlab-tab-aiseq", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("ai-seq-panel", useUnmergedTree = true).assertExists()

        // Close floating drawer cleanly, confirming cockpit & Center LCD return before closing Deck
        rule.onNodeWithTag("deck-drawer-close", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertTrue(rule.onAllNodesWithTag("deck-floating-drawer", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("deck-lcd-live", useUnmergedTree = true).assertIsDisplayed()

        // Close Studio Deck
        rule.onNodeWithTag("sound-lab-close", useUnmergedTree = true).performClick()
        tick()
        assertFalse(ui.soundLabOpen)
    }
}

/**
 * End-to-end MainActivity instrumentation checks for all Settings & Configuration sheet sections:
 * Firmware Configuration, Audio Output, MIDI & Audio, Diagnostics, Stress Benchmark navigation,
 * and Studio Preferences Reset confirmation/dismiss.
 */
@RunWith(AndroidJUnit4::class)
class UiControlsSettingsExhaustiveTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun tick(ms: Long = 400) = rule.mainClock.advanceTimeBy(ms)

    @Before
    @After
    fun setup() {
        val prefs = rule.activity.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
        prefs.edit()
            .remove(DisplayScale.PREF_KEY)
            .remove(DisplayTonePrefs.KEY_PRESET)
            .remove(DisplayTonePrefs.KEY_SATURATION)
            .remove(DisplayTonePrefs.KEY_BRIGHTNESS)
            .remove(HostKeybedMode.PREF_KEY)
            .remove(KeybedZoomPrefs.KEY)
            .commit()
        DisplayScaleStore.resetForTest()
        DisplayToneStore.resetForTest()
        DisplayToneStore.reload(prefs)
        KeybedSettingsStore.resetForTest(isTablet = true)
        rule.mainClock.autoAdvance = false
    }

    private fun openSheet() {
        rule.onNodeWithTag("grabber").performClick()
        tick()
        tick()
        rule.onNodeWithTag("sheet").assertIsDisplayed()
    }

    @Test
    fun settingsFirmwareAudioOutputMidiDiagnosticsBenchmarkAndResetWork() {
        val appUi = rule.activity.appUi

        // ---- 1. Firmware Configuration
        openSheet()
        rule.onNodeWithTag("row-firmware").performSemanticsAction(SemanticsActions.OnClick)
        tick(); tick()
        assertEquals(SheetPageId.FIRMWARE, appUi.page)
        rule.onNodeWithTag("row-sound-lab").assertExists()
        rule.onNodeWithTag("toggle-names").assertExists()
        rule.onNodeWithTag("row-about").assertExists()
        rule.onNodeWithTag("row-surge-pack").assertExists()

        val namesBefore = appUi.buttonNames
        rule.onNodeWithTag("toggle-names").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(!namesBefore, appUi.buttonNames)
        rule.onNodeWithTag("toggle-names").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(namesBefore, appUi.buttonNames)

        rule.onNodeWithTag("sheet-back").performClick()
        tick(); tick()
        assertNull(appUi.page)

        // ---- 2. Audio Output
        rule.onNodeWithTag("row-output-main").performSemanticsAction(SemanticsActions.OnClick)
        tick(); tick()
        assertEquals(SheetPageId.AUDIO_OUTPUT, appUi.page)
        rule.onNodeWithTag("toggle-usbaudio").assertExists()
        rule.onNodeWithTag("toggle-usbsafe").assertExists()
        val safeBefore = appUi.model.usbSafeMode
        rule.onNodeWithTag("toggle-usbsafe").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(!safeBefore, appUi.model.usbSafeMode)
        rule.onNodeWithTag("toggle-usbsafe").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(safeBefore, appUi.model.usbSafeMode)

        rule.onNodeWithTag("sheet-back").performClick()
        tick(); tick()
        assertEquals(SheetPageId.MIDI, appUi.page)
        rule.onNodeWithTag("sheet-back").performClick()
        tick(); tick()
        assertNull(appUi.page)

        // ---- 3. MIDI & Audio
        rule.onNodeWithTag("row-midi").performSemanticsAction(SemanticsActions.OnClick)
        tick(); tick()
        assertEquals(SheetPageId.MIDI, appUi.page)
        rule.onNodeWithTag("toggle-sound").assertExists()
        rule.onNodeWithTag("audio-sharing-0").assertExists()
        rule.onNodeWithTag("audio-sharing-1").assertExists()
        rule.onNodeWithTag("toggle-concert-mode").assertExists()
        rule.onNodeWithTag("row-midiinput", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("row-keychannel", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("midi-velcurve-0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("toggle-mpe", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("midi-pitchbend-0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("controller-profile-card", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("button-learn", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("speed-1", useUnmergedTree = true).assertExists()

        val mpeBefore = appUi.model.midi.settings.mpeEnabled
        rule.onNodeWithTag("toggle-mpe").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertNotEquals(mpeBefore, appUi.model.midi.settings.mpeEnabled)
        rule.onNodeWithTag("toggle-mpe").performSemanticsAction(SemanticsActions.OnClick)
        tick()

        rule.onNodeWithTag("sheet-back").performClick()
        tick(); tick()
        assertNull(appUi.page)

        // ---- 4. Settings -> Diagnostics overlay
        rule.onNodeWithTag("row-settings").performSemanticsAction(SemanticsActions.OnClick)
        tick(); tick()
        assertEquals(SheetPageId.SETTINGS, appUi.page)
        rule.onNodeWithTag("screen-scale-0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("display-tone-presets", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("keybed-mode-0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("touchmode-0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("precision-0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("stress-benchmark-card", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("row-reset-studio", useUnmergedTree = true).assertExists()

        rule.onNodeWithTag("row-diagnostics").performSemanticsAction(SemanticsActions.OnClick)
        tick(); tick()
        assertEquals(Overlay.DIAGNOSTICS, appUi.overlay)
        rule.onNodeWithTag("diagnostics-done").assertIsDisplayed().performClick()
        tick(); tick()
        assertNull(appUi.overlay)

        // ---- 5. Settings -> Stress Benchmark screen navigation
        rule.onNodeWithTag("row-stress-benchmark").performSemanticsAction(SemanticsActions.OnClick)
        tick(); tick()
        assertEquals(Overlay.STRESS_BENCHMARK, appUi.overlay)
        rule.onNodeWithTag("tier-0").assertIsDisplayed().performClick()
        rule.onNodeWithTag("tier-1").assertIsDisplayed().performClick()
        rule.onNodeWithTag("tier-0").performClick()
        rule.onNodeWithTag("btn-start-core-bench").assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithTag("stress-bench-done").assertIsDisplayed().performClick()
        tick(); tick()
        assertNull(appUi.overlay)

        // ---- 6. Settings -> Studio Reset confirmation & dismiss
        openSheet()
        rule.onNodeWithTag("row-settings").performSemanticsAction(SemanticsActions.OnClick)
        tick(); tick()
        assertEquals(SheetPageId.SETTINGS, appUi.page)

        // Flip step numbers ON so we can verify Reset restores defaults
        if (!appUi.ui.stepNumbers) {
            rule.onNodeWithTag("toggle-steps").performSemanticsAction(SemanticsActions.OnClick)
            tick()
        }
        assertTrue(appUi.ui.stepNumbers)

        // Dismiss Reset dialog with Cancel -> setting remains changed
        rule.onNodeWithTag("row-reset-studio").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithText("Reset Studio Settings?").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        tick()
        assertTrue(rule.onAllNodesWithText("Reset Studio Settings?").fetchSemanticsNodes().isEmpty())
        assertTrue(appUi.ui.stepNumbers)

        // Confirm Reset dialog with Reset -> restores defaults
        rule.onNodeWithTag("row-reset-studio").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithText("Reset Studio Settings?").assertIsDisplayed()
        rule.onNodeWithText("Reset").performClick()
        tick(); tick()
        assertTrue(rule.onAllNodesWithText("Reset Studio Settings?").fetchSemanticsNodes().isEmpty())
        assertFalse(appUi.ui.stepNumbers)
        assertEquals(DisplayScale.X1_50, DisplayScaleStore.current)
        assertEquals(HostKeybedMode.COMPACT_TEST, KeybedSettingsStore.mode)
    }
}
