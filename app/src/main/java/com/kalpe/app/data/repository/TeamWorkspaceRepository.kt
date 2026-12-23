package com.kalpe.app.data.repository

import android.content.Context
import com.kalpe.app.R
import com.kalpe.app.data.firebase.FirestoreProvider
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.model.AccessRequestStatus
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.CustomRoleDefinition
import com.kalpe.app.data.model.ErpModuleKey
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.ProjectSecurityHelper
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.model.WorkspaceAccessRequest
import com.kalpe.app.data.model.WorkspaceInviteCode
import com.kalpe.app.data.model.WorkspaceMemberCredential
import java.security.SecureRandom
import java.text.Normalizer
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

data class WorkspacesSnapshot(
    val workspaces: List<SharedWorkspace>,
    val isFromCache: Boolean
)

class TeamWorkspaceRepository private constructor(
    private val dbProvider: Lazy<FirebaseFirestore>
) {
    constructor(db: FirebaseFirestore) : this(lazyOf(db))

    constructor(context: Context) : this(
        lazy { FirestoreProvider.get(context) }
    )

    private val db: FirebaseFirestore get() = dbProvider.value
    private val auth by lazy { Firebase.auth }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para gestionar equipos.")

    /**
     * Ensures the Firebase Auth ID token is ready and propagated to the SDK before opening
     * Firestore listeners right after sign-in or re-sign-in (prevents transient PERMISSION_DENIED).
     */
    private suspend fun ensureAuthTokenReady(forceRefresh: Boolean = false) {
        val user = auth.currentUser ?: return
        runCatching {
            withTimeoutOrNull(4_000L) {
                user.getIdToken(forceRefresh).await()
            }
        }
    }

    fun observeMyWorkspacesWithMetadata(): Flow<WorkspacesSnapshot> = flow {
        val uid = requireUserId()
        val path = "workspaces"
        ensureAuthTokenReady(forceRefresh = false)
        emitAll(
            db.collection("workspaces")
                .whereArrayContains("memberUids", uid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val list = snapshot.toObjects(SharedWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    WorkspacesSnapshot(
                        workspaces = list,
                        isFromCache = snapshot.metadata.isFromCache
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val ex = fsError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    fun observeMyWorkspaces(): Flow<List<SharedWorkspace>> =
        observeMyWorkspacesWithMetadata().map { it.workspaces }

    /**
     * Explicitly fetches the authenticated user's workspaces directly from the Firestore server
     * (bypassing empty local cache after sign-out / re-sign-in) with automatic token-refresh retries.
     */
    suspend fun fetchMyWorkspacesFromServer(): Result<List<SharedWorkspace>> {
        val path = "workspaces"
        return try {
            val uid = requireUserId()
            var lastError: Exception? = null
            for (attempt in 0 until 2) {
                try {
                    ensureAuthTokenReady(forceRefresh = attempt > 0)
                    val snap = withTimeout(5_500L) {
                        db.collection("workspaces")
                            .whereArrayContains("memberUids", uid)
                            .get(Source.SERVER)
                            .await()
                    }
                    val list = snap.toObjects(SharedWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    return Result.success(list)
                } catch (_: TimeoutCancellationException) {
                    lastError = IllegalStateException(
                        "Tiempo de espera agotado al sincronizar con la nube. Verifica tu conexión e intenta de nuevo."
                    )
                    if (attempt == 0) {
                        delay(350L)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    if (attempt == 0) {
                        delay(350L)
                    }
                }
            }
            val ex = lastError ?: IllegalStateException("No se pudo sincronizar con la nube.")
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, OperationType.LIST, path)
            }
            Result.failure(ex)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeMyInviteCodes(): Flow<List<WorkspaceInviteCode>> = flow {
        val uid = requireUserId()
        val path = "invite_codes"
        ensureAuthTokenReady(forceRefresh = false)
        emitAll(
            db.collection("invite_codes")
                .whereEqualTo("ownerUid", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WorkspaceInviteCode::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val ex = fsError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    /**
     * Creates a new multi-user shared workspace owned by the current user (as GERENCIA),
     * optionally copying all personal ERP collections into it so the team starts with real data.
     */
    suspend fun createSharedWorkspace(
        name: String,
        copyPersonalData: Boolean,
        industryProfile: String? = null,
        enabledModules: List<String>? = null
    ): Result<String> {
        val uid = requireUserId()
        ensureAuthTokenReady(forceRefresh = false)
        val user = auth.currentUser
        val ownerName = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")
            ?: "Gerencia"
        val ownerEmail = user?.email.orEmpty()
        val cleanName = name.trim().take(100)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Escribe un nombre válido para el espacio del equipo."))
        }

        val wsRef = db.collection("workspaces").document()
        val wsId = wsRef.id
        return try {
            val now = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to uid,
                "name" to cleanName,
                "description" to "",
                "ownerName" to ownerName,
                "hasSecurityPin" to false,
                "memberUids" to listOf(uid),
                "memberRoles" to mapOf(uid to ErpUserRole.GERENCIA.code),
                "memberNames" to mapOf(uid to ownerName),
                "memberEmails" to mapOf(uid to ownerEmail),
                "memberCompanyIds" to emptyMap<String, String>(),
                "blockedUids" to emptyList<String>(),
                "blockedEmails" to emptyList<String>(),
                "rolePermissions" to emptyMap<String, List<String>>(),
                "customRoles" to emptyMap<String, Any>(),
                "lastJoinCode" to "",
                "active" to true,
                "createdAt" to now,
                "updatedAt" to now
            )
            val cleanProfile = industryProfile?.trim()?.takeIf {
                it in setOf("SERVICIOS_MANTENIMIENTO", "MANUFACTURA_QUIMICA", "ALIMENTOS_BEBIDAS", "DISTRIBUIDORA_DSD", "COMERCIO_HORECA", "MULTIGIRO")
            }
            if (cleanProfile != null) payload["industryProfile"] = cleanProfile
            val cleanMods = enabledModules?.map { it.trim() }?.filter { it.isNotBlank() }?.take(20)
            if (!cleanMods.isNullOrEmpty()) payload["enabledModules"] = cleanMods
            wsRef.set(payload).await()

            if (copyPersonalData) {
                copyPersonalCollectionsToWorkspace(uid, wsId)
            }
            Result.success(wsId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "workspaces/$wsId")
            Result.failure(e)
        }
    }

    private suspend fun copyPersonalCollectionsToWorkspace(uid: String, workspaceId: String) {
        val collections = listOf(
            "settings",
            "companies",
            "products",
            "suppliers",
            "clients",
            "supplier_prices",
            "client_dotations",
            "kardex",
            "delivery_notes",
            "purchase_requests",
            "workers",
            "epp_records",
            "machinery_assets",
            "machinery_movements",
            "maintenance_tasks",
            "vendor_invoices",
            "audit_logs",
            "special_services",
            "payroll_records",
            "recruitment_candidates",
            "operation_supervisions",
            "sales_opportunities",
            "accounting_entries",
            "client_invoices",
            "worker_attendance",
            "cleaning_schedules",
            "reception_logs",
            "transport_trips",
            "note_templates",
            "machinery_technicians",
            "worker_loans",
            "inter_company_requests",
            "company_fixed_assets",
            "quote_drafts"
        )
        val srcRoot = db.collection("users").document(uid)
        val dstRoot = db.collection("workspaces").document(workspaceId)

        for (col in collections) {
            val docs = runCatching { srcRoot.collection(col).get().await().documents }.getOrDefault(emptyList())
            if (docs.isEmpty()) continue
            val chunks = docs.chunked(350)
            for (chunk in chunks) {
                val batch = db.batch()
                for (doc in chunk) {
                    val data = doc.data ?: continue
                    val mutable = data.toMutableMap()
                    mutable["userId"] = uid
                    batch.set(dstRoot.collection(col).document(doc.id), mutable)
                }
                batch.commit().await()
            }
        }
    }

    /**
     * Generates a single irrepeatable, unique access code for one company inside the workspace,
     * verifying on the Firestore server that no project or company already uses that code,
     * and deactivating any previous active code belonging to that same company.
     */
    suspend fun generateOrRotateCompanyInviteCode(
        workspace: SharedWorkspace,
        company: Company,
        roleCode: String,
        maxUses: Int,
        areaPosition: String = "",
        label: String = ""
    ): Result<String> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo Gerencia (Propietario) puede generar códigos por empresa."))
        }
        if (company.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Selecciona una empresa válida."))
        }
        val cleanRole = roleCode.trim().uppercase(Locale.ROOT)
        if (!isValidRoleCodeForWorkspace(workspace, cleanRole)) {
            return Result.failure(IllegalArgumentException("Rol seleccionado no es válido en este proyecto."))
        }
        val safeMax = maxUses.coerceIn(1, 500)
        val compDisplay = company.shortName.ifBlank { company.name }.take(120)
        val cleanLabel = label.trim().ifBlank { "Acceso $compDisplay" }.take(120)

        return try {
            ensureAuthTokenReady(forceRefresh = false)
            var chosenCode: String? = null
            for (attempt in 0 until 8) {
                val candidate = generateUniqueCodeForCompany(compDisplay)
                val snap = runCatching {
                    db.collection("invite_codes").document(candidate).get(Source.SERVER).await()
                }.getOrElse {
                    db.collection("invite_codes").document(candidate).get().await()
                }
                if (!snap.exists()) {
                    chosenCode = candidate
                    break
                }
            }
            val finalCode = chosenCode
                ?: return Result.failure(IllegalStateException("No se pudo reservar un código único. Intenta de nuevo."))

            // Deactivate any previous active invite code for this same (workspaceId, companyId)
            val previousDocs = runCatching {
                db.collection("invite_codes")
                    .whereEqualTo("ownerUid", uid)
                    .get()
                    .await()
                    .documents
                    .filter { doc ->
                        doc.getString("workspaceId") == workspace.id &&
                            doc.getString("companyId") == company.id &&
                            (doc.getBoolean("active") == true)
                    }
            }.getOrDefault(emptyList())

            val now = FieldValue.serverTimestamp()
            val batch = db.batch()
            previousDocs.forEach { oldDoc ->
                batch.update(
                    oldDoc.reference,
                    mapOf(
                        "active" to false,
                        "updatedAt" to now
                    )
                )
            }
            val newRef = db.collection("invite_codes").document(finalCode)
            batch.set(
                newRef,
                mapOf(
                    "code" to finalCode,
                    "workspaceId" to workspace.id,
                    "workspaceName" to workspace.name.take(100),
                    "companyId" to company.id,
                    "companyName" to compDisplay,
                    "ownerUid" to uid,
                    "assignedRole" to cleanRole,
                    "label" to cleanLabel,
                    "areaPosition" to areaPosition.trim().take(120),
                    "active" to true,
                    "maxUses" to safeMax,
                    "usedCount" to 0,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            batch.commit().await()
            Result.success(finalCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "invite_codes")
            Result.failure(e)
        }
    }

    /**
     * Creates a custom human-readable invite code (and QR payload) for the given workspace,
     * optional company, and built-in or custom role.
     */
    suspend fun createCustomInviteCode(
        workspace: SharedWorkspace,
        rawCode: String,
        roleCode: String,
        label: String,
        maxUses: Int,
        areaPosition: String = "",
        companyId: String = "",
        companyName: String = ""
    ): Result<String> {
        val uid = requireUserId()
        val normalized = normalizeCode(rawCode)
        if (normalized.length !in 4..32) {
            return Result.failure(
                IllegalArgumentException("El código debe tener entre 4 y 32 caracteres (letras, números o guiones).")
            )
        }
        val cleanRole = roleCode.trim().uppercase(Locale.ROOT)
        if (!isValidRoleCodeForWorkspace(workspace, cleanRole)) {
            return Result.failure(IllegalArgumentException("El rol seleccionado no es válido."))
        }
        val safeMax = maxUses.coerceIn(1, 500)
        val docRef = db.collection("invite_codes").document(normalized)
        return try {
            val existing = runCatching { docRef.get(Source.SERVER).await() }
                .getOrElse { docRef.get().await() }
            if (existing.exists()) {
                return Result.failure(
                    IllegalArgumentException("El código '$normalized' ya existe. Elige otro código irrepetible.")
                )
            }
            val now = FieldValue.serverTimestamp()
            val batch = db.batch()
            if (companyId.isNotBlank()) {
                val previousDocs = runCatching {
                    db.collection("invite_codes")
                        .whereEqualTo("ownerUid", uid)
                        .get()
                        .await()
                        .documents
                        .filter { doc ->
                            doc.getString("workspaceId") == workspace.id &&
                                doc.getString("companyId") == companyId &&
                                (doc.getBoolean("active") == true)
                        }
                }.getOrDefault(emptyList())
                previousDocs.forEach { oldDoc ->
                    batch.update(oldDoc.reference, mapOf("active" to false, "updatedAt" to now))
                }
            }
            val payload = mutableMapOf<String, Any>(
                "code" to normalized,
                "workspaceId" to workspace.id,
                "workspaceName" to workspace.name.take(100),
                "ownerUid" to uid,
                "assignedRole" to cleanRole,
                "label" to label.trim().take(120),
                "areaPosition" to areaPosition.trim().take(120),
                "active" to true,
                "maxUses" to safeMax,
                "usedCount" to 0,
                "createdAt" to now,
                "updatedAt" to now
            )
            if (companyId.isNotBlank()) {
                payload["companyId"] = companyId
                payload["companyName"] = companyName.trim().take(120)
            }
            batch.set(docRef, payload)
            batch.commit().await()
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "invite_codes/$normalized")
            Result.failure(e)
        }
    }

    suspend fun updateInviteCode(
        codeDoc: WorkspaceInviteCode,
        assignedRoleCode: String,
        label: String,
        areaPosition: String,
        maxUses: Int,
        active: Boolean,
        companyId: String = codeDoc.companyId,
        companyName: String = codeDoc.companyName
    ): Result<Unit> {
        val path = "invite_codes/${codeDoc.code}"
        val safeMax = maxUses.coerceAtLeast(codeDoc.usedCount.coerceAtLeast(1)).coerceAtMost(500)
        val cleanRole = assignedRoleCode.trim().uppercase(Locale.ROOT)
        return try {
            val updates = mutableMapOf<String, Any>(
                "assignedRole" to cleanRole,
                "label" to label.trim().take(120),
                "areaPosition" to areaPosition.trim().take(120),
                "maxUses" to safeMax,
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (companyId.isNotBlank()) {
                updates["companyId"] = companyId
                updates["companyName"] = companyName.trim().take(120)
            }
            db.collection("invite_codes").document(codeDoc.code)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleInviteCodeActive(codeDoc: WorkspaceInviteCode, active: Boolean): Result<Unit> {
        val path = "invite_codes/${codeDoc.code}"
        return try {
            db.collection("invite_codes").document(codeDoc.code)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInviteCode(code: String): Result<Unit> {
        val normalized = normalizeCode(code)
        val path = "invite_codes/$normalized"
        return try {
            db.collection("invite_codes").document(normalized).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMyAccessRequests(): Flow<List<WorkspaceAccessRequest>> = flow {
        val uid = requireUserId()
        ensureAuthTokenReady(forceRefresh = false)
        emitAll(
            db.collection("workspace_access_requests")
                .whereEqualTo("applicantUid", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WorkspaceAccessRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }.flowOn(Dispatchers.IO)

    fun observeIncomingAccessRequests(): Flow<List<WorkspaceAccessRequest>> = flow {
        val uid = requireUserId()
        ensureAuthTokenReady(forceRefresh = false)
        emitAll(
            db.collection("workspace_access_requests")
                .whereEqualTo("ownerUid", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WorkspaceAccessRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }.flowOn(Dispatchers.IO)

    fun observeWorkspaceMemberCredentials(workspaceId: String): Flow<List<WorkspaceMemberCredential>> = flow {
        requireUserId()
        ensureAuthTokenReady(forceRefresh = false)
        emitAll(
            db.collection("workspaces")
                .document(workspaceId)
                .collection("member_credentials")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WorkspaceMemberCredential::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.username }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }.flowOn(Dispatchers.IO)

    /**
     * Validates an invite code or scanned QR payload and creates/updates a PENDIENTE
     * WorkspaceAccessRequest for Gerencia approval instead of auto-joining immediately.
     */
    suspend fun requestJoinByCode(rawInput: String): Result<WorkspaceAccessRequest> {
        val uid = requireUserId()
        ensureAuthTokenReady(forceRefresh = false)
        val user = auth.currentUser
        val displayName = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")
            ?: "Usuario"
        val email = user?.email.orEmpty()

        val cleanedInput = rawInput.trim()
            .removePrefix("KALPE:JOIN:")
            .removePrefix("kalpe:join:")
            .removePrefix("KALPE_INVITE:")
            .removePrefix("kalpe_invite:")
            .removePrefix("NEXUSERP:JOIN:")
            .removePrefix("nexuserp:join:")
            .removePrefix("NEXUS_INVITE:")
            .removePrefix("nexus_invite:")
        val code = normalizeCode(cleanedInput)
        if (code.length !in 4..32) {
            return Result.failure(IllegalArgumentException("Código de acceso inválido."))
        }

        val codeRef = db.collection("invite_codes").document(code)
        return try {
            val snap = codeRef.get(Source.SERVER).await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("El código '$code' no existe o fue eliminado."))
            }
            val invite = snap.toObject(WorkspaceInviteCode::class.java)
                ?: return Result.failure(IllegalStateException("No se pudo leer el código de acceso."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("El código '$code' está desactivado por Gerencia."))
            }
            if (invite.usedCount >= invite.maxUses) {
                return Result.failure(IllegalStateException("El código '$code' alcanzó su límite máximo de usos."))
            }

            // Check if already a member
            val myWorkspaces = db.collection("workspaces")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            if (myWorkspaces.documents.any { it.id == invite.workspaceId }) {
                return Result.failure(
                    IllegalStateException("Ya eres miembro de '${invite.workspaceName}'. Selecciónalo en tu lista de espacios para ingresar.")
                )
            }

            val reqId = "${invite.workspaceId}_$uid"
            val reqRef = db.collection("workspace_access_requests").document(reqId)
            val existingReqSnap = runCatching { reqRef.get(Source.SERVER).await() }.getOrNull()
            val now = FieldValue.serverTimestamp()

            if (existingReqSnap != null && existingReqSnap.exists()) {
                val existingReq = existingReqSnap.toObject(WorkspaceAccessRequest::class.java)
                if (existingReq?.statusEnum() == AccessRequestStatus.APROBADA) {
                    return Result.failure(
                        IllegalStateException("Tu acceso a '${invite.workspaceName}' ya fue aprobado por Gerencia. Pulsa Actualizar e ingresa con tu usuario y clave asignados.")
                    )
                }
                val updateReq = mutableMapOf<String, Any>(
                    "inviteCode" to code,
                    "requestedRole" to invite.assignedRole,
                    "applicantEmail" to email.take(160),
                    "applicantName" to displayName.take(100),
                    "status" to AccessRequestStatus.PENDIENTE.code,
                    "rejectionReason" to "",
                    "updatedAt" to now
                )
                if (invite.companyId.isNotBlank()) {
                    updateReq["companyId"] = invite.companyId
                    updateReq["companyName"] = invite.companyName.take(120)
                }
                reqRef.update(updateReq).await()
            } else {
                val createReq = mutableMapOf<String, Any>(
                    "workspaceId" to invite.workspaceId,
                    "workspaceName" to invite.workspaceName.take(100),
                    "ownerUid" to invite.ownerUid,
                    "applicantUid" to uid,
                    "applicantEmail" to email.take(160),
                    "applicantName" to displayName.take(100),
                    "inviteCode" to code,
                    "requestedRole" to invite.assignedRole,
                    "status" to AccessRequestStatus.PENDIENTE.code,
                    "assignedUsername" to "",
                    "rejectionReason" to "",
                    "createdAt" to now,
                    "updatedAt" to now
                )
                if (invite.companyId.isNotBlank()) {
                    createReq["companyId"] = invite.companyId
                    createReq["companyName"] = invite.companyName.take(120)
                }
                reqRef.set(createReq).await()
            }

            Result.success(
                WorkspaceAccessRequest(
                    id = reqId,
                    workspaceId = invite.workspaceId,
                    workspaceName = invite.workspaceName,
                    companyId = invite.companyId,
                    companyName = invite.companyName,
                    ownerUid = invite.ownerUid,
                    applicantUid = uid,
                    applicantEmail = email,
                    applicantName = displayName,
                    inviteCode = code,
                    requestedRole = invite.assignedRole,
                    status = AccessRequestStatus.PENDIENTE.code
                )
            )
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return Result.failure(
                    IllegalStateException("Acceso denegado: tu cuenta fue bloqueada o el código ya no es válido en este proyecto.")
                )
            }
            handleFirestoreError(e, OperationType.CREATE, "workspace_access_requests")
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "workspace_access_requests")
            Result.failure(e)
        }
    }

    suspend fun approveAccessRequest(
        workspace: SharedWorkspace,
        request: WorkspaceAccessRequest,
        assignedRoleCode: String,
        assignedUsername: String,
        rawPassword: String,
        companyId: String = request.companyId,
        companyName: String = request.companyName
    ): Result<Unit> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo el propietario (Gerencia) puede aprobar solicitudes de acceso."))
        }
        val cleanRole = assignedRoleCode.trim().uppercase(Locale.ROOT)
        if (!isValidRoleCodeForWorkspace(workspace, cleanRole)) {
            return Result.failure(IllegalArgumentException("Rol seleccionado no es válido en este proyecto."))
        }
        val cleanUsername = ProjectSecurityHelper.normalizeUsername(assignedUsername)
        if (!ProjectSecurityHelper.isValidUsername(cleanUsername)) {
            return Result.failure(IllegalArgumentException("Usuario inválido. Usa 3 a 32 caracteres (minúsculas, números, punto o guion)."))
        }
        if (!ProjectSecurityHelper.isValidPassword(rawPassword)) {
            return Result.failure(IllegalArgumentException("La clave debe tener entre 4 y 32 caracteres."))
        }

        val salt = ProjectSecurityHelper.generateSalt()
        val hash = ProjectSecurityHelper.hashMemberPassword(salt, rawPassword)
        val targetUid = request.applicantUid
        val now = FieldValue.serverTimestamp()

        return try {
            val credRef = db.collection("workspaces").document(workspace.id)
                .collection("member_credentials").document(targetUid)
            val existingCred = runCatching { credRef.get().await() }.getOrNull()
            val createdAtVal: Any = existingCred?.getTimestamp("createdAt") ?: now

            val credPayload = mutableMapOf<String, Any>(
                "workspaceId" to workspace.id,
                "memberUid" to targetUid,
                "memberEmail" to request.applicantEmail.take(160),
                "memberName" to request.applicantName.ifBlank { "Usuario" }.take(100),
                "username" to cleanUsername,
                "passwordSalt" to salt,
                "passwordHash" to hash,
                "assignedRole" to cleanRole,
                "active" to true,
                "createdAt" to createdAtVal,
                "updatedAt" to now
            )
            if (companyId.isNotBlank()) {
                credPayload["companyId"] = companyId
                credPayload["companyName"] = companyName.trim().take(120)
            }
            credRef.set(credPayload).await()

            val wsUpdates = mutableMapOf<String, Any>(
                "memberUids" to FieldValue.arrayUnion(targetUid),
                "memberRoles.$targetUid" to cleanRole,
                "memberNames.$targetUid" to request.applicantName.ifBlank { "Usuario" }.take(100),
                "memberEmails.$targetUid" to request.applicantEmail.take(160),
                "blockedUids" to FieldValue.arrayRemove(targetUid),
                "lastJoinCode" to request.inviteCode,
                "updatedAt" to now
            )
            if (companyId.isNotBlank()) {
                wsUpdates["memberCompanyIds.$targetUid"] = companyId
            }
            if (workspace.securityPinHash.isNotBlank()) {
                wsUpdates["securityPinHash"] = ""
            }
            val cleanEmail = request.applicantEmail.trim().lowercase(Locale.ROOT)
            if (cleanEmail.isNotBlank()) {
                wsUpdates["blockedEmails"] = FieldValue.arrayRemove(cleanEmail)
            }
            db.collection("workspaces").document(workspace.id).update(wsUpdates).await()

            val reqUpdates = mutableMapOf<String, Any>(
                "status" to AccessRequestStatus.APROBADA.code,
                "requestedRole" to cleanRole,
                "assignedUsername" to cleanUsername,
                "rejectionReason" to "",
                "updatedAt" to now
            )
            if (companyId.isNotBlank()) {
                reqUpdates["companyId"] = companyId
                reqUpdates["companyName"] = companyName.trim().take(120)
            }
            db.collection("workspace_access_requests").document(request.id)
                .update(reqUpdates).await()

            if (request.inviteCode.isNotBlank()) {
                runCatching {
                    val codeRef = db.collection("invite_codes").document(request.inviteCode)
                    val codeSnap = codeRef.get().await()
                    val invite = codeSnap.toObject(WorkspaceInviteCode::class.java)
                    if (invite != null && invite.usedCount < invite.maxUses) {
                        codeRef.update(
                            mapOf(
                                "usedCount" to (invite.usedCount + 1),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "workspace_access_requests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun rejectAccessRequest(
        request: WorkspaceAccessRequest,
        reason: String
    ): Result<Unit> {
        val uid = requireUserId()
        if (request.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo el propietario puede rechazar solicitudes."))
        }
        return try {
            db.collection("workspace_access_requests").document(request.id)
                .update(
                    mapOf(
                        "status" to AccessRequestStatus.RECHAZADA.code,
                        "rejectionReason" to reason.trim().ifBlank { "Solicitud rechazada por Gerencia." }.take(240),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "workspace_access_requests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun assignOrResetMemberCredential(
        workspace: SharedWorkspace,
        memberUid: String,
        memberEmail: String,
        memberName: String,
        assignedRoleCode: String,
        assignedUsername: String,
        rawPassword: String,
        companyId: String = workspace.companyIdForUser(memberUid),
        companyName: String = ""
    ): Result<Unit> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo Gerencia (Propietario) puede asignar o cambiar credenciales."))
        }
        val cleanRole = assignedRoleCode.trim().uppercase(Locale.ROOT)
        if (!isValidRoleCodeForWorkspace(workspace, cleanRole)) {
            return Result.failure(IllegalArgumentException("El rol seleccionado no es válido en este proyecto."))
        }
        val effectiveRole = if (memberUid == workspace.ownerUid) ErpUserRole.GERENCIA.code else cleanRole
        val cleanUsername = ProjectSecurityHelper.normalizeUsername(assignedUsername)
        if (!ProjectSecurityHelper.isValidUsername(cleanUsername)) {
            return Result.failure(IllegalArgumentException("Usuario inválido. Usa 3 a 32 caracteres (minúsculas, números, punto o guion)."))
        }
        if (!ProjectSecurityHelper.isValidPassword(rawPassword)) {
            return Result.failure(IllegalArgumentException("La clave debe tener entre 4 y 32 caracteres."))
        }
        val salt = ProjectSecurityHelper.generateSalt()
        val hash = ProjectSecurityHelper.hashMemberPassword(salt, rawPassword)
        val now = FieldValue.serverTimestamp()
        val path = "workspaces/${workspace.id}/member_credentials/$memberUid"
        return try {
            val credRef = db.collection("workspaces").document(workspace.id)
                .collection("member_credentials").document(memberUid)
            val existingCred = runCatching { credRef.get().await() }.getOrNull()
            val createdAtVal: Any = existingCred?.getTimestamp("createdAt") ?: now

            val credPayload = mutableMapOf<String, Any>(
                "workspaceId" to workspace.id,
                "memberUid" to memberUid,
                "memberEmail" to memberEmail.take(160),
                "memberName" to memberName.ifBlank { "Usuario" }.take(100),
                "username" to cleanUsername,
                "passwordSalt" to salt,
                "passwordHash" to hash,
                "assignedRole" to effectiveRole,
                "active" to true,
                "createdAt" to createdAtVal,
                "updatedAt" to now
            )
            if (companyId.isNotBlank()) {
                credPayload["companyId"] = companyId
                credPayload["companyName"] = companyName.trim().take(120)
            }
            credRef.set(credPayload).await()

            val wsUpdates = mutableMapOf<String, Any>()
            if (memberUid != workspace.ownerUid && workspace.roleCodeForUser(memberUid) != effectiveRole) {
                wsUpdates["memberRoles.$memberUid"] = effectiveRole
            }
            if (companyId.isNotBlank() && workspace.companyIdForUser(memberUid) != companyId) {
                wsUpdates["memberCompanyIds.$memberUid"] = companyId
            }
            if (wsUpdates.isNotEmpty()) {
                if (workspace.securityPinHash.isNotBlank()) {
                    wsUpdates["securityPinHash"] = ""
                }
                wsUpdates["updatedAt"] = now
                db.collection("workspaces").document(workspace.id).update(wsUpdates).await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyMemberWorkspaceCredential(
        workspace: SharedWorkspace,
        usernameInput: String,
        passwordInput: String
    ): Result<WorkspaceMemberCredential> {
        val uid = requireUserId()
        ensureAuthTokenReady(forceRefresh = false)
        val cleanUsername = ProjectSecurityHelper.normalizeUsername(usernameInput)
        if (!ProjectSecurityHelper.isValidUsername(cleanUsername)) {
            return Result.failure(IllegalArgumentException("Ingresa un usuario válido."))
        }
        if (!ProjectSecurityHelper.isValidPassword(passwordInput)) {
            return Result.failure(IllegalArgumentException("Ingresa tu clave (mínimo 4 caracteres)."))
        }
        val path = "workspaces/${workspace.id}/member_credentials/$uid"
        return try {
            val docRef = db.collection("workspaces").document(workspace.id)
                .collection("member_credentials").document(uid)
            val snap = runCatching { docRef.get(Source.SERVER).await() }
                .getOrElse { docRef.get().await() }
            if (!snap.exists()) {
                return Result.failure(
                    IllegalStateException("Gerencia aún no te ha asignado un usuario y clave en '${workspace.name}'. Solicítalo en Equipo y Roles.")
                )
            }
            val cred = snap.toObject(WorkspaceMemberCredential::class.java)
                ?: return Result.failure(IllegalStateException("No se pudo leer tu credencial asignada."))
            if (!cred.active) {
                return Result.failure(IllegalStateException("Tu credencial en este proyecto está desactivada por Gerencia."))
            }
            if (!cred.username.equals(cleanUsername, ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("Usuario incorrecto para este proyecto."))
            }
            val computed = ProjectSecurityHelper.hashMemberPassword(cred.passwordSalt, passwordInput)
            if (computed != cred.passwordHash) {
                return Result.failure(IllegalArgumentException("Clave incorrecta para @$cleanUsername."))
            }
            Result.success(cred)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(
        workspace: SharedWorkspace,
        memberUid: String,
        newRoleCode: String,
        companyId: String? = null,
        companyName: String = ""
    ): Result<Unit> {
        if (memberUid == workspace.ownerUid) {
            return Result.failure(IllegalArgumentException("El propietario siempre conserva el rol Gerencia General."))
        }
        val cleanRole = newRoleCode.trim().uppercase(Locale.ROOT)
        if (!isValidRoleCodeForWorkspace(workspace, cleanRole)) {
            return Result.failure(IllegalArgumentException("El rol '$cleanRole' no existe en este proyecto."))
        }
        val path = "workspaces/${workspace.id}"
        val now = FieldValue.serverTimestamp()
        return try {
            val wsUpdates = mutableMapOf<String, Any>(
                "memberRoles.$memberUid" to cleanRole,
                "updatedAt" to now
            )
            if (companyId != null) {
                if (companyId.isBlank()) {
                    wsUpdates["memberCompanyIds.$memberUid"] = FieldValue.delete()
                } else {
                    wsUpdates["memberCompanyIds.$memberUid"] = companyId
                }
            }
            if (workspace.securityPinHash.isNotBlank()) {
                wsUpdates["securityPinHash"] = ""
            }
            db.collection("workspaces").document(workspace.id).update(wsUpdates).await()

            // Best-effort sync of credential assignedRole/company so the member table stays consistent
            runCatching {
                val credRef = db.collection("workspaces").document(workspace.id)
                    .collection("member_credentials").document(memberUid)
                val snap = credRef.get().await()
                if (snap.exists()) {
                    val credUpdates = mutableMapOf<String, Any>(
                        "assignedRole" to cleanRole,
                        "updatedAt" to now
                    )
                    if (companyId != null && companyId.isNotBlank()) {
                        credUpdates["companyId"] = companyId
                        credUpdates["companyName"] = companyName.trim().take(120)
                    }
                    credRef.update(credUpdates).await()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeMember(
        workspace: SharedWorkspace,
        memberUid: String
    ): Result<Unit> {
        if (memberUid == workspace.ownerUid) {
            return Result.failure(IllegalArgumentException("No puedes remover al propietario del espacio."))
        }
        val path = "workspaces/${workspace.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "memberUids" to FieldValue.arrayRemove(memberUid),
                "memberRoles.$memberUid" to FieldValue.delete(),
                "memberNames.$memberUid" to FieldValue.delete(),
                "memberEmails.$memberUid" to FieldValue.delete(),
                "memberCompanyIds.$memberUid" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (workspace.securityPinHash.isNotBlank()) {
                updates["securityPinHash"] = ""
            }
            db.collection("workspaces").document(workspace.id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Permanently removes AND blocks a user (by UID and lowercase email) from re-entering this workspace
     * even if they still have an active invite code. Enforced both in client and Firestore security rules.
     */
    suspend fun blockMember(
        workspace: SharedWorkspace,
        memberUid: String,
        memberEmail: String
    ): Result<Unit> {
        if (memberUid == workspace.ownerUid) {
            return Result.failure(IllegalArgumentException("No puedes bloquear al propietario del proyecto."))
        }
        val path = "workspaces/${workspace.id}"
        val cleanEmail = memberEmail.trim().lowercase(Locale.ROOT)
        return try {
            val updates = mutableMapOf<String, Any>(
                "memberUids" to FieldValue.arrayRemove(memberUid),
                "memberRoles.$memberUid" to FieldValue.delete(),
                "memberNames.$memberUid" to FieldValue.delete(),
                "memberEmails.$memberUid" to FieldValue.delete(),
                "memberCompanyIds.$memberUid" to FieldValue.delete(),
                "blockedUids" to FieldValue.arrayUnion(memberUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanEmail.isNotBlank()) {
                updates["blockedEmails"] = FieldValue.arrayUnion(cleanEmail)
            }
            if (workspace.securityPinHash.isNotBlank()) {
                updates["securityPinHash"] = ""
            }
            db.collection("workspaces").document(workspace.id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(
        workspace: SharedWorkspace,
        targetUid: String?,
        targetEmail: String?
    ): Result<Unit> {
        val path = "workspaces/${workspace.id}"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (!targetUid.isNullOrBlank()) {
                updates["blockedUids"] = FieldValue.arrayRemove(targetUid)
            }
            if (!targetEmail.isNullOrBlank()) {
                updates["blockedEmails"] = FieldValue.arrayRemove(targetEmail.trim().lowercase(Locale.ROOT))
            }
            if (workspace.securityPinHash.isNotBlank()) {
                updates["securityPinHash"] = ""
            }
            db.collection("workspaces").document(workspace.id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRolePermissions(
        workspace: SharedWorkspace,
        roleCode: String,
        allowedModuleCodes: List<String>
    ): Result<Unit> {
        val cleanRole = roleCode.trim().uppercase(Locale.ROOT)
        if (!isValidRoleCodeForWorkspace(workspace, cleanRole)) {
            return Result.failure(IllegalArgumentException("Rol '$cleanRole' no válido."))
        }
        val path = "workspaces/${workspace.id}"
        val normalizedModules = (allowedModuleCodes + ErpModuleKey.DASHBOARD.code)
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .distinct()
        val updatedMap = workspace.rolePermissions.toMutableMap()
        updatedMap[cleanRole] = normalizedModules
        return try {
            val updates = mutableMapOf<String, Any>(
                "rolePermissions" to updatedMap,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            workspace.customRoleForCode(cleanRole)?.let { existingCustom ->
                updates["customRoles.$cleanRole"] = existingCustom.copy(allowedModules = normalizedModules).toMap()
            }
            if (workspace.securityPinHash.isNotBlank()) {
                updates["securityPinHash"] = ""
            }
            db.collection("workspaces").document(workspace.id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCustomRole(
        workspace: SharedWorkspace,
        roleDef: CustomRoleDefinition
    ): Result<CustomRoleDefinition> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo Gerencia (Propietario) puede crear o editar roles personalizados."))
        }
        val cleanLabel = roleDef.label.trim().take(48)
        if (cleanLabel.length < 2) {
            return Result.failure(IllegalArgumentException("Escribe un nombre válido para el rol (mínimo 2 caracteres)."))
        }
        val code = if (roleDef.code.trim().uppercase(Locale.ROOT).matches(CUSTOM_ROLE_REGEX)) {
            roleDef.code.trim().uppercase(Locale.ROOT)
        } else {
            buildCustomRoleCode(cleanLabel)
        }
        val existingCount = workspace.customRoles.size
        if (code !in workspace.customRoles && existingCount >= 30) {
            return Result.failure(IllegalStateException("Alcanzaste el límite de 30 roles personalizados por proyecto."))
        }
        val cleanModules = (roleDef.allowedModules + ErpModuleKey.DASHBOARD.code)
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .distinct()
        val sanitized = roleDef.copy(
            code = code,
            label = cleanLabel,
            description = roleDef.description.trim().take(160),
            allowedModules = cleanModules
        )
        val path = "workspaces/${workspace.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "customRoles.$code" to sanitized.toMap(),
                "rolePermissions.$code" to cleanModules,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (workspace.securityPinHash.isNotBlank()) {
                updates["securityPinHash"] = ""
            }
            db.collection("workspaces").document(workspace.id).update(updates).await()
            Result.success(sanitized)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomRole(
        workspace: SharedWorkspace,
        roleCode: String
    ): Result<Unit> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo Gerencia (Propietario) puede eliminar roles personalizados."))
        }
        val cleanRole = roleCode.trim().uppercase(Locale.ROOT)
        if (!cleanRole.matches(CUSTOM_ROLE_REGEX)) {
            return Result.failure(IllegalArgumentException("Los roles predeterminados del sistema no se pueden eliminar."))
        }
        val assignedMembers = workspace.memberRoles.filterValues { it.equals(cleanRole, ignoreCase = true) }
        if (assignedMembers.isNotEmpty()) {
            return Result.failure(
                IllegalStateException("Hay ${assignedMembers.size} miembro(s) con este rol. Reasígnalos primero antes de eliminarlo.")
            )
        }
        val path = "workspaces/${workspace.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "customRoles.$cleanRole" to FieldValue.delete(),
                "rolePermissions.$cleanRole" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (workspace.securityPinHash.isNotBlank()) {
                updates["securityPinHash"] = ""
            }
            db.collection("workspaces").document(workspace.id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun isValidRoleCodeForWorkspace(workspace: SharedWorkspace, roleCode: String): Boolean {
        val isBuiltIn = ErpUserRole.entries.any { it.code == roleCode }
        if (isBuiltIn) return true
        return roleCode.matches(CUSTOM_ROLE_REGEX) && workspace.customRoles.containsKey(roleCode)
    }

    private fun buildCustomRoleCode(label: String): String {
        val deaccented = Normalizer.normalize(label, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val slug = deaccented.uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9]+"), "_")
            .trim('_')
            .take(34)
            .ifBlank { "ROL" }
        val suffix = (1000..9999).random()
        return "CUSTOM_${slug}_$suffix".take(48)
    }

    private fun generateUniqueCodeForCompany(companyShortName: String): String {
        val deaccented = Normalizer.normalize(companyShortName, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val slug = deaccented.uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9]"), "")
            .take(6)
            .ifBlank { "EMP" }
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        val randPart = buildString {
            repeat(6) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
        return "KLP-$slug-$randPart".take(32)
    }

    enum class PinVerifyStatus { MATCH, MISMATCH, NOT_CONFIGURED }

    suspend fun setProjectSecurityPin(
        workspace: SharedWorkspace,
        rawPin: String
    ): Result<Unit> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo el propietario del proyecto puede configurar el PIN de seguridad."))
        }
        val clean = rawPin.trim().filter { it.isDigit() }
        if (!ProjectSecurityHelper.isValidPinFormat(clean)) {
            return Result.failure(IllegalArgumentException("El PIN debe tener entre 4 y 6 dígitos numéricos."))
        }
        val hash = ProjectSecurityHelper.hashPin(workspace.id, clean)
        val now = FieldValue.serverTimestamp()
        val pinRef = db.collection("workspaces").document(workspace.id)
            .collection("private_security").document("pin")
        val path = pinRef.path
        return try {
            pinRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "pinHash" to hash,
                    "updatedAt" to now
                )
            ).await()
            val wsUpdate = mutableMapOf<String, Any>(
                "hasSecurityPin" to true,
                "securityPinHash" to "",
                "updatedAt" to now
            )
            db.collection("workspaces").document(workspace.id)
                .update(wsUpdate).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyProjectSecurityPin(
        workspace: SharedWorkspace,
        rawPin: String
    ): Result<PinVerifyStatus> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo el propietario puede verificar el PIN del proyecto."))
        }
        val clean = rawPin.trim().filter { it.isDigit() }
        if (!ProjectSecurityHelper.isValidPinFormat(clean)) {
            return Result.success(PinVerifyStatus.MISMATCH)
        }
        val expectedHash = ProjectSecurityHelper.hashPin(workspace.id, clean)
        val pinRef = db.collection("workspaces").document(workspace.id)
            .collection("private_security").document("pin")
        return try {
            val snap = runCatching { pinRef.get(Source.SERVER).await() }
                .getOrElse { pinRef.get().await() }
            if (snap.exists()) {
                val stored = snap.getString("pinHash").orEmpty().trim()
                if (stored.isBlank()) {
                    return Result.success(PinVerifyStatus.NOT_CONFIGURED)
                }
                val ok = stored.equals(expectedHash, ignoreCase = true)
                return Result.success(if (ok) PinVerifyStatus.MATCH else PinVerifyStatus.MISMATCH)
            }
            // Legacy migration fallback for workspaces created before private_security/pin
            if (workspace.securityPinHash.isNotBlank()) {
                val ok = workspace.securityPinHash.trim().equals(expectedHash, ignoreCase = true)
                if (ok) {
                    runCatching {
                        pinRef.set(
                            mapOf(
                                "ownerUid" to uid,
                                "pinHash" to expectedHash,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        db.collection("workspaces").document(workspace.id)
                            .update(
                                mapOf(
                                    "hasSecurityPin" to true,
                                    "securityPinHash" to "",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                    }
                }
                return Result.success(if (ok) PinVerifyStatus.MATCH else PinVerifyStatus.MISMATCH)
            }
            Result.success(PinVerifyStatus.NOT_CONFIGURED)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, pinRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkspaceMetadata(
        workspace: SharedWorkspace,
        newName: String,
        newDescription: String
    ): Result<Unit> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo el propietario puede editar el proyecto."))
        }
        val cleanName = newName.trim().take(100)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("El nombre del proyecto debe tener al menos 2 caracteres."))
        }
        val path = "workspaces/${workspace.id}"
        return try {
            db.collection("workspaces").document(workspace.id)
                .update(
                    mapOf(
                        "name" to cleanName,
                        "description" to newDescription.trim().take(240),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkspace(workspace: SharedWorkspace): Result<Unit> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo el propietario puede borrar el proyecto."))
        }
        val path = "workspaces/${workspace.id}"
        return try {
            // Delete invite codes owned by this user for this workspace
            val codes = runCatching {
                db.collection("invite_codes")
                    .whereEqualTo("ownerUid", uid)
                    .get()
                    .await()
                    .documents
                    .filter { it.getString("workspaceId") == workspace.id }
            }.getOrDefault(emptyList())
            codes.chunked(350).forEach { chunk ->
                val b = db.batch()
                chunk.forEach { b.delete(it.reference) }
                b.commit().await()
            }
            db.collection("workspaces").document(workspace.id).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        private val CUSTOM_ROLE_REGEX = Regex("^CUSTOM_[A-Z0-9_]{1,40}$")

        fun normalizeCode(raw: String): String =
            raw.trim()
                .uppercase(Locale.US)
                .replace(" ", "-")
                .replace(Regex("[^A-Z0-9_\\-]"), "")
                .take(32)
    }
}
