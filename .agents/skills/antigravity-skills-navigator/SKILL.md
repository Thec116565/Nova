---
name: antigravity-skills-navigator
description: >-
  Kỹ năng Master duy nhất tích hợp toàn bộ kho hơn 2.370 kỹ năng từ agentic-awesome-skills.
  Tự động tra cứu từ file chỉ mục skills_index.json, đọc trực tiếp tài liệu SKILL.md chuyên biệt
  và thực thi theo đúng quy trình kỹ thuật SOP chuẩn mà người dùng không cần nhớ tên skill hay gõ lệnh.
---

# Antigravity Skills Navigator (Master Bridge)

Đây là **Kỹ năng Master Duy Nhất** đóng vai trò cầu nối thông minh tới toàn bộ kho hơn **2.370 kỹ năng** được lưu trữ cục bộ tại `C:\Users\Administrator\.gemini\skills`.

---

## Cơ chế Vận hành Tự động (Zero Manual Effort)

Người dùng **KHÔNG CẦN** làm bất kỳ thao tác nào (không cần gõ terminal, không cần nhớ tên skill, không cần dùng `@`).

```
┌────────────────────────┐
│  Người dùng gửi câu hỏi │ (ví dụ: "fix memory leak nodejs", "thiết kế db postgres")
└────────────────────────┘
            │
            ▼
┌────────────────────────┐
│ 1. Tra cứu Chỉ mục Nhanh│ ──> Đọc từ resources/skills_index.json (< 10ms)
└────────────────────────┘
            │
            ▼
┌────────────────────────┐
│ 2. Đọc SKILL.md Chuyên gia│ ──> Đọc trực tiếp file SKILL.md của skill phù hợp qua tool read_file
└────────────────────────┘
            │
            ▼
┌────────────────────────┐
│ 3. Thực thi SOP Chuẩn  │ ──> Làm tuần tự từng bước, kiểm chứng thực tế và có rollback
└────────────────────────┘
```

---

## Hướng dẫn Xử lý cho AI Agent

Khi người dùng đưa ra một bài toán kỹ thuật (Coding, Debug, Test, Architecture, Security, Refactor):

1. **Tra cứu kỹ năng phù hợp**:
   - Chạy lệnh tìm kiếm nhanh:
     ```powershell
     python .agents/skills/antigravity-skills-navigator/scripts/search_skills.py "<từ khóa bài toán>" --json
     ```
   - Hoặc đọc trực tiếp từ [skills_index.json](./resources/skills_index.json).

2. **Nạp tri thức chuyên gia tức thì**:
   - Sử dụng tool `read_file` để đọc nội dung file `SKILL.md` của skill được chọn từ đường dẫn được trả về (ví dụ: `C:\Users\Administrator\.gemini\skills\<tên-skill>\SKILL.md`).

3. **Áp dụng quy trình SOP**:
   - Tuân thủ toàn bộ các bước, quy tắc và script của skill đó.
   - Luôn chạy lệnh kiểm chứng thực tế (terminal test/build/lint) trước khi báo cáo hoàn thành.
   - Bảo toàn mã nguồn không liên quan và sẵn sàng rollback nếu có lỗi.
