// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Novation Launchkey MK4 / Mini MK4 DAW Port SysEx feedback:
//   - Scans Android MidiManager for the Launchkey MK4 DAW MidiInputPort (excluding the standalone MIDI port).
//   - Sends DAW Mode handshake (9F 0C 7F on connect, 9F 0C 00 on disconnect/disable).
//   - Syncs 16 RGB pad LEDs (F0 00 20 29 02 <model> 01 43 ...) from Theme + Active Track + Surface Mode.
//   - Syncs OLED stationary (0x20) & temporary param (0x21) displays with 7-bit ASCII sanitization.
//   - Throttles updates (<= 30 Hz) and deduplicates identical frames.
package com.quixotic7.remotefm1.midi

import android.content.Context
import android.hardware.usb.UsbDevice
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import com.quixotic7.remotefm1.ui.theme.Theme
import java.util.concurrent.Executor

/** Descriptor for one writable Android MIDI input port considered for Launchkey MK4 DAW sync. */
data class DawPortCandidate(
    val deviceId: Int,
    val deviceName: String,
    val product: String? = null,
    val usbName: String? = null,
    val portNumber: Int = 0,
    val portName: String? = null,
    val totalInputPortsOnDevice: Int = 1,
) {
    val displayName: String
        get() = listOfNotNull(
            portName?.takeIf { it.isNotBlank() },
            deviceName.takeIf { it.isNotBlank() },
            product?.takeIf { it.isNotBlank() },
            usbName?.takeIf { it.isNotBlank() },
        ).firstOrNull() ?: "Launchkey MK4"
}

/**
 * Selects the Novation Launchkey MK4 **DAW** input port from [candidates], strictly excluding standalone MIDI ports
 * so keys, pitch/mod, and note routing remain untouched. Returns `null` when no DAW port is present.
 */
fun selectLaunchkeyDawPort(candidates: List<DawPortCandidate>): DawPortCandidate? {
    val launchkeys = candidates.filter { c ->
        val names = listOfNotNull(c.deviceName, c.product, c.usbName, c.portName)
        names.none { ControllerInput.unitName(it) } && names.any { LaunchkeyProfile.isLaunchkey(it) }
    }
    if (launchkeys.isEmpty()) return null

    fun hasDawTag(s: String?): Boolean = s?.contains("daw", ignoreCase = true) == true
    fun isExplicitStandaloneMidi(s: String?): Boolean =
        s != null && s.contains("midi", ignoreCase = true) && !hasDawTag(s)

    // 1. Explicit DAW port/device name (e.g. "Launchkey MK4 49 DAW", "LKMK4 DAW In")
    val explicitDaw = launchkeys.firstOrNull { c ->
        (hasDawTag(c.portName) || hasDawTag(c.deviceName) || hasDawTag(c.product) || hasDawTag(c.usbName)) &&
            !isExplicitStandaloneMidi(c.portName)
    }
    if (explicitDaw != null) return explicitDaw

    // 2. Fallback for Android USB-MIDI devices that omit port names on MK4 (port 0 = MIDI, port 1 = DAW)
    val mk4MultiPort = launchkeys.firstOrNull { c ->
        val allText = listOfNotNull(c.deviceName, c.product, c.usbName).joinToString(" ")
        val looksMk4 = allText.contains("mk4", ignoreCase = true) || allText.contains("lkmk4", ignoreCase = true)
        looksMk4 &&
            c.totalInputPortsOnDevice >= 2 &&
            c.portNumber == 1 &&
            !isExplicitStandaloneMidi(c.portName)
    }
    return mk4MultiPort
}

