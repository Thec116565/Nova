package com.novaclient.mixin;

import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.awt.image.BufferedImage;
import java.io.File;

@Mixin(ResourcePackRepository.Entry.class)
public interface AccessorResourcePackEntry {
    @Accessor("resourcePackFile")
    File getResourcePackFile();

    @Accessor("texturePackIcon")
    BufferedImage getTexturePackIcon();

    @Accessor("texturePackIcon")
    void setTexturePackIcon(BufferedImage image);

    @Accessor("locationTexturePackIcon")
    ResourceLocation getLocationTexturePackIcon();

    @Accessor("locationTexturePackIcon")
    void setLocationTexturePackIcon(ResourceLocation location);
}
