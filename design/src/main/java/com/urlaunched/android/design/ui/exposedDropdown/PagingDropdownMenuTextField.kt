package com.urlaunched.android.design.ui.exposedDropdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.PopupProperties
import androidx.paging.PagingData
import com.urlaunched.android.design.resources.dimens.Dimens
import com.urlaunched.android.design.ui.exposedDropdown.constants.DropdownMenuDimens
import com.urlaunched.android.design.ui.paging.PagingColumn
import com.urlaunched.android.design.ui.paging.PagingContainer
import com.urlaunched.android.design.ui.scrollbar.LazyColumnScrollbar
import com.urlaunched.android.design.ui.scrollbar.ScrollbarSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@Composable
fun <T : Any> PagingDropdownMenuTextField(
    modifier: Modifier = Modifier,
    menuModifier: Modifier = Modifier,
    pagingDataFlow: Flow<PagingData<T>>,
    expanded: Boolean,
    onExpandedChange: (isExpanded: Boolean) -> Unit = {},
    onDismiss: () -> Unit = {},
    lazyListState: LazyListState = rememberLazyListState(),
    maxHeight: Dp = Dp.Unspecified,
    settings: ScrollbarSettings = ScrollbarSettings.Default,
    contentPadding: PaddingValues = PaddingValues(),
    menuShape: Shape = RoundedCornerShape(Dimens.cornerRadiusNormalSpecial),
    maxMenuHeight: Dp = Dp.Unspecified,
    menuBackground: Color = Color.White,
    menuBorder: BorderStroke? = BorderStroke(
        width = DropdownMenuDimens.borderThickness,
        color = Color.Gray
    ),
    verticalDropDownMargin: Dp = DropdownMenuDimens.dropdownMenuVerticalMargin,
    showSnackbar: suspend (message: String) -> Unit,
    placeholderItem: @Composable (LazyItemScope.(index: Int) -> Unit),
    noItemsPlaceholder: @Composable LazyItemScope.() -> Unit = {},
    itemKey: ((item: T) -> Any)?,
    placeholderItemNum: Int = 10,
    popupProperties: PopupProperties = PopupProperties(
        focusable = false
    ),
    textField: (@Composable (modifier: Modifier) -> Unit),
    item: @Composable (LazyItemScope.(index: Int, itemCount: Int, item: T) -> Unit)
) {
    PagingContainer(pagingDataFlow = pagingDataFlow, showSnackbar = showSnackbar) { pagingState ->
        var shimmersCount by remember { mutableIntStateOf(placeholderItemNum) }

        LaunchedEffect(pagingState.pagingItems.itemCount) {
            if (pagingState.pagingItems.itemCount > 0) {
                shimmersCount = pagingState.pagingItems.itemCount.coerceIn(
                    minimumValue = 1,
                    maximumValue = placeholderItemNum
                )
            } else if (pagingState.isLoading.not() && pagingState.isAppendLoading.not()) {
                shimmersCount = 1
            }
        }

        LaunchedEffect(expanded) {
            // Starts a failed load again, does nothing without an error
            if (expanded) pagingState.pagingItems.retry()
        }

        CustomDropdownMenuTextField(
            modifier = modifier,
            menuModifier = menuModifier,
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            onDismiss = onDismiss,
            menuShape = menuShape,
            maxMenuHeight = maxMenuHeight,
            menuBackground = menuBackground,
            menuBorder = menuBorder,
            popUpProperties = popupProperties,
            verticalDropDownMargin = verticalDropDownMargin,
            textField = { textFieldModifier ->
                textField(textFieldModifier)
            }
        ) {
            LazyColumnScrollbar(
                modifier = Modifier.heightIn(max = maxHeight),
                state = lazyListState,
                settings = settings
            ) {
                PagingColumn(
                    modifier = Modifier.heightIn(max = maxHeight),
                    state = lazyListState,
                    pagingItems = pagingState.pagingItems,
                    // The container around the menu already shows the errors
                    showSnackbar = {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                    placeholderItem = placeholderItem,
                    placeholderItemsNum = shimmersCount,
                    contentPadding = contentPadding,
                    itemKey = itemKey,
                    item = item,
                    noItemsPlaceholder = noItemsPlaceholder
                )
            }
        }
    }
}

@Preview
@Composable
private fun PagingDropdownMenuPreview() {
    var expanded by remember { mutableStateOf(false) }

    PagingDropdownMenuTextField(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        onDismiss = { expanded = false },
        pagingDataFlow = flowOf(PagingData.from(listOf<Int>())),
        showSnackbar = {},
        itemKey = {},
        placeholderItem = {},
        textField = {
            TextField(
                value = "",
                onValueChange = {}
            )
        }
    ) { index, _, _ ->
        Text(
            text = "Menu item $index",
            modifier = Modifier.padding(vertical = Dimens.spacingSmallSpecial)
        )
    }
}