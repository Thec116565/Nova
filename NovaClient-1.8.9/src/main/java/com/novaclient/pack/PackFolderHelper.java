package com.novaclient.pack;

import com.google.gson.*;
import com.novaclient.core.ConfigManager;
import com.novaclient.mixin.AccessorResourcePackEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.ResourcePackListEntry;
import net.minecraft.client.resources.ResourcePackListEntryFound;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraftforge.fml.common.Loader;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Manages subfolder navigation inside .minecraft/resourcepacks and safe icon/memory cleanup.
 */
public final class PackFolderHelper {
    private static File currentFolder = null;
    private static volatile boolean reloading = false;

    private static Boolean hasExternalPackOrganizer = null;

    private PackFolderHelper() {}

    public static boolean shouldUseBuiltinFolderBrowser() {
        if (hasExternalPackOrganizer == null) {
            hasExternalPackOrganizer = Loader.isModLoaded("ResourcePackOrganizer");
        }
        return !hasExternalPackOrganizer;
    }

    public static File getRootFolder() {
        return Minecraft.getMinecraft().getResourcePackRepository().getDirResourcepacks();
    }

    public static File getCurrentFolder() {
        File root = getRootFolder();
        if (currentFolder == null || !currentFolder.exists() || !isSubPath(root, currentFolder)) {
            currentFolder = root;
        }
        return currentFolder;
    }

    public static void setCurrentFolder(File folder) {
        File root = getRootFolder();
        if (folder != null && folder.isDirectory() && isSubPath(root, folder)) {
            currentFolder = folder;
        } else {
            currentFolder = root;
        }
    }

    public static boolean isAtRoot() {
        try {
            return getCurrentFolder().getCanonicalFile().equals(getRootFolder().getCanonicalFile());
        } catch (IOException e) {
            return getCurrentFolder().equals(getRootFolder());
        }
    }

    public static String getRelativePathDisplay() {
        File root = getRootFolder();
        File cur = getCurrentFolder();
        try {
            String r = root.getCanonicalPath();
            String c = cur.getCanonicalPath();
            if (c.equals(r)) return "resourcepacks/";
            if (c.startsWith(r)) {
                String rel = c.substring(r.length()).replace('\\', '/');
                if (rel.startsWith("/")) rel = rel.substring(1);
                return "resourcepacks/" + rel + "/";
            }
        } catch (IOException ignored) {}
        return "resourcepacks/" + cur.getName() + "/";
    }

    private static boolean isSubPath(File root, File target) {
        try {
            String r = root.getCanonicalPath();
            String t = target.getCanonicalPath();
            return t.equals(r) || t.startsWith(r + File.separator);
        } catch (IOException e) {
            return false;
        }
    }

    public static List<File> collectAllPackFilesRecursive(File root, FileFilter packFilter) {
        List<File> result = new ArrayList<>();
        scanPacksRecursive(root, packFilter, result, 0);
        return result;
    }

