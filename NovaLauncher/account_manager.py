"""Discover and manage NovaLauncher & Legacy Launcher offline/cracked accounts."""

from __future__ import annotations

import json
import os
from pathlib import Path
import re
import time
from typing import Any

import launcher_engine

APPDATA = Path(os.environ.get("APPDATA", str(Path.home() / "AppData" / "Roaming")))
MAX_ACCOUNT_HISTORY = 50


def _unescape_properties_value(val: str) -> str:
    out: list[str] = []
    i = 0
    while i < len(val):
        ch = val[i]
        if ch == "\\" and i + 1 < len(val):
            nxt = val[i + 1]
            if nxt in ("\\", "=", ":", "#", "!", " "):
                out.append(nxt)
                i += 2
                continue
        out.append(ch)
        i += 1
    return "".join(out).strip()


def _read_properties_account(props_path: Path) -> tuple[str, str] | None:
    if not props_path.is_file():
        return None
    account_raw = ""
    acc_type = "plain"
    try:
        for line in props_path.read_text(encoding="utf-8", errors="replace").splitlines():
            stripped = line.strip()
            if not stripped or stripped.startswith(("#", "!")):
                continue
            if "=" not in stripped:
                continue
            k, v = stripped.split("=", 1)
            k = k.strip()
            if k == "login.account":
                account_raw = _unescape_properties_value(v)
            elif k == "login.account.type":
                acc_type = _unescape_properties_value(v) or "plain"
    except OSError:
        return None
    clean = launcher_engine.sanitize_username(account_raw, default="")
    if not clean:
        return None
    return clean, acc_type


def _parse_tlauncher_profiles(json_path: Path) -> list[dict[str, Any]]:
    if not json_path.is_file():
        return []
    try:
        data = json.loads(json_path.read_text(encoding="utf-8", errors="replace"))
    except Exception:
        return []
    if not isinstance(data, dict):
        return []

    found: list[dict[str, Any]] = []
    user_set = data.get("userSet")
    selected_name = ""
    if isinstance(user_set, dict):
        sel = user_set.get("selected")
        if isinstance(sel, dict):
            selected_name = launcher_engine.sanitize_username(sel.get("username"), default="")
            if selected_name:
                found.append({
                    "username": selected_name,
                    "type": str(sel.get("type") or "plain"),
                    "ely_skins": False,
                    "source": "legacy",
                    "selected_in_legacy": True,
                })
        entries = user_set.get("list")
        if isinstance(entries, list):
            for entry in entries:
                if not isinstance(entry, dict):
                    continue
                uname = launcher_engine.sanitize_username(entry.get("username"), default="")
                if not uname:
                    continue
                found.append({
                    "username": uname,
                    "type": str(entry.get("type") or "plain"),
                    "ely_skins": bool(entry.get("elySkins", False)),
                    "source": "legacy",
                    "selected_in_legacy": uname.lower() == selected_name.lower() if selected_name else False,
                })

    # Standard TlauncherProfiles.json format (read only public username/displayName)
    accounts = data.get("accounts")
    acc_items = list(accounts.values()) if isinstance(accounts, dict) else (accounts if isinstance(accounts, list) else [])
    for entry in acc_items:
        if not isinstance(entry, dict):
            continue
        uname = launcher_engine.sanitize_username(
            entry.get("username") or entry.get("displayName") or "",
            default="",
        )
        if not uname:
            continue
        found.append({
            "username": uname,
            "type": str(entry.get("type") or "plain"),
            "ely_skins": False,
            "source": "legacy",
            "selected_in_legacy": False,
        })
    return found


def _parse_usernamecache(json_path: Path) -> list[str]:
    if not json_path.is_file():
        return []
    try:
        data = json.loads(json_path.read_text(encoding="utf-8", errors="replace"))
    except Exception:
        return []
    if not isinstance(data, dict):
        return []
    out: list[str] = []
    for _, raw_name in data.items():
        clean = launcher_engine.sanitize_username(str(raw_name), default="")
        if clean:
            out.append(clean)
    return out


