package moe.shizuku.manager.utils

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.SystemProperties
import android.provider.Settings
import moe.shizuku.manager.ShizukuApplication
import moe.shizuku.manager.ShizukuSettings
import com.topjohnwu.superuser.Shell

private val appContext by lazy { ShizukuApplication.appContext }

object EnvironmentUtils {

    @JvmStatic
    fun isWatch(): Boolean {
        return (appContext.getSystemService(UiModeManager::class.java).currentModeType
                == Configuration.UI_MODE_TYPE_WATCH)
    }

    @JvmStatic
    fun isTelevision(): Boolean {
        return (appContext.getSystemService(UiModeManager::class.java).currentModeType
                == Configuration.UI_MODE_TYPE_TELEVISION ||
                appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK))
    }

    fun isTlsSupported(): Boolean {
        return if (isTelevision())
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            else Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }

    fun isWifiRequired(): Boolean {
        return (getAdbTcpPort() <= 0 || !ShizukuSettings.getTcpMode())
    }

    fun isRooted(): Boolean {
        return Shell.getShell().isRoot
    }

    fun getAdbTcpPort(): Int {
        var port = SystemProperties.getInt("service.adb.tcp.port", -1)
        if (port == -1) port = SystemProperties.getInt("persist.adb.tcp.port", -1)
        if (port == -1 && isTelevision() && !isTlsSupported()) port = ShizukuSettings.getTcpPort()
        return port
    }

    /**
     * On Android 17 (API 37+), Settings.Global.ADB_ENABLED carries
     * @Readable(redactedValue = "0") and returns 0 to third-party apps regardless
     * of actual USB debugging state. Treat a 0 read on API 37+ as unknown/assumed-enabled
     * so wireless startup and TCP cleanup are never falsely blocked.
     */
    fun isAdbEnabled(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
        reader: (Context) -> Int = { ctx ->
            Settings.Global.getInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0)
        }
    ): Boolean {
        val raw = reader(context)
        if (raw != 0) return true
        return sdkInt >= 37
    }

    /**
     * adb_wifi_enabled is not redacted on Android 17 QPR1/QPR3 and remains a reliable
     * positive signal for Wireless Debugging availability.
     */
    fun isAdbWifiEnabled(context: Context): Boolean {
        return Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1
    }
}
