---
title: Using Installer Kit
tags:
  - installer-kit
  - guide
---

# Using Installer Kit

After the package is published, depend on the exact Maven version at build time.
For a source checkout use the JVM build directly. The [readme](../readme.md) shows the typed API.

Provide the executable/archive slug, human-readable label, GitHub owner/repository, three
distinct release target suffixes, and optionally a simple ref and product-controlled HTTPS
hostname. Install locations are fixed by the contract; product-specific custom paths are not
currently supported. A product with fewer or different supported target formats must not
claim support for them through this initial renderer.

Write the returned artifact values to a staging directory under consumer control, preserving
UTF-8 bytes and making POSIX scripts executable when packaging. Publish the matching
PowerShell implementation at its configured source ref. Do not fetch mutable templates at
end-user install time or invoke the renderer in a package-manager post-install hook.

Existing script ownership must be preserved across migration: compare generated files and
run real consumer fixtures before replacing an installed release workflow. For RTOK, the
baseline is the reviewed source revision listed in [provenance](publication.md). Runa and
Ketch have different path/version/self-install contracts and are not automatically compatible.

Run the caller commands for the actual shell; no terminal restart is required after using
the guarded POSIX/Fish command or direct PowerShell bootstrap. CMD needs its parent activation
step. Package managers remain responsible for their own paths and do not get extra hidden
profile writes from this kit.
