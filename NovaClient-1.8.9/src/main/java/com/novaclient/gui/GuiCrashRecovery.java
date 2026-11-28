package com.novaclient.gui;

import com.novaclient.core.CrashPatchHelper;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.CrashPatchModule;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.crash.CrashReport;
import org.lwjgl.input.Mouse;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * In-game CrashPatch recovery screen allowing immediate return to Multiplayer/MainMenu
 * and 1-click redacted crash log copy without restarting Minecraft.
 */
public class GuiCrashRecovery extends GuiScreen {
    private final CrashReport report;
    private final File savedFile;
    private final String suspect;
    private final String summaryLine;
    private final List<String> traceLines = new ArrayList<>();
    private int scrollOffset = 0;
    private String copyNotice = "";
    private long copyNoticeUntil = 0L;

    public GuiCrashRecovery(CrashReport report, File savedFile) {
        this.report = report;
        this.savedFile = savedFile;
        Throwable cause = report != null ? report.getCrashCause() : null;
        this.suspect = CrashPatchHelper.identifySuspect(cause);
        this.summaryLine = cause != null
            ? (cause.getClass().getSimpleName() + ": " + String.valueOf(cause.getMessage()))
            : "Uncaught Runtime Exception";

        if (report != null) {
            String full = CrashPatchHelper.redactReport(report.getCompleteReport());
            String[] raw = full.split("\\r?\\n");
            for (int i = 0; i < Math.min(raw.length, 140); i++) {
                traceLines.add(raw[i].replace("\t", "  "));
            }
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int maxScroll = Math.max(0, traceLines.size() - 10);
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (wheel > 0 ? 3 : -3)));
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        int panelW = Math.min(500, width - 24);
        int panelH = Math.min(300, height - 24);
        int panelX = (width - panelW) / 2;
        int panelY = (height - panelH) / 2;

        RenderUtil.drawRoundedRect(panelX, panelY, panelW, panelH, 8.0f, 0xF20D111A);
        RenderUtil.drawRoundedOutline(panelX, panelY, panelW, panelH, 8.0f, 1.3f, 0xFFDC2626);

        // Header banner
        RenderUtil.drawRoundedRect(panelX, panelY, panelW, 46, 8.0f, 0xFF1F1218);
        RenderUtil.drawSolidRect(panelX, panelY + 45, panelX + panelW, panelY + 46, 0xFF7F1D1D);
        fontRendererObj.drawStringWithShadow(
            "\u00a7c\u00a7lCRASHPATCH \u00a77\u2022 \u00a7f\u0110\u00c3 CH\u1eb6N V\u0102NG GAME TH\u00c0NH C\u00d4NG!",
            panelX + 14, panelY + 10, 0xFFFFFFFF
        );
        fontRendererObj.drawString(
            "Ngu\u1ed3n nghi v\u1ea5n: \u00a7e" + suspect,
            panelX + 14, panelY + 25, 0xFFCBD5E1
        );

        String trimmedSummary = fontRendererObj.trimStringToWidth("\u00a7c" + summaryLine, panelW - 28);
        fontRendererObj.drawString(trimmedSummary, panelX + 14, panelY + 54, 0xFFFCA5A5);

        // Stack trace box
        int boxX = panelX + 12;
        int boxY = panelY + 69;
        int boxW = panelW - 24;
        int boxH = panelH - 116;
        RenderUtil.drawRoundedRect(boxX, boxY, boxW, boxH, 5.0f, 0xFF070A10);
        RenderUtil.drawRoundedOutline(boxX, boxY, boxW, boxH, 5.0f, 1.0f, 0xFF1E293B);

        int maxVisible = Math.max(4, (boxH - 12) / 11);
        for (int i = 0; i < maxVisible; i++) {
            int idx = scrollOffset + i;
            if (idx >= traceLines.size()) break;
            String ln = fontRendererObj.trimStringToWidth(traceLines.get(idx), boxW - 14);
            fontRendererObj.drawString(ln, boxX + 7, boxY + 6 + i * 11, 0xFF94A3B8);
        }

