import json
import os
import re
import shutil
import sys
import threading
import time
import tkinter as tk
from pathlib import Path
from tkinter import filedialog, messagebox, ttk
import zipfile

APPDATA = Path(os.environ.get("APPDATA", str(Path.home() / "AppData" / "Roaming")))
TLAUNCHER_GAME_DIR = APPDATA / ".tlauncher" / "legacy" / "Minecraft" / "game"
DOT_MC_DIR = APPDATA / ".minecraft"
DEFAULT_MC_DIR = TLAUNCHER_GAME_DIR if TLAUNCHER_GAME_DIR.is_dir() else DOT_MC_DIR

VERSION_FOLDERS = [
    ("1.8.9", "Minecraft 1.8.9 (Forge)"),
    ("1.21.11", "Minecraft 1.21.11 (Fabric)"),
    ("1.21.11-forge", "Minecraft 1.21.11 (Forge)"),
    ("26.1", "Minecraft 26.1 (Fabric)"),
    ("26.2", "Minecraft 26.2 (Fabric)"),
    ("26.3", "Minecraft 26.3 (Fabric)"),
]

KNOWN_MC_VERSIONS = ["1.8.9", "1.21.11", "1.21.4", "1.21.1", "26.1", "26.2", "26.3"]


def extract_version_from_text(text: str) -> str | None:
    if not text:
        return None
    for ver in KNOWN_MC_VERSIONS:
        if ver in text:
            return ver
    # Match real Minecraft versions only (1.7+ through 1.29, or 26.x) — never 1.0 or 1.2
    m = re.search(r"\b(1\.(?:[7-9]|1\d|2\d)(?:\.\d+)?|26\.\d+(?:\.\d+)?)\b", text)
    return m.group(1) if m else None


def classify_file(file_path: Path) -> tuple[str, list[str], str]:
    """
    Returns (target_type, candidate_folders, reason).
    candidate_folders[0] is the primary folder; multiple entries mean multi-loader mod.
    """
    name = file_path.name
    lower = name.lower()

    if not file_path.is_file():
        return ("unknown", [], "Khong phai file")

    try:
        with zipfile.ZipFile(file_path, "r") as zf:
            entries = set(zf.namelist())

            has_mcmod = "mcmod.info" in entries
            has_fabric = "fabric.mod.json" in entries
            has_forge_toml = "META-INF/mods.toml" in entries
            has_neo_toml = "META-INF/neoforge.mods.toml" in entries
            has_pack_meta = "pack.mcmeta" in entries
            has_optifine = any(e.startswith("optifine/") for e in entries)

            # 1. Pure Resource Pack accidentally placed in mods/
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
                return ("resourcepack", [ver] if ver else [], "Resource Pack (co pack.mcmeta)")

            # 2. Legacy Forge mcmod.info (check before fabric.mod.json in case MixinExtras is shaded)
            if has_mcmod:
                try:
                    raw = zf.read("mcmod.info").decode("utf-8", "ignore")
                    data = json.loads(raw)
                    mod_list = data if isinstance(data, list) else data.get("modList", data.get("mods", []))
                    for item in mod_list:
                        mcver = str(item.get("mcversion", "")).strip()
                        ver = extract_version_from_text(mcver)
                        if ver:
                            return ("mod", [ver], f"mcmod.info (Forge {ver})")
                except Exception:
                    pass

            candidates: list[str] = []
            reasons: list[str] = []

            # 3. Fabric fabric.mod.json
            if has_fabric:
                try:
                    meta = json.loads(zf.read("fabric.mod.json").decode("utf-8", "ignore"))
                    if meta.get("id") != "mixinextras":
                        deps = meta.get("depends", {})
                        mc_dep = deps.get("minecraft", "")
                        if isinstance(mc_dep, list):
                            mc_dep = " ".join(str(x) for x in mc_dep)
                        # Prefer explicit filename version when fabric.mod.json uses a broad range like ">=1.21"
                        fn_ver = extract_version_from_text(name)
                        dep_ver = extract_version_from_text(str(mc_dep)) or extract_version_from_text(str(meta.get("version", "")))
                        ver = fn_ver if (fn_ver and (not dep_ver or fn_ver.startswith(dep_ver))) else (dep_ver or fn_ver)
                        if ver:
                            candidates.append(ver)
                            reasons.append(f"fabric.mod.json ({ver})")
                except Exception:
                    pass

            # 4. Modern Forge / NeoForge toml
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

            # 5. Manifest Implementation-Version only (ignore Manifest-Version: 1.0!)
            if "META-INF/MANIFEST.MF" in entries:
                manifest = zf.read("META-INF/MANIFEST.MF").decode("utf-8", "ignore")
                impl_lines = [ln for ln in manifest.splitlines() if ln.lower().startswith("implementation-version")]
                ver = extract_version_from_text("\n".join(impl_lines)) or extract_version_from_text(name)
                if ver:
                    if ("forge" in lower or "fml" in manifest.lower()) and ver != "1.8.9":
                        return ("mod", [f"{ver}-forge"], f"MANIFEST.MF ({ver})")
                    return ("mod", [ver], f"MANIFEST.MF ({ver})")
    except Exception:
        pass

    # 6. Filename fallback
    ver = extract_version_from_text(name)
    if ver:
        if lower.endswith(".zip"):
            return ("resourcepack", [ver], f"Ten file .zip ({ver})")
        if ("forge" in lower or "neoforge" in lower) and ver != "1.8.9":
            return ("mod", [f"{ver}-forge"], f"Ten file Forge ({ver})")
        return ("mod", [ver], f"Ten file ({ver})")

    return ("unknown", [], "Khong nhan dien duoc phien ban")


