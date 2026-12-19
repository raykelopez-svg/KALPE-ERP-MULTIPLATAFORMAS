package com.kalpe.app.data.firebase

import android.content.Context
import com.kalpe.app.R
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Thread-safe singleton provider for the app's named Firestore database instance
 * (`R.string.firestore_database_id`). Sharing one instance across all repositories
 * avoids redundant lookup overhead and guarantees we never touch the unprovisioned
 * `(default)` database.
 */
object FirestoreProvider {
    @Volatile
    private var cachedInstance: FirebaseFirestore? = null

    fun get(context: Context): FirebaseFirestore {
        cachedInstance?.let { return it }
        return synchronized(this) {
            cachedInstance ?: FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            ).also { cachedInstance = it }
        }
    }
}
