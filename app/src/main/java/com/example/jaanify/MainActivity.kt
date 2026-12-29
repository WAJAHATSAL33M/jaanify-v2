package com.jaanify.app

import android.os.Bundle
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
            AndroidFirebaseAuthGateway(this, FirebaseAuth.getInstance())
        } else null
        setContent { JaanifyApp(authGateway = authGateway) }
    }
    override fun onDestroy() {
        authGateway?.close()
        super.onDestroy()
    }
}
