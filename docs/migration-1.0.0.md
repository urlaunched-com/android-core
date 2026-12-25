# Migration to 1.0.0

What an app that comes from `0.0.103` or `0.0.104` has to do. All other changes are in the [changelog](../CHANGELOG.md).

## 1. Tools of the app

| Tool | Minimum | The library is built with |
| --- | --- | --- |
| compileSdk | 37.1 | 37.1 |
| Android Gradle plugin | 9.1.0 | 9.5.3 |
| Gradle | what the Android Gradle plugin asks for | 9.9.4 |
| Kotlin | 2.4 | 2.5.0 |
| JDK that runs Gradle | 17, with `snapshottesting` 21 | 21 |

compileSdk and the Android Gradle plugin are limits of AndroidX: Compose 1.13.1 and Core 1.20.0 stop the build with
`requires libraries and applications that depend on it to compile against version 37.1`. minSdk stays 26, targetSdk does
not matter.

```groovy
android {
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
}
```

With the Android Gradle plugin 9:

- Kotlin is built in: remove the plugin `org.jetbrains.kotlin.android`, move `kotlinOptions` to
  `kotlin { compilerOptions { } }`.
- Unit tests exist only for the debug variant. If the app runs `testReleaseUnitTest`, add this to `gradle.properties`:

  ```properties
  android.onlyEnableUnitTestForTheTestedBuildType=false
  ```

## 2. Hilt with Kotlin 2.5

Hilt 2.61 can not read classes of Kotlin 2.5.0 and stops with an error about the version of the metadata. Give its
processor the newer reader:

```groovy
dependencies {
    ksp "com.google.dagger:hilt-compiler:2.61"
    ksp "org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0"
}
```

With kapt use `kapt` instead of `ksp`.

## 3. Logger

The Ibotta plugin does not work with the Android Gradle plugin 9. The library has its own plugin now.

```diff
 buildscript {
     dependencies {
-        classpath "com.ibotta:plugin:1.4.1"
+        classpath "com.github.urlaunched-com.android-core:logger-plugin:$urlAndroidCoreVersion"
     }
 }
```

JitPack has to be in the `repositories` of the same `buildscript` block. If the plugin is applied in a convention
plugin of `buildSrc` or an included build, the artifact goes to the `dependencies` of that build as `implementation`.

In the module:

```diff
-project.afterEvaluate {
-    if (gradle.startParameter.taskNames.any { it.contains("Release") }) {
-        plugins.apply("com.ibotta.gradle.aop")
-    }
-}
+apply plugin: "com.urlaunched.android.logger"
```

- Apply it in the build file itself. In `afterEvaluate` it is too late, and the build says so.
- The condition on the task name is not needed: only the build type `release` is woven.
- An error of the weaver fails the build. The old plugin only wrote it to a file, and the app was built without the log.
- `releaseImplementation "org.aspectj:aspectjweaver:..."` is not needed anymore, it comes with `loger-aspect`.

A `suspend` use case that finishes without a suspension, for example with an answer from the memory, is logged too.

## 4. Bottom sheets in the navigation (not necessary)

`NavGraphBuilder.bottomSheet` of `common` works with the navigator of Accompanist as before and with the one of
`androidx.compose.material:material-navigation`, which has replaced it. Accompanist has no new versions, so an app can
change when it wants:

```diff
-implementation "com.google.accompanist:accompanist-navigation-material:0.36.0"
+implementation "androidx.compose.material:material-navigation:1.13.1"
```

```diff
-import com.google.accompanist.navigation.material.ModalBottomSheetLayout
-import com.google.accompanist.navigation.material.rememberBottomSheetNavigator
+import androidx.compose.material.navigation.ModalBottomSheetLayout
+import androidx.compose.material.navigation.rememberBottomSheetNavigator
```

`@OptIn(ExperimentalMaterialNavigationApi::class)` goes away.

## 5. Bluetooth

`ble` uses Kable 0.46, the artifact is `com.juul.kable:kable-core` now:

- `BleScanner.scanDevices` returns `Flow<PlatformAdvertisement>`, before it was `AndroidAdvertisement`;
- `Filter.Service` takes a `kotlin.uuid.Uuid`: `Filter.Service(Uuid.parse("..."))` instead of `uuidFrom("...")`.

## 6. Snapshot tests

`snapshottesting` uses Paparazzi 2.0.0-alpha06, the first version that works with compileSdk 36 and newer.

- Set the plugin `app.cash.paparazzi` to exactly `2.0.0-alpha06`.
- Run Gradle on JDK 21, locally and on CI.
- Add `app.cash.paparazzi.reportType=native` to `gradle.properties`. Without it a failed comparison ends with
  `Invalid HTML tag: 'details'` instead of the report when the configuration cache is on.
