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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.ui.SheetPageId
import com.quixotic7.remotefm1.ui.faceplate.DisplayScale
import com.quixotic7.remotefm1.ui.faceplate.DisplayScaleStore
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePrefs
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePreset
import com.quixotic7.remotefm1.ui.faceplate.DisplayToneStore
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.FaceplateView
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.KeybedZoomPrefs
import com.quixotic7.remotefm1.ui.faceplate.PadLedStyle
import com.quixotic7.remotefm1.ui.faceplate.PanelChip
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.PitchModSpec
import com.quixotic7.remotefm1.ui.faceplate.ScreenProtector
import com.quixotic7.remotefm1.ui.faceplate.V090WorkstationState
import com.quixotic7.remotefm1.ui.faceplate.WORKSTATION_MACROS
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** Compose instrumentation tests for Workstation Desktop controls, wheels, and double-tap no-op behavior. */
@RunWith(AndroidJUnit4::class)
class WorkstationFaceplateUiTest {
    @get:Rule val rule = createComposeRule()

    private val tokens by lazy {
        ThemeTokens(
            InstrumentationRegistry.getInstrumentation().targetContext.assets
                .open("tokens.json").bufferedReader().readText(),
        )
    }

    @Before
    @After
    fun resetStores() {
        DisplayScaleStore.resetForTest()
        DisplayToneStore.resetForTest()
        KeybedSettingsStore.resetForTest(isTablet = true)
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("rfm1", Context.MODE_PRIVATE).edit()
            .remove(DisplayScale.PREF_KEY)
            .remove(DisplayTonePrefs.KEY_PRESET)
            .remove(DisplayTonePrefs.KEY_SATURATION)
            .remove(DisplayTonePrefs.KEY_BRIGHTNESS)
            .remove(HostKeybedMode.PREF_KEY)
            .remove(KeybedZoomPrefs.KEY)
            .commit()
    }

    private fun tick(ms: Long = 300) = rule.mainClock.advanceTimeBy(ms)

