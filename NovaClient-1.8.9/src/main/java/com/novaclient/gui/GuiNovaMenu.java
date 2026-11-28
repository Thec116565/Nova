package com.novaclient.gui;

import com.novaclient.core.*;
import com.novaclient.modules.cosmetics.CosmeticBundleHelper;
import com.novaclient.modules.ui.GuiScaleModule;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.Sys;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Giao dien All-in-One Tieng Viet cho NovaClient (co Quan ly Cau hinh luu & Ngoai trang 3D).
 */
public class GuiNovaMenu extends GuiScreen {
    private static final int[] COLOR_PALETTE = new int[] {
        0xFFFFFFFF, 0xFF60A5FA, 0xFF34D399, 0xFFFACC15,
        0xFFF87171, 0xFFC084FC, 0xFFFB923C, 0xFF00FF88,
        0xFFFF4500, 0xFF00FF21, 0x63000000
    };

    private Category selectedCategory = null;
    private boolean viewingProfiles = false;
    private Module editingModule = null;
    private Setting.SliderSetting draggingSlider = null;
    private int sliderX, sliderW;

    private GuiTextField searchField;
    private GuiTextField profileNameField;
    private GuiTextField profileDescField;
    private String profileNotice = "";
    private int profileNoticeColor = 0xFF4ADE80;

    private int scrollOffset = 0;
    private int maxScroll = 0;
    private int previewViewMode = 0; // 0 = Sau lung (180 deg), 1 = Tu xoay 360, 2 = Goc truoc

    private int panelX, panelY, panelW, panelH;

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        panelW = Math.min(580, width - 24);
        panelH = Math.min(350, height - 24);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        searchField = new GuiTextField(0, fontRendererObj, panelX + panelW - 208, panelY + 12, 118, 18);
        searchField.setMaxStringLength(32);
        searchField.setEnableBackgroundDrawing(false);
        searchField.setTextColor(0xFFE2E8F0);

        profileNameField = new GuiTextField(1, fontRendererObj, panelX + 150, panelY + 78, 120, 16);
        profileNameField.setMaxStringLength(28);
        profileNameField.setEnableBackgroundDrawing(false);
        profileNameField.setTextColor(0xFFF8FAFC);

