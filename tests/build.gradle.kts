@file:Suppress("OPT_IN_USAGE")

import com.google.devtools.ksp.gradle.KspAATask
import org.gradle.api.tasks.SourceTask
import org.gradle.jvm.tasks.Jar
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    `publishing-convention`
    `kotlin-multiplatform-with-android-convention`
    alias(libs.plugins.ksp)
}

kotlin {
    android {
        namespace = "io.github.lamba92.kotlin.document.store.tests"
    }

    jvm()
    js {
        browser()
    }

    mingwX64()

    linuxX64()
    linuxArm64()

    macosArm64()

    iosArm64()
    iosSimulatorArm64()

    watchosArm64()
    watchosSimulatorArm64()

    tvosArm64()
    tvosSimulatorArm64()

    wasmWasi {
        wasmtime()
    }
    wasmJs {
        browser()
        nodejs()
    }

    sourceSets {

        commonMain {
            kotlin.srcDir("build/generated/ksp/metadata/commonMain/kotlin")
            dependencies {
                api(projects.core)
                api(kotlin("test"))
                api(libs.kotlinx.coroutines.test)
                api(libs.kotlinx.io.core)
            }
        }

        jvmMain {
            dependencies {
                api(libs.junit.jupiter.api)
                api(kotlin("test-junit5"))
            }
        }

        androidMain {
            dependencies {
                api(libs.androidx.test.runner)
                api(libs.androidx.test.core)
                api(libs.android.test.junit)
            }
        }
    }
}

dependencies {
    kspCommonMainMetadata(projects.ksp)
}

tasks.withType<KotlinCompilationTask<*>> {
    dependsOn("kspCommonMainKotlinMetadata")
}
tasks.withType<SourceTask> {
    dependsOn("kspCommonMainKotlinMetadata")
}
tasks.withType<Jar> {
    dependsOn("kspCommonMainKotlinMetadata")
}
tasks.withType<KspAATask> {
    if (name != "kspCommonMainKotlinMetadata") dependsOn("kspCommonMainKotlinMetadata")
}
