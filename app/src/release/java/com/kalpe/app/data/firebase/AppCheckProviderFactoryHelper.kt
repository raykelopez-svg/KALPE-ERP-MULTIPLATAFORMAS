package com.kalpe.app.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.kalpe.app.R

private const val TAG = "AppCheckInit"

internal fun installVariantAppCheckProviderFactory(
    context: Context,
    @Suppress("UNUSED_PARAMETER") app: FirebaseApp,
    @Suppress("UNUSED_PARAMETER") intent: Intent?
): Boolean {
    // Production release: prefer Google Play Integrity API, with reCAPTCHA Enterprise fallback.
    return try {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
        true
    } catch (playIntegrityErr: Exception) {
        Log.w(TAG, "Play Integrity unavailable, trying reCAPTCHA fallback", playIntegrityErr)
        // Direct R.string reference prevents R8 shrinkResources from stripping the key in release APKs.
        val siteKey = runCatching { context.getString(R.string.recaptcha_site_key) }.getOrNull()
        if (!siteKey.isNullOrBlank()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            true
        } else {
            false
        }
    }
}
