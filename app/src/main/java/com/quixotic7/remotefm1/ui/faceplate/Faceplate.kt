// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Sources/RFMKit/Faceplate/Faceplate.swift
// The on-screen FM-1 (design/README.md sections 1-4): the whole view is the faceplate, in one of three views
//   Full      everything in the hardware's arrangement (phone portrait with the scrolling keybed, phone landscape,
//             tablet landscape, tablet portrait: FaceplateLayout)
//   Controls  a big display, one knob row (MAIN | KN 1-4) and a deck: BUTTONS (6 x 2 + OCT) or KEYS
//   Screen    the display alone
// Sideways swipes on the background move between the views (page dots and the sheet's tiles do the same); in
// Controls a sideways swipe on the knob row switches its set, and one in the deck switches the deck. The grabber (a
// tap, or a swipe down) opens the pull-down sheet. The feed is polled every frame while a faceplate is on screen.
package com.quixotic7.remotefm1.ui.faceplate

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.AppModel
import com.quixotic7.remotefm1.RfmEngine
import com.quixotic7.remotefm1.preset.BundledDataPackInstaller
import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.ui.theme.Palette
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import com.quixotic7.remotefm1.ui.theme.Skin
import com.quixotic7.remotefm1.ui.theme.SkinBackground
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.color
import kotlin.math.abs
import kotlin.math.max

/**
 * The faceplate filling its space. [kind]: null picks the layout from the size. [chrome]: the status row / grabber
 * and the page dots. [poll]: this one polls the feed (the theme editor's preview doesn't). [skin]: an image behind it
 * (SkinStore; iOS ca42bbc).
 */
