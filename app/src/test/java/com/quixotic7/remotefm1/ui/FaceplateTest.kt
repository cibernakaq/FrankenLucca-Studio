// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Tests/RFMKitTests/FaceplateTests.swift (ThemeTests, KeybedGeometryTests,
// FaceplateLayoutTests) and its button-name rules: the tokens and themes, the derivation of a custom theme, the
// keybed's geometry, the layouts, the firmware's button names, the knob's detents, the film's fold.
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.midi.MidiSettings
import com.quixotic7.remotefm1.midi.TouchMode
import com.quixotic7.remotefm1.ui.faceplate.ButtonNames
import com.quixotic7.remotefm1.ui.faceplate.DisplayGeometry
import com.quixotic7.remotefm1.ui.faceplate.DisplayTone
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePrefs
import com.quixotic7.remotefm1.ui.faceplate.DisplayTonePreset
import com.quixotic7.remotefm1.ui.faceplate.DisplayToneStore
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.FilmGeometry
import com.quixotic7.remotefm1.ui.faceplate.KeybedGeometry
import com.quixotic7.remotefm1.ui.faceplate.KnobPrecision
import com.quixotic7.remotefm1.ui.faceplate.KnobSpec
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.PanelChip
import com.quixotic7.remotefm1.ui.faceplate.PanelEngine
import com.quixotic7.remotefm1.ui.faceplate.PanelKnob
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.faceplate.ScreenProtector
import com.quixotic7.remotefm1.ui.faceplate.TelemetryFeed
import com.quixotic7.remotefm1.ui.faceplate.V090WorkstationState
import com.quixotic7.remotefm1.ui.faceplate.VitalisWavePreset
import com.quixotic7.remotefm1.ui.faceplate.VitalisWavetableMath
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.faceplate.isKnobStepLocked
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import com.quixotic7.remotefm1.ui.theme.MemPrefs
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max

class ThemeTest {
    private val tokens = ThemeTokens(File("src/main/assets/tokens.json").readText())

    @Test fun tokensLoadPresets() {
        assertEquals(
            listOf("Stellar Freak", "Leviathan Teal", "Titanium MK2",
                   "Tangerine", "Midnight", "Dark Slate", "Warm Graphite", "Nocturne Ash",
                   "Mint", "Lilac", "Cream",
                   "Studio Gray", "High Contrast Dark", "High Contrast Light"),
            tokens.presets.map { it.name },
        )
        assertEquals("Stellar Freak", tokens.defaultName)
        val byName = tokens.presets.associateBy { it.name }
        assertEquals("#17191D", byName["Stellar Freak"]!!.body.hex)
        assertEquals("#FF7028", byName["Stellar Freak"]!!.mark.hex)
        assertEquals("#1A262B", byName["Leviathan Teal"]!!.body.hex)
        assertEquals("#828A96", byName["Titanium MK2"]!!.body.hex)
        assertEquals("#EE7A3C", byName["Tangerine"]!!.body.hex)
        assertEquals("#6F6668", byName["Tangerine"]!!.ledOff.hex)
        assertEquals("#26292E", byName["Dark Slate"]!!.body.hex)
        assertEquals("#E8622A", byName["Cream"]!!.knob.hex)
        assertEquals("#D6DAE1", byName["Studio Gray"]!!.body.hex)
        assertEquals("#090B10", byName["High Contrast Dark"]!!.body.hex)
        assertEquals("#F2F4F8", byName["High Contrast Light"]!!.body.hex)
        assertEquals("#FF3B2F", tokens.fixed["indicatorLed"]?.hex)
        assertEquals("#3BD47A", tokens.fixed["linkedDot"]?.hex)
        assertEquals("#FF8A4C", tokens.sheet["accent"]?.hex)
        for (p in tokens.presets) for (r in Theme.ROLES) assertNotNull("${p.name}.$r", p[r])
    }

    @Test fun hexAndLabRoundTrip() {
        for (h in listOf("#EE7A3C", "#1E2230", "#A8DCC8", "#000000", "#FFFFFF", "#924E3A")) {
            val c = Rgb.hex(h)!!
            assertEquals(h, c.hex)
            val l = c.lab
            assertEquals(h, Rgb.fromLab(l.l, l.a, l.b).hex)
        }
        assertNull(Rgb.hex("#12345"))
        assertEquals(21.0, Rgb.hex("#FFFFFF")!!.contrast(Rgb.hex("#000000")!!), 0.01)
    }

    @Test fun derivationRules() {
        for (p in tokens.presets) {
            val d = Theme.derived(p.choice, base = p)
            val kl = p.key.lab.l
            assertEquals("${p.name} hi", kl + 8, d.hi.lab.l, 0.6)
            assertEquals("${p.name} lo", max(0.0, kl - 18), d.lo.lab.l, 0.6)
            assertEquals("${p.name} bed", kl - 6, d.bed.lab.l, 0.6)
            assertEquals("${p.name} ledOff", d.bed.lab.l + 20, d.ledOff.lab.l, 0.8)
            assertEquals(0.0, abs(d.ledOff.lab.a) + abs(d.ledOff.lab.b), 1.5)
            assertTrue(d.keyText.contrast(d.key) >= 4.5)
            assertTrue(d.label.contrast(d.body) >= 4.5)
            assertEquals(if (p.knob.lab.l < 55) Theme.NEAR_WHITE else Theme.NEAR_BLACK, d.mark)
            assertEquals(p.lcd, d.lcd)
            val hiTol = if (p.name.startsWith("High Contrast")) 7.0 else 4.0
            assertEquals("${p.name} hi vs design", p.hi.lab.l, d.hi.lab.l, hiTol)
        }
        val light = Theme.derived(Theme.Choice(Rgb.hex("#F4F1EA")!!, Rgb.hex("#E8E2D6")!!, Rgb.hex("#F0F0F0")!!,
                                               Rgb.hex("#FF0000")!!, Rgb.hex("#111111")!!))
        assertEquals(Theme.NEAR_BLACK, light.keyText)
        assertEquals(Theme.NEAR_BLACK, light.label)
        assertEquals(Theme.NEAR_BLACK, light.mark)
        assertEquals(Theme.CUSTOM_NAME, light.name)
    }

