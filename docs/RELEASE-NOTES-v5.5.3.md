# FrankenLucca Studio `5.5.3` (`versionCode = 74`) — Release Notes

**Release Date:** 2026-12-28
**Paired Core:** [FrankenLucca Unleashed `v5.52`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.52)

## Highlights
- **Live Visualizers in `DECK › 5 · FX / BUS` (`op 112 sub 13`):**
  - **`MasterTruePeakStrip`:** Live 4× FIR True-Peak (`dBTP`), `LUFS M`, and Master Limiter `GR dB` bar.
  - **`DisprGroupDelayCanvas`:** 64-pt analytical group-delay curve $\tau(\omega)$ (`60 Hz–16 kHz`) with peak `ms`, pole radius `r`, and stage readout when `#60 DISPR` is selected.
  - **`Dyneq8BandGrCanvas`:** 8 hanging dynamic gain-reduction bars (`0..-12 dB`) with geometric frequency labels and active count badge when `#61 DYNEQ` is selected.
- **1-Tap Silicon Delegate Probe (`PROBE SILICON` + `COPY REPORT` in `DECK › DSP/AI`):** Benchmarks real **`NPU`**, **`GPU` (`litert-gpu:2.4.1`)**, and **`CPU` (XNNPACK)** delegates sequentially with `disableAutoFallbackToCpu()` on installed packs or the embedded verified `assets/forge/probe_identity.tflite` (`33,520 B`, `TFL3`). Copies a full diagnostic report to the clipboard for instant inspection.
- **Universal Quick-Jump Palette (`JUMP`) & Contextual Engine Chips (`DeckQuickJumpDialog.kt` / `op 112 sub 14`):** Instant search across all **61 active Insert FX**, **6 `DECK` tabs**, **16 floating drawers**, and **live Core `800×600` LCD pages**, plus 2–3 automatic contextual shortcut chips per engine in the `DECK` header bar.

## Direct Download
- **`FrankenLuccaStudio-5.5.3.apk`** (`org.frankenlucca.studio`, `arm64-v8a`, signed Release build).
- **Verification Status:** Verified 100% on desktop (`testDebugUnitTest` + `releaseApk`); physical `OPD2514` testing remains paused in Remote Desktop-Only Mode.
