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
                setSwitch = PRect(115f, 523f, 160f, 32f),
                deckSwitch = PRect(95f, 565f, 200f, 36f),
                deck = PRect(0f, 605f, 390f, 196f),
                buttons = Buttons(15f, 611f, 50f, 48f, 8f),
                oct = Well(95f, 747f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
                keybed = PRect(16f, 611f, 358f, 186f), keyWidth = 40f,
                displayWidth = 340f, displayHeight = 255f)
            else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 36f, 32f, 340f,
                knobRow = PRect(404f, 30f, 410f, 67f), knob = 46f,
                setSwitch = PRect(529f, 98f, 160f, 30f),
                deckSwitch = PRect(509f, 132f, 200f, 34f),
                deck = PRect(396f, 170f, 448f, 210f),
                buttons = Buttons(399f, 176f, 61f, 46f, 8f),
                oct = Well(509f, 304f, 200f, 46f, 4f, 6f, 14f, 10f, 13f),
                keybed = PRect(404f, 176f, 420f, 186f), keyWidth = 40f,
                displayWidth = 340f, displayHeight = 255f)
        } else {
            if (!landscape) Controls(Kind.PHONE_PORTRAIT.ref, phoneStatus, null, 12f, 88f, 366f,
                knobRow = PRect(12f, 376f, 366f, 71f), knob = 50f,
                setSwitch = PRect(115f, 456f, 160f, 32f),
                deckSwitch = PRect(95f, 498f, 200f, 36f),
                deck = PRect(0f, 544f, 390f, 252f),
                buttons = Buttons(15f, 556f, 50f, 50f, 8f),
                oct = Well(95f, 724f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
                keybed = PRect(16f, 556f, 358f, 224f), keyWidth = 40f,
                displayWidth = 366f, displayHeight = 275f)
            else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 20f, 40f, 404f,
                knobRow = PRect(440f, 30f, 384f, 67f), knob = 44f,
                setSwitch = PRect(552f, 98f, 160f, 30f),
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
            setSwitch = PRect(115f, 523f, 160f, 32f),
            deckSwitch = PRect(95f, 565f, 200f, 36f),
            deck = PRect(0f, 605f, 390f, 196f),
            buttons = Buttons(15f, 611f, 50f, 48f, 8f),
            oct = Well(95f, 747f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(16f, 611f, 358f, 186f), keyWidth = 40f)
        else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 40f, 32f, 330f,
            knobRow = PRect(404f, 30f, 410f, 67f), knob = 46f,
            setSwitch = PRect(529f, 98f, 160f, 30f),
            deckSwitch = PRect(509f, 132f, 200f, 34f),
            deck = PRect(396f, 170f, 448f, 210f),
            buttons = Buttons(399f, 176f, 61f, 46f, 8f),
            oct = Well(509f, 304f, 200f, 46f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(404f, 176f, 420f, 186f), keyWidth = 40f)
    } else {
        if (!landscape) Controls(Kind.PHONE_PORTRAIT.ref, phoneStatus, null, 12f, 108f, 366f,
            knobRow = PRect(12f, 352f, 366f, 71f), knob = 50f,
            setSwitch = PRect(115f, 440f, 160f, 32f),
            deckSwitch = PRect(95f, 484f, 200f, 36f),
            deck = PRect(0f, 536f, 390f, 260f),
            buttons = Buttons(15f, 548f, 50f, 52f, 8f),
            oct = Well(95f, 720f, 200f, 48f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(16f, 548f, 358f, 232f), keyWidth = 40f,
            displayWidth = 366f, displayHeight = 207f)
        else Controls(Kind.PHONE_LANDSCAPE.ref, null, PRect(378f, 0f, 88f, 20f), 20f, 66f, 404f,
            knobRow = PRect(440f, 30f, 384f, 67f), knob = 44f,
            setSwitch = PRect(552f, 98f, 160f, 30f),
            deckSwitch = PRect(532f, 132f, 200f, 34f),
            deck = PRect(436f, 170f, 404f, 210f),
            buttons = Buttons(440f, 176f, 56f, 46f, 6f),
            oct = Well(532f, 304f, 200f, 46f, 4f, 6f, 14f, 10f, 13f),
            keybed = PRect(440f, 176f, 384f, 186f), keyWidth = 40f,
            displayWidth = 404f, displayHeight = 229f)
    }

    /** the knob's cell: label above, the knob, room for its shadow (Knob.dc.html: size + 28 wide) */
    fun knobCell(size: Float): PSize {
        val lf = max(9f, Math.round(size * 0.17f).toFloat())
        return PSize(size + 28, lf + 6 + size + 6)
    }

    // ---------------------------------------------------------------- Workstation Desktop Mode (Lote 2B)

    const val MAX_KEYBED_HEIGHT_RATIO = 0.40f

    enum class ConsoleAction(val legend: String, val spoken: String) {
        HELP("HELP", "Help overlay"),
        PANIC("PANIC", "MIDI panic all notes off"),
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
     * 8 simultaneous rotary knobs (4 left + 4 right, or 2x4 on phone portrait), direct engine/mode + 1-tap action
     * console strip, scaled center LCD clamped inside [displayBay], left wheel-bay reservation for Lote 4, and
     * <= 40% vertical height keybed.
     */
    data class Workstation(
        val kind: Kind,
        val status: Status?,
        val grabber: PRect?,
        val displayBay: PRect,
        val display: PRect,
        val displayScale: Float,
        val leftKnobs: List<PRect>,
        val rightKnobs: List<PRect>,
        val knobSize: Float,
        val bankSwitch: PRect,
        val quickNav: PRect,
        val consoleButtons: List<ConsoleButtonSlot>,
        val octWell: Well,
        val wheels: PRect,
        val keybed: PRect,
        val keyWidth: Float?,
        val pageDots: Boolean,
    ) {
        val octRect: PRect get() = PRect(octWell.x, octWell.y, octWell.width, octWell.height)
    }

    /** Computes the scaled LCD rectangle centered inside [bay], preserving [srcW]:[srcH] and never exceeding [bay]. */
    fun workstationDisplayRect(bay: PRect, kind: Kind, displayScale: Float, srcW: Int = 480, srcH: Int = 360): PRect {
        val scale = DisplayScalePrefs.sanitize(displayScale)
        val sw = max(1, srcW).toFloat()
        val sh = max(1, srcH).toFloat()
        val tablet = kind == Kind.PAD_LANDSCAPE || kind == Kind.PAD_PORTRAIT
        val baseW = when {
            sw > sh -> if (tablet) 320f else 160f
            else -> if (tablet) 240f else 136f
        }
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

    private fun slot(label: PanelLabel, x: Float, y: Float, w: Float, h: Float): ConsoleButtonSlot =
        ConsoleButtonSlot(ConsoleTarget.Label(label), PRect(x, y, w, h), radius = min(11f, h * 0.22f), font = max(9f, min(13f, h * 0.24f)))

    private fun actionSlot(action: ConsoleAction, x: Float, y: Float, w: Float, h: Float): ConsoleButtonSlot =
        ConsoleButtonSlot(ConsoleTarget.Action(action), PRect(x, y, w, h), radius = min(11f, h * 0.22f), font = max(9f, min(13f, h * 0.24f)))

    fun workstation(k: Kind, displayScale: Float = DisplayScalePrefs.DEFAULT, srcW: Int = 480, srcH: Int = 360): Workstation {
        val scale = DisplayScalePrefs.sanitize(displayScale)
        return when (k) {
            Kind.PAD_LANDSCAPE -> {
                val bay = PRect(276f, 58f, 642f, 446f)
                val knobSize = 60f
                val cell = knobCell(knobSize)
                val leftKnobs = grid2x2(44f, 94f, 20f, 6f, cell)
                val rightKnobs = grid2x2(942f, 94f, 20f, 6f, cell)
                val leftModeLabels = listOf(
                    PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO,
                    PanelLabel.FX, PanelLabel.ARP, PanelLabel.SEQ,
                    PanelLabel.SEL, PanelLabel.SAVE, PanelLabel.GLO,
                )
                val console = ArrayList<ConsoleButtonSlot>(15)
                leftModeLabels.forEachIndexed { idx, lbl ->
                    val col = idx % 3
                    val row = idx / 3
                    console.add(slot(lbl, 32f + col * 80f, 274f + row * 56f, 72f, 48f))
                }
                console.add(slot(PanelLabel.HOME, 930f, 274f, 112f, 68f))
                console.add(actionSlot(ConsoleAction.HELP, 1050f, 274f, 112f, 68f))
                console.add(slot(PanelLabel.PLAY, 930f, 352f, 112f, 68f))
                console.add(slot(PanelLabel.REC, 1050f, 352f, 112f, 68f))
                console.add(actionSlot(ConsoleAction.PANIC, 930f, 430f, 232f, 68f))

                Workstation(
                    kind = k,
                    status = padStatus.copy(y = 20f, margin = 32f),
                    grabber = null,
                    displayBay = bay,
                    display = workstationDisplayRect(bay, k, scale, srcW, srcH),
                    displayScale = scale,
                    leftKnobs = leftKnobs,
                    rightKnobs = rightKnobs,
                    knobSize = knobSize,
                    bankSwitch = PRect(32f, 58f, 232f, 30f),
                    quickNav = PRect(930f, 58f, 232f, 30f),
                    consoleButtons = console,
                    octWell = Well(32f, 444f, 232f, 54f, 5f, 6f, 14f, 10f, 14f),
                    wheels = PRect(32f, 514f, 108f, 276f),
                    keybed = PRect(152f, 514f, 1010f, 276f),
                    keyWidth = null,
                    pageDots = true,
                )
            }

            Kind.PAD_PORTRAIT -> {
                val bay = PRect(32f, 64f, 770f, 432f)
                val knobSize = 60f
                val cell = knobCell(knobSize)
                val gap = (770f - 8f * cell.w) / 7f
                val leftKnobs = (0 until 4).map { i -> PRect(32f + i * (cell.w + gap), 544f, cell.w, cell.h) }
                val rightKnobs = (4 until 8).map { i -> PRect(32f + i * (cell.w + gap), 544f, cell.w, cell.h) }
                val modeLabels = listOf(
                    PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO, PanelLabel.FX, PanelLabel.ARP,
                    PanelLabel.SEQ, PanelLabel.SEL, PanelLabel.SAVE, PanelLabel.GLO, PanelLabel.HOME,
                )
                val console = ArrayList<ConsoleButtonSlot>(14)
                console.add(actionSlot(ConsoleAction.HELP, 32f, 702f, 102f, 50f))
                console.add(actionSlot(ConsoleAction.PANIC, 142f, 702f, 102f, 50f))
                console.add(slot(PanelLabel.PLAY, 32f, 760f, 102f, 50f))
                console.add(slot(PanelLabel.REC, 142f, 760f, 102f, 50f))
                modeLabels.forEachIndexed { idx, lbl ->
                    val col = idx % 5
                    val row = idx / 5
                    console.add(slot(lbl, 260f + col * 110f, 642f + row * 88f, 102f, 80f))
                }

                Workstation(
                    kind = k,
                    status = padStatus.copy(y = 26f, margin = 32f),
                    grabber = null,
                    displayBay = bay,
                    display = workstationDisplayRect(bay, k, scale, srcW, srcH),
                    displayScale = scale,
                    leftKnobs = leftKnobs,
                    rightKnobs = rightKnobs,
                    knobSize = knobSize,
                    bankSwitch = PRect(32f, 504f, 260f, 32f),
                    quickNav = PRect(304f, 504f, 498f, 32f),
                    consoleButtons = console,
                    octWell = Well(32f, 642f, 212f, 52f, 5f, 6f, 14f, 10f, 14f),
                    wheels = PRect(32f, 824f, 88f, 326f),
                    keybed = PRect(130f, 824f, 672f, 326f),
                    keyWidth = null,
                    pageDots = true,
                )
            }

            Kind.PHONE_LANDSCAPE -> {
                val bay = PRect(276f, 22f, 292f, 212f)
                val knobSize = 34f
                val cell = knobCell(knobSize)
                val leftKnobs = row4(16f, 48f, 252f, cell)
                val rightKnobs = row4(576f, 48f, 252f, cell)
                val console = listOf(
                    actionSlot(ConsoleAction.HELP, 144f, 112f, 60f, 46f),
                    actionSlot(ConsoleAction.PANIC, 208f, 112f, 60f, 46f),
                    slot(PanelLabel.PLAY, 16f, 166f, 60f, 46f),
                    slot(PanelLabel.REC, 80f, 166f, 60f, 46f),
                    slot(PanelLabel.HOME, 144f, 166f, 60f, 46f),
                    slot(PanelLabel.SAVE, 208f, 166f, 60f, 46f),
                    slot(PanelLabel.EDIT, 576f, 112f, 60f, 46f),
                    slot(PanelLabel.ENV, 640f, 112f, 60f, 46f),
                    slot(PanelLabel.LFO, 704f, 112f, 60f, 46f),
                    slot(PanelLabel.FX, 768f, 112f, 60f, 46f),
                    slot(PanelLabel.ARP, 576f, 166f, 60f, 46f),
                    slot(PanelLabel.SEQ, 640f, 166f, 60f, 46f),
                    slot(PanelLabel.SEL, 704f, 166f, 60f, 46f),
                    slot(PanelLabel.GLO, 768f, 166f, 60f, 46f),
                )

                Workstation(
                    kind = k,
                    status = null,
                    grabber = PRect(378f, 0f, 88f, 20f),
                    displayBay = bay,
                    display = workstationDisplayRect(bay, k, scale, srcW, srcH),
                    displayScale = scale,
                    leftKnobs = leftKnobs,
                    rightKnobs = rightKnobs,
                    knobSize = knobSize,
                    bankSwitch = PRect(16f, 20f, 252f, 24f),
                    quickNav = PRect(576f, 20f, 252f, 24f),
                    consoleButtons = console,
                    octWell = Well(16f, 112f, 124f, 46f, 3f, 4f, 11f, 8f, 11f),
                    wheels = PRect(16f, 240f, 64f, 142f),
                    keybed = PRect(88f, 240f, 740f, 142f),
                    keyWidth = null,
                    pageDots = false,
                )
            }

            Kind.PHONE_PORTRAIT -> {
                val bay = PRect(12f, 82f, 366f, 232f)
                val knobSize = 34f
                val cell = knobCell(knobSize)
                val leftKnobs = row4(12f, 352f, 366f, cell)
                val rightKnobs = row4(12f, 413f, 366f, cell)
                val row0Labels = listOf(
                    PanelLabel.EDIT, PanelLabel.ENV, PanelLabel.LFO, PanelLabel.FX,
                    PanelLabel.ARP, PanelLabel.SEQ, PanelLabel.SEL, PanelLabel.GLO,
                )
                val console = ArrayList<ConsoleButtonSlot>(14)
                val row0Gap = (366f - 8f * 42f) / 7f
                row0Labels.forEachIndexed { i, lbl ->
                    console.add(slot(lbl, 12f + i * (42f + row0Gap), 474f, 42f, 44f))
                }
                val row1Targets = listOf(
                    ConsoleTarget.Label(PanelLabel.HOME),
                    ConsoleTarget.Label(PanelLabel.SAVE),
                    ConsoleTarget.Label(PanelLabel.PLAY),
                    ConsoleTarget.Label(PanelLabel.REC),
                    ConsoleTarget.Action(ConsoleAction.HELP),
                    ConsoleTarget.Action(ConsoleAction.PANIC),
                )
                row1Targets.forEachIndexed { i, t ->
                    val x = 12f + i * 46f
                    console.add(
                        when (t) {
                            is ConsoleTarget.Label -> slot(t.label, x, 524f, 42f, 46f)
                            is ConsoleTarget.Action -> actionSlot(t.action, x, 524f, 42f, 46f)
                        }
                    )
                }

                Workstation(
                    kind = k,
                    status = phoneStatus.copy(y = 44f),
                    grabber = null,
                    displayBay = bay,
                    display = workstationDisplayRect(bay, k, scale, srcW, srcH),
                    displayScale = scale,
                    leftKnobs = leftKnobs,
                    rightKnobs = rightKnobs,
                    knobSize = knobSize,
                    bankSwitch = PRect(12f, 320f, 176f, 28f),
                    quickNav = PRect(194f, 320f, 184f, 28f),
                    consoleButtons = console,
                    octWell = Well(288f, 524f, 90f, 46f, 3f, 3f, 11f, 8f, 10f),
                    wheels = PRect(12f, 584f, 48f, 220f),
                    keybed = PRect(66f, 584f, 312f, 220f),
                    keyWidth = 38f,
                    pageDots = true,
                )
            }
        }
    }
}