    @Test fun presetContrast() {
        val workstation = setOf("Studio Gray", "High Contrast Dark", "High Contrast Light")
        for (p in tokens.presets) {
            assertTrue("${p.name} keyText/key", p.keyText.contrast(p.key) >= 4.5)
            assertTrue("${p.name} label/body", p.label.contrast(p.body) >= 4.5)
            assertTrue("${p.name} ink/lcd", p.ink.contrast(p.lcd) >= 4.5)
            assertTrue("${p.name} mark/knob", p.mark.contrast(p.knob) >= 3.0)
            if (p.name in workstation) {
                assertTrue("${p.name} workstation label/body", p.label.contrast(p.body) >= 12.0)
                assertTrue("${p.name} workstation keyText/key", p.keyText.contrast(p.key) >= 7.0)
                assertTrue("${p.name} workstation mark/knob", p.mark.contrast(p.knob) >= 4.5)
                assertTrue("${p.name} workstation ink/lcd", p.ink.contrast(p.lcd) >= 12.0)
            }
        }
    }

    @Test fun customThemeJsonRoundTrip() {
        val t = Theme.derived(tokens.presets[1].choice, base = tokens.presets[1]).copy(led = Rgb.hex("#00FF00")!!)
        val back = Theme.fromJson(t.toJson())!!
        assertEquals(t.toJson().toString(), back.toJson().toString())
        assertEquals("#00FF00", back.led.hex)
    }
}

class KeybedGeometryTest {
    private fun check(g: KeybedGeometry, what: String) {
        val nat = g.keys.filter { it.natural }
        val sharp = g.keys.filter { !it.natural }
        assertEquals(what, 16, nat.size)
        assertEquals(what, 11, sharp.size)
        assertEquals(what, (0 until 27).toSet(), g.keys.map { it.index }.toSet())
        assertEquals(what, (0 until 16).toList(), nat.map { it.step })
        for (s in sharp) {
            val below = nat.first { it.index == s.index - 1 }
            val above = nat.first { it.index == s.index + 1 }
            assertEquals("$what: ${KeybedGeometry.keyName(s.index)} on its gap", (below.rect.maxX + above.rect.minX) / 2, s.rect.midX, 0.01f)
            assertEquals(what, below.rect.w * 0.86f, s.rect.w, 0.01f)
            assertTrue(what, s.rect.maxY < below.rect.minY)
        }
        for (i in 1 until 16) {
            assertEquals(what, g.pitch, nat[i].rect.minX - nat[i - 1].rect.minX, 0.01f)
            assertTrue(what, nat[i].rect.minX > nat[i - 1].rect.maxX)
        }
        for (n in listOf("B3", "E4", "B4", "E5")) {
            val k = (0 until 27).first { KeybedGeometry.keyName(it) == n }
            assertFalse("$what: no sharp after $n", sharp.any { it.index == k + 1 })
        }
        val row = g.layout == KeybedGeometry.Layout.Row
        for (k in g.keys) {
            if (!row && k.rect.maxX > g.stage.w) continue
            val cx = k.rect.midX + if (row) 0f else g.stage.minX + g.shift(0f)
            val cy = k.rect.midY + if (row) 0f else g.stage.minY
            assertEquals("$what: hit ${k.index}", k.index, g.keyAt(cx, cy)?.index)
        }
    }

    @Test fun rowLayouts() {
        for ((w, h) in listOf(744f to 170f, 1098f to 362f, 754f to 476f, 800f to 220f)) {
            val g = KeybedGeometry(PSize(w, h), KeybedGeometry.Layout.Row)
            check(g, "row ${w}x$h")
            val nat = g.keys.filter { it.natural }
            assertEquals(g.pad, nat.first().rect.minX, 0.01f)
            assertEquals(w - g.pad, nat.last().rect.maxX, 0.01f)
        }
        val g = KeybedGeometry(PSize(800f, 220f), KeybedGeometry.Layout.Row)
        assertEquals(11f, g.pad)
        assertEquals(6f, g.gap)
        assertEquals(49f, g.pitch)
        assertEquals(79f, g.keys.first { !it.natural }.rect.h)
        assertEquals(18f, g.radius)
    }

