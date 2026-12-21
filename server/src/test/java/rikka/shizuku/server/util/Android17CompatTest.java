package rikka.shizuku.server.util;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.IInterface;

import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class Android17CompatTest {

    @Before
    public void setUp() {
        Android17Compat.clearMethodCacheForTesting();
    }

    @Test
    public void packageInfoFallback_supports3ArgAnd4ArgDeviceId() {
        PackageInfo expected3 = new PackageInfo();
        Object pm3 = new Object() {
            @SuppressWarnings("unused")
            public PackageInfo getPackageInfo(String pkg, long flags, int userId) {
                assertEquals("com.example.app", pkg);
                assertEquals(123L, flags);
                assertEquals(10, userId);
                return expected3;
            }
        };
        assertSame(expected3, Android17Compat.invokePackageInfoFallback(pm3, "com.example.app", 123L, 10));

        PackageInfo expected4 = new PackageInfo();
        Object pm4 = new Object() {
            @SuppressWarnings("unused")
            public PackageInfo getPackageInfo(String pkg, long flags, int deviceId, int userId) {
                assertEquals("com.example.app", pkg);
                assertEquals(123L, flags);
                assertEquals(0, deviceId);
                assertEquals(10, userId);
                return expected4;
            }
        };
        assertSame(expected4, Android17Compat.invokePackageInfoFallback(pm4, "com.example.app", 123L, 10));
    }

    @Test
    public void applicationInfoFallback_supports4ArgDeviceId() {
        ApplicationInfo expected = new ApplicationInfo();
        Object pm = new Object() {
            @SuppressWarnings("unused")
            public ApplicationInfo getApplicationInfo(String pkg, long flags, int deviceId, int userId) {
                assertEquals("com.example.app", pkg);
                assertEquals(0, deviceId);
                assertEquals(0, userId);
                return expected;
            }
        };
        assertSame(expected, Android17Compat.invokeApplicationInfoFallback(pm, "com.example.app", 0L, 0));
    }

    @Test
    public void grantRuntimePermissionFallback_supportsIntAndPersistentStringDeviceIdAndCaller() {
        AtomicBoolean called = new AtomicBoolean(false);
        Object permInt = new Object() {
            @SuppressWarnings("unused")
            public void grantRuntimePermission(String pkg, String perm, int deviceId, int userId) {
                assertEquals(0, deviceId);
                assertEquals(10, userId);
                called.set(true);
            }
        };
        assertTrue(Android17Compat.invokeGrantRuntimePermissionFallback(permInt, "pkg", "perm", 10));
        assertTrue(called.get());

        called.set(false);
        Object permStrCaller = new Object() {
            @SuppressWarnings("unused")
            public void grantRuntimePermission(String pkg, String perm, String persistentDeviceId, int userId, String caller) {
                assertEquals("default:0", persistentDeviceId);
                assertEquals(0, userId);
                assertEquals("shizuku", caller);
                called.set(true);
            }
        };
        assertTrue(Android17Compat.invokeGrantRuntimePermissionFallback(permStrCaller, "pkg", "perm", 0));
        assertTrue(called.get());
    }

    @Test
    public void revokeRuntimePermissionFallback_supports5ArgPersistentDeviceIdAndCaller() {
        AtomicBoolean called = new AtomicBoolean(false);
        Object permMgr = new Object() {
            @SuppressWarnings("unused")
            public void revokeRuntimePermission(String pkg, String perm, String persistentDeviceId, int userId, String caller) {
                assertEquals("default:0", persistentDeviceId);
                assertEquals(10, userId);
                assertEquals("shizuku", caller);
                called.set(true);
            }
        };
        assertTrue(Android17Compat.invokeRevokeRuntimePermissionFallback(permMgr, "pkg", "perm", 10));
        assertTrue(called.get());
    }

    @Test
    public void checkPermissionForPackageFallback_supportsPermFirstAndPkgFirst() {
        Object permMgr = new Object() {
            @SuppressWarnings("unused")
            public int checkPermission(String pkg, String perm, String persistentDeviceId, int userId) {
                if ("com.example.app".equals(pkg) && "android.permission.TEST".equals(perm)
                        && "default:0".equals(persistentDeviceId) && userId == 0) {
                    return PackageManager.PERMISSION_GRANTED;
                }
                return PackageManager.PERMISSION_DENIED;
            }
        };
        assertEquals(
                PackageManager.PERMISSION_GRANTED,
                Android17Compat.invokeCheckPermissionForPackageFallback(
                        permMgr, "android.permission.TEST", "com.example.app", 0));
    }

    @Test
    public void checkPermissionForUidFallback_fallsBackToPackageManagerCheckUidPermission() {
        Object pkgMgr = new Object() {
            @SuppressWarnings("unused")
            public int checkUidPermission(String perm, int uid) {
                assertEquals("android.permission.TEST", perm);
                assertEquals(10123, uid);
                return PackageManager.PERMISSION_GRANTED;
            }
        };
        assertEquals(
                PackageManager.PERMISSION_GRANTED,
                Android17Compat.invokeCheckPermissionForUidFallback(null, pkgMgr, "android.permission.TEST", 10123));
    }

    @Test
    public void securityExceptionStopsRetryingOtherOverloads() {
        AtomicInteger calls = new AtomicInteger(0);
        Object permMgr = new Object() {
            @SuppressWarnings("unused")
            public void grantRuntimePermission(String pkg, String perm, int deviceId, int userId) {
                calls.incrementAndGet();
                throw new SecurityException("denied by platform");
            }

            @SuppressWarnings("unused")
            public void grantRuntimePermission(String pkg, String perm, String persistentDeviceId, int userId) {
                calls.incrementAndGet();
            }
        };
        assertFalse(Android17Compat.invokeGrantRuntimePermissionFallback(permMgr, "pkg", "perm", 0));
        assertEquals(1, calls.get());
    }

    @Test
    public void isAliveChecksBinderLiveness() {
        assertFalse(Android17Compat.isAlive(null));
        assertTrue(Android17Compat.isAlive(new Object()));
        assertTrue(Android17Compat.isAlive(fakeInterface(true)));
        assertFalse(Android17Compat.isAlive(fakeInterface(false)));
    }

    private static IInterface fakeInterface(boolean alive) {
        IBinder binder = (IBinder) Proxy.newProxyInstance(
                IBinder.class.getClassLoader(),
                new Class<?>[]{IBinder.class},
                (InvocationHandler) (proxy, method, args) -> {
                    if ("isBinderAlive".equals(method.getName())) {
                        return alive;
                    }
                    return null;
                });
        return () -> binder;
    }
}
