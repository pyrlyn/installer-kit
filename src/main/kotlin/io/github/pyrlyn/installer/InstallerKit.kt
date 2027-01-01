package io.github.pyrlyn.installer

import java.util.Locale

/** Files a consumer can publish; no generator runtime is required by the installer. */
public enum class InstallerFile(public val fileName: String, public val posixExecutable: Boolean = false) {
    POSIX_INSTALL("install.sh", true),
    POSIX_UNINSTALL("uninstall.sh", true),
    POWERSHELL_BOOTSTRAP("install.ps1"),
    POWERSHELL_UNINSTALL_BOOTSTRAP("uninstall.ps1"),
    WINDOWS_INSTALLER("install-windows.ps1"),
    WINDOWS_UNINSTALLER("uninstall-windows.ps1"),
    CMD_INSTALLER("install-windows.bat"),
    CMD_UNINSTALLER("uninstall-windows.bat"),
}

/** Exact UTF-8 content; consumers choose where to write or publish it. */
public data class InstallerArtifact(public val file: InstallerFile, public val content: String)

/** Commands to paste into the caller, not evaluated by the library or its child installer. */
public data class SessionCommands(
    public val posix: String,
    public val fish: String,
    public val powershell: String,
    public val cmd: String,
)

/** Commands for the caller's shell after choosing an installation method. */
public data class InstallCommands(
    public val posix: String,
    public val fish: String,
    public val powershell: String,
    public val cmd: String,
)

/**
 * Pure build-time rendering (apart from loading bundled resources). No subprocesses, network calls,
 * filesystem writes, credentials, installer execution, or Maven access occur here.
 */
public object InstallerKit {
    public fun render(spec: ProductSpec): List<InstallerArtifact> {
        val values = values(spec)
        val commands = sessions(values)
        val substitutions = values + mapOf(
            "POSIX_ACTIVATE" to commands.posix,
            "FISH_ACTIVATE" to commands.fish,
            "POWERSHELL_ACTIVATE" to commands.powershell,
            "CMD_ACTIVATE" to commands.cmd,
        )
        return InstallerFile.entries.map {
            InstallerArtifact(it, interpolate(resource("/installers/${it.fileName}.template"), substitutions))
        }
    }

    /** Idempotent caller-side PATH commands; use only after a successful, verified installation. */
    public fun sessionCommands(spec: ProductSpec): SessionCommands = sessions(values(spec))

    /**
     * The POSIX wrappers change the caller's PATH only after the installer pipeline succeeds and its
     * executable is present. The PowerShell bootstrap can update that process itself; CMD cannot.
     */
    public fun installCommands(spec: ProductSpec): InstallCommands {
        val commands = sessionCommands(spec)
        val script = bootstrapUrl(spec, "install.sh")
        val psScript = bootstrapUrl(spec, "install.ps1")
        val download = "bash -o pipefail -c 'curl -fsSL $script | bash'"
        val executable = "test -x \"\$HOME/.local/share/${spec.slug}/bin/${spec.slug}\""
        return InstallCommands(
            posix = "$download && $executable && ${commands.posix}",
            fish = "if $download; and $executable; ${commands.fish}; end",
            powershell = "irm $psScript | iex",
            cmd = "install-windows.bat -AddToPath && (${commands.cmd})",
        )
    }

    private fun bootstrapUrl(spec: ProductSpec, file: String): String =
        spec.bootstrapHost?.let { "https://$it/$file" }
            ?: "https://raw.githubusercontent.com/${spec.repository.owner}/${spec.repository.name}/${spec.repository.bootstrapRef}/scripts/$file"

    private fun values(spec: ProductSpec): Map<String, String> = mapOf(
        "SLUG" to spec.slug,
        "DISPLAY" to spec.displayName,
        "OWNER" to spec.repository.owner,
        "REPO" to spec.repository.name,
        "REF" to spec.repository.bootstrapRef,
        "WINDOWS_DIR" to spec.windowsDirectory,
        "ENV_PREFIX" to spec.slug.replace('-', '_').uppercase(Locale.ROOT),
        "PS_STEM" to spec.slug.split('-').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) },
        "MACOS_ARM64" to spec.targets.macosArm64,
        "LINUX_X64" to spec.targets.linuxX64,
        "WINDOWS_X64" to spec.targets.windowsX64,
    )

    private fun sessions(values: Map<String, String>): SessionCommands {
        val names = listOf("posix_activate", "fish_activate", "powershell_activate", "cmd_activate")
        val commands = names.map { interpolate(resource("/session/$it.template"), values) }
        return SessionCommands(commands[0], commands[1], commands[2], commands[3])
    }

    private fun resource(path: String): String =
        requireNotNull(InstallerKit::class.java.getResourceAsStream(path)) { "Missing installer resource: $path" }
            .use { it.readBytes().decodeToString() }

    private val marker = Regex("@@([A-Z][A-Z0-9_]*)@@")

    private fun interpolate(template: String, values: Map<String, String>): String {
        // Replacement is a single pass, not successive textual substitutions.
        val rendered = marker.replace(template) { match ->
            requireNotNull(values[match.groupValues[1]]) { "Unknown installer template marker" }
        }
        check(!rendered.contains("@@")) { "Unexpanded installer template marker" }
        return rendered
    }
}
