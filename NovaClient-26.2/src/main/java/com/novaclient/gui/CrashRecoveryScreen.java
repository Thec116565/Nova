package com.novaclient.gui;

import com.novaclient.core.CrashPatchHelper;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.CrashPatchModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class CrashRecoveryScreen extends Screen {
    private final String suspect;
    private final String summaryLine;
    private final String rawReport;
    private final Path savedPath;
    private final List<String> traceLines = new ArrayList<>();
    private String copyNotice = "";
    private long copyNoticeUntil = 0L;

    public CrashRecoveryScreen(String suspect, String summaryLine, String rawReport, Path savedPath) {
        super(Component.literal("CrashPatch Recovery"));
        this.suspect = suspect;
        this.summaryLine = summaryLine;
        this.rawReport = rawReport;
        this.savedPath = savedPath;
        String redacted = CrashPatchHelper.redactReport(rawReport);
        String[] split = redacted.split("\\r?\\n");
        for (int i = 0; i < Math.min(split.length, 40); i++) {
            traceLines.add(split[i].replace("\t", "  "));
        }
    }

    @Override
    protected void init() {
        int panelW = Math.min(480, width - 24);
        int panelH = Math.min(280, height - 24);
        int panelX = (width - panelW) / 2;
        int panelY = (height - panelH) / 2;
        int btnY = panelY + panelH - 28;
        int gap = 8;
        int btnW = (panelW - 24 - gap * 2) / 3;

        addRenderableWidget(Button.builder(Component.literal("Ch\u01a1i M\u1ea1ng"), b -> {
            if (minecraft != null && minecraft.gui != null) minecraft.gui.setScreen(new JoinMultiplayerScreen(new TitleScreen()));
        }).bounds(panelX + 12, btnY, btnW, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Menu Ch\u00ednh"), b -> {
            if (minecraft != null && minecraft.gui != null) minecraft.gui.setScreen(new TitleScreen());
        }).bounds(panelX + 12 + (btnW + gap), btnY, btnW, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Copy Log \u1ea8n Danh"), b -> {
            if (minecraft != null) {
                CrashPatchModule mod = ModuleManager.get(CrashPatchModule.class);
                String out = (mod == null || mod.redactLogs.isEnabled()) ? CrashPatchHelper.redactReport(rawReport) : rawReport;
                minecraft.keyboardHandler.setClipboard(out);
                copyNotice = "\u2713 \u0110\u00e3 copy log \u0111\u00e3 \u1ea9n danh v\u00e0o Clipboard!";
                copyNoticeUntil = System.currentTimeMillis() + 3500L;
            }
        }).bounds(panelX + 12 + (btnW + gap) * 2, btnY, btnW, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int panelW = Math.min(480, width - 24);
        int panelH = Math.min(280, height - 24);
        int panelX = (width - panelW) / 2;
        int panelY = (height - panelH) / 2;

        g.fill(0, 0, width, height, 0xCC070A10);
        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF20D111A);
        g.outline(panelX, panelY, panelW, panelH, 0xFFDC2626);
        g.fill(panelX, panelY, panelX + panelW, panelY + 42, 0xFF1F1218);

        g.text(font, "\u00a7c\u00a7lCRASHPATCH \u00a77\u2022 \u00a7f\u0110\u00c3 CH\u1eb6N V\u0102NG GAME TH\u00c0NH C\u00d4NG!", panelX + 14, panelY + 10, 0xFFFFFFFF, true);
        g.text(font, "Ngu\u1ed3n nghi v\u1ea5n: \u00a7e" + suspect, panelX + 14, panelY + 24, 0xFFCBD5E1, false);
        g.text(font, font.plainSubstrByWidth("\u00a7c" + summaryLine, panelW - 28), panelX + 14, panelY + 50, 0xFFFCA5A5, false);

        int boxX = panelX + 12, boxY = panelY + 64, boxW = panelW - 24, boxH = panelH - 108;
        g.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xFF070A10);
        g.outline(boxX, boxY, boxW, boxH, 0xFF1E293B);

        int maxLines = Math.max(4, (boxH - 10) / 11);
        for (int i = 0; i < Math.min(maxLines, traceLines.size()); i++) {
            g.text(font, font.plainSubstrByWidth(traceLines.get(i), boxW - 12), boxX + 6, boxY + 5 + i * 11, 0xFF94A3B8, false);
        }

        if (System.currentTimeMillis() < copyNoticeUntil && !copyNotice.isEmpty()) {
            g.text(font, "\u00a7a" + copyNotice, panelX + 14, panelY + panelH - 40, 0xFF4ADE80, true);
        } else if (savedPath != null) {
            g.text(font, "Log: " + savedPath.getFileName(), panelX + 14, panelY + panelH - 40, 0xFF64748B, false);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }
}