@Composable
fun FaceplateView(feed: PanelFeed, ui: FaceplateUi, theme: Theme, chip: PanelChip,
                  @Suppress("UNUSED_PARAMETER") protector: ScreenProtector = ScreenProtector(null),
                  modifier: Modifier = Modifier, kind: FaceplateLayout.Kind? = null, chrome: Boolean = true,
                  poll: Boolean = true, onWord: (() -> Unit)? = null, openSheet: () -> Unit = {},
                  openSoundLab: (() -> Unit)? = null, skin: Skin? = null, chipText: () -> String = { chip.text },
                  onOpenModSlot: ((Int) -> Unit)? = null,
                  presetCatalog: PresetCatalog? = null,
                  dataPackInstaller: BundledDataPackInstaller? = null,
                  onOpenPresetBrowser: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
    LaunchedEffect(feed) {
        feed.syncSettingsFromPrefs(prefs)
        DisplayScaleStore.ensureLoaded(prefs)
        DisplayToneStore.ensureLoaded(prefs)
    }
    DisposableEffect(ctx, ui) {
        if (prefs.contains(DisplayScalePrefs.KEY)) {
            ui.displayScale = DisplayScalePrefs.read(prefs)
        }
        if (prefs.contains(DisplayTonePrefs.KEY_PRESET) ||
            prefs.contains(DisplayTonePrefs.KEY_SATURATION) ||
            prefs.contains(DisplayTonePrefs.KEY_BRIGHTNESS)
        ) {
            ui.displayTone = DisplayTonePrefs.read(prefs)
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            when (key) {
                DisplayScalePrefs.KEY -> ui.displayScale = DisplayScalePrefs.read(p)
                DisplayTonePrefs.KEY_PRESET,
                DisplayTonePrefs.KEY_SATURATION,
                DisplayTonePrefs.KEY_BRIGHTNESS -> {
                    DisplayToneStore.reload(p)
                    ui.displayTone = DisplayTonePrefs.read(p)
                }
                HostKeybedMode.PREF_KEY,
                KeybedZoomPrefs.KEY,
                KeybedSettingsStore.ALWAYS_SHOW_RIBBON_PREF_KEY -> {
                    val tablet = ctx.resources.configuration.smallestScreenWidthDp >= 600
                    KeybedSettingsStore.reload(p, isTablet = tablet)
                }
                KeybedTheme.PREF_KEY -> KeybedThemeStore.reload(p)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LaunchedEffect(ui.externalMidiKeyboardConnected) {
        if (!ui.externalMidiKeyboardConnected && ui.hideKeysAndWheels) {
            ui.hideKeysAndWheels = false
        }
    }
    val storeScale = DisplayScaleStore.current.factor
    var lastStoreScale by remember { mutableStateOf(storeScale) }
    LaunchedEffect(storeScale) {
        if (storeScale != lastStoreScale) {
            lastStoreScale = storeScale
            ui.displayScale = storeScale
        }
    }
    val storeTone = DisplayToneStore.current
    var lastStoreTone by remember { mutableStateOf(storeTone) }
    LaunchedEffect(storeTone) {
        if (storeTone != lastStoreTone) {
            lastStoreTone = storeTone
            ui.displayTone = storeTone
        }
    }
    var lastObservedFwLcdTone by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(ui.v090State.synced, ui.v090State.lcdTone) {
        if (ui.v090State.synced) {
            val prev = lastObservedFwLcdTone
            val next = ui.v090State.lcdTone
            lastObservedFwLcdTone = next
            // Ignore firmware's 0->1 boot transition to SOFT; only mirror deliberate runtime TONE changes.
            if (prev != null && prev != next && !(prev == 0 && next == 1)) {
                val preset = v090LcdToneToPreset(next)
                DisplayToneStore.selectPreset(prefs, preset)
                ui.displayTone = DisplayToneStore.current
            }
        } else {
            lastObservedFwLcdTone = null
        }
    }
    if (poll) {
        DisposableEffect(feed, ui) {
            feed.telemUi = ui
            onDispose { if (feed.telemUi === ui) feed.telemUi = null }
        }
        LaunchedEffect(feed, ui.editorOpen) {
            feed.telemPaused = ui.editorOpen
        }
        LaunchedEffect(feed) {
            try {
                while (true) withFrameNanos { feed.poll() }
            } finally {
                feed.releaseAll()                   // (no faceplate on screen holds anything now)
            }
        }
    }
    val coreWide = feed.displayWidth > 240 || feed.displayHeight > 240
    val is43 = (feed.displayWidth == 480 && feed.displayHeight > 280) ||
        ((feed.fbCaps?.getOrNull(1) ?: 0) >= 360) ||
        (feed.frames == 0 && feed.displayWidth == 240 && feed.displayHeight == 240)
    LaunchedEffect(feed.supportsFb1, coreWide, is43) {
        if (feed.supportsFb1 && !coreWide) {
            val w = (feed.fbCaps?.getOrNull(0) ?: RfmEngine.FB1_WIDE_W).coerceAtMost(RfmEngine.FB1_MAX_W)
            val h = if (is43) RfmEngine.FB1_WIDE_H else (feed.fbCaps?.getOrNull(1)?.coerceAtMost(272) ?: 272)
            feed.fbResize(w, h)
        }
    }
    LaunchedEffect(feed, feed.lights.booted, poll) {
        if (poll && feed.lights.booted) {
            if (ui.firmwareEngineCount == null) {
                feed.sysexToFirmware(PresetCatalog.buildOp83LibraryQueryFrame())
            }
            if (!ui.trackConfigSynced) {
                feed.sysexToFirmware(WorkstationSysEx.queryTrackConfig())
            }
        }
    }
    CompositionLocalProvider(LocalFaceplateUi provides ui) {
    BoxWithConstraints(modifier.fillMaxSize().background(theme.body.color)) {
        val w = maxWidth.value
        val h = maxHeight.value
        val k = kind ?: FaceplateLayout.Kind.pick(w, h)
        val isTablet = k == FaceplateLayout.Kind.PAD_LANDSCAPE || k == FaceplateLayout.Kind.PAD_PORTRAIT
        LaunchedEffect(prefs, isTablet) {
            KeybedSettingsStore.ensureLoaded(prefs, isTablet = isTablet)
        }
        if (skin != null) SkinBackground(skin, theme.body.color, wide = w > h)
        // the background: sideways swipes change the view (controls on top take their own touches)
        Box(Modifier.fillMaxSize().swipe { ui.move(it) })
        val openModSlotAction: (Int) -> Unit = { slotIdx ->
            if (onOpenModSlot != null) {
                ui.focusedModSlot = slotIdx.coerceIn(0, WorkstationSysEx.SMAT_SLOT_COUNT - 1)
                onOpenModSlot(ui.focusedModSlot)
            } else {
                ui.openModSlot(slotIdx, feed)
            }
        }
        val openPresetBrowserAction: () -> Unit = {
            if (onOpenPresetBrowser != null) {
                onOpenPresetBrowser()
            } else {
                ui.presetBrowserPackExpanded = false
                ui.presetBrowserOpen = true
            }
        }
        Crossfade(ui.page, animationSpec = tween(250), label = "page") { page ->
            when (page) {
                FaceplateUi.Page.FULL -> FullView(feed, ui, theme, chip, chipText, k, w, h, chrome, onWord, openSheet, openSoundLab, openModSlotAction, openPresetBrowserAction)
                FaceplateUi.Page.CONTROLS -> ControlsView(feed, ui, theme, chip, chipText, w, h, chrome, onWord, openSheet, openModSlotAction)
            }
        }
        if (ui.presetBrowserOpen) {
            val resolvedCatalog = remember(presetCatalog, ctx) {
                presetCatalog ?: AppModel.peek()?.presetCatalog ?: PresetCatalog.android(ctx)
            }
            val resolvedInstaller = remember(dataPackInstaller, resolvedCatalog, ctx) {
                dataPackInstaller ?: AppModel.peek()?.dataPackInstaller ?: BundledDataPackInstaller.android(ctx, resolvedCatalog)
            }
            PresetBrowserOverlay(
                theme = theme,
                feed = feed,
                ui = ui,
                catalog = resolvedCatalog,
                installer = resolvedInstaller,
                onDismiss = {
                    ui.presetBrowserOpen = false
                    ui.presetBrowserPackExpanded = false
                },
            )
        }
    }
    }
}

/** a sideways swipe (unconsumed touches only): -1 (to the right: the previous) or +1 */
fun Modifier.swipe(go: (Int) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        var dx = 0f
        var dy = 0f
        while (true) {
            val ev = awaitPointerEvent()
            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (c.isConsumed) return@awaitEachGesture
            dx = (c.position.x - down.position.x) / density
            dy = (c.position.y - down.position.y) / density
            if (!c.pressed) break
        }
        if (abs(dx) > 60 && abs(dx) > abs(dy) * 1.3f) go(if (dx < 0) 1 else -1)
    }
}

// ---------------------------------------------------------------- status row, grabber, page dots

@Composable
private fun StatusRow(theme: Theme, chip: PanelChip, chipText: () -> String, spec: FaceplateLayout.Status, m: FaceplateLayout.Mapper,
                      word: String, feed: PanelFeed, ui: FaceplateUi?, onWord: (() -> Unit)?, openSheet: () -> Unit) {
    val y = m.y(spec.y)
    val h = m.len(32f)
    val s = m.s
    val rw = (m.ref.w - 2 * spec.margin) * m.sx
    val x = m.ox + m.ref.w * m.sx / 2 - rw / 2
    Box(Modifier.place(PRect(x, y, rw, h))) {
        Grabber(theme, spec.grabberWidth * s, spec.barWidth * s, 44f, openSheet, Modifier.align(Alignment.Center))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Chip(theme, chip, chipText, spec.chipHeight * s, spec.chipPad * s, spec.chipFont * s)
            Spacer(Modifier.width((6f * s).dp))
            VuHealthPill(theme, feed, spec.chipHeight * s, spec.chipFont * s, compact = rw < 500f)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(((spec.barWidth + 12f) * s).dp))
            Spacer(Modifier.weight(1f))
            PrecisionPill(theme, feed, spec.chipHeight * s, spec.chipFont * s, ui)
            Spacer(Modifier.width((6f * s).dp))
            BasicText(
                word,
                Modifier.height(44.dp).wrapContentSize(Alignment.CenterEnd).testTag("word")
                    .then(if (onWord != null) Modifier.clickable(remember { MutableInteractionSource() }, null) { onWord() } else Modifier),
                style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(spec.wordFont * s),
                                  letterSpacing = dsp(spec.wordFont * s * spec.wordTracking), color = theme.label.color),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = dsp(spec.wordFont * s * 0.6f), maxFontSize = dsp(spec.wordFont * s)),
            )
        }
    }
}

