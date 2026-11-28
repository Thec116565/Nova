"""NovaClient config, saved profiles, and Badlion .zip profile manager."""

from __future__ import annotations

import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import time
import unicodedata
import zipfile


def _cfg_dir(game_dir: Path) -> Path:
    return game_dir / "config" / "novaclient"


def _profiles_dir(game_dir: Path) -> Path:
    return _cfg_dir(game_dir) / "profiles"


def _slugify(name: str) -> str:
    txt = name.replace("đ", "d").replace("Đ", "D")
    txt = "".join(ch for ch in unicodedata.normalize("NFD", txt) if unicodedata.category(ch) != "Mn")
    s = re.sub(r"[^a-z0-9]+", "_", txt.lower()).strip("_")
    return s or f"profile_{int(time.time())}"


def read_config(game_dir: Path) -> dict:
    cfg_file = _cfg_dir(game_dir) / "config.json"
    if not cfg_file.is_file():
        return {"preset": "BALANCED_PVP", "activeProfile": "", "modules": {}}
    try:
        data = json.loads(cfg_file.read_text(encoding="utf-8", errors="ignore"))
        return data if isinstance(data, dict) else {"preset": "BALANCED_PVP", "activeProfile": "", "modules": {}}
    except Exception:
        return {"preset": "BALANCED_PVP", "activeProfile": "", "modules": {}}


def write_config(game_dir: Path, cfg: dict) -> Path:
    """Persist NovaClient config.json atomically in UTF-8."""
    cfg_dir = _cfg_dir(game_dir)
    cfg_dir.mkdir(parents=True, exist_ok=True)
    cfg_file = cfg_dir / "config.json"
    tmp_file = cfg_dir / "config.json.tmp"
    tmp_file.write_text(json.dumps(cfg, indent=2, ensure_ascii=False), encoding="utf-8")
    tmp_file.replace(cfg_file)
    return cfg_file


DEFAULT_UI_SCALE: dict = {
    "enabled": True,
    "menu_scale": 1.25,
    "hotbar_scale": 1.50,
    "inventory_scale": 1.50,
    "shop_scale": 1.50,
    "chat_scale": 1.25,
    "scale_status_bars": True,
}


def _clamp_ui_scale_factor(value: object, default: float = 1.25) -> float:
    try:
        num = float(value)
    except (TypeError, ValueError):
        num = default
    num = max(0.75, min(2.50, num))
    return round(round(num / 0.05) * 0.05, 2)


def get_ui_scale_config(game_dir: Path) -> dict:
    """Read ui_scale module settings from config/novaclient/config.json with +25% Menu & +50% Hotbar/Inv/Shop defaults."""
    cfg = read_config(game_dir)
    mods = cfg.get("modules") if isinstance(cfg.get("modules"), dict) else {}
    entry = mods.get("ui_scale") if isinstance(mods.get("ui_scale"), dict) else {}
    st = entry.get("settings") if isinstance(entry.get("settings"), dict) else {}
    legacy_cont = st.get("container_scale")
    return {
        "enabled": bool(entry.get("enabled", DEFAULT_UI_SCALE["enabled"])),
        "menu_scale": _clamp_ui_scale_factor(st.get("menu_scale"), DEFAULT_UI_SCALE["menu_scale"]),
        "hotbar_scale": _clamp_ui_scale_factor(st.get("hotbar_scale"), DEFAULT_UI_SCALE["hotbar_scale"]),
        "inventory_scale": _clamp_ui_scale_factor(
            st.get("inventory_scale", legacy_cont), DEFAULT_UI_SCALE["inventory_scale"]
        ),
        "shop_scale": _clamp_ui_scale_factor(
            st.get("shop_scale", legacy_cont), DEFAULT_UI_SCALE["shop_scale"]
        ),
        "chat_scale": _clamp_ui_scale_factor(st.get("chat_scale"), DEFAULT_UI_SCALE["chat_scale"]),
        "scale_status_bars": bool(st.get("scale_status_bars", DEFAULT_UI_SCALE["scale_status_bars"])),
    }


