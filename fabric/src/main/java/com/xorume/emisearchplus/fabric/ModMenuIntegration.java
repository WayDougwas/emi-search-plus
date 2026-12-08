package com.xorume.emisearchplus.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import com.xorume.emisearchplus.ui.EmiConfigEntries;
import dev.emi.emi.screen.ConfigScreen;

/** "Config" button in Mod Menu: opens EMI's config screen scrolled to the add-on's group. Only loaded when Mod Menu is present. */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> {
            EmiConfigEntries.jumpOnInit = true;
            return new ConfigScreen(parent);
        };
    }
}
