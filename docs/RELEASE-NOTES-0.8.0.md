# FrankenLucca Studio 0.8.0

Flagship Android Tablet + Budget 3+ Octave MIDI Controller Workstation release paired with **FrankenLucca Unleashed `v0.80`** (`libfm1core_frankenlucca.so` native ARM64 multi-core, `.rfm1` WebAssembly, and native **VST3 / CLAP / LV2** DAW plugins). Version `0.8.0` introduces hybrid native ARM64 multi-core execution alongside `wasm3`, `T1..T4` Ch1 active-track follower routing (`ROUTE_FOLW`), instant `WS | CTRL` and `KEYS | 2ROW | PADS | SKIFF` switchers, slimmed wheels/keybed with a thicker expressive `RibbonStrip`, illuminated bold `PARAM 8` labels with LED halos, **`4×4 RGB Pads` Pro** (6 performance modes + Hi-Hat Choke + Note Repeat + 3 RGB LED styles), 1-tap `RST` reset (`ED_CRV op 116`), **8 auto-detected MIDI controller profiles** (including **Arturia MiniLab 37**), the **61-engine** roster (`#58 FRODHES`, `#59 BS-MONO`, `#60 GRIMM`, `#61 VITALIS`), and a live **Tablet Stress Benchmark** in Settings › Diagnostics.

## What's New in 0.8.0

### 1. Hybrid Native ARM64 Multi-Core (`libfm1core_frankenlucca.so`) + `.rfm1` Wasm3
- **Native ARM64 Multi-Core Execution (`native/CMakeLists.txt`, `fl_android_native.c`, `RFMNativeCore.cpp`):**
  - Packages `libfm1core_frankenlucca.so` (`arm64-v8a`, 16 KB ELF page-aligned) compiled directly with `-O3 -DFELUCCA_CPU2=1 -DFM1CORE_NATIVE_FS1=1` and the `fl_mi_dsp` static DSP library.
  - Runs a persistent high-priority `fl_cpu2` pthread worker (`C1_ON` / `C1_RUN` / `C1_WAIT`, `SCHED_FIFO` or nice `-19`) on multi-core devices for high-polyphony real-time headroom alongside native `fb1` (`480×360`), `touch1`, `ain1` audio input, and `fs1` host hooks (`FileApi`).
- **Seamless `.rfm1` WebAssembly Coexistence (`Cores.kt`, `FirmwareCenter`):**
  - Continues to support dynamic `.rfm1` WebAssembly core loading via `wasm3` (`32 MiB`) through **Firmware › Add firmware file…**, **Get more firmware**, or system `VIEW` intents, with `CorePicker.ORDER` prioritizing `"frankenlucca"` cleanly.

### 2. `T1..T4` Ch1 Active-Track Follower Routing (`ROUTE_FOLW`)
- **Instant Track Focus Across Hardware & Touch (`AppMidi.kt`, `WorkstationControls.kt`, `DualKeybed.kt`, `PerformanceSurfaces.kt`):**
  - Tapping **`T1..T4`** (`WorkstationPartStrip`) atomically updates `FaceplateUi.optimisticPartSelect` and `AppMidi.activeTrack`, dispatching `WorkstationSysEx.partSelect(0..3)` to the core.
  - `MidiControllerRegistry.remapChannel1ToActiveTrack` remaps incoming MIDI Channel 1 controller messages (Notes, Pitch Bend, Mod Wheel, Sustain, Macros) onto the active track (`Ch 1..4`) while preserving Channels `2..16` (including `Ch 10` GM Finger Drumming pads).
  - On-screen surfaces (`2-Row 8-Oct`, shifted `Compact Test`, `4×4 RGB Pads`, `16-Step Skiff`) target the active track channel directly.

### 3. `WS | CTRL` Two-View Layout, `KEYS | 2ROW | PADS | SKIFF` Switcher & Ergonomic Proportions
- **Faceplate View & Surface Switchers (`Faceplate.kt`, `FaceplateLayout.kt`):**
  - **`WS | CTRL` (`ViewSwitcherPill`):** Instant 1-tap switching between the full **Workstation** (`WS`) console and the focused **Controls** (`CTRL`) stack.
  - **`KEYS | 2ROW | PADS | SKIFF` (`SurfaceSwitcherPill`):** Placed in the bottom-right bay for instant switching between **`Compact Test`**, **`2-Row 8-Oct`**, **`4×4 RGB Pads`**, and **`16-Step Skiff`**, synchronized with **Settings › Keys**.
- **Slimmed Keybed & Wheels + Thicker Expressive `RibbonStrip` (`FaceplateLayout.kt`, `RibbonStrip.kt`, `PitchModWheels.kt`):**
  - Rebalanced bottom-bay proportions give `WorkstationRibbonStrip` taller, easier-to-slide ergonomics (`48 dp` reference height on tablets, `tall` mode) while keeping slimmed `PB`/`MOD` wheels and keybeds comfortably within the `<= 40%` viewport height budget (`MAX_KEYBED_HEIGHT_RATIO = 0.40f`).

