package com.kalpe.app.data.firebase

import android.util.Log
import com.kalpe.app.BuildConfig

private const val TELEMETRY_TAG = "KalpeTelemetry"

/**
 * Lightweight observability facade logging non-sensitive operational telemetry
 * safely without requiring Crashlytics/Perf build plugins.
 */
object KalpeTelemetry {

    fun initializeForUser(uid: String?, activeWorkspaceId: String?) {
        val mode = if (activeWorkspaceId.isNullOrBlank()) "selector" else "workspace"
        val uidStatus = if (uid.isNullOrBlank()) "none" else "authenticated"
        if (BuildConfig.DEBUG) {
            Log.d(TELEMETRY_TAG, "Session telemetry init: user=$uidStatus mode=$mode v=${BuildConfig.VERSION_NAME}")
        }
    }

    fun logBreadcrumb(message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TELEMETRY_TAG, message.take(240))
        }
    }

    fun recordNonFatal(tag: String, throwable: Throwable) {
        Log.w(TELEMETRY_TAG, "[$tag] ${throwable.message}", throwable)
    }

    suspend fun <T> traceSuspend(traceName: String, block: suspend () -> T): T {
        val startNs = System.nanoTime()
        return try {
            block()
        } finally {
            if (BuildConfig.DEBUG) {
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                if (elapsedMs > 250L) {
                    Log.d(TELEMETRY_TAG, "Trace[$traceName] took ${elapsedMs}ms")
                }
            }
        }
    }
}
