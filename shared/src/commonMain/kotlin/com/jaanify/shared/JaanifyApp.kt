package com.jaanify.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaanify.shared.auth.*
import com.jaanify.shared.social.SocialGateway
import com.jaanify.shared.resources.Res
import com.jaanify.shared.resources.jaanify_logo
import com.jaanify.shared.resources.google_mark
import com.jaanify.shared.resources.phone_mark
import com.jaanify.shared.resources.email_mark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.draw.alpha
import org.jetbrains.compose.resources.painterResource

private val Pink = JaanifyDesign.primary
private val Ink = JaanifyDesign.ink
private val Muted = JaanifyDesign.muted
private val Border = JaanifyDesign.stroke
private val Blush = JaanifyDesign.canvas
private val CardShape = RoundedCornerShape(JaanifyDesign.sheetRadius)
private val FieldShape = RoundedCornerShape(JaanifyDesign.fieldRadius)

@Composable
fun JaanifyApp(authGateway: AuthGateway? = null, socialGateway: SocialGateway? = null, onStartCall: ((String, String, Boolean) -> Unit)? = null) {
    var opening by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<HelpPage?>(null) }
    val accountSession = authGateway?.session?.collectAsState()?.value ?: AuthSession(ready = true)
    LaunchedEffect(Unit) {
        delay(700)
        opening = false
    }
    MaterialTheme(colorScheme = JaanifyDesign.colors, typography = JaanifyDesign.typography, shapes = JaanifyDesign.shapes) {
        AmbientCanvas {
            val account = accountSession.account
            when {
                opening || !accountSession.ready -> SplashScreen()
                page != null -> NativeHelpScreen(page!!, authGateway, account, onNavigate = { page = it }, onBack = { page = null })
                account != null && !busy && authGateway != null && socialGateway != null && !account.name.isNullOrBlank() ->
                    NativeDashboard(account, authGateway, socialGateway, onStartCall) { page = it }
                account != null && !busy && authGateway != null -> AccountScreen(authGateway, account) { page = it }
                else -> AuthScreen(authGateway, busy, { busy = it }) { page = it }
            }
        }
    }
}

@Composable
private fun AmbientCanvas(content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Blush)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        Box(
            Modifier.fillMaxSize()
                .background(Brush.radialGradient(listOf(JaanifyDesign.soft.copy(alpha = .85f), Color.Transparent),
                    center = Offset(w * .15f, h * .10f), radius = maxOf(w, h) * .58f))
                .background(Brush.radialGradient(listOf(JaanifyDesign.soft.copy(alpha = .65f), Color.Transparent),
                    center = Offset(w * .85f, h * .92f), radius = maxOf(w, h) * .60f))
                .safeDrawingPadding().imePadding(),
            contentAlignment = Alignment.Center, content = content
        )
    }
}

@Composable
private fun BrandLogo(size: Int, corner: Int) {
    Image(
        painterResource(Res.drawable.jaanify_logo), "Jaanify",
        Modifier.size(size.dp).shadow(7.dp, RoundedCornerShape(corner.dp), ambientColor = Pink, spotColor = Pink)
            .clip(RoundedCornerShape(corner.dp)),
        contentScale = ContentScale.Crop
    )
}

