plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("ktlint-convention")
}

kotlin {
    jvm()
    js {
        browser()
        nodejs()
    }
    macosArm64()
    iosArm64()

    sourceSets {
        commonMain {
            dependencies {
                api(projects.core)
                api(libs.kotlinx.serialization.core)
            }
        }
    }
}
