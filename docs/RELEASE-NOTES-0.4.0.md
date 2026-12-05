# RemoteFM1 for Android 0.4.0

Host release designed alongside **Felucca Unleashed v0.40** featuring native **`480×360` (4:3) widescreen `fb1`** rendering, tablet ergonomics, lower-latency LUT blitting, audio/CPU VU telemetry, and upgraded touch controls.

## What's New in 0.4.0
- **Native `480×360` (4:3) Widescreen `fb1` Support (`kFb1MaxH = 360`, `FB1_WIDE_W = 480`, `FB1_WIDE_H = 360`):**
  - Expanded 4:3 faceplate layouts (`aspect43`) tuned across Phone Portrait, Phone Landscape, Pad Portrait, and Pad Landscape.
  - Precomputed 64K RGB565 → RGBA8888 LUT (`lcdToRGBA`) for faster native framebuffer conversion.
- **Lock-Free Audio/CPU & Stereo VU Telemetry (`rfme_telemetry` / `nativeTelemetry`):**
  - Streams live peak L/R VU levels (`vu_peak_lr`), `cpuPct`, `underruns`, and `coreLoadPct`, paired with smooth `PerfGuard` animation recovery (`cleanWindows`) once audio load stabilizes.
- **Expressive Touch Controls (`MidiSettings`, `SheetPages`, `Keybed`, `Faceplate`):**
  - Added selectable **Touch mode** (`Relative` detents vs `Direct` angular/sweep) and **Precision** controls in Settings.
  - Added vertical **Expressive touch velocity** (`36..127`) across the on-screen touch keybed.
- **Preserved Hardware & Core Capabilities:**
  - Supports `touch1` direct canvas interaction, `.rfm1` fantasy CFW cores (`virtual: true`, `32 MiB`, `fs1` `/data/`, `ain1` audio-in), physical M-VAVE FM-1 USB/BLE link, skins, Ableton Move support, and all 6 built-in C++ cores (`ChoralRoot`, `Felucca`, `FIZZ`, `Saadet`, `Boardwalk`, `LOOM-8`).

## Install
1. Download `RemoteFM1-0.4.0.apk` on your Android phone or tablet (Android 10+ on `arm64-v8a`).
2. Allow your browser or file manager to install unknown apps if prompted.
3. Samsung devices: temporarily disable **Auto Blocker** while installing.
4. Installs over earlier releases (`v0.3.x`), preserving saved states, `/data/` cores, and settings (signed with certificate SHA-256 `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`).

## Recommended Paired Core
- **Felucca Unleashed `v0.40`** (`felucca_unleashed-0.40.rfm1`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v0.40
