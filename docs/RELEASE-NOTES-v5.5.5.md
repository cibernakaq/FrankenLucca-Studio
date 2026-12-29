# FrankenLucca Studio `5.5.5` (`versionCode = 76`) — Release Notes

**Paired Core:** FrankenLucca Unleashed `v5.53` (unchanged)

## Highlights

- **SELinux-Safe Vendor-Gated NPU Diagnostics & Preloading (`NpuForgeRunner.kt`):**
  - Preloads only the matching vendor's LiteRT dispatch & compiler plugin libraries (`LiteRtDispatch_Qualcomm` / `LiteRtCompilerPlugin_Qualcomm` on Snapdragon, or `MediaTek` equivalents on Dimensity) via `System.loadLibrary()` — zero `cacheDir` symlinks (100% Android 10+ W^X / SELinux safe).
  - Gates `CompiledModel.QualcommOptions` strictly to Qualcomm SoCs.
  - Falls back cleanly from custom `DispatchLibraryDir`/`CompilerPluginLibraryDir` `Environment` to default `Environment.create(ctx)` for NPU probes.
  - **`PROBE SILICON` Full Root-Cause Reporting:** Unwraps the complete exception cause chain (`formatThrowableChain`), logs `Preload:` (`System.loadLibrary` outcomes) and `Libs:` (`libLiteRt*.so` + read-only `/vendor/lib64` check for `libQnnHtp.so`/`libQnnSystem.so`/`libcdsprpc.so`/`libneuron_adapter.so`) directly into the UI card and **`COPY REPORT`**.
- **Top-of-Drawer UX Polish:**
  - Moved **`NPU STUDIO FORGE`** (with **`PROBE SILICON`**) to the **very top** of **`DECK › DSP / AI`** (above *Bytebeat* and *Offline TTS*), so zero scrolling is needed.
  - Displays a live active-silicon badge (e.g. `GPU · 1ms` / `NPU · Xms`) beside the card title after probing.

## Verification

- Confirmed `GPU: OK (81ms compile, 1ms infer)` on `OPD2514` (`SM8850P` / `qcom`) in `5.5.4`.
- Desktop-only verification (`OPD2514` untouched): `check_versions.py --target all`, `audit_static_invariants.py`, Android `testDebugUnitTest` (incl. expanded `ForgeSiliconProbeTest`), and signed Release APK (`FrankenLuccaStudio-5.5.5.apk`).
