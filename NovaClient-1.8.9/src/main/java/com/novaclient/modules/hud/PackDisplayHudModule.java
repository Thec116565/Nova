package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.ResourcePackRepository;

import java.util.List;

/**
 * Displays the currently active resource pack name.
 */
public class PackDisplayHudModule extends HudModule {
    public PackDisplayHudModule() {
        super("hud_pack", "Tên Gói Tài Nguyên", "Hiển thị tên gói Resource Pack đang kích hoạt.", Category.HUD, false, 0.99f, 0.01f);
    }

    @Override
    public int getBaseWidth() {
        return 124;
    }

    @Override
    public int getBaseHeight() {
        return 16;
    }

    @Override
    protected void render(ScaledResolution sr) {
        String pack = "Mặc định";
        List<ResourcePackRepository.Entry> entries = mc.getResourcePackRepository().getRepositoryEntries();
        if (!entries.isEmpty()) {
            pack = entries.get(entries.size() - 1).getResourcePackName();
            pack = pack.replaceAll("(?i)\u00a7k", "").trim();
            if (pack.endsWith(".zip")) {
                pack = pack.substring(0, pack.length() - 4);
            }
            if (pack.length() > 18) {
                pack = pack.substring(0, 17) + "...";
            }
        }
        drawBoxedText(pack, getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(ScaledResolution sr) {
        drawBoxedText("Cosmic Nebula 16x", getBaseWidth(), getBaseHeight());
    }
}
