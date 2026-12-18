package moe.shizuku.manager.utils

import android.content.ContextWrapper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvironmentUtilsA17Test {

    private val dummyContext = ContextWrapper(null)

    @Test
    fun `isAdbEnabled returns false on API 36 when ADB_ENABLED is 0`() {
        assertFalse(
            EnvironmentUtils.isAdbEnabled(
                context = dummyContext,
                sdkInt = 36,
                reader = { 0 }
            )
        )
    }

    @Test
    fun `isAdbEnabled returns true on API 37 when ADB_ENABLED is redacted 0`() {
        assertTrue(
            EnvironmentUtils.isAdbEnabled(
                context = dummyContext,
                sdkInt = 37,
                reader = { 0 }
            )
        )
    }

    @Test
    fun `isAdbEnabled returns true on all SDKs when ADB_ENABLED is 1`() {
        assertTrue(
            EnvironmentUtils.isAdbEnabled(
                context = dummyContext,
                sdkInt = 36,
                reader = { 1 }
            )
        )
        assertTrue(
            EnvironmentUtils.isAdbEnabled(
                context = dummyContext,
                sdkInt = 37,
                reader = { 1 }
            )
        )
    }
}
