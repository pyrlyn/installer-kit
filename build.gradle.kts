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

// Verified namespace and exact green review are prerequisites for a separately
// authorized manual staging operation. CI never supplies this acknowledgement.
// Automatic Central release is not part of this build's publication contract.
val publicationApproved = providers.gradleProperty("installerKitPublicationApproved")
val signingEnabled = providers.gradleProperty("signAllPublications")
val automaticRelease = providers.gradleProperty("mavenCentralAutomaticPublishing")
tasks.matching { it.name.startsWith("publish", ignoreCase = true) }.configureEach {
    doFirst {
        check(publicationApproved.orNull == "true") {
            "Verify namespace and exact green review before manually staging the publication."
        }
        check(signingEnabled.orNull == "true") { "Central publication must use signing." }
        check(automaticRelease.orNull != "true" && !name.contains("release", ignoreCase = true)) {
            "Automatic Maven Central release is forbidden; review the staged artifact separately."
        }
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
