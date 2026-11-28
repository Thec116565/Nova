"""7-Day continuous soak, concurrency, cross-version, and fault-injection simulation for NovaLauncher."""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor
import gzip
import io
import json
import os
from pathlib import Path
import shutil
import sys
import tempfile
import threading
import time
import unittest
import zipfile

LAUNCHER_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(LAUNCHER_DIR))

import account_manager  # noqa: E402
import app as launcher_app  # noqa: E402
import badlion2_runtime  # noqa: E402
import badlion_api  # noqa: E402
import launcher_engine  # noqa: E402
import mod_manager  # noqa: E402
import pack_manager  # noqa: E402
import post_session_optimizer  # noqa: E402
import profile_manager  # noqa: E402
import update_manager  # noqa: E402
from starlette.testclient import TestClient  # noqa: E402


def _make_valid_pack_zip(
    zip_path: Path,
    *,
    pack_format: int = 1,
    description: str = "Nova Simulation Pack",
    cp850_name: str | None = None,
    broken_mcmeta: bool = False,
    missing_cloud3: bool = False,
) -> None:
    zip_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("pack.mcmeta", json.dumps({"pack": {"pack_format": pack_format, "description": description}}))
        zf.writestr("assets/minecraft/textures/blocks/stone.png", b"\x89PNG\r\n\x1a\n")
        if broken_mcmeta:
            # Invalid JSON trailing comma + invalid empty/string/missing frame edge case
            zf.writestr(
                "assets/minecraft/textures/blocks/water_still.png.mcmeta",
                '{"animation": {"frametime": 2, "frames": [0, 1],}}',
            )
            zf.writestr("assets/minecraft/textures/blocks/water_still.png", b"\x89PNG\r\n\x1a\n")
        if missing_cloud3:
            zf.writestr("assets/minecraft/mcpatcher/sky/world0/cloud2.png", b"\x89PNG\r\n\x1a\n")
            zf.writestr(
                "assets/minecraft/mcpatcher/sky/world0/sky1.properties",
                "source=./cloud3.png\nstartFadeIn=0:00\nendFadeIn=0:05\n",
            )
        if cp850_name:
            info = zipfile.ZipInfo(cp850_name)
            info.flag_bits &= ~0x800
            info.filename = cp850_name
            # Write raw CP850 bytes into ZIP filename via manual ZipInfo isn't direct in Python;
            # inject exact non-UTF8 bytes post-write in _patch_zip_cp850 if needed.
            zf.writestr(info, b"ok")


def _make_non_utf8_zip(zip_path: Path) -> None:
    """Create a real ZIP file with flag bit 11 cleared and non-UTF8 CP850 byte 0x82 in filename."""
    zip_path.parent.mkdir(parents=True, exist_ok=True)
    raw_buf = io.BytesIO()
    with zipfile.ZipFile(raw_buf, "w") as zf:
        zf.writestr("pack.mcmeta", json.dumps({"pack": {"pack_format": 1, "description": "CP850 test"}}))
        zf.writestr("assets/cafX.txt", b"data")
    data = raw_buf.getvalue().replace(b"assets/cafX.txt", b"assets/caf\x82.txt")
    zip_path.write_bytes(data)


def _make_dummy_jar(jar_path: Path, *, mod_id: str = "dummy", mc_version: str = "1.8.9", version: str = "1.0.0") -> None:
    jar_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(jar_path, "w") as zf:
        if mc_version == "1.8.9":
            zf.writestr("mcmod.info", json.dumps([{"modid": mod_id, "name": mod_id, "mcversion": "1.8.9", "version": version}]))
            zf.writestr("pack.mcmeta", json.dumps({"pack": {"pack_format": 1, "description": mod_id}}))
        else:
            zf.writestr(
                "fabric.mod.json",
                json.dumps({
                    "schemaVersion": 1,
                    "id": mod_id,
                    "version": version,
                    "name": mod_id,
                    "depends": {"minecraft": f"~{mc_version}", "fabric-api": "*"} if mod_id == "novaclient" else {},
                }),
            )
        if mod_id == "novaclient":
            zf.writestr("com/novaclient/core/BadlionApiManager.class", b"class")


