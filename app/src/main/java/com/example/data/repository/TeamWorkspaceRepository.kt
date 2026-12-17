package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.FirestoreProvider
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ErpUserRole
import com.example.data.model.SharedWorkspace
import com.example.data.model.WorkspaceInviteCode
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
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
        runCatching { user.getIdToken(forceRefresh).await() }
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
            for (attempt in 0 until 3) {
                try {
                    ensureAuthTokenReady(forceRefresh = attempt > 0)
                    val snap = db.collection("workspaces")
                        .whereArrayContains("memberUids", uid)
                        .get(Source.SERVER)
                        .await()
                    val list = snap.toObjects(SharedWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    return Result.success(list)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    if (attempt < 2) {
                        delay(450L * (attempt + 1))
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
        copyPersonalData: Boolean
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
            wsRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "name" to cleanName,
                    "description" to "",
                    "ownerName" to ownerName,
                    "securityPinHash" to "",
                    "hasSecurityPin" to false,
                    "memberUids" to listOf(uid),
                    "memberRoles" to mapOf(uid to ErpUserRole.GERENCIA.code),
                    "memberNames" to mapOf(uid to ownerName),
                    "memberEmails" to mapOf(uid to ownerEmail),
                    "blockedUids" to emptyList<String>(),
                    "blockedEmails" to emptyList<String>(),
                    "rolePermissions" to emptyMap<String, List<String>>(),
                    "lastJoinCode" to "",
                    "active" to true,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            ).await()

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
            "audit_logs"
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
     * Creates a custom human-readable invite code (and QR payload) for the given workspace and role.
     */
    suspend fun createCustomInviteCode(
        workspace: SharedWorkspace,
        rawCode: String,
        role: ErpUserRole,
        label: String,
        maxUses: Int,
        areaPosition: String = ""
    ): Result<String> {
        val uid = requireUserId()
        val normalized = normalizeCode(rawCode)
        if (normalized.length !in 4..32) {
            return Result.failure(
                IllegalArgumentException("El código debe tener entre 4 y 32 caracteres (letras, números o guiones).")
            )
        }
        val safeMax = maxUses.coerceIn(1, 500)
        val docRef = db.collection("invite_codes").document(normalized)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.failure(
                    IllegalArgumentException("El código '$normalized' ya existe. Elige otro código personalizado.")
                )
            }
            val now = FieldValue.serverTimestamp()
            docRef.set(
                mapOf(
                    "code" to normalized,
                    "workspaceId" to workspace.id,
                    "workspaceName" to workspace.name.take(100),
                    "ownerUid" to uid,
                    "assignedRole" to role.code,
                    "label" to label.trim().take(120),
                    "areaPosition" to areaPosition.trim().take(120),
                    "active" to true,
                    "maxUses" to safeMax,
                    "usedCount" to 0,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            ).await()
            Result.success(normalized)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "invite_codes/$normalized")
            Result.failure(e)
        }
    }

    suspend fun updateInviteCode(
        codeDoc: WorkspaceInviteCode,
        assignedRole: ErpUserRole,
        label: String,
        areaPosition: String,
        maxUses: Int,
        active: Boolean
    ): Result<Unit> {
        val path = "invite_codes/${codeDoc.code}"
        val safeMax = maxUses.coerceAtLeast(codeDoc.usedCount.coerceAtLeast(1)).coerceAtMost(500)
        return try {
            db.collection("invite_codes").document(codeDoc.code)
                .update(
                    mapOf(
                        "assignedRole" to assignedRole.code,
                        "label" to label.trim().take(120),
                        "areaPosition" to areaPosition.trim().take(120),
                        "maxUses" to safeMax,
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

    /**
     * Redeems either a typed code (e.g. "MANSERCA-ALM01") or a scanned QR payload
     * ("NEXUSERP:JOIN:MANSERCA-ALM01"), joins the shared workspace with the code's exact assignedRole,
     * and increments usedCount.
     */
    suspend fun joinWorkspaceByCode(rawInput: String): Result<Pair<String, String>> {
        val uid = requireUserId()
        val user = auth.currentUser
        val displayName = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")
            ?: "Usuario"
        val email = user?.email.orEmpty()

        val cleanedInput = rawInput.trim().removePrefix("NEXUSERP:JOIN:").removePrefix("nexuserp:join:")
        val code = normalizeCode(cleanedInput)
        if (code.length !in 4..32) {
            return Result.failure(IllegalArgumentException("Código de acceso inválido."))
        }

        val codeRef = db.collection("invite_codes").document(code)
        return try {
            val snap = codeRef.get().await()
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
                return Result.success(invite.workspaceId to invite.workspaceName)
            }

            val wsRef = db.collection("workspaces").document(invite.workspaceId)
            val now = FieldValue.serverTimestamp()
            wsRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "memberRoles.$uid" to invite.assignedRole,
                    "memberNames.$uid" to displayName,
                    "memberEmails.$uid" to email,
                    "lastJoinCode" to code,
                    "updatedAt" to now
                )
            ).await()

            // Increment usage counter on the invite code
            runCatching {
                codeRef.update(
                    mapOf(
                        "usedCount" to (invite.usedCount + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(invite.workspaceId to invite.workspaceName)
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return Result.failure(
                    IllegalStateException("Acceso denegado: tu cuenta no tiene permiso o fue bloqueada en este proyecto.")
                )
            }
            handleFirestoreError(e, OperationType.UPDATE, "workspaces")
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "workspaces")
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(
        workspace: SharedWorkspace,
        memberUid: String,
        newRole: ErpUserRole
    ): Result<Unit> {
        if (memberUid == workspace.ownerUid) {
            return Result.failure(IllegalArgumentException("El propietario siempre conserva el rol Gerencia General."))
        }
        val path = "workspaces/${workspace.id}"
        return try {
            db.collection("workspaces").document(workspace.id)
                .update(
                    mapOf(
                        "memberRoles.$memberUid" to newRole.code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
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
            db.collection("workspaces").document(workspace.id)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(memberUid),
                        "memberRoles.$memberUid" to FieldValue.delete(),
                        "memberNames.$memberUid" to FieldValue.delete(),
                        "memberEmails.$memberUid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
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
                "blockedUids" to FieldValue.arrayUnion(memberUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanEmail.isNotBlank()) {
                updates["blockedEmails"] = FieldValue.arrayUnion(cleanEmail)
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
            db.collection("workspaces").document(workspace.id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRolePermissions(
        workspace: SharedWorkspace,
        role: ErpUserRole,
        allowedModuleCodes: List<String>
    ): Result<Unit> {
        val path = "workspaces/${workspace.id}"
        val updatedMap = workspace.rolePermissions.toMutableMap()
        updatedMap[role.code] = allowedModuleCodes.distinct()
        return try {
            db.collection("workspaces").document(workspace.id)
                .update(
                    mapOf(
                        "rolePermissions" to updatedMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setProjectSecurityPin(
        workspace: SharedWorkspace,
        rawPin: String
    ): Result<Unit> {
        val uid = requireUserId()
        if (workspace.ownerUid != uid) {
            return Result.failure(IllegalStateException("Solo el propietario del proyecto puede configurar el PIN de seguridad."))
        }
        val clean = rawPin.trim()
        if (!com.example.data.model.ProjectSecurityHelper.isValidPinFormat(clean)) {
            return Result.failure(IllegalArgumentException("El PIN debe tener entre 4 y 6 dígitos numéricos."))
        }
        val hash = com.example.data.model.ProjectSecurityHelper.hashPin(workspace.id, clean)
        val path = "workspaces/${workspace.id}"
        return try {
            db.collection("workspaces").document(workspace.id)
                .update(
                    mapOf(
                        "securityPinHash" to hash,
                        "hasSecurityPin" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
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
        fun normalizeCode(raw: String): String =
            raw.trim()
                .uppercase(Locale.US)
                .replace(" ", "-")
                .replace(Regex("[^A-Z0-9_\\-]"), "")
                .take(32)
    }
}
