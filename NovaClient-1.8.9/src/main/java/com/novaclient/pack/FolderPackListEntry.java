package com.novaclient.pack;

import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.ResourcePackListEntry;

import java.io.File;

/**
 * Clickable folder row inside the Available Resource Packs list.
 */
public class FolderPackListEntry extends ResourcePackListEntry {
    private final File targetFolder;
    private final boolean isParentBack;
    private final String title;
    private final String subtitle;

    public FolderPackListEntry(GuiScreenResourcePacks owner, File targetFolder, boolean isParentBack, int packCount) {
        super(owner);
        this.targetFolder = targetFolder;
        this.isParentBack = isParentBack;
        if (isParentBack) {
            this.title = "\u00a7b\u00a7l.. [Quay l\u1ea1i th\u01b0 m\u1ee5c cha]";
            this.subtitle = "\u00a77Nh\u1ea5n \u0111\u1ec3 tr\u1edf v\u1ec1";
        } else {
            this.title = "\u00a7e\u00a7l[Th\u01b0 m\u1ee5c] \u00a7f" + targetFolder.getName();
            this.subtitle = "\u00a77" + packCount + " g\u00f3i - Nh\u1ea5n \u0111\u1ec3 m\u1edf";
        }
    }

    @Override
    public void drawEntry(int slotIndex, int x, int y, int listWidth, int slotHeight, int mouseX, int mouseY, boolean isSelected) {
        // Draw clean folder badge icon on the left (32x32 area)
        RenderUtil.drawRoundedRect(x + 2, y + 2, 28, 28, 4.0f, isParentBack ? 0xFF1E3A8A : 0xFF1E293B);
        RenderUtil.drawRoundedOutline(x + 2, y + 2, 28, 28, 4.0f, 1.0f, isParentBack ? 0xFF60A5FA : 0xFFFACC15);
        if (isParentBack) {
            mc.fontRendererObj.drawStringWithShadow("<<", x + 10, y + 12, 0xFF60A5FA);
        } else {
            // Simple crisp folder glyph
            RenderUtil.drawRoundedRect(x + 6, y + 9, 9, 4, 1.0f, 0xFFFACC15);
            RenderUtil.drawRoundedRect(x + 6, y + 11, 20, 14, 2.0f, 0xFFEAB308);
        }

        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        mc.fontRendererObj.drawStringWithShadow(title, x + 36, y + 4, 0xFFFFFFFF);
        mc.fontRendererObj.drawString(subtitle, x + 36, y + 16, 0xFF94A3B8);
    }

    @Override
    public boolean mousePressed(int slotIndex, int p_148278_2_, int p_148278_3_, int p_148278_4_, int p_148278_5_, int p_148278_6_) {
        PackFolderHelper.setCurrentFolder(targetFolder);
        if (this.resourcePacksGUI instanceof IFolderPackScreen) {
            ((IFolderPackScreen) this.resourcePacksGUI).novaclient$refreshFolderView();
        }
        return true;
    }

    @Override
    protected int func_183019_a() {
        return 1;
    }

    @Override
    protected String func_148311_a() {
        return subtitle;
    }

    @Override
    protected String func_148312_b() {
        return title;
    }

    @Override
    protected void func_148313_c() {
    }

    @Override
    protected boolean func_148310_d() {
        return false;
    }
}
