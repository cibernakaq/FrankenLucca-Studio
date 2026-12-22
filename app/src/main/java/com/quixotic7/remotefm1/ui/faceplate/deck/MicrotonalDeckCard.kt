// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// v5.32 Microtonal & Sethares Timbre-Scale Coupling Drawer (ED_CRV op 79).
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.theme.RfmFonts

/** Exact 1:1 mirror of firmware/src/unleashed/tessera/ts_scales.h (TS_MICRO_COUNT = 77). */
object MicrotonalSpec {
    const val SCALE_COUNT = 77

    val SCALE_NAMES: List<String> = listOf(
        "12-TET",
        "5EDO", "7EDO", "9EDO", "10EDO", "13EDO", "14EDO", "15EDO", "16EDO",
        "17EDO", "18EDO", "19EDO", "20EDO", "21EDO", "22EDO", "23EDO", "24EDO",
        "26EDO", "27EDO", "29EDO", "31EDO", "34EDO", "36EDO", "41EDO", "53EDO",
        "JI-MAJ", "JI-MIN", "JI-12", "JI-7L", "JI-7", "HARM8", "HARM16", "PARTCH", "HARRIS", "PYTH",
        "MT-1/4", "MT-1/3", "MT-1/6", "WERCK3", "KIRN3", "VALLOT", "YOUNG2",
        "RAST-J", "SABA-J", "SHRUTI", "SLENDR", "PELOG",
        "BP-ET", "BP-JI",
        "RAST", "BAYATI", "HIJAZ", "SABA", "HUSAYN", "SIKAH",
        "IN", "YO", "HIRA", "IWATO", "KUMOI", "RYUKYU", "MINYO",
        "ANDEAN", "SIKURI", "NAHAWD", "HIJAZK", "USSAK",
        "BHAIRO", "BHAIRV", "TODI", "YAMAN", "PELG-B", "SLND-J", "KORA-W",
        "CARLOS-A", "CARLOS-B", "CARLOS-G", "72EDO",
    )

    val CATEGORIES: List<Pair<String, List<Int>>> = listOf(
        "ALL" to (0..SCALE_COUNT).toList(),
        "EDO" to ((1..24).toList() + listOf(77)),
        "JI" to (25..34).toList(),
        "NON-OCT" to listOf(47, 48, 74, 75, 76),
        "MAQAM" to listOf(42, 43, 49, 50, 51, 52, 53, 54, 64, 65, 66),
        "RAGA" to listOf(44, 67, 68, 69, 70),
        "WORLD" to listOf(45, 46, 55, 56, 57, 58, 59, 60, 61, 62, 63, 71, 72, 73),
        "HIST" to (35..41).toList(),
    )

    fun periodLabelFor(index: Int): String = when (index) {
        47, 48 -> "1902c (3:1 Tritave)"
        74 -> "1170c (Carlos Alpha)"
        75 -> "1212c (Carlos Beta)"
        76 -> "1193c (Carlos Gamma)"
        else -> "1200c (2:1 Octave)"
    }

    /** ED_CRV op 79: [0x63, 79, 1, ti, scaleIdx] */
    fun buildSelectScaleSysEx(track: Int, scaleIdx: Int): ByteArray =
        byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 79, 1, (track and 7).toByte(), (scaleIdx.coerceIn(0, 127)).toByte(), 0xF7.toByte())

    /** ED_CRV op 79 sub 7: [0x63, 79, 7, ti, setharesOn(0/1)] */
    fun buildSetharesSysEx(track: Int, on: Boolean): ByteArray =
        byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, WorkstationSysEx.CMD_C.toByte(), 79, 7, (track and 7).toByte(), (if (on) 1 else 0).toByte(), 0xF7.toByte())

    /** ED_CRV op 79 sub 2 (.scl) or sub 4 (.kbm) payload import (7-bit ASCII bytes). */
    fun buildScalaImportSysEx(sub: Int, ascii: ByteArray): ByteArray {
        val clean = ascii.filter { it in 0..127 }.toByteArray()
        val out = ByteArray(8 + clean.size)
        out[0] = 0xF0.toByte(); out[1] = 0x7D; out[2] = 0x46; out[3] = 0x4C
        out[4] = WorkstationSysEx.CMD_C.toByte(); out[5] = 79; out[6] = (sub and 127).toByte()
        System.arraycopy(clean, 0, out, 7, clean.size)
        out[out.size - 1] = 0xF7.toByte()
        return out
    }
}