@Composable
private fun VuHealthPill(theme: Theme, feed: PanelFeed, height: Float, font: Float, compact: Boolean) {
    val t = feed.telemetry
    val barW = if (compact) 26f else 42f
    val padH = if (compact) 6f else 8f
    val segs = if (compact) 8 else 10
    val cpu = max(t.cpuPct, t.coreLoadPct).coerceIn(0, 100)
    val ram = t.ramPct.coerceIn(0, 100)
    val cpuNorm = cpu / 100f
    val ramNorm = ram / 100f
    val underruns = t.underruns
    val dotColor = when {
        underruns > 0 -> Palette.recGlyph
        cpu >= 75 -> Palette.orange
        cpu > 0 || t.vuL > 0.01f || t.vuR > 0.01f -> Palette.linkedDot
        else -> theme.label.color.copy(alpha = 0.35f)
    }
    val offSegColor = theme.label.color.copy(alpha = 0.16f)
    Row(
        Modifier
            .height(height.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.16f))
            .border(1.dp, theme.label.color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .clickable(remember { MutableInteractionSource() }, null) {
                val urText = if (underruns > 0) " · $underruns underruns" else ""
                val ramText = if (ram > 0) " · RAM $ram%" else ""
                feed.toast.show("CPU $cpu%$ramText$urText · Knobs: ${feed.touchMode.label}", ToastCenter.Tone.NEUTRAL, 2.2)
            }
            .padding(horizontal = padH.dp)
            .testTag("vu-meter")
            .semantics { contentDescription = "CPU $cpu percent RAM $ram percent and stereo audio VU meter" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(dotColor))
        // Compact vertical L/R stereo audio level bars clearly separated from the horizontal CPU/RAM bars
        Canvas(Modifier.width(7.dp).height((height * 0.56f).dp)) {
            val l = t.vuL.coerceIn(0f, 1f)
            val r = t.vuR.coerceIn(0f, 1f)
            val gapX = 1.4f * density
            val colW = max(1f, (this.size.width - gapX) / 2f)
            val hFull = this.size.height
            val cr = CornerRadius(1f * density)
            for (ch in 0..1) {
                val lvl = if (ch == 0) l else r
                val xOff = ch * (colW + gapX)
                drawRoundRect(offSegColor, Offset(xOff, 0f), Size(colW, hFull), cr)
                if (lvl > 0.01f) {
                    val barH = max(1.5f * density, hFull * lvl)
                    val col = if (lvl >= 0.96f) Palette.recGlyph else if (lvl >= 0.72f) Palette.orange else Color(0xFF42D6FF)
                    drawRoundRect(col, Offset(xOff, hFull - barH), Size(colW, barH), cr)
                }
            }
        }
        // Horizontal proportional CPU (top row) and RAM (bottom row) resource meters
        Canvas(Modifier.width(barW.dp).height((height * 0.54f).dp)) {
            val gapX = 1.2f * density
            val gapY = 1.6f * density
            val segW = max(1f, (this.size.width - gapX * (segs - 1)) / segs)
            val segH = max(1f, (this.size.height - gapY) / 2f)
            val cr = CornerRadius(1f * density)
            for (row in 0..1) {
                val level = if (row == 0) cpuNorm else ramNorm
                val yOff = row * (segH + gapY)
                for (i in 0 until segs) {
                    val lit = level > (i.toFloat() / segs)
                    val c = if (!lit) {
                        offSegColor
                    } else if (i.toFloat() / segs >= 0.80f) {
                        Palette.recGlyph
                    } else if (i.toFloat() / segs >= 0.60f) {
                        Palette.orange
                    } else {
                        Palette.linkedDot
                    }
                    drawRoundRect(c, Offset(i * (segW + gapX), yOff), Size(segW, segH), cr)
                }
            }
        }
        if (!compact) {
            BasicText(
                if (underruns > 0) "$cpu%! · R$ram%" else "C$cpu% R$ram%",
                style = TextStyle(
                    fontFamily = RfmFonts.mono,
                    fontSize = dsp(font * 0.74f),
                    color = if (underruns > 0) Palette.recGlyph else theme.label.color.copy(alpha = 0.88f),
                ),
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PrecisionPill(theme: Theme, feed: PanelFeed, height: Float, font: Float, ui: FaceplateUi? = null) {
    val eff = feed.effectivePrecision
    val stepLockActive = ui?.knobStepLock == true || eff == KnobPrecision.STEP_ONE
    val active = eff != KnobPrecision.NORMAL || stepLockActive
    val bg = if (active) Palette.sheetAccent else Color.Black.copy(alpha = 0.16f)
    val fg = if (active) Palette.sheetBackground else theme.label.color
    val border = if (active) Palette.sheetAccent else theme.label.color.copy(alpha = 0.16f)
    val shownBadge = if (ui?.knobStepLock == true && eff == KnobPrecision.NORMAL) KnobPrecision.STEP_ONE.badge else eff.badge
    val shownLabel = if (ui?.knobStepLock == true && eff == KnobPrecision.NORMAL) KnobPrecision.STEP_ONE.label else eff.label
    Box(
        Modifier
            .height(height.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    val next = feed.knobPrecision.next()
                    feed.knobPrecision = next
                    if (next == KnobPrecision.NORMAL && ui?.knobStepLock == true) {
                        ui.knobStepLock = false
                    }
                    feed.toast.show("Knob precision: ${next.label}", ToastCenter.Tone.NEUTRAL, 1.8)
                },
                onLongClick = {
                    val next = if (feed.knobPrecision == KnobPrecision.SUPER_FINE) KnobPrecision.NORMAL else KnobPrecision.SUPER_FINE
                    feed.knobPrecision = next
                    feed.toast.show("Knob precision: ${next.label}", ToastCenter.Tone.NEUTRAL, 1.8)
                },
            )
            .padding(horizontal = 8.dp)
            .testTag("precision-pill")
            .semantics { contentDescription = "Knob precision $shownLabel"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            shownBadge,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontSize = dsp(font * 0.80f),
                letterSpacing = dsp(font * 0.06f),
                color = fg,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun Chip(theme: Theme, chip: PanelChip, chipText: () -> String, height: Float, pad: Float, font: Float) {
    val dot = when (chip) {
        PanelChip.NATIVE_MC, PanelChip.LINKED -> Palette.linkedDot
        PanelChip.WASM, PanelChip.IN_USE -> Palette.sheetAccent
        else -> theme.label.color
    }
    Row(Modifier.height(height.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.14f))
            .padding(horizontal = pad.dp).testTag("chip"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot.copy(alpha = if (chip == PanelChip.SEARCHING) 0.5f else 1f)))
        BasicText(chipText(), style = TextStyle(fontFamily = RfmFonts.ui, fontWeight = FontWeight.SemiBold,
                                               fontSize = dsp(font), color = theme.label.color), maxLines = 1)
    }
}

/** the pull-down handle: a tap or a swipe down opens the sheet (88 x 44 hit area at least) */
@Composable
fun Grabber(theme: Theme, width: Float, bar: Float, height: Float, open: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(max(width, 88f).dp, max(height, 44f).dp).testTag("grabber")
            .semantics { contentDescription = "Open controls, or swipe down"; role = Role.Button }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var dy = 0f
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        dy = (c.position.y - down.position.y) / density
                        if (abs(c.position.x - down.position.x) / density > 8 || abs(dy) > 8) moved = true
                        if (!c.pressed) break
                    }
                    if (!moved || dy > 20) open()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(bar.dp, 5.dp).clip(RoundedCornerShape(50)).background(theme.label.color.copy(alpha = 0.55f)))
    }
}

@Composable
private fun ViewSwitcherPill(theme: Theme, ui: FaceplateUi, scale: Float, modifier: Modifier = Modifier) {
    val pad = max(1.5f, 2f * scale)
    val fontSize = max(7.5f, 9.5f * scale)
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.22f))
            .border(1.dp, theme.label.color.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(pad.dp)
            .testTag("view-switcher"),
        horizontalArrangement = Arrangement.spacedBy(max(1.5f, 2f * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((title, targetPage) in listOf("WS" to FaceplateUi.Page.FULL, "CTRL" to FaceplateUi.Page.CONTROLS)) {
            val active = ui.page == targetPage
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(if (active) theme.key.color else Color.Transparent)
                    .clickable(remember { MutableInteractionSource() }, null) { ui.page = targetPage }
                    .testTag("view-${targetPage.raw}")
                    .semantics {
                        contentDescription = "${targetPage.title} view"
                        role = Role.Tab
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    title,
                    Modifier.padding(horizontal = 3.dp),
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(fontSize),
                        letterSpacing = dsp(fontSize * 0.06f),
                        color = if (active) theme.keyText.color else theme.label.color.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f), maxFontSize = dsp(fontSize)),
                )
            }
        }
    }
}

