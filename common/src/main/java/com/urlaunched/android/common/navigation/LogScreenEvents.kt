package com.urlaunched.android.common.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.perf.FirebasePerformance
import com.urlaunched.android.common.lifecycle.HandleLifecycleEvents

@Composable
internal fun LogScreenEvents(route: String) {
    val routeName = route.split("/").first()
    val activity = LocalContext.current.findActivity()

    HandleLifecycleEvents(
        lifecycleOwner = LocalLifecycleOwner.current,
        onStart = {
            Firebase.crashlytics.log(ON_START.format(route))
        },
        onStop = {
            Firebase.crashlytics.log(ON_STOP.format(route))
        }
    )

    DisposableEffect(route) {
        val trace = FirebasePerformance.getInstance().newTrace(routeName).apply { start() }
        val screenFrames = activity?.let { ScreenFrames(it).apply { start() } }

        onDispose {
            screenFrames?.stop()?.let { frames ->
                trace.putMetric(FROZEN_FRAMES_TAG, frames.frozen)
                trace.putMetric(SLOW_FRAMES_TAG, frames.slow)
                trace.putMetric(TOTAL_FRAMES_TAG, frames.total)
            }

            trace.stop()
        }
    }
}

// The context of the composition may be a wrapper, for example one with another locale
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

const val FROZEN_FRAMES_TAG = "frozen_frames"
const val SLOW_FRAMES_TAG = "slow_frames"
const val TOTAL_FRAMES_TAG = "total_frames"
const val ON_START = "Screen %s Started"
const val ON_STOP = "Screen %s Stopped"