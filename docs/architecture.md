---
title: Installer architecture and security contract
tags:
  - installer-kit
  - architecture
---

# Installer architecture and security contract

`ProductSpec`, `GitHubRepository` and `ReleaseTargets` own the typed metadata.
`InstallerKit.render` loads bundled UTF-8 templates, performs one strict replacement pass
and returns eight immutable artifact values in stable order. No arbitrary commands, quote
characters, interpolation, path traversal, newlines, unknown template markers or executable
hooks are accepted in metadata. The JVM layer needs only Kotlin/JDK; installers have no JVM
or Maven dependency. Template rendering makes no OS writes.

Release assets must be from the specified GitHub repository and a stable numeric tag.
The existing audited behaviors are preserved: verified checksum/size/architecture and
single regular archive member; user-scope dedicated directory; ownership marker and installed
hash; refusal to overwrite unrelated executables; confirmed update; atomic executable
replacement; managed PATH lines with success-only exact paths; uninstaller only removes
its own files and entries. Other files and user configuration are preserved.

On POSIX the fixed per-product location is `$HOME/.local/share/<slug>/bin`; on Windows
the Known Folder LocalApplicationData plus `Programs\<windowsDirectory>\bin`.
Custom install-directory overrides, arbitrary additional files, non-GitHub backends, other
architectures and installation through an executable's own "self install" command are
not covered by this first version. Products with different ownership contracts must not
silently switch to the kit.

A child process cannot change the invoking parent's environment. `sessionCommands` returns
explicit idempotent PATH commands for Bash/Zsh/POSIX sh, Fish, PowerShell and CMD.
`installCommands` returns compound caller commands, with POSIX pipeline failure checks and the
verified executable existence guard. Windows bootstrap updates its PowerShell process;
a CMD caller uses a guarded PATH append after launcher success. No unrelated profile
reloads, arbitrary evaluation of installer output, or forced PATH priority.

CI is test-only. Consumers choose and verify generated files before their own release.
