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
[LICENSE](../LICENSE); the [NOTICE](../NOTICE) records attribution. This new project's license does not assert a blanket relicensing of
RTOK, Runa, Ketch, or any unrelated repository or source.

Planned coordinate: `io.github.pyrlyn:installer-kit:0.1.0`, matching the organization’s
Tessera group and Vanniktech convention. Public artifact metadata did not exist when
checked; namespace control cannot be inferred from absence. Verify it in the authorized
Central account before configuring a manual, signed release.

No ordinary CI workflow publishes or deploys. The guarded Gradle task graph requires
the exact standalone `publishToMavenCentral` task, explicit reviewed staging
acknowledgment, signing, source-declared non-SNAPSHOT coordinates, the SHA-256 of the
reviewed unsigned artifact manifest, and a complete graph.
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
Ordinary `check` builds the actual Maven publication's binary, sources and
javadoc classifier JARs, POM and Gradle module metadata without signing or
upload. The binary JAR must contain compiled classes and the sources JAR source files.
Each of the three JARs must contain byte-exact, unique
`META-INF/LICENSE` and `META-INF/NOTICE` entries. Existing archive timestamp
and ordering normalization remains enabled. The javadoc classifier follows the
configured Vanniktech Kotlin publication; the legal-file check is not a claim
of generated Kotlin API documentation. The five canonical Maven filenames and
SHA-256 values are written to `build/publication-proof/sha256sums`. Normal Linux
CI also verifies the exact digest and deliberately rejects a wrong digest using
only the offline local artifact task. The signed
stage's preparation depends on this verifier and fails before preparation if
any archive or metadata byte differs from the reviewed unsigned manifest.

## Manual staging (never public release)

The generated `stage-central` workflow has no PR, push, tag, release or
automatic trigger. Before any dispatch, a separately authorized operator must
verify the Central namespace, signing key/fingerprint and permissions, the
exact clean reviewed current main Git commit/tree, and that no artifact or
pending deployment already exists at these immutable coordinates. Existing
Tessera secret reference names are used only for the credentialed stage step;
their availability and authorization for Installer Kit have not been established.
No credential values are printed or uploaded. No configuration cache, automatic
release helper, deployment drop, tag or GitHub release is allowed.

The operator supplies the exact reviewed current main SHA and the literal
approval `stage-only io.github.pyrlyn:installer-kit:0.1.0`. Both jobs verify
that SHA and branch, source coordinates, and the latest successful exact-head
native push CI (all four required jobs, including generated CUE parity). Each
check reads the selected run and attempt, its required jobs, and then re-reads
the latest run/attempt and main SHA; a changed identity is refused. After building
unsigned artifacts the complete read-only gate runs again immediately before the
credentialed step. These are repeated snapshots, not an atomic lock against
future source or CI changes. The stage job first builds unsigned artifacts without
Central/signing secrets and
computes their manifest in that same workflow job. The manifest digest binds those
locally verified unsigned bytes to the stage preparation; it is not an externally
human-reviewed or independently signed artifact hash. Only then does the sole credentialed step run the
exact signed `publishToMavenCentral` alias with both automatic release flags
false and the expected manifest digest. This uploads one USER_MANAGED
deployment to Central but does not publish it. Re-running a failed/staged
workflow attempt is refused; do not issue a fresh dispatch before checking the
provider's existing deployment state. Source review must be current; an
ordinary write-access user can still modify trusted-main workflow code.

The output receipt contains only five unsigned artifact hashes plus exact
source commit/tree, workflow run/attempt and coordinates. The logged deployment
ID must be independently recorded and matched to that run. Upload success is
not Central validation, signer verification or public release. Verify
VALIDATED, exact deployment-specific artifact bytes (including independently
verified signatures using a trusted public key), and independent staged
Maven-only consumer proof before a separately authorized manual release.
Central-only consumer proof then checks the published bytes. No source
composite or local JAR fallback proves publication. No deployment, namespace,
signing or release is established by these workflow sources alone.

See Central’s official [namespace verification](https://central.sonatype.org/register/namespace/)
and [publication requirements](https://central.sonatype.org/publish/requirements/).
