// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Shared Studio Deck v5.0.0 ("Obsidian Hardware Cockpit") palette, machined controls, mini-scope, and audition mini-keyboard.
package com.quixotic7.remotefm1.ui.faceplate.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.dsp
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Dynamic hardware cockpit palette derived from the active workstation [Theme]. */
internal data class DeckThemePalette(
    val chassis: Color,
    val bay: Color,
    val rackTop: Color,
    val rackMid: Color,
    val rackBot: Color,
    val rackHeader: Color,
    val oled: Color,
    val border: Color,
    val keycapTop: Color,
    val keycapBot: Color,
    val keycapActiveTop: Color,
    val keycapActiveBot: Color,
    val keycapBorder: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val keycapText: Color,
    val keycapActiveText: Color,
    val sliderCapTop: Color,
    val sliderCapMid: Color,
    val sliderCapBot: Color,
    val knobRim: Color,
    val knobTop: Color,
    val knobMid: Color,
    val knobBot: Color,
    val knobMark: Color,
    val ledOff: Color,
    val oledOffSeg: Color,
    val tickColor: Color,
    val kbdShell: Color,
    val isLight: Boolean,
    val headerBgRgb: Rgb,
    val bayBgRgb: Rgb,
) {
    /**
     * Opción A (Hardware Silkscreen + Color LEDs):
     * On light / metallic themes (`L* > 44`), section headers & chassis labels use high-contrast silkscreen ink
     * (`textPrimary` = `theme.label`) while the section color shines in the LED dot, hairline bar, encoder ring,
     * and dark OLED readouts. On dark themes, verifies WCAG contrast >= 5.5 against header/bay backgrounds.
     */
    fun textAccent(accent: Color): Color {
        if (isLight) return textPrimary
        val accentRgb = Rgb(accent.red.toDouble(), accent.green.toDouble(), accent.blue.toDouble())
        if (accentRgb.contrast(headerBgRgb) >= 5.5 && accentRgb.contrast(bayBgRgb) >= 5.5) {
            return accent
        }
        val lab = accentRgb.lab
        var l = lab.l
        while (l < 90.0) {
            l += 6.0
            val lifted = Rgb.fromLab(l.coerceAtMost(90.0), lab.a * 0.92, lab.b * 0.92)
            if (lifted.contrast(headerBgRgb) >= 5.5 && lifted.contrast(bayBgRgb) >= 5.5) {
                return lifted.color
            }
        }
        return textPrimary
    }

    companion object {
        private fun makeDefault(): DeckThemePalette {
            val hRgb = Rgb.hex("#090C11")!!
            val bRgb = Rgb.hex("#11151C")!!
            return DeckThemePalette(
                chassis = Color(0xFF0B0E13),
                bay = bRgb.color,
                rackTop = Color(0xFF141922),
                rackMid = Color(0xFF10141C),
                rackBot = Color(0xFF0B0E14),
                rackHeader = hRgb.color,
                oled = Color(0xFF05070A),
                border = Color(0xFF222A37),
                keycapTop = Color(0xFF181E28),
                keycapBot = Color(0xFF11151D),
                keycapActiveTop = Color(0xFF212937),
                keycapActiveBot = Color(0xFF141A24),
                keycapBorder = Color(0xFF2A3444),
                textPrimary = Color(0xFFF1F5F9),
                textMuted = Color(0xFF94A3B8),
                keycapText = Color(0xFF94A3B8),
                keycapActiveText = Color(0xFFF8FAFC),
                sliderCapTop = Color(0xFF4A5668),
                sliderCapMid = Color(0xFF28303D),
                sliderCapBot = Color(0xFF1A2029),
                knobRim = Color(0xFF1F2733),
                knobTop = Color(0xFF323C4B),
                knobMid = Color(0xFF1D232D),
                knobBot = Color(0xFF11151B),
                knobMark = Color(0xFFF8FAFC),
                ledOff = Color(0xFF2B3442),
                oledOffSeg = Color(0xFF19202B),
                tickColor = Color.White.copy(alpha = 0.14f),
                kbdShell = Color(0xFF0A0E14),
                isLight = false,
                headerBgRgb = hRgb,
                bayBgRgb = bRgb,
            )
        }

        fun default(): DeckThemePalette = makeDefault()

        fun fromTheme(theme: Theme): DeckThemePalette {
            val bodyRgb = theme.body
            val bodyL = bodyRgb.lab.l
            val isLight = bodyL > 44.0
            val bayRgb = when {
                isLight && bodyL < 68.0 -> bodyRgb.lightness(3.0)
                isLight -> bodyRgb.lightness(-4.0)
                else -> theme.bed
            }
            val rackHeaderRgb = when {
                isLight && bodyL < 68.0 -> bodyRgb.lightness(6.0)
                isLight -> bodyRgb.lightness(-9.0)
                else -> bayRgb.lightness(-5.0)
            }
            val rackTopRgb = bayRgb.lightness(if (isLight) 2.5 else 3.0)
            val rackBotRgb = bayRgb.lightness(if (isLight) -4.5 else -4.0)
            val borderRgb = when {
                isLight && bodyL < 68.0 -> bodyRgb.lightness(-20.0)
                isLight -> bodyRgb.lightness(-18.0)
                else -> bodyRgb.lightness(12.0)
            }
            val keyRgb = theme.key
            val keyTopRgb = keyRgb.lightness(if (isLight) 4.0 else 4.0)
            val keyBotRgb = keyRgb.lightness(if (isLight) -4.0 else -3.0)
            val keyActiveTopRgb = if (isLight) keyRgb.lightness(-11.0) else keyRgb.lightness(10.0)
            val keyActiveBotRgb = if (isLight) keyRgb.lightness(-17.0) else keyRgb.lightness(3.0)
            val activeTextRgb = if (keyActiveTopRgb.contrast(Theme.NEAR_WHITE) >= keyActiveTopRgb.contrast(Theme.NEAR_BLACK)) {
                Theme.NEAR_WHITE
            } else {
                Theme.NEAR_BLACK
            }
            val rawMutedRgb = if (isLight) bodyRgb.lightness(-44.0) else bodyRgb.lightness(44.0)
            val mutedRgb = if (rawMutedRgb.contrast(bayRgb) >= 4.5 && rawMutedRgb.contrast(bodyRgb) >= 4.2) {
                rawMutedRgb
            } else {
                theme.label
            }
            val oledRgb = if (theme.bezel.lab.l > 22.0) {
                Rgb.fromLab(7.0, theme.bezel.lab.a * 0.2, theme.bezel.lab.b * 0.2)
            } else {
                theme.bezel.lightness(-3.0)
            }
            val knobRgb = theme.knob
            val capBase = if (isLight) bodyRgb.lightness(-32.0) else Rgb.hex("#28303D")!!
            return DeckThemePalette(
                chassis = bodyRgb.color,
                bay = bayRgb.color,
                rackTop = rackTopRgb.color,
                rackMid = bayRgb.color,
                rackBot = rackBotRgb.color,
                rackHeader = rackHeaderRgb.color,
                oled = oledRgb.color,
                border = borderRgb.color,
                keycapTop = keyTopRgb.color,
                keycapBot = keyBotRgb.color,
                keycapActiveTop = keyActiveTopRgb.color,
                keycapActiveBot = keyActiveBotRgb.color,
                keycapBorder = theme.lo.color,
                textPrimary = theme.label.color,
                textMuted = mutedRgb.color,
                keycapText = theme.keyText.color,
                keycapActiveText = activeTextRgb.color,
                sliderCapTop = capBase.lightness(12.0).color,
                sliderCapMid = capBase.color,
                sliderCapBot = capBase.lightness(-9.0).color,
                knobRim = knobRgb.lightness(if (isLight) -12.0 else 6.0).color,
                knobTop = knobRgb.lightness(10.0).color,
                knobMid = knobRgb.color,
                knobBot = knobRgb.lightness(-9.0).color,
                knobMark = theme.mark.color,
                ledOff = theme.ledOff.color,
                oledOffSeg = oledRgb.lightness(9.0).color,
                tickColor = if (isLight) Color.Black.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f),
                kbdShell = if (isLight) bodyRgb.lightness(-14.0).color else Color(0xFF0A0E14),
                isLight = isLight,
                headerBgRgb = rackHeaderRgb,
                bayBgRgb = bayRgb,
            )
        }
    }
}

