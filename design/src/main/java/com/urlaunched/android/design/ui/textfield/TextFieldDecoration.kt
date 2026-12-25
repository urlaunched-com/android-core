package com.urlaunched.android.design.ui.textfield

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.urlaunched.android.design.resources.dimens.Dimens
import com.urlaunched.android.design.ui.textfield.constants.TextFieldConstants
import com.urlaunched.android.design.ui.textfield.models.TextFieldBackgroundConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldBorderConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldBottomLabelConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldCounterConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldErrorTextConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldInputPlaceholderTextConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldInputTextConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldTopLabelConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldsSpacerConfig

/** Everything around the input of a [TextField]: label, border, icons, placeholder, error or helper text, counter. */
@Composable
internal fun TextFieldDecoration(
    innerFieldModifier: Modifier,
    text: CharSequence,
    isFocused: Boolean,
    label: String?,
    borderConfig: TextFieldBorderConfig,
    inputTextAlignment: Alignment.Vertical,
    inputTextConfig: TextFieldInputTextConfig,
    errorTextConfig: TextFieldErrorTextConfig,
    inputPlaceholderTextConfig: TextFieldInputPlaceholderTextConfig,
    topLabelConfig: TextFieldTopLabelConfig,
    bottomLabelConfig: TextFieldBottomLabelConfig,
    counterConfig: TextFieldCounterConfig,
    backgroundConfig: TextFieldBackgroundConfig,
    textFieldsSpacerConfig: TextFieldsSpacerConfig,
    placeHolder: String?,
    bottomLabel: String?,
    error: String?,
    minLines: Int,
    maxLines: Int,
    collapseLabel: Boolean,
    textFieldHeight: Dp?,
    innerPadding: PaddingValues,
    trailingIcon: (@Composable () -> Unit)?,
    leadingIcon: (@Composable () -> Unit)?,
    labelIcon: (@Composable () -> Unit)?,
    trailingIconAlwaysShown: Boolean,
    maxSymbols: Int?,
    counterFormat: String?,
    bottomEndIcon: (@Composable () -> Unit)?,
    innerTextField: @Composable () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            error != null && borderConfig.errorColor != null -> borderConfig.errorColor
            isFocused -> borderConfig.focusedColor
            else -> borderConfig.unfocusedColor
        },
        label = TextFieldConstants.BORDER_COLOR_ANIMATION_LABEL
    )
    val borderWidth = if (borderConfig.focusedWidth != null) {
        animateDpAsState(
            targetValue = if (isFocused) borderConfig.focusedWidth else borderConfig.width,
            label = TextFieldConstants.BORDER_WIDTH_ANIMATION_LABEL
        ).value
    } else {
        borderConfig.width
    }
    val animatedBackgroundColor by animateColorAsState(
        targetValue = when {
            error != null -> backgroundConfig.focusedColor
            isFocused -> backgroundConfig.focusedColor
            else -> backgroundConfig.unfocusedColor
        },
        label = TextFieldConstants.BACKGROUND_COLOR_ANIMATION_LABEL
    )
    val animatedLabelColor by animateColorAsState(
        targetValue = when {
            error != null && topLabelConfig.errorColor != null -> topLabelConfig.errorColor
            isFocused -> topLabelConfig.focusedColor
            else -> topLabelConfig.unfocusedColor
        },
        label = TextFieldConstants.LABEL_TEXT_COLOR_ANIMATION_LABEL
    )
    val animatedErrorTextColor by animateColorAsState(
        targetValue = when {
            isFocused -> errorTextConfig.focusedColor
            else -> errorTextConfig.unfocusedColor
        },
        label = TextFieldConstants.ERROR_TEXT_COLOR_ANIMATION_LABEL
    )
    val animatedBottomLabelTextColor by animateColorAsState(
        targetValue = when {
            isFocused -> bottomLabelConfig.focusedColor
            else -> bottomLabelConfig.unfocusedColor
        },
        label = TextFieldConstants.BOTTOM_LABEL_TEXT_COLOR_ANIMATION_LABEL
    )
    val animatedCounterTextColor by animateColorAsState(
        targetValue = when {
            isFocused -> counterConfig.focusedColor
            else -> counterConfig.unfocusedColor
        },
        label = TextFieldConstants.COUNTER_TEXT_COLOR_ANIMATION_LABEL
    )

    Column {
        AnimatedVisibility(
            visible = (text.isNotEmpty() || !collapseLabel) && !label.isNullOrEmpty(),
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(textFieldsSpacerConfig.labelIconSpacer)
                ) {
                    Text(
                        text = label.orEmpty(),
                        style = topLabelConfig.textStyle,
                        color = animatedLabelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    labelIcon?.invoke()
                }

                Spacer(modifier = Modifier.height(textFieldsSpacerConfig.labelSpacer))
            }
        }

        Box(
            modifier = Modifier
                .run {
                    if (textFieldHeight != null) {
                        height(textFieldHeight)
                    } else {
                        this
                    }
                }
                .then(innerFieldModifier)
                .background(
                    color = animatedBackgroundColor,
                    shape = backgroundConfig.shape
                )
                .border(
                    width = borderWidth,
                    brush = SolidColor(borderColor),
                    shape = borderConfig.shape
                ),
            // The row has to know a fixed height of the field to apply inputTextAlignment to it
            propagateMinConstraints = true
        ) {
            Row(
                modifier = Modifier
                    .padding(
                        start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                        end = innerPadding.calculateEndPadding(LocalLayoutDirection.current)
                    )
                    .fillMaxWidth(),
                verticalAlignment = inputTextAlignment
            ) {
                if (leadingIcon != null) {
                    leadingIcon.invoke()

                    Spacer(modifier = Modifier.width(textFieldsSpacerConfig.leadingIconSpacer))
                }

                Box(
                    modifier = Modifier
                        .padding(
                            top = innerPadding.calculateTopPadding(),
                            bottom = innerPadding.calculateBottomPadding()
                        )
                        .weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    // Need to prevent text field height from bouncing,
                    // it should occupy the required height before the first symbol is entered.
                    // https://issuetracker.google.com/issues/236615813
                    Text("", style = inputTextConfig.textStyle)

                    innerTextField()

                    if (text.isEmpty()) {
                        Text(
                            text = placeHolder ?: label.orEmpty(),
                            style = inputPlaceholderTextConfig.textStyle,
                            color = inputPlaceholderTextConfig.color,
                            minLines = minLines,
                            maxLines = maxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if ((text.isNotEmpty() || trailingIconAlwaysShown) && trailingIcon != null) {
                    Spacer(modifier = Modifier.width(textFieldsSpacerConfig.trailingIconSpacer))

                    trailingIcon.invoke()
                }
            }

            if (bottomEndIcon != null) {
                Box(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    bottomEndIcon()
                }
            }
        }

        AnimatedVisibility(
            visible = !error.isNullOrEmpty() || bottomLabel != null || maxSymbols != null,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = textFieldsSpacerConfig.errorSpacer),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    modifier = Modifier.weight(weight = 1f, fill = false),
                    text = error ?: bottomLabel.orEmpty(),
                    style = if (error != null || bottomLabel.isNullOrEmpty()) errorTextConfig.textStyle else bottomLabelConfig.textStyle,
                    color = if (error != null || bottomLabel.isNullOrEmpty()) animatedErrorTextColor else animatedBottomLabelTextColor
                )

                maxSymbols?.let {
                    Text(
                        modifier = Modifier.padding(start = Dimens.spacingSmall),
                        text = counterFormat ?: "${text.length}/$maxSymbols",
                        style = counterConfig.textStyle,
                        color = if (error != null) animatedErrorTextColor else animatedCounterTextColor
                    )
                }
            }
        }
    }
}