"""Post-session Minecraft log/crash analyzer and safe auto-optimizer for NovaLauncher."""
from __future__ import annotations

import argparse
from datetime import datetime
import gzip
import json
from pathlib import Path
import time

import launcher_engine
import mod_manager
import pack_manager
import profile_manager

REPORTS_DIR = launcher_engine.APPDATA / ".novaclient" / "launcher" / "session_reports"
LATEST_REPORT_FILE = REPORTS_DIR / "latest_report.json"
MAX_SESSION_REPORTS = 20

OPTIFINE_SAFE_BASELINE: dict[str, str] = {
    "ofRenderRegions": "true",
    "ofSmartAnimations": "true",
    "ofFastMath": "true",
    "ofLazyChunkLoading": "false",
    "ofSmoothWorld": "true",
    "ofSmoothFps": "false",
    "ofFastRender": "false",
    "ofShowGlErrors": "false",
    "ofDynamicLights": "0",
}

VANILLA_SAFE_BASELINE: dict[str, str] = {
    "useVbo": "true",
    "enableVsync": "false",
    "snooperEnabled": "false",
    "realmsNotifications": "false",
}


def _read_tail_text(path: Path, max_bytes: int = 512 * 1024) -> str:
    if not path.is_file():
        return ""
    try:
        if path.suffix.lower() == ".gz":
            chunks: list[bytes] = []
            total = 0
            with gzip.open(path, "rb") as gz:
                while True:
                    chunk = gz.read(65536)
                    if not chunk:
                        break
                    chunks.append(chunk)
                    total += len(chunk)
                    if total > max_bytes * 2:
                        tail = b"".join(chunks)[-max_bytes:]
                        chunks = [tail]
                        total = len(tail)
            raw = b"".join(chunks)
            if len(raw) > max_bytes:
                raw = raw[-max_bytes:]
            return raw.decode("utf-8", errors="replace")

        size = path.stat().st_size
        with open(path, "rb") as f:
            if size > max_bytes:
                f.seek(size - max_bytes)
            raw = f.read()
        return raw.decode("utf-8", errors="replace")
    except Exception:
        return ""


def _read_kv(path: Path, sep: str = ":") -> dict[str, str]:
    out: dict[str, str] = {}
    if not path.is_file():
        return out
    try:
        for ln in path.read_text(encoding="latin-1").splitlines():
            if sep in ln:
                k, v = ln.split(sep, 1)
                out[k.strip()] = v.strip()
    except Exception:
        pass
    return out


def collect_session_artifacts(
    game_dir: Path,
    since_epoch: float = 0.0,
    *,
    hitches_path: Path | None = None,
) -> dict:
    """Gather relevant logs, recent crash reports, Arsenic hitches, and oversized diagnostic dumps."""
    cutoff = since_epoch - 2.0 if since_epoch > 0 else time.time() - 6 * 3600
    logs_dir = game_dir / "logs"
    crash_dir = game_dir / "crash-reports"

    log_files: list[Path] = []
    for name in ("latest.log", "fml-client-latest.log"):
        p = logs_dir / name
        if p.is_file() and (since_epoch <= 0 or p.stat().st_mtime >= cutoff):
            log_files.append(p)

    # If Minecraft was immediately relaunched before running the audit, latest.log only
    # holds a tiny boot snippet while the finished session was rotated to *.log.gz + fml-client-*.log.
    latest_path = logs_dir / "latest.log"
    latest_just_rotated = not latest_path.is_file() or (
        latest_path.stat().st_size < 16 * 1024
        and len(_read_tail_text(latest_path, max_bytes=16 * 1024).splitlines()) < 80
    )
    if logs_dir.is_dir() and latest_just_rotated:
        gz_candidates = sorted(
            logs_dir.glob("*.log.gz"),
            key=lambda p: p.stat().st_mtime,
            reverse=True,
        )
        added_rotated_gz = False
        for gz_p in gz_candidates:
            if gz_p.stat().st_mtime >= cutoff:
                log_files.append(gz_p)
                added_rotated_gz = True
                break
        fml_latest = logs_dir / "fml-client-latest.log"
        fml_small = (
            not fml_latest.is_file()
            or len(_read_tail_text(fml_latest, max_bytes=32 * 1024).splitlines()) < 80
        )
        if added_rotated_gz or fml_small:
            fml_candidates = [
                p for p in sorted(logs_dir.glob("fml-client-*.log"), key=lambda x: x.stat().st_mtime, reverse=True)
                if p.name != "fml-client-latest.log"
            ]
            for fp in fml_candidates:
                if fp.stat().st_mtime >= cutoff and fp not in log_files:
                    log_files.append(fp)
                    break

    if not log_files and latest_path.is_file():
        log_files.append(latest_path)

    crashes: list[Path] = []
    if crash_dir.is_dir():
        candidates = sorted(crash_dir.glob("crash-*.txt"), key=lambda p: p.stat().st_mtime, reverse=True)
        if since_epoch > 0:
            crashes = [p for p in candidates if p.stat().st_mtime >= cutoff]
        else:
            crashes = candidates[:2]

    hs_errs: list[Path] = []
    for p in sorted(game_dir.glob("hs_err_pid*.log"), key=lambda x: x.stat().st_mtime, reverse=True):
        if p.stat().st_mtime >= cutoff:
            hs_errs.append(p)
            if len(hs_errs) >= 2:
                break

    oversized_replays = [
        p for p in sorted(game_dir.glob("replay_pid*.log"))
        if p.is_file() and p.stat().st_size >= 10 * 1024 * 1024
    ]

    hitches_file: Path | None = None
    if hitches_path is not None:
        if hitches_path.is_file():
            hitches_file = hitches_path
    else:
        local_hitch = game_dir / "hitches.log"
        known_roots = {p.resolve() for _, _, p in launcher_engine.KNOWN_GAME_DIRS}
        home_hitch = Path.home() / "Arsenic" / "hitches.log"
        candidate_hitch = local_hitch if local_hitch.is_file() else (home_hitch if game_dir.resolve() in known_roots else None)
        if candidate_hitch is not None and candidate_hitch.is_file() and candidate_hitch.stat().st_mtime >= cutoff:
            hitches_file = candidate_hitch

    return {
        "log_files": log_files,
        "crashes": crashes,
        "hs_errs": hs_errs,
        "hitches_file": hitches_file,
        "oversized_replays": oversized_replays,
    }


