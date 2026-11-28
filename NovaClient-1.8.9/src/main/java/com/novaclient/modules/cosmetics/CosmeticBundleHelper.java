package com.novaclient.modules.cosmetics;

import com.novaclient.core.ConfigManager;
import com.novaclient.core.ModuleManager;

/**
 * One-click Lunar Client & Nova Flagship 12-Theme 3D Cosmetic Collections.
 */
public final class CosmeticBundleHelper {
    public enum Bundle {
        DRAGON_RIDER("Long V\u01b0\u01a1ng"),
        NEBULA_GALAXY("Tinh V\u00e2n"),
        SAKURA_EMPEROR("Sakura"),
        ICE_KING("B\u0103ng V\u01b0\u01a1ng"),
        BLOOD_MOON("Huy\u1ebft Nguy\u1ec7t"),
        BUTTERFLY_FAIRY("H\u1ed3 \u0110i\u1ec7p"),
        FIRE_DRAGON("H\u1ecfa Long"),
        ICE_DRAGON("R\u1ed3ng B\u0103ng"),
        KITSUNE_SAKURA("C\u1eedu V\u0129 H\u1ed3"),
        SHADOW("T\u1eed Th\u1ea7n"),
        ANGEL_ROYAL("Thi\u00ean S\u1ee9"),
        CYBER_MECHA("Mecha"),
        CLEAR("T\u1eaft");

