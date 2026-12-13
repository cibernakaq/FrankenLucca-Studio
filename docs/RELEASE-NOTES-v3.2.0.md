# FrankenLucca Studio `3.2.0` (`versionCode = 34`) Release Notes

**Release date:** 2026-12-13  
**Embedded Core:** **FrankenLucca Unleashed `v3.20`** (`NATIVE MC` `float32`, `32v / 8p` disableable per track, `58` curated engines across `7` families)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v3.20`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `3.2.0` — 8-Track Scaling, `XYZ 3D` Surface, `.f12` Browser, Embedded Audio-to-MIDI & Full `.wasm` MIDI/MPE/Clock

### 1. Disableable `8`-Track Workstation UI + `58`-Engine Wave 5 Parity
- **Banked `4+4` Part Strip (`T1..T4` / `5-8`) & 8-Track Mixer / Scene Matrix:** Supports all **`8`** `v3.20` tracks (`T1..T4` ON and `T5..T8` OFF at boot with `0%` idle CPU overhead). Long-pressing any track button toggles ON/OFF directly over **`ED_CRV op 87 ns=4 sub=1`**, synced live with C core masks (`T1..T8` pills also appear across the Preset Browser, Mixer, Scene Matrix `4×8`, and bidirectional `.mid` mapper).
- **58-Engine Roster & Hotfixes:** Adds Wave 5 engines **`#71 TZFM-LPG`**, **`#72 WIND-BOW`**, and **`#73 TEXTURA`** (`2,055` factory catalog presets + `3,563` Surge XT = **`5,618`** total), renames `REV-5` cleanly to **`P5`**, binds **`PRST -` / `PRST +`** (`op 112 sub 7`) strictly inside the active engine without resetting back to prior engines, and defaults **`CC 1` Mod Wheel** to expressive Vibrato/Rotary/Tremolo.

### 2. Dedicated Capacitive `XYZ 3D` Surface, `.f12`/`ULP3` Browser & `StepPLockOverlay`
- **Dedicated `XYZ 3D` Performance Surface (`Xyz3dSurface.kt`):** Added the 5th surface pill (**`KEYS | 2ROW | PADS | SKIFF | XYZ`**) with selectable targets (`VECTOR`, `GRIDS`, `WAYPNTS`, `MOSAIC`, `CC 85-88`, `MPE/AT`), capacitive Z-axis modes (`AUTO`, `AREA`, `PRESSURE`, `PINCH`), `>= 12 ms` SysEx throttling, active-track routing (`0..7`), and automatic hiding of the narrow 1D `RibbonStrip` for clean ergonomics. Fixed channel-0 hardcoding in `RibbonStrip.kt`.
- **`.f12` / `ULP3` Meta-Preset Workflow (`PresetBrowserOverlay.kt` & `PresetCatalog.kt`):** Added `META (.F12)` source filter, `.f12`/`.u3p` file import, and **`SAVE .F12`** dialog capturing multi-engine workstation scenes.
- **`StepPLockOverlay` & Scrollable `Sound Lab`:** Long-pressing any step in `16-Step Skiff` opens per-step parameter locks, and `SoundLabPanel` tabs scroll horizontally cleanly across narrow/landscape splits (`JN-80 | VITALIS | SCENES | MOD/EQ | MB/NN | DSP/AI | MIXER | SURGE | AUDIO→MIDI`).

### 3. Embedded `Basic Pitch` `.tflite` + Native C++ `pYIN` Audio-to-MIDI (`Sound Lab › AUDIO→MIDI`)
- **Offline Audio-to-MIDI Transcription (`AudioToMidiPyin.cpp` + `BasicPitchRunner.kt`):**
  - Embeds official Apache-2.0 **Spotify `basic-pitch`** (`app/src/main/assets/models/basic_pitch.tflite`, `204,448` bytes) with **`LiteRT CompiledModel`** acceleration (`NPU -> GPU -> CPU`) alongside a native C++ **`pYIN`** HMM monophonic/microphone tracker fed from a `32,768`-frame lock-free SPSC tap in `RFMOboeInput`.
  - Records mic/humming or decodes audio files (`MediaExtractor`/`MediaCodec`), resamples to `22,050 Hz`, quantizes to `PadScale` and grid divisions, and exports or imports directly into `T1..T8` via `SmfFile` / `ED_CRV op 125` (`test_pyin` error `0.01–0.14 cents`).

### 4. Complete `#63 USER DSP` `.wasm` MIDI / MPE / Clock Host
- **Full `UserDspWasm.cpp` + `RFMEngine.cpp` Integration:** Fixed live **`setPolyVoices(1/2/4)`**, per-voice Faust MPE (`CC 74` Slide, Channel/Poly AT `0xD0`/`0xA0`, RPN `00 00` Pitch Bend), 1-byte `0xF8` Clock handling in `hvMidiInHash`, `fl_dsp_transport`, Heavy `__hv_clock`/`__hv_start`/`__hv_stop`/`__hv_continue`, Faust `[midi:ctrl]`/`[midi:clock]`, `UDSP1..UDSP8` MIDI Learn targets, and `ALL | ACTIVE | CH 1..16 | MPE` channel selector.

---

## Verification (`3.2.0` / `versionCode = 34`)
- `:app:verifyVersions`: Verified (`versionName = 3.2.0`, `versionCode = 34`, synchronized across both `versions.lock.json` files).
- `:app:testDebugUnitTest`: **`453` tests across `70` suites, `0` failures, `0` errors, `0` skipped** (including `PresetCatalogTest` `2,055 + 641`, `WorkstationSysExTest` wire symmetry, `Xyz3dSurfaceTest`, `BasicPitchRunnerTest`, `UserDspWasmMidiMpeTest`, `EngineRosterParityTest`).
- **Signed Release APK (`FrankenLuccaStudio-3.2.0.apk`):** `45,108,069` bytes (`:app:releaseApk`), installed and verified on physical tablet `OPD2514` (`1b0f0788`) with zero `DEBUGGABLE` and refreshed showcase captures.
