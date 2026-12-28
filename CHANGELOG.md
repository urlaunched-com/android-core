# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 1.0.0 the versions follow
[Semantic Versioning](https://semver.org), see "Versioning" in the [README](README.md#versioning).

## [Unreleased]

## [1.0.0] - 2026-12-28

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
- `network`: `Call.executeCancellable` runs an OkHttp call on the IO dispatcher, cancels it with the coroutine and
  closes the response (#156)
- `network`: `ActionCableSocket.close()`, and `getHeaders` and `keepConnectionMillis` in
  `ActionCableSocketInitializer.createGeneralActionCableSocket` (#156)
- `cdn-models-domain`: `DownloadException` with the code of a failed download (#156)
- `cdn-models-remote`: `CdnDomainModel.toRemoteModel()` (#156)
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
- Artifact `appupdate`: `createInAppUpdateManager` finds updates in Google Play and tells whether they are optional or
  required. The app decides that for each `AvailableUpdate`, for example by the oldest version that it still supports. It
  was never tried with a real update from Google Play, see the [README](README.md#in-app-updates)
- `common`: `validateEmail` and `validatePassword`, the `ValidationResult` tells what is wrong
- `common`: `NotificationHelper` creates channels, shows a notification and tells whether notifications are enabled
- `common`: `IntentHelper.openDialer` and `IntentHelper.openNotificationSettings`
- `design`: `rememberImagePicker` picks images from the gallery or the camera, copies and compresses them
- `design`: `SnackbarScaffold`, a `Scaffold` with one snackbar for all screens inside
- `design`: `ClickableText` with one or several links
- `design`: `AnimatedNullableVisibility`
- `design`: `Modifier.clearFocusOnTapOutside` and `Modifier.rtlRotation`
- Artifact `logger-plugin`: the Gradle plugin `com.urlaunched.android.logger` weaves the logger into the release build of
  an app. It works with the Android Gradle plugin 8 and 9 and with the configuration cache
- [Migration guide](docs/migration-1.0.0.md) from 0.0.x
- `PurchaseRepository.refreshPurchases` and `RefreshPurchasesUseCase`: find purchases made or paid while the app was
  closed
- `PurchaseRepository.consumePurchase` and `ConsumePurchaseUseCase`: consume a one-time product and return the result
- `makePurchase` takes the token of an offer and an obfuscated account id
- `PurchaseError` and `ErrorData.purchaseError`: why a purchase or a call of Google Play failed
- `ProductDomainModel` has `priceAmountMicros` and `subscriptionOffers`: all base plans and offers with the token, the
  tags, the recurring price, the introductory prices, the free trial and the installment plan
- `PurchaseDomainModel` has `state`, `productIds`, `quantity`, `isAutoRenewing` and `obfuscatedAccountId`

### Changed

- **Breaking:** an app needs compileSdk 37.1, the Android Gradle plugin 9.1 and Kotlin 2.4, because the new versions of
  AndroidX need them. The steps are in the [migration guide](docs/migration-1.0.0.md)
- **Breaking:** the logger is woven by the artifact `logger-plugin` instead of `com.ibotta:plugin`, which does not work
  with the Android Gradle plugin 9
- `NavGraphBuilder.bottomSheet` works with the navigator of `androidx.compose.material:material-navigation` and still with
  the one of Accompanist, which has no new versions
- **Breaking:** `ble` uses Kable 0.46: `BleScanner.scanDevices` returns `PlatformAdvertisement` instead of
  `AndroidAdvertisement`, and `Filter.Service` takes a `kotlin.uuid.Uuid`
- **Breaking:** `snapshottesting` uses Paparazzi 2.0.0-alpha06, which needs JDK 21 and new snapshots. Snapshots use the
  target SDK of the module, before it was always 34
- **Breaking:** `ktlintrules` is built for ktlint 1.8.0
- **Breaking:** the package `com.urlaunched.android.synchonizer.model` of `Synchronizable` is
  `com.urlaunched.android.synchronizer.model`
- **Breaking:** `updateModel`, `deletedModel` and `cancelDeleteModel` of `ModelSynchronizer` are a `SharedFlow`:
  `ModelSynchronizer.emitUpdate(model)` instead of `ModelSynchronizer.updateModel.emit(model)`, the same with
  `emitDelete` and `emitCancelDelete`
- **Breaking:** the package `com.urlaunched.andorid.cdn.domain` of `DownloadCdnRepository`, `DownloadCdnFileUseCase` and
  `GetCdnFileLinkUseCase` is `com.urlaunched.android.cdn.domain`
- **Breaking:** `DownloadState.Downloading(progress, total)` instead of `DownloadState.Downloading(progress)`: `total` is the
  size of the whole file in KB as `progress`, null when it is not known
- **Breaking:** `toCdnImagePresentationModel(cdnConfig)` instead of `toCdnPublicImagePresentationModel(cdnConfig)`: it returns
  `CdnImagePresentationModel`, which is `Private` for an image of `privateBucket`. Before, it always got a public link
- **Breaking:** the elements of `DataType` have an `id`, a key for a lazy list: `DataType.Data(data, createdAt, id)`
  instead of `DataType.Data(data, createdAt)`, the separators too
- **Breaking:** `hasDestinationInStack` looks at the whole back stack, before only at the current destination and its
  parent graphs. For the old answer: `currentDestination?.hierarchy?.any { it.route == route } == true`
- **Breaking:** `currencyJson` is internal, take a symbol with `CurrencyUtil.getSymbolForIsoCode("USD")`
- **Breaking:** `StateController` and the `Internal...Scrollbar` functions of rows, lazy lists and lazy grids are internal,
  use `RowScrollbar`, `LazyColumnScrollbar` and so on. `InternalColumnScrollbar` stays public
- **Breaking:** the two buttons of a counter have an icon each: `reduceIcon = { ... }, increaseIcon = { ... }` instead of
  `counterIcon = { ... }` in `BaseCounter`, `NumberCounterContainer` and `TimeCounterContainer`. In `BaseCounter`
  `reduceButtonInteractionSource` belongs to the button that reduces and `increaseButtonInteractionSource` to the other
  one, before they were swapped
- **Breaking:** `Response.Success.data` can not be changed: `response = Response.Success(newData)` or
  `response.map { newData }` instead of `response.data = newData`
- **Breaking:** `0.25f.fractionToPercent()` instead of `0.25f.toPercent()` and `25.percentToFraction()` instead of
  `25.toPercent()`
- **Breaking:** `DateTimeFormatter.formatLocalDateTimeAsDate(value, style)` instead of `formatLocalDateTime(value, style)`,
  which showed only the date. `formatLocalDateTime(value)` without a style or a pattern compiles now and shows the time too
- **Breaking:** `fetchAndActivate(onSuccess = { }, onError = { error -> })` of `BaseRemoteConfigHandler` passes the exception.
  A lambda `{ }` stays as it is, `onError: () -> Unit` in an own function becomes `(Exception) -> Unit`
- **Breaking:** the serializer of `createDataStoreSerializer` throws `CorruptionException` for a broken file, before it answered
  with the default value. Add a handler to the data store: `dataStore(fileName = name, serializer = serializer,
  corruptionHandler = ReplaceFileCorruptionHandler { defaultValue })`, see the
  [migration guide](docs/migration-1.0.0.md)
- **Breaking:** the functions of `IntentHelper` return `true` when an app was opened, before they returned nothing. A function
  like `fun open() = IntentHelper.openLink(context, url)` returns `Boolean` now
- **Breaking:** `ProgressBarContainer` with `progressContent` covers the content with 65 % black as the other one, before with
  75 %. For the old look: `containerColor = Color.Black.copy(alpha = 0.75f)`. Its snapshots change
- **Breaking:** the text fields have the space `errorSpacer` only together with the error, the helper text or the counter. A
  field without them is lower, by 2 dp with the default config: for the old height add
  `Modifier.padding(bottom = 2.dp)`. Its snapshots change
- Google Play Billing is 9.2.1. `billing-ktx`, the Compose runtime and `network` do not come with `purchase-data`
  anymore
- **Breaking:** the purchase module is experimental, because it is not tested with a real payment yet: it can change in
  any 1.x version. `PurchaseRepository`, `PurchaseRepositoryImpl` and the use cases need an opt-in, either
  `@OptIn(ExperimentalPurchaseApi::class)` or the compiler argument
  `-opt-in=com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi`, see the
  [README](README.md#purchases)
- `purchase-models-domain` comes with `purchase-domain`, an app does not have to add it
- **Breaking:** purchases are not consumed by the library anymore, see the
  [migration guide](docs/migration-1.0.0.md)
- **Breaking:** `purchaseCompleted` is a `Flow<Response<PurchaseDomainModel>>` with events instead of a `StateFlow` with
  the last result. A paid purchase waits until somebody collects it, an old result does not reach a new screen
- **Breaking:** `PurchaseRepositoryImpl` takes a `Context`, `billingSetup` is a suspend function without an activity and
  callbacks and does not have to be called anymore
- **Breaking:** `makePurchase` is a suspend function and returns the error when the payment sheet does not open
- **Breaking:** `SubscriptionReplacementDomainModel` needs `oldProductId`
- **Breaking:** the constructors of `ProductDomainModel` and `PurchaseDomainModel`
- Versions of the dependencies:
  - Kotlin 2.1.20 → 2.5.0, coroutines 1.10.2 → 1.11.0, serialization 1.8.1 → 1.13.0
  - Compose 1.7.3 → 1.13.1, Material 3 1.4.0 → 1.5.0, ConstraintLayout Compose 1.0.1 → 1.1.2
  - Navigation 2.8.2 → 2.10.2, Paging 3.3.2 → 3.5.3, Lifecycle 2.8.6 → 2.11.1, Activity 1.9.2 → 1.13.1
  - AppCompat 1.7.0 → 1.8.0, Core 1.13.1 → 1.20.0, Browser 1.8.0 → 1.10.0, DataStore 1.1.1 → 1.3.0, Room 2.6.1 → 2.8.5
  - OkHttp 4.12.0 → 5.5.1, Retrofit 2.11.0 → 3.0.0, Coil 3.1.0 → 3.7.0, Telephoto 0.16.0 → 0.19.0, Kable 0.29.1 → 0.46.1
  - Firebase BoM 34.7.0 → 35.3.0, AspectJ 1.9.22.1 → 1.9.27, Composables 1.33.0 → 1.49.9, Placeholder 1.0.8 → 1.0.12
- `ExpandableText`: the words "more" and "less" are links for accessibility services, a tap on the other text is not
  consumed anymore
- `ble`: the Bluetooth and location permissions that an app gets from the library come from `kable-default-permissions`,
  they are the same as before
- `ble`: the state of Bluetooth is read by the library itself, because Kable has removed it
- The frames of a screen are counted with `FrameMetricsAggregator` of AndroidX instead of an internal class of Firebase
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
- `common` and `synchronizer-core` have fewer runtime dependencies: `common` without Material 3, ConstraintLayout, Paging
  Compose and `kotlin-reflect`, `synchronizer-core` without AppCompat, Core KTX and Lifecycle. They never were on the
  compile classpath of an app
- `network`: code 1025 (`INTERNET_CONNECTION_ERROR`) covers every connection failure. TLS problems, connection resets
  and call timeouts had the code 1024 before and were reported to Crashlytics, now no connection failure is reported
  (#156)
- `network`: errors reported to Crashlytics have only the class name, the path in the JSON and the stack trace, and
  `ErrorData.message` of a wrong JSON is only its path. Before, both could have a part of the response (#156)
- `network`: for `executeRequest` and `executeRequestAndGetAuthToken` a 2xx response without a body is a success if the
  API method returns `Unit`, otherwise it is an error with the code 1026. Before, it always had the code 1024 (#156)
- `network`: Action Cable sockets do not stop after 10 failed connections: while there is a
  subscriber, the pause between them grows to 30 seconds and `Error` comes once until the next connection. If the only
  subscriber subscribes again on `Error`, both start from the beginning, so do not do it anymore. A connection closed by
  the server is opened again, and after a refusal to reconnect a new subscription opens a new one (#156)
- `network`: a consumer rule for R8 keeps the names of exception classes, which are in the crash reports now (#156)
- `cdn-models-presentation`: links of a private bucket that were treated as public are private now. The bucket is
  recognized if the config and the link have different forms of its address: another S3 endpoint, the address of the AWS
  console, R2, a different case (#156)
- `cdn-data`: `DownloadState.Failed` has a `DownloadException` for HTTP errors, its message has no link. A slow
  collector can miss a part of the progress (#156)
- `ktlintrules`: `forbidennavigationimports` also reports `androidx.compose.material.navigation.bottomSheet` outside `:app`.
  In `:app` the import of `common` is replaced with this one. Before, it was replaced with the one of Accompanist
- `tempattachments`: a bitmap is uploaded as PNG or WebP if this is its media type, otherwise as JPEG with the content
  type `image/jpeg`. Before, it was always JPEG with the declared type (#156)
- `UrlImage` requests at most 4096 px a side from the CDN and keeps the ratio, set `maxCdnImageSize` for another limit
- `PasswordTextField` takes its default styles from the `LocalTextField...` composition locals, as `TextField` does, and
  always turns autocorrect off
- `debouncedClickable` creates an interaction source only when it is needed, `interactionSource` can be null
- Dropdown menus fade out when they close, before they disappeared at once
- Paging containers: loading placeholders and the indicator, error and empty items have own stable keys
- `design` depends on `common`, an app that takes only `design` gets `common` and its dependencies too

### Deprecated

- `FileHelper.getVideDownloadFolderPath`, use `getVideoDownloadFolderPath`

### Removed

- **Breaking:** `UserCancelError`, use `PurchaseError.USER_CANCELLED`
- **Breaking:** `ImageGalleryCustomThumbnailPreview`, a preview that was public by mistake, call `ImageGallery` with your own
  `thumbnailItem`; `TutorialUtils`, it had no public functions
- **Breaking:** `executeRequestNullable { api.delete(id) }`, use `executeRequest { api.delete(id) }`, which does not need a body
  when the API method returns `Response<Unit>`
- **Breaking:** the artifacts `pdf` and `player`. If you need them, copy the code from
  [0.0.104](https://github.com/urlaunched-com/android-core/tree/0.0.104) (#155)

### Fixed

- Logger: a `suspend` use case that finishes without a suspension is logged, before its result was missing
- `network`: the values of `token` and `access_token` in an address are not written to the request log
- `ble`: `connectToDevice` answers `Disconnected` with the reason after three failed attempts in a row and still tries
  again, before the state was `Connecting` forever
- `ble`: a wrong UUID is `ScanStatus.Failed`, before it stopped the app
- `ble`: a search without its permission is `ScanStatus.BluetoothDisabled` and starts by itself after the permission is
  granted
- `ble`: `connectToDevice` answers `BluetoothUnavailable` on a device without Bluetooth and `Disconnected` for a wrong
  address, before both stopped the app
- `ble`: `readCharacteristic` and `writeData` throw the cancellation of their coroutine, before they returned an error.
  When they wait and the connection starts over, after `reconnect` or a pause, they go on with the new one, before they
  waited forever
- `ble`: `connectToDevice` does not start with the last state of the connection before, often `Connected`, when the app
  comes back to a device later than after 5 seconds or connects to another one
- `ble`: `observeCharacteristic` goes on when the connection is lost while it subscribes, before it ended with an error.
  It subscribes once for each connection, before three times after a lost one. When the device refuses, the error comes
  2 seconds later than before
- `ble`: `onSubscription` of `observeCharacteristic` runs after the device is subscribed, before the answer to a command
  in it was lost and it could run while the device was still connecting
- `ble`: `reconnect` returns at once when nobody collects a state or a characteristic, before it waited for a collector
- `ble`: the attempt of `DeviceState.Connecting` does not go back to 0 right before `Connected`
- `ktlintrules`: `composable-access-modifier-rule` reports a preview without a modifier, which is public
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
- `CompressImageUtil` draws a transparent image on white, before its background became black
- `CompressImageUtil` returns `null` when the memory or the storage is not enough for the whole image, before it could
  return a cut one. It compresses straight into the file and needs less memory
- `CompressImageUtil` turns an image with the EXIF orientation 5 or 7 upright, before it was left on its side
- `FilePickerHelper.createFileFromUri` returns `null` when the app with the file refuses to tell its name
- `PickMultipleFilesContract` offers only files that can be opened
- `IntentHelper` encodes the address, the subject and the text of an email and does not crash when no app can open the
  link, the settings or the shared text
- `IntentHelper` works with a context that is not an activity, before it crashed or returned `false`
- `HandleLifecycleEvents` calls the lambdas of the last composition, and `onAny` is called for every event
- `hasDestinationInStack` does not match a route that only starts with the same letters
- The navigation wrappers work when the context is not the activity itself, for example with another locale
- `createDataStoreSerializer` ignores fields that the model does not have anymore, before all saved data was lost
- `network`: a request does not fail anymore if Crashlytics is not set up in the app (#156)
- `network`: a 422 response without a JSON object had the code 1026 instead of 422, and quotes were removed from the
  texts of validation errors (#156)
- `network`: `executeOkhttpRequest` lost the HTTP code, blocked the thread of the caller, was not cancelled with the
  coroutine and did not close the response (#156)
- `network`: `Uri.asRequestBody` throws an `IOException` if the content can not be opened, as OkHttp expects (#156)
- `network`: `Authorization`, `Cookie` and `Set-Cookie` were written to the request log (#156)
- `network`: Action Cable events could change their order, subscribing and unsubscribing on several threads could leave
  a channel subscribed, and after a change of the user a new subscriber could get the connection of the previous one
  (#156)
- `common`: `ActionCableSocketEventMessage.map` made an `Error` event from a cancellation (#156)
- `cdn-data`: the file extension could come from the query of the link, a failed download left a part of the file, a
  response without content was a finished download, the thread of the collector was blocked, and a cancellation was a
  failed download (#156)
- `cdn-models-domain`, `cdn-models-presentation`: wrong bucket and object key of R2 links (#156)
- `tempattachments`: a wrong link, a content link without access or a bitmap that can not be compressed is an error
  response, not a crash or a broken upload (#156)
- `remoteconfig`: JSON values were always `null`. Unknown keys are ignored now, and a value that can not be read is
  logged without its text (#156)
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
- `BaseBottomSheet`: a sheet whose content is replaced while a finger drags it does not stay between its heights
- `BaseBottomSheet`: a slow drag over more than a half of the height dismisses the sheet, before it went back. A touch
  while the sheet opens does not dismiss it
- `BaseBottomSheet` with `topDragAreaHeight`: a finger that stops before the release does not dismiss the sheet with the
  speed that it had before
- `NumberCounterContainer`: holding a button stops when the gesture is cancelled or the counter is disabled; the value
  does not go over `minCount` and `maxCount`
- The buttons of `NumberCounterContainer` and `TimeCounterContainer` work with TalkBack, and a button that can not change
  the value is announced as disabled
- `TimeCounterContainer` calls the `onTimeChange` of the last composition
- `ExpandableText` shows a new `text` while it is collapsed
- `LazyVerticalGridScrollbar`: the thumb follows a partly scrolled row
- Purchases: a subscription is not consumed anymore
- Purchases: the price of a subscription is its recurring price and not the first phase, which can be the free trial
- Purchases: a failed query of products or purchases is an error and not an empty list
- Purchases: a payment sheet that Google Play did not open is an error and not a success
- Purchases: a pending purchase is reported, and it arrives as a success when it is paid later
- Purchases: parallel calls share one connection to Google Play, a lost connection is opened again, and an attempt to
  connect ends after 10 seconds
- Purchases: callbacks of a closed screen are not kept anymore
- Purchases: `makePurchase` does not turn a cancellation of the coroutine into an error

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

[Unreleased]: https://github.com/urlaunched-com/android-core/compare/1.0.0...dev
[1.0.0]: https://github.com/urlaunched-com/android-core/compare/0.0.104...1.0.0
[0.0.104]: https://github.com/urlaunched-com/android-core/compare/0.0.103...0.0.104
