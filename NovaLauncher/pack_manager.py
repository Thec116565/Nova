"""Resource Pack inventory, session persistence, & Resource_Packs_Bundle installer for NovaLauncher."""

from __future__ import annotations

import io
import json
from pathlib import Path
import re
import shutil
import time
import zipfile

from launcher_engine import WORKSPACE_ROOT, atomic_write_text
import profile_manager

_MODERN_BUILTIN_PACKS = {"vanilla", "fabric", "mod_resources", "high_contrast", "programmer_art"}
_DEFAULT_189_KEYBINDS: dict[str, str] = {
    "key_key.attack": "-100",
    "key_key.use": "-99",
    "key_key.forward": "17",
    "key_key.left": "30",
    "key_key.back": "31",
    "key_key.right": "32",
    "key_key.jump": "57",
    "key_key.sneak": "42",
    "key_key.sprint": "29",
    "key_key.drop": "16",
    "key_key.inventory": "18",
    "key_key.chat": "20",
    "key_key.playerlist": "15",
    "key_key.pickItem": "-98",
    "key_key.command": "53",
    "key_key.screenshot": "60",
    "key_key.togglePerspective": "63",
    "key_key.smoothCamera": "0",
    "key_key.fullscreen": "87",
    "key_key.spectatorOutlines": "0",
    "key_key.streamStartStop": "64",
    "key_key.streamPauseUnpause": "65",
    "key_key.streamCommercial": "0",
    "key_key.streamToggleMic": "0",
    "key_key.hotbar.1": "2",
    "key_key.hotbar.2": "3",
    "key_key.hotbar.3": "4",
    "key_key.hotbar.4": "5",
    "key_key.hotbar.5": "6",
    "key_key.hotbar.6": "7",
    "key_key.hotbar.7": "8",
    "key_key.hotbar.8": "9",
    "key_key.hotbar.9": "10",
}


def _inspect_pack_zip(zip_path: Path) -> dict:
    info = {
        "name": zip_path.name,
        "size_mb": round(zip_path.stat().st_size / (1024 * 1024), 2),
        "pack_format": None,
        "description": "",
        "has_custom_sky": False,
        "valid_json": False,
    }
    try:
        with zipfile.ZipFile(zip_path, "r") as zf:
            names = zf.namelist()
            if "pack.mcmeta" in names:
                meta = json.loads(zf.read("pack.mcmeta").decode("utf-8", "ignore"))
                info["valid_json"] = True
                pack = meta.get("pack", {})
                info["pack_format"] = pack.get("pack_format")
                desc = pack.get("description", "")
                if isinstance(desc, dict):
                    desc = desc.get("text", "")
                info["description"] = str(desc)
            info["has_custom_sky"] = any("mcpatcher/sky/world0" in n.lower() or "optifine/sky/world0" in n.lower() for n in names)
    except Exception:
        pass
    return info


def list_packs(game_dir: Path) -> dict:
    rp_root = game_dir / "resourcepacks"
    rp_root.mkdir(parents=True, exist_ok=True)

    installed: list[dict] = []
    for p in sorted(rp_root.rglob("*.zip")):
        rel_folder = p.parent.relative_to(rp_root)
        folder_label = "" if str(rel_folder) == "." else str(rel_folder).replace("\\", "/")
        meta = _inspect_pack_zip(p)
        meta["folder"] = folder_label
        installed.append(meta)

    # Scan Resource_Packs_Bundle root + out/ + out_universal/ for bundled packs
    bundled: list[dict] = []
    seen_names: set[str] = set()
    installed_names = {x["name"].lower() for x in installed}
    for cand_dir in (WORKSPACE_ROOT, WORKSPACE_ROOT / "out", WORKSPACE_ROOT / "out_universal"):
        if not cand_dir.is_dir():
            continue
        for zp in sorted(cand_dir.glob("*.zip")):
            if zp.name.lower() == "minecraft-master-expert-skill.zip" or zp.name.lower() in seen_names:
                continue
            seen_names.add(zp.name.lower())
            meta = _inspect_pack_zip(zp)
            if meta["pack_format"] is None:
                continue
            meta["source_rel"] = str(zp.relative_to(WORKSPACE_ROOT)).replace("\\", "/")
            meta["installed"] = zp.name.lower() in installed_names
            bundled.append(meta)

    return {"resourcepacks_dir": str(rp_root), "installed": installed, "bundled": bundled}


