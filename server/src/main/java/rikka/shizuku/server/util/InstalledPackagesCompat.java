package rikka.shizuku.server.util;

import android.content.pm.IPackageManager;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.Log;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

import rikka.hidden.compat.util.SystemServiceBinder;

/**
 * Compatibility wrapper for {@code IPackageManager.getInstalledPackages} across Android 17's
 * {@code ParceledListSlice} -&gt; {@code PackageInfoList} return-type change.
 *
 * <p>Service-only entry point adapted from rushiranpise/Shizuku-Next@8e87598909 (Apache-2.0);
 * uses {@link SystemServiceBinder} directly to avoid fragile reflection on
 * {@code rikka.hidden.compat.Services} under R8.
 */
public final class InstalledPackagesCompat {

    private static final String TAG = "InstalledPackagesCompat";
    private static final int ANDROID_13 = 33;
    private static final String PARCELED_LIST_SLICE = "android.content.pm.ParceledListSlice";

    private static volatile SystemServiceBinder<IPackageManager> sPackageManagerBinder;

    private static SystemServiceBinder<IPackageManager> packageManagerBinder() {
        SystemServiceBinder<IPackageManager> holder = sPackageManagerBinder;
        if (holder != null) {
            return holder;
        }
        synchronized (InstalledPackagesCompat.class) {
            holder = sPackageManagerBinder;
            if (holder == null) {
                holder = new SystemServiceBinder<>("package", IPackageManager.Stub::asInterface);
                sPackageManagerBinder = holder;
            }
            return holder;
        }
    }

    private static volatile Method sGetInstalledPackagesMethod;

    private InstalledPackagesCompat() {
    }

    public static List<PackageInfo> getInstalledPackagesNoThrow(long flags, int userId) {
        try {
            List<PackageInfo> packages = getInstalledPackages(flags, userId);
            return packages == null ? Collections.emptyList() : packages;
        } catch (Throwable e) {
            Log.w(TAG, "getInstalledPackages failed", e);
            return Collections.emptyList();
        }
    }

    /**
     * Queries the hidden {@code IPackageManager} service directly (returning {@code null} on
     * failure). Used by the manager process so the call goes through {@code ShizukuBinderWrapper}
     * as shell instead of hitting the app's own filtered {@code PackageManager}.
     */
    public static List<PackageInfo> getInstalledPackagesFromService(long flags, int userId) {
        try {
            return viaHiddenService(flags, userId);
        } catch (Throwable e) {
            Log.w(TAG, "getInstalledPackages from package manager service failed", e);
            return null;
        }
    }

    public static List<PackageInfo> getInstalledPackages(long flags, int userId) throws ReflectiveOperationException {
        return viaHiddenService(flags, userId);
    }

    @SuppressWarnings("unchecked")
    private static List<PackageInfo> viaHiddenService(long flags, int userId) throws ReflectiveOperationException {
        IPackageManager packageManager = packageManagerBinder().get();
        if (packageManager == null) {
            throw new IllegalStateException("package manager service is not available");
        }

        Method method = getInstalledPackagesMethod(packageManager);
        Object result;
        if (Build.VERSION.SDK_INT >= ANDROID_13) {
            result = invoke(method, packageManager, flags, userId);
        } else {
            result = invoke(method, packageManager, (int) flags, userId);
        }

        if (result == null) {
            return Collections.emptyList();
        }

        if (result instanceof List) {
            return (List<PackageInfo>) result;
        }

        String resultClassName = result.getClass().getName();
        if (resultClassName.startsWith(PARCELED_LIST_SLICE) || resultClassName.contains("PackageInfoList")) {
            Object list = result.getClass().getMethod("getList").invoke(result);
            return list == null ? Collections.emptyList() : (List<PackageInfo>) list;
        }

        throw new IllegalStateException("Unsupported getInstalledPackages return type: " + resultClassName);
    }

    private static Method getInstalledPackagesMethod(Object packageManager) throws NoSuchMethodException {
        Method cached = sGetInstalledPackagesMethod;
        if (cached != null) {
            return cached;
        }
        synchronized (InstalledPackagesCompat.class) {
            cached = sGetInstalledPackagesMethod;
            if (cached != null) {
                return cached;
            }
            Class<?> owner = IPackageManager.class.isInstance(packageManager)
                    ? IPackageManager.class
                    : packageManager.getClass();
            Class<?> flagsType = Build.VERSION.SDK_INT >= ANDROID_13 ? long.class : int.class;
            Method resolved = owner.getMethod("getInstalledPackages", flagsType, int.class);
            try {
                resolved.setAccessible(true);
            } catch (Throwable ignored) {
            }
            sGetInstalledPackagesMethod = resolved;
            return resolved;
        }
    }

    private static Object invoke(Method method, Object receiver, Object... args) throws ReflectiveOperationException {
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof ReflectiveOperationException) {
                throw (ReflectiveOperationException) cause;
            }
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw e;
        }
    }
}
