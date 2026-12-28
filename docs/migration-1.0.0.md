# Migration to 1.0.0

What an app that comes from `0.0.103` or `0.0.104` has to do. All other changes are in the [changelog](../CHANGELOG.md).

The artifacts `pdf` and `player` are removed. If the app uses them, copy their code from
[0.0.104](https://github.com/urlaunched-com/android-core/tree/0.0.104).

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

- Modules are compiled with the declared versions, before with the newer ones of the runtime classpath. Code that used more
  than it declared stops with `Unresolved reference` or `Cannot access class`: declare the version that the code uses, the
  module with the class, and the Firebase BoM in every module that uses Firebase.
- `kotlin-kapt` is `com.android.legacy-kapt` with the version of the Android Gradle plugin.
- `applicationVariants` is gone, use `androidComponents.onVariants`.
- JVM modules need `jvmTarget` when Gradle runs on JDK 21: `kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }`.
- Two modules with the same `namespace` are an error.
- A file in `consumerProguardFiles` that does not exist is an error, but only in the release build.

Other plugins have to be new enough too:

| Plugin | Version | With an old one |
| --- | --- | --- |
| `com.google.firebase.firebase-perf` | 2.x | the build stops |
| `com.github.triplet.play` | 4.x | the build stops |
| `com.jraska.module.graph.assertion` | 2.9.1 | the build stops |
| `org.jlleitschuh.gradle.ktlint` | 15.0.1 | **nothing stops: version 12 is green and checks almost no Android code** |

For ktlint compare the number of checked source sets before and after:

```shell
./gradlew ktlintCheck --rerun-tasks --console=plain | grep -c 'SourceSetCheck$'
```

In the code of the app:

- Kotlin 2.5 does not accept `Json.decodeFromString(json)` in a generic function that only casts the result to `T`. Write the
  type: `Json.decodeFromString<T>(json)`.
- `com.composables:core` 1.49.9 has no `com.composeunstyled.Text` anymore, use the `Text` of Material 3.

### Order of the steps

The debug app builds after each step. An app without the logger can merge each of them alone.

1. Gradle, the Android Gradle plugin, Kotlin, the plugins above, Hilt. The library stays at the old version. With the
   logger the release build works again only after step 3, merge these three together then.
2. The library and the versions that the app shares with it: coroutines, OkHttp, Retrofit, Coil, Paging, Firebase, Compose.
   Correct the calls of [section 9](#9-changed-names-and-types), first look for those the compiler does not show.
3. The [logger](#3-logger). Build the release with R8, not only the debug app.
4. [Snapshots](#6-snapshot-tests), in a commit that has nothing but the images.
5. The [rules for ktlint](#7-ktlint-rules) with `ktlintFormat`, in a commit of its own, it changes many files.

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

JitPack has to be in the `repositories` of the same `buildscript` block. This is enough too when Groovy scripts in
`buildSrc/src/main/groovy` apply the plugin with `plugins { id 'com.urlaunched.android.logger' }`. For convention plugins
in Kotlin or in an included build the artifact should go to the `dependencies` of that build as `implementation`, this was
not tried.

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
- Fewer use cases are woven than before: only `suspend` functions and those that return a `Flow` or a
  `PagingFlowWithMeta`. The others were woven too, but nothing was written for them.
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
- **First record all snapshots with the old tools** and commit them. The comparison lets 0.1 % of an image pass, so older
  changes of the app are hidden there and would look like changes of the renderer.
- Then record them with the new tools: `recordPaparazziDebug`, or `recordPaparazziRelease` when the property from step 1
  switches on the release unit tests. The tests run with the targetSdk of the module, before it was always 34.

What changes when an app comes from Paparazzi 2.0.0-alpha02, and is not a fault of the app:

- The screen behind a dialog is darkened by 60 %, before by 65 %.
- A bottom sheet of Material 3 has its dark layer and round corners, before they were missing.
- The first button of a sheet or a dialog can have the grey circle of the focus. After a tap on a device it does not.
- **Images with `RenderingMode.V_SCROLL` are cut earlier**: the renderer adds only half of the height that it added before.
  Look at the lowest part of each of them. If something is missing there, give the test a higher device **and**
  `RenderingMode.NORMAL`: `deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 4000)`. The higher device alone does not
  help, with `V_SCROLL` the content is cut at the same place and a dark area follows.
- Under content that is shorter than a `V_SCROLL` image there can be a dark strip.
- Most other images differ by one or two steps of colour, which nobody sees.

## 7. ktlint rules

`ktlintrules` is built for ktlint 1.8.0:

```groovy
ktlint {
    version.set("1.8.0")
}
```

Raise both in the same step. When the app has one version for all artifacts of the library, give `ktlintrules` a version of
its own until then.

ktlint 1.8.0 has new rules of its own, most reports are about `function-signature`. `ktlintFormat` corrects them.

`ktlintrules:composable-access-modifier-rule` reports a preview without a modifier now. Before, only `internal` and
`public` were reported, although a preview without a modifier is public.

`ktlintrules:forbidennavigationimports` also reports `androidx.compose.material.navigation.bottomSheet` outside the module
`:app`, before only the one of Accompanist. `ktlintFormat` replaces it with `bottomSheet` of `common`. In `:app` it is the
other way round: `ktlintFormat` replaces `bottomSheet` of `common` with the one of AndroidX, before with the one of
Accompanist.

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
| `image.toCdnPublicImagePresentationModel(cdnConfig)` | `image.toCdnImagePresentationModel(cdnConfig)`, **an image of `privateBucket` is `Private` now**, before it got a public link. An app that uses `CdnImagePresentationModel.Public` as a type needs `as? CdnImagePresentationModel.Public`. Find out first whether the server sends images of the private bucket: with `as?` they disappear, and `UrlImage` shows its error for a `Private`, see [below the table](#images-of-the-private-bucket) | yes, but not the other result |
| `extractImageFromCachesOrDownloadFile` returned the file in the cache of Coil | a temporary copy, delete it after use | **no** |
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
| `tempattachments`: a bitmap was always uploaded as JPEG with the declared type | PNG and WebP for `image/png` and `image/webp`, everything else as JPEG with the type `image/jpeg` | **no** |
| `tempattachments`: a wrong link in the upload of a `File`, or a content link without access, was an exception | `Response.Error` | **no** |
| `ImageGalleryCustomThumbnailPreview`, `TutorialUtils` | removed, no replacement | yes |

### Images of the private bucket

`link` of `CdnImagePresentationModel.Private` is not the image, it is the endpoint of the server that creates the signed
link. Ask for the signed link first and give it to `UrlImage` as text:

```kotlin
val image = domainModel.toCdnImagePresentationModel(cdnConfig)
if (image is CdnImagePresentationModel.Private) {
    when (val response = getCdnFileLinkUseCase(image.toDownloadableCdnModel())) {
        is Response.Success -> imageLink = response.data
        is Response.Error -> showError(response.error)
    }
}
```

```kotlin
UrlImage(model = imageLink)
```

`UrlImage` can not resize such an image. A signed link is valid for a limited time, so do not store it.

## 10. Purchases

The module is new inside, and most of its functions have changed. It is experimental: it is not tested with a real
payment yet and can change in any 1.x version. Before the release of the app go through the
[checklist](../README.md#checklist-for-the-first-app).

1. Opt in, without it the code that uses the repository or a use case does not compile. In the build file of each Gradle
   module that uses them:

   ```groovy
   kotlin {
       compilerOptions {
           optIn.add("com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi")
       }
   }
   ```

   or `@OptIn(ExperimentalPurchaseApi::class)` on the class or function.
2. Create `PurchaseRepositoryImpl(context)` once for the whole app and remove the calls of `billingSetup`.
3. Collect `GetOnPurchaseCompletedUseCase` in a scope that lives as long as the process and send
   `purchase.purchaseToken` to the server. Before, a success was the token itself.
4. Call `RefreshPurchasesUseCase` each time the app comes to the front. It takes the place of looking for purchases
   with `isAcknowledged == false`.
5. Let the server acknowledge the purchases. For a one-time product that can be bought again call
   `ConsumePurchaseUseCase` after the server has granted it, without it the user cannot buy the product a second time.
6. Call `MakePurchaseUseCase` in a coroutine and handle `Response.Error` there. To replace a subscription, give
   `oldProductId = purchase.productIds.first()` next to the old token.
7. Compare `error.purchaseError` with `PurchaseError.USER_CANCELLED` instead of `UserCancelError`.