def install_bundled_pack(game_dir: Path, source_rel: str, subfolder: str = "1.8.9") -> dict:
    src = (WORKSPACE_ROOT / source_rel).resolve()
    if WORKSPACE_ROOT.resolve() not in src.parents or not src.is_file():
        raise FileNotFoundError(f"Không tìm thấy pack nguồn: {source_rel}")
    rp_dir = game_dir / "resourcepacks"
    dest_dir = rp_dir / subfolder.strip("/\\") if subfolder.strip() else rp_dir
    dest_dir.mkdir(parents=True, exist_ok=True)
    dest = dest_dir / src.name
    shutil.copy2(src, dest)
    return {"installed_to": str(dest), "name": src.name}


def _active_packs_snapshot_path(game_dir: Path) -> Path:
    return game_dir / "config" / "novaclient" / "active_packs.json"


def _read_options_resource_packs(game_dir: Path) -> tuple[str | None, list[str]]:
    opt_file = game_dir / "options.txt"
    if not opt_file.is_file():
        return None, []
    try:
        for ln in opt_file.read_text(encoding="latin-1").splitlines():
            if ln.startswith("resourcePacks:"):
                raw = ln.split(":", 1)[1].strip()
                try:
                    parsed = json.loads(raw)
                    if isinstance(parsed, list):
                        return raw, [str(x) for x in parsed if str(x).strip()]
                except Exception:
                    return raw, []
    except OSError:
        pass
    return None, []


def _load_pack_snapshot(game_dir: Path) -> dict:
    snap_file = _active_packs_snapshot_path(game_dir)
    if not snap_file.is_file():
        return {"by_version": {}}
    try:
        data = json.loads(snap_file.read_text(encoding="utf-8"))
        if isinstance(data, dict):
            if not isinstance(data.get("by_version"), dict):
                data["by_version"] = {}
            return data
    except Exception:
        pass
    return {"by_version": {}}


def _mc_family(mc_version: str | None) -> str:
    ver = (mc_version or "").strip()
    return "1.8.9" if not ver or ver == "1.8.9" else "modern"


def _read_options_gamma(game_dir: Path) -> str | None:
    opt_file = game_dir / "options.txt"
    if not opt_file.is_file():
        return None
    try:
        for ln in opt_file.read_text(encoding="latin-1").splitlines():
            if ln.startswith("gamma:"):
                return ln.split(":", 1)[1].strip()
    except OSError:
        pass
    return None


def _read_options_extra_state(game_dir: Path) -> tuple[str | None, dict[str, str]]:
    """Read renderDistance and key_key.* entries from options.txt."""
    opt_file = game_dir / "options.txt"
    if not opt_file.is_file():
        return None, {}
    render_dist: str | None = None
    keybinds: dict[str, str] = {}
    try:
        for ln in opt_file.read_text(encoding="latin-1").splitlines():
            if ":" not in ln:
                continue
            k, v = ln.split(":", 1)
            k = k.strip()
            v = v.strip()
            if k == "renderDistance":
                render_dist = v
            elif k.startswith("key_key."):
                keybinds[k] = v
    except OSError:
        pass
    return render_dist, keybinds


def _is_lwjgl2_int_key(val: str) -> bool:
    try:
        int(val.strip())
        return True
    except (ValueError, AttributeError):
        return False


def _parse_float_safe(val: str | None) -> float | None:
    if not val:
        return None
    try:
        return float(val.strip())
    except ValueError:
        return None