MOCK_JVM_RUNNER = r"""
import os, signal, sys, time
from pathlib import Path

mode = os.environ.get("NOVA_SIM_MODE", "normal")
mc_ver = os.environ.get("NOVA_SIM_MC_VER", "1.8.9")
game_dir = Path(os.environ.get("NOVA_SIM_GAME_DIR", "."))
(game_dir / "logs").mkdir(parents=True, exist_ok=True)
(game_dir / "crash-reports").mkdir(parents=True, exist_ok=True)

print(f"[Client thread/INFO]: Setting user: {os.environ.get('NOVA_SIM_USER', 'NovaPlayer')}", flush=True)
print(f"[Client thread/INFO]: Starting simulated Minecraft {mc_ver} mode={mode}", flush=True)

if mode == "ignore_term":
    try:
        signal.signal(signal.SIGTERM, signal.SIG_IGN)
    except Exception:
        pass
    time.sleep(8.0)
    sys.exit(0)

if mode == "hold":
    time.sleep(float(os.environ.get("NOVA_SIM_HOLD_SEC", "2.5")))
    sys.exit(0)

if mode == "fabric_strip_options":
    opt = game_dir / "options.txt"
    if opt.is_file():
        raw = opt.read_text(encoding="latin-1", errors="replace")
        # Vanilla 1.21+ behavior when gamma > 1.0 or 1.8.9 pack is missing from its format
        if "gamma:1000.0" in raw:
            print("[Render thread/ERROR]: Error parsing option value 1000.0 for option Brightness", flush=True)
        out_lines = []
        seen_atk = False
        for ln in raw.splitlines():
            if ln.startswith("resourcePacks:"):
                out_lines.append('resourcePacks:["vanilla","fabric"]')
            elif ln.startswith("gamma:"):
                out_lines.append("gamma:1.0")
            elif ln.startswith("renderDistance:"):
                out_lines.append("renderDistance:14")
            elif ln.startswith("key_key.attack:"):
                out_lines.append("key_key.attack:key.mouse.left")
                seen_atk = True
            else:
                out_lines.append(ln)
        if not seen_atk:
            out_lines.append("key_key.attack:key.mouse.left")
        opt.write_text("\n".join(out_lines) + "\n", encoding="latin-1")
    (game_dir / "logs" / "latest.log").write_text(
        "[12:00:00] [Render thread/INFO]: Minecraft " + mc_ver + " loaded cleanly\n",
        encoding="utf-8",
    )
    sys.exit(0)

if mode == "mipmap_crash":
    (game_dir / "logs" / "latest.log").write_text(
        "[12:00:01] [Client thread/WARN]: Something's taking too long! 'root.tick' took 145.0 ms\n",
        encoding="utf-8",
    )
    (game_dir / "crash-reports" / f"crash-{int(time.time())}.txt").write_text(
        "Description: Generating mipmaps for frame\n"
        "java.lang.ArrayIndexOutOfBoundsException: 1\n"
        "at net.minecraft.client.renderer.texture.TextureUtil.func_147949_a(TextureUtil.java:77)\n",
        encoding="utf-8",
    )
    sys.exit(-1)

# normal quick session
(game_dir / "logs" / "latest.log").write_text(
    "[12:00:00] [Client thread/INFO]: Setting user: " + os.environ.get("NOVA_SIM_USER", "NovaPlayer") + "\n"
    "[12:00:05] [Client thread/INFO]: Stopping!\n",
    encoding="utf-8",
)
sys.exit(0)
"""


