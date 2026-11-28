# Antigravity Autonomous Skills Routing Rule

Khi người dùng đưa ra bất kỳ yêu cầu kỹ thuật nào liên quan đến:
- Lập trình, phát triển tính năng (Coding & Feature Implementation)
- Gỡ lỗi, sửa lỗi, phân tích crash/log (Debugging & RCA)
- Kiểm thử, tạo test suite (Testing & QA)
- Tái cấu trúc, tối ưu mã nguồn (Refactoring & Code Quality)
- Thiết kế kiến trúc phần mềm, CSDL, API (Architecture & System Design)
- Tối ưu hiệu năng, bảo mật (Performance & Security)

Agent **BẮT BUỘC TỰ ĐỘNG** thực hiện quy trình điều phối kỹ năng:
1. **Tự động kích hoạt `antigravity-skills-navigator`**: Người dùng KHÔNG CẦN nhớ hay gõ tên skill này. Agent tự động nhận diện ý định và kích hoạt.
2. **Tra cứu & Chọn lọc Skill**: Chạy ngầm `python .agents/skills/antigravity-skills-navigator/scripts/search_skills.py "<từ khóa bài toán>"` để tìm 1–2 kỹ năng chuyên sâu phù hợp nhất từ kho 2.480+ skills.
3. **Nạp On-Demand**: Kích hoạt kỹ năng cần thiết vào phiên làm việc qua `activate_skill.py`.
4. **Thực thi SOP Kỹ thuật nghiêm ngặt**: Đọc `SKILL.md` của kỹ năng được chọn, tuân thủ tuần tự từng bước, luôn chạy lệnh kiểm chứng (verify) thực tế và có kế hoạch rollback rõ ràng.

---

# NovaLauncher Standalone Build & Desktop Deployment Rule

Mỗi khi cập nhật mã nguồn `NovaLauncher/` hoặc build/cập nhật mod `NovaClient` (`NovaClient-1.8.9`, `NovaClient-1.21.11`, `NovaClient-26.1`, `NovaClient-26.2`, `NovaClient-Dist`):
1. **Kiểm tra phiên đang chạy trước khi đẩy file**: Kiểm tra tiến trình `java`/`javaw` (Minecraft) và `NovaLauncher.exe`.
   - **Nếu game hoặc NovaLauncher đang mở**: **TUYỆT ĐỐI KHÔNG** ghi đè file JAR trực tiếp vào `mods/<ver>/` hoặc đóng/ghi đè ngang `NovaLauncher.exe` đang chạy để tránh lỗi `ZipFile MALFORMED` và xung đột giữa phiên. Chỉ build mod vào `NovaClient-Dist/` và chạy `python NovaLauncher/build_launcher.py` để giữ bản build launcher chờ ở `%LOCALAPPDATA%\Programs\NovaLauncher\updates\NovaLauncher.exe.staged` (`pending_launcher_update.json`). Khi người dùng kết thúc phiên hoặc ở lần mở tiếp theo, NovaLauncher sẽ hiển thị thông báo và chỉ áp dụng sau khi người dùng xác nhận (`confirm_updates_before_apply`).
   - **Nếu không có phiên nào đang mở**: Chạy `python NovaLauncher/build_launcher.py` sau khi pass toàn bộ unit test để đóng gói `NovaLauncher.exe` (PyInstaller `--onefile --windowed`) cài ra `%LOCALAPPDATA%\Programs\NovaLauncher\NovaLauncher.exe` và đồng bộ shortcut `NovaLauncher.lnk` tại Windows Known Folder Desktop thực (`[Environment]::GetFolderPath('Desktop')`), không để file `.pyw`/`.bat` rời ngoài Desktop.

---

# Recurring Post-Session Game Log Audit & Optimization Rule

Sau mỗi phiên chơi game (hoặc khi người dùng báo vừa tắt game / yêu cầu kiểm tra định kỳ):
1. Đọc nhanh & kỹ các log phiên mới nhất (`logs/latest.log`, `logs/fml-client-latest.log`), các file `crash-reports/crash-*.txt` và `hs_err_pid*.log` mới phát sinh.
2. Chạy hoặc xác nhận kết quả từ `python NovaLauncher/post_session_optimizer.py` (hệ thống cũng tự chạy hook ngay khi tiến trình game thoát trong `NovaLauncher`) để khắc phục các lỗi crash (mipmap `TextureUtil`, `FastRender`, `NoSuchMethodError`, Java 8u51), tinh chỉnh `optionsof.txt` / `options.txt` / `forge.cfg` bằng encoding `latin-1` giữ nguyên byte `0xA7` (`§`), và tối ưu module hiệu năng trong `config/novaclient/config.json` **nhưng tuyệt đối giữ nguyên toàn bộ Ngoại Trang 3D & HUD của người dùng**.