/** Snapshot of host state rendered to Launchkey MK4 pads and OLED display. */
data class LaunchkeyDawState(
    val theme: Theme,
    val activeTrack: Int = 0,
    val surfaceMode: LaunchkeyProfile.LaunchkeySurfaceMode = LaunchkeyProfile.LaunchkeySurfaceMode.SCALE,
    val engineName: String = "FELUCCA",
    val presetName: String = "WORK",
    val pageName: String = "SCALE",
    val latchedFxMask: Int = 0,
    val engineId: Int? = null,
    val padColorsOverride: List<LaunchkeyProfile.PadRgb7>? = null,
    val padBankBanner: String? = null,
    val mixPreservingCase: Boolean = true,
) {
    fun oledLine1(): String {
        val trk = "T${activeTrack.coerceIn(0, 3) + 1}"
        val rawEng = engineName.trim().ifEmpty { "FELUCCA" }
        val eng = if (mixPreservingCase) rawEng else rawEng.uppercase()
        if (engineId != null) {
            val prefix = "$trk #$engineId "
            val full = LaunchkeyProfile.sanitizeOledAscii(prefix + eng, Int.MAX_VALUE)
            if (full.length <= LaunchkeyProfile.OLED_MAX_LINE_CHARS) {
                return full
            }
            val remaining = (LaunchkeyProfile.OLED_MAX_LINE_CHARS - prefix.length).coerceAtLeast(1)
            val engCompact = LaunchkeyProfile.sanitizeOledAscii(eng, Int.MAX_VALUE)
                .replace(" ", "")
                .take(remaining)
            return LaunchkeyProfile.sanitizeOledAscii(prefix + engCompact)
        }
        return LaunchkeyProfile.sanitizeOledAscii("$trk $eng")
    }

    fun oledLine2(): String {
        val rawPreset = presetName.trim()
        val p = LaunchkeyProfile.sanitizeOledAscii(
            if (mixPreservingCase) rawPreset else rawPreset.uppercase(),
            maxChars = Int.MAX_VALUE,
        )
        val rawBanner = padBankBanner?.trim().orEmpty()
        val rawPage = pageName.trim()
        val rawTag = if (rawBanner.isNotEmpty()) rawBanner else rawPage
        val tag = LaunchkeyProfile.sanitizeOledAscii(
            if (mixPreservingCase) rawTag else rawTag.uppercase(),
            maxChars = Int.MAX_VALUE,
        )
        val combined = when {
            p.isNotEmpty() && tag.isNotEmpty() && !p.equals(tag, ignoreCase = true) -> {
                val full = "$p/$tag"
                if (full.length <= LaunchkeyProfile.OLED_MAX_LINE_CHARS) {
                    full
                } else {
                    val compactTag = if (tag.length <= 4) tag else tag.replace(" ", "").take(3)
                    val maxPreset = LaunchkeyProfile.OLED_MAX_LINE_CHARS - 1 - compactTag.length
                    if (maxPreset >= 6) {
                        val pFit = p.take(maxPreset).trimEnd()
                        "$pFit/$compactTag"
                    } else {
                        p
                    }
                }
            }
            p.isNotEmpty() -> p
            tag.isNotEmpty() -> tag
            else -> surfaceMode.label
        }
        return LaunchkeyProfile.sanitizeOledAscii(combined)
    }
}

/** Transport abstraction for Launchkey MK4 DAW output so the sync engine is fully JVM-testable. */
interface LaunchkeyDawTransport {
    fun start(onDevicesChanged: () -> Unit)
    fun stop()
    fun candidates(): List<DawPortCandidate>
    fun open(port: DawPortCandidate, onOpened: (Boolean) -> Unit)
    fun close()
    fun send(bytes: ByteArray): Boolean
}

/**
 * Pure-Kotlin state machine driving Launchkey MK4 DAW handshake, <= 30 Hz throttling,
 * frame deduplication, RGB pad SysEx, and OLED stationary/temporary SysEx.
 */
