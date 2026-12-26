import org.gradle.internal.os.OperatingSystem
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmExtension
import kotlin.io.path.Path
import kotlin.io.path.readText

plugins {
    id("ktlint-convention")
    `maven-publish`
    signing
}

val kotlinPlugins =
    listOf(
        "org.jetbrains.kotlin.jvm",
        "org.jetbrains.kotlin.multiplatform",
    )

kotlinPlugins.forEach { kotlinPluginId ->
    plugins.withId(kotlinPluginId) {
        plugins.withId("org.jetbrains.dokka") {
            val javadocJar =
                tasks.register<Jar>("javadocJar") {
                    dependsOn("dokkaGeneratePublicationHtml")
                    archiveClassifier = "javadoc"
                    from("dokkaGeneratePublicationHtml")
                    destinationDirectory = layout.buildDirectory.dir("artifacts")
                }
            publishing {
                publications.withType<MavenPublication> {
                    artifact(javadocJar)
                }
            }
            if ("jvm" in kotlinPluginId) {
                val sourcesJar =
                    tasks.register<Jar>("sourcesJar") {
                        archiveClassifier = "sources"
                        from(
                            project
                                .the<KotlinJvmExtension>()
                                .sourceSets
                                .getByName("main")
                                .kotlin,
                        )
                        destinationDirectory = layout.buildDirectory.dir("artifacts")
                    }
                publishing {
                    publications.withType<MavenPublication> {
                        artifact(sourcesJar)
                    }
                }
            }
        }
    }
}

publishing {
    repositories {
        maven(rootProject.layout.buildDirectory.dir("mavenRepo")) {
            name = "test"
        }
    }
    publications.withType<MavenPublication> {
        artifactId = "kotlin-document-store-$artifactId"
        pom {
            name = "kotlin-document-store"
            description = "Kotlin Multiplatform NoSQL document storage"
            url = "https://github.com/lamba92/kotlin.document.store"
            licenses {
                license {
                    name = "Apache-2.0"
                    url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                }
            }
            developers {
                developer {
                    id = "lamba92"
                    name = "Lamberto Basti"
                    email = "basti.lamberto@gmail.com"
                }
            }
            scm {
                connection = "https://github.com/lamba92/kotlin.document.store.git"
                developerConnection = "https://github.com/lamba92/kotlin.document.store.git"
                url = "https://github.com/lamba92/kotlin.document.store.git"
            }
        }
    }
}

signing {
    val privateKey =
        System.getenv("SIGNING_PRIVATE_KEY")
            ?: providers
                .gradleProperty("central.signing.privateKeyPath")
                .orNull
                ?.let { Path(it).readText() }
            ?: return@signing
    val password =
        System.getenv("SIGNING_PASSWORD")
            ?: providers.gradleProperty("central.signing.privateKeyPassword").orNull
            ?: return@signing
    logger.lifecycle("Signing enabled")
    useInMemoryPgpKeys(privateKey, password)
    sign(publishing.publications)
}

tasks {

    // workaround https://github.com/gradle/gradle/issues/26091
    withType<PublishToMavenRepository> {
        dependsOn(withType<Sign>())
    }

    // In CI's per-OS check job each runner only publishes the artifacts it can build, so no
    // single runner is asked to build another platform's target. The Central Portal publish job
    // sets PUBLISH_ALL_PLATFORMS=true and runs on macOS — the one host that can build every
    // target — so it must emit all publications into the single aggregated deployment.
    if (isCi && System.getenv("PUBLISH_ALL_PLATFORMS") != "true") {

        val linuxNames = listOf("linux", "android", "jvm", "js", "kotlin", "metadata", "wasm")
        val windowsNames = listOf("mingw", "windows")
        val appleNames = listOf("macos", "ios", "watchos", "tvos")
        val currentOs: OperatingSystem = OperatingSystem.current()

        withType<AbstractPublishToMaven> {
            when {
                name.containsAny(linuxNames) -> onlyIf { currentOs.isLinux }
                name.containsAny(windowsNames) -> onlyIf { currentOs.isWindows }
                name.containsAny(appleNames) -> onlyIf { currentOs.isMacOsX }
            }
        }
    }
}

val isCi
    get() = System.getenv("CI") == "true"

fun String.containsAny(
    strings: List<String>,
    ignoreCase: Boolean = true,
): Boolean = strings.any { contains(it, ignoreCase) }
