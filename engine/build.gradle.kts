import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

description = "Pure Java auction rules"

val verifyEnginePurity =
    tasks.register("verifyEnginePurity") {
        description = "Fails when the engine depends on anything, or its tests on Micronaut, another module or a local file."
        group = "verification"

        fun dependenciesOf(root: ResolvedComponentResult): Set<ResolvedComponentResult> {
            val found = linkedSetOf(root)
            val unvisited = ArrayDeque(found)
            while (unvisited.isNotEmpty()) {
                unvisited
                    .removeFirst()
                    .dependencies
                    .filterIsInstance<ResolvedDependencyResult>()
                    .map { it.selected }
                    .filter(found::add)
                    .forEach(unvisited::add)
            }
            return found - root
        }

        // A platform appears only in the component graph, a local file only among the artifacts.
        fun componentsOf(vararg classpaths: Provider<Configuration>) =
            classpaths.flatMap { classpath ->
                listOf(
                    classpath.flatMap { it.incoming.resolutionResult.rootComponent }.map { root ->
                        dependenciesOf(root).map { it.id }
                    },
                    classpath.flatMap { it.incoming.artifacts.resolvedArtifacts }.map { artifacts ->
                        artifacts.map { it.id.componentIdentifier }
                    },
                )
            }

        fun isForbiddenInTests(component: ComponentIdentifier) =
            component !is ModuleComponentIdentifier || component.group.startsWith("io.micronaut")

        val production =
            componentsOf(
                configurations.compileClasspath,
                configurations.runtimeClasspath,
                configurations.annotationProcessor,
            )
        val tests =
            componentsOf(
                configurations.testCompileClasspath,
                configurations.testRuntimeClasspath,
                configurations.testAnnotationProcessor,
            )
        doLast {
            val forbidden =
                production.flatMap { it.get() } + tests.flatMap { it.get() }.filter { isForbiddenInTests(it) }
            if (forbidden.isNotEmpty()) {
                val names = forbidden.map { it.displayName }.distinct()
                throw GradleException("The auction engine must stay pure Java, but depends on: $names")
            }
        }
    }

tasks.check {
    dependsOn(verifyEnginePurity)
}

tasks.test {
    useJUnitPlatform { excludeTags("performance") }
}

tasks.register<Test>("performanceTest") {
    description = "Measures the time in which the engine resolves a default match."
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
