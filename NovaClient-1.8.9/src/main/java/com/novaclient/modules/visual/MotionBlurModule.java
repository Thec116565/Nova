package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Shader;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.client.shader.ShaderUniform;
import net.minecraft.util.ResourceLocation;

import java.lang.reflect.Field;
import java.util.List;

/**
 * PolyBlur-inspired lightweight Motion Blur module using built-in phosphor post-shader
 * with dynamic intensity uniform updates, OptiFine FastRender safety guard, and
 * automatic F5 perspective-switch shader restoration.
 */
public class MotionBlurModule extends Module {
    private static final ResourceLocation PHOSPHOR_SHADER = new ResourceLocation("shaders/post/phosphor.json");
    private static Field listShadersField;
    private static Field ofFastRenderField;
    private static boolean reflectionResolved = false;

    public final Setting.SliderSetting amount = addSetting(
        new Setting.SliderSetting("amount", "C\u01b0\u1eddng \u0110\u1ed9 M\u1edd Chuy\u1ec3n \u0110\u1ed9ng", "M\u1ee9c \u0111\u1ed9 m\u01b0\u1ee3t PolyBlur khi lia t\u00e2m nhanh", 4.0, 1.0, 8.5, 0.5, "x"));

    private double lastAppliedAmount = -1.0;

    public MotionBlurModule() {
        super(
            "motion_blur",
            "Làm Mờ Chuyển Động (PolyBlur)",
            "Hiệu ứng làm mượt khung hình kiểu Lunar/PolyBlur không bị mất khi bấm F5 đổi góc nhìn.",
            Category.VISUAL,
            false
        );
    }

    private static void ensureReflection() {
        if (reflectionResolved) return;
        reflectionResolved = true;
        for (String fname : new String[] { "listShaders", "field_148031_d" }) {
            try {
                Field f = ShaderGroup.class.getDeclaredField(fname);
                f.setAccessible(true);
                listShadersField = f;
                break;
            } catch (Throwable ignored) {}
        }
        try {
            Field fr = net.minecraft.client.settings.GameSettings.class.getDeclaredField("ofFastRender");
            fr.setAccessible(true);
            ofFastRenderField = fr;
        } catch (Throwable ignored) {}
    }

    private boolean isFastRenderActive(Minecraft mc) {
        ensureReflection();
        if (ofFastRenderField != null && mc.gameSettings != null) {
            try {
                return ofFastRenderField.getBoolean(mc.gameSettings);
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public void syncShader(Minecraft mc) {
        if (mc == null || mc.entityRenderer == null) return;
        if (!isEnabled() || mc.theWorld == null || mc.currentScreen != null || !OpenGlHelper.shadersSupported || isFastRenderActive(mc)) {
            ShaderGroup cur = mc.entityRenderer.getShaderGroup();
            if (cur != null && PHOSPHOR_SHADER.toString().equals(cur.getShaderGroupName())) {
                mc.entityRenderer.stopUseShader();
            }
            lastAppliedAmount = -1.0;
            return;
        }

        ShaderGroup cur = mc.entityRenderer.getShaderGroup();
        boolean isPhosphor = cur != null && PHOSPHOR_SHADER.toString().equals(cur.getShaderGroupName());
        if (!isPhosphor) {
            if (cur != null) {
                return; // Respect vanilla creeper/enderman spectator shader if active
            }
            try {
                mc.entityRenderer.loadShader(PHOSPHOR_SHADER);
                cur = mc.entityRenderer.getShaderGroup();
                lastAppliedAmount = -1.0;
            } catch (Throwable t) {
                return;
            }
        }

        double val = amount.getValue();
        if (cur != null && Math.abs(val - lastAppliedAmount) > 0.01) {
            applyPhosphorUniform(cur, val);
            lastAppliedAmount = val;
        }
    }

    @SuppressWarnings("unchecked")
    private static void applyPhosphorUniform(ShaderGroup group, double sliderVal) {
        ensureReflection();
        if (listShadersField == null) return;
        // Map 1.0..8.5 -> retain factor 0.58..0.88 (previous frame blend weight)
        float retain = (float) Math.max(0.50, Math.min(0.90, 0.54 + sliderVal * 0.04));
        try {
            List<Shader> shaders = (List<Shader>) listShadersField.get(group);
            if (shaders == null) return;
            for (Shader s : shaders) {
                ShaderUniform u = s.getShaderManager().getShaderUniform("Phosphor");
                if (u != null) {
                    u.set(retain, retain, retain);
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onClientTick() {
        syncShader(Minecraft.getMinecraft());
    }

    @Override
    public void onDisable() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.entityRenderer != null) {
            ShaderGroup cur = mc.entityRenderer.getShaderGroup();
            if (cur != null && PHOSPHOR_SHADER.toString().equals(cur.getShaderGroupName())) {
                mc.entityRenderer.stopUseShader();
            }
        }
        lastAppliedAmount = -1.0;
    }
}
