"""NovaLauncher Hybrid Desktop Backend (Starlette + Uvicorn + WebView2 / Microsoft Edge --app window)."""

from __future__ import annotations

import ctypes
import json
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import sys
import threading
import time
import traceback
import urllib.request
import webbrowser
import zipfile

FROZEN = getattr(sys, "frozen", False)
BUNDLE_DIR = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
APPDATA = Path(os.environ.get("APPDATA", str(Path.home() / "AppData" / "Roaming")))
SOURCE_DIR = Path(__file__).resolve().parent
LAUNCHER_DIR = (APPDATA / ".novaclient" / "launcher") if FROZEN else SOURCE_DIR
LAUNCHER_DIR.mkdir(parents=True, exist_ok=True)

STATIC_DIR = BUNDLE_DIR / "static"
SETTINGS_FILE = LAUNCHER_DIR / "launcher_settings.json"
LOG_FILE = LAUNCHER_DIR / "launcher_runtime.log"
MAX_RUNTIME_LOG_BYTES = 1_500_000
_SETTINGS_LOCK = threading.RLock()
_LAUNCH_LOCK = threading.Lock()
_LOG_LOCK = threading.Lock()
_log_stream = None


def _rotate_runtime_log_locked(max_bytes: int = MAX_RUNTIME_LOG_BYTES) -> None:
    """Keep active launcher_runtime.log bounded via single .1 backup rotation."""
    global _log_stream
    if not LOG_FILE.is_file():
        return
    try:
        if LOG_FILE.stat().st_size <= max_bytes:
            return
    except OSError:
        return
    reopen_stream = False
    if _log_stream is not None:
        try:
            _log_stream.flush()
            _log_stream.close()
            reopen_stream = True
        except OSError:
            pass
    backup = LOG_FILE.with_name(f"{LOG_FILE.name}.1")
    try:
        os.replace(LOG_FILE, backup)
    except OSError:
        pass
    if reopen_stream:
        try:
            _log_stream = open(LOG_FILE, "a", encoding="utf-8", buffering=1)
            if sys.stdout is None or getattr(sys.stdout, "closed", False):
                sys.stdout = _log_stream
            if sys.stderr is None or getattr(sys.stderr, "closed", False):
                sys.stderr = _log_stream
        except OSError:
            _log_stream = None


def _write_runtime_log(text: str) -> None:
    """Thread-safe, size-bounded append helper for launcher runtime logging."""
    with _LOG_LOCK:
        _rotate_runtime_log_locked()
        LOG_FILE.parent.mkdir(parents=True, exist_ok=True)
        with open(LOG_FILE, "a", encoding="utf-8") as fh:
            fh.write(text)


if FROZEN and not SETTINGS_FILE.exists():
    for seed in (
        BUNDLE_DIR / "launcher_settings.json",
        Path("d:/mod/files/Resource_Packs_Bundle/NovaLauncher/launcher_settings.json"),
    ):
        if seed.is_file():
            try:
                shutil.copy2(seed, SETTINGS_FILE)
                break
            except OSError:
                pass

# Windows pythonw/pyw/PyInstaller --windowed sets sys.stdout and sys.stderr to None,
# which crashes uvicorn's logging formatter (`sys.stdout.isatty()`). Redirect safely to a log file.
if sys.stdout is None or sys.stderr is None:
    with _LOG_LOCK:
        _rotate_runtime_log_locked()
        _log_stream = open(LOG_FILE, "a", encoding="utf-8", buffering=1)
        if sys.stdout is None:
            sys.stdout = _log_stream
        if sys.stderr is None:
            sys.stderr = _log_stream

from starlette.applications import Starlette  # noqa: E402
from starlette.requests import Request  # noqa: E402
from starlette.responses import FileResponse, JSONResponse  # noqa: E402
from starlette.routing import Mount, Route  # noqa: E402
from starlette.staticfiles import StaticFiles  # noqa: E402
import uvicorn  # noqa: E402

if str(BUNDLE_DIR) not in sys.path:
    sys.path.insert(0, str(BUNDLE_DIR))

import account_manager  # noqa: E402
import badlion_api  # noqa: E402
import badlion2_runtime  # noqa: E402
import launcher_engine  # noqa: E402
import mod_manager  # noqa: E402
import pack_manager  # noqa: E402
import post_session_optimizer  # noqa: E402
import profile_manager  # noqa: E402
import update_manager  # noqa: E402

SESSION = launcher_engine.GameSessionManager()
_SERVER_REF: dict[str, object] = {"server": None}


def _graceful_restart_exit() -> None:
    try:
        import webview  # type: ignore

        for win in list(getattr(webview, "windows", []) or []):
            try:
                win.destroy()
            except Exception:
                pass
    except Exception:
        pass
    srv = _SERVER_REF.get("server")
    if srv is not None:
        try:
            setattr(srv, "should_exit", True)
        except Exception:
            pass
    time.sleep(0.3)
    if os.name == "nt":
        try:
            import ctypes
            ctypes.windll.kernel32.ExitProcess(0)
        except Exception:
            pass
    os._exit(0)


def _trim_launcher_memory() -> None:
    """Ask Windows to trim idle pages from NovaLauncher while Minecraft is active (Lunar HIDE style)."""
    if os.name != "nt":
        return
    try:
        proc_handle = ctypes.windll.kernel32.GetCurrentProcess()
        ctypes.windll.kernel32.SetProcessWorkingSetSize(proc_handle, ctypes.c_size_t(-1), ctypes.c_size_t(-1))
    except Exception:
        pass


def _set_launcher_window_minimized(minimize: bool) -> None:
    """Minimize WebView2 window on game launch to free Chromium GPU/renderer RAM, restore on exit."""
    try:
        import webview  # type: ignore

        for win in list(getattr(webview, "windows", []) or []):
            try:
                if minimize:
                    win.minimize()
                else:
                    win.restore()
            except Exception:
                pass
    except Exception:
        pass
    if minimize:
        _trim_launcher_memory()


def _on_minecraft_session_exit(*, version_id: str, cwd: str, started_at: float, exit_code: int) -> None:
    _write_runtime_log(f"[{time.strftime('%Y-%m-%d %H:%M:%S')}] Session exit: {version_id} code={exit_code}\n")
    settings = load_settings()
    if settings.get("after_launch_action", "minimize") == "minimize":
        _set_launcher_window_minimized(False)
    if not settings.get("auto_post_optimize", True):
        return
    SESSION.append_log("[Post-Session] Đang tự động đọc log & tối ưu sau phiên chơi...")
    post_session_optimizer.run_post_session_audit(
        Path(cwd),
        since_epoch=started_at,
        version_id=version_id,
        exit_code=exit_code,
        apply_fixes=True,
        check_running=False,
        log_fn=SESSION.append_log,
    )


SESSION.on_exit_callback = _on_minecraft_session_exit


def _default_game_dir() -> Path:
    best_path: Path | None = None
    for _, _, path in launcher_engine.KNOWN_GAME_DIRS:
        if not path.is_dir():
            continue
        versions = launcher_engine.list_versions(path)
        if any(v.get("is_nova_target") and v.get("has_client_jar") for v in versions):
            return path
        if versions and best_path is None:
            best_path = path
    if best_path is not None:
        return best_path
    for _, _, path in launcher_engine.KNOWN_GAME_DIRS:
        if path.is_dir() and (path / "versions").is_dir():
            return path
    return launcher_engine.KNOWN_GAME_DIRS[0][2]


