package com.novaclient;

import com.novaclient.core.*;
import com.novaclient.gui.GuiAccountManager;
import com.novaclient.gui.GuiNovaMenu;
import com.novaclient.modules.cosmetics.CosmeticRenderer;
import com.novaclient.modules.cosmetics.PixelWingMeshes;
import com.novaclient.modules.ui.GuiScaleHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = NovaClientMod.MODID, name = NovaClientMod.NAME, version = NovaClientMod.VERSION, clientSideOnly = true)
public class NovaClientMod {
    public static final String MODID = "novaclient";
    public static final String NAME = "NovaClient";
    public static final String VERSION = "1.0.0";

    public static final KeyBinding KEY_MENU = new KeyBinding("M\u1edf Menu NovaClient", Keyboard.KEY_RCONTROL, "NovaClient");
    public static final KeyBinding KEY_ZOOM = new KeyBinding("Ph\u00f3ng to (Zoom)", Keyboard.KEY_C, "NovaClient");
    public static final KeyBinding KEY_FREELOOK = new KeyBinding("Xoay g\u00f3c nh\u00ecn (Freelook)", Keyboard.KEY_LMENU, "NovaClient");
    public static final KeyBinding KEY_PRESET_CYCLE = new KeyBinding("\u0110\u1ed5i nhanh Profile FPS", Keyboard.KEY_F7, "NovaClient");

    private final Minecraft mc = Minecraft.getMinecraft();

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ClientRegistry.registerKeyBinding(KEY_MENU);
        ClientRegistry.registerKeyBinding(KEY_ZOOM);
        ClientRegistry.registerKeyBinding(KEY_FREELOOK);
        ClientRegistry.registerKeyBinding(KEY_PRESET_CYCLE);

