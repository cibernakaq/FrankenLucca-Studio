// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Sources/RFMKit/Faceplate/FaceplateLayout.swift
// The faceplate's layouts (design/README.md section 4): the canvas's frames, in points (dp here) at each reference
// size, and the mapping from a reference size to the real one. Positions follow the view's own width and height;
// square parts (knobs, the display) scale by the smaller of the two, so nothing stretches. When the aspect differs a
// lot from the reference, the layout scales uniformly and is centred instead. Pure Kotlin: tested on the JVM.
package com.quixotic7.remotefm1.ui.faceplate

import kotlin.math.max
import kotlin.math.min

/** a rectangle in dp (the layouts' and the keybed's geometry; Compose-free so the JVM tests use it) */
data class PRect(val x: Float, val y: Float, val w: Float, val h: Float) {
    val minX get() = x
    val minY get() = y
    val maxX get() = x + w
    val maxY get() = y + h
    val midX get() = x + w / 2
    val midY get() = y + h / 2
    fun contains(px: Float, py: Float) = px >= x && px <= maxX && py >= y && py <= maxY
    fun inset(dx: Float, dy: Float) = PRect(x + dx, y + dy, w - 2 * dx, h - 2 * dy)
}

data class PSize(val w: Float, val h: Float)

object FaceplateLayout {
    enum class Kind(val ref: PSize) {
        PHONE_PORTRAIT(PSize(390f, 844f)),
        PHONE_LANDSCAPE(PSize(844f, 390f)),
        PAD_LANDSCAPE(PSize(1194f, 834f)),
        PAD_PORTRAIT(PSize(834f, 1194f));

        val landscape get() = this == PHONE_LANDSCAPE || this == PAD_LANDSCAPE

        companion object {
            /** portrait under 600 dp wide is the phone's, landscape under 500 dp high the phone's, else the tablet's */
            fun pick(w: Float, h: Float): Kind =
                if (h >= w) (if (w < 600) PHONE_PORTRAIT else PAD_PORTRAIT) else (if (h < 500) PHONE_LANDSCAPE else PAD_LANDSCAPE)
        }
    }

    /** reference dp -> view dp */
    class Mapper(val ref: PSize, val size: PSize, uniform: Boolean = false) {
        val sx: Float
        val sy: Float
        val ox: Float
        val oy: Float
        val s: Float

        init {
            val ax = size.w / ref.w
            val ay = size.h / ref.h
            val m = min(ax, ay)
            if (uniform || max(ax, ay) / max(m, 0.0001f) > 1.12f) {
                sx = m; sy = m
                ox = (size.w - ref.w * m) / 2
                oy = (size.h - ref.h * m) / 2
            } else {
                sx = ax; sy = ay; ox = 0f; oy = 0f
            }
            s = min(sx, sy)
        }

        fun x(v: Float) = ox + v * sx
        fun y(v: Float) = oy + v * sy
        fun len(v: Float) = v * s
        fun rect(x: Float, y: Float, w: Float, h: Float) = PRect(x(x), y(y), w * sx, h * sy)
        fun rect(r: PRect) = rect(r.x, r.y, r.w, r.h)
    }

    /** the status row: chip left, grabber centre, wordmark right */
    data class Status(val y: Float, val margin: Float, val chipHeight: Float, val chipPad: Float, val chipFont: Float,
                      val grabberWidth: Float, val barWidth: Float, val wordFont: Float, val wordTracking: Float)

    /** knobs in a 2 x 2 grid (or a row) of cells `width / columns` wide */
    data class Cluster(val x: Float, val y: Float, val width: Float, val knob: Float, val rowGap: Float)

    /** the OCT- / OCT+ well */
    data class Well(val x: Float, val y: Float, val width: Float, val height: Float, val pad: Float, val gap: Float,
                    val radius: Float, val buttonRadius: Float, val font: Float)

    data class Buttons(val x: Float, val y: Float, val bw: Float, val bh: Float, val gap: Float) {
        val size get() = PSize(6 * bw + 5 * gap + 20, 2 * bh + gap + 20)
    }

    sealed class KnRow {
        /** the LED's slot then KN1-4 across [width] */
        data class Row(val x: Float, val y: Float, val width: Float, val knob: Float, val led: Float) : KnRow()
        /** 2 x 2, the LED below */
        data class Grid(val c: Cluster, val ledX: Float, val ledY: Float, val led: Float) : KnRow()
    }

    /** the Full view (Main, PhoneWide, PadWide, PadTall), optionally with inline expanded widescreen display */
    data class Full(val kind: Kind, val status: Status?, val grabber: PRect?, val main: Cluster, val oct: Well,
                    val displayX: Float, val displayY: Float, val displaySize: Float, val kn: KnRow, val buttons: Buttons,
                    val keybed: PRect, val keyWidth: Float?, val pageDots: Boolean,
                    val displayWidth: Float = displaySize, val displayHeight: Float = displaySize,
                    val mainRow: KnRow.Row? = null)

    val phoneStatus = Status(50f, 16f, 28f, 11f, 12f, 88f, 40f, 12f, 0.14f)
    val padStatus = Status(26f, 48f, 30f, 12f, 13f, 96f, 48f, 13f, 0.16f)

