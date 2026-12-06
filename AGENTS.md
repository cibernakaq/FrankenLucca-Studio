---
description: Post-test deployment policy for physical Android test tablets (Release-only host APK, firmware .rfm1, and companion packs)
---

# Physical Test Tablet Deployment Policy

Whenever any work or `connectedDebugAndroidTest` run finishes on a connected physical test tablet (e.g., `OPD2514` / `1b0f0788`):

1. **Remove all `debug` and `.test` Android packages** (`org.frankenlucca.studio.test` and any `debug`-signed `org.frankenlucca.studio`) before ending the task so no `DEBUGGABLE` build remains installed.
2. **Install the signed Release APK** (`.\gradlew.bat releaseApk` -> `build/release/FrankenLuccaStudio-<versionName>.apk`) on the test tablet and verify `dumpsys package org.frankenlucca.studio` shows the target `versionName` / `versionCode` without `DEBUGGABLE`.
3. **Push the latest Release `.rfm1` firmware AND all companion packages shipped with the firmware** (such as `frankenlucca_unleashed-<version>.rfm1`, `felucca_unleashed-surge_data_pack.zip`, and any future sample/expansion packs) to both `/sdcard/Documents/felucca_unleashed/` and `/sdcard/Download/` on the tablet without deleting user state folders (`States/`, `RemoteFM1/`), so manual testing always runs on the final Release stack.