def _save_pack_snapshot(game_dir: Path, data: dict) -> None:
    snap_file = _active_packs_snapshot_path(game_dir)
    atomic_write_text(snap_file, json.dumps(data, indent=2, ensure_ascii=False))


def _pack_exists_on_disk(rp_root: Path, entry_name: str, disk_names: set[str]) -> bool:
    if entry_name in _MODERN_BUILTIN_PACKS:
        return True
    clean = entry_name[5:] if entry_name.startswith("file/") else entry_name
    return clean in disk_names or clean.lower() in {n.lower() for n in disk_names}


def _collect_disk_pack_names(rp_root: Path) -> set[str]:
    disk_names: set[str] = set()
    if rp_root.is_dir():
        for item in rp_root.rglob("*"):
            if item.is_file() and item.suffix.lower() in (".zip", ".mcpack"):
                disk_names.add(item.name)
            elif item.is_dir() and (item / "pack.mcmeta").is_file():
                disk_names.add(item.name)
    return disk_names


def get_preserved_resource_packs(game_dir: Path, mc_version: str = "1.8.9") -> list[str]:
    """Return currently active resourcePacks in options.txt or preserved snapshot for mc_version."""
    _, cur_packs = _read_options_resource_packs(game_dir)
    if cur_packs and not (_mc_family(mc_version) == "1.8.9" and all(p in _MODERN_BUILTIN_PACKS for p in cur_packs)):
        return cur_packs
    snap = _load_pack_snapshot(game_dir)
    by_ver = snap.get("by_version", {})
    rec = by_ver.get(mc_version) or by_ver.get("default") or {}
    if isinstance(rec, dict) and not rec.get("explicit_empty") and isinstance(rec.get("packs"), list):
        return [str(x) for x in rec["packs"] if str(x).strip()]
    return []


