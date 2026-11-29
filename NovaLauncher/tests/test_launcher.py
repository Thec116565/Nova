"""Verification tests for NovaLauncher backend, launch specs, mod sync, and BadlionClientModAPI."""

from __future__ import annotations

import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
import zipfile

LAUNCHER_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(LAUNCHER_DIR))

import app as launcher_app  # noqa: E402
import badlion_api  # noqa: E402
import launcher_engine  # noqa: E402
import mod_manager  # noqa: E402
import pack_manager  # noqa: E402
import profile_manager  # noqa: E402
from starlette.testclient import TestClient  # noqa: E402


class NovaLauncherTests(unittest.TestCase):
    def test_offline_uuid_deterministic(self):
        u1 = launcher_engine.offline_uuid("Steve")
        u2 = launcher_engine.offline_uuid("Steve")
        self.assertEqual(u1, u2)
        self.assertEqual(len(u1), 36)
        # Version 3 nibble
        self.assertEqual(u1[14], "3")

    def test_java_runtimes_discovered(self):
        runtimes = launcher_engine.find_java_runtimes()
        majors = {r["major"] for r in runtimes}
        self.assertIn(8, majors, f"Expected Java 8 runtime, got {majors}")
        self.assertTrue(any(m >= 21 for m in majors), f"Expected Java >=21 runtime, got {majors}")

    def test_dry_run_all_core_versions_if_installed(self):
        tl = Path(os.environ.get("APPDATA", "")) / ".tlauncher" / "legacy" / "Minecraft" / "game"
        if not (tl / "versions").is_dir():
            self.skipTest("Local TLauncher game directory not present")

        targets = [
            ("Forge 1.8.9", 8, "Forge"),
            ("Fabric 1.21.11", 21, "Fabric"),
            ("Fabric 26.1", 25, "Fabric"),
            ("Fabric 26.2", 25, "Fabric"),
        ]
        for ver_id, expect_java, expect_loader in targets:
            if not (tl / "versions" / ver_id / f"{ver_id}.json").is_file() or not launcher_engine.load_merged_version_json(tl, ver_id):
                continue
            spec = launcher_engine.build_launch_spec(tl, ver_id, username="TestPlayer", ram_mb=2048, allow_download=False)
            self.assertEqual(spec["loader"], expect_loader)
            self.assertEqual(spec["java"]["major"], expect_java)
            self.assertEqual(spec["missing_libs"], [], f"Missing libs for {ver_id}: {spec['missing_libs']}")
            self.assertGreater(spec["classpath_count"], 20)
            if expect_loader == "Fabric":
                self.assertTrue(any(a.startswith("-Dfabric.modsFolder=") for a in spec["command"]))
            self.assertIn("-XX:+ExplicitGCInvokesConcurrent", spec["command"])
            self.assertIn("-Xms512M", spec["command"])
            self.assertIn("-Xmx2048M", spec["command"])

    def test_pick_best_java_rejects_incompatible_override_and_fallback(self):
        runtimes = launcher_engine.find_java_runtimes()
        java8 = next(r for r in runtimes if r["major"] == 8)
        chosen_21 = launcher_engine.pick_best_java(runtimes, 21, override_path=java8["path"])
        self.assertIsNotNone(chosen_21)
        self.assertGreaterEqual(chosen_21["major"], 21)
        self.assertIsNone(launcher_engine.pick_best_java([java8], 21))

    def test_smooth_lobby_189_configs(self):
        with tempfile.TemporaryDirectory() as tmp:
            gdir = Path(tmp)
            (gdir / "config").mkdir()
            (gdir / "config" / "forge.cfg").write_text("general {\n    B:alwaysSetupTerrainOffThread=false\n    B:disableVersionCheck=false\n}\n", encoding="latin-1")
            (gdir / "optionsof.txt").write_text("ofRenderRegions:false\nofFastMath:false\n", encoding="latin-1")
            (gdir / "options.txt").write_bytes(b'resourcePacks:["! \xa74Mashiko.zip"]\nsnooperEnabled:true\nrealmsNotifications:true\n')
            changes = launcher_engine.apply_smooth_lobby_189_configs(gdir)
            self.assertEqual(len(changes), 3)
            self.assertIn("B:alwaysSetupTerrainOffThread=true", (gdir / "config" / "forge.cfg").read_text(encoding="latin-1"))
            self.assertIn("ofRenderRegions:true", (gdir / "optionsof.txt").read_text(encoding="latin-1"))
            opt_raw = (gdir / "options.txt").read_bytes()
            self.assertIn(b"\xa74Mashiko.zip", opt_raw)
            self.assertIn(b"snooperEnabled:false", opt_raw)

    def test_novaclient_dist_jars_have_badlion_and_no_mixin_gui_ingame(self):
        for mc_ver, (dist_sub, jar_name) in mod_manager.DIST_TARGETS.items():
            jar = launcher_engine.NOVACLIENT_DIST_DIR / dist_sub / jar_name
            self.assertTrue(jar.is_file(), f"Missing dist jar: {jar}")
            with zipfile.ZipFile(jar, "r") as zf:
                names = set(zf.namelist())
                self.assertIn("com/novaclient/core/BadlionApiManager.class", names, f"Missing BadlionApiManager in {jar}")
                if mc_ver == "1.8.9":
                    self.assertNotIn("com/novaclient/mixin/MixinGuiIngame.class", names)
                    self.assertIn("com/novaclient/modules/ui/GuiScaleModule.class", names)
                    self.assertIn("com/novaclient/modules/ui/GuiScaleHandler.class", names)
                    self.assertIn("com/novaclient/mixin/MixinGui.class", names)
                    self.assertIn("com/novaclient/mixin/MixinGuiIngameForge.class", names)
                    self.assertIn("com/novaclient/mixin/MixinRenderHelper.class", names)
                    self.assertIn("com/novaclient/mixin/MixinGuiScreen.class", names)
                    self.assertNotIn(b"AccessorResourcePackEntry", zf.read("com/novaclient/mixin/MixinGuiScreenResourcePacks.class"))

    def test_badlion_config_builder_and_profile_import(self):
        with tempfile.TemporaryDirectory() as tmp:
            gdir = Path(tmp)
            cfg = badlion_api.build_server_config({
                "clicksPerSecondLimit": 12,
                "clicksPerSecondLimitRight": 20,
                "disabledMods": ["Perspective", "TNT Time"],
                "blockInventorySneak": True,
                "blockBiome": True,
                "forceRemoveHitDelay": True,
            })
            self.assertEqual(cfg["clicksPerSecondLimit"], 12)
            self.assertTrue(cfg["modsDisallowed"]["Perspective"]["disabled"])
            self.assertTrue(cfg["modsDisallowed"]["ToggleSneak"]["extra_data"]["inventorySneak"]["disabled"])
            self.assertTrue(cfg["modsDisallowed"]["Animations"]["extra_data"]["removeHitDelay"]["forced"])

            saved = badlion_api.save_test_policy(gdir, cfg)
            self.assertTrue(saved.is_file())
            live = badlion_api.read_live_policy(gdir)
            self.assertTrue(live["active"])
            self.assertIn("freelook", live["lockedModules"])
            self.assertTrue(live["toggleSneakLocked"])
            self.assertTrue(live["hitDelayForced"])

            # Badlion profile zip import
            zip_bytes_path = gdir / "sample_blc.zip"
            with zipfile.ZipFile(zip_bytes_path, "w") as zf:
                zf.writestr("info.json", json.dumps({"name": "UnitTest BLC", "description": "Test profile"}))
                zf.writestr("data.json", json.dumps({"betterframesConfig": {"fpsBoost": True}, "showFPS": {"enabled": True}}))

            imported = profile_manager.import_profile_bytes(gdir, "sample_blc.zip", zip_bytes_path.read_bytes())
            self.assertEqual(imported["name"], "UnitTest BLC")
            profs = profile_manager.list_profiles(gdir)
            self.assertEqual(len(profs["profiles"]), 1)

    def test_starlette_api_endpoints(self):
        client = TestClient(launcher_app.app)
        r = client.get("/")
        self.assertEqual(r.status_code, 200)
        self.assertIn("NOVALAUNCHER", r.text)

        st = client.get("/api/state")
        self.assertEqual(st.status_code, 200)
        data = st.json()
        self.assertIn("versions", data)
        self.assertIn("nova_sync", data)
        self.assertIn("badlion_catalog", data)

        packs = client.get("/api/packs")
        self.assertEqual(packs.status_code, 200)
        self.assertIn("bundled", packs.json())

        blc = client.post("/api/badlion/generate", json={
            "clicksPerSecondLimit": 10,
            "clicksPerSecondLimitRight": 15,
            "disabledMods": ["Zoom"],
            "blockInventorySneak": True,
            "save_preview": False,
        })
        self.assertEqual(blc.status_code, 200)
        self.assertEqual(blc.json()["config"]["clicksPerSecondLimit"], 10)

    def test_hardware_profile_generation_and_optifine_tuning(self):
        with tempfile.TemporaryDirectory() as tmp:
            gdir = Path(tmp)
            (gdir / "optionsof.txt").write_text("ofRenderRegions:false\nofFastMath:false\nofDynamicLights:3\nofFastRender:false\n", encoding="utf-8")
            (gdir / "options.txt").write_text("renderDistance:6\nuseVbo:false\nenableVsync:true\n", encoding="utf-8")
            (gdir / "config").mkdir(parents=True, exist_ok=True)
            (gdir / "config" / "forge.cfg").write_text("client {\n    B:alwaysSetupTerrainOffThread=false\n}\ngeneral {\n    B:disableVersionCheck=false\n}\n", encoding="utf-8")
            fake_specs = {
                "cpu_name": "Intel(R) Core(TM) i5-14450HX",
                "cores": 10,
                "threads": 16,
                "gpu_name": "NVIDIA GeForce RTX 5050 Laptop GPU",
                "width": 1920,
                "height": 1200,
                "refresh_hz": 165,
                "ram_gb": 16,
                "ram_channels": 1,
                "ram_speed_mhz": 5600,
                "has_discrete_gpu": True,
            }
            res = profile_manager.generate_and_apply_hardware_profile(gdir, specs=fake_specs, check_running=False)
            self.assertEqual(res["file"], "toi_uu_may_rtx_5050.json")
            self.assertEqual(res["recommended_ram_mb"], 2048)
            self.assertTrue(res["applied_video_files"])
            prof_file = gdir / "config" / "novaclient" / "profiles" / res["file"]
            self.assertTrue(prof_file.is_file())
            prof_json = json.loads(prof_file.read_text(encoding="utf-8"))
            self.assertFalse(prof_json["modules"]["no_glint"]["enabled"])
            self.assertEqual(prof_json["videoSettings"]["maxRenderDistance"], 8)
            of_text = (gdir / "optionsof.txt").read_text(encoding="utf-8")
            self.assertIn("ofRenderRegions:true", of_text)
            self.assertIn("ofFastRender:false", of_text)
            self.assertIn("ofDynamicLights:0", of_text)
            forge_text = (gdir / "config" / "forge.cfg").read_text(encoding="utf-8")
            self.assertIn("B:alwaysSetupTerrainOffThread=true", forge_text)
            self.assertIn("B:disableVersionCheck=true", forge_text)

    def test_tlauncher_jre_legacy_hazard_audit(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gdir = root / "game"
            (gdir / "mods" / "1.8.9").mkdir(parents=True, exist_ok=True)
            (root / "tl.properties").write_text(
                "minecraft.jre.type=recommended\nminecraft.improvedargs=true\nminecraft.xmx=5120\n",
                encoding="utf-8",
            )
            checks = mod_manager.run_compatibility_audit(gdir, "1.8.9")
            titles = [c["title"] for c in checks]
            self.assertTrue(any("8u51" in t for t in titles), f"Expected 8u51 warning, got {titles}")
            self.assertTrue(any("Improved Args" in t for t in titles), f"Expected improvedargs warning, got {titles}")

    def test_frozen_paths_icons_and_desktop_resolver(self):
        import build_launcher  # noqa: E402

        self.assertTrue((launcher_app.STATIC_DIR / "nova_icon.ico").is_file())
        self.assertTrue((launcher_app.STATIC_DIR / "nova_icon.png").is_file())
        self.assertTrue(launcher_engine.WORKSPACE_ROOT.is_dir())
        self.assertTrue(launcher_engine.NOVACLIENT_DIST_DIR.is_dir())
        desktop_dir = build_launcher.get_windows_desktop_dir()
        self.assertTrue(desktop_dir.is_dir())

    def test_badlion2_edition_switcher_and_launch_spec(self):
        import badlion2_runtime  # noqa: E402

        tl = Path.home() / "AppData" / "Roaming" / ".tlauncher" / "legacy" / "Minecraft" / "game"
        with tempfile.TemporaryDirectory() as tmp:
            gdir = tl if tl.is_dir() else Path(tmp)
            spec = badlion2_runtime.build_launch_spec(
                game_dir=gdir,
                tag="v3.0.0",
                username="BadTester",
                ram_mb=2048,
                allow_download=False,
            )
            self.assertEqual(spec["client_edition"], "badlion")
            self.assertEqual(spec["java"]["major"], 8)
            self.assertEqual(spec["main_class"], "net.minecraft.client.main.Main")
            self.assertGreaterEqual(spec["effective_ram_mb"], 3072)
            self.assertEqual(spec["asset_index"], "1.8")
            self.assertGreaterEqual(spec["classpath_count"], 2)
            cp_flag_idx = spec["command"].index("-cp")
            fix_jar = Path(spec["command"][cp_flag_idx + 1].split(os.pathsep)[0])
            self.assertIn("badlion-resourcefix.jar", fix_jar.name)
            with zipfile.ZipFile(fix_jar, "r") as zf:
                names = set(zf.namelist())
                self.assertIn("pack.png", names)
                self.assertIn("assets/minecraft/optifine/lang/vi_VN.lang", names)
            self.assertTrue(any(p.name.lower().startswith("lwjgl") for p in Path(spec["natives_dir"]).glob("*.dll")))

        client = TestClient(launcher_app.app)
        orig_settings = launcher_app.load_settings()
        try:
            st = client.get("/api/state").json()
            self.assertIn("badlion2", st)
            self.assertIn(st["settings"]["client_edition"], ("nova", "badlion"))

            res = client.post("/api/settings", json={"client_edition": "badlion", "badlion_release": "v2.0.0-beta"}).json()
            self.assertEqual(res["settings"]["client_edition"], "badlion")
            self.assertEqual(res["settings"]["badlion_release"], "v2.0.0-beta")

            dry = client.post("/api/launch", json={"client_edition": "badlion", "badlion_release": "v3.0.0", "dry_run": True})
            self.assertEqual(dry.status_code, 200)
            self.assertEqual(dry.json()["spec"]["main_class"], "net.minecraft.client.main.Main")

            res2 = client.post("/api/settings", json={"client_edition": "nova"}).json()
            self.assertEqual(res2["settings"]["client_edition"], "nova")
        finally:
            launcher_app.save_settings(orig_settings)

    def test_cosmetics_wardrobe_equip_and_theme_switching(self):
        client = TestClient(launcher_app.app)
        orig_settings = launcher_app.load_settings()
        with tempfile.TemporaryDirectory() as tmp:
            gdir = Path(tmp)
            try:
                client.post("/api/settings", json={"game_dir": str(gdir)})
                # Equip theme 1 (Thien Su with cosmetic_halo enabled)
                r1 = client.post("/api/cosmetics/equip", json={
                    "items": {
                        "cosmetic_headgear": {"enabled": True, "style": "Vương Miện", "color": -340971},
                        "cosmetic_wings": {"enabled": True, "style": "Thiên Thần", "color": -1},
                        "cosmetic_halo": {"enabled": True, "style": "Vòng Kép", "color": -340971},
                    }
                })
                self.assertEqual(r1.status_code, 200)
                self.assertTrue(r1.json()["active_cosmetics"]["cosmetic_halo"]["enabled"])

                # Switch to another theme (Hoa Long omitting halo)
                r2 = client.post("/api/cosmetics/equip", json={
                    "items": {
                        "cosmetic_headgear": {"enabled": True, "style": "Sừng Long Vương", "color": -2349530},
                        "cosmetic_wings": {"enabled": True, "style": "Thần Long", "color": -1},
                        "cosmetic_cape": {"enabled": False, "style": "Long Bào"},
                    }
                })
                self.assertEqual(r2.status_code, 200)
                act = r2.json()["active_cosmetics"]
                self.assertEqual(act["cosmetic_headgear"]["style"], "Sừng Long Vương")
                self.assertFalse(act["cosmetic_halo"]["enabled"])
                self.assertTrue((gdir / "config" / "novaclient" / "config.json").is_file())

                # Toggle single item on/off
                r3 = client.post("/api/cosmetics/equip", json={
                    "module_id": "cosmetic_wings",
                    "style": "Pha Lê",
                    "enabled": True,
                    "toggle": True,
                })
                self.assertEqual(r3.status_code, 200)
                self.assertEqual(r3.json()["active_cosmetics"]["cosmetic_wings"]["style"], "Pha Lê")
                self.assertTrue(r3.json()["active_cosmetics"]["cosmetic_wings"]["enabled"])

                r4 = client.post("/api/cosmetics/equip", json={
                    "module_id": "cosmetic_wings",
                    "style": "Pha Lê",
                    "enabled": True,
                    "toggle": True,
                })
                self.assertEqual(r4.status_code, 200)
                self.assertFalse(r4.json()["active_cosmetics"]["cosmetic_wings"]["enabled"])
            finally:
                launcher_app.save_settings(orig_settings)

    def test_post_session_optimizer_preserves_cosmetics_and_fixes_mipmap_crash(self):
        import post_session_optimizer  # noqa: E402
        import profile_manager  # noqa: E402

        orig_reports = post_session_optimizer.REPORTS_DIR
        orig_latest = post_session_optimizer.LATEST_REPORT_FILE
        with tempfile.TemporaryDirectory() as tmp:
            post_session_optimizer.REPORTS_DIR = Path(tmp) / "reports"
            post_session_optimizer.LATEST_REPORT_FILE = post_session_optimizer.REPORTS_DIR / "latest_report.json"
            gdir = Path(tmp)
            try:
                (gdir / "logs").mkdir(parents=True, exist_ok=True)
                (gdir / "crash-reports").mkdir(parents=True, exist_ok=True)
                (gdir / "mods" / "1.8.9").mkdir(parents=True, exist_ok=True)
                (gdir / "mods" / "1.8.9" / "NovaClient-1.8.9-1.0.0.jar").write_bytes(b"nova")
                (gdir / "mods" / "1.8.9" / "OptiFine_1.8.9_HD_U_M5.jar").write_bytes(b"of")
                rpo_jar = gdir / "mods" / "1.8.9" / "ResourcePackOrganizer  MC-1.8.9  v1.0.3.jar"
                rpo_jar.write_bytes(b"rpo")

                compat_titles = [c["title"] for c in mod_manager.run_compatibility_audit(gdir, "1.8.9")]
                self.assertTrue(any("ResourcePackOrganizer" in t for t in compat_titles), f"Missing RPO compat check: {compat_titles}")

                (gdir / "logs" / "latest.log").write_text(
                    "[12:00:00] [Client thread/WARN]: Something's taking too long! 'root.tick' took 142.3 ms\n"
                    "[12:00:01] [Client thread/WARN]: Something's taking too long! 'root.tick' took 121.0 ms\n"
                    "[12:00:02] [Client thread/INFO] [Config/]: [OptiFine] CustomSky: Texture not found: minecraft:mcpatcher/sky/world0/astral_day.png\n",
                    encoding="utf-8",
                )
                (gdir / "crash-reports" / "crash-test.txt").write_text(
                    "Description: Generating mipmaps for frame\njava.lang.ArrayIndexOutOfBoundsException: 1\n"
                    "at net.minecraft.client.renderer.texture.TextureUtil.func_147949_a(TextureUtil.java:77)\n",
                    encoding="utf-8",
                )
                (gdir / "optionsof.txt").write_text(
                    "ofFastRender:true\nofMipmapType:2\nofRenderRegions:false\nofCustomSky:true\nofClouds:0\n",
                    encoding="latin-1",
                )
                (gdir / "options.txt").write_bytes(
                    b"mipmapLevels:4\nparticles:0\nresourcePacks:[! \xa7bCoolPack.zip]\n"
                )
                profile_manager.write_config(gdir, {
                    "preset": "BALANCED_PVP",
                    "modules": {
                        "cosmetic_wings": {"enabled": True, "settings": {"style": "Thanh Long Chi Dực"}},
                        "memory_fix": {"enabled": False, "settings": {}},
                    },
                })

                report = post_session_optimizer.run_post_session_audit(
                    gdir,
                    version_id="Forge 1.8.9",
                    exit_code=-1,
                    apply_fixes=True,
                    check_running=False,
                )
                self.assertTrue(report["metrics"]["mipmap_crash"])
                self.assertGreaterEqual(report["metrics"]["tick_lag_count"], 2)
                self.assertTrue(report["optimization"]["applied"])

                van_bytes = (gdir / "options.txt").read_bytes()
                self.assertIn(b"\xa7bCoolPack.zip", van_bytes)
                self.assertIn(b"mipmapLevels:0", van_bytes)
                self.assertIn(b"particles:1", van_bytes)

                of_txt = (gdir / "optionsof.txt").read_text(encoding="latin-1")
                self.assertIn("ofFastRender:false", of_txt)
                self.assertIn("ofMipmapType:0", of_txt)
                self.assertIn("ofClouds:3", of_txt)
                self.assertIn("ofLazyChunkLoading:false", of_txt)

                saved_cfg = profile_manager.read_config(gdir)
                self.assertEqual(saved_cfg["modules"]["cosmetic_wings"]["settings"]["style"], "Thanh Long Chi Dực")
                self.assertTrue(saved_cfg["modules"]["pack_optimizer"]["settings"]["fast_switch"])

                # Verify per-crash attribution & hitches.log parsing
                (gdir / "crash-reports" / "crash-2026-badlion.txt").write_text(
                    "java.lang.IllegalArgumentException: input == null!\n"
                    "at net.minecraft.client.resources.DefaultResourcePack.getPackImage(DefaultResourcePack.java:90)\n",
                    encoding="utf-8",
                )
                (gdir / "crash-reports" / "crash-2026-arsenic.txt").write_text(
                    "java.lang.NoSuchMethodError: net.minecraft.enchantment.EnchantmentHelper.getModifierForCreature\n"
                    "at arsenic.runtime.hooks.PlayerHooks.attackTargetEntityWithCurrentItem(PlayerHooks.java:238)\n",
                    encoding="utf-8",
                )
                hitch_file = gdir / "hitches.log"
                hitch_file.write_text(
                    "[19:29:35.099] frame stalled 1353ms | gc +1 runs, +22ms | heap 566/2560MB\n"
                    "  at net.minecraft.client.audio.SoundManager.func_148596_a(SoundManager.java:82)\n",
                    encoding="utf-8",
                )
                os.utime(gdir / "crash-reports" / "crash-2026-badlion.txt", None)
                artifacts2 = post_session_optimizer.collect_session_artifacts(gdir, hitches_path=hitch_file)
                diag2 = post_session_optimizer.diagnose_session_artifacts(artifacts2)
                titles2 = [f["title"] for f in diag2["findings"]]
                self.assertEqual(diag2["hitch_count"], 1)
                self.assertEqual(diag2["max_hitch_ms"], 1353)
                self.assertTrue(any("crash-2026-arsenic.txt" in t and "Arsenic" in t for t in titles2), titles2)
                self.assertTrue(any("crash-2026-badlion.txt" in t and "pack.png" in t for t in titles2), titles2)

                # Verify rotated .log.gz + fml-client-*.log collection when latest.log just reset on fast relaunch
                import gzip as _gzip  # noqa: E402
                (gdir / "logs" / "latest.log").write_text("[21:40:10] [Client thread/INFO]: Setting user: NovaPlayer\n", encoding="utf-8")
                (gdir / "logs" / "fml-client-latest.log").write_text("[21:40:10] [main/INFO]: Forge Mod Loader booting\n", encoding="utf-8")
                rotated_gz = gdir / "logs" / "2026-11-23-6.log.gz"
                with _gzip.open(rotated_gz, "wt", encoding="utf-8") as zf:
                    zf.write(
                        "[21:35:00] [Client thread/WARN]: Failed to load texture: minecraft:dynamic/texturepackicon_3\n"
                        "[21:35:00] [Client thread/WARN]: Failed to load texture: minecraft:dynamic/texturepackicon_4\n"
                        "[21:39:28] [Server Pinger #1/ERROR]: Can't ping sakaisu.aternos.me:51884: timed out\n"
                    )
                (gdir / "logs" / "fml-client-3.log").write_text(
                    "[21:25:10] [Client thread/DEBUG] [NovaClient/]: Mod NovaClient is missing a pack.mcmeta file, substituting a dummy one\n",
                    encoding="utf-8",
                )
                artifacts_rot = post_session_optimizer.collect_session_artifacts(gdir, hitches_path=gdir / "missing_hitch.log")
                rot_names = {p.name for p in artifacts_rot["log_files"]}
                self.assertIn("2026-11-23-6.log.gz", rot_names)
                self.assertIn("fml-client-3.log", rot_names)
                diag_rot = post_session_optimizer.diagnose_session_artifacts(artifacts_rot)
                self.assertEqual(diag_rot["pack_icon_leak_count"], 2)
                self.assertEqual(diag_rot["dead_server_pings"], 1)
                rot_titles = [f["title"] for f in diag_rot["findings"]]
                self.assertTrue(any("icon Resource Pack" in t for t in rot_titles), rot_titles)
                self.assertTrue(any("pack.mcmeta trên NovaClient-1.8.9" in t for t in rot_titles), rot_titles)

                # Verify MALFORMED ZipFile crash signature and live JAR guard in mod_manager
                (gdir / "crash-reports" / "crash-2026-zipmal.txt").write_text(
                    "java.lang.IllegalArgumentException: MALFORMED\n"
                    "at java.util.zip.ZipCoder.toString(ZipCoder.java:58)\n",
                    encoding="utf-8",
                )
                artifacts_zm = post_session_optimizer.collect_session_artifacts(gdir, hitches_path=gdir / "missing_hitch.log")
                zm_titles = [f["title"] for f in post_session_optimizer.diagnose_session_artifacts(artifacts_zm)["findings"]]
                self.assertTrue(any("ZipFile MALFORMED" in t for t in zm_titles), zm_titles)

                cfg_after = profile_manager.read_config(gdir)
                self.assertTrue(cfg_after["modules"]["cosmetic_wings"]["enabled"])
                self.assertEqual(cfg_after["modules"]["cosmetic_wings"]["settings"]["style"], "Thanh Long Chi Dực")
                self.assertTrue(cfg_after["modules"]["memory_fix"]["enabled"])
                self.assertFalse(rpo_jar.exists())
                self.assertTrue(rpo_jar.with_name(rpo_jar.name + ".disabled").is_file())
            finally:
                post_session_optimizer.REPORTS_DIR = orig_reports
                post_session_optimizer.LATEST_REPORT_FILE = orig_latest

    def test_legacy_and_nova_account_discovery_and_apis(self):
        import account_manager  # noqa: E402

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gdir = root / "game"
            legacy_root = root / ".tlauncher"
            gdir.mkdir(parents=True)
            (legacy_root / "legacy" / "Minecraft").mkdir(parents=True)

            (gdir / "tlauncher_profiles.json").write_text(
                json.dumps({
                    "userSet": {
                        "selected": {"username": "ahnkoi", "type": "plain"},
                        "list": [
                            {"username": "ahnkoi", "uuid": "111", "elySkins": True, "type": "plain"},
                            {"username": "Thanh_Thao_Sweet", "uuid": "222", "elySkins": True, "type": "plain"},
                        ],
                    }
                }),
                encoding="utf-8",
            )
            (legacy_root / "legacy" / "Minecraft" / "tl.properties").write_text(
                "login.account=Hoa_Anh_Dao\nlogin.account.type=plain\n",
                encoding="utf-8",
            )
            (gdir / "usernamecache.json").write_text(
                json.dumps({"00000000-0000-0000-0000-000000000001": "MochiCute", "00000000-0000-0000-0000-000000000002": "ahnkoi"}),
                encoding="utf-8",
            )

            st = {"username": "ahnkoi", "account_history": [], "hidden_accounts": []}
            merged = account_manager.list_accounts(gdir, st, legacy_root=legacy_root, extra_game_dirs=[])
            names = [a["username"] for a in merged]
            self.assertEqual(names[0], "ahnkoi")
            self.assertIn("Thanh_Thao_Sweet", names)
            self.assertIn("Hoa_Anh_Dao", names)
            self.assertIn("MochiCute", names)
            self.assertEqual(names.count("ahnkoi"), 1)
            ahn_entry = merged[0]
            self.assertTrue(ahn_entry["active"])
            self.assertTrue(ahn_entry["ely_skins"])

            # Removing active account falls back to next remaining Legacy account (not NovaPlayer)
            next_user, st_after = account_manager.remove_account_from_settings(
                st, "ahnkoi", gdir, legacy_root=legacy_root, extra_game_dirs=[]
            )
            self.assertEqual(next_user, "Thanh_Thao_Sweet")
            names_after = [a["username"] for a in account_manager.list_accounts(gdir, st_after, legacy_root=legacy_root, extra_game_dirs=[])]
            self.assertNotIn("ahnkoi", names_after)

        # Starlette API tests
        client = TestClient(launcher_app.app)
        orig_settings = launcher_app.load_settings()
        try:
            st_res = client.get("/api/state").json()
            self.assertIn("accounts", st_res)
            self.assertTrue(any(a["username"] == orig_settings["username"] for a in st_res["accounts"]))

            add_bad = client.post("/api/accounts/add", json={"username": "!!!"})
            self.assertEqual(add_bad.status_code, 400)

            add_ok = client.post("/api/accounts/add", json={"username": "__TestUnitUser99", "select": True})
            self.assertEqual(add_ok.status_code, 200)
            self.assertEqual(add_ok.json()["username"], "__TestUnitUser99")
            self.assertTrue(any(a["username"] == "__TestUnitUser99" and a["active"] for a in add_ok.json()["accounts"]))

            sel_ok = client.post("/api/accounts/select", json={"username": orig_settings["username"]})
            self.assertEqual(sel_ok.status_code, 200)
            self.assertEqual(sel_ok.json()["username"], orig_settings["username"])

            rem_ok = client.post("/api/accounts/remove", json={"username": "__TestUnitUser99"})
            self.assertEqual(rem_ok.status_code, 200)
            self.assertFalse(any(a["username"] == "__TestUnitUser99" for a in rem_ok.json()["accounts"]))

            rescan_ok = client.post("/api/accounts/rescan", json={})
            self.assertEqual(rescan_ok.status_code, 200)
            self.assertTrue(rescan_ok.json()["ok"])
        finally:
            launcher_app.save_settings(orig_settings)

    def test_staged_update_requires_confirmation_and_defers_while_running(self):
        import mod_manager  # noqa: E402
        import update_manager  # noqa: E402

        client = TestClient(launcher_app.app)
        orig_settings = launcher_app.load_settings()
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gdir = root / "game"
            inst_dir = root / "Programs"
            staged_dir = inst_dir / "updates"
            inst_dir.mkdir(parents=True)
            (gdir / "mods" / "1.8.9").mkdir(parents=True)

            # Put stale NovaClient-1.8.9 JAR in temp game_dir and staged Launcher binary in temp Programs
            stale_jar = gdir / "mods" / "1.8.9" / "NovaClient-1.8.9-1.0.0.jar"
            stale_jar.write_bytes(b"stale-jar-bytes")
            old_exe = inst_dir / "NovaLauncher.exe"
            old_exe.write_bytes(b"old-exe-v1")
            new_built_exe = root / "dist_NovaLauncher.exe"
            new_built_exe.write_bytes(b"new-exe-v2-bytes")

            update_manager.stage_launcher_update(
                new_built_exe,
                install_exe=old_exe,
                staged_dir=staged_dir,
                notes="Update test v2",
            )
            pending = update_manager.collect_pending_updates(
                gdir,
                selected_mc_version="1.8.9",
                session_running=False,
                install_exe=old_exe,
                staged_dir=staged_dir,
                check_running=False,
            )
            self.assertTrue(pending["has_updates"])
            self.assertTrue(pending["has_launcher_update"])
            self.assertTrue(any(m["mc_version"] == "1.8.9" for m in pending["mod_updates"]))

            # 1. Must reject without explicit user confirmation
            with self.assertRaises(ValueError):
                update_manager.apply_confirmed_updates(
                    gdir,
                    confirmed=False,
                    install_exe=old_exe,
                    staged_dir=staged_dir,
                    check_running=False,
                )
            self.assertEqual(stale_jar.read_bytes(), b"stale-jar-bytes")
            self.assertEqual(old_exe.read_bytes(), b"old-exe-v1")

            # 2. Must defer cleanly without touching files while Minecraft is running
            deferred = update_manager.apply_confirmed_updates(
                gdir,
                confirmed=True,
                session_running=True,
                install_exe=old_exe,
                staged_dir=staged_dir,
                check_running=False,
            )
            self.assertFalse(deferred["ok"])
            self.assertTrue(deferred["deferred"])
            self.assertEqual(stale_jar.read_bytes(), b"stale-jar-bytes")
            self.assertEqual(old_exe.read_bytes(), b"old-exe-v1")

            # 3. Once game closed and user confirms, applies mod JAR & staged EXE cleanly
            applied = update_manager.apply_confirmed_updates(
                gdir,
                confirmed=True,
                apply_mods=True,
                mc_versions=["1.8.9"],
                apply_launcher=True,
                session_running=False,
                check_running=False,
                install_exe=old_exe,
                staged_dir=staged_dir,
                spawn_restart=False,
            )
            self.assertTrue(applied["ok"])
            self.assertTrue(applied["launcher_updated"])
            self.assertEqual(old_exe.read_bytes(), b"new-exe-v2-bytes")
            self.assertIsNone(update_manager.get_staged_launcher_update(install_exe=old_exe, staged_dir=staged_dir))
            dist_jar = mod_manager.NOVACLIENT_DIST_DIR / "1.8.9-Forge" / "NovaClient-1.8.9-1.0.0.jar"
            self.assertEqual(stale_jar.stat().st_size, dist_jar.stat().st_size)

            # 4. API endpoints enforce confirmation + /api/launch prompts when mod differs
            try:
                stale_jar.write_bytes(b"stale-again")
                (gdir / "versions" / "Forge 1.8.9").mkdir(parents=True)
                (gdir / "versions" / "Forge 1.8.9" / "Forge 1.8.9.json").write_text(
                    json.dumps({"id": "Forge 1.8.9", "inheritsFrom": "1.8.9", "mainClass": "net.minecraft.launchwrapper.Launch", "libraries": []}),
                    encoding="utf-8",
                )
                client.post("/api/settings", json={"game_dir": str(gdir), "confirm_updates_before_apply": True})
                unconfirmed_api = client.post("/api/updates/apply", json={"confirmed": False})
                self.assertEqual(unconfirmed_api.status_code, 400)

                st_api = client.get("/api/updates/status").json()
                self.assertTrue(st_api["pending_updates"]["has_updates"])

                # Launch without update_action asks for user confirmation first instead of overwriting
                launch_ask = client.post("/api/launch", json={
                    "client_edition": "nova",
                    "selected_version": "Forge 1.8.9",
                    "dry_run": False,
                })
                self.assertEqual(launch_ask.status_code, 200)
                self.assertTrue(launch_ask.json().get("needs_update_confirm"))
                self.assertEqual(stale_jar.read_bytes(), b"stale-again")

                # 5. Verify Resource Pack session persistence & Latin-1 § restoration after crash wipe
                import pack_manager  # noqa: E402
                (gdir / "resourcepacks" / "pack").mkdir(parents=True)
                (gdir / "resourcepacks" / "pack" / "!  \xa73FaultPack.zip").write_bytes(b"zip")
                (gdir / "options.txt").write_bytes(b'lang:vi_VN\nresourcePacks:["!  \xa73FaultPack.zip"]\n')
                snap_res = pack_manager.preserve_or_restore_resource_packs(gdir, mc_version="1.8.9", check_running=False)
                self.assertEqual(snap_res["action"], "snapshot")
                self.assertEqual(pack_manager.get_preserved_resource_packs(gdir, "1.8.9"), ["!  \xa73FaultPack.zip"])

                # Simulate vanilla stitching error clearing options.txt resourcePacks:[]
                (gdir / "options.txt").write_bytes(b"lang:vi_VN\nresourcePacks:[]\n")
                res_restored = pack_manager.preserve_or_restore_resource_packs(
                    gdir, mc_version="1.8.9", force_restore=True, check_running=False
                )
                self.assertTrue(res_restored["restored"])
                self.assertIn(b'resourcePacks:["!  \xa73FaultPack.zip"]', (gdir / "options.txt").read_bytes())

                st_packs = client.get("/api/state").json().get("active_packs", [])
                self.assertEqual(st_packs, ["!  \xa73FaultPack.zip"])

                # 6. update_manager normalizes selected_mc_version like 'Forge 1.8.9' -> '1.8.9'
                norm_pending = update_manager.collect_pending_updates(
                    gdir,
                    selected_mc_version="Forge 1.8.9",
                    session_running=False,
                    install_exe=old_exe,
                    staged_dir=staged_dir,
                    check_running=False,
                )
                self.assertTrue(
                    any(m["mc_version"] == "1.8.9" and m["is_active_target"] for m in norm_pending["mod_updates"])
                )
            finally:
                launcher_app.save_settings(orig_settings)

    def test_post_session_rpo_check_and_pack_sanitization(self):
        import io
        import zipfile
        from PIL import Image
        import pack_manager  # noqa: E402
        import post_session_optimizer  # noqa: E402

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gdir = root / "game"
            (gdir / "logs").mkdir(parents=True)
            (gdir / "mods" / "1.8.9").mkdir(parents=True)
            (gdir / "resourcepacks" / "pack").mkdir(parents=True)

            # Case A: ResourcePackOrganizer is ALREADY disabled -> CustomSky missing log must warn about pack, not RPO
            (gdir / "mods" / "1.8.9" / "ResourcePackOrganizer.jar.disabled").write_bytes(b"disabled")
            (gdir / "logs" / "latest.log").write_text(
                "[22:01:34] [Client thread/INFO]: [OptiFine] CustomSky: Texture not found: minecraft:mcpatcher/sky/world0/cloud3.png\n",
                encoding="utf-8",
            )
            artifacts = post_session_optimizer.collect_session_artifacts(gdir)
            diag_disabled = post_session_optimizer.diagnose_session_artifacts(artifacts, game_dir=gdir)
            self.assertTrue(any(f["level"] == "warn" and "cloud3.png" in f["detail"] for f in diag_disabled["findings"]))
            self.assertFalse(any("Sẽ tự tắt (.jar.disabled)" in f["detail"] for f in diag_disabled["findings"]))

            # Case B: ResourcePackOrganizer is active (.jar) -> blame RPO properly
            (gdir / "mods" / "1.8.9" / "ResourcePackOrganizer.jar").write_bytes(b"active")
            diag_enabled = post_session_optimizer.diagnose_session_artifacts(artifacts, game_dir=gdir)
            self.assertTrue(any(f["level"] == "error" and "ResourcePackOrganizer" in f["detail"] for f in diag_enabled["findings"]))

            # Case C: Real raw non-UTF8 CP850 byte (0xF5 without bit 0x800) + broken active .mcmeta & sky9.properties
            cp850_zip = gdir / "resourcepacks" / "pack" / "! \xa75TestOld.zip"
            with zipfile.ZipFile(cp850_zip, "w") as z:
                z.writestr("! _5OldPack/pack.mcmeta", '{"pack":{"pack_format":1,"description":"Old"}}')
            cp850_zip.write_bytes(
                cp850_zip.read_bytes().replace(b"! _5OldPack/pack.mcmeta", b"! \xf55OldPack/pack.mcmeta")
            )

            active_zip = gdir / "resourcepacks" / "pack" / "5Galaxy Test.zip"
            buf = io.BytesIO()
            Image.new("RGBA", (32, 32), (255, 255, 255, 255)).save(buf, format="PNG")
            png_bytes = buf.getvalue()
            with zipfile.ZipFile(active_zip, "w") as z:
                z.writestr("pack.mcmeta", '{"pack":{"pack_format":1,"description":"G5"}}')
                z.writestr("assets/minecraft/textures/blocks/endframe_eye.png", png_bytes)
                z.writestr(
                    "assets/minecraft/textures/blocks/endframe_eye.png.mcmeta",
                    '{"animation":{"frametime":50,"frames":[0,1,2,3]}}',
                )
                z.writestr("assets/minecraft/textures/items/diamond.png", png_bytes)
                z.writestr(
                    "assets/minecraft/textures/items/diamond.png.mcmeta",
                    '{"animation":{"frametime":1,"frames":[0,\n]}}',
                )
                z.writestr("assets/minecraft/mcpatcher/sky/world0/cloud2.png", png_bytes)
                z.writestr("assets/minecraft/mcpatcher/sky/world0/sky9.properties", "blend=replace\nsource=./cloud3.png\n")

            (gdir / "options.txt").write_bytes(b'lang:vi_VN\nresourcePacks:["5Galaxy Test.zip"]\n')
            san = pack_manager.sanitize_resource_packs(gdir, check_running=False)
            self.assertIn(cp850_zip.name, san["repaired_zips"])
            self.assertTrue(len(san["repaired_meta"]) >= 3)

            with zipfile.ZipFile(cp850_zip, "r") as z:
                fixed_info = z.infolist()[0]
                self.assertTrue(bool(fixed_info.flag_bits & 0x800))
                self.assertIn("§5OldPack", fixed_info.filename)

            with zipfile.ZipFile(active_zip, "r") as z:
                eye_meta = json.loads(z.read("assets/minecraft/textures/blocks/endframe_eye.png.mcmeta").decode("utf-8"))
                self.assertEqual(eye_meta["animation"]["frames"], [0])
                dia_meta = json.loads(z.read("assets/minecraft/textures/items/diamond.png.mcmeta").decode("utf-8"))
                self.assertEqual(dia_meta["animation"]["frames"], [0])
                sky_prop = z.read("assets/minecraft/mcpatcher/sky/world0/sky9.properties").decode("utf-8")
                self.assertIn("source=./cloud2.png", sky_prop)

            # Case D: After RPO disabled & sanitization, re-diagnosing same log with active pack clean shows 'ok'
            (gdir / "mods" / "1.8.9" / "ResourcePackOrganizer.jar").unlink()
            diag_after = post_session_optimizer.diagnose_session_artifacts(artifacts, game_dir=gdir)
            self.assertFalse(any(f["level"] == "warn" and "cloud3.png" in f["detail"] for f in diag_after["findings"]))
            self.assertTrue(any(f["level"] == "ok" and "CustomSky" in f["title"] for f in diag_after["findings"]))

            # Case E: _update_kv_file preserves CRLF, raw 0xA7 byte, and high-Unicode symbols like ♛
            import profile_manager  # noqa: E402
            kv_file = gdir / "options_unicode.txt"
            kv_file.write_bytes(b"lang:vi_VN\r\nsnooperEnabled:true\r\nresourcePacks:[\"\xa74Mashiko \xe2\x99\x9b.zip\"]\r\n")
            changed = profile_manager._update_kv_file(kv_file, {"snooperEnabled": "false"}, ":", return_changed=True)
            self.assertTrue(changed)
            raw_out = kv_file.read_bytes()
            self.assertIn(b"\r\nsnooperEnabled:false\r\n", raw_out)
            self.assertIn(b'\xa74Mashiko \xe2\x99\x9b.zip', raw_out)

    def test_ensure_fabric_api_and_post_session_autofix(self):
        import zipfile
        import mod_manager  # noqa: E402
        import post_session_optimizer  # noqa: E402

        with tempfile.TemporaryDirectory() as tmp:
            gdir = Path(tmp) / "game"
            mods_121 = gdir / "mods" / "1.21.11"
            mods_121.mkdir(parents=True)
            (gdir / "logs").mkdir(parents=True)

            # Put NovaClient-1.21.11 jar + disabled fabric-api first to verify re-enable
            (mods_121 / "NovaClient-1.21.11-1.0.0.jar").write_bytes(b"nova")
            dis = mods_121 / "fabric-api-0.141.6+1.21.11.jar.disabled"
            with zipfile.ZipFile(dis, "w") as z:
                z.writestr("fabric.mod.json", '{"id":"fabric-api","version":"0.141.6+1.21.11","depends":{"minecraft":"~1.21.11"}}')

            re_logs = mod_manager.ensure_fabric_api(gdir, "Fabric 1.21.11", check_running=False)
            self.assertTrue((mods_121 / "fabric-api-0.141.6+1.21.11.jar").is_file())
            self.assertTrue(any("bật lại" in ln.lower() for ln in re_logs))

            # Now remove it and verify post-session log detection + auto-install from local cache (if cached) or detection
            (mods_121 / "fabric-api-0.141.6+1.21.11.jar").unlink()
            (gdir / "logs" / "latest.log").write_text(
                "[16:27:02] [main/INFO]: Loading Minecraft 1.21.11 with Fabric Loader 0.20.1\n"
                "[16:27:02] [main/INFO]: Immediate reason: [HARD_DEP_NO_CANDIDATE novaclient 1.0.0 {depends fabric-api @ [*]}]\n",
                encoding="utf-8",
            )
            artifacts = post_session_optimizer.collect_session_artifacts(gdir)
            diag_before = post_session_optimizer.diagnose_session_artifacts(artifacts, game_dir=gdir)
            self.assertTrue(diag_before["missing_fabric_api"])
            self.assertEqual(diag_before["missing_fabric_mc_ver"], "1.21.11")
            self.assertTrue(any(f["level"] == "error" and "fabric-api" in f["title"] for f in diag_before["findings"]))

            # If local Gradle cache has fabric-api+1.21.11, ensure_fabric_api restores it automatically
            local_cached = mod_manager._find_local_fabric_api(gdir, "1.21.11")
            if local_cached is not None:
                # Pending update detector should flag missing fabric-api before repair
                import update_manager  # noqa: E402
                pend = update_manager.collect_pending_updates(gdir, selected_mc_version="Fabric 1.21.11", check_running=False)
                self.assertTrue(any(u.get("kind") == "dependency" and u["mc_version"] == "1.21.11" for u in pend["mod_updates"]))

                opt_res = post_session_optimizer.apply_safe_optimizations(gdir, diag_before, check_running=False)
                self.assertTrue(any("fabric-api" in a.lower() for a in opt_res["actions"]))
                self.assertTrue(any("fabric-api" in p.name.lower() for p in mods_121.glob("*.jar")))
                diag_after = post_session_optimizer.diagnose_session_artifacts(artifacts, game_dir=gdir)
                self.assertTrue(any(f["level"] == "ok" and "fabric-api" in f["title"] for f in diag_after["findings"]))

    def test_lunar_discovery_jvm_lean_flags_and_appledouble_sky_repair(self):
        import account_manager  # noqa: E402

        # 1. Verify lean JVM flags (no AlwaysPreTouch, -Xms512M, StringDeduplication, SoftRef=250)
        args_8 = launcher_engine.build_jvm_gc_args(2048, "nova_g1gc", 8)
        self.assertIn("-Xms512M", args_8)
        self.assertIn("-Xmx2048M", args_8)
        self.assertNotIn("-XX:+AlwaysPreTouch", args_8)
        self.assertIn("-XX:+UseStringDeduplication", args_8)
        self.assertIn("-XX:SoftRefLRUPolicyMSPerMB=250", args_8)
        self.assertIn("-Dlog4j2.formatMsgNoLookups=true", args_8)
        args_21 = launcher_engine.build_jvm_gc_args(2048, "nova_g1gc", 21)
        self.assertIn("-XX:G1PeriodicGCInterval=60000", args_21)

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gdir = root / "game"
            (gdir / "resourcepacks").mkdir(parents=True)
            lunar_dir = root / ".lunarclient"
            (lunar_dir / "settings" / "game").mkdir(parents=True)
            (lunar_dir / "settings" / "game" / "accounts.json").write_text(
                json.dumps({
                    "activeAccountLocalId": "id1",
                    "accounts": {
                        "id1": {
                            "accessToken": "SECRET_DO_NOT_LEAK",
                            "minecraftProfile": {"name": "SU_Oniii"},
                            "username": "SU_Oniii",
                        }
                    },
                }),
                encoding="utf-8",
            )
            cands = account_manager.discover_legacy_accounts(
                gdir,
                legacy_root=root / "no_legacy",
                lunar_root=lunar_dir,
                extra_game_dirs=[],
            )
            self.assertEqual(len(cands), 1)
            self.assertEqual(cands[0]["username"], "SU_Oniii")
            self.assertEqual(cands[0]["source"], "lunar")
            self.assertNotIn("accessToken", cands[0])

            # 2. Verify AppleDouble ._* removal & missing-sky disable when no matching stem PNG exists
            pack_zip = gdir / "resourcepacks" / "AppleSkyTest.zip"
            with zipfile.ZipFile(pack_zip, "w") as zf:
                zf.writestr("pack.mcmeta", '{"pack":{"pack_format":1,"description":"test"}}')
                zf.writestr("assets/minecraft/textures/misc/glint.png", b"\x89PNG\r\n\x1a\n")
                zf.writestr("assets/minecraft/textures/misc/._glint.png", b"\x00\x05\x16\x07")
                zf.writestr("assets/minecraft/textures/misc/._glint.png.mcmeta", b"\x00\x05\x16\x07")
                zf.writestr("assets/minecraft/mcpatcher/sky/world0/sky9.properties", "source=./stardust.png\n")

            h_before = pack_manager.check_resource_packs_health(gdir, all_packs=True)
            self.assertEqual(len(h_before["bad_mcmeta"]), 1)
            self.assertEqual(len(h_before["missing_sky"]), 1)

            san = pack_manager.sanitize_resource_packs(gdir, check_running=False, all_packs=True)
            self.assertGreaterEqual(len(san["repaired_meta"]), 2)
            h_after = pack_manager.check_resource_packs_health(gdir, all_packs=True)
            self.assertEqual(h_after["bad_mcmeta"], [])
            self.assertEqual(h_after["missing_sky"], [])

    def test_oneclient_onelauncher_and_lunar_themes(self):
        # 1. Cluster profiles (1.8.9 G1GC vs Modern Fabric ZGC vs Badlion 3072M)
        base_settings = {"auto_cluster_jvm": True, "cluster_profiles": {}, "ram_mb": 2048, "jvm_preset": "nova_g1gc"}
        c189 = launcher_engine.resolve_cluster_settings(base_settings, "nova", "1.8.9")
        self.assertEqual((c189["cluster_key"], c189["ram_mb"], c189["jvm_preset"]), ("1.8.9", 2048, "nova_g1gc"))
        c121 = launcher_engine.resolve_cluster_settings(base_settings, "nova", "1.21.11")
        self.assertEqual((c121["cluster_key"], c121["ram_mb"], c121["jvm_preset"]), ("modern_fabric", 2560, "nova_zgc"))
        c262 = launcher_engine.resolve_cluster_settings(base_settings, "nova", "26.2")
        self.assertEqual((c262["cluster_key"], c262["ram_mb"], c262["jvm_preset"]), ("modern_fabric", 2560, "nova_zgc"))
        cblc = launcher_engine.resolve_cluster_settings(base_settings, "badlion", "1.8.9")
        self.assertEqual((cblc["cluster_key"], cblc["ram_mb"], cblc["jvm_preset"]), ("badlion", 3072, "nova_g1gc"))

        # 2. Quick Play server parsing & argument injection
        self.assertEqual(launcher_engine.parse_quick_join_server("luckyvn.com"), ("luckyvn.com", 25565))
        self.assertEqual(launcher_engine.parse_quick_join_server("hypixel.net:25566"), ("hypixel.net", 25566))
        self.assertIsNone(launcher_engine.parse_quick_join_server("-badflag"))
        self.assertIsNone(launcher_engine.parse_quick_join_server("bad host;rm"))
        args_legacy = launcher_engine.append_quick_play_args(["--username", "P1"], "1.8.9", "luckyvn.com")
        self.assertEqual(args_legacy[-4:], ["--server", "luckyvn.com", "--port", "25565"])
        args_modern = launcher_engine.append_quick_play_args(["--username", "P1"], "1.21.11", "hypixel.net:25565")
        self.assertEqual(args_modern[-2:], ["--quickPlayMultiplayer", "hypixel.net:25565"])

        # 3. dGPU environment & privacy log redaction
        dgpu_env = launcher_engine.build_dgpu_env(True, base_env={})
        self.assertEqual(dgpu_env["SHIM_MCCOMPAT"], "0x800000001")
        self.assertEqual(dgpu_env["__NV_PRIME_RENDER_OFFLOAD"], "1")

        sample_log = (
            r"Path C:\Users\SecretAdmin\AppData\Roaming\.minecraft "
            "UUID 123e4567-e89b-12d3-a456-426614174000 "
            "--accessToken SUPER_SECRET_TOK Connect 203.0.113.42 and 127.0.0.1"
        )
        scrubbed = launcher_app.redact_sensitive_log_text(sample_log)
        self.assertNotIn("SecretAdmin", scrubbed)
        self.assertNotIn("SUPER_SECRET_TOK", scrubbed)
        self.assertNotIn("123e4567-e89b-12d3-a456-426614174000", scrubbed)
        self.assertNotIn("203.0.113.42", scrubbed)
        self.assertIn("127.0.0.1", scrubbed)

        # 4. Verify CrashPatch, Chatting, PolyBlur & 3D Skin classes inside built Dist JARs
        for mc_ver, (dist_sub, jar_name) in mod_manager.DIST_TARGETS.items():
            jar = launcher_engine.NOVACLIENT_DIST_DIR / dist_sub / jar_name
            with zipfile.ZipFile(jar, "r") as zf:
                names = set(zf.namelist())
                self.assertIn("com/novaclient/modules/fps/CrashPatchModule.class", names, f"Missing CrashPatch in {jar}")
                self.assertIn("com/novaclient/core/CrashPatchHelper.class", names, f"Missing CrashPatchHelper in {jar}")
                if mc_ver == "1.8.9":
                    self.assertIn("com/novaclient/gui/GuiCrashRecovery.class", names)
                    self.assertIn("com/novaclient/modules/visual/MotionBlurModule.class", names)
                    self.assertIn("com/novaclient/modules/visual/SkinLayers3DModule.class", names)
                    self.assertIn("com/novaclient/modules/visual/Layer3DSkin.class", names)
                    self.assertIn("com/novaclient/modules/visual/ChatHeadHelper.class", names)
                    self.assertIn("com/novaclient/modules/visual/CommandSuggestHelper.class", names)
                    self.assertIn("com/novaclient/mixin/MixinGuiChat.class", names)
                    self.assertIn("com/novaclient/mixin/MixinFontRenderer.class", names)
                    self.assertIn("com/novaclient/mixin/MixinSkinManager.class", names)
                    self.assertIn("com/novaclient/mixin/MixinSoundHandler.class", names)

        # 5. Screenshots API, Redacted Log API, and 5 new Lunar Store Cosmetic Themes
        client = TestClient(launcher_app.app)
        orig_settings = launcher_app.load_settings()
        with tempfile.TemporaryDirectory() as tmp:
            gdir = Path(tmp)
            shots = gdir / "screenshots"
            shots.mkdir(parents=True)
            (shots / "2026-11-25_10.00.00.png").write_bytes(b"\x89PNG\r\n\x1a\nFAKEPNG")
            (gdir / "logs").mkdir(parents=True)
            (gdir / "logs" / "latest.log").write_text(sample_log, encoding="utf-8")
            try:
                client.post("/api/settings", json={"game_dir": str(gdir), "quick_join_server": "luckyvn.com"})
                ls = client.get("/api/screenshots").json()
                self.assertEqual(ls["count"], 1)
                self.assertEqual(ls["screenshots"][0]["name"], "2026-11-25_10.00.00.png")

                view_ok = client.get("/api/screenshots/view?name=2026-11-25_10.00.00.png")
                self.assertEqual(view_ok.status_code, 200)
                view_bad = client.get("/api/screenshots/view?name=../outside.png")
                self.assertEqual(view_bad.status_code, 400)

                del_ok = client.post("/api/screenshots/delete", json={"name": "2026-11-25_10.00.00.png"})
                self.assertEqual(del_ok.status_code, 200)
                self.assertEqual(client.get("/api/screenshots").json()["count"], 0)

                exp = client.post("/api/logs/export-redacted", json={}).json()
                self.assertTrue(exp["ok"])
                self.assertNotIn("SecretAdmin", exp["redacted_log"])
                self.assertNotIn("SUPER_SECRET_TOK", exp["redacted_log"])

                for wing_style, cape_style in (
                    ("Tinh Vân Ngân Hà", "Tinh Vân Vũ Trụ"),
                    ("Anh Đào Sakura", "Anh Đào Huyền Vũ"),
                    ("Hàn Băng Đế Vương", "Hàn Băng Cực Quang"),
                    ("Huyết Nguyệt Ác Ma", "Huyết Nguyệt Tử Thần"),
                    ("Hồ Điệp Tinh Linh", "Hồ Điệp Tinh Linh"),
                ):
                    eq = client.post("/api/cosmetics/equip", json={
                        "items": {
                            "cosmetic_wings": {"enabled": True, "style": wing_style, "color": -1},
                            "cosmetic_cape": {"enabled": True, "style": cape_style},
                        }
                    }).json()
                    self.assertEqual(eq["active_cosmetics"]["cosmetic_wings"]["style"], wing_style)
                    self.assertEqual(eq["active_cosmetics"]["cosmetic_cape"]["style"], cape_style)
            finally:
                launcher_app.save_settings(orig_settings)

    def test_corrupted_recovery_resilience_and_inherited_jar(self):
        import io
        orig_known = launcher_engine.KNOWN_GAME_DIRS
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            g_bad = root / "bad_tl"
            g_good = root / "good_mc"
            rel_lib = Path("libraries") / "net" / "example" / "demo" / "1.0" / "demo-1.0.jar"

            # Null-byte corrupted JAR & corrupted 1.8.json in bad_tl
            (g_bad / rel_lib).parent.mkdir(parents=True, exist_ok=True)
            (g_bad / rel_lib).write_bytes(b"\x00" * 512)
            (g_bad / "assets" / "indexes").mkdir(parents=True, exist_ok=True)
            (g_bad / "assets" / "indexes" / "1.8.json").write_bytes(b"\x00" * 256)

            # Valid ZIP JAR & valid 1.8.json in good_mc
            (g_good / rel_lib).parent.mkdir(parents=True, exist_ok=True)
            buf = io.BytesIO()
            with zipfile.ZipFile(buf, "w") as zf:
                zf.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n")
            (g_good / rel_lib).write_bytes(buf.getvalue())
            (g_good / "assets" / "indexes").mkdir(parents=True, exist_ok=True)
            (g_good / "assets" / "indexes" / "1.8.json").write_text('{"objects": {}}', encoding="utf-8")

            # Child fabric-loader JSON inheriting parent without explicit "jar"
            (g_good / "versions" / "26.2").mkdir(parents=True, exist_ok=True)
            (g_good / "versions" / "26.2" / "26.2.json").write_text(
                '{"id": "26.2", "mainClass": "net.minecraft.client.main.Main", "libraries": []}',
                encoding="utf-8",
            )
            (g_good / "versions" / "fabric-loader-0.19.3-26.2").mkdir(parents=True, exist_ok=True)
            (g_good / "versions" / "fabric-loader-0.19.3-26.2" / "fabric-loader-0.19.3-26.2.json").write_text(
                '{"id": "fabric-loader-0.19.3-26.2", "inheritsFrom": "26.2", "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient", "libraries": []}',
                encoding="utf-8",
            )

            try:
                launcher_engine.KNOWN_GAME_DIRS = [
                    ("bad", "Bad TL", g_bad),
                    ("good", "Good MC", g_good),
                ]
                resolved_jar = launcher_engine._resolve_file_across_dirs(g_bad, rel_lib)
                self.assertEqual(resolved_jar, g_good / rel_lib)

                resolved_assets = launcher_engine.find_assets_root(g_bad, "1.8")
                self.assertEqual(resolved_assets, g_good / "assets")

                merged = launcher_engine.load_merged_version_json(g_good, "fabric-loader-0.19.3-26.2")
                self.assertIsNotNone(merged)
                self.assertEqual(merged.get("jar"), "26.2")
            finally:
                launcher_engine.KNOWN_GAME_DIRS = orig_known

    def test_remove_fdpclient_and_ui_scale_api_preserves_cosmetics(self):
        client = TestClient(launcher_app.app)
        orig_settings = launcher_app.load_settings()
        with tempfile.TemporaryDirectory() as tmp:
            gdir = Path(tmp)
            mods_189 = gdir / "mods" / "1.8.9"
            mods_189.mkdir(parents=True)
            (gdir / "FDPCLIENT").mkdir(parents=True)
            (gdir / "FDPCLIENT" / "config.json").write_text("{}", encoding="utf-8")
            (mods_189 / "FDPClient-b18.jar").write_bytes(b"fdp-active")
            (mods_189 / "FDPClient-old.jar.disabled").write_bytes(b"fdp-dis")
            (gdir / "mods" / "FDPClient-root.jar").write_bytes(b"fdp-root")
            (mods_189 / "NovaClient-1.8.9-1.0.0.jar").write_bytes(b"nova")

            audit_err = mod_manager.run_compatibility_audit(gdir, "1.8.9")
            self.assertTrue(any(c["level"] == "error" and "FDPClient" in c["title"] for c in audit_err))

            logs = mod_manager.remove_conflicting_fdpclient(gdir, check_running=False)
            self.assertGreaterEqual(len(logs), 4)
            self.assertFalse((mods_189 / "FDPClient-b18.jar").exists())
            self.assertFalse((mods_189 / "FDPClient-old.jar.disabled").exists())
            self.assertFalse((gdir / "mods" / "FDPClient-root.jar").exists())
            self.assertFalse((gdir / "FDPCLIENT").exists())
            self.assertTrue((mods_189 / "NovaClient-1.8.9-1.0.0.jar").is_file())

            audit_clean = mod_manager.run_compatibility_audit(gdir, "1.8.9")
            self.assertFalse(any("FDPClient" in c["title"] for c in audit_clean))

            # Pre-seed cosmetics & HUD and ensure ui-scale API keeps them intact
            profile_manager.write_config(gdir, {
                "preset": "BALANCED_PVP",
                "activeProfile": "",
                "modules": {
                    "cosmetic_wings": {"enabled": True, "settings": {"style": "Pha Lê"}},
                    "hud_fps": {"enabled": True, "xPct": 0.01, "yPct": 0.01, "settings": {"scale": 1.0}},
                },
            })
            try:
                client.post("/api/settings", json={"game_dir": str(gdir)})
                default_ui = client.get("/api/ui-scale").json()
                self.assertTrue(default_ui["ok"])
                self.assertEqual(default_ui["ui_scale"]["menu_scale"], 1.25)
                self.assertEqual(default_ui["ui_scale"]["hotbar_scale"], 1.50)
                self.assertEqual(default_ui["ui_scale"]["inventory_scale"], 1.50)
                self.assertEqual(default_ui["ui_scale"]["shop_scale"], 1.50)
                self.assertEqual(default_ui["ui_scale"]["chat_scale"], 1.25)

                saved_ui = client.post("/api/ui-scale", json={
                    "enabled": True,
                    "menu_scale": 1.30,
                    "hotbar_scale": 1.50,
                    "inventory_scale": 1.50,
                    "shop_scale": 1.60,
                    "chat_scale": 1.40,
                    "scale_status_bars": True,
                }).json()
                self.assertTrue(saved_ui["ok"])
                self.assertEqual(saved_ui["ui_scale"]["menu_scale"], 1.30)
                self.assertEqual(saved_ui["ui_scale"]["shop_scale"], 1.60)
                self.assertEqual(saved_ui["ui_scale"]["chat_scale"], 1.40)

                persisted = profile_manager.read_config(gdir)
                self.assertEqual(persisted["modules"]["cosmetic_wings"]["settings"]["style"], "Pha Lê")
                self.assertEqual(persisted["modules"]["hud_fps"]["xPct"], 0.01)
                self.assertEqual(persisted["modules"]["ui_scale"]["settings"]["menu_scale"], 1.30)
                self.assertEqual(persisted["modules"]["ui_scale"]["settings"]["shop_scale"], 1.60)
                self.assertEqual(persisted["modules"]["ui_scale"]["settings"]["chat_scale"], 1.40)
            finally:
                launcher_app.save_settings(orig_settings)


if __name__ == "__main__":
    unittest.main(verbosity=2)
