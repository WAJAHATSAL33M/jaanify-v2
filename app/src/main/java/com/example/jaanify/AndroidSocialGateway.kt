package com.jaanify.app

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.jaanify.shared.auth.AuthFailure
import com.jaanify.shared.social.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

private fun DocumentSnapshot.str(name: String): String = get(name) as? String ?: ""
private fun DocumentSnapshot.strings(name: String): List<String> =
    (get(name) as? List<*>)?.filterIsInstance<String>().orEmpty()
private fun DocumentSnapshot.stringMap(name: String): Map<*, *> = (get(name) as? Map<*, *>).orEmpty()
private fun DocumentSnapshot.whenMs(field: String): Long = (get(field) as? Timestamp)?.toDate()?.time ?: 0L
private fun displayTime(ms: Long, includeDate: Boolean = false): String {
    if (ms <= 0L) return ""
    val date = java.util.Date(ms)
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(date)
    return if (includeDate && !android.text.format.DateUtils.isToday(ms)) java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(date) + " · " + time
    else if (!includeDate && !android.text.format.DateUtils.isToday(ms)) java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(date)
    else time
}
private fun idOk(id: String) = id.matches(Regex("[A-Za-z0-9_-]{1,128}"))
private fun safeSocialError(e: Exception): String = when ((e as? FirebaseFirestoreException)?.code) {
    FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Access denied. Check the active account and Firestore permissions."
    FirebaseFirestoreException.Code.UNAVAILABLE -> "Connection unavailable. Try again when online."
    else -> "Could not complete this operation. Please try again."
}