def save_ui_scale_config(game_dir: Path, payload: dict) -> dict:
    """Update only modules.ui_scale in config/novaclient/config.json, preserving all cosmetics & HUD."""
    cur = read_config(game_dir)
    mods = cur.get("modules")
    if not isinstance(mods, dict):
        mods = {}
        cur["modules"] = mods

    existing = get_ui_scale_config(game_dir)
    next_cfg = {
        "enabled": bool(payload.get("enabled", existing["enabled"])),
        "menu_scale": _clamp_ui_scale_factor(payload.get("menu_scale", existing["menu_scale"]), existing["menu_scale"]),
        "hotbar_scale": _clamp_ui_scale_factor(payload.get("hotbar_scale", existing["hotbar_scale"]), existing["hotbar_scale"]),
        "inventory_scale": _clamp_ui_scale_factor(payload.get("inventory_scale", existing["inventory_scale"]), existing["inventory_scale"]),
        "shop_scale": _clamp_ui_scale_factor(payload.get("shop_scale", existing["shop_scale"]), existing["shop_scale"]),
        "chat_scale": _clamp_ui_scale_factor(payload.get("chat_scale", existing["chat_scale"]), existing["chat_scale"]),
        "scale_status_bars": bool(payload.get("scale_status_bars", existing["scale_status_bars"])),
    }

    entry = mods.get("ui_scale")
    if not isinstance(entry, dict):
        entry = {}
        mods["ui_scale"] = entry
    entry["enabled"] = next_cfg["enabled"]
    st = entry.get("settings")
    if not isinstance(st, dict):
        st = {}
        entry["settings"] = st
    st["menu_scale"] = next_cfg["menu_scale"]
    st["hotbar_scale"] = next_cfg["hotbar_scale"]
    st["inventory_scale"] = next_cfg["inventory_scale"]
    st["shop_scale"] = next_cfg["shop_scale"]
    st["chat_scale"] = next_cfg["chat_scale"]
    st["scale_status_bars"] = next_cfg["scale_status_bars"]

    write_config(game_dir, cur)
    return next_cfg


def list_profiles(game_dir: Path) -> dict:
    cfg = read_config(game_dir)
    pdir = _profiles_dir(game_dir)
    pdir.mkdir(parents=True, exist_ok=True)

    profiles: list[dict] = []
    for f in sorted(pdir.glob("*.json"), key=lambda p: p.name.lower()):
        try:
            obj = json.loads(f.read_text(encoding="utf-8", errors="ignore"))
            mods = obj.get("modules", {})
            total = len(mods) if isinstance(mods, dict) else 0
            enabled = sum(1 for m in mods.values() if isinstance(m, dict) and m.get("enabled")) if isinstance(mods, dict) else 0
            profiles.append({
                "file": f.name,
                "name": obj.get("name", f.stem),
                "description": obj.get("description", ""),
                "preset": obj.get("preset", "BALANCED_PVP"),
                "builtin": bool(obj.get("builtin", False)),
                "enabled_count": enabled,
                "total_count": total,
                "active": str(obj.get("name", f.stem)).lower() == str(cfg.get("activeProfile", "")).lower() and bool(cfg.get("activeProfile")),
            })
        except Exception:
            continue

    return {
        "active_preset": cfg.get("preset", "BALANCED_PVP"),
        "active_profile": cfg.get("activeProfile", ""),
        "module_count": len(cfg.get("modules", {})),
        "profiles": profiles,
    }


def apply_profile(game_dir: Path, filename: str) -> dict:
    pfile = (_profiles_dir(game_dir) / filename).resolve()
    if _profiles_dir(game_dir).resolve() not in pfile.parents or not pfile.is_file():
        raise FileNotFoundError(f"Không tìm thấy profile {filename}")

    prof = json.loads(pfile.read_text(encoding="utf-8", errors="ignore"))
    cfg_dir = _cfg_dir(game_dir)
    cfg_dir.mkdir(parents=True, exist_ok=True)
    cfg_file = cfg_dir / "config.json"

    cur = read_config(game_dir)
    cur["preset"] = prof.get("preset", cur.get("preset", "BALANCED_PVP"))
    cur["activeProfile"] = prof.get("name", pfile.stem)
    if isinstance(prof.get("modules"), dict):
        merged_mods = dict(cur.get("modules", {}))
        merged_mods.update(prof["modules"])
        cur["modules"] = merged_mods

    write_config(game_dir, cur)
    return {"active_profile": cur["activeProfile"], "preset": cur["preset"]}


