"""Native Windows CMD wrapper proof with stubbed PowerShell implementations."""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile


if os.name != "nt":
    raise SystemExit("CMD fixture requires Windows")

scripts = Path(sys.argv[1]).resolve()
with tempfile.TemporaryDirectory(prefix="installer kit CMD fixtures ") as directory:
    root = Path(directory)
    shutil.copyfile(scripts / "install-windows.bat", root / "install-windows.bat")
    shutil.copyfile(scripts / "uninstall-windows.bat", root / "uninstall-windows.bat")
    (root / "install-windows.ps1").write_text(
        "param([switch]$AddToPath, [switch]$Yes)\n"
        'if (-not ($AddToPath -and $Yes)) { exit 9 }\n'
        '$env:Path += ";C:\\fixture-child-only"\n'
        'exit 17\n',
        encoding="utf-8",
    )
    (root / "uninstall-windows.ps1").write_text("exit 19\n", encoding="utf-8")
    (root / "proof.bat").write_text(
        '@echo off\nsetlocal\n'
        'set "PATH_BEFORE=%PATH%"\n'
        'call "%~dp0install-windows.bat" -AddToPath -Yes\n'
        'if not "%ERRORLEVEL%"=="17" exit /b 1\n'
        'if not "%PATH%"=="%PATH_BEFORE%" exit /b 2\n'
        'call "%~dp0uninstall-windows.bat"\n'
        'if not "%ERRORLEVEL%"=="19" exit /b 3\n'
        'exit /b 0\n',
        encoding="ascii",
    )
    env = dict(os.environ, PATH=str(Path(os.environ["SystemRoot"]) / "System32"))
    subprocess.run(["cmd.exe", "/d", "/c", "proof.bat"], cwd=root, env=env, check=True, timeout=30)
print("Native CMD launcher arguments, exit codes and unchanged parent PATH passed.")