    fun full(k: Kind, expanded: Boolean = false, aspect43: Boolean = false): Full = if (aspect43) {
        if (!expanded) when (k) {
            Kind.PHONE_PORTRAIT -> Full(k, phoneStatus, null,
                main = Cluster(16f, 92f, 142f, 44f, 8f),
                oct = Well(16f, 246f, 142f, 52f, 5f, 6f, 14f, 10f, 13f),
                displayX = 166f, displayY = 92f, displaySize = 212f,
                kn = KnRow.Row(16f, 316f, 358f, 46f, 10f),
                buttons = Buttons(21f, 400f, 48f, 42f, 8f),
                keybed = PRect(16f, 530f, 358f, 272f), keyWidth = 40f, pageDots = true,
                displayWidth = 212f, displayHeight = 160f)
            Kind.PHONE_LANDSCAPE -> Full(k, null, PRect(378f, 0f, 88f, 20f),
                main = Cluster(48f, 20f, 128f, 38f, 2f),
                oct = Well(48f, 144f, 128f, 48f, 3f, 4f, 12f, 9f, 12f),
                displayX = 186f, displayY = 18f, displaySize = 224f,
                kn = KnRow.Row(422f, 20f, 388f, 38f, 9f),
                buttons = Buttons(422f, 88f, 56f, 38f, 8f),
                keybed = PRect(50f, 224f, 744f, 152f), keyWidth = null, pageDots = false,
                displayWidth = 224f, displayHeight = 168f)
            Kind.PAD_LANDSCAPE -> Full(k, padStatus.copy(margin = 48f), null,
                main = Cluster(48f, 88f, 192f, 64f, 24f),
                oct = Well(48f, 334f, 192f, 54f, 5f, 6f, 15f, 11f, 15f),
                displayX = 256f, displayY = 80f, displaySize = 408f,
                kn = KnRow.Row(684f, 88f, 462f, 58f, 12f),
                buttons = Buttons(686f, 230f, 66f, 58f, 8f),
                keybed = PRect(48f, 456f, 1098f, 330f), keyWidth = null, pageDots = true,
                displayWidth = 408f, displayHeight = 306f)
            Kind.PAD_PORTRAIT -> Full(k, padStatus.copy(margin = 40f), null,
                main = Cluster(40f, 88f, 200f, 76f, 8f),
                oct = Well(40f, 590f, 200f, 54f, 5f, 6f, 15f, 11f, 15f),
                displayX = 248f, displayY = 82f, displaySize = 338f,
                kn = KnRow.Grid(Cluster(598f, 88f, 200f, 76f, 8f), 688f, 344f, 10f),
                buttons = Buttons(77f, 404f, 100f, 64f, 12f),
                keybed = PRect(40f, 660f, 754f, 476f), keyWidth = null, pageDots = true,
                displayWidth = 338f, displayHeight = 256f)
        } else when (k) {
            Kind.PHONE_PORTRAIT -> Full(k, phoneStatus.copy(y = 44f), null,
                main = Cluster(12f, 524f, 258f, 36f, 4f),
                oct = Well(276f, 528f, 100f, 50f, 4f, 4f, 12f, 9f, 12f),
                displayX = 12f, displayY = 74f, displaySize = 366f,
                kn = KnRow.Row(16f, 360f, 358f, 40f, 0f),
                buttons = Buttons(21f, 424f, 48f, 34f, 6f),
                keybed = PRect(16f, 588f, 358f, 212f), keyWidth = 40f, pageDots = true,
                displayWidth = 366f, displayHeight = 275f,
                mainRow = KnRow.Row(12f, 524f, 258f, 36f, 0f))
            Kind.PHONE_LANDSCAPE -> Full(k, null, PRect(378f, 0f, 88f, 20f),
                main = Cluster(20f, 20f, 134f, 36f, 2f),
                oct = Well(20f, 138f, 134f, 46f, 3f, 4f, 12f, 9f, 12f),
                displayX = 166f, displayY = 14f, displaySize = 288f,
                kn = KnRow.Row(470f, 20f, 350f, 38f, 0f),
                buttons = Buttons(472f, 88f, 50f, 42f, 6f),
                keybed = PRect(36f, 236f, 772f, 140f), keyWidth = null, pageDots = false,
                displayWidth = 288f, displayHeight = 216f)
            Kind.PAD_LANDSCAPE -> Full(k, padStatus.copy(margin = 48f), null,
                main = Cluster(36f, 80f, 174f, 56f, 20f),
                oct = Well(36f, 322f, 174f, 54f, 5f, 6f, 15f, 11f, 15f),
                displayX = 228f, displayY = 66f, displaySize = 532f,
                kn = KnRow.Row(780f, 72f, 378f, 50f, 0f),
                buttons = Buttons(780f, 214f, 56f, 56f, 6f),
                keybed = PRect(48f, 484f, 1098f, 306f), keyWidth = null, pageDots = true,
                displayWidth = 532f, displayHeight = 399f)
            Kind.PAD_PORTRAIT -> Full(k, padStatus.copy(margin = 40f), null,
                main = Cluster(40f, 510f, 210f, 58f, 8f),
                oct = Well(268f, 614f, 220f, 54f, 5f, 6f, 15f, 11f, 15f),
                displayX = 139f, displayY = 76f, displaySize = 556f,
                kn = KnRow.Row(268f, 510f, 526f, 58f, 0f),
                buttons = Buttons(77f, 682f, 100f, 52f, 12f),
                keybed = PRect(40f, 812f, 754f, 324f), keyWidth = null, pageDots = true,
                displayWidth = 556f, displayHeight = 417f)
        }
    } else if (!expanded) when (k) {
        Kind.PHONE_PORTRAIT -> Full(k, phoneStatus, null,
            main = Cluster(16f, 96f, 148f, 46f, 8f),
            oct = Well(16f, 246f, 148f, 52f, 5f, 6f, 14f, 10f, 13f),
            displayX = 172f, displayY = 96f, displaySize = 202f,
            kn = KnRow.Row(16f, 316f, 358f, 46f, 10f),
            buttons = Buttons(21f, 400f, 48f, 42f, 8f),
            keybed = PRect(16f, 530f, 358f, 272f), keyWidth = 40f, pageDots = true)
        Kind.PHONE_LANDSCAPE -> Full(k, null, PRect(378f, 0f, 88f, 20f),
            main = Cluster(54f, 20f, 132f, 38f, 2f),
            oct = Well(54f, 144f, 132f, 48f, 3f, 4f, 12f, 9f, 12f),
            displayX = 198f, displayY = 20f, displaySize = 172f,
            kn = KnRow.Row(386f, 20f, 408f, 38f, 9f),
            buttons = Buttons(386f, 88f, 58f, 38f, 8f),
            keybed = PRect(50f, 224f, 744f, 152f), keyWidth = null, pageDots = false)
        Kind.PAD_LANDSCAPE -> Full(k, padStatus.copy(margin = 48f), null,
            main = Cluster(48f, 88f, 192f, 64f, 24f),
            oct = Well(48f, 334f, 192f, 54f, 5f, 6f, 15f, 11f, 15f),
            displayX = 272f, displayY = 88f, displaySize = 300f,
            kn = KnRow.Row(604f, 88f, 542f, 64f, 12f),
            buttons = Buttons(606f, 234f, 78f, 60f, 10f),
            keybed = PRect(48f, 456f, 1098f, 330f), keyWidth = null, pageDots = true)
        Kind.PAD_PORTRAIT -> Full(k, padStatus.copy(margin = 40f), null,
            main = Cluster(40f, 88f, 224f, 84f, 8f),
            oct = Well(40f, 590f, 220f, 54f, 5f, 6f, 15f, 11f, 15f),
            displayX = 272f, displayY = 88f, displaySize = 290f,
            kn = KnRow.Grid(Cluster(570f, 88f, 224f, 84f, 8f), 677f, 344f, 10f),
            buttons = Buttons(77f, 404f, 100f, 64f, 12f),
            keybed = PRect(40f, 660f, 754f, 476f), keyWidth = null, pageDots = true)
    } else when (k) {
        Kind.PHONE_PORTRAIT -> Full(k, phoneStatus.copy(y = 44f), null,
            main = Cluster(12f, 440f, 258f, 36f, 4f),
            oct = Well(276f, 444f, 100f, 50f, 4f, 4f, 12f, 9f, 12f),
            displayX = 12f, displayY = 74f, displaySize = 366f,
            kn = KnRow.Row(16f, 286f, 358f, 42f, 0f),
            buttons = Buttons(21f, 352f, 48f, 36f, 8f),
            keybed = PRect(16f, 514f, 358f, 286f), keyWidth = 40f, pageDots = true,
            displayWidth = 366f, displayHeight = 207f,
            mainRow = KnRow.Row(12f, 440f, 258f, 36f, 0f))
        Kind.PHONE_LANDSCAPE -> Full(k, null, PRect(378f, 0f, 88f, 20f),
            main = Cluster(20f, 20f, 138f, 36f, 2f),
            oct = Well(20f, 138f, 138f, 46f, 3f, 4f, 12f, 9f, 12f),
            displayX = 174f, displayY = 20f, displaySize = 312f,
            kn = KnRow.Row(500f, 20f, 328f, 38f, 0f),
            buttons = Buttons(502f, 88f, 48f, 42f, 6f),
            keybed = PRect(36f, 224f, 772f, 152f), keyWidth = null, pageDots = false,
            displayWidth = 312f, displayHeight = 177f)
        Kind.PAD_LANDSCAPE -> Full(k, padStatus.copy(margin = 48f), null,
            main = Cluster(40f, 88f, 184f, 60f, 20f),
            oct = Well(40f, 334f, 184f, 54f, 5f, 6f, 15f, 11f, 15f),
            displayX = 244f, displayY = 88f, displaySize = 530f,
            kn = KnRow.Row(794f, 88f, 360f, 50f, 0f),
            buttons = Buttons(794f, 224f, 53f, 58f, 8f),
            keybed = PRect(48f, 456f, 1098f, 330f), keyWidth = null, pageDots = true,
            displayWidth = 530f, displayHeight = 300f)
        Kind.PAD_PORTRAIT -> Full(k, padStatus.copy(margin = 40f), null,
            main = Cluster(40f, 396f, 210f, 62f, 8f),
            oct = Well(268f, 502f, 220f, 54f, 5f, 6f, 15f, 11f, 15f),
            displayX = 153f, displayY = 82f, displaySize = 528f,
            kn = KnRow.Row(268f, 396f, 526f, 62f, 0f),
            buttons = Buttons(77f, 578f, 100f, 54f, 12f),
            keybed = PRect(40f, 714f, 754f, 422f), keyWidth = null, pageDots = true,
            displayWidth = 528f, displayHeight = 299f)
    }

