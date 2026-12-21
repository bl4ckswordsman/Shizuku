package rikka.shizuku.server.util;

import android.content.pm.ApplicationInfo;
import android.content.pm.IPackageManager;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.IInterface;
import android.os.RemoteException;
import android.permission.IPermissionManager;
import android.util.Log;

import androidx.annotation.VisibleForTesting;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import rikka.hidden.compat.PackageManagerApis;
import rikka.hidden.compat.PermissionManagerApis;
import rikka.hidden.compat.util.SystemServiceBinder;

/**
 * Compatibility layer for hidden IPackageManager and IPermissionManager calls whose
 * signatures changed on Android 17 (API 37).
 *
 * <p>Adapted from wanam/Shizuku@2ee4097f33 and rlaksana/Shizuku@e7e83b7f09 (Apache-2.0),
 * using {@link SystemServiceBinder} as in thejaustin/ShizukuPlus@fb8d665857 (Apache-2.0)
 * so calls route through {@code ShizukuBinderWrapper} in the manager process and directly
 * through {@code ServiceManager} in the server process.
 */
public class Android17Compat {

    private static final String TAG = "ShizukuAndroid17Compat";
    private static final int DEVICE_ID_DEFAULT = 0;

    /**
     * Persistent device ID for "this device" (VirtualDeviceManager.PERSISTENT_DEVICE_ID_DEFAULT).
     */
    private static final String DEVICE_ID_DEFAULT_STRING = "default:" + DEVICE_ID_DEFAULT;
    private static final String CALLER = "shizuku";

    private static final String I_PACKAGE_MANAGER = "android.content.pm.IPackageManager";
    private static final String I_PERMISSION_MANAGER = "android.permission.IPermissionManager";

    private static volatile SystemServiceBinder<IPackageManager> sPackageManagerBinder;
    private static volatile SystemServiceBinder<IPermissionManager> sPermissionManagerBinder;

    private static final Map<String, List<Method>> METHOD_CACHE = new ConcurrentHashMap<>();

    private static SystemServiceBinder<IPackageManager> createPackageManagerBinder() {
        return new SystemServiceBinder<>("package", IPackageManager.Stub::asInterface);
    }

    private static SystemServiceBinder<IPermissionManager> createPermissionManagerBinder() {
        return new SystemServiceBinder<>("permissionmgr", IPermissionManager.Stub::asInterface);
    }

    static boolean isAlive(Object service) {
        if (!(service instanceof IInterface)) {
            return service != null;
        }
        IBinder binder = ((IInterface) service).asBinder();
        return binder != null && binder.isBinderAlive();
    }

    private static IPackageManager packageManager() {
        SystemServiceBinder<IPackageManager> holder = sPackageManagerBinder;
        IPackageManager kept = safeGet(holder);
        if (kept != null && isAlive(kept)) {
            return kept;
        }
        synchronized (Android17Compat.class) {
            holder = sPackageManagerBinder;
            kept = safeGet(holder);
            if (kept != null && isAlive(kept)) {
                return kept;
            }
            try {
                holder = createPackageManagerBinder();
                sPackageManagerBinder = holder;
                kept = holder.get();
                return isAlive(kept) ? kept : null;
            } catch (Throwable tr) {
                Log.w(TAG, "no package manager to fall back on", tr);
                return null;
            }
        }
    }

    private static IPermissionManager permissionManager() {
        SystemServiceBinder<IPermissionManager> holder = sPermissionManagerBinder;
        IPermissionManager kept = safeGet(holder);
        if (kept != null && isAlive(kept)) {
            return kept;
        }
        synchronized (Android17Compat.class) {
            holder = sPermissionManagerBinder;
            kept = safeGet(holder);
            if (kept != null && isAlive(kept)) {
                return kept;
            }
            try {
                holder = createPermissionManagerBinder();
                sPermissionManagerBinder = holder;
                kept = holder.get();
                return isAlive(kept) ? kept : null;
            } catch (Throwable tr) {
                Log.w(TAG, "no permission manager to fall back on", tr);
                return null;
            }
        }
    }

