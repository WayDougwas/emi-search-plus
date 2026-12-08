package com.xorume.emisearchplus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Small helpers for vanilla calls whose shape moves between Minecraft versions.
 * This copy is for 26.1.x (the current screen lives on Minecraft); src/mc26_2 has the 26.2+ one.
 */
public final class Compat {
    private Compat() {}

    public static Screen screen() {
        return Minecraft.getInstance().screen;
    }

    public static void setScreen(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }
}
