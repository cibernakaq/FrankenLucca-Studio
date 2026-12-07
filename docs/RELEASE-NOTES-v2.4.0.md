# FrankenLucca Studio `2.4.0`

Major host release (`versionCode = 29`) delivering the **Multi-ABI Plugdata (`hvcc`) & Faust (`.wasm`) Real-Time MIDI/MPE Runtime**, pairing with **FrankenLucca Unleashed `v2.40`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` engine + **Google AI Edge LiteRT `2.4.1` + Qualcomm QNN Hexagon HTP NPU**).

---

## What's New in `2.4.0`

### 1. Multi-ABI Plugdata (`hvcc`) & Faust `.wasm` Real-Time MIDI/MPE Host (`Sound Lab › DSP/AI`)
- **Zero On-Device Compilation — Pre-Compiled `.wasm` Execution Inside Optimized `wasm3`:** Compiled `wasm3 v0.5.0` with `-O3 -ffast-math -fno-math-errno` and registered zero-alloc ARM64 `env.*` / `Math.*` fast-math intrinsics (`sinf`, `cosf`, `tanf`, `expf`, `logf`, `powf`, `sqrtf`, `tanhf`, `fmaxf`, `fminf`, etc.) before `m3_CompileModule` for low-CPU native speed.
- **Triple ABI Auto-Detection (`UserDspWasm.cpp` & `UserDspNative.kt`):**
  1. **Extended Felucca ABI (`fl_dsp_*` + `.felucca_meta` + `fl_dsp_midi`)**,
  2. **Plugdata / Heavy (`hvcc`) WASM** (`hv_*_new`, `hv_process`, `@hv_param`, and standard receivers `__hv_notein`, `__hv_ctlin`, `__hv_bendin`, `__hv_touchin`, `__hv_polytouchin`, `__hv_pgmin`),
  3. **Official Faust (`faust -lang wasm`)** (`init`, `compute`, `setParamValue` + companion `.json`, `[midi:ctrl <cc>]`, and automatic `freq` / `gain` / `gate` **`1V / 2V / 4V`** polyphonic voice allocation).
- **Lock-Free MIDI / MPE / Bend / CC Queue (`512` Events):** Routes live USB/BLE MIDI hardware, on-screen keyboards, `4×4 RGB Pads`, `RibbonStrip`, and firmware MIDI output into the active `.wasm` module with configurable **`MIDI Ch` (`ALL | CH 1 | MPE`)**.
- **SAF Importer & Shared Scanning:** Import custom `.wasm` (plus optional Faust `.json`) anywhere via **Import `.wasm`** (`OpenDocument`) or drop binaries into `/sdcard/Documents/felucca_unleashed/dsp/` for instant discovery.
- **12 Bundled Procedural Foley & Instrument Examples (`assets/dsp/`):** Out-of-the-box audition chips for `Wood Knock`, `Leaf Wind`, `Glass Shatter`, `Exhausted Panting`, `Dog Whimper`, `Chalkboard Nails`, `Creaking Door`, `Thunder & Lightning`, `Rooster Crow`, `Child Giggle`, `Tin Roof Rain`, and `Bubbling Stream` (plus `Demo Sine`), complete with **`TRIG` (`C4`)**, **`Dry/Wet`**, **`SYNTH` / `INSERT`**, **`Bypass`**, `4..8` dynamic named sliders, 3-stage output safety (`NaN/Inf` purge + `tanh` soft-clip + `5 Hz` DC blocker), and an **`8 ms` watchdog trap** (`Auto-Bypass`).

### 2. Carried Forward from `2.3.1`
- Always-visible MIDI-gated **`HIDE KB` / `SHOW KB`** toggle (hides touch keys + Pitch/Mod wheels when an external MIDI keyboard is active, while keeping & expanding the full-width `RibbonStrip` and upper LCD).

---

## Companion Packages & Verification

- **FrankenLucca Unleashed `v2.40`** (`FrankenLucca-Unleashed-v2.40-native-daw-bundle.zip`, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.40
- **Verification (`v2.4.0`, `versionCode = 29`):** `:app:verifyVersions` OK, `:app:testDebugUnitTest` (`59` suites, `402` tests, `0` failures, `0` skipped), `:app:connectedDebugAndroidTest` on physical tablet `OPD2514 - 17` (`104` tests, `0` failures, `0` errors, `9` retired `.rfm1` skips; `userDspLoadsAndTriggersAll12ProceduralExamplesWithMidi` passed).
- **Release Package Checksum:** `FrankenLuccaStudio-2.4.0.apk` (`39,944,495` bytes) SHA-256: `f5343eb28ea8e11599bd6ee5f8444a408ed3c9c96f35e79ad3fce87dcb4a3afb`.

---

## Recommended Tablet Specs & Install

- **Minimum:** Android 10+ (`API 29+`, `arm64-v8a`), `4 GB` RAM, octa-core SoC.
- **Recommended:** Android 13+ (ADPF `PerformanceHintManager`), `8 GB+` RAM, octa-core `2.4 GHz+` (Snapdragon w/ Hexagon NPU / Tensor / Dimensity).

1. Download **`FrankenLuccaStudio-2.4.0.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.4.0.apk`** and tap **Install** — the `v2.40` native ARM64 engine, `LiteRT 2.4.1`, and all `12` procedural `.wasm` examples are built in.
5. Verify against `FrankenLuccaStudio-2.4.0.apk.sha256` from the GitHub Release page.
