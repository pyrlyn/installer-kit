package io.github.pyrlyn.installer

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/** Runs with only the JDK and Kotlin standard library; Gradle check calls this executable. */
internal object ContractProof {
    @JvmStatic
    fun main(args: Array<String>) {
        check(args.size == 2)
        val root = Path.of(args[0])
        val output = Path.of(args[1])
        val rtok = ProductSpec(
            "rtok", "RTOK", GitHubRepository("pyrlyn", "rtok"),
            ReleaseTargets("macosArm64", "linuxX64", "mingwX64"), bootstrapHost = "rtok.dev",
        )
        val neutral = ProductSpec(
            "sample-tool", "Sample Tool", GitHubRepository("example-org", "example-project", "v1.2.3"),
            ReleaseTargets("darwin-arm64", "linux-x86_64", "windows-x64"),
            windowsDirectory = "Sample Tool", bootstrapHost = "sample.example",
        )
        val baseline = Files.readAllLines(root.resolve("fixtures/rtok/sha256sums")).associate {
            val (hash, name) = it.split("  ", limit = 2)
            name to hash
        }
        val generated = InstallerKit.render(rtok)
        check(generated.size == 8 && generated == InstallerKit.render(rtok))
        check(generated.map { it.file.fileName }.toSet() == baseline.keys)
        for (artifact in generated) {
            val actual = MessageDigest.getInstance("SHA-256").digest(artifact.content.encodeToByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(actual == baseline[artifact.file.fileName]) { "RTOK compatibility changed: ${artifact.file.fileName}" }
        }
        check(InstallerKit.installCommands(rtok).posix in Files.readString(root.resolve("fixtures/rtok/docs/install-posix.md")))
        check(InstallerKit.installCommands(rtok).fish in Files.readString(root.resolve("fixtures/rtok/docs/install-posix.md")))
        val other = InstallerKit.render(neutral)
        check(other.size == 8 && other == InstallerKit.render(neutral))
        val allText = other.joinToString("\n") { it.content }
        check("rtok" !in allText.lowercase() && "pyrlyn/rtok" !in allText && "@@" !in allText)
        check("https://github.com/example-org/example-project" in allText)
        check("https://raw.githubusercontent.com/example-org/example-project/v1.2.3/scripts/" in allText)
        check("Programs\\Sample Tool\\bin" in allText)
        check("SAMPLE_TOOL_MANAGED_LINE" in allText && "Get-SampleToolTarget" in allText)
        check("darwin-arm64" in allText && "linux-x86_64" in allText && "windows-x64" in allText)
        val neutralCommands = InstallerKit.installCommands(neutral)
        check("https://sample.example/install.sh" in neutralCommands.posix)
        check("test -x" in neutralCommands.posix && "&&" in neutralCommands.posix)
        check("&& (" in neutralCommands.cmd)
        val defaultUrl = InstallerKit.installCommands(neutral.copy(bootstrapHost = null)).posix
        check("https://raw.githubusercontent.com/example-org/example-project/v1.2.3/scripts/install.sh" in defaultUrl)
        val invalid: List<() -> Any> = listOf(
            { rtok.copy(slug = "../bad") }, { rtok.copy(slug = "bad$(touch x)") },
            { rtok.copy(slug = "rtok;evil") }, { rtok.copy(slug = "con") },
            { rtok.copy(slug = "a--b") }, { rtok.copy(displayName = "Bad\"name") },
            { rtok.copy(displayName = "Bad%PATH%") }, { rtok.copy(windowsDirectory = "AUX") },
            { rtok.copy(windowsDirectory = "Name/escape") }, { rtok.copy(windowsDirectory = "Name ") },
            { rtok.copy(bootstrapHost = "evil.example/please") }, { rtok.copy(bootstrapHost = "127.0.0.1") },
            { rtok.copy(bootstrapHost = "evil.example:99") }, { rtok.copy(bootstrapHost = "a.example'") },
            { rtok.copy(repository = GitHubRepository("bad+owner", "rtok")) },
            { rtok.copy(repository = GitHubRepository("pyrlyn", "bad/name")) },
            { rtok.copy(repository = GitHubRepository("pyrlyn", "rtok", "../unsafe")) },
            { rtok.copy(repository = GitHubRepository("pyrlyn", "rtok", "x.lock")) },
            { rtok.copy(targets = ReleaseTargets("same", "SAME", "other")) },
            { rtok.copy(targets = ReleaseTargets("linux*", "other", "windows")) },
        )
        for (reject in invalid) check(runCatching(reject).exceptionOrNull() is IllegalArgumentException)
        for ((fixture, artifacts) in listOf("rtok" to generated, "neutral" to other)) {
            val dir = output.resolve(fixture).resolve("scripts")
            Files.createDirectories(dir)
            for (artifact in artifacts) {
                Files.writeString(dir.resolve(artifact.file.fileName), artifact.content)
            }
        }
        val commandsDir = output.resolve("neutral/commands")
        Files.createDirectories(commandsDir)
        Files.writeString(commandsDir.resolve("posix-install.sh"), neutralCommands.posix)
        Files.writeString(commandsDir.resolve("fish-install.fish"), neutralCommands.fish)
        println("All 8 RTOK artifact hashes byte-exact; deterministic neutral product, 20 unsafe inputs rejected.")
    }
}
