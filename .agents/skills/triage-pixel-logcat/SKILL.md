---
name: triage-pixel-logcat
description: Analyzes Android 17 Pixel logcat excerpts to diagnose Shizuku startup, pairing, mDNS, or Binder failures and map them to exact source files. Do NOT edit source code until diagnosis is confirmed.
---

# Triage Android 17 Pixel Logcat

1. **Classify the failure** from the provided logcat excerpt:
   - **`ADB_ENABLED` redaction:** False "USB debugging is not enabled" prompts -> check `EnvironmentUtils.isAdbEnabled` and callers (`StartWirelessAdbViewHolder.kt`, `AdbStarter.kt`, `SettingsHelper.kt`, `AdbStartWorker.kt`).
   - **`MANAGE_DEBUGGING` `SecurityException`:** Uncaught `SettingsProvider` denial on `adb_enabled`, `adb_wifi_enabled`, or `adb_allowed_connection_time` -> check `AdbSettings.kt` and callers (`ShizukuStateMachine.kt`, `AdbDialogFragment.kt`, `AdbStartWorker.kt`, `AdbStarter.kt`).
   - **`ACCESS_LOCAL_NETWORK` (`EPERM` / timeout):** Missing runtime grant on API 37+ -> check `AdbPairingTutorialActivity.kt` and `AdbMdns.kt`.
   - **`NsdManager` chooser or mDNS port miss:** Missing `DiscoveryRequest.FLAG_NO_PICKER` or `AdbMdns` `Log.w` failure codes (`onStartDiscoveryFailed`, `onResolveFailed`).
   - **`IPackageManager` / Binder mismatch:** Authorized apps or privileged server errors -> inspect `server/`.
2. **Present the diagnosis** and create a `/plan` artifact for user review before editing any source files.
