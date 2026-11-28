---
name: minecraft-189-fps-memory
description: Tối ưu hiệu năng và RAM chuyên sâu cho Minecraft 1.8.9 Forge (MemoryFix dọn rác khi đổi sảnh, Raycast Entity Occlusion Culling sau tường, HitDelayFix, FastMath LUT, và chống xung đột với Java Agent inject như Arsenic).
---
# Minecraft 1.8.9 Deep FPS & Memory Optimization Skill

## Checklist tối ưu tương đương bộ mod MemoryFix + FoamFix + EntityCulling + MouseDelayFix + HitDelayFix + HurtAnimationRemover
1. **MemoryFix (Chống tràn RAM khi đổi server/sảnh):**
   - Lắng nghe `FMLNetworkEvent.ClientDisconnectionFromServerEvent` & `WorldEvent.Unload`: dọn các cache nội bộ, giải phóng `RenderGlobal` / texture tạm không dùng, và chạy thu gom rác nhẹ khi heap vượt ngưỡng `> 70%`.
2. **Behind-Wall Occlusion Culling (tương tự `entityculling`):**
   - Với `TileEntity` và `Entity` không phải `EntityPlayer` (hoặc tùy chọn kiểm tra che khuất sau block đặc bằng raycast nhanh có cache theo `totalWorldTime` + entityId), bỏ qua vẽ nếu tia nhìn từ mắt camera tới các góc AABB bị block đặc (`isOpaqueCube()`) chắn hoàn toàn.
   - **Lưu ý tương thích Arsenic ESP:** Không bao giờ cull `EntityPlayer` khi tùy chọn giữ ESP đang bật (`neverCullPlayers = true` mặc định), để ESP/Nametag của Arsenic luôn hiện chính xác.
3. **HitDelayFix & MouseDelayFix:**
   - `MouseDelayFix`: Trả về `getVectorForRotation(pitch, yaw)` trực tiếp cho `EntityPlayerSP` trong `EntityLivingBase.getLook` để triệt tiêu độ trễ 1 tick.
   - `HitDelayFix`: Tùy chọn reset `Minecraft.leftClickCounter = 0` khi đánh hụt (tương đương HitDelayFix.jar), cho phép bật/tắt độc lập để không cản trở nếu người dùng dùng module combat của Arsenic.
4. **HurtAnimationRemover (`NoHurtCam`):**
   - Hủy `EntityRenderer.hurtCameraEffect` khi bật.
5. **ToggleSprint / ToggleSneak:**
   - Tích hợp sẵn, không cần cài thêm Powns ToggleSneak.
