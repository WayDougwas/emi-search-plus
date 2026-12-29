package com.xorume.emisearchplus.forge;

import com.xorume.emisearchplus.EmiSearchPlus;
import com.xorume.emisearchplus.SelfTest;
import com.xorume.emisearchplus.platform.Platform;
import com.xorume.emisearchplus.ui.EmiConfigEntries;
import com.xorume.emisearchplus.ui.SearchOverlay;
import dev.emi.emi.screen.ConfigScreen;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@Mod(EmiSearchPlus.MODID)
public final class EmiSearchPlusForge {
    private static final class ForgePlatform implements Platform {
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
            return "Forge";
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

    public EmiSearchPlusForge() {
        // Client-only mod: servers and other clients don't need it.
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY, (remote, fromServer) -> true));
        if (FMLEnvironment.dist == Dist.CLIENT) Client.init(FMLJavaModLoadingContext.get().getModEventBus());
    }

    /** Separate class so a dedicated server never loads the client classes it references. */
    private static final class Client {
        static void init(IEventBus modBus) {
            EmiSearchPlus.init(new ForgePlatform());
            modBus.addListener((RegisterKeyMappingsEvent e) -> {
                for (KeyMapping k : EmiSearchPlus.keyMappings()) e.register(k);
            });
            MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> EmiSearchPlus.onScreenClosed());
            // "Config" button in the mod list: opens EMI's config screen scrolled to the add-on's group
            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> {
                        EmiConfigEntries.jumpOnInit = true;
                        return new ConfigScreen(parent);
                    }));
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.KeyPressed.Pre e) -> {
                if (SearchOverlay.keyPressed(e.getKeyCode(), e.getScanCode(), e.getModifiers())) e.setCanceled(true);
            });
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonPressed.Pre e) -> {
                if (SearchOverlay.mouseClicked(e.getMouseX(), e.getMouseY(), e.getButton())) e.setCanceled(true);
            });
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonReleased.Pre e) -> {
                if (SearchOverlay.consumeRelease(e.getButton())) e.setCanceled(true);
            });
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseScrolled.Pre e) -> {
                if (SearchOverlay.mouseScrolled(e.getMouseX(), e.getMouseY(), e.getScrollDelta())) e.setCanceled(true);
            });
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) ->
                    SearchOverlay.render(e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));

            if (SelfTest.enabled()) MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
                if (e.phase == TickEvent.Phase.END) SelfTest.tick();
            });
        }
    }
}
