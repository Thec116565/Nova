package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.fml.common.Loader;

import java.util.HashMap;
import java.util.Map;

/**
 * Smart entity distance + behind-wall occlusion culling (EntityCulling style).
 * Players are kept visible by default so Arsenic ESP/Nametags never get hidden.
 */
public class EntityCullingModule extends Module {
    public final Setting.SliderSetting itemDistance = addSetting(
        new Setting.SliderSetting("item_dist", "T\u1ea7m Item r\u01a1i", "Kho\u1ea3ng c\u00e1ch t\u1ed1i \u0111a v\u1ebd v\u1eadt ph\u1ea9m & XP", 24.0, 8.0, 64.0, 2.0, "m"));
    public final Setting.SliderSetting armorStandDistance = addSetting(
        new Setting.SliderSetting("stand_dist", "T\u1ea7m Gi\u00e1 gi\u00e1p / Ch\u1eef", "Kho\u1ea3ng c\u00e1ch t\u1ed1i \u0111a v\u1ebd ArmorStand/Hologram", 20.0, 6.0, 64.0, 2.0, "m"));
    public final Setting.SliderSetting mobDistance = addSetting(
        new Setting.SliderSetting("mob_dist", "T\u1ea7m Qu\u00e1i / Th\u00fa", "Kho\u1ea3ng c\u00e1ch t\u1ed1i \u0111a v\u1ebd Mob", 42.0, 12.0, 96.0, 4.0, "m"));
    public final Setting.SliderSetting nametagDistance = addSetting(
        new Setting.SliderSetting("tag_dist", "T\u1ea7m hi\u1ec7n t\u00ean", "Kho\u1ea3ng c\u00e1ch t\u1ed1i \u0111a v\u1ebd Nametag", 32.0, 8.0, 64.0, 2.0, "m"));
    public final Setting.BooleanSetting hideInvisibleStands = addSetting(
        new Setting.BooleanSetting("hide_invis_stands", "\u1ea8n Hologram xa", "B\u1ecf v\u1ebd ArmorStand t\u00e0ng h\u00ecnh xa h\u01a1n 12m", true));
    public final Setting.BooleanSetting occlusionCulling = addSetting(
        new Setting.BooleanSetting("occlusion", "\u1ea8n Entity sau t\u01b0\u1eddng", "Kh\u00f4ng v\u1ebd Mob/Item b\u1ecb t\u01b0\u1eddng che khu\u1ea5t (gi\u1ed1ng EntityCulling)", true));
    public final Setting.BooleanSetting keepPlayersForEsp = addSetting(
        new Setting.BooleanSetting("keep_players", "Lu\u00f4n gi\u1eef Player (ESP)", "Kh\u00f4ng bao gi\u1edd \u1ea9n ng\u01b0\u1eddi ch\u01a1i \u0111\u1ec3 PvP & ESP Arsenic chu\u1ea9n", true));

    private static final int MAX_TRACES_PER_FRAME = 10;
    private static final long RECHECK_TICKS = 4L;

    private static final class CachedVis {
        boolean hidden;
        long expireTick;
    }

    private final Map<Integer, CachedVis> occlusionCache = new HashMap<>();
    private int tracesThisFrame = 0;
    private long lastCleanupTick = 0L;
    private Boolean externalEntityCullingLoaded = null;

    public EntityCullingModule() {
        super("entity_culling", "Gi\u1ea3m V\u1ebd Entity & Sau T\u01b0\u1eddng", "B\u1ecf v\u1ebd Item/Mob/Ch\u1eef \u1edf xa ho\u1eb7c b\u1ecb t\u01b0\u1eddng che, gi\u1eef Player cho PvP/ESP.", Category.FPS_BOOST, true);
    }

    public void beginFrame() {
        tracesThisFrame = 0;
    }

    public void clearCache() {
        occlusionCache.clear();
        tracesThisFrame = 0;
        lastCleanupTick = 0L;
    }

