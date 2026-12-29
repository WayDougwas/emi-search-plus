package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.Fakes;
import com.xorume.emisearchplus.platform.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutocompleteTest {
    @BeforeAll
    static void setUp() {
        Fakes.bootstrap();
        Platform.set(new Platform() {
            @Override public Path configDir() { return Path.of("."); }
            @Override public List<ModEntry> mods() {
                return List.of(new ModEntry("createaddition", "Create Crafts & Additions"), new ModEntry("create", "Create"),
                        new ModEntry("iceandfire", "Ice and Fire"));
            }
            @Override public Optional<String> modVersion(String modId) { return Optional.empty(); }
            @Override public String loaderName() { return "test"; }
        });
    }

    private static List<Autocomplete.Suggestion> at(String text) {
        return Autocomplete.compute(text, text.length(), List.of(), List.of());
    }

    /** The whole text after accepting a suggestion. */
    private static String accept(String text, Autocomplete.Suggestion s) {
        return text.substring(0, s.start()) + s.insert() + text.substring(s.end());
    }

    private static List<String> results(String text) {
        return at(text).stream().map(s -> accept(text, s)).toList();
    }

    @Test
    void listHoldsEveryMatch() {
        assertTrue(at("&minecraft:").size() > 1000, "not cut at maxSuggestions");
    }

    @Test
    void historyIsNotCut() {
        List<String> history = IntStream.range(0, 30).mapToObj(i -> "search " + i).toList();
        List<Autocomplete.Suggestion> l = Autocomplete.compute("", 0, history, List.of("pinned"));
        assertTrue(Config.get().maxSuggestions < 30);
        assertEquals(31, l.size());
        assertEquals("pinned", l.get(0).insert());
    }

    @Test
    void idsAfterAllMarkerKeepTheirPrefix() {
        assertTrue(results("<&minecraft:iron_ing").contains("<&&minecraft:iron_ingot"));
        assertTrue(results("<&&minecraft:iron_ing").contains("<&&minecraft:iron_ingot"));
        assertTrue(results("<@crea").contains("<@create"));
        assertTrue(results("<&@crea").contains("<&@create"));
    }

    @Test
    void quotedTermIsOneTerm() {
        assertTrue(results("&minecraft:stick @\"creat").contains("&minecraft:stick @create"));
        assertEquals(List.of(), at("%\"foo @crea"), "inside quotes @ is text");
    }

    @Test
    void exactModIsOfferedForAmbiguousMods() {
        assertTrue(results("@create").contains("@=create"));
        assertTrue(!results("@iceandfire").contains("@=iceandfire"), "only one mod matches: nothing to narrow");
    }

    @Test
    void completesExactMod() {
        assertTrue(results("@=crea").contains("@=create"));
        assertTrue(results("-@=crea").contains("-@=create"));
    }
}
