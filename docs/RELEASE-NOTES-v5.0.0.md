# FrankenLucca Studio `5.0.0` (`versionCode = 37`) Release Notes

**Release date:** 2026-12-14  
**Embedded Core:** **FrankenLucca Unleashed `v5.00`** (`NATIVE MC` `float32`, `800×600` HD UI, `32v / 8p` disableable per track w/ `T5..T8` tap auto-enable, `69` curated engines across `8` families, `2,460` calibrated presets w/ `32`-char names)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v5.00`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `5.0.0` — `WS`-Only `1.50×` Faceplate, `DECK` Toggle, Edge-to-Edge 6-Tab Hardware Studio Deck, `800×600` HD LCD, `UserDspWasm` 3-ABI & Afro-Peruvian Percussion

### 1. Unified `WS`-Only Faceplate (`1.50×` Default Scale) & 1-Tap `DECK` Toggle
- **`WS`-Only Workstation Architecture:** Retires the legacy split `CTRL` view so the entire tablet canvas prioritizes the **Workstation (`WS`)** faceplate with a crisp **`1.50×` default display scale** (`DisplayScalePrefs.DEFAULT = 1.50f`, configurable `1×..2×`) filling the bay cleanly.
- **1-Tap `DECK` Toggle Beside `HIDE KB`:** Adds a dedicated **`DECK`** pill (`testTag("deck-toggle")`) directly beside `HIDE KB`, opening the **Edge-to-Edge 6-Tab Animated Hardware Studio Deck** (`1 · SRC / OSC`, `2 · FLT / EQ`, `3 · ENV`, `4 · MOD / LFO + XYZ`, `5 · FX / BUS`, `6 · MUTATE / SEQ / MIDI`) complete with live **`DeckMiniScope`** and collapsible audition **`KEYS`** mini-keyboard (`tablet_studio_deck.png`).
- **`T5..T8` Tap Auto-Enable:** Tapping any disabled track button (`T5..T8` inside the `4+4` banked track strip) automatically powers that track ON while keeping unused tracks at `0%` idle DSP cost.

### 2. Native `800×600` HD LCD & Diagnostics + 32-Char Long Preset Names
- **`800×600` (`4:3`) HD Framebuffer (`fb1`):** Renders the embedded `v5.00` core at native **`800×600` HD** with **Inter Tight HD fonts (`AF_S=16`, `AF_M=21`, `AF_L=38`)**, simultaneous **8-track `T1..T8` HOME console**, expanded dual-pane visualizers, **`800×600` Diagnostics live preview**, and **32-char readable long preset names** (`24`-char `UPNM` user presets).

### 3. Embedded `UserDspWasm` (`wasm3` v0.5.0) 3-ABI & Afro-Peruvian Physical Percussion
- **Unified `UserDspWasm` (`wasm3` v0.5.0) 3-ABI Runtime:** Auto-detects **Extended Felucca (`fl_dsp_*`)**, **Heavy / Plugdata (`hvcc`)**, and **Official Faust (`faust -lang wasm`, `1V`/`2V`/`4V`)** `.wasm` modules inside **Studio Deck › `DSP/AI`** with parity across Android, Core, and DAW plugins (`VST3`/`CLAP`/`LV2` w/ **Pure Native C++ Shared DAW GUI**).
- **Afro-Peruvian Physical Percussion (`#82 PLATE-2D` & `#10 DRUM` `AFROPR`):** Adds **`WOODBX`** (Peruvian Cajon box + *bordón* buzz) and **`RATTLE`** (*Quijada de Mula* jawbone buzz) + `8` presets on **`#82 PLATE-2D`**, plus the 8-lane **`AFROPR`** kit (`CAJON`, `BORDO`, `QUIJG`, `QUIJR`, `CAJIT`, `CHECO`, `CAMPA`, `ZAPAT` for *Festejo*, *Landó*, and *Marinera*) on **`#10 DRUM`**.

---

## Verification (`5.0.0` / `versionCode = 37`)
- `:app:verifyVersions`: Synchronized (`versionName = 5.0.0`, `versionCode = 37`, paired core `v5.00`).
- **UiControlsExhaustiveTest:** **`4/4` end-to-end instrumentation test suites passing** across `WS`-only faceplate, `1.50×` default display scale, `DECK` toggle, Edge-to-Edge 6-tab Studio Deck, `T5..T8` auto-enable, `MUTATE` configurator, `PADS`, `LINEAR MIDI`, and non-return Mod Wheel contract (`134/134` firmware UI parity checks passing with `ink=0, oob=0, ovl=0`).
- **Audio QC v5 (`test_audio_quality_master_qc --strict`):** **`69` engines**, **`2,460` audited presets**, **`0` sat/clip/NaN**, Zero-THD Master Bus (`<= -0.5 dBTP`).
- **Obsidian Hardware Cockpit Studio Deck:** Redesigns the full-bleed 6-tab Studio Deck (`1 · OSC` .. `6 · SEQ`, mirrored 1:1 in the C++ DAW plugin GUI) with matte Obsidian modules, subtle per-section color coding, 25-segment LED ring encoders, pitch-black OLED visualizers, hardware bar faders, and direct-touch Bode filter & DAHDSR envelope canvases (`tablet_studio_deck.png`, `tablet_sound_lab.png`).
- **Signed Release APK (`FrankenLuccaStudio-5.0.0.apk`):** Packaged cleanly without `DEBUGGABLE` and paired with refreshed `800×600` visual captures.
