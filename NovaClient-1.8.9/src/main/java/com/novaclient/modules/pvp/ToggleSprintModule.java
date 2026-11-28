package com.novaclient.modules.pvp;

import com.novaclient.core.BadlionApiManager;
import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

/**
 * Legit client-side ToggleSprint (and optional ToggleSneak).
 */
public class ToggleSprintModule extends Module {
    public final Setting.BooleanSetting toggleSneak = addSetting(
        new Setting.BooleanSetting("toggle_sneak", "Tự Động Cúi (Toggle Sneak)", "Nhấn 1 lần phím Cúi để giữ trạng thái cúi người", false));

    private boolean sprintToggled = true;
    private boolean sneakToggled = false;
    private boolean wasSprintDown = false;
    private boolean wasSneakDown = false;

    public ToggleSprintModule() {
        super("toggle_sprint", "Tự Động Chạy (Toggle Sprint)", "Tự động giữ trạng thái chạy nhanh mà không cần đè phím Ctrl.", Category.PVP, true);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || mc.thePlayer == null || mc.gameSettings == null) return;

        if (mc.currentScreen != null) {
            wasSprintDown = false;
            wasSneakDown = false;
            return;
        }

        int sprintKey = mc.gameSettings.keyBindSprint.getKeyCode();
        boolean sprintDown = isKeyPhysicallyDown(sprintKey);
        if (sprintDown && !wasSprintDown) {
            sprintToggled = !sprintToggled;
        }
        wasSprintDown = sprintDown;

        if (sprintToggled && !mc.thePlayer.isSneaking()) {
            KeyBinding.setKeyBindState(sprintKey, true);
        } else if (!sprintDown) {
            KeyBinding.setKeyBindState(sprintKey, false);
        }

        if (toggleSneak.isEnabled() && !BadlionApiManager.isToggleSneakLocked()) {
            int sneakKey = mc.gameSettings.keyBindSneak.getKeyCode();
            boolean sneakDown = isKeyPhysicallyDown(sneakKey);
            if (sneakDown && !wasSneakDown) {
                sneakToggled = !sneakToggled;
            }
            wasSneakDown = sneakDown;
            KeyBinding.setKeyBindState(sneakKey, sneakToggled || sneakDown);
        } else {
            if (sneakToggled && mc.gameSettings != null) {
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
            }
            sneakToggled = false;
        }
    }

    @Override
    public void onDisable() {
        if (mc.gameSettings != null) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
        }
        sneakToggled = false;
    }

    private static boolean isKeyPhysicallyDown(int keyCode) {
        return keyCode > 0 && Keyboard.isKeyDown(keyCode);
    }

    public String getDisplayText() {
        if (mc.thePlayer == null) return "";
        if (sneakToggled) return "[Đang Cúi (Tự Động)]";
        if (mc.thePlayer.isSneaking()) return "[Đang Cúi (Giữ Phím)]";
        if (sprintToggled) return "[Đang Chạy (Tự Động)]";
        if (mc.thePlayer.isSprinting()) return "[Đang Chạy (Mặc Định)]";
        return "";
    }
}
