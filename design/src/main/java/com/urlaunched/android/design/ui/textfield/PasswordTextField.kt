package com.urlaunched.android.design.ui.textfield

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import com.urlaunched.android.design.resources.dimens.Dimens
import com.urlaunched.android.design.ui.textfield.models.TextFieldBackgroundConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldBorderConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldBottomLabelConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldErrorTextConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldInputPlaceholderTextConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldInputTextConfig
import com.urlaunched.android.design.ui.textfield.models.TextFieldTopLabelConfig

/**
 * @param keyboardOptions the keyboard type is [KeyboardType.Password] if it is not set here; autocorrect is always off, so
 * that the keyboard does not learn the password
 */
@Composable
fun PasswordTextField(
    modifier: Modifier = Modifier,
    value: String,
    label: String? = null,
    borderConfig: TextFieldBorderConfig = LocalTextFieldBorderConfig.current,
    inputTextConfig: TextFieldInputTextConfig = LocalTextFieldInputTextConfig.current,
    errorTextConfig: TextFieldErrorTextConfig = LocalTextFieldErrorTextConfig.current,
    inputPlaceholderTextConfig: TextFieldInputPlaceholderTextConfig = LocalTextFieldInputPlaceholderTextConfig.current,
    topLabelConfig: TextFieldTopLabelConfig = LocalTextFieldTopLabelConfig.current,
    bottomLabelConfig: TextFieldBottomLabelConfig = LocalTextFieldBottomLabelConfig.current,
    backgroundConfig: TextFieldBackgroundConfig = LocalTextFieldBackgroundConfig.current,
    selectionHandleColor: Color = LocalSelectionHandleColor.current,
    selectionBackgroundColor: Color = LocalSelectionBackgroundColor.current,
    cursorBrush: Brush = LocalCursorBrush.current,
    placeHolder: String? = null,
    bottomLabel: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    textFieldHeight: Dp? = null,
    readOnly: Boolean = false,
    innerPadding: PaddingValues = PaddingValues(Dimens.spacingNormal),
    leadingIcon: (@Composable () -> Unit)? = null,
    labelIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    onValueChange: (value: String) -> Unit,
    passwordVisibleIcon: @Composable () -> Unit,
    passwordHiddenIcon: @Composable () -> Unit
) {
    var isPasswordVisible by remember { mutableStateOf(false) }

    TextField(
        modifier = modifier,
        value = value,
        label = label,
        placeHolder = placeHolder,
        collapseLabel = false,
        onValueChange = onValueChange,
        singleLine = true,
        trailingIconAlwaysShown = true,
        error = error,
        keyboardOptions = keyboardOptions.copy(
            autoCorrectEnabled = false,
            keyboardType = if (keyboardOptions.keyboardType == KeyboardType.Unspecified) {
                KeyboardType.Password
            } else {
                keyboardOptions.keyboardType
            }
        ),
        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        borderConfig = borderConfig,
        errorTextConfig = errorTextConfig,
        inputTextConfig = inputTextConfig,
        inputPlaceholderTextConfig = inputPlaceholderTextConfig,
        backgroundConfig = backgroundConfig,
        topLabelConfig = topLabelConfig,
        bottomLabel = bottomLabel,
        bottomLabelConfig = bottomLabelConfig,
        textFieldHeight = textFieldHeight,
        readOnly = readOnly,
        innerPadding = innerPadding,
        leadingIcon = leadingIcon,
        selectionHandleColor = selectionHandleColor,
        selectionBackgroundColor = selectionBackgroundColor,
        cursorBrush = cursorBrush,
        labelIcon = labelIcon,
        enabled = enabled,
        keyboardActions = keyboardActions,
        trailingIcon = {
            Box(
                modifier = Modifier.toggleable(
                    value = isPasswordVisible,
                    onValueChange = { value -> isPasswordVisible = value },
                    interactionSource = null,
                    indication = ripple(bounded = false),
                    role = Role.Switch
                )
            ) {
                if (!isPasswordVisible) {
                    passwordHiddenIcon()
                } else {
                    passwordVisibleIcon()
                }
            }
        }
    )
}