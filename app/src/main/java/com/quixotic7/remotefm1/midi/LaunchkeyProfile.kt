// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Plug & Play controller profile for Novation Launchkey 49 MK4 (v2.0):
//   - Encoders CC 21..28 -> Felucca Unleashed 8 Hardware Macros CC 56..63 (TIMB..PTCH)
//   - Transport buttons CC 115 (Play), CC 116 (Stop), CC 117 (Record) -> PanelLabel.PLAY / PanelLabel.REC
//   - Scene / Arp Snapshot triggers CC 104..107 -> Felucca Arp Snapshot recall CC 90 (slots 0..3)
//   - Keys, Pitch Bend (0xE0), Mod Wheel (CC 1), Sustain (CC 64), Poly Aftertouch (0xA0),
//     Channel Pressure (0xD0), Program Change (0xC0), and Chord/Arp output pass through intact.
//   - Non-Launchkey controllers or disabled auto-map pass every message through untouched.
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.MidiDesc
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.Theme
import kotlin.math.roundToInt

object LaunchkeyProfile {
    const val ENCODER_CC_START = 21
    const val ENCODER_CC_END = 28

    const val MACRO_CC_START = 56
    const val MACRO_CC_END = 63
    const val MACRO_CC_OFFSET = MACRO_CC_START - ENCODER_CC_START // +35

    const val CC_TRANSPORT_PLAY = 115
    const val CC_TRANSPORT_STOP = 116
    const val CC_TRANSPORT_REC = 117

    const val CC_SNAPSHOT_START = 104
    const val CC_SNAPSHOT_END = 107
    const val CC_FELUCCA_ARP_SNAPSHOT = 90

    val MACRO_NAMES = listOf("TIMB", "ENV", "FILT", "CHAR", "MOTN", "SPAC", "DRIV", "PTCH")

    private val LK_MK4_REGEX = Regex("(?:\\blk\\s*[-_]?\\s*mk\\s*4\\b|lkmk4)", RegexOption.IGNORE_CASE)

    enum class TransportAction { PLAY, STOP, RECORD }

    data class PanelButtonEvent(
        val label: PanelLabel,
        val down: Boolean,
        val transport: TransportAction,
    )