internal val LocalDeckTheme = compositionLocalOf { DeckThemePalette.default() }

internal val DECK_CHASSIS: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.chassis
internal val DECK_BAY: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.bay
internal val DECK_OLED: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.oled
internal val DECK_BORDER: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.border
internal val DECK_KEYCAP: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.keycapTop
internal val DECK_KEY_BORDER: Color @Composable @ReadOnlyComposable get() = LocalDeckTheme.current.keycapBorder

internal val DECK_ACCENT_OSC = Color(0xFF35E3C7)
internal val DECK_ACCENT_FLT = Color(0xFF4AA8FF)
internal val DECK_ACCENT_ENV = Color(0xFFF5A623)
internal val DECK_ACCENT_MOD = Color(0xFFA97BFF)

/* Unified medium typography scale across all Studio Deck tabs and drawers (v5.30 polish). */
internal const val DECK_FONT_TITLE = 12.5f
internal const val DECK_FONT_BODY = 11.5f
internal const val DECK_FONT_CONTROL = 11.0f
internal const val DECK_FONT_DENSE = 10.5f
internal val DECK_ACCENT_FX = Color(0xFF2ED47A)
internal val DECK_ACCENT_SEQ = Color(0xFFFF6B5A)
internal val DECK_CYAN = DECK_ACCENT_OSC

