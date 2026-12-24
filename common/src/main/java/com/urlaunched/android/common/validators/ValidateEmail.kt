package com.urlaunched.android.common.validators

// RFC 5321 allows no longer address in a mail command
private const val EMAIL_MAX_LENGTH = 254

// Copy of android.util.Patterns.EMAIL_ADDRESS, which is null in JVM tests
private val emailAddress = Regex(
    "[a-zA-Z0-9+._%\\-]{1,256}" +
        "@" +
        "[a-zA-Z0-9][a-zA-Z0-9\\-]{0,64}" +
        "(\\.[a-zA-Z0-9][a-zA-Z0-9\\-]{0,25})+"
)

/**
 * Checks an email address with the same pattern as `android.util.Patterns.EMAIL_ADDRESS`, but without Android classes.
 *
 * The address is not trimmed: "user@example.com " gives [ValidationResult.ContainsWhitespace].
 *
 * @return the first that applies: [ValidationResult.Blank], [ValidationResult.ContainsWhitespace],
 * [ValidationResult.TooLong], [ValidationResult.WrongFormat], [ValidationResult.Valid]
 */
fun validateEmail(email: String, maxLength: Int = EMAIL_MAX_LENGTH): ValidationResult = when {
    email.isBlank() -> ValidationResult.Blank
    email.any { it.isWhitespace() } -> ValidationResult.ContainsWhitespace
    email.length > maxLength -> ValidationResult.TooLong(maxLength)
    !emailAddress.matches(email) -> ValidationResult.WrongFormat
    else -> ValidationResult.Valid
}