// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import androidx.compose.ui.graphics.Color
import com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_ENV
import com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_FLT
import com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_FX
import com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_MOD
import com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_OSC
import com.quixotic7.remotefm1.ui.faceplate.deck.DECK_ACCENT_SEQ
import com.quixotic7.remotefm1.ui.faceplate.deck.DeckThemePalette
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import com.quixotic7.remotefm1.ui.theme.color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DeckThemePaletteTest {
    private fun Color.toRgb(): Rgb = Rgb(red.toDouble(), green.toDouble(), blue.toDouble())

    @Test
    fun opcionASilkscreenAndWcgacContrastHoldForAll14Themes() {
        val f = listOf(File("../app/src/main/assets/tokens.json"), File("app/src/main/assets/tokens.json"))
            .first { it.isFile }
        val tokens = ThemeTokens(f.readText())
        val accents = listOf(
            DECK_ACCENT_OSC,
            DECK_ACCENT_FLT,
            DECK_ACCENT_ENV,
            DECK_ACCENT_MOD,
            DECK_ACCENT_FX,
            DECK_ACCENT_SEQ,
        )
        assertTrue("expected >= 14 themes", tokens.presets.size >= 14)

        for (theme in tokens.presets) {
            val pal = DeckThemePalette.fromTheme(theme)
            val mutedContrast = pal.textMuted.toRgb().contrast(pal.bayBgRgb)
            assertTrue(
                "${theme.name} muted contrast ($mutedContrast) < 4.5",
                mutedContrast >= 4.5,
            )
            for (acc in accents) {
                val fg = pal.textAccent(acc)
                if (pal.isLight) {
                    assertEquals(
                        "${theme.name} light theme textAccent should use hardware silkscreen theme.label",
                        theme.label.color,
                        fg,
                    )
                }
                val hdrContrast = fg.toRgb().contrast(pal.headerBgRgb)
                val bayContrast = fg.toRgb().contrast(pal.bayBgRgb)
                assertTrue(
                    "${theme.name} header contrast ($hdrContrast) < 5.0",
                    hdrContrast >= 5.0,
                )
                assertTrue(
                    "${theme.name} bay contrast ($bayContrast) < 5.0",
                    bayContrast >= 5.0,
                )
            }
        }
    }
}
