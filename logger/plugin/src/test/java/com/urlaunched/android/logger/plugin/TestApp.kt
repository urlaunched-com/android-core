package com.urlaunched.android.logger.plugin

import org.gradle.testkit.runner.GradleRunner
import java.io.File

/** An Android module with a view model, a use case and a test that reads what they have logged. */
internal class TestApp(private val directory: File, private val setup: Setup = Setup.Current) {
    enum class Setup(val gradle: String?, val androidPlugin: String, val plugins: String, val android: String) {
        Current(
            gradle = null,
            androidPlugin = System.getProperty("test.androidPlugin"),
            plugins = "",
            android = "compileSdk { version = release(37) { minorApiLevel = 1 } }"
        ),
        OldWithKapt(
            gradle = "8.14",
            androidPlugin = "8.13.2",
            plugins = "apply plugin: 'org.jetbrains.kotlin.android'\napply plugin: 'org.jetbrains.kotlin.kapt'",
            android = "compileSdk 36\n" +
                "compileOptions { sourceCompatibility 17; targetCompatibility 17 }\n" +
                "kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }"
        )
    }

    private val generatedName = if (setup == Setup.OldWithKapt) "AutoValue_ItemName(\"name\").value()" else "\"name\""

    init {
        write("local.properties", "sdk.dir=${System.getenv("ANDROID_HOME")}")
        write(
            "gradle.properties",
            """
            android.useAndroidX=true
            android.onlyEnableUnitTestForTheTestedBuildType=false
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
                    maven {
                        url = uri("https://jitpack.io")
                        content { includeGroup("com.github.yalantis") }
                    }
                }
            }
            rootProject.name = "test-app"
            """
        )
        write("src/main/AndroidManifest.xml", "<manifest />")
        write(
            "src/main/java/app/Classes.kt",
            """
            package app

            import com.urlaunched.android.common.response.Response

            class ItemViewModel {
                fun onClick() = $generatedName
            }

            class GetItemUseCase {
                suspend operator fun invoke(): Response<String> = Response.Success("item")
            }
            """
        )
        if (setup == Setup.OldWithKapt) {
            write(
                "src/main/java/app/ItemName.kt",
                """
                package app

                @com.google.auto.value.AutoValue
                abstract class ItemName {
                    abstract fun value(): String
                }
                """
            )
        }
        write(
            "src/test/java/com/google/firebase/crashlytics/FirebaseCrashlytics.java",
            """
            package com.google.firebase.crashlytics;

            // Stands before the real class in the classpath
            public class FirebaseCrashlytics {
                public static final java.util.List<String> LOGS = new java.util.ArrayList<>();

                public static FirebaseCrashlytics getInstance() {
                    return new FirebaseCrashlytics();
                }

                public void log(String message) {
                    LOGS.add(message);
                }
            }
            """
        )
        write(
            "src/test/java/app/LogTest.kt",
            """
            package app

            import com.google.firebase.crashlytics.FirebaseCrashlytics
            import kotlinx.coroutines.runBlocking
            import org.junit.Assert.assertEquals
            import org.junit.Test

            class LogTest {
                @Test
                fun callsAreLogged() = runBlocking {
                    ItemViewModel().onClick()
                    GetItemUseCase()()

                    assertEquals(
                        listOf("Classes.onClick()", "Classes.invoke() Success"),
                        FirebaseCrashlytics.LOGS
                    )
                }
            }
            """
        )
        writeBuildFile()
    }

    fun writeBuildFile(
        applyLogger: String = "apply plugin: 'com.urlaunched.android.logger'",
        aspect: String = "releaseImplementation '$GROUP:loger-aspect:LOCAL'",
        annotations: String = "implementation '$GROUP:logger-annotations:LOCAL'"
    ) = write(
        "build.gradle",
        """
        buildscript {
            repositories {
                maven { url = uri("$repository") }
                google()
                mavenCentral()
            }
            dependencies {
                classpath "com.android.tools.build:gradle:${setup.androidPlugin}"
                classpath "org.jetbrains.kotlin:kotlin-gradle-plugin:${System.getProperty("test.kotlin")}"
                classpath "$GROUP:logger-plugin:LOCAL"
            }
        }

        apply plugin: 'com.android.library'
        ${setup.plugins}
        $applyLogger

        android {
            namespace 'app'
            ${setup.android}
            defaultConfig { minSdk 26 }
        }

        // The libraries ask for a newer Android plugin than the old one, this test is only about the classes
        tasks.configureEach { if (name.endsWith("AarMetadata") && ${setup != Setup.Current}) enabled = false }

        dependencies {
            implementation '$GROUP:common:LOCAL'
            $aspect
            $annotations
            testImplementation 'junit:junit:4.13.2'
            testImplementation 'org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0'
            if ("$setup" == "OldWithKapt") {
                compileOnly 'com.google.auto.value:auto-value-annotations:1.11.0'
                kapt 'com.google.auto.value:auto-value:1.11.0'
            }
        }
        """
    )

    /** An Android library next to the app, without sources. */
    fun addModule(name: String, applyLogger: String = "", dependencies: String = "") {
        directory.resolve("settings.gradle").appendText("\ninclude ':$name'")
        write("$name/src/main/AndroidManifest.xml", "<manifest />")
        write(
            "$name/build.gradle",
            """
            apply plugin: 'com.android.library'
            $applyLogger

            android {
                namespace '$name'
                ${setup.android}
                defaultConfig { minSdk 26 }
            }

            dependencies { $dependencies }
            """
        )
    }

    fun write(path: String, text: String) {
        directory.resolve(path).apply { parentFile.mkdirs() }.writeText(text.trimIndent())
    }

    fun gradle(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(directory)
        .withTestKitDir(File(System.getProperty("test.gradleHome")))
        .withArguments(*arguments, "--stacktrace", "--max-workers=2")
        .apply { setup.gradle?.let(::withGradleVersion) }

    companion object {
        const val GROUP = "com.github.urlaunched-com.android-core"
        private val repository = File(System.getProperty("test.repository")).toURI()
    }
}