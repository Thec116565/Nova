---
name: minecraft-3d-opengl-cosmetics
description: Thiết kế và render vật phẩm ngoại trang 3D kiểu Lunar/Badlion bằng OpenGL Voxel Mesh cho Minecraft 1.8.9 (Cánh đa tầng, Áo choàng, Thú cưng bay, Kiếm/Balo sau lưng, Mũ/Giáp, Hào quang/Aura, Live 3D Player Preview trong GUI và cô lập GL state tương thích ESP).
---
# Minecraft 3D OpenGL Cosmetics & Voxel Modeling Skill

## Nguyên tắc dựng mô hình 3D chuẩn Minecraft (Blockbench / Voxel-Art Grade)
1. **Không dùng mặt phẳng 2D thô sơ (`drawTri`/`drawQuad` phẳng)**:
   - Mọi bộ phận 3D (lông cánh, xương rồng, tinh thể pha lê, kiếm/khiên đeo lưng, balo, thú cưng bay, vương miện, mũ chiến binh) đều phải dựng từ **khối hộp voxel có độ dày 3D (`drawShadedBox`)** có đổ bóng giả lập theo hướng mặt (mặt trên sáng 100%, mặt trước/sau 88%, mặt cạnh 75%, mặt dưới 62%) để tạo chiều sâu khối rõ rệt như mô hình Blockbench.
2. **Đa tầng & Khớp động (Articulated Multi-Joint)**:
   - **Cánh (Wings):** Chia làm tối thiểu 2–3 đốt khớp (`shoulder -> elbow -> tip`) + nhiều dải lông/tinh thể xếp tầng theo góc nghiêng khác nhau, nhấp nhô mượt theo hàm sin và tốc độ di chuyển (`moveSpeed`).
   - **Thú cưng / Đồng hành (Pets & Companions):** Bay lơ lửng bên vai (`+0.55m X, +1.35m Y`), tự nghiêng và quay nhẹ theo nhịp thở, hỗ trợ nhiều bộ phận ghép (đầu, thân, mắt phát sáng, cánh mini, đuôi).
   - **Trang bị lưng (Bodywear):** Balo du hành (thân + nắp + khóa vàng + quai), Song kiếm / Đại kiếm sau lưng (lưỡi kiếm bậc thang voxel + chuôi + bảo vệ tay), Khiên chiến binh.
   - **Hào quang & Hiệu ứng (Auras):** Vòng nước xoáy 3D, đầu lâu bay quanh, dơi bay (Bat Cloud), vòng cầu vồng (Rainbow Ribbon), tia lấp lánh (Sparkles), bóng tối (Darkness Cubes).
3. **Cô lập trạng thái OpenGL tuyệt đối (Zero Conflict với Arsenic / ESP / Shaders)**:
   - Bọc toàn bộ render 3D bằng `GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT)` hoặc lưu/khôi phục tường minh: `texture2D`, `lighting`, `blend`, `cull`, `depthMask`, `color(1,1,1,1)`.
   - Không bật/tắt bừa bãi depth test khi vẽ vật thể rắn (`enableDepth()` + `depthMask(true)`), chỉ tắt `depthMask(false)` cho vòng aura bán trong suốt.
4. **Live 3D Character Preview trong GUI**:
   - Render nhân vật xoay theo con trỏ chuột (hoặc tự xoay mượt) ngay trong tab Cosmetics (`GuiInventory.drawEntityOnScreen`), giúp người chơi xem trước cánh/mũ/balo/aura/pet giống hệt Lunar Client Store.