    /** Returns true when [deviceName] identifies a Novation Launchkey controller (e.g. "Launchkey MK4 49",
     *  "Launchkey MK4 MIDI", "LKMK4"). Case-insensitive. */
    fun isLaunchkey(deviceName: String): Boolean {
        val trimmed = deviceName.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.contains("launchkey", ignoreCase = true)) return true
        return LK_MK4_REGEX.containsMatchIn(trimmed)
    }

    /** Returns true when any advertised name in [desc] matches [isLaunchkey]. */
    fun isLaunchkey(desc: MidiDesc): Boolean =
        listOfNotNull(desc.name, desc.product, desc.usbName, desc.btName).any { isLaunchkey(it) }

    /** Maps Launchkey MK4 transport buttons (CC 115 Play, CC 116 Stop, CC 117 Record) to faceplate
     *  [PanelButtonEvent]s. Returns null when disabled, from another controller, or not a transport CC. */
    fun panelButtonFor(
        msg: ByteArray,
        enabled: Boolean = true,
        isLaunchkeySource: Boolean = true,
    ): PanelButtonEvent? {
        if (!enabled || !isLaunchkeySource || msg.size < 3) return null
        val status = msg[0].toInt() and 0xF0
        if (status != 0xB0) return null
        val cc = msg[1].toInt() and 0x7F
        val down = (msg[2].toInt() and 0x7F) >= 64
        return when (cc) {
            CC_TRANSPORT_PLAY -> PanelButtonEvent(PanelLabel.PLAY, down, TransportAction.PLAY)
            CC_TRANSPORT_STOP -> PanelButtonEvent(PanelLabel.PLAY, down, TransportAction.STOP)
            CC_TRANSPORT_REC -> PanelButtonEvent(PanelLabel.REC, down, TransportAction.RECORD)
            else -> null
        }
    }

    /** Returns the 0..7 macro index if [cc] is a Felucca macro CC (56..63), or null otherwise. */
    fun macroIndexForMacroCc(cc: Int): Int? =
        if (cc in MACRO_CC_START..MACRO_CC_END) cc - MACRO_CC_START else null

    /** Returns the 0..7 macro index if [cc] is a Launchkey encoder CC (21..28), or null otherwise. */
    fun macroIndexForEncoderCc(cc: Int): Int? =
        if (cc in ENCODER_CC_START..ENCODER_CC_END) cc - ENCODER_CC_START else null

    /** Returns the 0..3 Arp snapshot slot for a Launchkey scene/snapshot press (CC 104..107, value >= 64),
     *  or 0..7 for direct Felucca CC 90 recall (value 0..7), or null otherwise. */
    fun snapshotSlotFor(
        msg: ByteArray,
        enabled: Boolean = true,
        isLaunchkeySource: Boolean = true,
    ): Int? {
        if (!enabled || !isLaunchkeySource || msg.size < 3) return null
        if ((msg[0].toInt() and 0xF0) != 0xB0) return null
        val cc = msg[1].toInt() and 0x7F
        val value = msg[2].toInt() and 0x7F
        return when {
            cc in CC_SNAPSHOT_START..CC_SNAPSHOT_END && value >= 64 -> cc - CC_SNAPSHOT_START
            cc == CC_FELUCCA_ARP_SNAPSHOT && value in 0..7 -> value
            else -> null
        }
    }

    /** Translates one channel MIDI message from a controller into zero or more messages for the FM-1 engine.
     *  - When [enabled] is false or [isLaunchkeySource] is false, returns [msg] untouched.
     *  - Encoders CC 21..28 map to Felucca Hardware Macros CC 56..63 on the same MIDI channel.
     *  - Scene / Arp Snapshot CCs 104..107 map on press (value >= 64) to Felucca CC 90 slot 0..3 (release ignored).
     *  - Transport CCs 115..117 are consumed here (handled via [panelButtonFor]) so they do not leak into FM6 CCs.
     *  - Notes, Pitch Bend (0xE0), Mod Wheel (CC 1), Sustain (CC 64), Poly Aftertouch (0xA0), Channel Pressure (0xD0),
     *    Program Change (0xC0), direct CC 56..63, and all other channel messages pass directly through intact. */
    fun translate(
        msg: ByteArray,
        enabled: Boolean,
        isLaunchkeySource: Boolean,
    ): List<ByteArray> {
        if (!enabled || !isLaunchkeySource || msg.isEmpty()) return listOf(msg)
        val b0 = msg[0].toInt() and 0xFF
        val status = b0 and 0xF0
        val ch = b0 and 0x0F
        if (status != 0xB0 || msg.size < 3) return listOf(msg)

        val cc = msg[1].toInt() and 0x7F
        val value = msg[2].toInt() and 0x7F

        if (cc in ENCODER_CC_START..ENCODER_CC_END) {
            val macroCc = cc + MACRO_CC_OFFSET
            return listOf(byteArrayOf((0xB0 or ch).toByte(), macroCc.toByte(), value.toByte()))
        }

        if (cc in CC_SNAPSHOT_START..CC_SNAPSHOT_END) {
            return if (value >= 64) {
                val slot = cc - CC_SNAPSHOT_START
                listOf(byteArrayOf((0xB0 or ch).toByte(), CC_FELUCCA_ARP_SNAPSHOT.toByte(), slot.toByte()))
            } else {
                emptyList()
            }
        }

        if (cc == CC_TRANSPORT_PLAY || cc == CC_TRANSPORT_STOP || cc == CC_TRANSPORT_REC) {
            return emptyList()
        }

        return listOf(msg)
    }

    // ---------------------------------------------------------------- Novation Launchkey MK4 DAW Port SysEx

    const val MODEL_ID_MINI_MK4 = 0x13
    const val MODEL_ID_MK4 = 0x14

    const val SYSEX_CMD_LED = 0x01
    const val SYSEX_LED_SPEC_RGB = 0x43
    const val SYSEX_CMD_OLED = 0x04
    const val OLED_TARGET_STATIONARY = 0x20
    const val OLED_TARGET_TEMP = 0x21
    const val OLED_CFG_TWO_LINE_TRIGGER = 0x21
    const val OLED_MAX_LINE_CHARS = 16
    const val DAW_PAD_COUNT = 16

    /** DAW-mode pad MIDI note IDs: upper row (0..7) = 96..103, lower row (8..15) = 112..119. */
    val DAW_PAD_NOTE_IDS = intArrayOf(
        96, 97, 98, 99, 100, 101, 102, 103,
        112, 113, 114, 115, 116, 117, 118, 119,
    )

    private val TRACK_ACCENTS = listOf(
        Rgb.hex("#38BDF8")!!, // T1: Sky Cyan
        Rgb.hex("#FF7A2F")!!, // T2: Warm Orange
        Rgb.hex("#34D399")!!, // T3: Emerald Mint
        Rgb.hex("#C084FC")!!, // T4: Electric Violet
    )

    private val FX_PUNCH_ALERT = Rgb.hex("#FF3B30")!!

    enum class LaunchkeySurfaceMode(val label: String) {
        SCALE("SCALE"),
        DRUM("DRUM"),
        SMPL("SMPL"),
        FX("FX"),
        ARP("ARP"),
        WP("WP"),
        SKIFF("SKIFF"),
        KEYS("KEYS"),
    }

    /** 7-bit RGB color (`0..127` per channel) for Launchkey MK4 SysEx pad LEDs. */
    data class PadRgb7(val r: Int, val g: Int, val b: Int) {
        val r7: Int get() = r.coerceIn(0, 127)
        val g7: Int get() = g.coerceIn(0, 127)
        val b7: Int get() = b.coerceIn(0, 127)

        companion object {
            fun fromRgb(rgb: Rgb, brightness: Double = 1.0): PadRgb7 {
                val scale = brightness.coerceIn(0.0, 1.0)
                return PadRgb7(
                    r = (rgb.r * scale * 127.0).roundToInt().coerceIn(0, 127),
                    g = (rgb.g * scale * 127.0).roundToInt().coerceIn(0, 127),
                    b = (rgb.b * scale * 127.0).roundToInt().coerceIn(0, 127),
                )
            }
        }
    }

    /**
     * Detects the Launchkey MK4 SysEx model ID (`0x13` for Mini MK4, `0x14` for standard MK4 25/37/49/61).
     */
    fun dawModelId(vararg names: String?): Int {
        for (n in names) {
            if (!n.isNullOrBlank() && n.contains("mini", ignoreCase = true)) {
                return MODEL_ID_MINI_MK4
            }
        }
        return MODEL_ID_MK4
    }

    /** Overload resolving the MK4 SysEx model ID from all advertised [MidiDesc] strings. */
    fun dawModelId(desc: MidiDesc?): Int {
        if (desc == null) return MODEL_ID_MK4
        return dawModelId(
            desc.name,
            desc.product,
            desc.usbName,
            desc.btName,
            *desc.inputPorts.toTypedArray(),
            *desc.outputPorts.toTypedArray(),
        )
    }

    /** Launchkey MK4 DAW Mode enable handshake (`9F 0C 7F`). */
    fun enableDawMode(): ByteArray = byteArrayOf(0x9F.toByte(), 0x0C.toByte(), 0x7F.toByte())

    /** Launchkey MK4 DAW Mode disable handshake (`9F 0C 00`). */
    fun disableDawMode(): ByteArray = byteArrayOf(0x9F.toByte(), 0x0C.toByte(), 0x00.toByte())

    /** Maps logical pad index `0..15` to either DAW note ID (`96..103`, `112..119`) or sequential `0..15`. */
    fun padIdForIndex(index: Int, useDawNoteIds: Boolean = true): Int {
        val clamped = index.coerceIn(0, DAW_PAD_COUNT - 1)
        return if (useDawNoteIds) DAW_PAD_NOTE_IDS[clamped] else clamped
    }

    /**
     * Builds a single Launchkey MK4 RGB Pad SysEx packet:
     * `F0 00 20 29 02 <modelId> 01 43 <padId> <r7> <g7> <b7> F7`.
     */
    fun buildPadRgbSysEx(modelId: Int, padId: Int, r7: Int, g7: Int, b7: Int): ByteArray = byteArrayOf(
        0xF0.toByte(),
        0x00,
        0x20,
        0x29,
        0x02,
        (modelId and 0x7F).toByte(),
        SYSEX_CMD_LED.toByte(),
        SYSEX_LED_SPEC_RGB.toByte(),
        (padId and 0x7F).toByte(),
        r7.coerceIn(0, 127).toByte(),
        g7.coerceIn(0, 127).toByte(),
        b7.coerceIn(0, 127).toByte(),
        0xF7.toByte(),
    )

    fun buildPadRgbSysEx(modelId: Int, padId: Int, color: PadRgb7): ByteArray =
        buildPadRgbSysEx(modelId, padId, color.r7, color.g7, color.b7)

    private fun mixRgb(a: Rgb, b: Rgb, t: Double): Rgb {
        val w = t.coerceIn(0.0, 1.0)
        return Rgb.of(
            a.r + (b.r - a.r) * w,
            a.g + (b.g - a.g) * w,
            a.b + (b.b - a.b) * w,
        )
    }

    /**
     * Derives the 16 7-bit RGB pad colors dynamically from the active [theme] palette (`led`, `mark`, `body`, `key`),
     * active track (`0..3` -> `T1..T4`), and active [surfaceMode].
     */
    fun derivePadColors(
        theme: Theme,
        activeTrack: Int = 0,
        surfaceMode: LaunchkeySurfaceMode = LaunchkeySurfaceMode.SCALE,
        latchedFxMask: Int = 0,
    ): List<PadRgb7> {
        val track = activeTrack.coerceIn(0, 3)
        val trackAccent = TRACK_ACCENTS[track]
        val chassisTint = mixRgb(theme.key, theme.body, 0.45)
        val primaryLed = mixRgb(theme.led, trackAccent, 0.25)
        val markLed = mixRgb(theme.mark, trackAccent, 0.28)
        val rootHighlight = mixRgb(theme.mark, trackAccent, 0.38)
        val triadColor = mixRgb(mixRgb(theme.led, theme.mark, 0.30), trackAccent, 0.20)
        val scaleNoteColor = mixRgb(primaryLed, chassisTint, 0.16)

        val out = ArrayList<PadRgb7>(DAW_PAD_COUNT)
        for (i in 0 until DAW_PAD_COUNT) {
            val pair = when (surfaceMode) {
                LaunchkeySurfaceMode.SCALE -> when {
                    i == 0 || i == 7 -> rootHighlight to 1.0
                    i in 1..6 -> triadColor to 0.72
                    i == 8 || i == 15 -> rootHighlight to 0.95
                    else -> scaleNoteColor to 0.62
                }
                LaunchkeySurfaceMode.DRUM -> when {
                    i == 8 || i == 9 -> rootHighlight to 1.0
                    i == 10 || i == 11 -> mixRgb(theme.mark, theme.led, 0.45) to 0.86
                    i in 12..15 -> primaryLed to 0.78
                    i == track -> trackAccent to 0.96
                    else -> mixRgb(chassisTint, theme.led, 0.55) to if (i % 2 == 0) 0.72 else 0.54
                }
                LaunchkeySurfaceMode.SMPL -> when {
                    i == track -> rootHighlight to 1.0
                    i < 8 -> mixRgb(theme.led, trackAccent, 0.38) to 0.84
                    else -> mixRgb(theme.mark, chassisTint, 0.32) to 0.70
                }
                LaunchkeySurfaceMode.FX -> {
                    val latched = (latchedFxMask and (1 shl i)) != 0
                    when {
                        latched -> mixRgb(FX_PUNCH_ALERT, theme.mark, 0.35) to 1.0
                        i in 0..3 -> primaryLed to 0.86
                        i in 4..7 -> mixRgb(theme.mark, theme.led, 0.32) to 0.84
                        i in 8..11 -> mixRgb(theme.led, chassisTint, 0.28) to 0.68
                        else -> mixRgb(theme.mark, chassisTint, 0.24) to 0.76
                    }
                }
                LaunchkeySurfaceMode.ARP -> when {
                    i < 8 -> mixRgb(theme.led, trackAccent, 0.35) to (0.64 + (i % 4) * 0.09)
                    i == 8 + track -> rootHighlight to 0.98
                    else -> mixRgb(chassisTint, theme.mark, 0.52) to 0.64
                }
                LaunchkeySurfaceMode.WP -> when {
                    i < 8 -> mixRgb(theme.mark, theme.led, 0.40) to 0.78
                    i == 8 + track -> rootHighlight to 1.0
                    i in 8..11 -> primaryLed to 0.88
                    i == 12 -> mixRgb(chassisTint, theme.key, 0.50) to 0.40
                    else -> mixRgb(chassisTint, theme.led, 0.45) to 0.66
                }
                LaunchkeySurfaceMode.SKIFF -> when {
                    i == track -> trackAccent to 1.0
                    i % 4 == 0 -> rootHighlight to 0.92
                    else -> mixRgb(theme.led, chassisTint, 0.36) to 0.56
                }
                LaunchkeySurfaceMode.KEYS -> when {
                    i == track -> mixRgb(theme.led, trackAccent, 0.35) to 1.0
                    i in 0..3 -> mixRgb(chassisTint, theme.key, 0.55) to 0.36
                    i in 4..7 -> mixRgb(theme.mark, chassisTint, 0.32) to 0.64
                    i == 8 || i == 15 -> rootHighlight to 0.82
                    else -> mixRgb(theme.led, chassisTint, 0.45) to 0.50
                }
            }
            out.add(PadRgb7.fromRgb(pair.first, pair.second))
        }
        return out
    }

    /**
     * Builds the 16 SysEx packets lighting all 16 Launchkey MK4 pads from [theme], [activeTrack], and [surfaceMode].
     */
    fun buildPadSysExMessages(
        modelId: Int,
        theme: Theme,
        activeTrack: Int = 0,
        surfaceMode: LaunchkeySurfaceMode = LaunchkeySurfaceMode.SCALE,
        latchedFxMask: Int = 0,
        useDawNoteIds: Boolean = true,
    ): List<ByteArray> {
        val colors = derivePadColors(theme, activeTrack, surfaceMode, latchedFxMask)
        return colors.mapIndexed { idx, rgb7 ->
            buildPadRgbSysEx(modelId, padIdForIndex(idx, useDawNoteIds), rgb7)
        }
    }

    /**
     * Sanitizes text for the Launchkey MK4 OLED into 7-bit printable ASCII (`0x20..0x7E`),
     * safely truncated to at most [maxChars] characters.
     */
    fun sanitizeOledAscii(text: String, maxChars: Int = OLED_MAX_LINE_CHARS): String {
        val limit = maxChars.coerceAtLeast(0)
        if (limit == 0 || text.isEmpty()) return ""
        val sb = StringBuilder(minOf(text.length, limit))
        var prevSpace = false
        for (ch in text) {
            val mapped: Char? = when (ch) {
                '\u2212', '\u2013', '\u2014' -> '-'
                '\u00B7', '\u2022' -> '.'
                '\u00D7' -> 'x'
                '\n', '\r', '\t' -> ' '
                else -> if (ch.code in 0x20..0x7E) ch else ' '
            }
            if (mapped == ' ') {
                if (sb.isNotEmpty() && !prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else if (mapped != null) {
                sb.append(mapped)
                prevSpace = false
            }
            if (sb.length >= limit) break
        }
        return sb.toString().trimEnd().take(limit)
    }

    private fun buildOledSysEx(modelId: Int, target: Int, line1: String, line2: String): ByteArray {
        val clean1 = sanitizeOledAscii(line1)
        val clean2 = sanitizeOledAscii(line2)
        val out = ByteArray(9 + clean1.length + 1 + clean2.length + 1)
        out[0] = 0xF0.toByte()
        out[1] = 0x00
        out[2] = 0x20
        out[3] = 0x29
        out[4] = 0x02
        out[5] = (modelId and 0x7F).toByte()
        out[6] = SYSEX_CMD_OLED.toByte()
        out[7] = (target and 0x7F).toByte()
        out[8] = OLED_CFG_TWO_LINE_TRIGGER.toByte()
        var pos = 9
        for (i in clean1.indices) {
            out[pos++] = (clean1[i].code and 0x7F).toByte()
        }
        out[pos++] = 0x00
        for (i in clean2.indices) {
            out[pos++] = (clean2[i].code and 0x7F).toByte()
        }
        out[pos] = 0xF7.toByte()
        return out
    }

    /**
     * Builds the Launchkey MK4 stationary OLED display SysEx targeting `0x20` (`F0 00 20 29 02 <model> 04 20 <cfg> ... F7`).
     */
    fun buildOledStationary(modelId: Int, line1EngineAndTrack: String, line2PresetAndPage: String): ByteArray =
        buildOledSysEx(modelId, OLED_TARGET_STATIONARY, line1EngineAndTrack, line2PresetAndPage)

    /**
     * Builds the Launchkey MK4 global temporary parameter OLED display SysEx targeting `0x21`
     * (`F0 00 20 29 02 <model> 04 21 <cfg> ... F7`) when turning encoders or switching pages.
     */
    fun buildOledTempParam(modelId: Int, label: String, valueText: String): ByteArray =
        buildOledSysEx(modelId, OLED_TARGET_TEMP, label, valueText)
}
