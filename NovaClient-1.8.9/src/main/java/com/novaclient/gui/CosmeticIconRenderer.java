package com.novaclient.gui;

import com.novaclient.modules.cosmetics.PixelWingMeshes;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/**
 * Renders crisp 2D Pixel-Art / Miniature Equipment Thumbnails inside GuiNovaMenu
 * so the user can visually preview every cosmetic style before clicking to equip it.
 */
public final class CosmeticIconRenderer {

    private CosmeticIconRenderer() {}

    public static void drawThumbnail(String moduleId, String style, int x, int y, int w, int h) {
        if (moduleId == null) return;
        String st = (style == null) ? "" : style;

        if ("cosmetic_wings".equals(moduleId)) {
            drawWingPairThumbnail(st, x, y, w, h);
        } else if ("cosmetic_headgear".equals(moduleId)) {
            drawHeadgearThumbnail(st, x, y, w, h);
        } else if ("cosmetic_bodywear".equals(moduleId)) {
            drawBodywearThumbnail(st, x, y, w, h);
        } else if ("cosmetic_pet".equals(moduleId)) {
            drawPetThumbnail(st, x, y, w, h);
        } else if ("cosmetic_aura".equals(moduleId)) {
            drawAuraThumbnail(st, x, y, w, h);
        } else if ("cosmetic_cape".equals(moduleId)) {
            drawCapeThumbnail(st, x, y, w, h);
        } else if ("cosmetic_halo".equals(moduleId)) {
            drawHaloThumbnail(st, x, y, w, h);
        }
    }

