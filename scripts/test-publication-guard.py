"""Non-network task-graph contract checks; no publication task action is run."""
from __future__ import annotations

import os
from pathlib import Path
import subprocess


ROOT = Path(__file__).resolve().parent.parent
GOOD = (
    "-PinstallerKitPublicationApproved=true",
    "-PsignAllPublications=true",
    "-PmavenCentralAutomaticPublishing=false",
    "-PinstallerKitExpectedManifestSha256=" + "0" * 64,
)
# Gradle must construct the real pinned plugin graph, but never execute a
# publication/signing task or resolve a new dependency for these assertions.
BASE = ("gradle", "--no-daemon", "--offline", "--dry-run", "--console=plain")
ALLOW_ENV = (
    "PATH", "HOME", "JAVA_HOME", "GRADLE_USER_HOME", "TMPDIR", "TMP", "TEMP",
    "LANG", "LC_ALL", "SystemRoot", "SYSTEMROOT", "USERPROFILE",
)
ENV = {key: os.environ[key] for key in ALLOW_ENV if key in os.environ}
PREFIX = "Central publication preflight: "
FORBIDDEN = "automatic release and deployment drop tasks are forbidden."
EXACT = "select only the exact publishToMavenCentral task."
COMPLETE = "the complete signed publication graph is required."
APPROVAL = "explicit reviewed staging approval is required."
SIGNING = "explicit publication signing is required."
FLAGS = "automatic release flags must be false."
CACHE = "configuration cache is forbidden for publication."
MANIFEST = "reviewed artifact manifest SHA-256 is required."
COORDINATES = "use the source-declared non-SNAPSHOT publication coordinates."


def invoke(args: tuple[str, ...]) -> subprocess.CompletedProcess[str]:
    cache_default = () if "--configuration-cache" in args else ("--no-configuration-cache",)
    return subprocess.run(
        [*BASE, *cache_default, *args], cwd=ROOT, env=ENV, text=True, encoding="utf-8",
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=60, check=False,
    )


def reject(label: str, args: tuple[str, ...], reason: str | tuple[str, ...]) -> None:
    completed = invoke(args)
    reasons = (reason,) if isinstance(reason, str) else reason
    if completed.returncode == 0 or not any(PREFIX + item in completed.stdout for item in reasons):
        raise RuntimeError(f"{label} did not reject in graph preflight:\n{completed.stdout}")
    # Gradle 9.9.4 can say "entry stored" after a configuration failure.
    # What matters is that retry cannot reuse a publication graph or reach any task.
    if reason == CACHE and ("Reusing configuration cache." in completed.stdout or
                            any(line.startswith(":") and line.rstrip().endswith(" SKIPPED")
                                for line in completed.stdout.splitlines())):
        raise RuntimeError(f"{label} unexpectedly reused or scheduled a task graph:\n{completed.stdout}")
    print(f"{label}: rejected before task actions")


def main() -> None:
    cases = (
        ("automatic helper", ("enableAutomaticMavenCentralPublishing",), FORBIDDEN),
        ("automatic alias", ("publishAndReleaseToMavenCentral", *GOOD), FORBIDDEN),
        ("combined bypass", ("publishToMavenCentral", "enableAutomaticMavenCentralPublishing", *GOOD), FORBIDDEN),
        ("deployment drop", ("dropMavenCentralDeployment",), FORBIDDEN),
        ("standalone prepare", ("prepareMavenCentralPublishing", *GOOD), EXACT),
        ("direct repository publication", ("publishAllPublicationsToMavenCentralRepository", *GOOD), EXACT),
        ("missing approval", ("publishToMavenCentral", "-PsignAllPublications=true"), APPROVAL),
        ("missing signing", ("publishToMavenCentral", "-PinstallerKitPublicationApproved=true"), SIGNING),
        ("modern automatic flag", ("publishToMavenCentral", *GOOD[:2], "-PmavenCentralAutomaticPublishing=true"), (FORBIDDEN, FLAGS)),
        ("legacy automatic flag", ("publishToMavenCentral", *GOOD, "-PSONATYPE_AUTOMATIC_RELEASE=true"), (FORBIDDEN, FLAGS)),
        ("snapshot or changed version", ("publishToMavenCentral", *GOOD, "-PVERSION_NAME=0.1.0-SNAPSHOT"), COORDINATES),
        ("changed coordinates", ("publishToMavenCentral", *GOOD, "-PGROUP=example.unapproved"), COORDINATES),
        ("missing manifest", ("publishToMavenCentral", *GOOD[:-1]), MANIFEST),
        ("malformed manifest", ("publishToMavenCentral", *GOOD[:-1], "-PinstallerKitExpectedManifestSha256=bad"), MANIFEST),
        ("excluded signing", ("publishToMavenCentral", *GOOD, "-x", "signMavenPublication"), COMPLETE),
        ("excluded verifier", ("publishToMavenCentral", *GOOD, "-x", "verifyPublicationArtifacts"), COMPLETE),
    )
    for label, args, reason in cases:
        reject(label, args, reason)

    # Repeat the same command in both cache modes. A cache hit must not bypass
    # the preflight; warnings must not permit publication either.
    for cache_mode in (("--configuration-cache",),
                       ("--configuration-cache", "--configuration-cache-problems=warn")):
        for attempt in (1, 2):
            reject(f"publication cache {cache_mode} attempt {attempt}",
                   ("publishToMavenCentral", *GOOD, *cache_mode), CACHE)
            reject(f"abbreviated publication cache {cache_mode} attempt {attempt}",
                   ("publishToMavenCentra", *GOOD, *cache_mode), CACHE)

    allowed = invoke(("publishToMavenCentral", *GOOD))
    expected = (
        "prepareMavenCentralPublishing", "signMavenPublication", "verifyPublicationArtifacts",
        "publishMavenPublicationToMavenCentralRepository",
        "publishAllPublicationsToMavenCentralRepository", "publishToMavenCentral",
    )
    if allowed.returncode != 0 or any(f":{task} SKIPPED" not in allowed.stdout for task in expected):
        raise RuntimeError(f"Expected complete manual dry-run graph:\n{allowed.stdout}")
    if allowed.stdout.index(":verifyPublicationArtifacts SKIPPED") > allowed.stdout.index(":prepareMavenCentralPublishing SKIPPED"):
        raise RuntimeError("Artifact verification must precede Central preparation.")
    print("Exact approved signed stage graph accepted only as dry-run; no task actions executed.")

    metadata = invoke(("generatePomFileForMavenPublication", "generateMetadataFileForMavenPublication"))
    if metadata.returncode != 0 or ":generatePomFileForMavenPublication SKIPPED" not in metadata.stdout:
        raise RuntimeError(f"Ordinary local metadata graph should remain available:\n{metadata.stdout}")
    print("Local POM/Gradle metadata generation graph accepted as dry-run.")


if __name__ == "__main__":
    main()
