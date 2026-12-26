import org.gradle.api.tasks.SourceTask

plugins {
    `kotlin-dsl`
    alias(libs.plugins.ktlint)
}

ktlint {
    ktlintVersion = "2.0.0"
}

tasks
    .withType<SourceTask>()
    .matching { it.name.startsWith("lintKotlin") || it.name.startsWith("formatKotlin") }
    .configureEach {
        exclude {
            it.file.invariantSeparatorsPath.contains("/build/") ||
                it.file.invariantSeparatorsPath.contains("/generated/")
        }
    }

dependencies {
    api(libs.kotlin.gradle.plugin)
    api(libs.kotlin.serialization.plugin)
    api(libs.ktlint.gradle)
    api(libs.dokka.gradle.plugin)
    api(libs.android.gradle.plugin)
    api(libs.android.kotlin.multiplatform.library.plugin)
}
