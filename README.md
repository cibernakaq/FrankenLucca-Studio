<p align="center">
  <img src="docs/assets/frankenlucca-studio-icon.svg" alt="FrankenLucca Studio icon" width="96" height="96" />
</p>

# FrankenLucca Studio

[![Version: 2.6.0](https://img.shields.io/badge/version-2.6.0-brightgreen.svg)](https://github.com/cibernakaq/FrankenLucca-Studio/releases/tag/v2.6.0)
[![Paired Core: FrankenLucca Unleashed v2.60](https://img.shields.io/badge/core-FrankenLucca%20Unleashed%20v2.60-blue.svg)](https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.60)
[![License: GPL-3.0-only](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

**FrankenLucca Studio** (`2.6.0`, `versionCode = 32`) is an Android **tablet-first** Synthesizer Workstation host built on the heritage of [Quixotic7/RemoteFM1Android](https://github.com/Quixotic7/RemoteFM1Android) and directly embedding **[FrankenLucca Unleashed (`v2.60`)](https://github.com/cibernakaq/FrankenLucca)** (`libfm1core_frankenlucca.so` `float32` ARM64 Multi-Core engine + **Universal `ULP2`/`ULB2` 21-Category Preset Browser** + **Reimplemented Dual-Scene `#53 SURGE v2` & `.fxp`/`.wt` Transcoder** + **Novation Launchkey 49 MK4 64-Pad / 9-Fader / OLED Bidirectional Cockpit** + **Google AI Edge `LiteRT 2.4.1` Qualcomm QNN Hexagon HTP NPU**, alongside the **[Turbo Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)** and native **VST3 / CLAP / LV2** DAW + 2027+ ARM64 SBC bundles). External `.rfm1` firmware cartridges remain retired, while `wasm3` (`-O3 -ffast-math -fno-math-errno`) powers a multi-ABI **Plugdata (`hvcc`) & Faust (`.wasm`) MIDI/MPE Host** inside `#63 USER DSP` (`UserDspWasm.cpp`).

Its mission is simple: deliver a **Flagship Workstation on an Android Tablet + Budget 3+ Octave MIDI Controller**—turning a capable Android 10+ (`arm64-v8a`, recommended `8 GB+` RAM / octa-core `2.4 GHz+` w/ Snapdragon Hexagon NPU / Android 13+ ADPF) tablet and an affordable USB or Bluetooth MIDI keyboard into a tactile, low-latency, 4-part multi-timbral synthesizer studio. It ships with the **641-preset Surge XT Factory Base Pack (`3.27 MiB`) pre-embedded** for instant first-boot play, and unlocks all **`3,563` Surge XT presets + `1,097` `.wt` wavetables + `200` Scala tunings** via 1-tap Expansion Pack install or original Surge folder mounting.

FrankenLucca Studio uses an independent **`applicationId = "org.frankenlucca.studio"`** and standalone release packaging (**`FrankenLuccaStudio-2.6.0.apk`**), so it installs and updates cleanly **side-by-side** with upstream `Quixotic7/RemoteFM1Android` (`com.quixotic7.remotefm1`) without package collisions.

---

## Core Architecture & Workstation Capabilities

### 1. Pure Native ARM64 Multi-Core (`NATIVE MC`, `float32`) + ADPF `PerformanceHintManager`
- **Adaptive ARM64 Multi-Core (`libfm1core_frankenlucca.so`):** Embeds **FrankenLucca Unleashed `v2.10`** directly as native `arm64-v8a` machine code with end-to-end `float32` audio (`fm1core_audio_f32`), adaptive POSIX/futex worker threads (`mc_workers`, `mc_cores`), Big/Prime cluster pinning (`mc_big_cores`, `mc_big_pinned`), and Android **ADPF `PerformanceHintManager`** (`APerformanceHint_createSession` / `APerformanceHint_reportActualWorkDuration` on Android 13+) for sustained low-latency polyphony, alongside 16 KB ELF page alignment, `fs1` storage hooks, `480×360` (`4:3`) `fb1` framebuffer, `touch1` screen input, and `ain1` stereo audio input.
- **Dedicated Multi-ABI Plugdata (`hvcc`) & Faust `.wasm` Sandbox (`wasm3`):** `wasm3` (`-O3 -ffast-math -fno-math-errno` + zero-alloc `env.*` ARM64 fast-math imports) auto-detects **Extended Felucca ABI (`fl_dsp_*`)**, **Heavy / Plugdata (`hvcc`)**, and **Official Faust (`faust -lang wasm`)** modules in **Sound Lab › `DSP/AI`**, with lock-free MIDI/MPE/Bend/CC routing (`ALL | CH 1 | MPE`), `1V / 2V / 4V` Faust voice allocation, SAF `.wasm` + `.json` import, `/sdcard/Documents/felucca_unleashed/dsp/` scanning, `3`-stage output safety + `8 ms` watchdog, and **`12` bundled procedural foley/instrument `.wasm` examples** (`Wood Knock`, `Leaf Wind`, `Glass Shatter`, `Exhausted Panting`, `Dog Whimper`, `Chalkboard Nails`, `Creaking Door`, `Thunder & Lightning`, `Rooster Crow`, `Child Giggle`, `Tin Roof Rain`, `Bubbling Stream`) alongside `demo_sine.wasm`. External `.rfm1` cartridges remain retired.

### 2. Workstation Ergonomics, `Display Tone` & Hardware-Inspired Chassis Themes
- **Unobstructed `4:3` (`480×360`) LCD + `Display Tone` (`SOFT_STUDIO` Default):** Clean bezel without a protective sticker overlay, paired with GPU-accelerated `ColorMatrix` tone calibration (`Soft Studio` default: `78%` saturation, `86%` brightness, `95%` contrast; plus `Night Dim`, `Vivid 100%`, `Warm Amber`, and manual Saturation/Brightness sliders in **Settings › Display**).
- **Hardware-Inspired Chassis Themes (`tokens.json` / `Theme.kt`):** **`Stellar Freak`** *(new default: matte charcoal + signal orange/cyan)*, **`Leviathan Teal`** *(titanium-slate + luminous turquoise + amber)*, and **`Titanium MK2`** *(medium satin gray + deep slate wells + amber/silver)* join `Dark Slate`, `Warm Graphite`, `Nocturne Ash`, `Tangerine`, `Midnight`, `Mint`, `Lilac`, `Cream`, `Studio Gray`, and High Contrast palettes (`14` total, paired with `FREAK`, `LEVIA`, and `TITAN` firmware palettes).
- **Two-View Layout Switcher (`WS | CTRL`):**
  - **`WS` (Workstation):** Full desktop-inspired faceplate with the centered `4:3` (`480×360`, `1.50×` default scale, configurable `1×..2×`) `touch1` LCD, 4 always-visible navigation knobs (`MASTER`, `SELECT`, `PRESETS`, `ALGORITHM`), 8 under-LCD parameter knobs, quick-nav bar (`SEL`, `VAL`, `MST %`, `CMP`, `MOD`, `RST`, `LAB`), `< ENG | ENGINE | ENG >` switcher, `T1..T4` track buttons, `LATCH` / `TAP` / `MUTATE` / `UNDO`, full console buttons (`EDIT`, `ENV`, `LFO`, `FX`, `ARP`, `SEQ`, `SEL`, `SAVE`, `GLO`, `HOME`, `PLAY`, `REC`), 1-tap `HELP` (`[GLO + EDIT]`) and `PANIC` (`CC 123`), `OCT -/+`, left Pitch/Mod wheels, horizontal `RibbonStrip`, and bottom performance surface.
  - **`CTRL` (Controls):** Focused layout pairing an enlarged `4:3` LCD with a swipeable 4-knob row (`MAIN` | `KN 1–4` | `MACROS`) and a swipeable `BUTTONS` | `KEYS` deck.
- **Bottom-Right Surface Switcher (`KEYS | 2ROW | PADS | SKIFF`) & `HIDE KB` External-MIDI Toggle:** Switches the bottom performance bay in one tap between **`Compact Test`**, **`2-Row 8-Oct`**, **`4×4 RGB Pads`**, and **`16-Step Skiff`**, also mirrored in **Settings › Keys** alongside 5 independent `KeybedTheme`s (`Classic Ivory`, `Match Chassis`, `Dark Obsidian`, `Warm Amber`, `High Contrast`). Right beside `WS | CTRL`, the **`HIDE KB` / `SHOW KB`** toggle is always visible and becomes active whenever a connected, functional external MIDI keyboard (`USB`/`BLE`) is detected: activating `HIDE KB` hides the on-screen touch keys and Pitch/Mod wheels, expands the upper LCD screen and knobs into the reclaimed space, keeps the horizontal **`RibbonStrip` visible and taller (`76–86 dp` on tablets)** full-width for expressive pitch/mod/XYZ/spice gestures, and automatically restores keys & wheels if the external MIDI controller disconnects.
- **Ergonomic Surface Proportions & Expanded `PADS` / `SKIFF` Height (`Always show touch strip`):** Slimmed keybed and left-side Pitch Bend / Modulation wheels keep the bottom bay within the `<= 40%` viewport height budget. In **`PADS`** (`4×4 RGB Pads`) and **`SKIFF`** (`16-Step Skiff`) modes, the horizontal `RibbonStrip` hides automatically by default so pads and step buttons expand vertically into the reclaimed space while keeping the left Pitch/Mod wheels active; toggle **Settings › Keys › `Always show touch strip`** on if you want the ribbon strip (`PITCH`, `MOD`, `XYZ`, `SPICE / DICE`) visible above `PADS` and `SKIFF`.

### 3. `PARAM 8` Modulation Rings, `JOIN` Arrows, `Sound Lab`, `SMAT 40`, & `RST`
- **Illuminated `PARAM 8` Knobs, Live Modulation Rings, Active `SMAT 40` Micro-Badges & `JOIN` Catch Arrows (`ED_CRV op 112 / 113 / 118`):** `KN1..KN4` (Row 1) and `K5..K8` (Row 2 via `ED_CRV op 112`) display real-time parameter labels inside bold `KnobLabelBadge` pills with LED halos, **outer cyan modulation arcs**, **clickable source micro-badges (`L1`, `E2`, etc.)** that jump straight to that slot in `ModMatrixOverlay`, and **amber `▲` / `▼` `JOIN` directional catch arrows** when soft-takeover `JOIN` mode is active.
- **`Sound Lab` (`LAB` — `ED_CRV op 82 / 106 / 118..127`):** Interactive studio control, Tri-VCO, wavetable, clip-launching, DSP, Hexagon NPU AI, and mixer suite featuring **7 dedicated tabs** (`JN-80`, `VITALIS`, `SCENES`, `MOD/EQ`, `MB/NN` w/ 5 `NN-AMP` models `OFF/TUBE/TAPE/FUZZ/CRISP`, `DSP/AI` w/ `HEXAGON NEURAL-INR 32-NODE WT` `WAVE/3D-WT/SPEC/XY` + `SYNC NPU` + `Stream Hexagon WT → Core`, and `MIXER` 4-Track + 16ch GM Bus console w/ `SER/PAR/SPLIT` filter switches):
  - **`JN-80` (`VA PRO TRI-VCO`, `MANUAL` Snapshot, `Q1..Q4` & `JN-80 / VOICE`):** Sync physical knob positions to the active track, save/recall 4 instant engine+preset slots, sculpt **`VA PRO TRI-VCO`** (`ED_CRV op 106 sub 4/5`, auto-expanding for `#56 VA PRO`: `Link VCO2 to SHAPE`, `VCO2 Shape`, `VCO3 Mode` `FREE`/`SUB -1`/`SUB -2`, `VCO3 Shape`, `VCO3 Semi`, `VCO3 Detune`, `VCO3 Level`, `Noise Level`, `Cross Mod` `OFF`/`FM`/`RM`), configure `Voice Alloc` (`STEAL` vs `ACTIVE`), `Takeover` (`JUMP` vs `JOIN`), `Voice Spread` (`0..100%`), `LCD Tone` (`Soft` / `Night` / `Vivid`), and **Juno** analog controls (`Juno VCA`, `Juno VCF Invert`, `Juno Chorus`, `LFO Delay`).
  - **`VITALIS` (`VITALIS WT` + `Dual-Warp & Cubic Smooth`):** Edit `USR1..USR4` frames `F1..F8` with the touch-drawable **`Wave Lines`** curve painter (32 nodes interpolated to 256 samples), 64-bar **`Harmonics`** editor, **`FM / RM Osc`**, **`Audio → WT`** extraction (`Blend`, `Pitch Splice`, `Vocode`), plus **`VITALIS Dual-Warp & Cubic Smooth`** (`Warp B` across 16 modes, `Warp B Amt`, `Cubic Interpolation`, and `A -> B` / `B -> A` chain order).
  - **`SCENES` (`SCENE MATRIX 4×4`):** 4×4 clip and scene launcher across `T1..T4` (`S1..S4` scenes, `P1..P16` pattern slots, `FREE` / `1/4` / `1 BAR` / `4 BAR` quantize, per-track `STOP`, and `STOP ALL`).
  - **`MOD/EQ` (`LFO Chaos & PATH 2D` + `DRAW FLT 16-Band EQ`):** Shape `LFO 1` / `LFO 2` with `Lorenz`, `Rossler`, `Fig-8`, and `Spiral` presets or drag nodes on the interactive 16-node **`PATH 2D`** XY canvas; sculpt tone on the touch-drawable 16-band **`DRAW FLT`** graphic EQ (`Filter Q` + `Flat` / `Tilt+` / `Scoop` / `Vocal` presets).
  - **`MB/NN` (`MB-SPLT` + `CONVL` + `NN-TUBE` / `NN-TAPE`):** Configure `2-BAND` / `3-BAND` multiband crossover (`X-Over Freq`, `Low Band Bypass`), 8 convolution IRs (`Plate`, `Hall`, `Spring`, `Room`, `Cabinet`, `Studio`, `Cath`, `Box` + `IR Damp`), and `RtNeuralInsert` ARM64 NEON **`NN-TUBE`** / **`NN-TAPE`** neural analog preamp (`Drive`, `Bias`).
  - **`DSP/AI` (`#63 USER DSP` Multi-ABI Faust / Plugdata `hvcc` `.wasm` Host & `Hexagon NPU / LiteRT AI`):** Auto-detects compiled **Extended Felucca**, **Plugdata (`hvcc`)**, and **Faust (`-lang wasm`)** `.wasm` modules via SAF **Import `.wasm`** (`+.JSON`), shared `/sdcard/Documents/felucca_unleashed/dsp/` scanning, or the **`12` bundled procedural `.wasm` examples** (+ `demo_sine.wasm`) inside an isolated `wasm3` sandbox (`SYNTH` / `INSERT`, `Dry/Wet`, `ALL | CH 1 | MPE` MIDI routing, `1V / 2V / 4V` Faust polyphony, `TRIG` audition, `4..8` dynamic parameters, `8 ms` watchdog), and generates scale-quantized 16-step accompaniment across **`Bass T2`**, **`Chords T3`**, and **`Drums T4`** using Qualcomm **Hexagon NPU / LiteRT (`QnnDelegate`)** or the zero-network quantized int8 **Local Markov/LSTM** engine (`Ambient`, `Techno`, `Neo-Soul`, `Breakbeat`, `Ambient Fauna`).
- **`MACROS 1–8` (`CC 56..63`) & Latching `M1..M8` Buttons:** Toggles the 8 under-LCD knobs cleanly to `TIMB`, `ENV`, `FILT`, `CHAR`, `MOTN`, `SPAC`, `DRIV`, and `PTCH` with bipolar LED rings and latching `M1..M8` switches.
- **Hardware Compare A/B (`CMP` — `ED_CRV op 114`) & 1-Tap `RST` Reset (`ED_CRV op 116`):**
  - Tap **`CMP`** to capture Snapshot A or toggle `A <-> B` (`CMP A` / `CMP B`); long-press to capture a fresh Snapshot A.
  - Tap **`RST`** to reset the active UI page parameters (`Reset Page`); long-press **`RST`** to open the **`RESET (TRACK T1..T4)`** dialog for **`Reset Page`**, **`Reset Group`**, or **`Reset Track Sound`**.
- **Visual `SMAT 40` Mod Matrix Grid (`MOD` — `ED_CRV op 115`):** Interactive 40-slot per-track modulation matrix editor covering **`60` sources**, **`111` destinations**, **`5` curves** (`LIN`, `EXP`, `LOG`, `S-CRV`, `STEP`), **`4` polarities** (`BI`, `UNI`, `ABS`, `GATE`), `-100..+100` bipolar depth, per-slot `BYPASS`/`CLR`, `ALL 40` / `ACTIVE ONLY` filtering, and direct `T1..T4` switching.

### 4. `4×4 RGB Pads` Pro (Enlarged Spacing, 6 Modes + 3 LED Styles) & `16-Step Skiff`
- **`4×4 RGB Pads` (`HostKeybedMode.PERF_PADS_4X4`):** Velocity-sensitive (`56..127`) multi-touch RGB matrix with **enlarged, comfortable pad spacing**, **6 performance modes**, and **3 RGB LED styles** (`LED:RNB` Rainbow, `LED:FAM` Family, `LED:PLS` Beat Pulse):
  1. **`SCALE` (`Scale & Chords`):** Diatonic triads (`I..VIII`) on the top two rows and single scale notes on the bottom two rows across 8 scales, root `C..B`, and octaves `1..5`.
  2. **`DRUM` (`GM Drums`):** 16 GM drum pads (MIDI notes `36..51`, `KICK..RIDE`) with `ACT` / `CH 10` routing, **Hi-Hat Choke Group** (`42` CHH / `44` PHH / `46` OHH), and beat-synced **Note Repeat** (`RPT OFF`, `RPT 1/8`, `RPT 1/16`, `RPT 1/32`).
  3. **`SMPL` (`Samples & SFZ`):** Top 8 pads trigger or save sample slots (`SMPL 1..8`, `CC 80..87` with `SAVE` arming); bottom 8 pads play `.sfz` sampler instruments across 4 banks (`BANK 1..4`, MIDI notes `36..99`).
  4. **`FX` (`Punch-In FX`):** 16 instant performance FX pads (`RPT 1/8`, `RPT 1/16`, `RPT 1/32`, `REV+`, `LPF SWP`, `HPF SWP`, `TAPE STP`, `FREEZE`, `OCT UP`, `OCT DN`, `FLANGE`, `PHASER`, `RPT THR`, `ECH THR`, `VIBRATO`, `DIVE`) via `ED_CRV op 117`, with momentary (`MOM`) or `LATCH` mode and `CLR FX`.
  5. **`ARP` (`Arp Snaps & Favs`):** 8 Arp Snapshots (`CC 90`, `0..7` recall / `64..71` save) + 8 Waypoints Favs (`ED_CRV op 108` + `CC 80..87`).
  6. **`WP` (`Waypoints Favs`):** 8 Waypoints Favs, 4 Corner capture/morph triggers (`CRN A..D`), and 4 Orbit LFO modes (`ORB OFF`, `CIRCLE`, `FIG 8`, `WANDER`).
- **`16-Step Skiff` (`HostKeybedMode.STEP_STRIP_16`):** 16 illuminated sequencer step pads across 4 pages (`PG 1..4`, steps `1..64`), live playhead LED sync, and selectable `STEP` / `TOUCH` (`rfm1_touch`) / `MIDI` dispatch.

### 5. `T1..T4` Ch1 Active-Track Follower & 8 Auto-Detected MIDI Controller Profiles
- **`T1..T4` Active-Track Ch1 Follower (`ROUTE_FOLW`):** Selecting `T1..T4` immediately updates both the firmware active part and `AppMidi.activeTrack`, remapping incoming Channel 1 controller notes, Pitch Bend, Mod Wheel, Sustain, Macros, and on-screen surfaces onto the selected track (`Ch 1..4`) while keeping Channels `2..16` (including `Ch 10` GM pads) intact.
- **8 Plug & Play Controller Profiles (`MidiControllerRegistry`) & Launchkey MK4 Bidirectional DAW Sync:** Auto-detects connected USB/BLE MIDI controllers (or lets you override manually in **MIDI & audio › Connected Controller Profile**) with encoder mapping, soft pickup, relative encoder support (`REL64`, `REL2C`, `RELSIGN`), faders (`T1..T4` volume), macros (`CC 56..63`), transport (`CC 114..118`), and Ch 10 pads:
  1. **Novation Launchkey MK4** (`25 / 37 / 49 / 61 / Mini MK4`) — includes **bidirectional DAW port feedback** (`LaunchkeyProfile` + `LaunchkeyDawFeedback`): DAW Mode handshake (`9F 0C 7F`/`00`), true 7-bit RGB pad SysEx (`F0 00 20 29 02 <modelId> 01 43 <padId> <R> <G> <B> F7`, `0x14` regular MK4 & `0x13` Mini MK4) synced to active Theme, active Track `T1..T4`, and Surface Mode (`SCALE`/`DRUM`/`SMPL`/`FX`/`ARP`/`WP`), plus OLED Display SysEx (`0x20` stationary Engine/Preset/Page + `0x21` temporary Macro/Encoder readouts), toggled via **`Launchkey MK4 LEDs & OLED`** in **MIDI & audio** (`MidiSheet`).
  2. **Novation Launchpad X / Mini MK3**
  3. **Arturia MiniLab 37 / MiniLab 3**
  4. **Arturia KeyLab Essential 49/61 MK3 & KeyStep 37**
  5. **Akai MPK Mini MK3 / Plus / MPK249**
  6. **M-Audio Oxygen Pro 49 / Mini**
  7. **Nektar Impact LX49+ / LX61+**
  8. **Generic Class-Compliant MIDI Controller**

### 6. 64 Selectable Synthesis Engines (`1,989` Audited Slots, Wave 2 Frontier DSP) & Tablet Stress Benchmark
- **70 Engines in 6 Families (`FRANKENLUCCA_ENGINES`, `71` Total Incl. `#1 DIGITAL`, `2,143` Audited Preset Slots):** Steps cleanly with `< ENG` / `ENG >` or the 6-family modal picker across `Analog & Bass` (15), `FM, PD & Organ` (7), `Wavetable, Hybrid & Ensemble` (17 — incl. new `#69 ATTRACTOR` chaotic ODEs/CA & `#70 SPECTRA` SMS resynthesis), `Mutable & Physical` (11), `Sample, Granular, Vocal & Noise` (17 — incl. new `#68 MOSAIC` corpus concatenative synth), and `Drums & Percussion` (3). Embedded `v2.30` pairs Hexagon NPU `LiteRT 2.4.1` `Neural-INR` + **Wave 2/4 Signalsmith & RTNeural DSP** (`grand_avg_rms = 0.1860`, `0` silent, `0` NaN, `0` clipping).
- **Turbo Browser Wasm Workstation (`/demo/`):** Audition the paired `v2.10` core cleanly in any desktop or mobile browser at **[`https://cibernakaq.github.io/FrankenLucca/demo/`](https://cibernakaq.github.io/FrankenLucca/demo/)** (`5.2%` RT load, `128 MiB` heap, live Mic-In, drag-and-drop `.mid`/`.sf2`/`.wav`/`.wt`, `KEYS | 2ROW | PADS | SKIFF`, `KN1..K8`, and 3 hardware themes).
- **Tablet Stress Benchmark (`Settings › Diagnostics`):** Runs a 5-stage live Oboe DSP stress suite (`SEEDS / VA PRO 8 → 16 → 32 voices`, `4-Part Layer + INS1..3 + Reverb/FDN8`, and `Rapid SysEx Telemetry Storm`), reporting real `core_load_pct`, `core_avg_us`, `core_max_us`, `xruns`, `underruns`, `buffer_size`, and `safeMaxSummary`.

### 7. MIDI Files (`.mid`) Import & Export Studio (`16`-Ch GM Bus + `T1..T4`, `ED_CRV op 125`)
- **Two Entry Points + `ACTION_VIEW` `.mid`/`.midi` Launch:** Open **Controls › MIDI Files (.mid)** or **MIDI & audio › MIDI Files (.mid)**, or tap any `.mid` / `.midi` file in an Android file manager to jump straight into the planner.
- **1-, 4-, and 5–16 Track Mapping (`Hybrid 4 Synth + 12 GM Bus`):** Keeps the **4 live synthesis tracks (`T1..T4`)** intact while routing remaining channels (`up to 16`) to **`ul_gm_bus`** (`32`-voice polyphonic SoundFont PCM backing supporting `/data/soundfonts/gm_default.sf2` + Data Pack 2 `.sf2` + algorithmic fallback), alongside **`Quick 1-Tap Import`**, **`Smart 4-Track`**, **`Multi-Map`**, **`Merge Roles`**, and **`Long Song (>512)`**, per-channel **`T1 | T2 | T3 | T4 | GM | Off`** chips, `Bus ON/OFF`, `Mute GM`, `Backing Vol`, and **`Assign GM → Synth Engines`**.
- **Pattern & `SONG Chain` `.mid` Export:** Transfers Patterns or full `SONG Chain`s from the firmware over **`ED_CRV op 125`** in **`Type 1 (4 Tracks + Tempo)`** or **`Type 0 (Single Track)`**, with **`Save .mid File…`** (SAF `CreateDocument`), **`Share .mid…`** (`FileProvider`), and **`Save to Firmware /data/midi/`**.

---

## Visual Tour (Live Android Tablet & Paired Firmware Views)

| Workstation View (`WS` + `NATIVE MC` + `PARAM 8` Rings) | `4×4 RGB Pads` Pro (`SCALE` / `DRUM` / `SMPL` / `FX`) | `Sound Lab` (`MANUAL` / `Q1–Q4` / `JN-80`) |
| :---: | :---: | :---: |
| ![Workstation home view on tablet](docs/images/tablet_ws_home.png) | ![4x4 RGB Pads Pro view on tablet](docs/images/tablet_pads_4x4.png) | ![Sound Lab panel on tablet](docs/images/tablet_sound_lab.png) |

| `VITALIS` Wavetable Editor (`Wave Lines` / `Harmonics`) | Focused Controls View (`CTRL`) | `#62 FAUNA` Bio-Acoustic Creature Synth | `#61 VITALIS` Spectral Wavetable |
| :---: | :---: | :---: | :---: |
| ![Vitalis wavetable editor on tablet](docs/images/tablet_vitalis_wt.png) | ![Controls view on tablet](docs/images/tablet_ctrl_view.png) | ![Fauna engine](docs/images/fw_fauna.png) | ![Vitalis engine](docs/images/fw_vitalis.png) |

| Home & Quad-Track Mixer | `#56 VA PRO` Tri-VCO (`EDIT 1`) | `#56 VA PRO+` (`PG 1..4` WDF & Tri-VCO) | `#58 FRODHES` Electric Piano | `#59 BS-MONO` Bass & Acid |
| :---: | :---: | :---: | :---: | :---: |
| ![Home screen](docs/images/fw_home.png) | ![VA PRO Tri-VCO](docs/images/fw_vapro.png) | ![VA PRO+ Pro View](docs/images/vapro_pro_480.png) | ![Frodhes engine](docs/images/fw_frodhes.png) | ![BS-Mono engine](docs/images/fw_bsmono.png) |

| `#60 GRIMM` Dark Ambient | `#64 NOISE PRO` Procedural Noise |
| :---: | :---: |
| ![Grimm engine](docs/images/fw_grimm.png) | ![Noise Pro engine](docs/images/fw_noisepro.png) |

See [docs/WORKSTATION-MANUAL.md](docs/WORKSTATION-MANUAL.md) for the complete control-by-control guide, [docs/RELEASE-NOTES-v2.1.0.md](docs/RELEASE-NOTES-v2.1.0.md) for the `2.1.0` release notes, **[Tutorial 11 — Ordered Installation Guide](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)**, the **[Turbo Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)**, and the **[Online Manuals & Tutorials Hub (`#docs`)](https://cibernakaq.github.io/FrankenLucca/#docs)** for full synthesis tutorials and Cookbook recipes.

---

## Install (Sideload)

FrankenLucca Studio for Android is distributed via GitHub Releases (see **[Tutorial 11](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)** for the full ordered setup including Data Packs 1 & 2):

1. On your Android 10+ (`arm64-v8a`) tablet or phone, download **`FrankenLuccaStudio-2.1.0.apk`** from [**cibernakaq/RemoteFM1Android Releases**](https://github.com/cibernakaq/FrankenLucca-Studio/releases).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.1.0.apk`** and tap **Install** — the `v2.10` native `arm64-v8a` engine boots out of the box with no separate `.rfm1` firmware import needed.

> [!IMPORTANT]
> **Side-by-Side Coexistence with Upstream `Quixotic7/RemoteFM1Android`:**
> FrankenLucca Studio uses **`applicationId = "org.frankenlucca.studio"`**, so it installs **side-by-side** with upstream `Quixotic7/RemoteFM1Android` (`com.quixotic7.remotefm1`) without overwriting upstream data. Releases signed with this fork's release key (`CN=cibernakaq`) update seamlessly over one another.

Verify download integrity and release signature (optional):

    # macOS / Linux: shasum -a 256 FrankenLuccaStudio-2.1.0.apk
    # Windows: certutil -hashfile FrankenLuccaStudio-2.1.0.apk SHA256
    apksigner verify --print-certs FrankenLuccaStudio-2.1.0.apk

`FrankenLuccaStudio-2.1.0.apk` (`32,572,118` bytes) SHA-256:
`c0c28fffbc6f47e36474ad1abac3e9611544c6b18f4bf7bcf4c727655492ad1f`

Expected fork release certificate digest:
`Signer #1 certificate SHA-256 digest: 60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

---

## Storage & Virtual Carts

FrankenLucca Studio maps Virtual Carts storage (`fs1` / SAF `RemoteFM1/` and `/sdcard/Documents/felucca_unleashed`) so external patches, wavetables, microtunings, and multi-samples sync cleanly:

- **Presets (`presets/*.u1p`):** Surge XT banks (`SX_*.u1p`) and user patches (`ULP1`).
- **Wavetables (`wavetables/*.wt`):** Surge XT `"vawt"` multi-frame wavetables for `#49 DWAVE`.
- **Tunings (`tunings/*.scl`, `*.kbm`):** Scala microtuning scales and keyboard maps.
- **SoundFonts (`soundfonts/*.sf2`):** 19 `CC0 1.0` SoundFont 2.04 instruments (`felucca_unleashed-soundfont_pack.zip` Data Pack 2) for **`#12 SAMPLE` (`SAMPLE PRO`)** auto-load and `SAVE > FILES > SAMP`.
- **Samples (`samples/*.wav`, `*.sfz`):** User WAV samples and SFZ multi-sample instruments for `#12 SAMPLE`, `#50 GRNSM`, and the `4×4 RGB Pads` `SMPL` mode.
- **MIDI Files (`midi/*.mid`, `*.midi`):** Standard MIDI Files for `SAVE > FILES > MIDI` and `MIDI Files (.mid)` Studio import/export.
- **Projects, Patterns, Songs, Text, P600:** `projects/*.f11`, `patterns/*.fpt`, `songs/*.fsg`, `text/*.txt`, and `p600/*.syx`.

---

## Repository Layout

- `app/`: Android application (Kotlin + Jetpack Compose; `applicationId = "org.frankenlucca.studio"`, `namespace = "com.quixotic7.remotefm1"`, minSdk 29, targetSdk 36, `arm64-v8a`).
  - `RfmEngine.kt`, `RfmLink.kt`, `FakeUnit.kt`, `RfmMidi.kt`, `Fm1Candidate.kt`, `LinkModels.kt`, `BleScanner.kt`, `AppModel.kt`, `AppMidi.kt`, `PlaybackService.kt`, `AudioOutput.kt`, `AudioControl.kt`.
  - `ai/`: `HexagonAiCompanion.kt` (Hexagon NPU / LiteRT `QnnDelegate` + local quantized int8 Markov/LSTM accompaniment companion).
  - `dsp/`: `UserDspNative.kt` (Felucca User DSP `.wasm` ABI validator, built-in `demo_sine.wasm`, and JNI bridge).
  - `firmware/`: `Cores.kt`, `FirmwareCenter.kt`, `FirmwareLibrary.kt`, `FirmwareStore.kt`, `TabletStressBenchmark.kt`.
  - `midi/`: `MidiControllerProfiles.kt`, `LaunchkeyProfile.kt`, `LaunchkeyDawFeedback.kt`, `MidiParser.kt`, `MidiProjectMapper.kt`, `MidiFileBridge.kt`, `MidiMap.kt`, `MidiLearn.kt`, `ControllerInput.kt`, `MidiSettings.kt`.
  - `ui/faceplate/`: `Faceplate.kt`, `FaceplateLayout.kt`, `FaceplateState.kt`, `SoundLabPanel.kt`, `SoundLabV100Panels.kt`, `WorkstationControls.kt`, `ModMatrixOverlay.kt`, `PerformanceSurfaces.kt`, `DualKeybed.kt`, `PitchModWheels.kt`, `RibbonStrip.kt`, `Parts.kt`, `PanelFeed.kt`.
  - `ui/`: `MainScreen.kt`, `SheetPages.kt`, `SupportCommunity.kt`, `DiagnosticsScreen.kt`, `FantasyViews.kt`, `MidiSheet.kt`, `MidiFileSheet.kt`.
  - `src/test`: PC-first JVM unit test suites (`Wave2BV100Test`, `VersionGuardTest`, `MidiControllerProfilesTest`, `Pads4x4RgbModesTest`, `WorkstationTrackChannelTest`, `WorkstationTelemetryTest`, `ModMatrixTest`, `WorkstationSysExTest`, `PerformanceSurfacesTest`, `RibbonStripTest`, `WorkstationLayoutTest`, `DualKeybedTest`, `DisplayScaleTest`, `LaunchkeyProfileTest`, `FirmwareLibraryTest`, `MidiMapTest`, `MidiSettingsTest`, `OmxTest`, `ManagerListTest`).
  - `src/androidTest`: Android instrumentation suites (`WorkstationUiTest`, `UserDspAndNeuralInstrumentedTest`, `CoreTest`, `PerfTest`, `FrankenLuccaStressTest`, `AudioControlDeviceTest`, `LinkTest`, `MidiDevicesTest`, `PanelMidiTest`, `OmxScreenTest`, `ManagerTest`).
- `native/`: `librfmcore.so` (`native/CMakeLists.txt`), `libfm1core_frankenlucca.so` (adaptive ARM64 multi-core native build of FrankenLucca Unleashed when the sibling `Felucca Unleashed` source tree is present), `librfmlzfse.so`, `wasm3`, `UserDspWasm.{h,cpp}`, `RtNeuralInsert.{h,cpp}` (ARM64 NEON neural preamp), `rfm_v100_jni.cpp`, Oboe output (`RFMOboe`), Oboe audio input (`RFMOboeInput`), `RFMFileApi`, `MoveLink`, and `android/rfm_android.*` (AMidi).
- `docs/`: Documentation, release notes, device test logs, launcher assets, and `docs/images/fw_*.png` screenshots.

---

## Build, Run & Test

### Building (Windows PowerShell)

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat verifyVersions testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin releaseApk --no-daemon
```

The signed release APK is written to `build/release/FrankenLuccaStudio-<version>.apk` (using signing credentials from `~/.android-keys/remotefm1-release.properties` or `RFM_SIGNING_PROPS`). `./gradlew verifyVersions releaseApk` validates `versions.lock.json` and builds the signed APK directly.

### Running via ADB

```bash
adb -s <serial> install -r build/release/FrankenLuccaStudio-<version>.apk
adb -s <serial> shell am start -n org.frankenlucca.studio/com.quixotic7.remotefm1.MainActivity
```

Supported launch extras include `--es source fm1|tablet`, `--es mode pattern|core`, `--es core <id>`, `--ez sound true|false`, `--es output auto|speaker|headphones|bluetooth|usb`, `--es page diagnostics|bluetooth`, and (debug builds only) `--ez fake true`, `--ez fakeble true`, `--ez virtual true`.

### Verification Gates

```powershell
.\gradlew.bat verifyVersions testDebugUnitTest --no-daemon --console=plain
.\gradlew.bat connectedDebugAndroidTest
```

### Headless Emulator & Device Scripts (Linux / macOS)

- `scripts/emu_coretest.sh [AVD]` (or `DEVICE=1 SERIAL=<serial> OUT=build/tablet-coretest scripts/emu_coretest.sh`) runs `CoreTest` and `CoresTest`.
- `scripts/emu_linktest.sh [AVD]` runs `LinkTest`.
- `scripts/build_release.sh` builds and verifies the 16 KB ELF-aligned signed release APK and `.sha256`.

---

## Audio Output, MIDI Controllers & Hardware Link

### Audio Output & `RFMAudioCtl`
The Oboe audio engine always targets an explicit Android output device ID (`Automatic`, `Speaker`, `Headphones`, `Bluetooth`, or `USB` when **Settings › Sound through USB devices (experimental)** is enabled). Blocking Oboe open/close calls run on the dedicated `RFMAudioCtl` worker thread with bounded timeouts so the UI thread never stalls. Lock-free status telemetry feeds `VuHealthPill` and `Diagnostics › Core` at 15 Hz.

### MIDI Controllers, Pro Audio & Live Concert Mode
- **MIDI & audio › MIDI input & 8 Auto-Mapped Controllers:** Select `All`, `None`, or a specific USB/BLE MIDI device (remembered by name). Auto-detects 8 hardware profiles (`Novation Launchkey MK4`, `Novation Launchpad X`, `Arturia MiniLab 37`, `Arturia KeyLab Essential MK3 / KeyStep 37`, `Akai MPK`, `M-Audio Oxygen Pro`, `Nektar Impact`, `Generic CC`) or accepts a manual override. For **Novation Launchkey MK4 / Mini MK4**, **`Launchkey MK4 LEDs & OLED`** opens the dual **DAW port** (`9F 0C 7F` + `0xB6 0x73 / 0x47 / 0x45`) for **64 Virtual RGB Pads** (4 banks w/ Poly-AT FX & Skiff/Scene Matrix), **9 Faders** (`CC 5..13` + 9 Fader Button LEDs), **3 Relative Encoder Banks** (`PARAM 8 / MACROS / BROWSE`), **Touch-to-Peek (`Ch 15 0xBE`)**, hardware Preset/Engine browsing, and live `0x20`/`0x21` OLED readouts alongside **Diagnostics › Launchkey Live Trace**.
- **Expressive Performance & Low-Latency Audio (`Settings › MIDI & audio`):** Configure **`Velocity curve`** (`Soft`, `Linear`, `Hard` applied consistently across both touch keys and native C++ MIDI input), toggle **`MPE mode`**, adjust **`Pitch bend`** range (`±2`, `±7`, `±12`, `±24`, `±48`, default `±12` via MIDI RPN `0/0` + `G_ROUTE`), switch **`Audio driver`** (`Exclusive` low-latency vs `Shared` mixable), tune **`Buffer bursts`** (`2`–`6` Oboe bursts), and engage **`Live Concert Mode`** (CPU wake lock, sustained performance mode, `FLAG_KEEP_SCREEN_ON`, exclusive `AUDIOFOCUS_GAIN`, and tight ADPF thermal headroom) plus **`Microphone (Vocoder input)`** (`Device`, `Preset`, `Sensitivity` gain `0.5×..8.0×`, and live peak level).
- **MIDI Learn (`Knobs from MIDI › Learn`):** Outlines all learnable controls directly on the faceplate for 1-tap CC/Note binding stored in `midi-map.json`, with pickup feedback on `MASTER`, per-mapping encoder mode (`How it turns`), and `Use learned knobs` toggle.

### FM-1 Hardware Link (USB & BLE-MIDI)
For physical FM-1 hardware linking (`1209:0001` USB or BLE-MIDI `03B80E5A-...`), `native/rfmcore/android/rfm_android.cpp` drives AMidi input/output ports with automatic reconnect and Bluetooth pacing negotiated from `HELLO_R`. See [docs/A1-DEVICE-TEST.md](docs/A1-DEVICE-TEST.md) for device test notes.

---

## Documentation & Release Notes

- [Live `480×360` Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)
- [Open-Source Sustainability & 4 Funding Modes (`#support`)](https://cibernakaq.github.io/FrankenLucca/#support)
- [Online Manuals & Tutorials Hub (`#docs`)](https://cibernakaq.github.io/FrankenLucca/#docs)
- [Workstation User Manual (`docs/WORKSTATION-MANUAL.md`)](docs/WORKSTATION-MANUAL.md)
- [Release Notes `2.6.0` (`docs/RELEASE-NOTES-v2.6.0.md`)](docs/RELEASE-NOTES-v2.6.0.md)
- [Release Notes `2.5.0` (`docs/RELEASE-NOTES-v2.5.0.md`)](docs/RELEASE-NOTES-v2.5.0.md)
- [Release Notes `2.4.1` (`docs/RELEASE-NOTES-v2.4.1.md`)](docs/RELEASE-NOTES-v2.4.1.md)
- [Release Notes `2.1.0` (`docs/RELEASE-NOTES-v2.1.0.md`)](docs/RELEASE-NOTES-v2.1.0.md)
- [Release Notes `1.1.5` (`docs/RELEASE-NOTES-v1.1.5.md`)](docs/RELEASE-NOTES-v1.1.5.md)
- [Release Notes `1.1.4` (`docs/RELEASE-NOTES-v1.1.4.md`)](docs/RELEASE-NOTES-v1.1.4.md)
- [Release Notes `1.1.3` (`docs/RELEASE-NOTES-v1.1.3.md`)](docs/RELEASE-NOTES-v1.1.3.md)
- [Release Notes `1.1.2` (`docs/RELEASE-NOTES-v1.1.2.md`)](docs/RELEASE-NOTES-v1.1.2.md)
- [Release Notes `1.1.1` (`docs/RELEASE-NOTES-v1.1.1.md`)](docs/RELEASE-NOTES-v1.1.1.md)
- [Release Notes `1.1.0` (`docs/RELEASE-NOTES-v1.1.0.md`)](docs/RELEASE-NOTES-v1.1.0.md)
- [Release Notes `1.0.0` (`docs/RELEASE-NOTES-v1.0.0.md`)](docs/RELEASE-NOTES-v1.0.0.md)
- [Release Notes `0.9.0` (`docs/RELEASE-NOTES-0.9.0.md`)](docs/RELEASE-NOTES-0.9.0.md)
- [Release Notes `0.8.0` (`docs/RELEASE-NOTES-0.8.0.md`)](docs/RELEASE-NOTES-0.8.0.md)
- [Release Notes `0.7.0` (`docs/RELEASE-NOTES-0.7.0.md`)](docs/RELEASE-NOTES-0.7.0.md)
- [Release Notes `0.6.0` (`docs/RELEASE-NOTES-0.6.0.md`)](docs/RELEASE-NOTES-0.6.0.md)
- [Release Notes `0.5.0` (`docs/RELEASE-NOTES-0.5.0.md`)](docs/RELEASE-NOTES-0.5.0.md)
- [Hardware Link Test Guide (`docs/A1-DEVICE-TEST.md`)](docs/A1-DEVICE-TEST.md)

## Open-Source Sustainability & Thanks

FrankenLucca Studio keeps **100% of firmware, Android host, and DAW plugin code free and open source under `GPL-3.0-only`** (`SupportCommunity.kt` + [`site/#support`](https://cibernakaq.github.io/FrankenLucca/#support)), with zero paywalls and zero nag modals during playing:

1. **Direct Patronage:** Monthly or one-time backing via [GitHub Sponsors](https://github.com/sponsors/cibernakaq) (active verified channel).
2. **Community Feature Bounties:** Public roadmap goals in [GitHub Discussions](https://github.com/cibernakaq/FrankenLucca/discussions).
3. **Optional Studio Sound Packs:** Curated banks & packs while keeping 100% of core code `GPL-3.0-only`.
4. **Corporate / Hardware Sponsorship:** Bronze, Silver & Gold partner tiers (`Ko-fi` & `Polar.sh` remain gated in the UI until creator accounts are verified).

## Thanks & Licence

- **Brian White**, for the background skin concept (`PLAN.md`).
- Licensed under **GPL-3.0-only** ([LICENSE](LICENSE)), except the MIDI map/learn (`native/rfmcore/RFMMidiMap.{h,cpp}`, `app/.../midi/MidiMap.kt`, `MidiLearn.kt`) modules, which are **MPL-2.0** ([LICENSES/MPL-2.0.txt](LICENSES/MPL-2.0.txt)). Oboe and AndroidX/Compose are Apache-2.0; Apple `lzfse` (`native/lzfse`) is BSD-3-Clause; `wasm3` (`native/wasm3`) is MIT.
