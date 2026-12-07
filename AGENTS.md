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
3. **Mandatory Docs & Website Sync on Every Firmware/Host Update:** Every firmware (`Felucca-Unleashed`) or host (`RemoteFM1Android`) update **must** also update `README.md`, `docs/WORKSTATION-MANUAL.md`, `docs/RELEASE-NOTES-v<ver>.md`, refreshed screenshots (`docs/images/*.png` mirrored to `Felucca Unleashed/site/assets/img/`), and the GitHub Pages website (`Felucca Unleashed/site/`).

# Paired Release Workflow Checklist (Firmware + Host)

Whenever cutting or publishing a release, **never stop after `git commit` / `git push`** — always update documentation + `site/` and publish **both** paired GitHub Releases together using `../Felucca Unleashed/tools/publish_releases.py`:

1. Update `README.md`, `docs/` manuals/tutorials/release notes, verified screenshots (`docs/images/`), and the `../Felucca Unleashed/site/` GitHub Pages showcase (`site/assets/img/` + `index.html`/`app.js`).
2. Ensure `../Felucca Unleashed/tools/sync_github_about.py --target all --sync-in-app` and `../Felucca Unleashed/tools/check_versions.py --target all` pass.
3. Build signed `.\gradlew.bat releaseApk` (`build/release/FrankenLuccaStudio-<versionName>.apk`) and commit/push `origin/main` in both repositories (`RemoteFM1Android` and `Felucca-Unleashed`).
4. Run `python "../Felucca Unleashed/tools/publish_releases.py" --target all` to generate `.sha256` / `SHA256SUMS.txt`, tag both repos (`v<fw_ver>` and `v<host_ver>`), verify GitHub Pages, and create **both** GitHub Releases (`cibernakaq/Felucca-Unleashed` and `cibernakaq/RemoteFM1Android`).

# Audio Loudness & RMS Balance Policy

Whenever any synthesis engine, preset, or audio DSP gain path is added or modified in `Felucca Unleashed`:

1. **Mandatory 64-Engine RMS Audit:** Compile and run `../Felucca Unleashed/tests/test_all64_rms_audit.c` (linked against `build/host/mi_obj/mi_dsp.lib`) across all `64` selectable engines (`NENG_SHOWN`) and all `1,929+` built-in presets.
2. **Loudness & Headroom Targets:** Every engine's average RMS must stay balanced within the `~0.10–0.28` target pocket (no engine `< 0.08` or `> 0.35` avg RMS), with `peak < 0.90`, `0` silent engines, `0` NaNs, and `0` clipping (`>= 0.98` / `> 32767`). Re-run affected engine unit tests after any gain adjustment.

# Pending Author External Setup (Permanent Reminder)

- `Polar.sh` (`https://polar.sh/cibernakaq`) returned HTTP `404` and `Ko-fi` (`https://ko-fi.com/cibernakaq`) returned HTTP `403`. The author/user still needs to create and verify those external creator accounts before uncommenting `.github/FUNDING.yml` and flipping `KOFI_ACTIVE` / `POLAR_ACTIVE` to `true` in `SupportCommunity.kt`.
