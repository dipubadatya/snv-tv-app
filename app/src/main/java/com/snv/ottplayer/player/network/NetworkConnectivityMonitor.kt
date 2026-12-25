package com.snv.ottplayer.player.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight lifecycle-safe connectivity observer using [ConnectivityManager.NetworkCallback].
 * Tracks offline -> online transitions and notifies active players immediately when Wi-Fi or
 * cellular data comes back so Live TV and VOD auto-reconnect without manual intervention.
 */
class NetworkConnectivityMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isOnline = MutableStateFlow(checkOnlineNow())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _networkRestored = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val networkRestored: SharedFlow<Unit> = _networkRestored.asSharedFlow()

    @Volatile
    private var wasOfflineSinceLastHealthy: Boolean = !_isOnline.value

    @Volatile
    private var registered: Boolean = false

    @Volatile
    private var lastActiveNetworkHandle: Long = -1L

    private val pendingRestoreRunnable = Runnable {
        if (checkOnlineNow()) {
            _isOnline.value = true
            _networkRestored.tryEmit(Unit)
        }
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val handle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) network.networkHandle else 0L
            val switchedNetwork = lastActiveNetworkHandle != -1L && handle != lastActiveNetworkHandle
            lastActiveNetworkHandle = handle
            _isOnline.value = true
            if (wasOfflineSinceLastHealthy || switchedNetwork) {
                wasOfflineSinceLastHealthy = false
                mainHandler.removeCallbacks(pendingRestoreRunnable)
                // Brief settle delay allows DNS & TLS sockets to warm up after Wi-Fi association
                mainHandler.postDelayed(pendingRestoreRunnable, 400L)
            }
        }

        override fun onLost(network: Network) {
            val stillOnline = checkOnlineNow()
            _isOnline.value = stillOnline
            if (!stillOnline) {
                wasOfflineSinceLastHealthy = true
                mainHandler.removeCallbacks(pendingRestoreRunnable)
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val online = hasInternetCapability(networkCapabilities)
            val prev = _isOnline.value
            _isOnline.value = online
            if (!online) {
                wasOfflineSinceLastHealthy = true
            } else if (!prev && wasOfflineSinceLastHealthy) {
                wasOfflineSinceLastHealthy = false
                mainHandler.removeCallbacks(pendingRestoreRunnable)
                mainHandler.postDelayed(pendingRestoreRunnable, 400L)
            }
        }
    }

    init {
        register()
    }

    fun isOnlineNow(): Boolean {
        val now = checkOnlineNow()
        _isOnline.value = now
        if (!now) wasOfflineSinceLastHealthy = true
        return now
    }

    private fun checkOnlineNow(): Boolean {
        val manager = cm ?: return true
        val active = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(active) ?: return false
        return hasInternetCapability(caps)
    }

    private fun hasInternetCapability(caps: NetworkCapabilities): Boolean {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // Treat network as online if validated OR cellular/wifi internet is declared (some VPN/captive TVs omit VALIDATED)
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        } else {
            true
        }
    }

    private fun register() {
        val manager = cm ?: return
        if (registered) return
        runCatching {
            manager.registerDefaultNetworkCallback(callback)
            registered = true
        }
    }

    fun close() {
        mainHandler.removeCallbacks(pendingRestoreRunnable)
        val manager = cm ?: return
        if (!registered) return
        runCatching {
            manager.unregisterNetworkCallback(callback)
        }
        registered = false
    }
}
