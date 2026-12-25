package moe.shizuku.manager.worker

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.asFlow
import androidx.work.*
import java.io.EOFException
import java.net.ConnectException
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbMdns
import moe.shizuku.manager.adb.AdbSettings
import moe.shizuku.manager.adb.AdbStarter
import moe.shizuku.manager.adb.LocalNetworkPermission
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.receiver.ShizukuReceiverStarter.WorkerState
import moe.shizuku.manager.receiver.ShizukuReceiverStarter.updateNotification
import moe.shizuku.manager.settings.BugReportDialogActivity
import moe.shizuku.manager.starter.Starter
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.ShizukuStateMachine

class AdbStartWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val logLine: (String) -> Unit = { Log.w(TAG, it.trim()) }

    override suspend fun doWork(): Result {
        try {
            updateNotification(
                applicationContext,
                WorkerState.RUNNING
            )

            val cr = applicationContext.contentResolver
            AdbSettings.tryEnableAdb(cr)
            AdbSettings.tryResetAdbAllowedConnectionTime(cr)

            val tcpPort = EnvironmentUtils.getAdbTcpPort()

            if (tcpPort > 0 && !ShizukuSettings.getTcpMode()) {
                Log.w(TAG, "stopTcp port=$tcpPort")
                AdbStarter.stopTcp(applicationContext, tcpPort)
                Log.w(TAG, "stopTcp returned")
            }

            val needsMdns = tcpPort <= 0 || EnvironmentUtils.isWifiRequired()
            Log.w(
                TAG,
                "start attempt=$runAttemptCount sdk=${Build.VERSION.SDK_INT} tcpPort=$tcpPort " +
                    "tcpMode=${ShizukuSettings.getTcpMode()} needsMdns=$needsMdns " +
                    "lnpGranted=${LocalNetworkPermission.isGranted(applicationContext)}"
            )
            if (needsMdns &&
                LocalNetworkPermission.isEnforcedForMdns(applicationContext) &&
                !LocalNetworkPermission.isGranted(applicationContext)
            ) {
                // Inspired by thejaustin/ShizukuPlus@ddbf16257f (Apache-2.0): fail fast with an
                // actionable consent notification instead of retrying every 15s timeout.
                Log.w(TAG, "exit=consent")
                showLocalNetworkConsentNotification(applicationContext)
                dismissProgress()
                return Result.failure()
            }

            if (!needsMdns) {
                try {
                    connectAndStart("127.0.0.1", tcpPort)
                } catch (e: ConnectException) {
                    val canUseMdns = !LocalNetworkPermission.isEnforcedForMdns(applicationContext) ||
                        LocalNetworkPermission.isGranted(applicationContext)
                    if (shouldFallbackToMdns(
                            usedDirectTcp = true,
                            error = e,
                            isTlsSupported = EnvironmentUtils.isTlsSupported(),
                            canUseMdns = canUseMdns
                        )
                    ) {
                        val endpoint = discoverMdnsEndpoint(cr)
                        connectAndStart(endpoint.first, endpoint.second)
                    } else {
                        throw e
                    }
                }
            } else {
                val endpoint = discoverMdnsEndpoint(cr)
                connectAndStart(endpoint.first, endpoint.second)
            }
            Log.w(TAG, "waiting for binder")
            withTimeout(60_000) { Starter.waitForBinder() }

            dismissAll()

            Log.w(TAG, "exit=success")
            return Result.success()
        } catch (e: TimeoutCancellationException) {
            return onAttemptFailed(TimeoutException("Start attempt timed out: ${e.message}"))
        } catch (e: CancellationException) {
            Log.w(TAG, "exit=cancelled", e)
            val state = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                WorkerState.AWAITING_RETRY
            } else {
                when (stopReason) {
                    WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> WorkerState.AWAITING_WIFI
                    WorkInfo.STOP_REASON_CANCELLED_BY_APP -> WorkerState.STOPPED
                    else -> WorkerState.AWAITING_RETRY
                }
            }
            updateNotification(applicationContext, state)

            throw e
        } catch (e: Exception) {
            return onAttemptFailed(e)
        }
    }

    private suspend fun connectAndStart(host: String, port: Int) =
        withTimeout(90_000) { AdbStarter.startAdb(applicationContext, port, host, logLine) }

    private fun onAttemptFailed(e: Exception): Result {
        Log.w(TAG, "exit=failure attempt=$runAttemptCount", e)
        if (!shouldIgnoreErrorNotification(e, runAttemptCount)) showErrorNotification(applicationContext, e)

        if (ShizukuStateMachine.update() == ShizukuStateMachine.State.RUNNING) {
            Log.w(TAG, "exit=recovered-running")
            dismissAll()
            return Result.success()
        } else {
            updateNotification(
                applicationContext,
                WorkerState.AWAITING_RETRY
            )
            return Result.retry()
        }
    }

    private suspend fun discoverMdnsEndpoint(cr: ContentResolver): Pair<String, Int> = callbackFlow {
        val adbMdns = AdbMdns(applicationContext, AdbMdns.TLS_CONNECT) { p ->
            if (p.second > 0) trySend(p)
        }

        var awaitingAuth = false
        var wifiWrite: AdbSettings.WriteResult? = null
        var timeoutJob: Job? = null
        var unlockReceiver: BroadcastReceiver? = null

        fun startDiscoveryWithTimeout() {
            adbMdns.start()
            timeoutJob?.cancel()
            timeoutJob = launch {
                delay(15_000)
                val write = when (wifiWrite) {
                    AdbSettings.WriteResult.Written -> "ok"
                    is AdbSettings.WriteResult.PermissionDenied -> "denied"
                    is AdbSettings.WriteResult.Failed -> "failed"
                    null -> "not attempted"
                }
                close(TimeoutException("Timed out during mDNS port discovery (wireless debugging write: $write)"))
            }
        }

        fun handleAuth() {
            val km = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            if (km.isKeyguardLocked) {
                val notification = ShizukuReceiverStarter.buildNotification(
                    applicationContext,
                    null
                )
                val foregroundInfo = ForegroundInfo(
                    ShizukuReceiverStarter.NOTIFICATION_ID,
                    notification
                )
                setForegroundAsync(foregroundInfo)

                val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
                unlockReceiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (intent.action == Intent.ACTION_USER_PRESENT) {
                            context.unregisterReceiver(this)
                            unlockReceiver = null
                            AdbSettings.trySetAdbWifiEnabled(cr, true)
                        }
                    }
                }
                applicationContext.registerReceiver(unlockReceiver, filter)
            } else awaitingAuth = true
            timeoutJob?.cancel()
            adbMdns.stop()
        }

        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                when (Settings.Global.getInt(cr, "adb_wifi_enabled", 0)) {
                    0 -> if (EnvironmentUtils.isAdbWifiDisabledConfirmed(applicationContext)) {
                        if (awaitingAuth) {
                            close(SecurityException("Network is not authorized for wireless debugging"))
                        } else handleAuth()
                    }
                    1 -> startDiscoveryWithTimeout()
                }
            }
        }

        wifiWrite = AdbSettings.trySetAdbWifiEnabled(cr, true)
        cr.registerContentObserver(Settings.Global.getUriFor("adb_wifi_enabled"), false, observer)
        startDiscoveryWithTimeout()

        awaitClose {
            adbMdns.stop()
            timeoutJob?.cancel()
            cr.unregisterContentObserver(observer)
            unlockReceiver?.let { applicationContext.unregisterReceiver(it) }
        }
    }.first()

    private fun notifications() =
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun dismissProgress() = notifications().cancel(ShizukuReceiverStarter.NOTIFICATION_ID)

    private fun dismissAll() {
        dismissProgress()
        notifications().cancel(NOTIFICATION_ID)
    }

    private fun showLocalNetworkConsentNotification(context: Context) {
        val channel = NotificationChannel(
            ACTION_CHANNEL_ID,
            context.getString(R.string.wadb_local_network_consent_title),
            NotificationManager.IMPORTANCE_HIGH
        )
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)

        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val msg = context.getString(R.string.wadb_local_network_consent_text)
        val notification = NotificationCompat.Builder(context, ACTION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.wadb_local_network_consent_title))
            .setContentText(msg)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun showErrorNotification(context: Context, e: Exception) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.wadb_notification_title),
            NotificationManager.IMPORTANCE_LOW
        )
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)

        val nb = NotificationCompat.Builder(context, CHANNEL_ID)

        val msgNotif = "$e. ${context.getString(R.string.wadb_error_notify_dev)}"

        val intent = Intent(context, BugReportDialogActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = nb
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.wadb_error_title))
            .setContentText(msgNotif)
            .setContentIntent(pendingIntent)
            .setSilent(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msgNotif))
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val TAG = "AdbStartWorker"

        private const val MAX_SILENT_ATTEMPTS = 2

        private val IGNORED_ERROR_EXCEPTIONS = listOf(
            EOFException::class,
            SecurityException::class,
            TimeoutException::class,
            ConnectException::class
        )

        internal fun shouldIgnoreErrorNotification(error: Throwable, runAttemptCount: Int = 0): Boolean =
            runAttemptCount < MAX_SILENT_ATTEMPTS && IGNORED_ERROR_EXCEPTIONS.any { it.isInstance(error) }

        internal fun shouldFallbackToMdns(
            usedDirectTcp: Boolean,
            error: Throwable,
            isTlsSupported: Boolean,
            canUseMdns: Boolean
        ): Boolean = usedDirectTcp && error is ConnectException && isTlsSupported && canUseMdns

        fun enqueue(context: Context) {
            val cb = Constraints.Builder()
            if (EnvironmentUtils.isWifiRequired())
                cb.setRequiredNetworkType(NetworkType.UNMETERED)
            val constraints = cb.build()

            val request = OneTimeWorkRequestBuilder<AdbStartWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "adb_start_worker",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
        const val CHANNEL_ID = "AdbStartWorker"
        const val ACTION_CHANNEL_ID = "AdbStartWorkerAction"
        const val NOTIFICATION_ID = 1448
    }
}