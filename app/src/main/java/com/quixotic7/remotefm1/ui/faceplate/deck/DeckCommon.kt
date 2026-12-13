// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Shared Studio Deck v4.1.0 UI components, mini-scope, and playable audition mini-keyboard.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

internal val DECK_CYAN = Color(0xFF3EE8C8)

internal enum class StudioDeckTab(val title: String) {
    SRC_OSC("1 · SRC / OSC"),
    FLT_EQ("2 · FLT / EQ"),
    ENV("3 · ENV"),
    MOD_XYZ("4 · MOD / XYZ"),
    FX_BUS("5 · FX / BUS"),
    MUTATE_SEQ("6 · MUT / SEQ"),
}

internal enum class StudioDeckSrcView(val label: String, val legacyTag: String? = null) {
    AUTO("AUTO"),
    VOX_PRO("VOX PRO"),
    HYPER8("HYPER8"),
    SEEDS("SEEDS"),
    VITALIS("VITALIS", "soundlab-tab-vitalis"),
    SURGE("SURGE XT", "soundlab-tab-surge"),
    VOICE_JN80("VA / JN-80", "soundlab-tab-voice"),
    PARAM8("PARAM 8"),
}

internal enum class StudioDeckSeqSub(val label: String, val legacyTag: String? = null) {
    MUTATE_ARP("MUT & ARP"),
    LINEAR_MIDI("LINEAR MIDI"),
    SCENES("SCENES", "soundlab-tab-scenes"),
    DSP_AI("DSP / AI", "soundlab-tab-dspai"),
    AUDIO_MIDI("AUDIO→MIDI", "soundlab-tab-audio-midi"),
    AI_SEQ("AI SEQ", "soundlab-tab-aiseq"),
}