internal enum class StudioDeckTab(val title: String, val shortTitle: String, val accent: Color) {
    SRC_OSC("1 · SRC / OSC", "1 · OSC", DECK_ACCENT_OSC),
    FLT_EQ("2 · FLT / EQ", "2 · FLT", DECK_ACCENT_FLT),
    ENV("3 · ENV", "3 · ENV", DECK_ACCENT_ENV),
    MOD_XYZ("4 · MOD / XYZ", "4 · MOD", DECK_ACCENT_MOD),
    FX_BUS("5 · FX / BUS", "5 · FX", DECK_ACCENT_FX),
    MUTATE_SEQ("6 · MUT / SEQ", "6 · SEQ", DECK_ACCENT_SEQ),
}

/** Slot contract for each Studio Deck module under the Geometry A Center-LCD Hardware Cockpit. */
internal class DeckGeometryATabSpec(
    val lcdPageLabel: String,
    val bankATitle: String,
    val bankAContent: @Composable ColumnScope.() -> Unit,
    val bankB1Title: String,
    val bankB1LedOn: Boolean = true,
    val bankB1HeaderTrailing: @Composable RowScope.() -> Unit = {},
    val bankB1Content: @Composable ColumnScope.() -> Unit,
    val bankB2Title: String,
    val bankB2LedOn: Boolean = true,
    val bankB2HeaderTrailing: @Composable RowScope.() -> Unit = {},
    val bankB2Content: @Composable ColumnScope.() -> Unit,
    val contextTitle: String,
    val contextKnobs: List<DeckContextKnobSpec>,
    val isLowerReplaced: Boolean = false,
    val lowerReplacementContent: @Composable ColumnScope.() -> Unit = {},
    val lowerStripContent: @Composable ColumnScope.() -> Unit = {},
)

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

