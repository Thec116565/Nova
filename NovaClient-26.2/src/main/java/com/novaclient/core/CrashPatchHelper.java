package com.novaclient.core;

import com.novaclient.gui.CrashRecoveryScreen;
import com.novaclient.modules.fps.CrashPatchModule;
import net.minecraft.CrashReport;
import net.minecraft.ReportedException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class CrashPatchHelper {
    private static long lastCrashTimeMs = 0L;
    private static int rapidCrashCount = 0;
    private static boolean recovering = false;

    private CrashPatchHelper() {}

    public static boolean tryRecoverFromCrash(Minecraft mc, Throwable throwable) {
        if (mc == null || recovering) return false;
        CrashPatchModule mod = ModuleManager.get(CrashPatchModule.class);
        if (mod != null && !mod.isEnabled()) return false;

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
            Throwable cause = (throwable instanceof ReportedException re) ? re.getCause() : throwable;
            if (cause == null) cause = throwable;
            CrashReport report = (throwable instanceof ReportedException re)
                ? re.getReport()
                : CrashReport.forThrowable(throwable, "NovaClient CrashPatch intercepted runtime exception");

            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("---- NovaClient CrashPatch Diagnostic Report ----");
            pw.println("Title: " + report.getTitle());
            pw.println("Suspect: " + identifySuspect(cause));
            pw.println();
            cause.printStackTrace(pw);
            pw.flush();
            String fullReport = sw.toString();

            Path crashDir = mc.gameDirectory.toPath().resolve("crash-reports");
            Files.createDirectories(crashDir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss"));
            Path savedPath = crashDir.resolve("crash-" + stamp + "-novapatch.txt");
            try {
                Files.writeString(savedPath, fullReport, StandardCharsets.UTF_8);
            } catch (Throwable ignored) {}

            try {
                if (mc.getConnection() != null && mc.getConnection().getConnection() != null) {
                    mc.getConnection().getConnection().disconnect(Component.literal("CrashPatch isolated runtime crash"));
                }
            } catch (Throwable ignored) {}

            CrashRecoveryScreen screen = new CrashRecoveryScreen(
                identifySuspect(cause),
                cause.getClass().getSimpleName() + ": " + String.valueOf(cause.getMessage()),
                fullReport,
                savedPath
            );

            try {
                if (mc.level != null) {
                    boolean cleared = false;
                    for (Method m : Minecraft.class.getMethods()) {
                        if (("clearClientLevel".equals(m.getName()) || "disconnect".equals(m.getName()))
                                && m.getParameterCount() == 1
                                && m.getParameterTypes()[0] == Screen.class) {
                            m.invoke(mc, screen);
                            cleared = true;
                            break;
                        }
                    }
                    if (!cleared) {
                        mc.level = null;
                        mc.player = null;
                    }
                }
            } catch (Throwable ignored) {
                mc.level = null;
                mc.player = null;
            }

            if (mc.gui != null) {
                mc.gui.setScreen(screen);
            }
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
            String low = cls.toLowerCase(Locale.ROOT);
            if (low.contains("sodium") || low.contains("iris")) return "Sodium / Iris (" + simpleName(cls) + ")";
            if (low.contains("novaclient")) return "NovaClient (" + simpleName(cls) + ")";
            if (!cls.startsWith("net.minecraft.") && !cls.startsWith("com.mojang.") && !cls.startsWith("java.") && !cls.startsWith("jdk.")) {
                return "Mod / Library (" + simpleName(cls) + ")";
            }
        }
        StackTraceElement[] top = cur.getStackTrace();
        return top.length > 0 ? "Minecraft (" + simpleName(top[0].getClassName()) + ")" : cur.getClass().getSimpleName();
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
        out = out.replaceAll("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b", "<REDACTED_UUID>");
        return out;
    }
}
