package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.platform.Platform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;

/** Compara uma tecla apertada com os atalhos do mod, incluindo Ctrl/Alt. */
final class Keys {
    private Keys() {}

    static boolean pressed(KeyMapping k, KeyEvent event) {
        if (k.isUnbound() || !k.matches(event)) return false;
        if (Platform.get().hasModifier(k)) return Platform.get().modifierActive(k);
        // atalho sem modificador: Ctrl+Y e afins são de outros (o EMI usa Ctrl+Y para "todas as receitas")
        return isModifier(k.saveString()) || !(event.hasControlDown() || event.hasControlDownWithQuirk() || event.hasAltDown());
    }

    /** O próprio atalho é Ctrl, Alt ou Cmd. */
    private static boolean isModifier(String key) {
        return key.endsWith(".control") || key.endsWith(".alt") || key.endsWith(".win");
    }
}