def apply_preset(game_dir: Path, preset_name: str) -> dict:
    if preset_name not in ("NOVA_V2", "ULTRA_FPS", "BALANCED_PVP", "QUALITY"):
        raise ValueError(f"Preset không hợp lệ: {preset_name}")
    cur = read_config(game_dir)
    cur["preset"] = preset_name
    cur["activeProfile"] = ""

    mods = cur.setdefault("modules", {})
    if preset_name == "NOVA_V2":
        for k in (
            "fps_boost", "memory_fix", "entity_culling", "tile_culling",
            "particle_optimizer", "no_fog", "hud_fps", "chat_tweaks",
            "mouse_delay_fix", "pack_optimizer", "inject_optimizer"
        ):
            mods.setdefault(k, {})["enabled"] = True
        mods.setdefault("fps_boost", {}).setdefault("settings", {}).update({
            "no_shadows": True, "fast_clouds": True, "no_vsync": True, "fast_leaves": True
        })
        mods.setdefault("tile_culling", {}).setdefault("settings", {}).update({
            "tile_occlusion": True, "cull_signs": True, "keep_beacons": True, "tile_dist": 40.0
        })
        mods.setdefault("entity_culling", {}).setdefault("settings", {}).update({
            "occlusion": True, "hide_invis_stands": True, "keep_players": True, "stand_dist": 26.0, "item_dist": 24.0
        })
        mods.setdefault("particle_optimizer", {}).setdefault("settings", {}).update({
            "max_particles": 240.0, "keep_crits": True, "skip_ambient": True
        })
        mods.setdefault("hud_fps", {}).setdefault("settings", {}).update({
            "show_average": True, "show_min": True, "background": True
        })
        mods.setdefault("chat_tweaks", {}).setdefault("settings", {}).update({
            "command_suggest": True, "keep_history": True, "clear_bg": True
        })
        mods.setdefault("memory_fix", {}).setdefault("settings", {}).update({
            "fast_world_switch": True, "clean_disconnect": True, "heap_guard": True
        })
        mods.setdefault("no_glint", {})["enabled"] = False
    elif preset_name == "ULTRA_FPS":
        for k in ("fps_boost", "memory_fix", "entity_culling", "tile_culling", "particle_optimizer", "no_glint", "no_fog"):
            mods.setdefault(k, {})["enabled"] = True
    elif preset_name == "BALANCED_PVP":
        for k in ("fps_boost", "memory_fix", "entity_culling", "tile_culling", "particle_optimizer", "no_fog"):
            mods.setdefault(k, {})["enabled"] = True
        mods.setdefault("no_glint", {})["enabled"] = False
    else:
        for k in ("entity_culling", "tile_culling", "particle_optimizer", "no_glint", "no_fog"):
            mods.setdefault(k, {})["enabled"] = False

    write_config(game_dir, cur)
    return {"active_preset": preset_name}