    @Test fun scrollLayout() {
        val g = KeybedGeometry(PSize(358f, 272f), KeybedGeometry.Layout.Scroll(40f))
        check(g, "scroll")
        assertEquals(3f, g.gap)
        assertEquals(43f, g.pitch)
        assertEquals(30f, g.stripHeight)
        assertEquals((358 - 2 * g.pad + 3) / 43, g.visible, 0.001f)
        assertEquals(16 - g.visible, g.maxOffset, 0.001f)
        assertEquals(4f, g.defaultOffset)
        val px = g.stage.minX + 20
        val py = g.stage.maxY - 10
        assertEquals(0, g.keyAt(px, py, 0f)?.index)        // F3
        assertEquals(7, g.keyAt(px, py, 4f)?.index)        // C4
        assertNull("the strip is not a key", g.keyAt(30f, g.pad + 5))
        assertEquals(9, g.stripIndex(g.stripCell(9).midX))
        assertEquals(0f, g.offsetCentering(0))
        assertEquals(g.maxOffset, g.offsetCentering(15), 0.001f)
        // (RemoteFM1IOS 391497e) let go anywhere: whole keys (no half key at the left); the right end as far as it goes
        var o = 0f
        while (o <= g.maxOffset) {
            val s = g.snap(o)
            assertTrue("$o -> $s", s == Math.round(s).toFloat() || s == g.maxOffset)
            assertTrue("$o -> $s", kotlin.math.abs(s - o) <= 0.5f + 0.001f)
            o += 0.13f
        }
        assertTrue((0 until 16).all { val c = g.offsetCentering(it); c == Math.round(c).toFloat() || c == g.maxOffset })
    }

    @Test fun slidingFingerFindsTheKeyBeside() {
        val g = KeybedGeometry(PSize(800f, 220f), KeybedGeometry.Layout.Row)
        val a = g.keys.first { it.index == 0 }
        val gx = a.rect.maxX + g.gap / 2                  // in the gap after F3
        assertNull(g.keyAt(gx, a.rect.midY))
        assertNotNull(g.keyNear(gx, a.rect.midY, slop = g.gap))
    }

    @Test fun spokenNames() {
        assertEquals("F3", KeybedGeometry.spokenName(0))
        assertEquals("C sharp 4", KeybedGeometry.spokenName(8))
        assertEquals("G5", KeybedGeometry.spokenName(26))
    }

    @Test fun yVelocityAndRootLabels() {
        val r = PRect(10f, 100f, 40f, 120f)
        // top of key = softest (36), bottom = loudest (127), clamped outside
        assertEquals(36, KeybedGeometry.velocityAtY(100f, r))
        assertEquals(36, KeybedGeometry.velocityAtY(80f, r))
        assertEquals(127, KeybedGeometry.velocityAtY(220f, r))
        assertEquals(127, KeybedGeometry.velocityAtY(260f, r))
        val mid = KeybedGeometry.velocityAtY(160f, r)
        assertTrue("midpoint velocity $mid in 80..83", mid in 80..83)

        // verify Row & Scroll velocityFor integration
        val row = KeybedGeometry(PSize(1098f, 362f), KeybedGeometry.Layout.Row)
        val c4 = row.keys.first { it.index == 7 }
        assertTrue(row.velocityFor(c4, c4.rect.midX, c4.rect.minY + 1f) < row.velocityFor(c4, c4.rect.midX, c4.rect.maxY - 1f))

        val scroll = KeybedGeometry(PSize(358f, 272f), KeybedGeometry.Layout.Scroll(40f))
        val f3 = scroll.keys.first { it.index == 0 }
        val px = scroll.stage.minX + f3.rect.midX
        assertEquals(36, scroll.velocityFor(f3, px, scroll.stage.minY + f3.rect.minY, 0f))
        assertEquals(127, scroll.velocityFor(f3, px, scroll.stage.minY + f3.rect.maxY, 0f))

        // root/octave orientation labels on F3..G5
        assertEquals("F3", KeybedGeometry.rootNoteLabel(0))
        assertEquals("C4", KeybedGeometry.rootNoteLabel(7))
        assertEquals("F4", KeybedGeometry.rootNoteLabel(12))
        assertEquals("C5", KeybedGeometry.rootNoteLabel(19))
        assertEquals("F5", KeybedGeometry.rootNoteLabel(24))
        assertNull(KeybedGeometry.rootNoteLabel(1))
        assertNull(KeybedGeometry.rootNoteLabel(2))
    }
}

class FaceplateLayoutTest {
    @Test fun pick() {
        assertEquals(FaceplateLayout.Kind.PHONE_PORTRAIT, FaceplateLayout.Kind.pick(390f, 844f))
        assertEquals(FaceplateLayout.Kind.PHONE_PORTRAIT, FaceplateLayout.Kind.pick(402f, 874f))
        assertEquals(FaceplateLayout.Kind.PHONE_LANDSCAPE, FaceplateLayout.Kind.pick(874f, 402f))
        assertEquals(FaceplateLayout.Kind.PAD_LANDSCAPE, FaceplateLayout.Kind.pick(1194f, 834f))
        assertEquals(FaceplateLayout.Kind.PAD_PORTRAIT, FaceplateLayout.Kind.pick(834f, 1194f))
        // Android: the Pixel Tablet emulator (1280 x 800 dp), and a phone emulated on it (393 x 852 dp)
        assertEquals(FaceplateLayout.Kind.PAD_LANDSCAPE, FaceplateLayout.Kind.pick(1280f, 800f))
        assertEquals(FaceplateLayout.Kind.PHONE_PORTRAIT, FaceplateLayout.Kind.pick(393f, 852f))
        assertEquals(FaceplateLayout.Kind.PHONE_LANDSCAPE, FaceplateLayout.Kind.pick(852f, 393f))
    }