    private static <T extends IInterface> T safeGet(SystemServiceBinder<T> binder) {
        if (binder == null) {
            return null;
        }
        try {
            return binder.get();
        } catch (Throwable tr) {
            Log.w(TAG, "failed to get system service proxy", tr);
            return null;
        }
    }

    public static PackageInfo getPackageInfo(String packageName, long flags, int userId) {
        // Call the throwing overload: *NoThrow catches Throwable internally (including
        // NoSuchMethodError) and returns null before this fallback can ever run.
        try {
            return PackageManagerApis.getPackageInfo(packageName, flags, userId);
        } catch (RemoteException | RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return invokePackageInfoFallback(packageManager(), packageName, flags, userId);
        }
    }

    public static ApplicationInfo getApplicationInfo(String packageName, long flags, int userId) {
        try {
            return PackageManagerApis.getApplicationInfo(packageName, flags, userId);
        } catch (RemoteException | RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return invokeApplicationInfoFallback(packageManager(), packageName, flags, userId);
        }
    }

    public static int checkPermission(String permissionName, String packageName, int userId) {
        try {
            return PermissionManagerApis.checkPermission(permissionName, packageName, userId);
        } catch (RemoteException | RuntimeException e) {
            return PackageManager.PERMISSION_DENIED;
        } catch (LinkageError e) {
            return invokeCheckPermissionForPackageFallback(permissionManager(), permissionName, packageName, userId);
        }
    }

    public static int checkPermission(String permissionName, int uid) {
        try {
            return PermissionManagerApis.checkPermission(permissionName, uid);
        } catch (RemoteException | RuntimeException e) {
            return PackageManager.PERMISSION_DENIED;
        } catch (LinkageError e) {
            return invokeCheckPermissionForUidFallback(permissionManager(), packageManager(), permissionName, uid);
        }
    }

    public static boolean grantRuntimePermission(String packageName, String permissionName, int userId) {
        try {
            PermissionManagerApis.grantRuntimePermission(packageName, permissionName, userId);
            return true;
        } catch (LinkageError e) {
            return invokeGrantRuntimePermissionFallback(permissionManager(), packageName, permissionName, userId);
        } catch (Throwable tr) {
            Log.w(TAG, "grantRuntimePermission failed", tr);
            return false;
        }
    }

    public static boolean revokeRuntimePermission(String packageName, String permissionName, int userId) {
        try {
            PermissionManagerApis.revokeRuntimePermission(packageName, permissionName, userId);
            return true;
        } catch (LinkageError e) {
            return invokeRevokeRuntimePermissionFallback(permissionManager(), packageName, permissionName, userId);
        } catch (Throwable tr) {
            Log.w(TAG, "revokeRuntimePermission failed", tr);
            return false;
        }
    }

    @VisibleForTesting
    static PackageInfo invokePackageInfoFallback(Object pm, String packageName, long flags, int userId) {
        if (pm == null) {
            return null;
        }
        for (Method method : overloads(pm, I_PACKAGE_MANAGER, "getPackageInfo")) {
            Invocation outcome = invokeFirst(method, pm,
                    new Object[]{packageName, flags, userId},
                    new Object[]{packageName, flags, DEVICE_ID_DEFAULT, userId});
            if (outcome.ran) {
                return outcome.result instanceof PackageInfo ? (PackageInfo) outcome.result : null;
            }
            if (outcome.refused) {
                return null;
            }
        }
        Log.w(TAG, "could not read package info for " + packageName
                + ": no getPackageInfo signature accepted the call");
        return null;
    }