def _convert_badlion_to_nova(name: str, desc: str, blc: dict) -> dict:
    def blc_on(key: str, default: bool = False) -> bool:
        obj = blc.get(key)
        return bool(obj.get("enabled", default)) if isinstance(obj, dict) else default

    bf = blc.get("betterframesConfig") if isinstance(blc.get("betterframesConfig"), dict) else {}
    modules = {
        "fps_boost": {"enabled": bool(bf.get("fpsBoost", True)), "settings": {"no_vsync": True, "no_shadows": True}},
        "unfocused_fps": {"enabled": bool(bf.get("limitUnfocusedFPS", True)), "settings": {"unfocused_limit": float(bf.get("unfocusedFPSLimitValue", 60))}},
        "no_fog": {"enabled": bool(bf.get("noFog", False))},
        "no_glint": {"enabled": blc_on("enchantGlint", False)},
        "weather_changer": {"enabled": blc_on("weatherChanger", False)},
        "pack_optimizer": {"enabled": blc_on("packTweaks", True)},
        "hud_fps": {"enabled": blc_on("showFPS", True)},
        "hud_cps": {"enabled": blc_on("showCPS", True)},
        "hud_keystrokes": {"enabled": blc_on("keyStroke", True)},
        "hud_ping": {"enabled": blc_on("showPing", True)},
        "hud_coords": {"enabled": blc_on("coordinates", True)},
        "hud_armor": {"enabled": blc_on("armorStatus", False)},
        "hud_potions": {"enabled": blc_on("potionStatus", True)},
        "hud_togglesprint": {"enabled": blc_on("toggleSprint", True)},
        "hud_speed": {"enabled": blc_on("speedometer", False)},
        "hud_combo": {"enabled": blc_on("comboCounter", False)},
        "hud_pack": {"enabled": blc_on("resourcePackDisplay", False)},
        "toggle_sprint": {"enabled": blc_on("toggleSprint", True), "settings": {"toggle_sneak": blc_on("toggleSneak", False)}},
        "zoom": {"enabled": blc_on("zoom", True)},
        "freelook": {"enabled": blc_on("perspective", True)},
        "tnt_timer": {"enabled": blc_on("tntTime", True)},
        "custom_crosshair": {"enabled": blc_on("crosshair", False)},
        "hit_color": {"enabled": blc_on("hitColor", False)},
        "hit_particles": {"enabled": blc_on("particles", False)},
        "old_animations": {"enabled": blc_on("animations", True)},
        "fullbright": {"enabled": blc_on("fullbright", True)},
        "hide_bossbar": {"enabled": blc_on("bossBar", False)},
        "scoreboard": {"enabled": blc_on("scoreboard", True)},
        "block_overlay": {"enabled": blc_on("blockOverlay", False)},
        "time_changer": {"enabled": blc_on("timeChanger", False)},
        "chat_tweaks": {"enabled": blc_on("chat", True)},
    }
    return {
        "name": name,
        "description": desc,
        "preset": "BALANCED_PVP",
        "builtin": False,
        "updatedAt": int(time.time() * 1000),
        "modules": modules,
    }


def import_profile_bytes(game_dir: Path, filename: str, raw: bytes) -> dict:
    pdir = _profiles_dir(game_dir)
    pdir.mkdir(parents=True, exist_ok=True)
    name = Path(filename).stem
    desc = f"Đã nhập từ {filename}"
    data_obj = None

    if filename.lower().endswith(".zip"):
        import io
        with zipfile.ZipFile(io.BytesIO(raw), "r") as zf:
            for entry in zf.namelist():
                if entry.lower().endswith("info.json"):
                    info = json.loads(zf.read(entry).decode("utf-8", "ignore"))
                    name = info.get("name", name)
                    desc = info.get("description", desc)
                elif entry.lower().endswith("data.json"):
                    data_obj = json.loads(zf.read(entry).decode("utf-8", "ignore"))
    else:
        data_obj = json.loads(raw.decode("utf-8", "ignore"))

    if not isinstance(data_obj, dict):
        raise ValueError("File không chứa data.json hoặc NovaClient profile hợp lệ.")

    if isinstance(data_obj.get("modules"), dict):
        nova_prof = dict(data_obj)
        nova_prof.setdefault("name", name)
        nova_prof.setdefault("description", desc)
    else:
        nova_prof = _convert_badlion_to_nova(name, desc, data_obj)

    nova_prof["builtin"] = False
    nova_prof["updatedAt"] = int(time.time() * 1000)

    out_path = pdir / f"{_slugify(name)}.json"
    out_path.write_text(json.dumps(nova_prof, indent=2, ensure_ascii=False), encoding="utf-8")
    return {"file": out_path.name, "name": nova_prof["name"], "description": nova_prof["description"]}