        profileDescField = new GuiTextField(2, fontRendererObj, panelX + 310, panelY + 78, 180, 16);
        profileDescField.setMaxStringLength(48);
        profileDescField.setEnableBackgroundDrawing(false);
        profileDescField.setTextColor(0xFFE2E8F0);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        ConfigManager.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private boolean isCosmeticsView() {
        return !viewingProfiles && (selectedCategory == Category.COSMETICS
            || (editingModule != null && editingModule.getCategory() == Category.COSMETICS));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        RenderUtil.drawRoundedRect(panelX, panelY, panelW, panelH, 8.0f, 0xEE0F131C);
        RenderUtil.drawRoundedOutline(panelX, panelY, panelW, panelH, 8.0f, 1.2f, 0xFF243046);

        // Header
        RenderUtil.drawRoundedRect(panelX, panelY, panelW, 42, 8.0f, 0xFF141A27);
        RenderUtil.drawSolidRect(panelX, panelY + 34, panelX + panelW, panelY + 42, 0xFF141A27);
        RenderUtil.drawSolidRect(panelX, panelY + 42, panelX + panelW, panelY + 43, 0xFF232E44);

        fontRendererObj.drawStringWithShadow("\u00a7b\u00a7lNOVA\u00a7f\u00a7lCLIENT \u00a78[RCTRL]", panelX + 14, panelY + 10, 0xFFFFFFFF);
        String telemetry = String.format("FPS: %d  |  \u0110\u00e3 \u1ea9n: %d Entity / %d R\u01b0\u01a1ng",
            Minecraft.getDebugFPS(), PerformanceStats.getCulledEntities(), PerformanceStats.getCulledTileEntities());
        if (BadlionApiManager.isServerActive()) {
            telemetry += "  |  \u00a7eBLC API: " + BadlionApiManager.getLockedModIds().size() + " kh\u00f3a";
        }
        fontRendererObj.drawString(telemetry, panelX + 14, panelY + 24, 0xFF94A3B8);

        // Search box
        int sbX = panelX + panelW - 212;
        int sbY = panelY + 10;
        RenderUtil.drawRoundedRect(sbX, sbY, 124, 20, 4.0f, 0xFF0C1018);
        RenderUtil.drawRoundedOutline(sbX, sbY, 124, 20, 4.0f, 1.0f, searchField.isFocused() ? 0xFF3B82F6 : 0xFF2A364F);
        searchField.xPosition = sbX + 6;
        searchField.yPosition = sbY + 6;
        searchField.drawTextBox();
        if (searchField.getText().isEmpty() && !searchField.isFocused()) {
            fontRendererObj.drawString("T\u00ecm ki\u1ebfm mod...", sbX + 6, sbY + 6, 0xFF64748B);
        }

        // Edit HUD button
        int hudBtnX = panelX + panelW - 82;
        int hudBtnY = panelY + 10;
        boolean hoverHud = RenderUtil.isHovered(mouseX, mouseY, hudBtnX, hudBtnY, 70, 20);
        RenderUtil.drawRoundedRect(hudBtnX, hudBtnY, 70, 20, 4.0f, hoverHud ? 0xFF2563EB : 0xFF1D4ED8);
        String hudLbl = "Ch\u1ec9nh HUD";
        fontRendererObj.drawStringWithShadow(hudLbl, hudBtnX + (70 - fontRendererObj.getStringWidth(hudLbl)) / 2, hudBtnY + 6, 0xFFFFFFFF);

        // Top quick bar
        int barY = panelY + 48;
        if (viewingProfiles) {
            String cur = ProfileManager.getActiveProfileName();
            String label = "\u0110ang d\u00f9ng: " + (cur.isEmpty() ? "\u00a77T\u00f9y ch\u1ec9nh hi\u1ec7n t\u1ea1i" : ("\u00a7e" + cur));
            fontRendererObj.drawString(label, panelX + 124, barY + 5, 0xFFCBD5E1);
            if (!profileNotice.isEmpty()) {
                String n = fontRendererObj.trimStringToWidth(profileNotice, Math.max(80, panelW - 300));
                fontRendererObj.drawString(n, panelX + panelW - fontRendererObj.getStringWidth(n) - 12, barY + 5, profileNoticeColor);
            }
        } else if (isCosmeticsView()) {
            fontRendererObj.drawString("Ch\u1ee7 \u0110\u1ec1:", panelX + 122, barY + 2, 0xFFFACC15);
            CosmeticBundleHelper.Bundle[] bundles = CosmeticBundleHelper.Bundle.values();
            int perRow = 7;
            int bw = getQuickButtonWidth(166, perRow, 3, 64);
            for (int idx = 0; idx < bundles.length; idx++) {
                CosmeticBundleHelper.Bundle b = bundles[idx];
                int colIdx = idx % perRow;
                int rowIdx = idx / perRow;
                int bx = panelX + 166 + colIdx * (bw + 3);
                int by = barY - 2 + rowIdx * 15;
                boolean hov = RenderUtil.isHovered(mouseX, mouseY, bx, by, bw, 13);
                int bg = b == CosmeticBundleHelper.Bundle.CLEAR ? (hov ? 0xFFDC2626 : 0xFF991B1B) : (hov ? 0xFF2563EB : 0xFF171E2C);
                RenderUtil.drawRoundedRect(bx, by, bw, 13, 3.0f, bg);
                RenderUtil.drawRoundedOutline(bx, by, bw, 13, 3.0f, 1.0f, 0xFF2B3750);
                String lbl = fontRendererObj.trimStringToWidth(b.getLabel(), bw - 4);
                fontRendererObj.drawString(lbl, bx + (bw - fontRendererObj.getStringWidth(lbl)) / 2, by + 3, 0xFFF8FAFC);
            }
        } else {
            fontRendererObj.drawString("C\u1ea5u h\u00ecnh:", panelX + 124, barY + 5, 0xFF94A3B8);
            PresetManager.Preset[] presets = PresetManager.Preset.values();
            int totalQuick = presets.length + 2; // + LilKick + Da luu
            int px = panelX + 178;
            int pw = getQuickButtonWidth(178, totalQuick, 4, 76);
            String activeProf = ProfileManager.getActiveProfileName();
            for (PresetManager.Preset p : presets) {
                boolean active = activeProf.isEmpty() && PresetManager.getActivePreset() == p;
                boolean hov = RenderUtil.isHovered(mouseX, mouseY, px, barY, pw, 18);
                int bg = active ? 0xFF2563EB : (hov ? 0xFF232C3F : 0xFF171E2C);
                RenderUtil.drawRoundedRect(px, barY, pw, 18, 4.0f, bg);
                if (!active) RenderUtil.drawRoundedOutline(px, barY, pw, 18, 4.0f, 1.0f, 0xFF2B3750);
                String lbl = fontRendererObj.trimStringToWidth(p.getLabel(), pw - 6);
                fontRendererObj.drawString(lbl, px + (pw - fontRendererObj.getStringWidth(lbl)) / 2, barY + 5, 0xFFF8FAFC);
                px += pw + 4;
            }
            boolean lkActive = "LilKick Profile".equalsIgnoreCase(activeProf);
            boolean lkHov = RenderUtil.isHovered(mouseX, mouseY, px, barY, pw, 18);
            RenderUtil.drawRoundedRect(px, barY, pw, 18, 4.0f, lkActive ? 0xFF7C3AED : (lkHov ? 0xFF5B21B6 : 0xFF2E1065));
            RenderUtil.drawRoundedOutline(px, barY, pw, 18, 4.0f, 1.0f, 0xFFA855F7);
            String lkLbl = fontRendererObj.trimStringToWidth("LilKick", pw - 6);
            fontRendererObj.drawString(lkLbl, px + (pw - fontRendererObj.getStringWidth(lkLbl)) / 2, barY + 5, 0xFFFDF4FF);
            px += pw + 4;

            boolean savedHov = RenderUtil.isHovered(mouseX, mouseY, px, barY, pw, 18);
            RenderUtil.drawRoundedRect(px, barY, pw, 18, 4.0f, savedHov ? 0xFF0F766E : 0xFF134E4A);
            RenderUtil.drawRoundedOutline(px, barY, pw, 18, 4.0f, 1.0f, 0xFF14B8A6);
            String svLbl = fontRendererObj.trimStringToWidth("\u0110\u00e3 l\u01b0u...", pw - 6);
            fontRendererObj.drawString(svLbl, px + (pw - fontRendererObj.getStringWidth(svLbl)) / 2, barY + 5, 0xFFCCFBF1);
        }

        // Sidebar
        int sideW = 114;
        RenderUtil.drawSolidRect(panelX + sideW, panelY + 43, panelX + sideW + 1, panelY + panelH, 0xFF232E44);
        drawSidebar(mouseX, mouseY, sideW);

        // Content area
        boolean showPreview = isCosmeticsView() && mc.thePlayer != null;
        int previewW = showPreview ? 132 : 0;
        int extraTop = (!viewingProfiles && isCosmeticsView()) ? 10 : 0;
        int contentX = panelX + sideW + 10;
        int contentY = panelY + 72 + extraTop;
        int contentW = panelW - sideW - 20 - previewW;
        int contentH = panelH - 80 - extraTop;

        if (viewingProfiles) {
            drawProfilesView(mouseX, mouseY, contentX, contentY, contentW, contentH);
        } else {
            RenderUtil.enableScissor(contentX, contentY, contentW, contentH);
            if (editingModule != null) {
                drawModuleSettings(mouseX, mouseY, contentX, contentY, contentW, contentH);
            } else {
                drawModuleGrid(mouseX, mouseY, contentX, contentY, contentW, contentH, showPreview ? 1 : 2);
            }
            RenderUtil.disableScissor();

            if (showPreview) {
                drawCosmeticPreview(panelX + panelW - previewW, contentY, previewW - 10, contentH, mouseX, mouseY);
            }
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int getQuickButtonWidth(int startOffset, int count, int gap, int maxW) {
        int avail = Math.max(80, panelW - startOffset - 8);
        return Math.max(24, Math.min(maxW, (avail - gap * Math.max(0, count - 1)) / Math.max(1, count)));
    }

    private void drawProfilesView(int mouseX, int mouseY, int x, int y, int w, int h) {
        // Top creation / import bar
        RenderUtil.drawRoundedRect(x, y, w, 62, 5.0f, 0xFF141B29);
        RenderUtil.drawRoundedOutline(x, y, w, 62, 5.0f, 1.0f, 0xFF243046);

        int halfW = (w - 18) / 2;
        int nameX = x + 6;
        int descX = x + 12 + halfW;
        int fieldY = y + 6;

        RenderUtil.drawRoundedRect(nameX, fieldY, halfW, 18, 3.0f, 0xFF0C1018);
        RenderUtil.drawRoundedOutline(nameX, fieldY, halfW, 18, 3.0f, 1.0f, profileNameField.isFocused() ? 0xFF3B82F6 : 0xFF2A364F);
        profileNameField.xPosition = nameX + 5;
        profileNameField.yPosition = fieldY + 5;
        profileNameField.width = halfW - 10;
        profileNameField.drawTextBox();
        if (profileNameField.getText().isEmpty() && !profileNameField.isFocused()) {
            fontRendererObj.drawString("T\u00ean c\u1ea5u h\u00ecnh m\u1edbi...", nameX + 5, fieldY + 5, 0xFF64748B);
        }

        RenderUtil.drawRoundedRect(descX, fieldY, halfW, 18, 3.0f, 0xFF0C1018);
        RenderUtil.drawRoundedOutline(descX, fieldY, halfW, 18, 3.0f, 1.0f, profileDescField.isFocused() ? 0xFF3B82F6 : 0xFF2A364F);
        profileDescField.xPosition = descX + 5;
        profileDescField.yPosition = fieldY + 5;
        profileDescField.width = halfW - 10;
        profileDescField.drawTextBox();
        if (profileDescField.getText().isEmpty() && !profileDescField.isFocused()) {
            fontRendererObj.drawString("M\u00f4 t\u1ea3 ng\u1eafn (t\u00f9y ch\u1ecdn)...", descX + 5, fieldY + 5, 0xFF64748B);
        }

        // Action buttons row
        int btnY = y + 32;
        int gap = 6;
        int btnW = (w - 12 - gap * 3) / 4;
        drawActionBtn(mouseX, mouseY, x + 6, btnY, btnW, 22, "+ L\u01b0u Hi\u1ec7n T\u1ea1i", 0xFF16A34A, 0xFF22C55E);
        drawActionBtn(mouseX, mouseY, x + 6 + (btnW + gap), btnY, btnW, 22, "N\u1ea1p Badlion .zip", 0xFF4F46E5, 0xFF6366F1);
        drawActionBtn(mouseX, mouseY, x + 6 + (btnW + gap) * 2, btnY, btnW, 22, "M\u1edf Th\u01b0 M\u1ee5c", 0xFF334155, 0xFF475569);
        drawActionBtn(mouseX, mouseY, x + 6 + (btnW + gap) * 3, btnY, btnW, 22, "T\u1ea1o L\u1ea1i M\u1eabu", 0xFF1E293B, 0xFF334155);

        // Saved profiles list
        int listY = y + 68;
        int listH = h - 68;
        List<ProfileManager.ProfileEntry> profiles = ProfileManager.listProfiles();
        int rowH = 44;
        int step = 48;
        maxScroll = Math.max(0, profiles.size() * step - listH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        RenderUtil.enableScissor(x, listY, w, listH);
        int cy = listY - scrollOffset;
        String activeName = ProfileManager.getActiveProfileName();
        for (ProfileManager.ProfileEntry pe : profiles) {
            if (cy + rowH >= listY && cy <= listY + listH) {
                boolean active = pe.name.equalsIgnoreCase(activeName);
                RenderUtil.drawRoundedRect(x, cy, w, rowH, 5.0f, active ? 0xFF172554 : 0xFF131824);
                RenderUtil.drawRoundedOutline(x, cy, w, rowH, 5.0f, 1.0f, active ? 0xFF3B82F6 : 0xFF242E42);

                String title = pe.name;
                if (active) title += " \u00a7a[\u0110ang d\u00f9ng]";
                else if (pe.builtin) title += " \u00a7b[M\u1eabu]";
                fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(title, w - 186), x + 10, cy + 7, 0xFFFFFFFF);

                String sub = String.format("%s (%d/%d mod)", pe.description.isEmpty() ? "C\u1ea5u h\u00ecnh \u0111\u00e3 l\u01b0u" : pe.description, pe.enabledCount, pe.totalCount);
                fontRendererObj.drawString(fontRendererObj.trimStringToWidth(sub, w - 186), x + 10, cy + 22, 0xFF94A3B8);

                int rx = x + w - 172;
                int ry = cy + 12;
                drawActionBtn(mouseX, mouseY, rx, ry, 34, 20, "B\u1eadt", active ? 0xFF16A34A : 0xFF2563EB, 0xFF3B82F6);
                drawActionBtn(mouseX, mouseY, rx + 38, ry, 44, 20, "L\u01b0u \u0111\u00e8", 0xFF0F766E, 0xFF14B8A6);
                drawActionBtn(mouseX, mouseY, rx + 86, ry, 48, 20, "S\u1eeda t\u00ean", 0xFF334155, 0xFF475569);
                drawActionBtn(mouseX, mouseY, rx + 138, ry, 28, 20, "X\u00f3a", 0xFF991B1B, 0xFFDC2626);
            }
            cy += step;
        }
        RenderUtil.disableScissor();
    }

    private void drawActionBtn(int mx, int my, int x, int y, int w, int h, String label, int col, int hovCol) {
        boolean hov = RenderUtil.isHovered(mx, my, x, y, w, h);
        RenderUtil.drawRoundedRect(x, y, w, h, 4.0f, hov ? hovCol : col);
        String txt = fontRendererObj.trimStringToWidth(label, w - 4);
        fontRendererObj.drawString(txt, x + (w - fontRendererObj.getStringWidth(txt)) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
    }

    private void drawCosmeticPreview(int x, int y, int w, int h, int mouseX, int mouseY) {
        RenderUtil.drawRoundedRect(x, y, w, h, 6.0f, 0xFF121826);
        RenderUtil.drawRoundedOutline(x, y, w, h, 6.0f, 1.0f, 0xFF2B3750);
        String title = "Xem tr\u01b0\u1edbc 3D";
        fontRendererObj.drawStringWithShadow(title, x + (w - fontRendererObj.getStringWidth(title)) / 2, y + 7, 0xFF60A5FA);

        String modeLabel = previewViewMode == 0 ? "G\u00f3c: Sau L\u01b0ng" : (previewViewMode == 1 ? "G\u00f3c: Xoay 360\u00b0" : "G\u00f3c: Ph\u00eda Tr\u01b0\u1edbc");
        drawActionBtn(mouseX, mouseY, x + 8, y + h - 24, w - 16, 18, modeLabel, 0xFF1E3A8A, 0xFF2563EB);

        int entityX = x + w / 2;
        int entityY = y + h - 42;
        drawRotatablePlayerOnScreen(entityX, entityY, 52, mouseX, mouseY);
    }

    private void drawRotatablePlayerOnScreen(int posX, int posY, int scale, int mouseX, int mouseY) {
        net.minecraft.client.entity.EntityPlayerSP ent = mc.thePlayer;
        if (ent == null) return;

        float baseYaw;
        if (previewViewMode == 0) {
            baseYaw = (posX - mouseX) * 0.45f; // Facing away (0 deg shows back where wings/cape are)
        } else if (previewViewMode == 1) {
            baseYaw = (float) ((System.currentTimeMillis() % 7200L) / 7200.0 * 360.0);
        } else {
            baseYaw = 180.0f + (posX - mouseX) * 0.45f;
        }
        float pitch = Math.max(-25.0f, Math.min(25.0f, (posY - 75 - mouseY) * 0.25f));

        float oldYawOffset = ent.renderYawOffset;
        float oldPrevYawOffset = ent.prevRenderYawOffset;
        float oldYaw = ent.rotationYaw;
        float oldPrevYaw = ent.prevRotationYaw;
        float oldPitch = ent.rotationPitch;
        float oldPrevPitch = ent.prevRotationPitch;
        float oldYawHead = ent.rotationYawHead;
        float oldPrevYawHead = ent.prevRotationYawHead;

        GlStateManager.enableColorMaterial();
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) posX, (float) posY, 60.0F);
        GlStateManager.scale((float) (-scale), (float) scale, (float) scale);
        GlStateManager.rotate(180.0F, 0.0F, 0.0F, 1.0F);

        GlStateManager.rotate(135.0F, 0.0F, 1.0F, 0.0F);
        net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
        GlStateManager.rotate(-135.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-pitch * 0.35F, 1.0F, 0.0F, 0.0F);

        ent.renderYawOffset = baseYaw;
        ent.prevRenderYawOffset = baseYaw;
        ent.rotationYaw = baseYaw;
        ent.prevRotationYaw = baseYaw;
        ent.rotationPitch = -pitch;
        ent.prevRotationPitch = -pitch;
        ent.rotationYawHead = baseYaw;
        ent.prevRotationYawHead = baseYaw;

        GlStateManager.translate(0.0F, 0.0F, 0.0F);
        net.minecraft.client.renderer.entity.RenderManager rm = mc.getRenderManager();
        rm.setPlayerViewY(180.0F);
        rm.setRenderShadow(false);
        rm.renderEntityWithPosYaw(ent, 0.0D, 0.0D, 0.0D, 0.0F, 1.0F);
        rm.setRenderShadow(true);

        ent.renderYawOffset = oldYawOffset;
        ent.prevRenderYawOffset = oldPrevYawOffset;
        ent.rotationYaw = oldYaw;
        ent.prevRotationYaw = oldPrevYaw;
        ent.rotationPitch = oldPitch;
        ent.prevRotationPitch = oldPrevPitch;
        ent.rotationYawHead = oldYawHead;
        ent.prevRotationYawHead = oldPrevYawHead;

        GlStateManager.popMatrix();
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);
        GlStateManager.disableLighting();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private void drawSidebar(int mouseX, int mouseY, int sideW) {
        int y = panelY + 52;
        drawCatTab("T\u1ea5t c\u1ea3 Mod", !viewingProfiles && editingModule == null && selectedCategory == null, panelX + 8, y, sideW - 16, mouseX, mouseY, false);
        y += 25;
        for (Category cat : Category.values()) {
            boolean catSelected = !viewingProfiles && ((editingModule == null && selectedCategory == cat)
                || (cat == Category.UI && editingModule != null && editingModule.getCategory() == Category.UI));
            drawCatTab(cat.getLabel(), catSelected, panelX + 8, y, sideW - 16, mouseX, mouseY, false);
            y += 25;
        }
        RenderUtil.drawSolidRect(panelX + 10, y + 2, panelX + sideW - 10, y + 3, 0xFF232E44);
        drawCatTab("C\u1ea5u h\u00ecnh l\u01b0u", viewingProfiles, panelX + 8, y + 7, sideW - 16, mouseX, mouseY, true);
        drawCatTab("\u0110\u1ed5i T\u00e0i kho\u1ea3n", false, panelX + 8, y + 32, sideW - 16, mouseX, mouseY, true);
    }

    private void drawCatTab(String label, boolean selected, int x, int y, int w, int mouseX, int mouseY, boolean highlight) {
        boolean hovered = RenderUtil.isHovered(mouseX, mouseY, x, y, w, 22);
        int bg = selected ? (highlight ? 0xFF0F766E : 0xFF1E3A8A) : (hovered ? 0xFF1A2233 : 0xFF131823);
        RenderUtil.drawRoundedRect(x, y, w, 22, 4.0f, bg);
        if (selected) RenderUtil.drawRoundedRect(x, y + 4, 3, 14, 1.5f, highlight ? 0xFF2DD4BF : 0xFF60A5FA);
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(label, w - 12), x + 9, y + 7, selected ? 0xFFFFFFFF : (highlight ? 0xFF5EEAD4 : 0xFFCBD5E1));
    }