@Composable
private fun SplashScreen() {
    Column(
        Modifier.shadow(12.dp, RoundedCornerShape(24.dp), ambientColor = Pink, spotColor = Pink)
            .background(Color.White, RoundedCornerShape(24.dp))
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BrandLogo(48, 14)
        Text("Opening Jaanify…", color = Pink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AuthScreen(gateway: AuthGateway?, busy: Boolean, onBusyChange: (Boolean) -> Unit, onOpenPage: (HelpPage) -> Unit) {
    var phoneMethod by remember { mutableStateOf(true) }
    var country by remember { mutableStateOf(DialCountries.first()) }
    var number by remember { mutableStateOf("") }
    var emailMode by remember { mutableStateOf(EmailMode.Login) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var otpNumber by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var resendSeconds by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) { delay(1000); resendSeconds-- }
    }
    fun runAuth(action: suspend (AuthGateway) -> Unit) {
        if (busy) return
        if (gateway == null) { message = "Firebase is not configured for this build."; return }
        message = null
        notice = null
        onBusyChange(true)
        scope.launch {
            try { action(gateway) }
            catch (e: CancellationException) { throw e }
            catch (e: AuthFailure) { message = e.message }
            catch (_: Exception) { message = "Could not complete the request. Please try again." }
            finally { onBusyChange(false) }
        }
    }
    fun changeMethod(phone: Boolean) {
        if (busy) return
        gateway?.cancelPhone()
        phoneMethod = phone
        otpNumber = null
        code = ""
        resendSeconds = 0
        password = ""
        message = null
        notice = null
        emailMode = EmailMode.Login
    }
    fun changeMode(mode: EmailMode) {
        if (busy) return
        emailMode = mode
        password = ""
        message = null
        notice = null
    }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 390.dp).fillMaxWidth()
                .shadow(14.dp, CardShape, ambientColor = Pink.copy(alpha = .18f), spotColor = Pink.copy(alpha = .18f))
                .background(Color.White, CardShape).padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandLogo(60, 16)
            Spacer(Modifier.height(10.dp))
            Text("Jaanify", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.7).sp)
            Spacer(Modifier.height(4.dp))
            Text(if (!phoneMethod && emailMode == EmailMode.Reset) "Enter your email to reset your password." else "Real connections. Genuine trust.",
                color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))

            if (phoneMethod && otpNumber != null) {
                Text("Enter the code sent to ${otpNumber}", color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                FieldLabel("Verification Code")
                EntryField(code, { if (!busy) { code = it.filter(Char::isDigit).take(6); message = null } }, "6-digit code", KeyboardType.Number)
                Spacer(Modifier.height(16.dp))
                message?.let { StatusMessage(it); Spacer(Modifier.height(10.dp)) }
                PinkButton(if (busy) "Verifying…" else "Verify Code", !busy) {
                    if (code.length != 6) message = "Enter the 6-digit verification code."
                    else runAuth { it.verifyPhoneCode(code) }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(enabled = !busy && resendSeconds == 0, onClick = {
                    val phone = otpNumber
                    if (phone != null) runAuth {
                        if (it.sendPhoneCode(phone, resend = true) == PhoneStart.CodeSent) {
                            code = ""; resendSeconds = 60
                        }
                    }
                }) { Text(if (resendSeconds > 0) "Resend code in ${resendSeconds}s" else "Resend Code") }
                TextButton(enabled = !busy, onClick = { changeMethod(true) }) { Text("Change phone number") }
            } else if (phoneMethod) {
                FieldLabel("Phone Number")
                PhoneField(country, { country = it; message = null }, number, { number = it; message = null })
                Spacer(Modifier.height(16.dp))
                FieldLabel("Sign-In Method")
                MethodTabs(true, ::changeMethod)
                Spacer(Modifier.height(16.dp))
                message?.let { StatusMessage(it); Spacer(Modifier.height(10.dp)) }
                PinkButton(if (busy) "Sending…" else "Send Verification Code", !busy) {
                    val phone = normalizePhone(country, number)
                    if (phone == null) message = "Enter a valid phone number."
                    else runAuth {
                        if (it.sendPhoneCode(phone) == PhoneStart.CodeSent) {
                            otpNumber = phone
                            code = ""
                            resendSeconds = 60
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                DividerLabel("OR")
                Spacer(Modifier.height(16.dp))
                GoogleButton(!busy) { runAuth { it.signInWithGoogle() } }
            } else {
                if (emailMode != EmailMode.Reset) {
                    GoogleButton(!busy) { runAuth { it.signInWithGoogle() } }
                    Spacer(Modifier.height(14.dp))
                    DividerLabel("or use email & password")
                    Spacer(Modifier.height(14.dp))
                }
                if (emailMode == EmailMode.Signup) {
                    FieldLabel("Full Name")
                    EntryField(name, { name = it.take(100); message = null }, "Enter your full name", KeyboardType.Text)
                    Spacer(Modifier.height(14.dp))
                }
                FieldLabel("Email Address")
                EntryField(email, { email = it; message = null }, "Enter your email", KeyboardType.Email)
                Spacer(Modifier.height(14.dp))
                if (emailMode != EmailMode.Reset) {
                    FieldLabel("Password")
                    EntryField(password, { password = it; message = null }, "Enter your password", KeyboardType.Password,
                        if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation()) {
                        IconButton(onClick = { passwordVisible = !passwordVisible }, modifier = Modifier.size(JaanifyDesign.touch).semantics {
                            contentDescription = if (passwordVisible) "Hide password" else "Show password"
                        }) {
                            JaanifyActionIcon(if (passwordVisible) "eye_off" else "eye", Muted)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (emailMode == EmailMode.Login) {
                        TextButton(onClick = { changeMode(EmailMode.Reset) }, modifier = Modifier.align(Alignment.End).heightIn(min = JaanifyDesign.touch)) {
                            Text("Forgot password?", color = Pink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                FieldLabel("Sign-In Method")
                MethodTabs(false, ::changeMethod)
                Spacer(Modifier.height(16.dp))
                message?.let { StatusMessage(it); Spacer(Modifier.height(10.dp)) }
                notice?.let { Text(it, color = JaanifyDesign.success, fontSize = 12.sp); Spacer(Modifier.height(10.dp)) }
                PinkButton(if (busy) "Please wait…" else when (emailMode) { EmailMode.Login -> "Sign In"; EmailMode.Signup -> "Create Account"; EmailMode.Reset -> "Send Reset Link" }, !busy) {
                    val mode = emailMode
                    val enteredEmail = email.trim()
                    val enteredName = name.trim()
                    val enteredPassword = password
                    val error = validateEmailForm(mode, enteredName, enteredEmail, enteredPassword)
                    if (error != null) message = error
                    else runAuth {
                        when (mode) {
                            EmailMode.Login -> it.signIn(enteredEmail, enteredPassword)
                            EmailMode.Signup -> it.signUp(enteredName, enteredEmail, enteredPassword)
                            EmailMode.Reset -> {
                                it.resetPassword(enteredEmail)
                                notice = "If that email has an account, a reset link will be sent."
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when(emailMode) { EmailMode.Login -> "Don't have an account? Sign Up"; EmailMode.Signup -> "Already have an account? Sign In"; EmailMode.Reset -> "Back to Sign In" },
                    color = Pink, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.heightIn(min = JaanifyDesign.touch).clickable(role = Role.Button) { changeMode(if (emailMode == EmailMode.Login) EmailMode.Signup else EmailMode.Login) }.padding(vertical = 14.dp, horizontal = 8.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text("18+ only · By continuing, you agree to our Terms & Privacy Policy.",
                color = Muted, fontSize = 11.sp, lineHeight = 15.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp))
            Spacer(Modifier.height(6.dp))
            HelpLinks(enabled = !busy) {
                gateway?.cancelPhone()
                onOpenPage(it)
            }
        }
    }
}

@Composable
private fun AccountScreen(gateway: AuthGateway, account: AccountIdentity, onOpenPage: (HelpPage) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember(account.uid) { mutableStateOf(account.name.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.padding(16.dp).widthIn(max = 390.dp).fillMaxWidth()
            .shadow(12.dp, CardShape).background(Color.White, CardShape).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BrandLogo(60, 16)
        Text(if (account.name.isNullOrBlank()) "Complete your profile" else "Welcome, ${account.name}", color = Ink,
            fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(account.email ?: account.phoneNumber.orEmpty(), color = Muted, fontSize = 14.sp)
        if (account.name.isNullOrBlank()) {
            FieldLabel("Full Name")
            EntryField(name, { if (!busy) name = it.take(100) }, "Enter your full name", KeyboardType.Text)
            PinkButton(if (busy) "Saving…" else "Save Profile", !busy) {
                if (name.trim().length < 2) error = "Enter your full name."
                else {
                    busy = true; error = null
                    scope.launch {
                        try { gateway.updateName(name.trim()) }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.message ?: "Could not save your profile." }
                        finally { busy = false }
                    }
                }
            }
        } else {
            Text("You are signed in.", color = Muted, fontSize = 14.sp)
        }
        error?.let { StatusMessage(it) }
        HelpLinks(!busy, onOpenPage)
        TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try { gateway.signOut() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = e.message ?: "Could not sign out." }
                finally { busy = false }
            }
        }) { Text("Sign Out") }
    }
}

@Composable
private fun FieldLabel(label: String) {
    Text(label, Modifier.fillMaxWidth().padding(bottom = 6.dp), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun EntryField(value: String, change: (String) -> Unit, placeholder: String, type: KeyboardType,
                       transformation: VisualTransformation = VisualTransformation.None,
                       trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = JaanifyDesign.touch).border(1.dp, Border, FieldShape).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(value, change, modifier = Modifier.weight(1f).padding(vertical = 12.dp).semantics { contentDescription = placeholder },
            singleLine = true, textStyle = TextStyle(color = Ink, fontSize = 14.sp),
            cursorBrush = SolidColor(Pink), keyboardOptions = KeyboardOptions(keyboardType = type),
            visualTransformation = transformation,
            decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, color = Muted, fontSize = 14.sp); inner() } })
        trailing?.invoke()
    }
}

@Composable
private fun PhoneField(country: DialCountry, select: (DialCountry) -> Unit, number: String, change: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = JaanifyDesign.touch).border(1.dp, Border, FieldShape),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(Modifier.heightIn(min = JaanifyDesign.touch).clickable(role = Role.Button) { expanded = true }.semantics { contentDescription = "Country dial code" }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(country.flag, fontSize = 15.sp); Spacer(Modifier.width(4.dp)); Text("⌄", color = Muted, fontSize = 14.sp)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DialCountries.forEach { item ->
                    DropdownMenuItem(text = { Text("${item.flag}  ${item.name} (${item.dial})") }, onClick = { select(item); expanded = false })
                }
            }
        }
        Box(Modifier.height(36.dp).width(1.dp).background(Color(0xFFF3F4F6)))
        Text(country.dial, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp, end = 6.dp))
        BasicTextField(number, change, Modifier.weight(1f).padding(vertical = 12.dp, horizontal = 2.dp).semantics { contentDescription = "Phone Number" },
            singleLine = true, textStyle = TextStyle(color = Ink, fontSize = 14.sp),
            cursorBrush = SolidColor(Pink), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            decorationBox = { inner -> Box { if (number.isEmpty()) Text("300 1234567", color = Muted, fontSize = 14.sp); inner() } })
    }
}

@Composable
private fun MethodTabs(phone: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(true, false).forEach { selected ->
            val active = phone == selected
            Box(Modifier.weight(1f).heightIn(min = JaanifyDesign.touch).border(if (active) 1.5.dp else 1.dp, if (active) Pink else Border, FieldShape)
                .clip(FieldShape).background(if (active) JaanifyDesign.soft else JaanifyDesign.surface).selectable(selected = active, role = Role.Tab, onClick = { change(selected) }), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tint = if (active) Pink else Color(0xFF374151)
                    Image(painterResource(if (selected) Res.drawable.phone_mark else Res.drawable.email_mark), null,
                        Modifier.size(16.dp), colorFilter = ColorFilter.tint(tint))
                    Text(if (selected) "Phone SMS" else "Email", fontSize = 13.sp, color = tint, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PinkButton(label: String, enabled: Boolean = true, click: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = JaanifyDesign.buttonHeight).alpha(if (enabled) 1f else .6f).shadow(1.dp, FieldShape)
        .clip(FieldShape).background(Pink)
        .clickable(enabled = enabled, role = Role.Button, onClick = click).padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun GoogleButton(enabled: Boolean = true, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = JaanifyDesign.buttonHeight).alpha(if (enabled) 1f else .6f).clip(FieldShape).border(1.dp, Border, FieldShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = click).padding(10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(Res.drawable.google_mark), null, Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text("Continue with Google", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DividerLabel(label: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = Border)
        Text(label, Modifier.padding(horizontal = 10.dp), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        HorizontalDivider(Modifier.weight(1f), color = Border)
    }
}

@Composable
private fun StatusMessage(message: String) {
    Text(message, Modifier.fillMaxWidth().background(Color(0xFFFFF1F5), FieldShape).border(1.dp, Color(0xFFFECDD3), FieldShape).padding(12.dp),
        fontSize = 12.sp, color = JaanifyDesign.error, lineHeight = 17.sp)
}

@Composable
internal fun HelpLinks(enabled: Boolean, onOpenPage: (HelpPage) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(
            listOf("Terms" to HelpPage.Terms, "Privacy Policy" to HelpPage.Privacy, "Payment Policy" to HelpPage.Payment),
            listOf("Delete Account" to HelpPage.DeleteAccount, "Support" to HelpPage.Support)
        ).forEach { links ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                links.forEach { item ->
                    TextButton(onClick = { onOpenPage(item.second) }, enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = JaanifyDesign.touch),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                        Text(item.first, fontSize = 12.sp, color = if (enabled) Pink else Muted, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
