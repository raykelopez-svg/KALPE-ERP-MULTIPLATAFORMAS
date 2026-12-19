package com.kalpe.app.data.repository

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.kalpe.app.data.firebase.FirestoreProvider
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.model.AuditLogEntry
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.EppRecord
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.viewmodel.HistoricalPageReducer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class PaginatedSlice<T>(
    val items: List<T>,
    val lastCursorSnapshot: DocumentSnapshot?,
    val hasMore: Boolean
)

/**
 * Dedicated cursor-based historical paginator (`orderBy(createdAt DESC).startAfter(cursor).limit(40)`)
 * keeping initial Firestore read counts bounded on large workspaces.
 */
class HistoricalPaginationRepository private constructor(
    private val dbProvider: Lazy<FirebaseFirestore>,
    private val workspaceSession: WorkspaceSession
) {
    constructor(context: Context, workspaceSession: WorkspaceSession) : this(
        lazy { FirestoreProvider.get(context) },
        workspaceSession
    )

    private val db: FirebaseFirestore get() = dbProvider.value
    private val auth by lazy { Firebase.auth }

    private suspend fun <T> fetchPage(
        subcollection: String,
        clazz: Class<T>,
        cursorSnapshot: DocumentSnapshot?,
        oldestCreatedAtFallback: Timestamp?,
        pageSize: Int = HistoricalPageReducer.DEFAULT_PAGE_SIZE
    ): Result<PaginatedSlice<T>> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sesión no iniciada."))
        val root = workspaceSession.resolveRoot(db, uid)
        val path = "${workspaceSession.resolvePathPrefix(uid)}/$subcollection"
        return try {
            var query: Query = root.collection(subcollection)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(pageSize.toLong())

            query = when {
                cursorSnapshot != null -> query.startAfter(cursorSnapshot)
                oldestCreatedAtFallback != null -> query.startAfter(oldestCreatedAtFallback)
                else -> query
            }

            val snap = query.get().await()
            val items = snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                PaginatedSlice(
                    items = items,
                    lastCursorSnapshot = snap.documents.lastOrNull(),
                    hasMore = HistoricalPageReducer.hasMorePages(snap.documents.size, pageSize)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchKardexPage(
        cursorSnapshot: DocumentSnapshot?,
        oldestCreatedAt: Timestamp?,
        pageSize: Int = HistoricalPageReducer.DEFAULT_PAGE_SIZE
    ): Result<PaginatedSlice<KardexMovement>> = fetchPage(
        subcollection = "kardex",
        clazz = KardexMovement::class.java,
        cursorSnapshot = cursorSnapshot,
        oldestCreatedAtFallback = oldestCreatedAt,
        pageSize = pageSize
    )

    suspend fun fetchDeliveryNotesPage(
        cursorSnapshot: DocumentSnapshot?,
        oldestCreatedAt: Timestamp?,
        pageSize: Int = HistoricalPageReducer.DEFAULT_PAGE_SIZE
    ): Result<PaginatedSlice<DeliveryNote>> = fetchPage(
        subcollection = "delivery_notes",
        clazz = DeliveryNote::class.java,
        cursorSnapshot = cursorSnapshot,
        oldestCreatedAtFallback = oldestCreatedAt,
        pageSize = pageSize
    )

    suspend fun fetchAuditLogsPage(
        cursorSnapshot: DocumentSnapshot?,
        oldestCreatedAt: Timestamp?,
        pageSize: Int = HistoricalPageReducer.DEFAULT_PAGE_SIZE
    ): Result<PaginatedSlice<AuditLogEntry>> = fetchPage(
        subcollection = "audit_logs",
        clazz = AuditLogEntry::class.java,
        cursorSnapshot = cursorSnapshot,
        oldestCreatedAtFallback = oldestCreatedAt,
        pageSize = pageSize
    )

    suspend fun fetchEppRecordsPage(
        cursorSnapshot: DocumentSnapshot?,
        oldestCreatedAt: Timestamp?,
        pageSize: Int = HistoricalPageReducer.DEFAULT_PAGE_SIZE
    ): Result<PaginatedSlice<EppRecord>> = fetchPage(
        subcollection = "epp_records",
        clazz = EppRecord::class.java,
        cursorSnapshot = cursorSnapshot,
        oldestCreatedAtFallback = oldestCreatedAt,
        pageSize = pageSize
    )
}
