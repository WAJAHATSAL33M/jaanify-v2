package com.jaanify.shared.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull

class AuthInputTest {
    @Test fun normalizePakistanLocal() {
        assertEquals("+923001234567", normalizePhone(DialCountries.first(), "0300 1234567"))
    }
    @Test fun internationalPhoneIsNotPrefixedTwice() {
        assertEquals("+442079460123", normalizePhone(DialCountries.first(), "+44 20 7946 0123"))
    }
    @Test fun rejectInvalidPhone() {
        assertNull(normalizePhone(DialCountries.first(), "123"))
        assertNull(normalizePhone(DialCountries.first(), "300abc4567"))
    }
    @Test fun validateEmailModes() {
        assertNull(validateEmailForm(EmailMode.Login, "", "one@example.com", "abcdef"))
        assertNotNull(validateEmailForm(EmailMode.Login, "", "one@example.com", "abc"))
        assertNotNull(validateEmailForm(EmailMode.Signup, "", "one@example.com", "abcdef"))
        assertNull(validateEmailForm(EmailMode.Reset, "", "one@example.com", ""))
    }
}
