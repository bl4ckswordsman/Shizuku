package moe.shizuku.manager.adb

import android.content.Context
import android.net.nsd.DiscoveryRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.lifecycle.Observer
import java.io.IOException
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * mDNS discovery for wireless ADB pairing and connect services.
 *
 * Discovery lifecycle and serialized resolve queue adapted from
 * rlaksana/Shizuku@a38b46ea82 (Apache-2.0).
 */
@RequiresApi(Build.VERSION_CODES.R)
class AdbMdns(
    context: Context,
    private val serviceType: String,
    private val observer: Observer<Pair<String, Int>>
) {

    private val appContext = context.applicationContext

    @Volatile
    private var running = false

    @Volatile
    private var serviceName: String? = null

    // Fresh listener per search: NsdManager refuses a listener it has not finished stopping.
    @Volatile
    private var listener = DiscoveryListener(this)
    private val nsdManager: NsdManager = appContext.getSystemService(NsdManager::class.java)

    // NsdManager resolves one service at a time on several Android versions; queue concurrent
    // discoveries so a second announcement does not collide with an in-flight resolve.
    @Volatile
    private var pendingResolve: NsdServiceInfo? = null
    private val resolveQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val resolveLock = Any()

    fun start() {
        if (running) return
        if (Build.VERSION.SDK_INT >= 37 && !LocalNetworkPermission.isGranted(appContext)) {
            Log.w(TAG, "Skipping mDNS discovery for $serviceType: ACCESS_LOCAL_NETWORK not granted")
            return
        }
        running = true
        listener = DiscoveryListener(this)
        Log.w(TAG, "Starting mDNS discovery for $serviceType (sdk=${Build.VERSION.SDK_INT})")
        try {
            if (Build.VERSION.SDK_INT >= 37) {
                val request = DiscoveryRequest.Builder(serviceType)
                    .setFlags(DiscoveryRequest.FLAG_NO_PICKER, DiscoveryRequest.FLAG_NO_PICKER)
                    .build()
                nsdManager.discoverServices(request, { it.run() }, listener)
            } else {
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        } catch (e: Exception) {
            Log.w(TAG, "onStartDiscoveryFailed: $serviceType", e)
            running = false
        }
    }

    fun stop() {
        if (!running) return
        running = false
        synchronized(resolveLock) {
            resolveQueue.clear()
            pendingResolve = null
        }
        Log.w(TAG, "Stopping mDNS discovery for $serviceType")
        try {
            nsdManager.stopServiceDiscovery(listener)
        } catch (e: Exception) {
            Log.w(TAG, "onStopDiscoveryFailed: $serviceType", e)
        }
    }

    private fun onStartDiscoveryFailed() {
        running = false
    }

    private fun onServiceFound(info: NsdServiceInfo) {
        synchronized(resolveLock) {
            if (!running) return
            if (pendingResolve == null) {
                resolve(info)
            } else {
                resolveQueue.add(info)
            }
        }
    }

    private fun resolve(info: NsdServiceInfo) {
        pendingResolve = info
        try {
            nsdManager.resolveService(info, ResolveListener(this))
        } catch (e: Exception) {
            Log.w(TAG, "onResolveFailed: ${info.serviceName}", e)
            drainResolveQueue()
        }
    }

    private fun onResolveFailed() {
        drainResolveQueue()
    }

    private fun drainResolveQueue() {
        synchronized(resolveLock) {
            pendingResolve = null
            if (!running) {
                resolveQueue.clear()
                return
            }
            val next = resolveQueue.poll() ?: return
            resolve(next)
        }
    }

    private fun onServiceLost(info: NsdServiceInfo) {
        if (info.serviceName == serviceName) observer.onChanged("" to -1)
    }

    private fun onServiceResolved(resolvedService: NsdServiceInfo) {
        val host = resolvedService.host?.hostAddress
        val local = host != null && NetworkInterface.getNetworkInterfaces().asSequence()
            .any { ni -> ni.inetAddresses.asSequence().any { host == it.hostAddress } }
        val listening = local && isPortAvailable(host!!, resolvedService.port)
        if (host != null && running && listening) {
            Log.w(TAG, "Resolved $serviceType at $host:${resolvedService.port}")
            serviceName = resolvedService.serviceName
            observer.onChanged(host to resolvedService.port)
        } else {
            Log.w(
                TAG,
                "Rejected resolved service host=$host port=${resolvedService.port} " +
                    "running=$running local=$local listening=$listening"
            )
        }
        drainResolveQueue()
    }

    private fun isPortAvailable(host: String, port: Int) = try {
        ServerSocket().use {
            it.bind(InetSocketAddress(host, port), 1)
            false
        }
    } catch (e: IOException) {
        true
    }

    internal class DiscoveryListener(private val adbMdns: AdbMdns) : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            Log.v(TAG, "onDiscoveryStarted: $serviceType")
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.w(TAG, "onStartDiscoveryFailed: $serviceType, errorCode=$errorCode")
            adbMdns.onStartDiscoveryFailed()
        }

        override fun onDiscoveryStopped(serviceType: String) {
            Log.v(TAG, "onDiscoveryStopped: $serviceType")
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.w(TAG, "onStopDiscoveryFailed: $serviceType, errorCode=$errorCode")
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            Log.v(TAG, "onServiceFound: ${serviceInfo.serviceName}")
            adbMdns.onServiceFound(serviceInfo)
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            Log.v(TAG, "onServiceLost: ${serviceInfo.serviceName}")
            adbMdns.onServiceLost(serviceInfo)
        }
    }

    internal class ResolveListener(private val adbMdns: AdbMdns) : NsdManager.ResolveListener {
        override fun onResolveFailed(nsdServiceInfo: NsdServiceInfo, errorCode: Int) {
            Log.w(TAG, "onResolveFailed: ${nsdServiceInfo.serviceName}, errorCode=$errorCode")
            adbMdns.onResolveFailed()
        }

        override fun onServiceResolved(nsdServiceInfo: NsdServiceInfo) {
            adbMdns.onServiceResolved(nsdServiceInfo)
        }
    }

    companion object {
        const val TLS_CONNECT = "_adb-tls-connect._tcp"
        const val TLS_PAIRING = "_adb-tls-pairing._tcp"
        const val TAG = "AdbMdns"
    }
}
