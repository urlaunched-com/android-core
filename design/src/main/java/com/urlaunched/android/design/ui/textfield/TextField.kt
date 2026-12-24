package com.urlaunched.android.design.ui.textfield

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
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

/**
 * @param bottomEndIcon lies over the field in its bottom end corner, for example to resize a field with several lines
 */
@Composable
fun TextField(
    modifier: Modifier = Modifier,
    innerFieldModifier: Modifier = Modifier,
    value: String,
    label: String? = null,
    borderConfig: TextFieldBorderConfig = LocalTextFieldBorderConfig.current,
    inputTextAlignment: Alignment.Vertical = Alignment.CenterVertically,
    inputTextConfig: TextFieldInputTextConfig = LocalTextFieldInputTextConfig.current,
    errorTextConfig: TextFieldErrorTextConfig = LocalTextFieldErrorTextConfig.current,
    inputPlaceholderTextConfig: TextFieldInputPlaceholderTextConfig = LocalTextFieldInputPlaceholderTextConfig.current,
    topLabelConfig: TextFieldTopLabelConfig = LocalTextFieldTopLabelConfig.current,
    bottomLabelConfig: TextFieldBottomLabelConfig = LocalTextFieldBottomLabelConfig.current,
    counterConfig: TextFieldCounterConfig = LocalTextFieldCounterConfig.current,
    backgroundConfig: TextFieldBackgroundConfig = LocalTextFieldBackgroundConfig.current,
    textFieldsSpacerConfig: TextFieldsSpacerConfig = LocalTextFieldsSpacerConfig.current,
    selectionHandleColor: Color = LocalSelectionHandleColor.current,
    selectionBackgroundColor: Color = LocalSelectionBackgroundColor.current,
    cursorBrush: Brush = LocalCursorBrush.current,
    placeHolder: String? = null,
    bottomLabel: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    collapseLabel: Boolean = true,
    textFieldHeight: Dp? = null,
    readOnly: Boolean = false,
    innerPadding: PaddingValues = PaddingValues(Dimens.spacingNormal),
    trailingIcon: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    labelIcon: (@Composable () -> Unit)? = null,
    trailingIconAlwaysShown: Boolean = false,
    maxSymbols: Int? = null,
    counterFormat: String? = null,
    bottomEndIcon: (@Composable () -> Unit)? = null,
    onValueChange: (value: String) -> Unit
) {
    // This is a copy from the androidx.compose.foundation.text.BasicTextField String overload
    // Holds the latest internal TextFieldValue state. We need to keep it to have the correct value
    // of the composition.
    var textFieldValueState by remember { mutableStateOf(TextFieldValue(text = value)) }
    // Holds the latest TextFieldValue that BasicTextField was recomposed with. We couldn't simply
    // pass `TextFieldValue(text = value)` to the CoreTextField because we need to preserve the
    // composition.
    val textFieldValue = textFieldValueState.copy(text = value)

    SideEffect {
        if (
            textFieldValue.selection != textFieldValueState.selection ||
            textFieldValue.composition != textFieldValueState.composition
        ) {
            textFieldValueState = textFieldValue
        }
    }
    // Last String value that either text field was recomposed with or updated in the onValueChange
    // callback. We keep track of it to prevent calling onValueChange(String) for same String when
    // CoreTextField's onValueChange is called multiple times without recomposition in between.
    var lastTextValue by remember(value) { mutableStateOf(value) }

    TextField(
        modifier = modifier,
        innerFieldModifier = innerFieldModifier,
        value = textFieldValue,
        label = label,
        borderConfig = borderConfig,
        inputTextAlignment = inputTextAlignment,
        inputTextConfig = inputTextConfig,
        errorTextConfig = errorTextConfig,
        inputPlaceholderTextConfig = inputPlaceholderTextConfig,
        topLabelConfig = topLabelConfig,
        bottomLabelConfig = bottomLabelConfig,
        counterConfig = counterConfig,
        backgroundConfig = backgroundConfig,
        textFieldsSpacerConfig = textFieldsSpacerConfig,
        selectionHandleColor = selectionHandleColor,
        selectionBackgroundColor = selectionBackgroundColor,
        cursorBrush = cursorBrush,
        placeHolder = placeHolder,
        bottomLabel = bottomLabel,
        error = error,
        enabled = enabled,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        visualTransformation = visualTransformation,
        collapseLabel = collapseLabel,
        textFieldHeight = textFieldHeight,
        readOnly = readOnly,
        innerPadding = innerPadding,
        trailingIcon = trailingIcon,
        leadingIcon = leadingIcon,
        labelIcon = labelIcon,
        trailingIconAlwaysShown = trailingIconAlwaysShown,
        maxSymbols = maxSymbols,
        counterFormat = counterFormat,
        bottomEndIcon = bottomEndIcon,
        onValueChange = { newTextFieldValueState ->
            textFieldValueState = newTextFieldValueState

            val stringChangedSinceLastInvocation = lastTextValue != newTextFieldValueState.text
            lastTextValue = newTextFieldValueState.text

            if (stringChangedSinceLastInvocation) {
                onValueChange(newTextFieldValueState.text)
            }
        }
    )
}

