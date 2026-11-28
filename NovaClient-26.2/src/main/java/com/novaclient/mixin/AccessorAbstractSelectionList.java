package com.novaclient.mixin;

import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(AbstractSelectionList.class)
public interface AccessorAbstractSelectionList {
    @Accessor("children")
    List<TransferableSelectionList.Entry> novaclient$getChildren();
}
