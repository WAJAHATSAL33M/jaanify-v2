package com.jaanify.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.jaanify.shared.auth.AuthFailure
import com.jaanify.shared.social.NotificationRoute
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

internal const val ALERT_CHANNEL = "jaanify_alerts"

internal object PushDevice {
    fun preferences(context: Context) = context.getSharedPreferences("jaanify_native_push", Context.MODE_PRIVATE)
    fun currentOptIn(context: Context): String? = preferences(context).getString("uid", null)
    fun cleanupPending(context: Context) = preferences(context).getBoolean("cleanup_pending", false)
    @Synchronized fun deviceId(context: Context): String {
        val prefs = preferences(context)
        return prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }
    }
    fun allowed(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    fun channel(context: Context) {
        val channel = NotificationChannel(ALERT_CHANNEL, "Jaanify alerts", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Messages, partner activity and call alerts"
        channel.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
    fun ref(context: Context, uid: String) = FirebaseFirestore.getInstance().collection("pushTokens")
        .document(uid).collection("devices").document(deviceId(context))
    fun payload(token: String) = mapOf("token" to token, "platform" to "android", "updatedAt" to FieldValue.serverTimestamp())
}

class NativePushController(private val activity: ComponentActivity, private val auth: FirebaseAuth) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _status = MutableStateFlow("Disabled")
    val status: StateFlow<String> = _status
    private val _route = MutableStateFlow<NotificationRoute?>(null)
    val route: StateFlow<NotificationRoute?> = _route
    private var job: Job? = null
    private var permissionUid: String? = null

    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val requested = permissionUid
        permissionUid = null
        if (granted && requested != null && auth.currentUser?.uid == requested) register(requested)
        else _status.value = "Notification permission not granted"
    }
    private val authListener = FirebaseAuth.AuthStateListener {
        val uid = it.currentUser?.uid
        if (uid == null || PushDevice.currentOptIn(activity) != uid) {
            job?.cancel()
            _status.value = "Disabled"
            FirebaseMessaging.getInstance().isAutoInitEnabled = false
        } else if (PushDevice.cleanupPending(activity)) _status.value = "Could not unregister. Turn off alerts in Android settings and retry."
        else if (PushDevice.allowed(activity)) register(uid)
        else _status.value = "Notification permission not granted"
    }
    init {
        PushDevice.channel(activity)
        auth.addAuthStateListener(authListener)
    }
    fun enable() {
        val uid = auth.currentUser?.uid ?: return
        if (PushDevice.cleanupPending(activity)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissionUid = uid
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (PushDevice.allowed(activity)) register(uid)
        else _status.value = "Notifications are disabled in Android settings"
    }
    private fun register(uid: String) {
        job?.cancel()
        job = scope.launch {
            _status.value = "Connecting notifications…"
            try {
                if (auth.currentUser?.uid != uid || !PushDevice.allowed(activity)) return@launch
                PushDevice.preferences(activity).edit().putString("uid", uid).apply()
                val messaging = FirebaseMessaging.getInstance()
                val token = messaging.token.await()
                if (auth.currentUser?.uid != uid) return@launch
                PushDevice.ref(activity, uid).set(PushDevice.payload(token)).await()
                if (auth.currentUser?.uid != uid) return@launch
                PushDevice.preferences(activity).edit().putString("uid", uid).apply()
                messaging.isAutoInitEnabled = true
                _status.value = "Enabled"
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { _status.value = "Could not connect notifications. Try again." }
        }
    }

    fun hasRegistrationOrPending(): Boolean = auth.currentUser?.uid?.let { PushDevice.currentOptIn(activity) == it } == true || job?.isActive == true

    suspend fun disable() {
        job?.cancelAndJoin()
        val uid = auth.currentUser?.uid
        val messaging = FirebaseMessaging.getInstance()
        messaging.isAutoInitEnabled = false
        PushDevice.preferences(activity).edit().putBoolean("cleanup_pending", true).apply()
        _status.value = "Disabling notifications…"
        val removed = if (uid == null) true else try {
            withTimeout(8_000) { PushDevice.ref(activity, uid).delete().await() }
            true
        } catch (e: TimeoutCancellationException) { false }
        catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        val revoked = try { withTimeout(8_000) { messaging.deleteToken().await() }; true }
            catch (e: TimeoutCancellationException) { false }
            catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        if (removed || revoked) {
            PushDevice.preferences(activity).edit().remove("uid").remove("cleanup_pending").apply()
            _status.value = "Disabled"
        }
        else {
            _status.value = "Could not unregister. Turn off alerts in Android settings and retry."
            throw AuthFailure(_status.value)
        }
        activity.getSystemService(NotificationManager::class.java).cancelAll()
    }

    fun handleIntent(intent: Intent?) {
        val raw = intent?.getStringExtra("target") ?: return
        intent.removeExtra("target")
        val route = runCatching {
            val value = JSONObject(raw)
            when (val kind = value.optString("kind")) {
                "direct_chat" -> NotificationRoute(kind, value.optString("chatId").takeIf { it.length in 1..256 && it.matches(Regex("[A-Za-z0-9_-]+")) } ?: return)
                "incoming_call" -> NotificationRoute(kind)
                "partner_chat", "notifications" -> NotificationRoute(kind)
                else -> null
            }
        }.getOrNull()
        if (route != null) _route.value = route
    }
    fun consumeRoute() { _route.value = null }
    fun close() {
        auth.removeAuthStateListener(authListener)
        scope.cancel()
    }
}
