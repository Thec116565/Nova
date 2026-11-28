"""Core Minecraft Java multi-version launcher engine for NovaLauncher."""

from __future__ import annotations

from collections import deque
from dataclasses import dataclass, field
import hashlib
import json
import os
from pathlib import Path
import platform
import re
import shutil
import subprocess
import sys
import threading
import time
import urllib.request
import zipfile

APPDATA = Path(os.environ.get("APPDATA", str(Path.home() / "AppData" / "Roaming")))
FROZEN = getattr(sys, "frozen", False)
BUNDLE_DIR = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
DEFAULT_WORKSPACE = Path("d:/mod/files/Resource_Packs_Bundle")


def atomic_write_text(path: Path, content: str, encoding: str = "utf-8") -> None:
    """Write text atomically using a unique staging file in the target directory."""
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_name(f".{path.name}.{os.getpid()}.{threading.get_ident()}.tmp")
    try:
        tmp.write_text(content, encoding=encoding)
        os.replace(tmp, path)
    finally:
        if tmp.exists():
            try:
                tmp.unlink()
            except OSError:
                pass


def read_json_safe(path: Path, default: object = None) -> object:
    """Read and parse JSON safely, returning default on missing/corrupt files."""
    if not path.is_file():
        return default
    try:
        return json.loads(path.read_text(encoding="utf-8", errors="replace"))
    except Exception:
        return default


def _resolve_workspace_root() -> Path:
    candidates = [
        Path(__file__).resolve().parent.parent,
        Path.cwd(),
        DEFAULT_WORKSPACE,
    ]
    for candidate in candidates:
        if (candidate / "NovaClient-Dist").is_dir():
            return candidate
    for candidate in candidates:
        if candidate.is_dir() and any(candidate.glob("*.zip")):
            return candidate
    return DEFAULT_WORKSPACE if DEFAULT_WORKSPACE.is_dir() else Path(__file__).resolve().parent.parent


WORKSPACE_ROOT = _resolve_workspace_root()


def _resolve_novaclient_dist() -> Path:
    for candidate in (
        WORKSPACE_ROOT / "NovaClient-Dist",
        BUNDLE_DIR / "NovaClient-Dist",
    ):
        if candidate.is_dir():
            return candidate
    return BUNDLE_DIR / "NovaClient-Dist"


NOVACLIENT_DIST_DIR = _resolve_novaclient_dist()

KNOWN_GAME_DIRS: list[tuple[str, str, Path]] = [
    ("minecraft", "Official .minecraft", APPDATA / ".minecraft"),
    ("tlauncher", "TLauncher Legacy Game", APPDATA / ".tlauncher" / "legacy" / "Minecraft" / "game"),
    ("novaclient", "NovaClient Isolated (.novaclient)", APPDATA / ".novaclient"),
]

CORE_VERSION_RULES: list[dict[str, str]] = [
    {"mc": "1.8.9", "loader": "Forge", "preferred_id": "Forge 1.8.9", "java_major": "8", "dist_sub": "1.8.9-Forge"},
    {"mc": "1.21.11", "loader": "Fabric", "preferred_id": "Fabric 1.21.11", "java_major": "21", "dist_sub": "1.21.11-Fabric"},
    {"mc": "26.1", "loader": "Fabric", "preferred_id": "Fabric 26.1", "java_major": "25", "dist_sub": "26.1-Fabric"},
    {"mc": "26.2", "loader": "Fabric", "preferred_id": "Fabric 26.2", "java_major": "25", "dist_sub": "26.2-Fabric"},
]


def sanitize_username(username: str | None, default: str = "NovaPlayer") -> str:
    """Normalize a Minecraft offline username to [A-Za-z0-9_]{1,16}."""
    clean = re.sub(r"[^A-Za-z0-9_]", "", (username or "").strip())[:16]
    return clean or default


def offline_uuid(username: str) -> str:
    """Compute Minecraft's deterministic UUID v3 for OfflinePlayer:<username>."""
    digest = bytearray(hashlib.md5(f"OfflinePlayer:{username}".encode("utf-8")).digest())
    digest[6] = (digest[6] & 0x0F) | 0x30
    digest[8] = (digest[8] & 0x3F) | 0x80
    h = bytes(digest).hex()
    return f"{h[0:8]}-{h[8:12]}-{h[12:16]}-{h[16:20]}-{h[20:32]}"


def extract_mc_version(text: str) -> str | None:
    if not text:
        return None
    for ver in ("1.8.9", "1.21.11", "1.21.10", "1.21.8", "1.21.6", "1.21.5", "1.21.4", "1.21.1", "26.3", "26.2", "26.1"):
        if ver in text:
            return ver
    m = re.search(r"\b(1\.(?:[7-9]|1\d|2\d)(?:\.\d+)?|26\.\d+(?:\.\d+)?)\b", text)
    return m.group(1) if m else None


def expected_java_major(mc_version: str | None, json_major: int | None = None) -> int:
    if json_major and json_major > 0:
        return int(json_major)
    if not mc_version:
        return 21
    if mc_version.startswith("26."):
        return 25
    if mc_version.startswith("1.21") or mc_version.startswith("1.20.5") or mc_version.startswith("1.20.6"):
        return 21
    if mc_version.startswith(("1.17", "1.18", "1.19", "1.20")):
        return 17
    return 8