    private fun showPadWorkstation(ui: FaceplateUi = FaceplateUi()): Pair<RecordingEngine, PanelFeed> {
        val e = RecordingEngine()
        val feed = PanelFeed(e)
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
                )
            }
        }
        tick()
        return e to feed
    }

    @Test
    fun eightKnobsToggleBetweenParam8AndMacros1To8WhileNavKnobsStayVisible() {
        val ui = FaceplateUi()
        val (e, _) = showPadWorkstation(ui)

        rule.onNodeWithTag("bank-panel").assertIsDisplayed()
        rule.onNodeWithTag("bank-macros").assertIsDisplayed()
        for (lbl in listOf("Master", "Select", "Presets", "Algorithm", "KN1", "KN2", "KN3", "KN4", "K5", "K6", "K7", "K8")) {
            rule.onNodeWithTag("knob-$lbl").assertIsDisplayed()
        }

        // Drag K5 upward -> emits WorkstationSysEx.knobRow2(0, delta > 0)
        rule.onNodeWithTag("knob-K5").performTouchInput {
            val d = 1.dp.toPx()
            down(center)
            for (i in 1..6) moveTo(center + Offset(0f, -6f * d * i))
            up()
        }
        tick()
        assertTrue(
            "Expected Row 2 SysEx (subop 0, k=0) emitted by K5",
            e.sysexEvents.any { b -> b.size == 10 && b[6] == 0.toByte() && b[7] == 0.toByte() && (b[8].toInt() and 0xFF) > 64 },
        )

        rule.onNodeWithTag("bank-macros").performClick()
        tick()
        assertEquals(FaceplateUi.KnobBank.MACROS, ui.knobBank)
        // Always-accessible Master/Nav knobs stay visible even in MACROS 1-8 mode!
        for (lbl in listOf("Master", "Select", "Presets", "Algorithm")) {
            rule.onNodeWithTag("knob-$lbl").assertIsDisplayed()
        }
        for (spec in WORKSTATION_MACROS) {
            rule.onNodeWithTag("knob-macro-${spec.label}").assertIsDisplayed()
        }

        // Drag TIMB macro knob upward -> updates macroValues[0] and sends CC 56
        rule.onNodeWithTag("knob-macro-TIMB").performTouchInput {
            val d = 1.dp.toPx()
            down(center)
            for (i in 1..10) moveTo(center + Offset(0f, -4f * d * i))
            up()
        }
        tick()
        assertTrue("TIMB macro increased above 64 (was ${ui.macroValues[0]})", ui.macroValues[0] > 64)
        assertTrue(
            "Expected CC 56 emitted by TIMB macro",
            e.midiEvents.any { (bytes, toFw) ->
                toFw && bytes.size >= 3 && (bytes[0].toInt() and 0xF0) == 0xB0 && (bytes[1].toInt() and 0xFF) == 56
            },
        )

        rule.onNodeWithTag("bank-panel").performClick()
        tick()
        assertEquals(FaceplateUi.KnobBank.PANEL, ui.knobBank)
        rule.onNodeWithTag("knob-KN1").assertIsDisplayed()
        rule.onNodeWithTag("knob-K5").assertIsDisplayed()
    }

    @Test
    fun quickEngineSwitcherAndFlagshipPerformanceStripEmitSysEx() {
        val ui = FaceplateUi()
        val (e, _) = showPadWorkstation(ui)

        rule.onNodeWithTag("engine-prev").assertIsDisplayed().performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.enginePrev()) })

        rule.onNodeWithTag("engine-next").assertIsDisplayed().performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.engineNext()) })

        // Open 56-engine picker overlay and select VA PRO (id = 56)
        rule.onNodeWithTag("engine-picker").assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("engine-picker-overlay").assertIsDisplayed()
        rule.onNodeWithTag("engine-item-56").performScrollTo().performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.engineSet(56)) })
        assertEquals(56, ui.selectedEngineId)

        // Part select T1..T4 + LATCH / TAP / MUTATE / UNDO
        for (p in 0 until 4) {
            rule.onNodeWithTag("part-t${p + 1}").assertIsDisplayed().performTouchInput { down(center); up() }
            tick()
            assertTrue("Expected partSelect($p)", e.sysexEvents.any { it.contentEquals(WorkstationSysEx.partSelect(p)) })
            assertEquals(p, ui.selectedPart)
        }

        rule.onNodeWithTag("perf-latch").assertIsDisplayed().performTouchInput { down(center); up() }
        rule.onNodeWithTag("perf-tap").assertIsDisplayed().performTouchInput { down(center); up() }
        rule.onNodeWithTag("perf-mutate").assertIsDisplayed().performTouchInput { down(center); up() }
        rule.onNodeWithTag("perf-undo").assertIsDisplayed().performTouchInput { down(center); up() }
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.arpLatch(null)) })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.tapTempo()) })
        assertTrue(
            e.sysexEvents.any {
                it.contentEquals(WorkstationSysEx.smartMutateNow(ui.activePart)) || it.contentEquals(WorkstationSysEx.mutate())
            }
        )
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.undo()) })
    }

    @Test
    fun helpButtonPanicButtonAndPitchModWheelsWork() {
        val (e, feed) = showPadWorkstation()

        rule.onNodeWithTag("button-HELP").assertIsDisplayed()
        rule.onNodeWithTag("button-PANIC").assertIsDisplayed()
        rule.onNodeWithTag("wheel-pitch").assertIsDisplayed()
        rule.onNodeWithTag("wheel-mod").assertIsDisplayed()

        // HELP sends [GLO + EDIT] chord
        rule.onNodeWithTag("button-HELP").performTouchInput {
            down(center)
            up()
        }
        tick(250)
        val btnEvents = e.of(RfmEngine.EV_BUTTON)
        val gloId = PanelLabel.GLO.ordinal + 100
        val editId = PanelLabel.EDIT.ordinal + 100
        assertTrue("HELP pressed GLO", btnEvents.any { it.second == gloId && it.third == 1 })
        assertTrue("HELP pressed EDIT", btnEvents.any { it.second == editId && it.third == 1 })
        assertTrue("HELP released EDIT", btnEvents.any { it.second == editId && it.third == 0 })
        assertTrue("HELP released GLO", btnEvents.any { it.second == gloId && it.third == 0 })

        // PANIC sends CC 123 across all 16 MIDI channels
        rule.onNodeWithTag("button-PANIC").performTouchInput {
            down(center)
            up()
        }
        tick()
        val panicChannels = e.midiEvents
            .filter { (b, toFw) -> toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xB0 && (b[1].toInt() and 0xFF) == 123 }
            .map { (b, _) -> b[0].toInt() and 0x0F }
            .toSet()
        assertEquals((0 until 16).toSet(), panicChannels)
        assertTrue(feed.toast.current?.text?.contains("CC 123") == true)

        // Pitch wheel bends up and spring-returns to 0x2000 on release
        e.midiEvents.clear()
        rule.onNodeWithTag("wheel-pitch").performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.15f))
            up()
        }
        tick(2000)
        val pitchEvents = e.midiEvents.filter { (b, toFw) -> toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xE0 }
        assertTrue("Pitch wheel emitted bend events", pitchEvents.isNotEmpty())
        val lastPitch = pitchEvents.last().first
        val last14 = (lastPitch[1].toInt() and 0x7F) or ((lastPitch[2].toInt() and 0x7F) shl 7)
        assertEquals("Pitch wheel returned to center 0x2000", PitchModSpec.PITCH_CENTER, last14)

        // Mod wheel latches CC#1 > 64 when dragged upward
        rule.onNodeWithTag("wheel-mod").performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.15f))
            up()
        }
        tick(300)
        val modEvents = e.midiEvents.filter { (b, toFw) ->
            toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xB0 && (b[1].toInt() and 0xFF) == 1
        }
        assertTrue("Mod wheel emitted CC#1", modEvents.isNotEmpty())
        assertTrue("Mod wheel latched high", (modEvents.last().first[2].toInt() and 0x7F) > 64)
    }

    @Test
    fun modWheelStaysLatchedOnReleaseAndResetsOnRstEnginePreset() {
        val ui = FaceplateUi()
        val (e2, _) = showPadWorkstation(ui)
        e2.midiEvents.clear()
        rule.onNodeWithTag("wheel-mod").performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.15f))
            up()
        }
        tick(500)
        assertTrue("Mod wheel visual state stayed up after finger lift (was ${ui.externalModNorm})", ui.externalModNorm > 0.6f)

        // RST resets mod wheel to 0
        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).performClick()
        tick(300)
        assertEquals(0f, ui.externalModNorm, 0.001f)
        val afterRstMod = e2.midiEvents.lastOrNull { (b, toFw) ->
            toFw && b.size >= 3 && (b[0].toInt() and 0xF0) == 0xB0 && (b[1].toInt() and 0xFF) == 1
        }
        assertEquals(0, (afterRstMod?.first?.get(2)?.toInt() ?: -1) and 0x7F)

        // Drag up again, then switch engine -> resets mod wheel to 0
        rule.onNodeWithTag("wheel-mod").performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.15f))
            up()
        }
        tick(300)
        assertTrue(ui.externalModNorm > 0.6f)
        rule.onNodeWithTag("engine-next", useUnmergedTree = true).performClick()
        tick(300)
        assertEquals(0f, ui.externalModNorm, 0.001f)

        // Drag up again, then step preset -> resets mod wheel to 0
        rule.onNodeWithTag("wheel-mod").performTouchInput {
            down(center)
            moveTo(Offset(centerX, height * 0.15f))
            up()
        }
        tick(300)
        assertTrue(ui.externalModNorm > 0.6f)
        rule.onNodeWithTag("rail-preset-plus", useUnmergedTree = true).performClick()
        tick(300)
        assertEquals(0f, ui.externalModNorm, 0.001f)
    }

    @Test
    fun doubleTapOnDisplayDoesNotToggleExpandedDisplay() {
        val ui = FaceplateUi()
        val (_, feed) = showPadWorkstation(ui)
        assertTrue(ui.expandedDisplay)
        val scaleBefore = ui.displayScale

        rule.onNodeWithTag("display").performTouchInput { doubleClick() }
        tick()
        assertTrue(ui.expandedDisplay)
        assertEquals(scaleBefore, ui.displayScale, 0.0001f)

        ui.toggleExpandedDisplay(feed)
        assertTrue(ui.expandedDisplay)
    }

    @Test
    fun displayBayAndDisplayPreserve4To3AspectAndDualKeybedRenders() {
        val layout = FaceplateLayout.workstation(FaceplateLayout.Kind.PAD_LANDSCAPE)
        assertTrue(layout.display.w <= layout.displayBay.w + 0.01f)
        assertTrue(layout.display.h <= layout.displayBay.h + 0.01f)
        assertEquals(4f / 3f, layout.display.w / layout.display.h, 0.02f)

        val (e, _) = showPadWorkstation()
        val displayNode = rule.onNodeWithContentDescription("FM-1 display").assertIsDisplayed().fetchSemanticsNode()
        val bounds = displayNode.boundsInRoot
        assertTrue("FM-1 display has non-empty bounds: $bounds", bounds.width > 10f && bounds.height > 10f)
        val aspect = bounds.width / bounds.height
        assertTrue("Expected 4:3 FM-1 display aspect, got $aspect ($bounds)", abs(aspect - (4f / 3f)) < 0.05f)
        assertTrue("Screen protector sticker should never render", rule.onAllNodesWithTag("protector-tab", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("chip", useUnmergedTree = true).assertIsDisplayed()

        rule.onNodeWithTag("dual-keybed", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("compact-keybed-bar", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("keybed", useUnmergedTree = true).assertIsDisplayed().performTouchInput {
            down(Offset(width * 0.5f, height * 0.85f))
            up()
        }
        tick()
        assertTrue(
            "Expected DualKeybed touch to emit EV_KEY or MIDI note",
            e.of(RfmEngine.EV_KEY).isNotEmpty() || e.midiEvents.isNotEmpty(),
        )
    }

    @Test
    fun deckToggleAndSurfaceSwitcherSwitchOverlayAndModes() {
        val ui = FaceplateUi()
        showPadWorkstation(ui)

        rule.onNodeWithTag("deck-toggle", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("surface-switcher", useUnmergedTree = true).assertIsDisplayed()

        rule.onNodeWithTag("surface-dual8", useUnmergedTree = true).performClick()
        tick()
        assertEquals(HostKeybedMode.DUAL_ROW_8OCT, KeybedSettingsStore.mode)
        rule.onNodeWithTag("dual-keybed-bar", useUnmergedTree = true).assertIsDisplayed()

        rule.onNodeWithTag("surface-pads4x4", useUnmergedTree = true).performClick()
        tick()
        assertEquals(HostKeybedMode.PERF_PADS_4X4, KeybedSettingsStore.mode)
        rule.onNodeWithTag("pads-4x4", useUnmergedTree = true).assertIsDisplayed()

        rule.onNodeWithTag("surface-skiff16", useUnmergedTree = true).performClick()
        tick()
        assertEquals(HostKeybedMode.STEP_STRIP_16, KeybedSettingsStore.mode)
        rule.onNodeWithTag("step-strip-16", useUnmergedTree = true).assertIsDisplayed()

        rule.onNodeWithTag("surface-compact", useUnmergedTree = true).performClick()
        tick()
        assertEquals(HostKeybedMode.COMPACT_TEST, KeybedSettingsStore.mode)

        rule.onNodeWithTag("deck-toggle", useUnmergedTree = true).performClick()
        tick()
        assertTrue(ui.soundLabOpen)
        rule.onNodeWithTag("sound-lab-overlay").assertIsDisplayed()
    }

    @Test
    fun quickResetTapAndLongPressDialogEmitSysEx() {
        val ui = FaceplateUi()
        val (e, _) = showPadWorkstation(ui)

        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        assertTrue(
            "Tap RST sends resetPage()",
            e.sysexEvents.any { it.contentEquals(WorkstationSysEx.resetPage()) },
        )

        rule.onNodeWithTag("quick-reset", useUnmergedTree = true).performTouchInput { longClick() }
        tick()
        rule.onNodeWithTag("reset-dialog").assertIsDisplayed()
        rule.onNodeWithTag("reset-track-btn").performClick()
        tick()
        assertTrue(
            "Reset Track Sound sends resetTrack(0)",
            e.sysexEvents.any { it.contentEquals(WorkstationSysEx.resetTrack(0)) },
        )
    }

    @Test
    fun pads4x4ProSamplesFxPadsAndLedStyle() {
        val ui = FaceplateUi()
        val (e, _) = showPadWorkstation(ui)

        rule.onNodeWithTag("surface-pads4x4", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-mode-sample", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-sample-bank", useUnmergedTree = true).assertIsDisplayed()

        rule.onNodeWithTag("pads-mode-fx", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("pads-fx-latch", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("pads-grid", useUnmergedTree = true).performTouchInput {
            down(Offset(width * 0.1f, height * 0.1f))
            up()
        }
        tick()
        assertTrue(
            "FX pad press/release sends op 117 ON/OFF SysEx",
            e.sysexEvents.any { it.contentEquals(WorkstationSysEx.fxPad(0, 0, 0)) } &&
                e.sysexEvents.any { it.contentEquals(WorkstationSysEx.fxPad(1, 0, 0)) },
        )

        val beforeStyle = ui.padLedStyle
        rule.onNodeWithTag("pads-led-style", useUnmergedTree = true).performClick()
        tick()
        assertEquals(beforeStyle.next(), ui.padLedStyle)
        assertTrue(ui.padLedStyle != PadLedStyle.RAINBOW || beforeStyle != PadLedStyle.BEAT_PULSE)
    }

    @Test
    fun quickLabSoundLabControlsAndJoinBadgeEmitV090SysEx() {
        val ui = FaceplateUi()
        ui.v090State = V090WorkstationState(
            takeover = 1,
            modDelta = listOf(20, -15, 0, 0, 0, 0, 0, 0),
            joinDir = listOf(1, 0, 0, 0, 0, 0, 0, 0),
            synced = true,
        )
        val (e, _) = showPadWorkstation(ui)

        // JOIN directional catch badge displays on K1
        rule.onNodeWithTag("knob-join-badge", useUnmergedTree = true).assertIsDisplayed()

        // Open Sound Lab via QuickNav LAB pill
        rule.onNodeWithTag("quick-lab", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("sound-lab-overlay").assertIsDisplayed()

        // MANUAL + Q1 tap (load) + SAVE mode + Q2 tap (save)
        rule.onNodeWithTag("v090-manual").performClick()
        rule.onNodeWithTag("v090-qr-1").performClick()
        rule.onNodeWithTag("v090-qr-save-mode").performClick()
        rule.onNodeWithTag("v090-qr-2").performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.manualSnapshot()) })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.quickRecall(1, 0)) })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.quickRecall(0, 1)) })

        // Open Drawers modal -> VA / JN-80 toggle
        rule.onNodeWithTag("deck-drawers-open", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("soundlab-tab-voice", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("v090-juno-chorus-3").performClick()
        tick()
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.setV090Config(6, 3)) })

        // Switch to Vitalis WT tab, stream Wave preset & Audio -> WT
        rule.onNodeWithTag("soundlab-tab-vitalis", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("vitalis-wave-canvas", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithTag("vitalis-wave-preset-saw", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("vitalis-audiowt-trigger", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertTrue(e.sysexEvents.any { b -> b.size == 43 && b[5] == WorkstationSysEx.CMD_V090 && b[6] == 4.toByte() })
        assertTrue(e.sysexEvents.any { it.contentEquals(WorkstationSysEx.vitalisAudioToWt(0, 0, 0)) })

        rule.onNodeWithTag("sound-lab-close").performClick()
        tick()
    }

    @Test
    fun keybedHideToggleAlwaysVisibleDisabledWithoutMidiRestoresOnDisconnect() {
        val ui = FaceplateUi()
        showPadWorkstation(ui)
        tick()

        // Button is always shown on the faceplate, but disabled while no functional MIDI keyboard is connected
        val toggle = rule.onNodeWithTag("keybed-hide-toggle", useUnmergedTree = true)
        toggle.assertIsDisplayed()
        toggle.assertIsNotEnabled()
        rule.onNodeWithTag("wheel-bay", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("compact-keybed-bar", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("ribbon-strip", useUnmergedTree = true).assertIsDisplayed()

        // Connect functional external MIDI keyboard -> toggle becomes enabled
        rule.runOnUiThread { ui.externalMidiKeyboardConnected = true }
        tick()
        toggle.assertIsEnabled()
        toggle.performClick()
        tick()

        // Keys & pitch/mod wheels are hidden, but expanded Ribbon Strip and side-rail quick nav stay visible
        assertTrue(ui.effectiveHideKeysAndWheels)
        assertTrue(rule.onAllNodesWithTag("wheel-bay", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithTag("compact-keybed-bar", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("ribbon-strip", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("oled-left-rail", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("oled-right-rail", useUnmergedTree = true).assertIsDisplayed()

        // Disconnecting MIDI keyboard automatically restores on-screen keys & wheels
        rule.runOnUiThread { ui.externalMidiKeyboardConnected = false }
        tick()
        toggle.assertIsNotEnabled()
        rule.onNodeWithTag("wheel-bay", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("compact-keybed-bar", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("ribbon-strip", useUnmergedTree = true).assertIsDisplayed()
    }
}

/** End-to-end MainActivity Compose UI checks for Emulator-Only 0.5.0, Display Scale, Themes, and Keybed settings. */
@RunWith(AndroidJUnit4::class)
class WorkstationAppUiTest {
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

    @Test
    fun emulatorOnlyStartupHasNoFm1SourceOrBuiltInSection() {
        val m = AppModel.peek()!!
        assertEquals(Source.TABLET, m.source)

        rule.onNodeWithTag("grabber").performClick()
        tick()
        tick()
        rule.onNodeWithTag("sheet").assertIsDisplayed()

        assertTrue(rule.onAllNodesWithTag("source-fm1").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithTag("source-tablet").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Sound source", substring = true).fetchSemanticsNodes().isEmpty())

        rule.onNodeWithTag("row-firmware").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        assertEquals(SheetPageId.FIRMWARE, rule.activity.appUi.page)
        assertTrue(rule.onAllNodesWithText("Built in", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun workstationThemesAreSelectable() {
        val prefs = rule.activity.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
        rule.onNodeWithTag("grabber").performClick()
        tick()
        rule.onNodeWithTag("sheet").assertIsDisplayed()

        for (themeName in listOf("Dark Slate", "Warm Graphite", "Nocturne Ash", "Studio Gray", "High Contrast Dark", "High Contrast Light")) {
            rule.onNodeWithTag("swatch-$themeName")
                .performSemanticsAction(SemanticsActions.OnClick)
            tick()
            assertEquals(themeName, prefs.getString("rfm1.theme", null))
        }

        rule.onNodeWithTag("swatch-Tangerine")
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
    }

    @Test
    fun settingsDisplayScaleAndKeybedModeZoomPersistAndApply() {
        val prefs = rule.activity.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
        rule.onNodeWithTag("grabber").performClick()
        tick()
        tick()
        rule.onNodeWithTag("row-settings").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        assertEquals(SheetPageId.SETTINGS, rule.activity.appUi.page)

        // Display scale 1x..2x, default 1.50x
        assertEquals(DisplayScale.X1_50, DisplayScaleStore.current)
        for (i in DisplayScale.entries.indices) {
            rule.onNodeWithTag("screen-scale-$i").assertExists()
        }
        rule.onNodeWithTag("screen-scale-4").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(DisplayScale.X2_00, DisplayScaleStore.current)
        assertEquals("2.00", prefs.getString(DisplayScale.PREF_KEY, null))

        rule.onNodeWithTag("screen-scale-2").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(DisplayScale.X1_50, DisplayScaleStore.current)

        rule.onNodeWithTag("screen-scale-0").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(DisplayScale.X1_00, DisplayScaleStore.current)
        assertEquals("1.00", prefs.getString(DisplayScale.PREF_KEY, null))

        // Display tone presets (default Vivid Full -> Night Dim -> Soft Studio -> Vivid Full)
        assertEquals(DisplayTonePreset.VIVID_FULL, DisplayToneStore.current.preset)
        rule.onNodeWithTag("display-tone-preset-${DisplayTonePreset.NIGHT_DIM.raw}")
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(DisplayTonePreset.NIGHT_DIM, DisplayToneStore.current.preset)
        assertEquals(DisplayTonePreset.NIGHT_DIM.raw, prefs.getString(DisplayTonePrefs.KEY_PRESET, null))
        rule.onNodeWithTag("display-tone-saturation").assertExists()
        rule.onNodeWithTag("display-tone-brightness").assertExists()
        rule.onNodeWithTag("display-tone-preset-${DisplayTonePreset.SOFT_STUDIO.raw}")
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(DisplayTonePreset.SOFT_STUDIO, DisplayToneStore.current.preset)
        rule.onNodeWithTag("display-tone-preset-${DisplayTonePreset.VIVID_FULL.raw}")
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(DisplayTonePreset.VIVID_FULL, DisplayToneStore.current.preset)

        // Keybed mode: Compact Test vs 2-Row 8-Oct + horizontal zoom
        rule.onNodeWithTag("keybed-mode-0").assertExists()
        rule.onNodeWithTag("keybed-mode-1").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(HostKeybedMode.DUAL_ROW_8OCT, KeybedSettingsStore.mode)
        assertEquals(HostKeybedMode.DUAL_ROW_8OCT.raw, prefs.getString(HostKeybedMode.PREF_KEY, null))

        val zoomBefore = KeybedSettingsStore.visibleNaturalsPerRow
        rule.onNodeWithTag("keybed-zoom", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("keybed-zoom-plus", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        val expectedPlus = KeybedZoomPrefs.stepBy(zoomBefore, KeybedZoomPrefs.STEP)
        assertEquals(expectedPlus, KeybedSettingsStore.visibleNaturalsPerRow)
        assertEquals(expectedPlus, KeybedZoomPrefs.read(prefs))

        rule.onNodeWithTag("keybed-zoom-minus", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(zoomBefore, KeybedSettingsStore.visibleNaturalsPerRow)

        // Close sheet and confirm Dual-Row 8-Octave bar + RibbonStrip are rendered on the faceplate
        rule.onNodeWithTag("sheet-grabber").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        rule.onNodeWithTag("dual-keybed-bar", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("dual-range-strip", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("ribbon-strip", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("quick-mod", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("quick-compare", useUnmergedTree = true).assertIsDisplayed()

        // Switch to 4x4 RGB Pads and 16-Step Skiff, then return to Compact Test
        rule.onNodeWithTag("grabber").performClick()
        tick()
        tick()
        rule.onNodeWithTag("row-settings").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        rule.onNodeWithTag("keybed-mode-2").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(HostKeybedMode.PERF_PADS_4X4, KeybedSettingsStore.mode)
        rule.onNodeWithTag("sheet-grabber").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        rule.onNodeWithTag("pads-4x4", useUnmergedTree = true).assertIsDisplayed()

        rule.onNodeWithTag("grabber").performClick()
        tick()
        tick()
        rule.onNodeWithTag("row-settings").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        rule.onNodeWithTag("keybed-mode-3").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(HostKeybedMode.STEP_STRIP_16, KeybedSettingsStore.mode)
        rule.onNodeWithTag("sheet-grabber").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        rule.onNodeWithTag("step-strip-16", useUnmergedTree = true).assertIsDisplayed()

        // Switch back to Compact Test and confirm compact bar returns
        rule.onNodeWithTag("grabber").performClick()
        tick()
        tick()
        rule.onNodeWithTag("row-settings").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        rule.onNodeWithTag("keybed-mode-0").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(HostKeybedMode.COMPACT_TEST, KeybedSettingsStore.mode)
        rule.onNodeWithTag("sheet-grabber").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()
        rule.onNodeWithTag("compact-keybed-bar", useUnmergedTree = true).assertIsDisplayed()
    }
}
