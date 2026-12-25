package com.urlaunched.android.common.formatters

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.format.FormatStyle
import java.util.Locale

class DateTimeFormatterTest {
    private val value = LocalDateTime.of(2026, 12, 25, 18, 30)

    @Test
    fun `only the date is shown in a style`() {
        assertEquals("Dec 25, 2026", DateTimeFormatter.formatLocalDateTimeAsDate(value, locale = Locale.US))
        assertEquals("12/25/26", DateTimeFormatter.formatLocalDateTimeAsDate(value, FormatStyle.SHORT, Locale.US))
    }

    @Test
    fun `date and time are shown with a pattern`() {
        assertEquals("25.12 18:30", DateTimeFormatter.formatLocalDateTime(value, "dd.MM HH:mm", Locale.US))
    }
}