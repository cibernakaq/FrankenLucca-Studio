// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quixotic7.remotefm1.midi.MidiMappingStrategy
import com.quixotic7.remotefm1.midi.MidiTrackTarget
import com.quixotic7.remotefm1.midi.SmfFile
import com.quixotic7.remotefm1.midi.SmfNote
import com.quixotic7.remotefm1.midi.SmfProgramChange
import com.quixotic7.remotefm1.midi.SmfTrack
import com.quixotic7.remotefm1.ui.SheetPageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MidiFileSheetUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun tick(ms: Long = 400) = rule.mainClock.advanceTimeBy(ms)

    @org.junit.Before
    fun manualClock() {
        rule.mainClock.autoAdvance = false
    }

    private fun makeSmf(trackCount: Int): SmfFile {
        val tracks = (0 until trackCount).map { idx ->
            val ch = if (idx == trackCount - 1 && trackCount >= 4) 9 else idx
            val note = if (ch == 9) 36 else 48 + idx * 4
            SmfTrack(
                index = idx + 1,
                name = if (ch == 9) "Drums" else "Part ${idx + 1}",
                channelsUsed = setOf(ch),
                programChanges = if (ch == 9) emptyList() else listOf(SmfProgramChange(0L, ch, idx * 8)),
                notes = listOf(SmfNote(ch, note, 110, 0L, 240L)),
            )
        }
        return SmfFile.parse(SmfFile.encode(tracks, ppqn = 480, format = 1, bpm = 124.0))
    }

    @Test
    fun navigateToMidiFileSheetAndInspect1Track4Track7TrackStates() {
        rule.onNodeWithTag("grabber").performClick()
        tick()
        tick()
        rule.onNodeWithTag("row-midi-files").performSemanticsAction(SemanticsActions.OnClick)
        tick()
        tick()

        assertEquals(SheetPageId.MIDI_FILES, rule.activity.appUi.page)
        rule.onNodeWithTag("midi-file-page", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("midi-import-pick-btn", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("midi-export-pattern-btn", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("midi-export-song-btn", useUnmergedTree = true).assertExists()

        val bridge = rule.activity.appUi.midiFileBridge

        // 1-track SMF shows Quick 1-Tap Import card + single-track target selector
        rule.runOnUiThread { bridge.loadSmf("lead_line.mid", makeSmf(1)) }
        tick()
        tick()
        rule.onNodeWithTag("midi-quick-import-card", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("midi-apply-import-btn", useUnmergedTree = true).assertIsDisplayed()

        // 4-track SMF allows expanding Customize Mapping and toggling Assign GM Engines
        rule.runOnUiThread { bridge.loadSmf("four_part.mid", makeSmf(4)) }
        tick()
        tick()
        rule.onNodeWithTag("midi-customize-toggle", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertTrue(bridge.assignGmEngines)
        rule.onNodeWithTag("midi-assign-gm-toggle", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertFalse(bridge.assignGmEngines)

        // 9-track SMF (>8 tracks) automatically expands planner, strategy chips, and telemetry preview
        rule.runOnUiThread { bridge.loadSmf("nine_part.mid", makeSmf(9)) }
        tick()
        tick()
        rule.onNodeWithTag("midi-strategy-${MidiMappingStrategy.MERGE_ROLES}", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(MidiMappingStrategy.MERGE_ROLES, bridge.strategy)

        val firstSrcId = bridge.plan!!.sources.first().sourceId
        rule.onNodeWithTag("midi-src-$firstSrcId-${MidiTrackTarget.T2.name}", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertEquals(MidiTrackTarget.T2, bridge.plan!!.assignments[firstSrcId])
        rule.onNodeWithTag("midi-preview-telemetry", useUnmergedTree = true).assertExists()
        repeat(4) {
            rule.onNodeWithTag("midi-file-page", useUnmergedTree = true).performTouchInput { swipeUp() }
            tick()
        }
        rule.onNodeWithTag("midi-preview-telemetry", useUnmergedTree = true).assertIsDisplayed()
    }
}