    @Test fun mapping() {
        val m = FaceplateLayout.Mapper(PSize(390f, 844f), PSize(390f, 844f))
        assertEquals(PRect(16f, 530f, 358f, 272f), m.rect(16f, 530f, 358f, 272f))
        val m2 = FaceplateLayout.Mapper(PSize(390f, 844f), PSize(780f, 1688f))
        assertEquals(PRect(32f, 1060f, 716f, 544f), m2.rect(16f, 530f, 358f, 272f))
        assertEquals(2f, m2.s)
        // far from the reference aspect: uniform and centred
        val m3 = FaceplateLayout.Mapper(PSize(390f, 844f), PSize(780f, 844f))
        assertEquals(1f, m3.sx)
        assertEquals(195f, m3.ox)
    }

    @Test fun everyLayoutFitsItsReference() {
        for (exp in listOf(false, true)) {
            for (k in FaceplateLayout.Kind.entries) {
                val f = FaceplateLayout.full(k, expanded = exp)
                assertTrue("${k.name} exp=$exp keybed", f.keybed.maxX <= k.ref.w && f.keybed.maxY <= k.ref.h)
                assertTrue("${k.name} exp=$exp buttons", f.buttons.x + f.buttons.size.w <= k.ref.w + 1)
                assertTrue("${k.name} exp=$exp display", f.displayX + f.displayWidth <= k.ref.w + 1 && f.displayY + f.displayHeight <= f.keybed.minY + 1)
            }
            for (l in listOf(false, true)) {
                val c = FaceplateLayout.controls(l, expanded = exp)
                assertTrue("ctrl l=$l exp=$exp", c.deck.maxY <= c.ref.h && c.keybed.maxX <= c.ref.w)
            }
        }
    }

    @Test fun every43LayoutFitsItsReference() {
        for (exp in listOf(false, true)) {
            for (k in FaceplateLayout.Kind.entries) {
                val f = FaceplateLayout.full(k, expanded = exp, aspect43 = true)
                assertTrue("4:3 ${k.name} exp=$exp keybed", f.keybed.maxX <= k.ref.w && f.keybed.maxY <= k.ref.h)
                assertTrue("4:3 ${k.name} exp=$exp buttons", f.buttons.x + f.buttons.size.w <= k.ref.w + 1)
                assertTrue("4:3 ${k.name} exp=$exp display", f.displayX + f.displayWidth <= k.ref.w + 1 && f.displayY + f.displayHeight <= f.keybed.minY + 1)
                assertEquals("4:3 ${k.name} exp=$exp aspect", 4f / 3f, f.displayWidth / f.displayHeight, 0.02f)
            }
            for (l in listOf(false, true)) {
                val c = FaceplateLayout.controls(l, expanded = exp, aspect43 = true)
                assertTrue("4:3 ctrl l=$l exp=$exp", c.deck.maxY <= c.ref.h && c.keybed.maxX <= c.ref.w)
                assertEquals("4:3 ctrl l=$l exp=$exp aspect", 4f / 3f, c.displayWidth / c.displayHeight, 0.02f)
            }
        }
    }

    @Test fun viewsAndWord() {
        val ui = FaceplateUi()
        ui.move(1); assertEquals(FaceplateUi.Page.CONTROLS, ui.page)
        ui.move(1); assertEquals(FaceplateUi.Page.CONTROLS, ui.page)
        ui.move(-1); assertEquals(FaceplateUi.Page.FULL, ui.page)
        ui.move(-1); assertEquals(FaceplateUi.Page.FULL, ui.page)
        assertEquals(FaceplateUi.Page.FULL, FaceplateUi.Page.of("screen"))
        assertEquals("FRANKENLUCCA STUDIO", FaceplateUi.word(null))
        assertEquals("FRANKENLUCCA STUDIO", FaceplateUi.word("  "))
        assertEquals("CHORALROOT", FaceplateUi.word("ChoralRoot"))
    }

    @Test fun knobDetents() {
        // 9 dp a detent, up = clockwise, toward zero
        assertEquals(0, KnobSpec.detents(-8f))
        assertEquals(1, KnobSpec.detents(-9f))
        assertEquals(3, KnobSpec.detents(-30f))
        assertEquals(-2, KnobSpec.detents(20f))
        // MASTER: 220 dp sweep the whole 0..1023
        assertEquals(1023, KnobSpec.master(0, -220f))
        assertEquals(500, KnobSpec.master(500, 0f))
    }

    @Test fun filmPeels() {
        val d = PRect(198f, 20f, 172f, 172f)
        val g = FilmGeometry(d, 15f, FilmGeometry.tab(d))
        assertEquals(-1f, g.dirX)
        assertEquals(0f, g.fold(0f, 0f))
        assertEquals(1f, g.fold(-10_000f, 0f))
        assertTrue(g.folded(0f).flap.isEmpty())
        assertFalse(g.folded(g.length * 0.3f).flap.isEmpty())
        assertFalse(FilmGeometry.peels(0.3f))
        assertTrue(FilmGeometry.peels(0.34f))
        assertTrue("fully folded: nothing left on", g.folded(g.length).left.sumOf { abs(FilmGeometry.area(it)).toDouble() } < 1.0)
    }
}

