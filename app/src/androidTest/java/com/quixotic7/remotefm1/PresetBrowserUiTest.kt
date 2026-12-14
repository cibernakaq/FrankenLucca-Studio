// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.preset.BundledDataPackInstaller
import com.quixotic7.remotefm1.preset.InMemoryFavoritesStore
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.faceplate.DisplayScaleStore
import com.quixotic7.remotefm1.ui.faceplate.DisplayToneStore
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.FaceplateView
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.PanelChip
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.ScreenProtector
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PresetBrowserUiTest {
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
    }

    private fun tick(ms: Long = 300) = rule.mainClock.advanceTimeBy(ms)

    private fun buildSampleCatalog(): Pair<PresetCatalog, BundledDataPackInstaller> {
        val cat = PresetCatalog(favoritesStore = InMemoryFavoritesStore())
        cat.loadFactoryCatalogJson(
            """
            {
              "engines": [
                {"id": 53, "name": "SURGE", "family": "Wavetable, Hybrid & Ensemble", "rank": 0, "npresets": 1},
                {"id": 56, "name": "VA PRO", "family": "Analog & Bass", "rank": 1, "npresets": 1}
              ],
              "presets": [
                {"engine": 53, "engine_name": "SURGE", "family": "Wavetable, Hybrid & Ensemble", "index": 0, "name": "Warm Surge Pad", "cat2": 3, "cat_name": "PAD"},
                {"engine": 56, "engine_name": "VA PRO", "family": "Analog & Bass", "index": 1, "name": "Jupiter Acid Bass", "cat2": 1, "cat_name": "BASS"}
              ]
            }
            """.trimIndent()
        )
        cat.loadSurgeCatalogJson(
            """
            {
              "pack": "factory_base",
              "engine": 53,
              "engine_name": "SURGE",
              "presets": [
                {"bank": "SX_BRASS.u2p", "index": 0, "name": "Hyperion Brass Ensemble", "author": "Claes", "category": "Brass", "cat2": 10, "tags": "wide analog", "wt": ["Saw_Stack.wt"]}
              ]
            }
            """.trimIndent(),
            isFullExpansion = false,
        )
        val tmpRoot = File(ctx.cacheDir, "preset_browser_ui_test").apply { mkdirs() }
        val installer = BundledDataPackInstaller(internalRoot = tmpRoot, catalog = cat)
        return cat to installer
    }

    @Test
    fun presetBrowserMultiColumnSearchFavoritesPackPanelAndApplyWork() {
        val ui = FaceplateUi()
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
                )
            }
        }
        tick()

        // Open Preset Browser from QuickNav PRST pill
        rule.onNodeWithTag("quick-preset-browser", useUnmergedTree = true).assertIsDisplayed().performClick()
        tick()
        rule.onNodeWithTag("preset-browser-overlay").assertIsDisplayed()
        rule.onNodeWithTag("preset-source-all").assertIsDisplayed()
        rule.onNodeWithTag("preset-cat-all").assertIsDisplayed()
        rule.onNodeWithTag("preset-engine-all").assertIsDisplayed()
        rule.onNodeWithTag("preset-patch-list", useUnmergedTree = true).assertIsDisplayed()

        // Toggle Surge Pack / Folder panel
        rule.onNodeWithTag("preset-pack-toggle").performClick()
        tick()
        rule.onNodeWithTag("preset-pack-panel").assertIsDisplayed()
        rule.onNodeWithTag("preset-pack-download").assertIsDisplayed()
        rule.onNodeWithTag("preset-pack-install-zip").assertIsDisplayed()
        rule.onNodeWithTag("preset-pack-mount-folder").assertIsDisplayed()
        rule.onNodeWithTag("preset-pack-toggle").performClick()
        tick()

        // Filter via Surge qualifier AUTH=Claes and star favorite
        rule.onNodeWithTag("preset-browser-search").performTextInput("AUTH=Claes")
        tick()
        rule.onNodeWithTag("preset-row-bank:sx_brass.u2p:0").assertIsDisplayed()
        rule.onNodeWithTag("preset-fav-bank:sx_brass.u2p:0").performClick()
        tick()
        assertTrue(catalog.isFavorite("bank:sx_brass.u2p:0"))

        // Clear search and apply ROM preset via row tap
        rule.onNodeWithTag("preset-browser-search-clear").performClick()
        tick()
        rule.onNodeWithTag("preset-row-rom:56:1").performClick()
        tick(500)
        assertEquals("rom:56:1", ui.activePresetId)
        assertTrue(
            "Expected ED_PRESET SysEx for engine 56 preset 1",
            e.sysexEvents.any { it.contentEquals(PresetCatalog.buildRomPresetSysEx(56, 1)) },
        )

        // Step NEXT ▶ within filtered list
        rule.onNodeWithTag("preset-browser-next").performClick()
        tick(500)
        assertTrue(ui.activePresetId != "rom:56:1")

        // Close overlay
        rule.onNodeWithTag("preset-browser-close").performClick()
        tick()
        assertFalse(ui.presetBrowserOpen)
    }

    @Test
    fun soundLabSurgeXtTabEmitsOp84SysEx() {
        val ui = FaceplateUi()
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
                )
            }
        }
        tick()

        rule.onNodeWithTag("quick-lab", useUnmergedTree = true).performClick()
        tick()
        rule.onNodeWithTag("deck-drawers-open", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        rule.onNodeWithTag("soundlab-tab-surge", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()

        rule.onNodeWithTag("surge-scene-mode-1", useUnmergedTree = true)
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertTrue(
            e.sysexEvents.any { it.contentEquals(PresetCatalog.buildOp84SetFieldFrame(0, PresetCatalog.SX2_FIELD_SCENE_MODE, 1)) },
        )

        rule.onNodeWithTag("surge-osc1-mode-next", useUnmergedTree = true)
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        tick()
        assertTrue(
            e.sysexEvents.any { it.contentEquals(PresetCatalog.buildOp84SetFieldFrame(0, PresetCatalog.sx2OscField(0, 0, 0), 1)) },
        )
    }
}
