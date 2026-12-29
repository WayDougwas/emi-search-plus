package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.Fakes;
import com.xorume.emisearchplus.parse.RecipeMatcher;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.xorume.emisearchplus.Fakes.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RecipeFilterTest {
    private static final EmiStack IRON = stack("test:iron"), GOLD = stack("test:gold");

    @BeforeAll
    static void setUp() {
        Fakes.bootstrap();
    }

    private static Map<EmiRecipeCategory, List<EmiRecipe>> recipes() {
        EmiRecipe r = Fakes.recipe("test:smelting", List.of(IRON), List.of(GOLD)), other = Fakes.recipe("test:other", List.of(GOLD), List.of(GOLD));
        return Map.of(r.getCategory(), List.of(r), other.getCategory(), List.of(other));
    }

    @Test
    void theMatcherThatFilteredAlsoHighlights() {
        RecipeFilter.Result r = RecipeFilter.filter(recipes(), "&iron", RecipeMatcher.Context.EMPTY, () -> false);
        assertEquals(1, RecipeFilter.count(r.recipes()));
        assertEquals(true, r.matcher().highlights(null, IRON, false));
        assertEquals(false, r.matcher().highlights(null, GOLD, false));
    }

    @Test
    void emptySearchKeepsEverything() {
        assertEquals(2, RecipeFilter.count(RecipeFilter.filter(recipes(), " ", RecipeMatcher.Context.EMPTY, () -> false).recipes()));
    }

    @Test
    void slotsAreAnsweredOnceUntilTheirStackChanges() {
        SlotHighlights h = new SlotHighlights(new RecipeMatcher("&iron"));
        Object slot = new Object();
        assertEquals(true, h.test(slot, null, IRON, false));
        int reads = Fakes.keyReads;
        assertEquals(true, h.test(slot, null, IRON, false));
        assertEquals(reads, Fakes.keyReads, "asked the matcher again");
        assertEquals(false, h.test(slot, null, GOLD, false));
        assertEquals(true, h.test(slot, null, IRON, false));
    }
}
