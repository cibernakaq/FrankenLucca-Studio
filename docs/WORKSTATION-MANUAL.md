# FrankenLucca Studio Workstation Manual (`0.8.0`)

**FrankenLucca Studio** transforms an Android 10+ (`arm64-v8a`) tablet or phone and any budget 3+ octave USB or Bluetooth MIDI controller into a dedicated, multi-timbral 4-part synthesizer workstation paired with **FrankenLucca Unleashed (`v0.80`)**.

This manual covers every faceplate control, view mode, performance surface, MIDI controller profile, synthesis engine, Virtual Carts folder layout, core switching workflow, reset option, and stress benchmark in **FrankenLucca Studio `0.8.0`**.

---

## 1. Workstation Views (`WS | CTRL`) & Form Factors

FrankenLucca Studio adapts automatically to four form factors (`PAD_LANDSCAPE`, `PAD_PORTRAIT`, `PHONE_LANDSCAPE`, `PHONE_PORTRAIT`) and provides two interactive faceplate views toggled via the **`WS | CTRL`** pill (or a sideways background swipe):

- **`WS` (Workstation View):** The complete studio faceplate. Displays the centered `4:3` (`480×360`) LCD, 4 dedicated navigation knobs (`MASTER`, `SELECT`, `PRESETS`, `ALGORITHM`), 8 under-LCD parameter/macro knobs, the quick-navigation bar (`SEL`, `VAL`, `MST %`, `CMP`, `MOD`, `RST`), `< ENG | ENGINE | ENG >` engine switcher, `T1..T4` track buttons, performance triggers (`LATCH`, `TAP`, `MUTATE`, `UNDO`), full firmware console buttons, `OCT -/+`, left-side Pitch Bend & Modulation wheels, horizontal `RibbonStrip`, and the bottom performance bay with its **`KEYS | 2ROW | PADS | SKIFF`** switcher.
- **`CTRL` (Controls View):** A focused view with an enlarged `4:3` LCD, a swipeable 4-knob row (`MAIN` | `KN 1–4` | `MACROS`), and a swipeable bottom deck (`BUTTONS` | `KEYS`).

On tablet landscape (`PAD_LANDSCAPE`), the **`WS | CTRL`** pill sits directly above the **`KEYS | 2ROW | PADS | SKIFF`** surface switcher in the right-hand bay so you can switch layout density or performance surfaces without leaving your playing position.

| Workstation View (`WS`) | `4×4 RGB Pads` Pro (`PADS`) | Controls View (`CTRL`) |
| :---: | :---: | :---: |
| ![Workstation view](images/tablet_ws_home.png) | ![4x4 RGB Pads Pro](images/tablet_pads_4x4.png) | ![Controls view](images/tablet_ctrl_view.png) |

---

## 2. Faceplate Controls Reference

### Top Status Row
- **Link / Mode Chip:** Displays the active host mode (`Emulator`, `Linked`, or `In use`) with a live status dot.
- **Stereo VU & CPU Health Pill (`VuHealthPill`):** Displays dual-channel real-time output meters, overall CPU/core load percentage (`cpu%`), and audio underrun alerts. Tap the pill to view a live readout of CPU load, underruns, and active knob touch mode.
- **Sheet Grabber:** Tap or swipe down on the centered handle to open the pull-down **Controls / Firmware / MIDI & audio / Settings** sheet.
- **Knob Precision Pill (`1×` / `FINE` / `SFINE`):** Tap to cycle rotary precision (`1×`, `FINE`, `SFINE`); long-press to toggle directly between `1×` and `SFINE`.
- **Firmware Wordmark:** Shows the active core name (e.g., `FRANKENLUCCA`). Tap to jump straight to the **Firmware** page.

### `4:3` (`480×360`) Interactive LCD (`touch1`)
- Renders the paired core's native `480×360` (`4:3`) RGB565 framebuffer with nearest-neighbor integer pixel snapping and a `1.50×` default display scale (configurable across `1×`, `1.25×`, `1.50×`, `1.75×`, `2×` in **Settings › Display**).
- Supports direct `touch1` (`rfm1_touch`) canvas interaction: tap tabs, drag sliders, scrub waveforms, and select parameters directly on the LCD.
- An optional **Screen protector** toggle in the pull-down sheet renders a peelable protective film overlay in landscape layouts.

