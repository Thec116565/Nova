package com.novaclient.mixin;

import com.google.common.hash.Hashing;
import com.mojang.blaze3d.platform.NativeImage;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.pack.FolderPackEntry;
import com.novaclient.pack.PackFolderHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Mixin(PackSelectionScreen.class)
public abstract class MixinPackSelectionScreen extends Screen {
    @Shadow @Final private static Identifier DEFAULT_ICON;
    @Shadow private TransferableSelectionList availablePackList;
    @Shadow private EditBox search;
    @Shadow @Final private Map<String, Identifier> packIcons;

    protected MixinPackSelectionScreen(Component title) {
        super(title);
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "updateFilteredEntries", at = @At("RETURN"), require = 0)
    private void novaclient$applyFolderView(String query, CallbackInfo ci) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod == null || !mod.isEnabled() || !mod.folderBrowser.isEnabled()) return;
        if (availablePackList == null) return;
        if (query != null && !query.trim().isEmpty()) return;

        Path current = PackFolderHelper.getCurrentFolder();
        List<TransferableSelectionList.Entry> children = ((AccessorAbstractSelectionList) (Object) availablePackList).novaclient$getChildren();
        List<TransferableSelectionList.Entry> currentPacks = new ArrayList<>(children);

        children.clear();
        PackSelectionScreen self = (PackSelectionScreen) (Object) this;

        if (!PackFolderHelper.isAtRoot()) {
            children.add(new FolderPackEntry(availablePackList, self, current.getParent(), true, 0));
        }
        for (Path sub : PackFolderHelper.listSubfoldersIn(current)) {
            children.add(new FolderPackEntry(availablePackList, self, sub, false, PackFolderHelper.countPacksInside(sub)));
        }
        for (TransferableSelectionList.Entry entry : currentPacks) {
            if (entry instanceof FolderPackEntry) continue;
            if (PackFolderHelper.isPackInFolder(entry.getPackId(), current)) {
                children.add(entry);
            }
        }
        availablePackList.setScrollAmount(0.0);
    }

    @Inject(method = "loadPackIcon", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$safeDownscaledPackIcon(TextureManager textureManager, Pack pack, CallbackInfoReturnable<Identifier> cir) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod == null || !mod.isEnabled() || !mod.antiOomReload.isEnabled()) return;

        try (PackResources resources = pack.open()) {
            IoSupplier<InputStream> iconSupplier = resources.getRootResource("pack.png");
            if (iconSupplier == null) {
                cir.setReturnValue(DEFAULT_ICON);
                return;
            }
            String id = pack.getId();
            Identifier texId = Identifier.withDefaultNamespace(
                "pack/" + Util.sanitizeName(id, Identifier::validPathChar) + "/" + Hashing.sha1().hashUnencodedChars(id) + "/icon"
            );
            try (InputStream is = iconSupplier.get()) {
                NativeImage img = NativeImage.read(is);
                img = PackFolderHelper.downscaleIconIfLarge(img);
                textureManager.register(texId, new DynamicTexture(() -> "novaclient_pack_" + id, img));
                cir.setReturnValue(texId);
                return;
            }
        } catch (Throwable t) {
            cir.setReturnValue(DEFAULT_ICON);
        }
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void novaclient$drawCurrentFolder(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod == null || !mod.isEnabled() || !mod.folderBrowser.isEnabled()) return;
        String path = PackFolderHelper.getRelativeDisplay();
        g.text(this.font, "\u00a7b" + path, 10, 10, 0xFFFFFFFF, true);
    }

    @Inject(method = "onClose", at = @At("RETURN"), require = 0)
    private void novaclient$releasePackIconsOnClose(CallbackInfo ci) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod == null || !mod.isEnabled() || !mod.antiOomReload.isEnabled()) return;
        if (this.minecraft != null && packIcons != null && !packIcons.isEmpty()) {
            TextureManager tm = this.minecraft.getTextureManager();
            for (Identifier id : packIcons.values()) {
                if (id != null && !id.equals(DEFAULT_ICON)) {
                    tm.release(id);
                }
            }
            packIcons.clear();
        }
    }
}