    public boolean shouldCullEntity(Entity entity) {
        return shouldCullEntity(entity, true);
    }

    public boolean shouldCullEntity(Entity entity, boolean inFrustum) {
        if (!isEnabled() || entity == null || mc.thePlayer == null || mc.theWorld == null) return false;
        if (externalEntityCullingLoaded == null) {
            externalEntityCullingLoaded = Loader.isModLoaded("entityculling");
        }
        if (entity == mc.thePlayer) return false;
        if (entity instanceof EntityPlayer && keepPlayersForEsp.isEnabled()) return false;

        double distSq = mc.thePlayer.getDistanceSqToEntity(entity);

        if (entity instanceof EntityItem || entity instanceof EntityXPOrb) {
            double max = itemDistance.getValue();
            if (distSq > max * max) {
                PerformanceStats.incCulledEntity();
                return true;
            }
        } else if (entity instanceof EntityArmorStand) {
            if (hideInvisibleStands.isEnabled() && entity.isInvisible() && distSq > 144.0) {
                PerformanceStats.incCulledEntity();
                return true;
            }
            double max = armorStandDistance.getValue();
            if (distSq > max * max) {
                PerformanceStats.incCulledEntity();
                return true;
            }
        } else if (!(entity instanceof EntityPlayer)) {
            double max = mobDistance.getValue();
            if (distSq > max * max) {
                PerformanceStats.incCulledEntity();
                return true;
            }
        }

        // Skip expensive raycast when vanilla frustum culling will already discard this entity
        // or during the first 1.5s of a lobby switch so chunk rendering stays smooth
        if (!inFrustum || MemoryFixModule.isInTransitionGrace()) {
            return false;
        }

        // Behind-wall raycast occlusion with staggered 4-tick TTL & per-frame trace cap
        if (occlusionCulling.isEnabled() && !externalEntityCullingLoaded && distSq > 36.0 && !(entity instanceof EntityPlayer)) {
            long tick = mc.theWorld.getTotalWorldTime();
            if (tick - lastCleanupTick >= 200L && occlusionCache.size() > 512) {
                occlusionCache.clear();
                lastCleanupTick = tick;
            }
            int id = entity.getEntityId();
            CachedVis cv = occlusionCache.get(id);
            if (cv == null || tick >= cv.expireTick) {
                if (tracesThisFrame < MAX_TRACES_PER_FRAME) {
                    tracesThisFrame++;
                    boolean hidden = isOccluded(entity);
                    if (cv == null) {
                        cv = new CachedVis();
                        occlusionCache.put(id, cv);
                    }
                    cv.hidden = hidden;
                    cv.expireTick = tick + RECHECK_TICKS + (id & 3);
                } else if (cv == null) {
                    return false;
                }
            }
            if (cv.hidden) {
                PerformanceStats.incCulledEntity();
                return true;
            }
        }
        return false;
    }

    private boolean isOccluded(Entity entity) {
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0f);
        Vec3 mid = new Vec3(entity.posX, entity.posY + entity.height * 0.5, entity.posZ);
        MovingObjectPosition hitMid = mc.theWorld.rayTraceBlocks(eye, mid, false, true, false);
        if (hitMid == null || hitMid.typeOfHit == MovingObjectPosition.MovingObjectType.MISS) return false;
        Vec3 top = new Vec3(entity.posX, entity.posY + entity.height, entity.posZ);
        MovingObjectPosition hitTop = mc.theWorld.rayTraceBlocks(eye, top, false, true, false);
        return hitTop != null && hitTop.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
    }

    public boolean shouldCullNametag(Entity entity) {
        if (!isEnabled() || entity == null || mc.thePlayer == null || entity == mc.thePlayer) return false;
        double max = nametagDistance.getValue();
        return mc.thePlayer.getDistanceSqToEntity(entity) > max * max;
    }
}
