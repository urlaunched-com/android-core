package com.urlaunched.android.common.socket.socketmanager

import androidx.compose.runtime.Composable
import java.time.Instant

sealed class DataType {
    /** Differs for every element and stays the same after an update, a key for a lazy list. */
    abstract val id: String

    data class DateSeparator(val time: Instant, override val id: String) : DataType()
    data class TimeSeparator<T>(val data: T, override val id: String) : DataType()
    data class Data<T>(val data: T, val createdAt: Instant, override val id: String) : DataType()

    fun <T, R> safeType(
        dateSeparator: (DateSeparator) -> R,
        timeSeparator: (TimeSeparator<T>) -> R,
        data: (Data<T>) -> R
    ) = when {
        this::class == Data::class -> data(this as Data<T>)
        this::class == DateSeparator::class -> dateSeparator(this as DateSeparator)
        this::class == TimeSeparator::class -> timeSeparator(this as TimeSeparator<T>)
        else -> throw IllegalStateException("Unknown type of DataType class")
    }

    @Suppress("ComposableNaming")
    @Composable
    fun <T> safeType(
        dateSeparator: @Composable (DateSeparator) -> Unit,
        timeSeparator: @Composable (TimeSeparator<T>) -> Unit,
        data: @Composable (Data<T>) -> Unit
    ) = when {
        this::class == Data::class -> data(this as Data<T>)
        this::class == DateSeparator::class -> dateSeparator(this as DateSeparator)
        this::class == TimeSeparator::class -> timeSeparator(this as TimeSeparator<T>)
        else -> throw IllegalStateException("Unknown type of DataType class")
    }
}