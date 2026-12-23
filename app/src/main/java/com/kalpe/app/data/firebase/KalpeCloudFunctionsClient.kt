package com.kalpe.app.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.auth
import com.google.firebase.functions.functions
import com.kalpe.app.data.notifications.FcmTokenManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val CLOUD_FN_TAG = "KalpeCloudFn"
private const val CLOUD_FN_REGION = "us-central1"

data class PlatformVendorSummary(
    val id: String,
    val companyName: String,
    val rif: String,
    val verifiedStatus: String,
    val trustScore: Int,
    val planTier: String,
    val completedOrdersCount: Int
)

data class PlatformWorkspaceSummary(
    val id: String,
    val name: String,
    val ownerName: String,
    val memberCount: Int,
    val planTier: String,
    val active: Boolean
)

data class PlatformOverviewResult(
    val totalVendors: Int = 0,
    val pendingVendors: Int = 0,
    val verifiedVendors: Int = 0,
    val totalWorkspaces: Int = 0,
    val totalMarketOrders: Int = 0,
    val bcvRate: Double = 0.0,
    val bcvUpdatedDate: String = "",
    val vendors: List<PlatformVendorSummary> = emptyList(),
    val workspaces: List<PlatformWorkspaceSummary> = emptyList()
)

/**
 * Typed client for Kálpe Cloud Functions Gen 2 callables.
 * Super-Admin endpoints rely strictly on the server-verified `kalpeSuperAdmin` Firebase custom claim.
 */
object KalpeCloudFunctionsClient {

    private val baseOkHttpClient by lazy { OkHttpClient() }

    private fun functions() = Firebase.functions(CLOUD_FN_REGION)

