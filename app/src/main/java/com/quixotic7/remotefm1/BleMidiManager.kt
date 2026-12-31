// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// Standalone Bluetooth LE MIDI manager (v5.24):
//   - Always-on MidiManager independent of Source.TABLET / Source.HARDWARE
//   - Multi-device simultaneous BLE MIDI connections (IN + OUT bidirectional)
//   - Bonded-device auto-reconnect & createBond() pairing support
//   - High-priority GATT connection hint (CONNECTION_PRIORITY_HIGH) + RSSI & Battery (0x180F)
//   - MIDI 2.0 / UMP transport awareness on API 33+
//   - Per-device CC 120 / CC 123 stuck-note flush on disconnect
package com.quixotic7.remotefm1

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class BleMidiDeviceStatus(
    val address: String,
    val name: String,
    val connected: Boolean,
    val bonded: Boolean,
    val rssiDbm: Int? = null,
    val batteryPct: Int? = null,
    val hasMidiIn: Boolean = false,
    val hasMidiOut: Boolean = false,
    val isUmp: Boolean = false,
    val isFm1: Boolean = false,
)

object BleMidiManager {
    private const val TAG = "BleMidiManager"
    private const val PREFS_KEY = "ble_midi_prefs_v1"
    private const val KEY_AUTO_RECONNECT = "auto_reconnect"
    private const val KEY_SAVED_ADDRS = "saved_addrs"
    private val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var appCtx: Context? = null
    private var midiManager: MidiManager? = null
    private var btManager: BluetoothManager? = null

    private val devices = ConcurrentHashMap<String, BleMidiDeviceStatus>()
    private val openMidi = ConcurrentHashMap<String, MidiDevice>()
    private val outPorts = ConcurrentHashMap<String, MidiInputPort>()
    private val gattMap = ConcurrentHashMap<String, BluetoothGatt>()

    private val _statuses = MutableStateFlow<List<BleMidiDeviceStatus>>(emptyList())
    val statuses: StateFlow<List<BleMidiDeviceStatus>> = _statuses.asStateFlow()

    internal var outSenderOverride: ((String, ByteArray) -> Boolean)? = null
    internal var closeBluetoothOverride: ((String) -> Unit)? = null

    internal fun resetForTest() {
        devices.clear()
        openMidi.clear()
        outPorts.clear()
        gattMap.clear()
        outSenderOverride = null
        closeBluetoothOverride = null
        _statuses.value = emptyList()
    }

    internal fun seedDeviceForTest(status: BleMidiDeviceStatus) {
        devices[status.address] = status
        emit()
    }

    var autoReconnect: Boolean = true
        private set
    var peripheralModeRequested: Boolean = false
        private set

    fun init(ctx: Context) {
        val c = ctx.applicationContext
        if (appCtx != null) return
        appCtx = c
        midiManager = c.getSystemService(Context.MIDI_SERVICE) as? MidiManager
        btManager = c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val prefs = c.getSharedPreferences(PREFS_KEY, Context.MODE_PRIVATE)
        autoReconnect = prefs.getBoolean(KEY_AUTO_RECONNECT, true)
        if (autoReconnect) {
            attemptAutoReconnect()
        }
    }

    fun setAutoReconnect(enabled: Boolean) {
        autoReconnect = enabled
        appCtx?.getSharedPreferences(PREFS_KEY, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_AUTO_RECONNECT, enabled)?.apply()
    }

    fun setPeripheralModeRequested(enabled: Boolean) {
        peripheralModeRequested = enabled
    }

    fun savedAddresses(): Set<String> =
        appCtx?.getSharedPreferences(PREFS_KEY, Context.MODE_PRIVATE)
            ?.getStringSet(KEY_SAVED_ADDRS, emptySet()) ?: emptySet()

    private fun rememberAddress(addr: String) {
        val c = appCtx ?: return
        val prefs = c.getSharedPreferences(PREFS_KEY, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_SAVED_ADDRS, emptySet())?.toMutableSet() ?: mutableSetOf()
        set.add(addr)
        prefs.edit().putStringSet(KEY_SAVED_ADDRS, set).apply()
    }

    fun forgetAddress(addr: String) {
        disconnect(addr)
        val c = appCtx ?: return
        val prefs = c.getSharedPreferences(PREFS_KEY, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_SAVED_ADDRS, emptySet())?.toMutableSet() ?: mutableSetOf()
        set.remove(addr)
        prefs.edit().putStringSet(KEY_SAVED_ADDRS, set).apply()
        devices.remove(addr)
        emit()
    }

