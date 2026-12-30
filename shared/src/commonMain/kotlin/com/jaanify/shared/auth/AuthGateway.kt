package com.jaanify.shared.auth

import kotlinx.coroutines.flow.StateFlow

data class AccountIdentity(
    val uid: String,
    val name: String?,
    val email: String?,
    val phoneNumber: String?
)

data class AuthSession(val ready: Boolean = false, val account: AccountIdentity? = null)
enum class PhoneStart { CodeSent, Verified }

interface AuthGateway {
    val session: StateFlow<AuthSession>
    suspend fun signIn(email: String, password: String)
    suspend fun signUp(name: String, email: String, password: String)
    suspend fun resetPassword(email: String)
    suspend fun signInWithGoogle()
    suspend fun sendPhoneCode(phone: String, resend: Boolean = false): PhoneStart
    suspend fun verifyPhoneCode(code: String)
    fun cancelPhone()
    suspend fun updateName(name: String)
    suspend fun submitSupportTicket(category: String, subject: String, message: String): String
    suspend fun signOut()
}

class AuthFailure(message: String) : Exception(message)
