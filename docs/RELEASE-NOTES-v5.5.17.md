# FrankenLucca Studio `5.5.17` (Maintenance LTS) — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.62` (Maintenance LTS)  
**Version:** `5.5.17` (`versionCode = 88`, `applicationId = org.frankenlucca.studio`)  
**Lifecycle Status:** **V1 Maintenance LTS** (final planned feature/polish milestone for V1; ongoing bug/security/CI upkeep).

---

## Highlights

### 1. Zero Android Lint Errors (`22 → 0`) & Strict CI Gate
- **Permission & BLE safety:** Explicit `SecurityException` guards in `BleMidiManager.kt` (`disconnect`/`close`) and `RfmMidi.kt` (`bt.name`).
- **LiteRT `@SuppressLint("RestrictedApi")`:** Documented suppression on the intentional `disableAutoFallbackToCpu()` calls across all 6 runners (`BasicPitchRunner`, `HexagonQnnRunner`, `LiteRtRuntimeManager`, `NpuForgeRunner`, `RaveNeuralBridge`, `SymbolicGrooveBridge`).
- **Compose correctness:**
  - `Faceplate.kt`: Replaced `ctx.resources.configuration` read inside `DisposableEffect` with `LocalConfiguration.current` + `rememberUpdatedState`.
  - `SheetPages.kt`: Moved `SettingsPage` `*Store.ensureLoaded(...)` calls from `remember` (returning `Unit`) into `LaunchedEffect(prefs, isTablet)`.
  - `GetFirmware.kt`: Collected `lib.files` via `collectAsState()` instead of reading `.value` inside composition.
  - `MutateConfigPopover.kt`: Replaced unused `BoxWithConstraints` with `Box`.
- **Enforced in CI:** Switched `lint { abortOnError = true }` in `app/build.gradle.kts`.

### 2. Documentation & Workstation Manual Sync
- Updated `README.md` and `docs/WORKSTATION-MANUAL.md` to **`5.5.17` / `Core v5.62 LTS`**, refreshing legacy navigation-knob references to **Live Performance Quad (`MASTER · BPM · CUTOFF · RESO`, `op 112 sub 15`)**, `PROBE SILICON` GPU/CPU status, `LiteRtRuntimeManager` + `onTrimMemory()`, R8 APK size (`~22.2 MB`), and linking **Tutorial 40**.

### 3. Build & Runtime
- Retains full AGP 9.5.0 R8 shrinking (`~22.2 MB`, single `classes.dex`, Room/WorkManager/Startup keep rules verified live on desktop `arm64-v8a` AVD and `OPD2514`), single shared `libfl_wasm3.so`, and all **`558/558`** JVM unit tests.
