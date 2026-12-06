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
}