### 4. Illuminated Bold `PARAM 8` Labels with LED Halos & 1-Tap `RST` Reset
- **Illuminated `KnobLabelBadge` Pills (`Parts.kt`, `WorkstationControls.kt`):**
  - Live telemetry labels (`ED_CRV op 113`) on `KN1..KN4` and `K5..K8` render inside bold `KnobLabelBadge` pills with illuminated perimeter LED halos (`glowRoundRect`) and subtle text glow so active parameters stand out cleanly.
- **1-Tap `RST` Reset (`QuickResetPill`, `WorkstationResetDialog`, `ED_CRV op 116`):**
  - **Tap `RST`** in `WorkstationQuickNavBar` to reset the active UI page parameters (`WorkstationSysEx.resetPage()`, subop `0`).
  - **Long-press `RST`** to open **`RESET (TRACK T1..T4)`** with **`Reset Page`**, **`Reset Group`** (subop `1`), and **`Reset Track Sound`** (subop `2`), backed by `WorkstationSysExReply.ResetAck` and automatic telemetry refresh.

### 5. `4×4 RGB Pads` Pro (6 Modes + Hi-Hat Choke + Note Repeat + 3 RGB LED Styles)
- **Expanded `Pads4x4View` (`PerformanceSurfaces.kt`, `WorkstationControls.kt`):**
  - Expands the `4×4 RGB Pads` matrix from 4 to **6 performance sub-modes**:
    1. **`SCALE` (`Scale & Chords`):** Diatonic triads (`I..VIII`) + scale notes across 8 scales, configurable Root (`C..B`) and Octave (`1..5`).
    2. **`DRUM` (`GM Drums`):** 16 GM pads (`36 KICK`..`51 RIDE`), `ACT` vs `CH 10` routing, **Hi-Hat Choke Group** (`42` CHH / `44` PHH / `46` OHH with `HH CHK*` flash), and beat-synced **Note Repeat** (`RPT OFF`, `RPT 1/8`, `RPT 1/16`, `RPT 1/32`).
    3. **`SMPL` (`Samples & SFZ`):** Top 8 pads trigger/save sample slots (`SMPL 1..8`, `CC 80..87` with `SAVE` arming); bottom 8 pads trigger `.sfz` multi-sample bank notes across **`BANK 1..4`** (MIDI notes `36..99`).
    4. **`FX` (`Punch-In FX`):** 16 instant performance FX pads (`RPT 1/8`, `RPT 1/16`, `RPT 1/32`, `REV+`, `LPF SWP`, `HPF SWP`, `TAPE STP`, `FREEZE`, `OCT UP`, `OCT DN`, `FLANGE`, `PHASER`, `RPT THR`, `ECH THR`, `VIBRATO`, `DIVE`) via **`ED_CRV op 117`** (`WorkstationSysEx.fxPad`), with **`MOM`** / **`LATCH`** toggle and **`CLR FX`**.
    5. **`ARP` (`Arp Snaps & Favs`):** 8 Arp Snapshots (`CC 90`) + 8 Waypoints Favs (`ED_CRV op 108` + `CC 80..87`).
    6. **`WP` (`Waypoints Favs`):** 8 Waypoints Favs, 4 Corner capture/morph pads (`CRN A..D`), and 4 Orbit LFO modes (`ORB OFF`, `CIRCLE`, `FIG 8`, `WANDER`).
  - **3 RGB LED Styles (`PadLedStyle`):** Cycle **`LED:RNB`** (`Rainbow`), **`LED:FAM`** (`Family`), and **`LED:PLS`** (`Beat Pulse`) directly from the pad header bar.

