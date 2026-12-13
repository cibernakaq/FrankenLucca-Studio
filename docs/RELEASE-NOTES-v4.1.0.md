# FrankenLucca Studio `4.1.0` (`versionCode = 36`) Release Notes

**Release date:** 2026-12-13  
**Embedded Core:** **FrankenLucca Unleashed `v4.10`** (`NATIVE MC` `float32`, `32v / 8p` disableable per track, `69` curated engines across `8` families, `2,449` calibrated presets)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v4.10`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `4.1.0` — `STUDIO DECK` 6-Tab Workstation, `VOX PRO v2` & `HYPER8 v2`, `1024`-Step SEQ, `LINEAR MIDI` & Configurable Smart `MUTATE`

### 1. `STUDIO DECK` (`LAB` — 6 Signal-Flow Tabs + Mini-Scope & Collapsible Mini-Keyboard)
- **Unified Signal-Flow Architecture (`StudioDeckScreen.kt`):** Evolves `Sound Lab` into a structured 6-tab sound-design workstation (`1 · SRC / OSC`, `2 · FLT / EQ`, `3 · ENV`, `4 · MOD / LFO + XYZ`, `5 · FX / BUS`, `6 · MUTATE / SEQ / MIDI`), complete with a live header **`DeckMiniScope`**, **`T1..T8`** switcher, **`MANUAL`**, **`Q1..Q4` Quick Recall**, and a collapsible audition **`KEYS`** mini-keyboard.
- **Engine-Aware Deep Decks:** Dedicated adaptive editors inside `1 · SRC / OSC` for **`#52 VOX PRO v2`** (`AUTO-SATB`, 5 vocal registers, 7 consonant VOTs, 7 diphthongs, onset/release melismas, `74` presets), **`#55 HYPER8 v2`** (`96` waves, `7` mod modes, `ADAA2` FB, Dual Filter `FLT1` + ZDF `FLT2`, `13` `DAHDSR` envelopes, `3` LFOs incl. `STEP8`, `48` presets), **`#57 SEEDS`**, **`#61 VITALIS`**, **`#53 SURGE XT v2`**, and **`#56 VA PRO` / `JN-80`**, paired with live **`PARAM 8` (`KN1..KN8`)** sliders.

### 2. `1024`-Step Sequencer, `ARP -> STEP ×1..×8 / FILL` & `LINEAR MIDI TRACK PLAYER`
- **`1024`-Step Pattern Depth (`64` Pages × `16` Steps):** Doubles `Skiff` sequence capacity across all 8 tracks (`NSTEP = 1024`).
- **`ARP -> STEP` Multi-Copy (`ED_CRV op 70`):** Captures live arpeggiator phrases straight into `Skiff` steps with **`×1`, `×2`, `×3`, `×4`, `×8`, or `FILL`**, **`MODE: OVERWRITE` / `MODE: APPEND`**, and **`UNDO`**.
- **`LINEAR MIDI TRACK PLAYER` (`ED_CRV op 92`):** Import unlimited-length SMF Type 0 / Type 1 `.mid` files via SAF for sample-accurate Tempo/TimeSig playback with Sustain (`CC 64`) tracking, bar **`Seek`**, **`▶ PLAY` / `⏸ PAUSE` / `⏹ STOP`**, **`LOOP A-B`**, **16-source routing** (`T1..T8`, `GM BUS`, `OFF`, Mute/Solo/Transpose), and **`EXTRACT A–B -> STEP`** quantized bar extraction (`1/4`..`1/32`).

### 3. Configurable Smart `MUTATE` (`MutateConfigPopover`), `PRESET FX = AUTHENTIC` & Mod Wheel Non-Return
- **Configurable Smart `MUTATE` (`ED_CRV op 91`):** Long-press `MUTATE` or tap its **`⚙`** badge (or open Tab 6) to toggle **`8` target groups** (`OSC`, `FLT`, `ENV`, `MOD`, `FX`, `ARP`, `DEEP`, `SPACE`), dial **`5..100%` Intensity**, engage **`KEEP PLAYABLE` / `LOCK PITCH` / `LOCK FX`** guardrails, and use **`4`-step `UNDO`**, **`A/B` Compare**, and **`REVERT`**.
- **`PRESET FX = AUTHENTIC` & Zero-THD Audio QC v2 Parity:** Tab 5 exposes global **`PRESET FX`** (**`AUTHENTIC`** default / **`FULL`** / **`DRY`**, `ED_CRV op 88`). The embedded `libfm1core_frankenlucca.so` core delivers `v4.10`'s **Zero-THD Master Bus (`<= -0.5 dBTP` strictly linear)** and **`2,449` calibrated presets** (`grand_avg_rms = 0.1183`, poly `0.1673`, `0` saturations, `0` NaN, `0` clipping).
- **Hardware-Faithful Non-Return Mod Wheel Contract:** The touch Mod Wheel (`CC 1`) holds its position on finger release (no spring auto-return) and resets strictly on **`RST`**, **engine change**, or **preset change**.

---

## Verification (`4.1.0` / `versionCode = 36`)
- `:app:verifyVersions`: Synchronized (`versionName = 4.1.0`, `versionCode = 36`, paired core `v4.10`).
- **Signed Release APK (`FrankenLuccaStudio-4.1.0.apk`):** Packaged cleanly without `DEBUGGABLE` and paired with progressive Tutorials [`19a–21d`](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/19a-hyper8-foundations.md).
