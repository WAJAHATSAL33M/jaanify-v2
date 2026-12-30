package com.jaanify.app

import android.app.Application
import com.google.firebase.FirebaseApp

class JaanifyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize once in the app process, before activities and messaging services.
        if (FirebaseApp.getApps(this).isNotEmpty()) {
            NativeAppCheck.install()
        }
    }
}