def _match_crash_signatures(text: str) -> set[str]:
    tags: set[str] = set()
    if (
        "Generating mipmaps for frame" in text
        or "TextureUtil.func_147949_a" in text
        or ("ArrayIndexOutOfBoundsException" in text and "TextureAtlasSprite" in text)
    ):
        tags.add("mipmap")
    if "OutOfMemoryError" in text or "GC overhead limit exceeded" in text:
        tags.add("oom")
    if (
        "arsenic.runtime.hooks" in text
        and "NoSuchMethodError" in text
        and ("Badlion" in text or "EnchantmentHelper.getModifierForCreature" in text)
    ):
        tags.add("arsenic_badlion")
    if "DefaultResourcePack.getPackImage" in text and "input == null" in text:
        tags.add("badlion_pack_png")
    if "ZipCoder.toString" in text and "IllegalArgumentException: MALFORMED" in text:
        tags.add("zip_malformed")
    return tags


def diagnose_session_artifacts(
    artifacts: dict,
    exit_code: int | None = None,
    *,
    game_dir: Path | None = None,
) -> dict:
    """Scan recent logs, crash reports, and hitch logs for FPS, GL, memory, and mod issues."""
    log_texts = [_read_tail_text(p) for p in artifacts.get("log_files", [])]
    hs_texts = [_read_tail_text(p) for p in artifacts.get("hs_errs", [])]
    crash_entries = [(p.name, _read_tail_text(p)) for p in artifacts.get("crashes", [])]
    corpus = "\n".join(log_texts + hs_texts + [t for _, t in crash_entries])

    crash_by_tag: dict[str, list[str]] = {
        "mipmap": [],
        "oom": [],
        "arsenic_badlion": [],
        "badlion_pack_png": [],
        "zip_malformed": [],
    }
    unclassified_crashes: list[str] = []
    for cname, ctext in crash_entries:
        matched = _match_crash_signatures(ctext)
        if not matched:
            unclassified_crashes.append(cname)
        for tag in matched:
            crash_by_tag[tag].append(cname)

    log_sigs = _match_crash_signatures("\n".join(log_texts + hs_texts))
    mipmap_crash = bool(crash_by_tag["mipmap"] or "mipmap" in log_sigs)
    oom_error = bool(crash_by_tag["oom"] or "oom" in log_sigs)
    arsenic_badlion_mismatch = bool(crash_by_tag["arsenic_badlion"] or "arsenic_badlion" in log_sigs)
    badlion_pack_png_crash = bool(crash_by_tag["badlion_pack_png"] or "badlion_pack_png" in log_sigs)
    zip_malformed_crash = bool(crash_by_tag["zip_malformed"] or "zip_malformed" in log_sigs)

    java8u51_crash = (
        "EXCEPTION_ACCESS_VIOLATION" in corpus
        and ("25.51-b03" in corpus or "jre1.8.0_51" in corpus)
    )
    fastrender_conflict = "ofFastRender" in corpus and "OpenGL Error" in corpus
    missing_sky_textures: list[str] = []
    session_packs: list[str] = []
    for ln in corpus.splitlines():
        if "CustomSky: Texture not found:" in ln:
            tex = ln.split("CustomSky: Texture not found:", 1)[1].strip()
            if tex and tex not in missing_sky_textures:
                missing_sky_textures.append(tex)
        elif "Reloading ResourceManager:" in ln:
            raw_list = ln.split("Reloading ResourceManager:", 1)[1]
            for item in raw_list.split(","):
                pname = item.strip()
                if pname.lower().endswith(".zip") and pname not in session_packs:
                    session_packs.append(pname)
    customsky_missing_count = corpus.count("CustomSky: Texture not found")
    customsky_blocked = customsky_missing_count > 0
    rpo_still_enabled = True
    rp_health: dict | None = None
    if game_dir is not None:
        mods_189 = game_dir / "mods" / "1.8.9"
        if mods_189.is_dir():
            rpo_still_enabled = any(
                "resourcepackorganizer" in p.name.lower() and p.name.lower().endswith(".jar")
                for p in mods_189.iterdir()
                if p.is_file()
            )
        rp_health = pack_manager.check_resource_packs_health(game_dir)
    gl_errors = corpus.count("OpenGL Error") + corpus.count("GL ERROR") + corpus.count("Post render")
    tick_lag_count = corpus.count("Something's taking too long") + corpus.count("Can't keep up")
    biome_oob_count = corpus.count("Biome ID is out of bounds")
    sound_reloads = corpus.count("Sound engine started")
    stitching_pack_wipe = "Caught error stitching, removing all assigned resourcepacks" in corpus
    arsenic_pack_probe_warns = corpus.count("Unable to parse metadata section of resourcepack: arsenic")
    dead_server_pings = corpus.count("Can't ping ")
    pack_icon_leak_count = corpus.count("Failed to load texture: minecraft:dynamic/texturepackicon_")
    missing_pack_mcmeta_novaclient = "Mod NovaClient is missing a pack.mcmeta file" in corpus
    missing_fabric_api = (
        "HARD_DEP novaclient" in corpus
        or "depends fabric-api" in corpus
        or "yêu cầu bất kỳ phiên bản trên fabric-api" in corpus
        or "requires any version of fabric-api" in corpus
    )
    missing_fabric_mc_ver = ""
    if missing_fabric_api:
        for ln in corpus.splitlines():
            if "Loading Minecraft " in ln and " with Fabric Loader" in ln:
                part = ln.split("Loading Minecraft ", 1)[1].split(" with Fabric Loader", 1)[0].strip()
                if part:
                    missing_fabric_mc_ver = part
                    break

    hitch_count = 0
    max_hitch_ms = 0
    hitch_pack_stalls = 0
    hitch_dns_stalls = 0
    hitches_file = artifacts.get("hitches_file")
    if hitches_file is not None:
        htext = _read_tail_text(hitches_file, max_bytes=256 * 1024)
        for ln in htext.splitlines():
            if "frame stalled " in ln:
                hitch_count += 1
                try:
                    ms_part = ln.split("frame stalled ", 1)[1].split("ms", 1)[0].strip()
                    max_hitch_ms = max(max_hitch_ms, int(ms_part))
                except ValueError:
                    pass
        hitch_pack_stalls = htext.count("GuiCustomResourcePacks") + htext.count("SoundManager.func_148596_a")
        hitch_dns_stalls = htext.count("OldServerPinger") + htext.count("DnsClient.doUdpQuery")

    findings: list[dict] = []
    if arsenic_badlion_mismatch:
        ref = crash_by_tag["arsenic_badlion"][0] if crash_by_tag["arsenic_badlion"] else "Badlion 2.0.0"
        findings.append({
            "level": "error",
            "title": f"Crash {ref}: Xung đột Arsenic ↔ Badlion 2.0.0",
            "detail": "Arsenic gọi tên MCP (getModifierForCreature) trong khi Badlion dùng func_152377_a. Không inject Arsenic khi chạy Badlion 2.0.0.",
        })
    if badlion_pack_png_crash:
        ref = crash_by_tag["badlion_pack_png"][0] if crash_by_tag["badlion_pack_png"] else "Badlion 2.0.0"
        findings.append({
            "level": "ok",
            "title": f"Crash cũ {ref}: Thiếu /pack.png trên Badlion 2.0.0 (Đã vá)",
            "detail": "NovaLauncher tự gắn badlion-resourcefix.jar (/pack.png + pack.mcmeta + vi_VN.lang) lên đầu classpath.",
        })
    if missing_fabric_api:
        fapi_ver = missing_fabric_mc_ver or "Fabric"
        fapi_installed = False
        if game_dir is not None and missing_fabric_mc_ver:
            mods_f = game_dir / "mods" / mod_manager.mc_ver_normalize(missing_fabric_mc_ver)
            if mods_f.is_dir():
                fapi_installed = any("fabric-api" in p.name.lower() for p in mods_f.glob("*.jar"))
        findings.append({
            "level": "ok" if fapi_installed else "error",
            "title": f"Thiếu fabric-api trên {fapi_ver}" + (" (Đã vá)" if fapi_installed else ""),
            "detail": (
                f"Đã tự động cài fabric-api vào mods/{missing_fabric_mc_ver}/ cho NovaClient."
                if fapi_installed
                else f"NovaClient {fapi_ver} cần fabric-api trong mods/{missing_fabric_mc_ver or '<ver>'}/. Chạy Tối ưu hoặc Khởi chạy để tự cài."
            ),
        })
    if zip_malformed_crash:
        ref = crash_by_tag["zip_malformed"][0] if crash_by_tag["zip_malformed"] else "ZipFile"
        if rp_health is not None and rp_health.get("checked_zip_count", 0) > 0 and not rp_health.get("malformed_zips"):
            findings.append({
                "level": "ok",
                "title": f"Crash cũ {ref}: Lỗi ZipFile MALFORMED (Đã vá)",
                "detail": "Toàn bộ header UTF-8 trong resourcepacks đã sạch (0 lỗi) và NovaClient-1.8.9 đã tích hợp MixinFileResourcePack chống lỗi.",
            })
        else:
            findings.append({
                "level": "warn",
                "title": f"Crash {ref}: Lỗi ZipFile MALFORMED khi reload Resource Pack",
                "detail": "Tránh ghi đè file JAR khi game đang chạy hoặc kiểm tra pack có entry lỗi UTF-8 (ví dụ bản gốc Cooldudes 15k Pack.zip).",
            })
    if customsky_blocked:
        if rpo_still_enabled:
            findings.append({
                "level": "error",
                "title": f"CustomSky bị chặn ({customsky_missing_count} texture không nạp được)",
                "detail": "ResourcePackOrganizer chặn OptiFine đọc mcpatcher/sky/world0/*. Sẽ tự tắt (.jar.disabled) vì NovaClient đã hỗ trợ pack-custum/.",
            })
        elif rp_health is not None and rp_health.get("checked_active_count", 0) > 0 and not rp_health.get("missing_sky"):
            findings.append({
                "level": "ok",
                "title": "Lỗi CustomSky ở phiên cũ (Đã vá)",
                "detail": "Các pack đang chọn hiện có đầy đủ file texture CustomSky và ResourcePackOrganizer đã tắt.",
            })
        else:
            sample_sky = ", ".join(missing_sky_textures[:2]) or "mcpatcher/sky/world0/*"
            findings.append({
                "level": "warn",
                "title": f"Resource Pack thiếu texture CustomSky ({customsky_missing_count} file)",
                "detail": f"Pack đang chọn trỏ tới file không tồn tại: {sample_sky}. Có thể tự sửa bằng tối ưu sau phiên.",
            })
    if mipmap_crash:
        findings.append({
            "level": "error",
            "title": "Phát hiện lỗi TextureUtil / Mipmap pack 32x",
            "detail": "Tự động đặt mipmapLevels=0 & ofMipmapType=0 để chống crash ArrayIndexOutOfBoundsException khi tải pack động.",
        })
    if oom_error:
        findings.append({
            "level": "error",
            "title": "Lỗi tràn bộ nhớ Heap (OutOfMemoryError)",
            "detail": "Khuyến nghị tăng RAM trong Settings hoặc đảm bảo anti_oom / heap_guard đang bật.",
        })
    if unclassified_crashes:
        findings.append({
            "level": "warn",
            "title": f"Phát hiện crash report gần đây: {unclassified_crashes[0]}",
            "detail": "Kiểm tra lại stacktrace để xác định mod hoặc resource pack gây xung đột.",
        })

    if java8u51_crash:
        findings.append({
            "level": "error",
            "title": "JVM Crash 0xc0000005 trên Java 8u51 cũ",
            "detail": "Nên khởi chạy bằng NovaLauncher (dùng Temurin Java 8u452) thay cho jre-legacy 8u51 của TLauncher.",
        })
    if hitch_count > 0:
        detail_parts = [f"Lớn nhất {max_hitch_ms} ms"]
        if hitch_pack_stalls > 0:
            detail_parts.append("chủ yếu khi reload Sound/ResourcePack")
        if hitch_dns_stalls > 0 or dead_server_pings > 0:
            detail_parts.append("DNS ping server chết ở màn Multiplayer")
        findings.append({
            "level": "warn" if max_hitch_ms >= 500 else "ok",
            "title": f"Nhật ký Arsenic HitchWatchdog ({hitch_count} lần khựng khung hình)",
            "detail": "; ".join(detail_parts) + ".",
        })
    if pack_icon_leak_count > 0:
        findings.append({
            "level": "warn",
            "title": f"Lỗi mất icon Resource Pack sau khi đóng/mở menu ({pack_icon_leak_count} lần)",
            "detail": "Bản NovaClient-1.8.9 mới đã reset locationTexturePackIcon=null khi dọn VRAM để không còn lỗi FileNotFoundException.",
        })
    if missing_pack_mcmeta_novaclient:
        findings.append({
            "level": "ok",
            "title": "Cảnh báo thiếu pack.mcmeta trên NovaClient-1.8.9",
            "detail": "Đã bổ sung pack.mcmeta vào bản build JAR mới để Forge không phải tạo pack giả khi khởi động.",
        })
    if arsenic_pack_probe_warns > 0:
        findings.append({
            "level": "ok",
            "title": f"Cảnh báo Arsenic thiếu pack.mcmeta khi mở Resource Packs ({arsenic_pack_probe_warns} lần)",
            "detail": "Arsenic inject mod không kèm pack.mcmeta nên Minecraft log cảnh báo khi mở menu Pack; hoàn toàn vô hại, không gây crash.",
        })
    if dead_server_pings > 0 and hitch_count == 0:
        findings.append({
            "level": "ok",
            "title": f"Timeout ping server Multiplayer không phản hồi ({dead_server_pings} lần)",
            "detail": "Có thể xóa hoặc bỏ ghim server chết ở màn Multiplayer để vào danh sách server nhanh hơn.",
        })
    if tick_lag_count > 0:
        findings.append({
            "level": "warn",
            "title": f"Cảnh báo khựng khung hình/tick ({tick_lag_count} lần)",
            "detail": "Sẽ tối ưu hạt/bóng/chunks và module culling trong NovaClient.",
        })
    if gl_errors > 0:
        findings.append({
            "level": "warn",
            "title": f"Phát hiện {gl_errors} cảnh báo OpenGL Error",
            "detail": "Tắt ofShowGlErrors, đảm bảo ofFastRender=false và bật GL Hygiene.",
        })
    if biome_oob_count > 0:
        findings.append({
            "level": "ok",
            "title": f"Cảnh báo Biome ID ({biome_oob_count} dòng từ server hiện đại)",
            "detail": "Bình thường trên server proxy 1.21→1.8.9; alwaysSetupTerrainOffThread giảm tác động khựng chunk.",
        })
    if sound_reloads > 1:
        findings.append({
            "level": "ok",
            "title": f"Reload Resource Pack ({sound_reloads} lần)",
            "detail": "PackOptimizer Anti-OOM giữ ổn định RAM khi đổi pack.",
        })
    if exit_code not in (None, 0) and not artifacts.get("crashes"):
        findings.append({
            "level": "warn",
            "title": f"Phiên game kết thúc với exit code {exit_code}",
            "detail": "Không có file crash mới nhưng exit code khác 0.",
        })

    if not findings:
        findings.append({
            "level": "ok",
            "title": "Phiên chơi sạch — 0 lỗi crash",
            "detail": "Đã rà soát log phiên chơi và xác nhận các tham số tối ưu đang ở trạng thái tốt nhất.",
        })

    return {
        "mipmap_crash": mipmap_crash,
        "oom_error": oom_error,
        "arsenic_badlion_mismatch": arsenic_badlion_mismatch,
        "badlion_pack_png_crash": badlion_pack_png_crash,
        "java8u51_crash": java8u51_crash,
        "fastrender_conflict": fastrender_conflict,
        "customsky_blocked": customsky_blocked,
        "customsky_missing_count": customsky_missing_count,
        "gl_errors": gl_errors,
        "tick_lag_count": tick_lag_count,
        "biome_oob_count": biome_oob_count,
        "sound_reloads": sound_reloads,
        "hitch_count": hitch_count,
        "max_hitch_ms": max_hitch_ms,
        "pack_icon_leak_count": pack_icon_leak_count,
        "dead_server_pings": dead_server_pings,
        "arsenic_pack_probe_warns": arsenic_pack_probe_warns,
        "stitching_pack_wipe": stitching_pack_wipe,
        "missing_fabric_api": missing_fabric_api,
        "missing_fabric_mc_ver": missing_fabric_mc_ver,
        "session_packs": session_packs,
        "findings": findings,
    }