def preserve_or_restore_resource_packs(
    game_dir: Path,
    *,
    mc_version: str = "1.8.9",
    force_restore: bool = False,
    check_running: bool = True,
) -> dict:
    """Snapshot active Resource Packs & gamma per version family; isolate 1.8.9 <-> 1.21+ options cleanly."""
    mc_running = bool(check_running and profile_manager._is_minecraft_running())
    target_ver = (mc_version or "1.8.9").strip() or "1.8.9"
    target_fam = _mc_family(target_ver)
    raw, cur_packs = _read_options_resource_packs(game_dir)
    cur_gamma = _read_options_gamma(game_dir)
    cur_rdist, cur_keys = _read_options_extra_state(game_dir)

    snap = _load_pack_snapshot(game_dir)
    by_ver = snap.setdefault("by_version", {})
    gamma_by_fam = snap.setdefault("gamma_by_family", {})
    keys_by_fam = snap.setdefault("keys_by_family", {})
    rdist_by_fam = snap.setdefault("render_dist_by_family", {})
    prev_ver = str(snap.get("last_mc_version") or "").strip()
    prev_fam = _mc_family(prev_ver) if prev_ver else target_fam

    has_modern_markers = any(p in _MODERN_BUILTIN_PACKS for p in cur_packs)
    has_lwjgl3_keys = any(not _is_lwjgl2_int_key(v) for v in cur_keys.values())
    has_lwjgl2_keys = bool(cur_keys) and all(_is_lwjgl2_int_key(v) for v in cur_keys.values())
    now_ts = int(time.time())
    kv_updates: dict[str, str] = {}

    def _make_rec(raw_str: str | None, packs_list: list[str]) -> dict:
        return {
            "raw": raw_str,
            "packs": list(packs_list),
            "explicit_empty": False,
            "updated_at": now_ts,
        }

    # Save live keybinds & renderDistance into matching family snapshot before switching
    if has_lwjgl2_keys:
        keys_by_fam["1.8.9"] = dict(cur_keys)
    elif has_lwjgl3_keys:
        modern_only = {k: v for k, v in cur_keys.items() if not _is_lwjgl2_int_key(v)}
        if modern_only:
            keys_by_fam.setdefault("modern", {}).update(modern_only)

    # Save previous family's live options.txt state before crossing 1.8.9 <-> modern boundary
    if prev_ver and prev_fam != target_fam:
        if prev_fam == "1.8.9":
            if cur_packs and not has_modern_markers:
                rec = _make_rec(raw, cur_packs)
                by_ver["1.8.9"] = rec
                by_ver["default"] = rec
            if cur_gamma is not None:
                gamma_by_fam["1.8.9"] = cur_gamma
            if cur_rdist and cur_rdist.isdigit():
                rdist_by_fam["1.8.9"] = cur_rdist
        else:
            if cur_packs:
                rec = _make_rec(raw, cur_packs)
                by_ver[prev_ver] = rec
                by_ver["modern"] = rec
            if cur_gamma is not None:
                g_num = _parse_float_safe(cur_gamma)
                if g_num is not None and g_num <= 1.0:
                    gamma_by_fam["modern"] = cur_gamma
            if cur_rdist and cur_rdist.isdigit():
                rdist_by_fam["modern"] = cur_rdist

    action = "none"
    res_packs = list(cur_packs)
    restored = False

    if target_fam == "modern":
        # Vanilla 1.21+ / 26.x requires gamma in [0.0, 1.0]; stash 1.8.9 fullbright (e.g. 1000.0) first
        g_num = _parse_float_safe(cur_gamma)
        if g_num is not None and g_num > 1.0:
            gamma_by_fam.setdefault("1.8.9", cur_gamma)
            kv_updates["gamma"] = str(gamma_by_fam.get("modern", "1.0"))
        elif cur_gamma is not None and g_num is not None:
            gamma_by_fam["modern"] = cur_gamma

        saved_mod_rec = by_ver.get(target_ver) or by_ver.get("modern")
        if prev_fam == "1.8.9":
            if cur_packs and not has_modern_markers:
                # Don't leak 1.8.9-only pack names into modern options.txt if modern has its own snapshot
                rec_189 = _make_rec(raw, cur_packs)
                by_ver["1.8.9"] = rec_189
                by_ver["default"] = rec_189
            if isinstance(saved_mod_rec, dict) and saved_mod_rec.get("packs") and not mc_running:
                rp_root = game_dir / "resourcepacks"
                disk_names = _collect_disk_pack_names(rp_root)
                surviving = [str(p) for p in saved_mod_rec["packs"] if _pack_exists_on_disk(rp_root, str(p), disk_names)]
                if surviving:
                    kv_updates["resourcePacks"] = saved_mod_rec.get("raw") or json.dumps(surviving, ensure_ascii=True)
                    action, res_packs, restored = "restored", surviving, True
        elif cur_packs:
            rec_m = _make_rec(raw, cur_packs)
            by_ver[target_ver] = rec_m
            by_ver["modern"] = rec_m
            action = "snapshot"

        # Restore saved LWJGL 3 keybinds & renderDistance when entering modern MC
        saved_mod_keys = keys_by_fam.get("modern")
        if isinstance(saved_mod_keys, dict) and saved_mod_keys and has_lwjgl2_keys:
            kv_updates.update(saved_mod_keys)
        if prev_fam == "1.8.9" and rdist_by_fam.get("modern"):
            kv_updates["renderDistance"] = str(rdist_by_fam["modern"])
        elif cur_rdist and cur_rdist.isdigit():
            rdist_by_fam["modern"] = cur_rdist
    else:
        # Target is 1.8.9: avoid letting modern ["vanilla","fabric"] overwrite saved 1.8.9 snapshot
        foreign_or_empty = (not cur_packs) or has_modern_markers or (prev_ver != "" and prev_fam != "1.8.9")
        saved_g_189 = gamma_by_fam.get("1.8.9")
        cur_g_num = _parse_float_safe(cur_gamma)
        saved_g_num = _parse_float_safe(saved_g_189)
        if not foreign_or_empty and cur_packs:
            rec = _make_rec(raw, cur_packs)
            by_ver["1.8.9"] = rec
            by_ver["default"] = rec
            if cur_gamma is not None and (cur_g_num is None or saved_g_num is None or cur_g_num >= saved_g_num):
                gamma_by_fam["1.8.9"] = cur_gamma
            action = "snapshot"
        else:
            rec = by_ver.get("1.8.9") or by_ver.get("default")
            if isinstance(rec, dict) and rec.get("packs") and (force_restore or not rec.get("explicit_empty")):
                if mc_running or not (game_dir / "options.txt").is_file():
                    action, res_packs = "deferred", list(rec["packs"])
                else:
                    rp_root = game_dir / "resourcepacks"
                    disk_names = _collect_disk_pack_names(rp_root)
                    saved_packs = [str(p) for p in rec.get("packs", []) if str(p).strip()]
                    surviving = [p for p in saved_packs if _pack_exists_on_disk(rp_root, p, disk_names)]
                    if surviving:
                        if len(surviving) == len(saved_packs) and isinstance(rec.get("raw"), str) and rec["raw"]:
                            restored_raw = rec["raw"]
                        else:
                            restored_raw = json.dumps(surviving, ensure_ascii=False)
                            try:
                                restored_raw.encode("latin-1")
                            except UnicodeEncodeError:
                                restored_raw = json.dumps(surviving, ensure_ascii=True)
                        kv_updates["resourcePacks"] = restored_raw
                        rec["explicit_empty"] = False
                        action, res_packs, restored = "restored", surviving, True
                    else:
                        action, res_packs = "missing_files", []
            elif isinstance(rec, dict) and rec.get("explicit_empty") and not force_restore:
                action, res_packs = "explicit_empty", []

        if saved_g_189 is not None and (
            cur_g_num is None
            or (saved_g_num is not None and saved_g_num > 1.0 and cur_g_num <= 1.0)
        ):
            kv_updates["gamma"] = str(saved_g_189)

        # Prevent 28x NumberFormatException on 1.8.9 boot when LWJGL 3 key.mouse.* / key.keyboard.* leaked in
        if has_lwjgl3_keys:
            saved_189_keys = keys_by_fam.get("1.8.9") if isinstance(keys_by_fam.get("1.8.9"), dict) else {}
            for k, v in cur_keys.items():
                if not _is_lwjgl2_int_key(v):
                    kv_updates[k] = str(saved_189_keys.get(k) or _DEFAULT_189_KEYBINDS.get(k, "0"))

        if prev_fam == "modern" and rdist_by_fam.get("1.8.9"):
            kv_updates["renderDistance"] = str(rdist_by_fam["1.8.9"])
        elif cur_rdist and cur_rdist.isdigit():
            rdist_by_fam["1.8.9"] = cur_rdist

    if kv_updates and not mc_running and (game_dir / "options.txt").is_file():
        profile_manager._update_kv_file(game_dir / "options.txt", kv_updates, ":")

    snap["last_mc_version"] = target_ver
    _save_pack_snapshot(game_dir, snap)
    return {"action": action, "packs": res_packs, "restored": restored}