    private List<Module> getFilteredModules() {
        String q = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<Module> list = new ArrayList<>();
        for (Module m : ModuleManager.getAll()) {
            if (selectedCategory != null && m.getCategory() != selectedCategory) continue;
            if (!q.isEmpty() && !m.getName().toLowerCase(Locale.ROOT).contains(q)
                && !m.getDescription().toLowerCase(Locale.ROOT).contains(q)) continue;
            list.add(m);
        }
        return list;
    }

    private void drawModuleGrid(int mouseX, int mouseY, int x, int y, int w, int h, int cols) {
        List<Module> list = getFilteredModules();
        int gap = 8;
        int cardW = (w - gap * (cols - 1)) / cols;
        int cardH = 54;

        int rows = (list.size() + cols - 1) / cols;
        maxScroll = Math.max(0, rows * (cardH + gap) - h);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = x + col * (cardW + gap);
            int cy = y + row * (cardH + gap) - scrollOffset;
            if (cy + cardH < y || cy > y + h) continue;

            boolean locked = m.isServerLocked();
            boolean enabled = m.isEnabled();
            boolean hovered = RenderUtil.isHovered(mouseX, mouseY, cx, cy, cardW, cardH);
            int bg = locked ? 0xFF231418 : (enabled ? 0xFF162136 : (hovered ? 0xFF19202F : 0xFF131824));
            int border = locked ? 0xFFDC2626 : (enabled ? 0xFF2563EB : 0xFF242E42);

            RenderUtil.drawRoundedRect(cx, cy, cardW, cardH, 5.0f, bg);
            RenderUtil.drawRoundedOutline(cx, cy, cardW, cardH, 5.0f, 1.0f, border);

            boolean isCosmCard = (m.getCategory() == Category.COSMETICS);
            int textOffsetX = isCosmCard ? 56 : 10;
            if (isCosmCard) {
                String activeStyle = getModuleActiveStyle(m);
                RenderUtil.drawRoundedRect(cx + 6, cy + 7, 44, 40, 4.0f, 0xFF0B111E);
                RenderUtil.drawRoundedOutline(cx + 6, cy + 7, 44, 40, 4.0f, 1.0f, enabled ? 0xFF38BDF8 : 0xFF1E293B);
                CosmeticIconRenderer.drawThumbnail(m.getId(), activeStyle, cx + 7, cy + 8, 42, 38);
            }

            fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(m.getName(), cardW - textOffsetX - 8), cx + textOffsetX, cy + 8, locked ? 0xFFFCA5A5 : (enabled ? 0xFFFFFFFF : 0xFFCBD5E1));
            String descText = isCosmCard ? ("M\u1eabu: \u00a7b" + getModuleActiveStyle(m)) : (locked ? m.getServerLockReason() : m.getDescription());
            String desc = fontRendererObj.trimStringToWidth(descText, cardW - textOffsetX - 10);
            fontRendererObj.drawString(desc, cx + textOffsetX, cy + 21, locked ? 0xFFF87171 : 0xFF94A3B8);

