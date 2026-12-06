# FrankenLucca Studio 1.1.1

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release paired with **FrankenLucca Unleashed `v1.11`** (`libfm1core_frankenlucca.so` adaptive ARM64 multi-core, `.rfm1` WebAssembly, and native **VST3 / CLAP / LV2** DAW plugins). Version `1.1.1` (`versionCode = 18`) brings full **`#56 VA PRO` Tri-VCO** `Sound Lab` control (`ED_CRV op 106 sub 4/5`), expands the synchronized preset catalog to **1,929 built-in browsable presets** across **64 selectable engines**, introduces **3 hardware-inspired chassis themes** led by the new **`Stellar Freak`** default, and links the online **[Manuals & Tutorials Hub (`#docs`)](https://cibernakaq.github.io/Felucca-Unleashed/#docs)**.

## What's New in 1.1.1

### 1. `#56 VA PRO` Tri-VCO Parity & `Sound Lab` Panel (`ED_CRV op 106 sub 4/5`)
- **`VA PRO TRI-VCO` Card (`SoundLabV100Panels.kt`):** Auto-expands inside **`Sound Lab › JN-80`** whenever `#56 VA PRO` is active (or toggle anytime via `#56 · EXPAND`), exposing:
  - `Link VCO2 to SHAPE` and independent `VCO2 Shape` (`TRI -> SAW -> PLS`)
  - `VCO3 Mode` (`FREE`, `SUB -1`, `SUB -2`), `VCO3 Shape`, `VCO3 Semi` (`-24..+24 st`), `VCO3 Detune`, and `VCO3 Level`
  - Simultaneous `Noise Level` (`0..127`) and bipolar `Cross Mod` (`OFF`, `FM`, `RM`)
- **`1,929` Built-In Browsable Presets:** Includes all **36 `#56 VA PRO` presets** (`24` classic + `12` Tri-VCO patches: `TRIVCO BS`, `TRI CHORD`, `SYNC SUB`, `TRI DETUN`, `RING WDF`, `K35 TRIO`, `MINI 3X`, `OB TRIAD`, `DIODE 3X`, `SUB+AIR`, `5TH BRAS`, `WDF 3OSC`).

### 2. Hardware-Inspired Chassis Themes (`tokens.json` / `Theme.kt`)
- **`Stellar Freak` *(new default)*:** Matte charcoal faceplate (`#17191D`) with signal orange pointers (`#FF7028`) and cyan LEDs (`#2CE6FF`), paired with firmware palette **`FREAK`**.
- **`Leviathan Teal`:** Deep titanium-slate chassis (`#1A262B`) with luminous turquoise (`#24E8D8`) and amber (`#FFB636`) LEDs, paired with firmware palette **`LEVIA`**.
- **`Titanium MK2`:** Medium satin gray faceplate (`#828A96`) with deep slate wells (`#181C22`) and amber/silver accents (`#FF7224` / `#FFA82B`), paired with firmware palette **`TITAN`**.
- All existing themes (`Dark Slate`, `Warm Graphite`, `Nocturne Ash`, `Tangerine`, `Midnight`, `Mint`, `Lilac`, `Cream`, `Studio Gray`, `High Contrast Dark`, `High Contrast Light`) remain available in **Settings › Theme**.

### 3. Online Manuals & Tutorials Hub (`#docs`)
- Linked from `README.md` and `WORKSTATION-MANUAL.md`: **[`https://cibernakaq.github.io/Felucca-Unleashed/#docs`](https://cibernakaq.github.io/Felucca-Unleashed/#docs)** organizes all core manuals, Tutorials `01..09`, Cookbook `00..06`, and Android/DAW docs in one filterable hub.

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v1.11`** (`frankenlucca_unleashed-1.11.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, and `felucca_unleashed-surge_data_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v1.11
- `frankenlucca_unleashed-1.11.rfm1` (`4,487,917` bytes) SHA-256: `D51234F6860352F4ACDD138D18BDB07D3BD60851DD39ECEAF8C32C17F46ED388`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `AD39EA0E780A4870950C0A45890E3DC246C98BBC63412D2AD46440BD7ACC47BD`

## Install

1. Download **`FrankenLuccaStudio-1.1.1.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-1.1.1.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-1.1.1.apk` (or `certutil -hashfile FrankenLuccaStudio-1.1.1.apk SHA256` on Windows)
   - `FrankenLuccaStudio-1.1.1.apk` (`31,949,494` bytes) SHA-256: `9B3CEC3FC5E21A393AAE5AA254A4815958BD90430792BE397A59FD0AFBEFA685`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`1.1.1`)

- **Version Guard (`app/build.gradle.kts`, `versions.lock.json`):** `versionCode = 18`, `versionName = "1.1.1"`, paired core `felucca_unleashed = "1.11"`.
