# FrankenLucca Studio Workstation Manual (`2.6.0`)

**FrankenLucca Studio** (`2.6.0`) transforms an Android 10+ (`arm64-v8a`) tablet or phone and any budget 3+ octave USB or Bluetooth MIDI controller into a dedicated, multi-timbral 4-part synthesizer workstation embedding **FrankenLucca Unleashed (`v2.60`)** + **Universal Multi-Column Preset Browser (`ULP2`/`ULB2`, `21` categories, `.fxp`/`.wt` transcoder, embedded Surge Base + optional `3,563`-patch Full Expansion)** + **Novation Launchkey 49 MK4 Deep Bidirectional Bridge (64 Virtual Pads + 9 Faders + Relative Encoders + OLED)** + **Reimplemented Dual-Scene `#53 SURGE v2`** + **Google AI Edge `LiteRT 2.4.1` Qualcomm QNN Hexagon HTP** + **Multi-ABI Plugdata (`hvcc`) & Faust `.wasm` MIDI Host**.

This manual covers every faceplate control (including enlarged **`SEL -/+`** / **`VAL -/+`**, relocated **`2×3` utility deck**, active **OLED Left/Right Side Rails**, `PARAM 8` active `SMAT 40` micro-badges, and fixed proportional **`Cxx% Ryy%`** `VuHealthPill`), **`STEP-1`** knob lock, **Pro Audio & MIDI settings (`Live Concert Mode`, `Velocity curve`, `MPE mode`, `Pitch bend` ±2..±48, `Exclusive/Shared` Oboe, `Buffer bursts`, and `Microphone` Vocoder input)**, **`VOC MIC` / `AUD FILE` (`WAV/MP3/FLAC/OGG`)** Vocoder input, **`Sound Lab`** (7 tabs incl. Hexagon NPU **`Neural-INR`** 32-node WT streaming, **Multi-ABI Plugdata/Faust `.wasm` + `12` procedural examples** in `DSP/AI`, & **`MIXER`** console), **`MIDI Files (.mid)` Studio**, performance surfaces, all **`70` selectable synthesis engines** (`71` total incl. `#1 DIGITAL` — including `#68 MOSAIC`, `#69 ATTRACTOR`, `#70 SPECTRA`), Virtual Carts (`/data/vocoder/`, `/data/soundfonts/`, `/data/midi/`), and verified Android tablet hardware requirements. See also **[Tutorial 11 — Ordered Installation & Setup Guide](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)**, **[Tutorial 12 — Vocoder Complete Guide](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/12_vocoder_wav_mp3_mic_sidechain_guide.md)**, **[Tutorial 13 — Hexagon NPU AI & `Neural-INR`](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/13_hexagon_npu_neural_inr_ai_guide.md)**, **[Tutorial 14 — `#68 MOSAIC`, `#69 ATTRACTOR`, `#70 SPECTRA`](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/14_mosaic_attractor_spectra_engines_guide.md)**, **[Tutorial 15 — Plugdata (`hvcc`) & Faust `.wasm` MIDI Instruments](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/15_plugdata_hvcc_faust_wasm_guide.md)**, the **[Turbo `480×360` Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)**, and **[Online Manuals & Tutorials Hub (`#docs`)](https://cibernakaq.github.io/FrankenLucca/#docs)**.

---

## 1. Workstation Views (`WS | CTRL`) & Form Factors

FrankenLucca Studio adapts automatically to four form factors (`PAD_LANDSCAPE`, `PAD_PORTRAIT`, `PHONE_LANDSCAPE`, `PHONE_PORTRAIT`) and provides two interactive faceplate views toggled via the **`WS | CTRL`** pill (or a sideways background swipe):

- **`WS` (Workstation View):** The complete studio faceplate. Displays the centered `4:3` (`480×360`) LCD flanked by active **Left/Right OLED Side Rails** (`PAGE -/+`, `PRST -/+`, `STEP-1`, `VOC MIC`, `AUD FILE`, `FINE`, `HOLD`, `SNAP`), 4 dedicated navigation knobs (`MASTER`, `SELECT`, `PRESETS`, `ALGORITHM`), 8 under-LCD parameter/macro knobs, enlarged **`SEL -/+` / `VAL -/+`** steppers alongside the relocated **`2×3` utility deck (`MST %`, `CMP`, `MOD`, `RST`, `SCN`, `LAB`)**, `< ENG | ENGINE | ENG >` (`70` selectable engines), `T1..T4` track buttons, performance triggers (`LATCH`, `TAP`, `MUTATE`, `UNDO`), full console buttons, compact `OCT -/+`, left-side Pitch Bend & Modulation wheels, horizontal `RibbonStrip`, and the bottom performance bay with **`KEYS | 2ROW | PADS | SKIFF`** plus the **`HIDE KB` / `SHOW KB`** external-MIDI toggle beside `WS | CTRL`.
- **`CTRL` (Controls View):** A focused view with an enlarged `4:3` LCD, a swipeable 4-knob row (`MAIN` | `KN 1–4` | `MACROS`), and a swipeable bottom deck (`BUTTONS` | `KEYS`).

On tablet landscape (`PAD_LANDSCAPE`), the **`WS | CTRL`** pill and the always-visible **`HIDE KB`** toggle sit directly above the **`KEYS | 2ROW | PADS | SKIFF`** surface switcher in the right-hand bay so you can switch layout density, hide on-screen keys/wheels when an external MIDI keyboard is active, or change performance surfaces without leaving your playing position.

| Workstation View (`WS`) | `4×4 RGB Pads` Pro (`PADS`) | Controls View (`CTRL`) |
| :---: | :---: | :---: |
| ![Workstation view](images/tablet_ws_home.png) | ![4x4 RGB Pads Pro](images/tablet_pads_4x4.png) | ![Controls view](images/tablet_ctrl_view.png) |

| Universal Multi-Column Preset Browser (`2,722`–`5,644`) | `#53 SURGE v2` Dual-Scene (`Sound Lab › SURGE`) | Sound Lab (`MANUAL`, `Q1–Q4`, `VITALIS`, `DSP/AI`) |
| :---: | :---: | :---: |
| ![Preset Browser](images/tablet_preset_browser.png) | ![SURGE v2 Tab](images/tablet_surge_tab.png) | ![Sound Lab](images/tablet_sound_lab.png) |

---

## 2. Faceplate Controls Reference

### Top Status Row
- **Link / Mode Chip:** Displays the active host mode (`NATIVE MC` or `NATIVE <N>C` when running adaptive multi-core native ARM64 `float32`, or `FM-1 linked` / `FM-1 in use` over USB) with a live status dot.
- **Stereo VU & Proportional `Cxx% Ryy%` Health Pill (`VuHealthPill`):** Displays vertical `L|R` stereo output meters alongside two strictly proportional horizontal resource bars (**`CPU`** and process **`RAM`**) and crisp percentage readout (`C14% R08%`, never inflated past the bar edge), plus audio underrun alerts. Tap the pill to view a live readout of CPU load, RAM, underruns, and active knob touch mode.
- **Sheet Grabber:** Tap or swipe down on the centered handle to open the pull-down **Controls / Firmware / MIDI & audio / Settings** sheet.
- **Knob Precision Pill (`1×` / `FINE` / `SFINE` / `STEP-1`):** Tap to cycle rotary precision (`1×`, `FINE`, `SFINE`, **`STEP-1`**); long-press to toggle directly. **`STEP-1`** locks rotary drags on `SELECT` and `PRESETS` into crisp single-step increments (`1-by-1` page and preset browsing) alongside hold-to-repeat **`PAGE -/+`** and **`PRST -/+`** OLED rail buttons.
- **Firmware Wordmark:** Shows the active core name (e.g., `FRANKENLUCCA`). Tap to jump straight to the **Firmware** page.

### `4:3` (`480×360`) Interactive LCD (`touch1`)
- Renders the paired core's native `480×360` (`4:3`) RGB565 framebuffer with nearest-neighbor integer pixel snapping, clean unobstructed bezel edges (no protective film sticker overlay), and a `1.50×` default display scale (configurable across `1×`, `1.25×`, `1.50×`, `1.75×`, `2×` in **Settings › Display**).
- **Display Tone Calibration (`Soft Studio` Default) & Hardware-Inspired Chassis Themes:** GPU-accelerated `ColorMatrix` calibration reduces eye fatigue out of the box (**`Soft Studio`**: `78%` saturation, `86%` brightness, `95%` contrast), with instant presets (**`Soft Studio`**, **`Night Dim`** `68%/74%`, **`Vivid 100%`** `100%/100%`, **`Warm Amber`** `75%/85%`) plus manual **Saturation** (`40..100%`) and **Brightness** (`50..100%`) sliders in **Settings › Display**. Choose from **14 built-in chassis themes** in **Settings › Theme** (`tokens.json`), led by the three hardware-inspired studio themes:
  - **`Stellar Freak`** *(new default)*: Matte charcoal faceplate (`#17191D`) with signal orange pointers (`#FF7028`) and cyan LEDs (`#2CE6FF`), paired with firmware palette **`FREAK`**.
  - **`Leviathan Teal`**: Deep titanium-slate chassis (`#1A262B`) with luminous turquoise (`#24E8D8`) and amber (`#FFB636`) LEDs, paired with firmware palette **`LEVIA`**.
  - **`Titanium MK2`**: Medium satin gray chassis (`#828A96`) with deep slate wells (`#181C22`) and amber/silver accents (`#FF7224` / `#FFA82B`), paired with firmware palette **`TITAN`**.
  - Preserves all classic and low-glare themes (`Dark Slate`, `Warm Graphite`, `Nocturne Ash`, `Tangerine`, `Midnight`, `Mint`, `Lilac`, `Cream`, `Studio Gray`, `High Contrast Dark`, `High Contrast Light`).

| Home & Quad-Track Mixer | Twin Filter & ADAA | Master & Insert FX Rack | Hold FX Performance |
| :---: | :---: | :---: | :---: |
| ![Home screen](images/fw_home.png) | ![Edit filter view](images/fw_edit_filter.png) | ![FX view](images/fw_fx.png) | ![Hold FX view](images/fw_hold_fx.png) |

- Supports direct `touch1` (`rfm1_touch`) canvas interaction: tap tabs, drag sliders, scrub waveforms, draw `VITALIS` curves/harmonics directly on the LCD, and trigger controls across every engine view.

### 4 Navigation Knobs (`MASTER`, `SELECT`, `PRESETS`, `ALGORITHM`)
Positioned beside the LCD in `WS` view so core navigation remains available regardless of the under-LCD knob bank:
- **`MASTER`:** Global output level (`0..1023`). Also syncs cleanly with learned hardware pots (with soft-pickup indicator).
- **`SELECT`:** Navigates pages, lists, and parameter cursors.
- **`PRESETS`:** Browses presets, banks, engines, and values (`VAL`).
- **`ALGORITHM`:** Adjusts active engine mode, algorithm, or secondary macro parameter.

### Enlarged Stepper Bar, `2×3` Utility Deck & Active OLED Side Rails
- **Enlarged `SEL -/+` & `VAL -/+` (`QuickNav`):** Dedicated full-height, wide touch-target steppers positioned cleanly over the `MASTER`/`SELECT` bay for comfortable `1-by-1` page and preset navigation without knob overshoot.
- **`2×3` Utility Deck (`MST %`, `CMP`, `MOD`, `RST`, `LAB`):** Placed cleanly below `SEL`/`SAVE`/`GLO` alongside a compact **`OCT -/+`** pair:
  - **`MST %`:** Drag pill for `MASTER` level (`0..1023`).
  - **`CMP` (`ED_CRV op 114`):** Hardware Compare A/B toggle (long-press to capture fresh Snapshot A).
  - **`MOD` (`ED_CRV op 115`):** Opens the visual **`SMAT 40` Mod Matrix Grid** overlay.
- **Active OLED Left & Right Flank Rails (`leftBayRail` / `rightBayRail`):** Utilizes vertical screen flanks on `PAD_LANDSCAPE` for ergonomic thumb controls:
  - **Left Rail:** Hold-to-repeat **`PAGE -/+`**, **`STEP-1`** knob-lock toggle, **`VOC MIC`** (`VOC_EXT` live microphone input), and **`AUD FILE`** (opens Android SAF picker for **`WAV`/`MP3`/`FLAC`/`OGG`** loaded directly into `/data/vocoder/` for `VOC_FILE`).
  - **Right Rail:** Hold-to-repeat **`PRST -/+`**, **`FINE`**, **`HOLD`**, and **`SNAP`** (`Q1..Q4` / snapshot helper).
- **`RST` (`ED_CRV op 116`):**
  - **1-Tap `RST`:** Resets the active UI page's parameters (`Reset Page`).
  - **Long-Press `RST`:** Opens the **`RESET (TRACK T1..T4)`** modal with **`Reset Page`**, **`Reset Group`**, and **`Reset Track Sound`** options.
- **`LAB` (`ED_CRV op 106 / 118..124`):** Opens **`Sound Lab`** for **`VA PRO TRI-VCO`**, `MANUAL`, `Q1–Q4` Quick Recall, `JN-80 / VOICE`, `VITALIS` (`WT` + `Dual-Warp`), `SCENES` (`4×4` Matrix), `MOD/EQ` (`LFO Chaos` + `DRAW FLT`), `MB/NN` (`MB-SPLT` + `CONVL` + `NN-TUBE` / `NN-TAPE`), and `DSP/AI` (`#63 USER DSP` `.wasm` + `Hexagon NPU / LiteRT AI`).

### 8 Under-LCD Knobs (`WorkstationParamDeck`) & `PARAM 8 | MACROS 1–8`
Directly below the `4:3` display sit 8 simultaneous rotary knobs controlled by the **`PARAM 8 | MACROS 1–8`** bank pill:

- **`PARAM 8` Bank:**
  - **`KN1..KN4` (Knobs 1–4):** Drive Row 1 synthesis parameters (`PanelKnob.KN`).
  - **`K5..K8` (Knobs 5–8):** Drive Row 2 synthesis parameters (`WorkstationSysEx.knobRow2`, `ED_CRV op 112`).
  - **Live Telemetry, Modulation Arcs & `JOIN` Catch Badges (`ED_CRV op 113 & 118`):** The workstation continuously polls real-time 6-character parameter labels and `0..127` values into bold `KnobLabelBadge` pills with illuminated LED halos. When a parameter is modulated by an LFO or envelope, an **outer cyan modulation arc** animates around the knob collar in real time. When **`Takeover = JOIN`** is active and a physical or panel control has not yet matched the stored patch value, an **amber `▲` / `▼` `JOIN` directional catch arc and badge** shows which way to turn to pick up the parameter smoothly without jumps.
- **`MACROS 1–8` Bank (`CC 56..63`):**
  - Dedicated real-time performance macros: **`TIMB`** (`CC 56`), **`ENV`** (`CC 57`), **`FILT`** (`CC 58`), **`CHAR`** (`CC 59`), **`MOTN`** (`CC 60`), **`SPAC`** (`CC 61`), **`DRIV`** (`CC 62`), and **`PTCH`** (`CC 63`).
  - Each macro encoder features a bipolar 12-o'clock LED ring and a slim latching **`M1..M8`** toggle button directly beneath (toggles `0` ↔ `127`).

**Knob Touch Modes & Precision (**Settings › Knobs**):**
- **`Relative`:** Vertical drag turns incrementally from the touch point.
- **`Direct`:** Tracks angular dial rotation around the knob center (or fast vertical sweep).
- **Two-Finger Precision Modifier:** Touch a second finger anywhere on screen while turning a knob to temporarily engage **`FINE`** (from `1×`) or **`SFINE`** (from `FINE`/`SFINE`).

### Engine Switcher, Track Routing (`T1..T4`), Performance & Console Strips
- **`< ENG | ENGINE | ENG >` (`WorkstationEngineSwitcher`):** Step backward or forward across all **67 selectable synthesis engines**, or tap the center engine pill to open the 6-family **67-Engine Modal Picker**.
- **`T1`, `T2`, `T3`, `T4` (`WorkstationPartStrip`):** Selects the active track immediately (`WorkstationSysEx.partSelect` + `FaceplateUi.optimisticPartSelect`). When **Ch1 Active-Track Follower (`ROUTE_FOLW`)** is active, selecting `T1..T4` automatically routes incoming Channel 1 controller MIDI and on-screen playing surfaces to that track.
- **Performance Strip:**
  - **`LATCH`:** Toggles Arpeggiator Hold/Latch (with live LED indicator synced to firmware state).
  - **`TAP`:** Sends Tap Tempo pulses (`WorkstationSysEx.tapTempo()`).
  - **`MUTATE`:** Triggers pattern/sound mutation (`WorkstationSysEx.mutate()`).
  - **`UNDO`:** Reverts the last mutation (`WorkstationSysEx.undo()`).
- **Console Buttons & 1-Tap Utilities:**
  - Mode/page buttons: **`EDIT`**, **`ENV`**, **`LFO`**, **`FX`**, **`ARP`**, **`SEQ`**, **`SEL`**, **`SAVE`**, **`GLO`**, **`HOME`**.
  - Transport: **`PLAY`**, **`REC`**.
  - **`HELP`:** Sends the firmware `[GLO + EDIT]` chord in one tap to open the context-sensitive Help overlay.
  - **`PANIC`:** Releases all held screen touches and sends MIDI `CC 123` (All Notes Off) across all 16 MIDI channels.
  - **`OCT - / +`:** Shifts the hardware keyboard octave (`OctWell`).

### Slimmed Pitch/Mod Wheels & Adaptive `RibbonStrip`
- **Pitch Bend & Modulation Wheels (`PitchModWheels`):** Compact, ribbed touch wheels in the bottom-left bay. **`PB`** is spring-return 14-bit Pitch Bend (`-8192..+8191`, exact center `0x2000` with center-crossing haptic); **`MOD`** is a latched Modulation Wheel (`CC 1`, `0..127`). The Pitch/Mod wheels remain active and unobstructed on the left across all 4 bottom surfaces (`KEYS`, `2ROW`, `PADS`, `SKIFF`).
- **External MIDI `HIDE KB` / `SHOW KB` Toggle & Reclaimed Expanded Surface:** Beside **`WS | CTRL`**, the **`HIDE KB`** pill is always shown on screen and activates only when a connected, functional USB/BLE MIDI controller is recognized (`ControllerInput.hasFunctionalMidiInput`). Activating **`HIDE KB`** hides the on-screen touch keys and Pitch/Mod wheels, expands the upper `4:3` LCD screen, `8` rotary knobs, and console buttons into the reclaimed area, keeps the **`RibbonStrip` visible and taller** (`76–86 dp` on tablets, full width across the bottom), and automatically restores the on-screen keyboard and Pitch/Mod wheels if the external MIDI keyboard disconnects or closes.
- **Horizontal `RibbonStrip` (`WorkstationRibbonStrip`) & `Always show touch strip`:** Sits above `KEYS` and `2ROW` keybeds for expressive sliding (`PITCH`, `MOD`, `XYZ`, `SPICE / DICE`). When **`PADS`** (`4×4 RGB Pads`) or **`SKIFF`** (`16-Step Skiff`) is selected, the ribbon strip hides automatically by default so the pad/step grid expands vertically into the freed space; enable **Settings › Keys › `Always show touch strip`** to keep the ribbon visible above `PADS` and `SKIFF`. Tap the left mode pill to cycle four modes:
  1. **`PITCH`:** Spring-back bipolar 14-bit Pitch Bend (`-8192..+8191`, center deadzone `CTR 0`).
  2. **`MOD`:** Sticky Modulation ribbon (`CC 1`, `0..127`).
  3. **`XYZ`:** Dual-axis **X (`CC 74` Brightness)** + **Z (`CC 71` Resonance)** surface. Tap the right-hand readout pill in `XYZ` mode to toggle simultaneous **Channel Aftertouch** (`0xD0`) on the Z axis.
  4. **`SPICE`:** Sticky Spice intensity bar (**`CC 16`**, `0..127`) paired with a right-side **`DICE`** pill (tap to **Mutate**, long-press to **Undo**).

### Visual `SMAT 40` Mod Matrix Grid (`ModMatrixOverlay`)
Opened via **`MOD`** in the quick-nav bar (`ED_CRV op 115`):
- Displays all **`40` modulation slots** (`0..39`) for the selected track (`T1..T4`).
- Filter between **`ALL 40`** and **`ACTIVE ONLY`**, switch directly between **`T1..T4`**, **`REFRESH`** from the core, or **`CLEAR TRACK`**.
- Each slot lets you pick from **`60` modulation sources** (`OFF` through `FLAV`), **`111` modulation destinations** (filtered by `ALL`, `VOICE/ENV`, `ENGINE`, `FX/INS`, `M1-40`), **`5` curves** (`LIN`, `EXP`, `LOG`, `S-CRV`, `STEP`), **`4` polarities** (`BI`, `UNI`, `ABS`, `GATE`), a **`-100..+100`** depth slider (tap readout to zero), **`ON`/`BYP`** bypass toggle, and **`CLR`**.

---

## 3. Sound Lab (`ED_CRV op 118..124`)

Tap **`LAB`** in the quick-nav bar (or open **Controls › Sound Lab** in the sheet) to launch **`Sound Lab`**, a 6-tab tactile studio drawer for instant snapshots, Juno/voice shaping, `VITALIS` wavetable & dual-warp synthesis, 4×4 scene launching, chaotic 2D LFO paths & 16-band drawable EQ, multiband convolution & neural amp saturation, User DSP `.wasm` loading, and on-device AI accompaniment.

| `Sound Lab` — `MANUAL`, `Q1–Q4` & `JN-80` | `VITALIS WT` — `Wave Lines`, `Harmonics` & `Audio → WT` |
| :---: | :---: |
| ![Sound Lab JN-80 and Voice panel](images/tablet_sound_lab.png) | ![Vitalis Wavetable Editor in Sound Lab](images/tablet_vitalis_wt.png) |

### `MANUAL` Snapshot & `Q1..Q4` Quick Recall
- **`MANUAL`:** Syncs your current physical panel knob positions directly to the active track (`T1..T4`), ideal for turning a preset into a live "what you see is what you get" hardware patch.
- **`Q1..Q4` Quick Recall:** Four instant engine + preset memory slots with active status dots. Tap **`Q1..Q4`** to recall immediately; long-press a slot (or toggle **`SAVE` / `SAVE ON`**) to store the active track's sound.

### Tab 1 — `JN-80` (`VA PRO TRI-VCO`, `VOICE & TAKEOVER` & `JN-80 ANALOG PANEL`)
- **`VA PRO TRI-VCO` (`ED_CRV op 106 sub 4/5`):** Auto-expands at the top of the `JN-80` tab whenever **`#56 VA PRO`** is active (or tap **`#56 · EXPAND`** anytime to inspect/edit):
  - **`Link VCO2 to SHAPE` & `VCO2 Shape`:** Lock `VCO2` waveshape to `VCO1` (`LINK`) or sweep `VCO2` independently across `TRI -> T-S -> SAW -> S-P -> PLS` (`0..127`).
  - **`VCO3 Mode` (`FREE` | `SUB -1` | `SUB -2`):** Run `VCO3` freely across `-24..+24 st` or sub-octave lock to `-12` / `-24 st`.
  - **`VCO3 Shape`, `VCO3 Semi`, `VCO3 Detune`, `VCO3 Level`:** Sculpt the third analog oscillator independently.
  - **`Noise Level` (`0..127`) & `Cross Mod` (`OFF` / `FM` / `RM`):** Blend simultaneous Pink/White analog noise and dial linear `VCO3 -> VCO1` FM (`< 64`) or Ring Mod (`> 64`).
- **`Voice Alloc` (`STEAL` | `ACTIVE`):** Choose between classic voice stealing or active-priority voice allocation when polyphony saturates.
- **`Takeover` (`JUMP` | `JOIN`):** Switch between immediate parameter `JUMP` or smooth **`JOIN`** soft-takeover (which displays amber `▲` / `▼` catch badges on `PARAM 8` knobs until you cross the stored value).
- **`Voice Spread` (`0..100%`):** Widens per-voice stereo panning across the soundstage.
- **`LCD Tone` (`Soft` | `Night` | `Vivid`):** Syncs LCD calibration directly between firmware state and **Settings › Display**.
- **`JN-80 ANALOG PANEL`:** **`Juno VCA`** (`ENV` | `GATE`), **`Juno VCF Invert`**, **`Juno Chorus`** (`OFF` | `I` | `II` | `I+II`), and **`LFO Delay`** (`0..127`).

### Tab 2 — `VITALIS` (`VITALIS WT` + `VITALIS DUAL-WARP & CUBIC`)
- **Bank, Slot & Frame Selection:** Target factory **`FACT`** or custom **`USR1..USR4`** wavetable banks, choose your **`Edit Target`** (`USR1..USR4`), and pick any of the **8 morph frames (`F1..F8`)**.
- **`FM / RM Osc` (`OFF` | `FM` | `RM`) & `Osc Mod Amt` (`0..127`):** Add phase/frequency or ring modulation directly inside the `VITALIS` oscillator stage.
- **`Wave Lines` Touch Curve Painter:** Draw custom single-cycle waveforms with your finger across 32 interpolated control nodes (streamed as 256 signed 14-bit samples via `Op 118 subop 4`), or load starter curves (**`Sine`**, **`Saw`**, **`Square`**, **`Fold`**).
- **`Harmonics` (`Harmonic Editor`):** Sculpt a 64-bar partial spectrum (`0..127` magnitudes streamed via `Op 118 subop 5`) or initialize from **`Sine`**, **`Saw`**, **`Square`**, and **`Fold`** harmonic profiles.
- **`Audio → WT` Extraction:** Select an **`Extract Mode`** (**`Blend`**, **`Pitch Splice`**, or **`Vocode`**) and tap **`EXTRACT AUDIO -> USR1..4`** (`Op 118 subop 6`) to capture live audio into the selected user wavetable slot.
- **`VITALIS DUAL-WARP & CUBIC` (`ED_CRV op 119`):** Step **`Warp B`** across 16 spectral warp algorithms (`OFF`, `SYNC`, `BEND`, `PINCH`, `FOLD`, `CHEB`, `QUANT`, `PWM`, `FM`, `RM`, `BIT`, `SKEW`, `MIRR`, `RECT`, `STEP`, `CHAOS`), dial **`Warp B Amt`** (`0..100%`), toggle **`Cubic Interpolation`**, and pick **`Chain Order`** (`A -> B` or `B -> A`).

### Tab 3 — `SCENES` (`SCENE MATRIX 4×4` — `ED_CRV op 123`)
- **4×4 Clip & Scene Grid:** Launch full rows (`S1..S4`) across all four tracks or tap individual track cells (`T1..T4`) to trigger pattern clips (`P1..P16`).
- **Assign Patterns & Stop:** Long-press any cell to cycle its assigned pattern slot (`P1..P16`), tap per-track **`STOP`** buttons under `T1..T4`, or tap **`STOP ALL`** to halt all clips.
- **Launch Quantization:** Select **`FREE`**, **`1/4`**, **`1 BAR`**, or **`4 BAR`** grid quantization.

### Tab 4 — `MOD/EQ` (`LFO CHAOS & PATH 2D` + `DRAW FLT 16-BAND EQ`)
- **`LFO CHAOS & PATH 2D` (`ED_CRV op 120`):** Select **`LFO 1`** or **`LFO 2`**, pick a preset trajectory (**`Lorenz`**, **`Rossler`**, **`Fig-8`**, **`Spiral`**), adjust **`Chaos Rate`** (`0..100%`), and drag any of the 16 nodes on the interactive XY canvas to sculpt custom 2D modulation orbits.
- **`DRAW FLT 16-BAND EQ` (`ED_CRV op 121`):** Toggle the 16-band drawable filter on/off, swipe directly across the 16 frequency bars (`0..100`), adjust **`Filter Q`** (`0..100%`), or load instant **`Flat`**, **`Tilt+`**, **`Scoop`**, and **`Vocal`** response curves.

### Tab 5 — `MB/NN` (`MB-SPLT`, `CONVOLUTION IR` & `NN-TUBE / NN-TAPE`)
- **`MB-SPLT & CONVOLUTION IR` (`ED_CRV op 122`):** Switch the multiband splitter between **`OFF`**, **`2-BAND`**, and **`3-BAND`**, set **`X-Over Freq`** (`0..127`) and **`Low Band Bypass`**, and audition 8 convolution impulse responses (**`Plate`**, **`Hall`**, **`Spring`**, **`Room`**, **`Cabinet`**, **`Studio`**, **`Cath`**, **`Box`**) with **`IR Damp`** (`0..100%`).
- **`NN-TUBE / NN-TAPE NEURAL AMP` (`RtNeuralInsert`):** Select **`OFF`**, **`NN-TUBE`** (triode asymmetric saturation), or **`NN-TAPE`** (reel-to-reel magnetic hysteresis) powered by an ARM64 NEON-accelerated 2-layer GRU + tanh MLP (`Drive` `0..100%`, `Bias` `0..100%`).

### Tab 6 — `DSP/AI` (`#63 USER DSP` Multi-ABI `.wasm` Sandbox & `HEXAGON NPU / LITERT AI`)
- **`#63 USER DSP · MULTI-ABI PLUGDATA (HVCC) & FAUST WASM HOST` (`ED_CRV op 124`):**
  - Runs pre-compiled `.wasm` modules with **zero on-device compilation**, auto-detecting all three WebAssembly DSP ABIs inside `wasm3` (`-O3 -ffast-math -fno-math-errno` + zero-alloc `env.*` ARM64 fast-math imports):
    1. **Extended Felucca ABI (`fl_dsp_*` + `.felucca_meta` + `fl_dsp_midi`)** compiled offline via `python tools/dsp2felucca.py`,
    2. **Plugdata / Heavy (`hvcc`) WASM** (`hv_*_new`, `hv_process`, `@hv_param`, and standard receivers `__hv_notein`, `__hv_ctlin`, `__hv_bendin`, `__hv_touchin`, `__hv_polytouchin`, `__hv_pgmin`),
    3. **Official Faust (`faust -lang wasm`)** (`init`, `compute`, `setParamValue` + companion `.json`, `[midi:ctrl <cc>]`, and automatic `freq`/`gain`/`gate` **`1V / 2V / 4V`** voice allocation).
  - **Import & Curated Procedural Bank (`12` Examples + `Demo Sine`):** Tap **Import `.wasm`** (`+.JSON` optional for Faust) to install external modules cleanly via SAF, drop files into `/sdcard/Documents/felucca_unleashed/dsp/`, or audition the **12 built-in procedural `.wasm` examples** (`Wood Knock`, `Leaf Wind`, `Glass Shatter`, `Exhausted Panting`, `Dog Whimper`, `Chalkboard Nails`, `Creaking Door`, `Thunder & Lightning`, `Rooster Crow`, `Child Giggle`, `Tin Roof Rain`, `Bubbling Stream`).
  - **Real-Time Routing, Watchdog & Safety:** Switch **`SYNTH`** / **`INSERT`** mode, **`Bypass`**, **`TRIG`** audition note (`C4`), **`MIDI Ch`** (`ALL | CH 1 | MPE`), **`Polyphony`** (`1V | 2V | 4V`), **`Dry/Wet`**, and up to **8 dynamic parameter sliders** with live telemetry (`ABI`, `MIDI RX`, `last_us`, `NaN/Inf` purge + `tanh` + DC blocker + `8 ms` block watchdog). See **[Tutorial 15](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/15_plugdata_hvcc_faust_wasm_guide.md)**.
- **`HEXAGON NPU / LITERT AI` Accompaniment Companion:**
  - Automatically probes Qualcomm **Hexagon NPU / LiteRT (`QnnDelegate`)** hardware acceleration on Snapdragon SoCs and seamlessly falls back to a zero-network on-device quantized int8 **Local Markov/LSTM** model (`LOCAL NN`).
  - Pick from 5 styles (**`Ambient`**, **`Techno`**, **`Neo-Soul`**, **`Breakbeat`**, **`Ambient Fauna`**), **`Root / Scale`**, and **`Density`** (`10..100%`), tap **`GENERATE`** to preview a 16-step accompaniment across **`T2 BAS`**, **`T3 CHD`**, and **`T4 DRM`**, and tap **`PLAY AI`** to stream live MIDI accompaniment into the firmware.

---

## 4. Bottom Performance Surfaces (`KEYS | 2ROW | PADS | SKIFF`)

Switch surfaces in one tap using the bottom-right **`KEYS | 2ROW | PADS | SKIFF`** pill or in **Settings › Keys**:

1. **`KEYS` — `Compact Test`:** Slim single-row audition keybed (`F3..G5` default, octave-shiftable `±2` octaves) with optional `HOLD` latch and `1–16` step numbers. Ideal when playing primarily from an external 3+ octave MIDI keyboard.
2. **`2ROW` — `2-Row 8-Oct`:** Dual stacked keyboard rows spanning **`C0..C8`** (`57` natural keys) with an interactive overview pan bar, `HOLD` latch, and adjustable horizontal zoom (**`8–28` natural keys per row** via pinch/header or **Settings › Keys › Keys per row**).
3. **`PADS` — `4×4 RGB Pads` Pro:** Velocity-sensitive (`56..127` by vertical strike position) 16-pad multi-touch matrix with **taller expanded vertical height** (when `RibbonStrip` is hidden by default), **enlarged pad spacing**, **6 sub-modes**, and **3 RGB LED styles** (`LED:RNB` Rainbow, `LED:FAM` Family, `LED:PLS` Beat Pulse):
   - **`SCALE` (`Scale & Chords`):** Top two rows play diatonic triads (`I..VIII`) with chord quality badges; bottom two rows play single scale notes. Tap the header pills to cycle **Root (`C..B`)**, **Scale (`Major`, `Minor`, `Dorian`, `Phrygian`, `Lydian`, `Mixolydian`, `Harm Min`, `Min Pent`)**, and **Octave (`1..5`)**.
   - **`DRUM` (`GM Drums`):** 16 GM percussion pads (`36 KICK`..`51 RIDE`). Toggle **`ACT`** (active track) vs **`CH 10`** channel routing, cycle beat-synced **Note Repeat (`RPT OFF`, `RPT 1/8`, `RPT 1/16`, `RPT 1/32`)**, and use built-in **Hi-Hat Choke** (`42` CHH / `44` PHH / `46` OHH automatically mute each other with **`HH CHK*`** feedback).
   - **`SMPL` (`Samples & SFZ`):** Top 8 pads trigger or save sample slots (`SMPL 1..8`, `CC 80..87` with **`SAVE`** arming); bottom 8 pads play `.sfz` multi-sample bank notes across **`BANK 1..4`** (MIDI notes `36..99`).
   - **`FX` (`Punch-In FX`):** 16 instant performance FX triggers (`RPT 1/8`, `RPT 1/16`, `RPT 1/32`, `REV+`, `LPF SWP`, `HPF SWP`, `TAPE STP`, `FREEZE`, `OCT UP`, `OCT DN`, `FLANGE`, `PHASER`, `RPT THR`, `ECH THR`, `VIBRATO`, `DIVE`) via `ED_CRV op 117`. Switch between **`MOM`** (momentary) and **`LATCH`**, and tap **`CLR FX`** to release all latched FX.
   - **`ARP` (`Arp Snaps & Favs`):** Top 8 pads recall/save Arp Snapshots (`CC 90`, `0..7` recall / `64..71` save when **`SAVE`** is armed); bottom 8 pads recall/save Waypoints Favs (`ED_CRV op 108` + `CC 80..87`).
   - **`WP` (`Waypoints Favs`):** Top 8 pads recall/save Waypoints Favs (`WP 1..8`); Row 3 captures or morphs Corners (`CRN A..D`); Row 4 sets Orbit LFO modes (`ORB OFF`, `CIRCLE`, `FIG 8`, `WANDER`).
4. **`SKIFF` — `16-Step Skiff`:** 16 illuminated sequencer step pads across 4 pages (**`PG 1..4`**, steps `1..64`) with **taller vertical step buttons** when `RibbonStrip` is hidden, live playhead LED sync, and selectable **`STEP`**, **`TOUCH`** (`rfm1_touch` LCD footer sync), or **`MIDI`** dispatch modes.

**Keyboard Themes, Touch Strip & Velocity (**Settings › Keys**):**
- Choose from 5 independent **`KeybedTheme`**s: **`Classic Ivory`** *(default)*, **`Match Chassis`**, **`Dark Obsidian`**, **`Warm Amber`**, and **`High Contrast`**.
- Toggle **`Always show touch strip`** (`KeybedSettingsStore.alwaysShowRibbon`, off by default) to keep the horizontal `RibbonStrip` visible above `PADS` and `SKIFF` instead of expanding those surfaces vertically into the ribbon bay.
- Toggle **Expressive touch velocity** (`36..127` vertical position mapping on keys; `56..127` on pads/skiff).

---

## 5. Controller Setup, 8 Auto-Detected Profiles & Learn Mode

### Connecting a Budget 3+ Octave USB or BLE MIDI Controller
1. Plug in your USB-C / USB-OTG MIDI keyboard or pair a BLE-MIDI device via **MIDI & audio › Bluetooth MIDI devices**.
2. In **MIDI & audio › MIDI input**, choose **`All`** (default) or select your specific controller by name.
3. Set **Keys from MIDI** (`Any`, a specific channel `1..16`, or `Off`), **Transpose** (`-2..+2` octaves), and whether unmapped notes/CCs pass **...and reach the firmware's MIDI in**.

### `T1..T4` Ch1 Active-Track Follower Routing (`ROUTE_FOLW`)
In Workstation setups with a single 3+ octave controller transmitting on MIDI Channel 1:
- **FrankenLucca Unleashed (`ROUTE_FOLW`)** and **FrankenLucca Studio (`AppMidi.activeTrack`)** work together so tapping **`T1`**, **`T2`**, **`T3`**, or **`T4`** immediately focuses incoming Channel 1 notes, Pitch Bend, Mod Wheel, Sustain (`CC 64`), and Macros onto that track (`Ch 1..4`).
- Messages already sent on Channels `2..16` (including dedicated `Ch 10` drum pads) preserve their explicit channel so split setups and finger drumming keep working simultaneously.

### 8 Auto-Detected Plug & Play Profiles (`Connected Controller Profile`)
FrankenLucca Studio automatically detects your connected hardware (or lets you pick a profile manually in **MIDI & audio › Connected Controller Profile**):

| Profile | Auto-Detect Keywords | Encoders → `K1..K8` | Faders / Macros | Pads & Transport |
| :--- | :--- | :--- | :--- | :--- |
| **Novation Launchkey MK4** (`37/49/61/Mini`) | `launchkey`, `lkmk4` | `CC 21..28` (`REL2C` / Abs; 3 Banks) | `CC 5` Master Vol; `CC 6..9` `T1..T4`; `CC 10..13` Rev/Dly/Mix/BPM | 64 Virtual Pads (4 banks w/ Poly-AT), `CC 37..45` Btn LEDs, Transport & OLED |
| **Novation Launchpad X / Mini MK3** | `launchpad`, `lpx`, `lpminimk3` | — | `CC 21..28` → Macros 1–8 | `8×8` Grid (`11..88`); Ch10 Pads (`36..51`); `CC 19/29/39/49/59/69` Transport |
| **Arturia MiniLab 37 / MiniLab 3** | `minilab` | `CC 74, 71, 76, 77, 93, 18, 19, 16` (Abs/Rel) | `CC 82, 83, 85, 17` → `T1..T4` Vol | Ch10 Pads (`36..51`); Pitch/Mod strips; `CC 114..118` Transport |
| **Arturia KeyLab Essential MK3 / KeyStep 37** | `keylab`, `keystep` | KeyLab `CC 14..21` → `K1..K8`; KeyStep `CC 74, 71, 76, 77` → `K1..K4` | KeyLab `CC 23..30` → Macros 1–8 | Pitch/Mod/Sustain; `CC 114..118` Transport |
| **Akai MPK Mini MK3 / Plus / MPK249** | `mpk` | `CC 70..77` → `K1..K8` | — | Ch10 Pads (`36..51`); Pitch/Mod; `CC 114..118` Transport |
| **M-Audio Oxygen Pro 49 / Mini** | `oxygen` | `CC 71..78` → `K1..K8` | `CC 12..15` → `T1..T4` Vol; `CC 16..19` → Macros 1–4 | Ch10 Pads (`36..51`); `CC 114..118` Transport |
| **Nektar Impact LX49+ / LX61+** | `impact`, `nektar` | `CC 71..78` → `K1..K8` | `CC 12..15` / `41..44` → `T1..T4` Vol; `CC 16..19` / `45..48` → Macros | Ch10 Pads (`36..51`); `CC 114..118` Transport |
| **Generic Class-Compliant (`Generic CC`)** | Fallback | Auto-Learn ready | `CC 56..63` → Macros 1–8; `CC 80..83` / `CC 7` → `T1..T4` Vol | GM Notes, Pitch, Mod (`CC 1`), Sustain (`CC 64`), Panic (`CC 120`/`123`) |

> **Soft Pickup & Relative Encoders:** `ControllerTranslationState` supports soft-pickup (`PickupPending` prevents parameter jumps when switching banks or patches with absolute pots) and relative detent formats (`REL64`, `REL2C`, `RELSIGN`). Direct `CC 56..63` (Macros 1–8), `CC 80..83` (Track Volumes), and `CC 90` (`0..7` Arp Snapshots) also work across profiles.

### Novation Launchkey 49 MK4 Deep Bidirectional Bridge (`LaunchkeyPadBanks` + `LaunchkeyEncoderBridge`)
When a **Novation Launchkey MK4** (`25/37/49/61` or `Mini MK4`) is connected over USB, FrankenLucca Studio automatically opens the controller's dedicated **DAW port** (`9F 0C 7F` + Feature Controls `0xB6 0x73 / 0x47 / 0x45`, strictly separate from the standalone MIDI port so keys, pitch bend, and mod wheel remain untouched):

- **9 Faders (`CC 5..13`) & 9 Illuminated Fader Buttons (`CC 37..45`):** Leftmost Slider 1 (`CC 5`) drives **Master Volume** (`op 85 sub 0`); Sliders 2–5 control `T1..T4` Volumes; Sliders 6–9 control **Reverb**, **Delay**, **Scene A/B Mix**, and **Tempo (`40..240 BPM`)**. Fader Buttons `1..4` select `T1..T4`, `5..8` mute `PARTS 2`, and button `9` toggles **Compare A/B** with Canal 16 (`0xBF`) LED feedback.
- **64 Virtual RGB Pads (4 Banks via `Pad ˄ / ˅` — `LaunchkeyPadBanks`):**
  1. `PAD 1/4: FX +AT`: Hold Punch-In FX (`ED_CRV op 117`) with continuous **Polyphonic Aftertouch (`0xA0`)** depth modulation (`action == 4`).
  2. `PAD 2/4: DRUMS`: Channel 10 Finger Drumming (`36..51`) + Poly-AT & instrument-coded RGB colors.
  3. `PAD 3/4: SKIFF / SCENES`: 16-Step Skiff (moving playhead LED) toggling via **`Function`** into **4×4 Scene Matrix**.
  4. `PAD 4/4: VAULT`: `Q1..Q4` Quick Recall (`Shift+Pad` saves), `M1..M4` Macro Latch, & 1-octave Scale Vault w/ Poly-AT (`SM_SRC_POLY_AT`).
- **3 Relative Encoder Banks (`PARAM 8` ↔ `MACROS 1–8` ↔ `BROWSE`), Touch-to-Peek & Hardware Browsing:** Toggle via `Shift + Page ˄/˅`; use `Shift + Enc 5..8` or `< Track >` / `Page ˄/˅` to step Track, `Cat2`, all `70` Engines, and Catalog Presets (overlay open or closed). Capacitive Touch (`Ch 15 0xBE`) previews live `op 113` labels/values on the **OLED (`0x20`/`0x21`)** without modifying sound, while **Diagnostics › Launchkey Live Trace** logs live events + offers 1-tap `Re-Send DAW Init`.
- **Settings Toggle (`MIDI & audio`):** Use **`Launchkey MK4 LEDs & OLED`** (`MidiSettings.launchkeyDawSync` in `MidiSheet`) to enable or disable hardware LED/OLED feedback at any time.

### MIDI Learn Mode (`Knobs from MIDI › Learn`)
1. Open **MIDI & audio › Knobs from MIDI › Learn**. The sheet closes and outlines all 22 learnable faceplate controls (7 encoders, `MASTER`, 14 buttons).
2. Tap any outlined control on the faceplate, then move a knob, slider, or pad on your MIDI controller to bind it immediately (`midi-map.json`).
3. Tap **Forget** to clear bindings on the selected control, or **Done** to exit Learn Mode.
4. Fine-tune individual encoder polarity/scaling (`Absolute`, `Relative 64`, `Relative 2's comp`, `Relative sign`) via **MIDI & audio › How it turns**, toggle **Use learned knobs**, or adjust **Knob speed**.

### Pro Audio, MIDI Settings, Live Concert Mode & Microphone Input
Open **Settings › MIDI & audio** (`MidiSheet` / `SheetPages.kt`) to tune expressive response, stage latency, and live Vocoder mic capture:
- **`Live Concert Mode`:** Locks CPU awake (`PARTIAL_WAKE_LOCK`), keeps the faceplate lit (`FLAG_KEEP_SCREEN_ON`), enables Android **`setSustainedPerformanceMode(true)`**, claims **`AUDIOFOCUS_GAIN`**, and tightens ADPF target duration (`70%`) while preserving core Android system processes for glitch-free stage sets.
- **Audio Engine Tuning:** Switch **`Audio driver`** between **`Exclusive`** (lowest latency, single-stream Oboe) and **`Shared`** (mixable with other apps), and adjust **`Buffer bursts`** across **`2`–`6`** bursts (`default = 2`).
- **Expressive MIDI Tuning:** Choose **`Velocity curve`** (**`Soft`**, **`Linear`**, or **`Hard`**, applied identically on both touch surfaces and native C++ MIDI input), toggle **`MPE mode`**, and set **`Pitch bend`** range (**`±2`**, **`±7`**, **`±12`** default, **`±24`**, or **`±48`** semitones via RPN `0/0` + `G_ROUTE`).
- **`Microphone (Vocoder input)`:** Select the hardware mic **`Device`**, choose Android **`Input preset`** (**`Mic`**, **`VoiceRecognition`**, **`Unprocessed`**, **`Default`**), dial **`Sensitivity`** preamp gain (**`0.5×..8.0×`**, default **`2.5×`**) with real-time linear RMS/peak metering bar, and monitor **`VOC MIC`** sync directly with the `480×360` `FX > VOCODER` screen (`ED_CRV op 126 sub 2`). Also note anti-silence Vocoder fail-safe: `VOC_EXT` / unloaded `VOC_FILE` stay passively transparent until live audio arrives!

### MIDI Files (`.mid`) Studio (`SheetPageId.MIDI_FILES`, `ED_CRV op 125`)
Open **Controls › MIDI Files (.mid)** or **MIDI & audio › MIDI Files (.mid)** (or open any `.mid` / `.midi` file directly from an Android file manager via `ACTION_VIEW`) to import and export Standard MIDI Files:
- **1 / 4 / 7+ Track Import Planner & Hybrid `4 Synth + 12 GM Bus`:** Uses **`Quick 1-Tap Import`** (`Auto` or `T1..T4`) for 1-track files, `1:1` assignment for `2–4` tracks, **`4 Synth + GM Bus`** (**Hybrid `4 Synth + 12 GM Bus`**, keeping your top 4 parts on flagship `T1..T4` synth engines while routing up to 16 companion channels to the **32-voice `ul_gm_bus` SoundFont Backing Bus**), **`Smart 4-Track`**, **`Multi-Map`**, **`Merge Roles`** (Bass/Chords/Lead/Drums), or **`Long Song (>512)`** (splitting `>512`-step songs into sequential pattern slots + `SONG Chain`).
- **`GM Backing Bus` Controls:** Toggle **`Bus ON` / `Bus OFF`**, **`Mute GM`**, set **`Backing Vol`** (`30%` / `60%` / `80%` / `100%`), mute individual **`GM`** channels (`GM SF2` / `GM MUTE`), and monitor live GM Backing Bus polyphony (`v`).
- **Options & Live Preview:** Choose **`Step Quantize`** (`Auto`, `1/16`, `1/8`, `1/4`), toggle **`Assign GM → Synth Engines`** vs **`Keep track sound`** and **`Clear unused tracks`**, and inspect **`Resulting T1–T4 Preview`** (`kept notes`, `+N GM Bus ch`, `>4v cap` thinning, `chain slots`) before tapping **`Import into Firmware`**.
- **Pattern & `SONG Chain` Export:** Select **`Type 1 (4 Tracks + Tempo)`** or **`Type 0 (Single Track)`**, tap **`Export Pattern (.mid)`** or **`Export Song Chain`**, then persist via **`Save .mid File…`**, **`Share .mid…`**, or **`Save to Firmware /data/midi/`**.

---

## 6. Complete 70 Selectable Synthesis Engines (`71` Total Incl. `#1 DIGITAL`)

Tap `< ENG` / `ENG >` or open the center engine modal (`WorkstationEnginePickerOverlay`) or **Preset Browser (`quick-preset-browser`)** to choose any of the **70 selectable FrankenLucca Unleashed engines** across 6 families (**`2,081` built-in factory presets + `641` embedded Surge Factory / up to `3,563` Expansion `.fxp` patches**):

| Family | Count | Selectable Engines (Name & Firmware ID) |
| :--- | :---: | :--- |
| **Analog & Bass** | 15 | `ANALOG` (0), **`VA PRO`** (56 · Tri-VCO / 36 presets), `P5 REV4` (32), `P600` (48), `PROPHET` (24), `RODEO` (44), `MARE` (45), `JUNO` (26), `SEM` (41), `HADES` (42), `CS80` (18), `ACID` (28), **`BS-MONO`** (59), `SUPER` (20), `TRIO` (6) |
| **FM, PD & Organ** | 7 | `FM6` (12), `FMX` (46), `HYPER8` (55), `TONE` (31), `CZ` (27), `PHASE` (2), `WHEEL` (7) |
| **Wavetable, Hybrid & Ensemble** | 18 | `WAVE` (29), `DWAVE` (49), **`SURGE`** (53 · `v2` Dual-Scene `.fxp`/`.wt`), **`VITALIS`** (61), `HYBRID` (47), `WSEQ` (17), `VECTOR` (22), `SEEDS` (57), `VPS` (15), `TERRAIN` (21), `ATTRACTOR` (69), `SPECTRA` (70), `STRINGS` (16), `ENSEMB` (43), `ADDTV` (33), `SID` (23), `LOFI` (3) |
| **Mutable & Physical** | 11 | `PLAITS` (35), `BRAIDS` (38), `ELEM` (36), `RINGS` (37), `BEADS` (39), `PL:LIT` (25), `PHYS` (9), **`PHYS 2`** (51 · incl. Helmholtz `OCARNA` / 32 presets), **`FRODHES`** (58), `SCANNED` (66), **`FAUNA`** (62 · 16 species / 32 presets) |
| **Sample, Granular, Vocal, Neural & Noise** | 17 | **`SAMPLE`** (4 · `SAMPLE PRO` 64 presets / `.sf2` + `.sfz`), `ADPCM` (14), `SLICE` (13), `GRAIN` (8), `STRETCH` (30), `GRNSM` (50), `MOSAIC` (68), `VOICE` (5), `VOX PRO` (52 · 11 tracts), `VOX SING` (54 · 12v + EN/ES `text/*.txt`), `PULSAR` (65), **`DRONE`** (19 · 8v polyphonic), **`GRIMM`** (60), `NOISE` (11), **`USER DSP`** (63 · Plugdata/Faust `.wasm`), `NEURAL` (67), **`NOISE PRO`** (64 · 8 algos / 24 presets) |
| **Drums & Percussion** | 3 | `DRUM` (10), `DRUM-X` (34), `HEX` (40) |

### Highlighted Engines

| `#62 FAUNA` — Bio-Acoustic Creature & Vocal Tract (16 Species) | `#61 VITALIS` — Spectral Warping Wavetable (256-pt IFFT) | `#58 FRODHES` — Physical-Modeling Electric Piano & Mallet |
| :---: | :---: | :---: |
| ![Fauna screen](images/fw_fauna.png) | ![Vitalis screen](images/fw_vitalis.png) | ![Frodhes screen](images/fw_frodhes.png) |

| `#59 BS-MONO` — Mono/Paraphonic Bass & Acid + K-WASUB | `#60 GRIMM` — Dark Ambient / Ghost-Choir / Cavernous FDN | `#64 NOISE PRO` — Procedural Noise (`VELVET` / `PERLIN` / `RESO-3`) |
| :---: | :---: | :---: |
| ![BS-Mono screen](images/fw_bsmono.png) | ![Grimm screen](images/fw_grimm.png) | ![Noise Pro screen](images/fw_noisepro.png) |

---

## 7. Virtual Carts & SAF Storage (`/sdcard/Documents/felucca_unleashed`)

FrankenLucca Studio maps Virtual Carts (`fs1`) to your shared Android Storage Access Framework (SAF) folder (`RemoteFM1/data/frankenlucca_unleashed/`, commonly rooted under `/sdcard/Documents/felucca_unleashed` or your chosen Documents directory via **Settings › Your data › Folder for backups…** or **Firmware › Data folder (RemoteFM1/)**).

```text
<Selected_Folder>/RemoteFM1/data/frankenlucca_unleashed/
  ├── presets/      <-- Surge XT banks (SX_*.u1p) & saved user presets (.u1p)
  ├── wavetables/   <-- Surge XT "vawt" multi-frame .wt wavetables (#49 DWAVE)
  ├── tunings/      <-- Scala .scl microtunings & .kbm keyboard maps
  ├── soundfonts/   <-- Data Pack 2: 19 CC0 .sf2 SoundFont 2.04 banks (#12 SAMPLE PRO)
  ├── samples/      <-- Data Pack 2 .sfz + .wav banks & user .wav samples (#12 SAMPLE & #50 GRNSM)
  ├── text/         <-- User & bundled EN/ES .txt singing phrases (#54 VOX SING, 14 in pack)
  ├── midi/         <-- Standard MIDI Files (.mid / .midi) for MIDI Files Studio & SAVE > FILES > MIDI
  ├── projects/     <-- Saved .f11 projects
  ├── patterns/     <-- Saved .fpt patterns
  ├── songs/        <-- Saved .fsg song chains
  └── p600/         <-- Prophet-600 .syx patches
```

### Universal Preset Browser, Embedded Surge Base Pack, Full Expansion & SoundFont Pack
- **Bundled Surge Base Pack (`assets/packs/felucca_unleashed-surge_data_pack.zip`, `3.27 MiB`):** Pre-embedded in Studio `2.6.0` and extracted non-blockingly on first launch (**`641`** Surge XT Factory `.u2p` patches, **`221`** `"vawt"` `.wt` tables, **`2,081`**-preset catalog across all `70` engines, `6` tunings, `14` lyric files).
- **Optional Full Expansion Pack (`felucca_unleashed-surge_full_expansion_pack.zip`, `29.04 MiB`) & Folder Mount:** Inside **Preset Browser**, tap **`Download Full Pack`**, import a local `.zip`, or **`Mount Original Surge Folder`** (`resources/data` via SAF) to unlock all **`3,563`** patches + **`1,097`** `.wt` + **`200`** tunings and stream arbitrary `.fxp` / `.wt` files over `ED_CRV ops 83 & 84`.
- **SoundFont `CC0 1.0` Pack (`felucca_unleashed-soundfont_pack.zip`) & Optional `gm_default.sf2`:** Copy the `19` `CC0 1.0` `.sf2` banks (`soundfonts/*.sf2`) into **`/data/soundfonts/`** (`<Selected_Folder>/RemoteFM1/data/frankenlucca_unleashed/soundfonts/` or `/sdcard/Documents/felucca_unleashed/soundfonts/`), and optionally copy `samples/*` (`GrandPiano.sfz`, `ChamberStrings.sfz`, `Ocarina.sfz` + `.wav` audio) into **`/data/samples/`**. Selecting presets `12..63` on **`#12 SAMPLE`** (`SET = SF2/Z`) auto-loads the matching `.sf2` directly from `/data/soundfonts/` (or load any `.sf2`/`.sfz` manually in **`SAVE > FILES > SAMP`**). For full 128-program accompaniment in **Hybrid `4 Synth + 12 GM Bus`** mode, drop a custom GM SoundFont named **`/data/soundfonts/gm_default.sf2`** into `soundfonts/`; when absent, both `#12 SAMPLE` and the GM Backing Bus fall back seamlessly to Data Pack 2 `.sf2` banks + built-in CC0 waveforms. See **[Tutorial 11 — Ordered Installation & Setup Guide](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)**.

---

## 8. Native Execution (`NATIVE MC` ARM64 + `float32` + ADPF) & `#63 USER DSP`

In the **Core** sheet (**Status Row Wordmark** or **Sheet › Core**):

- **Native ARM64 Multi-Core (`libfm1core_frankenlucca.so`, `float32`):** Runs natively on `arm64-v8a` with end-to-end `float32` audio (`fm1core_audio_f32`), adaptive worker scaling (`mc_cores`, `mc_workers`), Big/Prime cluster pinning (`mc_big_cores`, `mc_big_pinned`), and Android **ADPF `PerformanceHintManager`** (`APerformanceHint_createSession` / `APerformanceHint_reportActualWorkDuration` on Android 13+, plus core-internal ADPF telemetry `mc_adpf`) to hit sustained `32+` voice polyphony across Wave 2 DSP engines and full FX chains with zero xruns. External `.rfm1` firmware cartridges are retired in `2.0.0`.
- **User DSP `.wasm` Modules (`files/dsp/` & `/sdcard/Documents/felucca_unleashed/dsp/`):** Import pre-compiled **Extended Felucca**, **Plugdata (`hvcc`)**, or **Faust (`-lang wasm`)** `.wasm` modules (+ optional Faust `.json`) via SAF **Import `.wasm`** or `/sdcard/Documents/felucca_unleashed/dsp/`, or audition the 12 bundled procedural `.wasm` instruments inside **Sound Lab › DSP/AI** (`wasm3`, live MIDI/MPE routing, `1V/2V/4V` Faust voices, `8 ms` watchdog).
- **States & Safety Copies:** Your `frankenlucca.bin` memory and snapshots live cleanly under **States / Safety copies**.

---

## 9. Reset Flows

FrankenLucca Studio provides two distinct levels of reset so you never erase work accidentally:

1. **Patch / Parameter Reset (`RST` in Quick-Nav Bar — `ED_CRV op 116`):**
   - **Tap `RST`:** Resets only the currently visible firmware LCD page parameters to defaults (`Reset active page`).
   - **Long-Press `RST`:** Opens **`RESET (TRACK T1..T4)`** with three scoped choices:
     - **`Reset Page`:** Resets active page parameters.
     - **`Reset Group`:** Resets the active parameter group.
     - **`Reset Track Sound`:** Initializes the active track's sound (`T1..T4`) while leaving other tracks untouched.
2. **Firmware Memory Reset (**Controls / Firmware › Reset firmware…**):**
   - Wipes the running firmware's flash memory back to factory clean state.
   - Automatically saves a **Safety Copy** first so you can restore your previous memory at any time from **Safety copies**.

---

## 10. Tablet Stress Benchmark & Audio Diagnostics

Open **Settings › Diagnostics › Tablet Stress Benchmark** and tap **Run** to execute a 5-stage live Oboe audio & DSP stress test (`TabletStressRunner`) against your active core:

1. **Stage 1 — `SEEDS / VA PRO · 8 Voices` (10 s):** 2 parts × 4 voices.
2. **Stage 2 — `SEEDS / VA PRO · 16 Voices` (10 s):** 4 parts × 4 voices.
3. **Stage 3 — `SEEDS / VA PRO · 32 Voices` (10 s):** 4 parts × 8 voices.
4. **Stage 4 — `4-Part Layer + INS1..3 + Reverb/FDN8` (10 s):** 24 voices across `FM6`, `SURGE`, `VA PRO`, and `SEEDS` with all 3 insert slots per track, `FDN8` reverb, and live Macro `CC 56..63` sweeps.
5. **Stage 5 — `Rapid SysEx Telemetry Storm` (10 s):** 24 voices + full FX chain under continuous 20 Hz `ED_CRV` telemetry, Row 2 knob, `SMAT 40` bulk read, and Compare A/B SysEx traffic.

Each stage reports `core_load_pct`, `core_avg_us`, `core_max_us`, `xruns`, `underruns`, and `buffer_size`, concluding with a **`safeMaxSummary`** and backend recommendation (`native_so` vs `wasm3`).

For detailed audio stream metrics, open **Settings › Diagnostics › Diagnostics** to inspect Oboe API/sharing/burst stats, `RFMAudioCtl` open/close counters, `PerfGuard` headroom, MIDI device logs, and link status.

---

## 11. Open-Source Sustainability & Support (`Settings › Support & Community`)

FrankenLucca Studio keeps **100% of its `GPL-3.0-only` codebase, all 64 synthesis engines, MIDI controller profiles, `Sound Lab`, and `NATIVE MC` backend completely unlocked**—with zero subscriptions, zero paywalls, and zero nag modals during playing (`SupportCommunity.kt`).

Inside **Settings › Support & Community** (and on the project showcase **[`#support`](https://cibernakaq.github.io/FrankenLucca/#support)**), the project documents **4 transparent funding modes**:

1. **Direct Patronage (GitHub Sponsors):** Monthly or one-time backing via [GitHub Sponsors](https://github.com/sponsors/cibernakaq) *(verified active channel)*.
2. **Community Feature Bounties:** Transparent roadmap goals and community feature priorities in [GitHub Discussions](https://github.com/cibernakaq/FrankenLucca/discussions).
3. **Optional Studio Sound Packs:** Curated artist presets and expansions while keeping 100% of core source code `GPL-3.0-only`.
4. **Corporate / Hardware Sponsorship:** Bronze, Silver, and Gold tiers for audio hardware and open-source studio partners (`Ko-fi` and `Polar.sh` links remain gated in the UI until creator accounts are verified).

On post-v1.0 builds, a discreet card inside the pull-down sheet appears at most every 15 days (never over the playing faceplate) with **`Support / Donate`**, **`Remind in 15 days`**, and **`Don't show again`** actions.
