---
name: desktop-webui-launcher
description: >-
  Build a zero-Electron Hybrid Desktop App using Python Starlette + Uvicorn backend
  paired with a high-craft dark-mode Web UI opened in a dedicated Microsoft Edge --app
  window (with browser fallback), including live log streaming and state persistence.
---

# Hybrid Desktop Web-UI Launcher Skill

Use this skill when building a fast, self-contained desktop launcher or control panel on Windows without downloading Electron/Chromium binaries.

## Architecture

1. **Backend (`Starlette` + `Uvicorn`)**
   - Bind strictly to `127.0.0.1` on an ephemeral or configurable port (`127.0.0.1:<port>`).
   - **Windows `pythonw` / `pyw` Guard (CRITICAL)**: When launched via `pyw.exe` or `pythonw.exe` on Windows, `sys.stdout` and `sys.stderr` are `None`, which causes `uvicorn.logging.DefaultFormatter` (`sys.stdout.isatty()`) to throw `AttributeError` and exit silently. Always redirect `None` streams to a local log file before importing/running `uvicorn`, and pass `log_config=None, use_colors=False` to `uvicorn.Config`/`uvicorn.run`.
   - Provide clean JSON REST endpoints (`/api/state`, `/api/launch`, `/api/stop`, `/api/mods/*`, `/api/profiles/*`, `/api/packs/*`, `/api/badlion-policy`, `/api/logs`).
   - Run game subprocesses with `subprocess.Popen` capturing `stdout`/`stderr` into a thread-safe ring buffer (`collections.deque(maxlen=1000)`) exposed to the UI console.
   - Persist launcher preferences (selected gameDir, profile/version, username, RAM MB, JVM flags, theme/locale) in a local JSON config file.

2. **Desktop Window Host (Native WebView2 + `msedge --app=` Fallback)**
   - Primary native host: `pywebview` (`gui="edgechromium"`) using the Windows Edge WebView2 runtime, paired with `SetCurrentProcessExplicitAppUserModelID(...)` and a multi-resolution `.ico` (`icon=str(ico_path)`) plus persistent cache `private_mode=False, storage_path=...`.
   - Fallback host: Detect `msedge.exe` (`Program Files (x86)\Microsoft\Edge\Application\msedge.exe` or `Program Files\...`) or `chrome.exe` and launch `--app=http://127.0.0.1:<port>/ --window-size=1280,820 --user-data-dir=<local_profile_dir>`, or `webbrowser.open()`.

3. **UI Craft & Color Discipline**
   - Use neutral dark charcoal/obsidian surfaces (`#0B0F17`, `#111827`, `#172033`) with a single desaturated accent (`#3B82F6` / `#38BDF8`), avoiding pure `#000000`, neon purple glows, and AI filler text.
   - Use crisp sans-serif + monospace (`Segoe UI Variable` / `Outfit` / `JetBrains Mono` / `Consolas`) for metrics, RAM sliders, FPS stats, and live logs.
   - Always render explicit loading, empty, and inline error states for every interactive workflow.

4. **Standalone `.exe` Packaging & Desktop Deployment (PyInstaller)**
   - Separate frozen read-only bundle paths (`BUNDLE_DIR = Path(getattr(sys, "_MEIPASS", ...))` for `static/` and bundled distributions) from writable user data (`%APPDATA%\.novaclient\launcher` for `launcher_settings.json`, `launcher_runtime.log`, and `.webview_cache`).
   - Package with PyInstaller `--onefile --windowed --icon static/nova_icon.ico --collect-all webview --collect-all clr_loader --collect-all pythonnet`, passing `--add-data static;static` and bundled runtime artifacts.
   - Install the built `.exe` under `%LOCALAPPDATA%\Programs\<AppName>\<AppName>.exe` and deploy the shortcut `<AppName>.lnk` to the real Windows Shell Desktop (`SHGetFolderPathW(CSIDL_DESKTOPDIRECTORY)` — which handles OneDrive Desktop redirection), removing any loose `.pyw`/`.bat` files on Desktop.