class AndroidSocialGateway(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val push: NativePushController
) : SocialGateway {
    override val notifications: StateFlow<String> = push.status
    override val notificationRoute: StateFlow<NotificationRoute?> = push.route
    override val notificationInbox: StateFlow<List<NativeAlert>> = push.inbox
    override fun openNotificationSettings() = push.openSettings()
    override fun openAlert(alert: NativeAlert) = push.openAlert(alert)
    override fun clearAlertInbox() = push.clearInbox()
    override fun enableNotifications() = push.enable()
    override suspend fun disableNotifications() = push.disable()
    override fun consumeNotification() = push.consumeRoute()

    private fun requireUser(uid: String) {
        if (!idOk(uid) || auth.currentUser?.uid != uid) throw AuthFailure("Your session has changed. Sign in again.")
    }
    private suspend fun <T> checked(uid: String, block: suspend () -> T): T {
        requireUser(uid)
        return try { block() } catch (e: CancellationException) { throw e }
        catch (e: AuthFailure) { throw e } catch (e: Exception) { throw AuthFailure(safeSocialError(e)) }
    }

    private fun <T> watch(uid: String, query: Query, transform: (List<DocumentSnapshot>) -> T): Flow<Remote<T>> = callbackFlow {
        if (auth.currentUser?.uid != uid) {
            trySend(Remote(error = "Sign in again.")); close(); return@callbackFlow
        }
        val listener = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (auth.currentUser?.uid != uid) {
                trySend(Remote(error = "Your session has changed.")); close()
            } else if (error != null) trySend(Remote(error = safeSocialError(error)))
            else if (snapshot != null) {
                try { trySend(Remote(transform(snapshot.documents), cached = snapshot.metadata.isFromCache)) }
                catch (_: Exception) { trySend(Remote(error = "Could not read this data.")) }
            }
        }
        awaitClose { listener.remove() }
    }
    private fun <T> watchDoc(uid: String, path: String, transform: (DocumentSnapshot) -> T): Flow<Remote<T>> = callbackFlow {
        if (auth.currentUser?.uid != uid) {
            trySend(Remote(error = "Sign in again.")); close(); return@callbackFlow
        }
        val listener = db.document(path).addSnapshotListener(MetadataChanges.INCLUDE) { document, error ->
            if (auth.currentUser?.uid != uid) {
                trySend(Remote(error = "Your session has changed.")); close()
            } else if (error != null) trySend(Remote(error = safeSocialError(error)))
            else if (document != null) {
                try { trySend(Remote(transform(document), cached = document.metadata.isFromCache)) }
                catch (_: Exception) { trySend(Remote(error = "Could not read this data.")) }
            }
        }
        awaitClose { listener.remove() }
    }

    private fun thread(doc: DocumentSnapshot, uid: String): DirectThread? {
        val participants = doc.strings("participants")
        if (participants.size != 2 || uid !in participants) return null
        val peer = participants.firstOrNull { it != uid && idOk(it) } ?: return null
        val protect = uid in doc.strings("hiddenBy") || uid in doc.strings("lockedBy")
        return DirectThread(
            id = doc.id, peerId = peer,
            name = if (protect) "Locked chat" else (doc.stringMap("participantNames")[peer] as? String).orEmpty().ifBlank { "Jaanify member" },
            preview = if (protect) "" else doc.str("lastMessageText"), timestamp = doc.whenMs("lastMessageAt"),
            unread = if (protect) 0 else ((doc.stringMap("unreadBy")[uid] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            archived = uid in doc.strings("archivedBy"), protected = protect, displayTime = if (protect) "" else displayTime(doc.whenMs("lastMessageAt"))
        )
    }

    override fun threads(uid: String): Flow<Remote<List<DirectThread>>> =
        watch(uid, db.collection("directChats").whereArrayContains("participants", uid).limit(60)) { docs ->
            docs.mapNotNull { thread(it, uid) }.sortedByDescending { it.timestamp }
        }

    override fun messages(uid: String, thread: DirectThread): Flow<Remote<List<DirectMessage>>> {
        if (thread.protected) return flowOf(Remote(error = "Unlock this chat before viewing its messages."))
        return watch(uid, db.collection("directChats").document(thread.id).collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(100)) { docs ->
            docs.asReversed().filter { uid !in it.strings("hiddenBy") && uid !in it.strings("deletedFor") }.map {
                val deleted = it.getBoolean("deletedForEveryone") == true
                DirectMessage(it.id, it.str("author"), if (deleted) "" else it.str("text"),
                    it.whenMs("createdAt"), it.strings("readBy"), deleted,
                    if (deleted) null else when {
                        it.str("audioUrl").isNotBlank() -> "Voice message"
                        it.str("imageUrl").isNotBlank() -> "Photo"
                        else -> null
                    }, it.metadata.hasPendingWrites(), displayTime(it.whenMs("createdAt"), true))
            }
        }
    }

    override suspend fun findByUsername(uid: String, username: String): List<Peer> = checked(uid) {
        val handle = normalizeHandle(username)
        if (!isValidHandle(handle)) throw AuthFailure("Enter an exact username of 3–30 letters, digits or underscores.")
        db.collection("userDirectory").whereEqualTo("username", handle).limit(10).get(Source.SERVER).await().documents
            .filter { it.id != uid && idOk(it.id) }
            .map { Peer(it.id, it.str("name").ifBlank { "Jaanify member" }, it.str("username")) }
    }

    override suspend fun openThread(uid: String, name: String, peer: Peer): DirectThread = checked(uid) {
        if (!idOk(peer.uid) || uid == peer.uid) throw AuthFailure("Choose another member.")
        val id = directThreadId(uid, peer.uid)
        val ref = db.collection("directChats").document(id)
        // The existing rules deny a get of a missing document. A subsequent merge
        // is still evaluated by Firestore rules and cannot update another user's chat.
        val existing = try { ref.get(Source.SERVER).await() }
            catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                null
            }
        if (existing?.exists() == true) {
            val result = thread(existing, uid) ?: throw AuthFailure("This conversation is unavailable.")
            if (result.protected) throw AuthFailure("This conversation is locked.")
            result
        } else {
            // Avoid resetting message previews, unread counters, privacy flags, or photos on a concurrently created thread.
            ref.set(mapOf(
                "participants" to listOf(uid, peer.uid).sorted(),
                "participantNames" to mapOf(uid to name.ifBlank { "Jaanify member" }.take(100), peer.uid to peer.name.take(100))
            ), SetOptions.merge()).await()
            thread(ref.get(Source.SERVER).await(), uid) ?: throw AuthFailure("Could not open this conversation.")
        }
    }

    private suspend fun checkThread(uid: String, chat: DirectThread) {
        val doc = db.collection("directChats").document(chat.id).get(Source.SERVER).await()
        val actual = thread(doc, uid) ?: throw AuthFailure("This conversation is no longer available.")
        if (actual.peerId != chat.peerId || actual.protected) throw AuthFailure("This conversation is locked or unavailable.")
    }

    override suspend fun sendText(uid: String, thread: DirectThread, text: String) = checked(uid) {
        val clean = text.trim()
        if (clean.length !in 1..2000) throw AuthFailure("Enter 1–2,000 characters.")
        checkThread(uid, thread)
        val ref = db.collection("directChats").document(thread.id)
        val message = ref.collection("messages").document()
        val batch = db.batch()
        batch.set(message, mapOf("text" to clean, "author" to uid, "createdAt" to FieldValue.serverTimestamp(), "readBy" to listOf(uid)))
        batch.update(ref, mapOf(
            "lastMessageText" to clean, "lastMessageAt" to FieldValue.serverTimestamp(),
            "lastMessageAuthor" to uid, "unreadBy.${thread.peerId}" to FieldValue.increment(1L)
        ))
        batch.commit().await()
        Unit
    }

    override suspend fun markRead(uid: String, thread: DirectThread, messages: List<DirectMessage>) = checked(uid) {
        val incoming = messages.filter { it.author != uid && uid !in it.readBy && !it.pending }
        if (incoming.isNotEmpty() || thread.unread > 0) {
            checkThread(uid, thread)
            val ref = db.collection("directChats").document(thread.id)
            val batch = db.batch()
            incoming.take(100).forEach { batch.update(ref.collection("messages").document(it.id), "readBy", FieldValue.arrayUnion(uid)) }
            batch.update(ref, "unreadBy.$uid", 0)
            batch.commit().await()
        }
        Unit
    }

    override fun calls(uid: String): Flow<Remote<List<RecentCall>>> =
        watch(uid, db.collection("calls").whereArrayContains("participants", uid).limit(50)) { docs ->
            docs.map { d ->
                val outgoing = d.str("callerUid") == uid
                RecentCall(d.id, (if (d.getBoolean("isGroupCall") == true) d.str("groupName")
                    else if (outgoing) d.str("calleeName") else d.str("callerName")).ifBlank { "Jaanify member" },
                    d.str("callType"), d.str("status"), outgoing, d.whenMs("createdAt"), displayTime(d.whenMs("createdAt"), true),
                    if (d.getBoolean("isGroupCall") == true) null else d.strings("participants").takeIf { it.size == 2 && uid in it }?.firstOrNull { it != uid && idOk(it) })
            }.sortedByDescending { it.timestamp }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun partner(uid: String): Flow<Remote<PartnerState>> =
        watchDoc(uid, "coupleMemberships/$uid") { it.str("coupleId") }.flatMapLatest { membership ->
            val id = membership.data
            when {
                membership.error != null -> flowOf(Remote<PartnerState>(error = membership.error))
                id == null || id.isBlank() -> flowOf(Remote(data = PartnerState(), cached = membership.cached))
                !idOk(id) -> flowOf(Remote<PartnerState>(error = "Invalid partner membership."))
                else -> watchDoc(uid, "couples/$id") { d ->
                    if (!d.exists() || d.getBoolean("active") != true) "" to ""
                    else (if (d.str("first") == uid) d.str("second") else if (d.str("second") == uid) d.str("first") else "") to d.str("startDate")
                }.flatMapLatest { pair ->
                    val p = pair.data
                    if (pair.error != null) flowOf(Remote<PartnerState>(error = pair.error))
                    else if (p == null || !idOk(p.first)) flowOf(Remote(data = PartnerState(), cached = pair.cached))
                    else watchDoc(uid, "userDirectory/${p.first}") { d -> PartnerState(true, d.str("name").ifBlank { "Your partner" }, p.second, id) }
                }
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun coupleEntries(uid: String, coupleId: String, feature: CoupleFeature): Flow<Remote<List<CoupleEntry>>> {
        if (!idOk(uid) || !idOk(coupleId)) return flowOf(Remote(error = "Connect a partner first."))
        return watchDoc(uid, "coupleMemberships/$uid") { it.str("coupleId") }.flatMapLatest { membership ->
            if (membership.error != null || membership.data != coupleId) {
                flowOf(Remote<List<CoupleEntry>>(error = membership.error ?: "Your partner connection has changed."))
            } else watchDoc(uid, "couples/$coupleId") {
                it.getBoolean("active") == true && (it.str("first") == uid || it.str("second") == uid)
            }.flatMapLatest { pair ->
                if (pair.error != null || pair.data != true) {
                    flowOf(Remote<List<CoupleEntry>>(error = pair.error ?: "Connect a partner first."))
                } else watch(uid, db.collection("couples/$coupleId/${feature.collection}").orderBy("createdAt", Query.Direction.DESCENDING).limit(100)) { docs ->
                    docs.map { d ->
                        val status = when (feature) {
                            CoupleFeature.Wishlist -> if (d.getBoolean("completed") == true) "Completed" else "Open"
                            CoupleFeature.Goals -> d.str("status")
                            else -> ""
                        }
                        CoupleEntry(d.id, d.str("title"), d.str("description"), d.str("date"), status)
                    }
                }
            }
        }
    }

    private fun validateCoupleTransaction(tx: com.google.firebase.firestore.Transaction, uid: String, coupleId: String) {
        requireUser(uid)
        if (!idOk(coupleId)) throw AuthFailure("Connect a partner first.")
        val membership = tx.get(db.document("coupleMemberships/$uid"))
        if (membership.str("coupleId") != coupleId) throw AuthFailure("Your partner connection has changed.")
        val pair = tx.get(db.document("couples/$coupleId"))
        if (pair.getBoolean("active") != true || (pair.str("first") != uid && pair.str("second") != uid)) {
            throw AuthFailure("Connect a partner first.")
        }
    }

    override suspend fun addCoupleEntry(uid: String, coupleId: String, feature: CoupleFeature, draft: CoupleDraft) {
        checked(uid) {
            if (!validCoupleDraft(feature, draft)) throw AuthFailure("Enter a valid title and date.")
            if (!idOk(coupleId)) throw AuthFailure("Connect a partner first.")
            val ref = db.collection("couples/$coupleId/${feature.collection}").document()
            val data = mutableMapOf<String, Any>(
                "title" to draft.title.trim(), "description" to draft.description.trim(), "author" to uid,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            )
            when (feature) {
                CoupleFeature.Dates -> data.putAll(mapOf("category" to "Other", "date" to draft.date, "annual" to false, "reminder" to "None"))
                CoupleFeature.Memories -> data.putAll(mapOf("date" to draft.date, "location" to ""))
                CoupleFeature.Wishlist -> data.putAll(mapOf("category" to "Other", "priority" to "Normal", "price" to "", "date" to draft.date, "completed" to false, "image" to ""))
                CoupleFeature.Goals -> data.putAll(mapOf("category" to "Other", "startDate" to "", "date" to draft.date, "progress" to 0, "status" to "Pending", "milestones" to "", "completedDate" to ""))
                CoupleFeature.Notes -> data.putAll(mapOf("background" to "Blush", "replyTo" to ""))
            }
            db.runTransaction { tx -> validateCoupleTransaction(tx, uid, coupleId); tx.set(ref, data); null }.await()
        }
    }

    override suspend fun completeCoupleEntry(uid: String, coupleId: String, feature: CoupleFeature, entryId: String) {
        checked(uid) {
            if (!idOk(coupleId) || !idOk(entryId) || feature !in setOf(CoupleFeature.Wishlist, CoupleFeature.Goals)) throw AuthFailure("This item cannot be completed.")
            val ref = db.document("couples/$coupleId/${feature.collection}/$entryId")
            db.runTransaction { tx ->
                validateCoupleTransaction(tx, uid, coupleId)
                if (!tx.get(ref).exists()) throw AuthFailure("This item no longer exists.")
                val patch = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                if (feature == CoupleFeature.Wishlist) patch["completed"] = true
                else patch.putAll(mapOf("progress" to 100, "status" to "Completed", "completedDate" to java.time.LocalDate.now().toString()))
                tx.update(ref, patch)
                null
            }.await()
        }
    }

    override suspend fun profile(uid: String): PublicProfile = checked(uid) {
        val doc = db.collection("coupleProfiles").document(uid).get(Source.SERVER).await()
        if (doc.exists()) PublicProfile(doc.str("name"), doc.str("username"), doc.str("bio"))
        else PublicProfile(auth.currentUser?.displayName.orEmpty())
    }

    override suspend fun saveProfile(uid: String, name: String, username: String, bio: String) = checked(uid) {
        val handle = normalizeHandle(username)
        val cleanName = name.trim()
        if (cleanName.length !in 2..100 || !isValidHandle(handle) || bio.length > 200)
            throw AuthFailure("Enter a name, valid username and bio of up to 200 characters.")
        val matches = db.collection("userDirectory").whereEqualTo("username", handle).limit(10).get(Source.SERVER).await()
        if (matches.documents.any { it.id != uid }) throw AuthFailure("That username is already in use.")
        val profileRef = db.collection("coupleProfiles").document(uid)
        val current = profileRef.get(Source.SERVER).await()
        val fields = mutableMapOf<String, Any>("name" to cleanName, "username" to handle, "bio" to bio.trim(),
            "updatedAt" to FieldValue.serverTimestamp())
        if (!current.exists()) {
            listOf("nickname", "birthday", "occupation", "hobbies", "interests", "food", "color", "music",
                "places", "photo", "coverPhoto", "preferences").forEach { fields[it] = "" }
            fields["shared"] = false
        }
        val batch = db.batch()
        batch.set(profileRef, fields, SetOptions.merge())
        // Explicit profile save publishes only the display name, handle and bio. Do not upload private contact details.
        batch.set(db.collection("userDirectory").document(uid), mapOf("uid" to uid, "name" to cleanName, "username" to handle,
            "bio" to bio.trim()), SetOptions.merge())
        batch.commit().await()
        Unit
    }
}
