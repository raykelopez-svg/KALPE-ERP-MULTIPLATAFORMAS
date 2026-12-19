package com.kalpe.app.data.firebase

import android.content.Context
import androidx.annotation.Keep
import com.kalpe.app.data.model.ErpUserRole
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class LinkedOperatorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val passwordSalt: String = "",
    val passwordHash: String = "",
    val linkedGoogleEmail: String = "",
    val preferredRole: String = ErpUserRole.GERENCIA.code,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): ErpUserRole = ErpUserRole.fromCode(preferredRole)
}

data class LocalLinkedOperator(
    val id: String,
    val username: String,
    val displayName: String,
    val passwordSalt: String,
    val passwordHash: String,
    val linkedGoogleUid: String,
    val linkedGoogleEmail: String,
    val preferredRole: String
) {
    fun roleEnum(): ErpUserRole = ErpUserRole.fromCode(preferredRole)
}

object OperatorAccessManager {

    private const val PREFS_NAME = "nexuserp_operator_prefs"
    private const val KEY_PROFILES_JSON = "linked_operators_v1"
    private const val KEY_ACTIVE_USERNAME = "active_operator_username"
    private const val KEY_ACTIVE_DISPLAY_NAME = "active_operator_display_name"
    private const val KEY_ACTIVE_ROLE = "active_operator_role"
    private const val KEY_ACTIVE_UID = "active_operator_uid"

    private val _activeOperator = MutableStateFlow<LocalLinkedOperator?>(null)
    val activeOperator: StateFlow<LocalLinkedOperator?> = _activeOperator.asStateFlow()

    fun normalizeUsername(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9._-]"), "")

    fun isValidUsername(raw: String): Boolean {
        val clean = normalizeUsername(raw)
        return clean.length in 3..32 && clean == raw.trim().lowercase(Locale.US)
    }

    fun isValidPassword(raw: String): Boolean = raw.trim().length in 4..32

