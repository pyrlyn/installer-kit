"""Execute a distinct product's generated installers in temporary HOME with fake GitHub downloads."""
from __future__ import annotations

import hashlib
import io
import os
from pathlib import Path
import stat
import subprocess
import sys
import tarfile
import tempfile
import unittest


SCRIPTS = Path(sys.argv.pop(1)).resolve()
SLUG = "sample-tool"
BASE = "https://github.com/example-org/example-project"


@unittest.skipUnless(os.name == "posix", "requires native Bash")
class NeutralInstallerContract(unittest.TestCase):
    def test_ownership_release_target_path_notice_and_noop(self):
        with tempfile.TemporaryDirectory(prefix="installer-kit-fixture-") as directory:
            root = Path(directory)
            home, tools, release = [root / name for name in ("home with spaces", "tools", "release")]
            for path in (home, tools, release):
                path.mkdir()
            env = dict(HOME=str(home), SHELL="/bin/bash", PATH=f"{tools}:/usr/bin:/bin",
                       KIT_RELEASE=str(release), KIT_BOOTSTRAP_SOURCE=str(SCRIPTS / "install.sh"),
                       LANG="C", TMPDIR=str(root))
            def tool(name, body):
                path = tools / name
                path.write_text(body)
                path.chmod(path.stat().st_mode | stat.S_IXUSR)
            tool("uname", '#!/bin/sh\ncase "$1" in -s) echo Linux;; -m) echo x86_64;; esac\n')
            tool("curl", f"""#!{sys.executable}
import os, pathlib, shutil, sys
root = pathlib.Path(os.environ['KIT_RELEASE'])
args = sys.argv[1:]
url = args[-1]
if url == 'https://sample.example/install.sh':
    if os.environ.get('KIT_BOOTSTRAP_FAIL'):
        sys.exit(22)
    sys.stdout.buffer.write(pathlib.Path(os.environ['KIT_BOOTSTRAP_SOURCE']).read_bytes())
elif url == '{BASE}/releases/latest':
    print((root / 'latest').read_text(), end='')
elif url.startswith('{BASE}/releases/download/'):
    shutil.copyfile(root / url.rsplit('/', 1)[-1], args[args.index('--output') + 1])
else:
    sys.exit(3)
""")
            def package(tag, *, wrong_hash=False):
                name = f"{SLUG}-{tag}-linux-x86_64"
                data = bytes.fromhex("7f454c46020101" + "00" * 11 + "3e00") + tag.encode()
                archive = release / (name + ".tar.gz")
                with tarfile.open(archive, "w:gz") as tar:
                    entry = tarfile.TarInfo(f"{name}/{SLUG}")
                    entry.size = len(data)
                    tar.addfile(entry, io.BytesIO(data))
                    foreign = tarfile.TarInfo("../../outside")
                    foreign.size = 1
                    tar.addfile(foreign, io.BytesIO(b"x"))
                digest = "0" * 64 if wrong_hash else hashlib.sha256(archive.read_bytes()).hexdigest()
                (release / "SHA256SUMS").write_text(f"{digest}  {archive.name}\n")
                (release / "latest").write_text(f"{BASE}/releases/tag/{tag}")
                return data
            def run(name, *args, ok=True):
                result = subprocess.run(["bash", "-s", "--", *args], env=env, cwd=root,
                                        input=(SCRIPTS / name).read_bytes(), capture_output=True, timeout=15)
                self.assertEqual(result.returncode == 0, ok, result.stderr.decode())
                return result.stdout.decode()
            binary = home / f".local/share/{SLUG}/bin/{SLUG}"
            marker = binary.parent.parent / ".script-install-v1"
            expected = package("v1.0.0")
            # Execute the actual generated caller command, not a separately written example.
            command = (SCRIPTS.parent / "commands/posix-install.sh").read_text()
            failed = subprocess.run(["bash", "-c", command + '\nprintf "%s\n" "$PATH"'],
                                    env=dict(env, KIT_BOOTSTRAP_FAIL="1"), cwd=root,
                                    capture_output=True, text=True, timeout=15)
            self.assertEqual(failed.stdout.splitlines()[-1], env["PATH"])
            self.assertFalse(binary.exists())
            result = subprocess.run(["bash", "-c", command + "\ncommand -v sample-tool\n" +
                                     command + '\nprintf "%s\n" "$PATH"'],
                                    env=env, cwd=root, capture_output=True, text=True, timeout=30, check=True)
            out = result.stdout
            self.assertIn(str(binary), out.splitlines())
            self.assertEqual(out.splitlines()[-1], env["PATH"] + os.pathsep + str(binary.parent))
            self.assertIn("Installed Sample Tool v1.0.0", out)
            self.assertIn(f"Automatically configured PATH in: {home / '.bashrc'}", out)
            self.assertIn(f"Automatically configured PATH in: {home / '.profile'}", out)
            self.assertEqual(out.count("Automatically configured PATH in:"), 2)
            self.assertEqual(binary.read_bytes(), expected)
            self.assertTrue(marker.exists())
            self.assertFalse((root / "outside").exists())
            self.assertNotIn("Automatically configured PATH in:", run("install.sh"))
            package("v1.1.0", wrong_hash=True)
            self.assertNotIn("Automatically configured PATH in:", run("install.sh", "--yes", ok=False))
            self.assertEqual(binary.read_bytes(), expected)
            updated = package("v1.1.0")
            self.assertNotIn("Automatically configured PATH in:", run("install.sh", "--yes"))
            self.assertEqual(binary.read_bytes(), updated)
            extra = binary.parent.parent / "user-file"
            extra.write_text("preserve")
            self.assertIn("Uninstalled Sample Tool", run("uninstall.sh"))
            self.assertFalse(binary.exists())
            self.assertFalse(marker.exists())
            self.assertEqual(extra.read_text(), "preserve")
            self.assertEqual(run("uninstall.sh"), "program not found\n")


if __name__ == "__main__":
    unittest.main()
