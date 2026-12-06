# FrankenLucca Studio 1.1.2

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 19`) paired with **FrankenLucca Unleashed `v1.12`** (`libfm1core_frankenlucca.so` adaptive ARM64 multi-core, `.rfm1` WebAssembly, **[Live `480×360` Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/Felucca-Unleashed/demo/)**, and native **VST3 / CLAP / LV2** DAW plugins). Version `1.1.2` introduces **Novation Launchkey 49 MK4 bidirectional DAW RGB & OLED SysEx feedback**, implements the transparent **4-mode Open-Source Sustainability architecture** in `SupportCommunity.kt`, pairs with the **All-64-Engine (`1,929`-Preset) RMS Balance Audit**, and maintains full JVM unit and Android instrumentation test parity.

## What's New in 1.1.2

### 1. Novation Launchkey 49 MK4 Bidirectional DAW Feedback (`LaunchkeyProfile` + `LaunchkeyDawFeedback`)
- **Dedicated DAW Port Selection & Handshake:** Automatically discovers the Launchkey MK4 **DAW** port (leaving standalone MIDI keys, pitch bend, and mod wheel untouched) and exchanges the DAW Mode handshake (`9F 0C 7F` on connect, `9F 0C 00` on disconnect/disable).
- **True 7-Bit RGB Pad SysEx (`0x14` MK4 & `0x13` Mini MK4):** Streams `F0 00 20 29 02 <modelId> 01 43 <padId> <R> <G> <B> F7` (`<= 30 Hz` throttled with frame deduplication) so all 16 hardware pads dynamically reflect the active **Theme** (`Stellar Freak`, `Leviathan Teal`, `Titanium MK2`, etc.), **Active Track (`T1..T4`)**, and **Surface Mode** (`SCALE`, `DRUM`, `SMPL`, `FX`, `ARP`, `WP`).
- **OLED Display SysEx (`0x20` & `0x21`):** Renders stationary Track/Engine/Preset/Page status (`0x20`) and temporary Macro/Encoder readouts (`0x21`) directly on the Launchkey MK4 screen with 7-bit ASCII sanitization.
- **User Toggle in `MIDI & audio`:** Added **`Launchkey MK4 LEDs & OLED`** (`launchkeyDawSync` in `MidiSheet` / `MidiSettings`) to toggle hardware feedback cleanly anytime.

### 2. Open-Source Sustainability & 4 Funding Modes (`SupportCommunity.kt` + `site/#support`)
- **100% `GPL-3.0-only` Core:** Every synthesis engine, MIDI profile, `Sound Lab` panel, and `NATIVE MC` backend remains unlocked with zero paywalls and zero nag modals during playing.
- **4 Transparent Funding Modes:**
  1. **Direct Patronage (GitHub Sponsors):** Active verified channel (`https://github.com/sponsors/cibernakaq`).
  2. **Community Feature Bounties:** Transparent roadmap priorities in GitHub Discussions.
  3. **Optional Studio Sound Packs:** Curated banks & expansions while keeping 100% of core code `GPL-3.0-only`.
  4. **Corporate / Hardware Sponsorship:** Bronze, Silver & Gold partner tiers (`Ko-fi` and `Polar.sh` remain gated behind readiness flags until creator accounts are verified).
- **Discreet 15-Day Sheet Card:** Post-v1.0 support card rendered only inside the pull-down sheet (`Support / Donate`, `Remind in 15 days`, `Don't show again`).

### 3. Paired `v1.12` Core, Live Browser Wasm Demo & RMS Audit Parity
- **All-64-Engine (`1,929`-Preset) RMS Balance Audit:** Bundled `v1.12` native and `.rfm1` cores include normalized `#21 TERRAIN` (`0.2472` avg RMS) and `#60 GRIMM` (`0.1866` avg RMS), calibrated to a **`0.2073` grand average RMS** (`0` silent engines, `0` NaNs, `0` clipping).
- **Live Browser Wasm Workstation (`/demo/`):** Try the paired `v1.12` core in any browser at **[`https://cibernakaq.github.io/Felucca-Unleashed/demo/`](https://cibernakaq.github.io/Felucca-Unleashed/demo/)**.

### 4. Verification & Test Parity
- Full PC-first **JVM unit test** parity (`.\gradlew.bat verifyVersions testDebugUnitTest`) and **Android instrumentation** parity (`.\gradlew.bat connectedDebugAndroidTest`) covering Launchkey MK4 DAW SysEx feedback, Support & Community policy gating, `Sound Lab`, `4×4 RGB Pads`, `SMAT 40`, and multi-core `NATIVE MC` execution.

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v1.12`** (`frankenlucca_unleashed-1.12.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, and `felucca_unleashed-surge_data_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v1.12
- `frankenlucca_unleashed-1.12.rfm1` (`4,486,414` bytes) SHA-256: `a45a951d0f89cb342f4fd37b83a4621dabc1d56934283967140a1582ae55b1af`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`

## Install

1. Download **`FrankenLuccaStudio-1.1.2.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-1.1.2.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-1.1.2.apk` (or `certutil -hashfile FrankenLuccaStudio-1.1.2.apk SHA256` on Windows)
   - `FrankenLuccaStudio-1.1.2.apk` (`32,012,730` bytes) SHA-256: `96aa807db186950efc83b365b2fb70c15e1a375727218f06bfa4f77f3c17f070`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`1.1.2`)

- **Version Guard (`app/build.gradle.kts`, `versions.lock.json`):** `versionCode = 19`, `versionName = "1.1.2"`, paired core `felucca_unleashed = "1.12"`.
