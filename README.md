<p align="center">
  <img src="docs/assets/frankenlucca-studio-icon.svg" alt="FrankenLucca Studio icon" width="96" height="96" />
</p>

# FrankenLucca Studio

[![Version: 5.5.24](https://img.shields.io/badge/version-5.5.24-brightgreen.svg)](https://github.com/cibernakaq/FrankenLucca-Studio/releases/tag/v5.5.24)
[![Paired Core: FrankenLucca Unleashed v5.69](https://img.shields.io/badge/core-FrankenLucca%20Unleashed%20v5.69-blue.svg)](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.69)
[![License: GPL-3.0-only](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

**FrankenLucca Studio** (`5.5.24`, `versionCode = 95`) is an Android **tablet-first** Synthesizer Workstation host (R8 APK, `0` lint errors, `dev.detekt 2.0` baseline enforced, unified single-source Core `userdsp_wasm.cpp` + `third_party/wasm3`, modularized `protocol/` + `state/` boundary, `PROVENANCE_MANIFEST.json`) built on the heritage of [Quixotic7/RemoteFM1Android](https://github.com/Quixotic7/RemoteFM1Android) and directly embedding **[FrankenLucca Unleashed (`v5.69` — V1 Gold Final)](https://github.com/cibernakaq/FrankenLucca)** (`libfm1core_frankenlucca.so` native **`800×600` HD** UI w/ `187` pages / `159` `GR_*` incl. `GR_FLAV_LOCK`, `GR_FM6_DX7`, `GR_GEN_EDIT` + flagship `8 ENG | 4+4 | MIX` `HOME` + ARM64 NEON `fl_simd.h` + end-to-end `float32` Multi-Core engine + **`100%` original engines isolated in pure C11 `fl_orig/` (`72` Core files / `41,192` LOC `10.3%`, `65/65` standalone)** + **`Ola R7+R8` Core+Kotlin splits (`−15,753` LOC)** + **Top-12 CPU engines `1.71×` faster combined (`#65 PULSAR 2.02×`, `#52 VOX PRO 1.87×`, `#86 COLLIDE-NL 1.83×`, `#57 SEEDS 1.63×`, `#73 TEXTURA 1.62×`, `#87 SWARM-3D 1.25×`)** + **`TSan` multi-core + `2,404`-case parser fuzz CI** + **`#82 PLATE-2D` `do_fade` & `v539` `5/5 PASS`** + **`Ola R5` (`editor_crv.c` dispatch table, `SymbolicGrooveEngine.cpp` → `fl_orig`, `V548ParitySysEx.kt` → `protocol/`)** + **`#32 P5` / `#71 TZFM-LPG` / `#86 COLLIDE-NL` (`MAGNETIC SPRING` `18.2×` cleaner)** fixes + **`73` engines (`97` total)** + **Unified `GEN LAB PRO` (`40` generative engines w/ 6 category chips, `PRINT/LIVE/AUTO-S`, `FL-GEN-EDIT` universal editor sheet)** + **`TESSERA ARCHITECT & CORDS` (`15` exact styles `AUTUMN..WILD`, `4` meter modes, `SPEAC+ITPRA`, `SWAP`, `CMT 1..64B/UNDO`, `32` live RK4/$\varphi$ cords)** + **`17` Elektron conditions, Friberg–Sundström swing, Aksak meters, MIDI Clock/Note Out & `FL-PAT v2`** + **`SMAT 40` (`117` destinations `0..116`)** + **Seamless Sound Switching (`SSS`)** + **`UPOLS` NEON `IT_CONVL` w/ `USR1..USR4` `.wav` IRs** + **Global Voice `FLAVOUR` & `Per-Note Parameter Locks`** + **Live Modulation Rings + `Tap-to-Map` + Touch `MSEG`** + **`Studio Forge v2` (LiteRT `Adreno`/`Mali` GPU + `XNNPACK CPU`; Hexagon NPU deferred) w/ 1-tap GitHub downloads for official `P4`/`P5`/`P6`/`P7` `.tflite` packs** + **`FDN8` Ambisonics `FOA`/`HOA2`** + **`61` active insert FX (`62` slots incl. `IT_OFF`, `#60 IT_DISPR`, `#61 IT_DYNEQ`, ITU-R BS.1770-4 49-tap 4× FIR True-Peak limiter)** + **`3,473` ALL-CAPS EN factory presets** & **`420` Showcase rigs** + **`--profile seq-full` Master Sequencer Battery (`9/9`) & `SequencerMasterBatteryTest`**). External `.rfm1` firmware cartridges remain retired. See **[Tutorial 39a](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/39a_unified_gen_lab_pro_40_engines_guide.md)**, **[39b](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/39b_tessera_architect_full_song_composition_and_cords.md)**, **[39c](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/39c_universal_gen_editor_fl_code_grid_table.md)**, **[Tutorial 40](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/40_live_performance_quad_quick_jump_silicon_probe_and_lts_guide.md)**, **[Tutorial 41](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/41_provenance_fl_orig_kernels_and_protocol_architecture.md)**, **[Tutorial 42](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/42_core_protocol_dispatch_thin_host_and_native_provenance.md)** **[Tutorial 43](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/43_tier2c_full_engine_isolation_and_god_file_modularity.md)**, **[Tutorial 44](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/44_v1_gold_simd_top6_isolation_and_parser_fuzz_ci.md)** & **[Tutorial 45](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/45_v1_gold_final_userdsp_simd_top12_ola_r8_and_tsan_detekt_ci.md)**.

Its mission is simple: deliver a **Flagship Workstation on an Android Tablet + Budget 3+ Octave MIDI Controller**—turning a capable Android 10+ (`arm64-v8a`, recommended `8 GB+` RAM / octa-core `2.4 GHz+` w/ Snapdragon Adreno GPU or MediaTek Mali/Immortalis GPU / Android 13+ ADPF) tablet and an affordable USB or Bluetooth MIDI keyboard into a tactile, low-latency, 8-track multi-timbral synthesizer studio. It ships with the **641-preset Surge XT Factory Base Pack pre-embedded** for instant first-boot play, and unlocks all **`3,563` Surge XT presets + `1,097` `.wt` wavetables + `200` Scala tunings** via 1-tap Expansion Pack install or original Surge folder mounting.

FrankenLucca Studio uses an independent **`applicationId = "org.frankenlucca.studio"`** and standalone release packaging (**`FrankenLuccaStudio-5.5.24.apk`**), so it installs and updates cleanly **side-by-side** with upstream `Quixotic7/RemoteFM1Android` (`com.quixotic7.remotefm1`) without package collisions.

---

## Core Architecture & Workstation Capabilities

### 1. Pure Native ARM64 Multi-Core (`NATIVE MC`, `float32`) + ADPF `PerformanceHintManager`
- **Adaptive ARM64 Multi-Core (`libfm1core_frankenlucca.so`):** Embeds **FrankenLucca Unleashed `v5.69`** directly as native `arm64-v8a` machine code (standalone build with zero external `FM-1 CFW` dependency) with end-to-end `float32` audio (`fm1core_audio_f32`), zero-THD master bus linearity (`<= -0.5 dBTP`), **automatic Bluetooth A2DP/BLE speaker routing** (real device-ID tracking, `350 ms` settle, safe `Shared`/4-burst profile, re-tap force-reopen in **MIDI & audio**), adaptive POSIX/futex worker threads (`mc_workers`, `mc_cores`), Big/Prime cluster pinning (`mc_big_cores`, `mc_big_pinned`), **LiteRT 2.4.1 ML Drift GPU (`Adreno` on Snapdragon tablets, `Mali`/`Immortalis` on MediaTek tablets, `1–2 ms`) + `XNNPACK CPU` (`0–1 ms`) — hardware NPU execution is inactive by default** because proprietary vendor NPU runtimes (such as `com.qualcomm.qti:qnn-runtime`) are incompatible with `GPL-3.0-only` + **`STUDIO FORGE v2`** offline `P4`/`P5`/`P6`/`P7` SAF pack runner (`op 94 sub 54`, 1-tap GitHub downloads), and Android **ADPF `PerformanceHintManager`** (`APerformanceHint_createSession` / `APerformanceHint_reportActualWorkDuration` on Android 13+) for sustained low-latency polyphony, alongside 16 KB ELF page alignment, `fs1` storage hooks, **`800×600` (`4:3`) HD** `fb1` framebuffer (`AF_S=16`, `AF_M=21`, `AF_L=38` fonts, `187` pages / `159` `GR_*` incl. `GR_FLAV_LOCK`, `GR_FM6_DX7`, `GR_GEN_EDIT`, simultaneous `T1..T8` HOME console), `touch1` screen input, and `ain1` stereo audio input.
- **Dedicated `UserDspWasm` (`wasm3` v0.5.0) 3-ABI Sandbox:** `wasm3` v0.5.0 (`-O3 -ffast-math -fno-math-errno` + zero-alloc `env.*` ARM64 fast-math imports) auto-detects **Extended Felucca ABI (`fl_dsp_*`)**, **Heavy / Plugdata (`hvcc`)**, and **Official Faust (`faust -lang wasm`)** modules in **`DECK` › `DSP/AI`** with full parity across Core, DAW plugins, and Android, lock-free MIDI/MPE/Bend/CC routing (`ALL | ACTIVE | CH 1 | MPE`, configurable `MPE Bend ±2..±48 st`), **`1V / 2V / 4V / 8V / 16V`** Faust voice allocation, direct `UDSP1..8` **`LRN`/`CC`** mapping, **`UserDspSafScanner`** recursive `.wasm` + `.json` scanning (`MOUNT SAF` / `RESCAN SAF` + `/sdcard/Documents/FrankenLuccaWorkspace/data/dsp/`, legacy fallback supported), `3`-stage output safety + `8 ms` watchdog (`RESET TRAP`), and **`12` bundled Faust & PlugData `hvcc` `.wasm` instruments (`#63 USER DSP` presets `22..33`)** alongside `demo_sine.wasm`. External `.rfm1` cartridges remain retired.

### 2. Unified `WS`-Only Ergonomics, `DECK` Toggle, `Display Tone` & Hardware Themes
- **Unobstructed `800×600` (`4:3`) HD LCD + `Display Tone` (`VIVID_FULL` Default):** Clean bezel without a protective sticker overlay, paired with GPU-accelerated `ColorMatrix` tone calibration (`Vivid 100%` default: `100%` saturation/brightness/contrast for sharp readability; plus `Soft Studio`, `Night Dim`, `Warm Amber`, and manual Saturation/Brightness sliders in **Settings › Display**).
- **Hardware-Inspired Chassis Themes (`tokens.json` / `Theme.kt`):** **`Stellar Freak`** *(default: matte charcoal + signal orange/cyan)*, **`Leviathan Teal`** *(titanium-slate + luminous turquoise + amber)*, and **`Titanium MK2`** *(medium satin gray + deep slate wells + amber/silver)* join `Dark Slate`, `Warm Graphite`, `Nocturne Ash`, `Tangerine`, `Midnight`, `Mint`, `Lilac`, `Cream`, `Studio Gray`, and High Contrast palettes (`14` total, paired with `FREAK`, `LEVIA`, and `TITAN` firmware palettes).
- **Unified `WS`-Only Workstation Faceplate (`1.50×` Default Scale) + 1-Tap `DECK` Toggle:**
  - **`WS` (Sole Workstation View):** Full desktop-inspired faceplate with the centered `800×600` (`4:3`, **`1.50×` default scale** fitting cleanly inside the bay, configurable `1×..2×`) `touch1` LCD, **Live Performance Quad (`MASTER`, `BPM`, `CUTOFF`, `RESO` via `op 112 sub 15`)**, 8 under-LCD parameter knobs, quick-nav bar (`PRST`, `MST %`, `CMP`, `MOD`, `LAB`, `SCN`, `RST`), `< ENG | ENGINE | ENG >` switcher, `T1..T4` / `5-8` track buttons (**tapping disabled `T5..T8` auto-enables them cleanly**), `LATCH` / `TAP` / `MUTATE` (`⚙` configurator) / `UNDO`, full console buttons (`EDIT`, `ENV`, `LFO`, `FX`, `ARP`, `SEQ`, `SEL`, `SAVE`, `GLO`, `HOME`, `PLAY`, `REC`), 1-tap `HELP` (`[GLO + EDIT]`) and `PANIC` (`CC 123`), `OCT -/+`, left Pitch/Mod wheels (hardware-faithful non-return Mod Wheel that holds on release and resets strictly on `RST`, engine change, or preset change), horizontal `RibbonStrip`, and bottom performance surface.
  - **`DECK` Toggle Beside `HIDE KB` (With WS-Synced Themes & `DRAWERS ↗`):** Replaces the legacy `WS | CTRL` layout switcher with a dedicated 1-tap **`DECK`** pill directly beside `HIDE KB`, opening the **Geometry A Exact `4:3` Full-Bleed Center-LCD 6-Tab Studio Deck** synced dynamically to the active `WS` chassis theme (`Opción A` high-contrast silkscreen ink on light/metallic chassis + LED accents) and equipped with an always-visible **`DRAWERS ↗`** Floating Popup Modal launcher.
- **In-App Update Notifier & Clickable WS Status Pill (`⬆ v<ver>`):** Automatically checks GitHub Releases (`/releases/latest`) and `release/android.json` on startup, showing an immediate update prompt and keeping a compact clickable **`⬆ v<ver>`** pill in the `WS` status bar whenever dismissed for later.
- **6-Surface Switcher (`KEYS | 2ROW | PADS | SKIFF | XYZ`) & `HIDE KB` External-MIDI Toggle:** Switches the bottom performance bay in one tap between **`Compact Test`**, **`2-Row 8-Oct`**, **`4×4 RGB Pads`**, **`16-Step Skiff`**, and the **engine-aware capacitive `XYZ 3D`** pad (`Z:BAR` default right-side vertical slider + `AUTO/AREA/PRES/PNCH`, live `E1..E8` parameter labels via `ED_CRV op 62 act=2/3`, non-destructive `GRIDS`/`PLATE-2D`). Right beside **`DECK`**, **`HIDE KB` / `SHOW KB`** hides on-screen touch keys and Pitch/Mod wheels when an external controller is connected while keeping **curated & long-press customizable 10-slot OLED side rails** visible (`PAGE −/+`, `PRST −/+`, `FAV ★` | `XYZ 3D`, `MUTE`, `CLICK`, `CMP A/B`, `VOC` popover; `17` actions persisted in `SharedPreferences`), plus unified **`OCT -/+`**.
- **`8` Disableable Tracks (`T1..T4` / `5-8` Tap Auto-Enable) & `PRST`:** Supports all `8` core tracks (`T1..T4` ON, `T5..T8` OFF by default for `0%` idle cost; **tapping `T5..T8` auto-enables the track** and long-press toggles ON/OFF via `ED_CRV op 87 ns=4 sub=1`), prominent **`PRST`** browser trigger, and **`PRST -/+`** strict in-engine stepping (`op 112 sub 7`).
- **Slimmed Transport & Prominent `PRST` Button:** Reduced oversized `PLAY`/`REC`/`PANIC` buttons and removed redundant `MASTER`/`SELECT` micro-buttons to give **`PRST`** fast dedicated access alongside cleanly separated `MST %` and `RST`.
- **Ergonomic Surface Proportions & Expanded `PADS` / `SKIFF` Height (`Always show touch strip`):** Slimmed keybed and left-side Pitch Bend / Modulation wheels keep the bottom bay within the `<= 40%` viewport height budget. In **`PADS`** (`4×4 RGB Pads`) and **`SKIFF`** (`16-Step Skiff`) modes, the horizontal `RibbonStrip` hides automatically by default so pads and step buttons expand vertically into the reclaimed space while keeping the left Pitch/Mod wheels active; toggle **Settings › Keys › `Always show touch strip`** on if you want the ribbon strip (`PITCH`, `MOD`, `MORPH`, `SPICE / DICE`) visible above `PADS` and `SKIFF`.

### 3. `PARAM 8` Rings, `STUDIO DECK` (6 Signal-Flow Tabs), `MutateConfigPopover`, `LINEAR MIDI` & `RST`
- **Illuminated `PARAM 8` Knobs, Live Modulation Rings, Active `SMAT 40` Micro-Badges & `JOIN` Catch Arrows (`ED_CRV op 112 / 113 / 118`):** `KN1..KN4` (Row 1) and `K5..K8` (Row 2 via `ED_CRV op 112`) display real-time parameter labels inside bold `KnobLabelBadge` pills with LED halos, **outer cyan modulation arcs**, **clickable source micro-badges (`L1`, `E2`, etc.)** that jump straight to that slot in `ModMatrixOverlay`, and **amber `▲` / `▼` `JOIN` directional catch arrows** when soft-takeover `JOIN` mode is active.
- **`STUDIO DECK` (`LAB` — Evolution of `Sound Lab` into 6 Signal-Flow Tabs):** Full-featured sound-design cockpit with a live header **`DeckMiniScope`** waveform/spectrum monitor, **`T1..T8`** switcher, preset **`◀` / `▶`** steppers, **`MANUAL`**, **`Q1..Q4` Quick Recall**, and a collapsible **`KEYS`** audition mini-keyboard across **6 signal-flow tabs**:
  1. **`1 · SRC / OSC`:** Adaptive engine-aware deep decks for **`#52 VOX PRO v2`** (`AUTO-SATB`, 5 registers, 7 consonant VOTs, 7 diphthongs, onset/release melismas), **`#55 HYPER8 v2`** (`96` waves, `7` mod modes, `ADAA2` FB, `32` morphable algorithms), **`#57 SEEDS`**, **`#61 VITALIS`** (`Wave Lines`, `Harmonics`, `Audio → WT`, `Dual-Warp`), **`#53 SURGE XT v2`** (`Dual-Scene`), **`#56 VA PRO TRI-VCO` / `JN-80`**, plus universal **`PARAM 8` (`KN1..KN8`)** sliders.
  2. **`2 · FLT / EQ`:** `HYPER8 v2` Dual Voice Filter (`FLT1` 12 modes + `FLT2` ZDF `24 dB` Ladder w/ `ADAA2` drive in `SERIES`/`PAR`/`FLT1`/`SPLIT`) + `16`-band **`DRAW FLT`** drawable EQ.
  3. **`3 · ENV`:** Interactive `DAHDSR` canvas covering `AMP ENV`, `MOD ENV`, `MSEG`, and all `13` `HYPER8 v2` envelopes (`H8 OP1..8` + `H8 GRP1..5`).
  4. **`4 · MOD / LFO + XYZ`:** Spacious `3D XYZ Morph Pad` (`9` targets), `LFO Chaos` (`Lorenz`, `Rossler`, `Fig-8`, `Spiral`) + `16`-node `PATH 2D` canvas, `HYPER8 v2` `3`-LFO + programmable `8`-step **`STEP8`** Step-LFO bars, and `SMAT 40` quick summary.
  5. **`5 · FX / BUS`:** Global **`PRESET FX`** mode switch (**`AUTHENTIC`** default / **`FULL`** / **`DRY`**, `ED_CRV op 88`), track/global sends, **`MB-SPLT`** + **`CONVL`** + **`NN-TUBE` / `NN-TAPE`**, and the **`8`-track + `16`-ch `GM Bus`** mixing console (`SER`/`PAR`/`SPLIT`).
  6. **`6 · MUTATE / SEQ / MIDI`:** Inline **Smart `MUTATE`**, **`ARP -> STEP ×1..×8 / FILL`** (`OVERWRITE`/`APPEND` + Undo into `1024`-step `SEQ`), **`LINEAR MIDI TRACK PLAYER`** (unlimited SMF Type 0/1 import via SAF, Seek, `PLAY/PAUSE/STOP`, `LOOP A-B`, 16-source router `T1..T8`/`GM BUS`/`OFF` + Mute/Solo/Transpose, and **`EXTRACT A–B -> STEP`**), **`SCENES`**, **`DSP/AI`** (`wasm3` + **`STUDIO FORGE (AI · GPU/NPU)`** on **Adreno/Mali GPU + XNNPACK CPU; NPU inactive under `GPL-3.0`** w/ `P4` 16D MOSAIC embedder, `P5` Micro-Rectified-Flow one-shots, `P6` sequential acoustic+vocoder EN/ES singing starter [DiffSinger-swappable] + 1-tap **`PROBE SILICON`** `INT8`/`FP32` check + `#84 RAVE-AI`), **`AUDIO→MIDI`**, and **`AI SEQ`**.
- **Configurable Smart `MUTATE` (`MutateConfigPopover` — `ED_CRV op 91`):** Tap `MUTATE` for instant variation or long-press / tap the `⚙` badge to configure **`8` target groups** (`OSC`, `FLT`, `ENV`, `MOD`, `FX`, `ARP`, `DEEP`, `SPACE`), **`5..100%` Intensity**, guardrails (**`KEEP PLAYABLE`**, **`LOCK PITCH`**, **`LOCK FX`**), **`4`-step `UNDO`**, **`A/B` Compare**, and **`REVERT`**.
- **`MACROS 1–8` (`CC 56..63`) & Latching `M1..M8` Buttons:** Toggles the 8 under-LCD knobs cleanly to `TIMB`, `ENV`, `FILT`, `CHAR`, `MOTN`, `SPAC`, `DRIV`, and `PTCH` with bipolar LED rings and latching `M1..M8` switches.
- **Hardware Compare A/B (`CMP` — `ED_CRV op 114`) & 1-Tap `RST` Reset (`ED_CRV op 116`):**
  - Tap **`CMP`** to capture Snapshot A or toggle `A <-> B` (`CMP A` / `CMP B`); long-press to capture a fresh Snapshot A.
  - Tap **`RST`** to reset the active UI page parameters (`Reset Page`, restoring full pre-mutation baseline after `MUTATE`); long-press **`RST`** to open the **`RESET (TRACK T1..T8)`** dialog for **`Reset Page`**, **`Reset Group`**, or **`Reset Track Sound`**.
- **Visual `SMAT 40` Mod Matrix Grid (`MOD` — `ED_CRV op 115`):** Interactive 40-slot per-track modulation matrix editor covering **`60` sources**, **`117` destinations** (`0..116`, incl. `WSCAN`, `TUBE`, `FEM`, `XMORPH`, `SPATAZ`), **`5` curves** (`LIN`, `EXP`, `LOG`, `S-CRV`, `STEP`), **`4` polarities** (`BI`, `UNI`, `ABS`, `GATE`), `-100..+100` bipolar depth, per-slot `BYPASS`/`CLR`, `ALL 40` / `ACTIVE ONLY` filtering, and direct `T1..T8` switching.

### 4. `4×4 RGB Pads` Pro (Enlarged Spacing, 6 Modes + 3 LED Styles) & `16-Step Skiff`
- **`4×4 RGB Pads` (`HostKeybedMode.PERF_PADS_4X4`):** Velocity-sensitive (`56..127`) multi-touch RGB matrix with **enlarged, comfortable pad spacing**, **6 performance modes**, and **3 RGB LED styles** (`LED:RNB` Rainbow, `LED:FAM` Family, `LED:PLS` Beat Pulse):
  1. **`SCALE` (`Scale & Chords`):** Diatonic triads (`I..VIII`) on the top two rows and single scale notes on the bottom two rows across 8 scales, root `C..B`, and octaves `1..5`.
  2. **`DRUM` (`GM Drums`):** 16 GM drum pads (MIDI notes `36..51`, `KICK..RIDE`) with `ACT` / `CH 10` routing, **Hi-Hat Choke Group** (`42` CHH / `44` PHH / `46` OHH), and beat-synced **Note Repeat** (`RPT OFF`, `RPT 1/8`, `RPT 1/16`, `RPT 1/32`).
  3. **`SMPL` (`Samples & SFZ`):** Top 8 pads trigger or save sample slots (`SMPL 1..8`, `CC 80..87` with `SAVE` arming); bottom 8 pads play `.sfz` sampler instruments across 4 banks (`BANK 1..4`, MIDI notes `36..99`).
  4. **`FX` (`Punch-In FX`):** 16 instant performance FX pads (`RPT 1/8`, `RPT 1/16`, `RPT 1/32`, `REV+`, `LPF SWP`, `HPF SWP`, `TAPE STP`, `FREEZE`, `OCT UP`, `OCT DN`, `FLANGE`, `PHASER`, `RPT THR`, `ECH THR`, `VIBRATO`, `DIVE`) via `ED_CRV op 117`, with momentary (`MOM`) or `LATCH` mode and `CLR FX`.
  5. **`ARP` (`Arp Snaps & Favs`):** 8 Arp Snapshots (`CC 90`, `0..7` recall / `64..71` save) + 8 Waypoints Favs (`ED_CRV op 108` + `CC 80..87`).
  6. **`WP` (`Waypoints Favs`):** 8 Waypoints Favs, 4 Corner capture/morph triggers (`CRN A..D`), and 4 Orbit LFO modes (`ORB OFF`, `CIRCLE`, `FIG 8`, `WANDER`).
- **`16-Step Skiff` (`HostKeybedMode.STEP_STRIP_16`):** 16 illuminated sequencer step pads across **`64` pages (`PG 1..64`, `1024` steps total)**, live playhead LED sync, and selectable `STEP` / `TOUCH` (`rfm1_touch`) / `MIDI` dispatch.

### 5. `T1..T4` Ch1 Active-Track Follower, Conservative Class-Compliant MIDI & Universal MIDI Learn
- **`T1..T4` Active-Track Ch1 Follower (`ROUTE_FOLW`):** Selecting `T1..T4` immediately updates both the firmware active part and `AppMidi.activeTrack`, remapping incoming Channel 1 controller notes, Pitch Bend, Mod Wheel, Sustain, Macros, and on-screen surfaces (reflecting external PB, Mod, notes, and octaves back onto the UI wheels/keybed) while keeping Channels `2..16` (including `Ch 10` GM pads) intact.
- **8 Plug & Play Controller Profiles (`MidiControllerRegistry`) + Conservative Launchkey MK4 Mode:** Auto-detects connected USB/BLE MIDI controllers with conservative Class-Compliant routing (preventing SysEx conflicts on **Novation Launchkey MK4** `25/37/49/61/Mini MK4`), plus **Arturia MiniLab 3 / KeyLab Essential MK3 / KeyStep 37**, **Akai MPK**, **M-Audio Oxygen Pro**, **Nektar Impact**, **Novation Launchpad X**, and **Generic Class-Compliant MIDI** alongside **Universal MIDI Learn** across all standard Studio controls.

### 6. `73` Consolidated Synthesis Engines (`3,473` Calibrated Presets, `420` Showcase Rigs) & 3-Tier Stress Benchmark
- **`73` Flagship-First Engines (`97` total) in `8` Families (`FRANKENLUCCA_ENGINES`):** Includes **`#54 LYRIC-VOX`** (`HNM-6F`), **`#88 MODULAR-X`**, **`#89 PIANO-PM`**, **`#90 ADDITIVE-64`**, **`#91 WASSERSTEIN`**, **`#92 PHISEM`**, **`#93 ITER-MOD`**, **`#94 QUANTUM`**, **`#95 PORT-HAM`**, **true 2D morphogenetic `#96 MORPHO-RD`**, **`#51 PHYS 2`**, **`#82 PLATE-2D`**, **`#85 TAPE-TRON`**, **`#86 COLLIDE-NL`**, **`#87 SWARM-3D`**, **`#52 VOX PRO v2` `KHOOMEI`**, **`#55 HYPER8 v2`**, **`#62 FAUNA v2`**, and **`#10 DRUM` `AFROPR`** — **`3,473` ALL-CAPS EN factory presets + `420` Showcase rigs + `641` Surge Base**.
- **Audio-to-MIDI (`pYIN` + Embedded Spotify `Basic Pitch`) & `UserDspWasm` (`wasm3` v0.5.0) 3-ABI:** **`STUDIO DECK` › `AUDIO→MIDI`** embeds `basic_pitch.tflite` (`204,448` B, Apache-2.0) via LiteRT `CompiledModel` + C++ `pYIN` HMM tracker; **`DSP/AI`** runs lock-free `.wasm` MIDI/MPE/Clock + `setPolyVoices(1..16)` + `UDSP1..8` MIDI Learn.
- **Turbo `800×600` Browser Wasm Workstation (`/demo/`):** Audition the paired `v5.67` core cleanly in any desktop or mobile browser at **[`https://cibernakaq.github.io/FrankenLucca/demo/`](https://cibernakaq.github.io/FrankenLucca/demo/)** (`128 MiB` heap, live Mic-In, drag-and-drop `.mid`/`.sf2`/`.wav`/`.wt`, `KEYS | 2ROW | PADS | SKIFF`, `KN1..K8`, and 3 hardware themes).
- **Dedicated 3-Tier Tablet Stress Benchmark (`StressBenchmarkScreen`):** Runs **`Quick`**, **`Detailed`**, and **`Maximum`** 32-voice stress tiers directly inside Core C `ul_stress_bench` (`rfm1_stress_bench_run`), displaying live voice throughput, block p50/p99 latency charts, xruns, and safe headroom verdicts.

### 7. MIDI Files (`.mid`) Import & Export Studio (`16`-Ch GM Bus + `T1..T4`, `ED_CRV op 125`)
- **Two Entry Points + `ACTION_VIEW` `.mid`/`.midi` Launch:** Open **Controls › MIDI Files (.mid)** or **MIDI & audio › MIDI Files (.mid)**, or tap any `.mid` / `.midi` file in an Android file manager to jump straight into the planner.
- **1-, 4-, and 5–16 Track Mapping (`Hybrid 4 Synth + 12 GM Bus`):** Keeps the **4 live synthesis tracks (`T1..T4`)** intact while routing remaining channels (`up to 16`) to **`ul_gm_bus`** (`32`-voice polyphonic SoundFont PCM backing supporting `/data/soundfonts/gm_default.sf2` + Data Pack 2 `.sf2` + algorithmic fallback), alongside **`Quick 1-Tap Import`**, **`Smart 4-Track`**, **`Multi-Map`**, **`Merge Roles`**, and **`Long Song (>512)`**, per-channel **`T1 | T2 | T3 | T4 | GM | Off`** chips, `Bus ON/OFF`, `Mute GM`, `Backing Vol`, and **`Assign GM → Synth Engines`**.
- **Pattern & `SONG Chain` `.mid` Export:** Transfers Patterns or full `SONG Chain`s from the firmware over **`ED_CRV op 125`** in **`Type 1 (4 Tracks + Tempo)`** or **`Type 0 (Single Track)`**, with **`Save .mid File…`** (SAF `CreateDocument`), **`Share .mid…`** (`FileProvider`), and **`Save to Firmware /data/midi/`**.

---

## Visual Tour (Live Android Tablet, Pure Native DAW GUI & Paired Firmware Views)

| Workstation View (`WS`, `1.50×` Default + `800×600` HD) | Geometry A `4:3` Center-LCD Studio Deck (`DECK`) | `4×4 RGB Pads` Pro (`SCALE` / `DRUM` / `SMPL` / `FX`) |
| :---: | :---: | :---: |
| ![Workstation home view on tablet](docs/images/tablet_ws_home.png) | ![Geometry A 4:3 Center-LCD Studio Deck on tablet](docs/images/tablet_studio_deck.png) | ![4x4 RGB Pads Pro view on tablet](docs/images/tablet_pads_4x4.png) |

| Geometry A Filter & Draw EQ (`2·FLT`) | `VITALIS` Floating Popup Drawer | `#82 PLATE-2D` (`WOODBX` Cajon / `RATTLE` Quijada) | `#10 DRUM` `AFROPR` Afro-Peruvian Kit |
| :---: | :---: | :---: | :---: |
| ![Sound Lab panel on tablet](docs/images/tablet_sound_lab.png) | ![Vitalis wavetable editor on tablet](docs/images/tablet_vitalis_wt.png) | ![PLATE-2D engine](docs/images/fw_plate2d.png) | ![DRUM AFROPR kit](docs/images/fw_drum_afropr.png) |

| Home & 8-Track Console | `#56 VA PRO` Tri-VCO (`EDIT 1`) | `#56 VA PRO+` (`PG 1..4` WDF & Tri-VCO) | `#58 FRODHES` Electric Piano | `#59 BS-MONO` Bass & Acid |
| :---: | :---: | :---: | :---: | :---: |
| ![Home screen](docs/images/fw_home.png) | ![VA PRO Tri-VCO](docs/images/fw_vapro.png) | ![VA PRO+ Pro View](docs/images/vapro_pro_480.png) | ![Frodhes engine](docs/images/fw_frodhes.png) | ![BS-Mono engine](docs/images/fw_bsmono.png) |

| `#60 GRIMM` Dark Ambient | `#64 NOISE PRO` Procedural Noise | `#62 FAUNA` Bio-Acoustic | `#61 VITALIS` Spectral WT |
| :---: | :---: | :---: | :---: |
| ![Grimm engine](docs/images/fw_grimm.png) | ![Noise Pro engine](docs/images/fw_noisepro.png) | ![Fauna engine](docs/images/fw_fauna.png) | ![Vitalis engine](docs/images/fw_vitalis.png) |

See [docs/WORKSTATION-MANUAL.md](docs/WORKSTATION-MANUAL.md) for the complete control-by-control guide, [docs/RELEASE-NOTES-v5.5.22.md](docs/RELEASE-NOTES-v5.5.22.md) for the `5.5.21` release notes, **[Tutorial 11 — Ordered Installation Guide](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)**, **[Tutorials 33a–33c (`800×600` LCD Pages & `SMAT 40`, `NPU Studio Forge`, Spatial `FOA`/`VBAP`)](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/33a_core_800x600_lcd_pages_and_smat_bridges.md)**, **[Tutorials 34a–34d (`HOME` 8-Control, `WaveScan`, `ADDITIVE-512` & `HOA2`)](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/34a_home_8control_surface_and_scopes.md)**, **[Tutorials 35a–35c (`SSS`, `UPOLS` IRs, `FLAVOUR`, `Mod Rings` & Touch `MSEG`)](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/35a_seamless_sound_switching_and_convolution_ir.md)**, **[Tutorial 41 (Provenance, `fl_orig/` Kernels & `protocol/` Boundary)](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/41_provenance_fl_orig_kernels_and_protocol_architecture.md)**, **[Tutorial 42 (Core Protocol Dispatch Table, Thin-Host Boundary & Native Provenance)](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/42_core_protocol_dispatch_thin_host_and_native_provenance.md)**, the **[Turbo `800×600` Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)**, and the **[Online Manuals & Tutorials Hub (`#docs`)](https://cibernakaq.github.io/FrankenLucca/#docs)** for full synthesis tutorials and Cookbook recipes.

---

## Install (Sideload)

FrankenLucca Studio for Android is distributed via GitHub Releases (see **[Tutorial 11](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)** for the full ordered setup including Data Packs 1 & 2):

1. On your Android 10+ (`arm64-v8a`) tablet or phone, download **`FrankenLuccaStudio-5.5.22.apk`** from [**cibernakaq/FrankenLucca-Studio Releases**](https://github.com/cibernakaq/FrankenLucca-Studio/releases).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-5.5.22.apk`** and tap **Install** — the `v5.67` native `arm64-v8a` engine boots out of the box with no separate `.rfm1` firmware import needed.

> [!IMPORTANT]
> **Side-by-Side Coexistence with Upstream `Quixotic7/RemoteFM1Android`:**
> FrankenLucca Studio uses **`applicationId = "org.frankenlucca.studio"`**, so it installs **side-by-side** with upstream `Quixotic7/RemoteFM1Android` (`com.quixotic7.remotefm1`) without overwriting upstream data. Releases signed with this fork's release key (`CN=cibernakaq`) update seamlessly over one another.

Verify download integrity and release signature (optional):

    # macOS / Linux: shasum -a 256 FrankenLuccaStudio-5.5.22.apk
    # Windows: certutil -hashfile FrankenLuccaStudio-5.5.22.apk SHA256
    apksigner verify --print-certs FrankenLuccaStudio-5.5.22.apk

Expected fork release certificate digest:
`Signer #1 certificate SHA-256 digest: 60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

---

## Storage & Virtual Carts

FrankenLucca Studio maps unified workspace storage to **`/sdcard/Documents/FrankenLuccaWorkspace/data/`** (with non-destructive legacy read fallback for `States/` and `RemoteFM1/`), so external patches, wavetables, microtunings, MIDI songs, custom phrases, and multi-samples sync cleanly:

- **Presets (`presets/*.u1p`):** Surge XT banks (`SX_*.u1p`) and user patches (`ULP1`).
- **Wavetables (`wavetables/*.wt`):** Surge XT `"vawt"` multi-frame wavetables for `#49 DWAVE`.
- **Tunings (`tunings/*.scl`, `*.kbm`):** Scala microtuning scales and keyboard maps.
- **SoundFonts (`soundfonts/*.sf2`):** 19 `CC0 1.0` SoundFont 2.04 instruments (`felucca_unleashed-soundfont_pack.zip` Data Pack 2) for **`#12 SAMPLE` (`SAMPLE PRO`)** auto-load and `SAVE > FILES > SAMP`.
- **Samples (`samples/*.wav`, `*.sfz`):** User WAV samples and SFZ multi-sample instruments for `#12 SAMPLE`, `#50 GRNSM`, and the `4×4 RGB Pads` `SMPL` mode.
- **Custom Phrases (`phrases/*.fpt`):** User-saved `USR` pattern phrases persisted across reboots.
- **MIDI Files (`midi/*.mid`, `*.midi`):** Standard MIDI Files (up to `256` songs, A–Z sorted, live rescan) for `MIDI LIB`, `MIDI MIX`, `MIDI>SEQ`, and Studio import/export.
- **Projects, Patterns, Songs, Text, P600:** `projects/*.f11`, `patterns/*.fpt`, `songs/*.fsg`, `text/*.txt`, and `p600/*.syx`.

---

## Repository Layout

- `app/`: Android application (Kotlin + Jetpack Compose; `applicationId = "org.frankenlucca.studio"`, `namespace = "com.quixotic7.remotefm1"`, minSdk 29, targetSdk 36, `arm64-v8a`).
  - `RfmEngine.kt`, `RfmLink.kt`, `FakeUnit.kt`, `RfmMidi.kt`, `Fm1Candidate.kt`, `LinkModels.kt`, `BleScanner.kt`, `AppModel.kt`, `AppMidi.kt`, `PlaybackService.kt`, `AudioOutput.kt`, `AudioControl.kt`.
  - `ai/`: `HexagonAiCompanion.kt` (Hexagon HTP / MediaTek NeuroPilot APU probe + local quantized int8 Markov/LSTM accompaniment companion).
  - `forge/`: `ForgeModelManifest.kt`, `ForgeModelPackImporter.kt`, `ForgeDeviceGuard.kt`, `NpuForgeRunner.kt`, `ForgeWavExporter.kt`, `ForgeOfficialPackDownloader.kt` (**`NPU Studio Forge v2`** offline `P4` 16D MOSAIC embedder / `P5` Micro-Rectified-Flow one-shots / `P6` sequential acoustic+vocoder EN/ES singing starter [DiffSinger-swappable], 1-tap `PROBE SILICON` `NPU`/`GPU`/`CPU` check & `op 94 sub 54` WAV auto-loader).
  - `dsp/`: `UserDspNative.kt` (Felucca User DSP `.wasm` ABI validator, built-in `demo_sine.wasm`, and JNI bridge).
  - `firmware/`: `Cores.kt`, `FirmwareCenter.kt`, `FirmwareLibrary.kt`, `FirmwareStore.kt`, `TabletStressBenchmark.kt`.
  - `midi/`: `MidiControllerProfiles.kt`, `LaunchkeyProfile.kt`, `LaunchkeyDawFeedback.kt`, `MidiParser.kt`, `MidiProjectMapper.kt`, `MidiFileBridge.kt`, `MidiMap.kt`, `MidiLearn.kt`, `ControllerInput.kt`, `MidiSettings.kt`.
  - `ui/faceplate/`: `protocol/` (`WorkstationSysEx.kt`, `WorkstationSysExReplies.kt`), `state/` (`WorkstationDeckModels.kt`, `WorkstationEngineCatalog.kt`), `Faceplate.kt`, `FaceplateLayout.kt`, `FaceplateState.kt`, `SoundLabPanel.kt`, `SoundLabV100Panels.kt`, `WorkstationControls.kt`, `ModMatrixOverlay.kt`, `PerformanceSurfaces.kt`, `DualKeybed.kt`, `PitchModWheels.kt`, `RibbonStrip.kt`, `Parts.kt`, `PanelFeed.kt`.
  - `ui/`: `MainScreen.kt`, `SheetPages.kt`, `SupportCommunity.kt`, `DiagnosticsScreen.kt`, `FantasyViews.kt`, `MidiSheet.kt`, `MidiFileSheet.kt`.
  - `src/test`: PC-first JVM unit test suites (`Wave2BV100Test`, `VersionGuardTest`, `MidiControllerProfilesTest`, `Pads4x4RgbModesTest`, `WorkstationTrackChannelTest`, `WorkstationTelemetryTest`, `ModMatrixTest`, `WorkstationSysExTest`, `PerformanceSurfacesTest`, `RibbonStripTest`, `WorkstationLayoutTest`, `DualKeybedTest`, `DisplayScaleTest`, `LaunchkeyProfileTest`, `FirmwareLibraryTest`, `MidiMapTest`, `MidiSettingsTest`, `OmxTest`, `ManagerListTest`).
  - `src/androidTest`: Android instrumentation suites (`WorkstationUiTest`, `UserDspAndNeuralInstrumentedTest`, `CoreTest`, `PerfTest`, `FrankenLuccaStressTest`, `AudioControlDeviceTest`, `LinkTest`, `MidiDevicesTest`, `PanelMidiTest`, `OmxScreenTest`, `ManagerTest`).
- `native/`: `librfmcore.so` (`native/CMakeLists.txt`, standalone with zero external `FM-1 CFW` dependency), `libfm1core_frankenlucca.so` (adaptive ARM64 multi-core native build of FrankenLucca Unleashed when the sibling `FrankenLucca` / `Felucca Unleashed` source tree is present), `librfmlzfse.so`, `wasm3`, `UserDspWasm.{h,cpp}`, `RtNeuralInsert.{h,cpp}` (ARM64 NEON neural preamp), `rfm_v100_jni.cpp`, Oboe output (`RFMOboe`), Oboe audio input (`RFMOboeInput`), `RFMFileApi`, `MoveLink`, and `android/rfm_android.*` (AMidi).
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
The Oboe audio engine always targets proper Android system routing (`Automatic`, `Speaker`, `Headphones`, `Bluetooth`, or `USB` inside **Settings › Audio Output** with automatic stream rebuild on USB attach/detach). Blocking Oboe open/close calls run on the dedicated `RFMAudioCtl` worker thread with bounded timeouts so the UI thread never stalls. Lock-free status telemetry feeds `VuHealthPill` and `Diagnostics › Core` at 15 Hz.

### MIDI Controllers, Pro Audio & Live Concert Mode
- **MIDI & audio › MIDI input & Conservative Class-Compliant Profiles:** Select `All`, `None`, or a specific USB/BLE MIDI device (remembered by name). Provides rock-solid Conservative Class-Compliant mappings for **Novation Launchkey MK4**, `Novation Launchpad X`, `Arturia MiniLab 37 / KeyLab Essential MK3 / KeyStep 37`, `Akai MPK`, `M-Audio Oxygen Pro`, `Nektar Impact`, and `Generic CC`.
- **Expressive Performance & Low-Latency Audio (`Settings › MIDI & audio`):** Configure **`Velocity curve`** (`Soft`, `Linear`, `Hard`), toggle **`MPE mode`**, adjust **`Pitch bend`** range (`±2..±48`), switch **`Audio driver`** (`Exclusive` vs `Shared`), tune **`Audio Buffer (Latency vs Stability)`** (`2`–`6` bursts with ms estimate), and engage **`Live Concert Mode`** plus **`Microphone (Vocoder input)`**.
- **Universal MIDI Learn (`Knobs from MIDI › Learn`):** Binds external CC/Note messages to any standard control on the faceplate stored in `midi-map.json`, with pickup feedback on `MASTER`, per-mapping encoder mode, and 1-tap `Reset Studio Settings` in Settings.

### FM-1 Hardware Link (USB & BLE-MIDI)
For physical FM-1 hardware linking (`1209:0001` USB or BLE-MIDI `03B80E5A-...`), `native/rfmcore/android/rfm_android.cpp` drives AMidi input/output ports with automatic reconnect and Bluetooth pacing negotiated from `HELLO_R`. See [docs/A1-DEVICE-TEST.md](docs/A1-DEVICE-TEST.md) for device test notes.

---

## Documentation & Release Notes

- [Live `800×600` Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)
- [Open-Source Sustainability & 4 Funding Modes (`#support`)](https://cibernakaq.github.io/FrankenLucca/#support)
- [Online Manuals & Tutorials Hub (`#docs`)](https://cibernakaq.github.io/FrankenLucca/#docs)
- [Workstation User Manual (`docs/WORKSTATION-MANUAL.md`)](docs/WORKSTATION-MANUAL.md)
- [Release Notes `5.4.9` (`docs/RELEASE-NOTES-v5.4.9.md`)](docs/RELEASE-NOTES-v5.4.9.md)
- [Release Notes `5.4.8` (`docs/RELEASE-NOTES-v5.4.8.md`)](docs/RELEASE-NOTES-v5.4.8.md)
- [Release Notes `5.4.7` (`docs/RELEASE-NOTES-v5.4.7.md`)](docs/RELEASE-NOTES-v5.4.7.md)
- [Release Notes `5.4.5` (`docs/RELEASE-NOTES-v5.4.5.md`)](docs/RELEASE-NOTES-v5.4.5.md)
- [Release Notes `5.4.4` (`docs/RELEASE-NOTES-v5.4.4.md`)](docs/RELEASE-NOTES-v5.4.4.md)
- [Release Notes `5.4.3` (`docs/RELEASE-NOTES-v5.4.3.md`)](docs/RELEASE-NOTES-v5.4.3.md)
- [Release Notes `5.3.9` (`docs/RELEASE-NOTES-v5.3.9.md`)](docs/RELEASE-NOTES-v5.3.9.md)
- [Release Notes `5.2.9` (`docs/RELEASE-NOTES-v5.2.9.md`)](docs/RELEASE-NOTES-v5.2.9.md)
- [Release Notes `5.2.8` (`docs/RELEASE-NOTES-v5.2.8.md`)](docs/RELEASE-NOTES-v5.2.8.md)
- [Release Notes `5.2.2` (`docs/RELEASE-NOTES-v5.2.2.md`)](docs/RELEASE-NOTES-v5.2.2.md)
- [Release Notes `5.2.1` (`docs/RELEASE-NOTES-v5.2.1.md`)](docs/RELEASE-NOTES-v5.2.1.md)
- [Release Notes `5.2.0` (`docs/RELEASE-NOTES-v5.2.0.md`)](docs/RELEASE-NOTES-v5.2.0.md)
- [Release Notes `5.1.1` (`docs/RELEASE-NOTES-v5.1.1.md`)](docs/RELEASE-NOTES-v5.1.1.md)
- [Release Notes `5.0.1` (`docs/RELEASE-NOTES-v5.0.1.md`)](docs/RELEASE-NOTES-v5.0.1.md)
- [Release Notes `5.0.0` (`docs/RELEASE-NOTES-v5.0.0.md`)](docs/RELEASE-NOTES-v5.0.0.md)
- [Release Notes `4.1.0` (`docs/RELEASE-NOTES-v4.1.0.md`)](docs/RELEASE-NOTES-v4.1.0.md)
- [Release Notes `4.0.0` (`docs/RELEASE-NOTES-v4.0.0.md`)](docs/RELEASE-NOTES-v4.0.0.md)
- [Release Notes `3.2.0` (`docs/RELEASE-NOTES-v3.2.0.md`)](docs/RELEASE-NOTES-v3.2.0.md)
- [Release Notes `3.0.0` (`docs/RELEASE-NOTES-v3.0.0.md`)](docs/RELEASE-NOTES-v3.0.0.md)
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