def move_safe(src: Path, dst_dir: Path) -> Path:
    dst_dir.mkdir(parents=True, exist_ok=True)
    target = dst_dir / src.name
    if target.resolve() == src.resolve():
        return target
    if target.exists():
        # If identical size, keep destination and remove duplicate source
        if target.stat().st_size == src.stat().st_size:
            src.unlink()
            return target
        stem, suffix = src.stem, src.suffix
        i = 2
        while target.exists():
            target = dst_dir / f"{stem}_{i}{suffix}"
            i += 1
    shutil.move(str(src), str(target))
    return target


def copy_safe(src: Path, dst_dir: Path) -> Path:
    dst_dir.mkdir(parents=True, exist_ok=True)
    target = dst_dir / src.name
    if target.exists() and target.resolve() == src.resolve():
        return target
    shutil.copy2(str(src), str(target))
    return target


def detect_fabric_mc_version(version_json: dict, folder_name: str) -> str | None:
    for key in ("inheritsFrom", "jar", "family", "id"):
        val = str(version_json.get(key, ""))
        ver = extract_version_from_text(val)
        if ver:
            return ver
    return extract_version_from_text(folder_name)


def patch_fabric_version_jsons(mc_dir: Path) -> list[str]:
    """
    Adds -Dfabric.modsFolder=${game_directory}/mods/<version> to Fabric version JSONs
    so each Fabric version loads ONLY its own mods folder while sharing resourcepacks/saves.
    """
    versions_dir = mc_dir / "versions"
    logs: list[str] = []
    if not versions_dir.is_dir():
        return logs

    for ver_dir in sorted(versions_dir.iterdir()):
        if not ver_dir.is_dir():
            continue
        json_path = ver_dir / f"{ver_dir.name}.json"
        if not json_path.is_file():
            continue
        try:
            data = json.loads(json_path.read_text(encoding="utf-8"))
        except Exception:
            continue

        main_class = str(data.get("mainClass", ""))
        if "fabricmc.loader" not in main_class:
            continue

        mc_ver = detect_fabric_mc_version(data, ver_dir.name)
        if not mc_ver:
            continue

        target_mods_folder = mc_dir / "mods" / mc_ver
        target_mods_folder.mkdir(parents=True, exist_ok=True)
        desired_arg = f"-Dfabric.modsFolder=${{game_directory}}/mods/{mc_ver}"

        args = data.setdefault("arguments", {})
        jvm = args.setdefault("jvm", [])
        if not isinstance(jvm, list):
            continue

        already_ok = False
        uses_dict = any(isinstance(x, dict) for x in jvm)
        new_jvm = []
        for item in jvm:
            if isinstance(item, str):
                if item.startswith("-Dfabric.modsFolder="):
                    if item == desired_arg:
                        already_ok = True
                    continue
                new_jvm.append(item)
            elif isinstance(item, dict) and isinstance(item.get("value"), str) and item["value"].startswith("-Dfabric.modsFolder="):
                if item["value"] == desired_arg:
                    already_ok = True
                continue
            else:
                new_jvm.append(item)

        if already_ok:
            logs.append(f"[OK] {ver_dir.name} -> mods/{mc_ver}")
            continue

        new_jvm.append({"value": desired_arg} if uses_dict else desired_arg)
        args["jvm"] = new_jvm

        bak_path = json_path.with_suffix(".json.bak")
        if not bak_path.exists():
            shutil.copy2(str(json_path), str(bak_path))
        json_path.write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding="utf-8")
        logs.append(f"[Patched] {ver_dir.name} -> mods/{mc_ver}")

    return logs


