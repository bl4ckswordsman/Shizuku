---
trigger: glob
globs: "manager/src/main/java/moe/shizuku/manager/**/*.kt, manager/src/main/AndroidManifest.xml, server/**/*.java"
description: Android 17 QPR1/QPR3 ADB settings, MANAGE_DEBUGGING, and local network compatibility invariants.
---

# Android 17 (SDK 37) Compatibility Rules

1. Never read `Settings.Global.ADB_ENABLED` directly to gate UI or startup; route all checks through `EnvironmentUtils.isAdbEnabled(context)`.
2. Never call `Settings.Global.putInt` or `putLong` directly on `adb_enabled`, `adb_wifi_enabled`, or `adb_allowed_connection_time`; route all writes through `AdbSettings.putGlobalIntBestEffort(...)` / `putGlobalLongBestEffort(...)` so Android 17 QPR3 `SecurityException(MANAGE_DEBUGGING)` is non-fatal.
3. On API 37+, wireless ADB mDNS discovery MUST guard on `ACCESS_LOCAL_NETWORK`, set `DiscoveryRequest.FLAG_NO_PICKER` when granted, and pass resolved host+port (never hardcoded `127.0.0.1`) to pairing clients.
4. Guard Android 17 behavior behind `Build.VERSION.SDK_INT >= 37` to preserve Android 16 and earlier compatibility.
5. Every Android 17 fix MUST add or update JVM unit tests under `manager/src/test/`.
