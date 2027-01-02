"""Verify actual local Maven manifest accepts exact bytes and rejects changed digest.

No publication/signing task, external network access or credentials.
Run after the ordinary check has created Maven artifacts.
"""
import hashlib
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parent.parent
MANIFEST = ROOT / "build/publication-proof/sha256sums"
SAFE_ENV = ("PATH", "HOME", "JAVA_HOME", "GRADLE_USER_HOME", "TMPDIR", "TMP", "TEMP",
            "LANG", "LC_ALL", "SystemRoot", "SYSTEMROOT", "USERPROFILE")
ENV = {key: os.environ[key] for key in SAFE_ENV if key in os.environ}
PREFIX = "Central publication preflight: artifact manifest changed since reviewed unsigned build."


def verify(expected):
    return subprocess.run([
        "gradle", "--offline", "--no-daemon", "--no-build-cache", "--no-configuration-cache",
        "--console=plain", f"-PinstallerKitExpectedManifestSha256={expected}", "verifyPublicationArtifacts",
    ], cwd=ROOT, env=ENV, text=True, encoding="utf-8", errors="replace", stdout=subprocess.PIPE,
       stderr=subprocess.STDOUT, timeout=120, check=False)


def main():
    initial = MANIFEST.read_bytes()
    properties = (ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines()
    version, = [p.removeprefix("VERSION_NAME=") for p in properties if p.startswith("VERSION_NAME=")]
    artifact, = [p.removeprefix("POM_ARTIFACT_ID=") for p in properties if p.startswith("POM_ARTIFACT_ID=")]
    names = sorted(f"{artifact}-{version}{suffix}" for suffix in (".jar", "-sources.jar", "-javadoc.jar", ".pom", ".module"))
    entries = initial.decode("utf-8").splitlines()
    if len(entries) != len(names):
        raise RuntimeError("incomplete or duplicate Maven artifact manifest")
    for line, name in zip(entries, names, strict=True):
        if not re.fullmatch(r"[0-9a-f]{64}  " + re.escape(name), line):
            raise RuntimeError("unexpected Maven artifact manifest name or digest")
    exact = hashlib.sha256(initial).hexdigest()
    good = verify(exact)
    if good.returncode != 0 or MANIFEST.read_bytes() != initial:
        raise RuntimeError(f"reviewed unsigned artifact bytes changed:\n{good.stdout}")
    print("Actual unsigned Maven manifest matched all five canonical artifacts.")
    different = ("1" if exact[0] == "0" else "0") + exact[1:]
    bad = verify(different)
    if bad.returncode == 0 or PREFIX not in bad.stdout or MANIFEST.read_bytes() != initial:
        raise RuntimeError(f"wrong expected manifest digest was not rejected:\n{bad.stdout}")
    print("Wrong expected artifact manifest digest rejected before preparation or publication.")


if __name__ == "__main__":
    main()
