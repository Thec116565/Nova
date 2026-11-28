package com.novaclient.mixin;

import com.google.common.base.Splitter;
import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import net.minecraft.client.resources.AbstractResourcePack;
import net.minecraft.client.resources.FileResourcePack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Prevents Java 8 ZipCoder MALFORMED crashes when opening older PvP resource packs
 * whose entry names use raw CP437 / Latin-1 bytes without the UTF-8 ZIP flag (bit 11).
 */
@Mixin(FileResourcePack.class)
public abstract class MixinFileResourcePack extends AbstractResourcePack {
    @Shadow @Final public static Splitter entryNameSplitter;
    @Shadow private ZipFile resourcePackZipFile;

    @Unique private boolean novaclient$zipValidated = false;

    public MixinFileResourcePack(File resourcePackFileIn) {
        super(resourcePackFileIn);
    }

    @Unique
    private ZipFile novaclient$openValidatedZip() {
        if (this.resourcePackZipFile != null && novaclient$zipValidated) {
            return this.resourcePackZipFile;
        }

        if (this.resourcePackZipFile != null) {
            try {
                Enumeration<? extends ZipEntry> test = this.resourcePackZipFile.entries();
                while (test.hasMoreElements()) {
                    test.nextElement();
                }
                novaclient$zipValidated = true;
                return this.resourcePackZipFile;
            } catch (IllegalArgumentException malformed) {
                try {
                    this.resourcePackZipFile.close();
                } catch (IOException ignored) {}
                this.resourcePackZipFile = null;
            }
        }

        IOException lastIo = null;
        Charset[] charsets = new Charset[] {
            null,
            Charset.forName("IBM437"),
            Charset.forName("ISO-8859-1")
        };
        for (Charset cs : charsets) {
            ZipFile candidate = null;
            try {
                candidate = (cs == null)
                    ? new ZipFile(this.resourcePackFile)
                    : new ZipFile(this.resourcePackFile, cs);
                Enumeration<? extends ZipEntry> en = candidate.entries();
                while (en.hasMoreElements()) {
                    en.nextElement();
                }
                this.resourcePackZipFile = candidate;
                this.novaclient$zipValidated = true;
                return candidate;
            } catch (IllegalArgumentException malformed) {
                if (candidate != null) {
                    try { candidate.close(); } catch (IOException ignored) {}
                }
            } catch (IOException ioe) {
                if (candidate != null) {
                    try { candidate.close(); } catch (IOException ignored) {}
                }
                lastIo = ioe;
                break;
            }
        }

        if (lastIo != null) {
            novaclient$sneakyThrow(lastIo);
        }
        novaclient$sneakyThrow(new IOException("Unable to decode resource pack ZIP entries: " + this.resourcePackFile));
        return null;
    }

    @Unique
    @SuppressWarnings("unchecked")
    private static <E extends Throwable> RuntimeException novaclient$sneakyThrow(Throwable e) throws E {
        throw (E) e;
    }

    @Inject(method = "getResourcePackZipFile", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$safeZipFile(CallbackInfoReturnable<ZipFile> cir) {
        cir.setReturnValue(novaclient$openValidatedZip());
    }

    @Inject(method = "close", at = @At("HEAD"), require = 0)
    private void novaclient$resetValidatedOnClose(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        this.novaclient$zipValidated = false;
    }

    @Inject(method = "getResourceDomains", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$safeResourceDomains(CallbackInfoReturnable<Set<String>> cir) {
        try {
            ZipFile zipFile = novaclient$openValidatedZip();
            Enumeration<? extends ZipEntry> enumeration = zipFile.entries();
            Set<String> set = Sets.newHashSet();
            while (enumeration.hasMoreElements()) {
                ZipEntry entry = enumeration.nextElement();
                String name = entry.getName();
                if (name.startsWith("assets/")) {
                    List<String> list = Lists.newArrayList(entryNameSplitter.split(name));
                    if (list.size() > 1) {
                        String domain = list.get(1);
                        if (!domain.equals(domain.toLowerCase())) {
                            this.logNameNotLowercase(domain);
                        } else {
                            set.add(domain);
                        }
                    }
                }
            }
            cir.setReturnValue(set);
        } catch (Throwable ignored) {
            cir.setReturnValue(Collections.<String>emptySet());
        }
    }
}
