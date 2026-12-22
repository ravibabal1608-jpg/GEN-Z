package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

class VibeApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ensureFirebaseInitialized(this)
    }

    companion object {
        private const val TAG = "VibeApplication"

        @Volatile
        var lastFirebaseInitError: String? = null
            private set

        @Synchronized
        fun ensureFirebaseInitialized(context: Context): Boolean {
            val appContext = context.applicationContext ?: context
            return try {
                if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                    lastFirebaseInitError = null
                    return true
                }
                val initialized = FirebaseApp.initializeApp(appContext)
                    ?: FirebaseOptions.fromResource(appContext)?.let { opts ->
                        FirebaseApp.initializeApp(appContext, opts)
                    }
                if (initialized != null) {
                    lastFirebaseInitError = null
                    true
                } else {
                    lastFirebaseInitError = "Firebase configuration could not be loaded."
                    Log.e(TAG, lastFirebaseInitError ?: "Firebase init returned null")
                    false
                }
            } catch (t: Throwable) {
                lastFirebaseInitError = t.message ?: t.javaClass.simpleName
                Log.e(TAG, "Firebase initialization failed safely", t)
                false
            }
        }
    }
}
