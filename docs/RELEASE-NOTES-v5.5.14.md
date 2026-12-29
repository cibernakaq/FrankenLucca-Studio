# Release Notes — FrankenLucca Studio `5.5.14` (`versionCode = 85`)

**Core Pairing:** `FrankenLucca Unleashed v5.60` (zero DSP duplication in Kotlin; portable C11/C++17 core).

**Wave 1 (P0) Hardening — JNI Null/Lock Safety, BLE MIDI Fixes, Lifecycle/IO Hygiene & Logged AI Fallbacks:**

- **JNI & Native Audio Safety (`librfmcore.so`):**
  - `rfm_jni.cpp`: Added defensive `host(p)` null checks across JNI entry points, rejected invalid/huge `nativeRenderBlocks` counts/frames, and prevented signed integer overflow in `nativeAinPush` (`(int64_t)frames * 2`).
  - `rfm_v100_jni.cpp`: Properly JSON-escaped error messages in `nativeValidateAndTestWasm`.
  - `RFMEngine.cpp`: Guarded `rfme_lcd_hash`, `rfme_flash_size`, and all 14 direct-core `v100` entry points with `coreLock` against concurrent `unloadStopped()`.
  - `RtNeuralInsert.h/.cpp`: Replaced UI-thread `reset()` (`memset`) with atomic `resetPending_` flag consumed on the audio thread.
  - `UserDspWasm.cpp`: Mirrored Core `v5.60` alignment, Faust 64-bit/64 MiB cap, hot-reload lock, and Heavy multi-channel output bounds fixes.
- **BLE MIDI Repairs (`BleMidiManager.kt` & `RfmMidi.kt`):**
  - Switched `RfmMidi.bleOpen` to `ConcurrentHashMap`, exposed `bluetoothDevice(addr)`, fixed pending callback hang (`done(false)`), and closed rejected non-BLE devices.
  - `BleMidiManager.kt`: Actually opens and stores output ports (`outPorts[addr]`), removes hardcoded `|| true` from `hasMidiOut`, broadcasts real CC 120/123 on `flushAllNotesOff()`, calls `RfmMidi.closeBluetooth(addr)` on `disconnect()`, and closes replaced/disconnected `BluetoothGatt` handles cleanly.
  - Made `handler` lazy so JVM unit tests run without mocking `Looper.getMainLooper()`.
  - Added **`BleMidiManagerTest.kt`** (`3/3 PASS`).
- **Lifecycle, Main-Thread I/O & Error Visibility:**
  - `AppUi.kt` & `MainActivity.kt`: Added `AppUi.dispose()` (`presetApplyExec.shutdownNow()`) and `MainActivity.onDestroy()` to release Activity-capturing singleton callbacks (`ManagerBridge.picker`/`share`, `model.onConcertWindowChanged`, `keepAwake`) and stop leaking threads across rotations.
  - Moved synchronous `WorkspaceStorage.onSafFolderPicked`, `onResume()` `copyNonDestructive`, and `Incoming.importState` onto a dedicated background `ioExec` thread.
  - Replaced all 11 completely silent `catch (_: Throwable)` blocks across `BasicPitchRunner.kt`, `HexagonQnnRunner.kt`, `RaveNeuralBridge.kt`, and `SymbolicGrooveBridge.kt` with `Exception`/`UnsatisfiedLinkError` catches (propagating `CancellationException`) and safe `Log.w` logging.
