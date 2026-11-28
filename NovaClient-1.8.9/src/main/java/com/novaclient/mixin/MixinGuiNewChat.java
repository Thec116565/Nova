package com.novaclient.mixin;

import com.novaclient.core.IChatLinePicker;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.ui.GuiScaleModule;
import com.novaclient.modules.visual.ChatHeadHelper;
import com.novaclient.modules.visual.ChatTweaksModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StringUtils;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(GuiNewChat.class)
public abstract class MixinGuiNewChat implements IChatLinePicker {
    @Shadow @Final private Minecraft mc;
    @Shadow @Final @Mutable private List<ChatLine> field_146253_i;
    @Shadow private int scrollPos;
    @Shadow private boolean isScrolled;

    @Shadow public abstract void deleteChatLine(int id);
    @Shadow public abstract void resetScroll();
    @Shadow public abstract boolean getChatOpen();
    @Shadow public abstract float getChatScale();
    @Shadow public abstract int getLineCount();
    @Shadow private void setChatLine(IChatComponent chatComponent, int chatLineId, int updateCounter, boolean displayOnly) {}

    @Inject(method = "getChatScale", at = @At("RETURN"), cancellable = true, require = 0)
    private void novaclient$scaleChatText(CallbackInfoReturnable<Float> cir) {
        float factor = GuiScaleModule.getActiveChatScale();
        if (Math.abs(factor - 1.0f) > 0.005f) {
            cir.setReturnValue(cir.getReturnValueF() * factor);
        }
    }

    @Unique private static final int NOVACLIENT_COMPACT_ID_BASE = 0x5A7C0000;
    @Unique private String novaclient$lastMsg = "";
    @Unique private int novaclient$repeatCount = 1;
    @Unique private int novaclient$lastCompactId = 0;
    @Unique private int novaclient$rollingCompactSeq = 0;
    @Unique private List<ChatLine> novaclient$savedDrawnLines = null;

    @Inject(method = "clearChatMessages", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$preserveHistoryOnLobbySwitch(CallbackInfo ci) {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod != null && mod.isEnabled() && mod.infiniteHistory.isEnabled()) {
            this.resetScroll();
            this.novaclient$lastMsg = "";
            this.novaclient$repeatCount = 1;
            this.novaclient$lastCompactId = 0;
            ci.cancel();
        }
    }

