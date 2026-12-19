package com.kalpe.app.data.repository

import android.content.Context
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Shared reactive session routing all ERP repositories between:
 * - Personal Mode: /users/{uid}/... (when activeWorkspaceId == null)
 * - Shared Team Workspace Mode: /workspaces/{workspaceId}/... (when activeWorkspaceId != null)
 */
class WorkspaceSession(context: Context, private val uid: String) {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(
            "nexuserp_workspace_session",
            Context.MODE_PRIVATE
        )
    }
    private val prefKey = "active_workspace_id_$uid"

    private val _activeWorkspaceId = MutableStateFlow<String?>(null)
    val activeWorkspaceId: StateFlow<String?> = _activeWorkspaceId.asStateFlow()

    suspend fun restoreSavedWorkspaceId() {
        val saved = withContext(Dispatchers.IO) {
            prefs.getString(prefKey, null)?.takeIf { it.isNotBlank() }
        }
        if (_activeWorkspaceId.value == null && saved != null) {
            _activeWorkspaceId.value = saved
        }
    }

    fun setActiveWorkspaceId(workspaceId: String?) {
        val clean = workspaceId?.trim()?.takeIf { it.isNotBlank() }
        if (clean == null) {
            prefs.edit().remove(prefKey).apply()
        } else {
            prefs.edit().putString(prefKey, clean).apply()
        }
        _activeWorkspaceId.value = clean
    }

    fun resolveRoot(db: FirebaseFirestore, userId: String, workspaceIdOverride: String? = _activeWorkspaceId.value): DocumentReference {
        val wsId = workspaceIdOverride?.takeIf { it.isNotBlank() }
        return if (wsId != null) {
            db.collection("workspaces").document(wsId)
        } else {
            db.collection("users").document(userId)
        }
    }

    fun resolvePathPrefix(userId: String, workspaceIdOverride: String? = _activeWorkspaceId.value): String {
        val wsId = workspaceIdOverride?.takeIf { it.isNotBlank() }
        return if (wsId != null) "workspaces/$wsId" else "users/$userId"
    }
}
