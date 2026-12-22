---
name: implement-a17-patch
description: Implements and verifies an Android 17 QPR compatibility fix on a feature branch, adds unit tests, builds a debug APK, checks manifest invariants, and opens a Conventional Commit PR. Do NOT use for cutting releases or editing signing secrets.
---

# Implement Android 17 Compatibility Patch

1. **Create a feature branch** from updated `master`:
   - `git fetch origin master && git checkout -b fix/a17-<topic> origin/master`
2. **Read target files** carefully before editing. Follow `.agents/rules/android17-compat.md`:
   - Use `EnvironmentUtils.isAdbEnabled(context)` instead of raw `Settings.Global.ADB_ENABLED` reads.
   - Use `AdbSettings.putGlobalIntBestEffort` / `putGlobalLongBestEffort` instead of raw `Settings.Global.putInt` / `putLong` on ADB keys.
   - On API 37+, guard mDNS discovery on `ACCESS_LOCAL_NETWORK`, use `DiscoveryRequest.FLAG_NO_PICKER`, and propagate resolved host + port.
   - Guard API 37+ behavior behind `Build.VERSION.SDK_INT >= 37`.
3. **Add or update JVM unit tests** under `manager/src/test/java/moe/shizuku/manager/`.
4. **Verify locally**:
   - `./gradlew :manager:testDebugUnitTest :manager:assembleDebug --stacktrace`
   - Confirm `git status` has no untracked keystores or `signing.properties`.
5. **Commit & open PR**:
   - Commit with Conventional Commits (`fix(a17): ...`, `test(adb): ...`).
   - Push the feature branch and open a PR with `gh pr create`. Only push directly to `master` when explicitly requested by the repo owner.
