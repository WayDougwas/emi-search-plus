package com.xorume.emisearchplus.platform;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Loader-specific services. Each loader's client entrypoint installs its implementation with
 * {@link #set} before anything else in the mod runs.
 */
public interface Platform {
    record ModEntry(String id, String name) {}

    /** The game's config folder. */
    Path configDir();

    /** Every loaded mod (id and display name). */
    List<ModEntry> mods();

    /** Version string of a loaded mod. */
    Optional<String> modVersion(String modId);

    /** "Fabric" or "NeoForge", for log messages. */
    String loaderName();

    /** The player bound this key together with a modifier such as Ctrl (NeoForge only). */
    default boolean hasModifier(net.minecraft.client.KeyMapping key) {
        return false;
    }

    /** That modifier is held right now. */
    default boolean modifierActive(net.minecraft.client.KeyMapping key) {
        return true;
    }

    static Platform get() {
        Platform p = Holder.instance;
        if (p == null) throw new IllegalStateException("EMI Search Plus: platform not initialized");
        return p;
    }

    static void set(Platform platform) {
        Holder.instance = platform;
    }

    final class Holder {
        private static volatile Platform instance;

        private Holder() {}
    }
}
