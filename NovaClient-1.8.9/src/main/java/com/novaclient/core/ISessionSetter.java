package com.novaclient.core;

import net.minecraft.util.Session;

/**
 * Interface mixed onto net.minecraft.client.Minecraft for Lunar-style instant session switching.
 */
public interface ISessionSetter {
    void novaclient$setSession(Session session);
}
