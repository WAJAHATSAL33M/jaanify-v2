package com.jaanify.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.content.SharedPreferences
import com.google.android.gms.tasks.Task
import com.google.firebase.functions.FirebaseFunctions
import com.jaanify.shared.social.NativeAlert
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
    fun secure(context: Context) = BuildConfig.NATIVE_SECURE_PUSH || preferences(context).getBoolean("secure_mode", false)
    fun synced(context: Context) { preferences(context).edit().putLong("last_sync", System.currentTimeMillis()).putBoolean("registered_secure", secure(context)).apply() }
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
        NativeNotifications.channels(context)
    }
    fun ref(context: Context, uid: String) = FirebaseFirestore.getInstance().collection("pushTokens")
        .document(uid).collection("devices").document(deviceId(context))
    fun registration(context: Context, uid: String, token: String): Task<*> =
        if (secure(context)) FirebaseFunctions.getInstance("us-central1").getHttpsCallable("nativeRegisterPush")
            .call(mapOf("deviceId" to deviceId(context), "token" to token))
        else ref(context, uid).set(payload(token))
    fun unregister(context: Context, uid: String): Task<*> =
        if (secure(context)) FirebaseFunctions.getInstance("us-central1").getHttpsCallable("nativeUnregisterPush")
            .call(mapOf("deviceId" to deviceId(context)))
        else ref(context, uid).delete()
    fun payload(token: String) = mapOf("token" to token, "platform" to "android", "updatedAt" to FieldValue.serverTimestamp())
}

class NativePushController(private val activity: ComponentActivity, private val auth: FirebaseAuth) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _status = MutableStateFlow("Disabled")
    val status: StateFlow<String> = _status
    private val _route = MutableStateFlow<NotificationRoute?>(null)
    val route: StateFlow<NotificationRoute?> = _route
    private val _inbox = MutableStateFlow<List<NativeAlert>>(emptyList())
    val inbox: StateFlow<List<NativeAlert>> = _inbox
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        val uid = auth.currentUser?.uid
        if (uid != null && key == "inbox_" + uid) scope.launch { updateInbox() }
    }
    private fun updateInbox() {
        _inbox.value = auth.currentUser?.uid?.let { PushInbox.read(activity, it) }.orEmpty()
    }
    private var lastUid: String? = auth.currentUser?.uid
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
        if (lastUid != uid) {
            lastUid?.let { previous -> PushInbox.clear(activity, previous) }
            lastUid = uid
            _route.value = null
            activity.getSystemService(NotificationManager::class.java).cancelAll()
        }
        updateInbox()
        refreshPermissionAndRegistration()
    }
    init {
        PushDevice.channel(activity)
        PushDevice.preferences(activity).registerOnSharedPreferenceChangeListener(prefListener)
        updateInbox()
        auth.addAuthStateListener(authListener)
    }
    fun refreshPermissionAndRegistration() {
        val uid = auth.currentUser?.uid
        if (uid == null || PushDevice.currentOptIn(activity) != uid) {
            job?.cancel()
            _status.value = "Disabled"
            FirebaseMessaging.getInstance().isAutoInitEnabled = false
            return
        }
        if (PushDevice.cleanupPending(activity)) {
            _status.value = "Could not unregister. Turn off alerts in Android settings and retry."
            return
        }
        if (!PushDevice.allowed(activity)) {
            job?.cancel()
            FirebaseMessaging.getInstance().isAutoInitEnabled = false
            activity.getSystemService(NotificationManager::class.java).cancelAll()
            _status.value = "Notification permission not granted"
            return
        }
        val prefs = PushDevice.preferences(activity)
        if (job?.isActive != true && (_status.value != "Enabled" ||
                prefs.getBoolean("registered_secure", false) != PushDevice.secure(activity) ||
                System.currentTimeMillis() - prefs.getLong("last_sync", 0L) > 43_200_000L)) register(uid)
    }
    fun openSettings() {
        activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
    }
    fun clearInbox() {
        auth.currentUser?.uid?.let { PushInbox.clear(activity, it) }
        activity.getSystemService(NotificationManager::class.java).cancelAll()
        updateInbox()
    }
    fun openAlert(alert: NativeAlert) {
        val uid = auth.currentUser?.uid ?: return
        val stored = PushInbox.read(activity, uid).firstOrNull { it.id == alert.id } ?: return
        PushInbox.markRead(activity, uid, stored.id)
        val target = NativeNotifications.target(stored.kind, stored.routeId)
        _route.value = NotificationRoute(target.getString("kind"), target.optString("chatId").ifBlank { null })
        updateInbox()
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
                PushDevice.preferences(activity).edit().putString("uid", uid)
                    .putBoolean("secure_mode", PushDevice.secure(activity)).apply()
                val messaging = FirebaseMessaging.getInstance()
                val token = withTimeout(12_000) { messaging.token.await() }
                if (auth.currentUser?.uid != uid) return@launch
                withTimeout(12_000) { PushDevice.registration(activity, uid, token).await() }
                if (auth.currentUser?.uid != uid) return@launch
                PushDevice.preferences(activity).edit().putString("uid", uid).apply()
                PushDevice.synced(activity)
                messaging.isAutoInitEnabled = true
                _status.value = "Enabled"
            } catch (_: TimeoutCancellationException) { _status.value = "Could not connect notifications. Try again." }
            catch (e: CancellationException) { throw e }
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
            withTimeout(8_000) { PushDevice.unregister(activity, uid).await() }
            true
        } catch (e: TimeoutCancellationException) { false }
        catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        val revoked = try { withTimeout(8_000) { messaging.deleteToken().await() }; true }
            catch (e: TimeoutCancellationException) { false }
            catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        clearInbox()
        _route.value = null
        if (removed || revoked) {
            PushDevice.preferences(activity).edit().remove("uid").remove("cleanup_pending").remove("last_sync").remove("registered_secure").apply()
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
        val uid = auth.currentUser?.uid ?: return
        if (PushDevice.currentOptIn(activity) != uid || PushDevice.cleanupPending(activity)) return
        val recipient = intent.getStringExtra("recipientUid")
        if (recipient != null && recipient != uid) return
        if (recipient == null && PushDevice.secure(activity)) return
        intent.getStringExtra("eventId")?.let { PushInbox.markRead(activity, uid, it) }
        intent.removeExtra("recipientUid")
        intent.removeExtra("eventId")
        val route = runCatching {
            val value = JSONObject(raw)
            when (val kind = value.optString("kind")) {
                "direct_chat" -> NotificationRoute(kind, value.optString("chatId").takeIf { it.length in 1..256 && it.matches(Regex("[A-Za-z0-9_-]+")) } ?: return)
                "incoming_call" -> NotificationRoute(kind)
                "partner_chat", "notifications" -> NotificationRoute(kind)
                "group_chat" -> NotificationRoute("notifications")
                else -> null
            }
        }.getOrNull()
        if (route != null) _route.value = route
    }
    fun consumeRoute() { _route.value = null }
    fun close() {
        PushDevice.preferences(activity).unregisterOnSharedPreferenceChangeListener(prefListener)
        auth.removeAuthStateListener(authListener)
        scope.cancel()
    }
}
