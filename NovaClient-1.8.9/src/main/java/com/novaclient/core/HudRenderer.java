package com.novaclient.core;

import com.novaclient.gui.GuiHudEditor;
import com.novaclient.modules.fps.InjectOptimizerModule;
import com.novaclient.modules.visual.BossBarModule;
import com.novaclient.modules.visual.ScoreboardModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.Collection;

/**
 * Renders enabled HUD widgets, handles BossBar/Scoreboard via Forge events (zero OptiFine GuiIngame conflict),
 * and isolates OpenGL state cleanly.
 */
public class HudRenderer {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int MAX_SCORE_LINES = 15;
    // Reused on the client thread to avoid rebuilding a list every rendered frame.
    private static final Score[] SCORE_BUFFER = new Score[MAX_SCORE_LINES];

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            PerformanceStats.beginFrame();
            com.novaclient.modules.fps.EntityCullingModule ent = ModuleManager.get(com.novaclient.modules.fps.EntityCullingModule.class);
            if (ent != null) ent.beginFrame();
            com.novaclient.modules.fps.TileEntityCullingModule tile = ModuleManager.get(com.novaclient.modules.fps.TileEntityCullingModule.class);
            if (tile != null) tile.beginFrame();
        }
    }

    @SubscribeEvent
    public void onRenderOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (event.type == RenderGameOverlayEvent.ElementType.ALL) {
            ScoreboardModule sb = ModuleManager.get(ScoreboardModule.class);
            GuiIngameForge.renderObjective = (sb == null || !sb.isEnabled());
        } else if (event.type == RenderGameOverlayEvent.ElementType.BOSSHEALTH) {
            BossBarModule boss = ModuleManager.get(BossBarModule.class);
            if (boss != null && boss.isEnabled()) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT) return;
        if (mc.gameSettings.showDebugInfo) return;

        InjectOptimizerModule opt = ModuleManager.get(InjectOptimizerModule.class);
        boolean isolate = opt != null && opt.isEnabled() && opt.isolateGlState.isEnabled();
        if (isolate) {
            GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
            GlStateManager.enableTexture2D();
        }

        if (!(mc.currentScreen instanceof GuiHudEditor)) {
            for (HudModule hud : ModuleManager.getHudModules()) {
                if (hud.isEnabled()) {
                    hud.draw(event.resolution, false);
                }
            }
        }

        ScoreboardModule sb = ModuleManager.get(ScoreboardModule.class);
        if (sb != null && sb.isEnabled() && mc.theWorld != null && mc.thePlayer != null) {
            Scoreboard scoreboard = mc.theWorld.getScoreboard();
            ScoreObjective objective = null;
            ScorePlayerTeam team = scoreboard.getPlayersTeam(mc.thePlayer.getName());
            if (team != null) {
                int slot = team.getChatFormat().getColorIndex();
                if (slot >= 0) {
                    objective = scoreboard.getObjectiveInDisplaySlot(3 + slot);
                }
            }
            if (objective == null) {
                objective = scoreboard.getObjectiveInDisplaySlot(1);
            }
            if (objective != null) {
                renderCustomScoreboard(objective, event.resolution, sb);
            }
        }

        if (isolate) {
            GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
        }
    }

    private static void renderCustomScoreboard(ScoreObjective objective, ScaledResolution scaledRes, ScoreboardModule mod) {
        FontRenderer fr = mc.fontRendererObj;
        if (fr == null) return;

        Scoreboard scoreboard = objective.getScoreboard();
        Collection<Score> rawScores = scoreboard.getSortedScores(objective);
        int scoreCount = 0;
        for (Score score : rawScores) {
            String playerName = score.getPlayerName();
            if (playerName != null && !playerName.startsWith("#")) {
                SCORE_BUFFER[scoreCount % MAX_SCORE_LINES] = score;
                scoreCount++;
            }
        }
        int displayedCount = Math.min(scoreCount, MAX_SCORE_LINES);
        int firstBufferIndex = scoreCount > MAX_SCORE_LINES ? scoreCount % MAX_SCORE_LINES : 0;

        boolean hideNums = mod.hideNumbers.isEnabled();
        boolean hideBg = mod.hideBackground.isEnabled();
        float scale = mod.scale.getFloat();

        int width = fr.getStringWidth(objective.getDisplayName());
        for (int i = 0; i < displayedCount; i++) {
            Score score = SCORE_BUFFER[(firstBufferIndex + i) % MAX_SCORE_LINES];
            ScorePlayerTeam team = scoreboard.getPlayersTeam(score.getPlayerName());
            String line = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
            if (!hideNums) {
                line += ": " + EnumChatFormatting.RED + score.getScorePoints();
            }
            width = Math.max(width, fr.getStringWidth(line));
        }

        int totalHeight = displayedCount * fr.FONT_HEIGHT;
        int srW = scaledRes.getScaledWidth();
        int srH = scaledRes.getScaledHeight();

        GlStateManager.pushMatrix();
        GlStateManager.translate(srW, srH * 0.5f, 0.0f);
        GlStateManager.scale(scale, scale, 1.0f);
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);

        int baseY = totalHeight / 2 + totalHeight / 3;
        int right = -3;
        int left = right - width;

        for (int i = 0; i < displayedCount; i++) {
            int index = i + 1;
            Score score = SCORE_BUFFER[(firstBufferIndex + i) % MAX_SCORE_LINES];
            ScorePlayerTeam team = scoreboard.getPlayersTeam(score.getPlayerName());
            String name = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
            String num = EnumChatFormatting.RED + "" + score.getScorePoints();
            int y = baseY - index * fr.FONT_HEIGHT;

            if (!hideBg) {
                Gui.drawRect(left - 2, y, right + 3, y + fr.FONT_HEIGHT, 1342177280);
            }
            fr.drawString(name, left, y, 553648127);
            if (!hideNums) {
                fr.drawString(num, right + 2 - fr.getStringWidth(num), y, 553648127);
            }

            if (index == displayedCount) {
                String title = objective.getDisplayName();
                if (!hideBg) {
                    Gui.drawRect(left - 2, y - fr.FONT_HEIGHT - 1, right + 3, y - 1, 1610612736);
                    Gui.drawRect(left - 2, y - 1, right + 3, y, 1342177280);
                }
                fr.drawString(title, left + width / 2 - fr.getStringWidth(title) / 2, y - fr.FONT_HEIGHT, 553648127);
            }
        }
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.popMatrix();
        for (int i = 0; i < displayedCount; i++) {
            SCORE_BUFFER[(firstBufferIndex + i) % MAX_SCORE_LINES] = null;
        }
    }
}
