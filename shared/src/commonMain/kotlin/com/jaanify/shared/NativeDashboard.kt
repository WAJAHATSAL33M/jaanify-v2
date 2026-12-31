package com.jaanify.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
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
import com.jaanify.shared.resources.empty_chat
import com.jaanify.shared.resources.empty_partner
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val ShellPink = JaanifyDesign.primary
private val ShellInk = JaanifyDesign.ink
private val ShellMuted = JaanifyDesign.muted
private val ShellBlush = JaanifyDesign.canvas
private val ShellRose = JaanifyDesign.soft
private val ShellBorder = JaanifyDesign.stroke
private val ShellDeep = JaanifyDesign.deep
private enum class HomeTab(val title: String, val mark: String) {
    Chats("Chats", "chat"), Calls("Calls", "phone"), Partner("Partner", "heart"), Profile("Profile", "person")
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
    var tab by remember(account.uid) { mutableStateOf(HomeTab.Chats) }
    var selected by remember(account.uid) { mutableStateOf<DirectThread?>(null) }
    var inboxOpen by remember(account.uid) { mutableStateOf(false) }
    val alerts by social.notificationInbox.collectAsState()
    var directory by remember(account.uid) { mutableStateOf(false) }
    var notice by remember(account.uid) { mutableStateOf<String?>(null) }
    val threadFlow = remember(account.uid, social) { social.threads(account.uid) }
    val threads by threadFlow.collectAsState(Remote())
    val route by social.notificationRoute.collectAsState()
    val partnerFlow = remember(account.uid, social) { social.partner(account.uid) }
    val partner by partnerFlow.collectAsState(Remote())

