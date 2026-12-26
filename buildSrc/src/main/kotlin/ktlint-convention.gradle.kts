import org.gradle.api.tasks.SourceTask

plugins {
    id("io.github.usefulness.ktlint-gradle-plugin")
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
