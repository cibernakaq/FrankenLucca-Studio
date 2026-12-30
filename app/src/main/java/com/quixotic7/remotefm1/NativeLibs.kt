// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1

/**
 * Loads shared native runtime libraries in dependency order (`libfl_wasm3.so` -> `librfmcore.so`)
 * so `librfmcore.so` and `libfm1core_frankenlucca.so` share one `wasm3` interpreter instance.
 */
object NativeLibs {
    @Volatile
    private var coreLoaded = false

    @Synchronized
    fun loadCore() {
        if (coreLoaded) return
        runCatching { System.loadLibrary("fl_wasm3") }
        System.loadLibrary("rfmcore")
        coreLoaded = true
    }
}