            int togX = cx + textOffsetX;
            int togY = cy + 35;
            int togW = locked ? 68 : 36;
            RenderUtil.drawRoundedRect(togX, togY, togW, 13, 6.0f, locked ? 0xFF991B1B : (enabled ? 0xFF22C55E : 0xFF334155));
            String stateLbl = locked ? "SERVER KH\u00d3A" : (enabled ? "B\u1eacT" : "T\u1eaeT");
            fontRendererObj.drawString(stateLbl, togX + (togW - fontRendererObj.getStringWidth(stateLbl)) / 2, togY + 3, 0xFFFFFFFF);

            if (!m.getSettings().isEmpty()) {
                int setX = cx + cardW - 64;
                int setY = cy + 35;
                boolean hovSet = RenderUtil.isHovered(mouseX, mouseY, setX, setY, 56, 13);
                RenderUtil.drawRoundedRect(setX, setY, 56, 13, 3.0f, hovSet ? 0xFF2563EB : 0xFF1E293B);
                String btnLbl = isCosmCard ? "Ch\u1ecdn m\u1eabu" : "T\u00f9y ch\u1ec9nh";
                fontRendererObj.drawString(btnLbl, setX + (56 - fontRendererObj.getStringWidth(btnLbl)) / 2, setY + 3, 0xFFE2E8F0);
            }
        }
    }

    private String getModuleActiveStyle(Module m) {
        for (Setting<?> s : m.getSettings()) {
            if (s instanceof Setting.ModeSetting) {
                return ((Setting.ModeSetting) s).getValue();
            }
        }
        return "";
    }

    private Setting.ModeSetting getModuleModeSetting(Module m) {
        if (m == null) return null;
        for (Setting<?> s : m.getSettings()) {
            if (s instanceof Setting.ModeSetting) {
                return (Setting.ModeSetting) s;
            }
        }
        return null;
    }

    private void drawModuleSettings(int mouseX, int mouseY, int x, int y, int w, int h) {
        RenderUtil.drawRoundedRect(x, y, 64, 18, 4.0f, 0xFF1E293B);
        fontRendererObj.drawString("< Quay l\u1ea1i", x + 8, y + 5, 0xFFE2E8F0);
        fontRendererObj.drawStringWithShadow(editingModule.getName(), x + 72, y + 5, 0xFFFFFFFF);

        boolean locked = editingModule.isServerLocked();
        boolean on = editingModule.isEnabled();
        RenderUtil.drawRoundedRect(x + w - 58, y, 58, 18, 4.0f, locked ? 0xFF991B1B : (on ? 0xFF22C55E : 0xFF475569));
        String state = locked ? "KH\u00d3A" : (on ? "B\u1eacT" : "T\u1eaeT");
        fontRendererObj.drawString(state, x + w - 58 + (58 - fontRendererObj.getStringWidth(state)) / 2, y + 5, 0xFFFFFFFF);

        List<Setting<?>> settings = editingModule.getSettings();
        int rowH = 32;
        boolean isCosm = (editingModule.getCategory() == Category.COSMETICS);
        Setting.ModeSetting styleSetting = isCosm ? getModuleModeSetting(editingModule) : null;
        int galleryCols = 3;
        int galleryCardH = 48;
        int galleryGap = 6;
        int galleryHeight = 0;
        if (styleSetting != null) {
            int numModes = styleSetting.getModes().size();
            int gRows = (numModes + galleryCols - 1) / galleryCols;
            galleryHeight = 16 + gRows * (galleryCardH + galleryGap) + 4;
        }

        maxScroll = Math.max(0, galleryHeight + settings.size() * rowH - (h - 28));
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        int sy = y + 26 - scrollOffset;

        // Visual Equipment Gallery Grid for Cosmetics
        if (styleSetting != null) {
            if (sy + 14 >= y + 22 && sy <= y + h) {
                fontRendererObj.drawStringWithShadow("\u00a7bH\u00ccNH \u1ea2NH M\u1eaaU TRANG B\u1eca \u00a77(Click v\u00e0o \u00f4 h\u00ecnh \u0111\u1ec3 trang b\u1ecb ngay):", x + 2, sy + 2, 0xFF93C5FD);
            }
            sy += 16;
            List<String> modes = styleSetting.getModes();
            int gCardW = (w - galleryGap * (galleryCols - 1)) / galleryCols;
            String curStyle = styleSetting.getValue();
            for (int i = 0; i < modes.size(); i++) {
                String modeName = modes.get(i);
                int gc = i % galleryCols;
                int gr = i / galleryCols;
                int gx = x + gc * (gCardW + galleryGap);
                int gy = sy + gr * (galleryCardH + galleryGap);
                if (gy + galleryCardH >= y + 22 && gy <= y + h) {
                    boolean active = modeName.equals(curStyle);
                    boolean hov = RenderUtil.isHovered(mouseX, mouseY, gx, gy, gCardW, galleryCardH);
                    RenderUtil.drawRoundedRect(gx, gy, gCardW, galleryCardH, 4.0f, active ? 0xFF172554 : (hov ? 0xFF1A2336 : 0xFF101624));
                    RenderUtil.drawRoundedOutline(gx, gy, gCardW, galleryCardH, 4.0f, active ? 1.5f : 1.0f, active ? 0xFFF4B41A : (hov ? 0xFF38BDF8 : 0xFF232E44));
                    // Render visual miniature icon of this equipment option
                    CosmeticIconRenderer.drawThumbnail(editingModule.getId(), modeName, gx + 4, gy + 3, gCardW - 8, 29);
                    String lbl = fontRendererObj.trimStringToWidth(modeName, gCardW - 6);
                    fontRendererObj.drawString(lbl, gx + (gCardW - fontRendererObj.getStringWidth(lbl)) / 2, gy + 35, active ? 0xFFFACC15 : 0xFFE2E8F0);
                }
            }
            int gRows = (modes.size() + galleryCols - 1) / galleryCols;
            sy += gRows * (galleryCardH + galleryGap) + 4;
        }

        for (Setting<?> s : settings) {
            if (sy + 28 >= y + 24 && sy <= y + h) {
                RenderUtil.drawRoundedRect(x, sy, w, 26, 4.0f, 0xFF141B29);
                fontRendererObj.drawString(s.getName(), x + 10, sy + 5, 0xFFF1F5F9);
                fontRendererObj.drawString(fontRendererObj.trimStringToWidth(s.getDescription(), w - 175), x + 10, sy + 15, 0xFF64748B);

                if (s instanceof Setting.BooleanSetting) {
                    boolean val = ((Setting.BooleanSetting) s).isEnabled();
                    RenderUtil.drawRoundedRect(x + w - 44, sy + 6, 34, 14, 7.0f, val ? 0xFF22C55E : 0xFF334155);
                    String lbl = val ? "B\u1eacT" : "T\u1eaeT";
                    fontRendererObj.drawString(lbl, x + w - 44 + (34 - fontRendererObj.getStringWidth(lbl)) / 2, sy + 9, 0xFFFFFFFF);
                } else if (s instanceof Setting.SliderSetting) {
                    Setting.SliderSetting sl = (Setting.SliderSetting) s;
                    int barX = x + w - 135;
                    int barY = sy + 10;
                    int barW = 120;
                    double pct = (sl.getValue() - sl.getMin()) / Math.max(0.0001, sl.getMax() - sl.getMin());
                    RenderUtil.drawRoundedRect(barX, barY, barW, 5, 2.5f, 0xFF334155);
                    RenderUtil.drawRoundedRect(barX, barY, Math.max(4, (float) (barW * pct)), 5, 2.5f, 0xFF3B82F6);
                    String valTxt = (sl.getStep() >= 1.0 ? String.valueOf(sl.getInt()) : String.format("%.2f", sl.getValue())) + sl.getSuffix();
                    fontRendererObj.drawString(valTxt, barX - fontRendererObj.getStringWidth(valTxt) - 6, sy + 8, 0xFF93C5FD);
                    if (draggingSlider == sl) updateSlider(mouseX);
                } else if (s instanceof Setting.ModeSetting) {
                    String val = ((Setting.ModeSetting) s).getValue();
                    RenderUtil.drawRoundedRect(x + w - 104, sy + 5, 94, 16, 4.0f, 0xFF1E3A8A);
                    fontRendererObj.drawString(fontRendererObj.trimStringToWidth(val, 86), x + w - 104 + (94 - Math.min(86, fontRendererObj.getStringWidth(val))) / 2, sy + 9, 0xFFFFFFFF);
                } else if (s instanceof Setting.ColorSetting) {
                    int px = x + w - (COLOR_PALETTE.length * 14) - 8;
                    int cur = ((Setting.ColorSetting) s).getArgb();
                    for (int col : COLOR_PALETTE) {
                        RenderUtil.drawRoundedRect(px, sy + 7, 12, 12, 3.0f, col);
                        if ((col & 0xFF000000) == 0x63000000) {
                            RenderUtil.drawRoundedOutline(px, sy + 7, 12, 12, 3.0f, 1.0f, 0xFF64748B);
                        }
                        if (col == cur) RenderUtil.drawRoundedOutline(px - 1, sy + 6, 14, 14, 3.0f, 1.5f, 0xFFFFFFFF);
                        px += 14;
                    }
                }
            }
            sy += rowH;
        }
    }

    private void updateSlider(int mouseX) {
        if (draggingSlider == null) return;
        double pct = Math.max(0.0, Math.min(1.0, (double) (mouseX - sliderX) / Math.max(1, sliderW)));
        draggingSlider.setValue(draggingSlider.getMin() + pct * (draggingSlider.getMax() - draggingSlider.getMin()));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        searchField.mouseClicked(mouseX, mouseY, mouseButton);
        if (viewingProfiles) {
            profileNameField.mouseClicked(mouseX, mouseY, mouseButton);
            profileDescField.mouseClicked(mouseX, mouseY, mouseButton);
        }

        if (RenderUtil.isHovered(mouseX, mouseY, panelX + panelW - 82, panelY + 10, 70, 20)) {
            mc.displayGuiScreen(new GuiHudEditor(this));
            return;
        }

        int barY = panelY + 48;
        if (!viewingProfiles) {
            if (isCosmeticsView()) {
                CosmeticBundleHelper.Bundle[] bundles = CosmeticBundleHelper.Bundle.values();
                int perRow = 7;
                int bw = getQuickButtonWidth(166, perRow, 3, 64);
                for (int idx = 0; idx < bundles.length; idx++) {
                    int bx = panelX + 166 + (idx % perRow) * (bw + 3);
                    int by = barY - 2 + (idx / perRow) * 15;
                    if (RenderUtil.isHovered(mouseX, mouseY, bx, by, bw, 13)) {
                        CosmeticBundleHelper.apply(bundles[idx]);
                        return;
                    }
                }
            } else {
                PresetManager.Preset[] presets = PresetManager.Preset.values();
                int totalQuick = presets.length + 2;
                int px = panelX + 178;
                int pw = getQuickButtonWidth(178, totalQuick, 4, 76);
                for (PresetManager.Preset p : presets) {
                    if (RenderUtil.isHovered(mouseX, mouseY, px, barY, pw, 18)) {
                        PresetManager.apply(p);
                        return;
                    }
                    px += pw + 4;
                }
                if (RenderUtil.isHovered(mouseX, mouseY, px, barY, pw, 18)) {
                    ProfileManager.applyByName("LilKick Profile");
                    return;
                }
                px += pw + 4;
                if (RenderUtil.isHovered(mouseX, mouseY, px, barY, pw, 18)) {
                    viewingProfiles = true;
                    editingModule = null;
                    scrollOffset = 0;
                    return;
                }
            }
        }

        int sideW = 114;
        int sy = panelY + 52;
        if (RenderUtil.isHovered(mouseX, mouseY, panelX + 8, sy, sideW - 16, 22)) {
            viewingProfiles = false; selectedCategory = null; editingModule = null; scrollOffset = 0;
            return;
        }
        sy += 25;
        for (Category cat : Category.values()) {
            if (RenderUtil.isHovered(mouseX, mouseY, panelX + 8, sy, sideW - 16, 22)) {
                viewingProfiles = false;
                selectedCategory = cat;
                scrollOffset = 0;
                editingModule = (cat == Category.UI) ? ModuleManager.get(GuiScaleModule.class) : null;
                return;
            }
            sy += 25;
        }
        if (RenderUtil.isHovered(mouseX, mouseY, panelX + 8, sy + 7, sideW - 16, 22)) {
            viewingProfiles = true; editingModule = null; scrollOffset = 0;
            return;
        }
        if (RenderUtil.isHovered(mouseX, mouseY, panelX + 8, sy + 32, sideW - 16, 22)) {
            mc.displayGuiScreen(new GuiAccountManager(this));
            return;
        }

        boolean showPreview = isCosmeticsView() && mc.thePlayer != null;
        int previewW = showPreview ? 132 : 0;
        int extraTop = (!viewingProfiles && isCosmeticsView()) ? 10 : 0;
        int contentX = panelX + sideW + 10;
        int contentY = panelY + 72 + extraTop;
        int contentW = panelW - sideW - 20 - previewW;
        int contentH = panelH - 80 - extraTop;
        if (showPreview) {
            int px = panelX + panelW - previewW;
            int pw = previewW - 10;
            if (RenderUtil.isHovered(mouseX, mouseY, px, contentY, pw, contentH)) {
                previewViewMode = (previewViewMode + 1) % 3;
                return;
            }
        }
        if (!RenderUtil.isHovered(mouseX, mouseY, contentX, contentY, contentW, contentH)) return;

        if (viewingProfiles) {
            handleProfilesClick(mouseX, mouseY, contentX, contentY, contentW, contentH);
        } else if (editingModule != null) {
            handleSettingsClick(mouseX, mouseY, contentX, contentY, contentW);
        } else {
            handleGridClick(mouseX, mouseY, mouseButton, contentX, contentY, contentW, showPreview ? 1 : 2);
        }
    }

    private void handleProfilesClick(int mouseX, int mouseY, int x, int y, int w, int h) {
        int btnY = y + 32;
        int gap = 6;
        int btnW = (w - 12 - gap * 3) / 4;

        if (RenderUtil.isHovered(mouseX, mouseY, x + 6, btnY, btnW, 22)) {
            ProfileManager.ProfileEntry saved = ProfileManager.saveNew(profileNameField.getText(), profileDescField.getText());
            if (saved != null) {
                profileNotice = "\u0110\u00e3 l\u01b0u c\u1ea5u h\u00ecnh: " + saved.name;
                profileNoticeColor = 0xFF4ADE80;
                profileNameField.setText("");
                profileDescField.setText("");
            }
            return;
        }
        if (RenderUtil.isHovered(mouseX, mouseY, x + 6 + (btnW + gap), btnY, btnW, 22)) {
            int imported = ProfileManager.importAllFromImportFolder();
            if (imported > 0) {
                profileNotice = "\u0110\u00e3 n\u1ea1p " + imported + " file t\u1eeb th\u01b0 m\u1ee5c profiles/import!";
                profileNoticeColor = 0xFF4ADE80;
            } else {
                profileNotice = "Th\u1ea3 file .zip/.json Badlion v\u00e0o config/novaclient/profiles/import/";
                profileNoticeColor = 0xFFFACC15;
            }
            return;
        }
        if (RenderUtil.isHovered(mouseX, mouseY, x + 6 + (btnW + gap) * 2, btnY, btnW, 22)) {
            Sys.openURL(ProfileManager.PROFILES_DIR.toURI().toString());
            profileNotice = "\u0110\u00e3 m\u1edf th\u01b0 m\u1ee5c config/novaclient/profiles/";
            profileNoticeColor = 0xFF60A5FA;
            return;
        }
        if (RenderUtil.isHovered(mouseX, mouseY, x + 6 + (btnW + gap) * 3, btnY, btnW, 22)) {
            ProfileManager.ensureDefaultProfiles(true);
            profileNotice = "\u0110\u00e3 kh\u00f4i ph\u1ee5c c\u00e1c m\u1eabu LilKick & c\u01a1 b\u1ea3n!";
            profileNoticeColor = 0xFF4ADE80;
            return;
        }

        int listY = y + 68;
        int listH = h - 68;
        if (!RenderUtil.isHovered(mouseX, mouseY, x, listY, w, listH)) return;

        List<ProfileManager.ProfileEntry> profiles = ProfileManager.listProfiles();
        int step = 48;
        int cy = listY - scrollOffset;
        for (ProfileManager.ProfileEntry pe : profiles) {
            if (RenderUtil.isHovered(mouseX, mouseY, x, cy, w, 44)) {
                int rx = x + w - 172;
                int ry = cy + 12;
                if (RenderUtil.isHovered(mouseX, mouseY, rx, ry, 34, 20)) {
                    ProfileManager.apply(pe);
                    profileNotice = "\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh: " + pe.name;
                    profileNoticeColor = 0xFF4ADE80;
                    return;
                }
                if (RenderUtil.isHovered(mouseX, mouseY, rx + 38, ry, 44, 20)) {
                    ProfileManager.overwrite(pe);
                    profileNotice = "\u0110\u00e3 l\u01b0u \u0111\u00e8 thay \u0111\u1ed5i v\u00e0o: " + pe.name;
                    profileNoticeColor = 0xFF2DD4BF;
                    return;
                }
                if (RenderUtil.isHovered(mouseX, mouseY, rx + 86, ry, 48, 20)) {
                    String newName = profileNameField.getText().trim();
                    String newDesc = profileDescField.getText().trim();
                    if (newName.isEmpty() && newDesc.isEmpty()) {
                        profileNameField.setText(pe.name);
                        profileDescField.setText(pe.description);
                        profileNameField.setFocused(true);
                        profileNotice = "S\u1eeda T\u00ean/M\u00f4 t\u1ea3 \u1edf \u00f4 tr\u00ean r\u1ed3i b\u1ea5m S\u1eeda t\u00ean l\u1ea7n n\u1eefa!";
                        profileNoticeColor = 0xFFFACC15;
                    } else {
                        ProfileManager.rename(pe, newName, newDesc);
                        profileNameField.setText("");
                        profileDescField.setText("");
                        profileNotice = "\u0110\u00e3 \u0111\u1ed5i t\u00ean/m\u00f4 t\u1ea3 c\u1ea5u h\u00ecnh!";
                        profileNoticeColor = 0xFF4ADE80;
                    }
                    return;
                }
                if (RenderUtil.isHovered(mouseX, mouseY, rx + 138, ry, 28, 20)) {
                    ProfileManager.delete(pe);
                    profileNotice = "\u0110\u00e3 x\u00f3a c\u1ea5u h\u00ecnh: " + pe.name;
                    profileNoticeColor = 0xFFF87171;
                    return;
                }
            }
            cy += step;
        }
    }

    private void handleGridClick(int mouseX, int mouseY, int mouseButton, int x, int y, int w, int cols) {
        List<Module> list = getFilteredModules();
        int gap = 8;
        int cardW = (w - gap * (cols - 1)) / cols;
        int cardH = 54;

        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int cx = x + (i % cols) * (cardW + gap);
            int cy = y + (i / cols) * (cardH + gap) - scrollOffset;
            if (!RenderUtil.isHovered(mouseX, mouseY, cx, cy, cardW, cardH)) continue;

            if (!m.getSettings().isEmpty()) {
                int setX = cx + cardW - 60;
                int setY = cy + 35;
                if (mouseButton == 1 || RenderUtil.isHovered(mouseX, mouseY, setX, setY, 52, 13)) {
                    editingModule = m;
                    scrollOffset = 0;
                    return;
                }
            }
            m.toggle();
            ConfigManager.save();
            return;
        }
    }

    private void handleSettingsClick(int mouseX, int mouseY, int x, int y, int w) {
        if (RenderUtil.isHovered(mouseX, mouseY, x, y, 64, 18)) {
            editingModule = null;
            scrollOffset = 0;
            return;
        }
        if (RenderUtil.isHovered(mouseX, mouseY, x + w - 50, y, 50, 18)) {
            editingModule.toggle();
            ConfigManager.save();
            return;
        }

        int rowH = 32;
        int sy = y + 26 - scrollOffset;

        boolean isCosm = (editingModule.getCategory() == Category.COSMETICS);
        Setting.ModeSetting styleSetting = isCosm ? getModuleModeSetting(editingModule) : null;
        if (styleSetting != null) {
            sy += 16;
            List<String> modes = styleSetting.getModes();
            int galleryCols = 3;
            int galleryCardH = 48;
            int galleryGap = 6;
            int gCardW = (w - galleryGap * (galleryCols - 1)) / galleryCols;
            for (int i = 0; i < modes.size(); i++) {
                String modeName = modes.get(i);
                int gc = i % galleryCols;
                int gr = i / galleryCols;
                int gx = x + gc * (gCardW + galleryGap);
                int gy = sy + gr * (galleryCardH + galleryGap);
                if (RenderUtil.isHovered(mouseX, mouseY, gx, gy, gCardW, galleryCardH)) {
                    styleSetting.setValue(modeName);
                    if (!editingModule.isEnabled()) {
                        editingModule.setEnabled(true);
                    }
                    ConfigManager.save();
                    return;
                }
            }
            int gRows = (modes.size() + galleryCols - 1) / galleryCols;
            sy += gRows * (galleryCardH + galleryGap) + 4;
        }

        for (Setting<?> s : editingModule.getSettings()) {
            if (RenderUtil.isHovered(mouseX, mouseY, x, sy, w, 26)) {
                if (s instanceof Setting.BooleanSetting) {
                    ((Setting.BooleanSetting) s).toggle();
                    ConfigManager.save();
                } else if (s instanceof Setting.SliderSetting) {
                    int barX = x + w - 135;
                    if (RenderUtil.isHovered(mouseX, mouseY, barX - 4, sy, 128, 26)) {
                        draggingSlider = (Setting.SliderSetting) s;
                        sliderX = barX;
                        sliderW = 120;
                        updateSlider(mouseX);
                    }
                } else if (s instanceof Setting.ModeSetting) {
                    ((Setting.ModeSetting) s).cycle();
                    ConfigManager.save();
                } else if (s instanceof Setting.ColorSetting) {
                    int px = x + w - (COLOR_PALETTE.length * 14) - 8;
                    for (int col : COLOR_PALETTE) {
                        if (RenderUtil.isHovered(mouseX, mouseY, px, sy + 6, 13, 14)) {
                            ((Setting.ColorSetting) s).setValue(col);
                            ConfigManager.save();
                            break;
                        }
                        px += 14;
                    }
                }
                return;
            }
            sy += rowH;
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (draggingSlider != null) { draggingSlider = null; ConfigManager.save(); }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset + (wheel > 0 ? -24 : 24)));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (viewingProfiles) {
            if (profileNameField.textboxKeyTyped(typedChar, keyCode)) return;
            if (profileDescField.textboxKeyTyped(typedChar, keyCode)) return;
        }
        if (searchField.textboxKeyTyped(typedChar, keyCode)) {
            scrollOffset = 0;
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE && editingModule != null) {
            editingModule = null;
            scrollOffset = 0;
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
