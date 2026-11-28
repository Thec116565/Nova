package com.novaclient.modules.pvp;

import com.novaclient.NovaClientMod;
import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * 360-degree camera freelook while holding Left Alt (check server rules before enabling!).
 */
public class PerspectiveModule extends Module {
    public final Setting.BooleanSetting invertPitch = addSetting(
        new Setting.BooleanSetting("invert_pitch", "Đảo Ngược Trục Dọc", "Đảo ngược hướng xoay lên/xuống khi dùng góc nhìn tự do", false));

    private boolean active = false;
    private float cameraYaw = 0.0f;
    private float cameraPitch = 0.0f;
    private int previousThirdPerson = 0;

    public PerspectiveModule() {
        super("freelook", "Góc Nhìn Tự Do (Freelook)", "Giữ Alt Trái để xoay camera 360° quanh nhân vật (lưu ý luật máy chủ).", Category.PVP, false);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || mc.thePlayer == null || mc.gameSettings == null) {
            stopFreelook();
            return;
        }
        boolean held = mc.currentScreen == null && NovaClientMod.KEY_FREELOOK.isKeyDown();
        if (held && !active) {
            active = true;
            cameraYaw = mc.thePlayer.rotationYaw;
            cameraPitch = mc.thePlayer.rotationPitch;
            previousThirdPerson = mc.gameSettings.thirdPersonView;
            mc.gameSettings.thirdPersonView = 1;
        } else if (!held && active) {
            stopFreelook();
        }
    }

    private void stopFreelook() {
        if (active && mc.gameSettings != null) {
            mc.gameSettings.thirdPersonView = previousThirdPerson;
        }
        active = false;
    }

    @Override
    public void onDisable() {
        stopFreelook();
    }

    public boolean isFreelooking() {
        return isEnabled() && active;
    }

    public float getCameraYaw() {
        return cameraYaw;
    }

    public float getCameraPitch() {
        return cameraPitch;
    }

    public void addCameraAngles(float dYaw, float dPitch) {
        cameraYaw += dYaw * 0.15f;
        cameraPitch += (invertPitch.isEnabled() ? dPitch : -dPitch) * 0.15f;
        if (cameraPitch > 90.0f) cameraPitch = 90.0f;
        if (cameraPitch < -90.0f) cameraPitch = -90.0f;
    }
}
