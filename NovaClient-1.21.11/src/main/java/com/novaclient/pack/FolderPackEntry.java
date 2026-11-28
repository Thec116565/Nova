package com.novaclient.pack;

import com.novaclient.mixin.AccessorPackSelectionScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

public class FolderPackEntry extends TransferableSelectionList.Entry {
    private final PackSelectionScreen screen;
    private final Path targetFolder;
    private final boolean isBack;
    private final String title;
    private final String subtitle;

    public FolderPackEntry(TransferableSelectionList list, PackSelectionScreen screen, Path targetFolder, boolean isBack, int packCount) {
        list.super();
        this.screen = screen;
        this.targetFolder = targetFolder;
        this.isBack = isBack;
        if (isBack) {
            this.title = "\u00a7b\u00a7l.. [Quay l\u1ea1i th\u01b0 m\u1ee5c cha]";
            this.subtitle = "\u00a77Nh\u1ea5n \u0111\u1ec3 tr\u1edf v\u1ec1";
        } else {
            this.title = "\u00a7e\u00a7l[Th\u01b0 m\u1ee5c] \u00a7f" + targetFolder.getFileName().toString();
            this.subtitle = "\u00a77" + packCount + " g\u00f3i - Nh\u1ea5n \u0111\u1ec3 m\u1edf";
        }
    }

    @Override
    public String getPackId() {
        return "__novaclient_folder__" + targetFolder.toAbsolutePath();
    }

    @Override
    public Component getNarration() {
        return Component.literal(title);
    }

    @Override
    public void renderContent(GuiGraphics g, int mouseX, int mouseY, boolean hovered, float partialTick) {
        int x = getContentX();
        int y = getContentY();
        int w = getContentWidth();
        int h = getContentHeight();

        g.fill(x, y, x + w, y + h, hovered ? 0x661E293B : 0x440F172A);
        g.fill(x + 2, y + 2, x + 30, y + 30, isBack ? 0xFF1E3A8A : 0xFF1E293B);
        g.renderOutline(x + 2, y + 2, 28, 28, isBack ? 0xFF60A5FA : 0xFFFACC15);

        Minecraft mc = Minecraft.getInstance();
        if (isBack) {
            g.drawString(mc.font, "<<", x + 10, y + 12, 0xFF60A5FA, true);
        } else {
            g.fill(x + 6, y + 9, x + 15, y + 13, 0xFFFACC15);
            g.fill(x + 6, y + 11, x + 26, y + 25, 0xFFEAB308);
        }
        g.drawString(mc.font, title, x + 36, y + 5, 0xFFFFFFFF, true);
        g.drawString(mc.font, subtitle, x + 36, y + 17, 0xFF94A3B8, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        PackFolderHelper.setCurrentFolder(targetFolder);
        ((AccessorPackSelectionScreen) screen).invokePopulateLists(null);
        return true;
    }
}
