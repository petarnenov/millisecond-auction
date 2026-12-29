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

// The tests and the house match command start the installed runner as a process; it stays off every
// class path of the API.
val runnerLibraries = project(":bot-runner").layout.buildDirectory.dir("install/bot-runner/lib")

tasks.test {
    dependsOn(":bot-runner:installDist")
    inputs
        .files(runnerLibraries)
        .withPropertyName("botRunnerLibraries")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty(
        "botRunner.lib",
        runnerLibraries
            .get()
            .asFile.absolutePath,
    )
}

val houseMatchLogs = layout.buildDirectory.dir("house-match")

tasks.register<JavaExec>("playHouseMatch") {
    group = "application"
    description = "Plays a seeded match between the house bots and prints its event log"
    dependsOn(":bot-runner:installDist")
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "io.github.petarnenov.millisecondauction.api.configuration.match.HouseMatchApplication"
    systemProperty(
        "botRunner.lib",
        runnerLibraries
            .get()
            .asFile.absolutePath,
    )
    systemProperty("logback.configurationFile", "logback-house-match.xml")
    val logDirectory = houseMatchLogs.get().asFile
    systemProperty("houseMatch.logDirectory", logDirectory.absolutePath)
    doFirst { logDirectory.mkdirs() }
}

dependencies {
    implementation(project(":engine"))
    implementation(project(":runner-protocol"))
    runtimeOnly(libs.arguslog.micronaut)
    runtimeOnly(libs.micronaut.serde.jackson)
    runtimeOnly(libs.logback.classic)
}
