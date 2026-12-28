# FrankenLucca Studio `5.4.8` (Android) — Release Notes

Major offline AI Forge, `SMAT 40` parity, and standalone build release (`versionCode = 69`) bundling **[FrankenLucca Unleashed `v5.47`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.47)**.

## What's New in `5.4.8` (`code = 69`)

### 1. `NPU Studio Forge` (`DECK > DSP/AI`) — Offline AI One-Shots & Neural Singing
- **GPL-3.0 Clean SAF Pack Architecture:** Zero generative weights bundled in the APK. Users import open/compatible quantized `.tflite` packs via **`Import .zip`** or **`Import Folder`** (`ForgeModelPackImporter.kt`, `64 KiB` streaming copy into `Documents/FrankenLuccaWorkspace/data/ai_models/<packId>/`).
- **Schema v1 Manifest & Safety Validator (`ForgeModelManifest.kt`):** Enforces `schemaVersion: 1`, safe relative POSIX paths, `TFL3` binary magic verification, `defaultSteps` `2..8`, `P6_SINGING` dual-file (`acoustic` + `vocoder`) requirement, and one-time SPDX license acknowledgment (`licenseSpdx` / `licenseNotice`).
- **Dual-Vendor NPU & Hardware Guards (`HexagonAiCompanion.kt`, `ForgeDeviceGuard.kt`):** Probes **Qualcomm Hexagon HTP** and **MediaTek NeuroPilot APU** with graceful **`"NPU REQUIRED — OFF"`** degradation when unavailable; blocks renders at thermal status `SEVERE` (`3+`), enforces `availMem >= estimatedPeakRamMb + 512 MB`, and auto-pauses audio playback when `estimatedPeakRamMb >= 500 MB`.
- **Sequential `P5`/`P6` Execution (`NpuForgeRunner.kt`) & Atomic Auto-Load (`ForgeWavExporter.kt`):** `P6` closes the `acoustic` model completely before opening `vocoder` to minimize peak RAM. Exports `-1.5 dBFS` normalized **`44.1 kHz` PCM16 WAV** + `smpl` root-note chunk (`<= 2 MiB` `FS1_BUF_CAP`) atomically to `/data/samples/` and triggers **`ED_CRV op 94 sub 54`** to auto-load directly into **`#4 SAMPLE PRO`**, **`#50 GRNSM`**, **`#13 SLICE`**, or **`#68 MOSAIC v2`**.
- **Flagship Compose Card (`NpuForgeDeckCard.kt`):** Mounted cleanly inside **`DECK > DSP/AI`** (`SoundLabV100Panels.kt`) matching Studio's dark/light palette tokens.

### 2. `SMAT 40` `117`-Destination Parity
- Extended `SMAT_DESTS` in `FaceplateState.kt` (and `ModMatrixTest.kt`) with **`WSCAN` (`112`)**, **`TUBE` (`113`)**, **`FEM` (`114`)**, **`XMORPH` (`115`)**, and **`SPATAZ` (`116`)**, keeping the visual modulation matrix grid synchronized with Core `v5.47`.

### 3. Tier A Standalone Build & Dual Pack Support
- **Zero External `FM-1 CFW 2 RFM1` Dependency:** Cleaned `native/CMakeLists.txt` to use internal `${FM1VST}/core-glue/` plus dual `FL_ROOT` discovery (`../FrankenLucca` / `../Felucca Unleashed` / `-DFL_ROOT=`).
- **Fixed Workflow Fallback:** Updated `.github/workflows/sync-about.yml` to target `cibernakaq/FrankenLucca-Studio`.
- **Dual Data Pack Lookup (`BundledDataPackInstaller.kt`):** Accepts both `frankenlucca-*.zip` (primary) and `felucca_unleashed-*.zip` (fallback) seamlessly.

### 4. Bundled Core `v5.47` Highlights
- **`7` New Native `800×600` Core LCD Pages:** `WAVESCAN`, `DUELL VA`, `FEM 3D`, `TUBE RACK`, `SPATIAL`, `XMORPH`, and `FL-AUTO` (`169` pages / `141` `GR_*`).
- **Complete `.f12` Persistence:** `ELPR` (`200 B`, `96 B` legacy compat), `SMX4`, `TUBR`, `DLVA`, `SPAT`, `FEM3`, and sparse `SEQP` chunks.
- **`FDN8` Ambisonics Projection:** Orthogonal Walsh-Hadamard `8→4` ACN/SN3D projection feeding `ul_foa_bus` & MagLS stereo.
- **Deterministic `#32 P5` CI Parity:** `57/57 PASS` under both `-ffp-contract=off` and `-mfma -ffp-contract=fast`.

## Verification
- `.\gradlew.bat testDebugUnitTest --no-daemon`: **`515 / 515 PASS`** (incl. `ForgeManifestAndRunnerTest` & `ModMatrixTest` `117` dests)
- `.\gradlew.bat releaseApk --no-daemon`: **`BUILD SUCCESSFUL`** (`FrankenLuccaStudio-5.4.8.apk`, `versionCode = 69`, standalone build with zero `../FM-1 CFW 2 RFM1` dependency)
- Physical tablet **`OPD2514` (`1b0f0788`)**: Release APK installed and verified (`versionName=5.4.8`, `versionCode=69`, **no `DEBUGGABLE` flag**, `States/` & `RemoteFM1/` preserved).
- Bundled Core `v5.47` passed `audit 8/8`, `quick 11/11`, `sbc 6/6`, `dsp` ALL PASS, `clarity 73/73`, `test_v547_lcd_bridges_qa 52/52`, `test_v547_forge_autoload_qa 11/11`, DAW Release `CTest 4/4`, and Wasm `emu: all ok`.