def _parse_lunar_accounts(json_path: Path) -> list[dict[str, Any]]:
    """Read ONLY public display usernames from Lunar Client accounts.json (never tokens)."""
    if not json_path.is_file():
        return []
    try:
        data = json.loads(json_path.read_text(encoding="utf-8", errors="replace"))
    except Exception:
        return []
    if not isinstance(data, dict):
        return []
    accounts = data.get("accounts")
    if not isinstance(accounts, dict):
        return []
    active_id = str(data.get("activeAccountLocalId") or "")
    out: list[dict[str, Any]] = []
    for local_id, entry in accounts.items():
        if not isinstance(entry, dict):
            continue
        prof = entry.get("minecraftProfile")
        raw_name = (prof.get("name") if isinstance(prof, dict) else None) or entry.get("username") or ""
        clean = launcher_engine.sanitize_username(str(raw_name), default="")
        if clean:
            out.append({
                "username": clean,
                "type": "lunar",
                "ely_skins": False,
                "source": "lunar",
                "selected_in_legacy": bool(active_id and str(local_id) == active_id),
            })
    return out


def discover_legacy_accounts(
    game_dir: Path,
    *,
    legacy_root: Path | None = None,
    lunar_root: Path | None = None,
    extra_game_dirs: list[Path] | None = None,
) -> list[dict[str, Any]]:
    """Collect saved accounts & previously used usernames from Legacy Launcher & Forge cache."""
    search_dirs: list[Path] = [Path(game_dir)]
    if extra_game_dirs is None:
        for _, _, known_path in launcher_engine.KNOWN_GAME_DIRS:
            if known_path not in search_dirs and known_path.is_dir():
                search_dirs.append(known_path)
    else:
        for extra in extra_game_dirs:
            if Path(extra) not in search_dirs and Path(extra).is_dir():
                search_dirs.append(Path(extra))

    resolved_legacy_root = legacy_root if legacy_root is not None else (APPDATA / ".tlauncher")
    candidates: list[dict[str, Any]] = []

    # 1. tlauncher_profiles.json & TlauncherProfiles.json across game dirs (active game_dir first)
    for gdir in search_dirs:
        for fname in ("tlauncher_profiles.json", "TlauncherProfiles.json"):
            candidates.extend(_parse_tlauncher_profiles(gdir / fname))

    # 2. Legacy Launcher .properties files
    if resolved_legacy_root.is_dir():
        for props_path in (
            resolved_legacy_root / "legacy" / "Minecraft" / "tl.properties",
            resolved_legacy_root / "legacy.properties",
        ):
            parsed = _read_properties_account(props_path)
            if parsed:
                uname, acc_type = parsed
                candidates.append({
                    "username": uname,
                    "type": acc_type,
                    "ely_skins": False,
                    "source": "legacy",
                    "selected_in_legacy": True,
                })

    # 3. Lunar Client public account profiles (~/.lunarclient/settings/game/accounts.json)
    resolved_lunar_root = lunar_root if lunar_root is not None else (Path.home() / ".lunarclient")
    if resolved_lunar_root.is_dir():
        candidates.extend(_parse_lunar_accounts(resolved_lunar_root / "settings" / "game" / "accounts.json"))

    # 4. Local Forge/Fabric client usernamecache.json (local players who logged in)
    for gdir in search_dirs:
        for uname in _parse_usernamecache(gdir / "usernamecache.json"):
            candidates.append({
                "username": uname,
                "type": "plain",
                "ely_skins": False,
                "source": "forge_cache",
                "selected_in_legacy": False,
            })

    return candidates


