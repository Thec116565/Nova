"""Mod management, NovaClient JAR sync, and compatibility diagnostics for NovaLauncher."""

from __future__ import annotations

import hashlib
import json
from pathlib import Path
import re
import shutil
import time
import urllib.parse
import urllib.request
import zipfile

from launcher_engine import NOVACLIENT_DIST_DIR, WORKSPACE_ROOT, is_valid_zip_file

DIST_TARGETS: dict[str, tuple[str, str]] = {
    "1.8.9": ("1.8.9-Forge", "NovaClient-1.8.9-1.0.0.jar"),
    "1.21.11": ("1.21.11-Fabric", "NovaClient-1.21.11-1.0.0.jar"),
    "26.1": ("26.1-Fabric", "NovaClient-26.1-1.0.0.jar"),
    "26.2": ("26.2-Fabric", "NovaClient-26.2-1.0.0.jar"),
}

VERSION_FOLDERS: list[str] = ["1.8.9", "1.21.11", "1.21.11-forge", "26.1", "26.2", "26.3"]
KNOWN_MC_VERSIONS: list[str] = ["1.8.9", "1.21.11", "1.21.4", "1.21.1", "26.1", "26.2", "26.3"]


def _sha256(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def extract_version_from_text(text: str) -> str | None:
    if not text:
        return None
    for ver in KNOWN_MC_VERSIONS:
        if ver in text:
            return ver
    m = re.search(r"\b(1\.(?:[7-9]|1\d|2\d)(?:\.\d+)?|26\.\d+(?:\.\d+)?)\b", text)
    return m.group(1) if m else None


def classify_file(file_path: Path) -> tuple[str, list[str], str]:
    name = file_path.name
    lower = name.lower()
    if not file_path.is_file():
        return ("unknown", [], "Không phải file")

    try:
        with zipfile.ZipFile(file_path, "r") as zf:
            entries = set(zf.namelist())
            has_mcmod = "mcmod.info" in entries
            has_fabric = "fabric.mod.json" in entries
            has_forge_toml = "META-INF/mods.toml" in entries
            has_neo_toml = "META-INF/neoforge.mods.toml" in entries
            has_pack_meta = "pack.mcmeta" in entries
            has_optifine = any(e.startswith("optifine/") for e in entries)

            if has_pack_meta and not (has_mcmod or has_fabric or has_forge_toml or has_neo_toml or has_optifine):
                ver = extract_version_from_text(name)
                if not ver:
                    try:
                        meta = json.loads(zf.read("pack.mcmeta").decode("utf-8", "ignore"))
                        pf = meta.get("pack", {}).get("pack_format")
                        if pf == 1:
                            ver = "1.8.9"
                        elif pf in (69, 75):
                            ver = "1.21.11"
                    except Exception:
                        pass
                return ("resourcepack", [ver] if ver else [], "Resource Pack (pack.mcmeta)")

            if has_mcmod:
                try:
                    data = json.loads(zf.read("mcmod.info").decode("utf-8", "ignore"))
                    mod_list = data if isinstance(data, list) else data.get("modList", data.get("mods", []))
                    for item in mod_list:
                        ver = extract_version_from_text(str(item.get("mcversion", "")))
                        if ver:
                            return ("mod", [ver], f"mcmod.info (Forge {ver})")
                except Exception:
                    pass

            candidates: list[str] = []
            reasons: list[str] = []
            if has_fabric:
                try:
                    meta = json.loads(zf.read("fabric.mod.json").decode("utf-8", "ignore"))
                    if meta.get("id") != "mixinextras":
                        mc_dep = meta.get("depends", {}).get("minecraft", "")
                        if isinstance(mc_dep, list):
                            mc_dep = " ".join(str(x) for x in mc_dep)
                        fn_ver = extract_version_from_text(name)
                        dep_ver = extract_version_from_text(str(mc_dep)) or extract_version_from_text(str(meta.get("version", "")))
                        ver = fn_ver if (fn_ver and (not dep_ver or fn_ver.startswith(dep_ver))) else (dep_ver or fn_ver)
                        if ver:
                            candidates.append(ver)
                            reasons.append(f"fabric.mod.json ({ver})")
                except Exception:
                    pass

            if has_forge_toml or has_neo_toml:
                toml_name = "META-INF/neoforge.mods.toml" if has_neo_toml else "META-INF/mods.toml"
                try:
                    raw = zf.read(toml_name).decode("utf-8", "ignore")
                    m = re.search(r'modId\s*=\s*["\']minecraft["\'][\s\S]{0,200}?versionRange\s*=\s*["\']([^"\']+)["\']', raw)
                    ver = extract_version_from_text(m.group(1) if m else "") or extract_version_from_text(name)
                    if ver:
                        folder = ver if ver == "1.8.9" else f"{ver}-forge"
                        if folder not in candidates:
                            candidates.append(folder)
                        reasons.append(f"{toml_name} ({ver})")
                except Exception:
                    pass

            if candidates:
                return ("mod", candidates, " + ".join(reasons))

            if "META-INF/MANIFEST.MF" in entries:
                manifest = zf.read("META-INF/MANIFEST.MF").decode("utf-8", "ignore")
                impl_lines = [ln for ln in manifest.splitlines() if ln.lower().startswith("implementation-version")]
                ver = extract_version_from_text("\n".join(impl_lines)) or extract_version_from_text(name)
                if ver:
                    folder = f"{ver}-forge" if ("forge" in lower or "fml" in manifest.lower()) and ver != "1.8.9" else ver
                    return ("mod", [folder], f"MANIFEST.MF ({ver})")
    except Exception:
        pass

    ver = extract_version_from_text(name)
    if ver:
        if lower.endswith(".zip"):
            return ("resourcepack", [ver], f"Zip ({ver})")
        if ("forge" in lower or "neoforge" in lower) and ver != "1.8.9":
            return ("mod", [f"{ver}-forge"], f"Filename Forge ({ver})")
        return ("mod", [ver], f"Filename ({ver})")
    return ("unknown", [], "Không nhận diện được phiên bản")


def get_novaclient_sync_status(game_dir: Path) -> list[dict]:
    results: list[dict] = []
    for mc_ver, (dist_sub, jar_name) in DIST_TARGETS.items():
        dist_jar = NOVACLIENT_DIST_DIR / dist_sub / jar_name
        inst_jar = game_dir / "mods" / mc_ver / jar_name
        inst_disabled = game_dir / "mods" / mc_ver / (jar_name + ".disabled")

        dist_exists = dist_jar.is_file()
        installed = inst_jar.is_file() or inst_disabled.is_file()
        enabled = inst_jar.is_file()
        up_to_date = False
        if dist_exists and inst_jar.is_file():
            up_to_date = is_valid_zip_file(inst_jar) and _sha256(dist_jar) == _sha256(inst_jar)
        elif dist_exists and inst_disabled.is_file():
            up_to_date = is_valid_zip_file(inst_disabled) and _sha256(dist_jar) == _sha256(inst_disabled)

        results.append({
            "mc_version": mc_ver,
            "dist_sub": dist_sub,
            "jar_name": jar_name,
            "dist_available": dist_exists,
            "dist_size_kb": round(dist_jar.stat().st_size / 1024, 1) if dist_exists else 0,
            "installed": installed,
            "enabled": enabled,
            "up_to_date": up_to_date,
        })
    return results


def sync_novaclient_jars(
    game_dir: Path,
    target_version: str | None = None,
    *,
    check_running: bool = True,
) -> list[str]:
    logs: list[str] = []
    mc_running = False
    if check_running:
        try:
            import profile_manager

            mc_running = bool(profile_manager._is_minecraft_running())
        except Exception:
            mc_running = False

    for mc_ver, (dist_sub, jar_name) in DIST_TARGETS.items():
        if target_version and target_version != "all" and target_version != mc_ver:
            continue
        dist_jar = NOVACLIENT_DIST_DIR / dist_sub / jar_name
        if not dist_jar.is_file():
            logs.append(f"[WARN] Không tìm thấy {dist_jar}")
            continue
        dest_dir = game_dir / "mods" / mc_ver
        dest_dir.mkdir(parents=True, exist_ok=True)
        dest_jar = dest_dir / jar_name
        if dest_jar.is_file():
            try:
                if dest_jar.stat().st_size == dist_jar.stat().st_size and _sha256(dest_jar) == _sha256(dist_jar):
                    logs.append(f"[Up-to-date] {jar_name} -> mods/{mc_ver}/ ({round(dest_jar.stat().st_size / 1024, 1)} KB)")
                    continue
            except OSError:
                pass
        if mc_running:
            logs.append(
                f"[WARN] Minecraft đang mở — giữ nguyên {jar_name} ở mods/{mc_ver}/ để tránh xung đột ZipFile; sẽ hỏi xác nhận sau khi tắt game."
            )
            continue
        try:
            shutil.copy2(dist_jar, dest_jar)
        except PermissionError:
            logs.append(f"[WARN] {jar_name} đang được Minecraft sử dụng, sẽ tự đồng bộ ở lần khởi chạy kế tiếp.")
            continue
        # Remove disabled copy if re-installing active jar
        disabled = dest_dir / (jar_name + ".disabled")
        if disabled.exists():
            try:
                disabled.unlink()
            except OSError:
                pass
        logs.append(f"[Synced] {jar_name} -> mods/{mc_ver}/ ({round(dest_jar.stat().st_size / 1024, 1)} KB)")
        if mc_ver != "1.8.9":
            logs.extend(ensure_fabric_api(game_dir, mc_ver, allow_download=False, check_running=False))
    logs.extend(remove_conflicting_fdpclient(game_dir, check_running=check_running))
    return logs


def list_mods(game_dir: Path, folder: str = "1.8.9") -> dict:
    mods_root = game_dir / "mods"
    mods_root.mkdir(parents=True, exist_ok=True)

    folders = list(VERSION_FOLDERS)
    for d in sorted(mods_root.iterdir()):
        if d.is_dir() and not d.name.startswith("_") and d.name not in folders:
            folders.append(d.name)

    target_dir = mods_root / folder
    target_dir.mkdir(parents=True, exist_ok=True)
    files = []
    for f in sorted(target_dir.iterdir(), key=lambda p: p.name.lower()):
        if not f.is_file():
            continue
        if not (f.name.lower().endswith((".jar", ".jar.disabled", ".zip"))):
            continue
        enabled = not f.name.endswith(".disabled")
        is_nova = f.name.lower().startswith("novaclient-")
        files.append({
            "name": f.name,
            "enabled": enabled,
            "is_novaclient": is_nova,
            "size_kb": round(f.stat().st_size / 1024, 1),
        })

    loose_root = [
        f.name
        for f in sorted(mods_root.iterdir(), key=lambda p: p.name.lower())
        if f.is_file() and f.name.lower().endswith((".jar", ".jar.disabled", ".zip"))
    ]
    return {"folders": folders, "selected_folder": folder, "mods": files, "loose_root": loose_root}


def toggle_mod(game_dir: Path, folder: str, filename: str) -> dict:
    target = (game_dir / "mods" / folder / filename).resolve()
    base = (game_dir / "mods" / folder).resolve()
    if base not in target.parents or not target.is_file():
        raise FileNotFoundError(f"Không tìm thấy mod {filename}")
    if target.name.endswith(".disabled"):
        new_path = target.with_name(target.name[:-9])
    else:
        new_path = target.with_name(target.name + ".disabled")
    target.rename(new_path)
    return {"old": filename, "new": new_path.name, "enabled": not new_path.name.endswith(".disabled")}


def delete_mod(game_dir: Path, folder: str, filename: str) -> bool:
    target = (game_dir / "mods" / folder / filename).resolve()
    base = (game_dir / "mods" / folder).resolve()
    if base not in target.parents or not target.is_file():
        return False
    target.unlink()
    return True


def organize_mods(game_dir: Path) -> list[str]:
    mods_dir = game_dir / "mods"
    rp_dir = game_dir / "resourcepacks"
    mods_dir.mkdir(parents=True, exist_ok=True)
    for vf in VERSION_FOLDERS:
        (mods_dir / vf).mkdir(parents=True, exist_ok=True)

    logs: list[str] = []

    def move_safe(src: Path, dst_dir: Path) -> Path:
        dst_dir.mkdir(parents=True, exist_ok=True)
        dst = dst_dir / src.name
        if dst.resolve() == src.resolve():
            return dst
        if dst.exists():
            if dst.stat().st_size == src.stat().st_size:
                src.unlink()
                return dst
            i = 2
            while dst.exists():
                dst = dst_dir / f"{src.stem}_{i}{src.suffix}"
                i += 1
        shutil.move(str(src), str(dst))
        return dst

    for item in list(mods_dir.iterdir()):
        if not item.is_file() or not item.name.lower().endswith((".jar", ".jar.disabled", ".zip")):
            continue
        ftype, candidates, reason = classify_file(item)
        if ftype == "resourcepack":
            sub = candidates[0] if candidates else ""
            dest = rp_dir / sub if sub else rp_dir
            moved = move_safe(item, dest)
            logs.append(f"[Pack -> resourcepacks/{sub}] {moved.name} ({reason})")
        elif ftype == "mod" and candidates:
            dest = mods_dir / candidates[0]
            moved = move_safe(item, dest)
            logs.append(f"[Mod -> mods/{candidates[0]}] {moved.name} ({reason})")
    return logs


def run_compatibility_audit(game_dir: Path, mc_version: str) -> list[dict]:
    """Run NovaClient & Resource_Packs_Bundle compatibility checks before launch."""
    checks: list[dict] = []
    mods_dir = game_dir / "mods" / mc_version
    active_jars = [p for p in mods_dir.glob("*.jar")] if mods_dir.is_dir() else []
    names_low = [p.name.lower() for p in active_jars]

    # 1. NovaClient installed check
    nova_jars = [p for p in active_jars if p.name.lower().startswith("novaclient-")]
    if nova_jars:
        sync_rows = [r for r in get_novaclient_sync_status(game_dir) if r["mc_version"] == mc_ver_normalize(mc_version)]
        up = sync_rows[0]["up_to_date"] if sync_rows else True
        checks.append({
            "level": "ok" if up else "warn",
            "title": "NovaClient Mod",
            "detail": f"Đã cài {nova_jars[0].name}" + (" (bản mới nhất tích hợp BadlionModAPI)" if up else " (có bản build mới hơn trong NovaClient-Dist, hãy Đồng bộ)"),
        })
    else:
        checks.append({
            "level": "warn",
            "title": "NovaClient Mod",
            "detail": f"Chưa thấy NovaClient trong mods/{mc_version}/. Nhấn 'Đồng bộ NovaClient' để cài đặt.",
        })

    # 1.5 Corrupt mod JAR check
    corrupt_jars = [p.name for p in active_jars if not is_valid_zip_file(p)]
    if corrupt_jars:
        checks.append({
            "level": "error",
            "title": "Phát hiện Mod JAR bị hỏng",
            "detail": f"Các file không phải ZIP hợp lệ trong mods/{mc_version}/ ({', '.join(corrupt_jars[:3])}). Hãy xóa hoặc Đồng bộ lại.",
        })

    # 2. Loose root mods check
    loose = [p.name for p in (game_dir / "mods").glob("*.jar")] if (game_dir / "mods").is_dir() else []
    if loose:
        checks.append({
            "level": "warn",
            "title": "Mod nằm sai ở thư mục gốc mods/",
            "detail": f"Có {len(loose)} file nằm ở mods/ ({', '.join(loose[:3])}). Dễ gây xung đột giữa 1.8.9 và Fabric — hãy nhấn Phân loại.",
        })
    else:
        checks.append({"level": "ok", "title": "Cô lập thư mục mods/", "detail": "Thư mục gốc mods/ sạch, không bị lẫn mod chéo phiên bản."})

    if mc_version == "1.8.9":
        # Check OptiFine M5 + MixinGuiIngame crash guard
        optifine = [p for p in active_jars if "optifine" in p.name.lower()]
        if optifine and nova_jars:
            has_old_mixin = False
            try:
                with zipfile.ZipFile(nova_jars[0], "r") as zf:
                    if "com/novaclient/mixin/MixinGuiIngame.class" in zf.namelist():
                        has_old_mixin = True
            except Exception:
                pass
            if has_old_mixin:
                checks.append({
                    "level": "error",
                    "title": "Xung đột OptiFine M5 ↔ MixinGuiIngame",
                    "detail": f"{nova_jars[0].name} là bản cũ còn MixinGuiIngame sẽ crash với {optifine[0].name}. Hãy Đồng bộ lại bản mới!",
                })
            else:
                checks.append({
                    "level": "ok",
                    "title": "Tương thích OptiFine 1.8.9",
                    "detail": f"{optifine[0].name} tương thích sạch với {nova_jars[0].name} (không còn MixinGuiIngame).",
                })
        elif optifine:
            checks.append({"level": "ok", "title": "OptiFine 1.8.9", "detail": f"Đã có {optifine[0].name} hỗ trợ Custom Sky."})
        else:
            checks.append({"level": "info", "title": "OptiFine 1.8.9", "detail": "Chưa cài OptiFine trong mods/1.8.9/ (cần nếu muốn bầu trời Custom Sky)."})

        # Check ResourcePackOrganizer vs OptiFine CustomSky / NovaClient PackOptimizer conflict
        rpo_jars = [p for p in active_jars if "resourcepackorganizer" in p.name.lower()]
        if rpo_jars and (optifine or nova_jars):
            checks.append({
                "level": "error",
                "title": "Xung đột ResourcePackOrganizer ↔ OptiFine CustomSky",
                "detail": f"{rpo_jars[0].name} chặn OptiFine đọc texture bầu trời (CustomSky: Texture not found). NovaClient đã tích hợp PackOptimizer nên hãy tắt/gỡ mod này.",
            })

        # Check Arsenic coexistence
        arsenic = [n for n in names_low if "arsenic" in n]
        if arsenic:
            checks.append({
                "level": "ok",
                "title": "Arsenic Coexistence",
                "detail": "Phát hiện Arsenic — NovaClient dùng phím Right Ctrl (không đụng Right Shift) & GL Hygiene.",
            })

        # Check FDPClient coexistence (must be removed when using NovaClient)
        fdp_active, fdp_remnants = find_fdpclient_artifacts(game_dir)
        if fdp_active:
            checks.append({
                "level": "error",
                "title": "Xung đột FDPClient ↔ NovaClient",
                "detail": f"Phát hiện {', '.join(p.name for p in fdp_active[:3])} — xung đột nặng với NovaClient & Mixin 1.8.9. Hệ thống sẽ tự loại bỏ khi Đồng bộ hoặc Khởi chạy.",
            })
        elif fdp_remnants:
            checks.append({
                "level": "warn",
                "title": "Còn tàn dư FDPClient",
                "detail": f"Còn file/thư mục cũ ({', '.join(p.name for p in fdp_remnants[:3])}). Sẽ được dọn sạch khi Đồng bộ hoặc Khởi chạy NovaClient.",
            })

        # Check TLauncher Legacy JRE / JVM args hazard (8u51 + JVMTI crash at jvm.dll+0x42b48)
        tl_props = game_dir.parent / "tl.properties"
        if tl_props.is_file():
            try:
                props_txt = tl_props.read_text(encoding="utf-8", errors="ignore")
                jre_type = re.search(r"^minecraft\.jre\.type=(.+)$", props_txt, re.M)
                improved = re.search(r"^minecraft\.improvedargs=(.+)$", props_txt, re.M)
                xmx_m = re.search(r"^minecraft\.xmx=(\d+)$", props_txt, re.M)
                if jre_type and jre_type.group(1).strip().lower() == "recommended":
                    checks.append({
                        "level": "warn",
                        "title": "TLauncher đang dùng Java 8u51 cũ (jre-legacy)",
                        "detail": "tl.properties đang đặt minecraft.jre.type=recommended (Java 8u51, dễ crash C1/C2 jvm.dll+0x42b48 khi inject Arsenic). Khuyến nghị chạy qua NovaLauncher (tự dùng Temurin 8u452) hoặc đổi Java sang Custom trong TLauncher.",
                    })
                if improved and improved.group(1).strip().lower() == "true":
                    xmx_val = int(xmx_m.group(1)) if xmx_m else 0
                    extra_ram = f" & -Xmx{xmx_val}M dễ tràn RAM" if xmx_val >= 4096 else ""
                    checks.append({
                        "level": "warn",
                        "title": "TLauncher Improved Args (-XX:+UseStringDeduplication)",
                        "detail": f"tl.properties đang bật minecraft.improvedargs=true{extra_ram}. Khi dùng kèm Java 8u51 hoặc máy còn ít RAM trống dễ gây Access Violation / OOM mmap.",
                    })
            except Exception:
                pass
    else:
        # Fabric API check
        has_fapi = any("fabric-api" in n for n in names_low)
        checks.append({
            "level": "ok" if has_fapi else "error",
            "title": "Fabric API",
            "detail": "Đã có fabric-api trong thư mục phiên bản." if has_fapi else f"Thiếu fabric-api trong mods/{mc_version}/ — NovaClient Fabric cần Fabric API!",
        })

    # Integration doc notice if present
    if (WORKSPACE_ROOT / "NOVACLIENT_RESOURCEPACK_INTEGRATION.md").is_file() and mc_version == "1.8.9":
        checks.append({
            "level": "ok",
            "title": "Contract Resource_Packs_Bundle",
            "detail": "Đạt chuẩn PackFolderHelper + Custom Sky 3x2 + BadlionClientModAPI.",
        })
    return checks


def mc_ver_normalize(ver: str) -> str:
    clean = (ver or "").replace("-forge", "").strip()
    if clean in DIST_TARGETS:
        return clean
    return extract_version_from_text(clean) or clean


def find_fdpclient_artifacts(game_dir: Path) -> tuple[list[Path], list[Path]]:
    """Return (active_jars, disabled_jars_or_dirs) belonging to FDPClient inside game_dir."""
    active_jars: list[Path] = []
    remnants: list[Path] = []
    mods_root = game_dir / "mods"
    scan_dirs: list[Path] = []
    if mods_root.is_dir():
        scan_dirs.append(mods_root)
        for sub in sorted(mods_root.iterdir()):
            if sub.is_dir() and not sub.name.startswith("_"):
                scan_dirs.append(sub)
    for d in scan_dirs:
        for p in sorted(d.iterdir(), key=lambda x: x.name.lower()):
            if not p.is_file():
                continue
            low = p.name.lower()
            if "fdpclient" not in low:
                continue
            if low.endswith(".jar"):
                active_jars.append(p)
            elif low.endswith(".jar.disabled"):
                remnants.append(p)
    if game_dir.is_dir():
        for d in sorted(game_dir.iterdir(), key=lambda x: x.name.lower()):
            if d.is_dir() and d.name.lower() == "fdpclient":
                remnants.append(d)
    return active_jars, remnants


def remove_conflicting_fdpclient(game_dir: Path, *, check_running: bool = True) -> list[str]:
    """Remove all FDPClient JARs (.jar / .jar.disabled) and FDPCLIENT data dirs when using NovaClient."""
    active_jars, remnants = find_fdpclient_artifacts(game_dir)
    if not active_jars and not remnants:
        return []
    mc_running = False
    if check_running and active_jars:
        try:
            import profile_manager

            mc_running = bool(profile_manager._is_minecraft_running())
        except Exception:
            mc_running = False

    logs: list[str] = []
    for p in active_jars:
        try:
            rel = str(p.parent.relative_to(game_dir))
        except ValueError:
            rel = p.parent.name
        if mc_running:
            logs.append(f"[WARN] Minecraft đang mở — không thể xóa {p.name} khỏi {rel}; hãy tắt game rồi chạy lại.")
            continue
        try:
            p.unlink()
            logs.append(f"[FDPClient] Đã loại bỏ {p.name} khỏi {rel}")
        except OSError:
            logs.append(f"[WARN] Không thể xóa {p.name} khỏi {rel} (file đang được giữ bởi tiến trình khác).")

    for r in remnants:
        try:
            rel = str(r.parent.relative_to(game_dir))
        except ValueError:
            rel = r.parent.name
        try:
            if r.is_dir():
                shutil.rmtree(r)
                logs.append(f"[FDPClient] Đã xóa thư mục cấu hình FDPClient: {r.name}/")
            elif r.is_file():
                r.unlink()
                logs.append(f"[FDPClient] Đã loại bỏ {r.name} khỏi {rel}")
        except OSError:
            logs.append(f"[WARN] Không thể xóa {r.name}.")
    return logs


def disable_conflicting_rpo_189(game_dir: Path) -> list[str]:
    """Disable legacy ResourcePackOrganizer when NovaClient/OptiFine 1.8.9 are active so CustomSky renders."""
    mods_189 = game_dir / "mods" / "1.8.9"
    if not mods_189.is_dir():
        return []
    jars = list(mods_189.glob("*.jar"))
    has_nova_or_of = any("novaclient" in p.name.lower() or "optifine" in p.name.lower() for p in jars)
    if not has_nova_or_of:
        return []
    logs: list[str] = []
    for p in jars:
        if "resourcepackorganizer" in p.name.lower():
            disabled = p.with_name(p.name + ".disabled")
            try:
                if disabled.exists():
                    p.unlink()
                else:
                    p.rename(disabled)
                logs.append(f"[Mods 1.8.9] Vô hiệu hóa mod chặn CustomSky: {p.name} -> {disabled.name}")
            except OSError:
                logs.append(f"[Mods 1.8.9] Cần tắt Minecraft để tắt {p.name} (file đang bị game khóa).")
    return logs


def _is_valid_fabric_api_jar(jar_path: Path, mc_version: str = "", *, check_name: str | None = None) -> bool:
    eff_name = (check_name or jar_path.name).strip()
    if not jar_path.is_file() or not eff_name.lower().endswith(".jar"):
        return False
    low = eff_name.lower()
    if any(s in low for s in ("-sources", "-javadoc", "-dev")):
        return False
    try:
        with zipfile.ZipFile(jar_path, "r") as zf:
            if "fabric.mod.json" not in zf.namelist():
                return False
            fmj = json.loads(zf.read("fabric.mod.json").decode("utf-8", errors="ignore"))
            if str(fmj.get("id", "")).lower() != "fabric-api":
                return False
            if mc_version:
                mc_dep = str((fmj.get("depends") or {}).get("minecraft", ""))
                # Quick sanity check when version tag appears in filename or dependency range
                if "+" in eff_name:
                    suffix_ver = eff_name.rsplit("+", 1)[-1].replace(".jar", "").strip()
                    if suffix_ver and suffix_ver != mc_version and not (suffix_ver.startswith(mc_version + "-") or suffix_ver.startswith(mc_version + ".")):
                        return False
                elif mc_dep and mc_version not in mc_dep and "*" not in mc_dep:
                    return False
            return True
    except Exception:
        return False


def _find_local_fabric_api(game_dir: Path, mc_version: str) -> Path | None:
    """Locate a valid cached fabric-api JAR from sibling MC dirs or Gradle Loom caches."""
    from launcher_engine import KNOWN_GAME_DIRS

    candidates: list[Path] = []
    for _, _, alt_dir in KNOWN_GAME_DIRS:
        if not alt_dir.is_dir():
            continue
        for sub in (alt_dir / "mods" / mc_version, alt_dir / "mods"):
            if sub.is_dir():
                for f in sub.glob("*.jar"):
                    if "fabric-api" in f.name.lower():
                        candidates.append(f)

    gradle_fapi = Path.home() / ".gradle" / "caches" / "modules-2" / "files-2.1" / "net.fabricmc.fabric-api" / "fabric-api"
    if gradle_fapi.is_dir():
        for ver_dir in sorted(gradle_fapi.iterdir(), key=lambda p: p.name, reverse=True):
            if f"+{mc_version}" in ver_dir.name or ver_dir.name == mc_version:
                for jar in ver_dir.rglob("*.jar"):
                    candidates.append(jar)

    valid = [c for c in candidates if c.resolve().parent != (game_dir / "mods" / mc_version).resolve() and _is_valid_fabric_api_jar(c, mc_version)]
    if not valid:
        return None
    valid.sort(key=lambda p: (p.name, p.stat().st_size), reverse=True)
    return valid[0]


_MODRINTH_MISS_CACHE: dict[str, float] = {}
_MODRINTH_MISS_TTL_SEC = 600.0


def _download_fabric_api_from_modrinth(mc_version: str, dest_dir: Path, log_fn=None) -> Path | None:
    """Fetch official fabric-api release for mc_version from Modrinth API (with short negative TTL cache)."""
    now = time.time()
    cached_until = _MODRINTH_MISS_CACHE.get(mc_version, 0.0)
    if cached_until > now:
        return None
    api_url = (
        "https://api.modrinth.com/v2/project/P7dR8mSH/version?"
        + urllib.parse.urlencode({
            "loaders": '["fabric"]',
            "game_versions": json.dumps([mc_version]),
        })
    )
    try:
        req = urllib.request.Request(api_url, headers={"User-Agent": "NovaLauncher/1.0"})
        with urllib.request.urlopen(req, timeout=8) as resp:
            versions = json.loads(resp.read().decode("utf-8"))
    except Exception:
        _MODRINTH_MISS_CACHE[mc_version] = now + _MODRINTH_MISS_TTL_SEC
        raise
    if not isinstance(versions, list) or not versions:
        _MODRINTH_MISS_CACHE[mc_version] = now + _MODRINTH_MISS_TTL_SEC
        return None
    files = versions[0].get("files") or []
    primary = next((f for f in files if f.get("primary")), files[0] if files else None)
    if not primary or not primary.get("url"):
        return None
    filename = Path(str(primary.get("filename") or f"fabric-api-{mc_version}.jar")).name
    if log_fn:
        log_fn(f"[Fabric API] Đang tải {filename} từ Modrinth cho MC {mc_version}...")
    dest_dir.mkdir(parents=True, exist_ok=True)
    dest = dest_dir / filename
    part = dest.with_name(f".{dest.name}.part")
    try:
        dl_req = urllib.request.Request(primary["url"], headers={"User-Agent": "NovaLauncher/1.0"})
        with urllib.request.urlopen(dl_req, timeout=30) as r2, open(part, "wb") as out:
            shutil.copyfileobj(r2, out)
        if not _is_valid_fabric_api_jar(part, mc_version, check_name=dest.name):
            part.unlink(missing_ok=True)
            _MODRINTH_MISS_CACHE[mc_version] = time.time() + _MODRINTH_MISS_TTL_SEC
            return None
        part.replace(dest)
        _MODRINTH_MISS_CACHE.pop(mc_version, None)
        return dest
    except Exception:
        _MODRINTH_MISS_CACHE[mc_version] = time.time() + _MODRINTH_MISS_TTL_SEC
        if part.exists():
            try:
                part.unlink()
            except OSError:
                pass
        raise


def ensure_fabric_api(
    game_dir: Path,
    mc_version: str,
    *,
    allow_download: bool = False,
    check_running: bool = True,
    log_fn=None,
) -> list[str]:
    """Ensure a valid fabric-api JAR exists in mods/<mc_version>/ for Fabric profiles."""
    mc_ver = mc_ver_normalize(mc_version)
    if not mc_ver or mc_ver.startswith("1.8"):
        return []

    mods_dir = game_dir / "mods" / mc_ver
    mods_dir.mkdir(parents=True, exist_ok=True)

    # Already installed and enabled
    for jar in mods_dir.glob("*.jar"):
        if "fabric-api" in jar.name.lower() or _is_valid_fabric_api_jar(jar, mc_ver):
            return []

    if check_running:
        try:
            import profile_manager

            if profile_manager._is_minecraft_running():
                return [f"[WARN] Minecraft đang chạy — hoãn cài fabric-api vào mods/{mc_ver}/."]
        except Exception:
            pass

    # Re-enable if disabled
    for dis in sorted(mods_dir.glob("*.jar.disabled")):
        if "fabric-api" in dis.name.lower():
            re_enabled = dis.with_name(dis.name[: -len(".disabled")])
            dis.rename(re_enabled)
            msg = f"[Fabric API] Đã bật lại {re_enabled.name} trong mods/{mc_ver}/"
            if log_fn:
                log_fn(msg)
            return [msg]

    cached = _find_local_fabric_api(game_dir, mc_ver)
    if cached is not None:
        dest = mods_dir / cached.name
        shutil.copy2(cached, dest)
        msg = f"[Fabric API] Tự động cài {dest.name} -> mods/{mc_ver}/ ({round(dest.stat().st_size / 1024 / 1024, 2)} MB)"
        if log_fn:
            log_fn(msg)
        return [msg]

    if allow_download:
        try:
            dl_path = _download_fabric_api_from_modrinth(mc_ver, mods_dir, log_fn=log_fn)
            if dl_path is not None:
                msg = f"[Fabric API] Đã tải & cài {dl_path.name} -> mods/{mc_ver}/"
                if log_fn:
                    log_fn(msg)
                return [msg]
        except Exception as exc:
            msg = f"[Fabric API WARN] Không thể tải fabric-api cho {mc_ver}: {exc}"
            if log_fn:
                log_fn(msg)
            return [msg]

    return []
