package com.novaclient.mixin;

import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Compatibility guard that yields NovaClient mixins targeting classes
 * overwritten/redirected by FDPClient / LiquidBounce coremods.
 */
public class NovaMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> FDP_CONFLICTING_MIXINS = new HashSet<>(Arrays.asList(
        "com.novaclient.mixin.MixinItemRenderer",
        "com.novaclient.mixin.MixinEntityRenderer",
        "com.novaclient.mixin.MixinGuiNewChat",
        "com.novaclient.mixin.MixinEffectRenderer",
        "com.novaclient.mixin.MixinGuiChat",
        "com.novaclient.mixin.MixinResourcePackRepository"
    ));

    private boolean hasLiquidBounceOrFdp;

    @Override
    public void onLoad(String mixinPackage) {
        ClassLoader cl = NovaMixinPlugin.class.getClassLoader();
        if (cl == null) {
            cl = Thread.currentThread().getContextClassLoader();
        }
        if (cl != null) {
            hasLiquidBounceOrFdp =
                cl.getResource("net/ccbluex/liquidbounce/injection/forge/MixinLoader.class") != null
                    || cl.getResource("fdpclient.forge.mixins.json") != null
                    || cl.getResource("liquidbounce.forge.mixins.json") != null;
        }
        if (hasLiquidBounceOrFdp) {
            System.out.println("[NovaClient] Detected FDPClient/LiquidBounce — enabling Mixin coexistence mode.");
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (hasLiquidBounceOrFdp && FDP_CONFLICTING_MIXINS.contains(mixinClassName)) {
            System.out.println("[NovaClient] Detected FDPClient/LiquidBounce — skipping conflicting mixin: " + mixinClassName);
            return false;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
