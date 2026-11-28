package com.novaclient;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.novaclient.core.*;
import com.novaclient.core.Module;
import com.novaclient.gui.GuiNovaMenu;
import com.novaclient.modules.hud.CPSHudModule;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class NovaClientMod implements ClientModInitializer {
    public static KeyMapping KEY_MENU;
    public static KeyMapping KEY_ZOOM;
    public static KeyMapping KEY_PRESET;
    private static boolean openPending = false;

    @Override
    public void onInitializeClient() {
        ModuleManager.init();
        ConfigManager.load();
        ProfileManager.init();
        BadlionApiManager.init();

        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("novaclient", "main"));
        KEY_MENU = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.novaclient.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL, cat));
        KEY_ZOOM = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.novaclient.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, cat));
        KEY_PRESET = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.novaclient.preset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, cat));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("nc")
                .executes(ctx -> { openPending = true; return 1; })
                .then(ClientCommandManager.literal("ultra").executes(ctx -> {
                    PresetManager.apply(PresetManager.Preset.ULTRA_FPS);
                    ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh Si\u00eau FPS."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("balanced").executes(ctx -> {
                    PresetManager.apply(PresetManager.Preset.BALANCED_PVP);
                    ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh PvP C\u00e2n B\u1eb1ng."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("quality").executes(ctx -> {
                    PresetManager.apply(PresetManager.Preset.QUALITY);
                    ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh \u0110\u1ed3 H\u1ecda \u0110\u1eb9p."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("lilkick").executes(ctx -> {
                    boolean ok = ProfileManager.applyByName("LilKick Profile");
                    ctx.getSource().sendFeedback(Component.literal(ok
                        ? "\u00a7b[NovaClient] \u00a7a\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh \u00a7eLilKick Profile\u00a7a."
                        : "\u00a7b[NovaClient] \u00a7cKh\u00f4ng t\u00ecm th\u1ea5y LilKick Profile."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("bedwars").executes(ctx -> {
                    boolean ok = ProfileManager.applyByName("T\u1ed1i \u01b0u FPS");
                    ctx.getSource().sendFeedback(Component.literal(ok
                        ? "\u00a7b[NovaClient] \u00a7a\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh \u00a7eT\u1ed1i \u01b0u FPS (BedWars)\u00a7a."
                        : "\u00a7b[NovaClient] \u00a7cKh\u00f4ng t\u00ecm th\u1ea5y T\u1ed1i \u01b0u FPS."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("save")
                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                        String n = StringArgumentType.getString(ctx, "name");
                        ProfileManager.ProfileEntry saved = ProfileManager.saveNew(n, "");
                        ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 l\u01b0u c\u1ea5u h\u00ecnh: \u00a7f" + (saved != null ? saved.name : n)));
                        return 1;
                    })))
                .then(ClientCommandManager.literal("load")
                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                        String n = StringArgumentType.getString(ctx, "name");
                        boolean ok = ProfileManager.applyByName(n);
                        ctx.getSource().sendFeedback(Component.literal(ok
                            ? "\u00a7b[NovaClient] \u00a7a\u0110\u00e3 n\u1ea1p c\u1ea5u h\u00ecnh: \u00a7f" + ProfileManager.getActiveProfileName()
                            : "\u00a7b[NovaClient] \u00a7cKh\u00f4ng t\u00ecm th\u1ea5y c\u1ea5u h\u00ecnh: " + n));
                        return 1;
                    })))
                .then(ClientCommandManager.literal("import").executes(ctx -> {
                    int n = ProfileManager.importAllFromImportFolder();
                    ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 n\u1ea1p \u00a7f" + n + "\u00a7a file Badlion/NovaClient."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("badlion")
                    .executes(ctx -> {
                        ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7fBadlionModAPI: \u00a7e" + BadlionApiManager.getSummaryText()));
                        return 1;
                    })
                    .then(ClientCommandManager.literal("test").executes(ctx -> {
                        BadlionApiManager.applyJson("{\"clicksPerSecondLimit\":12,\"clicksPerSecondLimitRight\":18,\"modsDisallowed\":{\"Zoom\":{\"disabled\":true},\"ToggleSneak\":{\"disabled\":false,\"extra_data\":{\"inventorySneak\":{\"disabled\":true}}}}}", false);
                        ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7e\u0110\u00e3 m\u00f4 ph\u1ecfng BadlionClientModAPI: \u00a7f" + BadlionApiManager.getSummaryText()));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("clear").executes(ctx -> {
                        BadlionApiManager.reset();
                        ctx.getSource().sendFeedback(Component.literal("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 x\u00f3a gi\u1edbi h\u1ea1n BadlionClientModAPI."));
                        return 1;
                    }))
                )
            );
            dispatcher.register(ClientCommandManager.literal("novaclient").executes(ctx -> { openPending = true; return 1; }));
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            CPSHudModule.sampleMouse();
            if (openPending) {
                openPending = false;
                mc.setScreen(new GuiNovaMenu());
                return;
            }
            while (KEY_MENU.consumeClick()) {
                if (mc.screen == null) mc.setScreen(new GuiNovaMenu());
            }
            while (KEY_PRESET.consumeClick()) {
                if (mc.screen == null) {
                    PresetManager.Preset[] values = PresetManager.Preset.values();
                    PresetManager.Preset next = values[(PresetManager.getActivePreset().ordinal() + 1) % values.length];
                    PresetManager.apply(next);
                    if (mc.player != null) {
                        mc.player.displayClientMessage(Component.literal("\u00a7b[NovaClient] \u00a7fC\u1ea5u h\u00ecnh FPS: \u00a7a" + next.getLabel()), false);
                    }
                }
            }
            for (Module mod : ModuleManager.getAll()) {
                if (mod.isEnabled()) mod.onClientTick();
            }
        });
    }
}
