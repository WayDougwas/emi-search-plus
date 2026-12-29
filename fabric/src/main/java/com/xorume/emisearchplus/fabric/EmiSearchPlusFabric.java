package com.xorume.emisearchplus.fabric;

import com.xorume.emisearchplus.EmiSearchPlus;
import com.xorume.emisearchplus.platform.Platform;
import com.xorume.emisearchplus.ui.SearchOverlay;
import com.xorume.emisearchplus.SelfTest;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class EmiSearchPlusFabric implements ClientModInitializer {
    private static final class FabricPlatform implements Platform {
        @Override
        public Path configDir() {
            return FabricLoader.getInstance().getConfigDir();
        }

        @Override
        public List<ModEntry> mods() {
            return FabricLoader.getInstance().getAllMods().stream()
                    .map(m -> new ModEntry(m.getMetadata().getId(), m.getMetadata().getName()))
                    .toList();
        }

        @Override
        public Optional<String> modVersion(String modId) {
            return FabricLoader.getInstance().getModContainer(modId)
                    .map(c -> c.getMetadata().getVersion().getFriendlyString());
        }

        @Override
        public String loaderName() {
            return "Fabric";
        }
    }

    @Override
    public void onInitializeClient() {
        EmiSearchPlus.init(new FabricPlatform());
        for (KeyMapping k : EmiSearchPlus.keyMappings()) KeyBindingHelper.registerKeyBinding(k);

        // The same hooks as NeoForge's ScreenEvent listeners, registered on every screen as it opens.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, key, scan, mods) -> !SearchOverlay.keyPressed(key, scan, mods));
            ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) -> !SearchOverlay.mouseClicked(mx, my, button));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, mx, my, button) -> !SearchOverlay.consumeRelease(button));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, dx, dy) -> !SearchOverlay.mouseScrolled(mx, my, dy));
            ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> SearchOverlay.render(g, mx, my));
            ScreenEvents.remove(screen).register(s -> EmiSearchPlus.onScreenClosed());
        });

        if (SelfTest.enabled()) ClientTickEvents.END_CLIENT_TICK.register(client -> SelfTest.tick());
    }
}
