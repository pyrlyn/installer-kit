---
title: Provenance and publication
tags:
  - installer-kit
  - reference
---

# Provenance and publication

The installer templates and RTOK compatibility fixtures originate from user-authorized
Pyrlyn RTOK source, base `84eecd54451b42114c32eaa3165fd29e1c4484dd` and reviewed local
child `1b78aa0f4f6a52c7aae3f325d4f48490f789df55` (the installer path-reporting and
same-session feature). The eight generated reference script digests are recorded in
[fixtures/rtok/sha256sums](../fixtures/rtok/sha256sums). Template substitution retains the
original script bytes for the RTOK profile. The fixture scripts and installation guide
excerpt are compatibility tests, not separate product implementations.

The public repository and Maven artifact are not yet published. The RTOK source had no
root license file; its owner authorized reuse of the installer implementation and explicitly
chose Apache License 2.0 for this new Installer Kit. The standard license text is in
[LICENSE](../LICENSE). This new project's license does not assert a blanket relicensing of
RTOK, Runa, Ketch, or any unrelated repository or source.

Planned coordinate: `io.github.pyrlyn:installer-kit:0.1.0`, matching the organization’s
Tessera group and Vanniktech convention. Public artifact metadata did not exist when
checked; namespace control cannot be inferred from absence. Verify it in the authorized
Central account before configuring a manual, signed release.

No CI workflow publishes or deploys. The Gradle publication guard requires an explicit
manual staging acknowledgment and signing, and rejects automatic Central release.
A separate reviewed release operation must verify
the resolved namespace, exact source tree, Maven artifact/POM, license, reproducible
archive, same-source platform and failure-path tests, and signing requirements. A
staged Central publication must not be released until reviewed.

See Central’s official [namespace verification](https://central.sonatype.org/register/namespace/)
and [publication requirements](https://central.sonatype.org/publish/requirements/).
