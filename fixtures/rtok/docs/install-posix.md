---
title: "Install RTOK on macOS and Linux"
tags:
  - rtok
  - guide
---

# Install RTOK on macOS and Linux

The shell installer supports Apple Silicon macOS and x86-64 Linux. No administrator
account is required. It selects the matching archive from the latest stable [GitHub release](https://github.com/pyrlyn/rtok/releases),
limits the download size, verifies the SHA-256 checksum, and installs only the executable.
Only run the command if you trust the RTOK repository and its installer.

```sh
curl -fsSL https://rtok.dev/install.sh | bash
```

Use the direct GitHub source if the website is unavailable:

```sh
curl -fsSL https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/install.sh | bash
```

The installer places the binary at `$HOME/.local/share/rtok/bin/rtok`. It records
the script-owned installation and updates the relevant supported shell startup files
with an idempotent PATH entry. Each successfully changed startup file is printed as
`Automatically configured PATH in: <absolute path>`. An equal or older release, an
existing managed entry, a refused file or a failed write is not reported as a change.

A piped child installer cannot change the PATH of its parent shell. You do not need to
close this terminal: after a successful install, append the binary directory in your
current Bash, Zsh or POSIX sh session, without sourcing your startup files:

```sh
case ":${PATH:-}:" in *":$HOME/.local/share/rtok/bin:"*) ;; *) export PATH="${PATH:+$PATH:}$HOME/.local/share/rtok/bin";; esac
command -v rtok
rtok --version
```

For fish, use this in the current session (no persistent universal variable changes):

```fish
contains -- "$HOME/.local/share/rtok/bin" $PATH; or set -gx PATH $PATH "$HOME/.local/share/rtok/bin"
command -s rtok
rtok --version
```

Or install and activate from the same command in Bash, Zsh or POSIX sh:

```sh
bash -o pipefail -c 'curl -fsSL https://rtok.dev/install.sh | bash' && test -x "$HOME/.local/share/rtok/bin/rtok" && case ":${PATH:-}:" in *":$HOME/.local/share/rtok/bin:"*) ;; *) export PATH="${PATH:+$PATH:}$HOME/.local/share/rtok/bin";; esac
```

In fish:

```fish
if bash -o pipefail -c 'curl -fsSL https://rtok.dev/install.sh | bash'; and test -x "$HOME/.local/share/rtok/bin/rtok"; contains -- "$HOME/.local/share/rtok/bin" $PATH; or set -gx PATH $PATH "$HOME/.local/share/rtok/bin"; end
```

These commands append only a missing directory and retain existing PATH priority.
The parent changes PATH only after a successful download/installer command and executable
check. Even if an equal release is already installed and no file changed, the installer
prints current-session activation guidance when RTOK does not resolve on PATH.
A custom Zsh `ZDOTDIR` may require adding the directory manually. You can always
invoke `"$HOME/.local/share/rtok/bin/rtok" --version` directly.
If another `rtok` installation is already found on PATH, this installer refuses to
replace or shadow it; use that package manager or installer to upgrade it.

The normal installer prompts before replacing an existing owned installation with
a newer release; for a deliberate noninteractive update use:

```sh
curl -fsSL https://rtok.dev/install.sh | bash -s -- --yes
```

## Uninstall

```sh
curl -fsSL https://rtok.dev/uninstall.sh | bash
```

Direct source: `curl -fsSL https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/uninstall.sh | bash`.
The uninstaller verifies the ownership record, removes only the matching script-installed binary
and managed PATH entries, and preserves other files and personal data/config (including `~/.rtok`).
Open a new terminal and run `command -v rtok` to detect any remaining installations. An existing
Homebrew, mise, npm, or native package installation must be removed separately through its own manager.
Repeated uninstall is safe; an unexpected or changed binary is not removed.