def _format_source_label(sources: list[str], ely_skins: bool, active: bool) -> str:
    parts: list[str] = []
    if active:
        parts.append("Đang chọn")
    if "lunar" in sources:
        parts.append("Lunar Client")
    if "legacy" in sources:
        parts.append("Legacy (ElySkins)" if ely_skins else "Legacy Launcher")
    if "nova" in sources and not (("legacy" in sources or "lunar" in sources) and len(sources) == 2):
        parts.append("NovaLauncher")
    if "forge_cache" in sources and "legacy" not in sources and "lunar" not in sources and "nova" not in sources:
        parts.append("Tên đã dùng (Forge)")
    return " • ".join(parts) if parts else "NovaLauncher"


def list_accounts(
    game_dir: Path,
    settings: dict[str, Any],
    *,
    legacy_root: Path | None = None,
    extra_game_dirs: list[Path] | None = None,
) -> list[dict[str, Any]]:
    """Merge NovaLauncher history, Legacy Launcher accounts, and Forge username cache."""
    active_user = launcher_engine.sanitize_username(settings.get("username"), default="NovaPlayer")
    active_key = active_user.lower()

    hidden_keys = {
        str(x).strip().lower()
        for x in (settings.get("hidden_accounts") or [])
        if str(x).strip()
    }
    hidden_keys.discard(active_key)

    merged: dict[str, dict[str, Any]] = {}
    order: list[str] = []

    def upsert(
        username: str,
        *,
        source: str,
        acc_type: str = "plain",
        ely_skins: bool = False,
        selected_in_legacy: bool = False,
        last_used: int | None = None,
    ) -> None:
        clean = launcher_engine.sanitize_username(username, default="")
        if not clean:
            return
        key = clean.lower()
        if key in hidden_keys:
            return
        if key not in merged:
            merged[key] = {
                "username": clean,
                "uuid": launcher_engine.offline_uuid(clean),
                "type": acc_type or "plain",
                "ely_skins": bool(ely_skins),
                "sources": [source],
                "active": key == active_key,
                "selected_in_legacy": bool(selected_in_legacy),
                "last_used": last_used,
            }
            order.append(key)
        else:
            rec = merged[key]
            if source not in rec["sources"]:
                rec["sources"].append(source)
            if ely_skins:
                rec["ely_skins"] = True
            if selected_in_legacy:
                rec["selected_in_legacy"] = True
            if last_used and (not rec["last_used"] or last_used > rec["last_used"]):
                rec["last_used"] = last_used
            if acc_type and acc_type != "plain":
                rec["type"] = acc_type

    # 1. Active username always first
    upsert(active_user, source="nova")

    # 2. NovaLauncher saved history (most recent first)
    history = settings.get("account_history") or []
    if isinstance(history, list):
        for item in history:
            if isinstance(item, dict):
                uname = item.get("username", "")
                ts = item.get("last_used")
                upsert(uname, source="nova", last_used=int(ts) if isinstance(ts, (int, float)) else None)
            elif isinstance(item, str):
                upsert(item, source="nova")

    # 3. Legacy Launcher accounts & local Forge usernamecache.json
    for entry in discover_legacy_accounts(
        game_dir,
        legacy_root=legacy_root,
        extra_game_dirs=extra_game_dirs,
    ):
        upsert(
            entry["username"],
            source=entry["source"],
            acc_type=entry.get("type", "plain"),
            ely_skins=bool(entry.get("ely_skins", False)),
            selected_in_legacy=bool(entry.get("selected_in_legacy", False)),
        )

    results: list[dict[str, Any]] = []
    for key in order:
        rec = merged[key]
        rec["source_label"] = _format_source_label(rec["sources"], rec["ely_skins"], rec["active"])
        rec["can_remove"] = True
        results.append(rec)
    return results


