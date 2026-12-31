# FrankenLucca Studio `5.5.24` (V1 Gold Final) — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.69`  
**Version:** `5.5.24` (`versionCode = 95`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Unifies `UserDspWasm.cpp` / `wasm3` to single-source Core (`−2,568` LOC duplicate C++ deleted), adds `Ola R8` splits (`−6,791` LOC Core+Kotlin), embeds `v5.69` 2nd-wave SIMD Top-6 speedups (**`1.67×`**, `1.71×` across Top 12 with `v5.68`), and adds `TSan` (Core CI) + `dev.detekt 2.0.0-alpha.8` (Android CI).

## What's New
- **Single-Source `UserDspWasm` & `wasm3`:** Deleted duplicate `native/rfmcore/UserDspWasm.cpp` (`−2,568` LOC); `libfl_wasm3.so` now compiles Core `userdsp_wasm.cpp` + `third_party/wasm3` once and exports `FL_USERDSP_API` to both `librfmcore.so` and `libfm1core_frankenlucca.so` (with thin alias header + standalone stub fallback). Also moved `FL_ROOT` detection above `FL_HAS_ORIG_SYMGROOVE=1`.
- **`Ola R8` Kotlin Split (`−1,409` LOC):** `PresetBrowserOverlay.kt` (`2,476 → 1,067` LOC) split into `PresetBrowserColumns.kt` (`724` LOC) + `PresetBrowserDialogs.kt` (`770` LOC). Core `Ola R8` trimmed `−5,382` LOC across `ui_graph.c`, `ts_ui.c`, `ui.c`, and `voice.c`.
- **2nd-Wave Portable SIMD (`v5.69`):** `#65 PULSAR` **`2.02×`**, `#52 VOX PRO` **`1.87×`**, `#86 COLLIDE-NL` **`1.83×`**, `#57 SEEDS` **`1.63×`**, `#73 TEXTURA` **`1.62×`**, `#87 SWARM-3D` **`1.25×`** — combined `599.90 → 359.46 µs` (**`1.67×`, `−40.1%`**) with **`0 / 73` engines flagged** in `diff_engine_audio_qa.py`.
- **CI Hardening:** Added `dev.detekt 2.0.0-alpha.8` (`config/detekt/detekt.yml`, `102`-entry baseline, `0` new issues) to `android-ci.yml` and `TSan` (`tests/test_mc_posix_tsan.c`) to Core CI.

## Verification (100% Desktop-Only)
- Core: `audit` (`17/17`) · `quick` (`14/14`) · `sbc` (`6/6`) · `dsp` (`28/28`) · `clarity` (`0` engine flags) · `diversity` (`73/73`, `low_div=0`) · `bench` (`3/3`, `0` NaN) · `v539` (`5/5`) · `65/65` standalone · `2,404` fuzz cases · `TSan` host functional pass.
- Android Host: JVM unit tests (`testDebugUnitTest`), `lintDebug` (`0` errors), `detekt` (`0` new issues), and signed R8 Release APK (`FrankenLuccaStudio-5.5.24.apk`) verified on desktop.

**Guide:** See [Tutorial 45 — V1 Gold Final: Single-Source UserDspWasm, Top-12 SIMD (1.71×), Ola R8 & TSan/detekt CI](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/45_v1_gold_final_userdsp_simd_top12_ola_r8_and_tsan_detekt_ci.md).
