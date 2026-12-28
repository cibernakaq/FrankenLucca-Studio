// SPDX-License-Identifier: GPL-3.0-only
// Automated documentation @Preview suite for FrankenLucca Studio (A4 pipeline).
package com.quixotic7.remotefm1.ui.faceplate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.preset.CatalogTaxonomy
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts

@Preview(name = "Studio Doc — Taxonomy v2 Filter Strip", widthDp = 960, heightDp = 112, showBackground = true)
@Composable
fun StudioDocTaxonomyStripPreview() {
    val accent = Color(0xFF3EE8C8)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Palette.sheetBackground)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (cat in CatalogTaxonomy.TOP_ORDER.take(8)) {
                val active = cat == "BASS"
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else Palette.sheetSurface)
                        .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    BasicText(
                        cat,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (active) accent else Palette.sheetText,
                        ),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (tag in listOf("KEEP OPEN", "WARM", "ANALOG", "ACID", "EVOLVING", "PERCUSSIVE")) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Palette.sheetRaised)
                        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    BasicText(
                        tag,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = 10.sp,
                            color = Palette.sheetMuted2,
                        ),
                    )
                }
            }
        }
    }
}
