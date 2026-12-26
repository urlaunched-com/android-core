package com.urlaunched.android.purchase.models.domain

/**
 * Marks the purchase module as experimental: it is tested only with made-up answers of Google Play and not with a real
 * payment yet. After the first real payments it can change in any 1.x version, an app that uses it then has to change its
 * code.
 *
 * The repository and the use cases have this annotation, nothing can be bought without them. The models and
 * `PurchaseError` can change in the same way but do not have it, so that a screen that only shows a product does not have
 * to opt in too.
 *
 * To use the module, add `@OptIn(ExperimentalPurchaseApi::class)` to the class or function that does it, or opt in for a
 * whole Gradle module with the compiler argument
 * `-opt-in=com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi`.
 */
@RequiresOptIn(
    message = "The purchase module is experimental: it is not tested with a real payment yet and can change in any " +
        "1.x version. Test it with a licence test account before the release of the app, the README has a checklist. " +
        "To opt in, add @OptIn(ExperimentalPurchaseApi::class) or the compiler argument " +
        "-opt-in=com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi",
    level = RequiresOptIn.Level.ERROR
)
@Retention(AnnotationRetention.BINARY)
annotation class ExperimentalPurchaseApi