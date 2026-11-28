package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBeacon;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Culls distant or occluded TileEntities (chests, signs, skulls, banners).
 */
public class TileEntityCullingModule extends Module {
    public final Setting.SliderSetting maxDistance = addSetting(
        new Setting.SliderSetting("tile_dist", "T\u1ea7m R\u01b0\u01a1ng / Bi\u1ec3n", "Kho\u1ea3ng c\u00e1ch v\u1ebd R\u01b0\u01a1ng, Bi\u1ec3n, \u0110\u1ea7u", 36.0, 12.0, 96.0, 4.0, "m"));
    public final Setting.BooleanSetting cullSignsCloser = addSetting(
        new Setting.BooleanSetting("cull_signs", "\u1ea8n Bi\u1ec3n xa (18m)", "B\u1ecf v\u1ebd ch\u1eef bi\u1ec3n hi\u1ec7u xa h\u01a1n 18 block", true));
    public final Setting.BooleanSetting keepBeacons = addSetting(
        new Setting.BooleanSetting("keep_beacons", "Lu\u00f4n v\u1ebd Beacon", "Kh\u00f4ng bao gi\u1edd \u1ea9n tia Beacon", true));
    public final Setting.BooleanSetting occlusionCulling = addSetting(
        new Setting.BooleanSetting("tile_occlusion", "T\u1ef1 \u0111\u1ed9ng \u1ea9n R\u01b0\u01a1ng sau t\u01b0\u1eddng", "Kh\u00f4ng v\u1ebd R\u01b0\u01a1ng/Bi\u1ec3n b\u1ecb t\u01b0\u1eddng che khu\u1ea5t (t\u0103ng m\u1ea1nh FPS)", true));

    private static final int MAX_TILE_TRACES_PER_FRAME = 8;
    private static final long RECHECK_TICKS = 4L;

    private static final class CachedTileVis {
        boolean hidden;
        long expireTick;
    }

    private final Map<Long, CachedTileVis> cache = new HashMap<>();
    private int tracesThisFrame = 0;
    private long lastCleanupTick = 0L;

    public TileEntityCullingModule() {
        super("tile_culling", "Gi\u1ea3m V\u1ebd R\u01b0\u01a1ng & Bi\u1ec3n", "B\u1ecf qua r\u01b0\u01a1ng, bi\u1ec3n hi\u1ec7u, \u0111\u1ea7u s\u1ecd \u1edf xa ho\u1eb7c sau t\u01b0\u1eddng.", Category.FPS_BOOST, true);
    }

    public void beginFrame() {
        tracesThisFrame = 0;
    }

    public void clearCache() {
        cache.clear();
        tracesThisFrame = 0;
        lastCleanupTick = 0L;
    }

    public boolean shouldCullTileEntity(TileEntity te) {
        if (!isEnabled() || te == null || mc.thePlayer == null || mc.theWorld == null) return false;
        if (keepBeacons.isEnabled() && te instanceof TileEntityBeacon) return false;

        BlockPos pos = te.getPos();
        double dx = pos.getX() + 0.5 - mc.thePlayer.posX;
        double dy = pos.getY() + 0.5 - mc.thePlayer.posY;
        double dz = pos.getZ() + 0.5 - mc.thePlayer.posZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (cullSignsCloser.isEnabled() && te instanceof TileEntitySign && distSq > 324.0) {
            PerformanceStats.incCulledTileEntity();
            return true;
        }

        double max = maxDistance.getValue();
        if (distSq > max * max) {
            PerformanceStats.incCulledTileEntity();
            return true;
        }

        if (occlusionCulling.isEnabled() && distSq > 49.0 && !MemoryFixModule.isInTransitionGrace()) {
            // Fast behind-player check: skip raytracing tiles behind the camera FOV
            Vec3 look = mc.thePlayer.getLookVec();
            if (look != null) {
                double dot = dx * look.xCoord + dy * look.yCoord + dz * look.zCoord;
                if (dot < 0.0 && dot * dot > distSq * 0.09) {
                    PerformanceStats.incCulledTileEntity();
                    return true;
                }
            }

            long tick = mc.theWorld.getTotalWorldTime();
            if (tick - lastCleanupTick >= 200L && cache.size() > 512) {
                cache.clear();
                lastCleanupTick = tick;
            }
            long key = pos.toLong();
            CachedTileVis cv = cache.get(key);
            if (cv == null || tick >= cv.expireTick) {
                if (tracesThisFrame < MAX_TILE_TRACES_PER_FRAME) {
                    tracesThisFrame++;
                    Vec3 eye = mc.thePlayer.getPositionEyes(1.0f);
                    Vec3 target = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(eye, target, false, true, false);
                    boolean hidden = hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && !pos.equals(hit.getBlockPos());
                    if (cv == null) {
                        cv = new CachedTileVis();
                        cache.put(key, cv);
                    }
                    cv.hidden = hidden;
                    cv.expireTick = tick + RECHECK_TICKS + (int) (key & 3L);
                } else if (cv == null) {
                    return false;
                }
            }
            if (cv.hidden) {
                PerformanceStats.incCulledTileEntity();
                return true;
            }
        }
        return false;
    }
}
