package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

/**
 * Safe Application entry point ensuring FirebaseApp initialization never crashes
 * when building standalone APKs (e.g., via GitHub Actions without google-services.json).
 */
class YasminApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            try {
                FirebaseApp.initializeApp(this)
            } catch (e: Exception) {
                Log.w("YasminApplication", "FirebaseApp not initialized (standalone APK mode): ${e.message}")
            }
        }
    }
}
