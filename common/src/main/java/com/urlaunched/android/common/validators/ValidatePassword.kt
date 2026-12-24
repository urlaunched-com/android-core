package com.urlaunched.android.common.validators

/**
 * Checks the length of a password and, unless [allowWhitespace] is set, that it has no whitespace.
 *
 * ```
 * val error = when (val result = validatePassword(password, minLength = 8, maxLength = 64)) {
 *     is ValidationResult.TooShort -> resources.getString(R.string.password_too_short, result.minLength)
 *     ...
 * }
 * ```
 *
 * @return the first that applies: [ValidationResult.Blank], [ValidationResult.TooShort], [ValidationResult.TooLong],
 * [ValidationResult.ContainsWhitespace], [ValidationResult.Valid]
 */
fun validatePassword(
    password: String,
    minLength: Int,
    maxLength: Int,
    allowWhitespace: Boolean = false
): ValidationResult = when {
    password.isBlank() -> ValidationResult.Blank
    password.length < minLength -> ValidationResult.TooShort(minLength)
    password.length > maxLength -> ValidationResult.TooLong(maxLength)
    !allowWhitespace && password.any { it.isWhitespace() } -> ValidationResult.ContainsWhitespace
    else -> ValidationResult.Valid
}