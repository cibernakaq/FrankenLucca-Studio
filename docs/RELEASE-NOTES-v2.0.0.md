# FrankenLucca Studio 2.0.0

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 23`) directly embedding **FrankenLucca Unleashed `v2.00`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` multi-core engine, paired with the **[Turbo Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/Felucca-Unleashed/demo/)** and native **VST3 / CLAP / LV2** + **2027+ ARM64 SBC** bundles).

---

## What's New in 2.0.0

### 1. Pure Native ARM64 `float32` Workstation Architecture (`.rfm1` Retired)
- **Zero External Firmware Cartridges:** Retires legacy `.rfm1` cartridge loading (`RFMWasmCore` / `Rfm1Native` JNI) in favor of the directly embedded **`libfm1core_frankenlucca.so`** (`NATIVE MC` `arm64-v8a`, `fm1core_audio_f32` end-to-end `float32` audio ring, up to 6 futex workers + Big/Prime cluster pinning + ADPF).
- **Dedicated `#63 USER DSP` WebAssembly Sandbox:** Keeps `wasm3` (`UserDspWasm.cpp`) dedicated strictly to user-written `#63 USER DSP` synthesis and insert scripts (`demo_sine.wasm` and Faust/Plugdata `.wasm` modules compiled with `tools/dsp2felucca.py`).
- **Unified LCD Mirroring & Boot-Tone Guard:** Ensures `felucca_unleashed_lcd_out()` mirrors `p->lcd` cleanly for hardware FM-1 `RemoteLink` and `MoveLink`, and prevents firmware `0->1` `SOFT` boot telemetry from spuriously dimming Android GPU `DisplayTone` to `NIGHT_DIM`.

### 2. Embedded `v2.00` Wave 2 Frontier DSP Across All 64 Engines
- **Wave 2 DSP Enhancements:** Includes **`HIIR 2×` polyphase IIR oversampling**, **`ADAA2`** 2nd-order antiderivative waveshaping, **8-tap Windowed Sinc (`blackman`)** interpolation, **Free Stereo M/S bridge** across stereo/spatial engines, **44.1 kHz `DRUM-X` + `PolyBLEP` drums**, **44.1 kHz `FDN8`/`PLATE`/`CLOUD` + Velvet Noise reverbs**, **Fant `LF` glottal vocal model**, **3-stage Abel-Valimaki dispersion**, and `#0/#2/#6` wrappers (`test_all64_rms_audit.c`: `64` engines / `1,989` presets, `grand_avg_rms = 0.1714`, `0` silent/NaN/clipping).

### 3. Verification & Test Parity (`2.0.0`, `versionCode = 23`)
- **`verifyVersions`:** OK (`versionName = "2.0.0"`, `versionCode = 23`, paired core `felucca_unleashed = "2.00"`).
- **`testDebugUnitTest`:** `432` tests / `0` failures / `0` skipped.
- **`connectedDebugAndroidTest` (`OPD2514`):** `114` tests / `0` failures / `10` skipped (`AssumptionViolatedException`).

---

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v2.00`** (`FrankenLucca-Unleashed-v2.00-native-daw-bundle.zip`, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v2.00
- `FrankenLucca-Unleashed-v2.00-native-daw-bundle.zip` (`9,415,063` bytes) SHA-256: `9509953d6cbec0d141cef033f1bdb3c546b409e380632050faab3a7c173eb1b5`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

---

## Install

1. Download **`FrankenLuccaStudio-2.0.0.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone (see **[Tutorial 11 — Ordered Installation Guide](https://github.com/cibernakaq/Felucca-Unleashed/blob/main/docs/tutorials/11_installation_setup_order_guide.md)** for the complete setup sequence with Data Packs 1 & 2).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.0.0.apk`** and tap **Install** — the `v2.00` native ARM64 engine is built in and boots immediately.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-2.0.0.apk` (or `certutil -hashfile FrankenLuccaStudio-2.0.0.apk SHA256` on Windows)
   - `FrankenLuccaStudio-2.0.0.apk` (`32,368,742` bytes) SHA-256: `46e843187fc35ea91d929c8256491734c4d8c1661fe2b9f375e3ad30895f2f95`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`2.0.0`)

- **Version Guard (`app/build.gradle.kts`, `versions.lock.json`):** `versionCode = 23`, `versionName = "2.0.0"`, paired core `felucca_unleashed = "2.00"`.