def _parse_java_major_from_release(java_exe: Path) -> int | None:
    root = java_exe.parent.parent
    rel_file = root / "release"
    if rel_file.is_file():
        try:
            text = rel_file.read_text(encoding="utf-8", errors="ignore")
            m = re.search(r'JAVA_VERSION="([^"]+)"', text)
            if m:
                ver = m.group(1)
                if ver.startswith("1."):
                    parts = ver.split(".")
                    return int(parts[1]) if len(parts) > 1 else 8
                return int(ver.split(".")[0])
        except Exception:
            pass
    try:
        proc = subprocess.run(
            [str(java_exe), "-version"],
            capture_output=True,
            text=True,
            timeout=3,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        out = (proc.stderr or "") + "\n" + (proc.stdout or "")
        m = re.search(r'version "([^"]+)"', out)
        if m:
            ver = m.group(1)
            if ver.startswith("1."):
                return int(ver.split(".")[1])
            return int(ver.split(".")[0].split("-")[0])
    except Exception:
        pass
    return None


_ZIP_HEALTH_CACHE: dict[tuple[str, int, int], bool] = {}


def is_valid_zip_file(path: Path) -> bool:
    """Return True if path exists and is a readable, non-empty ZIP/JAR archive."""
    if not path.is_file():
        return False
    try:
        st = path.stat()
    except OSError:
        return False
    if st.st_size == 0:
        return False
    cache_key = (str(path).lower(), st.st_size, st.st_mtime_ns)
    if cache_key in _ZIP_HEALTH_CACHE:
        return _ZIP_HEALTH_CACHE[cache_key]
    ok = False
    try:
        with zipfile.ZipFile(path, "r") as zf:
            names = zf.namelist()
            if names:
                for member in names:
                    if not member.endswith("/"):
                        zf.read(member)
                        break
                ok = True
    except Exception:
        ok = False
    if len(_ZIP_HEALTH_CACHE) > 2048:
        _ZIP_HEALTH_CACHE.clear()
    _ZIP_HEALTH_CACHE[cache_key] = ok
    return ok


def is_valid_json_file(path: Path) -> bool:
    """Return True if path exists, contains no null bytes, and parses as a JSON object."""
    if not path.is_file() or path.stat().st_size == 0:
        return False
    try:
        raw = path.read_bytes()
        if b"\x00" in raw:
            return False
        obj = json.loads(raw.decode("utf-8"))
        return isinstance(obj, dict)
    except Exception:
        return False


_JAVA_HEALTH_CACHE: dict[tuple[str, float], bool] = {}


def _probe_java_executable(exe: Path) -> bool:
    """Verify java.exe actually starts cleanly (filters out JREs corrupted by TRIM/restore)."""
    if not exe.is_file():
        return False
    try:
        key = (str(exe.resolve()).lower(), exe.stat().st_mtime)
    except OSError:
        return False
    if key in _JAVA_HEALTH_CACHE:
        return _JAVA_HEALTH_CACHE[key]
    ok = False
    try:
        proc = subprocess.run(
            [str(exe), "-version"],
            capture_output=True,
            timeout=4,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        ok = proc.returncode == 0
    except Exception:
        ok = False
    _JAVA_HEALTH_CACHE[key] = ok
    return ok


def find_java_runtimes() -> list[dict]:
    """Discover installed JDK/JRE runtimes across system Java folders and TLauncher/Minecraft."""
    candidates: list[Path] = []
    search_roots = [
        Path("C:/Program Files/Eclipse Adoptium"),
        Path("C:/Program Files/Java"),
        Path("C:/Program Files/Microsoft"),
        Path("C:/Program Files/Zulu"),
        Path.home() / ".gradle" / "jdks",
        Path.home() / ".jdks",
        APPDATA / ".tlauncher" / "legacy" / "Minecraft" / "jre",
        APPDATA / ".tlauncher" / "mojang_jre",
        APPDATA / ".tlauncher" / "starter" / "jre_default",
        APPDATA / ".minecraft" / "runtime",
        Path.home() / ".lunarclient" / "jre",
    ]
    for root in search_roots:
        if not root.is_dir():
            continue
        for exe in root.rglob("java.exe"):
            if exe.parent.name.lower() == "bin":
                candidates.append(exe)

    seen: set[str] = set()
    runtimes: list[dict] = []
    for exe in candidates:
        resolved = str(exe.resolve())
        key = resolved.lower()
        if key in seen:
            continue
        seen.add(key)
        major = _parse_java_major_from_release(exe)
        if major is None:
            continue
        if not _probe_java_executable(exe):
            continue
        label = f"Java {major} — {exe.parent.parent.name}"
        if ".tlauncher" in key:
            label += " (TLauncher)"
        elif ".lunarclient" in key:
            label += " (Lunar Zulu)"
        runtimes.append({
            "path": resolved,
            "major": major,
            "label": label,
            "is_jdk": (exe.parent / "javac.exe").is_file(),
        })

    runtimes.sort(key=lambda r: (r["major"], 0 if "adoptium" in r["path"].lower() or "java" in r["path"].lower() else 1, r["path"]))
    return runtimes


def pick_best_java(runtimes: list[dict], needed_major: int, override_path: str = "") -> dict | None:
    if override_path and Path(override_path).is_file() and _probe_java_executable(Path(override_path)):
        major = _parse_java_major_from_release(Path(override_path)) or needed_major
        compatible = (major == 8) if needed_major <= 8 else (major >= needed_major)
        if compatible:
            return {"path": override_path, "major": major, "label": f"Custom Java {major}"}

    exact = [r for r in runtimes if r["major"] == needed_major]
    if exact:
        # Prefer Eclipse Adoptium / Program Files / full JDK over bundled JREs
        exact.sort(
            key=lambda r: (
                0 if ("program files" in r["path"].lower() or "adoptium" in r["path"].lower()) else 1,
                0 if r["is_jdk"] else 1,
                1 if "jre-legacy" in r["path"].lower() else 0,
            )
        )
        return exact[0]
    if needed_major >= 17:
        newer = [r for r in runtimes if r["major"] >= needed_major]
        if newer:
            newer.sort(key=lambda r: (r["major"], 0 if r["is_jdk"] else 1))
            return newer[0]
        return None
    return None


def _rule_allows(rules: list[dict] | None) -> bool:
    if not rules:
        return True
    allowed = False
    for rule in rules:
        action = rule.get("action") == "allow"
        if rule.get("features"):
            continue
        os_info = rule.get("os")
        if os_info:
            os_name = os_info.get("name")
            if os_name and os_name.lower() != "windows":
                continue
            arch = os_info.get("arch")
            if arch and arch.lower() not in ("x64", "amd64", "x86_64"):
                continue
        allowed = action
    return allowed


def _maven_to_relpath(coord: str) -> str | None:
    if ":" not in coord:
        return None
    parts = coord.split(":")
    group = parts[0].replace(".", "/")
    artifact = parts[1]
    ver_part = parts[2]
    ext = "jar"
    if "@" in ver_part:
        ver_part, ext = ver_part.split("@", 1)
    classifier = ""
    if len(parts) >= 4:
        clf = parts[3]
        if "@" in clf:
            clf, ext = clf.split("@", 1)
        if clf:
            classifier = f"-{clf}"
    return f"{group}/{artifact}/{ver_part}/{artifact}-{ver_part}{classifier}.{ext}"


def _lib_key(lib: dict) -> str:
    name = lib.get("name", "")
    parts = name.split(":")
    if len(parts) >= 4:
        return f"{parts[0]}:{parts[1]}:{parts[3].split('@')[0]}"
    if len(parts) >= 2:
        return f"{parts[0]}:{parts[1]}"
    return name


def load_merged_version_json(game_dir: Path, version_id: str, depth: int = 0) -> dict | None:
    if depth > 5:
        return None
    jp = game_dir / "versions" / version_id / f"{version_id}.json"
    if not jp.is_file():
        return None
    try:
        raw_bytes = jp.read_bytes()
        if not raw_bytes or b"\x00" in raw_bytes:
            return None
        raw = raw_bytes.decode("utf-8", errors="ignore").strip()
        if not raw:
            return None
        child = json.loads(raw)
        if not isinstance(child, dict):
            return None
    except Exception:
        return None
    parent_id = child.get("inheritsFrom")
    if not parent_id:
        return child

    parent = load_merged_version_json(game_dir, parent_id, depth + 1)
    if not parent:
        # Try sibling directories for parent vanilla JSON
        for _, _, alt_dir in KNOWN_GAME_DIRS:
            if alt_dir != game_dir and (alt_dir / "versions" / parent_id / f"{parent_id}.json").is_file():
                parent = load_merged_version_json(alt_dir, parent_id, depth + 1)
                if parent:
                    break
    if not parent:
        return child

    merged = dict(parent)
    for k, v in child.items():
        if k in ("libraries", "arguments"):
            continue
        merged[k] = v
    if not merged.get("jar"):
        merged["jar"] = parent.get("jar") or parent_id

    # Merge libraries: child entries override parent entries sharing group:artifact[:classifier]
    child_libs = child.get("libraries", [])
    parent_libs = parent.get("libraries", [])
    seen_keys: set[str] = set()
    combined_libs: list[dict] = []
    for lib in child_libs + parent_libs:
        k = _lib_key(lib)
        if k and k in seen_keys:
            continue
        if k:
            seen_keys.add(k)
        combined_libs.append(lib)
    merged["libraries"] = combined_libs

    if "arguments" in child or "arguments" in parent:
        p_args = parent.get("arguments", {})
        c_args = child.get("arguments", {})
        merged["arguments"] = {
            "jvm": list(p_args.get("jvm", [])) + list(c_args.get("jvm", [])),
            "game": list(p_args.get("game", [])) + list(c_args.get("game", [])),
        }
    return merged


def _resolve_file_across_dirs(game_dir: Path, rel_path: Path) -> Path | None:
    need_zip = rel_path.suffix.lower() in (".jar", ".zip")
    candidates = [game_dir / rel_path] + [alt_dir / rel_path for _, _, alt_dir in KNOWN_GAME_DIRS if alt_dir != game_dir]
    for cand in candidates:
        if not cand.is_file():
            continue
        if need_zip and not is_valid_zip_file(cand):
            continue
        return cand
    return None


def _download_if_missing(url: str, dest: Path, log_fn=None) -> bool:
    need_zip = dest.suffix.lower() in (".jar", ".zip")
    if dest.is_file() and (not need_zip or is_valid_zip_file(dest)):
        return True
    if not url or not url.startswith("http"):
        return False
    part = dest.with_name(f".{dest.name}.{os.getpid()}.part")
    try:
        dest.parent.mkdir(parents=True, exist_ok=True)
        if log_fn:
            log_fn(f"[Download] {url}")
        req = urllib.request.Request(url, headers={"User-Agent": "NovaLauncher/1.0"})
        with urllib.request.urlopen(req, timeout=20) as resp, open(part, "wb") as out:
            shutil.copyfileobj(resp, out)
        if need_zip and not is_valid_zip_file(part):
            part.unlink(missing_ok=True)
            return False
        part.replace(dest)
        return dest.is_file()
    except Exception as exc:
        part.unlink(missing_ok=True)
        if log_fn:
            log_fn(f"[Download WARN] {dest.name}: {exc}")
        return False


def _detect_loader(data: dict, version_id: str) -> str:
    mc_main = str(data.get("mainClass", ""))
    low = (version_id + " " + mc_main).lower()
    if "fabricmc" in low or "knotclient" in low:
        return "Fabric"
    if "neoforge" in low:
        return "NeoForge"
    if "forge" in low or "fmltweaker" in str(data.get("minecraftArguments", "")).lower():
        return "Forge"
    return "Vanilla"


def list_versions(game_dir: Path) -> list[dict]:
    versions_dir = game_dir / "versions"
    if not versions_dir.is_dir():
        return []

    runtimes = find_java_runtimes()
    entries: list[dict] = []
    for d in sorted(versions_dir.iterdir(), key=lambda p: p.name.lower()):
        if not d.is_dir():
            continue
        jp = d / f"{d.name}.json"
        if not jp.is_file():
            continue
        merged = load_merged_version_json(game_dir, d.name)
        if not merged:
            continue

        loader = _detect_loader(merged, d.name)
        mc_ver = (
            extract_mc_version(str(merged.get("jar", "")))
            or extract_mc_version(str(merged.get("inheritsFrom", "")))
            or extract_mc_version(d.name)
            or "unknown"
        )
        json_java = (merged.get("javaVersion") or {}).get("majorVersion")
        need_java = expected_java_major(mc_ver, json_java)
        best_java = pick_best_java(runtimes, need_java)

        is_nova_target = (mc_ver == "1.8.9" and loader == "Forge") or (
            mc_ver in ("1.21.11", "26.1", "26.2") and loader == "Fabric"
        )
        jar_id = str(merged.get("jar") or d.name)
        client_jar = _resolve_file_across_dirs(game_dir, Path("versions") / d.name / f"{d.name}.jar") or _resolve_file_across_dirs(
            game_dir, Path("versions") / jar_id / f"{jar_id}.jar"
        )
        natives_dir = d / "natives"
        has_natives = natives_dir.is_dir() and any(natives_dir.glob("*.dll"))

        entries.append({
            "id": d.name,
            "mc_version": mc_ver,
            "loader": loader,
            "main_class": merged.get("mainClass", ""),
            "java_required": need_java,
            "java_path": best_java["path"] if best_java else "",
            "java_label": best_java["label"] if best_java else f"Cần Java {need_java}",
            "is_nova_target": is_nova_target,
            "has_client_jar": client_jar is not None,
            "has_natives": has_natives,
        })

    # Put core NovaClient targets first
    order = {"Forge 1.8.9": 0, "Fabric 1.21.11": 1, "Fabric 26.1": 2, "Fabric 26.2": 3}
    entries.sort(key=lambda e: (0 if e["is_nova_target"] else 1, order.get(e["id"], 99), e["id"].lower()))
    return entries


def build_jvm_gc_args(ram_mb: int, jvm_preset: str, java_major: int, custom_jvm_args: str = "") -> list[str]:
    """Assemble standardized low-footprint GC & memory JVM flags inspired by Lunar/Prism/FerriteCore."""
    jvm_args: list[str] = []
    clamped = max(512, min(16384, int(ram_mb)))
    xms = min(512, clamped)
    direct_cap = max(1024, clamped)
    jvm_args.extend([
        f"-Xms{xms}M",
        f"-Xmx{clamped}M",
        f"-XX:MaxDirectMemorySize={direct_cap}M",
        "-Dlog4j2.formatMsgNoLookups=true",
    ])

    if jvm_preset == "nova_zgc" and java_major >= 21:
        jvm_args.append("-XX:+UseZGC")
        if java_major < 23:
            jvm_args.append("-XX:+ZGenerational")
    elif jvm_preset != "minimal":
        jvm_args.extend([
            "-XX:+UseG1GC",
            "-XX:+ParallelRefProcEnabled",
            "-XX:MaxGCPauseMillis=30",
            "-XX:+UnlockExperimentalVMOptions",
            "-XX:+ExplicitGCInvokesConcurrent",
            "-XX:+UseStringDeduplication",
            "-XX:G1NewSizePercent=20",
            "-XX:G1ReservePercent=15",
            "-XX:G1HeapRegionSize=16M",
            "-XX:InitiatingHeapOccupancyPercent=25",
            "-XX:G1MixedGCCountTarget=8",
            "-XX:SoftRefLRUPolicyMSPerMB=250",
        ])
        if java_major >= 17:
            jvm_args.append("-XX:G1PeriodicGCInterval=60000")

    if custom_jvm_args.strip():
        jvm_args.extend(custom_jvm_args.strip().split())
    return jvm_args


CLUSTER_PRESETS: dict[str, dict[str, object]] = {
    "1.8.9": {
        "cluster_key": "1.8.9",
        "label": "Cluster PvP 1.8.9 (Java 8 • Lean G1GC)",
        "ram_mb": 2048,
        "jvm_preset": "nova_g1gc",
    },
    "modern_fabric": {
        "cluster_key": "modern_fabric",
        "label": "Cluster Modern Fabric (Java 21/25 • Generational ZGC)",
        "ram_mb": 2560,
        "jvm_preset": "nova_zgc",
    },
    "badlion": {
        "cluster_key": "badlion",
        "label": "Cluster Badlion 2.0 (Java 8 • High-Tex G1GC)",
        "ram_mb": 3072,
        "jvm_preset": "nova_g1gc",
    },
}


def supports_modern_quick_play(mc_version: str | None) -> bool:
    """Return True if Minecraft version supports 1.20+ --quickPlayMultiplayer instead of --server/--port."""
    ver = (mc_version or "").strip()
    if not ver:
        return False
    if ver.startswith(("26.", "27.", "28.", "1.20", "1.21", "1.22")):
        return True
    m = re.match(r"^(\d+)\.(\d+)", ver)
    if m:
        major, minor = int(m.group(1)), int(m.group(2))
        if major >= 26 or (major == 1 and minor >= 20):
            return True
    return False


def get_cluster_key(client_edition: str, mc_version: str | None) -> str:
    if client_edition == "badlion":
        return "badlion"
    if supports_modern_quick_play(mc_version):
        return "modern_fabric"
    return "1.8.9"


def resolve_cluster_settings(settings: dict, client_edition: str, mc_version: str | None) -> dict:
    """Resolve per-cluster RAM & GC profile (OneLauncher Cluster style) with user overrides."""
    ckey = get_cluster_key(client_edition, mc_version)
    preset = dict(CLUSTER_PRESETS.get(ckey, CLUSTER_PRESETS["1.8.9"]))
    auto_cluster = bool(settings.get("auto_cluster_jvm", True))
    profiles = settings.get("cluster_profiles")
    custom = profiles.get(ckey) if isinstance(profiles, dict) and isinstance(profiles.get(ckey), dict) else {}

    if auto_cluster:
        ram_mb = int(custom.get("ram_mb") or preset["ram_mb"])
        jvm_preset = str(custom.get("jvm_preset") or preset["jvm_preset"])
    else:
        ram_mb = int(settings.get("ram_mb", preset["ram_mb"]))
        jvm_preset = str(settings.get("jvm_preset", preset["jvm_preset"]))

    ram_mb = max(512, min(16384, ram_mb))
    if ckey == "badlion":
        ram_mb = max(3072, ram_mb)
    return {
        "cluster_key": ckey,
        "label": str(preset["label"]),
        "auto_cluster_jvm": auto_cluster,
        "ram_mb": ram_mb,
        "jvm_preset": jvm_preset,
    }


def parse_quick_join_server(server_str: str | None) -> tuple[str, int] | None:
    """Validate and split a server address 'host[:port]' into (host, port)."""
    raw = (server_str or "").strip()
    if not raw:
        return None
    raw = re.sub(r"^[a-zA-Z]+://", "", raw).strip().rstrip("/")
    if not raw or any(ch.isspace() for ch in raw):
        return None
    host = raw
    port = 25565
    if ":" in raw and raw.count(":") == 1:
        h_part, p_part = raw.rsplit(":", 1)
        if not p_part.isdigit():
            return None
        port_val = int(p_part)
        if not (1 <= port_val <= 65535):
            return None
        host = h_part
        port = port_val
    if not re.match(r"^[A-Za-z0-9._-]{1,253}$", host) or host.startswith("-"):
        return None
    return host, port


def append_quick_play_args(game_args: list[str], mc_version: str | None, quick_join_server: str | None) -> list[str]:
    """Append version-appropriate direct multiplayer join flags (--server/--port or --quickPlayMultiplayer)."""
    parsed = parse_quick_join_server(quick_join_server)
    out = list(game_args)
    if not parsed:
        return out
    host, port = parsed
    if supports_modern_quick_play(mc_version):
        if "--quickPlayMultiplayer" not in out:
            out.extend(["--quickPlayMultiplayer", f"{host}:{port}"])
    else:
        if "--server" not in out:
            out.extend(["--server", host, "--port", str(port)])
    return out


def build_dgpu_env(prefer_dgpu: bool = True, base_env: dict[str, str] | None = None) -> dict[str, str]:
    """Build subprocess environment forcing discrete NVIDIA/AMD GPU over integrated graphics."""
    env = dict(base_env if base_env is not None else os.environ)
    if prefer_dgpu:
        env["SHIM_MCCOMPAT"] = "0x800000001"
        env["__NV_PRIME_RENDER_OFFLOAD"] = "1"
        env["__GLX_VENDOR_LIBRARY_NAME"] = "nvidia"
        env["DRI_PRIME"] = "1"
    return env


def ensure_high_performance_gpu_preference(java_exe: Path | str, log_fn=None) -> bool:
    """Register java.exe & javaw.exe as High-Performance GPU (GpuPreference=2;) in Windows DirectX UserGpuPreferences."""
    if os.name != "nt":
        return False
    try:
        import winreg  # type: ignore

        p = Path(java_exe)
        candidate_bins = [p.parent]
        if p.parent.name.lower() == "bin":
            root_dir = p.parent.parent
            candidate_bins.append(root_dir / "jre" / "bin")
            if root_dir.name.lower() == "jre":
                candidate_bins.append(root_dir.parent / "bin")

        targets: list[Path] = []
        for bdir in candidate_bins:
            for exe_name in ("java.exe", "javaw.exe"):
                cand = bdir / exe_name
                if cand.is_file() and cand not in targets:
                    targets.append(cand)
        if p.is_file() and p not in targets:
            targets.insert(0, p)

        reg_path = r"Software\Microsoft\DirectX\UserGpuPreferences"
        changed = False
        with winreg.CreateKeyEx(winreg.HKEY_CURRENT_USER, reg_path, 0, winreg.KEY_READ | winreg.KEY_WRITE) as key:
            for exe in targets:
                if not exe.exists():
                    continue
                resolved = str(exe.resolve())
                existing = ""
                try:
                    val, _ = winreg.QueryValueEx(key, resolved)
                    existing = str(val or "")
                except FileNotFoundError:
                    existing = ""
                if "GpuPreference=2" not in existing:
                    winreg.SetValueEx(key, resolved, 0, winreg.REG_SZ, "GpuPreference=2;")
                    changed = True
        if changed and log_fn:
            log_fn(f"[dGPU Boost] Đã đăng ký High-Performance GPU (RTX/dGPU) cho {p.parent.parent.name}")
        return True
    except Exception as exc:
        if log_fn:
            log_fn(f"[dGPU Boost WARN] Không thể ghi DirectX UserGpuPreferences: {exc}")
        return False


def find_assets_root(game_dir: Path, asset_index: str) -> Path:
    """Resolve assets directory containing a valid indexes/<asset_index>.json with cross-dir fallback."""
    assets_root = game_dir / "assets"
    if not is_valid_json_file(assets_root / "indexes" / f"{asset_index}.json"):
        for _, _, alt_dir in KNOWN_GAME_DIRS:
            if is_valid_json_file(alt_dir / "assets" / "indexes" / f"{asset_index}.json"):
                return alt_dir / "assets"
    return assets_root


def extract_windows_natives_entry(
    lib: dict,
    game_dir: Path,
    natives_dir: Path,
    arch: str,
    allow_download: bool,
    log_fn=None,
) -> int:
    """Extract Windows native DLLs for a Mojang library entry into natives_dir."""
    natives_map = lib.get("natives")
    if not (isinstance(natives_map, dict) and "windows" in natives_map):
        return 0

    name = lib.get("name", "")
    downloads = lib.get("downloads", {})
    clf_key = str(natives_map["windows"]).replace("${arch}", arch)
    clf_info = (downloads.get("classifiers") or {}).get(clf_key, {})
    n_rel = clf_info.get("path")
    if not n_rel and name:
        base_rel = _maven_to_relpath(name)
        if base_rel and base_rel.endswith(".jar"):
            n_rel = base_rel[:-4] + f"-{clf_key}.jar"
    if not n_rel:
        return 0

    n_path = _resolve_file_across_dirs(game_dir, Path("libraries") / n_rel)
    if not n_path and allow_download and clf_info.get("url"):
        target = game_dir / "libraries" / n_rel
        if _download_if_missing(clf_info["url"], target, log_fn):
            n_path = target

    extracted = 0
    if n_path and n_path.is_file():
        excludes = tuple((lib.get("extract") or {}).get("exclude") or ["META-INF/"])
        try:
            with zipfile.ZipFile(n_path, "r") as zf:
                for member in zf.namelist():
                    if member.endswith("/") or any(member.startswith(ex) for ex in excludes):
                        continue
                    out_file = natives_dir / Path(member).name
                    if not out_file.exists():
                        out_file.write_bytes(zf.read(member))
                        extracted += 1
        except Exception:
            pass
    return extracted


def build_launch_spec(
    game_dir: Path,
    version_id: str,
    username: str = "NovaPlayer",
    ram_mb: int = 2048,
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
    """Resolve libraries, natives, Java runtime, classpath, and full command line for launching Minecraft."""
    if not version_id or not str(version_id).strip():
        raise ValueError(f"Chưa chọn phiên bản Minecraft nào trong {game_dir}")
    merged = load_merged_version_json(game_dir, version_id)
    if not merged:
        raise FileNotFoundError(f"Không tìm thấy version JSON cho '{version_id}' trong {game_dir}")

    loader = _detect_loader(merged, version_id)
    mc_ver = (
        extract_mc_version(str(merged.get("jar", "")))
        or extract_mc_version(str(merged.get("inheritsFrom", "")))
        or extract_mc_version(version_id)
        or "1.8.9"
    )
    json_java = (merged.get("javaVersion") or {}).get("majorVersion")
    need_java = expected_java_major(mc_ver, json_java)
    runtimes = find_java_runtimes()
    chosen_java = pick_best_java(runtimes, need_java, java_override)
    if not chosen_java:
        raise RuntimeError(f"Không tìm thấy Java {need_java} trên hệ thống!")

    ver_dir = game_dir / "versions" / version_id
    natives_dir = ver_dir / "natives"
    natives_dir.mkdir(parents=True, exist_ok=True)

    arch = "64" if "64" in platform.machine() or os.environ.get("PROCESSOR_ARCHITECTURE", "").endswith("64") else "32"
    cp_entries: list[str] = []
    seen_cp: set[str] = set()
    missing_libs: list[str] = []

    for lib in merged.get("libraries", []):
        if not _rule_allows(lib.get("rules")):
            continue
        name = lib.get("name", "")
        downloads = lib.get("downloads", {})

        # Native classifier extraction
        natives_map = lib.get("natives")
        if isinstance(natives_map, dict) and "windows" in natives_map:
            extract_windows_natives_entry(lib, game_dir, natives_dir, arch, allow_download, log_fn)
            # Native-only wrapper entries don't need to fail if artifact jar is dummy
            if not downloads.get("artifact") or downloads.get("artifact", {}).get("size", 999) < 64:
                continue

        artifact = downloads.get("artifact", {})
        rel = artifact.get("path") or _maven_to_relpath(name)
        if not rel:
            continue
        jar_path = _resolve_file_across_dirs(game_dir, Path("libraries") / rel)
        if not jar_path and allow_download:
            cand_urls: list[str] = []
            art_url = artifact.get("url") or lib.get("exact_url")
            if art_url:
                cand_urls.append(art_url)
            if lib.get("url"):
                base_url = str(lib["url"]).rstrip("/")
                if base_url.startswith("http"):
                    cand_urls.append(f"{base_url}/{rel}")
            cand_urls.extend([
                f"https://libraries.minecraft.net/{rel}",
                f"https://maven.minecraftforge.net/{rel}",
                f"https://maven.fabricmc.net/{rel}",
                f"https://repo1.maven.org/maven2/{rel}",
            ])
            target = game_dir / "libraries" / rel
            for dl_url in cand_urls:
                if _download_if_missing(dl_url, target, log_fn):
                    jar_path = target
                    break

        if jar_path and jar_path.is_file():
            s = str(jar_path.resolve())
            if s.lower() not in seen_cp:
                seen_cp.add(s.lower())
                cp_entries.append(s)
        else:
            missing_libs.append(f"{name} ({rel})")

    jar_id = str(merged.get("jar") or version_id)
    client_jar = _resolve_file_across_dirs(game_dir, Path("versions") / version_id / f"{version_id}.jar") or _resolve_file_across_dirs(
        game_dir, Path("versions") / jar_id / f"{jar_id}.jar"
    )
    if not client_jar:
        dl_client = ((merged.get("downloads") or {}).get("client") or {}).get("url")
        if allow_download and dl_client:
            target = game_dir / "versions" / jar_id / f"{jar_id}.jar"
            if _download_if_missing(dl_client, target, log_fn):
                client_jar = target
    if not client_jar:
        raise FileNotFoundError(f"Thiếu file client JAR cho phiên bản {version_id} (jar={jar_id})")

    if str(client_jar.resolve()).lower() not in seen_cp:
        cp_entries.append(str(client_jar.resolve()))

    # Resolve assets root (fallback to sibling dir if game_dir lacks valid assets/indexes/<asset_index>.json)
    asset_index = str(merged.get("assets") or (merged.get("assetIndex") or {}).get("id") or "legacy")
    assets_root = find_assets_root(game_dir, asset_index)
    if allow_download and not is_valid_json_file(assets_root / "indexes" / f"{asset_index}.json"):
        idx_url = (merged.get("assetIndex") or {}).get("url")
        if idx_url:
            idx_dest = game_dir / "assets" / "indexes" / f"{asset_index}.json"
            if _download_if_missing(idx_url, idx_dest, log_fn) and is_valid_json_file(idx_dest):
                assets_root = game_dir / "assets"

    classpath_str = os.pathsep.join(cp_entries)
    clean_user = sanitize_username(username, default="NovaPlayer")
    uuid_str = offline_uuid(clean_user)

    substitutions = {
        "${auth_player_name}": clean_user,
        "${version_name}": version_id,
        "${game_directory}": str(game_dir),
        "${assets_root}": str(assets_root),
        "${assets_index_name}": asset_index,
        "${auth_uuid}": uuid_str,
        "${auth_access_token}": "00000000000000000000000000000000",
        "${user_type}": "mojang",
        "${user_properties}": "{}",
        "${version_type}": f"NovaLauncher ({loader})",
        "${natives_directory}": str(natives_dir),
        "${launcher_name}": "NovaLauncher",
        "${launcher_version}": "1.0.0",
        "${classpath}": classpath_str,
        "${resolution_width}": str(width),
        "${resolution_height}": str(height),
        "${clientid}": "novaclient",
        "${auth_xuid}": "0",
    }

    def apply_subs(token: str) -> str:
        out = token
        for k, v in substitutions.items():
            out = out.replace(k, v)
        return out

    # Assemble JVM arguments
    jvm_args = build_jvm_gc_args(ram_mb, jvm_preset, chosen_java["major"], custom_jvm_args)

    raw_jvm = (merged.get("arguments") or {}).get("jvm", [])
    has_cp_flag = False
    if raw_jvm:
        for item in raw_jvm:
            if isinstance(item, str):
                val = apply_subs(item)
                if val == "-cp":
                    has_cp_flag = True
                jvm_args.append(val)
            elif isinstance(item, dict) and _rule_allows(item.get("rules")):
                vals = item.get("value", [])
                if isinstance(vals, str):
                    vals = [vals]
                for v in vals:
                    sub = apply_subs(str(v))
                    if sub == "-cp":
                        has_cp_flag = True
                    jvm_args.append(sub)
    else:
        jvm_args.extend([
            "-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump",
            f"-Djava.library.path={natives_dir}",
            f"-Dminecraft.launcher.brand=NovaLauncher",
            f"-Dminecraft.launcher.version=1.0.0",
        ])

    # Ensure isolated per-version mods folder for Fabric
    if loader == "Fabric":
        mods_ver_dir = game_dir / "mods" / mc_ver
        mods_ver_dir.mkdir(parents=True, exist_ok=True)
        jvm_args = [a for a in jvm_args if not a.startswith("-Dfabric.modsFolder=")]
        jvm_args.append(f"-Dfabric.modsFolder={mods_ver_dir}")
    elif loader == "Forge" and mc_ver == "1.8.9":
        (game_dir / "mods" / "1.8.9").mkdir(parents=True, exist_ok=True)

    if not has_cp_flag and "-cp" not in jvm_args:
        jvm_args.extend(["-cp", classpath_str])

    main_class = str(merged.get("mainClass", "net.minecraft.client.main.Main"))

    # Assemble game arguments
    game_args: list[str] = []
    if merged.get("minecraftArguments"):
        for tok in str(merged["minecraftArguments"]).split():
            game_args.append(apply_subs(tok))
    else:
        for item in (merged.get("arguments") or {}).get("game", []):
            if isinstance(item, str) and item.strip():
                game_args.append(apply_subs(item))
            elif isinstance(item, dict) and _rule_allows(item.get("rules")):
                vals = item.get("value", [])
                if isinstance(vals, str):
                    vals = [vals]
                for v in vals:
                    if str(v).strip():
                        game_args.append(apply_subs(str(v)))

    if "--width" not in game_args and width > 0:
        game_args.extend(["--width", str(width), "--height", str(height)])

    parsed_server = parse_quick_join_server(quick_join_server)
    game_args = append_quick_play_args(game_args, mc_ver, quick_join_server)

    cmd = [chosen_java["path"]] + jvm_args + [main_class] + game_args
    return {
        "command": cmd,
        "cwd": str(game_dir),
        "version_id": version_id,
        "mc_version": mc_ver,
        "loader": loader,
        "main_class": main_class,
        "java": chosen_java,
        "effective_ram_mb": max(512, min(16384, int(ram_mb))),
        "jvm_preset": jvm_preset,
        "prefer_dgpu": bool(prefer_dgpu),
        "quick_join_server": f"{parsed_server[0]}:{parsed_server[1]}" if parsed_server else "",
        "classpath_count": len(cp_entries),
        "natives_dir": str(natives_dir),
        "assets_root": str(assets_root),
        "asset_index": asset_index,
        "missing_libs": missing_libs,
        "username": clean_user,
        "uuid": uuid_str,
    }


def apply_smooth_lobby_189_configs(game_dir: Path) -> list[str]:
    """Ensure Forge 1.8.9 off-thread chunk setup and smooth OptiFine/vanilla transition flags are active."""
    import profile_manager

    changes: list[str] = []
    forge_cfg = game_dir / "config" / "forge.cfg"
    if forge_cfg.is_file() and (os.cpu_count() or 4) >= 4:
        forge_patch = {
            "B:alwaysSetupTerrainOffThread": "true",
            "B:disableVersionCheck": "true",
            "B:Global": "false",
        }
        if profile_manager._update_forge_cfg(forge_cfg, forge_patch, return_changed=True):
            changes.append("[Forge 1.8.9] Bật alwaysSetupTerrainOffThread=true & tắt version check")

    opt_file = game_dir / "optionsof.txt"
    if opt_file.is_file():
        desired = {
            "ofRenderRegions": "true",
            "ofSmartAnimations": "true",
            "ofFastMath": "true",
            "ofLazyChunkLoading": "false" if (os.cpu_count() or 4) >= 4 else "true",
            "ofSmoothWorld": "true",
            "ofSmoothFps": "false",
            "ofShowGlErrors": "false",
            "ofBetterGrass": "1",
            "ofConnectedTextures": "1",
            "ofDynamicLights": "0",
            "ofChunkUpdates": "1",
        }
        if profile_manager._update_kv_file(opt_file, desired, ":", return_changed=True):
            changes.append("[OptiFine 1.8.9] Bật ofRenderRegions, ofSmartAnimations, ofFastMath & tắt ShowGlErrors")

    opt_txt = game_dir / "options.txt"
    if opt_txt.is_file():
        desired_van = {"snooperEnabled": "false", "realmsNotifications": "false"}
        if profile_manager._update_kv_file(opt_txt, desired_van, ":", return_changed=True):
            changes.append("[Vanilla 1.8.9] Tắt snooperEnabled & realmsNotifications")
    return changes


def _make_set_event() -> threading.Event:
    ev = threading.Event()
    ev.set()
    return ev


@dataclass
class GameSessionManager:
    """Supervises launched Minecraft subprocesses and captures live console output."""

    logs: deque = field(default_factory=lambda: deque(maxlen=1500))
    process: subprocess.Popen | None = None
    active_version: str = ""
    active_cwd: str = ""
    started_at: float = 0.0
    last_exit_code: int | None = None
    on_exit_callback: object = None
    lock: threading.Lock = field(default_factory=threading.Lock)
    _launch_lock: threading.Lock = field(default_factory=threading.Lock)
    _pump_done: threading.Event = field(default_factory=_make_set_event)

    def append_log(self, line: str) -> None:
        ts = time.strftime("%H:%M:%S")
        with self.lock:
            self.logs.append(f"[{ts}] {line.rstrip()}")

    def is_running(self) -> bool:
        with self.lock:
            if self.process is None:
                return False
            code = self.process.poll()
            if code is not None:
                self.last_exit_code = code
                self.process = None
                return False
            return True

    def launch(self, spec: dict) -> dict:
        with self._launch_lock:
            if self.is_running():
                raise RuntimeError(f"Minecraft ({self.active_version}) đang chạy! Hãy tắt game trước khi mở lại.")
            # Ensure previous session's post-exit audit finished before resetting logs/configs
            self._pump_done.wait(timeout=3.0)

            with self.lock:
                self.logs.clear()
                self.last_exit_code = None

            self.append_log(f"=== NovaLauncher Khởi Chạy {spec['version_id']} ({spec['loader']} {spec['mc_version']}) ===")
            self.append_log(f"Java: {spec['java']['path']} (Java {spec['java']['major']})")
            self.append_log(f"GameDir: {spec['cwd']} | Tài khoản: {spec['username']} ({spec['uuid']})")
            self.append_log(f"Classpath: {spec['classpath_count']} jars | Natives: {spec['natives_dir']}")
            if spec.get("quick_join_server"):
                self.append_log(f"[Quick Play] Tự động kết nối server: {spec['quick_join_server']}")
            if spec["missing_libs"]:
                self.append_log(f"[Cảnh báo] Thiếu {len(spec['missing_libs'])} thư viện: {', '.join(spec['missing_libs'][:5])}")

            prefer_dgpu = bool(spec.get("prefer_dgpu", True))
            if prefer_dgpu and spec.get("java", {}).get("path"):
                ensure_high_performance_gpu_preference(spec["java"]["path"], log_fn=self.append_log)
            proc_env = build_dgpu_env(prefer_dgpu=prefer_dgpu)

            self._pump_done.clear()
            try:
                proc = subprocess.Popen(
                    spec["command"],
                    cwd=spec["cwd"],
                    env=proc_env,
                    stdout=subprocess.PIPE,
                    stderr=subprocess.STDOUT,
                    text=True,
                    encoding="utf-8",
                    errors="replace",
                    bufsize=1,
                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
                )
            except Exception:
                self._pump_done.set()
                raise
            with self.lock:
                self.process = proc
                self.active_version = spec["version_id"]
                self.active_cwd = str(spec["cwd"])
                self.started_at = time.time()

            threading.Thread(target=self._pump_output, args=(proc,), daemon=True).start()
            return {"pid": proc.pid, "version_id": spec["version_id"]}

    def _pump_output(self, proc: subprocess.Popen) -> None:
        try:
            if proc.stdout is not None:
                for line in proc.stdout:
                    self.append_log(line)
        except Exception as exc:
            self.append_log(f"[Log reader error] {exc}")
        finally:
            if proc.stdout is not None:
                try:
                    proc.stdout.close()
                except Exception:
                    pass
            try:
                code = proc.wait()
            except Exception:
                code = -1
            with self.lock:
                self.last_exit_code = code
                ver = self.active_version
                cwd = self.active_cwd
                started = self.started_at
                cb = self.on_exit_callback
                if self.process is proc:
                    self.process = None
            self.append_log(f"=== Tiến trình Minecraft kết thúc (exit code: {code}) ===")
            if cb is not None and cwd:
                try:
                    cb(version_id=ver, cwd=cwd, started_at=started, exit_code=code)
                except Exception as exc:
                    self.append_log(f"[Post-Session Error] {exc}")
            self._pump_done.set()

    def wait_idle(self, timeout: float = 5.0) -> bool:
        """Wait for active process AND post-session exit hook to finish cleanly."""
        deadline = time.time() + max(0.1, float(timeout))
        while time.time() < deadline:
            if not self.is_running():
                remaining = max(0.05, deadline - time.time())
                return self._pump_done.wait(timeout=remaining)
            time.sleep(0.025)
        return (not self.is_running()) and self._pump_done.is_set()

    def stop(self) -> bool:
        with self.lock:
            proc = self.process
        if proc is None:
            return False
        try:
            if proc.poll() is None:
                proc.terminate()
                self.append_log("[NovaLauncher] Đã gửi tín hiệu dừng game...")
                try:
                    proc.wait(timeout=1.5)
                except subprocess.TimeoutExpired:
                    proc.kill()
                    self.append_log("[NovaLauncher] Tiến trình không phản hồi, đã buộc dừng (kill).")
                    try:
                        proc.wait(timeout=2.0)
                    except Exception:
                        pass
            self._pump_done.wait(timeout=2.0)
            return True
        except Exception:
            return False

    def status(self) -> dict:
        running = self.is_running()
        with self.lock:
            return {
                "running": running,
                "post_session_running": (not running) and (not self._pump_done.is_set()),
                "pid": self.process.pid if self.process else None,
                "active_version": self.active_version if running else "",
                "uptime_sec": int(time.time() - self.started_at) if running and self.started_at else 0,
                "last_exit_code": self.last_exit_code,
                "logs": list(self.logs),
            }