    @ModifyConstant(method = "setChatLine", constant = @Constant(intValue = 100), require = 0)
    private int novaclient$expandChatHistoryLimit(int originalLimit) {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod != null && mod.isEnabled() && mod.infiniteHistory.isEnabled()) {
            return 1000;
        }
        return originalLimit;
    }

    @Inject(method = "drawChat", at = @At("HEAD"), require = 0)
    private void novaclient$filterLinesOnDrawStart(int updateCounter, CallbackInfo ci) {
        novaclient$savedDrawnLines = null;
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod != null && mod.isEnabled() && mod.chatTabs.isEnabled() && mod.getActiveTab() != ChatTweaksModule.ChatTab.ALL) {
            List<ChatLine> filtered = new ArrayList<>();
            for (ChatLine line : this.field_146253_i) {
                if (line != null && line.getChatComponent() != null) {
                    if (mod.matchesActiveTab(line.getChatComponent().getFormattedText())) {
                        filtered.add(line);
                    }
                }
            }
            int maxFilteredScroll = Math.max(0, filtered.size() - this.getLineCount());
            if (this.scrollPos > maxFilteredScroll) {
                this.scrollPos = maxFilteredScroll;
                if (this.scrollPos <= 0) {
                    this.isScrolled = false;
                }
            }
            novaclient$savedDrawnLines = this.field_146253_i;
            this.field_146253_i = filtered;
        }
    }

    @Inject(method = "drawChat", at = @At("RETURN"), require = 0)
    private void novaclient$restoreLinesOnDrawEnd(int updateCounter, CallbackInfo ci) {
        if (novaclient$savedDrawnLines != null) {
            this.field_146253_i = novaclient$savedDrawnLines;
            novaclient$savedDrawnLines = null;
        }
    }

    @Redirect(method = "drawChat", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiNewChat;drawRect(IIIII)V"), require = 0)
    private void novaclient$clearChatBg(int left, int top, int right, int bottom, int color) {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        int rectWidth = Math.abs(right - left);
        if (mod != null && mod.isEnabled() && rectWidth > 4) {
            if (mod.clearBackground.isEnabled()) {
                return;
            }
            if (mod.showChatHeads.isEnabled() && right > left + 12) {
                right += 10;
            }
        }
        net.minecraft.client.gui.Gui.drawRect(left, top, right, bottom, color);
    }

    @Redirect(
        method = "drawChat",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;drawStringWithShadow(Ljava/lang/String;FFI)I"),
        require = 0
    )
    private int novaclient$drawChatLineWithHead(FontRenderer fontRenderer, String text, float x, float y, int color) {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod != null && mod.isEnabled() && mod.showChatHeads.isEnabled()) {
            ResourceLocation skin = ChatHeadHelper.resolveSenderSkin(text);
            if (skin != null) {
                int alpha = (color >>> 24) & 0xFF;
                ChatHeadHelper.drawChatHead(skin, (int) x, (int) y, alpha);
                return fontRenderer.drawStringWithShadow(text, x + 10.0f, y, color);
            }
        }
        return fontRenderer.drawStringWithShadow(text, x, y, color);
    }

    @Redirect(
        method = "printChatMessageWithOptionalDeletion",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiNewChat;setChatLine(Lnet/minecraft/util/IChatComponent;IIZ)V"),
        require = 0
    )
    private void novaclient$safeCompactSetChatLine(
        GuiNewChat instance,
        IChatComponent chatComponent,
        int chatLineId,
        int updateCounter,
        boolean displayOnly
    ) {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod == null || !mod.isEnabled() || !mod.compactChat.isEnabled() || chatLineId != 0) {
            if (chatLineId == 0) {
                this.novaclient$lastMsg = "";
                this.novaclient$repeatCount = 1;
                this.novaclient$lastCompactId = 0;
            }
            this.setChatLine(chatComponent, chatLineId, updateCounter, displayOnly);
            return;
        }

        String raw = StringUtils.stripControlCodes(chatComponent.getUnformattedText()).trim();
        if (raw.isEmpty()) {
            // Blank separator lines should never trigger deleteChatLine or [x2] merging
            this.setChatLine(chatComponent, 0, updateCounter, displayOnly);
            return;
        }

        this.novaclient$rollingCompactSeq = (this.novaclient$rollingCompactSeq + 1) & 0xFFFF;
        if (this.novaclient$rollingCompactSeq == 0) {
            this.novaclient$rollingCompactSeq = 1;
        }
        int uniqueId = NOVACLIENT_COMPACT_ID_BASE | this.novaclient$rollingCompactSeq;

        if (raw.equals(this.novaclient$lastMsg) && this.novaclient$lastCompactId != 0) {
            this.novaclient$repeatCount++;
            this.deleteChatLine(this.novaclient$lastCompactId);
            chatComponent.appendSibling(new ChatComponentText(" \u00a77[x" + this.novaclient$repeatCount + "]"));
        } else {
            this.novaclient$lastMsg = raw;
            this.novaclient$repeatCount = 1;
        }
        this.novaclient$lastCompactId = uniqueId;
        this.setChatLine(chatComponent, uniqueId, updateCounter, displayOnly);
    }

    @Override
    public String novaclient$getChatLineUnformattedAt(int mouseX, int mouseY) {
        if (!getChatOpen() || this.mc == null) return null;
        ScaledResolution sr = new ScaledResolution(this.mc);
        int factor = sr.getScaleFactor();
        float scale = getChatScale();
        int relX = MathHelper.floor_float((float) (mouseX / factor - 3) / scale);
        int relY = MathHelper.floor_float((float) (sr.getScaledHeight() - mouseY / factor - 27) / scale);
        if (relX < 0 || relY < 0) return null;

        List<ChatLine> source = this.field_146253_i;
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod != null && mod.isEnabled() && mod.chatTabs.isEnabled() && mod.getActiveTab() != ChatTweaksModule.ChatTab.ALL) {
            source = new ArrayList<>();
            for (ChatLine l : this.field_146253_i) {
                if (l != null && l.getChatComponent() != null && mod.matchesActiveTab(l.getChatComponent().getFormattedText())) {
                    source.add(l);
                }
            }
        }

        int maxLines = Math.min(getLineCount(), source.size());
        int lineIdx = relY / this.mc.fontRendererObj.FONT_HEIGHT + this.scrollPos;
        if (lineIdx >= 0 && lineIdx < source.size() && relY < this.mc.fontRendererObj.FONT_HEIGHT * maxLines + maxLines) {
            ChatLine cl = source.get(lineIdx);
            if (cl != null && cl.getChatComponent() != null) {
                return StringUtils.stripControlCodes(cl.getChatComponent().getUnformattedText()).trim();
            }
        }
        return null;
    }
}