    @SuppressLint("MissingPermission")
    fun bondedDevices(): List<BluetoothDevice> {
        val adapter: BluetoothAdapter = btManager?.adapter ?: return emptyList()
        return runCatching { adapter.bondedDevices?.toList().orEmpty() }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun attemptAutoReconnect() {
        val saved = savedAddresses()
        if (saved.isEmpty()) return
        for (bd in bondedDevices()) {
            if (bd.address in saved && !devices[bd.address]?.connected.orFalse()) {
                connect(bd, isFm1 = bd.name?.startsWith("FM-1") == true) {}
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice, isFm1: Boolean = false, rssiDbm: Int? = null, onResult: (Boolean) -> Unit) {
        val c = appCtx
        val mm = midiManager
        if (c == null || mm == null) {
            onResult(false)
            return
        }
        val addr = device.address
        val name = runCatching { device.name }.getOrNull().orEmpty().ifEmpty { addr }
        val bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
        if (!bonded) {
            runCatching { device.createBond() }
        }
        rememberAddress(addr)

        // Probe battery & RSSI with high-priority GATT connection hint
        runCatching {
            val gatt = device.connectGatt(c, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        runCatching { g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
                        runCatching { g.readRemoteRssi() }
                        runCatching { g.discoverServices() }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        flushAllNotesOff(addr)
                        outPorts.remove(addr)?.let { runCatching { it.close() } }
                        openMidi.remove(addr)
                        if (gattMap[addr] === g) {
                            gattMap.remove(addr)
                        }
                        runCatching { g.close() }
                        updateStatus(addr) { it.copy(connected = false, hasMidiOut = false) }
                    }
                }

                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                    val battSvc: BluetoothGattService? = g.getService(BATTERY_SERVICE_UUID)
                    val ch: BluetoothGattCharacteristic? = battSvc?.getCharacteristic(BATTERY_LEVEL_UUID)
                    if (ch != null) runCatching { g.readCharacteristic(ch) }
                }

                @Deprecated("Deprecated in Java")
                override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
                    if (ch.uuid == BATTERY_LEVEL_UUID && status == BluetoothGatt.GATT_SUCCESS) {
                        val lvl = ch.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT8, 0)
                        if (lvl != null) updateStatus(addr) { it.copy(batteryPct = lvl.coerceIn(0, 100)) }
                    }
                }

                override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        updateStatus(addr) { it.copy(rssiDbm = rssi) }
                    }
                }
            })
            if (gatt != null) {
                gattMap.put(addr, gatt)?.let { prev -> runCatching { prev.disconnect(); prev.close() } }
            }
        }

        val isUmp = if (Build.VERSION.SDK_INT >= 33) {
            runCatching {
                mm.getDevicesForTransport(MidiManager.TRANSPORT_UNIVERSAL_MIDI_PACKETS)
                    .any { it.properties.getString(MidiDeviceInfo.PROPERTY_NAME) == name }
            }.getOrDefault(false)
        } else false

        devices[addr] = BleMidiDeviceStatus(
            address = addr,
            name = name,
            connected = false,
            bonded = bonded,
            rssiDbm = rssiDbm,
            isUmp = isUmp,
            isFm1 = isFm1,
        )
        emit()

        RfmMidi.openBluetooth(device) { ok ->
            handler.post {
                if (ok) {
                    val dev = RfmMidi.bluetoothDevice(addr)
                    if (dev != null) {
                        openMidi[addr] = dev
                        if (!outPorts.containsKey(addr) && dev.info.inputPortCount > 0) {
                            runCatching { dev.openInputPort(0) }.getOrNull()?.let { port ->
                                outPorts[addr] = port
                            }
                        }
                    }
                    updateStatus(addr) {
                        it.copy(
                            connected = true,
                            hasMidiIn = true,
                            hasMidiOut = outPorts.containsKey(addr),
                        )
                    }
                }
                onResult(ok)
            }
        }
    }

    /** Send MIDI bytes out to a specific connected BLE MIDI device (if output port is open). */
    fun sendMidiOut(addr: String, bytes: ByteArray): Boolean {
        outSenderOverride?.let { return it(addr, bytes) }
        val p = outPorts[addr] ?: return false
        return runCatching { p.send(bytes, 0, bytes.size); true }.getOrDefault(false)
    }

    /** Broadcast CC 120 (All Sound Off) + CC 123 (All Notes Off) on all 16 channels to prevent stuck notes. */
    fun flushAllNotesOff(addr: String) {
        val hasSender = outSenderOverride != null || outPorts.containsKey(addr)
        if (!hasSender) return
        for (ch in 0..15) {
            val status = (0xB0 or ch).toByte()
            sendMidiOut(addr, byteArrayOf(status, 120, 0))
            sendMidiOut(addr, byteArrayOf(status, 123, 0))
        }
    }

    fun disconnect(addr: String) {
        flushAllNotesOff(addr)
        outPorts.remove(addr)?.let { runCatching { it.close() } }
        openMidi.remove(addr)
        val closeBt = closeBluetoothOverride
        if (closeBt != null) {
            closeBt(addr)
        } else {
            runCatching { RfmMidi.closeBluetooth(addr) }
        }
        gattMap.remove(addr)?.let { gatt ->
            try {
                gatt.disconnect()
                gatt.close()
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        updateStatus(addr) { it.copy(connected = false, hasMidiOut = false) }
        runCatching { Log.i(TAG, "Disconnected BLE MIDI $addr (CC 120/123 flushed)") }
    }

    fun connectedCount(): Int = devices.values.count { it.connected }

    private fun updateStatus(addr: String, transform: (BleMidiDeviceStatus) -> BleMidiDeviceStatus) {
        devices.computeIfPresent(addr) { _, cur -> transform(cur) }
        emit()
    }

    private fun emit() {
        _statuses.value = devices.values.sortedWith(compareByDescending<BleMidiDeviceStatus> { it.connected }.thenByDescending { it.isFm1 }.thenBy { it.name })
    }

    private fun Boolean?.orFalse(): Boolean = this == true
}
