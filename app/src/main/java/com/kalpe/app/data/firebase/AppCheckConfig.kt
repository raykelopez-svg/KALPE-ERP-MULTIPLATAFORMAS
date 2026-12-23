package com.kalpe.app.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.kalpe.app.data.notifications.FcmTokenManager

private const val TAG = "AppCheckInit"

@Volatile
private var appCheckConfigured = false

fun configureAppCheck(context: Context, intent: Intent?) {
    if (appCheckConfigured) return
    try {
        FcmTokenManager.sanitizeMessagingAutoInit(context.applicationContext)
        val app = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        } else {
            FirebaseApp.getInstance()
        }
        if (app == null) {
            Log.e(TAG, "FirebaseApp initialization returned null; skipping App Check setup.")
            return
        }

        if (installVariantAppCheckProviderFactory(context, app, intent)) {
            appCheckConfigured = true
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
