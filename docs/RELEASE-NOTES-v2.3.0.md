# FrankenLucca Studio `2.3.0`

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 27`) embedding **FrankenLucca Unleashed `v2.30`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` multi-core engine, **`70` selectable engines**, **`2,081` built-in preset slots**), **Google AI Edge LiteRT `2.4.1` + Qualcomm QNN Hexagon HTP NPU**, and the clean-room Serum-inspired visual renovation — alongside the **[Turbo Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)** and native **VST3 / CLAP / LV2** + **2027+ ARM64 SBC** bundles.

---

## What's New in `2.3.0`

### 1. Standard-APK Hexagon NPU (`LiteRT 2.4.1 + QNN HTP`), `Neural-INR` Wavetables & `NN-AMP`
- **Bundled `LiteRT` + `QNN HTP` Runtime:** Links `litert:2.4.1`, `litert-api:2.4.1`, and `litert-npu-runtime-qualcomm:2.4.1` directly in the standard APK alongside `assets/neural_inr_q8.tflite` (`12,608` bytes), with thread-safe `Accelerator.NPU` (`HIGH_PERFORMANCE`) -> `GPU` -> `CPU` -> `LOCAL Q8` INT8 SIREN fallback inside `HexagonQnnRunner`.
- **Interactive `HEXAGON NEURAL-INR 32-NODE WT` Card (`Sound Lab › MB/NN & DSP/AI`):** Switch preview modes (**`WAVE` | `3D-WT` | `SPEC` | `XY`**), tap **`SYNC NPU`** to measure real asynchronous off-thread inference latency (`us`), and tap **`Stream Hexagon WT → Core`** (`op 127` / `0x7F`) to push 32 control nodes + `DDS MODAL` gain into `#67 NEURAL` (`NRL_NEUR_WT`).
- **Expanded `NN-AMP` Drive Stages:** Added **`NN-FUZZ`** (`3`) and **`NN-CRISP`** (`4`) across Sound Lab **`MB/NN`** and native insert processing (`UL_NN_MODEL_N = 5`).

### 2. Three New Cutting-Edge Engines (`#68 MOSAIC`, `#69 ATTRACTOR`, `#70 SPECTRA`)
- **`#68 MOSAIC` (`24` presets):** Corpus-based concatenative granular synthesis (`11` corpora + `LIVE AIN` + `USR1..USR4`, `64`-atom centroid × pitch k-NN scatter map).
- **`#69 ATTRACTOR` (`24` presets):** Real-time audio-rate chaotic ODEs (`LORENZ`, `CHUA`, `ROSSLER`, `HALVOR`) and cellular automata (`CA-R110`, `GRAY-RD`).
- **`#70 SPECTRA` (`24` presets):** Sinusoidal + Bark residual noise + transient (`SMS`) spectral resynthesis, bringing selectable engines to **`70` (`71` total incl. `#1 DIGITAL`)**.

### 3. Clean-Room Serum-Inspired UI Overhaul (`Mod Badges`, `MIXER` Tab, `[W | 3D | SP | XY]`)
- **`PARAM 8` Active `SMAT 40` Micro-Badges:** Every modulated knob displays source pills (`L1`, `E2`, etc.); tapping any badge opens **`ModMatrixOverlay`** and scrolls straight to the focused slot (`focusedModSlot`).
- **7th Sound Lab Tab (`MIXER`):** Interactive 4-Track + 16-Channel `GM Bus` mixing console with Dual-Filter topology switches (**`SER` | `PAR` | `SPLIT`**).
- **Bidirectional Oscillator View Sync (`op 82` / `0x52`):** Synchronizes `WAVE`, `3D-WT`, `SPEC`, and `XY` visualizer modes across the Android host card and the `480×360` embedded screen (`GR_FILT` also renders the live `DUAL FLT` schematic + `MIXER BUS` card).

---

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v2.30`** (`FrankenLucca-Unleashed-v2.30-native-daw-bundle.zip`, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.30
- `FrankenLucca-Unleashed-v2.30-native-daw-bundle.zip` (`10,956,604` bytes) SHA-256: `6fb08a747aca98acc909f3ea433cec51856a5d3c7b531cbeabefadb4f6defb71`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

---

## Recommended Tablet Specs & Install

- **Minimum:** Android 10+ (`API 29+`, `arm64-v8a`), `4 GB` RAM, octa-core SoC.
- **Recommended:** Android 13+ (ADPF `PerformanceHintManager`), `8 GB+` RAM, octa-core `2.4 GHz+` (Snapdragon w/ Hexagon NPU / Tensor / Dimensity).

1. Download **`FrankenLuccaStudio-2.3.0.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone (see **[Tutorial 11 — Ordered Installation & Tablet Specs](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)**).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.3.0.apk`** and tap **Install** — the `v2.30` native ARM64 engine & `LiteRT 2.4.1` runtime are built in.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-2.3.0.apk` (or `certutil -hashfile FrankenLuccaStudio-2.3.0.apk SHA256` on Windows)
   - `FrankenLuccaStudio-2.3.0.apk` (`39,819,656` bytes) SHA-256: `b2fdf50d428e643e7183137fe1fe2f5cce5bc42f94bc8936e1155866761457fe`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`2.3.0`)

- **`verifyVersions`:** OK (`versionName = "2.3.0"`, `versionCode = 27`, paired core `felucca_unleashed = "2.30"`).
- **`testDebugUnitTest`:** `396` tests / `0` failures / `0` skipped (incl. `HexagonQnnRunnerTest` + `WorkstationSysExTest`).
- **`connectedDebugAndroidTest` (`OPD2514 - 17`):** `102` tests / `0` failures / `9` skipped (hardware/MIDI/BT tests; incl. `UserDspAndNeuralInstrumentedTest` testing `HexagonQnnRunner` + `NN-FUZZ`/`NN-CRISP`).