    // Protect conversations locked or hidden on another client while this screen is open.
    LaunchedEffect(threads.data, threads.error) {
        val previous = selected ?: return@LaunchedEffect
        val latest = threads.data?.firstOrNull { it.id == previous.id }
        if (latest?.protected == true || threads.error != null || (threads.data != null && latest == null)) {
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
    Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(ShellRose, ShellBlush, ShellBlush)))) {
        val current = selected
        when {
            current != null -> ConversationScreen(account, current, social, onStartCall, onBack = { selected = null })
            inboxOpen -> NotificationInboxPage(social, onBack = { inboxOpen = false })
            directory -> DirectoryScreen(account, social, onBack = { directory = false }, onOpen = {
                directory = false; selected = it
            })
            else -> {
                when (tab) {
                    HomeTab.Chats, HomeTab.Calls -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(Res.drawable.jaanify_logo), "Jaanify", Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
                        Spacer(Modifier.width(8.dp))
                        Text("Jaanify", color = ShellDeep, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, modifier = Modifier.weight(1f))
                        Box {
                            BrandIconButton("bell", "Notifications", onClick = { inboxOpen = true })
                            val unread = alerts.count { !it.read }
                            if (unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp).background(ShellPink, CircleShape), contentAlignment = Alignment.Center) {
                                Text(if (unread > 9) "9+" else unread.toString(), color = Color.White, fontSize = 9.sp)
                            }
                        }
                        BrandIconButton("settings", "Profile and settings", onClick = { tab = HomeTab.Profile })
                    }
                    HomeTab.Partner -> Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.size(JaanifyDesign.touch))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Partner Hub ♥", fontWeight = FontWeight.Bold, color = ShellInk, fontSize = 22.sp)
                            Text("Your relationship, in one beautiful place.", color = ShellMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
                        }
                        BrandIconButton("settings", "Partner settings", tint = ShellPink, onClick = { tab = HomeTab.Profile })
                    }
                    HomeTab.Profile -> Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        BrandIconButton("back", "Back to chats", onClick = { tab = HomeTab.Chats })
                        Text("My Profile", color = ShellInk, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        BrandIconButton("settings", "Notification settings", onClick = social::openNotificationSettings)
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
                        HomeTab.Chats -> ChatsPage(account, partner, threads, onPartner = { tab = HomeTab.Partner }, onOpen = { selected = it }, onNew = { directory = true })
                        HomeTab.Calls -> CallsPage(account.uid, social, threads, onStartCall)
                        HomeTab.Partner -> PartnerPage(account, social, partner, onHelp = { onHelp(HelpPage.Support) })
                        HomeTab.Profile -> ProfilePage(account, auth, social, partner, threads.data?.count { !it.protected } ?: 0, onPartner = { tab = HomeTab.Partner }, onInbox = { inboxOpen = true }, onHelp = onHelp)
                    }
                }
                Surface(color = Color.White, border = BorderStroke(1.dp, ShellBorder)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                        HomeTab.entries.forEach { item ->
                            val color = if (tab == item) ShellDeep else ShellMuted
                            Column(Modifier.weight(1f).heightIn(min = 64.dp).clickable(role = Role.Tab) { tab = item }.padding(vertical = 5.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Box(Modifier.width(56.dp).height(32.dp).background(if (tab == item) ShellRose else Color.Transparent, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { BrandIcon(item.mark, color, Modifier.size(22.dp)) }
                                Spacer(Modifier.height(4.dp))
                                Text(item.title, color = color, fontWeight = if (tab == item) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Avatar(name: String, modifier: Modifier = Modifier, size: Int = 48) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "J" }
    Box(modifier.size(size.dp).clip(CircleShape).background(ShellRose).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Text(initials, color = ShellPink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
private fun EmptyState(title: String, body: String, action: (() -> Unit)? = null, actionLabel: String = "", chatArt: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (chatArt) Image(painterResource(Res.drawable.empty_chat), contentDescription = null, modifier = Modifier.size(132.dp).clip(RoundedCornerShape(JaanifyDesign.cardRadius)), contentScale = ContentScale.Fit)
        Text(title, color = ShellInk, fontWeight = FontWeight.Bold, fontSize = 19.sp, textAlign = TextAlign.Center)
        Text(body, color = ShellMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (action != null) JaanifyButton(onClick = action) { Text(actionLabel) }
    }
}

@Composable
private fun ChatsPage(account: AccountIdentity, partner: Remote<PartnerState>, state: Remote<List<DirectThread>>,
    onPartner: () -> Unit, onOpen: (DirectThread) -> Unit, onNew: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var archived by remember { mutableStateOf(false) }
    var cardVisible by remember { mutableStateOf(true) }
    var showLocked by remember { mutableStateOf(false) }
    val all = state.data.orEmpty()
    val protectedCount = all.count { it.protected }
    val list = all.filter { !it.protected && it.archived == archived &&
        (it.name.contains(query.trim().removePrefix("@"), ignoreCase = true) || it.preview.contains(query, ignoreCase = true)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (partner.data?.connected == true || partner.data != null) item {
            BrandCard {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (partner.data?.connected == true) "Your partner" else "Your Couple Space", color = ShellDeep, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    BrandIconButton(if (cardVisible) "up" else "down", if (cardVisible) "Hide partner card" else "Show partner card", tint = ShellDeep, onClick = { cardVisible = !cardVisible })
                }
                if (cardVisible) {
                    if (partner.data?.connected == true) Row(Modifier.fillMaxWidth().clickable { onPartner() }.padding(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Avatar(account.name.orEmpty(), size = 54)
                            Text(account.name.orEmpty(), fontSize = 13.sp, color = ShellInk, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("You", fontSize = 11.sp, color = ShellMuted)
                        }
                        Column(Modifier.weight(1.2f), horizontalAlignment = Alignment.CenterHorizontally) {
                            BrandIcon("heart", ShellPink, Modifier.size(30.dp))
                            Text("Connected couple", fontSize = 10.sp, color = ShellDeep, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text("Partner Hub", fontSize = 10.sp, color = ShellMuted)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Avatar(partner.data!!.partnerName, size = 54)
                            Text(partner.data!!.partnerName, color = ShellInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Partner", fontSize = 11.sp, color = ShellMuted)
                        }
                    } else Row(Modifier.fillMaxWidth().clickable { onPartner() }.padding(start = 15.dp, end = 15.dp, bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).background(ShellRose, CircleShape), contentAlignment = Alignment.Center) { BrandIcon("heart", ShellPink, Modifier.size(24.dp)) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Your person, your space", color = ShellInk, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Open Partner Hub", color = ShellMuted, fontSize = 12.sp)
                        }
                        BrandIcon("next", ShellDeep, Modifier.size(18.dp))
                    }
                }
            }
        }
        item {
            SearchBox(query, { query = it.take(100) }, "Search name or @username…")
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SmallAction(if (archived) "All chats" else "Archived", "archive", archived) { archived = !archived; showLocked = false }
                SmallAction("Locked chats", "lock", showLocked) { showLocked = !showLocked }
                }
                BrandIconButton("plus", "New chat", tint = ShellDeep, onClick = onNew)
            }
        }
        if (showLocked) item {
            BrandCard { Column(Modifier.padding(16.dp)) {
                Text("Locked chats", color = ShellInk, fontWeight = FontWeight.Bold)
                Text(if (protectedCount == 0) "No protected conversations available." else "Protected conversations remain hidden until native unlocking is supported.", color = ShellMuted, fontSize = 12.sp)
            } }
        }
        if (state.cached) item { Text("Offline · saved data", color = ShellMuted, fontSize = 12.sp) }
        if (!showLocked) when {
            state.error != null -> item { EmptyState("Could not load chats", state.error.orEmpty()) }
            state.data == null -> item { Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            list.isEmpty() -> item { EmptyState(if (archived) "No archived chats" else "No conversations",
                if (query.isNotBlank()) "Try another search." else "Find a member by their Jaanify username.", if (archived) null else onNew, "Start a chat", chatArt = !archived && query.isBlank()) }
            else -> items(list, key = { it.id }) { chat ->
                BrandCard(click = { onOpen(chat) }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(chat.name, size = 50)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(chat.name, color = ShellInk, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(chat.preview.ifBlank { "Start a conversation" }, color = ShellMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (chat.displayTime.isNotBlank()) Text(chat.displayTime, color = ShellMuted, fontSize = 10.sp)
                            if (chat.unread > 0) Box(Modifier.sizeIn(minWidth = 23.dp, minHeight = 23.dp).background(ShellRose, CircleShape).padding(4.dp), contentAlignment = Alignment.Center) {
                                Text(if (chat.unread > 99) "99+" else chat.unread.toString(), color = ShellDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenHeader(title: String, onBack: () -> Unit, subtitle: String? = null) {
    Surface(color = Color.White, shadowElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandIconButton("back", "Back", onClick = onBack)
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
            modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(JaanifyDesign.fieldRadius))
        JaanifyButton(onClick = {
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
        Surface(color = Color.White, shadowElevation = 1.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandIconButton("back", "Back", onClick = onBack)
                Avatar(thread.name, size = 39)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(thread.name, color = ShellInk, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (state.cached) "Offline" else "Direct conversation", color = ShellMuted, fontSize = 11.sp)
                }
                if (onStartCall != null && !thread.protected) {
                    val available = state.error == null && state.data != null && !state.cached
                    BrandIconButton("phone", "Voice call", ShellPink, enabled = available) { onStartCall(thread.peerId, thread.name, false) }
                    BrandIconButton("video", "Video call", ShellPink, enabled = available) { onStartCall(thread.peerId, thread.name, true) }
                }
            }
        }
        if (state.cached) Text("Offline · saved messages", color = ShellMuted, modifier = Modifier.padding(10.dp), fontSize = 12.sp)
        Box(Modifier.fillMaxWidth().weight(1f).background(ShellBlush)) {
            when {
                state.error != null -> EmptyState("Messages unavailable", state.error!!)
                state.data == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState("Start a conversation", "Send a message to ${thread.name}.", chatArt = true)
                }
                else -> LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { message ->
                        val mine = message.author == account.uid
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                            Surface(color = if (mine) ShellRose else Color.White, shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (mine) 16.dp else 4.dp, bottomEnd = if (mine) 4.dp else 16.dp),
                                modifier = Modifier.widthIn(max = 290.dp), shadowElevation = 1.dp, border = BorderStroke(1.dp, ShellBorder)) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (message.deleted) Text("This message was deleted", color = ShellMuted, fontSize = 13.sp)
                                    else {
                                        message.attachment?.let { Text("$it · viewing not yet available", color = ShellMuted, fontSize = 12.sp) }
                                        if (message.text.isNotBlank()) Text(message.text, color = ShellInk, fontSize = 15.sp, lineHeight = 20.sp)
                                    }
                                    Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (message.displayTime.isNotBlank()) Text(message.displayTime, color = ShellMuted, fontSize = 10.sp)
                                        if (mine && !message.deleted) Text(if (message.pending) "Sending…" else if (thread.peerId in message.readBy) "✓✓" else "✓", color = if (thread.peerId in message.readBy) ShellPink else ShellMuted, fontSize = 12.sp)
                                    }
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
                    placeholder = { Text("Type a message…", color = ShellMuted, fontSize = 14.sp) }, enabled = !sending, maxLines = 4, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = ShellBorder, focusedBorderColor = ShellPink, unfocusedContainerColor = ShellBlush))
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = {
                    val outgoing = input
                    sending = true; error = null
                    scope.launch {
                        try { social.sendText(account.uid, thread, outgoing); input = "" }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.message ?: "Message could not be sent." }
                        finally { sending = false }
                    }
                }, enabled = !sending && input.isNotBlank() && state.error == null && state.data != null && !state.cached, modifier = Modifier.size(48.dp).background(if (!sending && input.isNotBlank()) ShellPink else ShellRose, CircleShape).semantics { contentDescription = "Send message" }) { BrandIcon("send", if (input.isNotBlank()) Color.White else ShellPink, Modifier.size(23.dp)) }
            }
        }
    }
}

@Composable
private fun CallsPage(uid: String, social: SocialGateway, threads: Remote<List<DirectThread>>, onStartCall: ((String, String, Boolean) -> Unit)?) {
    val source = remember(uid, social) { social.calls(uid) }
    val state by source.collectAsState(Remote())
    var filter by remember { mutableStateOf("All Calls") }
    var searchOpen by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<RecentCall?>(null) }
    preview?.let { call ->
        val peer = threads.data?.firstOrNull { it.peerId == call.peerId && !it.protected }
        val canCall = onStartCall != null && peer != null && threads.error == null && !threads.cached
        AlertDialog(onDismissRequest = { preview = null }, containerColor = Color.White, shape = RoundedCornerShape(JaanifyDesign.sheetRadius),
            title = { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar(call.name, size = 82)
                Text(call.name, color = ShellInk, fontWeight = FontWeight.Bold, fontSize = 22.sp, textAlign = TextAlign.Center)
                Text(if (call.type == "video") "Video call" else "Audio call", color = ShellMuted, fontSize = 14.sp)
                if (call.displayTime.isNotBlank()) Text(call.displayTime, color = ShellMuted, fontSize = 12.sp)
            } },
            text = { Column(Modifier.fillMaxWidth().background(ShellBlush, RoundedCornerShape(JaanifyDesign.fieldRadius)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Call history", color = ShellMuted, fontSize = 12.sp)
                Text(call.status.replaceFirstChar { it.uppercase() }.ifBlank { "Unknown" }, fontWeight = FontWeight.Bold, color = ShellInk)
                if (!canCall) Text("Call again from an available direct chat.", color = ShellMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
            } },
            confirmButton = {
                if (canCall && peer != null && onStartCall != null) JaanifyButton(onClick = { preview = null; onStartCall(peer.peerId, peer.name, call.type == "video") }) { Text("Call again") }
                else TextButton(onClick = { preview = null }) { Text("Close") }
            },
            dismissButton = { if (canCall) TextButton(onClick = { preview = null }) { Text("Cancel") } })
    }
    var query by remember { mutableStateOf("") }
    val calls = state.data.orEmpty().filter { call ->
        val missed = call.status in listOf("missed", "declined")
        (when (filter) { "Missed" -> missed; "Incoming" -> !call.outgoing; "Outgoing" -> call.outgoing; else -> true }) && call.name.contains(query, ignoreCase = true)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Calls", color = ShellInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Your recent call activity", color = ShellMuted, fontSize = 13.sp)
                }
                BrandIconButton("search", "Search calls", ShellPink) { searchOpen = !searchOpen; if (!searchOpen) query = "" }
            }
        }
        if (searchOpen) item { SearchBox(query, { query = it.take(100) }, "Search calls") }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All Calls", "Missed", "Incoming", "Outgoing").forEach { label ->
                    val active = label == filter
                    Box(Modifier.widthIn(min = 72.dp).heightIn(min = JaanifyDesign.touch).clip(CircleShape).background(if (active) ShellDeep else Color.White).border(1.dp, ShellBorder, CircleShape).clickable { filter = label }, contentAlignment = Alignment.Center) {
                        Text(label, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = if (active) Color.White else ShellInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        if (state.cached) item { Text("Offline · saved call history", color = ShellMuted, fontSize = 12.sp) }
        when {
            state.error != null -> item { EmptyState("Call history unavailable", state.error!!) }
            state.data == null -> item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            calls.isEmpty() -> item { EmptyState("No calls", "Your call history will appear here.") }
            else -> items(calls, key = { it.id }) { call ->
                val missed = call.status in listOf("missed", "declined")
                val direction = if (missed) "Missed call" else if (call.outgoing) "Outgoing call" else "Incoming call"
                BrandCard(click = { preview = call }) {
                    Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(call.name, size = 50); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(call.name, fontWeight = FontWeight.Bold, color = ShellInk, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (missed) "× " else if (call.outgoing) "↗ " else "↙ ") + direction + " · " + (if (call.type == "video") "Video" else "Audio"), color = if (missed) JaanifyDesign.error else ShellMuted, fontSize = 12.sp)
                            if (call.displayTime.isNotBlank()) Text(call.displayTime, color = ShellMuted, fontSize = 11.sp)
                        }
                        Box(Modifier.size(42.dp).background(ShellBlush, CircleShape), contentAlignment = Alignment.Center) {
                            BrandIcon(if (call.type == "video") "video" else "phone", ShellPink, Modifier.size(21.dp))
                        }
                    }
                }
            }
        }
        if (onStartCall != null) item { Text("Start a new call from a direct conversation.", fontSize = 11.sp, color = ShellMuted, modifier = Modifier.padding(6.dp)) }
    }
}

@Composable
private fun PartnerPage(account: AccountIdentity, social: SocialGateway, state: Remote<PartnerState>, onHelp: () -> Unit) {
    var selectedFeature by remember(account.uid, state.data?.coupleId) { mutableStateOf<CoupleFeature?>(null) }
    val linked = state.error == null && state.data?.connected == true && !state.data?.coupleId.isNullOrBlank()
    val feature = selectedFeature
    if (feature != null && linked) {
        FreeCoupleFeaturePage(account.uid, state.data!!.coupleId, social, feature) { selectedFeature = null }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            state.error != null -> EmptyState("Partner unavailable", state.error!!)
            state.data == null -> Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.data?.connected == true -> {
                val partner = state.data!!
                BrandCard(click = { selectedFeature = CoupleFeature.Dates }) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Open Important Dates", color = ShellDeep, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        BrandIcon("next", ShellDeep, Modifier.size(17.dp))
                    }
                }
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(JaanifyDesign.sheetRadius)).background(Brush.verticalGradient(listOf(Color(0xFFBC718F), Color(0xFF82455F), Color(0xFF54213F))))) {
                    JaanifyCover(Modifier.fillMaxSize(), dark = true)
                    DecorativeHearts()
                    Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                        Text("TOGETHER IS A BEAUTIFUL PLACE", color = Color.White.copy(alpha = .86f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(account.name.orEmpty(), size = 49); Avatar(partner.partnerName, size = 49)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("You & " + partner.partnerName.split(" ").firstOrNull().orEmpty() + " ♥", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                Text("Your little world, made together.", color = Color.White.copy(alpha = .9f), fontSize = 11.sp)
                            }
                        }
                    }
                }
                BrandCard {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(partner.partnerName, size = 53); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(partner.partnerName, color = ShellInk, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(if (partner.startDate.isBlank()) "Connected partner" else "Connected since " + partner.startDate, color = ShellMuted, fontSize = 12.sp)
                        }
                        Box(Modifier.background(ShellRose, RoundedCornerShape(12.dp)).padding(12.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                BrandIcon("heart", ShellPink, Modifier.size(20.dp))
                                Text("Together", color = ShellDeep, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            else -> BrandCard {
                Column(Modifier.fillMaxWidth().padding(25.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(Res.drawable.empty_partner), contentDescription = null, modifier = Modifier.size(128.dp).clip(RoundedCornerShape(JaanifyDesign.cardRadius)), contentScale = ContentScale.Fit)
                    Text("Your person, your space", fontWeight = FontWeight.Bold, color = ShellInk, fontSize = 21.sp)
                    Text("Your relationship, in one beautiful place.", color = ShellMuted, textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text("No partner connected", color = ShellDeep, fontWeight = FontWeight.Medium)
                    JaanifyOutlinedButton(onClick = onHelp) { Text("Partner support") }
                }
            }
        }
        Column {
            Text("Your Couple Space", fontWeight = FontWeight.Bold, color = ShellInk, fontSize = 20.sp)
            Text("Complimentary launch access · No purchase required", color = ShellMuted, fontSize = 12.sp)
        }
        val features = listOf("Important Dates" to "calendar", "About Partner" to "person", "Likes & Dislikes" to "heart", "Our Memories" to "photo", "Wishlist" to "gift", "Our Goals" to "target", "Reminders" to "bell", "Love Notes" to "chat")
        features.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (title, icon) ->
                    val available = CoupleFeature.entries.firstOrNull { it.title == title }
                    BrandCard(modifier = Modifier.weight(1f), click = if (linked && available != null) ({ selectedFeature = available }) else null) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 111.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(39.dp).background(ShellRose, RoundedCornerShape(JaanifyDesign.fieldRadius)), contentAlignment = Alignment.Center) { BrandIcon(icon, ShellPink, Modifier.size(22.dp)) }
                                Spacer(Modifier.weight(1f))
                                if (linked && available != null) BrandIcon("next", ShellDeep, Modifier.size(14.dp))
                            }
                            Text(title, color = ShellInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(if (available == null) "Coming soon" else if (linked) "Free access" else "Connect a partner first", color = ShellDeep, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        BrandCard {
            Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(ShellDeep, ShellPink))).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandIcon("heart", Color.White, Modifier.size(28.dp)); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Complimentary launch access", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Available Couple Space tools are free for now.", color = Color.White, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FreeCoupleFeaturePage(uid: String, coupleId: String, social: SocialGateway, feature: CoupleFeature, onBack: () -> Unit) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val flow = remember(uid, coupleId, feature, social) { social.coupleEntries(uid, coupleId, feature) }
    val state by flow.collectAsState(Remote())
    var title by remember(uid, coupleId, feature) { mutableStateOf("") }
    var description by remember(uid, coupleId, feature) { mutableStateOf("") }
    var date by remember(uid, coupleId, feature) { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val draft = CoupleDraft(title, description, date)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ Partner Hub", color = ShellDeep) }
                Spacer(Modifier.weight(1f))
                Text("Free launch access", color = ShellDeep, fontSize = 11.sp)
            }
            Text(feature.title, fontWeight = FontWeight.Bold, color = ShellInk, fontSize = 23.sp)
            Text(if (feature == CoupleFeature.Memories) "Save written memories together. Media uploads are not available yet." else "Shared with your connected partner.", fontSize = 12.sp, color = ShellMuted)
        }
        if (state.error != null) item { EmptyState("Could not open this space", state.error!!) }
        else if (state.data == null) item { Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        else {
            item {
                if (state.cached) Text("Offline preview. Connect to save changes.", color = ShellMuted, fontSize = 12.sp)
                JaanifyButton(onClick = { adding = !adding }, enabled = !busy && !state.cached, modifier = Modifier.fillMaxWidth()) { Text(if (adding) "Close form" else "Add new") }
            }
            if (adding) item {
                BrandCard {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(title, { title = it.take(120) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy)
                        OutlinedTextField(description, { description = it.take(1500) }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 5, enabled = !busy)
                        if (feature.usesDate) OutlinedTextField(date, { date = it.take(10) }, label = { Text(if (feature == CoupleFeature.Dates) "Date (YYYY-MM-DD)" else "Date (optional, YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy)
                        JaanifyButton(onClick = {
                            busy = true; error = null
                            scope.launch {
                                try { social.addCoupleEntry(uid, coupleId, feature, draft); title = ""; description = ""; date = ""; adding = false }
                                catch (e: CancellationException) { throw e }
                                catch (e: Exception) { error = e.message ?: "Could not save the item." }
                                finally { busy = false }
                            }
                        }, enabled = !busy && !state.cached && validCoupleDraft(feature, draft), modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Saving…" else "Save") }
                    }
                }
            }
            error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) } }
            if (state.data.orEmpty().isEmpty()) item { EmptyState("Nothing here yet", "Add your first item when you are ready.") }
            items(state.data.orEmpty(), key = { it.id }) { entry ->
                BrandCard {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(entry.title, fontWeight = FontWeight.Bold, color = ShellInk, fontSize = 16.sp)
                        if (entry.description.isNotBlank()) Text(entry.description, color = ShellMuted, fontSize = 13.sp)
                        if (entry.date.isNotBlank()) Text(entry.date, color = ShellDeep, fontSize = 12.sp)
                        if (entry.status.isNotBlank()) Text(entry.status, color = ShellDeep, fontSize = 12.sp)
                        if (feature in setOf(CoupleFeature.Wishlist, CoupleFeature.Goals) && entry.status != "Completed") {
                            TextButton(enabled = !busy && !state.cached, onClick = {
                                busy = true; error = null
                                scope.launch {
                                    try { social.completeCoupleEntry(uid, coupleId, feature, entry.id) }
                                    catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Could not update the item." }
                                    finally { busy = false }
                                }
                            }) { Text("Mark complete", color = ShellDeep) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfilePage(account: AccountIdentity, auth: AuthGateway, social: SocialGateway, partner: Remote<PartnerState>, contactCount: Int, onPartner: () -> Unit, onInbox: () -> Unit, onHelp: (HelpPage) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember(account.uid) { mutableStateOf(account.name.orEmpty()) }
    var username by remember(account.uid) { mutableStateOf("") }
    var bio by remember(account.uid) { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val notifications by social.notifications.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var notificationsOpen by remember { mutableStateOf(false) }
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
        BrandCard {
            Box(Modifier.fillMaxWidth().height(145.dp)) {
                Box(Modifier.fillMaxWidth().height(100.dp).background(Brush.horizontalGradient(listOf(Color(0xFFA9527C), Color(0xFFE997AD), Color(0xFFF8BDAD))))) { JaanifyCover(Modifier.fillMaxSize(), dark = false) }
                Box(Modifier.align(Alignment.BottomCenter)) { Avatar(name.ifBlank { "Jaanify" }, size = 90) }
            }
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name.ifBlank { "Your profile" }, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = ShellInk)
                if (username.isNotBlank()) Text("@$username", color = ShellMuted, fontSize = 14.sp)
                if (bio.isNotBlank()) Text(bio, color = ShellDeep, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.background(ShellBlush, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp))
                HorizontalDivider(Modifier.padding(vertical = 7.dp), color = ShellBorder)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        BrandIcon("person", ShellPink, Modifier.size(20.dp)); Text(contactCount.toString(), fontWeight = FontWeight.Bold, color = ShellInk); Text("CHATS", color = ShellMuted, fontSize = 10.sp)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        BrandIcon("heart", ShellPink, Modifier.size(20.dp)); Text(if (partner.data?.connected == true) "Connected" else "Not linked", fontWeight = FontWeight.Bold, fontSize = 13.sp); Text("PARTNER", color = ShellMuted, fontSize = 10.sp)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        BrandIcon("bell", ShellPink, Modifier.size(20.dp)); Text(if (notifications == "Enabled") "On" else "Off", fontWeight = FontWeight.Bold); Text("ALERTS", color = ShellMuted, fontSize = 10.sp)
                    }
                }
                TextButton(onClick = { editing = !editing }, enabled = loaded && !busy) { Text(if (editing) "Close editing" else "Edit profile", color = ShellDeep) }
                if (editing && loaded) {
                    OutlinedTextField(name, { name = it.take(100) }, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth(), enabled = !busy)
                    OutlinedTextField(username, { username = it.take(31) }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true)
                    OutlinedTextField(bio, { bio = it.take(200) }, label = { Text("About") }, modifier = Modifier.fillMaxWidth(), enabled = !busy, maxLines = 4)
                    Text("Your name, username and bio are visible to signed-in Jaanify members.", fontSize = 12.sp, color = ShellMuted)
                    JaanifyButton(onClick = {
                        busy = true; error = null; notice = null
                        scope.launch {
                            try { social.saveProfile(account.uid, name, username, bio); notice = "Profile saved."; editing = false }
                            catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message }
                            finally { busy = false }
                        }
                    }, enabled = !busy && name.trim().length >= 2 && isValidHandle(username), modifier = Modifier.fillMaxWidth()) { Text("Save profile") }
                } else if (!loaded && busy) CircularProgressIndicator()
                else if (!loaded) JaanifyOutlinedButton(onClick = { load() }) { Text("Retry profile") }
            }
        }
        BrandCard(click = onPartner) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(partner.data?.partnerName.orEmpty(), size = 46)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("MY PARTNER ♥", color = ShellDeep, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(if (partner.data?.connected == true) partner.data!!.partnerName else "Open Partner Hub", color = ShellInk, fontWeight = FontWeight.Bold)
                }
                BrandIcon("next", ShellMuted, Modifier.size(18.dp))
            }
        }
        BrandCard {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandIcon("lock", ShellPink, Modifier.size(19.dp)); Spacer(Modifier.width(6.dp))
                    Text("Account details", color = ShellInk, fontWeight = FontWeight.Bold)
                }
                if (!account.email.isNullOrBlank()) Text(account.email.orEmpty(), color = ShellMuted, fontSize = 13.sp)
                if (!account.phoneNumber.isNullOrBlank()) Text(account.phoneNumber.orEmpty(), color = ShellMuted, fontSize = 13.sp)
                Text("Identity verification is not available in this native build yet.", color = ShellMuted, fontSize = 11.sp)
            }
        }
        BrandCard {
            Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(ShellDeep, ShellPink))).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandIcon("gift", Color.White, Modifier.size(28.dp)); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Jaanify · Free launch access", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("No subscription purchase required for available features.", color = Color.White, fontSize = 11.sp)
                }
            }
        }
        BrandCard(click = onInbox) { Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandIcon("bell", ShellPink, Modifier.size(22.dp)); Spacer(Modifier.width(12.dp))
            Text("Notifications", color = ShellInk, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            BrandIcon("next", ShellMuted, Modifier.size(17.dp))
        } }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(JaanifyDesign.cardRadius)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = JaanifyDesign.touch).clickable(role = Role.Button) { notificationsOpen = !notificationsOpen }, verticalAlignment = Alignment.CenterVertically) {
                    BrandIcon("settings", ShellPink, Modifier.size(22.dp)); Spacer(Modifier.width(10.dp))
                    Text("Notification settings", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    BrandIcon(if (notificationsOpen) "up" else "down", ShellMuted, Modifier.size(18.dp))
                }
                if (notificationsOpen) {
                Text(notifications, color = ShellMuted, fontSize = 13.sp)
                if (notifications == "Enabled" || notifications.startsWith("Could not unregister")) JaanifyOutlinedButton(onClick = {
                    scope.launch {
                        try { social.disableNotifications() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Disable alerts") }
                else JaanifyButton(onClick = { social.enableNotifications() },
                    enabled = !notifications.contains("…"), modifier = Modifier.fillMaxWidth()) { Text("Enable alerts") }
                JaanifyOutlinedButton(onClick = social::openNotificationSettings, modifier = Modifier.fillMaxWidth()) { Text("Device notification settings") }
                }
            }
        }
        Text("Help & Policies", color = ShellInk, fontWeight = FontWeight.Bold)
        HelpLinks(!busy, onHelp)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        notice?.let { Text(it, color = JaanifyDesign.success) }
        JaanifyOutlinedButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try { auth.signOut() } catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = e.message ?: "Could not sign out." }
                finally { busy = false }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Log Out", color = ShellDeep) }
    }
}

