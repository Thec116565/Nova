package com.novaclient.gui;

import com.novaclient.core.*;
import com.novaclient.core.Module;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GuiNovaMenu extends Screen {
    private static final int[] COLOR_PALETTE = {
        0xFFFFFFFF, 0xFF60A5FA, 0xFF34D399, 0xFFFACC15,
        0xFFF87171, 0xFFC084FC, 0xFFFB923C, 0xFF00FF88,
        0xFFFF4500, 0xFF00FF21, 0x63000000
    };

    private Category selectedCategory = null;
    private boolean viewingProfiles = false;
    private Module editingModule = null;
    private Setting.SliderSetting draggingSlider = null;
    private int sliderX, sliderW;

    private EditBox searchBox;
    private EditBox profileNameBox;
    private EditBox profileDescBox;
    private String profileNotice = "";
    private int profileNoticeColor = 0xFF4ADE80;

    private int scrollOffset = 0;
    private int maxScroll = 0;
    private int panelX, panelY, panelW, panelH;

    public GuiNovaMenu() {
        super(Component.literal("Menu NovaClient"));
    }

    @Override
    protected void init() {
        panelW = Math.min(540, width - 30);
        panelH = Math.min(340, height - 30);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        searchBox = new EditBox(font, panelX + panelW - 202, panelY + 10, 120, 20, Component.literal("T\u00ecm ki\u1ebfm"));
        searchBox.setHint(Component.literal("T\u00ecm ki\u1ebfm mod..."));
        searchBox.setMaxLength(32);
        searchBox.setResponder(q -> scrollOffset = 0);
        addRenderableWidget(searchBox);

        int sideW = 108;
        int contentX = panelX + sideW + 10;
        int contentY = panelY + 72;
        int contentW = panelW - sideW - 20;
        int halfW = (contentW - 18) / 2;

        profileNameBox = new EditBox(font, contentX + 6, contentY + 6, halfW, 18, Component.literal("T\u00ean"));
        profileNameBox.setHint(Component.literal("T\u00ean c\u1ea5u h\u00ecnh m\u1edbi..."));
        profileNameBox.setMaxLength(28);
        profileNameBox.setVisible(viewingProfiles);
        addRenderableWidget(profileNameBox);

        profileDescBox = new EditBox(font, contentX + 12 + halfW, contentY + 6, halfW, 18, Component.literal("M\u00f4 t\u1ea3"));
        profileDescBox.setHint(Component.literal("M\u00f4 t\u1ea3 ng\u1eafn..."));
        profileDescBox.setMaxLength(48);
        profileDescBox.setVisible(viewingProfiles);
        addRenderableWidget(profileDescBox);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        ConfigManager.save();
        super.onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (profileNameBox != null) profileNameBox.setVisible(viewingProfiles);
        if (profileDescBox != null) profileDescBox.setVisible(viewingProfiles);

        g.fill(0, 0, width, height, 0x66000000);
        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xEE0F131C);
        g.renderOutline(panelX, panelY, panelW, panelH, 0xFF243046);

        g.fill(panelX, panelY, panelX + panelW, panelY + 42, 0xFF141A27);
        g.fill(panelX, panelY + 42, panelX + panelW, panelY + 43, 0xFF232E44);

        g.drawString(font, "\u00a7b\u00a7lNOVA\u00a7f\u00a7lCLIENT \u00a78[RCTRL]", panelX + 14, panelY + 10, 0xFFFFFFFF, true);
        String telemetry = String.format("FPS: %d  |  \u0110\u00e3 \u1ea9n: %dE/%dB",
            minecraft.getFps(), PerformanceStats.getCulledEntities(), PerformanceStats.getCulledBlockEntities());
        if (BadlionApiManager.isServerActive()) {
            telemetry += "  |  \u00a7eBLC API: " + BadlionApiManager.getLockedModIds().size() + " kh\u00f3a";
        }
        g.drawString(font, telemetry, panelX + 14, panelY + 24, 0xFF94A3B8, false);

        int hudBtnX = panelX + panelW - 76;
        int hudBtnY = panelY + 10;
        boolean hovHud = inside(mouseX, mouseY, hudBtnX, hudBtnY, 64, 20);
        g.fill(hudBtnX, hudBtnY, hudBtnX + 64, hudBtnY + 20, hovHud ? 0xFF2563EB : 0xFF1D4ED8);
        g.drawString(font, "Ch\u1ec9nh HUD", hudBtnX + (64 - font.width("Ch\u1ec9nh HUD")) / 2, hudBtnY + 6, 0xFFFFFFFF, true);

        int barY = panelY + 48;
        if (viewingProfiles) {
            String cur = ProfileManager.getActiveProfileName();
            String label = "\u0110ang d\u00f9ng: " + (cur.isEmpty() ? "\u00a77T\u00f9y ch\u1ec9nh hi\u1ec7n t\u1ea1i" : ("\u00a7e" + cur));
            g.drawString(font, label, panelX + 120, barY + 5, 0xFFCBD5E1, false);
            if (!profileNotice.isEmpty()) {
                String n = font.plainSubstrByWidth(profileNotice, Math.max(80, panelW - 280));
                g.drawString(font, n, panelX + panelW - font.width(n) - 12, barY + 5, profileNoticeColor, false);
            }
        } else {
            g.drawString(font, "C\u1ea5u h\u00ecnh:", panelX + 120, barY + 5, 0xFF94A3B8, false);
            PresetManager.Preset[] presets = PresetManager.Preset.values();
            int px = panelX + 174;
            int totalQ = presets.length + 2;
            int pw = Math.max(24, Math.min(68, (panelW - 182 - 4 * (totalQ - 1)) / totalQ));
            String activeProf = ProfileManager.getActiveProfileName();
            for (PresetManager.Preset p : presets) {
                boolean active = activeProf.isEmpty() && PresetManager.getActivePreset() == p;
                boolean hov = inside(mouseX, mouseY, px, barY, pw, 18);
                g.fill(px, barY, px + pw, barY + 18, active ? 0xFF2563EB : (hov ? 0xFF232C3F : 0xFF171E2C));
                if (!active) g.renderOutline(px, barY, pw, 18, 0xFF2B3750);
                String lbl = font.plainSubstrByWidth(p.getLabel(), pw - 4);
                g.drawString(font, lbl, px + (pw - font.width(lbl)) / 2, barY + 5, 0xFFF8FAFC, false);
                px += pw + 4;
            }
            boolean lkActive = "LilKick Profile".equalsIgnoreCase(activeProf);
            boolean lkHov = inside(mouseX, mouseY, px, barY, pw, 18);
            g.fill(px, barY, px + pw, barY + 18, lkActive ? 0xFF7C3AED : (lkHov ? 0xFF5B21B6 : 0xFF2E1065));
            g.renderOutline(px, barY, pw, 18, 0xFFA855F7);
            String lk = font.plainSubstrByWidth("LilKick", pw - 4);
            g.drawString(font, lk, px + (pw - font.width(lk)) / 2, barY + 5, 0xFFFDF4FF, false);
            px += pw + 4;

            boolean svHov = inside(mouseX, mouseY, px, barY, pw, 18);
            g.fill(px, barY, px + pw, barY + 18, svHov ? 0xFF0F766E : 0xFF134E4A);
            g.renderOutline(px, barY, pw, 18, 0xFF14B8A6);
            String sv = font.plainSubstrByWidth("\u0110\u00e3 l\u01b0u...", pw - 4);
            g.drawString(font, sv, px + (pw - font.width(sv)) / 2, barY + 5, 0xFFCCFBF1, false);
        }

        int sideW = 108;
        g.fill(panelX + sideW, panelY + 43, panelX + sideW + 1, panelY + panelH, 0xFF232E44);
        drawSidebar(g, mouseX, mouseY, sideW);

        int contentX = panelX + sideW + 10;
        int contentY = panelY + 72;
        int contentW = panelW - sideW - 20;
        int contentH = panelH - 80;

        if (viewingProfiles) {
            drawProfilesView(g, mouseX, mouseY, contentX, contentY, contentW, contentH);
        } else {
            g.enableScissor(contentX, contentY, contentX + contentW, contentY + contentH);
            if (editingModule != null) {
                drawModuleSettings(g, mouseX, mouseY, contentX, contentY, contentW, contentH);
            } else {
                drawModuleGrid(g, mouseX, mouseY, contentX, contentY, contentW, contentH);
            }
            g.disableScissor();
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawProfilesView(GuiGraphics g, int mx, int my, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + 62, 0xFF141B29);
        g.renderOutline(x, y, w, 62, 0xFF243046);

        int btnY = y + 32;
        int gap = 6;
        int btnW = (w - 12 - gap * 3) / 4;
        drawActionBtn(g, mx, my, x + 6, btnY, btnW, 22, "+ L\u01b0u Hi\u1ec7n T\u1ea1i", 0xFF16A34A, 0xFF22C55E);
        drawActionBtn(g, mx, my, x + 6 + (btnW + gap), btnY, btnW, 22, "N\u1ea1p Badlion .zip", 0xFF4F46E5, 0xFF6366F1);
        drawActionBtn(g, mx, my, x + 6 + (btnW + gap) * 2, btnY, btnW, 22, "M\u1edf Th\u01b0 M\u1ee5c", 0xFF334155, 0xFF475569);
        drawActionBtn(g, mx, my, x + 6 + (btnW + gap) * 3, btnY, btnW, 22, "T\u1ea1o L\u1ea1i M\u1eabu", 0xFF1E293B, 0xFF334155);

        int listY = y + 68;
        int listH = h - 68;
        List<ProfileManager.ProfileEntry> profiles = ProfileManager.listProfiles();
        int rowH = 44, step = 48;
        maxScroll = Math.max(0, profiles.size() * step - listH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        g.enableScissor(x, listY, x + w, listY + listH);
        int cy = listY - scrollOffset;
        String activeName = ProfileManager.getActiveProfileName();
        for (ProfileManager.ProfileEntry pe : profiles) {
            if (cy + rowH >= listY && cy <= listY + listH) {
                boolean active = pe.name.equalsIgnoreCase(activeName);
                g.fill(x, cy, x + w, cy + rowH, active ? 0xFF172554 : 0xFF131824);
                g.renderOutline(x, cy, w, rowH, active ? 0xFF3B82F6 : 0xFF242E42);

                String title = pe.name + (active ? " \u00a7a[\u0110ang d\u00f9ng]" : (pe.builtin ? " \u00a7b[M\u1eabu]" : ""));
                g.drawString(font, font.plainSubstrByWidth(title, w - 182), x + 10, cy + 7, 0xFFFFFFFF, true);

                String sub = String.format("%s (%d/%d mod)", pe.description.isEmpty() ? "C\u1ea5u h\u00ecnh \u0111\u00e3 l\u01b0u" : pe.description, pe.enabledCount, pe.totalCount);
                g.drawString(font, font.plainSubstrByWidth(sub, w - 182), x + 10, cy + 22, 0xFF94A3B8, false);

                int rx = x + w - 170;
                int ry = cy + 12;
                drawActionBtn(g, mx, my, rx, ry, 34, 20, "B\u1eadt", active ? 0xFF16A34A : 0xFF2563EB, 0xFF3B82F6);
                drawActionBtn(g, mx, my, rx + 38, ry, 44, 20, "L\u01b0u \u0111\u00e8", 0xFF0F766E, 0xFF14B8A6);
                drawActionBtn(g, mx, my, rx + 86, ry, 48, 20, "S\u1eeda t\u00ean", 0xFF334155, 0xFF475569);
                drawActionBtn(g, mx, my, rx + 138, ry, 28, 20, "X\u00f3a", 0xFF991B1B, 0xFFDC2626);
            }
            cy += step;
        }
        g.disableScissor();
    }

    private void drawActionBtn(GuiGraphics g, int mx, int my, int x, int y, int w, int h, String label, int col, int hovCol) {
        boolean hov = inside(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, hov ? hovCol : col);
        String txt = font.plainSubstrByWidth(label, w - 4);
        g.drawString(font, txt, x + (w - font.width(txt)) / 2, y + (h - 8) / 2, 0xFFFFFFFF, false);
    }

    private void drawSidebar(GuiGraphics g, int mouseX, int mouseY, int sideW) {
        int y = panelY + 52;
        drawCatTab(g, "T\u1ea5t c\u1ea3 Mod", !viewingProfiles && editingModule == null && selectedCategory == null, panelX + 8, y, sideW - 16, mouseX, mouseY, false);
        y += 26;
        for (Category cat : Category.values()) {
            drawCatTab(g, cat.getLabel(), !viewingProfiles && editingModule == null && selectedCategory == cat, panelX + 8, y, sideW - 16, mouseX, mouseY, false);
            y += 26;
        }
        g.fill(panelX + 10, y + 2, panelX + sideW - 10, y + 3, 0xFF232E44);
        drawCatTab(g, "C\u1ea5u h\u00ecnh l\u01b0u", viewingProfiles, panelX + 8, y + 7, sideW - 16, mouseX, mouseY, true);
    }

    private void drawCatTab(GuiGraphics g, String label, boolean selected, int x, int y, int w, int mx, int my, boolean hl) {
        boolean hovered = inside(mx, my, x, y, w, 22);
        g.fill(x, y, x + w, y + 22, selected ? (hl ? 0xFF0F766E : 0xFF1E3A8A) : (hovered ? 0xFF1A2233 : 0xFF131823));
        if (selected) g.fill(x, y + 4, x + 3, y + 18, hl ? 0xFF2DD4BF : 0xFF60A5FA);
        g.drawString(font, font.plainSubstrByWidth(label, w - 10), x + 9, y + 7, selected ? 0xFFFFFFFF : (hl ? 0xFF5EEAD4 : 0xFFCBD5E1), false);
    }

    private List<Module> getFiltered() {
        String q = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        List<Module> list = new ArrayList<>();
        for (Module m : ModuleManager.getAll()) {
            if (selectedCategory != null && m.getCategory() != selectedCategory) continue;
            if (!q.isEmpty() && !m.getName().toLowerCase(Locale.ROOT).contains(q)
                && !m.getDescription().toLowerCase(Locale.ROOT).contains(q)) continue;
            list.add(m);
        }
        return list;
    }

    private void drawModuleGrid(GuiGraphics g, int mx, int my, int x, int y, int w, int h) {
        List<Module> list = getFiltered();
        int cols = 2, gap = 8, cardW = (w - gap) / cols, cardH = 54;
        int rows = (list.size() + 1) / 2;
        maxScroll = Math.max(0, rows * (cardH + gap) - h);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int cx = x + (i % cols) * (cardW + gap);
            int cy = y + (i / cols) * (cardH + gap) - scrollOffset;
            if (cy + cardH < y || cy > y + h) continue;

            boolean locked = m.isServerLocked();
            boolean enabled = m.isEnabled();
            boolean hov = inside(mx, my, cx, cy, cardW, cardH);
            g.fill(cx, cy, cx + cardW, cy + cardH, locked ? 0xFF231418 : (enabled ? 0xFF162136 : (hov ? 0xFF19202F : 0xFF131824)));
            g.renderOutline(cx, cy, cardW, cardH, locked ? 0xFFDC2626 : (enabled ? 0xFF2563EB : 0xFF242E42));

            g.drawString(font, font.plainSubstrByWidth(m.getName(), cardW - 18), cx + 10, cy + 8, locked ? 0xFFFCA5A5 : (enabled ? 0xFFFFFFFF : 0xFFCBD5E1), true);
            String desc = font.plainSubstrByWidth(locked ? m.getServerLockReason() : m.getDescription(), cardW - 20);
            g.drawString(font, desc, cx + 10, cy + 21, locked ? 0xFFF87171 : 0xFF94A3B8, false);

            int togW = locked ? 68 : 34;
            g.fill(cx + 10, cy + 35, cx + 10 + togW, cy + 48, locked ? 0xFF991B1B : (enabled ? 0xFF22C55E : 0xFF334155));
            String st = locked ? "SERVER KH\u00d3A" : (enabled ? "B\u1eacT" : "T\u1eaeT");
            g.drawString(font, st, cx + 10 + (togW - font.width(st)) / 2, cy + 38, 0xFFFFFFFF, false);

            if (!m.getSettings().isEmpty()) {
                int setX = cx + cardW - 56;
                boolean hovSet = inside(mx, my, setX, cy + 35, 48, 13);
                g.fill(setX, cy + 35, setX + 48, cy + 48, hovSet ? 0xFF334155 : 0xFF1E293B);
                g.drawString(font, "C\u00e0i \u0111\u1eb7t", setX + 6, cy + 38, 0xFFE2E8F0, false);
            }
        }
    }

    private void drawModuleSettings(GuiGraphics g, int mx, int my, int x, int y, int w, int h) {
        g.fill(x, y, x + 52, y + 18, 0xFF1E293B);
        g.drawString(font, "< L\u00f9i", x + 10, y + 5, 0xFFE2E8F0, false);
        g.drawString(font, "C\u00e0i \u0111\u1eb7t: " + editingModule.getName(), x + 62, y + 5, 0xFFFFFFFF, true);

        boolean locked = editingModule.isServerLocked();
        boolean on = editingModule.isEnabled();
        g.fill(x + w - 56, y, x + w, y + 18, locked ? 0xFF991B1B : (on ? 0xFF22C55E : 0xFF475569));
        String st = locked ? "KH\u00d3A" : (on ? "B\u1eacT" : "T\u1eaeT");
        g.drawString(font, st, x + w - 56 + (56 - font.width(st)) / 2, y + 5, 0xFFFFFFFF, false);

        List<Setting<?>> settings = editingModule.getSettings();
        maxScroll = Math.max(0, settings.size() * 32 - (h - 28));
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        int sy = y + 26 - scrollOffset;
        for (Setting<?> s : settings) {
            if (sy + 28 >= y + 24 && sy <= y + h) {
                g.fill(x, sy, x + w, sy + 26, 0xFF141B29);
                g.drawString(font, s.getName(), x + 10, sy + 5, 0xFFF1F5F9, false);
                g.drawString(font, font.plainSubstrByWidth(s.getDescription(), w - 170), x + 10, sy + 15, 0xFF64748B, false);

                if (s instanceof Setting.BooleanSetting bs) {
                    boolean val = bs.isEnabled();
                    g.fill(x + w - 42, sy + 6, x + w - 10, sy + 20, val ? 0xFF22C55E : 0xFF334155);
                    String lbl = val ? "B\u1eacT" : "T\u1eaeT";
                    g.drawString(font, lbl, x + w - 42 + (32 - font.width(lbl)) / 2, sy + 9, 0xFFFFFFFF, false);
                } else if (s instanceof Setting.SliderSetting sl) {
                    int bx = x + w - 135, by = sy + 10, bw = 120;
                    double pct = (sl.getValue() - sl.getMin()) / Math.max(0.0001, sl.getMax() - sl.getMin());
                    g.fill(bx, by, bx + bw, by + 5, 0xFF334155);
                    g.fill(bx, by, bx + Math.max(4, (int) (bw * pct)), by + 5, 0xFF3B82F6);
                    String vt = (sl.getStep() >= 1.0 ? String.valueOf(sl.getInt()) : String.format("%.2f", sl.getValue())) + sl.getSuffix();
                    g.drawString(font, vt, bx - font.width(vt) - 6, sy + 8, 0xFF93C5FD, false);
                    if (draggingSlider == sl) updateSlider(mx);
                } else if (s instanceof Setting.ModeSetting ms) {
                    String val = ms.getValue();
                    g.fill(x + w - 92, sy + 5, x + w - 10, sy + 21, 0xFF1E3A8A);
                    g.drawString(font, val, x + w - 92 + (82 - font.width(val)) / 2, sy + 9, 0xFFFFFFFF, false);
                } else if (s instanceof Setting.ColorSetting cs) {
                    int px = x + w - (COLOR_PALETTE.length * 14) - 8;
                    for (int col : COLOR_PALETTE) {
                        g.fill(px, sy + 7, px + 12, sy + 19, col);
                        if (col == cs.getArgb()) g.renderOutline(px - 1, sy + 6, 14, 14, 0xFFFFFFFF);
                        px += 14;
                    }
                }
            }
            sy += 32;
        }
    }

    private void updateSlider(double mx) {
        if (draggingSlider == null) return;
        double pct = Math.max(0.0, Math.min(1.0, (mx - sliderX) / Math.max(1, sliderW)));
        draggingSlider.setValue(draggingSlider.getMin() + pct * (draggingSlider.getMax() - draggingSlider.getMin()));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x();
        double my = event.y();
        int btn = event.button();

        if (inside(mx, my, panelX + panelW - 76, panelY + 10, 64, 20)) {
            minecraft.setScreen(new GuiHudEditor(this));
            return true;
        }

        if (!viewingProfiles) {
            PresetManager.Preset[] presets = PresetManager.Preset.values();
            int px = panelX + 174;
            int totalQ = presets.length + 2;
            int pw = Math.max(24, Math.min(68, (panelW - 182 - 4 * (totalQ - 1)) / totalQ));
            for (PresetManager.Preset p : presets) {
                if (inside(mx, my, px, panelY + 48, pw, 18)) {
                    PresetManager.apply(p);
                    return true;
                }
                px += pw + 4;
            }
            if (inside(mx, my, px, panelY + 48, pw, 18)) {
                ProfileManager.applyByName("LilKick Profile");
                return true;
            }
            px += pw + 4;
            if (inside(mx, my, px, panelY + 48, pw, 18)) {
                viewingProfiles = true; editingModule = null; scrollOffset = 0;
                return true;
            }
        }

        int sideW = 108, sy = panelY + 52;
        if (inside(mx, my, panelX + 8, sy, sideW - 16, 22)) {
            viewingProfiles = false; selectedCategory = null; editingModule = null; scrollOffset = 0;
            return true;
        }
        sy += 26;
        for (Category cat : Category.values()) {
            if (inside(mx, my, panelX + 8, sy, sideW - 16, 22)) {
                viewingProfiles = false; selectedCategory = cat; editingModule = null; scrollOffset = 0;
                return true;
            }
            sy += 26;
        }
        if (inside(mx, my, panelX + 8, sy + 7, sideW - 16, 22)) {
            viewingProfiles = true; editingModule = null; scrollOffset = 0;
            return true;
        }

        int contentX = panelX + sideW + 10, contentY = panelY + 72, contentW = panelW - sideW - 20, contentH = panelH - 80;
        if (!inside(mx, my, contentX, contentY, contentW, contentH)) return false;

        if (viewingProfiles) {
            return handleProfilesClick(mx, my, contentX, contentY, contentW, contentH);
        }

        if (editingModule != null) {
            if (inside(mx, my, contentX, contentY, 52, 18)) {
                editingModule = null; scrollOffset = 0; return true;
            }
            if (inside(mx, my, contentX + contentW - 48, contentY, 48, 18)) {
                editingModule.toggle(); ConfigManager.save(); return true;
            }
            int rowY = contentY + 26 - scrollOffset;
            for (Setting<?> s : editingModule.getSettings()) {
                if (inside(mx, my, contentX, rowY, contentW, 26)) {
                    if (s instanceof Setting.BooleanSetting bs) { bs.toggle(); ConfigManager.save(); }
                    else if (s instanceof Setting.SliderSetting sl) {
                        int bx = contentX + contentW - 135;
                        if (inside(mx, my, bx - 4, rowY, 128, 26)) {
                            draggingSlider = sl; sliderX = bx; sliderW = 120; updateSlider(mx);
                        }
                    } else if (s instanceof Setting.ModeSetting ms) { ms.cycle(); ConfigManager.save(); }
                    else if (s instanceof Setting.ColorSetting cs) {
                        int cpx = contentX + contentW - (COLOR_PALETTE.length * 14) - 8;
                        for (int col : COLOR_PALETTE) {
                            if (inside(mx, my, cpx, rowY + 6, 13, 14)) { cs.setValue(col); ConfigManager.save(); break; }
                            cpx += 14;
                        }
                    }
                    return true;
                }
                rowY += 32;
            }
        } else {
            List<Module> list = getFiltered();
            int cols = 2, gap = 8, cardW = (contentW - gap) / cols, cardH = 54;
            for (int i = 0; i < list.size(); i++) {
                Module m = list.get(i);
                int cx = contentX + (i % cols) * (cardW + gap);
                int cy = contentY + (i / cols) * (cardH + gap) - scrollOffset;
                if (!inside(mx, my, cx, cy, cardW, cardH)) continue;
                if (!m.getSettings().isEmpty() && (btn == 1 || inside(mx, my, cx + cardW - 56, cy + 35, 48, 13))) {
                    editingModule = m; scrollOffset = 0; return true;
                }
                m.toggle(); ConfigManager.save(); return true;
            }
        }
        return false;
    }

    private boolean handleProfilesClick(double mx, double my, int x, int y, int w, int h) {
        int btnY = y + 32, gap = 6, btnW = (w - 12 - gap * 3) / 4;
        if (inside(mx, my, x + 6, btnY, btnW, 22)) {
            ProfileManager.ProfileEntry saved = ProfileManager.saveNew(profileNameBox.getValue(), profileDescBox.getValue());
            if (saved != null) {
                profileNotice = "\u0110\u00e3 l\u01b0u c\u1ea5u h\u00ecnh: " + saved.name;
                profileNoticeColor = 0xFF4ADE80;
                profileNameBox.setValue("");
                profileDescBox.setValue("");
            }
            return true;
        }
        if (inside(mx, my, x + 6 + (btnW + gap), btnY, btnW, 22)) {
            int imported = ProfileManager.importAllFromImportFolder();
            profileNotice = imported > 0
                ? ("\u0110\u00e3 n\u1ea1p " + imported + " file t\u1eeb profiles/import!")
                : "Th\u1ea3 file .zip Badlion v\u00e0o config/novaclient/profiles/import/";
            profileNoticeColor = imported > 0 ? 0xFF4ADE80 : 0xFFFACC15;
            return true;
        }
        if (inside(mx, my, x + 6 + (btnW + gap) * 2, btnY, btnW, 22)) {
            ProfileManager.openProfilesFolder();
            profileNotice = "\u0110\u00e3 m\u1edf th\u01b0 m\u1ee5c profiles/";
            profileNoticeColor = 0xFF60A5FA;
            return true;
        }
        if (inside(mx, my, x + 6 + (btnW + gap) * 3, btnY, btnW, 22)) {
            ProfileManager.ensureDefaultProfiles(true);
            profileNotice = "\u0110\u00e3 kh\u00f4i ph\u1ee5c LilKick & m\u1eabu m\u1eb7c \u0111\u1ecbnh!";
            profileNoticeColor = 0xFF4ADE80;
            return true;
        }

        int listY = y + 68, listH = h - 68;
        if (!inside(mx, my, x, listY, w, listH)) return false;

        int cy = listY - scrollOffset, step = 48;
        for (ProfileManager.ProfileEntry pe : ProfileManager.listProfiles()) {
            if (inside(mx, my, x, cy, w, 44)) {
                int rx = x + w - 170, ry = cy + 12;
                if (inside(mx, my, rx, ry, 34, 20)) {
                    ProfileManager.apply(pe);
                    profileNotice = "\u0110\u00e3 b\u1eadt: " + pe.name;
                    profileNoticeColor = 0xFF4ADE80;
                    return true;
                }
                if (inside(mx, my, rx + 38, ry, 44, 20)) {
                    ProfileManager.overwrite(pe);
                    profileNotice = "\u0110\u00e3 l\u01b0u \u0111\u00e8 v\u00e0o: " + pe.name;
                    profileNoticeColor = 0xFF2DD4BF;
                    return true;
                }
                if (inside(mx, my, rx + 86, ry, 48, 20)) {
                    String nn = profileNameBox.getValue().trim();
                    String nd = profileDescBox.getValue().trim();
                    if (nn.isEmpty() && nd.isEmpty()) {
                        profileNameBox.setValue(pe.name);
                        profileDescBox.setValue(pe.description);
                        profileNotice = "S\u1eeda \u00f4 tr\u00ean r\u1ed3i b\u1ea5m S\u1eeda t\u00ean l\u1ea1i!";
                        profileNoticeColor = 0xFFFACC15;
                    } else {
                        ProfileManager.rename(pe, nn, nd);
                        profileNameBox.setValue("");
                        profileDescBox.setValue("");
                        profileNotice = "\u0110\u00e3 \u0111\u1ed5i t\u00ean c\u1ea5u h\u00ecnh!";
                        profileNoticeColor = 0xFF4ADE80;
                    }
                    return true;
                }
                if (inside(mx, my, rx + 138, ry, 28, 20)) {
                    ProfileManager.delete(pe);
                    profileNotice = "\u0110\u00e3 x\u00f3a: " + pe.name;
                    profileNoticeColor = 0xFFF87171;
                    return true;
                }
            }
            cy += step;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider != null) {
            draggingSlider = null;
            ConfigManager.save();
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset + (sy > 0 ? -24 : 24)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE && editingModule != null) {
            editingModule = null; scrollOffset = 0; return true;
        }
        return super.keyPressed(event);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