        ModuleManager.init();
        ConfigManager.load();
        ProfileManager.init();
        BadlionApiManager.init();

        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new HudRenderer());
        MinecraftForge.EVENT_BUS.register(new GuiScaleHandler());
        CosmeticRenderer.ensureLayersRegistered();
        PixelWingMeshes.precomputeAllBlueprintsAsync();

        ClientCommandHandler.instance.registerCommand(new NovaCommand());
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        CosmeticRenderer.ensureLayersRegistered();

        if (KEY_MENU.isPressed() && mc.currentScreen == null) {
            mc.displayGuiScreen(new GuiNovaMenu());
            return;
        }

        if (KEY_PRESET_CYCLE.isPressed() && mc.currentScreen == null) {
            PresetManager.Preset[] values = PresetManager.Preset.values();
            PresetManager.Preset next = values[(PresetManager.getActivePreset().ordinal() + 1) % values.length];
            PresetManager.apply(next);
            if (mc.thePlayer != null) {
                mc.thePlayer.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7f\u0110\u00e3 chuy\u1ec3n sang ch\u1ebf \u0111\u1ed9: \u00a7a" + next.getLabel()));
            }
        }

        for (Module mod : ModuleManager.getAll()) {
            if (mod.isEnabled()) {
                mod.onClientTick();
            }
        }
    }

    private static class NovaCommand extends CommandBase {
        private boolean openPending = false;
        private boolean openAccountPending = false;

        NovaCommand() {
            MinecraftForge.EVENT_BUS.register(this);
        }

        @Override public String getCommandName() { return "novaclient"; }
        @Override public java.util.List<String> getCommandAliases() { return java.util.Collections.singletonList("nc"); }
        @Override public String getCommandUsage(ICommandSender sender) { return "/nc [acc [ten]|ultra|balanced|quality|lilkick|save <ten>|load <ten>|import]"; }
        @Override public int getRequiredPermissionLevel() { return 0; }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            if (args.length > 0) {
                String arg = args[0].toLowerCase();
                if ("ultra".equals(arg)) {
                    PresetManager.apply(PresetManager.Preset.ULTRA_FPS);
                    sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 \u00e1p d\u1ee5ng ch\u1ebf \u0111\u1ed9 Si\u00eau FPS."));
                    return;
                } else if ("balanced".equals(arg)) {
                    PresetManager.apply(PresetManager.Preset.BALANCED_PVP);
                    sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 \u00e1p d\u1ee5ng ch\u1ebf \u0111\u1ed9 PvP C\u00e2n B\u1eb1ng."));
                    return;
                } else if ("quality".equals(arg)) {
                    PresetManager.apply(PresetManager.Preset.QUALITY);
                    sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 \u00e1p d\u1ee5ng ch\u1ebf \u0111\u1ed9 \u0110\u1ed3 H\u1ecda \u0110\u1eb9p."));
                    return;
                } else if ("lilkick".equals(arg)) {
                    boolean ok = ProfileManager.applyByName("LilKick Profile");
                    sender.addChatMessage(new ChatComponentText(ok
                        ? "\u00a7b[NovaClient] \u00a7a\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh \u00a7eLilKick Profile\u00a7a."
                        : "\u00a7b[NovaClient] \u00a7cKh\u00f4ng t\u00ecm th\u1ea5y LilKick Profile."));
                    return;
                } else if ("bedwars".equals(arg) || "fps".equals(arg)) {
                    boolean ok = ProfileManager.applyByName("T\u1ed1i \u01b0u FPS");
                    sender.addChatMessage(new ChatComponentText(ok
                        ? "\u00a7b[NovaClient] \u00a7a\u0110\u00e3 b\u1eadt c\u1ea5u h\u00ecnh \u00a7eT\u1ed1i \u01b0u FPS (BedWars)\u00a7a."
                        : "\u00a7b[NovaClient] \u00a7cKh\u00f4ng t\u00ecm th\u1ea5y c\u1ea5u h\u00ecnh T\u1ed1i \u01b0u FPS."));
                    return;
                } else if ("save".equals(arg)) {
                    String name = args.length >= 2 ? joinArgs(args, 1) : ("Profile " + (ProfileManager.listProfiles().size() + 1));
                    ProfileManager.ProfileEntry saved = ProfileManager.saveNew(name, "");
                    sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 l\u01b0u c\u1ea5u h\u00ecnh: \u00a7f" + (saved != null ? saved.name : name)));
                    return;
                } else if ("load".equals(arg) && args.length >= 2) {
                    String name = joinArgs(args, 1);
                    boolean ok = ProfileManager.applyByName(name);
                    sender.addChatMessage(new ChatComponentText(ok
                        ? "\u00a7b[NovaClient] \u00a7a\u0110\u00e3 n\u1ea1p c\u1ea5u h\u00ecnh: \u00a7f" + ProfileManager.getActiveProfileName()
                        : "\u00a7b[NovaClient] \u00a7cKh\u00f4ng t\u00ecm th\u1ea5y c\u1ea5u h\u00ecnh: " + name));
                    return;
                } else if ("import".equals(arg)) {
                    int n = ProfileManager.importAllFromImportFolder();
                    sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 n\u1ea1p \u00a7f" + n + "\u00a7a file Badlion/NovaClient t\u1eeb th\u01b0 m\u1ee5c profiles/import."));
                    return;
                } else if ("badlion".equals(arg) || "api".equals(arg)) {
                    String sub = args.length >= 2 ? args[1].toLowerCase() : "status";
                    if ("clear".equals(sub) || "reset".equals(sub)) {
                        BadlionApiManager.reset();
                        sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 x\u00f3a gi\u1edbi h\u1ea1n BadlionClientModAPI."));
                    } else if ("test".equals(sub)) {
                        BadlionApiManager.applyJson("{\"clicksPerSecondLimit\":12,\"clicksPerSecondLimitRight\":18,\"modsDisallowed\":{\"Perspective\":{\"disabled\":true},\"ToggleSneak\":{\"disabled\":false,\"extra_data\":{\"inventorySneak\":{\"disabled\":true}}}}}", false);
                        sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7e\u0110\u00e3 m\u00f4 ph\u1ecfng BadlionClientModAPI: \u00a7f" + BadlionApiManager.getSummaryText()));
                    } else {
                        sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7fBadlionModAPI: \u00a7e" + BadlionApiManager.getSummaryText()));
                    }
                    return;
                } else if ("acc".equals(arg) || "account".equals(arg) || "tk".equals(arg)) {
                    if (args.length >= 2) {
                        String nextUser = AccountStorage.switchSession(args[1], true, null);
                        if (nextUser != null) {
                            sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7a\u0110\u00e3 chuy\u1ec3n t\u00e0i kho\u1ea3n sang: \u00a7f" + nextUser));
                        } else {
                            sender.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7cT\u00ean t\u00e0i kho\u1ea3n kh\u00f4ng h\u1ee3p l\u1ec7."));
                        }
                    } else {
                        openAccountPending = true;
                    }
                    return;
                }
            }
            openPending = true;
        }

        private static String joinArgs(String[] args, int start) {
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < args.length; i++) {
                if (i > start) sb.append(' ');
                sb.append(args[i]);
            }
            return sb.toString();
        }

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            if (openAccountPending) {
                openAccountPending = false;
                Minecraft.getMinecraft().displayGuiScreen(new GuiAccountManager(null));
                return;
            }
            if (openPending) {
                openPending = false;
                Minecraft.getMinecraft().displayGuiScreen(new GuiNovaMenu());
            }
        }
    }
}