class LaunchkeyDawSyncEngine(
    private val transport: LaunchkeyDawTransport,
    private val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    private val tempCooldownMs: Long = DEFAULT_TEMP_COOLDOWN_MS,
    private val useDawNoteIds: Boolean = true,
) {
    var onStatusChanged: ((String?) -> Unit)? = null

    private val lock = Any()
    private var started = false
    private var enabled = true
    private var openingPort: DawPortCandidate? = null
    private var connectedPort: DawPortCandidate? = null
    private var modelId: Int = LaunchkeyProfile.MODEL_ID_MK4
    private var dawModeActive = false

    private var latestState: LaunchkeyDawState? = null
    private var pendingStateFlush = false
    private var lastStateFlushMs = -1L

    private var lastPadPackets: Array<ByteArray?> = arrayOfNulls(LaunchkeyProfile.DAW_PAD_COUNT)
    private var lastStationaryOled: ByteArray? = null

    private var pendingTemp: Pair<String, String>? = null
    private var lastTempFlushMs = -1L
    private var lastTempOled: ByteArray? = null

    val isConnected: Boolean
        get() = synchronized(lock) { connectedPort != null && dawModeActive }

    val connectedLabel: String?
        get() = synchronized(lock) { if (dawModeActive) connectedPort?.displayName else null }

    val activeModelId: Int
        get() = synchronized(lock) { modelId }

    fun start(nowMs: Long = 0L) {
        synchronized(lock) {
            if (started) return
            started = true
        }
        transport.start { scan(nowMs) }
        scan(nowMs)
    }

    fun stop() {
        val labelChanged: Boolean
        synchronized(lock) {
            if (!started) return
            started = false
            labelChanged = disconnectLocked(sendDisable = true)
        }
        transport.stop()
        if (labelChanged) onStatusChanged?.invoke(null)
    }

    fun setEnabled(on: Boolean, nowMs: Long = 0L) {
        val statusToEmit: String?
        var shouldScan = false
        synchronized(lock) {
            if (enabled == on) return
            enabled = on
            if (!on) {
                val changed = disconnectLocked(sendDisable = true)
                statusToEmit = if (changed) null else return
            } else {
                statusToEmit = null
                shouldScan = started
            }
        }
        if (!on) {
            onStatusChanged?.invoke(statusToEmit)
        } else if (shouldScan) {
            scan(nowMs)
        }
    }

    fun scan(nowMs: Long = 0L) {
        val canConnect: Boolean
        synchronized(lock) {
            canConnect = started && enabled
        }
        if (!canConnect) return

        val picked = selectLaunchkeyDawPort(transport.candidates())
        var emitNull = false
        var toOpen: DawPortCandidate? = null

        synchronized(lock) {
            if (!started || !enabled) return
            if (picked == null) {
                emitNull = disconnectLocked(sendDisable = false)
                openingPort = null
            } else if (connectedPort == picked || openingPort == picked) {
                return
            } else {
                emitNull = disconnectLocked(sendDisable = true)
                openingPort = picked
                toOpen = picked
            }
        }

        if (emitNull) onStatusChanged?.invoke(null)
        val target = toOpen ?: return

        transport.open(target) { ok ->
            var connectedLabelOut: String? = null
            synchronized(lock) {
                if (openingPort != target) return@synchronized
                openingPort = null
                if (!ok || !started || !enabled) {
                    if (ok) transport.close()
                    return@synchronized
                }
                connectedPort = target
                modelId = LaunchkeyProfile.dawModelId(
                    target.deviceName,
                    target.product,
                    target.usbName,
                    target.portName,
                )
                dawModeActive = transport.send(LaunchkeyProfile.enableDawMode())
                clearFrameCacheLocked()
                pendingStateFlush = latestState != null
                lastStateFlushMs = -1L
                if (dawModeActive) {
                    for (pkt in LaunchkeyProfile.buildFeatureControlCcs(true)) {
                        transport.send(pkt)
                    }
                    connectedLabelOut = target.displayName
                    flushStateLocked(nowMs)
                }
            }
            if (connectedLabelOut != null) {
                onStatusChanged?.invoke(connectedLabelOut)
            }
        }
    }

    fun syncState(state: LaunchkeyDawState, nowMs: Long) {
        synchronized(lock) {
            latestState = state
            if (!enabled || !dawModeActive || connectedPort == null) return
            if (lastStateFlushMs >= 0L && (nowMs - lastStateFlushMs) < minIntervalMs) {
                pendingStateFlush = true
                return
            }
            flushStateLocked(nowMs)
        }
    }

    fun showTempParam(label: String, valueText: String, nowMs: Long) {
        synchronized(lock) {
            if (!enabled || !dawModeActive || connectedPort == null) return
            if (lastTempFlushMs >= 0L && (nowMs - lastTempFlushMs) < minIntervalMs) {
                pendingTemp = label to valueText
                return
            }
            flushTempLocked(label, valueText, nowMs)
        }
    }

    fun tick(nowMs: Long) {
        synchronized(lock) {
            if (!enabled || !dawModeActive || connectedPort == null) return
            if (pendingStateFlush && (lastStateFlushMs < 0L || (nowMs - lastStateFlushMs) >= minIntervalMs)) {
                flushStateLocked(nowMs)
            }
            val temp = pendingTemp
            if (temp != null && (lastTempFlushMs < 0L || (nowMs - lastTempFlushMs) >= minIntervalMs)) {
                pendingTemp = null
                flushTempLocked(temp.first, temp.second, nowMs)
            }
        }
    }

    /** Sends an arbitrary MIDI/SysEx packet over the open Launchkey DAW port (used for button LED feedback). */
    fun sendRaw(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        synchronized(lock) {
            if (!enabled || !dawModeActive || connectedPort == null) return false
            return transport.send(bytes)
        }
    }

    /** Sends a 7-bit Control Change message on [channel1Based] (`1..16`) over the Launchkey DAW port. */
    fun sendControlCc(channel1Based: Int, cc: Int, value: Int): Boolean {
        val ch = (channel1Based - 1).coerceIn(0, 15)
        val pkt = byteArrayOf(
            (0xB0 or ch).toByte(),
            (cc and 0x7F).toByte(),
            value.coerceIn(0, 127).toByte(),
        )
        return sendRaw(pkt)
    }

    /** Re-sends `9F 0C 7F`, Channel 7 Feature Control CCs, and full pad/OLED state on the open DAW port. */
    fun resendDawInit(nowMs: Long = 0L): Boolean {
        synchronized(lock) {
            if (!started || !enabled || connectedPort == null) return false
            dawModeActive = transport.send(LaunchkeyProfile.enableDawMode())
            if (dawModeActive) {
                for (pkt in LaunchkeyProfile.buildFeatureControlCcs(true)) {
                    transport.send(pkt)
                }
                clearFrameCacheLocked()
                pendingStateFlush = latestState != null
                flushStateLocked(nowMs)
            }
            return dawModeActive
        }
    }

    private fun flushStateLocked(nowMs: Long) {
        val state = latestState ?: return
        pendingStateFlush = false
        val overrideColors = state.padColorsOverride
        val pads = if (overrideColors != null && overrideColors.size == LaunchkeyProfile.DAW_PAD_COUNT) {
            LaunchkeyProfile.buildPadSysExMessages(
                modelId = modelId,
                colors = overrideColors,
                useDawNoteIds = useDawNoteIds,
            )
        } else {
            LaunchkeyProfile.buildPadSysExMessages(
                modelId = modelId,
                theme = state.theme,
                activeTrack = state.activeTrack,
                surfaceMode = state.surfaceMode,
                latchedFxMask = state.latchedFxMask,
                useDawNoteIds = useDawNoteIds,
            )
        }
        var sentAny = false
        for (i in pads.indices) {
            val pkt = pads[i]
            val prev = lastPadPackets[i]
            if (prev == null || !prev.contentEquals(pkt)) {
                if (transport.send(pkt)) {
                    lastPadPackets[i] = pkt
                    sentAny = true
                }
            }
        }
        val oled = LaunchkeyProfile.buildOledStationary(
            modelId = modelId,
            line1EngineAndTrack = state.oledLine1(),
            line2PresetAndPage = state.oledLine2(),
        )
        if (lastStationaryOled == null || !lastStationaryOled!!.contentEquals(oled)) {
            if (transport.send(oled)) {
                lastStationaryOled = oled
                sentAny = true
            }
        }
        if (sentAny) {
            lastStateFlushMs = nowMs
        }
    }

    private fun flushTempLocked(label: String, valueText: String, nowMs: Long) {
        val pkt = LaunchkeyProfile.buildOledTempParam(modelId, label, valueText)
        val sameAsLast = lastTempOled != null && lastTempOled!!.contentEquals(pkt)
        val withinCooldown = lastTempFlushMs >= 0L && (nowMs - lastTempFlushMs) < tempCooldownMs
        if (sameAsLast && withinCooldown) {
            return
        }
        if (transport.send(pkt)) {
            lastTempOled = pkt
            lastTempFlushMs = nowMs
        }
    }

    private fun disconnectLocked(sendDisable: Boolean): Boolean {
        val wasConnected = connectedPort != null || dawModeActive
        if (sendDisable && dawModeActive) {
            transport.send(LaunchkeyProfile.disableDawMode())
        }
        openingPort = null
        connectedPort = null
        dawModeActive = false
        clearFrameCacheLocked()
        transport.close()
        return wasConnected
    }

    private fun clearFrameCacheLocked() {
        lastPadPackets.fill(null)
        lastStationaryOled = null
        lastTempOled = null
        pendingTemp = null
        pendingStateFlush = false
        lastStateFlushMs = -1L
        lastTempFlushMs = -1L
    }

    companion object {
        const val DEFAULT_MIN_INTERVAL_MS = 34L // <= 30 Hz ceiling (~29.4 Hz max)
        const val DEFAULT_TEMP_COOLDOWN_MS = 1500L
    }
}

