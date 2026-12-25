package com.urlaunched.android.appupdate.decision

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsVersionOlderTest {
    @Test
    fun `numbers are compared from left to right and not as text`() {
        assertTrue(isVersionOlder("1.9.0", "1.10.0"))
        assertTrue(isVersionOlder("1.9.9", "2.0.0"))
        assertTrue(isVersionOlder("1.2.3", "1.2.4"))
        assertTrue(isVersionOlder("1.2.20261223001", "1.2.20261224001"))

        assertFalse(isVersionOlder("1.10.0", "1.9.0"))
        assertFalse(isVersionOlder("2.0.0", "1.9.9"))
        assertFalse(isVersionOlder("1.2.3", "1.2.3"))
    }

    @Test
    fun `missing number counts as zero`() {
        assertTrue(isVersionOlder("2.2.9", "2.3"))
        assertTrue(isVersionOlder("2", "2.0.1"))

        assertFalse(isVersionOlder("2.3.0", "2.3"))
        assertFalse(isVersionOlder("2.3.7", "2.3"))
        assertFalse(isVersionOlder("2.3", "2.3.0"))
    }

    @Test
    fun `suffix of a build and spaces around are ignored`() {
        assertTrue(isVersionOlder("1.2.3-staging", " 1.2.4\n"))
        assertTrue(isVersionOlder("1.2.3 (45)", "1.2.4+1"))

        assertFalse(isVersionOlder("1.2.3-debug", "1.2.3"))
    }

    @Test
    fun `nothing is older than a blank or broken version`() {
        listOf(null, "", "  ", "latest", "v9.0", "9.x", "9..1", "9.", ".9", "9,1", "99999999999999999999").forEach {
            assertFalse("$it", isVersionOlder("1.0.0", it))
        }
    }

    @Test
    fun `broken installed version is not older than any`() {
        assertFalse(isVersionOlder("", "9.0"))
        assertFalse(isVersionOlder("dev", "9.0"))
    }
}