| Home & Quad-Track Mixer | Twin Filter & ADAA | Master & Insert FX Rack | Hold FX Performance |
| :---: | :---: | :---: | :---: |
| ![Home screen](images/fw_home.png) | ![Edit filter view](images/fw_edit_filter.png) | ![FX view](images/fw_fx.png) | ![Hold FX view](images/fw_hold_fx.png) |

### Always-Visible Navigation Knobs (`WorkstationNavKnobDeck`)
Positioned beside the LCD in `WS` view so core navigation remains available regardless of the under-LCD knob bank:
- **`MASTER`:** Global output level (`0..1023`). Also syncs with Ableton Move level and learned hardware pots (with soft-pickup indicator).
- **`SELECT`:** Navigates pages, lists, and parameter cursors.
- **`PRESETS`:** Browses presets, banks, engines, and values (`VAL`).
- **`ALGORITHM`:** Adjusts active engine mode, algorithm, or secondary macro parameter.

### Quick-Nav Bar (`WorkstationQuickNavBar`)
- **`SEL - / +`:** Single-detent stepping for `SELECT`.
- **`VAL - / +`:** Single-detent stepping for `PRESETS` / Value.
- **`MST %`:** Horizontal/vertical drag pill for `MASTER` level with live percentage readout.
- **`CMP` / `CMP A` / `CMP B` (`ED_CRV op 114`):** Hardware Compare A/B toggle. Tap once to capture Snapshot A; tap again to toggle between **`CMP A`** and **`CMP B`**; long-press at any time to capture a fresh Snapshot A.
- **`MOD` (`ED_CRV op 115`):** Opens the visual **`SMAT 40` Mod Matrix Grid** overlay for the active track (`T1..T4`). Highlights when active modulation slots are routed.
- **`RST` (`ED_CRV op 116`):**
  - **1-Tap `RST`:** Resets the active UI page's parameters (`Reset Page`).
  - **Long-Press `RST`:** Opens the **`RESET (TRACK T1..T4)`** modal with **`Reset Page`**, **`Reset Group`**, and **`Reset Track Sound`** options.

### 8 Under-LCD Knobs (`WorkstationParamDeck`) & `PARAM 8 | MACROS 1–8`
Directly below the `4:3` display sit 8 simultaneous rotary knobs controlled by the **`PARAM 8 | MACROS 1–8`** bank pill:

- **`PARAM 8` Bank:**
  - **`KN1..KN4` (Knobs 1–4):** Drive Row 1 synthesis parameters (`PanelKnob.KN`).
  - **`K5..K8` (Knobs 5–8):** Drive Row 2 synthesis parameters (`WorkstationSysEx.knobRow2`, `ED_CRV op 112`).
  - **Live Telemetry & Illuminated Bold LED Halos (`ED_CRV op 113`):** The workstation continuously polls and receives real-time 6-character parameter labels (`CUT`, `RES`, `ATK`, `1 LVL`, etc.) and normalized `0..127` ring positions for all 8 slots. Active synced labels render inside bold `KnobLabelBadge` pills framed by an illuminated LED halo (`glowRoundRect`) for immediate legibility in studio or stage lighting. Local touch gestures hold visual priority during active drags so rings never jitter.
- **`MACROS 1–8` Bank (`CC 56..63`):**
  - Dedicated real-time performance macros: **`TIMB`** (`CC 56`), **`ENV`** (`CC 57`), **`FILT`** (`CC 58`), **`CHAR`** (`CC 59`), **`MOTN`** (`CC 60`), **`SPAC`** (`CC 61`), **`DRIV`** (`CC 62`), and **`PTCH`** (`CC 63`).
  - Each macro encoder features a bipolar 12-o'clock LED ring and a slim latching **`M1..M8`** toggle button directly beneath (toggles `0` ↔ `127`).

**Knob Touch Modes & Precision (**Settings › Knobs**):**
- **`Relative`:** Vertical drag turns incrementally from the touch point.
- **`Direct`:** Tracks angular dial rotation around the knob center (or fast vertical sweep).
- **Two-Finger Precision Modifier:** Touch a second finger anywhere on screen while turning a knob to temporarily engage **`FINE`** (from `1×`) or **`SFINE`** (from `FINE`/`SFINE`).