def _tune_novaclient_performance_only(game_dir: Path, diagnostics: dict) -> list[str]:
    """Tune FPS/Memory NovaClient modules while preserving all user cosmetics and HUD settings."""
    cfg_file = game_dir / "config" / "novaclient" / "config.json"
    if not cfg_file.is_file():
        return []

    cfg = profile_manager.read_config(game_dir)
    if not isinstance(cfg.get("modules"), dict):
        return []
    mods = cfg["modules"]
    desired_updates: dict[str, dict] = {
        "fps_boost": {"no_shadows": True, "fast_clouds": True, "no_vsync": True, "fast_leaves": True},
        "memory_fix": {"skip_world_gc": True, "fast_world_switch": True, "clean_disconnect": True, "heap_guard": True},
        "inject_optimizer": {"no_profiler": True, "gl_hygiene": True, "hud_throttle": True},
        "pack_optimizer": {"folder_browser": True, "fast_switch": True, "anti_oom": True, "ignore_format": True},
        "entity_culling": {"hide_invis_stands": True, "occlusion": True, "keep_players": True},
        "tile_culling": {"cull_signs": True, "tile_occlusion": True, "keep_beacons": True},
        "unfocused_fps": {"unfocused_limit": 30.0},
    }
    if diagnostics.get("tick_lag_count", 0) >= 2:
        desired_updates["particle_optimizer"] = {"keep_crits": True, "skip_ambient": True}

    changed_mods: list[str] = []
    for mod_id, settings_patch in desired_updates.items():
        entry = mods.get(mod_id)
        if not isinstance(entry, dict):
            entry = {}
            mods[mod_id] = entry
        mod_changed = False
        if not entry.get("enabled"):
            entry["enabled"] = True
            mod_changed = True
        st = entry.get("settings")
        if not isinstance(st, dict):
            st = {}
            entry["settings"] = st
        for sk, sv in settings_patch.items():
            if st.get(sk) != sv:
                st[sk] = sv
                mod_changed = True
        if mod_changed:
            changed_mods.append(mod_id)

    if changed_mods:
        profile_manager.write_config(game_dir, cfg)
        return [f"[NovaClient] Tối ưu giữ nguyên Ngoại Trang cho: {', '.join(changed_mods)}"]
    return []


