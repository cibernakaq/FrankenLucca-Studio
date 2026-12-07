// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// (Debug builds only) A6's virtual MIDI devices for the emulator tests, after FakeFm1Service: a MIDI keyboard ("RFM
// Test Keyboard": it plays what the test sends) and an OMX-27 ("OMX-27": REMOTE mode as omx_mode_remote.cpp speaks it,
// the website's tools/omx-fake.js: MODE 51 05 09 answered 52 02, LEDs and the screen staged and latched, each frame
// ACKed). Through Android's MIDI service, as a USB device would be. Disabled until a test enables them.
package com.quixotic7.remotefm1

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDeviceService
import android.media.midi.MidiReceiver

private fun enable(ctx: Context, cls: Class<*>, on: Boolean) {
    ctx.packageManager.setComponentEnabledSetting(ComponentName(ctx, cls),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP)
}

class FakeControllerService : MidiDeviceService() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onGetInputPortReceivers(): Array<MidiReceiver> = emptyArray()

    /** the keyboard plays [bytes]; false: nobody listens */
    fun play(bytes: ByteArray): Boolean {
        val r = outputPortReceivers.firstOrNull() ?: return false
        return runCatching { r.send(bytes, 0, bytes.size) }.isSuccess
    }

    companion object {
        const val NAME = "RFM Test Keyboard"
        @Volatile var instance: FakeControllerService? = null
            private set
        fun enable(ctx: Context, on: Boolean) = enable(ctx, FakeControllerService::class.java, on)
    }
}
