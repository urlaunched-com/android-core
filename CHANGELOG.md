# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 1.0.0 the versions follow
[Semantic Versioning](https://semver.org), see "Versioning" in the [README](README.md#versioning).

## [Unreleased]

### Added

- License file, the library was already published under the Apache License 2.0
- README, this changelog and descriptions of the artifacts in their POM files
- Every pull request is built, tested and compared with the saved public API in `<module>/api/`
- `TextField`: an overload with `TextFieldState`, the slot `bottomEndIcon` and `TextFieldBorderConfig.focusedWidth`
- `PasswordTextField`: `keyboardOptions`
- `BaseBottomSheet`: `allowSwipeToDismiss`, `topDragAreaHeight` (only the top of the sheet drags it, all other gestures
  stay with the content), `contentPadding`, `contentWindowInsets` and `topFloatingContent`
- `PagingVerticalGrid`, `PagingHorizontalGrid` and `PagingPullRefreshVerticalGrid`: `placeholderSpan`, the last one also
  `onRefresh`
- `UrlImage`: `maxCdnImageSize`
- `ProgressBarContainer`: `containerColor`
- `ImageGallery`: `initialPage`
- `Dimens`: `iconSize` tokens

### Changed

- `UrlImage` requests at most 4096 px a side from the CDN and keeps the ratio, set `maxCdnImageSize` for another limit
- `PasswordTextField` takes its default styles from the `LocalTextField...` composition locals, as `TextField` does, and
  always turns autocorrect off
- `debouncedClickable` creates an interaction source only when it is needed, `interactionSource` can be null
- Dropdown menus fade out when they close, before they disappeared at once
- Paging containers: loading placeholders and the indicator, error and empty items have own stable keys

### Deprecated

- `ImageGalleryCustomThumbnailPreview`, a preview that was public by mistake

### Removed

- **Breaking:** the artifacts `pdf` and `player`. If you need them, copy the code from
  [0.0.104](https://github.com/urlaunched-com/android-core/tree/0.0.104) (#155)

### Fixed

- `TextField`: a long error or helper text wraps and does not push the counter out
- Paging columns and grids: the default append and prepend indicators are centered, in grids they are not stretched
  anymore
- Paging containers: `showSnackbar` gets an empty string instead of "null" for an error without a message, and every
  error in a row instead of only the first one
- `PagingPullRefreshColumn` and `PagingPullRefreshVerticalGrid`: the refresh indicator stays until the refresh ends, at
  least one second
- `PagingDropdownMenuTextField` loads its data once and shows an error once, before both happened twice. A failed load
  starts again when the menu is opened
- `UrlImage` does not call `onError` and does not show the error placeholder for a CDN model that is not measured yet.
  An image that had its size only from `errorPlaceholder` needs one from `modifier`, `fixedImageSize` or `placeholder`
- `NumberCounterContainer`: holding a button stops when the gesture is cancelled or the counter is disabled; the value
  does not go over `minCount` and `maxCount`
- The buttons of `NumberCounterContainer` and `TimeCounterContainer` work with TalkBack
- `ExpandableText` shows a new `text` while it is collapsed
- `LazyVerticalGridScrollbar`: the thumb follows a partly scrolled row

## [0.0.104] - 2026-12-24

### Added

- `SocketManager`: applies socket events and local changes to a paging flow (#138, #154)
- `OTPContainer` and `OTPContainerWithError` (#111)
- `ShadowStyle` and `Modifier.shadow(style)` (#111)
- `ModelSynchronizer.getUpdatesFlow` (#145)

### Changed

- **Breaking:** the artifact `synchronizer` is replaced by `synchronizer-core` and `synchronizer-model` (#145):
  - `com.urlaunched.synchronizer.BaseSynchronizer` is now the object
    `com.urlaunched.synchronizer.core.ModelSynchronizer`
  - `com.urlaunched.synchronizer.Synchronizable` is now `com.urlaunched.android.synchonizer.model.Synchronizable`
  - the overloads of `synchronize` with a related type are now `synchronizeRelated`

### Deprecated

- `SUCCESS` in the logger, results are not logged anymore (#153)

### Fixed

- Logger: arguments and results of view model and use case methods are not sent to Crashlytics anymore, only the class,
  the method and the error code (#153)
- Logger: a use case that returns a `Flow` is collected once, before it was collected a second time for the log (#153)
- Logger: a `suspend` use case with several steps is not started again after each of them (#153)
- Logger: the caller of a `suspend` use case continues on its own dispatcher (#153)
- Logger: `@NotLoggable` works for use cases with default arguments (#153)
- `RemotePagingSource` logs the page and the number of items instead of the items (#153)

## Older versions

See the [GitHub releases](https://github.com/urlaunched-com/android-core/releases).

[Unreleased]: https://github.com/urlaunched-com/android-core/compare/0.0.104...dev
[0.0.104]: https://github.com/urlaunched-com/android-core/compare/0.0.103...0.0.104