def load_settings() -> dict:
    defaults = {
        "game_dir": str(_default_game_dir()),
        "client_edition": "nova",
        "selected_version": "Forge 1.8.9",
        "badlion_release": "v3.0.0",
        "username": "NovaPlayer",
        "account_history": [],
        "hidden_accounts": [],
        "ram_mb": 2048,
        "jvm_preset": "nova_g1gc",
        "custom_jvm_args": "",
        "java_override": "",
        "width": 1280,
        "height": 720,
        "auto_sync_nova": True,
        "confirm_updates_before_apply": True,
        "auto_post_optimize": True,
        "allow_download": True,
        "after_launch_action": "minimize",
        "prefer_dgpu": True,
        "quick_join_server": "",
        "auto_cluster_jvm": True,
        "cluster_profiles": {},
    }
    with _SETTINGS_LOCK:
        if SETTINGS_FILE.is_file():
            try:
                loaded = json.loads(SETTINGS_FILE.read_text(encoding="utf-8"))
                if isinstance(loaded, dict):
                    defaults.update(loaded)
            except Exception:
                pass
        if not isinstance(defaults.get("account_history"), list):
            defaults["account_history"] = []
        if not isinstance(defaults.get("hidden_accounts"), list):
            defaults["hidden_accounts"] = []
        if not isinstance(defaults.get("cluster_profiles"), dict):
            defaults["cluster_profiles"] = {}
        defaults["prefer_dgpu"] = bool(defaults.get("prefer_dgpu", True))
        defaults["auto_cluster_jvm"] = bool(defaults.get("auto_cluster_jvm", True))
        raw_qjs = str(defaults.get("quick_join_server") or "").strip()
        parsed_qjs = launcher_engine.parse_quick_join_server(raw_qjs)
        defaults["quick_join_server"] = (
            (parsed_qjs[0] if parsed_qjs[1] == 25565 else f"{parsed_qjs[0]}:{parsed_qjs[1]}")
            if parsed_qjs
            else ""
        )
        for int_key, fallback, lo, hi in (
            ("ram_mb", 2048, 512, 65536),
            ("width", 1280, 320, 7680),
            ("height", 720, 240, 4320),
        ):
            try:
                defaults[int_key] = max(lo, min(hi, int(defaults.get(int_key, fallback))))
            except (TypeError, ValueError):
                defaults[int_key] = fallback

        cur_gdir = Path(defaults.get("game_dir", ""))
        known_paths = [p for _, _, p in launcher_engine.KNOWN_GAME_DIRS]
        if cur_gdir in known_paths and (not cur_gdir.is_dir() or not launcher_engine.list_versions(cur_gdir)):
            best_dir = _default_game_dir()
            if launcher_engine.list_versions(best_dir):
                defaults["game_dir"] = str(best_dir)

        if not str(defaults.get("selected_version", "")).strip():
            defaults["selected_version"] = "1.8.9-forge1.8.9-11.15.1.2318-1.8.9"

        return defaults


def save_settings(updates: dict) -> dict:
    with _SETTINGS_LOCK:
        cur = load_settings()
        for k in cur:
            if k in updates:
                cur[k] = updates[k]
        cur["client_edition"] = "badlion" if cur.get("client_edition") == "badlion" else "nova"
        cur["badlion_release"] = badlion2_runtime.resolve_release(cur.get("badlion_release"))["tag"]
        cur["username"] = launcher_engine.sanitize_username(cur.get("username"), default="NovaPlayer")
        cur["prefer_dgpu"] = bool(cur.get("prefer_dgpu", True))
        cur["auto_cluster_jvm"] = bool(cur.get("auto_cluster_jvm", True))
        if not isinstance(cur.get("cluster_profiles"), dict):
            cur["cluster_profiles"] = {}
        if "quick_join_server" in updates:
            raw_qjs = str(updates.get("quick_join_server") or "").strip()
            parsed_qjs = launcher_engine.parse_quick_join_server(raw_qjs)
            cur["quick_join_server"] = (
                (parsed_qjs[0] if parsed_qjs[1] == 25565 else f"{parsed_qjs[0]}:{parsed_qjs[1]}")
                if parsed_qjs
                else ""
            )
        for int_key, fallback, lo, hi in (
            ("ram_mb", 2048, 512, 65536),
            ("width", 1280, 320, 7680),
            ("height", 720, 240, 4320),
        ):
            try:
                cur[int_key] = max(lo, min(hi, int(cur.get(int_key, fallback))))
            except (TypeError, ValueError):
                cur[int_key] = fallback
        if cur["auto_cluster_jvm"] and ("ram_mb" in updates or "jvm_preset" in updates) and "cluster_profiles" not in updates:
            inferred_mc = launcher_engine.extract_mc_version(str(cur.get("selected_version", ""))) or "1.8.9"
            ckey = launcher_engine.get_cluster_key(cur["client_edition"], inferred_mc)
            cprof = dict(cur["cluster_profiles"].get(ckey) or {})
            if "ram_mb" in updates:
                cprof["ram_mb"] = cur["ram_mb"]
            if "jvm_preset" in updates:
                cprof["jvm_preset"] = cur["jvm_preset"]
            cur["cluster_profiles"][ckey] = cprof
        if "username" in updates and "account_history" not in updates and "hidden_accounts" not in updates:
            _, cur = account_manager.record_account_in_settings(cur, cur["username"], select=True)
        launcher_engine.atomic_write_text(SETTINGS_FILE, json.dumps(cur, indent=2, ensure_ascii=False))
        return cur


def _update_settings(mutator) -> tuple[object, dict]:
    """Run a read-modify-save settings transaction atomically under _SETTINGS_LOCK."""
    with _SETTINGS_LOCK:
        cur = load_settings()
        result, updated = mutator(cur)
        saved = save_settings(updated)
        return result, saved


def _active_game_dir(req_dir: str | None = None) -> Path:
    if req_dir:
        p = Path(req_dir)
    else:
        p = Path(load_settings()["game_dir"])
    p.mkdir(parents=True, exist_ok=True)
    return p


def _build_badlion2_compat(game_dir: Path, settings: dict, runtimes: list[dict], badlion2_status: dict) -> list[dict]:
    checks: list[dict] = []
    tag = badlion2_status["selected_release"]
    if badlion2_status["selected_installed"]:
        checks.append({
            "level": "ok",
            "title": f"Badlion {tag} badlion-all.jar sẵn sàng",
            "detail": badlion2_status["selected_jar_path"],
        })
    else:
        checks.append({
            "level": "warn",
            "title": f"Chưa tải Badlion {tag} (~286 MB)",
            "detail": "Bấm 'Tải Badlion 2.0.0' hoặc bấm Khởi Chạy để tự động tải từ GitHub SirHumza/Badlion-2.0.0.",
        })

    j8 = launcher_engine.pick_best_java(runtimes, 8, settings.get("java_override", ""))
    checks.append({
        "level": "ok" if j8 else "err",
        "title": f"Java 8: {j8['label']}" if j8 else "Thiếu Java 8 (Bắt buộc cho Badlion 2.0.0)",
        "detail": "Badlion 2.0.0 (MC 1.8.9 + OptiFine 1.8.8) yêu cầu Java 8.",
    })

    ram_mb = int(settings.get("ram_mb", 2048))
    if ram_mb < 3072:
        checks.append({
            "level": "warn",
            "title": f"RAM hiện tại {ram_mb} MB — Khuyên dùng >= 3072 MB",
            "detail": "Badlion 2.0.0 chứa toàn bộ texture cosmetic; NovaLauncher sẽ tự nâng Xmx tối thiểu 3072 MB khi chạy Badlion.",
        })
    else:
        checks.append({
            "level": "ok",
            "title": f"RAM {ram_mb} MB đạt chuẩn Badlion 2.0.0",
            "detail": "Đủ dung lượng bộ nhớ cho toàn bộ HUD, cape & OptiFine 1.8.8.",
        })

    checks.append({
        "level": "warn",
        "title": "Không inject Arsenic / Java Agent ngoài vào Badlion 2.0.0",
        "detail": "badlion-all.jar trộn lẫn tên MCP (attackTargetEntityWithCurrentItem) và SRG (EnchantmentHelper.func_152377_a); inject Arsenic vào server sẽ crash NoSuchMethodError khi đánh.",
    })
    return checks


