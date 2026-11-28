# Kiểm soát Ngữ cảnh & Tối ưu hóa Token (Token & Context Guard)

Trong Antigravity IDE và CLI, cửa sổ ngữ cảnh (Context Window) là tài nguyên quý giá nhất. Kho lưu trữ `agentic-awesome-skills` chứa hơn 2.400 kỹ năng. Việc nạp toàn bộ danh mục vào ngữ cảnh sẽ gây **tràn token (Context Overload)**, làm chậm tốc độ suy luận và giảm độ chính xác của mô hình.

---

## 1. Cơ chế Tiết lộ Lũy tiến (Progressive Disclosure)

Antigravity áp dụng nguyên lý 2 cấp độ:
- **Cấp độ 1 (Discovery Header)**: Chỉ nạp `name` và `description` từ YAML frontmatter của các skill đang active. Mô hình nắm được kỹ năng tồn tại và khả năng của nó mà không tốn token cho phần thân.
- **Cấp độ 2 (Full Body Ingestion)**: Khi người dùng hoặc mô hình gọi `@skill-name`, lúc đó toàn bộ nội dung chi tiết của `SKILL.md` mới được nạp vào ngữ cảnh để đọc hướng dẫn.

---

## 2. Quy tắc Nạp Chọn Lọc (Selective Activation Discipline)

1. **Nguyên tắc "1 Nhiệm vụ - 1 đến 3 Skills"**:
   - Khi thực hiện một bài toán cụ thể, chỉ kích hoạt tối đa **1 đến 3 skills liên quan trực tiếp** (ví dụ: bài toán kiểm thử API chỉ nạp `api-security-testing` hoặc `pytest-expert`).
2. **Kích hoạt tức thời (On-Demand Activation)**:
   - Thay vì sao chép toàn bộ 2.400 kỹ năng vào `.agents/skills`, hãy giữ chúng trong kho `~/.gemini/skills`.
   - Sử dụng script `activate_skill.py activate <name>` để tạo liên kết Directory Junction khi cần.
3. **Dọn dẹp sau khi hoàn thành (Deactivate on Task Completion)**:
   - Sau khi giải quyết xong bài toán lớn, hủy liên kết các skill chuyên biệt không còn dùng để giải phóng cửa sổ ngữ cảnh:
     ```bash
     python scripts/activate_skill.py deactivate <name>
     ```
4. **Ủy quyền cho Subagent với tác vụ thăm dò nặng**:
   - Đối với việc khảo sát hàng trăm file hoặc chạy test suite phức tạp, ủy quyền cho subagent (`invoke_subagent`) để giữ sạch ngữ cảnh của hội thoại chính.

---

## 3. Ngưỡng Cảnh báo Sức khỏe Ngữ cảnh (Health Thresholds)

| Số lượng Active Skills | Mức độ cảnh báo | Khuyến nghị hành động |
| :--- | :--- | :--- |
| **1 - 7 skills** | 🟢 Tối ưu (Optimal) | Duy trì, hệ thống phản hồi nhanh và chính xác nhất. |
| **8 - 15 skills** | 🟡 Chấp nhận được (Moderate) | Chú ý không nạp thêm các skill trùng lặp danh mục. |
| **> 15 skills** | 🔴 Nguy cơ tràn token (Overload Risk) | Chạy lệnh `status` và `deactivate` các skill không còn sử dụng. |