    private static void scanPacksRecursive(File dir, FileFilter packFilter, List<File> out, int depth) {
        if (dir == null || !dir.isDirectory() || depth > 4) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        Arrays.sort(children, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (File child : children) {
            String name = child.getName();
            if (name.startsWith(".") || "__MACOSX".equals(name)) continue;
            if (packFilter.accept(child)) {
                out.add(child);
            } else if (child.isDirectory()) {
                scanPacksRecursive(child, packFilter, out, depth + 1);
            }
        }
    }

    public static List<File> listSubfoldersIn(File dir) {
        List<File> folders = new ArrayList<>();
        if (dir == null || !dir.isDirectory()) return folders;
        File[] children = dir.listFiles();
        if (children == null) return folders;
        for (File f : children) {
            if (!f.isDirectory()) continue;
            String name = f.getName();
            if (name.startsWith(".") || "__MACOSX".equals(name)) continue;
            if (!new File(f, "pack.mcmeta").isFile()) {
                folders.add(f);
            }
        }
        Collections.sort(folders, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return folders;
    }

    public static int countPacksInside(File folder) {
        int count = 0;
        File[] children = folder.listFiles();
        if (children == null) return 0;
        for (File f : children) {
            if (f.getName().startsWith(".") || "__MACOSX".equals(f.getName())) continue;
            if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
                count++;
            } else if (f.isDirectory()) {
                if (new File(f, "pack.mcmeta").isFile()) {
                    count++;
                } else {
                    count += countPacksInside(f);
                }
            }
        }
        return count;
    }

    public static boolean isEntryInFolder(ResourcePackListEntry entry, File folder) {
        if (!(entry instanceof ResourcePackListEntryFound)) return false;
        ResourcePackRepository.Entry repoEntry = ((ResourcePackListEntryFound) entry).func_148318_i();
        if (repoEntry == null) return false;
        File file = ((AccessorResourcePackEntry) (Object) repoEntry).getResourcePackFile();
        if (file == null || file.getParentFile() == null) return false;
        try {
            return file.getParentFile().getCanonicalFile().equals(folder.getCanonicalFile());
        } catch (IOException e) {
            return file.getParentFile().equals(folder);
        }
    }

    public static void releasePackIconTexture(Minecraft mc, ResourcePackRepository.Entry repo) {
        if (mc == null || mc.getTextureManager() == null || repo == null) return;
        AccessorResourcePackEntry accessor = (AccessorResourcePackEntry) (Object) repo;
        net.minecraft.util.ResourceLocation loc = accessor.getLocationTexturePackIcon();
        if (loc != null && accessor.getTexturePackIcon() != null) {
            mc.getTextureManager().deleteTexture(loc);
            accessor.setLocationTexturePackIcon(null);
        }
    }

    public static BufferedImage downscaleIconIfLarge(BufferedImage img) {
        if (img == null) return null;
        if (img.getWidth() <= 64 && img.getHeight() <= 64) return img;
        BufferedImage scaled = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, 0, 0, 64, 64, null);
        g.dispose();
        img.flush();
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

    public static void cleanupMemoryAfterReload() {
        com.novaclient.modules.fps.MemoryFixModule.schedulePostReloadCleanup();
    }

    public static boolean hasCustomSoundsJson(net.minecraft.client.resources.IResourceManager resourceManager) {
        if (resourceManager == null) return false;
        try {
            List<?> all = resourceManager.getAllResources(new net.minecraft.util.ResourceLocation("minecraft", "sounds.json"));
            return all != null && all.size() > 1;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static java.lang.reflect.Field sndSystemField = null;
    private static java.lang.reflect.Field soundLibraryField = null;
    private static java.lang.reflect.Field bufferMapField = null;
    private static java.lang.reflect.Field alBufferMapField = null;
    private static boolean soundFieldsResolved = false;

    @SuppressWarnings("unchecked")
    public static void flushCachedSoundBuffers(net.minecraft.client.audio.SoundManager sndManager) {
        if (sndManager == null) return;
        try {
            if (!soundFieldsResolved) {
                soundFieldsResolved = true;
                for (String name : new String[]{"field_148620_e", "sndSystem"}) {
                    try {
                        java.lang.reflect.Field f = net.minecraft.client.audio.SoundManager.class.getDeclaredField(name);
                        f.setAccessible(true);
                        sndSystemField = f;
                        break;
                    } catch (NoSuchFieldException ignored) {}
                }
                try {
                    soundLibraryField = paulscode.sound.SoundSystem.class.getDeclaredField("soundLibrary");
                    soundLibraryField.setAccessible(true);
                    bufferMapField = paulscode.sound.Library.class.getDeclaredField("bufferMap");
                    bufferMapField.setAccessible(true);
                } catch (Throwable ignored) {}
            }
            if (sndSystemField == null || soundLibraryField == null || bufferMapField == null) return;
            Object rawSys = sndSystemField.get(sndManager);
            if (!(rawSys instanceof paulscode.sound.SoundSystem)) return;
            paulscode.sound.SoundSystem sndSystem = (paulscode.sound.SoundSystem) rawSys;
            sndSystem.removeTemporarySources();

            synchronized (paulscode.sound.SoundSystemConfig.THREAD_SYNC) {
                Object lib = soundLibraryField.get(sndSystem);
                if (lib == null) return;
                if (alBufferMapField == null) {
                    try {
                        alBufferMapField = lib.getClass().getDeclaredField("ALBufferMap");
                        alBufferMapField.setAccessible(true);
                    } catch (Throwable ignored) {}
                }
                Object rawMap = bufferMapField.get(lib);
                if (!(rawMap instanceof Map)) return;
                Map<String, ?> bufferMap = (Map<String, ?>) rawMap;
                if (bufferMap.isEmpty()) return;

                List<String> keys = new ArrayList<String>(bufferMap.keySet());
                Map<String, ?> alMap = null;
                if (alBufferMapField != null) {
                    Object rawAl = alBufferMapField.get(lib);
                    if (rawAl instanceof Map) {
                        alMap = (Map<String, ?>) rawAl;
                    }
                }
                boolean alReady = org.lwjgl.openal.AL.isCreated();
                for (String key : keys) {
                    if (key == null) continue;
                    if (alMap != null && alReady) {
                        Object bufObj = alMap.remove(key);
                        if (bufObj instanceof java.nio.IntBuffer) {
                            try {
                                org.lwjgl.openal.AL10.alDeleteBuffers((java.nio.IntBuffer) bufObj);
                                org.lwjgl.openal.AL10.alGetError();
                            } catch (Throwable ignored) {}
                        }
                    }
                    sndSystem.unloadSound(key);
                }
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Pre-decodes and uploads the 8 Unicode font pages commonly used in Vietnamese PvP / BedWars chat
     * (pages 00, 01, 1E, 20, 25, 26, 27, FF) right at the end of pack reload so lazy Zip + Indexed PNG
     * decoding never stalls the Render Thread mid-fight.
     */
    public static void prewarmCommonFontGlyphs() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.fontRendererObj == null) return;
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.colorMask(false, false, false, false);
            net.minecraft.client.renderer.GlStateManager.depthMask(false);
            try {
                mc.fontRendererObj.drawString("\u00fd\u0103\u0250\u03b1\u1ea5\u2022\u25b6\u265b\u272b\uff01", -10000, -10000, 0xFFFFFF);
            } finally {
                net.minecraft.client.renderer.GlStateManager.depthMask(true);
                net.minecraft.client.renderer.GlStateManager.colorMask(true, true, true, true);
                net.minecraft.client.renderer.GlStateManager.popMatrix();
            }
        } catch (Throwable ignored) {}
    }

    private static java.lang.reflect.Field baseRepoEntriesField = null;
    private static java.lang.reflect.Field baseRepoEntriesAllField = null;
    private static boolean repoFieldsResolved = false;

    @SuppressWarnings("unchecked")
    public static void syncRepositoryFieldsForOptiFine() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) return;
            ResourcePackRepository repo = mc.getResourcePackRepository();
            if (repo == null) return;

            if (!repoFieldsResolved) {
                repoFieldsResolved = true;
                baseRepoEntriesField = findRepoField("field_110617_g", "repositoryEntries", "k");
                baseRepoEntriesAllField = findRepoField("field_110619_e", "repositoryEntriesAll", "j");
            }

            if (baseRepoEntriesField != null) {
                List<ResourcePackRepository.Entry> active = repo.getRepositoryEntries();
                if (active != null) {
                    Object raw = baseRepoEntriesField.get(repo);
                    if (raw instanceof List && raw != active) {
                        List<ResourcePackRepository.Entry> baseList = (List<ResourcePackRepository.Entry>) raw;
                        baseList.clear();
                        baseList.addAll(active);
                    } else if (raw == null) {
                        baseRepoEntriesField.set(repo, new ArrayList<ResourcePackRepository.Entry>(active));
                    }
                }
            }

            if (baseRepoEntriesAllField != null) {
                List<ResourcePackRepository.Entry> all = repo.getRepositoryEntriesAll();
                if (all != null) {
                    Object rawAll = baseRepoEntriesAllField.get(repo);
                    if (rawAll instanceof List && rawAll != all) {
                        List<ResourcePackRepository.Entry> baseAllList = (List<ResourcePackRepository.Entry>) rawAll;
                        baseAllList.clear();
                        baseAllList.addAll(all);
                    } else if (rawAll == null) {
                        baseRepoEntriesAllField.set(repo, new ArrayList<ResourcePackRepository.Entry>(all));
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static java.lang.reflect.Field findRepoField(String... names) {
        for (String name : names) {
            try {
                java.lang.reflect.Field f = ResourcePackRepository.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }

    public static void recordExplicitPackClear() {
        writeActivePacksSnapshot(Collections.<String>emptyList(), true);
    }

    public static void recordActivePacksIfNonEmpty(List<String> selectedNames) {
        if (selectedNames == null || selectedNames.isEmpty()) return;
        writeActivePacksSnapshot(selectedNames, false);
    }

    private static void writeActivePacksSnapshot(List<String> selectedNames, boolean explicitEmpty) {
        try {
            File file = new File(ConfigManager.CONFIG_DIR, "active_packs.json");
            JsonObject root = new JsonObject();
            if (file.isFile()) {
                try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                    JsonElement el = new JsonParser().parse(r);
                    if (el != null && el.isJsonObject()) {
                        root = el.getAsJsonObject();
                    }
                } catch (Exception ignored) {}
            }
            JsonObject byVer = (root.has("by_version") && root.get("by_version").isJsonObject())
                ? root.getAsJsonObject("by_version")
                : new JsonObject();

            JsonObject rec = new JsonObject();
            JsonArray arr = new JsonArray();
            if (selectedNames != null) {
                for (String n : selectedNames) {
                    if (n != null && !n.trim().isEmpty()) {
                        arr.add(new JsonPrimitive(n));
                    }
                }
            }
            rec.add("packs", arr);
            rec.addProperty("explicit_empty", explicitEmpty && arr.size() == 0);
            rec.addProperty("updated_at", System.currentTimeMillis() / 1000L);

            byVer.add("1.8.9", rec);
            byVer.add("default", rec);
            root.add("by_version", byVer);

            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                ConfigManager.GSON.toJson(root, w);
            }
        } catch (Throwable ignored) {}
    }
}