async def api_index(request: Request):
    return FileResponse(STATIC_DIR / "index.html")


async def api_state(request: Request):
    settings = load_settings()
    game_dir = _active_game_dir(request.query_params.get("game_dir"))
    versions = launcher_engine.list_versions(game_dir)
    runtimes = launcher_engine.find_java_runtimes()

    # Keep selected_version valid if present
    ver_ids = [v["id"] for v in versions]
    selected_ver = settings.get("selected_version", "")
    if ver_ids and selected_ver not in ver_ids:
        forge_189 = next((v["id"] for v in versions if v.get("loader") == "Forge" and v.get("mc_version") == "1.8.9"), None)
        selected_ver = forge_189 or ver_ids[0]
        try:
            save_settings({"selected_version": selected_ver})
        except Exception:
            pass

    selected_meta = next((v for v in versions if v["id"] == selected_ver), None)
    audit_mc = selected_meta["mc_version"] if selected_meta else "1.8.9"
    badlion2_status = badlion2_runtime.get_status(settings.get("badlion_release", "v3.0.0"))

    if settings.get("client_edition") == "badlion":
        compat = _build_badlion2_compat(game_dir, settings, runtimes, badlion2_status)
    else:
        compat = mod_manager.run_compatibility_audit(game_dir, audit_mc)

    known_dirs = [
        {
            "key": k,
            "label": lbl,
            "path": str(p),
            "exists": p.is_dir(),
            "has_versions": bool(versions) if p == game_dir else bool(launcher_engine.list_versions(p)),
        }
        for k, lbl, p in launcher_engine.KNOWN_GAME_DIRS
    ]
    active_cluster = launcher_engine.resolve_cluster_settings(
        settings,
        settings.get("client_edition", "nova"),
        "1.8.9" if settings.get("client_edition") == "badlion" else audit_mc,
    )
    shots_dir = game_dir / "screenshots"
    screenshots_count = sum(1 for p in shots_dir.glob("*.png")) if shots_dir.is_dir() else 0

    return JSONResponse({
        "settings": {**settings, "selected_version": selected_ver},
        "active_cluster": active_cluster,
        "screenshots_count": screenshots_count,
        "game_dir": str(game_dir),
        "known_dirs": known_dirs,
        "versions": versions,
        "runtimes": runtimes,
        "accounts": account_manager.list_accounts(game_dir, settings),
        "nova_sync": mod_manager.get_novaclient_sync_status(game_dir),
        "pending_updates": update_manager.collect_pending_updates(
            game_dir,
            selected_mc_version="" if settings.get("client_edition") == "badlion" else audit_mc,
            session_running=bool(SESSION.status().get("running")),
        ),
        "active_packs": pack_manager.get_preserved_resource_packs(
            game_dir,
            "1.8.9" if settings.get("client_edition") == "badlion" else audit_mc,
        ),
        "compatibility": compat,
        "profiles": profile_manager.list_profiles(game_dir),
        "active_cosmetics": _get_active_cosmetics(game_dir),
        "ui_scale": profile_manager.get_ui_scale_config(game_dir),
        "badlion_policy": badlion_api.read_live_policy(game_dir),
        "badlion_catalog": badlion_api.BADLION_MOD_CATALOG,
        "badlion2": badlion2_status,
        "post_session": post_session_optimizer.get_latest_report(),
        "session": SESSION.status(),
    })


async def api_save_settings(request: Request):
    body = await request.json()
    saved = save_settings(body)
    return JSONResponse({"ok": True, "settings": saved})


def _accounts_response(settings: dict, game_dir: Path, **extra) -> JSONResponse:
    return JSONResponse({
        "ok": True,
        "username": settings["username"],
        "settings": settings,
        "accounts": account_manager.list_accounts(game_dir, settings),
        **extra,
    })


async def api_accounts_list(request: Request):
    settings = load_settings()
    game_dir = _active_game_dir(request.query_params.get("game_dir"))
    return _accounts_response(settings, game_dir)


async def api_accounts_select(request: Request):
    body = await request.json()
    raw = str(body.get("username", ""))
    try:
        clean, saved = _update_settings(
            lambda cur: account_manager.record_account_in_settings(cur, raw, select=True)
        )
    except ValueError as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)
    game_dir = _active_game_dir(body.get("game_dir"))
    return _accounts_response(saved, game_dir, selected=clean)


async def api_accounts_add(request: Request):
    body = await request.json()
    raw = str(body.get("username", ""))
    select = bool(body.get("select", True))
    try:
        clean, saved = _update_settings(
            lambda cur: account_manager.record_account_in_settings(cur, raw, select=select, strict=True)
        )
    except ValueError as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)
    game_dir = _active_game_dir(body.get("game_dir"))
    return _accounts_response(saved, game_dir, added=clean)


async def api_accounts_remove(request: Request):
    body = await request.json()
    raw = str(body.get("username", ""))
    game_dir = _active_game_dir(body.get("game_dir"))
    try:
        _, saved = _update_settings(
            lambda cur: account_manager.remove_account_from_settings(cur, raw, game_dir)
        )
    except ValueError as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)
    return _accounts_response(saved, game_dir)


async def api_accounts_rescan(request: Request):
    body = {}
    try:
        body = await request.json()
    except Exception:
        pass
    game_dir = _active_game_dir(body.get("game_dir") if isinstance(body, dict) else None)
    _, saved = _update_settings(lambda cur: (None, {**cur, "hidden_accounts": []}))
    accounts = account_manager.list_accounts(game_dir, saved)
    legacy_count = sum(1 for a in accounts if "legacy" in a.get("sources", []) or "forge_cache" in a.get("sources", []))
    return _accounts_response(saved, game_dir, legacy_count=legacy_count)


