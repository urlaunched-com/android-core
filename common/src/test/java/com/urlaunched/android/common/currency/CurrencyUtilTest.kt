package com.urlaunched.android.common.currency

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyUtilTest {
    @Test
    fun `known currency has a symbol`() {
        assertEquals("$", CurrencyUtil.getSymbolForIsoCode("USD"))
        assertEquals("€", CurrencyUtil.getSymbolForIsoCode("EUR"))
    }

    @Test
    fun `unknown currency is shown as its code`() {
        assertEquals("XXX", CurrencyUtil.getSymbolForIsoCode("XXX"))
    }
}