package com.jaanify.app

import android.os.Bundle
import android.content.Intent
import com.google.firebase.firestore.FirebaseFirestore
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
    private var push: NativePushController? = null
    private var social: AndroidSocialGateway? = null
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
            val controller = NativePushController(this, auth)
            push = controller
            social = AndroidSocialGateway(auth, FirebaseFirestore.getInstance(), controller)
            controller.handleIntent(intent)
            AndroidFirebaseAuthGateway(this, auth, controller)
        } else null
        setContent { JaanifyApp(authGateway = authGateway, socialGateway = social) }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        push?.handleIntent(intent)
    }
    override fun onDestroy() {
        push?.close()
        authGateway?.close()
        super.onDestroy()
    }
}
