# FrankenLucca Studio `5.2.1` (`versionCode = 42`) — Release Notes

**Paired Core:** [`FrankenLucca-Unleashed v5.21`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.21) (`cibernakaq/FrankenLucca`)

## What's New in `5.2.1`

- **Multi-Core `float32` Clarity Fix (`#82 PLATE-2D` & `#81 PHASE-VOC`):**
  - Updated embedded `libfm1core_frankenlucca.so` (`v5.21`, `arm64-v8a` `FELUCCA_CPU2=1`) with `ENG_CAP_NO_PAR_VOICES` protection for `PHASE-VOC`, `PLATE-2D`, `RAVE-AI`, and `NEURAL`, eliminating cross-thread race noise when Note 2+ overlaps active tails on Android multi-core hardware, alongside 1280-sample STFT priming and 64-sample plate crossfading.
- **2-Stage Flute Breath Realism (`#51 PHYS 2`):**
  - Ships updated `WG_JET` two-stage breath turbulence (natural `65–110 ms` initial chiff tapering `-6 dB` into clean tonal sustain) with recalibrated pure orchestral flutes vs. breathy world flutes (`Quena`, `Panpipe`, `Shakuhachi`, `Xiao`).
- **`3,197` Factory + `641` Embedded Surge XT Presets (`3,838` Total Out-of-the-Box):**
  - Synced `app/src/main/assets/packs/factory_catalog.json` (`72` engines, **`3,197` audited factory presets**) with `+36` new natural phenomena and spatial weather presets (`#64 NOISE PRO` `64`, `#73 TEXTURA` `44`, `#87 SWARM-3D` `40`), recalibrated loudness trims (`preset_trim_lut.h`), and Pre-Columbian/modern Andean & Afro-Peruvian presets.
- **Documentation & Showcase Polish:**
  - Linked six new deep synthesis tutorials (**Tutorials `23a–24c`**) covering `TAPE-TRON`, `COLLIDE-NL`, `SWARM-3D`, `RAVE-AI v2` + `PHASE-VOC v2`, `PLATE-2D` + `PHYS 2` + `PULSAR v2`, and `NOISE PRO` + `TEXTURA` + `MOSAIC v2`, alongside updated Android `PresetBrowserOverlay` / `SheetPages` polish.

## Verification

- **Android JVM Suite (`.\gradlew.bat testDebugUnitTest`):** Passed (`0` failures across all tests including `PresetCatalogTest` `3,197 + 641` and `WorkstationSysExTest` `5.2.1 / code 42`).
- **Signed Release Build (`.\gradlew.bat releaseApk`):** `FrankenLuccaStudio-5.2.1.apk` verified on physical tablet `OPD2514` (`1b0f0788`) with `NO DEBUGGABLE` flag and companion Surge / SoundFont Data Packs intact.
- **Paired Core C/DAW/Wasm Audits:** All 10 firmware C audit suites (`0` failures), `test_multicore_voice_safety` (`FELUCCA_CPU2=1`, `14/14` pass), `4/4` DAW CTests, and Wasm `/demo/` tests pass.
