# Pyrlyn Installer Kit

**Apache-2.0 licensed source; publication on hold until the Maven Central namespace and exact CI are confirmed.**

A small JVM build-time library that renders verified, standalone CLI installer and uninstaller
scripts. The generated scripts do not download Gradle, Java, Maven, the renderer or additional
product dependencies at installation time.

A consumer supplies validated product metadata, calls `render`, and places the eight UTF-8
artifacts in its own release or website. The generator does not install, execute, download,
publish or write files. It does not accept arbitrary shell snippets.

Planned coordinate: `io.github.pyrlyn:installer-kit:0.1.0` (not published).

```kotlin
import io.github.pyrlyn.installer.*

val spec = ProductSpec(
    slug = "sample-tool",
    displayName = "Sample Tool",
    repository = GitHubRepository("example-org", "example-project"),
    targets = ReleaseTargets("darwin-arm64", "linux-x86_64", "windows-x64"),
)
val artifacts = InstallerKit.render(spec)
val callerCommands = InstallerKit.installCommands(spec)
```

The artifact filenames are `install.sh`, `uninstall.sh`, `install.ps1`, `uninstall.ps1`,
`install-windows.ps1`, `uninstall-windows.ps1`, `install-windows.bat` and `uninstall-windows.bat`.
PowerShell bootstrap scripts fetch the matching implementation from the configured GitHub
repository/ref; the consumer publishes those files together under `scripts/`.

Supported released binaries: macOS Apple Silicon, Linux x86-64 and Windows x86-64.
The release must provide exact `<slug>-<tag>-<target>.tar.gz` archives with the regular
executable as `<slug>-<tag>-<target>/<slug>[.exe]`. POSIX checks the release SHA256SUMS;
Windows checks GitHub release metadata size/digest. Each target suffix is explicitly configured.

```sh
mise run check
mise exec -- python scripts/test-fixtures.py build/generated-fixtures --posix --windows --require-fish
mise run ci:check
```

The combined fixture command above requires Bash, Fish and pwsh. On native Windows run
`mise exec -- python scripts/test-fixtures.py build/generated-fixtures --windows --powershell powershell.exe`.
On macOS use `--posix` for the installed native POSIX shells. The Linux gate requires Fish.

The source proof compares all eight rendered RTOK scripts byte-for-byte to the reviewed RTOK
implementation, then tests the generated scripts against fake release downloads in temporary
homes. A separate neutral product tests different names, owner/repo, target labels, and paths.
PowerShell tests do not touch the registry; Linux pwsh checks do not replace Windows testing.

See [documentation](docs/home.md) for the contract, provenance, and integration limits.

Licensed under [Apache License 2.0](LICENSE).