- Record all snapshots again with `recordPaparazziDebug`, or with `recordPaparazziRelease` when the property from step 1
  switches on the release unit tests, and look at the difference: apps on 1.3.5 get
  new images, because the renderer is a newer Android. The tests run with the targetSdk of the module, before it was always 34.

## 7. ktlint rules

`ktlintrules` is built for ktlint 1.8.0:

```groovy
ktlint {
    version.set("1.8.0")
}
```

`ktlintrules:composable-access-modifier-rule` reports a preview without a modifier now. Before, only `internal` and
`public` were reported, although a preview without a modifier is public.

## 8. DataStore

**EVERY DATA STORE WITH `createDataStoreSerializer` NEEDS A `corruptionHandler`. WITHOUT IT A BROKEN FILE IS AN EXCEPTION
FOR EVERYBODY WHO READS OR UPDATES THE DATA, AND IT COMES BACK AT EVERY START OF THE APP.**

```kotlin
private val Context.dataStore by dataStore(
    fileName = DATA_STORE_NAME,
    serializer = createDataStoreSerializer(defaultValue),
    corruptionHandler = ReplaceFileCorruptionHandler { defaultValue }
)
```

Before, the serializer answered with the default value, and nobody noticed that the saved data was lost. In the handler the
app can log it first. The handler gets a `CorruptionException` for text that is not JSON, for JSON that does not fit the
model and for an empty file. A file that does not exist yet is not an error, the default value is used.

## 9. Changed names and types

"Compiler" says whether the compiler stops at the old call. **Look for the calls with "no" yourself: the app builds, and it
behaves or looks different.**

| Old | New | Compiler |
| --- | --- | --- |
| `hasDestinationInStack(route)`: only the current destination and its parent graphs | the same call: the whole back stack. For the old answer `currentDestination?.hierarchy?.any { it.route == route } == true` | **no** |
| `reduceButtonInteractionSource`, `increaseButtonInteractionSource` of `BaseCounter` belonged to the other button | each belongs to its own button, swap them if you did it to correct this | **no** |
| `ProgressBarContainer` with `progressContent`: 75 % black | 65 % black, for the old look `containerColor = Color.Black.copy(alpha = 0.75f)`. Snapshots change | **no** |
| Text fields always had the space `errorSpacer` below them | only together with an error, a helper text or a counter, a field without them is 2 dp lower. Snapshots change | **no** |
| `createDataStoreSerializer(default)` answered with the default value for a broken file | `CorruptionException`, see [DataStore](#8-datastore) | **no** |
| `image.toCdnPublicImagePresentationModel(cdnConfig)` | `image.toCdnImagePresentationModel(cdnConfig)`, **an image of `privateBucket` is `Private` now**, before it got a public link | yes, but not the other result |
| `DateTimeFormatter.formatLocalDateTime(value, style)` | `DateTimeFormatter.formatLocalDateTimeAsDate(value, style)` | yes |
| `0.25f.toPercent()`, `25.toPercent()` | `0.25f.fractionToPercent()`, `25.percentToFraction()` | yes |
| `response.data = newData` | `response = Response.Success(newData)` or `response.map { newData }` | yes |
| `executeRequestNullable { api.delete(id) }` | `executeRequest { api.delete(id) }`, the API method returns `Response<Unit>` | yes |
| `DownloadState.Downloading(progress)` | `DownloadState.Downloading(progress, total)`, `total` in KB or null | nothing to do, a call with one argument still compiles |
| `fetchAndActivate(onSuccess, onError: () -> Unit)` | `onError: (Exception) -> Unit`, a lambda `{ }` stays as it is | only for a function that is passed on |
| `IntentHelper.openLink(...)` and the others returned nothing | `true` when an app was opened | only where the type `Unit` is written |
| `counterIcon = { ... }` of the counters | `reduceIcon = { ... }, increaseIcon = { ... }` | yes |
| `import com.urlaunched.andorid.cdn.domain...` | `import com.urlaunched.android.cdn.domain...` | yes |
| `import com.urlaunched.android.synchonizer.model...` | `import com.urlaunched.android.synchronizer.model...` | yes |
| `ModelSynchronizer.updateModel.emit(model)` | `ModelSynchronizer.emitUpdate(model)`, also `emitDelete`, `emitCancelDelete` | yes |
| `DataType.Data(data, createdAt)` | `DataType.Data(data, createdAt, id)` | yes |
| `currencyJson` | `CurrencyUtil.getSymbolForIsoCode("USD")` | yes |
| `StateController`, `Internal...Scrollbar` except `InternalColumnScrollbar` | `RowScrollbar`, `LazyColumnScrollbar` and so on | yes |
| `ImageGalleryCustomThumbnailPreview`, `TutorialUtils` | removed, no replacement | yes |

## 10. Purchases

The module is new inside, and most of its functions have changed.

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
