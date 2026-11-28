package com.novaclient.mixin;

import net.minecraft.client.gui.GuiResourcePackAvailable;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.resources.ResourcePackListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(GuiScreenResourcePacks.class)
public interface AccessorGuiScreenResourcePacks {
    @Accessor("availableResourcePacks")
    List<ResourcePackListEntry> getAvailablePacks();

    @Accessor("selectedResourcePacks")
    List<ResourcePackListEntry> getSelectedPacks();

    @Accessor("availableResourcePacksList")
    GuiResourcePackAvailable getAvailablePacksList();
}