async def api_launch(request: Request):
    body = await request.json()
    dry_run = bool(body.get("dry_run", False))

    if not dry_run:
        if not _LAUNCH_LOCK.acquire(blocking=False):
            return JSONResponse(
                {"ok": False, "error": "Yêu cầu khởi chạy khác đang được xử lý, vui lòng đợi."},
                status_code=409,
            )
    try:
        if not dry_run and SESSION.is_running():
            st = SESSION.status()
            return JSONResponse(
                {
                    "ok": False,
                    "error": f"Minecraft ({st.get('active_version') or 'active'}) đang chạy! Hãy tắt game trước khi mở lại.",
                },
                status_code=409,
            )

        settings = load_settings() if dry_run else save_settings(body)
        if dry_run:
            temp_settings = dict(settings)
            for k in temp_settings:
                if k in body:
                    temp_settings[k] = body[k]
            settings = temp_settings
        game_dir = _active_game_dir(settings["game_dir"])
        edition = "badlion" if settings.get("client_edition") == "badlion" else "nova"

        if edition == "badlion":
            tag = badlion2_runtime.resolve_release(settings.get("badlion_release"))["tag"]
            if not dry_run and not badlion2_runtime.find_existing_jar(tag):
                if settings.get("allow_download", True):
                    dl = badlion2_runtime.start_download(tag, log_fn=SESSION.append_log)
                    return JSONResponse({
                        "ok": True,
                        "downloading": True,
                        **dl,
                        "badlion2": badlion2_runtime.get_status(tag),
                    })
                raise FileNotFoundError(
                    f"Chưa có Badlion {tag} (badlion-all.jar). Hãy bấm 'Tải Badlion 2.0.0' hoặc bật tự tải thư viện."
                )

            cluster_cfg = launcher_engine.resolve_cluster_settings(settings, "badlion", "1.8.9")
            eff_ram = int(body["ram_mb"]) if "ram_mb" in body else int(cluster_cfg["ram_mb"])
            eff_preset = str(body["jvm_preset"]) if "jvm_preset" in body else str(cluster_cfg["jvm_preset"])
            qjs = str(body.get("quick_join_server", settings.get("quick_join_server", "")) or "")
            prefer_dgpu = bool(body.get("prefer_dgpu", settings.get("prefer_dgpu", True)))

            spec = badlion2_runtime.build_launch_spec(
                game_dir=game_dir,
                tag=tag,
                username=settings["username"],
                ram_mb=eff_ram,
                jvm_preset=eff_preset,
                custom_jvm_args=settings["custom_jvm_args"],
                java_override=settings["java_override"],
                width=int(settings["width"]),
                height=int(settings["height"]),
                allow_download=bool(settings.get("allow_download", True)) and not dry_run,
                quick_join_server=qjs,
                prefer_dgpu=prefer_dgpu,
                log_fn=SESSION.append_log,
            )
            spec["cluster"] = cluster_cfg
            if dry_run:
                return JSONResponse({"ok": True, "dry_run": True, "spec": {**spec, "command": spec["command"][:24] + ["..."]}})
            rp_res = pack_manager.preserve_or_restore_resource_packs(game_dir, mc_version="1.8.9", check_running=False)
            if rp_res.get("restored"):
                SESSION.append_log(f"[ResourcePack] Đã giữ/khôi phục pack phiên trước: {', '.join(rp_res['packs'])}")
            started = SESSION.launch(spec)
            _write_runtime_log(
                f"[{time.strftime('%Y-%m-%d %H:%M:%S')}] Launch Badlion {tag} user={settings['username']} pid={started.get('pid')}\n"
            )
            if settings.get("after_launch_action", "minimize") == "minimize":
                threading.Timer(1.2, _set_launcher_window_minimized, args=(True,)).start()
            return JSONResponse({"ok": True, **started})

        version_id = (str(body.get("selected_version") or settings.get("selected_version") or "")).strip()
        if not version_id:
            return JSONResponse({
                "ok": False,
                "error": f"Chưa chọn phiên bản Minecraft nào trong '{game_dir}'. Vui lòng chọn phiên bản hoặc chuyển sang thư mục Game có chứa phiên bản (ví dụ: Official .minecraft) ở cột bên trái."
            }, status_code=400)
        if not dry_run:
            versions = launcher_engine.list_versions(game_dir)
            meta = next((v for v in versions if v["id"] == version_id), None)
            target_mc = meta["mc_version"] if meta and meta["is_nova_target"] else ""
            update_action = str(body.get("update_action", "")).lower()
            if target_mc and update_action != "skip":
                pending = update_manager.collect_pending_updates(
                    game_dir,
                    selected_mc_version=target_mc,
                    session_running=bool(SESSION.status().get("running")),
                )
                target_needs_update = any(m["mc_version"] == target_mc for m in pending["mod_updates"])
                if target_needs_update:
                    if update_action == "apply":
                        applied = update_manager.apply_confirmed_updates(
                            game_dir,
                            confirmed=True,
                            apply_mods=True,
                            mc_versions=[target_mc],
                            apply_launcher=False,
                            session_running=bool(SESSION.status().get("running")),
                        )
                        if not applied.get("ok"):
                            return JSONResponse(applied, status_code=409)
                        for ln in applied.get("logs", []):
                            SESSION.append_log(ln)
                    elif settings.get("confirm_updates_before_apply", True):
                        return JSONResponse({
                            "ok": True,
                            "needs_update_confirm": True,
                            "target_mc": target_mc,
                            "pending_updates": pending,
                        })
                    elif settings.get("auto_sync_nova", True):
                        for ln in mod_manager.sync_novaclient_jars(game_dir, target_mc):
                            SESSION.append_log(ln)
            for ln in mod_manager.remove_conflicting_fdpclient(game_dir, check_running=False):
                SESSION.append_log(ln)
            if meta and meta["loader"] == "Forge" and meta["mc_version"] == "1.8.9":
                if settings.get("auto_sync_nova", True) or settings.get("auto_post_optimize", True):
                    for ln in mod_manager.disable_conflicting_rpo_189(game_dir):
                        SESSION.append_log(ln)
                for ln in launcher_engine.apply_smooth_lobby_189_configs(game_dir):
                    SESSION.append_log(ln)
            elif meta and meta["loader"] == "Fabric":
                for ln in mod_manager.ensure_fabric_api(
                    game_dir,
                    meta["mc_version"],
                    allow_download=bool(settings.get("allow_download", True)),
                    check_running=False,
                    log_fn=SESSION.append_log,
                ):
                    SESSION.append_log(ln)
            rp_mc = meta["mc_version"] if meta else "1.8.9"
            rp_res = pack_manager.preserve_or_restore_resource_packs(game_dir, mc_version=rp_mc, check_running=False)
            if rp_res.get("restored"):
                SESSION.append_log(f"[ResourcePack] Đã giữ/khôi phục pack phiên trước: {', '.join(rp_res['packs'])}")

        inferred_mc = launcher_engine.extract_mc_version(version_id) or "1.8.9"
        cluster_cfg = launcher_engine.resolve_cluster_settings(settings, "nova", inferred_mc)
        eff_ram = int(body["ram_mb"]) if "ram_mb" in body else int(cluster_cfg["ram_mb"])
        eff_preset = str(body["jvm_preset"]) if "jvm_preset" in body else str(cluster_cfg["jvm_preset"])
        qjs = str(body.get("quick_join_server", settings.get("quick_join_server", "")) or "")
        prefer_dgpu = bool(body.get("prefer_dgpu", settings.get("prefer_dgpu", True)))

        spec = launcher_engine.build_launch_spec(
            game_dir=game_dir,
            version_id=version_id,
            username=settings["username"],
            ram_mb=eff_ram,
            jvm_preset=eff_preset,
            custom_jvm_args=settings["custom_jvm_args"],
            java_override=settings["java_override"],
            width=int(settings["width"]),
            height=int(settings["height"]),
            allow_download=bool(settings.get("allow_download", True)) and not dry_run,
            quick_join_server=qjs,
            prefer_dgpu=prefer_dgpu,
            log_fn=SESSION.append_log,
        )
        spec["cluster"] = cluster_cfg
        if dry_run:
            return JSONResponse({"ok": True, "dry_run": True, "spec": {**spec, "command": spec["command"][:24] + ["..."]}})
        started = SESSION.launch(spec)
        _write_runtime_log(
            f"[{time.strftime('%Y-%m-%d %H:%M:%S')}] Launch {version_id} user={settings['username']} ram={settings['ram_mb']}MB pid={started.get('pid')}\n"
        )
        if settings.get("after_launch_action", "minimize") == "minimize":
            threading.Timer(1.2, _set_launcher_window_minimized, args=(True,)).start()
        return JSONResponse({"ok": True, **started})
    except RuntimeError as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=409)
    except Exception as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)
    finally:
        if not dry_run and _LAUNCH_LOCK.locked():
            try:
                _LAUNCH_LOCK.release()
            except RuntimeError:
                pass


async def api_stop(request: Request):
    stopped = SESSION.stop()
    return JSONResponse({"ok": stopped})


async def api_logs(request: Request):
    return JSONResponse(SESSION.status())


async def api_mods_list(request: Request):
    game_dir = _active_game_dir()
    folder = request.query_params.get("folder", "1.8.9")
    return JSONResponse({
        **mod_manager.list_mods(game_dir, folder),
        "nova_sync": mod_manager.get_novaclient_sync_status(game_dir),
        "compatibility": mod_manager.run_compatibility_audit(game_dir, mod_manager.mc_ver_normalize(folder)),
    })


def _is_game_active() -> bool:
    return bool(SESSION.is_running() or profile_manager._is_minecraft_running())


