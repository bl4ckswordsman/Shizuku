package moe.shizuku.manager.adb

import android.content.ContentResolver
import android.provider.Settings
import android.util.Log

object AdbSettings {
    private const val TAG = "ShizukuAdbSettings"
    const val KEY_ADB_ENABLED = Settings.Global.ADB_ENABLED
    const val KEY_ADB_WIFI_ENABLED = "adb_wifi_enabled"
    const val KEY_ADB_ALLOWED_CONNECTION_TIME = "adb_allowed_connection_time"

    sealed class WriteResult {
        data object Written : WriteResult()
        data class PermissionDenied(val error: SecurityException) : WriteResult()
        data class Failed(val error: Throwable) : WriteResult()
    }

    /**
     * Best-effort write to Settings.Global. On Android 17 QPR3+, mutating ADB settings
     * throws SecurityException requiring signature|privileged MANAGE_DEBUGGING even when
     * WRITE_SECURE_SETTINGS is held. Callers must treat PermissionDenied as non-fatal
     * and proceed against any already-enabled debugging transport.
     */
    fun putGlobalIntBestEffort(
        resolver: ContentResolver,
        key: String,
        value: Int,
        writer: (ContentResolver, String, Int) -> Boolean = Settings.Global::putInt
    ): WriteResult {
        return try {
            writer(resolver, key, value)
            WriteResult.Written
        } catch (e: SecurityException) {
            Log.w(TAG, "Global setting write denied for $key=$value (likely A17 QPR3 MANAGE_DEBUGGING): ${e.message}")
            WriteResult.PermissionDenied(e)
        } catch (t: Throwable) {
            Log.w(TAG, "Global setting write failed for $key=$value: ${t.message}")
            WriteResult.Failed(t)
        }
    }

    fun putGlobalLongBestEffort(
        resolver: ContentResolver,
        key: String,
        value: Long,
        writer: (ContentResolver, String, Long) -> Boolean = Settings.Global::putLong
    ): WriteResult {
        return try {
            writer(resolver, key, value)
            WriteResult.Written
        } catch (e: SecurityException) {
            Log.w(TAG, "Global long setting write denied for $key=$value (likely A17 QPR3 MANAGE_DEBUGGING): ${e.message}")
            WriteResult.PermissionDenied(e)
        } catch (t: Throwable) {
            Log.w(TAG, "Global long setting write failed for $key=$value: ${t.message}")
            WriteResult.Failed(t)
        }
    }

    fun tryEnableAdb(resolver: ContentResolver): WriteResult =
        putGlobalIntBestEffort(resolver, KEY_ADB_ENABLED, 1)

    fun tryDisableAdb(resolver: ContentResolver): WriteResult =
        putGlobalIntBestEffort(resolver, KEY_ADB_ENABLED, 0)

    fun trySetAdbWifiEnabled(resolver: ContentResolver, enabled: Boolean): WriteResult =
        putGlobalIntBestEffort(resolver, KEY_ADB_WIFI_ENABLED, if (enabled) 1 else 0)

    fun tryResetAdbAllowedConnectionTime(resolver: ContentResolver): WriteResult =
        putGlobalLongBestEffort(resolver, KEY_ADB_ALLOWED_CONNECTION_TIME, 0L)
}
