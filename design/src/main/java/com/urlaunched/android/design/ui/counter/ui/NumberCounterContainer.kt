package com.urlaunched.android.design.ui.counter.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.urlaunched.android.design.resources.dimens.Dimens
import com.urlaunched.android.design.ui.counter.models.CounterProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
fun NumberCounterContainer(
    modifier: Modifier = Modifier,
    counterModifier: Modifier = Modifier,
    counterErrorModifier: Modifier = Modifier,
    count: Int,
    step: Int = 1,
    onHoldStep: Int? = null,
    minCount: Int = 1,
    maxCount: Int = Int.MAX_VALUE,
    onValueChange: (step: Int) -> Unit,
    error: String? = null,
    enabled: Boolean = true,
    counterProperties: CounterProperties = CounterProperties(),
    labelContainer: (@Composable () -> Unit)? = null,
    bottomLabelContainer: (@Composable () -> Unit)? = null,
    reduceIcon: @Composable () -> Unit,
    increaseIcon: @Composable () -> Unit,
    counterContainerSize: Dp = Dimens.spacingExtraLarge,
    counterValueContainer: @Composable (value: String) -> Unit,
    errorContainer: (@Composable () -> Unit)? = null
) {
    var isIncreaseButtonHold by remember { mutableStateOf(false) }
    var isReduceButtonHold by remember { mutableStateOf(false) }
    val reduceButtonInteractionSource = remember { MutableInteractionSource() }
    val increaseButtonInteractionSource = remember { MutableInteractionSource() }

    val currentCount by rememberUpdatedState(count)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    onHoldStep?.let { holdStep ->
        LaunchedEffect(isIncreaseButtonHold, count < maxCount) {
            while (isIncreaseButtonHold && currentCount < maxCount) {
                currentOnValueChange(limitStep(step = holdStep, countToLimit = maxCount.toLong() - currentCount))
                delay(counterProperties.incrementStepDelay)
            }
        }

        LaunchedEffect(isReduceButtonHold, count > minCount) {
            while (isReduceButtonHold && currentCount > minCount) {
                currentOnValueChange(-limitStep(step = holdStep, countToLimit = currentCount.toLong() - minCount))
                delay(counterProperties.incrementStepDelay)
            }
        }
    }

    BaseCounter(
        modifier = modifier,
        counterModifier = counterModifier,
        counterErrorModifier = counterErrorModifier,
        increaseButtonEnabled = count < maxCount,
        reduceButtonEnabled = count > minCount,
        value = count.toString(),
        reduceButtonInteractionSource = reduceButtonInteractionSource,
        increaseButtonInteractionSource = increaseButtonInteractionSource,
        error = error,
        containerEnabled = enabled,
        bottomLabelContainer = bottomLabelContainer,
        labelContainer = labelContainer,
        counterValueContainer = counterValueContainer,
        counterContainerSize = counterContainerSize,
        reduceIcon = reduceIcon,
        increaseIcon = increaseIcon,
        errorContainer = errorContainer
    )

    if (enabled) {
        LaunchedEffect(reduceButtonInteractionSource) {
            reduceButtonInteractionSource.interactions.collectLatest { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        if (currentCount > minCount) {
                            currentOnValueChange(
                                -limitStep(step = step, countToLimit = currentCount.toLong() - minCount)
                            )
                        }

                        delay(counterProperties.longPressDelay)
                        isReduceButtonHold = true
                    }

                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        isReduceButtonHold = false
                    }
                }
            }
        }

        LaunchedEffect(increaseButtonInteractionSource) {
            increaseButtonInteractionSource.interactions.collectLatest { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        if (currentCount < maxCount) {
                            currentOnValueChange(
                                limitStep(step = step, countToLimit = maxCount.toLong() - currentCount)
                            )
                        }

                        delay(counterProperties.longPressDelay)

                        isIncreaseButtonHold = true
                    }

                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        isIncreaseButtonHold = false
                    }
                }
            }
        }
    } else {
        LaunchedEffect(Unit) {
            isIncreaseButtonHold = false
            isReduceButtonHold = false
        }
    }
}

/** The last step before a limit is only as big as the rest; [countToLimit] is a Long as the limits may be far apart. */
private fun limitStep(step: Int, countToLimit: Long): Int = minOf(step.toLong(), countToLimit).toInt()