    @VisibleForTesting
    static ApplicationInfo invokeApplicationInfoFallback(Object pm, String packageName, long flags, int userId) {
        if (pm == null) {
            return null;
        }
        for (Method method : overloads(pm, I_PACKAGE_MANAGER, "getApplicationInfo")) {
            Invocation outcome = invokeFirst(method, pm,
                    new Object[]{packageName, flags, userId},
                    new Object[]{packageName, flags, DEVICE_ID_DEFAULT, userId});
            if (outcome.ran) {
                return outcome.result instanceof ApplicationInfo ? (ApplicationInfo) outcome.result : null;
            }
            if (outcome.refused) {
                return null;
            }
        }
        Log.w(TAG, "could not read application info for " + packageName
                + ": no getApplicationInfo signature accepted the call");
        return null;
    }

    @VisibleForTesting
    static int invokeCheckPermissionForPackageFallback(Object permMgr, String permissionName, String packageName, int userId) {
        if (permMgr == null) {
            return PackageManager.PERMISSION_DENIED;
        }
        // Per AOSP IPermissionManager, permName precedes pkgName; because both share the
        // same Java parameter types, also try swapped order only if the first call returns
        // PERMISSION_DENIED (read-only, cannot create a false grant on real package/perm names).
        for (Method method : overloads(permMgr, I_PERMISSION_MANAGER, "checkPermission")) {
            Invocation outcome = invokeFirst(method, permMgr,
                    new Object[]{permissionName, packageName, DEVICE_ID_DEFAULT, userId},
                    new Object[]{permissionName, packageName, DEVICE_ID_DEFAULT_STRING, userId},
                    new Object[]{permissionName, packageName, userId});
            if (outcome.ran && outcome.result instanceof Integer) {
                int result = (Integer) outcome.result;
                if (result == PackageManager.PERMISSION_GRANTED) {
                    return result;
                }
                Invocation swapped = invokeFirst(method, permMgr,
                        new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT, userId},
                        new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT_STRING, userId},
                        new Object[]{packageName, permissionName, userId});
                if (swapped.ran && swapped.result instanceof Integer) {
                    return (Integer) swapped.result;
                }
                return result;
            }
            if (outcome.refused) {
                return PackageManager.PERMISSION_DENIED;
            }
        }
        Log.w(TAG, "could not check permission " + permissionName + " for " + packageName
                + ": no checkPermission signature accepted the call");
        return PackageManager.PERMISSION_DENIED;
    }

    @VisibleForTesting
    static int invokeCheckPermissionForUidFallback(Object permMgr, Object pkgMgr, String permissionName, int uid) {
        if (permMgr != null) {
            for (Method method : overloads(permMgr, I_PERMISSION_MANAGER, "checkPermission")) {
                Invocation outcome = invokeFirst(method, permMgr,
                        new Object[]{permissionName, DEVICE_ID_DEFAULT, uid},
                        new Object[]{permissionName, uid});
                if (outcome.ran && outcome.result instanceof Integer) {
                    return (Integer) outcome.result;
                }
                if (outcome.refused) {
                    return PackageManager.PERMISSION_DENIED;
                }
            }
        }
        if (pkgMgr != null) {
            for (Method method : overloads(pkgMgr, I_PACKAGE_MANAGER, "checkUidPermission")) {
                Invocation outcome = invokeFirst(method, pkgMgr,
                        new Object[]{uid, permissionName},
                        new Object[]{permissionName, uid});
                if (outcome.ran && outcome.result instanceof Integer) {
                    return (Integer) outcome.result;
                }
                if (outcome.refused) {
                    return PackageManager.PERMISSION_DENIED;
                }
            }
        }
        Log.w(TAG, "could not check permission " + permissionName + " for uid " + uid
                + ": no checkPermission/checkUidPermission signature accepted the call");
        return PackageManager.PERMISSION_DENIED;
    }

    @VisibleForTesting
    static boolean invokeGrantRuntimePermissionFallback(Object permMgr, String packageName, String permissionName, int userId) {
        if (permMgr == null) {
            return false;
        }
        for (Method method : overloads(permMgr, I_PERMISSION_MANAGER, "grantRuntimePermission")) {
            Invocation outcome = invokeFirst(method, permMgr,
                    new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT, userId},
                    new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT_STRING, userId},
                    new Object[]{packageName, permissionName, userId},
                    new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT, userId, CALLER},
                    new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT_STRING, userId, CALLER});
            if (outcome.ran) {
                return true;
            }
            if (outcome.refused) {
                return false;
            }
        }
        Log.w(TAG, "could not grant " + permissionName + " to " + packageName
                + ": no grantRuntimePermission signature accepted the call");
        return false;
    }

    @VisibleForTesting
    static boolean invokeRevokeRuntimePermissionFallback(Object permMgr, String packageName, String permissionName, int userId) {
        if (permMgr == null) {
            return false;
        }
        for (Method method : overloads(permMgr, I_PERMISSION_MANAGER, "revokeRuntimePermission")) {
            Invocation outcome = invokeFirst(method, permMgr,
                    new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT, userId, CALLER},
                    new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT_STRING, userId, CALLER},
                    new Object[]{packageName, permissionName, DEVICE_ID_DEFAULT, userId},
                    new Object[]{packageName, permissionName, userId});
            if (outcome.ran) {
                return true;
            }
            if (outcome.refused) {
                return false;
            }
        }
        Log.w(TAG, "could not revoke " + permissionName + " from " + packageName
                + ": no revokeRuntimePermission signature accepted the call");
        return false;
    }

    private static List<Method> overloads(Object target, String interfaceName, String methodName) {
        Class<?> owner = target.getClass();
        try {
            Class<?> iface = Class.forName(interfaceName);
            if (iface.isInstance(target)) {
                owner = iface;
            }
        } catch (Throwable ignored) {
            // Fall back to target's concrete class (e.g., proxy or unit-test fake).
        }
        String key = owner.getName() + "#" + methodName;
        return METHOD_CACHE.computeIfAbsent(key, ignored -> {
            List<Method> found = new ArrayList<>();
            Class<?> resolvedOwner = target.getClass();
            try {
                Class<?> iface = Class.forName(interfaceName);
                if (iface.isInstance(target)) {
                    resolvedOwner = iface;
                }
            } catch (Throwable ignoredInner) {
            }
            for (Method method : resolvedOwner.getMethods()) {
                if (methodName.equals(method.getName())) {
                    try {
                        method.setAccessible(true);
                    } catch (Throwable ignoredSet) {
                    }
                    found.add(method);
                }
            }
            return Collections.unmodifiableList(found);
        });
    }

    private static final class Invocation {
        boolean ran;
        boolean refused;
        Object result;
    }

    /**
     * Runs the first candidate argument array matching {@code method}'s signature.
     * {@link IllegalArgumentException} indicates a shape mismatch and continues to the next
     * candidate; {@link InvocationTargetException} indicates the platform understood and
     * rejected the call, so retrying other overloads is stopped.
     */
    private static Invocation invokeFirst(Method method, Object target, Object[]... candidates) {
        Invocation outcome = new Invocation();
        Class<?>[] paramTypes = method.getParameterTypes();
        for (Object[] args : candidates) {
            if (paramTypes.length != args.length) {
                continue;
            }
            try {
                outcome.result = method.invoke(target, args);
                outcome.ran = true;
                return outcome;
            } catch (IllegalArgumentException ignored) {
                // Parameter type mismatch; try the next candidate shape.
            } catch (InvocationTargetException ex) {
                Log.w(TAG, method.getName() + " was refused by the platform", ex.getCause());
                outcome.refused = true;
                return outcome;
            } catch (Throwable tr) {
                Log.w(TAG, method.getName() + " could not be invoked", tr);
                outcome.refused = true;
                return outcome;
            }
        }
        return outcome;
    }

    @VisibleForTesting
    static void clearMethodCacheForTesting() {
        METHOD_CACHE.clear();
    }
}
