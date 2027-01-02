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

The source repository is public; the Maven artifact is not yet published. The RTOK source had no
root license file; its owner authorized reuse of the installer implementation and explicitly
chose Apache License 2.0 for this new Installer Kit. The standard license text is in
[LICENSE](../LICENSE). This new project's license does not assert a blanket relicensing of
RTOK, Runa, Ketch, or any unrelated repository or source.

Planned coordinate: `io.github.pyrlyn:installer-kit:0.1.0`, matching the organization’s
Tessera group and Vanniktech convention. Public artifact metadata did not exist when
checked; namespace control cannot be inferred from absence. Verify it in the authorized
Central account before configuring a manual, signed release.

No ordinary CI workflow publishes or deploys. The guarded Gradle task graph requires
the exact standalone `publishToMavenCentral` task, explicit reviewed staging
acknowledgment, signing, source-declared non-SNAPSHOT coordinates and a complete graph.
Automatic release helpers (including explicitly combined tasks), deployment drop,
standalone preparation/repository publication, and excluded tasks are rejected before
publication actions. Modern and legacy automatic release flags must be false;
publication runs without configuration cache. Explicit requests are rejected at
configuration time; the task graph also rejects indirect selections, and
publication tasks are marked incompatible with cache and have an explicit cached-
execution failure action. Gradle 9.9.4 may report a stored entry for a failed
configuration; repeated verification must reject before task scheduling and
never reuse a publication graph.
The normal CI executes the pinned
Gradle graph regression in offline dry-run mode only, with no task actions.
A separate reviewed release operation must verify
the resolved namespace, clean exact Git commit and tree (not proved by the
Gradle working-tree coordinate check), Maven artifact/POM, license, reproducible
archive, same-source platform and failure-path tests, and signing requirements. A
staged Central publication must not be released until reviewed.

See Central’s official [namespace verification](https://central.sonatype.org/register/namespace/)
and [publication requirements](https://central.sonatype.org/publish/requirements/).