def _is_minecraft_running() -> bool:
    if os.name != "nt":
        return False
    try:
        ps = (
            "Get-CimInstance Win32_Process -Filter \"Name='java.exe' OR Name='javaw.exe'\" "
            "| Where-Object { $_.CommandLine -match 'net\\.minecraft|LaunchWrapper|knotclient' } "
            "| Select-Object -First 1 -ExpandProperty ProcessId"
        )
        res = subprocess.run(
            ["powershell", "-NoProfile", "-Command", ps],
            capture_output=True,
            text=True,
            timeout=5,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        return bool(res.stdout.strip())
    except Exception:
        return False


def detect_hardware_specs() -> dict:
    """Detect real CPU, GPU, display refresh rate, and RAM topology on Windows."""
    specs = {
        "cpu_name": "Unknown CPU",
        "cores": os.cpu_count() or 4,
        "threads": os.cpu_count() or 4,
        "gpu_name": "Integrated Graphics",
        "width": 1920,
        "height": 1080,
        "refresh_hz": 60,
        "ram_gb": 8,
        "ram_channels": 1,
        "ram_speed_mhz": 0,
        "has_discrete_gpu": False,
    }
    if os.name != "nt":
        return specs

    ps = r"""
$cpu = Get-CimInstance Win32_Processor | Select-Object -First 1 Name, NumberOfCores, NumberOfLogicalProcessors
$gpus = Get-CimInstance Win32_VideoController | Select-Object Name, CurrentHorizontalResolution, CurrentVerticalResolution, CurrentRefreshRate
$mem = @(Get-CimInstance Win32_PhysicalMemory | Select-Object Capacity, ConfiguredClockSpeed)
$os = Get-CimInstance Win32_OperatingSystem | Select-Object TotalVisibleMemorySize
@{ cpu = $cpu; gpus = @($gpus); mem = $mem; os = $os } | ConvertTo-Json -Depth 4
"""
    try:
        res = subprocess.run(
            ["powershell", "-NoProfile", "-Command", ps],
            capture_output=True,
            text=True,
            timeout=8,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        raw = res.stdout.strip()
        if not raw:
            return specs
        data = json.loads(raw)
        cpu = data.get("cpu") or {}
        if cpu.get("Name"):
            specs["cpu_name"] = str(cpu["Name"]).strip()
        if cpu.get("NumberOfCores"):
            specs["cores"] = int(cpu["NumberOfCores"])
        if cpu.get("NumberOfLogicalProcessors"):
            specs["threads"] = int(cpu["NumberOfLogicalProcessors"])

        gpus = data.get("gpus") or []
        if isinstance(gpus, dict):
            gpus = [gpus]
        discrete = [
            g for g in gpus
            if any(k in str(g.get("Name", "")).lower() for k in ("nvidia", "rtx", "gtx", "radeon rx", "arc"))
        ]
        chosen_gpu = discrete[0] if discrete else (gpus[0] if gpus else {})
        if chosen_gpu.get("Name"):
            specs["gpu_name"] = str(chosen_gpu["Name"]).strip()
        specs["has_discrete_gpu"] = bool(discrete)
        for g in ([chosen_gpu] + gpus):
            if g.get("CurrentHorizontalResolution"):
                specs["width"] = int(g["CurrentHorizontalResolution"])
            if g.get("CurrentVerticalResolution"):
                specs["height"] = int(g["CurrentVerticalResolution"])
            if g.get("CurrentRefreshRate"):
                specs["refresh_hz"] = int(g["CurrentRefreshRate"])
            if chosen_gpu.get("CurrentRefreshRate"):
                break

        mem = data.get("mem") or []
        if isinstance(mem, dict):
            mem = [mem]
        if mem:
            total_bytes = sum(int(m.get("Capacity") or 0) for m in mem)
            specs["ram_gb"] = max(4, round(total_bytes / (1024 ** 3)))
            specs["ram_channels"] = len(mem)
            speeds = [int(m.get("ConfiguredClockSpeed") or 0) for m in mem if m.get("ConfiguredClockSpeed")]
            if speeds:
                specs["ram_speed_mhz"] = speeds[0]
        elif (data.get("os") or {}).get("TotalVisibleMemorySize"):
            specs["ram_gb"] = max(4, round(int(data["os"]["TotalVisibleMemorySize"]) / (1024 ** 2)))
    except Exception:
        pass
    return specs


def build_hardware_profile_data(game_dir: Path, specs: dict) -> dict:
    """Construct a NovaClient + OptiFine + Launcher profile tailored to detected hardware."""
    cur_cfg = read_config(game_dir)
    base_mods = json.loads(json.dumps(cur_cfg.get("modules", {}))) if isinstance(cur_cfg.get("modules"), dict) else {}

    has_rtx_or_dgpu = bool(specs.get("has_discrete_gpu"))
    threads = int(specs.get("threads") or 8)
    ram_gb = int(specs.get("ram_gb") or 8)
    hz = int(specs.get("refresh_hz") or 60)

    # Lean 1.8.9 heap on 16GB machine: 2048MB with dynamic -Xms512M avoids OS memory pressure while feeding 32x textures
    rec_ram_mb = 3072 if ram_gb >= 24 else (2048 if ram_gb >= 16 else 1536)
    render_chunks = 8 if (has_rtx_or_dgpu and threads >= 8) else 6
    short_gpu = specs["gpu_name"].replace("NVIDIA GeForce ", "").replace(" Laptop GPU", "").strip()
    short_cpu = re.sub(r"\s+", " ", specs["cpu_name"].replace("(R)", "").replace("(TM)", "")).strip()

    def set_mod(mod_id: str, enabled: bool, settings: dict | None = None, pos: tuple[float, float] | None = None):
        entry = base_mods.setdefault(mod_id, {})
        entry["enabled"] = enabled
        if pos is not None:
            entry["xPct"] = pos[0]
            entry["yPct"] = pos[1]
        if settings:
            s = entry.setdefault("settings", {})
            s.update(settings)

    # 1. FPS, Memory & Arsenic Compatibility tuned to hardware
    set_mod("fps_boost", True, {"no_shadows": True, "fast_clouds": True, "no_vsync": True, "fast_leaves": True})
    set_mod("memory_fix", True, {"skip_world_gc": True, "fast_world_switch": True, "clean_disconnect": True, "heap_guard": True})
    set_mod("inject_optimizer", True, {"no_profiler": True, "gl_hygiene": True, "hud_throttle": True})
    set_mod("pack_optimizer", True, {"folder_browser": True, "fast_switch": True, "anti_oom": True, "ignore_format": True})
    set_mod("entity_culling", True, {
        "item_dist": 24.0 if has_rtx_or_dgpu else 18.0,
        "stand_dist": 26.0 if has_rtx_or_dgpu else 18.0,
        "mob_dist": 48.0 if threads >= 12 else 36.0,
        "tag_dist": 40.0 if has_rtx_or_dgpu else 30.0,
        "hide_invis_stands": True,
        "occlusion": True,
        "keep_players": True,
    })
    set_mod("tile_culling", True, {
        "tile_dist": 40.0 if has_rtx_or_dgpu else 30.0,
        "cull_signs": True,
        "keep_beacons": True,
        "tile_occlusion": True,
    })
    set_mod("particle_optimizer", True, {
        "max_particles": 220.0 if has_rtx_or_dgpu else 100.0,
        "keep_crits": True,
        "skip_explosions": False if has_rtx_or_dgpu else True,
        "skip_block_break": False,
        "skip_ambient": True,
    })
    set_mod("unfocused_fps", True, {"unfocused_limit": 30.0})
    # Discrete RTX GPU handles enchant glint cleanly without FPS loss
    set_mod("no_glint", not has_rtx_or_dgpu, {"items": not has_rtx_or_dgpu, "armor": not has_rtx_or_dgpu})
    set_mod("no_fog", True, {"keep_liquid": True})
    set_mod("weather_changer", True, {"weather_mode": "Quang Đãng"})
    set_mod("time_changer", True, {"preset": "Ban Ngày"})

    # 2. HUD & PvP BedWars/SkyWars tuned for 165Hz & high clarity (Nova v2 60s frame time)
    set_mod("hud_fps", True, {"scale": 1.0, "background": True, "chroma": False, "color": -10443270, "show_min": True, "show_average": True}, (0.01, 0.01))
    set_mod("hud_cps", True, {"scale": 1.0, "background": True, "chroma": False, "color": -1, "show_rmb": True}, (0.01, 0.06))
    set_mod("hud_ping", True, {"scale": 1.0, "background": True, "chroma": False, "color": -13317219}, (0.01, 0.11))
    set_mod("hud_potions", True, {"scale": 1.0, "background": True, "chroma": False, "color": -1}, (0.01, 0.65))
    set_mod("hud_armor", True, {"scale": 1.0, "background": True, "chroma": False, "color": -1}, (0.99, 0.88))
    set_mod("hud_togglesprint", True, {"scale": 1.0, "background": True, "chroma": False, "color": -1}, (0.01, 0.96))
    set_mod("tnt_timer", True, {"bg": True})
    set_mod("toggle_sprint", True, {"toggle_sneak": False})
    set_mod("mouse_delay_fix", True)
    set_mod("old_animations", True, {"block_hit": True, "use_swing": True, "armor_tint": True, "bow_rod": True})
    set_mod("low_fire", True, {"fire_offset": 0.38})
    set_mod("no_hurt_cam", True, {"shake_pct": 0.0})
    set_mod("fullbright", True)
    set_mod("block_overlay", True, {"chroma": False, "color": -10443270, "line_width": 1.5, "fill": False})
    set_mod("scoreboard", True, {"hide_numbers": True, "hide_bg": True, "scale": 0.9})
    set_mod("chat_tweaks", True, {"clear_bg": True, "keep_history": True, "command_suggest": True, "compact": True})
    for cosm in ("cosmetic_wings", "cosmetic_cape", "cosmetic_bodywear", "cosmetic_headgear", "cosmetic_pet", "cosmetic_aura", "cosmetic_halo"):
        if cosm not in base_mods:
            set_mod(cosm, False)

    prof_name = f"Tối Ưu Máy ({short_gpu})"
    prof_desc = (
        f"Tự tối ưu cho {short_cpu} ({specs['cores']}C/{specs['threads']}T), "
        f"{short_gpu} {specs['width']}x{specs['height']}@{hz}Hz, RAM {ram_gb}GB"
    )
    nova_prof = {
        "name": prof_name,
        "description": prof_desc,
        "preset": "BALANCED_PVP" if has_rtx_or_dgpu else "ULTRA_FPS",
        "builtin": False,
        "updatedAt": int(time.time() * 1000),
        "videoSettings": {
            "fancyGraphics": False,
            "ambientOcclusion": 0,
            "viewBobbing": False,
            "entityShadows": False,
            "clouds": 0,
            "useVbo": True,
            "enableVsync": False,
            "maxRenderDistance": render_chunks,
            "particleSetting": 1,
            "minFpsLimit": max(260, hz),
        },
        "modules": base_mods,
    }
    optifine_updates = {
        "ofRenderRegions": "true" if has_rtx_or_dgpu else "false",
        "ofSmartAnimations": "true",
        "ofFastMath": "true",
        "ofFastRender": "false",  # Preserve Arsenic ESP/Chams & Forge Mixin hooks
        "ofDynamicLights": "0",
        "ofBetterGrass": "1",
        "ofConnectedTextures": "1",
        "ofLazyChunkLoading": "false" if threads >= 4 else "true",
        "ofSmoothWorld": "true",
        "ofSmoothFps": "false",
        "ofShowGlErrors": "false",
        "ofChunkUpdates": "1",
        "ofSky": "true",
        "ofCustomSky": "true",
        "ofCustomItems": "true",
        "ofCustomFonts": "true",
        "ofCustomColors": "true",
    }
    vanilla_updates = {
        "renderDistance": str(render_chunks),
        "useVbo": "true",
        "enableVsync": "false",
        "maxFps": "260",
        "fboEnable": "true",
        "fancyGraphics": "false",
        "ao": "0",
        "renderClouds": "false",
        "entityShadows": "false",
        "snooperEnabled": "false",
        "realmsNotifications": "false",
    }
    forge_updates = {
        "B:alwaysSetupTerrainOffThread": "true" if threads >= 8 else "false",
        "B:disableVersionCheck": "true",
    }
    return {
        "profile_filename": f"{_slugify(prof_name)}.json",
        "profile": nova_prof,
        "recommended_ram_mb": rec_ram_mb,
        "recommended_jvm_preset": "nova_g1gc",
        "optifine_updates": optifine_updates,
        "vanilla_updates": vanilla_updates,
        "forge_updates": forge_updates,
    }


def _read_lines_preserve_eol(path: Path) -> tuple[list[str], str]:
    raw = path.read_bytes()
    eol = "\r\n" if b"\r\n" in raw else "\n"
    text = raw.decode("latin-1")
    return text.splitlines(), eol


def _write_lines_preserve_0xa7(path: Path, lines: list[str], eol: str = "\n") -> None:
    payload_str = eol.join(lines) + eol
    buf = bytearray()
    for ch in payload_str:
        code = ord(ch)
        if code <= 0xFF:
            buf.append(code)
        else:
            buf.extend(ch.encode("utf-8"))
    path.write_bytes(bytes(buf))


def _update_forge_cfg(path: Path, updates: dict[str, str], *, return_changed: bool = False) -> bool:
    if not path.is_file():
        return False
    backup = path.with_name(path.name + ".bak")
    if not backup.exists():
        shutil.copy2(path, backup)
    lines, eol = _read_lines_preserve_eol(path)
    new_lines: list[str] = []
    changed = False
    for ln in lines:
        stripped = ln.strip()
        replaced = False
        for k, v in updates.items():
            if stripped.startswith(k + "="):
                indent = ln[: len(ln) - len(ln.lstrip())]
                new_ln = f"{indent}{k}={v}"
                if new_ln != ln:
                    changed = True
                new_lines.append(new_ln)
                replaced = True
                break
        if not replaced:
            new_lines.append(ln)
    if changed:
        _write_lines_preserve_0xa7(path, new_lines, eol)
    return changed if return_changed else True


def _update_kv_file(path: Path, updates: dict[str, str], sep: str = ":", *, return_changed: bool = False) -> bool:
    if not path.is_file():
        return False
    backup = path.with_name(path.name + ".bak")
    if not backup.exists():
        shutil.copy2(path, backup)
    # Preserve raw 0xA7 section signs (§), original EOL, and any non-latin1 pack names safely
    lines, eol = _read_lines_preserve_eol(path)
    seen: set[str] = set()
    new_lines: list[str] = []
    changed = False
    for ln in lines:
        if sep in ln:
            k = ln.split(sep, 1)[0].strip()
            if k in updates:
                new_ln = f"{k}{sep}{updates[k]}"
                if new_ln != ln:
                    changed = True
                new_lines.append(new_ln)
                seen.add(k)
                continue
        new_lines.append(ln)
    for k, v in updates.items():
        if k not in seen:
            new_lines.append(f"{k}{sep}{v}")
            changed = True
    if changed:
        _write_lines_preserve_0xa7(path, new_lines, eol)
    return changed if return_changed else True


def generate_and_apply_hardware_profile(game_dir: Path, specs: dict | None = None, check_running: bool = True) -> dict:
    """Detect PC specs, write tailored NovaClient profile, and apply video/OptiFine config safely."""
    hw = specs or detect_hardware_specs()
    plan = build_hardware_profile_data(game_dir, hw)

    pdir = _profiles_dir(game_dir)
    pdir.mkdir(parents=True, exist_ok=True)
    out_file = pdir / plan["profile_filename"]
    out_file.write_text(json.dumps(plan["profile"], indent=2, ensure_ascii=False), encoding="utf-8")

    # Apply NovaClient config.json immediately
    apply_res = apply_profile(game_dir, plan["profile_filename"])

    mc_running = _is_minecraft_running() if check_running else False
    applied_video = False
    if not mc_running:
        of_ok = _update_kv_file(game_dir / "optionsof.txt", plan["optifine_updates"], ":")
        van_ok = _update_kv_file(game_dir / "options.txt", plan["vanilla_updates"], ":")
        forge_ok = _update_forge_cfg(game_dir / "config" / "forge.cfg", plan["forge_updates"])
        applied_video = of_ok or van_ok or forge_ok

    return {
        "specs": hw,
        "file": plan["profile_filename"],
        "active_profile": apply_res["active_profile"],
        "preset": apply_res["preset"],
        "recommended_ram_mb": plan["recommended_ram_mb"],
        "recommended_jvm_preset": plan["recommended_jvm_preset"],
        "mc_running": mc_running,
        "applied_video_files": applied_video,
        "optifine_updates": plan["optifine_updates"],
        "vanilla_updates": plan["vanilla_updates"],
        "forge_updates": plan["forge_updates"],
    }