    /** the Controls view (PhonePanel, PhoneKeys): a big display, one knob row with its MAIN | KN 1-4 switch, the
     *  BUTTONS | KEYS switch and the deck; landscape puts the display left and the rest on the right */
    data class Controls(val ref: PSize, val status: Status?, val grabber: PRect?, val displayX: Float, val displayY: Float,
                        val displaySize: Float, val knobRow: PRect, val knob: Float, val setSwitch: PRect,
                        val deckSwitch: PRect, val deck: PRect, val buttons: Buttons, val oct: Well, val keybed: PRect,
                        val keyWidth: Float, val displayWidth: Float = displaySize, val displayHeight: Float = displaySize)

    fun controls(landscape: Boolean, expanded: Boolean = false, aspect43: Boolean = false): Controls = if (aspect43) {
        if (!expanded) {
            if (!landscape) Controls(Kind.PHONE_PORTRAIT.ref, phoneStatus, null, 25f, 92f, 340f,
                knobRow = PRect(12f, 444f, 366f, 71f), knob = 50f,
                setSwitch = PRect(75f, 523f, 240f, 32f),
                deckSwitch = PRect(95f, 565f, 200f, 36f),
                deck = PRect(0f, 605f, 390f, 196f),
                buttons = Buttons(15f, 611f, 50f, 48f, 8f),
                oct = Well(95f, 747f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
                keybed = PRect(16f, 611f, 358f, 186f), keyWidth = 40f,
                displayWidth = 340f, displayHeight = 255f)
            else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 36f, 32f, 340f,
                knobRow = PRect(404f, 30f, 410f, 67f), knob = 46f,
                setSwitch = PRect(489f, 98f, 240f, 30f),
                deckSwitch = PRect(509f, 132f, 200f, 34f),
                deck = PRect(396f, 170f, 448f, 210f),
                buttons = Buttons(399f, 176f, 61f, 46f, 8f),
                oct = Well(509f, 304f, 200f, 46f, 4f, 6f, 14f, 10f, 13f),
                keybed = PRect(404f, 176f, 420f, 186f), keyWidth = 40f,
                displayWidth = 340f, displayHeight = 255f)
        } else {
            if (!landscape) Controls(Kind.PHONE_PORTRAIT.ref, phoneStatus, null, 12f, 88f, 366f,
                knobRow = PRect(12f, 376f, 366f, 71f), knob = 50f,
                setSwitch = PRect(75f, 456f, 240f, 32f),
                deckSwitch = PRect(95f, 498f, 200f, 36f),
                deck = PRect(0f, 544f, 390f, 252f),
                buttons = Buttons(15f, 556f, 50f, 50f, 8f),
                oct = Well(95f, 724f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
                keybed = PRect(16f, 556f, 358f, 224f), keyWidth = 40f,
                displayWidth = 366f, displayHeight = 275f)
            else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 20f, 40f, 404f,
                knobRow = PRect(440f, 30f, 384f, 67f), knob = 44f,
                setSwitch = PRect(512f, 98f, 240f, 30f),
                deckSwitch = PRect(532f, 132f, 200f, 34f),
                deck = PRect(436f, 170f, 404f, 210f),
                buttons = Buttons(440f, 176f, 56f, 46f, 6f),
                oct = Well(532f, 304f, 200f, 46f, 4f, 6f, 14f, 10f, 13f),
                keybed = PRect(440f, 176f, 384f, 186f), keyWidth = 40f,
                displayWidth = 404f, displayHeight = 303f)
        }
    } else if (!expanded) {
        if (!landscape) Controls(Kind.PHONE_PORTRAIT.ref, phoneStatus, null, 25f, 92f, 340f,
            knobRow = PRect(12f, 444f, 366f, 71f), knob = 50f,
            setSwitch = PRect(75f, 523f, 240f, 32f),
            deckSwitch = PRect(95f, 565f, 200f, 36f),
            deck = PRect(0f, 605f, 390f, 196f),
            buttons = Buttons(15f, 611f, 50f, 48f, 8f),
            oct = Well(95f, 747f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(16f, 611f, 358f, 186f), keyWidth = 40f)
        else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 40f, 32f, 330f,
            knobRow = PRect(404f, 30f, 410f, 67f), knob = 46f,
            setSwitch = PRect(489f, 98f, 240f, 30f),
            deckSwitch = PRect(509f, 132f, 200f, 34f),
            deck = PRect(396f, 170f, 448f, 210f),
            buttons = Buttons(399f, 176f, 61f, 46f, 8f),
            oct = Well(509f, 304f, 200f, 46f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(404f, 176f, 420f, 186f), keyWidth = 40f)
    } else {
        if (!landscape) Controls(Kind.PHONE_PORTRAIT.ref, phoneStatus, null, 12f, 108f, 366f,
            knobRow = PRect(12f, 352f, 366f, 71f), knob = 50f,
            setSwitch = PRect(75f, 440f, 240f, 32f),
            deckSwitch = PRect(95f, 484f, 200f, 36f),
            deck = PRect(0f, 536f, 390f, 260f),
            buttons = Buttons(15f, 548f, 50f, 52f, 8f),
            oct = Well(95f, 720f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(16f, 548f, 358f, 232f), keyWidth = 40f,
            displayWidth = 366f, displayHeight = 207f)
        else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 20f, 66f, 404f,
            knobRow = PRect(440f, 30f, 384f, 67f), knob = 44f,
            setSwitch = PRect(512f, 98f, 240f, 30f),
            deckSwitch = PRect(532f, 132f, 200f, 34f),
            deck = PRect(436f, 170f, 404f, 210f),
            buttons = Buttons(440f, 176f, 56f, 46f, 6f),
            oct = Well(532f, 304f, 200f, 46f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(440f, 176f, 384f, 186f), keyWidth = 40f,
            displayWidth = 404f, displayHeight = 229f)
    }

    /** Readable knob label height in dp (bold hardware labels >= 10 dp compact, >= 11.5 dp normal). */
    fun knobLabelHeight(size: Float): Float =
        if (size >= 34f) max(11.5f, Math.round(size * 0.24f).toFloat())
        else max(10f, Math.round(size * 0.25f).toFloat())

    /** the knob's cell: label above, the knob, room for its shadow (Knob.dc.html: size + 28 wide) */
    fun knobCell(size: Float): PSize {
        val lf = knobLabelHeight(size)
        return PSize(size + 28, lf + 6 + size + 6)
    }

    // ---------------------------------------------------------------- Workstation Desktop Mode (Lote 2B)

    const val MAX_KEYBED_HEIGHT_RATIO = 0.40f

    enum class ConsoleAction(val legend: String, val spoken: String) {
        HELP("HELP", "Help overlay"),
        PANIC("PANIC", "MIDI panic all notes off"),
        PRESETS("PRST", "Open preset browser"),
    }

    sealed class ConsoleTarget {
        data class Label(val label: PanelLabel) : ConsoleTarget()
        data class Action(val action: ConsoleAction) : ConsoleTarget()
    }

    data class ConsoleButtonSlot(
        val target: ConsoleTarget,
        val rect: PRect,
        val radius: Float,
        val font: Float,
    )

    /**
     * Single Default Workstation Desktop Mode geometry:
     * - Center-top 4:3 (480x360) scaled LCD clamped inside [displayBay]
     * - 8 simultaneous rotary knobs directly BELOW the screen ([paramKnobs]: K1..K8 or MACROS 1-8)
     * - Always-accessible Master/Nav knobs ([navKnobs]: MASTER, SELECT, PRESETS, ALGORITHM) + [quickNav]
     * - Quick engine switcher ([engineSwitcher]), direct part buttons ([partButtons]: T1..T4),
     *   performance controls ([perfButtons]: LATCH, TAP, MUTATE, UNDO), complete console strip, OCT well,
     *   left wheel bay, horizontal [ribbonStrip] directly above [keybed], and <= 40% vertical height keybed.
     */
    data class Workstation(
        val kind: Kind,
        val status: Status?,
        val grabber: PRect?,
        val displayBay: PRect,
        val display: PRect,
        val displayScale: Float,
        val navKnobs: List<PRect>,
        val paramKnobs: List<PRect>,
        val navKnobSize: Float,
        val paramKnobSize: Float,
        val bankSwitch: PRect,
        val quickNav: PRect,
        val engineSwitcher: PRect,
        val viewSwitcher: PRect,
        val surfaceSwitcher: PRect,
        val partButtons: List<PRect>,
        val perfButtons: List<PRect>,
        val consoleButtons: List<ConsoleButtonSlot>,
        val octWell: Well,
        val wheels: PRect,
        val ribbonStrip: PRect,
        val keybed: PRect,
        val keybedToggle: PRect,
        val keyWidth: Float?,
        val pageDots: Boolean = false,
        val utilityDeck: PRect? = null,
        val bankStepPrev: PRect? = null,
        val bankStepNext: PRect? = null,
        val leftBayRail: PRect? = null,
        val rightBayRail: PRect? = null,
        val hasWheelsAndKeybed: Boolean = true,
    ) {
        val octRect: PRect get() = PRect(octWell.x, octWell.y, octWell.width, octWell.height)
        val bottomGroupTop: Float
            get() = if (hasWheelsAndKeybed) {
                min(ribbonStrip.minY, min(wheels.minY, keybed.minY))
            } else {
                ribbonStrip.minY
            }
        val bottomGroupBottom: Float
            get() = if (hasWheelsAndKeybed) {
                max(keybed.maxY, max(wheels.maxY, ribbonStrip.maxY))
            } else {
                ribbonStrip.maxY
            }
        val bottomGroupHeight: Float get() = bottomGroupBottom - bottomGroupTop

        /** Named control bounding rectangles for pure-Kotlin collision and bounds verification. */
        fun namedControlRects(): List<Pair<String, PRect>> {
            val out = ArrayList<Pair<String, PRect>>(50)
            navKnobs.forEachIndexed { i, r -> out.add("navKnob-$i" to r) }
            paramKnobs.forEachIndexed { i, r -> out.add("paramKnob-$i" to r) }
            partButtons.forEachIndexed { i, r -> out.add("part-$i" to r) }
            perfButtons.forEachIndexed { i, r -> out.add("perf-$i" to r) }
            consoleButtons.forEachIndexed { i, b -> out.add("console-$i" to b.rect) }
            out.add("bankSwitch" to bankSwitch)
            bankStepPrev?.let { out.add("bankStepPrev" to it) }
            bankStepNext?.let { out.add("bankStepNext" to it) }
            out.add("quickNav" to quickNav)
            utilityDeck?.let { out.add("utilityDeck" to it) }
            out.add("engineSwitcher" to engineSwitcher)
            out.add("viewSwitcher" to viewSwitcher)
            out.add("surfaceSwitcher" to surfaceSwitcher)
            out.add("keybedToggle" to keybedToggle)
            out.add("octWell" to octRect)
            out.add("displayBay" to displayBay)
            out.add("ribbonStrip" to ribbonStrip)
            if (hasWheelsAndKeybed) {
                out.add("wheels" to wheels)
                out.add("keybed" to keybed)
            }
            return out
        }

        /** True when every control sits inside [kind].ref and no two controls overlap. */
        fun hasValidNonOverlappingLayout(eps: Float = 0.01f): Boolean {
            val rects = namedControlRects()
            for ((_, r) in rects) {
                if (r.minX < -eps || r.minY < -eps || r.maxX > kind.ref.w + eps || r.maxY > kind.ref.h + eps) {
                    return false
                }
            }
            for (i in rects.indices) {
                for (j in i + 1 until rects.size) {
                    val a = rects[i].second
                    val b = rects[j].second
                    val ox = min(a.maxX, b.maxX) - max(a.minX, b.minX)
                    val oy = min(a.maxY, b.maxY) - max(a.minY, b.minY)
                    if (ox > eps && oy > eps) return false
                }
            }
            return true
        }
    }

    /** True when the horizontal touch ribbon strip should be shown above the Workstation bottom surface. */
    fun shouldShowRibbonStrip(
        mode: HostKeybedMode,
        alwaysShowRibbon: Boolean,
        hideKeysAndWheels: Boolean = false,
    ): Boolean =
        hideKeysAndWheels || alwaysShowRibbon ||
            (mode != HostKeybedMode.PERF_PADS_4X4 &&
                mode != HostKeybedMode.STEP_STRIP_16 &&
                mode != HostKeybedMode.XYZ_3D)

    /**
     * Effective bottom surface rectangle in reference dp for [w] given [mode] and [alwaysShowRibbon].
     * When the ribbon strip is hidden, expands vertically into [Workstation.ribbonStrip] and the inter-bay gap
     * while preserving `keybed.x`, `keybed.w`, and `keybed.maxY`.
     */
    fun effectiveKeybedRect(w: Workstation, mode: HostKeybedMode, alwaysShowRibbon: Boolean): PRect {
        if (!w.hasWheelsAndKeybed) return PRect(0f, 0f, 0f, 0f)
        if (shouldShowRibbonStrip(mode, alwaysShowRibbon, hideKeysAndWheels = false)) return w.keybed
        val y = min(w.ribbonStrip.y, w.keybed.y)
        return PRect(w.keybed.x, y, w.keybed.w, w.keybed.maxY - y)
    }

    /** Computes the scaled LCD rectangle centered inside [bay], preserving [srcW]:[srcH] (default 480:360) and never exceeding [bay]. */
    fun workstationDisplayRect(
        bay: PRect,
        kind: Kind,
        displayScale: Float,
        srcW: Int = 480,
        srcH: Int = 360,
        displayBoost: Float = 1.0f,
    ): PRect {
        val scale = DisplayScalePrefs.sanitize(displayScale)
        val invalidOrEmptyShell = srcW <= 0 || srcH <= 0 || (srcW == 320 && srcH == 320)
        val effW = if (invalidOrEmptyShell) 480 else srcW
        val effH = if (invalidOrEmptyShell) 360 else srcH
        val sw = effW.toFloat()
        val sh = effH.toFloat()
        val tablet = kind == Kind.PAD_LANDSCAPE || kind == Kind.PAD_PORTRAIT
        val baseW = when {
            sw > sh -> if (tablet) 368f else 160f
            else -> if (tablet) 280f else 136f
        } * displayBoost
        val baseH = baseW * (sh / sw)
        val wantW = baseW * scale
        val wantH = baseH * scale
        val clamp = min(1f, min(bay.w / max(1f, wantW), bay.h / max(1f, wantH)))
        val w = wantW * clamp
        val h = wantH * clamp
        return PRect(bay.x + (bay.w - w) / 2f, bay.y + (bay.h - h) / 2f, w, h)
    }

    private fun grid2x2(x0: Float, y0: Float, gapX: Float, gapY: Float, cell: PSize): List<PRect> =
        (0 until 4).map { idx ->
            val col = idx % 2
            val row = idx / 2
            PRect(x0 + col * (cell.w + gapX), y0 + row * (cell.h + gapY), cell.w, cell.h)
        }

    private fun row4(x0: Float, y0: Float, totalW: Float, cell: PSize): List<PRect> {
        val gap = (totalW - 4f * cell.w) / 3f
        return (0 until 4).map { idx ->
            PRect(x0 + idx * (cell.w + gap), y0, cell.w, cell.h)
        }
    }

    private fun row8(x0: Float, y0: Float, totalW: Float, cell: PSize): List<PRect> {
        val gap = (totalW - 8f * cell.w) / 7f
        return (0 until 8).map { idx ->
            PRect(x0 + idx * (cell.w + gap), y0, cell.w, cell.h)
        }
    }

    private fun row4Rects(x0: Float, y0: Float, totalW: Float, itemW: Float, itemH: Float): List<PRect> {
        val gap = (totalW - 4f * itemW) / 3f
        return (0 until 4).map { idx ->
            PRect(x0 + idx * (itemW + gap), y0, itemW, itemH)
        }
    }

    private fun slot(label: PanelLabel, x: Float, y: Float, w: Float, h: Float): ConsoleButtonSlot =
        ConsoleButtonSlot(ConsoleTarget.Label(label), PRect(x, y, w, h), radius = min(11f, h * 0.22f), font = max(9f, min(13f, h * 0.24f)))

    private fun actionSlot(action: ConsoleAction, x: Float, y: Float, w: Float, h: Float): ConsoleButtonSlot =
        ConsoleButtonSlot(ConsoleTarget.Action(action), PRect(x, y, w, h), radius = min(11f, h * 0.22f), font = max(9f, min(13f, h * 0.24f)))

    /**
     * Computes an OLED flank rail inside [bay] to the left or right of [display].
     * When [forceKeep] is true (`HIDE KB` active), the rail scales compactly instead of disappearing.
     */
    private fun computeBayRail(
        bay: PRect,
        display: PRect,
        isLeft: Boolean,
        maxRailW: Float,
        minSpace: Float = 36f,
        forceKeep: Boolean = false,
    ): PRect? {
        val space = if (isLeft) display.minX - bay.minX else bay.maxX - display.maxX
        if (!forceKeep && space < minSpace) return null
        val railW = if (forceKeep) max(26f, min(maxRailW, space - 4f)) else min(maxRailW, space - 4f)
        val railX = if (isLeft) bay.x + 2f else max(display.maxX + 2f, bay.maxX - railW - 2f)
        return PRect(railX, bay.y + 4f, railW, bay.h - 8f)
    }

    /** Reserves symmetric left/right flank rail strips inside [bay] before sizing the LCD. */
    private fun bayInnerForRails(bay: PRect, railReserve: Float): PRect =
        PRect(bay.x + railReserve, bay.y, max(40f, bay.w - 2f * railReserve), bay.h)

    fun workstation(
        k: Kind,
        displayScale: Float = DisplayScalePrefs.DEFAULT,
        srcW: Int = 480,
        srcH: Int = 360,
        hideKeysAndWheels: Boolean = false,
    ): Workstation {
        val scale = DisplayScalePrefs.sanitize(displayScale)
        return when (k) {
            Kind.PAD_LANDSCAPE -> {
                if (hideKeysAndWheels) {
                    val bay = PRect(262f, 46f, 670f, 540f)
                    val disp = workstationDisplayRect(bayInnerForRails(bay, 48f), k, scale, srcW, srcH, displayBoost = 1.25f)
                    val navKnobSize = 60f
                    val paramKnobSize = 54f
                    val navCell = knobCell(navKnobSize)
                    val paramCell = knobCell(paramKnobSize)
                    val navKnobs = grid2x2(36f, 92f, 24f, 4f, navCell)
                    val paramKnobs = row8(262f, 630f, 670f, paramCell)
                    val leftModeLabels = listOf(
                        PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO,
                        PanelLabel.FX, PanelLabel.ARP, PanelLabel.SEQ,
                        PanelLabel.SEL, PanelLabel.SAVE, PanelLabel.GLO,
                    )
                    val console = ArrayList<ConsoleButtonSlot>(15)
                    leftModeLabels.forEachIndexed { idx, lbl ->
                        val col = idx % 3
                        val row = idx / 3
                        console.add(slot(lbl, 24f + col * 76f, 278f + row * 72f, 72f, 66f))
                    }
                    console.add(slot(PanelLabel.HOME, 946f, 268f, 108f, 66f))
                    console.add(actionSlot(ConsoleAction.HELP, 1062f, 268f, 108f, 66f))
                    console.add(slot(PanelLabel.PLAY, 946f, 344f, 108f, 64f))
                    console.add(slot(PanelLabel.REC, 1062f, 344f, 108f, 64f))
                    console.add(actionSlot(ConsoleAction.PRESETS, 946f, 418f, 108f, 64f))
                    console.add(actionSlot(ConsoleAction.PANIC, 1062f, 418f, 108f, 64f))

                    val partButtons = row4Rects(946f, 100f, 224f, 52f, 44f)
                    val perfButtons = listOf(
                        PRect(946f, 152f, 108f, 50f),
                        PRect(1062f, 152f, 108f, 50f),
                        PRect(946f, 208f, 108f, 50f),
                        PRect(1062f, 208f, 108f, 50f),
                    )
                    return Workstation(
                        kind = k,
                        status = padStatus.copy(y = 14f, margin = 24f),
                        grabber = null,
                        displayBay = bay,
                        display = disp,
                        displayScale = scale,
                        navKnobs = navKnobs,
                        paramKnobs = paramKnobs,
                        navKnobSize = navKnobSize,
                        paramKnobSize = paramKnobSize,
                        bankSwitch = PRect(462f, 592f, 270f, 28f),
                        quickNav = PRect(24f, 46f, 224f, 40f),
                        engineSwitcher = PRect(946f, 46f, 224f, 46f),
                        viewSwitcher = PRect(946f, 544f, 118f, 38f),
                        surfaceSwitcher = PRect(946f, 590f, 224f, 38f),
                        partButtons = partButtons,
                        perfButtons = perfButtons,
                        consoleButtons = console,
                        octWell = Well(24f, 594f, 224f, 54f, 4f, 6f, 13f, 9f, 13f),
                        wheels = PRect(24f, 582f, 0f, 0f),
                        ribbonStrip = PRect(24f, 736f, 1146f, 80f),
                        keybed = PRect(24f, 816f, 0f, 0f),
                        keybedToggle = PRect(1068f, 544f, 102f, 38f),
                        keyWidth = null,
                        pageDots = false,
                        utilityDeck = PRect(24f, 498f, 224f, 86f),
                        bankStepPrev = PRect(412f, 592f, 44f, 28f),
                        bankStepNext = PRect(738f, 592f, 44f, 28f),
                        leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 53f, minSpace = 30f, forceKeep = true),
                        rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 53f, minSpace = 30f, forceKeep = true),
                        hasWheelsAndKeybed = false,
                    )
                }
                val bay = PRect(262f, 46f, 670f, 422f)
                val disp = workstationDisplayRect(bay, k, scale, srcW, srcH)
                val navKnobSize = 52f
                val paramKnobSize = 46f
                val navCell = knobCell(navKnobSize)
                val paramCell = knobCell(paramKnobSize)
                val navKnobs = grid2x2(44f, 86f, 24f, 2f, navCell)
                val paramKnobs = row8(262f, 500f, 670f, paramCell)
                val leftModeLabels = listOf(
                    PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO,
                    PanelLabel.FX, PanelLabel.ARP, PanelLabel.SEQ,
                    PanelLabel.SEL, PanelLabel.SAVE, PanelLabel.GLO,
                )
                val console = ArrayList<ConsoleButtonSlot>(15)
                leftModeLabels.forEachIndexed { idx, lbl ->
                    val col = idx % 3
                    val row = idx / 3
                    console.add(slot(lbl, 24f + col * 76f, 244f + row * 66f, 72f, 60f))
                }
                console.add(slot(PanelLabel.HOME, 946f, 254f, 108f, 60f))
                console.add(actionSlot(ConsoleAction.HELP, 1062f, 254f, 108f, 60f))
                console.add(slot(PanelLabel.PLAY, 946f, 322f, 108f, 60f))
                console.add(slot(PanelLabel.REC, 1062f, 322f, 108f, 60f))
                console.add(actionSlot(ConsoleAction.PRESETS, 946f, 390f, 108f, 60f))
                console.add(actionSlot(ConsoleAction.PANIC, 1062f, 390f, 108f, 60f))

                val partButtons = row4Rects(946f, 98f, 224f, 52f, 38f)
                val perfButtons = listOf(
                    PRect(946f, 144f, 108f, 44f),  // LATCH
                    PRect(1062f, 144f, 108f, 44f), // TAP
                    PRect(946f, 194f, 108f, 44f),  // MUTATE
                    PRect(1062f, 194f, 108f, 44f), // UNDO
                )

                Workstation(
                    kind = k,
                    status = padStatus.copy(y = 14f, margin = 24f),
                    grabber = null,
                    displayBay = bay,
                    display = disp,
                    displayScale = scale,
                    navKnobs = navKnobs,
                    paramKnobs = paramKnobs,
                    navKnobSize = navKnobSize,
                    paramKnobSize = paramKnobSize,
                    bankSwitch = PRect(462f, 472f, 270f, 24f),
                    quickNav = PRect(24f, 44f, 224f, 38f),
                    engineSwitcher = PRect(946f, 48f, 224f, 42f),
                    viewSwitcher = PRect(946f, 494f, 118f, 32f),
                    surfaceSwitcher = PRect(946f, 532f, 224f, 34f),
                    partButtons = partButtons,
                    perfButtons = perfButtons,
                    consoleButtons = console,
                    octWell = Well(24f, 512f, 224f, 46f, 4f, 6f, 13f, 9f, 13f),
                    wheels = PRect(24f, 582f, 108f, 234f),
                    ribbonStrip = PRect(144f, 580f, 1026f, 48f),
                    keybed = PRect(144f, 634f, 1026f, 182f),
                    keybedToggle = PRect(1068f, 494f, 102f, 32f),
                    keyWidth = null,
                    pageDots = false,
                    utilityDeck = PRect(24f, 444f, 224f, 62f),
                    bankStepPrev = PRect(412f, 471f, 44f, 25f),
                    bankStepNext = PRect(738f, 471f, 44f, 25f),
                    leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 53f),
                    rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 53f),
                )
            }

