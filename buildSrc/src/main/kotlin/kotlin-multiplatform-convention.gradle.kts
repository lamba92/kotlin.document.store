@file:OptIn(ExperimentalPathApi::class)

import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeHostTest
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.absolutePathString
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively

plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("org.jetbrains.dokka")
    id("ktlint-convention")
    id("versions")
}

kotlin {
    jvmToolchain(21)
    explicitApi()
    compilerOptions {
        optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
        optIn.add("io.github.lamba92.kotlin.document.store.core.InternalSelectorApi")
    }
    targets.withType<KotlinJvmTarget>().configureEach {
        compilerOptions {
            optIn.add("kotlin.io.path.ExperimentalPathApi")
        }
    }
    targets.withType<KotlinNativeTarget>().configureEach {
        compilerOptions {
            optIn.add("kotlinx.cinterop.ExperimentalForeignApi")
        }
    }
}

tasks {

    val testDbPath =
        layout.buildDirectory
            .file("test-databases")
            .get()
            .asPath
    withType<Test> {
        val namedTestDbPath =
            testDbPath
                .resolve(name)
                .createDirectories()
        doFirst { namedTestDbPath.deleteRecursively() }
        environment("DB_PATH", namedTestDbPath.absolutePathString())
        useJUnitPlatform()
        systemProperty("jna.debug_load", "true")
        systemProperty("jna.debug_load.jna", "true")
        testLogging {
            exceptionFormat = TestExceptionFormat.FULL
            showStandardStreams = true
            showCauses = true
            showExceptions = true
            showStackTraces = true
        }
    }
    withType<KotlinNativeHostTest> {
        val namedTestDbPath =
            testDbPath
                .resolve(name)
                .createDirectories()
        doFirst { namedTestDbPath.deleteRecursively() }
        environment("DB_PATH", namedTestDbPath.absolutePathString())
        testLogging {
            exceptionFormat = TestExceptionFormat.FULL
            showStandardStreams = true
            showCauses = true
            showExceptions = true
            showStackTraces = true
        }
    }
}
