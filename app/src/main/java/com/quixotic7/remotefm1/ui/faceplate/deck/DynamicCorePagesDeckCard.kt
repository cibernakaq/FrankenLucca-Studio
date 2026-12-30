// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Universal metadata-driven Core FAM_EDIT page mirror (ED_CRV op 112 sub 9/10/11).
// Projects every Core engine-specific page (#32 P5, #48 POLY-600, #12 FM6, #29 WAVE+,
// #35 PLAITS+, #38 BRAIDS+, #69 ATTRACTOR, #56 VA PRO, #10/#34/#40 LANES, + all 14 v5.48 pages).
package com.quixotic7.remotefm1.ui.faceplate.deck
import com.quixotic7.remotefm1.ui.faceplate.protocol.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DynamicCorePagesDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val engId = ui.liveEngineId ?: ui.v090State.engineId
    val st = ui.corePagesState
    val pal = LocalDeckTheme.current

    LaunchedEffect(trk, engId) {
        feed.sysexToFirmware(V548ParitySysEx.corePagesGet(trk))
    }

    DeckRackModule(
        title = "CORE PAGES · LIVE FAM_EDIT MIRROR (OP 112)",
        accent = accent,
        ledOn = st.pages.isNotEmpty(),
        headerTrailing = {
            DeckMiniBtn("SYNC", "core-pages-sync", active = false, accent = accent) {
                feed.sysexToFirmware(V548ParitySysEx.corePagesGet(trk))
            }
        },
    ) {
        if (st.pages.isEmpty()) {
            BasicText(
                "Tap SYNC to query Core FAM_EDIT pages for active engine.",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(10f), color = pal.textMuted),
            )
            return@DeckRackModule
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            st.pages.forEach { pg ->
                DeckMiniBtn(
                    label = pg.name.ifBlank { "P${pg.pageIndex}" },
                    tag = "core-pg-${pg.pageIndex}",
                    active = st.activePageIndex == pg.pageIndex,
                    accent = accent,
                ) {
                    feed.sysexToFirmware(V548ParitySysEx.corePageSlotsGet(pg.pageIndex))
                }
            }
        }
        if (st.slots.isNotEmpty() && st.activePageIndex >= 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                st.slots.forEachIndexed { idx, sl ->
                    DeckHardwareKnob(
                        label = sl.label.ifBlank { "K${idx + 1}" },
                        value = sl.normVal.coerceIn(0, 127),
                        range = 0f..127f,
                        display = sl.valueText.ifBlank { "${sl.normVal}" },
                        accent = accent,
                        tag = "core-pg-slot-$idx",
                        defaultValue = 64,
                        knobSize = 44.dp,
                        modifier = Modifier.weight(1f),
                    ) { nv ->
                        feed.sysexToFirmware(V548ParitySysEx.corePageSlotSet(st.activePageIndex, idx, absMode = true, val7 = nv))
                    }
                }
            }
        }
    }
}
