package com.urlaunched.android.purchase.models.domain

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Compiles the code of an app against the published artifacts. All modules are in one build, a build takes long. */
class ExperimentalPurchaseApiTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `the purchase module needs an opt-in`() {
        writeProject()
        addModule("none", USAGE)
        addModule("withoutModels", REFRESH, artifacts = listOf("purchase-data", "purchase-domain"))
        addModule("annotation", "@OptIn($ANNOTATION::class)\n$USAGE")
        addModule("argument", USAGE, compilerOption = "freeCompilerArgs.add('-opt-in=$ANNOTATION')")
        addModule("gradleOption", USAGE, compilerOption = "optIn.add('$ANNOTATION')")
        addModule("models", MODELS)

        val build = gradle("compileReleaseKotlin", "--continue").buildAndFail()

        assertEquals(build.output, TaskOutcome.FAILED, build.outcomeOf("none"))
        assertEquals(build.output, USAGE.lines().filter { "UseCase" in it || "Repository" in it }, build.refused("none"))
        assertEquals(build.output, REFRESH.lines().filter { "Repository" in it }, build.refused("withoutModels"))
        listOf("annotation", "argument", "gradleOption", "models").forEach { module ->
            assertEquals(build.output, TaskOutcome.SUCCESS, build.outcomeOf(module))
        }
    }

    private fun BuildResult.outcomeOf(module: String) = task(":$module:compileReleaseKotlin")?.outcome

    /** The lines for which the compiler shows the message of the annotation. */
    private fun BuildResult.refused(module: String): List<String> {
        val errors = output.lines().filter { it.startsWith("e: ") && "/$module/" in it }
        errors.forEach { assertTrue(it, MESSAGE in it) }

        val source = source(module).readLines()
        return errors
            .map { error -> Regex("Usage\\.kt:(\\d+)").find(error)!!.groupValues[1].toInt() }
            .distinct()
            .sorted()
            .map { line -> source[line - 1] }
    }

    private fun gradle(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(folder.root)
        .withTestKitDir(File(System.getProperty("test.gradleHome")))
        .withArguments(*arguments, "--stacktrace", "--max-workers=2")

    private fun writeProject() {
        write("local.properties", "sdk.dir=${System.getenv("ANDROID_HOME")}")
        write(
            "gradle.properties",
            """
            android.useAndroidX=true
            org.gradle.jvmargs=-Xmx1536m
            systemProp.org.gradle.internal.repository.max.tentatives=9
            org.gradle.caching=false
            """
        )
        write(
            "settings.gradle",
            """
            dependencyResolutionManagement {
                repositories {
                    maven { url = uri("$repository") }
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "test-app"
            """
        )
        write(
            "build.gradle",
            """
            buildscript {
                repositories {
                    google()
                    mavenCentral()
                }
                dependencies {
                    classpath "com.android.tools.build:gradle:${System.getProperty("test.androidPlugin")}"
                    classpath "org.jetbrains.kotlin:kotlin-gradle-plugin:${System.getProperty("test.kotlin")}"
                }
            }
            """
        )
    }

    private fun addModule(
        name: String,
        code: String,
        artifacts: List<String> = listOf("purchase-data", "purchase-domain", "purchase-models-domain"),
        compilerOption: String = ""
    ) {
        folder.root.resolve("settings.gradle").appendText("\ninclude ':$name'")
        write("$name/src/main/AndroidManifest.xml", "<manifest />")
        source(name).apply { parentFile.mkdirs() }.writeText(code)
        write(
            "$name/build.gradle",
            """
            apply plugin: 'com.android.library'

            android {
                namespace 'app.$name'
                compileSdk { version = release(37) { minorApiLevel = 1 } }
                defaultConfig { minSdk 26 }
            }

            kotlin { compilerOptions { $compilerOption } }

            dependencies {
                ${(artifacts + "common").joinToString("\n") { "implementation '$GROUP:$it:LOCAL'" }}
            }
            """
        )
    }

    private fun source(module: String) = folder.root.resolve("$module/src/main/java/app/Usage.kt")

    private fun write(path: String, text: String) {
        folder.root.resolve(path).apply { parentFile.mkdirs() }.writeText(text.trimIndent())
    }

    private companion object {
        const val GROUP = "com.github.urlaunched-com.android-core"
        const val ANNOTATION = "com.urlaunched.android.purchase.models.domain.ExperimentalPurchaseApi"
        const val MESSAGE = "The purchase module is experimental: it is not tested with a real payment yet"

        const val DOMAIN = "com.urlaunched.android.purchase.domain"
        val repository = File(System.getProperty("test.repository")).toURI()

        val USAGE = """
            class Purchases(context: android.content.Context) {
                val repository: $DOMAIN.repository.PurchaseRepository
                    = com.urlaunched.android.purchase.data.repository.PurchaseRepositoryImpl(context)
                val setup = $DOMAIN.usecase.BillingSetupUseCase(repository)
                val products = $DOMAIN.usecase.GetProductsInfoUseCase(repository)
                val make = $DOMAIN.usecase.MakePurchaseUseCase(repository)
                val completed = $DOMAIN.usecase.GetOnPurchaseCompletedUseCase(repository)
                val refresh = $DOMAIN.usecase.RefreshPurchasesUseCase(repository)
                val owned = $DOMAIN.usecase.GetUserPurchasesUseCase(repository)
                val acknowledge = $DOMAIN.usecase.AcknowledgePurchaseUseCase(repository)
                val consume = $DOMAIN.usecase.ConsumePurchaseUseCase(repository)
            }
        """.trimIndent()

        val REFRESH = """
            suspend fun refresh(context: android.content.Context) {
                com.urlaunched.android.purchase.data.repository.PurchaseRepositoryImpl(context).refreshPurchases()
            }
        """.trimIndent()

        val MODELS = """
            import com.urlaunched.android.common.response.ErrorData
            import $DOMAIN.errors.PurchaseError
            import $DOMAIN.errors.purchaseError
            import com.urlaunched.android.purchase.models.domain.ProductDomainModel

            fun price(product: ProductDomainModel) = product.priceFormattedString
            fun isCancelled(error: ErrorData) = error.purchaseError == PurchaseError.USER_CANCELLED
        """.trimIndent()
    }
}