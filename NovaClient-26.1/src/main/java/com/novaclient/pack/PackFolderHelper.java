package com.novaclient.pack;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Manages subfolder browsing inside resourcepacks/ and anti-OOM icon/reload cleanup.
 */
public final class PackFolderHelper {
    private static final Map<String, Path> PACK_PATHS = new ConcurrentHashMap<>();
    private static Path rootFolder;
    private static Path currentFolder;
    private static volatile boolean reloading = false;

    private PackFolderHelper() {}

    public static Path getRootFolder() {
        if (rootFolder == null) {
            rootFolder = Minecraft.getInstance().getResourcePackDirectory().toAbsolutePath().normalize();
        }
        return rootFolder;
    }

    public static Path getCurrentFolder() {
        Path root = getRootFolder();
        if (currentFolder == null || !Files.isDirectory(currentFolder) || !currentFolder.normalize().startsWith(root)) {
            currentFolder = root;
        }
        return currentFolder;
    }

    public static void setCurrentFolder(Path folder) {
        Path root = getRootFolder();
        if (folder != null && Files.isDirectory(folder) && folder.toAbsolutePath().normalize().startsWith(root)) {
            currentFolder = folder.toAbsolutePath().normalize();
        } else {
            currentFolder = root;
        }
    }

    public static boolean isAtRoot() {
        return getCurrentFolder().equals(getRootFolder());
    }

    public static String getRelativeDisplay() {
        Path root = getRootFolder();
        Path cur = getCurrentFolder();
        if (cur.equals(root)) return "resourcepacks/";
        return "resourcepacks/" + root.relativize(cur).toString().replace('\\', '/') + "/";
    }

    public static void registerPackPath(Path packPath) {
        if (packPath == null) return;
        Path norm = packPath.toAbsolutePath().normalize();
        String fileName = norm.getFileName().toString();
        PACK_PATHS.put("file/" + fileName, norm);
        PACK_PATHS.put(fileName, norm);
    }

    public static boolean isPackInFolder(String packId, Path folder) {
        if (packId == null || folder == null) return false;
        Path p = PACK_PATHS.get(packId);
        if (p == null && packId.startsWith("file/")) {
            p = PACK_PATHS.get(packId.substring(5));
        }
        if (p == null) {
            return folder.equals(getRootFolder());
        }
        Path parent = p.getParent();
        return parent != null && parent.toAbsolutePath().normalize().equals(folder.toAbsolutePath().normalize());
    }

    public static List<Path> listSubfoldersIn(Path dir) {
        List<Path> out = new ArrayList<>();
        if (dir == null || !Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path p : stream) {
                if (!Files.isDirectory(p)) continue;
                String name = p.getFileName().toString();
                if (name.startsWith(".") || "__MACOSX".equals(name)) continue;
                if (!Files.isRegularFile(p.resolve("pack.mcmeta"))) {
                    out.add(p.toAbsolutePath().normalize());
                }
            }
        } catch (IOException ignored) {}
        out.sort(Comparator.comparing(a -> a.getFileName().toString().toLowerCase(Locale.ROOT)));
        return out;
    }

    public static int countPacksInside(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) return 0;
        int count = 0;
        try (Stream<Path> walk = Files.walk(dir, 4)) {
            for (Path p : (Iterable<Path>) walk::iterator) {
                if (p.equals(dir)) continue;
                String name = p.getFileName().toString();
                if (name.startsWith(".") || "__MACOSX".equals(name)) continue;
                if (Files.isRegularFile(p) && name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    count++;
                } else if (Files.isDirectory(p) && Files.isRegularFile(p.resolve("pack.mcmeta"))) {
                    count++;
                }
            }
        } catch (IOException ignored) {}
        return count;
    }

    public static NativeImage downscaleIconIfLarge(NativeImage source) {
        if (source == null) return null;
        int w = source.getWidth();
        int h = source.getHeight();
        if (w <= 64 && h <= 64) return source;
        NativeImage scaled = new NativeImage(64, 64, false);
        source.resizeSubRectTo(0, 0, w, h, scaled);
        source.close();
        return scaled;
    }

    public static boolean tryBeginReload() {
        if (reloading) return false;
        reloading = true;
        return true;
    }

    public static void endReload() {
        reloading = false;
    }

    private static volatile long lastReloadGcMs = 0L;

    public static void cleanupMemoryAfterReload() {
        long now = System.currentTimeMillis();
        if (now - lastReloadGcMs < 4000L) return;
        lastReloadGcMs = now;
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(900L);
                System.gc();
            } catch (Throwable ignored) {}
        }, "Nova-PackGC");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }
}