class ButtonNamesTest {
    @Test fun rules() {
        assertEquals(ButtonNames.PRINTED, ButtonNames(null).labels)
        // the firmware's names, trimmed and upper-cased; blank: printed; OCT-/OCT+ never renamed
        val fw = listOf(" fx ", "key", "Bass", "", null, "glo", "Home", "save", "perf", "seq", "loop", "rec", "DOWN", "UP")
        val n = ButtonNames(fw)
        assertEquals("FX", n.label(PanelLabel.FX))
        assertFalse(n.isRenamed(PanelLabel.FX))
        assertEquals("KEY", n.label(PanelLabel.SEL))
        assertTrue(n.isRenamed(PanelLabel.SEL))
        assertEquals("BASS", n.label(PanelLabel.ENV))
        assertEquals("LFO", n.label(PanelLabel.LFO))
        assertFalse(n.isRenamed(PanelLabel.LFO))
        assertEquals("EDIT", n.label(PanelLabel.EDIT))
        assertEquals("PERF", n.label(PanelLabel.ARP))
        assertEquals("LOOP", n.label(PanelLabel.PLAY))
        assertEquals("OCT−", n.label(PanelLabel.OCT_DOWN))
        assertFalse(n.isRenamed(PanelLabel.OCT_UP))
        assertTrue(n.anyRenamed)
        // the setting off, or a list not 14 long: all printed
        assertEquals(ButtonNames.PRINTED, ButtonNames(fw, use = false).labels)
        assertEquals(ButtonNames.PRINTED, ButtonNames(fw.dropLast(1)).labels)
    }
}

class DisplayGeometryTest {
    @Test fun fitAspectClassicAndWidescreen() {
        val sq = DisplayGeometry.fitAspect(800f, 400f, 240, 240)
        assertEquals(200f, sq.x, 0.01f)
        assertEquals(0f, sq.y, 0.01f)
        assertEquals(400f, sq.w, 0.01f)
        assertEquals(400f, sq.h, 0.01f)

        val wideInLandscape = DisplayGeometry.fitAspect(852f, 393f, 480, 272)
        val expectedScale = 393f / 272f
        assertEquals(480f * expectedScale, wideInLandscape.w, 0.05f)
        assertEquals(393f, wideInLandscape.h, 0.05f)
        assertEquals((852f - wideInLandscape.w) / 2f, wideInLandscape.x, 0.05f)

        val wideInSquare = DisplayGeometry.fitAspect(240f, 240f, 480, 272)
        assertEquals(240f, wideInSquare.w, 0.01f)
        assertEquals(136f, wideInSquare.h, 0.01f)
        assertEquals(52f, wideInSquare.y, 0.01f)
    }

    @Test fun bezelLayoutMatchesSquareAndRectangular() {
        val classic = DisplayGeometry.layout(200f, 200f, 240, 240, density = 3f)
        assertEquals(classic.lcd.w, classic.lcd.h, 0.01f)
        assertTrue(classic.lcd.w > 170f && classic.lcd.w < 200f)

        val wide = DisplayGeometry.layout(500f, 290f, 480, 272, density = 2f)
        assertEquals(480f / 272f, wide.lcd.w / wide.lcd.h, 0.01f)
        assertTrue(wide.lcd.x >= 6f && wide.lcd.y >= 6f)

        val geo = DisplayGeometry.layout(500f, 290f, 480, 272, density = 2f)
        val centerPxX = (geo.lcd.x + geo.lcd.w * 0.5f) * 2f
        val centerPxY = (geo.lcd.y + geo.lcd.h * 0.5f) * 2f
        val mapped = DisplayGeometry.mapToLcd(centerPxX, centerPxY, 500f, 290f, 480, 272, density = 2f)
        assertTrue(mapped.x in 238..242)
        assertTrue(mapped.y in 134..138)
    }

    @Test fun touch480x360MappingExact() {
        val geo = DisplayGeometry.layout(532f, 399f, 480, 360, density = 2f)
        assertEquals(4f / 3f, geo.lcd.w / geo.lcd.h, 0.01f)
        val tl = DisplayGeometry.mapToLcd(geo.lcd.x * 2f, geo.lcd.y * 2f, 532f, 399f, 480, 360, density = 2f)
        val br = DisplayGeometry.mapToLcd((geo.lcd.maxX - 0.1f) * 2f, (geo.lcd.maxY - 0.1f) * 2f, 532f, 399f, 480, 360, density = 2f)
        assertEquals(0, tl.x)
        assertEquals(0, tl.y)
        assertEquals(479, br.x)
        assertEquals(359, br.y)
    }
}

class KnobPrecisionAndTouchModeTest {
    @Test fun fineAndSuperFineDetentScaling() {
        // Relative: 9 dp per detent at 1x, 36 dp at Fine (0.25x), 90 dp at Super Fine (0.10x)
        assertEquals(10, KnobSpec.detents(-90f, KnobPrecision.NORMAL, TouchMode.RELATIVE))
        assertEquals(2, KnobSpec.detents(-90f, KnobPrecision.FINE, TouchMode.RELATIVE))
        assertEquals(1, KnobSpec.detents(-90f, KnobPrecision.SUPER_FINE, TouchMode.RELATIVE))
        assertEquals(-1, KnobSpec.detents(36f, KnobPrecision.FINE, TouchMode.RELATIVE))

        // Direct vertical sweep is 2x faster (4.5 dp/detent at 1x) and scales with precision
        assertEquals(2, KnobSpec.detents(-9f, KnobPrecision.NORMAL, TouchMode.DIRECT))
        assertEquals(1, KnobSpec.detents(-18f, KnobPrecision.FINE, TouchMode.DIRECT))

        // MASTER scaling & clamping
        assertEquals(255, KnobSpec.master(0, -220f, KnobPrecision.FINE, TouchMode.RELATIVE))
        assertEquals(102, KnobSpec.master(0, -220f, KnobPrecision.SUPER_FINE, TouchMode.RELATIVE))
        assertEquals(1023, KnobSpec.master(800, -110f, KnobPrecision.NORMAL, TouchMode.DIRECT))
        assertEquals(0, KnobSpec.master(50, 110f, KnobPrecision.NORMAL, TouchMode.DIRECT))
    }

