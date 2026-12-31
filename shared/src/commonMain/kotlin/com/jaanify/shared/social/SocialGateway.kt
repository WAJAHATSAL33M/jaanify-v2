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
data class PartnerState(val connected: Boolean = false, val partnerName: String = "", val startDate: String = "", val coupleId: String = "")
data class PublicProfile(val name: String = "", val username: String = "", val bio: String = "")
data class NotificationRoute(val kind: String, val id: String? = null)
data class NativeAlert(val id: String, val kind: String, val routeId: String?, val receivedAt: Long, val read: Boolean)

enum class CoupleFeature(val collection: String, val title: String, val usesDate: Boolean) {
    Dates("dates", "Important Dates", true),
    Memories("memories", "Our Memories", true),
    Wishlist("wishlist", "Wishlist", true),
    Goals("goals", "Our Goals", true),
    Notes("notes", "Love Notes", false)
}

data class CoupleEntry(val id: String, val title: String, val description: String, val date: String = "", val status: String = "")
data class CoupleDraft(val title: String, val description: String, val date: String = "")
fun validCoupleDraft(feature: CoupleFeature, draft: CoupleDraft): Boolean {
    val title = draft.title.trim()
    if (title.length !in 1..120 || draft.description.length > 1500) return false
    if (feature == CoupleFeature.Notes) return draft.date.isBlank()
    if (draft.date.isBlank()) return feature != CoupleFeature.Dates
    val parts = draft.date.split("-")
    if (!draft.date.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) return false
    val year = parts[0].toInt(); val month = parts[1].toInt(); val day = parts[2].toInt()
    if (year !in 1900..9999 || month !in 1..12) return false
    val leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    val days = when (month) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
    return day in 1..days
}

interface SocialGateway {
    // Launch access is complimentary; never grant a fabricated paid entitlement.
    fun coupleEntries(uid: String, coupleId: String, feature: CoupleFeature): Flow<Remote<List<CoupleEntry>>> =
        kotlinx.coroutines.flow.flowOf(Remote(error = "Couple Space is not connected on this platform."))
    suspend fun addCoupleEntry(uid: String, coupleId: String, feature: CoupleFeature, draft: CoupleDraft) {
        error("Couple Space is not connected on this platform.")
    }
    suspend fun completeCoupleEntry(uid: String, coupleId: String, feature: CoupleFeature, entryId: String) {
        error("Couple Space is not connected on this platform.")
    }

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
