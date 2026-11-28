"""SirHumza/Badlion-2.0.0 runtime manager and launch command builder for NovaLauncher."""
from __future__ import annotations

import base64
import json
import os
from pathlib import Path
import platform
import re
import threading
import time
import urllib.request
import zipfile

import launcher_engine

REPO_URL = "https://github.com/SirHumza/Badlion-2.0.0"

BADLION2_RELEASES: dict[str, dict] = {
    "v3.0.0": {
        "tag": "v3.0.0",
        "label": "Badlion 2.0.0 (v3.0.0 Latest)",
        "mc_version": "1.8.9",
        "jar_name": "badlion-all.jar",
        "size_bytes": 300185704,
        "url": "https://github.com/SirHumza/Badlion-2.0.0/releases/download/v3.0.0/badlion-all.jar",
        "recommended_ram_mb": 3584,
        "min_ram_mb": 3072,
        "notes": "Bản repack mới nhất (MC 1.8.9 + OptiFine 1.8.8 HD U I7 + Classic HUD/Capes)",
    },
    "v2.0.0-beta": {
        "tag": "v2.0.0-beta",
        "label": "Badlion v2.0.0-beta (Original)",
        "mc_version": "1.8.9",
        "jar_name": "badlion-all.jar",
        "size_bytes": 297769325,
        "url": "https://github.com/SirHumza/Badlion-2.0.0/releases/download/v2.0.0-beta/badlion-all.jar",
        "recommended_ram_mb": 3584,
        "min_ram_mb": 3072,
        "notes": "Bản gốc v2.0.0-beta mở mã nguồn từ SirHumza/Badlion-2.0.0",
    },
}

FALLBACK_WIN_NATIVES: list[dict] = [
    {
        "name": "org.lwjgl.lwjgl:lwjgl-platform:2.9.4-nightly-20150209",
        "natives": {"windows": "natives-windows"},
        "extract": {"exclude": ["META-INF/"]},
        "downloads": {
            "classifiers": {
                "natives-windows": {
                    "path": "org/lwjgl/lwjgl/lwjgl-platform/2.9.4-nightly-20150209/lwjgl-platform-2.9.4-nightly-20150209-natives-windows.jar",
                    "url": "https://libraries.minecraft.net/org/lwjgl/lwjgl/lwjgl-platform/2.9.4-nightly-20150209/lwjgl-platform-2.9.4-nightly-20150209-natives-windows.jar",
                }
            }
        },
    },
    {
        "name": "net.java.jinput:jinput-platform:2.0.5",
        "natives": {"windows": "natives-windows"},
        "extract": {"exclude": ["META-INF/"]},
        "downloads": {
            "classifiers": {
                "natives-windows": {
                    "path": "net/java/jinput/jinput-platform/2.0.5/jinput-platform-2.0.5-natives-windows.jar",
                    "url": "https://libraries.minecraft.net/net/java/jinput/jinput-platform/2.0.5/jinput-platform-2.0.5-natives-windows.jar",
                }
            }
        },
    },
    {
        "name": "tv.twitch:twitch-platform:6.5",
        "natives": {"windows": "natives-windows-${arch}"},
        "extract": {"exclude": ["META-INF/"]},
        "downloads": {
            "classifiers": {
                "natives-windows-64": {
                    "path": "tv/twitch/twitch-platform/6.5/twitch-platform-6.5-natives-windows-64.jar",
                    "url": "https://libraries.minecraft.net/tv/twitch/twitch-platform/6.5/twitch-platform-6.5-natives-windows-64.jar",
                },
                "natives-windows-32": {
                    "path": "tv/twitch/twitch-platform/6.5/twitch-platform-6.5-natives-windows-32.jar",
                    "url": "https://libraries.minecraft.net/tv/twitch/twitch-platform/6.5/twitch-platform-6.5-natives-windows-32.jar",
                },
            }
        },
    },
]

BADLION2_ROOT = launcher_engine.APPDATA / ".novaclient" / "editions" / "badlion-2.0.0"

