"""Build NovaLauncher into a standalone Windows .exe and deploy Desktop shortcut."""
from __future__ import annotations

import argparse
import ctypes
import os
from pathlib import Path
import shutil
import subprocess
import sys

LAUNCHER_SRC_DIR = Path(__file__).resolve().parent
WORKSPACE_ROOT = LAUNCHER_SRC_DIR.parent
INSTALL_DIR = Path(os.environ.get("LOCALAPPDATA", str(Path.home() / "AppData" / "Local"))) / "Programs" / "NovaLauncher"
INSTALL_EXE = INSTALL_DIR / "NovaLauncher.exe"

if str(LAUNCHER_SRC_DIR) not in sys.path:
    sys.path.insert(0, str(LAUNCHER_SRC_DIR))

from generate_icon import generate_icons  # noqa: E402
import update_manager  # noqa: E402


def get_windows_desktop_dir() -> Path:
    """Resolve the active Windows Desktop folder (supports OneDrive Known Folder Redirect)."""
    if os.name == "nt":
        try:
            buf = ctypes.create_unicode_buffer(32768)
            # CSIDL_DESKTOPDIRECTORY = 0x0010
            hr = ctypes.windll.shell32.SHGetFolderPathW(0, 0x0010, 0, 0, buf)
            if hr == 0 and buf.value:
                candidate = Path(buf.value)
                if candidate.is_dir():
                    return candidate
        except Exception:
            pass
    fallback = Path.home() / "Desktop"
    return fallback


def _run_tests() -> None:
    test_script = LAUNCHER_SRC_DIR / "tests" / "test_launcher.py"
    if not test_script.is_file():
        return
    print("[1/5] Running NovaLauncher test suite...")
    res = subprocess.run([sys.executable, str(test_script)], cwd=str(WORKSPACE_ROOT))
    if res.returncode != 0:
        raise RuntimeError(f"Tests failed with exit code {res.returncode}; aborting build.")


def _stop_running_installed_exe() -> None:
    if os.name != "nt" or not INSTALL_EXE.exists():
        return
    # Only terminate processes whose executable path matches INSTALL_EXE
    ps_cmd = (
        f"$target = '{str(INSTALL_EXE).replace(chr(39), chr(39)*2)}'; "
        "Get-CimInstance Win32_Process -Filter \"Name='NovaLauncher.exe'\" | "
        "Where-Object { $_.ExecutablePath -eq $target } | "
        "ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"
    )
    subprocess.run(["powershell", "-NoProfile", "-Command", ps_cmd], capture_output=True)


def _install_to_local_programs(built_exe: Path, ico_path: Path, *, kill_running: bool = False) -> Path:
    print(f"[3/5] Installing binary to {INSTALL_EXE}...")
    INSTALL_DIR.mkdir(parents=True, exist_ok=True)
    old_exe = INSTALL_EXE.with_name(INSTALL_EXE.name + ".old")
    if old_exe.exists():
        try:
            old_exe.unlink()
        except OSError:
            pass

    if kill_running:
        _stop_running_installed_exe()

    try:
        shutil.copy2(built_exe, INSTALL_EXE)
    except OSError:
        # Windows lets NTFS rename a running .exe in the same directory while mapped,
        # allowing an atomic swap without abruptly closing the user's open launcher window.
        if INSTALL_EXE.exists():
            try:
                os.replace(INSTALL_EXE, old_exe)
                shutil.copy2(built_exe, INSTALL_EXE)
                print("    [INFO] NovaLauncher đang mở — đã nạp bản mới bằng cơ chế hoán đổi nóng (không đóng cửa sổ hiện tại).")
            except OSError:
                if not kill_running:
                    raise
                _stop_running_installed_exe()
                shutil.copy2(built_exe, INSTALL_EXE)
        else:
            raise

    try:
        shutil.copy2(ico_path, INSTALL_DIR / "nova_icon.ico")
    except OSError:
        pass
    return INSTALL_EXE


def _build_pyinstaller_exe(ico_path: Path) -> Path:
    print("[2/5] Packaging standalone NovaLauncher.exe with PyInstaller...")
    dist_dir = LAUNCHER_SRC_DIR / "dist"
    work_dir = LAUNCHER_SRC_DIR / "build" / "pyinstaller"
    spec_dir = LAUNCHER_SRC_DIR / "build"
    dist_dir.mkdir(parents=True, exist_ok=True)
    work_dir.mkdir(parents=True, exist_ok=True)

    cmd = [
        sys.executable,
        "-m",
        "PyInstaller",
        "--noconfirm",
        "--clean",
        "--onefile",
        "--windowed",
        "--name",
        "NovaLauncher",
        "--icon",
        str(ico_path),
        "--distpath",
        str(dist_dir),
        "--workpath",
        str(work_dir),
        "--specpath",
        str(spec_dir),
        "--paths",
        str(LAUNCHER_SRC_DIR),
        "--add-data",
        f"{LAUNCHER_SRC_DIR / 'static'};static",
        "--hidden-import",
        "account_manager",
        "--hidden-import",
        "badlion_api",
        "--hidden-import",
        "badlion2_runtime",
        "--hidden-import",
        "launcher_engine",
        "--hidden-import",
        "mod_manager",
        "--hidden-import",
        "pack_manager",
        "--hidden-import",
        "post_session_optimizer",
        "--hidden-import",
        "profile_manager",
        "--hidden-import",
        "update_manager",
        "--hidden-import",
        "uvicorn.logging",
        "--hidden-import",
        "uvicorn.loops.auto",
        "--hidden-import",
        "uvicorn.protocols.http.auto",
        "--hidden-import",
        "uvicorn.protocols.websockets.auto",
        "--hidden-import",
        "uvicorn.lifespan.on",
        "--hidden-import",
        "anyio._backends._asyncio",
        "--collect-all",
        "webview",
        "--collect-all",
        "clr_loader",
        "--collect-all",
        "pythonnet",
        str(LAUNCHER_SRC_DIR / "app.py"),
    ]

    settings_seed = LAUNCHER_SRC_DIR / "launcher_settings.json"
    if settings_seed.is_file():
        cmd[-1:-1] = ["--add-data", f"{settings_seed};."]

    novaclient_dist = WORKSPACE_ROOT / "NovaClient-Dist"
    if novaclient_dist.is_dir():
        cmd[-1:-1] = ["--add-data", f"{novaclient_dist};NovaClient-Dist"]

    res = subprocess.run(cmd, cwd=str(LAUNCHER_SRC_DIR))
    if res.returncode != 0:
        raise RuntimeError(f"PyInstaller failed with exit code {res.returncode}")

    built_exe = dist_dir / "NovaLauncher.exe"
    if not built_exe.is_file():
        raise FileNotFoundError(f"Expected built executable missing: {built_exe}")
    return built_exe


