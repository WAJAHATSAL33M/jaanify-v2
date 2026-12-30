package com.jaanify.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaanify.shared.auth.AccountIdentity
import com.jaanify.shared.auth.AuthGateway
import com.jaanify.shared.social.*
import com.jaanify.shared.resources.Res
import com.jaanify.shared.resources.jaanify_logo
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val ShellPink = Color(0xFFE30076)
private val ShellInk = Color(0xFF101828)
private val ShellMuted = Color(0xFF6A7282)
private val ShellBlush = Color(0xFFFFF1F7)
private enum class HomeTab(val title: String, val mark: String) {
    Chats("Chats", "✉"), Calls("Calls", "☎"), Partner("Partner", "♡"), Profile("Profile", "●")
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun NativeDashboard(
    account: AccountIdentity,
    auth: AuthGateway,
    social: SocialGateway,
    onStartCall: ((String, String, Boolean) -> Unit)?,
    onHelp: (HelpPage) -> Unit
) {
    val scope = rememberCoroutineScope()
    var tab by remember(account.uid) { mutableStateOf(HomeTab.Chats) }
    var selected by remember(account.uid) { mutableStateOf<DirectThread?>(null) }
    var inboxOpen by remember(account.uid) { mutableStateOf(false) }
    val alerts by social.notificationInbox.collectAsState()
    var directory by remember(account.uid) { mutableStateOf(false) }
    var notice by remember(account.uid) { mutableStateOf<String?>(null) }
    val threadFlow = remember(account.uid, social) { social.threads(account.uid) }
    val threads by threadFlow.collectAsState(Remote())
    val route by social.notificationRoute.collectAsState()

    // Protect conversations locked or hidden on another client while this screen is open.
    LaunchedEffect(threads.data, threads.error) {
        val previous = selected ?: return@LaunchedEffect
        val latest = threads.data?.firstOrNull { it.id == previous.id }
        if (latest?.protected == true || threads.error != null) {
            selected = null
            notice = "This conversation is no longer available."
        } else if (latest != null) selected = latest
    }
    LaunchedEffect(route, threads.data, threads.error) {
        val r = route ?: return@LaunchedEffect
        when (r.kind) {
            "direct_chat" -> {
                if (threads.data == null && threads.error == null) return@LaunchedEffect
                val target = threads.data?.firstOrNull { it.id == r.id && !it.protected }
                tab = HomeTab.Chats
                inboxOpen = false
                directory = false
                selected = target
                if (target == null) notice = "That conversation is unavailable or protected."
            }
            "incoming_call" -> { tab = HomeTab.Calls; selected = null; directory = false; inboxOpen = false }
            "partner_chat" -> { tab = HomeTab.Partner; selected = null; directory = false; inboxOpen = false }
            "notifications" -> { selected = null; directory = false; inboxOpen = true }
        }
        social.consumeNotification()
    }
    BackHandler(enabled = selected != null || directory || inboxOpen || tab != HomeTab.Chats) {
        when {
            selected != null -> selected = null
            directory -> directory = false
            inboxOpen -> inboxOpen = false
            else -> tab = HomeTab.Chats
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val current = selected
        when {
            current != null -> ConversationScreen(account, current, social, onStartCall, onBack = { selected = null })
            inboxOpen -> NotificationInboxPage(social, onBack = { inboxOpen = false })
            directory -> DirectoryScreen(account, social, onBack = { directory = false }, onOpen = {
                directory = false; selected = it
            })
            else -> {
                Surface(color = Color.White, shadowElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(Res.drawable.jaanify_logo), "Jaanify",
                            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.width(9.dp))
                        Text(if (tab == HomeTab.Chats) "Jaanify" else tab.title, color = ShellPink,
                            fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { inboxOpen = true }) { Text(if (alerts.any { !it.read }) "Alerts •" else "Alerts") }
                        if (tab == HomeTab.Chats) TextButton(onClick = { directory = true }) { Text("+ New chat") }
                    }
                }
                notice?.let {
                    Surface(color = ShellBlush) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(it, Modifier.weight(1f), color = ShellInk, fontSize = 13.sp)
                            TextButton(onClick = { notice = null }) { Text("Dismiss") }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when (tab) {
                        HomeTab.Chats -> ChatsPage(threads, onOpen = { selected = it }, onNew = { directory = true })
                        HomeTab.Calls -> CallsPage(account.uid, social, onStartCall != null)
                        HomeTab.Partner -> PartnerPage(account.uid, social, onHelp = { onHelp(HelpPage.Support) })
                        HomeTab.Profile -> ProfilePage(account, auth, social, onHelp)
                    }
                }
                NavigationBar(containerColor = Color.White, windowInsets = WindowInsets(0, 0, 0, 0)) {
                    HomeTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item, onClick = { tab = item },
                            icon = { Text(item.mark, fontSize = 23.sp, fontWeight = FontWeight.Bold) },
                            label = { Text(item.title, fontWeight = if (tab == item) FontWeight.Bold else FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ShellPink, selectedTextColor = ShellPink,
                                indicatorColor = ShellBlush, unselectedIconColor = ShellMuted, unselectedTextColor = ShellMuted
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Avatar(name: String, modifier: Modifier = Modifier) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "J" }
    Box(modifier.size(48.dp).clip(CircleShape).background(ShellBlush), contentAlignment = Alignment.Center) {
        Text(initials, color = ShellPink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
private fun EmptyState(title: String, body: String, action: (() -> Unit)? = null, actionLabel: String = "") {
    Column(Modifier.fillMaxWidth().padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = ShellInk, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        Text(body, color = ShellMuted, style = MaterialTheme.typography.bodyMedium)
        if (action != null) Button(onClick = action) { Text(actionLabel) }
    }
}

@Composable
private fun ChatsPage(state: Remote<List<DirectThread>>, onOpen: (DirectThread) -> Unit, onNew: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var archived by remember { mutableStateOf(false) }
    val all = state.data.orEmpty()
    val protected = all.count { it.protected }
    val list = all.filter { !it.protected && it.archived == archived &&
        (it.name.contains(query, ignoreCase = true) || it.preview.contains(query, ignoreCase = true)) }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(query, { query = it.take(100) }, modifier = Modifier.padding(16.dp).fillMaxWidth(),
            label = { Text("Search chats") }, singleLine = true, shape = RoundedCornerShape(16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !archived, onClick = { archived = false }, label = { Text("All chats") })
            FilterChip(selected = archived, onClick = { archived = true }, label = { Text("Archived") })
        }
        if (state.cached) Text("Showing saved data while reconnecting", color = ShellMuted, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 12.sp)
        if (protected > 0) Text("Protected conversations are kept hidden until native unlocking is available.",
            color = ShellMuted, modifier = Modifier.padding(16.dp), fontSize = 12.sp)
        when {
            state.error != null -> EmptyState("Could not load chats", state.error.orEmpty())
            state.data == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> EmptyState(if (archived) "No archived chats" else "No conversations",
                if (query.isNotBlank()) "Try another search." else "Find a member by their exact Jaanify username.",
                if (archived) null else onNew, "Start a chat")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(list, key = { it.id }) { chat ->
                    Surface(color = Color.White, modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(chat) }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(chat.name)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(chat.name, color = ShellInk, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(chat.preview.ifBlank { "Start a conversation" }, color = ShellMuted,
                                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (chat.unread > 0) Box(Modifier.padding(start = 8.dp).sizeIn(minWidth = 24.dp, minHeight = 24.dp)
                                .clip(CircleShape).background(ShellPink).padding(6.dp), contentAlignment = Alignment.Center) {
                                Text(if (chat.unread > 99) "99+" else chat.unread.toString(), color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                    HorizontalDivider(color = ShellBlush)
                }
            }
        }
    }
}

@Composable
private fun ScreenHeader(title: String, onBack: () -> Unit, subtitle: String? = null) {
    Surface(color = Color.White, shadowElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = ShellInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.let { Text(it, fontSize = 12.sp, color = ShellMuted) }
            }
        }
    }
}

@Composable
private fun DirectoryScreen(account: AccountIdentity, social: SocialGateway, onBack: () -> Unit, onOpen: (DirectThread) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Peer>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("New conversation", onBack)
        OutlinedTextField(query, { query = it.take(31); results = null; error = null },
            label = { Text("Exact @username") }, singleLine = true, enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp))
        Button(onClick = {
            busy = true; error = null
            scope.launch {
                try { results = social.findByUsername(account.uid, query) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = e.message ?: "Search failed." }
                finally { busy = false }
            }
        }, enabled = !busy && isValidHandle(query), modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Text(if (busy) "Please wait…" else "Find member")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
        val people = results
        if (people?.isEmpty() == true) EmptyState("No member found", "Check the exact spelling of the Jaanify username.")
        else if (people != null) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp)) {
            items(people, key = { it.uid }) { peer ->
                Row(Modifier.fillMaxWidth().clickable(enabled = !busy, role = Role.Button) {
                    busy = true; error = null
                    scope.launch {
                        try { onOpen(social.openThread(account.uid, account.name.orEmpty(), peer)) }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.message ?: "Could not open chat." }
                        finally { busy = false }
                    }
                }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(peer.name); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(peer.name, fontWeight = FontWeight.Bold); Text("@${peer.username}", color = ShellMuted) }
                    Text("Chat", color = ShellPink)
                }
            }
        }
    }
}

@Composable
private fun ConversationScreen(account: AccountIdentity, thread: DirectThread, social: SocialGateway, onStartCall: ((String, String, Boolean) -> Unit)?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val source = remember(account.uid, thread.id, thread.protected) { social.messages(account.uid, thread) }
    val state by source.collectAsState(Remote())
    val list = state.data.orEmpty()
    var input by remember(thread.id) { mutableStateOf("") }
    var sending by remember(thread.id) { mutableStateOf(false) }
    var error by remember(thread.id) { mutableStateOf<String?>(null) }
    val scroll = rememberLazyListState()
    LaunchedEffect(list.lastOrNull()?.id) {
        if (list.isNotEmpty()) scroll.animateScrollToItem(list.lastIndex)
    }
    LaunchedEffect(list.map { it.id to it.readBy }, thread.unread, state.cached) {
        if (!state.cached && state.error == null && state.data != null) try { social.markRead(account.uid, thread, list) }
        catch (e: CancellationException) { throw e } catch (_: Exception) { /* Receipt is not claimed until confirmed by snapshot. */ }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(thread.name, onBack, "Direct conversation")
        if (onStartCall != null && !thread.protected) {
            Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(enabled = state.error == null && state.data != null && !state.cached,
                    onClick = { onStartCall(thread.peerId, thread.name, false) }) { Text("Voice call") }
                TextButton(enabled = state.error == null && state.data != null && !state.cached,
                    onClick = { onStartCall(thread.peerId, thread.name, true) }) { Text("Video call") }
            }
        }
        if (state.cached) Text("Offline · saved messages", color = ShellMuted, modifier = Modifier.padding(10.dp), fontSize = 12.sp)
        Box(Modifier.fillMaxWidth().weight(1f).background(ShellBlush.copy(alpha = .45f))) {
            when {
                state.error != null -> EmptyState("Messages unavailable", state.error!!)
                state.data == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState("Start a conversation", "Send a message to ${thread.name}.")
                }
                else -> LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { message ->
                        val mine = message.author == account.uid
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                            Surface(color = if (mine) Color(0xFFFAD6EA) else Color.White, shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(.80f), shadowElevation = 1.dp) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (message.deleted) Text("This message was deleted", color = ShellMuted, fontSize = 13.sp)
                                    else {
                                        message.attachment?.let { Text("$it · viewing not yet available", color = ShellMuted, fontSize = 12.sp) }
                                        if (message.text.isNotBlank()) Text(message.text, color = ShellInk, fontSize = 15.sp, lineHeight = 20.sp)
                                    }
                                    if (mine && !message.deleted) Text(
                                        if (message.pending) "Sending…" else if (thread.peerId in message.readBy) "Read" else "Sent",
                                        Modifier.align(Alignment.End), color = ShellMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 12.sp) }
        Surface(color = Color.White, shadowElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(input, { input = it.take(2000); error = null }, modifier = Modifier.weight(1f),
                    placeholder = { Text("Write a message") }, enabled = !sending, maxLines = 4, shape = RoundedCornerShape(20.dp))
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val outgoing = input
                    sending = true; error = null
                    scope.launch {
                        try { social.sendText(account.uid, thread, outgoing); input = "" }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.message ?: "Message could not be sent." }
                        finally { sending = false }
                    }
                }, enabled = !sending && input.isNotBlank() && state.error == null && state.data != null && !state.cached) { Text(if (sending) "…" else "Send") }
            }
        }
    }
}

