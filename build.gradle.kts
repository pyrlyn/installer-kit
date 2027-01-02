import java.util.Properties

plugins {
    kotlin("jvm") version "2.4.21"
    id("com.vanniktech.maven.publish") version "0.37.0"
}

group = providers.gradleProperty("GROUP").get()
version = providers.gradleProperty("VERSION_NAME").get()

kotlin {
    explicitApi()
    jvmToolchain(21)
}

// This standalone contract verifier is not a framework-discovered unit test.
// Keep it in its own source set and run it as a mandatory part of check.
val contractProof by sourceSets.creating {
    val mainOutput = sourceSets.main.get().output
    compileClasspath += mainOutput
    runtimeClasspath += mainOutput
}
configurations[contractProof.implementationConfigurationName]
    .extendsFrom(configurations.implementation.get())
configurations[contractProof.runtimeOnlyConfigurationName]
    .extendsFrom(configurations.runtimeOnly.get())

// Source-only verification. Do not run installers on the host during rendering.
val proveRenderer by tasks.registering(JavaExec::class) {
    dependsOn(tasks.named(contractProof.classesTaskName))
    classpath = contractProof.runtimeClasspath
    mainClass.set("io.github.pyrlyn.installer.ContractProof")
    args(projectDir.absolutePath, layout.buildDirectory.dir("generated-fixtures").get().asFile.absolutePath)
}

tasks.named("check") {
    dependsOn(proveRenderer)
}

// Vanniktech 0.37.0 can enable automatic release via a separately selected
// helper task, not just publishAndReleaseToMavenCentral or a Gradle property.
// Reject unsafe/incomplete task graphs before *any* publish or prepare action.
val publicationApproved = providers.gradleProperty("installerKitPublicationApproved")
val signingEnabled = providers.gradleProperty("signAllPublications")
val automaticRelease = providers.gradleProperty("mavenCentralAutomaticPublishing")
val legacyAutomaticRelease = providers.gradleProperty("SONATYPE_AUTOMATIC_RELEASE")
val sourcePublication = providers.fileContents(layout.projectDirectory.file("gradle.properties")).asText.map { content ->
    Properties().apply { load(content.reader()) }
}
val forbiddenCentralTasks = setOf(
    "publishAndReleaseToMavenCentral",
    "enableAutomaticMavenCentralPublishing",
    "dropMavenCentralDeployment",
)
val stageTasks = setOf(
    "publishToMavenCentral",
    "prepareMavenCentralPublishing",
    "publishAllPublicationsToMavenCentralRepository",
    "publishMavenPublicationToMavenCentralRepository",
    "signMavenPublication",
)

// A task-graph listener is not invoked on a configuration-cache hit. Reject
// explicit publication requests before constructing the graph, and ensure no
// indirect publication task may execute with a cached configuration either.
fun requiresUncachedPublication(taskName: String): Boolean =
    taskName.startsWith("publish", ignoreCase = true) ||
        taskName.startsWith("sign", ignoreCase = true) ||
        taskName == "prepareMavenCentralPublishing" ||
        taskName == "enableAutomaticMavenCentralPublishing" ||
        taskName == "dropMavenCentralDeployment"

val publicationCacheRequested = gradle.startParameter.isConfigurationCacheRequested
val publicationCacheFailure = "Central publication preflight: configuration cache is forbidden for publication."
check(!publicationCacheRequested ||
    gradle.startParameter.taskNames.none { requiresUncachedPublication(it.substringAfterLast(':')) }) {
    publicationCacheFailure
}

tasks.matching { requiresUncachedPublication(it.name) }.configureEach {
    notCompatibleWithConfigurationCache("Publication requires a fresh, reviewed task graph.")
    if (publicationCacheRequested) {
        // Gradle's best-effort warning mode can retain incompatible task state.
        // Keep an unconditional rejection in the task action as a second barrier.
        doFirst {
            error("Central publication preflight: configuration cache is forbidden for publication.")
        }
    }
}

gradle.taskGraph.whenReady {
    val selected = allTasks.map { it.name }.toSet()
    check(selected.none { it in forbiddenCentralTasks }) {
        "Central publication preflight: automatic release and deployment drop tasks are forbidden."
    }
    check(!publicationCacheRequested || selected.none { requiresUncachedPublication(it) }) {
        publicationCacheFailure
    }
    val central = selected.any {
        it == "publishToMavenCentral" || it == "prepareMavenCentralPublishing" ||
            it.endsWith("ToMavenCentralRepository")
    }
    if (central) {
        val requested = gradle.startParameter.taskNames
        check(requested == listOf("publishToMavenCentral") || requested == listOf(":publishToMavenCentral")) {
            "Central publication preflight: select only the exact publishToMavenCentral task."
        }
    }
    if (central || selected.any { it.startsWith("publish", ignoreCase = true) }) {
        check(publicationApproved.orNull == "true") {
            "Central publication preflight: explicit reviewed staging approval is required."
        }
        check(signingEnabled.orNull == "true") {
            "Central publication preflight: explicit publication signing is required."
        }
        check(automaticRelease.orNull == "false" &&
            (legacyAutomaticRelease.orNull == null || legacyAutomaticRelease.orNull == "false")) {
            "Central publication preflight: automatic release flags must be false."
        }
        val declared = sourcePublication.get()
        val releaseVersion = providers.gradleProperty("VERSION_NAME").orNull
        check(releaseVersion != null &&
            releaseVersion.matches(Regex("""[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9]+(?:[.-][A-Za-z0-9]+)*)?""")) &&
            !releaseVersion.endsWith("SNAPSHOT", ignoreCase = true) &&
            releaseVersion == declared.getProperty("VERSION_NAME") &&
            providers.gradleProperty("GROUP").orNull == declared.getProperty("GROUP") &&
            providers.gradleProperty("POM_ARTIFACT_ID").orNull == declared.getProperty("POM_ARTIFACT_ID")) {
            "Central publication preflight: use the source-declared non-SNAPSHOT publication coordinates."
        }
    }
    if (central) {
        check(selected.containsAll(stageTasks) && gradle.startParameter.excludedTaskNames.isEmpty()) {
            "Central publication preflight: the complete signed publication graph is required."
        }
    }
}

// Defense in depth: the helper tasks have their own explicit prohibition.
tasks.matching { it.name in forbiddenCentralTasks }.configureEach {
    doFirst {
        error("Central publication preflight: automatic release and deployment drop tasks are forbidden.")
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
