package com.novaclient.core;

import com.novaclient.modules.fps.*;
import com.novaclient.modules.hud.*;
import com.novaclient.modules.pvp.*;
import com.novaclient.modules.visual.*;

import java.util.*;

public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();
    private static final List<HudModule> HUD_MODULES = new ArrayList<>();
    private static final Map<Class<? extends Module>, Module> BY_CLASS = new HashMap<>();
    private static final Map<String, Module> BY_ID = new HashMap<>();

    private ModuleManager() {}

    public static void init() {
        register(new FPSBoostModule());
        register(new CrashPatchModule());
        register(new PackOptimizerModule());
        register(new EntityCullingModule());
        register(new TileEntityCullingModule());
        register(new ParticleOptimizerModule());
        register(new NoFogModule());

        register(new FPSHudModule());
        register(new CPSHudModule());
        register(new KeystrokesHudModule());
        register(new PingHudModule());
        register(new CoordsHudModule());
        register(new SpeedHudModule());
        register(new ToggleSprintHudModule());
        register(new PackDisplayHudModule());

        register(new ToggleSprintModule());
        register(new ZoomModule());
        register(new CustomCrosshairModule());

        register(new FullbrightModule());
        register(new NoHurtCamModule());
        register(new TimeChangerModule());
        register(new BossBarModule());
        register(new ScoreboardModule());
        register(new ChatTweaksModule());

        for (Module mod : MODULES) {
            if (mod.isEnabled()) mod.onEnable();
        }
    }

    private static void register(Module mod) {
        MODULES.add(mod);
        BY_CLASS.put(mod.getClass(), mod);
        BY_ID.put(mod.getId(), mod);
        if (mod instanceof HudModule) HUD_MODULES.add((HudModule) mod);
    }

    @SuppressWarnings("unchecked")
    public static <T extends Module> T get(Class<T> clazz) {
        return (T) BY_CLASS.get(clazz);
    }

    public static Module getById(String id) { return BY_ID.get(id); }
    public static List<Module> getAll() { return Collections.unmodifiableList(MODULES); }
    public static List<HudModule> getHudModules() { return Collections.unmodifiableList(HUD_MODULES); }
}
