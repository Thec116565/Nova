package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

public class TileEntityCullingModule extends Module {
    public final Setting.SliderSetting maxDistance = addSetting(
        new Setting.SliderSetting("tile_dist", "T\u1ea7m V\u1ebd R\u01b0\u01a1ng & Bi\u1ec3n", "Kho\u1ea3ng c\u00e1ch hi\u1ec3n th\u1ecb r\u01b0\u01a1ng, bi\u1ec3n hi\u1ec7u, \u0111\u1ea7u l\u00e2u", 36.0, 12.0, 96.0, 4.0, "m"));

    public TileEntityCullingModule() {
        super("tile_culling", "\u1ea8n Kh\u1ed1i \u0110\u1eb7c Bi\u1ec7t Xa", "B\u1ecf qua v\u1ebd r\u01b0\u01a1ng, bi\u1ec3n hi\u1ec7u, \u0111\u1ea7u l\u00e2u \u1edf xa \u0111\u1ec3 t\u0103ng FPS.", Category.FPS_BOOST, true);
    }

    public boolean shouldCull(BlockEntity be) {
        if (!isEnabled() || be == null || mc.player == null) return false;
        if (be instanceof BeaconBlockEntity) return false;

        BlockPos pos = be.getBlockPos();
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dy = pos.getY() + 0.5 - mc.player.getY();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        double max = maxDistance.getValue();
        if (dx * dx + dy * dy + dz * dz > max * max) {
            PerformanceStats.incCulledBlockEntity();
            return true;
        }
        return false;
    }
}
