# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 1.0.0 the versions follow
[Semantic Versioning](https://semver.org), see "Versioning" in the [README](README.md#versioning).

## [Unreleased]

### Added

- License file, the library was already published under the Apache License 2.0
- README, this changelog and descriptions of the artifacts in their POM files
- Every pull request is built, tested and compared with the saved public API in `<module>/api/`
- `Response.onError` and `Response.fold`
- `PagingException`, the error of a page that `RemotePagingSource` could not load. It keeps the whole `ErrorData`, its
  message is the message of the server as before
- `remotePagingSource`: the parameter `firstPage` for a server that counts its pages from 0
- `ModelSynchronizer`: the parameter `cacheResult` of `synchronize` and `synchronizeRelated` for paging flows, `false`
  when the flow is changed further and cached after that
- `DownloadImageHelper.downloadImage`: the parameter `extension`
- `FileHelper.getVideoDownloadFolderPath`

### Changed

- `CoilCacheHelper.extractImageFromCachesOrDownloadFile` returns a temporary copy of the image and leaves the file in
  the cache of Coil. `FileHelper.deleteTempFilesFromCache` deletes this copy
- `FileHelper.deleteTempFilesFromCache` deletes only the temporary files that the library has created, before it deleted
  every file with `temp_` in its name
- `DownloadImageHelper` takes the extension of the file from the link when it is an image extension, before it was
  always `jpg`
- `CompressImageUtil` decodes an image that is far too big for the target size in a smaller size, with the default
  values from 40 megapixels
- `ModelSynchronizer`: `synchronize` and `synchronizeRelated` for paging flows publish a loaded item again only when it
  differs from the one they published before. After a refresh that brings the same item as before, an update received in
  between stays visible
- `common` does not bring Material, Material 3, ConstraintLayout, Paging Compose, Preferences DataStore and
  `kotlin-reflect` anymore, `synchronizer-core` does not bring AppCompat, Core KTX and Lifecycle. An app that uses them
  has to declare them

### Deprecated

- `FileHelper.getVideDownloadFolderPath`, use `getVideoDownloadFolderPath`

### Removed

- **Breaking:** the artifacts `pdf` and `player`. If you need them, copy the code from
  [0.0.104](https://github.com/urlaunched-com/android-core/tree/0.0.104) (#155)

### Fixed

- `Double.dollarsToCent` rounds, before 19.99 became 1998 cents
- `Int?.formatNumber` returns "—" for `null` instead of an exception
- `SocketManager`:
  - a reload clears the deleted items, and the list does not change until the new data has come
  - an item that comes with an event and with a page is shown once
  - a `New` event shows a deleted item again
  - a date separator is added between the same days of different years
  - parallel calls of `subscribeUpdatesFromRemote` leave one subscription
- `RemotePagingSource`:
  - a list that is opened at the page 0 does not request the page -1
  - the message of an error without a message is empty, before it was the text "null"
- `ModelSynchronizer`:
  - events that come quickly one after another or in parallel are not lost
  - a deleted item is found by its id, also when it has changed
  - a cancelled delete does not crash when the list became shorter and does not add an item that is already back
  - the paging flows listen to events from the first collection until their scope is cancelled, before a flow that nobody
    collected listened too
  - old updates do not cover reloaded items
- `FilePickerHelper`:
  - `createFileFromUri` and `getVideoThumbnail` return `null` when they fail, before the result could be an empty or a
    deleted file
  - the extension is the part after the last dot, a name without a dot has none
- `DownloadImageHelper` has timeouts, does not save the body of an unsuccessful answer as an image and stops when it is
  cancelled
- Copies, downloads and compressed images that fail leave no partial files
- `FileHelper.moveFileToDirectory` creates the output directory and does not throw when the source file is missing,
  `FileHelper.clearDirectory` returns `false` when a file could not be deleted
- `CompressImageUtil` returns `null` for a file that is not an image instead of an exception
- `PickMultipleFilesContract` offers only files that can be opened
- `IntentHelper` encodes the address, the subject and the text of an email and does not crash when no app can open the
  link, the settings or the shared text
- `HandleLifecycleEvents` calls the lambdas of the last composition, and `onAny` is called for every event
- `hasDestinationInStack` does not match a route that only starts with the same letters
- The navigation wrappers work when the context is not the activity itself, for example with another locale
- `createDataStoreSerializer` ignores fields that the model does not have anymore, before all saved data was lost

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
