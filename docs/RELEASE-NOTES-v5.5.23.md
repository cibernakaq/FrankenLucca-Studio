# FrankenLucca Studio `5.5.23` (V1 Gold) — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.68`  
**Version:** `5.5.23` (`versionCode = 94`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Embeds **V1 Gold `FrankenLucca Unleashed v5.68`** (Top-6 CPU engines **`1.74×` faster combined**, `#88 MODULAR-X` isolated → **`72` zero-GPL Core files / `39,165` LOC `9.8%`**, **`65/65` standalone C11 proof**, **`2,404`-case parser fuzz CI suite**) plus **Android `Ola R7` Kotlin God-file splits (`−3,903` LOC)**.

## What's New

### Embedded Core (`FrankenLucca Unleashed v5.68` — V1 Gold)
- **Top-6 CPU SIMD/Hoisting Optimization (`chord4`, `32` frames @ `44.1 kHz`):**
  - `#95 PORT-HAM`: `126.81 → 42.27 µs` (**`3.00×`**)
  - `#93 ITER-MOD`: `130.25 → 45.73 µs` (**`2.85×`**)
  - `#85 TAPE-TRON`: `130.47 → 72.79 µs` (**`1.79×`**)
  - `#78 GLISSON`: `106.16 → 65.97 µs` (**`1.61×`**)
  - `#83 WAVELET`: `124.70 → 90.67 µs` (**`1.38×`**)
  - `#55 HYPER8`: `114.97 → 103.16 µs` (**`1.11×`**)
  - Combined Top 6: **`733.36 → 420.59 µs` (`1.74×`, `−42.6%`)** with **`0 / 73` engines flagged** in `diff_engine_audio_qa.py`.
- **Final Engine Isolation (`#88 MODULAR-X`):** Isolated into `firmware/src/fl_orig/kernels/modular_x_kernel.h` (`767` LOC), raising Core `ISOLATED_ZERO_GPL` to **`72` files / `39,165` LOC (`9.8%`)** and `test_fl_orig_kernels_standalone` to **`65/65 PASS`** (native + scalar + ARM64 NDK clang `-Werror`).
- **Core `Ola R7` Splits (`−5,059` LOC):** `editor_crv.c` (`6,504 → 2,503` LOC → `ed_crv_ws_ops.c` + `ed_crv_ext_ops.c`) and `ui_graph.c` (`6,971 → 5,913` LOC → `ui_graph_home_hd.c`).
- **Parser Fuzz Hardening:** Added `tests/test_parsers_fuzz_asan.c` (**`2,404` deterministic cases, `bad_state=0`**) as the 7th CI `ASan+UBSan` suite; enabled `/W3` / `-Wall -Wextra` on `userdsp_wasm.cpp` in `daw/CMakeLists.txt`.

### Android Host — `Ola R7` Kotlin Splits (`−3,903` LOC, Zero Behavior Change)
- `SoundLabV100Panels.kt`: `3,874 → 1,121` LOC → `SoundLabUserDspAiPanels.kt` (`1,753` LOC) + `SoundLabMixerSurgePanels.kt` (`1,109` LOC)
- `WorkstationControls.kt`: `3,507 → 2,357` LOC → `WorkstationKnobsAndRails.kt` (`1,214` LOC)

## Verification (100% Desktop-Only)
- Core: `audit` (`17/17`) · `quick` (`14/14`) · `sbc` (`6/6`) · `dsp` (`28/28`) · `clarity` (`0` engine flags) · `diversity` (`73/73`, `low_div=0`) · `bench` (`3/3`, `0` NaN) · `v539` (`5/5`) · `65/65` standalone · `2,404` fuzz cases.
- Android Host: JVM unit tests (`testDebugUnitTest`), `lintDebug`, and signed R8 Release APK (`FrankenLuccaStudio-5.5.23.apk`) verified on desktop.

### Deep Documentation Refresh & New `Tutorial 44`
- Updated [`docs/WORKSTATION-MANUAL.md`](WORKSTATION-MANUAL.md) to `5.5.23` (`versionCode = 94`) / `v5.68` (V1 Gold) and linked **[Tutorial 44 — V1 Gold: Portable SIMD Optimization, 65/65 Isolation & Parser Fuzz CI](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/44_v1_gold_simd_top6_isolation_and_parser_fuzz_ci.md)**.