internal enum class StudioDeckFloatingDrawer(
    val label: String,
    val tab: StudioDeckTab,
    val btnTag: String,
    val legacyTag: String? = null,
) {
    VOX_PRO("VOX PRO", StudioDeckTab.SRC_OSC, "deck-src-view-vox_pro"),
    HYPER8("HYPER8", StudioDeckTab.SRC_OSC, "deck-src-view-hyper8"),
    SEEDS("SEEDS", StudioDeckTab.SRC_OSC, "deck-src-view-seeds"),
    VITALIS("VITALIS", StudioDeckTab.SRC_OSC, "deck-src-view-vitalis", "soundlab-tab-vitalis"),
    SURGE("SURGE XT", StudioDeckTab.SRC_OSC, "deck-src-view-surge", "soundlab-tab-surge"),
    VOICE_JN80("VA / JN-80", StudioDeckTab.SRC_OSC, "deck-src-view-voice_jn80", "soundlab-tab-voice"),
    PARAM8("PARAM 8", StudioDeckTab.SRC_OSC, "deck-src-view-param8"),
    FAUNA_BIOLAB("FAUNA LAB", StudioDeckTab.SRC_OSC, "deck-src-view-fauna"),
    MODULAR_X("MODULAR-X", StudioDeckTab.SRC_OSC, "deck-src-view-modular_x"),
    TONEWHEEL("B3 BARS", StudioDeckTab.SRC_OSC, "deck-src-view-b3"),
    SUBHARM("SUBHARM", StudioDeckTab.SRC_OSC, "deck-src-view-subharm"),
    WSEQ("WSEQ USR", StudioDeckTab.SRC_OSC, "deck-src-view-wseq"),
    SLICE_PRO("SLICE PRO", StudioDeckTab.SRC_OSC, "deck-src-view-slice"),
    VECTOR_ENV("VEC ENV", StudioDeckTab.SRC_OSC, "deck-src-view-vector"),
    CORE_PAGES("CORE PAGES", StudioDeckTab.SRC_OSC, "deck-src-view-core-pages"),
    MIXER_8CH("MIXER 8CH", StudioDeckTab.MUTATE_SEQ, "deck-drawer-mixer8"),
    MOTION_LANES("MOTION", StudioDeckTab.MUTATE_SEQ, "deck-drawer-motion"),
    SAMPLE_KEYZONE("KEYZONE", StudioDeckTab.SRC_OSC, "deck-drawer-keyzone"),
    LINEAR_MIDI("LINEAR MIDI", StudioDeckTab.MUTATE_SEQ, "deck-seq-sub-linear_midi"),
    SCENES("SCENES", StudioDeckTab.MUTATE_SEQ, "deck-seq-sub-scenes", "soundlab-tab-scenes"),
    DSP_AI("DSP / AI", StudioDeckTab.MUTATE_SEQ, "deck-seq-sub-dsp_ai", "soundlab-tab-dspai"),
    AUDIO_MIDI("AUDIO→MIDI", StudioDeckTab.MUTATE_SEQ, "deck-seq-sub-audio_midi", "soundlab-tab-audio-midi"),
    AI_SEQ("AI SEQ", StudioDeckTab.MUTATE_SEQ, "deck-seq-sub-ai_seq", "soundlab-tab-aiseq"),
    GENO_DNA("GENO-DNA", StudioDeckTab.MUTATE_SEQ, "deck-drawer-geno-dna"),
    DSL_SCRIPT("SCRIPT DSL", StudioDeckTab.MUTATE_SEQ, "deck-drawer-dsl-script"),
    CROSS_MORPH("X-MORPH", StudioDeckTab.MUTATE_SEQ, "deck-drawer-cross-morph"),
    MICROTONAL("MICROTONAL", StudioDeckTab.MUTATE_SEQ, "deck-drawer-microtonal"),
    MIDI_LIB("MIDI LIB", StudioDeckTab.MUTATE_SEQ, "deck-drawer-midi-lib"),
    SEQ_STUDIO("SEQ STUDIO", StudioDeckTab.MUTATE_SEQ, "deck-drawer-seq-studio"),
    TESSERA("TESSERA", StudioDeckTab.MUTATE_SEQ, "deck-drawer-tessera"),
}

@Composable
internal fun DeckCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(DECK_BAY)
            .border(1.dp, DECK_BORDER, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
    val pal = LocalDeckTheme.current
    BasicText(
        title,
        modifier = modifier,
        style = TextStyle(
            fontFamily = RfmFonts.hardware,
            fontWeight = FontWeight.Bold,
            fontSize = dsp(12f),
            letterSpacing = dsp(0.8f),
            color = pal.textAccent(color),
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Anodized hardware keycap with razor-sharp top LED strip when active. */
@Composable
internal fun DeckMiniBtn(
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    accent: Color = DECK_CYAN,
    onClick: () -> Unit,
) {
    val pal = LocalDeckTheme.current
    val bgTop = if (active) pal.keycapActiveTop else pal.keycapTop
    val bgBot = if (active) pal.keycapActiveBot else pal.keycapBot
    Box(
        modifier
            .height(31.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(bgTop, bgBot)))
            .border(1.dp, if (active) accent.copy(alpha = 0.78f) else pal.keycapBorder, RoundedCornerShape(6.dp))
            .drawBehind {
                if (active) {
                    drawLine(
                        color = accent,
                        start = Offset(6f, 2.2f),
                        end = Offset((size.width - 6f).coerceAtLeast(6f), 2.2f),
                        strokeWidth = 3.0f,
                        cap = StrokeCap.Round,
                    )
                }
            }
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
                fontSize = dsp(11.5f),
                letterSpacing = dsp(0.35f),
                color = if (active) pal.keycapActiveText else pal.keycapText,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(9.5f), maxFontSize = dsp(11.5f)),
        )
    }
}

