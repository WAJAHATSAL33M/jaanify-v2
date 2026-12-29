package com.jaanify.shared.auth

data class DialCountry(val name: String, val iso: String, val dial: String, val flag: String)

val DialCountries = listOf(
    DialCountry("Pakistan", "PK", "+92", "🇵🇰"),
    DialCountry("United States", "US", "+1", "🇺🇸"),
    DialCountry("United Kingdom", "GB", "+44", "🇬🇧"),
    DialCountry("United Arab Emirates", "AE", "+971", "🇦🇪"),
    DialCountry("Saudi Arabia", "SA", "+966", "🇸🇦"),
    DialCountry("India", "IN", "+91", "🇮🇳"),
    DialCountry("Canada", "CA", "+1", "🇨🇦"),
    DialCountry("Australia", "AU", "+61", "🇦🇺"),
    DialCountry("Germany", "DE", "+49", "🇩🇪"),
    DialCountry("Turkey", "TR", "+90", "🇹🇷")
)

enum class EmailMode { Login, Signup, Reset }

fun normalizePhone(country: DialCountry, local: String): String? {
    val raw = local.trim()
    if (raw.isEmpty() || raw.any { it !in '0'..'9' && it !in " ()-+" }) return null
    if (raw.drop(1).contains('+')) return null
    val digits = raw.filter { it in '0'..'9' }
    val result = if (raw.startsWith("+")) "+$digits" else country.dial + digits.trimStart('0')
    return result.takeIf { Regex("^\\+[1-9][0-9]{7,14}$").matches(it) }
}

fun validateEmailForm(mode: EmailMode, name: String, email: String, password: String): String? = when {
    mode == EmailMode.Signup && name.trim().isEmpty() -> "Enter your full name."
    !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email.trim()) -> "Enter a valid email address."
    mode != EmailMode.Reset && password.length < 6 -> "Enter a password with at least 6 characters."
    else -> null
}