def organize_mods_folder(mc_dir: Path, scan_subfolders: bool = True) -> list[str]:
    mods_dir = mc_dir / "mods"
    rp_dir = mc_dir / "resourcepacks"
    mods_dir.mkdir(parents=True, exist_ok=True)
    for folder, _ in VERSION_FOLDERS:
        (mods_dir / folder).mkdir(parents=True, exist_ok=True)

    logs: list[str] = []

    def process_file(f: Path, expected_folder: str | None = None):
        if not (f.name.lower().endswith(".jar") or f.name.lower().endswith(".jar.disabled") or f.name.lower().endswith(".zip")):
            return
        ftype, candidates, reason = classify_file(f)
        if ftype == "resourcepack":
            folder = candidates[0] if candidates else ""
            dest_rp = rp_dir / folder if folder else rp_dir
            moved = move_safe(f, dest_rp)
            logs.append(f"[ResourcePack -> {dest_rp.name}] {moved.name} ({reason})")
        elif ftype == "mod" and candidates:
            if expected_folder and expected_folder in candidates:
                return
            folder = candidates[0]
            dest = mods_dir / folder
            moved = move_safe(f, dest)
            logs.append(f"[Mod -> mods/{folder}] {moved.name} ({reason})")

    # 1. Always organize loose files at root mods/
    for item in list(mods_dir.iterdir()):
        if item.is_file():
            process_file(item, expected_folder=None)

    # 2. Optionally fix misplaced files inside version subfolders
    if scan_subfolders:
        for sub in list(mods_dir.iterdir()):
            if sub.is_dir() and not sub.name.startswith("_"):
                for item in list(sub.iterdir()):
                    if item.is_file():
                        process_file(item, expected_folder=sub.name)

    return logs