@Composable
internal fun DeckCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
internal fun DeckSectionHeader(
    title: String,
    color: Color = DECK_CYAN,
    modifier: Modifier = Modifier,
) {
    BasicText(
        title,
        modifier = modifier,
        style = TextStyle(
            fontFamily = RfmFonts.hardware,
            fontWeight = FontWeight.Bold,
            fontSize = dsp(10.5f),
            letterSpacing = dsp(0.8f),
            color = color,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun DeckMiniBtn(
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    accent: Color = DECK_CYAN,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent else Palette.sheetRaised)
            .border(1.dp, if (active) accent else Palette.sheetBorder, RoundedCornerShape(8.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() }
            .padding(horizontal = 9.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(10f),
                color = if (active) Color(0xFF0A1014) else Palette.sheetText,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun DeckSliderRow(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color,
    tag: String,
    onChange: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            title,
            Modifier.width(88.dp),
            style = TextStyle(
                fontFamily = RfmFonts.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = dsp(12f),
                color = Palette.sheetText,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Slider(
            value = value.toFloat().coerceIn(range.start, range.endInclusive),
            onValueChange = { raw ->
                val next = raw.roundToInt().coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                if (next != value) onChange(next)
            },
            valueRange = range,
            modifier = Modifier.weight(1f).testTag(tag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Palette.sheetRaised,
            ),
        )
        BasicText(
            display,
            Modifier.width(46.dp),
            style = TextStyle(
                fontFamily = RfmFonts.mono,
                fontSize = dsp(11.5f),
                color = Palette.sheetMuted2,
                textAlign = TextAlign.End,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun DeckSegmentedRow(
    title: String,
    options: List<String>,
    selectedIdx: Int,
    tagPrefix: String,
    accent: Color = DECK_CYAN,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            title,
            Modifier.width(82.dp),
            style = TextStyle(
                fontFamily = RfmFonts.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = dsp(12f),
                color = Palette.sheetText,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier
                .weight(1f)
                .height(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Palette.sheetRaised)
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { idx, label ->
                val active = selectedIdx == idx
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) accent else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(idx) }
                        .testTag("$tagPrefix-$idx")
                        .semantics { selected = active; role = Role.Tab },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label,
                        Modifier.padding(horizontal = 3.dp),
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontWeight = FontWeight.Bold,
                            fontSize = dsp(9.5f),
                            color = if (active) Color(0xFF0A1014) else Palette.sheetMuted2,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(6.5f), maxFontSize = dsp(10f)),
                    )
                }
            }
        }
    }
}

/** Compact live Mini-OLED framebuffer / real-time audio scope in the Studio Deck top bar. */
@Composable
internal fun DeckMiniScope(
    feed: PanelFeed,
    ui: FaceplateUi,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val telem = feed.telemetry
    val cutoffNorm = (ui.slotTelem.getOrNull(0)?.normVal?.takeIf { it in 0..127 } ?: 64) / 127f
    val shapeNorm = (ui.slotTelem.getOrNull(1)?.normVal?.takeIf { it in 0..127 } ?: 64) / 127f
    Box(
        modifier
            .width(104.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF060A0E))
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(8.dp))
            .testTag("deck-mini-scope"),
    ) {
        Canvas(Modifier.fillMaxSize().padding(2.dp)) {
            feed.frames
            val dw = max(1, feed.displayWidth)
            val dh = max(1, feed.displayHeight)
            if (feed.frames > 0 && dw > 1 && dh > 1) {
                drawImage(
                    image = feed.image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(dw, dh),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.None,
                )
            } else {
                val w = size.width
                val h = size.height
                val mid = h * 0.5f
                drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, mid), Offset(w, mid), strokeWidth = 1f)
                val amp = (0.25f + 0.55f * max(telem.vuL, telem.vuR).coerceIn(0f, 1f)) * (h * 0.44f)
                val harm = 1f + 2f * shapeNorm
                val phaseShift = cutoffNorm * PI.toFloat()
                val path = Path()
                val steps = 32
                for (i in 0..steps) {
                    val x = w * (i.toFloat() / steps)
                    val t = i.toFloat() / steps * 2f * PI.toFloat()
                    val yVal = sin(t + phaseShift) * 0.7f + sin(t * harm) * 0.3f
                    val y = mid - yVal * amp
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, accent.copy(alpha = 0.30f), style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, DECK_CYAN, style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

private val MINI_KBD_NOTES = listOf(
    48 to false, 49 to true, 50 to false, 51 to true, 52 to false, 53 to false, 54 to true,
    55 to false, 56 to true, 57 to false, 58 to true, 59 to false,
    60 to false, 61 to true, 62 to false, 63 to true, 64 to false, 65 to false, 66 to true,
    67 to false,
)

/** Sleek playable 1.5-octave touch strip (C3..G4) docked at the bottom of Studio Deck for live auditioning. */
@Composable
internal fun DeckMiniKeyboardStrip(
    feed: PanelFeed,
    ui: FaceplateUi,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val activeNotes = remember { mutableStateMapOf<PointerId, Int>() }
    val heldNoteSet = remember { mutableStateMapOf<Int, Int>() }
    val ch = ui.activePart.coerceIn(0, 7)

    fun sendNoteOn(note: Int) {
        val count = heldNoteSet[note] ?: 0
        heldNoteSet[note] = count + 1
        if (count == 0) {
            feed.midiToFirmware(byteArrayOf((0x90 or ch).toByte(), note.toByte(), 108))
        }
    }

    fun sendNoteOff(note: Int) {
        val count = (heldNoteSet[note] ?: 0) - 1
        if (count <= 0) {
            heldNoteSet.remove(note)
            feed.midiToFirmware(byteArrayOf((0x80 or ch).toByte(), note.toByte(), 0))
        } else {
            heldNoteSet[note] = count
        }
    }

    val naturals = remember { MINI_KBD_NOTES.filter { !it.second } }

    Box(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0A0E14))
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(10.dp))
            .padding(3.dp)
            .testTag("deck-mini-kbd")
            .pointerInput(ch) {
                fun hitNote(pos: Offset, w: Float, h: Float): Int {
                    val natCount = naturals.size
                    val natW = (w / natCount).coerceAtLeast(1f)
                    val sharpH = h * 0.58f
                    if (pos.y <= sharpH) {
                        var natIdx = 0
                        for (i in MINI_KBD_NOTES.indices) {
                            val (midi, isSharp) = MINI_KBD_NOTES[i]
                            if (!isSharp) {
                                natIdx++
                            } else {
                                val cx = natIdx * natW
                                if (pos.x in (cx - natW * 0.34f)..(cx + natW * 0.34f)) {
                                    return midi
                                }
                            }
                        }
                    }
                    val idx = (pos.x / natW).toInt().coerceIn(0, natCount - 1)
                    return naturals[idx].first
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val firstNote = hitNote(down.position, size.width.toFloat(), size.height.toFloat())
                    activeNotes[down.id] = firstNote
                    sendNoteOn(firstNote)
                    while (true) {
                        val ev = awaitPointerEvent()
                        var anyAlive = false
                        for (c in ev.changes) {
                            if (c.pressed) {
                                anyAlive = true
                                val nextNote = hitNote(c.position, size.width.toFloat(), size.height.toFloat())
                                val prev = activeNotes[c.id]
                                if (prev == null) {
                                    activeNotes[c.id] = nextNote
                                    sendNoteOn(nextNote)
                                } else if (prev != nextNote) {
                                    sendNoteOff(prev)
                                    activeNotes[c.id] = nextNote
                                    sendNoteOn(nextNote)
                                }
                                c.consume()
                            } else {
                                val prev = activeNotes.remove(c.id)
                                if (prev != null) sendNoteOff(prev)
                            }
                        }
                        if (!anyAlive && activeNotes.isEmpty()) break
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val natW = w / naturals.size
            val gap = 2f
            naturals.forEachIndexed { idx, (midi, _) ->
                val lit = (heldNoteSet[midi] ?: 0) > 0
                val x = idx * natW + gap * 0.5f
                drawRoundRect(
                    color = if (lit) accent else Color(0xFFE7ECF2),
                    topLeft = Offset(x, 0f),
                    size = Size((natW - gap).coerceAtLeast(2f), h),
                    cornerRadius = CornerRadius(4f, 4f),
                )
            }
            var natIdx = 0
            val sharpW = natW * 0.62f
            val sharpH = h * 0.58f
            for ((midi, isSharp) in MINI_KBD_NOTES) {
                if (!isSharp) {
                    natIdx++
                } else {
                    val lit = (heldNoteSet[midi] ?: 0) > 0
                    val x = natIdx * natW - sharpW * 0.5f
                    drawRoundRect(
                        color = if (lit) DECK_CYAN else Color(0xFF1A2029),
                        topLeft = Offset(x, 0f),
                        size = Size(sharpW, sharpH),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }
        }
    }
}