### Engine Switcher, Track Routing (`T1..T4`), Performance & Console Strips
- **`< ENG | ENGINE | ENG >` (`WorkstationEngineSwitcher`):** Step backward or forward across all **61 synthesis engines**, or tap the center engine pill to open the 6-family **61-Engine Modal Picker**.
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

### Slimmed Pitch/Mod Wheels & Thickened `RibbonStrip`
- **Pitch Bend & Modulation Wheels (`PitchModWheels`):** Compact, ribbed touch wheels in the bottom-left bay. **`PB`** is spring-return 14-bit Pitch Bend (`-8192..+8191`, exact center `0x2000` with center-crossing haptic); **`MOD`** is a latched Modulation Wheel (`CC 1`, `0..127`).
- **Horizontal `RibbonStrip` (`WorkstationRibbonStrip`):** Sits directly above the bottom performance surface with expanded vertical height (`tall` mode on tablets) for expressive sliding. Tap the left mode pill to cycle four modes:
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

## 3. Bottom Performance Surfaces (`KEYS | 2ROW | PADS | SKIFF`)

Switch surfaces in one tap using the bottom-right **`KEYS | 2ROW | PADS | SKIFF`** pill or in **Settings › Keys**:

1. **`KEYS` — `Compact Test`:** Slim single-row audition keybed (`F3..G5` default, octave-shiftable `±2` octaves) with optional `HOLD` latch and `1–16` step numbers. Ideal when playing primarily from an external 3+ octave MIDI keyboard.
2. **`2ROW` — `2-Row 8-Oct`:** Dual stacked keyboard rows spanning **`C0..C8`** (`57` natural keys) with an interactive overview pan bar, `HOLD` latch, and adjustable horizontal zoom (**`8–28` natural keys per row** via pinch/header or **Settings › Keys › Keys per row**).
3. **`PADS` — `4×4 RGB Pads` Pro:** Velocity-sensitive (`56..127` by vertical strike position) 16-pad multi-touch matrix with **6 sub-modes** and **3 RGB LED styles** (`LED:RNB` Rainbow, `LED:FAM` Family, `LED:PLS` Beat Pulse):
   - **`SCALE` (`Scale & Chords`):** Top two rows play diatonic triads (`I..VIII`) with chord quality badges; bottom two rows play single scale notes. Tap the header pills to cycle **Root (`C..B`)**, **Scale (`Major`, `Minor`, `Dorian`, `Phrygian`, `Lydian`, `Mixolydian`, `Harm Min`, `Min Pent`)**, and **Octave (`1..5`)**.
   - **`DRUM` (`GM Drums`):** 16 GM percussion pads (`36 KICK`..`51 RIDE`). Toggle **`ACT`** (active track) vs **`CH 10`** channel routing, cycle beat-synced **Note Repeat (`RPT OFF`, `RPT 1/8`, `RPT 1/16`, `RPT 1/32`)**, and use built-in **Hi-Hat Choke** (`42` CHH / `44` PHH / `46` OHH automatically mute each other with **`HH CHK*`** feedback).
   - **`SMPL` (`Samples & SFZ`):** Top 8 pads trigger or save sample slots (`SMPL 1..8`, `CC 80..87` with **`SAVE`** arming); bottom 8 pads play `.sfz` multi-sample bank notes across **`BANK 1..4`** (MIDI notes `36..99`).
   - **`FX` (`Punch-In FX`):** 16 instant performance FX triggers (`RPT 1/8`, `RPT 1/16`, `RPT 1/32`, `REV+`, `LPF SWP`, `HPF SWP`, `TAPE STP`, `FREEZE`, `OCT UP`, `OCT DN`, `FLANGE`, `PHASER`, `RPT THR`, `ECH THR`, `VIBRATO`, `DIVE`) via `ED_CRV op 117`. Switch between **`MOM`** (momentary) and **`LATCH`**, and tap **`CLR FX`** to release all latched FX.
   - **`ARP` (`Arp Snaps & Favs`):** Top 8 pads recall/save Arp Snapshots (`CC 90`, `0..7` recall / `64..71` save when **`SAVE`** is armed); bottom 8 pads recall/save Waypoints Favs (`ED_CRV op 108` + `CC 80..87`).
   - **`WP` (`Waypoints Favs`):** Top 8 pads recall/save Waypoints Favs (`WP 1..8`); Row 3 captures or morphs Corners (`CRN A..D`); Row 4 sets Orbit LFO modes (`ORB OFF`, `CIRCLE`, `FIG 8`, `WANDER`).