_DL_LOCK = threading.Lock()
_DL_STATE: dict = {
    "downloading": False,
    "tag": "v3.0.0",
    "downloaded_bytes": 0,
    "total_bytes": 0,
    "percent": 0.0,
    "error": "",
    "completed": False,
}


def resolve_release(tag: str | None) -> dict:
    """Return release metadata for requested Badlion 2.0.0 tag, defaulting to v3.0.0."""
    if tag and tag in BADLION2_RELEASES:
        return BADLION2_RELEASES[tag]
    return BADLION2_RELEASES["v3.0.0"]


def get_jar_path(tag: str = "v3.0.0") -> Path:
    """Return expected cached path for badlion-all.jar under %APPDATA%/.novaclient/editions."""
    rel = resolve_release(tag)
    return BADLION2_ROOT / rel["tag"] / rel["jar_name"]


def find_existing_jar(tag: str = "v3.0.0") -> Path | None:
    """Locate an installed badlion-all.jar (>= 100 MB) in cache or common folders."""
    rel = resolve_release(tag)
    candidates = [
        get_jar_path(rel["tag"]),
        launcher_engine.NOVACLIENT_DIST_DIR / "badlion-all.jar",
        launcher_engine.WORKSPACE_ROOT / "badlion-all.jar",
    ]
    for c in candidates:
        if c.is_file() and c.stat().st_size >= 100 * 1024 * 1024:
            return c
    return None


def get_status(selected_tag: str = "v3.0.0") -> dict:
    """Return Badlion 2.0.0 releases metadata, cache status, and active download state."""
    sel = resolve_release(selected_tag)
    releases_out = []
    for tag, rel in BADLION2_RELEASES.items():
        found = find_existing_jar(tag)
        releases_out.append({
            **rel,
            "installed": found is not None,
            "jar_path": str(found or get_jar_path(tag)),
            "installed_size_mb": round(found.stat().st_size / (1024 * 1024), 1) if found else 0.0,
            "expected_size_mb": round(rel["size_bytes"] / (1024 * 1024), 1),
        })

    with _DL_LOCK:
        dl = dict(_DL_STATE)
        dl["downloaded_mb"] = round(dl["downloaded_bytes"] / (1024 * 1024), 1)
        dl["total_mb"] = round(dl["total_bytes"] / (1024 * 1024), 1)

    selected_jar = find_existing_jar(sel["tag"])
    return {
        "repo_url": REPO_URL,
        "selected_release": sel["tag"],
        "selected_installed": selected_jar is not None,
        "selected_jar_path": str(selected_jar or get_jar_path(sel["tag"])),
        "releases": releases_out,
        "download": dl,
        "natives_dir": str(BADLION2_ROOT / "natives-win64"),
    }