@Composable
private fun SurfaceSwitcherPill(
    theme: Theme,
    mode: HostKeybedMode,
    scale: Float,
    enabled: Boolean = true,
    onSelect: (HostKeybedMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pad = max(1.5f, 2f * scale)
    val fontSize = max(7.0f, 9.0f * scale)
    val items = listOf(
        "KEYS" to HostKeybedMode.COMPACT_TEST,
        "2ROW" to HostKeybedMode.DUAL_ROW_8OCT,
        "PADS" to HostKeybedMode.PERF_PADS_4X4,
        "SKIFF" to HostKeybedMode.STEP_STRIP_16,
        "XYZ" to HostKeybedMode.XYZ_3D,
    )
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.42f)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.22f))
            .border(1.dp, theme.label.color.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(pad.dp)
            .testTag("surface-switcher"),
        horizontalArrangement = Arrangement.spacedBy(max(1.5f, 2f * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((title, targetMode) in items) {
            val active = mode == targetMode
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(if (active && enabled) theme.key.color else Color.Transparent)
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(targetMode) }
                    .testTag("surface-${targetMode.raw}")
                    .semantics {
                        contentDescription = "${targetMode.label} surface"
                        role = Role.Tab
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    title,
                    Modifier.padding(horizontal = 1.dp),
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontSize = dsp(fontSize),
                        letterSpacing = dsp(fontSize * 0.04f),
                        color = if (active && enabled) theme.led.color else theme.label.color.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize)),
                )
            }
        }
    }
}

/**
 * Always-visible toggle that hides the touch keybed + Pitch/Mod wheels (expanding the upper UI and ribbon strip).
 * Remains disabled unless a connected, functional external MIDI keyboard is currently recognized.
 */
