package moe.shizuku.manager.worker

import java.io.EOFException
import java.net.ConnectException
import java.util.concurrent.TimeoutException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbStartWorkerTest {

    @Test
    fun shouldIgnoreErrorNotification_ignoresTransientExceptions() {
        assertTrue(AdbStartWorker.shouldIgnoreErrorNotification(EOFException("eof")))
        assertTrue(AdbStartWorker.shouldIgnoreErrorNotification(SecurityException("denied")))
        assertTrue(AdbStartWorker.shouldIgnoreErrorNotification(TimeoutException("timeout")))
        assertTrue(AdbStartWorker.shouldIgnoreErrorNotification(ConnectException("ECONNREFUSED")))
    }

    @Test
    fun shouldIgnoreErrorNotification_showsUnexpectedExceptions() {
        assertFalse(AdbStartWorker.shouldIgnoreErrorNotification(IllegalStateException("boom")))
    }

    @Test
    fun shouldIgnoreErrorNotification_surfacesTransientExceptionAfterMaxSilentAttempts() {
        val timeout = TimeoutException("timeout")
        assertTrue(AdbStartWorker.shouldIgnoreErrorNotification(timeout, runAttemptCount = 0))
        assertTrue(AdbStartWorker.shouldIgnoreErrorNotification(timeout, runAttemptCount = 1))
        assertFalse(AdbStartWorker.shouldIgnoreErrorNotification(timeout, runAttemptCount = 2))
    }

    @Test
    fun shouldFallbackToMdns_onlyOnDirectTcpConnectRefusedWithMdnsAvailable() {
        val refused = ConnectException("failed to connect to /127.0.0.1 (port 5555): ECONNREFUSED")

        assertTrue(
            AdbStartWorker.shouldFallbackToMdns(
                usedDirectTcp = true,
                error = refused,
                isTlsSupported = true,
                canUseMdns = true
            )
        )
        assertFalse(
            AdbStartWorker.shouldFallbackToMdns(
                usedDirectTcp = false,
                error = refused,
                isTlsSupported = true,
                canUseMdns = true
            )
        )
        assertFalse(
            AdbStartWorker.shouldFallbackToMdns(
                usedDirectTcp = true,
                error = IllegalStateException("other"),
                isTlsSupported = true,
                canUseMdns = true
            )
        )
        assertFalse(
            AdbStartWorker.shouldFallbackToMdns(
                usedDirectTcp = true,
                error = refused,
                isTlsSupported = false,
                canUseMdns = true
            )
        )
        assertFalse(
            AdbStartWorker.shouldFallbackToMdns(
                usedDirectTcp = true,
                error = refused,
                isTlsSupported = true,
                canUseMdns = false
            )
        )
    }
}
