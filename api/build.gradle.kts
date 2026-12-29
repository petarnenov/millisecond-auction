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

tasks.withType<Test>().configureEach {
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

tasks.test {
    useJUnitPlatform { excludeTags("performance") }
}

tasks.register<Test>("performanceTest") {
    description = "Measures the latency of the live event stream."
    group = "verification"
    testClassesDirs =
        sourceSets.test
            .get()
            .output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("performance") }
    testLogging.showStandardStreams = true
    outputs.upToDateWhen { false }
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

tasks.named<JavaExec>("run") {
    dependsOn(":bot-runner:installDist")
    environment(
        "BOT_RUNNER_LIB",
        runnerLibraries
            .get()
            .asFile.absolutePath,
    )
}

dependencies {
    // Micronaut Data classes name its annotations, and javac warns when it cannot read them.
    compileOnly(libs.jackson.databind)
    annotationProcessor(libs.micronaut.data.processor)
    annotationProcessor(libs.micronaut.serde.processor)
    implementation(project(":engine"))
    implementation(project(":runner-protocol"))
    implementation(libs.micronaut.data.jdbc)
    implementation(libs.micronaut.management)
    implementation(libs.micronaut.serde.jackson)
    implementation(libs.micronaut.websocket)
    runtimeOnly(libs.micronaut.jdbc.hikari)
    runtimeOnly(libs.micronaut.flyway)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.micronaut.micrometer.core)
    testImplementation(libs.micronaut.http.client)
    testImplementation(libs.testcontainers.postgresql)
    runtimeOnly(libs.arguslog.micronaut)
    runtimeOnly(libs.logback.classic)
}