    private static void drawWingPairThumbnail(String style, int x, int y, int w, int h) {
        int[][] grid = PixelWingMeshes.getPreviewGrid(style);
        if (grid == null) return;

        float cx = x + w * 0.5f;
        float cy = y + h * 0.52f;
        float scaleX = Math.min(w / 145.0f, h / 64.0f);
        float scaleY = scaleX;

        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GL11.glBegin(GL11.GL_QUADS);

        // Center mini body silhouette
        GL11.glColor4f(0.28f, 0.28f, 0.34f, 0.85f);
        float bw = 3.0f * scaleX;
        float bh = 12.0f * scaleY;
        GL11.glVertex2f(cx - bw, cy - bh);
        GL11.glVertex2f(cx - bw, cy + bh);
        GL11.glVertex2f(cx + bw, cy + bh);
        GL11.glVertex2f(cx + bw, cy - bh);

        int step = 2;
        float pw = step * scaleX;
        float ph = step * scaleY;
        for (int py = 0; py < PixelWingMeshes.H; py += step) {
            float ry0 = cy + (py - 29) * scaleY;
            float ry1 = ry0 + ph;
            for (int px = 0; px < PixelWingMeshes.W; px += step) {
                int rgb = grid[py][px];
                if (rgb == 0) continue;
                float r = ((rgb >> 16) & 0xFF) / 255.0f;
                float g = ((rgb >> 8) & 0xFF) / 255.0f;
                float b = (rgb & 0xFF) / 255.0f;
                GL11.glColor4f(r, g, b, 1.0f);

                // Right wing
                float rx0 = cx + (4 + px) * scaleX;
                float rx1 = rx0 + pw;
                GL11.glVertex2f(rx0, ry0);
                GL11.glVertex2f(rx0, ry1);
                GL11.glVertex2f(rx1, ry1);
                GL11.glVertex2f(rx1, ry0);

                // Left wing
                float lx1 = cx - (4 + px) * scaleX;
                float lx0 = lx1 - pw;
                GL11.glVertex2f(lx0, ry0);
                GL11.glVertex2f(lx0, ry1);
                GL11.glVertex2f(lx1, ry1);
                GL11.glVertex2f(lx1, ry0);
            }
        }
        GL11.glEnd();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static void drawHeadgearThumbnail(String style, int x, int y, int w, int h) {
        int cx = x + w / 2;
        int cy = y + h / 2 + 2;
        // Base head silhouette
        RenderUtil.drawSolidRect(cx - 6, cy - 4, cx + 6, cy + 8, 0xFF282A36);

        if ("M\u0169 L\u01b0\u1ee1ng Long".equals(style)) {
            // Jade-Cyan Imperial Dragon Crown + Golden Antlers + Flowing Golden Whiskers
            RenderUtil.drawSolidRect(cx - 8, cy - 8, cx + 8, cy + 1, 0xFF0B4F6C);
            RenderUtil.drawSolidRect(cx - 7, cy - 10, cx + 7, cy - 6, 0xFF19A7CE);
            RenderUtil.drawSolidRect(cx - 8, cy - 3, cx + 8, cy - 1, 0xFFF4B41A);
            RenderUtil.drawSolidRect(cx - 2, cy - 5, cx + 2, cy - 2, 0xFF76F7FF); // Pearl
            // Antlers
            RenderUtil.drawSolidRect(cx - 10, cy - 13, cx - 7, cy - 8, 0xFFF4B41A);
            RenderUtil.drawSolidRect(cx + 7, cy - 13, cx + 10, cy - 8, 0xFFF4B41A);
            // Whiskers
            RenderUtil.drawSolidRect(cx - 11, cy, cx - 8, cy + 7, 0xFFF4B41A);
            RenderUtil.drawSolidRect(cx + 8, cy, cx + 11, cy + 7, 0xFFF4B41A);
        } else if ("S\u1eebng Long V\u01b0\u01a1ng".equals(style)) {
            RenderUtil.drawSolidRect(cx - 7, cy - 5, cx + 7, cy - 3, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 2, cy - 8, cx + 2, cy - 5, 0xFFEF4444);
            // Branched crimson-gold horns
            RenderUtil.drawSolidRect(cx - 11, cy - 12, cx - 7, cy - 5, 0xFFDC2626);
            RenderUtil.drawSolidRect(cx - 13, cy - 14, cx - 10, cy - 10, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx + 7, cy - 12, cx + 11, cy - 5, 0xFFDC2626);
            RenderUtil.drawSolidRect(cx + 10, cy - 14, cx + 13, cy - 10, 0xFFFACC15);
        } else if ("Tai H\u1ed3 Ly".equals(style)) {
            // Tall Sakura-Pink Kitsune Fox Ears + Side White/Red Mask
            RenderUtil.drawSolidRect(cx - 9, cy - 13, cx - 4, cy - 4, 0xFFF472B6);
            RenderUtil.drawSolidRect(cx - 8, cy - 11, cx - 5, cy - 5, 0xFFFFF5F8);
            RenderUtil.drawSolidRect(cx + 4, cy - 13, cx + 9, cy - 4, 0xFFF472B6);
            RenderUtil.drawSolidRect(cx + 5, cy - 11, cx + 8, cy - 5, 0xFFFFF5F8);
            RenderUtil.drawSolidRect(cx - 11, cy - 4, cx - 6, cy + 3, 0xFFFFFFFF);
            RenderUtil.drawSolidRect(cx - 10, cy - 2, cx - 8, cy, 0xFFEF4444);
        } else if ("K\u00ednh Cyber".equals(style)) {
            RenderUtil.drawSolidRect(cx - 8, cy - 2, cx + 8, cy + 2, 0xFF38BDF8);
            RenderUtil.drawSolidRect(cx - 8, cy - 3, cx + 8, cy - 2, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 10, cy - 11, cx - 8, cy + 2, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx + 8, cy - 11, cx + 10, cy + 2, 0xFFFACC15);
        } else if ("V\u01b0\u01a1ng Mi\u1ec7n".equals(style)) {
            RenderUtil.drawSolidRect(cx - 7, cy - 7, cx + 7, cy - 3, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 7, cy - 11, cx - 5, cy - 7, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 1, cy - 12, cx + 1, cy - 7, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx + 5, cy - 11, cx + 7, cy - 7, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 1, cy - 6, cx + 1, cy - 4, 0xFFEF4444);
        } else if ("M\u0169 La M\u00e3".equals(style)) {
            RenderUtil.drawSolidRect(cx - 7, cy - 7, cx + 7, cy - 2, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 3, cy - 13, cx + 4, cy - 7, 0xFFDC2626);
        } else if ("S\u1eebng \u00c1c Qu\u1ef7".equals(style)) {
            RenderUtil.drawSolidRect(cx - 11, cy - 12, cx - 6, cy - 4, 0xFFDC2626);
            RenderUtil.drawSolidRect(cx + 6, cy - 12, cx + 11, cy - 4, 0xFFDC2626);
        } else if ("Tai M\u00e8o".equals(style)) {
            RenderUtil.drawSolidRect(cx - 8, cy - 10, cx - 3, cy - 4, 0xFFF472B6);
            RenderUtil.drawSolidRect(cx + 3, cy - 10, cx + 8, cy - 4, 0xFFF472B6);
        } else if ("M\u0169 Phi H\u00e0nh Gia".equals(style)) {
            RenderUtil.drawSolidRect(cx - 8, cy - 8, cx + 8, cy + 8, 0xFFE2E8F0);
            RenderUtil.drawSolidRect(cx - 6, cy - 4, cx + 6, cy + 4, 0xFF38BDF8);
        } else { // Băng Đô
            RenderUtil.drawSolidRect(cx - 7, cy - 3, cx + 7, cy, 0xFFEF4444);
            RenderUtil.drawSolidRect(cx + 7, cy - 2, cx + 13, cy + 5, 0xFFEF4444);
        }
    }

    private static void drawBodywearThumbnail(String style, int x, int y, int w, int h) {
        int cx = x + w / 2;
        int cy = y + h / 2;

        if ("Th\u1ea7n Binh Long V\u01b0\u01a1ng".equals(style)) {
            // Diagonal Dragon Halberd (Long Thương) + Round Jade-Gold Dragon Shield + 3 Red Tassels
            for (int i = -10; i <= 10; i++) {
                RenderUtil.drawSolidRect(cx + i - 1, cy - i - 1, cx + i + 1, cy - i + 1, i > 5 ? 0xFF76F7FF : 0xFFD92B2B);
            }
            RenderUtil.drawSolidRect(cx - 8, cy - 7, cx + 8, cy + 7, 0xFFF4B41A);
            RenderUtil.drawSolidRect(cx - 6, cy - 5, cx + 6, cy + 5, 0xFF0B4F6C);
            RenderUtil.drawSolidRect(cx - 3, cy - 2, cx + 3, cy + 2, 0xFFF4B41A);
            RenderUtil.drawSolidRect(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF76F7FF);
            // 3 Red Silk Tassels below shield
            RenderUtil.drawSolidRect(cx - 5, cy + 7, cx - 3, cy + 13, 0xFFD92B2B);
            RenderUtil.drawSolidRect(cx - 1, cy + 7, cx + 1, cy + 14, 0xFFD92B2B);
            RenderUtil.drawSolidRect(cx + 3, cy + 7, cx + 5, cy + 13, 0xFFD92B2B);
        } else if ("\u0110u\u00f4i R\u1ed3ng 3D".equals(style)) {
            // S-Curved 10-Segment Dragon Tail with Golden Spines
            int[] tx = {-10, -7, -3, 1, 5, 9, 12};
            int[] ty = {-6, -1, 4, 8, 9, 6, 1};
            for (int i = 0; i < tx.length; i++) {
                int r = (i < 3) ? 3 : 2;
                RenderUtil.drawSolidRect(cx + tx[i] - r, cy + ty[i] - r + 1, cx + tx[i] + r, cy + ty[i] + r + 1, 0xFFFACC15);
                RenderUtil.drawSolidRect(cx + tx[i] - r, cy + ty[i] - r, cx + tx[i] + r, cy + ty[i] + r, 0xFFDC2626);
                RenderUtil.drawSolidRect(cx + tx[i] - 1, cy + ty[i] - r - 2, cx + tx[i] + 1, cy + ty[i] - r, 0xFFFFEE88);
            }
        } else if ("C\u1eedu V\u0129 3D".equals(style)) {
            // 7 Radial Sakura Kitsune Tails
            int[] angles = {-14, -9, -4, 0, 4, 9, 14};
            for (int a : angles) {
                RenderUtil.drawSolidRect(cx + a / 2 - 2, cy - 1, cx + a / 2 + 2, cy + 6, 0xFFF472B6);
                RenderUtil.drawSolidRect(cx + a - 2, cy + 5, cx + a + 2, cy + 11, 0xFFFFF5F8);
            }
            RenderUtil.drawSolidRect(cx - 14, cy - 8, cx - 11, cy - 5, 0xFF38BDF8);
            RenderUtil.drawSolidRect(cx + 11, cy - 8, cx + 14, cy - 5, 0xFF38BDF8);
        } else if ("L\u01b0\u1ee1i H\u00e1i T\u1eed Th\u1ea7n".equals(style)) {
            for (int i = -10; i <= 10; i++) {
                RenderUtil.drawSolidRect(cx - i / 2 - 1, cy + i, cx - i / 2 + 1, cy + i + 2, 0xFF334155);
            }
            RenderUtil.drawSolidRect(cx + 2, cy - 10, cx + 14, cy - 7, 0xFFDC2626);
            RenderUtil.drawSolidRect(cx + 11, cy - 7, cx + 15, cy - 2, 0xFFEF4444);
        } else if ("Th\u00e1nh Ki\u1ebfm".equals(style)) {
            RenderUtil.drawSolidRect(cx - 2, cy - 11, cx + 2, cy + 11, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 7, cy - 6, cx + 7, cy - 3, 0xFFFFF7AE);
            RenderUtil.drawSolidRect(cx - 10, cy - 4, cx - 8, cy + 7, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx + 8, cy - 4, cx + 10, cy + 7, 0xFFFACC15);
        } else if ("\u0110\u1ed9ng C\u01a1 Mecha".equals(style)) {
            RenderUtil.drawSolidRect(cx - 6, cy - 7, cx + 6, cy + 5, 0xFF1E293B);
            RenderUtil.drawSolidRect(cx - 3, cy - 4, cx + 3, cy + 2, 0xFF38BDF8);
            RenderUtil.drawSolidRect(cx - 11, cy + 3, cx - 7, cy + 11, 0xFF76F7FF);
            RenderUtil.drawSolidRect(cx + 7, cy + 3, cx + 11, cy + 11, 0xFF76F7FF);
        } else if ("Song Ki\u1ebfm".equals(style)) {
            for (int i = -9; i <= 9; i++) {
                RenderUtil.drawSolidRect(cx + i - 1, cy + i - 1, cx + i + 1, cy + i + 1, 0xFFE2E8F0);
                RenderUtil.drawSolidRect(cx - i - 1, cy + i - 1, cx - i + 1, cy + i + 1, 0xFFE2E8F0);
            }
        } else if ("Balo Du H\u00e0nh".equals(style)) {
            RenderUtil.drawSolidRect(cx - 7, cy - 7, cx + 7, cy + 8, 0xFF92400E);
            RenderUtil.drawSolidRect(cx - 8, cy - 10, cx + 8, cy - 6, 0xFF38BDF8);
            RenderUtil.drawSolidRect(cx - 2, cy - 1, cx + 2, cy + 3, 0xFFFACC15);
        } else if ("Khi\u00ean Chi\u1ebfn".equals(style)) {
            RenderUtil.drawSolidRect(cx - 8, cy - 9, cx + 8, cy + 8, 0xFF1E293B);
            RenderUtil.drawSolidRect(cx - 6, cy - 7, cx + 6, cy + 6, 0xFF3B82F6);
            RenderUtil.drawSolidRect(cx - 1, cy - 7, cx + 1, cy + 6, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 6, cy - 2, cx + 6, cy, 0xFFFACC15);
        } else { // Đại Kiếm
            RenderUtil.drawSolidRect(cx - 2, cy - 11, cx + 2, cy + 11, 0xFFE2E8F0);
            RenderUtil.drawSolidRect(cx - 6, cy - 6, cx + 6, cy - 4, 0xFFFACC15);
        }
    }

    private static void drawPetThumbnail(String style, int x, int y, int w, int h) {
        int cx = x + w / 2;
        int cy = y + h / 2;

        if ("Ti\u1ec3u Thanh Long".equals(style)) {
            // S-Curved Eastern Azure Dragon on White Clouds
            RenderUtil.drawSolidRect(cx - 12, cy + 4, cx + 10, cy + 9, 0xFFE8F9FD);
            RenderUtil.drawSolidRect(cx - 9, cy - 2, cx + 6, cy + 4, 0xFF19A7CE);
            RenderUtil.drawSolidRect(cx + 2, cy - 8, cx + 11, cy - 1, 0xFF19A7CE);
            RenderUtil.drawSolidRect(cx + 5, cy - 12, cx + 8, cy - 8, 0xFFF4B41A); // Antlers
            RenderUtil.drawSolidRect(cx - 9, cy - 4, cx + 2, cy - 2, 0xFFF4B41A); // Golden mane
            RenderUtil.drawSolidRect(cx + 7, cy - 6, cx + 9, cy - 4, 0xFFF4B41A); // Eye
        } else if ("R\u1ed3ng Con".equals(style)) {
            RenderUtil.drawSolidRect(cx - 8, cy - 2, cx + 5, cy + 5, 0xFFDC2626);
            RenderUtil.drawSolidRect(cx + 2, cy - 7, cx + 10, cy, 0xFFEF4444);
            RenderUtil.drawSolidRect(cx - 6, cy - 9, cx + 1, cy - 2, 0xFFFACC15); // Wing
            RenderUtil.drawSolidRect(cx + 6, cy - 5, cx + 8, cy - 3, 0xFFFACC15);
        } else if ("H\u1ed3 Ly Con".equals(style)) {
            RenderUtil.drawSolidRect(cx - 6, cy - 4, cx + 6, cy + 5, 0xFFFFF5F8);
            RenderUtil.drawSolidRect(cx - 6, cy - 10, cx - 2, cy - 4, 0xFFF472B6);
            RenderUtil.drawSolidRect(cx + 2, cy - 10, cx + 6, cy - 4, 0xFFF472B6);
            RenderUtil.drawSolidRect(cx - 12, cy - 2, cx - 6, cy + 4, 0xFFF472B6);
        } else if ("Ti\u1ec3u Thi\u00ean Th\u1ea7n".equals(style)) {
            RenderUtil.drawSolidRect(cx - 5, cy - 9, cx + 5, cy - 7, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 12, cy - 4, cx - 4, cy + 2, 0xFFFFFFFF);
            RenderUtil.drawSolidRect(cx + 4, cy - 4, cx + 12, cy + 2, 0xFFFFFFFF);
            RenderUtil.drawSolidRect(cx - 4, cy - 4, cx + 4, cy + 4, 0xFFFFF7AE);
        } else if ("H\u1ed3n Ma".equals(style)) {
            RenderUtil.drawSolidRect(cx - 6, cy - 7, cx + 6, cy + 6, 0xFFF8FAFC);
            RenderUtil.drawSolidRect(cx - 4, cy - 3, cx - 1, cy, 0xFFEF4444);
            RenderUtil.drawSolidRect(cx + 1, cy - 3, cx + 4, cy, 0xFFEF4444);
        } else if ("Drone Cyber".equals(style)) {
            RenderUtil.drawSolidRect(cx - 12, cy - 6, cx + 12, cy - 4, 0xFF38BDF8);
            RenderUtil.drawSolidRect(cx - 6, cy - 3, cx + 6, cy + 4, 0xFF1E293B);
            RenderUtil.drawSolidRect(cx - 3, cy - 1, cx + 3, cy + 2, 0xFF38BDF8);
        } else { // Khối Companion
            RenderUtil.drawSolidRect(cx - 6, cy - 7, cx + 6, cy + 7, 0xFFF8FAFC);
            RenderUtil.drawSolidRect(cx - 4, cy - 5, cx + 4, cy, 0xFF38BDF8);
        }
    }

    private static void drawAuraThumbnail(String style, int x, int y, int w, int h) {
        int cx = x + w / 2;
        int cy = y + h / 2;

        if ("Long V\u01b0\u01a1ng Ph\u00e1p Tr\u1eadn".equals(style)) {
            // Golden Eastern Magic Array + Swirling Cyan Tidal Waves + White Clouds
            RenderUtil.drawRoundedOutline(cx - 13, cy - 7, 26, 14, 6.0f, 1.5f, 0xFFF4B41A);
            RenderUtil.drawRoundedOutline(cx - 9, cy - 4, 18, 8, 4.0f, 1.5f, 0xFF19A7CE);
            RenderUtil.drawSolidRect(cx - 3, cy - 2, cx + 3, cy + 2, 0xFF76F7FF);
            RenderUtil.drawSolidRect(cx - 15, cy - 2, cx - 10, cy + 2, 0xFFE8F9FD);
            RenderUtil.drawSolidRect(cx + 10, cy - 2, cx + 15, cy + 2, 0xFFE8F9FD);
        } else if ("Long Kh\u00ed".equals(style)) {
            RenderUtil.drawRoundedOutline(cx - 12, cy - 8, 24, 7, 3.0f, 1.5f, 0xFFEF4444);
            RenderUtil.drawRoundedOutline(cx - 12, cy + 1, 24, 7, 3.0f, 1.5f, 0xFFFACC15);
        } else if ("Hoa Anh \u0110\u00e0o".equals(style)) {
            RenderUtil.drawSolidRect(cx - 10, cy - 6, cx - 6, cy - 3, 0xFFF472B6);
            RenderUtil.drawSolidRect(cx + 6, cy - 5, cx + 10, cy - 2, 0xFFF9A8D4);
            RenderUtil.drawSolidRect(cx - 8, cy + 3, cx - 4, cy + 6, 0xFFF9A8D4);
            RenderUtil.drawSolidRect(cx + 5, cy + 2, cx + 8, cy + 6, 0xFF38BDF8);
        } else if ("\u0110\u1ea7u L\u00e2u".equals(style)) {
            for (int sx : new int[]{-8, 8}) {
                RenderUtil.drawSolidRect(cx + sx - 4, cy - 4, cx + sx + 4, cy + 4, 0xFF334155);
                RenderUtil.drawSolidRect(cx + sx - 2, cy - 1, cx + sx - 1, cy + 1, 0xFFEF4444);
                RenderUtil.drawSolidRect(cx + sx + 1, cy - 1, cx + sx + 2, cy + 1, 0xFFEF4444);
            }
        } else if ("S\u00f3ng N\u01b0\u1edbc".equals(style)) {
            RenderUtil.drawRoundedOutline(cx - 12, cy - 5, 24, 10, 5.0f, 1.5f, 0xFF38BDF8);
        } else {
            RenderUtil.drawRoundedOutline(cx - 12, cy - 6, 24, 12, 6.0f, 1.5f, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFFFFFFF);
        }
    }

    private static void drawCapeThumbnail(String style, int x, int y, int w, int h) {
        int cx = x + w / 2;
        int cy = y + h / 2;

        if ("Long B\u00e0o H\u1ea3i Tri\u1ec1u".equals(style)) {
            // Deep Jade-Teal Split-Tail Imperial Dragon Tide Cloak with Gold Trim & Jade Clasp
            RenderUtil.drawSolidRect(cx - 8, cy - 11, cx + 8, cy + 4, 0xFF0B4F6C);
            RenderUtil.drawSolidRect(cx - 8, cy + 4, cx - 2, cy + 11, 0xFF0B4F6C);
            RenderUtil.drawSolidRect(cx + 2, cy + 4, cx + 8, cy + 11, 0xFF0B4F6C);
            RenderUtil.drawSolidRect(cx - 8, cy - 11, cx - 7, cy + 11, 0xFFF4B41A);
            RenderUtil.drawSolidRect(cx + 7, cy - 11, cx + 8, cy + 11, 0xFFF4B41A);
            RenderUtil.drawSolidRect(cx - 2, cy - 10, cx + 2, cy - 7, 0xFF76F7FF);
            RenderUtil.drawSolidRect(cx - 4, cy - 4, cx + 4, cy + 2, 0xFFF4B41A);
        } else if ("Long B\u00e0o".equals(style)) {
            RenderUtil.drawSolidRect(cx - 8, cy - 11, cx + 8, cy + 11, 0xFF991B1B);
            RenderUtil.drawSolidRect(cx - 8, cy - 11, cx - 7, cy + 11, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx + 7, cy - 11, cx + 8, cy + 11, 0xFFFACC15);
            RenderUtil.drawSolidRect(cx - 3, cy - 4, cx + 3, cy + 4, 0xFFFACC15);
        } else if ("\u00c1o Cho\u00e0ng L\u1eeda".equals(style)) {
            RenderUtil.drawSolidRect(cx - 8, cy - 11, cx + 8, cy + 5, 0xFFDC2626);
            RenderUtil.drawSolidRect(cx - 8, cy + 5, cx + 8, cy + 11, 0xFFFACC15);
        } else {
            RenderUtil.drawSolidRect(cx - 8, cy - 11, cx + 8, cy + 11, 0xFF1E3A8A);
            RenderUtil.drawSolidRect(cx - 2, cy - 7, cx + 2, cy + 6, 0xFFFACC15);
        }
    }

    private static void drawHaloThumbnail(String style, int x, int y, int w, int h) {
        int cx = x + w / 2;
        int cy = y + h / 2;
        RenderUtil.drawRoundedOutline(cx - 11, cy - 4, 22, 8, 4.0f, 1.5f, 0xFFFACC15);
        if ("V\u00f2ng K\u00e9p".equals(style)) {
            RenderUtil.drawRoundedOutline(cx - 8, cy - 7, 16, 6, 3.0f, 1.2f, 0xFFFFF7AE);
        } else if ("V\u00f2ng Sao".equals(style)) {
            RenderUtil.drawSolidRect(cx - 13, cy - 1, cx - 10, cy + 1, 0xFFFFFFFF);
            RenderUtil.drawSolidRect(cx + 10, cy - 1, cx + 13, cy + 1, 0xFFFFFFFF);
        }
    }
}