def _decode_zip_entry_name(info: zipfile.ZipInfo) -> str:
    """Decode legacy non-UTF8 CP850/CP1252/CP437 ZIP entry names into valid Unicode UTF-8 strings."""
    if info.flag_bits & 0x800:
        return info.filename
    try:
        raw = info.filename.encode("cp437")
    except UnicodeEncodeError:
        try:
            raw = info.filename.encode("latin-1", errors="replace")
        except Exception:
            return info.filename
    try:
        return raw.decode("utf-8")
    except UnicodeDecodeError:
        pass
    if b"\xa7" in raw:
        encodings = ("cp1252", "latin-1", "cp850", "cp437")
    elif b"\xf5" in raw:
        encodings = ("cp850", "cp1252", "cp437", "latin-1")
    else:
        encodings = ("cp850", "cp1252", "cp437", "latin-1")
    for enc in encodings:
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return info.filename


def _repair_non_utf8_zip(zip_path: Path) -> bool:
    """Repack a ZIP whose non-ASCII entry headers lack UTF-8 flag bit 0x800 (Java 8 MALFORMED fix)."""
    try:
        with zipfile.ZipFile(zip_path, "r") as zin:
            needs_fix = any(
                (zi.flag_bits & 0x800) == 0 and any(ord(c) > 127 for c in zi.filename)
                for zi in zin.infolist()
            )
            if not needs_fix:
                return False

            tmp_path = zip_path.with_suffix(".zip.tmp_utf8")
            with zipfile.ZipFile(tmp_path, "w") as zout:
                for zi in zin.infolist():
                    data = b"" if zi.is_dir() else zin.read(zi.filename)
                    new_name = _decode_zip_entry_name(zi)
                    if zi.is_dir() and not new_name.endswith("/"):
                        new_name += "/"
                    out_info = zipfile.ZipInfo(new_name, date_time=zi.date_time)
                    out_info.compress_type = zipfile.ZIP_STORED if zi.is_dir() else (
                        zi.compress_type if zi.compress_type in (zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED)
                        else zipfile.ZIP_DEFLATED
                    )
                    out_info.external_attr = zi.external_attr
                    out_info.internal_attr = zi.internal_attr
                    out_info.comment = zi.comment
                    out_info.flag_bits |= 0x800
                    zout.writestr(out_info, data)
        tmp_path.replace(zip_path)
        return True
    except Exception:
        return False


