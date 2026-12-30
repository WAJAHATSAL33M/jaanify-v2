package com.jaanify.shared.social

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class Remote<T>(val data: T? = null, val error: String? = null, val cached: Boolean = false)
data class Peer(val uid: String, val name: String, val username: String)
data class DirectThread(
    val id: String, val peerId: String, val name: String, val preview: String,
    val timestamp: Long, val unread: Int, val archived: Boolean, val protected: Boolean, val displayTime: String = ""
)
data class DirectMessage(
    val id: String, val author: String, val text: String, val timestamp: Long,
    val readBy: List<String>, val deleted: Boolean, val attachment: String?,
    val pending: Boolean, val displayTime: String = ""
)
data class RecentCall(val id: String, val name: String, val type: String, val status: String, val outgoing: Boolean, val timestamp: Long, val displayTime: String = "", val peerId: String? = null)
data class PartnerState(val connected: Boolean = false, val partnerName: String = "", val startDate: String = "")
data class PublicProfile(val name: String = "", val username: String = "", val bio: String = "")
data class NotificationRoute(val kind: String, val id: String? = null)
data class NativeAlert(val id: String, val kind: String, val routeId: String?, val receivedAt: Long, val read: Boolean)

interface SocialGateway {
    fun threads(uid: String): Flow<Remote<List<DirectThread>>>
    fun messages(uid: String, thread: DirectThread): Flow<Remote<List<DirectMessage>>>
    fun calls(uid: String): Flow<Remote<List<RecentCall>>>
    fun partner(uid: String): Flow<Remote<PartnerState>>
    suspend fun profile(uid: String): PublicProfile
    suspend fun saveProfile(uid: String, name: String, username: String, bio: String)
    suspend fun findByUsername(uid: String, username: String): List<Peer>
    suspend fun openThread(uid: String, name: String, peer: Peer): DirectThread
    suspend fun sendText(uid: String, thread: DirectThread, text: String)
    suspend fun markRead(uid: String, thread: DirectThread, messages: List<DirectMessage>)
    val notifications: StateFlow<String>
    fun enableNotifications()
    suspend fun disableNotifications()
    val notificationRoute: StateFlow<NotificationRoute?>
    val notificationInbox: StateFlow<List<NativeAlert>>
    fun openNotificationSettings()
    fun openAlert(alert: NativeAlert)
    fun clearAlertInbox()
    fun consumeNotification()
}

fun normalizeHandle(input: String): String = input.trim().removePrefix("@").lowercase()
fun isValidHandle(input: String): Boolean = normalizeHandle(input).matches(Regex("[a-z0-9_]{3,30}"))
fun directThreadId(first: String, second: String): String = listOf(first.trim(), second.trim()).sorted().joinToString("__")
