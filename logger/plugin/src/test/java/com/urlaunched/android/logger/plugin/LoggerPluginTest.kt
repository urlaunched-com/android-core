package com.urlaunched.android.logger.plugin

import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LoggerPluginTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `woven classes write to the log`() {
        val app = TestApp(folder.root)
        val arguments = arrayOf("testReleaseUnitTest", "--configuration-cache")

        assertEquals(TaskOutcome.SUCCESS, app.gradle(*arguments).build().task(":testReleaseUnitTest")?.outcome)

        val secondBuild = app.gradle(*arguments).build()
        assertTrue(secondBuild.output, secondBuild.output.contains("Reusing configuration cache"))
        assertEquals(TaskOutcome.UP_TO_DATE, secondBuild.task(":weaveReleaseLogger")?.outcome)
    }

    @Test
    fun `woven classes write to the log with the old Android plugin and kapt`() {
        val app = TestApp(folder.root, TestApp.Setup.OldWithKapt)

        val build = app.gradle("testReleaseUnitTest").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":testReleaseUnitTest")?.outcome)
    }

    @Test
    fun `debug classes are not woven`() {
        val app = TestApp(folder.root)

        val build = app.gradle("assembleDebug", "--dry-run").build()

        assertTrue(build.output, build.output.contains(":compileDebugKotlin"))
        assertTrue(build.output, !build.output.contains(":weave"))
    }

    @Test
    fun `error of the weaver fails the build`() {
        val app = TestApp(folder.root)
        app.writeBuildFile(aspect = "releaseImplementation project(':aspect')")
        folder.root.resolve("settings.gradle").appendText("\ninclude ':aspect'")
        app.write(
            "aspect/build.gradle",
            """
            apply plugin: 'java-library'
            dependencies { api 'org.aspectj:aspectjweaver:1.9.27' }
            """
        )
        app.write(
            "aspect/src/main/java/com/urlaunched/android/logger/aspect/KotlinAspect.java",
            """
            package com.urlaunched.android.logger.aspect;

            @org.aspectj.lang.annotation.Aspect
            public class KotlinAspect {
                @org.aspectj.lang.annotation.Before("execution(not a pointcut")
                public void log() {}
            }
            """
        )

        val output = app.gradle("weaveReleaseLogger").buildAndFail().output

        assertTrue(output, output.contains("AspectJ could not weave the logger"))
    }

    @Test
    fun `other modules see the top level functions of a woven module`() {
        val app = TestApp(folder.root)
        app.write("src/main/java/app/TopLevel.kt", "package app\n\nfun topLevel() = 1")
        app.addModule("user", dependencies = "implementation project(':')")
        app.write("user/src/main/java/user/User.kt", "package user\n\nval used = app.topLevel()")

        val build = app.gradle(":user:compileReleaseKotlin").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":weaveReleaseLogger")?.outcome)
    }

    @Test
    fun `weaving does not close AspectJ for the modules woven at the same time`() {
        val app = TestApp(folder.root)
        // Reads a file of AspectJ from the cache of the process, as the weaver of another module does
        folder.root.resolve("build.gradle").appendText(
            """

            afterEvaluate {
                tasks.named("weaveReleaseLogger") {
                    def messages = null
                    doFirst {
                        def aspectj = aspectjClasspath.files.find { it.name.startsWith("aspectjtools") }
                        def file = "org/aspectj/org/eclipse/jdt/internal/compiler/problem/messages.properties"
                        def connection = new URL("jar:" + aspectj.toURI() + "!/" + file).openConnection()
                        connection.useCaches = true
                        messages = connection.inputStream
                    }
                    doLast { assert messages.text.contains("=") }
                }
            }
            """.trimIndent()
        )

        val build = app.gradle("weaveReleaseLogger").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":weaveReleaseLogger")?.outcome)
    }

    @Test
    fun `module without classes is built`() {
        val app = TestApp(folder.root)
        app.addModule("resources", applyLogger = "apply plugin: 'com.urlaunched.android.logger'")

        val build = app.gradle(":resources:assembleRelease").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":resources:weaveReleaseLogger")?.outcome)
    }

    @Test
    fun `plugin applied too late fails with an explanation`() {
        val app = TestApp(folder.root)
        app.writeBuildFile(applyLogger = "afterEvaluate { apply plugin: 'com.urlaunched.android.logger' }")

        val output = app.gradle("help").buildAndFail().output

        assertTrue(output, output.contains("The logger plugin is applied too late in root project 'test-app'"))
    }

    @Test
    fun `missing aspect fails with an explanation`() {
        val app = TestApp(folder.root)
        app.writeBuildFile(aspect = "")

        val output = app.gradle("weaveReleaseLogger").buildAndFail().output

        assertTrue(output, output.contains("The logger aspect is not in the compile classpath"))
    }

    @Test
    fun `missing annotations fail with an explanation`() {
        val app = TestApp(folder.root)
        app.writeBuildFile(annotations = "")

        val output = app.gradle("weaveReleaseLogger").buildAndFail().output

        assertTrue(output, output.contains("The annotations of the logger are not in the compile classpath"))
    }

    @Test
    fun `module without Android fails with an explanation`() {
        val app = TestApp(folder.root)
        app.write(
            "build.gradle",
            """
            buildscript {
                repositories {
                    maven { url = uri("${System.getProperty("test.repository")}") }
                    google()
                    mavenCentral()
                }
                dependencies {
                    classpath "com.android.tools.build:gradle:${System.getProperty("test.androidPlugin")}"
                    classpath "${TestApp.GROUP}:logger-plugin:LOCAL"
                }
            }

            apply plugin: 'java-library'
            apply plugin: 'com.urlaunched.android.logger'
            """
        )

        val output = app.gradle("help").buildAndFail().output

        assertTrue(output, output.contains("The logger plugin works only in Android modules"))
    }
}