        if (System.currentTimeMillis() < copyNoticeUntil && !copyNotice.isEmpty()) {
            fontRendererObj.drawStringWithShadow("\u00a7a" + copyNotice, panelX + 14, panelY + panelH - 42, 0xFF4ADE80);
        } else if (savedFile != null) {
            String pathInfo = "File log: " + savedFile.getName() + " (L\u0103n chu\u1ed9t \u0111\u1ec3 xem chi ti\u1ebft)";
            fontRendererObj.drawString(fontRendererObj.trimStringToWidth(pathInfo, panelW - 28), panelX + 14, panelY + panelH - 42, 0xFF64748B);
        }

        // Action buttons
        int btnY = panelY + panelH - 28;
        int gap = 6;
        int btnW = (panelW - 24 - gap * 3) / 4;
        drawActionButton(panelX + 12, btnY, btnW, 20, "Ch\u01a1i M\u1ea1ng", 0xFF0284C7, 0xFF0369A1, mouseX, mouseY);
        drawActionButton(panelX + 12 + (btnW + gap), btnY, btnW, 20, "Menu Ch\u00ednh", 0xFF1E293B, 0xFF334155, mouseX, mouseY);
        drawActionButton(panelX + 12 + (btnW + gap) * 2, btnY, btnW, 20, "Copy Log \u1ea8n Danh", 0xFF0F766E, 0xFF0D9488, mouseX, mouseY);
        drawActionButton(panelX + 12 + (btnW + gap) * 3, btnY, btnW, 20, "M\u1edf File Crash", 0xFF1E293B, 0xFF334155, mouseX, mouseY);
    }

    private void drawActionButton(int x, int y, int w, int h, String label, int bg, int hoverBg, int mx, int my) {
        boolean hov = RenderUtil.isHovered(mx, my, x, y, w, h);
        RenderUtil.drawRoundedRect(x, y, w, h, 4.0f, hov ? hoverBg : bg);
        RenderUtil.drawRoundedOutline(x, y, w, h, 4.0f, 1.0f, 0xFF475569);
        int tw = fontRendererObj.getStringWidth(label);
        fontRendererObj.drawStringWithShadow(label, x + (w - tw) / 2.0f, y + 6.0f, 0xFFF8FAFC);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0) return;

        int panelW = Math.min(500, width - 24);
        int panelH = Math.min(300, height - 24);
        int panelX = (width - panelW) / 2;
        int panelY = (height - panelH) / 2;
        int btnY = panelY + panelH - 28;
        int gap = 6;
        int btnW = (panelW - 24 - gap * 3) / 4;

        if (RenderUtil.isHovered(mouseX, mouseY, panelX + 12, btnY, btnW, 20)) {
            mc.displayGuiScreen(new GuiMultiplayer(new GuiMainMenu()));
        } else if (RenderUtil.isHovered(mouseX, mouseY, panelX + 12 + (btnW + gap), btnY, btnW, 20)) {
            mc.displayGuiScreen(new GuiMainMenu());
        } else if (RenderUtil.isHovered(mouseX, mouseY, panelX + 12 + (btnW + gap) * 2, btnY, btnW, 20)) {
            if (report != null) {
                CrashPatchModule mod = ModuleManager.get(CrashPatchModule.class);
                String raw = report.getCompleteReport();
                String text = (mod == null || mod.redactLogs.isEnabled()) ? CrashPatchHelper.redactReport(raw) : raw;
                GuiScreen.setClipboardString(text);
                copyNotice = "\u2713 \u0110\u00e3 sao ch\u00e9p b\u00e1o c\u00e1o crash (\u0111\u00e3 \u1ea9n th\u00f4ng tin nh\u1ea1y c\u1ea3m) v\u00e0o Clipboard!";
                copyNoticeUntil = System.currentTimeMillis() + 4000L;
            }
        } else if (RenderUtil.isHovered(mouseX, mouseY, panelX + 12 + (btnW + gap) * 3, btnY, btnW, 20)) {
            if (savedFile != null && savedFile.getParentFile() != null) {
                try {
                    Desktop.getDesktop().open(savedFile.getParentFile());
                } catch (Throwable ignored) {}
            }
        }
    }
}