@Composable
fun MicrotonalDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val pal = LocalDeckTheme.current
    val trk = ui.activePart.coerceIn(0, 7)
    var selCat by remember { mutableIntStateOf(0) }
    var selScale by remember(trk) { mutableIntStateOf(0) }
    var setharesLock by remember(trk) { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("77 built-in scales · 72-deg Scala (.scl/.kbm)") }

    val sclPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.onSuccess { bytes ->
                if (bytes != null && bytes.size <= 32768) {
                    val name = uri.lastPathSegment ?: "file"
                    val isKbm = name.lowercase().endsWith(".kbm")
                    feed.sysexToFirmware(MicrotonalSpec.buildScalaImportSysEx(if (isKbm) 4 else 2, bytes))
                    statusText = "Imported ${if (isKbm) ".kbm" else ".scl"} (${bytes.size} B)"
                } else {
                    statusText = "File empty or too large"
                }
            }.onFailure { statusText = "Import failed: ${it.message}" }
        }
    }

    DeckCard(modifier = modifier.fillMaxWidth().testTag("deck-microtonal-card")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    BasicText(
                        "MICROTONAL & SETHARES LAB · T${trk + 1}",
                        style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent),
                    )
                    BasicText(
                        "${MicrotonalSpec.SCALE_NAMES.getOrElse(selScale) { "12-TET" }} · ${MicrotonalSpec.periodLabelFor(selScale)}",
                        style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 11.sp, color = pal.textMuted),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeckMiniBtn(
                        label = if (setharesLock) "SETHARES: ON" else "SETHARES: OFF",
                        tag = "micro-sethares-toggle",
                        active = setharesLock,
                        accent = accent,
                    ) {
                        val next = !setharesLock
                        setharesLock = next
                        feed.sysexToFirmware(MicrotonalSpec.buildSetharesSysEx(trk, next))
                        statusText = if (next) "ADDITIVE-64 partials locked to scale period" else "ADDITIVE-64 standard 2:1 harmonics"
                    }
                    DeckMiniBtn(
                        label = "IMPORT .SCL/.KBM",
                        tag = "micro-import-scl-btn",
                        active = false,
                        accent = accent,
                    ) {
                        sclPicker.launch(arrayOf("*/*"))
                    }
                }
            }

            // Category pills
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MicrotonalSpec.CATEGORIES.forEachIndexed { idx, (name, _) ->
                    val active = idx == selCat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) accent.copy(alpha = 0.22f) else pal.oled)
                            .border(1.dp, if (active) accent else pal.textMuted.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                            .clickable { selCat = idx }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("micro-cat-$name"),
                    ) {
                        BasicText(
                            name,
                            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (active) accent else pal.textPrimary),
                        )
                    }
                }
            }

            // Scale chips in selected category
            val indices = MicrotonalSpec.CATEGORIES.getOrNull(selCat)?.second ?: listOf(0)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (si in indices) {
                    val label = MicrotonalSpec.SCALE_NAMES.getOrElse(si) { "S$si" }
                    val active = si == selScale
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) accent else pal.oled)
                            .border(1.dp, if (active) accent else pal.textMuted.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                            .clickable {
                                selScale = si
                                feed.sysexToFirmware(MicrotonalSpec.buildSelectScaleSysEx(trk, si))
                                statusText = "T${trk + 1} scale: $label (${MicrotonalSpec.periodLabelFor(si)})"
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("micro-scale-$si"),
                    ) {
                        BasicText(
                            label,
                            style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (active) Color.Black else pal.textPrimary),
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            BasicText(
                statusText,
                style = TextStyle(fontFamily = RfmFonts.ui, fontSize = 10.sp, color = pal.textMuted),
            )
        }
    }
}
