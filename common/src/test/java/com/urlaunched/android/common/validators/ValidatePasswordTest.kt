package com.urlaunched.android.common.validators

import org.junit.Assert.assertEquals
import org.junit.Test

class ValidatePasswordTest {
    @Test
    fun `password within the limits is valid`() {
        listOf("123456", "p@sswörd", "1234567890").forEach { password ->
            assertEquals(password, ValidationResult.Valid, validate(password))
        }
    }

    @Test
    fun `blank password is told apart from a short one`() {
        assertEquals(ValidationResult.Blank, validate(""))
        assertEquals(ValidationResult.Blank, validate("        "))
        assertEquals(ValidationResult.TooShort(minLength = 6), validate("12345"))
    }

    @Test
    fun `password over the limit is too long`() {
        assertEquals(ValidationResult.TooLong(maxLength = 10), validate("12345678901"))
    }

    @Test
    fun `whitespace is refused unless it is allowed`() {
        listOf("1234 567", " 1234567", "1234567\t").forEach { password ->
            assertEquals(password, ValidationResult.ContainsWhitespace, validate(password))
            assertEquals(password, ValidationResult.Valid, validate(password, allowWhitespace = true))
        }
    }

    private fun validate(password: String, allowWhitespace: Boolean = false) = validatePassword(
        password = password,
        minLength = 6,
        maxLength = 10,
        allowWhitespace = allowWhitespace
    )
}