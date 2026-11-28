# 🌟 Nova Ecosystem

Hệ sinh thái toàn diện dành cho Minecraft Java Edition, bao gồm trình khởi chạy hiện đại **NovaLauncher** và các phiên bản client **NovaClient** (1.8.9 Forge, 1.21.11 Fabric, 26.x Fabric).

---

## 🚀 Thành phần chính

### 1. [NovaLauncher](file:///D:/mod/files/Resource_Packs_Bundle/NovaLauncher)
- **Kiến trúc**: Hybrid Desktop App (Python Starlette + Uvicorn kết hợp giao diện WebUI phong cách Badlion / Modern Dark).
- **Tính năng nổi bật**:
  - Quản lý tài khoản Minecraft (Offline & Online).
  - Khởi chạy game đa phiên bản, tự động định tuyến JDK (Java 8 cho 1.8.9, Java 21/25 cho các phiên bản mới).
  - Tự động cách ly thư mục mod (`mods/<ver>`), kiểm tra toàn vẹn file JAR và tương thích.
  - Tích hợp công cụ **Chỉnh Giao Diện (UI Scale)** từ Launcher đồng bộ vào cấu hình in-game.
  - Cơ chế tự động dọn dẹp xung đột (FDPClient, file lỗi, crash recovery).

### 2. [NovaClient-1.8.9](file:///D:/mod/files/Resource_Packs_Bundle/NovaClient-1.8.9)
- **Nền tảng**: Minecraft Forge 1.8.9 (MCP 9.19).
- **Tính năng nổi bật**:
  - **Chỉnh Giao Diện (UI Scale)**: Độc lập tùy chỉnh tỷ lệ Menu (+25%), Túi đồ (+50%), Cửa hàng (+50%), Thanh công cụ (Hotbar & Máu/Giáp).
  - **Ngoại Trang 3D**: Cánh rồng/thiên thần, Áo choàng, Balo/Kiếm sau lưng, Thú cưng bay, Mũ 3D, Hào quang quanh người.
  - **Bảo Vệ HUD**: Cô lập ma trận GL chuyên sâu, tương thích hoàn toàn với Arsenic Client và OptiFine M5 mà không làm xô lệch giao diện phụ trợ.
  - **Tối Ưu Hiệu Năng**: Entity Culling, TileEntity Culling, MemoryFix, chống crash `GuiScreenResourcePacks` với Mixin 0.6.12.

### 3. [NovaClient Modern](file:///D:/mod/files/Resource_Packs_Bundle)
- `NovaClient-1.21.11`: Fabric 1.21.11
- `NovaClient-26.1`: Fabric 26.1
- `NovaClient-26.2`: Fabric 26.2

### 4. [NovaClient-Dist](file:///D:/mod/files/Resource_Packs_Bundle/NovaClient-Dist)
- Thư mục phân phối chứa các bản build JAR đã được kiểm thử, sẵn sàng thả vào thư mục `mods/` để chơi ngay.

---

## 🛠️ Hướng dẫn cài đặt & phát triển

### Chạy NovaLauncher
```powershell
cd NovaLauncher
python -m venv venv
.\venv\Scripts\activate
pip install -r requirements.txt # hoặc pyproject
python app.py
```

### Biên dịch NovaClient-1.8.9
```powershell
cd NovaClient-1.8.9
.\gradlew build
```

File JAR đầu ra sẽ được tạo tại `build/libs/` và tự động đồng bộ vào `NovaClient-Dist/1.8.9-Forge/`.