/**
 * @param bottomEndIcon lies over the field in its bottom end corner, for example to resize a field with several lines
 */
@Composable
fun TextField(
    modifier: Modifier = Modifier,
    innerFieldModifier: Modifier = Modifier,
    value: TextFieldValue,
    label: String? = null,
    borderConfig: TextFieldBorderConfig = LocalTextFieldBorderConfig.current,
    inputTextAlignment: Alignment.Vertical = Alignment.CenterVertically,
    inputTextConfig: TextFieldInputTextConfig = LocalTextFieldInputTextConfig.current,
    errorTextConfig: TextFieldErrorTextConfig = LocalTextFieldErrorTextConfig.current,
    inputPlaceholderTextConfig: TextFieldInputPlaceholderTextConfig = LocalTextFieldInputPlaceholderTextConfig.current,
    topLabelConfig: TextFieldTopLabelConfig = LocalTextFieldTopLabelConfig.current,
    bottomLabelConfig: TextFieldBottomLabelConfig = LocalTextFieldBottomLabelConfig.current,
    counterConfig: TextFieldCounterConfig = LocalTextFieldCounterConfig.current,
    backgroundConfig: TextFieldBackgroundConfig = LocalTextFieldBackgroundConfig.current,
    textFieldsSpacerConfig: TextFieldsSpacerConfig = LocalTextFieldsSpacerConfig.current,
    selectionHandleColor: Color = LocalSelectionHandleColor.current,
    selectionBackgroundColor: Color = LocalSelectionBackgroundColor.current,
    cursorBrush: Brush = LocalCursorBrush.current,
    placeHolder: String? = null,
    bottomLabel: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    collapseLabel: Boolean = true,
    textFieldHeight: Dp? = null,
    readOnly: Boolean = false,
    innerPadding: PaddingValues = PaddingValues(Dimens.spacingNormal),
    trailingIcon: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    labelIcon: (@Composable () -> Unit)? = null,
    trailingIconAlwaysShown: Boolean = false,
    maxSymbols: Int? = null,
    counterFormat: String? = null,
    bottomEndIcon: (@Composable () -> Unit)? = null,
    onValueChange: (value: TextFieldValue) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val textColor by animateInputTextColor(
        inputTextConfig = inputTextConfig,
        isFocused = isFocused,
        isError = error != null
    )

    CompositionLocalProvider(
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = selectionHandleColor,
            backgroundColor = selectionBackgroundColor
        )
    ) {
        BasicTextField(
            modifier = modifier.onFocusEvent { event ->
                isFocused = event.isFocused
            },
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            readOnly = readOnly,
            cursorBrush = cursorBrush,
            textStyle = inputTextConfig.textStyle.copy(color = textColor),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            visualTransformation = visualTransformation,
            decorationBox = { innerTextField ->
                TextFieldDecoration(
                    innerFieldModifier = innerFieldModifier,
                    text = value.text,
                    isFocused = isFocused,
                    label = label,
                    borderConfig = borderConfig,
                    inputTextAlignment = inputTextAlignment,
                    inputTextConfig = inputTextConfig,
                    errorTextConfig = errorTextConfig,
                    inputPlaceholderTextConfig = inputPlaceholderTextConfig,
                    topLabelConfig = topLabelConfig,
                    bottomLabelConfig = bottomLabelConfig,
                    counterConfig = counterConfig,
                    backgroundConfig = backgroundConfig,
                    textFieldsSpacerConfig = textFieldsSpacerConfig,
                    placeHolder = placeHolder,
                    bottomLabel = bottomLabel,
                    error = error,
                    minLines = minLines,
                    maxLines = maxLines,
                    collapseLabel = collapseLabel,
                    textFieldHeight = textFieldHeight,
                    innerPadding = innerPadding,
                    trailingIcon = trailingIcon,
                    leadingIcon = leadingIcon,
                    labelIcon = labelIcon,
                    trailingIconAlwaysShown = trailingIconAlwaysShown,
                    maxSymbols = maxSymbols,
                    counterFormat = counterFormat,
                    bottomEndIcon = bottomEndIcon,
                    innerTextField = innerTextField
                )
            }
        )
    }
}

/**
 * The field with a [TextFieldState]: the state keeps the text and the cursor, so the text does not go through the caller
 * on each change. Use [inputTransformation] to filter or to limit the input, [maxSymbols] only shows the counter.
 *
 * @param bottomEndIcon lies over the field in its bottom end corner, for example to resize a field with several lines
 */
