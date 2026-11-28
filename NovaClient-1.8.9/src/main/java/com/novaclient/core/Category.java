package com.novaclient.core;

public enum Category {
    FPS_BOOST("T\u0103ng FPS"),
    HUD("Hi\u1ec3n th\u1ecb HUD"),
    UI("Ch\u1ec9nh Giao Di\u1ec7n"),
    PVP("PvP & Ti\u1ec7n \u00edch"),
    VISUAL("H\u00ecnh \u1ea3nh & 1.7"),
    COSMETICS("Ngo\u1ea1i trang 3D");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