    fun generateSalt(): String {
        val bytes = ByteArray(12)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPassword(salt: String, rawPassword: String): String {
        val payload = "${salt.trim()}|NEXUSERP_OPERATOR_V1|${rawPassword.trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun docIdForUsername(username: String): String =
        "op_" + normalizeUsername(username).replace('.', '_')

    @Volatile
    private var cachedProfiles: List<LocalLinkedOperator>? = null

    fun getCachedProfilesOrNull(): List<LocalLinkedOperator>? = cachedProfiles

    fun preloadLocalProfiles(context: Context): List<LocalLinkedOperator> =
        listLocalProfiles(context)

    fun listLocalProfiles(context: Context): List<LocalLinkedOperator> {
        cachedProfiles?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROFILES_JSON, null).orEmpty()
        if (raw.isBlank()) {
            cachedProfiles = emptyList()
            return emptyList()
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uname = obj.optString("username", "").trim()
                    val uid = obj.optString("linkedGoogleUid", "").trim()
                    if (uname.isNotBlank() && uid.isNotBlank()) {
                        add(
                            LocalLinkedOperator(
                                id = obj.optString("id", docIdForUsername(uname)),
                                username = uname,
                                displayName = obj.optString("displayName", uname),
                                passwordSalt = obj.optString("passwordSalt", ""),
                                passwordHash = obj.optString("passwordHash", ""),
                                linkedGoogleUid = uid,
                                linkedGoogleEmail = obj.optString("linkedGoogleEmail", ""),
                                preferredRole = obj.optString("preferredRole", ErpUserRole.GERENCIA.code)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
        cachedProfiles = parsed
        return parsed
    }

    private fun saveLocalProfiles(context: Context, list: List<LocalLinkedOperator>) {
        cachedProfiles = list.toList()
        val arr = JSONArray()
        list.forEach { op ->
            arr.put(
                JSONObject().apply {
                    put("id", op.id)
                    put("username", op.username)
                    put("displayName", op.displayName)
                    put("passwordSalt", op.passwordSalt)
                    put("passwordHash", op.passwordHash)
                    put("linkedGoogleUid", op.linkedGoogleUid)
                    put("linkedGoogleEmail", op.linkedGoogleEmail)
                    put("preferredRole", op.preferredRole)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILES_JSON, arr.toString())
            .apply()
    }

    fun upsertLocalProfile(context: Context, profile: LocalLinkedOperator) {
        val current = listLocalProfiles(context).toMutableList()
        val idx = current.indexOfFirst {
            it.username.equals(profile.username, ignoreCase = true) &&
                it.linkedGoogleUid == profile.linkedGoogleUid
        }
        if (idx >= 0) current[idx] = profile else current.add(0, profile)
        saveLocalProfiles(context, current)
    }

    fun deleteLocalProfile(context: Context, username: String, uid: String) {
        val remaining = listLocalProfiles(context).filterNot {
            it.username.equals(username, ignoreCase = true) && it.linkedGoogleUid == uid
        }
        saveLocalProfiles(context, remaining)
        if (_activeOperator.value?.username.equals(username, ignoreCase = true)) {
            clearActiveOperator(context)
        }
    }

    fun verifyLocalCredentials(
        context: Context,
        rawUsername: String,
        rawPassword: String
    ): Result<LocalLinkedOperator> {
        val uname = normalizeUsername(rawUsername)
        if (uname.length < 3) {
            return Result.failure(IllegalArgumentException("Ingresa un usuario válido (mínimo 3 caracteres)."))
        }
        if (!isValidPassword(rawPassword)) {
            return Result.failure(IllegalArgumentException("La clave debe tener al menos 4 caracteres."))
        }
        val candidates = listLocalProfiles(context).filter { it.username == uname }
        if (candidates.isEmpty()) {
            return Result.failure(
                IllegalStateException("Usuario '$uname' no vinculado en este dispositivo. Usa 'Crear Usuario y Vincular con Google' o inicia primero con Google para sincronizarlo.")
            )
        }
        val matched = candidates.firstOrNull { op ->
            hashPassword(op.passwordSalt, rawPassword) == op.passwordHash
        } ?: return Result.failure(IllegalArgumentException("Clave incorrecta para el usuario '$uname'."))
        return Result.success(matched)
    }

    fun setActiveOperator(context: Context, profile: LocalLinkedOperator?) {
        _activeOperator.value = profile
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (profile == null) {
            prefs.edit()
                .remove(KEY_ACTIVE_USERNAME)
                .remove(KEY_ACTIVE_DISPLAY_NAME)
                .remove(KEY_ACTIVE_ROLE)
                .remove(KEY_ACTIVE_UID)
                .apply()
        } else {
            prefs.edit()
                .putString(KEY_ACTIVE_USERNAME, profile.username)
                .putString(KEY_ACTIVE_DISPLAY_NAME, profile.displayName)
                .putString(KEY_ACTIVE_ROLE, profile.preferredRole)
                .putString(KEY_ACTIVE_UID, profile.linkedGoogleUid)
                .apply()
        }
    }

    fun clearActiveOperator(context: Context) = setActiveOperator(context, null)

    fun restoreActiveOperatorForUid(context: Context, uid: String): LocalLinkedOperator? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedUid = prefs.getString(KEY_ACTIVE_UID, null) ?: return null
        if (savedUid != uid) return null
        val savedUsername = prefs.getString(KEY_ACTIVE_USERNAME, null) ?: return null
        val found = listLocalProfiles(context).firstOrNull {
            it.linkedGoogleUid == uid && it.username.equals(savedUsername, ignoreCase = true)
        }
        _activeOperator.value = found
        return found
    }

    suspend fun linkAndSaveOperatorToCloud(
        context: Context,
        rawUsername: String,
        displayName: String,
        rawPassword: String,
        preferredRole: ErpUserRole
    ): Result<LocalLinkedOperator> = withContext(Dispatchers.IO) {
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Debes vincular una cuenta de Google primero."))
            val uname = normalizeUsername(rawUsername)
            if (!isValidUsername(rawUsername)) {
                return@withContext Result.failure(
                    IllegalArgumentException("Usuario inválido. Usa 3 a 32 caracteres: letras minúsculas, números, punto o guion.")
                )
            }
            if (displayName.trim().length < 2) {
                return@withContext Result.failure(IllegalArgumentException("Ingresa el nombre completo del usuario."))
            }
            if (!isValidPassword(rawPassword)) {
                return@withContext Result.failure(IllegalArgumentException("La clave debe tener entre 4 y 32 caracteres."))
            }

            val salt = generateSalt()
            val hash = hashPassword(salt, rawPassword)
            val docId = docIdForUsername(uname)
            val email = user.email.orEmpty()
            val db = FirestoreProvider.get(context)
            val payload = hashMapOf(
                "userId" to user.uid,
                "username" to uname,
                "displayName" to displayName.trim().take(80),
                "passwordSalt" to salt,
                "passwordHash" to hash,
                "linkedGoogleEmail" to email,
                "preferredRole" to preferredRole.code,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users")
                .document(user.uid)
                .collection("operator_profiles")
                .document(docId)
                .set(payload)
                .await()

            val local = LocalLinkedOperator(
                id = docId,
                username = uname,
                displayName = displayName.trim().take(80),
                passwordSalt = salt,
                passwordHash = hash,
                linkedGoogleUid = user.uid,
                linkedGoogleEmail = email,
                preferredRole = preferredRole.code
            )
            upsertLocalProfile(context, local)
            setActiveOperator(context, local)
            Result.success(local)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncCloudOperatorsToLocal(context: Context): List<LocalLinkedOperator> = withContext(Dispatchers.IO) {
        val user = Firebase.auth.currentUser ?: return@withContext emptyList()
        return@withContext runCatching {
            val db = FirestoreProvider.get(context)
            val snap = db.collection("users")
                .document(user.uid)
                .collection("operator_profiles")
                .get()
                .await()
            val cloudList = snap.toObjects(LinkedOperatorProfile::class.java)
                .filter { it.active && it.username.isNotBlank() && it.passwordHash.isNotBlank() }
                .map { item ->
                    LocalLinkedOperator(
                        id = item.id.ifBlank { docIdForUsername(item.username) },
                        username = normalizeUsername(item.username),
                        displayName = item.displayName.ifBlank { item.username },
                        passwordSalt = item.passwordSalt,
                        passwordHash = item.passwordHash,
                        linkedGoogleUid = item.userId.ifBlank { user.uid },
                        linkedGoogleEmail = item.linkedGoogleEmail.ifBlank { user.email.orEmpty() },
                        preferredRole = item.preferredRole.ifBlank { ErpUserRole.GERENCIA.code }
                    )
                }
            cloudList.forEach { upsertLocalProfile(context, it) }
            restoreActiveOperatorForUid(context, user.uid)
            listLocalProfiles(context).filter { it.linkedGoogleUid == user.uid }
        }.getOrElse {
            restoreActiveOperatorForUid(context, user.uid)
            listLocalProfiles(context).filter { it.linkedGoogleUid == user.uid }
        }
    }

    suspend fun deleteOperatorFromCloud(context: Context, docId: String, username: String) = withContext(Dispatchers.IO) {
        val user = Firebase.auth.currentUser ?: return@withContext
        runCatching {
            FirestoreProvider.get(context)
                .collection("users")
                .document(user.uid)
                .collection("operator_profiles")
                .document(docId)
                .delete()
                .await()
        }
        deleteLocalProfile(context, username, user.uid)
    }
}