def _is_appledouble_junk(entry_name: str) -> bool:
    norm = entry_name.replace("\\", "/")
    if norm.startswith("__MACOSX/") or "/__MACOSX/" in norm:
        return True
    base = norm.rstrip("/").rsplit("/", 1)[-1]
    return base.startswith("._")


def _sky_stem_prefix(filename: str) -> str:
    stem = filename.rsplit("/", 1)[-1]
    if stem.lower().endswith(".png"):
        stem = stem[:-4]
    return re.sub(r"[_-]?\d+$", "", stem.lower())


def _repair_pack_metadata_and_sky(zip_path: Path) -> list[str]:
    """Repair invalid .png.mcmeta JSON/frameindex, AppleDouble junk, & broken CustomSky refs in a pack ZIP."""
    actions: list[str] = []
    try:
        from PIL import Image  # optional at runtime
    except ImportError:
        Image = None  # type: ignore

    try:
        with zipfile.ZipFile(zip_path, "r") as zin:
            names = zin.namelist()
            clean_names = [n for n in names if not _is_appledouble_junk(n)]
            lower_map = {n.lower(): n for n in clean_names}
            replacements: dict[str, bytes] = {}
            renames: dict[str, str] = {}
            dropped_junk = [n for n in names if _is_appledouble_junk(n)]
            has_bad_junk = any(n.lower().endswith(".mcmeta") for n in dropped_junk)

            for n in clean_names:
                low = n.lower()
                if low.endswith(".png.mcmeta"):
                    png_name = lower_map.get(low[:-7])
                    if not png_name:
                        continue
                    raw_text = zin.read(n).decode("utf-8-sig", errors="replace")
                    meta = None
                    fixed_json = False
                    try:
                        meta = json.loads(raw_text)
                    except json.JSONDecodeError:
                        cleaned = re.sub(r",(\s*[\]}])", r"\1", raw_text)
                        try:
                            meta = json.loads(cleaned)
                            fixed_json = True
                        except json.JSONDecodeError:
                            meta = None
                    if not isinstance(meta, dict):
                        continue

                    anim = meta.get("animation")
                    fixed_frames = False
                    if isinstance(anim, dict) and Image is not None and isinstance(anim.get("frames"), list):
                        try:
                            with Image.open(io.BytesIO(zin.read(png_name))) as im:
                                w, h = im.size
                            fw = int(anim.get("width") or w)
                            fh = int(anim.get("height") or w)
                            num_frames = max(1, (h // fh) * (w // fw)) if (fw > 0 and fh > 0) else 1
                            new_frames = []
                            for fr in anim["frames"]:
                                idx = int(fr.get("index", 0)) if isinstance(fr, dict) else int(fr)
                                if 0 <= idx < num_frames:
                                    new_frames.append(fr)
                                else:
                                    fixed_frames = True
                            if fixed_frames:
                                if not new_frames:
                                    new_frames = [0]
                                anim["frames"] = new_frames
                        except Exception:
                            pass

                    if fixed_json or fixed_frames:
                        replacements[n] = (json.dumps(meta, indent=2, ensure_ascii=False) + "\n").encode("utf-8")
                        actions.append(f"{zip_path.name}:{n}")

                elif "mcpatcher/sky/" in low and low.endswith(".properties"):
                    prop_raw = zin.read(n).decode("utf-8", errors="replace")
                    folder = n.rsplit("/", 1)[0] if "/" in n else ""
                    changed = False
                    disable_prop = False
                    new_lines: list[str] = []
                    for ln in prop_raw.splitlines():
                        s_ln = ln.strip()
                        if s_ln.startswith("source="):
                            src = s_ln.split("=", 1)[1].strip()
                            target = f"{folder}/{src[2:]}" if src.startswith("./") and folder else (
                                src[1:] if src.startswith("/") else f"assets/minecraft/{src}"
                            )
                            if target.lower() not in lower_map and folder:
                                want_prefix = _sky_stem_prefix(target)
                                sibs = sorted(
                                    k for k in clean_names
                                    if k.lower().startswith(folder.lower() + "/")
                                    and "/" not in k[len(folder) + 1:]
                                    and k.lower().endswith(".png")
                                    and _sky_stem_prefix(k) == want_prefix
                                )
                                if sibs:
                                    fallback_name = sibs[-1].rsplit("/", 1)[-1]
                                    ln = f"source=./{fallback_name}"
                                    changed = True
                                else:
                                    disable_prop = True
                        new_lines.append(ln)
                    if disable_prop:
                        renames[n] = n + ".disabled"
                        actions.append(f"{zip_path.name}:{n}(disabled-missing-sky)")
                    elif changed:
                        replacements[n] = ("\r\n".join(new_lines) + "\r\n").encode("utf-8")
                        actions.append(f"{zip_path.name}:{n}")

            if not replacements and not renames and not has_bad_junk:
                return []

            if has_bad_junk:
                actions.append(f"{zip_path.name}:AppleDouble(._*)")

            tmp_path = zip_path.with_suffix(".zip.tmp_fix")
            with zipfile.ZipFile(tmp_path, "w") as zout:
                for zi in zin.infolist():
                    if _is_appledouble_junk(zi.filename):
                        continue
                    out_name = renames.get(zi.filename, zi.filename)
                    payload = replacements[zi.filename] if zi.filename in replacements else (
                        b"" if zi.is_dir() else zin.read(zi.filename)
                    )
                    out_info = zipfile.ZipInfo(out_name, date_time=zi.date_time)
                    out_info.compress_type = zi.compress_type
                    out_info.external_attr = zi.external_attr
                    out_info.internal_attr = zi.internal_attr
                    out_info.flag_bits = zi.flag_bits | 0x800
                    zout.writestr(out_info, payload)
        tmp_path.replace(zip_path)
        return actions
    except Exception:
        return []


def sanitize_resource_packs(
    game_dir: Path,
    *,
    check_running: bool = True,
    all_packs: bool = False,
    extra_pack_names: set[str] | list[str] | None = None,
) -> dict:
    """Repair non-UTF8 ZIP headers across packs and broken mcmeta/CustomSky refs in target/all packs."""
    if check_running and profile_manager._is_minecraft_running():
        return {"skipped_running": True, "repaired_zips": [], "repaired_meta": []}

    rp_root = game_dir / "resourcepacks"
    if not rp_root.is_dir():
        return {"skipped_running": False, "repaired_zips": [], "repaired_meta": []}

    repaired_zips: list[str] = []
    repaired_meta: list[str] = []

    all_zips = sorted(rp_root.rglob("*.zip"))
    for zp in all_zips:
        if _repair_non_utf8_zip(zp):
            repaired_zips.append(zp.name)

    if all_packs:
        for zp in all_zips:
            repaired_meta.extend(_repair_pack_metadata_and_sky(zp))
    else:
        _, cur_packs = _read_options_resource_packs(game_dir)
        target_names = {p.lower() for p in cur_packs}
        if extra_pack_names:
            for ep in extra_pack_names:
                clean_ep = str(ep).strip()
                if clean_ep.startswith("file/"):
                    clean_ep = clean_ep[5:]
                if clean_ep:
                    target_names.add(clean_ep.lower())
        if target_names:
            for zp in all_zips:
                if zp.name.lower() in target_names:
                    repaired_meta.extend(_repair_pack_metadata_and_sky(zp))

    return {
        "skipped_running": False,
        "repaired_zips": repaired_zips,
        "repaired_meta": repaired_meta,
    }


def check_resource_packs_health(game_dir: Path, *, all_packs: bool = False) -> dict:
    """Inspect pack ZIPs for non-UTF8 headers, AppleDouble junk, and broken CustomSky/mcmeta."""
    rp_root = game_dir / "resourcepacks"
    if not rp_root.is_dir():
        return {"checked_zip_count": 0, "checked_active_count": 0, "malformed_zips": [], "missing_sky": [], "bad_mcmeta": []}

    malformed_zips: list[str] = []
    missing_sky: list[str] = []
    bad_mcmeta: list[str] = []
    checked_active_count = 0

    all_zips = sorted(rp_root.rglob("*.zip"))
    _, cur_packs = _read_options_resource_packs(game_dir)
    active_names = {p.lower() for p in cur_packs}

    for zp in all_zips:
        try:
            with zipfile.ZipFile(zp, "r") as zin:
                infolist = zin.infolist()
                if any((zi.flag_bits & 0x800) == 0 and any(ord(c) > 127 for c in zi.filename) for zi in infolist):
                    malformed_zips.append(zp.name)

                if all_packs or zp.name.lower() in active_names:
                    checked_active_count += 1
                    names = [zi.filename for zi in infolist]
                    lower_map = {n.lower(): n for n in names if not _is_appledouble_junk(n)}
                    for n in names:
                        low = n.lower()
                        if _is_appledouble_junk(n):
                            if low.endswith(".mcmeta"):
                                bad_mcmeta.append(f"{zp.name}:{n}")
                            continue
                        if "mcpatcher/sky/" in low and low.endswith(".properties"):
                            folder = n.rsplit("/", 1)[0] if "/" in n else ""
                            for ln in zin.read(n).decode("utf-8", errors="replace").splitlines():
                                s_ln = ln.strip()
                                if s_ln.startswith("source="):
                                    src = s_ln.split("=", 1)[1].strip()
                                    tgt = f"{folder}/{src[2:]}" if src.startswith("./") and folder else (
                                        src[1:] if src.startswith("/") else f"assets/minecraft/{src}"
                                    )
                                    if tgt.lower() not in lower_map:
                                        missing_sky.append(f"{zp.name}:{n}")
                        elif low.endswith(".png.mcmeta") and low[:-7] in lower_map:
                            try:
                                meta = json.loads(zin.read(n).decode("utf-8-sig", errors="replace"))
                                if not isinstance(meta, dict):
                                    bad_mcmeta.append(f"{zp.name}:{n}")
                            except Exception:
                                bad_mcmeta.append(f"{zp.name}:{n}")
        except Exception:
            malformed_zips.append(zp.name)

    return {
        "checked_zip_count": len(all_zips),
        "checked_active_count": checked_active_count,
        "malformed_zips": malformed_zips,
        "missing_sky": missing_sky,
        "bad_mcmeta": bad_mcmeta,
    }
