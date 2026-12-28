description = "Isolated process that executes bot strategies"

dependencies {
    implementation(libs.graalvm.polyglot)
    runtimeOnly(libs.graalvm.js.community)
}

tasks.withType<Test>().configureEach {
    // The sandbox tests exhaust the allocation limit of concurrent calls.
    maxHeapSize = "2g"
}
