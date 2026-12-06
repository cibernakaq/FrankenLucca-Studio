# FrankenLucca Studio 1.0.0

Flagship Android Tablet + Budget 3+ Octave MIDI Controller Workstation release paired with **FrankenLucca Unleashed `v1.00`** (`libfm1core_frankenlucca.so` adaptive ARM64 multi-core, `.rfm1` WebAssembly, and native **VST3 / CLAP / LV2** DAW plugins). Version `1.0.0` completes the 6-tab **`Sound Lab`** studio suite (`ED_CRV op 118..124`), introduces adaptive **`NATIVE MC`** ARM64 multi-core execution with Android **ADPF `PerformanceHintManager`**, adds the **`#63 USER DSP`** `wasm3` sandbox for **Faust** and **Plugdata (`hvcc`)** modules, adds ARM64 NEON **`NN-TUBE` / `NN-TAPE`** neural preamp saturation (`RtNeuralInsert`), and introduces the on-device **Hexagon NPU / LiteRT + Local Markov/LSTM AI Accompaniment Companion** (`Bass T2`, `Chords T3`, `Drums T4`).

## What's New in 1.0.0

### 1. Adaptive `NATIVE MC` Multi-Core & Android ADPF `PerformanceHintManager`
- **Adaptive ARM64 Multi-Core (`RFMNativeCore.cpp`, `RFMEngine.h`, `FaceplateState.kt`):**
  - Replaces the fixed `NATIVE 2C` indicator with the adaptive **`NATIVE MC`** (`NATIVE <N>C`) status chip driven by live `mc_cores`, `mc_workers`, `mc_big_cores`, and `mc_big_pinned` telemetry from `libfm1core_frankenlucca.so`.
  - Displays detailed core topology in **Firmware › About** (`Native ARM64 · <N>-Core MC (<W> workers)`).
- **Android ADPF `PerformanceHintManager` (`RFMRealtime.cpp`, `RFMEngine.cpp`):**
  - Dynamically binds `APerformanceHint_getManager`, `APerformanceHint_createSession`, `APerformanceHint_updateTargetWorkDuration`, `APerformanceHint_reportActualWorkDuration`, and `APerformanceHint_closeSession` from `libandroid.so` on Android 13+ (safe no-op on API 29–32) alongside core-internal ADPF session reporting (`mc_adpf`), guiding CPU governor frequency scaling ahead of audio buffer deadlines.

### 2. Expanded `Sound Lab` (`ED_CRV op 119..124` — `SoundLabV100Panels.kt`)
- **`SCENES` — `SCENE MATRIX 4×4` (`ED_CRV op 123`):**
  - Interactive 4×4 scene and pattern clip launcher across `T1..T4`, featuring `S1..S4` row triggers, per-cell `P1..P16` pattern assignment on long-press, `FREE` / `1/4` / `1 BAR` / `4 BAR` quantization, per-track `STOP`, and `STOP ALL`.
- **`VITALIS` — `VITALIS Dual-Warp & Cubic Smooth` (`ED_CRV op 119`):**
  - Extends `VITALIS WT` with a secondary **`Warp B`** stage across 16 modes (`OFF`, `SYNC`, `BEND`, `PINCH`, `FOLD`, `CHEB`, `QUANT`, `PWM`, `FM`, `RM`, `BIT`, `SKEW`, `MIRR`, `RECT`, `STEP`, `CHAOS`), **`Warp B Amt`** (`0..100%`), **`Cubic Interpolation`**, and **`Chain Order`** (`A -> B` / `B -> A`).
- **`MOD/EQ` — `LFO Chaos & PATH 2D` (`op 120`) + `DRAW FLT 16-Band EQ` (`op 121`):**
  - **`LFO Chaos & PATH 2D`:** Targets `LFO 1` or `LFO 2` with **`Lorenz`**, **`Rossler`**, **`Fig-8`**, and **`Spiral`** presets, **`Chaos Rate`** (`0..100%`), and an interactive 16-node XY trajectory canvas.
  - **`DRAW FLT 16-Band EQ`:** Touch-drawable 16-band graphic filter with toggle switch, **`Filter Q`** (`0..100%`), and instant **`Flat`**, **`Tilt+`**, **`Scoop`**, and **`Vocal`** response presets.
- **`MB/NN` — `MB-SPLT`, `CONVL` & `NN-TUBE` / `NN-TAPE` (`ED_CRV op 122`):**
  - **`MB-SPLT & CONVOLUTION IR`:** `OFF` / `2-BAND` / `3-BAND` crossover splitter (`X-Over Freq`, `Low Band Bypass`) paired with 8 convolution IRs (`Plate`, `Hall`, `Spring`, `Room`, `Cabinet`, `Studio`, `Cath`, `Box`) and `IR Damp` (`0..100%`).
  - **`NN-TUBE / NN-TAPE NEURAL AMP` (`RtNeuralInsert.{h,cpp}`):** Real-time ARM64 NEON-accelerated 2-layer (`1 -> 8 -> 1`) gated GRU + `tanh` MLP analog preamp supporting **`NN-TUBE`** and **`NN-TAPE`** models with zero heap allocations on the audio thread (`Drive` `0..100%`, `Bias` `0..100%`).

