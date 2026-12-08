package com.xorume.emisearchplus;

import com.mojang.logging.LogUtils;
import com.xorume.emisearchplus.platform.Platform;
import com.xorume.emisearchplus.ui.HelpScreen;
import com.xorume.emisearchplus.ui.HistoryStore;
import com.xorume.emisearchplus.ui.HoverSearch;
import org.slf4j.Logger;

/** Loader-neutral start-up. The Fabric and NeoForge entrypoints call {@link #init} first. */
public final class EmiSearchPlus {
    public static final String MODID = "emisearchplus";
    public static final Logger LOG = LogUtils.getLogger();

    /**
     * Category of the mod's key mappings (label: key.category.emisearchplus.main). Only created here:
     * each loader registers it its own way (Fabric: KeyMapping.Category.register, NeoForge: RegisterKeyMappingsEvent),
     * and registering it twice on NeoForge would list it twice.
     */
    public static final net.minecraft.client.KeyMapping.Category KEY_CATEGORY =
            new net.minecraft.client.KeyMapping.Category(net.minecraft.resources.Identifier.fromNamespaceAndPath(MODID, "main"));

    /** SEMI (Seasonal EMI) version the mixins were tested with: they touch EMI internals. */
    public static final String TESTED_EMI = "1.1.24";

    private EmiSearchPlus() {}

    public static void init(Platform platform) {
        Platform.set(platform);
        Config.load();
        checkEmiVersion();
        HistoryStore.load();
    }

    /** Key mappings to register with the loader. */
    public static net.minecraft.client.KeyMapping[] keyMappings() {
        return new net.minecraft.client.KeyMapping[]{HoverSearch.KEY, HelpScreen.KEY};
    }

    /** Called when a screen closes. */
    public static void onScreenClosed() {
        HoverSearch.close();
        HistoryStore.save();
    }

    private static void checkEmiVersion() {
        try {
            String v = Platform.get().modVersion("emi").orElse("?");
            if (!v.startsWith(TESTED_EMI)) {
                LOG.warn("EMI Search Plus was tested with SEMI/EMI {} but found EMI {}. If some feature stops working, "
                        + "check this log for mixin warnings and report it.", TESTED_EMI, v);
            }
        } catch (Throwable ignored) {
        }
    }
}