def _download_worker(rel: dict, log_fn=None) -> None:
    tag = rel["tag"]
    dest = get_jar_path(tag)
    part = dest.with_suffix(".jar.part")
    dest.parent.mkdir(parents=True, exist_ok=True)
    if log_fn:
        log_fn(f"[Badlion 2.0.0] Đang tải {tag}/{rel['jar_name']} từ GitHub Releases...")

    try:
        req = urllib.request.Request(rel["url"], headers={"User-Agent": "NovaLauncher/1.0"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            total = int(resp.headers.get("Content-Length") or rel["size_bytes"])
            with _DL_LOCK:
                _DL_STATE["total_bytes"] = total
            downloaded = 0
            last_report = 0.0
            with open(part, "wb") as out:
                while True:
                    chunk = resp.read(256 * 1024)
                    if not chunk:
                        break
                    out.write(chunk)
                    downloaded += len(chunk)
                    pct = min(100.0, (downloaded * 100.0 / total)) if total > 0 else 0.0
                    with _DL_LOCK:
                        _DL_STATE["downloaded_bytes"] = downloaded
                        _DL_STATE["percent"] = round(pct, 1)
                    now = time.time()
                    if log_fn and now - last_report >= 2.0:
                        log_fn(f"[Badlion 2.0.0] Đã tải {downloaded // (1024 * 1024)} / {total // (1024 * 1024)} MB ({pct:.1f}%)")
                        last_report = now

        if part.stat().st_size < 100 * 1024 * 1024:
            raise RuntimeError("File tải về không hợp lệ (kích thước nhỏ hơn 100 MB)")

        part.replace(dest)
        with _DL_LOCK:
            _DL_STATE["downloading"] = False
            _DL_STATE["percent"] = 100.0
            _DL_STATE["completed"] = True
            _DL_STATE["error"] = ""
        if log_fn:
            log_fn(f"[Badlion 2.0.0] Tải xong {dest} ({dest.stat().st_size // (1024 * 1024)} MB)!")
    except Exception as exc:
        if part.exists():
            try:
                part.unlink()
            except OSError:
                pass
        with _DL_LOCK:
            _DL_STATE["downloading"] = False
            _DL_STATE["error"] = str(exc)
        if log_fn:
            log_fn(f"[Badlion 2.0.0] Lỗi tải JAR: {exc}")


def start_download(tag: str = "v3.0.0", log_fn=None) -> dict:
    """Start async background download for selected Badlion 2.0.0 release if not already active."""
    rel = resolve_release(tag)
    existing = find_existing_jar(rel["tag"])
    if existing:
        return {"started": False, "already_installed": True, "path": str(existing)}

    with _DL_LOCK:
        if _DL_STATE["downloading"]:
            return {"started": False, "already_downloading": True, "tag": _DL_STATE["tag"]}
        _DL_STATE.update({
            "downloading": True,
            "tag": rel["tag"],
            "downloaded_bytes": 0,
            "total_bytes": rel["size_bytes"],
            "percent": 0.0,
            "error": "",
            "completed": False,
        })

    t = threading.Thread(target=_download_worker, args=(rel, log_fn), daemon=True)
    t.start()
    return {"started": True, "tag": rel["tag"], "expected_mb": round(rel["size_bytes"] / (1024 * 1024), 1)}


def ensure_badlion2_natives(game_dir: Path, natives_dir: Path, allow_download: bool = False, log_fn=None) -> Path:
    """Ensure Windows LWJGL 2.9.4 + JInput + Twitch native DLLs exist in natives_dir."""
    natives_dir.mkdir(parents=True, exist_ok=True)
    existing_dlls = list(natives_dir.glob("*.dll"))
    if any(p.name.lower().startswith("lwjgl") for p in existing_dlls):
        return natives_dir

    arch = "64" if "64" in platform.machine() or "64" in str(launcher_engine.os.environ.get("PROCESSOR_ARCHITECTURE", "")) else "32"

    search_dirs = [game_dir] + [p for _, _, p in launcher_engine.KNOWN_GAME_DIRS if p != game_dir]
    candidate_libs: list[dict] = []
    for base in search_dirs:
        for vid in ("1.8.9", "Forge 1.8.9", "1.8.9-forge1.8.9-11.15.1.2318-1.8.9", "Forge 1.8.8"):
            if (base / "versions" / vid / f"{vid}.json").is_file():
                merged = launcher_engine.load_merged_version_json(base, vid)
                if merged and merged.get("libraries"):
                    candidate_libs = merged["libraries"]
                    break
        if candidate_libs:
            break

    if not candidate_libs:
        candidate_libs = FALLBACK_WIN_NATIVES

    for lib in candidate_libs:
        if not launcher_engine._rule_allows(lib.get("rules")):
            continue
        launcher_engine.extract_windows_natives_entry(lib, game_dir, natives_dir, arch, allow_download, log_fn)

    # Secondary safety check in case chosen version JSON skipped one fallback entry
    if not any(p.name.lower().startswith("lwjgl") for p in natives_dir.glob("*.dll")):
        for lib in FALLBACK_WIN_NATIVES:
            launcher_engine.extract_windows_natives_entry(lib, game_dir, natives_dir, arch, allow_download, log_fn)

    return natives_dir


_FALLBACK_PACK_PNG_B64 = (
    "iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAADElEQVR4nGP4z8AAAAMBAQDJ"
    "/GPwAAAAAElFTkSuQmCC"
)


def _extract_default_pack_png(game_dir: Path, badlion_jar: Path | None = None) -> bytes:
    """Resolve valid /pack.png bytes from vanilla 1.8.9 jars, badlion unknown_pack, or PNG fallback."""
    search_bases = [game_dir] + [p for _, _, p in launcher_engine.KNOWN_GAME_DIRS if p != game_dir]
    for base in search_bases:
        for vid in ("1.8.9", "Forge 1.8.9", "Forge 1.8.8"):
            jar_candidate = base / "versions" / vid / f"{vid}.jar"
            if jar_candidate.is_file():
                try:
                    with zipfile.ZipFile(jar_candidate, "r") as zf:
                        if "pack.png" in zf.namelist():
                            return zf.read("pack.png")
                except Exception:
                    pass

    if badlion_jar and badlion_jar.is_file():
        try:
            with zipfile.ZipFile(badlion_jar, "r") as zf:
                for name in ("pack.png", "assets/minecraft/textures/misc/unknown_pack.png"):
                    if name in zf.namelist():
                        return zf.read(name)
        except Exception:
            pass

    return base64.b64decode(_FALLBACK_PACK_PNG_B64)


def _load_optifine_vi_lang() -> bytes | None:
    """Load Vietnamese OptiFine translation table from bundled static assets or NovaClient source."""
    for candidate in (
        launcher_engine.BUNDLE_DIR / "static" / "optifine_vi_VN.lang",
        Path(__file__).resolve().parent / "static" / "optifine_vi_VN.lang",
        launcher_engine.WORKSPACE_ROOT / "NovaClient-1.8.9" / "src" / "main" / "resources" / "assets" / "minecraft" / "optifine" / "lang" / "vi_VN.lang",
    ):
        if candidate.is_file():
            try:
                return candidate.read_bytes()
            except OSError:
                pass
    return None


def ensure_badlion_resource_overlay(game_dir: Path, badlion_jar: Path | None = None) -> Path:
    """Provide /pack.png, /pack.mcmeta & OptiFine vi_VN.lang on classpath for Badlion 2.0.0."""
    overlay_jar = BADLION2_ROOT / "badlion-resourcefix.jar"
    vi_lang = _load_optifine_vi_lang()
    lang_entry = "assets/minecraft/optifine/lang/vi_VN.lang"

    if overlay_jar.is_file():
        try:
            with zipfile.ZipFile(overlay_jar, "r") as zf:
                names = set(zf.namelist())
                has_base = "pack.png" in names and "pack.mcmeta" in names
                has_lang = (vi_lang is None) or (lang_entry in names and zf.read(lang_entry) == vi_lang)
                if has_base and has_lang:
                    return overlay_jar
        except Exception:
            pass

    BADLION2_ROOT.mkdir(parents=True, exist_ok=True)
    pack_png = _extract_default_pack_png(game_dir, badlion_jar)
    pack_mcmeta = json.dumps(
        {"pack": {"pack_format": 1, "description": "Default Minecraft 1.8.9"}},
        indent=2,
    ).encode("utf-8")

    tmp_jar = overlay_jar.with_suffix(".jar.tmp")
    with zipfile.ZipFile(tmp_jar, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("pack.png", pack_png)
        zf.writestr("pack.mcmeta", pack_mcmeta)
        if vi_lang:
            zf.writestr(lang_entry, vi_lang)
    tmp_jar.replace(overlay_jar)
    return overlay_jar


def build_launch_spec(
    game_dir: Path,
    tag: str = "v3.0.0",
    username: str = "NovaPlayer",
    ram_mb: int = 3584,
    jvm_preset: str = "nova_g1gc",
    custom_jvm_args: str = "",
    java_override: str = "",
    width: int = 1280,
    height: int = 720,
    allow_download: bool = False,
    quick_join_server: str = "",
    prefer_dgpu: bool = True,
    log_fn=None,
) -> dict:
    """Build Java 8 launch specification for SirHumza/Badlion-2.0.0 standalone badlion-all.jar."""
    rel = resolve_release(tag)
    runtimes = launcher_engine.find_java_runtimes()
    chosen_java = launcher_engine.pick_best_java(runtimes, 8, java_override)
    if not chosen_java:
        raise RuntimeError("Badlion 2.0.0 bắt buộc Java 8 nhưng không tìm thấy Java 8 trên hệ thống!")

    jar_path = find_existing_jar(rel["tag"])
    missing_libs: list[str] = []
    if not jar_path:
        missing_libs.append(f"Badlion {rel['tag']} badlion-all.jar (~{rel['size_bytes'] // (1024 * 1024)} MB)")
        jar_path = get_jar_path(rel["tag"])

    overlay_jar = ensure_badlion_resource_overlay(game_dir, jar_path if jar_path.is_file() else None)
    cp_entries = [str(overlay_jar.resolve()), str(jar_path.resolve())]
    classpath_str = launcher_engine.os.pathsep.join(cp_entries)

    natives_dir = ensure_badlion2_natives(game_dir, BADLION2_ROOT / "natives-win64", allow_download=allow_download, log_fn=log_fn)
    if not any(natives_dir.glob("*.dll")):
        missing_libs.append("LWJGL 2.9.4 Windows natives (*.dll)")

    # SirHumza/Badlion-2.0.0 Start.java defaults to --assetIndex 1.8
    asset_index = "1.8"
    assets_root = launcher_engine.find_assets_root(game_dir, asset_index)
    if not (assets_root / "indexes" / f"{asset_index}.json").is_file():
        # Check whether 1.8.8/legacy exists across dirs before warning
        alt_idx = launcher_engine.find_assets_root(game_dir, "legacy")
        if (alt_idx / "indexes" / "legacy.json").is_file():
            assets_root = alt_idx
            asset_index = "legacy"

    # Badlion 2.0.0 packs all legacy cosmetics textures -> clamp minimum 3072 MB to avoid stutter
    effective_ram_mb = max(int(ram_mb), int(rel.get("min_ram_mb", 3072)))
    if effective_ram_mb != int(ram_mb) and log_fn:
        log_fn(f"[Badlion 2.0.0] Tự động nâng RAM tối thiểu lên {effective_ram_mb} MB (tránh khựng do texture Badlion).")

    jvm_args = launcher_engine.build_jvm_gc_args(effective_ram_mb, jvm_preset, chosen_java["major"], custom_jvm_args)
    jvm_args.extend([
        "-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump",
        f"-Djava.library.path={natives_dir}",
        "-Dminecraft.launcher.brand=NovaLauncher",
        "-Dminecraft.launcher.version=2.0.0",
        "-cp",
        classpath_str,
    ])

    clean_user = launcher_engine.sanitize_username(username, default="NovaPlayer")
    uuid_str = launcher_engine.offline_uuid(clean_user)

    main_class = "net.minecraft.client.main.Main"
    game_args = [
        "--username", clean_user,
        "--uuid", uuid_str,
        "--version", f"Badlion-{rel['tag']}",
        "--accessToken", "0",
        "--userType", "mojang",
        "--userProperties", "{}",
        "--gameDir", str(game_dir),
        "--assetsDir", str(assets_root),
        "--assetIndex", asset_index,
        "--width", str(width),
        "--height", str(height),
    ]

    parsed_server = launcher_engine.parse_quick_join_server(quick_join_server)
    game_args = launcher_engine.append_quick_play_args(game_args, "1.8.9", quick_join_server)

    cmd = [chosen_java["path"]] + jvm_args + [main_class] + game_args
    return {
        "command": cmd,
        "cwd": str(game_dir),
        "client_edition": "badlion",
        "version_id": f"Badlion {rel['tag']} (1.8.9)",
        "mc_version": "1.8.9",
        "loader": "Badlion 2.0 + OptiFine 1.8.8",
        "main_class": main_class,
        "java": chosen_java,
        "classpath_count": len(cp_entries),
        "jar_installed": find_existing_jar(rel["tag"]) is not None,
        "effective_ram_mb": effective_ram_mb,
        "jvm_preset": jvm_preset,
        "prefer_dgpu": bool(prefer_dgpu),
        "quick_join_server": f"{parsed_server[0]}:{parsed_server[1]}" if parsed_server else "",
        "natives_dir": str(natives_dir),
        "assets_root": str(assets_root),
        "asset_index": asset_index,
        "missing_libs": missing_libs,
        "username": clean_user,
        "uuid": uuid_str,
    }