    @Test fun directAngularMath() {
        // 12 o'clock -> 0 deg -> 512; 7:30 -> -135 deg -> 0; 4:30 -> +135 deg -> 1023
        assertEquals(0f, KnobSpec.pointerAngleDeg(0f, -20f), 0.01f)
        assertEquals(90f, KnobSpec.pointerAngleDeg(20f, 0f), 0.01f)
        assertEquals(512, KnobSpec.directAngleMaster(0f, -20f))
        assertEquals(0, KnobSpec.directAngleMaster(-20f, 20f))
        assertEquals(1023, KnobSpec.directAngleMaster(20f, 20f))

        // Wrap-around delta across +-180
        assertEquals(20f, KnobSpec.shortestAngleDelta(170f, -170f), 0.01f)
        assertEquals(-20f, KnobSpec.shortestAngleDelta(-170f, 170f), 0.01f)

        // Angular detents (18 deg per detent at 1x)
        assertEquals(2, KnobSpec.angularDetents(36f, KnobPrecision.NORMAL))
        assertEquals(1, KnobSpec.angularDetents(72f, KnobPrecision.FINE))
        assertEquals(1, KnobSpec.angularDetents(180f, KnobPrecision.SUPER_FINE))
    }

    @Test fun precisionCyclingAndTouchModeSerialization() {
        assertEquals(KnobPrecision.FINE, KnobPrecision.NORMAL.next())
        assertEquals(KnobPrecision.SUPER_FINE, KnobPrecision.FINE.next())
        assertEquals(KnobPrecision.STEP_ONE, KnobPrecision.SUPER_FINE.next())
        assertEquals(KnobPrecision.NORMAL, KnobPrecision.STEP_ONE.next())

        // Step-1 lock applies strictly to PRESETS and SELECT, clamping a large flick to ±1 detent
        assertTrue(isKnobStepLocked(PanelKnob.PRESETS, knobStepLock = true, precision = KnobPrecision.NORMAL))
        assertTrue(isKnobStepLocked(PanelKnob.SELECT, knobStepLock = false, precision = KnobPrecision.STEP_ONE))
        assertFalse(isKnobStepLocked(PanelKnob.MASTER, knobStepLock = true, precision = KnobPrecision.STEP_ONE))
        assertEquals(0, KnobSpec.stepLockDetent(dy = -21f, alreadyStepped = false))
        assertEquals(1, KnobSpec.stepLockDetent(dy = -22f, alreadyStepped = false))
        assertEquals(0, KnobSpec.stepLockDetent(dy = -120f, alreadyStepped = true))
        assertEquals(-1, KnobSpec.stepLockDetent(dy = 25f, alreadyStepped = false))
        assertEquals(1, KnobSpec.stepLockAngularDetent(accumDeg = 30f, alreadyStepped = false))
        assertEquals(0, KnobSpec.stepLockAngularDetent(accumDeg = 90f, alreadyStepped = true))

        val def = MidiSettings.fromJson("{}")
        assertEquals(TouchMode.RELATIVE, def.touchMode)
        assertTrue(def.expressiveVelocity)

        val custom = MidiSettings(touchMode = TouchMode.DIRECT, expressiveVelocity = false)
        val roundTrip = MidiSettings.fromJson(custom.toJson())
        assertEquals(TouchMode.DIRECT, roundTrip.touchMode)
        assertFalse(roundTrip.expressiveVelocity)
        assertEquals(TouchMode.RELATIVE, TouchMode.of("unknown"))
    }

    @Test fun panelEngineVelocityAndTelemetryFeed() {
        val recordedEvents = mutableListOf<Triple<Int, Int, Int>>()
        val fake = object : PanelEngine {
            override fun event(type: Int, index: Int, value: Int): Boolean {
                recordedEvents.add(Triple(type, index, value))
                return true
            }
            override fun matrixButton(label: Int) = label
            override fun matrixEncoder(role: Int) = role
            override fun panel(out: IntArray) = 0
            override fun preview(have: Int, buf: ByteBuffer) = have
            override fun telemetry(out: IntArray): Int {
                out[0] = 34 // cpuPct
                out[1] = 2  // underruns
                out[2] = 19 // coreLoadPct
                return (128 shl 8) or 255
            }
            override val buttonNamesGen get() = 1
            override fun buttonNames() = ButtonNames.STANDARD
        }
        // Default PanelEngine.key delegates cleanly to EV_KEY
        assertTrue(fake.key(7, true, 118))
        assertTrue(fake.key(7, false, 0))
        assertEquals(listOf(Triple(1, 7, 1), Triple(1, 7, 0)), recordedEvents)

        val stats = IntArray(3)
        val packed = fake.telemetry(stats)
        val telemetry = TelemetryFeed()
        telemetry.update(packed, stats)
        assertEquals(128f / 255f, telemetry.vuL, 0.01f)
        assertEquals(1f, telemetry.vuR, 0.01f)
        assertEquals(34, telemetry.cpuPct)
        assertEquals(2, telemetry.underruns)
        assertEquals(19, telemetry.coreLoadPct)

        // Silence resets VU smoothly to 0
        telemetry.update(0, intArrayOf(0, 2, 0))
        assertEquals(0f, telemetry.vuL, 0.001f)
        assertEquals(0f, telemetry.vuR, 0.001f)
    }