class NovaModManagerApp:
    def __init__(self, mc_dir: Path):
        self.mc_dir = mc_dir
        self.mods_dir = mc_dir / "mods"
        self.watching = False

        self.root = tk.Tk()
        self.root.title("NovaClient — Quan Ly & Phan Loai Mod Theo Phien Ban")
        self.root.geometry("820x580")
        self.root.configure(bg="#0F131C")

        self.selected_version = tk.StringVar(value="1.8.9")
        self.add_mode = tk.StringVar(value="auto")  # 'auto' or 'selected'
        self.auto_watch = tk.BooleanVar(value=True)

        self._build_ui()
        self.refresh_mod_list()
        self.root.after(1500, self._watch_tick)

    def _build_ui(self):
        style = ttk.Style()
        style.theme_use("clam")
        style.configure("TCombobox", fieldbackground="#171E2C", background="#1E293B", foreground="#F8FAFC")

        # Header
        header = tk.Frame(self.root, bg="#141A27", height=54)
        header.pack(fill="x")
        tk.Label(header, text="NOVACLIENT MOD MANAGER", fg="#60A5FA", bg="#141A27", font=("Segoe UI", 13, "bold")).pack(side="left", padx=14, pady=12)
        tk.Label(header, text=f"GameDir: {self.mc_dir}", fg="#94A3B8", bg="#141A27", font=("Segoe UI", 9)).pack(side="right", padx=14)

        # Controls bar
        ctrl = tk.Frame(self.root, bg="#0F131C", pady=10)
        ctrl.pack(fill="x", padx=14)

        tk.Label(ctrl, text="Ban dang chon:", fg="#E2E8F0", bg="#0F131C", font=("Segoe UI", 10, "bold")).grid(row=0, column=0, sticky="w")
        folders = self._get_available_folders()
        self.ver_combo = ttk.Combobox(ctrl, textvariable=self.selected_version, values=folders, state="readonly", width=22)
        self.ver_combo.grid(row=0, column=1, padx=(6, 16))
        self.ver_combo.bind("<<ComboboxSelected>>", lambda e: self.refresh_mod_list())

        tk.Label(ctrl, text="Khi them mod:", fg="#E2E8F0", bg="#0F131C", font=("Segoe UI", 10, "bold")).grid(row=0, column=2, sticky="w")
        tk.Radiobutton(ctrl, text="Tu dong phan loai", variable=self.add_mode, value="auto", bg="#0F131C", fg="#34D399", selectcolor="#171E2C", activebackground="#0F131C").grid(row=0, column=3, padx=6)
        tk.Radiobutton(ctrl, text="Vao ban dang chon", variable=self.add_mode, value="selected", bg="#0F131C", fg="#60A5FA", selectcolor="#171E2C", activebackground="#0F131C").grid(row=0, column=4, padx=6)

        # Action buttons
        btns = tk.Frame(self.root, bg="#0F131C")
        btns.pack(fill="x", padx=14, pady=(0, 8))

        self._btn(btns, "+ Them Mod (.jar / .zip)", "#2563EB", self.add_mods_dialog).pack(side="left", padx=(0, 8))
        self._btn(btns, "Quet & Phan loai mods/", "#059669", self.run_organize).pack(side="left", padx=(0, 8))
        self._btn(btns, "Cau hinh Launcher (-Dfabric.modsFolder)", "#7C3AED", self.run_patch_launcher).pack(side="left", padx=(0, 8))
        self._btn(btns, "Mo thu muc mod", "#334155", self.open_selected_folder).pack(side="left", padx=(0, 8))

        tk.Checkbutton(
            btns, text="Tu dong phan loai khi tha file vao mods/",
            variable=self.auto_watch, bg="#0F131C", fg="#FACC15",
            selectcolor="#171E2C", activebackground="#0F131C"
        ).pack(side="right")

        # Mod list for selected version
        list_frame = tk.Frame(self.root, bg="#131824", highlightbackground="#243046", highlightthickness=1)
        list_frame.pack(fill="both", expand=True, padx=14, pady=(0, 8))

        self.list_label = tk.Label(list_frame, text="Danh sach mod:", fg="#F8FAFC", bg="#141A27", anchor="w", padx=10, pady=6, font=("Segoe UI", 10, "bold"))
        self.list_label.pack(fill="x")

        self.listbox = tk.Listbox(list_frame, bg="#131824", fg="#E2E8F0", selectbackground="#1E3A8A", font=("Consolas", 10), borderwidth=0, highlightthickness=0)
        self.listbox.pack(side="left", fill="both", expand=True, padx=6, pady=6)

        sb = tk.Scrollbar(list_frame, command=self.listbox.yview)
        sb.pack(side="right", fill="y")
        self.listbox.config(yscrollcommand=sb.set)

        # Bottom mod actions + log
        bot = tk.Frame(self.root, bg="#0F131C")
        bot.pack(fill="x", padx=14, pady=(0, 10))
        self._btn(bot, "Bat / Tat Mod", "#1D4ED8", self.toggle_selected_mod).pack(side="left", padx=(0, 8))
        self._btn(bot, "Xoa Mod", "#B91C1C", self.delete_selected_mod).pack(side="left", padx=(0, 8))
        self._btn(bot, "Lam moi", "#334155", self.refresh_mod_list).pack(side="left")

        self.status_lbl = tk.Label(bot, text="San sang.", fg="#94A3B8", bg="#0F131C", font=("Segoe UI", 9))
        self.status_lbl.pack(side="right")

    @staticmethod
    def _btn(parent, text, color, cmd):
        return tk.Button(parent, text=text, bg=color, fg="#FFFFFF", relief="flat", padx=10, pady=5, font=("Segoe UI", 9, "bold"), command=cmd, cursor="hand2")

    def _get_available_folders(self) -> list[str]:
        folders = [f for f, _ in VERSION_FOLDERS]
        if self.mods_dir.is_dir():
            for d in sorted(self.mods_dir.iterdir()):
                if d.is_dir() and not d.name.startswith("_") and d.name not in folders:
                    folders.append(d.name)
        return folders

    def _current_mod_dir(self) -> Path:
        p = self.mods_dir / self.selected_version.get()
        p.mkdir(parents=True, exist_ok=True)
        return p

    def refresh_mod_list(self):
        cur = self._current_mod_dir()
        self.ver_combo["values"] = self._get_available_folders()
        self.listbox.delete(0, tk.END)
        files = sorted([f for f in cur.iterdir() if f.is_file()], key=lambda p: p.name.lower())
        for f in files:
            tag = "[TAT] " if f.name.endswith(".disabled") else "[BAT] "
            self.listbox.insert(tk.END, tag + f.name)
        self.list_label.config(text=f"Thu muc: mods/{self.selected_version.get()}/  ({len(files)} file)")

    def add_mods_dialog(self):
        paths = filedialog.askopenfilenames(
            title="Chon file Mod (.jar / .zip)",
            filetypes=[("Minecraft Mods / Packs", "*.jar *.zip"), ("All files", "*.*")]
        )
        if not paths:
            return
        added = []
        mode = self.add_mode.get()
        for raw in paths:
            src = Path(raw)
            if mode == "selected":
                dst = copy_safe(src, self._current_mod_dir())
                added.append(f"{dst.name} -> mods/{self.selected_version.get()}")
            else:
                ftype, candidates, reason = classify_file(src)
                folder = candidates[0] if candidates else ""
                if ftype == "resourcepack":
                    dest_dir = (self.mc_dir / "resourcepacks" / folder) if folder else (self.mc_dir / "resourcepacks")
                    dst = copy_safe(src, dest_dir)
                    added.append(f"{dst.name} -> resourcepacks/{folder} ({reason})")
                elif ftype == "mod" and folder:
                    dst = copy_safe(src, self.mods_dir / folder)
                    added.append(f"{dst.name} -> mods/{folder} ({reason})")
                else:
                    dst = copy_safe(src, self._current_mod_dir())
                    added.append(f"{dst.name} -> mods/{self.selected_version.get()} (mac dinh ban dang chon)")
        self.refresh_mod_list()
        self.status_lbl.config(text=f"Da them {len(added)} file.")
        messagebox.showinfo("Hoan tat them mod", "\n".join(added))

    def run_organize(self):
        logs = organize_mods_folder(self.mc_dir, scan_subfolders=True)
        self.refresh_mod_list()
        msg = "\n".join(logs) if logs else "Tat ca mod da o dung thu muc phien ban."
        self.status_lbl.config(text=f"Da phan loai {len(logs)} file.")
        messagebox.showinfo("Ket qua phan loai", msg)

    def run_patch_launcher(self):
        logs = patch_fabric_version_jsons(self.mc_dir)
        msg = "\n".join(logs) if logs else "Khong tim thay profile Fabric nao trong versions/."
        self.status_lbl.config(text="Da cap nhat cau hinh Launcher.")
        messagebox.showinfo("Cau hinh Launcher", msg)

    def open_selected_folder(self):
        os.startfile(str(self._current_mod_dir()))

    def _get_selected_file(self) -> Path | None:
        sel = self.listbox.curselection()
        if not sel:
            return None
        entry = self.listbox.get(sel[0])
        filename = entry[6:]  # strip '[BAT] ' or '[TAT] '
        p = self._current_mod_dir() / filename
        return p if p.exists() else None

    def toggle_selected_mod(self):
        f = self._get_selected_file()
        if not f:
            return
        if f.name.endswith(".disabled"):
            target = f.with_name(f.name[:-9])
        else:
            target = f.with_name(f.name + ".disabled")
        f.rename(target)
        self.refresh_mod_list()

    def delete_selected_mod(self):
        f = self._get_selected_file()
        if not f:
            return
        if messagebox.askyesno("Xac nhan", f"Xoa file {f.name}?"):
            f.unlink()
            self.refresh_mod_list()

    def _watch_tick(self):
        try:
            if self.auto_watch.get() and self.mods_dir.is_dir():
                root_files = [f for f in self.mods_dir.iterdir() if f.is_file() and (f.name.lower().endswith(".jar") or f.name.lower().endswith(".zip"))]
                if root_files:
                    if self.add_mode.get() == "selected":
                        for f in root_files:
                            move_safe(f, self._current_mod_dir())
                        self.status_lbl.config(text=f"Auto: Da chuyen {len(root_files)} file vao mods/{self.selected_version.get()}")
                    else:
                        logs = organize_mods_folder(self.mc_dir, scan_subfolders=False)
                        if logs:
                            self.status_lbl.config(text=f"Auto: Da phan loai {len(logs)} file moi")
                    self.refresh_mod_list()
        except Exception:
            pass
        self.root.after(1500, self._watch_tick)

    def run(self):
        self.root.mainloop()


if __name__ == "__main__":
    if "--auto-organize" in sys.argv:
        targets = [d for d in (TLAUNCHER_GAME_DIR, DOT_MC_DIR) if d.is_dir()]
        for target_dir in targets:
            print(f"=== {target_dir} ===")
            org_logs = organize_mods_folder(target_dir, scan_subfolders=True)
            patch_logs = patch_fabric_version_jsons(target_dir)
            for line in org_logs + patch_logs:
                print(line)
    else:
        NovaModManagerApp(DEFAULT_MC_DIR).run()
