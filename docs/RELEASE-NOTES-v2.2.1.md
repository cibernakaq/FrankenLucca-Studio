# FrankenLucca Studio `2.2.1`

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 26`) embedding **FrankenLucca Unleashed `v2.21`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` multi-core engine, `67` selectable engines, `2,005` curated presets), alongside the **[Turbo Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)** and native **VST3 / CLAP / LV2** + **2027+ ARM64 SBC** bundles.

---

## What's New in `2.2.1`

### 1. Pro Audio & MIDI Performance Settings (`Live Concert Mode`, `Velocity`, `MPE`, `Bend`)
- **`Live Concert Mode` (`Settings › MIDI & audio`):** Locks CPU awake (`PARTIAL_WAKE_LOCK`), keeps the faceplate lit (`FLAG_KEEP_SCREEN_ON`), engages Android **`setSustainedPerformanceMode(true)`**, requests exclusive **`AUDIOFOCUS_GAIN`**, and tightens ADPF target duration (`70%`) while preserving core Android system processes for rock-solid live gigs.
- **Audio Driver & Buffer Bursts:** Switch Oboe **`Audio driver`** between **`Exclusive`** (lowest latency single-stream) and **`Shared`** (mixable), and adjust **`Buffer bursts`** across **`2..6`** (`default = 2`).
- **Expressive MIDI Controls:** Choose **`Velocity curve`** (`Soft`, `Linear`, `Hard` synchronized identically across touch keys and native C++ MIDI input), toggle **`MPE mode`**, and select **`Pitch bend`** range (`±2`, `±7`, `±12` default, `±24`, `±48` via MIDI RPN `0/0` + `G_ROUTE`).

### 2. Tablet Microphone Vocoder Settings, Auto Permission Sync & Fail-Safe
- **`Microphone (Vocoder input)` in `Settings › MIDI & audio`:** Pick hardware **`Device`**, Android **`Input preset`** (`Mic (Generic)`, `VoiceRecognition`, `Unprocessed`), and **`Sensitivity`** preamp gain (`0.5×..8.0×`, default `2.5×`) with live peak meter bar, backed by multi-mode Mono/Stereo/PerformanceMode fallbacks in `RFMOboeInput.cpp`.
- **Bidirectional LCD `MIC` Sync (`ED_CRV op 126 sub 2`):** Tapping `MIC` on the `480×360` `FX > VOCODER` screen automatically prompts for runtime microphone permission if needed and arms live Oboe input capture.
- **Anti-Silence Fail-Safe:** `VOC_EXT` / unloaded `VOC_FILE` keep dry carrier audio transparently audible until live input or decoded frames arrive, and boot/Flash load resets stale `VOC_EXT` state safely.

### 3. Fixed Proportional `VuHealthPill` (`Cxx% Ryy%`) & Streamlined Controllers
- **Proportional CPU & RAM Resource Bars:** Separated vertical `L|R` audio output micro-bars cleanly from horizontal **`CPU`** (`cpu/100f`) and process **`RAM`** (`ramPct/100f`) resource bars + exact **`C14% R08%`** percentage readout inside `VuHealthPill`.
- **Focused Controller Architecture:** Removed legacy `OMX-27` and `Ableton Move` integrations while preserving all **8 auto-mapped USB/BLE MIDI controller profiles**, **`Launchkey MK4` RGB/OLED DAW sync**, and **MIDI Learn (`midi-map.json`)**.

---

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v2.21`** (`FrankenLucca-Unleashed-v2.21-native-daw-bundle.zip`, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.21
- `FrankenLucca-Unleashed-v2.21-native-daw-bundle.zip` (`10,719,242` bytes) SHA-256: `f5195e88ad07abba28858880a3445f2f99c6cf5b47cf111c788003ed925020b8`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

---

## Recommended Tablet Specs & Install

- **Minimum:** Android 10+ (`API 29+`, `arm64-v8a`), `4 GB` RAM, octa-core SoC.
- **Recommended:** Android 13+ (ADPF `PerformanceHintManager`), `8 GB+` RAM, octa-core `2.4 GHz+` (Snapdragon / Tensor / Dimensity).

1. Download **`FrankenLuccaStudio-2.2.1.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone (see **[Tutorial 11 — Ordered Installation & Tablet Specs](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)**).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.2.1.apk`** and tap **Install** — the `v2.21` native ARM64 engine is built in and boots immediately.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-2.2.1.apk` (or `certutil -hashfile FrankenLuccaStudio-2.2.1.apk SHA256` on Windows)
   - `FrankenLuccaStudio-2.2.1.apk` (`32,476,874` bytes) SHA-256: `7ad3cadc0946a63c0048605517ee1fa2b7c5c172c512b7f5a834fd07c35aee6a`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`2.2.1`)

- **`verifyVersions`:** OK (`versionName = "2.2.1"`, `versionCode = 26`, paired core `felucca_unleashed = "2.21"`).
- **`testDebugUnitTest`:** `390` tests / `0` failures / `0` skipped (incl. `AudioSettingsAndVocoderSafetyTest`).
- **`connectedDebugAndroidTest` (`OPD2514`):** `101` tests / `0` failures / `9` skipped (hardware/MIDI/BT tests; incl. `NativeAudioNonSilenceTest`).
