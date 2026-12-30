package com.jaanify.app

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.concurrent.TimeUnit

/** Existing Jaanify Cloud Functions send notification + data messages. Android
 * delivers background notification payloads itself; this service handles foreground
 * messages and token rotation. It does not try to keep an always-on background process. */
class JaanifyMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (PushDevice.currentOptIn(this) != uid || PushDevice.cleanupPending(this) || !PushDevice.allowed(this)) return
        runCatching { Tasks.await(PushDevice.ref(this, uid).set(PushDevice.payload(token)), 10, TimeUnit.SECONDS) }
    }

    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (PushDevice.currentOptIn(this) != uid || PushDevice.cleanupPending(this) || !PushDevice.allowed(this)) return
        if (message.data["kind"] == "native_call") {
            if (BuildConfig.NATIVE_CALLS_ENABLED && message.data["recipientUid"] == uid) {
                val id = message.data["nativeCallId"] ?: return
                val until = message.data["ringUntil"]?.toLongOrNull() ?: return
                CallAlerts.show(this, id, until)
            }
            return
        }
        PushDevice.channel(this)
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        message.data["target"]?.let { intent.putExtra("target", it) }
        val requestCode = (message.messageId ?: System.nanoTime().toString()).hashCode()
        val pending = PendingIntent.getActivity(this, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Do not expose private message text on the lock screen or in app-generated foreground notifications.
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_jaanify).setContentTitle("Jaanify")
            .setContentText("You have a new alert").setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pending).build()
        getSystemService(NotificationManager::class.java).notify(requestCode, notification)
    }
}
