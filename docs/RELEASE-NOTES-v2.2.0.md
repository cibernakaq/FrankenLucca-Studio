# FrankenLucca Studio `2.2.0`

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 25`) embedding **FrankenLucca Unleashed `v2.20`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` multi-core Wave 4 engine, `67` selectable engines, `2,005` curated presets), alongside the **[Turbo Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)** and native **VST3 / CLAP / LV2** + **2027+ ARM64 SBC** bundles.

---

## What's New in `2.2.0`

### 1. Redesigned Workstation Ergonomics, `1-by-1` Stepping & OLED Side Rails
- **Enlarged `SEL -/+` & `VAL -/+` (`QuickNav`):** Dedicated wide, full-height stepper buttons placed cleanly over `MASTER`/`SELECT` so single-step page and preset navigation never suffers from knob overshoot.
- **`2×3` Utility Deck & Compact `OCT -/+`:** Relocated **`MST %`**, **`CMP`**, **`MOD`**, **`RST`**, **`SCN`**, **`LAB`** below `SEL`/`SAVE`/`GLO` with an ergonomic `OCT -/+` strip.
- **Active Left & Right OLED Side Rails:** Uses vertical screen flanks on `PAD_LANDSCAPE` for thumb-ready hold-to-repeat **`PAGE -/+`**, **`PRST -/+`**, **`STEP-1`** (locks `SELECT`/`PRESETS` drags to exact single-detent steps), **`VOC MIC`**, **`AUD FILE`**, **`FINE`**, **`HOLD`**, and **`SNAP`**.

### 2. Vocoder `WAV / MP3 / FLAC / OGG` File Picker & `VOC MIC`
- **Direct SAF Audio Import (`AUD FILE`):** Load `WAV`, `MP3`, `FLAC`, or `OGG` audio directly into `/data/vocoder/voc_mod.<ext>` (`ED_CRV op 126`), automatically decoded in memory to 44.1 kHz for **`FX > VOCODER`** (`VOC_FILE`).
- **1-Tap `VOC MIC`:** Arms `VOC_EXT` stereo microphone monitoring/modulating straight from the OLED side rail.

### 3. Embedded `v2.20` Wave 4 DSP, `67` Engines & Hexagon NPU `#67 NEURAL` Sync
- **`3` New Synthesis Engines:** **`#65 PULSAR`** (Pulsar/FOF/VOSIM), **`#66 SCANNED`** (64-node 2D touch-to-pluck membrane), and **`#67 NEURAL`** (`RTNeural::ModelT` DDSP waveshaper + live **`HexagonAiCompanion`** 4D latent morph sync via `ED_CRV op 122 act 2`).
- **Wave 4 SignalsmithStretch & `float32` Mix Bus:** Zero-click `GRNSM`/`DRONE`/`NOISE PRO`, authentic C++17 `SignalsmithStretch` FFT, `#8 GRAIN` / `#35 PLAITS` polyphonic balance, full float32 stereo mixing, and `w3_vocoder_f32`.

---

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v2.20`** (`FrankenLucca-Unleashed-v2.20-native-daw-bundle.zip`, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.20
- `FrankenLucca-Unleashed-v2.20-native-daw-bundle.zip` (`10,717,858` bytes) SHA-256: `696f8d44b0981864a6f275bd8fa7cb012c72c2a9e4c2ce5c63bf38458f85033d`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

---

## Install

1. Download **`FrankenLuccaStudio-2.2.0.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone (see **[Tutorial 11 — Ordered Installation Guide](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)** for the complete setup sequence with Data Packs 1 & 2).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.2.0.apk`** and tap **Install** — the `v2.20` native ARM64 engine is built in and boots immediately.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-2.2.0.apk` (or `certutil -hashfile FrankenLuccaStudio-2.2.0.apk SHA256` on Windows)
   - `FrankenLuccaStudio-2.2.0.apk` (`32,912,830` bytes) SHA-256: `ac20b41ea6e6262632a06effcf4567fd1f447a63680af1809b3d30a3f5010f46`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`2.2.0`)

- **`verifyVersions`:** OK (`versionName = "2.2.0"`, `versionCode = 25`, paired core `felucca_unleashed = "2.20"`).
- **`testDebugUnitTest`:** `434` tests / `0` failures / `0` skipped.
- **`connectedDebugAndroidTest` (`OPD2514`):** `114` tests / `0` failures / `10` skipped (hardware/MIDI/BT tests).
