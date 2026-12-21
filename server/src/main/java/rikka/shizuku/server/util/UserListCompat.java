package rikka.shizuku.server.util;

import android.content.pm.UserInfo;
import android.os.Build;
import android.os.IUserManager;
import android.os.RemoteException;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import rikka.hidden.compat.util.SystemServiceBinder;

/**
 * Lists Android users across whichever {@code IUserManager.getUsers} overload the running
 * platform declares.
 *
 * <p>{@code dev.rikka.hidden:compat:4.4.0} calls the 3-argument
 * {@code getUsers(excludePartial, excludeDying, excludePreCreated)} on every API 30+ device.
 * Android 17 ({@code android-17.0.0_r1}) exposes the 1-argument {@code getUsers(excludeDying)}
 * overload instead, causing {@link NoSuchMethodError} which {@code getUserIdsNoThrow()}
 * silently collapses to {@code [0]}.
 *
 * <p>Adapted from thejaustin/ShizukuPlus@fb8d665857 and 78283cefcb (Apache-2.0).
 */
public final class UserListCompat {

    private static final String TAG = "UserListCompat";

    // Uses SystemServiceBinder so manager calls go through ShizukuBinderWrapper while
    // server calls go straight to ServiceManager. Initialized lazily so unit tests and
    // class loading do not touch hidden-api Stub classes.
    private static volatile SystemServiceBinder<IUserManager> sUserManager;

    private static SystemServiceBinder<IUserManager> userManager() {
        SystemServiceBinder<IUserManager> holder = sUserManager;
        if (holder != null) {
            return holder;
        }
        synchronized (UserListCompat.class) {
            holder = sUserManager;
            if (holder == null) {
                holder = new SystemServiceBinder<>("user", IUserManager.Stub::asInterface);
                sUserManager = holder;
            }
            return holder;
        }
    }

    static final int UNKNOWN = 0;
    static final int THREE_ARGS = 1;
    static final int ONE_ARG = 2;

    private static volatile int variant = UNKNOWN;
    private static volatile boolean failureLogged;

    @VisibleForTesting
    static int sdkInt = Build.VERSION.SDK_INT;

    private UserListCompat() {
    }

    @NonNull
    public static List<UserInfo> getUsers(boolean excludePartial, boolean excludeDying, boolean excludePreCreated)
            throws RemoteException {
        IUserManager um = userManager().get();
        if (um == null) {
            throw new RemoteException("user service is not available");
        }
        return getUsers(um, excludePartial, excludeDying, excludePreCreated);
    }

    /** Every user's id; falls back to {@code [0]} when users cannot be read or list is empty. */
    @NonNull
    public static Collection<Integer> getUserIdsNoThrow() {
        IUserManager um;
        try {
            um = userManager().get();
        } catch (Throwable tr) {
            um = null;
        }
        return getUserIdsNoThrow(um, true, true, true);
    }

    @VisibleForTesting
    @NonNull
    static Collection<Integer> getUserIdsNoThrow(
            IUserManager um,
            boolean excludePartial,
            boolean excludeDying,
            boolean excludePreCreated) {
        Set<Integer> result = new LinkedHashSet<>();
        try {
            if (um == null) {
                throw new RemoteException("user service is not available");
            }
            for (UserInfo ui : getUsers(um, excludePartial, excludeDying, excludePreCreated)) {
                if (ui != null) {
                    result.add(ui.id);
                }
            }
        } catch (Throwable tr) {
            logFailure(tr);
            result.add(0);
        }
        if (result.isEmpty()) {
            result.add(0);
        }
        return result;
    }

    @VisibleForTesting
    @NonNull
    static List<UserInfo> getUsers(
            @NonNull IUserManager um,
            boolean excludePartial,
            boolean excludeDying,
            boolean excludePreCreated) throws RemoteException {
        int current = variant;
        int first = current != UNKNOWN ? current : ((sdkInt < 30 || sdkInt >= 37) ? ONE_ARG : THREE_ARGS);
        int second = first == ONE_ARG ? THREE_ARGS : ONE_ARG;

        try {
            List<UserInfo> list = callForm(um, first, excludePartial, excludeDying, excludePreCreated);
            if (current == UNKNOWN) {
                variant = first;
            }
            return list;
        } catch (IncompatibleClassChangeError e) {
            List<UserInfo> list = callForm(um, second, excludePartial, excludeDying, excludePreCreated);
            variant = second;
            return list;
        }
    }

    private static List<UserInfo> callForm(
            @NonNull IUserManager um,
            int form,
            boolean excludePartial,
            boolean excludeDying,
            boolean excludePreCreated) throws RemoteException {
        List<UserInfo> list;
        if (form == THREE_ARGS) {
            list = um.getUsers(excludePartial, excludeDying, excludePreCreated);
        } else {
            list = withoutExcluded(um.getUsers(excludeDying), excludePartial, excludePreCreated);
        }
        return list != null ? list : Collections.emptyList();
    }

    @VisibleForTesting
    @NonNull
    static List<UserInfo> withoutExcluded(List<UserInfo> list, boolean excludePartial, boolean excludePreCreated) {
        if (list == null) {
            return Collections.emptyList();
        }
        if (!excludePartial && !excludePreCreated) {
            return list;
        }
        List<UserInfo> kept = new ArrayList<>(list.size());
        for (UserInfo ui : list) {
            if (ui == null) {
                continue;
            }
            if (excludePartial && booleanField(ui, "partial")) {
                continue;
            }
            if (excludePreCreated && booleanField(ui, "preCreated")) {
                continue;
            }
            kept.add(ui);
        }
        return kept;
    }

    private static boolean booleanField(UserInfo ui, String name) {
        try {
            Field f = ui.getClass().getField(name);
            return f.getType() == boolean.class && f.getBoolean(ui);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static void logFailure(Throwable tr) {
        if (failureLogged) {
            return;
        }
        failureLogged = true;
        Log.e(TAG, "cannot list users on API " + sdkInt + "; only user 0 will be served", tr);
    }

    @VisibleForTesting
    static void resetForTesting() {
        variant = UNKNOWN;
        failureLogged = false;
        sdkInt = Build.VERSION.SDK_INT;
    }
}
