package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

public class EntityCullingModule extends Module {
    public final Setting.SliderSetting itemDistance = addSetting(
        new Setting.SliderSetting("item_dist", "T\u1ea7m V\u1ebd V\u1eadt Ph\u1ea9m R\u01a1i", "Kho\u1ea3ng c\u00e1ch t\u1ed1i \u0111a hi\u1ec3n th\u1ecb item r\u01a1i & XP", 24.0, 8.0, 64.0, 2.0, "m"));
    public final Setting.SliderSetting armorStandDistance = addSetting(
        new Setting.SliderSetting("stand_dist", "T\u1ea7m V\u1ebd Gi\u00e1 Gi\u00e1p / Ch\u1eef N\u1ed5i", "Kho\u1ea3ng c\u00e1ch hi\u1ec3n th\u1ecb gi\u00e1 gi\u00e1p & hologram s\u1ea3nh", 20.0, 6.0, 64.0, 2.0, "m"));
    public final Setting.SliderSetting mobDistance = addSetting(
        new Setting.SliderSetting("mob_dist", "T\u1ea7m V\u1ebd Qu\u00e1i & Th\u00fa", "Kho\u1ea3ng c\u00e1ch hi\u1ec3n th\u1ecb qu\u00e1i v\u00e0 \u0111\u1ed9ng v\u1eadt", 42.0, 12.0, 96.0, 4.0, "m"));

    public EntityCullingModule() {
        super("entity_culling", "\u1ea8n Th\u1ef1c Th\u1ec3 Xa (Entity Culling)", "B\u1ecf qua v\u1ebd item, gi\u00e1 gi\u00e1p, qu\u00e1i \u1edf xa (lu\u00f4n gi\u1eef ng\u01b0\u1eddi ch\u01a1i).", Category.FPS_BOOST, true);
    }

    public boolean shouldCull(Entity entity) {
        if (!isEnabled() || entity == null || mc.player == null) return false;
        if (entity instanceof Player) return false;

        double distSq = mc.player.distanceToSqr(entity);
        double max;
        if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) {
            max = itemDistance.getValue();
        } else if (entity instanceof ArmorStand) {
            max = armorStandDistance.getValue();
        } else {
            max = mobDistance.getValue();
        }
        if (distSq > max * max) {
            PerformanceStats.incCulledEntity();
            return true;
        }
        return false;
    }
}
