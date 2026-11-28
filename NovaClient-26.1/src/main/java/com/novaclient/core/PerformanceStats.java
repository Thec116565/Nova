package com.novaclient.core;

public final class PerformanceStats {
    private static int culledEntitiesThisFrame;
    private static int culledEntitiesLastFrame;
    private static int culledBlockEntitiesThisFrame;
    private static int culledBlockEntitiesLastFrame;
    private static int blockedParticlesThisSecond;
    private static int blockedParticlesCounter;
    private static long lastSecondMs = System.currentTimeMillis();
    private static int minFps = 9999;
    private static long lastMinFpsResetMs = System.currentTimeMillis();

    private PerformanceStats() {}

    public static void beginFrame() {
        culledEntitiesLastFrame = culledEntitiesThisFrame;
        culledEntitiesThisFrame = 0;
        culledBlockEntitiesLastFrame = culledBlockEntitiesThisFrame;
        culledBlockEntitiesThisFrame = 0;

        long now = System.currentTimeMillis();
        if (now - lastSecondMs >= 1000L) {
            blockedParticlesThisSecond = blockedParticlesCounter;
            blockedParticlesCounter = 0;
            lastSecondMs = now;
        }
        if (now - lastMinFpsResetMs >= 10000L) {
            minFps = 9999;
            lastMinFpsResetMs = now;
        }
    }

    public static void recordFps(int fps) {
        if (fps > 0 && fps < minFps) minFps = fps;
    }

    public static void incCulledEntity() { culledEntitiesThisFrame++; }
    public static void incCulledBlockEntity() { culledBlockEntitiesThisFrame++; }
    public static void incBlockedParticle() { blockedParticlesCounter++; }

    public static int getCulledEntities() { return culledEntitiesLastFrame; }
    public static int getCulledBlockEntities() { return culledBlockEntitiesLastFrame; }
    public static int getBlockedParticlesPerSec() { return blockedParticlesThisSecond; }
    public static int getMinFps(int fallback) { return minFps == 9999 ? fallback : minFps; }
}
