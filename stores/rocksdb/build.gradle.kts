plugins {
    `publishing-convention`
    `kotlin-multiplatform-with-android-convention`
}

kotlin {
    android {
        namespace = "io.github.lamba92.kotlin.document.store.stores.rocksdb"
        enableCoreLibraryDesugaring = true
    }

    jvm()

    mingwX64 {
        binaries.all {
            linkerOpts("-lrpcrt4")
        }
    }

    linuxX64()
    linuxArm64()

    macosArm64()

    iosArm64()
    iosSimulatorArm64()

    watchosArm64()
    watchosSimulatorArm64()

    tvosArm64()
    tvosSimulatorArm64()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            dependencies {
                api(projects.core)
                api(libs.rocksdb.multiplatform)
            }
        }

        commonTest {
            dependencies {
                implementation(projects.tests)
            }
        }

        jvmTest {
            dependencies {
                runtimeOnly(libs.junit.jupiter.engine)
                implementation(libs.junit.jupiter.api)
                implementation(kotlin("test-junit5"))
            }
        }

        val nativeDesktopTest =
            create("nativeDesktopTest") {
                dependsOn(commonTest.get())
            }

        mingwTest {
            dependsOn(nativeDesktopTest)
        }

        linuxTest {
            dependsOn(nativeDesktopTest)
        }

        macosTest {
            dependsOn(nativeDesktopTest)
        }

        val appleMobileTest =
            create("appleMobileTest") {
                dependsOn(commonTest.get())
            }
        iosTest {
            dependsOn(appleMobileTest)
        }
        watchosTest {
            dependsOn(appleMobileTest)
        }
        tvosTest {
            dependsOn(appleMobileTest)
        }

        val commonJvmMain =
            create("commonJvmMain") {
                dependsOn(commonMain.get())
            }
        androidMain {
            dependsOn(commonJvmMain)
        }
        jvmMain {
            dependsOn(commonJvmMain)
        }

        val commonJvmTest =
            create("commonJvmTest") {
                dependsOn(commonTest.get())
            }

        jvmTest {
            dependsOn(commonJvmTest)
        }

        androidDeviceTest {
            dependencies {
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.core)
                implementation(libs.android.test.junit)
            }
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
