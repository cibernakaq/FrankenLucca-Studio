# FrankenLucca Studio 1.1.0

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release paired with **FrankenLucca Unleashed `v1.10`** (`libfm1core_frankenlucca.so` adaptive ARM64 multi-core, `.rfm1` WebAssembly, and native **VST3 / CLAP / LV2** DAW plugins). Version `1.1.0` upgrades the paired workstation engine catalog to **64 selectable engines (`65` total including retired `#1 DIGITAL`)** and **1,917 built-in browsable presets**, adds **`#64 NOISE PRO`**, expands **`#62 FAUNA`** (16 bioacoustic species / 32 presets) and **`#52 VOX PRO` / `#54 VOX SING`**, bundles **14 EN/ES `data_pack/text/*.txt`** singing lyric files, and refreshes all paired `480×360` documentation captures.

## What's New in 1.1.0

### 1. 64-Engine Catalog Parity (`#64 NOISE PRO` & Expanded `#62 FAUNA` / `VOX`)
- **`#64 NOISE PRO` (`32` Voices, `24` Presets):** Adds 8 procedural noise synthesis algorithms (`VELVET`, `PERLIN`, `WDF-NZ`, `RESO-3`, `SHPRD`, `CRACKL`, `BITGLCH`, `DUST3D`) across `NATIVE MC`, `.rfm1`, and the `64`-engine picker.
- **`#62 FAUNA` Expansion (`16` Species / `32` Presets):** Expands bioacoustic physical modeling with 8 additional species (`AYAYMAMA`, `OWL HOOT`, `BARN OWL`, `LION ROAR`, `BELLOW`, `BOVINE MOO`, `CANID BARK`, `BEE BUZZ`) alongside `SONGBIRD`..`CETACEAN`.
- **`#52 VOX PRO` (`11` Tracts) & `#54 VOX SING` (`12` Voices + EN/ES Text Pack):** Adds `BARITN`, `CONTRL`, `MONSTR`, and `SPECTR` vocal tracts and bundles **14** EN/ES `data_pack/text/*.txt` lyric presets in the companion Data Pack.
- **`1,917` Built-In Browsable Presets:** Synchronized across `PRESETS` browser, `Quick Recall 1–4`, `PRST FIND`, and Universal `INIT` (`64/64`).

### 2. Refreshed `480×360` Visual Documentation & Tablet Captures
- **Clean Firmware Screenshots (`docs/images/fw_*.png`):** Re-rendered all `480×360` firmware views with zero stuck `HOLD [...] QUICK` banners and dedicated `EDIT 1` synthesis views for `#58 FRODHES`, `#59 BS-MONO`, `#60 GRIMM`, `#62 FAUNA`, and `#64 NOISE PRO` (`fw_noisepro.png`).
- **Live Tablet Captures:** Synchronized `WORKSTATION-MANUAL.md` and `README.md` for `1.1.0` (`tablet_*.png` refreshed from `OPD2514` running signed Release `1.1.0` + `NATIVE 7C` + `frankenlucca_unleashed-1.10.rfm1`).

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v1.10`** (`frankenlucca_unleashed-1.10.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, and `felucca_unleashed-surge_data_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v1.10
- `frankenlucca_unleashed-1.10.rfm1` (`4,478,874` bytes) SHA-256: `6188616553C0D487EA29086CA1C424C6E82D3783E152A8996E01FC91B4348E62`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `AD39EA0E780A4870950C0A45890E3DC246C98BBC63412D2AD46440BD7ACC47BD`

## Install

1. Download **`FrankenLuccaStudio-1.1.0.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-1.1.0.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-1.1.0.apk` (or `certutil -hashfile FrankenLuccaStudio-1.1.0.apk SHA256` on Windows)
   - `FrankenLuccaStudio-1.1.0.apk` (`31,936,742` bytes) SHA-256: `9AB8C4A407DF3D336A26ED93A7A6AE63E72FAA16A83A568FEF673E1322188C59`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`1.1.0`)

- **Version Guard (`app/build.gradle.kts`, `versions.lock.json`):** `versionCode = 17`, `versionName = "1.1.0"`, paired core `felucca_unleashed = "1.10"`.
- **Final APK & Tablet Verification:** `testDebugUnitTest` (`403` passed, `0` failed, `8` skipped), filtered instrumentation verification on `OPD2514` (`WorkstationFaceplateUiTest`, `UserDspAndNeuralInstrumentedTest`, `RecompositionTest`, `CoreTest` — `15/15` passed), and signed Release-only installation (`versionCode = 17`, `versionName = "1.1.0"`, non-`DEBUGGABLE`, no `.test` package) alongside `frankenlucca_unleashed-1.10.rfm1` and `felucca_unleashed-surge_data_pack.zip`.
