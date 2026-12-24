# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 1.0.0 the versions follow
[Semantic Versioning](https://semver.org), see "Versioning" in the [README](README.md#versioning).

## [Unreleased]

### Added

- License file, the library was already published under the Apache License 2.0
- README, this changelog and descriptions of the artifacts in their POM files
- Every pull request is built, tested and compared with the saved public API in `<module>/api/`
- Artifact `appupdate`: `createInAppUpdateManager` finds updates in Google Play and tells whether they are optional or
  required by the version that the app gives
- `common`: `validateEmail` and `validatePassword`, the `ValidationResult` tells what is wrong
- `common`: `NotificationHelper` creates channels, shows a notification and tells whether notifications are enabled
- `common`: `IntentHelper.openDialer` and `IntentHelper.openNotificationSettings`
- `design`: `rememberImagePicker` picks images from the gallery or the camera, copies and compresses them
- `design`: `SnackbarScaffold`, a `Scaffold` with one snackbar for all screens inside
- `design`: `ClickableText` with one or several links
- `design`: `AnimatedNullableVisibility`
- `design`: `Modifier.clearFocusOnTapOutside` and `Modifier.rtlRotation`

### Changed

- `design` depends on `common`, an app that takes only `design` gets `common` and its dependencies too

### Removed

- **Breaking:** the artifacts `pdf` and `player`. If you need them, copy the code from
  [0.0.104](https://github.com/urlaunched-com/android-core/tree/0.0.104) (#155)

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
