package com.novaclient.modules.pvp;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.util.EnumParticleTypes;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Spawns extra client-side hit feedback particles (Crits / Sharpness) on melee attacks.
 */
public class HitParticlesModule extends Module {
    public final Setting.ModeSetting type = addSetting(
        new Setting.ModeSetting("particle_type", "Loại Hạt", "Kiểu hiệu ứng hạt khi đánh trúng", "Chí Mạng + Phép", "Chí Mạng + Phép", "Chí Mạng", "Sắc Bén", "Lửa", "Trái Tim"));
    public final Setting.SliderSetting multiplier = addSetting(
        new Setting.SliderSetting("multiplier", "Số Lượng", "Số lượng cụm hạt nổ ra mỗi đòn đánh", 2.0, 1.0, 5.0, 1.0, "x"));

    public HitParticlesModule() {
        super("hit_particles", "Hiệu Ứng Hạt Đánh", "Tăng phản hồi đòn đánh với hạt Chí Mạng/Sắc Bén sắc nét.", Category.PVP, false);
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (!isEnabled() || mc.thePlayer == null || mc.effectRenderer == null) return;
        if (event.entityPlayer != mc.thePlayer || event.target == null) return;

        int loops = multiplier.getInt();
        String mode = type.getValue();
        for (int i = 0; i < loops; i++) {
            if ("Chí Mạng + Phép".equals(mode) || "Crit + Magic".equals(mode)) {
                mc.effectRenderer.emitParticleAtEntity(event.target, EnumParticleTypes.CRIT);
                mc.effectRenderer.emitParticleAtEntity(event.target, EnumParticleTypes.CRIT_MAGIC);
            } else if ("Chí Mạng".equals(mode) || "Criticals".equals(mode)) {
                mc.effectRenderer.emitParticleAtEntity(event.target, EnumParticleTypes.CRIT);
            } else if ("Sắc Bén".equals(mode) || "Sharpness".equals(mode)) {
                mc.effectRenderer.emitParticleAtEntity(event.target, EnumParticleTypes.CRIT_MAGIC);
            } else if ("Lửa".equals(mode) || "Flames".equals(mode)) {
                mc.effectRenderer.emitParticleAtEntity(event.target, EnumParticleTypes.FLAME);
            } else if ("Trái Tim".equals(mode) || "Hearts".equals(mode)) {
                mc.effectRenderer.emitParticleAtEntity(event.target, EnumParticleTypes.HEART);
            }
        }
    }
}
