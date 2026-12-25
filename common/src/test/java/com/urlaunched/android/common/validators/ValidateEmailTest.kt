package com.urlaunched.android.common.validators

import org.junit.Assert.assertEquals
import org.junit.Test

class ValidateEmailTest {
    @Test
    fun `usual addresses are valid`() {
        listOf(
            "user@example.com",
            "USER@EXAMPLE.COM",
            "first.last+tag_1%x-y@sub.example.co.uk",
            "1@2.3",
            ".user.@example.com",
            "user@example-shop.com",
            "o'brien@example.com",
            "user@${"a".repeat(63)}.com",
            "user@mail.friedrich-alexander-universitaet.de",
            "user@example.${"a".repeat(63)}"
        ).forEach { email ->
            assertEquals(email, ValidationResult.Valid, validateEmail(email))
        }
    }

    @Test
    fun `addresses that can not exist have a wrong format`() {
        listOf(
            "user",
            "user@",
            "user@example",
            "user@example.",
            "user@.com",
            "user@-example.com",
            "user@example..com",
            "@example.com",
            "user@@example.com",
            "user@name@example.com",
            "user@example.com,other@example.com",
            "user@exam_ple.com",
            "user@${"a".repeat(64)}.com",
            "user@example.${"a".repeat(64)}",
            "користувач@example.com",
            "user@приклад.укр"
        ).forEach { email ->
            assertEquals(email, ValidationResult.WrongFormat, validateEmail(email))
        }
    }

    @Test
    fun `blank address is told apart from a wrong one`() {
        assertEquals(ValidationResult.Blank, validateEmail(""))
        assertEquals(ValidationResult.Blank, validateEmail("  \n"))
    }

    @Test
    fun `whitespace inside or around the address is reported`() {
        listOf("user@example.com ", " user@example.com", "us er@example.com", "user@example.com\n").forEach { email ->
            assertEquals(email, ValidationResult.ContainsWhitespace, validateEmail(email))
        }
    }

    @Test
    fun `address may have the maximal length and not more`() {
        val email = "user@example.com"

        assertEquals(ValidationResult.Valid, validateEmail(email, maxLength = email.length))
        assertEquals(
            ValidationResult.TooLong(maxLength = email.length - 1),
            validateEmail(email, maxLength = email.length - 1)
        )
    }

    @Test
    fun `address longer than a mail server takes is too long by default`() {
        val domain = "@example.com"

        assertEquals(ValidationResult.Valid, validateEmail("a".repeat(254 - domain.length) + domain))
        assertEquals(ValidationResult.TooLong(maxLength = 254), validateEmail("a".repeat(255 - domain.length) + domain))
    }
}