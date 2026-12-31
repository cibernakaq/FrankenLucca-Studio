# FrankenLucca Studio `5.5.25` (V1 LTS Seal) — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.70`  
**Version:** `5.5.25` (`versionCode = 96`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Final pre-LTS hardening seal closing the remaining low-risk host items alongside Core `v5.70` (DAW `trylock`/cardinality/version sync and CI `TSan` fix).

## What's New
- **Rotation & USB-MIDI Stability (`AndroidManifest.xml`):** Adds `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboard|keyboardHidden|navigation"` on `.MainActivity` so rotating the tablet or plugging/unplugging USB-MIDI controllers never recreates the Activity or interrupts audio. Also removes a duplicate `.*\.syx` `<intent-filter>` block.
- **Deterministic `RtNeuralInsert` Model Reset (`native/rfmcore/RtNeuralInsert.cpp`):** Triggers lock-free GRU hidden-state reset (`resetPending_`) on **any** model switch (`NN-TUBE ↔ NN-TAPE` as well as `→ MODEL_OFF`).
- **Coroutine Cancellation Safety (`util/Coroutines.kt`, `BleMidiManager.kt`):** Adds `runCatchingCancellable` (rethrows `CancellationException` and JVM `Error`), applies it across `NpuForgeDeckCard.kt` and `BasicPitchRunner.kt`, replaces the last silent `catch (_: Throwable)` in `BleMidiManager.kt` with `catch (_: Exception)`, and adds `CoroutineSafetyTest.kt`.
- **Embedded Core `v5.70`:** Strict C11 `TSan` POSIX fix (`nanosleep`), DAW `daw_trylock()`, honest VST3 `cardinality = 1`, and single-source `FL_DAW_VERSION_STR`.

## Verification (100% Desktop-Only)
- Android Host: `testDebugUnitTest` (incl. `CoroutineSafetyTest`), `lintDebug` (`0` errors), `:app:detekt` (`0` new issues), and signed R8 Release APK (`FrankenLuccaStudio-5.5.25.apk`).
- Core & Cross-Platform: `audit`, `quick`, `sbc`, `dsp`, Native DAW `CTest 4/4`, and WebAssembly `/demo/` `emu: all ok`.