            Kind.PAD_PORTRAIT -> {
                if (hideKeysAndWheels) {
                    val bay = PRect(28f, 60f, 778f, 576f)
                    val disp = workstationDisplayRect(bayInnerForRails(bay, 60f), k, scale, srcW, srcH, displayBoost = 1.25f)
                    val navKnobSize = 58f
                    val paramKnobSize = 64f
                    val navCell = knobCell(navKnobSize)
                    val paramCell = knobCell(paramKnobSize)
                    val navKnobs = grid2x2(40f, 790f, 18f, 4f, navCell)
                    val paramKnobs = row8(28f, 690f, 778f, paramCell)
                    val row0Labels = listOf(
                        PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO, PanelLabel.FX,
                        PanelLabel.ARP, PanelLabel.SEQ, PanelLabel.SEL,
                    )
                    val row1Targets = listOf(
                        ConsoleTarget.Label(PanelLabel.SAVE),
                        ConsoleTarget.Label(PanelLabel.GLO),
                        ConsoleTarget.Label(PanelLabel.HOME),
                        ConsoleTarget.Label(PanelLabel.PLAY),
                        ConsoleTarget.Label(PanelLabel.REC),
                        ConsoleTarget.Action(ConsoleAction.HELP),
                        ConsoleTarget.Action(ConsoleAction.PRESETS),
                        ConsoleTarget.Action(ConsoleAction.PANIC),
                    )
                    val console = ArrayList<ConsoleButtonSlot>(15)
                    val bw0 = 74f
                    val gapX0 = (562f - 7f * bw0) / 6f
                    row0Labels.forEachIndexed { col, lbl ->
                        console.add(slot(lbl, 244f + col * (bw0 + gapX0), 842f, bw0, 56f))
                    }
                    val bw1 = 64f
                    val gapX1 = (562f - 8f * bw1) / 7f
                    row1Targets.forEachIndexed { col, t ->
                        val x = 244f + col * (bw1 + gapX1)
                        console.add(
                            when (t) {
                                is ConsoleTarget.Label -> slot(t.label, x, 904f, bw1, 56f)
                                is ConsoleTarget.Action -> actionSlot(t.action, x, 904f, bw1, 56f)
                            }
                        )
                    }

                    val partButtons = row4Rects(528f, 790f, 278f, 65f, 44f)
                    val perfButtons = row4Rects(244f, 972f, 562f, 134f, 48f)
                    return Workstation(
                        kind = k,
                        status = padStatus.copy(y = 24f, margin = 28f),
                        grabber = null,
                        displayBay = bay,
                        display = disp,
                        displayScale = scale,
                        navKnobs = navKnobs,
                        paramKnobs = paramKnobs,
                        navKnobSize = navKnobSize,
                        paramKnobSize = paramKnobSize,
                        bankSwitch = PRect(68f, 642f, 184f, 36f),
                        quickNav = PRect(300f, 642f, 216f, 38f),
                        engineSwitcher = PRect(244f, 790f, 276f, 44f),
                        viewSwitcher = PRect(28f, 1028f, 202f, 42f),
                        surfaceSwitcher = PRect(244f, 1028f, 420f, 42f),
                        partButtons = partButtons,
                        perfButtons = perfButtons,
                        consoleButtons = console,
                        octWell = Well(28f, 972f, 202f, 48f, 4f, 6f, 12f, 9f, 13f),
                        wheels = PRect(28f, 886f, 0f, 0f),
                        ribbonStrip = PRect(28f, 1090f, 778f, 86f),
                        keybed = PRect(28f, 1176f, 0f, 0f),
                        keybedToggle = PRect(672f, 1028f, 134f, 42f),
                        keyWidth = null,
                        pageDots = false,
                        utilityDeck = PRect(524f, 642f, 282f, 40f),
                        bankStepPrev = PRect(28f, 642f, 36f, 36f),
                        bankStepNext = PRect(256f, 642f, 36f, 36f),
                        leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 76f, minSpace = 36f, forceKeep = true),
                        rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 76f, minSpace = 36f, forceKeep = true),
                        hasWheelsAndKeybed = false,
                    )
                }
                val bay = PRect(28f, 60f, 778f, 444f)
                val disp = workstationDisplayRect(bay, k, scale, srcW, srcH)
                val navKnobSize = 52f
                val paramKnobSize = 54f
                val navCell = knobCell(navKnobSize)
                val paramCell = knobCell(paramKnobSize)
                val navKnobs = grid2x2(40f, 632f, 18f, 2f, navCell)
                val paramKnobs = row8(28f, 550f, 778f, paramCell)
                val row0Labels = listOf(
                    PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO, PanelLabel.FX,
                    PanelLabel.ARP, PanelLabel.SEQ, PanelLabel.SEL,
                )
                val row1Targets = listOf(
                    ConsoleTarget.Label(PanelLabel.SAVE),
                    ConsoleTarget.Label(PanelLabel.GLO),
                    ConsoleTarget.Label(PanelLabel.HOME),
                    ConsoleTarget.Label(PanelLabel.PLAY),
                    ConsoleTarget.Label(PanelLabel.REC),
                    ConsoleTarget.Action(ConsoleAction.HELP),
                    ConsoleTarget.Action(ConsoleAction.PRESETS),
                    ConsoleTarget.Action(ConsoleAction.PANIC),
                )
                val console = ArrayList<ConsoleButtonSlot>(15)
                val bw0 = 74f
                val gapX0 = (562f - 7f * bw0) / 6f
                row0Labels.forEachIndexed { col, lbl ->
                    console.add(slot(lbl, 244f + col * (bw0 + gapX0), 678f, bw0, 50f))
                }
                val bw1 = 64f
                val gapX1 = (562f - 8f * bw1) / 7f
                row1Targets.forEachIndexed { col, t ->
                    val x = 244f + col * (bw1 + gapX1)
                    console.add(
                        when (t) {
                            is ConsoleTarget.Label -> slot(t.label, x, 734f, bw1, 50f)
                            is ConsoleTarget.Action -> actionSlot(t.action, x, 734f, bw1, 50f)
                        }
                    )
                }

                val partButtons = row4Rects(528f, 632f, 278f, 65f, 38f)
                val perfButtons = row4Rects(244f, 792f, 562f, 134f, 42f)

                Workstation(
                    kind = k,
                    status = padStatus.copy(y = 24f, margin = 28f),
                    grabber = null,
                    displayBay = bay,
                    display = disp,
                    displayScale = scale,
                    navKnobs = navKnobs,
                    paramKnobs = paramKnobs,
                    navKnobSize = navKnobSize,
                    paramKnobSize = paramKnobSize,
                    bankSwitch = PRect(68f, 510f, 184f, 32f),
                    quickNav = PRect(300f, 508f, 216f, 36f),
                    engineSwitcher = PRect(244f, 632f, 276f, 38f),
                    viewSwitcher = PRect(28f, 844f, 202f, 34f),
                    surfaceSwitcher = PRect(244f, 844f, 420f, 34f),
                    partButtons = partButtons,
                    perfButtons = perfButtons,
                    consoleButtons = console,
                    octWell = Well(28f, 792f, 202f, 44f, 4f, 6f, 12f, 9f, 13f),
                    wheels = PRect(28f, 886f, 88f, 290f),
                    ribbonStrip = PRect(126f, 886f, 680f, 48f),
                    keybed = PRect(126f, 940f, 680f, 236f),
                    keybedToggle = PRect(672f, 844f, 134f, 34f),
                    keyWidth = null,
                    pageDots = false,
                    utilityDeck = PRect(524f, 508f, 282f, 36f),
                    bankStepPrev = PRect(28f, 510f, 36f, 32f),
                    bankStepNext = PRect(256f, 510f, 36f, 32f),
                    leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 76f),
                    rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 76f),
                )
            }

            Kind.PHONE_LANDSCAPE -> {
                if (hideKeysAndWheels) {
                    val bay = PRect(258f, 20f, 328f, 194f)
                    val disp = workstationDisplayRect(bayInnerForRails(bay, 42f), k, scale, srcW, srcH, displayBoost = 1.25f)
                    val navKnobSize = 28f
                    val paramKnobSize = 30f
                    val navCell = knobCell(navKnobSize)
                    val paramCell = knobCell(paramKnobSize)
                    val navKnobs = row4(12f, 46f, 236f, navCell)
                    val paramKnobs = row4(258f, 218f, 328f, paramCell) + row4(258f, 272f, 328f, paramCell)
                    val console = listOf(
                        slot(PanelLabel.PLAY, 130f, 140f, 56f, 40f),
                        slot(PanelLabel.REC, 190f, 140f, 56f, 40f),
                        slot(PanelLabel.HOME, 12f, 186f, 44f, 40f),
                        slot(PanelLabel.SAVE, 60f, 186f, 44f, 40f),
                        actionSlot(ConsoleAction.HELP, 108f, 186f, 44f, 40f),
                        actionSlot(ConsoleAction.PRESETS, 156f, 186f, 44f, 40f),
                        actionSlot(ConsoleAction.PANIC, 204f, 186f, 44f, 40f),
                        slot(PanelLabel.EDIT, 596f, 92f, 56f, 42f),
                        slot(PanelLabel.ENV, 656f, 92f, 56f, 42f),
                        slot(PanelLabel.LFO, 716f, 92f, 56f, 42f),
                        slot(PanelLabel.FX, 776f, 92f, 56f, 42f),
                        slot(PanelLabel.ARP, 596f, 140f, 56f, 42f),
                        slot(PanelLabel.SEQ, 656f, 140f, 56f, 42f),
                        slot(PanelLabel.SEL, 716f, 140f, 56f, 42f),
                        slot(PanelLabel.GLO, 776f, 140f, 56f, 42f),
                    )
                    val partButtons = row4Rects(12f, 234f, 236f, 56f, 40f)
                    val perfButtons = row4Rects(596f, 50f, 236f, 56f, 36f)
                    return Workstation(
                        kind = k,
                        status = null,
                        grabber = PRect(378f, 0f, 88f, 20f),
                        displayBay = bay,
                        display = disp,
                        displayScale = scale,
                        navKnobs = navKnobs,
                        paramKnobs = paramKnobs,
                        navKnobSize = navKnobSize,
                        paramKnobSize = paramKnobSize,
                        bankSwitch = PRect(625f, 20f, 178f, 24f),
                        quickNav = PRect(12f, 18f, 236f, 24f),
                        engineSwitcher = PRect(12f, 102f, 236f, 32f),
                        viewSwitcher = PRect(596f, 222f, 118f, 26f),
                        surfaceSwitcher = PRect(596f, 254f, 236f, 26f),
                        partButtons = partButtons,
                        perfButtons = perfButtons,
                        consoleButtons = console,
                        octWell = Well(12f, 140f, 114f, 40f, 3f, 4f, 10f, 7f, 10f),
                        wheels = PRect(12f, 246f, 0f, 0f),
                        ribbonStrip = PRect(12f, 332f, 820f, 52f),
                        keybed = PRect(12f, 384f, 0f, 0f),
                        keybedToggle = PRect(718f, 222f, 114f, 26f),
                        keyWidth = null,
                        pageDots = false,
                        utilityDeck = PRect(596f, 188f, 236f, 28f),
                        bankStepPrev = PRect(596f, 20f, 26f, 24f),
                        bankStepNext = PRect(806f, 20f, 26f, 24f),
                        leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 68f, minSpace = 34f, forceKeep = true),
                        rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 68f, minSpace = 34f, forceKeep = true),
                        hasWheelsAndKeybed = false,
                    )
                }
                val bay = PRect(258f, 20f, 328f, 126f)
                val disp = workstationDisplayRect(bay, k, scale, srcW, srcH)
                val navKnobSize = 26f
                val paramKnobSize = 24f
                val navCell = knobCell(navKnobSize)
                val paramCell = knobCell(paramKnobSize)
                val navKnobs = row4(12f, 44f, 236f, navCell)
                val paramKnobs = row4(258f, 150f, 328f, paramCell) + row4(258f, 197f, 328f, paramCell)
                val console = listOf(
                    slot(PanelLabel.PLAY, 130f, 126f, 56f, 36f),
                    slot(PanelLabel.REC, 190f, 126f, 56f, 36f),
                    slot(PanelLabel.HOME, 12f, 166f, 44f, 36f),
                    slot(PanelLabel.SAVE, 60f, 166f, 44f, 36f),
                    actionSlot(ConsoleAction.HELP, 108f, 166f, 44f, 36f),
                    actionSlot(ConsoleAction.PRESETS, 156f, 166f, 44f, 36f),
                    actionSlot(ConsoleAction.PANIC, 204f, 166f, 44f, 36f),
                    slot(PanelLabel.EDIT, 596f, 84f, 56f, 38f),
                    slot(PanelLabel.ENV, 656f, 84f, 56f, 38f),
                    slot(PanelLabel.LFO, 716f, 84f, 56f, 38f),
                    slot(PanelLabel.FX, 776f, 84f, 56f, 38f),
                    slot(PanelLabel.ARP, 596f, 126f, 56f, 38f),
                    slot(PanelLabel.SEQ, 656f, 126f, 56f, 38f),
                    slot(PanelLabel.SEL, 716f, 126f, 56f, 38f),
                    slot(PanelLabel.GLO, 776f, 126f, 56f, 38f),
                )
                val partButtons = row4Rects(12f, 206f, 236f, 56f, 34f)
                val perfButtons = row4Rects(596f, 46f, 236f, 56f, 34f)

                Workstation(
                    kind = k,
                    status = null,
                    grabber = PRect(378f, 0f, 88f, 20f),
                    displayBay = bay,
                    display = disp,
                    displayScale = scale,
                    navKnobs = navKnobs,
                    paramKnobs = paramKnobs,
                    navKnobSize = navKnobSize,
                    paramKnobSize = paramKnobSize,
                    bankSwitch = PRect(625f, 20f, 178f, 22f),
                    quickNav = PRect(12f, 18f, 236f, 24f),
                    engineSwitcher = PRect(12f, 94f, 236f, 28f),
                    viewSwitcher = PRect(596f, 193f, 118f, 21f),
                    surfaceSwitcher = PRect(596f, 217f, 236f, 23f),
                    partButtons = partButtons,
                    perfButtons = perfButtons,
                    consoleButtons = console,
                    octWell = Well(12f, 126f, 114f, 36f, 3f, 4f, 10f, 7f, 10f),
                    wheels = PRect(12f, 246f, 64f, 138f),
                    ribbonStrip = PRect(84f, 246f, 748f, 28f),
                    keybed = PRect(84f, 278f, 748f, 106f),
                    keybedToggle = PRect(718f, 193f, 114f, 21f),
                    keyWidth = null,
                    pageDots = false,
                    utilityDeck = PRect(596f, 168f, 236f, 22f),
                    bankStepPrev = PRect(596f, 20f, 26f, 22f),
                    bankStepNext = PRect(806f, 20f, 26f, 22f),
                    leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 68f, minSpace = 44f),
                    rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 68f, minSpace = 44f),
                )
            }

            Kind.PHONE_PORTRAIT -> {
                if (hideKeysAndWheels) {
                    val bay = PRect(12f, 72f, 366f, 264f)
                    val disp = workstationDisplayRect(bayInnerForRails(bay, 44f), k, scale, srcW, srcH, displayBoost = 1.25f)
                    val navKnobSize = 28f
                    val paramKnobSize = 30f
                    val navCell = knobCell(navKnobSize)
                    val paramCell = knobCell(paramKnobSize)
                    val paramKnobs = row4(12f, 378f, 366f, paramCell) + row4(12f, 434f, 366f, paramCell)
                    val navKnobs = row4(12f, 492f, 366f, navCell)
                    val row0Labels = listOf(
                        PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO, PanelLabel.FX,
                        PanelLabel.ARP, PanelLabel.SEQ, PanelLabel.SEL, PanelLabel.GLO,
                    )
                    val console = ArrayList<ConsoleButtonSlot>(15)
                    val row0Gap = (366f - 8f * 42f) / 7f
                    row0Labels.forEachIndexed { i, lbl ->
                        console.add(slot(lbl, 12f + i * (42f + row0Gap), 626f, 42f, 34f))
                    }
                    val row1Targets = listOf(
                        ConsoleTarget.Label(PanelLabel.HOME),
                        ConsoleTarget.Label(PanelLabel.SAVE),
                        ConsoleTarget.Label(PanelLabel.PLAY),
                        ConsoleTarget.Label(PanelLabel.REC),
                        ConsoleTarget.Action(ConsoleAction.HELP),
                        ConsoleTarget.Action(ConsoleAction.PRESETS),
                        ConsoleTarget.Action(ConsoleAction.PANIC),
                    )
                    row1Targets.forEachIndexed { i, t ->
                        val x = 12f + i * 40f
                        console.add(
                            when (t) {
                                is ConsoleTarget.Label -> slot(t.label, x, 666f, 36f, 34f)
                                is ConsoleTarget.Action -> actionSlot(t.action, x, 666f, 36f, 34f)
                            }
                        )
                    }
                    val partButtons = row4Rects(204f, 548f, 174f, 40f, 34f)
                    val perfButtons = row4Rects(12f, 588f, 366f, 87f, 32f)
                    return Workstation(
                        kind = k,
                        status = phoneStatus.copy(y = 36f),
                        grabber = null,
                        displayBay = bay,
                        display = disp,
                        displayScale = scale,
                        navKnobs = navKnobs,
                        paramKnobs = paramKnobs,
                        navKnobSize = navKnobSize,
                        paramKnobSize = paramKnobSize,
                        bankSwitch = PRect(41f, 342f, 122f, 30f),
                        quickNav = PRect(196f, 342f, 182f, 30f),
                        engineSwitcher = PRect(12f, 548f, 186f, 34f),
                        viewSwitcher = PRect(12f, 736f, 114f, 26f),
                        surfaceSwitcher = PRect(132f, 736f, 162f, 26f),
                        partButtons = partButtons,
                        perfButtons = perfButtons,
                        consoleButtons = console,
                        octWell = Well(292f, 666f, 86f, 34f, 3f, 3f, 9f, 6f, 9f),
                        wheels = PRect(12f, 634f, 0f, 0f),
                        ribbonStrip = PRect(12f, 772f, 366f, 58f),
                        keybed = PRect(12f, 830f, 0f, 0f),
                        keybedToggle = PRect(298f, 736f, 80f, 26f),
                        keyWidth = 38f,
                        pageDots = false,
                        utilityDeck = PRect(12f, 706f, 366f, 24f),
                        bankStepPrev = PRect(12f, 342f, 26f, 30f),
                        bankStepNext = PRect(166f, 342f, 26f, 30f),
                        leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 54f, minSpace = 34f, forceKeep = true),
                        rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 54f, minSpace = 34f, forceKeep = true),
                        hasWheelsAndKeybed = false,
                    )
                }
                val bay = PRect(12f, 72f, 366f, 188f)
                val disp = workstationDisplayRect(bay, k, scale, srcW, srcH)
                val navKnobSize = 24f
                val paramKnobSize = 24f
                val navCell = knobCell(navKnobSize)
                val paramCell = knobCell(paramKnobSize)
                val paramKnobs = row4(12f, 296f, 366f, paramCell) + row4(12f, 343f, 366f, paramCell)
                val navKnobs = row4(12f, 394f, 366f, navCell)
                val row0Labels = listOf(
                    PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO, PanelLabel.FX,
                    PanelLabel.ARP, PanelLabel.SEQ, PanelLabel.SEL, PanelLabel.GLO,
                )
                val console = ArrayList<ConsoleButtonSlot>(15)
                val row0Gap = (366f - 8f * 42f) / 7f
                row0Labels.forEachIndexed { i, lbl ->
                    console.add(slot(lbl, 12f + i * (42f + row0Gap), 512f, 42f, 32f))
                }
                val row1Targets = listOf(
                    ConsoleTarget.Label(PanelLabel.HOME),
                    ConsoleTarget.Label(PanelLabel.SAVE),
                    ConsoleTarget.Label(PanelLabel.PLAY),
                    ConsoleTarget.Label(PanelLabel.REC),
                    ConsoleTarget.Action(ConsoleAction.HELP),
                    ConsoleTarget.Action(ConsoleAction.PRESETS),
                    ConsoleTarget.Action(ConsoleAction.PANIC),
                )
                row1Targets.forEachIndexed { i, t ->
                    val x = 12f + i * 40f
                    console.add(
                        when (t) {
                            is ConsoleTarget.Label -> slot(t.label, x, 548f, 36f, 32f)
                            is ConsoleTarget.Action -> actionSlot(t.action, x, 548f, 36f, 32f)
                        }
                    )
                }
                val partButtons = row4Rects(204f, 445f, 174f, 40f, 30f)
                val perfButtons = row4Rects(12f, 481f, 366f, 87f, 28f)

                Workstation(
                    kind = k,
                    status = phoneStatus.copy(y = 36f),
                    grabber = null,
                    displayBay = bay,
                    display = disp,
                    displayScale = scale,
                    navKnobs = navKnobs,
                    paramKnobs = paramKnobs,
                    navKnobSize = navKnobSize,
                    paramKnobSize = paramKnobSize,
                    bankSwitch = PRect(41f, 264f, 122f, 28f),
                    quickNav = PRect(196f, 264f, 182f, 28f),
                    engineSwitcher = PRect(12f, 445f, 186f, 30f),
                    viewSwitcher = PRect(12f, 608f, 114f, 22f),
                    surfaceSwitcher = PRect(132f, 608f, 162f, 22f),
                    partButtons = partButtons,
                    perfButtons = perfButtons,
                    consoleButtons = console,
                    octWell = Well(292f, 548f, 86f, 32f, 3f, 3f, 9f, 6f, 9f),
                    wheels = PRect(12f, 634f, 48f, 196f),
                    ribbonStrip = PRect(66f, 634f, 312f, 30f),
                    keybed = PRect(66f, 668f, 312f, 162f),
                    keybedToggle = PRect(298f, 608f, 80f, 22f),
                    keyWidth = 38f,
                    pageDots = false,
                    utilityDeck = PRect(12f, 583f, 366f, 22f),
                    bankStepPrev = PRect(12f, 264f, 26f, 28f),
                    bankStepNext = PRect(166f, 264f, 26f, 28f),
                    leftBayRail = computeBayRail(bay, disp, isLeft = true, maxRailW = 54f, minSpace = 40f),
                    rightBayRail = computeBayRail(bay, disp, isLeft = false, maxRailW = 54f, minSpace = 40f),
                )
            }
        }
    }
}