@Composable
private fun KeybedHideTogglePill(
    theme: Theme,
    ui: FaceplateUi,
    feed: PanelFeed,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val midiReady = ui.externalMidiKeyboardConnected
    val hidden = midiReady && ui.hideKeysAndWheels
    val pad = max(2.0f, 3.0f * scale)
    val fontSize = max(7.0f, 9.0f * scale)
    val dotColor = when {
        hidden -> theme.led.color
        midiReady -> Palette.linkedDot
        else -> theme.label.color.copy(alpha = 0.35f)
    }
    val label = if (hidden) "SHOW KB" else "HIDE KB"
    val spoken = when {
        !midiReady -> "Hide keys and wheels, unavailable until a functional MIDI keyboard is connected"
        hidden -> "Show on-screen keys and pitch mod wheels"
        else -> "Hide on-screen keys and pitch mod wheels"
    }
    Row(
        modifier
            .alpha(if (midiReady) 1f else 0.44f)
            .clip(RoundedCornerShape(50))
            .background(if (hidden) theme.key.color else Color.Black.copy(alpha = 0.24f))
            .border(
                1.dp,
                when {
                    hidden -> theme.led.color.copy(alpha = 0.60f)
                    midiReady -> Palette.linkedDot.copy(alpha = 0.48f)
                    else -> theme.label.color.copy(alpha = 0.16f)
                },
                RoundedCornerShape(50),
            )
            .clickable(
                enabled = midiReady,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                val next = !ui.hideKeysAndWheels
                ui.hideKeysAndWheels = next
                feed.toast.show(
                    if (next) {
                        "External MIDI active · Keys & wheels hidden (Ribbon expanded)"
                    } else {
                        "On-screen keys & pitch/mod wheels restored"
                    },
                    ToastCenter.Tone.NEUTRAL,
                    2.2,
                )
            }
            .padding(horizontal = max(5f, 7f * scale).dp, vertical = pad.dp)
            .testTag("keybed-hide-toggle")
            .semantics {
                contentDescription = spoken
                role = Role.Switch
            },
        horizontalArrangement = Arrangement.spacedBy(max(3.5f, 4.5f * scale).dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(max(5f, 6f * scale).dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        BasicText(
            label,
            style = TextStyle(
                fontFamily = RfmFonts.hardware,
                fontWeight = FontWeight.Bold,
                fontSize = dsp(fontSize),
                letterSpacing = dsp(fontSize * 0.04f),
                color = if (hidden) theme.led.color else theme.label.color.copy(alpha = if (midiReady) 0.92f else 0.72f),
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = dsp(5.5f), maxFontSize = dsp(fontSize)),
        )
    }
}

// ---------------------------------------------------------------- Workstation Desktop (Full)

/**
 * Resolves the Workstation LCD source aspect ratio. Defaults to `480x360` (4:3) when no firmware is loaded,
 * frame dimensions have not arrived yet (`<= 0`, `frames == 0` on the uninitialized 240x240 buffer), or an
 * empty `320x320` shell is reported; switches only if a loaded core explicitly reports another ratio.
 */
internal fun resolveWorkstationSourceDims(displayWidth: Int, displayHeight: Int, frames: Int): Pair<Int, Int> {
    if (displayWidth <= 0 || displayHeight <= 0) return 480 to 360
    if (displayWidth == 320 && displayHeight == 320) return 480 to 360
    if (frames == 0 && displayWidth == 240 && displayHeight == 240) return 480 to 360
    return displayWidth to displayHeight
}

internal fun resolveWorkstationSourceDims(feed: PanelFeed): Pair<Int, Int> =
    resolveWorkstationSourceDims(feed.displayWidth, feed.displayHeight, feed.frames)

@Composable
private fun FullView(feed: PanelFeed, ui: FaceplateUi, theme: Theme, chip: PanelChip, chipText: () -> String,
                     kind: FaceplateLayout.Kind, w: Float, h: Float, chrome: Boolean, onWord: (() -> Unit)?,
                     openSheet: () -> Unit, openSoundLab: (() -> Unit)? = null,
                     onOpenModSlot: (Int) -> Unit = { slotIdx -> ui.openModSlot(slotIdx, feed) },
                     onOpenPresetBrowser: () -> Unit = { ui.presetBrowserPackExpanded = false; ui.presetBrowserOpen = true }) {
    val animatedScale by animateFloatAsState(DisplayScalePrefs.sanitize(ui.displayScale), tween(160), label = "displayScale")
    val keysAndWheelsHidden = ui.effectiveHideKeysAndWheels
    val (srcW, srcH) = resolveWorkstationSourceDims(feed)
    val L = FaceplateLayout.workstation(
        k = kind,
        displayScale = animatedScale,
        srcW = srcW,
        srcH = srcH,
        hideKeysAndWheels = keysAndWheelsHidden,
    )
    val m = FaceplateLayout.Mapper(kind.ref, PSize(w, h))
    val s = m.s
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE) }
    Box(Modifier.fillMaxSize()) {
        if (chrome && L.status != null) {
            StatusRow(theme, chip, chipText, L.status, m, ui.word, feed, ui, onWord, openSheet)
        } else if (chrome && L.grabber != null) {
            val gr = L.grabber
            Grabber(theme, gr.w * s, 40 * s, gr.h * s, openSheet,
                    Modifier.centredAt(w / 2, max(22f, m.y(gr.midY)), max(gr.w * s, 88f), max(gr.h * s, 44f)))
        }
        L.bankStepPrev?.let { prevRect ->
            WorkstationBankStepButton(-1, theme, feed, s, Modifier.place(m.rect(prevRect)))
        }
        WorkstationBankPill(theme, ui, s, Modifier.place(m.rect(L.bankSwitch)), feed = feed)
        L.bankStepNext?.let { nextRect ->
            WorkstationBankStepButton(1, theme, feed, s, Modifier.place(m.rect(nextRect)))
        }
        WorkstationQuickNavBar(
            theme = theme,
            feed = feed,
            ui = ui,
            scale = s,
            modifier = Modifier.place(m.rect(L.quickNav)),
            onOpenPresetBrowser = onOpenPresetBrowser,
        )
        L.utilityDeck?.let { utilRect ->
            WorkstationUtilityGrid(
                theme = theme,
                feed = feed,
                ui = ui,
                bounds = utilRect,
                scale = s,
                modifier = Modifier.place(m.rect(utilRect)),
                onOpenSoundLab = { if (openSoundLab != null) openSoundLab() else ui.soundLabOpen = true },
            )
        }
        WorkstationNavKnobDeck(L.navKnobs, L.navKnobSize, m, theme, feed, ui)
        WorkstationParamDeck(L.paramKnobs, L.paramKnobSize, m, theme, feed, ui)
        if (ui.knobBank == FaceplateUi.KnobBank.PANEL) {
            WorkstationParamModBadges(L.paramKnobs, L.paramKnobSize, m, theme, ui, onOpenModSlot)
        }
        WorkstationEngineSwitcher(theme, feed, ui, s, Modifier.place(m.rect(L.engineSwitcher)))
        ViewSwitcherPill(theme, ui, s, Modifier.place(m.rect(L.viewSwitcher)))
        KeybedHideTogglePill(theme, ui, feed, s, Modifier.place(m.rect(L.keybedToggle)))
        SurfaceSwitcherPill(
            theme = theme,
            mode = KeybedSettingsStore.mode,
            scale = s,
            enabled = !keysAndWheelsHidden,
            onSelect = { KeybedSettingsStore.selectMode(prefs, it) },
            modifier = Modifier.place(m.rect(L.surfaceSwitcher)),
        )
        WorkstationPartStrip(L.partButtons, m, theme, feed, ui)
        WorkstationPerformanceStrip(L.perfButtons, m, theme, feed, ui)
        val dr = m.rect(L.display)
        ProtectedDisplay(feed, theme, dr.w, ui, Modifier.place(dr), height = dr.h, tone = ui.displayTone)
        WorkstationOledFlankRails(L.leftBayRail, L.rightBayRail, m, theme, feed, ui)
        WorkstationConsoleStrip(L.consoleButtons, m, theme, feed, ui = ui, onOpenPresetBrowser = onOpenPresetBrowser)
        val o = L.octWell
        OctWell(theme, feed, o.width * m.sx, o.height * m.sy, o.pad * s, o.gap * s, o.radius * s, o.buttonRadius * s,
                o.font * s, Modifier.place(m.rect(o.x, o.y, o.width, o.height)))
        if (L.hasWheelsAndKeybed && !keysAndWheelsHidden) {
            WorkstationWheelBay(theme, m.rect(L.wheels), s, feed, ui = ui)
        }
        val surfaceMode = KeybedSettingsStore.mode
        val alwaysShowRibbon = KeybedSettingsStore.alwaysShowRibbon
        if (FaceplateLayout.shouldShowRibbonStrip(surfaceMode, alwaysShowRibbon, keysAndWheelsHidden)) {
            WorkstationRibbonStrip(
                theme = theme,
                feed = feed,
                scale = s,
                keybedTheme = KeybedThemeStore.current,
                ui = ui,
                modifier = Modifier.place(m.rect(L.ribbonStrip)),
            )
        }
        if (L.hasWheelsAndKeybed && !keysAndWheelsHidden) {
            val kr = m.rect(FaceplateLayout.effectiveKeybedRect(L, surfaceMode, alwaysShowRibbon))
            if (surfaceMode == HostKeybedMode.XYZ_3D) {
                Xyz3dPadView(
                    theme = theme,
                    feed = feed,
                    ui = ui,
                    w = kr.w,
                    h = kr.h,
                    keybedTheme = KeybedThemeStore.current,
                    modifier = Modifier.place(kr),
                )
            } else {
                WorkstationBottomSurface(
                    theme = theme,
                    feed = feed,
                    ui = ui,
                    w = kr.w,
                    h = kr.h,
                    mode = surfaceMode,
                    visibleNaturalsPerRow = KeybedSettingsStore.visibleNaturalsPerRow,
                    onZoomChange = { KeybedSettingsStore.setZoom(prefs, it) },
                    keybedTheme = KeybedThemeStore.current,
                    modifier = Modifier.place(kr),
                )
            }
        }
        if (ui.enginePickerOpen) {
            WorkstationEnginePickerOverlay(theme, feed, ui) { ui.enginePickerOpen = false }
        }
    }
}

