package com.urlaunched.android.common.formatters

import com.urlaunched.android.common.formatters.DecimalFormatter.dollarsToCent
import com.urlaunched.android.common.formatters.DecimalFormatter.formatNumber
import com.urlaunched.android.common.formatters.DecimalFormatter.fractionToPercent
import com.urlaunched.android.common.formatters.DecimalFormatter.percentToFraction
import org.junit.Assert.assertEquals
import org.junit.Test

class DecimalFormatterTest {
    @Test
    fun `every price with two digits becomes its cents`() {
        val wrongPrices = (-MAX_CENTS..MAX_CENTS).filter { cents -> (cents / 100.0).dollarsToCent() != cents }

        assertEquals(emptyList<Long>(), wrongPrices)
    }

    @Test
    fun `price that is not a number becomes zero`() {
        assertEquals(0L, Double.NaN.dollarsToCent())
    }

    @Test
    fun `missing number has the same placeholder for every type`() {
        assertEquals("—", (null as Double?).formatNumber())
        assertEquals("—", (null as Int?).formatNumber())
    }

    @Test
    fun `fraction becomes percent and percent becomes fraction`() {
        assertEquals(25, 0.25f.fractionToPercent())
        assertEquals(0.25f, 25.percentToFraction())
    }

    private companion object {
        const val MAX_CENTS = 1_000_000L
    }
}