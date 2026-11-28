# NovaClient — Bộ Multi-Version (1.8.9 • 1.21.11 • 26.1 • 26.2)

Tất cả các phiên bản đều tích hợp:
1. **Phân hóa thư mục Resource Pack (Subfolder Browser):** Hiển thị thư mục con ngay trong màn hình `Resource Packs` (`[Folder] ...`, `[.. Quay lại]`) — bạn có thể chia pack thành `resourcepacks/1.8.9/`, `resourcepacks/1.21.11/`, `resourcepacks/26.1/`, `resourcepacks/PvP/`, `resourcepacks/FPS/` mà vẫn giữ nguyên các pack đang chọn khi chuyển thư mục.
2. **Chống tràn RAM & Crash khi đổi Pack (Anti-OOM Pack Reload):**
   - Tự động thu nhỏ icon `pack.png` quá lớn (`> 64x64` -> `64x64`).
   - Dọn texture icon của pack chưa chọn khi đóng màn hình Resource Packs.
   - Chống double-reload khi bấm nhanh và dọn heap sau khi reload pack.
   - Hỗ trợ bỏ qua cảnh báo `pack_format` khác phiên bản (giúp duyệt pack chéo đời không bị văng hay báo đỏ).
3. **FPS Boost Engine + HUD Badlion-style + Menu (`Right Ctrl` / `/nc`):**
   - Menu quản lý hiện đại (`Right Ctrl` — không đụng `Right Shift` của Arsenic), kéo thả HUD (`Edit HUD`), 3 profile FPS 1-click (`Ultra FPS`, `Balanced PvP`, `Quality+` hoặc phím `F7`).

---

## Cách cài đặt cho từng phiên bản (tránh lỗi không vào được game)

| Phiên bản | Mod Loader cần cài | File JAR copy vào thư mục `mods` | Ghi chú |
|---|---|---|---|
| **1.8.9** | Forge `1.8.9-11.15.1.2318` (Java 8) | `1.8.9-Forge/NovaClient-1.8.9-1.0.0.jar` | Kèm **1.7 Visuals**, **Cosmetics 3D**, **Injection Optimizer**, **TNT Timer**, **Mouse Delay Fix** |
| **1.21.11** | Fabric Loader `>=0.16` + `Fabric API 0.141.6+1.21.11` | `1.21.11-Fabric/NovaClient-1.21.11-1.0.0.jar` | Dùng chung ổn với `Arsenic 1.21.11` / `Sodium` |
| **26.1** | Fabric Loader `>=0.19` + `Fabric API 0.145.1+26.1` | `26.1-Fabric/NovaClient-26.1-1.0.0.jar` | Dùng cho profile `26.1` |
| **26.2** | Fabric Loader `>=0.19` + `Fabric API 0.155.2+26.2` | `26.2-Fabric/NovaClient-26.2-1.0.0.jar` | Dùng cho profile `26.2` |

> **Lưu ý quan trọng:** Hãy tách thư mục `mods` theo từng phiên bản trên launcher (ví dụ không để file `fabric-api-...+26.2.jar` nằm trong `.minecraft/mods/1.8.9/` hoặc để lẫn mod `1.8.9` với `1.21.11`/`26.1`/`26.2` trong cùng 1 folder `mods/`), nếu không game sẽ lỗi loader khi khởi động.
