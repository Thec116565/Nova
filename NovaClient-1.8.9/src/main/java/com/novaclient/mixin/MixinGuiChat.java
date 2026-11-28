package com.novaclient.mixin;

import com.novaclient.core.IChatLinePicker;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.visual.ChatTweaksModule;
import com.novaclient.modules.visual.CommandSuggestHelper;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiChat.class)
public abstract class MixinGuiChat extends GuiScreen {
    @Shadow protected GuiTextField inputField;
    @Unique private String novaclient$copyToast = "";
    @Unique private long novaclient$copyToastUntil = 0L;

    @Inject(method = "initGui", at = @At("RETURN"), require = 0)
    private void novaclient$onChatInit(CallbackInfo ci) {
        CommandSuggestHelper.onGuiOpened(this.mc, this.inputField);
    }

    @Inject(method = "onGuiClosed", at = @At("HEAD"), require = 0)
    private void novaclient$onChatClosed(CallbackInfo ci) {
        CommandSuggestHelper.onGuiClosed();
    }

    @Inject(method = "updateScreen", at = @At("RETURN"), require = 0)
    private void novaclient$onChatTick(CallbackInfo ci) {
        CommandSuggestHelper.onTick(this.mc, this.inputField);
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$onChatKeyHead(char typedChar, int keyCode, CallbackInfo ci) {
        if (CommandSuggestHelper.handleKeyPressed(this.mc, this.inputField, keyCode)) {
            ci.cancel();
        }
    }

    @Inject(method = "keyTyped", at = @At("RETURN"), require = 0)
    private void novaclient$onChatKeyReturn(char typedChar, int keyCode, CallbackInfo ci) {
        CommandSuggestHelper.onInputChanged(this.mc, this.inputField);
    }

    @Inject(method = "handleMouseInput", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$onChatMouseWheel(CallbackInfo ci) {
        if (CommandSuggestHelper.handleMouseWheel(this.width, this.height, Mouse.getEventX(), Mouse.getEventY(), Mouse.getEventDWheel())) {
            ci.cancel();
        }
    }

    @Inject(method = "drawScreen", at = @At("RETURN"), require = 0)
    private void novaclient$drawChatTabsAndToast(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod == null || !mod.isEnabled()) return;

        int barY = this.height - 28;
        int curX = 2;

        if (mod.chatTabs.isEnabled()) {
            for (ChatTweaksModule.ChatTab tab : ChatTweaksModule.ChatTab.values()) {
                boolean active = mod.getActiveTab() == tab;
                String lbl = tab.getLabel();
                int w = this.fontRendererObj.getStringWidth(lbl) + 10;
                boolean hov = RenderUtil.isHovered(mouseX, mouseY, curX, barY, w, 12);
                int bg = active ? 0xDD0284C7 : (hov ? 0xBB1E293B : 0x990F172A);
                RenderUtil.drawRoundedRect(curX, barY, w, 12, 3.0f, bg);
                this.fontRendererObj.drawStringWithShadow(lbl, curX + 5.0f, barY + 2.0f, active ? 0xFFFFFFFF : 0xFFCBD5E1);
                curX += w + 4;
            }
        }

        long now = System.currentTimeMillis();
        if (now < novaclient$copyToastUntil && !novaclient$copyToast.isEmpty()) {
            int tw = this.fontRendererObj.getStringWidth(novaclient$copyToast) + 12;
            RenderUtil.drawRoundedRect(curX + 4, barY, tw, 12, 3.0f, 0xDD065F46);
            this.fontRendererObj.drawStringWithShadow(novaclient$copyToast, curX + 10.0f, barY + 2.0f, 0xFF86EFAC);
        } else if (mod.clickToCopy.isEnabled()) {
            this.fontRendererObj.drawStringWithShadow("\u00a78[Ctrl+Click / Chu\u1ed9t Gi\u1eefa: Copy d\u00f2ng chat]", curX + 4.0f, barY + 2.0f, 0xFF64748B);
        }

        CommandSuggestHelper.drawSuggestions(this.mc, this.inputField, this.width, this.height, mouseX, mouseY);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$handleChatTabsAndCopy(int mouseX, int mouseY, int mouseButton, CallbackInfo ci) {
        if (mouseButton == 0 && CommandSuggestHelper.handleMouseClick(this.mc, this.inputField, mouseX, mouseY)) {
            ci.cancel();
            return;
        }
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod == null || !mod.isEnabled()) return;

        int barY = this.height - 28;
        int curX = 2;
        if (mouseButton == 0 && mod.chatTabs.isEnabled()) {
            for (ChatTweaksModule.ChatTab tab : ChatTweaksModule.ChatTab.values()) {
                int w = this.fontRendererObj.getStringWidth(tab.getLabel()) + 10;
                if (RenderUtil.isHovered(mouseX, mouseY, curX, barY, w, 12)) {
                    mod.setActiveTab(tab);
                    if (this.mc != null && this.mc.ingameGUI != null) {
                        this.mc.ingameGUI.getChatGUI().resetScroll();
                    }
                    ci.cancel();
                    return;
                }
                curX += w + 4;
            }
        }

        if (mod.clickToCopy.isEnabled() && (mouseButton == 2 || (mouseButton == 0 && GuiScreen.isCtrlKeyDown()))) {
            if (this.mc != null && this.mc.ingameGUI != null) {
                GuiNewChat chatGui = this.mc.ingameGUI.getChatGUI();
                if (chatGui instanceof IChatLinePicker) {
                    String picked = ((IChatLinePicker) chatGui).novaclient$getChatLineUnformattedAt(Mouse.getX(), Mouse.getY());
                    if (picked != null && !picked.isEmpty()) {
                        GuiScreen.setClipboardString(picked);
                        novaclient$copyToast = "\u2713 \u0110\u00e3 copy: " + (picked.length() > 34 ? picked.substring(0, 34) + "..." : picked);
                        novaclient$copyToastUntil = System.currentTimeMillis() + 3000L;
                        ci.cancel();
                    }
                }
            }
        }
    }
}