def _safe_mod_folder(game_dir: Path, raw_folder: str) -> str:
    clean = str(raw_folder or "").strip()
    if not clean or not re.fullmatch(r"[A-Za-z0-9._-]+", clean) or clean in (".", "..") or ".." in clean:
        raise ValueError(f"Thư mục mod không hợp lệ: {raw_folder!r}")
    mods_root = (game_dir / "mods").resolve()
    target = (mods_root / clean).resolve()
    if mods_root not in target.parents:
        raise ValueError(f"Đường dẫn thư mục mod không hợp lệ: {raw_folder!r}")
    return clean


async def api_mods_sync(request: Request):
    body = await request.json()
    game_dir = _active_game_dir()
    target = body.get("mc_version", "all")
    if _is_game_active():
        logs = ["[Trì hoãn] Minecraft đang mở — giữ nguyên mod hiện tại cho tới khi thoát game."]
        blocked = True
    else:
        logs = mod_manager.sync_novaclient_jars(game_dir, target, check_running=False)
        blocked = any("Minecraft đang mở" in ln for ln in logs)
    return JSONResponse({
        "ok": True,
        "deferred": blocked,
        "logs": logs,
        "nova_sync": mod_manager.get_novaclient_sync_status(game_dir),
        "pending_updates": update_manager.collect_pending_updates(
            game_dir,
            session_running=bool(SESSION.status().get("running")),
        ),
    })


async def api_mods_toggle(request: Request):
    if _is_game_active():
        return JSONResponse(
            {"ok": False, "error": "Minecraft đang chạy — tắt game trước khi bật/tắt mod để tránh hỏng file JAR."},
            status_code=409,
        )
    body = await request.json()
    game_dir = _active_game_dir()
    try:
        folder = _safe_mod_folder(game_dir, body.get("folder", ""))
        res = mod_manager.toggle_mod(game_dir, folder, str(body.get("filename", "")))
        return JSONResponse({"ok": True, **res})
    except FileNotFoundError as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=404)
    except (ValueError, OSError) as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


async def api_mods_delete(request: Request):
    if _is_game_active():
        return JSONResponse(
            {"ok": False, "error": "Minecraft đang chạy — tắt game trước khi xóa mod để tránh hỏng file JAR."},
            status_code=409,
        )
    body = await request.json()
    game_dir = _active_game_dir()
    try:
        folder = _safe_mod_folder(game_dir, body.get("folder", ""))
        ok = mod_manager.delete_mod(game_dir, folder, str(body.get("filename", "")))
        if not ok:
            return JSONResponse({"ok": False, "error": "Không tìm thấy file mod cần xóa."}, status_code=404)
        return JSONResponse({"ok": True})
    except (ValueError, OSError) as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


async def api_mods_organize(request: Request):
    if _is_game_active():
        return JSONResponse(
            {"ok": False, "error": "Minecraft đang chạy — tắt game trước khi sắp xếp lại thư mục mods."},
            status_code=409,
        )
    game_dir = _active_game_dir()
    logs = mod_manager.organize_mods(game_dir)
    return JSONResponse({"ok": True, "logs": logs})


async def api_mods_upload(request: Request):
    form = await request.form()
    folder_raw = str(form.get("folder", "1.8.9"))
    mode = str(form.get("mode", "auto"))
    up = form.get("file")
    if up is None:
        return JSONResponse({"ok": False, "error": "Chưa chọn file mod"}, status_code=400)

    if _is_game_active():
        await up.close()
        return JSONResponse(
            {"ok": False, "error": "Minecraft đang chạy — tắt game trước khi tải mod vào thư mục mods."},
            status_code=409,
        )

    game_dir = _active_game_dir()
    tmp_dir = game_dir / "mods" / "_tmp_upload"
    tmp_file = None
    try:
        folder = _safe_mod_folder(game_dir, folder_raw)
        safe_name = Path(str(getattr(up, "filename", "") or "uploaded_mod.jar")).name
        if not safe_name or safe_name in (".", ".."):
            return JSONResponse({"ok": False, "error": "Tên file không hợp lệ"}, status_code=400)

        tmp_dir.mkdir(parents=True, exist_ok=True)
        raw = await up.read()
        tmp_file = tmp_dir / safe_name
        tmp_file.write_bytes(raw)

        if mode == "selected":
            dest = game_dir / "mods" / folder
            dest.mkdir(parents=True, exist_ok=True)
            final = dest / tmp_file.name
            tmp_file.replace(final)
            msg = f"Đã thêm {final.name} vào mods/{folder}/"
        else:
            ftype, candidates, reason = mod_manager.classify_file(tmp_file)
            if ftype == "resourcepack":
                sub = _safe_mod_folder(game_dir, candidates[0]) if candidates and candidates[0] else ""
                dest = game_dir / "resourcepacks" / sub if sub else game_dir / "resourcepacks"
                dest.mkdir(parents=True, exist_ok=True)
                final = dest / tmp_file.name
                tmp_file.replace(final)
                msg = f"Resource Pack: {final.name} -> resourcepacks/{sub} ({reason})"
            else:
                cand = candidates[0] if candidates else folder
                target_folder = _safe_mod_folder(game_dir, cand)
                dest = game_dir / "mods" / target_folder
                dest.mkdir(parents=True, exist_ok=True)
                final = dest / tmp_file.name
                tmp_file.replace(final)
                msg = f"Mod: {final.name} -> mods/{target_folder}/ ({reason})"
        return JSONResponse({"ok": True, "message": msg})
    except Exception as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)
    finally:
        try:
            await up.close()
        except Exception:
            pass
        if tmp_file is not None and tmp_file.exists():
            try:
                tmp_file.unlink()
            except OSError:
                pass
        if tmp_dir.is_dir():
            try:
                tmp_dir.rmdir()
            except OSError:
                pass


async def api_profiles_apply(request: Request):
    body = await request.json()
    game_dir = _active_game_dir()
    if body.get("preset"):
        res = profile_manager.apply_preset(game_dir, body["preset"])
    else:
        res = profile_manager.apply_profile(game_dir, body["file"])
    return JSONResponse({"ok": True, **res, "profiles": profile_manager.list_profiles(game_dir)})


async def api_profiles_import(request: Request):
    form = await request.form()
    up = form.get("file")
    if up is None:
        return JSONResponse({"ok": False, "error": "Chưa chọn file .zip / .json"}, status_code=400)
    game_dir = _active_game_dir()
    try:
        raw = await up.read()
        res = profile_manager.import_profile_bytes(game_dir, up.filename, raw)
        return JSONResponse({"ok": True, **res, "profiles": profile_manager.list_profiles(game_dir)})
    except (ValueError, zipfile.BadZipFile, OSError) as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)
    finally:
        try:
            await up.close()
        except Exception:
            pass


async def api_profiles_hardware(request: Request):
    game_dir = _active_game_dir()
    res = profile_manager.generate_and_apply_hardware_profile(game_dir)
    saved = save_settings({
        "ram_mb": res["recommended_ram_mb"],
        "jvm_preset": res["recommended_jvm_preset"],
    })
    return JSONResponse({
        "ok": True,
        **res,
        "settings": saved,
        "profiles": profile_manager.list_profiles(game_dir),
    })


async def api_packs_list(request: Request):
    game_dir = _active_game_dir()
    return JSONResponse(pack_manager.list_packs(game_dir))


async def api_packs_install(request: Request):
    body = await request.json()
    game_dir = _active_game_dir()
    res = pack_manager.install_bundled_pack(game_dir, body["source_rel"], body.get("subfolder", "1.8.9"))
    return JSONResponse({"ok": True, **res, "packs": pack_manager.list_packs(game_dir)})


async def api_badlion_generate(request: Request):
    body = await request.json()
    game_dir = _active_game_dir()
    cfg = badlion_api.build_server_config(body)
    saved_path = None
    if body.get("save_preview"):
        saved_path = str(badlion_api.save_test_policy(game_dir, cfg))
    return JSONResponse({
        "ok": True,
        "config": cfg,
        "saved_path": saved_path,
        "live_policy": badlion_api.read_live_policy(game_dir),
    })


