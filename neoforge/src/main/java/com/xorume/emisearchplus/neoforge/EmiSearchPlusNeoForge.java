package com.xorume.emisearchplus.neoforge;

import com.xorume.emisearchplus.EmiSearchPlus;
import com.xorume.emisearchplus.SelfTest;
import com.xorume.emisearchplus.platform.Platform;
import com.xorume.emisearchplus.ui.EmiConfigEntries;
import com.xorume.emisearchplus.ui.SearchOverlay;
import dev.emi.emi.screen.ConfigScreen;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@Mod(value = EmiSearchPlus.MODID, dist = Dist.CLIENT)
public final class EmiSearchPlusNeoForge {
    private static final class NeoForgePlatform implements Platform {
        @Override
        public Path configDir() {
            return FMLPaths.CONFIGDIR.get();
        }

        @Override
        public List<ModEntry> mods() {
            return ModList.get().getMods().stream().map(m -> new ModEntry(m.getModId(), m.getDisplayName())).toList();
        }

        @Override
        public Optional<String> modVersion(String modId) {
            return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getVersion().toString());
        }

        @Override
        public String loaderName() {
            return "NeoForge";
        }

        @Override
        public boolean hasModifier(KeyMapping key) {
            return key.getKeyModifier() != KeyModifier.NONE;
        }

        @Override
        public boolean modifierActive(KeyMapping key) {
            return key.isConflictContextAndModifierActive();
        }
    }

    public EmiSearchPlusNeoForge(IEventBus modBus, ModContainer container) {
        EmiSearchPlus.init(new NeoForgePlatform());
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(EmiSearchPlus.KEY_CATEGORY);
            for (KeyMapping k : EmiSearchPlus.keyMappings()) e.register(k);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> EmiSearchPlus.onScreenClosed());
        // botão "Config" na lista de mods: abre a tela de configuração do EMI já no grupo do addon
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> {
            EmiConfigEntries.jumpOnInit = true;
            return new ConfigScreen(parent);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.KeyPressed.Pre e) -> {
            if (SearchOverlay.keyPressed(e.getKeyEvent())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonPressed.Pre e) -> {
            if (SearchOverlay.mouseClicked(e.getMouseButtonEvent())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonReleased.Pre e) -> {
            if (SearchOverlay.consumeRelease(e.getMouseButtonEvent())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseScrolled.Pre e) -> {
            if (SearchOverlay.mouseScrolled(e.getMouseX(), e.getMouseY(), e.getScrollDeltaY())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) ->
                SearchOverlay.render(e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));

        if (SelfTest.enabled()) NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> SelfTest.tick());
    }
}
