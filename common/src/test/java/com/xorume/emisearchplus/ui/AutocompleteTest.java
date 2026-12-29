package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.Fakes;
import com.xorume.emisearchplus.platform.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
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
                        new ModEntry("iceandfire", "Ice and Fire"),
                        new ModEntry("minecraft", "Minecraft"), new ModEntry("neoforge", "NeoForge"));
            }
            @Override public Optional<String> modVersion(String modId) { return Optional.empty(); }
            @Override public String loaderName() { return "test"; }
        });
    }

    @BeforeEach
    @AfterEach
    void emptyIndex() {
        Fakes.index();
        Autocomplete.invalidate();
        Config.get().hideEmptyMods = true;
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
    void modsWithoutItemsAreHidden() {
        Fakes.index(Fakes.stack("stick"));
        assertEquals(List.of("@minecraft"), results("@"));
        assertEquals(List.of("@=minecraft"), results("@="));
        assertEquals(List.of(), results("@neof"));
    }

    @Test
    void modsWithoutItemsAreShownWhenTheOptionIsOff() {
        Fakes.index(Fakes.stack("stick"));
        Config.get().hideEmptyMods = false;
        assertTrue(results("@neof").contains("@neoforge"));
        assertEquals(5, results("@").size());
    }

    @Test
    void everyModIsShownWhileTheIndexIsNotReady() {
        assertEquals(5, results("@").size());
    }

    private static void indexNames() {
        Fakes.index(Fakes.variant("iron_ingot", "Iron Ingot"), Fakes.variant("iron_sword", "Iron Sword"), Fakes.variant("stick", "Stick"),
                Fakes.variant("cauldron", "Cauldron Iron"), Fakes.variant("bow", "Bow"), Fakes.variant("book", "Potion"), Fakes.variant("paper", "Potion"));
    }

    private static List<String> names(String text) {
        return Autocomplete.compute(text, text.length(), List.of(), List.of(), true).stream().map(s -> accept(text, s)).toList();
    }

    @Test
    void itemNamesAreSuggestedWithoutAPrefix() {
        indexNames();
        assertEquals(List.of("\"Iron Ingot\"", "\"Iron Sword\"", "\"Cauldron Iron\""), names("iron"), "names that start with it first");
        assertEquals(List.of("Stick"), names("sti"), "one word needs no quotes");
        assertEquals(List.of("Potion"), names("pot"), "the same name only once");
        assertEquals(List.of(), names("i"), "one letter is too little");
        assertEquals(List.of(), results("iron"), "only where it is turned on");
    }

    @Test
    void aNameMayHaveSeveralWords() {
        indexNames();
        assertEquals(List.of("\"Iron Ingot\""), names("iron in"));
        assertEquals(List.of("\"Iron Ingot\""), names("\"iron in"));
        assertEquals(List.of("stick \"Iron Sword\""), names("stick iron sw"), "the other words stay");
        assertEquals(List.of("iron Stick"), names("iron sti"));
    }

    @Test
    void namesWorkAfterRecipeSignsAndNot() {
        indexNames();
        assertEquals(List.of("<\"Iron Ingot\""), names("<iron in"));
        assertEquals(List.of("<Stick >\"Iron Sword\""), names("<Stick >iron sw"));
        assertEquals(List.of("<Stick iron -Bow"), names("<Stick iron -bo"));
        assertEquals(List.of("{Bow|Stick"), names("{Bow|sti"));
    }

    @Test
    void namesStayOutOfOtherTerms() {
        indexNames();
        for (String t : List.of("$iron", "=iron", "~iron", "!iron", "?iron", "r/iron", "iron*", "\"Iron Ingot\"", "Stick", "iron ")) {
            assertEquals(List.of(), names(t), t);
        }
    }

    @Test
    void completesExactMod() {
        assertTrue(results("@=crea").contains("@=create"));
        assertTrue(results("-@=crea").contains("-@=create"));
    }
}