/** Android `MidiManager` implementation opening only the Launchkey MK4 DAW `MidiInputPort`. */
class AndroidLaunchkeyDawTransport(ctx: Context) : LaunchkeyDawTransport {
    private val app = ctx.applicationContext
    private val thread = HandlerThread("RFMLK4Daw").apply { start() }
    private val handler = Handler(thread.looper)
    private var mm: MidiManager? = null
    private var cb: MidiManager.DeviceCallback? = null
    private var onChanged: (() -> Unit)? = null

    @Volatile private var openDevice: MidiDevice? = null
    @Volatile private var openPort: MidiInputPort? = null
    @Volatile private var generation = 0

    override fun start(onDevicesChanged: () -> Unit) {
        onChanged = onDevicesChanged
        handler.post {
            if (cb != null) return@post
            val m = app.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return@post
            mm = m
            val callback = object : MidiManager.DeviceCallback() {
                override fun onDeviceAdded(info: MidiDeviceInfo) {
                    onChanged?.invoke()
                }
                override fun onDeviceRemoved(info: MidiDeviceInfo) {
                    onChanged?.invoke()
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                m.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, Executor { handler.post(it) }, callback)
            } else {
                @Suppress("DEPRECATION")
                m.registerDeviceCallback(callback, handler)
            }
            cb = callback
            onChanged?.invoke()
        }
    }

