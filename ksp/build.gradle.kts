plugins {
    `publishing-convention`
    `kotlin-jvm-convention`
}

dependencies {
    implementation(libs.kotlinpoet.ksp)
    implementation(libs.ksp.symbol.processing.api)
}

publishing.publications.register<MavenPublication>("main") {
    from(components["kotlin"])
}