async def api_badlion_clear(request: Request):
    game_dir = _active_game_dir()
    policy_file = game_dir / "config" / "novaclient" / "server_policy.json"
    if policy_file.is_file():
        launcher_engine.atomic_write_text(
            policy_file,
            json.dumps({"active": False, "lockedModules": [], "rawDisallowed": []}, indent=2),
        )
    return JSONResponse({"ok": True, "live_policy": badlion_api.read_live_policy(game_dir)})


async def api_badlion2_status(request: Request):
    settings = load_settings()
    tag = request.query_params.get("tag") or settings.get("badlion_release", "v3.0.0")
    return JSONResponse({"ok": True, **badlion2_runtime.get_status(tag)})


async def api_badlion2_install(request: Request):
    body = await request.json() if request.headers.get("content-length", "0") != "0" else {}
    settings = load_settings()
    tag = (body or {}).get("tag") or settings.get("badlion_release", "v3.0.0")
    res = badlion2_runtime.start_download(tag, log_fn=SESSION.append_log)
    return JSONResponse({"ok": True, **res, "badlion2": badlion2_runtime.get_status(tag)})


async def api_post_session_latest(request: Request):
    return JSONResponse({"ok": True, "report": post_session_optimizer.get_latest_report()})


async def api_post_session_run(request: Request):
    try:
        game_dir = _active_game_dir()
        report = post_session_optimizer.run_post_session_audit(
            game_dir,
            apply_fixes=True,
            check_running=True,
            log_fn=SESSION.append_log,
        )
        return JSONResponse({"ok": True, "report": report})
    except Exception as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


async def api_updates_status(request: Request):
    settings = load_settings()
    game_dir = _active_game_dir(request.query_params.get("game_dir"))
    selected_mc = ""
    if settings.get("client_edition") != "badlion":
        versions = launcher_engine.list_versions(game_dir)
        meta = next((v for v in versions if v["id"] == settings.get("selected_version", "")), None)
        selected_mc = meta["mc_version"] if meta else ""
    pending = update_manager.collect_pending_updates(
        game_dir,
        selected_mc_version=selected_mc,
        session_running=bool(SESSION.status().get("running")),
    )
    return JSONResponse({"ok": True, "pending_updates": pending})


async def api_updates_apply(request: Request):
    body = {}
    try:
        body = await request.json()
    except Exception:
        body = {}
    confirmed = bool(body.get("confirmed", False))
    if not confirmed:
        return JSONResponse(
            {"ok": False, "error": "Cần xác nhận từ người dùng trước khi áp dụng bản cập nhật."},
            status_code=400,
        )
    game_dir = _active_game_dir(body.get("game_dir"))
    try:
        res = update_manager.apply_confirmed_updates(
            game_dir,
            confirmed=True,
            apply_mods=bool(body.get("apply_mods", True)),
            mc_versions=body.get("mc_versions"),
            apply_launcher=bool(body.get("apply_launcher", True)),
            check_running=bool(body.get("check_running", True)),
            session_running=bool(SESSION.status().get("running")),
            spawn_restart=bool(body.get("spawn_restart", True)),
        )
        for ln in res.get("logs", []):
            SESSION.append_log(ln)
        if not res.get("ok"):
            return JSONResponse(res, status_code=409)
        res["nova_sync"] = mod_manager.get_novaclient_sync_status(game_dir)
        if res.get("launcher_restarting"):
            threading.Timer(0.45, _graceful_restart_exit).start()
        return JSONResponse(res)
    except Exception as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


async def api_open_folder(request: Request):
    body = await request.json()
    game_dir = _active_game_dir()
    kind = body.get("kind", "game")
    target = {
        "game": game_dir,
        "mods": game_dir / "mods",
        "resourcepacks": game_dir / "resourcepacks",
        "profiles": game_dir / "config" / "novaclient" / "profiles",
        "editions": badlion2_runtime.BADLION2_ROOT,
        "screenshots": game_dir / "screenshots",
        "crash-reports": game_dir / "crash-reports",
        "logs": game_dir / "logs",
    }.get(kind, game_dir)
    target.mkdir(parents=True, exist_ok=True)
    if os.name == "nt":
        os.startfile(str(target))
    return JSONResponse({"ok": True, "path": str(target)})


def _safe_screenshot_path(game_dir: Path, raw_name: str) -> Path:
    shots_dir = (game_dir / "screenshots").resolve()
    clean = Path(str(raw_name or "")).name
    if not clean or clean in (".", "..") or clean != str(raw_name or "").strip():
        raise ValueError("Tên ảnh chụp màn hình không hợp lệ.")
    if Path(clean).suffix.lower() not in (".png", ".jpg", ".jpeg"):
        raise ValueError("Chỉ hỗ trợ ảnh chụp màn hình định dạng .png/.jpg.")
    target = (shots_dir / clean).resolve()
    if target.parent != shots_dir:
        raise ValueError("Đường dẫn ảnh không hợp lệ.")
    return target


async def api_screenshots_list(request: Request):
    game_dir = _active_game_dir(request.query_params.get("game_dir"))
    shots_dir = game_dir / "screenshots"
    items: list[dict] = []
    if shots_dir.is_dir():
        files = [
            p for p in shots_dir.iterdir()
            if p.is_file() and p.suffix.lower() in (".png", ".jpg", ".jpeg")
        ]
        files.sort(key=lambda p: p.stat().st_mtime, reverse=True)
        for p in files[:120]:
            st = p.stat()
            items.append({
                "name": p.name,
                "size_kb": round(st.st_size / 1024, 1),
                "mtime": st.st_mtime,
                "display_time": time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(st.st_mtime)),
                "url": f"/api/screenshots/view?name={urllib.request.quote(p.name)}",
            })
    return JSONResponse({
        "ok": True,
        "screenshots_dir": str(shots_dir),
        "count": len(items),
        "screenshots": items,
    })


async def api_screenshots_view(request: Request):
    game_dir = _active_game_dir(request.query_params.get("game_dir"))
    try:
        target = _safe_screenshot_path(game_dir, request.query_params.get("name", ""))
        if not target.is_file():
            return JSONResponse({"ok": False, "error": "Không tìm thấy ảnh chụp màn hình."}, status_code=404)
        media = "image/png" if target.suffix.lower() == ".png" else "image/jpeg"
        return FileResponse(target, media_type=media)
    except ValueError as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


