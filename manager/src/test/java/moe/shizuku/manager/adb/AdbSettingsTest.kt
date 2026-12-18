package moe.shizuku.manager.adb

import android.content.ContentResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbSettingsTest {

    private val dummyResolver: ContentResolver = object : ContentResolver(null) {}

    @Test
    fun `putGlobalIntBestEffort returns Written on success`() {
        val result = AdbSettings.putGlobalIntBestEffort(
            resolver = dummyResolver,
            key = AdbSettings.KEY_ADB_WIFI_ENABLED,
            value = 1,
            writer = { _, _, _ -> true }
        )
        assertEquals(AdbSettings.WriteResult.Written, result)
    }

    @Test
    fun `putGlobalIntBestEffort catches MANAGE_DEBUGGING SecurityException without throwing`() {
        val result = AdbSettings.putGlobalIntBestEffort(
            resolver = dummyResolver,
            key = AdbSettings.KEY_ADB_WIFI_ENABLED,
            value = 1,
            writer = { _, _, _ ->
                throw SecurityException("Permission denial, must have one of: [android.permission.MANAGE_DEBUGGING]")
            }
        )
        assertTrue(result is AdbSettings.WriteResult.PermissionDenied)
    }

    @Test
    fun `putGlobalLongBestEffort catches MANAGE_DEBUGGING SecurityException without throwing`() {
        val result = AdbSettings.putGlobalLongBestEffort(
            resolver = dummyResolver,
            key = AdbSettings.KEY_ADB_ALLOWED_CONNECTION_TIME,
            value = 0L,
            writer = { _, _, _ ->
                throw SecurityException("Permission denial, must have one of: [android.permission.MANAGE_DEBUGGING]")
            }
        )
        assertTrue(result is AdbSettings.WriteResult.PermissionDenied)
    }
}
