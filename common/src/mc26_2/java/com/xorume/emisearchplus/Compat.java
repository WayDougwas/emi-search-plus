package com.xorume.emisearchplus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Small helpers for vanilla calls whose shape moves between Minecraft versions.
 * This copy is for 26.2 and later (the current screen lives on Gui); src/mc26_1 has the 26.1 one.
 */
public final class Compat {
    private Compat() {}

    public static Screen screen() {
        return Minecraft.getInstance().gui.screen();
    }

    public static void setScreen(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }
}
