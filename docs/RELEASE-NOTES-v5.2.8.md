# FrankenLucca Studio `5.2.8` (`versionCode = 49`) — Flagship Release Notes

**Paired Core:** [`FrankenLucca-Unleashed v5.28`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.28) (`cibernakaq/FrankenLucca`)

## Highlights (`5.2.3` → `5.2.8`)

### Flagship UI & Performance Workflow
- **Preset Browser `ENG | ALL` Default Filter & Named Setlists:** Opens filtered to the active engine (`ENG`) in alphabetical ALL-CAPS order with `INIT` pinned first, toggles cleanly to all **`3,780`** patches (`3,139` Factory + `641` Surge XT Base), persists filter state across sessions, and adds custom named live-performance setlists (`NamedSetlistStore.kt`).
- **`SMAT 40` `VIA` Modifier Column:** Every modulation slot in `ModMatrixOverlay.kt` now exposes an inline `VIA` modifier pill (`-` → `MODW`, etc.).
- **`DECK · v5.28` `2 · FLT` `EQ4 + SPECTRUM`:** Added live 4-band `EQ4 + SPECTRUM` (`80 · 380 · 1.8k · 8k`, `LOW/LO-M/HI-M/AIR`) alongside `DRAW FLT 16-BAND EQ`, plus `Mixer8ChDeckCard`, `MotionLanesDeckCard`, `SampleKeyzoneDeckCard`, and `ModularXPatchBayCard`.
- **Floating Square `XYZ 1:1` Drawer + `ORBIT` Physics Mode:** Repositionable square floating drawer with `ORBIT` elliptical drift (`XYZ Magnetic Orbit ON`), live Z-bar animation, tightened compact target pill row so `VECTOR | GRIDS | WAYPNTS | MOSAIC` render completely unclipped at default `M` (`94%`) width, and subtle edge-fade **`›`** scroll cues.
- **BLE MIDI, SMF Importer & Transport:** Dedicated `BleMidiManager.kt`, upgraded SMF importer supporting per-track engine & preset assignment, `PAUSE/RESUME` transport synced with core `v5.28`, `Mod Wheel` range configuration, and compact keybed scale-guide pips with active chord readout.
- **Offline TTS Companion:** Added `OfflineTtsSynthesizer.kt` paired with the new `#54 TTS-VOX` engine slot.

### Paired `v5.28` Core & Clean Native Build
- Bundled **`libfm1core_frankenlucca.so` (`v5.28`, `arm64-v8a` `FELUCCA_CPU2=1`)**: `67` consolidated Flagship-First engines (`#54 TTS-VOX`, `#88 MODULAR-X`, `#89 PIANO-PM`, `#90 ADDITIVE-64`, `YAYBAHAR` + 10 `Sizhu` Silk & Bamboo presets on `#51 PHYS 2`), `53` insert FX (`IT_OTT3B`), `30` ARP modes, ARM64 NEON vectorization across heaviest engines, and `ul_showcase.c` Dual-Engine B fix.
- Promoted `resampler.h` into `native/rfmcore/resampler.h` so `vendor/FM1VST` stays clean and unmodified for reproducible CI builds.

## Verification

- **Android JVM Suite (`.\gradlew.bat testDebugUnitTest`):** Passed (`476/476`, `0` failures, `5.2.8 / code 49`).
- **Physical Tablet `OPD2514 (1b0f0788)` Tier `full` (`connectedDebugAndroidTest`):** **16/16 classes PASS** (incl. `MidiEngineTest`, `UiControlsExhaustiveTest`).
- **Signed Release APK (`.\gradlew.bat releaseApk`):** `FrankenLuccaStudio-5.2.8.apk` installed Release-only on `OPD2514` (`versionName=5.2.8`, `versionCode=49`, no `DEBUGGABLE`, no `.test`, `States/`, `RemoteFM1/`, and Data Packs intact).
- **Live Manual Walkthrough on `OPD2514`:** Verified `Home WS` 4:3 display, `Preset Browser` `ENG|ALL` persistence, `#89 PIANO-PM` (`C14% R3%`), `#90 ADDITIVE-64` (`C12% R3%`), `SMAT 40 VIA`, `DECK · v5.28` `EQ4 + SPECTRUM`, `XYZ 1:1` `ORBIT` + unclipped `MOSAIC` pill row, and clean `logcat` (`0` crashes / ANRs / SIGSEGV / xruns).
