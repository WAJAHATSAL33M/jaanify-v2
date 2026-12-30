package com.jaanify.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.jaanify.shared.JaanifyApp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    private var authGateway: AndroidFirebaseAuthGateway? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        authGateway = if (FirebaseApp.getApps(this).isNotEmpty()) {
            val auth = FirebaseAuth.getInstance()
            if (BuildConfig.DEBUG) {
                val forceRecaptcha = BuildConfig.FORCE_RECAPTCHA_FOR_TESTING
                if (forceRecaptcha) {
                    // Exercise Firebase's verified web flow; never disable app verification.
                    auth.firebaseAuthSettings.forceRecaptchaFlowForTesting(true)
                }
                Log.i("JaanifyAuth", "Firebase project=${FirebaseApp.getInstance().options.projectId}; forceRecaptcha=$forceRecaptcha")
            }
            AndroidFirebaseAuthGateway(this, auth)
        } else null
        setContent { JaanifyApp(authGateway = authGateway) }
    }
    override fun onDestroy() {
        authGateway?.close()
        super.onDestroy()
    }
}
