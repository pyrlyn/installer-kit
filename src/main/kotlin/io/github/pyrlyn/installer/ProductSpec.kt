package io.github.pyrlyn.installer

import java.util.Locale

/** GitHub-hosted release layout. The bootstrap fetches scripts from this explicit ref. */
public data class GitHubRepository(
    public val owner: String,
    public val name: String,
    public val bootstrapRef: String = "main",
) {
    init {
        require(owner.length in 1..39 && OWNER.matches(owner)) { "Invalid GitHub owner" }
        require(name.length in 1..100 && REF.matches(name) && validRef(name)) { "Invalid GitHub repository name" }
        require(bootstrapRef.length in 1..100 && REF.matches(bootstrapRef) && validRef(bootstrapRef)) {
            "The bootstrap ref must be a simple branch or tag name"
        }
    }
}

/** Asset suffixes for the supported executable formats; none changes the real architecture checks. */
public data class ReleaseTargets(
    public val macosArm64: String,
    public val linuxX64: String,
    public val windowsX64: String,
) {
    init {
        val targets = listOf(macosArm64, linuxX64, windowsX64)
        require(targets.all { it.length in 1..48 && REF.matches(it) && !it.contains("..") && !it.endsWith('.') }) {
            "Invalid archive target suffix"
        }
        require(targets.map { it.lowercase(Locale.ROOT) }.distinct().size == targets.size) {
            "Archive target suffixes must be distinct"
        }
    }
}

/**
 * Inputs are deliberately limited to validated metadata; arbitrary commands, paths, URLs, and shell code
 * are not part of the interface. Install locations and ownership rules are defined by the kit.
 *
 * [slug] names the executable, archive prefix, and POSIX managed install directory.
 * [bootstrapHost] is an optional product-controlled HTTPS hostname serving fixed bootstrap paths.
 */
public data class ProductSpec(
    public val slug: String,
    public val displayName: String,
    public val repository: GitHubRepository,
    public val targets: ReleaseTargets,
    public val windowsDirectory: String = displayName,
    public val bootstrapHost: String? = null,
) {
    init {
        require(slug.length in 1..32 && SLUG.matches(slug) && safeWindowsName(slug)) { "Invalid executable slug" }
        require(displayName.length in 1..64 && LABEL.matches(displayName) && displayName == displayName.trim()) {
            "Invalid display name"
        }
        require(
            windowsDirectory.length in 1..64 && LABEL.matches(windowsDirectory) &&
                windowsDirectory == windowsDirectory.trim() && safeWindowsName(windowsDirectory),
        ) { "Invalid Windows install directory" }
        require(bootstrapHost == null || validHostname(bootstrapHost)) { "Invalid bootstrap hostname" }
    }
}

private val SLUG = Regex("[a-z][a-z0-9]*(?:-[a-z0-9]+)*")
private val OWNER = Regex("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")
private val REF = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")
private val LABEL = Regex("[A-Za-z0-9][A-Za-z0-9 -]*")
private val HOST_LABEL = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")

private fun safeWindowsName(value: String): Boolean =
    !Regex("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]").matches(value.uppercase(Locale.ROOT))

private fun validRef(value: String): Boolean =
    !value.contains("..") && !value.endsWith('.') && !value.endsWith(".lock") && !value.endsWith(".git")

private fun validHostname(value: String): Boolean {
    val labels = value.split('.')
    return value.length in 3..253 && labels.size >= 2 &&
        labels.all(HOST_LABEL::matches) && labels.last().any(Char::isLetter)
}
