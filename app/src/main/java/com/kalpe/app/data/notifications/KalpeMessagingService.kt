package com.kalpe.app.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.kalpe.app.MainActivity
import com.kalpe.app.R
import com.kalpe.app.data.firebase.FirestoreProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

private const val FCM_TAG = "KalpeFCM"
private const val FCM_PREFS = "kalpe_fcm_state"
private const val KEY_QUOTA_BACKOFF_AT = "too_many_registrations_at"
private const val QUOTA_BACKOFF_MS = 24L * 60L * 60L * 1000L

object KalpeNotificationChannels {
    const val CHANNEL_MARKET = "kalpe_market"
    const val CHANNEL_APPROVALS = "kalpe_erp_approvals"
    const val CHANNEL_GENERAL = "kalpe_general"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_MARKET,
                "Kálpe Market B2B",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Órdenes B2B, cotizaciones RFQ y aprobaciones VIP."
            },
            NotificationChannel(
                CHANNEL_APPROVALS,
                "Aprobaciones y Equipo ERP",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Solicitudes de compra pendientes de Gerencia y accesos al equipo."
            },
            NotificationChannel(
                CHANNEL_GENERAL,
                "Avisos Generales de Kálpe",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Actualizaciones operativas y sincronización."
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }
}

object FcmTokenManager {
    private const val MESSAGING_SDK_PREFS = "com.google.firebase.messaging"
    private const val KEY_SDK_AUTO_INIT = "auto_init"