@Composable
fun TextField(
    modifier: Modifier = Modifier,
    innerFieldModifier: Modifier = Modifier,
    state: TextFieldState,
    label: String? = null,
    borderConfig: TextFieldBorderConfig = LocalTextFieldBorderConfig.current,
    inputTextAlignment: Alignment.Vertical = Alignment.CenterVertically,
    inputTextConfig: TextFieldInputTextConfig = LocalTextFieldInputTextConfig.current,
    errorTextConfig: TextFieldErrorTextConfig = LocalTextFieldErrorTextConfig.current,
    inputPlaceholderTextConfig: TextFieldInputPlaceholderTextConfig = LocalTextFieldInputPlaceholderTextConfig.current,
    topLabelConfig: TextFieldTopLabelConfig = LocalTextFieldTopLabelConfig.current,
    bottomLabelConfig: TextFieldBottomLabelConfig = LocalTextFieldBottomLabelConfig.current,
    counterConfig: TextFieldCounterConfig = LocalTextFieldCounterConfig.current,
    backgroundConfig: TextFieldBackgroundConfig = LocalTextFieldBackgroundConfig.current,
    textFieldsSpacerConfig: TextFieldsSpacerConfig = LocalTextFieldsSpacerConfig.current,
    selectionHandleColor: Color = LocalSelectionHandleColor.current,
    selectionBackgroundColor: Color = LocalSelectionBackgroundColor.current,
    cursorBrush: Brush = LocalCursorBrush.current,
    placeHolder: String? = null,
    bottomLabel: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    collapseLabel: Boolean = true,
    textFieldHeight: Dp? = null,
    innerPadding: PaddingValues = PaddingValues(Dimens.spacingNormal),
    trailingIcon: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    labelIcon: (@Composable () -> Unit)? = null,
    trailingIconAlwaysShown: Boolean = false,
    maxSymbols: Int? = null,
    counterFormat: String? = null,
    bottomEndIcon: (@Composable () -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    onTextLayout: (Density.(getResult: () -> TextLayoutResult?) -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val textColor by animateInputTextColor(
        inputTextConfig = inputTextConfig,
        isFocused = isFocused,
        isError = error != null
    )

    CompositionLocalProvider(
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = selectionHandleColor,
            backgroundColor = selectionBackgroundColor
        )
    ) {
        BasicTextField(
            modifier = modifier.onFocusEvent { event ->
                isFocused = event.isFocused
            },
            state = state,
            enabled = enabled,
            readOnly = readOnly,
            inputTransformation = inputTransformation,
            textStyle = inputTextConfig.textStyle.copy(color = textColor),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            onTextLayout = onTextLayout,
            interactionSource = interactionSource,
            cursorBrush = cursorBrush,
            outputTransformation = outputTransformation,
            scrollState = scrollState,
            decorator = { innerTextField ->
                val multiLine = lineLimits as? TextFieldLineLimits.MultiLine

                TextFieldDecoration(
                    innerFieldModifier = innerFieldModifier,
                    text = state.text,
                    isFocused = isFocused,
                    label = label,
                    borderConfig = borderConfig,
                    inputTextAlignment = inputTextAlignment,
                    inputTextConfig = inputTextConfig,
                    errorTextConfig = errorTextConfig,
                    inputPlaceholderTextConfig = inputPlaceholderTextConfig,
                    topLabelConfig = topLabelConfig,
                    bottomLabelConfig = bottomLabelConfig,
                    counterConfig = counterConfig,
                    backgroundConfig = backgroundConfig,
                    textFieldsSpacerConfig = textFieldsSpacerConfig,
                    placeHolder = placeHolder,
                    bottomLabel = bottomLabel,
                    error = error,
                    minLines = multiLine?.minHeightInLines ?: 1,
                    maxLines = multiLine?.maxHeightInLines ?: 1,
                    collapseLabel = collapseLabel,
                    textFieldHeight = textFieldHeight,
                    innerPadding = innerPadding,
                    trailingIcon = trailingIcon,
                    leadingIcon = leadingIcon,
                    labelIcon = labelIcon,
                    trailingIconAlwaysShown = trailingIconAlwaysShown,
                    maxSymbols = maxSymbols,
                    counterFormat = counterFormat,
                    bottomEndIcon = bottomEndIcon,
                    innerTextField = innerTextField
                )
            }
        )
    }
}

@Composable
private fun animateInputTextColor(
    inputTextConfig: TextFieldInputTextConfig,
    isFocused: Boolean,
    isError: Boolean
): State<Color> = animateColorAsState(
    targetValue = when {
        isError && inputTextConfig.errorColor != null -> inputTextConfig.errorColor
        isFocused -> inputTextConfig.focusedColor
        else -> inputTextConfig.unfocusedColor
    },
    label = TextFieldConstants.TEXT_COLOR_ANIMATION_LABEL
)

@Preview(showBackground = true)
@Composable
private fun TextFieldPreview() {
    val text = remember { mutableStateOf("") }
    TextField(
        modifier = Modifier.padding(Dimens.spacingNormal),
        value = text.value,
        label = "Label",
        bottomLabel = "Label",
        onValueChange = { text.value = it }
    )
}

@Preview(showBackground = true)
@Composable
private fun TextFieldDisabledPreview() {
    val text = remember { mutableStateOf("") }
    TextField(
        modifier = Modifier.padding(Dimens.spacingNormal),
        value = text.value,
        label = "Label",
        enabled = false,
        onValueChange = { text.value = it }
    )
}