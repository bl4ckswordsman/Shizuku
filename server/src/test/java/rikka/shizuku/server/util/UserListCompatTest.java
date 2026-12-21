package rikka.shizuku.server.util;

import android.content.pm.UserInfo;
import android.os.IUserManager;
import android.os.RemoteException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class UserListCompatTest {

    @Before
    public void setUp() {
        UserListCompat.resetForTesting();
    }

    @After
    public void tearDown() {
        UserListCompat.resetForTesting();
    }

    private static UserInfo user(int id, boolean partial, boolean preCreated) {
        UserInfo ui = new UserInfo();
        ui.id = id;
        setBooleanIfPresent(ui, "partial", partial);
        setBooleanIfPresent(ui, "preCreated", preCreated);
        return ui;
    }

    private static void setBooleanIfPresent(Object target, String fieldName, boolean value) {
        try {
            var field = target.getClass().getField(fieldName);
            field.setBoolean(target, value);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static IUserManager proxyUserManager(
            List<UserInfo> users,
            Throwable oneArgError,
            Throwable threeArgError,
            AtomicInteger oneArgCalls,
            AtomicInteger threeArgCalls) {
        return (IUserManager) Proxy.newProxyInstance(
                IUserManager.class.getClassLoader(),
                new Class<?>[]{IUserManager.class},
                (proxy, method, args) -> {
                    if ("getUsers".equals(method.getName())) {
                        if (args != null && args.length == 1) {
                            oneArgCalls.incrementAndGet();
                            if (oneArgError != null) throw oneArgError;
                            return users;
                        }
                        if (args != null && args.length == 3) {
                            threeArgCalls.incrementAndGet();
                            if (threeArgError != null) throw threeArgError;
                            return users;
                        }
                    }
                    return null;
                });
    }

    @Test
    public void prefersOneArgOnApi37AndCachesVariant() throws RemoteException {
        UserListCompat.sdkInt = 37;
        AtomicInteger oneCalls = new AtomicInteger();
        AtomicInteger threeCalls = new AtomicInteger();
        IUserManager um = proxyUserManager(
                Arrays.asList(user(0, false, false), user(10, false, false)),
                null,
                new NoSuchMethodError("3-arg missing"),
                oneCalls,
                threeCalls);

        List<UserInfo> first = UserListCompat.getUsers(um, true, true, true);
        List<UserInfo> second = UserListCompat.getUsers(um, true, true, true);
        assertEquals(2, first.size());
        assertEquals(2, second.size());
        assertEquals(2, oneCalls.get());
        assertEquals(0, threeCalls.get());
    }

    @Test
    public void fallsBackFromThreeArgToOneArgOnNoSuchMethodErrorAndCaches() throws RemoteException {
        UserListCompat.sdkInt = 36;
        AtomicInteger oneCalls = new AtomicInteger();
        AtomicInteger threeCalls = new AtomicInteger();
        IUserManager um = proxyUserManager(
                Arrays.asList(user(0, false, false), user(11, false, false)),
                null,
                new NoSuchMethodError("3-arg missing"),
                oneCalls,
                threeCalls);

        List<UserInfo> first = UserListCompat.getUsers(um, true, true, true);
        List<UserInfo> second = UserListCompat.getUsers(um, true, true, true);
        assertEquals(2, first.size());
        assertEquals(2, second.size());
        assertEquals(1, threeCalls.get());
        assertEquals(2, oneCalls.get());
    }

    @Test
    public void fallsBackFromOneArgToThreeArgOnIncompatibleClassChangeError() throws RemoteException {
        UserListCompat.sdkInt = 37;
        AtomicInteger oneCalls = new AtomicInteger();
        AtomicInteger threeCalls = new AtomicInteger();
        IUserManager um = proxyUserManager(
                Collections.singletonList(user(0, false, false)),
                new IncompatibleClassChangeError("1-arg mismatch"),
                null,
                oneCalls,
                threeCalls);

        List<UserInfo> result = UserListCompat.getUsers(um, true, true, true);
        assertEquals(1, result.size());
        assertEquals(1, oneCalls.get());
        assertEquals(1, threeCalls.get());
    }

    @Test
    public void withoutExcludedFiltersPartialAndPreCreatedWhenFieldsExist() {
        UserInfo normal = user(0, false, false);
        UserInfo partial = user(10, true, false);
        UserInfo preCreated = user(11, false, true);
        List<UserInfo> filtered = UserListCompat.withoutExcluded(
                Arrays.asList(normal, partial, preCreated), true, true);
        assertEquals(0, filtered.get(0).id);
        boolean hasPartialField;
        try {
            UserInfo.class.getField("partial");
            hasPartialField = true;
        } catch (NoSuchFieldException e) {
            hasPartialField = false;
        }
        if (hasPartialField) {
            assertEquals(1, filtered.size());
        } else {
            assertEquals(3, filtered.size());
        }
    }

    @Test
    public void getUserIdsNoThrowReturnsPrimaryUserOnNullEmptyOrError() {
        Collection<Integer> fromNull = UserListCompat.getUserIdsNoThrow(null, true, true, true);
        assertEquals(Collections.singletonList(0), Arrays.asList(fromNull.toArray()));

        AtomicInteger oneCalls = new AtomicInteger();
        AtomicInteger threeCalls = new AtomicInteger();
        IUserManager emptyUm = proxyUserManager(Collections.emptyList(), null, null, oneCalls, threeCalls);
        Collection<Integer> fromEmpty = UserListCompat.getUserIdsNoThrow(emptyUm, true, true, true);
        assertTrue(fromEmpty.contains(0));
        assertEquals(1, fromEmpty.size());

        IUserManager throwingUm = proxyUserManager(null, new RemoteException("boom"), new RemoteException("boom"), oneCalls, threeCalls);
        Collection<Integer> fromError = UserListCompat.getUserIdsNoThrow(throwingUm, true, true, true);
        assertTrue(fromError.contains(0));
        assertEquals(1, fromError.size());
    }
}
