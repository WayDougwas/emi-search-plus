package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.platform.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryStoreTest {
    @Test
    void savesOnlyWhenSomethingChanged(@TempDir Path dir) throws Exception {
        Platform.set(new Platform() {
            @Override public Path configDir() { return dir; }
            @Override public List<ModEntry> mods() { return List.of(); }
            @Override public Optional<String> modVersion(String modId) { return Optional.empty(); }
            @Override public String loaderName() { return "test"; }
        });
        Config.get().saveHistory = true;
        Path file = dir.resolve("emisearchplus-history.json");
        RecipeSearchHolder.HISTORY.add("first");
        try {
            HistoryStore.save();
            assertTrue(Files.readString(file).contains("first"));

            Files.delete(file);
            HistoryStore.save();
            assertFalse(Files.exists(file), "nothing changed, nothing written");

            RecipeSearchHolder.HISTORY.add("second");
            HistoryStore.save();
            assertTrue(Files.readString(file).contains("second"));
        } finally {
            RecipeSearchHolder.HISTORY.clear();
        }
    }
}