def record_account_in_settings(
    settings: dict[str, Any],
    username: str,
    *,
    select: bool = True,
    strict: bool = False,
    now: float | None = None,
) -> tuple[str, dict[str, Any]]:
    """Record a username in settings['account_history'] and optionally mark active."""
    raw_stripped = (username or "").strip()
    if strict and not re.fullmatch(r"[A-Za-z0-9_]{1,16}", raw_stripped):
        raise ValueError("Tên nhân vật chỉ gồm chữ cái A-Z, số 0-9 hoặc dấu gạch dưới _ (1–16 ký tự).")
    clean = raw_stripped if strict else launcher_engine.sanitize_username(username, default="")
    if not clean:
        raise ValueError("Tên nhân vật chỉ gồm chữ cái A-Z, số 0-9 hoặc dấu gạch dưới _ (1–16 ký tự).")

    ts = int(now if now is not None else time.time())
    updated = dict(settings)
    new_history: list[dict[str, Any]] = [{"username": clean, "last_used": ts}]
    seen = {clean.lower()}

    for item in (updated.get("account_history") or []):
        if isinstance(item, dict):
            uname = launcher_engine.sanitize_username(item.get("username"), default="")
            item_ts = item.get("last_used")
        elif isinstance(item, str):
            uname = launcher_engine.sanitize_username(item, default="")
            item_ts = None
        else:
            continue
        if not uname or uname.lower() in seen:
            continue
        seen.add(uname.lower())
        entry: dict[str, Any] = {"username": uname}
        if isinstance(item_ts, (int, float)):
            entry["last_used"] = int(item_ts)
        new_history.append(entry)
        if len(new_history) >= MAX_ACCOUNT_HISTORY:
            break

    hidden = [
        str(x).strip().lower()
        for x in (updated.get("hidden_accounts") or [])
        if str(x).strip() and str(x).strip().lower() != clean.lower()
    ]
    updated["account_history"] = new_history
    updated["hidden_accounts"] = hidden
    if select:
        updated["username"] = clean
    return clean, updated


def remove_account_from_settings(
    settings: dict[str, Any],
    username: str,
    game_dir: Path,
    *,
    legacy_root: Path | None = None,
    extra_game_dirs: list[Path] | None = None,
) -> tuple[str, dict[str, Any]]:
    """Remove an account from NovaLauncher history and hide any matching Legacy entry."""
    clean = launcher_engine.sanitize_username(username, default="")
    if not clean:
        raise ValueError("Tên tài khoản không hợp lệ.")
    target_key = clean.lower()

    updated = dict(settings)
    updated["account_history"] = [
        item for item in (updated.get("account_history") or [])
        if launcher_engine.sanitize_username(
            item.get("username") if isinstance(item, dict) else str(item),
            default="",
        ).lower() != target_key
    ]

    legacy_keys = {
        e["username"].lower()
        for e in discover_legacy_accounts(
            game_dir,
            legacy_root=legacy_root,
            extra_game_dirs=extra_game_dirs,
        )
    }
    hidden = [
        str(x).strip().lower()
        for x in (updated.get("hidden_accounts") or [])
        if str(x).strip()
    ]
    if target_key in legacy_keys and target_key not in hidden:
        hidden.append(target_key)
    updated["hidden_accounts"] = hidden

    current_key = launcher_engine.sanitize_username(updated.get("username"), default="NovaPlayer").lower()
    if current_key == target_key:
        hidden_set = set(hidden) | {target_key}
        next_user = ""
        for item in updated["account_history"]:
            cand = launcher_engine.sanitize_username(
                item.get("username") if isinstance(item, dict) else str(item),
                default="",
            )
            if cand and cand.lower() not in hidden_set:
                next_user = cand
                break
        if not next_user:
            for entry in discover_legacy_accounts(
                game_dir,
                legacy_root=legacy_root,
                extra_game_dirs=extra_game_dirs,
            ):
                cand = launcher_engine.sanitize_username(entry.get("username"), default="")
                if cand and cand.lower() not in hidden_set:
                    next_user = cand
                    break
        updated["username"] = next_user or "NovaPlayer"

    return str(updated["username"]), updated