    private fun toJsonValue(value: Any?): Any? = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().apply {
            value.forEach { (k, v) ->
                if (k != null) put(k.toString(), toJsonValue(v))
            }
        }
        is Iterable<*> -> JSONArray().apply {
            value.forEach { put(toJsonValue(it)) }
        }
        is Array<*> -> JSONArray().apply {
            value.forEach { put(toJsonValue(it)) }
        }
        else -> value
    }

    private fun fromJsonValue(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> buildMap<String, Any?> {
            val keys = value.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, fromJsonValue(value.opt(key)))
            }
        }
        is JSONArray -> buildList<Any?> {
            for (i in 0 until value.length()) {
                add(fromJsonValue(value.opt(i)))
            }
        }
        else -> value
    }

    suspend fun callRawCallable(
        functionName: String,
        payload: Map<String, Any?> = emptyMap(),
        timeoutSeconds: Long = 60L
    ): Map<String, Any?> = withContext(Dispatchers.IO) {
        val app = FirebaseApp.getInstance()
        if (!FcmTokenManager.shouldBypassFirebaseInstanceId(app.applicationContext)) {
            val result = functions()
                .getHttpsCallable(functionName)
                .withTimeout(timeoutSeconds, TimeUnit.SECONDS)
                .call(payload)
                .await()
            @Suppress("UNCHECKED_CAST")
            return@withContext (result.getData() as? Map<String, Any?>).orEmpty()
        }

        val projectId = app.options.projectId?.takeIf { it.isNotBlank() }
            ?: error("Firebase projectId no configurado.")
        val url = "https://${CLOUD_FN_REGION}-${projectId}.cloudfunctions.net/${functionName}"
        val bodyJson = JSONObject().apply {
            put("data", toJsonValue(payload) ?: JSONObject())
        }.toString()

        val idToken = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()
        val appCheckToken = runCatching {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        }.getOrNull()

        val requestBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (!idToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $idToken")
        }
        if (!appCheckToken.isNullOrBlank()) {
            requestBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }

        val callClient = baseOkHttpClient.newBuilder()
            .callTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .build()

        callClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            val parsed = runCatching { JSONObject(rawBody) }.getOrNull()
            val errorObj = parsed?.optJSONObject("error")
            if (errorObj != null || !response.isSuccessful) {
                val status = errorObj?.optString("status").orEmpty().ifBlank { "HTTP_${response.code}" }
                val message = errorObj?.optString("message").orEmpty().ifBlank {
                    response.message.ifBlank { "Cloud Function error ($status)" }
                }
                throw IllegalStateException("$status: $message")
            }
            val resultRaw = parsed?.opt("result") ?: parsed?.opt("data")
            @Suppress("UNCHECKED_CAST")
            (fromJsonValue(resultRaw) as? Map<String, Any?>).orEmpty()
        }
    }

    suspend fun isCurrentUserSuperAdmin(forceRefresh: Boolean = false): Boolean {
        val user = Firebase.auth.currentUser ?: return false
        return try {
            val tokenResult = user.getIdToken(forceRefresh).await()
            tokenResult.claims["kalpeSuperAdmin"] == true
        } catch (e: Exception) {
            Log.d(CLOUD_FN_TAG, "SuperAdmin claim check skipped: ${e.message}")
            false
        }
    }

    suspend fun getPlatformOverview(): Result<PlatformOverviewResult> = runCatching {
        val map = callRawCallable("adminGetPlatformOverview")

        @Suppress("UNCHECKED_CAST")
        val rawVendors = (map["vendors"] as? List<Map<String, Any?>>).orEmpty()
        val vendors = rawVendors.map { v ->
            PlatformVendorSummary(
                id = v["id"]?.toString().orEmpty(),
                companyName = v["companyName"]?.toString().orEmpty(),
                rif = v["rif"]?.toString().orEmpty(),
                verifiedStatus = v["verifiedStatus"]?.toString() ?: "PENDIENTE",
                trustScore = (v["trustScore"] as? Number)?.toInt() ?: 500,
                planTier = v["planTier"]?.toString() ?: "FREE",
                completedOrdersCount = (v["completedOrdersCount"] as? Number)?.toInt() ?: 0
            )
        }

        @Suppress("UNCHECKED_CAST")
        val rawWorkspaces = (map["workspaces"] as? List<Map<String, Any?>>).orEmpty()
        val workspaces = rawWorkspaces.map { w ->
            PlatformWorkspaceSummary(
                id = w["id"]?.toString().orEmpty(),
                name = w["name"]?.toString().orEmpty(),
                ownerName = w["ownerName"]?.toString().orEmpty(),
                memberCount = (w["memberCount"] as? Number)?.toInt() ?: 0,
                planTier = w["planTier"]?.toString() ?: "FREE",
                active = w["active"] as? Boolean ?: true
            )
        }

        PlatformOverviewResult(
            totalVendors = (map["totalVendors"] as? Number)?.toInt() ?: vendors.size,
            pendingVendors = (map["pendingVendors"] as? Number)?.toInt() ?: 0,
            verifiedVendors = (map["verifiedVendors"] as? Number)?.toInt() ?: 0,
            totalWorkspaces = (map["totalWorkspaces"] as? Number)?.toInt() ?: workspaces.size,
            totalMarketOrders = (map["totalMarketOrders"] as? Number)?.toInt() ?: 0,
            bcvRate = (map["bcvRate"] as? Number)?.toDouble() ?: 0.0,
            bcvUpdatedDate = map["bcvUpdatedDate"]?.toString().orEmpty(),
            vendors = vendors,
            workspaces = workspaces
        )
    }

    suspend fun adminVerifyVendor(
        vendorId: String,
        status: String,
        reason: String
    ): Result<Int> = runCatching {
        val map = callRawCallable(
            "adminVerifyVendor",
            mapOf(
                "vendorId" to vendorId,
                "status" to status,
                "reason" to reason
            )
        )
        (map["trustScore"] as? Number)?.toInt() ?: 500
    }

    suspend fun adminSetPlanTier(
        targetId: String,
        targetType: String,
        planTier: String,
        notes: String = ""
    ): Result<Unit> = runCatching {
        callRawCallable(
            "adminSetWorkspacePlan",
            mapOf(
                "targetId" to targetId,
                "targetType" to targetType,
                "planTier" to planTier,
                "notes" to notes
            )
        )
        Unit
    }

    suspend fun getNextAtomicCorrelative(
        workspaceId: String?,
        docType: String,
        prefix: String = ""
    ): Result<String> = runCatching {
        val map = callRawCallable(
            "getNextAtomicCorrelative",
            mapOf(
                "workspaceId" to workspaceId.orEmpty(),
                "docType" to docType,
                "prefix" to prefix
            )
        )
        map["code"]?.toString()?.takeIf { it.isNotBlank() }
            ?: error("Correlativo vacío devuelto por servidor")
    }

    suspend fun deleteUserAccountData(confirmation: String = "ELIMINAR"): Result<Int> = runCatching {
        val map = callRawCallable(
            "deleteUserAccountData",
            mapOf("confirmation" to confirmation)
        )
        (map["purgedDocs"] as? Number)?.toInt() ?: 0
    }
}
