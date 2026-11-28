package com.novaclient.core;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for all NovaClient modules.
 */
public abstract class Module {
    protected static final Minecraft mc = Minecraft.getMinecraft();

    private final String id;
    private final String name;
    private final String description;
    private final Category category;
    private boolean enabled;
    private boolean serverLocked = false;
    private String serverLockReason = "";
    private int keyCode;
    private final List<Setting<?>> settings = new ArrayList<>();

    protected Module(String id, String name, String description, Category category, boolean defaultEnabled) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
        this.enabled = defaultEnabled;
    }

    protected <S extends Setting<?>> S addSetting(S setting) {
        settings.add(setting);
        return setting;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public boolean isEnabled() {
        return enabled && !serverLocked;
    }

    public boolean isUserEnabled() {
        return enabled;
    }

    public boolean isServerLocked() {
        return serverLocked;
    }

    public String getServerLockReason() {
        return serverLockReason;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        boolean wasEffective = isEnabled();
        this.enabled = enabled;
        boolean nowEffective = isEnabled();
        if (wasEffective != nowEffective) {
            if (nowEffective) {
                onEnable();
            } else {
                onDisable();
            }
        }
    }

    public void setServerLocked(boolean locked, String reason) {
        boolean wasEffective = isEnabled();
        this.serverLocked = locked;
        this.serverLockReason = locked && reason != null ? reason : "";
        boolean nowEffective = isEnabled();
        if (wasEffective != nowEffective) {
            if (nowEffective) {
                onEnable();
            } else {
                onDisable();
            }
        }
    }

    public void toggle() {
        if (serverLocked) return;
        setEnabled(!enabled);
    }

    public int getKeyCode() {
        return keyCode;
    }

    public void setKeyCode(int keyCode) {
        this.keyCode = keyCode;
    }

    public List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    public void onEnable() {}

    public void onDisable() {}

    public void onClientTick() {}
}
