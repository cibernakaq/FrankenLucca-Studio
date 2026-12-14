# FrankenLucca Studio `5.0.1` (`versionCode = 38`) Release Notes

**Release date:** 2026-12-14  
**Embedded Core:** **FrankenLucca Unleashed `v5.01`** (`NATIVE MC` `float32`, `800×600` HD UI, `32v / 8p` disableable per track w/ `T5..T8` tap auto-enable, `69` curated engines across `8` families, `2,460` calibrated presets w/ `32`-char names)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v5.01`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `5.0.1` — Expanded `Sound Lab › DSP/AI` (`UserDspSafScanner`, `1V–16V`, `MPE Bend`, `CC`/`LRN`), Complete Obsidian Cockpit Controls Migration & Clean `v5.01` Core

### 1. Expanded `Sound Lab › DSP/AI` (SAF Scanner, `1V–16V`, `MPE Bend` & Direct `LRN`/`CC`)
- **Recursive SAF `.wasm` + `.json` Scanner (`UserDspSafScanner`):** Scans SAF-mounted trees (depth 2) alongside `DataFolder` and local/shared directories for `.wasm` modules and companion `.json` metadata (`8 MiB` `.wasm` / `512 KiB` `.json` bounds) with deduplicated merging, **`MOUNT SAF`** / **`RESCAN SAF`** actions, and module filter chips (`tablet_ai_seq.png`).
- **Expanded `UserDspWasm` Polyphony & Expression:** Raises native `UserDspWasm` voice ceiling (`kMaxPolyVoices = 32`), adds selectable **`1V | 2V | 4V | 8V | 16V`** polyphony chips, configurable **`MPE Bend` (`±2 / ±12 / ±24 / ±48 st`)**, **`RESET TRAP`**, and live `active_voices` / `mpe_bend_range` / `param_ccs` telemetry.
- **Direct MIDI Learn (`LRN`) & `CC` Badges on `P1..P8`:** Registers `UDSP1..UDSP8` in `MidiMap`, allowing one-tap **`LRN`** binding (`LearnFeed.startAndPick`) and per-parameter **`CC <n>`** assignment without leaving `Sound Lab › DSP/AI`.

### 2. Full Obsidian Hardware Cockpit Polish (Zero Material3 Sliders/Switches)
- **Hardware-Uniform Faceplate & Studio Deck:** Introduces `DeckToggleSwitch` alongside `DeckSliderRow` and migrates all **21** remaining legacy Material3 `Slider` and `Switch` controls across `SoundLabPanel`, `SoundLabV100Panels`, `DeckMutateSeqMidiTab`, `SoundLabAiSeqPanel`, `GenLabInteractiveCard`, `AudioToMidiSheet`, and `StepPLockOverlay` (`tablet_vitalis_wt.png`, `tablet_sound_lab.png`).

### 3. Embedded `FrankenLucca Unleashed v5.01` Core
- Syncs embedded `fm1core_frankenlucca` native `float32` engine & `factory_catalog.json` (`ENG_LOFI_UL` cleanly decoupled in `ul_lofi_bank.h`, zero dirty `firmware/engines` submodule).

---

## Verification (`5.0.1` / `versionCode = 38`)
- `:app:verifyVersions`: Synchronized (`versionName = 5.0.1`, `versionCode = 38`, paired core `v5.01`).
- **JVM Unit Tests (`:app:testDebugUnitTest`):** 100% passing including `UserDspSafScannerTest` and updated `WorkstationSysExTest`.
- **UiControlsExhaustiveTest (`OPD2514` physical tablet):** **`4/4` instrumentation tests passing (`0` failures, `0` skipped)** across `WS`-only faceplate, `1.50×` default scale, `DECK` toggle, 6-tab Obsidian Studio Deck, `Sound Lab › DSP/AI` controls (`MOUNT SAF`, `1V–16V`, `MPE Bend`, `CC`/`LRN`), `MUTATE`, `PADS`, and non-return Mod Wheel contract.
- **Audio QC v5 (`test_audio_quality_master_qc`):** **`69` engines**, **`2,460` audited presets**, `0` single-note/chord saturations, `0` clipping, `0` NaNs.
- **Signed Release APK (`FrankenLuccaStudio-5.0.1.apk`):** Deployed Release-only on physical tablet (`NO DEBUGGABLE`, `.test` uninstalled) with refreshed `800×600` visual captures.