// ---------------------------------------------------------------- Controls (Phone Workstation Stack)

@Composable
private fun ControlsView(feed: PanelFeed, ui: FaceplateUi, theme: Theme, chip: PanelChip, chipText: () -> String, w: Float, h: Float,
                         chrome: Boolean, onWord: (() -> Unit)?, openSheet: () -> Unit,
                         onOpenModSlot: (Int) -> Unit = { slotIdx -> ui.openModSlot(slotIdx, feed) }) {
    val landscape = w > h
    val expanded = ui.expandedDisplay
    val is43 = (feed.displayWidth == 480 && feed.displayHeight > 280) ||
        ((feed.fbCaps?.getOrNull(1) ?: 0) >= 360) ||
        (feed.frames == 0 && feed.displayWidth == 240 && feed.displayHeight == 240)
    val L = FaceplateLayout.controls(landscape, expanded = expanded, aspect43 = is43)
    val m = FaceplateLayout.Mapper(L.ref, PSize(w, h), uniform = w > 600)
    val s = m.s
    val animatedScale by animateFloatAsState(DisplayScalePrefs.sanitize(ui.displayScale), tween(160), label = "ctrlScale")
    fun cycleSet(dir: Int) {
        val modes = listOf(0, 1, 2) // 0=MAIN, 1=KN, 2=MACROS
        val cur = if (ui.knobBank == FaceplateUi.KnobBank.MACROS) 2 else if (ui.knobSet == FaceplateUi.KnobSet.MAIN) 0 else 1
        val next = modes[(cur + dir + modes.size) % modes.size]
        when (next) {
            0 -> { ui.knobBank = FaceplateUi.KnobBank.PANEL; ui.knobSet = FaceplateUi.KnobSet.MAIN }
            1 -> { ui.knobBank = FaceplateUi.KnobBank.PANEL; ui.knobSet = FaceplateUi.KnobSet.KN }
            else -> ui.knobBank = FaceplateUi.KnobBank.MACROS
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (chrome && L.status != null) {
            StatusRow(theme, chip, chipText, L.status, m, ui.word, feed, ui, onWord, openSheet)
        } else if (chrome && L.grabber != null) {
            val gr = L.grabber
            Grabber(theme, gr.w * s, 40 * s, gr.h * s, openSheet,
                    Modifier.centredAt(w / 2, max(22f, m.y(gr.midY)), max(gr.w * s, 88f), max(gr.h * s, 44f)))
        }
        val boxBay = if (!expanded && !is43) {
            val ds = L.displaySize * s
            PRect(m.x(L.displayX) + L.displaySize * m.sx / 2 - ds / 2, m.y(L.displayY), ds, ds)
        } else {
            PRect(m.x(L.displayX), m.y(L.displayY), L.displayWidth * m.sx, L.displayHeight * m.sy)
        }
        val scaleFactor = (animatedScale / DisplayScalePrefs.DEFAULT).coerceIn(0.68f, 1.0f)
        val dr = PRect(
            boxBay.x + boxBay.w * (1f - scaleFactor) / 2f,
            boxBay.y + boxBay.h * (1f - scaleFactor) / 2f,
            boxBay.w * scaleFactor,
            boxBay.h * scaleFactor,
        )
        ProtectedDisplay(feed, theme, dr.w, ui, Modifier.place(dr), height = dr.h, tone = ui.displayTone)
        // the deck's background: a sideways swipe here changes the deck
        Box(Modifier.place(m.rect(L.deck)).swipe { d -> ui.deck = if (d > 0) FaceplateUi.Deck.KEYS else FaceplateUi.Deck.BUTTONS })
        // the knob row (its gaps swipe the set too)
        Box(Modifier.place(m.rect(L.knobRow)).swipe { d -> cycleSet(d) })
        val size = L.knob * s
        val cell = FaceplateLayout.knobCell(size)
        val rw = L.knobRow.w * m.sx
        val gap = (rw - 4 * cell.w) / 3
        val setKey = if (ui.knobBank == FaceplateUi.KnobBank.MACROS) "macros" else ui.knobSet.raw
        Crossfade(setKey, animationSpec = tween(200), label = "knobs") { key ->
            Box(Modifier.fillMaxSize()) {
                if (key == "macros") {
                    val mSize = (L.knob * 0.78f) * s
                    val mCell = FaceplateLayout.knobCell(mSize)
                    val mGap = (rw - 4 * mCell.w) / 3
                    WORKSTATION_MACROS.subList(0, 4).forEachIndexed { i, spec ->
                        MacroKnobView(spec, mSize, theme, feed, ui,
                            modifier = Modifier.centredAt(m.x(L.knobRow.x) + i * (mCell.w + mGap) + mCell.w / 2,
                                m.y(L.knobRow.y) + mCell.h / 2, mCell.w, mCell.h))
                    }
                } else {
                    val isKn = key == FaceplateUi.KnobSet.KN.raw
                    val knobs = if (key == FaceplateUi.KnobSet.MAIN.raw) PanelKnob.MAIN else PanelKnob.KN
                    val v090 = ui.v090State
                    val joinActive = isKn && v090.takeover == 1
                    knobs.forEachIndexed { i, k ->
                        val telem = if (isKn) ui.slotTelem.getOrNull(i) else null
                        val liveLabel = telem?.label?.takeIf { it.isNotBlank() }
                        val liveNorm = if (liveLabel != null && telem.normVal in 0..127) telem.normVal else null
                        val cx = m.x(L.knobRow.x) + i * (cell.w + gap) + cell.w / 2
                        val cy = m.y(L.knobRow.y) + cell.h / 2
                        KnobView(k, size, theme, feed, onSwipe = { d -> cycleSet(d) },
                                 labelOverride = liveLabel, syncedNormVal = liveNorm,
                                 modDelta = if (isKn) v090.modDelta.getOrElse(i) { 0 } else 0,
                                 joinDir = if (isKn) v090.joinDir.getOrElse(i) { 0 } else 0,
                                 joinActive = joinActive,
                                 stepLock = ui.knobStepLock || feed.effectivePrecision == KnobPrecision.STEP_ONE,
                                 modifier = Modifier.centredAt(cx, cy, cell.w, cell.h))
                        if (isKn) {
                            val badges = ui.modBadgesForKnob(i)
                            if (badges.isNotEmpty()) {
                                val lf = FaceplateLayout.knobLabelHeight(size)
                                ParamKnobModBadgeColumn(
                                    knobIndex = i,
                                    badges = badges,
                                    knobSize = size,
                                    theme = theme,
                                    onOpenModSlot = onOpenModSlot,
                                    modifier = Modifier.centredAt(
                                        cx + size * 0.44f,
                                        cy - cell.h / 2f + lf + 3f + size * 0.34f,
                                        22f,
                                        26f,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        SetSwitch(theme, ui, s, Modifier.place(m.rect(L.setSwitch)))
        DeckSwitch(theme, ui, s, Modifier.place(m.rect(L.deckSwitch)))
        Crossfade(ui.deck, animationSpec = tween(200), label = "deck") { deck ->
            Box(Modifier.fillMaxSize()) {
                if (deck == FaceplateUi.Deck.BUTTONS) {
                    val b = L.buttons
                    val totalW = 6 * b.bw * m.sx + 5 * b.gap * s + 20
                    val totalH = 2 * b.bh * m.sy + b.gap * s + 20
                    val bx = m.x(b.x)
                    val by = m.y(b.y)
                    val gapPx = max(4f, b.gap * s * 0.7f)
                    val cols = 7
                    val bw = (totalW - 16f - (cols - 1) * gapPx) / cols
                    val bh = (totalH - 16f - gapPx) / 2f
                    val gridTargets = listOf(
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.EDIT),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.ENV),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.LFO),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.FX),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.ARP),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.SEQ),
                        FaceplateLayout.ConsoleTarget.Action(FaceplateLayout.ConsoleAction.HELP),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.SEL),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.SAVE),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.GLO),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.HOME),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.PLAY),
                        FaceplateLayout.ConsoleTarget.Label(PanelLabel.REC),
                        FaceplateLayout.ConsoleTarget.Action(FaceplateLayout.ConsoleAction.PANIC),
                    )
                    val radius = Math.round(bh * 0.24f).toFloat()
                    val font = max(9f, Math.round(bh * 0.24f).toFloat())
                    Box(Modifier.place(PRect(bx, by, totalW, totalH))) {
                        gridTargets.forEachIndexed { idx, target ->
                            val c = idx % cols
                            val r = idx / cols
                            val px = 8f + c * (bw + gapPx)
                            val py = 8f + r * (bh + gapPx)
                            when (target) {
                                is FaceplateLayout.ConsoleTarget.Label ->
                                    PanelButton(target.label, theme, feed, bw, bh, radius, font, modifier = Modifier.offset(px.dp, py.dp))
                                is FaceplateLayout.ConsoleTarget.Action ->
                                    WorkstationActionButton(target.action, theme, feed, bw, bh, radius, font, modifier = Modifier.offset(px.dp, py.dp))
                            }
                        }
                    }
                    val o = L.oct
                    OctWell(theme, feed, o.width * m.sx, o.height * m.sy, o.pad * s, o.gap * s, o.radius * s, o.buttonRadius * s,
                            o.font * s, Modifier.place(m.rect(o.x, o.y, o.width, o.height)))
                } else {
                    val kr = m.rect(L.keybed)
                    KeybedView(theme, feed, kr.w, kr.h, KeybedGeometry.Layout.Scroll(L.keyWidth * m.sx), ui.stepNumbers,
                               ui.deckOffset, { ui.deckOffset = it }, Modifier.place(kr))
                }
            }
        }
        if (chrome) {
            val switcherCx = if (landscape) m.x(L.displayX) + (L.displayWidth * m.sx) / 2f else w / 2f
            val switcherCy = minOf(h - 16f * m.sy, h - 14f)
            ViewSwitcherPill(
                theme = theme,
                ui = ui,
                scale = s,
                modifier = Modifier.centredAt(switcherCx, switcherCy, 128f * s, 26f * s),
            )
        }
        if (ui.modGridOpen) {
            ModMatrixOverlay(
                theme = theme,
                feed = feed,
                ui = ui,
                onDismiss = { ui.modGridOpen = false },
            )
        }
    }
}

