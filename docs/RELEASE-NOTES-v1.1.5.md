# FrankenLucca Studio 1.1.5

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 22`) paired with **FrankenLucca Unleashed `v1.15`** (`libfm1core_frankenlucca.so` adaptive ARM64 multi-core, `.rfm1` WebAssembly, **[Android-Parity Live Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/Felucca-Unleashed/demo/)**, and native **VST3 / CLAP / LV2** DAW plugins). Version `1.1.5` adds the **`Hybrid 4 Synth + 12 GM Bus`** multi-instrument `.mid` playback router (keeping **4 live synth tracks `T1..T4`** with 16-channel SoundFont accompaniment over `ED_CRV op 125 sub 3`), ships the bundled `v1.15` **64-Engine Frontier DSP** core (`PolyBLAMP`, `ADAA1`, `4-pt Cubic Hermite`, `Constant-Power Panning`, `5-band Mipmaps`, selective `2×` Oversampling & `VITALIS PADsynth`), and pairs with the new **[Tutorial 11 — Ordered Installation & Setup Guide](https://github.com/cibernakaq/Felucca-Unleashed/blob/main/docs/tutorials/11_installation_setup_order_guide.md)**.

## What's New in 1.1.5

### 1. Hybrid `4 Synth + 12 GM Bus` Multi-Instrument MIDI (`SheetPageId.MIDI_FILES`, `ED_CRV op 125 sub 3`)
- **Play Full 5–16 Track `.mid` Arrangements Without Breaking `T1..T4` (`MidiProjectMapper` & `MidiFileBridge`):** Default **`4 Synth + GM Bus`** (`MidiMappingStrategy.HYBRID_16CH`) strategy routes up to **4 hero parts** (`Bass`, `Lead`, `Chords`, `Drums`) onto Felucca's full 64-engine synthesizer tracks **`T1..T4`**, while keeping all remaining MIDI channels (`up to 16`) active simultaneously in firmware **`ul_gm_bus`** (`32`-voice polyphonic SoundFont PCM renderer).
- **Interactive Per-Channel Router (`MidiFileSheet`):** Assign each detected MIDI track/channel cleanly (`T1 | T2 | T3 | T4 | GM | Off`), toggle **`Bus ON/OFF`**, **`Mute GM`**, or adjust **`Backing Vol`** in real time over `ED_CRV op 125 sub 3` (`WorkstationSysEx.SUBOP_MIDI_GM_CONFIG`).
- **Flexible GM Sound Sources:** Automatically prioritizes user **`/data/soundfonts/gm_default.sf2`**, falls back cleanly to **Data Pack 2 `CC0` `.sf2` instruments**, and includes a built-in algorithmic GM synth fallback so multi-instrument `.mid` songs sound complete even offline.

### 2. Paired `v1.15` 64-Engine Frontier DSP Modernization & Android-Parity Web `/demo/`
- **Bundled Native `libfm1core_frankenlucca.so` & `.rfm1` (`v1.15`):** Includes C1 **`PolyBLAMP`** triangle oscillators (`+15.2 dB` SFDR), **`sine_i()`** LUT upgrade (`+31.3 dB` SFDR), **`ADAA1`** antiderivative saturators (`+12.0 dB` SFDR), **4-point Cubic Hermite** table/delay interpolation (`+19.7 dB` SFDR), **Constant-Power `sin/cos` stereo panning**, **5-band mipmaps** (`FMX`/`HYPER8`), **PolyBLEP sync & metallic drums**, selective **`2×` oversampling**, and **`VITALIS PADsynth`**.
- **Ordered Installation Guide & Android-Style Web Demo:** Companion **[Tutorial 11](https://github.com/cibernakaq/Felucca-Unleashed/blob/main/docs/tutorials/11_installation_setup_order_guide.md)** clarifies the exact 5-step install order (`Studio APK -> /data/ & .rfm1 -> Surge Pack 1 -> SoundFont Pack 2 -> 60s Check`), alongside the redesigned Android-style `/demo/` WebAssembly console.

### 3. Verification & Test Parity
- **`verifyVersions`:** OK (`versionName = "1.1.5"`, `versionCode = 22`, paired core `felucca_unleashed = "1.15"`).
- **`testDebugUnitTest`:** `66` suites / `432` tests / `0` failed / `0` skipped.
- **`connectedDebugAndroidTest` (`OPD2514`):** `29` suites / `144` tests / `0` failed / `11` skipped (`AssumptionViolatedException`).

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v1.15`** (`frankenlucca_unleashed-1.15.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v1.15
- `frankenlucca_unleashed-1.15.rfm1` (`4,594,779` bytes) SHA-256: `a0c4533b617ded1f1ab2df96ddf78950dcc8c7f934b2554c3022de847e5a6d99`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

## Install

1. Download **`FrankenLuccaStudio-1.1.5.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone (see **[Tutorial 11 — Ordered Installation Guide](https://github.com/cibernakaq/Felucca-Unleashed/blob/main/docs/tutorials/11_installation_setup_order_guide.md)** for the full step-by-step sequence with Data Packs 1 & 2).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-1.1.5.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-1.1.5.apk` (or `certutil -hashfile FrankenLuccaStudio-1.1.5.apk SHA256` on Windows)
   - `FrankenLuccaStudio-1.1.5.apk` (`32,385,434` bytes) SHA-256: `eecdaa3367c134668a737cfe66e59ccb8f07bf68c5c53c87e66c1a0d9e929e67`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`1.1.5`)

- **Version Guard (`app/build.gradle.kts`, `versions.lock.json`):** `versionCode = 22`, `versionName = "1.1.5"`, paired core `felucca_unleashed = "1.15"`.