### 3. `#63 USER DSP` `.wasm` Sandbox (`wasm3`) & `Hexagon NPU / LiteRT AI` Companion
- **`#63 USER DSP` `.wasm` Sandbox (`UserDspWasm.{h,cpp}`, `UserDspNative.kt`, `rfm_v100_jni.cpp`):**
  - Executes user-compiled **Faust** and **Plugdata (`hvcc`)** `.wasm` DSP modules prepared with `tools/dsp2felucca.py` inside a real-time safe `wasm3` sandbox (`fl_dsp_init`, `fl_dsp_set_param`, `fl_dsp_process`, exported `memory`).
  - Supports **`SYNTH`** and **`INSERT`** slot modes, **`Bypass User DSP`**, **`Param P1..P4`**, ABI validation, `files/dsp/` directory scanning, and a built-in **`demo_sine.wasm`** generator (`LOAD DEMO SINE .WASM`).
- **Hexagon NPU / `LiteRT` + Local Markov/LSTM AI Accompaniment Companion (`HexagonAiCompanion.kt`):**
  - Probes Snapdragon **Hexagon NPU / LiteRT (`QnnDelegate` / `libQnnHtp.so`)** capabilities automatically and falls back seamlessly to a zero-network quantized int8 **Local Markov/LSTM** model (`LOCAL NN`).
  - Generates scale-quantized 16-step accompaniment across **`Bass T2`**, **`Chords T3`**, and **`Drums T4`** in 5 musical styles (**`Ambient`**, **`Techno`**, **`Neo-Soul`**, **`Breakbeat`**, **`Ambient Fauna`**) with configurable **`Root / Scale`**, **`Density`**, seed regeneration (`GENERATE`), and live MIDI streaming (`PLAY AI`).

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v1.00`** (`frankenlucca_unleashed-1.00.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, and `felucca_unleashed-surge_data_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v1.00
- `frankenlucca_unleashed-1.00.rfm1` (`4,445,361` bytes) SHA-256: `d2b43298afde0d0758b25eb41da50418f9431b8293e608ec42809567c485bb7e`
- `felucca_unleashed-surge_data_pack.zip` (`2,942,987` bytes) SHA-256: `8b75fe2929e3168c4f872a2e6510102ea59a6d46aa09989a8e605587dc946d5e`

## Install

1. Download **`FrankenLuccaStudio-1.0.0.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-1.0.0.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-1.0.0.apk` (or `certutil -hashfile FrankenLuccaStudio-1.0.0.apk SHA256` on Windows)
   - `FrankenLuccaStudio-1.0.0.apk` size: `31,889,650` bytes
   - `FrankenLuccaStudio-1.0.0.apk` SHA-256: `5daed662e5c5d0e8c2a47a3a854697678911b4ae22d03f933fbcbeec45f329fb`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Test Coverage (`1.0.0`)

- **Version Guard & Signed Release APK (`app/build.gradle.kts`, `versions.lock.json`):**
  - `versionCode = 16`, `versionName = "1.0.0"`, paired core `felucca_unleashed = "1.00"` (`verifyVersions` OK; signed `releaseApk` -> `build/release/FrankenLuccaStudio-1.0.0.apk`).
  - `compileDebugAndroidTestKotlin` compiled cleanly across all Android instrumentation suites.
- **Physical Tablet Verification (`OPD2514` / `SM8850P`, Android 17): `27` tests, `0` failures, `0` errors:**
  - `CoreTest` (`2/2`), `UserDspAndNeuralInstrumentedTest` (`2/2`), `FaceplateUiTest` (`5/5`), `WorkstationFaceplateUiTest` (`9/9`), `WorkstationAppUiTest` (`3/3`), `SkinDeviceTest` (`6/6`), followed by signed Release-only installation verification (`versionCode=16`, `versionName=1.0.0`, no `DEBUGGABLE`).
- **PC-First JVM Unit Test Suites (`testDebugUnitTest`: `62` suites, `398` tests, `0` failures, `0` errors, `8` skipped):**
  - Includes **`Wave2BV100Test`** (`3/3` passed: Op `119..124` SysEx framing & reply decoding, `HexagonAiCompanion` capability detection & scale-quantized `Bass T2`/`Chords T3`/`Drums T4` generation, and `UserDspNative` `.wasm` ABI validation), `FaceplateLayoutTest` (`7/7` passed), `WorkstationSysExTest` (`8/8`), `WorkstationTelemetryTest` (`6/6`), `WorkstationTrackChannelTest` (`4/4`), `WorkstationLayoutTest` (`9/9`), `ModMatrixTest` (`5/5`), `Pads4x4RgbModesTest` (`5/5`), `PerformanceSurfacesTest` (`5/5`), `RibbonStripTest` (`7/7`), `DualKeybedTest` (`8/8`), `DisplayScaleTest` (`4/4`), `SkinTest` (`8/8`), `ThemeTest` (`5/5`), `MidiControllerProfilesTest` (`6/6`), `LaunchkeyProfileTest` (`10/10`), `MidiMapTest` (`7/7`), `MidiSettingsTest` (`3/3`), `VersionGuardTest` (`5/5`), `FirmwareLibraryTest` (`8/8`), `OmxWireTest`/`OmxViewsTest`/`OmxLinkTest` (`31/31`), `AudioControlTest` (`16/16`), `ManagerListTest` (`7/7`), and all remaining host/data/cart suites.
- **Additional Instrumentation Suites (`app/src/androidTest`, compiled via `compileDebugAndroidTestKotlin`):**
  - `CoresTest`, `PerfTest`, `FrankenLuccaStressTest`, `AudioControlDeviceTest`, `PanelMidiTest`, `WiringTest`, `LinkTest`, `MidiDevicesTest`, `OmxScreenTest`, and `ManagerTest`.