@Composable
private fun NotificationInboxPage(social: SocialGateway, onBack: () -> Unit) {
    val alerts by social.notificationInbox.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandIconButton("back", "Back", onClick = onBack)
            Text("Notifications", color = ShellInk, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            BrandIconButton("settings", "Notification settings", onClick = social::openNotificationSettings)
        }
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
                BrandCard(click = { social.openAlert(alert) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        BrandIcon(if (alert.kind == "native_call") "phone" else "bell", ShellDeep, Modifier.size(21.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = if (alert.read) FontWeight.Medium else FontWeight.Bold, color = ShellInk)
                            Text(if (alert.read) "Opened" else "New", fontSize = 12.sp, color = ShellMuted)
                        }
                        if (!alert.read) Box(Modifier.size(8.dp).background(ShellPink, CircleShape)) else BrandIcon("next", ShellMuted, Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandCard(modifier: Modifier = Modifier, click: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(JaanifyDesign.cardRadius)).then(if (click != null) Modifier.heightIn(min = JaanifyDesign.touch).clickable(role = Role.Button) { click() } else Modifier),
        shape = RoundedCornerShape(JaanifyDesign.cardRadius), color = Color.White, border = BorderStroke(1.dp, ShellBorder), shadowElevation = 1.dp) {
        Column(content = content)
    }
}

@Composable
private fun SearchBox(value: String, change: (String) -> Unit, hint: String) {
    BrandCard {
        Row(Modifier.fillMaxWidth().heightIn(min = JaanifyDesign.touch).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandIcon("search", ShellMuted, Modifier.size(19.dp)); Spacer(Modifier.width(9.dp))
            BasicTextField(value, change, Modifier.weight(1f), singleLine = true,
                textStyle = TextStyle(color = ShellInk, fontSize = 14.sp), cursorBrush = SolidColor(ShellPink),
                decorationBox = { inner ->
                    Box { if (value.isEmpty()) Text(hint, fontSize = 14.sp, color = ShellMuted); inner() }
                })
        }
    }
}

@Composable
private fun SmallAction(label: String, icon: String, active: Boolean, click: () -> Unit) {
    Row(Modifier.heightIn(min = JaanifyDesign.touch).clip(RoundedCornerShape(JaanifyDesign.fieldRadius)).background(if (active) ShellRose else Color.White)
        .border(1.dp, if (active) ShellPink else ShellBorder, RoundedCornerShape(JaanifyDesign.fieldRadius)).clickable(role = Role.Button, onClick = click)
        .padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        BrandIcon(icon, ShellDeep, Modifier.size(15.dp)); Text(label, color = ShellInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BrandIconButton(name: String, description: String, tint: Color = ShellInk, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(JaanifyDesign.touch).semantics { contentDescription = description }) {
        BrandIcon(name, if (enabled) tint else ShellMuted.copy(alpha = .4f), Modifier.size(23.dp))
    }
}

@Composable
private fun DecorativeHearts() {
    Box(Modifier.fillMaxSize()) {
        Text("♥", fontSize = 94.sp, color = Color.White.copy(alpha = .12f), modifier = Modifier.align(Alignment.TopEnd).padding(end = 15.dp))
        Text("♥", fontSize = 55.sp, color = Color.White.copy(alpha = .12f), modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
    }
}

@Composable
private fun BrandIcon(name: String, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(tint, Offset(x, y), Offset(x2, y2), strokeWidth = 1.8f, cap = StrokeCap.Round)
            fun circle(x: Float, y: Float, r: Float) = drawCircle(tint, r, Offset(x,y), style = stroke)
            fun path(body: Path.() -> Unit) = drawPath(Path().apply(body), tint, style = stroke)
            fun rect(x: Float, y: Float, w: Float, h: Float) = drawRoundRect(tint, Offset(x,y), Size(w,h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f,2f), style = stroke)
            when(name) {
                "chat" -> path { moveTo(21f,11.5f); cubicTo(21f,17f,16.5f,21f,11f,21f); lineTo(3f,22f); lineTo(4.8f,16f); cubicTo(0f,7f,6f,2f,12f,2f); cubicTo(18f,2f,21f,6f,21f,11.5f); close() }
                "heart" -> path { moveTo(12f,20.5f); cubicTo(10f,19f,2f,13f,2f,8f); cubicTo(2f,2f,9f,1f,12f,7f); cubicTo(15f,1f,22f,2f,22f,8f); cubicTo(22f,13f,14f,19f,12f,20.5f); close() }
                "person" -> { circle(12f,7f,4f); path { moveTo(4f,22f); lineTo(4f,19f); cubicTo(4f,12f,20f,12f,20f,19f); lineTo(20f,22f) } }
                "phone" -> path { moveTo(5f,3f); lineTo(8f,3f); lineTo(10f,9f); lineTo(7.5f,11f); cubicTo(9f,14f,11f,16f,14f,17f); lineTo(16f,14f); lineTo(21f,16f); lineTo(21f,20f); cubicTo(21f,23f,13f,22f,7f,16f); cubicTo(1f,10f,0f,3f,5f,3f); close() }
                "video" -> { rect(2f,5f,14f,14f); path { moveTo(16f,9f); lineTo(22f,6f); lineTo(22f,18f); lineTo(16f,15f) } }
                "bell" -> { path { moveTo(4f,17f); cubicTo(7f,14f,6f,12f,6f,8f); cubicTo(6f,0f,18f,0f,18f,8f); cubicTo(18f,12f,17f,14f,20f,17f); close() }; path { moveTo(10f,21f); quadraticTo(12f,23f,14f,21f) } }
                "search" -> { circle(10f,10f,6.5f); line(15f,15f,21f,21f) }
                "lock" -> { rect(5f,10f,14f,11f); path { moveTo(8f,10f); lineTo(8f,7f); cubicTo(8f,1f,16f,1f,16f,7f); lineTo(16f,10f) }; line(12f,14f,12f,17f) }
                "archive" -> { rect(4f,8f,16f,13f); rect(2f,3f,20f,5f); line(10f,12f,14f,12f) }
                "calendar" -> { rect(3f,5f,18f,16f); line(7f,2f,7f,7f); line(17f,2f,17f,7f); line(3f,10f,21f,10f) }
                "photo" -> { rect(3f,3f,18f,18f); circle(8f,8f,2f); path { moveTo(3f,19f); lineTo(11f,12f); lineTo(15f,16f); lineTo(18f,13f); lineTo(21f,16f) } }
                "gift" -> { rect(4f,10f,16f,12f); rect(2f,6f,20f,4f); line(12f,6f,12f,22f); path { moveTo(12f,6f); cubicTo(3f,7f,3f,-1f,8f,2f); lineTo(12f,6f); cubicTo(17f,-3f,22f,7f,12f,6f) } }
                "target" -> { circle(12f,12f,10f); circle(12f,12f,6f); circle(12f,12f,2f) }
                "settings" -> { circle(12f,12f,4f); path { moveTo(10f,2f); lineTo(14f,2f); lineTo(15f,5f); lineTo(18f,6f); lineTo(21f,5f); lineTo(23f,9f); lineTo(20f,11f); lineTo(20f,13f); lineTo(23f,15f); lineTo(21f,19f); lineTo(18f,18f); lineTo(15f,19f); lineTo(14f,22f); lineTo(10f,22f); lineTo(9f,19f); lineTo(6f,18f); lineTo(3f,19f); lineTo(1f,15f); lineTo(4f,13f); lineTo(4f,11f); lineTo(1f,9f); lineTo(3f,5f); lineTo(6f,6f); lineTo(9f,5f); close() } }
                "send" -> path { moveTo(2f,3f); lineTo(22f,12f); lineTo(2f,21f); lineTo(5f,12f); lineTo(2f,3f); moveTo(5f,12f); lineTo(16f,12f) }
                "plus" -> { line(12f,4f,12f,20f); line(4f,12f,20f,12f) }
                "back" -> { line(19f,12f,5f,12f); line(5f,12f,11f,6f); line(5f,12f,11f,18f) }
                "next" -> { line(9f,5f,16f,12f); line(16f,12f,9f,19f) }
                "up" -> { line(5f,15f,12f,8f); line(12f,8f,19f,15f) }
                "down" -> { line(5f,9f,12f,16f); line(12f,16f,19f,9f) }
                else -> circle(12f,12f,8f)
            }
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun JaanifyCover(modifier: Modifier, dark: Boolean) {
    val cover by produceState<ImageBitmap?>(initialValue = null) {
        try {
            value = Res.readBytes("files/jaanify_memories.webp").decodeToImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            value = null // Retain the themed gradient if resource loading fails.
        }
    }
    Box(modifier) {
        cover?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(if (dark)
            Brush.verticalGradient(listOf(Color(0x2267274D), Color(0xA65B183D))) else
            Brush.horizontalGradient(listOf(Color(0x65CE4084), Color(0x66F08D88)))))
    }
}
