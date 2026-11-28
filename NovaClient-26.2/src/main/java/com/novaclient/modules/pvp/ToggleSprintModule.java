package com.novaclient.modules.pvp;

import com.novaclient.core.BadlionApiManager;
import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class ToggleSprintModule extends Module {
    public final Setting.BooleanSetting toggleSneak = addSetting(
        new Setting.BooleanSetting("toggle_sneak", "T\u1ef1 \u0110\u1ed9ng C\u00fai (Toggle Sneak)", "Nh\u1ea5n 1 l\u1ea7n ph\u00edm C\u00fai \u0111\u1ec3 gi\u1eef tr\u1ea1ng th\u00e1i c\u00fai", false));

    private boolean sprintToggled = true;
    private boolean sneakToggled = false;
    private boolean wasSprintDown = false;
    private boolean wasSneakDown = false;

    public ToggleSprintModule() {
        super("toggle_sprint", "T\u1ef1 \u0110\u1ed9ng Ch\u1ea1y (Toggle Sprint)", "Gi\u1eef tr\u1ea1ng th\u00e1i ch\u1ea1y nhanh kh\u00f4ng c\u1ea7n \u0111\u00e8 ph\u00edm Ctrl.", Category.PVP, true);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || mc.player == null || mc.options == null) return;
        if (mc.gui.screen() != null) {
            wasSprintDown = false;
            wasSneakDown = false;
            return;
        }
        boolean sprintDown = mc.options.keySprint.isDown();
        if (sprintDown && !wasSprintDown) sprintToggled = !sprintToggled;
        wasSprintDown = sprintDown;

        if (sprintToggled && !mc.player.isShiftKeyDown()) {
            mc.options.keySprint.setDown(true);
        }

        if (toggleSneak.isEnabled() && !BadlionApiManager.isToggleSneakLocked()) {
            boolean sneakDown = mc.options.keyShift.isDown();
            if (sneakDown && !wasSneakDown) sneakToggled = !sneakToggled;
            wasSneakDown = sneakDown;
            if (sneakToggled) mc.options.keyShift.setDown(true);
        } else {
            if (sneakToggled && mc.options != null) mc.options.keyShift.setDown(false);
            sneakToggled = false;
        }
    }

    @Override
    public void onDisable() {
        if (mc.options != null) {
            mc.options.keySprint.setDown(false);
            mc.options.keyShift.setDown(false);
        }
        sneakToggled = false;
    }

    public String getDisplayText() {
        if (mc.player == null) return "";
        if (sneakToggled) return "[\u0110ang C\u00fai (T\u1ef1 \u0110\u1ed9ng)]";
        if (sprintToggled) return "[\u0110ang Ch\u1ea1y (T\u1ef1 \u0110\u1ed9ng)]";
        if (mc.player.isSprinting()) return "[\u0110ang Ch\u1ea1y (M\u1eb7c \u0110\u1ecbnh)]";
        return "";
    }
}