4. **`SKIFF` — `16-Step Skiff`:** 16 illuminated sequencer step pads across 4 pages (**`PG 1..4`**, steps `1..64`) with live playhead LED sync and selectable **`STEP`**, **`TOUCH`** (`rfm1_touch` LCD footer sync), or **`MIDI`** dispatch modes.

**Keyboard Themes & Velocity (**Settings › Keys**):**
- Choose from 5 independent **`KeybedTheme`**s: **`Classic Ivory`** *(default)*, **`Match Chassis`**, **`Dark Obsidian`**, **`Warm Amber`**, and **`High Contrast`**.
- Toggle **Expressive touch velocity** (`36..127` vertical position mapping on keys; `56..127` on pads/skiff).

---

## 4. Controller Setup, 8 Auto-Detected Profiles & Learn Mode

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
| **Novation Launchkey MK4** (`37/49/61/Mini`) | `launchkey`, `lkmk4` | `CC 21..28` (Abs/Rel) | `CC 53..56` → `T1..T4` Vol; `CC 57..60` → Macros 1–4 | Ch10 Pads (`36..51`); `CC 104..107` → Arp Snaps; `CC 114..118` Transport |
| **Novation Launchpad X / Mini MK3** | `launchpad`, `lpx`, `lpminimk3` | — | `CC 21..28` → Macros 1–8 | `8×8` Grid (`11..88`); Ch10 Pads (`36..51`); `CC 19/29/39/49/59/69` Transport |
| **Arturia MiniLab 37 / MiniLab 3** | `minilab` | `CC 74, 71, 76, 77, 93, 18, 19, 16` (Abs/Rel) | `CC 82, 83, 85, 17` → `T1..T4` Vol | Ch10 Pads (`36..51`); Pitch/Mod strips; `CC 114..118` Transport |
| **Arturia KeyLab Essential MK3 / KeyStep 37** | `keylab`, `keystep` | KeyLab `CC 14..21` → `K1..K8`; KeyStep `CC 74, 71, 76, 77` → `K1..K4` | KeyLab `CC 23..30` → Macros 1–8 | Pitch/Mod/Sustain; `CC 114..118` Transport |
| **Akai MPK Mini MK3 / Plus / MPK249** | `mpk` | `CC 70..77` → `K1..K8` | — | Ch10 Pads (`36..51`); Pitch/Mod; `CC 114..118` Transport |
| **M-Audio Oxygen Pro 49 / Mini** | `oxygen` | `CC 71..78` → `K1..K8` | `CC 12..15` → `T1..T4` Vol; `CC 16..19` → Macros 1–4 | Ch10 Pads (`36..51`); `CC 114..118` Transport |
| **Nektar Impact LX49+ / LX61+** | `impact`, `nektar` | `CC 71..78` → `K1..K8` | `CC 12..15` / `41..44` → `T1..T4` Vol; `CC 16..19` / `45..48` → Macros | Ch10 Pads (`36..51`); `CC 114..118` Transport |
| **Generic Class-Compliant (`Generic CC`)** | Fallback | Auto-Learn ready | `CC 56..63` → Macros 1–8; `CC 80..83` / `CC 7` → `T1..T4` Vol | GM Notes, Pitch, Mod (`CC 1`), Sustain (`CC 64`), Panic (`CC 120`/`123`) |

> **Soft Pickup & Relative Encoders:** `ControllerTranslationState` supports soft-pickup (`PickupPending` prevents parameter jumps when switching banks or patches with absolute pots) and relative detent formats (`REL64`, `REL2C`, `RELSIGN`). Direct `CC 56..63` (Macros 1–8), `CC 80..83` (Track Volumes), and `CC 90` (`0..7` Arp Snapshots) also work across profiles.

