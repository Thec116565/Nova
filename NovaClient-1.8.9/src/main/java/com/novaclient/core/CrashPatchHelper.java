package com.novaclient.core;

import com.novaclient.gui.GuiCrashRecovery;
import com.novaclient.modules.fps.CrashPatchModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.crash.CrashReport;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ReportedException;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Intercepts uncaught Throwable inside Minecraft.runGameLoop(), writes a crash report,
 * resets OpenGL/network state, and transitions to GuiCrashRecovery without closing the game.
 */
public final class CrashPatchHelper {
    private static long lastCrashTimeMs = 0L;
    private static int rapidCrashCount = 0;
    private static boolean recovering = false;

    private CrashPatchHelper() {}

    public static boolean tryRecoverFromCrash(Minecraft mc, Throwable throwable) {
        if (mc == null || recovering) {
            return false;
        }
        CrashPatchModule mod = ModuleManager.get(CrashPatchModule.class);
        if (mod != null && !mod.isEnabled()) {
            return false;
        }

        long now = System.currentTimeMillis();
        if (now - lastCrashTimeMs < 5000L) {
            rapidCrashCount++;
        } else {
            rapidCrashCount = 1;
        }
        lastCrashTimeMs = now;
        if (rapidCrashCount > 3) {
            return false;
        }

        recovering = true;
        try {
            CrashReport report = (throwable instanceof ReportedException)
                ? ((ReportedException) throwable).getCrashReport()
                : CrashReport.makeCrashReport(throwable, "NovaClient CrashPatch intercepted runtime exception");

            File crashDir = new File(mc.mcDataDir, "crash-reports");
            if (!crashDir.exists()) {
                crashDir.mkdirs();
            }
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date());
            File savedFile = new File(crashDir, "crash-" + stamp + "-novapatch.txt");
            try {
                report.saveToFile(savedFile);
            } catch (Throwable ignored) {}

            // Reset OpenGL stacks & shaders safely
            try {
                if (mc.entityRenderer != null) {
                    mc.entityRenderer.stopUseShader();
                }
            } catch (Throwable ignored) {}

            try {
                // Pop any unclosed MODELVIEW matrix pushes down to base stack depth
                int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
                while (depth > 1) {
                    GL11.glPopMatrix();
                    int next = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
                    if (next >= depth) break;
                    depth = next;
                }
                GlStateManager.bindTexture(0);
                GlStateManager.enableTexture2D();
                GlStateManager.disableBlend();
                GlStateManager.enableAlpha();
                GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
            } catch (Throwable ignored) {}

            // Cleanly disconnect broken world / network channel
            try {
                if (mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager() != null) {
                    mc.getNetHandler().getNetworkManager().closeChannel(
                        new ChatComponentText("CrashPatch isolated runtime crash")
                    );
                }
            } catch (Throwable ignored) {}

            try {
                if (mc.theWorld != null) {
                    mc.loadWorld(null);
                }
            } catch (Throwable ignored) {}

            try {
                Mouse.setGrabbed(false);
            } catch (Throwable ignored) {}

            mc.displayGuiScreen(new GuiCrashRecovery(report, savedFile));
            return true;
        } catch (Throwable recoveryErr) {
            return false;
        } finally {
            recovering = false;
        }
    }

    public static String identifySuspect(Throwable root) {
        if (root == null) return "Kh\u00f4ng x\u00e1c \u0111\u1ecbnh";
        Throwable cur = root;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        for (StackTraceElement el : cur.getStackTrace()) {
            String cls = el.getClassName();
            if (cls == null) continue;
            String low = cls.toLowerCase();
            if (low.contains("optifine") || low.contains("shadersmod") || low.contains("customsky")) {
                return "OptiFine / Custom Sky / Shader (" + simpleName(cls) + ")";
            }
            if (low.contains("arsenic")) {
                return "Injected Agent / Arsenic (" + simpleName(cls) + ")";
            }
            if (low.contains("novaclient")) {
                return "NovaClient (" + simpleName(cls) + ")";
            }
            if (!cls.startsWith("net.minecraft.") && !cls.startsWith("java.") && !cls.startsWith("sun.") && !cls.startsWith("org.lwjgl.")) {
                return "Mod / Library (" + simpleName(cls) + ")";
            }
        }
        StackTraceElement[] top = cur.getStackTrace();
        if (top.length > 0) {
            return "Minecraft (" + simpleName(top[0].getClassName()) + "." + top[0].getMethodName() + ")";
        }
        return cur.getClass().getSimpleName();
    }

    private static String simpleName(String cls) {
        int idx = cls.lastIndexOf('.');
        return idx >= 0 ? cls.substring(idx + 1) : cls;
    }

    public static String redactReport(String text) {
        if (text == null) return "";
        String out = text;
        out = out.replaceAll("(?i)([A-Za-z]:[\\\\/]+Users[\\\\/]+)([^\\\\/\\r\\n\"']+)", "$1<REDACTED_USER>");
        out = out.replaceAll("(/(?:Users|home)/)([^/\\r\\n\"']+)", "$1<REDACTED_USER>");
        out = out.replaceAll("(?i)(--accessToken\\s+)(\\S+)", "$1<REDACTED_TOKEN>");
        out = out.replaceAll("(?i)(Session ID is\\s+)([^\\r\\n]+)", "$1<REDACTED_SESSION>");
        out = out.replaceAll("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b", "<REDACTED_UUID>");
        return out;
    }
}