async def api_screenshots_copy(request: Request):
    body = await request.json()
    game_dir = _active_game_dir(body.get("game_dir"))
    try:
        target = _safe_screenshot_path(game_dir, str(body.get("name", "")))
        if not target.is_file():
            return JSONResponse({"ok": False, "error": "Không tìm thấy ảnh chụp màn hình."}, status_code=404)
        copied = False
        if os.name == "nt":
            ps_script = (
                "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; "
                "$img = [System.Drawing.Image]::FromFile($env:NOVA_SHOT_PATH); "
                "try { [System.Windows.Forms.Clipboard]::SetImage($img) } finally { $img.Dispose() }"
            )
            env = dict(os.environ)
            env["NOVA_SHOT_PATH"] = str(target)
            proc = subprocess.run(
                ["powershell", "-NoProfile", "-STA", "-Command", ps_script],
                env=env,
                capture_output=True,
                text=True,
                timeout=6,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            copied = proc.returncode == 0
        return JSONResponse({"ok": True, "copied": copied, "name": target.name, "path": str(target)})
    except Exception as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


async def api_screenshots_delete(request: Request):
    body = await request.json()
    game_dir = _active_game_dir(body.get("game_dir"))
    try:
        target = _safe_screenshot_path(game_dir, str(body.get("name", "")))
        if not target.is_file():
            return JSONResponse({"ok": False, "error": "Không tìm thấy ảnh chụp màn hình."}, status_code=404)
        target.unlink()
        return JSONResponse({"ok": True, "deleted": target.name})
    except (ValueError, OSError) as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


def redact_sensitive_log_text(text: str) -> str:
    """Scrub OS usernames, access tokens, JWTs, UUIDs, and public IPs before sharing logs."""
    out = str(text or "")
    # Windows & Unix home directories
    out = re.sub(r"([A-Za-z]:[\\/]+Users[\\/]+)([^\\/\r\n\"']+)", r"\1<REDACTED_USER>", out, flags=re.IGNORECASE)
    out = re.sub(r"(/(?:Users|home)/)([^/\r\n\"']+)", r"\1<REDACTED_USER>", out)
    # JWT tokens
    out = re.sub(r"\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b", "<REDACTED_JWT>", out)
    # Minecraft accessToken / Session ID
    out = re.sub(r"(--accessToken\s+)(\S+)", r"\1<REDACTED_TOKEN>", out, flags=re.IGNORECASE)
    out = re.sub(r'("accessToken"\s*:\s*")([^"]+)(")', r"\1<REDACTED_TOKEN>\3", out, flags=re.IGNORECASE)
    out = re.sub(r"(Session ID is\s+)([^\r\n]+)", r"\1<REDACTED_SESSION>", out, flags=re.IGNORECASE)
    # Dashed & 32-hex UUIDs
    out = re.sub(
        r"\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b",
        "<REDACTED_UUID>",
        out,
    )
    out = re.sub(r"(--uuid\s+)([0-9a-fA-F]{32})\b", r"\1<REDACTED_UUID>", out, flags=re.IGNORECASE)
    # Non-loopback IPv4 addresses
    def _mask_ip(m: re.Match) -> str:
        ip = m.group(0)
        if ip in ("127.0.0.1", "0.0.0.0"):
            return ip
        return "<REDACTED_IP>"

    out = re.sub(r"\b(?:\d{1,3}\.){3}\d{1,3}\b", _mask_ip, out)
    return out


async def api_logs_export_redacted(request: Request):
    body = {}
    try:
        body = await request.json()
    except Exception:
        body = {}
    settings = load_settings()
    game_dir = _active_game_dir(body.get("game_dir") if isinstance(body, dict) else None)
    sess = SESSION.status()
    sections: list[str] = [
        "=== NovaLauncher Safe Diagnostic Log (Redacted) ===",
        f"Edition: {settings.get('client_edition', 'nova')} | Version: {settings.get('selected_version', '')}",
        f"Prefer dGPU: {settings.get('prefer_dgpu', True)} | Auto Cluster JVM: {settings.get('auto_cluster_jvm', True)}",
    ]
    if sess.get("logs"):
        sections.append("\n--- Live Session Console (Tail) ---")
        sections.extend(list(sess["logs"])[-120:])

    latest_log = game_dir / "logs" / "latest.log"
    if latest_log.is_file():
        try:
            raw_lines = latest_log.read_text(encoding="utf-8", errors="replace").splitlines()
            sections.append(f"\n--- logs/latest.log (Last {min(180, len(raw_lines))} lines) ---")
            sections.extend(raw_lines[-180:])
        except OSError:
            pass

    crash_dir = game_dir / "crash-reports"
    if crash_dir.is_dir():
        crashes = sorted(crash_dir.glob("crash-*.txt"), key=lambda p: p.stat().st_mtime, reverse=True)
        if crashes:
            try:
                crash_lines = crashes[0].read_text(encoding="utf-8", errors="replace").splitlines()
                sections.append(f"\n--- Latest Crash Report ({crashes[0].name}) ---")
                sections.extend(crash_lines[:80])
            except OSError:
                pass

    redacted = redact_sensitive_log_text("\n".join(sections))
    return JSONResponse({
        "ok": True,
        "redacted_log": redacted,
        "line_count": len(redacted.splitlines()),
    })


COSMETIC_MODULE_IDS = (
    "cosmetic_headgear",
    "cosmetic_wings",
    "cosmetic_pet",
    "cosmetic_bodywear",
    "cosmetic_aura",
    "cosmetic_cape",
    "cosmetic_halo",
)


def _get_active_cosmetics(game_dir: Path) -> dict:
    cfg = profile_manager.read_config(game_dir)
    mods = cfg.get("modules", {}) if isinstance(cfg.get("modules"), dict) else {}
    out = {}
    for cid in COSMETIC_MODULE_IDS:
        m = mods.get(cid, {}) if isinstance(mods.get(cid), dict) else {}
        s = m.get("settings", {}) if isinstance(m.get("settings"), dict) else {}
        out[cid] = {
            "enabled": bool(m.get("enabled", False)),
            "style": str(s.get("style", "")),
        }
    return out


async def api_cosmetics_equip(request: Request):
    try:
        body = await request.json()
        game_dir = _active_game_dir()
        cfg = profile_manager.read_config(game_dir)
        if not isinstance(cfg.get("modules"), dict):
            cfg["modules"] = {}
        mods = cfg["modules"]

        # Either apply a full 6-piece theme or toggle/equip an individual cosmetic module + style
        theme_items = body.get("items")
        if isinstance(theme_items, dict):
            for cid in COSMETIC_MODULE_IDS:
                if cid not in theme_items and isinstance(mods.get(cid), dict):
                    mods[cid]["enabled"] = False
            for cid, spec in theme_items.items():
                if not isinstance(spec, dict):
                    continue
                entry = mods.get(cid)
                if not isinstance(entry, dict):
                    entry = {}
                    mods[cid] = entry
                entry["enabled"] = bool(spec.get("enabled", True))
                st = entry.get("settings")
                if not isinstance(st, dict):
                    st = {}
                    entry["settings"] = st
                if "style" in spec:
                    st["style"] = spec["style"]
                if "color" in spec:
                    st["color"] = spec["color"]
                if "primary" in spec:
                    st["primary"] = spec["primary"]
                if "secondary" in spec:
                    st["secondary"] = spec["secondary"]
                st["chroma"] = bool(spec.get("chroma", False))
        elif body.get("module_id"):
            cid = str(body["module_id"])
            entry = mods.get(cid)
            if not isinstance(entry, dict):
                entry = {}
                mods[cid] = entry
            st = entry.get("settings")
            if not isinstance(st, dict):
                st = {}
                entry["settings"] = st
            style = body.get("style")
            cur_style = st.get("style")
            if style and cur_style == style and entry.get("enabled"):
                # Toggle off if clicking already active item when toggle is requested
                if body.get("toggle"):
                    entry["enabled"] = False
            else:
                entry["enabled"] = bool(body.get("enabled", True))
                if style:
                    st["style"] = str(style)

        profile_manager.write_config(game_dir, cfg)
        return JSONResponse({
            "ok": True,
            "active_cosmetics": _get_active_cosmetics(game_dir),
        })
    except Exception as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


async def api_ui_scale(request: Request):
    try:
        if request.method == "POST":
            body = await request.json()
            game_dir = _active_game_dir(body.get("game_dir") if isinstance(body, dict) else None)
            ui_scale = profile_manager.save_ui_scale_config(game_dir, body if isinstance(body, dict) else {})
        else:
            game_dir = _active_game_dir(request.query_params.get("game_dir"))
            ui_scale = profile_manager.get_ui_scale_config(game_dir)
        return JSONResponse({"ok": True, "ui_scale": ui_scale})
    except Exception as exc:
        return JSONResponse({"ok": False, "error": str(exc)}, status_code=400)


routes = [
    Route("/", api_index),
    Route("/api/state", api_state),
    Route("/api/settings", api_save_settings, methods=["POST"]),
    Route("/api/accounts", api_accounts_list),
    Route("/api/accounts/select", api_accounts_select, methods=["POST"]),
    Route("/api/accounts/add", api_accounts_add, methods=["POST"]),
    Route("/api/accounts/remove", api_accounts_remove, methods=["POST"]),
    Route("/api/accounts/rescan", api_accounts_rescan, methods=["POST"]),
    Route("/api/launch", api_launch, methods=["POST"]),
    Route("/api/stop", api_stop, methods=["POST"]),
    Route("/api/logs", api_logs),
    Route("/api/logs/export-redacted", api_logs_export_redacted, methods=["POST"]),
    Route("/api/screenshots", api_screenshots_list),
    Route("/api/screenshots/view", api_screenshots_view),
    Route("/api/screenshots/copy", api_screenshots_copy, methods=["POST"]),
    Route("/api/screenshots/delete", api_screenshots_delete, methods=["POST"]),
    Route("/api/mods", api_mods_list),
    Route("/api/mods/sync", api_mods_sync, methods=["POST"]),
    Route("/api/mods/toggle", api_mods_toggle, methods=["POST"]),
    Route("/api/mods/delete", api_mods_delete, methods=["POST"]),
    Route("/api/mods/organize", api_mods_organize, methods=["POST"]),
    Route("/api/mods/upload", api_mods_upload, methods=["POST"]),
    Route("/api/profiles/apply", api_profiles_apply, methods=["POST"]),
    Route("/api/profiles/import", api_profiles_import, methods=["POST"]),
    Route("/api/profiles/hardware", api_profiles_hardware, methods=["POST"]),
    Route("/api/cosmetics/equip", api_cosmetics_equip, methods=["POST"]),
    Route("/api/ui-scale", api_ui_scale, methods=["GET", "POST"]),
    Route("/api/packs", api_packs_list),
    Route("/api/packs/install", api_packs_install, methods=["POST"]),
    Route("/api/badlion/generate", api_badlion_generate, methods=["POST"]),
    Route("/api/badlion/clear", api_badlion_clear, methods=["POST"]),
    Route("/api/badlion2/status", api_badlion2_status),
    Route("/api/badlion2/install", api_badlion2_install, methods=["POST"]),
    Route("/api/post-session/latest", api_post_session_latest),
    Route("/api/post-session/run", api_post_session_run, methods=["POST"]),
    Route("/api/updates/status", api_updates_status),
    Route("/api/updates/apply", api_updates_apply, methods=["POST"]),
    Route("/api/open-folder", api_open_folder, methods=["POST"]),
    Mount("/static", app=StaticFiles(directory=str(STATIC_DIR)), name="static"),
]

app = Starlette(routes=routes)


def _find_free_port(preferred: int = 39821) -> int:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        if s.connect_ex(("127.0.0.1", preferred)) != 0:
            return preferred
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.bind(("127.0.0.1", 0))
        return int(s.getsockname()[1])


def _find_edge_or_chrome() -> Path | None:
    candidates = [
        Path("C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe"),
        Path("C:/Program Files/Microsoft/Edge/Application/msedge.exe"),
        Path("C:/Program Files/Google/Chrome/Application/chrome.exe"),
    ]
    for c in candidates:
        if c.is_file():
            return c
    return None


def _is_novalauncher_running(port: int = 39821) -> bool:
    try:
        with urllib.request.urlopen(f"http://127.0.0.1:{port}/api/logs", timeout=0.8) as resp:
            return resp.status == 200
    except Exception:
        return False


def _show_error_dialog(msg: str) -> None:
    try:
        if os.name == "nt":
            ctypes.windll.user32.MessageBoxW(0, msg, "NovaLauncher Error", 0x10)
    except Exception:
        pass


def _open_native_webview(url: str) -> bool:
    """Open native desktop WebView2 window (like Lunar/Legacy). Returns True if closed normally."""
    try:
        import webview  # type: ignore
    except Exception:
        return False

    ico_path = STATIC_DIR / "nova_icon.ico"
    cache_dir = LAUNCHER_DIR / ".webview_cache"
    cache_dir.mkdir(parents=True, exist_ok=True)
    if os.name == "nt":
        try:
            ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("NovaClient.NovaLauncher")
        except Exception:
            pass

    try:
        webview.create_window(
            "NovaLauncher — Multi-Version PvP Client",
            url=url,
            width=1280,
            height=820,
            min_size=(1024, 680),
            background_color="#0b0e14",
        )
        webview.start(
            gui="edgechromium",
            private_mode=False,
            storage_path=str(cache_dir),
            icon=str(ico_path) if ico_path.is_file() else None,
        )
        return True
    except Exception as exc:
        print(f"[NovaLauncher] WebView2 fallback triggered: {exc}")
        return False


def _open_launcher_ui(
    url: str,
    *,
    force_edge_app: bool = False,
    server: uvicorn.Server | None = None,
    server_thread: threading.Thread | None = None,
) -> None:
    """Open NovaLauncher UI via native WebView2 window, falling back to Edge --app or browser."""
    if not force_edge_app and _open_native_webview(url):
        if server is not None:
            server.should_exit = True
        if server_thread is not None:
            server_thread.join(timeout=1.5)
        return

    browser_exe = _find_edge_or_chrome()
    if browser_exe:
        profile_dir = LAUNCHER_DIR / ".edge_app_profile"
        profile_dir.mkdir(parents=True, exist_ok=True)
        started_at = time.time()
        proc = subprocess.Popen([
            str(browser_exe),
            f"--app={url}",
            "--window-size=1280,820",
            f"--user-data-dir={profile_dir}",
            "--no-first-run",
            "--disable-features=msEdgeSidebarV2",
        ])
        proc.wait()
        if server is not None:
            if time.time() - started_at < 3.0 and proc.returncode == 0 and server_thread is not None:
                server_thread.join()
            else:
                server.should_exit = True
    else:
        webbrowser.open(url)
        if server_thread is not None:
            server_thread.join()


def main() -> None:
    try:
        # Clean up any leftover .old binary from previous update
        if os.name == "nt":
            for old_p in (
                LAUNCHER_DIR / "NovaLauncher.exe.old",
                Path(os.environ.get("LOCALAPPDATA", "")) / "Programs" / "NovaLauncher" / "NovaLauncher.exe.old",
            ):
                if old_p.is_file():
                    try:
                        old_p.unlink()
                    except OSError:
                        pass

        headless = "--headless" in sys.argv
        force_edge_app = "--edge-app" in sys.argv
        preferred_port = 39821

        # Reuse already running NovaLauncher instance without locking primary WebView2 storage_path
        if not headless and _is_novalauncher_running(preferred_port):
            _open_launcher_ui(f"http://127.0.0.1:{preferred_port}/", force_edge_app=True)
            return

        port = _find_free_port(preferred_port)
        url = f"http://127.0.0.1:{port}/"

        if headless:
            uvicorn.run(app, host="127.0.0.1", port=port, log_level="warning", log_config=None, use_colors=False)
            return

        server = uvicorn.Server(uvicorn.Config(app, host="127.0.0.1", port=port, log_level="warning", log_config=None, use_colors=False))
        _SERVER_REF["server"] = server
        t = threading.Thread(target=server.run, daemon=True)
        t.start()

        # Wait until local server actually responds to HTTP
        ready = False
        for _ in range(50):
            if _is_novalauncher_running(port):
                ready = True
                break
            time.sleep(0.1)

        if not ready:
            raise RuntimeError("Không thể khởi động local backend NovaLauncher trên cổng " + str(port))

        _open_launcher_ui(url, force_edge_app=force_edge_app, server=server, server_thread=t)
    except Exception as exc:
        err_text = f"{exc}\n\n{traceback.format_exc()}"
        try:
            _write_runtime_log(err_text + "\n")
        except Exception:
            pass
        _show_error_dialog(f"NovaLauncher gặp lỗi khi khởi động:\n{exc}\n\nXem chi tiết tại:\n{LOG_FILE}")
        raise


if __name__ == "__main__":
    main()
