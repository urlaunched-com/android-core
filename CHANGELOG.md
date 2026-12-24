# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 1.0.0 the versions follow
[Semantic Versioning](https://semver.org), see "Versioning" in the [README](README.md#versioning).

## [Unreleased]

### Added

- License file, the library was already published under the Apache License 2.0
- README, this changelog and descriptions of the artifacts in their POM files
- Every pull request is built, tested and compared with the saved public API in `<module>/api/`

- `PurchaseRepository.refreshPurchases` and `RefreshPurchasesUseCase`: find purchases made or paid while the app was
  closed
- `PurchaseRepository.consumePurchase` and `ConsumePurchaseUseCase`: consume a one-time product and return the result
- `makePurchase` takes the token of an offer and an obfuscated account id
- `PurchaseError` and `ErrorData.purchaseError`: why a purchase or a call of Google Play failed
- `ProductDomainModel` has `priceAmountMicros` and `subscriptionOffers`: all base plans and offers with the token, the
  tags, the recurring price, the introductory prices, the free trial and the installment plan
- `PurchaseDomainModel` has `state`, `productIds`, `quantity`, `isAutoRenewing` and `obfuscatedAccountId`

### Changed

- Google Play Billing is 9.2.1. `billing-ktx` does not come with `purchase-data` anymore
- **Breaking:** purchases are not consumed by the library anymore, see "How to move to the new purchases" below
- **Breaking:** `purchaseCompleted` is a `Flow<Response<PurchaseDomainModel>>` with events instead of a `StateFlow` with
  the last result. A paid purchase waits until somebody collects it, an old result does not reach a new screen
- **Breaking:** `PurchaseRepositoryImpl` takes a `Context`, `billingSetup` is a suspend function without an activity and
  callbacks and does not have to be called anymore
- **Breaking:** `makePurchase` is a suspend function and returns the error when the payment sheet does not open
- **Breaking:** `SubscriptionReplacementDomainModel` needs `oldProductId`
- **Breaking:** the constructors of `ProductDomainModel` and `PurchaseDomainModel`

### Removed

- **Breaking:** `UserCancelError`, use `PurchaseError.USER_CANCELLED`
- **Breaking:** the artifacts `pdf` and `player`. If you need them, copy the code from
  [0.0.104](https://github.com/urlaunched-com/android-core/tree/0.0.104) (#155)

### Fixed

- Purchases: a subscription is not consumed anymore
- Purchases: the price of a subscription is its recurring price and not the first phase, which can be the free trial
- Purchases: a failed query of products or purchases is an error and not an empty list
- Purchases: a payment sheet that Google Play did not open is an error and not a success
- Purchases: a pending purchase is reported, and it arrives as a success when it is paid later
- Purchases: parallel calls share one connection to Google Play, a lost connection is opened again, and an attempt to
  connect ends after 10 seconds
- Purchases: callbacks of a closed screen are not kept anymore
- Purchases: `makePurchase` does not turn a cancellation of the coroutine into an error

### How to move to the new purchases

1. Create `PurchaseRepositoryImpl(context)` once for the whole app and remove the calls of `billingSetup`.
2. Collect `GetOnPurchaseCompletedUseCase` in a scope that lives as long as the process and send
   `purchase.purchaseToken` to the server. Before, a success was the token itself.
3. Call `RefreshPurchasesUseCase` each time the app comes to the front. It takes the place of looking for purchases
   with `isAcknowledged == false`.
4. Let the server acknowledge the purchases. For a one-time product that can be bought again call
   `ConsumePurchaseUseCase` after the server has granted it, without it the user cannot buy the product a second time.
5. Call `MakePurchaseUseCase` in a coroutine and handle `Response.Error` there. To replace a subscription, give
   `oldProductId = purchase.productIds.first()` next to the old token.
6. Compare `error.purchaseError` with `PurchaseError.USER_CANCELLED` instead of `UserCancelError`.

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