def apply_safe_optimizations(
    game_dir: Path,
    diagnostics: dict,
    *,
    version_id: str = "",
    session_packs: list[str] | None = None,
    apply_fixes: bool = True,
    check_running: bool = True,
    log_fn=None,
) -> dict:
    """Apply safe OptiFine, Vanilla, Forge, and NovaClient performance optimizations post-session."""
    actions: list[str] = []
    skipped_running = bool(check_running and profile_manager._is_minecraft_running())
    if not apply_fixes or skipped_running:
        if skipped_running and log_fn:
            log_fn("[Post-Session] Minecraft đang mở nên bỏ qua ghi đè file cấu hình.")
        return {"applied": False, "skipped_running": skipped_running, "actions": actions}

    # 1. Reuse existing Forge 1.8.9 off-thread chunk + base smooth transition helper & disable conflicting ResourcePackOrganizer
    actions.extend(mod_manager.remove_conflicting_fdpclient(game_dir, check_running=False))
    actions.extend(mod_manager.disable_conflicting_rpo_189(game_dir))
    actions.extend(launcher_engine.apply_smooth_lobby_189_configs(game_dir))
    checked_fabric_vers: set[str] = set()
    for ns in mod_manager.get_novaclient_sync_status(game_dir):
        if ns["mc_version"] != "1.8.9" and ns.get("enabled"):
            checked_fabric_vers.add(ns["mc_version"])
            actions.extend(
                mod_manager.ensure_fabric_api(
                    game_dir,
                    ns["mc_version"],
                    allow_download=True,
                    check_running=False,
                    log_fn=log_fn,
                )
            )
    miss_ver = diagnostics.get("missing_fabric_mc_ver") or ""
    if diagnostics.get("missing_fabric_api") and miss_ver and miss_ver not in checked_fabric_vers:
        actions.extend(
            mod_manager.ensure_fabric_api(
                game_dir,
                miss_ver,
                allow_download=True,
                check_running=False,
                log_fn=log_fn,
            )
        )

    # 2. OptiFine / Vanilla safety & mipmap crash prevention (preserving 0xA7 bytes via _update_kv_file)
    of_file = game_dir / "optionsof.txt"
    if of_file.is_file():
        cur_of = _read_kv(of_file, ":")
        of_patch: dict[str, str] = {}
        for k, v in OPTIFINE_SAFE_BASELINE.items():
            if cur_of.get(k) != v:
                of_patch[k] = v
        if diagnostics.get("mipmap_crash") or cur_of.get("ofMipmapType", "0") != "0":
            if cur_of.get("ofMipmapType") != "0":
                of_patch["ofMipmapType"] = "0"
        if (
            cur_of.get("ofCustomSky") == "true"
            or diagnostics.get("tick_lag_count", 0) >= 2
            or diagnostics.get("hitch_count", 0) >= 5
        ) and cur_of.get("ofClouds") != "3":
            of_patch["ofClouds"] = "3"
        if of_patch:
            profile_manager._update_kv_file(of_file, of_patch, ":")
            actions.append("[OptiFine] Tinh chỉnh: " + ", ".join(f"{k}={v}" for k, v in of_patch.items()))

    van_file = game_dir / "options.txt"
    if van_file.is_file():
        cur_van = _read_kv(van_file, ":")
        van_patch: dict[str, str] = {}
        for k, v in VANILLA_SAFE_BASELINE.items():
            if cur_van.get(k) != v:
                van_patch[k] = v
        if diagnostics.get("mipmap_crash") or cur_van.get("mipmapLevels", "0") != "0":
            if cur_van.get("mipmapLevels") != "0":
                van_patch["mipmapLevels"] = "0"
        if diagnostics.get("tick_lag_count", 0) >= 2:
            if cur_van.get("entityShadows") != "false":
                van_patch["entityShadows"] = "false"
            if cur_van.get("particles") == "0":
                van_patch["particles"] = "1"
        if van_patch:
            profile_manager._update_kv_file(van_file, van_patch, ":")
            actions.append("[Vanilla] Tinh chỉnh: " + ", ".join(f"{k}={v}" for k, v in van_patch.items()))

    # 3. NovaClient performance modules (never touches cosmetics or HUD slots)
    actions.extend(_tune_novaclient_performance_only(game_dir, diagnostics))

    # 3b. Snapshot active Resource Packs / repair MALFORMED ZIPs & active/session mcmeta/CustomSky errors
    session_mc = launcher_engine.extract_mc_version(version_id) or "1.8.9"
    rp_res = pack_manager.preserve_or_restore_resource_packs(
        game_dir,
        mc_version=session_mc,
        force_restore=bool(diagnostics.get("stitching_pack_wipe")),
        check_running=False,
    )
    if rp_res.get("restored"):
        actions.append(f"[ResourcePack] Khôi phục pack phiên trước: {', '.join(rp_res.get('packs', []))}")

    san_res = pack_manager.sanitize_resource_packs(
        game_dir,
        check_running=False,
        extra_pack_names=session_packs or diagnostics.get("session_packs"),
    )
    if san_res.get("repaired_zips"):
        actions.append(f"[ResourcePack] Vá header UTF-8 ZIP tránh lỗi MALFORMED: {', '.join(san_res['repaired_zips'])}")
    if san_res.get("repaired_meta"):
        actions.append(f"[ResourcePack] Sửa metadata/CustomSky lỗi: {', '.join(san_res['repaired_meta'])}")

    # 4. Prune only bloated >10MB replay_pid*.log files
    removed_mb = 0.0
    for rp in list(game_dir.glob("replay_pid*.log")):
        try:
            sz = rp.stat().st_size
            if sz >= 10 * 1024 * 1024:
                rp.unlink()
                removed_mb += sz / (1024 * 1024)
        except OSError:
            pass
    if removed_mb > 0:
        actions.append(f"[Housekeeping] Dọn file replay_pid phình to ({removed_mb:.1f} MB)")

    if log_fn:
        if actions:
            for a in actions:
                log_fn(f"[Post-Session] {a}")
        else:
            log_fn("[Post-Session] Tất cả thông số tối ưu đều đã chuẩn, không cần sửa thêm.")

    return {"applied": bool(actions), "skipped_running": False, "actions": actions}


