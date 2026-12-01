// Ported from Shizuku 13.6.0 (RikkaApps, Apache-2.0) with modifications
package app.sada.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.IOException
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket

class AdbMdns(
    context: Context, private val serviceType: String,
    private val observer: (Int) -> Unit
) {

    // NsdManager callbacks arrive on its thread, while start/stop come from the caller's thread
    private val lock = Any()
    @Volatile
    private var registered = false
    @Volatile
    private var running = false
    @Volatile
    private var serviceName: String? = null
    private val pending = ArrayDeque<ResolveRequest>()
    private var resolving = false
    private val handler = Handler(Looper.getMainLooper())
    private val listener = DiscoveryListener(this)
    private val nsdManager: NsdManager = context.getSystemService(NsdManager::class.java)

    fun start() {
        synchronized(lock) {
            if (running) return
            running = true
            if (!registered) {
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            if (!running) return
            running = false
            pending.clear()
            handler.removeCallbacksAndMessages(null)
            if (registered) {
                stopDiscovery()
            }
        }
    }

    private fun onDiscoveryStart() {
        synchronized(lock) {
            registered = true
            // stop() came before discovery started, so there was nothing to stop
            if (!running) {
                stopDiscovery()
            }
        }
    }

    private fun onDiscoveryStop() {
        registered = false
    }

    private fun stopDiscovery() {
        try {
            nsdManager.stopServiceDiscovery(listener)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "stopServiceDiscovery: listener not registered", e)
        }
    }

    private fun onServiceFound(info: NsdServiceInfo) {
        enqueue(ResolveRequest(info, 1))
    }

    private fun enqueue(request: ResolveRequest) {
        synchronized(lock) {
            if (!running) return
            pending.addLast(request)
        }
        resolveNext()
    }

    // Before Android 14 NsdManager refuses to resolve two services at once (FAILURE_ALREADY_ACTIVE), so one at a time
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        val request = synchronized(lock) {
            if (resolving || !running) return
            pending.removeFirstOrNull()?.also { resolving = true } ?: return
        }
        nsdManager.resolveService(request.info, ResolveListener(this, request))
    }

    private fun onResolveFailed(request: ResolveRequest, errorCode: Int) {
        Log.v(TAG, "onResolveFailed: ${request.info.serviceName}, $errorCode, attempt ${request.attempt}")
        synchronized(lock) {
            resolving = false
        }
        if (request.attempt < MAX_RESOLVE_ATTEMPTS) {
            handler.postDelayed({ enqueue(ResolveRequest(request.info, request.attempt + 1)) }, RESOLVE_RETRY_DELAY_MS)
        }
        resolveNext()
    }

    private fun onServiceLost(info: NsdServiceInfo) {
        if (info.serviceName == serviceName) observer(-1)
    }

    @Suppress("DEPRECATION")
    private fun onServiceResolved(request: ResolveRequest, resolvedService: NsdServiceInfo) {
        synchronized(lock) {
            resolving = false
        }
        val local = running && NetworkInterface.getNetworkInterfaces()
            .asSequence()
            .any { networkInterface ->
                networkInterface.inetAddresses
                    .asSequence()
                    .any { resolvedService.host.hostAddress == it.hostAddress }
            }
        if (local && isPortAvailable(resolvedService.port)) {
            serviceName = resolvedService.serviceName
            observer(resolvedService.port)
        } else if (local && request.attempt < STALE_PORT_ATTEMPTS) {
            // Seconds after Wireless debugging is reopened the cache returns the previous session's port, and onServiceFound doesn't fire again for the same name
            handler.postDelayed({ enqueue(ResolveRequest(request.info, request.attempt + 1)) }, RESOLVE_RETRY_DELAY_MS)
        }
        resolveNext()
    }

    private fun isPortAvailable(port: Int) = try {
        ServerSocket().use {
            it.bind(InetSocketAddress("127.0.0.1", port), 1)
            false
        }
    } catch (e: IOException) {
        true
    }

    internal class DiscoveryListener(private val adbMdns: AdbMdns) : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            Log.v(TAG, "onDiscoveryStarted: $serviceType")

            adbMdns.onDiscoveryStart()
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.v(TAG, "onStartDiscoveryFailed: $serviceType, $errorCode")
        }

        override fun onDiscoveryStopped(serviceType: String) {
            Log.v(TAG, "onDiscoveryStopped: $serviceType")

            adbMdns.onDiscoveryStop()
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.v(TAG, "onStopDiscoveryFailed: $serviceType, $errorCode")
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

    private class ResolveRequest(val info: NsdServiceInfo, val attempt: Int)

    private class ResolveListener(private val adbMdns: AdbMdns, private val request: ResolveRequest) : NsdManager.ResolveListener {
        override fun onResolveFailed(nsdServiceInfo: NsdServiceInfo, i: Int) {
            adbMdns.onResolveFailed(request, i)
        }

        override fun onServiceResolved(nsdServiceInfo: NsdServiceInfo) {
            adbMdns.onServiceResolved(request, nsdServiceInfo)
        }

    }

    companion object {
        const val TLS_CONNECT = "_adb-tls-connect._tcp"
        const val TLS_PAIRING = "_adb-tls-pairing._tcp"
        const val TAG = "AdbMdns"
        private const val MAX_RESOLVE_ATTEMPTS = 3
        private const val RESOLVE_RETRY_DELAY_MS = 500L
        private const val STALE_PORT_ATTEMPTS = 20
    }
}
