// SPDX-License-Identifier: GPL-3.0-only
// FL-AUTO: Sandboxed Automation Rules (8 no-code rules + safe script compiler via op 94 sub 45).
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.ToastCenter
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.RfmFonts

object FlAutoSysEx {
    private fun frame(vararg data: Int): ByteArray {
        val out = ByteArray(data.size + 7)
        out[0] = 0xF0.toByte()
        out[1] = 0x7D
        out[2] = 0x46
        out[3] = 0x4C
        out[4] = WorkstationSysEx.CMD_C
        out[5] = 94
        for (i in data.indices) out[6 + i] = (data[i] and 0x7F).toByte()
        out[out.size - 1] = 0xF7.toByte()
        return out
    }

    fun setEnabled(enabled: Boolean): ByteArray = frame(45, 1, if (enabled) 1 else 0)
    fun setUseScript(useScript: Boolean): ByteArray = frame(45, 5, if (useScript) 1 else 0)
    fun queryStatus(): ByteArray = frame(45, 0)
    fun setRule(
        ruleIdx: Int,
        enabled: Boolean,
        trk: Int,
        trigSecs: Boolean,
        interval: Int,
        action: Int,
        paramId: Int = 250,
        paramVal: Int = 96,
    ): ByteArray {
        val iv = interval.coerceIn(1, 256)
        return frame(
            45, 2, ruleIdx and 7, if (enabled) 1 else 0, trk and 7,
            if (trigSecs) 1 else 0, iv and 127, (iv shr 7) and 1,
            action and 7, paramId and 127, paramVal and 127,
        )
    }

    fun compileScript(script: String): ByteArray {
        val ascii = script.encodeToByteArray().take(240).map { it.toInt() and 0x7F }.toIntArray()
        return frame(45, 4, *ascii)
    }
}

private val AUTO_ACTION_LABELS = listOf("NEXT PRST", "PREV PRST", "RAND PRST", "LIST", "NEXT ENG", "RAND ENG", "PARAM")

@Composable
fun FlAutoDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pal = LocalDeckTheme.current
    var masterOn by remember { mutableStateOf(false) }
    var useScript by remember { mutableStateOf(false) }
    var ruleIdx by remember { mutableIntStateOf(0) }
    var ruleTrigSecs by remember { mutableStateOf(false) }
    var ruleInterval by remember { mutableIntStateOf(4) }
    var ruleAction by remember { mutableIntStateOf(0) }
    var ruleParamId by remember { mutableIntStateOf(250) } // 250=CUT, 251=RES, 252=DRV
    var scriptText by remember {
        mutableStateOf("EVERY 4 BARS TRK 1 NEXT_PRST\nEVERY 8 BARS TRK 2 PARAM CUT 96\n")
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.bay)
            .border(1.dp, pal.border, RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "FL-AUTO · SANDBOXED AUTOMATION",
                style = TextStyle(fontFamily = RfmFonts.hardware, fontWeight = FontWeight.Bold, fontSize = dsp(11.5f), color = pal.textAccent(accent)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn(if (masterOn) "ON" else "OFF", "fl-auto-master", active = masterOn, accent = accent) {
                    masterOn = !masterOn
                    feed.sysexToFirmware(FlAutoSysEx.setEnabled(masterOn))
                }
                DeckMiniBtn(if (useScript) "SCRIPT" else "RULES", "fl-auto-mode", active = useScript, accent = Color(0xFF2DD4BF)) {
                    useScript = !useScript
                    feed.sysexToFirmware(FlAutoSysEx.setUseScript(useScript))
                }
            }
        }

        if (!useScript) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                DeckMiniBtn("R${ruleIdx + 1}", "fl-auto-rule", active = true, accent = accent, modifier = Modifier.weight(0.7f)) {
                    ruleIdx = (ruleIdx + 1) % 8
                }
                DeckMiniBtn(if (ruleTrigSecs) "${ruleInterval}S" else "${ruleInterval}B", "fl-auto-iv", active = false, accent = accent, modifier = Modifier.weight(0.8f)) {
                    ruleInterval = when (ruleInterval) {
                        1 -> 2; 2 -> 4; 4 -> 8; 8 -> 16; else -> 1
                    }
                }
                DeckMiniBtn(if (ruleTrigSecs) "SECS" else "BARS", "fl-auto-unit", active = ruleTrigSecs, accent = accent, modifier = Modifier.weight(0.8f)) {
                    ruleTrigSecs = !ruleTrigSecs
                }
                DeckMiniBtn(AUTO_ACTION_LABELS[ruleAction % AUTO_ACTION_LABELS.size], "fl-auto-act", active = false, accent = accent, modifier = Modifier.weight(1.3f)) {
                    ruleAction = (ruleAction + 1) % AUTO_ACTION_LABELS.size
                }
                if (ruleAction == 6) {
                    val pLbl = when (ruleParamId) { 250 -> "CUT"; 251 -> "RES"; 252 -> "DRV"; else -> "P$ruleParamId" }
                    DeckMiniBtn(pLbl, "fl-auto-param", active = true, accent = Color(0xFF2DD4BF), modifier = Modifier.weight(0.75f)) {
                        ruleParamId = when (ruleParamId) { 250 -> 251; 251 -> 252; else -> 250 }
                    }
                }
                DeckMiniBtn("APPLY", "fl-auto-apply", active = true, accent = accent, modifier = Modifier.weight(0.9f)) {
                    feed.sysexToFirmware(FlAutoSysEx.setRule(ruleIdx, true, ui.activePart, ruleTrigSecs, ruleInterval, ruleAction, ruleParamId))
                    feed.toast.show("FL-AUTO R${ruleIdx + 1} -> T${ui.activePart + 1} (${AUTO_ACTION_LABELS[ruleAction % AUTO_ACTION_LABELS.size]})", ToastCenter.Tone.OK, 1.8)
                }
            }
        } else {
            BasicTextField(
                value = scriptText,
                onValueChange = { scriptText = it },
                textStyle = TextStyle(fontFamily = RfmFonts.mono, fontSize = dsp(11f), color = pal.textPrimary),
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp, max = 96.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(pal.oled)
                    .border(1.dp, pal.border, RoundedCornerShape(6.dp))
                    .padding(6.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DeckMiniBtn("COMPILE & LOAD", "fl-auto-compile", active = true, accent = accent, modifier = Modifier.weight(1f)) {
                    useScript = true
                    feed.sysexToFirmware(FlAutoSysEx.compileScript(scriptText))
                    feed.sysexToFirmware(FlAutoSysEx.setUseScript(true))
                    feed.toast.show("FL-AUTO script compiled (sandboxed VM)", ToastCenter.Tone.OK, 1.8)
                }
                DeckMiniBtn("STATUS", "fl-auto-status", active = false, accent = accent) {
                    feed.sysexToFirmware(FlAutoSysEx.queryStatus())
                }
            }
        }
    }
}
