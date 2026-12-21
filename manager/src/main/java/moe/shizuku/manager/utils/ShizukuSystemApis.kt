package moe.shizuku.manager.utils

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import rikka.hidden.compat.util.SystemServiceBinder
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.server.util.Android17Compat
import rikka.shizuku.server.util.InstalledPackagesCompat
import rikka.shizuku.server.util.UserListCompat

/**
 * Manager-side wrapper for privileged system APIs routed through Shizuku's binder.
 *
 * User-list cache hardening adapted from kerneldroid/Nightzuku@74ac13564d (Apache-2.0);
 * service-only package listing adapted from rushiranpise/Shizuku-Next@8e87598909 (Apache-2.0).
 */
object ShizukuSystemApis {

    init {
        SystemServiceBinder.setOnGetBinderListener {
            return@setOnGetBinderListener ShizukuBinderWrapper(it)
        }
    }

    private val users = arrayListOf<UserInfoCompat>()

    private fun fetchUsersOrNull(): List<UserInfoCompat>? {
        if (!ShizukuStateMachine.isRunning()) {
            return null
        }
        return try {
            val list = UserListCompat.getUsers(true, true, true)
            val result = ArrayList<UserInfoCompat>(list.size)
            for (ui in list) {
                result.add(UserInfoCompat(ui.id, ui.name ?: ""))
            }
            result.takeIf { it.isNotEmpty() }
        } catch (tr: Throwable) {
            null
        }
    }

    fun getUsers(useCache: Boolean = true): List<UserInfoCompat> {
        synchronized(users) {
            if (!useCache || users.isEmpty()) {
                val fetched = fetchUsersOrNull()
                if (fetched != null) {
                    users.clear()
                    users.addAll(fetched)
                } else if (!useCache || users.isEmpty()) {
                    // Do not cache fallback/failed user lists so later calls retry.
                    return listOf(UserInfoCompat(UserHandleCompat.myUserId(), "Owner"))
                }
            }
            return ArrayList(users)
        }
    }

    fun getUserInfo(userId: Int): UserInfoCompat {
        return getUsers(useCache = true).firstOrNull { it.id == userId } ?: UserInfoCompat(
            UserHandleCompat.myUserId(),
            "Unknown"
        )
    }

    fun getInstalledPackages(flags: Long, userId: Int): List<PackageInfo> {
        return if (!ShizukuStateMachine.isRunning()) {
            ArrayList()
        } else {
            InstalledPackagesCompat.getInstalledPackagesFromService(flags, userId) ?: ArrayList()
        }
    }

    fun checkPermission(permName: String, pkgName: String, userId: Int): Int {
        return if (!ShizukuStateMachine.isRunning()) {
            PackageManager.PERMISSION_DENIED
        } else {
            Android17Compat.checkPermission(permName, pkgName, userId)
        }
    }

    fun grantRuntimePermission(packageName: String, permissionName: String, userId: Int) {
        if (!ShizukuStateMachine.isRunning()) {
            return
        }
        Android17Compat.grantRuntimePermission(packageName, permissionName, userId)
    }

    fun revokeRuntimePermission(packageName: String, permissionName: String, userId: Int) {
        if (!ShizukuStateMachine.isRunning()) {
            return
        }
        Android17Compat.revokeRuntimePermission(packageName, permissionName, userId)
    }
}