/** Machined Obsidian horizontal hardware bar slider with recessed trough, tick marks, metallic thumb cap, and OLED readout. */
@Composable
internal fun DeckSliderRow(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color,
    tag: String,
    defaultValue: Int = ((range.start + range.endInclusive) * 0.5f).roundToInt(),
    onChange: (Int) -> Unit,
) {
    val span = (range.endInclusive - range.start).coerceAtLeast(1f)
    val norm = ((value.toFloat() - range.start) / span).coerceIn(0f, 1f)
    val bipolar = range.start < 0f
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)
    val pal = LocalDeckTheme.current

    Row(
        Modifier.fillMaxWidth().height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title.isNotEmpty()) {
            BasicText(
                title,
                Modifier.width(86.dp),
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = dsp(11.5f),
                    color = pal.textMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Canvas(
            Modifier
                .weight(1f)
                .height(24.dp)
                .testTag(tag)
                .semantics(mergeDescendants = true) {
                    contentDescription = title
                    stateDescription = display
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        value.toFloat().coerceIn(range.start, range.endInclusive),
                        range,
                    )
                }
                .pointerInput(range.start, range.endInclusive, defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            val clamped = defaultValue.coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                            if (clamped != currentValue) currentOnChange(clamped)
                        },
                    )
                }
                .pointerInput(range.start, range.endInclusive) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        fun applyX(px: Float) {
                            val pad = 8f
                            val usable = (size.width.toFloat() - 2f * pad).coerceAtLeast(1f)
                            val n = ((px - pad) / usable).coerceIn(0f, 1f)
                            val next = (range.start + n * span).roundToInt()
                                .coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                            if (next != currentValue) currentOnChange(next)
                        }
                        applyX(down.position.x)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            applyX(c.position.x)
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val padX = 8f
            val trackW = (w - 2f * padX).coerceAtLeast(1f)
            val cy = h * 0.5f

            // Precision calibration tick marks along trough
            for (t in 0..8) {
                val tx = padX + trackW * (t / 8f)
                val tickH = if (t % 4 == 0) 4.5f else 2.5f
                drawLine(pal.tickColor, Offset(tx, cy + 5.5f), Offset(tx, cy + 5.5f + tickH), 1f)
            }

            // Recessed pitch-black channel slot
            drawRoundRect(
                color = pal.oled,
                topLeft = Offset(padX, cy - 3.5f),
                size = Size(trackW, 7f),
                cornerRadius = CornerRadius(3.5f, 3.5f),
            )
            drawRoundRect(
                color = pal.border,
                topLeft = Offset(padX, cy - 3.5f),
                size = Size(trackW, 7f),
                cornerRadius = CornerRadius(3.5f, 3.5f),
                style = Stroke(0.8f),
            )

            // Active glowing fill bar (unipolar or bipolar from center)
            val thumbX = padX + norm * trackW
            val fillLeft = if (bipolar) minOf(padX + trackW * 0.5f, thumbX) else padX
            val fillWidth = if (bipolar) kotlin.math.abs(thumbX - (padX + trackW * 0.5f)) else (thumbX - padX)
            if (fillWidth > 1f) {
                drawRoundRect(
                    color = accent.copy(alpha = 0.85f),
                    topLeft = Offset(fillLeft, cy - 2.2f),
                    size = Size(fillWidth, 4.4f),
                    cornerRadius = CornerRadius(2.2f, 2.2f),
                )
            }

            // Brushed metallic fader cap
            val capW = 12f
            val capH = 16f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(pal.sliderCapTop, pal.sliderCapBot),
                    startY = cy - capH * 0.5f,
                    endY = cy + capH * 0.5f,
                ),
                topLeft = Offset(thumbX - capW * 0.5f, cy - capH * 0.5f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3f, 3f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.24f),
                topLeft = Offset(thumbX - capW * 0.5f, cy - capH * 0.5f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(0.8f),
            )
            drawLine(
                color = accent,
                start = Offset(thumbX, cy - capH * 0.34f),
                end = Offset(thumbX, cy + capH * 0.34f),
                strokeWidth = 1.8f,
                cap = StrokeCap.Round,
            )
        }
        Box(
            Modifier
                .width(46.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(DECK_OLED)
                .border(1.dp, DECK_BORDER, RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            BasicText(
                display,
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(DECK_FONT_DENSE),
                    color = accent,
                    textAlign = TextAlign.End,
                ),
                maxLines = 1,
            )
        }
    }
}