### MIDI Learn Mode (`Knobs from MIDI › Learn`)
1. Open **MIDI & audio › Knobs from MIDI › Learn**. The sheet closes and outlines all 22 learnable faceplate controls (7 encoders, `MASTER`, 14 buttons).
2. Tap any outlined control on the faceplate, then move a knob, slider, or pad on your MIDI controller to bind it immediately (`midi-map.json`).
3. Tap **Forget** to clear bindings on the selected control, or **Done** to exit Learn Mode.
4. Fine-tune individual encoder polarity/scaling (`Absolute`, `Relative 64`, `Relative 2's comp`, `Relative sign`) via **MIDI & audio › How it turns**, toggle **Use learned knobs**, or adjust **Knob speed**.

### OMX-27 & Ableton Move
- **OMX-27 (`MIDI & audio › OMX-27`):** Tap **Connect my OMX-27** to drive its 27 RGB key LEDs, pots, encoder, and 128×32 OLED screen over USB MIDI.
- **Ableton Move (`Settings › Controllers › Ableton Move`):** Connect to an Ableton Move running Move Remote over Wi-Fi (`move.local`) as a bidirectional controller, screen/LED mirror, and sequencer.

---

## 5. Complete 61 Selectable Synthesis Engines

Tap `< ENG` / `ENG >` or open the center engine modal (`WorkstationEnginePickerOverlay`) to choose any of the **61 selectable FrankenLucca Unleashed engines** across 6 families:

| Family | Count | Selectable Engines (Name & Firmware ID) |
| :--- | :---: | :--- |
| **Analog & Bass** | 15 | `ANALOG` (0), `VA PRO` (56), `P5 REV4` (32), `P600` (48), `PROPHET` (24), `RODEO` (44), `MARE` (45), `JUNO` (26), `SEM` (41), `HADES` (42), `CS80` (18), `ACID` (28), **`BS-MONO`** (59), `SUPER` (20), `TRIO` (6) |
| **FM, PD & Organ** | 7 | `FM6` (12), `FMX` (46), `HYPER8` (55), `TONE` (31), `CZ` (27), `PHASE` (2), `WHEEL` (7) |
| **Wavetable, Hybrid & Ensemble** | 15 | `WAVE` (29), `DWAVE` (49), `SURGE` (53), **`VITALIS`** (61), `HYBRID` (47), `WSEQ` (17), `VECTOR` (22), `SEEDS` (57), `VPS` (15), `TERRAIN` (21), `STRINGS` (16), `ENSEMB` (43), `ADDTV` (33), `SID` (23), `LOFI` (3) |
| **Mutable & Physical** | 9 | `PLAITS` (35), `BRAIDS` (38), `ELEM` (36), `RINGS` (37), `BEADS` (39), `PL:LIT` (25), `PHYS` (9), `PHYS 2` (51), **`FRODHES`** (58) |
| **Sample, Granular & Vocal** | 12 | `SAMPLE` (4), `ADPCM` (14), `SLICE` (13), `GRAIN` (8), `STRETCH` (30), `GRNSM` (50), `VOICE` (5), `VOX PRO` (52), `VOX SING` (54), `DRONE` (19), **`GRIMM`** (60), `NOISE` (11) |
| **Drums & Percussion** | 3 | `DRUM` (10), `DRUM-X` (34), `HEX` (40) |

### Highlighted Engines

| `#61 VITALIS` — Spectral Warping Wavetable (256-pt IFFT) | `#58 FRODHES` — Physical-Modeling Electric Piano & Mallet | `#59 BS-MONO` — Mono/Paraphonic Bass & Acid + K-WASUB | `#60 GRIMM` — Dark Ambient / Ghost-Choir / Cavernous FDN |
| :---: | :---: | :---: | :---: |
| ![Vitalis screen](images/fw_vitalis.png) | ![Frodhes screen](images/fw_frodhes.png) | ![BS-Mono screen](images/fw_bsmono.png) | ![Grimm screen](images/fw_grimm.png) |

---

## 6. Virtual Carts & SAF Storage (`/sdcard/Documents/felucca_unleashed`)

FrankenLucca Studio maps Virtual Carts (`fs1`) to your shared Android Storage Access Framework (SAF) folder (`RemoteFM1/data/frankenlucca_unleashed/`, commonly rooted under `/sdcard/Documents/felucca_unleashed` or your chosen Documents directory via **Settings › Your data › Folder for backups…** or **Firmware › Data folder (RemoteFM1/)**).