def _deploy_desktop_shortcut(desktop_dir: Path, exe_path: Path) -> Path:
    print(f"[4/5] Creating/updating Desktop shortcut in {desktop_dir}...")
    desktop_dir.mkdir(parents=True, exist_ok=True)
    shortcut_path = desktop_dir / "NovaLauncher.lnk"

    # Remove stale broken script copies if user or previous steps left them on Desktop
    for stale_name in ("NovaLauncher.pyw", "NovaLauncher.bat"):
        stale_file = desktop_dir / stale_name
        if stale_file.is_file():
            stale_file.unlink()
            print(f"    Removed stale Desktop file: {stale_file}")

    def _ps_quote(s: str) -> str:
        return "'" + s.replace("'", "''") + "'"

    ps_script = (
        "$WshShell = New-Object -ComObject WScript.Shell; "
        f"$Shortcut = $WshShell.CreateShortcut({_ps_quote(str(shortcut_path))}); "
        f"$Shortcut.TargetPath = {_ps_quote(str(exe_path))}; "
        f"$Shortcut.WorkingDirectory = {_ps_quote(str(exe_path.parent))}; "
        f"$Shortcut.IconLocation = {_ps_quote(str(exe_path) + ',0')}; "
        "$Shortcut.Description = 'NovaLauncher — Multi-Version Minecraft PvP Client'; "
        "$Shortcut.Save()"
    )
    res = subprocess.run(
        ["powershell", "-NoProfile", "-Command", ps_script],
        capture_output=True,
        text=True,
    )
    if res.returncode != 0:
        raise RuntimeError(f"Failed creating Desktop shortcut: {res.stderr or res.stdout}")
    if not shortcut_path.is_file():
        raise FileNotFoundError(f"Shortcut was not created at {shortcut_path}")
    return shortcut_path


def main() -> None:
    parser = argparse.ArgumentParser(description="Build & deploy standalone NovaLauncher.exe")
    parser.add_argument("--skip-tests", action="store_true", help="Skip unit tests before building")
    parser.add_argument("--kill-running", action="store_true", help="Terminate any running NovaLauncher.exe before overwriting")
    parser.add_argument("--force-install", action="store_true", help="Install directly to Programs/NovaLauncher even if a session is active")
    parser.add_argument("--notes", type=str, default="", help="Optional changelog summary shown in update confirmation prompt")
    args = parser.parse_args()

    print("[0/5] Generating NovaLauncher .ico and .png assets...")
    ico_path, _ = generate_icons(LAUNCHER_SRC_DIR / "static")

    if not args.skip_tests:
        _run_tests()

    built_exe = _build_pyinstaller_exe(ico_path)
    active, reasons = update_manager.is_active_user_session(INSTALL_EXE)
    if active and not args.force_install and INSTALL_EXE.is_file():
        print(f"[3/5] Phiên sử dụng đang mở ({', '.join(reasons)}) — giữ bản cập nhật chờ xác nhận...")
        staged_info = update_manager.stage_launcher_update(built_exe, INSTALL_EXE, notes=args.notes)
        desktop_dir = get_windows_desktop_dir()
        shortcut_path = desktop_dir / "NovaLauncher.lnk"
        if not shortcut_path.is_file():
            shortcut_path = _deploy_desktop_shortcut(desktop_dir, INSTALL_EXE)
        else:
            print(f"[4/5] Keeping active Desktop shortcut: {shortcut_path}")
        size_mb = built_exe.stat().st_size / (1024 * 1024)
        print("[5/5] Build staged cleanly (sẽ thông báo & chờ xác nhận sau khi kết thúc phiên hoặc lần mở kế tiếp)!")
        print(f"    Staged EXE    : {staged_info.get('staged_path')} ({size_mb:.2f} MB)")
        print(f"    Active EXE    : {INSTALL_EXE} (untouched while session active)")
        return

    installed_exe = _install_to_local_programs(built_exe, ico_path, kill_running=args.kill_running)
    update_manager.clear_staged_launcher_update(INSTALL_EXE)
    desktop_dir = get_windows_desktop_dir()
    shortcut_path = _deploy_desktop_shortcut(desktop_dir, installed_exe)

    size_mb = installed_exe.stat().st_size / (1024 * 1024)
    print("[5/5] Build & Desktop deployment complete!")
    print(f"    Installed EXE : {installed_exe} ({size_mb:.2f} MB)")
    print(f"    Desktop LNK   : {shortcut_path}")


if __name__ == "__main__":
    main()
