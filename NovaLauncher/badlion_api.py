"""BadlionClientModAPI (badlion:mods) server-policy bridge & generator for NovaLauncher."""

from __future__ import annotations

import json
from pathlib import Path
import time

import launcher_engine

BADLION_MOD_CATALOG: list[dict] = [
    {"blc": "Animations", "nova_id": "old_animations", "label": "1.7 Visuals & Animations", "versions": ["1.8.9"], "extras": ["removeHitDelay", "blockHit"]},
    {"blc": "Perspective", "nova_id": "freelook", "label": "Freelook / Perspective", "versions": ["1.8.9"], "extras": []},
    {"blc": "ToggleSneak", "nova_id": "toggle_sprint", "label": "Toggle Sneak (sub-setting)", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": ["inventorySneak"]},
    {"blc": "ToggleSprint", "nova_id": "toggle_sprint", "label": "Toggle Sprint", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": ["flySpeed"]},
    {"blc": "Coordinates", "nova_id": "hud_coords", "label": "Tọa Độ (XYZ + Biome)", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": ["biomeEnabled", "hideBiome"]},
    {"blc": "Zoom", "nova_id": "zoom", "label": "Zoom Mượt", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "TNT Time", "nova_id": "tnt_timer", "label": "TNT Timer", "versions": ["1.8.9"], "extras": []},
    {"blc": "Fullbright", "nova_id": "fullbright", "label": "Fullbright", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Time Changer", "nova_id": "time_changer", "label": "Time Changer", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Weather Changer", "nova_id": "weather_changer", "label": "Weather Changer", "versions": ["1.8.9"], "extras": []},
    {"blc": "Block Overlay", "nova_id": "block_overlay", "label": "Block Overlay", "versions": ["1.8.9"], "extras": []},
    {"blc": "Crosshair", "nova_id": "custom_crosshair", "label": "Custom Crosshair", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Hit Color", "nova_id": "hit_color", "label": "Hit Color", "versions": ["1.8.9"], "extras": []},
    {"blc": "Scoreboard", "nova_id": "scoreboard", "label": "Scoreboard / Ẩn Bảng Điểm", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": ["showNumbers"]},
    {"blc": "Boss Bar", "nova_id": "hide_bossbar", "label": "Ẩn BossBar", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Chat", "nova_id": "chat_tweaks", "label": "Chat Tweaks", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "CPS", "nova_id": "hud_cps", "label": "Bộ Đếm CPS", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "FPS", "nova_id": "hud_fps", "label": "FPS HUD", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Keystrokes", "nova_id": "hud_keystrokes", "label": "Keystrokes HUD", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Ping", "nova_id": "hud_ping", "label": "Ping HUD", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Armor Status", "nova_id": "hud_armor", "label": "Armor Status HUD", "versions": ["1.8.9"], "extras": []},
    {"blc": "Potion Status", "nova_id": "hud_potions", "label": "Potion Status HUD", "versions": ["1.8.9"], "extras": []},
    {"blc": "Speedometer", "nova_id": "hud_speed", "label": "Speed HUD (BPS)", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Combo Counter", "nova_id": "hud_combo", "label": "Combo Counter HUD", "versions": ["1.8.9"], "extras": []},
    {"blc": "Pack Display", "nova_id": "hud_pack", "label": "Pack Display HUD", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Pack Tweaks", "nova_id": "pack_optimizer", "label": "Pack Optimizer", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Enchant Glint", "nova_id": "no_glint", "label": "No Enchant Glint", "versions": ["1.8.9"], "extras": []},
    {"blc": "Fog Customizer", "nova_id": "no_fog", "label": "No Fog", "versions": ["1.8.9", "1.21.11", "26.1", "26.2"], "extras": []},
    {"blc": "Particles", "nova_id": "hit_particles", "label": "Hit Particles", "versions": ["1.8.9"], "extras": []},
]


def read_live_policy(game_dir: Path) -> dict:
    policy_path = game_dir / "config" / "novaclient" / "server_policy.json"
    if not policy_path.is_file():
        return {
            "active": False,
            "leftCpsLimit": 0,
            "rightCpsLimit": 0,
            "toggleSneakLocked": False,
            "biomeLocked": False,
            "hitDelayForced": False,
            "lockedModules": [],
            "rawDisallowed": [],
        }
    try:
        return json.loads(policy_path.read_text(encoding="utf-8", errors="ignore"))
    except Exception:
        return {"active": False, "lockedModules": [], "rawDisallowed": []}


def build_server_config(payload: dict) -> dict:
    """Build a valid plugins/BadlionClientModAPI/config.json from UI selections."""
    left_cps = max(0, int(payload.get("clicksPerSecondLimit", 0) or 0))
    right_cps = max(0, int(payload.get("clicksPerSecondLimitRight", 0) or 0))
    disabled_mods: list[str] = payload.get("disabledMods", []) or []
    block_inv_sneak = bool(payload.get("blockInventorySneak", False))
    block_biome = bool(payload.get("blockBiome", False))
    force_hit_delay = bool(payload.get("forceRemoveHitDelay", False))

    mods_disallowed: dict = {}
    for name in disabled_mods:
        mods_disallowed[name] = {"disabled": True}

    if block_inv_sneak and "ToggleSneak" not in mods_disallowed:
        mods_disallowed["ToggleSneak"] = {
            "disabled": False,
            "extra_data": {"inventorySneak": {"disabled": True}},
        }
    if block_biome and "Coordinates" not in mods_disallowed:
        mods_disallowed["Coordinates"] = {
            "disabled": False,
            "extra_data": {"biomeEnabled": {"disabled": True}},
        }
    if force_hit_delay and "Animations" not in mods_disallowed:
        mods_disallowed["Animations"] = {
            "disabled": False,
            "extra_data": {"removeHitDelay": {"forced": True}},
        }

    return {
        "clicksPerSecondLimit": left_cps,
        "clicksPerSecondLimitRight": right_cps,
        "modsDisallowed": mods_disallowed,
    }


def save_test_policy(game_dir: Path, server_config: dict) -> Path:
    """Write a local test policy file and active snapshot so both Launcher and client can verify."""
    cfg_dir = game_dir / "config" / "novaclient"
    cfg_dir.mkdir(parents=True, exist_ok=True)
    test_path = cfg_dir / "badlion_server_config.json"
    launcher_engine.atomic_write_text(test_path, json.dumps(server_config, indent=2, ensure_ascii=False))

    # Also compute preview snapshot for server_policy.json if user wants to preview in launcher
    blc_to_nova = {item["blc"]: item["nova_id"] for item in BADLION_MOD_CATALOG}
    locked = []
    raw_dis = []
    mods_obj = server_config.get("modsDisallowed", {})
    for k, v in mods_obj.items():
        if isinstance(v, dict) and v.get("disabled"):
            raw_dis.append(k)
            if k in blc_to_nova:
                locked.append(blc_to_nova[k])

    ts = server_config.get("modsDisallowed", {}).get("ToggleSneak", {})
    coords = server_config.get("modsDisallowed", {}).get("Coordinates", {})
    anim = server_config.get("modsDisallowed", {}).get("Animations", {})

    preview = {
        "active": bool(locked or server_config.get("clicksPerSecondLimit", 0) > 0 or server_config.get("clicksPerSecondLimitRight", 0) > 0),
        "updatedAt": int(time.time() * 1000),
        "leftCpsLimit": server_config.get("clicksPerSecondLimit", 0),
        "rightCpsLimit": server_config.get("clicksPerSecondLimitRight", 0),
        "toggleSneakLocked": bool(ts.get("disabled") or (ts.get("extra_data") or {}).get("inventorySneak", {}).get("disabled")),
        "biomeLocked": bool(coords.get("disabled") or (coords.get("extra_data") or {}).get("biomeEnabled", {}).get("disabled")),
        "hitDelayForced": bool((anim.get("extra_data") or {}).get("removeHitDelay", {}).get("forced")),
        "lockedModules": locked,
        "rawDisallowed": raw_dis,
    }
    launcher_engine.atomic_write_text(cfg_dir / "server_policy.json", json.dumps(preview, indent=2, ensure_ascii=False))
    return test_path
