package com.kalpe.app.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class NetworkSyncStatus {
    ONLINE,
    OFFLINE
}

enum class NetworkTransportProfile(val label: String) {
    WIFI("Wi-Fi"),
    MOBILE_DATA("Datos móviles"),
    OFFLINE("Sin conexión")
}

/**
 * Real-time Android ConnectivityManager observer driving the offline/signal-saver banner
 * and transport profile indicators in ErpAppShell without polling.
 */
object WorkspaceConnectivityMonitor {

    fun isCurrentlyOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun currentTransportProfile(context: Context): NetworkTransportProfile {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkTransportProfile.WIFI
        val activeNetwork = cm.activeNetwork ?: return NetworkTransportProfile.OFFLINE
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return NetworkTransportProfile.OFFLINE
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkTransportProfile.OFFLINE
        }
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportProfile.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportProfile.MOBILE_DATA
            else -> NetworkTransportProfile.WIFI
        }
    }

    fun observeStatus(context: Context): Flow<NetworkSyncStatus> = callbackFlow {
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(NetworkSyncStatus.ONLINE)
            awaitClose { }
            return@callbackFlow
        }

        fun emitCurrent() {
            trySend(
                if (isCurrentlyOnline(appCtx)) NetworkSyncStatus.ONLINE else NetworkSyncStatus.OFFLINE
            )
        }

        emitCurrent()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(NetworkSyncStatus.ONLINE)
            }

            override fun onLost(network: Network) {
                emitCurrent()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                emitCurrent()
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching { cm.registerNetworkCallback(request, callback) }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    fun observeTransportProfile(context: Context): Flow<NetworkTransportProfile> = callbackFlow {
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(NetworkTransportProfile.WIFI)
            awaitClose { }
            return@callbackFlow
        }

        fun emitCurrent() {
            trySend(currentTransportProfile(appCtx))
        }

        emitCurrent()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = emitCurrent()
            override fun onLost(network: Network) = emitCurrent()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = emitCurrent()
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching { cm.registerNetworkCallback(request, callback) }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()
}
