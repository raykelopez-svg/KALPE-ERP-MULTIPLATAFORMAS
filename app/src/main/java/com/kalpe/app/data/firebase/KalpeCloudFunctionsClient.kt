package com.kalpe.app.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.functions.functions
import kotlinx.coroutines.tasks.await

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

    private fun functions() = Firebase.functions(CLOUD_FN_REGION)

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
        val result = functions()
            .getHttpsCallable("adminGetPlatformOverview")
            .call()
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()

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
        val result = functions()
            .getHttpsCallable("adminVerifyVendor")
            .call(
                mapOf(
                    "vendorId" to vendorId,
                    "status" to status,
                    "reason" to reason
                )
            )
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        (map["trustScore"] as? Number)?.toInt() ?: 500
    }

    suspend fun adminSetPlanTier(
        targetId: String,
        targetType: String,
        planTier: String,
        notes: String = ""
    ): Result<Unit> = runCatching {
        functions()
            .getHttpsCallable("adminSetWorkspacePlan")
            .call(
                mapOf(
                    "targetId" to targetId,
                    "targetType" to targetType,
                    "planTier" to planTier,
                    "notes" to notes
                )
            )
            .await()
        Unit
    }

    suspend fun getNextAtomicCorrelative(
        workspaceId: String?,
        docType: String,
        prefix: String = ""
    ): Result<String> = runCatching {
        val result = functions()
            .getHttpsCallable("getNextAtomicCorrelative")
            .call(
                mapOf(
                    "workspaceId" to workspaceId.orEmpty(),
                    "docType" to docType,
                    "prefix" to prefix
                )
            )
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        map["code"]?.toString()?.takeIf { it.isNotBlank() }
            ?: error("Correlativo vacío devuelto por servidor")
    }

    suspend fun deleteUserAccountData(confirmation: String = "ELIMINAR"): Result<Int> = runCatching {
        val result = functions()
            .getHttpsCallable("deleteUserAccountData")
            .call(mapOf("confirmation" to confirmation))
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        (map["purgedDocs"] as? Number)?.toInt() ?: 0
    }
}
