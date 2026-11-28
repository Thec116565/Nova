package com.novaclient.modules.ui;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.ModuleManager;
import com.novaclient.core.Setting;
import net.minecraft.client.gui.GuiCustomizeSkin;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenOptionsSounds;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.gui.ScreenChatOptions;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.gui.inventory.GuiInventory;

/**
 * Allows independent scaling of the Main/Pause Menus (+25% default), Hotbar (+50% default),
 * Inventory (+50% default), and Shop/Chest Containers (+50% default) while keeping the in-game HUD compact.
 */
public class GuiScaleModule extends Module {
    public final Setting.SliderSetting menuScale = addSetting(new Setting.SliderSetting(
        "menu_scale",
        "C\u1ee1 Menu Ch\u00ednh (Pause/T\u00f9y ch\u1ecdn)",
        "Ph\u00f3ng to c\u00e1c m\u00e0n h\u00ecnh Menu ESC, T\u00f9y ch\u1ecdn, M\u00e0n h\u00ecnh ch\u00ednh (1.25 = +25%)",
        1.25, 0.75, 2.00, 0.05, "x"
    ));

    public final Setting.SliderSetting hotbarScale = addSetting(new Setting.SliderSetting(
        "hotbar_scale",
        "C\u1ee1 Thanh C\u00f4ng C\u1ee5 (Hotbar)",
        "Ph\u00f3ng to thanh v\u1eadt ph\u1ea9m d\u01b0\u1edbi \u0111\u00e1y (1.50 = +50%)",
        1.50, 0.75, 2.00, 0.05, "x"
    ));

    public final Setting.SliderSetting inventoryScale = addSetting(new Setting.SliderSetting(
        "inventory_scale",
        "C\u1ee1 T\u00fai \u0110\u1ed3 (Inventory)",
        "Ph\u00f3ng to giao di\u1ec7n T\u00fai \u0111\u1ed3 nh\u00e2n v\u1eadt (1.50 = +50%)",
        1.50, 0.75, 2.00, 0.05, "x"
    ));

    public final Setting.SliderSetting shopScale = addSetting(new Setting.SliderSetting(
        "shop_scale",
        "C\u1ee1 C\u1eeda H\u00e0ng & R\u01b0\u01a1ng (Shop)",
        "Ph\u00f3ng to C\u1eeda h\u00e0ng BedWars, R\u01b0\u01a1ng, B\u00e0n ch\u1ebf t\u1ea1o (1.50 = +50%)",
        1.50, 0.75, 2.00, 0.05, "x"
    ));

    public final Setting.SliderSetting chatScale = addSetting(new Setting.SliderSetting(
        "chat_scale",
        "C\u1ee1 \u0110o\u1ea1n Chat (Chat Scale)",
        "Ph\u00f3ng to khung chat v\u00e0 ch\u1eef tin nh\u1eafn in-game (1.25 = +25%)",
        1.25, 0.75, 2.50, 0.05, "x"
    ));

    public final Setting.BooleanSetting scaleStatusBars = addSetting(new Setting.BooleanSetting(
        "scale_status_bars",
        "Ph\u00f3ng To Thanh M\u00e1u/Gi\u00e1p/XP",
        "\u0110\u1ed3ng b\u1ed9 k\u00edch c\u1ee1 m\u00e1u, gi\u00e1p, th\u1ee9c \u0103n & XP theo Thanh c\u00f4ng c\u1ee5",
        true
    ));

    public GuiScaleModule() {
        super(
            "ui_scale",
            "Ph\u00f3ng To Giao Di\u1ec7n",
            "Ph\u00f3ng to Menu (+25%), Thanh c\u00f4ng c\u1ee5 (+50%), T\u00fai \u0111\u1ed3 (+50%) & C\u1eeda h\u00e0ng (+50%).",
            Category.UI,
            true
        );
    }

    public float getHotbarScale() {
        return isEnabled() ? hotbarScale.getFloat() : 1.0f;
    }

    public float getChatScale() {
        return isEnabled() ? chatScale.getFloat() : 1.0f;
    }

    public static float getActiveChatScale() {
        GuiScaleModule mod = ModuleManager.get(GuiScaleModule.class);
        return mod != null ? mod.getChatScale() : 1.0f;
    }

    public static boolean isScalableMenuScreen(GuiScreen screen) {
        return screen instanceof GuiIngameMenu
            || screen instanceof GuiMainMenu
            || screen instanceof GuiOptions
            || screen instanceof GuiScreenOptionsSounds
            || screen instanceof GuiCustomizeSkin
            || screen instanceof ScreenChatOptions
            || screen instanceof GuiGameOver
            || screen instanceof GuiDisconnected
            || screen instanceof GuiYesNo;
    }

    public float getScreenScale(GuiScreen screen) {
        if (!isEnabled() || screen == null) {
            return 1.0f;
        }
        if (screen instanceof GuiInventory || screen instanceof GuiContainerCreative) {
            return inventoryScale.getFloat();
        }
        if (screen instanceof GuiContainer) {
            return shopScale.getFloat();
        }
        if (isScalableMenuScreen(screen)) {
            return menuScale.getFloat();
        }
        return 1.0f;
    }

    public static float getActiveScreenScale(GuiScreen screen) {
        GuiScaleModule mod = ModuleManager.get(GuiScaleModule.class);
        return mod != null ? mod.getScreenScale(screen) : 1.0f;
    }

    public static float getActiveContainerScale(GuiScreen screen) {
        return getActiveScreenScale(screen);
    }

    public static int remapMouseX(GuiScreen screen, int rawMouseX) {
        if (screen == null) return rawMouseX;
        float scale = getActiveScreenScale(screen);
        if (Math.abs(scale - 1.0f) <= 0.005f) return rawMouseX;
        float cx = screen.width * 0.5f;
        return Math.round(cx + (rawMouseX - cx) / scale);
    }

    public static int remapMouseY(GuiScreen screen, int rawMouseY) {
        if (screen == null) return rawMouseY;
        float scale = getActiveScreenScale(screen);
        if (Math.abs(scale - 1.0f) <= 0.005f) return rawMouseY;
        float cy = screen.height * 0.5f;
        return Math.round(cy + (rawMouseY - cy) / scale);
    }
}
