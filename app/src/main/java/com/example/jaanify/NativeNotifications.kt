package com.jaanify.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.jaanify.shared.social.NativeAlert
import org.json.JSONArray
import org.json.JSONObject

internal object NativeNotifications {
    private const val MESSAGES = "jaanify_messages_v2"
    private const val PARTNER = "jaanify_partner_v2"
    private const val ACTIVITY = "jaanify_activity_v2"
    fun label(kind: String) = when (kind) {
        "direct_chat" -> "New message"
        "group_chat" -> "New group message"
        "partner_chat" -> "New partner message"
        "partner_invite" -> "Partner invitation"
        "partner_activity" -> "Partner activity"
        "native_call" -> "Incoming call"
        else -> null
    }
    fun channels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        listOf(MESSAGES to "Chat messages", PARTNER to "Partner activity", ACTIVITY to "Account activity").forEach { (id, name) ->
            manager.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                enableVibration(true)
            })
        }
        CallAlerts.channel(context)
    }
    fun target(kind: String, routeId: String?): JSONObject = JSONObject().apply {
        put("kind", when (kind) {
            "direct_chat" -> "direct_chat"
            "partner_chat" -> "partner_chat"
            "native_call" -> "incoming_call"
            else -> "notifications"
        })
        if (kind == "direct_chat") put("chatId", routeId)
    }
    @SuppressLint("MissingPermission")
    fun show(context: Context, uid: String, alert: NativeAlert) {
        if (!PushDevice.allowed(context) || PushDevice.currentOptIn(context) != uid) return
        val title = label(alert.kind) ?: return
        channels(context)
        val channel = when (alert.kind) {
            "direct_chat", "group_chat" -> MESSAGES
            "partner_chat", "partner_invite", "partner_activity" -> PARTNER
            else -> ACTIVITY
        }
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("target", target(alert.kind, alert.routeId).toString())
            .putExtra("recipientUid", uid).putExtra("eventId", alert.id)
        val pending = PendingIntent.getActivity(context, alert.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_jaanify).setContentTitle("Jaanify")
            .setContentText(title).setAutoCancel(true).setContentIntent(pending)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(if (alert.kind.endsWith("_chat")) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH).build()
        context.getSystemService(NotificationManager::class.java).notify("native:" + (alert.routeId ?: alert.kind), 0, notification)
    }
}

internal object PushInbox {
    private fun key(uid: String) = "inbox_" + uid
    @Synchronized fun read(context: Context, uid: String): List<NativeAlert> = runCatching {
        val entries = JSONArray(PushDevice.preferences(context).getString(key(uid), "[]"))
        List(entries.length()) { index ->
            val item = entries.getJSONObject(index)
            NativeAlert(item.getString("id"), item.getString("kind"), item.optString("routeId").ifBlank { null },
                item.getLong("receivedAt"), item.getBoolean("read"))
        }
    }.getOrDefault(emptyList())
    private fun save(context: Context, uid: String, alerts: List<NativeAlert>) {
        val entries = JSONArray()
        alerts.take(80).forEach { alert ->
            entries.put(JSONObject().put("id", alert.id).put("kind", alert.kind)
                .put("routeId", alert.routeId.orEmpty()).put("receivedAt", alert.receivedAt).put("read", alert.read))
        }
        PushDevice.preferences(context).edit().putString(key(uid), entries.toString()).apply()
    }
    @Synchronized fun record(context: Context, uid: String, id: String, kind: String, routeId: String?): NativeAlert? {
        if (PushDevice.currentOptIn(context) != uid || PushDevice.cleanupPending(context)) return null
        if (!id.matches(Regex("[A-Za-z0-9_-]{1,160}")) || NativeNotifications.label(kind) == null) return null
        if (kind == "direct_chat" && routeId?.matches(Regex("[A-Za-z0-9_-]{1,256}")) != true) return null
        val existing = read(context, uid)
        if (existing.any { it.id == id }) return null
        val alert = NativeAlert(id, kind, if (kind == "direct_chat") routeId else null, System.currentTimeMillis(), false)
        save(context, uid, listOf(alert) + existing)
        return alert
    }
    @Synchronized fun markRead(context: Context, uid: String, id: String) =
        save(context, uid, read(context, uid).map { if (it.id == id) it.copy(read = true) else it })
    @Synchronized fun clear(context: Context, uid: String) {
        PushDevice.preferences(context).edit().remove(key(uid)).apply()
    }
}
