package com.jaanify.app

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal object NativeAppCheck {
    fun install() {
        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG_APP_CHECK) {
            // Opt-in for private test builds only. Register the generated token in
            // the test Firebase project, never in public logs or the repository.
            appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        } else {
            appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        }
    }
}
