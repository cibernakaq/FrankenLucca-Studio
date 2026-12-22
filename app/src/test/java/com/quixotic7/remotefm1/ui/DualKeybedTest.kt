// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.DualKeybedGeometry
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.KeybedSettingsStore
import com.quixotic7.remotefm1.ui.faceplate.KeybedTheme
import com.quixotic7.remotefm1.ui.faceplate.KeybedThemeStore
import com.quixotic7.remotefm1.ui.faceplate.KeybedZoomPrefs
import com.quixotic7.remotefm1.ui.faceplate.MidiNoteUtil
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.PitchModSpec
import com.quixotic7.remotefm1.ui.theme.MemPrefs
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class DualKeybedTest {

    private fun overlaps(a: PRect, b: PRect, eps: Float = 0.01f): Boolean {
        val ox = min(a.maxX, b.maxX) - maxOf(a.minX, b.minX)
        val oy = min(a.maxY, b.maxY) - maxOf(a.minY, b.minY)
        return ox > eps && oy > eps
    }

    @Test
    fun eightOctaveBoundsC0ToC8AndMidiBytes() {
        assertEquals(12, MidiNoteUtil.naturalIndexToMidi(0))
        assertEquals("C0", MidiNoteUtil.noteName(12))
        assertEquals(48, MidiNoteUtil.naturalIndexToMidi(21))
        assertEquals("C3", MidiNoteUtil.noteName(48))
        assertEquals(60, MidiNoteUtil.naturalIndexToMidi(28))
        assertEquals("C4", MidiNoteUtil.noteName(60))
        assertEquals(108, MidiNoteUtil.naturalIndexToMidi(56))
        assertEquals("C8", MidiNoteUtil.noteName(108))

        // Panning 0 -> C0 at bottom-left; panning max -> C8 at top-right
        for (zoom in listOf(8, 10, 15, 21, 28)) {
            val gMin = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = zoom, panNaturalOffset = 0f)
            assertEquals("zoom=$zoom pan=0 bottom starts at C0", 12, gMin.rows[1].baseMidi)
            assertTrue("zoom=$zoom pan=0 all keys >= 12", gMin.keys.all { it.midiNote in 12..108 })

            val gMax = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = zoom, panNaturalOffset = gMin.maxPanOffset)
            assertEquals("zoom=$zoom pan=max top ends at C8", 108, gMax.rows[0].endMidi)
            assertTrue("zoom=$zoom pan=max all keys <= 108", gMax.keys.all { it.midiNote in 12..108 })
        }

        // Default contiguous ZERO-overlap rows: tablet (vis=14) -> Top C4 (60) / Bottom C2 (36); phone (vis=10) -> no overlap
        val defTablet = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 14)
        assertEquals(listOf(60, 36), defTablet.rowBaseMidis)
        assertTrue("default tablet zero overlap", defTablet.rows[1].endMidi < defTablet.rows[0].baseMidi)
        val defPhone = DualKeybedGeometry(PSize(740f, 142f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 10)
        assertTrue("default phone zero overlap", defPhone.rows[1].endMidi < defPhone.rows[0].baseMidi)

        // Independent per-row octave offset allows 1+ octave overlap on demand
        val ov1 = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 14, topRowOctOffset = -1)
        assertEquals(listOf(48, 36), ov1.rowBaseMidis)
        val ov2 = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 14, topRowOctOffset = -2)
        assertEquals(listOf(36, 36), ov2.rowBaseMidis)
        val botUp = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 14, bottomRowOctOffset = 1)
        assertEquals(listOf(60, 48), botUp.rowBaseMidis)

        // Note On / Off MIDI bytes
        assertArrayEquals(byteArrayOf(0x90.toByte(), 60, 110), MidiNoteUtil.noteOnBytes(60, 110))
        assertArrayEquals(byteArrayOf(0x80.toByte(), 60, 0), MidiNoteUtil.noteOffBytes(60))
    }

    @Test
    fun horizontalZoomRange8To28AndSharpAlignment() {
        val lowClamped = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 2)
        assertEquals(8, lowClamped.visibleNaturals)
        val highClamped = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 50)
        assertEquals(28, highClamped.visibleNaturals)

        for (zoom in 8..28 step 2) {
            val g = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = zoom)
            assertEquals(zoom, g.visibleNaturals)
            for (rowIdx in 0..1) {
                val rowKeys = g.keys.filter { it.row == rowIdx }
                val nats = rowKeys.filter { it.natural }
                val sharps = rowKeys.filter { !it.natural }
                assertEquals("zoom=$zoom row=$rowIdx naturals", zoom, nats.size)
                for (s in sharps) {
                    val below = nats.first { it.midiNote == s.midiNote - 1 }
                    val above = nats.first { it.midiNote == s.midiNote + 1 }
                    assertEquals(
                        "zoom=$zoom sharp ${MidiNoteUtil.noteName(s.midiNote)} centered on gap",
                        (below.rect.maxX + above.rect.minX) / 2f,
                        s.rect.midX,
                        0.02f,
                    )
                    assertEquals("sharp anchored flush at top rail", below.rect.minY, s.rect.minY, 0.02f)
                    val heightRatio = s.rect.h / below.rect.h
                    assertTrue("sharp height ratio $heightRatio ~0.60", heightRatio in 0.55f..0.65f)
                    val pitch = above.rect.minX - below.rect.minX
                    val widthRatio = s.rect.w / pitch
                    assertTrue("sharp width ratio $widthRatio ~0.58", widthRatio in 0.54f..0.62f)
                }
                // Never place a sharp after E or B
                for (n in nats) {
                    val pc = n.midiNote % 12
                    if (pc == 4 || pc == 11) {
                        assertFalse("no sharp after E/B", sharps.any { it.midiNote == n.midiNote + 1 })
                    }
                }
            }
        }
    }

    @Test
    fun dualRowNonOverlapAndWithin40PercentViewportBudget() {
        for (kind in FaceplateLayout.Kind.entries) {
            val w = FaceplateLayout.workstation(kind)
            val keybedRatio = w.keybed.h / kind.ref.h
            val wheelRatio = w.wheels.h / kind.ref.h
            assertTrue("${kind.name} keybed <= 40%", keybedRatio <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO + 0.0001f)
            assertTrue("${kind.name} wheels <= 40%", wheelRatio <= FaceplateLayout.MAX_KEYBED_HEIGHT_RATIO + 0.0001f)

            // Compact Test mode keeps visual key stage <= 25% of viewport height
            val compact = DualKeybedGeometry(PSize(w.keybed.w, w.keybed.h), HostKeybedMode.COMPACT_TEST)
            val compactStageRatio = compact.touchStage.h / kind.ref.h
            assertTrue(
                "${kind.name} compact stage ratio $compactStageRatio <= 0.25",
                compactStageRatio <= 0.255f,
            )
            assertFalse("${kind.name} compact header vs stage", overlaps(compact.headerRect, compact.touchStage))
            assertTrue("${kind.name} compact stage inside keybed", compact.touchStage.maxY <= w.keybed.h + 0.01f)

            // Dual-Row 8-Octave mode: 2 stacked rows strictly separated & zero key collisions
            val dual = DualKeybedGeometry(PSize(w.keybed.w, w.keybed.h), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 15)
            val r0 = dual.rows[0].stage
            val r1 = dual.rows[1].stage
            assertFalse("${kind.name} header vs row0", overlaps(dual.headerRect, r0))
            assertFalse("${kind.name} row0 vs row1", overlaps(r0, r1))
            assertTrue("${kind.name} row0 above row1", r0.maxY <= r1.minY + 0.01f)
            assertTrue("${kind.name} row1 inside container", r1.maxY <= w.keybed.h + 0.01f)

            for (i in dual.keys.indices) {
                val ki = dual.keys[i]
                val st = dual.rows[ki.row].stage
                assertTrue("${kind.name} key inside row stage", ki.rect.minX >= st.minX - 0.1f && ki.rect.maxX <= st.maxX + 0.1f)
                assertTrue(
                    "${kind.name} key below top rail and inside row stage",
                    ki.rect.minY >= st.minY + dual.rows[ki.row].railHeight - 0.1f && ki.rect.maxY <= st.maxY + 0.1f,
                )
                for (j in i + 1 until dual.keys.size) {
                    val kj = dual.keys[j]
                    if (ki.row != kj.row || ki.natural == kj.natural) {
                        assertFalse("${kind.name} key collision", overlaps(ki.rect, kj.rect))
                    }
                }
            }
        }
    }

    @Test
    fun hitTestCompactAndDualRows() {
        val compact = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.COMPACT_TEST)
        // First natural F3 (hwKeyIndex 0), second natural G3 (hwKeyIndex 2), last natural G5 (hwKeyIndex 26)
        val nats = compact.keys.filter { it.natural }
        assertEquals(16, nats.size)
        val f3 = nats.first()
        val g5 = nats.last()
        assertEquals(0, f3.hwKeyIndex)
        assertEquals(26, g5.hwKeyIndex)
        assertNotNull(compact.keyAt(f3.rect.midX, f3.rect.midY))
        assertEquals(f3.midiNote, compact.keyAt(f3.rect.midX, f3.rect.midY)?.midiNote)
        assertEquals(g5.midiNote, compact.keyAt(g5.rect.midX, g5.rect.midY)?.midiNote)

        val dual = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.DUAL_ROW_8OCT, visibleNaturalsPerRow = 14)
        val topC4 = dual.keys.first { it.row == 0 && it.natural }
        val botC2 = dual.keys.first { it.row == 1 && it.natural }
        val topCs4 = dual.keys.first { it.row == 0 && !it.natural }
        assertEquals(60, dual.keyAt(topC4.rect.midX, topC4.rect.midY)?.midiNote)
        assertEquals(60, dual.keyAt(topC4.rect.minX + topC4.rect.w * 0.25f, topC4.rect.minY + 4f)?.midiNote)
        assertEquals(61, dual.keyAt(topCs4.rect.midX, topCs4.rect.midY)?.midiNote)
        assertEquals(36, dual.keyAt(botC2.rect.midX, botC2.rect.midY)?.midiNote)

        // Row-lock: finger started on Row 1 stays on Row 1 even if Y crosses into Row 0!
        val locked = dual.keyNear(topC4.rect.midX, topC4.rect.midY, slop = 6f, rowFilter = 1)
        assertEquals("row-lock keeps finger on row 1", 1, locked?.row)
        assertEquals("row-lock returns bottom C2 not top C4", 36, locked?.midiNote)

        // Fair rowGap hit-testing: lower half of gap picks Row 1 (never biased toward Row 0 / +1 oct)
        val gapBotY = dual.rows[1].stage.minY + 0.5f
        val nearBot = dual.keyNear(botC2.rect.midX, gapBotY, slop = 8f)
        assertEquals("lower rowGap picks Row 1", 1, nearBot?.row)
    }

    @Test
    fun compactTestTracksFirmwareOctaveLabelsWithoutDoubleTranspose() {
        val expectedRanges = mapOf(
            -2 to "F1–G3",
            -1 to "F2–G4",
            0 to "F3–G5",
            1 to "F4–G6",
            2 to "F5–G7",
        )
        for ((oct, rangeText) in expectedRanges) {
            val g = DualKeybedGeometry(PSize(1010f, 276f), HostKeybedMode.COMPACT_TEST, fwOctave = oct)
            assertEquals("fwOct=$oct range", rangeText, g.octaveRangeText())
            val nats = g.keys.filter { it.natural }
            assertEquals(16, nats.size)
            assertEquals("fwOct=$oct first midi", 53 + oct * 12, nats.first().midiNote)
            assertEquals("fwOct=$oct last midi", 79 + oct * 12, nats.last().midiNote)
            assertEquals("fwOct=$oct first hwKeyIndex", 0, nats.first().hwKeyIndex)
            assertEquals("fwOct=$oct last hwKeyIndex", 26, nats.last().hwKeyIndex)
            for (i in 0 until 16) {
                assertEquals("fwOct=$oct stepIndex[$i]", i, nats[i].stepIndex)
                assertTrue(
                    "fwOct=$oct shouldUsePanelKey",
                    MidiNoteUtil.shouldUsePanelKey(HostKeybedMode.COMPACT_TEST, 0, nats[i].hwKeyIndex),
                )
            }
        }
    }

    @Test
    fun pitchBend0x2000SpringBackAndModWheelMidiMath() {
        // Center 0x2000 (8192) -> [0xE0, 0x00, 0x40]
        assertEquals(0x2000, PitchModSpec.normalizedToPitch14(0.5f))
        assertEquals(0.5f, PitchModSpec.pitch14ToNormalized(0x2000), 0.0001f)
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0x00, 0x40), PitchModSpec.pitchBendBytes(PitchModSpec.PITCH_CENTER))
        assertEquals("0", PitchModSpec.formatPitchBadge(0x2000))

        // Extremes 0 and 0x3FFF
        assertEquals(0, PitchModSpec.normalizedToPitch14(0f))
        assertEquals(0x3FFF, PitchModSpec.normalizedToPitch14(1f))
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0x00, 0x00), PitchModSpec.pitchBendBytes(0))
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0x7F, 0x7F), PitchModSpec.pitchBendBytes(0x3FFF))

        // Vertical Y mapping (top = 1f, center = 0.5f, bottom = 0f)
        assertEquals(1f, PitchModSpec.yToNormalized(10f, 200f, 10f), 0.001f)
        assertEquals(0.5f, PitchModSpec.yToNormalized(100f, 200f, 10f), 0.001f)
        assertEquals(0f, PitchModSpec.yToNormalized(190f, 200f, 10f), 0.001f)

        // Mod wheel CC#1 (0..127)
        assertEquals(0, PitchModSpec.normalizedToMod7(0f))
        assertEquals(127, PitchModSpec.normalizedToMod7(1f))
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 0x01, 0x00), PitchModSpec.modWheelBytes(0))
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 0x01, 0x7F), PitchModSpec.modWheelBytes(127))
    }

    @Test
    fun keybedSettingsPersistenceAndDefaults() {
        KeybedSettingsStore.resetForTest(isTablet = true)
        assertEquals(HostKeybedMode.COMPACT_TEST, KeybedSettingsStore.mode)
        assertEquals(14, KeybedSettingsStore.visibleNaturalsPerRow)

        val prefs = MemPrefs()
        assertEquals(HostKeybedMode.COMPACT_TEST, HostKeybedMode.load(prefs))
        assertEquals(14, KeybedZoomPrefs.read(prefs, tablet = true))
        assertEquals(10, KeybedZoomPrefs.read(prefs, tablet = false))

        KeybedSettingsStore.setTopRowOctOffset(prefs, -1)
        KeybedSettingsStore.setBottomRowOctOffset(prefs, 2)
        assertEquals(-1, KeybedSettingsStore.topRowOctOffset)
        assertEquals(2, KeybedSettingsStore.bottomRowOctOffset)

        KeybedSettingsStore.selectMode(prefs, HostKeybedMode.DUAL_ROW_8OCT)
        KeybedSettingsStore.setZoom(prefs, 22)
        assertEquals("dual8", prefs.getString(HostKeybedMode.PREF_KEY, null))
        assertEquals(22, prefs.getInt(KeybedZoomPrefs.KEY, -1))

        KeybedSettingsStore.resetForTest(isTablet = false)
        KeybedSettingsStore.ensureLoaded(prefs, isTablet = false)
        assertEquals(HostKeybedMode.DUAL_ROW_8OCT, KeybedSettingsStore.mode)
        assertEquals(22, KeybedSettingsStore.visibleNaturalsPerRow)

        // Zoom step clamping 8..28
        assertEquals(28, KeybedZoomPrefs.stepBy(28, 2))
        assertEquals(8, KeybedZoomPrefs.stepBy(8, -2))
        KeybedSettingsStore.resetForTest(isTablet = true)
    }

    @Test
    fun keybedThemePersistenceAndDefaults() {
        KeybedThemeStore.resetForTest()
        assertEquals(KeybedTheme.CLASSIC_IVORY, KeybedThemeStore.current)
        assertEquals("ivory", KeybedTheme.CLASSIC_IVORY.raw)
        assertEquals(5, KeybedTheme.entries.size)
        assertEquals(5, KeybedTheme.entries.map { it.raw }.toSet().size)
        assertEquals(5, KeybedTheme.entries.map { it.label }.toSet().size)

        // Parsing & fallback
        assertEquals(KeybedTheme.DARK_SYNTH, KeybedTheme.of("OBSIDIAN"))
        assertEquals(KeybedTheme.WARM_AMBER, KeybedTheme.of(" amber "))
        assertEquals(KeybedTheme.CLASSIC_IVORY, KeybedTheme.of("unknown-theme"))
        assertEquals(KeybedTheme.CLASSIC_IVORY, KeybedTheme.of(null))

        val prefs = MemPrefs()
        assertEquals(KeybedTheme.CLASSIC_IVORY, KeybedTheme.load(prefs))

        for (kt in KeybedTheme.entries) {
            KeybedThemeStore.select(prefs, kt)
            assertEquals(kt, KeybedThemeStore.current)
            assertEquals(kt.raw, prefs.getString(KeybedTheme.PREF_KEY, null))

            KeybedThemeStore.resetForTest()
            assertEquals(KeybedTheme.CLASSIC_IVORY, KeybedThemeStore.current)
            KeybedThemeStore.ensureLoaded(prefs)
            assertEquals(kt, KeybedThemeStore.current)
        }
        KeybedThemeStore.resetForTest()
    }

    @Test
    fun keybedThemePaletteContrast() {
        val tokensJson = javaClass.classLoader?.getResourceAsStream("tokens.json")?.bufferedReader()?.use { it.readText() }
            ?: ThemeTokens.FALLBACK
        val tokens = ThemeTokens(tokensJson)
        assertTrue(tokens.presets.isNotEmpty())

        for (chassis in tokens.presets) {
            for (kt in KeybedTheme.entries) {
                val p = kt.paletteFor(chassis)
                // Natural keys must always be brighter than sharp keys
                assertTrue(
                    "${kt.name} on ${chassis.name}: whiteTop (${p.whiteTop}) brighter than blackBottom (${p.blackBottom})",
                    p.whiteTop.luminance > p.blackBottom.luminance,
                )
                // Note labels on natural keys must satisfy WCAG AA (>= 4.5:1)
                val labelContrast = p.whiteBottom.contrast(p.whiteLabel)
                assertTrue(
                    "${kt.name} on ${chassis.name}: whiteBottom vs whiteLabel contrast=$labelContrast >= 4.5",
                    labelContrast >= 4.5,
                )
                // White vs Black key contrast
                val keyHierarchyContrast = p.whiteTop.contrast(p.blackBottom)
                val minHierarchy = if (kt == KeybedTheme.DARK_SYNTH) 1.5 else 5.0
                assertTrue(
                    "${kt.name} on ${chassis.name}: whiteTop vs blackBottom contrast=$keyHierarchyContrast >= $minHierarchy",
                    keyHierarchyContrast >= minHierarchy,
                )
                if (kt == KeybedTheme.HIGH_CONTRAST) {
                    assertTrue("HC white/black >= 15:1", p.whiteBottom.contrast(p.blackBottom) >= 15.0)
                    assertTrue("HC label >= 15:1", labelContrast >= 15.0)
                }
            }
        }

        // MATCH_CHASSIS adapts its keybed surfaces and felt rail to different chassis themes
        if (tokens.presets.size >= 2) {
            val a = KeybedTheme.MATCH_CHASSIS.paletteFor(tokens.presets[0])
            val b = KeybedTheme.MATCH_CHASSIS.paletteFor(tokens.presets[1])
            assertTrue("MATCH_CHASSIS adapts rail/white surface across presets", a.railColor != b.railColor || a.whiteTop != b.whiteTop)
        }
    }
}
