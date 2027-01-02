import java.util.Properties
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.jvm.tasks.Jar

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
    "verifyPublicationArtifacts",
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
        check(providers.gradleProperty("installerKitExpectedManifestSha256").orNull
            ?.matches(Regex("[0-9a-f]{64}")) == true) {
            "Central publication preflight: reviewed artifact manifest SHA-256 is required."
        }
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

// The archives actually selected by the Maven publication carry the same exact
// license and provenance bytes. No generated docs or duplicate source files.
tasks.withType<Jar>().configureEach {
    from(rootProject.file("LICENSE")) { into("META-INF") }
    from(rootProject.file("NOTICE")) { into("META-INF") }
}

val verifyPublicationArtifacts by tasks.registering {
    group = "verification"
    description = "Build and verify Maven archives and emit an unsigned artifact hash manifest"
    val publication = publishing.publications.named<MavenPublication>("maven")
    dependsOn(publication.map { it.artifacts.map { artifact -> artifact.buildDependencies } })
    dependsOn("generatePomFileForMavenPublication", "generateMetadataFileForMavenPublication")
    doLast {
        val artifacts = publication.get().artifacts.toList()
        check(artifacts.size == 3 && artifacts.all { it.extension == "jar" } &&
            artifacts.map { it.classifier.orEmpty() }.toSet() == setOf("", "sources", "javadoc")) {
            "Expected exactly binary, sources and javadoc Maven JARs."
        }
        val expected = mapOf(
            "META-INF/LICENSE" to rootProject.file("LICENSE").readBytes(),
            "META-INF/NOTICE" to rootProject.file("NOTICE").readBytes(),
        )
        val manifest = sortedMapOf<String, String>()
        fun sha256(file: File): String = file.inputStream().use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        fun record(name: String, file: File) {
            check(file.isFile && file.length() > 0) { "Missing or empty publication artifact: $name" }
            check(manifest.put(name, sha256(file)) == null) { "Duplicate artifact name: $name" }
        }
        val prefix = "${publication.get().artifactId}-${publication.get().version}"
        for (artifact in artifacts) {
            ZipFile(artifact.file).use { zip ->
                val entries = zip.entries().toList()
                when (artifact.classifier.orEmpty()) {
                    "" -> check(entries.any { !it.isDirectory && it.name.endsWith(".class") }) {
                        "Binary JAR contains no compiled classes."
                    }
                    "sources" -> check(entries.any { !it.isDirectory &&
                        (it.name.endsWith(".kt") || it.name.endsWith(".java")) }) {
                        "Sources JAR contains no source files."
                    }
                }
                expected.forEach { (name, bytes) ->
                    val entry = entries.singleOrNull { it.name == name && !it.isDirectory }
                        ?: error("Missing or duplicate $name in ${artifact.file.name}")
                    check(zip.getInputStream(entry).use { it.readBytes() }.contentEquals(bytes)) {
                        "Incorrect $name in ${artifact.file.name}"
                    }
                }
            }
            val classifier = artifact.classifier?.takeIf { it.isNotEmpty() }?.let { "-$it" }.orEmpty()
            record("$prefix$classifier.jar", artifact.file)
        }
        val metadata = layout.buildDirectory.dir("publications/maven").get().asFile
        record("$prefix.pom", metadata.resolve("pom-default.xml"))
        record("$prefix.module", metadata.resolve("module.json"))
        val output = layout.buildDirectory.file("publication-proof/sha256sums").get().asFile
        output.parentFile.mkdirs()
        output.writeText(manifest.entries.joinToString("\n", postfix = "\n") { (name, hash) -> "$hash  $name" })
        providers.gradleProperty("installerKitExpectedManifestSha256").orNull?.let { expectedHash ->
            check(sha256(output) == expectedHash) {
                "Central publication preflight: artifact manifest changed since reviewed unsigned build."
            }
        }
    }
}

tasks.named("check") { dependsOn(verifyPublicationArtifacts) }
// Verify the exact unsigned publication bytes before the Central prepare task
// can register or upload a deployment. The signed stage alias remains alone.
tasks.matching { it.name == "prepareMavenCentralPublishing" }.configureEach {
    dependsOn(verifyPublicationArtifacts)
}