def get_latest_report() -> dict | None:
    if not LATEST_REPORT_FILE.is_file():
        return None
    try:
        return json.loads(LATEST_REPORT_FILE.read_text(encoding="utf-8"))
    except Exception:
        return None


def run_post_session_audit(
    game_dir: Path,
    *,
    since_epoch: float = 0.0,
    version_id: str = "",
    exit_code: int | None = None,
    apply_fixes: bool = True,
    check_running: bool = True,
    persist_report: bool | None = None,
    hitches_path: Path | None = None,
    log_fn=None,
) -> dict:
    """Analyze logs/crashes from a finished or recent session and apply safe optimizations."""
    artifacts = collect_session_artifacts(game_dir, since_epoch=since_epoch, hitches_path=hitches_path)
    diagnostics = diagnose_session_artifacts(artifacts, exit_code=exit_code, game_dir=game_dir)
    opt_res = apply_safe_optimizations(
        game_dir,
        diagnostics,
        version_id=version_id,
        apply_fixes=apply_fixes,
        check_running=check_running,
        log_fn=log_fn,
    )

    now = datetime.now()
    report = {
        "timestamp": now.isoformat(timespec="seconds"),
        "display_time": now.strftime("%H:%M:%S %d/%m/%Y"),
        "game_dir": str(game_dir),
        "version_id": version_id or "Recent Session",
        "exit_code": exit_code,
        "checked_logs": [p.name for p in artifacts["log_files"]],
        "checked_crashes": [p.name for p in artifacts["crashes"]],
        "checked_hs_errs": [p.name for p in artifacts["hs_errs"]],
        "findings": diagnostics["findings"],
        "metrics": {
            "gl_errors": diagnostics["gl_errors"],
            "tick_lag_count": diagnostics["tick_lag_count"],
            "biome_oob_count": diagnostics["biome_oob_count"],
            "sound_reloads": diagnostics["sound_reloads"],
            "hitch_count": diagnostics.get("hitch_count", 0),
            "max_hitch_ms": diagnostics.get("max_hitch_ms", 0),
            "pack_icon_leak_count": diagnostics.get("pack_icon_leak_count", 0),
            "dead_server_pings": diagnostics.get("dead_server_pings", 0),
            "arsenic_pack_probe_warns": diagnostics.get("arsenic_pack_probe_warns", 0),
            "mipmap_crash": diagnostics["mipmap_crash"],
            "oom_error": diagnostics["oom_error"],
        },
        "optimization": opt_res,
    }

    if persist_report if persist_report is not None else apply_fixes:
        REPORTS_DIR.mkdir(parents=True, exist_ok=True)
        payload = json.dumps(report, indent=2, ensure_ascii=False)
        launcher_engine.atomic_write_text(LATEST_REPORT_FILE, payload)
        hist_file = REPORTS_DIR / f"session_{now.strftime('%Y%m%d_%H%M%S')}.json"
        launcher_engine.atomic_write_text(hist_file, payload)
        # Enforce bounded retention so 7+ days of gameplay never bloat disk
        existing = sorted(
            REPORTS_DIR.glob("session_*.json"),
            key=lambda p: (p.stat().st_mtime if p.exists() else 0.0, p.name),
            reverse=True,
        )
        for stale in existing[MAX_SESSION_REPORTS:]:
            try:
                stale.unlink()
            except OSError:
                pass
    return report


