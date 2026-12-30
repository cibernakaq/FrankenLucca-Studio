# FrankenLucca Studio `5.5.16` (`versionCode = 87`) — Hotfix: R8 Startup Crash (`WorkDatabase_Impl`)

Paired Core release: **[FrankenLucca Unleashed `v5.61`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.61)** (unchanged).

## Root Cause & Fix
- **Issue in `5.5.15`:** Under AGP 9.5.0 R8 Full Mode, `androidx.startup.InitializationProvider` -> `androidx.work.WorkManagerInitializer` crashed at launch before `MainActivity` started (`Failed to create an instance of class androidx.work.impl.WorkDatabase.canonicalName`).
  `androidx.work` / `androidx.room` are pulled transitively by `litert-npu-runtime-qualcomm`, and Room instantiates `WorkDatabase_Impl` reflectively via `canonicalName + "_Impl"`.
- **Fix (`app/proguard-rules.pro`):** Added explicit `-keep` rules for `androidx.work.impl.WorkDatabase`, `androidx.work.impl.WorkDatabase_Impl`, `* extends androidx.room.RoomDatabase`, `* extends androidx.work.ListenableWorker`, and `* extends androidx.startup.Initializer`.
- **Verified Live:** Reproduced the exact crash on a local `arm64-v8a` desktop AVD (`emulator-5556`) and confirmed `FrankenLuccaStudio-5.5.16.apk` boots cleanly and stays alive with zero fatal exceptions while keeping the full R8 size reduction (~22 MB).

## Direct Download
- **[FrankenLuccaStudio-5.5.16.apk](https://github.com/cibernakaq/FrankenLucca-Studio/releases/download/v5.5.16/FrankenLuccaStudio-5.5.16.apk)** (signed `arm64-v8a` Release APK + `.sha256`).
