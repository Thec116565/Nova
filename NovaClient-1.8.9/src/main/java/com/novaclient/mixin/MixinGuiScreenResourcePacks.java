package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.pack.FolderPackListEntry;
import com.novaclient.pack.IFolderPackScreen;
import com.novaclient.pack.PackFolderHelper;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiResourcePackAvailable;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.ResourcePackListEntry;
import net.minecraft.client.resources.ResourcePackListEntryFound;
import net.minecraft.client.resources.ResourcePackRepository;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Mixin(GuiScreenResourcePacks.class)
public abstract class MixinGuiScreenResourcePacks extends GuiScreen implements IFolderPackScreen {
    @Shadow private List<ResourcePackListEntry> availableResourcePacks;
    @Shadow private List<ResourcePackListEntry> selectedResourcePacks;
    @Shadow private GuiResourcePackAvailable availableResourcePacksList;

    @Unique private final List<ResourcePackListEntry> novaclient$allAvailable = new ArrayList<>();
    @Unique private GuiTextField novaclient$searchField;

    @Inject(method = "initGui", at = @At("RETURN"))
    private void novaclient$initFolderPacks(CallbackInfo ci) {
        Keyboard.enableRepeatEvents(true);
        novaclient$searchField = new GuiTextField(991, this.fontRendererObj, this.width / 2 - 204, 12, 126, 16);
        novaclient$searchField.setMaxStringLength(48);

        novaclient$allAvailable.clear();
        if (availableResourcePacks != null) {
            novaclient$allAvailable.addAll(availableResourcePacks);
        }
        novaclient$refreshFolderView();
    }

    @Override
    public void novaclient$refreshFolderView() {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod == null || !mod.isEnabled() || !mod.folderBrowser.isEnabled() || !PackFolderHelper.shouldUseBuiltinFolderBrowser()) return;
        if (availableResourcePacks == null) return;

        // Sync any items moved out of selectedResourcePacks back into allAvailable
        for (ResourcePackListEntry entry : availableResourcePacks) {
            if (entry instanceof ResourcePackListEntryFound && !novaclient$allAvailable.contains(entry)) {
                novaclient$allAvailable.add(entry);
            }
        }
        novaclient$allAvailable.removeAll(selectedResourcePacks);

        availableResourcePacks.clear();
        String query = novaclient$searchField != null ? novaclient$searchField.getText().trim().toLowerCase(Locale.ROOT) : "";
        GuiScreenResourcePacks self = (GuiScreenResourcePacks) (Object) this;

        if (!query.isEmpty()) {
            for (ResourcePackListEntry entry : novaclient$allAvailable) {
                if (entry instanceof ResourcePackListEntryFound) {
                    ResourcePackRepository.Entry repo = ((ResourcePackListEntryFound) entry).func_148318_i();
                    if (repo != null && repo.getResourcePackName().toLowerCase(Locale.ROOT).contains(query)) {
                        availableResourcePacks.add(entry);
                    }
                }
            }
        } else {
            File current = PackFolderHelper.getCurrentFolder();
            if (!PackFolderHelper.isAtRoot()) {
                File parent = current.getParentFile();
                availableResourcePacks.add(new FolderPackListEntry(self, parent, true, 0));
            }
            for (File sub : PackFolderHelper.listSubfoldersIn(current)) {
                availableResourcePacks.add(new FolderPackListEntry(self, sub, false, PackFolderHelper.countPacksInside(sub)));
            }
            for (ResourcePackListEntry entry : novaclient$allAvailable) {
                if (PackFolderHelper.isEntryInFolder(entry, current)) {
                    availableResourcePacks.add(entry);
                }
            }
        }

        if (availableResourcePacksList != null) {
            availableResourcePacksList.scrollBy(-100000);
        }
    }

    @Inject(method = "drawScreen", at = @At("RETURN"))
    private void novaclient$drawSearchAndPath(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod == null || !mod.isEnabled() || !mod.folderBrowser.isEnabled() || !PackFolderHelper.shouldUseBuiltinFolderBrowser()) return;

        if (novaclient$searchField != null) {
            novaclient$searchField.drawTextBox();
            if (novaclient$searchField.getText().isEmpty() && !novaclient$searchField.isFocused()) {
                this.fontRendererObj.drawString("T\u00ecm pack...", novaclient$searchField.xPosition + 4, novaclient$searchField.yPosition + 4, 0xFF8899AA);
            }
        }

        String path = PackFolderHelper.getRelativePathDisplay();
        RenderUtil.drawRoundedRect(this.width / 2 + 4, 14, 200, 14, 3.0f, 0x880D1017);
        this.fontRendererObj.drawString(this.fontRendererObj.trimStringToWidth("\u00a7b" + path, 192), this.width / 2 + 8, 17, 0xFFFFFFFF);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void novaclient$clickSearch(int mouseX, int mouseY, int mouseButton, CallbackInfo ci) {
        if (novaclient$searchField != null) {
            novaclient$searchField.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (novaclient$searchField != null && novaclient$searchField.textboxKeyTyped(typedChar, keyCode)) {
            novaclient$refreshFolderView();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), require = 0)
    private void novaclient$trackExplicitPackCommit(GuiButton button, CallbackInfo ci) {
        if (button != null && button.id == 1 && selectedResourcePacks != null) {
            List<String> chosen = new ArrayList<>();
            for (ResourcePackListEntry entry : selectedResourcePacks) {
                if (entry instanceof ResourcePackListEntryFound) {
                    ResourcePackRepository.Entry repo = ((ResourcePackListEntryFound) entry).func_148318_i();
                    if (repo != null) {
                        chosen.add(repo.getResourcePackName());
                    }
                }
            }
            if (chosen.isEmpty()) {
                PackFolderHelper.recordExplicitPackClear();
            } else {
                PackFolderHelper.recordActivePacksIfNonEmpty(chosen);
            }
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.antiOomReload.isEnabled() && this.mc != null && this.mc.getTextureManager() != null) {
            List<ResourcePackListEntry> cleanupTargets = new ArrayList<>(novaclient$allAvailable);
            if (availableResourcePacks != null) {
                for (ResourcePackListEntry entry : availableResourcePacks) {
                    if (!cleanupTargets.contains(entry)) {
                        cleanupTargets.add(entry);
                    }
                }
            }
            for (ResourcePackListEntry entry : cleanupTargets) {
                if (entry instanceof ResourcePackListEntryFound && !selectedResourcePacks.contains(entry)) {
                    ResourcePackRepository.Entry repo = ((ResourcePackListEntryFound) entry).func_148318_i();
                    if (repo != null) {
                        PackFolderHelper.releasePackIconTexture(this.mc, repo);
                    }
                }
            }
        }
        super.onGuiClosed();
    }
}