    @Test fun workstationDefault43DimsAndSysexWiring() {
        val sentSysex = mutableListOf<ByteArray>()
        val fake = object : PanelEngine {
            override fun event(type: Int, index: Int, value: Int) = true
            override fun matrixButton(label: Int) = label
            override fun matrixEncoder(role: Int) = role
            override fun panel(out: IntArray) = 0
            override fun preview(have: Int, buf: ByteBuffer) = have
            override val buttonNamesGen get() = 1
            override fun buttonNames() = ButtonNames.STANDARD
            override fun sysexIn(bytes: ByteArray): Boolean {
                sentSysex.add(bytes.copyOf())
                return true
            }
        }
        // Before any frame arrives (frames == 0 on 240x240 initial state) or 320x320/<=0 -> 480x360 (4:3)
        assertEquals(480 to 360, com.quixotic7.remotefm1.ui.faceplate.resolveWorkstationSourceDims(240, 240, 0))
        assertEquals(480 to 360, com.quixotic7.remotefm1.ui.faceplate.resolveWorkstationSourceDims(320, 320, 2))
        assertEquals(480 to 360, com.quixotic7.remotefm1.ui.faceplate.resolveWorkstationSourceDims(0, 0, 2))
        // Once a core explicitly emits frames at another aspect, Workstation switches cleanly
        assertEquals(240 to 240, com.quixotic7.remotefm1.ui.faceplate.resolveWorkstationSourceDims(240, 240, 1))
        assertEquals(480 to 272, com.quixotic7.remotefm1.ui.faceplate.resolveWorkstationSourceDims(480, 272, 1))

        val sysex = com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx.tapTempo()
        assertTrue(fake.sysexIn(sysex))
        assertEquals(1, sentSysex.size)
        assertTrue(sentSysex[0].contentEquals(sysex))
    }

    @Test fun displayToneDefaultsAndColorMatrixCalibration() {
        // Default preset is VIVID_FULL with 100% saturation, brightness, contrast (identity GPU matrix)
        val def = DisplayTone.DEFAULT
        assertEquals(DisplayTonePreset.VIVID_FULL, def.preset)
        assertEquals(1.00f, def.saturation, 0.0001f)
        assertEquals(1.00f, def.brightness, 0.0001f)
        assertEquals(1.00f, def.contrast, 0.0001f)
        assertTrue(def.isPresetExact)
        assertTrue(def.isIdentity)
        assertNull(def.colorFilter())

        // VIVID_FULL produces exact 4x5 identity ColorMatrix and null ColorFilter (zero GPU shader overhead)
        val vivid = DisplayTonePreset.VIVID_FULL.toTone()
        assertTrue(vivid.isIdentity)
        assertNull(vivid.colorFilter())
        val vividValues = vivid.colorMatrix().values
        val expectedIdentity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        for (i in expectedIdentity.indices) {
            assertEquals("Identity matrix index $i", expectedIdentity[i], vividValues[i], 0.0001f)
        }

        // SOFT_STUDIO: verify matrix row math (gray input stays neutral & scaled by brightness/contrast, alpha preserved)
        val soft = DisplayTonePreset.SOFT_STUDIO.toTone()
        assertFalse(soft.isIdentity)
        assertNotNull(soft.colorFilter())
        val softValues = soft.colorMatrix().values
        val g = 0.86f * 0.95f
        val t = 127.5f * (1f - 0.95f) * 0.86f
        assertEquals(g, softValues[0] + softValues[1] + softValues[2], 0.001f)
        assertEquals(g, softValues[5] + softValues[6] + softValues[7], 0.001f)
        assertEquals(g, softValues[10] + softValues[11] + softValues[12], 0.001f)
        assertEquals(t, softValues[4], 0.001f)
        assertEquals(t, softValues[9], 0.001f)
        assertEquals(t, softValues[14], 0.001f)
        assertEquals(1f, softValues[18], 0.0001f)

        // WARM_AMBER: warm channel gains boost red relative to blue
        val amber = DisplayTonePreset.WARM_AMBER.toTone()
        val amberValues = amber.colorMatrix().values
        val redSum = amberValues[0] + amberValues[1] + amberValues[2]
        val greenSum = amberValues[5] + amberValues[6] + amberValues[7]
        val blueSum = amberValues[10] + amberValues[11] + amberValues[12]
        assertTrue("WARM_AMBER redSum=$redSum > greenSum=$greenSum > blueSum=$blueSum", redSum > greenSum && greenSum > blueSum)

        // NIGHT_DIM: darker and less saturated than SOFT_STUDIO
        val night = DisplayTonePreset.NIGHT_DIM.toTone()
        assertEquals(0.68f, night.saturation, 0.0001f)
        assertEquals(0.74f, night.brightness, 0.0001f)
        assertEquals(0.92f, night.contrast, 0.0001f)
        assertTrue(night.brightness < def.brightness)
    }