/** Renders up to 2 compact clickable SMAT 40 modulation badges (`L1`, `E2`, etc.) beside each `PARAM 8` knob collar. */
@Composable
private fun WorkstationParamModBadges(
    rects: List<PRect>,
    knobSize: Float,
    m: FaceplateLayout.Mapper,
    theme: Theme,
    ui: FaceplateUi,
    onOpenModSlot: (Int) -> Unit,
) {
    val scaledSize = knobSize * m.s
    val cell = FaceplateLayout.knobCell(scaledSize)
    val lf = FaceplateLayout.knobLabelHeight(scaledSize)
    for (idx in 0 until WorkstationSysEx.SLOT_COUNT) {
        val raw = rects.getOrNull(idx) ?: continue
        val badges = ui.modBadgesForKnob(idx)
        if (badges.isEmpty()) continue
        val mapped = m.rect(raw)
        val badgeCx = mapped.midX + scaledSize * 0.44f
        val badgeCy = mapped.midY - cell.h / 2f + lf + 3f + scaledSize * 0.34f
        ParamKnobModBadgeColumn(
            knobIndex = idx,
            badges = badges,
            knobSize = scaledSize,
            theme = theme,
            onOpenModSlot = onOpenModSlot,
            modifier = Modifier.centredAt(badgeCx, badgeCy, max(20f, scaledSize * 0.44f), max(24f, scaledSize * 0.56f)),
        )
    }
}

