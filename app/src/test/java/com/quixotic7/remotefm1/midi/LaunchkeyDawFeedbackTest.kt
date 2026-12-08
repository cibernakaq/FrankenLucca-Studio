// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.MidiDesc
import com.quixotic7.remotefm1.midi.LaunchkeyProfile.LaunchkeySurfaceMode
import com.quixotic7.remotefm1.ui.theme.Theme
import com.quixotic7.remotefm1.ui.theme.ThemeTokens
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LaunchkeyDawFeedbackTest {

    private fun loadTheme(name: String): Theme {
        val file = listOf(
            File("src/main/assets/tokens.json"),
            File("app/src/main/assets/tokens.json"),
        ).firstOrNull { it.isFile }
        val json = file?.readText() ?: TEST_TOKENS_JSON
        val tokens = ThemeTokens(json)
        return tokens.presets.first { it.name == name }
    }

    private fun assertValidNovationSysEx(pkt: ByteArray, expectedModelId: Int) {
        assertTrue("SysEx packet too short: ${pkt.size}", pkt.size >= 8)
        assertEquals(0xF0.toByte(), pkt[0])
        assertEquals(0x00.toByte(), pkt[1])
        assertEquals(0x20.toByte(), pkt[2])
        assertEquals(0x29.toByte(), pkt[3])
        assertEquals(0x02.toByte(), pkt[4])
        assertEquals(expectedModelId.toByte(), pkt[5])
        assertEquals(0xF7.toByte(), pkt[pkt.lastIndex])
        for (i in 1 until pkt.lastIndex) {
            val v = pkt[i].toInt() and 0xFF
            assertTrue("Byte at index $i is >= 0x80 (0x${v.toString(16)})", v < 0x80)
        }
    }

    private class FakeDawTransport : LaunchkeyDawTransport {
        var candidatesList: List<DawPortCandidate> = emptyList()
        var onChanged: (() -> Unit)? = null
        var openResult = true
        val sent = ArrayList<ByteArray>()
        var openCount = 0
        var closeCount = 0
        var stopped = false

        override fun start(onDevicesChanged: () -> Unit) {
            onChanged = onDevicesChanged
            stopped = false
        }

        override fun stop() {
            stopped = true
            onChanged = null
        }

        override fun candidates(): List<DawPortCandidate> = candidatesList

        override fun open(port: DawPortCandidate, onOpened: (Boolean) -> Unit) {
            openCount++
            onOpened(openResult)
        }

        override fun close() {
            closeCount++
        }

        override fun send(bytes: ByteArray): Boolean {
            sent.add(bytes.copyOf())
            return true
        }
    }

    @Test
    fun selectsCorrectMk4VsMiniModelId() {
        assertEquals(0x14, LaunchkeyProfile.dawModelId("Launchkey MK4 49"))
        assertEquals(0x14, LaunchkeyProfile.dawModelId("Launchkey MK4 25 DAW"))
        assertEquals(0x14, LaunchkeyProfile.dawModelId("Launchkey 37 MK4"))
        assertEquals(0x14, LaunchkeyProfile.dawModelId("Launchkey 61 MK4"))
        assertEquals(0x14, LaunchkeyProfile.dawModelId("LKMK4 DAW"))

        assertEquals(0x13, LaunchkeyProfile.dawModelId("Launchkey Mini MK4 25"))
        assertEquals(0x13, LaunchkeyProfile.dawModelId("Launchkey Mini MK4 37 DAW"))
        assertEquals(0x13, LaunchkeyProfile.dawModelId("launchkey mini mk4"))

        val miniDesc = MidiDesc(id = 1, type = MidiDesc.TYPE_USB, name = "USB MIDI", product = "Launchkey Mini MK4 DAW")
        val fullDesc = MidiDesc(id = 2, type = MidiDesc.TYPE_USB, name = "Launchkey MK4 49", usbName = "Launchkey MK4 49 DAW")
        assertEquals(0x13, LaunchkeyProfile.dawModelId(miniDesc))
        assertEquals(0x14, LaunchkeyProfile.dawModelId(fullDesc))
    }

    @Test
    fun dawModeHandshakeBytesAreExact() {
        assertArrayEquals(
            byteArrayOf(0x9F.toByte(), 0x0C, 0x7F),
            LaunchkeyProfile.enableDawMode(),
        )
        assertArrayEquals(
            byteArrayOf(0x9F.toByte(), 0x0C, 0x00),
            LaunchkeyProfile.disableDawMode(),
        )
    }

    @Test
    fun padSysExPacketsMatchNovationSpecAndAre7BitClean() {
        val theme = loadTheme("Stellar Freak")
        for (modelId in listOf(0x13, 0x14)) {
            val pkts = LaunchkeyProfile.buildPadSysExMessages(
                modelId = modelId,
                theme = theme,
                activeTrack = 0,
                surfaceMode = LaunchkeySurfaceMode.SCALE,
                useDawNoteIds = true,
            )
            assertEquals(16, pkts.size)
            val expectedPadIds = (96..103).toList() + (112..119).toList()
            pkts.forEachIndexed { idx, pkt ->
                assertEquals(13, pkt.size)
                assertValidNovationSysEx(pkt, modelId)
                assertEquals(0x01.toByte(), pkt[6])
                assertEquals(0x43.toByte(), pkt[7])
                assertEquals(expectedPadIds[idx].toByte(), pkt[8])
            }
        }

        val seqPkts = LaunchkeyProfile.buildPadSysExMessages(
            modelId = 0x14,
            theme = theme,
            activeTrack = 2,
            surfaceMode = LaunchkeySurfaceMode.DRUM,
            useDawNoteIds = false,
        )
        assertEquals((0..15).map { it.toByte() }, seqPkts.map { it[8] })
    }

    @Test
    fun themeTrackAndSurfaceModeSwitchingProduceDistinctRgbFrames() {
        val stellar = loadTheme("Stellar Freak")
        val leviathan = loadTheme("Leviathan Teal")
        val titanium = loadTheme("Titanium MK2")

        fun signature(pkts: List<ByteArray>): List<List<Int>> =
            pkts.map { it.map { b -> b.toInt() and 0xFF } }

        val sigStellar = signature(LaunchkeyProfile.buildPadSysExMessages(0x14, stellar, 0, LaunchkeySurfaceMode.SCALE))
        val sigLeviathan = signature(LaunchkeyProfile.buildPadSysExMessages(0x14, leviathan, 0, LaunchkeySurfaceMode.SCALE))
        val sigTitanium = signature(LaunchkeyProfile.buildPadSysExMessages(0x14, titanium, 0, LaunchkeySurfaceMode.SCALE))

        assertNotEquals(sigStellar, sigLeviathan)
        assertNotEquals(sigStellar, sigTitanium)
        assertNotEquals(sigLeviathan, sigTitanium)

        // Track switching T1..T4 produces 4 distinct frames in every surface mode
        for (mode in LaunchkeySurfaceMode.entries) {
            val trackFrames = (0..3).map { trk ->
                signature(LaunchkeyProfile.buildPadSysExMessages(0x14, stellar, trk, mode))
            }.toSet()
            assertEquals("Expected 4 distinct track frames for mode $mode", 4, trackFrames.size)
        }

        // Surface mode switching produces distinct frames
        val modeFrames = LaunchkeySurfaceMode.entries.map { mode ->
            signature(LaunchkeyProfile.buildPadSysExMessages(0x14, stellar, 0, mode))
        }.toSet()
        assertEquals(LaunchkeySurfaceMode.entries.size, modeFrames.size)

        // FX punch-in latched bitmask changes target pad color
        val fxUnlatched = signature(LaunchkeyProfile.buildPadSysExMessages(0x14, stellar, 0, LaunchkeySurfaceMode.FX, latchedFxMask = 0))
        val fxLatched = signature(LaunchkeyProfile.buildPadSysExMessages(0x14, stellar, 0, LaunchkeySurfaceMode.FX, latchedFxMask = 1 shl 5))
        assertNotEquals(fxUnlatched[5], fxLatched[5])
    }

    @Test
    fun oledAsciiSanitizationTruncationAndPacketsAre7BitClean() {
        assertEquals("T1 JUNO-60", LaunchkeyProfile.sanitizeOledAscii("T1\tJUNO−60\n"))
        assertEquals("0123456789ABCDEF", LaunchkeyProfile.sanitizeOledAscii("0123456789ABCDEFGHIJK"))
        assertEquals("Synth", LaunchkeyProfile.sanitizeOledAscii("Synth \uD83C\uDFB9"))
        assertEquals("A . B - C x D", LaunchkeyProfile.sanitizeOledAscii("A · B — C × D"))

        val stat = LaunchkeyProfile.buildOledStationary(
            modelId = 0x14,
            line1EngineAndTrack = "T1 VITALIS ULTRA LONG NAME",
            line2PresetAndPage = "Café · Patch #12345",
        )
        assertValidNovationSysEx(stat, 0x14)
        assertEquals(0x04.toByte(), stat[6])
        assertEquals(0x20.toByte(), stat[7])

        // Split around 0x00 separator and check <= 16 chars per line
        val sepIdx = (9 until stat.lastIndex).first { stat[it] == 0x00.toByte() }
        val line1Bytes = stat.sliceArray(9 until sepIdx)
        val line2Bytes = stat.sliceArray((sepIdx + 1) until stat.lastIndex)
        assertTrue(line1Bytes.size <= 16)
        assertTrue(line2Bytes.size <= 16)
        assertEquals("T1 VITALIS ULTRA", String(line1Bytes, Charsets.US_ASCII))

        val temp = LaunchkeyProfile.buildOledTempParam(
            modelId = 0x13,
            label = "TIMB·MAC",
            valueText = "127%",
        )
        assertValidNovationSysEx(temp, 0x13)
        assertEquals(0x04.toByte(), temp[6])
        assertEquals(0x21.toByte(), temp[7])
    }

    @Test
    fun portSelectorPicksOnlyDawPortAndExcludesStandaloneMidiPort() {
        val midiOnly = DawPortCandidate(1, "Launchkey MK4 49", portNumber = 0, portName = "Launchkey MK4 49 MIDI", totalInputPortsOnDevice = 2)
        val dawPort = DawPortCandidate(1, "Launchkey MK4 49", portNumber = 1, portName = "Launchkey MK4 49 DAW", totalInputPortsOnDevice = 2)
        val fm1 = DawPortCandidate(2, "FM-1", portNumber = 0, portName = "FM-1 DAW", totalInputPortsOnDevice = 1)
        val omx = DawPortCandidate(3, "OMX-27", portNumber = 0, portName = "OMX-27", totalInputPortsOnDevice = 1)

        assertEquals(dawPort, selectLaunchkeyDawPort(listOf(fm1, omx, midiOnly, dawPort)))
        // Single standalone MIDI port must NOT be selected
        assertNull(selectLaunchkeyDawPort(listOf(midiOnly.copy(totalInputPortsOnDevice = 1))))
        assertNull(selectLaunchkeyDawPort(listOf(fm1, omx)))

        // Unnamed MK4 ports: port 0 is MIDI, port 1 is DAW
        val unnamed0 = DawPortCandidate(4, "Launchkey MK4 49", portNumber = 0, portName = null, totalInputPortsOnDevice = 2)
        val unnamed1 = DawPortCandidate(4, "Launchkey MK4 49", portNumber = 1, portName = null, totalInputPortsOnDevice = 2)
        assertEquals(unnamed1, selectLaunchkeyDawPort(listOf(unnamed0, unnamed1)))
    }

    @Test
    fun syncEngineHandshakesDeduplicatesThrottlesAndCleansUp() {
        val transport = FakeDawTransport()
        val midiPort = DawPortCandidate(1, "Launchkey Mini MK4 25", portNumber = 0, portName = "Launchkey Mini MK4 25 MIDI", totalInputPortsOnDevice = 2)
        val dawPort = DawPortCandidate(1, "Launchkey Mini MK4 25", portNumber = 1, portName = "Launchkey Mini MK4 25 DAW", totalInputPortsOnDevice = 2)
        transport.candidatesList = listOf(midiPort, dawPort)

        val engine = LaunchkeyDawSyncEngine(transport, minIntervalMs = 34L, tempCooldownMs = 1500L)
        val stellar = loadTheme("Stellar Freak")
        val leviathan = loadTheme("Leviathan Teal")

        val state1 = LaunchkeyDawState(stellar, activeTrack = 0, surfaceMode = LaunchkeySurfaceMode.SCALE, engineName = "JUNO", presetName = "INIT", pageName = "WORK")
        engine.syncState(state1, nowMs = 0L)
        engine.start(nowMs = 100L)

        assertTrue(engine.isConnected)
        assertEquals(0x13, engine.activeModelId)
        assertEquals(1, transport.openCount)
        // First packet must be enableDawMode [9F 0C 7F], followed by 2 Feature Control CCs [B6 73 7F, B6 47 7F],
        // 16 pad SysEx + 1 stationary OLED = 20 packets
        assertArrayEquals(LaunchkeyProfile.enableDawMode(), transport.sent[0])
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x73.toByte(), 0x7F.toByte()), transport.sent[1])
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x47.toByte(), 0x7F.toByte()), transport.sent[2])
        assertEquals(20, transport.sent.size)

        // Identical state later emits 0 packets (deduplicated)
        transport.sent.clear()
        engine.syncState(state1, nowMs = 200L)
        assertEquals(0, transport.sent.size)

        // Update within 34ms window is throttled until tick >= 34ms
        val state2 = state1.copy(theme = leviathan, activeTrack = 1)
        engine.syncState(state2, nowMs = 210L) // within 34ms of 100L? Wait: lastStateFlushMs was 100L, so 210L IS >= 134L -> flushes!
        assertTrue(transport.sent.isNotEmpty())
        transport.sent.clear()

        val state3 = state2.copy(surfaceMode = LaunchkeySurfaceMode.FX, latchedFxMask = 0b101)
        engine.syncState(state3, nowMs = 220L) // 10ms after 210L -> throttled!
        assertEquals(0, transport.sent.size)
        engine.tick(nowMs = 245L) // 35ms after 210L -> flushes!
        assertTrue(transport.sent.isNotEmpty())

        // Temp param OLED throttling & deduplication
        transport.sent.clear()
        engine.showTempParam("TIMB", "64", nowMs = 300L)
        assertEquals(1, transport.sent.size)
        assertEquals(0x21.toByte(), transport.sent[0][7])
        // Duplicate within cooldown skipped
        engine.showTempParam("TIMB", "64", nowMs = 400L)
        assertEquals(1, transport.sent.size)
        // Next distinct value flushes (lastTempFlushMs becomes 405L), then rapid burst is throttled <= 30 Hz
        engine.showTempParam("TIMB", "70", nowMs = 405L)
        assertEquals(2, transport.sent.size)
        engine.showTempParam("TIMB", "80", nowMs = 415L)
        engine.showTempParam("TIMB", "88", nowMs = 425L)
        assertEquals(2, transport.sent.size)
        engine.tick(nowMs = 440L)
        assertEquals(3, transport.sent.size)
        assertTrue(String(transport.sent[2], Charsets.US_ASCII).contains("88"))

        // Disabling sends disableDawMode [9F 0C 00] and closes port
        transport.sent.clear()
        engine.setEnabled(false, nowMs = 500L)
        assertFalse(engine.isConnected)
        assertEquals(1, transport.sent.size)
        assertArrayEquals(LaunchkeyProfile.disableDawMode(), transport.sent[0])
        assertTrue(transport.closeCount >= 1)

        // Re-enabling reconnects and sends enableDawMode again
        transport.sent.clear()
        engine.setEnabled(true, nowMs = 600L)
        assertTrue(engine.isConnected)
        assertArrayEquals(LaunchkeyProfile.enableDawMode(), transport.sent[0])

        // Stop cleans up with disableDawMode
        transport.sent.clear()
        engine.stop()
        assertFalse(engine.isConnected)
        assertArrayEquals(LaunchkeyProfile.disableDawMode(), transport.sent[0])
    }

    @Test
    fun syncEngineSendRawSendControlCcAndResendDawInitWork() {
        val transport = FakeDawTransport()
        val dawPort = DawPortCandidate(1, "Launchkey MK4 49", portNumber = 1, portName = "Launchkey MK4 49 DAW", totalInputPortsOnDevice = 2)
        transport.candidatesList = listOf(dawPort)

        val engine = LaunchkeyDawSyncEngine(transport, minIntervalMs = 34L, tempCooldownMs = 1500L)
        assertFalse(engine.sendRaw(byteArrayOf(0xBF.toByte(), 0x73, 0x7F)))
        assertFalse(engine.resendDawInit(nowMs = 10L))

        val stellar = loadTheme("Stellar Freak")
        engine.syncState(LaunchkeyDawState(stellar, activeTrack = 1), nowMs = 50L)
        engine.start(nowMs = 100L)
        assertTrue(engine.isConnected)

        transport.sent.clear()
        assertTrue(engine.sendControlCc(channel1Based = 16, cc = 115, value = 127))
        assertArrayEquals(byteArrayOf(0xBF.toByte(), 115, 127), transport.sent.single())

        transport.sent.clear()
        assertTrue(engine.sendRaw(byteArrayOf(0x9F.toByte(), 0x0C, 0x7F)))
        assertArrayEquals(byteArrayOf(0x9F.toByte(), 0x0C, 0x7F), transport.sent.single())

        transport.sent.clear()
        assertTrue(engine.resendDawInit(nowMs = 200L))
        assertArrayEquals(LaunchkeyProfile.enableDawMode(), transport.sent[0])
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x73.toByte(), 0x7F.toByte()), transport.sent[1])
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0x47.toByte(), 0x7F.toByte()), transport.sent[2])
        assertEquals(20, transport.sent.size)
    }

    @Test
    fun midiSettingsLaunchkeyDawSyncDefaultsOnAndRoundTrips() {
        assertTrue(MidiSettings().launchkeyDawSync)
        assertTrue(MidiSettings.fromJson(null).launchkeyDawSync)
        assertTrue(MidiSettings.fromJson("{}").launchkeyDawSync)
        val off = MidiSettings().copy(launchkeyDawSync = false)
        assertFalse(MidiSettings.fromJson(off.toJson()).launchkeyDawSync)
        val on = MidiSettings.fromJson(off.toJson()).copy(launchkeyDawSync = true)
        assertTrue(MidiSettings.fromJson(on.toJson()).launchkeyDawSync)
    }

    companion object {
        private const val TEST_TOKENS_JSON = """
            {
              "defaultTheme": "Stellar Freak",
              "themes": {
                "Stellar Freak":  { "body": "#17191D", "label": "#E2E7EF", "bed": "#101216", "key": "#24272D", "hi": "#353941", "lo": "#07080A", "keyText": "#F1F5FA", "knob": "#111317", "mark": "#FF7028", "bezel": "#08090C", "lcd": "#0B1319", "ink": "#47E5FF", "led": "#2CE6FF", "ledOff": "#4A4E55" },
                "Leviathan Teal": { "body": "#1A262B", "label": "#E8F6F8", "bed": "#10181C", "key": "#28363D", "hi": "#394A53", "lo": "#070B0D", "keyText": "#ECF9FB", "knob": "#121A1E", "mark": "#24E8D8", "bezel": "#080D10", "lcd": "#081B20", "ink": "#48F2E4", "led": "#FFB636", "ledOff": "#4A555B" },
                "Titanium MK2":   { "body": "#828A96", "label": "#0E1116", "bed": "#181C22", "key": "#262B34", "hi": "#373D48", "lo": "#0B0D11", "keyText": "#EDF1F7", "knob": "#1A1E24", "mark": "#FF7224", "bezel": "#101318", "lcd": "#11151B", "ink": "#F0F4FA", "led": "#FFA82B", "ledOff": "#525760" }
              }
            }
        """
    }
}
