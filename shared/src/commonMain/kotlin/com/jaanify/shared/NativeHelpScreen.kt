package com.jaanify.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaanify.shared.auth.AccountIdentity
import com.jaanify.shared.auth.AuthGateway
import com.jaanify.shared.auth.AuthFailure
import com.jaanify.shared.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi

internal enum class HelpPage(val title: String) {
    Terms("Terms of Service"),
    Privacy("Privacy Policy"),
    Payment("Payment Policy"),
    Support("Help & Support"),
    DeleteAccount("Delete Account")
}

private const val SupportEmail = "info@jaanify.com"
private val Categories = listOf("Account", "Pairing", "Privacy", "Bug", "Feedback")

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun NativeHelpScreen(
    page: HelpPage,
    gateway: AuthGateway?,
    account: AccountIdentity?,
    onNavigate: (HelpPage) -> Unit,
    onBack: () -> Unit
) {
    var submitting by remember(page, account?.uid) { mutableStateOf(false) }
    BackHandler(enabled = true) { if (!submitting) onBack() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 0.dp, tonalElevation = 0.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack, enabled = !submitting, modifier = Modifier.heightIn(min = JaanifyDesign.touch)) { Text("‹ Back") }
                Text(page.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (page) {
                HelpPage.Terms -> PolicyDocument("files/legal/terms.txt")
                HelpPage.Privacy -> PolicyDocument("files/legal/privacy.txt")
                HelpPage.Payment -> PaymentPolicy { onNavigate(HelpPage.Support) }
                HelpPage.Support -> RequestPage(
                    deletion = false, gateway = gateway, account = account,
                    onSignIn = onBack, onNavigate = onNavigate, onBusy = { submitting = it }
                )
                HelpPage.DeleteAccount -> RequestPage(
                    deletion = true, gateway = gateway, account = account,
                    onSignIn = onBack, onNavigate = onNavigate, onBusy = { submitting = it }
                )
            }
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun PolicyDocument(path: String) {
    var body by remember(path) { mutableStateOf<String?>(null) }
    var failed by remember(path) { mutableStateOf(false) }
    var attempt by remember(path) { mutableStateOf(0) }
    LaunchedEffect(path, attempt) {
        failed = false
        try { body = Res.readBytes(path).decodeToString() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val document = body
    when {
        failed -> Column(Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Unable to load this document.")
            JaanifyButton(onClick = { attempt++ }) { Text("Retry") }
        }
        document == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> {
            val paragraphs = remember(document) { document.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() } }
            SelectionContainer {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text("Official policy · Version 1.0 · 13 December 2026",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    items(paragraphs) { paragraph ->
                        val heading = paragraph.lines().firstOrNull().orEmpty()
                        val isHeading = heading.matches(Regex("^\\d+(?:\\.\\d+)*\\.?\\s+.+")) && heading.length < 100
                        if (isHeading && paragraph.contains('\n')) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(heading, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(paragraph.substringAfter('\n'), fontSize = 15.sp, lineHeight = 22.sp)
                            }
                        } else {
                            Text(paragraph, fontSize = if (isHeading) 16.sp else 14.sp,
                                fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal, lineHeight = 21.sp)
                        }
                    }
                }
            }
        }
    }
}

private data class PaymentSection(val title: String, val summary: String, val points: List<String>)

private val PaymentSections = listOf(
    PaymentSection("Google Play Billing Only", "All digital Partner Premium subscriptions on Android are billed exclusively via Google Play.", listOf(
        "Jaanify follows Google Play's Payments Policy for in-app digital features and subscriptions.",
        "Jaanify never collects, views, or stores your card number, bank, or UPI credentials.",
        "Final local currency price and applicable taxes are shown by Google Play before you confirm."
    )),
    PaymentSection("Pricing & Auto-Renewal", "Couple Plus ($2.99/month) and Couple Pro ($20.99/year) renew automatically unless canceled.", listOf(
        "Your Google Play account is charged only after you confirm inside the Google Play checkout sheet.",
        "Subscriptions auto-renew unless canceled at least 24 hours before the current billing period ends.",
        "Any future price change requires advance notice through Google Play Subscriptions Policy."
    )),
    PaymentSection("Cancellation", "Cancel or switch plans directly in your store's subscription settings.", listOf(
        "Android: Google Play → Profile → Payments & subscriptions → Subscriptions → Jaanify.",
        "iOS: Settings → Apple Account → Subscriptions → Jaanify.",
        "Uninstalling or deleting your account does not automatically cancel a store subscription.",
        "After canceling, premium access normally remains active until the end of the paid cycle."
    )),
    PaymentSection("Refunds & Billing Support", "Refunds follow the applicable store's rules and consumer law.", listOf(
        "The existing Jaanify Android policy directs Google Play refund requests within 48 hours to Google Play Order History.",
        "For older billing issues, contact Help & Support with your Google Play Order ID.",
        "Approved refunds revoke access once the store confirms the refund."
    )),
    PaymentSection("Grace Period & Restore Purchases", "Store-managed payment retries and restoration protect subscription access.", listOf(
        "If a renewal payment fails, Google Play may grant a grace period.",
        "Restore Purchases will synchronize verified subscriptions when the native purchase feature is available."
    )),
    PaymentSection("Server-Side Purchase Verification", "Purchases must be verified before paid access unlocks.", listOf(
        "The existing Android billing policy uses Google Play Developer API Subscriptions V2.",
        "Verified purchases are acknowledged within Google Play's three-day policy window."
    ))
)

@Composable
private fun PaymentPolicy(onSupport: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            HelpCard("Payment & Billing Policy") {
                Text("Published policy · December 2026", style = MaterialTheme.typography.labelMedium)
                Text("Purchasing and restoring subscriptions are not yet available in this native version. Existing subscriptions remain managed by the appropriate app store; the final checkout price governs.")
            }
        }
        items(PaymentSections) { section ->
            HelpCard(section.title) {
                Text(section.summary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                section.points.forEach { Text("• $it", fontSize = 14.sp, lineHeight = 20.sp) }
            }
        }
        item { JaanifyButton(onClick = onSupport, modifier = Modifier.fillMaxWidth()) { Text("Billing support") } }
    }
}

@Composable
private fun HelpCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(shape = RoundedCornerShape(JaanifyDesign.cardRadius), colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface), border = androidx.compose.foundation.BorderStroke(1.dp, JaanifyDesign.stroke)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun RequestPage(
    deletion: Boolean,
    gateway: AuthGateway?,
    account: AccountIdentity?,
    onSignIn: () -> Unit,
    onNavigate: (HelpPage) -> Unit,
    onBusy: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var category by remember(deletion, account?.uid) { mutableStateOf("Account") }
    var subject by remember(deletion, account?.uid) { mutableStateOf("") }
    var message by remember(deletion, account?.uid) { mutableStateOf("") }
    var categoriesOpen by remember { mutableStateOf(false) }
    var accepted by remember(account?.uid) { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ticket by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun submit() {
        val service = gateway ?: return
        if (account == null || busy || ticket != null) return
        val requestedSubject = if (deletion) "Account deletion request" else subject.trim()
        val requestedMessage = if (deletion)
            "I request permanent deletion of my Jaanify account and associated personal data. I understand store subscriptions must be cancelled separately. " +
                message.trim()
            else message.trim()
        if (requestedSubject.isBlank() || requestedMessage.isBlank()) {
            error = "Enter a subject and message."
            return
        }
        busy = true
        onBusy(true)
        error = null
        scope.launch {
            try {
                ticket = service.submitSupportTicket(if (deletion) "Account" else category, requestedSubject, requestedMessage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthFailure) {
                error = e.message
            } catch (_: Exception) {
                error = "Could not submit your request. Please try again."
            } finally {
                busy = false
                onBusy(false)
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (deletion) {
            HelpCard("Permanent account deletion") {
                Text("Request deletion of your Jaanify account and associated personal data from inside the app.")
                Text("Deletion requests are reviewed by Jaanify support. Submitting a request does not immediately delete your account.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Deleting your account does not cancel an active store subscription. Cancel it separately in your store settings.")
                TextButton(onClick = { onNavigate(HelpPage.Privacy) }, enabled = !busy) { Text("Read the Privacy Policy") }
            }
        } else {
            HelpCard("How can we help?") {
                Text("For sign-in, account, pairing, privacy or technical problems, submit a support ticket. Never include passwords, verification codes or payment card details.")
            }
        }

        when {
            ticket != null -> HelpCard(if (deletion) "Deletion request submitted" else "Support request submitted") {
                Text("Your request was saved to Jaanify support. Reference:")
                SelectionContainer { Text(ticket.orEmpty(), fontWeight = FontWeight.Bold) }
                Text(if (deletion) "Your account remains active until support processes the request." else "Keep this reference in case you need to contact support.")
                JaanifyOutlinedButton(onClick = { clipboard.setText(AnnotatedString(ticket.orEmpty())); copied = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (copied) "Reference copied" else "Copy reference")
                }
                JaanifyButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            }
            account == null || gateway == null -> HelpCard("Sign in to continue") {
                Text("We need to verify your account before you can submit an in-app request. You can still read the policies and copy our support email below.")
                JaanifyButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text("Return to sign in") }
            }
            else -> HelpCard(if (deletion) "Request deletion" else "Send a support ticket") {
                if (!deletion) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    Box(Modifier.fillMaxWidth()) {
                        JaanifyOutlinedButton(onClick = { categoriesOpen = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(category, Modifier.weight(1f)); Text("⌄")
                        }
                        DropdownMenu(expanded = categoriesOpen, onDismissRequest = { categoriesOpen = false }) {
                            Categories.forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = { category = option; categoriesOpen = false })
                            }
                        }
                    }
                    OutlinedTextField(subject, { subject = it.take(140); error = null }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth(), label = { Text("Subject") }, singleLine = true)
                }
                OutlinedTextField(message, { message = it.take(if (deletion) 500 else 2000); error = null },
                    enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (deletion) "Reason (optional)" else "Describe your issue") }, minLines = 3, maxLines = 8)
                if (deletion) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(accepted, { accepted = it }, enabled = !busy)
                        Text("I understand that completed account deletion is permanent.", fontSize = 13.sp)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                JaanifyButton(
                    enabled = !busy && (if (deletion) accepted else subject.isNotBlank() && message.isNotBlank()),
                    onClick = { if (deletion) confirm = true else submit() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Submitting…" else if (deletion) "Request account deletion" else "Submit ticket") }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        if (ticket == null) HelpCard("Contact details") {
            Text("Jaanify support")
            SelectionContainer { Text(SupportEmail, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
            JaanifyOutlinedButton(onClick = { clipboard.setText(AnnotatedString(SupportEmail)); copied = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (copied) "Email copied" else "Copy support email")
            }
            Text("If you cannot access your account, contact support using your registered email or provide your account details without including your password or OTP.", fontSize = 13.sp)
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Confirm deletion request") },
        text = { Text("Send a permanent account deletion request for the signed-in account? Your account will remain active until support completes deletion.") },
        confirmButton = { TextButton(onClick = { confirm = false; submit() }) { Text("Submit request") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}