```text
<Selected_Folder>/RemoteFM1/data/frankenlucca_unleashed/
  ├── presets/      <-- Surge XT banks (SX_*.u1p) & saved user presets (.u1p)
  ├── wavetables/   <-- Surge XT "vawt" multi-frame .wt wavetables (#49 DWAVE)
  ├── tunings/      <-- Scala .scl microtunings & .kbm keyboard maps
  ├── samples/      <-- User .wav samples & .sfz instruments (#50 GRNSM & SMPL pads)
  ├── text/         <-- User .txt singing phrases (#54 VOX SING)
  ├── projects/     <-- Saved .f11 projects
  ├── patterns/     <-- Saved .fpt patterns
  ├── songs/        <-- Saved .fsg song chains
  └── p600/         <-- Prophet-600 .syx patches
```

### Auto-Sync & Surge Data Pack
- Copy the extracted **Surge Data Pack** (`presets/*.u1p`, `wavetables/*.wt`, `tunings/*.scl` & `*.kbm`) into the corresponding folders above.
- At boot or whenever FrankenLucca Studio returns to the foreground, `fs1_sync` scans new files in the background with strict content/signature deduplication—avoiding duplicate wavetables or presets.
- To trigger a manual rescan while open, go to **`SAVE > FILES`** on the firmware LCD, pick **`PRST`** or **`WTAB`**, highlight **`* [SYNC ALL]`**, and press **`LOAD`**.

---

## 7. Hybrid Execution: Native ARM64 Multi-Core vs `.rfm1` Wasm3

In the **Firmware** sheet (**Status Row Wordmark** or **Sheet › Firmware**):

- **Native ARM64 Multi-Core (`libfm1core_frankenlucca.so`):** Listed at the top of the catalog (`CorePicker.ORDER` places `"frankenlucca"` first). Runs natively on `arm64-v8a` with the dedicated `fl_cpu2` pthread worker (`C1_ON` / `C1_RUN` / `C1_WAIT`, `SCHED_FIFO` or nice `-19`) for maximum polyphony (`32+` voices across heavy engines and full FX chains with zero xruns).
- **Imported `.rfm1` WebAssembly (`wasm3`):** Listed under **Imported** with `(imported)` in its title. Add any `.rfm1` build via **Firmware › Add firmware file…**, **Get more firmware**, or opening a `.rfm1` file from a file manager. Long-press an imported tile to delete it.
- **Switching Cores:** Tap any tile in **Firmware** to switch immediately between the native ARM64 core and an imported `.rfm1` core. Both share the same `rfm1-frankenlucca.bin` / `frankenlucca.bin` flash naming and **States / Safety copies** data model.

---

## 8. Reset Flows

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

## 9. Tablet Stress Benchmark & Audio Diagnostics

Open **Settings › Diagnostics › Tablet Stress Benchmark** and tap **Run** to execute a 5-stage live Oboe audio & DSP stress test (`TabletStressRunner`) against your active core:

1. **Stage 1 — `SEEDS / VA PRO · 8 Voices` (10 s):** 2 parts × 4 voices.
2. **Stage 2 — `SEEDS / VA PRO · 16 Voices` (10 s):** 4 parts × 4 voices.
3. **Stage 3 — `SEEDS / VA PRO · 32 Voices` (10 s):** 4 parts × 8 voices.
4. **Stage 4 — `4-Part Layer + INS1..3 + Reverb/FDN8` (10 s):** 24 voices across `FM6`, `SURGE`, `VA PRO`, and `SEEDS` with all 3 insert slots per track, `FDN8` reverb, and live Macro `CC 56..63` sweeps.
5. **Stage 5 — `Rapid SysEx Telemetry Storm` (10 s):** 24 voices + full FX chain under continuous 20 Hz `ED_CRV` telemetry, Row 2 knob, `SMAT 40` bulk read, and Compare A/B SysEx traffic.

Each stage reports `core_load_pct`, `core_avg_us`, `core_max_us`, `xruns`, `underruns`, and `buffer_size`, concluding with a **`safeMaxSummary`** and backend recommendation (`native_so` vs `wasm3`).

For detailed audio stream metrics, open **Settings › Diagnostics › Diagnostics** to inspect Oboe API/sharing/burst stats, `RFMAudioCtl` open/close counters, `PerfGuard` headroom, MIDI device logs, and link status.
