package com.urlaunched.android.appupdate.decision

// Numbers with dots and maybe the suffix of a build type or a flavor, like 1.12.0-staging
private val versionName = Regex("([0-9]+(?:\\.[0-9]+)*)(?:[-+ ].*)?")

/** Compares versions by their numbers, a missing number counts as zero. False if one of them is not a version. */
internal fun isVersionOlder(version: String, otherVersion: String?): Boolean {
    val numbers = parseVersion(version) ?: return false
    val otherNumbers = otherVersion?.let(::parseVersion) ?: return false

    for (index in 0 until maxOf(numbers.size, otherNumbers.size)) {
        val number = numbers.getOrElse(index) { 0 }
        val otherNumber = otherNumbers.getOrElse(index) { 0 }
        if (number != otherNumber) return number < otherNumber
    }

    return false
}

private fun parseVersion(version: String): List<Long>? {
    val numbers = versionName.matchEntire(version.trim())?.groupValues?.get(1) ?: return null
    return numbers.split('.').map { it.toLongOrNull() ?: return null }
}