/** Anodized Obsidian hardware toggle rocker with top LED indicator & Switch semantics. */
@Composable
internal fun DeckToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = DECK_CYAN,
    labelOn: String = "ON",
    labelOff: String = "OFF",
    contentDesc: String = "Toggle",
) {
    val pal = LocalDeckTheme.current
    val led = if (checked) accent else pal.ledOff
    val toggleBg = if (checked) {
        androidx.compose.ui.graphics.lerp(pal.oled, accent, 0.16f)
    } else {
        pal.oled
    }
    Box(
        modifier
            .width(56.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(toggleBg)
            .border(1.dp, if (checked) accent.copy(alpha = 0.72f) else pal.border, RoundedCornerShape(6.dp))
            .drawBehind {
                val barW = size.width * 0.48f
                drawLine(
                    color = led,
                    start = Offset(4f, 1.5f),
                    end = Offset(4f + barW, 1.5f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round,
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
                contentDescription = contentDesc
            }
            .clickable(remember { MutableInteractionSource() }, null) {
                onCheckedChange(!checked)
            }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier
                    .width(7.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (checked) accent else pal.oledOffSeg),
            )
            BasicText(
                if (checked) labelOn else labelOff,
                style = TextStyle(
                    fontFamily = RfmFonts.hardware,
                    fontWeight = FontWeight.Bold,
                    fontSize = dsp(11f),
                    color = if (checked) accent else Color(0xFF94A3B8),
                ),
                maxLines = 1,
            )
        }
    }
}

/** Anodized dark hardware rocker bank with top LED bar indicators (zero flat orange capsules). */
@Composable
internal fun DeckSegmentedRow(
    title: String,
    options: List<String>,
    selectedIdx: Int,
    tagPrefix: String,
    accent: Color = DECK_CYAN,
    compactTitleWidth: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    val pal = LocalDeckTheme.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            title,
            Modifier.width(if (compactTitleWidth) 68.dp else 86.dp),
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.SemiBold,
                fontSize = dsp(11.5f),
                color = pal.textMuted,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier
                .weight(1f)
                .height(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(pal.bay)
                .border(1.dp, pal.border, RoundedCornerShape(7.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { idx, label ->
                val active = selectedIdx == idx
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (active) Brush.verticalGradient(listOf(pal.keycapActiveTop, pal.keycapActiveBot))
                            else Brush.verticalGradient(listOf(pal.keycapTop, pal.keycapBot)),
                        )
                        .border(1.dp, if (active) accent.copy(alpha = 0.65f) else Color.Transparent, RoundedCornerShape(5.dp))
                        .drawBehind {
                            if (active) {
                                drawLine(
                                    color = accent,
                                    start = Offset(6f, 2.2f),
                                    end = Offset((size.width - 6f).coerceAtLeast(6f), 2.2f),
                                    strokeWidth = 2.6f,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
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
                            fontSize = dsp(11f),
                            color = if (active) pal.keycapActiveText else pal.keycapText,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(9.5f), maxFontSize = dsp(11f)),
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
            .width(86.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(DECK_OLED)
            .border(1.dp, DECK_BORDER, RoundedCornerShape(6.dp))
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
    height: Dp = 148.dp,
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
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(DECK_CHASSIS)
            .border(1.dp, DECK_BORDER, RoundedCornerShape(10.dp))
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