        private final String label;
        Bundle(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    private CosmeticBundleHelper() {}

    public static void apply(Bundle bundle) {
        WingsCosmeticModule wings = ModuleManager.get(WingsCosmeticModule.class);
        CapeCosmeticModule cape = ModuleManager.get(CapeCosmeticModule.class);
        BodywearCosmeticModule body = ModuleManager.get(BodywearCosmeticModule.class);
        HeadgearCosmeticModule head = ModuleManager.get(HeadgearCosmeticModule.class);
        PetCosmeticModule pet = ModuleManager.get(PetCosmeticModule.class);
        AuraCosmeticModule aura = ModuleManager.get(AuraCosmeticModule.class);
        HaloCosmeticModule halo = ModuleManager.get(HaloCosmeticModule.class);

        wings.setEnabled(false);
        cape.setEnabled(false);
        body.setEnabled(false);
        head.setEnabled(false);
        pet.setEnabled(false);
        aura.setEnabled(false);
        halo.setEnabled(false);

        if (bundle == Bundle.DRAGON_RIDER) {
            wings.setEnabled(true); wings.style.setValue("Thanh Long Chi D\u1ef1c"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("M\u0169 L\u01b0\u1ee1ng Long"); head.color.setValue(0xFF19A7CE); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("Th\u1ea7n Binh Long V\u01b0\u01a1ng"); body.color.setValue(0xFF19A7CE); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("Ti\u1ec3u Thanh Long"); pet.color.setValue(0xFF19A7CE); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("Long V\u01b0\u01a1ng Ph\u00e1p Tr\u1eadn"); aura.color.setValue(0xFF76F7FF); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("Long B\u00e0o H\u1ea3i Tri\u1ec1u"); cape.primaryColor.setValue(0xFF0B4F6C); cape.secondaryColor.setValue(0xFFF4B41A); cape.chroma.setValue(false);
        } else if (bundle == Bundle.NEBULA_GALAXY) {
            wings.setEnabled(true); wings.style.setValue("Tinh V\u00e2n Ng\u00e2n H\u00e0"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("V\u01b0\u01a1ng Mi\u1ec7n Tinh V\u00e2n"); head.color.setValue(0xFFA855F7); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("\u0110u\u00f4i Tinh V\u00e2n"); body.color.setValue(0xFF8B5CF6); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("C\u00e1o Ng\u00e2n H\u00e0"); pet.color.setValue(0xFF38BDF8); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("Tinh V\u00e2n Xo\u1eafn \u1ed0c"); aura.color.setValue(0xFFC084FC); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("Tinh V\u00e2n V\u0169 Tr\u1ee5"); cape.primaryColor.setValue(0xFF3B0764); cape.secondaryColor.setValue(0xFF0EA5E9); cape.chroma.setValue(false);
            halo.setEnabled(true); halo.style.setValue("V\u00f2ng Sao"); halo.color.setValue(0xFF38BDF8);
        } else if (bundle == Bundle.SAKURA_EMPEROR) {
            wings.setEnabled(true); wings.style.setValue("Anh \u0110\u00e0o Sakura"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("M\u1eb7t N\u1ea1 Anh \u0110\u00e0o"); head.color.setValue(0xFFF472B6); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("Song Ki\u1ebfm Anh \u0110\u00e0o"); body.color.setValue(0xFFF472B6); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("Tinh Linh Sakura"); pet.color.setValue(0xFFF9A8D4); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("Hoa Anh \u0110\u00e0o"); aura.color.setValue(0xFFF472B6); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("Anh \u0110\u00e0o Huy\u1ec1n V\u0169"); cape.primaryColor.setValue(0xFF831843); cape.secondaryColor.setValue(0xFFFBCFE8); cape.chroma.setValue(false);
        } else if (bundle == Bundle.ICE_KING) {
            wings.setEnabled(true); wings.style.setValue("H\u00e0n B\u0103ng \u0110\u1ebf V\u01b0\u01a1ng"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("V\u01b0\u01a1ng Mi\u1ec7n B\u0103ng V\u01b0\u01a1ng"); head.color.setValue(0xFF38BDF8); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("\u0110\u1ea1i Ki\u1ebfm B\u0103ng Gi\u00e1"); body.color.setValue(0xFF38BDF8); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("B\u0103ng Long Con"); pet.color.setValue(0xFF7DD3FC); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("B\u0103ng C\u1ef1c Quang"); aura.color.setValue(0xFF38BDF8); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("H\u00e0n B\u0103ng C\u1ef1c Quang"); cape.primaryColor.setValue(0xFF0C4A6E); cape.secondaryColor.setValue(0xFF7DD3FC); cape.chroma.setValue(false);
        } else if (bundle == Bundle.BLOOD_MOON) {
            wings.setEnabled(true); wings.style.setValue("Huy\u1ebft Nguy\u1ec7t \u00c1c Ma"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("S\u1eebng Huy\u1ebft Nguy\u1ec7t"); head.color.setValue(0xFFEF4444); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("Song \u0110ao Huy\u1ebft Nguy\u1ec7t"); body.color.setValue(0xFFDC2626); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("D\u01a1i Huy\u1ebft Nguy\u1ec7t"); pet.color.setValue(0xFFEF4444); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("Huy\u1ebft Nguy\u1ec7t Tr\u1eadn"); aura.color.setValue(0xFFEF4444); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("Huy\u1ebft Nguy\u1ec7t T\u1eed Th\u1ea7n"); cape.primaryColor.setValue(0xFF450A0A); cape.secondaryColor.setValue(0xFFEF4444); cape.chroma.setValue(false);
        } else if (bundle == Bundle.BUTTERFLY_FAIRY) {
            wings.setEnabled(true); wings.style.setValue("H\u1ed3 \u0110i\u1ec7p Tinh Linh"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("Anten H\u1ed3 \u0110i\u1ec7p"); head.color.setValue(0xFF2DD4BF); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("Cung Tinh Linh"); body.color.setValue(0xFF2DD4BF); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("B\u01b0\u1edbm Tinh Linh"); pet.color.setValue(0xFFC084FC); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("V\u0169 \u0110i\u1ec7u H\u1ed3 \u0110i\u1ec7p"); aura.color.setValue(0xFF2DD4BF); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("H\u1ed3 \u0110i\u1ec7p Tinh Linh"); cape.primaryColor.setValue(0xFF115E59); cape.secondaryColor.setValue(0xFFC084FC); cape.chroma.setValue(false);
        } else if (bundle == Bundle.FIRE_DRAGON) {
            wings.setEnabled(true); wings.style.setValue("Th\u1ea7n Long"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("S\u1eebng Long V\u01b0\u01a1ng"); head.color.setValue(0xFFDC2626); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("\u0110u\u00f4i R\u1ed3ng 3D"); body.color.setValue(0xFFDC2626); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("R\u1ed3ng Con"); pet.color.setValue(0xFFDC2626); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("Long Kh\u00ed"); aura.color.setValue(0xFFEF4444); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("Long B\u00e0o"); cape.primaryColor.setValue(0xFF7F1D1D); cape.secondaryColor.setValue(0xFFFACC15); cape.chroma.setValue(false);
            halo.setEnabled(true); halo.style.setValue("V\u00f2ng Sao"); halo.color.setValue(0xFFFACC15);
        } else if (bundle == Bundle.ICE_DRAGON) {
            wings.setEnabled(true); wings.style.setValue("Pha L\u00ea"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("S\u1eebng Long V\u01b0\u01a1ng"); head.color.setValue(0xFF38BDF8); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("\u0110u\u00f4i R\u1ed3ng 3D"); body.color.setValue(0xFF0284C7); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("R\u1ed3ng Con"); pet.color.setValue(0xFF38BDF8); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("Long Kh\u00ed"); aura.color.setValue(0xFF38BDF8); aura.chroma.setValue(false);
        } else if (bundle == Bundle.KITSUNE_SAKURA) {
            wings.setEnabled(true); wings.style.setValue("Thi\u00ean Th\u1ea7n"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("Tai H\u1ed3 Ly"); head.color.setValue(0xFFF472B6); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("C\u1eedu V\u0129 3D"); body.color.setValue(0xFFF472B6); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("H\u1ed3 Ly Con"); pet.color.setValue(0xFFF472B6); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("Hoa Anh \u0110\u00e0o"); aura.color.setValue(0xFF38BDF8); aura.chroma.setValue(false);
        } else if (bundle == Bundle.SHADOW) {
            wings.setEnabled(true); wings.style.setValue("\u00c1c Qu\u1ef7"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("S\u1eebng \u00c1c Qu\u1ef7"); head.color.setValue(0xFFDC2626); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("L\u01b0\u1ee1i H\u00e1i T\u1eed Th\u1ea7n"); body.color.setValue(0xFFDC2626); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("H\u1ed3n Ma"); pet.color.setValue(0xFFEF4444); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("\u0110\u1ea7u L\u00e2u"); aura.color.setValue(0xFFEF4444); aura.chroma.setValue(false);
        } else if (bundle == Bundle.ANGEL_ROYAL) {
            wings.setEnabled(true); wings.style.setValue("Thi\u00ean Th\u1ea7n"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("V\u01b0\u01a1ng Mi\u1ec7n"); head.color.setValue(0xFFFACC15); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("Th\u00e1nh Ki\u1ebfm"); body.color.setValue(0xFFFACC15); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("Ti\u1ec3u Thi\u00ean Th\u1ea7n"); pet.color.setValue(0xFFFACC15); pet.chroma.setValue(false);
            halo.setEnabled(true); halo.style.setValue("V\u00f2ng K\u00e9p"); halo.color.setValue(0xFFFACC15);
            aura.setEnabled(true); aura.style.setValue("L\u1ea5p L\u00e1nh"); aura.color.setValue(0xFFFACC15); aura.chroma.setValue(false);
        } else if (bundle == Bundle.CYBER_MECHA) {
            wings.setEnabled(true); wings.style.setValue("ZickZack"); wings.color.setValue(0xFFFFFFFF); wings.chroma.setValue(false);
            head.setEnabled(true); head.style.setValue("K\u00ednh Cyber"); head.color.setValue(0xFF38BDF8); head.chroma.setValue(false);
            body.setEnabled(true); body.style.setValue("\u0110\u1ed9ng C\u01a1 Mecha"); body.color.setValue(0xFF38BDF8); body.chroma.setValue(false);
            pet.setEnabled(true); pet.style.setValue("Drone Cyber"); pet.color.setValue(0xFF38BDF8); pet.chroma.setValue(false);
            aura.setEnabled(true); aura.style.setValue("C\u1ea7u V\u1ed3ng"); aura.color.setValue(0xFF38BDF8); aura.chroma.setValue(false);
            cape.setEnabled(true); cape.style.setValue("Ng\u00e2n H\u00e0"); cape.primaryColor.setValue(0xFF0F172A); cape.secondaryColor.setValue(0xFF38BDF8); cape.chroma.setValue(false);
        }
        ConfigManager.save();
    }
}
