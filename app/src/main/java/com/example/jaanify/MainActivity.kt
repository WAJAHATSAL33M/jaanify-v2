package com.jaanify.app

import android.os.Bundle
import android.content.Intent
import com.google.firebase.firestore.FirebaseFirestore
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.jaanify.shared.JaanifyApp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    private var authGateway: AndroidFirebaseAuthGateway? = null
    private var push: NativePushController? = null
    private var social: AndroidSocialGateway? = null
    private var calls: AndroidCallController? = null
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
            if (BuildConfig.NATIVE_CALLS_ENABLED) calls = AndroidCallController(this, auth)
            controller.handleIntent(intent)
            AndroidFirebaseAuthGateway(this, auth, controller)
        } else null
        setContent {
            Box(Modifier.fillMaxSize()) {
                val callController = calls
                JaanifyApp(authGateway = authGateway, socialGateway = social, onStartCall = callController?.let { it::start })
                if (callController != null) NativeCallOverlay(callController)
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        push?.handleIntent(intent)
        calls?.refresh()
    }
    override fun onStart() {
        super.onStart()
        calls?.visible(true)
    }
    override fun onResume() {
        super.onResume()
        push?.refreshPermissionAndRegistration()
    }
    override fun onStop() {
        calls?.visible(false)
        super.onStop()
    }
    override fun onDestroy() {
        calls?.close()
        push?.close()
        authGateway?.close()
        super.onDestroy()
    }
}
