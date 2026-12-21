package moe.shizuku.manager.adb

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalNetworkPermissionTest {

    @Test
    fun `requiredPermission returns null below API 36`() {
        assertNull(LocalNetworkPermission.requiredPermission(35))
        assertNull(LocalNetworkPermission.requiredPermission(30))
    }

    @Test
    fun `requiredPermission returns NEARBY_WIFI_DEVICES on API 36`() {
        assertEquals(Manifest.permission.NEARBY_WIFI_DEVICES, LocalNetworkPermission.requiredPermission(36))
    }

    @Test
    fun `requiredPermission returns ACCESS_LOCAL_NETWORK on API 37 and above`() {
        assertEquals(LocalNetworkPermission.ACCESS_LOCAL_NETWORK, LocalNetworkPermission.requiredPermission(37))
        assertEquals(LocalNetworkPermission.ACCESS_LOCAL_NETWORK, LocalNetworkPermission.requiredPermission(38))
    }
}
