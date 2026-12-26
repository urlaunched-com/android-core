package com.urlaunched.android.common.navigation

import android.app.Activity
import android.os.Build
import android.util.SparseIntArray
import androidx.core.app.FrameMetricsAggregator

/** Counts the frames of a screen with the limits of Firebase Performance. */
internal class ScreenFrames(private val activity: Activity) {
    private val aggregator = FrameMetricsAggregator()

    fun start() = aggregator.add(activity)

    fun stop(): FrameCounts? {
        val durations = try {
            aggregator.remove(activity)
        } catch (_: IllegalArgumentException) {
            // Android throws it when the window was not hardware accelerated
            null
        } catch (exception: NullPointerException) {
            // The same case up to Android 9
            if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) throw exception
            null
        }

        return durations?.getOrNull(FrameMetricsAggregator.TOTAL_INDEX)?.toFrameCounts()
    }
}

internal data class FrameCounts(val total: Long, val slow: Long, val frozen: Long)

// The key is a duration in milliseconds, the value is the number of frames that took it
internal fun SparseIntArray.toFrameCounts(): FrameCounts {
    val frames = List(size()) { index -> keyAt(index) to valueAt(index).toLong() }

    return FrameCounts(
        total = frames.sumOf { (_, count) -> count },
        slow = frames.sumOf { (duration, count) -> if (duration > SLOW_FRAME_MS) count else 0 },
        frozen = frames.sumOf { (duration, count) -> if (duration > FROZEN_FRAME_MS) count else 0 }
    )
}

private const val SLOW_FRAME_MS = 16
private const val FROZEN_FRAME_MS = 700