package com.novaclient.mixin;

import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PackSelectionScreen.class)
public interface AccessorPackSelectionScreen {
    @Invoker("populateLists")
    void invokePopulateLists(PackSelectionModel.EntryBase entry);
}