    fun isLikelyAndroidEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        val device = Build.DEVICE.orEmpty().lowercase()
        val product = Build.PRODUCT.orEmpty().lowercase()
        val hardware = Build.HARDWARE.orEmpty().lowercase()
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emulator") ||
            fingerprint.contains("sdk_gphone") ||
            fingerprint.contains("robolectric") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for x86") ||
            model.contains("sdk_gphone") ||
            model.contains("cuttlefish") ||
            manufacturer.contains("genymotion") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("cutf_cvm") ||
            product.contains("sdk") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            product.contains("cf_") ||
            device.startsWith("emu64") ||
            device.contains("emulator") ||
            device.contains("vsoc") ||
            (brand.startsWith("generic") && device.startsWith("generic"))
    }

    fun isQuotaBackoffActive(context: Context): Boolean {
        val prefs = context.getSharedPreferences(FCM_PREFS, Context.MODE_PRIVATE)
        val backoffAt = prefs.getLong(KEY_QUOTA_BACKOFF_AT, 0L)
        return backoffAt > 0L && (System.currentTimeMillis() - backoffAt) < QUOTA_BACKOFF_MS
    }

    fun shouldBypassFirebaseInstanceId(context: Context): Boolean {
        return isLikelyAndroidEmulator() || isQuotaBackoffActive(context)
    }

    fun sanitizeMessagingAutoInit(context: Context) {
        if (!shouldBypassFirebaseInstanceId(context)) return
        runCatching {
            context.getSharedPreferences(MESSAGING_SDK_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SDK_AUTO_INIT, false)
                .apply()
        }
        runCatching {
            if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                val messaging = FirebaseMessaging.getInstance()
                if (messaging.isAutoInitEnabled) {
                    messaging.isAutoInitEnabled = false
                }
            }
        }
    }

    private fun deviceDocId(context: Context): String {
        val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.isNotBlank() }
            ?: "kalpe_device_default"
        val digest = MessageDigest.getInstance("SHA-256").digest("kalpe_fcm_$raw".toByteArray())
        return "dev_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun Throwable.hasRegistrationQuotaError(): Boolean {
        var cur: Throwable? = this
        while (cur != null) {
            val msg = cur.message.orEmpty()
            if (msg.contains("TOO_MANY_REGISTRATIONS", ignoreCase = true)) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun registerCurrentDeviceToken(
        context: Context,
        explicitToken: String? = null,
        forceRetry: Boolean = false
    ) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val prefs = context.getSharedPreferences(FCM_PREFS, Context.MODE_PRIVATE)
        try {
            KalpeNotificationChannels.ensureChannels(context)
            if (explicitToken == null) {
                if (!hasNotificationPermission(context)) {
                    return
                }
                if (isLikelyAndroidEmulator()) {
                    sanitizeMessagingAutoInit(context)
                    Log.d(FCM_TAG, "Skipping automatic FCM registration on emulator environment")
                    return
                }
                if (isQuotaBackoffActive(context)) {
                    sanitizeMessagingAutoInit(context)
                    return
                }
                val gmsStatus = runCatching {
                    GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
                }.getOrDefault(ConnectionResult.SERVICE_MISSING)
                if (gmsStatus != ConnectionResult.SUCCESS) {
                    return
                }
            }

            // Never toggle messaging.isAutoInitEnabled = true beforehand; doing so triggers
            // FirebaseMessaging/FirebaseInstanceId SyncTask immediately and logs TOO_MANY_REGISTRATIONS.
            val token = explicitToken ?: FirebaseMessaging.getInstance().token.await()
            if (token.isBlank()) return
            prefs.edit().remove(KEY_QUOTA_BACKOFF_AT).apply()

            val docId = deviceDocId(context)
            val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".take(80)
            val db = FirestoreProvider.get(context)
            val tokenRef = db.collection("users")
                .document(uid)
                .collection("fcm_tokens")
                .document(docId)
            db.runTransaction { tx ->
                val ts = FieldValue.serverTimestamp()
                val snap = tx.get(tokenRef)
                if (snap.exists()) {
                    tx.update(
                        tokenRef,
                        mapOf(
                            "token" to token,
                            "platform" to "ANDROID",
                            "deviceModel" to deviceModel,
                            "active" to true,
                            "updatedAt" to ts
                        )
                    )
                } else {
                    tx.set(
                        tokenRef,
                        mapOf(
                            "userId" to uid,
                            "token" to token,
                            "platform" to "ANDROID",
                            "deviceModel" to deviceModel,
                            "active" to true,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                }
                null
            }.await()
            Log.d(FCM_TAG, "FCM token synced for $docId")
        } catch (e: Exception) {
            if (e.hasRegistrationQuotaError()) {
                prefs.edit().putLong(KEY_QUOTA_BACKOFF_AT, System.currentTimeMillis()).apply()
                sanitizeMessagingAutoInit(context)
                Log.w(FCM_TAG, "FCM registration backed off due to device quota (TOO_MANY_REGISTRATIONS)")
            } else {
                Log.w(FCM_TAG, "FCM token registration skipped: ${e.message}")
            }
        }
    }

    suspend fun deactivateCurrentDeviceToken(context: Context) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        try {
            val docId = deviceDocId(context)
            val db = FirestoreProvider.get(context)
            db.collection("users")
                .document(uid)
                .collection("fcm_tokens")
                .document(docId)
                .update(
                    mapOf(
                        "active" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        } catch (e: Exception) {
            Log.d(FCM_TAG, "FCM token deactivation skipped: ${e.message}")
        }
    }
}

class KalpeMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            FcmTokenManager.registerCurrentDeviceToken(applicationContext, explicitToken = token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        KalpeNotificationChannels.ensureChannels(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val title = message.notification?.title
            ?: message.data["title"]
            ?: "Kálpe"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: return
        val channelId = message.data["channelId"]?.takeIf {
            it == KalpeNotificationChannels.CHANNEL_MARKET ||
                it == KalpeNotificationChannels.CHANNEL_APPROVALS ||
                it == KalpeNotificationChannels.CHANNEL_GENERAL
        } ?: KalpeNotificationChannels.CHANNEL_MARKET
        val route = message.data["route"].orEmpty()
        val entityId = message.data["entityId"].orEmpty()

        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("kalpe_push_route", route)
            putExtra("kalpe_push_entity_id", entityId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            (route + entityId).hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification_kalpe)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(this)
            .notify(System.currentTimeMillis().toInt(), notification)
    }
}