class WeekSoakSimulationTests(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name)
        self.game_dir = self.root / "game"
        self.launcher_dir = self.root / "launcher_data"
        self.appdata = self.root / "appdata"
        self.localappdata = self.root / "localappdata"
        self.legacy_root = self.appdata / ".tlauncher"
        self.dist_dir = self.root / "NovaClient-Dist"
        self.install_dir = self.localappdata / "Programs" / "NovaLauncher"

        for d in (
            self.game_dir,
            self.launcher_dir,
            self.legacy_root / "legacy" / "Minecraft",
            self.install_dir / "updates",
        ):
            d.mkdir(parents=True, exist_ok=True)

        # Save original module globals
        self._orig = {
            "SETTINGS_FILE": launcher_app.SETTINGS_FILE,
            "LOG_FILE": launcher_app.LOG_FILE,
            "LAUNCHER_DIR": launcher_app.LAUNCHER_DIR,
            "SESSION": launcher_app.SESSION,
            "REPORTS_DIR": post_session_optimizer.REPORTS_DIR,
            "LATEST_REPORT_FILE": post_session_optimizer.LATEST_REPORT_FILE,
            "KNOWN_GAME_DIRS": launcher_engine.KNOWN_GAME_DIRS,
            "NOVACLIENT_DIST_DIR": launcher_engine.NOVACLIENT_DIST_DIR,
            "ENGINE_APPDATA": launcher_engine.APPDATA,
            "ACC_APPDATA": account_manager.APPDATA,
            "BADLION2_ROOT": badlion2_runtime.BADLION2_ROOT,
            "UPDATE_INSTALL_DIR": update_manager.INSTALL_DIR,
            "UPDATE_DEFAULT_EXE": update_manager.DEFAULT_INSTALL_EXE,
            "DIST_MOD_DIR": mod_manager.NOVACLIENT_DIST_DIR,
            "build_launch_spec": launcher_engine.build_launch_spec,
            "badlion_build_launch_spec": badlion2_runtime.build_launch_spec,
            "badlion_find_existing_jar": badlion2_runtime.find_existing_jar,
            "is_active_user_session": update_manager.is_active_user_session,
            "is_novalauncher_exe_running": update_manager.is_novalauncher_exe_running,
            "_spawn_windows_self_updater": update_manager._spawn_windows_self_updater,
            "find_local_fabric_api": mod_manager._find_local_fabric_api,
            "is_mc_running": profile_manager._is_minecraft_running,
        }

        # Isolate module paths completely into temp directory
        launcher_app.LAUNCHER_DIR = self.launcher_dir
        launcher_app.SETTINGS_FILE = self.launcher_dir / "launcher_settings.json"
        launcher_app.LOG_FILE = self.launcher_dir / "launcher_runtime.log"
        post_session_optimizer.REPORTS_DIR = self.launcher_dir / "session_reports"
        post_session_optimizer.LATEST_REPORT_FILE = post_session_optimizer.REPORTS_DIR / "latest_report.json"
        launcher_engine.KNOWN_GAME_DIRS = [("sim", "Simulation GameDir", self.game_dir)]
        launcher_engine.NOVACLIENT_DIST_DIR = self.dist_dir
        mod_manager.NOVACLIENT_DIST_DIR = self.dist_dir
        launcher_engine.APPDATA = self.appdata
        account_manager.APPDATA = self.appdata
        badlion2_runtime.BADLION2_ROOT = self.appdata / ".novaclient" / "editions" / "badlion-2.0.0"
        update_manager.INSTALL_DIR = self.install_dir
        update_manager.DEFAULT_INSTALL_EXE = self.install_dir / "NovaLauncher.exe"

        # Isolate Windows process probes so real host processes never skew simulation
        profile_manager._is_minecraft_running = lambda: launcher_app.SESSION.is_running()
        update_manager.is_novalauncher_exe_running = lambda install_exe=None: False
        update_manager.is_active_user_session = (
            lambda install_exe=None, *, session_running=False: (
                bool(session_running or launcher_app.SESSION.is_running()),
                (["SimulatedMinecraft"] if (session_running or launcher_app.SESSION.is_running()) else []),
            )
        )
        self.spawned_updaters: list[tuple[str, str, str]] = []
        update_manager._spawn_windows_self_updater = lambda staged_exe, target_exe, meta_file: (
            self.spawned_updaters.append((str(staged_exe), str(target_exe), str(meta_file)))
        )

        # Fresh SessionManager preserving the real app on_exit hook behavior
        fresh_session = launcher_engine.GameSessionManager(
            on_exit_callback=launcher_app.SESSION.on_exit_callback
        )
        launcher_app.SESSION = fresh_session

        self.sim_mode = "normal"
        self.sim_hold_sec = 0.2
        self._build_world_fixtures()

        # Patch build_launch_spec / badlion2_runtime.build_launch_spec -> invokes real Python mock-JVM subprocess
        test_self = self

        def fake_launch_spec(game_dir, version_id, username="NovaPlayer", ram_mb=2048, **kwargs):
            ver_meta = next((v for v in launcher_engine.list_versions(game_dir) if v["id"] == version_id), None)
            mc_ver = ver_meta["mc_version"] if ver_meta else "1.8.9"
            loader = ver_meta["loader"] if ver_meta else "Forge"
            os.environ["NOVA_SIM_MODE"] = test_self.sim_mode
            os.environ["NOVA_SIM_MC_VER"] = mc_ver
            os.environ["NOVA_SIM_GAME_DIR"] = str(game_dir)
            os.environ["NOVA_SIM_USER"] = username
            os.environ["NOVA_SIM_HOLD_SEC"] = str(test_self.sim_hold_sec)
            cmd = [sys.executable, "-c", MOCK_JVM_RUNNER]
            return {
                "version_id": version_id,
                "mc_version": mc_ver,
                "loader": loader,
                "is_nova_target": True,
                "java": {"path": sys.executable, "major": 8 if mc_ver == "1.8.9" else 21},
                "cwd": str(game_dir),
                "username": username,
                "uuid": launcher_engine.offline_uuid(username),
                "classpath_count": 25,
                "natives_dir": str(game_dir / "natives"),
                "missing_libs": [],
                "command": cmd,
            }

        def fake_badlion_spec(game_dir, tag="v3.0.0", username="NovaPlayer", ram_mb=3584, **kwargs):
            os.environ["NOVA_SIM_MODE"] = test_self.sim_mode
            os.environ["NOVA_SIM_MC_VER"] = "1.8.9"
            os.environ["NOVA_SIM_GAME_DIR"] = str(game_dir)
            os.environ["NOVA_SIM_USER"] = username
            os.environ["NOVA_SIM_HOLD_SEC"] = str(test_self.sim_hold_sec)
            return {
                "version_id": f"Badlion 2.0.0 ({tag})",
                "mc_version": "1.8.9",
                "loader": "Badlion",
                "is_nova_target": False,
                "java": {"path": sys.executable, "major": 8},
                "cwd": str(game_dir),
                "username": username,
                "uuid": launcher_engine.offline_uuid(username),
                "classpath_count": 12,
                "natives_dir": str(game_dir / "natives"),
                "missing_libs": [],
                "command": [sys.executable, "-c", MOCK_JVM_RUNNER],
            }

        launcher_engine.build_launch_spec = fake_launch_spec
        badlion2_runtime.build_launch_spec = fake_badlion_spec
        self.badlion_jar_path = badlion2_runtime.get_jar_path("v3.0.0")
        badlion2_runtime.find_existing_jar = (
            lambda tag="v3.0.0": test_self.badlion_jar_path
            if tag == "v3.0.0" and test_self.badlion_jar_path.is_file()
            else None
        )

        # Seed local Fabric API cache so offline Fabric ensures succeed
        self.fabric_api_cache_12111 = self.root / "cache_jars" / "fabric-api-0.141.3+1.21.11.jar"
        self.fabric_api_cache_261 = self.root / "cache_jars" / "fabric-api-0.146.0+26.1.jar"
        self.fabric_api_cache_262 = self.root / "cache_jars" / "fabric-api-0.146.1+26.2.jar"
        _make_dummy_jar(self.fabric_api_cache_12111, mod_id="fabric-api", mc_version="1.21.11", version="0.141.3+1.21.11")
        _make_dummy_jar(self.fabric_api_cache_261, mod_id="fabric-api", mc_version="26.1", version="0.146.0+26.1")
        _make_dummy_jar(self.fabric_api_cache_262, mod_id="fabric-api", mc_version="26.2", version="0.146.1+26.2")

        def fake_find_local_fabric_api(gdir, mc_ver):
            if mc_ver == "1.21.11":
                return test_self.fabric_api_cache_12111
            if mc_ver == "26.1":
                return test_self.fabric_api_cache_261
            if mc_ver == "26.2":
                return test_self.fabric_api_cache_262
            return None

        mod_manager._find_local_fabric_api = fake_find_local_fabric_api

        self.client = TestClient(launcher_app.app)

    def tearDown(self):
        if launcher_app.SESSION.is_running():
            launcher_app.SESSION.stop()
            time.sleep(0.2)
        for k, v in self._orig.items():
            if k == "SETTINGS_FILE":
                launcher_app.SETTINGS_FILE = v
            elif k == "LOG_FILE":
                launcher_app.LOG_FILE = v
            elif k == "LAUNCHER_DIR":
                launcher_app.LAUNCHER_DIR = v
            elif k == "SESSION":
                launcher_app.SESSION = v
            elif k == "REPORTS_DIR":
                post_session_optimizer.REPORTS_DIR = v
            elif k == "LATEST_REPORT_FILE":
                post_session_optimizer.LATEST_REPORT_FILE = v
            elif k == "KNOWN_GAME_DIRS":
                launcher_engine.KNOWN_GAME_DIRS = v
            elif k == "NOVACLIENT_DIST_DIR":
                launcher_engine.NOVACLIENT_DIST_DIR = v
            elif k == "ENGINE_APPDATA":
                launcher_engine.APPDATA = v
            elif k == "ACC_APPDATA":
                account_manager.APPDATA = v
            elif k == "BADLION2_ROOT":
                badlion2_runtime.BADLION2_ROOT = v
            elif k == "UPDATE_INSTALL_DIR":
                update_manager.INSTALL_DIR = v
            elif k == "UPDATE_DEFAULT_EXE":
                update_manager.DEFAULT_INSTALL_EXE = v
            elif k == "DIST_MOD_DIR":
                mod_manager.NOVACLIENT_DIST_DIR = v
            elif k == "build_launch_spec":
                launcher_engine.build_launch_spec = v
            elif k == "badlion_build_launch_spec":
                badlion2_runtime.build_launch_spec = v
            elif k == "badlion_find_existing_jar":
                badlion2_runtime.find_existing_jar = v
            elif k == "is_active_user_session":
                update_manager.is_active_user_session = v
            elif k == "is_novalauncher_exe_running":
                update_manager.is_novalauncher_exe_running = v
            elif k == "_spawn_windows_self_updater":
                update_manager._spawn_windows_self_updater = v
            elif k == "find_local_fabric_api":
                mod_manager._find_local_fabric_api = v
            elif k == "is_mc_running":
                profile_manager._is_minecraft_running = v
        os.environ.pop("NOVA_SIM_MODE", None)
        os.environ.pop("NOVA_SIM_MC_VER", None)
        os.environ.pop("NOVA_SIM_GAME_DIR", None)
        os.environ.pop("NOVA_SIM_USER", None)
        os.environ.pop("NOVA_SIM_HOLD_SEC", None)
        self._tmp.cleanup()

    def _build_world_fixtures(self):
        # Version JSONs
        versions_cfg = {
            "Forge 1.8.9": {"id": "Forge 1.8.9", "inheritsFrom": "1.8.9", "mainClass": "net.minecraft.launchwrapper.Launch"},
            "Fabric 1.21.11": {"id": "Fabric 1.21.11", "inheritsFrom": "1.21.11", "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient"},
            "Fabric 26.1": {"id": "Fabric 26.1", "inheritsFrom": "26.1", "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient"},
            "Fabric 26.2": {"id": "Fabric 26.2", "inheritsFrom": "26.2", "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient"},
        }
        for vid, data in versions_cfg.items():
            vdir = self.game_dir / "versions" / vid
            vdir.mkdir(parents=True, exist_ok=True)
            (vdir / f"{vid}.json").write_text(json.dumps(data), encoding="utf-8")

        # Dist JARs + Live mods
        for mc_ver, (sub, jname) in mod_manager.DIST_TARGETS.items():
            dist_jar = self.dist_dir / sub / jname
            _make_dummy_jar(dist_jar, mod_id="novaclient", mc_version=mc_ver, version="1.0.0")
            live_jar = self.game_dir / "mods" / mc_ver / jname
            live_jar.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(dist_jar, live_jar)

        _make_dummy_jar(self.game_dir / "mods" / "1.8.9" / "OptiFine_1.8.9_HD_U_M5.jar", mod_id="optifine", mc_version="1.8.9")

        # Legacy accounts & Forge cache
        (self.legacy_root / "legacy.properties").write_text("login.account=LegacyPro\nlogin.account.type=plain\n", encoding="utf-8")
        (self.game_dir / "tlauncher_profiles.json").write_text(
            json.dumps({"userSet": {"selected": {"username": "LegacyPro", "type": "plain"}, "list": [{"username": "LegacyPro"}, {"username": "AltLegacy", "elySkins": True}]}}),
            encoding="utf-8",
        )
        (self.game_dir / "usernamecache.json").write_text(json.dumps({"uuid1": "ForgeBuddy"}), encoding="utf-8")

        # Resource packs + 1.8.9 configs with 0xA7 section code & fullbright gamma:1000.0
        _make_valid_pack_zip(self.game_dir / "resourcepacks" / "1.8.9" / "! Galaxy.zip", pack_format=1)
        shutil.copy2(
            self.game_dir / "resourcepacks" / "1.8.9" / "! Galaxy.zip",
            self.game_dir / "resourcepacks" / "! §4Galaxy.zip",
        )
        (self.game_dir / "options.txt").write_bytes(
            b'resourcePacks:["! \xa74Galaxy.zip"]\ngamma:1000.0\nrenderDistance:8\nkey_key.attack:-100\nmipmapLevels:0\nsnooperEnabled:true\n'
        )
        (self.game_dir / "optionsof.txt").write_text("ofFastRender:false\nofRenderRegions:false\nofClouds:3\n", encoding="latin-1")
        (self.game_dir / "config").mkdir(parents=True, exist_ok=True)
        (self.game_dir / "config" / "forge.cfg").write_text("general {\n    B:alwaysSetupTerrainOffThread=false\n}\n", encoding="latin-1")

        # User 3D Cosmetics & HUD that must never be lost over 7 days
        profile_manager.write_config(
            self.game_dir,
            {
                "preset": "BALANCED_PVP",
                "modules": {
                    "cosmetic_wings": {"enabled": True, "settings": {"style": "Thiên Thần", "color": -340971}},
                    "cosmetic_cape": {"enabled": True, "settings": {"style": "Nova Galaxy"}},
                    "hud_coords": {"enabled": True, "settings": {"x": 12, "y": 24}},
                    "memory_fix": {"enabled": False, "settings": {}},
                },
            },
        )

    def _wait_session_idle(self, timeout: float = 5.0) -> None:
        if not launcher_app.SESSION.wait_idle(timeout=timeout):
            self.fail("Simulated Minecraft process failed to exit within timeout")

    def test_seven_day_continuous_operation_and_fault_simulation(self):
        # ------------------------------------------------------------------
        # PRE-BOOT / RECOVERY CHECK: corrupt 0-byte JSON survival
        # ------------------------------------------------------------------
        with self.subTest(phase="Day0_BootRecovery"):
            launcher_app.SETTINGS_FILE.write_text("", encoding="utf-8")
            (self.game_dir / "config" / "novaclient" / "active_packs.json").write_text("{corrupt", encoding="utf-8")
            post_session_optimizer.REPORTS_DIR.mkdir(parents=True, exist_ok=True)
            post_session_optimizer.LATEST_REPORT_FILE.write_text("{truncated", encoding="utf-8")
            (self.install_dir / "updates" / "pending_launcher_update.json").write_text("{bad", encoding="utf-8")

            st0 = self.client.get("/api/state")
            self.assertEqual(st0.status_code, 200, f"Boot /api/state failed on corrupt JSONs: {st0.text}")
            latest0 = self.client.get("/api/post-session/latest")
            self.assertEqual(latest0.status_code, 200, f"/api/post-session/latest crashed on corrupt JSON: {latest0.text}")

        # Configure active game_dir and initial 1.8.9 profile
        self.assertEqual(
            self.client.post("/api/settings", json={"game_dir": str(self.game_dir), "username": "LegacyPro"}).status_code,
            200,
        )

        # ------------------------------------------------------------------
        # DAY 1 (Mon): Legacy discovery, 3 normal 1.8.9 sessions, cosmetic + 0xA7 safety
        # ------------------------------------------------------------------
        with self.subTest(phase="Day1_Mon_LegacyAndNormalSessions"):
            accs_d1 = self.client.get("/api/accounts").json()["accounts"]
            names_d1 = {a["username"] for a in accs_d1}
            self.assertTrue({"LegacyPro", "AltLegacy", "ForgeBuddy"}.issubset(names_d1), names_d1)

            self.sim_mode = "normal"
            for _ in range(3):
                res = self.client.post("/api/launch", json={"selected_version": "Forge 1.8.9", "update_action": "skip"})
                self.assertEqual(res.status_code, 200, res.text)
                self._wait_session_idle()

            self.assertIn(b"\xa74Galaxy.zip", (self.game_dir / "options.txt").read_bytes())
            cfg_d1 = profile_manager.read_config(self.game_dir)
            self.assertEqual(cfg_d1["modules"]["cosmetic_wings"]["settings"]["style"], "Thiên Thần")
            self.assertTrue(cfg_d1["modules"]["hud_coords"]["enabled"])

        # ------------------------------------------------------------------
        # DAY 2 (Tue): Account switching + 10-thread concurrent settings/API storm
        # ------------------------------------------------------------------
        with self.subTest(phase="Day2_Tue_AccountsAndConcurrency"):
            for u in ("PvPGodVN", "Alt_2026", "BedwarsKing", "Clutcher_01"):
                r = self.client.post("/api/accounts/add", json={"username": u, "select": True})
                self.assertEqual(r.status_code, 200, r.text)
            self.assertEqual(self.client.post("/api/accounts/add", json={"username": "bad space!"}).status_code, 400)
            self.assertEqual(self.client.post("/api/accounts/remove", json={"username": "Clutcher_01"}).status_code, 200)
            self.assertEqual(self.client.post("/api/accounts/select", json={"username": "PvPGodVN"}).status_code, 200)

            errors: list[str] = []

            def concurrent_worker(idx: int):
                c = TestClient(launcher_app.app)
                for j in range(4):
                    try:
                        if (idx + j) % 3 == 0:
                            resp = c.post("/api/settings", json={"ram_mb": 2048 + ((idx + j) % 3) * 512})
                        elif (idx + j) % 3 == 1:
                            resp = c.post("/api/accounts/select", json={"username": "PvPGodVN" if idx % 2 == 0 else "Alt_2026"})
                        else:
                            resp = c.get("/api/state")
                        if resp.status_code >= 500:
                            errors.append(f"HTTP {resp.status_code}: {resp.text}")
                    except Exception as exc:
                        errors.append(f"Exception: {exc!r}")

            with ThreadPoolExecutor(max_workers=10) as pool:
                futs = [pool.submit(concurrent_worker, i) for i in range(10)]
                for f in futs:
                    f.result()
            self.assertEqual(errors, [], f"Concurrent Day 2 errors: {errors}")
            loaded_after_storm = json.loads(launcher_app.SETTINGS_FILE.read_text(encoding="utf-8"))
            self.assertEqual(loaded_after_storm["game_dir"], str(self.game_dir))

        # ------------------------------------------------------------------
        # DAY 3 (Wed): Version hopping 1.8.9 <-> Fabric 1.21.11 (fabric-api + options/gamma/pack safety!)
        # ------------------------------------------------------------------
        with self.subTest(phase="Day3_Wed_CrossVersionHop"):
            self.sim_mode = "fabric_strip_options"
            r_hop = self.client.post("/api/launch", json={"selected_version": "Fabric 1.21.11", "update_action": "skip"})
            self.assertEqual(r_hop.status_code, 200, r_hop.text)
            self._wait_session_idle()

            mods_12111 = [p.name for p in (self.game_dir / "mods" / "1.21.11").glob("*.jar")]
            self.assertTrue(any("fabric-api" in m.lower() for m in mods_12111), f"Missing auto-installed fabric-api: {mods_12111}")

            logs_d3 = "\n".join(self.client.get("/api/logs").json().get("logs", []))
            self.assertNotIn("Error parsing option value 1000.0", logs_d3, "1.8.9 gamma:1000.0 leaked into 1.21.11 options.txt!")

            self.sim_mode = "normal"
            r_back = self.client.post("/api/launch", json={"selected_version": "Forge 1.8.9", "update_action": "skip"})
            self.assertEqual(r_back.status_code, 200, r_back.text)
            self._wait_session_idle()
            opt_back_raw = (self.game_dir / "options.txt").read_bytes()
            self.assertIn(b"\xa74Galaxy.zip", opt_back_raw, f"Failed to restore 1.8.9 0xA7 pack: {opt_back_raw!r}")
            self.assertIn(b"gamma:1000.0", opt_back_raw, f"Failed to restore 1.8.9 fullbright gamma: {opt_back_raw!r}")
            self.assertIn(b"key_key.attack:-100", opt_back_raw, f"Failed to restore LWJGL 2 integer keybind: {opt_back_raw!r}")
            self.assertNotIn(b"key.mouse.left", opt_back_raw, f"LWJGL 3 string key leaked into 1.8.9 options.txt: {opt_back_raw!r}")
            self.assertIn(b"renderDistance:8", opt_back_raw, f"Failed to restore 1.8.9 renderDistance:8: {opt_back_raw!r}")

        # ------------------------------------------------------------------
        # DAY 4 (Thu): Badlion 2.0.0 runtime, policy bridge
        # ------------------------------------------------------------------
        with self.subTest(phase="Day4_Thu_BadlionRuntimeAndPolicy"):
            badlion_jar = badlion2_runtime.get_jar_path("v3.0.0")
            badlion_jar.parent.mkdir(parents=True, exist_ok=True)
            with zipfile.ZipFile(badlion_jar, "w") as zf:
                zf.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n")

            self.assertEqual(
                self.client.post("/api/settings", json={"client_edition": "badlion", "badlion_release": "v3.0.0", "ram_mb": 2048}).status_code,
                200,
            )
            r_bl = self.client.post("/api/launch", json={"client_edition": "badlion", "badlion_release": "v3.0.0"})
            self.assertEqual(r_bl.status_code, 200, r_bl.text)
            self.assertFalse(r_bl.json().get("downloading"), r_bl.text)
            self.assertTrue(r_bl.json().get("pid"), r_bl.text)
            self._wait_session_idle()

            pol = self.client.post("/api/badlion/generate", json={"clicksPerSecondLimit": 14, "disabledMods": ["ToggleSneak"], "save_preview": True})
            self.assertEqual(pol.status_code, 200)
            self.assertTrue(badlion_api.read_live_policy(self.game_dir)["active"])
            self.assertEqual(self.client.post("/api/badlion/clear").status_code, 200)
            self.assertFalse(badlion_api.read_live_policy(self.game_dir)["active"])

        self.client.post("/api/settings", json={"client_edition": "nova", "selected_version": "Forge 1.8.9"})

        # ------------------------------------------------------------------
        # DAY 5 (Fri): Live process guard (race, double-launch, mods, updates) + hung stop()
        # ------------------------------------------------------------------
        with self.subTest(phase="Day5_Fri_LiveSessionGuardsAndUpdates"):
            new_dist_189 = self.dist_dir / "1.8.9-Forge" / "NovaClient-1.8.9-1.0.0.jar"
            _make_dummy_jar(new_dist_189, mod_id="novaclient", mc_version="1.8.9", version="1.0.1-day5")
            dummy_built_exe = self.root / "NovaLauncher_new.exe"
            dummy_built_exe.write_bytes(b"MZ_NEW_EXE_PAYLOAD_DAY5")
            update_manager.stage_launcher_update(dummy_built_exe, install_exe=self.install_dir / "NovaLauncher.exe", notes="Day 5 hotfix")

            self.sim_mode = "ignore_term"
            self.sim_hold_sec = 0.8
            try:
                # Race test: 2 threads simultaneously pressing Play
                with ThreadPoolExecutor(max_workers=2) as pool:
                    f1 = pool.submit(TestClient(launcher_app.app).post, "/api/launch", json={"selected_version": "Forge 1.8.9", "update_action": "skip"})
                    f2 = pool.submit(TestClient(launcher_app.app).post, "/api/launch", json={"selected_version": "Forge 1.8.9", "update_action": "skip"})
                    r_race = [f1.result(), f2.result()]
                codes = sorted(r.status_code for r in r_race)
                self.assertEqual(codes, [200, 409], f"Concurrent double-launch race failed: {[(r.status_code, r.text) for r in r_race]}")

                time.sleep(0.25)
                self.assertTrue(launcher_app.SESSION.is_running())

                # Double-launch another version while running MUST return 409 without mutating settings
                r_dbl = self.client.post("/api/launch", json={"selected_version": "Fabric 1.21.11", "update_action": "skip"})
                self.assertEqual(r_dbl.status_code, 409, f"Expected 409 on double launch while running, got {r_dbl.status_code}: {r_dbl.text}")
                self.assertEqual(launcher_app.load_settings()["selected_version"], "Forge 1.8.9", "Double launch mutated selected_version while game running!")

                # Staged updates apply MUST defer with 409
                r_upd_blk = self.client.post("/api/updates/apply", json={"confirmed": True, "spawn_restart": True})
                self.assertEqual(r_upd_blk.status_code, 409, r_upd_blk.text)

                # Mod toggle while running MUST return 409
                r_tog_blk = self.client.post("/api/mods/toggle", json={"folder": "1.8.9", "filename": "OptiFine_1.8.9_HD_U_M5.jar"})
                self.assertEqual(r_tog_blk.status_code, 409, f"Mod toggle allowed while game running: {r_tog_blk.status_code}")

                t0_stop = time.time()
                r_stop = self.client.post("/api/stop")
                self.assertEqual(r_stop.status_code, 200)
                self._wait_session_idle(timeout=4.5)
                self.assertLess(time.time() - t0_stop, 4.5, "stop() hung on SIGTERM-ignoring child process!")

                # Non-frozen mode copies staged EXE directly to target_exe and clears staged payload
                r_upd_ok = self.client.post("/api/updates/apply", json={"confirmed": True, "spawn_restart": True})
                self.assertEqual(r_upd_ok.status_code, 200, r_upd_ok.text)
                self.assertTrue(r_upd_ok.json().get("launcher_updated"), r_upd_ok.text)
                self.assertEqual((self.install_dir / "NovaLauncher.exe").read_bytes(), b"MZ_NEW_EXE_PAYLOAD_DAY5")

                # Frozen EXE mode triggers Windows self-updater script cleanly
                dummy_frozen_exe = self.root / "NovaLauncher_frozen.exe"
                dummy_frozen_exe.write_bytes(b"MZ_FROZEN_STAGE_DAY5")
                update_manager.stage_launcher_update(dummy_frozen_exe, install_exe=self.install_dir / "NovaLauncher.exe", notes="Day 5 frozen test")
                orig_frozen = getattr(sys, "frozen", False)
                sys.frozen = True
                try:
                    res_frz = update_manager.apply_confirmed_updates(
                        self.game_dir,
                        confirmed=True,
                        apply_mods=False,
                        apply_launcher=True,
                        check_running=False,
                        install_exe=self.install_dir / "NovaLauncher.exe",
                        spawn_restart=True,
                    )
                    self.assertTrue(res_frz["ok"] and res_frz["launcher_restarting"], res_frz)
                    self.assertEqual(len(self.spawned_updaters), 1)
                finally:
                    if not orig_frozen:
                        delattr(sys, "frozen")
                    else:
                        sys.frozen = orig_frozen
                    update_manager.clear_staged_launcher_update(install_exe=self.install_dir / "NovaLauncher.exe")
            finally:
                if launcher_app.SESSION.is_running():
                    proc = launcher_app.SESSION.process
                    launcher_app.SESSION.stop()
                    if proc:
                        try:
                            proc.kill()
                            proc.wait(timeout=2)
                        except Exception:
                            pass
                    self._wait_session_idle(timeout=3.0)

        # ------------------------------------------------------------------
        # DAY 6 (Sat): Fault & Chaos Injection (CP850 ZIP, broken .mcmeta, mipmap crash, traversal/bad upload)
        # ------------------------------------------------------------------
        with self.subTest(phase="Day6_Sat_FaultInjectionAndUploadSecurity"):
            bad_zip = self.game_dir / "resourcepacks" / "1.8.9" / "FaultPack.zip"
            _make_non_utf8_zip(bad_zip)
            broken_mcmeta_zip = self.game_dir / "resourcepacks" / "1.8.9" / "BrokenMetaSky.zip"
            _make_valid_pack_zip(broken_mcmeta_zip, broken_mcmeta=True, missing_cloud3=True)
            # Also copy BrokenMetaSky.zip into root and make it active so post-session CustomSky & mcmeta repair triggers
            shutil.copy2(broken_mcmeta_zip, self.game_dir / "resourcepacks" / "BrokenMetaSky.zip")
            profile_manager._update_kv_file(
                self.game_dir / "options.txt",
                {"resourcePacks": '["! \xa74Galaxy.zip","BrokenMetaSky.zip"]'},
                ":",
            )

            r_trav = self.client.post(
                "/api/mods/upload",
                data={"folder": "../../outside", "mode": "selected"},
                files={"file": ("evil.jar", b"bad", "application/java-archive")},
            )
            self.assertEqual(r_trav.status_code, 400, f"Path traversal accepted in /api/mods/upload! {r_trav.status_code}")
            self.assertFalse((self.root / "outside" / "evil.jar").exists())

            (self.game_dir / "optionsof.txt").write_text("ofFastRender:true\nofMipmapType:2\n", encoding="latin-1")
            self.sim_mode = "mipmap_crash"
            self.client.post("/api/launch", json={"selected_version": "Forge 1.8.9", "update_action": "skip"})
            self._wait_session_idle()

            # Auto post-session optimizer runs on exit and should already have repaired both packs + optionsof.txt
            health_after = pack_manager.check_resource_packs_health(self.game_dir)
            self.assertEqual(health_after["malformed_zips"], [], f"Post-session exit failed to fix CP850 zip: {health_after}")
            self.assertEqual(health_after["missing_sky"], [], f"Post-session exit failed to fix missing CustomSky: {health_after}")
            self.assertEqual(health_after["bad_mcmeta"], [], f"Post-session exit failed to fix .png.mcmeta: {health_after}")
            of_fixed = (self.game_dir / "optionsof.txt").read_text(encoding="latin-1")
            self.assertIn("ofFastRender:false", of_fixed)
            self.assertIn("ofMipmapType:0", of_fixed)

            # Verify Modrinth .jar.part -> .jar validation works end-to-end offline (catches regression of .jar.part bug)
            import urllib.request as _ur
            fake_dl_buf = io.BytesIO()
            with zipfile.ZipFile(fake_dl_buf, "w") as zf:
                zf.writestr("fabric.mod.json", json.dumps({"schemaVersion": 1, "id": "fabric-api", "version": "0.146.1+26.2", "depends": {"minecraft": "~26.2"}}))
            fake_dl_bytes = fake_dl_buf.getvalue()
            orig_urlopen = _ur.urlopen
            mod_manager._MODRINTH_MISS_CACHE.clear()

            class _FakeResp:
                def __init__(self, data: bytes):
                    self._bio = io.BytesIO(data)
                def read(self, n: int = -1):
                    return self._bio.read(n)
                def __enter__(self):
                    return self
                def __exit__(self, *args):
                    return False

            def fake_urlopen(req, timeout=15):
                url = req.full_url if hasattr(req, "full_url") else str(req)
                if "api.modrinth.com" in url:
                    meta = [{"files": [{"primary": True, "filename": "fabric-api-0.146.1+26.2.jar", "url": "https://cdn.modrinth.com/fake.jar"}]}]
                    return _FakeResp(json.dumps(meta).encode("utf-8"))
                return _FakeResp(fake_dl_bytes)

            _ur.urlopen = fake_urlopen
            try:
                dl_res = mod_manager._download_fabric_api_from_modrinth("26.2", self.root / "dl_test")
                self.assertIsNotNone(dl_res, "_download_fabric_api_from_modrinth rejected its own .jar.part file!")
                self.assertTrue(dl_res.is_file() and dl_res.name == "fabric-api-0.146.1+26.2.jar")
            finally:
                _ur.urlopen = orig_urlopen
                mod_manager._MODRINTH_MISS_CACHE.clear()

            r_missing_mod = self.client.post("/api/mods/toggle", json={"folder": "1.8.9", "filename": "NonExistent.jar"})
            self.assertIn(r_missing_mod.status_code, (400, 404), f"Missing mod returned {r_missing_mod.status_code}")

        # ------------------------------------------------------------------
        # DAY 7 (Sun): 7-Day High-Volume Soak Retention, Log Rotation, Zero Leaks
        # ------------------------------------------------------------------
        with self.subTest(phase="Day7_Sun_SoakRetentionAndRotation"):
            self.sim_mode = "normal"
            for i in range(45):
                r = post_session_optimizer.run_post_session_audit(
                    self.game_dir,
                    version_id="Forge 1.8.9",
                    exit_code=0,
                    apply_fixes=True,
                    check_running=False,
                    persist_report=True,
                )
                self.assertEqual(r["version_id"], "Forge 1.8.9")
                if hasattr(launcher_app, "_write_runtime_log"):
                    launcher_app._write_runtime_log("X" * 75_000 + f" session={i}\n")
                else:
                    with open(launcher_app.LOG_FILE, "a", encoding="utf-8") as lf:
                        lf.write("X" * 75_000 + f" session={i}\n")

            for j in range(38):
                f_old = post_session_optimizer.REPORTS_DIR / f"session_202611{(j % 7) + 10:02d}_1200{j:02d}.json"
                f_old.write_text('{"ok": true}', encoding="utf-8")
            post_session_optimizer.run_post_session_audit(
                self.game_dir, version_id="Forge 1.8.9", exit_code=0, apply_fixes=True, check_running=False, persist_report=True
            )

            session_reports = list(post_session_optimizer.REPORTS_DIR.glob("session_*.json"))
            self.assertLessEqual(
                len(session_reports),
                25,
                f"Unbounded session_*.json accumulation after 7 days: {len(session_reports)} files!",
            )

            if launcher_app.LOG_FILE.is_file():
                self.assertLessEqual(
                    launcher_app.LOG_FILE.stat().st_size,
                    2_600_000,
                    f"Unbounded launcher_runtime.log growth: {launcher_app.LOG_FILE.stat().st_size} bytes!",
                )

            tmp_leftovers = list(self.game_dir.rglob("*_tmp_upload*")) + list(self.launcher_dir.rglob("*.tmp"))
            self.assertEqual(tmp_leftovers, [], f"Orphan temp artifacts left behind: {tmp_leftovers}")

            final_cfg = profile_manager.read_config(self.game_dir)
            self.assertEqual(final_cfg["modules"]["cosmetic_wings"]["settings"]["style"], "Thiên Thần")
            self.assertTrue(final_cfg["modules"]["hud_coords"]["enabled"])

            t_api = time.time()
            final_state = self.client.get("/api/state")
            self.assertEqual(final_state.status_code, 200)
            self.assertLess(time.time() - t_api, 1.0)


if __name__ == "__main__":
    unittest.main()