    @Test fun displayTonePrefsPersistenceAndClamping() {
        DisplayToneStore.resetForTest()
        val prefs = MemPrefs()

        // Missing prefs -> VIVID_FULL default
        val initial = DisplayTonePrefs.read(prefs)
        assertEquals(DisplayTonePreset.VIVID_FULL, initial.preset)
        assertEquals(1.00f, initial.saturation, 0.0001f)
        assertEquals(1.00f, initial.brightness, 0.0001f)

        // Store preset + fine slider clamping
        DisplayToneStore.selectPreset(prefs, DisplayTonePreset.WARM_AMBER)
        assertEquals(DisplayTonePreset.WARM_AMBER, DisplayToneStore.current.preset)
        assertEquals("Warm Amber", DisplayToneStore.current.displayLabel)

        DisplayToneStore.setSaturation(prefs, 0.10f) // clamped to 0.40f
        DisplayToneStore.setBrightness(prefs, 1.50f) // clamped to 1.00f
        assertEquals(0.40f, DisplayToneStore.current.saturation, 0.0001f)
        assertEquals(1.00f, DisplayToneStore.current.brightness, 0.0001f)
        assertEquals("Warm Amber (Custom)", DisplayToneStore.current.displayLabel)

        val reloaded = DisplayTonePrefs.read(prefs)
        assertEquals(DisplayTonePreset.WARM_AMBER, reloaded.preset)
        assertEquals(0.40f, reloaded.saturation, 0.0001f)
        assertEquals(1.00f, reloaded.brightness, 0.0001f)
        assertEquals(Float.NaN.let { DisplayTonePrefs.sanitizeSaturation(it) }, DisplayTonePreset.DEFAULT.saturation, 0.0001f)
        assertEquals(Float.POSITIVE_INFINITY.let { DisplayTonePrefs.sanitizeBrightness(it) }, DisplayTonePreset.DEFAULT.brightness, 0.0001f)
        DisplayToneStore.resetForTest()
    }

    @Test fun screenProtectorOffByDefaultAndPanelChipBadges() {
        // ScreenProtector is off by default (even with empty SharedPreferences)
        assertFalse(ScreenProtector(null).on)
        val prefs = MemPrefs()
        assertFalse(ScreenProtector(prefs).on)

        // PanelChip execution/link badge labels (dynamic MC + WASM + FM-1 states)
        assertEquals("NATIVE MC", PanelChip.NATIVE_MC.text)
        assertEquals("NATIVE MC", PanelChip.NATIVE_MC.label(0))
        assertEquals("NATIVE MC", PanelChip.NATIVE_MC.label(1))
        assertEquals("NATIVE 4C", PanelChip.NATIVE_MC.label(4))
        assertEquals("NATIVE 6C", PanelChip.NATIVE_MC.label(6))
        assertEquals("WASM", PanelChip.WASM.text)
        assertEquals("WASM", PanelChip.WASM.label(4))
        assertEquals("FM-1 linked", PanelChip.LINKED.text)
        assertEquals("FM-1 in use", PanelChip.IN_USE.text)
        assertEquals("FM-1 searching", PanelChip.SEARCHING.text)
        assertEquals(PanelChip.NATIVE_MC, PanelChip.forLocalCore("native"))
        assertEquals("NATIVE 4C", PanelChip.formatLocalCore("native", 4))
        assertEquals("WASM", PanelChip.formatLocalCore("wasm", 4))
        assertEquals(PanelChip.WASM, PanelChip.forLocalCore("wasm"))
        assertEquals(PanelChip.WASM, PanelChip.forLocalCore(null))

        // ADPF PerformanceHintManager helper API >= 31 & work duration clamping
        assertFalse(com.quixotic7.remotefm1.AdpfHintBridge.supportsApi(30))
        assertTrue(com.quixotic7.remotefm1.AdpfHintBridge.supportsApi(31))
        assertTrue(com.quixotic7.remotefm1.AdpfHintBridge.supportsApi(36))
        val targetNs = com.quixotic7.remotefm1.AdpfHintBridge.computeTargetNs(256, 48000.0)
        assertEquals(5_333_333L, targetNs)
        assertEquals(0L, com.quixotic7.remotefm1.AdpfHintBridge.computeWorkNs(0, targetNs))
        assertEquals(1_250_000L, com.quixotic7.remotefm1.AdpfHintBridge.computeWorkNs(1250, targetNs))
    }

    @Test fun v090ContractFaunaAndVitalisWaveMath() {
        assertEquals("FAUNA", frankenLuccaEngineById(62)?.name)
        val defaults = V090WorkstationState()
        assertEquals(0, defaults.takeover)
        assertEquals(8, defaults.modDelta.size)
        assertEquals(8, defaults.joinDir.size)

        val sineNodes = VitalisWavetableMath.presetWaveNodes(VitalisWavePreset.SINE, 32)
        val samples256 = VitalisWavetableMath.interpolateNodesTo256(sineNodes)
        assertEquals(256, samples256.size)
        val chunks = VitalisWavetableMath.buildWaveChunkFrames(slot = 0, frame = 0, samples256 = samples256)
        assertEquals(16, chunks.size)
        assertEquals(WorkstationSysEx.CMD_V090, chunks[0][5])

        val manualAck = byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x76, 0x01, 0x00, 0x00, 0xF7.toByte())
        val parsed = parseWorkstationSysExReply(manualAck) as WorkstationSysExReply.V090ManualAck
        assertTrue(parsed.ok)
    }
}
