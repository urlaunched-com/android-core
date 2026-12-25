package com.urlaunched.android.common.formatters

import java.text.NumberFormat

object DecimalFormatter {
    const val NO_FRACTION_DIGITS = 0

    private const val DASH = "—"
    private const val THOUSANDS = "k"
    private const val MILLIONS = "M"
    private const val EMPTY_STRING = ""
    private const val ONE_HUNDRED = 100
    private const val ONE_THOUSANDS = 1000
    private const val ONE_MILLION = 1000000
    private const val DEFAULT_FRACTION_DIGITS = 2

    fun Double?.formatNumber(
        minimumFractionDigits: Int = DEFAULT_FRACTION_DIGITS,
        maximumFractionDigits: Int = DEFAULT_FRACTION_DIGITS,
        postfix: String = EMPTY_STRING,
        useGrouping: Boolean = false
    ): String = if (this != null) {
        NumberFormat.getInstance().apply {
            this.maximumFractionDigits = maximumFractionDigits
            this.minimumFractionDigits = minimumFractionDigits
            this.isGroupingUsed = useGrouping
        }.format(this) + postfix
    } else {
        DASH
    }

    fun Int?.formatNumber(): String = if (this != null) NumberFormat.getInstance().format(this) else DASH

    fun Int?.toDollarCent(
        minimumFractionDigits: Int = DEFAULT_FRACTION_DIGITS,
        maximumFractionDigits: Int = DEFAULT_FRACTION_DIGITS,
        useGrouping: Boolean = false
    ): String = (this?.toDouble()?.div(ONE_HUNDRED)).formatNumber(
        minimumFractionDigits,
        maximumFractionDigits,
        useGrouping = useGrouping
    )

    fun Long?.toDollarCent(
        minimumFractionDigits: Int = DEFAULT_FRACTION_DIGITS,
        maximumFractionDigits: Int = DEFAULT_FRACTION_DIGITS,
        useGrouping: Boolean = false
    ): String = (this?.toDouble()?.div(ONE_HUNDRED)).formatNumber(
        minimumFractionDigits,
        maximumFractionDigits,
        useGrouping = useGrouping
    )

    fun Int?.toThousandsOrMillions(): String {
        val (number, postfix) = if (this != null) {
            if (this.toDouble() >= ONE_MILLION) {
                this.toDouble().div(ONE_MILLION) to MILLIONS
            } else {
                this.toDouble().div(ONE_THOUSANDS) to THOUSANDS
            }
        } else {
            null to EMPTY_STRING
        }
        return number.formatNumber(
            minimumFractionDigits = NO_FRACTION_DIGITS,
            maximumFractionDigits = 1,
            postfix = postfix
        )
    }

    // The product is often a bit less than the whole cent (19.99 * 100 = 1998.9999999999998), so it is rounded
    fun Double.dollarsToCent(): Long = Math.round(this * ONE_HUNDRED)

    fun Long.dollarsToCent() = this * 100

    fun Long.centsToDollar() = (this / 100.0)

    /** Fraction to percent: `0.25f` becomes `25`. The opposite of [percentToFraction]. */
    fun Float.fractionToPercent() = (this * 100).toInt()

    /** Percent to fraction: `25` becomes `0.25f`. The opposite of [fractionToPercent]. */
    fun Int.percentToFraction(): Float = this / 100f
}