@Composable
private fun CallsPage(uid: String, social: SocialGateway, callingEnabled: Boolean) {
    val source = remember(uid) { social.calls(uid) }
    val state by source.collectAsState(Remote())
    var missed by remember { mutableStateOf(false) }
    val calls = state.data.orEmpty().filter { !missed || it.status == "missed" || it.status == "declined" }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!missed, { missed = false }, label = { Text("All calls") })
            FilterChip(missed, { missed = true }, label = { Text("Missed") })
        }
        Text(if (callingEnabled) "Start a voice or video call from a direct conversation. This history currently shows existing Jaanify call records." else "Call history from your Jaanify account. Voice and video calling are not enabled in this native build yet.",
            color = ShellMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        when {
            state.error != null -> EmptyState("Call history unavailable", state.error!!)
            state.data == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            calls.isEmpty() -> EmptyState("No calls", "Your call history will appear here.")
            else -> LazyColumn {
                items(calls, key = { it.id }) { call ->
                    Row(Modifier.fillMaxWidth().background(Color.White).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(call.name); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(call.name, fontWeight = FontWeight.Bold, color = ShellInk)
                            Text((if (call.outgoing) "Outgoing" else "Incoming") + " · " +
                                (if (call.type == "video") "Video" else "Voice") + " · " + call.status.replaceFirstChar { it.uppercase() },
                                color = if (call.status == "missed") MaterialTheme.colorScheme.error else ShellMuted, fontSize = 13.sp)
                        }
                    }
                    HorizontalDivider(color = ShellBlush)
                }
            }
        }
    }
}

