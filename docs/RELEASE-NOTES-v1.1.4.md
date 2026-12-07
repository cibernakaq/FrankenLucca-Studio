# FrankenLucca Studio 1.1.4

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 21`) paired with **FrankenLucca Unleashed `v1.14`** (`libfm1core_frankenlucca.so` adaptive ARM64 multi-core, `.rfm1` WebAssembly, **[Live `480×360` Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/Felucca-Unleashed/demo/)**, and native **VST3 / CLAP / LV2** DAW plugins). Version `1.1.4` introduces the **Bidirectional Standard MIDI File (`.mid`) Import & Export Studio** (`SheetPageId.MIDI_FILES`, `ACTION_VIEW` `.mid`/`.midi` file-manager opening, interactive `1 / 4 / 7+` track mapping strategies, and Pattern / `SONG Chain` `.mid` export over `ED_CRV op 125`), paired with **`v1.14`** native SMF parsing/export and `/data/midi/` (`FS1_KIND_MIDI`) Virtual Cart support.

## What's New in 1.1.4

### 1. Bidirectional Standard MIDI File (`.mid`) Studio (`SheetPageId.MIDI_FILES`)
- **Accessible from Two Entry Points + Android `ACTION_VIEW`:** Open **Controls › MIDI Files (.mid)** or **MIDI & audio › MIDI Files (.mid)**, or tap any `.mid` / `.midi` file in an Android file manager (`audio/midi`, `audio/x-midi`, `application/x-midi`, `*.mid`, `*.midi`) to launch straight into the import planner.
- **1-, 4-, and 7+-Track Mapping Strategies (`MidiProjectMapper` & `MidiFileBridge`):**
  - **1 Track (`Quick 1-Tap Import`):** Route straight into the active track (`Auto`) or explicitly choose `T1..T4`.
  - **2–4 Tracks:** Clean `1:1` assignment into `T1..T4` with Channel 10 mapped automatically to `#10 DRUM`.
  - **7+ Tracks:** Interactive **`Smart 4-Track`**, **`Multi-Map`**, **`Merge Roles`** (Bass / Chords / Lead / Drums), and **`Long Song (>512)`** (splits songs longer than `512` steps into sequential pattern slots + `SONG Chain`).
  - **Controls & Live Preview:** Toggle **`Assign GM → Synth Engines`** vs **`Keep track sound`**, **`Clear unused tracks`**, and **`Step Quantize`** (`Auto`, `1/16`, `1/8`, `1/4`), with a live **`Resulting T1–T4 Preview`** telemetry strip reporting kept notes, `>4v cap` thinning, and `chain slots`.
- **Pattern & `SONG Chain` `.mid` Export (`ED_CRV op 125`):** Export the active Pattern (**`Export Pattern (.mid)`**) or full `SONG Chain` (**`Export Song Chain`**) in **`Type 1 (4 Tracks + Tempo)`** or **`Type 0 (Single Track)`**, then persist via **`Save .mid File…`** (SAF `CreateDocument`), **`Share .mid…`** (`FileProvider`), or **`Save to Firmware /data/midi/`**.

### 2. Paired `v1.14` Core: `ul_midi_file` + `FS1_KIND_MIDI` (`/data/midi/`) + `ED_CRV op 125`
- Bundled `v1.14` native (`libfm1core_frankenlucca.so`) and `.rfm1` cores include `ul_midi_file.c/.h`, `SAVE > FILES > MIDI` (`/data/midi/`, `[EXP TYPE1.MID]`, `[EXP SONG.MID]`), and chunked SysEx `ED_CRV op 125` upload/download with CRC-32 verification.
- Also preserves all `v1.13` / `1.1.3` upgrades (`#12 SAMPLE PRO` `.sf2` + Data Pack 2, `#51 PHYS 2` Helmholtz `OCARNA`, 8-voice `DRONE`, taller `PADS` / `SKIFF` surfaces, Launchkey MK4 RGB/OLED sync).

### 3. Verification & Test Parity
- **`verifyVersions`:** OK (`versionName = "1.1.4"`, `versionCode = 21`, paired core `felucca_unleashed = "1.14"`).
- **`testDebugUnitTest`:** `66` suites / `429` tests / `0` failed / `0` skipped.
- **`connectedDebugAndroidTest` (`OPD2514`):** `29` suites / `144` tests / `0` failed / `11` skipped (`AssumptionViolatedException`).

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v1.14`** (`frankenlucca_unleashed-1.14.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v1.14
- `frankenlucca_unleashed-1.14.rfm1` (`4,540,348` bytes) SHA-256: `57b803cfb5b40339160ab2ffce3218e7b4f21f81591ec85cb0e5659cfc8f1c76`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

## Install

1. Download **`FrankenLuccaStudio-1.1.4.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-1.1.4.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-1.1.4.apk` (or `certutil -hashfile FrankenLuccaStudio-1.1.4.apk SHA256` on Windows)
   - `FrankenLuccaStudio-1.1.4.apk` (`32,308,438` bytes) SHA-256: `5c3910fad469705259aeb73a901f8fe9beba1265b8a13d53ac61ffd323a9f37e`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`1.1.4`)

- **Version Guard (`app/build.gradle.kts`, `versions.lock.json`):** `versionCode = 21`, `versionName = "1.1.4"`, paired core `felucca_unleashed = "1.14"`.
