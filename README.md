# android-core

Shared code of our Android apps: networking, a common response type, paging, Jetpack Compose components, CDN files,
uploads, purchases, Bluetooth Low Energy, logging and lint rules. Each module is published as a separate artifact, an
app takes only the ones it needs.

[![JitPack](https://jitpack.io/v/urlaunched-com/android-core.svg)](https://jitpack.io/#urlaunched-com/android-core)

## Artifacts

The group is `com.github.urlaunched-com.android-core`. Two ids have a spelling that is easy to get wrong: `loger-aspect`
(one `g`) and `tempattachments` (plural). They stay as they are, because apps depend on them.

| Artifact | Module | What it gives |
| --- | --- | --- |
| `common` | `:common` | `Response` type with its operators, `RemotePagingSource`, `SocketManager`, navigation wrappers, files, image compression and cropping, formatters, network monitor, notifications, check of emails and passwords |
| `design` | `:design` | Compose components: text fields, paging lists and grids, images and gallery, image picker, snackbar, text with links, bottom sheet, dropdowns, counters, OTP field, scrollbars, shimmer, tutorial |
| `network` | `:network` | OkHttp and Retrofit setup, interceptors, request execution with typed errors, Action Cable sockets |
| `cdn-data` | `:cdn:data` | Download of CDN files with progress, signed links for private files |
| `cdn-domain` | `:cdn:domain` | Use cases and the repository interface for CDN files |
| `cdn-models-domain` | `:cdn:models:domain` | Domain models of CDN files and downloads |
| `cdn-models-local` | `:cdn:models:local` | CDN file model for local storage |
| `cdn-models-presentation` | `:cdn:models:presentation` | CDN file and image models for the UI, links to resized images |
| `cdn-models-remote` | `:cdn:models:remote` | CDN file models of the API |
| `tempattachments` | `:tempattachment` | Upload of files, content links and bitmaps through presigned links |
| `purchase-data` | `:purchase:data` | Google Play Billing implementation of the purchase repository, experimental, see [Purchases](#purchases) |
| `purchase-domain` | `:purchase:domain` | Use cases, typed errors and the repository interface for purchases and subscriptions |
| `purchase-models-domain` | `:purchase:models:domain` | Models of products, subscription offers, purchases and subscription replacement; comes with `purchase-domain` |
| `synchronizer-core` | `:synchronizer:core` | `ModelSynchronizer`, passes changes of a model to the lists and paging flows that show it |
| `synchronizer-model` | `:synchronizer:model` | `Synchronizable`, the interface of such a model; comes with `synchronizer-core` |
| `remoteconfig` | `:remoteconfig` | Base class for typed reading of Firebase Remote Config values |
| `appupdate` | `:appupdate` | In-app updates of Google Play, optional or required by the app, not tried with a real update yet, see [In-app updates](#in-app-updates) |
| `ble` | `:ble` | Scanning, connection with automatic reconnect, reading, writing and observing characteristics |
| `loger-aspect` | `:logger:aspect` | Aspect that logs calls of view models and use cases to Crashlytics |
| `logger-plugin` | `:logger:plugin` | Gradle plugin that weaves this aspect into an app |
| `logger-annotations` | `:logger:annotations` | `@NotLoggable`, keeps a method out of that log |
| `ktlintrules` | `:ktlintrules` | Our ktlint rules |
| `snapshottesting` | `:snapshottesting` | `BaseSnapshotTest`, the base class for Paparazzi snapshot tests |

## Requirements

What an app needs:

| | Minimum | Why |
| --- | --- | --- |
| minSdk | 26 | all Android artifacts |
| compileSdk | 37.1 | Compose 1.13.1 |
| Android Gradle plugin | 9.1.0 | AndroidX Core 1.20.0, Compose |
| Gradle | the version that the Android Gradle plugin asks for | |
| Kotlin | 2.4 | reads the classes of Kotlin 2.5 |
| JDK that runs Gradle | 17, with `snapshottesting` 21 | Paparazzi |

What the library is built with:

| | Version | Where |
| --- | --- | --- |
| Kotlin | 2.5.0 | all artifacts |
| Android Gradle plugin, Gradle, JDK | 9.5.3, 9.9.4, 21 | |
| Java target | 17 | all artifacts |
| Compose | 1.13.1 | `common`, `design`, `cdn-models-presentation`, `snapshottesting` |
| Material 3 | 1.5.0 | `design`, `snapshottesting` |
| Firebase BoM | 35.3.0 | `common` (Crashlytics, Performance), `network` and `loger-aspect` (Crashlytics), `remoteconfig` (Remote Config) |
| OkHttp, Retrofit | 5.5.1, 3.0.0 | `network` and what depends on it |
| Google Play Billing | 9.2.1 | `purchase-data` |
| Google Play In-App Updates | 2.1.0 | `appupdate` |
| AspectJ | 1.9.27 | `loger-aspect`, `logger-plugin` |
| ktlint | 1.8.0 | `ktlintrules` |
| Paparazzi | 2.0.0-alpha06 | `snapshottesting` |

An app that comes from 0.0.x finds all steps in the [migration guide](docs/migration-1.0.0.md).

The Firebase artifacts come as dependencies with these versions, but the app itself has to be set up for Firebase:
`google-services.json`, the Google services plugin and the Crashlytics plugin. Without it the paging source and the
navigation wrappers of `common`, the logger and `remoteconfig` fail when they call Firebase. The request functions of
`network` work without Crashlytics, their errors are just not reported.

`design` declares the `INTERNET` permission. The app declares every other permission and the `FileProvider` for the
camera.

## Installation

The artifacts are built by [JitPack](https://jitpack.io/#urlaunched-com/android-core). Add the repository in
`settings.gradle`:

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url "https://jitpack.io" }
    }
}
```

Use one version for all artifacts, they are built and checked together. In `gradle/libs.versions.toml`:

```toml
[versions]
urlAndroidCoreVersion = "1.0.0"

[libraries]
urlAndroidCoreDependencies-common = { module = "com.github.urlaunched-com.android-core:common", version.ref = "urlAndroidCoreVersion" }
urlAndroidCoreDependencies-network = { module = "com.github.urlaunched-com.android-core:network", version.ref = "urlAndroidCoreVersion" }
```

and in the module:

```groovy
dependencies {
    implementation libs.urlAndroidCoreDependencies.common
    implementation libs.urlAndroidCoreDependencies.network
}
```

An artifact brings the other artifacts it needs, but their classes are not visible in the code of the app. When you use
them, add those artifacts too: for example `cdn-models-domain` and `common` next to `cdn-domain`.

The versions are the [releases](https://github.com/urlaunched-com/android-core/releases) of this repository.

## Not tried on a real phone

**1.0.0 was never tried on a real phone.** It has automatic tests, and the parts in the table below were also tried on
emulators with Android 8.0, 11, 13 and 14. An emulator could not show these, so they are open:

- Photos of a real camera: how it writes the rotation, and ten photos in its highest resolution. On Android 8.0 also the
  front camera, it does not start on the emulator
- A photo that is only in Google Photos. A replacement of our own was used
- `ble` between two phones and over a real distance, and any connection on Android 13 and older. Connections were
  made only on Android 14, between two emulators and with a simulated device
- `ble`, the search with the location switched off on Android 8, 9 and 10. It was tried on Android 11
  with a simulated device
- TalkBack on a phone, and its versions after 14.2

The first app that takes 1.0.0 goes through this list on two phones before its release, for the parts that it uses:

- Phone A with Android 13 or newer, best a Samsung or a Xiaomi with a camera of 48 megapixels or more
- Phone B with Android 8, 9, 10 or 11

| | Phone | What to do | What has to happen |
| --- | --- | --- | --- |
| `rememberImagePicker`, camera | A, B | Take a photo with the phone upright, turned left and turned right, and one with the front camera | All stand upright, none is cut or partly black |
| `rememberImagePicker`, many images | A | Set `maxImages` to 10. Take ten photos with the highest resolution of the camera and choose all of them at once | All ten come, the app does not close |
| `rememberImagePicker`, cloud | A | Choose a photo that is only in Google Photos, then another one in flight mode | The first one comes. In flight mode the app or the photo window shows an error, the app does not close |
| `BaseBottomSheet` | A, B | Pull the sheet down slowly, quickly, half way and back, scroll a list in it. With the keyboard in `contentWindowInsets`: open the keyboard. With `topDragAreaHeight`: move a picture with two fingers | It follows the finger without jumps, a text field stays above the keyboard, two fingers do not move the sheet |
| `ble`, connection | A, B | Connect to the device of the app, read, write and observe. Walk away until the connection is lost and come back. Switch Bluetooth off and on | It connects again by itself and the values go on |
| `ble`, search | B | Search with the location switched off, then switch it on | First `ScanStatus.BluetoothDisabled`, then the device is found without a new search |
| TalkBack | A | Go through clickable texts, a sheet and a password field by swiping | A link is read as a link and opens, the sheet can be closed, a hidden password is read as bullets while it is typed |

The purchases and the updates have checklists of their own: [purchases](#checklist-for-the-first-app),
[updates](#checklist-for-the-first-update).

## Known problems in 1.0.0

- **An image that ends in the middle can come as a good one, a part of it is black.** It happens when the app that gives
  the file stops without an error. It was seen on Android 11 with the file manager, which `rememberImagePicker` opens on
  Android 12 and older when the phone has no photo picker, and with a replacement for the cloud app. The photo picker
  of Android 14 gave an error in the same case. By their code `createFileFromUri` and `compressImage` do this on every
  version of Android with a file of another app
- **TalkBack says the password of a `PasswordTextField` aloud when it is hidden again.** It happens when the password was
  shown before, and with the setting of TalkBack that always speaks passwords, its default. It was seen on Android 13 with
  TalkBack 14.2. The cause is in Compose, a plain `BasicTextField` and the `OutlinedTextField` of Material do the same

## Purchases

**This module is experimental.** It is tested only with made-up answers of Google Play, no real payment was made with it
yet. After the first real payments it can change in any 1.x version. The first app that takes it goes through the
[checklist](#checklist-for-the-first-app) before its release.

The compiler refuses code that uses the repository or a use case without an opt-in. Opt in for a class or a function:

```kotlin
@OptIn(ExperimentalPurchaseApi::class)
class BuyViewModel(private val makePurchaseUseCase: MakePurchaseUseCase) : ViewModel()
```

or for a whole Gradle module, in its build file:

```groovy
kotlin {
    compilerOptions {
        optIn.add("com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi")
    }
}
```

This is the compiler argument `-opt-in=com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi`. The
models and `PurchaseError` need no opt-in, but they are experimental too.

With Hilt, take the build file for the Gradle modules that provide or inject the repository and the use cases. The code
that Hilt generates is Java and needs nothing. With the annotation instead, each `@Module` and each class that gets a
use case needs it.

The examples below are for a Gradle module that has opted in.

`purchase-data` needs no Hilt module of its own, create the repository once for the whole app:

```kotlin
@Provides
@Singleton
fun providePurchaseRepository(@ApplicationContext context: Context): PurchaseRepository = PurchaseRepositoryImpl(context)
```

The library does not decide that a purchase is good, the server does. The app passes each purchase on, for as long as
the process lives and not only while a screen is open:

```kotlin
applicationScope.launch {
    getOnPurchaseCompletedUseCase().collect { result ->
        result.onSuccess { purchase -> confirmPurchaseOnServer(purchase.purchaseToken) }
    }
}
```

and looks for purchases made or paid while it was closed each time it comes to the front:

```kotlin
override fun onStart(owner: LifecycleOwner) {
    applicationScope.launch { refreshPurchasesUseCase() }
}
```

A screen starts the purchase and shows why it failed:

```kotlin
val result = makePurchaseUseCase(
    activity = activity,
    productType = PurchaseTypeDomainModel.SUBSCRIPTION,
    productId = product.id,
    offerToken = offer.offerToken,
    obfuscatedAccountId = accountIdHash
)

if (result is Response.Error) {
    when (result.error.purchaseError) {
        PurchaseError.USER_CANCELLED -> Unit
        PurchaseError.ALREADY_OWNED -> grantOwnedPurchases(getUserPurchasesUseCase(PurchaseTypeDomainModel.SUBSCRIPTION))
        else -> showError()
    }
}
```

- `Response.Success` of `makePurchaseUseCase` means that the payment sheet is open. The result of the payment comes to
  `getOnPurchaseCompletedUseCase`, a success there is always a paid purchase. `USER_CANCELLED`, `PENDING` and other
  errors come there too, collect them in the scope of the view model.
- Nothing is consumed or acknowledged by itself. The server verifies the purchase and acknowledges it, otherwise Google
  Play gives the money back after three days. A product that can be bought again needs `ConsumePurchaseUseCase` after
  that. An app without a server calls `AcknowledgePurchaseUseCase`.
- A purchase comes once until the process restarts. When the server cannot be reached, the app has to try again.
- `confirmPurchaseOnServer` must not throw. An exception, also that of `withTimeout`, ends the collection, and the purchase
  waits for the next one who collects.
- `refreshPurchasesUseCase` does not bring a purchase that is acknowledged. If the app ended after the server had
  acknowledged a product and before it was consumed, take it from `getUserPurchasesUseCase` and consume it.
- A subscription replaced with `DEFERRED` comes at once with a new token and the old product. The new product is there
  after the next renewal.
- `SubscriptionOfferDomainModel` has the recurring price, the introductory prices and the free trial as separate fields.
- Purchases that are paid later, for example in cash, are supported for one-time products but not for prepaid plans.

### Checklist for the first app

Do it on a device with a
[licence test account](https://developer.android.com/google/play/billing/test/setup#license-testers), it pays with test
cards.

| | What to do | What has to happen |
| --- | --- | --- |
| Buy | Buy a one-time product and a subscription with the test card that always approves | `makePurchaseUseCase` returns `Response.Success` when the payment sheet is open. After the payment `getOnPurchaseCompletedUseCase` gives one `Response.Success` with the state `PURCHASED`. The server acknowledges the purchase, otherwise Google Play gives the money of a test purchase back after three minutes |
| Restore | Install the app again and call `getUserPurchasesUseCase` for both types | It returns the subscription and the one-time product that is not consumed, both with `isAcknowledged = true`. They do not come to `getOnPurchaseCompletedUseCase` |
| Cancel | Close the payment sheet without paying | `getOnPurchaseCompletedUseCase` gives one `Response.Error` with `USER_CANCELLED`, `getUserPurchasesUseCase` returns no new purchase |
| Pending payment | Buy a one-time product with the slow test card that approves after a few minutes. Do it twice, the second time close the app before the payment is approved | First comes a `Response.Error` with `PENDING`, `getUserPurchasesUseCase` returns the purchase with the state `PENDING` and nothing is granted. After the approval the purchase comes as a `Response.Success`, in the open app or after the next `refreshPurchasesUseCase` |
| Connection lost during a payment | Switch the internet off while the payment sheet is open, pay and close the sheet. Switch it on, leave the app and come back | What is not paid ends with a `Response.Error`, for example `NETWORK`, `SERVICE_UNAVAILABLE` or `USER_CANCELLED`, and `getUserPurchasesUseCase` does not return it. What is paid comes as a `Response.Success`, at the latest after `refreshPurchasesUseCase`, and is granted once |

## In-app updates

**`appupdate` was never tried with a real update from Google Play.** It is tested only with made-up answers of Google
Play. The first app that takes it goes through the [checklist](#checklist-for-the-first-update) before its release.

Create one manager for the whole app. The app decides which updates are required:

```kotlin
val updateManager = createInAppUpdateManager(
    context = context,
    promptInterval = 3.days,
    isUpdateRequired = { update -> update.isInstalledVersionBelow(config.getOldestVersion()) }
)
```

The app asks Google Play each time it comes to the front and shows its own dialogs:

```kotlin
val scope = rememberCoroutineScope()
val updateState by updateManager.state.collectAsStateWithLifecycle()
val updateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}
val startUpdate: () -> Unit = {
    scope.launch { if (!updateManager.startUpdate(updateLauncher)) openStorePage() }
}

LifecycleResumeEffect(Unit) {
    scope.launch { updateManager.checkForUpdate() }
    onPauseOrDispose {}
}

when (updateState) {
    InAppUpdateState.Optional -> UpdateDialog(onUpdateClick = startUpdate, onLaterClick = updateManager::postponeUpdate)
    InAppUpdateState.Required -> RequiredUpdateDialog(onUpdateClick = startUpdate)
    InAppUpdateState.Downloaded -> RestartDialog(
        onRestartClick = updateManager::completeUpdate,
        onLaterClick = updateManager::postponeUpdate
    )
    else -> {}
}
```

### Checklist for the first update

Install version N of the app from the internal test track of Google Play. Then publish N+1 there with a higher version
code and open N, do not update it in the Play Store. After an installed update publish the next version for the next
row. A short `promptInterval`, for example ten minutes, saves time. If no update is offered, see the
[requirements of Google Play](https://developer.android.com/guide/playcore/in-app-updates/test#troubleshoot).

| | What to do | What has to happen |
| --- | --- | --- |
| Optional update | `isUpdateRequired` returns `false`. Accept the offer of the app and the question of Google Play, use the app during the download, restart it when this is offered | The state is `Optional`, then `None` during the download, and `Downloaded` at its end. The app can be used all the time. After `completeUpdate` N+1 runs |
| Later | Refuse the offer of the app, another time accept it and refuse the question of Google Play. Leave the app and come back, close it and open it again | The state is `None` until the `promptInterval` has passed since the offer, then the next check gives `Optional` |
| Required update | `isUpdateRequired` returns `true`. Accept the offer, press back on the screen of Google Play, accept it again | Google Play covers the whole screen. After "back" the state is still `Required`, so the app asks again. After the second time N+1 runs |
| Connection lost during the download | Accept an optional update and switch the internet off during the download. Use the app, switch the internet on, leave the app and come back. Do the same with a required update | The app can be used, the state is `None`. With the internet the download goes on and ends with `Downloaded`. If Google Play has given it up, the state is `Optional` after the `promptInterval`. For a required update the state is `Required`, at the latest when the app comes back with the internet, and the update can be started again |

## Logger

`loger-aspect` is an AspectJ aspect. It writes to the Crashlytics log, so a crash report shows what happened before it.
It does nothing until its code is woven into the classes of the app by the Gradle plugin `logger-plugin`, which has to be
applied in every module with view models or use cases.

In the root `build.gradle`:

```groovy
buildscript {
    repositories {
        google()
        mavenCentral()
        maven { url "https://jitpack.io" }
    }
    dependencies {
        classpath "com.github.urlaunched-com.android-core:logger-plugin:$urlAndroidCoreVersion"
    }
}
```

In the module:

```groovy
apply plugin: "com.urlaunched.android.logger"

dependencies {
    implementation "com.github.urlaunched-com.android-core:logger-annotations:$urlAndroidCoreVersion"
    releaseImplementation "com.github.urlaunched-com.android-core:loger-aspect:$urlAndroidCoreVersion"
}
```

Only the build type `release` is woven, debug builds stay as they are. The plugin has to be applied in the build file
itself, not in `afterEvaluate`. The build fails when the aspect is missing or the weaver reports an error. The plugin has
no marker for the `plugins { }` block, because JitPack can not serve one.

What it logs, always only names and never arguments or returned data. The class name in the log is the name of the source
file, because R8 can rename the class, so give every use case its own file:

| Class name ends with | Method | Log |
| --- | --- | --- |
| `ViewModel` | every public method, when it is called | `ProfileViewModel.onSaveClick()` |
| `UseCase` | `suspend` function that returns `Response`, when it finishes | `SaveProfileUseCase.invoke() Success` or `SaveProfileUseCase.invoke() Error: 422` |
| `UseCase` | function that returns `Flow<PagingData<T>>`, with the first page | `GetOrdersUseCase.invoke()` |
| `UseCase` | function that returns `PagingFlowWithMeta`, when it is called | `GetOrdersUseCase.invoke()` |

Not logged: `getUiState`, `getSideEffect` and view model methods with `showSnackbar`, `showSnackBar` or `onPassword` in
the name, other results of use cases, exceptions, and everything with `@NotLoggable`:

```kotlin
import com.urlaunched.android.logger.annotations.NotLoggable

class SignInUseCase(private val repository: AuthRepository) {
    @NotLoggable
    suspend operator fun invoke(email: String, password: String) = repository.signIn(email, password)
}
```

The paging source and the navigation wrappers of `common` write to the same log without the aspect: the page number with
the number of items, and the route of a screen when it starts and stops.

## ktlint rules

With the [ktlint Gradle plugin](https://github.com/JLLeitschuh/ktlint-gradle):

```groovy
plugins {
    id 'org.jlleitschuh.gradle.ktlint'
}

ktlint {
    version.set("1.8.0")
}

dependencies {
    ktlintRuleset "com.github.urlaunched-com.android-core:ktlintrules:$urlAndroidCoreVersion"
}
```

| Rule id | What it checks |
| --- | --- |
| `ktlintrules:usecase-naming-rule` | classes in a package that ends with `.domain.usecases` end with `UseCase` |
| `ktlintrules:usecase-constructor-rule` | a constructor parameter of a use case type has the name of the type |
| `ktlintrules:usecase-call-rule` | a use case is called as `useCase()`, not `useCase.invoke()` |
| `ktlintrules:notloggablerule` | `invoke` with an email, password, phone, birth date, post index or device id has `@NotLoggable` |
| `ktlintrules:composable-access-modifier-rule` | previews are private, composables in a `features` package are not public, except screens |
| `ktlintrules:composable-modifier-missing-rule` | a composable has a `Modifier` parameter |
| `ktlintrules:data-access-modifier-rule` | classes and interfaces in a `data` package are not public |
| `ktlintrules:forbidenhardcodevalues` | no hardcoded strings, `dp` and `px` in composables |
| `ktlintrules:forbidennavigationimports` | `composable` and `bottomSheet` of navigation graphs come from `common`, in the module `:app` from AndroidX |
| `ktlintrules:localizableresourses` | `core.localization.R` is imported as `LocalizableResources` |

Suppress a rule with its id: `@Suppress("ktlint:ktlintrules:notloggablerule")`.

## Development

JDK 21 and the Android SDK are needed.

| Command | What it does |
| --- | --- |
| `./gradlew assembleRelease` | builds the Android modules |
| `./gradlew test -x testDebugUnitTest` | unit tests of all modules |
| `./gradlew ktlintCheck` | code style, `ktlintFormat` fixes most of it |
| `./verifyApiCompatibility.sh` | compares the public API with the files in `api/` |
| `./exportApi.sh` | updates these files |
| `./publishLocal.sh` | publishes all artifacts to the local Maven repository with the version `LOCAL` |

The settings that all modules share are in the convention plugins of `build-logic`.

[CI](.github/workflows/ci.yml) runs the same checks for every pull request.

To try a change in an app, run `./publishLocal.sh`, add `mavenLocal()` to the repositories of the app and set the
version to `LOCAL`.

### Public API

Each module keeps its public API in `<module>/api/*.api`, written by the
[ABI validation](https://kotlinlang.org/docs/gradle-binary-compatibility-validation.html) of the Kotlin Gradle plugin. When a change touches the
public API, run `./exportApi.sh` and commit the changed files with the code: the diff shows the reviewer what apps will
notice.

How to read the diff:

- A new parameter with a default value looks like a removed function. Apps compile from source, so it is safe for them
  when the parameter is added after the existing ones.
- Parameter names are not in the files, but renaming one breaks calls with named arguments.
- `inline` functions with `reified` types are not in the files either: `toNavArgString`, `fromNavArgString` and
  `createDataStoreSerializer` in `common`, `executeSocketCallback` in `network`, `read` in `remoteconfig`,
  `synchronize`, `synchronizeRelated` and `getUpdatesFlow` in `synchronizer-core`. Check them by hand.
- `ComposableSingletons$...` classes are generated by the Compose compiler and are not API.

## Versioning

From 1.0.0 the library follows [Semantic Versioning](https://semver.org). Changes are listed in
[CHANGELOG.md](CHANGELOG.md).

A change is breaking and waits for the next major version when an app has to change its code or its setup to take the
update:

- a public declaration, an artifact or a ktlint rule id is removed or renamed;
- a parameter is added without a default value, removed, renamed or moved;
- a type or a default value changes so that the old call does not compile or does something else;
- minSdk goes up.

Not breaking: a new declaration, a new last parameter with a default value, a fix of behavior that was wrong, a newer
version of a dependency, of Kotlin or of compileSdk. The changelog names a new Kotlin version and compileSdk, because an
app can have to update its own tools for them. Apps are always recompiled against the new version, so only source
compatibility is promised, not binary compatibility.

What is replaced is marked `@Deprecated` with the replacement and lives until the next major version.

Experimental parts, which an app can use only with an opt-in, now the [purchases](#purchases), may change in any 1.x
version.

## Release

1. Move the entries of `Unreleased` in `CHANGELOG.md` to the new version with its date, set the version in the
   installation example above and merge it to `dev`.
2. Check that CI is green on that commit of `dev`.
3. Ask JitPack for that commit before the tag, because a published tag is not moved when its build fails. Open
   `https://jitpack.io/com/github/urlaunched-com/android-core/common/<commit>/common-<commit>.pom` with the first 10
   characters of the commit and wait until it answers. The build log is at
   `https://jitpack.io/com/github/urlaunched-com/android-core/<commit>/build.log`.
4. Create a GitHub release with a new tag on that commit. The tag is the version, without `v`: `1.0.0`.
5. Open `https://jitpack.io/#urlaunched-com/android-core/<version>`: JitPack builds the version on the first request.
   Check that the build log lists all artifacts.

## License

[Apache License 2.0](LICENSE)