@Composable
private fun ParamKnobModBadgeColumn(
    knobIndex: Int,
    badges: List<Pair<Int, String>>,
    knobSize: Float,
    theme: Theme,
    onOpenModSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cyan = Color(0xFF3EE8C8)
    val fontSize = max(6.5f, knobSize * 0.145f)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        badges.take(2).forEachIndexed { badgeIdx, (slotIdx, label) ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF0B1016).copy(alpha = 0.92f))
                    .border(1.dp, cyan.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {
                        onOpenModSlot(slotIdx)
                    }
                    .padding(horizontal = 3.5.dp, vertical = 1.dp)
                    .testTag("param-mod-badge-$knobIndex-$badgeIdx")
                    .semantics {
                        contentDescription = "Open SMAT slot ${slotIdx + 1} $label modulation assignment"
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    label,
                    style = TextStyle(
                        fontFamily = RfmFonts.hardware,
                        fontWeight = FontWeight.Bold,
                        fontSize = dsp(fontSize),
                        color = if (badgeIdx == 0) cyan else theme.led.color,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/** MAIN | KN 1-4 | MACROS */
@Composable
private fun SetSwitch(theme: Theme, ui: FaceplateUi, scale: Float, modifier: Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy((4 * scale).dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val items = listOf(
            Triple("MAIN", "main") {
                ui.knobBank = FaceplateUi.KnobBank.PANEL
                ui.knobSet = FaceplateUi.KnobSet.MAIN
            },
            Triple("KN 1–4", "kn") {
                ui.knobBank = FaceplateUi.KnobBank.PANEL
                ui.knobSet = FaceplateUi.KnobSet.KN
            },
            Triple("MACROS", "macros") {
                ui.knobBank = FaceplateUi.KnobBank.MACROS
            },
        )
        for ((t, tag, act) in items) {
            val on = when (tag) {
                "main" -> ui.knobBank == FaceplateUi.KnobBank.PANEL && ui.knobSet == FaceplateUi.KnobSet.MAIN
                "kn" -> ui.knobBank == FaceplateUi.KnobBank.PANEL && ui.knobSet == FaceplateUi.KnobSet.KN
                else -> ui.knobBank == FaceplateUi.KnobBank.MACROS
            }
            val f = 9.5f * scale
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clickable(remember { MutableInteractionSource() }, null) { act() }
                    .testTag("set-$tag"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((28 * scale).dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (on) Color.Black.copy(alpha = 0.18f) else Color.Transparent)
                        .padding(horizontal = (5 * scale).dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        t,
                        style = TextStyle(
                            fontFamily = RfmFonts.hardware,
                            fontSize = dsp(f),
                            letterSpacing = dsp(f * 0.06f),
                            color = theme.label.color,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = dsp(6f * scale), maxFontSize = dsp(f)),
                    )
                }
            }
        }
    }
}

/** BUTTONS | KEYS */
@Composable
private fun DeckSwitch(theme: Theme, ui: FaceplateUi, scale: Float, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.16f)).padding((3 * scale).dp)) {
        for ((t, d) in listOf("BUTTONS" to FaceplateUi.Deck.BUTTONS, "KEYS" to FaceplateUi.Deck.KEYS)) {
            val on = ui.deck == d
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                .background(if (on) theme.key.color else Color.Transparent)
                .clickable(remember { MutableInteractionSource() }, null) { ui.deck = d }.testTag("deck-${d.raw}"),
                contentAlignment = Alignment.Center) {
                BasicText(t, style = TextStyle(fontFamily = RfmFonts.hardware, fontSize = dsp(12 * scale),
                                               letterSpacing = dsp(12 * scale * 0.1f),
                                               color = if (on) theme.keyText.color else theme.label.color,
                                               textAlign = TextAlign.Center))
            }
        }
    }
}
