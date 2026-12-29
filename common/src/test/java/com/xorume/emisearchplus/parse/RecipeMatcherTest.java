package com.xorume.emisearchplus.parse;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.Fakes;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.xorume.emisearchplus.Fakes.recipe;
import static com.xorume.emisearchplus.Fakes.stack;
import static com.xorume.emisearchplus.Fakes.variant;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The recipe bar against real recipes. Terms use &id, which needs no EMI index. */
class RecipeMatcherTest {
    private static EmiStack iron, stick, gold;
    /** smelt: iron > gold; craft: iron + stick > gold; back: gold + stick > iron */
    private static EmiRecipe smelt, craft, back;

    @BeforeAll
    static void setUp() {
        Fakes.bootstrap();
        iron = stack("test:iron");
        stick = stack("test:stick");
        gold = stack("test:gold");
        smelt = recipe("test:smelting", List.of(iron), List.of(gold));
        craft = recipe("test:crafting", List.of(iron, stick), List.of(gold));
        back = recipe("test:crafting", List.of(gold, stick), List.of(iron));
    }

    @AfterEach
    void reset() {
        Config.get().explicitAnd = false;
        Fakes.index();
    }

    /** Which of smelt, craft and back pass, as a string like "SC-". */
    private static String matches(String query) {
        RecipeMatcher m = new RecipeMatcher(query);
        return (m.test(smelt) ? "S" : "-") + (m.test(craft) ? "C" : "-") + (m.test(back) ? "B" : "-");
    }

    @Test
    void clausesNextToEachOtherAreAnd() {
        assertEquals("-C-", matches("<{&stick} >{&gold}"));
        assertEquals("-C-", matches("<&{&iron|&stick} !crafting >{&gold}"));
    }

    @Test
    void barBetweenCategoriesIsOr() {
        assertEquals("SCB", matches("!smelting | !crafting"));
    }

    @Test
    void barBetweenInputAndOutputIsOr() {
        assertEquals("-CB", matches("<{&stick} | >{&iron}"));
        assertEquals("S-B", matches("!smelting | >{&iron}"));
    }

    @Test
    void barBetweenCategoryAndItemIsOr() {
        assertEquals("SCB", matches("!smelting | &stick"));
        assertEquals("SCB", matches("&stick | !smelting"));
    }

    @Test
    void andBindsTighterThanOr() {
        assertEquals("S-B", matches("!smelting | !crafting >{&iron}"));
    }

    @Test
    void barInsideAClauseStaysInThatClause() {
        assertEquals("-CB", matches("!crafting >{&gold}|&iron"));
    }

    @Test
    void unfinishedAlternativeIsIgnored() {
        assertEquals("S--", matches("!smelting | "));
        assertEquals("S--", matches("!smelting | >"));
        assertEquals("S--", matches("| !smelting"));
    }

    @Test
    void negatedItemExcludesRecipesThatContainIt() {
        assertEquals("S--", matches("-&stick"));
        assertEquals("---", matches("-&iron"));
    }

    @Test
    void negatedItemOnlyLooksAtItsOwnSide() {
        assertEquals("--B", matches("<-&iron"));
        assertEquals("SC-", matches(">-&iron"));
    }

    @Test
    void severalNegatedItemsAllHaveToBeAbsent() {
        assertEquals("---", matches("<-&stick -&iron"));
        assertEquals("S--", matches("<-&stick -&gold"));
    }

    @Test
    void negatedItemAsAnAlternative() {
        assertEquals("S-B", matches("<-&stick|&gold"));
    }

    @Test
    void doubleNegationCancelsOut() {
        assertEquals("-CB", matches("--&stick"));
    }

    @Test
    void severalCategoriesAreToldApart() {
        assertEquals("---", matches("!smelting !crafting"));
        assertEquals("-CB", matches("-!smelting !crafting"));
    }

    private static boolean lit(String query, EmiRecipe r, EmiStack s, boolean output) {
        return new RecipeMatcher(query).highlights(r, s, output);
    }

    @Test
    void highlightsOnlyTheSideTheClauseIsAbout() {
        assertEquals(true, lit("<{&iron}", craft, iron, false));
        assertEquals(false, lit("<{&gold}", craft, gold, true));
        assertEquals(true, lit(">{&gold}", craft, gold, true));
        assertEquals(false, lit(">{&iron}", craft, iron, false));
        assertEquals(true, lit("&iron", craft, iron, false));
    }

    @Test
    void exclusionsHighlightNothing() {
        assertEquals(false, lit("-&iron", back, gold, false));
        assertEquals(false, lit("-&iron", back, iron, true));
    }

    @Test
    void variantsOfOneItemAreToldApart() {
        EmiStack copper = variant("test:tool", "copper pickaxe"), steel = variant("test:tool", "steel pickaxe");
        Fakes.index(copper, steel);
        EmiRecipe makesSteel = recipe("test:crafting", List.of(iron), List.of(variant("test:tool", "steel pickaxe")));
        assertEquals(true, new RecipeMatcher(">=steel").test(makesSteel));
        assertEquals(false, new RecipeMatcher(">=copper").test(makesSteel));
    }
}