@Composable
private fun PartnerPage(uid: String, social: SocialGateway, onHelp: () -> Unit) {
    val source = remember(uid) { social.partner(uid) }
    val state by source.collectAsState(Remote())
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = ShellBlush), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("♡", fontSize = 52.sp, color = ShellPink)
                when {
                    state.error != null -> { Text("Partner unavailable", fontWeight = FontWeight.Bold); Text(state.error!!) }
                    state.data == null -> CircularProgressIndicator()
                    state.data?.connected == true -> {
                        Text("Your Partner", color = ShellPink, fontWeight = FontWeight.Bold)
                        Avatar(state.data!!.partnerName)
                        Text(state.data!!.partnerName, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        if (state.data!!.startDate.isNotBlank()) Text("Together since ${state.data!!.startDate}", color = ShellMuted)
                    }
                    else -> { Text(if (state.cached) "No connection saved locally" else "Your person, your space", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("Partner status is synchronized with your existing account.", color = ShellMuted) }
                }
            }
        }
        Text("Native pairing, invitations and Couple Space are not yet enabled in this build.", color = ShellMuted)
        OutlinedButton(onClick = onHelp, modifier = Modifier.fillMaxWidth()) { Text("Partner support") }
    }
}

@Composable
private fun ProfilePage(account: AccountIdentity, auth: AuthGateway, social: SocialGateway, onHelp: (HelpPage) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember(account.uid) { mutableStateOf(account.name.orEmpty()) }
    var username by remember(account.uid) { mutableStateOf("") }
    var bio by remember(account.uid) { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val notifications by social.notifications.collectAsState()
    fun load() {
        busy = true; error = null
        scope.launch {
            try { val p = social.profile(account.uid); name = p.name.ifBlank { account.name.orEmpty() }; username = p.username; bio = p.bio; loaded = true }
            catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message }
            finally { busy = false }
        }
    }
    LaunchedEffect(account.uid) { load() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(name.ifBlank { "Jaanify" })
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(account.email ?: account.phoneNumber.orEmpty(), fontSize = 13.sp, color = ShellMuted)
                if (loaded) {
                    OutlinedTextField(name, { name = it.take(100) }, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth(), enabled = !busy)
                    OutlinedTextField(username, { username = it.take(31) }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true)
                    OutlinedTextField(bio, { bio = it.take(200) }, label = { Text("About") }, modifier = Modifier.fillMaxWidth(), enabled = !busy, maxLines = 4)
                    Text("Saving makes your name, username and bio available to signed-in Jaanify members. Your phone and email are not uploaded by this form.", fontSize = 12.sp, color = ShellMuted)
                    Button(onClick = {
                        busy = true; error = null; notice = null
                        scope.launch {
                            try { social.saveProfile(account.uid, name, username, bio); notice = "Profile saved." }
                            catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message }
                            finally { busy = false }
                        }
                    }, enabled = !busy && name.trim().length >= 2 && isValidHandle(username), modifier = Modifier.fillMaxWidth()) { Text("Save public profile") }
                } else if (busy) CircularProgressIndicator()
                else OutlinedButton(onClick = { load() }) { Text("Retry profile") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Notifications", fontWeight = FontWeight.Bold)
                Text(notifications, color = ShellMuted, fontSize = 13.sp)
                if (notifications == "Enabled" || notifications.startsWith("Could not unregister")) OutlinedButton(onClick = {
                    scope.launch {
                        try { social.disableNotifications() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Disable alerts") }
                else Button(onClick = { social.enableNotifications() },
                    enabled = !notifications.contains("…"), modifier = Modifier.fillMaxWidth()) { Text("Enable alerts") }
                OutlinedButton(onClick = social::openNotificationSettings, modifier = Modifier.fillMaxWidth()) { Text("Device notification settings") }
            }
        }
        Text("Help & Policies", color = ShellInk, fontWeight = FontWeight.Bold)
        HelpLinks(!busy, onHelp)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        notice?.let { Text(it, color = Color(0xFF166534)) }
        OutlinedButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try { auth.signOut() } catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = e.message ?: "Could not sign out." }
                finally { busy = false }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
    }
}

@Composable
private fun NotificationInboxPage(social: SocialGateway, onBack: () -> Unit) {
    val alerts by social.notificationInbox.collectAsState()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Notifications", onBack)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Received on this device", color = ShellMuted, modifier = Modifier.weight(1f), fontSize = 13.sp)
            TextButton(onClick = social::clearAlertInbox, enabled = alerts.isNotEmpty()) { Text("Clear") }
        }
        if (alerts.isEmpty()) EmptyState("No notifications", "New device alerts will appear here when received.")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(alerts, key = { it.id }) { alert ->
                val title = when (alert.kind) {
                    "direct_chat" -> "New message"
                    "group_chat" -> "New group message"
                    "partner_chat" -> "New partner message"
                    "partner_invite" -> "Partner invitation"
                    "partner_activity" -> "Partner activity"
                    "native_call" -> "Incoming call"
                    else -> "Jaanify alert"
                }
                Surface(color = if (alert.read) Color.White else ShellBlush, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { social.openAlert(alert) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = if (alert.read) FontWeight.Medium else FontWeight.Bold, color = ShellInk)
                            Text(if (alert.read) "Opened" else "New", fontSize = 12.sp, color = ShellMuted)
                        }
                        Text("›", color = ShellPink, fontSize = 22.sp)
                    }
                }
            }
        }
    }
}
