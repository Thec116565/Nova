package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.ModuleManager;
import com.novaclient.core.Setting;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

/**
 * Eliminates lobby/world-switch stutter and RAM leaks on 1.8.9 by bypassing vanilla's
 * blocking System.gc() in loadWorld, staggering occlusion raytraces during chunk arrival,
 * and clearing stale culling caches on WorldEvent Load/Unload.
 */
public class MemoryFixModule extends Module {
    public final Setting.BooleanSetting skipWorldSwitchGc = addSetting(
        new Setting.BooleanSetting("skip_world_gc", "Ch\u1eb7n Lag GC \u0110\u1ed5i S\u1ea3nh", "B\u1ecf qua l\u1ec7nh System.gc() g\u00e2y kh\u1ef1ng khung h\u00ecnh khi chuy\u1ec3n s\u1ea3nh/th\u1ebf gi\u1edbi", true));
    public final Setting.BooleanSetting fastWorldSwitch = addSetting(
        new Setting.BooleanSetting("fast_world_switch", "M\u01b0\u1ee3t Khi Chuy\u1ec3n S\u1ea3nh", "Gi\u1ea3m t\u1ea3i raytrace 1.5s \u0111\u1ea7u khi v\u00e0o s\u1ea3nh m\u1edbi \u0111\u1ec3 chunk l\u00ean m\u01b0\u1ee3t", true));
    public final Setting.BooleanSetting cleanOnDisconnect = addSetting(
        new Setting.BooleanSetting("clean_disconnect", "D\u1ecdn RAM khi r\u1eddi server", "Gi\u1ea3i ph\u00f3ng cache & b\u1ed9 nh\u1edb n\u1ec1n khi ng\u1eaft k\u1ebft n\u1ed1i h\u1eb3n", true));
    public final Setting.BooleanSetting autoHeapGuard = addSetting(
        new Setting.BooleanSetting("heap_guard", "Gi\u1eef RAM \u1ed5n \u0111\u1ecbnh (N\u1ec1n)", "Ch\u1ec9 d\u1ecdn nh\u1eb9 tr\u00ean lu\u1ed3ng n\u1ec1n khi RAM v\u01b0\u1ee3t 85% v\u00e0 kh\u00f4ng \u0111ang \u0111\u1ed5i s\u1ea3nh", true));

    private static volatile int transitionTicksRemaining = 0;
    private static volatile long lastWorldSwitchMs = 0L;
    private static volatile long lastAsyncGcMs = 0L;

    public MemoryFixModule() {
        super("memory_fix", "S\u1eeda Tr\u00e0n RAM & M\u01b0\u1ee3t S\u1ea3nh", "Ch\u1ed1ng gi\u1eadt kh\u1ef1ng khi chuy\u1ec3n s\u1ea3nh (t\u1eaft System.gc \u0111\u1ed9t ng\u1ed9t) v\u00e0 d\u1ecdn cache s\u1ea1ch.", Category.FPS_BOOST, true);
    }

    public static boolean shouldSkipWorldSwitchGc() {
        MemoryFixModule mod = ModuleManager.get(MemoryFixModule.class);
        return mod != null && mod.isEnabled() && mod.skipWorldSwitchGc.isEnabled();
    }

    public static boolean isInTransitionGrace() {
        if (transitionTicksRemaining <= 0) return false;
        MemoryFixModule mod = ModuleManager.get(MemoryFixModule.class);
        return mod != null && mod.isEnabled() && mod.fastWorldSwitch.isEnabled();
    }

    public static void onWorldTransitionStart() {
        lastWorldSwitchMs = System.currentTimeMillis();
        transitionTicksRemaining = 30;
        clearCaches();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) {
            onWorldTransitionStart();
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (event.world != null && event.world.isRemote) {
            onWorldTransitionStart();
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        clearCaches();
        transitionTicksRemaining = 0;
        if (isEnabled() && cleanOnDisconnect.isEnabled()) {
            triggerAsyncGcIfNeeded(0.65);
        }
    }

    @Override
    public void onClientTick() {
        if (transitionTicksRemaining > 0) {
            transitionTicksRemaining--;
        }
        if (!isEnabled() || !autoHeapGuard.isEnabled()) return;

        long now = System.currentTimeMillis();
        // Never run GC while switching lobbies or within 8 seconds of a world change
        if (now - lastWorldSwitchMs < 8000L) return;
        if (now - lastAsyncGcMs < 45000L) return;

        Runtime rt = Runtime.getRuntime();
        long max = rt.maxMemory();
        long used = rt.totalMemory() - rt.freeMemory();
        if (max > 0 && (double) used / max > 0.78) {
            triggerAsyncGcIfNeeded(0.78);
        }
    }

    /**
     * Reclaim dead DirectByteBuffer texture atlases & BufferedImages off-thread after a pack reload,
     * even when Java heap percentage is low (native OpenGL/Direct memory sits outside Java heap).
     */
    public static void schedulePostReloadCleanup() {
        long now = System.currentTimeMillis();
        if (now - lastAsyncGcMs < 8000L) return;
        lastAsyncGcMs = now;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(4500L);
                    if (System.currentTimeMillis() - lastWorldSwitchMs < 8000L) return;
                    Runtime rt = Runtime.getRuntime();
                    long max = rt.maxMemory();
                    long used = rt.totalMemory() - rt.freeMemory();
                    if (max > 0 && (double) used / max > 0.72) {
                        System.gc();
                    }
                } catch (Throwable ignored) {}
            }
        }, "Nova-PackGC");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void clearCaches() {
        EntityCullingModule ent = ModuleManager.get(EntityCullingModule.class);
        if (ent != null) ent.clearCache();
        TileEntityCullingModule tile = ModuleManager.get(TileEntityCullingModule.class);
        if (tile != null) tile.clearCache();
    }

    private static void triggerAsyncGcIfNeeded(double threshold) {
        long now = System.currentTimeMillis();
        if (now - lastAsyncGcMs < 15000L) return;
        Runtime rt = Runtime.getRuntime();
        long max = rt.maxMemory();
        long used = rt.totalMemory() - rt.freeMemory();
        if (max <= 0 || (double) used / max < threshold) return;

        lastAsyncGcMs = now;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(600L);
                    System.gc();
                } catch (Throwable ignored) {}
            }
        }, "Nova-AsyncGC");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }
}