def _resolve_default_game_dir() -> Path:
    for _, _, p in launcher_engine.KNOWN_GAME_DIRS:
        if p.is_dir():
            return p
    return launcher_engine.KNOWN_GAME_DIRS[0][2]


def main() -> None:
    parser = argparse.ArgumentParser(description="Analyze recent Minecraft session logs and optimize settings safely.")
    parser.add_argument("--game-dir", type=str, default="", help="Minecraft game directory path")
    parser.add_argument("--dry-run", action="store_true", help="Diagnose logs without modifying config files")
    parser.add_argument("--json", action="store_true", help="Output JSON report")
    args = parser.parse_args()

    gdir = Path(args.game_dir) if args.game_dir else _resolve_default_game_dir()
    report = run_post_session_audit(
        gdir,
        apply_fixes=not args.dry_run,
        check_running=True,
    )
    if args.json:
        print(json.dumps(report, indent=2, ensure_ascii=False))
    else:
        print(f"=== Post-Session Audit ({report['display_time']}) ===")
        print(f"GameDir : {report['game_dir']}")
        print(f"Logs    : {report['checked_logs']} | Crashes: {report['checked_crashes']}")
        for f in report["findings"]:
            print(f"[{f['level'].upper()}] {f['title']} - {f['detail']}")
        print("Applied Actions:", report["optimization"]["actions"] or ["None needed"])


if __name__ == "__main__":
    main()
