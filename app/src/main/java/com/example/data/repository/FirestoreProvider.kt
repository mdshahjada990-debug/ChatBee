package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

object FirestoreProvider {
    private const val TAG = "FirestoreProvider"
    private const val OFFLINE_CACHE_SIZE_BYTES = 50L * 1024L * 1024L // 50 MB lean cache

    @Volatile
    private var configured = false

    fun getDatabase(context: Context): FirebaseFirestore {
        val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        if (!configured) {
            synchronized(this) {
                if (!configured) {
                    try {
                        val settings = firestoreSettings {
                            setLocalCacheSettings(
                                persistentCacheSettings {
                                    setSizeBytes(OFFLINE_CACHE_SIZE_BYTES)
                                }
                            )
                        }
                        db.firestoreSettings = settings
                    } catch (e: IllegalStateException) {
                        Log.d(TAG, "Firestore settings already applied: ${e.message}")
                    }
                    configured = true
                }
            }
        }
        return db
    }
}
