# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 1.0.0 the versions follow
[Semantic Versioning](https://semver.org), see "Versioning" in the [README](README.md#versioning).

## [Unreleased]

### Added

- License file, the library was already published under the Apache License 2.0
- README, this changelog and descriptions of the artifacts in their POM files
- Every pull request is built, tested and compared with the saved public API in `<module>/api/`
- `network`: `Call.executeCancellable` runs an OkHttp call on the IO dispatcher, cancels it with the coroutine and
  closes the response (#156)
- `network`: `ActionCableSocket.close()`, and `getHeaders` and `keepConnectionMillis` in
  `ActionCableSocketInitializer.createGeneralActionCableSocket` (#156)
- `cdn-models-domain`: `DownloadException` with the code of a failed download (#156)
- `cdn-models-remote`: `CdnDomainModel.toRemoteModel()` (#156)

### Changed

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
- `tempattachments`: a bitmap is uploaded as PNG or WebP if this is its media type, otherwise as JPEG with the content
  type `image/jpeg`. Before, it was always JPEG with the declared type (#156)

### Removed

- **Breaking:** the artifacts `pdf` and `player`. If you need them, copy the code from
  [0.0.104](https://github.com/urlaunched-com/android-core/tree/0.0.104) (#155)

### Fixed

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
