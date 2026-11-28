"""Safe staged update coordinator for NovaClient mods and standalone NovaLauncher.exe."""
from __future__ import annotations

from datetime import datetime
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time

import launcher_engine
import mod_manager
import profile_manager

INSTALL_DIR = Path(os.environ.get("LOCALAPPDATA", str(Path.home() / "AppData" / "Local"))) / "Programs" / "NovaLauncher"
DEFAULT_INSTALL_EXE = INSTALL_DIR / "NovaLauncher.exe"


def _resolve_target_exe(install_exe: Path | None = None) -> Path:
    if install_exe is not None:
        return Path(install_exe)
    if getattr(sys, "frozen", False):
        return Path(sys.executable)
    return INSTALL_DIR / "NovaLauncher.exe"


def _resolve_staged_dir(target_exe: Path, staged_dir: Path | None = None) -> Path:
    if staged_dir is not None:
        return Path(staged_dir)
    return target_exe.parent / "updates"


def is_novalauncher_exe_running(install_exe: Path | None = None) -> bool:
    """Return True if any live NovaLauncher.exe process points to target install path."""
    if os.name != "nt":
        return False
    target = _resolve_target_exe(install_exe)
    ps_cmd = (
        f"$target = '{str(target).replace(chr(39), chr(39) * 2)}'; "
        "$p = Get-CimInstance Win32_Process -Filter \"Name='NovaLauncher.exe'\" -ErrorAction SilentlyContinue | "
        "Where-Object { $_.ExecutablePath -eq $target }; "
        "if ($p) { 'RUNNING' }"
    )
    try:
        res = subprocess.run(
            ["powershell", "-NoProfile", "-Command", ps_cmd],
            capture_output=True,
            text=True,
            timeout=6,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        return "RUNNING" in (res.stdout or "")
    except Exception:
        return False


def is_active_user_session(
    install_exe: Path | None = None,
    *,
    session_running: bool = False,
) -> tuple[bool, list[str]]:
    """Return (active, reasons) if Minecraft or installed NovaLauncher.exe is currently open."""
    reasons: list[str] = []
    if session_running or profile_manager._is_minecraft_running():
        reasons.append("Minecraft đang chạy")
    if is_novalauncher_exe_running(install_exe):
        reasons.append("NovaLauncher.exe đang mở")
    return (bool(reasons), reasons)


def get_staged_launcher_update(
    install_exe: Path | None = None,
    staged_dir: Path | None = None,
) -> dict | None:
    target_exe = _resolve_target_exe(install_exe)
    sdir = _resolve_staged_dir(target_exe, staged_dir)
    staged_exe = sdir / "NovaLauncher.exe.staged"
    meta_file = sdir / "pending_launcher_update.json"
    if not staged_exe.is_file():
        return None

    staged_hash = mod_manager._sha256(staged_exe)
    cur_hash = mod_manager._sha256(target_exe) if target_exe.is_file() else ""
    if cur_hash and staged_hash == cur_hash:
        clear_staged_launcher_update(install_exe=target_exe, staged_dir=sdir)
        return None

    meta: dict = {}
    if meta_file.is_file():
        try:
            loaded = json.loads(meta_file.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                meta = loaded
        except Exception:
            meta = {}

    built_at = str(
        meta.get("built_at")
        or datetime.fromtimestamp(staged_exe.stat().st_mtime).strftime("%H:%M:%S %d/%m/%Y")
    )
    return {
        "kind": "launcher",
        "id": "launcher",
        "name": target_exe.name,
        "current_size_mb": round(target_exe.stat().st_size / (1024 * 1024), 2) if target_exe.is_file() else 0.0,
        "new_size_mb": round(staged_exe.stat().st_size / (1024 * 1024), 2),
        "staged_sha256": staged_hash[:12],
        "built_at": built_at,
        "notes": str(meta.get("notes") or "Cập nhật tính năng & bản vá mới cho NovaLauncher."),
        "staged_path": str(staged_exe),
        "target_path": str(target_exe),
        "requires_restart": bool(getattr(sys, "frozen", False)),
    }


def stage_launcher_update(
    built_exe: Path,
    install_exe: Path | None = None,
    staged_dir: Path | None = None,
    *,
    notes: str = "",
) -> dict:
    """Stage a newly built NovaLauncher.exe without touching the currently running binary."""
    target_exe = _resolve_target_exe(install_exe)
    sdir = _resolve_staged_dir(target_exe, staged_dir)
    sdir.mkdir(parents=True, exist_ok=True)
    staged_exe = sdir / "NovaLauncher.exe.staged"
    meta_file = sdir / "pending_launcher_update.json"

    shutil.copy2(built_exe, staged_exe)
    meta = {
        "built_at": datetime.now().strftime("%H:%M:%S %d/%m/%Y"),
        "sha256": mod_manager._sha256(staged_exe),
        "size_bytes": staged_exe.stat().st_size,
        "notes": notes or "Bản build mới của NovaLauncher (đã chờ sẵn, áp dụng khi người dùng xác nhận).",
    }
    launcher_engine.atomic_write_text(meta_file, json.dumps(meta, indent=2, ensure_ascii=False))
    return get_staged_launcher_update(install_exe=target_exe, staged_dir=sdir) or meta


def clear_staged_launcher_update(
    install_exe: Path | None = None,
    staged_dir: Path | None = None,
) -> None:
    target_exe = _resolve_target_exe(install_exe)
    sdir = _resolve_staged_dir(target_exe, staged_dir)
    for fn in ("NovaLauncher.exe.staged", "pending_launcher_update.json", "NovaLauncher.exe.old"):
        p = sdir / fn
        if p.exists():
            try:
                p.unlink()
            except OSError:
                pass
    old_target = target_exe.with_name(target_exe.name + ".old")
    if old_target.exists():
        try:
            old_target.unlink()
        except OSError:
            pass


def collect_pending_updates(
    game_dir: Path,
    *,
    selected_mc_version: str = "",
    session_running: bool = False,
    install_exe: Path | None = None,
    staged_dir: Path | None = None,
    check_running: bool = True,
) -> dict:
    """Inspect pending NovaClient JAR updates (installed/active targets) and staged launcher binary."""
    mc_running = bool(session_running or (check_running and profile_manager._is_minecraft_running()))
    norm_selected = mod_manager.mc_ver_normalize(selected_mc_version) if selected_mc_version else ""
    sync_items = mod_manager.get_novaclient_sync_status(game_dir)

    mod_updates: list[dict] = []
    for item in sync_items:
        if not item.get("dist_available") or item.get("up_to_date"):
            continue
        is_target = bool(norm_selected and item["mc_version"] == norm_selected)
        if not item.get("enabled") and not is_target:
            continue

        mc_ver = item["mc_version"]
        jar_name = item["jar_name"]
        dist_jar = mod_manager.NOVACLIENT_DIST_DIR / item["dist_sub"] / jar_name
        inst_jar = game_dir / "mods" / mc_ver / jar_name
        inst_disabled = game_dir / "mods" / mc_ver / (jar_name + ".disabled")
        cur_file = inst_jar if inst_jar.is_file() else (inst_disabled if inst_disabled.is_file() else None)
        cur_kb = round(cur_file.stat().st_size / 1024, 1) if cur_file is not None else 0.0
        built_at = datetime.fromtimestamp(dist_jar.stat().st_mtime).strftime("%H:%M:%S %d/%m/%Y")

        mod_updates.append({
            "kind": "mod",
            "mc_version": mc_ver,
            "jar_name": jar_name,
            "installed": bool(item["installed"]),
            "is_active_target": is_target,
            "current_size_kb": cur_kb,
            "new_size_kb": item["dist_size_kb"],
            "built_at": built_at,
            "action_label": f"Cập nhật NovaClient {mc_ver}" if item["installed"] else f"Cài NovaClient {mc_ver}",
            "detail": (
                f"{cur_kb} KB → {item['dist_size_kb']} KB (build {built_at})"
                if item["installed"]
                else f"Bản mới {item['dist_size_kb']} KB (build {built_at})"
            ),
        })

    # Also detect missing required fabric-api for any enabled Fabric NovaClient profile
    for item in sync_items:
        mc_ver = item["mc_version"]
        if mc_ver == "1.8.9" or not item.get("enabled"):
            continue
        if norm_selected and norm_selected != mc_ver:
            continue
        fdir = game_dir / "mods" / mc_ver
        has_fapi = fdir.is_dir() and any("fabric-api" in p.name.lower() for p in fdir.glob("*.jar"))
        if not has_fapi:
            cached = mod_manager._find_local_fabric_api(game_dir, mc_ver)
            is_target = bool(norm_selected and mc_ver == norm_selected)
            src_label = cached.name if cached is not None else f"fabric-api+{mc_ver}.jar (tự tải)"
            size_mb = f"{round(cached.stat().st_size / (1024 * 1024), 2)} MB" if cached is not None else "từ Modrinth"
            mod_updates.append({
                "kind": "dependency",
                "mc_version": mc_ver,
                "jar_name": src_label,
                "installed": False,
                "is_active_target": is_target,
                "current_size_kb": 0.0,
                "new_size_kb": round(cached.stat().st_size / 1024, 1) if cached is not None else 2400.0,
                "built_at": "Fabric Loader",
                "action_label": f"Cài fabric-api cho MC {mc_ver}",
                "detail": f"NovaClient {mc_ver} yêu cầu {src_label} ({size_mb}) để chạy",
            })

    launcher_update = get_staged_launcher_update(install_exe=install_exe, staged_dir=staged_dir)
    return {
        "has_updates": bool(mod_updates or launcher_update),
        "mod_count": len(mod_updates),
        "has_launcher_update": bool(launcher_update),
        "mc_running": mc_running,
        "can_apply": not mc_running,
        "mod_updates": mod_updates,
        "launcher_update": launcher_update,
    }


def _spawn_windows_self_updater(staged_exe: Path, target_exe: Path, meta_file: Path) -> None:
    """Wait gracefully, forcefully terminate lingering old launcher instances, atomic swap, then relaunch."""
    import base64

    def _ps_quote(s: str) -> str:
        return "'" + s.replace("'", "''") + "'"

    old_exe = target_exe.with_name(target_exe.name + ".old")

    ps_script = (
        "$ErrorActionPreference = 'Stop'; "
        f"$target = {_ps_quote(str(target_exe))}; "
        f"$old = {_ps_quote(str(old_exe))}; "
        f"$staged = {_ps_quote(str(staged_exe))}; "
        f"$meta = {_ps_quote(str(meta_file))}; "
        "$workdir = Split-Path $target; "
        "# 1. Wait gracefully up to 3.0s for active launcher to exit\n"
        "for ($i = 0; $i -lt 10; $i++) { "
        "  $p = Get-Process -Name 'NovaLauncher' -ErrorAction SilentlyContinue; "
        "  if (-not $p) { break }; "
        "  Start-Sleep -Milliseconds 300 "
        "}; "
        "# 2. Force-terminate any lingering launcher process so locks are released\n"
        "$p = Get-Process -Name 'NovaLauncher' -ErrorAction SilentlyContinue; "
        "if ($p) { "
        "  $p | Stop-Process -Force -ErrorAction SilentlyContinue; "
        "  Start-Sleep -Milliseconds 400 "
        "}; "
        "# 3. Clean up any previous .old file\n"
        "if (Test-Path $old) { Remove-Item -Path $old -Force -ErrorAction SilentlyContinue }; "
        "# 4. Atomic rename and swap with retry loop\n"
        "for ($j = 0; $j -lt 20; $j++) { "
        "  if (-not (Test-Path $staged)) { break }; "
        "  try { "
        "    if (Test-Path $target) { Move-Item -Path $target -Destination $old -Force -ErrorAction Stop }; "
        "    Move-Item -Path $staged -Destination $target -Force -ErrorAction Stop; "
        "    Remove-Item -Path $meta -Force -ErrorAction SilentlyContinue; "
        "    Remove-Item -Path $old -Force -ErrorAction SilentlyContinue; "
        "    break "
        "  } catch { "
        "    try { "
        "      Copy-Item -Path $staged -Destination $target -Force -ErrorAction Stop; "
        "      Remove-Item -Path $staged -Force -ErrorAction SilentlyContinue; "
        "      Remove-Item -Path $meta -Force -ErrorAction SilentlyContinue; "
        "      break "
        "    } catch { Start-Sleep -Milliseconds 400 } "
        "  } "
        "}; "
        "# 5. Relaunch updated executable with proper working directory\n"
        "Start-Sleep -Milliseconds 300; "
        "if (Test-Path $target) { Start-Process -FilePath $target -WorkingDirectory $workdir }"
    )

    encoded = base64.b64encode(ps_script.encode("utf-16le")).decode("ascii")
    flags = (
        getattr(subprocess, "DETACHED_PROCESS", 0)
        | getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0)
        | getattr(subprocess, "CREATE_NO_WINDOW", 0)
    )
    subprocess.Popen(
        ["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded],
        creationflags=flags,
        close_fds=True,
    )


def apply_confirmed_updates(
    game_dir: Path,
    *,
    confirmed: bool = False,
    apply_mods: bool = True,
    mc_versions: list[str] | str | None = None,
    apply_launcher: bool = True,
    check_running: bool = True,
    session_running: bool = False,
    install_exe: Path | None = None,
    staged_dir: Path | None = None,
    spawn_restart: bool = True,
) -> dict:
    """Apply pending updates ONLY after explicit user confirmation and when Minecraft is closed."""
    if not confirmed:
        raise ValueError("Cần người dùng xác nhận trước khi tiến hành cập nhật.")

    mc_running = bool(session_running or (check_running and profile_manager._is_minecraft_running()))
    if mc_running:
        return {
            "ok": False,
            "deferred": True,
            "mc_running": True,
            "logs": [],
            "launcher_updated": False,
            "launcher_restarting": False,
            "error": "Minecraft đang chạy — hãy tắt game trước rồi xác nhận cập nhật để tránh xung đột ZipFile.",
        }

    pending_before = collect_pending_updates(
        game_dir,
        session_running=False,
        install_exe=install_exe,
        staged_dir=staged_dir,
        check_running=check_running,
    )

    logs: list[str] = []
    if apply_mods:
        if mc_versions == "all":
            logs.extend(mod_manager.sync_novaclient_jars(game_dir, "all", check_running=check_running))
        elif isinstance(mc_versions, list):
            for ver in mc_versions:
                logs.extend(mod_manager.sync_novaclient_jars(game_dir, str(ver), check_running=check_running))
                logs.extend(mod_manager.ensure_fabric_api(game_dir, str(ver), allow_download=True, check_running=check_running))
        elif isinstance(mc_versions, str) and mc_versions:
            logs.extend(mod_manager.sync_novaclient_jars(game_dir, mc_versions, check_running=check_running))
            logs.extend(mod_manager.ensure_fabric_api(game_dir, mc_versions, allow_download=True, check_running=check_running))
        else:
            for item in pending_before["mod_updates"]:
                if item.get("kind") == "dependency":
                    logs.extend(mod_manager.ensure_fabric_api(game_dir, item["mc_version"], allow_download=True, check_running=check_running))
                else:
                    logs.extend(mod_manager.sync_novaclient_jars(game_dir, item["mc_version"], check_running=check_running))

    launcher_updated = False
    launcher_restarting = False
    staged = pending_before.get("launcher_update")
    if apply_launcher and staged:
        target_exe = Path(staged["target_path"])
        staged_exe = Path(staged["staged_path"])
        meta_file = staged_exe.parent / "pending_launcher_update.json"
        if getattr(sys, "frozen", False) and spawn_restart and os.name == "nt":
            _spawn_windows_self_updater(staged_exe, target_exe, meta_file)
            launcher_restarting = True
            logs.append("[Launcher] Đã xác nhận cập nhật NovaLauncher.exe — đang khởi động lại...")
        else:
            target_exe.parent.mkdir(parents=True, exist_ok=True)
            old_exe = target_exe.with_name(target_exe.name + ".old")
            if old_exe.exists():
                try:
                    old_exe.unlink()
                except OSError:
                    pass
            try:
                shutil.copy2(staged_exe, target_exe)
            except OSError:
                if target_exe.exists():
                    os.replace(target_exe, old_exe)
                    shutil.copy2(staged_exe, target_exe)
                    try:
                        old_exe.unlink()
                    except OSError:
                        pass
                else:
                    raise
            clear_staged_launcher_update(install_exe=target_exe, staged_dir=staged_exe.parent)
            launcher_updated = True
            logs.append(f"[Launcher] Đã cập nhật {target_exe.name} thành công.")

    pending_after = collect_pending_updates(
        game_dir,
        session_running=False,
        install_exe=install_exe,
        staged_dir=staged_dir,
        check_running=check_running,
    )
    return {
        "ok": True,
        "deferred": False,
        "mc_running": False,
        "logs": logs,
        "launcher_updated": launcher_updated,
        "launcher_restarting": launcher_restarting,
        "pending_updates": pending_after,
    }
