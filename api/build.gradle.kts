plugins {
    alias(libs.plugins.micronaut.application)
}

application {
    mainClass = "io.github.petarnenov.millisecondauction.api.Application"
}

micronaut {
    version = libs.versions.micronaut.platform
    runtime("netty")
    testRuntime("junit5")
    processing {
        annotations("io.github.petarnenov.millisecondauction.api.*")
    }
}

dependencies {
    implementation(project(":engine"))
    runtimeOnly(libs.arguslog.micronaut)
    runtimeOnly(libs.micronaut.serde.jackson)
    runtimeOnly(libs.logback.classic)
}
