package moe.shizuku.manager.adb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.ActivityCompat
import moe.shizuku.manager.R
import rikka.core.content.asActivity

/**
 * Runtime permission helper for local-network mDNS discovery on Android 16 (API 36) and
 * Android 17+ (API 37+).
 *
 * Adapted from rlaksana/Shizuku@a38b46ea82 and thejaustin/ShizukuPlus@ddbf16257f (Apache-2.0).
 */
object LocalNetworkPermission {

    const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    private const val REQUEST_CODE = 0xA17

    fun requiredPermission(sdkInt: Int = Build.VERSION.SDK_INT): String? = when {
        sdkInt >= 37 -> ACCESS_LOCAL_NETWORK
        sdkInt == 36 -> Manifest.permission.NEARBY_WIFI_DEVICES
        else -> null
    }

    fun isGranted(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        val permission = requiredPermission(sdkInt) ?: return true
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Android 17 enforces ACCESS_LOCAL_NETWORK on apps targeting SDK 37+.
     * Android 16's gate was opt-in and apps targeting below 37 are implicitly granted access.
     */
    fun isEnforcedForMdns(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= 37 && context.applicationInfo.targetSdkVersion >= 37

    fun ensure(context: Context): Boolean {
        val permission = requiredPermission() ?: return true
        if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            return true
        }
        runCatching {
            ActivityCompat.requestPermissions(context.asActivity(), arrayOf(permission), REQUEST_CODE)
        }
        Toast.makeText(context, R.string.local_network_permission_rationale, Toast.LENGTH_LONG).show()
        return false
    }
}
