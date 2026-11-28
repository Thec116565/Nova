package com.novaclient.core;

import java.util.Arrays;
import java.util.List;

/**
 * Base class for module configuration settings.
 */
public abstract class Setting<T> {
    private final String key;
    private final String name;
    private final String description;
    protected T value;

    protected Setting(String key, String name, String description, T defaultValue) {
        this.key = key;
        this.name = name;
        this.description = description;
        this.value = defaultValue;
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
    }

    public static class BooleanSetting extends Setting<Boolean> {
        public BooleanSetting(String key, String name, String description, boolean defaultValue) {
            super(key, name, description, defaultValue);
        }

        public boolean isEnabled() {
            return Boolean.TRUE.equals(value);
        }

        public void toggle() {
            setValue(!isEnabled());
        }
    }

    public static class SliderSetting extends Setting<Double> {
        private final double min;
        private final double max;
        private final double step;
        private final String suffix;

        public SliderSetting(String key, String name, String description, double defaultValue, double min, double max, double step, String suffix) {
            super(key, name, description, defaultValue);
            this.min = min;
            this.max = max;
            this.step = step;
            this.suffix = suffix == null ? "" : suffix;
        }

        public double getMin() {
            return min;
        }

        public double getMax() {
            return max;
        }

        public double getStep() {
            return step;
        }

        public String getSuffix() {
            return suffix;
        }

        @Override
        public void setValue(Double newValue) {
            if (newValue == null) return;
            double clamped = Math.max(min, Math.min(max, newValue));
            if (step > 0) {
                clamped = Math.round(clamped / step) * step;
                clamped = Math.max(min, Math.min(max, clamped));
            }
            this.value = clamped;
        }

        public int getInt() {
            return (int) Math.round(value);
        }

        public float getFloat() {
            return value.floatValue();
        }
    }

    public static class ModeSetting extends Setting<String> {
        private final List<String> modes;

        public ModeSetting(String key, String name, String description, String defaultMode, String... modes) {
            super(key, name, description, defaultMode);
            this.modes = Arrays.asList(modes);
        }

        public List<String> getModes() {
            return modes;
        }

        public void cycle() {
            if (modes.isEmpty()) return;
            int idx = modes.indexOf(value);
            setValue(modes.get((idx + 1) % modes.size()));
        }

        @Override
        public void setValue(String newValue) {
            if (newValue != null && modes.contains(newValue)) {
                this.value = newValue;
            }
        }
    }

    public static class ColorSetting extends Setting<Integer> {
        public ColorSetting(String key, String name, String description, int defaultArgb) {
            super(key, name, description, defaultArgb);
        }

        public int getArgb() {
            return value;
        }
    }
}
