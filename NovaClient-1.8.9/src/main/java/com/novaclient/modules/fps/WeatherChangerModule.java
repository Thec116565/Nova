package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Client-side weather override. Clear weather skips rain/snow rendering for better FPS.
 */
public class WeatherChangerModule extends Module {
    public final Setting.ModeSetting mode = addSetting(
        new Setting.ModeSetting("weather_mode", "Th\u1eddi ti\u1ebft", "Ch\u1ecdn th\u1eddi ti\u1ebft hi\u1ec3n th\u1ecb ph\u00eda client", "Quang \u0110\u00e3ng", "Quang \u0110\u00e3ng", "M\u01b0a", "S\u1ea5m Ch\u1edbp"));

    public WeatherChangerModule() {
        super("weather_changer", "\u0110\u1ed5i Th\u1eddi Ti\u1ebft (T\u1eaft M\u01b0a)", "T\u1eaft m\u01b0a ph\u00eda client \u0111\u1ec3 t\u0103ng FPS v\u00e0 nh\u00ecn s\u00e1ng h\u01a1n.", Category.FPS_BOOST, true);
    }

    public boolean isClearWeather() {
        String m = mode.getValue();
        return "Quang \u0110\u00e3ng".equals(m) || "Clear".equals(m);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || mc.theWorld == null) return;
        String m = mode.getValue();
        if ("Quang \u0110\u00e3ng".equals(m) || "Clear".equals(m)) {
            if (mc.theWorld.rainingStrength > 0.0f) mc.theWorld.setRainStrength(0.0f);
            if (mc.theWorld.thunderingStrength > 0.0f) mc.theWorld.setThunderStrength(0.0f);
        } else if ("M\u01b0a".equals(m) || "Rain".equals(m)) {
            mc.theWorld.setRainStrength(1.0f);
            mc.theWorld.setThunderStrength(0.0f);
        } else if ("S\u1ea5m Ch\u1edbp".equals(m) || "Thunder".equals(m)) {
            mc.theWorld.setRainStrength(1.0f);
            mc.theWorld.setThunderStrength(1.0f);
        }
    }
}
