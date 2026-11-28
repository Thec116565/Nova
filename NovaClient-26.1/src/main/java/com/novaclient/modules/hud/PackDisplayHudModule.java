package com.novaclient.modules.hud;

import com.novaclient.core.HudModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public class PackDisplayHudModule extends HudModule {
    public PackDisplayHudModule() {
        super("hud_pack", "T\u00ean G\u00f3i T\u00e0i Nguy\u00ean", "Hi\u1ec3n th\u1ecb t\u00ean g\u00f3i Resource Pack \u0111ang k\u00edch ho\u1ea1t.", false, 0.99f, 0.01f);
    }

    @Override public int getBaseWidth() { return 124; }
    @Override public int getBaseHeight() { return 16; }

    @Override
    protected void render(GuiGraphicsExtractor g) {
        String name = "M\u1eb7c \u0111\u1ecbnh";
        List<String> ids = new ArrayList<>(mc.getResourcePackRepository().getSelectedIds());
        for (int i = ids.size() - 1; i >= 0; i--) {
            String id = ids.get(i);
            if ("vanilla".equals(id) || "fabric".equals(id)) continue;
            name = id.startsWith("file/") ? id.substring(5) : id;
            if (name.endsWith(".zip")) name = name.substring(0, name.length() - 4);
            if (name.length() > 18) name = name.substring(0, 17) + "...";
            break;
        }
        drawBoxedText(g, name, getBaseWidth(), getBaseHeight());
    }
}
