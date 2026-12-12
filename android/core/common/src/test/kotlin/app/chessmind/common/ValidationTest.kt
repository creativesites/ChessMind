package app.chessmind.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidationTest {
    @Test
    fun email() {
        assertNull(CredentialsValidator.emailError("dana@example.com"))
        assertNull(CredentialsValidator.emailError("  dana@example.com "))
        listOf("", "dana", "dana@", "dana@example", "da na@example.com").forEach {
            assertEquals(it, "Enter a valid email address", CredentialsValidator.emailError(it))
        }
    }

    @Test
    fun password() {
        assertNull(CredentialsValidator.passwordError("12345678"))
        assertEquals("Use at least 8 characters", CredentialsValidator.passwordError("1234567"))
    }
}