### 6. 8 Auto-Detected MIDI Controller Profiles (Including Arturia MiniLab 37)
- **Multi-Controller Plug & Play Registry (`MidiControllerProfiles.kt`, `AppMidi.kt`, `SheetPages.kt`):**
  - Auto-detects connected USB/BLE MIDI controllers (or accepts manual selection in **MIDI & audio › Connected Controller Profile**) across **8 profiles**:
    1. **Novation Launchkey MK4** (`37 / 49 / 61 / Mini MK4`)
    2. **Novation Launchpad X / Mini MK3** (`8×8` grid + drum pads + macro row + transport)
    3. **Arturia MiniLab 37 / MiniLab 3** (`CC 74, 71, 76, 77, 93, 18, 19, 16` → `K1..K8`, faders `CC 82, 83, 85, 17` → `T1..T4` Vol, Ch 10 pads, Pitch/Mod)
    4. **Arturia KeyLab Essential 49/61 MK3 & KeyStep 37** (`CC 14..21` → `K1..K8`, faders `CC 23..30` → Macros 1–8; KeyStep `CC 74, 71, 76, 77` → `K1..K4`)
    5. **Akai MPK Mini MK3 / Plus / MPK249** (`CC 70..77` → `K1..K8`, Ch 10 pads)
    6. **M-Audio Oxygen Pro 49 / Mini** (`CC 71..78` → `K1..K8`, faders `CC 12..15`, macros `CC 16..19`, transport)
    7. **Nektar Impact LX49+ / LX61+** (`CC 71..78` → `K1..K8`, dual-bank faders `12..19` / `41..48`, transport)
    8. **Generic Class-Compliant MIDI Controller** (`CC 56..63` Macros, `CC 80..83` / `CC 7` Track Vol, Auto-Learn suggestions)
  - Supports **Soft-Pickup (`ControllerTranslationState`)**, **Relative Encoders (`REL64`, `REL2C`, `RELSIGN`)**, and universal `CC 120`/`123` MIDI Panic.

### 7. 61-Engine Roster & Tablet Stress Benchmark
- **61 Selectable Synthesis Engines (`FRANKENLUCCA_ENGINES`):**
  - Adds **`#58 FRODHES`** (*Mutable & Physical*), **`#59 BS-MONO`** (*Analog & Bass*), **`#60 GRIMM`** (*Sample, Granular & Vocal*), and **`#61 VITALIS`** (*Wavetable, Hybrid & Ensemble*) to `< ENG | ENGINE | ENG >` stepping and the 6-family modal picker.
- **Tablet Stress Benchmark (`Settings › Diagnostics › Tablet Stress Benchmark` — `TabletStressBenchmark.kt`):**
  - Runs 5 escalating 10-second live Oboe stages (`SEEDS / VA PRO · 8 Voices`, `16 Voices`, `32 Voices`, `4-Part Layer + INS1..3 + Reverb/FDN8`, and `Rapid SysEx Telemetry Storm`), outputting per-stage `core_load_pct`, `core_avg_us`, `core_max_us`, `xruns`, `underruns`, `buffer_size`, `maxSafeVoices`, `recommendedBackend`, and `safeMaxSummary` JSON & UI readouts.

## Recommended Paired Core & Companion Packs

- **FrankenLucca Unleashed `v0.80`** (`frankenlucca_unleashed-0.80.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, and `felucca_unleashed-surge_data_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v0.80

## Install

1. Download **`FrankenLuccaStudio-0.8.0.apk`** (and `FrankenLuccaStudio-0.8.0.apk.sha256` when published) on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily disable **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-0.8.0.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Optional integrity verification:
   - `shasum -a 256 -c FrankenLuccaStudio-0.8.0.apk.sha256` (or `certutil -hashfile FrankenLuccaStudio-0.8.0.apk SHA256` on Windows)
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Test Coverage (`0.8.0`)

- **PC-First JVM Unit Test Suites (`app/src/test`):**
  - `MidiControllerProfilesTest` (all 8 profiles including Arturia MiniLab 37, relative encoders, soft pickup, Ch1 active-track follower, transport, drum pads, Launchpad grid, Auto-Learn)
  - `Pads4x4RgbModesTest` (6 sub-modes, `.sfz` 4-bank addressing, `ED_CRV op 117` FX pads, Hi-Hat Choke group, Note Repeat rates, 3 RGB LED styles)
  - `WorkstationTrackChannelTest` (atomic `T1..T4` part select, keybed channel routing, telemetry boot arm retry, `ResetAck`, `FxPadAck`)
  - `WorkstationSysExTest`, `WorkstationTelemetryTest`, `ModMatrixTest`, `PerformanceSurfacesTest`, `RibbonStripTest`, `WorkstationLayoutTest`, `DualKeybedTest`, `DisplayScaleTest`, `FaceplateTest`, `VersionGuardTest`, `FirmwareLibraryTest`, `MidiMapTest`, `MidiSettingsTest`, `OmxTest`, and `ManagerListTest`.
- **Android Instrumentation Suites (`app/src/androidTest`):**
  - `WorkstationUiTest` (`WorkstationFaceplateUiTest` & `WorkstationAppUiTest`: `WS | CTRL` view switcher, `KEYS | 2ROW | PADS | SKIFF` surface switcher, `PARAM 8` / `MACROS 1–8` & `KnobLabelBadge`, `RST` tap/long-press dialog, 6 `4×4 RGB Pads` modes & LED styles, `RibbonStrip`, `MOD`, `CMP`)
  - `CoreTest`, `PerfTest`, `FrankenLuccaStressTest`, `AudioControlDeviceTest`, `FaceplateUiTest`, `PanelMidiTest`, `WiringTest`, `LinkTest`, `MidiDevicesTest`, `OmxScreenTest`, and `ManagerTest`.
