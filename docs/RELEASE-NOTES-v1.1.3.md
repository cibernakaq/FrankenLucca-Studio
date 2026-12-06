# FrankenLucca Studio 1.1.3

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 20`) paired with **FrankenLucca Unleashed `v1.13`** (`libfm1core_frankenlucca.so` adaptive ARM64 multi-core, `.rfm1` WebAssembly, **[Live `480×360` Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/Felucca-Unleashed/demo/)**, and native **VST3 / CLAP / LV2** DAW plugins). Version `1.1.3` expands the vertical playing height of **`4×4 RGB Pads` (`PADS`)** and **`16-Step Skiff` (`SKIFF`)** by hiding the horizontal `RibbonStrip` by default (with **Settings › Keys › `Always show touch strip`** to keep it visible when preferred) while preserving active Pitch/Mod wheels on the left, and pairs with **`v1.13`** core upgrades: **`#12 SAMPLE` (`SAMPLE PRO`)** + 2nd Open-Source `CC0 1.0` SoundFont Data Pack (`/data/soundfonts/`), **`#51 PHYS 2`** Helmholtz **`OCARNA`** + 6 Ocarina presets, **`#19 DRONE`** 8-voice polyphony, and clean Browser Wasm `/demo/`.

## What's New in 1.1.3

### 1. Taller `4×4 RGB Pads` & `16-Step Skiff` + `Always show touch strip` (`Settings › Keys`)
- **Expanded Vertical Pad & Step Height (`FaceplateLayout.effectiveKeybedRect`):** In **`PADS` (`HostKeybedMode.PERF_PADS_4X4`)** and **`SKIFF` (`HostKeybedMode.STEP_STRIP_16`)**, the horizontal `RibbonStrip` is now hidden by default so the bottom bay expands upward into the ribbon area and inter-bay gap—giving `4×4 RGB Pads` and `16-Step Skiff` noticeably taller, easier-to-play targets while staying within the `<= 40%` viewport height budget.
- **Pitch & Mod Wheels Preserved:** The left-hand **`PB`** and **`MOD`** wheels (`WorkstationWheelBay`) remain active and unobstructed on the left across all 4 surface modes.
- **`Always show touch strip` Toggle (`KeybedSettingsStore.alwaysShowRibbon`):** Added in **Settings › Keys** (`SheetPages.kt`, off by default) for players who want the horizontal `RibbonStrip` (`PITCH`, `MOD`, `XYZ`, `SPICE / DICE`) always visible above `PADS` and `SKIFF`.

### 2. Paired `v1.13` Core: `SAMPLE PRO` `.sf2` + Data Pack 2, Helmholtz `OCARNA` & 8v `DRONE`
- **`#12 SAMPLE` (`SAMPLE PRO`) & `/data/soundfonts/` Data Pack 2:** Bundled `v1.13` native and `.rfm1` cores include 4-point Cubic Hermite interpolation, a key-tracked TSVF multimode filter (`LP`/`BP`/`HP`), 64-sample raised-cosine loop crossfades, stereo `WID`, a clean-room SoundFont 2.04 (`.sf2`) + `.sfz` parser, **`64` curated presets**, and auto-loading from `/data/soundfonts/` for the **2nd Open-Source `CC0 1.0` SoundFont Data Pack (`felucca_unleashed-soundfont_pack.zip`, 19 `.sf2` + 3 `.sfz` instruments)** with graceful fallback to built-in CC0 waveforms when absent.
- **`#51 PHYS 2` Helmholtz `OCARNA` Model (`32` Presets):** Adds the 5th waveguide/cavity model (`OCARNA` Helmholtz vessel flute with edge-tone chiff, ceramic `BODY`, and dual-chamber `SYMP`) and **6 Ocarina presets** (`ALTO C OC`, `SOPRNO OC`, `BASS C OC`, `PRECOLUMB`, `DBL OCARN`, `FAIRYWIND`).
- **`#19 DRONE` 8-Voice Polyphony:** Upgrades `DRONE` to true **8-voice per-voice polyphonic state** (`DRONE_POLY = 8`) with dynamic polyphony gain scaling across all 6 coupled/`CELL` topologies.
- **Live Browser Wasm `/demo/` & `1,989` Audited Slots:** Pairs with the working `480×360` WebAssembly browser demo (`/demo/`) and full **64-engine / 1,989-slot** loudness & headroom verification (`0` silent, `0` NaN, `0` clipping).

### 3. Verification & Test Parity
- Verified via JVM unit suites (`WorkstationLayoutTest.ribbonVisibilityAndExpandedBottomSurfaceAcrossAllKindsAndModes`, `Pads4x4RgbModesTest`, `WorkstationSysExTest`, `VersionGuardTest`) and Android instrumentation parity (`WorkstationUiTest`, `CoreTest`, `FrankenLuccaStressTest`).

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v1.13`** (`frankenlucca_unleashed-1.13.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v1.13
- `frankenlucca_unleashed-1.13.rfm1` (`4,506,157` bytes) SHA-256: `662a84ac95e6fd273ee5a2d7ce13071c3e68ee70a57c084dda1bf11cdc3ba54c`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

## Install

1. Download **`FrankenLuccaStudio-1.1.3.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-1.1.3.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-1.1.3.apk` (or `certutil -hashfile FrankenLuccaStudio-1.1.3.apk SHA256` on Windows)
   - `FrankenLuccaStudio-1.1.3.apk` (`32,029,674` bytes) SHA-256: `f9b91b1151c974dd189b8dc50b120ecd232efaec652abab3b2b98baf6411f356`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`1.1.3`)

- **Version Guard (`app/build.gradle.kts`, `versions.lock.json`):** `versionCode = 20`, `versionName = "1.1.3"`, paired core `felucca_unleashed = "1.13"`.
