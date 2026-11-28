package com.novaclient.core;

/**
 * Lightweight per-frame & rolling telemetry counters for FPS Boost modules.
 */
public final class PerformanceStats {
    private static final int FRAME_WINDOW_SECONDS = 60;
    private static final long NANOS_PER_SECOND = 1000000000L;
    private static final long[] frameBucketSeconds = new long[FRAME_WINDOW_SECONDS];
    private static final long[] frameBucketCounts = new long[FRAME_WINDOW_SECONDS];
    private static final long[] frameBucketNanos = new long[FRAME_WINDOW_SECONDS];

    private static int culledEntitiesThisFrame;
    private static int culledEntitiesLastFrame;
    private static int culledTileEntitiesThisFrame;
    private static int culledTileEntitiesLastFrame;
    private static int blockedParticlesThisSecond;
    private static int blockedParticlesCounter;
    private static long lastSecondMs = System.currentTimeMillis();

    private static int minFps = 9999;
    private static long lastMinFpsResetMs = System.currentTimeMillis();
    private static long lastFrameSecond = Long.MIN_VALUE;
    private static long rollingFrameCount;
    private static long rollingFrameNanos;
    private static int averageFps;

    static {
        for (int i = 0; i < FRAME_WINDOW_SECONDS; i++) {
            frameBucketSeconds[i] = Long.MIN_VALUE;
        }
    }

    private PerformanceStats() {}

    public static void beginFrame() {
        culledEntitiesLastFrame = culledEntitiesThisFrame;
        culledEntitiesThisFrame = 0;
        culledTileEntitiesLastFrame = culledTileEntitiesThisFrame;
        culledTileEntitiesThisFrame = 0;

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

    public static void recordFrameTime(long frameTimeNanos) {
        if (frameTimeNanos <= 0L) return;

        long second = System.nanoTime() / NANOS_PER_SECOND;
        boolean newSecond = second != lastFrameSecond;
        if (newSecond) {
            for (int i = 0; i < FRAME_WINDOW_SECONDS; i++) {
                long bucketSecond = frameBucketSeconds[i];
                if (bucketSecond != Long.MIN_VALUE && second - bucketSecond >= FRAME_WINDOW_SECONDS) {
                    rollingFrameCount -= frameBucketCounts[i];
                    rollingFrameNanos -= frameBucketNanos[i];
                    frameBucketSeconds[i] = Long.MIN_VALUE;
                    frameBucketCounts[i] = 0L;
                    frameBucketNanos[i] = 0L;
                }
            }
            lastFrameSecond = second;
        }

        int bucket = (int) (second % FRAME_WINDOW_SECONDS);
        if (bucket < 0) bucket += FRAME_WINDOW_SECONDS;
        if (frameBucketSeconds[bucket] != second) {
            if (frameBucketSeconds[bucket] != Long.MIN_VALUE) {
                rollingFrameCount -= frameBucketCounts[bucket];
                rollingFrameNanos -= frameBucketNanos[bucket];
            }
            frameBucketSeconds[bucket] = second;
            frameBucketCounts[bucket] = 0L;
            frameBucketNanos[bucket] = 0L;
        }

        frameBucketCounts[bucket]++;
        frameBucketNanos[bucket] += frameTimeNanos;
        rollingFrameCount++;
        rollingFrameNanos += frameTimeNanos;

        if (newSecond) {
            averageFps = calculateAverageFps();
        }
    }

    public static void recordFps(int currentFps) {
        if (currentFps > 0 && currentFps < minFps) {
            minFps = currentFps;
        }
    }

    public static void incCulledEntity() {
        culledEntitiesThisFrame++;
    }

    public static void incCulledTileEntity() {
        culledTileEntitiesThisFrame++;
    }

    public static void incBlockedParticle() {
        blockedParticlesCounter++;
    }

    public static int getCulledEntities() {
        return culledEntitiesLastFrame;
    }

    public static int getCulledTileEntities() {
        return culledTileEntitiesLastFrame;
    }

    public static int getBlockedParticlesPerSec() {
        return blockedParticlesThisSecond;
    }

    public static int getMinFps(int fallback) {
        return minFps == 9999 ? fallback : minFps;
    }

    public static int getAverageFps(int fallback) {
        return averageFps > 0 ? averageFps : fallback;
    }

    private static int calculateAverageFps() {
        if (rollingFrameCount == 0L || rollingFrameNanos <= 0L) return 0;
        double fps = rollingFrameCount * (double) NANOS_PER_SECOND / rollingFrameNanos;
        if (fps >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) fps;
    }
}
