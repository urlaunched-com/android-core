package com.urlaunched.android.common.validators

/**
 * What [validateEmail] and [validatePassword] found. The text of the message is up to the app. A `when` needs an `else`,
 * there can be more cases later.
 */
sealed interface ValidationResult {
    data object Valid : ValidationResult

    data object Blank : ValidationResult

    data class TooShort(val minLength: Int) : ValidationResult

    data class TooLong(val maxLength: Int) : ValidationResult

    data object ContainsWhitespace : ValidationResult

    data object WrongFormat : ValidationResult
}