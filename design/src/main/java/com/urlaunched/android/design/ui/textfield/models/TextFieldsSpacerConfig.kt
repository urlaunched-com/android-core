package com.urlaunched.android.design.ui.textfield.models

import androidx.compose.ui.unit.Dp
import com.urlaunched.android.design.resources.dimens.Dimens

/** @param errorSpacer the space above the error, the helper text and the counter, only while one of them is shown. */
data class TextFieldsSpacerConfig(
    val labelSpacer: Dp = Dimens.spacingSmallSpecial,
    val labelIconSpacer: Dp = Dimens.spacingSmall,
    val leadingIconSpacer: Dp = Dimens.spacingSmall,
    val trailingIconSpacer: Dp = Dimens.spacingSmall,
    val errorSpacer: Dp = Dimens.spacingTinyHalf
)