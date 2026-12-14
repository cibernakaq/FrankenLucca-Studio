---
description: Post-test deployment policy for physical Android test tablets (Release-only native host APK and companion Data Packs)
---

# Physical Test Tablet Deployment Policy

Whenever any work or `connectedDebugAndroidTest` run finishes on a connected physical test tablet (e.g., `OPD2514` / `1b0f0788`):

1. **Remove all `debug` and `.test` Android packages** (`org.frankenlucca.studio.test` and any `debug`-signed `org.frankenlucca.studio`) before ending the task so no `DEBUGGABLE` build remains installed.
2. **Install the signed Release APK** (`.\gradlew.bat releaseApk` -> `build/release/FrankenLuccaStudio-<versionName>.apk`) on the test tablet — which embeds the native `arm64-v8a` `fm1core_frankenlucca` float32 engine directly — and verify `dumpsys package org.frankenlucca.studio` shows the target `versionName` / `versionCode` without `DEBUGGABLE`.
3. **Push all companion Data Packs shipped with the bundle** (`felucca_unleashed-surge_data_pack.zip`, `felucca_unleashed-soundfont_pack.zip`, and any future sample/expansion packs or demo `.mid` files — no `.rfm1` cartridges) to `/sdcard/Documents/felucca_unleashed/` and `/sdcard/Download/` on the tablet without deleting user state folders (`States/`, `RemoteFM1/`), so manual testing always runs on the final Release stack.

# Manuals, Documentation & Showcase Website Sync Policy

1. **Plan Before Writing:** Outline structure, reading scope, and visual assets before editing manuals or tutorials.
2. **Concise, Engaging & Modular:** Write engaging, scannable prose focused on real current capabilities (zero internal batch/lot history). Keep each tutorial concise (~60–140 lines per part); when broad topics require depth, split them cleanly into ordered, cross-linked parts/chapters with clear progression and high-quality screenshots.
3. **Mandatory Docs & Website Sync on Every Core/Host Update:** Every core (`FrankenLucca`) or host (`FrankenLucca-Studio`) update **must** also update `README.md`, `docs/WORKSTATION-MANUAL.md`, `docs/RELEASE-NOTES-v<ver>.md`, **all** refreshed screenshots across every tablet surface (`tablet_ws_home.png`, `tablet_sound_lab.png`, `tablet_pads_4x4.png`, `tablet_vitalis_wt.png`, `tablet_studio_deck.png`) plus `web_demo_ws_studio.png`, `daw_gui_studio.png`, and `800×600` captures (zero stale prior-version PNGs left in `docs/images/*.png` or `Felucca Unleashed/site/assets/img/`), and the GitHub Pages website (`Felucca Unleashed/site/`).

# Paired Release Workflow Checklist (Core + Host)

Whenever cutting or publishing a release, **never stop after `git commit` / `git push`** — always update documentation + `site/`, publish **both** paired GitHub Releases together using `../Felucca Unleashed/tools/publish_releases.py`, and generate the promo flyers:

1. Update `README.md`, `docs/` manuals/tutorials/release notes, verified screenshots (`docs/images/`), and the `../Felucca Unleashed/site/` GitHub Pages showcase (`site/assets/img/` + `index.html`/`app.js`).
2. Ensure `../Felucca Unleashed/tools/sync_github_about.py --target all --sync-in-app` and `../Felucca Unleashed/tools/check_versions.py --target all` pass.
3. Build signed `.\gradlew.bat releaseApk` (`build/release/FrankenLuccaStudio-<versionName>.apk`) and commit/push `origin/main` in both repositories (`FrankenLucca-Studio` and `FrankenLucca`).
4. Run `python "../Felucca Unleashed/tools/publish_releases.py" --target all` to generate `.sha256` / `SHA256SUMS.txt`, tag both repos (`v<fw_ver>` and `v<host_ver>`), verify GitHub Pages (`https://cibernakaq.github.io/FrankenLucca/`), and create **both** GitHub Releases (`cibernakaq/FrankenLucca` and `cibernakaq/FrankenLucca-Studio`).
5. **Generate 4–5 Promo Flyers & Bilingual Social Copy (`EN` / `ES`):** Composite `4–5` updated `1080×1350` flyers using the latest screenshots and write `promo_flyers_and_social_copy.md` with platform-ready Reddit, Facebook, and WhatsApp/X posts in Spanish and English.

# Social Promo Flyers & Bilingual Copy Policy

Whenever publishing or updating either project (`FrankenLucca` or `FrankenLucca-Studio`):

1. **5 Structured High-Resolution Promo Flyers (`1080×1350` PNG — 3 Mature + 2 Release Highlights):** Generate a cohesive batch of **5** sharp promotional flyers (`1080×1350` portrait cards composited cleanly from real latest `800×600` firmware/DAW screenshots and tablet captures, saved in the conversation artifact `flyers/` folder and presented in a carousel using forward-slash `/` paths): **Flyers 1–3** present mature flagship capabilities and **Flyers 4–5** highlight the exact latest release breakthroughs.
2. **Feature Descriptions + Concise Bilingual Social Copy (`ES` & `EN`):** Deliver `promo_flyers_and_social_copy.md` with concise flyer descriptions plus ready-to-paste, attractive, persuasive social posts in **Spanish (`Español`)** and **English** (Reddit, Facebook, WhatsApp/X) pointing to `https://github.com/cibernakaq/FrankenLucca`, `https://github.com/cibernakaq/FrankenLucca-Studio`, and `https://cibernakaq.github.io/FrankenLucca/demo/`.

# Audio Loudness & RMS Balance Policy

Whenever any synthesis engine, preset, or audio DSP gain path is added or modified in `Felucca Unleashed`:

1. **Mandatory All-Engine RMS Audit:** Compile and run `../Felucca Unleashed/tests/test_all64_rms_audit.c` (linked against `build/host/mi_obj/mi_dsp.lib`) across all selectable engines (`NENG_SHOWN`) and all built-in presets.
2. **Mandatory Complex-Preset Melody & Polyphonic Stress Audit:** Compile and run `../Felucca Unleashed/tests/test_all_engines_melody_poly_audit.c` (linked against `build/host/mi_obj/mi_dsp.lib`) testing every engine (`0..NENG_SHOWN-1`) on `1–2` of its heaviest/most complex presets with a single-note legato melody + rapid staccato retriggers + 4-note chord + 6-note cluster + parameter sweep, asserting `0` NaNs, `0` clipping, balanced solo/poly RMS, and click-free sustain/sweep derivative stability.
3. **Loudness & Headroom Targets:** Every engine's average RMS must stay balanced within the `~0.10–0.28` target pocket (no engine `< 0.08` or `> 0.35` avg RMS), with `peak < 0.90`, `0` silent engines, `0` NaNs, and `0` clipping (`>= 0.98` / `> 32767`). Re-run affected engine unit tests after any gain adjustment.

# Pending Author External Setup (Permanent Reminder)

- `Polar.sh` (`https://polar.sh/cibernakaq`) returned HTTP `404` and `Ko-fi` (`https://ko-fi.com/cibernakaq`) returned HTTP `403`. The author/user still needs to create and verify those external creator accounts before uncommenting `.github/FUNDING.yml` and flipping `KOFI_ACTIVE` / `POLAR_ACTIVE` to `true` in `SupportCommunity.kt`.
