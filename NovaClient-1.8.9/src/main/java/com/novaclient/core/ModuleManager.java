package com.novaclient.core;

import com.novaclient.modules.cosmetics.*;
import com.novaclient.modules.fps.*;
import com.novaclient.modules.hud.*;
import com.novaclient.modules.pvp.*;
import com.novaclient.modules.ui.*;
import com.novaclient.modules.visual.*;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();
    private static final List<HudModule> HUD_MODULES = new ArrayList<>();
    private static final List<Module> MODULES_VIEW = Collections.unmodifiableList(MODULES);
    private static final List<HudModule> HUD_MODULES_VIEW = Collections.unmodifiableList(HUD_MODULES);
    private static final Map<Class<? extends Module>, Module> BY_CLASS = new HashMap<>();
    private static final Map<String, Module> BY_ID = new HashMap<>();

    private ModuleManager() {}

    public static void init() {
        // Tang FPS & Toi uu RAM
        register(new FPSBoostModule());
        register(new CrashPatchModule());
        register(new MemoryFixModule());
        register(new InjectOptimizerModule());
        register(new PackOptimizerModule());
        register(new EntityCullingModule());
        register(new TileEntityCullingModule());
        register(new ParticleOptimizerModule());
        register(new UnfocusedFPSModule());
        register(new NoEnchantGlintModule());
        register(new NoFogModule());
        register(new WeatherChangerModule());

        // Hien thi HUD
        register(new FPSHudModule());
        register(new CPSHudModule());
        register(new KeystrokesHudModule());
        register(new PingHudModule());
        register(new CoordsHudModule());
        register(new ArmorStatusHudModule());
        register(new PotionHudModule());
        register(new ToggleSprintHudModule());
        register(new SpeedHudModule());
        register(new ComboHudModule());
        register(new PackDisplayHudModule());

        // Chinh Giao Dien (Scale Hotbar / Tui Do / Cua Hang)
        register(new GuiScaleModule());

        // PvP & Tien ich
        register(new ToggleSprintModule());
        register(new MouseDelayFixModule());
        register(new HitDelayFixModule());
        register(new HitParticlesModule());
        register(new TntTimerModule());
        register(new ZoomModule());
        register(new CustomCrosshairModule());
        register(new HitColorModule());
        register(new PerspectiveModule());

        // Hinh anh & 1.7
        register(new OldAnimationsModule());
        register(new BlockOverlayModule());
        register(new FullbrightModule());
        register(new LowFireModule());
        register(new NoHurtCamModule());
        register(new TimeChangerModule());
        register(new ScoreboardModule());
        register(new BossBarModule());
        register(new ChatTweaksModule());
        register(new MotionBlurModule());
        register(new SkinLayers3DModule());

        // Ngoai trang 3D kieu Lunar
        register(new WingsCosmeticModule());
        register(new CapeCosmeticModule());
        register(new BodywearCosmeticModule());
        register(new HeadgearCosmeticModule());
        register(new PetCosmeticModule());
        register(new AuraCosmeticModule());
        register(new HaloCosmeticModule());

        for (Module mod : MODULES) {
            if (mod.isEnabled()) {
                mod.onEnable();
            }
        }
    }

    private static void register(Module mod) {
        MODULES.add(mod);
        BY_CLASS.put(mod.getClass(), mod);
        BY_ID.put(mod.getId(), mod);
        if (mod instanceof HudModule) {
            HUD_MODULES.add((HudModule) mod);
        }
        MinecraftForge.EVENT_BUS.register(mod);
    }

    @SuppressWarnings("unchecked")
    public static <T extends Module> T get(Class<T> clazz) {
        return (T) BY_CLASS.get(clazz);
    }

    public static Module getById(String id) {
        return BY_ID.get(id);
    }

    public static List<Module> getAll() {
        return MODULES_VIEW;
    }

    public static List<HudModule> getHudModules() {
        return HUD_MODULES_VIEW;
    }
}