    override fun stop() {
        onChanged = null
        close()
        handler.post {
            cb?.let { runCatching { mm?.unregisterDeviceCallback(it) } }
            cb = null
        }
    }

    private fun deviceInfos(): Collection<MidiDeviceInfo> {
        val m = mm ?: return emptyList()
        return if (Build.VERSION.SDK_INT >= 33) {
            m.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
        } else {
            @Suppress("DEPRECATION")
            m.devices.toList()
        }
    }

    override fun candidates(): List<DawPortCandidate> {
        val out = ArrayList<DawPortCandidate>()
        for (info in deviceInfos()) {
            if (info.inputPortCount <= 0) continue
            val p = info.properties
            val name = p.getString(MidiDeviceInfo.PROPERTY_NAME).orEmpty()
            val product = p.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
            val usb: UsbDevice? = if (Build.VERSION.SDK_INT >= 33) {
                p.getParcelable(MidiDeviceInfo.PROPERTY_USB_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                p.getParcelable(MidiDeviceInfo.PROPERTY_USB_DEVICE)
            }
            val usbName = usb?.let { runCatching { it.productName }.getOrNull() }
            val inputPorts = info.ports.filter { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }.sortedBy { it.portNumber }
            if (inputPorts.isNotEmpty()) {
                for (pi in inputPorts) {
                    out.add(
                        DawPortCandidate(
                            deviceId = info.id,
                            deviceName = name,
                            product = product,
                            usbName = usbName,
                            portNumber = pi.portNumber,
                            portName = pi.name,
                            totalInputPortsOnDevice = info.inputPortCount,
                        )
                    )
                }
            } else {
                for (idx in 0 until info.inputPortCount) {
                    out.add(
                        DawPortCandidate(
                            deviceId = info.id,
                            deviceName = name,
                            product = product,
                            usbName = usbName,
                            portNumber = idx,
                            portName = null,
                            totalInputPortsOnDevice = info.inputPortCount,
                        )
                    )
                }
            }
        }
        return out
    }

    override fun open(port: DawPortCandidate, onOpened: (Boolean) -> Unit) {
        handler.post {
            closeImmediate()
            val gen = ++generation
            val m = mm ?: run { onOpened(false); return@post }
            val info = deviceInfos().firstOrNull { it.id == port.deviceId } ?: run { onOpened(false); return@post }
            openWithRetries(m, info, port, gen, tries = 4, onOpened = onOpened)
        }
    }

    private fun openWithRetries(
        m: MidiManager,
        info: MidiDeviceInfo,
        port: DawPortCandidate,
        gen: Int,
        tries: Int,
        onOpened: (Boolean) -> Unit,
    ) {
        m.openDevice(info, { dev ->
            if (gen != generation) {
                runCatching { dev?.close() }
                onOpened(false)
                return@openDevice
            }
            if (dev == null) {
                if (tries > 1) {
                    handler.postDelayed({
                        if (gen == generation) openWithRetries(m, info, port, gen, tries - 1, onOpened)
                        else onOpened(false)
                    }, 400)
                } else {
                    Log.w(TAG, "${port.displayName}: openDevice failed")
                    onOpened(false)
                }
                return@openDevice
            }
            val input = runCatching { dev.openInputPort(port.portNumber) }.getOrNull()
            if (input == null) {
                runCatching { dev.close() }
                Log.w(TAG, "${port.displayName}: DAW input port ${port.portNumber} busy")
                onOpened(false)
                return@openDevice
            }
            openDevice = dev
            openPort = input
            Log.i(TAG, "DAW port opened: ${port.displayName} (port ${port.portNumber})")
            onOpened(true)
        }, handler)
    }

    override fun close() {
        handler.post { closeImmediate() }
    }

    private fun closeImmediate() {
        generation++
        openPort?.let { runCatching { it.close() } }
        openPort = null
        openDevice?.let { runCatching { it.close() } }
        openDevice = null
    }

    override fun send(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val copy = bytes.copyOf()
        handler.post {
            val port = openPort ?: return@post
            runCatching { port.send(copy, 0, copy.size) }
        }
        return true
    }

    companion object {
        private const val TAG = "RFMLK4Daw"
    }
}

/** High-level host coordinator owned by [com.quixotic7.remotefm1.AppMidi] for Launchkey MK4 DAW sync. */
class LaunchkeyDawFeedback(
    ctx: Context,
    private val conservativeMode: Boolean = true,
) {
    private val transport = AndroidLaunchkeyDawTransport(ctx)
    private val engine = LaunchkeyDawSyncEngine(transport)

    var onStatusChanged: ((String?) -> Unit)?
        get() = engine.onStatusChanged
        set(value) { engine.onStatusChanged = value }

    val connectedLabel: String?
        get() = if (conservativeMode) null else engine.connectedLabel

    val isConnected: Boolean
        get() = !conservativeMode && engine.isConnected

    fun start() {
        if (conservativeMode) return
        engine.start(SystemClock.elapsedRealtime())
    }

    fun willClose() = engine.stop()

    fun setEnabled(on: Boolean) {
        if (conservativeMode) return
        engine.setEnabled(on, SystemClock.elapsedRealtime())
    }

    fun rescan() {
        if (conservativeMode) return
        engine.scan(SystemClock.elapsedRealtime())
    }

    fun syncState(state: LaunchkeyDawState, nowMs: Long = SystemClock.elapsedRealtime()) {
        if (conservativeMode) return
        engine.syncState(state, nowMs)
    }

    fun showTempParam(label: String, valueText: String, nowMs: Long = SystemClock.elapsedRealtime()) {
        if (conservativeMode) return
        engine.showTempParam(label, valueText, nowMs)
    }

    fun tick(nowMs: Long = SystemClock.elapsedRealtime()) {
        if (conservativeMode) return
        engine.tick(nowMs)
    }

    fun sendRaw(bytes: ByteArray): Boolean {
        if (conservativeMode) return false
        return engine.sendRaw(bytes)
    }

    fun sendControlCc(channel1Based: Int, cc: Int, value: Int): Boolean {
        if (conservativeMode) return false
        return engine.sendControlCc(channel1Based, cc, value)
    }

    fun resendDawInit(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        if (conservativeMode) return false
        if (engine.resendDawInit(nowMs)) return true
        engine.scan(nowMs)
        return engine.isConnected
    }
}
