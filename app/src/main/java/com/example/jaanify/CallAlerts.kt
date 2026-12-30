package com.jaanify.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat

internal object CallAlerts {
    private const val CHANNEL = "jaanify_native_calls"
    private fun notificationId(id: String) = ("native_call:" + id).hashCode()
    fun channel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Incoming Jaanify call alerts"
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            enableVibration(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
        }
        manager.createNotificationChannel(channel)
    }
    @SuppressLint("MissingPermission")
    fun show(context: Context, callId: String, ringUntil: Long) {
        val uid = PushDevice.currentOptIn(context) ?: return
        if (!PushDevice.allowed(context) || !callId.matches(Regex("[A-Za-z0-9_-]{1,128}"))) return
        val remaining = (ringUntil - System.currentTimeMillis()).coerceAtMost(45_000)
        if (remaining <= 0) return
        channel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("nativeCallId", callId)
            .putExtra("target", NativeNotifications.target("native_call", null).toString())
            .putExtra("recipientUid", uid).putExtra("eventId", "call_" + callId)
        val pending = PendingIntent.getActivity(context, notificationId(callId), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // This intentionally doesn't auto-accept or start capture from a background service.
        manager.notify(notificationId(callId), NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_jaanify).setContentTitle("Incoming Jaanify call")
            .setContentText("Open Jaanify to accept or decline").setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true).setTimeoutAfter(remaining).setContentIntent(pending).build())
    }
    fun cancel(context: Context, callId: String) {
        context.getSystemService(NotificationManager::class.java).cancel(notificationId(callId))
    }
}
