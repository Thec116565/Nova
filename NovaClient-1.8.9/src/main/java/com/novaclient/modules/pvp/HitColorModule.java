package com.novaclient.modules.pvp;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Customizes the damage flash tint rendered on hit entities.
 */
public class HitColorModule extends Module {
    public final Setting.ColorSetting hitColor = addSetting(
        new Setting.ColorSetting("hit_color", "Màu Nháy Sát Thương", "Màu phủ lên mục tiêu khi bị đánh trúng", 0x663B82F6));

    public HitColorModule() {
        super("hit_color", "Màu Khi Đánh Trúng", "Đổi màu nháy đỏ mặc định trên đối thủ khi nhận sát thương.", Category.PVP, false);
    }

    public float getRed() {
        return ((hitColor.getArgb() >> 16) & 0xFF) / 255.0f;
    }

    public float getGreen() {
        return ((hitColor.getArgb() >> 8) & 0xFF) / 255.0f;
    }

    public float getBlue() {
        return (hitColor.getArgb() & 0xFF) / 255.0f;
    }

    public float getAlpha() {
        return ((hitColor.getArgb() >> 24) & 0xFF) / 255.0f;
    }
}
