plugins {
    application
}

description = "Isolated process that executes bot strategies"

application {
    mainClass = "io.github.petarnenov.millisecondauction.botrunner.BotRunnerApplication"
    applicationDefaultJvmArgs =
        listOf("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
}

dependencies {
    implementation(project(":runner-protocol"))
    implementation(libs.graalvm.polyglot)
    runtimeOnly(libs.graalvm.js.community)
}

tasks.withType<Test>().configureEach {
    // The sandbox tests exhaust the allocation limit of concurrent calls.
    maxHeapSize = "2g"
}
