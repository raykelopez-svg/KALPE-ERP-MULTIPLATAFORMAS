package com.kalpe.app.viewmodel

/**
 * Pagination UI state for bounded historical Firestore collections
 * (kardex, delivery_notes, audit_logs, epp_records).
 */
data class HistoricalPaginationUiState(
    val kardexArchivedCount: Int = 0,
    val kardexHasMore: Boolean = true,
    val kardexLoadingMore: Boolean = false,
    val deliveryNotesArchivedCount: Int = 0,
    val deliveryNotesHasMore: Boolean = true,
    val deliveryNotesLoadingMore: Boolean = false,
    val auditLogsArchivedCount: Int = 0,
    val auditLogsHasMore: Boolean = true,
    val auditLogsLoadingMore: Boolean = false,
    val eppRecordsArchivedCount: Int = 0,
    val eppRecordsHasMore: Boolean = true,
    val eppRecordsLoadingMore: Boolean = false
)

/**
 * Pure pagination reducer that merges a bounded live real-time stream (latest N docs)
 * with older cursor-paginated archive slices without duplicates.
 */
object HistoricalPageReducer {

    const val DEFAULT_PAGE_SIZE: Int = 40

    fun <T> mergeLiveAndArchived(
        liveItems: List<T>,
        archivedItems: List<T>,
        idSelector: (T) -> String,
        timestampMillisSelector: (T) -> Long
    ): List<T> {
        if (archivedItems.isEmpty()) {
            return liveItems.sortedByDescending(timestampMillisSelector)
        }
        val byId = LinkedHashMap<String, T>(liveItems.size + archivedItems.size)
        // Live real-time snapshot always takes precedence over previously fetched archive pages
        liveItems.forEach { item ->
            val id = idSelector(item)
            if (id.isNotBlank()) byId[id] = item
        }
        archivedItems.forEach { item ->
            val id = idSelector(item)
            if (id.isNotBlank() && id !in byId) {
                byId[id] = item
            }
        }
        return byId.values.sortedByDescending(timestampMillisSelector)
    }

    fun hasMorePages(fetchedCount: Int, requestedPageSize: Int = DEFAULT_PAGE_SIZE): Boolean {
        return fetchedCount >= requestedPageSize
    }
}
