# Tiêu chuẩn Thực thi SOP Kỹ thuật (Antigravity Technical SOP Standard)

Tài liệu này quy định quy trình chuẩn (Standard Operating Procedure) khi Antigravity Skills Navigator điều phối và thực thi một kỹ năng từ kho `agentic-awesome-skills`.

---

## 1. Nguyên tắc Cốt lõi (Golden Rules)
1. **Không bỏ sót bước kiểm chứng (Verification Never Skipped)**: Mọi thao tác chỉnh sửa mã nguồn, cấu hình hoặc triển khai bắt buộc phải có lệnh kiểm tra kết quả (test runner, build check, syntax linter, log inspection).
2. **Kế hoạch Rollback chủ động (Always Have a Rollback Plan)**: Trước khi thực thi bất kỳ thay đổi mang tính phá vỡ (breaking changes, migrations, mass refactoring), phải xác định điểm khôi phục (git status, stash, snapshot hoặc backup).
3. **Giữ gìn mã nguồn xung quanh (Preserve Unrelated Context)**: Tuyệt đối không xóa comment, refactor lan man ra ngoài phạm vi nhiệm vụ được giao.
4. **Minh bạch trạng thái (Execution Transparency)**: Báo cáo rõ ràng giai đoạn đang thực hiện theo format `[Phase N/Total]`.

---

## 2. Quy trình 5 Giai đoạn Thực thi SOP

```
┌─────────────────┐     ┌──────────────────┐     ┌──────────────────┐
│  Phase 1:       │ ──> │  Phase 2:        │ ──> │  Phase 3:        │
│  Intake & Scope │     │  SOP Alignment   │     │  Atomic Changes  │
└─────────────────┘     └──────────────────┘     └──────────────────┘
                                                           │
                                                           ▼
┌─────────────────┐     ┌──────────────────┐     ┌──────────────────┐
│  Phase 5:       │ <── │  Phase 4b:       │ <── │  Phase 4a:       │
│  Post-Audit     │     │  Rollback (Fail) │     │  Verification    │
└─────────────────┘     └──────────────────┘     └──────────────────┘
```

### Phase 1: Tiếp nhận & Xác định Phạm vi (Intake & Scope)
- Đọc kỹ yêu cầu bài toán từ người dùng.
- Xác định môi trường thực thi (Hệ điều hành: Windows, PowerShell; runtime: Node, Python, Java, Rust...).
- Kiểm tra trạng thái hiện tại của workspace (`git status`, kiểm tra branch, file dở dang).

### Phase 2: Đối soát Quy trình trong `SKILL.md` (SOP Alignment)
- Đọc toàn bộ nội dung `SKILL.md` của skill đã chọn.
- Liệt kê các điều kiện tiên quyết (Preconditions), ranh giới cấp phép (Approval Boundaries) và các bước bắt buộc.
- Nhận diện các lệnh helper script có sẵn trong thư mục `scripts/` của skill.

### Phase 3: Thực thi Nguyên tử (Atomic Execution)
- Tiến hành từng bước một. Không gộp quá nhiều thay đổi lớn vào một lần chỉnh sửa.
- Nếu cần chạy lệnh bên ngoài:
  - Kiểm tra xem lệnh có an toàn không (read-only vs write/destructive).
  - Không vượt quyền hoặc bypass các rào chắn bảo mật.

### Phase 4: Kiểm chứng & Xử lý Lỗi (Verification & Rollback)
- **Bước 4a - Verification**:
  - Chạy test suite tương ứng (`pytest`, `npm test`, `gradle test`, `cargo test`, linter).
  - Kiểm tra mã thoát (Exit code) và log chi tiết.
- **Bước 4b - Rollback Protocol (Nếu xảy ra lỗi)**:
  - Nếu bước kiểm chứng thất bại và nguyên nhân do bản sửa lỗi gây lỗi phụ:
    1. Lập tức dừng chuỗi hành động tiếp theo.
    2. Khôi phục lại trạng thái trước khi sửa (`git checkout -- <file>` hoặc revert khối code vừa thêm).
    3. Phân tích nguyên nhân gốc rễ (Root Cause Analysis - RCA) thay vì "chắp vá" thêm lỗi mới.

### Phase 5: Hậu kiểm & Báo cáo (Post-Audit & Closure)
- Kiểm tra lại các file chưa được lưu hoặc file rác sinh ra trong quá trình chạy.
- Thu gọn context: Nếu skill được nạp tạm thời chỉ cho 1 tác vụ đơn lẻ, giải phóng (deactivate) sau khi hoàn tất.
