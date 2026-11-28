package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.block.material.Material;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Removes distance fog for clearer visibility and slightly lower GPU overhead.
 */
public class NoFogModule extends Module {
    public final Setting.BooleanSetting keepLiquidFog = addSetting(
        new Setting.BooleanSetting("keep_liquid", "Gi\u1eef s\u01b0\u01a1ng d\u01b0\u1edbi n\u01b0\u1edbc", "Gi\u1eef s\u01b0\u01a1ng m\u00f9 khi l\u1eb7n n\u01b0\u1edbc ho\u1eb7c dung nham", true));

    public NoFogModule() {
        super("no_fog", "T\u1eaft S\u01b0\u01a1ng M\u00f9 (No Fog)", "X\u00f3a s\u01b0\u01a1ng m\u00f9 kho\u1ea3ng c\u00e1ch gi\u00fap nh\u00ecn xa r\u00f5 h\u01a1n.", Category.FPS_BOOST, true);
    }

    @SubscribeEvent
    public void onFogDensity(EntityViewRenderEvent.FogDensity event) {
        if (!isEnabled() || mc.thePlayer == null) return;
        if (keepLiquidFog.isEnabled() && (mc.thePlayer.isInsideOfMaterial(Material.water) || mc.thePlayer.isInsideOfMaterial(Material.lava))) {
            return;
        }
        event.density = 0.0f;
        event.setCanceled(true);
    }
}
