# NovaLauncher — Launcher Hợp Nhất Cho NovaClient (1.8.9 • 1.21.11 • 26.1 • 26.2)

**NovaLauncher** là launcher máy tính (Hybrid Desktop App dùng Python Starlette/Uvicorn + cửa sổ Microsoft Edge `--app`) được thiết kế riêng cho bộ dự án **NovaClient** và **Resource_Packs_Bundle**.

## Tính năng chính
1. **Khởi chạy đa phiên bản tự động định tuyến Java**:
   - `Forge 1.8.9` -> Tự chọn **Java 8**
   - `Fabric 1.21.11` -> Tự chọn **Java 21**
   - `Fabric 26.1` & `Fabric 26.2` -> Tự chọn **Java 25**
   - Tự tách thư mục mod theo phiên bản (`mods/1.8.9`, `-Dfabric.modsFolder=${game_directory}/mods/<ver>`), tự giải nén `natives/*.dll` và hỗ trợ fallback thư viện giữa `.tlauncher/legacy/Minecraft/game`, `.minecraft` và `.novaclient`.
2. **Đồng bộ NovaClient JAR & Kiểm tra Xung đột**:
   - So sánh SHA-256 giữa `NovaClient-Dist` và `mods/<phiên_bản>/`, sync 1-click.
   - Kiểm tra tương thích **OptiFine 1.8.9 M5** (đảm bảo không còn `MixinGuiIngame`), **Arsenic Coexistence** (`Right Ctrl`), và **Fabric API**.
3. **BadlionClientModAPI (`badlion:mods`)**:
   - Toàn bộ 4 bản mod NovaClient (`1.8.9`, `1.21.11`, `26.1`, `26.2`) đều lắng nghe kênh plugin `badlion:mods` để tạm khóa module bị server cấm (giữ nguyên `config.json` cá nhân khi rời server) và hiển thị trạng thái trực tiếp trên Launcher.
   - Tích hợp trình tạo `plugins/BadlionClientModAPI/config.json` cho chủ server.
4. **Profile & Resource Pack**:
   - Chuyển Preset FPS (`Siêu FPS`, `PvP Cân Bằng`, `Đồ Họa Đẹp`) hoặc nạp profile Badlion `.zip` (`info.json` + `data.json`).
   - Cài nhanh 1-click các pack từ `Resource_Packs_Bundle` (`Cosmic_Nebula_FPS_1.8.9.zip`, `Rem_32x_Cosmic_FPS_1.8.9.zip`, `Rem_32x_Sky_Effects_1.8.9.zip`).

## Cách mở Launcher
- Nhấp đúp **`NovaLauncher.bat`** (hoặc chạy `python NovaLauncher/app.py`).
- Dùng **`python NovaLauncher/app.py --headless`** nếu muốn mở qua trình duyệt thường trên `127.0.0.1:39821`.
